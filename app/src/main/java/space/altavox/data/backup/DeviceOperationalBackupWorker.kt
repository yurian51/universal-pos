package space.altavox.data.backup

import android.util.Base64
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import space.altavox.data.local.AppDatabase
import space.altavox.data.security.AndroidKeystoreVault
import space.altavox.data.security.PortableBackupArchive
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Scheduled same-device operational backup of the local Room database.
 *
 * This does NOT export Firestore/cloud business records and is not a cross-device
 * recovery artifact. The archive is encrypted with this device's Android Keystore
 * key. Portable, password-protected export is handled separately.
 */
class DeviceOperationalBackupWorker(
    appContext: android.content.Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val backupDirectory = File(applicationContext.noBackupFilesDir, "device-operational-backups")
        val snapshot = File(backupDirectory, "snapshot-${id}.db")
        val encryptedTemp = File(backupDirectory, "backup-${id}.tmp")
        return try {
            if (!AndroidKeystoreVault.isKeyHardwareBacked()) return Result.failure()
            val ownerUid = Firebase.auth.currentUser?.uid ?: return Result.success()
            check(backupDirectory.isDirectory || backupDirectory.mkdirs()) {
                "Unable to create private backup directory."
            }

            if (snapshot.exists()) check(snapshot.delete()) { "Unable to clear an interrupted snapshot attempt." }
            val database = AppDatabase.getInstance(applicationContext)
            DatabaseSnapshotExporter.export(
                database = database.openHelper.writableDatabase,
                destination = snapshot,
                privateStorageRoot = applicationContext.noBackupFilesDir
            )

            if (snapshot.length() !in 1..(128L * 1024L * 1024L)) return Result.failure()
            val payloadBase64 = Base64.encodeToString(snapshot.readBytes(), Base64.NO_WRAP)
            val envelope = AndroidKeystoreVault.sealBackupEnvelope(
                businessId = PortableBackupArchive.ownerScopeId(ownerUid),
                businessName = "This device - local operational data",
                jsonPayload = payloadBase64
            )
            DeviceBackupRestoreManager.verifySameDeviceEnvelope(applicationContext, envelope, ownerUid).getOrThrow()
            FileOutputStream(encryptedTemp).use { output ->
                output.write(envelope.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }

            val finalFile = File(backupDirectory, "device-${System.currentTimeMillis()}.upos.enc")
            check(encryptedTemp.renameTo(finalFile)) { "Unable to finalize encrypted backup file." }
            pruneOldBackups(backupDirectory, inputData.getInt(KEY_RETENTION_COUNT, DEFAULT_RETENTION))
            Result.success()
        } catch (error: Exception) {
            Log.e("UniversalPOSBackup", "Scheduled device backup failed.", error)
            if (runAttemptCount >= 4) Result.failure() else Result.retry()
        } finally {
            snapshot.delete()
            encryptedTemp.delete()
        }
    }

    private fun pruneOldBackups(directory: File, requestedRetention: Int) {
        val retention = requestedRetention.coerceIn(1, 30)
        directory.listFiles { file -> file.isFile && file.name.endsWith(".upos.enc") }
            .orEmpty()
            .sortedByDescending(File::lastModified)
            .drop(retention)
            .forEach(File::delete)
    }

    companion object {
        const val KEY_RETENTION_COUNT = "retention_count"
        const val DEFAULT_RETENTION = 7
    }
}

object DeviceOperationalBackupScheduler {
    private const val UNIQUE_WORK_NAME = "universal-pos-device-operational-backup"

    fun schedule(context: android.content.Context, retentionCount: Int = 7) {
        require(retentionCount in 1..30) { "Backup retention must be between 1 and 30." }
        require(AndroidKeystoreVault.isKeyHardwareBacked()) {
            "Automatic backup requires a hardware-backed Android Keystore on this device."
        }
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<DeviceOperationalBackupWorker>(
            24, TimeUnit.HOURS,
            6, TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .setInputData(
                androidx.work.workDataOf(
                    DeviceOperationalBackupWorker.KEY_RETENTION_COUNT to retentionCount
                )
            )
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: android.content.Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
