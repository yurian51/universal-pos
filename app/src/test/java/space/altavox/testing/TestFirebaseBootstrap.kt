package space.altavox.testing

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Test-only FirebaseApp initializer for Robolectric unit tests when google-services.json
 * is intentionally absent from the repository checkout.
 */
object TestFirebaseBootstrap {
    fun ensureInitialized(context: Context) {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) return
        if (FirebaseApp.initializeApp(appContext) != null) return
        val options = FirebaseOptions.Builder()
            .setApplicationId("1:000000000000:android:robolectrictest")
            .setApiKey("robolectric-test-only-key")
            .setProjectId("universal-pos-robolectric-test")
            .build()
        FirebaseApp.initializeApp(appContext, options)
    }
}
