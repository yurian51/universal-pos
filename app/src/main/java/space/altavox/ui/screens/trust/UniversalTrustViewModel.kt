package space.altavox.ui.screens.trust

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
import space.altavox.data.trust.UniversalTrustRepository
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.trust.DataSubjectRequestType
import space.altavox.domain.trust.LegalEntityStructure
import space.altavox.domain.trust.TrustCaseType
import space.altavox.domain.trust.TrustDocumentCategory
import space.altavox.domain.trust.TrustDocumentType
import space.altavox.domain.trust.TrustDraftSyncState
import space.altavox.domain.trust.TrustOcrExtractionResult
import space.altavox.domain.trust.TrustOwnerRole
import space.altavox.domain.trust.TrustProviderConfig
import space.altavox.domain.trust.TrustProviderKind
import space.altavox.domain.trust.TrustRiskLevel
import space.altavox.domain.trust.TrustSubjectScope
import space.altavox.domain.trust.TrustVerificationStatus
import space.altavox.nativebridge.services.UniversalTrustSyncWorker
import javax.inject.Inject

enum class TrustScreenSection(val labelEn: String, val labelSw: String) {
    DASHBOARD("Dashboard", "Dashibodi"),
    KYC_REGISTRATION("KYC Form", "Usajili KYC"),
    KYB_REGISTRATION("KYB Form", "Usajili KYB"),
    IDENTITY_DOCUMENTS("ID Docs", "Nyaraka KYC"),
    BUSINESS_OWNERSHIP("Ownership & UBO", "Umiliki & UBO"),
    DOCUMENT_CAPTURE("Capture & OCR", "Pakia & OCR"),
    VERIFICATION_STATUS("Status", "Hali"),
    MANUAL_REVIEW("Manual Review", "Ukaguzi"),
    RISK_ASSESSMENT("Risk Engine", "Hatari"),
    COMPLIANCE("Compliance", "Uzingatiaji"),
    AUDIT_HISTORY("Audit Log", "Kumbukumbu"),
    DOCUMENT_EXPIRY("Expiry Watch", "Muda wa Hati"),
    TRUST_SETTINGS("Settings", "Mipangilio")
}

data class UniversalTrustUiState(
    val businessId: String = "",
    val activeSection: TrustScreenSection = TrustScreenSection.DASHBOARD,
    val selectedCaseId: String = "",
    val selectedCaseType: TrustCaseType = TrustCaseType.KYC,
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val isErrorFeedback: Boolean = false,
    val latestOcrResult: TrustOcrExtractionResult? = null,
    val individualProfiles: List<TrustIndividualProfileEntity> = emptyList(),
    val businessProfiles: List<TrustBusinessProfileEntity> = emptyList(),
    val kycCases: List<TrustKycCaseEntity> = emptyList(),
    val kybCases: List<TrustKybCaseEntity> = emptyList(),
    val identityDocuments: List<TrustIdentityDocumentEntity> = emptyList(),
    val businessDocuments: List<TrustBusinessDocumentEntity> = emptyList(),
    val businessOwners: List<TrustBusinessOwnerEntity> = emptyList(),
    val beneficialOwners: List<TrustBeneficialOwnerEntity> = emptyList(),
    val directors: List<TrustDirectorEntity> = emptyList(),
    val authorizedRepresentatives: List<TrustAuthorizedRepresentativeEntity> = emptyList(),
    val verificationChecks: List<TrustVerificationCheckEntity> = emptyList(),
    val verificationEvidence: List<TrustVerificationEvidenceEntity> = emptyList(),
    val riskAssessments: List<TrustRiskAssessmentEntity> = emptyList(),
    val reviewAssignments: List<TrustReviewAssignmentEntity> = emptyList(),
    val complianceEvents: List<TrustComplianceEventEntity> = emptyList(),
    val auditEvents: List<TrustAuditEventEntity> = emptyList(),
    val providerIntegrations: List<TrustProviderIntegrationEntity> = emptyList(),
    val retentionPolicies: List<TrustRetentionPolicyEntity> = emptyList()
) {
    val totalCases: Int get() = kycCases.size + kybCases.size
    val verifiedCount: Int
        get() = kycCases.count { it.status == TrustVerificationStatus.VERIFIED.name } +
            kybCases.count { it.status == TrustVerificationStatus.VERIFIED.name }
    val pendingReviewCount: Int
        get() = kycCases.count {
            it.status in setOf(
                TrustVerificationStatus.PENDING_VERIFICATION.name,
                TrustVerificationStatus.UNDER_REVIEW.name,
                TrustVerificationStatus.REQUIRES_REVIEW.name,
                TrustVerificationStatus.DOCUMENT_UPLOADED.name,
                TrustVerificationStatus.OCR_PROCESSED.name
            )
        } + kybCases.count {
            it.status in setOf(
                TrustVerificationStatus.PENDING_VERIFICATION.name,
                TrustVerificationStatus.UNDER_REVIEW.name,
                TrustVerificationStatus.REQUIRES_REVIEW.name,
                TrustVerificationStatus.DOCUMENT_UPLOADED.name,
                TrustVerificationStatus.OCR_PROCESSED.name
            )
        }
    val highCriticalRiskCount: Int
        get() = riskAssessments.count {
            it.riskLevel == TrustRiskLevel.HIGH.name || it.riskLevel == TrustRiskLevel.CRITICAL.name
        }
    val unsyncedDraftCount: Int
        get() = kycCases.count { it.syncState != TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name } +
            kybCases.count { it.syncState != TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UniversalTrustViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: UniversalTrustRepository
) : ViewModel() {

    private val activeBusinessId = MutableStateFlow("")
    private val metaState = MutableStateFlow(MetaState())

    private data class MetaState(
        val activeSection: TrustScreenSection = TrustScreenSection.DASHBOARD,
        val selectedCaseId: String = "",
        val selectedCaseType: TrustCaseType = TrustCaseType.KYC,
        val isBusy: Boolean = false,
        val feedbackMessage: String? = null,
        val isErrorFeedback: Boolean = false,
        val latestOcrResult: TrustOcrExtractionResult? = null
    )

    private data class CoreRecords(
        val indProfiles: List<TrustIndividualProfileEntity> = emptyList(),
        val bizProfiles: List<TrustBusinessProfileEntity> = emptyList(),
        val kycCases: List<TrustKycCaseEntity> = emptyList(),
        val kybCases: List<TrustKybCaseEntity> = emptyList(),
        val idDocs: List<TrustIdentityDocumentEntity> = emptyList(),
        val bizDocs: List<TrustBusinessDocumentEntity> = emptyList()
    )

    private data class GovernanceRecords(
        val owners: List<TrustBusinessOwnerEntity> = emptyList(),
        val ubos: List<TrustBeneficialOwnerEntity> = emptyList(),
        val directors: List<TrustDirectorEntity> = emptyList(),
        val reps: List<TrustAuthorizedRepresentativeEntity> = emptyList(),
        val checks: List<TrustVerificationCheckEntity> = emptyList(),
        val evidence: List<TrustVerificationEvidenceEntity> = emptyList()
    )

    private data class ComplianceRecords(
        val risks: List<TrustRiskAssessmentEntity> = emptyList(),
        val reviews: List<TrustReviewAssignmentEntity> = emptyList(),
        val compliance: List<TrustComplianceEventEntity> = emptyList(),
        val audits: List<TrustAuditEventEntity> = emptyList(),
        val providers: List<TrustProviderIntegrationEntity> = emptyList(),
        val retentions: List<TrustRetentionPolicyEntity> = emptyList()
    )

    private fun <T> safeFlow(fallback: T, block: () -> Flow<T>): Flow<T> =
        block().catch { e ->
            if (e is CancellationException) throw e
            Log.w("UniversalTrustVM", "Trust stream error", e)
            emit(fallback)
        }

    val uiState: StateFlow<UniversalTrustUiState> = activeBusinessId.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(UniversalTrustUiState())
        } else {
            val coreFlow = combine(
                safeFlow(emptyList()) { repository.observeIndividualProfiles(bizId) },
                safeFlow(emptyList()) { repository.observeBusinessProfiles(bizId) },
                safeFlow(emptyList()) { repository.observeKycCases(bizId) },
                safeFlow(emptyList()) { repository.observeKybCases(bizId) },
                combine(
                    safeFlow(emptyList()) { repository.observeIdentityDocuments(bizId) },
                    safeFlow(emptyList()) { repository.observeBusinessDocuments(bizId) }
                ) { a, b -> a to b }
            ) { ind, biz, kyc, kyb, docs ->
                CoreRecords(ind, biz, kyc, kyb, docs.first, docs.second)
            }

            val govFlow = combine(
                safeFlow(emptyList()) { repository.observeBusinessOwners(bizId) },
                safeFlow(emptyList()) { repository.observeBeneficialOwners(bizId) },
                safeFlow(emptyList()) { repository.observeDirectors(bizId) },
                safeFlow(emptyList()) { repository.observeAuthorizedRepresentatives(bizId) },
                combine(
                    safeFlow(emptyList()) { repository.observeVerificationChecks(bizId) },
                    safeFlow(emptyList()) { repository.observeVerificationEvidence(bizId) }
                ) { a, b -> a to b }
            ) { owners, ubos, dirs, reps, ce ->
                GovernanceRecords(owners, ubos, dirs, reps, ce.first, ce.second)
            }

            val compFlow = combine(
                safeFlow(emptyList()) { repository.observeRiskAssessments(bizId) },
                safeFlow(emptyList()) { repository.observeReviewAssignments(bizId) },
                safeFlow(emptyList()) { repository.observeComplianceEvents(bizId) },
                safeFlow(emptyList()) { repository.observeAuditEvents(bizId) },
                combine(
                    safeFlow(emptyList()) { repository.observeProviderIntegrations(bizId) },
                    safeFlow(emptyList()) { repository.observeRetentionPolicies(bizId) }
                ) { a, b -> a to b }
            ) { risks, revs, comp, aud, pr ->
                ComplianceRecords(risks, revs, comp, aud, pr.first, pr.second)
            }

            combine(coreFlow, govFlow, compFlow, metaState) { core, gov, comp, meta ->
                UniversalTrustUiState(
                    businessId = bizId,
                    activeSection = meta.activeSection,
                    selectedCaseId = meta.selectedCaseId,
                    selectedCaseType = meta.selectedCaseType,
                    isBusy = meta.isBusy,
                    feedbackMessage = meta.feedbackMessage,
                    isErrorFeedback = meta.isErrorFeedback,
                    latestOcrResult = meta.latestOcrResult,
                    individualProfiles = core.indProfiles,
                    businessProfiles = core.bizProfiles,
                    kycCases = core.kycCases,
                    kybCases = core.kybCases,
                    identityDocuments = core.idDocs,
                    businessDocuments = core.bizDocs,
                    businessOwners = gov.owners,
                    beneficialOwners = gov.ubos,
                    directors = gov.directors,
                    authorizedRepresentatives = gov.reps,
                    verificationChecks = gov.checks,
                    verificationEvidence = gov.evidence,
                    riskAssessments = comp.risks,
                    reviewAssignments = comp.reviews,
                    complianceEvents = comp.compliance,
                    auditEvents = comp.audits,
                    providerIntegrations = comp.providers,
                    retentionPolicies = comp.retentions
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UniversalTrustUiState()
    )

    fun bindBusiness(businessId: String, actorUid: String) {
        if (businessId.isBlank()) return
        if (activeBusinessId.value != businessId) {
            activeBusinessId.value = businessId
            viewModelScope.launch {
                runCatching { repository.ensureDefaultsInitialized(businessId, actorUid) }
            }
        }
    }

    fun selectSection(section: TrustScreenSection) {
        metaState.update { it.copy(activeSection = section) }
    }

    fun selectCase(caseId: String, caseType: TrustCaseType, nextSection: TrustScreenSection? = null) {
        metaState.update {
            it.copy(
                selectedCaseId = caseId,
                selectedCaseType = caseType,
                activeSection = nextSection ?: it.activeSection
            )
        }
    }

    fun clearFeedback() {
        metaState.update { it.copy(feedbackMessage = null, isErrorFeedback = false) }
    }

    fun submitKyc(
        business: Business,
        member: BusinessMember?,
        fullName: String,
        dobIso: String,
        nationality: String,
        nationalIdRaw: String,
        phone: String,
        email: String,
        address: String,
        occupation: String,
        scope: TrustSubjectScope,
        consentPdpa: Boolean,
        consentBiometric: Boolean,
        submitForVerification: Boolean,
        isOfflineMode: Boolean
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.createOrUpdateKycCase(
                business = business,
                member = member,
                fullName = fullName,
                dateOfBirthIso = dobIso,
                nationality = nationality,
                nationalIdRaw = nationalIdRaw,
                phoneNumber = phone,
                email = email,
                residentialAddress = address,
                occupationOrRole = occupation,
                scope = scope,
                consentPdpaGranted = consentPdpa,
                consentBiometricGranted = consentBiometric,
                submitForVerification = submitForVerification,
                isOfflineMode = isOfflineMode
            )
            if (outcome.success) {
                UniversalTrustSyncWorker.enqueueOneTimeSync(appContext, business.id, business.ownerId)
            }
            metaState.update {
                it.copy(
                    isBusy = false,
                    selectedCaseId = if (outcome.success) outcome.caseId else it.selectedCaseId,
                    selectedCaseType = if (outcome.success) TrustCaseType.KYC else it.selectedCaseType,
                    feedbackMessage = outcome.message,
                    isErrorFeedback = !outcome.success
                )
            }
        }
    }

    fun submitKyb(
        business: Business,
        member: BusinessMember?,
        legalName: String,
        tradingName: String,
        entityStructure: LegalEntityStructure,
        registrationNumber: String,
        tinNumber: String,
        licenceNumber: String,
        authority: String,
        registeredAddress: String,
        operatingAddress: String,
        sector: String,
        incorporationDateIso: String,
        submitForVerification: Boolean,
        isOfflineMode: Boolean
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.createOrUpdateKybCase(
                business = business,
                member = member,
                legalName = legalName,
                tradingName = tradingName,
                entityStructure = entityStructure,
                registrationNumber = registrationNumber,
                tinNumber = tinNumber,
                businessLicenceNumber = licenceNumber,
                registrationAuthority = authority,
                registeredAddress = registeredAddress,
                operatingAddress = operatingAddress,
                industrySector = sector,
                incorporationDateIso = incorporationDateIso,
                submitForVerification = submitForVerification,
                isOfflineMode = isOfflineMode
            )
            if (outcome.success) {
                UniversalTrustSyncWorker.enqueueOneTimeSync(appContext, business.id, business.ownerId)
            }
            metaState.update {
                it.copy(
                    isBusy = false,
                    selectedCaseId = if (outcome.success) outcome.caseId else it.selectedCaseId,
                    selectedCaseType = if (outcome.success) TrustCaseType.KYB else it.selectedCaseType,
                    feedbackMessage = outcome.message,
                    isErrorFeedback = !outcome.success
                )
            }
        }
    }

    fun addOwnershipParty(
        businessId: String,
        member: BusinessMember?,
        businessProfileId: String,
        kybCaseId: String,
        ownerRole: TrustOwnerRole,
        fullName: String,
        nationality: String,
        nationalIdRaw: String,
        ownershipPercent: Double,
        isIndirect: Boolean,
        controlMechanism: String,
        titleOrDesignation: String,
        phoneOrMandate: String
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.addOwnershipParty(
                businessId = businessId,
                member = member,
                businessProfileId = businessProfileId,
                kybCaseId = kybCaseId,
                ownerRole = ownerRole,
                fullName = fullName,
                nationality = nationality,
                nationalIdRaw = nationalIdRaw,
                ownershipPercent = ownershipPercent,
                isIndirectOwnership = isIndirect,
                controlMechanism = controlMechanism,
                titleOrDesignation = titleOrDesignation,
                phoneOrMandate = phoneOrMandate
            )
            metaState.update {
                it.copy(isBusy = false, feedbackMessage = outcome.message, isErrorFeedback = !outcome.success)
            }
        }
    }

    fun attachDocument(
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
        biometricConsentConfirmed: Boolean,
        isOfflineMode: Boolean
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.attachEncryptedDocument(
                business = business,
                member = member,
                caseId = caseId,
                caseType = caseType,
                profileId = profileId,
                documentType = documentType,
                documentNumberRaw = documentNumberRaw,
                expiryDateIso = expiryDateIso,
                issuingAuthorityOrCountry = issuingAuthorityOrCountry,
                documentUri = documentUri,
                runOcr = runOcr,
                biometricConsentConfirmed = biometricConsentConfirmed
            )
            if (outcome.success && !isOfflineMode) {
                UniversalTrustSyncWorker.enqueueOneTimeSync(appContext, business.id, business.ownerId)
            }
            metaState.update {
                it.copy(
                    isBusy = false,
                    latestOcrResult = outcome.ocrResult ?: it.latestOcrResult,
                    feedbackMessage = outcome.message,
                    isErrorFeedback = !outcome.success
                )
            }
        }
    }

    fun runProviderCheck(
        business: Business,
        member: BusinessMember?,
        caseId: String,
        caseType: TrustCaseType,
        providerKind: TrustProviderKind,
        isOfflineMode: Boolean
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.runProviderVerificationCheck(
                business = business,
                member = member,
                caseId = caseId,
                caseType = caseType,
                providerKind = providerKind,
                isOfflineMode = isOfflineMode
            )
            metaState.update {
                it.copy(isBusy = false, feedbackMessage = outcome.message, isErrorFeedback = !outcome.success)
            }
        }
    }

    fun decideCase(
        business: Business,
        member: BusinessMember?,
        caseId: String,
        caseType: TrustCaseType,
        targetStatus: TrustVerificationStatus,
        reason: String,
        isOfflineMode: Boolean
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val requireMakerChecker = uiState.value.retentionPolicies.firstOrNull()?.requireMakerChecker ?: true
            val outcome = repository.reviewCaseDecision(
                business = business,
                member = member,
                caseId = caseId,
                caseType = caseType,
                targetStatus = targetStatus,
                reason = reason,
                requireMakerChecker = requireMakerChecker,
                isOfflineMode = isOfflineMode
            )
            metaState.update {
                it.copy(isBusy = false, feedbackMessage = outcome.message, isErrorFeedback = !outcome.success)
            }
        }
    }

    fun overrideRiskSignal(
        businessId: String,
        member: BusinessMember?,
        caseId: String,
        caseType: TrustCaseType,
        signalCode: String,
        reason: String
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.overrideRiskSignal(businessId, member, caseId, caseType, signalCode, reason)
            metaState.update {
                it.copy(isBusy = false, feedbackMessage = outcome.message, isErrorFeedback = !outcome.success)
            }
        }
    }

    fun submitDsr(
        businessId: String,
        member: BusinessMember?,
        caseId: String,
        subjectName: String,
        requestType: DataSubjectRequestType,
        detail: String
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.submitDataSubjectRequest(businessId, member, caseId, subjectName, requestType, detail)
            metaState.update {
                it.copy(isBusy = false, feedbackMessage = outcome.message, isErrorFeedback = !outcome.success)
            }
        }
    }

    fun runExpirySweep(businessId: String, member: BusinessMember?) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val warningDays = uiState.value.retentionPolicies.firstOrNull()?.expiryWarningDays ?: 30
            val outcome = repository.runExpirySweep(businessId, member, warningDays)
            metaState.update {
                it.copy(isBusy = false, feedbackMessage = outcome.message, isErrorFeedback = !outcome.success)
            }
        }
    }

    fun saveProviderConfig(businessId: String, member: BusinessMember?, config: TrustProviderConfig) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.saveProviderConfig(businessId, member, config)
            metaState.update {
                it.copy(isBusy = false, feedbackMessage = outcome.message, isErrorFeedback = !outcome.success)
            }
        }
    }

    fun saveRetentionPolicy(
        businessId: String,
        member: BusinessMember?,
        category: TrustDocumentCategory,
        retentionDays: Int,
        requireMakerChecker: Boolean,
        gateCreditAboveMinor: Long,
        expiryWarningDays: Int
    ) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val outcome = repository.saveRetentionPolicy(
                businessId = businessId,
                member = member,
                category = category,
                retentionDays = retentionDays,
                requireMakerChecker = requireMakerChecker,
                gateCustomerCreditAboveMinor = gateCreditAboveMinor,
                expiryWarningDays = expiryWarningDays
            )
            metaState.update {
                it.copy(isBusy = false, feedbackMessage = outcome.message, isErrorFeedback = !outcome.success)
            }
        }
    }

    fun syncNow(business: Business, actorUid: String) {
        viewModelScope.launch {
            metaState.update { it.copy(isBusy = true, feedbackMessage = null) }
            val count = repository.syncPendingTrustRecords(business, actorUid)
            metaState.update {
                it.copy(
                    isBusy = false,
                    feedbackMessage = "Sync complete: $count Trust case(s) reconciled with server.",
                    isErrorFeedback = false
                )
            }
        }
    }
}
