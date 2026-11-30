package space.altavox.domain.automation

data class CountryComplianceProfile(
    val countryCode: String,
    val countryName: String,
    val currencyCode: String,
    val defaultLocale: String,
    val defaultTimezone: String,
    val standardVatBps: Long,
    val taxInclusiveDefault: Boolean,
    val fiscalAuthorityName: String,
    val fiscalIntegrationMode: String,
    val receiptFormatSpec: String,
    val supportedPaymentRails: List<String>,
    val localNotificationChannels: List<String>,
    val complianceNotes: String
)

/**
 * Multi-country compliance registry: never assumes a single country's tax, currency,
 * receipt format, or payment rail applies globally.
 */
object MultiCountryAutomationEngine {
    val profiles: List<CountryComplianceProfile> = listOf(
        CountryComplianceProfile(
            countryCode = "TZ",
            countryName = "Tanzania",
            currencyCode = "TZS",
            defaultLocale = "sw",
            defaultTimezone = "Africa/Dar_es_Salaam",
            standardVatBps = 1800L,
            taxInclusiveDefault = true,
            fiscalAuthorityName = "TRA VFD",
            fiscalIntegrationMode = "TRA_VFD_Z_REPORT",
            receiptFormatSpec = "TIN + VRN + Verification QR (UPOS/TRA)",
            supportedPaymentRails = listOf("MPESA", "AIRTEL_MONEY", "MIXX_BY_YAS", "HALOPESA", "AZAMPESA", "BANK_TRANSFER"),
            localNotificationChannels = listOf("SMS_BEEM", "WHATSAPP_BUSINESS", "EMAIL_SMTP"),
            complianceNotes = "VAT 18% standard, 0% exempt/zero-rated; TIN required for B2B invoices."
        ),
        CountryComplianceProfile(
            countryCode = "KE",
            countryName = "Kenya",
            currencyCode = "KES",
            defaultLocale = "en",
            defaultTimezone = "Africa/Nairobi",
            standardVatBps = 1600L,
            taxInclusiveDefault = true,
            fiscalAuthorityName = "KRA eTIMS",
            fiscalIntegrationMode = "KRA_ETIMS_VSCU",
            receiptFormatSpec = "KRA PIN + CU Serial + eTIMS QR",
            supportedPaymentRails = listOf("MPESA", "AIRTEL_MONEY", "BANK_TRANSFER", "CARD"),
            localNotificationChannels = listOf("SMS_AFRICAS_TALKING", "WHATSAPP_BUSINESS", "EMAIL_SMTP"),
            complianceNotes = "VAT 16% standard; KRA eTIMS control unit transmission per tax invoice."
        ),
        CountryComplianceProfile(
            countryCode = "UG",
            countryName = "Uganda",
            currencyCode = "UGX",
            defaultLocale = "en",
            defaultTimezone = "Africa/Kampala",
            standardVatBps = 1800L,
            taxInclusiveDefault = true,
            fiscalAuthorityName = "URA EFRIS",
            fiscalIntegrationMode = "URA_EFRIS_API",
            receiptFormatSpec = "URA TIN + FDN + Verification Code",
            supportedPaymentRails = listOf("AIRTEL_MONEY", "BANK_TRANSFER", "CARD"),
            localNotificationChannels = listOf("SMS_AFRICAS_TALKING", "EMAIL_SMTP"),
            complianceNotes = "VAT 18% standard; EFRIS fiscal document number mandatory for VAT-registered merchants."
        ),
        CountryComplianceProfile(
            countryCode = "RW",
            countryName = "Rwanda",
            currencyCode = "RWF",
            defaultLocale = "en",
            defaultTimezone = "Africa/Kigali",
            standardVatBps = 1800L,
            taxInclusiveDefault = true,
            fiscalAuthorityName = "RRA EBM 2.1",
            fiscalIntegrationMode = "RRA_EBM_VSDC",
            receiptFormatSpec = "TIN + MRC + SDC Receipt Signature",
            supportedPaymentRails = listOf("AIRTEL_MONEY", "BANK_TRANSFER", "CARD"),
            localNotificationChannels = listOf("SMS_GATEWAY", "EMAIL_SMTP"),
            complianceNotes = "VAT 18% standard; RRA VSDC signing for all sales and credit notes."
        ),
        CountryComplianceProfile(
            countryCode = "AE",
            countryName = "United Arab Emirates",
            currencyCode = "AED",
            defaultLocale = "ar",
            defaultTimezone = "Asia/Dubai",
            standardVatBps = 500L,
            taxInclusiveDefault = true,
            fiscalAuthorityName = "UAE FTA",
            fiscalIntegrationMode = "FTA_TAX_INVOICE",
            receiptFormatSpec = "Bilingual EN/AR Tax Invoice + TRN",
            supportedPaymentRails = listOf("CARD", "BANK_TRANSFER"),
            localNotificationChannels = listOf("WHATSAPP_BUSINESS", "EMAIL_SMTP"),
            complianceNotes = "VAT 5% standard; Tax Registration Number (TRN) and Arabic labels required."
        ),
        CountryComplianceProfile(
            countryCode = "GB",
            countryName = "United Kingdom",
            currencyCode = "GBP",
            defaultLocale = "en",
            defaultTimezone = "Europe/London",
            standardVatBps = 2000L,
            taxInclusiveDefault = true,
            fiscalAuthorityName = "HMRC MTD",
            fiscalIntegrationMode = "HMRC_MTD_VAT",
            receiptFormatSpec = "VAT Number + Simplified/Full VAT Breakdown",
            supportedPaymentRails = listOf("CARD", "BANK_TRANSFER"),
            localNotificationChannels = listOf("EMAIL_SMTP", "SMS_TWILIO"),
            complianceNotes = "Standard VAT 20%, reduced 5%, zero-rated 0%; Making Tax Digital export."
        ),
        CountryComplianceProfile(
            countryCode = "US",
            countryName = "United States",
            currencyCode = "USD",
            defaultLocale = "en",
            defaultTimezone = "America/New_York",
            standardVatBps = 825L,
            taxInclusiveDefault = false,
            fiscalAuthorityName = "State & Local Sales Tax",
            fiscalIntegrationMode = "TAX_EXCLUSIVE_JURISDICTION",
            receiptFormatSpec = "Pre-tax Subtotal + State/Local Tax + Total",
            supportedPaymentRails = listOf("CARD", "BANK_TRANSFER"),
            localNotificationChannels = listOf("SMS_TWILIO", "EMAIL_SMTP"),
            complianceNotes = "Tax-exclusive pricing default; jurisdiction tax rate configured per branch."
        )
    )

    fun profileFor(countryCodeOrName: String): CountryComplianceProfile {
        val needle = countryCodeOrName.trim()
        return profiles.firstOrNull {
            it.countryCode.equals(needle, ignoreCase = true) ||
                it.countryName.equals(needle, ignoreCase = true)
        } ?: profiles.first()
    }

    fun buildOnboardingEvent(
        organizationId: String,
        branchId: String,
        profile: CountryComplianceProfile
    ): PosDomainEvent = PosDomainEvent(
        eventType = AutomationEventTypes.COUNTRY_ONBOARDED,
        organizationId = organizationId,
        branchId = branchId,
        correlationId = "country_${profile.countryCode}_${System.currentTimeMillis()}",
        idempotencyKey = "onboard_${organizationId}_${profile.countryCode}_${profile.standardVatBps}",
        entityType = "COUNTRY_PROFILE",
        entityId = profile.countryCode,
        minimalPayload = mapOf(
            "countryCode" to profile.countryCode,
            "countryName" to profile.countryName,
            "currency" to profile.currencyCode,
            "timezone" to profile.defaultTimezone,
            "taxRateBps" to profile.standardVatBps.toString(),
            "taxInclusive" to profile.taxInclusiveDefault.toString(),
            "fiscalMode" to profile.fiscalIntegrationMode,
            "paymentRails" to profile.supportedPaymentRails.joinToString(",")
        )
    )
}
