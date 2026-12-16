package space.altavox.data.catalog

import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import space.altavox.data.local.CatalogImageJobDao
import space.altavox.data.local.CatalogImageJobEntity
import space.altavox.data.local.CatalogImageJobTypes
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.ProductCacheDao
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageSaveOutcome
import space.altavox.domain.catalog.CatalogImageStoragePath
import space.altavox.domain.catalog.CatalogImageSyncStatus
import space.altavox.domain.catalog.ProductImageState
import space.altavox.domain.model.Business
import space.altavox.domain.model.Product
import java.io.File
import java.security.MessageDigest
import kotlin.math.min

data class CatalogImageSyncSummary(
    val uploadedCount: Int = 0,
    val cleanedOrphansCount: Int = 0,
    val failedRetryableCount: Int = 0,
    val failedPermanentCount: Int = 0
)

/**
 * Coordinates atomic/compensating product image saves, local staging durability,
 * old-image orphan cleanup, deduplication, and background offline synchronization.
 */
class CatalogImageLifecycleRepository(
    private val storageGateway: CatalogImageStorageGateway,
    private val jobDao: CatalogImageJobDao?,
    private val productCacheDao: ProductCacheDao?,
    private val stagingDirProvider: () -> File?,
    private val currentUidProvider: () -> String?,
    private val newProductIdProvider: () -> String,
    private val persistProductRecord: suspend (
        business: Business,
        product: Product,
        actorName: String,
        actorRole: String,
        isNewProduct: Boolean,
        awaitRemoteAck: Boolean
    ) -> Result<String>,
    private val updateRemoteProductImageFields: suspend (
        business: Business,
        productId: String,
        imageUrl: String,
        imageStoragePath: String,
        imageStatus: String,
        imageUpdatedEpochMs: Long
    ) -> Result<Unit>,
    private val triggerBackgroundSync: (businessId: String) -> Unit = {},
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() }
) {
    private val syncMutex = Mutex()

    suspend fun saveProductWithImageLifecycle(
        business: Business,
        product: Product,
        imageState: ProductImageState,
        actorName: String,
        actorRole: String,
        isOnline: Boolean,
        queuePendingOnUploadFailure: Boolean = false,
        useCompactInlineFallback: Boolean = false,
        autoCompactInlineWhenStorageUnavailable: Boolean = false,
        onUploadProgress: (Float) -> Unit = {}
    ): Result<CatalogImageSaveOutcome> {
        val wasNewProduct = product.id.trim().isBlank()
        val productId = product.id.trim().ifBlank { newProductIdProvider() }
        val now = clockEpochMs()

        return when (imageState) {
            is ProductImageState.NoImage -> {
                val cleanProduct = product.copy(
                    id = productId,
                    imageUrl = "",
                    imageStoragePath = "",
                    imageStatus = CatalogImageSyncStatus.NONE.name,
                    imageUpdatedEpochMs = 0L
                )
                persistProductOrFail(business, cleanProduct, actorName, actorRole, wasNewProduct, isOnline) {
                    jobDao?.deleteByProductAndType(business.id, productId, CatalogImageJobTypes.UPLOAD)
                    CatalogImageSaveOutcome.SavedWithoutImage(productId)
                }
            }

            is ProductImageState.ExistingImage -> {
                // Never fail product edits (name, price, stock) just because a remote image object might be 404.
                val existingStoragePath = imageState.storagePath.ifBlank {
                    CatalogImageStoragePath.extractStoragePathFromUrl(imageState.imageUrl).orEmpty()
                }
                val preservedProduct = product.copy(
                    id = productId,
                    imageUrl = imageState.imageUrl.trim(),
                    imageStoragePath = existingStoragePath,
                    imageStatus = if (imageState.isMissingRemote) {
                        CatalogImageSyncStatus.MISSING_REMOTE.name
                    } else if (imageState.imageUrl.isNotBlank()) {
                        CatalogImageSyncStatus.SYNCED.name
                    } else {
                        CatalogImageSyncStatus.NONE.name
                    },
                    imageUpdatedEpochMs = imageState.updatedEpochMs
                )
                persistProductOrFail(business, preservedProduct, actorName, actorRole, wasNewProduct, isOnline) {
                    CatalogImageSaveOutcome.SavedSynced(
                        productId = productId,
                        imageUrl = preservedProduct.imageUrl,
                        storagePath = preservedProduct.imageStoragePath
                    )
                }
            }

            is ProductImageState.ImageRemoved -> {
                val oldPath = imageState.previousStoragePath.ifBlank {
                    CatalogImageStoragePath.extractStoragePathFromUrl(imageState.previousImageUrl).orEmpty()
                }
                val clearedProduct = product.copy(
                    id = productId,
                    imageUrl = "",
                    imageStoragePath = "",
                    imageStatus = CatalogImageSyncStatus.NONE.name,
                    imageUpdatedEpochMs = now
                )
                // Persist DB removal FIRST so canceling or DB failure never deletes a live image.
                persistProductOrFail(business, clearedProduct, actorName, actorRole, wasNewProduct, isOnline) {
                    val pendingUpload = jobDao?.findJobForProduct(business.id, productId, CatalogImageJobTypes.UPLOAD)
                    if (pendingUpload != null) {
                        deleteStagedFile(pendingUpload.stagedFilePath)
                        jobDao?.deleteById(pendingUpload.id)
                    }
                    updateCachedLocalImagePath(business.id, productId, "")

                    if (oldPath.isNotBlank()) {
                        enqueueOrDeleteOldImage(
                            businessId = business.id,
                            productId = productId,
                            oldStoragePath = oldPath,
                            oldImageUrl = imageState.previousImageUrl,
                            isOnline = isOnline
                        )
                    }
                    CatalogImageSaveOutcome.SavedWithoutImage(productId)
                }
            }

            is ProductImageState.NewImageSelected -> {
                val staged = imageState.stagedImage
                val stagedFile = File(staged.stagedFilePath)
                if (!stagedFile.exists() || !stagedFile.isFile || stagedFile.length() <= 0L) {
                    return Result.failure(
                        CatalogImageDiagnosticException(
                            CatalogImageDiagnostic(
                                errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                                userMessage = "Selected image could not be found in local staging. Please pick the image again.",
                                stage = "staged_file_check",
                                retryable = false
                            )
                        )
                    )
                }
                val uid = currentUidProvider()?.trim().orEmpty()
                if (uid.isBlank()) {
                    return Result.failure(
                        CatalogImageDiagnosticException(
                            CatalogImageDiagnostic(
                                errorCode = CatalogImageErrorCode.STORAGE_PERMISSION_DENIED,
                                userMessage = "Sign in again before saving a catalog image.",
                                stage = "auth_check",
                                retryable = false
                            )
                        )
                    )
                }
                val canonicalPath = CatalogImageStoragePath.canonicalPath(
                    uid = uid,
                    businessId = business.id,
                    productId = productId,
                    imageId = staged.imageId,
                    extension = staged.extension
                )
                val oldStoragePath = product.imageStoragePath.ifBlank {
                    CatalogImageStoragePath.extractStoragePathFromUrl(product.imageUrl).orEmpty()
                }
                val oldImageUrl = product.imageUrl

                if (useCompactInlineFallback) {
                    return saveCompactInlineImage(
                        business = business,
                        product = product,
                        productId = productId,
                        wasNewProduct = wasNewProduct,
                        isOnline = isOnline,
                        staged = staged,
                        stagedFile = stagedFile,
                        oldStoragePath = oldStoragePath,
                        oldImageUrl = oldImageUrl,
                        actorName = actorName,
                        actorRole = actorRole,
                        now = now
                    )
                }

                if (isOnline) {
                    val uploadRes = storageGateway.uploadStagedImage(
                        stagedFile = stagedFile,
                        objectPath = canonicalPath,
                        mimeType = staged.mimeType,
                        onProgress = onUploadProgress
                    )
                    if (uploadRes.isSuccess) {
                        val uploaded = uploadRes.getOrThrow()
                        val updatedProduct = product.copy(
                            id = productId,
                            imageUrl = uploaded.downloadUrl,
                            imageStoragePath = uploaded.storagePath,
                            imageStatus = CatalogImageSyncStatus.SYNCED.name,
                            imageUpdatedEpochMs = now
                        )
                        val dbRes = persistProductRecord(business, updatedProduct, actorName, actorRole, wasNewProduct, true)
                        if (dbRes.isFailure) {
                            // Compensating cleanup: remove orphaned newly uploaded object so previous state stays clean.
                            runCatching {
                                storageGateway.deleteObjectIfOwned(uploaded.storagePath, uid)
                            }
                            val err = dbRes.exceptionOrNull()
                            return Result.failure(
                                CatalogImageDiagnosticException(
                                    CatalogImageDiagnostic(
                                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                                        userMessage = err?.message ?: "Product changes could not be saved. Your previous image was preserved.",
                                        stage = "product_persist_after_upload",
                                        bucket = uploaded.bucket,
                                        objectPath = uploaded.storagePath,
                                        retryable = true
                                    ),
                                    err
                                )
                            )
                        }

                        // DB persistence confirmed: clean up staged file, clear pending job, and delete old replaced object safely.
                        jobDao?.deleteByProductAndType(business.id, productId, CatalogImageJobTypes.UPLOAD)
                        deleteStagedFile(staged.stagedFilePath)
                        updateCachedLocalImagePath(business.id, productId, "")

                        if (oldStoragePath.isNotBlank() && oldStoragePath != uploaded.storagePath) {
                            enqueueOrDeleteOldImage(
                                businessId = business.id,
                                productId = productId,
                                oldStoragePath = oldStoragePath,
                                oldImageUrl = oldImageUrl,
                                isOnline = true
                            )
                        }
                        return Result.success(
                            CatalogImageSaveOutcome.SavedSynced(
                                productId = productId,
                                imageUrl = uploaded.downloadUrl,
                                storagePath = uploaded.storagePath
                            )
                        )
                    } else {
                        val uploadError = uploadRes.exceptionOrNull()!!
                        val diag = (uploadError as? CatalogImageDiagnosticException)?.diagnostic
                            ?: CatalogImageDiagnostic(
                                errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_FAILED,
                                userMessage = uploadError.message ?: "Catalog image upload failed.",
                                stage = "upload",
                                objectPath = canonicalPath,
                                retryable = true
                            )
                        val isStorageUnprovisioned =
                            diag.errorCode == CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND ||
                                diag.errorCode == CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH
                        if (autoCompactInlineWhenStorageUnavailable && isStorageUnprovisioned && !queuePendingOnUploadFailure) {
                            return saveCompactInlineImage(
                                business = business,
                                product = product,
                                productId = productId,
                                wasNewProduct = wasNewProduct,
                                isOnline = isOnline,
                                staged = staged,
                                stagedFile = stagedFile,
                                oldStoragePath = oldStoragePath,
                                oldImageUrl = oldImageUrl,
                                actorName = actorName,
                                actorRole = actorRole,
                                now = now
                            )
                        }
                        val shouldQueueOffline = queuePendingOnUploadFailure || diag.retryable
                        if (!shouldQueueOffline) {
                            return Result.failure(
                                if (uploadError is CatalogImageDiagnosticException) uploadError
                                else CatalogImageDiagnosticException(diag, uploadError)
                            )
                        }
                        return queueUploadAndPersistProduct(
                            business = business,
                            product = product,
                            productId = productId,
                            wasNewProduct = wasNewProduct,
                            isOnline = isOnline,
                            uid = uid,
                            staged = staged,
                            canonicalPath = canonicalPath,
                            oldStoragePath = oldStoragePath,
                            actorName = actorName,
                            actorRole = actorRole,
                            now = now,
                            diagnostic = diag
                        )
                    }
                } else {
                    return queueUploadAndPersistProduct(
                        business = business,
                        product = product,
                        productId = productId,
                        wasNewProduct = wasNewProduct,
                        isOnline = false,
                        uid = uid,
                        staged = staged,
                        canonicalPath = canonicalPath,
                        oldStoragePath = oldStoragePath,
                        actorName = actorName,
                        actorRole = actorRole,
                        now = now,
                        diagnostic = null
                    )
                }
            }
        }
    }

    private suspend fun saveCompactInlineImage(
        business: Business,
        product: Product,
        productId: String,
        wasNewProduct: Boolean,
        isOnline: Boolean,
        staged: space.altavox.domain.catalog.StagedCatalogImage,
        stagedFile: File,
        oldStoragePath: String,
        oldImageUrl: String,
        actorName: String,
        actorRole: String,
        now: Long
    ): Result<CatalogImageSaveOutcome> {
        val compactDataUri = try {
            CatalogImageProcessor.encodeCompactDataUriFromStagedFile(stagedFile)
        } catch (diag: CatalogImageDiagnosticException) {
            return Result.failure(diag)
        } catch (err: Exception) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.IMAGE_TOO_LARGE,
                        userMessage = err.localizedMessage ?: "Failed to encode compact catalog photo.",
                        stage = "compact_inline_encode",
                        retryable = false
                    ),
                    err
                )
            )
        }
        val updatedProduct = product.copy(
            id = productId,
            imageUrl = compactDataUri,
            imageStoragePath = "",
            imageStatus = CatalogImageSyncStatus.SYNCED.name,
            imageUpdatedEpochMs = now
        )
        val dbRes = persistProductRecord(business, updatedProduct, actorName, actorRole, wasNewProduct, isOnline)
        if (dbRes.isFailure) {
            val err = dbRes.exceptionOrNull()
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = err?.message ?: "Failed to save product with compact photo.",
                        stage = "compact_inline_persist",
                        retryable = true
                    ),
                    err
                )
            )
        }
        jobDao?.deleteByProductAndType(business.id, productId, CatalogImageJobTypes.UPLOAD)
        deleteStagedFile(staged.stagedFilePath)
        updateCachedLocalImagePath(business.id, productId, "")
        if (oldStoragePath.isNotBlank()) {
            enqueueOrDeleteOldImage(
                businessId = business.id,
                productId = productId,
                oldStoragePath = oldStoragePath,
                oldImageUrl = oldImageUrl,
                isOnline = isOnline
            )
        }
        return Result.success(
            CatalogImageSaveOutcome.SavedSynced(
                productId = productId,
                imageUrl = compactDataUri,
                storagePath = ""
            )
        )
    }

    private suspend fun queueUploadAndPersistProduct(
        business: Business,
        product: Product,
        productId: String,
        wasNewProduct: Boolean,
        isOnline: Boolean,
        uid: String,
        staged: space.altavox.domain.catalog.StagedCatalogImage,
        canonicalPath: String,
        oldStoragePath: String,
        actorName: String,
        actorRole: String,
        now: Long,
        diagnostic: CatalogImageDiagnostic?
    ): Result<CatalogImageSaveOutcome> {
        val pendingProduct = product.copy(
            id = productId,
            imageStatus = CatalogImageSyncStatus.PENDING_UPLOAD.name,
            imageUpdatedEpochMs = now
        )
        val persistRes = persistProductRecord(business, pendingProduct, actorName, actorRole, wasNewProduct, isOnline)
        if (persistRes.isFailure) {
            val err = persistRes.exceptionOrNull()
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = err?.message ?: "Failed to save product while staging image offline.",
                        stage = "offline_product_persist",
                        retryable = true
                    ),
                    err
                )
            )
        }

        val jobId = uploadJobId(business.id, productId)
        val existingJob = jobDao?.findById(jobId)
        if (existingJob != null && existingJob.stagedFilePath != staged.stagedFilePath) {
            deleteStagedFile(existingJob.stagedFilePath)
        }

        jobDao?.upsert(
            CatalogImageJobEntity(
                id = jobId,
                businessId = business.id,
                productId = productId,
                jobType = CatalogImageJobTypes.UPLOAD,
                ownerUid = uid,
                imageId = staged.imageId,
                stagedFilePath = staged.stagedFilePath,
                mimeType = staged.mimeType,
                extension = staged.extension,
                targetStoragePath = canonicalPath,
                previousStoragePath = oldStoragePath.takeIf { it != canonicalPath }.orEmpty(),
                status = if (diagnostic != null) OfflineSyncStates.FAILED_RETRYABLE else OfflineSyncStates.QUEUED,
                retryCount = if (diagnostic != null) 1 else 0,
                nextAttemptEpochMs = if (diagnostic != null) now + computeBackoffMs(1) else 0L,
                lastErrorCode = diagnostic?.errorCode?.name.orEmpty(),
                lastErrorMessage = diagnostic?.userMessage.orEmpty(),
                createdEpochMs = now,
                updatedEpochMs = now
            )
        )
        updateCachedLocalImagePath(business.id, productId, staged.stagedFilePath)
        runCatching { triggerBackgroundSync(business.id) }
        return Result.success(CatalogImageSaveOutcome.SavedPendingUpload(productId, diagnostic))
    }

    suspend fun syncPendingJobs(
        business: Business,
        forceImmediate: Boolean = false
    ): CatalogImageSyncSummary = syncMutex.withLock {
        val dao = jobDao ?: return CatalogImageSyncSummary()
        val now = clockEpochMs()
        dao.recoverInterruptedJobs(business.id, now)

        val candidates = if (forceImmediate) {
            dao.getAllPendingJobs(business.id)
        } else {
            dao.getDueJobs(business.id, now)
        }
        if (candidates.isEmpty()) return CatalogImageSyncSummary()

        var uploaded = 0
        var cleaned = 0
        var retryableFailed = 0
        var permanentFailed = 0
        val currentUid = currentUidProvider()?.trim().orEmpty()

        for (job in candidates) {
            val claimed = dao.markUploadingIfDue(job.id, business.id, now)
            if (claimed <= 0 && !forceImmediate) continue

            when (job.jobType) {
                CatalogImageJobTypes.UPLOAD -> {
                    val file = File(job.stagedFilePath)
                    if (!file.exists() || !file.isFile || file.length() <= 0L) {
                        dao.updateJobState(
                            id = job.id,
                            businessId = business.id,
                            status = OfflineSyncStates.FAILED_PERMANENT,
                            retryCount = job.retryCount + 1,
                            nextAttemptEpochMs = Long.MAX_VALUE,
                            errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE.name,
                            errorMessage = "Staged image file is missing; please re-select product photo.",
                            updatedEpochMs = clockEpochMs()
                        )
                        permanentFailed++
                        continue
                    }

                    if (currentUid.isBlank()) {
                        dao.updateJobState(
                            id = job.id,
                            businessId = business.id,
                            status = OfflineSyncStates.FAILED_RETRYABLE,
                            retryCount = job.retryCount,
                            nextAttemptEpochMs = now + computeBackoffMs(job.retryCount),
                            errorCode = CatalogImageErrorCode.STORAGE_PERMISSION_DENIED.name,
                            errorMessage = "Sign in to upload pending catalog image.",
                            updatedEpochMs = clockEpochMs()
                        )
                        retryableFailed++
                        continue
                    }

                    val targetPath = if (job.ownerUid == currentUid) {
                        job.targetStoragePath
                    } else {
                        CatalogImageStoragePath.canonicalPath(
                            uid = currentUid,
                            businessId = business.id,
                            productId = job.productId,
                            imageId = job.imageId.ifBlank { "img_${job.productId}" },
                            extension = job.extension.ifBlank { "jpg" }
                        )
                    }

                    val uploadRes = storageGateway.uploadStagedImage(
                        stagedFile = file,
                        objectPath = targetPath,
                        mimeType = job.mimeType.ifBlank { "image/jpeg" }
                    )
                    if (uploadRes.isFailure) {
                        val err = uploadRes.exceptionOrNull()!!
                        val diag = (err as? CatalogImageDiagnosticException)?.diagnostic
                            ?: FirebaseCatalogImageStorageGateway.mapStorageThrowable(
                                error = err,
                                stage = "sync_upload",
                                bucket = storageGateway.expectedBucket(),
                                objectPath = targetPath
                            )
                        val nextRetry = job.retryCount + 1
                        val permanent = !diag.retryable && nextRetry >= 3
                        dao.updateJobState(
                            id = job.id,
                            businessId = business.id,
                            status = if (permanent) OfflineSyncStates.FAILED_PERMANENT else OfflineSyncStates.FAILED_RETRYABLE,
                            retryCount = nextRetry,
                            nextAttemptEpochMs = if (permanent) Long.MAX_VALUE else clockEpochMs() + computeBackoffMs(nextRetry),
                            errorCode = diag.errorCode.name,
                            errorMessage = diag.userMessage,
                            updatedEpochMs = clockEpochMs()
                        )
                        if (permanent) permanentFailed++ else retryableFailed++
                        continue
                    }

                    val uploadedObj = uploadRes.getOrThrow()
                    val finishedAt = clockEpochMs()
                    val updateRes = updateRemoteProductImageFields(
                        business,
                        job.productId,
                        uploadedObj.downloadUrl,
                        uploadedObj.storagePath,
                        CatalogImageSyncStatus.SYNCED.name,
                        finishedAt
                    )
                    if (updateRes.isFailure) {
                        // Compensating rollback for the uploaded blob if Firestore document update failed
                        runCatching {
                            storageGateway.deleteObjectIfOwned(uploadedObj.storagePath, currentUid)
                        }
                        val nextRetry = job.retryCount + 1
                        dao.updateJobState(
                            id = job.id,
                            businessId = business.id,
                            status = OfflineSyncStates.FAILED_RETRYABLE,
                            retryCount = nextRetry,
                            nextAttemptEpochMs = clockEpochMs() + computeBackoffMs(nextRetry),
                            errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED.name,
                            errorMessage = updateRes.exceptionOrNull()?.message ?: "Product metadata sync failed",
                            updatedEpochMs = clockEpochMs()
                        )
                        retryableFailed++
                        continue
                    }

                    dao.deleteById(job.id)
                    deleteStagedFile(job.stagedFilePath)
                    updateCachedProductFields(
                        businessId = business.id,
                        productId = job.productId,
                        imageUrl = uploadedObj.downloadUrl,
                        imageStoragePath = uploadedObj.storagePath,
                        imageStatus = CatalogImageSyncStatus.SYNCED.name,
                        imageUpdatedEpochMs = finishedAt,
                        localStagedPath = ""
                    )
                    uploaded++

                    if (job.previousStoragePath.isNotBlank() && job.previousStoragePath != uploadedObj.storagePath) {
                        enqueueOrDeleteOldImage(
                            businessId = business.id,
                            productId = job.productId,
                            oldStoragePath = job.previousStoragePath,
                            oldImageUrl = "",
                            isOnline = true
                        )
                    }
                }

                CatalogImageJobTypes.DELETE_ORPHAN -> {
                    val refs = productCacheDao?.countOtherActiveProductsReferencingImage(
                        businessId = business.id,
                        excludeProductId = job.productId,
                        storagePath = job.targetStoragePath,
                        imageUrl = ""
                    ) ?: 0
                    if (refs > 0) {
                        dao.deleteById(job.id)
                        continue
                    }
                    val delRes = storageGateway.deleteObjectIfOwned(job.targetStoragePath, currentUid)
                    if (delRes.isSuccess) {
                        dao.deleteById(job.id)
                        cleaned++
                    } else {
                        val err = delRes.exceptionOrNull()!!
                        val nextRetry = job.retryCount + 1
                        val permanent = nextRetry >= 5
                        dao.updateJobState(
                            id = job.id,
                            businessId = business.id,
                            status = if (permanent) OfflineSyncStates.FAILED_PERMANENT else OfflineSyncStates.FAILED_RETRYABLE,
                            retryCount = nextRetry,
                            nextAttemptEpochMs = if (permanent) Long.MAX_VALUE else clockEpochMs() + computeBackoffMs(nextRetry),
                            errorCode = (err as? CatalogImageDiagnosticException)?.errorCode?.name
                                ?: CatalogImageErrorCode.IMAGE_UPLOAD_FAILED.name,
                            errorMessage = err.message.orEmpty(),
                            updatedEpochMs = clockEpochMs()
                        )
                        if (permanent) permanentFailed++ else retryableFailed++
                    }
                }
            }
        }

        return CatalogImageSyncSummary(
            uploadedCount = uploaded,
            cleanedOrphansCount = cleaned,
            failedRetryableCount = retryableFailed,
            failedPermanentCount = permanentFailed
        )
    }

    private suspend inline fun persistProductOrFail(
        business: Business,
        product: Product,
        actorName: String,
        actorRole: String,
        isNewProduct: Boolean,
        awaitRemoteAck: Boolean,
        onPersisted: () -> CatalogImageSaveOutcome
    ): Result<CatalogImageSaveOutcome> {
        val dbRes = persistProductRecord(business, product, actorName, actorRole, isNewProduct, awaitRemoteAck)
        if (dbRes.isFailure) {
            val err = dbRes.exceptionOrNull()
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = err?.message ?: "Failed to save product.",
                        stage = "product_persist",
                        retryable = true
                    ),
                    err
                )
            )
        }
        return Result.success(onPersisted())
    }

    private suspend fun enqueueOrDeleteOldImage(
        businessId: String,
        productId: String,
        oldStoragePath: String,
        oldImageUrl: String,
        isOnline: Boolean
    ) {
        val normalized = CatalogImageStoragePath.normalizeRelativePath(oldStoragePath)
        if (!CatalogImageStoragePath.isManagedCatalogPath(normalized)) return

        val refs = productCacheDao?.countOtherActiveProductsReferencingImage(
            businessId = businessId,
            excludeProductId = productId,
            storagePath = normalized,
            imageUrl = oldImageUrl
        ) ?: 0
        if (refs > 0) {
            Log.d(TAG, "Skipping delete for shared catalog image path=$normalized refs=$refs")
            return
        }

        val uid = currentUidProvider()?.trim().orEmpty()
        if (isOnline && uid.isNotBlank()) {
            val res = storageGateway.deleteObjectIfOwned(normalized, uid)
            if (res.isSuccess) return
        }

        val now = clockEpochMs()
        jobDao?.upsert(
            CatalogImageJobEntity(
                id = deleteJobId(businessId, normalized),
                businessId = businessId,
                productId = productId,
                jobType = CatalogImageJobTypes.DELETE_ORPHAN,
                ownerUid = uid,
                targetStoragePath = normalized,
                status = OfflineSyncStates.QUEUED,
                retryCount = 0,
                nextAttemptEpochMs = now,
                createdEpochMs = now,
                updatedEpochMs = now
            )
        )
    }

    private suspend fun updateCachedLocalImagePath(
        businessId: String,
        productId: String,
        localStagedPath: String
    ) {
        val dao = productCacheDao ?: return
        runCatching {
            val existing = jobDao?.findJobForProduct(businessId, productId, CatalogImageJobTypes.UPLOAD)
            val status = if (localStagedPath.isNotBlank() || existing != null) {
                CatalogImageSyncStatus.PENDING_UPLOAD.name
            } else {
                ""
            }
            if (status.isNotBlank()) {
                dao.updateImageMetadata(
                    businessId = businessId,
                    productId = productId,
                    imageUrl = "",
                    imageStoragePath = existing?.targetStoragePath.orEmpty(),
                    imageStatus = status,
                    imageUpdatedEpochMs = clockEpochMs(),
                    localStagedImagePath = localStagedPath
                )
            }
        }
    }

    private suspend fun updateCachedProductFields(
        businessId: String,
        productId: String,
        imageUrl: String,
        imageStoragePath: String,
        imageStatus: String,
        imageUpdatedEpochMs: Long,
        localStagedPath: String
    ) {
        runCatching {
            productCacheDao?.updateImageMetadata(
                businessId = businessId,
                productId = productId,
                imageUrl = imageUrl,
                imageStoragePath = imageStoragePath,
                imageStatus = imageStatus,
                imageUpdatedEpochMs = imageUpdatedEpochMs,
                localStagedImagePath = localStagedPath
            )
        }
    }

    private fun deleteStagedFile(path: String) {
        val dir = stagingDirProvider()
        if (dir != null) {
            CatalogImageProcessor.deleteStagedFileSafely(dir, path)
        } else if (path.isNotBlank()) {
            runCatching { File(path).delete() }
        }
    }

    companion object {
        private const val TAG = "CatalogImageLifecycle"

        fun uploadJobId(businessId: String, productId: String): String =
            "upload:$businessId:$productId"

        fun deleteJobId(businessId: String, storagePath: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(storagePath.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(24)
            return "delete:$businessId:$digest"
        }

        fun computeBackoffMs(retryCount: Int): Long {
            val shift = min(retryCount.coerceAtLeast(0), 6)
            return 30_000L * (1L shl shift)
        }
    }
}
