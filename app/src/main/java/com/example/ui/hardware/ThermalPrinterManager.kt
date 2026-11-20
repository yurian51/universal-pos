package com.example.ui.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.domain.model.AppBrand
import com.example.domain.model.Branch
import com.example.domain.model.Business
import com.example.domain.model.Sale
import com.example.ui.export.ReceiptAndExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class ThermalPrinterDevice(
    val id: String,
    val name: String,
    val transport: String // "BLUETOOTH" or "USB"
)

object ThermalPrinterManager {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun hasBluetoothPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun listAvailablePrinters(context: Context): List<ThermalPrinterDevice> {
        val devices = mutableListOf<ThermalPrinterDevice>()
        if (hasBluetoothPermission(context)) {
            runCatching {
                val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                btMgr?.adapter?.bondedDevices?.forEach { dev ->
                    devices.add(
                        ThermalPrinterDevice(
                            id = dev.address ?: dev.name.orEmpty(),
                            name = dev.name ?: "Bluetooth Device (${dev.address})",
                            transport = "BLUETOOTH"
                        )
                    )
                }
            }
        }
        runCatching {
            val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            usbMgr?.deviceList?.values?.forEach { usbDev ->
                val isPrinter = (0 until usbDev.interfaceCount).any { idx ->
                    usbDev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_PRINTER
                }
                if (isPrinter) {
                    devices.add(
                        ThermalPrinterDevice(
                            id = "USB:${usbDev.deviceId}:${usbDev.vendorId}:${usbDev.productId}",
                            name = usbDev.productName ?: "USB Thermal Printer (${usbDev.vendorId}:${usbDev.productId})",
                            transport = "USB"
                        )
                    )
                }
            }
        }
        return devices
    }

    fun buildEscPosQrCommands(payload: String, moduleSize: Int = 3): ByteArray {
        val data = payload.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        val storeLen = data.size + 3
        val pL = (storeLen and 0xFF).toByte()
        val pH = ((storeLen ushr 8) and 0xFF).toByte()
        // Select Model 2: GS ( k 4 0 49 65 50 0
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00))
        // Set module size (dots): GS ( k 3 0 49 67 n
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, moduleSize.coerceIn(2, 10).toByte()))
        // Set ECC Level L (48): GS ( k 3 0 49 69 48
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, 0x30))
        // Store QR data: GS ( k pL pH 49 80 48 <data>
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, pL, pH, 0x31, 0x50, 0x30))
        out.write(data)
        // Print stored QR symbol: GS ( k 3 0 49 81 48
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30))
        return out.toByteArray()
    }

    fun buildEscPosBytes(
        business: Business,
        branch: Branch?,
        sale: Sale
    ): ByteArray {
        val currency = business.currency.ifBlank { "TZS" }
        val text = ReceiptAndExportHelper.buildThermalReceiptText(business, branch, sale)
        val qrPayload = com.example.domain.engines.CommerceIdentityEngine.buildReceiptVerificationPayload(sale, currency)
        val qrModuleSize = when (business.receiptQrSize.uppercase()) {
            "SMALL" -> 2
            "STANDARD" -> 4
            else -> 3
        }
        val out = ByteArrayOutputStream()
        // ESC @ (Initialize printer)
        out.write(byteArrayOf(0x1B, 0x40))
        if (business.receiptHeaderNote.isNotBlank()) {
            out.write(byteArrayOf(0x1B, 0x61, 0x01))
            out.write("${business.receiptHeaderNote}\n".toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0x1B, 0x61, 0x00))
        }
        // Body ASCII/UTF-8 safe lines
        val safeText = text.replace("\r\n", "\n")
        out.write(safeText.toByteArray(Charsets.US_ASCII))
        out.write("\n".toByteArray(Charsets.US_ASCII))
        // Centered compact QR code + verification label + footer
        out.write(byteArrayOf(0x1B, 0x61, 0x01))
        if (business.showQrOnReceipt) {
            out.write(buildEscPosQrCommands(qrPayload, moduleSize = qrModuleSize))
            out.write("\nScan QR to verify receipt\n".toByteArray(Charsets.US_ASCII))
        }
        out.write("${AppBrand.DEVELOPER_ATTRIBUTION}\n${AppBrand.OFFICIAL_WEBSITE}\n\n\n".toByteArray(Charsets.US_ASCII))
        // GS V 66 0 (Partial paper cut)
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        return out.toByteArray()
    }

    @SuppressLint("MissingPermission")
    suspend fun printEscPos(
        context: Context,
        deviceId: String,
        payload: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        if (deviceId.startsWith("USB:")) {
            return@withContext printOverUsb(context, deviceId, payload)
        }
        if (!hasBluetoothPermission(context)) {
            return@withContext Result.failure(IllegalStateException("Bluetooth permission required to print over Bluetooth."))
        }
        return@withContext runCatching {
            val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btMgr?.adapter ?: error("Bluetooth adapter unavailable on this device.")
            if (!adapter.isEnabled) error("Bluetooth is disabled. Enable Bluetooth to connect thermal printer.")
            val device = adapter.bondedDevices?.firstOrNull { it.address == deviceId || it.name == deviceId }
                ?: error("Paired Bluetooth thermal printer ($deviceId) not found.")
            device.createRfcommSocketToServiceRecord(SPP_UUID).use { socket ->
                socket.connect()
                socket.outputStream.write(payload)
                socket.outputStream.flush()
            }
            "Sent ${payload.size} ESC/POS bytes to ${device.name ?: device.address}"
        }
    }

    private fun printOverUsb(
        context: Context,
        deviceId: String,
        payload: ByteArray
    ): Result<String> = runCatching {
        val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: error("USB Host manager unavailable.")
        val targetId = deviceId.removePrefix("USB:").substringBefore(":").toIntOrNull()
        val dev: UsbDevice = usbMgr.deviceList.values.firstOrNull { it.deviceId == targetId }
            ?: error("USB printer not attached.")
        if (!usbMgr.hasPermission(dev)) {
            error("USB permission not granted for ${dev.productName ?: dev.deviceName}.")
        }
        val intf = (0 until dev.interfaceCount).map { dev.getInterface(it) }
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_PRINTER }
            ?: dev.getInterface(0)
        val outEp = (0 until intf.endpointCount).map { intf.getEndpoint(it) }
            .firstOrNull { it.direction == UsbConstants.USB_DIR_OUT }
            ?: error("No bulk OUT endpoint on USB printer.")
        val conn = usbMgr.openDevice(dev) ?: error("Unable to open USB printer connection.")
        try {
            conn.claimInterface(intf, true)
            val transferred = conn.bulkTransfer(outEp, payload, payload.size, 5000)
            if (transferred < 0) error("USB bulkTransfer failed ($transferred)")
            "Sent $transferred ESC/POS bytes via USB to ${dev.productName ?: dev.deviceName}"
        } finally {
            conn.releaseInterface(intf)
            conn.close()
        }
    }
}
