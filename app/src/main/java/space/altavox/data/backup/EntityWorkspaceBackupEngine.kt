package space.altavox.data.backup

import org.json.JSONArray
import org.json.JSONObject
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.Supplier
import java.security.MessageDigest

enum class BackupEntityModule(
    val key: String,
    val labelEn: String,
    val labelSw: String
) {
    PRODUCTS("products", "Products & Services", "Bidhaa na Huduma"),
    CUSTOMERS("customers", "Customers", "Wateja"),
    SUPPLIERS("suppliers", "Suppliers", "Wasambazaji"),
    EXPENSES("expenses", "Expenses", "Matumizi"),
    BANK_ACCOUNTS("bankAccounts", "Bank Accounts", "Akaunti za Benki"),
    SETTINGS("settings", "Business Profile & Tax Settings", "Mipangilio ya Biashara & Kodi")
}

data class RestorableBusinessSettings(
    val taxRateBps: Long,
    val receiptFooter: String,
    val allowNegativeStock: Boolean,
    val requireMobileMoneyRef: Boolean
)

data class ParsedWorkspaceSnapshot(
    val products: List<Product> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val bankAccounts: List<BankAccount> = emptyList(),
    val settings: RestorableBusinessSettings? = null
)

data class WorkspaceBackupPreview(
    val schemaVersion: Int,
    val businessId: String,
    val businessName: String,
    val exportedAtEpochMs: Long,
    val checksumVerified: Boolean,
    val sha256Checksum: String,
    val availableModules: Set<BackupEntityModule>,
    val productsNew: Int,
    val productsUpdated: Int,
    val customersNew: Int,
    val customersUpdated: Int,
    val suppliersNew: Int,
    val suppliersUpdated: Int,
    val expensesNew: Int,
    val expensesUpdated: Int,
    val banksNew: Int,
    val banksUpdated: Int,
    val hasSettingsPatch: Boolean,
    val parsedSnapshot: ParsedWorkspaceSnapshot
)

object EntityWorkspaceBackupEngine {
    const val SCHEMA_VERSION = 2

    fun computeSha256Hex(canonicalPayload: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(canonicalPayload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    fun buildSnapshotJson(
        business: Business?,
        selectedModules: Set<BackupEntityModule>,
        products: List<Product>,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        expenses: List<Expense>,
        bankAccounts: List<BankAccount>,
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): String {
        val dataObj = JSONObject()
        val countsObj = JSONObject()

        if (BackupEntityModule.PRODUCTS in selectedModules) {
            countsObj.put("products", products.size)
            dataObj.put("products", JSONArray().apply {
                products.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("branchId", p.branchId)
                        put("warehouseId", p.warehouseId)
                        put("itemType", p.itemType)
                        put("name", p.name)
                        put("description", p.description)
                        put("sku", p.sku)
                        put("barcode", p.barcode)
                        put("category", p.category)
                        put("unit", p.unit)
                        put("purchasePriceMinor", p.purchasePriceMinor)
                        put("sellingPriceMinor", p.sellingPriceMinor)
                        put("wholesalePriceMinor", p.wholesalePriceMinor)
                        put("taxRateBps", p.taxRateBps)
                        put("stockQty", p.stockQty)
                        put("minStockLevel", p.minStockLevel)
                        put("isActive", p.isActive)
                    })
                }
            })
        }
        if (BackupEntityModule.CUSTOMERS in selectedModules) {
            countsObj.put("customers", customers.size)
            dataObj.put("customers", JSONArray().apply {
                customers.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("phone", c.phone)
                        put("email", c.email)
                        put("address", c.address)
                        put("category", c.category)
                        put("priceTier", c.priceTier)
                        put("creditLimitMinor", c.creditLimitMinor)
                        put("outstandingBalanceMinor", c.outstandingBalanceMinor)
                        put("loyaltyPoints", c.loyaltyPoints)
                    })
                }
            })
        }
        if (BackupEntityModule.SUPPLIERS in selectedModules) {
            countsObj.put("suppliers", suppliers.size)
            dataObj.put("suppliers", JSONArray().apply {
                suppliers.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("contactPerson", s.contactPerson)
                        put("phone", s.phone)
                        put("email", s.email)
                        put("address", s.address)
                        put("outstandingBalanceMinor", s.outstandingBalanceMinor)
                        put("totalPurchasedMinor", s.totalPurchasedMinor)
                    })
                }
            })
        }
        if (BackupEntityModule.EXPENSES in selectedModules) {
            countsObj.put("expenses", expenses.size)
            dataObj.put("expenses", JSONArray().apply {
                expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("branchId", e.branchId)
                        put("title", e.title)
                        put("category", e.category)
                        put("amountMinor", e.amountMinor)
                        put("paymentMethod", e.paymentMethod)
                        put("notes", e.notes)
                    })
                }
            })
        }
        if (BackupEntityModule.BANK_ACCOUNTS in selectedModules) {
            countsObj.put("bankAccounts", bankAccounts.size)
            dataObj.put("bankAccounts", JSONArray().apply {
                bankAccounts.forEach { b ->
                    put(JSONObject().apply {
                        put("id", b.id)
                        put("bankName", b.bankName)
                        put("accountName", b.accountName)
                        put("accountNumber", b.accountNumber)
                        put("branchName", b.branchName)
                        put("openingBalanceMinor", b.openingBalanceMinor)
                        put("balanceMinor", b.balanceMinor)
                    })
                }
            })
        }
        if (BackupEntityModule.SETTINGS in selectedModules && business != null) {
            countsObj.put("settings", 1)
            dataObj.put("settings", JSONObject().apply {
                put("taxRateBps", business.taxRateBps)
                put("receiptFooter", business.receiptFooter)
                put("allowNegativeStock", business.allowNegativeStock)
                put("requireMobileMoneyRef", business.requireMobileMoneyRef)
            })
        }

        val canonicalDataStr = dataObj.toString()
        val checksum = computeSha256Hex(canonicalDataStr)

        val root = JSONObject().apply {
            put("manifest", JSONObject().apply {
                put("schemaVersion", SCHEMA_VERSION)
                put("app", AppBrand.APP_NAME)
                put("businessId", business?.id.orEmpty())
                put("businessName", business?.name.orEmpty())
                put("currency", business?.currency ?: "TZS")
                put("exportedAtEpochMs", exportedAtEpochMs)
                put("includedModules", JSONArray(selectedModules.map { it.key }))
                put("entityCounts", countsObj)
                put("sha256Checksum", checksum)
            })
            put("data", dataObj)
        }
        return root.toString(2)
    }

    fun parseAndPreviewDiff(
        rawJson: String,
        existingProducts: List<Product>,
        existingCustomers: List<Customer>,
        existingSuppliers: List<Supplier>,
        existingExpenses: List<Expense>,
        existingBanks: List<BankAccount>
    ): Result<WorkspaceBackupPreview> = runCatching {
        val root = JSONObject(rawJson)
        val manifest = root.optJSONObject("manifest")
        val schemaVersion = manifest?.optInt("schemaVersion", 1) ?: 1
        require(schemaVersion in 1..SCHEMA_VERSION) { "Unsupported backup schema version ($schemaVersion)." }

        val dataObj = root.optJSONObject("data") ?: root // support legacy v1 flat JSON
        val expectedChecksum = manifest?.optString("sha256Checksum").orEmpty()
        val checksumValid = if (expectedChecksum.isNotBlank()) {
            val actualChecksum = computeSha256Hex(dataObj.toString())
            require(actualChecksum == expectedChecksum) {
                "Backup integrity check failed (SHA-256 checksum mismatch)."
            }
            true
        } else {
            false
        }

        val bizObj = root.optJSONObject("business")
        val businessId = manifest?.optString("businessId").orEmpty().ifBlank { bizObj?.optString("id").orEmpty() }
        val businessName = manifest?.optString("businessName").orEmpty().ifBlank { bizObj?.optString("name").orEmpty() }
        val exportedAt = manifest?.optLong("exportedAtEpochMs", 0L)?.takeIf { it > 0L }
            ?: root.optLong("exportedAtEpochMs", System.currentTimeMillis())

        val available = mutableSetOf<BackupEntityModule>()

        val products = mutableListOf<Product>()
        dataObj.optJSONArray("products")?.let { arr ->
            available += BackupEntityModule.PRODUCTS
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                products += Product(
                    id = o.optString("id"),
                    branchId = o.optString("branchId"),
                    warehouseId = o.optString("warehouseId"),
                    itemType = o.optString("itemType", "PRODUCT").ifBlank { "PRODUCT" },
                    name = o.optString("name"),
                    description = o.optString("description"),
                    sku = o.optString("sku"),
                    barcode = o.optString("barcode"),
                    category = o.optString("category", "General").ifBlank { "General" },
                    unit = o.optString("unit", "Pcs").ifBlank { "Pcs" },
                    purchasePriceMinor = o.optLong("purchasePriceMinor", 0L),
                    sellingPriceMinor = o.optLong("sellingPriceMinor", 0L),
                    wholesalePriceMinor = o.optLong("wholesalePriceMinor", 0L),
                    taxRateBps = o.optLong("taxRateBps", 1800L),
                    stockQty = o.optLong("stockQty", 0L).coerceAtLeast(0L),
                    minStockLevel = o.optLong("minStockLevel", 5L).coerceAtLeast(0L),
                    isActive = o.optBoolean("isActive", true)
                )
            }
        }

        val customers = mutableListOf<Customer>()
        dataObj.optJSONArray("customers")?.let { arr ->
            available += BackupEntityModule.CUSTOMERS
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                customers += Customer(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    phone = o.optString("phone"),
                    email = o.optString("email"),
                    address = o.optString("address"),
                    category = o.optString("category", "Retail").ifBlank { "Retail" },
                    priceTier = o.optString("priceTier", "RETAIL").ifBlank { "RETAIL" },
                    creditLimitMinor = o.optLong("creditLimitMinor", 0L).coerceAtLeast(0L),
                    outstandingBalanceMinor = o.optLong("outstandingBalanceMinor", 0L).coerceAtLeast(0L),
                    loyaltyPoints = o.optLong("loyaltyPoints", 0L).coerceAtLeast(0L)
                )
            }
        }

        val suppliers = mutableListOf<Supplier>()
        dataObj.optJSONArray("suppliers")?.let { arr ->
            available += BackupEntityModule.SUPPLIERS
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                suppliers += Supplier(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    contactPerson = o.optString("contactPerson"),
                    phone = o.optString("phone"),
                    email = o.optString("email"),
                    address = o.optString("address"),
                    outstandingBalanceMinor = o.optLong("outstandingBalanceMinor", 0L).coerceAtLeast(0L),
                    totalPurchasedMinor = o.optLong("totalPurchasedMinor", 0L).coerceAtLeast(0L)
                )
            }
        }

        val expenses = mutableListOf<Expense>()
        dataObj.optJSONArray("expenses")?.let { arr ->
            available += BackupEntityModule.EXPENSES
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                expenses += Expense(
                    id = o.optString("id"),
                    branchId = o.optString("branchId"),
                    title = o.optString("title"),
                    category = o.optString("category", "General").ifBlank { "General" },
                    amountMinor = o.optLong("amountMinor", 0L).coerceAtLeast(0L),
                    paymentMethod = o.optString("paymentMethod", "CASH").ifBlank { "CASH" },
                    notes = o.optString("notes")
                )
            }
        }

        val banks = mutableListOf<BankAccount>()
        dataObj.optJSONArray("bankAccounts")?.let { arr ->
            available += BackupEntityModule.BANK_ACCOUNTS
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                banks += BankAccount(
                    id = o.optString("id"),
                    bankName = o.optString("bankName"),
                    accountName = o.optString("accountName"),
                    accountNumber = o.optString("accountNumber"),
                    branchName = o.optString("branchName"),
                    openingBalanceMinor = o.optLong("openingBalanceMinor", 0L),
                    balanceMinor = o.optLong("balanceMinor", 0L)
                )
            }
        }

        val settingsPatch = dataObj.optJSONObject("settings")?.let { s ->
            available += BackupEntityModule.SETTINGS
            RestorableBusinessSettings(
                taxRateBps = s.optLong("taxRateBps", 1800L).coerceIn(0L, 10000L),
                receiptFooter = s.optString("receiptFooter"),
                allowNegativeStock = s.optBoolean("allowNegativeStock", false),
                requireMobileMoneyRef = s.optBoolean("requireMobileMoneyRef", false)
            )
        }

        val existingProductIds = existingProducts.map { it.id }.toSet()
        val existingCustomerIds = existingCustomers.map { it.id }.toSet()
        val existingSupplierIds = existingSuppliers.map { it.id }.toSet()
        val existingExpenseIds = existingExpenses.map { it.id }.toSet()
        val existingBankIds = existingBanks.map { it.id }.toSet()

        WorkspaceBackupPreview(
            schemaVersion = schemaVersion,
            businessId = businessId,
            businessName = businessName,
            exportedAtEpochMs = exportedAt,
            checksumVerified = checksumValid,
            sha256Checksum = expectedChecksum,
            availableModules = available,
            productsNew = products.count { it.id.isBlank() || it.id !in existingProductIds },
            productsUpdated = products.count { it.id.isNotBlank() && it.id in existingProductIds },
            customersNew = customers.count { it.id.isBlank() || it.id !in existingCustomerIds },
            customersUpdated = customers.count { it.id.isNotBlank() && it.id in existingCustomerIds },
            suppliersNew = suppliers.count { it.id.isBlank() || it.id !in existingSupplierIds },
            suppliersUpdated = suppliers.count { it.id.isNotBlank() && it.id in existingSupplierIds },
            expensesNew = expenses.count { it.id.isBlank() || it.id !in existingExpenseIds },
            expensesUpdated = expenses.count { it.id.isNotBlank() && it.id in existingExpenseIds },
            banksNew = banks.count { it.id.isBlank() || it.id !in existingBankIds },
            banksUpdated = banks.count { it.id.isNotBlank() && it.id in existingBankIds },
            hasSettingsPatch = settingsPatch != null,
            parsedSnapshot = ParsedWorkspaceSnapshot(
                products = products,
                customers = customers,
                suppliers = suppliers,
                expenses = expenses,
                bankAccounts = banks,
                settings = settingsPatch
            )
        )
    }
}
