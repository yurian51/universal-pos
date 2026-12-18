package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "trust_individual_profiles",
    indices = [
        Index(value = ["businessId", "updatedEpochMs"]),
        Index(value = ["businessId", "nationalIdMasked"]),
        Index(value = ["businessId", "linkedPartyId"])
    ]
)
data class TrustIndividualProfileEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val linkedSubjectScope: String = "BUSINESS_ONBOARDING",
    val linkedPartyId: String = "",
    val fullName: String,
    val dateOfBirthIso: String = "",
    val nationality: String = "TZ",
    val nationalIdMasked: String = "",
    val nationalIdEncryptedRef: String = "",
    val nationalIdHash: String = "",
    val phoneNumber: String = "",
    val email: String = "",
    val residentialAddress: String = "",
    val occupationOrRole: String = "",
    val consentPdpaGranted: Boolean = false,
    val consentBiometricGranted: Boolean = false,
    val consentTimestampEpochMs: Long = 0L,
    val kycStatus: String = "DOCUMENT_UPLOADED",
    val riskLevel: String = "LOW",
    val syncState: String = "LOCAL_ENCRYPTED_DRAFT",
    val submittedByUid: String = "",
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_business_profiles",
    indices = [
        Index(value = ["businessId", "updatedEpochMs"]),
        Index(value = ["businessId", "registrationNumber"]),
        Index(value = ["businessId", "tinNumber"])
    ]
)
data class TrustBusinessProfileEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val legalName: String,
    val tradingName: String = "",
    val entityStructure: String = "SOLE_PROPRIETORSHIP",
    val registrationNumber: String = "",
    val tinNumber: String = "",
    val businessLicenceNumber: String = "",
    val registrationAuthority: String = "BRELA",
    val countryCode: String = "TZ",
    val registeredAddress: String = "",
    val operatingAddress: String = "",
    val industrySector: String = "",
    val incorporationDateIso: String = "",
    val kybStatus: String = "DOCUMENT_UPLOADED",
    val riskLevel: String = "LOW",
    val syncState: String = "LOCAL_ENCRYPTED_DRAFT",
    val submittedByUid: String = "",
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_kyc_cases",
    indices = [
        Index(value = ["businessId", "status", "updatedEpochMs"]),
        Index(value = ["businessId", "individualProfileId"]),
        Index(value = ["businessId", "syncState"])
    ]
)
data class TrustKycCaseEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val individualProfileId: String,
    val subjectDisplayName: String,
    val subjectScope: String = "BUSINESS_ONBOARDING",
    val status: String = "DOCUMENT_UPLOADED",
    val verificationMethod: String = "MANUAL_REVIEW",
    val riskScore: Int = 0,
    val riskLevel: String = "LOW",
    val submittedByUid: String = "",
    val assignedReviewerUid: String = "",
    val decidedByUid: String = "",
    val decisionReason: String = "",
    val expiryEpochMs: Long = 0L,
    val syncState: String = "LOCAL_ENCRYPTED_DRAFT",
    val serverAuthoritativeEpochMs: Long = 0L,
    val idempotencyKey: String = "",
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_kyb_cases",
    indices = [
        Index(value = ["businessId", "status", "updatedEpochMs"]),
        Index(value = ["businessId", "businessProfileId"]),
        Index(value = ["businessId", "syncState"])
    ]
)
data class TrustKybCaseEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val businessProfileId: String,
    val businessDisplayName: String,
    val entityStructure: String = "SOLE_PROPRIETORSHIP",
    val status: String = "DOCUMENT_UPLOADED",
    val verificationMethod: String = "MANUAL_REVIEW",
    val riskScore: Int = 0,
    val riskLevel: String = "LOW",
    val submittedByUid: String = "",
    val assignedReviewerUid: String = "",
    val decidedByUid: String = "",
    val decisionReason: String = "",
    val expiryEpochMs: Long = 0L,
    val syncState: String = "LOCAL_ENCRYPTED_DRAFT",
    val serverAuthoritativeEpochMs: Long = 0L,
    val idempotencyKey: String = "",
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_identity_documents",
    indices = [
        Index(value = ["businessId", "kycCaseId"]),
        Index(value = ["businessId", "fileSha256"]),
        Index(value = ["businessId", "documentNumberHash"]),
        Index(value = ["businessId", "expiryEpochMs"])
    ]
)
data class TrustIdentityDocumentEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val kycCaseId: String,
    val individualProfileId: String,
    val documentType: String,
    val documentNumberMasked: String = "",
    val documentNumberHash: String = "",
    val issuingCountry: String = "TZ",
    val issuedDateIso: String = "",
    val expiryDateIso: String = "",
    val expiryEpochMs: Long = 0L,
    val encryptedFilePath: String = "",
    val storageObjectPath: String = "",
    val mimeType: String = "image/jpeg",
    val fileSizeBytes: Long = 0L,
    val fileSha256: String = "",
    val ocrPreviewJson: String = "{}",
    val ocrMismatchCount: Int = 0,
    val status: String = "DOCUMENT_UPLOADED",
    val syncState: String = "LOCAL_ENCRYPTED_DRAFT",
    val uploadedByUid: String = "",
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_business_documents",
    indices = [
        Index(value = ["businessId", "kybCaseId"]),
        Index(value = ["businessId", "fileSha256"]),
        Index(value = ["businessId", "documentNumberHash"]),
        Index(value = ["businessId", "expiryEpochMs"])
    ]
)
data class TrustBusinessDocumentEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val kybCaseId: String,
    val businessProfileId: String,
    val documentType: String,
    val documentNumberMasked: String = "",
    val documentNumberHash: String = "",
    val issuingAuthority: String = "BRELA",
    val issuedDateIso: String = "",
    val expiryDateIso: String = "",
    val expiryEpochMs: Long = 0L,
    val encryptedFilePath: String = "",
    val storageObjectPath: String = "",
    val mimeType: String = "application/pdf",
    val fileSizeBytes: Long = 0L,
    val fileSha256: String = "",
    val ocrPreviewJson: String = "{}",
    val ocrMismatchCount: Int = 0,
    val status: String = "DOCUMENT_UPLOADED",
    val syncState: String = "LOCAL_ENCRYPTED_DRAFT",
    val uploadedByUid: String = "",
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_business_owners",
    indices = [Index(value = ["businessId", "businessProfileId"])]
)
data class TrustBusinessOwnerEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val businessProfileId: String,
    val fullName: String,
    val nationality: String = "TZ",
    val nationalIdMasked: String = "",
    val ownershipPercent: Double = 0.0,
    val role: String = "PROPRIETOR",
    val kycCaseId: String = "",
    val verificationStatus: String = "PENDING_VERIFICATION",
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_beneficial_owners",
    indices = [Index(value = ["businessId", "businessProfileId"])]
)
data class TrustBeneficialOwnerEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val businessProfileId: String,
    val fullName: String,
    val ownershipPercent: Double = 0.0,
    val isIndirectOwnership: Boolean = false,
    val controlMechanism: String = "Direct Shareholding",
    val nationality: String = "TZ",
    val idDocumentMasked: String = "",
    val linkedKycCaseId: String = "",
    val verificationStatus: String = "PENDING_VERIFICATION",
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_directors",
    indices = [Index(value = ["businessId", "businessProfileId"])]
)
data class TrustDirectorEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val businessProfileId: String,
    val fullName: String,
    val title: String = "Director",
    val nationality: String = "TZ",
    val idDocumentMasked: String = "",
    val appointedDateIso: String = "",
    val linkedKycCaseId: String = "",
    val verificationStatus: String = "PENDING_VERIFICATION",
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_authorized_representatives",
    indices = [Index(value = ["businessId", "businessProfileId"])]
)
data class TrustAuthorizedRepresentativeEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val businessProfileId: String,
    val fullName: String,
    val designation: String = "Authorized Signatory",
    val phoneNumber: String = "",
    val email: String = "",
    val mandateReference: String = "",
    val linkedKycCaseId: String = "",
    val verificationStatus: String = "PENDING_VERIFICATION",
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_verification_checks",
    indices = [Index(value = ["businessId", "caseId", "executedEpochMs"])]
)
data class TrustVerificationCheckEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val caseId: String,
    val caseType: String,
    val providerKind: String,
    val providerMode: String,
    val outcome: String,
    val referenceId: String = "",
    val summary: String = "",
    val grantsOfficialVerification: Boolean = false,
    val executedByUid: String = "",
    val idempotencyKey: String = "",
    val executedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_verification_evidence",
    indices = [Index(value = ["businessId", "caseId", "createdEpochMs"])]
)
data class TrustVerificationEvidenceEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val caseId: String,
    val caseType: String,
    val evidenceKind: String, // OCR_EXTRACTION, DOCUMENT_HASH, PROVIDER_RESPONSE, MANUAL_NOTE, CONSENT_RECEIPT
    val summary: String,
    val payloadJson: String = "{}",
    val createdByUid: String = "",
    val createdEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_risk_assessments",
    indices = [Index(value = ["businessId", "caseId", "assessedEpochMs"])]
)
data class TrustRiskAssessmentEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val caseId: String,
    val caseType: String,
    val riskScore: Int = 0,
    val riskLevel: String = "LOW",
    val requiresHumanReview: Boolean = false,
    val signalsJson: String = "[]",
    val summary: String = "",
    val assessedByUid: String = "",
    val overrideNote: String = "",
    val assessedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_review_assignments",
    indices = [Index(value = ["businessId", "caseId", "status"])]
)
data class TrustReviewAssignmentEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val caseId: String,
    val caseType: String,
    val assignedReviewerUid: String,
    val assignedReviewerName: String = "",
    val assignedByUid: String = "",
    val status: String = "OPEN", // OPEN, COMPLETED, REASSIGNED
    val priority: String = "NORMAL",
    val notes: String = "",
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_compliance_events",
    indices = [Index(value = ["businessId", "eventType", "createdEpochMs"])]
)
data class TrustComplianceEventEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val caseId: String = "",
    val eventType: String, // DSR_ACCESS, DSR_RECTIFY, DSR_ERASURE, AML_ESCALATION, POLICY_UPDATE, CONSENT_CAPTURED
    val subjectName: String = "",
    val status: String = "OPEN", // OPEN, COMPLETED, RETAINED_AML_HOLD
    val legalBasis: String = "PDPA_CONSENT",
    val detail: String = "",
    val actorUid: String = "",
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_audit_events",
    indices = [
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "targetCaseId"])
    ]
)
data class TrustAuditEventEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val targetCaseId: String = "",
    val entityType: String,
    val action: String,
    val actorUid: String,
    val actorName: String = "",
    val previousState: String = "",
    val newState: String = "",
    val detail: String = "",
    val syncState: String = "LOCAL_ENCRYPTED_DRAFT",
    val createdEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_provider_integrations",
    indices = [Index(value = ["businessId", "providerKind"], unique = true)]
)
data class TrustProviderIntegrationEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val providerKind: String,
    val mode: String = "MANUAL_VERIFICATION",
    val endpointUrl: String = "",
    val credentialReference: String = "",
    val timeoutSeconds: Int = 15,
    val maxRetries: Int = 2,
    val isEnabled: Boolean = true,
    val circuitHealthy: Boolean = true,
    val lastHealthStatus: String = "Manual review ready",
    val updatedByUid: String = "",
    val updatedEpochMs: Long = 0L
)

@Entity(
    tableName = "trust_retention_policies",
    indices = [Index(value = ["businessId", "documentCategory"], unique = true)]
)
data class TrustRetentionPolicyEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val documentCategory: String, // IDENTITY, BUSINESS, SELFIE_LIVENESS, AUDIT_TRAIL
    val legalBasis: String = "AML_STATUTORY_5YR",
    val retentionDays: Int = 1825,
    val autoAnonymizeExpiredDrafts: Boolean = false,
    val requireMakerChecker: Boolean = true,
    val gateCustomerCreditAboveMinor: Long = 0L,
    val expiryWarningDays: Int = 30,
    val updatedByUid: String = "",
    val updatedEpochMs: Long = 0L
)
