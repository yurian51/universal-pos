package com.example

import android.os.Bundle
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.PosDatabase
import com.example.data.remote.PosRepository
import com.example.data.security.PosLocalPreferences
import com.example.data.security.PosPreferencesStore
import com.example.domain.model.AppBrand
import com.example.ui.PosViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.configureAppCheck
import com.example.ui.auth.signOutUser
import com.example.ui.navigation.PosAppScaffold
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPosColors
import com.example.ui.theme.UniversalPosTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge and mount Compose UI
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val prefsStore = remember(context) { PosPreferencesStore(context.applicationContext) }
            val prefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = PosLocalPreferences())
            val systemDark = isSystemInDarkTheme()
            val hasInternet by remember(context) { context.networkConnectivityFlow() }.collectAsStateWithLifecycle(initialValue = false)
            val isDarkTheme = prefs.darkTheme ?: systemDark
            var showSplash by remember { mutableStateOf(true) }

            LaunchedEffect(Unit) {
                prefsStore.ensureDeviceSessionId()
                delay(700L)
                showSplash = false
            }

            UniversalPosTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (showSplash) {
                        SplashScreenView(onDismiss = { showSplash = false })
                    } else {
                        AppNavigation(
                            auth = Firebase.auth,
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


private fun Context.networkConnectivityFlow(): Flow<Boolean> = callbackFlow {
    val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    fun hasValidatedInternet(): Boolean {
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(hasValidatedInternet())
        }

        override fun onLost(network: Network) {
            trySend(hasValidatedInternet())
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            trySend(
                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            )
        }
    }

    trySend(hasValidatedInternet())
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(
    auth: FirebaseAuth,
    isDarkTheme: Boolean = false,
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null,
    onToggleDarkTheme: () -> Unit = {},
    hasInternet: Boolean = false
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val signedInUser = currentUser
    if (signedInUser == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(signedInUser.uid) {
            val viewModel: PosViewModel = viewModel(
                key = signedInUser.uid,
                factory = viewModelFactory {
                    initializer {
                        val appContext = context.applicationContext
                        val databaseId = appContext.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        val localDb = PosDatabase.getInstance(appContext)
                        val repository = PosRepository(db, localDb, auth)
                        PosViewModel(
                            repository = repository,
                            currentUserId = signedInUser.uid,
                            userDisplayName = signedInUser.displayName ?: "Store Manager",
                            userEmail = signedInUser.email ?: ""
                        )
                    }
                }
            )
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
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope
                        )
                    }
                )
            }
        }
    }
}
