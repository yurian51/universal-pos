package space.altavox.ui.auth

import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException

/**
 * Maps Firebase Authentication exceptions across the three supported sign-in methods
 * (Email/Password, Phone Number OTP, and Google Sign-In) into clear, user-facing messages.
 */
fun resolveFirebaseAuthErrorMessage(
    error: Throwable,
    providerLabel: String
): String {
    val authError = error as? FirebaseAuthException
    val code = authError?.errorCode.orEmpty()
    val rawMessage = error.localizedMessage.orEmpty()
    val normalized = rawMessage.uppercase()

    return when {
        error is FirebaseAuthUserCollisionException || code == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "An account already exists with this email under another sign-in method. Sign in with your existing method first, then link $providerLabel in Settings -> Security & Devices."

        code == "ERROR_EMAIL_ALREADY_IN_USE" ->
            "An account already exists for this email address. Sign in instead or reset your password."

        code == "ERROR_WRONG_PASSWORD" || code == "ERROR_INVALID_CREDENTIAL" ->
            "Incorrect email or password. Check your details and try again."

        code == "ERROR_USER_NOT_FOUND" ->
            "No account was found with this email address. Switch to Sign Up to create one."

        code == "ERROR_WEAK_PASSWORD" ->
            "Choose a stronger password with at least 6 characters."

        code == "ERROR_INVALID_PHONE_NUMBER" || normalized.contains("INVALID_PHONE_NUMBER") ->
            "Enter a valid phone number in international format, e.g. +255712345678."

        code == "ERROR_INVALID_VERIFICATION_CODE" || normalized.contains("INVALID_VERIFICATION_CODE") ->
            "The verification code is incorrect. Check your SMS and try again."

        code == "ERROR_SESSION_EXPIRED" || normalized.contains("SESSION_EXPIRED") ->
            "That SMS verification code expired. Tap Resend Code to get a new one."

        code == "ERROR_TOO_MANY_REQUESTS" || code == "ERROR_QUOTA_EXCEEDED" ||
            normalized.contains("TOO_MANY_REQUESTS") || normalized.contains("QUOTA_EXCEEDED") ->
            "Too many verification attempts right now. Wait a few minutes and try again."

        normalized.contains("BILLING_NOT_ENABLED") ->
            "Phone SMS verification requires billing enabled on the Firebase project, or use Email or Google Sign-In."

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
