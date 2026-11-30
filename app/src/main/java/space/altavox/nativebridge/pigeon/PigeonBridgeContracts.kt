package space.altavox.nativebridge.pigeon

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeout
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

enum class BridgeErrorCode {
    OK,
    PERMISSION_DENIED,
    TIMEOUT,
    CANCELLED,
    UNSUPPORTED,
    DISCONNECTED,
    INVALID_ARGUMENT,
    SECURITY_VIOLATION,
    HARDWARE_FAILURE,
    IDEMPOTENCY_CONFLICT,
    NOT_CONFIGURED
}

data class BridgeError(
    val code: BridgeErrorCode,
    val message: String,
    val details: String = "",
    val retryable: Boolean = false
)

data class BridgeDiagnosticEntry(
    val timestampEpochMs: Long,
    val bridgeName: String,
    val operationId: String,
    val action: String,
    val durationMs: Long,
    val success: Boolean,
    val errorCode: BridgeErrorCode = BridgeErrorCode.OK,
    val message: String = ""
)

class BridgeOperationCoordinator(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val activeOperations = ConcurrentHashMap<String, Job>()
    private val diagnosticBuffer = Collections.synchronizedList(ArrayList<BridgeDiagnosticEntry>())

    suspend fun <T> execute(
        bridgeName: String,
        operationId: String,
        action: String,
        timeoutMs: Long,
        onError: (BridgeError) -> T,
        block: suspend () -> T
    ): T {
        if (operationId.isBlank()) {
            return onError(
                BridgeError(
                    code = BridgeErrorCode.INVALID_ARGUMENT,
                    message = "operationId must not be blank"
                )
            )
        }
        val effectiveTimeout = timeoutMs.coerceIn(250L, 120_000L)
        val start = System.currentTimeMillis()
        val opJob = Job(scope.coroutineContext[Job])
        activeOperations[operationId] = opJob
        return try {
            val result = kotlinx.coroutines.withContext(opJob) {
                withTimeout(effectiveTimeout) {
                    block()
                }
            }
            record(
                BridgeDiagnosticEntry(
                    timestampEpochMs = System.currentTimeMillis(),
                    bridgeName = bridgeName,
                    operationId = operationId,
                    action = action,
                    durationMs = System.currentTimeMillis() - start,
                    success = true,
                    errorCode = BridgeErrorCode.OK,
                    message = "Completed"
                )
            )
            result
        } catch (ce: TimeoutCancellationException) {
            val err = BridgeError(
                code = BridgeErrorCode.TIMEOUT,
                message = "$bridgeName.$action timed out after ${effectiveTimeout}ms",
                retryable = true
            )
            recordFailure(bridgeName, operationId, action, start, err)
            onError(err)
        } catch (ce: CancellationException) {
            val err = BridgeError(
                code = BridgeErrorCode.CANCELLED,
                message = "$bridgeName.$action was cancelled (op=$operationId)",
                retryable = true
            )
            recordFailure(bridgeName, operationId, action, start, err)
            onError(err)
        } catch (t: Throwable) {
            val err = BridgeError(
                code = BridgeErrorCode.HARDWARE_FAILURE,
                message = t.localizedMessage ?: "Unexpected error in $bridgeName.$action",
                details = t::class.java.simpleName,
                retryable = false
            )
            recordFailure(bridgeName, operationId, action, start, err)
            onError(err)
        } finally {
            activeOperations.remove(operationId)
            opJob.cancel()
        }
    }

    fun cancelOperation(operationId: String): Boolean {
        val job = activeOperations.remove(operationId) ?: return false
        job.cancel(CancellationException("Cancelled by caller: $operationId"))
        return true
    }

    fun activeOperationIds(): List<String> = activeOperations.keys().toList()

    fun recentDiagnostics(limit: Int = 50): List<BridgeDiagnosticEntry> =
        synchronized(diagnosticBuffer) {
            diagnosticBuffer.takeLast(limit.coerceIn(1, 200))
        }

    fun clearDiagnostics() {
        synchronized(diagnosticBuffer) { diagnosticBuffer.clear() }
    }

    fun recordDirect(entry: BridgeDiagnosticEntry) {
        record(entry)
    }

    fun release() {
        activeOperations.values.forEach { it.cancel() }
        activeOperations.clear()
        scope.cancel()
    }

    private fun recordFailure(
        bridgeName: String,
        operationId: String,
        action: String,
        startMs: Long,
        err: BridgeError
    ) {
        record(
            BridgeDiagnosticEntry(
                timestampEpochMs = System.currentTimeMillis(),
                bridgeName = bridgeName,
                operationId = operationId,
                action = action,
                durationMs = System.currentTimeMillis() - startMs,
                success = false,
                errorCode = err.code,
                message = err.message
            )
        )
    }

    private fun record(entry: BridgeDiagnosticEntry) {
        synchronized(diagnosticBuffer) {
            if (diagnosticBuffer.size >= 250) {
                diagnosticBuffer.removeAt(0)
            }
            diagnosticBuffer.add(entry)
        }
    }
}

// -----------------------------------------------------------------------------
// 1. PrinterBridge Contract
// -----------------------------------------------------------------------------
enum class PrinterTransport {
    USB,
    BLUETOOTH,
    NETWORK_TCP
}

data class PrinterDescriptor(
    val id: String,
    val name: String,
    val transport: PrinterTransport,
    val address: String,
    val port: Int = 9100,
    val supportsEscPos: Boolean = true,
    val supportsQr: Boolean = true,
    val supportsCashDrawerKick: Boolean = true
)

data class PrinterDiscoveryRequest(
    val operationId: String,
    val timeoutMs: Long = 5_000L
)

data class PrinterDiscoveryResponse(
    val operationId: String,
    val printers: List<PrinterDescriptor> = emptyList(),
    val error: BridgeError? = null
)

data class PrinterPrintRequest(
    val operationId: String,
    val printerId: String,
    val transport: PrinterTransport,
    val escPosPayload: ByteArray,
    val networkHost: String = "",
    val networkPort: Int = 9100,
    val timeoutMs: Long = 8_000L
)

data class PrinterPrintResponse(
    val operationId: String,
    val confirmed: Boolean,
    val bytesTransferred: Int = 0,
    val confirmationMessage: String = "",
    val error: BridgeError? = null
)

data class PrinterStatusRequest(
    val operationId: String,
    val printerId: String,
    val transport: PrinterTransport,
    val networkHost: String = "",
    val networkPort: Int = 9100,
    val timeoutMs: Long = 3_000L
)

data class PrinterStatusResponse(
    val operationId: String,
    val connected: Boolean,
    val paperOk: Boolean = false,
    val statusDetail: String = "",
    val error: BridgeError? = null
)

interface PrinterBridge {
    suspend fun discoverPrinters(request: PrinterDiscoveryRequest): PrinterDiscoveryResponse
    suspend fun printEscPos(request: PrinterPrintRequest): PrinterPrintResponse
    suspend fun checkStatus(request: PrinterStatusRequest): PrinterStatusResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// 2. ScannerBridge Contract
// -----------------------------------------------------------------------------
data class ScannerCapabilityRequest(
    val operationId: String,
    val timeoutMs: Long = 3_000L
)

data class ScannerCapabilityResponse(
    val operationId: String,
    val cameraAvailable: Boolean,
    val mlKitBarcodeSupported: Boolean,
    val cameraPermissionGranted: Boolean,
    val usbHidScannerAttached: Boolean,
    val error: BridgeError? = null
)

data class ScannerParseRequest(
    val operationId: String,
    val rawPayload: String,
    val formatLabel: String = "AUTO",
    val timeoutMs: Long = 2_000L
)

data class ScannerParseResponse(
    val operationId: String,
    val kind: String,
    val primaryLookupCode: String,
    val barcode: String,
    val sku: String,
    val productName: String,
    val receiptNumber: String,
    val summaryLabel: String,
    val error: BridgeError? = null
)

interface ScannerBridge {
    suspend fun getCapabilities(request: ScannerCapabilityRequest): ScannerCapabilityResponse
    suspend fun parseScannedCode(request: ScannerParseRequest): ScannerParseResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// 3. CashDrawerBridge Contract
// -----------------------------------------------------------------------------
data class CashDrawerOpenRequest(
    val operationId: String,
    val printerId: String,
    val transport: PrinterTransport,
    val networkHost: String = "",
    val networkPort: Int = 9100,
    val pin: Int = 0,
    val timeoutMs: Long = 5_000L
)

data class CashDrawerStatusRequest(
    val operationId: String,
    val printerId: String,
    val transport: PrinterTransport,
    val timeoutMs: Long = 3_000L
)

data class CashDrawerResponse(
    val operationId: String,
    val supported: Boolean,
    val pulseConfirmed: Boolean,
    val message: String = "",
    val error: BridgeError? = null
)

interface CashDrawerBridge {
    suspend fun openDrawer(request: CashDrawerOpenRequest): CashDrawerResponse
    suspend fun checkDrawerSupport(request: CashDrawerStatusRequest): CashDrawerResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// 4. NFCBridge Contract
// -----------------------------------------------------------------------------
data class NfcCapabilityRequest(
    val operationId: String,
    val timeoutMs: Long = 2_000L
)

data class NfcCapabilityResponse(
    val operationId: String,
    val hardwarePresent: Boolean,
    val nfcEnabled: Boolean,
    val permissionDeclared: Boolean,
    val error: BridgeError? = null
)

data class NfcReadRequest(
    val operationId: String,
    val timeoutMs: Long = 10_000L
)

data class NfcReadResponse(
    val operationId: String,
    val tagDetected: Boolean,
    val uidHex: String = "",
    val techList: List<String> = emptyList(),
    val ndefPayload: String = "",
    val error: BridgeError? = null
)

interface NFCBridge {
    suspend fun getCapabilities(request: NfcCapabilityRequest): NfcCapabilityResponse
    suspend fun awaitTagRead(request: NfcReadRequest): NfcReadResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// 5. PaymentTerminalBridge Contract
// -----------------------------------------------------------------------------
data class TerminalStatusRequest(
    val operationId: String,
    val paymentMethodCode: String,
    val timeoutMs: Long = 3_000L
)

data class TerminalChargeRequest(
    val operationId: String,
    val idempotencyKey: String,
    val saleId: String,
    val paymentMethodCode: String,
    val amountMinor: Long,
    val currency: String,
    val reference: String = "",
    val rawCardNumber: String? = null,
    val rawCvv: String? = null,
    val timeoutMs: Long = 30_000L
)

data class TerminalRefundRequest(
    val operationId: String,
    val idempotencyKey: String,
    val originalTransactionRef: String,
    val amountMinor: Long,
    val currency: String,
    val reason: String,
    val timeoutMs: Long = 30_000L
)

data class TerminalTransactionResponse(
    val operationId: String,
    val idempotencyKey: String,
    val confirmed: Boolean,
    val status: String,
    val gatewayConfigured: Boolean,
    val externalReference: String = "",
    val message: String = "",
    val error: BridgeError? = null
)

interface PaymentTerminalBridge {
    suspend fun getTerminalStatus(request: TerminalStatusRequest): TerminalTransactionResponse
    suspend fun initiateCharge(request: TerminalChargeRequest): TerminalTransactionResponse
    suspend fun initiateRefund(request: TerminalRefundRequest): TerminalTransactionResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// 6. DeviceManagementBridge Contract
// -----------------------------------------------------------------------------
data class DeviceDiagnosticsRequest(
    val operationId: String,
    val timeoutMs: Long = 3_000L
)

data class ConnectivitySnapshot(
    val online: Boolean,
    val transport: String,
    val metered: Boolean
)

data class HardwareCapabilityMatrix(
    val bluetoothSupported: Boolean,
    val usbHostSupported: Boolean,
    val cameraSupported: Boolean,
    val nfcSupported: Boolean,
    val biometricSupported: Boolean,
    val keystoreSupported: Boolean
)

data class DeviceDiagnosticsResponse(
    val operationId: String,
    val platform: String,
    val deviceModel: String,
    val osVersion: String,
    val appId: String,
    val deviceRegistrationId: String,
    val connectivity: ConnectivitySnapshot,
    val capabilities: HardwareCapabilityMatrix,
    val freeStorageBytes: Long,
    val batteryPercent: Int,
    val error: BridgeError? = null
)

interface DeviceManagementBridge {
    suspend fun getDiagnostics(request: DeviceDiagnosticsRequest): DeviceDiagnosticsResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// 7. BiometricBridge Contract
// -----------------------------------------------------------------------------
data class BiometricCapabilityRequest(
    val operationId: String,
    val timeoutMs: Long = 2_000L
)

data class BiometricCapabilityResponse(
    val operationId: String,
    val biometricHardwareAvailable: Boolean,
    val deviceSecureLockEnabled: Boolean,
    val permissionGranted: Boolean,
    val error: BridgeError? = null
)

data class BiometricAuthRequest(
    val operationId: String,
    val title: String,
    val subtitle: String,
    val allowDeviceCredentialFallback: Boolean = true,
    val timeoutMs: Long = 20_000L
)

data class BiometricAuthResponse(
    val operationId: String,
    val authenticated: Boolean,
    val authMethod: String = "",
    val error: BridgeError? = null
)

interface BiometricBridge {
    suspend fun checkCapabilities(request: BiometricCapabilityRequest): BiometricCapabilityResponse
    suspend fun authenticate(request: BiometricAuthRequest): BiometricAuthResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// 8. BackgroundServiceBridge Contract
// -----------------------------------------------------------------------------
data class SyncScheduleRequest(
    val operationId: String,
    val businessId: String,
    val intervalMinutes: Int = 15,
    val requireUnmeteredNetwork: Boolean = false,
    val timeoutMs: Long = 3_000L
)

data class SyncNowRequest(
    val operationId: String,
    val businessId: String,
    val notifyOnCompletion: Boolean = true,
    val timeoutMs: Long = 10_000L
)

data class SyncStatusResponse(
    val operationId: String,
    val scheduled: Boolean,
    val running: Boolean,
    val pendingQueueCount: Int,
    val lastSyncEpochMs: Long,
    val statusMessage: String,
    val error: BridgeError? = null
)

interface BackgroundServiceBridge {
    suspend fun schedulePeriodicSync(request: SyncScheduleRequest): SyncStatusResponse
    suspend fun triggerImmediateSync(request: SyncNowRequest): SyncStatusResponse
    suspend fun getSyncStatus(operationId: String): SyncStatusResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// 9. NativeStorageBridge Contract
// -----------------------------------------------------------------------------
data class SecureStorageWriteRequest(
    val operationId: String,
    val key: String,
    val plaintextValue: String,
    val timeoutMs: Long = 3_000L
)

data class SecureStorageReadRequest(
    val operationId: String,
    val key: String,
    val timeoutMs: Long = 3_000L
)

data class SecureStorageSealRequest(
    val operationId: String,
    val businessId: String,
    val businessName: String,
    val jsonPayload: String,
    val timeoutMs: Long = 5_000L
)

data class SecureStorageResponse(
    val operationId: String,
    val success: Boolean,
    val value: String? = null,
    val keystoreSummary: String = "",
    val error: BridgeError? = null
)

interface NativeStorageBridge {
    suspend fun writeEncrypted(request: SecureStorageWriteRequest): SecureStorageResponse
    suspend fun readEncrypted(request: SecureStorageReadRequest): SecureStorageResponse
    suspend fun deleteEncrypted(request: SecureStorageReadRequest): SecureStorageResponse
    suspend fun sealBackup(request: SecureStorageSealRequest): SecureStorageResponse
    suspend fun unsealBackup(request: SecureStorageReadRequest): SecureStorageResponse
    fun cancel(operationId: String): Boolean
}

// -----------------------------------------------------------------------------
// Pigeon Wire Channel Constants
// -----------------------------------------------------------------------------
object PigeonChannelNames {
    const val PRINTER_DISCOVER = "dev.flutter.pigeon.universal_pos.PrinterBridge.discoverPrinters"
    const val PRINTER_PRINT = "dev.flutter.pigeon.universal_pos.PrinterBridge.printEscPos"
    const val PRINTER_STATUS = "dev.flutter.pigeon.universal_pos.PrinterBridge.checkStatus"
    const val SCANNER_CAPABILITIES = "dev.flutter.pigeon.universal_pos.ScannerBridge.getCapabilities"
    const val SCANNER_PARSE = "dev.flutter.pigeon.universal_pos.ScannerBridge.parseScannedCode"
    const val CASH_DRAWER_OPEN = "dev.flutter.pigeon.universal_pos.CashDrawerBridge.openDrawer"
    const val CASH_DRAWER_STATUS = "dev.flutter.pigeon.universal_pos.CashDrawerBridge.checkDrawerSupport"
    const val NFC_CAPABILITIES = "dev.flutter.pigeon.universal_pos.NFCBridge.getCapabilities"
    const val NFC_READ = "dev.flutter.pigeon.universal_pos.NFCBridge.awaitTagRead"
    const val PAYMENT_STATUS = "dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.getTerminalStatus"
    const val PAYMENT_CHARGE = "dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.initiateCharge"
    const val PAYMENT_REFUND = "dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.initiateRefund"
    const val DEVICE_DIAGNOSTICS = "dev.flutter.pigeon.universal_pos.DeviceManagementBridge.getDiagnostics"
    const val BIOMETRIC_CAPABILITIES = "dev.flutter.pigeon.universal_pos.BiometricBridge.checkCapabilities"
    const val BIOMETRIC_AUTH = "dev.flutter.pigeon.universal_pos.BiometricBridge.authenticate"
    const val BACKGROUND_SCHEDULE = "dev.flutter.pigeon.universal_pos.BackgroundServiceBridge.schedulePeriodicSync"
    const val BACKGROUND_SYNC_NOW = "dev.flutter.pigeon.universal_pos.BackgroundServiceBridge.triggerImmediateSync"
    const val BACKGROUND_STATUS = "dev.flutter.pigeon.universal_pos.BackgroundServiceBridge.getSyncStatus"
    const val STORAGE_WRITE = "dev.flutter.pigeon.universal_pos.NativeStorageBridge.writeEncrypted"
    const val STORAGE_READ = "dev.flutter.pigeon.universal_pos.NativeStorageBridge.readEncrypted"
    const val STORAGE_DELETE = "dev.flutter.pigeon.universal_pos.NativeStorageBridge.deleteEncrypted"
    const val STORAGE_SEAL_BACKUP = "dev.flutter.pigeon.universal_pos.NativeStorageBridge.sealBackup"
    const val STORAGE_UNSEAL_BACKUP = "dev.flutter.pigeon.universal_pos.NativeStorageBridge.unsealBackup"

    val allChannels: List<String> = listOf(
        PRINTER_DISCOVER, PRINTER_PRINT, PRINTER_STATUS,
        SCANNER_CAPABILITIES, SCANNER_PARSE,
        CASH_DRAWER_OPEN, CASH_DRAWER_STATUS,
        NFC_CAPABILITIES, NFC_READ,
        PAYMENT_STATUS, PAYMENT_CHARGE, PAYMENT_REFUND,
        DEVICE_DIAGNOSTICS,
        BIOMETRIC_CAPABILITIES, BIOMETRIC_AUTH,
        BACKGROUND_SCHEDULE, BACKGROUND_SYNC_NOW, BACKGROUND_STATUS,
        STORAGE_WRITE, STORAGE_READ, STORAGE_DELETE, STORAGE_SEAL_BACKUP, STORAGE_UNSEAL_BACKUP
    )
}
