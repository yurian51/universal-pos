package space.altavox.data.remote

import androidx.room.withTransaction
import space.altavox.data.local.DebtFollowUpEntity
import space.altavox.data.local.DebtReminderEntity
import space.altavox.data.local.OfflineDebtPaymentQueueEntity
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.PosDatabase
import space.altavox.data.local.PromiseToPayEntity
import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.LoanEmiEngine
import space.altavox.domain.model.AppNotificationRecord
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.BankTransaction
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessVaultGoal
import space.altavox.domain.model.DebtFollowUpAction
import space.altavox.domain.model.DebtReminder
import space.altavox.domain.model.GrnReceiveLineInput
import space.altavox.domain.model.InventoryStocktake
import space.altavox.domain.model.InventoryStocktakeLine
import space.altavox.domain.model.ChequeEntry
import space.altavox.domain.model.LoanAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.PartyItemRate
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PartyTransfer
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.PurchaseLineInput
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.PurchaseReturn
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.StockCountLineInput
import space.altavox.domain.model.StoreOrder
import space.altavox.domain.model.Supplier
import space.altavox.domain.model.TaxGroup
import space.altavox.domain.model.TaxRate
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/**
 * Modular Firestore repository for Universal POS business suite operational modules:
 * Sale Orders / Pro-forma / Delivery Challans / Recurring Invoices,
 * Multi-item Purchases & Debit Notes (Purchase Returns),
 * Party Payment-In / Payment-Out, Bank Accounts & Contra Transfers,
 * Cheques, Other Income, Stock Count audits, and Online Store Orders.
 */
class BusinessSuiteRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val localDb: PosDatabase? = null,
    private val onAdminRulesFallback: () -> Unit = {}
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    private fun requireUserId(): String = requireUid()

    private val platformAdminAllowed: Boolean
        get() = PlatformAdminSession.isPlatformAdminFor(auth.currentUser?.uid)

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { UUID.randomUUID().toString() }

    private fun <T> safeFlow(path: String, block: (String) -> Flow<List<T>>): Flow<List<T>> = flow {
        val uid = requireUid()
        emitAll(
            block(uid).catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val ex = fsErr ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.LIST, path)
                }
                throw error
            }
        )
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
    // Real-time Observation Streams
    // -------------------------------------------------------------------------
    fun observeInventoryStocktakes(businessId: String): Flow<List<InventoryStocktake>> {
        return safeFlow("businesses/$businessId/stocktakes") { uid ->
            db.collection("businesses").document(businessId).collection("stocktakes")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(InventoryStocktake::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeVaultGoals(businessId: String): Flow<List<BusinessVaultGoal>> {
        return safeFlow("businesses/$businessId/vault_goals") { uid ->
            db.collection("businesses").document(businessId).collection("vault_goals")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(BusinessVaultGoal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeSaleDocuments(businessId: String): Flow<List<SaleDocument>> {
        return safeFlow("businesses/$businessId/sale_documents") { uid ->
            db.collection("businesses").document(businessId).collection("sale_documents")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(SaleDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observePartyPayments(businessId: String): Flow<List<PartyPayment>> {
        return safeFlow("businesses/$businessId/party_payments") { uid ->
            db.collection("businesses").document(businessId).collection("party_payments")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(PartyPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observePurchaseReturns(businessId: String): Flow<List<PurchaseReturn>> {
        return safeFlow("businesses/$businessId/purchase_returns") { uid ->
            db.collection("businesses").document(businessId).collection("purchase_returns")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(PurchaseReturn::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeBankAccounts(businessId: String): Flow<List<BankAccount>> {
        return safeFlow("businesses/$businessId/bank_accounts") { uid ->
            db.collection("businesses").document(businessId).collection("bank_accounts")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeChequeEntries(businessId: String): Flow<List<ChequeEntry>> {
        return safeFlow("businesses/$businessId/cheque_entries") { uid ->
            db.collection("businesses").document(businessId).collection("cheque_entries")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(ChequeEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeOtherIncomes(businessId: String): Flow<List<OtherIncome>> {
        return safeFlow("businesses/$businessId/other_incomes") { uid ->
            db.collection("businesses").document(businessId).collection("other_incomes")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(OtherIncome::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeStoreOrders(businessId: String): Flow<List<StoreOrder>> {
        return safeFlow("businesses/$businessId/store_orders") { uid ->
            db.collection("businesses").document(businessId).collection("store_orders")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(StoreOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeLoanAccounts(businessId: String): Flow<List<LoanAccount>> {
        return safeFlow("businesses/$businessId/loan_accounts") { uid ->
            db.collection("businesses").document(businessId).collection("loan_accounts")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(LoanAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeBankTransactions(businessId: String): Flow<List<BankTransaction>> {
        return safeFlow("businesses/$businessId/bank_transactions") { uid ->
            db.collection("businesses").document(businessId).collection("bank_transactions")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(BankTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observePartyItemRates(businessId: String): Flow<List<PartyItemRate>> {
        return safeFlow("businesses/$businessId/party_item_rates") { uid ->
            db.collection("businesses").document(businessId).collection("party_item_rates")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(PartyItemRate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observePartyTransfers(businessId: String): Flow<List<PartyTransfer>> {
        return safeFlow("businesses/$businessId/party_transfers") { uid ->
            db.collection("businesses").document(businessId).collection("party_transfers")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(PartyTransfer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeTaxRates(businessId: String): Flow<List<TaxRate>> {
        return safeFlow("businesses/$businessId/tax_rates") { uid ->
            db.collection("businesses").document(businessId).collection("tax_rates")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(TaxRate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeTaxGroups(businessId: String): Flow<List<TaxGroup>> {
        return safeFlow("businesses/$businessId/tax_groups") { uid ->
            db.collection("businesses").document(businessId).collection("tax_groups")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(TaxGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeAppNotifications(businessId: String): Flow<List<AppNotificationRecord>> {
        return safeFlow("businesses/$businessId/notifications") { uid ->
            db.collection("businesses").document(businessId).collection("notifications")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                    it.toObjects(AppNotificationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }
    }

    fun observeDebtReminders(businessId: String): Flow<List<DebtReminder>> {
        return safeFlow("businesses/$businessId/debt_reminders") { uid ->
            db.collection("businesses").document(businessId).collection("debt_reminders")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) { snap ->
                    val list = snap.toObjects(DebtReminder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    runCatching {
                        localDb?.debtReminderDao()?.upsertAll(
                            list.map { r ->
                                DebtReminderEntity(
                                    id = r.id,
                                    businessId = r.businessId,
                                    customerId = r.customerId,
                                    customerName = r.customerName,
                                    customerPhone = r.customerPhone,
                                    saleId = r.saleId,
                                    receiptNumber = r.receiptNumber,
                                    title = r.title,
                                    message = r.message,
                                    channel = r.channel,
                                    scheduledEpochMs = r.scheduledEpochMs,
                                    dueDateIso = r.dueDateIso,
                                    amountDueMinor = r.amountDueMinor,
                                    status = r.status,
                                    snoozedUntilEpochMs = r.snoozedUntilEpochMs,
                                    updatedEpochMs = r.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                                )
                            }
                        )
                    }
                    list
                }
        }
    }

    fun observePromisesToPay(businessId: String): Flow<List<PromiseToPay>> {
        return safeFlow("businesses/$businessId/promises_to_pay") { uid ->
            db.collection("businesses").document(businessId).collection("promises_to_pay")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) { snap ->
                    val list = snap.toObjects(PromiseToPay::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    runCatching {
                        localDb?.promiseToPayDao()?.upsertAll(
                            list.map { p ->
                                PromiseToPayEntity(
                                    id = p.id,
                                    businessId = p.businessId,
                                    customerId = p.customerId,
                                    customerName = p.customerName,
                                    saleId = p.saleId,
                                    receiptNumber = p.receiptNumber,
                                    promisedAmountMinor = p.promisedAmountMinor,
                                    fulfilledAmountMinor = p.fulfilledAmountMinor,
                                    promisedDateIso = p.promisedDateIso,
                                    status = p.status,
                                    note = p.note,
                                    updatedEpochMs = p.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                                )
                            }
                        )
                    }
                    list
                }
        }
    }

    fun observeDebtFollowUps(businessId: String): Flow<List<DebtFollowUpAction>> {
        return safeFlow("businesses/$businessId/debt_follow_ups") { uid ->
            db.collection("businesses").document(businessId).collection("debt_follow_ups")
                .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) { snap ->
                    val list = snap.toObjects(DebtFollowUpAction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    runCatching {
                        localDb?.debtFollowUpDao()?.upsertAll(
                            list.map { f ->
                                DebtFollowUpEntity(
                                    id = f.id,
                                    businessId = f.businessId,
                                    customerId = f.customerId,
                                    customerName = f.customerName,
                                    saleId = f.saleId,
                                    channel = f.channel,
                                    outcome = f.outcome,
                                    recoveryStage = f.recoveryStage,
                                    messagePreview = f.messagePreview,
                                    note = f.note,
                                    performedByUid = f.performedByUid,
                                    performedByName = f.performedByName,
                                    actionEpochMs = f.actionEpochMs
                                )
                            }
                        )
                    }
                    list
                }
        }
    }

    fun observeOfflineDebtPayments(businessId: String): Flow<List<OfflineDebtPaymentQueueEntity>> =
        localDb?.offlineDebtPaymentQueueDao()?.observePending(businessId) ?: flow { emit(emptyList()) }

    // -------------------------------------------------------------------------
    // Sales Documents (Sale Orders, Pro-forma, Delivery Challans, Recurring)
    // -------------------------------------------------------------------------
    suspend fun saveSaleDocument(
        business: Business,
        doc: SaleDocument,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUid()
            require(doc.items.isNotEmpty()) { "Document must contain at least one line item." }
            val bizRef = db.collection("businesses").document(business.id)
            val isNew = doc.id.isBlank()
            val docId = if (isNew) newDocId("sdoc") else sanitizeId(doc.id)
            val prefix = when (doc.docType) {
                "SALE_ORDER" -> "SO"
                "PROFORMA" -> "PF"
                "DELIVERY_CHALLAN" -> "DC"
                else -> "RECINV"
            }
            val docNumber = doc.docNumber.ifBlank {
                "$prefix-${System.currentTimeMillis().toString().takeLast(6)}"
            }
            val ref = bizRef.collection("sale_documents").document(docId)
            if (isNew) {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "docType" to doc.docType,
                        "docNumber" to docNumber.take(64),
                        "branchId" to doc.branchId,
                        "createdByUid" to uid,
                        "createdByName" to actorName.take(100),
                        "customerId" to doc.customerId.take(128),
                        "customerName" to doc.customerName.ifBlank { "Walk-in Customer" }.take(120),
                        "customerPhone" to doc.customerPhone.take(40),
                        "shippingAddress" to doc.shippingAddress.take(240),
                        "driverName" to doc.driverName.take(100),
                        "vehicleNumber" to doc.vehicleNumber.take(40),
                        "dueDateIso" to doc.dueDateIso.take(32),
                        "recurrenceDays" to doc.recurrenceDays.coerceIn(0L, 366L),
                        "status" to doc.status.ifBlank { "OPEN" },
                        "convertedSaleId" to "",
                        "subtotalMinor" to doc.subtotalMinor.coerceAtLeast(0L),
                        "discountMinor" to doc.discountMinor.coerceAtLeast(0L),
                        "taxMinor" to doc.taxMinor.coerceAtLeast(0L),
                        "totalMinor" to doc.totalMinor.coerceAtLeast(0L),
                        "advancePaidMinor" to doc.advancePaidMinor.coerceAtLeast(0L),
                        "items" to doc.items.take(100),
                        "notes" to doc.notes.take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                bizRef.collection("audit_logs").document(newDocId("aud")).set(
                    auditMap(
                        business, uid, actorName, actorRole,
                        "CREATE_${doc.docType}", "SALE_DOCUMENT", docId,
                        "Created $docNumber for ${doc.customerName.ifBlank { "Walk-in" }}",
                        doc.branchId
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "status" to doc.status,
                        "convertedSaleId" to doc.convertedSaleId.take(128),
                        "customerId" to doc.customerId.take(128),
                        "customerName" to doc.customerName.take(120),
                        "customerPhone" to doc.customerPhone.take(40),
                        "shippingAddress" to doc.shippingAddress.take(240),
                        "driverName" to doc.driverName.take(100),
                        "vehicleNumber" to doc.vehicleNumber.take(40),
                        "dueDateIso" to doc.dueDateIso.take(32),
                        "recurrenceDays" to doc.recurrenceDays.coerceIn(0L, 366L),
                        "items" to doc.items.take(100),
                        "subtotalMinor" to doc.subtotalMinor.coerceAtLeast(0L),
                        "discountMinor" to doc.discountMinor.coerceAtLeast(0L),
                        "taxMinor" to doc.taxMinor.coerceAtLeast(0L),
                        "totalMinor" to doc.totalMinor.coerceAtLeast(0L),
                        "advancePaidMinor" to doc.advancePaidMinor.coerceAtLeast(0L),
                        "notes" to doc.notes.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/sale_documents")
            Result.failure(e)
        }
    }

    suspend fun updateSaleDocumentStatus(
        business: Business,
        docId: String,
        newStatus: String
    ): Result<Unit> {
        return try {
            requireUserId()
            db.collection("businesses").document(business.id)
                .collection("sale_documents").document(docId)
                .update(
                    mapOf(
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/sale_documents/$docId")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Multi-Item Purchase Order / Purchase Bill + Purchase Return (Debit Note)
    // -------------------------------------------------------------------------
    suspend fun createMultiItemPurchaseAtomic(
        business: Business,
        supplier: Supplier,
        branchId: String,
        lines: List<PurchaseLineInput>,
        paidMinor: Long,
        invoiceNumber: String,
        notes: String,
        receiveImmediately: Boolean,
        actorName: String,
        actorRole: String,
        initialStatus: String = if (receiveImmediately) "RECEIVED" else "ORDERED"
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(lines.isNotEmpty()) { "Add at least one product line to purchase." }
            require(lines.all { it.orderedQty > 0L && it.unitCostMinor >= 0L }) {
                "Each purchase line must have positive quantity and valid cost."
            }
            require(lines.none { it.product.isService || it.product.itemType.equals("SERVICE", ignoreCase = true) }) {
                "Services cannot be ordered from suppliers. Select physical products only."
            }
            require(lines.all { it.product.name.trim().isNotEmpty() }) {
                "Each purchase line must have a valid product name."
            }
            val effectiveStatus = when {
                receiveImmediately -> "RECEIVED"
                initialStatus in setOf("REQUESTED", "APPROVED", "ORDERED") -> initialStatus
                else -> "ORDERED"
            }
            val resolvedLines = lines.map { line ->
                val isNewCustomProduct = line.product.id.isBlank()
                val resolvedId = if (isNewCustomProduct) newDocId("prd") else line.product.id
                Triple(line, resolvedId, isNewCustomProduct)
            }
            val totalCost = lines.sumOf { it.orderedQty * it.unitCostMinor }
            val cappedPaid = if (effectiveStatus == "REQUESTED") 0L else paidMinor.coerceIn(0L, totalCost)
            val poId = newDocId("po")
            val poPrefix = if (effectiveStatus == "REQUESTED") "PR" else "PO"
            val poNum = "$poPrefix-${System.currentTimeMillis().toString().takeLast(6)}"
            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(poId)
            val supRef = bizRef.collection("suppliers").document(supplier.id)

            db.runTransaction { tx ->
                // 1. All reads before writes (existing catalog products only; custom lines are created fresh)
                val supSnap = tx.get(supRef)
                val existingProdReads = resolvedLines
                    .filter { !it.third }
                    .map { (line, pid, _) ->
                        val pRef = bizRef.collection("products").document(pid)
                        Triple(line, pid, pRef) to tx.get(pRef)
                    }
                val existingSnapsById = existingProdReads.associate { (triple, snap) -> triple.second to (triple.third to snap) }

                // Reject any server-side SERVICE document before any write
                for ((triple, snap) in existingProdReads) {
                    val (line, _, _) = triple
                    if (snap.exists() && snap.getString("itemType")?.equals("SERVICE", ignoreCase = true) == true) {
                        throw IllegalStateException("${line.product.name} is a service and cannot be ordered from a supplier.")
                    }
                    if (effectiveStatus == "RECEIVED" && !snap.exists()) {
                        throw IllegalStateException("Product ${line.product.name} not found.")
                    }
                }

                // 2. Updates for existing products / atomic creation for newly typed physical goods
                for ((line, pid, isNewCustom) in resolvedLines) {
                    val pRef = bizRef.collection("products").document(pid)
                    val cleanName = line.product.name.trim().take(160)
                    val cleanUnit = line.product.unit.trim().ifBlank { "Pcs" }.take(30)
                    val cleanCategory = line.product.category.trim().ifBlank { "General" }.take(80)
                    if (isNewCustom) {
                        val initialStock = if (effectiveStatus == "RECEIVED") line.orderedQty else 0L
                        val cleanSku = line.product.sku.trim().ifBlank { "PO-${pid.takeLast(6).uppercase()}" }.take(64)
                        tx.set(
                            pRef,
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "branchId" to branchId,
                                "warehouseId" to line.product.warehouseId,
                                "itemType" to "PRODUCT",
                                "description" to line.product.description.take(500),
                                "name" to cleanName,
                                "sku" to cleanSku,
                                "barcode" to line.product.barcode.take(64),
                                "category" to cleanCategory,
                                "unit" to cleanUnit,
                                "purchasePriceMinor" to line.unitCostMinor.coerceAtLeast(0L),
                                "sellingPriceMinor" to line.product.sellingPriceMinor.coerceAtLeast(0L),
                                "wholesalePriceMinor" to line.product.wholesalePriceMinor.coerceAtLeast(0L),
                                "taxRateBps" to line.taxRateBps.coerceIn(0L, 5000L),
                                "stockQty" to initialStock,
                                "minStockLevel" to 5L,
                                "damagedQty" to 0L,
                                "expiredQty" to 0L,
                                "isActive" to true,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        if (effectiveStatus == "RECEIVED") {
                            tx.set(
                                bizRef.collection("stock_movements").document(newDocId("mov")),
                                mapOf(
                                    "businessId" to business.id,
                                    "ownerId" to business.ownerId,
                                    "memberUids" to business.memberUids,
                                    "productId" to pid,
                                    "productName" to cleanName,
                                    "branchId" to branchId,
                                    "warehouseId" to line.product.warehouseId,
                                    "targetBranchId" to "",
                                    "type" to "PURCHASE_RECEIVE",
                                    "quantityDelta" to line.orderedQty,
                                    "previousQty" to 0L,
                                    "newQty" to line.orderedQty,
                                    "reason" to "Purchase Bill $poNum (${supplier.name}) — New Product".take(240),
                                    "referenceId" to poId,
                                    "batchNumber" to "",
                                    "performedByUid" to uid,
                                    "performedByName" to actorName.take(100),
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    } else if (effectiveStatus == "RECEIVED") {
                        val (_, snap) = existingSnapsById.getValue(pid)
                        val prevQty = snap.getLong("stockQty") ?: 0L
                        val newQty = prevQty + line.orderedQty
                        tx.update(
                            pRef,
                            mapOf(
                                "stockQty" to newQty,
                                "purchasePriceMinor" to line.unitCostMinor,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            bizRef.collection("stock_movements").document(newDocId("mov")),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "productId" to pid,
                                "productName" to cleanName,
                                "branchId" to branchId,
                                "warehouseId" to line.product.warehouseId,
                                "targetBranchId" to "",
                                "type" to "PURCHASE_RECEIVE",
                                "quantityDelta" to line.orderedQty,
                                "previousQty" to prevQty,
                                "newQty" to newQty,
                                "reason" to "Purchase Bill $poNum (${supplier.name})".take(240),
                                "referenceId" to poId,
                                "batchNumber" to line.product.batchNumber,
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
                    val balanceAdd = if (effectiveStatus == "RECEIVED") (totalCost - cappedPaid) else 0L
                    tx.update(
                        supRef,
                        mapOf(
                            "totalPurchasedMinor" to (curTotal + if (effectiveStatus == "RECEIVED") totalCost else 0L),
                            "outstandingBalanceMinor" to (curBal + balanceAdd),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val itemMaps = resolvedLines.map { (line, pid, _) ->
                    val recQty = if (effectiveStatus == "RECEIVED") line.orderedQty else 0L
                    mapOf(
                        "productId" to pid,
                        "productName" to line.product.name.trim().take(160),
                        "unit" to line.product.unit.trim().ifBlank { "Pcs" }.take(30),
                        "orderedQty" to line.orderedQty,
                        "receivedQty" to recQty,
                        "unitCostMinor" to line.unitCostMinor
                    )
                }

                tx.set(
                    poRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "poNumber" to poNum,
                        "supplierId" to supplier.id,
                        "supplierName" to supplier.name.take(120),
                        "branchId" to branchId,
                        "warehouseId" to (lines.firstOrNull()?.product?.warehouseId ?: ""),
                        "status" to effectiveStatus,
                        "qcStatus" to if (effectiveStatus == "RECEIVED") "PASSED" else "PENDING",
                        "qcNotes" to "",
                        "approvedByUid" to if (effectiveStatus != "REQUESTED") uid else "",
                        "approvedByName" to if (effectiveStatus != "REQUESTED") actorName.take(100) else "",
                        "receivedByName" to if (effectiveStatus == "RECEIVED") actorName.take(100) else "",
                        "totalCostMinor" to totalCost,
                        "paidAmountMinor" to cappedPaid,
                        "balanceMinor" to (totalCost - cappedPaid).coerceAtLeast(0L),
                        "invoiceNumber" to invoiceNumber.take(80),
                        "notes" to notes.take(300),
                        "items" to itemMaps,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (effectiveStatus == "RECEIVED" && totalCost > 0L) {
                    val jrn = AccountingEngine.buildPurchaseReceiveJournal(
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
                            "entryNumber" to jrn.entryNumber,
                            "sourceType" to jrn.sourceType,
                            "sourceId" to jrn.sourceId,
                            "description" to jrn.description,
                            "totalDebitMinor" to jrn.totalDebitMinor,
                            "totalCreditMinor" to jrn.totalCreditMinor,
                            "lines" to jrn.lines,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "CREATE_PURCHASE", "PURCHASE", poId,
                        "$poNum [$effectiveStatus] (${lines.size} items) from ${supplier.name}, total=$totalCost",
                        branchId
                    )
                )
            }.await()
            Result.success(poNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/purchases")
            Result.failure(e)
        }
    }

    suspend fun approvePurchaseOrderAtomic(
        business: Business,
        purchase: PurchaseOrder,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(purchase.id)
            db.runTransaction { tx ->
                val snap = tx.get(poRef)
                val status = snap.getString("status") ?: "ORDERED"
                if (status != "REQUESTED") {
                    throw IllegalStateException("Only REQUESTED purchase requests can be approved (current: $status).")
                }
                tx.update(
                    poRef,
                    mapOf(
                        "status" to "ORDERED",
                        "approvedByUid" to uid,
                        "approvedByName" to actorName.take(100),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "APPROVE_PURCHASE", "PURCHASE", purchase.id,
                        "Approved ${purchase.poNumber} -> ORDERED",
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

    suspend fun receivePurchasePartialAtomic(
        business: Business,
        purchase: PurchaseOrder,
        receiveLines: List<GrnReceiveLineInput>,
        qcStatus: String,
        qcNotes: String,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanQc = qcStatus.takeIf { it in setOf("PASSED", "HOLD", "FAILED") } ?: "PASSED"
            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(purchase.id)
            val supRef = bizRef.collection("suppliers").document(purchase.supplierId)
            val requestedByProd = receiveLines.associate { it.productId to it.receiveNowQty }

            val nextStatusResult = db.runTransaction { tx ->
                val poSnap = tx.get(poRef)
                val status = poSnap.getString("status") ?: "ORDERED"
                if (status == "RECEIVED" || status == "CANCELLED" || status == "RETURNED") {
                    throw IllegalStateException("Purchase order is already $status.")
                }
                val plan = AccountingEngine.planPartialGrn(
                    existingItems = purchase.items,
                    requestedReceiveQtyByProduct = requestedByProd,
                    totalCostMinor = purchase.totalCostMinor,
                    paidAmountMinor = purchase.paidAmountMinor,
                    qcStatus = cleanQc
                )
                if (cleanQc != "FAILED" && plan.receivedDeltaByProduct.isEmpty()) {
                    throw IllegalStateException("Enter at least one quantity greater than zero to receive.")
                }
                val prodReads = plan.receivedDeltaByProduct.map { (pid, delta) ->
                    val pRef = bizRef.collection("products").document(pid)
                    Triple(pRef, delta, pid) to tx.get(pRef)
                }
                val supSnap = tx.get(supRef)

                tx.update(
                    poRef,
                    mapOf(
                        "status" to if (cleanQc == "FAILED") status else plan.nextStatus,
                        "qcStatus" to cleanQc,
                        "qcNotes" to qcNotes.take(300),
                        "receivedByName" to actorName.take(100),
                        "items" to plan.updatedItems,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((triple, prodSnap) in prodReads) {
                    val (pRef, delta, pid) = triple
                    if (prodSnap.exists() && delta > 0L) {
                        val prevQty = prodSnap.getLong("stockQty") ?: 0L
                        val nextQty = prevQty + delta
                        val pname = prodSnap.getString("name") ?: pid
                        tx.update(pRef, mapOf("stockQty" to nextQty, "updatedAt" to FieldValue.serverTimestamp()))
                        tx.set(
                            bizRef.collection("stock_movements").document(newDocId("mov")),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "productId" to pid,
                                "productName" to pname.take(160),
                                "branchId" to purchase.branchId,
                                "warehouseId" to purchase.warehouseId,
                                "targetBranchId" to "",
                                "type" to "PURCHASE_RECEIVE",
                                "quantityDelta" to delta,
                                "previousQty" to prevQty,
                                "newQty" to nextQty,
                                "reason" to "GRN ${purchase.poNumber} (QC: $cleanQc)".take(240),
                                "referenceId" to purchase.id,
                                "batchNumber" to "",
                                "performedByUid" to uid,
                                "performedByName" to actorName.take(100),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (supSnap.exists() && plan.newlyReceivedValueMinor > 0L) {
                    val curTotal = supSnap.getLong("totalPurchasedMinor") ?: 0L
                    val curBal = supSnap.getLong("outstandingBalanceMinor") ?: 0L
                    tx.update(
                        supRef,
                        mapOf(
                            "totalPurchasedMinor" to (curTotal + plan.newlyReceivedValueMinor),
                            "outstandingBalanceMinor" to (curBal + plan.supplierPayableAddMinor),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (plan.newlyReceivedValueMinor > 0L) {
                    val poJournal = AccountingEngine.buildPurchaseReceiveJournal(
                        purchaseId = purchase.id,
                        poNumber = purchase.poNumber,
                        totalCostMinor = plan.newlyReceivedValueMinor,
                        paidMinor = plan.prepaidOffsetUsedMinor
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
                            "description" to "${poJournal.description} (QC: $cleanQc)".take(240),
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
                        "GRN_RECEIVE", "PURCHASE", purchase.id,
                        "GRN ${purchase.poNumber} status=${plan.nextStatus} qc=$cleanQc value=${plan.newlyReceivedValueMinor}",
                        purchase.branchId
                    )
                )
                if (cleanQc == "FAILED") "QC_FAILED" else plan.nextStatus
            }.await()
            Result.success(nextStatusResult)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/purchases/${purchase.id}")
            Result.failure(e)
        }
    }

    suspend fun createPurchaseReturnAtomic(
        business: Business,
        purchaseId: String,
        poNumber: String,
        supplier: Supplier,
        branchId: String,
        productId: String,
        productName: String,
        returnQty: Long,
        unitCostMinor: Long,
        refundReceivedMinor: Long,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(returnQty > 0L && unitCostMinor > 0L) { "Return quantity and unit cost must be positive." }
            val totalReturnMinor = returnQty * unitCostMinor
            val cappedCashRefund = refundReceivedMinor.coerceIn(0L, totalReturnMinor)
            val returnId = newDocId("pret")
            val returnNumber = "DN-${System.currentTimeMillis().toString().takeLast(6)}"
            val bizRef = db.collection("businesses").document(business.id)
            val prodRef = bizRef.collection("products").document(productId)
            val supRef = bizRef.collection("suppliers").document(supplier.id)
            val poRef = if (purchaseId.isNotBlank()) bizRef.collection("purchases").document(purchaseId) else null

            db.runTransaction { tx ->
                val prodSnap = tx.get(prodRef)
                val supSnap = tx.get(supRef)
                val poSnap = poRef?.let { tx.get(it) }

                if (!prodSnap.exists()) throw IllegalStateException("Product $productName not found.")
                val prevQty = prodSnap.getLong("stockQty") ?: 0L
                if (prevQty < returnQty) {
                    throw IllegalStateException("Cannot return $returnQty units; only $prevQty in stock.")
                }
                val newQty = prevQty - returnQty

                tx.update(
                    prodRef,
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
                        "productId" to productId,
                        "productName" to productName.take(160),
                        "branchId" to branchId,
                        "warehouseId" to (prodSnap.getString("warehouseId") ?: ""),
                        "targetBranchId" to "",
                        "type" to "ADJUSTMENT",
                        "quantityDelta" to -returnQty,
                        "previousQty" to prevQty,
                        "newQty" to newQty,
                        "reason" to "Debit Note $returnNumber: ${reason.ifBlank { "Supplier return" }}".take(240),
                        "referenceId" to returnId,
                        "batchNumber" to (prodSnap.getString("batchNumber") ?: ""),
                        "performedByUid" to uid,
                        "performedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val apReduction = (totalReturnMinor - cappedCashRefund).coerceAtLeast(0L)
                if (supSnap.exists()) {
                    val curBal = supSnap.getLong("outstandingBalanceMinor") ?: 0L
                    tx.update(
                        supRef,
                        mapOf(
                            "outstandingBalanceMinor" to (curBal - apReduction).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (poRef != null && poSnap != null && poSnap.exists() && poSnap.getString("status") == "RECEIVED") {
                    tx.update(
                        poRef,
                        mapOf(
                            "notes" to "Debit Note $returnNumber ($returnQty x $productName)".take(300),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("purchase_returns").document(returnId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "returnNumber" to returnNumber,
                        "purchaseId" to purchaseId.ifBlank { returnId },
                        "poNumber" to poNumber.ifBlank { returnNumber },
                        "supplierId" to supplier.id,
                        "supplierName" to supplier.name.take(120),
                        "branchId" to branchId,
                        "reason" to reason.ifBlank { "Defective / Excess Stock Return" }.take(240),
                        "totalAmountMinor" to totalReturnMinor,
                        "refundReceivedMinor" to cappedCashRefund,
                        "items" to listOf(
                            mapOf(
                                "productId" to productId,
                                "productName" to productName,
                                "qty" to returnQty,
                                "unitCostMinor" to unitCostMinor
                            )
                        ),
                        "recordedByUid" to uid,
                        "recordedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val jrn = AccountingEngine.buildPurchaseReturnJournal(
                    returnId = returnId,
                    returnNumber = returnNumber,
                    supplierName = supplier.name,
                    totalAmountMinor = totalReturnMinor,
                    refundCashMinor = cappedCashRefund
                )
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "entryNumber" to jrn.entryNumber,
                        "sourceType" to jrn.sourceType,
                        "sourceId" to jrn.sourceId,
                        "description" to jrn.description,
                        "totalDebitMinor" to jrn.totalDebitMinor,
                        "totalCreditMinor" to jrn.totalCreditMinor,
                        "lines" to jrn.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "PURCHASE_RETURN", "PURCHASE_RETURN", returnId,
                        "Debit Note $returnNumber to ${supplier.name}: $totalReturnMinor",
                        branchId
                    )
                )
            }.await()
            Result.success(returnNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/purchase_returns")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Party Payments (Payment-In & Payment-Out)
    // -------------------------------------------------------------------------
    suspend fun recordPartyPaymentAtomic(
        business: Business,
        direction: String, // IN or OUT
        partyType: String, // CUSTOMER or SUPPLIER
        partyId: String,
        partyName: String,
        branchId: String,
        amountMinor: Long,
        method: String,
        bankAccountId: String,
        referenceNo: String,
        linkedPurchaseId: String,
        notes: String,
        activeCashSessionId: String?,
        actorName: String,
        actorRole: String,
        invoiceAllocations: List<Map<String, Any>> = emptyList(),
        idempotencyKey: String = "",
        isOfflineMode: Boolean = false
    ): Result<String> {
        val cleanIdem = idempotencyKey.trim().ifBlank { "ppidem_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        if (isOfflineMode && direction == "IN" && partyType == "CUSTOMER") {
            return queueOfflineDebtPayment(
                business = business,
                branchId = branchId,
                partyId = partyId,
                partyName = partyName,
                amountMinor = amountMinor,
                method = method,
                bankAccountId = bankAccountId,
                referenceNo = referenceNo,
                notes = notes,
                invoiceAllocations = invoiceAllocations,
                idempotencyKey = cleanIdem,
                actorName = actorName
            )
        }
        return try {
            val uid = requireUserId()
            require(amountMinor > 0L) { "Payment amount must be greater than zero." }
            val paymentId = newDocId("pp")
            val docPrefix = if (direction == "IN") business.prefixFor("PAYMENT_IN") else business.prefixFor("PAYMENT_OUT")
            val receiptNum = "$docPrefix-${System.currentTimeMillis().toString().takeLast(6)}"
            val bizRef = db.collection("businesses").document(business.id)
            val partyCol = if (partyType == "CUSTOMER") "customers" else "suppliers"
            val partyRef = bizRef.collection(partyCol).document(partyId)
            val bankRef = bankAccountId.takeIf { it.isNotBlank() && method != "CASH" }?.let {
                bizRef.collection("bank_accounts").document(it)
            }
            val sessionRef = activeCashSessionId?.takeIf { it.isNotBlank() && method == "CASH" }?.let {
                bizRef.collection("cash_sessions").document(it)
            }
            val poRef = linkedPurchaseId.takeIf { it.isNotBlank() && direction == "OUT" }?.let {
                bizRef.collection("purchases").document(it)
            }

            // Compute normalized or FIFO invoice allocations before entering transaction
            val parsedExplicitAllocs = invoiceAllocations.mapNotNull { alloc ->
                val sid = ((alloc["docId"] ?: alloc["invoiceId"] ?: alloc["saleId"]) as? String)?.trim()
                val amt = (alloc["allocatedMinor"] as? Number)?.toLong()
                    ?: (alloc["amountMinor"] as? Number)?.toLong()
                    ?: 0L
                val rec = (alloc["receiptNumber"] as? String).orEmpty()
                if (!sid.isNullOrBlank() && amt > 0L) Triple(sid, rec, amt) else null
            }

            val resolvedAllocations: List<Map<String, Any>> = if (direction == "IN" && partyType == "CUSTOMER" && parsedExplicitAllocs.isEmpty()) {
                val openSales = runCatching {
                    bizRef.collection("sales")
                        .whereArrayContains("memberUids", uid)
                        .whereEqualTo("customerId", partyId)
                        .get().await()
                        .toObjects(Sale::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrDefault(emptyList())
                CustomerDebtEngine.planFifoAllocation(amountMinor, openSales).map { item ->
                    mapOf(
                        "docId" to item.saleId,
                        "receiptNumber" to item.receiptNumber,
                        "allocatedMinor" to item.allocatedMinor
                    )
                }
            } else {
                parsedExplicitAllocs.map { (sid, rec, amt) ->
                    mapOf(
                        "docId" to sid,
                        "receiptNumber" to rec,
                        "allocatedMinor" to amt
                    )
                }
            }

            db.runTransaction { tx ->
                val partySnap = tx.get(partyRef)
                val bankSnap = bankRef?.let { tx.get(it) }
                val sessionSnap = sessionRef?.let { tx.get(it) }
                val poSnap = poRef?.let { tx.get(it) }

                val saleAllocSnaps = if (direction == "IN") {
                    resolvedAllocations.mapNotNull { alloc ->
                        val sid = alloc["docId"] as? String
                        val amt = (alloc["allocatedMinor"] as? Number)?.toLong() ?: 0L
                        if (!sid.isNullOrBlank() && amt > 0L) {
                            val sRef = bizRef.collection("sales").document(sid)
                            Triple(sRef, amt, tx.get(sRef))
                        } else null
                    }
                } else emptyList()

                if (partySnap.exists()) {
                    val curBal = partySnap.getLong("outstandingBalanceMinor") ?: 0L
                    val nextBal = (curBal - amountMinor).coerceAtLeast(0L)
                    val partyUpdates = mutableMapOf<String, Any>(
                        "outstandingBalanceMinor" to nextBal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (direction == "IN" && partyType == "CUSTOMER") {
                        val curPayments = partySnap.getLong("totalPaymentsMinor") ?: 0L
                        partyUpdates["totalPaymentsMinor"] = curPayments + amountMinor
                        partyUpdates["lastPaymentEpochMs"] = System.currentTimeMillis()
                    }
                    tx.update(partyRef, partyUpdates)
                }

                for ((sRef, amt, sSnap) in saleAllocSnaps) {
                    if (sSnap.exists()) {
                        val sTotal = sSnap.getLong("totalMinor") ?: 0L
                        val curPaid = sSnap.getLong("paidMinor") ?: 0L
                        val curDue = sSnap.getLong("dueAmountMinor")
                            ?: (sTotal - curPaid).coerceAtLeast(0L)
                        val applied = amt.coerceAtMost(curDue).coerceAtLeast(0L)
                        if (applied > 0L) {
                            val nextDue = (curDue - applied).coerceAtLeast(0L)
                            val nextPaid = (curPaid + applied).coerceAtMost(sTotal)
                            val nextStatus = CustomerDebtEngine.resolvePaymentStatus(
                                totalMinor = sTotal,
                                paidMinor = nextPaid,
                                dueAmountMinor = nextDue,
                                saleStatus = sSnap.getString("status") ?: "COMPLETED"
                            )
                            tx.update(
                                sRef,
                                mapOf(
                                    "dueAmountMinor" to nextDue,
                                    "balanceDueMinor" to nextDue,
                                    "balanceMinor" to nextDue,
                                    "paidMinor" to nextPaid,
                                    "paymentStatus" to nextStatus,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                if (poRef != null && poSnap != null && poSnap.exists()) {
                    val totalCost = poSnap.getLong("totalCostMinor") ?: 0L
                    val curPaid = poSnap.getLong("paidAmountMinor") ?: 0L
                    val nextPaid = (curPaid + amountMinor).coerceAtMost(totalCost)
                    tx.update(
                        poRef,
                        mapOf(
                            "paidAmountMinor" to nextPaid,
                            "balanceMinor" to (totalCost - nextPaid).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (bankRef != null && bankSnap != null && bankSnap.exists()) {
                    val curBankBal = bankSnap.getLong("balanceMinor") ?: 0L
                    val nextBankBal = if (direction == "IN") curBankBal + amountMinor else curBankBal - amountMinor
                    val bankName = bankSnap.getString("bankName") ?: "Bank"
                    tx.update(
                        bankRef,
                        mapOf(
                            "balanceMinor" to nextBankBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        bizRef.collection("bank_transactions").document(newDocId("btx")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "bankAccountId" to bankAccountId,
                            "bankName" to bankName.take(100),
                            "type" to if (direction == "IN") "PAYMENT_IN" else "PAYMENT_OUT",
                            "amountMinor" to amountMinor,
                            "referenceNo" to receiptNum,
                            "description" to "$receiptNum: $partyName ($method)".take(240),
                            "reconciled" to false,
                            "recordedByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (sessionRef != null && sessionSnap != null && sessionSnap.exists() && sessionSnap.getString("status") == "OPEN") {
                    val openBal = sessionSnap.getLong("openingBalanceMinor") ?: 0L
                    val cashSales = sessionSnap.getLong("cashSalesMinor") ?: 0L
                    val curIn = sessionSnap.getLong("cashInMinor") ?: 0L
                    val curOut = sessionSnap.getLong("cashOutMinor") ?: 0L
                    val nextIn = if (direction == "IN") curIn + amountMinor else curIn
                    val nextOut = if (direction == "OUT") curOut + amountMinor else curOut
                    tx.update(
                        sessionRef,
                        mapOf(
                            "cashInMinor" to nextIn,
                            "cashOutMinor" to nextOut,
                            "expectedClosingMinor" to (openBal + cashSales + nextIn - nextOut),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("party_payments").document(paymentId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "direction" to direction,
                        "partyType" to partyType,
                        "partyId" to partyId,
                        "partyName" to partyName.take(120),
                        "branchId" to branchId,
                        "receiptNumber" to receiptNum,
                        "method" to method,
                        "bankAccountId" to bankAccountId,
                        "referenceNo" to referenceNo.take(120),
                        "linkedDocId" to linkedPurchaseId,
                        "invoiceAllocations" to resolvedAllocations.take(40),
                        "amountMinor" to amountMinor,
                        "notes" to notes.take(300),
                        "idempotencyKey" to cleanIdem.take(128),
                        "status" to "CONFIRMED",
                        "isReversalEntry" to false,
                        "reversalDocId" to "",
                        "reversedByUid" to "",
                        "reversedByName" to "",
                        "reversedAtEpochMs" to 0L,
                        "reversalReason" to "",
                        "recordedByUid" to uid,
                        "recordedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val jrn = AccountingEngine.buildPartyPaymentJournal(
                    paymentId = paymentId,
                    direction = direction,
                    partyName = partyName,
                    amountMinor = amountMinor,
                    method = method
                )
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "entryNumber" to jrn.entryNumber,
                        "sourceType" to jrn.sourceType,
                        "sourceId" to jrn.sourceId,
                        "description" to jrn.description,
                        "totalDebitMinor" to jrn.totalDebitMinor,
                        "totalCreditMinor" to jrn.totalCreditMinor,
                        "lines" to jrn.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "PARTY_PAYMENT_$direction", partyType, partyId,
                        "$receiptNum ($method): $partyName amount=$amountMinor",
                        branchId
                    )
                )
            }.await()
            Result.success(receiptNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (direction == "IN" && partyType == "CUSTOMER" &&
                (e.code == FirebaseFirestoreException.Code.UNAVAILABLE || e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
            ) {
                queueOfflineDebtPayment(
                    business = business,
                    branchId = branchId,
                    partyId = partyId,
                    partyName = partyName,
                    amountMinor = amountMinor,
                    method = method,
                    bankAccountId = bankAccountId,
                    referenceNo = referenceNo,
                    notes = notes,
                    invoiceAllocations = invoiceAllocations,
                    idempotencyKey = cleanIdem,
                    actorName = actorName
                )
            } else {
                handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/party_payments")
                Result.failure(e)
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/party_payments")
            Result.failure(e)
        }
    }

    private suspend fun queueOfflineDebtPayment(
        business: Business,
        branchId: String,
        partyId: String,
        partyName: String,
        amountMinor: Long,
        method: String,
        bankAccountId: String,
        referenceNo: String,
        notes: String,
        invoiceAllocations: List<Map<String, Any>>,
        idempotencyKey: String,
        actorName: String
    ): Result<String> {
        val dbLocal = localDb ?: return Result.failure(IllegalStateException("Offline database unavailable"))
        return try {
            val uid = requireUserId()
            require(amountMinor > 0L) { "Payment amount must be greater than zero." }
            val allocJson = JSONArray().apply {
                invoiceAllocations.forEach { alloc ->
                    val sid = (alloc["docId"] ?: alloc["invoiceId"] ?: alloc["saleId"]) as? String
                    val amt = (alloc["allocatedMinor"] as? Number)?.toLong()
                        ?: (alloc["amountMinor"] as? Number)?.toLong()
                        ?: 0L
                    if (!sid.isNullOrBlank() && amt > 0L) {
                        put(JSONObject().apply {
                            put("docId", sid)
                            put("receiptNumber", (alloc["receiptNumber"] as? String).orEmpty())
                            put("allocatedMinor", amt)
                        })
                    }
                }
            }.toString()
            val localId = newDocId("offpay")
            val offlineNum = "OFF-PAY-${System.currentTimeMillis().toString().takeLast(6)}"
            dbLocal.withTransaction {
                val existing = dbLocal.offlineDebtPaymentQueueDao().findByIdempotencyKey(business.id, idempotencyKey)
                if (existing == null) {
                    dbLocal.offlineDebtPaymentQueueDao().upsert(
                        OfflineDebtPaymentQueueEntity(
                            localId = localId,
                            businessId = business.id,
                            branchId = branchId,
                            idempotencyKey = idempotencyKey,
                            partyId = partyId,
                            partyName = partyName.take(120),
                            amountMinor = amountMinor,
                            method = method,
                            bankAccountId = bankAccountId,
                            referenceNo = referenceNo.take(120),
                            notes = notes.take(300),
                            invoiceAllocationsJson = allocJson,
                            recordedByUid = uid,
                            recordedByName = actorName.take(100),
                            syncStatus = OfflineSyncStates.QUEUED
                        )
                    )
                    dbLocal.customerCacheDao().adjustLocalBalance(
                        customerId = partyId,
                        businessId = business.id,
                        deltaMinor = -amountMinor
                    )
                }
            }
            Result.success(offlineNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncPendingDebtPayments(
        business: Business,
        actorName: String,
        actorRole: String
    ): Result<Int> {
        val dao = localDb?.offlineDebtPaymentQueueDao() ?: return Result.success(0)
        return try {
            val pending = dao.getPending(business.id)
            var synced = 0
            for (item in pending) {
                val allocs = runCatching {
                    val arr = JSONArray(item.invoiceAllocationsJson)
                    (0 until arr.length()).map { i ->
                        val obj = arr.getJSONObject(i)
                        mapOf<String, Any>(
                            "docId" to obj.optString("docId"),
                            "receiptNumber" to obj.optString("receiptNumber"),
                            "allocatedMinor" to obj.optLong("allocatedMinor", 0L)
                        )
                    }
                }.getOrDefault(emptyList())
                val res = recordPartyPaymentAtomic(
                    business = business,
                    direction = "IN",
                    partyType = "CUSTOMER",
                    partyId = item.partyId,
                    partyName = item.partyName,
                    branchId = item.branchId,
                    amountMinor = item.amountMinor,
                    method = item.method,
                    bankAccountId = item.bankAccountId,
                    referenceNo = item.referenceNo,
                    linkedPurchaseId = "",
                    notes = item.notes,
                    activeCashSessionId = null,
                    actorName = item.recordedByName.ifBlank { actorName },
                    actorRole = actorRole,
                    invoiceAllocations = allocs,
                    idempotencyKey = item.idempotencyKey,
                    isOfflineMode = false
                )
                if (res.isSuccess) {
                    dao.markSynchronized(item.localId)
                    synced++
                } else {
                    dao.markFailed(
                        item.localId,
                        OfflineSyncStates.FAILED,
                        item.retryCount + 1,
                        res.exceptionOrNull()?.message ?: "Sync failed"
                    )
                }
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reversePartyPaymentAtomic(
        business: Business,
        payment: PartyPayment,
        reason: String,
        actorName: String,
        actorRole: String,
        activeCashSessionId: String? = null
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(240)
            require(cleanReason.length >= 3) { "Reversal reason must be at least 3 characters." }
            require(payment.id.isNotBlank()) { "Payment document ID is required." }
            require(!payment.isReversalEntry) { "A reversal entry cannot itself be reversed." }
            require(!payment.status.equals("REVERSED", ignoreCase = true)) { "Payment is already reversed." }

            val bizRef = db.collection("businesses").document(business.id)
            val origRef = bizRef.collection("party_payments").document(payment.id)
            val reversalId = newDocId("pprev")
            val reversalReceipt = "REV-${payment.receiptNumber}".take(64)
            val partyCol = if (payment.partyType == "CUSTOMER") "customers" else "suppliers"
            val partyRef = bizRef.collection(partyCol).document(payment.partyId)
            val bankRef = payment.bankAccountId.takeIf { it.isNotBlank() && payment.method != "CASH" }?.let {
                bizRef.collection("bank_accounts").document(it)
            }
            val sessionRef = activeCashSessionId?.takeIf { it.isNotBlank() && payment.method == "CASH" }?.let {
                bizRef.collection("cash_sessions").document(it)
            }

            db.runTransaction { tx ->
                val origSnap = tx.get(origRef)
                if (!origSnap.exists()) throw IllegalStateException("Payment record not found.")
                if (origSnap.getString("status").equals("REVERSED", ignoreCase = true)) {
                    throw IllegalStateException("Payment was already reversed.")
                }
                val partySnap = tx.get(partyRef)
                val bankSnap = bankRef?.let { tx.get(it) }
                val sessionSnap = sessionRef?.let { tx.get(it) }

                val saleAllocSnaps = if (payment.direction == "IN") {
                    payment.invoiceAllocations.mapNotNull { alloc ->
                        val sid = ((alloc["docId"] ?: alloc["invoiceId"] ?: alloc["saleId"]) as? String)?.trim()
                        val amt = (alloc["allocatedMinor"] as? Number)?.toLong()
                            ?: (alloc["amountMinor"] as? Number)?.toLong()
                            ?: 0L
                        if (!sid.isNullOrBlank() && amt > 0L) {
                            val sRef = bizRef.collection("sales").document(sid)
                            Triple(sRef, amt, tx.get(sRef))
                        } else null
                    }
                } else emptyList()

                tx.update(
                    origRef,
                    mapOf(
                        "status" to "REVERSED",
                        "reversalDocId" to reversalId,
                        "reversedByUid" to uid,
                        "reversedByName" to actorName.take(100),
                        "reversedAtEpochMs" to System.currentTimeMillis(),
                        "reversalReason" to cleanReason,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (partySnap.exists()) {
                    val curBal = partySnap.getLong("outstandingBalanceMinor") ?: 0L
                    val nextBal = curBal + payment.amountMinor
                    val updates = mutableMapOf<String, Any>(
                        "outstandingBalanceMinor" to nextBal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (payment.direction == "IN" && payment.partyType == "CUSTOMER") {
                        val curTotalPay = partySnap.getLong("totalPaymentsMinor") ?: 0L
                        updates["totalPaymentsMinor"] = (curTotalPay - payment.amountMinor).coerceAtLeast(0L)
                    }
                    tx.update(partyRef, updates)
                }

                for ((sRef, amt, sSnap) in saleAllocSnaps) {
                    if (sSnap.exists()) {
                        val sTotal = sSnap.getLong("totalMinor") ?: 0L
                        val curPaid = sSnap.getLong("paidMinor") ?: 0L
                        val curDue = sSnap.getLong("dueAmountMinor") ?: 0L
                        val nextDue = (curDue + amt).coerceAtMost(sTotal)
                        val nextPaid = (curPaid - amt).coerceAtLeast(0L)
                        val nextStatus = CustomerDebtEngine.resolvePaymentStatus(
                            totalMinor = sTotal,
                            paidMinor = nextPaid,
                            dueAmountMinor = nextDue,
                            saleStatus = sSnap.getString("status") ?: "COMPLETED"
                        )
                        tx.update(
                            sRef,
                            mapOf(
                                "dueAmountMinor" to nextDue,
                                "balanceDueMinor" to nextDue,
                                "balanceMinor" to nextDue,
                                "paidMinor" to nextPaid,
                                "paymentStatus" to nextStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (bankRef != null && bankSnap != null && bankSnap.exists()) {
                    val curBankBal = bankSnap.getLong("balanceMinor") ?: 0L
                    val nextBankBal = if (payment.direction == "IN") curBankBal - payment.amountMinor else curBankBal + payment.amountMinor
                    tx.update(
                        bankRef,
                        mapOf(
                            "balanceMinor" to nextBankBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (sessionRef != null && sessionSnap != null && sessionSnap.exists() && sessionSnap.getString("status") == "OPEN") {
                    val openBal = sessionSnap.getLong("openingBalanceMinor") ?: 0L
                    val cashSales = sessionSnap.getLong("cashSalesMinor") ?: 0L
                    val curIn = sessionSnap.getLong("cashInMinor") ?: 0L
                    val curOut = sessionSnap.getLong("cashOutMinor") ?: 0L
                    val nextIn = if (payment.direction == "IN") (curIn - payment.amountMinor).coerceAtLeast(0L) else curIn
                    val nextOut = if (payment.direction == "OUT") (curOut - payment.amountMinor).coerceAtLeast(0L) else curOut
                    tx.update(
                        sessionRef,
                        mapOf(
                            "cashInMinor" to nextIn,
                            "cashOutMinor" to nextOut,
                            "expectedClosingMinor" to (openBal + cashSales + nextIn - nextOut),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("party_payments").document(reversalId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "direction" to payment.direction,
                        "partyType" to payment.partyType,
                        "partyId" to payment.partyId,
                        "partyName" to payment.partyName.take(120),
                        "branchId" to payment.branchId,
                        "receiptNumber" to reversalReceipt,
                        "method" to payment.method,
                        "bankAccountId" to payment.bankAccountId,
                        "referenceNo" to payment.receiptNumber.take(120),
                        "linkedDocId" to payment.id,
                        "invoiceAllocations" to payment.invoiceAllocations.take(40),
                        "amountMinor" to payment.amountMinor,
                        "notes" to "Reversal: $cleanReason".take(300),
                        "idempotencyKey" to "rev_${payment.id}".take(128),
                        "status" to "CONFIRMED",
                        "isReversalEntry" to true,
                        "reversalDocId" to payment.id,
                        "reversedByUid" to uid,
                        "reversedByName" to actorName.take(100),
                        "reversedAtEpochMs" to System.currentTimeMillis(),
                        "reversalReason" to cleanReason,
                        "recordedByUid" to uid,
                        "recordedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val jrn = AccountingEngine.buildPartyPaymentReversalJournal(
                    reversalId = reversalId,
                    originalReceiptNumber = payment.receiptNumber,
                    partyName = payment.partyName,
                    amountMinor = payment.amountMinor,
                    method = payment.method,
                    reason = cleanReason
                )
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to payment.branchId,
                        "entryNumber" to jrn.entryNumber,
                        "sourceType" to jrn.sourceType,
                        "sourceId" to jrn.sourceId,
                        "description" to jrn.description,
                        "totalDebitMinor" to jrn.totalDebitMinor,
                        "totalCreditMinor" to jrn.totalCreditMinor,
                        "lines" to jrn.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "PARTY_PAYMENT_REVERSAL", payment.partyType, payment.partyId,
                        "Reversed ${payment.receiptNumber} (${payment.amountMinor}): $cleanReason",
                        payment.branchId
                    )
                )
            }.await()
            Result.success(reversalReceipt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/party_payments")
            Result.failure(e)
        }
    }

    suspend fun saveDebtReminder(
        business: Business,
        reminder: DebtReminder,
        actorName: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val docId = if (reminder.id.isBlank()) newDocId("drem") else sanitizeId(reminder.id)
            val ref = db.collection("businesses").document(business.id)
                .collection("debt_reminders").document(docId)
            val cleanChannel = reminder.channel.trim().uppercase()
                .takeIf { it in setOf("PUSH", "WHATSAPP", "SMS", "CALL") } ?: "PUSH"
            val cleanStatus = reminder.status.trim().uppercase()
                .takeIf { it in setOf("SCHEDULED", "SNOOZED", "SENT", "DISMISSED", "CANCELLED") } ?: "SCHEDULED"
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "customerId" to sanitizeId(reminder.customerId),
                "customerName" to reminder.customerName.trim().ifBlank { "Customer" }.take(120),
                "customerPhone" to reminder.customerPhone.take(40),
                "saleId" to reminder.saleId.take(128),
                "receiptNumber" to reminder.receiptNumber.take(64),
                "title" to reminder.title.take(120),
                "message" to reminder.message.take(500),
                "channel" to cleanChannel,
                "scheduledEpochMs" to reminder.scheduledEpochMs.coerceAtLeast(0L),
                "dueDateIso" to reminder.dueDateIso.take(32),
                "amountDueMinor" to reminder.amountDueMinor.coerceAtLeast(0L),
                "status" to cleanStatus,
                "snoozedUntilEpochMs" to reminder.snoozedUntilEpochMs.coerceAtLeast(0L),
                "createdByUid" to uid,
                "createdByName" to actorName.take(100),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (reminder.id.isBlank()) {
                ref.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                ref.update(payload).await()
            }
            localDb?.debtReminderDao()?.upsert(
                DebtReminderEntity(
                    id = docId,
                    businessId = business.id,
                    customerId = reminder.customerId,
                    customerName = reminder.customerName,
                    customerPhone = reminder.customerPhone,
                    saleId = reminder.saleId,
                    receiptNumber = reminder.receiptNumber,
                    title = reminder.title,
                    message = reminder.message,
                    channel = cleanChannel,
                    scheduledEpochMs = reminder.scheduledEpochMs,
                    dueDateIso = reminder.dueDateIso,
                    amountDueMinor = reminder.amountDueMinor,
                    status = cleanStatus,
                    snoozedUntilEpochMs = reminder.snoozedUntilEpochMs
                )
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/debt_reminders")
            Result.failure(e)
        }
    }

    suspend fun updateDebtReminderStatus(
        businessId: String,
        reminderId: String,
        status: String,
        snoozedUntilEpochMs: Long = 0L
    ): Result<Unit> {
        return try {
            requireUserId()
            val cleanStatus = status.trim().uppercase()
                .takeIf { it in setOf("SCHEDULED", "SNOOZED", "SENT", "DISMISSED", "CANCELLED") }
                ?: "DISMISSED"
            val cleanId = sanitizeId(reminderId)
            db.collection("businesses").document(businessId)
                .collection("debt_reminders").document(cleanId)
                .update(
                    mapOf(
                        "status" to cleanStatus,
                        "snoozedUntilEpochMs" to snoozedUntilEpochMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            localDb?.debtReminderDao()?.updateStatus(cleanId, businessId, cleanStatus, snoozedUntilEpochMs.coerceAtLeast(0L), System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun savePromiseToPay(
        business: Business,
        promise: PromiseToPay,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(promise.promisedAmountMinor > 0L) { "Promised amount must be positive." }
            require(promise.promisedDateIso.isNotBlank()) { "Promised date is required." }
            val docId = if (promise.id.isBlank()) newDocId("ptp") else sanitizeId(promise.id)
            val bizRef = db.collection("businesses").document(business.id)
            val ref = bizRef.collection("promises_to_pay").document(docId)
            val cleanStatus = promise.status.trim().uppercase()
                .takeIf { it in setOf("OPEN", "KEPT", "PARTIAL", "MISSED", "CANCELLED") } ?: "OPEN"
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "customerId" to sanitizeId(promise.customerId),
                "customerName" to promise.customerName.trim().ifBlank { "Customer" }.take(120),
                "saleId" to promise.saleId.take(128),
                "receiptNumber" to promise.receiptNumber.take(64),
                "promisedAmountMinor" to promise.promisedAmountMinor.coerceAtLeast(1L),
                "fulfilledAmountMinor" to promise.fulfilledAmountMinor.coerceAtLeast(0L),
                "promisedDateIso" to promise.promisedDateIso.take(32),
                "status" to cleanStatus,
                "note" to promise.note.take(300),
                "createdByUid" to uid,
                "createdByName" to actorName.take(100),
                "resolvedAtEpochMs" to promise.resolvedAtEpochMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            if (promise.id.isBlank()) {
                batch.set(ref, payload + ("createdAt" to FieldValue.serverTimestamp()))
            } else {
                batch.update(ref, payload)
            }
            batch.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditMap(
                    business, uid, actorName, actorRole,
                    "PROMISE_TO_PAY", "CUSTOMER", promise.customerId,
                    "PTP ${promise.promisedDateIso} amount=${promise.promisedAmountMinor} status=$cleanStatus",
                    ""
                )
            )
            batch.commit().await()
            localDb?.promiseToPayDao()?.upsert(
                PromiseToPayEntity(
                    id = docId,
                    businessId = business.id,
                    customerId = promise.customerId,
                    customerName = promise.customerName,
                    saleId = promise.saleId,
                    receiptNumber = promise.receiptNumber,
                    promisedAmountMinor = promise.promisedAmountMinor,
                    fulfilledAmountMinor = promise.fulfilledAmountMinor,
                    promisedDateIso = promise.promisedDateIso,
                    status = cleanStatus,
                    note = promise.note
                )
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/promises_to_pay")
            Result.failure(e)
        }
    }

    suspend fun logDebtFollowUp(
        business: Business,
        followUp: DebtFollowUpAction,
        actorName: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val docId = if (followUp.id.isBlank()) newDocId("dfu") else sanitizeId(followUp.id)
            val cleanChannel = followUp.channel.trim().uppercase()
                .takeIf { it in setOf("CALL", "SMS", "WHATSAPP", "IN_PERSON", "NOTE", "STAGE_CHANGE") } ?: "WHATSAPP"
            val cleanOutcome = followUp.outcome.trim().uppercase()
                .takeIf {
                    it in setOf(
                        "REMINDER_SENT", "SPOKE_WITH_CUSTOMER", "PROMISE_RECORDED",
                        "NO_ANSWER", "DISPUTED", "ESCALATED"
                    )
                } ?: "REMINDER_SENT"
            val epochMs = followUp.actionEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            db.collection("businesses").document(business.id)
                .collection("debt_follow_ups").document(docId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "customerId" to sanitizeId(followUp.customerId),
                        "customerName" to followUp.customerName.trim().ifBlank { "Customer" }.take(120),
                        "saleId" to followUp.saleId.take(128),
                        "channel" to cleanChannel,
                        "outcome" to cleanOutcome,
                        "recoveryStage" to followUp.recoveryStage.take(40),
                        "messagePreview" to followUp.messagePreview.take(400),
                        "note" to followUp.note.take(400),
                        "performedByUid" to uid,
                        "performedByName" to actorName.take(100),
                        "actionEpochMs" to epochMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            localDb?.debtFollowUpDao()?.upsert(
                DebtFollowUpEntity(
                    id = docId,
                    businessId = business.id,
                    customerId = followUp.customerId,
                    customerName = followUp.customerName,
                    saleId = followUp.saleId,
                    channel = cleanChannel,
                    outcome = cleanOutcome,
                    recoveryStage = followUp.recoveryStage,
                    messagePreview = followUp.messagePreview,
                    note = followUp.note,
                    performedByUid = uid,
                    performedByName = actorName,
                    actionEpochMs = epochMs
                )
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/debt_follow_ups")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Bank Accounts, Contra Transfers, Cheques & Other Income
    // -------------------------------------------------------------------------
    suspend fun saveBankAccount(business: Business, account: BankAccount): Result<String> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val isNew = account.id.isBlank()
            val docId = if (isNew) newDocId("bank") else sanitizeId(account.id)
            val ref = bizRef.collection("bank_accounts").document(docId)
            if (isNew) {
                val initOpen = if (account.openingBalanceMinor != 0L) account.openingBalanceMinor else account.balanceMinor
                val batch = db.batch()
                batch.set(
                    ref,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "bankName" to account.bankName.take(100),
                        "accountName" to account.accountName.take(100),
                        "accountNumber" to account.accountNumber.take(60),
                        "branchName" to account.branchName.take(100),
                        "openingBalanceMinor" to initOpen,
                        "balanceMinor" to initOpen,
                        "isDefault" to account.isDefault,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (initOpen != 0L) {
                    batch.set(
                        bizRef.collection("bank_transactions").document(newDocId("btx")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "bankAccountId" to docId,
                            "bankName" to account.bankName.take(100),
                            "type" to "OPENING",
                            "amountMinor" to initOpen,
                            "referenceNo" to account.accountNumber.take(60),
                            "description" to "Opening balance for ${account.accountName}".take(240),
                            "reconciled" to true,
                            "recordedByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            } else {
                ref.update(
                    mapOf(
                        "bankName" to account.bankName.take(100),
                        "accountName" to account.accountName.take(100),
                        "accountNumber" to account.accountNumber.take(60),
                        "branchName" to account.branchName.take(100),
                        "openingBalanceMinor" to account.openingBalanceMinor,
                        "balanceMinor" to account.balanceMinor,
                        "isDefault" to account.isDefault,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/bank_accounts")
            Result.failure(e)
        }
    }

    suspend fun toggleBankTransactionReconciled(
        businessId: String,
        transactionId: String,
        reconciled: Boolean
    ): Result<Unit> {
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("bank_transactions").document(transactionId)
                .update(
                    mapOf(
                        "reconciled" to reconciled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId/bank_transactions/$transactionId")
            Result.failure(e)
        }
    }

    suspend fun recordManualBankTransactionAtomic(
        business: Business,
        bankAccount: BankAccount,
        type: String, // DEPOSIT or WITHDRAWAL
        amountMinor: Long,
        referenceNo: String,
        description: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(amountMinor > 0L) { "Amount must be positive." }
            val bizRef = db.collection("businesses").document(business.id)
            val bankRef = bizRef.collection("bank_accounts").document(bankAccount.id)
            val txId = newDocId("btx")
            db.runTransaction { tx ->
                val bankSnap = tx.get(bankRef)
                if (!bankSnap.exists()) throw IllegalStateException("Bank account not found.")
                val curBal = bankSnap.getLong("balanceMinor") ?: 0L
                val nextBal = if (type == "DEPOSIT") curBal + amountMinor else curBal - amountMinor
                tx.update(bankRef, mapOf("balanceMinor" to nextBal, "updatedAt" to FieldValue.serverTimestamp()))
                tx.set(
                    bizRef.collection("bank_transactions").document(txId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "bankAccountId" to bankAccount.id,
                        "bankName" to bankAccount.bankName.take(100),
                        "type" to type,
                        "amountMinor" to amountMinor,
                        "referenceNo" to referenceNo.take(80),
                        "description" to description.ifBlank { "$type ${bankAccount.bankName}" }.take(240),
                        "reconciled" to false,
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(txId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/bank_transactions")
            Result.failure(e)
        }
    }

    suspend fun recordContraTransferAtomic(
        business: Business,
        bankAccount: BankAccount,
        fromCashToBank: Boolean,
        amountMinor: Long,
        branchId: String,
        activeCashSessionId: String?,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amountMinor > 0L) { "Transfer amount must be positive." }
            val bizRef = db.collection("businesses").document(business.id)
            val bankRef = bizRef.collection("bank_accounts").document(bankAccount.id)
            val sessionRef = activeCashSessionId?.takeIf { it.isNotBlank() }?.let {
                bizRef.collection("cash_sessions").document(it)
            }
            val transferId = newDocId("contra")

            db.runTransaction { tx ->
                val bankSnap = tx.get(bankRef)
                val sessionSnap = sessionRef?.let { tx.get(it) }
                if (!bankSnap.exists()) throw IllegalStateException("Bank account not found.")

                val curBankBal = bankSnap.getLong("balanceMinor") ?: 0L
                val nextBankBal = if (fromCashToBank) curBankBal + amountMinor else curBankBal - amountMinor
                tx.update(
                    bankRef,
                    mapOf(
                        "balanceMinor" to nextBankBal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("bank_transactions").document(newDocId("btx")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "bankAccountId" to bankAccount.id,
                        "bankName" to bankAccount.bankName.take(100),
                        "type" to if (fromCashToBank) "TRANSFER_IN" else "TRANSFER_OUT",
                        "amountMinor" to amountMinor,
                        "referenceNo" to transferId,
                        "description" to if (fromCashToBank) "Contra Deposit: Cash -> ${bankAccount.bankName}" else "Contra Withdrawal: ${bankAccount.bankName} -> Cash",
                        "reconciled" to false,
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (sessionRef != null && sessionSnap != null && sessionSnap.exists() && sessionSnap.getString("status") == "OPEN") {
                    val openBal = sessionSnap.getLong("openingBalanceMinor") ?: 0L
                    val cashSales = sessionSnap.getLong("cashSalesMinor") ?: 0L
                    val curIn = sessionSnap.getLong("cashInMinor") ?: 0L
                    val curOut = sessionSnap.getLong("cashOutMinor") ?: 0L
                    val nextIn = if (!fromCashToBank) curIn + amountMinor else curIn
                    val nextOut = if (fromCashToBank) curOut + amountMinor else curOut
                    tx.update(
                        sessionRef,
                        mapOf(
                            "cashInMinor" to nextIn,
                            "cashOutMinor" to nextOut,
                            "expectedClosingMinor" to (openBal + cashSales + nextIn - nextOut),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val jrn = AccountingEngine.buildContraTransferJournal(
                    transferId = transferId,
                    fromCashToBank = fromCashToBank,
                    bankName = bankAccount.bankName,
                    amountMinor = amountMinor
                )
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "entryNumber" to jrn.entryNumber,
                        "sourceType" to jrn.sourceType,
                        "sourceId" to jrn.sourceId,
                        "description" to jrn.description,
                        "totalDebitMinor" to jrn.totalDebitMinor,
                        "totalCreditMinor" to jrn.totalCreditMinor,
                        "lines" to jrn.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "CONTRA_TRANSFER", "BANK_ACCOUNT", bankAccount.id,
                        if (fromCashToBank) "Deposited $amountMinor Cash -> ${bankAccount.bankName}" else "Withdrew $amountMinor ${bankAccount.bankName} -> Cash",
                        branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/bank_accounts/${bankAccount.id}")
            Result.failure(e)
        }
    }

    suspend fun recordChequeEntry(
        business: Business,
        cheque: ChequeEntry,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(cheque.amountMinor > 0L) { "Cheque amount must be greater than zero." }
            val docId = newDocId("chq")
            val bizRef = db.collection("businesses").document(business.id)
            bizRef.collection("cheque_entries").document(docId).set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "chequeNumber" to cheque.chequeNumber.take(60),
                    "direction" to cheque.direction,
                    "partyName" to cheque.partyName.take(120),
                    "partyId" to cheque.partyId,
                    "bankName" to cheque.bankName.take(100),
                    "bankAccountId" to cheque.bankAccountId,
                    "amountMinor" to cheque.amountMinor,
                    "dueDateIso" to cheque.dueDateIso.take(32),
                    "status" to "PENDING",
                    "notes" to cheque.notes.take(300),
                    "recordedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            bizRef.collection("audit_logs").document(newDocId("aud")).set(
                auditMap(
                    business, uid, actorName, actorRole,
                    "RECORD_CHEQUE", "CHEQUE", docId,
                    "${cheque.direction} Cheque #${cheque.chequeNumber} (${cheque.partyName}) amt=${cheque.amountMinor}",
                    ""
                )
            ).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/cheque_entries")
            Result.failure(e)
        }
    }

    suspend fun updateChequeStatusAtomic(
        business: Business,
        cheque: ChequeEntry,
        newStatus: String, // CLEARED or BOUNCED
        bankAccountId: String,
        branchId: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val chqRef = bizRef.collection("cheque_entries").document(cheque.id)
            val targetBankId = bankAccountId.ifBlank { cheque.bankAccountId }
            val bankRef = if (newStatus == "CLEARED" && targetBankId.isNotBlank()) {
                bizRef.collection("bank_accounts").document(targetBankId)
            } else null

            db.runTransaction { tx ->
                val chqSnap = tx.get(chqRef)
                val bankSnap = bankRef?.let { tx.get(it) }
                if (!chqSnap.exists()) throw IllegalStateException("Cheque entry not found.")
                if (chqSnap.getString("status") != "PENDING") {
                    throw IllegalStateException("Cheque has already been processed.")
                }

                tx.update(
                    chqRef,
                    mapOf(
                        "status" to newStatus,
                        "bankAccountId" to targetBankId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (newStatus == "CLEARED") {
                    if (bankRef != null && bankSnap != null && bankSnap.exists()) {
                        val curBal = bankSnap.getLong("balanceMinor") ?: 0L
                        val nextBal = if (cheque.direction == "RECEIVED") curBal + cheque.amountMinor else curBal - cheque.amountMinor
                        val bName = bankSnap.getString("bankName") ?: cheque.bankName.ifBlank { "Bank" }
                        tx.update(
                            bankRef,
                            mapOf(
                                "balanceMinor" to nextBal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            bizRef.collection("bank_transactions").document(newDocId("btx")),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to business.memberUids,
                                "bankAccountId" to targetBankId,
                                "bankName" to bName.take(100),
                                "type" to if (cheque.direction == "RECEIVED") "CHEQUE_CLEARED_IN" else "CHEQUE_CLEARED_OUT",
                                "amountMinor" to cheque.amountMinor,
                                "referenceNo" to cheque.chequeNumber.take(60),
                                "description" to "Cheque #${cheque.chequeNumber} (${cheque.partyName})".take(240),
                                "reconciled" to true,
                                "recordedByUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    val jrn = AccountingEngine.buildChequeClearJournal(
                        chequeId = cheque.id,
                        chequeNumber = cheque.chequeNumber,
                        direction = cheque.direction,
                        amountMinor = cheque.amountMinor
                    )
                    tx.set(
                        bizRef.collection("journal_entries").document(newDocId("jrn")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "branchId" to branchId,
                            "entryNumber" to jrn.entryNumber,
                            "sourceType" to jrn.sourceType,
                            "sourceId" to jrn.sourceId,
                            "description" to jrn.description,
                            "totalDebitMinor" to jrn.totalDebitMinor,
                            "totalCreditMinor" to jrn.totalCreditMinor,
                            "lines" to jrn.lines,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "CHEQUE_$newStatus", "CHEQUE", cheque.id,
                        "Cheque #${cheque.chequeNumber} marked $newStatus",
                        branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/cheque_entries/${cheque.id}")
            Result.failure(e)
        }
    }

    suspend fun recordOtherIncomeAtomic(
        business: Business,
        income: OtherIncome,
        branchId: String,
        activeCashSessionId: String?,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(income.amountMinor > 0L) { "Income amount must be greater than zero." }
            val incomeId = newDocId("inc")
            val bizRef = db.collection("businesses").document(business.id)
            val bankRef = income.bankAccountId.takeIf { it.isNotBlank() && income.paymentMethod != "CASH" }?.let {
                bizRef.collection("bank_accounts").document(it)
            }
            val sessionRef = activeCashSessionId?.takeIf { it.isNotBlank() && income.paymentMethod == "CASH" }?.let {
                bizRef.collection("cash_sessions").document(it)
            }

            db.runTransaction { tx ->
                val bankSnap = bankRef?.let { tx.get(it) }
                val sessionSnap = sessionRef?.let { tx.get(it) }

                if (bankRef != null && bankSnap != null && bankSnap.exists()) {
                    val cur = bankSnap.getLong("balanceMinor") ?: 0L
                    val bName = bankSnap.getString("bankName") ?: "Bank"
                    tx.update(bankRef, mapOf("balanceMinor" to (cur + income.amountMinor), "updatedAt" to FieldValue.serverTimestamp()))
                    tx.set(
                        bizRef.collection("bank_transactions").document(newDocId("btx")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "bankAccountId" to income.bankAccountId,
                            "bankName" to bName.take(100),
                            "type" to "DEPOSIT",
                            "amountMinor" to income.amountMinor,
                            "referenceNo" to incomeId,
                            "description" to "Other Income: ${income.title}".take(240),
                            "reconciled" to false,
                            "recordedByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (sessionRef != null && sessionSnap != null && sessionSnap.exists() && sessionSnap.getString("status") == "OPEN") {
                    val openBal = sessionSnap.getLong("openingBalanceMinor") ?: 0L
                    val cashSales = sessionSnap.getLong("cashSalesMinor") ?: 0L
                    val curIn = sessionSnap.getLong("cashInMinor") ?: 0L
                    val curOut = sessionSnap.getLong("cashOutMinor") ?: 0L
                    val nextIn = curIn + income.amountMinor
                    tx.update(
                        sessionRef,
                        mapOf(
                            "cashInMinor" to nextIn,
                            "expectedClosingMinor" to (openBal + cashSales + nextIn - curOut),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    bizRef.collection("other_incomes").document(incomeId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "title" to income.title.take(140),
                        "category" to income.category.ifBlank { "Commission" }.take(80),
                        "amountMinor" to income.amountMinor,
                        "paymentMethod" to income.paymentMethod.ifBlank { "CASH" }.take(40),
                        "bankAccountId" to income.bankAccountId,
                        "branchId" to branchId,
                        "notes" to income.notes.take(300),
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val jrn = AccountingEngine.buildOtherIncomeJournal(
                    incomeId = incomeId,
                    title = income.title,
                    amountMinor = income.amountMinor,
                    paymentMethod = income.paymentMethod
                )
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "entryNumber" to jrn.entryNumber,
                        "sourceType" to jrn.sourceType,
                        "sourceId" to jrn.sourceId,
                        "description" to jrn.description,
                        "totalDebitMinor" to jrn.totalDebitMinor,
                        "totalCreditMinor" to jrn.totalCreditMinor,
                        "lines" to jrn.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "RECORD_OTHER_INCOME", "OTHER_INCOME", incomeId,
                        "${income.title} (${income.category}): ${income.amountMinor}",
                        branchId
                    )
                )
            }.await()
            Result.success(incomeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/other_incomes")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Scheduled Stocktake Review and Approval
    // -------------------------------------------------------------------------
    suspend fun createInventoryStocktake(
        business: Business,
        branchId: String,
        warehouseId: String,
        scheduledDateIso: String,
        reason: String,
        lines: List<InventoryStocktakeLine>,
        actorName: String
    ): Result<String> {
        return try {
            val uid = requireUid()
            require(branchId.isNotBlank()) { "A branch is required for a stocktake." }
            require(runCatching { LocalDate.parse(scheduledDateIso) }.isSuccess) { "Choose a valid stocktake date." }
            require(reason.trim().length in 2..240) { "Enter a reason between 2 and 240 characters." }
            require(lines.isNotEmpty() && lines.size <= 200) { "Select between 1 and 200 products." }
            require(lines.all { it.productId.isNotBlank() && it.expectedQty >= 0L && it.countedQty >= 0L }) {
                "Product IDs and counted quantities must be valid non-negative values."
            }
            require(lines.map { it.productId }.distinct().size == lines.size) { "Each product can appear once per stocktake." }
            val bizRef = db.collection("businesses").document(business.id)
            val stocktakeId = newDocId("stk")
            val stocktakeRef = bizRef.collection("stocktakes").document(stocktakeId)
            val warehouseRef = warehouseId.takeIf { it.isNotBlank() }?.let { bizRef.collection("warehouses").document(it) }

            db.runTransaction { tx ->
                val warehouseSnapshot = warehouseRef?.let { tx.get(it) }
                if (warehouseId.isNotBlank()) {
                    val selectedWarehouse = warehouseSnapshot
                    require(selectedWarehouse != null && selectedWarehouse.exists() && selectedWarehouse.getString("branchId") == branchId) {
                        "The selected warehouse is not in this branch."
                    }
                }
                val selectedWarehouseIsDefault = warehouseSnapshot?.getBoolean("isDefault") == true
                val reads = lines.map { line ->
                    val ref = bizRef.collection("products").document(line.productId)
                    line to (ref to tx.get(ref))
                }
                val capturedLines = reads.map { (line, pair) ->
                    val snap = pair.second
                    require(snap.exists()) { "A selected product no longer exists." }
                    require(snap.getString("businessId") == business.id && snap.getString("branchId") == branchId) {
                        "All stocktake products must belong to the selected branch."
                    }
                    val productWarehouseId = snap.getString("warehouseId").orEmpty()
                    val effectiveWarehouseId = productWarehouseId.ifBlank {
                        if (selectedWarehouseIsDefault) warehouseId else ""
                    }
                    require(warehouseId.isBlank() || effectiveWarehouseId == warehouseId) {
                        "A selected product is not in the selected warehouse. Refresh and try again."
                    }
                    val currentQty = snap.getLong("stockQty") ?: 0L
                    require(currentQty == line.expectedQty) {
                        "${snap.getString("name") ?: "A product"} changed while the count was being prepared. Refresh and recount."
                    }
                    mapOf(
                        "productId" to line.productId,
                        "productName" to (snap.getString("name") ?: line.productName).take(160),
                        "expectedQty" to currentQty,
                        "countedQty" to line.countedQty
                    )
                }
                tx.set(
                    stocktakeRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "warehouseId" to warehouseId,
                        "scheduledDateIso" to scheduledDateIso,
                        "status" to "PENDING_APPROVAL",
                        "reason" to reason.trim(),
                        "lines" to capturedLines,
                        "createdByUid" to uid,
                        "createdByName" to actorName.take(100),
                        "approvedByUid" to "",
                        "approvedByName" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                stocktakeId
            }.await()
            Result.success(stocktakeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/stocktakes")
            Result.failure(e)
        }
    }

    suspend fun approveInventoryStocktake(
        business: Business,
        stocktakeId: String,
        actorName: String,
        actorRole: String
    ): Result<Int> {
        return try {
            val uid = requireUid()
            val bizRef = db.collection("businesses").document(business.id)
            val stocktakeRef = bizRef.collection("stocktakes").document(stocktakeId)
            val changedCount = db.runTransaction { tx ->
                val sessionSnapshot = tx.get(stocktakeRef)
                val session = sessionSnapshot.toObject(InventoryStocktake::class.java)
                    ?: throw IllegalStateException("Stocktake not found.")
                require(session.businessId == business.id && session.status == "PENDING_APPROVAL") {
                    "This stocktake has already been processed."
                }
                val scheduledDate = runCatching { LocalDate.parse(session.scheduledDateIso) }.getOrNull()
                    ?: throw IllegalStateException("Stocktake date is invalid.")
                require(!scheduledDate.isAfter(LocalDate.now())) { "This stocktake is scheduled for $scheduledDate." }
                require(session.lines.isNotEmpty() && session.lines.size <= 200) { "This stocktake has no valid counted items." }
                val warehouseSnapshot = session.warehouseId.takeIf { it.isNotBlank() }?.let {
                    tx.get(bizRef.collection("warehouses").document(it))
                }
                if (session.warehouseId.isNotBlank()) {
                    val selectedWarehouse = warehouseSnapshot
                    require(selectedWarehouse != null && selectedWarehouse.exists() && selectedWarehouse.getString("branchId") == session.branchId) {
                        "The stocktake warehouse no longer belongs to this branch."
                    }
                }
                val reads = session.lines.map { line ->
                    val ref = bizRef.collection("products").document(line.productId)
                    line to (ref to tx.get(ref))
                }
                var changed = 0
                reads.forEach { (line, pair) ->
                    val (productRef, productSnapshot) = pair
                    require(productSnapshot.exists()) { "${line.productName} no longer exists." }
                    val currentQty = productSnapshot.getLong("stockQty") ?: 0L
                    require(currentQty == line.expectedQty) {
                        "${line.productName} changed after counting. Recount it before approval."
                    }
                    require(productSnapshot.getString("branchId") == session.branchId) {
                        "${line.productName} no longer belongs to this stocktake branch."
                    }
                    if (session.warehouseId.isNotBlank()) {
                        val productWarehouseId = productSnapshot.getString("warehouseId").orEmpty()
                        val effectiveWarehouseId = productWarehouseId.ifBlank {
                            if (warehouseSnapshot?.getBoolean("isDefault") == true) session.warehouseId else ""
                        }
                        require(effectiveWarehouseId == session.warehouseId) {
                            "${line.productName} moved to another warehouse after counting."
                        }
                    }
                }
                reads.forEach { (line, pair) ->
                    val (productRef, productSnapshot) = pair
                    val previousQty = line.expectedQty
                    val countedQty = line.countedQty
                    if (previousQty == countedQty) return@forEach
                    val delta = countedQty - previousQty
                    tx.update(productRef, mapOf("stockQty" to countedQty, "updatedAt" to FieldValue.serverTimestamp()))
                    tx.set(
                        bizRef.collection("stock_movements").document(newDocId("mov")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to line.productId,
                            "productName" to line.productName.take(160),
                            "branchId" to session.branchId,
                            "warehouseId" to productSnapshot.getString("warehouseId").orEmpty().ifBlank { session.warehouseId },
                            "targetBranchId" to "",
                            "type" to "STOCK_COUNT",
                            "quantityDelta" to delta,
                            "previousQty" to previousQty,
                            "newQty" to countedQty,
                            "reason" to session.reason.take(240),
                            "referenceId" to stocktakeId,
                            "batchNumber" to (productSnapshot.getString("batchNumber") ?: ""),
                            "performedByUid" to uid,
                            "performedByName" to actorName.take(100),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    changed++
                }
                tx.update(
                    stocktakeRef,
                    mapOf(
                        "status" to "APPROVED",
                        "approvedByUid" to uid,
                        "approvedByName" to actorName.take(100),
                        "approvedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "APPROVE_STOCKTAKE", "STOCKTAKE", stocktakeId,
                        "Approved stocktake ${session.scheduledDateIso}: $changed stock adjustments",
                        session.branchId
                    )
                )
                changed
            }.await()
            Result.success(changedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/stocktakes")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Physical Stock Count Reconciliation
    // -------------------------------------------------------------------------
    suspend fun performStockCountAtomic(
        business: Business,
        lines: List<StockCountLineInput>,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<Int> {
        return try {
            val uid = requireUserId()
            require(lines.isNotEmpty()) { "No items selected for stock count." }
            val bizRef = db.collection("businesses").document(business.id)
            val countId = newDocId("cnt")

            val adjustedCount = db.runTransaction { tx ->
                val reads = lines.map { line ->
                    val ref = bizRef.collection("products").document(line.productId)
                    line to (ref to tx.get(ref))
                }
                var changed = 0
                for ((line, pair) in reads) {
                    val (ref, snap) = pair
                    if (!snap.exists()) continue
                    val prev = snap.getLong("stockQty") ?: 0L
                    val target = line.countedQty.coerceAtLeast(0L)
                    if (prev == target) continue
                    val delta = target - prev
                    val pName = snap.getString("name") ?: "Product"
                    val branchId = snap.getString("branchId") ?: ""
                    tx.update(ref, mapOf("stockQty" to target, "updatedAt" to FieldValue.serverTimestamp()))
                    tx.set(
                        bizRef.collection("stock_movements").document(newDocId("mov")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "productId" to line.productId,
                            "productName" to pName.take(160),
                            "branchId" to branchId,
                            "warehouseId" to (snap.getString("warehouseId") ?: ""),
                            "targetBranchId" to "",
                            "type" to "STOCK_COUNT",
                            "quantityDelta" to delta,
                            "previousQty" to prev,
                            "newQty" to target,
                            "reason" to reason.ifBlank { "Physical Stock Count" }.take(240),
                            "referenceId" to countId,
                            "batchNumber" to (snap.getString("batchNumber") ?: ""),
                            "performedByUid" to uid,
                            "performedByName" to actorName.take(100),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    changed++
                }
                if (changed > 0) {
                    tx.set(
                        bizRef.collection("audit_logs").document(newDocId("aud")),
                        auditMap(
                            business, uid, actorName, actorRole,
                            "STOCK_COUNT_AUDIT", "STOCK_COUNT", countId,
                            "Reconciled $changed SKUs (${reason.ifBlank { "Cycle count" }})",
                            ""
                        )
                    )
                }
                changed
            }.await()
            Result.success(adjustedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/products")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Online Store / Digital Catalogue Orders
    // -------------------------------------------------------------------------
    suspend fun saveStoreOrder(
        business: Business,
        order: StoreOrder,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(order.items.isNotEmpty()) { "Store order must contain at least one product." }
            val docId = newDocId("webord")
            val orderNum = order.orderNumber.ifBlank {
                "WEB-${System.currentTimeMillis().toString().takeLast(6)}"
            }
            val bizRef = db.collection("businesses").document(business.id)
            bizRef.collection("store_orders").document(docId).set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids,
                    "orderNumber" to orderNum.take(64),
                    "branchId" to order.branchId,
                    "customerName" to order.customerName.take(120),
                    "customerPhone" to order.customerPhone.take(40),
                    "deliveryAddress" to order.deliveryAddress.take(240),
                    "fulfilmentType" to order.fulfilmentType,
                    "status" to "NEW",
                    "convertedSaleId" to "",
                    "items" to order.items.take(100),
                    "totalMinor" to order.totalMinor.coerceAtLeast(0L),
                    "paymentNote" to order.paymentNote.take(160),
                    "notes" to order.notes.take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            bizRef.collection("audit_logs").document(newDocId("aud")).set(
                auditMap(
                    business, uid, actorName, actorRole,
                    "CREATE_STORE_ORDER", "STORE_ORDER", docId,
                    "Online order $orderNum from ${order.customerName}",
                    order.branchId
                )
            ).await()
            Result.success(orderNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/store_orders")
            Result.failure(e)
        }
    }

    suspend fun updateStoreOrderStatus(
        business: Business,
        orderId: String,
        newStatus: String
    ): Result<Unit> {
        return try {
            requireUserId()
            db.collection("businesses").document(business.id)
                .collection("store_orders").document(orderId)
                .update(
                    mapOf(
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/store_orders/$orderId")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Loan Accounts & EMI Repayments
    // -------------------------------------------------------------------------
    suspend fun saveLoanAccount(
        business: Business,
        loan: LoanAccount,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(loan.lenderName.isNotBlank() && loan.accountName.isNotBlank()) {
                "Counterparty and loan account name are required."
            }
            require(loan.principalMinor > 0L) { "Loan principal must be greater than zero." }
            val loanId = if (loan.id.isBlank()) newDocId("loan") else sanitizeId(loan.id)
            val direction = if (loan.direction == "GIVEN") "GIVEN" else "TAKEN"
            require(loan.tenureMonths in 1L..360L) {
                "Loan tenure must be between 1 and 360 months."
            }
            val tenure = loan.tenureMonths.toInt()
            val startIso = loan.startDateIso
            try {
                java.time.LocalDate.parse(startIso)
            } catch (exception: java.time.format.DateTimeParseException) {
                throw IllegalArgumentException(
                    "Loan start date must be a valid ISO date (YYYY-MM-DD).",
                    exception
                )
            }
            val generatedSchedule = if (loan.installments.isEmpty()) {
                LoanEmiEngine.generateSchedule(
                    principalMinor = loan.principalMinor,
                    annualInterestBps = loan.interestRateBps,
                    tenureMonths = tenure.toInt(),
                    startDateIso = startIso
                ).map { it.toMap() }
            } else loan.installments
            val computedEmi = if (loan.emiMinor > 0L) loan.emiMinor else {
                (generatedSchedule.firstOrNull()?.get("emiMinor") as? Number)?.toLong() ?: 0L
            }
            val outstanding = if (loan.id.isBlank() && loan.outstandingMinor <= 0L) {
                loan.principalMinor
            } else {
                loan.outstandingMinor.coerceIn(0L, loan.principalMinor)
            }
            val status = if (outstanding == 0L) "CLOSED" else loan.status.ifBlank { "ACTIVE" }
            val bizRef = db.collection("businesses").document(business.id)
            val ref = bizRef.collection("loan_accounts").document(loanId)
            if (loan.id.isBlank()) {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "direction" to direction,
                        "lenderName" to loan.lenderName.take(120),
                        "accountName" to loan.accountName.take(120),
                        "principalMinor" to loan.principalMinor,
                        "outstandingMinor" to outstanding,
                        "interestRateBps" to loan.interestRateBps.coerceIn(0L, 10000L),
                        "tenureMonths" to tenure,
                        "emiMinor" to computedEmi.coerceAtLeast(0L),
                        "startDateIso" to startIso.take(32),
                        "dueDateIso" to loan.dueDateIso.take(32),
                        "installments" to generatedSchedule,
                        "status" to status,
                        "notes" to loan.notes.take(300),
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "direction" to direction,
                        "lenderName" to loan.lenderName.take(120),
                        "accountName" to loan.accountName.take(120),
                        "outstandingMinor" to outstanding,
                        "interestRateBps" to loan.interestRateBps.coerceIn(0L, 10000L),
                        "tenureMonths" to tenure,
                        "emiMinor" to computedEmi.coerceAtLeast(0L),
                        "dueDateIso" to loan.dueDateIso.take(32),
                        "installments" to generatedSchedule,
                        "status" to status,
                        "notes" to loan.notes.take(300),
                        "memberUids" to business.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            bizRef.collection("audit_logs").document(newDocId("aud")).set(
                auditMap(
                    business, uid, actorName, actorRole,
                    "SAVE_LOAN_ACCOUNT", "LOAN_ACCOUNT", loanId,
                    "[$direction] ${loan.accountName} (${loan.lenderName}): ${loan.principalMinor}",
                    ""
                )
            ).await()
            Result.success(loanId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/loan_accounts")
            Result.failure(e)
        }
    }

    suspend fun recordLoanRepaymentAtomic(
        business: Business,
        loan: LoanAccount,
        principalPaidMinor: Long,
        interestPaidMinor: Long,
        method: String,
        bankAccountId: String,
        branchId: String,
        activeCashSessionId: String?,
        actorName: String,
        actorRole: String,
        installmentNumber: Int? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val totalPaid = principalPaidMinor.coerceAtLeast(0L) + interestPaidMinor.coerceAtLeast(0L)
            require(totalPaid > 0L) { "Repayment amount must be greater than zero." }
            require(principalPaidMinor >= 0L && interestPaidMinor >= 0L) { "Amounts must be non-negative." }
            val isGiven = loan.direction == "GIVEN"
            val bizRef = db.collection("businesses").document(business.id)
            val loanRef = bizRef.collection("loan_accounts").document(loan.id)
            val bankRef = bankAccountId.takeIf { it.isNotBlank() && method != "CASH" }?.let {
                bizRef.collection("bank_accounts").document(it)
            }
            val sessionRef = activeCashSessionId?.takeIf { it.isNotBlank() && method == "CASH" }?.let {
                bizRef.collection("cash_sessions").document(it)
            }
            val repayId = newDocId("emi")

            db.runTransaction { tx ->
                val loanSnap = tx.get(loanRef)
                val bankSnap = bankRef?.let { tx.get(it) }
                val sessionSnap = sessionRef?.let { tx.get(it) }
                if (!loanSnap.exists()) throw IllegalStateException("Loan account not found.")
                val curOut = loanSnap.getLong("outstandingMinor") ?: loan.outstandingMinor
                val actualPrincipal = principalPaidMinor.coerceAtMost(curOut)
                val nextOut = (curOut - actualPrincipal).coerceAtLeast(0L)
                val nextStatus = if (nextOut == 0L) "CLOSED" else "ACTIVE"

                val existingInstallments = (loanSnap.get("installments") as? List<*>)
                    ?.mapNotNull { it as? Map<String, Any> }
                    ?: loan.installments
                var marked = false
                val updatedInstallments = existingInstallments.map { inst ->
                    val num = (inst["installmentNumber"] as? Number)?.toInt() ?: -1
                    val curInstStatus = inst["status"] as? String ?: "PENDING"
                    val shouldMark = when {
                        installmentNumber != null -> num == installmentNumber
                        !marked && curInstStatus == "PENDING" -> true
                        else -> false
                    }
                    if (shouldMark) {
                        marked = true
                        inst.toMutableMap().apply { put("status", "PAID") }
                    } else inst
                }

                tx.update(
                    loanRef,
                    mapOf(
                        "outstandingMinor" to nextOut,
                        "status" to nextStatus,
                        "installments" to updatedInstallments,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (bankRef != null && bankSnap != null && bankSnap.exists()) {
                    val curBal = bankSnap.getLong("balanceMinor") ?: 0L
                    val nextBankBal = if (isGiven) curBal + totalPaid else curBal - totalPaid
                    tx.update(
                        bankRef,
                        mapOf(
                            "balanceMinor" to nextBankBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        bizRef.collection("bank_transactions").document(newDocId("btx")),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to business.memberUids,
                            "bankAccountId" to bankAccountId,
                            "bankName" to (bankSnap.getString("bankName") ?: "Bank").take(100),
                            "type" to if (isGiven) "PAYMENT_IN" else "PAYMENT_OUT",
                            "amountMinor" to totalPaid,
                            "referenceNo" to repayId,
                            "description" to "Loan EMI (${loan.accountName})".take(240),
                            "reconciled" to false,
                            "recordedByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (sessionRef != null && sessionSnap != null && sessionSnap.exists() && sessionSnap.getString("status") == "OPEN") {
                    val openBal = sessionSnap.getLong("openingBalanceMinor") ?: 0L
                    val cashSales = sessionSnap.getLong("cashSalesMinor") ?: 0L
                    val curIn = sessionSnap.getLong("cashInMinor") ?: 0L
                    val curOutCash = sessionSnap.getLong("cashOutMinor") ?: 0L
                    val nextInCash = if (isGiven) curIn + totalPaid else curIn
                    val nextOutCash = if (!isGiven) curOutCash + totalPaid else curOutCash
                    tx.update(
                        sessionRef,
                        mapOf(
                            "cashInMinor" to nextInCash,
                            "cashOutMinor" to nextOutCash,
                            "expectedClosingMinor" to (openBal + cashSales + nextInCash - nextOutCash),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val jrn = if (isGiven) {
                    AccountingEngine.buildLoanGivenRepaymentJournal(
                        repaymentId = repayId,
                        borrowerName = loan.lenderName,
                        principalCollectedMinor = actualPrincipal,
                        interestCollectedMinor = interestPaidMinor,
                        paymentMethod = method
                    )
                } else {
                    AccountingEngine.buildLoanRepaymentJournal(
                        repaymentId = repayId,
                        lenderName = loan.lenderName,
                        principalPaidMinor = actualPrincipal,
                        interestPaidMinor = interestPaidMinor,
                        paymentMethod = method
                    )
                }
                tx.set(
                    bizRef.collection("journal_entries").document(newDocId("jrn")),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "entryNumber" to jrn.entryNumber,
                        "sourceType" to jrn.sourceType,
                        "sourceId" to jrn.sourceId,
                        "description" to jrn.description,
                        "totalDebitMinor" to jrn.totalDebitMinor,
                        "totalCreditMinor" to jrn.totalCreditMinor,
                        "lines" to jrn.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "LOAN_EMI_REPAYMENT", "LOAN_ACCOUNT", loan.id,
                        "[${loan.direction}] EMI $totalPaid (principal $actualPrincipal, interest $interestPaidMinor) on ${loan.accountName}",
                        branchId
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/loan_accounts/${loan.id}")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Party-Wise Item Rates & Party-to-Party Journal Transfers
    // -------------------------------------------------------------------------
    suspend fun savePartyItemRate(business: Business, rate: PartyItemRate): Result<String> {
        return try {
            requireUserId()
            require(rate.partyId.isNotBlank() && rate.productId.isNotBlank()) { "Select both party and item." }
            require(rate.customRateMinor >= 0L) { "Rate must be non-negative." }
            val docId = rate.id.ifBlank { "${sanitizeId(rate.partyId)}__${sanitizeId(rate.productId)}" }
            val ref = db.collection("businesses").document(business.id)
                .collection("party_item_rates").document(docId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "partyId" to rate.partyId,
                        "partyType" to rate.partyType,
                        "partyName" to rate.partyName.take(120),
                        "productId" to rate.productId,
                        "productName" to rate.productName.take(140),
                        "customRateMinor" to rate.customRateMinor,
                        "discountBps" to rate.discountBps.coerceIn(0L, 10000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "partyName" to rate.partyName.take(120),
                        "productName" to rate.productName.take(140),
                        "customRateMinor" to rate.customRateMinor,
                        "discountBps" to rate.discountBps.coerceIn(0L, 10000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/party_item_rates")
            Result.failure(e)
        }
    }

    suspend fun deletePartyItemRate(businessId: String, rateId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("party_item_rates").document(rateId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordPartyTransferAtomic(
        business: Business,
        fromPartyType: String,
        fromPartyId: String,
        fromPartyName: String,
        toPartyType: String,
        toPartyId: String,
        toPartyName: String,
        amountMinor: Long,
        notes: String,
        branchId: String,
        actorName: String,
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(fromPartyId.isNotBlank() && toPartyId.isNotBlank()) { "Select both source and destination parties." }
            require(!(fromPartyType == toPartyType && fromPartyId == toPartyId)) { "Source and destination party must differ." }
            require(amountMinor > 0L) { "Transfer amount must be positive." }

            val transferId = newDocId("ptr")
            val transferNumber = "PT-${System.currentTimeMillis().toString().takeLast(6)}"
            val bizRef = db.collection("businesses").document(business.id)
            val fromRef = bizRef.collection(if (fromPartyType == "CUSTOMER") "customers" else "suppliers").document(fromPartyId)
            val toRef = bizRef.collection(if (toPartyType == "CUSTOMER") "customers" else "suppliers").document(toPartyId)
            val journalId = newDocId("jrn")

            db.runTransaction { tx ->
                val fromSnap = tx.get(fromRef)
                val toSnap = tx.get(toRef)
                if (!fromSnap.exists() || !toSnap.exists()) {
                    throw IllegalStateException("One or both parties could not be found.")
                }

                val fromBal = fromSnap.getLong("outstandingBalanceMinor") ?: 0L
                val toBal = toSnap.getLong("outstandingBalanceMinor") ?: 0L
                val nextFromBal = (fromBal - amountMinor).coerceAtLeast(0L)
                val nextToBal = toBal + amountMinor

                tx.update(fromRef, mapOf("outstandingBalanceMinor" to nextFromBal, "updatedAt" to FieldValue.serverTimestamp()))
                tx.update(toRef, mapOf("outstandingBalanceMinor" to nextToBal, "updatedAt" to FieldValue.serverTimestamp()))

                tx.set(
                    bizRef.collection("party_transfers").document(transferId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "transferNumber" to transferNumber,
                        "fromPartyType" to fromPartyType,
                        "fromPartyId" to fromPartyId,
                        "fromPartyName" to fromPartyName.take(120),
                        "toPartyType" to toPartyType,
                        "toPartyId" to toPartyId,
                        "toPartyName" to toPartyName.take(120),
                        "amountMinor" to amountMinor,
                        "journalEntryId" to journalId,
                        "notes" to notes.take(300),
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val jrn = AccountingEngine.buildPartyTransferJournal(
                    transferId = transferId,
                    transferNumber = transferNumber,
                    fromPartyType = fromPartyType,
                    fromPartyName = fromPartyName,
                    toPartyType = toPartyType,
                    toPartyName = toPartyName,
                    amountMinor = amountMinor
                )
                tx.set(
                    bizRef.collection("journal_entries").document(journalId),
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "branchId" to branchId,
                        "entryNumber" to jrn.entryNumber,
                        "sourceType" to jrn.sourceType,
                        "sourceId" to jrn.sourceId,
                        "description" to jrn.description,
                        "totalDebitMinor" to jrn.totalDebitMinor,
                        "totalCreditMinor" to jrn.totalCreditMinor,
                        "lines" to jrn.lines,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business, uid, actorName, actorRole,
                        "PARTY_TRANSFER", "PARTY_TRANSFER", transferId,
                        "Transferred $amountMinor from $fromPartyName to $toPartyName ($transferNumber)",
                        branchId
                    )
                )
            }.await()
            Result.success(transferNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/party_transfers")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Taxes & Tax Groups CRUD
    // -------------------------------------------------------------------------
    suspend fun saveTaxRate(business: Business, rate: TaxRate): Result<String> {
        return try {
            requireUserId()
            require(rate.name.isNotBlank()) { "Tax rate name is required." }
            val docId = rate.id.ifBlank { newDocId("taxr") }
            val ref = db.collection("businesses").document(business.id)
                .collection("tax_rates").document(docId)
            val mutablePayload = mapOf(
                "memberUids" to business.memberUids,
                "name" to rate.name.take(80),
                "rateBps" to rate.rateBps.coerceIn(0L, 10000L),
                "taxType" to rate.taxType.ifBlank { "PERCENTAGE" }.take(24),
                "isDefault" to rate.isDefault,
                "isActive" to rate.isActive,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (rate.id.isBlank()) {
                ref.set(
                    mutablePayload + mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(mutablePayload).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/tax_rates")
            Result.failure(e)
        }
    }

    suspend fun deleteTaxRate(businessId: String, rateId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("tax_rates").document(rateId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveTaxGroup(business: Business, group: TaxGroup): Result<String> {
        return try {
            requireUserId()
            require(group.name.isNotBlank()) { "Tax group name is required." }
            val docId = group.id.ifBlank { newDocId("taxg") }
            val ref = db.collection("businesses").document(business.id)
                .collection("tax_groups").document(docId)
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "name" to group.name.take(80),
                "componentRateIds" to group.componentRateIds.take(10),
                "combinedRateBps" to group.combinedRateBps.coerceIn(0L, 10000L),
                "isDefault" to group.isDefault,
                "isActive" to group.isActive,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (group.id.isBlank()) {
                ref.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/tax_groups")
            Result.failure(e)
        }
    }

    suspend fun deleteTaxGroup(businessId: String, groupId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("tax_groups").document(groupId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // App & Transaction Notifications Persistence
    // -------------------------------------------------------------------------
    suspend fun recordAppNotification(business: Business, record: AppNotificationRecord): Result<String> {
        return try {
            requireUserId()
            val docId = record.id.ifBlank { newDocId("ntf") }
            db.collection("businesses").document(business.id)
                .collection("notifications").document(docId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "tabType" to if (record.tabType == "TRANSACTION") "TRANSACTION" else "APP",
                        "severity" to record.severity.ifBlank { "INFO" }.take(20),
                        "category" to record.category.ifBlank { "System" }.take(50),
                        "title" to record.title.take(120),
                        "message" to record.message.take(300),
                        "targetRoute" to record.targetRoute.ifBlank { "DASHBOARD" }.take(40),
                        "isRead" to record.isRead,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(businessId: String, notificationId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("notifications").document(notificationId)
                .update(
                    mapOf(
                        "isRead" to true,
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

    // -------------------------------------------------------------------------
    // PesaLock Business Vault Goals (Tax, Rent, Restock, Payroll Lockbox)
    // -------------------------------------------------------------------------
    suspend fun saveVaultGoal(business: Business, goal: BusinessVaultGoal): Result<String> {
        return try {
            requireUid()
            val cleanTitle = goal.title.trim().take(100)
            require(cleanTitle.length >= 2) { "Vault goal title must be at least 2 characters." }
            val cleanCategory = goal.category.trim().uppercase()
                .takeIf { it in setOf("TAX_RESERVE", "RESTOCK", "RENT", "PAYROLL", "EMERGENCY", "CUSTOM") }
                ?: "CUSTOM"
            val docId = if (goal.id.isBlank()) newDocId("vault") else sanitizeId(goal.id)
            val ref = db.collection("businesses").document(business.id).collection("vault_goals").document(docId)
            val cleanTarget = goal.targetAmountMinor.coerceAtLeast(0L)
            val cleanSaved = goal.savedAmountMinor.coerceAtLeast(0L)
            val resolvedStatus = when {
                goal.status in setOf("ACTIVE", "COMPLETED", "UNLOCKED") -> goal.status
                cleanTarget > 0L && cleanSaved >= cleanTarget -> "COMPLETED"
                else -> "ACTIVE"
            }
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids,
                "title" to cleanTitle,
                "category" to cleanCategory,
                "targetAmountMinor" to cleanTarget,
                "savedAmountMinor" to cleanSaved,
                "unlockDateIso" to goal.unlockDateIso.trim().take(20),
                "lockedUntilGoal" to goal.lockedUntilGoal,
                "status" to resolvedStatus,
                "lastContributionMethod" to goal.lastContributionMethod.ifBlank { "MPESA" }.take(40),
                "notes" to goal.notes.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (goal.id.isBlank()) {
                ref.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/vault_goals")
            Result.failure(e)
        }
    }

    suspend fun adjustVaultGoalBalanceAtomic(
        business: Business,
        goalId: String,
        amountMinor: Long,
        isWithdraw: Boolean,
        method: String,
        forceUnlock: Boolean,
        actorName: String,
        actorRole: String
    ): Result<Long> {
        return try {
            val uid = requireUid()
            require(amountMinor > 0L) { "Amount must be greater than zero." }
            val cleanId = sanitizeId(goalId)
            val bizRef = db.collection("businesses").document(business.id)
            val goalRef = bizRef.collection("vault_goals").document(cleanId)
            val newBalance = db.runTransaction { tx ->
                val snap = tx.get(goalRef)
                if (!snap.exists()) throw IllegalStateException("Vault goal not found.")
                val curSaved = snap.getLong("savedAmountMinor") ?: 0L
                val target = snap.getLong("targetAmountMinor") ?: 0L
                val lockedUntilGoal = snap.getBoolean("lockedUntilGoal") == true
                val title = snap.getString("title").orEmpty()
                val updated = if (isWithdraw) {
                    if (lockedUntilGoal && target > 0L && curSaved < target && !forceUnlock) {
                        throw IllegalStateException("Vault '$title' is locked until target is reached.")
                    }
                    if (amountMinor > curSaved) {
                        throw IllegalStateException("Withdrawal exceeds saved vault balance.")
                    }
                    curSaved - amountMinor
                } else {
                    curSaved + amountMinor
                }
                val nextStatus = when {
                    isWithdraw && forceUnlock -> "UNLOCKED"
                    target > 0L && updated >= target -> "COMPLETED"
                    else -> "ACTIVE"
                }
                tx.update(
                    goalRef,
                    mapOf(
                        "savedAmountMinor" to updated,
                        "status" to nextStatus,
                        "lastContributionMethod" to method.ifBlank { "MPESA" }.take(40),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    bizRef.collection("audit_logs").document(newDocId("aud")),
                    auditMap(
                        business = business,
                        actorUid = uid,
                        actorName = actorName,
                        actorRole = actorRole,
                        action = if (isWithdraw) "VAULT_WITHDRAW" else "VAULT_DEPOSIT",
                        entityType = "VAULT_GOAL",
                        entityId = cleanId,
                        details = "${if (isWithdraw) "Withdrew" else "Deposited"} $amountMinor via $method (${title.take(60)})",
                        branchId = ""
                    )
                )
                updated
            }.await()
            Result.success(newBalance)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}/vault_goals/$goalId")
            Result.failure(e)
        }
    }

    suspend fun deleteVaultGoal(businessId: String, goalId: String): Result<Unit> {
        return try {
            requireUid()
            db.collection("businesses").document(businessId)
                .collection("vault_goals").document(sanitizeId(goalId))
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
