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
                Log.e("UniversalPOS", "Pending device restore was not installed; existing database was preserved when possible.", error)
            }
    }
}
