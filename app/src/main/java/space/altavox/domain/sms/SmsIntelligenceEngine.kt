package space.altavox.domain.sms

import space.altavox.data.local.SmsRecordEntity

enum class DetectedMessageLanguage(val labelEn: String, val labelSw: String) {
    ENGLISH("English", "Kiingereza"),
    SWAHILI("Kiswahili", "Kiswahili"),
    MIXED("Mixed (EN/SW)", "Mchanganyiko (EN/SW)"),
    UNKNOWN("Undetected", "Haijatambuliwa")
}

data class SensitiveFinding(
    val code: String,
    val labelEn: String,
    val labelSw: String,
    val isBlocking: Boolean
)

data class DuplicateSmsWarning(
    val matchingRecordId: String,
    val matchingReference: String,
    val minutesAgo: Long
)

data class MessageIntelligenceReport(
    val detectedLanguage: DetectedMessageLanguage,
    val suggestedCategory: SmsCategory,
    val sensitiveFindings: List<SensitiveFinding>,
    val hasBlockingRisk: Boolean,
    val duplicateWarning: DuplicateSmsWarning? = null
)

/**
 * Deterministic, offline-first Message Intelligence Engine for Universal POS.
 * Provides EN/SW language detection, PII/secret leak prevention, category recommendation,
 * and duplicate-send protection against recent persisted SMS records.
 */
object SmsIntelligenceEngine {

    private val SWAHILI_MARKERS = setOf(
        "habari", "ndugu", "asante", "karibu", "malipo", "deni", "salio", "risiti",
        "ankara", "tafadhali", "mauzo", "mteja", "biashara", "bidhaa", "kumbukumbu",
        "tarehe", "kiasi", "imepokelewa", "yamepokelewa", "umelipa", "tuma", "ujumbe",
        "kwa", "na", "ya", "wa", "la", "za", "yako", "wako", "lako", "sasa", "leo",
        "muda", "namba", "siri", "usalama", "tahadhari", "imekamilika", "urejesho", "oda"
    )

    private val ENGLISH_MARKERS = setOf(
        "hello", "dear", "thank", "welcome", "payment", "balance", "debt", "receipt",
        "invoice", "please", "sale", "customer", "business", "product", "reference",
        "date", "amount", "received", "confirmed", "reminder", "overdue", "order",
        "refund", "stock", "low", "security", "alert", "code", "verification", "your",
        "the", "for", "from", "with", "today", "due", "total", "failed", "retry"
    )

    private val SECRET_KEY_REGEX = Regex(
        """\b(sk_live_[A-Za-z0-9]{8,}|sk_test_[A-Za-z0-9]{8,}|pk_live_[A-Za-z0-9]{8,}|usms_live_[A-Za-z0-9]{8,}|eyJ[A-Za-z0-9_\-]{12,}\.[A-Za-z0-9_\-]{12,})\b"""
    )
    private val BEARER_REGEX = Regex("""(?i)\bbearer\s+[A-Za-z0-9_\-.]{16,}""")
    private val PASSWORD_HINT_REGEX = Regex("""(?i)\b(password|passcode|nywila|cvv|cvc)\s*[:=]\s*\S+""")
    private val CARD_CANDIDATE_REGEX = Regex("""\b(?:\d[ -]*?){13,19}\b""")

    private const val DEFAULT_DUPLICATE_WINDOW_MS = 10L * 60L * 1000L

    fun analyze(
        message: String,
        normalizedPhone: String? = null,
        recentRecords: List<SmsRecordEntity> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis(),
        duplicateWindowMs: Long = DEFAULT_DUPLICATE_WINDOW_MS
    ): MessageIntelligenceReport {
        val text = message.trim()
        val language = detectLanguage(text)
        val suggestedCategory = suggestCategory(text)
        val findings = scanSensitiveData(text)
        val duplicate = if (!normalizedPhone.isNullOrBlank() && text.isNotBlank()) {
            findRecentDuplicate(text, normalizedPhone, recentRecords, nowEpochMs, duplicateWindowMs)
        } else {
            null
        }
        return MessageIntelligenceReport(
            detectedLanguage = language,
            suggestedCategory = suggestedCategory,
            sensitiveFindings = findings,
            hasBlockingRisk = findings.any { it.isBlocking },
            duplicateWarning = duplicate
        )
    }

    fun detectLanguage(message: String): DetectedMessageLanguage {
        val words = message.lowercase()
            .split(Regex("[^a-z]+"))
            .filter { it.length >= 2 }
        if (words.isEmpty()) return DetectedMessageLanguage.UNKNOWN

        var swHits = 0
        var enHits = 0
        for (w in words) {
            if (w in SWAHILI_MARKERS) swHits++
            if (w in ENGLISH_MARKERS) enHits++
        }
        return when {
            swHits == 0 && enHits == 0 -> DetectedMessageLanguage.UNKNOWN
            swHits > 0 && enHits > 0 -> {
                val total = swHits + enHits
                when {
                    swHits.toDouble() / total >= 0.70 -> DetectedMessageLanguage.SWAHILI
                    enHits.toDouble() / total >= 0.70 -> DetectedMessageLanguage.ENGLISH
                    else -> DetectedMessageLanguage.MIXED
                }
            }
            swHits > 0 -> DetectedMessageLanguage.SWAHILI
            else -> DetectedMessageLanguage.ENGLISH
        }
    }

    fun suggestCategory(message: String): SmsCategory {
        val lower = message.lowercase()
        return when {
            lower.contains("overdue") || lower.contains("imepita tarehe") || lower.contains("imepita muda") ->
                SmsCategory.INVOICE_OVERDUE
            lower.contains("debt") || lower.contains("deni") || lower.contains("reminder") || lower.contains("kumbusho") || lower.contains("linatakiwa") ->
                SmsCategory.DEBT_REMINDER
            lower.contains("partial") || lower.contains("awamu") ->
                SmsCategory.PARTIAL_PAYMENT
            lower.contains("received") || lower.contains("imepokelewa") || lower.contains("yamepokelewa") || lower.contains("payment") || lower.contains("malipo") ->
                SmsCategory.PAYMENT_CONFIRMATION
            lower.contains("invoice") || lower.contains("ankara") ->
                SmsCategory.INVOICE_NOTIFICATION
            lower.contains("receipt") || lower.contains("risiti") ->
                SmsCategory.SALES_RECEIPT
            lower.contains("low stock") || lower.contains("bidhaa inaisha") || lower.contains("chache") ->
                SmsCategory.LOW_STOCK_ALERT
            lower.contains("security") || lower.contains("usalama") || lower.contains("unauthorized") ->
                SmsCategory.SECURITY_ALERT
            lower.contains("welcome") || lower.contains("karibu") ->
                SmsCategory.WELCOME
            else -> SmsCategory.CUSTOM
        }
    }

    fun scanSensitiveData(message: String): List<SensitiveFinding> {
        if (message.isBlank()) return emptyList()
        val findings = mutableListOf<SensitiveFinding>()

        if (SECRET_KEY_REGEX.containsMatchIn(message) || BEARER_REGEX.containsMatchIn(message)) {
            findings.add(
                SensitiveFinding(
                    code = "SECRET_TOKEN_LEAK",
                    labelEn = "API key or token detected — blocked for security",
                    labelSw = "Ufunguo wa API au token imegunduliwa — imezuiwa kiusalama",
                    isBlocking = true
                )
            )
        }
        if (PASSWORD_HINT_REGEX.containsMatchIn(message)) {
            findings.add(
                SensitiveFinding(
                    code = "PASSWORD_OR_CVV_LEAK",
                    labelEn = "Password or CVV pattern detected — do not send via SMS",
                    labelSw = "Nywila au CVV imegunduliwa — usitume kwa SMS",
                    isBlocking = true
                )
            )
        }
        val hasLuhnCard = CARD_CANDIDATE_REGEX.findAll(message).any { match ->
            val digits = match.value.filter(Char::isDigit)
            digits.length in 13..19 && passesLuhnCheck(digits)
        }
        if (hasLuhnCard) {
            findings.add(
                SensitiveFinding(
                    code = "CARD_PAN_LEAK",
                    labelEn = "Possible bank card number detected — blocked for PCI safety",
                    labelSw = "Namba inayofanana na kadi ya benki imegunduliwa — imezuiwa",
                    isBlocking = true
                )
            )
        }
        return findings
    }

    private fun passesLuhnCheck(digits: String): Boolean {
        var sum = 0
        var doubleDigit = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (doubleDigit) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            doubleDigit = !doubleDigit
        }
        return sum % 10 == 0
    }

    private fun findRecentDuplicate(
        message: String,
        normalizedPhone: String,
        recentRecords: List<SmsRecordEntity>,
        nowEpochMs: Long,
        windowMs: Long
    ): DuplicateSmsWarning? {
        val targetNorm = message.trim().lowercase().replace(Regex("\\s+"), " ")
        for (rec in recentRecords) {
            if (rec.recipientPhone != normalizedPhone) continue
            val ageMs = nowEpochMs - rec.createdEpochMs
            if (ageMs !in 0L..windowMs) continue
            val status = SmsDeliveryStatus.fromCode(rec.status)
            if (status in setOf(SmsDeliveryStatus.FAILED, SmsDeliveryStatus.REJECTED, SmsDeliveryStatus.UNDELIVERED)) {
                continue
            }
            val recNorm = rec.messageBody.trim().lowercase().replace(Regex("\\s+"), " ")
            if (recNorm == targetNorm) {
                return DuplicateSmsWarning(
                    matchingRecordId = rec.localId,
                    matchingReference = rec.reference,
                    minutesAgo = (ageMs / 60_000L).coerceAtLeast(0L)
                )
            }
        }
        return null
    }
}
