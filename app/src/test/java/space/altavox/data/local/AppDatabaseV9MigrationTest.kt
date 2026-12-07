package space.altavox.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import space.altavox.domain.analyst.CsvAndGcsLoader
import space.altavox.domain.analyst.DataProfilerAndAnalyticsEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseV9MigrationTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun offlineExpenseQueueDao_persistsAndTransitionsSyncStates() = runBlocking {
        val dao = db.offlineExpenseQueueDao()
        val entry = OfflineExpenseQueueEntity(
            localId = "exp_loc_1",
            businessId = "biz_1",
            branchId = "br_1",
            expenseNumber = "EXP-1001",
            expenseDateIso = "2026-11-24",
            expenseTimeLabel = "10:30",
            firmName = "Karibu Supplies",
            title = "Fuel",
            category = "Transport",
            taxEnabled = true,
            taxMinor = 1800L,
            amountMinor = 11800L,
            paymentMethod = "CASH",
            billedItemsJson = "[]",
            notes = "Generator diesel",
            recordedByUid = "uid_1",
            syncStatus = OfflineSyncStates.QUEUED
        )
        dao.upsert(entry)
        val otherTenantEntry = entry.copy(localId = "exp_loc_other", businessId = "biz_2")
        dao.upsert(otherTenantEntry)
        assertEquals(1, dao.observeExpenses("biz_1").first().size)
        assertEquals(1, dao.getPendingExpenses("biz_1").size)
        assertEquals(entry, dao.findForBusiness("exp_loc_1", "biz_1"))
        assertEquals(null, dao.findForBusiness("exp_loc_1", "other_biz"))
        assertEquals(1, dao.markSyncing("exp_loc_other", "biz_2"))

        assertEquals(1, dao.markSyncing("exp_loc_1", "biz_1"))
        assertEquals(0, dao.markSyncing("exp_loc_1", "biz_1"))
        assertTrue(dao.getPendingExpenses("biz_1").isEmpty())
        assertEquals(1, dao.recoverInterruptedUploads("biz_1"))
        assertEquals(
            OfflineSyncStates.UPLOADING,
            dao.findForBusiness("exp_loc_other", "biz_2")?.syncStatus
        )
        assertEquals(OfflineSyncStates.FAILED_RETRYABLE, dao.getPendingExpenses("biz_1").single().syncStatus)
        assertEquals(
            0,
            dao.updateSyncState("exp_loc_1", "biz_2", OfflineSyncStates.SYNCHRONIZED, 1, "")
        )
        assertEquals(1, dao.markSyncing("exp_loc_1", "biz_1"))
        assertEquals(
            1,
            dao.updateSyncState("exp_loc_1", "biz_1", OfflineSyncStates.SYNCHRONIZED, 1, "")
        )
        assertTrue(dao.getPendingExpenses("biz_1").isEmpty())

        dao.deleteById("exp_loc_1")
        assertTrue(dao.observeExpenses("biz_1").first().isEmpty())
    }

    @Test
    fun migration8To9_addsStage6ColumnsAndOfflineExpenseTableCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v8_to_v9_test.db"
        context.deleteDatabase(dbName)

        // Create a v8-like schema database and migrate it cleanly via MIGRATION_8_9
        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE cached_products (id TEXT PRIMARY KEY NOT NULL, businessId TEXT NOT NULL, name TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE offline_sale_queue (localId TEXT PRIMARY KEY NOT NULL, businessId TEXT NOT NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val rawDb = helper.writableDatabase
        AppDatabase.MIGRATION_8_9.migrate(rawDb)

        rawDb.execSQL("INSERT INTO offline_expense_queue (localId, businessId, branchId, expenseNumber, expenseDateIso, expenseTimeLabel, firmName, title, category, taxEnabled, taxMinor, amountMinor, paymentMethod, billedItemsJson, notes, recordedByUid, syncStatus, retryCount, lastError, createdEpochMs) VALUES ('e1','b1','br1','EXP-1','2026-11-24','09:00','Firm','Paper','Office',0,0,500,'CASH','[]','','u1','QUEUED',0,'',1)")
        rawDb.query("SELECT expenseNumber FROM offline_expense_queue WHERE localId='e1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("EXP-1", c.getString(0))
        }
        rawDb.close()
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun zipReportBundle_inRobolectricRendersRealPngChartsAlongsideCsvAndJson() {
        val table = CsvAndGcsLoader.parseCsvText(
            "category,revenue,cost\nCoffee,1500,800\nTea,900,450\nJuice,600,300\nWater,450,150",
            "sales",
            "LOCAL_CSV"
        )
        val bundle = DataProfilerAndAnalyticsEngine.analyze("Shop", listOf(table), "Show top categories")
        val baos = ByteArrayOutputStream()
        CsvAndGcsLoader.writeReportBundleZip(baos, bundle.fallbackReport, bundle.profile, "Shop")

        val entries = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries += entry.name
                zis.closeEntry()
            }
        }
        assertTrue(entries.any { it.startsWith("charts/") && it.endsWith(".png") })
        assertTrue(entries.any { it.startsWith("analysis/") && it.endsWith(".csv") })
        assertTrue("report.json" in entries)
        assertTrue("profile.json" in entries)
        assertTrue("report.html" in entries)
    }
}
