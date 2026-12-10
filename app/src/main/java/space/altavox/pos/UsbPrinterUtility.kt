package space.altavox.pos

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Android USB Host API utility for Point of Sale thermal receipt printers.
 *
 * Detects attached USB ESC/POS printers via [UsbManager], opens a [UsbDeviceConnection],
 * claims the printer [UsbInterface], and exposes a standard [OutputStream] backed by
 * chunked Bulk OUT transfers for transmitting raw ESC/POS binary command sequences.
 */
class UsbPrinterUtility(private val context: Context) {

    companion object {
        const val ACTION_USB_PERMISSION = "space.altavox.universalpos.USB_PRINTER_PERMISSION"
        const val DEFAULT_TRANSFER_TIMEOUT_MS = 5000

        private val VENDOR_KEYWORDS = listOf(
            "print", "pos", "thermal", "epson", "star", "bixolon", "xprinter", "rongta", "citizen"
        )

        fun formatPrinterId(device: UsbDevice): String =
            "USB:${device.deviceId}:${device.vendorId}:${device.productId}"

        fun isUsbPrinterId(identifier: String?): Boolean =
            identifier?.startsWith("USB:") == true

        fun findPrinterInterface(device: UsbDevice): UsbInterface? {
            for (idx in 0 until device.interfaceCount) {
                val intf = device.getInterface(idx)
                if (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER &&
                    findBulkOutEndpoint(intf) != null
                ) {
                    return intf
                }
            }
            for (idx in 0 until device.interfaceCount) {
                val intf = device.getInterface(idx)
                if (isVendorPrinterInterface(device, intf)) {
                    return intf
                }
            }
            return null
        }

        private fun isVendorPrinterInterface(device: UsbDevice, intf: UsbInterface): Boolean {
            if (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER) return true
            if (intf.interfaceClass != UsbConstants.USB_CLASS_VENDOR_SPEC) return false
            if (findBulkOutEndpoint(intf) == null) return false
            val descriptor = "${device.productName.orEmpty()} ${device.manufacturerName.orEmpty()}"
            return VENDOR_KEYWORDS.any { keyword -> descriptor.contains(keyword, ignoreCase = true) }
        }

        fun findBulkOutEndpoint(intf: UsbInterface): UsbEndpoint? {
            for (epIdx in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(epIdx)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_OUT
                ) {
                    return ep
                }
            }
            if (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                for (epIdx in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(epIdx)
                    if (ep.direction == UsbConstants.USB_DIR_OUT) return ep
                }
            }
            return null
        }
    }

    data class UsbPrinterSession(
        val device: UsbDevice,
        val usbInterface: UsbInterface,
        val bulkOutEndpoint: UsbEndpoint,
        val connection: UsbDeviceConnection,
        val outputStream: UsbPrinterOutputStream
    ) : Closeable {
        override fun close() {
            outputStream.close()
        }
    }

    /**
     * [OutputStream] backed by a claimed [UsbDeviceConnection] and Bulk OUT [UsbEndpoint].
     * Automatically chunks payloads to packet-aligned blocks on [flush] / [close] and
     * releases the claimed USB interface plus device connection when closed.
     */
    class UsbPrinterOutputStream(
        private val connection: UsbDeviceConnection,
        private val endpoint: UsbEndpoint,
        private val usbInterface: UsbInterface,
        private val transferTimeoutMs: Int = DEFAULT_TRANSFER_TIMEOUT_MS,
        chunkSizeBytes: Int = endpoint.maxPacketSize.coerceIn(64, 4096),
        private val onClosed: (() -> Unit)? = null
    ) : OutputStream() {

        private val chunkSize = chunkSizeBytes.coerceIn(64, 16384)
        private val buffer = ByteArrayOutputStream()
        private val lock = Any()

        @Volatile
        var bytesTransferred: Int = 0
            private set

        @Volatile
        private var closed: Boolean = false

        @Throws(IOException::class)
        override fun write(b: Int) {
            synchronized(lock) {
                ensureOpen()
                buffer.write(b)
                if (buffer.size() >= chunkSize) {
                    flushLocked()
                }
            }
        }

        @Throws(IOException::class)
        override fun write(b: ByteArray, off: Int, len: Int) {
            if (off < 0 || len < 0 || off + len > b.size) {
                throw IndexOutOfBoundsException("offset=$off, len=$len, size=${b.size}")
            }
            if (len == 0) return
            synchronized(lock) {
                ensureOpen()
                buffer.write(b, off, len)
                if (buffer.size() >= chunkSize) {
                    flushLocked()
                }
            }
        }

        @Throws(IOException::class)
        override fun flush() {
            synchronized(lock) {
                if (closed) return
                flushLocked()
            }
        }

        @Throws(IOException::class)
        override fun close() {
            var flushError: IOException? = null
            var shouldInvokeCallback = false
            synchronized(lock) {
                if (closed) return
                shouldInvokeCallback = true
                try {
                    if (buffer.size() > 0) {
                        flushLocked()
                    }
                } catch (ioe: IOException) {
                    flushError = ioe
                } finally {
                    closed = true
                    runCatching { connection.releaseInterface(usbInterface) }
                    runCatching { connection.close() }
                }
            }
            if (shouldInvokeCallback) {
                onClosed?.invoke()
            }
            flushError?.let { throw it }
        }

        private fun ensureOpen() {
            if (closed) throw IOException("UsbPrinterOutputStream is closed.")
        }

        @Throws(IOException::class)
        private fun flushLocked() {
            if (buffer.size() == 0) return
            val payload = buffer.toByteArray()
            buffer.reset()
            var offset = 0
            while (offset < payload.size) {
                val len = minOf(chunkSize, payload.size - offset)
                val chunk = if (offset == 0 && len == payload.size) {
                    payload
                } else {
                    payload.copyOfRange(offset, offset + len)
                }
                val transferred = connection.bulkTransfer(endpoint, chunk, len, transferTimeoutMs)
                if (transferred < 0) {
                    throw IOException("USB bulkTransfer failed with code $transferred at offset $offset")
                }
                bytesTransferred += transferred
                offset += len
            }
        }
    }

    private val appContext: Context = context.applicationContext
    private val activeSessionCount = AtomicInteger(0)
    private var usbMonitorReceiver: BroadcastReceiver? = null

    private val _connectionStatus = MutableStateFlow(PrinterConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<PrinterConnectionStatus> = _connectionStatus.asStateFlow()

    private fun usbManager(): UsbManager? =
        appContext.getSystemService(Context.USB_SERVICE) as? UsbManager

    /**
     * Evaluates and emits the real-time USB thermal printer connectivity status
     * ([PrinterConnectionStatus.CONNECTED], [PrinterConnectionStatus.DISCONNECTED],
     * or [PrinterConnectionStatus.BUSY]).
     */
    fun getConnectionStatus(): PrinterConnectionStatus {
        val status = computeConnectionStatus()
        _connectionStatus.value = status
        return status
    }

    private fun computeConnectionStatus(): PrinterConnectionStatus {
        if (activeSessionCount.get() > 0) return PrinterConnectionStatus.BUSY
        val attachedPrinters = detectThermalPrinters()
        val hasPermittedPrinter = attachedPrinters.any { hasPermission(it) }
        return if (hasPermittedPrinter) {
            PrinterConnectionStatus.CONNECTED
        } else {
            PrinterConnectionStatus.DISCONNECTED
        }
    }

    /**
     * Registers a system broadcast listener for USB printer attach, detach, and permission
     * changes so [connectionStatus] updates automatically in real time.
     */
    fun startMonitoring(refreshImmediately: Boolean = true) {
        if (usbMonitorReceiver != null) {
            if (refreshImmediately) getConnectionStatus()
            return
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    UsbManager.ACTION_USB_DEVICE_ATTACHED,
                    UsbManager.ACTION_USB_DEVICE_DETACHED,
                    ACTION_USB_PERMISSION -> getConnectionStatus()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        usbMonitorReceiver = receiver
        if (refreshImmediately) getConnectionStatus()
    }

    fun stopMonitoring() {
        usbMonitorReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        usbMonitorReceiver = null
    }

    fun detectThermalPrinters(): List<UsbDevice> {
        val manager = usbManager() ?: return emptyList()
        return runCatching {
            manager.deviceList.values.filter { device ->
                val intf = findPrinterInterface(device)
                intf != null && findBulkOutEndpoint(intf) != null
            }
        }.getOrDefault(emptyList())
    }

    fun findThermalPrinter(deviceId: String? = null): UsbDevice? {
        val manager = usbManager() ?: return null
        if (deviceId.isNullOrBlank()) {
            return detectThermalPrinters().firstOrNull()
        }
        if (!isUsbPrinterId(deviceId)) return null
        val parts = deviceId.removePrefix("USB:").split(":")
        val targetDeviceId = parts.getOrNull(0)?.toIntOrNull()
        val targetVendorId = parts.getOrNull(1)?.toIntOrNull()
        val targetProductId = parts.getOrNull(2)?.toIntOrNull()
        return manager.deviceList.values.firstOrNull { it.deviceId == targetDeviceId }
            ?: manager.deviceList.values.firstOrNull {
                targetVendorId != null && targetProductId != null &&
                    it.vendorId == targetVendorId && it.productId == targetProductId
            }
    }

    fun hasPermission(device: UsbDevice): Boolean =
        usbManager()?.hasPermission(device) == true

    fun hasPermission(deviceId: String? = null): Boolean {
        val device = findThermalPrinter(deviceId) ?: return false
        return hasPermission(device)
    }

    fun requestPermission(
        device: UsbDevice,
        onResult: (Boolean) -> Unit
    ) {
        val manager = usbManager()
        if (manager == null) {
            onResult(false)
            return
        }
        if (manager.hasPermission(device)) {
            onResult(true)
            return
        }
        val appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_USB_PERMISSION) return
                runCatching { appContext.unregisterReceiver(this) }
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                getConnectionStatus()
                onResult(granted || manager.hasPermission(device))
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val permissionIntent = Intent(ACTION_USB_PERMISSION).apply {
            setPackage(appContext.packageName)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            device.deviceId,
            permissionIntent,
            flags
        )
        runCatching {
            manager.requestPermission(device, pendingIntent)
        }.onFailure {
            runCatching { appContext.unregisterReceiver(receiver) }
            onResult(false)
        }
    }

    /**
     * Opens a [UsbDeviceConnection] to the specified (or first detected) thermal printer,
     * claims its printable [UsbInterface], and returns a [UsbPrinterSession] holding an
     * [OutputStream] for writing ESC/POS command arrays.
     */
    fun openConnection(
        device: UsbDevice? = null,
        timeoutMs: Int = DEFAULT_TRANSFER_TIMEOUT_MS
    ): Result<UsbPrinterSession> = runCatching {
        activeSessionCount.incrementAndGet()
        _connectionStatus.value = PrinterConnectionStatus.BUSY
        try {
            val manager = usbManager() ?: error("USB Host manager unavailable on this device.")
            val targetDevice = device ?: findThermalPrinter(null)
                ?: error("No wired USB thermal printer attached.")
            if (!manager.hasPermission(targetDevice)) {
                error("USB permission not granted for ${targetDevice.productName ?: targetDevice.deviceName}.")
            }
            val printerInterface = findPrinterInterface(targetDevice)
                ?: targetDevice.takeIf { it.interfaceCount > 0 }?.getInterface(0)
                ?: error("No printable USB interface exposed by ${targetDevice.productName ?: targetDevice.deviceName}.")
            val outEndpoint = findBulkOutEndpoint(printerInterface)
                ?: error("No Bulk OUT endpoint available on USB printer ${targetDevice.productName ?: targetDevice.deviceName}.")
            val connection = manager.openDevice(targetDevice)
                ?: error("Unable to open UsbDeviceConnection for ${targetDevice.productName ?: targetDevice.deviceName}.")

            if (!connection.claimInterface(printerInterface, true)) {
                runCatching { connection.close() }
                error("Unable to claim USB printer interface on ${targetDevice.productName ?: targetDevice.deviceName}.")
            }

            val stream = UsbPrinterOutputStream(
                connection = connection,
                endpoint = outEndpoint,
                usbInterface = printerInterface,
                transferTimeoutMs = timeoutMs,
                onClosed = {
                    activeSessionCount.updateAndGet { count -> (count - 1).coerceAtLeast(0) }
                    getConnectionStatus()
                }
            )
            UsbPrinterSession(
                device = targetDevice,
                usbInterface = printerInterface,
                bulkOutEndpoint = outEndpoint,
                connection = connection,
                outputStream = stream
            )
        } catch (err: Throwable) {
            activeSessionCount.updateAndGet { count -> (count - 1).coerceAtLeast(0) }
            getConnectionStatus()
            throw err
        }
    }

    /**
     * Opens and returns a ready-to-write [OutputStream] to the attached USB receipt printer.
     * Closing the returned [OutputStream] flushes pending data, releases the claimed interface,
     * and closes the underlying [UsbDeviceConnection].
     */
    fun openOutputStream(
        deviceId: String? = null,
        timeoutMs: Int = DEFAULT_TRANSFER_TIMEOUT_MS
    ): Result<OutputStream> {
        val device = if (deviceId.isNullOrBlank()) null else findThermalPrinter(deviceId)
            ?: return Result.failure(IllegalStateException("USB printer $deviceId not attached."))
        return openConnection(device = device, timeoutMs = timeoutMs).map { it.outputStream }
    }

    /**
     * Convenience suspend helper to write raw ESC/POS bytes directly via [openOutputStream].
     */
    suspend fun sendRawCommands(
        rawEscPosBytes: ByteArray,
        deviceId: String? = null,
        timeoutMs: Int = DEFAULT_TRANSFER_TIMEOUT_MS
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(rawEscPosBytes.isNotEmpty()) { "ESC/POS command payload is empty." }
            val device = if (deviceId.isNullOrBlank()) {
                findThermalPrinter(null) ?: error("No wired USB thermal printer attached.")
            } else {
                findThermalPrinter(deviceId) ?: error("USB printer $deviceId is not attached.")
            }
            openConnection(device = device, timeoutMs = timeoutMs).getOrThrow().use { session ->
                session.outputStream.write(rawEscPosBytes)
                session.outputStream.flush()
                session.outputStream.bytesTransferred
            }
        }
    }
}
