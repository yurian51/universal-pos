package space.altavox.ui.hardware

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class UsbPrinterDescriptor(
    val deviceId: String,
    val androidDeviceId: Int,
    val name: String,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean,
    val interfaceClass: Int,
    val endpointMaxPacketSize: Int
)

/**
 * USB Host communication utility that detects connected USB ESC/POS receipt printers,
 * manages runtime USB host permissions, and transmits raw ESC/POS byte streams over Bulk OUT.
 * Supports wired printing directly and serves as a reliable fallback when Bluetooth is unavailable.
 */
object UsbReceiptPrinterUtility {
    private const val ACTION_USB_PERMISSION = "space.altavox.universalpos.USB_PRINTER_PERMISSION"
    private const val DEFAULT_TRANSFER_TIMEOUT_MS = 5000

    fun isUsbPrinterId(deviceId: String): Boolean = deviceId.startsWith("USB:")

    internal fun formatDeviceId(dev: UsbDevice): String =
        "USB:${dev.deviceId}:${dev.vendorId}:${dev.productId}"

    internal fun findPrinterInterface(dev: UsbDevice): UsbInterface? =
        space.altavox.pos.UsbPrinterUtility.findPrinterInterface(dev)

    internal fun findBulkOutEndpoint(intf: UsbInterface): UsbEndpoint? =
        space.altavox.pos.UsbPrinterUtility.findBulkOutEndpoint(intf)

    fun detectConnectedPrinters(context: Context): List<UsbPrinterDescriptor> {
        val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        val utility = space.altavox.pos.UsbPrinterUtility(context)
        return utility.detectThermalPrinters().mapNotNull { dev ->
            val intf = findPrinterInterface(dev) ?: return@mapNotNull null
            val outEp = findBulkOutEndpoint(intf) ?: return@mapNotNull null
            UsbPrinterDescriptor(
                deviceId = formatDeviceId(dev),
                androidDeviceId = dev.deviceId,
                name = dev.productName?.takeIf { it.isNotBlank() }
                    ?: "USB Thermal Printer (${dev.vendorId}:${dev.productId})",
                vendorId = dev.vendorId,
                productId = dev.productId,
                hasPermission = usbMgr.hasPermission(dev),
                interfaceClass = intf.interfaceClass,
                endpointMaxPacketSize = outEp.maxPacketSize.coerceAtLeast(64)
            )
        }
    }

    fun findPrinterDevice(context: Context, deviceId: String? = null): UsbDevice? =
        space.altavox.pos.UsbPrinterUtility(context).findThermalPrinter(deviceId)

    fun hasPermission(context: Context, deviceId: String? = null): Boolean =
        space.altavox.pos.UsbPrinterUtility(context).hasPermission(deviceId)

    fun requestPermission(
        context: Context,
        deviceId: String? = null,
        onResult: (Boolean) -> Unit
    ) {
        val utility = space.altavox.pos.UsbPrinterUtility(context)
        val dev = utility.findThermalPrinter(deviceId)
        if (dev == null) {
            onResult(false)
            return
        }
        utility.requestPermission(dev, onResult)
    }

    suspend fun sendRawBytes(
        context: Context,
        rawBytes: ByteArray,
        deviceId: String? = null,
        timeoutMs: Int = DEFAULT_TRANSFER_TIMEOUT_MS
    ): Result<String> = withContext(Dispatchers.IO) {
        val utility = space.altavox.pos.UsbPrinterUtility(context)
        utility.sendRawCommands(rawBytes, deviceId = deviceId, timeoutMs = timeoutMs).map { sent ->
            val label = utility.findThermalPrinter(deviceId)?.let { it.productName ?: it.deviceName }
                ?: "USB Thermal Printer"
            "Printed $sent ESC/POS bytes via USB OutputStream to $label"
        }
    }
}
