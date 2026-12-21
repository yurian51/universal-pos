package space.altavox.domain.whatsapp

// §2 Account Lifecycle
enum class WhatsAppAccountOwnership { PLATFORM_OWNED, TENANT_OWNED, RESELLER_MANAGED }

enum class WhatsAppAccountState {
    DISCONNECTED, PENDING_VERIFICATION, CONNECTED, RESTRICTED, SUSPENDED, TOKEN_EXPIRED, RECOVERING
}

enum class WhatsAppQualityRating { GREEN, YELLOW, RED, UNKNOWN }

data class WhatsAppAccountHealth(
    val accountId: String,
    val tenantId: String,
    val ownership: WhatsAppAccountOwnership,
    val state: WhatsAppAccountState,
    val displayNameStatus: String,
    val phoneRegistered: Boolean,
    val webhookSubscribed: Boolean,
    val qualityRating: WhatsAppQualityRating,
    val messagingTierLimit: String,
    val tokenDaysRemaining: Int?,
    val permissionsHealthy: Boolean,
    val restrictedReason: String = "",
    val lastSyncedEpochMs: Long = 0L
)

data class WhatsAppLifecycleEvent(
    val eventId: String,
    val tenantId: String,
    val accountId: String,
    val fromState: WhatsAppAccountState,
    val toState: WhatsAppAccountState,
    val actorUid: String,
    val reason: String,
    val timestampEpochMs: Long
)

// §3 Onboarding Wizard (12 stages)
enum class WhatsAppOnboardingStage(val stepNumber: Int, val titleEn: String, val titleSw: String) {
    SELECT_OWNERSHIP(1, "Select ownership model", "Chagua umiliki wa akaunti"),
    CONNECT_META_BUSINESS(2, "Connect Meta Business", "Unganisha Meta Business"),
    AUTHORIZE_OAUTH(3, "Official Meta auth", "Idhinisho rasmi la Meta"),
    SELECT_OR_CREATE_WABA(4, "Select/create WABA", "Chagua/unda WABA"),
    SELECT_PHONE_NUMBER(5, "Select phone number", "Chagua namba ya simu"),
    VERIFY_PHONE_NUMBER(6, "Verify number", "Thibitisha namba"),
    REGISTER_PHONE_NUMBER(7, "Register number", "Sajili namba"),
    CONFIGURE_DISPLAY_NAME(8, "Configure display name", "Weka jina la biashara"),
    SUBSCRIBE_WEBHOOKS(9, "Subscribe webhooks", "Unganisha webhooks"),
    VERIFY_CONNECTION(10, "Verify connection", "Kagua muunganisho"),
    SEND_TEST_MESSAGE(11, "Send test message", "Tuma ujumbe wa jaribio"),
    HEALTH_REPORT(12, "Connection health report", "Ripoti ya afya ya akaunti")
}

enum class WhatsAppStepStatus { COMPLETED, PENDING, FAILED }

data class WhatsAppOnboardingStep(
    val stage: WhatsAppOnboardingStage,
    val status: WhatsAppStepStatus,
    val requiredPermission: String = "",
    val errorExplanation: String = "",
    val recoveryHint: String = ""
)

// §4 Support Ticketing
enum class WhatsAppTicketStatus {
    NEW, OPEN, ASSIGNED, WAITING_FOR_CUSTOMER, ESCALATED, RESOLVED, CLOSED
}

enum class WhatsAppTicketPriority { LOW, NORMAL, HIGH, URGENT }

data class WhatsAppTicketNote(
    val noteId: String,
    val authorUid: String,
    val text: String,
    val internalOnly: Boolean,
    val createdEpochMs: Long
)

data class WhatsAppSupportTicket(
    val ticketId: String,
    val tenantId: String,
    val customerId: String,
    val customerPhoneE164: String,
    val subject: String,
    val category: String,
    val priority: WhatsAppTicketPriority,
    val status: WhatsAppTicketStatus,
    val assignedAgentUid: String = "",
    val assignedTeam: String = "",
    val slaFirstResponseTargetMin: Int = 15,
    val slaResolutionTargetMin: Int = 240,
    val createdEpochMs: Long,
    val firstResponseEpochMs: Long? = null,
    val resolvedEpochMs: Long? = null,
    val closureReason: String = "",
    val csatRating: Int? = null,
    val notes: List<WhatsAppTicketNote> = emptyList()
)

data class WhatsAppSlaMetrics(
    val firstResponseMinutes: Long?,
    val resolutionMinutes: Long?,
    val firstResponseBreached: Boolean,
    val resolutionBreached: Boolean
)

// §5 Omnichannel Customer Identity
enum class IdentityChannel { WHATSAPP, SMS, EMAIL, PHONE, POS_PROFILE, WEB_PORTAL, PUSH }

data class ChannelIdentityRecord(
    val identityId: String,
    val tenantId: String,
    val customerId: String,
    val channel: IdentityChannel,
    val rawHandle: String,
    val normalizedHandle: String,
    val transactionalConsent: Boolean,
    val marketingConsent: Boolean,
    val optedOut: Boolean,
    val mergedIntoCustomerId: String? = null
)

data class IdentityMergeAudit(
    val mergeId: String,
    val tenantId: String,
    val primaryCustomerId: String,
    val mergedCustomerId: String,
    val actorUid: String,
    val reason: String,
    val preservedIdentityIds: List<String>,
    val timestampEpochMs: Long
)

// §6 Commerce & Order Management
data class WaCatalogItemSnapshot(
    val productId: String,
    val tenantId: String,
    val name: String,
    val sku: String,
    val unitPriceMinor: Long,
    val availableStock: Double,
    val currency: String
)

data class WaCommerceLineItem(
    val productId: String,
    val name: String,
    val quantity: Double,
    val unitPriceMinor: Long,
    val lineTotalMinor: Long
)

data class WaCartQuote(
    val tenantId: String,
    val currency: String,
    val lines: List<WaCommerceLineItem>,
    val subtotalMinor: Long,
    val taxMinor: Long,
    val discountMinor: Long,
    val totalMinor: Long,
    val requiresApproval: Boolean,
    val rejectionReason: String = ""
)

// §7 Payment Notification Engine
enum class WaPaymentEventType {
    PAYMENT_INITIATED, PAYMENT_PENDING, PAYMENT_SUCCESSFUL, PAYMENT_FAILED, PAYMENT_REVERSED,
    REFUND_INITIATED, REFUND_COMPLETED, PARTIAL_PAYMENT_RECEIVED, BALANCE_UPDATED,
    INVOICE_GENERATED, RECEIPT_GENERATED
}

data class WaPaymentNotificationRequest(
    val tenantId: String,
    val paymentReference: String,
    val providerName: String,
    val eventType: WaPaymentEventType,
    val amountMinor: Long,
    val currency: String,
    val recipientPhone: String,
    val verifiedProviderCallback: Boolean,
    val fromCustomerMessageOnly: Boolean
)

// §8 Debt Collection Automation
data class WaDebtPromiseToPay(
    val promiseId: String,
    val tenantId: String,
    val customerId: String,
    val promisedAmountMinor: Long,
    val promisedDateEpochMs: Long,
    val verifiedPaymentReceived: Boolean = false
)

// §9 Campaign Intelligence
enum class WaCampaignStatus { DRAFT, PENDING_APPROVAL, APPROVED, SCHEDULED, RUNNING, PAUSED, CANCELLED, COMPLETED }

data class WaCampaignEstimate(
    val eligibleCount: Int,
    val ineligibleCount: Int,
    val providerChargeMinor: Long,
    val platformFeeMinor: Long,
    val resellerCommissionMinor: Long,
    val totalTenantChargeMinor: Long,
    val templateApproved: Boolean,
    val approvalRequired: Boolean,
    val blockingReasons: List<String>
)

// §10 AI Sales Assistant
data class WaAiGroundedResponse(
    val allowed: Boolean,
    val replyText: String,
    val escalateToHuman: Boolean,
    val blockedReason: String = "",
    val referencedProductIds: List<String> = emptyList()
)

// §11 Template Governance
data class WaTemplateVersionRecord(
    val version: Int,
    val status: WhatsAppTemplateStatus,
    val rejectionReason: String = "",
    val qualityRating: WhatsAppQualityRating = WhatsAppQualityRating.UNKNOWN,
    val updatedEpochMs: Long
)

// §12 Media & Document Security
data class WaMediaValidationResult(
    val allowed: Boolean,
    val mimeType: String,
    val byteSize: Long,
    val reason: String = "",
    val requiresSignedUrl: Boolean = true
)

// §13 Quality & Policy Monitoring
enum class WaHealthAlertSeverity { INFO, WARNING, CRITICAL }

data class WaComplianceAlert(
    val alertId: String,
    val tenantId: String,
    val severity: WaHealthAlertSeverity,
    val code: String,
    val message: String,
    val recoveryHint: String
)

// §14 Detailed Usage Metering
data class WaUsageMeterRecord(
    val meterId: String,
    val tenantId: String,
    val wabaId: String,
    val phoneNumberId: String,
    val providerMessageId: String,
    val category: WhatsAppTemplateCategory,
    val destinationCountry: String,
    val providerChargeMinor: Long,
    val platformServiceFeeMinor: Long,
    val resellerCommissionMinor: Long,
    val totalTenantChargeMinor: Long,
    val currency: String,
    val billingPeriod: String,
    val reconciliationStatus: String
)

data class WaMeteringOutcome(
    val accepted: Boolean,
    val duplicateSkipped: Boolean,
    val record: WaUsageMeterRecord?,
    val reason: String = ""
)

// §15 Reseller & Distribution
enum class WaResellerStatus { PENDING, APPROVED, SUSPENDED, REJECTED }

data class WaResellerAccount(
    val resellerId: String,
    val displayName: String,
    val status: WaResellerStatus,
    val assignedTenantIds: Set<String>,
    val commissionRateBps: Int, // e.g., 500 = 5%
    val walletBalanceMinor: Long
)

// §16 Message Delivery Reconciliation
enum class WaReconciledStatus(val rank: Int, val isTerminalError: Boolean = false) {
    QUEUED(1),
    SUBMITTED(2),
    SENT(3),
    DELIVERED(4),
    READ(5),
    FAILED(-1, true),
    UNKNOWN(0)
}

data class WaReconciliationOutcome(
    val transitioned: Boolean,
    val nextStatus: WaReconciledStatus,
    val safeToRetry: Boolean,
    val reason: String
)

// §17 Multi-Agent Workspace
enum class WaAgentAvailability { ONLINE, AWAY, BUSY, OFFLINE }

data class WaAgentConversationLock(
    val conversationId: String,
    val tenantId: String,
    val lockedByAgentUid: String,
    val aiActive: Boolean,
    val expiresEpochMs: Long
)

data class WaCannedReply(
    val id: String,
    val shortcut: String,
    val title: String,
    val body: String
)

// §19 Platform Admin Control Center
enum class WaAdminActionType(val requiresDualApproval: Boolean) {
    GLOBAL_WABA_ROTATE(true),
    PRICING_UPDATE(true),
    TENANT_SUSPEND(true),
    RESELLER_APPROVE(true),
    TENANT_ACCOUNT_APPROVE(false),
    TEMPLATE_PAUSE(false)
}

data class WaAdminApprovalRequest(
    val requestId: String,
    val actionType: WaAdminActionType,
    val targetId: String,
    val requestedByUid: String,
    val approvedByUid: String? = null,
    val reason: String
)
