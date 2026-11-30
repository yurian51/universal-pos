package space.altavox.ui.hardware

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Sale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThermalPrinterManagerTest {

    @Test
    fun `buildTestPageBytes formats 58mm and 80mm ESC POS test pages`() {
        val page58 = ThermalPrinterManager.buildTestPageBytes(
            businessName = "Altavox Mart",
            printerName = "Xprinter XP-58",
            transport = "BLUETOOTH",
            widthMm = 58
        )
        val str58 = String(page58, Charsets.US_ASCII)
        assertEquals(0x1B.toByte(), page58[0])
        assertEquals(0x40.toByte(), page58[1])
        assertTrue(str58.contains("Altavox Mart"))
        assertTrue(str58.contains("RECEIPT PRINTER TEST PAGE"))
        assertTrue(str58.contains("Transport: BLUETOOTH"))
        assertTrue(str58.contains("Paper Width: 58mm (32 cols)"))
        assertTrue(str58.contains("-".repeat(32)))

        val page80 = ThermalPrinterManager.buildTestPageBytes(
            businessName = "Altavox Mart",
            printerName = "Epson TM-T88 USB",
            transport = "USB",
            widthMm = 80
        )
        val str80 = String(page80, Charsets.US_ASCII)
        assertTrue(str80.contains("Transport: USB"))
        assertTrue(str80.contains("Paper Width: 80mm (48 cols)"))
        assertTrue(str80.contains("-".repeat(48)))
        assertEquals(0x1D.toByte(), page80[page80.size - 4])
        assertEquals(0x56.toByte(), page80[page80.size - 3])
    }

    @Test
    fun `buildCashDrawerKickBytes emits standard ESC p kick pulse`() {
        val bytes = ThermalPrinterManager.buildCashDrawerKickBytes()
        assertArrayEquals(
            byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte()),
            bytes
        )
    }

    @Test
    fun `BluetoothEscPosPrinterManager builds text barcode and QR ESC POS commands`() {
        val textCmd = BluetoothEscPosPrinterManager.buildTextCommands(
            text = "TOTAL 12,500 TZS",
            align = EscPosAlign.CENTER,
            bold = true,
            doubleHeight = true,
            cutPaper = true
        )
        assertEquals(0x1B.toByte(), textCmd[0])
        assertEquals(0x40.toByte(), textCmd[1])
        assertTrue(String(textCmd, Charsets.US_ASCII).contains("TOTAL 12,500 TZS"))
        assertEquals(0x1D.toByte(), textCmd[textCmd.size - 4])
        assertEquals(0x56.toByte(), textCmd[textCmd.size - 3])

        val barcodeCmd = BluetoothEscPosPrinterManager.buildBarcodeCommands(
            data = "INV-9001",
            symbology = EscPosBarcodeType.CODE128,
            heightDots = 72,
            widthModule = 3,
            hriBelow = true
        )
        val barcodeStr = String(barcodeCmd, Charsets.US_ASCII)
        assertTrue(barcodeStr.contains("{BINV-9001"))
        val hasGsK = (0..barcodeCmd.size - 3).any { idx ->
            barcodeCmd[idx] == 0x1D.toByte() &&
                barcodeCmd[idx + 1] == 0x6B.toByte() &&
                barcodeCmd[idx + 2] == EscPosBarcodeType.CODE128.escPosCode
        }
        assertTrue(hasGsK)

        val qrCmd = BluetoothEscPosPrinterManager.buildQrCodeCommands(
            payload = "https://altavox.space/verify?id=INV-9001",
            moduleSize = 4,
            eccLevel = EscPosQrEcc.M
        )
        val hasQrStore = (0..qrCmd.size - 3).any { idx ->
            qrCmd[idx] == 0x1D.toByte() &&
                qrCmd[idx + 1] == 0x28.toByte() &&
                qrCmd[idx + 2] == 0x6B.toByte()
        }
        assertTrue(hasQrStore)
        assertTrue(String(qrCmd, Charsets.US_ASCII).contains("https://altavox.space/verify?id=INV-9001"))
    }

    @Test
    fun `usb and bluetooth helpers fail safely without hardware attached`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(UsbReceiptPrinterUtility.isUsbPrinterId("USB:1:1208:514"))
        assertFalse(UsbReceiptPrinterUtility.isUsbPrinterId("00:11:22:33:44:55"))
        assertFalse(UsbReceiptPrinterUtility.hasPermission(ctx, "USB:999:1208:514"))
        assertTrue(UsbReceiptPrinterUtility.detectConnectedPrinters(ctx).isEmpty())

        val printers = ThermalPrinterManager.listAvailablePrinters(ctx)
        assertNotNull(printers)
        assertTrue(printers.isEmpty())

        val biz = Business(id = "b1", name = "Universal POS", currency = "TZS")
        val branch = Branch(id = "br1", businessId = "b1", name = "Main")
        val sale = Sale(id = "s1", businessId = "b1", branchId = "br1", receiptNumber = "INV-101", totalMinor = 2500L, paidMinor = 2500L)
        val receiptBytes = ThermalPrinterManager.buildEscPosBytes(biz, branch, sale)
        assertTrue(String(receiptBytes, Charsets.US_ASCII).contains("INV-101"))
    }
}
