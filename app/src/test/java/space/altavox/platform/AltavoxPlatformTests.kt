package space.altavox.platform

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import space.altavox.data.security.AndroidKeystoreVault
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.domain.finance.PaymentMethod
import space.altavox.domain.finance.PaymentTransactionStatus
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.hardware.ThermalPrinterManager
import space.altavox.ui.screens.AboutScreen
import space.altavox.ui.theme.UniversalPosTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AltavoxPlatformTests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appBrand_usesUniversalPosAsPublicName() {
        assertEquals("Universal POS", AppBrand.APP_NAME)
        assertEquals("https://altavox.space", AppBrand.OFFICIAL_WEBSITE)
        assertEquals("space.altavox.universalpos", AppBrand.PACKAGE_ID)
        assertEquals("Universal POS", AppBrand.FOOTER_LINE)
    }

    @Test
    fun tanzaniaPayments_includeAzamPesaAndLifecycleStatuses() {
        val statuses = PaymentTransactionStatus.entries.map { it.name }.toSet()
        assertEquals(
            setOf("PENDING", "PROCESSING", "SUCCESS", "FAILED", "CANCELLED", "REVERSED"),
            statuses
        )

        val azam = PaymentGatewayRegistry.adapterFor(PaymentMethod.AZAMPESA)
        val res = azam.initiatePayment("sale_azm_1", 25000L, "AZM-REF-1", isOffline = false)
        assertEquals("PENDING_VERIFICATION", res.status)
        assertEquals(PaymentTransactionStatus.PENDING, res.txStatus)
        assertFalse(res.gatewayConfigured)

        val cash = PaymentGatewayRegistry.adapterFor(PaymentMethod.CASH)
            .initiatePayment("sale_cash_1", 10000L, "", isOffline = false)
        assertEquals(PaymentTransactionStatus.SUCCESS, cash.txStatus)
    }

    @Test
    fun keystoreVault_sealsAndUnsealsEncryptedBackupAndRejectsTampering() {
        val rawJson = """{"businessName":"Mwanza Superstore","totalSales":42}"""
        val envelope = AndroidKeystoreVault.sealBackupEnvelope("biz_1", "Mwanza Superstore", rawJson)
        val parsedEnvelope = org.json.JSONObject(envelope)
        assertEquals("UNIVERSAL_POS_ENCRYPTED_BACKUP_V2", parsedEnvelope.getString("format"))
        assertEquals("Universal POS", parsedEnvelope.getString("developer"))
        assertEquals("https://altavox.space", parsedEnvelope.getString("website"))
        assertFalse(envelope.contains("totalSales"))

        val unsealed = AndroidKeystoreVault.unsealBackupEnvelope(envelope)
        assertTrue(unsealed.isSuccess)
        assertEquals(rawJson, unsealed.getOrNull())

        parsedEnvelope.put("plaintextSha256", "0000")
        val corruptedEnvelope = AndroidKeystoreVault.unsealBackupEnvelope(parsedEnvelope.toString())
        assertTrue(corruptedEnvelope.isFailure)
    }

    @Test
    fun receiptsCsvAndEscPos_useUniversalPosBrandingAndParseSafely() {
        val biz = Business(id = "b_1", name = "Arusha Traders", currency = "TZS", tinNumber = "123-456-789")
        val branch = Branch(id = "br_1", name = "Central", code = "ARU-01")
        val sale = Sale(
            id = "s_1",
            businessId = "b_1",
            branchId = "br_1",
            receiptNumber = "RCP-9001",
            cashierName = "Amina",
            totalMinor = 5000L,
            paidMinor = 5000L,
            paymentSummary = "CASH",
            idempotencyKey = "idem_9001"
        )

        val thermal = ReceiptAndExportHelper.buildThermalReceiptText(biz, branch, sale)
        assertFalse(thermal.contains("Altavox"))
        assertFalse(thermal.contains("altavox.space"))
        assertTrue(thermal.contains("QR UPI: UPI-REC-"))

        val htmlReceipt = ReceiptAndExportHelper.buildReceiptHtml(biz, branch, sale, isA4Invoice = false)
        assertTrue(htmlReceipt.contains("<svg"))
        assertTrue(htmlReceipt.contains("Verify Receipt"))
        assertTrue(htmlReceipt.contains("UPI-REC-"))

        val escPos = ThermalPrinterManager.buildEscPosBytes(biz, branch, sale)
        val escStr = String(escPos, Charsets.US_ASCII)
        assertEquals(0x1B.toByte(), escPos[0])
        assertEquals(0x40.toByte(), escPos[1])
        assertFalse(escStr.contains("Altavox"))
        assertFalse(escStr.contains("altavox.space"))
        assertTrue(escStr.contains("Scan QR to verify receipt"))
        // Verify ESC/POS GS ( k QR command header (0x1D 0x28 0x6B) is present
        val hasGsParenK = (0..escPos.size - 3).any { idx ->
            escPos[idx] == 0x1D.toByte() && escPos[idx + 1] == 0x28.toByte() && escPos[idx + 2] == 0x6B.toByte()
        }
        assertTrue(hasGsParenK)

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val pdfFile = java.io.File(ctx.cacheDir, "test_qr_invoice.pdf")
        val pdfUri = android.net.Uri.fromFile(pdfFile)
        val pdfResult = ReceiptAndExportHelper.writeInvoicePdfToUri(ctx, pdfUri, biz, branch, sale)
        assertTrue("PDF export failed: ${pdfResult.exceptionOrNull()?.stackTraceToString()}", pdfResult.isSuccess)
        assertTrue(pdfFile.exists() && pdfFile.length() > 500L)
        pdfFile.delete()

        val prod = Product(id = "p_1", branchId = "br_1", name = "Sugar 1Kg", sku = "SUG-1", purchasePriceMinor = 2000L, sellingPriceMinor = 3000L, stockQty = 10L)
        val csv = ReceiptAndExportHelper.exportProductsCsv(listOf(prod))
        assertTrue(csv.contains("Universal POS"))
        assertFalse(csv.contains("altavox.space"))
        val parsed = ReceiptAndExportHelper.parseProductsCsv(csv, "br_1")
        assertEquals(1, parsed.size)
        assertEquals("Sugar 1Kg", parsed.first().name)
    }

    @Test
    fun aboutScreen_displaysUniversalPosWithoutDeveloperBranding() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Universal POS", ctx.getString(space.altavox.R.string.app_name))

        composeRule.setContent {
            UniversalPosTheme {
                AboutScreen(
                    deviceSessionId = "POS-DEV-TEST01",
                    preferredPrinterName = "Epson TM-T20III"
                )
            }
        }
        composeRule.onNodeWithText("Universal POS").assertIsDisplayed()
        composeRule.onNodeWithText("Altavox Tech").assertDoesNotExist()
        composeRule.onNodeWithTag("about_developer_attribution").assertDoesNotExist()
        composeRule.onNodeWithTag("about_website_link").assertDoesNotExist()
        composeRule.onNodeWithText("space.altavox.universalpos").assertDoesNotExist()
        composeRule.onNodeWithTag("about_technical_details_toggle").performScrollTo().performClick()
        composeRule.onNodeWithText("space.altavox.universalpos").assertDoesNotExist()
        composeRule.onNodeWithText("Android").performScrollTo().assertIsDisplayed()
    }
}
