package space.altavox.ui.hardware

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import space.altavox.data.local.Product as LocalProduct
import space.altavox.domain.engines.ScannedCodeKind
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import com.google.mlkit.vision.barcode.common.Barcode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BarcodeScannerCartFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun resolveBarcodeScanResult_matchesCloudProductRoomProductAndReceiptQr() {
        val cloudProduct = Product(
            id = "p_cloud_1",
            name = "Azam Wheat Flour 2kg",
            sku = "FLR-2KG",
            barcode = "6201112223334",
            sellingPriceMinor = 4500L,
            stockQty = 18L
        )
        val roomProduct = LocalProduct(
            id = 7,
            name = "Kilimanjaro Water 1.5L",
            sku = "WAT-150",
            price = 1200.0,
            barcode = "6209998887771",
            stockQuantity = 30
        )
        val sale = Sale(
            id = "sale_1",
            receiptNumber = "INV-2026-011",
            totalMinor = 9000L
        )

        val eanMatch = resolveBarcodeScanResult(
            rawValue = "6201112223334",
            formatLabel = barcodeFormatLabel(Barcode.FORMAT_EAN_13),
            products = listOf(cloudProduct),
            localProducts = listOf(roomProduct),
            sales = listOf(sale),
            isContinuousScan = true
        )
        assertEquals("EAN-13", eanMatch.formatLabel)
        assertEquals("p_cloud_1", eanMatch.matchedProduct?.id)
        assertNull(eanMatch.matchedLocalProduct)
        assertTrue(eanMatch.isContinuousScan)

        val roomMatch = resolveBarcodeScanResult(
            rawValue = "6209998887771",
            formatLabel = barcodeFormatLabel(Barcode.FORMAT_CODE_128),
            products = listOf(cloudProduct),
            localProducts = listOf(roomProduct),
            sales = listOf(sale)
        )
        assertEquals("Code 128", roomMatch.formatLabel)
        assertNull(roomMatch.matchedProduct)
        assertEquals("Kilimanjaro Water 1.5L", roomMatch.matchedLocalProduct?.name)

        val receiptQrMatch = resolveBarcodeScanResult(
            rawValue = "UPOS|REC|UPI-REC-11|INV-2026-011|9000|TZS|SIG123",
            formatLabel = barcodeFormatLabel(Barcode.FORMAT_QR_CODE),
            products = listOf(cloudProduct),
            localProducts = listOf(roomProduct),
            sales = listOf(sale)
        )
        assertEquals("QR Code", receiptQrMatch.formatLabel)
        assertEquals(ScannedCodeKind.RECEIPT_QR, receiptQrMatch.parsedCode.kind)
        assertNotNull(receiptQrMatch.matchedSale)
        assertEquals("INV-2026-011", receiptQrMatch.matchedSale?.receiptNumber)
    }

    @Test
    fun barcodeScannerDialog_addsMatchedProductToCartAndShowsLiveCartSummary() {
        val sampleProduct = Product(
            id = "p_1",
            name = "Mbeya Coffee 250g",
            sku = "COF-250",
            barcode = "6205556667778",
            sellingPriceMinor = 8500L,
            stockQty = 12L
        )
        var cartCount by mutableIntStateOf(0)
        var lastFeedback by mutableStateOf<String?>(null)
        var dismissed by mutableStateOf(false)

        composeRule.setContent {
            MaterialTheme {
                BarcodeScannerDialog(
                    title = "Scan Product / Receipt QR",
                    products = listOf(sampleProduct),
                    allowContinuousMode = true,
                    initialContinuousMode = true,
                    cartItemCount = cartCount,
                    cartTotalFormatted = "TZS ${cartCount * 8500}",
                    lastCartFeedback = lastFeedback,
                    onBarcodeDetected = {},
                    onScanResult = { result ->
                        if (result.matchedProduct != null) {
                            cartCount += 1
                            lastFeedback = "Added ${result.matchedProduct.name} to cart"
                        }
                    },
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("manual_barcode_dialog_input").performTextInput("6205556667778")
        composeRule.onNodeWithTag("use_manual_barcode_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, cartCount)
        composeRule.onNodeWithTag("scanner_dialog_cart_feedback").assertIsDisplayed()
        composeRule.onNodeWithText("Added Mbeya Coffee 250g to cart").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_dialog_cart_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_done_cart_button").performClick()
        composeRule.waitForIdle()

        assertTrue(dismissed)
    }
}
