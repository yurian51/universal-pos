package space.altavox.pos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BluetoothPrinterManagerAndUsbUtilityTest {

    @Test
    fun `BluetoothPrinterManager builds ESC POS text barcode and QR commands`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val manager = BluetoothPrinterManager(ctx)

        val textBytes = manager.buildTextEscPos(
            text = "RECEIPT #402",
            align = BluetoothPrinterManager.Align.CENTER,
            bold = true,
            underline = true,
            doubleWidth = true,
            doubleHeight = true,
            cutPaper = true
        )
        assertEquals(0x1B.toByte(), textBytes[0])
        assertEquals(0x40.toByte(), textBytes[1])
        assertTrue(String(textBytes, Charsets.US_ASCII).contains("RECEIPT #402"))
        // Partial cut GS V 0x42 0x00 at end
        assertEquals(0x1D.toByte(), textBytes[textBytes.size - 4])
        assertEquals(0x56.toByte(), textBytes[textBytes.size - 3])
        assertEquals(0x42.toByte(), textBytes[textBytes.size - 2])

        val barcodeBytes = manager.buildBarcodeEscPos(
            data = "89012345",
            symbology = BluetoothPrinterManager.BarcodeSymbology.CODE128,
            heightDots = 80,
            moduleWidth = 3,
            hriPosition = BluetoothPrinterManager.HriPosition.BELOW
        )
        assertTrue(String(barcodeBytes, Charsets.US_ASCII).contains("{B89012345"))
        val hasBarcodeCmd = (0..barcodeBytes.size - 3).any { idx ->
            barcodeBytes[idx] == 0x1D.toByte() &&
                barcodeBytes[idx + 1] == 0x6B.toByte() &&
                barcodeBytes[idx + 2] == BluetoothPrinterManager.BarcodeSymbology.CODE128.escPosCode
        }
        assertTrue(hasBarcodeCmd)

        val qrBytes = manager.buildQrCodeEscPos(
            payload = "https://altavox.space/r/402",
            moduleSize = 5,
            ecc = BluetoothPrinterManager.QrErrorCorrection.Q
        )
        assertTrue(String(qrBytes, Charsets.US_ASCII).contains("https://altavox.space/r/402"))
        val hasQrStore = (0..qrBytes.size - 3).any { idx ->
            qrBytes[idx] == 0x1D.toByte() &&
                qrBytes[idx + 1] == 0x28.toByte() &&
                qrBytes[idx + 2] == 0x6B.toByte()
        }
        assertTrue(hasQrStore)
    }

    @Test
    fun `BluetoothPrinterManager encodes raster GS v 0 bitmap image bytes accurately`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val manager = BluetoothPrinterManager(ctx)

        // Create an 8x2 bitmap: row 0 = alternating black/white (10101010 = 0xAA), row 1 = all black (0xFF)
        val bitmap = Bitmap.createBitmap(8, 2, Bitmap.Config.ARGB_8888)
        for (x in 0 until 8) {
            bitmap.setPixel(x, 0, if (x % 2 == 0) Color.BLACK else Color.WHITE)
            bitmap.setPixel(x, 1, Color.BLACK)
        }

        val cmd = manager.buildImageEscPos(
            bitmap = bitmap,
            maxWidthPx = 384,
            align = BluetoothPrinterManager.Align.CENTER,
            feedLines = 0,
            cutPaper = false
        )

        // Locate GS v 0 (0x1D, 0x76, 0x30, 0x00, xL, xH, yL, yH)
        val headerIdx = (0..cmd.size - 8).firstOrNull { idx ->
            cmd[idx] == 0x1D.toByte() &&
                cmd[idx + 1] == 0x76.toByte() &&
                cmd[idx + 2] == 0x30.toByte() &&
                cmd[idx + 3] == 0x00.toByte()
        }
        assertTrue("Expected GS v 0 raster image command header", headerIdx != null)
        val idx = headerIdx!!
        assertEquals(0x01.toByte(), cmd[idx + 4]) // xL = 1 byte (8 pixels)
        assertEquals(0x00.toByte(), cmd[idx + 5]) // xH = 0
        assertEquals(0x02.toByte(), cmd[idx + 6]) // yL = 2 rows
        assertEquals(0x00.toByte(), cmd[idx + 7]) // yH = 0
        assertEquals(0xAA.toByte(), cmd[idx + 8]) // row 0: 10101010
        assertEquals(0xFF.toByte(), cmd[idx + 9]) // row 1: 11111111
    }

    @Test
    fun `UsbPrinterUtility and BluetoothPrinterManager fail gracefully without attached hardware or permissions`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val usbUtility = UsbPrinterUtility(ctx)
        assertTrue(UsbPrinterUtility.isUsbPrinterId("USB:1:1208:514"))
        assertFalse(UsbPrinterUtility.isUsbPrinterId("AA:BB:CC:DD:EE:FF"))
        assertTrue(usbUtility.detectThermalPrinters().isEmpty())
        assertFalse(usbUtility.hasPermission("USB:1:1208:514"))

        val streamResult = usbUtility.openOutputStream()
        assertTrue(streamResult.isFailure)

        val sendResult = usbUtility.sendRawCommands(byteArrayOf(0x1B, 0x40))
        assertTrue(sendResult.isFailure)

        assertEquals(PrinterConnectionStatus.DISCONNECTED, usbUtility.getConnectionStatus())
        assertEquals(PrinterConnectionStatus.DISCONNECTED, usbUtility.connectionStatus.value)
        usbUtility.startMonitoring()
        assertEquals(PrinterConnectionStatus.DISCONNECTED, usbUtility.connectionStatus.value)
        usbUtility.stopMonitoring()

        val btManager = BluetoothPrinterManager(ctx, usbUtility)
        assertFalse(btManager.isConnected)
        assertEquals(PrinterConnectionStatus.DISCONNECTED, btManager.getConnectionStatus())
        assertEquals(PrinterConnectionStatus.DISCONNECTED, btManager.connectionStatus.value)
        btManager.startMonitoring()
        assertEquals(PrinterConnectionStatus.DISCONNECTED, btManager.connectionStatus.value)
        btManager.stopMonitoring()
        assertTrue(btManager.getBondedPrinters().isEmpty())
        assertTrue(btManager.startScan().isFailure)
        assertTrue(btManager.bondDevice("AA:BB:CC:DD:EE:FF").isFailure)
        assertTrue(btManager.printText("Test receipt").isFailure)
        btManager.close()
    }
}
