package space.altavox.data.trust

import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import space.altavox.domain.trust.TrustDocumentType
import space.altavox.domain.trust.TrustOcrExtractionResult
import space.altavox.domain.trust.UniversalTrustOcrParser
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UniversalTrustOcrService @Inject constructor() {

    /**
     * Runs on-device ML Kit text recognition strictly off the main thread.
     * Results NEVER grant verification automatically; they assist manual review & mismatch detection.
     */
    suspend fun extractFromImageBytes(
        imageBytes: ByteArray,
        hintDocumentType: TrustDocumentType? = null,
        submittedFullName: String = "",
        submittedDocumentNumber: String = "",
        submittedTinNumber: String = "",
        submittedRegistrationNumber: String = ""
    ): TrustOcrExtractionResult = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, 1600, 1600)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, decodeOpts)
                ?: return@withContext TrustOcrExtractionResult(
                    rawTextPreview = "",
                    detectedDocumentType = hintDocumentType,
                    qualityWarnings = listOf("OCR unavailable for non-raster file (e.g., PDF); proceed with manual review."),
                    confidenceScore = 0f
                )
            try {
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val result = recognizer.process(inputImage).await()
                UniversalTrustOcrParser.parseExtractedText(
                    rawText = result.text,
                    hintDocumentType = hintDocumentType,
                    submittedFullName = submittedFullName,
                    submittedDocumentNumber = submittedDocumentNumber,
                    submittedTinNumber = submittedTinNumber,
                    submittedRegistrationNumber = submittedRegistrationNumber
                )
            } finally {
                bitmap.recycle()
            }
        }.getOrElse {
            TrustOcrExtractionResult(
                rawTextPreview = "",
                detectedDocumentType = hintDocumentType,
                qualityWarnings = listOf("OCR extraction skipped: ${it.message ?: "unavailable on device"}"),
                confidenceScore = 0f
            )
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
