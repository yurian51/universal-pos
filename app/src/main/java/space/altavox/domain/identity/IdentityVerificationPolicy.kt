package space.altavox.domain.identity

import java.util.Locale

/**
 * Pure domain contracts for Universal Trust.
 *
 * These models deliberately contain document references and verification metadata only.
 * Binary identity documents and biometric templates must remain in the secure document
 * storage/provider boundary, never in these domain objects or ordinary POS records.
 */
enum class VerificationStatus {
    DRAFT,
    SUBMITTED,
    UNDER_REVIEW,
    REQUIRES_INFORMATION,
    VERIFIED,
    REJECTED,
    EXPIRED
}

enum class VerificationActor {
    SUBJECT,
    BUSINESS_ADMIN,
    VERIFICATION_AGENT,
    COMPLIANCE_OFFICER,
    SYSTEM
}

enum class IdentityDocumentType {
    NATIONAL_ID,
    PASSPORT,
    DRIVING_LICENCE,
    OTHER_GOVERNMENT_ID
}

enum class BusinessEntityType {
    SOLE_PROPRIETORSHIP,
    PARTNERSHIP,
    LIMITED_COMPANY,
    OTHER
}

data class IdentityDocumentReference(
    val documentId: String,
    val type: IdentityDocumentType,
    /** Private object-storage key, never a public or signed download URL. */
    val storagePath: String,
    val contentType: String,
    val sha256Hex: String,
    val uploadedByUid: String,
    val expiresAtEpochDay: Long?
)

data class IndividualIdentityProfile(
    val subjectId: String,
    val businessId: String,
    val fullLegalName: String,
    val dateOfBirthEpochDay: Long?,
    val nationalityCode: String,
    val phoneE164: String,
    val residentialAddress: String,
    val document: IdentityDocumentReference?
)

data class BusinessOwnerRecord(
    val ownerId: String,
    val fullLegalName: String,
    /** Ownership in basis points: 10,000 = 100%. */
    val ownershipBasisPoints: Int,
    val isBeneficialOwner: Boolean
)

data class BusinessVerificationProfile(
    val businessId: String,
    val legalName: String,
    val tradingName: String,
    val entityType: BusinessEntityType,
    val registrationNumber: String,
    val taxIdentificationNumber: String,
    val businessLicenceNumber: String,
    val countryCode: String,
    val registeredAddress: String,
    val owners: List<BusinessOwnerRecord>,
    val ownershipDisclosureComplete: Boolean,
    val documentReferences: List<String> = emptyList()
)

data class BusinessVerificationRequirements(
    val requireTaxIdentificationNumber: Boolean = false,
    val requireBusinessLicence: Boolean = false,
    val requireRegistrationNumberForSoleProprietors: Boolean = false
)

data class VerificationValidationIssue(
    val code: String,
    val field: String
)

object IdentityVerificationPolicy {
    private val e164Phone = Regex("^\\+[1-9][0-9]{7,14}$")
    private val isoCountryCode = Regex("^[A-Z]{2}$")
    private val sha256 = Regex("^[a-fA-F0-9]{64}$")
    private val allowedDocumentContentTypes = setOf("image/jpeg", "image/png", "application/pdf")

    fun validateKyc(
        profile: IndividualIdentityProfile,
        todayEpochDay: Long
    ): List<VerificationValidationIssue> = buildList {
        if (profile.subjectId.isBlank()) add(issue("SUBJECT_REQUIRED", "subjectId"))
        if (profile.businessId.isBlank()) add(issue("BUSINESS_REQUIRED", "businessId"))
        if (profile.fullLegalName.trim().length !in 2..160) {
            add(issue("LEGAL_NAME_REQUIRED", "fullLegalName"))
        }
        val birthDate = profile.dateOfBirthEpochDay
        if (birthDate == null || birthDate > todayEpochDay) {
            add(issue("DATE_OF_BIRTH_REQUIRED", "dateOfBirthEpochDay"))
        }
        if (!isoCountryCode.matches(profile.nationalityCode.trim().uppercase(Locale.ROOT))) {
            add(issue("NATIONALITY_REQUIRED", "nationalityCode"))
        }
        if (!e164Phone.matches(profile.phoneE164.trim())) {
            add(issue("PHONE_INVALID", "phoneE164"))
        }
        if (profile.residentialAddress.trim().length !in 4..300) {
            add(issue("ADDRESS_REQUIRED", "residentialAddress"))
        }

        val document = profile.document
        if (document == null) {
            add(issue("DOCUMENT_REQUIRED", "document"))
        } else {
            if (document.documentId.isBlank()) add(issue("DOCUMENT_ID_REQUIRED", "document.documentId"))
            val expectedPrefix = "users/${profile.subjectId}/businesses/${profile.businessId}/trust/kyc/${profile.subjectId}/"
            val safePath = document.storagePath.startsWith(expectedPrefix) &&
                !document.storagePath.contains("..") &&
                !document.storagePath.contains("://")
            if (!safePath) add(issue("DOCUMENT_PATH_OUT_OF_SCOPE", "document.storagePath"))
            if (document.contentType !in allowedDocumentContentTypes) {
                add(issue("DOCUMENT_CONTENT_TYPE_UNSUPPORTED", "document.contentType"))
            }
            if (!sha256.matches(document.sha256Hex)) {
                add(issue("DOCUMENT_CHECKSUM_INVALID", "document.sha256Hex"))
            }
            if (document.uploadedByUid != profile.subjectId) {
                add(issue("DOCUMENT_UPLOADER_MISMATCH", "document.uploadedByUid"))
            }
            if (document.expiresAtEpochDay != null && document.expiresAtEpochDay <= todayEpochDay) {
                add(issue("DOCUMENT_EXPIRED", "document.expiresAtEpochDay"))
            }
        }
    }

    fun validateKyb(
        profile: BusinessVerificationProfile,
        requirements: BusinessVerificationRequirements = BusinessVerificationRequirements()
    ): List<VerificationValidationIssue> = buildList {
        if (profile.businessId.isBlank()) add(issue("BUSINESS_REQUIRED", "businessId"))
        if (profile.legalName.trim().length !in 2..180) add(issue("BUSINESS_LEGAL_NAME_REQUIRED", "legalName"))
        if (profile.tradingName.length > 180) add(issue("TRADING_NAME_TOO_LONG", "tradingName"))
        if (!isoCountryCode.matches(profile.countryCode.trim().uppercase(Locale.ROOT))) {
            add(issue("BUSINESS_COUNTRY_INVALID", "countryCode"))
        }
        if (profile.registeredAddress.trim().length !in 4..300) {
            add(issue("BUSINESS_ADDRESS_REQUIRED", "registeredAddress"))
        }

        val registrationRequired = when (profile.entityType) {
            BusinessEntityType.LIMITED_COMPANY,
            BusinessEntityType.PARTNERSHIP,
            BusinessEntityType.OTHER -> true
            BusinessEntityType.SOLE_PROPRIETORSHIP ->
                requirements.requireRegistrationNumberForSoleProprietors
        }
        if (registrationRequired && profile.registrationNumber.isBlank()) {
            add(issue("REGISTRATION_NUMBER_REQUIRED", "registrationNumber"))
        }
        if (requirements.requireTaxIdentificationNumber && profile.taxIdentificationNumber.isBlank()) {
            add(issue("TIN_REQUIRED", "taxIdentificationNumber"))
        }
        if (requirements.requireBusinessLicence && profile.businessLicenceNumber.isBlank()) {
            add(issue("BUSINESS_LICENCE_REQUIRED", "businessLicenceNumber"))
        }

        val ownerIds = profile.owners.map { it.ownerId.trim() }
        if (ownerIds.any { it.isBlank() }) add(issue("OWNER_ID_REQUIRED", "owners"))
        if (ownerIds.filter { it.isNotBlank() }.distinct().size != ownerIds.count { it.isNotBlank() }) {
            add(issue("DUPLICATE_OWNER", "owners"))
        }
        if (profile.owners.isEmpty()) add(issue("OWNER_DISCLOSURE_REQUIRED", "owners"))
        if (profile.owners.any { it.fullLegalName.trim().length !in 2..160 }) {
            add(issue("OWNER_NAME_REQUIRED", "owners"))
        }
        if (profile.owners.any { it.ownershipBasisPoints !in 0..10_000 }) {
            add(issue("OWNER_PERCENTAGE_INVALID", "owners"))
        }

        val totalOwnership = profile.owners.sumOf { it.ownershipBasisPoints.toLong() }
        if (totalOwnership > 10_000L) {
            add(issue("OWNERSHIP_EXCEEDS_100_PERCENT", "owners"))
        }
        if (profile.owners.none { it.isBeneficialOwner }) {
            add(issue("BENEFICIAL_OWNER_REQUIRED", "owners"))
        }
        if (profile.documentReferences.isEmpty()) {
            add(issue("BUSINESS_DOCUMENT_REQUIRED", "documentReferences"))
        }
        val expectedDocumentPrefix = "users/"
        if (profile.documentReferences.any { path ->
                !path.startsWith(expectedDocumentPrefix) ||
                    !path.contains("/businesses/${profile.businessId}/trust/kyb/") ||
                    path.contains("..") ||
                    path.contains("://")
            }
        ) {
            add(issue("BUSINESS_DOCUMENT_PATH_OUT_OF_SCOPE", "documentReferences"))
        }
        if (profile.ownershipDisclosureComplete && totalOwnership != 10_000L) {
            add(issue("OWNERSHIP_DISCLOSURE_INCOMPLETE", "ownershipDisclosureComplete"))
        }
    }

    /**
     * Client-side policy helper only. The authoritative transition must also be enforced
     * by a trusted backend/Firestore rules boundary; UI checks are not authorization.
     */
    fun canTransition(
        from: VerificationStatus,
        to: VerificationStatus,
        actor: VerificationActor,
        hasEvidence: Boolean
    ): Boolean = when (from to to) {
        VerificationStatus.DRAFT to VerificationStatus.SUBMITTED ->
            actor == VerificationActor.SUBJECT || actor == VerificationActor.BUSINESS_ADMIN

        VerificationStatus.SUBMITTED to VerificationStatus.UNDER_REVIEW ->
            actor == VerificationActor.VERIFICATION_AGENT || actor == VerificationActor.COMPLIANCE_OFFICER

        VerificationStatus.UNDER_REVIEW to VerificationStatus.REQUIRES_INFORMATION ->
            actor == VerificationActor.VERIFICATION_AGENT || actor == VerificationActor.COMPLIANCE_OFFICER

        VerificationStatus.UNDER_REVIEW to VerificationStatus.VERIFIED,
        VerificationStatus.UNDER_REVIEW to VerificationStatus.REJECTED ->
            actor == VerificationActor.COMPLIANCE_OFFICER && hasEvidence

        VerificationStatus.REQUIRES_INFORMATION to VerificationStatus.SUBMITTED ->
            actor == VerificationActor.SUBJECT || actor == VerificationActor.BUSINESS_ADMIN

        VerificationStatus.VERIFIED to VerificationStatus.EXPIRED ->
            actor == VerificationActor.SYSTEM

        VerificationStatus.EXPIRED to VerificationStatus.SUBMITTED ->
            actor == VerificationActor.SUBJECT || actor == VerificationActor.BUSINESS_ADMIN

        else -> false
    }

    private fun issue(code: String, field: String) = VerificationValidationIssue(code, field)
}
