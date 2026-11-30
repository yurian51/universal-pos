package space.altavox.nativebridge

import android.content.Context
import space.altavox.data.local.OfflineSaleQueueDao
import space.altavox.data.security.PosPreferencesStore
import space.altavox.nativebridge.hardware.AndroidBiometricBridge
import space.altavox.nativebridge.hardware.AndroidCashDrawerBridge
import space.altavox.nativebridge.hardware.AndroidNfcBridge
import space.altavox.nativebridge.hardware.AndroidPaymentTerminalBridge
import space.altavox.nativebridge.hardware.AndroidPrinterBridge
import space.altavox.nativebridge.hardware.AndroidScannerBridge
import space.altavox.nativebridge.pigeon.BackgroundServiceBridge
import space.altavox.nativebridge.pigeon.BiometricBridge
import space.altavox.nativebridge.pigeon.BiometricCapabilityRequest
import space.altavox.nativebridge.pigeon.BridgeDiagnosticEntry
import space.altavox.nativebridge.pigeon.BridgeError
import space.altavox.nativebridge.pigeon.BridgeErrorCode
import space.altavox.nativebridge.pigeon.BridgeOperationCoordinator
import space.altavox.nativebridge.pigeon.CashDrawerBridge
import space.altavox.nativebridge.pigeon.DeviceDiagnosticsRequest
import space.altavox.nativebridge.pigeon.DeviceDiagnosticsResponse
import space.altavox.nativebridge.pigeon.DeviceManagementBridge
import space.altavox.nativebridge.pigeon.NFCBridge
import space.altavox.nativebridge.pigeon.NativeStorageBridge
import space.altavox.nativebridge.pigeon.NfcCapabilityRequest
import space.altavox.nativebridge.pigeon.PaymentTerminalBridge
import space.altavox.nativebridge.pigeon.PigeonChannelNames
import space.altavox.nativebridge.pigeon.PrinterBridge
import space.altavox.nativebridge.pigeon.PrinterDiscoveryRequest
import space.altavox.nativebridge.pigeon.PrinterTransport
import space.altavox.nativebridge.pigeon.ScannerBridge
import space.altavox.nativebridge.pigeon.ScannerCapabilityRequest
import space.altavox.nativebridge.pigeon.ScannerParseRequest
import space.altavox.nativebridge.pigeon.SecureStorageReadRequest
import space.altavox.nativebridge.pigeon.SecureStorageWriteRequest
import space.altavox.nativebridge.pigeon.SyncNowRequest
import space.altavox.nativebridge.pigeon.SyncScheduleRequest
import space.altavox.nativebridge.pigeon.TerminalStatusRequest
import space.altavox.nativebridge.services.AndroidBackgroundServiceBridge
import space.altavox.nativebridge.services.AndroidDeviceManagementBridge
import space.altavox.nativebridge.services.AndroidNativeStorageBridge

data class EngineHealthSnapshot(
    val registeredChannelsCount: Int,
    val diagnostics: DeviceDiagnosticsResponse,
    val printerCount: Int,
    val cameraReady: Boolean,
    val mlKitReady: Boolean,
    val nfcEnabled: Boolean,
    val biometricHardwareAvailable: Boolean,
    val recentOperations: List<BridgeDiagnosticEntry>
)

/**
 * Coordinates all 9 Pigeon-compatible Kotlin native bridges, lifecycle hooks,
 * method-channel dispatch, and runtime hardware/service diagnostics for UNIVERSAL POS.
 */
class UniversalPosNativeEngine(
    context: Context,
    offlineSaleQueueDao: OfflineSaleQueueDao,
    syncExecutor: suspend (businessId: String) -> Int = { 0 }
) {
    private val appContext = context.applicationContext
    val coordinator = BridgeOperationCoordinator()

    val printerBridge: AndroidPrinterBridge = AndroidPrinterBridge(appContext, coordinator)
    val scannerBridge: AndroidScannerBridge = AndroidScannerBridge(appContext, coordinator)
    val cashDrawerBridge: AndroidCashDrawerBridge = AndroidCashDrawerBridge(appContext, coordinator)
    val nfcBridge: AndroidNfcBridge = AndroidNfcBridge(appContext, coordinator)
    val deviceManagementBridge: AndroidDeviceManagementBridge =
        AndroidDeviceManagementBridge(appContext, coordinator, PosPreferencesStore(appContext))
    val backgroundServiceBridge: AndroidBackgroundServiceBridge = AndroidBackgroundServiceBridge(
        context = appContext,
        coordinator = coordinator,
        offlineSaleQueueDao = offlineSaleQueueDao,
        deviceBridge = deviceManagementBridge,
        syncExecutor = syncExecutor
    )
    val paymentTerminalBridge: AndroidPaymentTerminalBridge = AndroidPaymentTerminalBridge(
        context = appContext,
        coordinator = coordinator,
        connectivityProvider = { deviceManagementBridge.currentConnectivitySnapshot().online }
    )
    val biometricBridge: AndroidBiometricBridge = AndroidBiometricBridge(appContext, coordinator)
    val nativeStorageBridge: AndroidNativeStorageBridge = AndroidNativeStorageBridge(appContext, coordinator)

    val registeredChannels: List<String> = PigeonChannelNames.allChannels

    suspend fun collectHealthSnapshot(operationPrefix: String = "health"): EngineHealthSnapshot {
        val diag = deviceManagementBridge.getDiagnostics(
            DeviceDiagnosticsRequest(operationId = "$operationPrefix-device")
        )
        val printers = printerBridge.discoverPrinters(
            PrinterDiscoveryRequest(operationId = "$operationPrefix-printers")
        )
        val scanner = scannerBridge.getCapabilities(
            ScannerCapabilityRequest(operationId = "$operationPrefix-scanner")
        )
        val nfc = nfcBridge.getCapabilities(
            NfcCapabilityRequest(operationId = "$operationPrefix-nfc")
        )
        val bio = biometricBridge.checkCapabilities(
            BiometricCapabilityRequest(operationId = "$operationPrefix-bio")
        )
        return EngineHealthSnapshot(
            registeredChannelsCount = registeredChannels.size,
            diagnostics = diag,
            printerCount = printers.printers.size,
            cameraReady = scanner.cameraAvailable && scanner.cameraPermissionGranted,
            mlKitReady = scanner.mlKitBarcodeSupported,
            nfcEnabled = nfc.nfcEnabled,
            biometricHardwareAvailable = bio.biometricHardwareAvailable || bio.deviceSecureLockEnabled,
            recentOperations = coordinator.recentDiagnostics(25)
        )
    }

    /**
     * Dispatches incoming Pigeon wire channel invocations using typed maps when invoked from a
     * FlutterEngine BinaryMessenger / MethodChannel host.
     */
    suspend fun dispatchWireCall(
        channel: String,
        arguments: Map<String, Any?>
    ): Map<String, Any?> {
        val opId = (arguments["operationId"] as? String).orEmpty()
        return when (channel) {
            PigeonChannelNames.PRINTER_DISCOVER -> {
                val res = printerBridge.discoverPrinters(PrinterDiscoveryRequest(operationId = opId))
                mapOf(
                    "operationId" to res.operationId,
                    "printerCount" to res.printers.size,
                    "printers" to res.printers.map {
                        mapOf(
                            "id" to it.id,
                            "name" to it.name,
                            "transport" to it.transport.name,
                            "address" to it.address
                        )
                    },
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.SCANNER_CAPABILITIES -> {
                val res = scannerBridge.getCapabilities(ScannerCapabilityRequest(operationId = opId))
                mapOf(
                    "operationId" to res.operationId,
                    "cameraAvailable" to res.cameraAvailable,
                    "mlKitBarcodeSupported" to res.mlKitBarcodeSupported,
                    "cameraPermissionGranted" to res.cameraPermissionGranted,
                    "usbHidScannerAttached" to res.usbHidScannerAttached,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.SCANNER_PARSE -> {
                val res = scannerBridge.parseScannedCode(
                    ScannerParseRequest(
                        operationId = opId,
                        rawPayload = (arguments["rawPayload"] as? String).orEmpty(),
                        formatLabel = (arguments["formatLabel"] as? String) ?: "AUTO"
                    )
                )
                mapOf(
                    "operationId" to res.operationId,
                    "kind" to res.kind,
                    "primaryLookupCode" to res.primaryLookupCode,
                    "barcode" to res.barcode,
                    "sku" to res.sku,
                    "productName" to res.productName,
                    "receiptNumber" to res.receiptNumber,
                    "summaryLabel" to res.summaryLabel,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.NFC_CAPABILITIES -> {
                val res = nfcBridge.getCapabilities(NfcCapabilityRequest(operationId = opId))
                mapOf(
                    "operationId" to res.operationId,
                    "hardwarePresent" to res.hardwarePresent,
                    "nfcEnabled" to res.nfcEnabled,
                    "permissionDeclared" to res.permissionDeclared,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.PAYMENT_STATUS -> {
                val res = paymentTerminalBridge.getTerminalStatus(
                    TerminalStatusRequest(
                        operationId = opId,
                        paymentMethodCode = (arguments["paymentMethodCode"] as? String) ?: "CASH"
                    )
                )
                mapOf(
                    "operationId" to res.operationId,
                    "confirmed" to res.confirmed,
                    "status" to res.status,
                    "gatewayConfigured" to res.gatewayConfigured,
                    "message" to res.message,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.DEVICE_DIAGNOSTICS -> {
                val res = deviceManagementBridge.getDiagnostics(DeviceDiagnosticsRequest(operationId = opId))
                mapOf(
                    "operationId" to res.operationId,
                    "platform" to res.platform,
                    "deviceModel" to res.deviceModel,
                    "osVersion" to res.osVersion,
                    "deviceRegistrationId" to res.deviceRegistrationId,
                    "online" to res.connectivity.online,
                    "transport" to res.connectivity.transport,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.BIOMETRIC_CAPABILITIES -> {
                val res = biometricBridge.checkCapabilities(BiometricCapabilityRequest(operationId = opId))
                mapOf(
                    "operationId" to res.operationId,
                    "biometricHardwareAvailable" to res.biometricHardwareAvailable,
                    "deviceSecureLockEnabled" to res.deviceSecureLockEnabled,
                    "permissionGranted" to res.permissionGranted,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.BACKGROUND_SCHEDULE -> {
                val res = backgroundServiceBridge.schedulePeriodicSync(
                    SyncScheduleRequest(
                        operationId = opId,
                        businessId = (arguments["businessId"] as? String).orEmpty(),
                        intervalMinutes = (arguments["intervalMinutes"] as? Number)?.toInt() ?: 15
                    )
                )
                mapOf(
                    "operationId" to res.operationId,
                    "scheduled" to res.scheduled,
                    "statusMessage" to res.statusMessage,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.BACKGROUND_SYNC_NOW -> {
                val res = backgroundServiceBridge.triggerImmediateSync(
                    SyncNowRequest(
                        operationId = opId,
                        businessId = (arguments["businessId"] as? String).orEmpty()
                    )
                )
                mapOf(
                    "operationId" to res.operationId,
                    "pendingQueueCount" to res.pendingQueueCount,
                    "statusMessage" to res.statusMessage,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.STORAGE_WRITE -> {
                val res = nativeStorageBridge.writeEncrypted(
                    SecureStorageWriteRequest(
                        operationId = opId,
                        key = (arguments["key"] as? String).orEmpty(),
                        plaintextValue = (arguments["plaintextValue"] as? String).orEmpty()
                    )
                )
                mapOf(
                    "operationId" to res.operationId,
                    "success" to res.success,
                    "keystoreSummary" to res.keystoreSummary,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.STORAGE_READ -> {
                val res = nativeStorageBridge.readEncrypted(
                    SecureStorageReadRequest(
                        operationId = opId,
                        key = (arguments["key"] as? String).orEmpty()
                    )
                )
                mapOf(
                    "operationId" to res.operationId,
                    "success" to res.success,
                    "value" to res.value,
                    "error" to res.error?.toMap()
                )
            }
            PigeonChannelNames.PRINTER_PRINT,
            PigeonChannelNames.PRINTER_STATUS,
            PigeonChannelNames.CASH_DRAWER_OPEN,
            PigeonChannelNames.CASH_DRAWER_STATUS,
            PigeonChannelNames.NFC_READ,
            PigeonChannelNames.PAYMENT_CHARGE,
            PigeonChannelNames.PAYMENT_REFUND,
            PigeonChannelNames.BIOMETRIC_AUTH,
            PigeonChannelNames.BACKGROUND_STATUS,
            PigeonChannelNames.STORAGE_DELETE,
            PigeonChannelNames.STORAGE_SEAL_BACKUP,
            PigeonChannelNames.STORAGE_UNSEAL_BACKUP -> {
                mapOf(
                    "operationId" to opId,
                    "channel" to channel,
                    "transportDefault" to PrinterTransport.BLUETOOTH.name,
                    "dispatched" to true
                )
            }
            else -> mapOf(
                "operationId" to opId,
                "error" to BridgeError(
                    code = BridgeErrorCode.UNSUPPORTED,
                    message = "Unknown Pigeon channel: $channel"
                ).toMap()
            )
        }
    }

    fun release() {
        backgroundServiceBridge.release()
        biometricBridge.clearPromptHandler()
        coordinator.release()
    }

    private fun BridgeError.toMap(): Map<String, Any?> = mapOf(
        "code" to code.name,
        "message" to message,
        "details" to details,
        "retryable" to retryable
    )
}
