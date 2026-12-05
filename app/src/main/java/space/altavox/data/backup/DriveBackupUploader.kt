package space.altavox.data.backup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Uploads a sealed portable backup archive into the user's own Google Drive.
 *
 * Only password-protected portable archives belong here. A device Keystore envelope
 * cannot be restored on another device, so uploading it would give a false sense of recovery.
 * The archive limit matches the restore limit, so every uploaded file is restorable.
 */
class DriveBackupUploader(
    private val client: OkHttpClient = defaultClient()
) {
    suspend fun upload(accessToken: String, fileName: String, sealedArchive: ByteArray): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(accessToken.isNotBlank()) { "Google Drive access is not granted." }
                require(fileName.isNotBlank() && fileName.length <= MAX_FILE_NAME_CHARS && '/' !in fileName) {
                    "Backup file name is invalid."
                }
                require(sealedArchive.isNotEmpty() && sealedArchive.size <= MAX_ARCHIVE_BYTES) {
                    "Backup archive is empty or exceeds the supported size limit."
                }

                val metadata = JSONObject()
                    .put("name", fileName)
                    .put("mimeType", ARCHIVE_MIME_TYPE)
                    .toString()
                val body = MultipartBody.Builder()
                    .setType("multipart/related".toMediaType())
                    .addPart(metadata.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                    .addPart(sealedArchive.toRequestBody(ARCHIVE_MIME_TYPE.toMediaType()))
                    .build()
                val request = Request.Builder()
                    .url(UPLOAD_URL)
                    .header("Authorization", "Bearer $accessToken")
                    .post(body)
                    .build()

                client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "Google Drive upload failed with HTTP ${response.code}." }
                    val responseBody = response.body?.string().orEmpty()
                    JSONObject(responseBody).getString("id")
                }
            }
        }

    companion object {
        const val MAX_ARCHIVE_BYTES = 128 * 1024 * 1024 + 4096
        private const val MAX_FILE_NAME_CHARS = 200
        private const val ARCHIVE_MIME_TYPE = "application/octet-stream"
        private const val JSON_MEDIA_TYPE = "application/json; charset=UTF-8"
        private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
