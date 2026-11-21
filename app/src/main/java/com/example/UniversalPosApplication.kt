package com.example

import android.app.Application
import android.util.Log
import com.example.data.backup.DeviceBackupRestoreManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class UniversalPosApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { DeviceBackupRestoreManager.installPendingRestore(this) }
            .onFailure { error ->
                Log.e("UniversalPosRestore", "Staged device restore could not be activated; existing database was preserved.", error)
            }
    }
}
