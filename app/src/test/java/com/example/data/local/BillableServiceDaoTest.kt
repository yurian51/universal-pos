package com.example.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BillableServiceDaoTest {
    private lateinit var db: AppDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After fun tearDown() { db.close() }

    @Test fun serviceCatalogueIsTenantScopedAndBranchAware() = runBlocking {
        val dao = db.billableServiceDao()
        dao.upsert(service("global", "biz-a", "", "Photocopy"))
        dao.upsert(service("branch-a", "biz-a", "branch-a", "Lamination"))
        dao.upsert(service("branch-b", "biz-a", "branch-b", "Binding"))
        dao.upsert(service("other-business", "biz-b", "", "Typing"))

        val branchA = dao.observeActive("biz-a", "branch-a").first()
        assertEquals(setOf("global", "branch-a"), branchA.map { it.id }.toSet())

        val branchB = dao.observeActive("biz-a", "branch-b").first()
        assertEquals(setOf("global", "branch-b"), branchB.map { it.id }.toSet())

        val otherBusiness = dao.observeActive("biz-b", "branch-a").first()
        assertEquals(listOf("other-business"), otherBusiness.map { it.id })
    }

    @Test fun archiveHidesServiceFromActiveCatalogueButKeepsHistory() = runBlocking {
        val dao = db.billableServiceDao()
        dao.upsert(service("svc-archive", "biz-a", "", "Scanning"))
        assertEquals(1, dao.archive("svc-archive", "biz-a", 2L))
        assertEquals(0, dao.observeActive("biz-a", "").first().size)
        assertEquals(1, dao.observeAll("biz-a", "").first().size)
    }

    @Test fun archiveAndPendingCloudSyncStateAreDurable() = runBlocking {
        val dao = db.billableServiceDao()
        dao.upsert(service("svc-pending", "biz-a", "", "Photocopy"))
        assertEquals(1, dao.getPendingSync("biz-a").size)
        assertEquals(1, dao.updateSyncStatus("svc-pending", "biz-a", "SYNCED"))
        assertEquals(0, dao.getPendingSync("biz-a").size)

        assertEquals(1, dao.archive("svc-pending", "biz-a", 3L))
        val archived = dao.getByIdForSync("svc-pending", "biz-a")
        assertEquals(false, archived?.active)
        assertEquals("PENDING", archived?.syncStatus)
        assertEquals(1, dao.getPendingSync("biz-a").size)
    }

    @Test fun activeServiceNamesAreUniqueIgnoringCaseWithinVisibleBranchScope() = runBlocking {
        val dao = db.billableServiceDao()
        dao.upsert(service("global-copy", "biz-a", "", "Photocopy"))
        dao.upsert(service("branch-print", "biz-a", "branch-a", "Colour printing"))
        dao.upsert(service("branch-unique", "biz-a", "branch-b", "Branch-only binding"))

        assertEquals(1, dao.countActiveNameConflicts("biz-a", "branch-a", "  PHOTOCOPY ", ""))
        assertEquals(1, dao.countActiveNameConflicts("biz-a", "branch-a", "colour PRINTING", ""))
        assertEquals(0, dao.countActiveNameConflicts("biz-a", "branch-b", "Colour printing", ""))
        assertEquals(1, dao.countActiveNameConflicts("biz-a", "", "Branch-only binding", ""))
        assertEquals(0, dao.countActiveNameConflicts("biz-b", "branch-a", "Photocopy", ""))
        assertEquals(0, dao.countActiveNameConflicts("biz-a", "branch-a", "Photocopy", "global-copy"))
    }

    private fun service(id: String, businessId: String, branchId: String, name: String) =
        BillableServiceEntity(
            id = id, businessId = businessId, branchId = branchId, name = name,
            category = "OTHER", unit = "JOB", sellingRateMinor = 500L,
            estimatedCostMinor = 100L, createdAtEpochMs = 1L, updatedAtEpochMs = 1L
        )
}
