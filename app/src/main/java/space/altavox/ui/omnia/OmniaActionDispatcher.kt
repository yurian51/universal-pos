package space.altavox.ui.omnia

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.altavox.data.local.OmniaActionExecutionEntity
import space.altavox.data.local.OmniaRecordVersionEntity
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.DebtReminder
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferStatus
import space.altavox.domain.omnia.OmniaActionContext
import space.altavox.domain.omnia.OmniaActionDefinition
import space.altavox.domain.omnia.OmniaActionPolicyEvaluator
import space.altavox.domain.omnia.OmniaActionResult
import space.altavox.domain.omnia.OmniaActionState
import space.altavox.domain.omnia.OmniaBulkExecutionSummary
import space.altavox.domain.omnia.OmniaBulkItemResult
import space.altavox.domain.omnia.OmniaBulkPreview
import space.altavox.domain.omnia.OmniaEntityType
import space.altavox.domain.omnia.OmniaIds
import space.altavox.domain.omnia.OmniaRecordNote
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.domain.omnia.OmniaRollbackStrategy
import space.altavox.domain.omnia.OmniaVersionDiffEngine
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import java.util.UUID

/**
 * Command execution engine connecting Omnia definitions to real [PosViewModel],
 * [BusinessSuiteUiState], [OmniaViewModel], and Android system integrations.
 *
 * Every registered action in OmniaModuleRegistrars is backed by real execution logic.
 */
class OmniaActionDispatcher(
    private val context: Context,
    private val posViewModel: PosViewModel,
    private val omniaViewModel: OmniaViewModel,
    private val getPosState: () -> PosUiState,
    private val getSuiteState: () -> BusinessSuiteUiState,
    private val getServiceOrders: () -> List<ServiceOrderEntity>,
    private val hasInternet: () -> Boolean,
    private val hideAmounts: () -> Boolean,
    private val onNavigateRoute: (String) -> Unit
) {
    private val repository = omniaViewModel.repository
    private val registry = omniaViewModel.registry

    suspend fun execute(
        definition: OmniaActionDefinition,
        record: OmniaRecordRef,
        reason: String = "",
        localHandlers: Map<String, () -> Unit> = emptyMap(),
        bypassApproval: Boolean = false,
        idempotencyKey: String = "idem_${definition.actionId}_${record.compositeKey}_${System.currentTimeMillis() / 1000}_${UUID.randomUUID().toString().take(6)}"
    ): OmniaActionResult {
        val posState = getPosState()
        val actionCtx = omniaViewModel.buildContext(posState, hasInternet(), hideAmounts(), record)
        val sw = actionCtx.isSwahili

        // Always re-evaluate policy on execute (never trust UI state alone).
        val resolved = OmniaActionPolicyEvaluator.evaluate(definition, record, actionCtx)
        if (resolved == null || !resolved.enabled) {
            val msg = resolved?.disabledReason?.ifBlank { null }
                ?: if (sw) "Hatua hii haipatikani." else "This action is not permitted."
            posViewModel.notify(msg)
            return OmniaActionResult(
                executionId = "",
                actionId = definition.actionId,
                entityType = record.entityType,
                entityId = record.entityId,
                state = OmniaActionState.AWAITING_PERMISSION,
                message = msg,
                errorCode = "POLICY_DENIED"
            )
        }

        // Open interactive dialogs directly without recording a premature audit entry.
        when (definition.actionId) {
            OmniaIds.INSPECT_RECORD -> {
                omniaViewModel.openInspector(record, initialTab = 0)
                return quickUiResult(definition, record, "Opened inspector")
            }
            OmniaIds.VIEW_HISTORY -> {
                omniaViewModel.openInspector(record, initialTab = 1)
                return quickUiResult(definition, record, "Opened history")
            }
            OmniaIds.ADD_NOTE -> {
                omniaViewModel.openNoteTag(record, NoteTagMode.NOTE)
                return quickUiResult(definition, record, "Opened note editor")
            }
            OmniaIds.MANAGE_TAGS -> {
                omniaViewModel.openNoteTag(record, NoteTagMode.TAGS)
                return quickUiResult(definition, record, "Opened tag editor")
            }
            OmniaIds.GENERATE_QR -> {
                omniaViewModel.openQr(record)
                return quickUiResult(definition, record, "Opened QR code")
            }
            OmniaIds.PRODUCT_QUICK_EDIT,
            OmniaIds.CUSTOMER_QUICK_EDIT,
            OmniaIds.SUPPLIER_QUICK_EDIT,
            OmniaIds.WAREHOUSE_QUICK_EDIT,
            OmniaIds.BRANCH_QUICK_EDIT -> {
                if (!resolved.requiresApproval || bypassApproval) {
                    omniaViewModel.openQuickEdit(record)
                    return quickUiResult(definition, record, "Opened quick edit")
                }
            }
            OmniaIds.PRODUCT_ADJUST_STOCK -> {
                if (localHandlers.containsKey(OmniaIds.PRODUCT_ADJUST_STOCK)) {
                    localHandlers[OmniaIds.PRODUCT_ADJUST_STOCK]?.invoke()
                    omniaViewModel.dismissMenu()
                    return quickUiResult(definition, record, "Opened stock adjust")
                }
                omniaViewModel.openStockAdjust(record)
                return quickUiResult(definition, record, "Opened stock adjust")
            }
            OmniaIds.PRODUCT_TRANSFER_STOCK -> {
                if (localHandlers.containsKey(OmniaIds.PRODUCT_TRANSFER_STOCK)) {
                    localHandlers[OmniaIds.PRODUCT_TRANSFER_STOCK]?.invoke()
                    omniaViewModel.dismissMenu()
                    return quickUiResult(definition, record, "Opened stock transfer")
                }
                omniaViewModel.openTransfer(record)
                return quickUiResult(definition, record, "Opened stock transfer")
            }
            OmniaIds.CUSTOMER_RECORD_PAYMENT -> {
                if (localHandlers.containsKey(OmniaIds.CUSTOMER_RECORD_PAYMENT)) {
                    localHandlers[OmniaIds.CUSTOMER_RECORD_PAYMENT]?.invoke()
                    omniaViewModel.dismissMenu()
                    return quickUiResult(definition, record, "Opened payment dialog")
                }
                omniaViewModel.openDebtPayment(record)
                return quickUiResult(definition, record, "Opened debt payment")
            }
            OmniaIds.OPEN_ACTION_CENTER -> {
                omniaViewModel.dismissMenu()
                onNavigateRoute("OMNIA_ACTION_CENTER")
                return quickUiResult(definition, record, "Opened Action Center")
            }
        }

        // Route through approval workflow if required by policy.
        if (resolved.requiresApproval && !bypassApproval && actionCtx.businessId.isNotBlank()) {
            val (exec, _) = repository.beginExecution(
                context = actionCtx,
                actionId = definition.actionId,
                record = record,
                riskLevel = definition.riskLevel,
                idempotencyKey = idempotencyKey,
                initialState = OmniaActionState.AWAITING_APPROVAL,
                reason = reason.ifBlank { resolved.approvalReason },
                beforeSnapshotJson = OmniaVersionDiffEngine.toFlatJsonObject(record.fields)
            )
            val approval = repository.createApprovalRequest(
                context = actionCtx,
                executionId = exec.id,
                actionId = definition.actionId,
                actionLabel = definition.label(sw),
                record = record,
                riskLevel = definition.riskLevel,
                reason = reason.ifBlank { resolved.approvalReason }
            )
            val msg = if (sw) "Imewasilishwa kwa idhini ya msimamizi." else "Submitted for supervisor approval."
            posViewModel.notify(msg)
            omniaViewModel.dismissMenu()
            omniaViewModel.markActionUsed(definition.actionId)
            return OmniaActionResult(
                executionId = exec.id,
                actionId = definition.actionId,
                entityType = record.entityType,
                entityId = record.entityId,
                state = OmniaActionState.AWAITING_APPROVAL,
                message = msg,
                approvalRequestId = approval.id
            )
        }

        // Journal execution in hash-chained Room table (if a business is bound).
        val beforeJson = OmniaVersionDiffEngine.toFlatJsonObject(record.fields)
        val execution = if (actionCtx.businessId.isNotBlank()) {
            val (row, created) = repository.beginExecution(
                context = actionCtx,
                actionId = definition.actionId,
                record = record,
                riskLevel = definition.riskLevel,
                idempotencyKey = idempotencyKey,
                initialState = OmniaActionState.EXECUTING,
                reason = reason,
                beforeSnapshotJson = beforeJson
            )
            if (!created && row.state == OmniaActionState.COMPLETED.name) {
                return OmniaActionResult(
                    executionId = row.id,
                    actionId = definition.actionId,
                    entityType = record.entityType,
                    entityId = record.entityId,
                    state = OmniaActionState.COMPLETED,
                    message = row.resultMessage.ifBlank { "Already executed (idempotent)." },
                    reversible = row.reversible
                )
            }
            row
        } else null

        omniaViewModel.dismissMenu()
        val outcome = runCatching {
            performAction(definition, record, actionCtx, reason, localHandlers)
        }

        return outcome.fold(
            onSuccess = { (msg, reversible) ->
                if (execution != null) {
                    repository.completeExecution(
                        businessId = actionCtx.businessId,
                        executionId = execution.id,
                        state = OmniaActionState.COMPLETED,
                        resultMessage = msg,
                        reversible = reversible
                    )
                }
                omniaViewModel.markActionUsed(
                    actionId = definition.actionId,
                    undoableExecutionId = if (reversible) execution?.id else null
                )
                if (msg.isNotBlank()) posViewModel.notify(msg)
                OmniaActionResult(
                    executionId = execution?.id.orEmpty(),
                    actionId = definition.actionId,
                    entityType = record.entityType,
                    entityId = record.entityId,
                    state = OmniaActionState.COMPLETED,
                    message = msg,
                    reversible = reversible
                )
            },
            onFailure = { err ->
                val retryable = err is java.io.IOException
                val nextState = if (retryable) OmniaActionState.REQUIRES_RETRY else OmniaActionState.FAILED
                val msg = err.message?.ifBlank { null } ?: "Action failed"
                if (execution != null) {
                    repository.completeExecution(
                        businessId = actionCtx.businessId,
                        executionId = execution.id,
                        state = nextState,
                        resultMessage = msg,
                        errorCode = err.javaClass.simpleName.uppercase(),
                        retryCount = execution.retryCount + 1
                    )
                }
                posViewModel.notify(msg)
                OmniaActionResult(
                    executionId = execution?.id.orEmpty(),
                    actionId = definition.actionId,
                    entityType = record.entityType,
                    entityId = record.entityId,
                    state = nextState,
                    message = msg,
                    errorCode = err.javaClass.simpleName.uppercase()
                )
            }
        )
    }

    private suspend fun performAction(
        definition: OmniaActionDefinition,
        record: OmniaRecordRef,
        ctx: OmniaActionContext,
        reason: String,
        localHandlers: Map<String, () -> Unit>
    ): Pair<String, Boolean> {
        val sw = ctx.isSwahili
        val posState = getPosState()
        val suiteState = getSuiteState()

        // Allow cards to supply rich specialized UI handlers (e.g. receipt template picker, refund dialog).
        localHandlers[definition.actionId]?.let { handler ->
            withContext(Dispatchers.Main) { handler() }
            return "" to false
        }

        return when (definition.actionId) {
            OmniaIds.COPY_REFERENCE -> {
                val value = record.referenceCode.ifBlank { record.entityId }
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Universal POS Reference", value))
                (if (sw) "Imenakiliwa: $value" else "Copied: $value") to false
            }
            OmniaIds.SHARE_SUMMARY -> {
                val summary = buildString {
                    appendLine("${record.entityType.label(sw)}: ${record.title}")
                    if (record.referenceCode.isNotBlank()) appendLine("Ref: ${record.referenceCode}")
                    if (record.status.isNotBlank()) appendLine("Status: ${record.status}")
                    record.fields.entries.take(12).forEach { (k, v) ->
                        if (v.isNotBlank() && !k.endsWith("Id") && !k.endsWith("Minor")) {
                            appendLine("$k: $v")
                        }
                    }
                }.trim()
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, record.title)
                    putExtra(Intent.EXTRA_TEXT, summary)
                }
                val chooser = Intent.createChooser(intent, if (sw) "Shiriki" else "Share")
                if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                "" to false
            }
            OmniaIds.EXPORT_CSV -> {
                val uri = repository.exportRecordsCsvToShareUri(listOf(record), record.entityType.name)
                launchFileShare(uri, "text/csv", "${record.title}.csv")
                (if (sw) "CSV imeandaliwa." else "CSV exported.") to false
            }
            OmniaIds.EXPORT_JSON -> {
                val uri = repository.exportRecordsJsonToShareUri(listOf(record), record.entityType.name)
                launchFileShare(uri, "application/json", "${record.title}.json")
                (if (sw) "JSON imeandaliwa." else "JSON exported.") to false
            }
            OmniaIds.PIN_RECORD -> {
                val updated = repository.updateAnnotation(ctx.businessId, record) { it.copy(isPinned = !it.isPinned) }
                (if (updated.isPinned) "Pinned ${record.title}" else "Unpinned ${record.title}") to true
            }
            OmniaIds.FAVORITE_RECORD -> {
                val updated = repository.updateAnnotation(ctx.businessId, record) { it.copy(isFavorite = !it.isFavorite) }
                (if (updated.isFavorite) "Added to favorites" else "Removed from favorites") to true
            }
            OmniaIds.FLAG_RECORD -> {
                val updated = repository.updateAnnotation(ctx.businessId, record) {
                    it.copy(isFlagged = !it.isFlagged, flagReason = if (!it.isFlagged) reason else "")
                }
                (if (updated.isFlagged) "Flagged for review" else "Review flag cleared") to true
            }
            OmniaIds.LOCK_RECORD -> {
                repository.updateAnnotation(ctx.businessId, record) {
                    it.copy(isLocked = true, lockedByUid = ctx.actorUid, lockedByName = ctx.actorName)
                }
                (if (sw) "Rekodi imefungwa." else "Record locked.") to true
            }
            OmniaIds.UNLOCK_RECORD -> {
                repository.updateAnnotation(ctx.businessId, record) {
                    it.copy(isLocked = false, lockedByUid = "", lockedByName = "")
                }
                (if (sw) "Rekodi imefunguliwa." else "Record unlocked.") to true
            }

            // Products & Services
            OmniaIds.PRODUCT_ADD_TO_CART -> {
                val prod = posState.products.firstOrNull { it.id == record.entityId }
                    ?: error("Product not found")
                posViewModel.addProductToCart(prod)
                (if (sw) "Imeongezwa: ${prod.name}" else "Added ${prod.name} to cart") to false
            }
            OmniaIds.PRODUCT_DUPLICATE -> {
                val prod = posState.products.firstOrNull { it.id == record.entityId }
                    ?: error("Product not found")
                val suffix = UUID.randomUUID().toString().take(4).uppercase()
                val copy = prod.copy(
                    id = "",
                    name = "${prod.name} (Copy)",
                    sku = if (prod.sku.isNotBlank()) "${prod.sku}-$suffix" else "",
                    barcode = "",
                    stockQty = 0L,
                    openingStockQty = 0L
                )
                posViewModel.saveProduct(copy)
                (if (sw) "Nakala ya bidhaa imeundwa." else "Duplicated ${prod.name}") to false
            }
            OmniaIds.PRODUCT_ARCHIVE -> {
                val prod = posState.products.firstOrNull { it.id == record.entityId }
                    ?: error("Product not found")
                posViewModel.archiveProduct(prod)
                (if (sw) "Imehifadhiwa kwenye tupio." else "Archived ${prod.name}") to true
            }
            OmniaIds.PRODUCT_RESTORE -> {
                val prod = posState.products.firstOrNull { it.id == record.entityId }
                    ?: error("Product not found")
                posViewModel.restoreProduct(prod)
                (if (sw) "Bidhaa imerejeshwa." else "Restored ${prod.name}") to true
            }
            OmniaIds.PRODUCT_SYNC_BRANCHES -> {
                val prod = posState.products.firstOrNull { it.id == record.entityId }
                    ?: error("Product not found")
                val targetBranchIds = posState.branches
                    .filter { it.id != prod.branchId && it.isActive }
                    .map { it.id }
                if (targetBranchIds.isEmpty()) {
                    error(if (sw) "Hakuna tawi jingine lililo hai la kusawazisha." else "No other active branches to sync to.")
                }
                posViewModel.syncProductCatalogToBranches(
                    sourceProduct = prod,
                    targetBranchIds = targetBranchIds
                )
                (if (sw) "Inasawazisha bidhaa kwenda matawi ${targetBranchIds.size}." else "Syncing ${prod.name} to ${targetBranchIds.size} branch(es).") to false
            }

            // Sales & Offline Queue
            OmniaIds.SALE_VIEW_RECEIPT, OmniaIds.SALE_SHARE_RECEIPT, OmniaIds.SALE_PRINT_RECEIPT -> {
                val sale = posState.sales.firstOrNull { it.id == record.entityId }
                    ?: error("Sale not found")
                posViewModel.showReceiptPreview(sale)
                "" to false
            }
            OmniaIds.SALE_COLLECT_PAYMENT -> {
                val sale = posState.sales.firstOrNull { it.id == record.entityId }
                if (sale != null && sale.customerId.isNotBlank()) {
                    val cust = posState.customers.firstOrNull { it.id == sale.customerId }
                    if (cust != null) {
                        omniaViewModel.openDebtPayment(cust.toOmniaRef(ctx.currency, asDebtor = true))
                        return "" to false
                    }
                }
                onNavigateRoute("CRM_SUPPLY")
                "" to false
            }
            OmniaIds.SALE_REFUND -> {
                val sale = posState.sales.firstOrNull { it.id == record.entityId }
                    ?: error("Sale not found")
                val refundable = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
                if (refundable <= 0L) error("No refundable balance remaining")
                posViewModel.processRefund(
                    sale = sale,
                    amountMinor = refundable,
                    reason = reason.ifBlank { "Refund via Omnia Action Engine" },
                    isExchange = false,
                    restoreInventory = true
                )
                (if (sw) "Marejesho yametumwa." else "Refund submitted.") to false
            }
            OmniaIds.SALE_VOID -> {
                val sale = posState.sales.firstOrNull { it.id == record.entityId }
                    ?: error("Sale not found")
                posViewModel.voidSale(sale, reason.ifBlank { "Voided via Omnia Action Engine" })
                (if (sw) "Mauzo yamebatilishwa." else "Void request submitted.") to false
            }
            OmniaIds.OFFLINE_RETRY_SYNC -> {
                if (record.entityType == OmniaEntityType.OFFLINE_SALE) {
                    posViewModel.requeueOfflineSale(record.entityId)
                } else {
                    posViewModel.retryOfflineExpense(record.entityId)
                }
                posViewModel.syncOfflineQueueNow()
                (if (sw) "Imepangwa upya kusawazishwa." else "Re-queued for sync.") to false
            }
            OmniaIds.OFFLINE_DISMISS -> {
                posViewModel.dismissOfflineQueueItem(record.entityId)
                (if (sw) "Imeondolewa kwenye foleni." else "Dismissed offline queue item.") to false
            }

            // Expenses
            OmniaIds.EXPENSE_DUPLICATE -> {
                val exp = posState.expenses.firstOrNull { it.id == record.entityId }
                    ?: error("Expense not found")
                posViewModel.recordExpense(
                    title = "${exp.title} (Copy)",
                    category = exp.category,
                    amountMinor = exp.amountMinor,
                    method = exp.paymentMethod,
                    notes = exp.notes
                )
                (if (sw) "Matumizi yamenakiliwa." else "Duplicated expense.") to false
            }
            OmniaIds.EXPENSE_OPEN_FINANCE -> {
                onNavigateRoute("FINANCE:EXPENSES")
                "" to false
            }

            // Customers & Debtors
            OmniaIds.CUSTOMER_CALL, OmniaIds.SUPPLIER_CALL -> {
                val phone = (record.primaryPhone.ifBlank { record.secondaryPhone })
                    .replace(Regex("[^+0-9]"), "")
                if (phone.isBlank()) error("No phone number available")
                val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null))
                if (context !is android.app.Activity) dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(dial)
                "" to false
            }
            OmniaIds.CUSTOMER_SCHEDULE_REMINDER -> {
                val cust = posState.customers.firstOrNull { it.id == record.entityId }
                    ?: error("Customer not found")
                val tomorrowMs = System.currentTimeMillis() + 24L * 3600_000L
                val amountFormatted = MoneyFormatter.format(record.amountMinor, ctx.currency)
                posViewModel.suite.saveDebtReminder(
                    DebtReminder(
                        customerId = cust.id,
                        customerName = cust.name,
                        customerPhone = cust.phone,
                        title = "Payment follow-up: ${cust.name}",
                        message = "Reminder for outstanding balance of $amountFormatted.",
                        channel = cust.preferredContactMethod.ifBlank { "WHATSAPP" },
                        scheduledEpochMs = tomorrowMs,
                        amountDueMinor = record.amountMinor,
                        status = "SCHEDULED"
                    )
                )
                (if (sw) "Ukumbusho umepangwa." else "Debt reminder scheduled.") to false
            }
            OmniaIds.CUSTOMER_OPEN_LEDGER -> {
                onNavigateRoute("CRM_SUPPLY")
                "" to false
            }
            OmniaIds.CUSTOMER_DELETE -> {
                posViewModel.deleteCustomer(record.entityId)
                (if (sw) "Mteja amefutwa." else "Customer removed.") to false
            }

            // Suppliers & Purchase Orders
            OmniaIds.SUPPLIER_DELETE -> {
                posViewModel.deleteSupplier(record.entityId)
                (if (sw) "Msambazaji amefutwa." else "Supplier removed.") to false
            }
            OmniaIds.PO_APPROVE -> {
                val po = posState.purchases.firstOrNull { it.id == record.entityId }
                    ?: error("Purchase order not found")
                posViewModel.suite.approvePurchaseOrder(po)
                (if (sw) "Oda imeidhinishwa." else "Purchase order approved.") to false
            }
            OmniaIds.PO_RECEIVE_GOODS -> {
                val po = posState.purchases.firstOrNull { it.id == record.entityId }
                    ?: error("Purchase order not found")
                posViewModel.receivePendingPurchase(po)
                (if (sw) "Upokeaji wa bidhaa umetumwa." else "Stock receipt submitted.") to false
            }
            OmniaIds.PO_OPEN_PAYMENTS -> {
                onNavigateRoute("FINANCE:PAYMENT_OUT")
                "" to false
            }

            // Payments
            OmniaIds.PAYMENT_OPEN_RECONCILE -> {
                onNavigateRoute("FINANCE:PAYMENTS")
                "" to false
            }

            // Stock Transfers
            OmniaIds.TRANSFER_APPROVE -> {
                val tr = posState.stockTransfers.firstOrNull { it.id == record.entityId }
                    ?: error("Transfer not found")
                posViewModel.approveStockTransferRequest(tr)
                "" to false
            }
            OmniaIds.TRANSFER_DISPATCH -> {
                val tr = posState.stockTransfers.firstOrNull { it.id == record.entityId }
                    ?: error("Transfer not found")
                posViewModel.dispatchStockTransfer(tr)
                "" to false
            }
            OmniaIds.TRANSFER_RECEIVE -> {
                val tr = posState.stockTransfers.firstOrNull { it.id == record.entityId }
                    ?: error("Transfer not found")
                posViewModel.receiveStockTransfer(tr)
                "" to false
            }
            OmniaIds.TRANSFER_CANCEL -> {
                val tr = posState.stockTransfers.firstOrNull { it.id == record.entityId }
                    ?: error("Transfer not found")
                posViewModel.rejectOrCancelStockTransfer(
                    tr,
                    StockTransferStatus.CANCELLED,
                    reason.ifBlank { "Cancelled via Omnia" }
                )
                "" to false
            }

            // Sale Documents & Service Orders
            OmniaIds.DOC_DUPLICATE -> {
                val doc = suiteState.saleDocuments.firstOrNull { it.id == record.entityId }
                    ?: error("Sale document not found")
                val suffix = UUID.randomUUID().toString().take(4).uppercase()
                posViewModel.suite.saveSaleDocument(
                    doc.copy(
                        id = "",
                        docNumber = "${doc.docNumber}-$suffix",
                        status = "OPEN",
                        convertedSaleId = ""
                    )
                )
                (if (sw) "Hati imenakiliwa." else "Sale document duplicated.") to false
            }
            OmniaIds.DOC_MARK_DELIVERED -> {
                posViewModel.suite.updateSaleDocumentStatus(record.entityId, "DELIVERED")
                (if (sw) "Imewekwa imewasilishwa." else "Marked delivered.") to false
            }
            OmniaIds.DOC_MARK_CANCELLED -> {
                posViewModel.suite.updateSaleDocumentStatus(record.entityId, "CANCELLED")
                (if (sw) "Hati imeghairiwa." else "Document cancelled.") to false
            }
            OmniaIds.SERVICE_ORDER_ADD_TO_CART -> {
                val order = getServiceOrders().firstOrNull { it.id == record.entityId }
                    ?: error("Service order not found")
                posViewModel.addServiceOrderToPosCart(order)
                onNavigateRoute("POS")
                "" to false
            }
            OmniaIds.SERVICE_ORDER_MARK_READY -> {
                val order = getServiceOrders().firstOrNull { it.id == record.entityId }
                    ?: error("Service order not found")
                posViewModel.updateServiceOrderStatus(order, "READY", reason)
                "" to false
            }
            OmniaIds.SERVICE_ORDER_MARK_COMPLETED -> {
                val order = getServiceOrders().firstOrNull { it.id == record.entityId }
                    ?: error("Service order not found")
                posViewModel.updateServiceOrderStatus(order, "DELIVERED", reason)
                "" to false
            }
            OmniaIds.SERVICE_ORDER_CANCEL -> {
                val order = getServiceOrders().firstOrNull { it.id == record.entityId }
                    ?: error("Service order not found")
                posViewModel.updateServiceOrderStatus(order, "CANCELLED", reason)
                "" to false
            }

            // Staff, Backup, Devices, Store
            OmniaIds.EMPLOYEE_TOGGLE_ACTIVE -> {
                val member = posState.members.firstOrNull { it.userId == record.entityId || it.id == record.entityId }
                    ?: error("Staff member not found")
                posViewModel.toggleStaffMemberActive(member)
                "" to true
            }
            OmniaIds.EMPLOYEE_DELETE -> {
                posViewModel.deleteStaffMember(record.entityId)
                "" to false
            }
            OmniaIds.BACKUP_OPEN_SETTINGS, OmniaIds.DEVICE_OPEN_SECURITY -> {
                onNavigateRoute("SETTINGS:SECURITY")
                "" to false
            }
            OmniaIds.STORE_ORDER_OPEN -> {
                onNavigateRoute("ONLINE_STORE")
                "" to false
            }

            else -> error("Unsupported action: ${definition.actionId}")
        }
    }

    suspend fun saveQuickEdit(record: OmniaRecordRef, editedFields: Map<String, String>, reason: String) {
        val posState = getPosState()
        val ctx = omniaViewModel.buildContext(posState, hasInternet(), hideAmounts(), record)
        val currency = ctx.currency
        val beforeFields = record.fields
        val diff = OmniaVersionDiffEngine.diff(0, beforeFields, 1, editedFields)
        val diffSummary = diff.changes.joinToString(", ") { it.field }.ifBlank { "Updated" }

        val execId = if (ctx.businessId.isNotBlank()) {
            val (exec, _) = repository.beginExecution(
                context = ctx,
                actionId = "quick_edit.${record.entityType.name.lowercase()}",
                record = record,
                riskLevel = space.altavox.domain.omnia.OmniaRiskLevel.MEDIUM,
                idempotencyKey = "qe_${record.compositeKey}_${UUID.randomUUID()}",
                reason = reason,
                beforeSnapshotJson = OmniaVersionDiffEngine.toFlatJsonObject(beforeFields)
            )
            repository.captureVersion(
                businessId = ctx.businessId,
                entityType = record.entityType,
                entityId = record.entityId,
                fields = beforeFields,
                changedByUid = ctx.actorUid,
                changedByName = ctx.actorName,
                reason = "Before quick edit: $reason",
                executionId = exec.id,
                diffSummary = "Snapshot prior to edit ($diffSummary)"
            )
            exec.id
        } else ""

        applySnapshotToEntity(record.entityType, record.entityId, editedFields, currency, posState)

        if (ctx.businessId.isNotBlank() && execId.isNotBlank()) {
            repository.captureVersion(
                businessId = ctx.businessId,
                entityType = record.entityType,
                entityId = record.entityId,
                fields = beforeFields + editedFields,
                changedByUid = ctx.actorUid,
                changedByName = ctx.actorName,
                reason = reason.ifBlank { "Quick edit" },
                executionId = execId,
                diffSummary = "Changed: $diffSummary"
            )
            repository.completeExecution(
                businessId = ctx.businessId,
                executionId = execId,
                state = OmniaActionState.COMPLETED,
                resultMessage = "Updated $diffSummary",
                afterSnapshotJson = OmniaVersionDiffEngine.toFlatJsonObject(beforeFields + editedFields),
                reversible = true
            )
            omniaViewModel.markActionUsed("quick_edit", undoableExecutionId = execId)
        }
        omniaViewModel.dismissQuickEdit()
    }

    suspend fun restoreVersion(version: OmniaRecordVersionEntity) {
        val type = OmniaEntityType.entries.firstOrNull { it.name == version.entityType } ?: return
        val posState = getPosState()
        val ctx = omniaViewModel.buildContext(posState, hasInternet(), hideAmounts())
        val snapshot = OmniaVersionDiffEngine.parseFlatJsonObject(version.snapshotJson)
        if (snapshot.isEmpty()) return
        val ref = OmniaRecordRef(
            entityType = type,
            entityId = version.entityId,
            title = snapshot["name"] ?: snapshot["title"] ?: version.entityId,
            fields = snapshot
        )
        if (OmniaActionPolicyEvaluator.isRecordFinalizedFinancial(ref)) {
            posViewModel.notify("Finalized financial records cannot be restored via snapshot overwrite.")
            return
        }
        applySnapshotToEntity(type, version.entityId, snapshot, ctx.currency, posState)
        if (ctx.businessId.isNotBlank()) {
            val (exec, _) = repository.beginExecution(
                context = ctx,
                actionId = "version.restore",
                record = ref,
                riskLevel = space.altavox.domain.omnia.OmniaRiskLevel.HIGH,
                idempotencyKey = "rv_${version.id}_${UUID.randomUUID()}",
                reason = "Restored version v${version.versionNumber}"
            )
            repository.completeExecution(
                businessId = ctx.businessId,
                executionId = exec.id,
                state = OmniaActionState.COMPLETED,
                resultMessage = "Restored to v${version.versionNumber}"
            )
        }
        posViewModel.notify("Restored ${ref.title} to v${version.versionNumber}")
    }

    suspend fun undoExecution(execution: OmniaActionExecutionEntity) {
        if (!execution.reversible) {
            posViewModel.notify("This action cannot be automatically undone.")
            return
        }
        val type = OmniaEntityType.entries.firstOrNull { it.name == execution.entityType } ?: return
        val posState = getPosState()
        val ctx = omniaViewModel.buildContext(posState, hasInternet(), hideAmounts())
        val ref = OmniaRecordRef(type, execution.entityId, execution.entityTitle)
        val inverseId = when (execution.actionId) {
            OmniaIds.PRODUCT_ARCHIVE -> OmniaIds.PRODUCT_RESTORE
            OmniaIds.PRODUCT_RESTORE -> OmniaIds.PRODUCT_ARCHIVE
            OmniaIds.PIN_RECORD -> OmniaIds.PIN_RECORD
            OmniaIds.FAVORITE_RECORD -> OmniaIds.FAVORITE_RECORD
            OmniaIds.FLAG_RECORD -> OmniaIds.FLAG_RECORD
            OmniaIds.LOCK_RECORD -> OmniaIds.UNLOCK_RECORD
            OmniaIds.UNLOCK_RECORD -> OmniaIds.LOCK_RECORD
            OmniaIds.EMPLOYEE_TOGGLE_ACTIVE -> OmniaIds.EMPLOYEE_TOGGLE_ACTIVE
            else -> null
        }
        if (inverseId != null) {
            val def = registry.findById(inverseId) ?: return
            execute(def, ref, reason = "Undo ${execution.id}", bypassApproval = true)
            repository.completeExecution(
                businessId = execution.businessId,
                executionId = execution.id,
                state = OmniaActionState.REVERSED,
                resultMessage = "Reversed by ${ctx.actorName}",
                reversible = false
            )
            return
        }
        val before = OmniaVersionDiffEngine.parseFlatJsonObject(execution.beforeSnapshotJson)
        if (before.isNotEmpty() && !OmniaActionPolicyEvaluator.isRecordFinalizedFinancial(ref)) {
            applySnapshotToEntity(type, execution.entityId, before, ctx.currency, posState)
            repository.completeExecution(
                businessId = execution.businessId,
                executionId = execution.id,
                state = OmniaActionState.REVERSED,
                resultMessage = "Snapshot restored by ${ctx.actorName}",
                reversible = false
            )
            posViewModel.notify("Undid ${execution.actionId}")
        }
    }

    suspend fun retryExecution(execution: OmniaActionExecutionEntity) {
        val def = registry.findById(execution.actionId) ?: return
        val type = OmniaEntityType.entries.firstOrNull { it.name == execution.entityType } ?: return
        val ref = OmniaRecordRef(
            entityType = type,
            entityId = execution.entityId,
            title = execution.entityTitle,
            fields = OmniaVersionDiffEngine.parseFlatJsonObject(execution.beforeSnapshotJson)
        )
        execute(def, ref, reason = execution.reason)
    }

    fun submitStockAdjust(record: OmniaRecordRef, type: String, delta: Long, reason: String) {
        posViewModel.adjustStock(record.entityId, type, delta, reason.ifBlank { "Adjusted via Omnia" })
        omniaViewModel.dismissStockAdjust()
    }

    fun submitTransfer(record: OmniaRecordRef, targetBranchId: String, qty: Long, reason: String) {
        val posState = getPosState()
        val prod = posState.products.firstOrNull { it.id == record.entityId } ?: return
        val sourceBranchId = prod.branchId.ifBlank { posState.activeBranch?.id.orEmpty() }
        val line = StockTransferLine(
            sourceProductId = prod.id,
            sku = prod.sku,
            productName = prod.name,
            unit = prod.unit,
            requestedQty = qty,
            unitCostMinor = prod.purchasePriceMinor
        )
        posViewModel.createStockTransferRequest(
            sourceBranchId = sourceBranchId,
            targetBranchId = targetBranchId,
            lines = listOf(line),
            reason = reason.ifBlank { "Branch transfer via Omnia" }
        )
        omniaViewModel.dismissTransfer()
    }

    fun submitDebtPayment(record: OmniaRecordRef, amountMinor: Long) {
        val cust = getPosState().customers.firstOrNull { it.id == record.entityId } ?: return
        posViewModel.recordCustomerCreditPayment(cust, amountMinor)
        omniaViewModel.dismissDebtPayment()
    }

    suspend fun addNote(record: OmniaRecordRef, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val ctx = omniaViewModel.buildContext(getPosState(), hasInternet(), hideAmounts(), record)
        if (ctx.businessId.isBlank()) return
        repository.updateAnnotation(ctx.businessId, record) { cur ->
            val note = OmniaRecordNote(
                id = UUID.randomUUID().toString().take(12),
                text = trimmed,
                authorUid = ctx.actorUid,
                authorName = ctx.actorName,
                createdEpochMs = System.currentTimeMillis()
            )
            cur.copy(notes = cur.notes + note)
        }
        posViewModel.notify("Note saved")
    }

    suspend fun updateTags(record: OmniaRecordRef, tags: List<String>) {
        val ctx = omniaViewModel.buildContext(getPosState(), hasInternet(), hideAmounts(), record)
        if (ctx.businessId.isBlank()) return
        repository.updateAnnotation(ctx.businessId, record) { cur ->
            cur.copy(tags = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20))
        }
        posViewModel.notify("Tags updated")
    }

    fun buildBulkPreview(action: OmniaActionDefinition, records: List<OmniaRecordRef>): OmniaBulkPreview {
        val posState = getPosState()
        val policy = omniaViewModel.uiState.value.policies[action.actionId]
        val maxAllowed = OmniaActionPolicyEvaluator.effectiveBulkLimit(policy)
        val eligible = mutableListOf<OmniaRecordRef>()
        val skipped = mutableListOf<Pair<OmniaRecordRef, String>>()
        for (rec in records) {
            val ctx = omniaViewModel.buildContext(posState, hasInternet(), hideAmounts(), rec)
            val resolved = OmniaActionPolicyEvaluator.evaluate(action, rec, ctx)
            if (resolved != null && resolved.enabled) {
                eligible += rec
            } else {
                skipped += rec to (resolved?.disabledReason?.ifBlank { null } ?: "Ineligible")
            }
        }
        val truncated = (eligible.size - maxAllowed).coerceAtLeast(0)
        return OmniaBulkPreview(
            action = action,
            totalSelected = records.size,
            eligibleRecords = eligible.take(maxAllowed),
            skippedRecords = skipped,
            maxAllowed = maxAllowed,
            truncatedCount = truncated
        )
    }

    suspend fun executeBulk(preview: OmniaBulkPreview, reason: String): OmniaBulkExecutionSummary {
        omniaViewModel.setExecuting(true)
        return try {
            // Single-file export for bulk CSV / JSON instead of launching N share intents.
            if (preview.action.actionId == OmniaIds.EXPORT_CSV || preview.action.actionId == OmniaIds.EXPORT_JSON) {
                val isCsv = preview.action.actionId == OmniaIds.EXPORT_CSV
                val uri = if (isCsv) {
                    repository.exportRecordsCsvToShareUri(preview.eligibleRecords, "bulk")
                } else {
                    repository.exportRecordsJsonToShareUri(preview.eligibleRecords, "bulk")
                }
                withContext(Dispatchers.Main) {
                    launchFileShare(uri, if (isCsv) "text/csv" else "application/json", "omnia_bulk")
                }
                omniaViewModel.clearBulkSelection()
                val results = preview.eligibleRecords.map { rec ->
                    OmniaBulkItemResult(
                        rec,
                        OmniaActionResult("", preview.action.actionId, rec.entityType, rec.entityId, OmniaActionState.COMPLETED, "Exported")
                    )
                }
                return OmniaBulkExecutionSummary(
                    actionId = preview.action.actionId,
                    totalAttempted = results.size,
                    succeeded = results.size,
                    queuedForApproval = 0,
                    failed = 0,
                    results = results
                )
            }

            val results = mutableListOf<OmniaBulkItemResult>()
            var ok = 0
            var pendingApproval = 0
            var failed = 0
            for (rec in preview.eligibleRecords) {
                val res = execute(preview.action, rec, reason = reason)
                results += OmniaBulkItemResult(rec, res)
                when (res.state) {
                    OmniaActionState.COMPLETED -> ok++
                    OmniaActionState.AWAITING_APPROVAL -> pendingApproval++
                    else -> failed++
                }
            }
            omniaViewModel.clearBulkSelection()
            OmniaBulkExecutionSummary(
                actionId = preview.action.actionId,
                totalAttempted = results.size,
                succeeded = ok,
                queuedForApproval = pendingApproval,
                failed = failed,
                results = results
            )
        } finally {
            omniaViewModel.setExecuting(false)
        }
    }

    suspend fun exportAuditCsv() {
        val bizId = getPosState().activeBusiness?.id.orEmpty()
        if (bizId.isBlank()) return
        val uri = repository.exportAuditCsvToShareUri(bizId)
        withContext(Dispatchers.Main) {
            launchFileShare(uri, "text/csv", "omnia_audit.csv")
        }
    }

    private fun applySnapshotToEntity(
        type: OmniaEntityType,
        entityId: String,
        fields: Map<String, String>,
        currency: String,
        posState: PosUiState
    ) {
        when (type) {
            OmniaEntityType.PRODUCT, OmniaEntityType.SERVICE -> {
                val existing = posState.products.firstOrNull { it.id == entityId } ?: return
                val sellMinor = fields["sellingPriceMinor"]?.toLongOrNull()
                    ?: fields["sellingPriceInput"]?.let { MoneyFormatter.parseInputToMinor(it, currency) }
                    ?: existing.sellingPriceMinor
                val costMinor = fields["purchasePriceMinor"]?.toLongOrNull()
                    ?: fields["purchasePriceInput"]?.let { MoneyFormatter.parseInputToMinor(it, currency) }
                    ?: existing.purchasePriceMinor
                posViewModel.saveProduct(
                    existing.copy(
                        name = fields["name"]?.trim()?.ifBlank { existing.name } ?: existing.name,
                        category = fields["category"]?.trim()?.ifBlank { existing.category } ?: existing.category,
                        sku = fields["sku"]?.trim() ?: existing.sku,
                        sellingPriceMinor = sellMinor.coerceAtLeast(0L),
                        purchasePriceMinor = costMinor.coerceAtLeast(0L),
                        minStockLevel = fields["minStockLevel"]?.toLongOrNull()?.coerceAtLeast(0L) ?: existing.minStockLevel
                    )
                )
            }
            OmniaEntityType.CUSTOMER, OmniaEntityType.DEBTOR -> {
                val existing = posState.customers.firstOrNull { it.id == entityId } ?: return
                val limitMinor = fields["creditLimitMinor"]?.toLongOrNull()
                    ?: fields["creditLimitInput"]?.let { MoneyFormatter.parseInputToMinor(it, currency) }
                    ?: existing.creditLimitMinor
                posViewModel.saveCustomer(
                    existing.copy(
                        name = fields["name"]?.trim()?.ifBlank { existing.name } ?: existing.name,
                        phone = fields["phone"]?.trim() ?: existing.phone,
                        secondaryPhone = fields["secondaryPhone"]?.trim() ?: existing.secondaryPhone,
                        email = fields["email"]?.trim() ?: existing.email,
                        creditLimitMinor = limitMinor.coerceAtLeast(0L),
                        notes = fields["notes"]?.trim() ?: existing.notes
                    )
                )
            }
            OmniaEntityType.SUPPLIER -> {
                val existing = posState.suppliers.firstOrNull { it.id == entityId } ?: return
                posViewModel.saveSupplier(
                    existing.copy(
                        name = fields["name"]?.trim()?.ifBlank { existing.name } ?: existing.name,
                        contactPerson = fields["contactPerson"]?.trim() ?: existing.contactPerson,
                        phone = fields["phone"]?.trim() ?: existing.phone,
                        email = fields["email"]?.trim() ?: existing.email,
                        address = fields["address"]?.trim() ?: existing.address
                    )
                )
            }
            OmniaEntityType.WAREHOUSE -> {
                val existing = posState.warehouses.firstOrNull { it.id == entityId } ?: return
                posViewModel.updateWarehouse(
                    warehouseId = existing.id,
                    branchId = existing.branchId,
                    name = fields["name"]?.trim()?.ifBlank { existing.name } ?: existing.name,
                    location = fields["location"]?.trim() ?: existing.location,
                    makeDefault = existing.isDefault
                )
            }
            OmniaEntityType.BRANCH -> {
                val existing = posState.branches.firstOrNull { it.id == entityId } ?: return
                posViewModel.updateBranch(
                    branchId = existing.id,
                    name = fields["name"]?.trim()?.ifBlank { existing.name } ?: existing.name,
                    code = fields["code"]?.trim()?.ifBlank { existing.code } ?: existing.code,
                    address = fields["address"]?.trim() ?: existing.address,
                    phone = fields["phone"]?.trim() ?: existing.phone,
                    manager = fields["managerName"]?.trim() ?: existing.managerName
                )
            }
            else -> Unit
        }
    }

    private fun launchFileShare(uri: Uri, mimeType: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title)
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun quickUiResult(def: OmniaActionDefinition, rec: OmniaRecordRef, msg: String) =
        OmniaActionResult("", def.actionId, rec.entityType, rec.entityId, OmniaActionState.COMPLETED, msg)
}
