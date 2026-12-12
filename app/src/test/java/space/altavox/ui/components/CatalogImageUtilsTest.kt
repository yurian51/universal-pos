package space.altavox.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import com.google.firebase.storage.StorageException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogImageUtilsTest {

    @Test
    fun encodeScaledCatalogBitmap_producesCompactDataUriAndDecodesToBytes() {
        val bitmap = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(210, 170, 120))
        }
        try {
            val dataUri = CatalogImageUtils.encodeScaledCatalogBitmap(bitmap)
            assertTrue(dataUri.startsWith("data:image/jpeg;base64,"))
            assertTrue(dataUri.length <= CatalogImageUtils.MAX_CATALOG_IMAGE_URL_CHARS)

            val resolved = CatalogImageUtils.resolveCatalogImageModel(dataUri)
            assertTrue(resolved is ByteArray)
            assertTrue((resolved as ByteArray).isNotEmpty())
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun resolveCatalogImageModel_preservesHttpsUrlsAndHandlesBlank() {
        val url = "https://firebasestorage.googleapis.com/v0/b/demo/o/catalog.jpg?alt=media"
        assertEquals(url, CatalogImageUtils.resolveCatalogImageModel(url))
        assertNull(CatalogImageUtils.resolveCatalogImageModel("   "))
    }

    @Test
    fun isStorageUnavailableFallback_detectsMissingBucketOrObjectAndIgnoresUnrelated() {
        val wrapped = IllegalStateException(
            "Catalog image upload failed (bucket=demo.firebasestorage.app, path=/users/u/catalog/a.jpg): Object does not exist at location.",
            StorageException.fromErrorStatus(com.google.android.gms.common.api.Status(404))
        )
        assertTrue(CatalogImageUtils.isStorageUnavailableFallback(wrapped))
        assertTrue(
            CatalogImageUtils.isStorageUnavailableFallback(
                IllegalStateException("Object does not exist at location.")
            )
        )
        assertFalse(
            CatalogImageUtils.isStorageUnavailableFallback(
                IllegalArgumentException("Select an active business before uploading an image.")
            )
        )
    }
}
