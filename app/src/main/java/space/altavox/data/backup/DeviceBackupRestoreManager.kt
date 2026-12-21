package space.altavox.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import androidx.room.Room
import space.altavox.data.local.AppDatabase
import space.altavox.data.security.AndroidKeystoreVault
import space.altavox.data.security.PortableBackupArchive
import org.json.JSONObject
import java.io.File
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Stages and installs authenticated same-device or password-protected portable Room snapshots.
 * Installation is deferred until the next process start so no live Room handle
 * is replaced underneath ViewModels or repositories.
 */
object DeviceBackupRestoreManager {
    private const val DATABASE_NAME = "universal_pos_offline.db"
    const val EXPECTED_SCHEMA_VERSION = space.altavox.data.local.APP_DATABASE_VERSION
    const val MIN_RESTORABLE_SCHEMA_VERSION = 12
    private const val LEGACY_RESTORE_PACKAGE_VERSION = 1
    private const val RESTORE_PACKAGE_VERSION = 2
    private const val ENVELOPE_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val DEK_LENGTH_BYTES = 32
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8
    private const val STREAM_CHUNK_BYTES = 8 * 1024
    private const val PENDING_NAME = "pending-device-restore.pkg"
    private const val ROLLBACK_NAME = "universal_pos_offline.pre-restore.db"
    private const val SCHEDULED_BACKUPS_DIR = "device-operational-backups"
    private val REQUIRED_TABLES = setOf(
        "cached_products", "cached_customers", "offline_sale_queue",
        "offline_expense_queue", "parked_carts", "outbox_events",
        "simulation_scenarios", "bi_csv_datasets", "service_orders",
        "products", "room_master_table"
    )

    @Volatile
    private var expectedRoomIdentityHash: String? = null

    data class VerifiedBackupSummary(
        val schemaVersion: Int,
        val payloadBytes: Int,
        val sha256Short: String
    )

    data class BackupHealthSnapshot(
        val scheduledCount: Int,
        val latestBackupEpochMs: Long?,
        val latestBackupSizeBytes: Long,
        val hasPendingRestore: Boolean,
        val hasRollbackAvailable: Boolean,
        val integrityStatus: String
    )

    data class DatabaseRestorePreview(
        val schemaVersion: Int,
        val payloadBytes: Int,
        val sha256Short: String,
        val productsCount: Int,
        val customersCount: Int,
        val offlineSalesPendingCount: Int,
        val paperProductsCount: Int,
        val trustCasesCount: Int,
        val isCompatible: Boolean
    )

    fun verifySameDeviceEnvelope(
        context: Context,
        encryptedEnvelope: String,
        ownerUid: String
    ): Result<VerifiedBackupSummary> = runCatching {
        require(encryptedEnvelope.length <= 180 * 1024 * 1024) { "Backup envelope exceeds the supported 180 MiB limit." }
        val metadata = JSONObject(encryptedEnvelope)
        require(metadata.optString("businessId") == PortableBackupArchive.ownerScopeId(ownerUid)) {
            "Backup belongs to a different account."
        }
        val base64Payload = AndroidKeystoreVault.unsealBackupEnvelope(encryptedEnvelope).getOrThrow()
        val bytes = Base64.decode(base64Payload, Base64.DEFAULT)
        verifyRawDatabaseBytes(context, bytes)
    }

    fun previewSameDeviceEnvelope(
        context: Context,
        encryptedEnvelope: String,
        ownerUid: String
    ): Result<DatabaseRestorePreview> = runCatching {
        require(ownerUid.isNotBlank()) { "Sign in to the account that created this backup." }
        require(encryptedEnvelope.length <= 180 * 1024 * 1024) { "Backup envelope exceeds the supported 180 MiB limit." }
        val metadata = JSONObject(encryptedEnvelope)
        require(metadata.optString("businessId") == PortableBackupArchive.ownerScopeId(ownerUid)) {
            "Backup belongs to a different account."
        }
        val base64Payload = AndroidKeystoreVault.unsealBackupEnvelope(encryptedEnvelope).getOrThrow()
        val bytes = Base64.decode(base64Payload, Base64.DEFAULT)
        try {
            previewRawDatabaseBytes(context, bytes)
        } finally {
            bytes.fill(0)
        }
    }

    private fun previewRawDatabaseBytes(context: Context, bytes: ByteArray): DatabaseRestorePreview {
        require(bytes.isNotEmpty() && bytes.size <= 128 * 1024 * 1024) {
            "Backup database is empty or exceeds the supported 128 MiB limit."
        }
        val tempFile = File(context.noBackupFilesDir, "preview-backup-${UUID.randomUUID()}.db")
        return try {
            FileOutputStream(tempFile).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            val database = SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    require(cursor.moveToFirst() && cursor.getString(0) == "ok") {
                        "SQLite integrity check failed."
                    }
                }
                val backupVersion = database.rawQuery("PRAGMA user_version", null).use { cursor ->
                    require(cursor.moveToFirst()) { "Backup schema version is unavailable." }
                    cursor.getInt(0)
                }
                val actualTables = mutableSetOf<String>()
                database.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table'",
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) actualTables += cursor.getString(0)
                }
                val isCompatible = backupVersion in MIN_RESTORABLE_SCHEMA_VERSION..EXPECTED_SCHEMA_VERSION
                if (isCompatible) {
                    require(actualTables.containsAll(REQUIRED_TABLES)) {
                        "Backup is missing one or more required POS tables."
                    }
                    val expectedIdentity = if (backupVersion == EXPECTED_SCHEMA_VERSION) {
                        resolveExpectedRoomIdentityHash(context)
                    } else {
                        null
                    }
                    database.rawQuery(
                        "SELECT identity_hash FROM room_master_table WHERE id = 42",
                        null
                    ).use { cursor ->
                        require(cursor.moveToFirst() && cursor.getString(0).isNotBlank()) {
                            "Backup Room identity hash is missing."
                        }
                        require(expectedIdentity == null || cursor.getString(0) == expectedIdentity) {
                            "Backup Room identity hash does not match this application schema."
                        }
                    }
                } else {
                    require(actualTables.containsAll(setOf("room_master_table", "cached_products", "cached_customers"))) {
                        "Backup is missing core POS tables."
                    }
                }
                val digestShort = MessageDigest.getInstance("SHA-256").digest(bytes)
                    .take(6).joinToString("") { "%02x".format(it.toInt() and 0xff) }
                val productsCount = if ("cached_products" in actualTables) {
                    querySingleInt(database, "SELECT COUNT(*) FROM `cached_products`")
                } else 0
                val customersCount = if ("cached_customers" in actualTables) {
                    querySingleInt(database, "SELECT COUNT(*) FROM `cached_customers`")
                } else 0
                val offlineSalesPendingCount = if ("offline_sale_queue" in actualTables) {
                    querySingleInt(
                        database,
                        "SELECT COUNT(*) FROM `offline_sale_queue` WHERE `syncStatus` NOT IN (?, ?)",
                        arrayOf("SYNCHRONIZED", "VERIFIED")
                    )
                } else 0
                val paperProductsCount = if ("paper_products" in actualTables) {
                    querySingleInt(database, "SELECT COUNT(*) FROM `paper_products`")
                } else 0
                val trustKycCount = if ("trust_kyc_cases" in actualTables) {
                    querySingleInt(database, "SELECT COUNT(*) FROM `trust_kyc_cases`")
                } else 0
                val trustKybCount = if ("trust_kyb_cases" in actualTables) {
                    querySingleInt(database, "SELECT COUNT(*) FROM `trust_kyb_cases`")
                } else 0
                DatabaseRestorePreview(
                    schemaVersion = backupVersion,
                    payloadBytes = bytes.size,
                    sha256Short = digestShort,
                    productsCount = productsCount,
                    customersCount = customersCount,
                    offlineSalesPendingCount = offlineSalesPendingCount,
                    paperProductsCount = paperProductsCount,
                    trustCasesCount = trustKycCount + trustKybCount,
                    isCompatible = isCompatible
                )
            } finally {
                database.close()
            }
        } finally {
            tempFile.delete()
            listOf("-wal", "-shm", "-journal").forEach { suffix ->
                File(context.noBackupFilesDir, "${tempFile.name}$suffix").delete()
            }
        }
    }

    private fun querySingleInt(
        database: SQLiteDatabase,
        sql: String,
        selectionArgs: Array<String>? = null
    ): Int = database.rawQuery(sql, selectionArgs).use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }

    fun verifyPortableBackupArchive(
        context: Context,
        archive: ByteArray,
        password: CharArray,
        ownerUid: String
    ): Result<VerifiedBackupSummary> = runCatching {
        require(archive.size in 1..(128 * 1024 * 1024 + 4096)) {
            "Portable backup archive exceeds the supported size limit."
        }
        val ownerScope = PortableBackupArchive.ownerScopeId(ownerUid)
        val restored = PortableBackupArchive.open(
            archive = archive,
            expectedBusinessId = ownerScope,
            supportedSchemaVersion = EXPECTED_SCHEMA_VERSION,
            password = password
        )
        try {
            verifyRawDatabaseBytes(context, restored.payload)
        } finally {
            restored.payload.fill(0)
        }
    }

    private fun verifyRawDatabaseBytes(context: Context, bytes: ByteArray): VerifiedBackupSummary {
        require(bytes.isNotEmpty() && bytes.size <= 128 * 1024 * 1024) {
            "Backup database is empty or exceeds the supported 128 MiB limit."
        }
        val tempFile = File(context.noBackupFilesDir, "verify-backup-${UUID.randomUUID()}.db")
        return try {
            FileOutputStream(tempFile).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            validateDatabase(context, tempFile)
            val version = SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("PRAGMA user_version", null).use { cursor ->
                    require(cursor.moveToFirst()) { "Backup schema version is unavailable." }
                    cursor.getInt(0)
                }
            }
            val digestShort = MessageDigest.getInstance("SHA-256").digest(bytes)
                .take(6).joinToString("") { "%02x".format(it.toInt() and 0xff) }
            VerifiedBackupSummary(
                schemaVersion = version,
                payloadBytes = bytes.size,
                sha256Short = digestShort
            )
        } finally {
            tempFile.delete()
        }
    }

    fun stageRestore(context: Context, encryptedEnvelope: String, ownerUid: String): Result<File> = runCatching {
        require(encryptedEnvelope.length <= 180 * 1024 * 1024) { "Backup envelope exceeds the supported 180 MiB limit." }
        val metadata = JSONObject(encryptedEnvelope)
        require(metadata.optString("businessId") == PortableBackupArchive.ownerScopeId(ownerUid)) {
            "Backup belongs to a different account."
        }
        val base64Payload = AndroidKeystoreVault.unsealBackupEnvelope(encryptedEnvelope).getOrThrow()
        val bytes = Base64.decode(base64Payload, Base64.DEFAULT)
        require(bytes.isNotEmpty()) { "Backup database is empty." }
        require(bytes.size <= 128 * 1024 * 1024) { "Backup exceeds the supported 128 MiB restore limit." }

        stageDatabaseBytes(context, bytes, PortableBackupArchive.ownerScopeId(ownerUid))
    }

    fun stagePortableRestore(
        context: Context,
        archive: ByteArray,
        password: CharArray,
        ownerUid: String
    ): Result<File> = runCatching {
        require(archive.size in 1..(128 * 1024 * 1024 + 4096)) {
            "Portable backup archive exceeds the supported size limit."
        }
        val ownerScope = PortableBackupArchive.ownerScopeId(ownerUid)
        val restored = PortableBackupArchive.open(
            archive = archive,
            expectedBusinessId = ownerScope,
            supportedSchemaVersion = EXPECTED_SCHEMA_VERSION,
            password = password
        )
        stageDatabaseBytes(context, restored.payload, ownerScope)
    }

    @Synchronized
    private fun stageDatabaseBytes(context: Context, bytes: ByteArray, ownerScope: String): File {
        require(bytes.isNotEmpty() && bytes.size <= 128 * 1024 * 1024) {
            "Backup database is empty or exceeds the supported 128 MiB limit."
        }
        val pending = File(context.noBackupFilesDir, PENDING_NAME)
        val candidate = File(context.noBackupFilesDir, "$PENDING_NAME.validate")
        val packageTemp = File(context.noBackupFilesDir, "$PENDING_NAME.tmp")

        try {
            FileOutputStream(candidate).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            validateDatabase(context, candidate)

            val random = SecureRandom()
            val dek = ByteArray(DEK_LENGTH_BYTES).also(random::nextBytes)
            try {
                val wrappedDek = AndroidKeystoreVault.encrypt(Base64.encodeToString(dek, Base64.NO_WRAP))
                val iv = ByteArray(GCM_IV_LENGTH_BYTES).also(random::nextBytes)
                val checksum = MessageDigest.getInstance("SHA-256").digest(bytes)
                val cipher = Cipher.getInstance(ENVELOPE_TRANSFORMATION).apply {
                    init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
                    updateAAD(ownerScope.toByteArray(Charsets.UTF_8))
                }
                val ciphertextSize = bytes.size + GCM_TAG_LENGTH_BYTES

                FileOutputStream(packageTemp).use { fileOutput ->
                    DataOutputStream(fileOutput).use { output ->
                        output.writeUTF(ownerScope)
                        output.writeInt(RESTORE_PACKAGE_VERSION)
                        output.writeUTF(wrappedDek)
                        output.writeInt(iv.size)
                        output.write(iv)
                        output.writeInt(checksum.size)
                        output.write(checksum)
                        output.writeInt(bytes.size)
                        output.writeInt(ciphertextSize)
                        var offset = 0
                        while (offset < bytes.size) {
                            val chunk = minOf(STREAM_CHUNK_BYTES, bytes.size - offset)
                            val encrypted = cipher.update(bytes, offset, chunk)
                            if (encrypted != null && encrypted.isNotEmpty()) {
                                output.write(encrypted)
                            }
                            offset += chunk
                        }
                        val finalBlock = cipher.doFinal()
                        if (finalBlock.isNotEmpty()) {
                            output.write(finalBlock)
                        }
                        output.flush()
                        fileOutput.fd.sync()
                    }
                }
            } finally {
                dek.fill(0)
            }

            if (pending.exists()) check(pending.delete()) {
                "Unable to replace the previous staged restore package."
            }
            check(packageTemp.renameTo(pending)) {
                "Unable to atomically stage the validated restore package."
            }
            return pending
        } finally {
            candidate.delete()
            packageTemp.delete()
        }
    }

    fun getBackupHealthSnapshot(context: Context): BackupHealthSnapshot {
        val directory = File(context.noBackupFilesDir, SCHEDULED_BACKUPS_DIR)
        val snapshots = directory.listFiles { file ->
            file.isFile && file.name.endsWith(".upos.enc")
        }.orEmpty().sortedByDescending(File::lastModified)
        val latest = snapshots.firstOrNull()
        val hasPendingRestore = File(context.noBackupFilesDir, PENDING_NAME).isFile
        val hasRollbackAvailable = context.getDatabasePath(DATABASE_NAME).parentFile
            ?.let { File(it, ROLLBACK_NAME).exists() } == true
        val integrityStatus = when {
            hasPendingRestore -> "STAGED_RESTORE_PENDING"
            snapshots.isNotEmpty() -> "HEALTHY"
            else -> "NO_BACKUPS"
        }
        return BackupHealthSnapshot(
            scheduledCount = snapshots.size,
            latestBackupEpochMs = latest?.lastModified()?.takeIf { it > 0L },
            latestBackupSizeBytes = latest?.length() ?: 0L,
            hasPendingRestore = hasPendingRestore,
            hasRollbackAvailable = hasRollbackAvailable,
            integrityStatus = integrityStatus
        )
    }

    fun previewLatestScheduledBackup(context: Context, ownerUid: String): Result<DatabaseRestorePreview> = runCatching {
        val directory = File(context.noBackupFilesDir, SCHEDULED_BACKUPS_DIR)
        val candidates = directory.listFiles { file ->
            file.isFile && file.name.endsWith(".upos.enc")
        }.orEmpty().sortedByDescending(File::lastModified)
        require(candidates.isNotEmpty()) { "No scheduled device backup is available on this device." }

        var lastFailure: Throwable? = null
        var firstIncompatible: DatabaseRestorePreview? = null
        for (candidate in candidates) {
            val attempt = runCatching {
                require(candidate.length() in 1..(180L * 1024L * 1024L)) {
                    "Scheduled backup envelope exceeds the supported size limit."
                }
                previewSameDeviceEnvelope(context, candidate.readText(Charsets.UTF_8), ownerUid).getOrThrow()
            }
            if (attempt.isSuccess) {
                val preview = attempt.getOrThrow()
                if (preview.isCompatible) return@runCatching preview
                if (firstIncompatible == null) firstIncompatible = preview
            } else {
                lastFailure = attempt.exceptionOrNull()
            }
        }
        firstIncompatible ?: throw lastFailure ?: IllegalStateException("No valid scheduled device backup could be inspected.")
    }

    fun stageLatestScheduledBackup(context: Context, ownerUid: String): Result<File> = runCatching {
        val directory = File(context.noBackupFilesDir, SCHEDULED_BACKUPS_DIR)
        val candidates = directory.listFiles { file ->
            file.isFile && file.name.endsWith(".upos.enc")
        }.orEmpty().sortedByDescending(File::lastModified)
        require(candidates.isNotEmpty()) { "No scheduled device backup is available on this device." }

        var lastFailure: Throwable? = null
        for (candidate in candidates) {
            val attempt = runCatching {
                require(candidate.length() in 1..(180L * 1024L * 1024L)) {
                    "Scheduled backup envelope exceeds the supported size limit."
                }
                stageRestore(context, candidate.readText(Charsets.UTF_8), ownerUid).getOrThrow()
            }
            if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
            lastFailure = attempt.exceptionOrNull()
        }
        throw lastFailure ?: IllegalStateException("No valid scheduled device backup could be restored.")
    }

    fun hasPendingOrRollback(context: Context): Boolean {
        val pending = File(context.noBackupFilesDir, PENDING_NAME)
        val database = context.getDatabasePath(DATABASE_NAME)
        val rollback = database.parentFile?.let { File(it, ROLLBACK_NAME) }
        return pending.isFile || (rollback?.exists() == true && !database.exists())
    }

    /**
     * Must be called from Application.onCreate before any code opens Room.
     * Returns false when no restore is waiting.
     */
    @Synchronized
    fun installPendingRestore(context: Context, ownerUid: String?): Boolean {
        val pending = File(context.noBackupFilesDir, PENDING_NAME)
        val database = context.getDatabasePath(DATABASE_NAME)
        val parent = database.parentFile ?: error("Database directory is unavailable.")
        val rollback = File(parent, ROLLBACK_NAME)
        if (!pending.isFile && !(rollback.exists() && !database.exists())) return false
        check(parent.isDirectory || parent.mkdirs()) { "Unable to access database directory." }
        val replacement = File(parent, "$DATABASE_NAME.restore-tmp")

        // Recover an interrupted prior install before attempting another restore.
        if (!database.exists() && rollback.exists()) {
            check(rollback.renameTo(database)) {
                "The previous database could not be recovered after an interrupted restore."
            }
        }
        if (!pending.isFile) return false
        require(!ownerUid.isNullOrBlank()) {
            "Sign in to the account that owns this staged backup before restoring it."
        }
        val expectedOwnerScope = PortableBackupArchive.ownerScopeId(ownerUid)

        return try {
            try {
                DataInputStream(FileInputStream(pending)).use { input ->
                    val stagedOwnerScope = input.readUTF()
                    require(stagedOwnerScope == expectedOwnerScope) {
                        "Staged backup belongs to a different account; current database was not changed."
                    }
                    when (input.readInt()) {
                        LEGACY_RESTORE_PACKAGE_VERSION -> unpackLegacyRestorePackage(input, replacement)
                        RESTORE_PACKAGE_VERSION -> unpackEncryptedRestorePackage(input, stagedOwnerScope, replacement)
                        else -> throw IllegalArgumentException("Unsupported staged restore package version.")
                    }
                }
            } catch (error: IllegalArgumentException) {
                throw error
            } catch (error: GeneralSecurityException) {
                throw IllegalArgumentException("Staged restore package authentication failed.", error)
            } catch (error: IOException) {
                throw IllegalArgumentException("Staged restore package is unreadable or corrupted.", error)
            }
            validateDatabase(context, replacement)

            if (rollback.exists()) check(rollback.delete()) { "Unable to clear old restore rollback file." }
            val hadDatabase = database.exists()
            if (hadDatabase) {
                checkpointExistingDatabase(database)
                listOf("-wal", "-shm", "-journal").forEach { suffix ->
                    File(parent, "$DATABASE_NAME$suffix").delete()
                }
                check(database.renameTo(rollback)) {
                    "Unable to preserve the current database before restore."
                }
            }

            return try {
                check(replacement.renameTo(database)) { "Unable to install the restored database." }
                validateDatabase(context, database)
                check(pending.delete()) { "Restore was installed but the staging package could not be removed." }
                true
            } catch (error: Exception) {
                database.delete()
                if (hadDatabase && rollback.exists()) {
                    check(rollback.renameTo(database)) {
                        "Restore failed and the previous database could not be recovered."
                    }
                }
                throw error
            }
        } finally {
            replacement.delete()
        }
    }

    private fun unpackLegacyRestorePackage(input: DataInputStream, replacement: File) {
        val checksumSize = input.readInt()
        require(checksumSize == 32) { "Staged restore checksum is invalid." }
        val expectedChecksum = ByteArray(checksumSize).also(input::readFully)
        val payloadSize = input.readInt()
        require(payloadSize in 1..(128 * 1024 * 1024)) {
            "Staged database payload is empty or exceeds the supported size limit."
        }
        val digest = MessageDigest.getInstance("SHA-256")
        FileOutputStream(replacement).use { output ->
            val buffer = ByteArray(STREAM_CHUNK_BYTES)
            var remaining = payloadSize
            while (remaining > 0) {
                val count = input.read(buffer, 0, minOf(buffer.size, remaining))
                require(count > 0) { "Staged restore package is truncated." }
                output.write(buffer, 0, count)
                digest.update(buffer, 0, count)
                remaining -= count
            }
            output.fd.sync()
        }
        require(MessageDigest.isEqual(expectedChecksum, digest.digest())) {
            "Staged restore package checksum mismatch."
        }
        require(input.read() == -1) { "Staged restore package contains unexpected trailing bytes." }
    }

    private fun unpackEncryptedRestorePackage(
        input: DataInputStream,
        ownerScope: String,
        replacement: File
    ) {
        val wrappedDek = input.readUTF()
        require(wrappedDek.length in 1..4096) { "Staged restore key envelope is invalid." }
        val ivSize = input.readInt()
        require(ivSize == GCM_IV_LENGTH_BYTES) { "Staged restore IV is invalid." }
        val iv = ByteArray(ivSize).also(input::readFully)
        val checksumSize = input.readInt()
        require(checksumSize == 32) { "Staged restore checksum is invalid." }
        val expectedChecksum = ByteArray(checksumSize).also(input::readFully)
        val payloadSize = input.readInt()
        require(payloadSize in 1..(128 * 1024 * 1024)) {
            "Staged database payload is empty or exceeds the supported size limit."
        }
        val ciphertextSize = input.readInt()
        require(ciphertextSize == payloadSize + GCM_TAG_LENGTH_BYTES) {
            "Staged restore ciphertext size is invalid."
        }
        val dek = Base64.decode(AndroidKeystoreVault.decrypt(wrappedDek), Base64.NO_WRAP)
        try {
            require(dek.size == DEK_LENGTH_BYTES) { "Staged restore key is invalid." }
            val cipher = Cipher.getInstance(ENVELOPE_TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
                updateAAD(ownerScope.toByteArray(Charsets.UTF_8))
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var writtenBytes = 0
            FileOutputStream(replacement).use { output ->
                val buffer = ByteArray(STREAM_CHUNK_BYTES)
                var remaining = ciphertextSize
                while (remaining > 0) {
                    val count = input.read(buffer, 0, minOf(buffer.size, remaining))
                    require(count > 0) { "Staged restore package is truncated." }
                    val plainChunk = cipher.update(buffer, 0, count)
                    if (plainChunk != null && plainChunk.isNotEmpty()) {
                        output.write(plainChunk)
                        digest.update(plainChunk)
                        writtenBytes += plainChunk.size
                    }
                    remaining -= count
                }
                val finalBlock = cipher.doFinal()
                if (finalBlock.isNotEmpty()) {
                    output.write(finalBlock)
                    digest.update(finalBlock)
                    writtenBytes += finalBlock.size
                }
                output.fd.sync()
            }
            require(writtenBytes == payloadSize) { "Staged restore payload length mismatch." }
            require(MessageDigest.isEqual(expectedChecksum, digest.digest())) {
                "Staged restore package checksum mismatch."
            }
            require(input.read() == -1) { "Staged restore package contains unexpected trailing bytes." }
        } finally {
            dek.fill(0)
        }
    }

    private fun checkpointExistingDatabase(file: File) {
        val current = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            current.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { cursor ->
                require(cursor.moveToFirst()) {
                    "Current database WAL checkpoint returned no status."
                }
                val busy = cursor.getInt(0)
                val logFrames = cursor.getInt(1)
                val checkpointedFrames = cursor.getInt(2)
                require(busy == 0 && (logFrames < 0 || checkpointedFrames >= logFrames)) {
                    "Current database is busy; restore cannot safely replace it yet."
                }
            }
        } finally {
            current.close()
        }
    }


    private fun resolveExpectedRoomIdentityHash(context: Context): String {
        expectedRoomIdentityHash?.let { return it }
        return synchronized(this) {
            expectedRoomIdentityHash?.let { return@synchronized it }
            val temporaryName = "upos-room-schema-${UUID.randomUUID()}.db"
            val schemaDatabase = Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                temporaryName
            )
                .allowMainThreadQueries()
                .build()
            try {
                val identity = schemaDatabase.openHelper.readableDatabase.query(
                    "SELECT identity_hash FROM room_master_table WHERE id = 42"
                ).use { cursor ->
                    require(cursor.moveToFirst()) { "Current Room schema identity is unavailable." }
                    cursor.getString(0)
                }
                expectedRoomIdentityHash = identity
                identity
            } finally {
                schemaDatabase.close()
                context.deleteDatabase(temporaryName)
            }
        }
    }

    private fun validateDatabase(context: Context, file: File) {
        require(file.isFile && file.length() > 0L) { "Backup database file is missing or empty." }
        val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                require(cursor.moveToFirst() && cursor.getString(0) == "ok") {
                    "SQLite integrity check failed."
                }
            }
            val backupVersion = database.rawQuery("PRAGMA user_version", null).use { cursor ->
                require(cursor.moveToFirst()) { "Backup schema version is unavailable." }
                cursor.getInt(0)
            }
            require(backupVersion in MIN_RESTORABLE_SCHEMA_VERSION..EXPECTED_SCHEMA_VERSION) {
                "Backup schema does not match this app version."
            }
            val requiredTables = REQUIRED_TABLES
            // Older backups carry an older identity hash; Room migrates and re-validates them on first open.
            val expectedIdentity = if (backupVersion == EXPECTED_SCHEMA_VERSION) {
                resolveExpectedRoomIdentityHash(context)
            } else {
                null
            }
            database.rawQuery(
                "SELECT identity_hash FROM room_master_table WHERE id = 42",
                null
            ).use { cursor ->
                require(cursor.moveToFirst() && cursor.getString(0).isNotBlank()) {
                    "Backup Room identity hash is missing."
                }
                require(expectedIdentity == null || cursor.getString(0) == expectedIdentity) {
                    "Backup Room identity hash does not match this application schema."
                }
            }
            val actualTables = mutableSetOf<String>()
            database.rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table'",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) actualTables += cursor.getString(0)
            }
            require(actualTables.containsAll(requiredTables)) {
                "Backup is missing one or more required POS tables."
            }
        } finally {
            database.close()
        }
    }
}
