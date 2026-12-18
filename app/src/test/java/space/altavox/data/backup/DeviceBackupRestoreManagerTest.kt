package space.altavox.data.backup

import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.room.Room
import space.altavox.data.local.AppDatabase
import space.altavox.data.security.AndroidKeystoreVault
import space.altavox.data.security.PortableBackupArchive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeviceBackupRestoreManagerTest {
    private val databaseName = "universal_pos_offline.db"

    @Test
    fun validEncryptedBackup_isStagedAndInstalledOnNextStartup() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase(databaseName)
        val source = File(context.cacheDir, "restore-source.db")
        createValidDatabase(context, source)
        val encoded = Base64.encodeToString(source.readBytes(), Base64.NO_WRAP)
        val envelope = AndroidKeystoreVault.sealBackupEnvelope(
            PortableBackupArchive.ownerScopeId("test-user-1"),
            "Test device",
            encoded
        )

        val staged = DeviceBackupRestoreManager.stageRestore(context, envelope, "test-user-1").getOrThrow()
        assertTrue(staged.isFile)
        assertFalse(context.getDatabasePath(databaseName).exists())
        val rawStagedLatin1 = String(staged.readBytes(), Charsets.ISO_8859_1)
        assertFalse("Staged restore package must not contain plaintext SQLite header", rawStagedLatin1.contains("SQLite format 3"))
        assertFalse("Staged restore package must not contain plaintext database values", rawStagedLatin1.contains("restored"))

        assertThrows(IllegalArgumentException::class.java) {
            DeviceBackupRestoreManager.installPendingRestore(context, "different-user")
        }
        assertFalse(context.getDatabasePath(databaseName).exists())
        assertTrue(staged.isFile)

        val validPackage = staged.readBytes()
        val tamperedPackage = validPackage.copyOf().also {
            it[it.lastIndex] = (it.last().toInt() xor 0x01).toByte()
        }
        staged.writeBytes(tamperedPackage)
        assertThrows(IllegalArgumentException::class.java) {
            DeviceBackupRestoreManager.installPendingRestore(context, "test-user-1")
        }
        assertFalse(context.getDatabasePath(databaseName).exists())
        staged.writeBytes(validPackage)

        assertTrue(DeviceBackupRestoreManager.installPendingRestore(context, "test-user-1"))
        val installed = context.getDatabasePath(databaseName)
        assertTrue(installed.isFile)
        assertFalse(File(context.noBackupFilesDir, "pending-device-restore.pkg").exists())

        val db = SQLiteDatabase.openDatabase(installed.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            db.rawQuery("PRAGMA user_version", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(DeviceBackupRestoreManager.EXPECTED_SCHEMA_VERSION, cursor.getInt(0))
            }
            db.rawQuery("SELECT value FROM restore_probe", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("restored", cursor.getString(0))
            }
        } finally {
            db.close()
            source.delete()
            context.deleteDatabase(databaseName)
            File(context.noBackupFilesDir, "universal_pos_offline.pre-restore.db").delete()
        }
    }

    @Test
    fun recoversRollbackDatabaseWhenPreviousProcessDiedMidSwap() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase(databaseName)
        val database = context.getDatabasePath(databaseName)
        createValidDatabase(context, database)
        val rollback = File(database.parentFile, "universal_pos_offline.pre-restore.db")
        rollback.delete()
        assertTrue(database.renameTo(rollback))
        assertFalse(database.exists())

        assertFalse(DeviceBackupRestoreManager.installPendingRestore(context, null))
        assertTrue(database.isFile)

        val restored = SQLiteDatabase.openDatabase(database.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            restored.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            restored.close()
            context.deleteDatabase(databaseName)
            rollback.delete()
        }
    }

    @Test
    fun latestScheduledBackup_canBeStagedWithoutExportingItFirst() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val source = File(context.cacheDir, "scheduled-restore-source.db")
        createValidDatabase(context, source)
        val encoded = Base64.encodeToString(source.readBytes(), Base64.NO_WRAP)
        val envelope = AndroidKeystoreVault.sealBackupEnvelope(
            PortableBackupArchive.ownerScopeId("test-user-1"),
            "Scheduled device backup",
            encoded
        )
        val directory = File(context.noBackupFilesDir, "device-operational-backups")
        directory.mkdirs()
        val validOlder = File(directory, "device-older.upos.enc").apply {
            writeText(envelope)
            setLastModified(System.currentTimeMillis() - 10_000L)
        }
        val corruptNewest = File(directory, "device-newest.upos.enc").apply {
            writeText("{corrupt")
            setLastModified(System.currentTimeMillis() + 10_000L)
        }

        val staged = DeviceBackupRestoreManager.stageLatestScheduledBackup(context, "test-user-1").getOrThrow()
        assertTrue(staged.isFile)
        assertTrue(staged.length() > 0L)

        staged.delete()
        validOlder.delete()
        corruptNewest.delete()
        source.delete()
    }

    @Test
    fun portablePasswordArchive_isAuthenticatedAndStaged() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val source = File(context.cacheDir, "portable-restore-source.db")
        createValidDatabase(context, source)
        val password = "Portable-Backup-2026!".toCharArray()
        val archive = PortableBackupArchive.seal(
            businessId = PortableBackupArchive.ownerScopeId("test-user-1"),
            schemaVersion = DeviceBackupRestoreManager.EXPECTED_SCHEMA_VERSION,
            payload = source.readBytes(),
            password = password
        )

        val staged = DeviceBackupRestoreManager.stagePortableRestore(
            context,
            archive,
            password,
            ownerUid = "test-user-1"
        ).getOrThrow()
        assertTrue(staged.isFile)
        assertTrue(staged.length() > 0L)

        val otherAccount = DeviceBackupRestoreManager.stagePortableRestore(
            context,
            archive,
            password,
            ownerUid = "test-user-2"
        )
        assertTrue(otherAccount.isFailure)

        val wrongPassword = DeviceBackupRestoreManager.stagePortableRestore(
            context,
            archive,
            "Wrong-Portable-Password!".toCharArray(),
            ownerUid = "test-user-1"
        )
        assertTrue(wrongPassword.isFailure)

        staged.delete()
        File(context.noBackupFilesDir, "pending-device-restore.pkg.tmp").delete()
        source.delete()
    }

    @Test
    fun restoreRejectsDatabaseWithMismatchedRoomIdentityHash() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val source = File(context.cacheDir, "wrong-room-identity.db")
        createValidDatabase(context, source)
        val db = SQLiteDatabase.openDatabase(source.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.execSQL("UPDATE room_master_table SET identity_hash = 'tampered' WHERE id = 42")
        } finally {
            db.close()
        }
        val payload = Base64.encodeToString(source.readBytes(), Base64.NO_WRAP)
        val envelope = AndroidKeystoreVault.sealBackupEnvelope(
            PortableBackupArchive.ownerScopeId("test-user-1"),
            "Test device",
            payload
        )

        assertTrue(
            DeviceBackupRestoreManager.stageRestore(context, envelope, "test-user-1").isFailure
        )
        assertFalse(File(context.noBackupFilesDir, "pending-device-restore.pkg").exists())
        source.delete()
    }

    @Test
    fun backupForAnotherScopeIsRejected() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val source = File(context.cacheDir, "wrong-scope.db")
        createValidDatabase(context, source)
        val encoded = Base64.encodeToString(source.readBytes(), Base64.NO_WRAP)
        val envelope = AndroidKeystoreVault.sealBackupEnvelope(PortableBackupArchive.ownerScopeId("different-user"), "Wrong scope", encoded)

        assertTrue(DeviceBackupRestoreManager.stageRestore(context, envelope, "test-user-1").isFailure)
        source.delete()
    }

    @Test
    fun verifyBackupHelpers_validateSchemaAndDetectCorruption() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val source = File(context.cacheDir, "verify-helper-source.db")
        createValidDatabase(context, source)
        val rawBytes = source.readBytes()
        val encoded = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
        val envelope = AndroidKeystoreVault.sealBackupEnvelope(
            PortableBackupArchive.ownerScopeId("test-user-1"),
            "Verify Device",
            encoded
        )
        val deviceSummary = DeviceBackupRestoreManager.verifySameDeviceEnvelope(context, envelope, "test-user-1").getOrThrow()
        assertEquals(DeviceBackupRestoreManager.EXPECTED_SCHEMA_VERSION, deviceSummary.schemaVersion)
        assertEquals(rawBytes.size, deviceSummary.payloadBytes)
        assertEquals(12, deviceSummary.sha256Short.length)

        val password = "Verify-Portable-2026!".toCharArray()
        val archive = PortableBackupArchive.seal(
            businessId = PortableBackupArchive.ownerScopeId("test-user-1"),
            schemaVersion = DeviceBackupRestoreManager.EXPECTED_SCHEMA_VERSION,
            payload = rawBytes,
            password = password
        )
        val portableSummary = DeviceBackupRestoreManager.verifyPortableBackupArchive(context, archive, password, "test-user-1").getOrThrow()
        assertEquals(deviceSummary.sha256Short, portableSummary.sha256Short)
        assertTrue(DeviceBackupRestoreManager.verifyPortableBackupArchive(context, archive, "Wrong-Password-2026!".toCharArray(), "test-user-1").isFailure)
        source.delete()
    }

    private fun createValidDatabase(context: android.content.Context, file: File) {
        val fixtureName = "restore-fixture-${UUID.randomUUID()}.db"
        val roomDatabase = Room.databaseBuilder(context, AppDatabase::class.java, fixtureName)
            .allowMainThreadQueries()
            .build()
        try {
            roomDatabase.openHelper.writableDatabase
        } finally {
            roomDatabase.close()
        }

        val source = context.getDatabasePath(fixtureName)
        file.parentFile?.mkdirs()
        file.delete()
        source.copyTo(file, overwrite = true)
        context.deleteDatabase(fixtureName)

        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.execSQL("CREATE TABLE restore_probe (value TEXT NOT NULL)")
            db.execSQL("INSERT INTO restore_probe(value) VALUES ('restored')")
        } finally {
            db.close()
        }
    }
}
