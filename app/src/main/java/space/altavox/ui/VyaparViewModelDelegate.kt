package space.altavox.ui

import space.altavox.data.remote.PosRepository
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.ChequeEntry
import space.altavox.domain.model.LoanAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.PurchaseLineInput
import space.altavox.domain.model.PurchaseReturn
import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.StockCountLineInput
import space.altavox.domain.model.StoreOrder
import space.altavox.domain.model.Supplier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VyaparUiState(
    val saleDocuments: List<SaleDocument> = emptyList(),
    val partyPayments: List<PartyPayment> = emptyList(),
    val purchaseReturns: List<PurchaseReturn> = emptyList(),
    val bankAccounts: List<BankAccount> = emptyList(),
    val chequeEntries: List<ChequeEntry> = emptyList(),
    val otherIncomes: List<OtherIncome> = emptyList(),
    val storeOrders: List<StoreOrder> = emptyList(),
    val loanAccounts: List<LoanAccount> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class VyaparViewModelDelegate(
    private val scope: CoroutineScope,
    private val repository: PosRepository,
    activeBizIdFlow: StateFlow<String>,
    private val baseStateFlow: StateFlow<PosUiState>,
    private val notifyFn: (String) -> Unit
) {
    private val vyaparRepo = repository.vyaparRepo

    private fun <T> safeStream(defaultVal: T, factory: () -> Flow<T>): Flow<T> =
        factory().catch { emit(defaultVal) }

    val state: StateFlow<VyaparUiState> = activeBizIdFlow.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(VyaparUiState())
        } else {
            val partA = combine(
                safeStream(emptyList()) { vyaparRepo.observeSaleDocuments(bizId) },
                safeStream(emptyList()) { vyaparRepo.observePartyPayments(bizId) },
                safeStream(emptyList()) { vyaparRepo.observePurchaseReturns(bizId) },
                safeStream(emptyList()) { vyaparRepo.observeBankAccounts(bizId) }
            ) { docs, payments, returns, banks ->
                listOf(docs, payments, returns, banks)
            }
            val partB = combine(
                safeStream(emptyList()) { vyaparRepo.observeChequeEntries(bizId) },
                safeStream(emptyList()) { vyaparRepo.observeOtherIncomes(bizId) },
                safeStream(emptyList()) { vyaparRepo.observeStoreOrders(bizId) },
                safeStream(emptyList()) { vyaparRepo.observeLoanAccounts(bizId) }
            ) { cheques, incomes, orders, loans ->
                listOf(cheques, incomes, orders, loans)
            }
            combine(partA, partB) { a, b ->
                @Suppress("UNCHECKED_CAST")
                VyaparUiState(
                    saleDocuments = (a[0] as List<SaleDocument>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    partyPayments = (a[1] as List<PartyPayment>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    purchaseReturns = (a[2] as List<PurchaseReturn>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    bankAccounts = (a[3] as List<BankAccount>).sortedBy { it.bankName },
                    chequeEntries = (b[0] as List<ChequeEntry>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    otherIncomes = (b[1] as List<OtherIncome>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    storeOrders = (b[2] as List<StoreOrder>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    loanAccounts = (b[3] as List<LoanAccount>).sortedByDescending { it.createdAt?.seconds ?: 0L }
                )
            }
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = VyaparUiState()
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
            vyaparRepo.saveSaleDocument(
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
            vyaparRepo.updateSaleDocumentStatus(biz, docId, newStatus)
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
        receiveImmediately: Boolean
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
            vyaparRepo.createMultiItemPurchaseAtomic(
                business = biz,
                supplier = supplier,
                branchId = branch.id,
                lines = lines,
                paidMinor = paidMinor,
                invoiceNumber = invoiceNumber,
                notes = notes,
                receiveImmediately = receiveImmediately,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { poNum ->
                notifyFn("Purchase $poNum recorded (${lines.size} items)")
            }.onFailure {
                notifyFn(it.message ?: "Purchase creation failed")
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
            vyaparRepo.createPurchaseReturnAtomic(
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
        notes: String = ""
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
            vyaparRepo.recordPartyPaymentAtomic(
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
                actorRole = actorRole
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
            vyaparRepo.saveBankAccount(biz, account)
                .onSuccess { notifyFn("Bank account ${account.bankName} saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save bank account") }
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
            vyaparRepo.recordContraTransferAtomic(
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
            vyaparRepo.recordChequeEntry(biz, cheque, actorName, actorRole)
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
            vyaparRepo.updateChequeStatusAtomic(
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
            vyaparRepo.recordOtherIncomeAtomic(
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

    fun performStockCount(lines: List<StockCountLineInput>, reason: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            vyaparRepo.performStockCountAtomic(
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
            vyaparRepo.saveStoreOrder(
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
            vyaparRepo.updateStoreOrderStatus(biz, orderId, newStatus)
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
            vyaparRepo.saveLoanAccount(biz, loan, actorName, actorRole)
                .onSuccess { notifyFn("Loan account '${loan.accountName}' saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save loan account") }
        }
    }

    fun recordLoanRepayment(
        loan: LoanAccount,
        principalPaidMinor: Long,
        interestPaidMinor: Long,
        method: String,
        bankAccountId: String = ""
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
            vyaparRepo.recordLoanRepaymentAtomic(
                business = biz,
                loan = loan,
                principalPaidMinor = principalPaidMinor,
                interestPaidMinor = interestPaidMinor,
                method = method,
                bankAccountId = bankAccountId,
                branchId = branch.id,
                activeCashSessionId = base.openCashSession?.id,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { notifyFn("Loan EMI repayment posted to General Ledger") }
                .onFailure { notifyFn(it.message ?: "Loan repayment failed") }
        }
    }
}
