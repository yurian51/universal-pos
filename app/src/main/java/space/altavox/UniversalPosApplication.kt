package space.altavox

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import space.altavox.data.backup.DeviceBackupRestoreManager
import space.altavox.ui.components.CatalogImageLoaderFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class UniversalPosApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        if (DeviceBackupRestoreManager.hasPendingOrRollback(this)) {
            runCatching { DeviceBackupRestoreManager.installPendingRestore(this, Firebase.auth.currentUser?.uid) }
                .onFailure { error ->
                    Log.e("UniversalPosRestore", "Staged device restore could not be activated; existing database was preserved.", error)
                }
        }
    }

    override fun newImageLoader(): ImageLoader = CatalogImageLoaderFactory.create(this)

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        CatalogImageLoaderFactory.handleTrimMemory(this, level)
    }
}
