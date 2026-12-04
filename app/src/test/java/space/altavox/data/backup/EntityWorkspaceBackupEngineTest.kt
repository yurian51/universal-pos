package space.altavox.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.Supplier

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EntityWorkspaceBackupEngineTest {

    @Test
    fun `selective export and diff preview validates SHA-256 and detects new vs updated entities`() {
        val biz = Business(id = "biz_1", name = "Karibu Traders", currency = "TZS", taxRateBps = 1800L)
        val products = listOf(
            Product(id = "p1", name = "Sugar 1kg", sku = "SUG1", sellingPriceMinor = 3200L, stockQty = 50L),
            Product(id = "p2", name = "Consulting", itemType = "SERVICE", sellingPriceMinor = 15000L)
        )
        val customers = listOf(
            Customer(id = "c1", name = "Asha Said", phone = "+255712000111")
        )
        val banks = listOf(
            BankAccount(id = "b1", bankName = "CRDB", accountName = "Main", accountNumber = "01501", balanceMinor = 500_000L)
        )

        val json = EntityWorkspaceBackupEngine.buildSnapshotJson(
            business = biz,
            selectedModules = setOf(BackupEntityModule.PRODUCTS, BackupEntityModule.CUSTOMERS, BackupEntityModule.BANK_ACCOUNTS),
            products = products,
            customers = customers,
            suppliers = listOf(Supplier(id = "s1", name = "Ignored Supplier")),
            expenses = listOf(Expense(id = "e1", title = "Ignored Expense", amountMinor = 1000L)),
            bankAccounts = banks,
            exportedAtEpochMs = 1_765_000_000_000L
        )

        val preview = EntityWorkspaceBackupEngine.parseAndPreviewDiff(
            rawJson = json,
            existingProducts = listOf(Product(id = "p1", name = "Old Sugar")), // p1 updated, p2 new
            existingCustomers = emptyList(), // c1 new
            existingSuppliers = emptyList(),
            existingExpenses = emptyList(),
            existingBanks = listOf(BankAccount(id = "b1", bankName = "CRDB"))
        ).getOrThrow()

        assertTrue(preview.checksumVerified)
        assertEquals("biz_1", preview.businessId)
        assertEquals(setOf(BackupEntityModule.PRODUCTS, BackupEntityModule.CUSTOMERS, BackupEntityModule.BANK_ACCOUNTS), preview.availableModules)
        assertEquals(1, preview.productsNew)
        assertEquals(1, preview.productsUpdated)
        assertEquals(1, preview.customersNew)
        assertEquals(0, preview.customersUpdated)
        assertEquals(0, preview.banksNew)
        assertEquals(1, preview.banksUpdated)
    }

    @Test
    fun `tampered backup JSON triggers checksum mismatch failure`() {
        val biz = Business(id = "biz_1", name = "Karibu Traders")
        val json = EntityWorkspaceBackupEngine.buildSnapshotJson(
            business = biz,
            selectedModules = setOf(BackupEntityModule.PRODUCTS),
            products = listOf(Product(id = "p1", name = "Maize Flour", sellingPriceMinor = 2500L)),
            customers = emptyList(),
            suppliers = emptyList(),
            expenses = emptyList(),
            bankAccounts = emptyList()
        )
        val tampered = json.replace("Maize Flour", "Hacked Flour")
        val result = EntityWorkspaceBackupEngine.parseAndPreviewDiff(
            rawJson = tampered,
            existingProducts = emptyList(),
            existingCustomers = emptyList(),
            existingSuppliers = emptyList(),
            existingExpenses = emptyList(),
            existingBanks = emptyList()
        )
        assertFalse(result.isSuccess)
        assertTrue(result.exceptionOrNull()?.message?.contains("checksum", ignoreCase = true) == true)
    }
}
