package space.altavox.domain.identity

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentityVerificationPolicyTest {

    @Test
    fun validIndividualIdentityPassesConfiguredKycChecks() {
        val profile = IndividualIdentityProfile(
            subjectId = "user-1",
            businessId = "business-1",
            fullLegalName = "Example Person",
            dateOfBirthEpochDay = 10_000,
            nationalityCode = "TZ",
            phoneE164 = "+255712345678",
            residentialAddress = "Arusha, Tanzania",
            document = IdentityDocumentReference(
                documentId = "doc-1",
                type = IdentityDocumentType.NATIONAL_ID,
                storagePath = "users/user-1/businesses/business-1/trust/kyc/user-1/doc-1",
                contentType = "image/jpeg",
                sha256Hex = "a".repeat(64),
                uploadedByUid = "user-1",
                expiresAtEpochDay = null
            )
        )

        assertTrue(IdentityVerificationPolicy.validateKyc(profile, todayEpochDay = 20_000).isEmpty())
    }

    @Test
    fun kycAcceptsValidBirthDatesBeforeUnixEpoch() {
        val profile = IndividualIdentityProfile(
            subjectId = "user-1",
            businessId = "business-1",
            fullLegalName = "Older Example Person",
            dateOfBirthEpochDay = -3_653,
            nationalityCode = "TZ",
            phoneE164 = "+255712345678",
            residentialAddress = "Arusha, Tanzania",
            document = IdentityDocumentReference(
                documentId = "doc-2",
                type = IdentityDocumentType.NATIONAL_ID,
                storagePath = "users/user-1/businesses/business-1/trust/kyc/user-1/doc-2",
                contentType = "image/jpeg",
                sha256Hex = "b".repeat(64),
                uploadedByUid = "user-1",
                expiresAtEpochDay = null
            )
        )

        assertTrue(IdentityVerificationPolicy.validateKyc(profile, todayEpochDay = 20_000).isEmpty())
    }

    @Test
    fun kycRejectsMissingIdentityAndPublicDocumentUrls() {
        val profile = IndividualIdentityProfile(
            subjectId = "user-1",
            businessId = "business-1",
            fullLegalName = " ",
            dateOfBirthEpochDay = null,
            nationalityCode = "",
            phoneE164 = "0712345678",
            residentialAddress = "",
            document = IdentityDocumentReference(
                documentId = "doc-1",
                type = IdentityDocumentType.PASSPORT,
                storagePath = "https://example.com/id.jpg",
                contentType = "image/jpeg",
                sha256Hex = "not-a-checksum",
                uploadedByUid = "another-user",
                expiresAtEpochDay = 19_000
            )
        )

        val codes = IdentityVerificationPolicy.validateKyc(profile, todayEpochDay = 20_000)
            .map { it.code }
            .toSet()

        assertTrue(codes.contains("LEGAL_NAME_REQUIRED"))
        assertTrue(codes.contains("DATE_OF_BIRTH_REQUIRED"))
        assertTrue(codes.contains("NATIONALITY_REQUIRED"))
        assertTrue(codes.contains("PHONE_INVALID"))
        assertTrue(codes.contains("ADDRESS_REQUIRED"))
        assertTrue(codes.contains("DOCUMENT_PATH_OUT_OF_SCOPE"))
        assertTrue(codes.contains("DOCUMENT_CHECKSUM_INVALID"))
        assertTrue(codes.contains("DOCUMENT_UPLOADER_MISMATCH"))
        assertTrue(codes.contains("DOCUMENT_EXPIRED"))
    }

    @Test
    fun kybSupportsMultipleOwnersAndRequiresCompleteOwnershipDisclosure() {
        val profile = validBusiness().copy(
            owners = listOf(
                BusinessOwnerRecord("owner-1", "Owner One", 6_000, true),
                BusinessOwnerRecord("owner-2", "Owner Two", 4_000, true)
            ),
            ownershipDisclosureComplete = true
        )

        assertTrue(IdentityVerificationPolicy.validateKyb(profile).isEmpty())
    }

    @Test
    fun kybRejectsPublicOrCrossBusinessDocumentReferences() {
        val profile = validBusiness().copy(
            documentReferences = listOf("https://example.com/registration.pdf")
        )

        val codes = IdentityVerificationPolicy.validateKyb(profile).map { it.code }.toSet()
        assertTrue(codes.contains("BUSINESS_DOCUMENT_PATH_OUT_OF_SCOPE"))
    }

    @Test
    fun kybRejectsDuplicateOwnersAndOwnershipAboveOneHundredPercent() {
        val profile = validBusiness().copy(
            owners = listOf(
                BusinessOwnerRecord("owner-1", "Owner One", 7_000, true),
                BusinessOwnerRecord("owner-1", "Owner One Duplicate", 4_000, true)
            ),
            ownershipDisclosureComplete = true
        )

        val codes = IdentityVerificationPolicy.validateKyb(profile).map { it.code }.toSet()
        assertTrue(codes.contains("DUPLICATE_OWNER"))
        assertTrue(codes.contains("OWNERSHIP_EXCEEDS_100_PERCENT"))
        assertTrue(codes.contains("OWNERSHIP_DISCLOSURE_INCOMPLETE"))
    }

    @Test
    fun approvalRequiresComplianceOfficerAndRecordedEvidence() {
        assertFalse(IdentityVerificationPolicy.canTransition(
            VerificationStatus.UNDER_REVIEW,
            VerificationStatus.VERIFIED,
            VerificationActor.VERIFICATION_AGENT,
            hasEvidence = true
        ))
        assertFalse(IdentityVerificationPolicy.canTransition(
            VerificationStatus.UNDER_REVIEW,
            VerificationStatus.VERIFIED,
            VerificationActor.COMPLIANCE_OFFICER,
            hasEvidence = false
        ))
        assertTrue(IdentityVerificationPolicy.canTransition(
            VerificationStatus.UNDER_REVIEW,
            VerificationStatus.VERIFIED,
            VerificationActor.COMPLIANCE_OFFICER,
            hasEvidence = true
        ))
    }

    @Test
    fun rejectedCaseCannotBeSilentlyReopened() {
        assertFalse(IdentityVerificationPolicy.canTransition(
            VerificationStatus.REJECTED,
            VerificationStatus.VERIFIED,
            VerificationActor.COMPLIANCE_OFFICER,
            hasEvidence = true
        ))
    }

    private fun validBusiness() = BusinessVerificationProfile(
        businessId = "business-1",
        legalName = "Example Limited",
        tradingName = "Example",
        entityType = BusinessEntityType.LIMITED_COMPANY,
        registrationNumber = "REG-123",
        taxIdentificationNumber = "TIN-123",
        businessLicenceNumber = "LIC-123",
        countryCode = "TZ",
        registeredAddress = "Arusha, Tanzania",
        owners = listOf(BusinessOwnerRecord("owner-1", "Owner One", 10_000, true)),
        ownershipDisclosureComplete = true,
        documentReferences = listOf("users/owner-1/businesses/business-1/trust/kyb/case-1/registration.pdf")
    )
}
