package space.altavox.data.trust

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import space.altavox.data.local.TrustAuditEventEntity
import space.altavox.data.local.TrustAuthorizedRepresentativeEntity
import space.altavox.data.local.TrustBeneficialOwnerEntity
import space.altavox.data.local.TrustBusinessDocumentEntity
import space.altavox.data.local.TrustBusinessOwnerEntity
import space.altavox.data.local.TrustBusinessProfileEntity
import space.altavox.data.local.TrustComplianceEventEntity
import space.altavox.data.local.TrustDirectorEntity
import space.altavox.data.local.TrustIdentityDocumentEntity
import space.altavox.data.local.TrustIndividualProfileEntity
import space.altavox.data.local.TrustKybCaseEntity
import space.altavox.data.local.TrustKycCaseEntity
import space.altavox.data.local.TrustProviderIntegrationEntity
import space.altavox.data.local.TrustRetentionPolicyEntity
import space.altavox.data.local.TrustReviewAssignmentEntity
import space.altavox.data.local.TrustRiskAssessmentEntity
import space.altavox.data.local.TrustVerificationCheckEntity
import space.altavox.data.local.TrustVerificationEvidenceEntity
import space.altavox.data.local.UniversalTrustDao
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.trust.DataSubjectRequestType
import space.altavox.domain.trust.LegalEntityStructure
import space.altavox.domain.trust.RiskEvaluationInput
import space.altavox.domain.trust.TrustCaseType
import space.altavox.domain.trust.TrustDocumentCategory
import space.altavox.domain.trust.TrustDocumentType
import space.altavox.domain.trust.TrustDraftSyncState
import space.altavox.domain.trust.TrustOcrExtractionResult
import space.altavox.domain.trust.TrustOwnerRole
import space.altavox.domain.trust.TrustProviderAdapterRegistry
import space.altavox.domain.trust.TrustProviderCheckRequest
import space.altavox.domain.trust.TrustProviderConfig
import space.altavox.domain.trust.TrustProviderKind
import space.altavox.domain.trust.TrustProviderMode
import space.altavox.domain.trust.TrustProviderOutcome
import space.altavox.domain.trust.TrustRetentionBasis
import space.altavox.domain.trust.TrustRiskEvaluation
import space.altavox.domain.trust.TrustSubjectScope
import space.altavox.domain.trust.TrustTransitionDecision
import space.altavox.domain.trust.TrustVerificationMethod
import space.altavox.domain.trust.TrustVerificationPolicy
import space.altavox.domain.trust.TrustVerificationStatus
import space.altavox.domain.trust.UniversalTrustRiskEngine
import space.altavox.domain.trust.UniversalTrustStateMachine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class TrustActionOutcome(
    val success: Boolean,
    val message: String,
    val caseId: String = "",
    val ocrResult: TrustOcrExtractionResult? = null
)

@Singleton
class UniversalTrustRepository @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val dao: UniversalTrustDao,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val ocrService: UniversalTrustOcrService
) {
    private val functions: FirebaseFunctions by lazy { FirebaseFunctions.getInstance("us-central1") }
    private val storage: FirebaseStorage by lazy { FirebaseStorage.getInstance() }

    // ---- Reactive Room Streams ----
    fun observeIndividualProfiles(businessId: String): Flow<List<TrustIndividualProfileEntity>> =
        dao.observeIndividualProfiles(businessId)

    fun observeBusinessProfiles(businessId: String): Flow<List<TrustBusinessProfileEntity>> =
        dao.observeBusinessProfiles(businessId)

    fun observeKycCases(businessId: String): Flow<List<TrustKycCaseEntity>> =
        dao.observeKycCases(businessId)

    fun observeKybCases(businessId: String): Flow<List<TrustKybCaseEntity>> =
        dao.observeKybCases(businessId)

    fun observeIdentityDocuments(businessId: String): Flow<List<TrustIdentityDocumentEntity>> =
        dao.observeIdentityDocuments(businessId)

    fun observeBusinessDocuments(businessId: String): Flow<List<TrustBusinessDocumentEntity>> =
        dao.observeBusinessDocuments(businessId)

    fun observeBusinessOwners(businessId: String): Flow<List<TrustBusinessOwnerEntity>> =
        dao.observeBusinessOwners(businessId)

    fun observeBeneficialOwners(businessId: String): Flow<List<TrustBeneficialOwnerEntity>> =
        dao.observeBeneficialOwners(businessId)

    fun observeDirectors(businessId: String): Flow<List<TrustDirectorEntity>> =
        dao.observeDirectors(businessId)

    fun observeAuthorizedRepresentatives(businessId: String): Flow<List<TrustAuthorizedRepresentativeEntity>> =
        dao.observeAuthorizedRepresentatives(businessId)

    fun observeVerificationChecks(businessId: String): Flow<List<TrustVerificationCheckEntity>> =
        dao.observeVerificationChecks(businessId)

    fun observeVerificationEvidence(businessId: String): Flow<List<TrustVerificationEvidenceEntity>> =
        dao.observeVerificationEvidence(businessId)

    fun observeRiskAssessments(businessId: String): Flow<List<TrustRiskAssessmentEntity>> =
        dao.observeRiskAssessments(businessId)

    fun observeReviewAssignments(businessId: String): Flow<List<TrustReviewAssignmentEntity>> =
        dao.observeReviewAssignments(businessId)

    fun observeComplianceEvents(businessId: String): Flow<List<TrustComplianceEventEntity>> =
        dao.observeComplianceEvents(businessId)

    fun observeAuditEvents(businessId: String): Flow<List<TrustAuditEventEntity>> =
        dao.observeAuditEvents(businessId)

    fun observeProviderIntegrations(businessId: String): Flow<List<TrustProviderIntegrationEntity>> =
        dao.observeProviderIntegrations(businessId)

    fun observeRetentionPolicies(businessId: String): Flow<List<TrustRetentionPolicyEntity>> =
        dao.observeRetentionPolicies(businessId)

    // ---- Bootstrap Default Settings & Retention Policies ----
    suspend fun ensureDefaultsInitialized(businessId: String, actorUid: String) {
        if (businessId.isBlank()) return
        val now = System.currentTimeMillis()
        TrustProviderAdapterRegistry.defaultConfigsForBusiness().forEach { cfg ->
            val existing = dao.getProviderIntegration(businessId, cfg.providerKind.name)
            if (existing == null) {
                dao.upsertProviderIntegration(
                    TrustProviderIntegrationEntity(
                        id = "${businessId}_${cfg.providerKind.name}",
                        businessId = businessId,
                        providerKind = cfg.providerKind.name,
                        mode = cfg.mode.name,
                        endpointUrl = cfg.endpointUrl,
                        credentialReference = cfg.credentialReference,
                        timeoutSeconds = cfg.timeoutSeconds,
                        maxRetries = cfg.maxRetries,
                        isEnabled = cfg.isEnabled,
                        circuitHealthy = cfg.circuitHealthy,
                        lastHealthStatus = cfg.lastHealthStatus,
                        updatedByUid = actorUid,
                        updatedEpochMs = now
                    )
                )
            }
        }
        val categories = listOf(
            TrustDocumentCategory.IDENTITY.name to TrustRetentionBasis.AML_STATUTORY_5YR,
            TrustDocumentCategory.BUSINESS.name to TrustRetentionBasis.AML_STATUTORY_5YR,
            TrustDocumentCategory.SELFIE_LIVENESS.name to TrustRetentionBasis.SELFIE_MINIMIZED
        )
        categories.forEach { (cat, basis) ->
            dao.upsertRetentionPolicy(
                TrustRetentionPolicyEntity(
                    id = "${businessId}_$cat",
                    businessId = businessId,
                    documentCategory = cat,
                    legalBasis = basis.name,
                    retentionDays = basis.minDays,
                    autoAnonymizeExpiredDrafts = cat == TrustDocumentCategory.SELFIE_LIVENESS.name,
                    requireMakerChecker = true,
                    gateCustomerCreditAboveMinor = 0L,
                    expiryWarningDays = 30,
                    updatedByUid = actorUid,
                    updatedEpochMs = now
                )
            )
        }
    }

    // ---- KYC Creation & Submission ----
    suspend fun createOrUpdateKycCase(
        business: Business,
        member: BusinessMember?,
        existingCaseId: String? = null,
        fullName: String,
        dateOfBirthIso: String,
        nationality: String,
        nationalIdRaw: String,
        phoneNumber: String,
        email: String,
        residentialAddress: String,
        occupationOrRole: String,
        scope: TrustSubjectScope,
        linkedPartyId: String = "",
        consentPdpaGranted: Boolean,
        consentBiometricGranted: Boolean,
        submitForVerification: Boolean,
        isOfflineMode: Boolean
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (actorUid.isBlank()) return TrustActionOutcome(false, "Sign in required before submitting KYC.")
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_SUBMIT_KYC)) {
            return TrustActionOutcome(false, "Permission denied: TRUST_SUBMIT_KYC required.")
        }
        val cleanName = fullName.trim()
        if (cleanName.length < 3) {
            return TrustActionOutcome(false, "Applicant full name is required.")
        }
        if (!consentPdpaGranted) {
            return TrustActionOutcome(false, "PDPA 2022 data processing consent acknowledgement is required.")
        }

        val now = System.currentTimeMillis()
        val caseId = existingCaseId ?: "kyc-${UUID.randomUUID().toString().take(12)}"
        val existingCase = existingCaseId?.let { dao.getKycCase(business.id, it) }
        val profileId = existingCase?.individualProfileId ?: "ind-${UUID.randomUUID().toString().take(12)}"

        val maskedId = UniversalTrustVault.maskIdentifier(nationalIdRaw)
        val idHash = UniversalTrustVault.hashIdentifier(nationalIdRaw)
        val encryptedIdRef = if (nationalIdRaw.isNotBlank()) {
            runCatching { space.altavox.data.security.AndroidKeystoreVault.encrypt(nationalIdRaw.trim()) }.getOrDefault("")
        } else ""

        val initialStatus = if (submitForVerification) {
            TrustVerificationStatus.PENDING_VERIFICATION
        } else {
            TrustVerificationStatus.DOCUMENT_UPLOADED
        }

        val profile = TrustIndividualProfileEntity(
            id = profileId,
            businessId = business.id,
            linkedSubjectScope = scope.name,
            linkedPartyId = linkedPartyId.trim(),
            fullName = cleanName,
            dateOfBirthIso = dateOfBirthIso.trim(),
            nationality = nationality.trim().ifBlank { "TZ" },
            nationalIdMasked = maskedId,
            nationalIdEncryptedRef = encryptedIdRef,
            nationalIdHash = idHash,
            phoneNumber = phoneNumber.trim(),
            email = email.trim(),
            residentialAddress = residentialAddress.trim(),
            occupationOrRole = occupationOrRole.trim(),
            consentPdpaGranted = consentPdpaGranted,
            consentBiometricGranted = consentBiometricGranted,
            consentTimestampEpochMs = now,
            kycStatus = initialStatus.name,
            riskLevel = existingCase?.riskLevel ?: "LOW",
            syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
            submittedByUid = existingCase?.submittedByUid?.ifBlank { actorUid } ?: actorUid,
            createdEpochMs = existingCase?.createdEpochMs ?: now,
            updatedEpochMs = now
        )

        val kycCase = TrustKycCaseEntity(
            id = caseId,
            businessId = business.id,
            individualProfileId = profileId,
            subjectDisplayName = cleanName,
            subjectScope = scope.name,
            status = initialStatus.name,
            verificationMethod = TrustVerificationMethod.MANUAL_REVIEW.name,
            riskScore = existingCase?.riskScore ?: 0,
            riskLevel = existingCase?.riskLevel ?: "LOW",
            submittedByUid = profile.submittedByUid,
            assignedReviewerUid = existingCase?.assignedReviewerUid.orEmpty(),
            decidedByUid = existingCase?.decidedByUid.orEmpty(),
            decisionReason = existingCase?.decisionReason.orEmpty(),
            expiryEpochMs = existingCase?.expiryEpochMs ?: 0L,
            syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
            idempotencyKey = existingCase?.idempotencyKey?.ifBlank { UUID.randomUUID().toString() }
                ?: UUID.randomUUID().toString(),
            createdEpochMs = existingCase?.createdEpochMs ?: now,
            updatedEpochMs = now
        )

        val audit = TrustAuditEventEntity(
            id = "aud-${UUID.randomUUID().toString().take(12)}",
            businessId = business.id,
            targetCaseId = caseId,
            entityType = "KYC_CASE",
            action = if (submitForVerification) "KYC_SUBMITTED" else "KYC_DRAFT_SAVED",
            actorUid = actorUid,
            actorName = member?.displayName.orEmpty(),
            previousState = existingCase?.status.orEmpty(),
            newState = initialStatus.name,
            detail = "KYC profile saved for $cleanName (scope: ${scope.name}, consent=${consentPdpaGranted})",
            syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
            createdEpochMs = now
        )

        dao.saveKycCaseWithAudit(profile, kycCase, audit)
        dao.upsertComplianceEvent(
            TrustComplianceEventEntity(
                id = "cmp-${UUID.randomUUID().toString().take(12)}",
                businessId = business.id,
                caseId = caseId,
                eventType = "CONSENT_CAPTURED",
                subjectName = cleanName,
                status = "COMPLETED",
                legalBasis = TrustRetentionBasis.PDPA_CONSENT.name,
                detail = "PDPA consent=$consentPdpaGranted, optionalBiometric=$consentBiometricGranted",
                actorUid = actorUid,
                createdEpochMs = now,
                updatedEpochMs = now
            )
        )
        recomputeCaseRisk(business.id, caseId, TrustCaseType.KYC, actorUid)

        if (!isOfflineMode) {
            syncPendingTrustRecords(business, actorUid)
        }
        return TrustActionOutcome(
            success = true,
            message = if (isOfflineMode) {
                "Encrypted KYC draft saved locally. Will sync automatically when online (never marked verified offline)."
            } else {
                "KYC case saved (${initialStatus.labelEn})."
            },
            caseId = caseId
        )
    }

    // ---- KYB Creation & Submission ----
    suspend fun createOrUpdateKybCase(
        business: Business,
        member: BusinessMember?,
        existingCaseId: String? = null,
        legalName: String,
        tradingName: String,
        entityStructure: LegalEntityStructure,
        registrationNumber: String,
        tinNumber: String,
        businessLicenceNumber: String,
        registrationAuthority: String,
        registeredAddress: String,
        operatingAddress: String,
        industrySector: String,
        incorporationDateIso: String,
        submitForVerification: Boolean,
        isOfflineMode: Boolean
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (actorUid.isBlank()) return TrustActionOutcome(false, "Sign in required before submitting KYB.")
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_SUBMIT_KYB)) {
            return TrustActionOutcome(false, "Permission denied: TRUST_SUBMIT_KYB required.")
        }
        val cleanLegalName = legalName.trim()
        if (cleanLegalName.length < 3) {
            return TrustActionOutcome(false, "Registered business legal name is required.")
        }

        val now = System.currentTimeMillis()
        val caseId = existingCaseId ?: "kyb-${UUID.randomUUID().toString().take(12)}"
        val existingCase = existingCaseId?.let { dao.getKybCase(business.id, it) }
        val profileId = existingCase?.businessProfileId ?: "bizp-${UUID.randomUUID().toString().take(12)}"
        val initialStatus = if (submitForVerification) {
            TrustVerificationStatus.PENDING_VERIFICATION
        } else {
            TrustVerificationStatus.DOCUMENT_UPLOADED
        }

        val profile = TrustBusinessProfileEntity(
            id = profileId,
            businessId = business.id,
            legalName = cleanLegalName,
            tradingName = tradingName.trim().ifBlank { cleanLegalName },
            entityStructure = entityStructure.name,
            registrationNumber = registrationNumber.trim(),
            tinNumber = tinNumber.trim(),
            businessLicenceNumber = businessLicenceNumber.trim(),
            registrationAuthority = registrationAuthority.trim().ifBlank { "BRELA" },
            countryCode = "TZ",
            registeredAddress = registeredAddress.trim(),
            operatingAddress = operatingAddress.trim().ifBlank { registeredAddress.trim() },
            industrySector = industrySector.trim(),
            incorporationDateIso = incorporationDateIso.trim(),
            kybStatus = initialStatus.name,
            riskLevel = existingCase?.riskLevel ?: "LOW",
            syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
            submittedByUid = existingCase?.submittedByUid?.ifBlank { actorUid } ?: actorUid,
            createdEpochMs = existingCase?.createdEpochMs ?: now,
            updatedEpochMs = now
        )

        val kybCase = TrustKybCaseEntity(
            id = caseId,
            businessId = business.id,
            businessProfileId = profileId,
            businessDisplayName = cleanLegalName,
            entityStructure = entityStructure.name,
            status = initialStatus.name,
            verificationMethod = TrustVerificationMethod.MANUAL_REVIEW.name,
            riskScore = existingCase?.riskScore ?: 0,
            riskLevel = existingCase?.riskLevel ?: "LOW",
            submittedByUid = profile.submittedByUid,
            assignedReviewerUid = existingCase?.assignedReviewerUid.orEmpty(),
            decidedByUid = existingCase?.decidedByUid.orEmpty(),
            decisionReason = existingCase?.decisionReason.orEmpty(),
            expiryEpochMs = existingCase?.expiryEpochMs ?: 0L,
            syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
            idempotencyKey = existingCase?.idempotencyKey?.ifBlank { UUID.randomUUID().toString() }
                ?: UUID.randomUUID().toString(),
            createdEpochMs = existingCase?.createdEpochMs ?: now,
            updatedEpochMs = now
        )

        val audit = TrustAuditEventEntity(
            id = "aud-${UUID.randomUUID().toString().take(12)}",
            businessId = business.id,
            targetCaseId = caseId,
            entityType = "KYB_CASE",
            action = if (submitForVerification) "KYB_SUBMITTED" else "KYB_DRAFT_SAVED",
            actorUid = actorUid,
            actorName = member?.displayName.orEmpty(),
            previousState = existingCase?.status.orEmpty(),
            newState = initialStatus.name,
            detail = "KYB profile saved for $cleanLegalName (${entityStructure.labelEn})",
            syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
            createdEpochMs = now
        )

        dao.saveKybCaseWithAudit(profile, kybCase, audit)
        recomputeCaseRisk(business.id, caseId, TrustCaseType.KYB, actorUid)

        if (!isOfflineMode) {
            syncPendingTrustRecords(business, actorUid)
        }
        return TrustActionOutcome(
            success = true,
            message = if (isOfflineMode) {
                "Encrypted KYB draft stored locally for sync."
            } else {
                "KYB case saved (${initialStatus.labelEn})."
            },
            caseId = caseId
        )
    }

    // ---- Ownership, Beneficial Owners, Directors, Representatives ----
    suspend fun addOwnershipParty(
        businessId: String,
        member: BusinessMember?,
        businessProfileId: String,
        kybCaseId: String,
        ownerRole: TrustOwnerRole,
        fullName: String,
        nationality: String,
        nationalIdRaw: String,
        ownershipPercent: Double,
        isIndirectOwnership: Boolean = false,
        controlMechanism: String = "Direct Shareholding",
        titleOrDesignation: String = "",
        phoneOrMandate: String = ""
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_SUBMIT_KYB)) {
            return TrustActionOutcome(false, "Permission denied: TRUST_SUBMIT_KYB required.")
        }
        if (fullName.trim().length < 3) return TrustActionOutcome(false, "Full name is required.")
        if (ownershipPercent < 0.0 || ownershipPercent > 100.0) {
            return TrustActionOutcome(false, "Ownership percentage must be between 0% and 100%.")
        }
        val now = System.currentTimeMillis()
        val maskedId = UniversalTrustVault.maskIdentifier(nationalIdRaw)
        val partyId = "pty-${UUID.randomUUID().toString().take(12)}"

        when (ownerRole) {
            TrustOwnerRole.PROPRIETOR, TrustOwnerRole.SHAREHOLDER -> {
                dao.upsertBusinessOwner(
                    TrustBusinessOwnerEntity(
                        id = partyId,
                        businessId = businessId,
                        businessProfileId = businessProfileId,
                        fullName = fullName.trim(),
                        nationality = nationality.trim().ifBlank { "TZ" },
                        nationalIdMasked = maskedId,
                        ownershipPercent = ownershipPercent,
                        role = ownerRole.name,
                        createdEpochMs = now,
                        updatedEpochMs = now
                    )
                )
            }
            TrustOwnerRole.BENEFICIAL_OWNER -> {
                dao.upsertBeneficialOwner(
                    TrustBeneficialOwnerEntity(
                        id = partyId,
                        businessId = businessId,
                        businessProfileId = businessProfileId,
                        fullName = fullName.trim(),
                        ownershipPercent = ownershipPercent,
                        isIndirectOwnership = isIndirectOwnership,
                        controlMechanism = controlMechanism.trim().ifBlank { "Direct Shareholding" },
                        nationality = nationality.trim().ifBlank { "TZ" },
                        idDocumentMasked = maskedId,
                        createdEpochMs = now,
                        updatedEpochMs = now
                    )
                )
            }
            TrustOwnerRole.DIRECTOR -> {
                dao.upsertDirector(
                    TrustDirectorEntity(
                        id = partyId,
                        businessId = businessId,
                        businessProfileId = businessProfileId,
                        fullName = fullName.trim(),
                        title = titleOrDesignation.trim().ifBlank { "Director" },
                        nationality = nationality.trim().ifBlank { "TZ" },
                        idDocumentMasked = maskedId,
                        createdEpochMs = now,
                        updatedEpochMs = now
                    )
                )
            }
            TrustOwnerRole.AUTHORIZED_REPRESENTATIVE -> {
                dao.upsertAuthorizedRepresentative(
                    TrustAuthorizedRepresentativeEntity(
                        id = partyId,
                        businessId = businessId,
                        businessProfileId = businessProfileId,
                        fullName = fullName.trim(),
                        designation = titleOrDesignation.trim().ifBlank { "Authorized Signatory" },
                        phoneNumber = phoneOrMandate.trim(),
                        mandateReference = phoneOrMandate.trim(),
                        createdEpochMs = now,
                        updatedEpochMs = now
                    )
                )
            }
        }

        dao.appendAuditEvent(
            TrustAuditEventEntity(
                id = "aud-${UUID.randomUUID().toString().take(12)}",
                businessId = businessId,
                targetCaseId = kybCaseId,
                entityType = "OWNERSHIP_${ownerRole.name}",
                action = "OWNERSHIP_PARTY_ADDED",
                actorUid = actorUid,
                actorName = member?.displayName.orEmpty(),
                newState = "${fullName.trim()} (${ownershipPercent}%)",
                detail = "Added ${ownerRole.labelEn}: ${fullName.trim()}",
                syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                createdEpochMs = now
            )
        )
        if (kybCaseId.isNotBlank()) {
            recomputeCaseRisk(businessId, kybCaseId, TrustCaseType.KYB, actorUid)
        }
        return TrustActionOutcome(true, "${ownerRole.labelEn} recorded.", kybCaseId)
    }

    // ---- Secure Document Upload + Optional ML Kit OCR ----
    suspend fun attachEncryptedDocument(
        business: Business,
        member: BusinessMember?,
        caseId: String,
        caseType: TrustCaseType,
        profileId: String,
        documentType: TrustDocumentType,
        documentNumberRaw: String,
        expiryDateIso: String,
        issuingAuthorityOrCountry: String,
        documentUri: Uri,
        runOcr: Boolean,
        biometricConsentConfirmed: Boolean = false
    ): TrustActionOutcome = withContext(Dispatchers.IO) {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (actorUid.isBlank()) return@withContext TrustActionOutcome(false, "Sign in required.")
        val requiredPerm = if (caseType == TrustCaseType.KYC) PosPermission.TRUST_SUBMIT_KYC else PosPermission.TRUST_SUBMIT_KYB
        if (!RolePermissionMatrix.hasPermission(member, requiredPerm)) {
            return@withContext TrustActionOutcome(false, "Permission denied for document upload.")
        }
        if (documentType.category == TrustDocumentCategory.SELFIE_LIVENESS && !biometricConsentConfirmed) {
            return@withContext TrustActionOutcome(
                false,
                "Explicit biometric consent must be granted before capturing or uploading selfie/liveness media."
            )
        }

        val docId = "doc-${UUID.randomUUID().toString().take(12)}"
        val storeResult = UniversalTrustVault.storeUriInVault(appContext, business.id, docId, documentUri)
        if (storeResult is VaultStoreResult.Rejected) {
            return@withContext TrustActionOutcome(false, storeResult.reason)
        }
        val stored = storeResult as VaultStoreResult.Success
        val now = System.currentTimeMillis()
        val docNumHash = UniversalTrustVault.hashIdentifier(documentNumberRaw)
        val docNumMasked = UniversalTrustVault.maskIdentifier(documentNumberRaw)

        var ocrResult: TrustOcrExtractionResult? = null
        var ocrJsonStr = "{}"
        var mismatchCount = 0
        var finalDocStatus = TrustVerificationStatus.DOCUMENT_UPLOADED

        if (runOcr && stored.mimeType.startsWith("image/") && documentType.category != TrustDocumentCategory.SELFIE_LIVENESS) {
            val plainBytes = UniversalTrustVault.readEncryptedFile(stored.encryptedFilePath).getOrNull()
            if (plainBytes != null) {
                val kycProfile = if (caseType == TrustCaseType.KYC) dao.getIndividualProfile(business.id, profileId) else null
                val kybProfile = if (caseType == TrustCaseType.KYB) dao.getBusinessProfile(business.id, profileId) else null
                val res = ocrService.extractFromImageBytes(
                    imageBytes = plainBytes,
                    hintDocumentType = documentType,
                    submittedFullName = kycProfile?.fullName ?: kybProfile?.legalName.orEmpty(),
                    submittedDocumentNumber = documentNumberRaw,
                    submittedTinNumber = kybProfile?.tinNumber.orEmpty(),
                    submittedRegistrationNumber = kybProfile?.registrationNumber.orEmpty()
                )
                ocrResult = res
                mismatchCount = res.fieldMismatches.size
                finalDocStatus = if (mismatchCount > 0) TrustVerificationStatus.REQUIRES_REVIEW else TrustVerificationStatus.OCR_PROCESSED
                ocrJsonStr = JSONObject().apply {
                    put("confidence", res.confidenceScore)
                    put("detectedType", res.detectedDocumentType?.name ?: "")
                    put("extractedDocNumberMasked", UniversalTrustVault.maskIdentifier(res.extractedDocumentNumber))
                    put("extractedTinMasked", UniversalTrustVault.maskIdentifier(res.extractedTinNumber))
                    put("extractedExpiryIso", res.extractedExpiryDateIso)
                    put("mismatches", JSONArray(res.fieldMismatches))
                    put("warnings", JSONArray(res.qualityWarnings))
                    put("grantsVerification", false) // Invariant: OCR never verifies
                }.toString()
            }
        }

        val resolvedExpiryIso = expiryDateIso.trim().ifBlank { ocrResult?.extractedExpiryDateIso.orEmpty() }
        val expiryEpochMs = parseIsoDateEpoch(resolvedExpiryIso)
        val storagePath = "users/$actorUid/businesses/${business.id}/trust_vault/$caseId/$docId.enc"

        if (caseType == TrustCaseType.KYC) {
            dao.upsertIdentityDocument(
                TrustIdentityDocumentEntity(
                    id = docId,
                    businessId = business.id,
                    kycCaseId = caseId,
                    individualProfileId = profileId,
                    documentType = documentType.name,
                    documentNumberMasked = docNumMasked,
                    documentNumberHash = docNumHash,
                    issuingCountry = issuingAuthorityOrCountry.trim().ifBlank { "TZ" },
                    expiryDateIso = resolvedExpiryIso,
                    expiryEpochMs = expiryEpochMs,
                    encryptedFilePath = stored.encryptedFilePath,
                    storageObjectPath = storagePath,
                    mimeType = stored.mimeType,
                    fileSizeBytes = stored.fileSizeBytes,
                    fileSha256 = stored.sha256Hex,
                    ocrPreviewJson = ocrJsonStr,
                    ocrMismatchCount = mismatchCount,
                    status = finalDocStatus.name,
                    syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                    uploadedByUid = actorUid,
                    createdEpochMs = now,
                    updatedEpochMs = now
                )
            )
        } else {
            dao.upsertBusinessDocument(
                TrustBusinessDocumentEntity(
                    id = docId,
                    businessId = business.id,
                    kybCaseId = caseId,
                    businessProfileId = profileId,
                    documentType = documentType.name,
                    documentNumberMasked = docNumMasked,
                    documentNumberHash = docNumHash,
                    issuingAuthority = issuingAuthorityOrCountry.trim().ifBlank { "BRELA" },
                    expiryDateIso = resolvedExpiryIso,
                    expiryEpochMs = expiryEpochMs,
                    encryptedFilePath = stored.encryptedFilePath,
                    storageObjectPath = storagePath,
                    mimeType = stored.mimeType,
                    fileSizeBytes = stored.fileSizeBytes,
                    fileSha256 = stored.sha256Hex,
                    ocrPreviewJson = ocrJsonStr,
                    ocrMismatchCount = mismatchCount,
                    status = finalDocStatus.name,
                    syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                    uploadedByUid = actorUid,
                    createdEpochMs = now,
                    updatedEpochMs = now
                )
            )
        }

        dao.insertVerificationEvidence(
            TrustVerificationEvidenceEntity(
                id = "ev-${UUID.randomUUID().toString().take(12)}",
                businessId = business.id,
                caseId = caseId,
                caseType = caseType.name,
                evidenceKind = if (ocrResult != null) "OCR_EXTRACTION" else "DOCUMENT_HASH",
                summary = "Encrypted ${documentType.labelEn} (${stored.mimeType}, ${stored.fileSizeBytes / 1024} KiB)" +
                    if (mismatchCount > 0) " • $mismatchCount OCR mismatch warning(s) for human review" else "",
                payloadJson = ocrJsonStr,
                createdByUid = actorUid,
                createdEpochMs = now
            )
        )

        dao.appendAuditEvent(
            TrustAuditEventEntity(
                id = "aud-${UUID.randomUUID().toString().take(12)}",
                businessId = business.id,
                targetCaseId = caseId,
                entityType = "${caseType.name}_DOCUMENT",
                action = "DOCUMENT_ENCRYPTED_UPLOAD",
                actorUid = actorUid,
                actorName = member?.displayName.orEmpty(),
                newState = finalDocStatus.name,
                detail = "Encrypted ${documentType.name} attached (sha256 prefix ${stored.sha256Hex.take(10)})",
                syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                createdEpochMs = now
            )
        )

        recomputeCaseRisk(business.id, caseId, caseType, actorUid)
        TrustActionOutcome(
            success = true,
            message = if (ocrResult != null) {
                "Document encrypted in local vault & OCR extracted (status: ${finalDocStatus.labelEn}; requires verification)."
            } else {
                "Document encrypted in local vault (${stored.mimeType})."
            },
            caseId = caseId,
            ocrResult = ocrResult
        )
    }

    // ---- Risk Engine Execution & Override ----
    suspend fun recomputeCaseRisk(
        businessId: String,
        caseId: String,
        caseType: TrustCaseType,
        actorUid: String,
        watchlistFlag: Boolean = false,
        watchlistReason: String = "",
        overriddenSignals: Map<String, String> = emptyMap()
    ): TrustRiskEvaluation {
        val now = System.currentTimeMillis()
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L

        val evaluation = if (caseType == TrustCaseType.KYC) {
            val kycCase = dao.getKycCase(businessId, caseId)
            val docs = dao.getIdentityDocsForCase(businessId, caseId)
            val profileId = kycCase?.individualProfileId.orEmpty()
            var dupHashes = 0
            var dupNumbers = 0
            docs.forEach { d ->
                if (d.fileSha256.isNotBlank()) {
                    dupHashes += dao.countDuplicateIdentityFileHash(businessId, d.fileSha256, profileId)
                }
                if (d.documentNumberHash.isNotBlank()) {
                    dupNumbers += dao.countDuplicateIdentityDocNumber(businessId, d.documentNumberHash, profileId)
                }
            }
            val expiredCount = docs.count { it.expiryEpochMs > 0L && it.expiryEpochMs < now }
            val expiringSoon = docs.count { it.expiryEpochMs in now..(now + thirtyDaysMs) }
            val ocrMismatches = docs.sumOf { it.ocrMismatchCount }
            val unsynced = docs.count { it.syncState != TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name }

            UniversalTrustRiskEngine.evaluate(
                RiskEvaluationInput(
                    documentHashesMatchingOtherSubjects = dupHashes,
                    documentNumbersMatchingOtherSubjects = dupNumbers,
                    expiredDocumentCount = expiredCount,
                    expiringSoonDocumentCount = expiringSoon,
                    ocrMismatchCount = ocrMismatches,
                    watchlistFlag = watchlistFlag,
                    watchlistReason = watchlistReason,
                    offlinePendingDocumentCount = unsynced,
                    overriddenSignalCodes = overriddenSignals
                )
            ).also { eval ->
                if (kycCase != null) {
                    val nextStatus = if (eval.requiresHumanReview && kycCase.status == TrustVerificationStatus.PENDING_VERIFICATION.name) {
                        TrustVerificationStatus.REQUIRES_REVIEW.name
                    } else kycCase.status
                    dao.upsertKycCase(
                        kycCase.copy(
                            riskScore = eval.score,
                            riskLevel = eval.level.name,
                            status = nextStatus,
                            updatedEpochMs = now
                        )
                    )
                }
            }
        } else {
            val kybCase = dao.getKybCase(businessId, caseId)
            val profileId = kybCase?.businessProfileId.orEmpty()
            val profile = dao.getBusinessProfile(businessId, profileId)
            val docs = dao.getBusinessDocsForCase(businessId, caseId)
            val ubos = dao.getBeneficialOwnersForProfile(businessId, profileId)

            var dupHashes = 0
            docs.forEach { d ->
                if (d.fileSha256.isNotBlank()) {
                    dupHashes += dao.countDuplicateBusinessFileHash(businessId, d.fileSha256, profileId)
                }
            }
            val expiredCount = docs.count { it.expiryEpochMs > 0L && it.expiryEpochMs < now }
            val expiringSoon = docs.count { it.expiryEpochMs in now..(now + thirtyDaysMs) }
            val ocrMismatches = docs.sumOf { it.ocrMismatchCount }
            val unsynced = docs.count { it.syncState != TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name }
            val structure = LegalEntityStructure.entries.firstOrNull { it.name == profile?.entityStructure }
                ?: LegalEntityStructure.SOLE_PROPRIETORSHIP

            UniversalTrustRiskEngine.evaluate(
                RiskEvaluationInput(
                    documentHashesMatchingOtherSubjects = dupHashes,
                    expiredDocumentCount = expiredCount,
                    expiringSoonDocumentCount = expiringSoon,
                    ocrMismatchCount = ocrMismatches,
                    declaredOwnershipTotalPct = ubos.sumOf { it.ownershipPercent },
                    entityStructure = structure,
                    beneficialOwnersDeclaredCount = ubos.size,
                    watchlistFlag = watchlistFlag,
                    watchlistReason = watchlistReason,
                    offlinePendingDocumentCount = unsynced,
                    overriddenSignalCodes = overriddenSignals
                )
            ).also { eval ->
                if (kybCase != null) {
                    val nextStatus = if (eval.requiresHumanReview && kybCase.status == TrustVerificationStatus.PENDING_VERIFICATION.name) {
                        TrustVerificationStatus.REQUIRES_REVIEW.name
                    } else kybCase.status
                    dao.upsertKybCase(
                        kybCase.copy(
                            riskScore = eval.score,
                            riskLevel = eval.level.name,
                            status = nextStatus,
                            updatedEpochMs = now
                        )
                    )
                }
            }
        }

        val signalsArr = JSONArray().apply {
            evaluation.signals.forEach { sig ->
                put(
                    JSONObject().apply {
                        put("code", sig.code)
                        put("title", sig.title)
                        put("detail", sig.detail)
                        put("weight", sig.weight)
                        put("overridden", sig.isOverridden)
                        put("overrideReason", sig.overrideReason)
                    }
                )
            }
        }
        dao.upsertRiskAssessment(
            TrustRiskAssessmentEntity(
                id = "rsk-$caseId",
                businessId = businessId,
                caseId = caseId,
                caseType = caseType.name,
                riskScore = evaluation.score,
                riskLevel = evaluation.level.name,
                requiresHumanReview = evaluation.requiresHumanReview,
                signalsJson = signalsArr.toString(),
                summary = evaluation.summary,
                assessedByUid = actorUid,
                assessedEpochMs = now
            )
        )
        return evaluation
    }

    // ---- External / Registry Adapter Check ----
    suspend fun runProviderVerificationCheck(
        business: Business,
        member: BusinessMember?,
        caseId: String,
        caseType: TrustCaseType,
        providerKind: TrustProviderKind,
        isOfflineMode: Boolean
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_REVIEW_CASES)) {
            return TrustActionOutcome(false, "Permission denied: TRUST_REVIEW_CASES required.")
        }
        val cfgEntity = dao.getProviderIntegration(business.id, providerKind.name)
        val config = if (cfgEntity != null) {
            TrustProviderConfig(
                providerKind = providerKind,
                mode = TrustProviderMode.entries.firstOrNull { it.name == cfgEntity.mode } ?: TrustProviderMode.MANUAL_VERIFICATION,
                endpointUrl = cfgEntity.endpointUrl,
                credentialReference = cfgEntity.credentialReference,
                timeoutSeconds = cfgEntity.timeoutSeconds,
                maxRetries = cfgEntity.maxRetries,
                isEnabled = cfgEntity.isEnabled,
                circuitHealthy = cfgEntity.circuitHealthy,
                lastHealthStatus = cfgEntity.lastHealthStatus
            )
        } else {
            TrustProviderConfig(providerKind = providerKind)
        }

        val request = if (caseType == TrustCaseType.KYC) {
            val c = dao.getKycCase(business.id, caseId) ?: return TrustActionOutcome(false, "KYC case not found.")
            val p = dao.getIndividualProfile(business.id, c.individualProfileId)
            TrustProviderCheckRequest(
                businessId = business.id,
                caseId = caseId,
                caseType = TrustCaseType.KYC,
                subjectId = c.individualProfileId,
                fullName = p?.fullName ?: c.subjectDisplayName,
                documentNumber = p?.nationalIdMasked.orEmpty(),
                biometricConsentGranted = p?.consentBiometricGranted == true
            )
        } else {
            val c = dao.getKybCase(business.id, caseId) ?: return TrustActionOutcome(false, "KYB case not found.")
            val p = dao.getBusinessProfile(business.id, c.businessProfileId)
            TrustProviderCheckRequest(
                businessId = business.id,
                caseId = caseId,
                caseType = TrustCaseType.KYB,
                subjectId = c.businessProfileId,
                fullName = p?.legalName ?: c.businessDisplayName,
                registrationNumber = p?.registrationNumber.orEmpty(),
                tinNumber = p?.tinNumber.orEmpty()
            )
        }

        val adapter = TrustProviderAdapterRegistry.adapterFor(providerKind)
        var checkResult = adapter.executeCheck(config, request)

        if (checkResult.outcome == TrustProviderOutcome.LIVE_BACKEND_REQUIRED) {
            if (isOfflineMode) {
                return TrustActionOutcome(false, "Live backend check requires internet connectivity; queued for manual review.")
            }
            val remoteSummary = runCatching {
                val res = functions.getHttpsCallable("runTrustProviderCheck")
                    .call(
                        hashMapOf(
                            "businessId" to business.id,
                            "caseId" to caseId,
                            "caseType" to caseType.name,
                            "providerKind" to providerKind.name,
                            "idempotencyKey" to request.idempotencyKey
                        )
                    ).await()
                @Suppress("UNCHECKED_CAST")
                res.data as? Map<String, Any?>
            }.getOrNull()
            if (remoteSummary != null) {
                checkResult = checkResult.copy(
                    summary = (remoteSummary["summary"] as? String).orEmpty().ifBlank { checkResult.summary },
                    grantsOfficialVerification = remoteSummary["grantsOfficialVerification"] == true
                )
            }
        }

        val now = System.currentTimeMillis()
        dao.insertVerificationCheck(
            TrustVerificationCheckEntity(
                id = "chk-${UUID.randomUUID().toString().take(12)}",
                businessId = business.id,
                caseId = caseId,
                caseType = caseType.name,
                providerKind = providerKind.name,
                providerMode = checkResult.modeUsed.name,
                outcome = checkResult.outcome.name,
                referenceId = checkResult.referenceId,
                summary = checkResult.summary,
                grantsOfficialVerification = checkResult.grantsOfficialVerification,
                executedByUid = actorUid,
                idempotencyKey = request.idempotencyKey,
                executedEpochMs = now
            )
        )
        dao.appendAuditEvent(
            TrustAuditEventEntity(
                id = "aud-${UUID.randomUUID().toString().take(12)}",
                businessId = business.id,
                targetCaseId = caseId,
                entityType = "${caseType.name}_CHECK",
                action = "PROVIDER_CHECK_${providerKind.name}",
                actorUid = actorUid,
                actorName = member?.displayName.orEmpty(),
                newState = checkResult.outcome.name,
                detail = checkResult.summary,
                syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                createdEpochMs = now
            )
        )
        return TrustActionOutcome(true, checkResult.summary, caseId)
    }

    // ---- Manual Review Decision (Server-Authoritative + Maker-Checker) ----
    suspend fun reviewCaseDecision(
        business: Business,
        member: BusinessMember?,
        caseId: String,
        caseType: TrustCaseType,
        targetStatus: TrustVerificationStatus,
        reason: String,
        requireMakerChecker: Boolean,
        isOfflineMode: Boolean
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (actorUid.isBlank()) return TrustActionOutcome(false, "Authentication required.")
        val neededPerm = if (targetStatus == TrustVerificationStatus.VERIFIED || targetStatus == TrustVerificationStatus.REJECTED) {
            PosPermission.TRUST_APPROVE_CASES
        } else {
            PosPermission.TRUST_REVIEW_CASES
        }
        if (!RolePermissionMatrix.hasPermission(member, neededPerm)) {
            return TrustActionOutcome(false, "Permission denied: ${neededPerm.name} required.")
        }

        val currentStatus: TrustVerificationStatus
        val submittedByUid: String
        val syncState: TrustDraftSyncState
        if (caseType == TrustCaseType.KYC) {
            val c = dao.getKycCase(business.id, caseId) ?: return TrustActionOutcome(false, "KYC case not found.")
            currentStatus = TrustVerificationStatus.fromCode(c.status)
            submittedByUid = c.submittedByUid
            syncState = TrustDraftSyncState.entries.firstOrNull { it.name == c.syncState } ?: TrustDraftSyncState.LOCAL_ENCRYPTED_DRAFT
        } else {
            val c = dao.getKybCase(business.id, caseId) ?: return TrustActionOutcome(false, "KYB case not found.")
            currentStatus = TrustVerificationStatus.fromCode(c.status)
            submittedByUid = c.submittedByUid
            syncState = TrustDraftSyncState.entries.firstOrNull { it.name == c.syncState } ?: TrustDraftSyncState.LOCAL_ENCRYPTED_DRAFT
        }

        val policy = TrustVerificationPolicy(requireMakerChecker = requireMakerChecker)
        val decision = UniversalTrustStateMachine.validateTransition(
            current = currentStatus,
            target = targetStatus,
            actorUid = actorUid,
            submittedByUid = submittedByUid,
            syncState = if (isOfflineMode) TrustDraftSyncState.LOCAL_ENCRYPTED_DRAFT else syncState,
            verificationMethod = TrustVerificationMethod.MANUAL_REVIEW,
            reason = reason,
            policy = policy,
            hasConfirmedVerifiedSource = !isOfflineMode
        )
        if (decision is TrustTransitionDecision.Denied) {
            return TrustActionOutcome(false, decision.reason)
        }

        if (isOfflineMode && (targetStatus == TrustVerificationStatus.VERIFIED || targetStatus == TrustVerificationStatus.REJECTED)) {
            return TrustActionOutcome(
                false,
                "Final ${targetStatus.labelEn} decisions require online server authorization."
            )
        }

        val now = System.currentTimeMillis()
        if (!isOfflineMode) {
            val serverResult = runCatching {
                functions.getHttpsCallable("reviewTrustCase")
                    .call(
                        hashMapOf(
                            "businessId" to business.id,
                            "caseId" to caseId,
                            "caseType" to caseType.name,
                            "targetStatus" to targetStatus.name,
                            "reason" to reason.trim(),
                            "requireMakerChecker" to requireMakerChecker
                        )
                    ).await()
            }
            if (serverResult.isFailure) {
                val err = serverResult.exceptionOrNull()
                if (err is CancellationException) throw err
                return TrustActionOutcome(false, "Server rejected transition: ${err?.message ?: "Unknown error"}")
            }
        }

        if (caseType == TrustCaseType.KYC) {
            val c = dao.getKycCase(business.id, caseId)!!
            dao.upsertKycCase(
                c.copy(
                    status = targetStatus.name,
                    decidedByUid = actorUid,
                    decisionReason = reason.trim(),
                    syncState = if (!isOfflineMode) TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name else c.syncState,
                    serverAuthoritativeEpochMs = if (!isOfflineMode) now else c.serverAuthoritativeEpochMs,
                    updatedEpochMs = now
                )
            )
            dao.getIndividualProfile(business.id, c.individualProfileId)?.let { prof ->
                dao.upsertIndividualProfile(prof.copy(kycStatus = targetStatus.name, updatedEpochMs = now))
            }
        } else {
            val c = dao.getKybCase(business.id, caseId)!!
            dao.upsertKybCase(
                c.copy(
                    status = targetStatus.name,
                    decidedByUid = actorUid,
                    decisionReason = reason.trim(),
                    syncState = if (!isOfflineMode) TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name else c.syncState,
                    serverAuthoritativeEpochMs = if (!isOfflineMode) now else c.serverAuthoritativeEpochMs,
                    updatedEpochMs = now
                )
            )
            dao.getBusinessProfile(business.id, c.businessProfileId)?.let { prof ->
                dao.upsertBusinessProfile(prof.copy(kybStatus = targetStatus.name, updatedEpochMs = now))
            }
        }

        dao.appendAuditEvent(
            TrustAuditEventEntity(
                id = "aud-${UUID.randomUUID().toString().take(12)}",
                businessId = business.id,
                targetCaseId = caseId,
                entityType = "${caseType.name}_CASE",
                action = "STATUS_${targetStatus.name}",
                actorUid = actorUid,
                actorName = member?.displayName.orEmpty(),
                previousState = currentStatus.name,
                newState = targetStatus.name,
                detail = reason.trim().ifBlank { "Manual review update to ${targetStatus.name}" },
                syncState = if (!isOfflineMode) TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name else TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                createdEpochMs = now
            )
        )
        return TrustActionOutcome(true, "Case updated to ${targetStatus.labelEn}.", caseId)
    }

    // ---- PDPA 2022 Data Subject Requests & Expiry Sweep ----
    suspend fun submitDataSubjectRequest(
        businessId: String,
        member: BusinessMember?,
        caseId: String,
        subjectName: String,
        requestType: DataSubjectRequestType,
        detail: String
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_MANAGE_RISK) &&
            !RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_APPROVE_CASES)
        ) {
            return TrustActionOutcome(false, "Permission denied for PDPA Data Subject Request handling.")
        }
        val now = System.currentTimeMillis()
        val kycCase = dao.getKycCase(businessId, caseId)
        val isVerifiedAmlHold = kycCase?.status == TrustVerificationStatus.VERIFIED.name

        val finalStatus = when (requestType) {
            DataSubjectRequestType.ERASURE_ANONYMIZATION -> if (isVerifiedAmlHold) "RETAINED_AML_HOLD" else "COMPLETED"
            DataSubjectRequestType.CONSENT_WITHDRAWAL -> {
                if (kycCase != null) {
                    dao.getIndividualProfile(businessId, kycCase.individualProfileId)?.let { prof ->
                        dao.upsertIndividualProfile(prof.copy(consentBiometricGranted = false, updatedEpochMs = now))
                    }
                    dao.getIdentityDocsForCase(businessId, caseId)
                        .filter { it.documentType == TrustDocumentType.SELFIE_CONSENTED.name || it.documentType == TrustDocumentType.LIVENESS_FRAME.name }
                        .forEach { selfie ->
                            UniversalTrustVault.secureDeleteEncryptedFile(selfie.encryptedFilePath)
                            dao.upsertIdentityDocument(selfie.copy(isDeleted = true, encryptedFilePath = "", updatedEpochMs = now))
                        }
                }
                "COMPLETED"
            }
            else -> "COMPLETED"
        }

        dao.upsertComplianceEvent(
            TrustComplianceEventEntity(
                id = "dsr-${UUID.randomUUID().toString().take(12)}",
                businessId = businessId,
                caseId = caseId,
                eventType = "DSR_${requestType.name}",
                subjectName = subjectName.trim(),
                status = finalStatus,
                legalBasis = if (finalStatus == "RETAINED_AML_HOLD") {
                    TrustRetentionBasis.AML_STATUTORY_5YR.name
                } else {
                    TrustRetentionBasis.PDPA_CONSENT.name
                },
                detail = detail.trim().ifBlank { requestType.labelEn },
                actorUid = actorUid,
                createdEpochMs = now,
                updatedEpochMs = now
            )
        )
        dao.appendAuditEvent(
            TrustAuditEventEntity(
                id = "aud-${UUID.randomUUID().toString().take(12)}",
                businessId = businessId,
                targetCaseId = caseId,
                entityType = "COMPLIANCE_DSR",
                action = "DSR_${requestType.name}",
                actorUid = actorUid,
                actorName = member?.displayName.orEmpty(),
                newState = finalStatus,
                detail = detail.trim().ifBlank { requestType.labelEn },
                syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                createdEpochMs = now
            )
        )
        return TrustActionOutcome(
            success = true,
            message = if (finalStatus == "RETAINED_AML_HOLD") {
                "Erasure logged under statutory AML 5-year retention hold."
            } else {
                "PDPA request processed ($finalStatus)."
            },
            caseId = caseId
        )
    }

    suspend fun saveProviderConfig(
        businessId: String,
        member: BusinessMember?,
        config: TrustProviderConfig
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_MANAGE_SETTINGS)) {
            return TrustActionOutcome(false, "Permission denied: TRUST_MANAGE_SETTINGS required.")
        }
        val now = System.currentTimeMillis()
        dao.upsertProviderIntegration(
            TrustProviderIntegrationEntity(
                id = "${businessId}_${config.providerKind.name}",
                businessId = businessId,
                providerKind = config.providerKind.name,
                mode = config.mode.name,
                endpointUrl = config.endpointUrl.trim(),
                credentialReference = config.credentialReference.trim(),
                timeoutSeconds = config.timeoutSeconds.coerceIn(5, 60),
                maxRetries = config.maxRetries.coerceIn(0, 5),
                isEnabled = config.isEnabled,
                circuitHealthy = config.circuitHealthy,
                lastHealthStatus = config.lastHealthStatus,
                updatedByUid = actorUid,
                updatedEpochMs = now
            )
        )
        dao.appendAuditEvent(
            TrustAuditEventEntity(
                id = "aud-${UUID.randomUUID().toString().take(12)}",
                businessId = businessId,
                entityType = "PROVIDER_CONFIG",
                action = "UPDATE_${config.providerKind.name}",
                actorUid = actorUid,
                actorName = member?.displayName.orEmpty(),
                newState = config.mode.name,
                detail = "Mode=${config.mode.name}, enabled=${config.isEnabled}",
                syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                createdEpochMs = now
            )
        )
        return TrustActionOutcome(true, "${config.providerKind.displayName} settings updated.")
    }

    // ---- Sync Pending Local Encrypted Drafts & Files to Firebase ----
    suspend fun syncPendingTrustRecords(business: Business, actorUid: String): Int {
        if (actorUid.isBlank()) return 0
        var syncedCount = 0
        val bizRef = firestore.collection("businesses").document(business.id)
        val memberUids = (business.memberUids + business.ownerId).filter { it.isNotBlank() }.distinct()

        dao.getPendingSyncKycCases(business.id).forEach { kyc ->
            val syncOutcome = runCatching {
                val remoteRef = bizRef.collection("trust_kyc_cases").document(kyc.id)
                val remoteSnap = remoteRef.get().await()
                val remoteStatus = remoteSnap.getString("status").orEmpty()
                // Server-authoritative status precedence
                if (remoteSnap.exists() && remoteStatus in setOf("VERIFIED", "REJECTED", "EXPIRED") &&
                    remoteStatus != kyc.status
                ) {
                    dao.upsertKycCase(
                        kyc.copy(
                            status = remoteStatus,
                            decidedByUid = remoteSnap.getString("decidedByUid").orEmpty(),
                            decisionReason = remoteSnap.getString("decisionReason").orEmpty(),
                            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name,
                            serverAuthoritativeEpochMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    val payload = hashMapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to memberUids,
                        "individualProfileId" to kyc.individualProfileId,
                        "subjectDisplayName" to kyc.subjectDisplayName,
                        "subjectScope" to kyc.subjectScope,
                        "status" to if (kyc.status == "VERIFIED") "PENDING_VERIFICATION" else kyc.status,
                        "verificationMethod" to kyc.verificationMethod,
                        "riskScore" to kyc.riskScore,
                        "riskLevel" to kyc.riskLevel,
                        "submittedByUid" to kyc.submittedByUid,
                        "idempotencyKey" to kyc.idempotencyKey,
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "createdAt" to (remoteSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp())
                    )
                    remoteRef.set(payload, SetOptions.merge()).await()
                    dao.upsertKycCase(kyc.copy(syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name))
                }
                // Upload encrypted doc files privately if present locally
                dao.getIdentityDocsForCase(business.id, kyc.id).forEach { doc ->
                    if (doc.encryptedFilePath.isNotBlank() && doc.syncState != TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name) {
                        val encFile = File(doc.encryptedFilePath)
                        if (encFile.exists() && doc.storageObjectPath.isNotBlank()) {
                            runCatching {
                                storage.reference.child(doc.storageObjectPath)
                                    .putBytes(encFile.readBytes())
                                    .await()
                            }.onSuccess {
                                dao.upsertIdentityDocument(
                                    doc.copy(syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name)
                                )
                            }
                        }
                    }
                }
            }
            if (syncOutcome.isSuccess) syncedCount++ else {
                Log.w("UniversalTrustRepo", "KYC sync deferred for ${kyc.id}")
            }
        }

        dao.getPendingSyncKybCases(business.id).forEach { kyb ->
            val syncOutcome = runCatching {
                val remoteRef = bizRef.collection("trust_kyb_cases").document(kyb.id)
                val remoteSnap = remoteRef.get().await()
                val remoteStatus = remoteSnap.getString("status").orEmpty()
                if (remoteSnap.exists() && remoteStatus in setOf("VERIFIED", "REJECTED", "EXPIRED") &&
                    remoteStatus != kyb.status
                ) {
                    dao.upsertKybCase(
                        kyb.copy(
                            status = remoteStatus,
                            decidedByUid = remoteSnap.getString("decidedByUid").orEmpty(),
                            decisionReason = remoteSnap.getString("decisionReason").orEmpty(),
                            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name,
                            serverAuthoritativeEpochMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    val payload = hashMapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to memberUids,
                        "businessProfileId" to kyb.businessProfileId,
                        "businessDisplayName" to kyb.businessDisplayName,
                        "entityStructure" to kyb.entityStructure,
                        "status" to if (kyb.status == "VERIFIED") "PENDING_VERIFICATION" else kyb.status,
                        "verificationMethod" to kyb.verificationMethod,
                        "riskScore" to kyb.riskScore,
                        "riskLevel" to kyb.riskLevel,
                        "submittedByUid" to kyb.submittedByUid,
                        "idempotencyKey" to kyb.idempotencyKey,
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "createdAt" to (remoteSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp())
                    )
                    remoteRef.set(payload, SetOptions.merge()).await()
                    dao.upsertKybCase(kyb.copy(syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name))
                }
            }
            if (syncOutcome.isSuccess) syncedCount++
        }

        dao.getPendingSyncAuditEvents(business.id).forEach { aud ->
            runCatching {
                bizRef.collection("trust_audit_events").document(aud.id).set(
                    hashMapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to memberUids,
                        "targetCaseId" to aud.targetCaseId,
                        "entityType" to aud.entityType,
                        "action" to aud.action,
                        "actorUid" to aud.actorUid,
                        "actorName" to aud.actorName,
                        "previousState" to aud.previousState,
                        "newState" to aud.newState,
                        "detail" to aud.detail,
                        "createdAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
                dao.appendAuditEvent(aud.copy(syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name))
            }
        }
        return syncedCount
    }

    suspend fun runExpirySweep(
        businessId: String,
        member: BusinessMember?,
        warningDays: Int = 30
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        val now = System.currentTimeMillis()
        val warnWindow = now + warningDays.toLong().coerceAtLeast(1L) * 86_400_000L

        return withContext(Dispatchers.IO) {
            var countExpired = 0
            var countWarn = 0
            val kycAll = dao.getAllKycCases(businessId)
            val kybAll = dao.getAllKybCases(businessId)
            val idDocs = dao.getAllIdentityDocuments(businessId)
            val bizDocs = dao.getAllBusinessDocuments(businessId)

            idDocs.forEach { d ->
                if (d.expiryEpochMs > 0L && d.expiryEpochMs < now && d.status != TrustVerificationStatus.EXPIRED.name) {
                    dao.upsertIdentityDocument(d.copy(status = TrustVerificationStatus.EXPIRED.name, updatedEpochMs = now))
                    countExpired++
                } else if (d.expiryEpochMs in now..warnWindow) {
                    countWarn++
                }
            }
            bizDocs.forEach { d ->
                if (d.expiryEpochMs > 0L && d.expiryEpochMs < now && d.status != TrustVerificationStatus.EXPIRED.name) {
                    dao.upsertBusinessDocument(d.copy(status = TrustVerificationStatus.EXPIRED.name, updatedEpochMs = now))
                    countExpired++
                } else if (d.expiryEpochMs in now..warnWindow) {
                    countWarn++
                }
            }
            kycAll.forEach { c ->
                val docs = idDocs.filter { it.kycCaseId == c.id }
                val hasExpired = docs.any { it.expiryEpochMs > 0L && it.expiryEpochMs < now } ||
                    (c.expiryEpochMs > 0L && c.expiryEpochMs < now)
                if (hasExpired && c.status == TrustVerificationStatus.VERIFIED.name) {
                    dao.upsertKycCase(c.copy(status = TrustVerificationStatus.EXPIRED.name, updatedEpochMs = now))
                    countExpired++
                }
            }
            kybAll.forEach { c ->
                val docs = bizDocs.filter { it.kybCaseId == c.id }
                val hasExpired = docs.any { it.expiryEpochMs > 0L && it.expiryEpochMs < now } ||
                    (c.expiryEpochMs > 0L && c.expiryEpochMs < now)
                if (hasExpired && c.status == TrustVerificationStatus.VERIFIED.name) {
                    dao.upsertKybCase(c.copy(status = TrustVerificationStatus.EXPIRED.name, updatedEpochMs = now))
                    countExpired++
                }
            }
            if (countExpired > 0 || countWarn > 0) {
                dao.appendAuditEvent(
                    TrustAuditEventEntity(
                        id = "aud-${UUID.randomUUID().toString().take(12)}",
                        businessId = businessId,
                        entityType = "EXPIRY_MONITOR",
                        action = "EXPIRY_SWEEP",
                        actorUid = actorUid,
                        actorName = member?.displayName.orEmpty(),
                        newState = "EXPIRED=$countExpired,SOON=$countWarn",
                        detail = "Expiry scan flagged $countExpired expired and $countWarn expiring within ${warningDays}d.",
                        syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                        createdEpochMs = now
                    )
                )
            }
            TrustActionOutcome(true, "Expiry check complete: $countExpired expired, $countWarn expiring within $warningDays days.")
        }
    }

    suspend fun overrideRiskSignal(
        businessId: String,
        member: BusinessMember?,
        caseId: String,
        caseType: TrustCaseType,
        signalCode: String,
        overrideReason: String
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_MANAGE_RISK)) {
            return TrustActionOutcome(false, "Permission denied: TRUST_MANAGE_RISK required.")
        }
        if (overrideReason.trim().length < 6) {
            return TrustActionOutcome(false, "Override justification (at least 6 characters) is required.")
        }
        recomputeCaseRisk(
            businessId = businessId,
            caseId = caseId,
            caseType = caseType,
            actorUid = actorUid,
            overriddenSignals = mapOf(signalCode to overrideReason.trim())
        )
        dao.appendAuditEvent(
            TrustAuditEventEntity(
                id = "aud-${UUID.randomUUID().toString().take(12)}",
                businessId = businessId,
                targetCaseId = caseId,
                entityType = "${caseType.name}_RISK",
                action = "RISK_SIGNAL_OVERRIDE",
                actorUid = actorUid,
                actorName = member?.displayName.orEmpty(),
                newState = "OVERRIDDEN:$signalCode",
                detail = overrideReason.trim(),
                syncState = TrustDraftSyncState.QUEUED_FOR_SYNC.name,
                createdEpochMs = System.currentTimeMillis()
            )
        )
        return TrustActionOutcome(true, "Risk signal $signalCode overridden with human justification.", caseId)
    }

    suspend fun assignCaseReviewer(
        businessId: String,
        member: BusinessMember?,
        caseId: String,
        caseType: TrustCaseType,
        reviewerUid: String,
        reviewerName: String,
        priority: String,
        notes: String
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_REVIEW_CASES)) {
            return TrustActionOutcome(false, "Permission denied: TRUST_REVIEW_CASES required.")
        }
        val now = System.currentTimeMillis()
        dao.upsertReviewAssignment(
            TrustReviewAssignmentEntity(
                id = "rev-$caseId",
                businessId = businessId,
                caseId = caseId,
                caseType = caseType.name,
                assignedReviewerUid = reviewerUid.ifBlank { actorUid },
                assignedReviewerName = reviewerName.ifBlank { member?.displayName ?: "Compliance Officer" },
                assignedByUid = actorUid,
                status = "OPEN",
                priority = priority.ifBlank { "NORMAL" },
                notes = notes.trim(),
                createdEpochMs = now,
                updatedEpochMs = now
            )
        )
        return TrustActionOutcome(true, "Reviewer assignment updated.", caseId)
    }

    suspend fun saveRetentionPolicy(
        businessId: String,
        member: BusinessMember?,
        category: TrustDocumentCategory,
        retentionDays: Int,
        requireMakerChecker: Boolean,
        gateCustomerCreditAboveMinor: Long,
        expiryWarningDays: Int
    ): TrustActionOutcome {
        val actorUid = auth.currentUser?.uid.orEmpty()
        if (!RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_MANAGE_SETTINGS)) {
            return TrustActionOutcome(false, "Permission denied: TRUST_MANAGE_SETTINGS required.")
        }
        val now = System.currentTimeMillis()
        dao.upsertRetentionPolicy(
            TrustRetentionPolicyEntity(
                id = "${businessId}_${category.name}",
                businessId = businessId,
                documentCategory = category.name,
                legalBasis = if (category == TrustDocumentCategory.SELFIE_LIVENESS) {
                    TrustRetentionBasis.SELFIE_MINIMIZED.name
                } else {
                    TrustRetentionBasis.AML_STATUTORY_5YR.name
                },
                retentionDays = retentionDays.coerceIn(7, 3650),
                autoAnonymizeExpiredDrafts = category == TrustDocumentCategory.SELFIE_LIVENESS,
                requireMakerChecker = requireMakerChecker,
                gateCustomerCreditAboveMinor = gateCustomerCreditAboveMinor.coerceAtLeast(0L),
                expiryWarningDays = expiryWarningDays.coerceIn(7, 180),
                updatedByUid = actorUid,
                updatedEpochMs = now
            )
        )
        return TrustActionOutcome(true, "Trust retention & verification policy saved.")
    }

    /**
     * Explicit POS Safety Guarantee: standard POS cash/mobile/card checkout is NEVER blocked.
     */
    suspend fun isCreditSaleAllowedByTrust(
        businessId: String,
        customerId: String,
        isCreditSale: Boolean,
        saleTotalMinor: Long
    ): Boolean {
        if (!isCreditSale) return true
        return UniversalTrustStateMachine.canProceedWithPosCheckout(
            isCreditSale = true,
            saleTotalMinor = saleTotalMinor,
            customerTrustStatus = null,
            policy = TrustVerificationPolicy()
        )
    }

    private fun parseIsoDateEpoch(iso: String): Long {
        if (iso.isBlank()) return 0L
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            fmt.parse(iso.trim())?.time ?: 0L
        }.getOrDefault(0L)
    }
}
