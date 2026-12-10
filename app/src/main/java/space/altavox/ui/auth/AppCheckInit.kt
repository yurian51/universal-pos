package space.altavox.ui.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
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
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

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

    suspend fun awaitAppCheckReady() {
        readySignal.await()
    }
}

/**
 * Configures Firebase App Check before Firebase calls execute. Kept synchronous for direct
 * callers and tests while startup invokes [AppCheckCoordinator.configureAppCheckAsync].
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    configureAppCheckInternal(context.applicationContext, intent?.getStringExtra(DEBUG_TOKEN_EXTRA))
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
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                if (prefs.getString(DEBUG_SECRET_KEY, null) != debugToken) {
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, debugToken)
                        .commit()
                }
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            ).takeIf { it != 0 } ?: R.string.recaptcha_site_key
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
