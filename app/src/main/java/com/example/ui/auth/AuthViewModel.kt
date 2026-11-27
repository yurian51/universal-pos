package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.util.Patterns
import com.google.firebase.FirebaseNetworkException
import com.example.R
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val AUTH_VM_TAG = "AuthViewModel"
private const val MIN_PASSWORD_LENGTH = 8

sealed interface AuthUiStatus {
    data object CheckingSession : AuthUiStatus
    data object Unauthenticated : AuthUiStatus
    data object SigningIn : AuthUiStatus
    data class Authenticated(val user: FirebaseUser) : AuthUiStatus
}

enum class AuthLoadingMethod {
    GOOGLE,
    EMAIL
}

data class AuthUiState(
    val status: AuthUiStatus = AuthUiStatus.CheckingSession,
    val isLoading: Boolean = false,
    val loadingMethod: AuthLoadingMethod? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val canResendVerification: Boolean = false,
    val hasAttemptedAutoSignIn: Boolean = false
) {
    val currentUser: FirebaseUser?
        get() = (status as? AuthUiStatus.Authenticated)?.user
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val auth: FirebaseAuth
) : ViewModel() {

    private var autoSignInJob: Job? = null

    private val localState = MutableStateFlow(
        AuthUiState(
            status = auth.currentUser
                ?.takeIf(::isAccountVerified)
                ?.let { AuthUiStatus.Authenticated(it) }
                ?: AuthUiStatus.Unauthenticated
        )
    )

    private val firebaseUserFlow: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    val uiState: StateFlow<AuthUiState> = combine(
        firebaseUserFlow,
        localState
    ) { firebaseUser, local ->
        val resolvedUser = (firebaseUser ?: auth.currentUser)?.takeIf(::isAccountVerified)
        val resolvedStatus = when {
            resolvedUser != null -> AuthUiStatus.Authenticated(resolvedUser)
            local.isLoading -> AuthUiStatus.SigningIn
            else -> AuthUiStatus.Unauthenticated
        }
        local.copy(
            status = resolvedStatus,
            isLoading = if (resolvedUser != null) false else local.isLoading,
            loadingMethod = if (resolvedUser != null) null else local.loadingMethod
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AuthUiState(
            status = auth.currentUser
                ?.takeIf(::isAccountVerified)
                ?.let { AuthUiStatus.Authenticated(it) }
                ?: AuthUiStatus.CheckingSession
        )
    )

    fun attemptAutoSignIn(context: Context, credentialManager: CredentialManager) {
        if (auth.currentUser != null || localState.value.hasAttemptedAutoSignIn || localState.value.isLoading) return
        localState.update { it.copy(hasAttemptedAutoSignIn = true) }

        val clientId = resolveWebClientId(context) ?: return
        val targetContext = context.findActivity() ?: context
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        autoSignInJob?.cancel()
        autoSignInJob = viewModelScope.launch {
            try {
                val result = credentialManager.getCredential(targetContext, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    auth.signInWithCredential(authCredential).await()
                    localState.update {
                        it.copy(
                            isLoading = false,
                            loadingMethod = null,
                            errorMessage = null,
                            successMessage = null,
                            canResendVerification = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(AUTH_VM_TAG, "Silent Google auto sign-in unavailable: ${e.message}")
            }
        }
    }

    fun showGoogleSignInUnavailable() {
        localState.update {
            it.copy(
                isLoading = false,
                loadingMethod = null,
                errorMessage = "Google Sign-In is unavailable on this device. Use email and password, or update Google Play services.",
                successMessage = null,
                canResendVerification = false
            )
        }
    }

    fun signInWithGoogle(context: Context, credentialManager: CredentialManager) {
        val clientId = resolveWebClientId(context)
        if (clientId == null) {
            localState.update {
                it.copy(
                    isLoading = false,
                    loadingMethod = null,
                    errorMessage = "Google Sign-In configuration missing: default_web_client_id not found",
                    successMessage = null,
                    canResendVerification = false
                )
            }
            return
        }

        val activity = context.findActivity()
        if (activity == null) {
            localState.update {
                it.copy(
                    isLoading = false,
                    loadingMethod = null,
                    errorMessage = "Activity context required for interactive sign-in",
                    successMessage = null,
                    canResendVerification = false
                )
            }
            return
        }

        autoSignInJob?.cancel()
        autoSignInJob = null

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        localState.update {
            it.copy(
                isLoading = true,
                loadingMethod = AuthLoadingMethod.GOOGLE,
                errorMessage = null,
                successMessage = null,
                canResendVerification = false
            )
        }
        viewModelScope.launch {
            try {
                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    auth.signInWithCredential(authCredential).await()
                    localState.update {
                        it.copy(
                            status = auth.currentUser?.let { user -> AuthUiStatus.Authenticated(user) }
                                ?: it.status,
                            isLoading = false,
                            loadingMethod = null,
                            errorMessage = null,
                            successMessage = null,
                            canResendVerification = false
                        )
                    }
                } else {
                    localState.update {
                        it.copy(
                            isLoading = false,
                            loadingMethod = null,
                            errorMessage = "Unexpected credential type received",
                            successMessage = null,
                            canResendVerification = false
                        )
                    }
                }
            } catch (e: NoCredentialException) {
                Log.w(AUTH_VM_TAG, "No Google account available for Credential Manager: ${e.message}", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMethod = null,
                        errorMessage = "No Google account found on this device. Please sign into a Google account in device Settings and try again.",
                        successMessage = null,
                        canResendVerification = false
                    )
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(AUTH_VM_TAG, "Google Sign-In flow cancelled or rejected: ${e.message}", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMethod = null,
                        errorMessage = "Google Sign-In was cancelled or blocked by Google Play Services. You can use email and password instead.",
                        successMessage = null,
                        canResendVerification = false
                    )
                }
            } catch (e: GetCredentialException) {
                Log.e(AUTH_VM_TAG, "Credential Manager error (${e.type}): ${e.errorMessage}", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMethod = null,
                        errorMessage = e.errorMessage?.toString()?.takeIf { msg -> msg.isNotBlank() }
                            ?: e.localizedMessage
                            ?: "Google Sign-In failed (${e.type})",
                        successMessage = null,
                        canResendVerification = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_VM_TAG, "Google Sign-In failed", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMethod = null,
                        errorMessage = e.localizedMessage ?: "Sign in failed",
                        successMessage = null,
                        canResendVerification = false
                    )
                }
            }
        }
    }

    fun signInWithEmail(email: String, password: String) {
        val normalizedEmail = email.trim()
        if (!isValidEmail(normalizedEmail)) {
            showEmailActionError("Enter a valid email address.")
            return
        }
        if (password.isBlank()) {
            showEmailActionError("Enter your password.")
            return
        }

        beginEmailAction()
        viewModelScope.launch {
            try {
                val user = auth.signInWithEmailAndPassword(normalizedEmail, password).await().user
                    ?: throw IllegalStateException("Firebase did not return an authenticated user.")

                if (!isAccountVerified(user)) {
                    auth.signOut()
                    localState.update {
                        it.copy(
                            isLoading = false,
                            loadingMethod = null,
                            errorMessage = null,
                            successMessage = "Verify your email before signing in. You can request another verification link below.",
                            canResendVerification = true
                        )
                    }
                    return@launch
                }

                localState.update {
                    it.copy(
                        status = AuthUiStatus.Authenticated(user),
                        isLoading = false,
                        loadingMethod = null,
                        errorMessage = null,
                        successMessage = null,
                        canResendVerification = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                auth.currentUser?.takeIf { !isAccountVerified(it) }?.let { auth.signOut() }
                showEmailActionError(emailAuthErrorMessage(e))
            }
        }
    }

    fun signUpWithEmail(email: String, password: String, confirmPassword: String) {
        val normalizedEmail = email.trim()
        if (!isValidEmail(normalizedEmail)) {
            showEmailActionError("Enter a valid email address.")
            return
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            showEmailActionError("Use a password with at least $MIN_PASSWORD_LENGTH characters.")
            return
        }
        if (password != confirmPassword) {
            showEmailActionError("The passwords do not match.")
            return
        }

        beginEmailAction()
        viewModelScope.launch {
            try {
                val user = auth.createUserWithEmailAndPassword(normalizedEmail, password).await().user
                    ?: throw IllegalStateException("Firebase did not return the created account.")
                val verificationEmailSent = try {
                    user.sendEmailVerification().await()
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                auth.signOut()
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMethod = null,
                        errorMessage = null,
                        successMessage = if (verificationEmailSent) {
                            "Account created. Check your email and verify the address before signing in."
                        } else {
                            "Account created, but the verification email could not be sent. Re-enter your details and tap Resend verification."
                        },
                        canResendVerification = !verificationEmailSent
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                auth.currentUser?.takeIf { !isAccountVerified(it) }?.let { auth.signOut() }
                showEmailActionError(emailAuthErrorMessage(e))
            }
        }
    }

    fun resendEmailVerification(email: String, password: String) {
        val normalizedEmail = email.trim()
        if (!isValidEmail(normalizedEmail)) {
            showEmailActionError("Enter a valid email address.")
            return
        }
        if (password.isBlank()) {
            showEmailActionError("Enter your password to resend the verification email.", canResendVerification = true)
            return
        }

        beginEmailAction()
        var requiresVerification = false
        viewModelScope.launch {
            try {
                val user = auth.signInWithEmailAndPassword(normalizedEmail, password).await().user
                    ?: throw IllegalStateException("Firebase did not return an authenticated user.")
                if (isAccountVerified(user)) {
                    localState.update {
                        it.copy(
                            status = AuthUiStatus.Authenticated(user),
                            isLoading = false,
                            loadingMethod = null,
                            errorMessage = null,
                            successMessage = null,
                            canResendVerification = false
                        )
                    }
                    return@launch
                }

                requiresVerification = true
                user.sendEmailVerification().await()
                auth.signOut()
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMethod = null,
                        errorMessage = null,
                        successMessage = "A new verification email has been sent. Check your inbox before signing in.",
                        canResendVerification = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                auth.currentUser?.takeIf { !isAccountVerified(it) }?.let { auth.signOut() }
                showEmailActionError(
                    emailAuthErrorMessage(e),
                    canResendVerification = requiresVerification
                )
            }
        }
    }

    fun sendPasswordReset(email: String) {
        val normalizedEmail = email.trim()
        if (!isValidEmail(normalizedEmail)) {
            showEmailActionError("Enter a valid email address.")
            return
        }

        beginEmailAction()
        viewModelScope.launch {
            try {
                auth.sendPasswordResetEmail(normalizedEmail).await()
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadingMethod = null,
                        errorMessage = null,
                        successMessage = "If an account exists for this address, a password reset link has been sent.",
                        canResendVerification = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if ((e as? FirebaseAuthException)?.errorCode == "ERROR_USER_NOT_FOUND") {
                    localState.update {
                        it.copy(
                            isLoading = false,
                            loadingMethod = null,
                            errorMessage = null,
                            successMessage = "If an account exists for this address, a password reset link has been sent.",
                            canResendVerification = false
                        )
                    }
                } else {
                    showEmailActionError(emailAuthErrorMessage(e))
                }
            }
        }
    }

    fun signOut(credentialManager: CredentialManager, onSignOutComplete: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(AUTH_VM_TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    auth.signOut()
                    localState.update {
                        it.copy(
                            isLoading = false,
                            loadingMethod = null,
                            errorMessage = null,
                            successMessage = null,
                            canResendVerification = false
                        )
                    }
                    onSignOutComplete()
                }
            }
        }
    }

    fun clearError() {
        localState.update {
            it.copy(
                errorMessage = null,
                successMessage = null,
                canResendVerification = false
            )
        }
    }

    private fun beginEmailAction() {
        localState.update {
            it.copy(
                isLoading = true,
                loadingMethod = AuthLoadingMethod.EMAIL,
                errorMessage = null,
                successMessage = null,
                canResendVerification = false
            )
        }
    }

    private fun showEmailActionError(message: String, canResendVerification: Boolean = false) {
        localState.update {
            it.copy(
                isLoading = false,
                loadingMethod = null,
                errorMessage = message,
                successMessage = null,
                canResendVerification = canResendVerification
            )
        }
    }

    private fun isValidEmail(email: String): Boolean =
        Patterns.EMAIL_ADDRESS.matcher(email).matches()

    private fun isAccountVerified(user: FirebaseUser): Boolean =
        user.isEmailVerified || user.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }

    private fun emailAuthErrorMessage(error: Exception): String {
        if (error is FirebaseNetworkException) {
            return "Network error. Check your connection and try again."
        }
        return when ((error as? FirebaseAuthException)?.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED" -> "Email/password authentication is not enabled in Firebase Authentication."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "An account already exists for this email. Sign in instead."
            "ERROR_INVALID_EMAIL" -> "Enter a valid email address."
            "ERROR_WEAK_PASSWORD" -> "Use a stronger password with at least $MIN_PASSWORD_LENGTH characters."
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" ->
                "Email or password is incorrect."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Wait a moment and try again."
            else -> "Email authentication failed. Please try again."
        }
    }

    private fun resolveWebClientId(context: Context): String? = try {
        context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
