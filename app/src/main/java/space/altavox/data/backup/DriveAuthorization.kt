package space.altavox.data.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

sealed interface DriveAuthorizationOutcome {
    data class Granted(val accessToken: String) : DriveAuthorizationOutcome
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthorizationOutcome
}

suspend fun requestDriveFileAuthorization(context: Context): DriveAuthorizationOutcome {
    val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
        .build()
    val result = Identity.getAuthorizationClient(context).authorize(request).await()
    return result.toOutcome()
}

fun accessTokenFromConsentResult(context: Context, data: Intent?): Result<String> = runCatching {
    val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
    requireNotNull(result.accessToken) { "Drive authorization returned no access token" }
}

private fun AuthorizationResult.toOutcome(): DriveAuthorizationOutcome {
    val consentIntent = pendingIntent
    return if (hasResolution() && consentIntent != null) {
        DriveAuthorizationOutcome.NeedsConsent(consentIntent)
    } else {
        DriveAuthorizationOutcome.Granted(requireNotNull(accessToken) { "Drive authorization returned no access token" })
    }
}
