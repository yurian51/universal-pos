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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
    val hasAttemptedAutoSignIn: Boolean = false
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
    private val authFlow = MutableStateFlow<FirebaseAuth?>(null)

    private val localState = MutableStateFlow(AuthUiState(status = AuthUiStatus.CheckingSession))

    init {
        viewModelScope.launch {
            val resolvedAuth = withContext(Dispatchers.IO) {
                authLazy.get().also { it.currentUser }
            }
            authFlow.value = resolvedAuth
        }
    }

    private suspend fun getAuth(): FirebaseAuth =
        authFlow.value ?: withContext(Dispatchers.IO) { authLazy.get() }.also { authFlow.value = it }

    private val firebaseUserFlow: Flow<FirebaseUser?> = authFlow
        .filterNotNull()
        .flatMapLatest { resolvedAuth ->
            callbackFlow {
                trySend(resolvedAuth.currentUser)
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    trySend(firebaseAuth.currentUser)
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

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        localState.update {
            it.copy(
                isLoading = true,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            try {
                val firebaseAuth = getAuth()
                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    firebaseAuth.signInWithCredential(authCredential).await()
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
                Log.w(AUTH_VM_TAG, "Google Sign-In flow cancelled or rejected: ${e.message}", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Google Sign-In was cancelled or blocked by Google Play Services. Make sure a Google account is active on this device and try again."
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
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_VM_TAG, "Google Sign-In failed", e)
                localState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Sign in failed"
                    )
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
            it.copy(errorMessage = null)
        }
    }

    @android.annotation.SuppressLint("DiscouragedApi")
    private fun resolveWebClientId(context: Context): String? = try {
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
}
