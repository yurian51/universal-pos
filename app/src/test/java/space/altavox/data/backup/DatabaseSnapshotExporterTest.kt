package space.altavox.data.backup

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import space.altavox.data.local.APP_DATABASE_VERSION
import space.altavox.data.local.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseSnapshotExporterTest {
    @Test
    fun exportsConsistentRoomSnapshotWithExpectedSchema() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val databaseName = "snapshot-test-${UUID.randomUUID()}.db"
        val database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        val snapshot = File(context.filesDir, "snapshot-test-${UUID.randomUUID()}.db")
        try {
            val exported = DatabaseSnapshotExporter.export(
                database = database.openHelper.writableDatabase,
                destination = snapshot,
                privateStorageRoot = context.filesDir
            )
            assertTrue(exported.isFile)
            assertTrue(exported.length() > 0L)

            val copy = SQLiteDatabase.openDatabase(exported.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                copy.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("ok", cursor.getString(0))
                }
                copy.rawQuery("PRAGMA user_version", null).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(APP_DATABASE_VERSION, cursor.getInt(0))
                }
            } finally {
                copy.close()
            }
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
            snapshot.delete()
        }
    }

    @Test
    fun refusesToWriteOutsidePrivateStorage() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val databaseName = "snapshot-path-test-${UUID.randomUUID()}.db"
        val database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        try {
            val outside = File(context.cacheDir.parentFile, "unsafe-snapshot.db")
            val result = runCatching {
                DatabaseSnapshotExporter.export(
                    database.openHelper.writableDatabase,
                    outside,
                    context.filesDir
                )
            }
            assertTrue(result.isFailure)
            outside.delete()
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }
}
