package space.altavox.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.room.withTransaction
import space.altavox.R
import space.altavox.data.local.CachedCustomerEntity
import space.altavox.data.local.CachedProductEntity
import space.altavox.data.local.CachedStockTransferEntity
import space.altavox.data.local.CatalogImageJobEntity
import space.altavox.data.local.CatalogImageJobTypes
import space.altavox.data.local.OfflineExpenseQueueEntity
import space.altavox.data.local.OfflineExpenseQueueDao
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.OutboxEventEntity
import space.altavox.data.local.ParkedCartEntity
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.domain.engines.BranchStockSyncEngine
import space.altavox.domain.engines.StockTransferEngine
import space.altavox.data.backup.BackupEntityModule
import space.altavox.data.backup.WorkspaceBackupPreview
import space.altavox.data.catalog.CatalogCacheDiffSyncer
import space.altavox.data.catalog.CatalogImageLifecycleRepository
import space.altavox.data.catalog.CatalogImageProcessor
import space.altavox.data.catalog.FirebaseCatalogImageStorageGateway
import space.altavox.data.local.AutomationRuleEntity
import space.altavox.data.local.AutomationRunHistoryEntity
import space.altavox.data.local.PosDatabase
import space.altavox.data.local.SecurityEventEntity
import space.altavox.domain.catalog.CatalogImageSyncStatus
import space.altavox.nativebridge.services.BackgroundSyncService
import space.altavox.domain.automation.AutomationEventTypes
import space.altavox.domain.automation.OutboxBackoff
import space.altavox.domain.automation.PosDomainEvent
import space.altavox.domain.security.AuditHashChain
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.domain.security.HashChainedAuditEntry
import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.numbering.DocumentNumberFormatter
import space.altavox.domain.numbering.DocumentType
import space.altavox.domain.numbering.FinancialYear
import space.altavox.domain.finance.ExpenseValidationEngine
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.TaxCalculationType
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.domain.finance.PaymentMethod
import space.altavox.domain.finance.PaymentTransactionStatus
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.finance.PromoCodeValidation
import space.altavox.domain.finance.PhoneNormalizer
import space.altavox.domain.finance.RepeatVisitCouponPolicy
import space.altavox.domain.finance.CashDrawerReconciliationEngine
import space.altavox.domain.finance.SplitPaymentEntry
import space.altavox.domain.model.AppReleaseInfo
import space.altavox.domain.model.AuditLog
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessDefaults
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.RepeatVisitCoupon
import space.altavox.domain.model.DiningTable
import space.altavox.domain.model.Expense
import space.altavox.domain.model.GlobalAnnouncement
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.LedgerAccount
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.ReturnLineItem
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.Sale
import space.altavox.domain.model.ServiceOrder
import space.altavox.domain.model.StockMovement
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus
import space.altavox.domain.model.Supplier
import space.altavox.domain.model.UserDirectoryEntry
import space.altavox.domain.model.UserProfile
import space.altavox.domain.model.Warehouse
import space.altavox.domain.settings.InvoiceTemplateDefinition
import space.altavox.domain.settings.IntegrationConnection
import space.altavox.domain.settings.IntegrationStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.security.MessageDigest

sealed interface SaleSubmissionResult {
    data class Synchronized(
        val saleId: String,
        val receiptNumber: String,
        val isReplay: Boolean = false,
        val repeatVisitCouponCode: String = ""
    ) : SaleSubmissionResult
    data class QueuedOffline(
        val localId: String,
        val receiptNumber: String,
        val reason: String,
        val isReplay: Boolean = false,
        val repeatVisitCouponCode: String = ""
    ) : SaleSubmissionResult
}

data class SyncRunSummary(
    val syncedCount: Int,
    val failedCount: Int,
    val reconciliationCount: Int
)

data class OfflineExpenseSyncSummary(
    val syncedCount: Int,
    val failedCount: Int
)

data class TenantDiagnosticsSummary(
    val businessId: String,
    val branchCount: Int,
    val memberCount: Int,
    val productCount: Int,
    val customerCount: Int,
    val salesCount: Int,
    val totalSalesVolumeMinor: Long,
    val fetchedAtEpochMs: Long = System.currentTimeMillis()
)

private data class SaleReturnQuantityKey(
    val productId: String,
    val unitPriceMinor: Long,
    val unitCostMinor: Long
)

private fun readCumulativeReturnedItems(
    refund: DocumentSnapshot
): Map<SaleReturnQuantityKey, Long>? {
    if (!refund.contains("cumulativeReturnedItems")) return null
    val entries = refund.get("cumulativeReturnedItems") as? List<*>
        ?: throw IllegalStateException("Stored refund return-quantity history is invalid.")
    val result = mutableMapOf<SaleReturnQuantityKey, Long>()
    entries.forEach { entry ->
        val fields = entry as? Map<*, *>
            ?: throw IllegalStateException("Stored refund return-quantity history is invalid.")
        val productId = fields["productId"] as? String
            ?: throw IllegalStateException("Stored refund return-quantity history is invalid.")
        val unitPriceMinor = (fields["unitPriceMinor"] as? Number)?.toLong()
            ?: throw IllegalStateException("Stored refund return-quantity history is invalid.")
        val unitCostMinor = (fields["unitCostMinor"] as? Number)?.toLong()
            ?: throw IllegalStateException("Stored refund return-quantity history is invalid.")
        val returnedQty = (fields["returnedQty"] as? Number)?.toLong()
            ?: throw IllegalStateException("Stored refund return-quantity history is invalid.")
        if (productId.isBlank() || unitPriceMinor < 0L || unitCostMinor < 0L || returnedQty <= 0L) {
            throw IllegalStateException("Stored refund return-quantity history is invalid.")
        }
        val key = SaleReturnQuantityKey(productId, unitPriceMinor, unitCostMinor)
        result[key] = Math.addExact(result[key] ?: 0L, returnedQty)
    }
    return result
}

private fun writeCumulativeReturnedItems(
    quantities: Map<SaleReturnQuantityKey, Long>
): List<Map<String, Any>> = quantities.entries
    .filter { it.value > 0L }
    .map { (key, returnedQty) ->
        mapOf(
            "productId" to key.productId,
            "unitPriceMinor" to key.unitPriceMinor,
            "unitCostMinor" to key.unitCostMinor,
            "returnedQty" to returnedQty
        )
    }

class PosRepository(
    private val db: FirebaseFirestore,
    private val localDb: PosDatabase? = null,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null,
    private val localEventBus: space.altavox.data.automation.LocalEventBus? = null
) {
    private val offlineExpenseSyncMutex = Mutex()
    private val offlineSaleSyncMutex = Mutex()

    private fun validateLocationCoordinates(latitude: Double?, longitude: Double?, accuracyMeters: Double?) {
        require((latitude == null) == (longitude == null)) { "Latitude and longitude must be provided together." }
        require(latitude == null || latitude.isFinite() && latitude in -90.0..90.0) { "Latitude must be between -90 and 90." }
        require(longitude == null || longitude.isFinite() && longitude in -180.0..180.0) { "Longitude must be between -180 and 180." }
        require(accuracyMeters == null || accuracyMeters.isFinite() && accuracyMeters >= 0.0) { "Location accuracy must be non-negative." }
    }

    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDb = PosDatabase.getInstance(context.applicationContext),
        auth = Firebase.auth,
        appContext = context.applicationContext,
        localEventBus = null
    )

    private val _crossTenantRulesPending = MutableStateFlow(false)
    val crossTenantRulesPending: StateFlow<Boolean> = _crossTenantRulesPending.asStateFlow()

    val engineRepo: EngineRepository by lazy {
        EngineRepository(
            db = db,
            localDb = localDb,
            auth = auth,
            onAdminRulesFallback = { _crossTenantRulesPending.value = true }
        )
    }

    val suiteRepo: BusinessSuiteRepository by lazy {
        BusinessSuiteRepository(
            db = db,
            auth = auth,
            localDb = localDb,
            onAdminRulesFallback = { _crossTenantRulesPending.value = true }
        )
    }

    val erpRepo: ErpModulesRepository by lazy {
        ErpModulesRepository(
            db = db,
            auth = auth,
            onAdminRulesFallback = { _crossTenantRulesPending.value = true }
        )
    }

    val staffGovernanceRepo: StaffGovernanceRepository by lazy {
        StaffGovernanceRepository(
            db = db,
            auth = auth,
            onAdminRulesFallback = { _crossTenantRulesPending.value = true }
        )
    }

    val catalogImageStorageGateway: FirebaseCatalogImageStorageGateway by lazy {
        FirebaseCatalogImageStorageGateway(
            firebaseAppProvider = { runCatching { db.app }.getOrNull() }
        )
    }

    val catalogImageLifecycleRepository: CatalogImageLifecycleRepository by lazy {
        CatalogImageLifecycleRepository(
            storageGateway = catalogImageStorageGateway,
            jobDao = localDb?.catalogImageJobDao(),
            productCacheDao = localDb?.productCacheDao(),
            stagingDirProvider = { storageContext()?.let(CatalogImageProcessor::stagingDirectory) },
            currentUidProvider = { auth.currentUser?.uid },
            newProductIdProvider = { generateNewProductId() },
            persistProductRecord = { business, product, actorName, actorRole, isNewProduct, awaitRemoteAck ->
                saveProduct(
                    business = business,
                    product = product,
                    actorName = actorName,
                    actorRole = actorRole,
                    isNewProduct = isNewProduct,
                    awaitRemoteAck = awaitRemoteAck
                )
            },
            updateRemoteProductImageFields = { business, productId, imageUrl, imageStoragePath, imageStatus, imageUpdatedEpochMs ->
                updateProductImageFields(
                    business = business,
                    productId = productId,
                    imageUrl = imageUrl,
                    imageStoragePath = imageStoragePath,
                    imageStatus = imageStatus,
                    imageUpdatedEpochMs = imageUpdatedEpochMs
                )
            },
            triggerBackgroundSync = { bizId ->
                storageContext()?.let { ctx ->
                    runCatching { BackgroundSyncService(ctx).triggerImmediateSync(bizId) }
                }
            }
        )
    }

    fun generateNewProductId(): String = newDocId("prd")

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private data class ResolvedBusinessImage(
        val url: String,
        val inlineBase64: String
    )

    private fun storageContext(): Context? =
        appContext ?: runCatching { db.app.applicationContext }.getOrNull()

    private val catalogCacheSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val catalogCacheMutex = Mutex()
    private val catalogSignaturesByBusiness = ConcurrentHashMap<String, MutableMap<String, String>>()

    private fun Product.toCachedEntity(
        businessIdOverride: String = businessId,
        localStagedImagePath: String = "",
        pendingStoragePath: String = ""
    ): CachedProductEntity = CachedProductEntity(
        id = id,
        businessId = businessIdOverride.ifBlank { businessId },
        branchId = branchId,
        name = name,
        sku = sku,
        barcode = barcode,
        hsnCode = hsnCode,
        mrpMinor = mrpMinor,
        category = category,
        brand = brand,
        variantName = variantName,
        itemType = itemType,
        description = description,
        unit = unit,
        secondaryUnit = secondaryUnit,
        unitConversionFactor = unitConversionFactor,
        secondaryStockRemainder = secondaryStockRemainder,
        openingStockQty = openingStockQty,
        purchasePriceMinor = purchasePriceMinor,
        sellingPriceMinor = sellingPriceMinor,
        wholesalePriceMinor = wholesalePriceMinor,
        taxRateBps = taxRateBps,
        taxCalculationType = taxCalculationType,
        fixedTaxMinorPerUnit = fixedTaxMinorPerUnit,
        stockQty = stockQty,
        minStockLevel = minStockLevel,
        damagedQty = damagedQty,
        expiredQty = expiredQty,
        batchNumber = batchNumber,
        expiryDateIso = expiryDateIso,
        requiresPrescription = requiresPrescription,
        manufacturer = manufacturer,
        registrationRef = registrationRef,
        isQuarantined = isQuarantined,
        size = size,
        color = color,
        weightOrMeasure = weightOrMeasure,
        warrantyMonths = warrantyMonths,
        isActive = isActive,
        imageUrl = imageUrl,
        imageStoragePath = imageStoragePath.ifBlank { pendingStoragePath },
        imageStatus = if (localStagedImagePath.isNotBlank()) {
            CatalogImageSyncStatus.PENDING_UPLOAD.name
        } else {
            imageStatus
        },
        imageUpdatedEpochMs = imageUpdatedEpochMs,
        localStagedImagePath = localStagedImagePath
    )

    private fun scheduleProductCacheSync(businessId: String, products: List<Product>) {
        val dbLocal = localDb ?: return
        catalogCacheSyncScope.launch {
            persistProductCacheDiff(dbLocal, businessId, products)
        }
    }

    private suspend fun persistProductCacheDiff(
        dbLocal: PosDatabase,
        businessId: String,
        products: List<Product>
    ) {
        catalogCacheMutex.withLock {
            runCatching {
                val pendingUploads = dbLocal.catalogImageJobDao()
                    .getAllPendingJobs(businessId)
                    .filter { it.jobType == CatalogImageJobTypes.UPLOAD }
                    .associateBy { it.productId }
                val known = catalogSignaturesByBusiness.getOrPut(businessId) {
                    mutableMapOf()
                }
                val diff = CatalogCacheDiffSyncer.computeDiff(
                    products = products,
                    pendingUploadsByProductId = pendingUploads,
                    knownSignatures = known
                )
                if (diff.changedProducts.isNotEmpty()) {
                    diff.changedProducts.map { p ->
                        val pending = pendingUploads[p.id]
                        p.toCachedEntity(
                            businessIdOverride = p.businessId.ifBlank { businessId },
                            localStagedImagePath = pending?.stagedFilePath.orEmpty(),
                            pendingStoragePath = pending?.targetStoragePath.orEmpty()
                        )
                    }.chunked(250).forEach { chunk ->
                        dbLocal.productCacheDao().upsertAll(chunk)
                    }
                }
                if (diff.removedProductIds.isNotEmpty()) {
                    val existingIds = dbLocal.productCacheDao().getAllIdsForBusiness(businessId).toSet()
                    val idsToDelete = diff.removedProductIds.filter { it in existingIds }
                    if (idsToDelete.isNotEmpty()) {
                        idsToDelete.chunked(400).forEach { chunk ->
                            dbLocal.productCacheDao().deleteByIds(businessId, chunk)
                        }
                    }
                }
            }.onFailure { error ->
                android.util.Log.w("PosRepository", "Product cache diff sync skipped: ${error.message}")
            }
        }
    }

    private val platformAdminAllowed: Boolean
        get() = PlatformAdminSession.isPlatformAdminFor(auth.currentUser?.uid)

    suspend fun resolvePlatformAdminUser(forceRefresh: Boolean = false): Boolean =
        auth.resolvePlatformAdminSession(forceRefresh)

    suspend fun updatePlatformTenantEntitlements(
        businessId: String,
        subscriptionTier: String,
        isSuspended: Boolean,
        enableHrPayroll: Boolean,
        enableAssets: Boolean,
        enableFleet: Boolean,
        enableProjects: Boolean,
        enableQuality: Boolean,
        enableManufacturingBom: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (!resolvePlatformAdminUser(forceRefresh = true)) {
                return Result.failure(SecurityException("Verified platform administrator access is required."))
            }
            val cleanBusinessId = businessId.trim()
            require(Regex("^[A-Za-z0-9_-]{1,128}$").matches(cleanBusinessId)) {
                "Workspace ID is invalid."
            }
            val cleanTier = subscriptionTier.trim().uppercase(java.util.Locale.ROOT)
            require(cleanTier in setOf("FREE", "STANDARD", "ENTERPRISE")) {
                "Subscription tier is invalid."
            }
            val businessRef = db.collection("businesses").document(cleanBusinessId)
            val auditRef = businessRef.collection("audit_logs").document(newDocId("aud"))
            db.runTransaction { tx ->
                val businessSnapshot = tx.get(businessRef)
                require(businessSnapshot.exists()) { "Workspace no longer exists." }
                val ownerId = businessSnapshot.getString("ownerId").orEmpty()
                val memberUids = (businessSnapshot.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                require(ownerId.isNotBlank() && memberUids.isNotEmpty()) {
                    "Workspace tenancy metadata is invalid."
                }
                val patch = mapOf(
                    "subscriptionTier" to cleanTier,
                    "isSuspended" to isSuspended,
                    "enableHrPayroll" to enableHrPayroll,
                    "enableAssets" to enableAssets,
                    "enableFleet" to enableFleet,
                    "enableProjects" to enableProjects,
                    "enableQuality" to enableQuality,
                    "enableManufacturingBom" to enableManufacturingBom,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.update(businessRef, patch)
                tx.set(
                    auditRef,
                    mapOf(
                        "businessId" to cleanBusinessId,
                        "ownerId" to ownerId,
                        "memberUids" to memberUids,
                        "actorUid" to uid,
                        "actorName" to auth.currentUser?.displayName.orEmpty().ifBlank { "Platform administrator" },
                        "actorRole" to PosRole.PLATFORM_SUPER_ADMIN.name,
                        "action" to "UPDATE_TENANT_ENTITLEMENTS",
                        "entityType" to "BUSINESS",
                        "entityId" to cleanBusinessId,
                        "details" to "Updated tenant access: suspended=$isSuspended",
                        "branchId" to "",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId")
            Result.failure(e)
        }
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { UUID.randomUUID().toString() }

    private fun generateRepeatVisitCouponCode(): String =
        UUID.randomUUID().toString().replace("-", "").take(8).uppercase()

    private fun saleRequestFingerprint(
        businessId: String,
        branchId: String,
        cashierUid: String,
        customer: Customer?,
        cartItems: List<CartItem>,
        totals: space.altavox.domain.finance.SaleTotals,
        cartDiscountMinor: Long,
        cartDiscountPercent: Int,
        payments: List<SplitPaymentEntry>,
        notes: String,
        prescriptionRef: String,
        tableName: String,
        promoCode: String = "",
        discountSource: String = "NONE",
        walkInCustomerName: String = "",
        walkInCustomerPhone: String = ""
    ): String {
        val canonical = JSONObject().apply {
            put("businessId", businessId)
            put("branchId", branchId)
            put("cashierUid", cashierUid)
            put("customerId", customer?.id.orEmpty())
            put("customerName", walkInCustomerName.trim().ifBlank { customer?.name.orEmpty() })
            put("customerPhone", walkInCustomerPhone.trim())
            put("cartDiscountMinor", cartDiscountMinor)
            put("cartDiscountPercent", cartDiscountPercent)
            put("promoCode", promoCode.trim().uppercase())
            put("discountSource", discountSource)
            put("subtotalMinor", totals.subtotalMinor)
            put("discountMinor", totals.totalDiscountMinor)
            put("taxMinor", totals.taxMinor)
            put("additionalChargeMinor", totals.additionalChargeMinor)
            put("roundOffMinor", totals.roundOffMinor)
            put("totalMinor", totals.totalMinor)
            put("costOfGoodsMinor", totals.costOfGoodsMinor)
            put("items", JSONArray().apply {
                cartItems.forEach { item ->
                    put(
                        JSONObject().apply {
                            put("productId", item.productId)
                            put("sku", item.sku)
                            put("qty", item.effectiveStockUnitsForDeduction)
                            put("qtyDecimal", item.effectiveQty.stripTrailingZeros().toPlainString())
                            put("unitPriceMinor", item.unitPriceMinor)
                            put("unitCostMinor", item.unitCostMinor)
                            put("lineDiscountMinor", item.effectiveLineDiscountMinor)
                            put("taxRateBps", item.taxRateBps)
                            put("taxCalculationType", item.taxCalculationType.name)
                            put("fixedTaxMinorPerUnit", item.fixedTaxMinorPerUnit)
                            put("netLineMinor", item.netLineMinor)
                        }
                    )
                }
            })
            put("payments", JSONArray().apply {
                payments.forEach { payment ->
                    put(
                        JSONObject().apply {
                            put("method", payment.method.name)
                            put("amountMinor", payment.amountMinor)
                            put("reference", payment.reference.trim())
                        }
                    )
                }
            })
            put("notes", notes.take(300))
            put("prescriptionRef", prescriptionRef.take(120))
            put("tableName", tableName.take(80))
        }.toString()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private suspend fun enqueueAutomationOutbox(
        event: PosDomainEvent,
        webhookSlug: String
    ) {
        val bus = localEventBus
        if (bus != null) {
            runCatching {
                bus.publish(event = event, webhookSlug = webhookSlug, triggerWorkManager = true)
            }
            return
        }
        val dao = localDb?.outboxEventDao() ?: return
        runCatching {
            val existing = dao.countActiveOrAckedByCorrelation(event.organizationId, event.correlationId)
            if (existing > 0) return@runCatching
            val storedPayload = JSONObject().apply {
                put("webhookSlug", webhookSlug)
                put("envelope", JSONObject(event.toEnvelopeJson()))
            }.toString()
            dao.upsert(
                OutboxEventEntity(
                    id = event.eventId,
                    businessId = event.organizationId,
                    branchId = event.branchId,
                    eventType = event.eventType,
                    correlationId = event.correlationId,
                    payloadVersion = 1,
                    payloadJson = storedPayload,
                    status = OfflineSyncStates.QUEUED,
                    createdEpochMs = event.epochMs
                )
            )
            appContext?.let { ctx ->
                space.altavox.nativebridge.services.BackgroundSyncService(ctx)
                    .triggerImmediateSync(event.organizationId)
            }
        }
    }

    private fun <T> safeCollectionFlow(
        path: String,
        flowFactory: (String) -> Flow<List<T>>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        emitAll(
            flowFactory(uid).catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    // -------------------------------------------------------------------------
    // Bootstrap & Workspace Setup
    // -------------------------------------------------------------------------
    suspend fun ensureWorkspaceBootstrapped(
        displayName: String,
        email: String
    ): Result<UserProfile> {
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val existingUserSnap = userRef.get().await()
            val existingUser = existingUserSnap.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (existingUser != null && existingUser.activeBusinessId.isNotBlank()) {
                val activeBizAccessible = try {
                    db.collection("businesses")
                        .document(existingUser.activeBusinessId)
                        .get()
                        .await()
                        .exists()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    !e.isFirestorePermissionDenied()
                }
                if (activeBizAccessible) {
                    upsertUserDirectoryEntry(uid, existingUser.displayName.ifBlank { displayName }, email.ifBlank { existingUser.email })
                    return Result.success(existingUser)
                }
            }

            val existingBiz = findAccessibleBusiness(uid)

            val businessId: String
            val branchId: String

            if (existingBiz != null) {
                businessId = existingBiz.id
                branchId = try {
                    db.collection("businesses").document(businessId)
                        .collection("branches")
                        .resilientAdminGet(
                            uid = uid,
                            platformAdmin = platformAdminAllowed,
                            onPermissionFallback = { _crossTenantRulesPending.value = true }
                        )
                        .documents.firstOrNull()?.id ?: ""
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e.isFirestorePermissionDenied()) "" else throw e
                }
            } else {
                businessId = newDocId("biz")
                branchId = newDocId("br")
                val warehouseId = newDocId("wh")
                val cleanName = displayName.ifBlank { "Store Owner" }.take(80)
                val bizName = "${cleanName.split(" ").firstOrNull().orEmpty().ifBlank { "Karibu" }} Enterprise"

                val bizRef = db.collection("businesses").document(businessId)
                bizRef.set(
                    mapOf(
                        "name" to bizName,
                        "businessType" to "Retail",
                        "initialSetupComplete" to false,
                        "country" to "Tanzania",
                        "currency" to "TZS",
                        "timezone" to java.util.TimeZone.getDefault().id,
                        "taxRateBps" to 1800L,
                        "tinNumber" to "",
                        "vatNumber" to "",
                        "address" to "",
                        "phone" to "",
                        "logoBase64" to "",
                        "receiptHeaderNote" to "",
                        "receiptFooter" to "Thank you for shopping with us! Karibu tena.",
                        "showLogoOnReceipt" to true,
                        "showQrOnReceipt" to true,
                        "showLogoOnQr" to false,
                        "receiptQrSize" to "COMPACT",
                        "printerWidthMm" to 80L,
                        "enableRestaurantModule" to false,
                        "enablePharmacyModule" to false,
                        "taxInclusivePricing" to false,
                        "allowNegativeStock" to false,
                        "ownerId" to uid,
                        "memberUids" to listOf(uid),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                val batch = db.batch()
                val branchRef = bizRef.collection("branches").document(branchId)
                batch.set(
                    branchRef,
                    mapOf(
                        "businessId" to businessId,
                        "ownerId" to uid,
                        "memberUids" to listOf(uid),
                        "name" to "Headquarters Branch",
                        "code" to "HQ-01",
                        "address" to "",
                        "phone" to "",
                        "managerName" to cleanName,
                        "isMain" to true,
                        "isActive" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val whRef = bizRef.collection("warehouses").document(warehouseId)
                batch.set(
                    whRef,
                    mapOf(
                        "businessId" to businessId,
                        "ownerId" to uid,
                        "memberUids" to listOf(uid),
                        "branchId" to branchId,
                        "name" to "Main Store Warehouse",
                        "location" to "HQ-01",
                        "isDefault" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val memberRef = bizRef.collection("members").document(sanitizeId(uid))
                batch.set(
                    memberRef,
                    mapOf(
                        "businessId" to businessId,
                        "ownerId" to uid,
                        "memberUids" to listOf(uid),
                        "userId" to uid,
                        "displayName" to cleanName,
                        "email" to email.take(150),
                        "role" to PosRole.BUSINESS_OWNER.name,
                        "branchId" to branchId,
                        "permissions" to RolePermissionMatrix.defaultPermissionsFor(PosRole.BUSINESS_OWNER).map { it.name },
                        "isActive" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))
                batch.set(
                    auditRef,
                    mapOf(
                        "businessId" to businessId,
                        "ownerId" to uid,
                        "memberUids" to listOf(uid),
                        "actorUid" to uid,
                        "actorName" to cleanName,
                        "actorRole" to PosRole.BUSINESS_OWNER.name,
                        "action" to "BUSINESS_BOOTSTRAP",
                        "entityType" to "BUSINESS",
                        "entityId" to businessId,
                        "details" to "Initialized workspace $bizName (TZS, ${java.util.TimeZone.getDefault().id})",
                        "branchId" to branchId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                AccountingEngine.DEFAULT_ACCOUNTS.forEach { acc ->
                    batch.set(
                        bizRef.collection("accounts").document("acc_${acc.code}"),
                        mapOf(
                            "businessId" to businessId,
                            "ownerId" to uid,
                            "memberUids" to listOf(uid),
                            "code" to acc.code,
                            "name" to acc.name,
                            "accountType" to acc.accountType,
                            "normalSide" to acc.normalSide,
                            "isSystem" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                batch.commit().await()
            }

            if (existingUser != null) {
                userRef.update(
                    mapOf(
                        "displayName" to displayName.ifBlank { existingUser.displayName }.ifBlank { "Store User" }.take(100),
                        "email" to email.ifBlank { existingUser.email }.take(150),
                        "activeBusinessId" to businessId,
                        "activeBranchId" to branchId,
                        "language" to (if (existingUser.language == "sw") "sw" else "en"),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val profilePayload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.ifBlank { "Store User" }.take(100),
                    "email" to email.take(150),
                    "activeBusinessId" to businessId,
                    "activeBranchId" to branchId,
                    "language" to "en",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(profilePayload).await()
            }
            upsertUserDirectoryEntry(uid, displayName.ifBlank { "Store User" }, email)
            val refreshed = userRef.get().await().toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserProfile(
                id = uid,
                userId = uid,
                displayName = displayName,
                email = email,
                activeBusinessId = businessId,
                activeBranchId = branchId,
                language = "en"
            )
            Result.success(refreshed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users")
            Result.failure(e)
        }
    }

    private fun sha256Hex(raw: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }

    private suspend fun upsertUserDirectoryEntry(uid: String, displayName: String, email: String) {
        val normalizedEmail = email.trim().lowercase()
        if (normalizedEmail.isBlank() || !normalizedEmail.contains("@")) return
        val emailHash = sha256Hex(normalizedEmail)
        runCatching {
            db.collection("user_directory").document(emailHash).set(
                mapOf(
                    "userId" to uid,
                    "displayName" to displayName.ifBlank { "Store User" }.take(100),
                    "email" to normalizedEmail.take(150),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun lookupUserByEmail(email: String): Result<UserDirectoryEntry?> {
        return try {
            requireUserId()
            val normalizedEmail = email.trim().lowercase()
            if (normalizedEmail.isBlank() || !normalizedEmail.contains("@")) {
                return Result.failure(IllegalArgumentException("Enter a valid email address."))
            }
            val emailHash = sha256Hex(normalizedEmail)
            val snap = db.collection("user_directory").document(emailHash).get().await()
            val entry = if (snap.exists()) {
                snap.toObject(UserDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "user_directory")
            Result.failure(e)
        }
    }

    suspend fun updateUserWorkspaceSelection(
        businessId: String,
        branchId: String,
        language: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            val normalizedLanguage = if (language == "sw") "sw" else "en"
            ref.update(
                mapOf(
                    "activeBusinessId" to businessId,
                    "activeBranchId" to branchId,
                    "language" to normalizedLanguage,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Real-Time Firestore Observations (Scoped with memberUids)
    // -------------------------------------------------------------------------
    private fun businessDiscovery(uid: String) =
        db.collection("users").document(uid).collection("business_discovery")

    private fun memberBusinessReferences(snapshot: QuerySnapshot): List<DocumentReference> =
        snapshot.documents.map { db.collection("businesses").document(it.id) }.distinctBy { it.path }

    suspend fun verifyManagerOverridePin(businessId: String, pin: String): Result<Boolean> = try {
    val data = FirebaseFunctions.getInstance("us-central1")
      .getHttpsCallable("verifyManagerOverridePin")
      .call(mapOf("businessId" to businessId, "pin" to pin))
      .await()
      .data as? Map<*, *>
    Result.success(data?.get("approved") == true)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun setManagerOverridePin(businessId: String, pin: String): Result<Unit> = try {
    FirebaseFunctions.getInstance("us-central1")
      .getHttpsCallable("setManagerOverridePin")
      .call(mapOf("businessId" to businessId, "pin" to pin))
      .await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  private suspend fun refreshBusinessDiscovery(uid: String) {
        val response = FirebaseFunctions.getInstance("us-central1")
            .getHttpsCallable("listMyBusinessIds").call().await().data as? Map<*, *>
            ?: throw IllegalStateException("Business discovery response is invalid.")
        val rawIds = response["businessIds"] as? List<*>
            ?: throw IllegalStateException("Business discovery response is invalid.")
        val ids = rawIds.map { value ->
            (value as? String)?.takeIf { it.matches(Regex("^[a-zA-Z0-9_-]{1,128}$")) }
                ?: throw IllegalStateException("Business discovery response is invalid.")
        }.toSet()
        val collection = businessDiscovery(uid)
        val existing = collection.get().await().documents.map { it.id }.toSet()
        val changes = (ids - existing).map { it to true } + (existing - ids).map { it to false }
        changes.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (id, add) ->
                val reference = collection.document(id)
                if (add) batch.set(reference, mapOf("businessId" to id)) else batch.delete(reference)
            }
            batch.commit().await()
        }
    }

    private suspend fun accessibleBusinessDocuments(uid: String): List<DocumentSnapshot> {
        try {
            refreshBusinessDiscovery(uid)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            android.util.Log.w("PosRepository", "Could not refresh business discovery", error)
        }
        val owned = db.collection("businesses").whereEqualTo("ownerId", uid).get().await().documents
        val memberships = try {
            businessDiscovery(uid).get().await().documents
        } catch (error: Exception) {
            if (error is CancellationException || !error.isFirestorePermissionDenied()) throw error
            emptyList()
        }
        val businesses = owned.toMutableList()
        for (document in memberships) {
            val reference = db.collection("businesses").document(document.id)
            if (businesses.any { it.id == reference.id }) continue
            try {
                val snapshot = reference.get().await()
                if (snapshot.exists()) businesses.add(snapshot)
            } catch (error: Exception) {
                if (error is CancellationException || !error.isFirestorePermissionDenied()) throw error
            }
        }
        return businesses
    }

    private suspend fun findAccessibleBusiness(uid: String): DocumentSnapshot? {
        val owned = try {
            db.collection("businesses").whereEqualTo("ownerId", uid).limit(1).get().await()
        } catch (error: Exception) {
            if (error is CancellationException || !error.isFirestorePermissionDenied()) throw error
            null
        }
        owned?.documents?.firstOrNull()?.let { return it }
        try {
            refreshBusinessDiscovery(uid)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            android.util.Log.w("PosRepository", "Could not refresh business discovery during bootstrap", error)
        }
        val cached = try {
            businessDiscovery(uid).get().await().documents
        } catch (error: Exception) {
            if (error is CancellationException || !error.isFirestorePermissionDenied()) throw error
            emptyList()
        }
        for (document in cached) {
            val business = db.collection("businesses").document(document.id)
            try {
                val snapshot = business.get().await()
                if (snapshot.exists()) return snapshot
            } catch (error: Exception) {
                if (error is CancellationException || !error.isFirestorePermissionDenied()) throw error
            }
        }
        return null
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun memberBusinesses(uid: String): Flow<List<Business>> = channelFlow {
        launch {
            // Defer periodic Cloud Function membership discovery slightly so critical startup
            // reads (profile, active business, products) finish without cold-start contention.
            delay(3_500L)
            while (isActive) {
                try {
                    refreshBusinessDiscovery(uid)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    android.util.Log.w("PosRepository", "Could not refresh business discovery", error)
                }
                delay(60_000)
            }
        }
        val owned = db.collection("businesses").whereEqualTo("ownerId", uid).snapshots()
            .map { it.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                if (error.isFirestorePermissionDenied()) emit(emptyList()) else throw error
            }
        val memberships = businessDiscovery(uid).snapshots()
            .map { memberBusinessReferences(it) }
            .catch { error ->
                if (error.isFirestorePermissionDenied()) emit(emptyList()) else throw error
            }
            .flatMapLatest { references ->
                if (references.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    combine(references.map { reference ->
                        reference.snapshots()
                            .map { it.toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                            .catch { error ->
                                if (error.isFirestorePermissionDenied()) emit(null) else throw error
                            }
                    }) { businesses -> businesses.filterNotNull() }
                }
            }
        combine(owned, memberships) { ownedBusinesses, memberBusinesses ->
            (ownedBusinesses + memberBusinesses).distinctBy { it.id }
        }.collect { send(it) }
    }

    fun observeBusinesses(): Flow<List<Business>> = safeCollectionFlow("businesses") { uid ->
        if (!platformAdminAllowed) {
            memberBusinesses(uid)
        } else {
            db.collection("businesses").snapshots()
                .map { snapshot ->
                    _crossTenantRulesPending.value = false
                    snapshot.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    if (error.isFirestorePermissionDenied()) {
                        _crossTenantRulesPending.value = true
                        emitAll(memberBusinesses(uid))
                    } else {
                        throw error
                    }
                }
        }
    }

    fun observeGlobalAnnouncements(): Flow<List<GlobalAnnouncement>> {
        return safeCollectionFlow("global_announcements") {
            db.collection("global_announcements")
                .snapshots()
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        GlobalAnnouncement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val visible = if (platformAdminAllowed) list else list.filter { it.status == "PUBLISHED" }
                    visible.sortedByDescending {
                        it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
                    }
                }
                .catch { error ->
                    if (error.isFirestorePermissionDenied()) {
                        if (platformAdminAllowed) _crossTenantRulesPending.value = true
                        emit(emptyList())
                    } else {
                        throw error
                    }
                }
        }
    }

    fun observeGlobalAnnouncementReadIds(): Flow<List<String>> {
        return safeCollectionFlow("announcement_reads") { uid ->
            db.collection("users").document(uid)
                .collection("announcement_reads")
                .snapshots()
                .map { snapshot -> snapshot.documents.map { it.id } }
                .catch { error ->
                    if (error.isFirestorePermissionDenied()) {
                        emit(emptyList())
                    } else {
                        throw error
                    }
                }
        }
    }

    fun observeAndroidReleaseManifest(): Flow<AppReleaseInfo?> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("platform_releases")
                .document("android")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(AppReleaseInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (error.isFirestorePermissionDenied()) {
                        emit(null)
                    } else {
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(exceptionToLog, OperationType.GET, "platform_releases/android")
                        }
                        throw error
                    }
                }
        )
    }

    fun observePlatformReleases(): Flow<List<AppReleaseInfo>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("platform_releases")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AppReleaseInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (error.isFirestorePermissionDenied()) {
                        emit(emptyList())
                    } else {
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, "platform_releases")
                        }
                        throw error
                    }
                }
        )
    }

    suspend fun publishPlatformRelease(
        platformId: String,
        latestVersionCode: Long,
        latestVersionName: String,
        minSupportedVersionCode: Long,
        releaseChannel: String,
        releaseNotes: String,
        downloadUrl: String,
        playStoreUrl: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (!resolvePlatformAdminUser(forceRefresh = true)) {
                return Result.failure(SecurityException("Verified platform administrator access is required."))
            }
            val cleanPlatform = platformId.trim().lowercase(java.util.Locale.ROOT)
            require(cleanPlatform in setOf("android", "desktop", "web")) { "Platform must be android, desktop, or web." }
            require(latestVersionCode in 1L..100_000_000L) { "Version code must be between 1 and 100,000,000." }
            val cleanVersionName = latestVersionName.trim()
            require(cleanVersionName.length in 1..64) { "Version name is required (max 64 chars)." }
            val cleanMinSupported = minSupportedVersionCode.coerceIn(1L, 100_000_000L)
            val cleanChannel = releaseChannel.trim()
            require(cleanChannel.length in 2..32) { "Release channel must be 2-32 chars." }
            val cleanNotes = releaseNotes.trim().take(1000)
            val cleanDownloadUrl = downloadUrl.trim()
            val cleanPlayUrl = playStoreUrl.trim()
            require(cleanDownloadUrl.isEmpty() || (cleanDownloadUrl.startsWith("https://") && cleanDownloadUrl.length <= 512)) {
                "Download URL must start with https://"
            }
            require(cleanPlayUrl.isEmpty() || (cleanPlayUrl.startsWith("https://") && cleanPlayUrl.length <= 512)) {
                "Play Store URL must start with https://"
            }
            val publisher = (auth.currentUser?.email ?: uid).take(100)
            db.collection("platform_releases").document(cleanPlatform).set(
                mapOf(
                    "platform" to cleanPlatform,
                    "latestVersionCode" to latestVersionCode,
                    "latestVersionName" to cleanVersionName,
                    "minSupportedVersionCode" to cleanMinSupported,
                    "releaseChannel" to cleanChannel,
                    "releaseNotes" to cleanNotes,
                    "downloadUrl" to cleanDownloadUrl,
                    "playStoreUrl" to cleanPlayUrl,
                    "publishedBy" to publisher,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "platform_releases/$platformId")
            Result.failure(e)
        }
    }

    fun observeBranches(businessId: String): Flow<List<Branch>> {
        val path = "businesses/$businessId/branches"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("branches")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(Branch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeWarehouses(businessId: String): Flow<List<Warehouse>> {
        val path = "businesses/$businessId/warehouses"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("warehouses")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(Warehouse::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeInvoiceTemplates(businessId: String): Flow<List<InvoiceTemplateDefinition>> {
        val path = "businesses/$businessId/invoice_templates"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("invoice_templates")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        InvoiceTemplateDefinition(
                            id = doc.id,
                            businessId = businessId,
                            name = doc.getString("name").orEmpty(),
                            paperWidthMm = doc.getLong("paperWidthMm")?.toInt() ?: 80,
                            showLogo = doc.getBoolean("showLogo") ?: true,
                            showTaxBreakdown = doc.getBoolean("showTaxBreakdown") ?: true,
                            showQrVerification = doc.getBoolean("showQrVerification") ?: false,
                            footerText = doc.getString("footerText").orEmpty(),
                            isDefault = doc.getBoolean("isDefault") ?: false,
                            isActive = doc.getBoolean("isActive") ?: true
                        ).validate().getOrNull()
                    }.sortedWith(compareByDescending<InvoiceTemplateDefinition> { it.isDefault }.thenBy { it.name.lowercase() })
                }
        }
    }

    fun observeIntegrationConnections(businessId: String): Flow<List<IntegrationConnection>> {
        val path = "businesses/$businessId/integration_connections"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("integration_connections")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        IntegrationConnection(
                            id = doc.id,
                            businessId = businessId,
                            providerCode = doc.getString("providerCode").orEmpty(),
                            credentialReference = doc.getString("credentialReference").orEmpty(),
                            status = runCatching {
                                IntegrationStatus.valueOf(doc.getString("status") ?: IntegrationStatus.NEEDS_CONFIGURATION.name)
                            }.getOrDefault(IntegrationStatus.NEEDS_CONFIGURATION),
                            lastVerifiedAtEpochMs = doc.getLong("lastVerifiedAtEpochMs"),
                            verificationReference = doc.getString("verificationReference"),
                            isActive = doc.getBoolean("isActive") ?: true
                        ).validate().getOrNull()
                    }.sortedBy { it.providerCode }
                }
        }
    }

    fun observeMembers(businessId: String): Flow<List<BusinessMember>> {
        val path = "businesses/$businessId/members"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("members")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(BusinessMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    /**
     * Business-scoped cloud stream for service jobs. Room remains the UI source;
     * callers merge snapshots into Room so the production queue works offline.
     */
    fun observeServiceOrders(businessId: String): Flow<List<ServiceOrderEntity>> {
        val path = "businesses/$businessId/service_orders"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId)
                .collection("service_orders")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val storedBusinessId = doc.getString("businessId") ?: return@mapNotNull null
                        if (storedBusinessId != businessId) return@mapNotNull null
                        val finishing = (doc.get("finishing") as? List<*>)
                            ?.filterIsInstance<String>()
                            .orEmpty()
                        val createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                        val updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: createdAt
                        ServiceOrderEntity(
                            id = doc.id,
                            businessId = storedBusinessId,
                            branchId = doc.getString("branchId").orEmpty(),
                            orderNumber = doc.getString("orderNumber").orEmpty(),
                            customerId = doc.getString("customerId").orEmpty(),
                            customerName = doc.getString("customerName").orEmpty(),
                            customerPhone = doc.getString("customerPhone").orEmpty(),
                            serviceProductId = doc.getString("serviceProductId").orEmpty(),
                            serviceName = doc.getString("serviceName").orEmpty(),
                            serviceCategory = doc.getString("serviceCategory").orEmpty(),
                            quantity = doc.getLong("quantity") ?: 1L,
                            unit = doc.getString("unit").orEmpty(),
                            paperSize = doc.getString("paperSize").orEmpty(),
                            paperType = doc.getString("paperType").orEmpty(),
                            printSides = doc.getString("printSides").orEmpty(),
                            colourMode = doc.getString("colourMode").orEmpty(),
                            pageCount = doc.getLong("pageCount") ?: 0L,
                            copyCount = doc.getLong("copyCount") ?: 1L,
                            finishingJson = JSONArray(finishing).toString(),
                            eventDateIso = doc.getString("eventDateIso").orEmpty(),
                            dueDateIso = doc.getString("dueDateIso").orEmpty(),
                            designNotes = doc.getString("designNotes").orEmpty(),
                            customerInstructions = doc.getString("customerInstructions").orEmpty(),
                            quotedAmountMinor = doc.getLong("quotedAmountMinor") ?: 0L,
                            depositAmountMinor = doc.getLong("depositAmountMinor") ?: 0L,
                            balanceAmountMinor = doc.getLong("balanceAmountMinor") ?: 0L,
                            status = doc.getString("status") ?: "RECEIVED",
                            statusNote = doc.getString("statusNote").orEmpty(),
                            createdEpochMs = doc.getLong("createdEpochMs") ?: createdAt,
                            updatedEpochMs = doc.getLong("updatedEpochMs") ?: updatedAt
                        )
                    }
                }
        }
    }

    fun observeProducts(businessId: String): Flow<List<Product>> {
        val path = "businesses/$businessId/products"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("products")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) { snap ->
                    val list = snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    scheduleProductCacheSync(businessId, list)
                    list
                }
        }
    }

    suspend fun refreshDashboardData(businessId: String): Result<Unit> {
        if (businessId.isBlank()) {
            return Result.failure(IllegalArgumentException("No active business selected"))
        }
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(businessId)
            val prodSnap = bizRef.collection("products")
                .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
            val products = prodSnap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            localDb?.let { dbLocal ->
                persistProductCacheDiff(dbLocal, businessId, products)
            }
            // Refresh sales; finance collections are observed separately with their own permissions.
            bizRef.collection("sales")
                .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "businesses/$businessId/dashboard")
            Result.failure(e)
        }
    }

    fun observeCachedProducts(businessId: String): Flow<List<CachedProductEntity>> =
        localDb?.productCacheDao()?.observeProducts(businessId) ?: flow { emit(emptyList()) }

    fun observeCatalogImageJobs(businessId: String): Flow<List<CatalogImageJobEntity>> =
        localDb?.catalogImageJobDao()?.observeJobs(businessId) ?: flow { emit(emptyList()) }

    fun observeOfflineQueue(businessId: String): Flow<List<OfflineSaleQueueEntity>> =
        localDb?.offlineSaleQueueDao()?.observeQueue(businessId) ?: flow { emit(emptyList()) }

    fun observeOfflineExpenses(businessId: String): Flow<List<OfflineExpenseQueueEntity>> =
        localDb?.offlineExpenseQueueDao()?.observeExpenses(businessId) ?: flow { emit(emptyList()) }

    fun observeOutboxEvents(businessId: String): Flow<List<OutboxEventEntity>> =
        localDb?.outboxEventDao()?.observeOutbox(businessId) ?: flow { emit(emptyList()) }

    fun observeParkedCarts(businessId: String): Flow<List<ParkedCartEntity>> =
        localDb?.parkedCartDao()?.observeParkedCarts(businessId) ?: flow { emit(emptyList()) }

    fun observeSecurityEvents(businessId: String): Flow<List<SecurityEventEntity>> =
        localDb?.securityEventDao()?.observeEvents(businessId) ?: flow { emit(emptyList()) }

    fun observeAutomationRules(businessId: String): Flow<List<AutomationRuleEntity>> =
        localDb?.automationDao()?.observeRules(businessId) ?: flow { emit(emptyList()) }

    fun observeAutomationRunHistory(businessId: String): Flow<List<AutomationRunHistoryEntity>> =
        localDb?.automationDao()?.observeHistory(businessId) ?: flow { emit(emptyList()) }

    suspend fun getAutomationRulesSnapshot(businessId: String): List<AutomationRuleEntity> =
        localDb?.automationDao()?.getRules(businessId) ?: emptyList()

    suspend fun upsertAutomationRules(rules: List<AutomationRuleEntity>) {
        if (rules.isEmpty()) return
        localDb?.automationDao()?.upsertRules(rules)
    }

    suspend fun setAutomationRuleEnabled(businessId: String, ruleId: String, enabled: Boolean, actorUid: String) {
        localDb?.automationDao()?.setRuleEnabled(ruleId, businessId, enabled, actorUid)
    }

    suspend fun insertAutomationRunHistory(entries: List<AutomationRunHistoryEntity>) {
        val dao = localDb?.automationDao() ?: return
        entries.forEach { dao.insertHistory(it) }
    }

    suspend fun recordSecurityEvent(
        businessId: String,
        branchId: String = "",
        eventType: String,
        severity: String = "WARNING",
        actorUid: String = auth.currentUser?.uid.orEmpty(),
        actorName: String = "",
        entityType: String = "SECURITY",
        entityId: String = "",
        summary: String
    ) {
        val dao = localDb?.securityEventDao() ?: return
        if (businessId.isBlank()) return
        runCatching {
            val prevHash = dao.getLatestHash(businessId).orEmpty().ifBlank { AuditHashChain.GENESIS_HASH }
            val nowMs = System.currentTimeMillis()
            val id = newDocId("sec")
            val entryHash = AuditHashChain.computeEntryHash(
                prevHash = prevHash,
                businessId = businessId,
                branchId = branchId,
                action = eventType,
                entityType = entityType,
                entityId = entityId.ifBlank { id },
                actorUid = actorUid,
                summary = summary,
                createdEpochMs = nowMs
            )
            dao.insert(
                SecurityEventEntity(
                    id = id,
                    businessId = businessId,
                    branchId = branchId,
                    eventType = eventType,
                    severity = severity,
                    actorUid = actorUid,
                    actorName = actorName.take(80),
                    entityType = entityType,
                    entityId = entityId.ifBlank { id },
                    summary = summary.take(280),
                    prevHash = prevHash,
                    entryHash = entryHash,
                    createdEpochMs = nowMs
                )
            )
        }
    }

    suspend fun verifySecurityHashChain(businessId: String): HashChainVerificationResult {
        val dao = localDb?.securityEventDao() ?: return HashChainVerificationResult(
            isValid = true,
            totalChecked = 0,
            summary = "Local security audit store not initialized."
        )
        val entries = dao.getAllAscending(businessId).map { e ->
            HashChainedAuditEntry(
                id = e.id,
                businessId = e.businessId,
                branchId = e.branchId,
                action = e.eventType,
                entityType = e.entityType,
                entityId = e.entityId,
                actorUid = e.actorUid,
                summary = e.summary,
                createdEpochMs = e.createdEpochMs,
                prevHash = e.prevHash,
                entryHash = e.entryHash
            )
        }
        return AuditHashChain.verifyChain(entries)
    }

    fun observeStockMovements(businessId: String): Flow<List<StockMovement>> {
        val path = "businesses/$businessId/stock_movements"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("stock_movements")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(StockMovement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeStockTransfers(businessId: String): Flow<List<StockTransferRequest>> {
        val path = "businesses/$businessId/stock_transfers"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("stock_transfers")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) { snap ->
                    val list = snap.toObjects(StockTransferRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.requestedEpochMs.takeIf { ts -> ts > 0L } ?: (it.createdAt?.seconds?.times(1000L) ?: 0L) }
                    scheduleStockTransferCacheSync(businessId, list)
                    list
                }
        }
    }

    fun observeCachedStockTransfers(businessId: String): Flow<List<CachedStockTransferEntity>> =
        localDb?.stockTransferCacheDao()?.observeTransfers(businessId) ?: flow { emit(emptyList()) }

    fun observeCustomers(businessId: String): Flow<List<Customer>> {
        val path = "businesses/$businessId/customers"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("customers")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) { snap ->
                    val list = snap.toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    runCatching {
                        localDb?.customerCacheDao()?.upsertAll(
                            list.map { c ->
                                val norm = c.normalizedPhone.ifBlank { PhoneNormalizer.toE164Tz(c.phone).orEmpty() }
                                CachedCustomerEntity(
                                    id = c.id,
                                    businessId = c.businessId,
                                    name = c.name,
                                    phone = c.phone,
                                    normalizedPhone = norm,
                                    secondaryPhone = c.secondaryPhone,
                                    category = c.category,
                                    customerType = c.customerType,
                                    priceTier = c.priceTier,
                                    creditEligible = c.creditEligible,
                                    creditLimitMinor = c.creditLimitMinor,
                                    outstandingBalanceMinor = c.outstandingBalanceMinor,
                                    loyaltyPoints = c.loyaltyPoints,
                                    totalPaymentsMinor = c.totalPaymentsMinor,
                                    lastPaymentEpochMs = c.lastPaymentEpochMs,
                                    lastPurchaseEpochMs = c.lastPurchaseEpochMs,
                                    preferredContactMethod = c.preferredContactMethod,
                                    status = c.status,
                                    recoveryStage = c.recoveryStage
                                )
                            }
                        )
                    }.onFailure { error ->
                        android.util.Log.w("PosRepository", "Customer cache upsert skipped: ${error.message}")
                    }
                    list
                }
        }
    }

    fun observeCachedCustomers(businessId: String): Flow<List<CachedCustomerEntity>> =
        localDb?.customerCacheDao()?.observeCustomers(businessId) ?: flow { emit(emptyList()) }

    fun observeSuppliers(businessId: String): Flow<List<Supplier>> {
        val path = "businesses/$businessId/suppliers"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("suppliers")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(Supplier::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observePurchases(businessId: String): Flow<List<PurchaseOrder>> {
        val path = "businesses/$businessId/purchases"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("purchases")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(PurchaseOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeSales(businessId: String): Flow<List<Sale>> {
        val path = "businesses/$businessId/sales"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("sales")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(Sale::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observePayments(businessId: String): Flow<List<PaymentRecord>> {
        val path = "businesses/$businessId/payments"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("payments")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeRefunds(businessId: String): Flow<List<RefundRecord>> {
        val path = "businesses/$businessId/refunds"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("refunds")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(RefundRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeExpenses(businessId: String): Flow<List<Expense>> {
        val path = "businesses/$businessId/expenses"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("expenses")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(Expense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeCashSessions(businessId: String): Flow<List<CashSession>> {
        val path = "businesses/$businessId/cash_sessions"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("cash_sessions")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(CashSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeAuditLogs(businessId: String): Flow<List<AuditLog>> {
        val path = "businesses/$businessId/audit_logs"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("audit_logs")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeLedgerAccounts(businessId: String): Flow<List<LedgerAccount>> {
        val path = "businesses/$businessId/accounts"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("accounts")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(LedgerAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeJournalEntries(businessId: String): Flow<List<JournalEntry>> {
        val path = "businesses/$businessId/journal_entries"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("journal_entries")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(JournalEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeDiningTables(businessId: String): Flow<List<DiningTable>> {
        val path = "businesses/$businessId/tables"
        return safeCollectionFlow(path) { uid ->
            db.collection("businesses").document(businessId).collection("tables")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }) {
                    it.toObjects(DiningTable::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    // -------------------------------------------------------------------------
    // Business, Branch & Settings Mutations
    // -------------------------------------------------------------------------
    suspend fun updateBusinessSettings(business: Business): Result<Unit> {
        return try {
            val userId = requireUserId()
            val ref = db.collection("businesses").document(business.id)
            val existing = if (business.logoBase64.isNotBlank() || business.signatureBase64.isNotBlank()) {
                ref.get().await()
            } else null
            val logoResult = if (business.logoBase64.isBlank()) {
                ResolvedBusinessImage(url = business.logoUrl, inlineBase64 = "")
            } else {
                resolveBusinessImage(
                    businessId = business.id,
                    userId = userId,
                    imageName = "logo",
                    base64 = business.logoBase64,
                    requestedUrl = business.logoUrl,
                    savedBase64 = existing?.getString("logoBase64").orEmpty(),
                    savedUrl = existing?.getString("logoUrl").orEmpty()
                )
            }
            val signatureResult = if (business.signatureBase64.isBlank()) {
                ResolvedBusinessImage(url = business.signatureUrl, inlineBase64 = "")
            } else {
                resolveBusinessImage(
                    businessId = business.id,
                    userId = userId,
                    imageName = "signature",
                    base64 = business.signatureBase64,
                    requestedUrl = business.signatureUrl,
                    savedBase64 = existing?.getString("signatureBase64").orEmpty(),
                    savedUrl = existing?.getString("signatureUrl").orEmpty()
                )
            }
            ref.update(
                mapOf(
                    "name" to business.name.trim().ifBlank { "My Business" }.take(120),
                    "businessType" to business.businessType.trim().ifBlank { "Retail" }.take(60),
                    "businessCategory" to business.businessCategory.trim().take(80),
                    "initialSetupComplete" to business.initialSetupComplete,
                    "enableItemModule" to business.enableItemModule,
                    "enableStockMaintenance" to business.enableStockMaintenance,
                    "enableManufacturingBom" to business.enableManufacturingBom,
                    "industryProfiles" to business.industryProfiles.take(24),
                    "country" to business.country.trim().ifBlank { "Tanzania" }.take(80),
                    "currency" to business.currency.trim().ifBlank { "TZS" }.take(10),
                    "baseCurrency" to business.baseCurrency.ifBlank { business.currency }.ifBlank { "TZS" }.take(10),
                    "fxRatesSummary" to business.fxRatesSummary.take(200),
                    "fiscalPeriodLabel" to business.fiscalPeriodLabel.take(40),
                    "timezone" to business.timezone.trim().ifBlank { java.util.TimeZone.getDefault().id }.take(80),
                    "dateFormat" to (business.dateFormat.takeIf { it in setOf("DD/MM/YYYY", "MM/DD/YYYY", "YYYY-MM-DD") } ?: "DD/MM/YYYY"),
                    "timeFormat" to (business.timeFormat.takeIf { it in setOf("12H", "24H") } ?: "24H"),
                    "quantityDecimalPlaces" to business.quantityDecimalPlaces.coerceIn(0L, 4L),
                    "decimalSeparator" to (business.decimalSeparator.takeIf { it in setOf(".", ",") } ?: "."),
                    "groupingSeparator" to (business.groupingSeparator.takeIf { it in setOf(".", ",", " ", "'") } ?: ","),
                    "taxRateBps" to business.taxRateBps.coerceIn(0L, 5000L),
                    "tinNumber" to business.tinNumber.take(60),
                    "vatNumber" to business.vatNumber.take(60),
                    "address" to business.address.take(240),
                    "latitude" to business.latitude,
                    "longitude" to business.longitude,
                    "pincode" to business.pincode.take(40),
                    "phone" to business.phone.take(40),
                    "secondaryPhone" to business.secondaryPhone.take(40),
                    "email" to business.email.take(160),
                    "description" to business.description.take(500),
                    "logoBase64" to logoResult.inlineBase64.take(1_000_000),
                    "logoUrl" to logoResult.url.take(2048),
                    "signatureBase64" to signatureResult.inlineBase64.take(1_000_000),
                    "signatureUrl" to signatureResult.url.take(2048),
                    "showSignatureOnInvoice" to business.showSignatureOnInvoice,
                    "showBusinessTypeOnInvoice" to business.showBusinessTypeOnInvoice,
                    "showBusinessCategoryOnInvoice" to business.showBusinessCategoryOnInvoice,
                    "receiptHeaderNote" to business.receiptHeaderNote.take(180),
                    "receiptFooter" to business.receiptFooter.take(240),
                    "showLogoOnReceipt" to business.showLogoOnReceipt,
                    "showQrOnReceipt" to business.showQrOnReceipt,
                    "showLogoOnQr" to business.showLogoOnQr,
                    "receiptQrSize" to business.receiptQrSize.ifBlank { "COMPACT" }.take(24),
                    "printerWidthMm" to (if (business.printerWidthMm == 58L) 58L else 80L),
                    "invoiceTemplateStyle" to business.invoiceTemplateStyle.ifBlank { "MODERN_ACCENT" }.take(40),
                    "invoiceAccentColorHex" to business.invoiceAccentColorHex.ifBlank { "#1D4ED8" }.take(16),
                    "invoiceBankDetails" to business.invoiceBankDetails.take(240),
                    "invoiceTermsAndConditions" to business.invoiceTermsAndConditions.take(500),
                    "invoiceSignatureLabel" to business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" }.take(100),
                    "invoiceShowTaxTable" to business.invoiceShowTaxTable,
                    "invoiceShowAmountInWords" to business.invoiceShowAmountInWords,
                    "invoiceShowPartyBalance" to business.invoiceShowPartyBalance,
                    "enableRestaurantModule" to business.enableRestaurantModule,
                    "enablePharmacyModule" to business.enablePharmacyModule,
                    "taxInclusivePricing" to business.taxInclusivePricing,
                    "allowNegativeStock" to business.allowNegativeStock,
                    "profitAlertMaxDiscountPct" to business.profitAlertMaxDiscountPct.coerceIn(1L, 95L),
                    "profitAlertMinMarginPct" to business.profitAlertMinMarginPct.coerceIn(0L, 90L),
                    "profitAlertCashVarianceMinor" to business.profitAlertCashVarianceMinor.coerceAtLeast(0L),
                    "expenseCategories" to business.expenseCategories.distinct().take(40),
                    "syncShareCode" to business.syncShareCode.take(32),
                    "roundOffStepMinor" to business.roundOffStepMinor.coerceIn(0L, 1000L),
                    "requireMobileMoneyRef" to business.requireMobileMoneyRef,
                    "parkedBillStaleHours" to business.parkedBillStaleHours.coerceIn(1L, 72L),
                    "reserveStockForParkedBills" to business.reserveStockForParkedBills,
                    "cashierMaxDiscountPct" to business.cashierMaxDiscountPct.coerceIn(0L, 100L),
                    "managerMaxDiscountPct" to business.managerMaxDiscountPct.coerceIn(0L, 100L),
                    "offlineConflictPolicy" to (business.offlineConflictPolicy.takeIf { it in setOf("RECONCILE", "ACCEPT_NEGATIVE") } ?: "RECONCILE"),
                    "lipaNumber" to business.lipaNumber.trim().take(40),
                    "lipaNetwork" to (business.lipaNetwork.trim().uppercase().takeIf { it in setOf("MPESA", "AIRTEL_MONEY", "MIXX_BY_YAS", "HALOPESA") } ?: "MPESA"),
                    "lipaAccountName" to business.lipaAccountName.trim().take(100),
                    "paybillNumber" to business.paybillNumber.trim().take(40),
                    "paybillAccount" to business.paybillAccount.trim().take(60),
                    "mobileMoneyFloatTargetMinor" to business.mobileMoneyFloatTargetMinor.coerceAtLeast(0L),
                    "debtReminderLockScreenMasked" to business.debtReminderLockScreenMasked,
                    "debtReminderQuietStartHour" to business.debtReminderQuietStartHour.coerceIn(0, 23),
                    "debtReminderQuietEndHour" to business.debtReminderQuietEndHour.coerceIn(0, 23),
                    "debtOverdueGraceDays" to business.debtOverdueGraceDays.coerceIn(0L, 90L),
                    "defaultCreditTermsDays" to business.defaultCreditTermsDays.coerceIn(1L, 365L),
                    "debtReminderTemplateEn" to business.debtReminderTemplateEn.take(500),
                    "debtReminderTemplateSw" to business.debtReminderTemplateSw.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
            Result.failure(e)
        }
    }

    suspend fun updateBusinessProfile(business: Business): Result<Unit> {
        return try {
            val userId = requireUserId()
            val ref = db.collection("businesses").document(business.id)
            val existing = if (business.logoBase64.isNotBlank() || business.signatureBase64.isNotBlank()) {
                ref.get().await()
            } else null
            val logoResult = if (business.logoBase64.isBlank()) {
                ResolvedBusinessImage(url = business.logoUrl, inlineBase64 = "")
            } else {
                resolveBusinessImage(
                    businessId = business.id,
                    userId = userId,
                    imageName = "logo",
                    base64 = business.logoBase64,
                    requestedUrl = business.logoUrl,
                    savedBase64 = existing?.getString("logoBase64").orEmpty(),
                    savedUrl = existing?.getString("logoUrl").orEmpty()
                )
            }
            val signatureResult = if (business.signatureBase64.isBlank()) {
                ResolvedBusinessImage(url = business.signatureUrl, inlineBase64 = "")
            } else {
                resolveBusinessImage(
                    businessId = business.id,
                    userId = userId,
                    imageName = "signature",
                    base64 = business.signatureBase64,
                    requestedUrl = business.signatureUrl,
                    savedBase64 = existing?.getString("signatureBase64").orEmpty(),
                    savedUrl = existing?.getString("signatureUrl").orEmpty()
                )
            }

            ref.update(
                mapOf(
                    "name" to business.name.trim().ifBlank { "My Business" }.take(120),
                    "businessType" to business.businessType.trim().ifBlank { "Retail" }.take(60),
                    "businessCategory" to business.businessCategory.trim().take(80),
                    "industryProfiles" to business.industryProfiles.distinct().take(24),
                    "tinNumber" to business.tinNumber.trim().take(60),
                    "vatNumber" to business.vatNumber.trim().take(60),
                    "address" to business.address.trim().take(240),
                    "latitude" to business.latitude,
                    "longitude" to business.longitude,
                    "pincode" to business.pincode.trim().take(40),
                    "phone" to business.phone.trim().take(40),
                    "secondaryPhone" to business.secondaryPhone.trim().take(40),
                    "email" to business.email.trim().take(160),
                    "description" to business.description.trim().take(500),
                    "logoBase64" to logoResult.inlineBase64.trim().take(1_000_000),
                    "logoUrl" to logoResult.url.trim().take(2048),
                    "signatureBase64" to signatureResult.inlineBase64.trim().take(1_000_000),
                    "signatureUrl" to signatureResult.url.trim().take(2048),
                    "showSignatureOnInvoice" to business.showSignatureOnInvoice,
                    "showBusinessTypeOnInvoice" to business.showBusinessTypeOnInvoice,
                    "showBusinessCategoryOnInvoice" to business.showBusinessCategoryOnInvoice,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
            Result.failure(e)
        }
    }

    suspend fun uploadUserProfilePhoto(bytes: ByteArray): Result<String> {
        return try {
            val uid = requireUserId()
            require(bytes.isNotEmpty() && bytes.size <= 786_432) { "Profile photo must be smaller than 768 KB." }
            val isPng = bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            val isJpeg = bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
            require(isPng || isJpeg) { "Only PNG and JPEG profile photos are supported." }

            val profileRef = db.collection("users").document(uid)
            val previousPath = profileRef.get().await().getString("photoPath").orEmpty()
            val extension = if (isPng) "png" else "jpg"
            val photoPath = "users/$uid/profile/avatar-${UUID.randomUUID()}.$extension"

            val ctx = storageContext()
                ?: throw IllegalStateException("Profile photo storage is unavailable on this device.")
            val localFile = File(ctx.filesDir, photoPath).also { target ->
                target.parentFile?.mkdirs()
                target.writeBytes(bytes)
            }

            try {
                profileRef.update(
                    mapOf(
                        "photoPath" to photoPath,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (error: Exception) {
                localFile.delete()
                throw error
            }

            deleteManagedUserProfilePhoto(uid, previousPath)
            Result.success(photoPath)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun removeUserProfilePhoto(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val profileRef = db.collection("users").document(uid)
            val previousPath = profileRef.get().await().getString("photoPath").orEmpty()
            if (previousPath.isNotBlank()) {
                profileRef.update(
                    mapOf(
                        "photoPath" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                deleteManagedUserProfilePhoto(uid, previousPath)
            }
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun deleteManagedUserProfilePhoto(uid: String, photoPath: String) {
        val prefix = "users/$uid/profile/"
        val fileName = photoPath.removePrefix(prefix)
        val isManagedPhoto = photoPath.startsWith(prefix) &&
            fileName.matches(Regex("""avatar-[A-Za-z0-9_-]{1,80}\.(jpg|png)"""))
        if (!isManagedPhoto) return

        storageContext()?.let { ctx ->
            runCatching { File(ctx.filesDir, photoPath).delete() }
        }
    }

    private fun resolveBusinessImage(
        businessId: String,
        @Suppress("UNUSED_PARAMETER") userId: String,
        @Suppress("UNUSED_PARAMETER") imageName: String,
        base64: String,
        requestedUrl: String,
        savedBase64: String,
        savedUrl: String
    ): ResolvedBusinessImage {
        val encoded = base64.trim()
        val url = requestedUrl.trim()
        if (encoded.isBlank()) return ResolvedBusinessImage(url = url, inlineBase64 = "")
        if (encoded.startsWith("https://firebasestorage.googleapis.com/")) {
            return ResolvedBusinessImage(url = encoded, inlineBase64 = "")
        }
        if (encoded == savedBase64 && (savedUrl.isNotBlank() || url.isNotBlank())) {
            return ResolvedBusinessImage(url = savedUrl.ifBlank { url }, inlineBase64 = "")
        }
        if (encoded == savedBase64 && savedBase64.isNotBlank()) {
            return ResolvedBusinessImage(
                url = "",
                inlineBase64 = compactBase64ForFirestore(encoded, rawBytes = null)
            )
        }

        require(encoded.length <= 1_000_000) { "Image exceeds the upload limit" }
        require(businessId.matches(Regex("^[a-zA-Z0-9_-]{1,128}$"))) {
            "Invalid business ID for image upload"
        }
        val bytes = java.util.Base64.getDecoder().decode(encoded)
        require(bytes.isNotEmpty() && bytes.size <= 786_432) { "Image is empty or exceeds the upload limit" }
        val isPng = bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isJpeg = bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        require(isPng || isJpeg) { "Only PNG and JPEG images are supported" }

        return ResolvedBusinessImage(
            url = url.ifBlank { savedUrl },
            inlineBase64 = compactBase64ForFirestore(encoded, bytes)
        )
    }

    private fun compactBase64ForFirestore(encoded: String, rawBytes: ByteArray?): String {
        val maxInlineChars = 280_000
        if (encoded.length <= maxInlineChars) return encoded
        val decodedBytes = rawBytes ?: runCatching {
            java.util.Base64.getDecoder().decode(encoded)
        }.getOrNull() ?: return encoded.take(maxInlineChars)

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size, boundsOpts)
        var sampleSize = 1
        val maxTargetDim = 384
        while ((boundsOpts.outWidth / sampleSize) > maxTargetDim * 2 ||
            (boundsOpts.outHeight / sampleSize) > maxTargetDim * 2
        ) {
            sampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeByteArray(
            decodedBytes,
            0,
            decodedBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: return encoded.take(maxInlineChars)
        return try {
            for (maxDim in listOf(384, 288, 224)) {
                val longest = maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
                val scale = (maxDim.toFloat() / longest.toFloat()).coerceAtMost(1f)
                val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
                val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = if (targetW == bitmap.width && targetH == bitmap.height) {
                    bitmap
                } else {
                    Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                }
                val canvasBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(canvasBitmap)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(scaled, 0f, 0f, null)
                    for (quality in listOf(82, 68, 52, 38)) {
                        val out = ByteArrayOutputStream()
                        canvasBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        val candidate = java.util.Base64.getEncoder().encodeToString(out.toByteArray())
                        if (candidate.length <= maxInlineChars) {
                            return candidate
                        }
                    }
                } finally {
                    if (scaled !== bitmap) scaled.recycle()
                    canvasBitmap.recycle()
                }
            }
            encoded.take(maxInlineChars)
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun addExpenseCategory(business: Business, categoryName: String): Result<List<String>> {
        val clean = categoryName.trim().replace(Regex("\\s+"), " ").take(60)
        if (clean.length < 2) {
            return Result.failure(IllegalArgumentException("Category name must contain at least 2 characters."))
        }
        return try {
            requireUserId()
            val updated = (business.expenseCategories.ifEmpty { BusinessDefaults.DEFAULT_EXPENSE_CATEGORIES } + clean)
                .distinctBy { it.lowercase() }
                .take(40)
            db.collection("businesses").document(business.id)
                .update(
                    mapOf(
                        "expenseCategories" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
            Result.failure(e)
        }
    }

    suspend fun ensureWorkspaceSyncCode(business: Business): Result<String> {
        return try {
            requireUserId()
            val charset = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val randomSuffix = (1..6).map { charset.random() }.joinToString("")
            val nextCode = "UPOS$randomSuffix"
            db.collection("businesses").document(business.id)
                .update(
                    mapOf(
                        "syncShareCode" to nextCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(nextCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
            Result.failure(e)
        }
    }

    suspend fun joinWorkspaceBySyncCode(code: String): Result<String> {
        val clean = code.trim().uppercase().filter { it.isLetterOrDigit() }
        if (clean.length < 6) {
            return Result.failure(IllegalArgumentException("Enter a valid Sync ID (at least 6 characters)."))
        }
        return try {
            val uid = requireUserId()
            val businesses = if (platformAdminAllowed) {
                try {
                    db.collection("businesses").get().await().documents
                } catch (error: Exception) {
                    if (error is CancellationException || !error.isFirestorePermissionDenied()) throw error
                    _crossTenantRulesPending.value = true
                    accessibleBusinessDocuments(uid)
                }
            } else {
                accessibleBusinessDocuments(uid)
            }
            val matching = businesses.mapNotNull {
                it.toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.firstOrNull { it.syncShareCode.equals(clean, ignoreCase = true) }
            if (matching != null) {
                updateUserWorkspaceSelection(matching.id, "", "en")
                Result.success(matching.id)
            } else {
                Result.failure(
                    IllegalStateException(
                        "Sync ID '$clean' is not linked to your account yet. Ask the workspace owner to invite your email under Staff & RBAC Permissions."
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "businesses")
            Result.failure(e)
        }
    }

    suspend fun createBranch(
        business: Business,
        name: String,
        code: String,
        address: String,
        phone: String,
        managerName: String,
        latitude: Double? = null,
        longitude: Double? = null,
        locationAccuracyMeters: Double? = null
    ): Result<String> {
        return try {
            val uid = requireUserId()
            validateLocationCoordinates(latitude, longitude, locationAccuracyMeters)
            require(business.id.isNotBlank()) { "Business context is required." }
            require(name.trim().length in 2..100) { "Branch name must contain 2-100 characters." }
            require(code.trim().length in 2..20) { "Branch code must contain 2-20 characters." }
            val branchId = newDocId("br")
            val whId = newDocId("wh")
            val bizRef = db.collection("businesses").document(business.id)
            val branchesRef = bizRef.collection("branches")
            val warehousesRef = bizRef.collection("warehouses")
            val branchRef = branchesRef.document(branchId)
            val warehouseRef = warehousesRef.document(whId)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))

            db.runTransaction { tx ->
                // A newly created branch has no warehouses yet; preserve defaults in other branches.
                tx.set(
                    branchRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "name" to name.trim().take(100),
                        "code" to code.trim().take(20),
                        "address" to address.trim().take(240),
                        "phone" to phone.trim().take(40),
                        "managerName" to managerName.trim().take(100),
                        "isMain" to false,
                        "isActive" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    warehouseRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "name" to "${name.trim().take(80)} Warehouse",
                        "location" to address.trim().take(200).ifBlank { code.trim().take(20) },
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "locationAccuracyMeters" to locationAccuracyMeters,
                        "isDefault" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    auditMap(
                        business = business,
                        actorUid = uid,
                        actorName = auth.currentUser?.displayName ?: "Owner",
                        actorRole = PosRole.BUSINESS_OWNER.name,
                        action = "CREATE_BRANCH",
                        entityType = "BRANCH",
                        entityId = branchId,
                        details = "Created branch ${name.trim()} (${code.trim()}) and its default warehouse",
                        branchId = branchId
                    )
                )
                branchId
            }.await().let { createdBranchId -> Result.success(createdBranchId) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/branches")
            Result.failure(e)
        }
    }

    suspend fun updateBranch(
        business: Business,
        branchId: String,
        name: String,
        code: String,
        address: String,
        phone: String,
        managerName: String,
        latitude: Double? = null,
        longitude: Double? = null,
        locationAccuracyMeters: Double? = null,
        actorName: String = auth.currentUser?.displayName ?: "Owner",
        actorRole: String = PosRole.BUSINESS_OWNER.name
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            validateLocationCoordinates(latitude, longitude, locationAccuracyMeters)
            require(business.id.isNotBlank() && branchId.isNotBlank()) { "Business and branch are required." }
            require(name.trim().length in 2..100) { "Branch name must contain 2-100 characters." }
            require(code.trim().length in 2..20) { "Branch code must contain 2-20 characters." }
            val bizRef = db.collection("businesses").document(business.id)
            val branchRef = bizRef.collection("branches").document(branchId)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))

            db.runTransaction { tx ->
                val branch = tx.get(branchRef)
                require(branch.exists() && branch.getString("businessId") == business.id) {
                    "Branch does not belong to this business."
                }
                tx.update(
                    branchRef,
                    mapOf(
                        "name" to name.trim().take(100),
                        "code" to code.trim().take(20),
                        "address" to address.trim().take(240),
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "locationAccuracyMeters" to locationAccuracyMeters,
                        "phone" to phone.trim().take(40),
                        "managerName" to managerName.trim().take(100),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, actorName, actorRole, "UPDATE_BRANCH", "BRANCH", branchId,
                        "Updated branch ${name.trim()} (${code.trim()})", branchId
                    )
                )
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/branches/$branchId")
            Result.failure(e)
        }
    }

    suspend fun saveIntegrationConnection(
        business: Business,
        connection: IntegrationConnection,
        actorName: String = auth.currentUser?.displayName ?: "Unknown",
        actorRole: String = PosRole.BUSINESS_OWNER.name
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(connection.businessId == business.id) { "Integration belongs to a different business." }
            val validated = connection.validate().getOrThrow()
            val bizRef = db.collection("businesses").document(business.id)
            val connectionsRef = bizRef.collection("integration_connections")
            val connectionRef = connectionsRef.document(validated.id)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))

            db.runTransaction { tx ->
                val existing = tx.get(connectionRef)
                val previousCredentialReference = existing.getString("credentialReference").orEmpty()
                val configurationChanged = existing.exists() && (
                    previousCredentialReference != validated.credentialReference ||
                        existing.getString("providerCode") != validated.providerCode ||
                        existing.getBoolean("isActive") != validated.isActive
                    )
                val status = when {
                    !validated.isActive -> IntegrationStatus.DISABLED
                    !existing.exists() && validated.credentialReference.isBlank() -> IntegrationStatus.NEEDS_CONFIGURATION
                    !existing.exists() -> IntegrationStatus.UNVERIFIED
                    configurationChanged && validated.credentialReference.isBlank() -> IntegrationStatus.NEEDS_CONFIGURATION
                    configurationChanged -> IntegrationStatus.UNVERIFIED
                    else -> runCatching {
                        IntegrationStatus.valueOf(existing.getString("status") ?: IntegrationStatus.NEEDS_CONFIGURATION.name)
                    }.getOrDefault(IntegrationStatus.NEEDS_CONFIGURATION)
                }
                tx.set(
                    connectionRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "providerCode" to validated.providerCode,
                        "credentialReference" to validated.credentialReference,
                        "status" to status.name,
                        "lastVerifiedAtEpochMs" to if (configurationChanged) null else existing.getLong("lastVerifiedAtEpochMs"),
                        "verificationReference" to if (configurationChanged) null else existing.getString("verificationReference"),
                        "isActive" to validated.isActive,
                        "createdAt" to (existing.get("createdAt") ?: FieldValue.serverTimestamp()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, actorName, actorRole,
                        "SAVE_INTEGRATION", "INTEGRATION", validated.id,
                        "Saved integration configuration ${validated.providerCode}; credentials remain in the external vault",
                        ""
                    )
                )
                validated.id
            }.await().let { Result.success(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/integration_connections")
            Result.failure(e)
        }
    }

    suspend fun deleteIntegrationConnection(
        business: Business,
        connectionId: String,
        actorName: String = auth.currentUser?.displayName ?: "Unknown",
        actorRole: String = PosRole.BUSINESS_OWNER.name
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val connectionsRef = bizRef.collection("integration_connections")
            val connectionRef = connectionsRef.document(connectionId)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))
            db.runTransaction { tx ->
                val connection = tx.get(connectionRef)
                require(connection.exists() && connection.getString("businessId") == business.id) {
                    "Integration does not belong to this business."
                }
                tx.delete(connectionRef)
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, actorName, actorRole,
                        "DELETE_INTEGRATION", "INTEGRATION", connectionId,
                        "Deleted integration ${connection.getString("providerCode").orEmpty()}",
                        ""
                    )
                )
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/${business.id}/integration_connections/$connectionId")
            Result.failure(e)
        }
    }

    suspend fun saveInvoiceTemplate(
        business: Business,
        template: InvoiceTemplateDefinition,
        actorName: String = auth.currentUser?.displayName ?: "Unknown",
        actorRole: String = PosRole.BUSINESS_OWNER.name
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(template.businessId == business.id) { "Template belongs to a different business." }
            val validated = template.validate().getOrThrow()
            val bizRef = db.collection("businesses").document(business.id)
            val templatesRef = bizRef.collection("invoice_templates")
            val templateRef = templatesRef.document(validated.id)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))

            val allMemberTemplates = templatesRef
                .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
                .documents
            val currentDefaultRefs = if (validated.isDefault) {
                allMemberTemplates
                    .filter { it.getBoolean("isDefault") == true && it.id != validated.id }
                    .map { it.reference }
            } else {
                emptyList()
            }
            val activeTemplateRefs = if (!validated.isDefault) {
                allMemberTemplates
                    .filter { it.getBoolean("isActive") == true && it.id != validated.id }
                    .map { it.reference }
            } else {
                emptyList()
            }

            db.runTransaction { tx ->
                val existing = tx.get(templateRef)
                val currentDefaults = currentDefaultRefs.map { tx.get(it) }
                val activeAlternatives = if (!validated.isDefault && existing.getBoolean("isDefault") == true) {
                    activeTemplateRefs.map { tx.get(it) }.filter { it.exists() && it.getBoolean("isActive") == true }
                } else {
                    emptyList()
                }
                if (validated.isDefault) {
                    currentDefaults
                        .filter { it.exists() && it.getBoolean("isDefault") == true }
                        .forEach {
                            tx.update(
                                it.reference,
                                mapOf("isDefault" to false, "updatedAt" to FieldValue.serverTimestamp())
                            )
                        }
                } else if (existing.getBoolean("isDefault") == true) {
                    require(activeAlternatives.isNotEmpty()) {
                        "The only default invoice template cannot be unset. Create another active template first."
                    }
                    tx.update(
                        activeAlternatives.first().reference,
                        mapOf("isDefault" to true, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                tx.set(
                    templateRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "name" to validated.name.trim(),
                        "paperWidthMm" to validated.paperWidthMm,
                        "showLogo" to validated.showLogo,
                        "showTaxBreakdown" to validated.showTaxBreakdown,
                        "showQrVerification" to validated.showQrVerification,
                        "footerText" to validated.footerText.trim(),
                        "isDefault" to validated.isDefault,
                        "isActive" to validated.isActive,
                        "createdAt" to (existing.get("createdAt") ?: FieldValue.serverTimestamp()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, actorName, actorRole,
                        "SAVE_INVOICE_TEMPLATE", "INVOICE_TEMPLATE", validated.id,
                        "Saved invoice template ${validated.name}",
                        ""
                    )
                )
                validated.id
            }.await().let { Result.success(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/invoice_templates")
            Result.failure(e)
        }
    }

    suspend fun deleteInvoiceTemplate(
        business: Business,
        templateId: String,
        actorName: String = auth.currentUser?.displayName ?: "Unknown",
        actorRole: String = PosRole.BUSINESS_OWNER.name
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val templatesRef = bizRef.collection("invoice_templates")
            val templateRef = templatesRef.document(templateId)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))
            db.runTransaction { tx ->
                val template = tx.get(templateRef)
                require(template.exists() && template.getString("businessId") == business.id) {
                    "Invoice template does not belong to this business."
                }
                require(template.getBoolean("isDefault") != true) {
                    "Choose another default template before deleting this one."
                }
                tx.delete(templateRef)
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, actorName, actorRole,
                        "DELETE_INVOICE_TEMPLATE", "INVOICE_TEMPLATE", templateId,
                        "Deleted invoice template ${template.getString("name").orEmpty()}",
                        ""
                    )
                )
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/${business.id}/invoice_templates/$templateId")
            Result.failure(e)
        }
    }

    suspend fun createWarehouse(
        business: Business,
        branchId: String,
        name: String,
        location: String,
        makeDefault: Boolean = false,
        latitude: Double? = null,
        longitude: Double? = null,
        locationAccuracyMeters: Double? = null,
        actorName: String = auth.currentUser?.displayName ?: "Owner",
        actorRole: String = PosRole.BUSINESS_OWNER.name
    ): Result<String> {
        return try {
            val uid = requireUserId()
            validateLocationCoordinates(latitude, longitude, locationAccuracyMeters)
            require(business.id.isNotBlank() && branchId.isNotBlank()) { "Business and branch are required." }
            require(name.trim().length in 2..100) { "Warehouse name must contain 2-100 characters." }
            val bizRef = db.collection("businesses").document(business.id)
            val branchRef = bizRef.collection("branches").document(branchId)
            val warehousesRef = bizRef.collection("warehouses")
            val warehouseId = newDocId("wh")
            val warehouseRef = warehousesRef.document(warehouseId)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))

            val existingDefaultWarehouseRefs = if (makeDefault) {
                warehousesRef.resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
                    .documents
                    .filter { it.getString("branchId") == branchId && it.getBoolean("isDefault") == true }
                    .map { it.reference }
            } else {
                emptyList()
            }

            db.runTransaction { tx ->
                val branch = tx.get(branchRef)
                val existingDefaults = existingDefaultWarehouseRefs.map { tx.get(it) }
                require(
                    branch.exists() &&
                        branch.getString("businessId") == business.id &&
                        branch.getBoolean("isActive") != false
                ) {
                    "Destination branch is unavailable or does not belong to this business."
                }
                if (makeDefault) {
                    existingDefaults
                        .filter { it.exists() && it.getBoolean("isDefault") == true }
                        .forEach { tx.update(it.reference, "isDefault", false) }
                }
                tx.set(
                    warehouseRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "name" to name.trim().take(100),
                        "location" to location.trim().take(200),
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "locationAccuracyMeters" to locationAccuracyMeters,
                        "isDefault" to makeDefault,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, actorName, actorRole, "CREATE_WAREHOUSE", "WAREHOUSE",
                        warehouseId, "Created warehouse ${name.trim()} in branch $branchId",
                        branchId
                    )
                )
                warehouseId
            }.await().let { Result.success(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/warehouses")
            Result.failure(e)
        }
    }

    suspend fun updateWarehouse(
        business: Business,
        warehouseId: String,
        branchId: String,
        name: String,
        location: String,
        makeDefault: Boolean,
        latitude: Double? = null,
        longitude: Double? = null,
        locationAccuracyMeters: Double? = null,
        actorName: String = auth.currentUser?.displayName ?: "Owner",
        actorRole: String = PosRole.BUSINESS_OWNER.name
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            validateLocationCoordinates(latitude, longitude, locationAccuracyMeters)
            require(warehouseId.isNotBlank() && branchId.isNotBlank()) { "Warehouse and branch are required." }
            require(name.trim().length in 2..100) { "Warehouse name must contain 2-100 characters." }
            val bizRef = db.collection("businesses").document(business.id)
            val warehouseRef = bizRef.collection("warehouses").document(warehouseId)
            val branchRef = bizRef.collection("branches").document(branchId)
            val warehousesRef = bizRef.collection("warehouses")
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))

            val peerWarehouseRefs = warehousesRef.resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
                .documents
                .filter { it.getString("branchId") == branchId && it.id != warehouseId }
                .map { it.reference }

            db.runTransaction { tx ->
                val warehouse = tx.get(warehouseRef)
                val branch = tx.get(branchRef)
                val peerWarehouses = peerWarehouseRefs.map { tx.get(it) }
                require(warehouse.exists() && warehouse.getString("businessId") == business.id) {
                    "Warehouse does not belong to this business."
                }
                require(
                    branch.exists() &&
                        branch.getString("businessId") == business.id &&
                        branch.getBoolean("isActive") != false
                ) {
                    "Branch is unavailable or does not belong to this business."
                }
                require(warehouse.getString("branchId") == branchId) {
                    "Warehouse reassignment is not supported. Create a destination warehouse and use a stock transfer."
                }
                if (warehouse.getBoolean("isDefault") == true && !makeDefault) {
                    val replacementWarehouses = peerWarehouses.filter { it.exists() }
                    require(replacementWarehouses.isNotEmpty()) {
                        "The only default warehouse cannot be unset. Create another warehouse first."
                    }
                    tx.update(replacementWarehouses.first().reference, "isDefault", true)
                }
                if (makeDefault) {
                    peerWarehouses
                        .filter { it.exists() && it.getBoolean("isDefault") == true }
                        .forEach { tx.update(it.reference, "isDefault", false) }
                }
                tx.update(
                    warehouseRef,
                    mapOf(
                        "branchId" to branchId,
                        "name" to name.trim().take(100),
                        "location" to location.trim().take(200),
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "locationAccuracyMeters" to locationAccuracyMeters,
                        "isDefault" to makeDefault,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, actorName, actorRole, "UPDATE_WAREHOUSE", "WAREHOUSE",
                        warehouseId, "Updated warehouse ${name.trim()}",
                        branchId
                    )
                )
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/warehouses/$warehouseId")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Products & Inventory (Atomic Stock Movements & Audit Trails)
    // -------------------------------------------------------------------------
    /**
     * Writes a stable, business-scoped service order document. Firestore's Android
     * offline persistence queues this write when the device has no network; the
     * Room copy remains the immediate source for the local production queue.
     */
    suspend fun saveServiceOrder(business: Business, order: ServiceOrder): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(order.businessId == business.id) { "Service order belongs to another business." }
            require(order.id.isNotBlank() && order.id.length <= 128) { "Service order ID is invalid." }
            require(business.ownerId == uid || uid in business.memberUids) { "You are not a member of this business." }
            val orderRef = db.collection("businesses").document(business.id)
                .collection("service_orders").document(order.id)
            orderRef.set(
                mapOf(
                    "id" to order.id,
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "branchId" to order.branchId,
                    "orderNumber" to order.orderNumber,
                    "customerId" to order.customerId,
                    "customerName" to order.customerName,
                    "customerPhone" to order.customerPhone,
                    "serviceProductId" to order.serviceProductId,
                    "serviceName" to order.serviceName,
                    "serviceCategory" to order.serviceCategory,
                    "quantity" to order.quantity,
                    "unit" to order.unit,
                    "paperSize" to order.paperSize,
                    "paperType" to order.paperType,
                    "printSides" to order.printSides,
                    "colourMode" to order.colourMode,
                    "pageCount" to order.pageCount,
                    "copyCount" to order.copyCount,
                    "finishing" to order.finishing,
                    "finishingJson" to JSONArray(order.finishing).toString(),
                    "createdEpochMs" to order.createdEpochMs,
                    "updatedEpochMs" to order.updatedEpochMs,
                    "eventDateIso" to order.eventDateIso,
                    "dueDateIso" to order.dueDateIso,
                    "designNotes" to order.designNotes,
                    "customerInstructions" to order.customerInstructions,
                    "quotedAmountMinor" to order.quotedAmountMinor,
                    "depositAmountMinor" to order.depositAmountMinor,
                    "balanceAmountMinor" to order.balanceAmountMinor,
                    "status" to order.status,
                    "statusNote" to order.statusNote,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/service_orders")
            Result.failure(e)
        }
    }

    suspend fun updateServiceOrderStatus(
        businessId: String,
        orderId: String,
        nextStatus: String,
        note: String,
        updatedEpochMs: Long
    ): Result<Unit> {
        return try {
            requireUserId()
            require(orderId.isNotBlank()) { "Service order ID is required." }
            db.collection("businesses").document(businessId)
                .collection("service_orders").document(orderId)
                .update(
                    mapOf(
                        "status" to nextStatus,
                        "statusNote" to note.trim().take(500),
                        "updatedEpochMs" to updatedEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/$businessId/service_orders")
            Result.failure(e)
        }
    }

    suspend fun saveProduct(
        business: Business,
        product: Product,
        actorName: String,
        actorRole: String,
        isNewProduct: Boolean = product.id.isBlank(),
        awaitRemoteAck: Boolean = true
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val productId = if (product.id.isBlank()) newDocId("prd") else sanitizeId(product.id)
            val prodRef = bizRef.collection("products").document(productId)

            val savedProduct = product.copy(
                id = productId,
                businessId = business.id,
                imageUrl = product.imageUrl.trim().take(120_000),
                imageStoragePath = product.imageStoragePath.trim().take(512),
                imageStatus = product.imageStatus.trim().take(32),
                imageUpdatedEpochMs = product.imageUpdatedEpochMs.coerceAtLeast(0L)
            )

            // Keep offline Room cache updated immediately so product edits & staged previews persist across restarts.
            runCatching {
                localDb?.productCacheDao()?.upsert(savedProduct.toCachedEntity(businessIdOverride = business.id))
            }

            if (isNewProduct) {
                val batch = db.batch()
                batch.set(
                    prodRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to product.branchId,
                        "warehouseId" to product.warehouseId,
                        "itemType" to if (product.isService) "SERVICE" else "PRODUCT",
                        "description" to product.description.take(500),
                        "name" to product.name.take(160),
                        "sku" to product.sku.take(64),
                        "barcode" to product.barcode.take(64),
                        "hsnCode" to product.hsnCode.take(40),
                        "mrpMinor" to product.mrpMinor.coerceAtLeast(0L),
                        "category" to product.category.ifBlank { "General" }.take(80),
                        "brand" to product.brand.take(80),
                        "variantName" to product.variantName.take(80),
                        "size" to product.size.take(40),
                        "color" to product.color.take(40),
                        "weightOrMeasure" to product.weightOrMeasure.take(60),
                        "unit" to product.unit.ifBlank { "Pcs" }.take(30),
                        "purchasePriceMinor" to product.purchasePriceMinor.coerceAtLeast(0L),
                        "sellingPriceMinor" to product.sellingPriceMinor.coerceAtLeast(0L),
                        "wholesalePriceMinor" to product.wholesalePriceMinor.coerceAtLeast(0L),
                        "taxRateBps" to product.taxRateBps.coerceIn(0L, 5000L),
                        "taxCalculationType" to if (product.taxCalculationType == "FIXED_AMOUNT") "FIXED_AMOUNT" else "PERCENTAGE",
                        "fixedTaxMinorPerUnit" to product.fixedTaxMinorPerUnit.coerceAtLeast(0L),
                        "stockQty" to product.stockQty.coerceAtLeast(0L),
                        "minStockLevel" to product.minStockLevel.coerceAtLeast(0L),
                        "damagedQty" to 0L,
                        "expiredQty" to 0L,
                        "batchNumber" to product.batchNumber.take(64),
                        "serialNumber" to product.serialNumber.take(80),
                        "warrantyMonths" to product.warrantyMonths.coerceIn(0L, 240L),
                        "expiryDateIso" to product.expiryDateIso.take(32),
                        "requiresPrescription" to product.requiresPrescription,
                        "manufacturer" to product.manufacturer.take(120),
                        "registrationRef" to product.registrationRef.take(80),
                        "isQuarantined" to product.isQuarantined,
                        "imageUrl" to savedProduct.imageUrl,
                        "imageStoragePath" to savedProduct.imageStoragePath,
                        "imageStatus" to savedProduct.imageStatus,
                        "imageUpdatedEpochMs" to savedProduct.imageUpdatedEpochMs,
                        "isActive" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (product.stockQty > 0L) {
                    batch.set(
                        bizRef.collection("stock_movements").document(newDocId("mov")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to productId,
                            "productName" to product.name.take(160),
                            "branchId" to product.branchId,
                            "warehouseId" to product.warehouseId,
                            "targetBranchId" to "",
                            "type" to "ADJUSTMENT",
                            "quantityDelta" to product.stockQty,
                            "previousQty" to 0L,
                            "newQty" to product.stockQty,
                            "reason" to "Initial opening stock",
                            "referenceId" to productId,
                            "batchNumber" to product.batchNumber.take(64),
                            "performedByUid" to uid,
                            "performedByName" to actorName.take(100),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        if (product.isService) "CREATE_SERVICE" else "CREATE_PRODUCT", if (product.isService) "SERVICE" else "PRODUCT", productId,
                        "Added SKU ${product.sku} (${product.name}) qty=${product.stockQty}",
                        product.branchId
                    )
                )
                val commitTask = batch.commit()
                if (awaitRemoteAck) commitTask.await()
            } else {
                val updateTask = prodRef.update(
                    mapOf(
                        "branchId" to product.branchId,
                        "warehouseId" to product.warehouseId,
                        "itemType" to if (product.isService) "SERVICE" else "PRODUCT",
                        "description" to product.description.take(500),
                        "name" to product.name.take(160),
                        "sku" to product.sku.take(64),
                        "barcode" to product.barcode.take(64),
                        "hsnCode" to product.hsnCode.take(40),
                        "mrpMinor" to product.mrpMinor.coerceAtLeast(0L),
                        "category" to product.category.ifBlank { "General" }.take(80),
                        "brand" to product.brand.take(80),
                        "variantName" to product.variantName.take(80),
                        "size" to product.size.take(40),
                        "color" to product.color.take(40),
                        "weightOrMeasure" to product.weightOrMeasure.take(60),
                        "unit" to product.unit.ifBlank { "Pcs" }.take(30),
                        "purchasePriceMinor" to product.purchasePriceMinor.coerceAtLeast(0L),
                        "sellingPriceMinor" to product.sellingPriceMinor.coerceAtLeast(0L),
                        "wholesalePriceMinor" to product.wholesalePriceMinor.coerceAtLeast(0L),
                        "taxRateBps" to product.taxRateBps.coerceIn(0L, 5000L),
                        "taxCalculationType" to if (product.taxCalculationType == "FIXED_AMOUNT") "FIXED_AMOUNT" else "PERCENTAGE",
                        "fixedTaxMinorPerUnit" to product.fixedTaxMinorPerUnit.coerceAtLeast(0L),
                        "minStockLevel" to product.minStockLevel.coerceAtLeast(0L),
                        "batchNumber" to product.batchNumber.take(64),
                        "serialNumber" to product.serialNumber.take(80),
                        "warrantyMonths" to product.warrantyMonths.coerceIn(0L, 240L),
                        "expiryDateIso" to product.expiryDateIso.take(32),
                        "requiresPrescription" to product.requiresPrescription,
                        "manufacturer" to product.manufacturer.take(120),
                        "registrationRef" to product.registrationRef.take(80),
                        "isQuarantined" to product.isQuarantined,
                        "imageUrl" to savedProduct.imageUrl,
                        "imageStoragePath" to savedProduct.imageStoragePath,
                        "imageStatus" to savedProduct.imageStatus,
                        "imageUpdatedEpochMs" to savedProduct.imageUpdatedEpochMs,
                        "isActive" to product.isActive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (awaitRemoteAck) updateTask.await()
                val auditTask = bizRef.collection("audit_logs").document(newDocId("aud")).set(
                    auditMap(
                        business, uid, actorName, actorRole,
                        if (product.isService) "UPDATE_SERVICE" else "UPDATE_PRODUCT", if (product.isService) "SERVICE" else "PRODUCT", productId,
                        "Updated SKU ${product.sku} (${product.name})",
                        product.branchId
                    )
                )
                if (awaitRemoteAck) auditTask.await()
            }
            if (!product.isService && product.stockQty <= product.minStockLevel) {
                enqueueAutomationOutbox(
                    event = PosDomainEvent(
                        eventType = AutomationEventTypes.INVENTORY_LOW_STOCK,
                        organizationId = business.id,
                        branchId = product.branchId,
                        correlationId = "low_stock_${productId}_${product.stockQty}",
                        idempotencyKey = "idem_low_stock_${productId}_${product.stockQty}",
                        entityType = "PRODUCT",
                        entityId = productId,
                        minimalPayload = mapOf(
                            "sku" to product.sku,
                            "productName" to product.name,
                            "stockQty" to product.stockQty.toString(),
                            "minStockLevel" to product.minStockLevel.toString()
                        )
                    ),
                    webhookSlug = "upos-inventory-low-stock"
                )
            }
            Result.success(productId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/products")
            Result.failure(e)
        }
    }

    suspend fun updateProductImageFields(
        business: Business,
        productId: String,
        imageUrl: String,
        imageStoragePath: String,
        imageStatus: String,
        imageUpdatedEpochMs: Long
    ): Result<Unit> {
        return try {
            requireUserId()
            val cleanId = sanitizeId(productId)
            db.collection("businesses").document(business.id)
                .collection("products").document(cleanId)
                .update(
                    mapOf(
                        "imageUrl" to imageUrl.trim().take(120_000),
                        "imageStoragePath" to imageStoragePath.trim().take(512),
                        "imageStatus" to imageStatus.trim().take(32),
                        "imageUpdatedEpochMs" to imageUpdatedEpochMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/products/$productId")
            Result.failure(e)
        }
    }

    suspend fun archiveProductWithAudit(
        business: Business,
        product: Product,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            batch.update(
                bizRef.collection("products").document(product.id),
                mapOf(
                    "isActive" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, actorName, actorRole,
                    "ARCHIVE_PRODUCT", "PRODUCT", product.id,
                    "Archived product ${product.name} (${product.sku})",
                    product.branchId
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/products/${product.id}")
            Result.failure(e)
        }
    }

    suspend fun restoreProductWithAudit(
        business: Business,
        product: Product,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(product.id.isNotBlank()) { "Archived product ID is required." }
            val bizRef = db.collection("businesses").document(business.id)
            val productRef = bizRef.collection("products").document(product.id)
            val batch = db.batch()
            batch.update(
                productRef,
                mapOf(
                    "isActive" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, actorName, actorRole,
                    "RESTORE_PRODUCT", "PRODUCT", product.id,
                    "Restored product ${product.name} (${product.sku}) from recycle bin",
                    product.branchId
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/products/${product.id}")
            Result.failure(e)
        }
    }

    suspend fun adjustStockAtomic(
        business: Business,
        productId: String,
        movementType: String,
        quantityDelta: Long,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(reason.trim().length >= 2) { "Stock adjustment requires an audit reason." }
            val bizRef = db.collection("businesses").document(business.id)
            val prodRef = bizRef.collection("products").document(productId)

            db.runTransaction { tx ->
                val snap = tx.get(prodRef)
                val currentQty = snap.getLong("stockQty") ?: 0L
                val damagedQty = snap.getLong("damagedQty") ?: 0L
                val expiredQty = snap.getLong("expiredQty") ?: 0L
                val productName = snap.getString("name") ?: "Product"
                val branchId = snap.getString("branchId") ?: ""
                val warehouseId = snap.getString("warehouseId") ?: ""
                val batchNumber = snap.getString("batchNumber") ?: ""

                val newQty = currentQty + quantityDelta
                if (newQty < 0L) {
                    throw IllegalStateException("Insufficient stock for $productName (current: $currentQty)")
                }

                val newDamaged = if (movementType == "DAMAGED" && quantityDelta < 0) damagedQty + (-quantityDelta) else damagedQty
                val newExpired = if (movementType == "EXPIRED" && quantityDelta < 0) expiredQty + (-quantityDelta) else expiredQty

                tx.update(
                    prodRef,
                    mapOf(
                        "stockQty" to newQty,
                        "damagedQty" to newDamaged,
                        "expiredQty" to newExpired,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val movRef = bizRef.collection("stock_movements").document(newDocId("mov"))
                tx.set(
                    movRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "productId" to productId,
                        "productName" to productName,
                        "branchId" to branchId,
                        "warehouseId" to warehouseId,
                        "targetBranchId" to "",
                        "type" to movementType,
                        "quantityDelta" to quantityDelta,
                        "previousQty" to currentQty,
                        "newQty" to newQty,
                        "reason" to reason.take(240),
                        "referenceId" to movRef.id,
                        "batchNumber" to batchNumber,
                        "performedByUid" to uid,
                        "performedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val audRef = bizRef.collection("audit_logs").document(newDocId("aud"))
                tx.set(
                    audRef,
                    auditMap(
                        business, uid, actorName, actorRole,
                        "STOCK_$movementType", "PRODUCT", productId,
                        "$productName: $currentQty -> $newQty ($reason)",
                        branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/products/$productId")
            Result.failure(e)
        }
    }

    suspend fun transferWarehouseStockAtomic(
        business: Business,
        sourceProduct: Product,
        targetWarehouseId: String,
        quantity: Long,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(quantity > 0L) { "Transfer quantity must be positive." }
            require(reason.trim().length in 2..240) { "Enter a transfer reason between 2 and 240 characters." }
            require(targetWarehouseId.isNotBlank()) { "Choose a destination warehouse." }
            val bizRef = db.collection("businesses").document(business.id)
            val warehouseDocs = bizRef.collection("warehouses")
                .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }).documents
            val sourceWarehouseId = sourceProduct.warehouseId.ifBlank {
                warehouseDocs.firstOrNull {
                    it.getString("branchId") == sourceProduct.branchId && it.getBoolean("isDefault") == true
                }?.id.orEmpty()
            }
            require(sourceWarehouseId.isNotBlank() && sourceWarehouseId != targetWarehouseId) {
                "Choose a different destination warehouse."
            }
            val sourceWarehouse = warehouseDocs.firstOrNull { it.id == sourceWarehouseId }
            val targetWarehouse = warehouseDocs.firstOrNull { it.id == targetWarehouseId }
            require(sourceWarehouse?.getString("branchId") == sourceProduct.branchId) {
                "The source warehouse does not belong to this branch."
            }
            require(targetWarehouse?.getString("branchId") == sourceProduct.branchId) {
                "Transfers are limited to warehouses in the same branch."
            }
            val productsRef = bizRef.collection("products")
            val productDocs = productsRef.resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true }).documents
            val existingDestination = productDocs.firstOrNull {
                it.getString("branchId") == sourceProduct.branchId &&
                    it.getString("warehouseId") == targetWarehouseId &&
                    it.getString("sku").equals(sourceProduct.sku, ignoreCase = true)
            }
            val deterministicSuffix = MessageDigest.getInstance("SHA-256")
                .digest("${sourceProduct.branchId}|$targetWarehouseId|${sourceProduct.sku.lowercase()}".toByteArray())
                .take(12).joinToString("") { "%02x".format(it.toInt() and 0xff) }
            val destinationId = existingDestination?.id ?: "prdwh_$deterministicSuffix"
            val sourceRef = productsRef.document(sourceProduct.id)
            val destinationRef = productsRef.document(destinationId)
            val sourceWarehouseRef = bizRef.collection("warehouses").document(sourceWarehouseId)
            val targetWarehouseRef = bizRef.collection("warehouses").document(targetWarehouseId)
            val transferRefId = newDocId("wtr")

            db.runTransaction { tx ->
                val sourceSnap = tx.get(sourceRef)
                val sourceWarehouseSnap = tx.get(sourceWarehouseRef)
                val targetWarehouseSnap = tx.get(targetWarehouseRef)
                val destinationSnap = tx.get(destinationRef)
                require(sourceSnap.exists() && sourceSnap.getString("businessId") == business.id) {
                    "The source product is no longer available."
                }
                require(sourceWarehouseSnap.exists() && sourceWarehouseSnap.getString("branchId") == sourceProduct.branchId) {
                    "The source warehouse changed. Refresh and try again."
                }
                require(targetWarehouseSnap.exists() && targetWarehouseSnap.getString("branchId") == sourceProduct.branchId) {
                    "The destination warehouse changed. Refresh and try again."
                }
                val currentSourceQty = sourceSnap.getLong("stockQty") ?: 0L
                require(currentSourceQty >= quantity) { "Only $currentSourceQty units are available to transfer." }
                if (destinationSnap.exists()) {
                    require(destinationSnap.getString("sku").equals(sourceProduct.sku, ignoreCase = true) &&
                        destinationSnap.getString("warehouseId") == targetWarehouseId &&
                        destinationSnap.getString("branchId") == sourceProduct.branchId
                    ) { "The destination product record conflicts with this transfer." }
                }
                val currentDestinationQty = if (destinationSnap.exists()) destinationSnap.getLong("stockQty") ?: 0L else 0L
                val nextDestinationQty = Math.addExact(currentDestinationQty, quantity)
                val productName = sourceSnap.getString("name") ?: sourceProduct.name
                val sourceWarehouseForRecord = sourceSnap.getString("warehouseId").orEmpty().ifBlank { sourceWarehouseId }

                tx.update(
                    sourceRef,
                    mapOf(
                        "stockQty" to (currentSourceQty - quantity),
                        "warehouseId" to sourceWarehouseForRecord,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (destinationSnap.exists()) {
                    tx.update(
                        destinationRef,
                        mapOf(
                            "stockQty" to nextDestinationQty,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        destinationRef,
                        sourceProduct.copy(
                            id = destinationId,
                            ownerId = business.ownerId,
                            memberUids = business.memberUids,
                            branchId = sourceProduct.branchId,
                            warehouseId = targetWarehouseId,
                            stockQty = quantity,
                            openingStockQty = quantity,
                            damagedQty = 0L,
                            expiredQty = 0L,
                            createdAt = null,
                            updatedAt = null
                        )
                    )
                }
                val sourcePrevious = currentSourceQty
                val destPrevious = currentDestinationQty
                tx.set(
                    bizRef.collection("stock_movements").document(newDocId("mov")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "productId" to sourceProduct.id,
                        "productName" to productName.take(160),
                        "branchId" to sourceProduct.branchId,
                        "warehouseId" to sourceWarehouseForRecord,
                        "targetBranchId" to "",
                        "targetWarehouseId" to targetWarehouseId,
                        "type" to "TRANSFER_OUT",
                        "quantityDelta" to -quantity,
                        "previousQty" to sourcePrevious,
                        "newQty" to (sourcePrevious - quantity),
                        "reason" to reason.trim(),
                        "referenceId" to transferRefId,
                        "batchNumber" to (sourceSnap.getString("batchNumber") ?: ""),
                        "performedByUid" to uid,
                        "performedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("stock_movements").document(newDocId("mov")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "productId" to destinationId,
                        "productName" to productName.take(160),
                        "branchId" to sourceProduct.branchId,
                        "warehouseId" to targetWarehouseId,
                        "targetBranchId" to "",
                        "targetWarehouseId" to sourceWarehouseForRecord,
                        "type" to "TRANSFER_IN",
                        "quantityDelta" to quantity,
                        "previousQty" to destPrevious,
                        "newQty" to (destPrevious + quantity),
                        "reason" to reason.trim(),
                        "referenceId" to transferRefId,
                        "batchNumber" to (sourceSnap.getString("batchNumber") ?: ""),
                        "performedByUid" to uid,
                        "performedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "WAREHOUSE_STOCK_TRANSFER", "PRODUCT", sourceProduct.id,
                        "Transferred $quantity x $productName from ${sourceWarehouseSnap.getString("name")} to ${targetWarehouseSnap.getString("name")}",
                        sourceProduct.branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/stock_movements")
            Result.failure(e)
        }
    }

    suspend fun transferStockAtomic(
        business: Business,
        sourceProduct: Product,
        targetBranchId: String,
        quantity: Long,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(quantity > 0L) { "Transfer quantity must be positive." }
            require(targetBranchId.isNotBlank() && targetBranchId != sourceProduct.branchId) {
                "Select a different destination branch."
            }
            val bizRef = db.collection("businesses").document(business.id)
            val srcRef = bizRef.collection("products").document(sourceProduct.id)

            // Look up matching SKU in destination branch if it already exists (single-filter query, no composite index needed)
            val branchProductsSnap = bizRef.collection("products")
                .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
            val existingDestDoc = branchProductsSnap.documents.firstOrNull {
                it.getString("branchId") == targetBranchId && it.getString("sku") == sourceProduct.sku
            }
            val destDocId = existingDestDoc?.id ?: newDocId("prd")
            val destRef = bizRef.collection("products").document(destDocId)
            val transferRefId = newDocId("trf")

            db.runTransaction { tx ->
                val srcSnap = tx.get(srcRef)
                val srcQty = srcSnap.getLong("stockQty") ?: 0L
                if (srcQty < quantity) {
                    throw IllegalStateException("Cannot transfer $quantity; only $srcQty available.")
                }
                val destSnap = if (existingDestDoc != null) tx.get(destRef) else null
                val destPrevQty = if (destSnap != null && destSnap.exists()) (destSnap.getLong("stockQty") ?: 0L) else 0L

                tx.update(
                    srcRef,
                    mapOf(
                        "stockQty" to (srcQty - quantity),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (destSnap != null && destSnap.exists()) {
                    tx.update(
                        destRef,
                        mapOf(
                            "stockQty" to (destPrevQty + quantity),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        destRef,
                        BranchStockSyncEngine.buildNewBranchProductMap(
                            business = business,
                            source = sourceProduct,
                            targetBranchId = targetBranchId,
                            initialStockQty = quantity
                        )
                    )
                }

                tx.set(
                    bizRef.collection("stock_movements").document(newDocId("mov")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "productId" to sourceProduct.id,
                        "productName" to sourceProduct.name,
                        "branchId" to sourceProduct.branchId,
                        "warehouseId" to sourceProduct.warehouseId,
                        "targetBranchId" to targetBranchId,
                        "type" to "TRANSFER_OUT",
                        "quantityDelta" to -quantity,
                        "previousQty" to srcQty,
                        "newQty" to (srcQty - quantity),
                        "reason" to reason.ifBlank { "Inter-branch stock transfer" }.take(240),
                        "referenceId" to transferRefId,
                        "batchNumber" to sourceProduct.batchNumber,
                        "performedByUid" to uid,
                        "performedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("stock_movements").document(newDocId("mov")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "productId" to destDocId,
                        "productName" to sourceProduct.name,
                        "branchId" to targetBranchId,
                        "warehouseId" to "",
                        "targetBranchId" to sourceProduct.branchId,
                        "type" to "TRANSFER_IN",
                        "quantityDelta" to quantity,
                        "previousQty" to destPrevQty,
                        "newQty" to (destPrevQty + quantity),
                        "reason" to reason.ifBlank { "Inter-branch stock transfer" }.take(240),
                        "referenceId" to transferRefId,
                        "batchNumber" to sourceProduct.batchNumber,
                        "performedByUid" to uid,
                        "performedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "STOCK_TRANSFER", "PRODUCT", sourceProduct.id,
                        "Transferred $quantity x ${sourceProduct.name} from ${sourceProduct.branchId} to $targetBranchId",
                        sourceProduct.branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/stock_movements")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Multi-Branch Stock Transfer Request Workflows & Branch Catalog Sync
    // -------------------------------------------------------------------------

    private fun scheduleStockTransferCacheSync(businessId: String, transfers: List<StockTransferRequest>) {
        val dao = localDb?.stockTransferCacheDao() ?: return
        val dbRoom = localDb ?: return
        catalogCacheSyncScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val entities = transfers.map { it.toCachedEntity(OfflineSyncStates.SYNCHRONIZED, now) }
                dbRoom.withTransaction {
                    if (entities.isEmpty()) {
                        dao.clearSyncedForBusiness(businessId)
                    } else {
                        dao.upsertAll(entities)
                        dao.pruneSyncedMissing(businessId, entities.map { it.id })
                    }
                }
            }.onFailure { err ->
                android.util.Log.w("PosRepository", "Stock transfer cache sync skipped: ${err.message}")
            }
        }
    }

    private fun StockTransferRequest.toCachedEntity(
        syncStatus: String,
        updatedEpochMs: Long = System.currentTimeMillis()
    ): CachedStockTransferEntity {
        val arr = JSONArray().apply {
            items.forEach { line ->
                put(
                    JSONObject().apply {
                        put("sourceProductId", line.sourceProductId)
                        put("targetProductId", line.targetProductId)
                        put("sku", line.sku)
                        put("productName", line.productName)
                        put("unit", line.unit)
                        put("requestedQty", line.requestedQty)
                        put("dispatchedQty", line.dispatchedQty)
                        put("receivedQty", line.receivedQty)
                        put("unitCostMinor", line.unitCostMinor)
                    }
                )
            }
        }
        return CachedStockTransferEntity(
            id = id,
            businessId = businessId,
            ownerId = ownerId,
            transferNumber = transferNumber,
            sourceBranchId = sourceBranchId,
            sourceBranchName = sourceBranchName,
            sourceWarehouseId = sourceWarehouseId,
            targetBranchId = targetBranchId,
            targetBranchName = targetBranchName,
            targetWarehouseId = targetWarehouseId,
            status = status,
            itemsJson = arr.toString(),
            totalRequestedQty = totalRequestedQty,
            totalDispatchedQty = totalDispatchedQty,
            totalReceivedQty = totalReceivedQty,
            reason = reason,
            notes = notes,
            discrepancyNote = discrepancyNote,
            requestedByUid = requestedByUid,
            requestedByName = requestedByName,
            approvedByUid = approvedByUid,
            approvedByName = approvedByName,
            dispatchedByUid = dispatchedByUid,
            dispatchedByName = dispatchedByName,
            receivedByUid = receivedByUid,
            receivedByName = receivedByName,
            cancelledOrRejectedByUid = cancelledOrRejectedByUid,
            cancelledOrRejectedByName = cancelledOrRejectedByName,
            requestedEpochMs = requestedEpochMs,
            dispatchedEpochMs = dispatchedEpochMs,
            receivedEpochMs = receivedEpochMs,
            syncStatus = syncStatus,
            updatedEpochMs = updatedEpochMs
        )
    }

    private fun CachedStockTransferEntity.toDomain(business: Business?): StockTransferRequest {
        val parsedItems = runCatching {
            val arr = JSONArray(itemsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        StockTransferLine(
                            sourceProductId = obj.optString("sourceProductId"),
                            targetProductId = obj.optString("targetProductId"),
                            sku = obj.optString("sku"),
                            productName = obj.optString("productName"),
                            unit = obj.optString("unit", "Pcs"),
                            requestedQty = obj.optLong("requestedQty", 0L),
                            dispatchedQty = obj.optLong("dispatchedQty", 0L),
                            receivedQty = obj.optLong("receivedQty", 0L),
                            unitCostMinor = obj.optLong("unitCostMinor", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        return StockTransferRequest(
            id = id,
            businessId = businessId,
            ownerId = ownerId.ifBlank { business?.ownerId.orEmpty() },
            memberUids = business?.memberUids.orEmpty(),
            transferNumber = transferNumber,
            sourceBranchId = sourceBranchId,
            sourceBranchName = sourceBranchName,
            sourceWarehouseId = sourceWarehouseId,
            targetBranchId = targetBranchId,
            targetBranchName = targetBranchName,
            targetWarehouseId = targetWarehouseId,
            status = status,
            items = parsedItems,
            totalRequestedQty = totalRequestedQty,
            totalDispatchedQty = totalDispatchedQty,
            totalReceivedQty = totalReceivedQty,
            reason = reason,
            notes = notes,
            discrepancyNote = discrepancyNote,
            requestedByUid = requestedByUid,
            requestedByName = requestedByName,
            approvedByUid = approvedByUid,
            approvedByName = approvedByName,
            dispatchedByUid = dispatchedByUid,
            dispatchedByName = dispatchedByName,
            receivedByUid = receivedByUid,
            receivedByName = receivedByName,
            cancelledOrRejectedByUid = cancelledOrRejectedByUid,
            cancelledOrRejectedByName = cancelledOrRejectedByName,
            requestedEpochMs = requestedEpochMs,
            dispatchedEpochMs = dispatchedEpochMs,
            receivedEpochMs = receivedEpochMs
        )
    }

    suspend fun createStockTransferRequest(
        business: Business,
        sourceBranch: Branch,
        targetBranch: Branch,
        lines: List<StockTransferLine>,
        reason: String,
        notes: String,
        actorName: String,
        actorRole: String,
        isOfflineMode: Boolean = false,
        existingTransferCount: Int = 0
    ): Result<String> {
        val validationError = StockTransferEngine.validateCreateRequest(sourceBranch.id, targetBranch.id, lines)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val transferId = newDocId("trf")
        val now = System.currentTimeMillis()
        val transferNumber = StockTransferEngine.generateTransferNumber(existingTransferCount, now)
        val totalReq = lines.sumOf { it.requestedQty.coerceAtLeast(0L) }
        val cleanReason = reason.trim().ifBlank { "Multi-branch stock request" }.take(240)
        val cleanNotes = notes.trim().take(500)
        val domainTransfer = StockTransferRequest(
            id = transferId,
            businessId = business.id,
            ownerId = business.ownerId,
            memberUids = business.memberUids,
            transferNumber = transferNumber,
            sourceBranchId = sourceBranch.id,
            sourceBranchName = sourceBranch.name.take(120),
            targetBranchId = targetBranch.id,
            targetBranchName = targetBranch.name.take(120),
            status = StockTransferStatus.REQUESTED,
            items = lines,
            totalRequestedQty = totalReq,
            totalDispatchedQty = 0L,
            totalReceivedQty = 0L,
            reason = cleanReason,
            notes = cleanNotes,
            requestedByUid = uid,
            requestedByName = actorName.take(100),
            requestedEpochMs = now
        )

        if (isOfflineMode) {
            localDb?.stockTransferCacheDao()?.upsert(domainTransfer.toCachedEntity(OfflineSyncStates.QUEUED, now))
            return Result.success(transferId)
        }

        return try {
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            batch.set(
                bizRef.collection("stock_transfers").document(transferId),
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "transferNumber" to transferNumber,
                    "sourceBranchId" to sourceBranch.id,
                    "sourceBranchName" to sourceBranch.name.take(120),
                    "sourceWarehouseId" to "",
                    "targetBranchId" to targetBranch.id,
                    "targetBranchName" to targetBranch.name.take(120),
                    "targetWarehouseId" to "",
                    "status" to StockTransferStatus.REQUESTED,
                    "items" to lines.map { it.toMap() },
                    "totalRequestedQty" to totalReq,
                    "totalDispatchedQty" to 0L,
                    "totalReceivedQty" to 0L,
                    "reason" to cleanReason,
                    "notes" to cleanNotes,
                    "discrepancyNote" to "",
                    "requestedByUid" to uid,
                    "requestedByName" to actorName.take(100),
                    "approvedByUid" to "",
                    "approvedByName" to "",
                    "dispatchedByUid" to "",
                    "dispatchedByName" to "",
                    "receivedByUid" to "",
                    "receivedByName" to "",
                    "cancelledOrRejectedByUid" to "",
                    "cancelledOrRejectedByName" to "",
                    "requestedEpochMs" to now,
                    "dispatchedEpochMs" to 0L,
                    "receivedEpochMs" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, actorName, actorRole,
                    "STOCK_TRANSFER_REQUESTED", "STOCK_TRANSFER", transferId,
                    "Requested $transferNumber (${lines.size} SKU(s), $totalReq units) from ${sourceBranch.name} to ${targetBranch.name}",
                    targetBranch.id
                )
            )
            batch.commit().await()
            localDb?.stockTransferCacheDao()?.upsert(domainTransfer.toCachedEntity(OfflineSyncStates.SYNCHRONIZED, now))
            Result.success(transferId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fsCode = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()?.code
            if (fsCode == FirebaseFirestoreException.Code.UNAVAILABLE && localDb != null) {
                localDb.stockTransferCacheDao().upsert(domainTransfer.toCachedEntity(OfflineSyncStates.QUEUED, now))
                return Result.success(transferId)
            }
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/stock_transfers/$transferId")
            Result.failure(e)
        }
    }

    suspend fun syncQueuedStockTransfers(
        business: Business,
        actorName: String,
        actorRole: String
    ): Result<Int> {
        val dao = localDb?.stockTransferCacheDao() ?: return Result.success(0)
        return try {
            val uid = requireUserId()
            val pending = dao.getPendingOfflineTransfers(business.id)
            var syncedCount = 0
            val bizRef = db.collection("businesses").document(business.id)
            for (entity in pending) {
                val transfer = entity.toDomain(business)
                val validationError = StockTransferEngine.validateCreateRequest(
                    transfer.sourceBranchId,
                    transfer.targetBranchId,
                    transfer.items
                )
                if (validationError != null) {
                    dao.upsert(entity.copy(syncStatus = OfflineSyncStates.FAILED, updatedEpochMs = System.currentTimeMillis()))
                    continue
                }
                val batch = db.batch()
                batch.set(
                    bizRef.collection("stock_transfers").document(transfer.id),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "transferNumber" to transfer.transferNumber,
                        "sourceBranchId" to transfer.sourceBranchId,
                        "sourceBranchName" to transfer.sourceBranchName.take(120),
                        "sourceWarehouseId" to transfer.sourceWarehouseId,
                        "targetBranchId" to transfer.targetBranchId,
                        "targetBranchName" to transfer.targetBranchName.take(120),
                        "targetWarehouseId" to transfer.targetWarehouseId,
                        "status" to StockTransferStatus.REQUESTED,
                        "items" to transfer.items.map { it.toMap() },
                        "totalRequestedQty" to transfer.totalRequestedQty,
                        "totalDispatchedQty" to 0L,
                        "totalReceivedQty" to 0L,
                        "reason" to transfer.reason.take(240),
                        "notes" to transfer.notes.take(500),
                        "discrepancyNote" to "",
                        "requestedByUid" to uid,
                        "requestedByName" to transfer.requestedByName.ifBlank { actorName }.take(100),
                        "approvedByUid" to "",
                        "approvedByName" to "",
                        "dispatchedByUid" to "",
                        "dispatchedByName" to "",
                        "receivedByUid" to "",
                        "receivedByName" to "",
                        "cancelledOrRejectedByUid" to "",
                        "cancelledOrRejectedByName" to "",
                        "requestedEpochMs" to transfer.requestedEpochMs,
                        "dispatchedEpochMs" to 0L,
                        "receivedEpochMs" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "STOCK_TRANSFER_REQUESTED", "STOCK_TRANSFER", transfer.id,
                        "Synced offline transfer request ${transfer.transferNumber}",
                        transfer.targetBranchId
                    )
                )
                batch.commit().await()
                dao.upsert(entity.copy(syncStatus = OfflineSyncStates.SYNCHRONIZED, updatedEpochMs = System.currentTimeMillis()))
                syncedCount++
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/stock_transfers")
            Result.failure(e)
        }
    }

    suspend fun approveStockTransferRequest(
        business: Business,
        transfer: StockTransferRequest,
        notes: String = transfer.notes,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(StockTransferEngine.canTransition(transfer.status, StockTransferStatus.APPROVED)) {
                "Transfer ${transfer.transferNumber} cannot be approved from ${transfer.status}."
            }
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            batch.update(
                bizRef.collection("stock_transfers").document(transfer.id),
                mapOf(
                    "status" to StockTransferStatus.APPROVED,
                    "approvedByUid" to uid,
                    "approvedByName" to actorName.take(100),
                    "notes" to notes.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, actorName, actorRole,
                    "STOCK_TRANSFER_APPROVED", "STOCK_TRANSFER", transfer.id,
                    "Approved ${transfer.transferNumber} (${transfer.totalRequestedQty} units -> ${transfer.targetBranchName})",
                    transfer.sourceBranchId
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/stock_transfers/${transfer.id}")
            Result.failure(e)
        }
    }

    suspend fun dispatchStockTransferAtomic(
        business: Business,
        transfer: StockTransferRequest,
        dispatchedQuantitiesBySourceProductId: Map<String, Long> = emptyMap(),
        notes: String = transfer.notes,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val resolvedLines = StockTransferEngine.resolveDispatchLines(
                request = transfer,
                dispatchedQuantitiesBySourceProductId = dispatchedQuantitiesBySourceProductId
            ).getOrThrow()
            val bizRef = db.collection("businesses").document(business.id)
            val trfRef = bizRef.collection("stock_transfers").document(transfer.id)
            val now = System.currentTimeMillis()
            val totalDispatched = resolvedLines.sumOf { it.dispatchedQty }

            db.runTransaction { tx ->
                val trfSnap = tx.get(trfRef)
                val currentStatus = trfSnap.getString("status").orEmpty()
                require(currentStatus == StockTransferStatus.REQUESTED || currentStatus == StockTransferStatus.APPROVED) {
                    "Transfer ${transfer.transferNumber} is already $currentStatus."
                }
                val sourceSnapshots = resolvedLines.filter { it.dispatchedQty > 0L }.associate { line ->
                    line.sourceProductId to tx.get(bizRef.collection("products").document(line.sourceProductId))
                }

                for (line in resolvedLines) {
                    if (line.dispatchedQty <= 0L) continue
                    val srcSnap = sourceSnapshots[line.sourceProductId]
                        ?: throw IllegalStateException("Source product missing for ${line.productName}.")
                    require(srcSnap.exists() && srcSnap.getString("businessId") == business.id) {
                        "Source SKU ${line.sku} no longer exists in ${transfer.sourceBranchName}."
                    }
                    val currentQty = srcSnap.getLong("stockQty") ?: 0L
                    require(currentQty >= line.dispatchedQty) {
                        "Insufficient stock for ${line.productName}: $currentQty available, ${line.dispatchedQty} requested to dispatch."
                    }
                    val nextQty = currentQty - line.dispatchedQty
                    tx.update(
                        bizRef.collection("products").document(line.sourceProductId),
                        mapOf(
                            "stockQty" to nextQty,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        bizRef.collection("stock_movements").document(newDocId("mov")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to line.sourceProductId,
                            "productName" to line.productName.take(160),
                            "branchId" to transfer.sourceBranchId,
                            "warehouseId" to (srcSnap.getString("warehouseId") ?: ""),
                            "targetBranchId" to transfer.targetBranchId,
                            "type" to "TRANSFER_OUT",
                            "quantityDelta" to -line.dispatchedQty,
                            "previousQty" to currentQty,
                            "newQty" to nextQty,
                            "reason" to "Dispatched ${transfer.transferNumber} to ${transfer.targetBranchName}".take(240),
                            "referenceId" to transfer.id,
                            "batchNumber" to (srcSnap.getString("batchNumber") ?: ""),
                            "performedByUid" to uid,
                            "performedByName" to actorName.take(100),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val existingApproverUid = trfSnap.getString("approvedByUid").orEmpty()
                val existingApproverName = trfSnap.getString("approvedByName").orEmpty()
                tx.update(
                    trfRef,
                    mapOf(
                        "status" to StockTransferStatus.IN_TRANSIT,
                        "items" to resolvedLines.map { it.toMap() },
                        "totalDispatchedQty" to totalDispatched,
                        "approvedByUid" to existingApproverUid.ifBlank { uid },
                        "approvedByName" to existingApproverName.ifBlank { actorName }.take(100),
                        "dispatchedByUid" to uid,
                        "dispatchedByName" to actorName.take(100),
                        "dispatchedEpochMs" to now,
                        "notes" to notes.trim().take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "STOCK_TRANSFER_DISPATCHED", "STOCK_TRANSFER", transfer.id,
                        "Dispatched ${transfer.transferNumber} ($totalDispatched units in transit from ${transfer.sourceBranchName} to ${transfer.targetBranchName})",
                        transfer.sourceBranchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/stock_transfers/${transfer.id}")
            Result.failure(e)
        }
    }

    suspend fun receiveStockTransferAtomic(
        business: Business,
        transfer: StockTransferRequest,
        receivedQuantitiesBySourceProductId: Map<String, Long> = emptyMap(),
        discrepancyNote: String = "",
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val resolvedLines = StockTransferEngine.resolveReceiveLines(
                request = transfer,
                receivedQuantitiesBySourceProductId = receivedQuantitiesBySourceProductId,
                discrepancyNote = discrepancyNote
            ).getOrThrow()

            val bizRef = db.collection("businesses").document(business.id)
            val trfRef = bizRef.collection("stock_transfers").document(transfer.id)
            val productsSnap = bizRef.collection("products")
                .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
            val allProducts = productsSnap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val targetProductsBySku = allProducts
                .filter { it.branchId == transfer.targetBranchId }
                .associateBy { it.sku.trim().uppercase() }
            val sourceProductsById = allProducts.associateBy { it.id }

            val now = System.currentTimeMillis()
            val totalReceived = resolvedLines.sumOf { it.receivedQty }

            db.runTransaction { tx ->
                val trfSnap = tx.get(trfRef)
                val currentStatus = trfSnap.getString("status").orEmpty()
                require(currentStatus == StockTransferStatus.IN_TRANSIT) {
                    "Transfer ${transfer.transferNumber} must be IN_TRANSIT before receiving (current: $currentStatus)."
                }

                // Read all target & source product refs BEFORE writing in transaction
                val targetPlan = resolvedLines.map { line ->
                    val existingTarget = line.targetProductId.takeIf { it.isNotBlank() }?.let { tid ->
                        allProducts.firstOrNull { it.id == tid }
                    } ?: targetProductsBySku[line.sku.trim().uppercase()]
                    val destId = existingTarget?.id ?: newDocId("prd")
                    val destSnap = if (existingTarget != null) tx.get(bizRef.collection("products").document(destId)) else null
                    val sourceFallback = sourceProductsById[line.sourceProductId]
                    val sourceSnap = if (destSnap == null || !destSnap.exists()) {
                        tx.get(bizRef.collection("products").document(line.sourceProductId))
                    } else null
                    Triple(line, destId, Pair(destSnap, sourceSnap to sourceFallback))
                }

                val updatedLines = targetPlan.map { (line, destId, snaps) ->
                    val destSnap = snaps.first
                    val (sourceSnap, sourceFallback) = snaps.second
                    if (line.receivedQty > 0L) {
                        if (destSnap != null && destSnap.exists()) {
                            val prevQty = destSnap.getLong("stockQty") ?: 0L
                            val nextQty = Math.addExact(prevQty, line.receivedQty)
                            tx.update(
                                bizRef.collection("products").document(destId),
                                mapOf(
                                    "stockQty" to nextQty,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            tx.set(
                                bizRef.collection("stock_movements").document(newDocId("mov")),
                                mapOf(
                                    "businessId" to business.id,
                                    "ownerId" to business.ownerId,
                                    "memberUids" to business.memberUids,
                                    "productId" to destId,
                                    "productName" to line.productName.take(160),
                                    "branchId" to transfer.targetBranchId,
                                    "warehouseId" to (destSnap.getString("warehouseId") ?: ""),
                                    "targetBranchId" to transfer.sourceBranchId,
                                    "type" to "TRANSFER_IN",
                                    "quantityDelta" to line.receivedQty,
                                    "previousQty" to prevQty,
                                    "newQty" to nextQty,
                                    "reason" to "Received ${transfer.transferNumber} from ${transfer.sourceBranchName}".take(240),
                                    "referenceId" to transfer.id,
                                    "batchNumber" to (destSnap.getString("batchNumber") ?: ""),
                                    "performedByUid" to uid,
                                    "performedByName" to actorName.take(100),
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            val templateProduct = sourceSnap?.toObject(Product::class.java)
                                ?: sourceFallback
                                ?: Product(
                                    id = line.sourceProductId,
                                    businessId = business.id,
                                    ownerId = business.ownerId,
                                    memberUids = business.memberUids,
                                    branchId = transfer.sourceBranchId,
                                    name = line.productName,
                                    sku = line.sku,
                                    category = "General",
                                    unit = line.unit,
                                    purchasePriceMinor = line.unitCostMinor,
                                    sellingPriceMinor = line.unitCostMinor,
                                    wholesalePriceMinor = line.unitCostMinor,
                                    stockQty = line.receivedQty,
                                    minStockLevel = 5L
                                )
                            tx.set(
                                bizRef.collection("products").document(destId),
                                BranchStockSyncEngine.buildNewBranchProductMap(
                                    business = business,
                                    source = templateProduct,
                                    targetBranchId = transfer.targetBranchId,
                                    initialStockQty = line.receivedQty
                                )
                            )
                            tx.set(
                                bizRef.collection("stock_movements").document(newDocId("mov")),
                                mapOf(
                                    "businessId" to business.id,
                                    "ownerId" to business.ownerId,
                                    "memberUids" to business.memberUids,
                                    "productId" to destId,
                                    "productName" to line.productName.take(160),
                                    "branchId" to transfer.targetBranchId,
                                    "warehouseId" to "",
                                    "targetBranchId" to transfer.sourceBranchId,
                                    "type" to "TRANSFER_IN",
                                    "quantityDelta" to line.receivedQty,
                                    "previousQty" to 0L,
                                    "newQty" to line.receivedQty,
                                    "reason" to "Received ${transfer.transferNumber} from ${transfer.sourceBranchName}".take(240),
                                    "referenceId" to transfer.id,
                                    "batchNumber" to templateProduct.batchNumber,
                                    "performedByUid" to uid,
                                    "performedByName" to actorName.take(100),
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        line.copy(targetProductId = destId)
                    } else {
                        line
                    }
                }

                tx.update(
                    trfRef,
                    mapOf(
                        "status" to StockTransferStatus.RECEIVED,
                        "items" to updatedLines.map { it.toMap() },
                        "totalReceivedQty" to totalReceived,
                        "receivedByUid" to uid,
                        "receivedByName" to actorName.take(100),
                        "receivedEpochMs" to now,
                        "discrepancyNote" to discrepancyNote.trim().take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "STOCK_TRANSFER_RECEIVED", "STOCK_TRANSFER", transfer.id,
                        "Received ${transfer.transferNumber} ($totalReceived/${transfer.totalDispatchedQty} units at ${transfer.targetBranchName})",
                        transfer.targetBranchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/stock_transfers/${transfer.id}")
            Result.failure(e)
        }
    }

    suspend fun rejectOrCancelStockTransferAtomic(
        business: Business,
        transfer: StockTransferRequest,
        targetStatus: String,
        reasonNote: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(targetStatus == StockTransferStatus.REJECTED || targetStatus == StockTransferStatus.CANCELLED) {
                "Unsupported terminal status $targetStatus"
            }
            require(StockTransferEngine.canTransition(transfer.status, targetStatus)) {
                "Transfer ${transfer.transferNumber} cannot transition from ${transfer.status} to $targetStatus."
            }
            val cleanNote = reasonNote.trim().ifBlank { "Transfer ${targetStatus.lowercase()} by $actorName" }.take(500)
            val bizRef = db.collection("businesses").document(business.id)
            val trfRef = bizRef.collection("stock_transfers").document(transfer.id)

            db.runTransaction { tx ->
                val trfSnap = tx.get(trfRef)
                val currentStatus = trfSnap.getString("status").orEmpty()
                require(StockTransferEngine.canTransition(currentStatus, targetStatus)) {
                    "Transfer ${transfer.transferNumber} is already $currentStatus."
                }
                val sourceSnaps = if (currentStatus == StockTransferStatus.IN_TRANSIT) {
                    transfer.items.filter { it.dispatchedQty > 0L }.associate { line ->
                        line.sourceProductId to tx.get(bizRef.collection("products").document(line.sourceProductId))
                    }
                } else emptyMap()

                if (currentStatus == StockTransferStatus.IN_TRANSIT) {
                    for (line in transfer.items) {
                        if (line.dispatchedQty <= 0L) continue
                        val srcSnap = sourceSnaps[line.sourceProductId] ?: continue
                        if (!srcSnap.exists()) continue
                        val prevQty = srcSnap.getLong("stockQty") ?: 0L
                        val restoredQty = Math.addExact(prevQty, line.dispatchedQty)
                        tx.update(
                            bizRef.collection("products").document(line.sourceProductId),
                            mapOf(
                                "stockQty" to restoredQty,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            bizRef.collection("stock_movements").document(newDocId("mov")),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "productId" to line.sourceProductId,
                                "productName" to line.productName.take(160),
                                "branchId" to transfer.sourceBranchId,
                                "warehouseId" to (srcSnap.getString("warehouseId") ?: ""),
                                "targetBranchId" to transfer.targetBranchId,
                                "type" to "TRANSFER_IN",
                                "quantityDelta" to line.dispatchedQty,
                                "previousQty" to prevQty,
                                "newQty" to restoredQty,
                                "reason" to "Stock returned ($targetStatus ${transfer.transferNumber}): $cleanNote".take(240),
                                "referenceId" to transfer.id,
                                "batchNumber" to (srcSnap.getString("batchNumber") ?: ""),
                                "performedByUid" to uid,
                                "performedByName" to actorName.take(100),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.update(
                    trfRef,
                    mapOf(
                        "status" to targetStatus,
                        "cancelledOrRejectedByUid" to uid,
                        "cancelledOrRejectedByName" to actorName.take(100),
                        "discrepancyNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "STOCK_TRANSFER_$targetStatus", "STOCK_TRANSFER", transfer.id,
                        "$targetStatus ${transfer.transferNumber}: $cleanNote",
                        transfer.sourceBranchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/stock_transfers/${transfer.id}")
            Result.failure(e)
        }
    }

    suspend fun syncProductCatalogToBranches(
        business: Business,
        sourceProduct: Product,
        targetBranchIds: List<String>,
        existingProducts: List<Product>,
        actorName: String,
        actorRole: String
    ): Result<Int> {
        return try {
            val uid = requireUserId()
            val normalizedSku = sourceProduct.sku.trim().uppercase()
            require(normalizedSku.isNotBlank()) { "Product must have an SKU to synchronize across branches." }
            val distinctTargets = targetBranchIds.filter { it.isNotBlank() && it != sourceProduct.branchId }.distinct()
            require(distinctTargets.isNotEmpty()) { "Select at least one remote branch to synchronize." }

            val bizRef = db.collection("businesses").document(business.id)
            val productsRef = bizRef.collection("products")
            val batch = db.batch()
            var affectedCount = 0

            for (branchId in distinctTargets) {
                val existingTarget = existingProducts.firstOrNull {
                    it.branchId == branchId && it.sku.trim().equals(normalizedSku, ignoreCase = true)
                }
                if (existingTarget != null) {
                    batch.update(
                        productsRef.document(existingTarget.id),
                        BranchStockSyncEngine.buildSyncedCatalogPatch(sourceProduct)
                    )
                } else {
                    batch.set(
                        productsRef.document(newDocId("prd")),
                        BranchStockSyncEngine.buildNewBranchProductMap(
                            business = business,
                            source = sourceProduct,
                            targetBranchId = branchId,
                            initialStockQty = 0L
                        )
                    )
                }
                affectedCount++
            }

            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, actorName, actorRole,
                    "CATALOG_BRANCH_SYNC", "PRODUCT", sourceProduct.id,
                    "Synced SKU ${sourceProduct.sku} (${sourceProduct.name}) metadata & pricing to $affectedCount branch(es)",
                    sourceProduct.branchId
                )
            )
            batch.commit().await()
            Result.success(affectedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/products")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // POS Atomic Checkout, Hold/Resume, Refunds & Offline Sync
    // -------------------------------------------------------------------------
    suspend fun completeSaleAtomic(
        business: Business,
        branchId: String,
        cashierName: String,
        cashierRole: String,
        customer: Customer?,
        walkInCustomerName: String = "",
        walkInCustomerPhone: String = "",
        cartItems: List<CartItem>,
        cartDiscountMinor: Long,
        cartDiscountPercent: Int,
        payments: List<SplitPaymentEntry>,
        activeCashSessionId: String?,
        idempotencyKey: String,
        notes: String = "",
        isOfflineMode: Boolean = false,
        receiptNumberOverride: String? = null,
        prescriptionRef: String = "",
        tableName: String = "",
        sourceQuotationId: String? = null,
        loyaltyPointsRedeemed: Long = 0L,
        sourceSaleDocId: String? = null,
        sourceStoreOrderId: String? = null,
        promoCode: String = "",
        discountSource: String = "NONE",
        taxEnabled: Boolean = true,
        invoicePrefixOverride: String = "",
        dueDateIso: String = "",
        additionalChargeLabel: String = "",
        additionalChargeMinor: Long = 0L,
        roundOffStepMinor: Long = 0L,
        discountAppliedBy: String = "",
        managerPinOverrideAuthorized: Boolean = false,
        actorMember: BusinessMember? = null,
        acceptNegativeConflict: Boolean = false,
        reminderAtEpochMs: Long = 0L
    ): Result<SaleSubmissionResult> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        if (idempotencyKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Sale idempotency key is required."))
        }

        if (cartItems.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cart is empty."))
        }

        if (cartItems.any { it.effectiveStockUnitsForDeduction <= 0L }) {
            return Result.failure(IllegalArgumentException("Sale quantities must be greater than zero."))
        }

        if (cartItems.any { it.unitPriceMinor <= 0L }) {
            return Result.failure(IllegalArgumentException("Set selling price first for all items before completing a sale."))
        }

        val effectiveItems = if (taxEnabled) cartItems else cartItems.map { it.copy(taxEnabled = false) }
        val totals = PosCalculator.calculateSaleTotals(
            items = effectiveItems,
            cartDiscountMinor = cartDiscountMinor,
            cartDiscountPercent = cartDiscountPercent,
            taxInclusivePricing = business.taxInclusivePricing,
            additionalChargeMinor = additionalChargeMinor,
            additionalChargeLabel = additionalChargeLabel,
            roundOffStep = roundOffStepMinor
        )
        val normalizedPromoCode = promoCode.trim().uppercase()
        val isRepeatVisitCoupon = discountSource == "REPEAT_COUPON"
        val configuredPromo = if (isRepeatVisitCoupon) null else normalizedPromoCode.takeIf { it.isNotBlank() }?.let { code ->
            business.promoCodes.firstOrNull { it.code.trim().equals(code, ignoreCase = true) }
        }
        if (isRepeatVisitCoupon && normalizedPromoCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Repeat-visit coupon code is required."))
        }
        if (!isRepeatVisitCoupon && normalizedPromoCode.isNotBlank() && configuredPromo == null) {
            return Result.failure(IllegalArgumentException("Promo code is not configured for this business."))
        }
        if (configuredPromo != null && !PromoCodeValidation.isActiveToday(configuredPromo, business.timezone)) {
            return Result.failure(IllegalArgumentException("Promo code is outside its active dates."))
        }
        if (isOfflineMode && (isRepeatVisitCoupon || configuredPromo?.maxUses?.let { it > 0L } == true)) {
            return Result.failure(IllegalStateException("Capped and repeat-visit coupons can only be used while online."))
        }

        val paymentResult = PosCalculator.calculatePayments(totals.totalMinor, payments)
        if (paymentResult.isOverpaymentBlocked) {
            return Result.failure(
                IllegalArgumentException(
                    "Non-cash overpayment is blocked. Only cash may exceed the balance due."
                )
            )
        }
        if (!paymentResult.isFullyCovered) {
            return Result.failure(IllegalArgumentException("Payment amount does not cover total due."))
        }

        // Security & policy checks on tenders
        val panPattern = Regex("(?:\\d[ -]*?){13,19}")
        for (entry in payments) {
            if (entry.method == PaymentMethod.CARD && panPattern.containsMatchIn(entry.reference)) {
                return Result.failure(
                    IllegalArgumentException("Card numbers must never be stored. Enter only the terminal auth reference.")
                )
            }
            if (business.requireMobileMoneyRef && entry.method.isMobileMoney && entry.reference.isBlank()) {
                return Result.failure(
                    IllegalArgumentException("Transaction reference is required for ${entry.method.label} per business policy.")
                )
            }
        }
        if (payments.any { it.method == PaymentMethod.CUSTOMER_CREDIT } && customer == null) {
            return Result.failure(IllegalArgumentException("Select a customer party before charging to Credit."))
        }

        // RBAC enforcement at API boundary
        if (actorMember != null && !managerPinOverrideAuthorized) {
            if (payments.any { it.method == PaymentMethod.CUSTOMER_CREDIT } &&
                !RolePermissionMatrix.hasPermission(actorMember, PosPermission.APPLY_CREDIT)
            ) {
                return Result.failure(SecurityException("Permission denied: APPLY_CREDIT required for customer credit."))
            }
            if (cartItems.any { it.isPriceOverridden && it.unitPriceMinor != it.originalUnitPriceMinor } &&
                !RolePermissionMatrix.hasPermission(actorMember, PosPermission.EDIT_POS_PRICE)
            ) {
                return Result.failure(SecurityException("Permission denied: EDIT_POS_PRICE or Manager PIN override required."))
            }
            if (totals.totalDiscountMinor > 0L) {
                if (!RolePermissionMatrix.hasPermission(actorMember, PosPermission.APPLY_DISCOUNTS)) {
                    return Result.failure(SecurityException("Permission denied: APPLY_DISCOUNTS or Manager PIN override required."))
                }
                val maxCapPct = RolePermissionMatrix.maxDiscountPctFor(actorMember, business, uid)
                val effectiveDiscPct = if (totals.subtotalMinor > 0L) {
                    (totals.totalDiscountMinor * 100L) / totals.subtotalMinor
                } else 0L
                if (effectiveDiscPct > maxCapPct || cartDiscountPercent > maxCapPct ||
                    cartItems.any { it.lineDiscountPercent > maxCapPct }
                ) {
                    return Result.failure(
                        SecurityException("Discount exceeds your role limit ($maxCapPct%). Manager PIN override is required.")
                    )
                }
            }
        }

        val activePrefix = invoicePrefixOverride.trim().ifBlank { business.prefixFor("SALE") }.take(12)
        val localSeqSuffix = (System.currentTimeMillis() % 1_000_000L).toString().padStart(6, '0')
        val receiptNumber = receiptNumberOverride ?: if (isOfflineMode) "OFF-$localSeqSuffix" else "$activePrefix-$localSeqSuffix"

        val actualPaidMinor = paymentResult.settledCashAndNonCashMinor.coerceIn(0L, totals.totalMinor)
        val creditDueMinor = paymentResult.creditChargeMinor.coerceIn(0L, totals.totalMinor)
        val resolvedPaymentStatus = CustomerDebtEngine.resolvePaymentStatus(
            totalMinor = totals.totalMinor,
            paidMinor = actualPaidMinor,
            dueAmountMinor = creditDueMinor,
            saleStatus = "COMPLETED"
        )

        if (isOfflineMode) {
            return queueSaleOffline(
                business = business,
                branchId = branchId,
                cashierUid = uid,
                cashierName = cashierName,
                customer = customer,
                walkInCustomerName = walkInCustomerName,
                walkInCustomerPhone = PhoneNormalizer.toE164Tz(walkInCustomerPhone).orEmpty(),
                cartItems = cartItems,
                totals = totals,
                cartDiscountMinor = cartDiscountMinor,
                cartDiscountPercent = cartDiscountPercent,
                paidMinor = actualPaidMinor,
                balanceMinor = creditDueMinor,
                payments = payments,
                idempotencyKey = idempotencyKey,
                requestedReceiptNumber = receiptNumber,
                notes = notes,
                prescriptionRef = prescriptionRef,
                tableName = tableName,
                reason = "Recorded in offline mode",
                discountAppliedBy = discountAppliedBy,
                promoCode = normalizedPromoCode,
                discountSource = discountSource,
                dueDateIso = dueDateIso.trim().take(32),
                cashSessionId = activeCashSessionId.orEmpty().trim()
            )
        }

            val saleId = "sale_${sanitizeId(idempotencyKey)}"
            val repeatCouponCandidate = generateRepeatVisitCouponCode()
            return try {
                val bizRef = db.collection("businesses").document(business.id)

            // Deterministic document ID from idempotencyKey guarantees atomic duplicate prevention inside transaction
            val saleRef = bizRef.collection("sales").document(saleId)

            val paymentSummary = payments.joinToString(" + ") { it.method.label }
            val requestFingerprint = saleRequestFingerprint(
                businessId = business.id,
                branchId = branchId,
                cashierUid = uid,
                customer = customer,
                cartItems = cartItems,
                totals = totals,
                cartDiscountMinor = cartDiscountMinor,
                cartDiscountPercent = cartDiscountPercent,
                payments = payments,
                notes = notes,
                prescriptionRef = prescriptionRef,
                tableName = tableName,
                promoCode = normalizedPromoCode,
                discountSource = discountSource,
                walkInCustomerName = walkInCustomerName,
                walkInCustomerPhone = walkInCustomerPhone
            )

            // Fast idempotency read prevents retrying an external payment adapter for an already committed sale.
            val existingSale = saleRef.get().await()
            if (existingSale.exists()) {
                val storedFingerprint = existingSale.getString("requestFingerprint")
                if (storedFingerprint.isNullOrBlank() || storedFingerprint != requestFingerprint) {
                    return Result.failure(
                        IllegalStateException(
                            "Sale idempotency key was reused for a different checkout request. " +
                                "Use a new key for a new sale or reconcile the existing receipt."
                        )
                    )
                }
                val existingStatus = existingSale.getString("status").orEmpty()
                if (existingStatus !in setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED")) {
                    return Result.failure(
                        IllegalStateException(
                            "The existing sale is not in a completed state. Reconcile its payment before retrying."
                        )
                    )
                }
                return Result.success(
                    SaleSubmissionResult.Synchronized(
                        saleId = saleId,
                        receiptNumber = existingSale.getString("receiptNumber") ?: receiptNumber,
                        isReplay = true,
                        repeatVisitCouponCode = existingSale.getString("repeatVisitCouponCode").orEmpty()
                    )
                )
            }

            val historicalVisitCount = if (customer?.id?.isNotBlank() == true && !customer.visitCountInitialized) {
                try {
                    bizRef.collection("sales")
                        .whereArrayContains("memberUids", uid)
                        .whereEqualTo("customerId", customer.id)
                        .get().await().documents.count { snapshot ->
                            snapshot.getString("status") in setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED")
                        }.toLong()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    return Result.failure(IllegalStateException("Could not verify customer visit history before checkout.", e))
                }
            } else 0L

            if (normalizedPromoCode.isNotBlank() && !isRepeatVisitCoupon) {
                FirebaseFunctions.getInstance("us-central1")
                    .getHttpsCallable("reservePromoUse")
                    .call(
                        mapOf(
                            "businessId" to business.id,
                            "promoCode" to normalizedPromoCode,
                            "saleId" to saleId,
                            "discountMinor" to cartDiscountMinor,
                            "discountPercent" to cartDiscountPercent
                        )
                    )
                    .await()
            }

            val paymentInitiations = payments.map { entry ->
                entry to PaymentGatewayRegistry.adapterFor(entry.method).initiatePayment(
                    saleId = saleId,
                    amountMinor = entry.amountMinor,
                    reference = entry.reference,
                    isOffline = false
                )
            }
            // Reject unconfigured external payments ONLY when the cashier left the manual receipt/terminal ref blank.
            val unverifiedWithoutRef = paymentInitiations.filter { (entry, init) ->
                init.txStatus != PaymentTransactionStatus.SUCCESS && entry.reference.isBlank()
            }
            if (unverifiedWithoutRef.isNotEmpty()) {
                if (normalizedPromoCode.isNotBlank() && !isRepeatVisitCoupon) releasePromoReservation(business.id, saleId, normalizedPromoCode)
                val methods = unverifiedWithoutRef.joinToString { it.second.method.label }
                return Result.failure(
                    IllegalStateException(
                        "Payment verification or transaction reference is required before checkout can complete: $methods. " +
                            "No sale or stock movement was committed. Enter the confirmation reference or configure the provider."
                    )
                )
            }
            val committedResult = db.runTransaction { tx ->
                // 0. Atomic idempotency check. A reused key with a different payload is rejected.
                val existingSaleSnap = tx.get(saleRef)
                if (existingSaleSnap.exists()) {
                    val storedFingerprint = existingSaleSnap.getString("requestFingerprint")
                    if (storedFingerprint.isNullOrBlank() || storedFingerprint != requestFingerprint) {
                        throw IllegalStateException(
                            "Sale idempotency key was reused for a different checkout request. " +
                                "Use a new key for a new sale or reconcile the existing receipt."
                        )
                    }
                    return@runTransaction Triple(
                    existingSaleSnap.getString("receiptNumber") ?: receiptNumber,
                    true,
                    existingSaleSnap.getString("repeatVisitCouponCode").orEmpty()
                )
                }

                // 1. Read & verify all cloud product stocks (local Room items are decremented locally)
                val productSnaps = cartItems
                    .filterNot { it.productId.startsWith("local_room_") }
                    .groupBy { it.productId }
                    .map { (_, items) ->
                        val item = items.first()
                        val neededUnits = items.fold(0L) { total, line ->
                            Math.addExact(total, line.effectiveStockUnitsForDeduction)
                        }
                        val ref = bizRef.collection("products").document(item.productId)
                        Triple(item, neededUnits, ref to tx.get(ref))
                    }
                val allowNeg = business.allowNegativeStock || acceptNegativeConflict
                for ((item, neededUnits, pair) in productSnaps) {
                    val snap = pair.second
                    if (!snap.exists()) {
                        throw IllegalStateException("Product ${item.name} no longer exists.")
                    }
                    if (snap.getBoolean("isQuarantined") == true) {
                        throw IllegalStateException("Product ${item.name} is quarantined (expired/recalled) and cannot be sold.")
                    }
                    if (snap.getString("itemType")?.equals("SERVICE", ignoreCase = true) == true) continue
                    val currentStock = snap.getLong("stockQty") ?: 0L
                    if (!allowNeg && currentStock < neededUnits) {
                        throw IllegalStateException("Insufficient stock for ${item.name} (available: $currentStock, requested: $neededUnits).")
                    }
                }

                // 2. Read customer if linked
                val customerRef = customer?.id?.takeIf { it.isNotBlank() }?.let {
                    bizRef.collection("customers").document(it)
                }
                val customerSnap = customerRef?.let { tx.get(it) }

                // 3. Read open cash session if cash payment present
                val cashPaidMinor = payments.filter { it.method == PaymentMethod.CASH }.sumOf { it.amountMinor } -
                    paymentResult.changeDueMinor.coerceAtLeast(0L)
                val sessionRef = activeCashSessionId?.takeIf { it.isNotBlank() && cashPaidMinor > 0L }?.let {
                    bizRef.collection("cash_sessions").document(it)
                }
                val sessionSnap = sessionRef?.let { tx.get(it) }

                // 3b. Read linked quotation / sale document / online store order if converting
                val quoteRef = sourceQuotationId?.takeIf { it.isNotBlank() }?.let {
                    bizRef.collection("sales").document(it)
                }
                val quoteSnap = quoteRef?.let { tx.get(it) }
                val saleDocRef = sourceSaleDocId?.takeIf { it.isNotBlank() }?.let {
                    bizRef.collection("sale_documents").document(it)
                }
                val saleDocSnap = saleDocRef?.let { tx.get(it) }
                if (saleDocSnap != null && saleDocSnap.exists() && saleDocSnap.getString("status") == "CONVERTED") {
                    throw IllegalStateException("This sales document has already been converted to an invoice.")
                }
                val storeOrderRef = sourceStoreOrderId?.takeIf { it.isNotBlank() }?.let {
                    bizRef.collection("store_orders").document(it)
                }
                val storeOrderSnap = storeOrderRef?.let { tx.get(it) }
                if (storeOrderSnap != null && storeOrderSnap.exists() && storeOrderSnap.getString("status") == "CONVERTED") {
                    throw IllegalStateException("This online store order has already been converted to a sale.")
                }

                val isRegisteredCustomer = customerRef != null && customerSnap?.exists() == true
                val nextVisitCount = if (isRegisteredCustomer) {
                    val savedVisitCount = customerSnap?.getLong("visitCount") ?: 0L
                    val visitCountBaseline = if (customerSnap?.getBoolean("visitCountInitialized") == true) {
                        savedVisitCount
                    } else {
                        maxOf(savedVisitCount, historicalVisitCount)
                    }
                    visitCountBaseline + 1L
                } else 0L
                val shouldIssueRepeatCoupon = isRegisteredCustomer && RepeatVisitCouponPolicy.shouldIssue(
                    nextVisitCount,
                    business.repeatVisitCouponEveryN
                )
                val newCouponRef = if (shouldIssueRepeatCoupon) {
                    bizRef.collection("coupons").document(repeatCouponCandidate)
                } else null
                val newCouponSnap = newCouponRef?.let { tx.get(it) }
                if (newCouponSnap?.exists() == true) {
                    throw IllegalStateException("Could not issue a unique repeat-visit coupon. Please retry checkout.")
                }
                val redeemedCouponRef = if (isRepeatVisitCoupon) {
                    bizRef.collection("coupons").document(normalizedPromoCode)
                } else null
                val redeemedCouponSnap = redeemedCouponRef?.let { tx.get(it) }
                if (isRepeatVisitCoupon) {
                    if (!isRegisteredCustomer || redeemedCouponSnap?.exists() != true) {
                        throw IllegalStateException("This coupon is not available for the selected registered customer.")
                    }
                    val expiryEpochMs = redeemedCouponSnap.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
                    val couponPercent = redeemedCouponSnap.getLong("percent") ?: 0L
                    if (redeemedCouponSnap.getString("customerId") != customer?.id ||
                        !RepeatVisitCouponPolicy.canRedeem(
                            usedAtPresent = redeemedCouponSnap.getTimestamp("usedAt") != null,
                            expiresAtEpochMs = expiryEpochMs.takeIf { it > 0L },
                            nowEpochMs = System.currentTimeMillis()
                        ) ||
                        couponPercent !in 1L..100L || couponPercent.toInt() != cartDiscountPercent || cartDiscountMinor != 0L
                    ) {
                        throw IllegalStateException("This coupon is expired, already used, or does not match this customer.")
                    }
                }

                // 4. Write stock deductions & movements
                for ((item, deductedUnits, pair) in productSnaps) {
                    val (ref, snap) = pair
                    if (snap.getString("itemType")?.equals("SERVICE", ignoreCase = true) == true) continue
                    val prevQty = snap.getLong("stockQty") ?: 0L
                    val newQty = Math.subtractExact(prevQty, deductedUnits)
                    tx.update(
                        ref,
                        mapOf(
                            "stockQty" to newQty,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        bizRef.collection("stock_movements").document(newDocId("mov")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to item.productId,
                            "productName" to item.name.take(160),
                            "branchId" to branchId,
                            "warehouseId" to (snap.getString("warehouseId") ?: ""),
                            "targetBranchId" to "",
                            "type" to "SALE",
                            "quantityDelta" to -deductedUnits,
                            "previousQty" to prevQty,
                            "newQty" to newQty,
                            "reason" to (if (newQty < 0L) "POS Sale $receiptNumber (Negative stock allowed)" else "POS Sale $receiptNumber"),
                            "referenceId" to saleId,
                            "batchNumber" to (snap.getString("batchNumber") ?: ""),
                            "performedByUid" to uid,
                            "performedByName" to cashierName.take(100),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // 5. Update customer credit & loyalty
                if (customerRef != null && customerSnap != null && customerSnap.exists()) {
                    val creditCharge = creditDueMinor
                    val curBalance = customerSnap.getLong("outstandingBalanceMinor") ?: 0L
                    val creditLimit = customerSnap.getLong("creditLimitMinor") ?: 0L
                    val creditEligible = customerSnap.getBoolean("creditEligible") ?: true
                    val custStatus = customerSnap.getString("status") ?: "ACTIVE"
                    val newBalance = curBalance + creditCharge
                    if (!managerPinOverrideAuthorized && creditCharge > 0L) {
                        if (!creditEligible) {
                            throw IllegalStateException("Customer is not eligible for credit. Manager PIN override required.")
                        }
                        if (custStatus.equals("ON_HOLD", ignoreCase = true) || custStatus.equals("SUSPENDED", ignoreCase = true)) {
                            throw IllegalStateException("Customer credit account is $custStatus. Manager PIN override required.")
                        }
                        if (newBalance > creditLimit) {
                            throw IllegalStateException("Customer credit limit exceeded ($newBalance > $creditLimit).")
                        }
                    }
                    val curLoyalty = customerSnap.getLong("loyaltyPoints") ?: 0L
                    val redeemPts = loyaltyPointsRedeemed.coerceAtLeast(0L)
                    if (redeemPts > curLoyalty) {
                        throw IllegalStateException("Customer only has $curLoyalty loyalty points available.")
                    }
                    val earnedPoints = (totals.totalMinor / 1000L).coerceAtLeast(1L)
                    val curSpent = customerSnap.getLong("totalSpentMinor") ?: 0L
                    tx.update(
                        customerRef,
                        mapOf(
                            "outstandingBalanceMinor" to newBalance,
                            "loyaltyPoints" to (curLoyalty - redeemPts + earnedPoints).coerceAtLeast(0L),
                            "totalSpentMinor" to (curSpent + totals.totalMinor),
                            "lastPurchaseEpochMs" to System.currentTimeMillis(),
                            "visitCount" to nextVisitCount,
                            "visitCountInitialized" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // 6. Update cash session
                if (sessionRef != null && sessionSnap != null && sessionSnap.exists() && sessionSnap.getString("status") == "OPEN") {
                    val curSales = sessionSnap.getLong("cashSalesMinor") ?: 0L
                    val openBal = sessionSnap.getLong("openingBalanceMinor") ?: 0L
                    val cashIn = sessionSnap.getLong("cashInMinor") ?: 0L
                    val cashOut = sessionSnap.getLong("cashOutMinor") ?: 0L
                    val updatedCashSales = curSales + cashPaidMinor.coerceAtLeast(0L)
                    tx.update(
                        sessionRef,
                        mapOf(
                            "cashSalesMinor" to updatedCashSales,
                            "expectedClosingMinor" to (openBal + updatedCashSales + cashIn - cashOut),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // 6b. Atomically close converted quotation / sale document / online store order if applicable
                if (quoteRef != null && quoteSnap != null && quoteSnap.exists() && quoteSnap.getString("status") == "QUOTATION") {
                    tx.update(
                        quoteRef,
                        mapOf(
                            "status" to "CANCELLED",
                            "notes" to "Converted to sale $receiptNumber".take(300),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (saleDocRef != null && saleDocSnap != null && saleDocSnap.exists()) {
                    tx.update(
                        saleDocRef,
                        mapOf(
                            "status" to "CONVERTED",
                            "convertedSaleId" to saleId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (storeOrderRef != null && storeOrderSnap != null && storeOrderSnap.exists()) {
                    tx.update(
                        storeOrderRef,
                        mapOf(
                            "status" to "CONVERTED",
                            "convertedSaleId" to saleId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // 7. Write Sale document
                val resolvedDiscountAuthor = discountAppliedBy.ifBlank {
                    if (totals.totalDiscountMinor > 0L) cashierName else ""
                }
                val serviceProductIds = productSnaps.mapNotNull { (item, _, pair) ->
                    item.productId.takeIf {
                        pair.second.getString("itemType")?.equals("SERVICE", ignoreCase = true) == true
                    }
                }.toSet()
                val itemMaps = cartItems.map { ci ->
                    mapOf(
                        "productId" to ci.productId,
                        "isService" to (ci.isService || ci.productId in serviceProductIds),
                        "name" to ci.name,
                        "sku" to ci.sku,
                        "barcode" to ci.barcode,
                        "qty" to ci.effectiveStockUnitsForDeduction,
                        "qtyDecimal" to ci.effectiveQty.stripTrailingZeros().toPlainString(),
                        "unitPriceMinor" to ci.unitPriceMinor,
                        "originalUnitPriceMinor" to ci.originalUnitPriceMinor,
                        "isPriceOverridden" to ci.isPriceOverridden,
                        "unitCostMinor" to ci.unitCostMinor,
                        "lineDiscountMinor" to ci.effectiveLineDiscountMinor,
                        "lineDiscountPercent" to ci.lineDiscountPercent,
                        "discountAppliedBy" to ci.discountAppliedBy.ifBlank { resolvedDiscountAuthor },
                        "taxRateBps" to ci.taxRateBps,
                        "taxCalculationType" to ci.taxCalculationType.name,
                        "fixedTaxMinorPerUnit" to ci.fixedTaxMinorPerUnit,
                        "taxEnabled" to ci.taxEnabled,
                        "netLineMinor" to ci.netLineMinor
                    )
                }
                tx.set(
                    saleRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "receiptNumber" to receiptNumber,
                        "invoicePrefix" to activePrefix,
                        "idempotencyKey" to idempotencyKey,
                        "requestFingerprint" to requestFingerprint,
                        "branchId" to branchId,
                        "cashierUid" to uid,
                        "cashierName" to cashierName.take(100),
                        "customerId" to (customer?.id ?: ""),
                        "customerName" to walkInCustomerName.trim().ifBlank { customer?.name ?: "Walk-in Customer" }.take(120),
                        "customerPhone" to PhoneNormalizer.toE164Tz(walkInCustomerPhone).orEmpty(),
                        "repeatVisitCouponCode" to if (shouldIssueRepeatCoupon) repeatCouponCandidate else "",
                        "status" to "COMPLETED",
                        "paymentStatus" to resolvedPaymentStatus,
                        "dueDateIso" to dueDateIso.trim().take(32),
                        "reminderAtEpochMs" to reminderAtEpochMs.coerceAtLeast(0L),
                        "taxEnabled" to taxEnabled,
                        "subtotalMinor" to totals.subtotalMinor,
                        "discountMinor" to totals.totalDiscountMinor,
                        "discountAppliedBy" to resolvedDiscountAuthor.take(100),
                        "promoCode" to normalizedPromoCode,
                        "discountSource" to discountSource,
                        "taxMinor" to totals.taxMinor,
                        "additionalChargeLabel" to totals.additionalChargeLabel.take(100),
                        "additionalChargeMinor" to totals.additionalChargeMinor,
                        "roundOffMinor" to totals.roundOffMinor,
                        "totalMinor" to totals.totalMinor,
                        "paidMinor" to actualPaidMinor,
                        "dueAmountMinor" to creditDueMinor,
                        "balanceDueMinor" to creditDueMinor,
                        "balanceMinor" to creditDueMinor,
                        "changeDueMinor" to paymentResult.changeDueMinor,
                        "refundedMinor" to 0L,
                        "costOfGoodsMinor" to totals.costOfGoodsMinor,
                        "paymentSummary" to paymentSummary.take(200),
                        "syncStatus" to "SYNCHRONIZED",
                        "items" to itemMaps,
                        "notes" to notes.take(300),
                        "prescriptionRef" to prescriptionRef.take(120),
                        "tableName" to tableName.take(80),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                redeemedCouponRef?.let { ref ->
                    tx.update(
                        ref,
                        mapOf(
                            "usedAt" to FieldValue.serverTimestamp(),
                            "usedBySaleId" to saleId
                        )
                    )
                }
                newCouponRef?.let { ref ->
                    val validityDays = business.couponValidityDays.coerceIn(1L, 3650L)
                    val expiresAt = Timestamp(java.util.Date(System.currentTimeMillis() + validityDays * 86_400_000L))
                    tx.set(
                        ref,
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "customerId" to customer?.id.orEmpty(),
                            "code" to repeatCouponCandidate,
                            "percent" to business.repeatVisitCouponPercent.coerceIn(1L, 100L),
                            "issuedVisitCount" to nextVisitCount,
                            "issuedBySaleId" to saleId,
                            "expiresAt" to expiresAt,
                            "usedAt" to null,
                            "usedBySaleId" to "",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // 8. Write PaymentRecords
                paymentInitiations.forEach { (_, init) ->
                    tx.set(
                        bizRef.collection("payments").document(newDocId("pay")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "saleId" to saleId,
                            "receiptNumber" to receiptNumber,
                            "method" to init.method.name,
                            "amountMinor" to init.amountMinor,
                            "status" to init.status,
                            "providerRef" to init.providerRef,
                            "providerTxId" to "",
                            "gatewayConfigured" to init.gatewayConfigured,
                            "isOfflineRecorded" to false,
                            "branchId" to branchId,
                            "cashierUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // 9. Post balanced Double-Entry Journal Entry (TOTAL DEBITS == TOTAL CREDITS)
                val journal = AccountingEngine.buildSaleJournal(
                    saleId = saleId,
                    receiptNumber = receiptNumber,
                    totals = totals,
                    payments = payments
                )
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "cashSessionId" to (if (sessionSnap?.exists() == true && sessionSnap.getString("status") == "OPEN") sessionRef?.id.orEmpty() else ""),
                        "entryNumber" to journal.entryNumber,
                        "sourceType" to journal.sourceType,
                        "sourceId" to journal.sourceId,
                        "description" to journal.description,
                        "totalDebitMinor" to journal.totalDebitMinor,
                        "totalCreditMinor" to journal.totalCreditMinor,
                        "lines" to journal.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                // 10. Write AuditLog (including discount / PIN override / price override provenance)
                val overrideFlag = if (managerPinOverrideAuthorized) " | PIN_OVERRIDE_APPROVED" else ""
                val discFlag = if (totals.totalDiscountMinor > 0L) " | discount=${totals.totalDiscountMinor} by=$resolvedDiscountAuthor" else ""
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, cashierName, cashierRole,
                        "COMPLETE_SALE", "SALE", saleId,
                        "Completed $receiptNumber total=${totals.totalMinor} ($paymentSummary)$discFlag$overrideFlag",
                        branchId
                    )
                )

                Triple(receiptNumber, false, if (shouldIssueRepeatCoupon) repeatCouponCandidate else "")
            }.await()
            val committedReceipt = committedResult.first
            val wasReplay = committedResult.second
            val issuedRepeatCouponCode = committedResult.third

            enqueueAutomationOutbox(
                event = PosDomainEvent(
                    eventType = AutomationEventTypes.SALE_COMPLETED,
                    organizationId = business.id,
                    branchId = branchId,
                    correlationId = "sale_completed_$idempotencyKey",
                    idempotencyKey = idempotencyKey,
                    entityType = "SALE",
                    entityId = saleId,
                    minimalPayload = mapOf(
                        "receiptNumber" to committedReceipt,
                        "totalMinor" to totals.totalMinor.toString(),
                        "taxMinor" to totals.taxMinor.toString(),
                        "currencyCode" to business.currency,
                        "paymentSummary" to paymentSummary,
                        "offlineMode" to "false"
                    )
                ),
                webhookSlug = "upos-sale-completed"
            )

            Result.success(
                SaleSubmissionResult.Synchronized(
                    saleId,
                    committedReceipt,
                    isReplay = wasReplay,
                    repeatVisitCouponCode = issuedRepeatCouponCode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFunctionsException) {
            if (normalizedPromoCode.isNotBlank() && !isRepeatVisitCoupon) releasePromoReservation(business.id, saleId, normalizedPromoCode)
            if (configuredPromo?.maxUses?.let { it > 0L } == true) {
                Result.failure(IllegalStateException("Capped promo codes can only be redeemed while online."))
            } else if (e.code == FirebaseFunctionsException.Code.UNAVAILABLE ||
                e.code == FirebaseFunctionsException.Code.DEADLINE_EXCEEDED
            ) {
                queueSaleOffline(
                    business = business,
                    branchId = branchId,
                    cashierUid = uid,
                    cashierName = cashierName,
                    customer = customer,
                    walkInCustomerName = walkInCustomerName,
                    walkInCustomerPhone = walkInCustomerPhone,
                    cartItems = cartItems,
                    totals = totals,
                    cartDiscountMinor = cartDiscountMinor,
                    cartDiscountPercent = cartDiscountPercent,
                    paidMinor = actualPaidMinor,
                    balanceMinor = creditDueMinor,
                    payments = payments,
                    idempotencyKey = idempotencyKey,
                    requestedReceiptNumber = receiptNumber,
                    notes = notes,
                    prescriptionRef = prescriptionRef,
                    tableName = tableName,
                    reason = "Promo service unavailable (${e.code.name})",
                    promoCode = normalizedPromoCode,
                    discountSource = discountSource,
                    dueDateIso = dueDateIso.trim().take(32),
                    cashSessionId = activeCashSessionId.orEmpty().trim()
                )
            } else {
                Result.failure(e)
            }
        } catch (e: FirebaseFirestoreException) {
            if (normalizedPromoCode.isNotBlank() && !isRepeatVisitCoupon) releasePromoReservation(business.id, saleId, normalizedPromoCode)
            if ((isRepeatVisitCoupon || configuredPromo?.maxUses?.let { it > 0L } == true) &&
                (e.code == FirebaseFirestoreException.Code.UNAVAILABLE || e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
            ) {
                Result.failure(IllegalStateException("A capped or repeat-visit coupon cannot be redeemed while offline. No sale was queued."))
            } else if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                queueSaleOffline(
                    business = business,
                    branchId = branchId,
                    cashierUid = uid,
                    cashierName = cashierName,
                    customer = customer,
                    walkInCustomerName = walkInCustomerName,
                    walkInCustomerPhone = walkInCustomerPhone,
                    cartItems = cartItems,
                    totals = totals,
                    cartDiscountMinor = cartDiscountMinor,
                    cartDiscountPercent = cartDiscountPercent,
                    paidMinor = actualPaidMinor,
                    balanceMinor = creditDueMinor,
                    payments = payments,
                    idempotencyKey = idempotencyKey,
                    requestedReceiptNumber = receiptNumber,
                    notes = notes,
                    prescriptionRef = prescriptionRef,
                    tableName = tableName,
                    reason = "Network unavailable (${e.code.name})",
                    promoCode = normalizedPromoCode,
                    discountSource = discountSource,
                    dueDateIso = dueDateIso.trim().take(32),
                    cashSessionId = activeCashSessionId.orEmpty().trim()
                )
            } else {
                handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/sales")
                Result.failure(e)
            }
        } catch (e: Exception) {
            if (normalizedPromoCode.isNotBlank() && !isRepeatVisitCoupon) releasePromoReservation(business.id, saleId, normalizedPromoCode)
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/sales")
            Result.failure(e)
        }
    }

    private suspend fun releasePromoReservation(businessId: String, saleId: String, promoCode: String) {
        runCatching {
            FirebaseFunctions.getInstance("us-central1")
                .getHttpsCallable("releasePromoUse")
                .call(mapOf("businessId" to businessId, "promoCode" to promoCode, "saleId" to saleId))
                .await()
        }
    }

    private suspend fun queueSaleOffline(
        business: Business,
        branchId: String,
        cashierUid: String,
        cashierName: String,
        customer: Customer?,
        walkInCustomerName: String = "",
        walkInCustomerPhone: String = "",
        cartItems: List<CartItem>,
        totals: space.altavox.domain.finance.SaleTotals,
        cartDiscountMinor: Long,
        cartDiscountPercent: Int,
        paidMinor: Long,
        balanceMinor: Long,
        payments: List<SplitPaymentEntry>,
        idempotencyKey: String,
        requestedReceiptNumber: String,
        notes: String,
        prescriptionRef: String,
        tableName: String,
        reason: String,
        discountAppliedBy: String = "",
        promoCode: String = "",
        discountSource: String = "NONE",
        dueDateIso: String = "",
        cashSessionId: String = ""
    ): Result<SaleSubmissionResult> {
        val database = localDb
            ?: return Result.failure(IllegalStateException("Offline database unavailable"))
        val dao = database.offlineSaleQueueDao()
        val productDao = database.productCacheDao()

        // Provisional offline numbers keep the "OFF-" prefix so sync can replace them
        // with the authoritative server sequence.
        val offlineFinancialYear = FinancialYear.labelFor(System.currentTimeMillis())
        val offlineSequence = database.documentSequenceDao().allocateNext(
            businessId = business.id,
            branchId = branchId,
            documentType = DocumentType.OFFLINE_SALE.key,
            financialYear = offlineFinancialYear,
            prefix = DocumentType.OFFLINE_SALE.defaultPrefix
        )
        val receiptNumber = if (requestedReceiptNumber.startsWith("OFF-")) {
            DocumentNumberFormatter.format(
                prefix = DocumentType.OFFLINE_SALE.defaultPrefix,
                branchCode = branchId.takeLast(4),
                financialYear = offlineFinancialYear,
                sequence = offlineSequence
            )
        } else {
            requestedReceiptNumber
        }

        // Legacy local_room_ products have no tenant/branch identity. Do not sell them
        // offline until they are migrated into the active business stock cache.
        if (cartItems.any { it.productId.startsWith("local_room_") }) {
            return Result.failure(
                IllegalStateException(
                    "This local-only product is not linked to the active business and branch. " +
                        "Sync or assign it to the current inventory before offline checkout."
                )
            )
        }

        if (cartItems.any { it.effectiveStockUnitsForDeduction <= 0L }) {
            return Result.failure(IllegalArgumentException("Offline sale quantities must be greater than zero."))
        }

        val itemsArr = JSONArray().apply {
            cartItems.forEach { ci ->
                put(JSONObject().apply {
                    put("lineId", ci.lineId)
                    put("productId", ci.productId)
                    put("name", ci.name)
                    put("sku", ci.sku)
                    put("barcode", ci.barcode)
                    put("unit", ci.unit)
                    put("isService", ci.isService)
                    put("qty", ci.effectiveStockUnitsForDeduction)
                    put("fractionalQty", ci.fractionalQty?.stripTrailingZeros()?.toPlainString() ?: "")
                    put("unitCostMinor", ci.unitCostMinor)
                    put("unitPriceMinor", ci.unitPriceMinor)
                    put("originalUnitPriceMinor", ci.originalUnitPriceMinor)
                    put("isPriceOverridden", ci.isPriceOverridden)
                    put("lineDiscountMinor", ci.lineDiscountMinor)
                    put("lineDiscountPercent", ci.lineDiscountPercent)
                    put("discountAppliedBy", ci.discountAppliedBy.ifBlank { discountAppliedBy })
                    put("taxRateBps", ci.taxRateBps)
                    put("taxCalculationType", ci.taxCalculationType.name)
                    put("fixedTaxMinorPerUnit", ci.fixedTaxMinorPerUnit)
                    put("taxEnabled", ci.taxEnabled)
                })
            }
        }
        val payArr = JSONArray().apply {
            payments.forEach { p ->
                put(JSONObject().apply {
                    put("method", p.method.name)
                    put("amountMinor", p.amountMinor)
                    put("reference", p.reference)
                })
            }
        }

        val requiresReconciliation = payments.any {
            it.method.isMobileMoney ||
                it.method == PaymentMethod.BANK_TRANSFER ||
                it.method == PaymentMethod.CARD ||
                it.method == PaymentMethod.CUSTOMER_CREDIT
        }
        val requestFingerprint = saleRequestFingerprint(
            businessId = business.id,
            branchId = branchId,
            cashierUid = cashierUid,
            customer = customer,
            cartItems = cartItems,
            totals = totals,
            cartDiscountMinor = cartDiscountMinor,
            cartDiscountPercent = cartDiscountPercent,
            payments = payments,
            notes = notes,
            prescriptionRef = prescriptionRef,
            tableName = tableName,
            promoCode = promoCode.trim().uppercase(),
            discountSource = discountSource,
            walkInCustomerName = walkInCustomerName,
            walkInCustomerPhone = walkInCustomerPhone
        )
        val localId = newDocId("loc")
        val queueEntry = OfflineSaleQueueEntity(
            localId = localId,
            businessId = business.id,
            branchId = branchId,
            receiptNumber = receiptNumber,
            idempotencyKey = idempotencyKey,
            transactionId = idempotencyKey,
            terminalId = "POS-01",
            localSequence = offlineSequence,
            payloadVersion = 2,
            cashierUid = cashierUid,
            cashierName = cashierName,
            customerId = customer?.id ?: "",
            customerName = walkInCustomerName.trim().ifBlank { customer?.name ?: "Walk-in Customer" },
            customerPhone = PhoneNormalizer.toE164Tz(walkInCustomerPhone).orEmpty(),
            subtotalMinor = totals.subtotalMinor,
            discountMinor = totals.totalDiscountMinor,
            cartDiscountMinor = cartDiscountMinor,
            cartDiscountPercent = cartDiscountPercent,
            promoCode = promoCode.trim().uppercase(),
            discountSource = discountSource,
            taxMinor = totals.taxMinor,
            dueDateIso = dueDateIso.trim().take(32),
            totalMinor = totals.totalMinor,
            paidMinor = paidMinor,
            balanceMinor = balanceMinor,
            costOfGoodsMinor = totals.costOfGoodsMinor,
            paymentSummary = payments.joinToString(" + ") { it.method.label },
            itemsJson = itemsArr.toString(),
            paymentsJson = payArr.toString(),
            notes = notes.take(300),
            prescriptionRef = prescriptionRef.take(120),
            tableName = tableName.take(80),
            syncStatus = OfflineSyncStates.QUEUED,
            lastError = if (requiresReconciliation) {
                "External payment or customer credit requires provider/manual reconciliation"
            } else {
                reason
            },
            requestFingerprint = requestFingerprint,
            cashSessionId = cashSessionId.trim().take(128)
        )

        return try {
            // Stock reservation and queue persistence are one local transaction.
            // A missing cache row, wrong branch, quarantined item or insufficient stock
            // rolls back the entire queue write.
            val (persistedQueueEntry, created) = database.withTransaction {
                val existing = dao.findByIdempotencyKey(business.id, idempotencyKey)
                if (existing != null) {
                    if (existing.requestFingerprint.isBlank() ||
                        existing.requestFingerprint != requestFingerprint
                    ) {
                        throw IllegalStateException(
                            "Offline sale idempotency key was reused for a different checkout request."
                        )
                    }
                    existing to false
                } else {
                    cartItems.forEach { item ->
                        if (item.isService) return@forEach
                        val deductUnits = item.effectiveStockUnitsForDeduction
                        val updatedRows = if (business.allowNegativeStock) {
                            productDao.decrementLocalStockAllowNegative(
                                businessId = business.id,
                                branchId = branchId,
                                productId = item.productId,
                                qty = deductUnits
                            )
                        } else {
                            productDao.decrementLocalStock(
                                businessId = business.id,
                                branchId = branchId,
                                productId = item.productId,
                                qty = deductUnits
                            )
                        }
                        if (updatedRows != 1) {
                            throw IllegalStateException(
                                "Offline stock unavailable for ${item.name} in the active branch. " +
                                    "Refresh inventory or resolve quarantine/stock conflicts before checkout."
                            )
                        }
                    }
                    if (customer != null && balanceMinor > 0L) {
                        database.customerCacheDao().adjustLocalBalance(
                            customerId = customer.id,
                            businessId = business.id,
                            deltaMinor = balanceMinor
                        )
                    }
                    dao.upsert(queueEntry)
                    queueEntry to true
                }
            }

            if (created) {
                enqueueAutomationOutbox(
                    event = PosDomainEvent(
                    eventType = AutomationEventTypes.SALE_QUEUED_OFFLINE,
                    organizationId = business.id,
                    branchId = branchId,
                    correlationId = "sale_offline_$idempotencyKey",
                    idempotencyKey = idempotencyKey,
                    entityType = "OFFLINE_SALE_QUEUE",
                    entityId = localId,
                    minimalPayload = mapOf(
                        "receiptNumber" to receiptNumber,
                        "totalMinor" to totals.totalMinor.toString(),
                        "taxMinor" to totals.taxMinor.toString(),
                        "currencyCode" to business.currency,
                        "paymentMethods" to payments.joinToString(",") { it.method.name },
                        "requiresReconciliation" to requiresReconciliation.toString(),
                        "offlineMode" to "true"
                    )
                    ),
                    webhookSlug = "upos-sale-queued-offline"
                )
            }

            Result.success(
                SaleSubmissionResult.QueuedOffline(
                    localId = persistedQueueEntry.localId,
                    receiptNumber = persistedQueueEntry.receiptNumber,
                    reason = if (created) reason else persistedQueueEntry.lastError,
                    isReplay = !created
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncPendingOfflineSales(
        business: Business,
        cashierName: String,
        cashierRole: String
    ): SyncRunSummary = offlineSaleSyncMutex.withLock {
        val queueDao = localDb?.offlineSaleQueueDao() ?: return@withLock SyncRunSummary(0, 0, 0)
        val pending = queueDao.getPendingItems(business.id)
        if (pending.isEmpty()) return@withLock SyncRunSummary(0, 0, 0)
        var synced = 0
        var failed = 0
        var reconciliation = 0

        val uid = runCatching { requireUserId() }.getOrDefault("")
        val salePrefix = business.prefixFor("SALE")
        val seqDao = localDb?.documentSequenceDao()
        val syncSeqYear = FinancialYear.labelFor(System.currentTimeMillis())
        val syncSeqDocType = "SALE_SYNC_SEQ_${salePrefix.uppercase(java.util.Locale.ROOT).take(12)}"
        val localNext = runCatching {
            seqDao?.find(business.id, "ALL", syncSeqDocType, syncSeqYear)?.nextNumber ?: 1L
        }.getOrDefault(1L)
        val localFloor = (localNext - 1L).coerceAtLeast(0L)
        var nextInvoiceSeq = try {
            val existingDocs = if (uid.isNotBlank()) {
                db.collection("businesses").document(business.id)
                    .collection("sales")
                    .whereArrayContains("memberUids", uid)
                    .whereGreaterThanOrEqualTo("receiptNumber", OfflineSaleReceiptSequencer.prefixLowerBound(salePrefix))
                    .whereLessThan("receiptNumber", OfflineSaleReceiptSequencer.prefixUpperBound(salePrefix))
                    .orderBy("receiptNumber", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(OfflineSaleReceiptSequencer.REMOTE_SCAN_LIMIT)
                    .get()
                    .await()
                    .documents
            } else {
                emptyList()
            }
            OfflineSaleReceiptSequencer.computeNextSequence(
                existingReceipts = existingDocs.mapNotNull { it.getString("receiptNumber") },
                prefix = salePrefix,
                localFloor = localFloor
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                val allocated = runCatching {
                    seqDao?.allocateNext(business.id, "ALL", syncSeqDocType, syncSeqYear, salePrefix)
                }.getOrNull() ?: 1L
                if (localFloor > 0L) {
                    maxOf(allocated, localFloor + 1L)
                } else {
                    maxOf(allocated, (System.currentTimeMillis() % 900_000L) + 1L)
                }
            } else if (localFloor > 0L) {
                localFloor + 1L
            } else {
                (System.currentTimeMillis() % 900_000L) + 1L
            }
        } catch (_: Exception) {
            if (localFloor > 0L) localFloor + 1L else (System.currentTimeMillis() % 900_000L) + 1L
        }

        val acceptNegativeOnSync = business.offlineConflictPolicy == "ACCEPT_NEGATIVE"

        for (entry in pending) {
            try {
                val items = parseCartItemsJson(entry.itemsJson)
                val payments = parsePaymentsJson(entry.paymentsJson)
                val customer = if (entry.customerId.isNotBlank()) {
                    Customer(id = entry.customerId, name = entry.customerName)
                } else null

                val hasUnverifiedExternalPayment = payments.any {
                    (it.method.isMobileMoney ||
                        it.method == PaymentMethod.BANK_TRANSFER ||
                        it.method == PaymentMethod.CARD) && it.reference.isBlank()
                }
                val isProvisionalReceipt = entry.receiptNumber.startsWith("OFF-")
                val serverReceiptNumber = if (isProvisionalReceipt) {
                    val assigned = "$salePrefix-${nextInvoiceSeq.toString().padStart(6, '0')}"
                    nextInvoiceSeq += 1L
                    assigned
                } else {
                    entry.receiptNumber
                }
                val syncNote = listOfNotNull(
                    entry.notes.takeIf { it.isNotBlank() },
                    "Synced from offline queue (${entry.receiptNumber} / ${entry.localId})",
                    entry.cashSessionId.takeIf { it.isNotBlank() }?.let { "origSession=$it" }
                ).joinToString(" | ")
                val result = completeSaleAtomic(
                    business = business,
                    branchId = entry.branchId,
                    cashierName = entry.cashierName.ifBlank { cashierName },
                    cashierRole = cashierRole,
                    customer = customer,
                    walkInCustomerName = entry.customerName,
                    walkInCustomerPhone = entry.customerPhone,
                    cartItems = items,
                    cartDiscountMinor = entry.cartDiscountMinor,
                    cartDiscountPercent = entry.cartDiscountPercent,
                    payments = payments,
                    activeCashSessionId = entry.cashSessionId.takeIf { it.isNotBlank() },
                    idempotencyKey = entry.idempotencyKey,
                    notes = syncNote,
                    isOfflineMode = false,
                    receiptNumberOverride = serverReceiptNumber,
                    dueDateIso = entry.dueDateIso,
                    prescriptionRef = entry.prescriptionRef,
                    tableName = entry.tableName,
                    promoCode = entry.promoCode,
                    discountSource = entry.discountSource,
                    // Never auto-authorize offline replays: credit limits, account holds, and RBAC
                    // must be validated online against authoritative state; rejections route to review.
                    managerPinOverrideAuthorized = false,
                    acceptNegativeConflict = acceptNegativeOnSync
                )

                if (result.isSuccess) {
                    val committedReceipt = (result.getOrNull() as? SaleSubmissionResult.Synchronized)?.receiptNumber
                        ?: serverReceiptNumber
                    if (isProvisionalReceipt) {
                        runCatching {
                            seqDao?.advanceTo(business.id, "ALL", syncSeqDocType, syncSeqYear, salePrefix, nextInvoiceSeq)
                        }
                    }
                    queueDao.markSynchronized(entry.localId, committedReceipt, entry.retryCount + 1)
                    synced++
                } else {
                    val msg = result.exceptionOrNull()?.message ?: "Conflict during sync"
                    val requiresReconciliation = OfflineSaleSyncPolicy.requiresReconciliation(
                        errorMessage = msg,
                        hasUnverifiedExternalPayment = hasUnverifiedExternalPayment
                    )
                    val nextStatus = if (requiresReconciliation) {
                        OfflineSaleSyncPolicy.STATUS_RECONCILIATION_REQUIRED
                    } else {
                        "FAILED"
                    }
                    val nextAttemptMs = if (requiresReconciliation) 0L else {
                        OutboxBackoff.nextAttemptEpochMs(entry.retryCount + 1, System.currentTimeMillis())
                    }
                    queueDao.updateSyncStateWithBackoff(
                        entry.localId,
                        business.id,
                        nextStatus,
                        entry.retryCount + 1,
                        msg,
                        nextAttemptMs
                    )
                    if (requiresReconciliation) reconciliation++ else failed++
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val nextAttemptMs = OutboxBackoff.nextAttemptEpochMs(entry.retryCount + 1, System.currentTimeMillis())
                queueDao.updateSyncStateWithBackoff(
                    entry.localId,
                    business.id,
                    "FAILED",
                    entry.retryCount + 1,
                    e.message ?: "Sync error",
                    nextAttemptMs
                )
                failed++
            }
        }
        SyncRunSummary(synced, failed, reconciliation)
    }

    suspend fun requeueOfflineSale(localId: String, businessId: String): Result<Unit> = runCatching {
        val queueDao = localDb?.offlineSaleQueueDao()
            ?: throw IllegalStateException("Local offline database is not initialized.")
        require(businessId.isNotBlank()) { "An active business is required to retry an offline sale." }
        val updated = queueDao.requeueForRetry(localId, businessId)
        check(updated == 1) {
            "This sale is not eligible for retry in the active business. Reconcile uncertain payments or stock conflicts first."
        }
    }

    suspend fun dismissOfflineQueueItem(localId: String, businessId: String): Result<Unit> = runCatching {
        val queueDao = localDb?.offlineSaleQueueDao()
            ?: throw IllegalStateException("Local offline database is not initialized.")
        require(businessId.isNotBlank()) { "An active business is required to clear an offline sale." }
        val deleted = queueDao.dismissResolvedItem(localId, businessId)
        check(deleted == 1) {
            "This sale is unresolved or does not belong to the active business, so it was retained."
        }
    }

    suspend fun parkCartLocally(
        businessId: String,
        branchId: String,
        customer: Customer?,
        cartItems: List<CartItem>,
        discountMinor: Long,
        discountPercent: Int,
        note: String,
        cashierUid: String = "",
        cashierName: String = "",
        taxEnabled: Boolean = true,
        additionalChargeLabel: String = "",
        additionalChargeMinor: Long = 0L,
        roundOffStepMinor: Long = 0L,
        totalMinor: Long = 0L,
        stockReserved: Boolean = false
    ) {
        val dao = localDb?.parkedCartDao() ?: return
        val itemsArr = JSONArray().apply {
            cartItems.forEach { ci ->
                put(JSONObject().apply {
                    put("lineId", ci.lineId)
                    put("productId", ci.productId)
                    put("name", ci.name)
                    put("sku", ci.sku)
                    put("barcode", ci.barcode)
                    put("unit", ci.unit)
                    put("qty", ci.qty)
                    put("fractionalQty", ci.fractionalQty?.stripTrailingZeros()?.toPlainString() ?: "")
                    put("availableStock", ci.availableStock)
                    put("unitCostMinor", ci.unitCostMinor)
                    put("unitPriceMinor", ci.unitPriceMinor)
                    put("originalUnitPriceMinor", ci.originalUnitPriceMinor)
                    put("isPriceOverridden", ci.isPriceOverridden)
                    put("lineDiscountMinor", ci.lineDiscountMinor)
                    put("lineDiscountPercent", ci.lineDiscountPercent)
                    put("discountAppliedBy", ci.discountAppliedBy)
                    put("taxRateBps", ci.taxRateBps)
                    put("taxCalculationType", ci.taxCalculationType.name)
                    put("fixedTaxMinorPerUnit", ci.fixedTaxMinorPerUnit)
                    put("taxEnabled", ci.taxEnabled)
                    put("isSecondaryUnit", ci.isSecondaryUnit)
                    put("unitConversionFactor", ci.unitConversionFactor)
                    put("secondaryUnitName", ci.secondaryUnitName)
                    put("isService", ci.isService)
                    put("requiresPrescription", ci.requiresPrescription)
                    put("expiryDateIso", ci.expiryDateIso)
                })
            }
        }
        dao.upsert(
            ParkedCartEntity(
                localId = newDocId("park"),
                businessId = businessId,
                branchId = branchId,
                customerId = customer?.id ?: "",
                customerName = customer?.name ?: "Walk-in Customer",
                discountMinor = discountMinor,
                discountPercent = discountPercent,
                itemsJson = itemsArr.toString(),
                note = note,
                cashierUid = cashierUid,
                cashierName = cashierName,
                taxEnabled = taxEnabled,
                additionalChargeLabel = additionalChargeLabel,
                additionalChargeMinor = additionalChargeMinor,
                roundOffStepMinor = roundOffStepMinor,
                totalMinor = totalMinor,
                itemCount = cartItems.size,
                stockReserved = stockReserved
            )
        )
    }

    suspend fun removeParkedCart(localId: String) {
        localDb?.parkedCartDao()?.deleteById(localId)
    }

    fun parseCartItemsJson(json: String): List<CartItem> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            val prodId = obj.getString("productId")
            val fracStr = obj.optString("fractionalQty", "")
            val fracBd = fracStr.takeIf { it.isNotBlank() }?.toBigDecimalOrNull()
            val price = obj.getLong("unitPriceMinor")
            CartItem(
                productId = prodId,
                name = obj.getString("name"),
                sku = obj.optString("sku", ""),
                unit = obj.optString("unit", "Pcs"),
                qty = obj.getLong("qty"),
                availableStock = obj.optLong("availableStock", obj.getLong("qty")),
                unitCostMinor = obj.optLong("unitCostMinor", 0L),
                unitPriceMinor = price,
                lineDiscountMinor = obj.optLong("lineDiscountMinor", 0L),
                taxRateBps = obj.optLong("taxRateBps", 1800L),
                taxCalculationType = runCatching { TaxCalculationType.valueOf(obj.optString("taxCalculationType", "PERCENTAGE")) }.getOrDefault(TaxCalculationType.PERCENTAGE),
                fixedTaxMinorPerUnit = obj.optLong("fixedTaxMinorPerUnit", 0L),
                taxEnabled = obj.optBoolean("taxEnabled", true),
                isSecondaryUnit = obj.optBoolean("isSecondaryUnit", false),
                unitConversionFactor = obj.optLong("unitConversionFactor", 1L),
                secondaryUnitName = obj.optString("secondaryUnitName", ""),
                isService = obj.optBoolean("isService", false),
                requiresPrescription = obj.optBoolean("requiresPrescription", false),
                expiryDateIso = obj.optString("expiryDateIso", ""),
                barcode = obj.optString("barcode", ""),
                fractionalQty = fracBd,
                lineDiscountPercent = obj.optInt("lineDiscountPercent", 0),
                discountAppliedBy = obj.optString("discountAppliedBy", ""),
                isPriceOverridden = obj.optBoolean("isPriceOverridden", false),
                originalUnitPriceMinor = obj.optLong("originalUnitPriceMinor", price),
                lineId = obj.optString("lineId", prodId).ifBlank { prodId }
            )
        }
    }

    private fun parsePaymentsJson(json: String): List<SplitPaymentEntry> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            SplitPaymentEntry(
                method = PaymentMethod.valueOf(obj.getString("method")),
                amountMinor = obj.getLong("amountMinor"),
                reference = obj.optString("reference", "")
            )
        }
    }

    suspend fun voidSaleAtomic(
        business: Business,
        sale: Sale,
        reason: String,
        actorName: String,
        actorRole: String,
        actorMember: BusinessMember? = null
    ): Result<Unit> {
        val cleanReason = reason.trim().take(240)
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Void reason (at least 3 characters) is required."))
        }
        if (actorMember != null && !RolePermissionMatrix.hasPermission(actorMember, PosPermission.VOID_SALE)) {
            return Result.failure(SecurityException("Permission denied: VOID_SALE required."))
        }
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val saleRef = bizRef.collection("sales").document(sale.id)
            val paymentDocs = bizRef.collection("payments")
                .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
                .documents
                .filter { it.getString("saleId") == sale.id }
            val creditAmountToReverse = paymentDocs
                .filter { it.getString("method") == PaymentMethod.CUSTOMER_CREDIT.name }
                .sumOf { it.getLong("amountMinor") ?: 0L }

            db.runTransaction { tx ->
                val snap = tx.get(saleRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Sale ${sale.receiptNumber} not found.")
                }
                val currentStatus = snap.getString("status").orEmpty()
                if (currentStatus != "COMPLETED") {
                    throw IllegalStateException("Only COMPLETED sales without refunds can be voided (current status: $currentStatus).")
                }
                val authBranchId = snap.getString("branchId") ?: sale.branchId
                val authReceiptNumber = snap.getString("receiptNumber") ?: sale.receiptNumber
                val totalMinor = snap.getLong("totalMinor") ?: sale.totalMinor
                val taxMinor = snap.getLong("taxMinor") ?: sale.taxMinor
                val cogsMinor = snap.getLong("costOfGoodsMinor") ?: sale.costOfGoodsMinor
                val customerId = snap.getString("customerId").orEmpty()

                @Suppress("UNCHECKED_CAST")
                val authItems = (snap.get("items") as? List<Map<String, Any>>) ?: sale.items
                val productReads = authItems.mapNotNull { m ->
                    val pid = m["productId"] as? String ?: return@mapNotNull null
                    if (pid.startsWith("local_room_")) return@mapNotNull null
                    val qty = (m["qty"] as? Number)?.toLong() ?: 0L
                    val name = m["name"] as? String ?: "Item"
                    val pRef = bizRef.collection("products").document(pid)
                    Triple(pRef, qty, name) to tx.get(pRef)
                }
                val custRef = customerId.takeIf { it.isNotBlank() && creditAmountToReverse > 0L }?.let {
                    bizRef.collection("customers").document(it)
                }
                val custSnap = custRef?.let { tx.get(it) }

                tx.update(
                    saleRef,
                    mapOf(
                        "status" to "CANCELLED",
                        "voidReason" to cleanReason,
                        "voidedByUid" to uid,
                        "voidedByName" to actorName.take(100),
                        "notes" to "VOIDED: $cleanReason".take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((triple, prodSnap) in productReads) {
                    val (pRef, qty, name) = triple
                    if (prodSnap.exists() && qty > 0L) {
                        val prevQty = prodSnap.getLong("stockQty") ?: 0L
                        val nextQty = prevQty + qty
                        tx.update(pRef, mapOf("stockQty" to nextQty, "updatedAt" to FieldValue.serverTimestamp()))
                        tx.set(
                            bizRef.collection("stock_movements").document(newDocId("mov")),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "productId" to pRef.id,
                                "productName" to name,
                                "branchId" to authBranchId,
                                "warehouseId" to (prodSnap.getString("warehouseId") ?: ""),
                                "targetBranchId" to "",
                                "type" to "REFUND",
                                "quantityDelta" to qty,
                                "previousQty" to prevQty,
                                "newQty" to nextQty,
                                "reason" to "Voided $authReceiptNumber: $cleanReason".take(240),
                                "referenceId" to sale.id,
                                "batchNumber" to (prodSnap.getString("batchNumber") ?: ""),
                                "performedByUid" to uid,
                                "performedByName" to actorName.take(100),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (custRef != null && custSnap != null && custSnap.exists() && creditAmountToReverse > 0L) {
                    val curBal = custSnap.getLong("outstandingBalanceMinor") ?: 0L
                    tx.update(
                        custRef,
                        mapOf(
                            "outstandingBalanceMinor" to (curBal - creditAmountToReverse).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (totalMinor > 0L) {
                    val (creditCode, creditName) = if (creditAmountToReverse >= totalMinor) {
                        "1200" to "Accounts Receivable"
                    } else if ((snap.getString("paymentSummary") ?: sale.paymentSummary).contains("Cash", ignoreCase = true)) {
                        "1010" to "Cash on Hand & Drawer"
                    } else {
                        "1020" to "Bank & Mobile Money Clearing"
                    }
                    val voidJournal = AccountingEngine.buildRefundJournal(
                        refundId = "void_${sale.id}",
                        receiptNumber = authReceiptNumber,
                        refundAmountMinor = totalMinor,
                        saleTotalMinor = totalMinor,
                        saleTaxMinor = taxMinor,
                        cogsRestoreMinor = cogsMinor,
                        creditAccountCode = creditCode,
                        creditAccountName = creditName
                    )
                    tx.set(
                        bizRef.collection("journal_entries").document(newDocId("jrn")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "branchId" to authBranchId,
                            "entryNumber" to voidJournal.entryNumber,
                            "sourceType" to "REFUND",
                            "sourceId" to voidJournal.sourceId,
                            "description" to "VOID $authReceiptNumber: $cleanReason".take(240),
                            "totalDebitMinor" to voidJournal.totalDebitMinor,
                            "totalCreditMinor" to voidJournal.totalCreditMinor,
                            "lines" to voidJournal.lines,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "VOID_SALE", "SALE", sale.id,
                        "oldStatus=COMPLETED oldTotal=$totalMinor -> newStatus=CANCELLED newTotal=0 reason=$cleanReason",
                        authBranchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/sales/${sale.id}")
            Result.failure(e)
        }
    }

    suspend fun processRefundAtomic(
        business: Business,
        sale: Sale,
        refundAmountMinor: Long,
        reason: String,
        isExchange: Boolean,
        restoreInventory: Boolean,
        actorName: String,
        actorRole: String,
        activeCashSessionId: String? = null,
        idempotencyKey: String = UUID.randomUUID().toString(),
        returnedItems: List<ReturnLineItem> = emptyList()
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(idempotencyKey.isNotBlank()) { "Refund idempotency key is required." }
            require(refundAmountMinor > 0L) { "Refund amount must be greater than zero." }
            val bizRef = db.collection("businesses").document(business.id)
            val saleRef = bizRef.collection("sales").document(sale.id)
            val refundId = "ref_${sanitizeId(idempotencyKey)}"
            val refundRef = bizRef.collection("refunds").document(refundId)
            val normalizedReason = reason.ifBlank { "Customer return" }.take(240)
            require(returnedItems.none { it.returnedQty < 0L }) {
                "Returned quantities cannot be negative."
            }
            val activeReturnLines = returnedItems.filter { it.returnedQty > 0L }
            val effectiveRestoreInventory = restoreInventory ||
                activeReturnLines.any { it.disposition == "SELLABLE" }
            require(
                activeReturnLines.all {
                    it.soldQty > 0L &&
                        it.returnedQty <= it.soldQty &&
                        it.unitPriceMinor >= 0L &&
                        it.unitCostMinor >= 0L &&
                        it.disposition in setOf("SELLABLE", "DAMAGED", "EXPIRED", "NO_RESTOCK")
                }
            ) {
                "Returned item details are invalid."
            }

            val refundCreated = db.runTransaction { tx ->
                val snap = tx.get(saleRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Sale ${sale.receiptNumber} not found.")
                }

                // A repeated request with the same key must not apply stock, cash or ledger effects twice.
                val existingRefund = tx.get(refundRef)
                if (existingRefund.exists()) {
                    val storedReturnItems = existingRefund.get("returnedItems") as? List<*>
                        ?: emptyList<Any>()
                    val sameRequest =
                        existingRefund.getString("businessId") == business.id &&
                            existingRefund.getString("saleId") == sale.id &&
                            existingRefund.getLong("amountMinor") == refundAmountMinor &&
                            existingRefund.getBoolean("isExchange") == isExchange &&
                            existingRefund.getBoolean("restoreInventory") == effectiveRestoreInventory &&
                            existingRefund.getString("reason") == normalizedReason &&
                            storedReturnItems == activeReturnLines.map { it.toMap() }
                    if (!sameRequest) {
                        throw IllegalStateException("Refund idempotency key was reused for a different request.")
                    }
                    return@runTransaction false
                }

                val totalMinor = snap.getLong("totalMinor") ?: 0L
                val taxMinor = snap.getLong("taxMinor") ?: 0L
                val cogsMinor = snap.getLong("costOfGoodsMinor") ?: 0L
                val alreadyRefunded = snap.getLong("refundedMinor") ?: 0L

                if (activeReturnLines.isEmpty() && restoreInventory && (alreadyRefunded > 0L || refundAmountMinor != totalMinor)) {
                    throw IllegalArgumentException(
                        "Select returned item quantities to restore stock on a partial refund, or process a first full-sale refund."
                    )
                }

                val authBranchId = snap.getString("branchId") ?: sale.branchId
                val authReceiptNumber = snap.getString("receiptNumber") ?: sale.receiptNumber
                val authPaymentSummary = snap.getString("paymentSummary") ?: sale.paymentSummary
                val recordedPaymentMethods = authPaymentSummary
                    .split("+")
                    .map { it.trim().uppercase() }
                    .filter { it.isNotBlank() }
                if (recordedPaymentMethods.isEmpty()) {
                    throw IllegalArgumentException(
                        "Refund is blocked because the original sale payment method is missing."
                    )
                }
                if (recordedPaymentMethods.size > 1) {
                    throw IllegalArgumentException(
                        "Refund is blocked for split-payment sales until tender allocation is supported."
                    )
                }
                if (!PosCalculator.isRefundValid(refundAmountMinor, totalMinor, alreadyRefunded)) {
                    throw IllegalStateException("Refund exceeds refundable amount.")
                }

                @Suppress("UNCHECKED_CAST")
                val authItems = (snap.get("items") as? List<Map<String, Any>>) ?: sale.items

                val soldReturnQuantities = mutableMapOf<SaleReturnQuantityKey, Long>()
                for (itemMap in authItems) {
                    val productId = itemMap["productId"] as? String ?: continue
                    if (productId.isBlank()) continue
                    val quantity = (itemMap["qty"] as? Number)?.toLong() ?: 0L
                    val unitPriceMinor = (itemMap["unitPriceMinor"] as? Number)?.toLong() ?: 0L
                    val unitCostMinor = (itemMap["unitCostMinor"] as? Number)?.toLong() ?: 0L
                    if (quantity < 0L || unitPriceMinor < 0L || unitCostMinor < 0L) {
                        throw IllegalStateException("Stored sale item quantities or values are invalid.")
                    }
                    if (quantity > 0L) {
                        val key = SaleReturnQuantityKey(productId, unitPriceMinor, unitCostMinor)
                        soldReturnQuantities[key] = Math.addExact(soldReturnQuantities[key] ?: 0L, quantity)
                    }
                }

                val previousRefundId = snap.getString("lastRefundId").orEmpty()
                val previousCumulativeReturns = when {
                    previousRefundId.isNotBlank() -> {
                        val previousRefund = tx.get(bizRef.collection("refunds").document(previousRefundId))
                        if (!previousRefund.exists() || previousRefund.getString("saleId") != sale.id) {
                            throw IllegalStateException("Refund history is incomplete. Reconcile this sale before processing another refund.")
                        }
                        readCumulativeReturnedItems(previousRefund)
                    }
                    alreadyRefunded == 0L -> emptyMap()
                    else -> null
                }
                val hasReturnInventoryChanges = activeReturnLines.isNotEmpty() || restoreInventory
                if (hasReturnInventoryChanges && previousCumulativeReturns == null) {
                    throw IllegalStateException(
                        "A previous refund does not contain return-quantity history. Reconcile this sale before restoring inventory."
                    )
                }

                previousCumulativeReturns?.forEach { (key, returnedQty) ->
                    val soldQty = soldReturnQuantities[key]
                        ?: throw IllegalStateException("Stored refund history references an item not present in the sale.")
                    if (returnedQty > soldQty) {
                        throw IllegalStateException("Stored refund history exceeds the quantity sold.")
                    }
                }

                val returnQuantitiesToAdd = mutableMapOf<SaleReturnQuantityKey, Long>()
                if (activeReturnLines.isNotEmpty()) {
                    for (line in activeReturnLines) {
                        val key = SaleReturnQuantityKey(line.productId, line.unitPriceMinor, line.unitCostMinor)
                        if (soldReturnQuantities[key] == null) {
                            throw IllegalArgumentException("${line.name} was not included in this sale.")
                        }
                        returnQuantitiesToAdd[key] = Math.addExact(
                            returnQuantitiesToAdd[key] ?: 0L,
                            line.returnedQty
                        )
                    }
                } else if (restoreInventory) {
                    returnQuantitiesToAdd.putAll(soldReturnQuantities)
                }

                returnQuantitiesToAdd.forEach { (key, returnedQty) ->
                    val soldQty = soldReturnQuantities[key]
                        ?: throw IllegalArgumentException("Returned item was not included in this sale.")
                    val previouslyReturned = previousCumulativeReturns?.get(key) ?: 0L
                    if (Math.addExact(previouslyReturned, returnedQty) > soldQty) {
                        throw IllegalArgumentException("Returned quantity exceeds the remaining quantity sold.")
                    }
                }

                val nextCumulativeReturns = previousCumulativeReturns?.toMutableMap()?.apply {
                    returnQuantitiesToAdd.forEach { (key, returnedQty) ->
                        this[key] = Math.addExact(this[key] ?: 0L, returnedQty)
                    }
                }

                val newRefunded = alreadyRefunded + refundAmountMinor
                val newStatus = if (newRefunded >= totalMinor) "REFUNDED" else "PARTIALLY_REFUNDED"

                // Read products first before any writes
                val itemLevelReads = if (activeReturnLines.isNotEmpty()) {
                    activeReturnLines
                        .groupBy { it.productId to it.disposition }
                        .map { (_, lines) ->
                            val line = lines.first()
                            val returnedQty = lines.fold(0L) { total, returnedLine ->
                                Math.addExact(total, returnedLine.returnedQty)
                            }
                            val pRef = bizRef.collection("products").document(line.productId)
                            Triple(line, returnedQty, pRef to tx.get(pRef))
                        }
                } else emptyList()

                val fullBasketReads = if (activeReturnLines.isEmpty() && restoreInventory) {
                    authItems.mapNotNull { itemMap ->
                        if (itemMap["isService"] == true) return@mapNotNull null
                        val pid = itemMap["productId"] as? String ?: return@mapNotNull null
                        val qty = (itemMap["qty"] as? Number)?.toLong() ?: 0L
                        val name = itemMap["name"] as? String ?: "Item"
                        Triple(pid, qty, name)
                    }.groupBy { it.first }.map { (pid, lines) ->
                        val qty = lines.fold(0L) { total, line ->
                            Math.addExact(total, line.second)
                        }
                        val name = lines.first().third
                        val pRef = bizRef.collection("products").document(pid)
                        Triple(pRef, qty, name) to tx.get(pRef)
                    }
                } else emptyList()

                val singleMethod = recordedPaymentMethods.singleOrNull()
                val isCashRefund = singleMethod == PaymentMethod.CASH.name ||
                    singleMethod == PaymentMethod.CASH.label.uppercase()
                val isCreditRefund = singleMethod?.contains("CREDIT") == true
                val sessionRef = activeCashSessionId?.takeIf { it.isNotBlank() && isCashRefund }?.let {
                    bizRef.collection("cash_sessions").document(it)
                }
                val sessionSnap = sessionRef?.let { tx.get(it) }

                tx.update(
                    saleRef,
                    mapOf(
                        "refundedMinor" to newRefunded,
                        "status" to newStatus,
                        "lastRefundId" to refundId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val refundData = mutableMapOf<String, Any>(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "saleId" to sale.id,
                    "receiptNumber" to authReceiptNumber,
                    "branchId" to authBranchId,
                    "processedByUid" to uid,
                    "reason" to normalizedReason,
                    "amountMinor" to refundAmountMinor,
                    "isExchange" to isExchange,
                    "restoreInventory" to effectiveRestoreInventory,
                    "idempotencyKey" to idempotencyKey,
                    "returnedItems" to activeReturnLines.map { it.toMap() },
                    "createdAt" to FieldValue.serverTimestamp()
                )
                nextCumulativeReturns?.let {
                    refundData["cumulativeReturnedItems"] = writeCumulativeReturnedItems(it)
                }
                tx.set(refundRef, refundData)

                if (activeReturnLines.isNotEmpty()) {
                    for ((line, returnedQty, pair) in itemLevelReads) {
                        val (pRef, prodSnap) = pair
                        if (!prodSnap.exists() || returnedQty <= 0L) continue
                        if (prodSnap.getString("itemType")?.equals("SERVICE", ignoreCase = true) == true) continue
                        val prevStock = prodSnap.getLong("stockQty") ?: 0L
                        val prevDamaged = prodSnap.getLong("damagedQty") ?: 0L
                        val prevExpired = prodSnap.getLong("expiredQty") ?: 0L
                        when (line.disposition) {
                            "SELLABLE" -> {
                                val nextStock = Math.addExact(prevStock, returnedQty)
                                tx.update(pRef, mapOf("stockQty" to nextStock, "updatedAt" to FieldValue.serverTimestamp()))
                                tx.set(
                                    bizRef.collection("stock_movements").document(newDocId("mov")),
                                    mapOf(
                                        "businessId" to business.id,
                                        "ownerId" to business.ownerId,
                                        "memberUids" to business.memberUids,
                                        "productId" to pRef.id,
                                        "productName" to line.name.take(160),
                                        "branchId" to authBranchId,
                                        "warehouseId" to (prodSnap.getString("warehouseId") ?: ""),
                                        "targetBranchId" to "",
                                        "type" to "REFUND",
                                        "quantityDelta" to returnedQty,
                                        "previousQty" to prevStock,
                                        "newQty" to nextStock,
                                        "reason" to "Credit Note $authReceiptNumber (Sellable): $normalizedReason".take(240),
                                        "referenceId" to refundId,
                                        "batchNumber" to (prodSnap.getString("batchNumber") ?: ""),
                                        "performedByUid" to uid,
                                        "performedByName" to actorName.take(100),
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                            "DAMAGED" -> {
                                val nextDamaged = Math.addExact(prevDamaged, returnedQty)
                                tx.update(pRef, mapOf("damagedQty" to nextDamaged, "updatedAt" to FieldValue.serverTimestamp()))
                                tx.set(
                                    bizRef.collection("stock_movements").document(newDocId("mov")),
                                    mapOf(
                                        "businessId" to business.id,
                                        "ownerId" to business.ownerId,
                                        "memberUids" to business.memberUids,
                                        "productId" to pRef.id,
                                        "productName" to line.name.take(160),
                                        "branchId" to authBranchId,
                                        "warehouseId" to (prodSnap.getString("warehouseId") ?: ""),
                                        "targetBranchId" to "",
                                        "type" to "DAMAGED",
                                        "quantityDelta" to returnedQty,
                                        "previousQty" to prevDamaged,
                                        "newQty" to nextDamaged,
                                        "reason" to "Credit Note $authReceiptNumber (Damaged): $normalizedReason".take(240),
                                        "referenceId" to refundId,
                                        "batchNumber" to (prodSnap.getString("batchNumber") ?: ""),
                                        "performedByUid" to uid,
                                        "performedByName" to actorName.take(100),
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                            "EXPIRED" -> {
                                val nextExpired = Math.addExact(prevExpired, returnedQty)
                                tx.update(pRef, mapOf("expiredQty" to nextExpired, "updatedAt" to FieldValue.serverTimestamp()))
                                tx.set(
                                    bizRef.collection("stock_movements").document(newDocId("mov")),
                                    mapOf(
                                        "businessId" to business.id,
                                        "ownerId" to business.ownerId,
                                        "memberUids" to business.memberUids,
                                        "productId" to pRef.id,
                                        "productName" to line.name.take(160),
                                        "branchId" to authBranchId,
                                        "warehouseId" to (prodSnap.getString("warehouseId") ?: ""),
                                        "targetBranchId" to "",
                                        "type" to "EXPIRED",
                                        "quantityDelta" to returnedQty,
                                        "previousQty" to prevExpired,
                                        "newQty" to nextExpired,
                                        "reason" to "Credit Note $authReceiptNumber (Expired): $normalizedReason".take(240),
                                        "referenceId" to refundId,
                                        "batchNumber" to (prodSnap.getString("batchNumber") ?: ""),
                                        "performedByUid" to uid,
                                        "performedByName" to actorName.take(100),
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }
                    }
                } else {
                    for ((triple, prodSnap) in fullBasketReads) {
                        val (pRef, qty, name) = triple
                        val isService = prodSnap.getString("itemType")?.equals("SERVICE", ignoreCase = true) == true
                        if (prodSnap.exists() && !isService && qty > 0L) {
                            val prevQty = prodSnap.getLong("stockQty") ?: 0L
                            val nextQty = Math.addExact(prevQty, qty)
                            tx.update(pRef, mapOf("stockQty" to nextQty, "updatedAt" to FieldValue.serverTimestamp()))
                            tx.set(
                                bizRef.collection("stock_movements").document(newDocId("mov")),
                                mapOf(
                                    "businessId" to business.id,
                                    "ownerId" to business.ownerId,
                                    "memberUids" to business.memberUids,
                                    "productId" to pRef.id,
                                    "productName" to name,
                                    "branchId" to authBranchId,
                                    "warehouseId" to (prodSnap.getString("warehouseId") ?: ""),
                                    "targetBranchId" to "",
                                    "type" to "REFUND",
                                    "quantityDelta" to qty,
                                    "previousQty" to prevQty,
                                    "newQty" to nextQty,
                                    "reason" to "Refund for $authReceiptNumber: $reason".take(240),
                                    "referenceId" to refundId,
                                    "batchNumber" to (prodSnap.getString("batchNumber") ?: ""),
                                    "performedByUid" to uid,
                                    "performedByName" to actorName.take(100),
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                if (sessionRef != null && sessionSnap != null && sessionSnap.exists() && sessionSnap.getString("status") == "OPEN") {
                    val openBal = sessionSnap.getLong("openingBalanceMinor") ?: 0L
                    val cashSales = sessionSnap.getLong("cashSalesMinor") ?: 0L
                    val cashIn = sessionSnap.getLong("cashInMinor") ?: 0L
                    val nextOut = (sessionSnap.getLong("cashOutMinor") ?: 0L) + refundAmountMinor
                    tx.update(
                        sessionRef,
                        mapOf(
                            "cashOutMinor" to nextOut,
                            "expectedClosingMinor" to (openBal + cashSales + cashIn - nextOut),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val cogsRestore = when {
                    activeReturnLines.isNotEmpty() -> activeReturnLines
                        .filter { it.disposition == "SELLABLE" }
                        .fold(0L) { total, line ->
                            Math.addExact(total, Math.multiplyExact(line.unitCostMinor, line.returnedQty))
                        }
                    restoreInventory && totalMinor > 0L -> cogsMinor
                    else -> 0L
                }
                val (creditCode, creditName) = when {
                    isCashRefund -> "1010" to "Cash on Hand & Drawer"
                    isCreditRefund -> "1200" to "Accounts Receivable"
                    else -> "1020" to "Bank & Mobile Money Clearing"
                }
                val refundJournal = AccountingEngine.buildRefundJournal(
                    refundId = refundId,
                    receiptNumber = authReceiptNumber,
                    refundAmountMinor = refundAmountMinor,
                    saleTotalMinor = totalMinor,
                    saleTaxMinor = taxMinor,
                    cogsRestoreMinor = cogsRestore,
                    creditAccountCode = creditCode,
                    creditAccountName = creditName
                )
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to authBranchId,
                        "cashSessionId" to (if (sessionSnap?.exists() == true && sessionSnap.getString("status") == "OPEN") sessionRef?.id.orEmpty() else ""),
                        "entryNumber" to refundJournal.entryNumber,
                        "sourceType" to refundJournal.sourceType,
                        "sourceId" to refundJournal.sourceId,
                        "description" to refundJournal.description,
                        "totalDebitMinor" to refundJournal.totalDebitMinor,
                        "totalCreditMinor" to refundJournal.totalCreditMinor,
                        "lines" to refundJournal.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        if (isExchange) "PROCESS_EXCHANGE" else "PROCESS_REFUND",
                        "REFUND", refundId,
                        "Refunded $refundAmountMinor on $authReceiptNumber: $reason (request=$idempotencyKey)",
                        authBranchId
                    )
                )
                true
            }.await()
            if (refundCreated) {
                enqueueAutomationOutbox(
                    event = PosDomainEvent(
                        eventType = AutomationEventTypes.REFUND_APPROVED,
                        organizationId = business.id,
                        branchId = sale.branchId,
                        correlationId = "refund_$refundId",
                        idempotencyKey = "idem_refund_$refundId",
                        entityType = "REFUND",
                        entityId = refundId,
                        minimalPayload = mapOf(
                            "receiptNumber" to sale.receiptNumber,
                            "refundAmountMinor" to refundAmountMinor.toString(),
                            "isExchange" to isExchange.toString(),
                            "restoreInventory" to restoreInventory.toString()
                        )
                    ),
                    webhookSlug = "upos-refund-approval"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/refunds")
            Result.failure(e)
        }
    }

    suspend fun verifyPaymentReconciliation(
        business: Business,
        payment: PaymentRecord,
        newStatus: String,
        providerTxId: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val normalizedStatus = newStatus.trim().uppercase()
            val allowedFinalStatuses = setOf("CONFIRMED", "FAILED", "CANCELLED")
            if (normalizedStatus !in allowedFinalStatuses) {
                throw IllegalArgumentException(
                    "Unsupported reconciliation status '$newStatus'. Use CONFIRMED, FAILED or CANCELLED."
                )
            }
            val normalizedProviderTxId = providerTxId.trim().take(128)
            if (normalizedStatus == "CONFIRMED" && normalizedProviderTxId.isBlank()) {
                throw IllegalArgumentException("A provider transaction/reference ID is required to confirm payment.")
            }

            val bizRef = db.collection("businesses").document(business.id)
            val paymentRef = bizRef.collection("payments").document(payment.id)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))

            val candidateDuplicateRefs = if (normalizedProviderTxId.isNotBlank()) {
                bizRef.collection("payments")
                    .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
                    .documents
                    .filter { it.id != payment.id && it.getString("providerTxId") == normalizedProviderTxId }
                    .map { it.reference }
            } else {
                emptyList()
            }

            db.runTransaction { tx ->
                val paymentSnap = tx.get(paymentRef)
                val duplicateCandidates = candidateDuplicateRefs.map { tx.get(it) }
                if (!paymentSnap.exists()) {
                    throw IllegalStateException("Payment ${payment.id} was not found.")
                }
                val storedBusinessId = paymentSnap.getString("businessId").orEmpty()
                if (storedBusinessId != business.id || payment.businessId != business.id) {
                    throw SecurityException("Payment does not belong to the active business.")
                }

                val currentStatus = paymentSnap.getString("status").orEmpty().uppercase()
                val currentProviderTxId = paymentSnap.getString("providerTxId").orEmpty()
                val paymentMethod = paymentSnap.getString("method").orEmpty()

                // Replaying the exact same confirmation is idempotent.
                if (currentStatus == normalizedStatus &&
                    currentProviderTxId == normalizedProviderTxId
                ) {
                    return@runTransaction false
                }

                val pendingStatuses = setOf(
                    "PENDING",
                    "PROCESSING",
                    "PENDING_VERIFICATION",
                    "RECONCILIATION_REQUIRED"
                )
                if (currentStatus !in pendingStatuses) {
                    throw IllegalStateException(
                        "Payment cannot transition from $currentStatus to $normalizedStatus."
                    )
                }

                if (normalizedProviderTxId.isNotBlank()) {
                    val duplicate = duplicateCandidates.firstOrNull {
                        it.exists() &&
                            it.getString("method").orEmpty() == paymentMethod &&
                            it.getString("providerTxId").orEmpty() == normalizedProviderTxId
                    }
                    if (duplicate != null) {
                        throw IllegalStateException(
                            "Provider transaction ID is already linked to another payment."
                        )
                    }
                }

                tx.update(
                    paymentRef,
                    mapOf(
                        "status" to normalizedStatus,
                        "providerTxId" to normalizedProviderTxId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, actorName, actorRole,
                        "RECONCILE_PAYMENT", "PAYMENT", payment.id,
                        "Payment ${payment.method} (${payment.receiptNumber}) -> $normalizedStatus tx=$normalizedProviderTxId",
                        payment.branchId
                    )
                )
                true
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/payments/${payment.id}")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // CRM Customers, Suppliers, Purchases, Finance, Staff
    // -------------------------------------------------------------------------
    suspend fun findRepeatVisitCoupon(
        business: Business,
        code: String,
        customerId: String
    ): Result<RepeatVisitCoupon> = try {
        val normalizedCode = code.trim().uppercase()
        require(normalizedCode.matches(Regex("[A-Z0-9]{8}"))) { "Coupon code is invalid." }
        val snapshot = db.collection("businesses").document(business.id)
            .collection("coupons").document(normalizedCode).get().await()
        val coupon = snapshot.toObject(RepeatVisitCoupon::class.java)?.copy(id = snapshot.id)
            ?: throw IllegalStateException("Coupon was not found.")
        require(coupon.customerId == customerId) { "This coupon belongs to another customer." }
        require(
            RepeatVisitCouponPolicy.canRedeem(
                usedAtPresent = coupon.usedAt != null,
                expiresAtEpochMs = coupon.expiresAt?.toDate()?.time,
                nowEpochMs = System.currentTimeMillis()
            )
        ) { "This coupon is expired or has already been used." }
        require(coupon.percent in 1L..100L) { "Coupon discount is invalid." }
        Result.success(coupon)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun savePosWalkInCustomer(business: Business, customer: Customer): Result<String> = try {
        require(customer.source == "POS_WALKIN") { "POS walk-in customer source is required." }
        val normalizedPhone = PhoneNormalizer.toE164Tz(customer.phone)
            ?: throw IllegalArgumentException("A valid Tanzanian phone number is required.")
        val stableId = "walkin_${UUID.nameUUIDFromBytes("${business.id}:$normalizedPhone".toByteArray()).toString().replace("-", "").take(24)}"
        val ref = db.collection("businesses").document(business.id).collection("customers").document(stableId)
        val existing = ref.get().await()
        if (existing.exists()) {
            require(existing.getString("phone") == normalizedPhone) { "Customer phone does not match the saved profile." }
            Result.success(stableId)
        } else {
            saveCustomer(
                business,
                customer.copy(
                    id = stableId,
                    phone = normalizedPhone,
                    normalizedPhone = normalizedPhone
                ),
                forceCreate = true
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveCustomer(
        business: Business,
        customer: Customer,
        forceCreate: Boolean = false
    ): Result<String> {
        return try {
            requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val isNew = customer.id.isBlank() || forceCreate
            val docId = if (customer.id.isBlank()) newDocId("cust") else sanitizeId(customer.id)
            val ref = bizRef.collection("customers").document(docId)
            val (normPrimary, formattedPrimary) = CustomerDebtEngine.normalizeAndFormatPhone(customer.phone)
            val storedPhone = if (normPrimary.isNotBlank()) formattedPrimary.removePrefix("+") else customer.phone.trim()
            val normSecondary = PhoneNormalizer.toE164Tz(customer.secondaryPhone) ?: customer.secondaryPhone.trim()
            val cleanCustomerType = customer.customerType.trim().uppercase()
                .takeIf { it in setOf("RETAIL", "WHOLESALE", "CORPORATE", "VIP", "REGULAR") } ?: "RETAIL"
            val cleanContactMethod = customer.preferredContactMethod.trim().uppercase()
                .takeIf { it in setOf("WHATSAPP", "SMS", "CALL", "IN_PERSON") } ?: "WHATSAPP"
            val cleanStatus = customer.status.trim().uppercase()
                .takeIf { it in setOf("ACTIVE", "ON_HOLD", "SUSPENDED", "DISPUTED") } ?: "ACTIVE"
            val cleanRecoveryStage = customer.recoveryStage.trim().uppercase()
                .takeIf {
                    it in setOf(
                        "ON_TIME", "GENTLE_REMINDER", "FOLLOW_UP_CALL",
                        "PROMISE_MONITORING", "CREDIT_HOLD", "ESCALATED_NOTICE"
                    )
                } ?: "ON_TIME"

            if (isNew) {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "name" to customer.name.take(120),
                        "phone" to storedPhone.take(40),
                        "normalizedPhone" to normPrimary.take(40),
                        "secondaryPhone" to normSecondary.take(40),
                        "email" to customer.email.take(150),
                        "address" to customer.address.take(240),
                        "category" to customer.category.ifBlank { "Retail" }.take(60),
                        "customerType" to cleanCustomerType,
                        "priceTier" to customer.priceTier,
                        "openingBalanceMinor" to customer.openingBalanceMinor.coerceAtLeast(0L),
                        "openingBalanceType" to customer.openingBalanceType,
                        "creditEligible" to customer.creditEligible,
                        "creditLimitMinor" to customer.creditLimitMinor.coerceAtLeast(0L),
                        "outstandingBalanceMinor" to customer.outstandingBalanceMinor.coerceAtLeast(0L),
                        "loyaltyPoints" to customer.loyaltyPoints.coerceAtLeast(0L),
                        "totalSpentMinor" to customer.totalSpentMinor.coerceAtLeast(0L),
                        "totalPaymentsMinor" to customer.totalPaymentsMinor.coerceAtLeast(0L),
                        "lastPaymentEpochMs" to customer.lastPaymentEpochMs.coerceAtLeast(0L),
                        "lastPurchaseEpochMs" to customer.lastPurchaseEpochMs.coerceAtLeast(0L),
                        "preferredContactMethod" to cleanContactMethod,
                        "notes" to customer.notes.take(400),
                        "status" to cleanStatus,
                        "recoveryStage" to cleanRecoveryStage,
                        "isDisputed" to customer.isDisputed,
                        "visitCount" to customer.visitCount.coerceAtLeast(0L),
                        "visitCountInitialized" to customer.visitCountInitialized,
                        "source" to customer.source.ifBlank { "CRM" }.take(40),
                        "marketingConsent" to customer.marketingConsent,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to customer.name.take(120),
                        "phone" to storedPhone.take(40),
                        "normalizedPhone" to normPrimary.take(40),
                        "secondaryPhone" to normSecondary.take(40),
                        "email" to customer.email.take(150),
                        "address" to customer.address.take(240),
                        "category" to customer.category.ifBlank { "Retail" }.take(60),
                        "customerType" to cleanCustomerType,
                        "priceTier" to customer.priceTier,
                        "creditEligible" to customer.creditEligible,
                        "creditLimitMinor" to customer.creditLimitMinor.coerceAtLeast(0L),
                        "outstandingBalanceMinor" to customer.outstandingBalanceMinor.coerceAtLeast(0L),
                        "preferredContactMethod" to cleanContactMethod,
                        "notes" to customer.notes.take(400),
                        "status" to cleanStatus,
                        "recoveryStage" to cleanRecoveryStage,
                        "isDisputed" to customer.isDisputed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            if (isNew) {
                enqueueAutomationOutbox(
                    event = PosDomainEvent(
                        eventType = AutomationEventTypes.CUSTOMER_REGISTERED,
                        organizationId = business.id,
                        branchId = "",
                        correlationId = "cust_reg_$docId",
                        idempotencyKey = "idem_cust_$docId",
                        entityType = "CUSTOMER",
                        entityId = docId,
                        minimalPayload = mapOf(
                            "category" to customer.category.ifBlank { "Retail" },
                            "priceTier" to customer.priceTier.toString()
                        )
                    ),
                    webhookSlug = "upos-customer-loyalty"
                )
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/customers")
            Result.failure(e)
        }
    }

    suspend fun updateCustomerRecoveryState(
        business: Business,
        customerId: String,
        status: String? = null,
        recoveryStage: String? = null,
        isDisputed: Boolean? = null,
        creditEligible: Boolean? = null,
        creditLimitMinor: Long? = null,
        notes: String? = null,
        actorName: String,
        actorRole: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanId = sanitizeId(customerId)
        val bizRef = db.collection("businesses").document(business.id)
        val custRef = bizRef.collection("customers").document(cleanId)
        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        status?.trim()?.uppercase()?.takeIf { it in setOf("ACTIVE", "ON_HOLD", "SUSPENDED", "DISPUTED") }
            ?.let { updates["status"] = it }
        recoveryStage?.trim()?.uppercase()?.takeIf {
            it in setOf("ON_TIME", "GENTLE_REMINDER", "FOLLOW_UP_CALL", "PROMISE_MONITORING", "CREDIT_HOLD", "ESCALATED_NOTICE")
        }?.let { updates["recoveryStage"] = it }
        isDisputed?.let { updates["isDisputed"] = it }
        creditEligible?.let { updates["creditEligible"] = it }
        creditLimitMinor?.let { updates["creditLimitMinor"] = it.coerceAtLeast(0L) }
        notes?.let { updates["notes"] = it.take(400) }

        val batch = db.batch()
        batch.update(custRef, updates)
        batch.set(
            bizRef.collection("audit_logs").document(newDocId("aud")),
            auditMap(
                business, uid, actorName, actorRole,
                "CUSTOMER_RECOVERY_UPDATE", "CUSTOMER", cleanId,
                "Updated credit/recovery: ${updates.keys.filter { it != "updatedAt" }.joinToString(",")}",
                ""
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/customers/$customerId")
        Result.failure(e)
    }

    suspend fun deleteCustomer(
        business: Business,
        customerId: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanId = sanitizeId(customerId)
            val bizRef = db.collection("businesses").document(business.id)
            bizRef.collection("customers").document(cleanId).delete().await()
            bizRef.collection("audit_logs").document(newDocId("aud")).set(
                auditMap(
                    business, uid, actorName, actorRole,
                    "DELETE_CUSTOMER", "CUSTOMER", cleanId,
                    "Deleted customer $cleanId", ""
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/${business.id}/customers/$customerId")
            Result.failure(e)
        }
    }

    suspend fun recordCustomerCreditPayment(
        business: Business,
        customer: Customer,
        paymentMinor: Long,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(paymentMinor > 0L) { "Payment must be positive" }
            val bizRef = db.collection("businesses").document(business.id)
            val custRef = bizRef.collection("customers").document(customer.id)
            val settlementRefId = newDocId("crp")

            db.runTransaction { tx ->
                val snap = tx.get(custRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Customer ${customer.name} not found.")
                }
                val curBalance = snap.getLong("outstandingBalanceMinor") ?: 0L
                if (curBalance <= 0L) {
                    throw IllegalStateException("${customer.name} has no outstanding credit balance.")
                }
                val applied = paymentMinor.coerceAtMost(curBalance)
                val newBal = curBalance - applied
                val curTotalPayments = snap.getLong("totalPaymentsMinor") ?: 0L

                tx.update(
                    custRef,
                    mapOf(
                        "outstandingBalanceMinor" to newBal,
                        "totalPaymentsMinor" to (curTotalPayments + applied),
                        "lastPaymentEpochMs" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val creditJournal = AccountingEngine.buildCustomerCreditPaymentJournal(
                    paymentRefId = settlementRefId,
                    customerName = snap.getString("name") ?: customer.name,
                    amountMinor = applied
                )
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to "",
                        "entryNumber" to creditJournal.entryNumber,
                        "sourceType" to creditJournal.sourceType,
                        "sourceId" to creditJournal.sourceId,
                        "description" to creditJournal.description,
                        "totalDebitMinor" to creditJournal.totalDebitMinor,
                        "totalCreditMinor" to creditJournal.totalCreditMinor,
                        "lines" to creditJournal.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "CUSTOMER_CREDIT_PAYMENT", "CUSTOMER", customer.id,
                        "${customer.name} paid $applied; remaining balance $newBal",
                        ""
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/customers/${customer.id}")
            Result.failure(e)
        }
    }

    suspend fun saveSupplier(business: Business, supplier: Supplier): Result<String> {
        return try {
            requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val isNew = supplier.id.isBlank()
            val docId = if (isNew) newDocId("sup") else sanitizeId(supplier.id)
            val ref = bizRef.collection("suppliers").document(docId)
            if (isNew) {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "name" to supplier.name.take(120),
                        "contactPerson" to supplier.contactPerson.take(100),
                        "phone" to supplier.phone.take(40),
                        "email" to supplier.email.take(150),
                        "address" to supplier.address.take(240),
                        "outstandingBalanceMinor" to 0L,
                        "totalPurchasedMinor" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to supplier.name.take(120),
                        "contactPerson" to supplier.contactPerson.take(100),
                        "phone" to supplier.phone.take(40),
                        "email" to supplier.email.take(150),
                        "address" to supplier.address.take(240),
                        "outstandingBalanceMinor" to supplier.outstandingBalanceMinor.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/suppliers")
            Result.failure(e)
        }
    }

    suspend fun deleteSupplier(
        business: Business,
        supplierId: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanId = sanitizeId(supplierId)
            val bizRef = db.collection("businesses").document(business.id)
            bizRef.collection("suppliers").document(cleanId).delete().await()
            bizRef.collection("audit_logs").document(newDocId("aud")).set(
                auditMap(
                    business, uid, actorName, actorRole,
                    "DELETE_SUPPLIER", "SUPPLIER", cleanId,
                    "Deleted supplier $cleanId", ""
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/${business.id}/suppliers/$supplierId")
            Result.failure(e)
        }
    }

    suspend fun createPurchaseOrder(
        business: Business,
        supplier: Supplier,
        branchId: String,
        product: Product,
        orderedQty: Long,
        unitCostMinor: Long,
        paidMinor: Long,
        invoiceNumber: String,
        receiveImmediately: Boolean,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(orderedQty > 0L) { "Order quantity must be positive." }
            require(unitCostMinor >= 0L) { "Purchase unit cost cannot be negative." }
            require(!product.isService && !product.itemType.equals("SERVICE", ignoreCase = true)) {
                "Services cannot be ordered from suppliers. Select physical products only."
            }
            val totalCost = Math.multiplyExact(orderedQty, unitCostMinor)
            val cappedPaid = paidMinor.coerceIn(0L, totalCost)
            val poId = newDocId("po")
            val poNum = "PO-${System.currentTimeMillis().toString().takeLast(6)}"
            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(poId)
            val prodRef = bizRef.collection("products").document(product.id)
            val supRef = bizRef.collection("suppliers").document(supplier.id)

            db.runTransaction { tx ->
                val prodSnap = tx.get(prodRef)
                val supSnap = tx.get(supRef)
                if (prodSnap.exists() && prodSnap.getString("itemType")?.equals("SERVICE", ignoreCase = true) == true) {
                    throw IllegalStateException("${product.name} is a service and cannot be ordered from a supplier.")
                }
                val prevQty = prodSnap.getLong("stockQty") ?: 0L
                val receivedQty = if (receiveImmediately) orderedQty else 0L
                val status = if (receiveImmediately) "RECEIVED" else "ORDERED"

                if (receiveImmediately) {
                    val newQty = prevQty + receivedQty
                    tx.update(
                        prodRef,
                        mapOf(
                            "stockQty" to newQty,
                            "purchasePriceMinor" to unitCostMinor,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        bizRef.collection("stock_movements").document(newDocId("mov")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to product.id,
                            "productName" to product.name,
                            "branchId" to branchId,
                            "warehouseId" to product.warehouseId,
                            "targetBranchId" to "",
                            "type" to "PURCHASE_RECEIVE",
                            "quantityDelta" to receivedQty,
                            "previousQty" to prevQty,
                            "newQty" to newQty,
                            "reason" to "GRN for $poNum (${supplier.name})".take(240),
                            "referenceId" to poId,
                            "batchNumber" to product.batchNumber,
                            "performedByUid" to uid,
                            "performedByName" to actorName.take(100),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (supSnap.exists()) {
                    val curTotal = supSnap.getLong("totalPurchasedMinor") ?: 0L
                    val curBal = supSnap.getLong("outstandingBalanceMinor") ?: 0L
                    val balanceAdd = if (receiveImmediately) (totalCost - cappedPaid) else 0L
                    tx.update(
                        supRef,
                        mapOf(
                            "totalPurchasedMinor" to (curTotal + if (receiveImmediately) totalCost else 0L),
                            "outstandingBalanceMinor" to (curBal + balanceAdd),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val itemMap = mapOf(
                    "productId" to product.id,
                    "productName" to product.name,
                    "orderedQty" to orderedQty,
                    "receivedQty" to receivedQty,
                    "unitCostMinor" to unitCostMinor
                )
                tx.set(
                    poRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "poNumber" to poNum,
                        "supplierId" to supplier.id,
                        "supplierName" to supplier.name,
                        "branchId" to branchId,
                        "warehouseId" to product.warehouseId,
                        "status" to status,
                        "totalCostMinor" to totalCost,
                        "paidAmountMinor" to cappedPaid,
                        "invoiceNumber" to invoiceNumber.take(80),
                        "notes" to "",
                        "items" to listOf(itemMap),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (receiveImmediately && totalCost > 0L) {
                    val poJournal = AccountingEngine.buildPurchaseReceiveJournal(
                        purchaseId = poId,
                        poNumber = poNum,
                        totalCostMinor = totalCost,
                        paidMinor = cappedPaid
                    )
                    tx.set(
                        bizRef.collection("journal_entries").document(newDocId("jrn")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "branchId" to branchId,
                            "entryNumber" to poJournal.entryNumber,
                            "sourceType" to poJournal.sourceType,
                            "sourceId" to poJournal.sourceId,
                            "description" to poJournal.description,
                            "totalDebitMinor" to poJournal.totalDebitMinor,
                            "totalCreditMinor" to poJournal.totalCreditMinor,
                            "lines" to poJournal.lines,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        if (receiveImmediately) "RECEIVE_PURCHASE" else "CREATE_PURCHASE",
                        "PURCHASE", poId,
                        "$poNum (${supplier.name}) qty=$orderedQty total=$totalCost status=$status",
                        branchId
                    )
                )
            }.await()
            Result.success(poId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/purchases")
            Result.failure(e)
        }
    }

    suspend fun receivePendingPurchaseAtomic(
        business: Business,
        purchase: PurchaseOrder,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(purchase.id)
            val supRef = bizRef.collection("suppliers").document(purchase.supplierId)

            db.runTransaction { tx ->
                val poSnap = tx.get(poRef)
                val status = poSnap.getString("status") ?: "ORDERED"
                if (status == "RECEIVED" || status == "CANCELLED") {
                    throw IllegalStateException("Purchase order is already $status.")
                }

                val prodReads = purchase.items.mapNotNull { item ->
                    val pid = item["productId"] as? String ?: return@mapNotNull null
                    val ordered = (item["orderedQty"] as? Number)?.toLong() ?: 0L
                    val received = (item["receivedQty"] as? Number)?.toLong() ?: 0L
                    val remaining = (ordered - received).coerceAtLeast(0L)
                    val pRef = bizRef.collection("products").document(pid)
                    Triple(pRef, remaining, item["productName"] as? String ?: "Item") to tx.get(pRef)
                }
                val supSnap = tx.get(supRef)

                val updatedItems = purchase.items.map { item ->
                    val ordered = (item["orderedQty"] as? Number)?.toLong() ?: 0L
                    item.toMutableMap().apply { put("receivedQty", ordered) }
                }

                tx.update(
                    poRef,
                    mapOf(
                        "status" to "RECEIVED",
                        "items" to updatedItems,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((triple, prodSnap) in prodReads) {
                    val (pRef, remaining, name) = triple
                    if (prodSnap.exists() && remaining > 0L) {
                        val prevQty = prodSnap.getLong("stockQty") ?: 0L
                        val nextQty = prevQty + remaining
                        tx.update(pRef, mapOf("stockQty" to nextQty, "updatedAt" to FieldValue.serverTimestamp()))
                        tx.set(
                            bizRef.collection("stock_movements").document(newDocId("mov")),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "productId" to pRef.id,
                                "productName" to name,
                                "branchId" to purchase.branchId,
                                "warehouseId" to purchase.warehouseId,
                                "targetBranchId" to "",
                                "type" to "PURCHASE_RECEIVE",
                                "quantityDelta" to remaining,
                                "previousQty" to prevQty,
                                "newQty" to nextQty,
                                "reason" to "Received PO ${purchase.poNumber}",
                                "referenceId" to purchase.id,
                                "batchNumber" to "",
                                "performedByUid" to uid,
                                "performedByName" to actorName.take(100),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (supSnap.exists()) {
                    val curTotal = supSnap.getLong("totalPurchasedMinor") ?: 0L
                    val curBal = supSnap.getLong("outstandingBalanceMinor") ?: 0L
                    val owed = (purchase.totalCostMinor - purchase.paidAmountMinor).coerceAtLeast(0L)
                    tx.update(
                        supRef,
                        mapOf(
                            "totalPurchasedMinor" to (curTotal + purchase.totalCostMinor),
                            "outstandingBalanceMinor" to (curBal + owed),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (purchase.totalCostMinor > 0L) {
                    val poJournal = AccountingEngine.buildPurchaseReceiveJournal(
                        purchaseId = purchase.id,
                        poNumber = purchase.poNumber,
                        totalCostMinor = purchase.totalCostMinor,
                        paidMinor = purchase.paidAmountMinor
                    )
                    tx.set(
                        bizRef.collection("journal_entries").document(newDocId("jrn")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "branchId" to purchase.branchId,
                            "entryNumber" to poJournal.entryNumber,
                            "sourceType" to poJournal.sourceType,
                            "sourceId" to poJournal.sourceId,
                            "description" to poJournal.description,
                            "totalDebitMinor" to poJournal.totalDebitMinor,
                            "totalCreditMinor" to poJournal.totalCreditMinor,
                            "lines" to poJournal.lines,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "RECEIVE_PURCHASE", "PURCHASE", purchase.id,
                        "Received GRN for ${purchase.poNumber}",
                        purchase.branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/purchases/${purchase.id}")
            Result.failure(e)
        }
    }

    suspend fun recordExpense(
        business: Business,
        branchId: String,
        title: String,
        category: String,
        amountMinor: Long,
        paymentMethod: String,
        notes: String,
        actorName: String = "",
        actorRole: String = "",
        idempotencyKey: String? = null,
        expenseNumber: String = "",
        expenseDateIso: String = "",
        expenseTimeLabel: String = "",
        firmName: String = "",
        taxEnabled: Boolean = false,
        taxMinor: Long = 0L,
        billedItems: List<Map<String, Any>> = emptyList(),
        isOfflineMode: Boolean = false
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val input = try {
            ExpenseValidationEngine.validate(title, category, amountMinor, paymentMethod, notes)
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (isOfflineMode) {
            val localId = newDocId("oexp")
            val dao = localDb?.offlineExpenseQueueDao()
                ?: return Result.failure(IllegalStateException("Offline expense queue unavailable"))
            val itemsJson = JSONArray().apply {
                billedItems.forEach { m -> put(JSONObject(m)) }
            }.toString()
            dao.upsert(
                OfflineExpenseQueueEntity(
                    localId = localId,
                    businessId = business.id,
                    branchId = branchId,
                    expenseNumber = expenseNumber.ifBlank { "${business.prefixFor("EXPENSE")}-${System.currentTimeMillis().toString().takeLast(5)}" },
                    expenseDateIso = expenseDateIso,
                    expenseTimeLabel = expenseTimeLabel,
                    firmName = firmName.take(120),
                    title = input.title,
                    category = input.category,
                    taxEnabled = taxEnabled,
                    taxMinor = taxMinor.coerceAtLeast(0L),
                    amountMinor = input.amountMinor,
                    paymentMethod = input.paymentMethod,
                    billedItemsJson = itemsJson,
                    notes = input.notes,
                    recordedByUid = uid,
                    syncStatus = OfflineSyncStates.QUEUED
                )
            )
            return Result.success(localId)
        }
        return try {
            val expId = idempotencyKey?.takeIf { it.isNotBlank() }?.let {
                ExpenseValidationEngine.stableExpenseId(business.id, branchId, it)
            } ?: newDocId("exp")
            val bizRef = db.collection("businesses").document(business.id)
            val expJournal = AccountingEngine.buildExpenseJournal(
                expenseId = expId,
                title = input.title,
                amountMinor = input.amountMinor,
                paymentMethod = input.paymentMethod
            )
            db.runTransaction { tx ->
                val expRef = bizRef.collection("expenses").document(expId)
                if (!idempotencyKey.isNullOrBlank() && tx.get(expRef).exists()) {
                    return@runTransaction
                }
                tx.set(
                    expRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "expenseNumber" to expenseNumber.trim().take(48),
                        "expenseDateIso" to expenseDateIso.trim().take(32),
                        "expenseTimeLabel" to expenseTimeLabel.trim().take(32),
                        "firmName" to firmName.trim().take(120),
                        "title" to input.title,
                        "category" to input.category,
                        "taxEnabled" to taxEnabled,
                        "taxMinor" to taxMinor.coerceAtLeast(0L),
                        "amountMinor" to input.amountMinor,
                        "balanceMinor" to 0L,
                        "paymentMethod" to input.paymentMethod,
                        "branchId" to branchId,
                        "recordedByUid" to uid,
                        "billedItems" to billedItems.take(100),
                        "notes" to input.notes,
                        "idempotencyKey" to idempotencyKey?.trim().orEmpty(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("journal_entries").document("jrn_$expId"),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "entryNumber" to expJournal.entryNumber,
                        "sourceType" to expJournal.sourceType,
                        "sourceId" to expJournal.sourceId,
                        "description" to expJournal.description,
                        "totalDebitMinor" to expJournal.totalDebitMinor,
                        "totalCreditMinor" to expJournal.totalCreditMinor,
                        "lines" to expJournal.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document("aud_$expId"),
                    auditMap(
                        business,
                        uid,
                        actorName.ifBlank { "Finance User" },
                        actorRole.ifBlank { "FINANCE" },
                        "RECORD_EXPENSE",
                        "EXPENSE",
                        expId,
                        "Recorded ${input.category} expense: ${input.title}; amount=${input.amountMinor}; method=${input.paymentMethod}",
                        branchId
                    )
                )
            }.await()
            Result.success(expId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/expenses")
            Result.failure(e)
        }
    }

    suspend fun syncPendingOfflineExpenses(
        business: Business,
        actorName: String,
        actorRole: String
    ): OfflineExpenseSyncSummary {
        return offlineExpenseSyncMutex.withLock {
            val dao = localDb?.offlineExpenseQueueDao()
                ?: throw IllegalStateException("Local offline expense database is not initialized.")
            dao.recoverInterruptedUploads(business.id)
            val pending = dao.getPendingExpenses(business.id)
            var synced = 0
            var failed = 0
            for (entry in pending) {
                if (dao.markSyncing(entry.localId, business.id) != 1) continue
                val result = syncOfflineExpenseEntry(business, entry, actorName, actorRole, dao)
                if (result.isSuccess) {
                    synced++
                } else {
                    failed++
                }
            }
            OfflineExpenseSyncSummary(syncedCount = synced, failedCount = failed)
        }
    }

    suspend fun loadBusinessAndActorForSync(businessId: String): Triple<Business, String, String>? {
        val uid = runCatching { requireUserId() }.getOrNull() ?: return null
        val bizSnap = runCatching {
            db.collection("businesses").document(businessId).get().await()
        }.getOrNull()?.takeIf { it.exists() } ?: return null
        val business = bizSnap.toObject(Business::class.java)?.copy(id = bizSnap.id) ?: return null
        val member = runCatching {
            db.collection("businesses").document(businessId)
                .collection("members").document(uid).get().await()
                .toObject(BusinessMember::class.java)
        }.getOrNull()
        val actorName = member?.displayName?.ifBlank { auth.currentUser?.displayName ?: "Sync Worker" }
            ?: auth.currentUser?.displayName?.ifBlank { "Sync Worker" }
            ?: "Sync Worker"
        val actorRole = member?.role?.ifBlank { PosRole.BUSINESS_OWNER.name }
            ?: if (business.ownerId == uid) PosRole.BUSINESS_OWNER.name else PosRole.CASHIER.name
        return Triple(business, actorName, actorRole)
    }

    suspend fun retryOfflineExpense(
        business: Business,
        localId: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            offlineExpenseSyncMutex.withLock {
                val dao = localDb?.offlineExpenseQueueDao()
                    ?: throw IllegalStateException("Local offline expense database is not initialized.")
                dao.recoverInterruptedUploads(business.id)
                val entry = dao.findForBusiness(localId, business.id)
                    ?: throw IllegalArgumentException("Offline expense was not found for the active business.")
                check(OfflineSyncStates.canManuallyRetryExpense(entry.syncStatus)) {
                    "Expense is not eligible for retry in state ${entry.syncStatus}."
                }
                check(dao.markSyncing(localId, business.id) == 1) {
                    "Expense is already syncing or no longer eligible for retry."
                }
                syncOfflineExpenseEntry(business, entry, actorName, actorRole, dao)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private suspend fun syncOfflineExpenseEntry(
        business: Business,
        entry: OfflineExpenseQueueEntity,
        actorName: String,
        actorRole: String,
        dao: OfflineExpenseQueueDao
    ): Result<Unit> {
        val billedItems = try {
            val arr = JSONArray(entry.billedItemsJson)
            (0 until arr.length()).map { index ->
                val obj = arr.getJSONObject(index)
                mapOf<String, Any>(
                    "name" to obj.optString("name", ""),
                    "qty" to obj.optLong("qty", 1L),
                    "rateMinor" to obj.optLong("rateMinor", 0L),
                    "amountMinor" to obj.optLong("amountMinor", 0L)
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = "Offline expense details are invalid and require review: ${error.message ?: "invalid item data"}"
            dao.updateSyncState(
                entry.localId,
                business.id,
                OfflineSyncStates.FAILED_PERMANENT,
                entry.retryCount,
                message
            )
            return Result.failure(IllegalArgumentException(message, error))
        }

        val result = recordExpense(
            business = business,
            branchId = entry.branchId,
            title = entry.title,
            category = entry.category,
            amountMinor = entry.amountMinor,
            paymentMethod = entry.paymentMethod,
            notes = entry.notes,
            actorName = actorName,
            actorRole = actorRole,
            idempotencyKey = entry.localId,
            expenseNumber = entry.expenseNumber,
            expenseDateIso = entry.expenseDateIso,
            expenseTimeLabel = entry.expenseTimeLabel,
            firmName = entry.firmName,
            taxEnabled = entry.taxEnabled,
            taxMinor = entry.taxMinor,
            billedItems = billedItems,
            isOfflineMode = false
        )
        return if (result.isSuccess) {
            dao.updateSyncState(
                entry.localId,
                business.id,
                OfflineSyncStates.SYNCHRONIZED,
                entry.retryCount + 1,
                ""
            )
            Result.success(Unit)
        } else {
            val error = result.exceptionOrNull() ?: IllegalStateException("Expense synchronization failed.")
            dao.updateSyncState(
                entry.localId,
                business.id,
                OfflineSyncStates.FAILED_RETRYABLE,
                entry.retryCount + 1,
                error.message ?: "Expense synchronization failed."
            )
            Result.failure(error)
        }
    }

    suspend fun openCashSession(
        business: Business,
        branchId: String,
        terminalName: String,
        cashierName: String,
        openingBalanceMinor: Long,
        actorRole: String = ""
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(openingBalanceMinor >= 0L) { "Opening float cannot be negative." }
            val sessionId = newDocId("cs")
            val businessRef = db.collection("businesses").document(business.id)
            val sessionRef = businessRef.collection("cash_sessions").document(sessionId)
            val batch = db.batch()
            batch.set(
                sessionRef,
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "branchId" to branchId,
                    "terminalName" to terminalName.ifBlank { "POS-01" }.take(60),
                    "cashierUid" to uid,
                    "cashierName" to cashierName.take(100),
                    "status" to "OPEN",
                    "openingBalanceMinor" to openingBalanceMinor,
                    "cashSalesMinor" to 0L,
                    "cashInMinor" to 0L,
                    "cashOutMinor" to 0L,
                    "expectedClosingMinor" to openingBalanceMinor,
                    "actualClosingMinor" to 0L,
                    "varianceMinor" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                businessRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business,
                    uid,
                    cashierName.ifBlank { "Cashier" },
                    actorRole.ifBlank { "CASHIER" },
                    "OPEN_CASH_SESSION",
                    "CASH_SESSION",
                    sessionId,
                    "Opened drawer ${terminalName.ifBlank { "POS-01" }} with opening float=$openingBalanceMinor",
                    branchId
                )
            )
            batch.commit().await()
            Result.success(sessionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/cash_sessions")
            Result.failure(e)
        }
    }

    suspend fun cashInOutSession(
        business: Business,
        session: CashSession,
        isCashIn: Boolean,
        amountMinor: Long,
        actorName: String = "",
        actorRole: String = ""
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amountMinor > 0L) { "Amount must be positive." }
            val sessionRef = db.collection("businesses").document(business.id)
                .collection("cash_sessions").document(session.id)
            db.runTransaction { tx ->
                val snap = tx.get(sessionRef)
                if (!snap.exists() || snap.getString("status") != "OPEN") {
                    throw IllegalStateException("Cash session is no longer OPEN.")
                }
                val openBal = snap.getLong("openingBalanceMinor") ?: 0L
                val cashSales = snap.getLong("cashSalesMinor") ?: 0L
                val curIn = snap.getLong("cashInMinor") ?: 0L
                val curOut = snap.getLong("cashOutMinor") ?: 0L
                val nextIn = if (isCashIn) Math.addExact(curIn, amountMinor) else curIn
                val nextOut = if (!isCashIn) Math.addExact(curOut, amountMinor) else curOut
                val expected = CashDrawerReconciliationEngine.calculate(
                    openBal, cashSales, nextIn, nextOut, openBal
                ).let { reconciliation ->
                    // The engine validates the drawer movement; calculate the new expected
                    // balance from the validated values without unchecked Long arithmetic.
                    reconciliation.expectedClosingMinor
                }
                tx.update(
                    sessionRef,
                    mapOf(
                        "cashInMinor" to nextIn,
                        "cashOutMinor" to nextOut,
                        "expectedClosingMinor" to expected,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    db.collection("businesses").document(business.id)
                        .collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business,
                        uid,
                        actorName.ifBlank { "Cashier" },
                        actorRole.ifBlank { "CASHIER" },
                        if (isCashIn) "CASH_IN" else "CASH_OUT",
                        "CASH_SESSION",
                        session.id,
                        "${if (isCashIn) "Cash In" else "Cash Out"} recorded for ${session.terminalName}: amount=$amountMinor; expected=$expected",
                        session.branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/cash_sessions/${session.id}")
            Result.failure(e)
        }
    }

    suspend fun closeCashSession(
        business: Business,
        session: CashSession,
        actualClosingMinor: Long,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val sessionRef = bizRef.collection("cash_sessions").document(session.id)
            db.runTransaction { tx ->
                val snap = tx.get(sessionRef)
                if (!snap.exists() || snap.getString("status") != "OPEN") {
                    throw IllegalStateException("Cash session is already closed.")
                }
                val openBal = snap.getLong("openingBalanceMinor") ?: 0L
                val cashSales = snap.getLong("cashSalesMinor") ?: 0L
                val cashIn = snap.getLong("cashInMinor") ?: 0L
                val cashOut = snap.getLong("cashOutMinor") ?: 0L
                val reconciliation = CashDrawerReconciliationEngine.calculate(
                    openBal, cashSales, cashIn, cashOut, actualClosingMinor
                )
                val expected = reconciliation.expectedClosingMinor
                val variance = reconciliation.varianceMinor
                tx.update(
                    sessionRef,
                    mapOf(
                        "status" to "CLOSED",
                        "expectedClosingMinor" to expected,
                        "actualClosingMinor" to actualClosingMinor,
                        "varianceMinor" to variance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "CLOSE_CASH_SESSION", "CASH_SESSION", session.id,
                        "Closed drawer ${session.terminalName}: expected=$expected actual=$actualClosingMinor variance=$variance",
                        session.branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/cash_sessions/${session.id}")
            Result.failure(e)
        }
    }

    suspend fun saveStaffMember(
        business: Business,
        memberUserId: String,
        displayName: String,
        email: String,
        role: PosRole,
        branchId: String,
        permissions: List<String>,
        isActive: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanStaffUid = sanitizeId(memberUserId.ifBlank { newDocId("staff") })
            if (cleanStaffUid == business.ownerId && (role != PosRole.BUSINESS_OWNER || !isActive)) {
                return Result.failure(IllegalArgumentException("Workspace owner cannot be demoted or deactivated."))
            }
            val bizRef = db.collection("businesses").document(business.id)
            val memberRef = bizRef.collection("members").document(cleanStaffUid)
            val existingSnap = bizRef.collection("members")
                .resilientAdminGet(uid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
                .documents
                .firstOrNull { it.id == cleanStaffUid }

            val updatedMembersList = when {
                !isActive && cleanStaffUid != business.ownerId ->
                    business.memberUids.filterNot { it == cleanStaffUid }
                business.memberUids.contains(cleanStaffUid) ->
                    business.memberUids
                business.memberUids.size < 50 ->
                    business.memberUids + cleanStaffUid
                else ->
                    business.memberUids
            }

            val actorRole = if (uid == business.ownerId) PosRole.BUSINESS_OWNER.name else PosRole.ADMIN.name
            val batch = db.batch()
            if (updatedMembersList != business.memberUids) {
                batch.update(
                    bizRef,
                    mapOf(
                        "memberUids" to updatedMembersList,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (existingSnap == null) {
                batch.set(
                    memberRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to updatedMembersList,
                        "userId" to cleanStaffUid,
                        "displayName" to displayName.take(100),
                        "email" to email.take(150),
                        "role" to role.name,
                        "branchId" to branchId,
                        "permissions" to permissions,
                        "isActive" to isActive,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    memberRef,
                    mapOf(
                        "displayName" to displayName.take(100),
                        "email" to email.take(150),
                        "role" to role.name,
                        "branchId" to branchId,
                        "permissions" to permissions,
                        "isActive" to isActive,
                        "memberUids" to updatedMembersList,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, auth.currentUser?.displayName ?: "Owner", actorRole,
                    "UPDATE_STAFF_ROLE", "MEMBER", cleanStaffUid,
                    "Assigned role ${role.label} (active=$isActive) to $displayName",
                    branchId
                )
            )
            batch.commit().await()

            if (updatedMembersList != business.memberUids) {
                propagateMemberUids(bizRef, uid, updatedMembersList, skipRef = memberRef)
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/members")
            Result.failure(e)
        }
    }

    suspend fun setStaffMemberActive(
        business: Business,
        memberUserId: String,
        isActive: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanStaffUid = sanitizeId(memberUserId)
            require(cleanStaffUid != business.ownerId) { "Workspace owner cannot be deactivated." }
            val bizRef = db.collection("businesses").document(business.id)
            val memberRef = bizRef.collection("members").document(cleanStaffUid)
            val auditRef = bizRef.collection("audit_logs").document(newDocId("aud"))
            val actorRole = if (uid == business.ownerId) PosRole.BUSINESS_OWNER.name else PosRole.ADMIN.name
            val updatedMemberUids = db.runTransaction { tx ->
                val businessSnapshot = tx.get(bizRef)
                val memberSnapshot = tx.get(memberRef)
                require(businessSnapshot.exists()) { "Workspace no longer exists." }
                require(memberSnapshot.exists()) { "Staff member no longer exists." }
                val ownerId = businessSnapshot.getString("ownerId") ?: business.ownerId
                require(cleanStaffUid != ownerId) { "Workspace owner cannot be deactivated." }
                val currentMemberUids = (businessSnapshot.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                val updatedUids = when {
                    !isActive -> currentMemberUids.filterNot { it == cleanStaffUid }
                    cleanStaffUid in currentMemberUids -> currentMemberUids
                    currentMemberUids.size < 50 -> currentMemberUids + cleanStaffUid
                    else -> throw IllegalStateException("Workspace staff limit reached.")
                }
                tx.update(
                    memberRef,
                    mapOf(
                        "isActive" to isActive,
                        "memberUids" to updatedUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    bizRef,
                    mapOf(
                        "memberUids" to updatedUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    auditMap(
                        business, uid, auth.currentUser?.displayName ?: "Owner", actorRole,
                        "UPDATE_STAFF_STATUS", "MEMBER", cleanStaffUid,
                        "Set staff active=$isActive",
                        memberSnapshot.getString("branchId").orEmpty()
                    )
                )
                updatedUids
            }.await()
            if (updatedMemberUids != business.memberUids) {
                propagateMemberUids(bizRef, uid, updatedMemberUids, skipRef = memberRef)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/members")
            Result.failure(e)
        }
    }

    suspend fun deleteStaffMember(
        business: Business,
        memberUserId: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanStaffUid = sanitizeId(memberUserId)
            if (cleanStaffUid == business.ownerId) {
                return Result.failure(IllegalArgumentException("Cannot remove workspace owner."))
            }
            val bizRef = db.collection("businesses").document(business.id)
            val memberRef = bizRef.collection("members").document(cleanStaffUid)
            val updatedMembersList = business.memberUids.filterNot { it == cleanStaffUid }
            val actorRole = if (uid == business.ownerId) PosRole.BUSINESS_OWNER.name else PosRole.ADMIN.name

            val batch = db.batch()
            batch.delete(memberRef)
            if (updatedMembersList != business.memberUids) {
                batch.update(
                    bizRef,
                    mapOf(
                        "memberUids" to updatedMembersList,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, auth.currentUser?.displayName ?: "Owner", actorRole,
                    "DELETE_STAFF_ROLE", "MEMBER", cleanStaffUid,
                    "Removed staff member $cleanStaffUid from workspace",
                    ""
                )
            )
            batch.commit().await()

            if (updatedMembersList != business.memberUids) {
                propagateMemberUids(bizRef, uid, updatedMembersList, skipRef = memberRef)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "businesses/${business.id}/members/$memberUserId")
            Result.failure(e)
        }
    }

    private suspend fun propagateMemberUids(
        bizRef: com.google.firebase.firestore.DocumentReference,
        callerUid: String,
        updatedMembersList: List<String>,
        skipRef: com.google.firebase.firestore.DocumentReference? = null
    ) {
        val mutableCollections = listOf(
            "branches", "warehouses", "members", "products",
            "customers", "suppliers", "accounts", "tables",
            "sale_documents", "bank_accounts", "cheque_entries",
            "store_orders", "loan_accounts"
        )
        val refsToUpdate = mutableListOf<com.google.firebase.firestore.DocumentReference>()
        for (col in mutableCollections) {
            val docs = bizRef.collection(col)
                .resilientAdminGet(callerUid, platformAdminAllowed, onPermissionFallback = { _crossTenantRulesPending.value = true })
                .documents
            docs.forEach { d ->
                if (d.reference != skipRef) {
                    refsToUpdate.add(d.reference)
                }
            }
        }
        refsToUpdate.chunked(400).forEach { chunk ->
            val propBatch = db.batch()
            chunk.forEach { ref ->
                propBatch.update(
                    ref,
                    mapOf(
                        "memberUids" to updatedMembersList,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            propBatch.commit().await()
        }
    }

    suspend fun recordBackupExport(
        business: Business,
        exportType: String,
        summary: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanType = exportType.trim().take(80)
            require(cleanType.isNotBlank()) { "Backup export type is required." }
            val actorRole = if (uid == business.ownerId) PosRole.BUSINESS_OWNER.name else "MEMBER"
            db.collection("businesses").document(business.id)
                .collection("audit_logs").document(newDocId("aud"))
                .set(
                    auditMap(
                        business = business,
                        actorUid = uid,
                        actorName = auth.currentUser?.displayName ?: "User",
                        actorRole = actorRole,
                        action = "EXPORT_WORKSPACE_BACKUP",
                        entityType = "BACKUP",
                        entityId = cleanType,
                        details = summary,
                        branchId = ""
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/audit_logs")
            Result.failure(e)
        }
    }

    private fun auditMap(
        business: Business,
        actorUid: String,
        actorName: String,
        actorRole: String,
        action: String,
        entityType: String,
        entityId: String,
        details: String,
        branchId: String
    ): Map<String, Any> = mapOf(
        "businessId" to business.id,
        "ownerId" to business.ownerId,
        "memberUids" to business.memberUids,
        "actorUid" to actorUid,
        "actorName" to actorName.take(100),
        "actorRole" to actorRole.take(60),
        "action" to action.take(80),
        "entityType" to entityType.take(60),
        "entityId" to entityId.take(128),
        "details" to details.take(500),
        "branchId" to branchId.take(128),
        "createdAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Quotations, Pharmacy FEFO Quarantine & Restaurant Tables/KDS
    // -------------------------------------------------------------------------
    suspend fun saveQuotation(
        business: Business,
        branchId: String,
        cashierName: String,
        customer: Customer?,
        cartItems: List<CartItem>,
        cartDiscountMinor: Long,
        cartDiscountPercent: Int,
        notes: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(cartItems.isNotEmpty()) { "Quotation requires at least one product." }
            val totals = PosCalculator.calculateSaleTotals(
                items = cartItems,
                cartDiscountMinor = cartDiscountMinor,
                cartDiscountPercent = cartDiscountPercent,
                taxInclusivePricing = business.taxInclusivePricing
            )
            val quoteId = newDocId("qt")
            val quoteNum = "QT-${System.currentTimeMillis().toString().takeLast(6)}"
            val bizRef = db.collection("businesses").document(business.id)
            val itemMaps = cartItems.map { ci ->
                mapOf(
                    "productId" to ci.productId,
                    "name" to ci.name,
                    "sku" to ci.sku,
                    "qty" to ci.qty,
                    "unitPriceMinor" to ci.unitPriceMinor,
                    "unitCostMinor" to ci.unitCostMinor,
                    "lineDiscountMinor" to ci.lineDiscountMinor,
                        "taxRateBps" to ci.taxRateBps,
                        "taxCalculationType" to ci.taxCalculationType.name,
                        "fixedTaxMinorPerUnit" to ci.fixedTaxMinorPerUnit,
                        "taxEnabled" to ci.taxEnabled,
                        "netLineMinor" to ci.netLineMinor
                )
            }
            bizRef.collection("sales").document(quoteId).set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "receiptNumber" to quoteNum,
                    "idempotencyKey" to quoteId,
                    "branchId" to branchId,
                    "cashierUid" to uid,
                    "cashierName" to cashierName.take(100),
                    "customerId" to (customer?.id ?: ""),
                    "customerName" to (customer?.name ?: "Walk-in Customer"),
                    "status" to "QUOTATION",
                    "subtotalMinor" to totals.subtotalMinor,
                    "discountMinor" to totals.totalDiscountMinor,
                    "taxMinor" to totals.taxMinor,
                    "totalMinor" to totals.totalMinor,
                    "paidMinor" to 0L,
                    "balanceMinor" to totals.totalMinor,
                    "refundedMinor" to 0L,
                    "costOfGoodsMinor" to totals.costOfGoodsMinor,
                    "paymentSummary" to "Quotation",
                    "syncStatus" to "SYNCHRONIZED",
                    "items" to itemMaps,
                    "notes" to notes.take(300),
                    "prescriptionRef" to "",
                    "tableName" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(quoteNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/sales")
            Result.failure(e)
        }
    }

    suspend fun markQuotationConverted(businessId: String, quoteId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("sales").document(quoteId)
                .update(
                    mapOf(
                        "status" to "CANCELLED",
                        "notes" to "Converted to POS sale",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveDiningTable(
        business: Business,
        branchId: String,
        table: DiningTable
    ): Result<String> {
        return try {
            requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val isNew = table.id.isBlank()
            val tableId = if (isNew) newDocId("tbl") else sanitizeId(table.id)
            val ref = bizRef.collection("tables").document(tableId)
            if (isNew) {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "name" to table.name.take(60),
                        "seats" to table.seats.coerceIn(1L, 40L),
                        "status" to table.status.ifBlank { "AVAILABLE" },
                        "activeOrderSummary" to table.activeOrderSummary.take(300),
                        "waiterName" to table.waiterName.take(100),
                        "kitchenStatus" to table.kitchenStatus.ifBlank { "SERVED" },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to table.name.take(60),
                        "seats" to table.seats.coerceIn(1L, 40L),
                        "status" to table.status.ifBlank { "AVAILABLE" },
                        "activeOrderSummary" to table.activeOrderSummary.take(300),
                        "waiterName" to table.waiterName.take(100),
                        "kitchenStatus" to table.kitchenStatus.ifBlank { "SERVED" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(tableId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/tables")
            Result.failure(e)
        }
    }

    suspend fun toggleProductQuarantine(
        business: Business,
        product: Product,
        quarantine: Boolean,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val batch = db.batch()
            batch.update(
                bizRef.collection("products").document(product.id),
                mapOf(
                    "isQuarantined" to quarantine,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, actorName, actorRole,
                    if (quarantine) "PHARMACY_QUARANTINE" else "PHARMACY_RELEASE",
                    "PRODUCT", product.id,
                    "${product.name} (${product.batchNumber}): $reason",
                    product.branchId
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/products/${product.id}")
            Result.failure(e)
        }
    }

    /**
     * High-security cascading user account & workspace purge across Firestore,
     * Room SQLite caches/outbox, WorkManager sync jobs, AndroidKeystore vaults,
     * DataStore preferences, and Firebase Authentication.
     */
    suspend fun deleteUserAccountCascade(): Result<Unit> {
        return try {
            val currentUser = auth.currentUser
                ?: return Result.failure(IllegalStateException("No authenticated user session found."))
            val uid = currentUser.uid

            // 1. Discover all businesses associated with this user
            val bizDocs = accessibleBusinessDocuments(uid)

            val ownedBizIds = mutableListOf<String>()
            val sharedBizIds = mutableListOf<String>()
            bizDocs.forEach { doc ->
                val ownerId = doc.getString("ownerId").orEmpty()
                if (ownerId == uid) ownedBizIds += doc.id else sharedBizIds += doc.id
            }

            // Mutable owner-deletable subcollections per firestore.rules
            val ownerDeletableSubcollections = listOf(
                "branches",
                "warehouses",
                "products",
                "customers",
                "suppliers",
                "tables",
                "risk_alerts",
                "qhse_events",
                "simulation_scenarios",
                "boms",
                "conversations",
                "marketplace_connections",
                "members",
                "warranties",
                "kpi_snapshots"
            )

            // 2. Cascade delete owned businesses & their deletable subcollections
            for (bizId in ownedBizIds) {
                val bizRef = db.collection("businesses").document(bizId)
                for (sub in ownerDeletableSubcollections) {
                    runCatching {
                        val subDocs = bizRef.collection(sub)
                            .memberScopedQuery(uid, platformAdmin = false)
                            .get()
                            .await()
                            .documents
                        subDocs.chunked(400).forEach { chunk ->
                            val batch = db.batch()
                            chunk.forEach { batch.delete(it.reference) }
                            batch.commit().await()
                        }
                    }
                }
                runCatching { bizRef.delete().await() }
            }

            // 3. Remove membership from shared businesses not owned by uid
            for (bizId in sharedBizIds) {
                val bizRef = db.collection("businesses").document(bizId)
                runCatching {
                    bizRef.update("memberUids", FieldValue.arrayRemove(uid)).await()
                }
                runCatching {
                    val memberDocs = bizRef.collection("members")
                        .memberScopedQuery(uid, platformAdmin = false)
                        .get()
                        .await()
                        .documents
                        .filter { it.getString("userId") == uid }
                    memberDocs.forEach { it.reference.delete().await() }
                }
            }

            // 4. Remove the private profile photo and profile document
            try {
                val profileRef = db.collection("users").document(uid)
                val photoPath = profileRef.get().await().getString("photoPath").orEmpty()
                deleteManagedUserProfilePhoto(uid, photoPath)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Account deletion continues if an orphaned profile image cannot be cleaned up.
            }
            val discoveryDocs = businessDiscovery(uid).get().await().documents
            discoveryDocs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            runCatching {
                db.collection("users").document(uid).delete().await()
            }

            // 5. Cancel WorkManager background jobs & wipe local Room SQLite, DataStore & vaults
            appContext?.let { ctx ->
                val syncService = space.altavox.nativebridge.services.BackgroundSyncService(ctx)
                (ownedBizIds + sharedBizIds).forEach { bizId ->
                    runCatching { syncService.cancelSync(bizId) }
                }
                runCatching {
                    ctx.filesDir?.listFiles()?.forEach { file ->
                        val isVault = file.name.startsWith("n8n_vault_") && file.name.endsWith(".enc")
                        val isConfig = space.altavox.data.automation.AutomationConfigStore.isConfigFileName(file.name)
                        if (isVault || isConfig) {
                            file.delete()
                        }
                    }
                }
                runCatching {
                    space.altavox.data.security.PosPreferencesStore(ctx).clearAll()
                }
            }

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { localDb?.clearAllTables() }
            }

            // 6. Delete Firebase Authentication user record (enforces recent authentication)
            currentUser.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Platform Super Admin & Global Broadcast Operations
    // -------------------------------------------------------------------------
    suspend fun markGlobalAnnouncementRead(announcementId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanId = sanitizeId(announcementId)
            db.collection("users").document(uid)
                .collection("announcement_reads").document(cleanId)
                .set(
                    mapOf(
                        "announcementId" to cleanId,
                        "readAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/announcement_reads")
            Result.failure(e)
        }
    }

    suspend fun publishGlobalAnnouncement(
        title: String,
        message: String,
        swahiliTitle: String = "",
        swahiliMessage: String = "",
        severity: String,
        targetRoute: String
    ): Result<String> {
        if (!platformAdminAllowed) {
            return Result.failure(SecurityException("Platform super-admin privileges required."))
        }
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Authentication required.")
            val uid = user.uid
            val email = user.email?.takeIf { it.isNotBlank() }
                ?: user.providerData.firstNotNullOfOrNull { it.email?.takeIf(String::isNotBlank) }
                ?: ""
            val cleanTitle = title.trim().take(120)
            val cleanMessage = message.trim().take(600)
            require(cleanTitle.length >= 2) { "Announcement title must be at least 2 characters." }
            require(cleanMessage.length >= 3) { "Announcement message must be at least 3 characters." }
            val cleanSeverity = severity.trim().uppercase().takeIf { it in setOf("INFO", "WARNING", "CRITICAL") } ?: "INFO"
            val cleanRoute = targetRoute.trim().uppercase().ifBlank { "DASHBOARD" }.take(40)
            val id = newDocId("ann")
            db.collection("global_announcements").document(id)
                .set(
                    mapOf(
                        "title" to cleanTitle,
                        "message" to cleanMessage,
                        "swahiliTitle" to swahiliTitle.trim().take(120),
                        "swahiliMessage" to swahiliMessage.trim().take(600),
                        "severity" to cleanSeverity,
                        "targetRoute" to cleanRoute,
                        "status" to "PUBLISHED",
                        "createdByUid" to uid,
                        "createdByEmail" to email.take(160),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "global_announcements")
            Result.failure(e)
        }
    }

    suspend fun updateGlobalAnnouncementStatus(
        announcementId: String,
        status: String
    ): Result<Unit> {
        if (!platformAdminAllowed) {
            return Result.failure(SecurityException("Platform super-admin privileges required."))
        }
        return try {
            requireUserId()
            val cleanId = sanitizeId(announcementId)
            val cleanStatus = if (status.trim().equals("ARCHIVED", ignoreCase = true)) "ARCHIVED" else "PUBLISHED"
            db.collection("global_announcements").document(cleanId)
                .update(
                    mapOf(
                        "status" to cleanStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "global_announcements/$announcementId")
            Result.failure(e)
        }
    }

    suspend fun deleteGlobalAnnouncement(announcementId: String): Result<Unit> {
        if (!platformAdminAllowed) {
            return Result.failure(SecurityException("Platform super-admin privileges required."))
        }
        return try {
            requireUserId()
            val cleanId = sanitizeId(announcementId)
            db.collection("global_announcements").document(cleanId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "global_announcements/$announcementId")
            Result.failure(e)
        }
    }

    suspend fun fetchPlatformTenantSnapshot(businessId: String): Result<TenantDiagnosticsSummary> {
        if (!platformAdminAllowed) {
            return Result.failure(SecurityException("Platform super-admin privileges required."))
        }
        return try {
            val uid = requireUserId()
            val cleanBizId = sanitizeId(businessId)
            val bizRef = db.collection("businesses").document(cleanBizId)
            var fellBack = false
            val onFallback = {
                fellBack = true
                _crossTenantRulesPending.value = true
            }
            val branchesCount = bizRef.collection("branches").resilientAdminGet(uid, true, onPermissionFallback = onFallback).size()
            val membersCount = bizRef.collection("members").resilientAdminGet(uid, true, onPermissionFallback = onFallback).size()
            val productsCount = bizRef.collection("products").resilientAdminGet(uid, true, onPermissionFallback = onFallback).size()
            val customersCount = bizRef.collection("customers").resilientAdminGet(uid, true, onPermissionFallback = onFallback).size()
            val salesSnap = bizRef.collection("sales").resilientAdminGet(uid, true, onPermissionFallback = onFallback)
            if (fellBack) {
                val bizDoc = runCatching { bizRef.get().await() }.getOrNull()
                val ownerId = bizDoc?.getString("ownerId").orEmpty()
                val memberUids = (bizDoc?.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                if (ownerId != uid && uid !in memberUids) {
                    return Result.failure(
                        SecurityException("Deploy updated firestore.rules to Firebase Console to inspect external tenant diagnostics.")
                    )
                }
            }
            val sales = salesSnap.toObjects(Sale::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val volumeMinor = sales
                .filter { it.status in setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED") }
                .sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
            Result.success(
                TenantDiagnosticsSummary(
                    businessId = cleanBizId,
                    branchCount = branchesCount,
                    memberCount = membersCount,
                    productCount = productsCount,
                    customerCount = customersCount,
                    salesCount = sales.size,
                    totalSalesVolumeMinor = volumeMinor
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "businesses/$businessId/diagnostics")
            Result.failure(e)
        }
    }

    suspend fun updateTenantEntitlements(
        businessId: String,
        subscriptionTier: String,
        isSuspended: Boolean,
        enableHrPayroll: Boolean,
        enableAssets: Boolean,
        enableFleet: Boolean,
        enableProjects: Boolean,
        enableQuality: Boolean,
        enableManufacturingBom: Boolean
    ): Result<Unit> {
        if (!platformAdminAllowed) {
            return Result.failure(SecurityException("Platform super-admin privileges required."))
        }
        return try {
            requireUserId()
            val cleanBizId = sanitizeId(businessId)
            val cleanTier = subscriptionTier.trim().uppercase()
                .takeIf { it in setOf("FREE", "STANDARD", "ENTERPRISE") } ?: "ENTERPRISE"
            db.collection("businesses").document(cleanBizId).update(
                mapOf(
                    "subscriptionTier" to cleanTier,
                    "isSuspended" to isSuspended,
                    "enableHrPayroll" to enableHrPayroll,
                    "enableAssets" to enableAssets,
                    "enableFleet" to enableFleet,
                    "enableProjects" to enableProjects,
                    "enableQuality" to enableQuality,
                    "enableManufacturingBom" to enableManufacturingBom,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId/entitlements")
            Result.failure(e)
        }
    }

    suspend fun logBackupExport(
        business: Business,
        exportType: String,
        summary: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            bizRef.collection("audit_logs").document(newDocId("aud")).set(
                auditMap(
                    business = business,
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = "EXPORT_BACKUP",
                    entityType = "BACKUP",
                    entityId = exportType.take(64),
                    details = summary.take(500),
                    branchId = ""
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses/${business.id}/audit_logs")
            Result.failure(e)
        }
    }

    suspend fun restoreWorkspaceBackup(
        business: Business,
        preview: WorkspaceBackupPreview,
        selectedModules: Set<BackupEntityModule>,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val snapshot = preview.parsedSnapshot
            val counts = mutableListOf<String>()

            if (BackupEntityModule.PRODUCTS in selectedModules && snapshot.products.isNotEmpty()) {
                val existingIds = bizRef.collection("products").get().await().documents.map { it.id }.toSet()
                var restored = 0
                for (prod in snapshot.products) {
                    val target = if (prod.id.isNotBlank() && prod.id in existingIds) prod else prod.copy(id = "")
                    saveProduct(business, target, actorName, actorRole).onSuccess { restored++ }
                }
                counts.add("$restored product(s)")
            }

            if (BackupEntityModule.CUSTOMERS in selectedModules && snapshot.customers.isNotEmpty()) {
                val existingIds = bizRef.collection("customers").get().await().documents.map { it.id }.toSet()
                var restored = 0
                for (cust in snapshot.customers) {
                    val isNew = cust.id.isBlank() || cust.id !in existingIds
                    saveCustomer(business, cust, forceCreate = isNew).onSuccess { restored++ }
                }
                counts.add("$restored customer(s)")
            }

            if (BackupEntityModule.SUPPLIERS in selectedModules && snapshot.suppliers.isNotEmpty()) {
                val existingIds = bizRef.collection("suppliers").get().await().documents.map { it.id }.toSet()
                var restored = 0
                for (sup in snapshot.suppliers) {
                    val target = if (sup.id.isNotBlank() && sup.id in existingIds) sup else sup.copy(id = "")
                    saveSupplier(business, target).onSuccess { restored++ }
                }
                counts.add("$restored supplier(s)")
            }

            if (BackupEntityModule.EXPENSES in selectedModules && snapshot.expenses.isNotEmpty()) {
                val existingIds = bizRef.collection("expenses").get().await().documents.map { it.id }.toSet()
                var restored = 0
                for (exp in snapshot.expenses) {
                    if (exp.id.isBlank() || exp.id !in existingIds) {
                        recordExpense(
                            business = business,
                            branchId = exp.branchId,
                            title = exp.title,
                            category = exp.category,
                            amountMinor = exp.amountMinor,
                            paymentMethod = exp.paymentMethod,
                            notes = exp.notes,
                            actorName = actorName,
                            actorRole = actorRole
                        ).onSuccess { restored++ }
                    }
                }
                counts.add("$restored expense(s)")
            }

            if (BackupEntityModule.BANK_ACCOUNTS in selectedModules && snapshot.bankAccounts.isNotEmpty()) {
                val existingIds = bizRef.collection("bank_accounts").get().await().documents.map { it.id }.toSet()
                var restored = 0
                for (bank in snapshot.bankAccounts) {
                    val target = if (bank.id.isNotBlank() && bank.id in existingIds) bank else bank.copy(id = "")
                    suiteRepo.saveBankAccount(business, target).onSuccess { restored++ }
                }
                counts.add("$restored bank account(s)")
            }

            if (BackupEntityModule.SETTINGS in selectedModules && snapshot.settings != null) {
                val s = snapshot.settings
                updateBusinessSettings(
                    business.copy(
                        taxRateBps = s.taxRateBps,
                        receiptFooter = s.receiptFooter,
                        allowNegativeStock = s.allowNegativeStock,
                        requireMobileMoneyRef = s.requireMobileMoneyRef
                    )
                ).getOrThrow()
                counts.add("settings")
            }

            val summary = if (counts.isEmpty()) "No matching records restored" else "Restored ${counts.joinToString(", ")}"
            bizRef.collection("audit_logs").document(newDocId("aud")).set(
                auditMap(
                    business = business,
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = "RESTORE_BACKUP",
                    entityType = "BACKUP",
                    entityId = preview.sha256Checksum.take(16),
                    details = "$summary from ${preview.businessName}".take(500),
                    branchId = ""
                )
            ).await()
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/restore")
            Result.failure(e)
        }
    }
}
