package com.example.ui.hardware

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.usb.UsbDevice
import com.example.domain.model.AppBrand
import com.example.domain.model.Branch
import com.example.domain.model.Business
import com.example.domain.model.Sale
import com.example.ui.export.ReceiptAndExportHelper
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ThermalPrinterDevice(
    val id: String,
    val name: String,
    val transport: String, // "BLUETOOTH" or "USB"
    val isUsbPermissionGranted: Boolean = true,
    val vendorId: Int? = null,
    val productId: Int? = null
)

object ThermalPrinterManager {
    fun hasBluetoothPermission(context: Context): Boolean =
        BluetoothEscPosPrinterManager.hasConnectPermission(context)

    fun isUsbDeviceId(deviceId: String): Boolean =
        UsbReceiptPrinterUtility.isUsbPrinterId(deviceId)

    @SuppressLint("MissingPermission")
    fun listAvailablePrinters(context: Context): List<ThermalPrinterDevice> {
        val btDevices = BluetoothEscPosPrinterManager.getBondedPrinters(context).map { dev ->
            ThermalPrinterDevice(
                id = dev.address,
                name = dev.name,
                transport = "BLUETOOTH",
                isUsbPermissionGranted = true
            )
        }
        val usbDevices = UsbReceiptPrinterUtility.detectConnectedPrinters(context).map { dev ->
            ThermalPrinterDevice(
                id = dev.deviceId,
                name = dev.name,
                transport = "USB",
                isUsbPermissionGranted = dev.hasPermission,
                vendorId = dev.vendorId,
                productId = dev.productId
            )
        }
        return btDevices + usbDevices
    }

    fun findUsbDevice(context: Context, deviceId: String): UsbDevice? =
        UsbReceiptPrinterUtility.findPrinterDevice(context, deviceId)

    fun hasUsbPermission(context: Context, deviceId: String): Boolean {
        if (!isUsbDeviceId(deviceId)) return true
        return UsbReceiptPrinterUtility.hasPermission(context, deviceId)
    }

    fun requestUsbPermission(
        context: Context,
        deviceId: String,
        onResult: (Boolean) -> Unit
    ) = UsbReceiptPrinterUtility.requestPermission(context, deviceId, onResult)

    fun buildEscPosQrCommands(payload: String, moduleSize: Int = 3): ByteArray =
        BluetoothEscPosPrinterManager.buildQrCodeCommands(
            payload = payload,
            moduleSize = moduleSize,
            eccLevel = EscPosQrEcc.L,
            align = EscPosAlign.CENTER,
            feedLines = 0
        )

    fun buildCashDrawerKickBytes(): ByteArray =
        byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte())

    fun buildTestPageBytes(
        businessName: String,
        printerName: String,
        transport: String,
        widthMm: Int = 80
    ): ByteArray {
        val cols = if (widthMm <= 58) 32 else 48
        val divider = "-".repeat(cols)
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40))
        out.write(byteArrayOf(0x1B, 0x61, 0x01, 0x1B, 0x45, 0x01))
        out.write("${businessName.ifBlank { AppBrand.APP_NAME }}\n".toByteArray(Charsets.US_ASCII))
        out.write("RECEIPT PRINTER TEST PAGE\n".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0x1B, 0x45, 0x00, 0x1B, 0x61, 0x00))
        out.write("$divider\n".toByteArray(Charsets.US_ASCII))
        out.write("Printer: ${printerName.ifBlank { "Thermal ESC/POS" }}\n".toByteArray(Charsets.US_ASCII))
        out.write("Transport: $transport\n".toByteArray(Charsets.US_ASCII))
        out.write("Paper Width: ${widthMm}mm ($cols cols)\n".toByteArray(Charsets.US_ASCII))
        out.write("Time: $timestamp\n".toByteArray(Charsets.US_ASCII))
        out.write("$divider\n".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0x1B, 0x61, 0x01))
        out.write("ESC/POS Ready for POS Checkout\n".toByteArray(Charsets.US_ASCII))
        out.write("${AppBrand.DEVELOPER_ATTRIBUTION}\n\n\n".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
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
        out.write(byteArrayOf(0x1B, 0x40))
        if (business.receiptHeaderNote.isNotBlank()) {
            out.write(byteArrayOf(0x1B, 0x61, 0x01))
            out.write("${business.receiptHeaderNote}\n".toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0x1B, 0x61, 0x00))
        }
        val safeText = text.replace("\r\n", "\n")
        out.write(safeText.toByteArray(Charsets.US_ASCII))
        out.write("\n".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0x1B, 0x61, 0x01))
        if (business.showQrOnReceipt) {
            out.write(buildEscPosQrCommands(qrPayload, moduleSize = qrModuleSize))
            out.write("\nScan QR to verify receipt\n".toByteArray(Charsets.US_ASCII))
        }
        out.write("${AppBrand.DEVELOPER_ATTRIBUTION}\n${AppBrand.OFFICIAL_WEBSITE}\n\n\n".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        return out.toByteArray()
    }

    suspend fun printEscPos(
        context: Context,
        deviceId: String,
        payload: ByteArray,
        fallbackToUsb: Boolean = true
    ): Result<String> {
        if (isUsbDeviceId(deviceId)) {
            return UsbReceiptPrinterUtility.sendRawBytes(context, payload, deviceId)
        }
        return BluetoothEscPosPrinterManager.sendRawBytes(
            context = context,
            payload = payload,
            targetAddress = deviceId,
            fallbackToUsb = fallbackToUsb
        )
    }

    suspend fun printTestPage(
        context: Context,
        device: ThermalPrinterDevice,
        businessName: String,
        widthMm: Int = 80
    ): Result<String> {
        val bytes = buildTestPageBytes(
            businessName = businessName,
            printerName = device.name,
            transport = device.transport,
            widthMm = widthMm
        )
        return printEscPos(context, device.id, bytes, fallbackToUsb = false)
    }

    suspend fun kickCashDrawer(
        context: Context,
        deviceId: String
    ): Result<String> = printEscPos(context, deviceId, buildCashDrawerKickBytes())
}
