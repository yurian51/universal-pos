package space.altavox.pos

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
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages Bluetooth discovery (scan), pairing (bond), and RFCOMM SPP socket connection
 * to ESC/POS thermal printers in the Point of Sale module, with optional [UsbPrinterUtility]
 * fallback and full ESC/POS command builders for text, raster images, 1D barcodes, and QR codes.
 */
class BluetoothPrinterManager(
    private val context: Context,
    private val usbPrinterUtility: UsbPrinterUtility? = UsbPrinterUtility(context)
) : Closeable {

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val DEFAULT_THERMAL_WIDTH_PX = 384
    }

    enum class Align(val code: Byte) {
        LEFT(0x00),
        CENTER(0x01),
        RIGHT(0x02)
    }

    enum class BarcodeSymbology(val escPosCode: Byte) {
        UPC_A(65),
        UPC_E(66),
        EAN13(67),
        EAN8(68),
        CODE39(69),
        ITF(70),
        CODABAR(71),
        CODE93(72),
        CODE128(73)
    }

    enum class HriPosition(val code: Byte) {
        NONE(0x00),
        ABOVE(0x01),
        BELOW(0x02),
        BOTH(0x03)
    }

    enum class QrErrorCorrection(val code: Byte) {
        L(48),
        M(49),
        Q(50),
        H(51)
    }

    enum class ConnectionState {
        DISCONNECTED,
        BONDING,
        CONNECTING,
        CONNECTED,
        ERROR
    }

    data class BluetoothPrinterInfo(
        val address: String,
        val name: String,
        val bondState: Int,
        val rssi: Int? = null
    ) {
        val isBonded: Boolean get() = bondState == BluetoothDevice.BOND_BONDED
    }

    private val appContext: Context = context.applicationContext
    private val socketMutex = Mutex()
    private val activeOperations = AtomicInteger(0)
    private var activeSocket: BluetoothSocket? = null
    private var scanReceiver: BroadcastReceiver? = null
    private var aclMonitorReceiver: BroadcastReceiver? = null

    private val _scannedDevices = MutableStateFlow<List<BluetoothPrinterInfo>>(emptyList())
    val scannedDevices: StateFlow<List<BluetoothPrinterInfo>> = _scannedDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _connectionStatus = MutableStateFlow(PrinterConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<PrinterConnectionStatus> = _connectionStatus.asStateFlow()

    private val _connectedPrinter = MutableStateFlow<BluetoothPrinterInfo?>(null)
    val connectedPrinter: StateFlow<BluetoothPrinterInfo?> = _connectedPrinter.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    val isConnected: Boolean
        get() = activeSocket?.isConnected == true

    /**
     * Evaluates and emits the real-time Bluetooth ESC/POS printer connectivity status
     * ([PrinterConnectionStatus.CONNECTED], [PrinterConnectionStatus.DISCONNECTED],
     * or [PrinterConnectionStatus.BUSY]).
     */
    fun getConnectionStatus(): PrinterConnectionStatus {
        val status = computeConnectionStatus()
        _connectionStatus.value = status
        return status
    }

    private fun computeConnectionStatus(): PrinterConnectionStatus {
        if (activeOperations.get() > 0 ||
            _connectionState.value == ConnectionState.BONDING ||
            _connectionState.value == ConnectionState.CONNECTING ||
            _isScanning.value
        ) {
            return PrinterConnectionStatus.BUSY
        }
        return if (isConnected) {
            PrinterConnectionStatus.CONNECTED
        } else {
            if (_connectionState.value == ConnectionState.CONNECTED) {
                _connectionState.value = ConnectionState.DISCONNECTED
                _connectedPrinter.value = null
            }
            PrinterConnectionStatus.DISCONNECTED
        }
    }

    /**
     * Registers a receiver for Bluetooth ACL disconnect and adapter state changes so
     * [connectionStatus] reacts immediately if the printer powers off or drops out of range.
     */
    fun startMonitoring(refreshImmediately: Boolean = true) {
        if (aclMonitorReceiver != null) {
            if (refreshImmediately) getConnectionStatus()
            return
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        val state = intent.getIntExtra(
                            BluetoothAdapter.EXTRA_STATE,
                            BluetoothAdapter.ERROR
                        )
                        if (state == BluetoothAdapter.STATE_OFF ||
                            state == BluetoothAdapter.STATE_TURNING_OFF
                        ) {
                            disconnectInternal()
                        } else {
                            getConnectionStatus()
                        }
                    }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        val dev = extractBluetoothDevice(intent)
                        val activeAddr = _connectedPrinter.value?.address
                        if (dev != null && activeAddr != null &&
                            dev.address.equals(activeAddr, ignoreCase = true)
                        ) {
                            disconnectInternal()
                        } else {
                            getConnectionStatus()
                        }
                    }
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        getConnectionStatus()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        aclMonitorReceiver = receiver
        if (refreshImmediately) getConnectionStatus()
    }

    fun stopMonitoring() {
        aclMonitorReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        aclMonitorReceiver = null
    }

    private fun bluetoothAdapter(): BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun hasConnectPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun hasScanPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_ADMIN
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        }

    @SuppressLint("MissingPermission")
    fun getBondedPrinters(): List<BluetoothPrinterInfo> {
        if (!hasConnectPermission()) return emptyList()
        val adapter = bluetoothAdapter() ?: return emptyList()
        return runCatching {
            adapter.bondedDevices.orEmpty().map { dev ->
                BluetoothPrinterInfo(
                    address = dev.address ?: dev.name.orEmpty(),
                    name = dev.name ?: "Bluetooth Printer (${dev.address})",
                    bondState = dev.bondState
                )
            }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun startScan(): Result<Unit> {
        if (!hasScanPermission() || !hasConnectPermission()) {
            val msg = "Bluetooth scan and connect permissions are required."
            _lastError.value = msg
            return Result.failure(SecurityException(msg))
        }
        val adapter = bluetoothAdapter() ?: run {
            val msg = "BluetoothAdapter unavailable on this device."
            _lastError.value = msg
            return Result.failure(IllegalStateException(msg))
        }
        if (!adapter.isEnabled) {
            val msg = "Bluetooth is disabled. Enable Bluetooth or use USB printing."
            _lastError.value = msg
            return Result.failure(IllegalStateException(msg))
        }

        stopScan()
        _lastError.value = null
        _scannedDevices.value = getBondedPrinters()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                        _isScanning.value = true
                        getConnectionStatus()
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _isScanning.value = false
                        getConnectionStatus()
                    }
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = extractBluetoothDevice(intent) ?: return
                        val address = device.address ?: return
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                            .takeIf { it != Short.MIN_VALUE }?.toInt()
                        val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                            ?: "Bluetooth Device ($address)"
                        val bondState = runCatching { device.bondState }
                            .getOrDefault(BluetoothDevice.BOND_NONE)
                        val info = BluetoothPrinterInfo(
                            address = address,
                            name = name,
                            bondState = bondState,
                            rssi = rssi
                        )
                        val remaining = _scannedDevices.value.filterNot { it.address.equals(address, ignoreCase = true) }
                        _scannedDevices.value = (remaining + info).sortedByDescending { it.isBonded }
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val device = extractBluetoothDevice(intent) ?: return
                        val address = device.address ?: return
                        val newBondState = intent.getIntExtra(
                            BluetoothDevice.EXTRA_BOND_STATE,
                            device.bondState
                        )
                        _scannedDevices.value = _scannedDevices.value.map { existing ->
                            if (existing.address.equals(address, ignoreCase = true)) {
                                existing.copy(bondState = newBondState)
                            } else {
                                existing
                            }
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
        scanReceiver = receiver

        val started = runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
        }.getOrElse { err ->
            stopScan()
            _lastError.value = err.message
            return Result.failure(err)
        }
        _isScanning.value = started
        getConnectionStatus()
        return if (started) Result.success(Unit)
        else Result.failure(IllegalStateException("BluetoothAdapter.startDiscovery() returned false."))
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        scanReceiver = null
        if (hasScanPermission()) {
            runCatching {
                val adapter = bluetoothAdapter()
                if (adapter?.isDiscovering == true) adapter.cancelDiscovery()
            }
        }
        _isScanning.value = false
        getConnectionStatus()
    }

    /**
     * Initiates Bluetooth pairing (`createBond`) with the target ESC/POS printer and suspends
     * until bonding reaches [BluetoothDevice.BOND_BONDED] or fails/times out.
     */
    @SuppressLint("MissingPermission")
    suspend fun bondDevice(
        deviceAddress: String,
        timeoutMs: Long = 30_000L
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            if (!hasConnectPermission()) {
                error("BLUETOOTH_CONNECT permission is required to bond a printer.")
            }
            val adapter = bluetoothAdapter() ?: error("BluetoothAdapter unavailable.")
            if (!adapter.isEnabled) error("Bluetooth is disabled.")
            if (hasScanPermission() && adapter.isDiscovering) {
                runCatching { adapter.cancelDiscovery() }
            }

            val device = resolveDevice(adapter, deviceAddress)
                ?: error("Bluetooth device $deviceAddress could not be resolved.")
            if (device.bondState == BluetoothDevice.BOND_BONDED) {
                return@runCatching true
            }

            _connectionState.value = ConnectionState.BONDING
            getConnectionStatus()
            val outcome = CompletableDeferred<Boolean>()
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                    val changedDevice = extractBluetoothDevice(intent) ?: return
                    if (!changedDevice.address.equals(device.address, ignoreCase = true)) return
                    val state = intent.getIntExtra(
                        BluetoothDevice.EXTRA_BOND_STATE,
                        changedDevice.bondState
                    )
                    when (state) {
                        BluetoothDevice.BOND_BONDED -> outcome.complete(true)
                        BluetoothDevice.BOND_NONE -> outcome.complete(false)
                    }
                }
            }
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
            try {
                val initiated = device.createBond()
                if (!initiated && device.bondState != BluetoothDevice.BOND_BONDED) {
                    error("Unable to start Bluetooth pairing with ${device.name ?: deviceAddress}.")
                }
                val bonded = if (device.bondState == BluetoothDevice.BOND_BONDED) {
                    true
                } else {
                    withTimeoutOrNull(timeoutMs) { outcome.await() }
                        ?: (device.bondState == BluetoothDevice.BOND_BONDED)
                }
                if (!bonded) {
                    _connectionState.value = ConnectionState.ERROR
                    _lastError.value = "Bluetooth pairing declined or timed out for $deviceAddress."
                } else {
                    _connectionState.value = ConnectionState.DISCONNECTED
                    _scannedDevices.value = _scannedDevices.value.map {
                        if (it.address.equals(device.address, ignoreCase = true)) {
                            it.copy(bondState = BluetoothDevice.BOND_BONDED)
                        } else {
                            it
                        }
                    }
                }
                bonded
            } finally {
                runCatching { appContext.unregisterReceiver(receiver) }
                getConnectionStatus()
            }
        }.onFailure {
            if (_connectionState.value == ConnectionState.BONDING) {
                _connectionState.value = ConnectionState.ERROR
            }
            getConnectionStatus()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connect(
        deviceAddress: String,
        autoBond: Boolean = false
    ): Result<BluetoothPrinterInfo> = withContext(Dispatchers.IO) {
        if (autoBond) {
            val preCheckAdapter = bluetoothAdapter()
            val preDevice = preCheckAdapter?.let { resolveDevice(it, deviceAddress) }
            if (preDevice != null && hasConnectPermission() &&
                preDevice.bondState != BluetoothDevice.BOND_BONDED
            ) {
                val bondResult = bondDevice(deviceAddress)
                if (bondResult.getOrDefault(false).not()) {
                    return@withContext Result.failure(
                        bondResult.exceptionOrNull()
                            ?: IllegalStateException("Failed to bond printer $deviceAddress.")
                    )
                }
            }
        }

        socketMutex.withLock {
            runCatching {
                if (!hasConnectPermission()) {
                    error("BLUETOOTH_CONNECT permission is required to connect to a printer.")
                }
                val adapter = bluetoothAdapter() ?: error("BluetoothAdapter unavailable.")
                if (!adapter.isEnabled) error("Bluetooth is disabled.")

                val current = _connectedPrinter.value
                val existing = activeSocket
                if (existing != null && existing.isConnected &&
                    current?.address.equals(deviceAddress, ignoreCase = true)
                ) {
                    _connectionState.value = ConnectionState.CONNECTED
                    return@runCatching current!!
                }

                disconnectInternal()
                _connectionState.value = ConnectionState.CONNECTING
                _connectionStatus.value = PrinterConnectionStatus.BUSY
                _lastError.value = null

                if (hasScanPermission() && adapter.isDiscovering) {
                    runCatching { adapter.cancelDiscovery() }
                }

                val device = resolveDevice(adapter, deviceAddress)
                    ?: error("Bluetooth thermal printer $deviceAddress not found.")
                val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket.connect()
                activeSocket = socket

                val info = BluetoothPrinterInfo(
                    address = device.address ?: deviceAddress,
                    name = device.name ?: "Bluetooth Printer ($deviceAddress)",
                    bondState = device.bondState
                )
                _connectedPrinter.value = info
                _connectionState.value = ConnectionState.CONNECTED
                _connectionStatus.value = PrinterConnectionStatus.CONNECTED
                info
            }.onFailure { err ->
                disconnectInternal()
                _connectionState.value = ConnectionState.ERROR
                _lastError.value = err.message
                _connectionStatus.value = PrinterConnectionStatus.DISCONNECTED
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        socketMutex.withLock {
            disconnectInternal()
        }
    }

    private fun disconnectInternal() {
        runCatching { activeSocket?.close() }
        activeSocket = null
        _connectedPrinter.value = null
        _connectionState.value = ConnectionState.DISCONNECTED
        getConnectionStatus()
    }

    override fun close() {
        stopMonitoring()
        stopScan()
        activeOperations.set(0)
        disconnectInternal()
    }

    /**
     * Writes raw ESC/POS bytes to the currently connected Bluetooth socket, falling back
     * to [UsbPrinterUtility] if [fallbackToUsb] is enabled and Bluetooth is unavailable.
     */
    suspend fun writeRaw(
        rawEscPosBytes: ByteArray,
        targetDeviceAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<Int> = withContext(Dispatchers.IO) {
        require(rawEscPosBytes.isNotEmpty()) { "ESC/POS command payload cannot be empty." }
        activeOperations.incrementAndGet()
        _connectionStatus.value = PrinterConnectionStatus.BUSY
        try {
            if (!targetDeviceAddress.isNullOrBlank()) {
                val connRes = connect(targetDeviceAddress)
                if (connRes.isFailure) {
                    if (fallbackToUsb && usbPrinterUtility != null &&
                        usbPrinterUtility.detectThermalPrinters().isNotEmpty()
                    ) {
                        return@withContext usbPrinterUtility.sendRawCommands(rawEscPosBytes)
                    }
                    return@withContext Result.failure(
                        connRes.exceptionOrNull() ?: IllegalStateException("Bluetooth connect failed.")
                    )
                }
            }

            val btAttempt = socketMutex.withLock {
                runCatching {
                    val socket = activeSocket
                    if (socket == null || !socket.isConnected) {
                        error("No active Bluetooth ESC/POS printer connection.")
                    }
                    socket.outputStream.write(rawEscPosBytes)
                    socket.outputStream.flush()
                    rawEscPosBytes.size
                }.onFailure { err ->
                    disconnectInternal()
                    _connectionState.value = ConnectionState.ERROR
                    _lastError.value = err.message
                }
            }

            if (btAttempt.isSuccess) return@withContext btAttempt

            if (fallbackToUsb && usbPrinterUtility != null &&
                usbPrinterUtility.detectThermalPrinters().isNotEmpty()
            ) {
                return@withContext usbPrinterUtility.sendRawCommands(rawEscPosBytes)
            }

            btAttempt
        } finally {
            activeOperations.updateAndGet { count -> (count - 1).coerceAtLeast(0) }
            getConnectionStatus()
        }
    }

    // --- Pure ESC/POS Command Builders ---

    fun buildTextEscPos(
        text: String,
        align: Align = Align.LEFT,
        bold: Boolean = false,
        underline: Boolean = false,
        doubleWidth: Boolean = false,
        doubleHeight: Boolean = false,
        feedLines: Int = 1,
        cutPaper: Boolean = false
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // ESC @ Initialize printer
        out.write(byteArrayOf(0x1B, 0x40))
        // ESC a n Alignment
        out.write(byteArrayOf(0x1B, 0x61, align.code))
        // ESC E n Emphasized mode
        out.write(byteArrayOf(0x1B, 0x45, if (bold) 0x01 else 0x00))
        // ESC - n Underline mode
        out.write(byteArrayOf(0x1B, 0x2D, if (underline) 0x01 else 0x00))
        // GS ! n Character size
        val sizeMask = ((if (doubleWidth) 0x10 else 0x00) or (if (doubleHeight) 0x01 else 0x00)).toByte()
        out.write(byteArrayOf(0x1D, 0x21, sizeMask))

        val normalized = text.replace("\r\n", "\n")
        out.write(normalized.toByteArray(Charsets.US_ASCII))
        if (!normalized.endsWith("\n")) out.write('\n'.code)

        // Reset styles & alignment
        out.write(byteArrayOf(0x1D, 0x21, 0x00, 0x1B, 0x2D, 0x00, 0x1B, 0x45, 0x00, 0x1B, 0x61, 0x00))
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        if (cutPaper) out.write(buildFeedAndCutEscPos(feedLines = 0, partialCut = true))
        return out.toByteArray()
    }

    /**
     * Converts a [Bitmap] into an ESC/POS raster bit image (`GS v 0 m xL xH yL yH d1..dk`)
     * scaled down proportionally to [maxWidthPx] (typically 384 dots for 58mm or 576 dots for 80mm).
     */
    fun buildImageEscPos(
        bitmap: Bitmap,
        maxWidthPx: Int = DEFAULT_THERMAL_WIDTH_PX,
        align: Align = Align.CENTER,
        luminanceThreshold: Int = 128,
        feedLines: Int = 1,
        cutPaper: Boolean = false
    ): ByteArray {
        require(bitmap.width > 0 && bitmap.height > 0) { "Bitmap dimensions must be positive." }
        val targetMaxWidth = maxWidthPx.coerceIn(8, 640)
        val scaledBitmap = if (bitmap.width > targetMaxWidth) {
            val scaledHeight = ((bitmap.height.toFloat() / bitmap.width.toFloat()) * targetMaxWidth)
                .toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetMaxWidth, scaledHeight, true)
        } else {
            bitmap
        }

        val width = scaledBitmap.width
        val height = scaledBitmap.height
        val widthBytes = (width + 7) / 8
        val pixels = IntArray(width * height)
        scaledBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        if (scaledBitmap !== bitmap) {
            scaledBitmap.recycle()
        }

        val out = ByteArrayOutputStream()
        // ESC @ Initialize + ESC a alignment
        out.write(byteArrayOf(0x1B, 0x40, 0x1B, 0x61, align.code))
        // GS v 0 m xL xH yL yH (m=0 normal mode)
        val xL = (widthBytes and 0xFF).toByte()
        val xH = ((widthBytes ushr 8) and 0xFF).toByte()
        val yL = (height and 0xFF).toByte()
        val yH = ((height ushr 8) and 0xFF).toByte()
        out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, xL, xH, yL, yH))

        for (y in 0 until height) {
            val rowOffset = y * width
            for (bx in 0 until widthBytes) {
                var byteVal = 0
                for (bit in 0 until 8) {
                    val x = (bx * 8) + bit
                    if (x < width) {
                        val pixel = pixels[rowOffset + x]
                        val alpha = Color.alpha(pixel)
                        val r = Color.red(pixel)
                        val g = Color.green(pixel)
                        val b = Color.blue(pixel)
                        val luminance = (299 * r + 587 * g + 114 * b) / 1000
                        val isBlackDot = alpha >= 128 && luminance < luminanceThreshold
                        if (isBlackDot) {
                            byteVal = byteVal or (1 shl (7 - bit))
                        }
                    }
                }
                out.write(byteVal)
            }
        }

        out.write(byteArrayOf(0x1B, 0x61, 0x00))
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        if (cutPaper) out.write(buildFeedAndCutEscPos(feedLines = 0, partialCut = true))
        return out.toByteArray()
    }

    fun buildBarcodeEscPos(
        data: String,
        symbology: BarcodeSymbology = BarcodeSymbology.CODE128,
        heightDots: Int = 64,
        moduleWidth: Int = 2,
        hriPosition: HriPosition = HriPosition.BELOW,
        align: Align = Align.CENTER,
        feedLines: Int = 1,
        cutPaper: Boolean = false
    ): ByteArray {
        val clean = data.trim().ifBlank { "000000" }
        val encodedPayload = if (symbology == BarcodeSymbology.CODE128 &&
            !clean.startsWith("{A") && !clean.startsWith("{B") && !clean.startsWith("{C")
        ) {
            "{B$clean"
        } else {
            clean
        }
        val dataBytes = encodedPayload.toByteArray(Charsets.US_ASCII)
        require(dataBytes.size in 1..255) { "Barcode payload must be between 1 and 255 bytes." }

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40, 0x1B, 0x61, align.code))
        // GS H n (HRI position)
        out.write(byteArrayOf(0x1D, 0x48, hriPosition.code))
        // GS h n (barcode height)
        out.write(byteArrayOf(0x1D, 0x68, heightDots.coerceIn(24, 255).toByte()))
        // GS w n (module width)
        out.write(byteArrayOf(0x1D, 0x77, moduleWidth.coerceIn(2, 6).toByte()))
        // GS k m n d1..dn (Format 2)
        out.write(byteArrayOf(0x1D, 0x6B, symbology.escPosCode, dataBytes.size.toByte()))
        out.write(dataBytes)
        out.write(byteArrayOf(0x1B, 0x61, 0x00))
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        if (cutPaper) out.write(buildFeedAndCutEscPos(feedLines = 0, partialCut = true))
        return out.toByteArray()
    }

    fun buildQrCodeEscPos(
        payload: String,
        moduleSize: Int = 4,
        ecc: QrErrorCorrection = QrErrorCorrection.M,
        align: Align = Align.CENTER,
        feedLines: Int = 1,
        cutPaper: Boolean = false
    ): ByteArray {
        val data = payload.toByteArray(Charsets.UTF_8)
        val storeLen = data.size + 3
        val pL = (storeLen and 0xFF).toByte()
        val pH = ((storeLen ushr 8) and 0xFF).toByte()

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40, 0x1B, 0x61, align.code))
        // Model 2
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00))
        // Module size
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, moduleSize.coerceIn(2, 10).toByte()))
        // Error correction level
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, ecc.code))
        // Store QR payload
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, pL, pH, 0x31, 0x50, 0x30))
        out.write(data)
        // Print stored symbol
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30))
        out.write(byteArrayOf(0x1B, 0x61, 0x00))
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        if (cutPaper) out.write(buildFeedAndCutEscPos(feedLines = 0, partialCut = true))
        return out.toByteArray()
    }

    fun buildFeedAndCutEscPos(feedLines: Int = 3, partialCut: Boolean = true): ByteArray {
        val out = ByteArrayOutputStream()
        repeat(feedLines.coerceIn(0, 8)) { out.write('\n'.code) }
        out.write(byteArrayOf(0x1D, 0x56, if (partialCut) 0x42 else 0x41, 0x00))
        return out.toByteArray()
    }

    // --- High-level Printing Methods ---

    suspend fun printText(
        text: String,
        align: Align = Align.LEFT,
        bold: Boolean = false,
        underline: Boolean = false,
        doubleWidth: Boolean = false,
        doubleHeight: Boolean = false,
        feedLines: Int = 1,
        cutPaper: Boolean = false,
        targetDeviceAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<Int> {
        val commands = buildTextEscPos(
            text = text,
            align = align,
            bold = bold,
            underline = underline,
            doubleWidth = doubleWidth,
            doubleHeight = doubleHeight,
            feedLines = feedLines,
            cutPaper = cutPaper
        )
        return writeRaw(commands, targetDeviceAddress, fallbackToUsb)
    }

    suspend fun printImage(
        bitmap: Bitmap,
        maxWidthPx: Int = DEFAULT_THERMAL_WIDTH_PX,
        align: Align = Align.CENTER,
        luminanceThreshold: Int = 128,
        feedLines: Int = 1,
        cutPaper: Boolean = false,
        targetDeviceAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<Int> {
        val commands = buildImageEscPos(
            bitmap = bitmap,
            maxWidthPx = maxWidthPx,
            align = align,
            luminanceThreshold = luminanceThreshold,
            feedLines = feedLines,
            cutPaper = cutPaper
        )
        return writeRaw(commands, targetDeviceAddress, fallbackToUsb)
    }

    suspend fun printBarcode(
        data: String,
        symbology: BarcodeSymbology = BarcodeSymbology.CODE128,
        heightDots: Int = 64,
        moduleWidth: Int = 2,
        hriPosition: HriPosition = HriPosition.BELOW,
        align: Align = Align.CENTER,
        feedLines: Int = 1,
        cutPaper: Boolean = false,
        targetDeviceAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<Int> {
        val commands = buildBarcodeEscPos(
            data = data,
            symbology = symbology,
            heightDots = heightDots,
            moduleWidth = moduleWidth,
            hriPosition = hriPosition,
            align = align,
            feedLines = feedLines,
            cutPaper = cutPaper
        )
        return writeRaw(commands, targetDeviceAddress, fallbackToUsb)
    }

    suspend fun printQrCode(
        payload: String,
        moduleSize: Int = 4,
        ecc: QrErrorCorrection = QrErrorCorrection.M,
        align: Align = Align.CENTER,
        feedLines: Int = 1,
        cutPaper: Boolean = false,
        targetDeviceAddress: String? = null,
        fallbackToUsb: Boolean = true
    ): Result<Int> {
        val commands = buildQrCodeEscPos(
            payload = payload,
            moduleSize = moduleSize,
            ecc = ecc,
            align = align,
            feedLines = feedLines,
            cutPaper = cutPaper
        )
        return writeRaw(commands, targetDeviceAddress, fallbackToUsb)
    }

    @SuppressLint("MissingPermission")
    private fun resolveDevice(adapter: BluetoothAdapter, addressOrName: String): BluetoothDevice? {
        adapter.bondedDevices?.firstOrNull {
            it.address.equals(addressOrName, ignoreCase = true) ||
                it.name.equals(addressOrName, ignoreCase = true)
        }?.let { return it }
        return runCatching { adapter.getRemoteDevice(addressOrName) }.getOrNull()
    }

    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }
}
