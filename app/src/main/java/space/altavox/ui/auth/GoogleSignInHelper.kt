package space.altavox.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "UniversalPosAuth"

@android.annotation.SuppressLint("DiscouragedApi")
private fun resolveDefaultWebClientId(context: Context): String? = try {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId == 0) null else context.getString(resId).takeIf { it.isNotBlank() }
} catch (_: Exception) {
    null
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(context, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                Firebase.auth.signInWithCredential(authCredential).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activity = context.findActivity()
                ?: throw IllegalStateException("Activity context required for interactive sign-in")
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                Firebase.auth.signInWithCredential(authCredential).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

fun reauthenticateWithGoogle(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onReauthSuccess: () -> Unit,
    onReauthError: (String) -> Unit
) {
    val user = Firebase.auth.currentUser
    if (user == null) {
        onReauthError("No active authenticated session found.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onReauthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activity = context.findActivity()
                ?: throw IllegalStateException("Activity context required for secondary verification")
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                user.reauthenticate(authCredential).await()
                onReauthSuccess()
            } else {
                onReauthError("Unexpected credential returned during verification.")
            }
        } catch (e: GetCredentialCancellationException) {
            onReauthError("Verification cancelled by user.")
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Secondary Google re-authentication failed", e)
            onReauthError(e.localizedMessage ?: "Secondary verification failed")
        }
    }
}

fun reauthenticateWithOAuthProvider(
    context: Context,
    provider: FederatedAuthProvider,
    scope: CoroutineScope,
    onReauthSuccess: () -> Unit,
    onReauthError: (String) -> Unit
) {
    val user = Firebase.auth.currentUser
    if (user == null) {
        onReauthError("No active authenticated session found.")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onReauthError("Activity context required for ${provider.displayName} verification.")
        return
    }

    scope.launch {
        try {
            user.startActivityForReauthenticateWithProvider(
                activity,
                buildFirebaseOAuthProvider(provider)
            ).await()
            onReauthSuccess()
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Secondary ${provider.displayName} re-authentication failed", e)
            onReauthError(resolveFirebaseAuthErrorMessage(e, provider.displayName))
        }
    }
}

fun linkGoogleProvider(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onLinkSuccess: () -> Unit,
    onLinkError: (String) -> Unit
) {
    val user = Firebase.auth.currentUser
    if (user == null) {
        onLinkError("No active authenticated session found.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onLinkError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onLinkError("Activity context required to link Google Sign-In.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                user.linkWithCredential(authCredential).await()
                onLinkSuccess()
            } else {
                onLinkError("Unexpected credential type received while linking Google.")
            }
        } catch (e: GetCredentialCancellationException) {
            onLinkError("Google account linking was cancelled.")
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google account linking failed", e)
            onLinkError(resolveFirebaseAuthErrorMessage(e, "Google"))
        }
    }
}

fun linkOAuthProvider(
    context: Context,
    provider: FederatedAuthProvider,
    scope: CoroutineScope,
    onLinkSuccess: () -> Unit,
    onLinkError: (String) -> Unit
) {
    val user = Firebase.auth.currentUser
    if (user == null) {
        onLinkError("No active authenticated session found.")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onLinkError("Activity context required to link ${provider.displayName}.")
        return
    }

    scope.launch {
        try {
            user.startActivityForLinkWithProvider(
                activity,
                buildFirebaseOAuthProvider(provider)
            ).await()
            onLinkSuccess()
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "${provider.displayName} account linking failed", e)
            onLinkError(resolveFirebaseAuthErrorMessage(e, provider.displayName))
        }
    }
}

fun unlinkAuthProvider(
    providerId: String,
    scope: CoroutineScope,
    onUnlinkSuccess: () -> Unit,
    onUnlinkError: (String) -> Unit
) {
    val user = Firebase.auth.currentUser
    if (user == null) {
        onUnlinkError("No active authenticated session found.")
        return
    }
    val linkedNonFirebaseCount = user.providerData.count { it.providerId != "firebase" }
    if (linkedNonFirebaseCount <= 1) {
        onUnlinkError("Keep at least one linked sign-in method so you do not lose access to your workspace.")
        return
    }
    scope.launch {
        try {
            user.unlink(providerId).await()
            onUnlinkSuccess()
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Failed to unlink provider $providerId", e)
            onUnlinkError(e.localizedMessage ?: "Could not unlink sign-in provider.")
        }
    }
}

suspend fun reauthenticateWithPassword(
    email: String,
    password: String
): Result<Unit> = runCatching {
    val user = Firebase.auth.currentUser
        ?: throw IllegalStateException("No authenticated user found.")
    require(email.isNotBlank() && password.isNotBlank()) { "Email and password are required." }
    val cred = com.google.firebase.auth.EmailAuthProvider.getCredential(email.trim(), password)
    user.reauthenticate(cred).await()
    Unit
}
