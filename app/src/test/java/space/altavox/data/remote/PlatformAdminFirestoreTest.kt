package space.altavox.data.remote

import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
}
