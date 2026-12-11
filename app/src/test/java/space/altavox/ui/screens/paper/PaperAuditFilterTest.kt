package space.altavox.ui.screens.paper

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.data.local.PaperAuditEntity

class PaperAuditFilterTest {

    private fun audit(action: String, actor: String = "Juma", after: String = "Detail", reason: String = "Routine") =
        PaperAuditEntity(
            id = "aud-$action",
            businessId = "biz-1",
            branchId = "main",
            action = action,
            entityType = "PAPER_LOT",
            entityId = "lot-1",
            actorUid = "u-1",
            actorName = actor,
            beforeSummary = "Before state",
            afterSummary = after,
            reason = reason,
            createdEpochMs = 1_000L
        )

    @Test
    fun matchesPaperAuditFilterCategorizesActionsCleanly() {
        val purchase = audit("PURCHASE_RECEIVED")
        val usage = audit("OFFICE_USAGE_RECORDED")
        val purpose = audit("LOT_PURPOSE_RECLASSIFIED")
        val meter = audit("METER_RECONCILIATION_SUBMITTED")

        assertTrue(matchesPaperAuditFilter(purchase, PaperAuditCategoryFilter.PURCHASES, ""))
        assertFalse(matchesPaperAuditFilter(usage, PaperAuditCategoryFilter.PURCHASES, ""))

        assertTrue(matchesPaperAuditFilter(usage, PaperAuditCategoryFilter.JOBS_AND_OFFICE, ""))
        assertTrue(matchesPaperAuditFilter(purpose, PaperAuditCategoryFilter.STOCK_AND_PURPOSE, ""))
        assertTrue(matchesPaperAuditFilter(meter, PaperAuditCategoryFilter.METER_AND_REVERSAL, ""))
    }

    @Test
    fun matchesPaperAuditFilterAppliesCaseInsensitiveQueryAcrossSummaries() {
        val entry = audit(
            action = "CONSUMPTION_RECORDED",
            actor = "Neema",
            after = "500 sheets deducted from LOT-A4",
            reason = "Exam papers"
        )
        assertTrue(matchesPaperAuditFilter(entry, PaperAuditCategoryFilter.ALL, "lot-a4"))
        assertTrue(matchesPaperAuditFilter(entry, PaperAuditCategoryFilter.JOBS_AND_OFFICE, "neema"))
        assertFalse(matchesPaperAuditFilter(entry, PaperAuditCategoryFilter.JOBS_AND_OFFICE, "missing"))
    }
}
