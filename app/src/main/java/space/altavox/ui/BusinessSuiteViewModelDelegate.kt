package space.altavox.ui

import space.altavox.data.remote.PosRepository
import space.altavox.domain.model.AppNotificationRecord
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.BankTransaction
import space.altavox.domain.model.BusinessInvitation
import space.altavox.domain.model.BusinessVaultGoal
import space.altavox.domain.model.CustomRoleTemplate
import space.altavox.domain.model.GrnReceiveLineInput
import space.altavox.domain.model.InventoryStocktake
import space.altavox.domain.model.InventoryStocktakeLine
import space.altavox.domain.model.ChequeEntry
import space.altavox.domain.model.LoanAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.PartyItemRate
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PartyTransfer
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.PurchaseLineInput
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.PurchaseReturn
import space.altavox.domain.model.RegisteredDevice
import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.StockCountLineInput
import space.altavox.domain.model.StoreOrder
import space.altavox.domain.model.Supplier
import space.altavox.domain.model.TaxGroup
import space.altavox.domain.model.TaxRate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BusinessSuiteUiState(
    val saleDocuments: List<SaleDocument> = emptyList(),
    val partyPayments: List<PartyPayment> = emptyList(),
    val purchaseReturns: List<PurchaseReturn> = emptyList(),
    val bankAccounts: List<BankAccount> = emptyList(),
    val bankTransactions: List<BankTransaction> = emptyList(),
    val chequeEntries: List<ChequeEntry> = emptyList(),
    val otherIncomes: List<OtherIncome> = emptyList(),
    val storeOrders: List<StoreOrder> = emptyList(),
    val loanAccounts: List<LoanAccount> = emptyList(),
    val partyItemRates: List<PartyItemRate> = emptyList(),
    val partyTransfers: List<PartyTransfer> = emptyList(),
    val taxRates: List<TaxRate> = emptyList(),
    val taxGroups: List<TaxGroup> = emptyList(),
    val appNotifications: List<AppNotificationRecord> = emptyList(),
    val inventoryStocktakes: List<InventoryStocktake> = emptyList(),
    val businessInvitations: List<BusinessInvitation> = emptyList(),
    val roleTemplates: List<CustomRoleTemplate> = emptyList(),
    val registeredDevices: List<RegisteredDevice> = emptyList(),
    val vaultGoals: List<BusinessVaultGoal> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class BusinessSuiteViewModelDelegate(
    private val scope: CoroutineScope,
    private val repository: PosRepository,
    activeBizIdFlow: StateFlow<String>,
    private val baseStateFlow: StateFlow<PosUiState>,
    private val notifyFn: (String) -> Unit
) {
    private val suiteRepo = repository.suiteRepo
    private val staffRepo = repository.staffGovernanceRepo

    private fun <T> safeStream(defaultVal: T, factory: () -> Flow<T>): Flow<T> =
        factory().catch { emit(defaultVal) }

    val state: StateFlow<BusinessSuiteUiState> = activeBizIdFlow.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(BusinessSuiteUiState())
        } else {
            val partA = combine(
                safeStream(emptyList()) { suiteRepo.observeSaleDocuments(bizId) },
                safeStream(emptyList()) { suiteRepo.observePartyPayments(bizId) },
                safeStream(emptyList()) { suiteRepo.observePurchaseReturns(bizId) },
                safeStream(emptyList()) { suiteRepo.observeBankAccounts(bizId) }
            ) { docs, payments, returns, banks ->
                listOf(docs, payments, returns, banks)
            }
            val partB = combine(
                safeStream(emptyList()) { suiteRepo.observeChequeEntries(bizId) },
                safeStream(emptyList()) { suiteRepo.observeOtherIncomes(bizId) },
                safeStream(emptyList()) { suiteRepo.observeStoreOrders(bizId) },
                safeStream(emptyList()) { suiteRepo.observeLoanAccounts(bizId) }
            ) { cheques, incomes, orders, loans ->
                listOf(cheques, incomes, orders, loans)
            }
            val partC = combine(
                safeStream(emptyList()) { suiteRepo.observeBankTransactions(bizId) },
                safeStream(emptyList()) { suiteRepo.observePartyItemRates(bizId) },
                safeStream(emptyList()) { suiteRepo.observePartyTransfers(bizId) },
                safeStream(emptyList()) { suiteRepo.observeTaxRates(bizId) }
            ) { bankTxs, rates, transfers, taxes ->
                listOf(bankTxs, rates, transfers, taxes)
            }
            val partD = combine(
                safeStream(emptyList()) { suiteRepo.observeTaxGroups(bizId) },
                safeStream(emptyList()) { suiteRepo.observeAppNotifications(bizId) },
                safeStream(emptyList()) { suiteRepo.observeInventoryStocktakes(bizId) },
                safeStream(emptyList()) { suiteRepo.observeVaultGoals(bizId) }
            ) { groups, notifs, stocktakes, vaults ->
                listOf<Any>(groups, notifs, stocktakes, vaults)
            }
            val staff = combine(
                safeStream(emptyList()) { staffRepo.observeBusinessInvitations(bizId) },
                safeStream(emptyList()) { staffRepo.observeRoleTemplates(bizId) },
                safeStream(emptyList()) { staffRepo.observeRegisteredDevices(bizId) }
            ) { invitations, templates, devices -> Triple(invitations, templates, devices) }
            combine(partA, partB, partC, partD, staff) { a, b, c, d, staffData ->
                @Suppress("UNCHECKED_CAST")
                BusinessSuiteUiState(
                    saleDocuments = (a[0] as List<SaleDocument>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    partyPayments = (a[1] as List<PartyPayment>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    purchaseReturns = (a[2] as List<PurchaseReturn>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    bankAccounts = (a[3] as List<BankAccount>).sortedBy { it.bankName },
                    bankTransactions = (c[0] as List<BankTransaction>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    chequeEntries = (b[0] as List<ChequeEntry>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    otherIncomes = (b[1] as List<OtherIncome>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    storeOrders = (b[2] as List<StoreOrder>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    loanAccounts = (b[3] as List<LoanAccount>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    partyItemRates = (c[1] as List<PartyItemRate>).sortedBy { it.productName },
                    partyTransfers = (c[2] as List<PartyTransfer>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    taxRates = (c[3] as List<TaxRate>).sortedBy { it.name },
                    taxGroups = (d[0] as List<TaxGroup>).sortedBy { it.name },
                    appNotifications = (d[1] as List<AppNotificationRecord>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    inventoryStocktakes = (d[2] as List<InventoryStocktake>).sortedByDescending { it.scheduledDateIso },
                    vaultGoals = (d[3] as List<BusinessVaultGoal>).sortedByDescending {
                        it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L
                    },
                    businessInvitations = staffData.first.sortedByDescending {
                        it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L
                    },
                    roleTemplates = staffData.second.sortedBy { it.name },
                    registeredDevices = staffData.third.sortedByDescending { it.lastActiveEpochMs }
                )
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BusinessSuiteUiState()
    )

    private fun actorInfo(): Pair<String, String> {
        val base = baseStateFlow.value
        val name = base.activeMember?.displayName ?: base.userProfile?.displayName ?: "Staff"
        val role = base.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
        return name to role
    }

    fun saveSaleDocument(doc: SaleDocument) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.CREATE_SALES)) {
            notifyFn("Permission denied: CREATE_SALES required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.saveSaleDocument(
                business = biz,
                doc = doc.copy(branchId = doc.branchId.ifBlank { branch.id }),
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { docNum ->
                notifyFn("Saved $docNum")
            }.onFailure {
                notifyFn(it.message ?: "Failed to save document")
            }
        }
    }

    fun updateSaleDocumentStatus(docId: String, newStatus: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.CREATE_SALES) && !base.hasPermission(PosPermission.EDIT_TRANSACTIONS)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            suiteRepo.updateSaleDocumentStatus(biz, docId, newStatus)
                .onSuccess { notifyFn("Document status updated to $newStatus") }
                .onFailure { notifyFn(it.message ?: "Failed to update status") }
        }
    }

    fun createMultiItemPurchase(
        supplier: Supplier,
        lines: List<PurchaseLineInput>,
        paidMinor: Long,
        invoiceNumber: String,
        notes: String,
        receiveImmediately: Boolean,
        initialStatus: String = if (receiveImmediately) "RECEIVED" else "ORDERED"
    ) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY) && !base.hasPermission(PosPermission.APPROVE_REPLENISHMENT)) {
            notifyFn("Permission denied: MANAGE_INVENTORY or APPROVE_REPLENISHMENT required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.createMultiItemPurchaseAtomic(
                business = biz,
                supplier = supplier,
                branchId = branch.id,
                lines = lines,
                paidMinor = paidMinor,
                invoiceNumber = invoiceNumber,
                notes = notes,
                receiveImmediately = receiveImmediately,
                actorName = actorName,
                actorRole = actorRole,
                initialStatus = initialStatus
            ).onSuccess { poNum ->
                notifyFn("Purchase $poNum recorded (${lines.size} items)")
            }.onFailure {
                notifyFn(it.message ?: "Purchase creation failed")
            }
        }
    }

    fun approvePurchaseOrder(po: PurchaseOrder) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY) && !base.hasPermission(PosPermission.APPROVE_REPLENISHMENT)) {
            notifyFn("Permission denied: APPROVE_REPLENISHMENT or MANAGE_INVENTORY required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.approvePurchaseOrderAtomic(biz, po, actorName, actorRole)
                .onSuccess { notifyFn("${po.poNumber} approved for ordering") }
                .onFailure { notifyFn(it.message ?: "Approval failed") }
        }
    }

    fun receivePurchasePartial(
        po: PurchaseOrder,
        receiveLines: List<GrnReceiveLineInput>,
        qcStatus: String,
        qcNotes: String
    ) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.receivePurchasePartialAtomic(
                business = biz,
                purchase = po,
                receiveLines = receiveLines,
                qcStatus = qcStatus,
                qcNotes = qcNotes,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { nextStatus ->
                val msg = if (nextStatus == "QC_FAILED") {
                    "QC FAILED recorded for ${po.poNumber} — inventory blocked"
                } else {
                    "GRN recorded for ${po.poNumber} ($nextStatus • QC $qcStatus)"
                }
                notifyFn(msg)
            }.onFailure {
                notifyFn(it.message ?: "GRN failed")
            }
        }
    }

    fun createPurchaseReturn(
        purchaseId: String,
        poNumber: String,
        supplier: Supplier,
        productId: String,
        productName: String,
        returnQty: Long,
        unitCostMinor: Long,
        refundReceivedMinor: Long,
        reason: String
    ) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.createPurchaseReturnAtomic(
                business = biz,
                purchaseId = purchaseId,
                poNumber = poNumber,
                supplier = supplier,
                branchId = branch.id,
                productId = productId,
                productName = productName,
                returnQty = returnQty,
                unitCostMinor = unitCostMinor,
                refundReceivedMinor = refundReceivedMinor,
                reason = reason,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { dn ->
                notifyFn("Debit Note $dn created")
            }.onFailure {
                notifyFn(it.message ?: "Purchase return failed")
            }
        }
    }

    fun recordPartyPayment(
        direction: String,
        partyType: String,
        partyId: String,
        partyName: String,
        amountMinor: Long,
        method: String,
        bankAccountId: String = "",
        referenceNo: String = "",
        linkedPurchaseId: String = "",
        notes: String = "",
        invoiceAllocations: List<Map<String, Any>> = emptyList()
    ) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) && !base.hasPermission(PosPermission.CREATE_SALES)) {
            notifyFn("Permission denied")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.recordPartyPaymentAtomic(
                business = biz,
                direction = direction,
                partyType = partyType,
                partyId = partyId,
                partyName = partyName,
                branchId = branch.id,
                amountMinor = amountMinor,
                method = method,
                bankAccountId = bankAccountId,
                referenceNo = referenceNo,
                linkedPurchaseId = linkedPurchaseId,
                notes = notes,
                activeCashSessionId = base.openCashSession?.id,
                actorName = actorName,
                actorRole = actorRole,
                invoiceAllocations = invoiceAllocations
            ).onSuccess { num ->
                notifyFn("${if (direction == "IN") "Payment-In" else "Payment-Out"} $num posted")
            }.onFailure {
                notifyFn(it.message ?: "Party payment failed")
            }
        }
    }

    fun saveBankAccount(account: BankAccount) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) && !base.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        scope.launch {
            suiteRepo.saveBankAccount(biz, account)
                .onSuccess { notifyFn("Bank account ${account.bankName} saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save bank account") }
        }
    }

    fun toggleBankTransactionReconciled(txId: String, reconciled: Boolean) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) && !base.hasPermission(PosPermission.MANAGE_ACCOUNTING)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        scope.launch {
            suiteRepo.toggleBankTransactionReconciled(biz.id, txId, reconciled)
                .onSuccess { notifyFn(if (reconciled) "Bank transaction reconciled" else "Reconciliation cleared") }
                .onFailure { notifyFn(it.message ?: "Failed to update reconciliation") }
        }
    }

    fun recordManualBankTransaction(
        bankAccount: BankAccount,
        type: String,
        amountMinor: Long,
        referenceNo: String,
        description: String
    ) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        scope.launch {
            suiteRepo.recordManualBankTransactionAtomic(biz, bankAccount, type, amountMinor, referenceNo, description)
                .onSuccess { notifyFn("Bank entry posted to ${bankAccount.bankName}") }
                .onFailure { notifyFn(it.message ?: "Bank transaction failed") }
        }
    }

    fun recordContraTransfer(bankAccount: BankAccount, fromCashToBank: Boolean, amountMinor: Long) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.recordContraTransferAtomic(
                business = biz,
                bankAccount = bankAccount,
                fromCashToBank = fromCashToBank,
                amountMinor = amountMinor,
                branchId = branch.id,
                activeCashSessionId = base.openCashSession?.id,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { notifyFn("Contra transfer posted to General Ledger") }
                .onFailure { notifyFn(it.message ?: "Contra transfer failed") }
        }
    }

    fun recordCheque(cheque: ChequeEntry) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) && !base.hasPermission(PosPermission.CREATE_SALES)) {
            notifyFn("Permission denied")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.recordChequeEntry(biz, cheque, actorName, actorRole)
                .onSuccess { notifyFn("Cheque #${cheque.chequeNumber} recorded") }
                .onFailure { notifyFn(it.message ?: "Failed to record cheque") }
        }
    }

    fun updateChequeStatus(cheque: ChequeEntry, newStatus: String, bankAccountId: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.updateChequeStatusAtomic(
                business = biz,
                cheque = cheque,
                newStatus = newStatus,
                bankAccountId = bankAccountId,
                branchId = branch.id,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { notifyFn("Cheque #${cheque.chequeNumber} $newStatus") }
                .onFailure { notifyFn(it.message ?: "Cheque status update failed") }
        }
    }

    fun recordOtherIncome(income: OtherIncome) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.recordOtherIncomeAtomic(
                business = biz,
                income = income,
                branchId = branch.id,
                activeCashSessionId = base.openCashSession?.id,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { notifyFn("Other income '${income.title}' posted") }
                .onFailure { notifyFn(it.message ?: "Failed to record other income") }
        }
    }

    fun scheduleInventoryStocktake(
        branchId: String,
        warehouseId: String,
        scheduledDateIso: String,
        reason: String,
        lines: List<InventoryStocktakeLine>
    ) {
        val base = baseStateFlow.value
        val business = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val (actorName, _) = actorInfo()
        scope.launch {
            suiteRepo.createInventoryStocktake(
                business = business,
                branchId = branchId,
                warehouseId = warehouseId,
                scheduledDateIso = scheduledDateIso,
                reason = reason,
                lines = lines,
                actorName = actorName
            ).onSuccess { notifyFn("Stocktake submitted for approval") }
                .onFailure { notifyFn(it.message ?: "Could not submit stocktake") }
        }
    }

    fun approveInventoryStocktake(stocktakeId: String) {
        val base = baseStateFlow.value
        val business = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.approveInventoryStocktake(
                business = business,
                stocktakeId = stocktakeId,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { count -> notifyFn("Stocktake approved ($count stock adjustments)") }
                .onFailure { notifyFn(it.message ?: "Stocktake approval failed") }
        }
    }

    fun performStockCount(lines: List<StockCountLineInput>, reason: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.performStockCountAtomic(
                business = biz,
                lines = lines,
                reason = reason,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { count ->
                notifyFn("Stock count completed ($count SKUs adjusted)")
            }.onFailure {
                notifyFn(it.message ?: "Stock count failed")
            }
        }
    }

    fun saveStoreOrder(order: StoreOrder) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.CREATE_SALES) && !base.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.saveStoreOrder(
                business = biz,
                order = order.copy(branchId = order.branchId.ifBlank { branch.id }),
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { num ->
                notifyFn("Online Store order $num created")
            }.onFailure {
                notifyFn(it.message ?: "Failed to create online order")
            }
        }
    }

    fun updateStoreOrderStatus(orderId: String, newStatus: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        scope.launch {
            suiteRepo.updateStoreOrderStatus(biz, orderId, newStatus)
                .onSuccess { notifyFn("Store order updated to $newStatus") }
                .onFailure { notifyFn(it.message ?: "Failed to update store order") }
        }
    }

    fun saveLoanAccount(loan: LoanAccount) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) && !base.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.saveLoanAccount(biz, loan, actorName, actorRole)
                .onSuccess { notifyFn("Loan account '${loan.accountName}' saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save loan account") }
        }
    }

    fun recordLoanRepayment(
        loan: LoanAccount,
        principalPaidMinor: Long,
        interestPaidMinor: Long,
        method: String,
        bankAccountId: String = "",
        installmentNumber: Int? = null
    ) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.recordLoanRepaymentAtomic(
                business = biz,
                loan = loan,
                principalPaidMinor = principalPaidMinor,
                interestPaidMinor = interestPaidMinor,
                method = method,
                bankAccountId = bankAccountId,
                branchId = branch.id,
                activeCashSessionId = base.openCashSession?.id,
                actorName = actorName,
                actorRole = actorRole,
                installmentNumber = installmentNumber
            ).onSuccess { notifyFn("Loan EMI repayment posted to General Ledger") }
                .onFailure { notifyFn(it.message ?: "Loan repayment failed") }
        }
    }

    fun savePartyItemRate(rate: PartyItemRate) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.CREATE_SALES) && !base.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            suiteRepo.savePartyItemRate(biz, rate)
                .onSuccess { notifyFn("Saved custom rate for ${rate.productName}") }
                .onFailure { notifyFn(it.message ?: "Failed to save party item rate") }
        }
    }

    fun deletePartyItemRate(rateId: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        scope.launch {
            suiteRepo.deletePartyItemRate(biz.id, rateId)
                .onSuccess { notifyFn("Party item rate removed") }
                .onFailure { notifyFn(it.message ?: "Failed to remove rate") }
        }
    }

    fun recordPartyTransfer(
        fromPartyType: String,
        fromPartyId: String,
        fromPartyName: String,
        toPartyType: String,
        toPartyId: String,
        toPartyName: String,
        amountMinor: Long,
        notes: String
    ) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val branch = base.activeBranch ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) && !base.hasPermission(PosPermission.MANAGE_ACCOUNTING)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.recordPartyTransferAtomic(
                business = biz,
                fromPartyType = fromPartyType,
                fromPartyId = fromPartyId,
                fromPartyName = fromPartyName,
                toPartyType = toPartyType,
                toPartyId = toPartyId,
                toPartyName = toPartyName,
                amountMinor = amountMinor,
                notes = notes,
                branchId = branch.id,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { num -> notifyFn("Party transfer $num posted to ledger") }
                .onFailure { notifyFn(it.message ?: "Party transfer failed") }
        }
    }

    fun saveTaxRate(rate: TaxRate) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notifyFn("Permission denied: MANAGE_SETTINGS required")
            return
        }
        scope.launch {
            suiteRepo.saveTaxRate(biz, rate)
                .onSuccess { notifyFn("Tax rate '${rate.name}' saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save tax rate") }
        }
    }

    fun deleteTaxRate(rateId: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notifyFn("Permission denied: MANAGE_SETTINGS required")
            return
        }
        scope.launch {
            suiteRepo.deleteTaxRate(biz.id, rateId)
                .onSuccess { notifyFn("Tax rate deleted") }
                .onFailure { notifyFn(it.message ?: "Failed to delete tax rate") }
        }
    }

    fun saveTaxGroup(group: TaxGroup) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notifyFn("Permission denied: MANAGE_SETTINGS required")
            return
        }
        scope.launch {
            suiteRepo.saveTaxGroup(biz, group)
                .onSuccess { notifyFn("Tax group '${group.name}' saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save tax group") }
        }
    }

    fun deleteTaxGroup(groupId: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notifyFn("Permission denied: MANAGE_SETTINGS required")
            return
        }
        scope.launch {
            suiteRepo.deleteTaxGroup(biz.id, groupId)
                .onSuccess { notifyFn("Tax group deleted") }
                .onFailure { notifyFn(it.message ?: "Failed to delete tax group") }
        }
    }

    fun recordAppNotification(record: AppNotificationRecord) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        scope.launch {
            suiteRepo.recordAppNotification(biz, record)
        }
    }

    fun markNotificationRead(notificationId: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        scope.launch {
            suiteRepo.markNotificationRead(biz.id, notificationId)
        }
    }

    fun saveVaultGoal(goal: BusinessVaultGoal) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) &&
            !base.hasPermission(PosPermission.MANAGE_ACCOUNTING) &&
            !base.hasPermission(PosPermission.MANAGE_SETTINGS)
        ) {
            notifyFn("Permission denied: ACCESS_FINANCIALS or MANAGE_SETTINGS required")
            return
        }
        scope.launch {
            suiteRepo.saveVaultGoal(biz, goal)
                .onSuccess { notifyFn("Vault goal '${goal.title}' saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save vault goal") }
        }
    }

    fun depositToVaultGoal(goalId: String, amountMinor: Long, method: String = "MPESA") {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) &&
            !base.hasPermission(PosPermission.MANAGE_ACCOUNTING)
        ) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.adjustVaultGoalBalanceAtomic(
                business = biz,
                goalId = goalId,
                amountMinor = amountMinor,
                isWithdraw = false,
                method = method,
                forceUnlock = false,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { notifyFn("Vault deposit recorded") }
                .onFailure { notifyFn(it.message ?: "Vault deposit failed") }
        }
    }

    fun withdrawFromVaultGoal(
        goalId: String,
        amountMinor: Long,
        method: String = "MPESA",
        forceUnlock: Boolean = false
    ) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.ACCESS_FINANCIALS) &&
            !base.hasPermission(PosPermission.MANAGE_ACCOUNTING)
        ) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            suiteRepo.adjustVaultGoalBalanceAtomic(
                business = biz,
                goalId = goalId,
                amountMinor = amountMinor,
                isWithdraw = true,
                method = method,
                forceUnlock = forceUnlock,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { notifyFn("Vault withdrawal recorded") }
                .onFailure { notifyFn(it.message ?: "Vault withdrawal failed") }
        }
    }
}
