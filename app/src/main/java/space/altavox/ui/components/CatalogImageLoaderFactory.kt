package space.altavox.ui.components

import android.content.ComponentCallbacks2
import android.content.Context
import android.util.Base64
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.disk.DiskCache
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.Options
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Buffer
import space.altavox.domain.catalog.CatalogImageStoragePath
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Immutable, content-addressed wrapper for inline `data:image/...;base64,...` URIs.
 * Prevents Base64 decoding on the main/Compose thread and avoids `ByteArray` identity
 * `hashCode()` misses in Coil's memory/disk caches.
 */
data class InlineCatalogImageModel(
    val cacheKey: String,
    val dataUri: String
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is InlineCatalogImageModel && cacheKey == other.cacheKey)

    override fun hashCode(): Int = cacheKey.hashCode()
}

internal fun stableContentHash64Hex(input: String): String {
    var hash = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis (0xcbf29ce484222325)
    val prime = 0x100000001b3L
    for (i in 0 until input.length) {
        hash = hash xor input[i].code.toLong()
        hash *= prime
    }
    return "${input.length}_${java.lang.Long.toHexString(hash)}"
}

class InlineCatalogImageKeyer : Keyer<InlineCatalogImageModel> {
    override fun key(data: InlineCatalogImageModel, options: Options): String = data.cacheKey
}

class InlineCatalogImageFetcher(
    private val data: InlineCatalogImageModel,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        if (data.dataUri.length > CatalogImageStoragePath.MAX_DATA_URI_CHARS) return null
        val markerIdx = data.dataUri.indexOf(";base64,", ignoreCase = true)
        if (markerIdx <= 0) return null
        val header = data.dataUri.substring(0, markerIdx)
        val mimeType = header.substringAfter("data:", missingDelimiterValue = "image/jpeg")
            .takeIf { it.startsWith("image/", ignoreCase = true) }
            ?: "image/jpeg"
        val payload = data.dataUri.substring(markerIdx + ";base64,".length)
        val bytes = runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val buffer = Buffer().write(bytes)
        return SourceResult(
            source = ImageSource(buffer, options.context),
            mimeType = mimeType,
            dataSource = DataSource.MEMORY
        )
    }

    class Factory : Fetcher.Factory<InlineCatalogImageModel> {
        override fun create(
            data: InlineCatalogImageModel,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = InlineCatalogImageFetcher(data, options)
    }
}

object CatalogImageLoaderFactory {
    private const val DISK_CACHE_DIR = "catalog_image_cache"
    private const val MAX_DISK_CACHE_BYTES = 80L * 1024L * 1024L // 80 MB
    private const val MEMORY_CACHE_PERCENT = 0.18

    fun create(context: Context): ImageLoader {
        val appContext = context.applicationContext
        val dispatcher = Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 6
        }
        val imageHttpClient = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        return ImageLoader.Builder(appContext)
            .okHttpClient(imageHttpClient)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(MEMORY_CACHE_PERCENT)
                    .strongReferencesEnabled(true)
                    .weakReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, DISK_CACHE_DIR))
                    .maxSizeBytes(MAX_DISK_CACHE_BYTES)
                    .build()
            }
            .components {
                add(InlineCatalogImageKeyer())
                add(InlineCatalogImageFetcher.Factory())
            }
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .crossfade(120)
            .build()
    }

    fun handleTrimMemory(context: Context, level: Int) {
        val memoryCache = runCatching { Coil.imageLoader(context.applicationContext).memoryCache }.getOrNull()
            ?: return
        @Suppress("DEPRECATION")
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                memoryCache.clear()
            }
            else -> {
                memoryCache.trimMemory(level)
            }
        }
    }
}
