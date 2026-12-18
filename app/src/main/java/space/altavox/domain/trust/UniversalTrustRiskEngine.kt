package space.altavox.domain.trust

data class RiskEvaluationInput(
    val documentHashesMatchingOtherSubjects: Int = 0,
    val documentNumbersMatchingOtherSubjects: Int = 0,
    val expiredDocumentCount: Int = 0,
    val expiringSoonDocumentCount: Int = 0,
    val ocrMismatchCount: Int = 0,
    val declaredOwnershipTotalPct: Double = 0.0,
    val entityStructure: LegalEntityStructure = LegalEntityStructure.SOLE_PROPRIETORSHIP,
    val beneficialOwnersDeclaredCount: Int = 0,
    val ownershipChangesLast30Days: Int = 0,
    val priorRejectedCaseCount: Int = 0,
    val watchlistFlag: Boolean = false,
    val watchlistReason: String = "",
    val offlinePendingDocumentCount: Int = 0,
    val overriddenSignalCodes: Map<String, String> = emptyMap()
)

object UniversalTrustRiskEngine {

    fun evaluate(input: RiskEvaluationInput): TrustRiskEvaluation {
        val rawSignals = mutableListOf<TrustRiskSignal>()

        if (input.watchlistFlag) {
            rawSignals += TrustRiskSignal(
                code = "SANCTIONS_OR_WATCHLIST_HIT",
                title = "Sanctions / Compliance Watchlist Flag",
                detail = input.watchlistReason.ifBlank { "Manual compliance watchlist flag active on subject." },
                weight = 65,
                requiresHumanReview = true
            )
        }

        if (input.documentHashesMatchingOtherSubjects > 0 || input.documentNumbersMatchingOtherSubjects > 0) {
            rawSignals += TrustRiskSignal(
                code = "DUPLICATE_DOCUMENT_DETECTED",
                title = "Duplicate Identity or Business Document",
                detail = "Detected ${input.documentHashesMatchingOtherSubjects} matching file hash(es) and " +
                    "${input.documentNumbersMatchingOtherSubjects} matching document number(s) across other profiles.",
                weight = 45,
                requiresHumanReview = true
            )
        }

        if (input.expiredDocumentCount > 0) {
            rawSignals += TrustRiskSignal(
                code = "EXPIRED_DOCUMENT",
                title = "Expired Verification Document",
                detail = "${input.expiredDocumentCount} attached document(s) have passed expiry date.",
                weight = 35,
                requiresHumanReview = true
            )
        } else if (input.expiringSoonDocumentCount > 0) {
            rawSignals += TrustRiskSignal(
                code = "EXPIRING_DOCUMENT_SOON",
                title = "Document Expiring Within Warning Window",
                detail = "${input.expiringSoonDocumentCount} document(s) require upcoming renewal.",
                weight = 15,
                requiresHumanReview = false
            )
        }

        if (input.ocrMismatchCount > 0) {
            rawSignals += TrustRiskSignal(
                code = "OCR_FIELD_MISMATCH",
                title = "OCR vs Form Field Discrepancy",
                detail = "${input.ocrMismatchCount} OCR field(s) differed from submitted text. Requires human confirmation (not auto-rejected).",
                weight = 20,
                requiresHumanReview = true
            )
        }

        if (input.entityStructure.requiresBeneficialOwnershipDeclaration) {
            if (input.beneficialOwnersDeclaredCount == 0) {
                rawSignals += TrustRiskSignal(
                    code = "MISSING_UBO_DECLARATION",
                    title = "Beneficial Owners (UBO) Not Declared",
                    detail = "${input.entityStructure.labelEn} requires UBO disclosure (>=25% ownership or effective control).",
                    weight = 30,
                    requiresHumanReview = true
                )
            } else if (input.declaredOwnershipTotalPct > 100.01) {
                rawSignals += TrustRiskSignal(
                    code = "OWNERSHIP_EXCEEDS_100",
                    title = "Ownership Shares Exceed 100%",
                    detail = "Declared shareholding sums to ${"%.1f".format(input.declaredOwnershipTotalPct)}%.",
                    weight = 35,
                    requiresHumanReview = true
                )
            }
        }

        if (input.ownershipChangesLast30Days >= 3) {
            rawSignals += TrustRiskSignal(
                code = "FREQUENT_OWNERSHIP_CHANGES",
                title = "Frequent Ownership / Director Changes",
                detail = "${input.ownershipChangesLast30Days} ownership or director changes recorded in the last 30 days.",
                weight = 20,
                requiresHumanReview = true
            )
        }

        if (input.priorRejectedCaseCount >= 2) {
            rawSignals += TrustRiskSignal(
                code = "REPEATED_REJECTIONS",
                title = "Multiple Prior Rejections",
                detail = "${input.priorRejectedCaseCount} prior verification submissions were rejected.",
                weight = 25,
                requiresHumanReview = true
            )
        }

        if (input.offlinePendingDocumentCount > 0) {
            rawSignals += TrustRiskSignal(
                code = "OFFLINE_EVIDENCE_UNSYNCED",
                title = "Offline Encrypted Draft Pending Sync",
                detail = "${input.offlinePendingDocumentCount} document(s) remain local and unconfirmed by server verification.",
                weight = 10,
                requiresHumanReview = false
            )
        }

        val resolvedSignals = rawSignals.map { signal ->
            val overrideReason = input.overriddenSignalCodes[signal.code]
            if (!overrideReason.isNullOrBlank()) {
                signal.copy(isOverridden = true, overrideReason = overrideReason)
            } else {
                signal
            }
        }

        val score = resolvedSignals.filterNot { it.isOverridden }.sumOf { it.weight }.coerceIn(0, 100)
        val level = TrustRiskLevel.fromScore(score)
        val requiresHuman = resolvedSignals.any { !it.isOverridden && it.requiresHumanReview } ||
            level == TrustRiskLevel.HIGH ||
            level == TrustRiskLevel.CRITICAL

        val summary = if (resolvedSignals.isEmpty()) {
            "No adverse AML/KYC signals detected."
        } else {
            val activeCount = resolvedSignals.count { !it.isOverridden }
            "$activeCount active risk signal(s) • Score $score/100 (${level.labelEn})"
        }

        return TrustRiskEvaluation(
            score = score,
            level = level,
            signals = resolvedSignals,
            requiresHumanReview = requiresHuman,
            summary = summary
        )
    }
}
