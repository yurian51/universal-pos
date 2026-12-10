package space.altavox.data.export

import android.content.Context
import android.net.Uri
import space.altavox.data.remote.OperationType
import space.altavox.data.remote.handleFirestoreError
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.LedgerAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import space.altavox.domain.model.Supplier
import space.altavox.ui.PosUiState
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.export.ExportReportSelection
import space.altavox.ui.export.FinancialStatementExportModule
import space.altavox.ui.export.StoredTransactionsSnapshot
import space.altavox.ui.export.UniversalPosOfficialReportModule
import space.altavox.ui.export.ExcelWorkbookExporter
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class FirestoreExportSummary(
    val sheetCount: Int,
    val salesCount: Int,
    val productsCount: Int,
    val journalEntriesCount: Int,
    val fetchedFromCloud: Boolean,
    val formatLabel: String
)

/**
 * Service that fetches stored business collection data from Cloud Firestore
 * (`sales`, `products`, `stock_movements`, `journal_entries`, `accounts`, `expenses`,
 * `customers`, `suppliers`, `purchases`, `other_incomes`, `bank_accounts`, `cash_sessions`)
 * and converts them into formatted Excel (.xlsx) workbooks and industry-standard PDF statements.
 */
@Singleton
class FirestoreDataExportService @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {

    suspend fun fetchFirestoreSnapshot(
        businessId: String,
        branchFilterId: String? = null,
        fallbackState: PosUiState? = null,
        fallbackSuite: BusinessSuiteUiState? = null
    ): Result<StoredTransactionsSnapshot> {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Google sign-in is required before exporting Firestore collections."))
        }
        val bizRef = db.collection("businesses").document(businessId)

        return try {
            val bizSnap = bizRef.get().await()
            val business = bizSnap.toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: fallbackState?.activeBusiness
                ?: Business(id = businessId, name = "Universal POS")

            val sales = fetchCollection(bizRef, "sales", uid, Sale::class.java)
            val refunds = fetchCollection(bizRef, "refunds", uid, RefundRecord::class.java)
            val products = fetchCollection(bizRef, "products", uid, Product::class.java)
            val movements = fetchCollection(bizRef, "stock_movements", uid, StockMovement::class.java)
            val journals = fetchCollection(bizRef, "journal_entries", uid, JournalEntry::class.java)
            val accounts = fetchCollection(bizRef, "accounts", uid, LedgerAccount::class.java)
            val expenses = fetchCollection(bizRef, "expenses", uid, Expense::class.java)
            val customers = fetchCollection(bizRef, "customers", uid, Customer::class.java)
            val suppliers = fetchCollection(bizRef, "suppliers", uid, Supplier::class.java)
            val purchases = fetchCollection(bizRef, "purchases", uid, PurchaseOrder::class.java)
            val otherIncomes = fetchCollection(bizRef, "other_incomes", uid, OtherIncome::class.java)
            val bankAccounts = fetchCollection(bizRef, "bank_accounts", uid, BankAccount::class.java)
            val cashSessions = fetchCollection(bizRef, "cash_sessions", uid, CashSession::class.java)

            val branchName = if (branchFilterId.isNullOrBlank()) {
                "All Branches"
            } else {
                fallbackState?.branches?.firstOrNull { it.id == branchFilterId }?.name ?: branchFilterId
            }

            Result.success(
                StoredTransactionsSnapshot(
                    business = business,
                    branchName = branchName,
                    branchFilterId = branchFilterId,
                    sales = sales,
                    refunds = refunds,
                    products = products,
                    stockMovements = movements,
                    journalEntries = journals,
                    ledgerAccounts = accounts,
                    expenses = expenses,
                    customers = customers,
                    suppliers = suppliers,
                    purchases = purchases,
                    otherIncomes = otherIncomes,
                    bankAccounts = bankAccounts,
                    cashSessions = cashSessions,
                    fetchedFromCloud = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fsErr = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr != null && fsErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(fsErr, OperationType.LIST, "businesses/$businessId")
                return Result.failure(fsErr)
            }
            if (fallbackState?.activeBusiness != null) {
                val suite = fallbackSuite ?: BusinessSuiteUiState()
                Result.success(
                    StoredTransactionsSnapshot(
                        business = fallbackState.activeBusiness,
                        branchName = if (branchFilterId.isNullOrBlank()) "All Branches" else (fallbackState.activeBranch?.name ?: branchFilterId),
                        branchFilterId = branchFilterId,
                        sales = fallbackState.sales,
                        refunds = fallbackState.refunds,
                        products = fallbackState.products,
                        stockMovements = fallbackState.stockMovements,
                        journalEntries = fallbackState.journalEntries,
                        ledgerAccounts = fallbackState.ledgerAccounts,
                        expenses = fallbackState.expenses,
                        customers = fallbackState.customers,
                        suppliers = fallbackState.suppliers,
                        purchases = fallbackState.purchases,
                        otherIncomes = suite.otherIncomes,
                        bankAccounts = suite.bankAccounts,
                        cashSessions = fallbackState.cashSessions,
                        fetchedFromCloud = false
                    )
                )
            } else {
                handleFirestoreError(e, OperationType.LIST, "businesses/$businessId")
                Result.failure(e)
            }
        }
    }

    private suspend fun <T : Any> fetchCollection(
        bizRef: com.google.firebase.firestore.DocumentReference,
        collectionName: String,
        uid: String,
        clazz: Class<T>
    ): List<T> {
        val snap = bizRef.collection(collectionName)
            .whereArrayContains("memberUids", uid)
            .get()
            .await()
        return snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun exportFirestoreToXlsxUri(
        context: Context,
        uri: Uri,
        businessId: String,
        branchFilterId: String? = null,
        selection: ExportReportSelection = ExportReportSelection.ALL,
        fallbackState: PosUiState? = null,
        fallbackSuite: BusinessSuiteUiState? = null
    ): Result<FirestoreExportSummary> {
        val snapshot = fetchFirestoreSnapshot(
            businessId = businessId,
            branchFilterId = branchFilterId,
            fallbackState = fallbackState,
            fallbackSuite = fallbackSuite
        ).getOrElse { return Result.failure(it) }

        val sheets = UniversalPosOfficialReportModule.buildAllSheets(snapshot, selection)
        ExcelWorkbookExporter.writeWorkbookToUri(
            context = context,
            uri = uri,
            sheets = sheets,
            businessName = snapshot.business.name.ifBlank { "Universal POS" },
            businessLogoBase64 = snapshot.business.logoBase64,
            accentColorHex = snapshot.business.invoiceAccentColorHex
        ).getOrElse { return Result.failure(it) }

        return Result.success(
            FirestoreExportSummary(
                sheetCount = sheets.size,
                salesCount = snapshot.sales.size,
                productsCount = snapshot.products.size,
                journalEntriesCount = snapshot.journalEntries.size,
                fetchedFromCloud = snapshot.fetchedFromCloud,
                formatLabel = "Excel (.xlsx)"
            )
        )
    }

    suspend fun exportFirestoreToPdfUri(
        context: Context,
        uri: Uri,
        businessId: String,
        branchFilterId: String? = null,
        selection: ExportReportSelection = ExportReportSelection.ALL,
        fallbackState: PosUiState? = null,
        fallbackSuite: BusinessSuiteUiState? = null
    ): Result<FirestoreExportSummary> {
        val snapshot = fetchFirestoreSnapshot(
            businessId = businessId,
            branchFilterId = branchFilterId,
            fallbackState = fallbackState,
            fallbackSuite = fallbackSuite
        ).getOrElse { return Result.failure(it) }

        val sections = FinancialStatementExportModule.buildFinancialSections(snapshot, selection)
        FinancialStatementExportModule.writeFinancialStatementsPacketPdfToUri(
            context = context,
            uri = uri,
            snapshot = snapshot,
            selection = selection
        ).getOrElse { return Result.failure(it) }

        return Result.success(
            FirestoreExportSummary(
                sheetCount = sections.size,
                salesCount = snapshot.sales.size,
                productsCount = snapshot.products.size,
                journalEntriesCount = snapshot.journalEntries.size,
                fetchedFromCloud = snapshot.fetchedFromCloud,
                formatLabel = "Financial Statements Packet (.pdf)"
            )
        )
    }

    companion object {
        fun convertSnapshotToXlsxBytes(
            snapshot: StoredTransactionsSnapshot,
            selection: ExportReportSelection = ExportReportSelection.ALL
        ): ByteArray = ExcelWorkbookExporter.buildWorkbookBytes(
            sheets = UniversalPosOfficialReportModule.buildAllSheets(snapshot, selection),
            businessName = snapshot.business.name.ifBlank { "Universal POS" },
            businessLogoBase64 = snapshot.business.logoBase64,
            accentColorHex = snapshot.business.invoiceAccentColorHex
        )

        fun convertSnapshotToFinancialPdfBytes(
            snapshot: StoredTransactionsSnapshot,
            selection: ExportReportSelection = ExportReportSelection.ALL
        ): ByteArray = FinancialStatementExportModule.buildFinancialStatementsPacketPdfBytes(snapshot, selection)
    }
}
