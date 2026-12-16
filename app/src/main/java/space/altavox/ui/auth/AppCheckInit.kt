package space.altavox.ui.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import space.altavox.BuildConfig
import space.altavox.R

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"

/**
 * Coordinates App Check setup off the main thread during startup while allowing callers such as
 * AuthViewModel and workspace services to await completion before issuing Firebase requests.
 */
object AppCheckCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    @Volatile
    private var readySignal: CompletableDeferred<Unit> = CompletableDeferred(Unit)

    @Volatile
    private var configured = false

    @Volatile
    private var inFlight = false

    fun configureAppCheckAsync(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        val currentSignal = synchronized(lock) {
            if (!configured && !inFlight) {
                readySignal = CompletableDeferred()
            }
            inFlight = true
            readySignal
        }
        scope.launch {
            try {
                configureAppCheckInternal(appContext, debugToken)
                configured = true
            } finally {
                synchronized(lock) {
                    inFlight = false
                    if (!currentSignal.isCompleted) {
                        currentSignal.complete(Unit)
                    }
                    if (!readySignal.isCompleted) {
                        readySignal.complete(Unit)
                    }
                }
            }
        }
    }

    internal fun markConfiguredSync() {
        synchronized(lock) {
            configured = true
            inFlight = false
            if (!readySignal.isCompleted) {
                readySignal.complete(Unit)
            }
        }
    }

    suspend fun awaitAppCheckReady() {
        readySignal.await()
    }
}

/**
 * Configures Firebase App Check synchronously before UI rendering, ViewModels, or Firebase calls.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    configureAppCheckInternal(context.applicationContext, intent?.getStringExtra(DEBUG_TOKEN_EXTRA))
    AppCheckCoordinator.markConfiguredSync()
}

private fun configureAppCheckInternal(context: Context, debugToken: String?) {
    try {
        val firebaseApp = FirebaseApp.getApps(context).firstOrNull()
            ?: FirebaseApp.initializeApp(context)
        if (firebaseApp == null) {
            Log.w(TAG, "Skipping Firebase App Check setup: default FirebaseApp is not configured.")
            return
        }

        if (BuildConfig.DEBUG) {
            installDebugAppCheckProvider(context, firebaseApp, debugToken)
        } else {
            val siteKey = runCatching { context.getString(R.string.recaptcha_site_key) }.getOrNull().orEmpty()
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key resource string is missing or blank.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
