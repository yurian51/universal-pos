package space.altavox.ui.auth

import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.OAuthProvider

/**
 * Authorized Firebase Auth OAuth callback handler registered across all federated identity providers.
 */
const val FIREBASE_AUTH_HANDLER_URL =
    "https://space-altavox-universalp-c28ef.firebaseapp.com/__/auth/handler"

enum class FederatedAuthProvider(
    val providerId: String,
    val displayName: String,
    val shortLabel: String,
    val swahiliLabel: String,
    val defaultScopes: List<String>
) {
    GITHUB(
        providerId = "github.com",
        displayName = "GitHub",
        shortLabel = "GitHub",
        swahiliLabel = "GitHub",
        defaultScopes = listOf("read:user", "user:email")
    ),
    FACEBOOK(
        providerId = "facebook.com",
        displayName = "Facebook",
        shortLabel = "Facebook",
        swahiliLabel = "Facebook",
        defaultScopes = listOf("email", "public_profile")
    ),
    MICROSOFT(
        providerId = "microsoft.com",
        displayName = "Microsoft",
        shortLabel = "Microsoft",
        swahiliLabel = "Microsoft",
        defaultScopes = listOf("User.Read", "email", "profile")
    ),
    APPLE(
        providerId = "apple.com",
        displayName = "Apple",
        shortLabel = "Apple",
        swahiliLabel = "Apple",
        defaultScopes = listOf("email", "name")
    ),
    TWITTER(
        providerId = "twitter.com",
        displayName = "X (Twitter)",
        shortLabel = "X",
        swahiliLabel = "X",
        defaultScopes = emptyList()
    );

    companion object {
        fun fromProviderId(providerId: String): FederatedAuthProvider? =
            entries.firstOrNull { it.providerId.equals(providerId, ignoreCase = true) }
    }
}

fun buildFirebaseOAuthProvider(provider: FederatedAuthProvider): OAuthProvider {
    val builder = OAuthProvider.newBuilder(provider.providerId)
    if (provider.defaultScopes.isNotEmpty()) {
        builder.setScopes(provider.defaultScopes)
    }
    return builder.build()
}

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
            "An account already exists with this email under another sign-in provider. Sign in with your existing provider first, then link $providerLabel in Settings -> Security & Devices."

        code == "ERROR_OPERATION_NOT_ALLOWED" || normalized.contains("OPERATION_NOT_ALLOWED") ->
            "$providerLabel sign-in is not yet enabled in Firebase Auth for this project. Enable $providerLabel and configure callback $FIREBASE_AUTH_HANDLER_URL."

        normalized.contains("CONFIGURATION_NOT_FOUND") || normalized.contains("INVALID_APP_CREDENTIAL") ->
            "$providerLabel OAuth client credentials or redirect URI ($FIREBASE_AUTH_HANDLER_URL) are not configured in Firebase Console."

        code == "ERROR_UNAUTHORIZED_DOMAIN" || normalized.contains("UNAUTHORIZED_DOMAIN") ->
            "$providerLabel sign-in domain is not authorized in Firebase Auth -> Settings -> Authorized domains."

        code == "ERROR_APP_NOT_AUTHORIZED" || normalized.contains("APP_NOT_AUTHORIZED") || normalized.contains("BLOCKED") ->
            "$providerLabel request was blocked ($rawMessage). Verify the app SHA-1/package name and API key restrictions in Firebase & Google Cloud Console."

        code == "ERROR_WEB_CONTEXT_CANCELED" || code == "ERROR_USER_CANCELLED" ->
            "$providerLabel sign-in was cancelled before completion."

        code == "ERROR_WEB_CONTEXT_ALREADY_PRESENTED" ->
            "Another sign-in window is already open. Complete or close it before trying $providerLabel again."

        code == "ERROR_NETWORK_REQUEST_FAILED" ->
            "Network error while contacting $providerLabel authentication. Check your internet connection and retry."

        rawMessage.isNotBlank() -> rawMessage
        else -> "$providerLabel sign-in failed."
    }
}
