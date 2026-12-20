package space.altavox.domain.actions

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.actions.UniversalActionRepository
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.CustomActionDefinitionEntity
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UniversalActionEngineTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: UniversalActionRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UniversalActionRepository(db.actionEngineDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun resolver_blocksMutationsWhenLockedAndHidesEditForFinancialRecords() {
        val lockedProductCtx = RecordActionContext(
            businessId = "biz1",
            recordType = ActionRecordType.PRODUCT,
            recordId = "p1",
            title = "A4 Ream",
            isActive = true,
            isLocked = true,
            permissions = setOf(PosPermission.MANAGE_INVENTORY, PosPermission.MANAGE_SETTINGS)
        )
        val actions = ActionAvailabilityResolver.resolveActions(lockedProductCtx)
        assertFalse(actions.first { it.id == ActionCommandId.EDIT }.enabled)
        assertFalse(actions.first { it.id == ActionCommandId.ADJUST_STOCK }.enabled)
        assertFalse(actions.first { it.id == ActionCommandId.ARCHIVE }.enabled)
        assertTrue(actions.first { it.id == ActionCommandId.UNLOCK }.enabled)

        val saleCtx = RecordActionContext(
            businessId = "biz1",
            recordType = ActionRecordType.SALE,
            recordId = "s1",
            title = "INV-1001",
            permissions = setOf(PosPermission.VOID_SALE, PosPermission.VIEW_REPORTS)
        )
        val saleActions = ActionAvailabilityResolver.resolveActions(saleCtx)
        assertTrue(saleActions.none { it.id == ActionCommandId.EDIT })
        assertTrue(saleActions.any { it.id == ActionCommandId.EXPORT_JSON && it.enabled })
    }

    @Test
    fun resolver_includesSafeCustomActionRespectingPermissionsAndRejectsUnsafeTypes() {
        val custom = listOf(
            CustomActionDefinitionEntity(
                id = "c1",
                businessId = "biz1",
                entityType = "PRODUCT",
                labelEn = "Flag Expiry Check",
                labelSw = "Weka Ukaguzi wa Muda",
                operationType = SafeCustomOperation.FLAG_FOR_REVIEW.name,
                requiredPermission = PosPermission.MANAGE_INVENTORY.name,
                enabled = true
            ),
            CustomActionDefinitionEntity(
                id = "c_bad",
                businessId = "biz1",
                entityType = "PRODUCT",
                labelEn = "Run Script",
                operationType = "EXEC_SHELL",
                requiredPermission = PosPermission.MANAGE_SETTINGS.name,
                enabled = true
            )
        )
        val cashierCtx = RecordActionContext(
            businessId = "biz1",
            recordType = ActionRecordType.PRODUCT,
            recordId = "p1",
            title = "Paper",
            permissions = setOf(PosPermission.CREATE_SALES)
        )
        val resolved = ActionAvailabilityResolver.resolveActions(cashierCtx, custom)
        assertTrue(resolved.none { it.customActionId == "c_bad" })
        val flagged = resolved.first { it.customActionId == "c1" }
        assertFalse(flagged.enabled)

        val managerCtx = cashierCtx.copy(permissions = setOf(PosPermission.MANAGE_INVENTORY))
        val managerFlagged = ActionAvailabilityResolver.resolveActions(managerCtx, custom).first { it.customActionId == "c1" }
        assertTrue(managerFlagged.enabled)
    }

    @Test
    fun diffEngineAndProductSnapshotCodec_preserveStockQtyAndIdentityOnRollback() {
        val original = Product(
            id = "prod-1",
            businessId = "biz1",
            branchId = "br1",
            name = "A4 Copy Paper",
            sku = "PAP-A4",
            sellingPriceMinor = 15_000L,
            purchasePriceMinor = 11_000L,
            stockQty = 10L
        )
        val updated = original.copy(
            name = "A4 Copy Paper Premium",
            sellingPriceMinor = 18_000L,
            stockQty = 4L
        )
        val v1Json = ProductSnapshotCodec.toSnapshotJson(original)
        val v2Json = ProductSnapshotCodec.toSnapshotJson(updated)

        val diffs = RecordDiffEngine.diffSnapshots(v1Json, v2Json)
        assertTrue(diffs.any { it.field == "name" && it.beforeValue == "A4 Copy Paper" && it.afterValue == "A4 Copy Paper Premium" })
        assertTrue(diffs.any { it.field == "sellingPriceMinor" && it.beforeValue == "15000" && it.afterValue == "18000" })

        val restored = ProductSnapshotCodec.applySnapshotToProduct(updated, v1Json)
        assertEquals("A4 Copy Paper", restored.name)
        assertEquals(15_000L, restored.sellingPriceMinor)
        assertEquals("prod-1", restored.id)
        assertEquals("biz1", restored.businessId)
        assertEquals(4L, restored.stockQty) // Ledger-protected: never overwritten by metadata rollback

        assertNotNull(RecordDiffEngine.validateCustomAction("X", SafeCustomOperation.ADD_INTERNAL_NOTE.name))
        assertNotNull(RecordDiffEngine.validateCustomAction("Valid Label", "DROP_TABLE"))
        assertNull(RecordDiffEngine.validateCustomAction("Valid Label", SafeCustomOperation.FLAG_FOR_REVIEW.name))
    }

    @Test
    fun repository_capturesDedupedVersionsLocksNotesAndDetectsHashChainTampering() = runBlocking {
        val snap1 = """{"name":"Pen","sellingPriceMinor":500}"""
        val snap2 = """{"name":"Pen Blue","sellingPriceMinor":700}"""

        val v1 = repository.captureVersionIfChanged("biz1", "br1", ActionRecordType.PRODUCT, "p1", "Pen", snap1, "u1", "Owner")
        assertNotNull(v1)
        assertEquals(1, v1!!.versionNumber)

        val duplicate = repository.captureVersionIfChanged("biz1", "br1", ActionRecordType.PRODUCT, "p1", "Pen", snap1, "u1", "Owner")
        assertNull("Identical snapshot should not create duplicate version", duplicate)

        val v2 = repository.captureVersionIfChanged("biz1", "br1", ActionRecordType.PRODUCT, "p1", "Pen Blue", snap2, "u1", "Owner")
        assertNotNull(v2)
        assertEquals(2, v2!!.versionNumber)

        repository.lockRecord("biz1", "br1", ActionRecordType.PRODUCT, "p1", "Price audit", "u1", "Owner")
        assertTrue(repository.isRecordLocked("biz1", ActionRecordType.PRODUCT, "p1"))
        repository.unlockRecord("biz1", "br1", ActionRecordType.PRODUCT, "p1", "Audit complete", "u1", "Owner")
        assertFalse(repository.isRecordLocked("biz1", ActionRecordType.PRODUCT, "p1"))

        val note = repository.addNote("biz1", "br1", ActionRecordType.PRODUCT, "p1", RecordNoteType.INTERNAL_NOTE, "Check supplier batch", "u1", "Owner").getOrThrow()
        assertEquals(1, repository.observeNotes("biz1", ActionRecordType.PRODUCT, "p1").first().size)
        repository.deleteNoteSoft("biz1", "br1", ActionRecordType.PRODUCT, "p1", note, "u1", "Owner")
        assertEquals(0, repository.observeNotes("biz1", ActionRecordType.PRODUCT, "p1").first().size)

        val validResult = repository.verifyBusinessActivityChain("biz1")
        assertTrue(validResult.isValid)

        // Tamper with an activity log summary directly in SQLite and confirm hash chain catches it
        db.openHelper.writableDatabase.execSQL(
            "UPDATE record_activity_logs SET summary = 'TAMPERED' WHERE action = 'RECORD_LOCKED'"
        )
        val tamperedResult = repository.verifyBusinessActivityChain("biz1")
        assertFalse("Tampered activity chain must fail verification", tamperedResult.isValid)
    }
}
