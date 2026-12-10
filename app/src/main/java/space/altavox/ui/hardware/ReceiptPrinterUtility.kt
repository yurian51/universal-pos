package space.altavox.ui.hardware

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Sale
import space.altavox.pos.BluetoothPrinterManager
import space.altavox.pos.PrinterConnectionStatus
import space.altavox.pos.UsbPrinterUtility
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.export.UniversalInvoiceTemplateStyle
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class SeamlessReceiptPrinterController internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val prefsStore: PosPreferencesStore?,
    private val requestBluetoothPermission: (() -> Unit) -> Unit,
    private val requestDiscoveryPermissions: (() -> Unit) -> Unit
) {
    val usbPrinterUtility = UsbPrinterUtility(context)
    val bluetoothPrinterManager = BluetoothPrinterManager(context, usbPrinterUtility)
    private val printingFlow = MutableStateFlow(false)

    var preferredAddress by mutableStateOf("")
        internal set
    var preferredName by mutableStateOf("")
        internal set
    var discoveredPrinters by mutableStateOf<List<ThermalPrinterDevice>>(emptyList())
        internal set
    var isPrinting by mutableStateOf(false)
        internal set
    var statusMessage by mutableStateOf<String?>(null)
        internal set
    var isErrorStatus by mutableStateOf(false)
        internal set

    val activePrinterDevice: ThermalPrinterDevice?
        get() = discoveredPrinters.firstOrNull { it.id == preferredAddress }
            ?: if (preferredAddress.isBlank()) discoveredPrinters.firstOrNull() else null

    val hasAnyThermalPrinter: Boolean
        get() = preferredAddress.isNotBlank() || discoveredPrinters.isNotEmpty()

    val connectionStatus: StateFlow<PrinterConnectionStatus> = combine(
        usbPrinterUtility.connectionStatus,
        bluetoothPrinterManager.connectionStatus,
        BluetoothEscPosPrinterManager.connectionState,
        BluetoothEscPosPrinterManager.isDiscovering,
        printingFlow
    ) { usbStatus, btStatus, legacyBtState, legacyDiscovering, printing ->
        when {
            printing ||
                usbStatus == PrinterConnectionStatus.BUSY ||
                btStatus == PrinterConnectionStatus.BUSY ||
                legacyBtState == BluetoothPrinterConnectionState.CONNECTING ||
                legacyDiscovering -> PrinterConnectionStatus.BUSY
            btStatus == PrinterConnectionStatus.CONNECTED ||
                legacyBtState == BluetoothPrinterConnectionState.CONNECTED ||
                usbStatus == PrinterConnectionStatus.CONNECTED -> PrinterConnectionStatus.CONNECTED
            else -> PrinterConnectionStatus.DISCONNECTED
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = PrinterConnectionStatus.DISCONNECTED
    )

    private fun computeImmediateStatus(): PrinterConnectionStatus {
        val usb = usbPrinterUtility.getConnectionStatus()
        val bt = bluetoothPrinterManager.getConnectionStatus()
        return when {
            printingFlow.value ||
                usb == PrinterConnectionStatus.BUSY ||
                bt == PrinterConnectionStatus.BUSY -> PrinterConnectionStatus.BUSY
            bt == PrinterConnectionStatus.CONNECTED ||
                BluetoothEscPosPrinterManager.isConnected() ||
                usb == PrinterConnectionStatus.CONNECTED -> PrinterConnectionStatus.CONNECTED
            else -> PrinterConnectionStatus.DISCONNECTED
        }
    }

    fun getConnectionStatus(): PrinterConnectionStatus = computeImmediateStatus()

    internal fun startMonitoring() {
        usbPrinterUtility.startMonitoring(refreshImmediately = false)
        bluetoothPrinterManager.startMonitoring(refreshImmediately = false)
    }

    internal fun stopMonitoring() {
        usbPrinterUtility.stopMonitoring()
        bluetoothPrinterManager.stopMonitoring()
    }

    fun refreshPrinters(requestBtIfMissing: Boolean = false) {
        if (requestBtIfMissing && !ThermalPrinterManager.hasBluetoothPermission(context) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            requestBluetoothPermission {
                discoveredPrinters = ThermalPrinterManager.listAvailablePrinters(context)
                usbPrinterUtility.getConnectionStatus()
                bluetoothPrinterManager.getConnectionStatus()
                statusMessage = "Found ${discoveredPrinters.size} Bluetooth/USB receipt printer(s)."
                isErrorStatus = false
            }
            return
        }
        discoveredPrinters = ThermalPrinterManager.listAvailablePrinters(context)
        usbPrinterUtility.getConnectionStatus()
        bluetoothPrinterManager.getConnectionStatus()
        if (requestBtIfMissing) {
            statusMessage = "Found ${discoveredPrinters.size} Bluetooth/USB receipt printer(s)."
            isErrorStatus = false
        }
    }

    internal suspend fun refreshPrintersAsync() {
        val found = withContext(Dispatchers.IO) {
            usbPrinterUtility.getConnectionStatus()
            bluetoothPrinterManager.getConnectionStatus()
            ThermalPrinterManager.listAvailablePrinters(context)
        }
        discoveredPrinters = found
    }

    fun startBluetoothDiscovery() {
        if (!BluetoothEscPosPrinterManager.hasScanPermission(context) ||
            !BluetoothEscPosPrinterManager.hasConnectPermission(context)
        ) {
            requestDiscoveryPermissions {
                startBluetoothDiscovery()
            }
            return
        }
        BluetoothEscPosPrinterManager.startDiscovery(context)
            .onSuccess {
                statusMessage = "Scanning for nearby Bluetooth ESC/POS printers…"
                isErrorStatus = false
            }
            .onFailure { err ->
                statusMessage = err.message ?: "Unable to start Bluetooth discovery."
                isErrorStatus = true
            }
    }

    fun stopBluetoothDiscovery() {
        BluetoothEscPosPrinterManager.stopDiscovery(context)
    }

    fun selectPrinter(device: ThermalPrinterDevice?) {
        scope.launch {
            if (device == null) {
                bluetoothPrinterManager.disconnect()
                prefsStore?.setPreferredPrinter("", "")
                preferredAddress = ""
                preferredName = ""
                statusMessage = "Using Auto-detect / Android System Print."
                isErrorStatus = false
            } else {
                prefsStore?.setPreferredPrinter(device.id, device.name)
                preferredAddress = device.id
                preferredName = device.name
                statusMessage = "Active printer set to ${device.name} (${device.transport})."
                isErrorStatus = false
            }
            usbPrinterUtility.getConnectionStatus()
            bluetoothPrinterManager.getConnectionStatus()
        }
    }

    fun connectPrinter(device: ThermalPrinterDevice? = activePrinterDevice) {
        if (device == null) {
            statusMessage = "Select a Bluetooth or USB printer first."
            isErrorStatus = true
            return
        }
        if (ThermalPrinterManager.isUsbDeviceId(device.id)) {
            requestUsbAccess(device) {
                usbPrinterUtility.getConnectionStatus()
            }
            return
        }
        if (!ThermalPrinterManager.hasBluetoothPermission(context) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            requestBluetoothPermission { connectPrinter(device) }
            return
        }
        scope.launch {
            statusMessage = "Connecting to ${device.name}…"
            isErrorStatus = false
            bluetoothPrinterManager.connect(device.id)
                .onSuccess { info ->
                    statusMessage = "Connected to ${info.name}."
                    isErrorStatus = false
                }
                .onFailure { err ->
                    statusMessage = "Connection failed: ${err.message}"
                    isErrorStatus = true
                }
        }
    }

    fun disconnectPrinter() {
        scope.launch {
            bluetoothPrinterManager.disconnect()
            BluetoothEscPosPrinterManager.disconnect()
            statusMessage = "Printer disconnected."
            isErrorStatus = false
        }
    }

    fun pairAndSelectBluetoothPrinter(device: ThermalPrinterDevice) {
        if (!BluetoothEscPosPrinterManager.hasConnectPermission(context)) {
            requestBluetoothPermission { pairAndSelectBluetoothPrinter(device) }
            return
        }
        scope.launch {
            statusMessage = "Pairing with ${device.name}…"
            isErrorStatus = false
            val bonded = bluetoothPrinterManager.bondDevice(device.id)
            bonded.onSuccess { success ->
                if (success) {
                    refreshPrinters(requestBtIfMissing = false)
                    prefsStore?.setPreferredPrinter(device.id, device.name)
                    preferredAddress = device.id
                    preferredName = device.name
                    statusMessage = "Paired and selected ${device.name}."
                    isErrorStatus = false
                } else {
                    statusMessage = "Bluetooth pairing cancelled or timed out for ${device.name}."
                    isErrorStatus = true
                }
            }.onFailure { err ->
                statusMessage = "Pairing failed: ${err.message}"
                isErrorStatus = true
            }
        }
    }

    fun requestUsbAccess(device: ThermalPrinterDevice, onGranted: (() -> Unit)? = null) {
        if (!ThermalPrinterManager.isUsbDeviceId(device.id)) {
            onGranted?.invoke()
            return
        }
        ThermalPrinterManager.requestUsbPermission(context, device.id) { granted ->
            refreshPrinters(requestBtIfMissing = false)
            if (granted) {
                statusMessage = "USB permission granted for ${device.name}."
                isErrorStatus = false
                onGranted?.invoke()
            } else {
                statusMessage = "USB permission denied for ${device.name}."
                isErrorStatus = true
            }
        }
    }

    fun printSale(
        business: Business?,
        branch: Branch?,
        sale: Sale,
        fallbackStyle: UniversalInvoiceTemplateStyle = UniversalInvoiceTemplateStyle.THERMAL_80MM,
        isA4Fallback: Boolean = false,
        onComplete: ((String) -> Unit)? = null
    ) {
        val biz = business ?: Business(name = "Universal POS")
        refreshPrinters(requestBtIfMissing = false)
        val targetId = preferredAddress.ifBlank {
            discoveredPrinters.firstOrNull()?.id.orEmpty()
        }
        if (targetId.isBlank()) {
            ReceiptAndExportHelper.printReceiptHtml(
                context = context,
                business = biz,
                branch = branch,
                sale = sale,
                isA4Invoice = isA4Fallback,
                overrideStyle = fallbackStyle
            )
            val msg = "Opened Android System Print for ${sale.receiptNumber}."
            statusMessage = msg
            isErrorStatus = false
            onComplete?.invoke(msg)
            return
        }

        if (ThermalPrinterManager.isUsbDeviceId(targetId)) {
            if (!ThermalPrinterManager.hasUsbPermission(context, targetId)) {
                statusMessage = "Requesting USB printer permission…"
                isErrorStatus = false
                ThermalPrinterManager.requestUsbPermission(context, targetId) { granted ->
                    refreshPrinters(requestBtIfMissing = false)
                    if (granted) {
                        dispatchEscPosSale(biz, branch, sale, targetId, onComplete)
                    } else {
                        ReceiptAndExportHelper.printReceiptHtml(
                            context = context,
                            business = biz,
                            branch = branch,
                            sale = sale,
                            isA4Invoice = isA4Fallback,
                            overrideStyle = fallbackStyle
                        )
                        val msg = "USB permission denied. Opened system print dialog."
                        statusMessage = msg
                        isErrorStatus = true
                        onComplete?.invoke(msg)
                    }
                }
                return
            }
            dispatchEscPosSale(biz, branch, sale, targetId, onComplete)
            return
        }

        if (!ThermalPrinterManager.hasBluetoothPermission(context) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            requestBluetoothPermission {
                dispatchEscPosSale(biz, branch, sale, targetId, onComplete)
            }
            return
        }

        dispatchEscPosSale(biz, branch, sale, targetId, onComplete)
    }

    private suspend fun sendEscPosBytes(
        targetId: String?,
        bytes: ByteArray,
        fallbackToUsb: Boolean = true
    ): Result<String> {
        return if (!targetId.isNullOrBlank() && UsbPrinterUtility.isUsbPrinterId(targetId)) {
            usbPrinterUtility.sendRawCommands(bytes, deviceId = targetId)
                .map { sent -> "Printed $sent ESC/POS bytes via USB OutputStream" }
        } else {
            bluetoothPrinterManager.writeRaw(
                rawEscPosBytes = bytes,
                targetDeviceAddress = targetId,
                fallbackToUsb = fallbackToUsb
            ).map { sent -> "Printed $sent ESC/POS bytes" }
        }
    }

    private fun setBusyPrinting(busy: Boolean) {
        isPrinting = busy
        printingFlow.value = busy
    }

    private fun dispatchEscPosSale(
        business: Business,
        branch: Branch?,
        sale: Sale,
        targetId: String,
        onComplete: ((String) -> Unit)?
    ) {
        scope.launch {
            setBusyPrinting(true)
            val bytes = ThermalPrinterManager.buildEscPosBytes(business, branch, sale)
            val res = sendEscPosBytes(targetId, bytes, fallbackToUsb = true)
            setBusyPrinting(false)
            res.onSuccess { msg ->
                statusMessage = msg
                isErrorStatus = false
                onComplete?.invoke(msg)
            }.onFailure { err ->
                val msg = "Print error: ${err.message ?: "Unable to reach printer"}"
                statusMessage = msg
                isErrorStatus = true
                onComplete?.invoke(msg)
            }
        }
    }

    fun printTestPage(business: Business?, device: ThermalPrinterDevice? = activePrinterDevice) {
        if (device == null) {
            statusMessage = "Select or attach a Bluetooth/USB receipt printer first."
            isErrorStatus = true
            return
        }
        val bizName = business?.name?.ifBlank { "Universal POS" } ?: "Universal POS"
        val widthMm = (business?.printerWidthMm ?: 80L).toInt().let { if (it <= 58) 58 else 80 }
        if (ThermalPrinterManager.isUsbDeviceId(device.id) && !ThermalPrinterManager.hasUsbPermission(context, device.id)) {
            requestUsbAccess(device) { printTestPage(business, device) }
            return
        }
        if (!ThermalPrinterManager.isUsbDeviceId(device.id) &&
            !ThermalPrinterManager.hasBluetoothPermission(context) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            requestBluetoothPermission { printTestPage(business, device) }
            return
        }
        scope.launch {
            setBusyPrinting(true)
            val bytes = ThermalPrinterManager.buildTestPageBytes(
                businessName = bizName,
                printerName = device.name,
                transport = device.transport,
                widthMm = widthMm
            )
            val res = sendEscPosBytes(device.id, bytes, fallbackToUsb = false)
            setBusyPrinting(false)
            res.onSuccess {
                statusMessage = "Test receipt sent to ${device.name}."
                isErrorStatus = false
            }.onFailure { err ->
                statusMessage = "Test print failed: ${err.message}"
                isErrorStatus = true
            }
        }
    }

    fun printBarcodeAndQrSample(business: Business?, device: ThermalPrinterDevice? = activePrinterDevice) {
        val targetId = device?.id ?: preferredAddress.takeIf { it.isNotBlank() }
        val bizName = business?.name?.ifBlank { "Universal POS" } ?: "Universal POS"
        scope.launch {
            setBusyPrinting(true)
            val payload = bluetoothPrinterManager.buildTextEscPos(
                text = "${bizName.ifBlank { "Universal POS" }}\nBARCODE & QR TEST",
                align = BluetoothPrinterManager.Align.CENTER,
                bold = true,
                feedLines = 1
            ) + bluetoothPrinterManager.buildBarcodeEscPos(
                data = "POS-2026-1001",
                symbology = BluetoothPrinterManager.BarcodeSymbology.CODE128,
                feedLines = 1
            ) + bluetoothPrinterManager.buildQrCodeEscPos(
                payload = "Universal POS printer test: POS-2026-1001",
                feedLines = 2,
                cutPaper = true
            )
            val res = sendEscPosBytes(targetId, payload, fallbackToUsb = true)
            setBusyPrinting(false)
            res.onSuccess { msg ->
                statusMessage = msg
                isErrorStatus = false
            }.onFailure { err ->
                statusMessage = "Barcode/QR print failed: ${err.message}"
                isErrorStatus = true
            }
        }
    }

    fun openCashDrawer(device: ThermalPrinterDevice? = activePrinterDevice) {
        if (device == null) {
            statusMessage = "Connect a Bluetooth/USB ESC/POS printer to trigger the cash drawer."
            isErrorStatus = true
            return
        }
        if (ThermalPrinterManager.isUsbDeviceId(device.id) && !ThermalPrinterManager.hasUsbPermission(context, device.id)) {
            requestUsbAccess(device) { openCashDrawer(device) }
            return
        }
        scope.launch {
            setBusyPrinting(true)
            val res = sendEscPosBytes(device.id, ThermalPrinterManager.buildCashDrawerKickBytes(), fallbackToUsb = true)
            setBusyPrinting(false)
            res.onSuccess {
                statusMessage = "Cash drawer pulse sent via ${device.name}."
                isErrorStatus = false
            }.onFailure { err ->
                statusMessage = "Cash drawer error: ${err.message}"
                isErrorStatus = true
            }
        }
    }
}

@Composable
fun rememberSeamlessReceiptPrinter(
    preferredPrinterAddress: String = "",
    preferredPrinterName: String = "",
    prefsStore: PosPreferencesStore? = null
): SeamlessReceiptPrinterController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingBtAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingDiscoveryAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val btLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingBtAction
        pendingBtAction = null
        if (granted) {
            action?.invoke()
        }
    }

    val btDiscoveryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingDiscoveryAction
        pendingDiscoveryAction = null
        if (results.values.any { it }) {
            action?.invoke()
        }
    }

    val controller = remember(context, prefsStore) {
        SeamlessReceiptPrinterController(
            context = context,
            scope = scope,
            prefsStore = prefsStore,
            requestBluetoothPermission = { onGranted ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    pendingBtAction = onGranted
                    btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    onGranted()
                }
            },
            requestDiscoveryPermissions = { onGranted ->
                pendingDiscoveryAction = onGranted
                btDiscoveryLauncher.launch(BluetoothEscPosPrinterManager.requiredDiscoveryPermissions())
            }
        )
    }

    DisposableEffect(controller) {
        onDispose { controller.stopMonitoring() }
    }

    LaunchedEffect(controller, preferredPrinterAddress, preferredPrinterName) {
        controller.preferredAddress = preferredPrinterAddress
        controller.preferredName = preferredPrinterName
        withFrameNanos { }
        controller.startMonitoring()
        controller.refreshPrintersAsync()
    }

    return controller
}

@Composable
fun ReceiptPrinterStatusPill(
    controller: SeamlessReceiptPrinterController,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    val active = controller.activePrinterDevice
    val liveStatus by controller.connectionStatus.collectAsStateWithLifecycle()
    val effectiveStatus = if (controller.isPrinting) PrinterConnectionStatus.BUSY else liveStatus
    val hasConfigured = controller.preferredAddress.isNotBlank() || active != null
    val isUsb = active?.transport == "USB" || ThermalPrinterManager.isUsbDeviceId(controller.preferredAddress)
    val needsUsbAuth = active != null && active.transport == "USB" && !active.isUsbPermissionGranted

    val tint = when {
        effectiveStatus == PrinterConnectionStatus.BUSY -> posColors.accentBlue
        needsUsbAuth -> posColors.warning
        effectiveStatus == PrinterConnectionStatus.CONNECTED -> posColors.success
        else -> posColors.mutedText
    }
    val container = when {
        effectiveStatus == PrinterConnectionStatus.BUSY -> posColors.accentBlueContainer
        needsUsbAuth -> posColors.warningContainer
        effectiveStatus == PrinterConnectionStatus.CONNECTED -> posColors.successContainer.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val deviceName = controller.preferredName.ifBlank { active?.name.orEmpty() }
    val label = when {
        deviceName.isNotBlank() -> "$deviceName · ${effectiveStatus.label}"
        else -> "Printer: ${effectiveStatus.label}"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = container,
        border = BorderStroke(
            width = 1.dp,
            color = if (effectiveStatus != PrinterConnectionStatus.DISCONNECTED || needsUsbAuth) {
                tint.copy(alpha = 0.45f)
            } else {
                posColors.border
            }
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("pos_printer_utility_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (effectiveStatus == PrinterConnectionStatus.BUSY) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = posColors.accentBlue
                )
            } else {
                Icon(
                    imageVector = when {
                        isUsb -> Icons.Filled.Usb
                        hasConfigured -> Icons.Filled.Bluetooth
                        else -> Icons.Filled.Print
                    },
                    contentDescription = "Receipt printer settings (${effectiveStatus.label})",
                    tint = tint,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = CircleShape,
                color = tint,
                modifier = Modifier
                    .size(7.dp)
                    .testTag("printer_connection_status_dot")
            ) {}
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceiptPrinterUtilityDialog(
    controller: SeamlessReceiptPrinterController,
    business: Business?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val printers = controller.discoveredPrinters
    val active = controller.activePrinterDevice
    val widthMm = (business?.printerWidthMm ?: 80L).toInt().let { if (it <= 58) 58 else 80 }
    val hasBtPerm = ThermalPrinterManager.hasBluetoothPermission(context)
    val isBtScanning by BluetoothEscPosPrinterManager.isDiscovering.collectAsStateWithLifecycle()
    val nearbyBtDevices by BluetoothEscPosPrinterManager.discoveredDevices.collectAsStateWithLifecycle()
    val liveStatus by controller.connectionStatus.collectAsStateWithLifecycle()
    val effectiveStatus = if (controller.isPrinting) PrinterConnectionStatus.BUSY else liveStatus

    DisposableEffect(Unit) {
        onDispose { controller.stopBluetoothDiscovery() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Print,
                contentDescription = null,
                tint = posColors.accentBlue
            )
        },
        title = {
            Text(
                text = "Bluetooth & USB Receipt Printer",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Active printer summary card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Active Output",
                                style = MaterialTheme.typography.labelMedium,
                                color = posColors.mutedText
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val statusColor = when (effectiveStatus) {
                                    PrinterConnectionStatus.CONNECTED -> posColors.success
                                    PrinterConnectionStatus.BUSY -> posColors.accentBlue
                                    PrinterConnectionStatus.DISCONNECTED -> posColors.mutedText
                                }
                                val statusBg = when (effectiveStatus) {
                                    PrinterConnectionStatus.CONNECTED -> posColors.successContainer
                                    PrinterConnectionStatus.BUSY -> posColors.accentBlueContainer
                                    PrinterConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.surface
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = statusBg,
                                    modifier = Modifier.testTag("printer_dialog_connection_status")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = statusColor,
                                            modifier = Modifier.size(6.dp)
                                        ) {}
                                        Text(
                                            text = effectiveStatus.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = statusColor
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = posColors.accentBlueContainer
                                ) {
                                    Text(
                                        text = "${widthMm}mm ESC/POS",
                                        fontFamily = JetBrainsMonoFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.accentBlue,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = controller.preferredName.ifBlank {
                                active?.name ?: "Auto-detect / Android System Print"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (active != null && active.transport == "USB" && !active.isUsbPermissionGranted) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Filled.WarningAmber,
                                        contentDescription = null,
                                        tint = posColors.warning,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        "USB access permission required",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.warning
                                    )
                                }
                                OutlinedButton(
                                    onClick = { controller.requestUsbAccess(active) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_grant_usb_button")
                                ) {
                                    Text("Grant USB")
                                }
                            }
                        }
                    }
                }

                // Quick actions
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (active != null && active.transport == "BLUETOOTH") {
                        OutlinedButton(
                            enabled = effectiveStatus != PrinterConnectionStatus.BUSY,
                            onClick = {
                                if (effectiveStatus == PrinterConnectionStatus.CONNECTED) {
                                    controller.disconnectPrinter()
                                } else {
                                    controller.connectPrinter(active)
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_connect_toggle_button")
                        ) {
                            Icon(Icons.Filled.Bluetooth, contentDescription = "Toggle Bluetooth printer connection", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (effectiveStatus == PrinterConnectionStatus.CONNECTED) "Disconnect" else "Connect")
                        }
                    }
                    OutlinedButton(
                        onClick = { controller.refreshPrinters(requestBtIfMissing = true) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_scan_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Scan printers", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasBtPerm) "Refresh" else "Allow BT")
                    }
                    OutlinedButton(
                        onClick = {
                            if (isBtScanning) controller.stopBluetoothDiscovery()
                            else controller.startBluetoothDiscovery()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_bt_discover_button")
                    ) {
                        Icon(Icons.Filled.BluetoothSearching, contentDescription = "Discover Bluetooth printers", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isBtScanning) "Stop BT Scan" else "Discover BT")
                    }
                    OutlinedButton(
                        enabled = !controller.isPrinting && active != null,
                        onClick = { controller.printTestPage(business, active) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_test_print_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "Print test receipt", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test Print")
                    }
                    OutlinedButton(
                        enabled = !controller.isPrinting && active != null,
                        onClick = { controller.printBarcodeAndQrSample(business, active) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_barcode_qr_test_button")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = "Print barcode and QR test", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Barcode/QR")
                    }
                    OutlinedButton(
                        enabled = !controller.isPrinting && active != null,
                        onClick = { controller.openCashDrawer(active) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_drawer_button")
                    ) {
                        Icon(Icons.Filled.PointOfSale, contentDescription = "Kick cash drawer", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Drawer")
                    }
                }

                controller.statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (controller.isErrorStatus) posColors.dangerContainer else posColors.successContainer,
                        modifier = Modifier.fillMaxWidth().testTag("printer_utility_status")
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (controller.isErrorStatus) posColors.danger else posColors.success,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider(color = posColors.border)

                Text(
                    text = "Paired Bluetooth & Attached USB Printers (${printers.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                if (printers.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No Bluetooth or USB receipt printers detected",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Pair your Bluetooth ESC/POS printer in Android Bluetooth settings or connect a USB thermal printer via OTG, then tap Scan Printers. Receipts can still print via Android System Print.",
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        printers.forEach { dev ->
                            val isSelected = controller.preferredAddress == dev.id
                            val isUsbDev = dev.transport == "USB"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) posColors.accentBlueContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) posColors.accentBlue else posColors.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { controller.selectPrinter(dev) }
                                    .testTag("printer_device_${dev.transport.lowercase()}_${dev.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isUsbDev) posColors.warningContainer else posColors.accentBlueContainer,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isUsbDev) Icons.Filled.Usb else Icons.Filled.Bluetooth,
                                                contentDescription = "${dev.transport} printer",
                                                tint = if (isUsbDev) posColors.warning else posColors.accentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = dev.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${dev.transport} · ${dev.id}",
                                            fontFamily = JetBrainsMonoFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isUsbDev && !dev.isUsbPermissionGranted) {
                                        TextButton(
                                            onClick = { controller.requestUsbAccess(dev) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Authorize")
                                        }
                                    } else if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Selected printer",
                                            tint = posColors.success,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (nearbyBtDevices.isNotEmpty()) {
                    Text(
                        text = "Nearby Discovered Bluetooth (${nearbyBtDevices.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        nearbyBtDevices.filter { bt -> printers.none { it.id == bt.address } }.forEach { bt ->
                            val dev = ThermalPrinterDevice(
                                id = bt.address,
                                name = bt.name,
                                transport = "BLUETOOTH"
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, posColors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        if (bt.isBonded) controller.selectPrinter(dev)
                                        else controller.pairAndSelectBluetoothPrinter(dev)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(bt.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${bt.address}${bt.rssi?.let { " · ${it}dBm" } ?: ""}",
                                            fontFamily = JetBrainsMonoFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                    Text(
                                        text = if (bt.isBonded) "Select" else "Pair & Select",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.accentBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                if (controller.preferredAddress.isNotBlank()) {
                    TextButton(
                        onClick = { controller.selectPrinter(null) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_reset_auto_button")
                    ) {
                        Text("Switch to Auto-detect / System Print")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("printer_utility_done_button")
            ) {
                Text("Done")
            }
        }
    )
}
