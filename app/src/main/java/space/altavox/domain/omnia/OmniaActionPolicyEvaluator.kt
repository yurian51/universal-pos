package space.altavox.domain.omnia

import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix

/**
 * Pure Kotlin RBAC/ABAC, record-lock, financial-finality, offline-capability,
 * and maker-checker approval evaluator.
 *
 * Security invariants enforced here cannot be weakened by [OmniaActionPolicyConfig].
 */
object OmniaActionPolicyEvaluator {

    private val NON_FINALIZED_SALE_STATUSES = setOf("DRAFT", "QUOTATION", "PARKED")

    fun hasPermission(context: OmniaActionContext, permission: PosPermission): Boolean {
        if (context.isPlatformAdmin) return true
        val parsedRole = RolePermissionMatrix.resolveRole(context.member?.role ?: context.actorRoleRaw)
        @Suppress("DEPRECATION")
        if (parsedRole == PosRole.PLATFORM_SUPER_ADMIN) return false
        if (permission == PosPermission.SMS_MANAGE_RESELLER) return false
        if (context.member != null) {
            return RolePermissionMatrix.hasPermission(context.member, permission)
        }
        if (context.isOwner && context.actorUid.isNotBlank()) return true
        return false
    }

    fun isRecordFinalizedFinancial(record: OmniaRecordRef): Boolean {
        if (!record.entityType.isFinancialLedgerEntity) return false
        if (record.isFinalized) return true
        return when (record.entityType) {
            OmniaEntityType.SALE -> record.status.uppercase() !in NON_FINALIZED_SALE_STATUSES
            OmniaEntityType.PAYMENT,
            OmniaEntityType.PARTY_PAYMENT,
            OmniaEntityType.EXPENSE -> true
            else -> false
        }
    }

    fun canUnlockRecord(context: OmniaActionContext, annotation: OmniaRecordAnnotation?): Boolean {
        if (context.isOwner || context.isPlatformAdmin) return true
        if (hasPermission(context, PosPermission.MANAGE_SETTINGS)) return true
        val lockedBy = annotation?.lockedByUid.orEmpty()
        return lockedBy.isNotBlank() && lockedBy == context.actorUid
    }

    fun canManagePolicies(context: OmniaActionContext): Boolean {
        return context.isOwner || context.isPlatformAdmin ||
            hasPermission(context, PosPermission.MANAGE_SETTINGS)
    }

    /**
     * Maker-checker invariant: a requester cannot approve their own action unless
     * [allowSelfApproval] is explicitly enabled by an admin policy (defaults to false).
     */
    fun canApproveRequest(
        requesterUid: String,
        approverContext: OmniaActionContext,
        requiredPermissions: Set<PosPermission> = emptySet(),
        allowSelfApproval: Boolean = false
    ): Boolean {
        if (approverContext.actorUid.isBlank()) return false
        val parsedRole = RolePermissionMatrix.resolveRole(
            approverContext.member?.role ?: approverContext.actorRoleRaw
        )
        @Suppress("DEPRECATION")
        if (!approverContext.isPlatformAdmin && parsedRole == PosRole.PLATFORM_SUPER_ADMIN) return false
        if (requesterUid.isNotBlank() && requesterUid == approverContext.actorUid && !allowSelfApproval) {
            return false
        }
        if (approverContext.isOwner || approverContext.isPlatformAdmin) return true
        if (requiredPermissions.isNotEmpty() && requiredPermissions.any { !hasPermission(approverContext, it) }) {
            return false
        }
        return hasPermission(approverContext, PosPermission.MANAGE_SETTINGS) ||
            hasPermission(approverContext, PosPermission.APPROVE_REPLENISHMENT) ||
            hasPermission(approverContext, PosPermission.MANAGE_ACCOUNTING) ||
            hasPermission(approverContext, PosPermission.MANAGE_RISK_ALERTS)
    }

    fun evaluate(
        definition: OmniaActionDefinition,
        record: OmniaRecordRef,
        context: OmniaActionContext,
        recommendation: OmniaRecommendation? = null
    ): OmniaResolvedAction? {
        if (record.entityType !in definition.entityTypes) return null

        val sw = context.isSwahili
        val policy = context.policyOverrides[definition.actionId]

        // Protected invariants (inspect, history, unlock) cannot be disabled by admin policy.
        if (policy != null && !policy.enabled && !definition.isProtectedInvariant) {
            return null
        }

        // Declarative preconditions and dynamic entity-level availability.
        var firstDisabled: OmniaAvailability.Disabled? = null
        for (precondition in definition.preconditions) {
            when (val outcome = precondition.evaluate(record, context)) {
                is OmniaAvailability.Hidden -> return null
                is OmniaAvailability.Disabled -> if (firstDisabled == null) firstDisabled = outcome
                OmniaAvailability.Available -> Unit
            }
        }
        val dynamicAvailability = definition.availability(record, context)
        if (dynamicAvailability is OmniaAvailability.Hidden) return null
        val availability: OmniaAvailability = firstDisabled ?: dynamicAvailability

        // Hard-coded invariant: finalized financial transactions cannot be ordinary-edited or hard-deleted.
        if (isRecordFinalizedFinancial(record) && (definition.isOrdinaryEdit || definition.isHardDelete)) {
            return OmniaResolvedAction(
                definition = definition,
                enabled = false,
                disabledReason = if (sw) {
                    "Rekodi ya kifedha iliyokamilika haiwezi kuhaririwa au kufutwa; tumia kurejesha fedha au kufuta rasmi."
                } else {
                    "Finalized financial records are immutable; use refund, void, or reversal."
                }
            )
        }

        // Availability disabled reason.
        if (availability is OmniaAvailability.Disabled) {
            return OmniaResolvedAction(
                definition = definition,
                enabled = false,
                disabledReason = availability.reason
            )
        }

        // Legacy platform role must fail closed on all tenant actions.
        val parsedRole = RolePermissionMatrix.resolveRole(context.member?.role ?: context.actorRoleRaw)
        @Suppress("DEPRECATION")
        if (!context.isPlatformAdmin && parsedRole == PosRole.PLATFORM_SUPER_ADMIN) {
            return OmniaResolvedAction(
                definition = definition,
                enabled = false,
                disabledReason = if (sw) "Jukumu la mfumo haliruhusiwi kwenye hatua za duka."
                else "Legacy platform role cannot execute tenant actions."
            )
        }

        // RBAC permission checks (never bypassable by policy).
        val missingAll = definition.requiredPermissions.filterNot { hasPermission(context, it) }
        if (missingAll.isNotEmpty()) {
            val missingLabel = missingAll.first().name.lowercase().replace('_', ' ')
            return OmniaResolvedAction(
                definition = definition,
                enabled = false,
                disabledReason = if (sw) "Ruhusa inahitajika: $missingLabel"
                else "Requires permission: $missingLabel"
            )
        }
        if (definition.anyOfPermissions.isNotEmpty() &&
            definition.anyOfPermissions.none { hasPermission(context, it) }
        ) {
            val firstLabel = definition.anyOfPermissions.first().name.lowercase().replace('_', ' ')
            return OmniaResolvedAction(
                definition = definition,
                enabled = false,
                disabledReason = if (sw) "Ruhusa inahitajika: $firstLabel"
                else "Requires permission: $firstLabel"
            )
        }

        // Record lock invariant.
        val annotation = context.annotation
        if (annotation?.isLocked == true && definition.isMutating && definition.actionId != OmniaIds.UNLOCK_RECORD) {
            val locker = annotation.lockedByName.ifBlank { if (sw) "msimamizi" else "an administrator" }
            return OmniaResolvedAction(
                definition = definition,
                enabled = false,
                disabledReason = if (sw) "Rekodi imefungwa na $locker. Fungua kwanza ili kubadili."
                else "Locked by $locker. Unlock before modifying."
            )
        }
        if (definition.actionId == OmniaIds.UNLOCK_RECORD && !canUnlockRecord(context, annotation)) {
            return OmniaResolvedAction(
                definition = definition,
                enabled = false,
                disabledReason = if (sw) "Mmiliki au aliyefunga pekee ndiye anayeweza kufungua."
                else "Only the lock owner or an administrator can unlock this record."
            )
        }

        // Connectivity checks.
        val isOnline = context.hasInternet && !context.isOfflineMode
        if (definition.offlineCapability == OmniaOfflineCapability.ONLINE_REQUIRED && !isOnline) {
            return OmniaResolvedAction(
                definition = definition,
                enabled = false,
                disabledReason = if (sw) "Inahitaji muunganisho wa intaneti."
                else "Requires an active internet connection."
            )
        }

        // Confirmation policy can only be tightened above the definition baseline.
        val effectiveConfirmation = listOfNotNull(
            definition.confirmationPolicy,
            policy?.requireConfirmationOverride
        ).maxByOrNull { it.severity } ?: definition.confirmationPolicy

        // Approval requirement evaluation.
        val thresholdTriggered = policy != null &&
            policy.approvalThresholdMinor > 0L &&
            record.amountMinor >= policy.approvalThresholdMinor &&
            definition.isMutating
        val policyApproval = (policy?.requireApproval == true || thresholdTriggered) &&
            !definition.isProtectedInvariant &&
            definition.isMutating
        val approvalReason = when {
            thresholdTriggered -> if (sw) "Kiasi kimezidi kikomo cha idhini."
            else "Amount exceeds configured approval threshold."
            policyApproval -> if (sw) "Idhini ya msimamizi inahitajika na sera."
            else "Approval required by workspace policy."
            else -> ""
        }

        return OmniaResolvedAction(
            definition = definition,
            enabled = true,
            requiresApproval = policyApproval,
            approvalReason = approvalReason,
            effectiveConfirmation = effectiveConfirmation,
            isRecommended = recommendation != null,
            recommendationReason = recommendation?.reason(sw).orEmpty()
        )
    }

    fun resolveAll(
        definitions: List<OmniaActionDefinition>,
        record: OmniaRecordRef,
        context: OmniaActionContext,
        recommendations: List<OmniaRecommendation> = emptyList()
    ): List<OmniaResolvedAction> {
        val recById = recommendations.associateBy { it.actionId }
        return definitions.mapNotNull { def ->
            evaluate(def, record, context, recById[def.actionId])
        }
    }

    fun effectiveBulkLimit(policy: OmniaActionPolicyConfig?): Int {
        val raw = policy?.maxBulkItems ?: OmniaActionPolicyConfig.DEFAULT_MAX_BULK_ITEMS
        return raw.coerceIn(1, OmniaActionPolicyConfig.ABSOLUTE_MAX_BULK_ITEMS)
    }

    /**
     * Validates legal transitions across the 12-state Omnia execution lifecycle.
     */
    fun canTransition(from: OmniaActionState, to: OmniaActionState): Boolean {
        if (from == to) return true
        return when (from) {
            OmniaActionState.CREATED -> to in setOf(OmniaActionState.VALIDATING, OmniaActionState.CANCELLED)
            OmniaActionState.VALIDATING -> to in setOf(
                OmniaActionState.AWAITING_PERMISSION,
                OmniaActionState.AWAITING_APPROVAL,
                OmniaActionState.READY,
                OmniaActionState.FAILED,
                OmniaActionState.CANCELLED
            )
            OmniaActionState.AWAITING_PERMISSION -> to in setOf(
                OmniaActionState.VALIDATING,
                OmniaActionState.READY,
                OmniaActionState.CANCELLED,
                OmniaActionState.FAILED
            )
            OmniaActionState.AWAITING_APPROVAL -> to in setOf(
                OmniaActionState.READY,
                OmniaActionState.EXECUTING,
                OmniaActionState.CANCELLED,
                OmniaActionState.FAILED
            )
            OmniaActionState.READY -> to in setOf(OmniaActionState.EXECUTING, OmniaActionState.CANCELLED)
            OmniaActionState.EXECUTING -> to in setOf(
                OmniaActionState.COMPLETED,
                OmniaActionState.FAILED,
                OmniaActionState.REQUIRES_RETRY,
                OmniaActionState.REQUIRES_RECONCILIATION
            )
            OmniaActionState.FAILED -> to in setOf(
                OmniaActionState.REQUIRES_RETRY,
                OmniaActionState.READY,
                OmniaActionState.CANCELLED
            )
            OmniaActionState.REQUIRES_RETRY -> to in setOf(
                OmniaActionState.READY,
                OmniaActionState.EXECUTING,
                OmniaActionState.FAILED,
                OmniaActionState.CANCELLED
            )
            OmniaActionState.REQUIRES_RECONCILIATION -> to in setOf(
                OmniaActionState.COMPLETED,
                OmniaActionState.FAILED,
                OmniaActionState.REVERSED
            )
            OmniaActionState.COMPLETED -> to == OmniaActionState.REVERSED
            OmniaActionState.CANCELLED,
            OmniaActionState.REVERSED -> false
        }
    }
}
