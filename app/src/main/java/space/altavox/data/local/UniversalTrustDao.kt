package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface UniversalTrustDao {

    // ---- Individual Profiles & KYC Cases ----
    @Query(
        """
        SELECT * FROM trust_individual_profiles
        WHERE businessId = :businessId AND isDeleted = 0
        ORDER BY updatedEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeIndividualProfiles(businessId: String, limit: Int = 100): Flow<List<TrustIndividualProfileEntity>>

    @Query("SELECT * FROM trust_individual_profiles WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getIndividualProfile(businessId: String, id: String): TrustIndividualProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIndividualProfile(entity: TrustIndividualProfileEntity)

    @Query(
        """
        SELECT * FROM trust_kyc_cases
        WHERE businessId = :businessId
        ORDER BY updatedEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeKycCases(businessId: String, limit: Int = 100): Flow<List<TrustKycCaseEntity>>

    @Query("SELECT * FROM trust_kyc_cases WHERE id = :caseId AND businessId = :businessId LIMIT 1")
    suspend fun getKycCase(businessId: String, caseId: String): TrustKycCaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKycCase(entity: TrustKycCaseEntity)

    // ---- Business Profiles & KYB Cases ----
    @Query(
        """
        SELECT * FROM trust_business_profiles
        WHERE businessId = :businessId AND isDeleted = 0
        ORDER BY updatedEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeBusinessProfiles(businessId: String, limit: Int = 50): Flow<List<TrustBusinessProfileEntity>>

    @Query("SELECT * FROM trust_business_profiles WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getBusinessProfile(businessId: String, id: String): TrustBusinessProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBusinessProfile(entity: TrustBusinessProfileEntity)

    @Query(
        """
        SELECT * FROM trust_kyb_cases
        WHERE businessId = :businessId
        ORDER BY updatedEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeKybCases(businessId: String, limit: Int = 50): Flow<List<TrustKybCaseEntity>>

    @Query("SELECT * FROM trust_kyb_cases WHERE id = :caseId AND businessId = :businessId LIMIT 1")
    suspend fun getKybCase(businessId: String, caseId: String): TrustKybCaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKybCase(entity: TrustKybCaseEntity)

    // ---- Documents (Identity & Business) ----
    @Query(
        """
        SELECT * FROM trust_identity_documents
        WHERE businessId = :businessId AND isDeleted = 0
        ORDER BY updatedEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeIdentityDocuments(businessId: String, limit: Int = 150): Flow<List<TrustIdentityDocumentEntity>>

    @Query("SELECT * FROM trust_identity_documents WHERE businessId = :businessId AND kycCaseId = :caseId AND isDeleted = 0")
    suspend fun getIdentityDocsForCase(businessId: String, caseId: String): List<TrustIdentityDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIdentityDocument(entity: TrustIdentityDocumentEntity)

    @Query(
        """
        SELECT COUNT(*) FROM trust_identity_documents
        WHERE businessId = :businessId AND isDeleted = 0
          AND fileSha256 != '' AND fileSha256 = :sha256
          AND individualProfileId != :excludeProfileId
        """
    )
    suspend fun countDuplicateIdentityFileHash(
        businessId: String,
        sha256: String,
        excludeProfileId: String
    ): Int

    @Query(
        """
        SELECT COUNT(*) FROM trust_identity_documents
        WHERE businessId = :businessId AND isDeleted = 0
          AND documentNumberHash != '' AND documentNumberHash = :docNumberHash
          AND individualProfileId != :excludeProfileId
        """
    )
    suspend fun countDuplicateIdentityDocNumber(
        businessId: String,
        docNumberHash: String,
        excludeProfileId: String
    ): Int

    @Query(
        """
        SELECT * FROM trust_business_documents
        WHERE businessId = :businessId AND isDeleted = 0
        ORDER BY updatedEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeBusinessDocuments(businessId: String, limit: Int = 150): Flow<List<TrustBusinessDocumentEntity>>

    @Query("SELECT * FROM trust_business_documents WHERE businessId = :businessId AND kybCaseId = :caseId AND isDeleted = 0")
    suspend fun getBusinessDocsForCase(businessId: String, caseId: String): List<TrustBusinessDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBusinessDocument(entity: TrustBusinessDocumentEntity)

    @Query(
        """
        SELECT COUNT(*) FROM trust_business_documents
        WHERE businessId = :businessId AND isDeleted = 0
          AND fileSha256 != '' AND fileSha256 = :sha256
          AND businessProfileId != :excludeProfileId
        """
    )
    suspend fun countDuplicateBusinessFileHash(
        businessId: String,
        sha256: String,
        excludeProfileId: String
    ): Int

    // ---- Ownership / Governance ----
    @Query("SELECT * FROM trust_business_owners WHERE businessId = :businessId AND isDeleted = 0 ORDER BY ownershipPercent DESC")
    fun observeBusinessOwners(businessId: String): Flow<List<TrustBusinessOwnerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBusinessOwner(entity: TrustBusinessOwnerEntity)

    @Query("SELECT * FROM trust_beneficial_owners WHERE businessId = :businessId AND isDeleted = 0 ORDER BY ownershipPercent DESC")
    fun observeBeneficialOwners(businessId: String): Flow<List<TrustBeneficialOwnerEntity>>

    @Query("SELECT * FROM trust_beneficial_owners WHERE businessId = :businessId AND businessProfileId = :profileId AND isDeleted = 0")
    suspend fun getBeneficialOwnersForProfile(businessId: String, profileId: String): List<TrustBeneficialOwnerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBeneficialOwner(entity: TrustBeneficialOwnerEntity)

    @Query("SELECT * FROM trust_directors WHERE businessId = :businessId AND isDeleted = 0 ORDER BY updatedEpochMs DESC")
    fun observeDirectors(businessId: String): Flow<List<TrustDirectorEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDirector(entity: TrustDirectorEntity)

    @Query("SELECT * FROM trust_authorized_representatives WHERE businessId = :businessId AND isDeleted = 0 ORDER BY updatedEpochMs DESC")
    fun observeAuthorizedRepresentatives(businessId: String): Flow<List<TrustAuthorizedRepresentativeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuthorizedRepresentative(entity: TrustAuthorizedRepresentativeEntity)

    // ---- Checks, Evidence, Risk, Review Queue ----
    @Query("SELECT * FROM trust_verification_checks WHERE businessId = :businessId ORDER BY executedEpochMs DESC LIMIT :limit")
    fun observeVerificationChecks(businessId: String, limit: Int = 100): Flow<List<TrustVerificationCheckEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerificationCheck(entity: TrustVerificationCheckEntity)

    @Query("SELECT * FROM trust_verification_evidence WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit")
    fun observeVerificationEvidence(businessId: String, limit: Int = 120): Flow<List<TrustVerificationEvidenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerificationEvidence(entity: TrustVerificationEvidenceEntity)

    @Query("SELECT * FROM trust_risk_assessments WHERE businessId = :businessId ORDER BY assessedEpochMs DESC LIMIT :limit")
    fun observeRiskAssessments(businessId: String, limit: Int = 100): Flow<List<TrustRiskAssessmentEntity>>

    @Query("SELECT * FROM trust_risk_assessments WHERE businessId = :businessId AND caseId = :caseId ORDER BY assessedEpochMs DESC LIMIT 1")
    suspend fun getLatestRiskAssessment(businessId: String, caseId: String): TrustRiskAssessmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRiskAssessment(entity: TrustRiskAssessmentEntity)

    @Query("SELECT * FROM trust_review_assignments WHERE businessId = :businessId ORDER BY updatedEpochMs DESC LIMIT :limit")
    fun observeReviewAssignments(businessId: String, limit: Int = 80): Flow<List<TrustReviewAssignmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReviewAssignment(entity: TrustReviewAssignmentEntity)

    // ---- Compliance, Immutable Audit Trail, Providers, Retention ----
    @Query("SELECT * FROM trust_compliance_events WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit")
    fun observeComplianceEvents(businessId: String, limit: Int = 100): Flow<List<TrustComplianceEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertComplianceEvent(entity: TrustComplianceEventEntity)

    @Query("SELECT * FROM trust_audit_events WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit")
    fun observeAuditEvents(businessId: String, limit: Int = 150): Flow<List<TrustAuditEventEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun appendAuditEvent(entity: TrustAuditEventEntity)

    @Query("SELECT * FROM trust_provider_integrations WHERE businessId = :businessId ORDER BY providerKind ASC")
    fun observeProviderIntegrations(businessId: String): Flow<List<TrustProviderIntegrationEntity>>

    @Query("SELECT * FROM trust_provider_integrations WHERE businessId = :businessId AND providerKind = :kind LIMIT 1")
    suspend fun getProviderIntegration(businessId: String, kind: String): TrustProviderIntegrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProviderIntegration(entity: TrustProviderIntegrationEntity)

    @Query("SELECT * FROM trust_retention_policies WHERE businessId = :businessId ORDER BY documentCategory ASC")
    fun observeRetentionPolicies(businessId: String): Flow<List<TrustRetentionPolicyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRetentionPolicy(entity: TrustRetentionPolicyEntity)

    // ---- Sync Outbox Support ----
    @Query("SELECT * FROM trust_kyc_cases WHERE businessId = :businessId AND syncState != 'SYNCED_SERVER_CONFIRMED'")
    suspend fun getPendingSyncKycCases(businessId: String): List<TrustKycCaseEntity>

    @Query("SELECT * FROM trust_kyb_cases WHERE businessId = :businessId AND syncState != 'SYNCED_SERVER_CONFIRMED'")
    suspend fun getPendingSyncKybCases(businessId: String): List<TrustKybCaseEntity>

    @Query("SELECT * FROM trust_audit_events WHERE businessId = :businessId AND syncState != 'SYNCED_SERVER_CONFIRMED' LIMIT 100")
    suspend fun getPendingSyncAuditEvents(businessId: String): List<TrustAuditEventEntity>

    @Query("SELECT * FROM trust_kyc_cases WHERE businessId = :businessId")
    suspend fun getAllKycCases(businessId: String): List<TrustKycCaseEntity>

    @Query("SELECT * FROM trust_kyb_cases WHERE businessId = :businessId")
    suspend fun getAllKybCases(businessId: String): List<TrustKybCaseEntity>

    @Query("SELECT * FROM trust_identity_documents WHERE businessId = :businessId AND isDeleted = 0")
    suspend fun getAllIdentityDocuments(businessId: String): List<TrustIdentityDocumentEntity>

    @Query("SELECT * FROM trust_business_documents WHERE businessId = :businessId AND isDeleted = 0")
    suspend fun getAllBusinessDocuments(businessId: String): List<TrustBusinessDocumentEntity>

    @Transaction
    suspend fun saveKycCaseWithAudit(
        profile: TrustIndividualProfileEntity,
        kycCase: TrustKycCaseEntity,
        audit: TrustAuditEventEntity
    ) {
        upsertIndividualProfile(profile)
        upsertKycCase(kycCase)
        appendAuditEvent(audit)
    }

    @Transaction
    suspend fun saveKybCaseWithAudit(
        profile: TrustBusinessProfileEntity,
        kybCase: TrustKybCaseEntity,
        audit: TrustAuditEventEntity
    ) {
        upsertBusinessProfile(profile)
        upsertKybCase(kybCase)
        appendAuditEvent(audit)
    }
}
