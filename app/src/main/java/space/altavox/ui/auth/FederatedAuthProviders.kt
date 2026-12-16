package space.altavox.ui.auth

import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException

/**
 * Maps Firebase Authentication exceptions during Google Sign-In into clear, user-facing messages.
 */
fun resolveFirebaseAuthErrorMessage(
    error: Throwable,
    providerLabel: String = "Google"
): String {
    val authError = error as? FirebaseAuthException
    val code = authError?.errorCode.orEmpty()
    val rawMessage = error.localizedMessage.orEmpty()
    val normalized = rawMessage.uppercase()

    return when {
        error is FirebaseAuthUserCollisionException || code == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "An account already exists with this email. Sign in with the Google account linked to your workspace."

        code == "ERROR_INVALID_CREDENTIAL" ->
            "Google sign-in credential could not be verified. Please try signing in again."

        code == "ERROR_TOO_MANY_REQUESTS" || code == "ERROR_QUOTA_EXCEEDED" ||
            normalized.contains("TOO_MANY_REQUESTS") || normalized.contains("QUOTA_EXCEEDED") ->
            "Too many sign-in attempts right now. Wait a few minutes and try again."

        code == "ERROR_OPERATION_NOT_ALLOWED" || normalized.contains("OPERATION_NOT_ALLOWED") ->
            "$providerLabel sign-in is not yet enabled in Firebase Console -> Authentication -> Sign-in method."

        code == "ERROR_APP_NOT_AUTHORIZED" || code == "ERROR_MISSING_CLIENT_IDENTIFIER" ||
            normalized.contains("APP_NOT_AUTHORIZED") || normalized.contains("BLOCKED") ->
            "$providerLabel verification was blocked. Ensure the app SHA-1/SHA-256 certificate is registered in Firebase and retry."

        code == "ERROR_NETWORK_REQUEST_FAILED" ->
            "Network error while contacting $providerLabel authentication. Check your internet connection and retry."

        rawMessage.isNotBlank() -> rawMessage
        else -> "$providerLabel sign-in failed."
    }
}
