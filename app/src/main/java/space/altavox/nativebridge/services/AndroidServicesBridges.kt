package space.altavox.nativebridge.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import space.altavox.data.local.OfflineSaleQueueDao
import space.altavox.data.security.AndroidKeystoreVault
import space.altavox.data.security.PosPreferencesStore
import space.altavox.nativebridge.pigeon.BackgroundServiceBridge
import space.altavox.nativebridge.pigeon.BridgeError
import space.altavox.nativebridge.pigeon.BridgeErrorCode
import space.altavox.nativebridge.pigeon.BridgeOperationCoordinator
import space.altavox.nativebridge.pigeon.ConnectivitySnapshot
import space.altavox.nativebridge.pigeon.DeviceDiagnosticsRequest
import space.altavox.nativebridge.pigeon.DeviceDiagnosticsResponse
import space.altavox.nativebridge.pigeon.DeviceManagementBridge
import space.altavox.nativebridge.pigeon.HardwareCapabilityMatrix
import space.altavox.nativebridge.pigeon.NativeStorageBridge
import space.altavox.nativebridge.pigeon.SecureStorageReadRequest
import space.altavox.nativebridge.pigeon.SecureStorageResponse
import space.altavox.nativebridge.pigeon.SecureStorageSealRequest
import space.altavox.nativebridge.pigeon.SecureStorageWriteRequest
import space.altavox.nativebridge.pigeon.SyncNowRequest
import space.altavox.nativebridge.pigeon.SyncScheduleRequest
import space.altavox.nativebridge.pigeon.SyncStatusResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class AndroidDeviceManagementBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator,
    private val prefsStore: PosPreferencesStore = PosPreferencesStore(context)
) : DeviceManagementBridge {

    fun currentConnectivitySnapshot(): ConnectivitySnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return ConnectivitySnapshot(online = false, transport = "UNAVAILABLE", metered = true)
        val activeNetwork = cm.activeNetwork
            ?: return ConnectivitySnapshot(online = false, transport = "NONE", metered = true)
        val caps = cm.getNetworkCapabilities(activeNetwork)
            ?: return ConnectivitySnapshot(online = false, transport = "NONE", metered = true)
        val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "OTHER"
        }
        val metered = cm.isActiveNetworkMetered
        return ConnectivitySnapshot(online = online, transport = transport, metered = metered)
    }

    override suspend fun getDiagnostics(request: DeviceDiagnosticsRequest): DeviceDiagnosticsResponse =
        coordinator.execute(
            bridgeName = "DeviceManagementBridge",
            operationId = request.operationId,
            action = "getDiagnostics",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                DeviceDiagnosticsResponse(
                    operationId = request.operationId,
                    platform = "android",
                    deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                    osVersion = "Android ${Build.VERSION.RELEASE}",
                    appId = context.packageName,
                    deviceRegistrationId = "",
                    connectivity = ConnectivitySnapshot(online = false, transport = "ERROR", metered = true),
                    capabilities = HardwareCapabilityMatrix(
                        bluetoothSupported = false,
                        usbHostSupported = false,
                        cameraSupported = false,
                        nfcSupported = false,
                        biometricSupported = false,
                        keystoreSupported = false
                    ),
                    freeStorageBytes = 0L,
                    batteryPercent = -1,
                    error = err
                )
            }
        ) {
            val pm = context.packageManager
            val registrationId = prefsStore.ensureDeviceSessionId()
            val batteryStatus = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            val batteryPct = if (batteryStatus != null) {
                val level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (level >= 0 && scale > 0) (level * 100) / scale else -1
            } else -1

            val freeBytes = runCatching {
                val path = context.filesDir ?: Environment.getDataDirectory()
                StatFs(path.absolutePath).availableBytes
            }.getOrDefault(0L)

            val matrix = HardwareCapabilityMatrix(
                bluetoothSupported = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH),
                usbHostSupported = pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST),
                cameraSupported = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
                nfcSupported = NfcAdapter.getDefaultAdapter(context) != null,
                biometricSupported = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT),
                keystoreSupported = AndroidKeystoreVault.isHardwareKeystoreAvailable()
            )

            DeviceDiagnosticsResponse(
                operationId = request.operationId,
                platform = "android",
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                appId = context.packageName,
                deviceRegistrationId = registrationId,
                connectivity = currentConnectivitySnapshot(),
                capabilities = matrix,
                freeStorageBytes = freeBytes,
                batteryPercent = batteryPct
            )
        }

    override fun cancel(operationId: String): Boolean = coordinator.cancelOperation(operationId)
}

class AndroidBackgroundServiceBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator,
    private val offlineSaleQueueDao: OfflineSaleQueueDao,
    private val deviceBridge: AndroidDeviceManagementBridge,
    private val syncExecutor: suspend (businessId: String) -> Int = { 0 }
) : BackgroundServiceBridge {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var periodicJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val _networkOnline = MutableStateFlow(deviceBridge.currentConnectivitySnapshot().online)
    val networkOnline: StateFlow<Boolean> = _networkOnline.asStateFlow()

    @Volatile
    private var scheduled = false

    @Volatile
    private var running = false

    @Volatile
    private var lastSyncEpochMs = 0L

    @Volatile
    private var lastStatusMessage = "Idle"

    init {
        registerConnectivityMonitor()
    }

    private fun registerConnectivityMonitor() {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _networkOnline.value = true
                }

                override fun onLost(network: Network) {
                    _networkOnline.value = deviceBridge.currentConnectivitySnapshot().online
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    override suspend fun schedulePeriodicSync(request: SyncScheduleRequest): SyncStatusResponse =
        coordinator.execute(
            bridgeName = "BackgroundServiceBridge",
            operationId = request.operationId,
            action = "schedulePeriodicSync",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                SyncStatusResponse(
                    operationId = request.operationId,
                    scheduled = scheduled,
                    running = running,
                    pendingQueueCount = 0,
                    lastSyncEpochMs = lastSyncEpochMs,
                    statusMessage = lastStatusMessage,
                    error = err
                )
            }
        ) {
            if (request.businessId.isBlank() || request.intervalMinutes <= 0) {
                return@execute SyncStatusResponse(
                    operationId = request.operationId,
                    scheduled = false,
                    running = false,
                    pendingQueueCount = 0,
                    lastSyncEpochMs = lastSyncEpochMs,
                    statusMessage = "Invalid sync schedule parameters",
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "businessId and positive intervalMinutes are required"
                    )
                )
            }
            periodicJob?.cancel()
            scheduled = true
            val intervalMs = request.intervalMinutes.coerceIn(1, 1440) * 60_000L
            lastStatusMessage = "Scheduled every ${request.intervalMinutes} min"
            periodicJob = serviceScope.launch {
                while (isActive) {
                    delay(intervalMs)
                    val snap = deviceBridge.currentConnectivitySnapshot()
                    if (snap.online && (!request.requireUnmeteredNetwork || !snap.metered)) {
                        runSyncCycle(request.businessId, notifyOnCompletion = false)
                    }
                }
            }
            val pending = runCatching { offlineSaleQueueDao.getPendingItems(request.businessId).size }.getOrDefault(0)
            SyncStatusResponse(
                operationId = request.operationId,
                scheduled = true,
                running = running,
                pendingQueueCount = pending,
                lastSyncEpochMs = lastSyncEpochMs,
                statusMessage = lastStatusMessage
            )
        }

    override suspend fun triggerImmediateSync(request: SyncNowRequest): SyncStatusResponse =
        coordinator.execute(
            bridgeName = "BackgroundServiceBridge",
            operationId = request.operationId,
            action = "triggerImmediateSync",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                SyncStatusResponse(
                    operationId = request.operationId,
                    scheduled = scheduled,
                    running = running,
                    pendingQueueCount = 0,
                    lastSyncEpochMs = lastSyncEpochMs,
                    statusMessage = lastStatusMessage,
                    error = err
                )
            }
        ) {
            if (request.businessId.isBlank()) {
                return@execute SyncStatusResponse(
                    operationId = request.operationId,
                    scheduled = scheduled,
                    running = running,
                    pendingQueueCount = 0,
                    lastSyncEpochMs = lastSyncEpochMs,
                    statusMessage = "Missing businessId",
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "businessId is required"
                    )
                )
            }
            val snap = deviceBridge.currentConnectivitySnapshot()
            if (!snap.online) {
                val pending = runCatching { offlineSaleQueueDao.getPendingItems(request.businessId).size }.getOrDefault(0)
                lastStatusMessage = "Device offline; $pending queued operations preserved"
                return@execute SyncStatusResponse(
                    operationId = request.operationId,
                    scheduled = scheduled,
                    running = false,
                    pendingQueueCount = pending,
                    lastSyncEpochMs = lastSyncEpochMs,
                    statusMessage = lastStatusMessage,
                    error = BridgeError(
                        code = BridgeErrorCode.DISCONNECTED,
                        message = "No active network connection for background sync",
                        retryable = true
                    )
                )
            }
            val syncedCount = runSyncCycle(request.businessId, notifyOnCompletion = request.notifyOnCompletion)
            val remaining = runCatching { offlineSaleQueueDao.getPendingItems(request.businessId).size }.getOrDefault(0)
            SyncStatusResponse(
                operationId = request.operationId,
                scheduled = scheduled,
                running = false,
                pendingQueueCount = remaining,
                lastSyncEpochMs = lastSyncEpochMs,
                statusMessage = "Synced $syncedCount item(s); $remaining remaining"
            )
        }

    override suspend fun getSyncStatus(operationId: String): SyncStatusResponse =
        coordinator.execute(
            bridgeName = "BackgroundServiceBridge",
            operationId = operationId,
            action = "getSyncStatus",
            timeoutMs = 2_000L,
            onError = { err ->
                SyncStatusResponse(
                    operationId = operationId,
                    scheduled = scheduled,
                    running = running,
                    pendingQueueCount = 0,
                    lastSyncEpochMs = lastSyncEpochMs,
                    statusMessage = lastStatusMessage,
                    error = err
                )
            }
        ) {
            SyncStatusResponse(
                operationId = operationId,
                scheduled = scheduled,
                running = running,
                pendingQueueCount = 0,
                lastSyncEpochMs = lastSyncEpochMs,
                statusMessage = lastStatusMessage
            )
        }

    private suspend fun runSyncCycle(businessId: String, notifyOnCompletion: Boolean): Int {
        running = true
        return try {
            val count = syncExecutor(businessId)
            lastSyncEpochMs = System.currentTimeMillis()
            lastStatusMessage = "Last sync completed ($count synced)"
            if (notifyOnCompletion) {
                postSyncNotificationIfPermitted("Universal POS Sync", lastStatusMessage)
            }
            count
        } finally {
            running = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun postSyncNotificationIfPermitted(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channelId = "universal_pos_sync"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(channelId, "Universal POS Sync", NotificationManager.IMPORTANCE_LOW)
                nm.createNotificationChannel(ch)
            }
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .build()
            nm.notify(4102, notification)
        }
    }

    override fun cancel(operationId: String): Boolean {
        periodicJob?.cancel()
        scheduled = false
        return coordinator.cancelOperation(operationId)
    }

    fun release() {
        periodicJob?.cancel()
        networkCallback?.let { cb ->
            runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        networkCallback = null
        serviceScope.cancel()
    }
}

class AndroidNativeStorageBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator
) : NativeStorageBridge {

    private val encryptedStore = ConcurrentHashMap<String, String>()
    private val backupStore = ConcurrentHashMap<String, String>()

    private fun containsForbiddenCardSecrets(value: String): Boolean {
        val compact = value.replace(" ", "").replace("-", "")
        val hasRawPan = Regex("""\b\d{13,19}\b""").containsMatchIn(compact) &&
            (value.contains("pan", ignoreCase = true) || value.contains("card", ignoreCase = true))
        val hasCvvField = Regex("""(?i)"?(cvv|cvc|track1|track2|pinblock)"?\s*[:=]\s*"?\d{3,4}"?""").containsMatchIn(value)
        return hasRawPan || hasCvvField
    }

    override suspend fun writeEncrypted(request: SecureStorageWriteRequest): SecureStorageResponse =
        coordinator.execute(
            bridgeName = "NativeStorageBridge",
            operationId = request.operationId,
            action = "writeEncrypted",
            timeoutMs = request.timeoutMs,
            onError = { err -> SecureStorageResponse(operationId = request.operationId, success = false, error = err) }
        ) {
            if (request.key.isBlank()) {
                return@execute SecureStorageResponse(
                    operationId = request.operationId,
                    success = false,
                    error = BridgeError(BridgeErrorCode.INVALID_ARGUMENT, "Storage key must not be blank")
                )
            }
            if (containsForbiddenCardSecrets(request.plaintextValue)) {
                return@execute SecureStorageResponse(
                    operationId = request.operationId,
                    success = false,
                    error = BridgeError(
                        code = BridgeErrorCode.SECURITY_VIOLATION,
                        message = "Refused storing prohibited raw card PAN/CVV/track data in local vault"
                    )
                )
            }
            val sealed = AndroidKeystoreVault.encrypt(request.plaintextValue)
            encryptedStore[request.key] = sealed
            prefsFile(request.key).writeText(sealed)
            SecureStorageResponse(
                operationId = request.operationId,
                success = true,
                keystoreSummary = AndroidKeystoreVault.getKeystoreStatusSummary()
            )
        }

    override suspend fun readEncrypted(request: SecureStorageReadRequest): SecureStorageResponse =
        coordinator.execute(
            bridgeName = "NativeStorageBridge",
            operationId = request.operationId,
            action = "readEncrypted",
            timeoutMs = request.timeoutMs,
            onError = { err -> SecureStorageResponse(operationId = request.operationId, success = false, error = err) }
        ) {
            val sealed = encryptedStore[request.key]
                ?: prefsFile(request.key).takeIf { it.exists() }?.readText()
                ?: return@execute SecureStorageResponse(
                    operationId = request.operationId,
                    success = false,
                    error = BridgeError(BridgeErrorCode.NOT_CONFIGURED, "Key '${request.key}' not found")
                )
            val plain = AndroidKeystoreVault.decrypt(sealed)
            SecureStorageResponse(
                operationId = request.operationId,
                success = true,
                value = plain,
                keystoreSummary = AndroidKeystoreVault.getKeystoreStatusSummary()
            )
        }

    override suspend fun deleteEncrypted(request: SecureStorageReadRequest): SecureStorageResponse =
        coordinator.execute(
            bridgeName = "NativeStorageBridge",
            operationId = request.operationId,
            action = "deleteEncrypted",
            timeoutMs = request.timeoutMs,
            onError = { err -> SecureStorageResponse(operationId = request.operationId, success = false, error = err) }
        ) {
            encryptedStore.remove(request.key)
            prefsFile(request.key).delete()
            SecureStorageResponse(operationId = request.operationId, success = true)
        }

    override suspend fun sealBackup(request: SecureStorageSealRequest): SecureStorageResponse =
        coordinator.execute(
            bridgeName = "NativeStorageBridge",
            operationId = request.operationId,
            action = "sealBackup",
            timeoutMs = request.timeoutMs,
            onError = { err -> SecureStorageResponse(operationId = request.operationId, success = false, error = err) }
        ) {
            if (request.businessId.isBlank() || request.jsonPayload.isBlank()) {
                return@execute SecureStorageResponse(
                    operationId = request.operationId,
                    success = false,
                    error = BridgeError(BridgeErrorCode.INVALID_ARGUMENT, "businessId and jsonPayload required")
                )
            }
            val envelope = AndroidKeystoreVault.sealBackupEnvelope(
                businessId = request.businessId,
                businessName = request.businessName,
                jsonPayload = request.jsonPayload
            )
            backupStore[request.businessId] = envelope
            SecureStorageResponse(
                operationId = request.operationId,
                success = true,
                value = envelope,
                keystoreSummary = AndroidKeystoreVault.getKeystoreStatusSummary()
            )
        }

    override suspend fun unsealBackup(request: SecureStorageReadRequest): SecureStorageResponse =
        coordinator.execute(
            bridgeName = "NativeStorageBridge",
            operationId = request.operationId,
            action = "unsealBackup",
            timeoutMs = request.timeoutMs,
            onError = { err -> SecureStorageResponse(operationId = request.operationId, success = false, error = err) }
        ) {
            val envelopeJson = request.key.takeIf { it.trim().startsWith("{") } ?: backupStore[request.key]
                ?: return@execute SecureStorageResponse(
                    operationId = request.operationId,
                    success = false,
                    error = BridgeError(BridgeErrorCode.NOT_CONFIGURED, "Backup envelope not found")
                )
            val result = AndroidKeystoreVault.unsealBackupEnvelope(envelopeJson)
            result.fold(
                onSuccess = { plain ->
                    SecureStorageResponse(operationId = request.operationId, success = true, value = plain)
                },
                onFailure = { ex ->
                    SecureStorageResponse(
                        operationId = request.operationId,
                        success = false,
                        error = BridgeError(BridgeErrorCode.SECURITY_VIOLATION, ex.localizedMessage ?: "Integrity failure")
                    )
                }
            )
        }

    private fun prefsFile(key: String): java.io.File {
        val safeName = key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dir = java.io.File(context.filesDir, "secure_bridge_vault").apply { mkdirs() }
        return java.io.File(dir, "$safeName.enc")
    }

    override fun cancel(operationId: String): Boolean = coordinator.cancelOperation(operationId)
}
