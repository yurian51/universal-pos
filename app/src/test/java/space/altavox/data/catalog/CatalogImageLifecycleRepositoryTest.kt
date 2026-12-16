package space.altavox.data.catalog

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.storage.StorageException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.CachedProductEntity
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageSaveOutcome
import space.altavox.domain.catalog.CatalogImageStoragePath
import space.altavox.domain.catalog.CatalogImageSyncStatus
import space.altavox.domain.catalog.ProductImageState
import space.altavox.domain.catalog.StagedCatalogImage
import space.altavox.domain.model.Business
import space.altavox.domain.model.Product
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogImageLifecycleRepositoryTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var stagingDir: File
    private lateinit var gateway: FakeCatalogImageStorageGateway

    private var clockMs = 1_700_000_000_000L
    private var idSeq = 0
    private val savedProducts = linkedMapOf<String, Product>()
    private val lastSavedIsNewFlag = mutableListOf<Pair<String, Boolean>>()
    private var nextDbPersistFailure: Throwable? = null
    private var nextRemotePatchFailure: Throwable? = null

    private val business = Business(
        id = "biz_7b6ae",
        name = "Altavox Stationery",
        ownerId = "uid_owner_1",
        memberUids = listOf("uid_owner_1")
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        stagingDir = File(context.filesDir, "test_lifecycle_staging_${System.nanoTime()}").apply { mkdirs() }
        gateway = FakeCatalogImageStorageGateway()
        savedProducts.clear()
        lastSavedIsNewFlag.clear()
        nextDbPersistFailure = null
        nextRemotePatchFailure = null
        clockMs = 1_700_000_000_000L
        idSeq = 0
    }

    @After
    fun tearDown() {
        db.close()
        stagingDir.deleteRecursively()
    }

    private fun createRepo(): CatalogImageLifecycleRepository = CatalogImageLifecycleRepository(
        storageGateway = gateway,
        jobDao = db.catalogImageJobDao(),
        productCacheDao = db.productCacheDao(),
        stagingDirProvider = { stagingDir },
        currentUidProvider = { "uid_owner_1" },
        newProductIdProvider = { "prd_gen_${++idSeq}" },
        persistProductRecord = { biz, product, _, _, isNewProduct, _ ->
            nextDbPersistFailure?.let { err ->
                nextDbPersistFailure = null
                return@CatalogImageLifecycleRepository Result.failure(err)
            }
            val saved = product.copy(businessId = biz.id)
            savedProducts[saved.id] = saved
            lastSavedIsNewFlag += saved.id to isNewProduct
            db.productCacheDao().upsert(
                testCachedProduct(
                    id = saved.id,
                    businessId = biz.id,
                    branchId = saved.branchId,
                    name = saved.name,
                    sku = saved.sku,
                    imageUrl = saved.imageUrl,
                    imageStoragePath = saved.imageStoragePath,
                    imageStatus = saved.imageStatus,
                    imageUpdatedEpochMs = saved.imageUpdatedEpochMs
                )
            )
            Result.success(saved.id)
        },
        updateRemoteProductImageFields = { biz, productId, imageUrl, imageStoragePath, imageStatus, imageUpdatedEpochMs ->
            nextRemotePatchFailure?.let { err ->
                nextRemotePatchFailure = null
                return@CatalogImageLifecycleRepository Result.failure(err)
            }
            val existing = savedProducts[productId]
            if (existing != null) {
                savedProducts[productId] = existing.copy(
                    businessId = biz.id,
                    imageUrl = imageUrl,
                    imageStoragePath = imageStoragePath,
                    imageStatus = imageStatus,
                    imageUpdatedEpochMs = imageUpdatedEpochMs
                )
            }
            Result.success(Unit)
        },
        clockEpochMs = { clockMs++ }
    )

    private fun testCachedProduct(
        id: String,
        businessId: String,
        branchId: String = "",
        name: String,
        sku: String,
        imageUrl: String = "",
        imageStoragePath: String = "",
        imageStatus: String = "",
        imageUpdatedEpochMs: Long = 0L
    ): CachedProductEntity = CachedProductEntity(
        id = id,
        businessId = businessId,
        branchId = branchId,
        name = name,
        sku = sku,
        barcode = "",
        category = "General",
        brand = "Generic",
        variantName = "",
        unit = "Pcs",
        purchasePriceMinor = 0L,
        sellingPriceMinor = 500L,
        wholesalePriceMinor = 0L,
        taxRateBps = 0L,
        stockQty = 10L,
        minStockLevel = 2L,
        batchNumber = "",
        expiryDateIso = "",
        imageUrl = imageUrl,
        imageStoragePath = imageStoragePath,
        imageStatus = imageStatus,
        imageUpdatedEpochMs = imageUpdatedEpochMs,
        isActive = true
    )

    private fun createStagedImage(name: String = "img_${++idSeq}"): StagedCatalogImage {
        val file = File(stagingDir, "$name.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4))
        }
        return StagedCatalogImage(
            imageId = name,
            stagedFilePath = file.absolutePath,
            mimeType = "image/jpeg",
            extension = "jpg",
            byteSize = file.length(),
            widthPx = 640,
            heightPx = 480,
            contentSha256 = "a".repeat(64)
        )
    }

    @Test
    fun newProductWithImage_online_preassignsIdUsesCanonicalPathAndCleansStagedFile() = runTest {
        val repo = createRepo()
        val staged = createStagedImage("img_new_1")

        val outcome = repo.saveProductWithImageLifecycle(
            business = business,
            product = Product(name = "Printing Envelope A4", sku = "SKU-6838", sellingPriceMinor = 500L),
            imageState = ProductImageState.NewImageSelected(staged),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true
        ).getOrThrow()

        assertTrue(outcome is CatalogImageSaveOutcome.SavedSynced)
        val synced = outcome as CatalogImageSaveOutcome.SavedSynced
        assertEquals("prd_gen_1", synced.productId)
        assertEquals(
            "users/uid_owner_1/businesses/biz_7b6ae/catalog/prd_gen_1/img_new_1.jpg",
            synced.storagePath
        )
        assertFalse(synced.storagePath.startsWith("/"))
        assertTrue(gateway.objects.containsKey(synced.storagePath))
        assertEquals("prd_gen_1" to true, lastSavedIsNewFlag.last())
        assertEquals(CatalogImageSyncStatus.SYNCED.name, savedProducts["prd_gen_1"]?.imageStatus)
        assertFalse(File(staged.stagedFilePath).exists())
    }

    @Test
    fun uploadSucceedsButDbPersistFails_performsCompensatingOrphanDeleteAndPreservesOldImage() = runTest {
        val repo = createRepo()
        val oldPath = "users/uid_owner_1/businesses/biz_7b6ae/catalog/prd_edit_1/old.jpg"
        val oldUrl = gateway.seedObject(oldPath)
        val existingProduct = Product(
            id = "prd_edit_1",
            businessId = business.id,
            name = "Old Name",
            sku = "SKU-100",
            imageUrl = oldUrl,
            imageStoragePath = oldPath,
            imageStatus = CatalogImageSyncStatus.SYNCED.name
        )
        savedProducts[existingProduct.id] = existingProduct

        val replacement = createStagedImage("img_replace_fail")
        nextDbPersistFailure = IllegalStateException("Simulated Firestore permission error")

        val result = repo.saveProductWithImageLifecycle(
            business = business,
            product = existingProduct.copy(name = "New Name"),
            imageState = ProductImageState.NewImageSelected(replacement),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true
        )

        assertTrue(result.isFailure)
        val diag = result.exceptionOrNull() as CatalogImageDiagnosticException
        assertEquals(CatalogImageErrorCode.PRODUCT_SAVE_FAILED, diag.errorCode)

        // Newly uploaded object must have been rolled back; old object MUST still exist!
        val newPath = "users/uid_owner_1/businesses/biz_7b6ae/catalog/prd_edit_1/img_replace_fail.jpg"
        assertFalse(gateway.objects.containsKey(newPath))
        assertTrue(gateway.objects.containsKey(oldPath))
        assertEquals("Old Name", savedProducts["prd_edit_1"]?.name)
    }

    @Test
    fun editProductReplacingImage_deletesOldStorageObjectOnlyAfterDbSuccess() = runTest {
        val repo = createRepo()
        val oldPath = "users/uid_owner_1/businesses/biz_7b6ae/catalog/prd_1/old.jpg"
        val oldUrl = gateway.seedObject(oldPath)
        val existing = Product(
            id = "prd_1",
            businessId = business.id,
            name = "Book",
            sku = "SKU-BOOK",
            imageUrl = oldUrl,
            imageStoragePath = oldPath,
            imageStatus = CatalogImageSyncStatus.SYNCED.name
        )
        savedProducts[existing.id] = existing

        val replacement = createStagedImage("img_v2")
        val outcome = repo.saveProductWithImageLifecycle(
            business = business,
            product = existing,
            imageState = ProductImageState.NewImageSelected(replacement),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true
        ).getOrThrow()

        assertTrue(outcome is CatalogImageSaveOutcome.SavedSynced)
        assertFalse(gateway.objects.containsKey(oldPath))
        assertTrue(gateway.objects.containsKey("users/uid_owner_1/businesses/biz_7b6ae/catalog/prd_1/img_v2.jpg"))
    }

    @Test
    fun sharedImageReferencedByAnotherProduct_isNotDeletedWhenFirstProductRemovesImage() = runTest {
        val repo = createRepo()
        val sharedPath = "users/uid_owner_1/businesses/biz_7b6ae/catalog/shared.jpg"
        val sharedUrl = gateway.seedObject(sharedPath)

        db.productCacheDao().upsertAll(
            listOf(
                testCachedProduct(
                    id = "prd_a",
                    businessId = business.id,
                    name = "Branch A",
                    sku = "SKU-A",
                    imageUrl = sharedUrl,
                    imageStoragePath = sharedPath
                ),
                testCachedProduct(
                    id = "prd_b",
                    businessId = business.id,
                    name = "Branch B",
                    sku = "SKU-B",
                    imageUrl = sharedUrl,
                    imageStoragePath = sharedPath
                )
            )
        )

        val res = repo.saveProductWithImageLifecycle(
            business = business,
            product = Product(id = "prd_a", businessId = business.id, name = "Branch A", sku = "SKU-A"),
            imageState = ProductImageState.ImageRemoved(sharedUrl, sharedPath),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true
        )
        assertTrue(res.isSuccess)
        assertTrue("Shared Storage object must NOT be deleted while prd_b still uses it", gateway.objects.containsKey(sharedPath))
    }

    @Test
    fun editProductWithMissingRemoteImage404_stillAllowsSavingProductDetails() = runTest {
        val repo = createRepo()
        val missingUrl = "https://firebasestorage.googleapis.com/v0/b/test-bucket/o/users%2Fuid_owner_1%2Fbusinesses%2Fbiz_7b6ae%2Fcatalog%2Fmissing.jpg?alt=media"
        val existing = Product(
            id = "prd_missing",
            businessId = business.id,
            name = "Original Envelope",
            sku = "SKU-ENV",
            sellingPriceMinor = 500L,
            imageUrl = missingUrl
        )

        val outcome = repo.saveProductWithImageLifecycle(
            business = business,
            product = existing.copy(name = "Updated Envelope", sellingPriceMinor = 750L),
            imageState = ProductImageState.ExistingImage(
                imageUrl = missingUrl,
                storagePath = "users/uid_owner_1/businesses/biz_7b6ae/catalog/missing.jpg",
                updatedEpochMs = 0L,
                isMissingRemote = true
            ),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true
        ).getOrThrow()

        assertTrue(outcome is CatalogImageSaveOutcome.SavedSynced)
        assertEquals("Updated Envelope", savedProducts["prd_missing"]?.name)
        assertEquals(750L, savedProducts["prd_missing"]?.sellingPriceMinor)
        assertEquals(CatalogImageSyncStatus.MISSING_REMOTE.name, savedProducts["prd_missing"]?.imageStatus)
    }

    @Test
    fun offlineStaging_survivesRestartAndSyncsOnceWithoutDuplicates() = runTest {
        val repo1 = createRepo()
        val staged = createStagedImage("img_offline_1")

        val offlineOutcome = repo1.saveProductWithImageLifecycle(
            business = business,
            product = Product(name = "Offline Item", sku = "SKU-OFF"),
            imageState = ProductImageState.NewImageSelected(staged),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = false
        ).getOrThrow()

        assertTrue(offlineOutcome is CatalogImageSaveOutcome.SavedPendingUpload)
        val pendingId = (offlineOutcome as CatalogImageSaveOutcome.SavedPendingUpload).productId
        assertEquals(CatalogImageSyncStatus.PENDING_UPLOAD.name, savedProducts[pendingId]?.imageStatus)

        val pendingJob = db.catalogImageJobDao().findJobForProduct(business.id, pendingId)
        assertTrue(pendingJob != null)
        assertTrue(File(staged.stagedFilePath).exists())

        // Recreate repository (simulating app restart) and race two concurrent sync calls
        val repo2 = createRepo()
        val summaries = listOf(
            async { repo2.syncPendingJobs(business, forceImmediate = true) },
            async { repo2.syncPendingJobs(business, forceImmediate = true) }
        ).awaitAll()

        assertEquals(1, gateway.uploadCallCount.get())
        assertEquals(1, summaries.sumOf { it.uploadedCount })
        assertNull(db.catalogImageJobDao().findJobForProduct(business.id, pendingId))
        assertFalse(File(staged.stagedFilePath).exists())
        assertEquals(CatalogImageSyncStatus.SYNCED.name, savedProducts[pendingId]?.imageStatus)
        assertTrue(savedProducts[pendingId]?.imageUrl?.contains(pendingId) == true)
    }

    @Test
    fun storageObjectNotFoundError_failsWithDiagnosticUnlessExplicitlyQueuedOffline() = runTest {
        val repo = createRepo()
        gateway.forcedUploadDiagnostic = CatalogImageDiagnostic(
            errorCode = CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND,
            userMessage = "Object does not exist at location.",
            stage = "upload_put_file",
            bucket = "test-bucket",
            httpStatusCode = 404,
            retryable = false
        )
        val staged = createStagedImage("img_404")

        val directRes = repo.saveProductWithImageLifecycle(
            business = business,
            product = Product(name = "404 Test", sku = "SKU-404"),
            imageState = ProductImageState.NewImageSelected(staged),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true,
            queuePendingOnUploadFailure = false
        )
        assertTrue(directRes.isFailure)
        val err = directRes.exceptionOrNull() as CatalogImageDiagnosticException
        assertEquals(CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND, err.errorCode)

        // Explicitly choosing "Save & Upload Later" preserves product & staged file cleanly
        val deferredRes = repo.saveProductWithImageLifecycle(
            business = business,
            product = Product(name = "404 Test", sku = "SKU-404"),
            imageState = ProductImageState.NewImageSelected(staged),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true,
            queuePendingOnUploadFailure = true
        ).getOrThrow()
        assertTrue(deferredRes is CatalogImageSaveOutcome.SavedPendingUpload)
    }

    @Test
    fun compactInlineFallback_whenStorageUnavailable_savesSyncedDataUriAndClearsPendingJob() = runTest {
        val repo = createRepo()
        gateway.forcedUploadDiagnostic = CatalogImageDiagnostic(
            errorCode = CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND,
            userMessage = "Object does not exist at location.",
            stage = "upload_put_file",
            bucket = "test-bucket",
            httpStatusCode = 404,
            retryable = false
        )
        val realFile = File(stagingDir, "img_compact_1.jpg")
        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(32, 110, 180))
        }
        FileOutputStream(realFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        val staged = StagedCatalogImage(
            imageId = "img_compact_1",
            stagedFilePath = realFile.absolutePath,
            mimeType = "image/jpeg",
            extension = "jpg",
            byteSize = realFile.length(),
            widthPx = 120,
            heightPx = 120,
            contentSha256 = "b".repeat(64)
        )

        val product = Product(
            id = "prd_compact_1",
            businessId = business.id,
            name = "Laminating Film",
            sku = "SKU-LAM"
        )
        val outcome = repo.saveProductWithImageLifecycle(
            business = business,
            product = product,
            imageState = ProductImageState.NewImageSelected(staged),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true,
            useCompactInlineFallback = true
        ).getOrThrow()

        assertTrue(outcome is CatalogImageSaveOutcome.SavedSynced)
        val synced = outcome as CatalogImageSaveOutcome.SavedSynced
        assertEquals(0, gateway.uploadCallCount.get())
        assertTrue(synced.imageUrl.startsWith("data:image/jpeg;base64,"))
        assertTrue(synced.imageUrl.length <= CatalogImageStoragePath.MAX_DATA_URI_CHARS)
        assertEquals("", synced.storagePath)
        val saved = savedProducts["prd_compact_1"]!!
        assertEquals(CatalogImageSyncStatus.SYNCED.name, saved.imageStatus)
        assertEquals("", saved.imageStoragePath)
        assertEquals(synced.imageUrl, saved.imageUrl)
        assertNull(db.catalogImageJobDao().findJobForProduct(business.id, "prd_compact_1"))
        assertFalse(realFile.exists())
    }

    @Test
    fun autoCompactInlineFallback_whenStorageReturns404_automaticallySavesCompactSyncedPhoto() = runTest {
        val repo = createRepo()
        gateway.forcedUploadDiagnostic = CatalogImageDiagnostic(
            errorCode = CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND,
            userMessage = "Object does not exist at location.",
            stage = "upload_put_file",
            bucket = "test-bucket",
            httpStatusCode = 404,
            retryable = false
        )
        val realFile = File(stagingDir, "img_auto_compact_1.jpg")
        val bmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(20, 140, 95))
        }
        FileOutputStream(realFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        val staged = StagedCatalogImage(
            imageId = "img_auto_compact_1",
            stagedFilePath = realFile.absolutePath,
            mimeType = "image/jpeg",
            extension = "jpg",
            byteSize = realFile.length(),
            widthPx = 160,
            heightPx = 160,
            contentSha256 = "c".repeat(64)
        )

        val product = Product(
            id = "prd_auto_compact_1",
            businessId = business.id,
            name = "Laminating Film",
            sku = "SKU-LAM-AUTO"
        )
        val outcome = repo.saveProductWithImageLifecycle(
            business = business,
            product = product,
            imageState = ProductImageState.NewImageSelected(staged),
            actorName = "Alice",
            actorRole = "BUSINESS_OWNER",
            isOnline = true,
            autoCompactInlineWhenStorageUnavailable = true
        ).getOrThrow()

        assertTrue(outcome is CatalogImageSaveOutcome.SavedSynced)
        val synced = outcome as CatalogImageSaveOutcome.SavedSynced
        assertEquals(1, gateway.uploadCallCount.get())
        assertTrue(synced.imageUrl.startsWith("data:image/jpeg;base64,"))
        assertTrue(synced.imageUrl.length <= CatalogImageStoragePath.MAX_DATA_URI_CHARS)
        assertEquals("", synced.storagePath)
        val saved = savedProducts["prd_auto_compact_1"]!!
        assertEquals(CatalogImageSyncStatus.SYNCED.name, saved.imageStatus)
        assertNull(db.catalogImageJobDao().findJobForProduct(business.id, "prd_auto_compact_1"))
        assertFalse(realFile.exists())
    }

    @Test
    fun storageExceptionMapper_classifies404And403AndNetworkFailuresAccurately() {
        val notFound = FirebaseCatalogImageStorageGateway.mapStorageThrowable(
            error = StorageException.fromExceptionAndHttpCode(RuntimeException("Not found"), 404)!!,
            stage = "upload",
            bucket = "space-altavox-universalp-c28ef.firebasestorage.app",
            objectPath = "users/u/businesses/b/catalog/p/i.jpg"
        )
        assertEquals(CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND, notFound.errorCode)
        assertFalse(notFound.retryable)

        val forbidden = FirebaseCatalogImageStorageGateway.mapStorageThrowable(
            error = StorageException.fromExceptionAndHttpCode(RuntimeException("Forbidden"), 403)!!,
            stage = "upload",
            bucket = "space-altavox-universalp-c28ef.firebasestorage.app",
            objectPath = "users/u/businesses/b/catalog/p/i.jpg"
        )
        assertEquals(CatalogImageErrorCode.STORAGE_PERMISSION_DENIED, forbidden.errorCode)
        assertFalse(forbidden.retryable)

        val network = FirebaseCatalogImageStorageGateway.mapStorageThrowable(
            error = java.net.SocketTimeoutException("Connection timed out"),
            stage = "upload",
            bucket = "space-altavox-universalp-c28ef.firebasestorage.app",
            objectPath = "users/u/businesses/b/catalog/p/i.jpg"
        )
        assertEquals(CatalogImageErrorCode.IMAGE_UPLOAD_FAILED, network.errorCode)
        assertTrue(network.retryable)
    }

    private class FakeCatalogImageStorageGateway : CatalogImageStorageGateway {
        val objects = linkedMapOf<String, ByteArray>()
        val uploadCallCount = AtomicInteger(0)
        var forcedUploadDiagnostic: CatalogImageDiagnostic? = null

        override fun expectedBucket(): String = "test-bucket"

        fun seedObject(path: String): String {
            val clean = CatalogImageStoragePath.normalizeRelativePath(path)
            objects[clean] = byteArrayOf(1, 2, 3)
            val encoded = java.net.URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            return "https://firebasestorage.googleapis.com/v0/b/test-bucket/o/$encoded?alt=media&token=seed"
        }

        override suspend fun uploadStagedImage(
            stagedFile: File,
            objectPath: String,
            mimeType: String,
            onProgress: (Float) -> Unit
        ): Result<UploadedStorageObject> {
            uploadCallCount.incrementAndGet()
            forcedUploadDiagnostic?.let { diag ->
                return Result.failure(CatalogImageDiagnosticException(diag))
            }
            val clean = CatalogImageStoragePath.normalizeRelativePath(objectPath)
            val bytes = stagedFile.readBytes()
            objects[clean] = bytes
            onProgress(1f)
            val encoded = java.net.URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            return Result.success(
                UploadedStorageObject(
                    bucket = expectedBucket(),
                    storagePath = clean,
                    downloadUrl = "https://firebasestorage.googleapis.com/v0/b/test-bucket/o/$encoded?alt=media&token=fake",
                    sizeBytes = bytes.size.toLong(),
                    contentType = mimeType
                )
            )
        }

        override suspend fun verifyObjectExists(storagePathOrUrl: String): Result<Boolean> {
            val path = CatalogImageStoragePath.extractStoragePathFromUrl(storagePathOrUrl)
                ?: CatalogImageStoragePath.normalizeRelativePath(storagePathOrUrl)
            return Result.success(objects.containsKey(path))
        }

        override suspend fun deleteObjectIfOwned(storagePathOrUrl: String, currentUid: String): Result<Unit> {
            val path = CatalogImageStoragePath.extractStoragePathFromUrl(storagePathOrUrl)
                ?: CatalogImageStoragePath.normalizeRelativePath(storagePathOrUrl)
            val owner = CatalogImageStoragePath.extractOwnerUid(path)
            if (owner == currentUid) {
                objects.remove(path)
            }
            return Result.success(Unit)
        }
    }
}
