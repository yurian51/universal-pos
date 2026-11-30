package space.altavox.data.remote

import space.altavox.domain.model.PlatformAdminAccess
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.Query

internal fun FirebaseAuth.isVerifiedPlatformAdmin(): Boolean {
    val user = currentUser ?: return false
    return user.isEmailVerified && PlatformAdminAccess.isAdminEmail(user.email)
}

internal fun CollectionReference.memberScopedQuery(
    uid: String,
    @Suppress("UNUSED_PARAMETER") platformAdmin: Boolean = false
): Query = whereArrayContains("memberUids", uid)
