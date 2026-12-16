package space.altavox.ui.auth

import android.content.Context
import com.google.firebase.FirebaseApp

internal fun installDebugAppCheckProvider(
    context: Context,
    firebaseApp: FirebaseApp,
    debugToken: String?
) {
    // Intentionally empty: release builds must never bundle or install the debug App Check provider.
}
