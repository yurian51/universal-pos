package space.altavox.ui.update

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.suspendCancellableCoroutine
import space.altavox.BuildConfig
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.AppReleaseInfo
import kotlin.coroutines.resume

data class PlayUpdateStatus(
    val isPlayUpdateAvailable: Boolean = false,
    val isDownloadedReadyToInstall: Boolean = false,
    val availableVersionCode: Int = 0,
    val updateInfo: AppUpdateInfo? = null
)

object AppUpdateCoordinator {
    private const val TAG = "AppUpdateCoordinator"

    tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    suspend fun queryPlayUpdateStatus(context: Context): PlayUpdateStatus {
        return runCatching {
            val manager = AppUpdateManagerFactory.create(context.applicationContext)
            suspendCancellableCoroutine { cont ->
                manager.appUpdateInfo
                    .addOnSuccessListener { info ->
                        if (!cont.isActive) return@addOnSuccessListener
                        val downloaded = info.installStatus() == InstallStatus.DOWNLOADED
                        val available = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
                            info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                        cont.resume(
                            PlayUpdateStatus(
                                isPlayUpdateAvailable = available,
                                isDownloadedReadyToInstall = downloaded,
                                availableVersionCode = info.availableVersionCode(),
                                updateInfo = info
                            )
                        )
                    }
                    .addOnFailureListener { error ->
                        Log.d(TAG, "Play In-App Update check unavailable: ${error.message}")
                        if (cont.isActive) {
                            cont.resume(PlayUpdateStatus())
                        }
                    }
            }
        }.getOrElse { error ->
            Log.d(TAG, "Play AppUpdateManager skipped: ${error.message}")
            PlayUpdateStatus()
        }
    }

    fun triggerUpdateAction(
        context: Context,
        releaseInfo: AppReleaseInfo?,
        playStatus: PlayUpdateStatus,
        playUpdateLauncher: ActivityResultLauncher<IntentSenderRequest>?,
        onStatusMessage: (String) -> Unit
    ) {
        if (playStatus.isDownloadedReadyToInstall) {
            runCatching {
                AppUpdateManagerFactory.create(context.applicationContext).completeUpdate()
            }.onFailure {
                onStatusMessage("Restart the app to finish installing the downloaded update.")
            }
            return
        }

        val info = playStatus.updateInfo
        val preferImmediate = releaseInfo?.isBelowMinimum(BuildConfig.VERSION_CODE) == true
        val chosenType = if (preferImmediate && info?.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) == true) {
            AppUpdateType.IMMEDIATE
        } else if (info?.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) == true) {
            AppUpdateType.FLEXIBLE
        } else if (info?.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) == true) {
            AppUpdateType.IMMEDIATE
        } else {
            null
        }

        if (playStatus.isPlayUpdateAvailable && info != null && chosenType != null && playUpdateLauncher != null) {
            val started = runCatching {
                val manager = AppUpdateManagerFactory.create(context.applicationContext)
                manager.startUpdateFlowForResult(
                    info,
                    playUpdateLauncher,
                    AppUpdateOptions.newBuilder(chosenType).build()
                )
            }.getOrDefault(false)
            if (started) return
        }

        openReleaseUrl(context, releaseInfo, onStatusMessage)
    }

    fun openReleaseUrl(
        context: Context,
        releaseInfo: AppReleaseInfo?,
        onStatusMessage: (String) -> Unit = {}
    ) {
        val targetUrl = releaseInfo?.resolveUpdateUrl()
            ?.takeIf { it.startsWith("https://") }
            ?: "https://play.google.com/store/apps/details?id=${AppBrand.PACKAGE_ID}"
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                if (context.findActivity() == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        }.onFailure { error ->
            Log.w(TAG, "Unable to open update URL $targetUrl", error)
            onStatusMessage("Open $targetUrl in a browser to download the latest build.")
        }
    }
}
