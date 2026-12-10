package space.altavox.data.remote

import androidx.annotation.Keep
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.components.Component
import com.google.firebase.components.ComponentRegistrar
import com.google.firebase.iid.internal.FirebaseInstanceIdInternal

/**
 * Replaces the legacy eager firebase-iid Registrar pulled in transitively by firebase-functions.
 * This app does not use FCM topic/token sync; disabling legacy IID startup sync prevents
 * TOO_MANY_REGISTRATIONS errors while satisfying FunctionsRegistrar's FirebaseInstanceIdInternal
 * dependency cleanly.
 */
@Keep
class NoOpInstanceIdRegistrar : ComponentRegistrar {
    override fun getComponents(): List<Component<*>> = listOf(
        Component.builder(FirebaseInstanceIdInternal::class.java)
            .factory { NoOpFirebaseInstanceIdInternal }
            .build()
    )
}

private object NoOpFirebaseInstanceIdInternal : FirebaseInstanceIdInternal {
    override fun getId(): String = ""
    override fun getToken(): String? = null
    override fun getTokenTask(): Task<String> = Tasks.forResult(null)
    override fun deleteToken(authorizedEntity: String, scope: String) = Unit
    override fun addNewTokenListener(listener: FirebaseInstanceIdInternal.NewTokenListener) = Unit
}
