package space.altavox.domain.whatsapp

/**
 * Pure, offline-first decision engine for automatic WhatsApp notifications triggered
 * by completed sales, verified payment receipts, and customer debt reminders.
 * Strictly enforces tenant isolation, customer consent, suppression lists, and idempotency.
 */
enum class WhatsAppTriggerEventType(val defaultTemplate: String) {
    SALE_COMPLETED("pos_receipt_tz_v1"),
    PAYMENT_RECEIPT("payment_confirmation_tz_v1"),
    PARTIAL_PAYMENT_RECEIPT("payment_confirmation_tz_v1"),
    DEBT_REMINDER("debt_reminder_tz_v1")
}

enum class WhatsAppSuppressionReason {
    CUSTOMER_OPT_OUT,
    MANUAL_SUPPRESS,
    INVALID_BOUNCE,
    PROVIDER_COMPLAINT
}

data class WhatsAppSuppressionEntry(
    val tenantId: String,
    val normalizedPhoneDigits: String,
    val reason: WhatsAppSuppressionReason,
    val updatedEpochMs: Long
)

data class WhatsAppTriggerInput(
    val businessId: String,
    val eventType: WhatsAppTriggerEventType,
    val sourceEntityId: String,
    val rawPhone: String,
    val customerId: String = "",
    val customerTenantId: String = "",
    val customerName: String = "Customer",
    val businessName: String,
    val referenceNumber: String,
    val currency: String,
    val amountFormatted: String,
    val balanceFormatted: String = "",
    val dueDateIso: String = "",
    val isSwahili: Boolean = false,
    val preferredLanguage: String = "hybrid",
    val isReplay: Boolean = false,
    val customerOptedOut: Boolean = false,
    val transactionalConsent: Boolean = true,
    val marketingConsent: Boolean = false,
    val preferredContactMethod: String = "WHATSAPP",
    val verifiedPaymentPosted: Boolean = true
)

data class WhatsAppTriggerDecision(
    val allowed: Boolean,
    val eventType: WhatsAppTriggerEventType,
    val templateName: String,
    val languageCode: String,
    val recipientNormalized: String,
    val bodyParameters: List<String>,
    val idempotencyKey: String,
    val skipReason: String = ""
)

data class WhatsAppTriggerLogRecord(
    val idempotencyKey: String,
    val tenantId: String,
    val eventType: WhatsAppTriggerEventType,
    val recipientMasked: String,
    val templateName: String,
    val status: String,
    val detail: String,
    val timestampEpochMs: Long
)

object WhatsAppAutoTriggerEngine {

    fun evaluateTrigger(
        input: WhatsAppTriggerInput,
        suppressionEntries: List<WhatsAppSuppressionEntry>,
        seenIdempotencyKeys: Set<String>,
        eventEnabled: Boolean = true
    ): WhatsAppTriggerDecision {
        val idempotencyKey = "${input.businessId}:${input.eventType.name}:${input.sourceEntityId.trim()}"
        val templateName = input.eventType.defaultTemplate
        val languageCode = resolveTemplateLanguage(input.preferredLanguage, input.isSwahili)

        fun skip(reason: String, phone: String = "") = WhatsAppTriggerDecision(
            allowed = false,
            eventType = input.eventType,
            templateName = templateName,
            languageCode = languageCode,
            recipientNormalized = phone,
            bodyParameters = emptyList(),
            idempotencyKey = idempotencyKey,
            skipReason = reason
        )

        if (input.businessId.isBlank() || input.sourceEntityId.isBlank()) {
            return skip("MISSING_BUSINESS_OR_ENTITY_ID")
        }
        if (input.customerTenantId.isNotBlank() && input.customerTenantId != input.businessId) {
            return skip("CROSS_TENANT_CUSTOMER_BLOCKED")
        }
        if (!eventEnabled) {
            return skip("AUTO_TRIGGER_DISABLED")
        }
        if (input.isReplay) {
            return skip("SKIPPED_REPLAY")
        }
        if (idempotencyKey in seenIdempotencyKeys) {
            return skip("SKIPPED_DUPLICATE")
        }
        if ((input.eventType == WhatsAppTriggerEventType.PAYMENT_RECEIPT || input.eventType == WhatsAppTriggerEventType.PARTIAL_PAYMENT_RECEIPT) &&
            !input.verifiedPaymentPosted
        ) {
            return skip("PAYMENT_NOT_VERIFIED")
        }

        val normalizedPhone = WhatsAppEnterpriseEngine.normalizePhoneToE164Digits(input.rawPhone)
            ?: return skip("INVALID_PHONE")

        val suppressed = suppressionEntries.firstOrNull {
            it.tenantId == input.businessId && it.normalizedPhoneDigits == normalizedPhone
        }
        if (suppressed != null) {
            return skip("SKIPPED_SUPPRESSED:${suppressed.reason.name}", normalizedPhone)
        }

        if (input.customerOptedOut) {
            return skip("SKIPPED_OPT_OUT", normalizedPhone)
        }
        if (!input.transactionalConsent) {
            return skip("SKIPPED_NO_CONSENT", normalizedPhone)
        }
        if (input.customerId.isNotBlank() &&
            input.preferredContactMethod.uppercase() in setOf("CALL", "IN_PERSON")
        ) {
            return skip("SKIPPED_CHANNEL_PREFERENCE:${input.preferredContactMethod.uppercase()}", normalizedPhone)
        }

        val cleanName = sanitizeParam(input.customerName.ifBlank { "Customer" })
        val cleanBiz = sanitizeParam(input.businessName.ifBlank { "Universal POS" })
        val cleanRef = sanitizeParam(input.referenceNumber.ifBlank { input.sourceEntityId })
        val cleanAmt = sanitizeParam("${input.currency} ${input.amountFormatted}".trim())
        val cleanBal = sanitizeParam(
            if (input.balanceFormatted.isNotBlank()) "${input.currency} ${input.balanceFormatted}".trim() else "${input.currency} 0"
        )

        val params = when (input.eventType) {
            WhatsAppTriggerEventType.SALE_COMPLETED -> listOf(cleanBiz, cleanName, cleanRef, cleanAmt)
            WhatsAppTriggerEventType.PAYMENT_RECEIPT,
            WhatsAppTriggerEventType.PARTIAL_PAYMENT_RECEIPT -> listOf(cleanBiz, cleanName, cleanRef, cleanAmt, cleanBal)
            WhatsAppTriggerEventType.DEBT_REMINDER -> listOf(
                cleanBiz,
                cleanName,
                cleanAmt,
                sanitizeParam(input.dueDateIso.ifBlank { "Due" }),
                cleanRef
            )
        }

        return WhatsAppTriggerDecision(
            allowed = true,
            eventType = input.eventType,
            templateName = templateName,
            languageCode = languageCode,
            recipientNormalized = normalizedPhone,
            bodyParameters = params,
            idempotencyKey = idempotencyKey
        )
    }

    private fun resolveTemplateLanguage(preferredLanguage: String, isSwahiliFallback: Boolean): String {
        return when (preferredLanguage.trim().lowercase()) {
            "sw" -> "sw"
            "en", "en_us" -> "en_US"
            else -> if (isSwahiliFallback) "sw" else "en_US"
        }
    }

    private fun sanitizeParam(raw: String): String {
        return raw.replace(Regex("[\\r\\n\\t]+"), " ").trim().take(120)
    }
}
