package com.example.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillableServiceEntityTest {
    @Test fun acceptsConfiguredPhotocopyService() {
        val entity = BillableServiceEntity(
            id = "svc-1",
            businessId = "biz-1",
            branchId = "branch-1",
            name = "Photocopy black and white",
            category = "PHOTOCOPY",
            unit = "COPY",
            sellingRateMinor = 100L,
            estimatedCostMinor = 25L,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L
        )
        assertEquals("PHOTOCOPY", entity.category)
        assertEquals(100L, entity.sellingRateMinor)
        assertTrue(entity.active)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsupportedUnit() {
        BillableServiceEntity(
            id = "svc-2", businessId = "biz-1", name = "Typing",
            category = "TYPING", unit = "UNKNOWN",
            sellingRateMinor = 50L, createdAtEpochMs = 1L, updatedAtEpochMs = 1L
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroSellingRate() {
        BillableServiceEntity(
            id = "svc-zero", businessId = "biz-1", name = "Scanning",
            category = "SCANNING", unit = "PAGE",
            sellingRateMinor = 0L, createdAtEpochMs = 1L, updatedAtEpochMs = 1L
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeRates() {
        BillableServiceEntity(
            id = "svc-3", businessId = "biz-1", name = "Printing",
            category = "PRINTING", unit = "PAGE",
            sellingRateMinor = -1L, createdAtEpochMs = 1L, updatedAtEpochMs = 1L
        )
    }
}
