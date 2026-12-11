package space.altavox.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import space.altavox.R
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
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

private const val AUTH_VM_TAG = "AuthViewModel"

sealed interface AuthUiStatus {
    data object CheckingSession : AuthUiStatus
    data object Unauthenticated : AuthUiStatus
    data object SigningIn : AuthUiStatus
    data class Authenticated(val user: FirebaseUser) : AuthUiStatus
}

data class AuthUiState(
    val status: AuthUiStatus = AuthUiStatus.CheckingSession,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val noticeMessage: String? = null,
    val hasAttemptedAutoSignIn: Boolean = false,
    val phoneVerificationId: String? = null,
    val pendingPhoneNumber: String = ""
) {
    val currentUser: FirebaseUser?
        get() = (status as? AuthUiStatus.Authenticated)?.user
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authLazy: Lazy<FirebaseAuth>
) : ViewModel() {

    private var autoSignInJob: Job? = null
    private var authActionJob: Job? = null
    private var phoneResendToken: PhoneAuthProvider.ForceResendingToken? = null
    private val authFlow = MutableStateFlow<FirebaseAuth?>(null)

    private val localState = MutableStateFlow(AuthUiState(status = AuthUiStatus.CheckingSession))

    init {
        viewModelScope.launch {
            withTimeoutOrNull(4_000L) {
                AppCheckCoordinator.awaitAppCheckReady()
            }
            val resolvedAuth = withContext(Dispatchers.IO) {
                authLazy.get().also { it.currentUser }
            }
            authFlow.value = resolvedAuth
        }
    }

    private suspend fun getAuth(): FirebaseAuth {
        withTimeoutOrNull(4_000L) {
            AppCheckCoordinator.awaitAppCheckReady()
        }
        return authFlow.value ?: withContext(Dispatchers.IO) { authLazy.get() }.also { authFlow.value = it }
    }

    private val firebaseUserFlow: Flow<FirebaseUser?> = authFlow
        .filterNotNull()
        .flatMapLatest { resolvedAuth ->
            callbackFlow {
                trySend(resolvedAuth.currentUser?.takeIf { it.isEligibleForWorkspace() })
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    trySend(firebaseAuth.currentUser?.takeIf { it.isEligibleForWorkspace() })
                }
                resolvedAuth.addAuthStateListener(listener)
                awaitClose { resolvedAuth.removeAuthStateListener(listener) }
            }
        }

    val uiState: StateFlow<AuthUiState> = combine(
        firebaseUserFlow,
        localState
    ) { firebaseUser, local ->
        val resolvedStatus = when {
            firebaseUser != null -> AuthUiStatus.Authenticated(firebaseUser)
            local.isLoading -> AuthUiStatus.SigningIn
            else -> AuthUiStatus.Unauthenticated
        }
        local.copy(
            status = resolvedStatus,
            isLoading = if (firebaseUser != null) false else local.isLoading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AuthUiState(status = AuthUiStatus.CheckingSession)
    )

    fun attemptAutoSignIn(context: Context, credentialManager: CredentialManager) {
        if (authFlow.value?.currentUser != null || localState.value.hasAttemptedAutoSignIn || localState.value.isLoading) return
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
                val firebaseAuth = getAuth()
                if (firebaseAuth.currentUser != null) return@launch
                val result = credentialManager.getCredential(targetContext, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    firebaseAuth.signInWithCredential(authCredential).await()
                    localState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null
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
                errorMessage = "Google Sign-In is unavailable on this device. Ensure Google Play services is active and try again."
            )
        }
    }

    fun signInWithGoogle(context: Context, credentialManager: CredentialManager) {
        val clientId = resolveWebClientId(context)
        if (clientId == null) {
            localState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = "Google Sign-In configuration missing: default_web_client_id not found"
                )
            }
            return
        }

        val activity = context.findActivity()
        if (activity == null) {
            localState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = "Activity context required for interactive sign-in"
                )
            }
            return
        }

        autoSignInJob?.cancel()
        autoSignInJob = null
        authActionJob?.cancel()

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        localState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                noticeMessage = null
            )
        }
        authActionJob = viewModelScope.launch {
            try {
                val firebaseAuth = getAuth()
                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    withTimeout(25_000L) {
                        firebaseAuth.signInWithCredential(authCredential).await()
                    }
                    localState.update {
                        it.copy(
                            status = firebaseAuth.currentUser?.let { user -> AuthUiStatus.Authenticated(user) }
                                ?: it.status,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                } else {
                    localState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Unexpected credential type received"
                        )
                    }
                }
            } catch (e: NoCredentialException) {
                Log.w(AUTH_VM_TAG, "No Google account available for Credential Manager: ${e.message}", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "No Google account found on this device. Please sign into a Google account in device Settings and try again."
                    )
                }
            } catch (e: GetCredentialCancellationException) {
                val detail = e.errorMessage?.toString()?.trim()?.takeIf { it.isNotBlank() }
                    ?: e.message?.trim()?.takeIf { it.isNotBlank() }
                Log.w(AUTH_VM_TAG, "Google Sign-In flow cancelled or rejected (${e.type}): $detail", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = buildString {
                            append("Google Sign-In was cancelled or blocked by Google Play Services.")
                            if (detail != null) {
                                append(" (")
                                append(detail)
                                append(")")
                            }
                            append(" Make sure a Google account is active on this device and try again.")
                        }
                    )
                }
            } catch (e: GetCredentialException) {
                Log.e(AUTH_VM_TAG, "Credential Manager error (${e.type}): ${e.errorMessage}", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.errorMessage?.toString()?.takeIf { msg -> msg.isNotBlank() }
                            ?: e.localizedMessage
                            ?: "Google Sign-In failed (${e.type})"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(AUTH_VM_TAG, "Google Sign-In timed out contacting Firebase Auth", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Google Sign-In timed out while contacting Firebase. Check your internet connection and retry."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_VM_TAG, "Google Sign-In failed", e)
                val message = if (e is FirebaseAuthException) {
                    resolveFirebaseAuthErrorMessage(e, "Google")
                } else {
                    e.localizedMessage ?: "Sign in failed"
                }
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = message
                    )
                }
            }
        }
    }

    fun sendPhoneVerificationCode(
        context: Context,
        phoneInput: String,
        isResend: Boolean = false
    ) {
        val rawNumber = if (isResend && localState.value.pendingPhoneNumber.isNotBlank()) {
            localState.value.pendingPhoneNumber
        } else {
            phoneInput
        }
        val normalizedPhone = normalizeE164PhoneNumber(rawNumber)
        if (normalizedPhone == null) {
            updateAuthFeedback(
                error = "Enter a valid phone number with country code, e.g. +255712345678."
            )
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            updateAuthFeedback(error = "Activity context required for phone verification.")
            return
        }

        autoSignInJob?.cancel()
        autoSignInJob = null
        authActionJob?.cancel()
        localState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                noticeMessage = null
            )
        }

        authActionJob = viewModelScope.launch {
            try {
                val firebaseAuth = getAuth()
                val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                        viewModelScope.launch {
                            signInWithPhoneCredential(credential)
                        }
                    }

                    override fun onVerificationFailed(e: FirebaseException) {
                        Log.e(AUTH_VM_TAG, "Phone verification failed", e)
                        localState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = resolveFirebaseAuthErrorMessage(e, "Phone"),
                                noticeMessage = null
                            )
                        }
                    }

                    override fun onCodeSent(
                        verificationId: String,
                        token: PhoneAuthProvider.ForceResendingToken
                    ) {
                        phoneResendToken = token
                        localState.update {
                            it.copy(
                                isLoading = false,
                                phoneVerificationId = verificationId,
                                pendingPhoneNumber = normalizedPhone,
                                errorMessage = null,
                                noticeMessage = "SMS verification code sent to $normalizedPhone."
                            )
                        }
                    }
                }

                val builder = PhoneAuthOptions.newBuilder(firebaseAuth)
                    .setPhoneNumber(normalizedPhone)
                    .setTimeout(60L, TimeUnit.SECONDS)
                    .setActivity(activity)
                    .setCallbacks(callbacks)
                if (isResend) {
                    phoneResendToken?.let { builder.setForceResendingToken(it) }
                }
                PhoneAuthProvider.verifyPhoneNumber(builder.build())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_VM_TAG, "Failed to initiate phone verification", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = resolveFirebaseAuthErrorMessage(e, "Phone"),
                        noticeMessage = null
                    )
                }
            }
        }
    }

    fun verifyPhoneOtpCode(otpCode: String) {
        val cleanOtp = otpCode.filter { it.isDigit() }
        val verificationId = localState.value.phoneVerificationId
        if (verificationId.isNullOrBlank()) {
            updateAuthFeedback(error = "Request an SMS verification code first.")
            return
        }
        if (cleanOtp.length !in 4..8) {
            updateAuthFeedback(error = "Enter the 6-digit SMS verification code.")
            return
        }

        autoSignInJob?.cancel()
        autoSignInJob = null
        authActionJob?.cancel()
        localState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                noticeMessage = null
            )
        }
        authActionJob = viewModelScope.launch {
            val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
            signInWithPhoneCredential(credential)
        }
    }

    fun resetPhoneVerification() {
        phoneResendToken = null
        localState.update {
            it.copy(
                isLoading = false,
                phoneVerificationId = null,
                pendingPhoneNumber = "",
                errorMessage = null,
                noticeMessage = null
            )
        }
    }

    private suspend fun signInWithPhoneCredential(credential: PhoneAuthCredential) {
        try {
            val firebaseAuth = getAuth()
            withTimeout(25_000L) {
                firebaseAuth.signInWithCredential(credential).await()
            }
            phoneResendToken = null
            localState.update {
                it.copy(
                    status = firebaseAuth.currentUser?.let { user -> AuthUiStatus.Authenticated(user) }
                        ?: it.status,
                    isLoading = false,
                    phoneVerificationId = null,
                    pendingPhoneNumber = "",
                    errorMessage = null,
                    noticeMessage = null
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.w(AUTH_VM_TAG, "Phone sign-in timed out", e)
            localState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = "Phone verification timed out. Check your internet connection and retry.",
                    noticeMessage = null
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_VM_TAG, "Phone sign-in failed", e)
            localState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = resolveFirebaseAuthErrorMessage(e, "Phone"),
                    noticeMessage = null
                )
            }
        }
    }

    private fun normalizeE164PhoneNumber(raw: String): String? {
        val compact = raw.trim().replace(Regex("[\\s\\-().]"), "")
        return if (Regex("^\\+[1-9]\\d{7,14}$").matches(compact)) compact else null
    }

    fun authenticateWithEmailPassword(
        email: String,
        password: String,
        confirmPassword: String,
        isSignUp: Boolean
    ) {
        val normalizedEmail = email.trim()
        if (normalizedEmail.isBlank() || password.isBlank()) {
            updateAuthFeedback(error = "Enter your email and password.")
            return
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(normalizedEmail).matches()) {
            updateAuthFeedback(error = "Enter a valid email address.")
            return
        }
        if (isSignUp && password.length < 6) {
            updateAuthFeedback(error = "Use a password with at least 6 characters.")
            return
        }
        if (isSignUp && password != confirmPassword) {
            updateAuthFeedback(error = "Passwords do not match.")
            return
        }

        autoSignInJob?.cancel()
        autoSignInJob = null
        authActionJob?.cancel()
        localState.update { it.copy(isLoading = true, errorMessage = null, noticeMessage = null) }
        authActionJob = viewModelScope.launch {
            try {
                val firebaseAuth = getAuth()
                if (isSignUp) {
                    withTimeout(25_000L) {
                        firebaseAuth.createUserWithEmailAndPassword(normalizedEmail, password).await()
                    }
                    val newUser = firebaseAuth.currentUser
                        ?: error("Firebase created an account but did not return the signed-in user.")
                    try {
                        withTimeout(15_000L) { newUser.sendEmailVerification().await() }
                    } finally {
                        firebaseAuth.signOut()
                    }
                    localState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null,
                            noticeMessage = "Account created. Verify your email using the link we sent, then sign in."
                        )
                    }
                } else {
                    val result = withTimeout(25_000L) {
                        firebaseAuth.signInWithEmailAndPassword(normalizedEmail, password).await()
                    }
                    val user = result.user
                        ?: error("Firebase sign-in completed without returning a user.")
                    if (!user.isEmailVerified) {
                        try {
                            withTimeout(15_000L) { user.sendEmailVerification().await() }
                        } finally {
                            firebaseAuth.signOut()
                        }
                        localState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = null,
                                noticeMessage = "Verify your email before signing in. We sent a verification link to your inbox."
                            )
                        }
                    } else {
                        localState.update {
                            it.copy(isLoading = false, errorMessage = null, noticeMessage = null)
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(AUTH_VM_TAG, "Email/password authentication timed out", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Authentication timed out contacting Firebase. Check your internet connection and try again.",
                        noticeMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_VM_TAG, "Email/password authentication failed", e)
                val message = if (e is FirebaseAuthException) {
                    resolveFirebaseAuthErrorMessage(e, "Email")
                } else {
                    e.localizedMessage ?: "Email and password authentication failed."
                }
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = message,
                        noticeMessage = null
                    )
                }
            }
        }
    }

    fun sendPasswordResetEmail(email: String) {
        val normalizedEmail = email.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(normalizedEmail).matches()) {
            updateAuthFeedback(error = "Enter a valid email address first.")
            return
        }
        authActionJob?.cancel()
        localState.update { it.copy(isLoading = true, errorMessage = null, noticeMessage = null) }
        authActionJob = viewModelScope.launch {
            try {
                withTimeout(25_000L) {
                    getAuth().sendPasswordResetEmail(normalizedEmail).await()
                }
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        noticeMessage = "Password reset link sent. Check your email."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(AUTH_VM_TAG, "Password reset email timed out", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Password reset timed out. Check your internet connection and try again.",
                        noticeMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_VM_TAG, "Password reset email failed", e)
                val message = if (e is FirebaseAuthException) {
                    resolveFirebaseAuthErrorMessage(e, "Email")
                } else {
                    e.localizedMessage ?: "Could not send the password reset email."
                }
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = message,
                        noticeMessage = null
                    )
                }
            }
        }
    }

    private fun updateAuthFeedback(error: String) {
        localState.update { it.copy(isLoading = false, errorMessage = error, noticeMessage = null) }
    }

    private fun FirebaseUser.isEligibleForWorkspace(): Boolean =
        isEmailVerified || providerData.any {
            it.providerId == GoogleAuthProvider.PROVIDER_ID ||
                it.providerId == PhoneAuthProvider.PROVIDER_ID
        }

    fun signOut(credentialManager: CredentialManager, onSignOutComplete: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(AUTH_VM_TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    getAuth().signOut()
                    localState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                    onSignOutComplete()
                }
            }
        }
    }

    fun clearError() {
        localState.update {
            it.copy(errorMessage = null, noticeMessage = null)
        }
    }

    @Suppress("DiscouragedApi")
    private fun resolveWebClientId(context: Context): String? = try {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId != 0) context.getString(resId).takeIf { it.isNotBlank() } else null
    } catch (_: Exception) {
        null
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
