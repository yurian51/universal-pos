package space.altavox.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import space.altavox.data.backup.DeviceBackupRestoreManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppDatabaseMigrationTest {

    @Test
    fun migrationChainIsContiguousAndEndsAtCurrentVersion() {
        val migrations = AppDatabase.ALL_MIGRATIONS.toList()
        migrations.zipWithNext().forEach { (previous, next) ->
            assertEquals("Gap after ${previous.startVersion}->${previous.endVersion}", previous.endVersion, next.startVersion)
        }
        migrations.forEach { assertEquals(it.startVersion + 1, it.endVersion) }
        assertEquals(APP_DATABASE_VERSION, migrations.last().endVersion)
    }

    @Test
    fun backupValidationTracksDatabaseVersion() {
        assertEquals(APP_DATABASE_VERSION, DeviceBackupRestoreManager.EXPECTED_SCHEMA_VERSION)
    }

    @Test
    fun migration11To12CreatesDocumentSequencesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_11_12.migrate(db)
            AppDatabase.MIGRATION_11_12.migrate(db)

            db.execSQL(
                "INSERT INTO document_sequences VALUES ('biz','br','SALE','2026-27','INV',1,0)"
            )
            val columns = db.query("PRAGMA table_info(document_sequences)").use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            assertEquals(
                listOf("businessId", "branchId", "documentType", "financialYear", "prefix", "nextNumber", "updatedEpochMs"),
                columns
            )

            val duplicateRejected = runCatching {
                db.execSQL("INSERT INTO document_sequences VALUES ('biz','br','SALE','2026-27','INV',2,0)")
            }.isFailure
            assertTrue("Composite primary key must reject duplicate sequences", duplicateRejected)
        }
    }

    @Test
    fun migration10To11CreatesServiceOrdersWithIndex() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_10_11.migrate(db)
            val indexExists = db.query(
                "SELECT name FROM sqlite_master WHERE type='index' AND name='index_service_orders_businessId_createdEpochMs'"
            ).use { it.moveToFirst() }
            assertTrue(indexExists)
        }
    }

    private fun withRawDatabase(block: (SupportSQLiteDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test-${System.nanoTime()}.db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            block(helper.writableDatabase)
        } finally {
            helper.close()
            context.deleteDatabase(name)
        }
    }
}
