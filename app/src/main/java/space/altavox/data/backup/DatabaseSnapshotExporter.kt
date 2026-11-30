package space.altavox.data.backup

import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

/**
 * Produces a transactionally consistent SQLite snapshot without copying a live
 * database/WAL pair. The output must remain in app-private storage and be encrypted
 * before it is exported or uploaded.
 */
object DatabaseSnapshotExporter {
    fun export(
        database: SupportSQLiteDatabase,
        destination: File,
        privateStorageRoot: File
    ): File {
        val root = privateStorageRoot.canonicalFile
        val target = destination.canonicalFile
        require(target.path.startsWith(root.path + File.separator)) {
            "Database snapshots must be written inside app-private storage."
        }
        require(!target.exists()) { "Snapshot destination already exists." }
        val parent = target.parentFile ?: error("Snapshot destination has no parent directory.")
        require(parent.isDirectory || parent.mkdirs()) { "Unable to create snapshot directory." }

        val versionCursor = database.query("SELECT sqlite_version()")
        val sqliteVersion = versionCursor.use {
            require(it.moveToFirst()) { "SQLite version is unavailable." }
            it.getString(0)
        }
        require(sqliteVersion.split(".").take(3).map { it.toIntOrNull() ?: 0 }
            .let { parts ->
                val major = parts.getOrElse(0) { 0 }
                val minor = parts.getOrElse(1) { 0 }
                val patch = parts.getOrElse(2) { 0 }
                major > 3 || (major == 3 && (minor > 27 || (minor == 27 && patch >= 0)))
            }) {
            "This Android SQLite version does not support consistent VACUUM INTO snapshots."
        }

        val checkpoint = database.query("PRAGMA wal_checkpoint(FULL)")
        val busy = checkpoint.use {
            require(it.moveToFirst()) { "WAL checkpoint did not return a result." }
            it.getInt(0)
        }
        check(busy == 0) { "Database is busy; retry the backup after active writes finish." }

        // SQLite owns path quoting here. Canonical path validation above prevents
        // writing outside the private app directory; single quotes are escaped.
        val escapedPath = target.path.replace("'", "''")
        database.execSQL("VACUUM INTO '$escapedPath'")
        check(target.isFile && target.length() > 0L) { "SQLite did not create a valid snapshot." }
        return target
    }
}
