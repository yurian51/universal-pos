package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.model.Business
import space.altavox.domain.model.Sale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TanzaniaAdaptersTest {

    @Test
    fun `TRA VFD fiscal engine builds verification URL, XML payload, and never fakes FISCALIZED`() {
        val biz = Business(
            id = "biz_tz",
            name = "Kariakoo Supplies Ltd",
            country = "Tanzania",
            currency = "TZS",
            tinNumber = "102-334-556",
            vatNumber = "40-112233-T"
        )
        val sale = Sale(
            id = "sale_100",
            receiptNumber = "RCP-2026-0100",
            totalMinor = 118_000L,
            taxMinor = 18_000L,
            items = listOf(mapOf("name" to "Thermal Paper 80mm", "qty" to 2L, "unitPriceMinor" to 59_000L))
        )

        val unconfigured = TraFiscalEngine.buildFiscalReceipt(biz, sale, vfdCertConfigured = false)
        assertEquals(FiscalSubmissionStatus.NOT_CONFIGURED, unconfigured.status)
        assertEquals(CountryFiscalStandard.TANZANIA_TRA_VFD, unconfigured.standard)
        assertEquals(100_000L, unconfigured.taxExclusiveMinor)

        val queued = TraFiscalEngine.buildFiscalReceipt(biz, sale, vfdCertConfigured = true)
        assertEquals(FiscalSubmissionStatus.PENDING_SUBMISSION, queued.status)

        val url = TraFiscalEngine.buildTraVerificationUrl("TZVFD99", sale.receiptNumber, queued.verificationDigestSha256)
        assertTrue(url.startsWith("https://verify.tra.go.tz/TZVFD99/RCP-2026-0100/"))

        val xml = TraFiscalEngine.buildTraVfdXmlPayload(biz, sale, zNumber = "0042", vfdCertConfigured = true)
        assertTrue(xml.contains("<TIN>102-334-556</TIN>"))
        assertTrue(xml.contains("<ZNUM>0042</ZNUM>"))
        assertTrue(xml.contains("<TOTALTAXEXCL>100000</TOTALTAXEXCL>"))
        assertTrue(xml.contains("<TOTALVAT>18000</TOTALVAT>"))
    }

    @Test
    fun `Tanzania mobile money normalizer detects local operators and rejects invalid numbers`() {
        assertEquals("255754123456", TanzaniaIntegrationAdapters.normalizeTanzaniaMsisdn("0754 123 456"))
        assertEquals("255713998877", TanzaniaIntegrationAdapters.normalizeTanzaniaMsisdn("+255-713-998-877"))
        assertEquals("255682112233", TanzaniaIntegrationAdapters.normalizeTanzaniaMsisdn("682112233"))
        assertNull(TanzaniaIntegrationAdapters.normalizeTanzaniaMsisdn("12345"))

        assertEquals(TanzaniaTelecomOperator.VODACOM_MPESA, TanzaniaIntegrationAdapters.detectOperator("0754123456"))
        assertEquals(TanzaniaTelecomOperator.AIRTEL_MONEY, TanzaniaIntegrationAdapters.detectOperator("+255784000111"))
        assertEquals(TanzaniaTelecomOperator.MIXX_BY_YAS, TanzaniaIntegrationAdapters.detectOperator("0713000111"))
        assertEquals(TanzaniaTelecomOperator.HALOPESA, TanzaniaIntegrationAdapters.detectOperator("0622000111"))
    }

    @Test
    fun `Gateway readiness checks enforce credentials and HTTPS rather than faking CONNECTED`() {
        val unconfigured = PaymentProviderConfig(
            provider = PaymentProviderType.MPESA_DARAJA,
            organizationId = "biz_tz",
            isEnabled = false
        )
        assertEquals(
            AdapterReadinessStatus.NEEDS_CONFIGURATION,
            TanzaniaIntegrationAdapters.validateGatewayReadiness(unconfigured).status
        )

        val insecureHttp = PaymentProviderConfig(
            provider = PaymentProviderType.AIRTEL_MONEY,
            organizationId = "biz_tz",
            endpointBaseUrl = "http://insecure.example.com",
            merchantShortCode = "123456",
            hasEncryptedCredentials = true,
            isEnabled = true
        )
        assertEquals(
            AdapterReadinessStatus.INVALID_ENDPOINT,
            TanzaniaIntegrationAdapters.validateGatewayReadiness(insecureHttp).status
        )

        val productionReady = PaymentProviderConfig(
            provider = PaymentProviderType.MIXX_BY_YAS,
            organizationId = "biz_tz",
            environment = "PRODUCTION",
            endpointBaseUrl = "https://api.tigo.co.tz/v1/payments",
            merchantShortCode = "554433",
            hasEncryptedCredentials = true,
            isEnabled = true
        )
        val check = TanzaniaIntegrationAdapters.validateGatewayReadiness(productionReady)
        assertEquals(AdapterReadinessStatus.PRODUCTION_READY, check.status)
        assertEquals("api.tigo.co.tz", check.endpointHost)

        val wa = TanzaniaIntegrationAdapters.prepareWhatsAppReceiptMessage(
            recipientPhone = "0754123456",
            businessName = "Kariakoo Supplies",
            receiptNumber = "RCP-01",
            totalFormatted = "TZS 118,000",
            hasCredentials = false
        ).getOrThrow()
        assertEquals("+255754123456", wa.recipientE164)
        assertEquals(AdapterReadinessStatus.NEEDS_CONFIGURATION, wa.status)
    }
}
