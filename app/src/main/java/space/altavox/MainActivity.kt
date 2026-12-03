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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import space.altavox.ui.auth.AuthScreen
import space.altavox.ui.auth.AuthViewModel
import space.altavox.ui.auth.configureAppCheck
import space.altavox.ui.navigation.PosAppScaffold
import space.altavox.ui.screens.BusinessSetupScreen
import space.altavox.ui.screens.WorkspaceLoadingScreen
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

    private var latestIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        latestIntent = intent
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val prefsStore = remember(context) { PosPreferencesStore(context.applicationContext) }
            val prefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = PosLocalPreferences())
            val systemDark = isSystemInDarkTheme()
            val hasInternet by remember(context) { context.networkConnectivityFlow() }.collectAsStateWithLifecycle(initialValue = false)
            val isDarkTheme = prefs.darkTheme ?: systemDark
            val currentIntent = latestIntent

            var authStackReady by remember { mutableStateOf(false) }
            var isFirebaseInitialized by remember { mutableStateOf(true) }

            LaunchedEffect(Unit) {
                // Allow initial frame & SurfaceSyncGroup window transaction to complete immediately
                withFrameNanos { }
                val initialized = withContext(Dispatchers.IO) {
                    val appCtx = context.applicationContext
                    runCatching { configureAppCheck(appCtx, currentIntent) }
                    val hasFirebase = runCatching {
                        FirebaseApp.getApps(appCtx).isNotEmpty() || FirebaseApp.initializeApp(appCtx) != null
                    }.getOrDefault(false)
                    if (hasFirebase) {
                        runCatching { lazyFirebaseAuth.get() }
                    }
                    runCatching { prefsStore.ensureDeviceSessionId() }
                    hasFirebase
                }
                isFirebaseInitialized = initialized
                authStackReady = true
            }

            LaunchedEffect(currentIntent) {
                if (authStackReady && currentIntent != null) {
                    withContext(Dispatchers.IO) {
                        runCatching { configureAppCheck(context.applicationContext, currentIntent) }
                    }
                }
            }

            UniversalPosTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (!authStackReady) {
                        WorkspaceLoadingScreen(isSwahili = prefs.preferredLanguage == "sw")
                    } else {
                        AppNavigation(
                            isDarkTheme = isDarkTheme,
                            hasInternet = hasInternet,
                            isFirebaseInitialized = isFirebaseInitialized,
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
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestIntent = intent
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
    val firebaseReady = isFirebaseInitialized ?: remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    if (!firebaseReady) {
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
            var workspaceWarm by remember(signedInUser.uid) { mutableStateOf(false) }
            LaunchedEffect(signedInUser.uid) {
                if (!workspaceWarm) {
                    withFrameNanos { }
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
                val activeBusiness = uiState.activeBusiness
                val hasActiveBusinessId = !uiState.userProfile?.activeBusinessId.isNullOrBlank()
                when {
                    uiState.isBootstrapping -> {
                        WorkspaceLoadingScreen(isSwahili = uiState.language == "sw")
                    }
                    activeBusiness == null && (uiState.errorMessage != null || !hasActiveBusinessId) -> {
                        BootstrapRecoveryScreen(
                            errorMessage = uiState.errorMessage ?: "Workspace setup did not finish. Check internet access and retry.",
                            onRetry = { viewModel.retryWorkspaceBootstrap() },
                            onSignOut = {
                                authViewModel.signOut(credentialManager = CredentialManager.create(context))
                            }
                        )
                    }
                    activeBusiness == null -> {
                        WorkspaceLoadingScreen(isSwahili = uiState.language == "sw")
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
