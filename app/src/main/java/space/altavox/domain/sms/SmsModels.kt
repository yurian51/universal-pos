package space.altavox.domain.sms

enum class SmsCategory(val code: String, val labelEn: String, val labelSw: String, val requiresSupportFooter: Boolean = true) {
    WELCOME("WELCOME", "Welcome Message", "Ujumbe wa Kukaribisha"),
    DEBT_REMINDER("DEBT_REMINDER", "Debt Reminder", "Kumbusho la Deni"),
    PAYMENT_CONFIRMATION("PAYMENT_CONFIRMATION", "Payment Confirmation", "Uthibitisho wa Malipo"),
    PARTIAL_PAYMENT("PARTIAL_PAYMENT", "Partial Payment", "Malipo ya Awamu"),
    INVOICE_NOTIFICATION("INVOICE_NOTIFICATION", "Invoice Notification", "Taarifa ya Ankara"),
    INVOICE_OVERDUE("INVOICE_OVERDUE", "Overdue Invoice", "Ankara Iliyochelewa"),
    SALES_RECEIPT("SALES_RECEIPT", "Sales Receipt", "Risiti ya Mauzo"),
    LOW_STOCK_ALERT("LOW_STOCK_ALERT", "Low Stock Alert", "Tahadhari ya Bidhaa Kupungua", false),
    SECURITY_ALERT("SECURITY_ALERT", "Security Alert", "Tahadhari ya Usalama", false),
    OTP("OTP", "Verification OTP", "Namba ya Siri (OTP)", false),
    INTERNAL_ALERT("INTERNAL_ALERT", "Internal Alert", "Taarifa za Ndani", false),
    BULK_CAMPAIGN("BULK_CAMPAIGN", "Bulk SMS", "SMS kwa Wengi"),
    CUSTOM("CUSTOM", "Custom SMS", "Ujumbe Maalum");

    companion object {
        fun fromCode(raw: String): SmsCategory =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: CUSTOM
    }
}

enum class SmsDeliveryStatus(val code: String, val labelEn: String, val labelSw: String, val isTerminal: Boolean) {
    LOCALLY_QUEUED("LOCALLY_QUEUED", "Queued Offline", "Kwenye Foleni (Offline)", false),
    AWAITING_RETRY("AWAITING_RETRY", "Awaiting Retry", "Inasubiri Kujaribu Tena", false),
    QUEUED("QUEUED", "Queued on UPESI", "Kwenye Foleni UPESI", false),
    PROCESSING("PROCESSING", "Processing", "Inashughulikiwa", false),
    SENT("SENT", "Sent to Operator", "Imetumwa kwa Mtandao", false),
    DELIVERED("DELIVERED", "Delivered", "Imefika", true),
    FAILED("FAILED", "Failed", "Imeshindwa", true),
    UNDELIVERED("UNDELIVERED", "Undelivered", "Haikufika", true),
    REJECTED("REJECTED", "Rejected", "Imekataliwa", true),
    UNKNOWN("UNKNOWN", "Unknown Status", "Hali Haijulikani", false);

    companion object {
        fun fromCode(raw: String): SmsDeliveryStatus = when (raw.trim().uppercase()) {
            "LOCALLY_QUEUED" -> LOCALLY_QUEUED
            "AWAITING_RETRY", "RETRYING" -> AWAITING_RETRY
            "QUEUED", "PENDING", "SCHEDULED", "AWAITING_APPROVAL" -> QUEUED
            "PROCESSING", "ACCEPTED" -> PROCESSING
            "SENT", "SUBMITTED", "ENROUTE", "EN_ROUTE" -> SENT
            "DELIVERED", "DELIVRD" -> DELIVERED
            "FAILED" -> FAILED
            "UNDELIVERED", "UNDELIV", "EXPIRED", "EXIRD" -> UNDELIVERED
            "REJECTED", "REJECTD", "DND", "OPTED_OUT" -> REJECTED
            else -> UNKNOWN
        }
    }
}

/**
 * Retry count in persisted SMS records represents failed provider submissions.
 * The first failed submission is attempt 1, so a maximum of three total attempts
 * permits retries after failures 1 and 2, but never after failure 3.
 */
object SmsRetryPolicy {
    const val MAX_TOTAL_ATTEMPTS = 3

    fun canRetryAfterFailedAttempt(
        failedAttempts: Int,
        configuredMaxAttempts: Int = MAX_TOTAL_ATTEMPTS
    ): Boolean {
        val effectiveLimit = configuredMaxAttempts.coerceAtLeast(1).coerceAtMost(MAX_TOTAL_ATTEMPTS)
        return failedAttempts in 1 until effectiveLimit
    }
}

enum class SmsMessageLanguage(val code: String, val labelSw: String, val labelEn: String) {
    SWAHILI("sw", "Kiswahili", "Swahili"),
    ENGLISH("en", "Kiingereza", "English");

    companion object {
        fun fromCode(raw: String?): SmsMessageLanguage? = when (raw?.trim()?.lowercase()) {
            "sw", "swahili", "kiswahili" -> SWAHILI
            "en", "english", "kiingereza" -> ENGLISH
            else -> null
        }
    }
}

/**
 * Resolves message language independently from the application's UI locale.
 * Explicit per-message override wins, then the customer's saved preference,
 * then the platform default (Kiswahili).
 */
object SmsMessageLanguageResolver {
    fun resolve(
        manualOverride: String? = null,
        customerPreference: String? = null,
        defaultLanguage: String = "sw"
    ): SmsMessageLanguage =
        SmsMessageLanguage.fromCode(manualOverride)
            ?: SmsMessageLanguage.fromCode(customerPreference)
            ?: SmsMessageLanguage.fromCode(defaultLanguage)
            ?: SmsMessageLanguage.SWAHILI
}

object SmsMessageFooter {
    private val tanzaniaPhonePattern = Regex("(?:255|0)[17]\\d{8}")

    fun appendIfRequired(
        message: String,
        category: SmsCategory,
        businessSupportPhone: String,
        language: SmsMessageLanguage
    ): String? {
        val trimmed = message.trim()
        if (!category.requiresSupportFooter) return trimmed
        if (trimmed.isBlank()) return null

        val normalizedPhone = SmsPartsCalculator.normalizeTanzaniaPhone(businessSupportPhone)
        if (normalizedPhone.isNullOrBlank()) {
            val bodyDigits = trimmed.filter { it.isDigit() }
            return trimmed.takeIf { tanzaniaPhonePattern.containsMatchIn(bodyDigits) }
        }

        val bodyDigits = trimmed.filter(Char::isDigit)
        val phoneDigits = normalizedPhone.filter { it.isDigit() }
        val variants = buildSet {
            add(phoneDigits)
            if (phoneDigits.startsWith("255")) add("0${phoneDigits.drop(3)}")
            if (phoneDigits.startsWith("0")) add("255${phoneDigits.drop(1)}")
        }
        if (variants.any { it.isNotBlank() && bodyDigits.contains(it) }) return trimmed

        val displayPhone = if (normalizedPhone.startsWith("255")) "+$normalizedPhone" else normalizedPhone
        val footer = if (language == SmsMessageLanguage.ENGLISH) {
            "For assistance: $displayPhone"
        } else {
            "Kwa msaada zaidi: $displayPhone"
        }
        return "$trimmed\n$footer"
    }
}

enum class SmsEncodingType {
    GSM7,
    UNICODE
}

data class SmsPartsMetrics(
    val encoding: SmsEncodingType,
    val length: Int,
    val septetCount: Int,
    val partsCount: Int,
    val remainingInCurrentPart: Int,
    val maxCharacters: Int,
    val isValid: Boolean,
    val rejectionReason: String = ""
)

data class SmsSenderIdInfo(
    val id: String,
    val senderId: String,
    val status: String,
    val isDefault: Boolean = false
)

data class SmsBalanceInfo(
    val credits: Double? = null,
    val balanceFormatted: String = "",
    val currency: String = "TZS",
    val accountName: String = "",
    val environment: String = "",
    val sendingPaused: Boolean = false,
    val fetchedAtEpochMs: Long = 0L
)

data class SmsAnalyticsSummary(
    val totalMessages: Int = 0,
    val deliveredCount: Int = 0,
    val sentCount: Int = 0,
    val queuedOrRetryCount: Int = 0,
    val failedCount: Int = 0,
    val unknownCount: Int = 0,
    val totalCreditsUsed: Int = 0,
    val totalEstimatedCostMinor: Long = 0L,
    val byCategory: Map<String, Int> = emptyMap()
)

data class SmsAutomationRuleConfig(
    val ruleKey: String,
    val titleEn: String,
    val titleSw: String,
    val enabled: Boolean,
    val cooldownMinutes: Int = 60,
    val quietHoursStartEat: Int = 21,
    val quietHoursEndEat: Int = 7,
    val branchId: String = "",
    val recipientOverridePhone: String = ""
)

data class SmsGatewayHealthState(
    val backendConfigured: Boolean = false,
    val connected: Boolean = false,
    val providerEnabled: Boolean = false,
    val usePlatformManagedKey: Boolean = false,
    val maskedApiKey: String = "",
    val defaultSenderId: String = "",
    val sendingPaused: Boolean = false,
    val lastVerifiedEpochMs: Long = 0L,
    val lastError: String = ""
)
