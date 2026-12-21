package space.altavox.domain.whatsapp

enum class WhatsAppConnectionMode {
    TENANT_OWNED,
    PLATFORM_OWNED,
    UNCONFIGURED
}

enum class WhatsAppRoutingPolicy {
    TENANT_FIRST,
    PLATFORM_ONLY,
    TENANT_ONLY
}

enum class WhatsAppTemplateCategory {
    UTILITY,
    MARKETING,
    AUTHENTICATION
}

enum class WhatsAppTemplateStatus {
    DRAFT,
    PENDING,
    APPROVED,
    REJECTED,
    PAUSED,
    DISABLED
}

enum class WhatsAppMessageLifecycle(val rank: Int, val isTerminalError: Boolean = false) {
    LOCAL_PENDING(0),
    SYNC_PENDING(1),
    QUEUED(2),
    PROCESSING(3),
    ACCEPTED(4),
    SENT(5),
    DELIVERED(6),
    READ(7),
    FAILED(-1, true),
    REJECTED(-2, true),
    EXPIRED(-3, true),
    CANCELLED(-4, true),
    UNKNOWN(-5, false)
}

enum class WhatsAppPriority(val weight: Int) {
    CRITICAL_SECURITY(1),
    PAYMENT_CONFIRMATION(2),
    TRANSACTION_RECEIPT(3),
    DEBT_NOTIFICATION(4),
    OPERATIONAL_ALERT(5),
    MARKETING_CAMPAIGN(6)
}

data class WhatsAppRouteDecision(
    val allowed: Boolean,
    val mode: WhatsAppConnectionMode,
    val reason: String
)

data class WhatsAppTenantAccountConfig(
    val tenantId: String,
    val enabled: Boolean,
    val tokenHealthy: Boolean,
    val revoked: Boolean,
    val phoneNumberId: String,
    val wabaId: String = "",
    val routingPolicy: WhatsAppRoutingPolicy = WhatsAppRoutingPolicy.TENANT_FIRST,
    val platformAuthorized: Boolean = false,
    val creditBalanceMinor: Long = 0L
)

data class WhatsAppTemplateSpec(
    val templateName: String,
    val languageCode: String,
    val category: WhatsAppTemplateCategory,
    val status: WhatsAppTemplateStatus,
    val headerText: String = "",
    val bodyText: String,
    val footerText: String = "",
    val version: Int = 1
)

data class WhatsAppCustomerConsent(
    val customerId: String,
    val tenantId: String,
    val normalizedPhoneDigits: String,
    val whatsappEnabled: Boolean,
    val transactionalConsent: Boolean,
    val marketingConsent: Boolean,
    val optedOut: Boolean,
    val preferredLanguage: String = "sw"
)

data class WhatsAppPricingRule(
    val category: WhatsAppTemplateCategory,
    val providerCostMinor: Long,
    val tenantSellingPriceMinor: Long
)

data class WhatsAppLedgerEntry(
    val ledgerId: String,
    val tenantId: String,
    val idempotencyKey: String,
    val entryType: String, // DEBIT_MESSAGE, CREDIT_TOPUP, REFUND, ADJUSTMENT
    val category: WhatsAppTemplateCategory,
    val providerCostMinor: Long,
    val tenantChargeMinor: Long,
    val balanceAfterMinor: Long,
    val createdEpochMs: Long
)

data class WhatsAppBillingOutcome(
    val applied: Boolean,
    val duplicateSkipped: Boolean,
    val ledgerEntry: WhatsAppLedgerEntry?,
    val grossMarginMinor: Long,
    val errorReason: String = ""
)

data class WhatsAppCampaignRecipientCheck(
    val validUniqueRecipients: List<String>,
    val duplicateCount: Int,
    val invalidPhoneCount: Int,
    val blockedNoConsentCount: Int,
    val estimatedCostMinor: Long
)

data class WhatsAppAnalyticsSnapshot(
    val totalMessages: Int,
    val acceptedCount: Int,
    val sentCount: Int,
    val deliveredCount: Int,
    val readCount: Int,
    val failedCount: Int,
    val pendingOfflineCount: Int
)

data class WhatsAppMessageRecord(
    val id: String,
    val tenantId: String,
    val priority: WhatsAppPriority,
    val category: WhatsAppTemplateCategory,
    val status: WhatsAppMessageLifecycle,
    val recipientNormalized: String,
    val templateName: String = "",
    val correlationId: String = "",
    val metaMessageId: String = ""
)

data class WhatsAppAutomationRuleSpec(
    val ruleKey: String,
    val titleEn: String,
    val titleSw: String,
    val templateName: String,
    val category: WhatsAppTemplateCategory,
    val enabled: Boolean,
    val maxRetries: Int = 3
)
