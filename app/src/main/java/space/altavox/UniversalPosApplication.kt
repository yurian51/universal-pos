package space.altavox

import android.app.Application
import android.util.Log
import space.altavox.data.backup.DeviceBackupRestoreManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class UniversalPosApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (DeviceBackupRestoreManager.hasPendingOrRollback(this)) {
            runCatching { DeviceBackupRestoreManager.installPendingRestore(this, Firebase.auth.currentUser?.uid) }
                .onFailure { error ->
                    Log.e("UniversalPosRestore", "Staged device restore could not be activated; existing database was preserved.", error)
                }
        }
    }
}
