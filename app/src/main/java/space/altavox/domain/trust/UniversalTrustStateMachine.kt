package space.altavox.domain.trust

sealed interface TrustTransitionDecision {
    data class Allowed(val nextStatus: TrustVerificationStatus) : TrustTransitionDecision
    data class Denied(val code: String, val reason: String) : TrustTransitionDecision
}

object UniversalTrustStateMachine {

    private val allowedTransitions: Map<TrustVerificationStatus, Set<TrustVerificationStatus>> = mapOf(
        TrustVerificationStatus.DOCUMENT_UPLOADED to setOf(
            TrustVerificationStatus.OCR_PROCESSED,
            TrustVerificationStatus.PENDING_VERIFICATION,
            TrustVerificationStatus.REQUIRES_REVIEW
        ),
        TrustVerificationStatus.OCR_PROCESSED to setOf(
            TrustVerificationStatus.PENDING_VERIFICATION,
            TrustVerificationStatus.UNDER_REVIEW,
            TrustVerificationStatus.REQUIRES_REVIEW
        ),
        TrustVerificationStatus.PENDING_VERIFICATION to setOf(
            TrustVerificationStatus.UNDER_REVIEW,
            TrustVerificationStatus.REQUIRES_REVIEW,
            TrustVerificationStatus.VERIFIED,
            TrustVerificationStatus.REJECTED,
            TrustVerificationStatus.EXPIRED
        ),
        TrustVerificationStatus.UNDER_REVIEW to setOf(
            TrustVerificationStatus.VERIFIED,
            TrustVerificationStatus.REJECTED,
            TrustVerificationStatus.REQUIRES_REVIEW,
            TrustVerificationStatus.EXPIRED
        ),
        TrustVerificationStatus.REQUIRES_REVIEW to setOf(
            TrustVerificationStatus.UNDER_REVIEW,
            TrustVerificationStatus.PENDING_VERIFICATION,
            TrustVerificationStatus.VERIFIED,
            TrustVerificationStatus.REJECTED,
            TrustVerificationStatus.EXPIRED
        ),
        TrustVerificationStatus.VERIFIED to setOf(
            TrustVerificationStatus.EXPIRED,
            TrustVerificationStatus.REQUIRES_REVIEW
        ),
        TrustVerificationStatus.REJECTED to setOf(
            TrustVerificationStatus.DOCUMENT_UPLOADED,
            TrustVerificationStatus.PENDING_VERIFICATION,
            TrustVerificationStatus.REQUIRES_REVIEW
        ),
        TrustVerificationStatus.EXPIRED to setOf(
            TrustVerificationStatus.DOCUMENT_UPLOADED,
            TrustVerificationStatus.PENDING_VERIFICATION,
            TrustVerificationStatus.REQUIRES_REVIEW
        )
    )

    fun validateTransition(
        current: TrustVerificationStatus,
        target: TrustVerificationStatus,
        actorUid: String,
        submittedByUid: String,
        syncState: TrustDraftSyncState,
        verificationMethod: TrustVerificationMethod,
        reason: String,
        policy: TrustVerificationPolicy = TrustVerificationPolicy(),
        hasConfirmedVerifiedSource: Boolean = false
    ): TrustTransitionDecision {
        if (current == target) {
            return TrustTransitionDecision.Denied("NO_OP", "Case is already in status ${target.name}.")
        }
        val validTargets = allowedTransitions[current].orEmpty()
        if (target !in validTargets) {
            return TrustTransitionDecision.Denied(
                "INVALID_TRANSITION",
                "Cannot transition directly from ${current.name} to ${target.name}."
            )
        }

        // Security invariant: Offline or unsynced drafts can NEVER become VERIFIED.
        if (target == TrustVerificationStatus.VERIFIED &&
            syncState != TrustDraftSyncState.SYNCED_SERVER_CONFIRMED &&
            !hasConfirmedVerifiedSource
        ) {
            return TrustTransitionDecision.Denied(
                "OFFLINE_CANNOT_VERIFY",
                "Offline drafts or unsynced submissions cannot be marked VERIFIED."
            )
        }

        // Security invariant: OCR processing never grants VERIFIED status.
        if (target == TrustVerificationStatus.VERIFIED &&
            verificationMethod == TrustVerificationMethod.LOCAL_OCR_ASSISTED
        ) {
            return TrustTransitionDecision.Denied(
                "OCR_CANNOT_AUTO_VERIFY",
                "OCR extraction assists review only and cannot verify an identity or business."
            )
        }

        // Sandbox checks must never be recorded as VERIFIED.
        if (target == TrustVerificationStatus.VERIFIED &&
            verificationMethod == TrustVerificationMethod.SANDBOX_SIMULATION
        ) {
            return TrustTransitionDecision.Denied(
                "SANDBOX_CANNOT_VERIFY",
                "Sandbox adapter responses are non-production and cannot grant VERIFIED status."
            )
        }

        val isApprovalDecision = target == TrustVerificationStatus.VERIFIED ||
            target == TrustVerificationStatus.REJECTED

        if (isApprovalDecision) {
            if (actorUid.isBlank()) {
                return TrustTransitionDecision.Denied("UNAUTHENTICATED_ACTOR", "Reviewer identity is required.")
            }
            if (policy.requireMakerChecker &&
                submittedByUid.isNotBlank() &&
                actorUid == submittedByUid &&
                target == TrustVerificationStatus.VERIFIED
            ) {
                return TrustTransitionDecision.Denied(
                    "MAKER_CHECKER_VIOLATION",
                    "Maker-checker policy prevents the submitter from approving their own verification."
                )
            }
            if (target == TrustVerificationStatus.REJECTED && reason.trim().length < 6) {
                return TrustTransitionDecision.Denied(
                    "REJECTION_REASON_REQUIRED",
                    "A rejection reason (at least 6 characters) is mandatory."
                )
            }
        }

        return TrustTransitionDecision.Allowed(target)
    }

    /**
     * Explicit POS protection invariant: core cash/card/mobile checkout is never blocked
     * just because KYC/KYB compliance services are offline or unverified.
     */
    fun canProceedWithPosCheckout(
        isCreditSale: Boolean,
        saleTotalMinor: Long,
        customerTrustStatus: TrustVerificationStatus?,
        policy: TrustVerificationPolicy
    ): Boolean {
        if (!isCreditSale) return true
        if (policy.gateCustomerCreditAboveMinor <= 0L) return true
        if (saleTotalMinor < policy.gateCustomerCreditAboveMinor) return true
        return customerTrustStatus == TrustVerificationStatus.VERIFIED
    }
}
