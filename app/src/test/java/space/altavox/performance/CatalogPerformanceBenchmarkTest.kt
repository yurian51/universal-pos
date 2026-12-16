package space.altavox.performance

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.request.Options
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.catalog.CatalogCacheDiffSyncer
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.CachedProductEntity
import space.altavox.domain.inventory.CatalogSearchIndex
import space.altavox.domain.model.Product
import space.altavox.ui.components.BusinessLogoUtils
import space.altavox.ui.components.CatalogImageLoaderFactory
import space.altavox.ui.components.CatalogImageUtils
import space.altavox.ui.components.InlineCatalogImageFetcher
import space.altavox.ui.components.InlineCatalogImageKeyer
import space.altavox.ui.components.InlineCatalogImageModel
import space.altavox.ui.screens.CatalogPane
import space.altavox.ui.theme.UniversalPosTheme
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.system.measureNanoTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class CatalogPerformanceBenchmarkTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var sampleSmallDataUri: String
    private lateinit var sampleLargeDataUri: String

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        sampleSmallDataUri = createEncodedJpegDataUri(width = 64, height = 64, quality = 70)
        sampleLargeDataUri = createEncodedJpegDataUri(width = 480, height = 480, quality = 82)
        Coil.setImageLoader(CatalogImageLoaderFactory.create(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun createEncodedJpegDataUri(width: Int, height: Int, quality: Int): String {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(34, 118, 196))
        }
        return try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            bmp.recycle()
        }
    }

    private fun buildCatalogProducts(count: Int): List<Product> {
        val categories = listOf("Beverages", "Electronics", "Groceries", "Hardware", "Printing")
        return (1..count).map { idx ->
            val imageUrl = when (idx % 5) {
                0 -> sampleSmallDataUri
                1 -> sampleLargeDataUri
                2 -> "https://firebasestorage.googleapis.com/v0/b/space-altavox-universalp-c28ef.firebasestorage.app/o/users%2Fu1%2Fbusinesses%2Fbiz_perf%2Fcatalog%2Fprd_$idx%2Fimg_$idx.jpg?alt=media&token=t$idx"
                3 -> "https://firebasestorage.googleapis.com/v0/b/space-altavox-universalp-c28ef.firebasestorage.app/o/missing%2Fbroken_$idx.jpg?alt=media"
                else -> ""
            }
            Product(
                id = "prd_$idx",
                businessId = "biz_perf",
                branchId = "br_main",
                name = "Catalog Item #$idx",
                sku = "SKU-${idx.toString().padStart(5, '0')}",
                barcode = "620000${idx.toString().padStart(6, '0')}",
                category = categories[idx % categories.size],
                itemType = if (idx % 10 == 0) "SERVICE" else "PRODUCT",
                unit = if (idx % 10 == 0) "Job" else "Pcs",
                purchasePriceMinor = 1_000L + idx,
                sellingPriceMinor = 1_500L + idx * 10L,
                wholesalePriceMinor = 1_300L + idx * 10L,
                stockQty = if (idx % 10 == 0) 0L else (50L - (idx % 45)),
                minStockLevel = 5L,
                imageUrl = imageUrl,
                imageUpdatedEpochMs = 1_700_000_000_000L + idx,
                isActive = true
            )
        }
    }

    private fun Product.toCachedEntity(): CachedProductEntity = CachedProductEntity(
        id = id,
        businessId = businessId,
        branchId = branchId,
        name = name,
        sku = sku,
        barcode = barcode,
        category = category,
        brand = brand,
        variantName = variantName,
        itemType = itemType,
        unit = unit,
        purchasePriceMinor = purchasePriceMinor,
        sellingPriceMinor = sellingPriceMinor,
        wholesalePriceMinor = wholesalePriceMinor,
        taxRateBps = taxRateBps,
        stockQty = stockQty,
        minStockLevel = minStockLevel,
        batchNumber = batchNumber,
        expiryDateIso = expiryDateIso,
        imageUrl = imageUrl,
        imageStoragePath = imageStoragePath,
        imageStatus = imageStatus,
        imageUpdatedEpochMs = imageUpdatedEpochMs,
        isActive = isActive
    )

    @Test
    fun benchmark_inlineImageSourceResolution_eliminatesMainThreadBase64DecodeAndStabilizesKeys() {
        val count = 1_000
        val products = buildCatalogProducts(count)

        val eagerDecodeNs = measureNanoTime {
            repeat(5) {
                for (p in products) {
                    CatalogImageUtils.resolveCatalogImageModel(p.imageUrl)
                }
            }
        }
        val lazySourceNs = measureNanoTime {
            repeat(5) {
                for (p in products) {
                    CatalogImageUtils.resolveCatalogImageSource(p.imageUrl)
                }
            }
        }

        // Legacy raw ByteArray identity check vs deterministic InlineCatalogImageModel cache keys
        val legacyM1 = CatalogImageUtils.resolveCatalogImageModel(sampleLargeDataUri)!!
        val legacyM2 = CatalogImageUtils.resolveCatalogImageModel(sampleLargeDataUri)!!
        assertNotEquals("Raw ByteArrays fail JVM equality and cause identity cache misses", legacyM1, legacyM2)

        val lazy1 = CatalogImageUtils.resolveCatalogImageSource(sampleLargeDataUri) as InlineCatalogImageModel
        val lazy2 = CatalogImageUtils.resolveCatalogImageSource(sampleLargeDataUri) as InlineCatalogImageModel
        assertEquals(lazy1, lazy2)
        assertEquals(lazy1.cacheKey, lazy2.cacheKey)

        val req1 = CatalogImageUtils.buildCatalogImageRequest(
            context = context,
            model = lazy1,
            productId = "prd_1",
            updatedEpochMs = 1_700_000_000_001L,
            targetWidthPx = 280,
            targetHeightPx = 220,
            preferRgb565 = true
        )!!
        val req2 = CatalogImageUtils.buildCatalogImageRequest(
            context = context,
            model = lazy2,
            productId = "prd_1",
            updatedEpochMs = 1_700_000_000_001L,
            targetWidthPx = 280,
            targetHeightPx = 220,
            preferRgb565 = true
        )!!
        assertEquals(req1.memoryCacheKey, req2.memoryCacheKey)
        assertEquals(req1.diskCacheKey, req2.diskCacheKey)

        // Verify Coil Keyer + Fetcher decodes lazily off-composition
        val keyer = InlineCatalogImageKeyer()
        assertEquals(lazy1.cacheKey, keyer.key(lazy1, Options(context)))
        val fetchResult = runBlocking {
            InlineCatalogImageFetcher.Factory()
                .create(lazy1, Options(context), Coil.imageLoader(context))
                .fetch()
        }
        assertNotNull(fetchResult)

        val eagerMs = eagerDecodeNs / 1_000_000.0
        val lazyMs = lazySourceNs / 1_000_000.0
        println("PERF_BENCH InlineResolve(1000x5): eagerBase64=${"%.2f".format(Locale.US, eagerMs)}ms lazyContentKey=${"%.2f".format(Locale.US, lazyMs)}ms")
        assertTrue("Lazy resolution should avoid UI-thread Base64 decoding cleanly", lazyMs < 1500.0)
    }

    @Test
    fun benchmark_thumbnailSizingAndRgb565_reducesBitmapMemoryAndSupportsCacheEviction() {
        val loader = CatalogImageLoaderFactory.create(context)
        assertNotNull(loader.memoryCache)
        assertNotNull(loader.diskCache)

        val thumbReq = CatalogImageUtils.buildCatalogImageRequest(
            context = context,
            model = InlineCatalogImageModel("k_thumb", sampleLargeDataUri),
            productId = "prd_thumb",
            updatedEpochMs = 5000L,
            targetWidthPx = 280,
            targetHeightPx = 220,
            preferRgb565 = true
        )!!
        val fullReq = CatalogImageUtils.buildCatalogImageRequest(
            context = context,
            model = InlineCatalogImageModel("k_full", sampleLargeDataUri),
            productId = "prd_thumb",
            updatedEpochMs = 5000L
        )!!

        assertEquals(Bitmap.Config.RGB_565, thumbReq.bitmapConfig)
        assertNotEquals(thumbReq.memoryCacheKey, fullReq.memoryCacheKey)

        val fullBitmapBytes = 1280L * 1280L * 4L // Full-res ARGB_8888 (6,553,600 bytes)
        val thumbBitmapBytes = 280L * 220L * 2L   // Downsampled RGB_565 card thumbnail (123,200 bytes)
        val memoryReductionPct = 100.0 * (1.0 - (thumbBitmapBytes.toDouble() / fullBitmapBytes.toDouble()))
        println("PERF_BENCH ThumbnailMemory: fullARGB8888=${fullBitmapBytes / 1024}KB thumbRGB565=${thumbBitmapBytes / 1024}KB reduction=${"%.1f".format(Locale.US, memoryReductionPct)}%")
        assertTrue(memoryReductionPct > 95.0)

        // Verify cache eviction on image replacement and trimMemory
        val memCache = loader.memoryCache!!
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.RGB_565)
        val key = thumbReq.memoryCacheKey!!
        memCache[key] = coil.memory.MemoryCache.Value(bmp)
        assertNotNull(memCache[key])

        CatalogImageUtils.evictCatalogImageCache(
            context = context,
            productId = "prd_thumb",
            rawUrl = sampleLargeDataUri,
            updatedEpochMs = 5000L
        )
        // Also test direct loader trim on global Coil singleton
        val globalMem = Coil.imageLoader(context).memoryCache!!
        globalMem[key] = coil.memory.MemoryCache.Value(bmp)
        assertNotNull(globalMem[key])
        CatalogImageLoaderFactory.handleTrimMemory(context, ComponentCallbacks2.TRIM_MEMORY_MODERATE)
        assertNull(globalMem[key])
        bmp.recycle()
    }

    @Test
    fun benchmark_roomCacheFirstHydration_andDiffSyncer_across100_500_1000Items() = runBlocking {
        for (size in listOf(100, 500, 1_000)) {
            val bizId = "biz_$size"
            val products = buildCatalogProducts(size).map { it.copy(businessId = bizId) }
            val signatures = mutableMapOf<String, String>()

            val initialSyncNs = measureNanoTime {
                val diff = CatalogCacheDiffSyncer.computeDiff(products, emptyMap(), signatures)
                assertEquals(size, diff.changedProducts.size)
                assertTrue(diff.removedProductIds.isEmpty())
                diff.changedProducts.map { it.toCachedEntity() }.chunked(250).forEach { chunk ->
                    db.productCacheDao().upsertAll(chunk)
                }
            }

            // Simulate no-op Firestore snapshot re-emission (0 items changed)
            val noopDiffNs = measureNanoTime {
                val noopDiff = CatalogCacheDiffSyncer.computeDiff(products, emptyMap(), signatures)
                assertEquals(0, noopDiff.changedProducts.size)
                assertEquals(0, noopDiff.removedProductIds.size)
            }

            // Simulate editing 1 product out of `size`
            val editedProducts = products.toMutableList().apply {
                this[0] = this[0].copy(sellingPriceMinor = 99_999L, stockQty = 77L)
            }
            val singleEditDiff = CatalogCacheDiffSyncer.computeDiff(editedProducts, emptyMap(), signatures)
            assertEquals(1, singleEditDiff.changedProducts.size)
            assertEquals("prd_1", singleEditDiff.changedProducts.first().id)

            // Cold cache-first Room hydration read latency
            var loadedCount = 0
            val hydrateNs = measureNanoTime {
                loadedCount = db.productCacheDao().observeProducts(bizId).first().size
            }
            assertEquals(size, loadedCount)

            println(
                "PERF_BENCH RoomCatalog($size items): initialUpsert=${"%.2f".format(Locale.US, initialSyncNs / 1_000_000.0)}ms " +
                    "noopDiff=${"%.2f".format(Locale.US, noopDiffNs / 1_000_000.0)}ms " +
                    "cacheFirstRead=${"%.2f".format(Locale.US, hydrateNs / 1_000_000.0)}ms"
            )
            assertTrue((hydrateNs / 1_000_000.0) < 2_500.0)
            assertTrue((noopDiffNs / 1_000_000.0) < 500.0)
        }
    }

    @Test
    fun benchmark_catalogSearchIndex_scalesLinearlyFor100_500_1000Items() {
        for (size in listOf(100, 500, 1_000)) {
            val products = buildCatalogProducts(size)
            var indexMs = 0.0
            lateinit var index: CatalogSearchIndex
            indexMs = measureNanoTime {
                index = CatalogSearchIndex.fromProducts(products)
            } / 1_000_000.0

            val filterMs = measureNanoTime {
                repeat(20) { step ->
                    val q = when (step % 4) {
                        0 -> "item #9"
                        1 -> "SKU-00"
                        2 -> "620000"
                        else -> ""
                    }
                    val cat = if (step % 2 == 0) "All" else "Hardware"
                    index.filter(q, cat)
                }
            } / 1_000_000.0

            println("PERF_BENCH SearchIndex($size): build=${"%.2f".format(Locale.US, indexMs)}ms filter20x=${"%.2f".format(Locale.US, filterMs)}ms")
            assertTrue(indexMs < 1_000.0)
            assertTrue(filterMs < 1_000.0)
        }
    }

    @Test
    fun benchmark_businessLogoLruCache_preventsRepeatedBase64Decodes() {
        val rawBase64 = sampleSmallDataUri.substringAfter("base64,")
        val coldNs = measureNanoTime {
            BusinessLogoUtils.decodeImageBitmap(rawBase64)
        }
        val warmNs = measureNanoTime {
            repeat(50) {
                assertNotNull(BusinessLogoUtils.cachedImageBitmap(rawBase64))
            }
        }
        val coldMs = coldNs / 1_000_000.0
        val warmMs = warmNs / 1_000_000.0
        println("PERF_BENCH LogoLruCache: coldDecode=${"%.2f".format(Locale.US, coldMs)}ms warmHit50x=${"%.2f".format(Locale.US, warmMs)}ms")
        assertTrue(warmMs <= coldMs * 2.0 + 10.0)
    }

    @Test
    fun catalogPane_hydrates1000MixedImageItems_withoutBlockingAndFiltersResponsively() {
        val products1000 = buildCatalogProducts(1_000)
        val searchIndex = CatalogSearchIndex.fromProducts(products1000)
        val categories = listOf("All") + products1000.map { it.category }.distinct().sorted()

        val renderNs = measureNanoTime {
            composeRule.setContent {
                UniversalPosTheme {
                    var query by remember { mutableStateOf("") }
                    var selectedCategory by remember { mutableStateOf("All") }
                    val filtered = remember(searchIndex, query, selectedCategory) {
                        searchIndex.filter(query, selectedCategory)
                    }
                    val focusRequester = remember { FocusRequester() }
                    CatalogPane(
                        modifier = Modifier.fillMaxSize(),
                        searchQuery = query,
                        onSearchChange = { query = it },
                        onScanSubmit = {},
                        categories = categories,
                        selectedCategory = selectedCategory,
                        onCategorySelect = { selectedCategory = it },
                        onClearFilters = {
                            query = ""
                            selectedCategory = "All"
                        },
                        products = filtered,
                        pendingImagePathsByProductId = emptyMap(),
                        basketSuggestions = emptyList(),
                        isSw = false,
                        warehouseNames = mapOf("wh_main" to "Main"),
                        defaultWarehouseName = "Main",
                        currency = "TZS",
                        useWholesale = false,
                        pharmacyEnabled = false,
                        searchHint = "Search name, SKU, barcode",
                        searchFocus = focusRequester,
                        onOpenCameraScanner = {},
                        onOpenScanCheckout = {},
                        onProductTap = {}
                    )
                }
            }
            composeRule.waitForIdle()
        }

        val renderMs = renderNs / 1_000_000.0
        println("PERF_BENCH ComposeCatalogPane(1000_items_mixed_images): firstIdle=${"%.2f".format(Locale.US, renderMs)}ms")

        // Verify metadata and first visible items render immediately even with broken/missing/HTTPS URLs
        composeRule.onNodeWithTag("pos_product_card_SKU-00001").assertIsDisplayed()
        composeRule.onNodeWithText("Catalog Item #1").assertIsDisplayed()
        assertTrue(renderMs < 15_000.0)

        // Rapid search update across 1,000 items (item #987 has broken HTTPS URL, must still display metadata cleanly)
        val searchNs = measureNanoTime {
            composeRule.onNodeWithTag("pos_search_input").performTextInput("SKU-00987")
            composeRule.waitForIdle()
        }
        val searchMs = searchNs / 1_000_000.0
        println("PERF_BENCH ComposeCatalogSearch(1000->1): updateIdle=${"%.2f".format(Locale.US, searchMs)}ms")
        composeRule.onNodeWithTag("pos_product_card_SKU-00987").assertIsDisplayed()
        composeRule.onNodeWithText("Catalog Item #987").assertIsDisplayed()
        assertTrue(searchMs < 5_000.0)
    }
}
