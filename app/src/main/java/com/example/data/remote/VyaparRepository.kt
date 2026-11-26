package com.example.data.remote

import com.example.domain.finance.AccountingEngine
import com.example.domain.model.BankAccount
import com.example.domain.model.Business
import com.example.domain.model.ChequeEntry
import com.example.domain.model.LoanAccount
import com.example.domain.model.OtherIncome
import com.example.domain.model.PartyPayment
import com.example.domain.model.PurchaseLineInput
import com.example.domain.model.PurchaseReturn
import com.example.domain.model.SaleDocument
import com.example.domain.model.StockCountLineInput
import com.example.domain.model.StoreOrder
import com.example.domain.model.Supplier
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
import java.util.UUID

/**
 * Modular Firestore repository for Vyapar App operational modules:
 * Sale Orders / Pro-forma / Delivery Challans / Recurring Invoices,
 * Multi-item Purchases & Debit Notes (Purchase Returns),
 * Party Payment-In / Payment-Out, Bank Accounts & Contra Transfers,
 * Cheques, Other Income, Stock Count audits, and Online Store Orders.
 */
class VyaparRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    private val platformAdminAllowed: Boolean
        get() = auth.isVerifiedPlatformAdmin()

    private fun requireUserId(): String = requireUid()

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { UUID.randomUUID().toString() }

    private fun <T> safeFlow(path: String, block: () -> Flow<List<T>>): Flow<List<T>> = flow {
        val uid = requireUid()
        emitAll(
            block().catch { error ->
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
    fun observeSaleDocuments(businessId: String): Flow<List<SaleDocument>> {
        val uid = requireUid()
        return safeFlow("businesses/$businessId/sale_documents") {
            db.collection("businesses").document(businessId).collection("sale_documents")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(SaleDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observePartyPayments(businessId: String): Flow<List<PartyPayment>> {
        val uid = requireUid()
        return safeFlow("businesses/$businessId/party_payments") {
            db.collection("businesses").document(businessId).collection("party_payments")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(PartyPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observePurchaseReturns(businessId: String): Flow<List<PurchaseReturn>> {
        val uid = requireUid()
        return safeFlow("businesses/$businessId/purchase_returns") {
            db.collection("businesses").document(businessId).collection("purchase_returns")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(PurchaseReturn::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeBankAccounts(businessId: String): Flow<List<BankAccount>> {
        val uid = requireUid()
        return safeFlow("businesses/$businessId/bank_accounts") {
            db.collection("businesses").document(businessId).collection("bank_accounts")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeChequeEntries(businessId: String): Flow<List<ChequeEntry>> {
        val uid = requireUid()
        return safeFlow("businesses/$businessId/cheque_entries") {
            db.collection("businesses").document(businessId).collection("cheque_entries")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(ChequeEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeOtherIncomes(businessId: String): Flow<List<OtherIncome>> {
        val uid = requireUid()
        return safeFlow("businesses/$businessId/other_incomes") {
            db.collection("businesses").document(businessId).collection("other_incomes")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(OtherIncome::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeStoreOrders(businessId: String): Flow<List<StoreOrder>> {
        val uid = requireUid()
        return safeFlow("businesses/$businessId/store_orders") {
            db.collection("businesses").document(businessId).collection("store_orders")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(StoreOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

    fun observeLoanAccounts(businessId: String): Flow<List<LoanAccount>> {
        val uid = requireUid()
        return safeFlow("businesses/$businessId/loan_accounts") {
            db.collection("businesses").document(businessId).collection("loan_accounts")
                .memberScopedQuery(uid, platformAdminAllowed)
                .snapshots()
                .map { it.toObjects(LoanAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }
    }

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
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(lines.isNotEmpty()) { "Add at least one product line to purchase." }
            require(lines.all { it.orderedQty > 0L && it.unitCostMinor >= 0L }) {
                "Each purchase line must have positive quantity and valid cost."
            }
            val totalCost = lines.sumOf { it.orderedQty * it.unitCostMinor }
            val cappedPaid = paidMinor.coerceIn(0L, totalCost)
            val poId = newDocId("po")
            val poNum = "PO-${System.currentTimeMillis().toString().takeLast(6)}"
            val bizRef = db.collection("businesses").document(business.id)
            val poRef = bizRef.collection("purchases").document(poId)
            val supRef = bizRef.collection("suppliers").document(supplier.id)

            db.runTransaction { tx ->
                // 1. All reads before writes
                val supSnap = tx.get(supRef)
                val prodReads = lines.map { line ->
                    val pRef = bizRef.collection("products").document(line.product.id)
                    line to (pRef to tx.get(pRef))
                }

                // 2. Updates if GRN / immediate Purchase Bill
                if (receiveImmediately) {
                    for ((line, pair) in prodReads) {
                        val (pRef, snap) = pair
                        if (!snap.exists()) {
                            throw IllegalStateException("Product ${line.product.name} not found.")
                        }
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
                                "productId" to line.product.id,
                                "productName" to line.product.name.take(160),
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

                val itemMaps = lines.map { line ->
                    val recQty = if (receiveImmediately) line.orderedQty else 0L
                    mapOf(
                        "productId" to line.product.id,
                        "productName" to line.product.name,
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
                        "status" to if (receiveImmediately) "RECEIVED" else "ORDERED",
                        "totalCostMinor" to totalCost,
                        "paidAmountMinor" to cappedPaid,
                        "invoiceNumber" to invoiceNumber.take(80),
                        "notes" to notes.take(300),
                        "items" to itemMaps,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (receiveImmediately && totalCost > 0L) {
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
                        "$poNum (${lines.size} items) from ${supplier.name}, total=$totalCost",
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
        actorRole: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(amountMinor > 0L) { "Payment amount must be greater than zero." }
            val paymentId = newDocId("pp")
            val receiptNum = "${if (direction == "IN") "PI" else "POU"}-${System.currentTimeMillis().toString().takeLast(6)}"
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

            db.runTransaction { tx ->
                val partySnap = tx.get(partyRef)
                val bankSnap = bankRef?.let { tx.get(it) }
                val sessionSnap = sessionRef?.let { tx.get(it) }
                val poSnap = poRef?.let { tx.get(it) }

                if (partySnap.exists()) {
                    val curBal = partySnap.getLong("outstandingBalanceMinor") ?: 0L
                    val nextBal = (curBal - amountMinor).coerceAtLeast(0L)
                    tx.update(
                        partyRef,
                        mapOf(
                            "outstandingBalanceMinor" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (poRef != null && poSnap != null && poSnap.exists()) {
                    val totalCost = poSnap.getLong("totalCostMinor") ?: 0L
                    val curPaid = poSnap.getLong("paidAmountMinor") ?: 0L
                    val nextPaid = (curPaid + amountMinor).coerceAtMost(totalCost)
                    tx.update(
                        poRef,
                        mapOf(
                            "paidAmountMinor" to nextPaid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (bankRef != null && bankSnap != null && bankSnap.exists()) {
                    val curBankBal = bankSnap.getLong("balanceMinor") ?: 0L
                    val nextBankBal = if (direction == "IN") curBankBal + amountMinor else curBankBal - amountMinor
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
                        "amountMinor" to amountMinor,
                        "notes" to notes.take(300),
                        "recordedByUid" to uid,
                        "recordedByName" to actorName.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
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
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/party_payments")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Bank Accounts, Contra Transfers, Cheques & Other Income
    // -------------------------------------------------------------------------
    suspend fun saveBankAccount(business: Business, account: BankAccount): Result<String> {
        return try {
            requireUserId()
            val bizRef = db.collection("businesses").document(business.id)
            val isNew = account.id.isBlank()
            val docId = if (isNew) newDocId("bank") else sanitizeId(account.id)
            val ref = bizRef.collection("bank_accounts").document(docId)
            if (isNew) {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids,
                        "bankName" to account.bankName.take(100),
                        "accountName" to account.accountName.take(100),
                        "accountNumber" to account.accountNumber.take(60),
                        "branchName" to account.branchName.take(100),
                        "balanceMinor" to account.balanceMinor,
                        "isDefault" to account.isDefault,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "bankName" to account.bankName.take(100),
                        "accountName" to account.accountName.take(100),
                        "accountNumber" to account.accountNumber.take(60),
                        "branchName" to account.branchName.take(100),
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
                        tx.update(
                            bankRef,
                            mapOf(
                                "balanceMinor" to nextBal,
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
                    tx.update(bankRef, mapOf("balanceMinor" to (cur + income.amountMinor), "updatedAt" to FieldValue.serverTimestamp()))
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
                "Lender and loan account name are required."
            }
            require(loan.principalMinor > 0L) { "Loan principal must be greater than zero." }
            val loanId = if (loan.id.isBlank()) newDocId("loan") else sanitizeId(loan.id)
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
                        "lenderName" to loan.lenderName.take(120),
                        "accountName" to loan.accountName.take(120),
                        "principalMinor" to loan.principalMinor,
                        "outstandingMinor" to outstanding,
                        "interestRateBps" to loan.interestRateBps.coerceIn(0L, 10000L),
                        "emiMinor" to loan.emiMinor.coerceAtLeast(0L),
                        "dueDateIso" to loan.dueDateIso.take(32),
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
                        "lenderName" to loan.lenderName.take(120),
                        "accountName" to loan.accountName.take(120),
                        "outstandingMinor" to outstanding,
                        "interestRateBps" to loan.interestRateBps.coerceIn(0L, 10000L),
                        "emiMinor" to loan.emiMinor.coerceAtLeast(0L),
                        "dueDateIso" to loan.dueDateIso.take(32),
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
                    "${loan.accountName} (${loan.lenderName}): ${loan.principalMinor}",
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
        actorRole: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val totalPaid = principalPaidMinor.coerceAtLeast(0L) + interestPaidMinor.coerceAtLeast(0L)
            require(totalPaid > 0L) { "Repayment amount must be greater than zero." }
            require(principalPaidMinor >= 0L && interestPaidMinor >= 0L) { "Amounts must be non-negative." }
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

                tx.update(
                    loanRef,
                    mapOf(
                        "outstandingMinor" to nextOut,
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (bankRef != null && bankSnap != null && bankSnap.exists()) {
                    val curBal = bankSnap.getLong("balanceMinor") ?: 0L
                    tx.update(
                        bankRef,
                        mapOf(
                            "balanceMinor" to (curBal - totalPaid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (sessionRef != null && sessionSnap != null && sessionSnap.exists() && sessionSnap.getString("status") == "OPEN") {
                    val openBal = sessionSnap.getLong("openingBalanceMinor") ?: 0L
                    val cashSales = sessionSnap.getLong("cashSalesMinor") ?: 0L
                    val curIn = sessionSnap.getLong("cashInMinor") ?: 0L
                    val curOutCash = sessionSnap.getLong("cashOutMinor") ?: 0L
                    val nextOutCash = curOutCash + totalPaid
                    tx.update(
                        sessionRef,
                        mapOf(
                            "cashOutMinor" to nextOutCash,
                            "expectedClosingMinor" to (openBal + cashSales + curIn - nextOutCash),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val jrn = AccountingEngine.buildLoanRepaymentJournal(
                    repaymentId = repayId,
                    lenderName = loan.lenderName,
                    principalPaidMinor = actualPrincipal,
                    interestPaidMinor = interestPaidMinor,
                    paymentMethod = method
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
                        "LOAN_EMI_REPAYMENT", "LOAN_ACCOUNT", loan.id,
                        "Paid $totalPaid (principal $actualPrincipal, interest $interestPaidMinor) on ${loan.accountName}",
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
}
