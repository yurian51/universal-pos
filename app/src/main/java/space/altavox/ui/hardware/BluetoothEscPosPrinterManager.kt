package space.altavox.ui.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Sale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

enum class EscPosAlign(val code: Byte) {
    LEFT(0x00),
    CENTER(0x01),
    RIGHT(0x02)
}

enum class EscPosBarcodeType(val escPosCode: Byte) {
    UPC_A(65),
    EAN13(67),
    EAN8(68),
    CODE39(69),
    ITF(70),
    CODE128(73)
}

enum class EscPosQrEcc(val code: Byte) {
    L(48),
    M(49),
    Q(50),
    H(51)
}

enum class BluetoothPrinterConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class DiscoveredBluetoothPrinter(
    val address: String,
    val name: String,
    val isBonded: Boolean,
    val rssi: Int? = null
)

/**
 * Manages Bluetooth discovery, RFCOMM SPP connection lifecycle, ESC/POS command encoding
 * (text, 1D barcodes, QR codes, receipts, cash drawer), and automatic wired USB fallback
 * for the Point of Sale module.
 */
object BluetoothEscPosPrinterManager {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private val connectionMutex = Mutex()
    private var activeSocket: BluetoothSocket? = null
    private var discoveryReceiver: BroadcastReceiver? = null

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredBluetoothPrinter>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredBluetoothPrinter>> = _discoveredDevices.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _connectionState = MutableStateFlow(BluetoothPrinterConnectionState.DISCONNECTED)
    val connectionState: StateFlow<BluetoothPrinterConnectionState> = _connectionState.asStateFlow()

    private val _connectedDevice = MutableStateFlow<DiscoveredBluetoothPrinter?>(null)
    val connectedDevice: StateFlow<DiscoveredBluetoothPrinter?> = _connectedDevice.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun hasConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredDiscoveryPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun getBondedPrinters(context: Context): List<DiscoveredBluetoothPrinter> {
        if (!hasConnectPermission(context)) return emptyList()
        return runCatching {
            val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            btMgr?.adapter?.bondedDevices.orEmpty().map { dev ->
                DiscoveredBluetoothPrinter(
                    address = dev.address ?: dev.name.orEmpty(),
                    name = dev.name ?: "Bluetooth Device (${dev.address})",
                    isBonded = true
                )
            }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(context: Context): Result<Unit> {
        if (!hasScanPermission(context) || !hasConnectPermission(context)) {
            val msg = "Bluetooth scan and connect permissions are required."
            _lastError.value = msg
            return Result.failure(SecurityException(msg))
        }
        val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btMgr?.adapter ?: run {
            val msg = "Bluetooth adapter unavailable on this device."
            _lastError.value = msg
            return Result.failure(IllegalStateException(msg))
        }
        if (!adapter.isEnabled) {
            val msg = "Bluetooth is turned off. Enable Bluetooth or connect a USB printer."
            _lastError.value = msg
            return Result.failure(IllegalStateException(msg))
        }

        stopDiscovery(context)
        _lastError.value = null
        val seeded = getBondedPrinters(context)
        _discoveredDevices.value = seeded

        val appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                        _isDiscovering.value = true
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _isDiscovering.value = false
                    }
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        } ?: return
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                            .takeIf { it != Short.MIN_VALUE }?.toInt()
                        val address = device.address ?: return
                        val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                            ?: "Bluetooth Device ($address)"
                        val bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                        val entry = DiscoveredBluetoothPrinter(
                            address = address,
                            name = name,
                            isBonded = bonded,
                            rssi = rssi
                        )
                        val existing = _discoveredDevices.value.filterNot { it.address == address }
                        _discoveredDevices.value = (existing + entry).sortedByDescending { it.isBonded }
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        } ?: return
                        val address = device.address ?: return
                        val bonded = device.bondState == BluetoothDevice.BOND_BONDED
                        _discoveredDevices.value = _discoveredDevices.value.map {
                            if (it.address == address) it.copy(isBonded = bonded) else it
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        discoveryReceiver = receiver

        val started = runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
        }.getOrElse { err ->
            stopDiscovery(appContext)
            _lastError.value = err.message
            return Result.failure(err)
        }
        _isDiscovering.value = started
        return if (started) Result.success(Unit)
        else Result.failure(IllegalStateException("Unable to start Bluetooth printer discovery."))
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery(context: Context) {
        val appContext = context.applicationContext
        discoveryReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        discoveryReceiver = null
        if (hasScanPermission(appContext)) {
            runCatching {
                val btMgr = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                if (btMgr?.adapter?.isDiscovering == true) {
                    btMgr.adapter.cancelDiscovery()
                }
            }
        }
        _isDiscovering.value = false
    }

    @SuppressLint("MissingPermission")
    suspend fun connect(
        context: Context,
        deviceAddress: String
    ): Result<DiscoveredBluetoothPrinter> = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            runCatching {
                if (!hasConnectPermission(context)) {
                    error("Bluetooth permission required to connect thermal printer.")
                }
                val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                val adapter = btMgr?.adapter ?: error("Bluetooth adapter unavailable on this device.")
                if (!adapter.isEnabled) {
                    error("Bluetooth is disabled. Enable Bluetooth or use wired USB printing.")
                }

                val existing = activeSocket
                val current = _connectedDevice.value
                if (existing != null && existing.isConnected && current?.address == deviceAddress) {
                    _connectionState.value = BluetoothPrinterConnectionState.CONNECTED
                    return@runCatching current
                }

                disconnectInternal()
                _connectionState.value = BluetoothPrinterConnectionState.CONNECTING
                _lastError.value = null

                if (hasScanPermission(context) && adapter.isDiscovering) {
                    runCatching { adapter.cancelDiscovery() }
                }

                val device = adapter.bondedDevices?.firstOrNull {
                    it.address.equals(deviceAddress, ignoreCase = true) ||
                        it.name.equals(deviceAddress, ignoreCase = true)
                } ?: runCatching { adapter.getRemoteDevice(deviceAddress) }.getOrNull()
                    ?: error("Bluetooth thermal printer ($deviceAddress) not found.")

                val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket.connect()
                activeSocket = socket
                val info = DiscoveredBluetoothPrinter(
                    address = device.address ?: deviceAddress,
                    name = device.name ?: "Bluetooth Printer ($deviceAddress)",
                    isBonded = device.bondState == BluetoothDevice.BOND_BONDED
                )
                _connectedDevice.value = info
                _connectionState.value = BluetoothPrinterConnectionState.CONNECTED
                info
            }.onFailure { err ->
                disconnectInternal()
                _connectionState.value = BluetoothPrinterConnectionState.ERROR
                _lastError.value = err.message
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            disconnectInternal()
        }
    }

    private fun disconnectInternal() {
        runCatching { activeSocket?.close() }
        activeSocket = null
        _connectedDevice.value = null
        _connectionState.value = BluetoothPrinterConnectionState.DISCONNECTED
    }

    fun isConnected(): Boolean = activeSocket?.isConnected == true

    suspend fun sendRawBytes(
        context: Context,
        payload: ByteArray,
        targetAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        require(payload.isNotEmpty()) { "ESC/POS payload cannot be empty." }

        if (!targetAddress.isNullOrBlank() && UsbReceiptPrinterUtility.isUsbPrinterId(targetAddress)) {
            return@withContext UsbReceiptPrinterUtility.sendRawBytes(context, payload, targetAddress)
        }

        val resolvedBtAddress = targetAddress?.takeIf { it.isNotBlank() }
            ?: _connectedDevice.value?.address
            ?: getBondedPrinters(context).firstOrNull()?.address

        if (!resolvedBtAddress.isNullOrBlank()) {
            val btResult = writeOverBluetoothSocket(context, resolvedBtAddress, payload)
            if (btResult.isSuccess) return@withContext btResult
            if (fallbackToUsb && UsbReceiptPrinterUtility.detectConnectedPrinters(context).isNotEmpty()) {
                val usbResult = UsbReceiptPrinterUtility.sendRawBytes(context, payload, deviceId = null)
                if (usbResult.isSuccess) {
                    return@withContext Result.success(
                        "Bluetooth unavailable; wired fallback succeeded: ${usbResult.getOrNull()}"
                    )
                }
            }
            return@withContext btResult
        }

        if (fallbackToUsb && UsbReceiptPrinterUtility.detectConnectedPrinters(context).isNotEmpty()) {
            return@withContext UsbReceiptPrinterUtility.sendRawBytes(context, payload, deviceId = null)
        }

        Result.failure(
            IllegalStateException("No connected Bluetooth or wired USB ESC/POS printer available.")
        )
    }

    private suspend fun writeOverBluetoothSocket(
        context: Context,
        address: String,
        payload: ByteArray
    ): Result<String> {
        val connResult = connect(context, address)
        val connectedInfo = connResult.getOrElse { return Result.failure(it) }
        return connectionMutex.withLock {
            runCatching {
                val socket = activeSocket ?: error("Bluetooth printer socket closed.")
                socket.outputStream.write(payload)
                socket.outputStream.flush()
                "Printed ${payload.size} ESC/POS bytes to ${connectedInfo.name}"
            }.onFailure { err ->
                disconnectInternal()
                _connectionState.value = BluetoothPrinterConnectionState.ERROR
                _lastError.value = err.message
            }
        }
    }

    // --- ESC/POS Command Builders (Text, 1D Barcodes, QR Codes, Cut) ---

    fun buildTextCommands(
        text: String,
        align: EscPosAlign = EscPosAlign.LEFT,
        bold: Boolean = false,
        doubleHeight: Boolean = false,
        doubleWidth: Boolean = false,
        feedLines: Int = 1,
        cutPaper: Boolean = false
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // ESC @ Initialize
        out.write(byteArrayOf(0x1B, 0x40))
        // ESC a n Alignment
        out.write(byteArrayOf(0x1B, 0x61, align.code))
        // ESC E n Bold
        out.write(byteArrayOf(0x1B, 0x45, if (bold) 0x01 else 0x00))
        // GS ! n Character size (bits 0..2 height, 4..6 width)
        val sizeMask = ((if (doubleWidth) 0x10 else 0x00) or (if (doubleHeight) 0x01 else 0x00)).toByte()
        out.write(byteArrayOf(0x1D, 0x21, sizeMask))
        val normalized = text.replace("\r\n", "\n")
        out.write(normalized.toByteArray(Charsets.US_ASCII))
        if (!normalized.endsWith("\n")) out.write('\n'.code)
        // Reset emphasis/size/align
        out.write(byteArrayOf(0x1D, 0x21, 0x00, 0x1B, 0x45, 0x00, 0x1B, 0x61, 0x00))
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        if (cutPaper) out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        return out.toByteArray()
    }

    fun buildBarcodeCommands(
        data: String,
        symbology: EscPosBarcodeType = EscPosBarcodeType.CODE128,
        heightDots: Int = 64,
        widthModule: Int = 2,
        hriBelow: Boolean = true,
        align: EscPosAlign = EscPosAlign.CENTER,
        feedLines: Int = 1
    ): ByteArray {
        val clean = data.trim().ifBlank { "000000" }
        val encoded = if (symbology == EscPosBarcodeType.CODE128 &&
            !clean.startsWith("{A") && !clean.startsWith("{B") && !clean.startsWith("{C")
        ) {
            "{B$clean"
        } else {
            clean
        }
        val bytes = encoded.toByteArray(Charsets.US_ASCII)
        require(bytes.size in 1..255) { "Barcode payload length must be between 1 and 255 bytes." }

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x61, align.code))
        // GS H n -> HRI print position (2 = below barcode, 0 = none)
        out.write(byteArrayOf(0x1D, 0x48, if (hriBelow) 0x02 else 0x00))
        // GS h n -> Barcode height (1..255 dots)
        out.write(byteArrayOf(0x1D, 0x68, heightDots.coerceIn(24, 255).toByte()))
        // GS w n -> Barcode module width (2..6)
        out.write(byteArrayOf(0x1D, 0x77, widthModule.coerceIn(2, 6).toByte()))
        // GS k m n d1..dn (Format 2)
        out.write(byteArrayOf(0x1D, 0x6B, symbology.escPosCode, bytes.size.toByte()))
        out.write(bytes)
        out.write(byteArrayOf(0x1B, 0x61, 0x00))
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        return out.toByteArray()
    }

    fun buildQrCodeCommands(
        payload: String,
        moduleSize: Int = 3,
        eccLevel: EscPosQrEcc = EscPosQrEcc.L,
        align: EscPosAlign = EscPosAlign.CENTER,
        feedLines: Int = 0
    ): ByteArray {
        val data = payload.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        val storeLen = data.size + 3
        val pL = (storeLen and 0xFF).toByte()
        val pH = ((storeLen ushr 8) and 0xFF).toByte()
        if (align != EscPosAlign.LEFT) {
            out.write(byteArrayOf(0x1B, 0x61, align.code))
        }
        // Select Model 2: GS ( k 4 0 49 65 50 0
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00))
        // Set module size (dots): GS ( k 3 0 49 67 n
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, moduleSize.coerceIn(2, 10).toByte()))
        // Set ECC Level: GS ( k 3 0 49 69 n
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, eccLevel.code))
        // Store QR data: GS ( k pL pH 49 80 48 <data>
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, pL, pH, 0x31, 0x50, 0x30))
        out.write(data)
        // Print stored QR symbol: GS ( k 3 0 49 81 48
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30))
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        return out.toByteArray()
    }

    fun buildFeedAndCutCommands(feedLines: Int = 3, partialCut: Boolean = true): ByteArray {
        val out = ByteArrayOutputStream()
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        out.write(byteArrayOf(0x1D, 0x56, if (partialCut) 0x42 else 0x41, 0x00))
        return out.toByteArray()
    }

    // --- High-level Suspend Print Methods ---

    suspend fun printText(
        context: Context,
        text: String,
        align: EscPosAlign = EscPosAlign.LEFT,
        bold: Boolean = false,
        doubleHeight: Boolean = false,
        doubleWidth: Boolean = false,
        feedLines: Int = 2,
        cutPaper: Boolean = false,
        targetAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<String> {
        val bytes = buildTextCommands(text, align, bold, doubleHeight, doubleWidth, feedLines, cutPaper)
        return sendRawBytes(context, bytes, targetAddress, fallbackToUsb)
    }

    suspend fun printBarcode(
        context: Context,
        data: String,
        symbology: EscPosBarcodeType = EscPosBarcodeType.CODE128,
        heightDots: Int = 64,
        widthModule: Int = 2,
        hriBelow: Boolean = true,
        align: EscPosAlign = EscPosAlign.CENTER,
        feedLines: Int = 2,
        cutPaper: Boolean = false,
        targetAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<String> {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40))
        out.write(buildBarcodeCommands(data, symbology, heightDots, widthModule, hriBelow, align, feedLines))
        if (cutPaper) out.write(buildFeedAndCutCommands(feedLines = 2))
        return sendRawBytes(context, out.toByteArray(), targetAddress, fallbackToUsb)
    }

    suspend fun printQrCode(
        context: Context,
        payload: String,
        moduleSize: Int = 4,
        eccLevel: EscPosQrEcc = EscPosQrEcc.M,
        align: EscPosAlign = EscPosAlign.CENTER,
        feedLines: Int = 2,
        cutPaper: Boolean = false,
        targetAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<String> {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40))
        out.write(buildQrCodeCommands(payload, moduleSize, eccLevel, align, feedLines))
        if (cutPaper) out.write(buildFeedAndCutCommands(feedLines = 2))
        return sendRawBytes(context, out.toByteArray(), targetAddress, fallbackToUsb)
    }

    suspend fun printBarcodeAndQrSample(
        context: Context,
        businessName: String,
        sampleCode: String = "POS-2026-1001",
        targetAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<String> {
        val out = ByteArrayOutputStream()
        out.write(
            buildTextCommands(
                text = "${businessName.ifBlank { "Universal POS" }}\nBARCODE & QR TEST",
                align = EscPosAlign.CENTER,
                bold = true,
                feedLines = 1
            )
        )
        out.write(
            buildBarcodeCommands(
                data = sampleCode,
                symbology = EscPosBarcodeType.CODE128,
                heightDots = 64,
                widthModule = 2,
                hriBelow = true,
                align = EscPosAlign.CENTER,
                feedLines = 1
            )
        )
        out.write(
            buildQrCodeCommands(
                payload = "Universal POS printer test: $sampleCode",
                moduleSize = 4,
                eccLevel = EscPosQrEcc.M,
                align = EscPosAlign.CENTER,
                feedLines = 1
            )
        )
        out.write(buildFeedAndCutCommands(feedLines = 3))
        return sendRawBytes(context, out.toByteArray(), targetAddress, fallbackToUsb)
    }

    suspend fun printSaleReceipt(
        context: Context,
        business: Business,
        branch: Branch?,
        sale: Sale,
        targetAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<String> {
        val bytes = ThermalPrinterManager.buildEscPosBytes(business, branch, sale)
        return sendRawBytes(context, bytes, targetAddress, fallbackToUsb)
    }
}
