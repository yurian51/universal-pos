package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BusinessDocumentEngineTest {
    private fun document() = BusinessDocument("d1", "biz", "agreement1", BusinessDocumentType.CONTRACT,
        "lease.pdf", "content://docs/1", "a".repeat(64), BusinessDocumentStatus.PENDING_REVIEW,
        "uploader", createdAtEpochMs = 10, updatedAtEpochMs = 10)
    @Test fun reviewerApprovesDocument() {
        val result = BusinessDocumentEngine.review(document(), "manager", true, "Verified", 11)
        assertEquals(BusinessDocumentStatus.APPROVED, result.status)
    }
    @Test fun uploaderCannotApproveOwnDocument() {
        assertThrows(IllegalArgumentException::class.java) {
            BusinessDocumentEngine.review(document(), "uploader", true, "", 11)
        }
    }
}
