package com.example

import android.content.Intent
import android.os.Bundle
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.security.PosLocalPreferences
import com.example.data.security.PosPreferencesStore
import com.example.domain.model.AppBrand
import com.example.ui.PosViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.AuthViewModel
import com.example.ui.auth.configureAppCheck
import com.example.ui.navigation.PosAppScaffold
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPosColors
import com.example.ui.theme.UniversalPosTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Configure Firebase App Check before Firebase calls execute
        configureAppCheck(this, intent)

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val prefsStore = remember(context) { PosPreferencesStore(context.applicationContext) }
            val prefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = PosLocalPreferences())
            val systemDark = isSystemInDarkTheme()
            val hasInternet by remember(context) { context.networkConnectivityFlow() }.collectAsStateWithLifecycle(initialValue = false)
            val isDarkTheme = prefs.darkTheme ?: systemDark
            var showSplash by rememberSaveable {
                mutableStateOf(
                    FirebaseApp.getApps(context).isEmpty() ||
                        runCatching { Firebase.auth.currentUser == null }.getOrDefault(true)
                )
            }

            LaunchedEffect(Unit) {
                if (showSplash) {
                    androidx.compose.runtime.withFrameNanos { }
                    withTimeoutOrNull(1500L) {
                        withContext(Dispatchers.IO) {
                            runCatching { prefsStore.ensureDeviceSessionId() }
                        }
                    }
                    delay(180L)
                    showSplash = false
                }
            }

            UniversalPosTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Crossfade(
                        targetState = showSplash,
                        animationSpec = tween(durationMillis = 200),
                        label = "root_splash_crossfade"
                    ) { splashing ->
                        if (splashing) {
                            SplashScreenView(onDismiss = { showSplash = false })
                        } else {
                            AppNavigation(
                                isDarkTheme = isDarkTheme,
                                hasInternet = hasInternet,
                                prefs = prefs,
                                prefsStore = prefsStore,
                                onToggleDarkTheme = {
                                    scope.launch { prefsStore.setDarkTheme(!isDarkTheme) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
    }
}

@Composable
private fun SplashScreenView(onDismiss: () -> Unit) {
    val posColors = LocalPosColors.current
    val uriHandler = LocalUriHandler.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(posColors.headerNavy)
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = posColors.accentBlue.copy(alpha = 0.25f)
            ) {
                Text(
                    text = AppBrand.DEVELOPER_NAME.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            Text(
                text = AppBrand.APP_NAME.uppercase(),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("splash_app_title")
            )
            Text(
                text = AppBrand.DEVELOPER_ATTRIBUTION,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                modifier = Modifier.testTag("splash_developer_attribution")
            )
            Text(
                text = AppBrand.OFFICIAL_WEBSITE,
                style = MaterialTheme.typography.bodyMedium,
                color = posColors.accentBlue,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable { uriHandler.openUri(AppBrand.OFFICIAL_WEBSITE) }
                    .testTag("splash_website_link")
            )
            Spacer(Modifier.height(16.dp))
            CircularProgressIndicator(color = posColors.accentBlue)
            TextButton(onClick = onDismiss) {
                Text("Continue", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
            }
        }
    }
}

@Composable
fun AppNavigation(
    isDarkTheme: Boolean = false,
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null,
    onToggleDarkTheme: () -> Unit = {},
    hasInternet: Boolean = false
) {
    val context = LocalContext.current
    val isFirebaseInitialized = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    if (!isFirebaseInitialized) {
        MissingFirebaseConfigScreen()
        return
    }
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

    val signedInUser = authState.currentUser
    if (signedInUser == null) {
        AuthScreen(authViewModel = authViewModel)
    } else {
        key(signedInUser.uid) {
            val viewModel = hiltViewModel<PosViewModel, PosViewModel.Factory>(
                key = signedInUser.uid
            ) { factory ->
                factory.create(
                    currentUserId = signedInUser.uid,
                    userDisplayName = signedInUser.displayName ?: "Store Manager",
                    userEmail = signedInUser.email ?: ""
                )
            }
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            if (uiState.isBootstrapping) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Initializing Universal POS Workspace...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = AppBrand.DEVELOPER_ATTRIBUTION,
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalPosColors.current.mutedText
                        )
                    }
                }
            } else if (uiState.activeBusiness == null && uiState.userProfile?.activeBusinessId.isNullOrBlank()) {
                BootstrapRecoveryScreen(
                    errorMessage = uiState.errorMessage ?: "Workspace setup did not finish. Check internet access and retry.",
                    onRetry = { viewModel.retryWorkspaceBootstrap() },
                    onSignOut = {
                        authViewModel.signOut(credentialManager = CredentialManager.create(context))
                    }
                )
            } else {
                PosAppScaffold(
                    state = uiState,
                    viewModel = viewModel,
                    isDarkTheme = isDarkTheme,
                    hasInternet = hasInternet,
                    onToggleDarkTheme = onToggleDarkTheme,
                    prefs = prefs,
                    prefsStore = prefsStore,
                    onSignOut = {
                        authViewModel.signOut(credentialManager = CredentialManager.create(context))
                    }
                )
            }
        }
    }
}

@Composable
private fun BootstrapRecoveryScreen(
    errorMessage: String,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    val posColors = LocalPosColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = AppBrand.APP_NAME,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Workspace Initialization Needed",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = posColors.mutedText
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bootstrap_retry_button")
            ) {
                Text("Retry Workspace Setup")
            }
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bootstrap_sign_out_button")
            ) {
                Text("Sign Out")
            }
        }
    }
}

@Composable
private fun MissingFirebaseConfigScreen() {
    val posColors = LocalPosColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = AppBrand.APP_NAME,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Firebase configuration required",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Firebase configuration is missing from this build. Set GOOGLE_SERVICES_JSON_BASE64 in the local or CI environment and rebuild with the Firebase config build helper to enable Google Sign-In, cloud sync, and AI features.",
                style = MaterialTheme.typography.bodyMedium,
                color = posColors.mutedText
            )
        }
    }
}

private fun Context.networkConnectivityFlow(): Flow<Boolean> = callbackFlow {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    fun isOnline(): Boolean {
        val active = cm?.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
    trySend(isOnline())
    if (cm == null) {
        close()
        return@callbackFlow
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(isOnline())
        }

        override fun onLost(network: Network) {
            trySend(isOnline())
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            trySend(isOnline())
        }
    }
    val registered = runCatching {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(request, callback)
    }.isSuccess
    awaitClose {
        if (registered) {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }
}.flowOn(Dispatchers.IO).conflate()
