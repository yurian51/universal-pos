package space.altavox.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.storage.StorageException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageStoragePath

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

    @Test
    fun isRemoteObjectMissingError_identifies404DiagnosticAndStorageException() {
        val diagEx = CatalogImageDiagnosticException(
            CatalogImageDiagnostic(
                errorCode = CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND,
                userMessage = "Object does not exist at location.",
                stage = "remote_verify",
                httpStatusCode = 404
            )
        )
        assertTrue(CatalogImageUtils.isRemoteObjectMissingError(diagEx))
        assertTrue(CatalogImageUtils.isRemoteObjectMissingError(RuntimeException("HTTP 404 Not Found")))
        assertFalse(CatalogImageUtils.isRemoteObjectMissingError(IllegalStateException("Network timeout")))
    }

    @Test
    fun buildCatalogImageRequest_variesCacheKeyOnVersionOrUrlChange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val url1 = "https://firebasestorage.googleapis.com/v0/b/b1/o/users%2Fu1%2Fbusinesses%2Fb1%2Fcatalog%2Fp1%2Fi1.jpg?alt=media"
        val url2 = "https://firebasestorage.googleapis.com/v0/b/b1/o/users%2Fu1%2Fbusinesses%2Fb1%2Fcatalog%2Fp1%2Fi2.jpg?alt=media"

        val req1 = CatalogImageUtils.buildCatalogImageRequest(context, url1, "p1", 1000L)
        val req2 = CatalogImageUtils.buildCatalogImageRequest(context, url2, "p1", 2000L)

        assertNotEquals(req1?.memoryCacheKey, req2?.memoryCacheKey)
        assertNotEquals(req1?.diskCacheKey, req2?.diskCacheKey)
    }

    @Test
    fun storagePathHelpers_buildCanonicalRelativePathAndExtractBucketAndPath() {
        val path = CatalogImageStoragePath.canonicalPath("uid_1", "biz_2", "prd_3", "img_4", "jpg")
        assertEquals("users/uid_1/businesses/biz_2/catalog/prd_3/img_4.jpg", path)
        assertFalse(path.startsWith("/"))
        assertTrue(CatalogImageStoragePath.isManagedCatalogPath(path))
        assertTrue(CatalogImageStoragePath.isManagedCatalogPath("users/uid_1/businesses/biz_2/catalog/legacy.png"))
        assertEquals("uid_1", CatalogImageStoragePath.extractOwnerUid(path))

        val encodedUrl = "https://firebasestorage.googleapis.com/v0/b/space-altavox-universalp-c28ef.firebasestorage.app/o/users%2Fuid_1%2Fbusinesses%2Fbiz_2%2Fcatalog%2Fprd_3%2Fimg_4.jpg?alt=media&token=abc"
        assertEquals(
            "space-altavox-universalp-c28ef.firebasestorage.app",
            CatalogImageStoragePath.extractBucketFromStorageUrl(encodedUrl)
        )
        assertEquals(path, CatalogImageStoragePath.extractStoragePathFromUrl(encodedUrl))
        assertNull(
            CatalogImageStoragePath.validateRemoteUrlConsistency(
                encodedUrl,
                "space-altavox-universalp-c28ef.firebasestorage.app"
            )
        )
        assertEquals(
            CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH,
            CatalogImageStoragePath.validateRemoteUrlConsistency(encodedUrl, "wrong-bucket.appspot.com")?.errorCode
        )
    }
}
