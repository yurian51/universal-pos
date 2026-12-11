package space.altavox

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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.credentials.CredentialManager
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.data.export.FirestoreDataExportService
import space.altavox.data.local.AppDatabase
import space.altavox.data.remote.PosRepository
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.model.AppBrand
import space.altavox.ui.PosViewModel
import space.altavox.ui.StartupRecoveryCategory
import space.altavox.ui.WorkspaceStartupPhase
import space.altavox.ui.classifyStartupRecovery
import space.altavox.ui.resolveWorkspaceStartupPhase
import space.altavox.ui.auth.AppCheckCoordinator
import space.altavox.ui.auth.AuthScreen
import space.altavox.ui.auth.AuthUiStatus
import space.altavox.ui.auth.AuthViewModel
import space.altavox.ui.auth.configureAppCheck
import space.altavox.ui.navigation.PosAppScaffold
import space.altavox.ui.screens.BusinessSetupScreen
import space.altavox.ui.components.StartupIntroVideoOverlay
import space.altavox.ui.components.WorkspaceLoadingScreen
import space.altavox.ui.theme.LocalPosColors
import space.altavox.ui.theme.UniversalPosTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var lazyFirebaseAuth: Lazy<FirebaseAuth>

    @Inject
    lateinit var lazyPosRepository: Lazy<PosRepository>

    @Inject
    lateinit var lazyFirestoreExportService: Lazy<FirestoreDataExportService>

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val prefsStore = remember(context) { PosPreferencesStore(context.applicationContext) }
            val prefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = PosLocalPreferences())
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = prefs.darkTheme ?: systemDark
            var showStartupIntro by rememberSaveable { mutableStateOf(true) }

            UniversalPosTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppNavigation(
                            isDarkTheme = isDarkTheme,
                            prefs = prefs,
                            prefsStore = prefsStore,
                            onWarmWorkspaceServices = {
                                lazyPosRepository.get()
                                lazyFirestoreExportService.get()
                            },
                            onToggleDarkTheme = {
                                scope.launch { prefsStore.setDarkTheme(!isDarkTheme) }
                            }
                        )
                        AnimatedVisibility(
                            visible = showStartupIntro,
                            exit = fadeOut(animationSpec = tween(durationMillis = 380))
                        ) {
                            StartupIntroVideoOverlay(
                                isSwahili = prefs.preferredLanguage == "sw",
                                onFinished = { showStartupIntro = false }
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
fun AppNavigation(
    isDarkTheme: Boolean = false,
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null,
    onToggleDarkTheme: () -> Unit = {},
    hasInternet: Boolean = false,
    isFirebaseInitialized: Boolean? = null,
    onWarmWorkspaceServices: () -> Unit = {}
) {
    val context = LocalContext.current
    var firebaseReady by remember(isFirebaseInitialized, context) {
        mutableStateOf(
            isFirebaseInitialized ?: runCatching {
                FirebaseApp.getApps(context.applicationContext).isNotEmpty()
            }.getOrDefault(false).let { if (it) true else null }
        )
    }
    LaunchedEffect(isFirebaseInitialized, context) {
        if (isFirebaseInitialized != null) {
            firebaseReady = isFirebaseInitialized
            return@LaunchedEffect
        }
        if (firebaseReady == true) return@LaunchedEffect
        kotlinx.coroutines.withTimeoutOrNull(4_000L) { AppCheckCoordinator.awaitAppCheckReady() }
        firebaseReady = withContext(Dispatchers.IO) {
            runCatching {
                FirebaseApp.getApps(context.applicationContext).isNotEmpty() ||
                    FirebaseApp.initializeApp(context.applicationContext) != null
            }.getOrDefault(false)
        }
    }
    when (firebaseReady) {
        null -> {
            SessionCheckPlaceholder()
            return
        }
        false -> {
            MissingFirebaseConfigScreen()
            return
        }
        true -> Unit
    }
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

    val signedInUser = authState.currentUser
    if (authState.status is AuthUiStatus.CheckingSession) {
        SessionCheckPlaceholder()
    } else if (signedInUser == null) {
        AuthScreen(authViewModel = authViewModel)
    } else {
        key(signedInUser.uid) {
            val activeInternet by remember(context, hasInternet) {
                if (hasInternet) kotlinx.coroutines.flow.flowOf(true) else context.networkConnectivityFlow()
            }.collectAsStateWithLifecycle(initialValue = hasInternet)
            var workspaceWarm by remember(signedInUser.uid) { mutableStateOf(false) }
            LaunchedEffect(signedInUser.uid) {
                if (!workspaceWarm) {
                    withFrameNanos { }
                    withFrameNanos { }
                    kotlinx.coroutines.withTimeoutOrNull(4_000L) { AppCheckCoordinator.awaitAppCheckReady() }
                    withContext(Dispatchers.IO) {
                        val appCtx = context.applicationContext
                        runCatching { AppDatabase.getInstance(appCtx) }
                        runCatching {
                            val dbId = appCtx.getString(R.string.firestore_database_id)
                            FirebaseFirestore.getInstance(dbId)
                        }
                        runCatching { onWarmWorkspaceServices() }
                    }
                    workspaceWarm = true
                }
            }
            if (!workspaceWarm) {
                WorkspaceLoadingScreen(isSwahili = prefs.preferredLanguage == "sw")
            } else {
                val resolvedName = signedInUser.displayName?.takeIf { it.isNotBlank() }
                    ?: signedInUser.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: signedInUser.phoneNumber?.takeIf { it.isNotBlank() }
                    ?: "Store Manager"
                val viewModel = hiltViewModel<PosViewModel, PosViewModel.Factory>(
                    key = signedInUser.uid
                ) { factory ->
                    factory.create(
                        currentUserId = signedInUser.uid,
                        userDisplayName = resolvedName,
                        userEmail = signedInUser.email ?: ""
                    )
                }
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val activeBusiness = uiState.activeBusiness
                val hasActiveBusinessId = !uiState.userProfile?.activeBusinessId.isNullOrBlank()
                val startupPhase = resolveWorkspaceStartupPhase(
                    isBootstrapping = uiState.isBootstrapping,
                    hasActiveBusiness = activeBusiness != null,
                    hasActiveBusinessId = hasActiveBusinessId,
                    errorMessage = uiState.errorMessage,
                )
                when {
                    startupPhase is WorkspaceStartupPhase.Loading || activeBusiness == null -> {
                        WorkspaceLoadingScreen(isSwahili = uiState.language == "sw")
                    }
                    startupPhase is WorkspaceStartupPhase.Recovery -> {
                        val isSwahili = uiState.language.ifBlank { prefs.preferredLanguage } == "sw"
                        BootstrapRecoveryScreen(
                            errorMessage = startupPhase.errorMessage,
                            hasActiveBusinessId = hasActiveBusinessId,
                            isSwahili = isSwahili,
                            onRetry = { viewModel.retryWorkspaceBootstrap() },
                            onSignOut = {
                                authViewModel.signOut(credentialManager = CredentialManager.create(context))
                            }
                        )
                    }
                    !activeBusiness.initialSetupComplete -> {
                        BusinessSetupScreen(
                            business = activeBusiness,
                            isSwahili = uiState.language == "sw",
                            onSaveBusiness = { business, onResult ->
                                viewModel.updateBusinessSettings(business, onResult)
                            }
                        )
                    }
                    else -> {
                        PosAppScaffold(
                            state = uiState,
                            viewModel = viewModel,
                            isDarkTheme = isDarkTheme,
                            hasInternet = activeInternet,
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
    }
}

@Composable
private fun SessionCheckPlaceholder() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .testTag("session_check_placeholder"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .testTag("launch_loading_content"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = AppBrand.APP_NAME,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
            Text(
                text = "Preparing your secure session",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Checking app configuration and restoring your sign-in state.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .testTag("launch_loading_indicator")
            )
        }
    }
}

@Composable
private fun BootstrapRecoveryScreen(
    errorMessage: String?,
    hasActiveBusinessId: Boolean,
    isSwahili: Boolean,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    val posColors = LocalPosColors.current
    val guidance = remember(errorMessage, hasActiveBusinessId, isSwahili) {
        classifyStartupRecovery(
            errorMessage = errorMessage,
            hasActiveBusinessId = hasActiveBusinessId,
            isSwahili = isSwahili
        )
    }
    val badgeColor = when (guidance.category) {
        StartupRecoveryCategory.NETWORK_OR_TIMEOUT,
        StartupRecoveryCategory.WORKSPACE_MISSING -> posColors.warningContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeTextColor = when (guidance.category) {
        StartupRecoveryCategory.NETWORK_OR_TIMEOUT,
        StartupRecoveryCategory.WORKSPACE_MISSING -> posColors.warning
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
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
            Surface(
                color = badgeColor,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("bootstrap_recovery_category_badge")
            ) {
                Text(
                    text = guidance.badgeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeTextColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            Text(
                text = guidance.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = guidance.description,
                style = MaterialTheme.typography.bodyMedium,
                color = posColors.mutedText
            )
            guidance.technicalDetail?.let { detail ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("bootstrap_retry_button")
            ) {
                Text(if (isSwahili) "Jaribu Tena Kuanzisha Kazi" else "Retry Workspace Setup")
            }
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("bootstrap_sign_out_button")
            ) {
                Text(if (isSwahili) "Ondoka Kwenye Akaunti" else "Sign Out")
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
