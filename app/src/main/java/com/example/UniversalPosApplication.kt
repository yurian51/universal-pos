package com.example

import android.app.Application
import android.util.Log
import com.example.data.backup.BusinessOperationalBackupManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class UniversalPosApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        BusinessOperationalBackupManager.applyPendingRestore(this)
            .onFailure { error ->
                Log.e("UniversalPosRestore", "Staged operational restore could not be activated; existing database was preserved.", error)
            }
    }
}
