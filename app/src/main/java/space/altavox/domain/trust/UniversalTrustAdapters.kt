package space.altavox.domain.trust

import java.util.UUID

data class TrustProviderConfig(
    val providerKind: TrustProviderKind,
    val mode: TrustProviderMode = TrustProviderMode.MANUAL_VERIFICATION,
    val endpointUrl: String = "",
    val credentialReference: String = "", // Name of server secret/credential ref; never an embedded raw secret
    val timeoutSeconds: Int = 15,
    val maxRetries: Int = 2,
    val isEnabled: Boolean = true,
    val circuitHealthy: Boolean = true,
    val lastHealthStatus: String = "Manual review ready"
)

data class TrustProviderCheckRequest(
    val businessId: String,
    val caseId: String,
    val caseType: TrustCaseType,
    val subjectId: String,
    val fullName: String = "",
    val documentNumber: String = "",
    val registrationNumber: String = "",
    val tinNumber: String = "",
    val biometricConsentGranted: Boolean = false,
    val idempotencyKey: String = UUID.randomUUID().toString()
)

enum class TrustProviderOutcome {
    QUEUED_MANUAL_REVIEW,
    SANDBOX_NON_BINDING_PASS,
    PROVIDER_UNCONFIGURED_FALLBACK,
    CONSENT_REQUIRED_BLOCKED,
    LIVE_BACKEND_REQUIRED,
    FAILED_TRANSIENT
}

data class TrustProviderCheckResult(
    val providerKind: TrustProviderKind,
    val modeUsed: TrustProviderMode,
    val outcome: TrustProviderOutcome,
    val referenceId: String,
    val summary: String,
    val grantsOfficialVerification: Boolean = false,
    val retryRecommended: Boolean = false
)

interface VerificationProviderAdapter {
    val providerKind: TrustProviderKind
    suspend fun executeCheck(
        config: TrustProviderConfig,
        request: TrustProviderCheckRequest
    ): TrustProviderCheckResult
}

/**
 * Production-honest registry adapters:
 * - Never fabricate government NIDA/BRELA/TRA or biometric responses.
 * - `PRODUCTION` fails closed unless backed by a verified server Cloud Function + backend credential reference.
 * - `SANDBOX` is clearly labelled non-production (`grantsOfficialVerification = false`).
 * - `MANUAL_VERIFICATION` routes cleanly to compliance officer review.
 */
class StandardTrustProviderAdapter(
    override val providerKind: TrustProviderKind
) : VerificationProviderAdapter {

    override suspend fun executeCheck(
        config: TrustProviderConfig,
        request: TrustProviderCheckRequest
    ): TrustProviderCheckResult {
        require(config.providerKind == providerKind) { "Mismatched provider config for $providerKind" }

        if (!config.isEnabled || config.mode == TrustProviderMode.DISABLED) {
            return TrustProviderCheckResult(
                providerKind = providerKind,
                modeUsed = config.mode,
                outcome = TrustProviderOutcome.QUEUED_MANUAL_REVIEW,
                referenceId = "MAN-${request.idempotencyKey.take(8)}",
                summary = "${providerKind.displayName} is disabled; routed to manual compliance review.",
                grantsOfficialVerification = false
            )
        }

        if (providerKind == TrustProviderKind.FACE_LIVENESS_PROVIDER && !request.biometricConsentGranted) {
            return TrustProviderCheckResult(
                providerKind = providerKind,
                modeUsed = config.mode,
                outcome = TrustProviderOutcome.CONSENT_REQUIRED_BLOCKED,
                referenceId = "CONSENT-REQ-${request.idempotencyKey.take(6)}",
                summary = "Explicit user biometric consent is required before selfie/liveness processing. Use manual document review fallback instead.",
                grantsOfficialVerification = false
            )
        }

        return when (config.mode) {
            TrustProviderMode.DISABLED,
            TrustProviderMode.MANUAL_VERIFICATION -> TrustProviderCheckResult(
                providerKind = providerKind,
                modeUsed = TrustProviderMode.MANUAL_VERIFICATION,
                outcome = TrustProviderOutcome.QUEUED_MANUAL_REVIEW,
                referenceId = "MANUAL-${providerKind.name}-${request.idempotencyKey.take(8)}",
                summary = "Queued for manual verification by authorized Compliance Officer.",
                grantsOfficialVerification = false
            )

            TrustProviderMode.SANDBOX -> {
                val identifier = when (providerKind) {
                    TrustProviderKind.NIDA -> request.documentNumber
                    TrustProviderKind.BRELA -> request.registrationNumber
                    TrustProviderKind.TRA -> request.tinNumber
                    else -> request.documentNumber.ifBlank { request.registrationNumber }
                }
                if (identifier.isBlank() && providerKind != TrustProviderKind.FACE_LIVENESS_PROVIDER) {
                    TrustProviderCheckResult(
                        providerKind = providerKind,
                        modeUsed = TrustProviderMode.SANDBOX,
                        outcome = TrustProviderOutcome.QUEUED_MANUAL_REVIEW,
                        referenceId = "SBX-MISSING-${request.idempotencyKey.take(8)}",
                        summary = "Sandbox check skipped (missing identifier). Routed to manual review.",
                        grantsOfficialVerification = false
                    )
                } else {
                    TrustProviderCheckResult(
                        providerKind = providerKind,
                        modeUsed = TrustProviderMode.SANDBOX,
                        outcome = TrustProviderOutcome.SANDBOX_NON_BINDING_PASS,
                        referenceId = "SBX-${providerKind.name}-${request.idempotencyKey.take(8)}",
                        summary = "Sandbox check completed for format/health only. NOT an official government or KYC verification.",
                        grantsOfficialVerification = false
                    )
                }
            }

            TrustProviderMode.PRODUCTION -> {
                val hasConfig = config.endpointUrl.startsWith("https://") &&
                    config.credentialReference.isNotBlank() &&
                    config.circuitHealthy
                if (!hasConfig) {
                    TrustProviderCheckResult(
                        providerKind = providerKind,
                        modeUsed = TrustProviderMode.PRODUCTION,
                        outcome = TrustProviderOutcome.PROVIDER_UNCONFIGURED_FALLBACK,
                        referenceId = "UNCFG-${providerKind.name}-${request.idempotencyKey.take(8)}",
                        summary = "Production credentials/endpoint not configured on backend for ${providerKind.displayName}. Fell back safely to manual review.",
                        grantsOfficialVerification = false,
                        retryRecommended = false
                    )
                } else {
                    // Live institutional calls execute via backend Cloud Function proxy (runTrustProviderCheck),
                    // never with raw institutional API secrets on the Android client.
                    TrustProviderCheckResult(
                        providerKind = providerKind,
                        modeUsed = TrustProviderMode.PRODUCTION,
                        outcome = TrustProviderOutcome.LIVE_BACKEND_REQUIRED,
                        referenceId = "BKD-${providerKind.name}-${request.idempotencyKey.take(8)}",
                        summary = "Dispatching via server-side Cloud Function verification gateway (${config.credentialReference}).",
                        grantsOfficialVerification = false
                    )
                }
            }
        }
    }
}

object TrustProviderAdapterRegistry {
    private val adapters: Map<TrustProviderKind, VerificationProviderAdapter> =
        TrustProviderKind.entries.associateWith { StandardTrustProviderAdapter(it) }

    fun adapterFor(kind: TrustProviderKind): VerificationProviderAdapter =
        adapters.getValue(kind)

    fun defaultConfigsForBusiness(): List<TrustProviderConfig> = listOf(
        TrustProviderConfig(
            providerKind = TrustProviderKind.NIDA,
            mode = TrustProviderMode.MANUAL_VERIFICATION,
            lastHealthStatus = "Manual / requires NIDA institutional gateway credentials"
        ),
        TrustProviderConfig(
            providerKind = TrustProviderKind.BRELA,
            mode = TrustProviderMode.MANUAL_VERIFICATION,
            lastHealthStatus = "Manual / requires BRELA API access"
        ),
        TrustProviderConfig(
            providerKind = TrustProviderKind.TRA,
            mode = TrustProviderMode.MANUAL_VERIFICATION,
            lastHealthStatus = "Manual / requires TRA TIN verification gateway"
        ),
        TrustProviderConfig(
            providerKind = TrustProviderKind.IDENTITY_PROVIDER,
            mode = TrustProviderMode.SANDBOX,
            lastHealthStatus = "Sandbox test adapter active (non-binding)"
        ),
        TrustProviderConfig(
            providerKind = TrustProviderKind.DOCUMENT_PROVIDER,
            mode = TrustProviderMode.SANDBOX,
            lastHealthStatus = "ML Kit on-device OCR + Sandbox adapter"
        ),
        TrustProviderConfig(
            providerKind = TrustProviderKind.FACE_LIVENESS_PROVIDER,
            mode = TrustProviderMode.MANUAL_VERIFICATION,
            lastHealthStatus = "Optional consented selfie + manual fallback"
        )
    )
}
