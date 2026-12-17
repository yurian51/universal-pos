package space.altavox.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import space.altavox.domain.identity.BusinessVerificationProfile
import space.altavox.domain.identity.BusinessVerificationRequirements
import space.altavox.domain.identity.IdentityVerificationPolicy
import space.altavox.domain.identity.IndividualIdentityProfile
import java.util.Locale
import java.util.UUID

/**
 * Tenant-scoped submission boundary for Universal Trust.
 *
 * This repository intentionally exposes submission only. Verification decisions, risk
 * outcomes and reviewer evidence must be written by trusted server code, never by a client.
 * Raw document bytes are not stored in Firestore; only validated private object paths are
 * referenced here.
 */
class TrustVerificationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    private suspend fun requireBusinessOwnerId(businessId: String): String {
        require(businessId.isNotBlank()) { "Business scope is required." }
        val snapshot = db.collection("businesses").document(businessId).get().await()
        require(snapshot.exists()) { "Business workspace was not found." }
        return snapshot.getString("ownerId")
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Business owner scope is missing.")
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

        val ownerId = requireBusinessOwnerId(profile.businessId)
        val caseId = "kyc_${UUID.randomUUID()}"
        val payload = mapOf(
            "businessId" to profile.businessId,
            "ownerId" to ownerId,
            "subjectUid" to uid,
            "status" to "SUBMITTED",
            "fullLegalName" to profile.fullLegalName.trim(),
            "dateOfBirthEpochDay" to requireNotNull(profile.dateOfBirthEpochDay),
            "nationalityCode" to profile.nationalityCode.trim().uppercase(Locale.ROOT),
            "phoneE164" to profile.phoneE164.trim(),
            "residentialAddress" to profile.residentialAddress.trim(),
            "documentRefs" to listOfNotNull(profile.document?.storagePath),
            "submittedByUid" to uid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        db.collection("businesses")
            .document(profile.businessId)
            .collection("trust_kyc_cases")
            .document(caseId)
            .set(payload)
            .await()

        return caseId
    }

    suspend fun submitKybCase(
        profile: BusinessVerificationProfile,
        requirements: BusinessVerificationRequirements = BusinessVerificationRequirements()
    ): String {
        val uid = requireUid()
        require(profile.businessId.isNotBlank()) { "Business scope is required." }

        val issues = IdentityVerificationPolicy.validateKyb(profile, requirements)
        require(issues.isEmpty()) {
            "KYB validation failed: ${issues.joinToString { it.code }}"
        }

        val ownerId = requireBusinessOwnerId(profile.businessId)
        require(uid == ownerId) { "Only the business owner may submit KYB verification." }

        val caseId = "kyb_${UUID.randomUUID()}"
        val payload = mapOf(
            "businessId" to profile.businessId,
            "ownerId" to ownerId,
            "status" to "SUBMITTED",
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
            "documentRefs" to profile.documentReferences,
            "submittedByUid" to uid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        db.collection("businesses")
            .document(profile.businessId)
            .collection("trust_kyb_cases")
            .document(caseId)
            .set(payload)
            .await()

        return caseId
    }
}
