package space.altavox.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import space.altavox.domain.model.PlatformAdminAccess

internal object PlatformAdminSession {
    @Volatile
    private var resolvedSession: Pair<String, Boolean>? = null

    fun isPlatformAdminFor(uid: String?): Boolean =
        uid != null && resolvedSession?.let { it.first == uid && it.second } == true

    fun update(uid: String?, isPlatformAdmin: Boolean) {
        resolvedSession = uid?.let { it to isPlatformAdmin }
    }
}

internal suspend fun FirebaseAuth.isVerifiedPlatformAdmin(forceRefresh: Boolean = false): Boolean {
    val user = currentUser ?: return false
    if (!user.isEmailVerified) return false
    val tokenResult = try {
        user.getIdToken(forceRefresh).await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return false
    }
    val claims = tokenResult.claims
    val provider = tokenResult.signInProvider
        ?: ((claims["firebase"] as? Map<*, *>)?.get("sign_in_provider") as? String)
    return PlatformAdminAccess.isVerifiedPlatformAdminUser(
        email = user.email ?: (claims["email"] as? String),
        isEmailVerified = user.isEmailVerified || (claims["email_verified"] == true),
        signInProvider = provider
    )
}

internal suspend fun FirebaseAuth.resolvePlatformAdminSession(forceRefresh: Boolean = false): Boolean {
    val uid = currentUser?.uid
    if (uid.isNullOrBlank()) {
        PlatformAdminSession.update(null, false)
        return false
    }
    val isAdmin = isVerifiedPlatformAdmin(forceRefresh)
    val sessionStillCurrent = currentUser?.uid == uid
    PlatformAdminSession.update(uid.takeIf { sessionStillCurrent }, isAdmin && sessionStillCurrent)
    return isAdmin && sessionStillCurrent
}

internal fun Throwable.isFirestorePermissionDenied(): Boolean =
    generateSequence(this) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .any { it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED }

internal fun CollectionReference.memberScopedQuery(
    uid: String,
    platformAdmin: Boolean = false
): Query = if (platformAdmin) this else whereArrayContains("memberUids", uid)

internal fun <T> CollectionReference.resilientAdminSnapshotsFlow(
    uid: String,
    platformAdmin: Boolean,
    onPrimarySuccess: () -> Unit = {},
    onPermissionFallback: () -> Unit = {},
    mapper: suspend (QuerySnapshot) -> T
): Flow<T> {
    if (!platformAdmin) {
        return whereArrayContains("memberUids", uid)
            .snapshots()
            .map(mapper)
    }
    var fellBack = false
    return snapshots()
        .map { snapshot ->
            if (!fellBack) onPrimarySuccess()
            mapper(snapshot)
        }
        .catch { error ->
            if (error.isFirestorePermissionDenied()) {
                fellBack = true
                onPermissionFallback()
                emitAll(
                    whereArrayContains("memberUids", uid)
                        .snapshots()
                        .map(mapper)
                )
            } else {
                throw error
            }
        }
}

internal suspend fun CollectionReference.resilientAdminGet(
    uid: String,
    platformAdmin: Boolean,
    onPrimarySuccess: () -> Unit = {},
    onPermissionFallback: () -> Unit = {}
): QuerySnapshot {
    if (!platformAdmin) {
        return whereArrayContains("memberUids", uid).get().await()
    }
    return try {
        val snap = get().await()
        onPrimarySuccess()
        snap
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e.isFirestorePermissionDenied()) {
            onPermissionFallback()
            whereArrayContains("memberUids", uid).get().await()
        } else {
            throw e
        }
    }
}
