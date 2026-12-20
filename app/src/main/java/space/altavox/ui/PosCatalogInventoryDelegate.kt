package space.altavox.ui

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.altavox.data.catalog.CatalogImageProcessor
import space.altavox.data.remote.PosRepository
import space.altavox.data.security.PosPreferencesStore
import space.altavox.data.sms.SmsRepository
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageSaveOutcome
import space.altavox.domain.catalog.ProductImageState
import space.altavox.domain.catalog.StagedCatalogImage
import space.altavox.domain.finance.BulkPriceAdjustmentEngine
import space.altavox.domain.inventory.ProductImportValidationEngine
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.Product
import space.altavox.domain.sms.SmsCategory
import space.altavox.nativebridge.services.InventoryThresholdMonitorWorker
import space.altavox.ui.components.CatalogImageUtils

/**
 * Handles product CRUD, catalog image staging/upload lifecycle, bulk inventory updates,
 * CSV/sheet import, recycle-bin archive/restore, stock adjustments, and post-adjustment low-stock alerts.
 */
internal class PosCatalogInventoryDelegate(
    private val scope: CoroutineScope,
    private val repository: PosRepository,
    private val appContext: Context,
    private val uiStateFlow: StateFlow<PosUiState>,
    private val userDisplayName: String,
    private val isNetworkConnectedFn: () -> Boolean,
    private val notifyFn: (String) -> Unit
) {

    suspend fun stageCatalogImage(
        uri: Uri,
        previousStagedPath: String? = null
    ): Result<StagedCatalogImage> = withContext(Dispatchers.IO) {
        CatalogImageProcessor.stageSelectedUri(
            context = appContext,
            uri = uri,
            previousStagedPath = previousStagedPath
        )
    }

    fun discardStagedCatalogImage(stagedPath: String?) {
        val path = stagedPath?.trim().orEmpty()
        if (path.isBlank()) return
        scope.launch(Dispatchers.IO) {
            CatalogImageProcessor.deleteStagedFileSafely(
                CatalogImageProcessor.stagingDirectory(appContext),
                path
            )
        }
    }

    suspend fun verifyExistingCatalogImage(
        imageUrl: String,
        storagePath: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!isNetworkConnectedFn()) return@withContext Result.success(true)
        val target = storagePath.trim().ifBlank { imageUrl.trim() }
        if (target.isBlank() || target.startsWith("data:image/", ignoreCase = true)) {
            return@withContext Result.success(true)
        }
        repository.catalogImageStorageGateway.verifyObjectExists(target)
    }

    suspend fun saveProductWithImageLifecycle(
        product: Product,
        imageState: ProductImageState,
        previousImageUrl: String = "",
        previousUpdatedEpochMs: Long = 0L,
        queuePendingOnUploadFailure: Boolean = false,
        useCompactInlineFallback: Boolean = false,
        onUploadProgress: (Float) -> Unit = {}
    ): Result<CatalogImageSaveOutcome> {
        val state = uiStateFlow.value
        val biz = state.activeBusiness
            ?: return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = "Select an active business before saving a product.",
                        stage = "business_check",
                        retryable = false
                    )
                )
            )
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = "Permission denied: MANAGE_INVENTORY required",
                        stage = "permission_check",
                        retryable = false
                    )
                )
            )
        }
        val sku = product.sku.trim()
        val barcode = product.barcode.trim()
        if (product.name.isBlank() || sku.isBlank()) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = if (product.isService) "Service name and service code are required" else "Product name and SKU are required",
                        stage = "validation",
                        retryable = false
                    )
                )
            )
        }
        val identityConflict = state.products.firstOrNull { current ->
            current.id != product.id && (
                current.sku.trim().equals(sku, ignoreCase = true) ||
                    (barcode.isNotBlank() && current.barcode.trim().equals(barcode, ignoreCase = true))
                )
        }
        if (identityConflict != null) {
            val conflictMsg = if (identityConflict.sku.trim().equals(sku, ignoreCase = true)) {
                "SKU already belongs to ${identityConflict.name}"
            } else {
                "Barcode already belongs to ${identityConflict.name}"
            }
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = conflictMsg,
                        stage = "validation",
                        retryable = false
                    )
                )
            )
        }

        val normalizedProduct = product.copy(
            name = product.name.trim(),
            sku = sku,
            barcode = barcode,
            category = product.category.trim().ifBlank { "General" },
            unit = product.unit.trim().ifBlank { "Pcs" }
        )
        val result = withContext(Dispatchers.IO) {
            repository.catalogImageLifecycleRepository.saveProductWithImageLifecycle(
                business = biz,
                product = normalizedProduct,
                imageState = imageState,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name,
                isOnline = isNetworkConnectedFn(),
                queuePendingOnUploadFailure = queuePendingOnUploadFailure,
                useCompactInlineFallback = useCompactInlineFallback,
                autoCompactInlineWhenStorageUnavailable = !queuePendingOnUploadFailure,
                onUploadProgress = onUploadProgress
            )
        }
        result.onSuccess { outcome ->
            val savedId = when (outcome) {
                is CatalogImageSaveOutcome.SavedWithoutImage -> outcome.productId
                is CatalogImageSaveOutcome.SavedSynced -> outcome.productId
                is CatalogImageSaveOutcome.SavedPendingUpload -> outcome.productId
            }
            if (previousImageUrl.isNotBlank() &&
                (imageState is ProductImageState.NewImageSelected || imageState is ProductImageState.ImageRemoved)
            ) {
                CatalogImageUtils.evictCatalogImageCache(
                    context = appContext,
                    productId = savedId,
                    rawUrl = previousImageUrl,
                    updatedEpochMs = previousUpdatedEpochMs
                )
            }
            when (outcome) {
                is CatalogImageSaveOutcome.SavedPendingUpload -> {
                    notifyFn(
                        if (outcome.diagnostic != null) {
                            "Product saved locally — image queued for retry when connection improves"
                        } else {
                            "Product saved offline — image will upload automatically when online"
                        }
                    )
                }
                is CatalogImageSaveOutcome.SavedSynced -> {
                    val savedCompactInline = outcome.storagePath.isBlank() &&
                        outcome.imageUrl.startsWith("data:image/", ignoreCase = true)
                    notifyFn(
                        when {
                            product.isService && savedCompactInline -> "Service saved with compact cloud photo"
                            savedCompactInline -> "Product saved with compact cloud photo"
                            product.isService -> "Service saved"
                            else -> "Product saved"
                        }
                    )
                }
                else -> notifyFn(if (product.isService) "Service saved" else "Product saved")
            }
        }
        return result
    }

    fun saveProduct(product: Product) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val sku = product.sku.trim()
        val barcode = product.barcode.trim()
        if (product.name.isBlank() || sku.isBlank()) {
            notifyFn(if (product.isService) "Service name and service code are required" else "Product name and SKU are required")
            return
        }
        val identityConflict = state.products.firstOrNull { current ->
            current.id != product.id && (
                current.sku.trim().equals(sku, ignoreCase = true) ||
                    (barcode.isNotBlank() && current.barcode.trim().equals(barcode, ignoreCase = true))
                )
        }
        if (identityConflict != null) {
            notifyFn(
                if (identityConflict.sku.trim().equals(sku, ignoreCase = true)) {
                    "SKU already belongs to ${identityConflict.name}"
                } else {
                    "Barcode already belongs to ${identityConflict.name}"
                }
            )
            return
        }
        scope.launch {
            repository.saveProduct(
                business = biz,
                product = product.copy(
                    name = product.name.trim(),
                    sku = sku,
                    barcode = barcode,
                    category = product.category.trim().ifBlank { "General" },
                    unit = product.unit.trim().ifBlank { "Pcs" }
                ),
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notifyFn(if (product.isService) "Service saved" else "Product saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save product") }
        }
    }

    fun bulkAdjustProductPrices(products: List<Product>, percentageChange: Double) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        if (products.isEmpty()) {
            notifyFn("Select at least one active product")
            return
        }
        if (!percentageChange.isFinite() || percentageChange !in -99.0..500.0) {
            notifyFn("Price adjustment must be between -99% and +500%")
            return
        }
        scope.launch {
            var updated = 0
            var failed = 0
            products.distinctBy { it.id }.filter { it.isActive }.forEach { product ->
                val adjustedProduct = BulkPriceAdjustmentEngine.adjustProduct(product, percentageChange)
                val result = repository.saveProduct(
                    business = biz,
                    product = adjustedProduct,
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                )
                if (result.isSuccess) updated++ else failed++
            }
            notifyFn("Bulk price update: $updated updated, $failed failed")
        }
    }

    fun bulkAssignProductCategory(products: List<Product>, categoryName: String) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val normalizedCategory = categoryName.trim().replace(Regex("\\s+"), " ")
        if (normalizedCategory.isBlank() || normalizedCategory.length > 80) {
            notifyFn("Category name must contain 1–80 characters")
            return
        }
        val targets = products.distinctBy { it.id }.filter { it.isActive }
        if (targets.isEmpty()) {
            notifyFn("No active products match the current filters")
            return
        }
        scope.launch {
            var updated = 0
            var failed = 0
            targets.forEach { product ->
                val result = repository.saveProduct(
                    business = biz,
                    product = product.copy(category = normalizedCategory),
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                )
                if (result.isSuccess) updated++ else failed++
            }
            notifyFn("Bulk category update: $updated updated, $failed failed")
        }
    }

    fun bulkSetMinimumStockLevel(products: List<Product>, minimumStockLevel: Long) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        if (minimumStockLevel !in 0L..1_000_000_000L) {
            notifyFn("Minimum stock level must be between 0 and 1,000,000,000")
            return
        }
        val targets = products.distinctBy { it.id }.filter { it.isActive }
        if (targets.isEmpty()) {
            notifyFn("No active products match the current filters")
            return
        }
        scope.launch {
            var updated = 0
            var failed = 0
            targets.forEach { product ->
                val result = repository.saveProduct(
                    business = biz,
                    product = product.copy(minStockLevel = minimumStockLevel),
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                )
                if (result.isSuccess) updated++ else failed++
            }
            notifyFn("Bulk stock alert update: $updated updated, $failed failed")
        }
    }

    fun importProducts(products: List<Product>) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        if (products.isEmpty()) {
            notifyFn("No product rows to import")
            return
        }
        scope.launch {
            val preflight = ProductImportValidationEngine.validate(
                incoming = products,
                existing = state.products,
                defaultBranchId = state.activeBranch?.id.orEmpty()
            )
            var imported = 0
            var failed = preflight.rejected.size
            preflight.accepted.forEach { candidate ->
                val result = repository.saveProduct(
                    business = biz,
                    product = candidate,
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                )
                if (result.isSuccess) imported++ else failed++
            }
            notifyFn("Import complete: $imported added, $failed skipped. Preflight rejected ${preflight.rejected.size} rows.")
        }
    }

    fun archiveProduct(product: Product) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.archiveProductWithAudit(
                biz,
                product,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notifyFn("Product archived with audit log") }
        }
    }

    fun restoreProduct(product: Product) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        if (product.isActive) {
            notifyFn("Product is not in the recycle bin")
            return
        }
        scope.launch {
            repository.restoreProductWithAudit(
                biz,
                product,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notifyFn("Product restored to active inventory") }
                .onFailure { notifyFn(it.message ?: "Could not restore product") }
        }
    }

    fun adjustStock(productId: String, type: String, delta: Long, reason: String) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.adjustStockAtomic(
                biz,
                productId,
                type,
                delta,
                reason,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess {
                notifyFn("Stock adjusted ($type)")
                val projected = state.products.map { product ->
                    if (product.id == productId) {
                        product.copy(stockQty = (product.stockQty + delta).coerceAtLeast(0L))
                    } else {
                        product
                    }
                }
                evaluateLowStockAlertsAfterChange(
                    businessId = biz.id,
                    businessName = biz.name,
                    language = state.language,
                    products = projected
                )
            }
                .onFailure { notifyFn(it.message ?: "Adjustment failed") }
        }
    }

    fun evaluateLowStockAlertsAfterChange(
        businessId: String,
        businessName: String,
        language: String,
        products: List<Product>
    ) {
        if (businessId.isBlank() || products.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val prefs = PosPreferencesStore(appContext).preferencesFlow.first()
                if (!prefs.lowStockNotificationsEnabled) return@launch
                InventoryThresholdMonitorWorker.evaluateAndNotifyLocal(
                    context = appContext,
                    businessId = businessId,
                    businessName = businessName,
                    products = products,
                    thresholdOverride = prefs.lowStockThresholdOverride,
                    language = language,
                    force = false
                )
                val activeBizPhone = uiStateFlow.value.activeBusiness?.phone.orEmpty()
                val lowItem = products.filter {
                    !it.isService && it.isActive && it.stockQty <= it.minStockLevel.coerceAtLeast(1L)
                }.minByOrNull { it.stockQty }
                if (lowItem != null) {
                    SmsRepository.createStandalone(appContext)
                        .dispatchAutomatedEventIfEligible(
                            businessId = businessId,
                            branchId = lowItem.branchId,
                            category = SmsCategory.LOW_STOCK_ALERT,
                            rawPhone = activeBizPhone,
                            sourceEntityType = "PRODUCT",
                            sourceEntityId = lowItem.id,
                            variables = mapOf(
                                "business_name" to businessName,
                                "product_name" to lowItem.name,
                                "qty" to lowItem.stockQty.toString(),
                                "min_qty" to lowItem.minStockLevel.coerceAtLeast(1L).toString()
                            ),
                            isSwahili = language == "sw",
                            respectQuietHours = true
                        )
                }
            }
        }
    }
}
