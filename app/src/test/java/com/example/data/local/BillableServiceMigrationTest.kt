package com.example.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BillableServiceMigrationTest {

    @Test
    fun migration_v8ToV10_createsCatalogueAndPendingSyncDefault() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val callback = object : SupportSQLiteOpenHelper.Callback(8) {
            override fun onCreate(db: SupportSQLiteDatabase) = Unit
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(callback)
                .build()
        )

        try {
            val db = helper.writableDatabase
            AppDatabase.MIGRATION_8_9.migrate(db)
            AppDatabase.MIGRATION_9_10.migrate(db)

            val columns = mutableSetOf<String>()
            db.query("PRAGMA table_info(billable_services)").use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) columns += cursor.getString(nameIndex)
            }
            assertTrue(columns.containsAll(setOf(
                "id", "businessId", "branchId", "name", "category", "unit",
                "sellingRateMinor", "estimatedCostMinor", "active",
                "createdAtEpochMs", "updatedAtEpochMs", "syncStatus"
            )))

            db.execSQL(
                """
                INSERT INTO billable_services (
                    id, businessId, branchId, name, category, unit,
                    sellingRateMinor, estimatedCostMinor, active,
                    createdAtEpochMs, updatedAtEpochMs
                ) VALUES (
                    'svc_migration', 'biz_migration', '', 'Photocopy',
                    'PHOTOCOPY', 'PAGE', 100, 20, 1, 1000, 1000
                )
                """.trimIndent()
            )
            db.query(
                "SELECT syncStatus FROM billable_services WHERE id = 'svc_migration'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("PENDING", cursor.getString(0))
            }

            val indexNames = mutableSetOf<String>()
            db.query("PRAGMA index_list(billable_services)").use { cursor ->
                while (cursor.moveToNext()) indexNames += cursor.getString(
                    cursor.getColumnIndexOrThrow("name")
                )
            }
            assertTrue(indexNames.contains("index_billable_services_businessId_branchId_active"))
            assertTrue(indexNames.contains("index_billable_services_businessId_name"))
        } finally {
            helper.close()
        }
    }
}
