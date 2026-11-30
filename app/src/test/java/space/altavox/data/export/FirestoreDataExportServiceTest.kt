package space.altavox.data.export

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import space.altavox.domain.model.Business
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.LedgerAccount
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.ui.export.ExportReportSelection
import space.altavox.ui.export.StoredTransactionsSnapshot
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirestoreDataExportServiceTest {

    private lateinit var context: Context
    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var service: FirestoreDataExportService

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val app = if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.aistudio.universalpos.test")
                    .setProjectId("demo-universal-pos")
                    .setApiKey("fake-api-key")
                    .build()
            )
        } else {
            FirebaseApp.getInstance()
        }
        val dbId = "ai-studio-android-universa-d4177dc6-bd5f-404b-a6a1-3e3ce97006be"
        db = FirebaseFirestore.getInstance(app, dbId)
        auth = FirebaseAuth.getInstance(app)
        auth.signOut()
        service = FirestoreDataExportService(db = db, auth = auth)
    }

    @Test
    fun `fetchFirestoreSnapshot rejects unauthenticated calls before querying Firestore`() = runTest {
        val result = service.fetchFirestoreSnapshot(businessId = "biz-unauth")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Google sign-in", ignoreCase = true) == true)
    }

    @Test
    fun `conversion helpers write formatted xlsx workbook and pdf statement files to disk`() {
        val ts = Timestamp(1_800_000_000L, 0)
        val snapshot = StoredTransactionsSnapshot(
            business = Business(id = "biz-1", name = "Kariakoo Wholesale", currency = "TZS"),
            sales = listOf(
                Sale(
                    id = "s1",
                    receiptNumber = "RCP-901",
                    customerName = "Mlimani Mart",
                    cashierName = "Salim",
                    paymentSummary = "CASH",
                    status = "COMPLETED",
                    subtotalMinor = 50_000L,
                    taxMinor = 9_000L,
                    totalMinor = 59_000L,
                    paidMinor = 59_000L,
                    costOfGoodsMinor = 35_000L,
                    createdAt = ts
                )
            ),
            products = listOf(
                Product(
                    id = "p1",
                    name = "Basmati Rice 5Kg",
                    sku = "RIC-5K",
                    purchasePriceMinor = 12_000L,
                    sellingPriceMinor = 18_000L,
                    stockQty = 25L,
                    minStockLevel = 5L
                )
            ),
            ledgerAccounts = listOf(
                LedgerAccount(id = "1", code = "1010", name = "Cash Drawer", accountType = "ASSET", normalSide = "DEBIT"),
                LedgerAccount(id = "2", code = "4000", name = "Sales Revenue", accountType = "REVENUE", normalSide = "CREDIT")
            ),
            journalEntries = listOf(
                JournalEntry(
                    id = "j1",
                    entryNumber = "JRN-001",
                    sourceType = "SALE",
                    description = "Cash Sale RCP-901",
                    totalDebitMinor = 59_000L,
                    totalCreditMinor = 59_000L,
                    createdAt = ts,
                    lines = listOf(
                        mapOf("accountCode" to "1010", "accountName" to "Cash Drawer", "debitMinor" to 59_000L, "creditMinor" to 0L),
                        mapOf("accountCode" to "4000", "accountName" to "Sales Revenue", "debitMinor" to 0L, "creditMinor" to 59_000L)
                    )
                )
            )
        )

        val xlsxBytes = FirestoreDataExportService.convertSnapshotToXlsxBytes(snapshot, ExportReportSelection.ALL)
        val xlsxEntries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                xlsxEntries[e.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        assertTrue(xlsxEntries.getValue("xl/workbook.xml").contains("Sales Report"))
        assertTrue(xlsxEntries.getValue("xl/workbook.xml").contains("Inventory Report"))
        assertTrue(xlsxEntries.getValue("xl/workbook.xml").contains("General Ledger"))
        assertTrue(xlsxEntries.getValue("xl/worksheets/sheet4.xml").contains("RCP-901"))
        assertTrue(xlsxEntries.getValue("xl/worksheets/sheet5.xml").contains("RIC-5K"))

        val pdfBytes = FirestoreDataExportService.convertSnapshotToFinancialPdfBytes(snapshot, ExportReportSelection.FINANCIAL_STATEMENTS)
        val outFile = File(context.cacheDir, "test_statements.pdf")
        outFile.writeBytes(pdfBytes)
        val fileUri = Uri.fromFile(outFile)
        assertTrue(outFile.exists() && fileUri.path != null)
        assertTrue(pdfBytes.toString(Charsets.US_ASCII).startsWith("%PDF-1.4"))
    }
}
