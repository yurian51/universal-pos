package space.altavox.data.remote

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlatformAdminFirestoreTest {

    @Test
    fun `isFirestorePermissionDenied detects direct and wrapped permission denied exceptions`() {
        val direct = FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        assertTrue(direct.isFirestorePermissionDenied())

        val wrapped = IllegalStateException("Sync failed", RuntimeException(direct))
        assertTrue(wrapped.isFirestorePermissionDenied())
    }

    @Test
    fun `isFirestorePermissionDenied ignores other firestore errors and generic exceptions`() {
        val unavailable = FirebaseFirestoreException(
            "Service unavailable",
            FirebaseFirestoreException.Code.UNAVAILABLE
        )
        assertFalse(unavailable.isFirestorePermissionDenied())
        assertFalse(IllegalArgumentException("Bad input").isFirestorePermissionDenied())
    }

    @Test
    fun `platform admin session binds strictly to active uid and updates reactive flow`() = runBlocking {
        PlatformAdminSession.update("admin_uid_1", true)
        assertTrue(PlatformAdminSession.isPlatformAdminFor("admin_uid_1"))
        assertTrue(PlatformAdminSession.observeIsPlatformAdminFor("admin_uid_1").first())
        assertFalse(PlatformAdminSession.isPlatformAdminFor("other_uid"))
        assertFalse(PlatformAdminSession.observeIsPlatformAdminFor("other_uid").first())
        assertFalse(PlatformAdminSession.isPlatformAdminFor(null))
        assertFalse(PlatformAdminSession.observeIsPlatformAdminFor(null).first())

        PlatformAdminSession.update(null, false)
        assertFalse(PlatformAdminSession.isPlatformAdminFor("admin_uid_1"))
        assertFalse(PlatformAdminSession.observeIsPlatformAdminFor("admin_uid_1").first())
    }
}
