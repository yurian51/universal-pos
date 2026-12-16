package space.altavox.data.catalog

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageStoragePath
import space.altavox.domain.catalog.StagedCatalogImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Production Android Photo Picker & URI staging pipeline for product catalog artwork.
 *
 * Design guarantees:
 * 1. Runs strictly off the main thread (`Dispatchers.IO`).
 * 2. Copies picked `content://` or `file://` streams in a SINGLE read pass to app-private temp storage
 *    immediately on selection so temporary Photo Picker URI permissions cannot expire mid-edit or offline.
 * 3. Validates real encoded image bytes (rejecting empty/non-image/corrupt inputs rather than trusting file extension).
 * 4. Reads EXIF orientation and normalizes upright pixels cleanly.
 * 5. Downsamples oversized photos via `inJustDecodeBounds` + `inSampleSize` (or API 28+ `ImageDecoder`)
 *    without loading multi-megapixel bitmaps into memory.
 * 6. Normalizes output to JPEG/PNG within `CatalogImageStoragePath.MAX_UPLOAD_BYTES` (2 MiB).
 */
object CatalogImageProcessor {
    private const val STAGING_DIR_NAME = "catalog_staged_images"

    fun stagingDirectory(context: Context): File =
        File(context.applicationContext.filesDir, STAGING_DIR_NAME).apply { mkdirs() }

    suspend fun stageSelectedUri(
        context: Context,
        uri: Uri,
        stagingDir: File = stagingDirectory(context),
        previousStagedPath: String? = null
    ): Result<StagedCatalogImage> = withContext(Dispatchers.IO) {
        runCatching {
            coroutineContext.ensureActive()
            stagingDir.mkdirs()

            val tempRawFile = File(stagingDir, "raw_${UUID.randomUUID()}.tmp")
            val imageId = "img_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            var tempOutputFile: File? = null
            var decodedBitmap: Bitmap? = null
            var orientedBitmap: Bitmap? = null

            try {
                copyUriToTempFile(context.applicationContext, uri, tempRawFile)
                coroutineContext.ensureActive()

                val detectedFormat = inspectImageBytes(tempRawFile)
                val exifOrientation = readExifOrientation(tempRawFile)

                val decoded = decodeSampledBitmap(tempRawFile, CatalogImageStoragePath.MAX_CATALOG_DIMENSION_PX)
                    ?: throw CatalogImageDiagnosticException(
                        CatalogImageDiagnostic(
                            errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                            userMessage = "Selected image could not be decoded. It may be corrupted.",
                            stage = "image_decode",
                            retryable = false
                        )
                    )
                decodedBitmap = decoded

                coroutineContext.ensureActive()
                val upright = applyExifOrientation(decoded, exifOrientation)
                if (upright !== decoded) {
                    orientedBitmap = upright
                }

                val hasAlpha = bitmapHasTransparency(upright)
                val preservePng = detectedFormat == EncodedImageKind.PNG && hasAlpha
                val targetExtension = if (preservePng) "png" else "jpg"
                val targetMimeType = if (preservePng) "image/png" else "image/jpeg"

                val outTemp = File(stagingDir, "$imageId.$targetExtension.tmp")
                tempOutputFile = outTemp

                val (finalWidth, finalHeight, finalBytes) = writeNormalizedImageWithinLimit(
                    source = upright,
                    preservePng = preservePng,
                    maxBytes = CatalogImageStoragePath.MAX_UPLOAD_BYTES,
                    targetFile = outTemp
                )

                val finalFile = File(stagingDir, "$imageId.$targetExtension")
                if (finalFile.exists()) {
                    finalFile.delete()
                }
                if (!outTemp.renameTo(finalFile)) {
                    outTemp.copyTo(finalFile, overwrite = true)
                    outTemp.delete()
                }

                if (!previousStagedPath.isNullOrBlank()) {
                    deleteStagedFileSafely(stagingDir, previousStagedPath)
                }

                StagedCatalogImage(
                    imageId = imageId,
                    stagedFilePath = finalFile.absolutePath,
                    mimeType = targetMimeType,
                    extension = targetExtension,
                    byteSize = finalBytes,
                    widthPx = finalWidth,
                    heightPx = finalHeight,
                    contentSha256 = sha256Hex(finalFile)
                )
            } catch (throwable: Throwable) {
                tempOutputFile?.delete()
                throw throwable
            } finally {
                tempRawFile.delete()
                if (orientedBitmap != null && orientedBitmap !== decodedBitmap && !orientedBitmap.isRecycled) {
                    orientedBitmap.recycle()
                }
                if (decodedBitmap != null && !decodedBitmap.isRecycled) {
                    decodedBitmap.recycle()
                }
            }
        }
    }

    fun deleteStagedFileSafely(stagingDir: File, filePath: String) {
        val trimmed = filePath.trim()
        if (trimmed.isBlank()) return
        runCatching {
            val candidate = File(trimmed).canonicalFile
            val root = stagingDir.canonicalFile
            if (candidate.path.startsWith(root.path + File.separator) && candidate.exists()) {
                candidate.delete()
            }
        }
    }

    internal fun copyUriToTempFile(context: Context, uri: Uri, destFile: File) {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme.isBlank() || (scheme != ContentResolver.SCHEME_CONTENT && scheme != ContentResolver.SCHEME_FILE)) {
            throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                    userMessage = "Unsupported image URI scheme.",
                    stage = "uri_open",
                    retryable = false
                )
            )
        }

        val inputStream = try {
            if (scheme == ContentResolver.SCHEME_FILE) {
                val file = uri.path?.let(::File)
                    ?: throw FileNotFoundException("Empty file URI path")
                if (!file.exists() || !file.canRead()) {
                    throw FileNotFoundException("File is missing or unreadable")
                }
                file.inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            }
        } catch (sec: SecurityException) {
            throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_URI_PERMISSION_DENIED,
                    userMessage = "Permission to read the selected image expired. Please pick the image again.",
                    stage = "uri_open",
                    retryable = false
                ),
                sec
            )
        } catch (fnf: FileNotFoundException) {
            throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                    userMessage = "Unable to read selected image. The photo may have been moved or deleted.",
                    stage = "uri_open",
                    retryable = false
                ),
                fnf
            )
        } catch (err: Exception) {
            throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                    userMessage = "Unable to open selected image stream.",
                    stage = "uri_open",
                    retryable = false
                ),
                err
            )
        } ?: throw CatalogImageDiagnosticException(
            CatalogImageDiagnostic(
                errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                userMessage = "Unable to read selected image.",
                stage = "uri_open",
                retryable = false
            )
        )

        var totalBytes = 0L
        try {
            inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > CatalogImageStoragePath.MAX_IMAGE_SOURCE_BYTES) {
                            throw CatalogImageDiagnosticException(
                                CatalogImageDiagnostic(
                                    errorCode = CatalogImageErrorCode.IMAGE_TOO_LARGE,
                                    userMessage = "Selected image exceeds the 32 MB raw input limit.",
                                    stage = "uri_copy",
                                    retryable = false
                                )
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
        } catch (diag: CatalogImageDiagnosticException) {
            throw diag
        } catch (sec: SecurityException) {
            throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_URI_PERMISSION_DENIED,
                    userMessage = "Permission to read the selected image was revoked while reading.",
                    stage = "uri_copy",
                    retryable = false
                ),
                sec
            )
        } catch (err: Exception) {
            throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                    userMessage = "Failed while reading the selected image.",
                    stage = "uri_copy",
                    retryable = false
                ),
                err
            )
        }

        if (totalBytes <= 0L) {
            throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                    userMessage = "Selected image file is empty.",
                    stage = "uri_copy",
                    retryable = false
                )
            )
        }
    }

    internal enum class EncodedImageKind {
        JPEG, PNG, WEBP, OTHER_SUPPORTED
    }

    internal fun inspectImageBytes(file: File): EncodedImageKind {
        val header = ByteArray(16)
        val headerLen = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(0)
        if (headerLen <= 0) {
            throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                    userMessage = "Selected image file is empty.",
                    stage = "header_inspect",
                    retryable = false
                )
            )
        }

        val detected = when {
            headerLen >= 3 &&
                header[0] == 0xFF.toByte() &&
                header[1] == 0xD8.toByte() &&
                header[2] == 0xFF.toByte() -> EncodedImageKind.JPEG

            headerLen >= 8 &&
                header[0] == 0x89.toByte() &&
                header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() &&
                header[3] == 0x47.toByte() -> EncodedImageKind.PNG

            headerLen >= 12 &&
                header[0] == 'R'.code.toByte() &&
                header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() &&
                header[3] == 'F'.code.toByte() &&
                header[8] == 'W'.code.toByte() &&
                header[9] == 'E'.code.toByte() &&
                header[10] == 'B'.code.toByte() &&
                header[11] == 'P'.code.toByte() -> EncodedImageKind.WEBP

            else -> {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val mime = bounds.outMimeType?.lowercase().orEmpty()
                if (bounds.outWidth > 0 && bounds.outHeight > 0 && mime.startsWith("image/")) {
                    if (mime == "image/svg+xml") {
                        throw CatalogImageDiagnosticException(
                            CatalogImageDiagnostic(
                                errorCode = CatalogImageErrorCode.IMAGE_FORMAT_UNSUPPORTED,
                                userMessage = "SVG images are not supported for catalog items. Select a JPEG, PNG, or WEBP photo.",
                                stage = "header_inspect",
                                retryable = false
                            )
                        )
                    }
                    EncodedImageKind.OTHER_SUPPORTED
                } else {
                    throw CatalogImageDiagnosticException(
                        CatalogImageDiagnostic(
                            errorCode = CatalogImageErrorCode.IMAGE_FORMAT_UNSUPPORTED,
                            userMessage = "Selected file is not a supported image format (JPEG, PNG, or WEBP).",
                            stage = "header_inspect",
                            retryable = false
                        )
                    )
                }
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (detected != EncodedImageKind.OTHER_SUPPORTED && (bounds.outWidth <= 0 || bounds.outHeight <= 0)) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                throw CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                        userMessage = "Selected image appears damaged or truncated.",
                        stage = "bounds_inspect",
                        retryable = false
                    )
                )
            }
        }
        return detected
    }

    internal fun readExifOrientation(file: File): Int = runCatching {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    internal fun decodeSampledBitmap(file: File, maxDimensionPx: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW > 0 && rawH > 0) {
            var sampleSize = 1
            while ((rawW / sampleSize) > maxDimensionPx * 2 || (rawH / sampleSize) > maxDimensionPx * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            if (decoded != null) return decoded
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width.coerceAtLeast(1)
                    val h = info.size.height.coerceAtLeast(1)
                    val longest = max(w, h)
                    if (longest > maxDimensionPx) {
                        val ratio = maxDimensionPx.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * ratio).roundToInt().coerceAtLeast(1),
                            (h * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
        }
        return null
    }

    internal fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return source
        }
        return runCatching {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }.getOrDefault(source)
    }

    internal fun bitmapHasTransparency(bitmap: Bitmap): Boolean {
        if (bitmap.config == Bitmap.Config.RGB_565) return false
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return false
        val stepX = (w / 32).coerceAtLeast(1)
        val stepY = (h / 32).coerceAtLeast(1)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                if ((bitmap.getPixel(x, y) ushr 24) < 0xFF) {
                    return true
                }
                x += stepX
            }
            y += stepY
        }
        return bitmap.hasAlpha()
    }

    private fun writeNormalizedImageWithinLimit(
        source: Bitmap,
        preservePng: Boolean,
        maxBytes: Long,
        targetFile: File
    ): Triple<Int, Int, Long> {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val baseScale = (CatalogImageStoragePath.MAX_CATALOG_DIMENSION_PX.toFloat() / longest.toFloat()).coerceAtMost(1f)
        val scales = listOf(baseScale, baseScale * 0.78f, baseScale * 0.58f, baseScale * 0.42f)

        for ((scaleIndex, scale) in scales.withIndex()) {
            val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
            val resized = if (targetW == source.width && targetH == source.height) {
                source
            } else {
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            }

            try {
                if (preservePng && scaleIndex == 0) {
                    val pngBytes = ByteArrayOutputStream().use { baos ->
                        resized.compress(Bitmap.CompressFormat.PNG, 100, baos)
                        baos.toByteArray()
                    }
                    if (pngBytes.size <= maxBytes) {
                        FileOutputStream(targetFile).use { it.write(pngBytes); it.flush() }
                        return Triple(targetW, targetH, pngBytes.size.toLong())
                    }
                }

                // Flatten alpha onto white before JPEG compression so transparent assets render cleanly.
                val composited = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(composited)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(resized, 0f, 0f, null)

                    for (quality in listOf(90, 82, 72, 60, 48)) {
                        val jpgBytes = ByteArrayOutputStream().use { baos ->
                            composited.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                            baos.toByteArray()
                        }
                        if (jpgBytes.size <= maxBytes) {
                            FileOutputStream(targetFile).use { it.write(jpgBytes); it.flush() }
                            return Triple(targetW, targetH, jpgBytes.size.toLong())
                        }
                    }
                } finally {
                    composited.recycle()
                }
            } finally {
                if (resized !== source) resized.recycle()
            }
        }

        throw CatalogImageDiagnosticException(
            CatalogImageDiagnostic(
                errorCode = CatalogImageErrorCode.IMAGE_TOO_LARGE,
                userMessage = "Selected image exceeds the 2 MB catalog limit even after compression.",
                stage = "image_compress",
                retryable = false
            )
        )
    }

    internal fun encodeCompactDataUriFromStagedFile(stagedFile: File): String {
        val decoded = decodeSampledBitmap(stagedFile, 480)
            ?: throw CatalogImageDiagnosticException(
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                    userMessage = "Unable to decode staged image.",
                    stage = "compact_data_uri",
                    retryable = false
                )
            )
        try {
            val orientation = readExifOrientation(stagedFile)
            val upright = applyExifOrientation(decoded, orientation)
            try {
                val longest = max(upright.width, upright.height).coerceAtLeast(1)
                val baseScale = (480f / longest.toFloat()).coerceAtMost(1f)
                for (scale in listOf(baseScale, baseScale * 0.78f, baseScale * 0.58f, baseScale * 0.42f)) {
                    val targetW = (upright.width * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (upright.height * scale).roundToInt().coerceAtLeast(1)
                    val resized = if (targetW == upright.width && targetH == upright.height) {
                        upright
                    } else {
                        Bitmap.createScaledBitmap(upright, targetW, targetH, true)
                    }
                    val composited = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    try {
                        val canvas = Canvas(composited)
                        canvas.drawColor(Color.WHITE)
                        canvas.drawBitmap(resized, 0f, 0f, null)
                        for (quality in listOf(84, 74, 62, 50, 38)) {
                            val out = ByteArrayOutputStream()
                            composited.compress(Bitmap.CompressFormat.JPEG, quality, out)
                            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                            val dataUri = "data:image/jpeg;base64,$encoded"
                            if (dataUri.length <= CatalogImageStoragePath.MAX_DATA_URI_CHARS) {
                                return dataUri
                            }
                        }
                    } finally {
                        if (resized !== upright) resized.recycle()
                        composited.recycle()
                    }
                }
            } finally {
                if (upright !== decoded && !upright.isRecycled) upright.recycle()
            }
        } finally {
            if (!decoded.isRecycled) decoded.recycle()
        }
        throw CatalogImageDiagnosticException(
            CatalogImageDiagnostic(
                errorCode = CatalogImageErrorCode.IMAGE_TOO_LARGE,
                userMessage = "Catalog image could not be compressed within the inline fallback limit.",
                stage = "compact_data_uri",
                retryable = false
            )
        )
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
