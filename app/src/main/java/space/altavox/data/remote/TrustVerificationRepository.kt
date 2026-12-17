package space.altavox.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await
import space.altavox.domain.identity.BusinessVerificationProfile
import space.altavox.domain.identity.BusinessVerificationRequirements
import space.altavox.domain.identity.IdentityVerificationPolicy
import space.altavox.domain.identity.IndividualIdentityProfile
import java.util.Locale

/**
 * Client boundary for Universal Trust.
 *
 * Submission and review decisions are handled by authenticated callable functions.
 * The Android client never writes KYC/KYB status fields directly to Firestore.
 */
class TrustVerificationRepository(
    private val functions: FirebaseFunctions,
    private val auth: FirebaseAuth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    private fun caseIdFrom(result: Any?): String {
        val data = result as? Map<*, *>
            ?: throw IllegalStateException("Verification service returned an invalid response.")
        return data["caseId"] as? String
            ?: throw IllegalStateException("Verification service did not return a case reference.")
    }

    suspend fun submitKycCase(profile: IndividualIdentityProfile): String {
        val uid = requireUid()
        require(profile.subjectId == uid) { "KYC can only be submitted by the verified subject." }
        require(profile.businessId.isNotBlank()) { "Business scope is required." }

        val issues = IdentityVerificationPolicy.validateKyc(
            profile = profile,
            todayEpochDay = java.time.LocalDate.now().toEpochDay()
        )
        require(issues.isEmpty()) {
            "KYC validation failed: ${issues.joinToString { it.code }}"
        }

        val payload = mapOf(
            "businessId" to profile.businessId,
            "subjectUid" to uid,
            "fullLegalName" to profile.fullLegalName.trim(),
            "dateOfBirthEpochDay" to requireNotNull(profile.dateOfBirthEpochDay),
            "nationalityCode" to profile.nationalityCode.trim().uppercase(Locale.ROOT),
            "phoneE164" to profile.phoneE164.trim(),
            "residentialAddress" to profile.residentialAddress.trim(),
            "documentRefs" to listOfNotNull(profile.document?.storagePath)
        )
        val result = functions.getHttpsCallable("submitTrustKycCase").call(payload).await()
        return caseIdFrom(result.data)
    }

    suspend fun submitKybCase(
        profile: BusinessVerificationProfile,
        requirements: BusinessVerificationRequirements = BusinessVerificationRequirements()
    ): String {
        requireUid()
        require(profile.businessId.isNotBlank()) { "Business scope is required." }

        val issues = IdentityVerificationPolicy.validateKyb(profile, requirements)
        require(issues.isEmpty()) {
            "KYB validation failed: ${issues.joinToString { it.code }}"
        }

        val payload = mapOf(
            "businessId" to profile.businessId,
            "legalName" to profile.legalName.trim(),
            "tradingName" to profile.tradingName.trim(),
            "entityType" to profile.entityType.name,
            "registrationNumber" to profile.registrationNumber.trim(),
            "taxIdentificationNumber" to profile.taxIdentificationNumber.trim(),
            "businessLicenceNumber" to profile.businessLicenceNumber.trim(),
            "countryCode" to profile.countryCode.trim().uppercase(Locale.ROOT),
            "registeredAddress" to profile.registeredAddress.trim(),
            "owners" to profile.owners.map { owner ->
                mapOf(
                    "ownerId" to owner.ownerId.trim(),
                    "fullLegalName" to owner.fullLegalName.trim(),
                    "ownershipBasisPoints" to owner.ownershipBasisPoints,
                    "isBeneficialOwner" to owner.isBeneficialOwner
                )
            },
            "ownershipDisclosureComplete" to profile.ownershipDisclosureComplete,
            "documentRefs" to profile.documentReferences
        )
        val result = functions.getHttpsCallable("submitTrustKybCase").call(payload).await()
        return caseIdFrom(result.data)
    }
    suspend fun resubmitKycCase(caseId: String, profile: IndividualIdentityProfile): String {
        val uid = requireUid()
        require(profile.subjectId == uid) { "KYC can only be resubmitted by the verified subject." }
        val issues = IdentityVerificationPolicy.validateKyc(
            profile = profile,
            todayEpochDay = java.time.LocalDate.now().toEpochDay()
        )
        require(issues.isEmpty()) {
            "KYC validation failed: ${issues.joinToString { it.code }}"
        }
        val payload = mapOf(
            "caseId" to caseId,
            "businessId" to profile.businessId,
            "subjectUid" to uid,
            "fullLegalName" to profile.fullLegalName.trim(),
            "dateOfBirthEpochDay" to requireNotNull(profile.dateOfBirthEpochDay),
            "nationalityCode" to profile.nationalityCode.trim().uppercase(Locale.ROOT),
            "phoneE164" to profile.phoneE164.trim(),
            "residentialAddress" to profile.residentialAddress.trim(),
            "documentRefs" to listOfNotNull(profile.document?.storagePath)
        )
        val result = functions.getHttpsCallable("resubmitTrustKycCase").call(payload).await()
        return caseIdFrom(result.data)
    }

    suspend fun resubmitKybCase(
        caseId: String,
        profile: BusinessVerificationProfile,
        requirements: BusinessVerificationRequirements = BusinessVerificationRequirements()
    ): String {
        requireUid()
        val issues = IdentityVerificationPolicy.validateKyb(profile, requirements)
        require(issues.isEmpty()) {
            "KYB validation failed: ${issues.joinToString { it.code }}"
        }
        val payload = mapOf(
            "caseId" to caseId,
            "businessId" to profile.businessId,
            "legalName" to profile.legalName.trim(),
            "tradingName" to profile.tradingName.trim(),
            "entityType" to profile.entityType.name,
            "registrationNumber" to profile.registrationNumber.trim(),
            "taxIdentificationNumber" to profile.taxIdentificationNumber.trim(),
            "businessLicenceNumber" to profile.businessLicenceNumber.trim(),
            "countryCode" to profile.countryCode.trim().uppercase(Locale.ROOT),
            "registeredAddress" to profile.registeredAddress.trim(),
            "owners" to profile.owners.map { owner ->
                mapOf(
                    "ownerId" to owner.ownerId.trim(),
                    "fullLegalName" to owner.fullLegalName.trim(),
                    "ownershipBasisPoints" to owner.ownershipBasisPoints,
                    "isBeneficialOwner" to owner.isBeneficialOwner
                )
            },
            "ownershipDisclosureComplete" to profile.ownershipDisclosureComplete,
            "documentRefs" to profile.documentReferences
        )
        val result = functions.getHttpsCallable("resubmitTrustKybCase").call(payload).await()
        return caseIdFrom(result.data)
    }

    suspend fun recordEvidence(
        businessId: String,
        caseId: String,
        caseType: String,
        evidenceType: String,
        outcome: String,
        summaryCode: String,
        externalReference: String = ""
    ): String {
        val payload = mapOf(
            "businessId" to businessId,
            "caseId" to caseId,
            "caseType" to caseType,
            "evidenceType" to evidenceType,
            "outcome" to outcome,
            "summaryCode" to summaryCode,
            "externalReference" to externalReference
        )
        val result = functions.getHttpsCallable("recordTrustVerificationEvidence").call(payload).await()
        val data = result.data as? Map<*, *>
            ?: throw IllegalStateException("Verification service returned an invalid evidence response.")
        return data["evidenceId"] as? String
            ?: throw IllegalStateException("Verification service did not return an evidence reference.")
    }

    suspend fun reviewCase(
        businessId: String,
        caseId: String,
        caseType: String,
        action: String,
        reasonCode: String = "",
        evidenceId: String = ""
    ): String {
        val payload = mapOf(
            "businessId" to businessId,
            "caseId" to caseId,
            "caseType" to caseType,
            "action" to action,
            "reasonCode" to reasonCode,
            "evidenceId" to evidenceId
        )
        val result = functions.getHttpsCallable("reviewTrustVerificationCase").call(payload).await()
        val data = result.data as? Map<*, *>
            ?: throw IllegalStateException("Verification service returned an invalid review response.")
        return data["status"] as? String
            ?: throw IllegalStateException("Verification service did not return a review status.")
    }

    suspend fun getDocumentAccess(
        businessId: String,
        caseId: String,
        caseType: String,
        documentPath: String
    ): String {
        val payload = mapOf(
            "businessId" to businessId,
            "caseId" to caseId,
            "caseType" to caseType,
            "documentPath" to documentPath
        )
        val result = functions.getHttpsCallable("getTrustDocumentAccess").call(payload).await()
        val data = result.data as? Map<*, *>
            ?: throw IllegalStateException("Verification service returned an invalid document response.")
        return data["signedUrl"] as? String
            ?: throw IllegalStateException("Verification service did not return a temporary document URL.")
    }

}
