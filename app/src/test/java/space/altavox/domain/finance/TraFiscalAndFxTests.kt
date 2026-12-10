package space.altavox.domain.finance

import space.altavox.domain.ai.AiModelAdapter
import space.altavox.domain.ai.AiOrchestrator
import space.altavox.domain.model.Business
import space.altavox.domain.model.Sale
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TraFiscalAndFxTests {

    @Test
    fun posCalculator_usesExactBigDecimalRoundingForExclusiveAndInclusiveTax() {
        val items = listOf(
            CartItem(
                productId = "p1",
                name = "Solar Inverter 5kVA",
                sku = "SOL-5K",
                unit = "Unit",
                qty = 3L,
                availableStock = 10L,
                unitCostMinor = 1_200_000L,
                unitPriceMinor = 1_555_555L,
                lineDiscountMinor = 0L,
                taxRateBps = 1800L
            )
        )
        val excl = PosCalculator.calculateSaleTotals(
            items = items,
            cartDiscountPercent = 5,
            taxInclusivePricing = false
        )
        // gross = 4,666,665; 5% discount = 233,333.25 -> 233,333; net = 4,433,332
        // 18% VAT of 4,433,332 = 797,999.76 -> 798,000
        assertEquals(4_666_665L, excl.subtotalMinor)
        assertEquals(233_333L, excl.cartDiscountMinor)
        assertEquals(4_433_332L, excl.taxableAmountMinor)
        assertEquals(798_000L, excl.taxMinor)
        assertEquals(5_231_332L, excl.totalMinor)

        val incl = PosCalculator.calculateSaleTotals(
            items = items,
            cartDiscountMinor = 0L,
            taxInclusivePricing = true
        )
        assertEquals(4_666_665L, incl.totalMinor)
        // 4,666,665 * 1800 / 11800 = 711,864.15 -> 711,864
        assertEquals(711_864L, incl.taxMinor)
        assertEquals(4_666_665L - 711_864L, incl.taxableAmountMinor)
    }

    @Test
    fun moneyFormatter_parsesDecimalInputsWithoutFloatDrift() {
        assertEquals(1999L, MoneyFormatter.parseInputToMinor("19.99", "USD"))
        assertEquals(123456789012L, MoneyFormatter.parseInputToMinor("1234567890.12", "USD"))
        assertEquals(250000L, MoneyFormatter.parseInputToMinor("250,000", "TZS"))
    }

    @Test
    fun currencyExchangeEngine_parsesFxSummaryAndUsesCurrencyMinorUnitScales() {
        val rates = CurrencyExchangeEngine.parseFxRatesSummary("1 USD = 2650 TZS, 1 KES = 20.5 TZS")
        assertTrue(rates.containsKey("USD" to "TZS"))
        assertTrue(rates.containsKey("KES" to "TZS"))

        val usdToTzs = CurrencyExchangeEngine.convertMinorUnits(
            amountMinor = 10_050L, // $100.50
            fromCurrency = "USD",
            toCurrency = "TZS",
            fxRateBaseToQuote = rates.getValue("USD" to "TZS")
        )
        // 100.50 * 2650 = 266,325 TZS
        assertEquals(266_325L, usdToTzs.targetAmountMinor)
        assertEquals("TZS", usdToTzs.targetCurrency)

        val tzsToUsd = CurrencyExchangeEngine.convertMinorUnits(
            amountMinor = 265_000L,
            fromCurrency = "TZS",
            toCurrency = "USD",
            fxRateBaseToQuote = rates.getValue("TZS" to "USD")
        )
        assertEquals(10_000L, tzsToUsd.targetAmountMinor) // $100.00

        val kwdToUsd = CurrencyExchangeEngine.convertMinorUnits(
            amountMinor = 1_000L,
            fromCurrency = "KWD",
            toCurrency = "USD",
            fxRateBaseToQuote = java.math.BigDecimal("1.25")
        )
        assertEquals(125L, kwdToUsd.targetAmountMinor)
    }

    @Test
    fun traFiscalEngine_neverMarksUnconfiguredOrUnsignedReceiptAsFiscalized() {
        val unconfiguredBiz = Business(id = "b_tz", name = "Dar Traders", country = "Tanzania", currency = "TZS", tinNumber = "")
        val sale = Sale(
            id = "s_1",
            businessId = "b_tz",
            receiptNumber = "RCP-1001",
            idempotencyKey = "idem_1001",
            totalMinor = 118_000L,
            taxMinor = 18_000L,
            status = "COMPLETED"
        )
        val unconfiguredReceipt = TraFiscalEngine.buildFiscalReceipt(unconfiguredBiz, sale, vfdCertConfigured = false)
        assertEquals(CountryFiscalStandard.TANZANIA_TRA_VFD, unconfiguredReceipt.standard)
        assertEquals(FiscalSubmissionStatus.NOT_CONFIGURED, unconfiguredReceipt.status)
        assertEquals(100_000L, unconfiguredReceipt.taxExclusiveMinor)
        assertEquals(64, unconfiguredReceipt.verificationDigestSha256.length)

        val configuredBiz = unconfiguredBiz.copy(tinNumber = "102-334-990", vatNumber = "40-001122-K")
        val pendingReceipt = TraFiscalEngine.buildFiscalReceipt(configuredBiz, sale, vfdCertConfigured = true)
        assertEquals(FiscalSubmissionStatus.PENDING_SUBMISSION, pendingReceipt.status)
        assertFalse(pendingReceipt.status == FiscalSubmissionStatus.FISCALIZED)

        val zReport = TraFiscalEngine.buildDailyZReport(configuredBiz, listOf(sale), vfdCertConfigured = true)
        assertEquals(1, zReport.completedReceiptCount)
        assertEquals(118_000L, zReport.grossSalesMinor)
        assertEquals(18_000L, zReport.netVatMinor)
        assertEquals(FiscalSubmissionStatus.PENDING_SUBMISSION, zReport.status)
    }

    @Test
    fun paymentGatewayRegistry_respectsTenantConfigAndNeverAutoConfirmsMobileMoney() {
        val unconfigured = PaymentGatewayRegistry.adapterFor(PaymentMethod.MPESA)
        assertEquals(GatewayConfigStatus.NOT_CONFIGURED, unconfigured.configStatus)
        val unconfiguredRes = unconfigured.initiatePayment("s1", 10_000L, "MP-1", isOffline = false)
        assertEquals("PENDING_VERIFICATION", unconfiguredRes.status)
        assertEquals(PaymentTransactionStatus.PENDING, unconfiguredRes.txStatus)

        val configuredRes = PaymentGatewayRegistry.adapterFor(
            method = PaymentMethod.AZAMPESA,
            configuredProviders = listOf(
                PaymentProviderConfig(
                    provider = PaymentProviderType.AZAMPESA,
                    organizationId = "b1",
                    hasEncryptedCredentials = true,
                    isEnabled = true
                )
            )
        ).initiatePayment("s2", 20_000L, "AZ-1", isOffline = false)
        assertEquals("PENDING_VERIFICATION", configuredRes.status)
        assertEquals(PaymentTransactionStatus.PROCESSING, configuredRes.txStatus)
        assertTrue(configuredRes.gatewayConfigured)
    }

    @Test
    fun aiOrchestrator_posBotAndExecutiveBrief_stripTagAndReturnGroundedResponse() = runBlocking {
        var capturedPrompt = ""
        val fakeAdapter = object : AiModelAdapter {
            override suspend fun generateStructuredJson(prompt: String, schema: Schema): String {
                capturedPrompt = prompt
                return """
                    {
                      "answer": "Revenue today is TZS 500,000 with 20% net margin.",
                      "calculationNote": "Net Margin = Net Profit / Revenue",
                      "citedMetrics": ["totalRevenueMinor", "netMarginPct"]
                    }
                """.trimIndent()
            }

            override suspend fun generateText(prompt: String): String = ""
        }
        val orchestrator = AiOrchestrator(fakeAdapter)
        val res = orchestrator.answerCommandCenterBot(
            staffPrompt = "@PosBot How is our margin today?",
            groundedDataContext = "totalRevenueMinor: TZS 500,000; Net Profit: TZS 100,000; netMarginPct: 20%",
            language = "en"
        ).getOrThrow()

        assertTrue(res.isAiGenerated)
        assertTrue(res.answer.contains("500,000"))
        assertFalse(capturedPrompt.contains("@PosBot"))
        assertTrue(capturedPrompt.contains("How is our margin today?"))

        val brief = orchestrator.generateExecutiveBrief(
            "totalRevenueMinor: TZS 500,000; netMarginPct: 20%",
            "sw"
        ).getOrThrow()
        assertTrue(capturedPrompt.contains("Swahili"))
        assertEquals(2, brief.sourceRefs.size)
    }
}
