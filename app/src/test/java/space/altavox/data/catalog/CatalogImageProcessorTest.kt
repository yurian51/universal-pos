package space.altavox.data.catalog

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageStoragePath
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogImageProcessorTest {

    private lateinit var context: Context
    private lateinit var stagingDir: File
    private lateinit var tempSourceDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        stagingDir = File(context.filesDir, "test_catalog_staging_${System.nanoTime()}").apply { mkdirs() }
        tempSourceDir = File(context.cacheDir, "test_catalog_sources_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        stagingDir.deleteRecursively()
        tempSourceDir.deleteRecursively()
    }

    @Test
    fun stageSelectedUri_normalizesJpegAndSurvivesSourceDeletion() = runTest {
        val srcFile = File(tempSourceDir, "sample.jpg")
        val bmp = Bitmap.createBitmap(1800, 1200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(32, 120, 190))
        }
        try {
            FileOutputStream(srcFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
        } finally {
            bmp.recycle()
        }

        val staged = CatalogImageProcessor.stageSelectedUri(
            context = context,
            uri = Uri.fromFile(srcFile),
            stagingDir = stagingDir
        ).getOrThrow()

        // Delete original source to verify Photo Picker permission/file independence.
        assertTrue(srcFile.delete())

        val stagedFile = File(staged.stagedFilePath)
        assertTrue(stagedFile.exists())
        assertEquals("image/jpeg", staged.mimeType)
        assertEquals("jpg", staged.extension)
        assertTrue(staged.byteSize in 1L..CatalogImageStoragePath.MAX_UPLOAD_BYTES)
        assertTrue(staged.widthPx <= CatalogImageStoragePath.MAX_CATALOG_DIMENSION_PX)
        assertTrue(staged.heightPx <= CatalogImageStoragePath.MAX_CATALOG_DIMENSION_PX)
        assertEquals(64, staged.contentSha256.length)
    }

    @Test
    fun stageSelectedUri_appliesExifRotate90ToProduceUprightDimensions() = runTest {
        val srcFile = File(tempSourceDir, "rotated.jpg")
        val bmp = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.GREEN)
        }
        try {
            FileOutputStream(srcFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
        } finally {
            bmp.recycle()
        }
        ExifInterface(srcFile.absolutePath).apply {
            setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_ROTATE_90.toString()
            )
            saveAttributes()
        }

        val staged = CatalogImageProcessor.stageSelectedUri(
            context = context,
            uri = Uri.fromFile(srcFile),
            stagingDir = stagingDir
        ).getOrThrow()

        assertEquals(60, staged.widthPx)
        assertEquals(120, staged.heightPx)
    }

    @Test
    fun stageSelectedUri_preservesPngFormatWhenAlphaChannelPresent() = runTest {
        val srcFile = File(tempSourceDir, "transparent_logo.png")
        val bmp = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            setPixel(40, 40, Color.RED)
        }
        try {
            FileOutputStream(srcFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            bmp.recycle()
        }

        val staged = CatalogImageProcessor.stageSelectedUri(
            context = context,
            uri = Uri.fromFile(srcFile),
            stagingDir = stagingDir
        ).getOrThrow()

        assertEquals("image/png", staged.mimeType)
        assertEquals("png", staged.extension)
    }

    @Test
    fun stageSelectedUri_deletesPreviousStagedFileWhenReplaced() = runTest {
        val firstFile = File(tempSourceDir, "first.jpg")
        val secondFile = File(tempSourceDir, "second.jpg")
        listOf(firstFile to Color.RED, secondFile to Color.BLUE).forEach { (file, color) ->
            val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            try {
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            } finally {
                bmp.recycle()
            }
        }

        val firstStaged = CatalogImageProcessor.stageSelectedUri(
            context = context,
            uri = Uri.fromFile(firstFile),
            stagingDir = stagingDir
        ).getOrThrow()
        assertTrue(File(firstStaged.stagedFilePath).exists())

        val secondStaged = CatalogImageProcessor.stageSelectedUri(
            context = context,
            uri = Uri.fromFile(secondFile),
            stagingDir = stagingDir,
            previousStagedPath = firstStaged.stagedFilePath
        ).getOrThrow()

        assertFalse(File(firstStaged.stagedFilePath).exists())
        assertTrue(File(secondStaged.stagedFilePath).exists())
    }

    @Test
    fun stageSelectedUri_mapsMissingFileAndCorruptNonImageInputsToSpecificErrorCodes() = runTest {
        val missingRes = CatalogImageProcessor.stageSelectedUri(
            context = context,
            uri = Uri.fromFile(File(tempSourceDir, "does_not_exist.jpg")),
            stagingDir = stagingDir
        )
        assertTrue(missingRes.isFailure)
        val missingDiag = missingRes.exceptionOrNull() as CatalogImageDiagnosticException
        assertEquals(CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE, missingDiag.errorCode)

        val spoofedJpg = File(tempSourceDir, "not_an_image.jpg").apply {
            writeText("<svg xmlns=\"http://www.w3.org/2000/svg\"><rect width=\"10\" height=\"10\"/></svg>")
        }
        val unsupportedRes = CatalogImageProcessor.stageSelectedUri(
            context = context,
            uri = Uri.fromFile(spoofedJpg),
            stagingDir = stagingDir
        )
        assertTrue(unsupportedRes.isFailure)
        val unsupportedDiag = unsupportedRes.exceptionOrNull() as CatalogImageDiagnosticException
        assertEquals(CatalogImageErrorCode.IMAGE_FORMAT_UNSUPPORTED, unsupportedDiag.errorCode)
    }

    @Test
    fun stageSelectedUri_mapsSecurityExceptionFromContentProviderToPermissionDenied() = runTest {
        Robolectric.buildContentProvider(DenyingImageProvider::class.java)
            .create("space.altavox.test.denying.provider")

        val deniedUri = Uri.parse("content://space.altavox.test.denying.provider/photo/1")
        val res = CatalogImageProcessor.stageSelectedUri(
            context = context,
            uri = deniedUri,
            stagingDir = stagingDir
        )
        assertTrue(res.isFailure)
        val diag = res.exceptionOrNull() as CatalogImageDiagnosticException
        assertEquals(CatalogImageErrorCode.IMAGE_URI_PERMISSION_DENIED, diag.errorCode)
    }

    class DenyingImageProvider : ContentProvider() {
        override fun onCreate(): Boolean = true
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            throw SecurityException("Photo Picker temporary permission expired")
        }
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? = null
        override fun getType(uri: Uri): String = "image/jpeg"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?
        ): Int = 0
    }
}
