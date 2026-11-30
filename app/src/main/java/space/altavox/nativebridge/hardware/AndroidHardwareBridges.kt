package space.altavox.nativebridge.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.nfc.NfcAdapter
import android.os.Build
import android.app.KeyguardManager
import androidx.core.content.ContextCompat
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.domain.finance.GatewayConfigStatus
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.domain.finance.PaymentMethod
import space.altavox.domain.finance.PaymentTransactionStatus
import space.altavox.nativebridge.pigeon.BiometricAuthRequest
import space.altavox.nativebridge.pigeon.BiometricAuthResponse
import space.altavox.nativebridge.pigeon.BiometricBridge
import space.altavox.nativebridge.pigeon.BiometricCapabilityRequest
import space.altavox.nativebridge.pigeon.BiometricCapabilityResponse
import space.altavox.nativebridge.pigeon.BridgeDiagnosticEntry
import space.altavox.nativebridge.pigeon.BridgeError
import space.altavox.nativebridge.pigeon.BridgeErrorCode
import space.altavox.nativebridge.pigeon.BridgeOperationCoordinator
import space.altavox.nativebridge.pigeon.CashDrawerBridge
import space.altavox.nativebridge.pigeon.CashDrawerOpenRequest
import space.altavox.nativebridge.pigeon.CashDrawerResponse
import space.altavox.nativebridge.pigeon.CashDrawerStatusRequest
import space.altavox.nativebridge.pigeon.NFCBridge
import space.altavox.nativebridge.pigeon.NfcCapabilityRequest
import space.altavox.nativebridge.pigeon.NfcCapabilityResponse
import space.altavox.nativebridge.pigeon.NfcReadRequest
import space.altavox.nativebridge.pigeon.NfcReadResponse
import space.altavox.nativebridge.pigeon.PaymentTerminalBridge
import space.altavox.nativebridge.pigeon.PrinterBridge
import space.altavox.nativebridge.pigeon.PrinterDescriptor
import space.altavox.nativebridge.pigeon.PrinterDiscoveryRequest
import space.altavox.nativebridge.pigeon.PrinterDiscoveryResponse
import space.altavox.nativebridge.pigeon.PrinterPrintRequest
import space.altavox.nativebridge.pigeon.PrinterPrintResponse
import space.altavox.nativebridge.pigeon.PrinterStatusRequest
import space.altavox.nativebridge.pigeon.PrinterStatusResponse
import space.altavox.nativebridge.pigeon.PrinterTransport
import space.altavox.nativebridge.pigeon.ScannerBridge
import space.altavox.nativebridge.pigeon.ScannerCapabilityRequest
import space.altavox.nativebridge.pigeon.ScannerCapabilityResponse
import space.altavox.nativebridge.pigeon.ScannerParseRequest
import space.altavox.nativebridge.pigeon.ScannerParseResponse
import space.altavox.nativebridge.pigeon.TerminalChargeRequest
import space.altavox.nativebridge.pigeon.TerminalRefundRequest
import space.altavox.nativebridge.pigeon.TerminalStatusRequest
import space.altavox.nativebridge.pigeon.TerminalTransactionResponse
import space.altavox.ui.hardware.ThermalPrinterManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

class AndroidPrinterBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator
) : PrinterBridge {

    override suspend fun discoverPrinters(request: PrinterDiscoveryRequest): PrinterDiscoveryResponse =
        coordinator.execute(
            bridgeName = "PrinterBridge",
            operationId = request.operationId,
            action = "discoverPrinters",
            timeoutMs = request.timeoutMs,
            onError = { err -> PrinterDiscoveryResponse(operationId = request.operationId, error = err) }
        ) {
            withContext(Dispatchers.IO) {
                val found = ThermalPrinterManager.listAvailablePrinters(context).map { dev ->
                    PrinterDescriptor(
                        id = dev.id,
                        name = dev.name,
                        transport = if (dev.transport == "USB") PrinterTransport.USB else PrinterTransport.BLUETOOTH,
                        address = dev.id
                    )
                }
                val btMissing = !ThermalPrinterManager.hasBluetoothPermission(context)
                if (found.isEmpty() && btMissing) {
                    PrinterDiscoveryResponse(
                        operationId = request.operationId,
                        printers = emptyList(),
                        error = BridgeError(
                            code = BridgeErrorCode.PERMISSION_DENIED,
                            message = "Bluetooth permission missing; USB printer scan found 0 printers.",
                            retryable = true
                        )
                    )
                } else {
                    PrinterDiscoveryResponse(operationId = request.operationId, printers = found)
                }
            }
        }

    override suspend fun printEscPos(request: PrinterPrintRequest): PrinterPrintResponse =
        coordinator.execute(
            bridgeName = "PrinterBridge",
            operationId = request.operationId,
            action = "printEscPos",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                PrinterPrintResponse(operationId = request.operationId, confirmed = false, error = err)
            }
        ) {
            if (request.escPosPayload.isEmpty()) {
                return@execute PrinterPrintResponse(
                    operationId = request.operationId,
                    confirmed = false,
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "ESC/POS payload cannot be empty"
                    )
                )
            }

            when (request.transport) {
                PrinterTransport.NETWORK_TCP -> printOverTcp(request)
                PrinterTransport.USB, PrinterTransport.BLUETOOTH -> {
                    if (request.printerId.isBlank()) {
                        return@execute PrinterPrintResponse(
                            operationId = request.operationId,
                            confirmed = false,
                            error = BridgeError(
                                code = BridgeErrorCode.INVALID_ARGUMENT,
                                message = "printerId is required for USB/Bluetooth printing"
                            )
                        )
                    }
                    if (request.transport == PrinterTransport.BLUETOOTH &&
                        !ThermalPrinterManager.hasBluetoothPermission(context)
                    ) {
                        return@execute PrinterPrintResponse(
                            operationId = request.operationId,
                            confirmed = false,
                            error = BridgeError(
                                code = BridgeErrorCode.PERMISSION_DENIED,
                                message = "Bluetooth permission required before printing.",
                                retryable = true
                            )
                        )
                    }
                    val result = ThermalPrinterManager.printEscPos(
                        context = context,
                        deviceId = request.printerId,
                        payload = request.escPosPayload
                    )
                    result.fold(
                        onSuccess = { msg ->
                            PrinterPrintResponse(
                                operationId = request.operationId,
                                confirmed = true,
                                bytesTransferred = request.escPosPayload.size,
                                confirmationMessage = msg
                            )
                        },
                        onFailure = { err ->
                            PrinterPrintResponse(
                                operationId = request.operationId,
                                confirmed = false,
                                error = BridgeError(
                                    code = BridgeErrorCode.DISCONNECTED,
                                    message = err.localizedMessage ?: "Thermal printer delivery failed",
                                    retryable = true
                                )
                            )
                        }
                    )
                }
            }
        }

    private suspend fun printOverTcp(request: PrinterPrintRequest): PrinterPrintResponse =
        withContext(Dispatchers.IO) {
            if (request.networkHost.isBlank() || request.networkPort !in 1..65535) {
                return@withContext PrinterPrintResponse(
                    operationId = request.operationId,
                    confirmed = false,
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "Valid networkHost and TCP port (1-65535) are required"
                    )
                )
            }
            val connectTimeout = request.timeoutMs.coerceIn(500L, 10_000L).toInt()
            runCatching {
                Socket().use { socket ->
                    socket.soTimeout = connectTimeout
                    socket.connect(InetSocketAddress(request.networkHost, request.networkPort), connectTimeout)
                    val out = socket.getOutputStream()
                    out.write(request.escPosPayload)
                    out.flush()
                }
                PrinterPrintResponse(
                    operationId = request.operationId,
                    confirmed = true,
                    bytesTransferred = request.escPosPayload.size,
                    confirmationMessage = "Transferred ${request.escPosPayload.size} bytes to ${request.networkHost}:${request.networkPort}"
                )
            }.getOrElse { ex ->
                PrinterPrintResponse(
                    operationId = request.operationId,
                    confirmed = false,
                    error = BridgeError(
                        code = BridgeErrorCode.DISCONNECTED,
                        message = ex.localizedMessage ?: "TCP printer unreachable",
                        retryable = true
                    )
                )
            }
        }

    @SuppressLint("MissingPermission")
    override suspend fun checkStatus(request: PrinterStatusRequest): PrinterStatusResponse =
        coordinator.execute(
            bridgeName = "PrinterBridge",
            operationId = request.operationId,
            action = "checkStatus",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                PrinterStatusResponse(operationId = request.operationId, connected = false, error = err)
            }
        ) {
            withContext(Dispatchers.IO) {
                when (request.transport) {
                    PrinterTransport.NETWORK_TCP -> {
                        if (request.networkHost.isBlank() || request.networkPort !in 1..65535) {
                            PrinterStatusResponse(
                                operationId = request.operationId,
                                connected = false,
                                error = BridgeError(
                                    code = BridgeErrorCode.INVALID_ARGUMENT,
                                    message = "networkHost/networkPort required"
                                )
                            )
                        } else {
                            val reachable = runCatching {
                                Socket().use { socket ->
                                    socket.connect(
                                        InetSocketAddress(request.networkHost, request.networkPort),
                                        request.timeoutMs.coerceIn(300L, 4_000L).toInt()
                                    )
                                }
                                true
                            }.getOrDefault(false)
                            PrinterStatusResponse(
                                operationId = request.operationId,
                                connected = reachable,
                                paperOk = reachable,
                                statusDetail = if (reachable) "TCP socket reachable" else "TCP endpoint unreachable"
                            )
                        }
                    }
                    PrinterTransport.BLUETOOTH -> {
                        if (!ThermalPrinterManager.hasBluetoothPermission(context)) {
                            PrinterStatusResponse(
                                operationId = request.operationId,
                                connected = false,
                                error = BridgeError(
                                    code = BridgeErrorCode.PERMISSION_DENIED,
                                    message = "Bluetooth connect permission required"
                                )
                            )
                        } else {
                            val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                            val paired = btMgr?.adapter?.bondedDevices?.any {
                                it.address == request.printerId || it.name == request.printerId
                            } == true
                            PrinterStatusResponse(
                                operationId = request.operationId,
                                connected = paired,
                                paperOk = paired,
                                statusDetail = if (paired) "Paired Bluetooth printer present" else "Bluetooth printer not paired"
                            )
                        }
                    }
                    PrinterTransport.USB -> {
                        val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
                        val targetId = request.printerId.removePrefix("USB:").substringBefore(":").toIntOrNull()
                        val attached = usbMgr?.deviceList?.values?.any { it.deviceId == targetId } == true
                        PrinterStatusResponse(
                            operationId = request.operationId,
                            connected = attached,
                            paperOk = attached,
                            statusDetail = if (attached) "USB printer attached" else "USB printer detached"
                        )
                    }
                }
            }
        }

    override fun cancel(operationId: String): Boolean = coordinator.cancelOperation(operationId)
}

class AndroidScannerBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator
) : ScannerBridge {

    override suspend fun getCapabilities(request: ScannerCapabilityRequest): ScannerCapabilityResponse =
        coordinator.execute(
            bridgeName = "ScannerBridge",
            operationId = request.operationId,
            action = "getCapabilities",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                ScannerCapabilityResponse(
                    operationId = request.operationId,
                    cameraAvailable = false,
                    mlKitBarcodeSupported = false,
                    cameraPermissionGranted = false,
                    usbHidScannerAttached = false,
                    error = err
                )
            }
        ) {
            val pm = context.packageManager
            val hasCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
            val cameraGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            val hidAttached = usbMgr?.deviceList?.values?.any { dev ->
                (0 until dev.interfaceCount).any { idx ->
                    dev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_HID
                }
            } == true

            ScannerCapabilityResponse(
                operationId = request.operationId,
                cameraAvailable = hasCamera,
                mlKitBarcodeSupported = true,
                cameraPermissionGranted = cameraGranted,
                usbHidScannerAttached = hidAttached
            )
        }

    override suspend fun parseScannedCode(request: ScannerParseRequest): ScannerParseResponse =
        coordinator.execute(
            bridgeName = "ScannerBridge",
            operationId = request.operationId,
            action = "parseScannedCode",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                ScannerParseResponse(
                    operationId = request.operationId,
                    kind = "ERROR",
                    primaryLookupCode = "",
                    barcode = "",
                    sku = "",
                    productName = "",
                    receiptNumber = "",
                    summaryLabel = "",
                    error = err
                )
            }
        ) {
            if (request.rawPayload.isBlank()) {
                return@execute ScannerParseResponse(
                    operationId = request.operationId,
                    kind = "INVALID",
                    primaryLookupCode = "",
                    barcode = "",
                    sku = "",
                    productName = "",
                    receiptNumber = "",
                    summaryLabel = "Empty payload",
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "Scanned barcode/QR payload must not be blank"
                    )
                )
            }
            val parsed = ScannedCodeParser.parse(request.rawPayload)
            ScannerParseResponse(
                operationId = request.operationId,
                kind = parsed.kind.name,
                primaryLookupCode = parsed.primaryLookupCode,
                barcode = parsed.barcode,
                sku = parsed.sku,
                productName = parsed.name,
                receiptNumber = parsed.receiptNumber,
                summaryLabel = parsed.summaryLabel
            )
        }

    override fun cancel(operationId: String): Boolean = coordinator.cancelOperation(operationId)
}

class AndroidCashDrawerBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator
) : CashDrawerBridge {

    private val printerBridge = AndroidPrinterBridge(context, coordinator)

    override suspend fun openDrawer(request: CashDrawerOpenRequest): CashDrawerResponse =
        coordinator.execute(
            bridgeName = "CashDrawerBridge",
            operationId = request.operationId,
            action = "openDrawer",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                CashDrawerResponse(
                    operationId = request.operationId,
                    supported = false,
                    pulseConfirmed = false,
                    error = err
                )
            }
        ) {
            // ESC p m t1 t2 -> trigger RJ11 cash drawer solenoid pulse
            val pinByte = request.pin.coerceIn(0, 1).toByte()
            val kickCommand = byteArrayOf(0x1B, 0x70, pinByte, 0x19, 0xFA.toByte())
            val printRes = printerBridge.printEscPos(
                PrinterPrintRequest(
                    operationId = "${request.operationId}-kick",
                    printerId = request.printerId,
                    transport = request.transport,
                    escPosPayload = kickCommand,
                    networkHost = request.networkHost,
                    networkPort = request.networkPort,
                    timeoutMs = request.timeoutMs
                )
            )
            if (printRes.confirmed) {
                CashDrawerResponse(
                    operationId = request.operationId,
                    supported = true,
                    pulseConfirmed = true,
                    message = "Cash drawer kick pulse delivered (${printRes.bytesTransferred} bytes)"
                )
            } else {
                CashDrawerResponse(
                    operationId = request.operationId,
                    supported = false,
                    pulseConfirmed = false,
                    message = "Drawer kick pulse was NOT confirmed",
                    error = printRes.error ?: BridgeError(
                        code = BridgeErrorCode.HARDWARE_FAILURE,
                        message = "Failed to send cash drawer kick command"
                    )
                )
            }
        }

    override suspend fun checkDrawerSupport(request: CashDrawerStatusRequest): CashDrawerResponse =
        coordinator.execute(
            bridgeName = "CashDrawerBridge",
            operationId = request.operationId,
            action = "checkDrawerSupport",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                CashDrawerResponse(operationId = request.operationId, supported = false, pulseConfirmed = false, error = err)
            }
        ) {
            val status = printerBridge.checkStatus(
                PrinterStatusRequest(
                    operationId = "${request.operationId}-status",
                    printerId = request.printerId,
                    transport = request.transport,
                    timeoutMs = request.timeoutMs
                )
            )
            CashDrawerResponse(
                operationId = request.operationId,
                supported = status.connected,
                pulseConfirmed = false,
                message = status.statusDetail,
                error = status.error
            )
        }

    override fun cancel(operationId: String): Boolean = coordinator.cancelOperation(operationId)
}

class AndroidNfcBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator
) : NFCBridge {

    @Volatile
    private var pendingTagWaiter: CompletableDeferred<NfcReadResponse>? = null

    fun submitDiscoveredTag(uidHex: String, techList: List<String>, ndefPayload: String = "") {
        val waiter = pendingTagWaiter ?: return
        waiter.complete(
            NfcReadResponse(
                operationId = "",
                tagDetected = true,
                uidHex = uidHex,
                techList = techList,
                ndefPayload = ndefPayload
            )
        )
    }

    override suspend fun getCapabilities(request: NfcCapabilityRequest): NfcCapabilityResponse =
        coordinator.execute(
            bridgeName = "NFCBridge",
            operationId = request.operationId,
            action = "getCapabilities",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                NfcCapabilityResponse(
                    operationId = request.operationId,
                    hardwarePresent = false,
                    nfcEnabled = false,
                    permissionDeclared = false,
                    error = err
                )
            }
        ) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NFC
            ) == PackageManager.PERMISSION_GRANTED
            val adapter = NfcAdapter.getDefaultAdapter(context)
            NfcCapabilityResponse(
                operationId = request.operationId,
                hardwarePresent = adapter != null,
                nfcEnabled = adapter?.isEnabled == true,
                permissionDeclared = hasPerm
            )
        }

    override suspend fun awaitTagRead(request: NfcReadRequest): NfcReadResponse =
        coordinator.execute(
            bridgeName = "NFCBridge",
            operationId = request.operationId,
            action = "awaitTagRead",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                pendingTagWaiter = null
                NfcReadResponse(operationId = request.operationId, tagDetected = false, error = err)
            }
        ) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NFC
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPerm) {
                return@execute NfcReadResponse(
                    operationId = request.operationId,
                    tagDetected = false,
                    error = BridgeError(
                        code = BridgeErrorCode.PERMISSION_DENIED,
                        message = "NFC permission not granted"
                    )
                )
            }
            val adapter = NfcAdapter.getDefaultAdapter(context)
            if (adapter == null) {
                return@execute NfcReadResponse(
                    operationId = request.operationId,
                    tagDetected = false,
                    error = BridgeError(
                        code = BridgeErrorCode.UNSUPPORTED,
                        message = "Device has no NFC controller"
                    )
                )
            }
            if (!adapter.isEnabled) {
                return@execute NfcReadResponse(
                    operationId = request.operationId,
                    tagDetected = false,
                    error = BridgeError(
                        code = BridgeErrorCode.NOT_CONFIGURED,
                        message = "NFC is disabled in Android settings"
                    )
                )
            }
            val deferred = CompletableDeferred<NfcReadResponse>()
            pendingTagWaiter = deferred
            try {
                val read = deferred.await()
                read.copy(operationId = request.operationId)
            } finally {
                if (pendingTagWaiter === deferred) pendingTagWaiter = null
            }
        }

    override fun cancel(operationId: String): Boolean {
        pendingTagWaiter?.cancel()
        pendingTagWaiter = null
        return coordinator.cancelOperation(operationId)
    }
}

class AndroidPaymentTerminalBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator,
    private val connectivityProvider: () -> Boolean
) : PaymentTerminalBridge {

    private data class IdempotentRecord(
        val fingerprint: String,
        val response: TerminalTransactionResponse
    )

    private val idempotencyStore = ConcurrentHashMap<String, IdempotentRecord>()

    override suspend fun getTerminalStatus(request: TerminalStatusRequest): TerminalTransactionResponse =
        coordinator.execute(
            bridgeName = "PaymentTerminalBridge",
            operationId = request.operationId,
            action = "getTerminalStatus",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = "",
                    confirmed = false,
                    status = "ERROR",
                    gatewayConfigured = false,
                    error = err
                )
            }
        ) {
            val method = runCatching { PaymentMethod.valueOf(request.paymentMethodCode.uppercase()) }.getOrNull()
                ?: return@execute TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = "",
                    confirmed = false,
                    status = "INVALID",
                    gatewayConfigured = false,
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "Unsupported payment method: ${request.paymentMethodCode}"
                    )
                )
            val adapter = PaymentGatewayRegistry.adapterFor(method)
            val configured = adapter.configStatus != GatewayConfigStatus.NOT_CONFIGURED
            TerminalTransactionResponse(
                operationId = request.operationId,
                idempotencyKey = "",
                confirmed = false,
                status = adapter.configStatus.name,
                gatewayConfigured = configured,
                message = "${method.label} adapter status: ${adapter.configStatus.name}"
            )
        }

    override suspend fun initiateCharge(request: TerminalChargeRequest): TerminalTransactionResponse =
        coordinator.execute(
            bridgeName = "PaymentTerminalBridge",
            operationId = request.operationId,
            action = "initiateCharge",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = request.idempotencyKey,
                    confirmed = false,
                    status = "FAILED",
                    gatewayConfigured = false,
                    error = err
                )
            }
        ) {
            // Strict PCI/security boundary: never process or store raw PAN or CVV.
            if (!request.rawCardNumber.isNullOrBlank() || !request.rawCvv.isNullOrBlank()) {
                val secErr = BridgeError(
                    code = BridgeErrorCode.SECURITY_VIOLATION,
                    message = "Raw card PAN/CVV prohibited. Use certified external EMV/NFC terminal tokenization only."
                )
                coordinator.recordDirect(
                    BridgeDiagnosticEntry(
                        timestampEpochMs = System.currentTimeMillis(),
                        bridgeName = "PaymentTerminalBridge",
                        operationId = request.operationId,
                        action = "initiateCharge_PCI_BLOCK",
                        durationMs = 0L,
                        success = false,
                        errorCode = BridgeErrorCode.SECURITY_VIOLATION,
                        message = secErr.message
                    )
                )
                return@execute TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = request.idempotencyKey,
                    confirmed = false,
                    status = "BLOCKED_PCI",
                    gatewayConfigured = false,
                    error = secErr
                )
            }

            if (request.idempotencyKey.isBlank() || request.saleId.isBlank() || request.amountMinor <= 0L) {
                return@execute TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = request.idempotencyKey,
                    confirmed = false,
                    status = "INVALID",
                    gatewayConfigured = false,
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "idempotencyKey, saleId, and positive amountMinor are required"
                    )
                )
            }

            val fingerprint = "${request.saleId}|${request.paymentMethodCode.uppercase()}|${request.amountMinor}|${request.currency.uppercase()}"
            val existing = idempotencyStore[request.idempotencyKey]
            if (existing != null) {
                return@execute if (existing.fingerprint != fingerprint) {
                    TerminalTransactionResponse(
                        operationId = request.operationId,
                        idempotencyKey = request.idempotencyKey,
                        confirmed = false,
                        status = "IDEMPOTENCY_CONFLICT",
                        gatewayConfigured = false,
                        error = BridgeError(
                            code = BridgeErrorCode.IDEMPOTENCY_CONFLICT,
                            message = "idempotencyKey already used with conflicting transaction payload"
                        )
                    )
                } else {
                    existing.response.copy(
                        operationId = request.operationId,
                        message = "[Idempotent Replay] ${existing.response.message}"
                    )
                }
            }

            val method = runCatching { PaymentMethod.valueOf(request.paymentMethodCode.uppercase()) }.getOrNull()
                ?: return@execute TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = request.idempotencyKey,
                    confirmed = false,
                    status = "INVALID",
                    gatewayConfigured = false,
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "Unknown paymentMethodCode: ${request.paymentMethodCode}"
                    )
                )

            val isOffline = !connectivityProvider()
            val adapter = PaymentGatewayRegistry.adapterFor(method)
            val result = adapter.initiatePayment(
                saleId = request.saleId,
                amountMinor = request.amountMinor,
                reference = request.reference,
                isOffline = isOffline
            )
            val confirmed = result.txStatus == PaymentTransactionStatus.SUCCESS
            val response = TerminalTransactionResponse(
                operationId = request.operationId,
                idempotencyKey = request.idempotencyKey,
                confirmed = confirmed,
                status = result.status,
                gatewayConfigured = result.gatewayConfigured,
                externalReference = result.providerRef,
                message = result.message,
                error = if (!result.gatewayConfigured) {
                    BridgeError(
                        code = BridgeErrorCode.NOT_CONFIGURED,
                        message = result.message,
                        retryable = true
                    )
                } else null
            )
            idempotencyStore[request.idempotencyKey] = IdempotentRecord(fingerprint, response)
            response
        }

    override suspend fun initiateRefund(request: TerminalRefundRequest): TerminalTransactionResponse =
        coordinator.execute(
            bridgeName = "PaymentTerminalBridge",
            operationId = request.operationId,
            action = "initiateRefund",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = request.idempotencyKey,
                    confirmed = false,
                    status = "FAILED",
                    gatewayConfigured = false,
                    error = err
                )
            }
        ) {
            if (request.idempotencyKey.isBlank() ||
                request.originalTransactionRef.isBlank() ||
                request.amountMinor <= 0L
            ) {
                return@execute TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = request.idempotencyKey,
                    confirmed = false,
                    status = "INVALID",
                    gatewayConfigured = false,
                    error = BridgeError(
                        code = BridgeErrorCode.INVALID_ARGUMENT,
                        message = "idempotencyKey, originalTransactionRef, and positive amountMinor are required"
                    )
                )
            }
            val fingerprint = "REFUND|${request.originalTransactionRef}|${request.amountMinor}|${request.currency}"
            val existing = idempotencyStore[request.idempotencyKey]
            if (existing != null) {
                return@execute if (existing.fingerprint != fingerprint) {
                    TerminalTransactionResponse(
                        operationId = request.operationId,
                        idempotencyKey = request.idempotencyKey,
                        confirmed = false,
                        status = "IDEMPOTENCY_CONFLICT",
                        gatewayConfigured = false,
                        error = BridgeError(
                            code = BridgeErrorCode.IDEMPOTENCY_CONFLICT,
                            message = "Refund idempotencyKey conflicts with prior transaction"
                        )
                    )
                } else {
                    existing.response.copy(operationId = request.operationId)
                }
            }

            // Cash local refunds confirm immediately; external gateway refunds stay pending verification.
            val isCashLocal = request.originalTransactionRef.startsWith("CASH-", ignoreCase = true)
            val response = if (isCashLocal) {
                TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = request.idempotencyKey,
                    confirmed = true,
                    status = "REVERSED",
                    gatewayConfigured = true,
                    externalReference = "RF-${request.originalTransactionRef}",
                    message = "Local cash drawer refund recorded"
                )
            } else {
                TerminalTransactionResponse(
                    operationId = request.operationId,
                    idempotencyKey = request.idempotencyKey,
                    confirmed = false,
                    status = "PENDING_VERIFICATION",
                    gatewayConfigured = false,
                    externalReference = "RF-${request.originalTransactionRef}",
                    message = "External gateway refund queued; gateway callback verification required.",
                    error = BridgeError(
                        code = BridgeErrorCode.NOT_CONFIGURED,
                        message = "External payment gateway refund webhook not configured",
                        retryable = true
                    )
                )
            }
            idempotencyStore[request.idempotencyKey] = IdempotentRecord(fingerprint, response)
            response
        }

    override fun cancel(operationId: String): Boolean = coordinator.cancelOperation(operationId)
}

class AndroidBiometricBridge(
    private val context: Context,
    private val coordinator: BridgeOperationCoordinator
) : BiometricBridge {

    @Volatile
    private var promptHandler: (suspend (BiometricAuthRequest) -> BiometricAuthResponse)? = null

    fun registerPromptHandler(handler: suspend (BiometricAuthRequest) -> BiometricAuthResponse) {
        promptHandler = handler
    }

    fun clearPromptHandler() {
        promptHandler = null
    }

    override suspend fun checkCapabilities(request: BiometricCapabilityRequest): BiometricCapabilityResponse =
        coordinator.execute(
            bridgeName = "BiometricBridge",
            operationId = request.operationId,
            action = "checkCapabilities",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                BiometricCapabilityResponse(
                    operationId = request.operationId,
                    biometricHardwareAvailable = false,
                    deviceSecureLockEnabled = false,
                    permissionGranted = false,
                    error = err
                )
            }
        ) {
            val permissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.USE_BIOMETRIC
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
            val hardwareAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bm = context.getSystemService(BiometricManager::class.java)
                val status = bm?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                status == BiometricManager.BIOMETRIC_SUCCESS ||
                    status == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED
            } else {
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
            }
            val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            val deviceSecure = keyguard?.isDeviceSecure == true

            BiometricCapabilityResponse(
                operationId = request.operationId,
                biometricHardwareAvailable = hardwareAvailable,
                deviceSecureLockEnabled = deviceSecure,
                permissionGranted = permissionGranted
            )
        }

    override suspend fun authenticate(request: BiometricAuthRequest): BiometricAuthResponse =
        coordinator.execute(
            bridgeName = "BiometricBridge",
            operationId = request.operationId,
            action = "authenticate",
            timeoutMs = request.timeoutMs,
            onError = { err ->
                BiometricAuthResponse(operationId = request.operationId, authenticated = false, error = err)
            }
        ) {
            val caps = checkCapabilities(BiometricCapabilityRequest(operationId = "${request.operationId}-caps"))
            if (!caps.permissionGranted) {
                return@execute BiometricAuthResponse(
                    operationId = request.operationId,
                    authenticated = false,
                    error = BridgeError(
                        code = BridgeErrorCode.PERMISSION_DENIED,
                        message = "USE_BIOMETRIC permission not granted"
                    )
                )
            }
            if (!caps.biometricHardwareAvailable && !caps.deviceSecureLockEnabled) {
                return@execute BiometricAuthResponse(
                    operationId = request.operationId,
                    authenticated = false,
                    error = BridgeError(
                        code = BridgeErrorCode.UNSUPPORTED,
                        message = "No biometric sensor or device PIN/pattern lock configured"
                    )
                )
            }
            val handler = promptHandler ?: return@execute BiometricAuthResponse(
                operationId = request.operationId,
                authenticated = false,
                error = BridgeError(
                    code = BridgeErrorCode.NOT_CONFIGURED,
                    message = "BiometricPrompt requires an active FragmentActivity prompt host"
                )
            )
            handler(request)
        }

    override fun cancel(operationId: String): Boolean = coordinator.cancelOperation(operationId)
}
