package space.altavox.domain.whatsapp

import java.util.UUID

/**
 * Phase 2 engine for:
 * - §2 Account lifecycle & health transitions
 * - §3 12-stage Meta onboarding wizard (zero plaintext token fields)
 * - §4 Customer support ticketing & SLA calculation
 * - §5 Omnichannel identity normalization, duplicate detection & safe manual merges
 * - §11 Template governance & source-of-truth status tracking
 * - §13 Compliance & health alerting
 * - §17 Multi-agent conversation locking & AI handover
 */
object WhatsAppLifecycleAndOperationsEngine {

    private val ALLOWED_TICKET_TRANSITIONS: Map<WhatsAppTicketStatus, Set<WhatsAppTicketStatus>> = mapOf(
        WhatsAppTicketStatus.NEW to setOf(WhatsAppTicketStatus.OPEN, WhatsAppTicketStatus.ASSIGNED, WhatsAppTicketStatus.ESCALATED, WhatsAppTicketStatus.CLOSED),
        WhatsAppTicketStatus.OPEN to setOf(WhatsAppTicketStatus.ASSIGNED, WhatsAppTicketStatus.WAITING_FOR_CUSTOMER, WhatsAppTicketStatus.ESCALATED, WhatsAppTicketStatus.RESOLVED, WhatsAppTicketStatus.CLOSED),
        WhatsAppTicketStatus.ASSIGNED to setOf(WhatsAppTicketStatus.OPEN, WhatsAppTicketStatus.WAITING_FOR_CUSTOMER, WhatsAppTicketStatus.ESCALATED, WhatsAppTicketStatus.RESOLVED),
        WhatsAppTicketStatus.WAITING_FOR_CUSTOMER to setOf(WhatsAppTicketStatus.OPEN, WhatsAppTicketStatus.ASSIGNED, WhatsAppTicketStatus.ESCALATED, WhatsAppTicketStatus.RESOLVED, WhatsAppTicketStatus.CLOSED),
        WhatsAppTicketStatus.ESCALATED to setOf(WhatsAppTicketStatus.ASSIGNED, WhatsAppTicketStatus.WAITING_FOR_CUSTOMER, WhatsAppTicketStatus.RESOLVED, WhatsAppTicketStatus.CLOSED),
        WhatsAppTicketStatus.RESOLVED to setOf(WhatsAppTicketStatus.CLOSED, WhatsAppTicketStatus.OPEN),
        WhatsAppTicketStatus.CLOSED to setOf(WhatsAppTicketStatus.OPEN)
    )

    // §2 Lifecycle
    fun transitionAccountState(
        account: WhatsAppAccountHealth,
        targetState: WhatsAppAccountState,
        actorUid: String,
        reason: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<Pair<WhatsAppAccountHealth, WhatsAppLifecycleEvent>> {
        if (actorUid.isBlank() || reason.isBlank()) {
            return Result.failure(IllegalArgumentException("Actor UID and audit reason are required."))
        }
        if (account.state == targetState) {
            return Result.failure(IllegalStateException("Account is already in state $targetState."))
        }
        if (account.state == WhatsAppAccountState.SUSPENDED && targetState == WhatsAppAccountState.CONNECTED) {
            return Result.failure(IllegalStateException("Suspended account must enter RECOVERING before CONNECTED."))
        }
        val updated = account.copy(
            state = targetState,
            restrictedReason = if (targetState == WhatsAppAccountState.RESTRICTED || targetState == WhatsAppAccountState.SUSPENDED) reason else "",
            lastSyncedEpochMs = nowEpochMs
        )
        val evt = WhatsAppLifecycleEvent(
            eventId = "walc_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            tenantId = account.tenantId,
            accountId = account.accountId,
            fromState = account.state,
            toState = targetState,
            actorUid = actorUid,
            reason = reason,
            timestampEpochMs = nowEpochMs
        )
        return Result.success(updated to evt)
    }

    // §3 12-Stage Onboarding Wizard
    fun buildOnboardingChecklist(
        ownership: WhatsAppAccountOwnership?,
        metaBusinessConnected: Boolean,
        oauthCompleted: Boolean,
        wabaSelected: Boolean,
        phoneSelected: Boolean,
        phoneVerified: Boolean,
        phoneRegistered: Boolean,
        displayNameApproved: Boolean,
        webhookSubscribed: Boolean,
        connectionVerified: Boolean,
        testMessageVerified: Boolean,
        lastError: String = ""
    ): List<WhatsAppOnboardingStep> {
        fun step(stage: WhatsAppOnboardingStage, done: Boolean, perm: String = "", hint: String = ""): WhatsAppOnboardingStep {
            val status = when {
                done -> WhatsAppStepStatus.COMPLETED
                lastError.isNotBlank() && stage == WhatsAppOnboardingStage.VERIFY_CONNECTION -> WhatsAppStepStatus.FAILED
                else -> WhatsAppStepStatus.PENDING
            }
            return WhatsAppOnboardingStep(
                stage = stage,
                status = status,
                requiredPermission = perm,
                errorExplanation = if (status == WhatsAppStepStatus.FAILED) lastError else "",
                recoveryHint = if (!done) hint else ""
            )
        }
        return listOf(
            step(WhatsAppOnboardingStage.SELECT_OWNERSHIP, ownership != null, "MANAGE_SETTINGS", "Choose Platform-owned, Tenant-owned, or Reseller-managed."),
            step(WhatsAppOnboardingStage.CONNECT_META_BUSINESS, metaBusinessConnected, "MANAGE_SETTINGS", "Use official Meta Business Manager connection."),
            step(WhatsAppOnboardingStage.AUTHORIZE_OAUTH, oauthCompleted, "whatsapp_business_management", "Complete official Meta OAuth authorization (never paste raw tokens)."),
            step(WhatsAppOnboardingStage.SELECT_OR_CREATE_WABA, wabaSelected, "whatsapp_business_management"),
            step(WhatsAppOnboardingStage.SELECT_PHONE_NUMBER, phoneSelected, "whatsapp_business_messaging"),
            step(WhatsAppOnboardingStage.VERIFY_PHONE_NUMBER, phoneVerified, "whatsapp_business_messaging", "Confirm OTP via SMS or voice call in Meta Manager."),
            step(WhatsAppOnboardingStage.REGISTER_PHONE_NUMBER, phoneRegistered, "whatsapp_business_messaging"),
            step(WhatsAppOnboardingStage.CONFIGURE_DISPLAY_NAME, displayNameApproved, "whatsapp_business_management"),
            step(WhatsAppOnboardingStage.SUBSCRIBE_WEBHOOKS, webhookSubscribed, "MANAGE_SETTINGS", "Configure WHATSAPP_APP_SECRET and verify token on server."),
            step(WhatsAppOnboardingStage.VERIFY_CONNECTION, connectionVerified, "MANAGE_SETTINGS", "Run Verify Server Connection check."),
            step(WhatsAppOnboardingStage.SEND_TEST_MESSAGE, testMessageVerified, "whatsapp_business_messaging", "Send an approved template to a verified test recipient."),
            step(WhatsAppOnboardingStage.HEALTH_REPORT, connectionVerified && testMessageVerified && webhookSubscribed)
        )
    }

    // §4 Support Ticketing
    fun transitionTicketStatus(
        ticket: WhatsAppSupportTicket,
        next: WhatsAppTicketStatus,
        closureReason: String = "",
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<WhatsAppSupportTicket> {
        val allowed = ALLOWED_TICKET_TRANSITIONS[ticket.status].orEmpty()
        if (next !in allowed) {
            return Result.failure(IllegalStateException("Invalid ticket transition: ${ticket.status} -> $next"))
        }
        if (next == WhatsAppTicketStatus.CLOSED && closureReason.isBlank()) {
            return Result.failure(IllegalArgumentException("Closure reason is required when closing a ticket."))
        }
        return Result.success(
            ticket.copy(
                status = next,
                resolvedEpochMs = if (next == WhatsAppTicketStatus.RESOLVED) nowEpochMs else ticket.resolvedEpochMs,
                closureReason = if (next == WhatsAppTicketStatus.CLOSED) closureReason else ticket.closureReason
            )
        )
    }

    fun calculateTicketSla(ticket: WhatsAppSupportTicket, nowEpochMs: Long = System.currentTimeMillis()): WhatsAppSlaMetrics {
        val firstRespMin = ticket.firstResponseEpochMs?.let { ((it - ticket.createdEpochMs) / 60_000L).coerceAtLeast(0L) }
        val resMin = ticket.resolvedEpochMs?.let { ((it - ticket.createdEpochMs) / 60_000L).coerceAtLeast(0L) }
        val currentAgeMin = ((nowEpochMs - ticket.createdEpochMs) / 60_000L).coerceAtLeast(0L)
        return WhatsAppSlaMetrics(
            firstResponseMinutes = firstRespMin,
            resolutionMinutes = resMin,
            firstResponseBreached = (firstRespMin ?: currentAgeMin) > ticket.slaFirstResponseTargetMin,
            resolutionBreached = (resMin ?: currentAgeMin) > ticket.slaResolutionTargetMin
        )
    }

    // §5 Omnichannel Identity
    fun normalizeIdentityHandle(channel: IdentityChannel, raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        return when (channel) {
            IdentityChannel.WHATSAPP, IdentityChannel.SMS, IdentityChannel.PHONE ->
                WhatsAppEnterpriseEngine.normalizePhoneToE164Digits(clean)
            IdentityChannel.EMAIL -> clean.lowercase().takeIf { '@' in it && '.' in it.substringAfter('@') }
            else -> clean
        }
    }

    fun findDuplicateCustomers(identities: List<ChannelIdentityRecord>, tenantId: String): Map<String, Set<String>> {
        return identities
            .filter { it.tenantId == tenantId && it.mergedIntoCustomerId == null }
            .groupBy { "${it.channel.name}:${it.normalizedHandle}" }
            .filterValues { group -> group.map { it.customerId }.distinct().size > 1 }
            .mapValues { (_, group) -> group.map { it.customerId }.toSet() }
    }

    fun mergeCustomerIdentities(
        tenantId: String,
        primaryCustomerId: String,
        duplicateCustomerId: String,
        allIdentities: List<ChannelIdentityRecord>,
        actorUid: String,
        reason: String,
        explicitlyConfirmed: Boolean,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<Pair<List<ChannelIdentityRecord>, IdentityMergeAudit>> {
        if (!explicitlyConfirmed) {
            return Result.failure(IllegalStateException("Manual confirmation required before merging customer identities."))
        }
        if (primaryCustomerId == duplicateCustomerId) {
            return Result.failure(IllegalArgumentException("Cannot merge a customer into itself."))
        }
        val affected = allIdentities.filter { it.customerId == primaryCustomerId || it.customerId == duplicateCustomerId }
        if (affected.any { it.tenantId != tenantId }) {
            return Result.failure(SecurityException("Cross-tenant identity merge blocked."))
        }
        val dupIdentities = affected.filter { it.customerId == duplicateCustomerId }
        if (dupIdentities.isEmpty()) {
            return Result.failure(IllegalArgumentException("No identities found for duplicate customer."))
        }
        val preserved = allIdentities.map { rec ->
            if (rec.customerId == duplicateCustomerId && rec.tenantId == tenantId) {
                // Keep original identity record intact with pointer to authoritative profile and preserve opt-out safety
                rec.copy(mergedIntoCustomerId = primaryCustomerId)
            } else rec
        }
        val audit = IdentityMergeAudit(
            mergeId = "merge_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            tenantId = tenantId,
            primaryCustomerId = primaryCustomerId,
            mergedCustomerId = duplicateCustomerId,
            actorUid = actorUid,
            reason = reason.ifBlank { "Authorized manual merge" },
            preservedIdentityIds = dupIdentities.map { it.identityId },
            timestampEpochMs = nowEpochMs
        )
        return Result.success(preserved to audit)
    }

    // §11 Template Governance
    fun canPresentTemplateAsApproved(history: List<WaTemplateVersionRecord>): Boolean {
        return history.maxByOrNull { it.updatedEpochMs }?.status == WhatsAppTemplateStatus.APPROVED
    }

    // §13 Quality & Policy Monitoring
    fun evaluateComplianceAlerts(
        account: WhatsAppAccountHealth,
        failureRatePercent: Double,
        optOutRatePercent: Double,
        webhookHealthy: Boolean,
        rejectedTemplateCount: Int
    ): List<WaComplianceAlert> {
        val alerts = mutableListOf<WaComplianceAlert>()
        fun add(sev: WaHealthAlertSeverity, code: String, msg: String, hint: String) {
            alerts += WaComplianceAlert("alt_${account.tenantId}_$code", account.tenantId, sev, code, msg, hint)
        }
        if (account.state == WhatsAppAccountState.SUSPENDED || account.state == WhatsAppAccountState.RESTRICTED) {
            add(WaHealthAlertSeverity.CRITICAL, "ACCOUNT_${account.state.name}", "Account is ${account.state.name}.", "Open Meta Business Manager to review policy notice and submit recovery.")
        }
        if (account.qualityRating == WhatsAppQualityRating.RED) {
            add(WaHealthAlertSeverity.CRITICAL, "QUALITY_RED", "Phone number quality rating dropped to RED.", "Pause marketing campaigns and review opt-out triggers.")
        } else if (account.qualityRating == WhatsAppQualityRating.YELLOW) {
            add(WaHealthAlertSeverity.WARNING, "QUALITY_YELLOW", "Phone number quality rating is YELLOW.", "Audit template relevance and customer consent.")
        }
        if (account.tokenDaysRemaining != null && account.tokenDaysRemaining <= 7) {
            add(WaHealthAlertSeverity.CRITICAL, "TOKEN_EXPIRING", "Access token expires in ${account.tokenDaysRemaining} day(s).", "Rotate System User token in server secret manager.")
        }
        if (!webhookHealthy || !account.webhookSubscribed) {
            add(WaHealthAlertSeverity.CRITICAL, "WEBHOOK_UNHEALTHY", "Webhook subscription is missing or failing verification.", "Check whatsappMetaWebhook URL, verify token, and WHATSAPP_APP_SECRET.")
        }
        if (failureRatePercent >= 15.0) {
            add(WaHealthAlertSeverity.WARNING, "FAILURE_SPIKE", "Delivery failure rate is ${"%.1f".format(failureRatePercent)}%.", "Inspect permanent error codes and invalid E.164 contacts.")
        }
        if (optOutRatePercent >= 5.0) {
            add(WaHealthAlertSeverity.WARNING, "OPTOUT_SPIKE", "Opt-out rate reached ${"%.1f".format(optOutRatePercent)}%.", "Reduce promotional frequency immediately.")
        }
        if (rejectedTemplateCount > 0) {
            add(WaHealthAlertSeverity.WARNING, "TEMPLATE_REJECTED", "$rejectedTemplateCount template(s) rejected by Meta.", "Review rejection reason and resubmit with compliant wording.")
        }
        return alerts
    }

    // §17 Multi-Agent Workspace
    fun tryAcquireConversationLock(
        existingLock: WaAgentConversationLock?,
        conversationId: String,
        tenantId: String,
        agentUid: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        ttlMs: Long = 120_000L
    ): Result<WaAgentConversationLock> {
        if (existingLock != null && existingLock.tenantId != tenantId) {
            return Result.failure(SecurityException("Cross-tenant conversation lock denied."))
        }
        val activeOtherAgent = existingLock != null &&
            existingLock.lockedByAgentUid != agentUid &&
            existingLock.expiresEpochMs > nowEpochMs
        if (activeOtherAgent) {
            return Result.failure(IllegalStateException("Conversation is currently locked by another agent (${existingLock.lockedByAgentUid})."))
        }
        return Result.success(
            WaAgentConversationLock(
                conversationId = conversationId,
                tenantId = tenantId,
                lockedByAgentUid = agentUid,
                aiActive = false, // Human takeover disables AI auto-reply on this thread
                expiresEpochMs = nowEpochMs + ttlMs
            )
        )
    }
}
