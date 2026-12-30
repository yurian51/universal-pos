package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BusinessAgreementEngineTest {
    private fun agreement() = BusinessAgreement("AGR-1", "biz-1", AgreementType.RENTAL,
        AgreementStatus.DRAFT, "REF-1", listOf(AgreementParty("owner", "Owner", "LESSOR"),
            AgreementParty("tenant", "Tenant", "LESSEE")), "2026-01-01", "2026-12-31",
        120000L, "TZS", updatedAtEpochMs = 10L)

    @Test fun activatesOnlyAfterAllPartiesSign() {
        val first = BusinessAgreementEngine.recordSignature(agreement(), "owner", 11L)
        assertEquals(AgreementStatus.PENDING_SIGNATURES, first.status)
        val second = BusinessAgreementEngine.recordSignature(first, "tenant", 12L)
        assertEquals(AgreementStatus.ACTIVE, second.status)
    }

    @Test fun rejectsUnknownSigner() {
        assertThrows(IllegalArgumentException::class.java) {
            BusinessAgreementEngine.recordSignature(agreement(), "stranger", 11L)
        }
    }
}
