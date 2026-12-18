package space.altavox.domain.trust

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix

class UniversalTrustDomainTest {

    @Test
    fun stateMachine_enforcesMakerCheckerOfflineInvariantOcrAndRejectionReason() {
        // Offline draft CANNOT become VERIFIED even with COMPLIANCE_OFFICER actor
        val offlineApprove = UniversalTrustStateMachine.validateTransition(
            current = TrustVerificationStatus.UNDER_REVIEW,
            target = TrustVerificationStatus.VERIFIED,
            actorUid = "reviewer_1",
            submittedByUid = "submitter_1",
            syncState = TrustDraftSyncState.LOCAL_ENCRYPTED_DRAFT,
            verificationMethod = TrustVerificationMethod.MANUAL_REVIEW,
            reason = "Approved"
        )
        assertTrue(offlineApprove is TrustTransitionDecision.Denied)
        assertEquals("OFFLINE_CANNOT_VERIFY", (offlineApprove as TrustTransitionDecision.Denied).code)

        // OCR method CANNOT auto-verify
        val ocrApprove = UniversalTrustStateMachine.validateTransition(
            current = TrustVerificationStatus.PENDING_VERIFICATION,
            target = TrustVerificationStatus.VERIFIED,
            actorUid = "reviewer_1",
            submittedByUid = "submitter_1",
            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED,
            verificationMethod = TrustVerificationMethod.LOCAL_OCR_ASSISTED,
            reason = "OCR match"
        )
        assertTrue(ocrApprove is TrustTransitionDecision.Denied)
        assertEquals("OCR_CANNOT_AUTO_VERIFY", (ocrApprove as TrustTransitionDecision.Denied).code)

        // Sandbox adapter CANNOT verify
        val sandboxApprove = UniversalTrustStateMachine.validateTransition(
            current = TrustVerificationStatus.PENDING_VERIFICATION,
            target = TrustVerificationStatus.VERIFIED,
            actorUid = "reviewer_1",
            submittedByUid = "submitter_1",
            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED,
            verificationMethod = TrustVerificationMethod.SANDBOX_SIMULATION,
            reason = "Sandbox pass"
        )
        assertTrue(sandboxApprove is TrustTransitionDecision.Denied)
        assertEquals("SANDBOX_CANNOT_VERIFY", (sandboxApprove as TrustTransitionDecision.Denied).code)

        // Maker-Checker blocks submitter from approving their own case
        val selfApprove = UniversalTrustStateMachine.validateTransition(
            current = TrustVerificationStatus.UNDER_REVIEW,
            target = TrustVerificationStatus.VERIFIED,
            actorUid = "user_a",
            submittedByUid = "user_a",
            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED,
            verificationMethod = TrustVerificationMethod.MANUAL_REVIEW,
            reason = "Self approved",
            policy = TrustVerificationPolicy(requireMakerChecker = true)
        )
        assertTrue(selfApprove is TrustTransitionDecision.Denied)
        assertEquals("MAKER_CHECKER_VIOLATION", (selfApprove as TrustTransitionDecision.Denied).code)

        // Rejection requires meaningful reason (>= 6 chars)
        val blankReject = UniversalTrustStateMachine.validateTransition(
            current = TrustVerificationStatus.UNDER_REVIEW,
            target = TrustVerificationStatus.REJECTED,
            actorUid = "reviewer_1",
            submittedByUid = "user_a",
            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED,
            verificationMethod = TrustVerificationMethod.MANUAL_REVIEW,
            reason = "No"
        )
        assertTrue(blankReject is TrustTransitionDecision.Denied)
        assertEquals("REJECTION_REASON_REQUIRED", (blankReject as TrustTransitionDecision.Denied).code)

        // Independent reviewer approving server-synced case succeeds
        val validApprove = UniversalTrustStateMachine.validateTransition(
            current = TrustVerificationStatus.UNDER_REVIEW,
            target = TrustVerificationStatus.VERIFIED,
            actorUid = "reviewer_1",
            submittedByUid = "user_a",
            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED,
            verificationMethod = TrustVerificationMethod.MANUAL_REVIEW,
            reason = "Verified physical NIDA and BRELA extracts"
        )
        assertTrue(validApprove is TrustTransitionDecision.Allowed)
        assertEquals(TrustVerificationStatus.VERIFIED, (validApprove as TrustTransitionDecision.Allowed).nextStatus)
    }

    @Test
    fun posCheckoutProtection_neverBlocksCashSalesEvenWhenCreditGated() {
        val strictPolicy = TrustVerificationPolicy(
            requireMakerChecker = true,
            blockPosCashCheckoutIfUnverified = false,
            gateCustomerCreditAboveMinor = 50_000L
        )

        // Cash/card/M-Pesa checkout is NEVER blocked even when customer KYC is unverified or rejected
        assertTrue(
            UniversalTrustStateMachine.canProceedWithPosCheckout(
                isCreditSale = false,
                saleTotalMinor = 500_000L,
                customerTrustStatus = TrustVerificationStatus.REJECTED,
                policy = strictPolicy
            )
        )

        // Low-value credit below threshold proceeds
        assertTrue(
            UniversalTrustStateMachine.canProceedWithPosCheckout(
                isCreditSale = true,
                saleTotalMinor = 25_000L,
                customerTrustStatus = null,
                policy = strictPolicy
            )
        )

        // High-value credit above threshold requires VERIFIED trust status
        assertFalse(
            UniversalTrustStateMachine.canProceedWithPosCheckout(
                isCreditSale = true,
                saleTotalMinor = 100_000L,
                customerTrustStatus = TrustVerificationStatus.PENDING_VERIFICATION,
                policy = strictPolicy
            )
        )
        assertTrue(
            UniversalTrustStateMachine.canProceedWithPosCheckout(
                isCreditSale = true,
                saleTotalMinor = 100_000L,
                customerTrustStatus = TrustVerificationStatus.VERIFIED,
                policy = strictPolicy
            )
        )
    }

    @Test
    fun riskEngine_scoresUboViolationsWatchlistDuplicatesAndHumanOverrides() {
        val highRisk = UniversalTrustRiskEngine.evaluate(
            RiskEvaluationInput(
                documentHashesMatchingOtherSubjects = 1,
                expiredDocumentCount = 1,
                ocrMismatchCount = 1,
                entityStructure = LegalEntityStructure.LIMITED_COMPANY,
                beneficialOwnersDeclaredCount = 1,
                declaredOwnershipTotalPct = 125.0,
                watchlistFlag = false
            )
        )
        assertEquals(100, highRisk.score)
        assertEquals(TrustRiskLevel.CRITICAL, highRisk.level)
        assertTrue(highRisk.requiresHumanReview)
        assertTrue(highRisk.signals.any { it.code == "OWNERSHIP_EXCEEDS_100" })
        assertTrue(highRisk.signals.any { it.code == "DUPLICATE_DOCUMENT_DETECTED" })

        val missingUbo = UniversalTrustRiskEngine.evaluate(
            RiskEvaluationInput(
                entityStructure = LegalEntityStructure.LIMITED_COMPANY,
                beneficialOwnersDeclaredCount = 0
            )
        )
        assertTrue(missingUbo.signals.any { it.code == "MISSING_UBO_DECLARATION" })
        assertTrue(missingUbo.requiresHumanReview)

        // Compliance Officer override with audit rationale lowers active score
        val overridden = UniversalTrustRiskEngine.evaluate(
            RiskEvaluationInput(
                ocrMismatchCount = 1,
                overriddenSignalCodes = mapOf("OCR_FIELD_MISMATCH" to "Verified spelling on original NIDA card")
            )
        )
        assertEquals(0, overridden.score)
        assertFalse(overridden.requiresHumanReview)
        assertTrue(overridden.signals.single().isOverridden)
    }

    @Test
    fun ocrParser_extractsTanzaniaIdsDetectsMismatchesAndNeverGrantsVerification() {
        val text = """
            NIDA NATIONAL IDENTIFICATION CARD
            FULL NAME: AMINA HASSAN JUMA
            19920514-12345-00001-12
            TIN: 123-456-789
            BRELA REG BN123456
            EXPIRY 2030-05-14
        """.trimIndent()

        val matched = UniversalTrustOcrParser.parseExtractedText(
            rawText = text,
            hintDocumentType = TrustDocumentType.NATIONAL_ID,
            submittedFullName = "Amina Hassan Juma",
            submittedDocumentNumber = "19920514-12345-00001-12",
            submittedTinNumber = "123-456-789",
            submittedRegistrationNumber = "BN123456"
        )
        assertFalse(matched.grantsVerification)
        assertEquals("19920514-12345-00001-12", matched.extractedNidaNumber)
        assertEquals("123-456-789", matched.extractedTinNumber)
        assertEquals("2030-05-14", matched.extractedExpiryDateIso)
        assertTrue(matched.fieldMismatches.isEmpty())

        val mismatched = UniversalTrustOcrParser.parseExtractedText(
            rawText = text,
            hintDocumentType = TrustDocumentType.NATIONAL_ID,
            submittedFullName = "John Doe",
            submittedDocumentNumber = "19800101-99999-00000-00"
        )
        assertFalse(mismatched.grantsVerification)
        assertEquals(2, mismatched.fieldMismatches.size)
    }

    @Test
    fun providerAdapters_failClosedInProductionAndEnforceBiometricConsent() = runTest {
        val nidaAdapter = TrustProviderAdapterRegistry.adapterFor(TrustProviderKind.NIDA)
        val unconfiguredProd = nidaAdapter.executeCheck(
            config = TrustProviderConfig(
                providerKind = TrustProviderKind.NIDA,
                mode = TrustProviderMode.PRODUCTION,
                endpointUrl = "",
                credentialReference = ""
            ),
            request = TrustProviderCheckRequest(
                businessId = "biz_1",
                caseId = "case_1",
                caseType = TrustCaseType.KYC,
                subjectId = "prof_1",
                documentNumber = "19920514-12345-00001-12"
            )
        )
        assertEquals(TrustProviderOutcome.PROVIDER_UNCONFIGURED_FALLBACK, unconfiguredProd.outcome)
        assertFalse(unconfiguredProd.grantsOfficialVerification)

        val livenessAdapter = TrustProviderAdapterRegistry.adapterFor(TrustProviderKind.FACE_LIVENESS_PROVIDER)
        val blockedWithoutConsent = livenessAdapter.executeCheck(
            config = TrustProviderConfig(
                providerKind = TrustProviderKind.FACE_LIVENESS_PROVIDER,
                mode = TrustProviderMode.SANDBOX
            ),
            request = TrustProviderCheckRequest(
                businessId = "biz_1",
                caseId = "case_1",
                caseType = TrustCaseType.KYC,
                subjectId = "prof_1",
                biometricConsentGranted = false
            )
        )
        assertEquals(TrustProviderOutcome.CONSENT_REQUIRED_BLOCKED, blockedWithoutConsent.outcome)
        assertFalse(blockedWithoutConsent.grantsOfficialVerification)

        val sandboxResult = TrustProviderAdapterRegistry.adapterFor(TrustProviderKind.IDENTITY_PROVIDER).executeCheck(
            config = TrustProviderConfig(
                providerKind = TrustProviderKind.IDENTITY_PROVIDER,
                mode = TrustProviderMode.SANDBOX
            ),
            request = TrustProviderCheckRequest(
                businessId = "biz_1",
                caseId = "case_1",
                caseType = TrustCaseType.KYC,
                subjectId = "prof_1",
                documentNumber = "NIDA-12345"
            )
        )
        assertEquals(TrustProviderOutcome.SANDBOX_NON_BINDING_PASS, sandboxResult.outcome)
        assertFalse(sandboxResult.grantsOfficialVerification)
    }

    @Test
    fun rbacRoles_isolateCashierAgentAndComplianceOfficerPermissions() {
        val cashier = BusinessMember(userId = "u1", role = PosRole.CASHIER.name, isActive = true)
        val verifier = BusinessMember(userId = "u2", role = PosRole.VERIFICATION_AGENT.name, isActive = true)
        val complianceOfficer = BusinessMember(userId = "u3", role = PosRole.COMPLIANCE_OFFICER.name, isActive = true)

        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.TRUST_VIEW))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.TRUST_APPROVE_CASES))

        assertTrue(RolePermissionMatrix.hasPermission(verifier, PosPermission.TRUST_VIEW))
        assertTrue(RolePermissionMatrix.hasPermission(verifier, PosPermission.TRUST_SUBMIT_KYC))
        assertFalse(RolePermissionMatrix.hasPermission(verifier, PosPermission.TRUST_APPROVE_CASES))

        assertTrue(RolePermissionMatrix.hasPermission(complianceOfficer, PosPermission.TRUST_VIEW))
        assertTrue(RolePermissionMatrix.hasPermission(complianceOfficer, PosPermission.TRUST_APPROVE_CASES))
        assertTrue(RolePermissionMatrix.hasPermission(complianceOfficer, PosPermission.TRUST_VIEW_DOCUMENTS))
        assertTrue(RolePermissionMatrix.hasPermission(complianceOfficer, PosPermission.TRUST_MANAGE_SETTINGS))
    }
}
