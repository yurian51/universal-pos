package com.example.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.data.local.AppDatabase
import com.example.data.security.PortableBackupArchive
import java.io.File
import java.io.FileOutputStream

/**
 * Password-protected, business-scoped archive of local Room operational data.
 *
 * Firestore/cloud ledgers are not stored in Room and are deliberately excluded.
 * The archive contains only this business's cached products/customers, offline
 * sales queue, parked carts, outbox events and local simulation scenarios.
 */
object BusinessOperationalBackupManager {
    private const val DATABASE_NAME = "universal_pos_offline.db"
    private const val PENDING_RESTORE_DIRECTORY = "pending-operational-restore"
    private const val SNAPSHOT_DIRECTORY = "portable-operational-snapshots"
    private const val MIN_SUPPORTED_SCHEMA = 2
    private const val MAX_SUPPORTED_SCHEMA = 6

    private val businessScopedTables = listOf(
        "cached_products",
        "cached_customers",
        "offline_sale_queue",
        "parked_carts",
        "outbox_events",
        "simulation_scenarios"
    )

    fun createPortableArchive(
        context: Context,
        businessId: String,
        password: CharArray
    ): ByteArray {
        require(businessId.isNotBlank()) { "Select a business before creating a backup." }
        require(password.size >= 12) { "Backup password must contain at least 12 characters." }

        val directory = File(context.cacheDir, SNAPSHOT_DIRECTORY)
        check(directory.isDirectory || directory.mkdirs()) { "Unable to create a private snapshot directory." }
        val snapshot = File(directory, "business-\u001\u001".replace("\u001", "") + System.nanoTime() + ".db")
        try {
            val roomDatabase = AppDatabase.getInstance(context.applicationContext)
            DatabaseSnapshotExporter.export(
                database = roomDatabase.openHelper.writableDatabase,
                destination = snapshot,
                privateStorageRoot = context.cacheDir
            )

            val sqlite = SQLiteDatabase.openDatabase(
                snapshot.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
            val schemaVersion: Int
            try {
                schemaVersion = sqlite.version
                require(schemaVersion in MIN_SUPPORTED_SCHEMA..MAX_SUPPORTED_SCHEMA) {
                    "Local database schema $schemaVersion is not supported for backup."
                }
                businessScopedTables.forEach { table ->
                    sqlite.execSQL("DELETE FROM $table WHERE businessId != ?", arrayOf(businessId))
                }
                // The legacy products table has no tenant key. It is intentionally
                // excluded rather than risking cross-business data disclosure.
                sqlite.execSQL("DELETE FROM products")
                validateTenantIsolation(sqlite, businessId)
                validateSqliteIntegrity(sqlite)
            } finally {
                sqlite.close()
            }

            return PortableBackupArchive.seal(
                businessId = businessId,
                schemaVersion = schemaVersion,
                payload = snapshot.readBytes(),
                password = password
            )
        } finally {
            snapshot.delete()
            password.fill('\\u0000')
        }
    }

    fun stagePortableRestore(
        context: Context,
        archiveBytes: ByteArray,
        expectedBusinessId: String,
        password: CharArray
    ): Result<File> = runCatching {
        require(expectedBusinessId.isNotBlank()) { "Select the destination business before restoring." }
        val restored = PortableBackupArchive.open(
            archive = archiveBytes,
            expectedBusinessId = expectedBusinessId,
            supportedSchemaVersion = MAX_SUPPORTED_SCHEMA,
            password = password
        )
        require(restored.schemaVersion in MIN_SUPPORTED_SCHEMA..MAX_SUPPORTED_SCHEMA) {
            "Backup database schema is not supported by the installed Room migrations."
        }
        val directory = File(context.filesDir, PENDING_RESTORE_DIRECTORY)
        check(directory.isDirectory || directory.mkdirs()) { "Unable to create restore staging directory." }
        val candidate = File(directory, "candidate.db")
        try {
            FileOutputStream(candidate).use { output ->
                output.write(restored.payload)
                output.fd.sync()
            }
            val sqlite = SQLiteDatabase.openDatabase(
                candidate.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            try {
                require(sqlite.version == restored.schemaVersion) {
                    "Backup schema metadata does not match the SQLite database."
                }
                validateTenantIsolation(sqlite, expectedBusinessId)
                validateSqliteIntegrity(sqlite)
                val hasRoomMaster = sqlite.rawQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'room_master_table'",
                    null
                ).use { it.moveToFirst() && it.getInt(0) == 1 }
                require(hasRoomMaster) { "Archive is not a Universal POS Room database." }
            } finally {
                sqlite.close()
            }

            val staged = File(directory, DATABASE_NAME)
            check(candidate.renameTo(staged)) { "Unable to finalize restore staging file." }
            staged
        } finally {
            candidate.delete()
        }
    }.also {
        password.fill('\\u0000')
    }

    /**
     * Called from Application.onCreate before dependency injection can open Room.
     * The live database is replaced atomically only after a staged archive passed
     * password, business, schema and SQLite integrity validation.
     */
    fun applyPendingRestore(context: Context): Result<Boolean> = runCatching {
        val directory = File(context.filesDir, PENDING_RESTORE_DIRECTORY)
        val staged = File(directory, DATABASE_NAME)
        if (!staged.isFile || staged.length() == 0L) return@runCatching false

        val target = context.getDatabasePath(DATABASE_NAME)
        val parent = target.parentFile ?: error("Database directory is unavailable.")
        check(parent.isDirectory || parent.mkdirs()) { "Unable to access the database directory." }
        val temporary = File(parent, "$DATABASE_NAME.restore.tmp")
        val previous = File(parent, "$DATABASE_NAME.pre-restore")

        FileOutputStream(temporary).use { output ->
            staged.inputStream().use { it.copyTo(output) }
            output.fd.sync()
        }
        listOf("-wal", "-shm", "-journal").forEach { suffix ->
            File(target.absolutePath + suffix).delete()
        }
        previous.delete()
        if (target.exists()) {
            check(target.renameTo(previous)) { "Unable to preserve the current local database before restore." }
        }
        if (!temporary.renameTo(target)) {
            if (previous.exists()) previous.renameTo(target)
            error("Unable to activate the staged operational database restore.")
        }
        previous.delete()
        staged.delete()
        true
    }

    private fun validateTenantIsolation(database: SQLiteDatabase, businessId: String) {
        businessScopedTables.forEach { table ->
            database.rawQuery("SELECT DISTINCT businessId FROM $table", null).use { cursor ->
                while (cursor.moveToNext()) {
                    require(cursor.getString(0) == businessId) {
                        "Backup contains records outside the selected business."
                    }
                }
            }
        }
    }

    private fun validateSqliteIntegrity(database: SQLiteDatabase) {
        val integrity = database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
            require(cursor.moveToFirst()) { "SQLite integrity check returned no result." }
            cursor.getString(0)
        }
        require(integrity.equals("ok", ignoreCase = true)) {
            "Backup database failed SQLite integrity validation."
        }
    }
}
