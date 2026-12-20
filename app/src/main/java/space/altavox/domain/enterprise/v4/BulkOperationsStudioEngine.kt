package space.altavox.domain.enterprise.v4

import org.json.JSONArray
import org.json.JSONObject
import space.altavox.domain.finance.BulkPriceAdjustmentEngine
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier

enum class BulkOperationType(
    val targetEntity: String,
    val labelEn: String,
    val labelSw: String,
    val highRisk: Boolean = false
) {
    PRICE_PCT("PRODUCT", "Price % Adjust", "Badili Bei kwa %", true),
    PRICE_FIXED_DELTA("PRODUCT", "Price Fixed Delta", "Ongeza/Punguza Bei", true),
    CATEGORY_RENAME("PRODUCT", "Bulk Category", "Badili Kundi"),
    TAX_RATE_BPS("PRODUCT", "Bulk Tax Rate (bps)", "Badili Kodi (bps)", true),
    MIN_STOCK_LEVEL("PRODUCT", "Min Stock Threshold", "Kiwango cha Chini"),
    ACTIVE_STATE("PRODUCT", "Activate / Archive", "Washa / Zima Bidhaa", true),
    SKU_PREFIX_ASSIGN("PRODUCT", "Generate SKU Prefix", "Tengeneza Kiambishi SKU"),
    CREDIT_LIMIT("CUSTOMER", "Credit Limit", "Ukomo wa Mkopo", true),
    CUSTOMER_TYPE("CUSTOMER", "Customer Tier/Type", "Daraja la Mteja"),
    SUPPLIER_TIN_OR_NOTE("SUPPLIER", "Update TIN/Address Note", "Sasisha TIN/Anuani"),
    EXPENSE_RECATEGORIZE("EXPENSE", "Recategorize Expenses", "Panga Upya Matumizi"),
    PURCHASE_QC_STATUS("PURCHASE", "Bulk PO QC Status", "Hali ya Ukaguzi wa PO"),
    MEMBER_BRANCH_ASSIGN("EMPLOYEE", "Assign Branch", "Panga Tawi la Mfanyakazi", true),
    MEMBER_ROLE_CHANGE("EMPLOYEE", "Change Role", "Badili Jukumu", true),
    SALE_ANNOTATE_ONLY("SALE", "Audit Annotation (Safe)", "Ongeza Maelezo (Salama)")
}

enum class BulkFilterOperator(val label: String) {
    ALL("All"),
    CONTAINS("Contains"),
    EQUALS("Equals"),
    GT("Greater Than"),
    LTE("Less/Equal")
}

data class BulkConditionFilter(
    val field: String = "",
    val operator: BulkFilterOperator = BulkFilterOperator.ALL,
    val value: String = ""
) {
    fun isActive(): Boolean = operator != BulkFilterOperator.ALL && field.isNotBlank() && value.isNotBlank()

    fun matches(textValue: String, numericValue: Long? = null): Boolean {
        if (!isActive()) return true
        val target = value.trim()
        return when (operator) {
            BulkFilterOperator.ALL -> true
            BulkFilterOperator.CONTAINS -> textValue.contains(target, ignoreCase = true)
            BulkFilterOperator.EQUALS -> textValue.equals(target, ignoreCase = true)
            BulkFilterOperator.GT -> {
                val threshold = target.toLongOrNull() ?: return false
                (numericValue ?: return false) > threshold
            }
            BulkFilterOperator.LTE -> {
                val threshold = target.toLongOrNull() ?: return false
                (numericValue ?: return false) <= threshold
            }
        }
    }
}

data class BulkChangeRow(
    val entityId: String,
    val label: String,
    val field: String,
    val beforeValue: String,
    val afterValue: String
)

data class BulkPreviewResult(
    val operationType: BulkOperationType,
    val rows: List<BulkChangeRow>,
    val updatedProducts: List<Product> = emptyList(),
    val updatedCustomers: List<Customer> = emptyList(),
    val updatedSuppliers: List<Supplier> = emptyList(),
    val updatedExpenses: List<Expense> = emptyList(),
    val updatedPurchases: List<PurchaseOrder> = emptyList(),
    val updatedMembers: List<BusinessMember> = emptyList(),
    val updatedSales: List<Sale> = emptyList(),
    val estimatedPriceDeltaMinor: Long = 0L,
    val estimatedInventoryUnitsAffected: Long = 0L,
    val warning: String = "",
    val requiresConfirmation: Boolean = false
) {
    val affectedCount: Int get() = rows.size
}

/**
 * Enterprise Bulk Operations Studio engine covering products, customers, suppliers,
 * expenses, purchases, employees, and safe non-destructive sale annotations.
 * Enforces accounting safety: NEVER hard-deletes finalized sales or financial records.
 */
object BulkOperationsStudioEngine {

    private val ALLOWED_QC = setOf("PENDING", "PASSED", "HOLD", "FAILED")
    private val ALLOWED_TIERS = setOf("RETAIL", "WHOLESALE", "CORPORATE", "VIP", "REGULAR")
    private val ALLOWED_ROLES = setOf("MANAGER", "CASHIER", "ACCOUNTANT", "INVENTORY_MANAGER", "SALESPERSON", "ADMINISTRATOR")

    fun previewProductOperation(
        products: List<Product>,
        selectedIds: Set<String>,
        op: BulkOperationType,
        rawValue: String,
        filter: BulkConditionFilter = BulkConditionFilter()
    ): Result<BulkPreviewResult> {
        val targets = products.filter { p ->
            p.id in selectedIds && when (filter.field.lowercase()) {
                "category" -> filter.matches(p.category)
                "name" -> filter.matches(p.name)
                "sku" -> filter.matches(p.sku)
                "stockqty", "stock" -> filter.matches(p.stockQty.toString(), p.stockQty)
                "sellingpriceminor", "price" -> filter.matches(p.sellingPriceMinor.toString(), p.sellingPriceMinor)
                else -> !filter.isActive()
            }
        }
        if (targets.isEmpty()) return Result.failure(IllegalArgumentException("No products matched the selection/condition."))

        val rows = mutableListOf<BulkChangeRow>()
        val updated = mutableListOf<Product>()
        var priceDeltaSum = 0L
        var stockSum = 0L

        when (op) {
            BulkOperationType.PRICE_PCT -> {
                val pct = rawValue.trim().toDoubleOrNull()
                    ?: return Result.failure(IllegalArgumentException("Enter a valid percentage (e.g. 5 or -10)."))
                if (!pct.isFinite() || pct !in BulkPriceAdjustmentEngine.MIN_PERCENT_CHANGE..BulkPriceAdjustmentEngine.MAX_PERCENT_CHANGE) {
                    return Result.failure(IllegalArgumentException("Percentage must be between -99% and +500%."))
                }
                targets.forEach { p ->
                    val next = BulkPriceAdjustmentEngine.adjustProduct(p, pct)
                    priceDeltaSum += (next.sellingPriceMinor - p.sellingPriceMinor)
                    stockSum += p.stockQty.coerceAtLeast(0L)
                    rows += BulkChangeRow(p.id, p.name, "sellingPriceMinor", p.sellingPriceMinor.toString(), next.sellingPriceMinor.toString())
                    updated += next
                }
            }
            BulkOperationType.PRICE_FIXED_DELTA -> {
                val deltaMinor = rawValue.trim().toLongOrNull()
                    ?: return Result.failure(IllegalArgumentException("Enter a valid minor-unit delta (e.g. 50000 or -20000)."))
                targets.forEach { p ->
                    val nextPrice = (p.sellingPriceMinor + deltaMinor).coerceAtLeast(0L)
                    priceDeltaSum += (nextPrice - p.sellingPriceMinor)
                    stockSum += p.stockQty.coerceAtLeast(0L)
                    rows += BulkChangeRow(p.id, p.name, "sellingPriceMinor", p.sellingPriceMinor.toString(), nextPrice.toString())
                    updated += p.copy(sellingPriceMinor = nextPrice)
                }
            }
            BulkOperationType.CATEGORY_RENAME -> {
                val category = rawValue.trim()
                if (category.isBlank()) return Result.failure(IllegalArgumentException("Category name is required."))
                targets.forEach { p ->
                    rows += BulkChangeRow(p.id, p.name, "category", p.category, category)
                    updated += p.copy(category = category)
                }
            }
            BulkOperationType.TAX_RATE_BPS -> {
                val bps = rawValue.trim().toLongOrNull()
                    ?: return Result.failure(IllegalArgumentException("Enter tax rate in bps (e.g. 1800 for 18%)."))
                if (bps !in 0L..5000L) return Result.failure(IllegalArgumentException("Tax rate must be 0..5000 bps (0–50%)."))
                targets.forEach { p ->
                    rows += BulkChangeRow(p.id, p.name, "taxRateBps", p.taxRateBps.toString(), bps.toString())
                    updated += p.copy(taxRateBps = bps)
                }
            }
            BulkOperationType.MIN_STOCK_LEVEL -> {
                val minStock = rawValue.trim().toLongOrNull()
                    ?: return Result.failure(IllegalArgumentException("Enter a valid non-negative integer."))
                if (minStock < 0L) return Result.failure(IllegalArgumentException("Min stock cannot be negative."))
                targets.forEach { p ->
                    rows += BulkChangeRow(p.id, p.name, "minStockLevel", p.minStockLevel.toString(), minStock.toString())
                    updated += p.copy(minStockLevel = minStock)
                }
            }
            BulkOperationType.ACTIVE_STATE -> {
                val active = rawValue.trim().equals("true", ignoreCase = true) ||
                    rawValue.trim().equals("active", ignoreCase = true) ||
                    rawValue.trim() == "1"
                targets.forEach { p ->
                    rows += BulkChangeRow(p.id, p.name, "isActive", p.isActive.toString(), active.toString())
                    updated += p.copy(isActive = active)
                }
            }
            BulkOperationType.SKU_PREFIX_ASSIGN -> {
                val prefix = rawValue.trim().uppercase().replace(Regex("[^A-Z0-9-]"), "")
                if (prefix.length < 2) return Result.failure(IllegalArgumentException("SKU prefix must be at least 2 alphanumeric chars."))
                targets.forEachIndexed { idx, p ->
                    val nextSku = p.sku.takeIf { it.isNotBlank() && it.startsWith(prefix) }
                        ?: "$prefix-${(idx + 1).toString().padStart(4, '0')}"
                    rows += BulkChangeRow(p.id, p.name, "sku", p.sku, nextSku)
                    updated += p.copy(sku = nextSku)
                }
            }
            else -> return Result.failure(IllegalArgumentException("Operation $op does not apply to Products."))
        }

        val confirm = op.highRisk || targets.size >= 10
        val warning = if (targets.size >= 25) {
            "High-impact batch (${targets.size} records): review diffs carefully before applying."
        } else if (op == BulkOperationType.ACTIVE_STATE && !rawValue.equals("true", true) && rawValue != "1") {
            "Products will be archived (soft-disabled), never hard-deleted from historical sales."
        } else ""
        return Result.success(
            BulkPreviewResult(
                operationType = op,
                rows = rows,
                updatedProducts = updated,
                estimatedPriceDeltaMinor = priceDeltaSum,
                estimatedInventoryUnitsAffected = stockSum,
                warning = warning,
                requiresConfirmation = confirm
            )
        )
    }

    fun previewCustomerOperation(
        customers: List<Customer>,
        selectedIds: Set<String>,
        op: BulkOperationType,
        rawValue: String,
        filter: BulkConditionFilter = BulkConditionFilter()
    ): Result<BulkPreviewResult> {
        val targets = customers.filter { c ->
            c.id in selectedIds && when (filter.field.lowercase()) {
                "customertype", "tier" -> filter.matches(c.customerType)
                "name" -> filter.matches(c.name)
                "outstandingbalanceminor", "debt" -> filter.matches(c.outstandingBalanceMinor.toString(), c.outstandingBalanceMinor)
                else -> !filter.isActive()
            }
        }
        if (targets.isEmpty()) return Result.failure(IllegalArgumentException("No customers matched the selection/condition."))

        val rows = mutableListOf<BulkChangeRow>()
        val updated = mutableListOf<Customer>()
        when (op) {
            BulkOperationType.CREDIT_LIMIT -> {
                val limitMinor = rawValue.trim().toLongOrNull()
                    ?: return Result.failure(IllegalArgumentException("Enter a valid non-negative credit limit in minor units."))
                if (limitMinor < 0L) return Result.failure(IllegalArgumentException("Credit limit cannot be negative."))
                targets.forEach { c ->
                    rows += BulkChangeRow(c.id, c.name, "creditLimitMinor", c.creditLimitMinor.toString(), limitMinor.toString())
                    updated += c.copy(creditLimitMinor = limitMinor)
                }
            }
            BulkOperationType.CUSTOMER_TYPE -> {
                val tier = rawValue.trim().uppercase()
                if (tier !in ALLOWED_TIERS) {
                    return Result.failure(IllegalArgumentException("Use RETAIL, WHOLESALE, CORPORATE, VIP, or REGULAR."))
                }
                targets.forEach { c ->
                    rows += BulkChangeRow(c.id, c.name, "customerType", c.customerType, tier)
                    updated += c.copy(customerType = tier)
                }
            }
            else -> return Result.failure(IllegalArgumentException("Operation $op does not apply to Customers."))
        }
        return Result.success(BulkPreviewResult(op, rows, updatedCustomers = updated, requiresConfirmation = op.highRisk || targets.size >= 10))
    }

    fun previewSupplierOperation(
        suppliers: List<Supplier>,
        selectedIds: Set<String>,
        rawAddressOrTinNote: String
    ): Result<BulkPreviewResult> {
        val clean = rawAddressOrTinNote.trim()
        if (clean.length < 2) return Result.failure(IllegalArgumentException("Enter an address or TIN note."))
        val targets = suppliers.filter { it.id in selectedIds }
        if (targets.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one supplier."))
        val rows = targets.map { BulkChangeRow(it.id, it.name, "address", it.address, clean) }
        return Result.success(BulkPreviewResult(BulkOperationType.SUPPLIER_TIN_OR_NOTE, rows, updatedSuppliers = targets.map { it.copy(address = clean) }))
    }

    fun previewExpenseRecategorize(
        expenses: List<Expense>,
        selectedIds: Set<String>,
        newCategory: String
    ): Result<BulkPreviewResult> {
        val clean = newCategory.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("New expense category is required."))
        val targets = expenses.filter { it.id in selectedIds }
        if (targets.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one expense."))
        val rows = targets.map { BulkChangeRow(it.id, it.title.ifBlank { it.expenseNumber }, "category", it.category, clean) }
        return Result.success(
            BulkPreviewResult(
                operationType = BulkOperationType.EXPENSE_RECATEGORIZE,
                rows = rows,
                updatedExpenses = targets.map { it.copy(category = clean) },
                warning = "Amounts and payment methods remain untouched to preserve cashbook integrity."
            )
        )
    }

    fun previewPurchaseQcUpdate(
        purchases: List<PurchaseOrder>,
        selectedIds: Set<String>,
        newQcStatus: String
    ): Result<BulkPreviewResult> {
        val clean = newQcStatus.trim().uppercase()
        if (clean !in ALLOWED_QC) return Result.failure(IllegalArgumentException("Use PENDING, PASSED, HOLD, or FAILED."))
        val targets = purchases.filter { it.id in selectedIds }
        if (targets.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one purchase order."))
        val rows = targets.map { BulkChangeRow(it.id, it.poNumber.ifBlank { it.id }, "qcStatus", it.qcStatus, clean) }
        return Result.success(
            BulkPreviewResult(
                operationType = BulkOperationType.PURCHASE_QC_STATUS,
                rows = rows,
                updatedPurchases = targets.map { it.copy(qcStatus = clean) }
            )
        )
    }

    fun previewMemberOperation(
        members: List<BusinessMember>,
        selectedIds: Set<String>,
        op: BulkOperationType,
        rawValue: String,
        actorUid: String
    ): Result<BulkPreviewResult> {
        val targets = members.filter { it.id in selectedIds }
        if (targets.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one employee."))
        return when (op) {
            BulkOperationType.MEMBER_BRANCH_ASSIGN -> {
                val branch = rawValue.trim()
                if (branch.isBlank()) return Result.failure(IllegalArgumentException("Target branch ID is required."))
                val rows = targets.map { BulkChangeRow(it.id, it.displayName, "branchId", it.branchId, branch) }
                Result.success(BulkPreviewResult(op, rows, updatedMembers = targets.map { it.copy(branchId = branch) }, requiresConfirmation = true))
            }
            BulkOperationType.MEMBER_ROLE_CHANGE -> {
                val role = rawValue.trim().uppercase()
                if (role !in ALLOWED_ROLES) return Result.failure(IllegalArgumentException("Allowed roles: ${ALLOWED_ROLES.joinToString()}"))
                if (targets.any { it.role.equals("BUSINESS_OWNER", true) || it.role.equals("ORGANIZATION_OWNER", true) }) {
                    return Result.failure(IllegalArgumentException("Owner accounts cannot be bulk-demoted."))
                }
                if (targets.any { it.userId == actorUid && actorUid.isNotBlank() }) {
                    return Result.failure(IllegalArgumentException("You cannot bulk-change your own role."))
                }
                val rows = targets.map { BulkChangeRow(it.id, it.displayName, "role", it.role, role) }
                Result.success(
                    BulkPreviewResult(
                        op, rows, updatedMembers = targets.map { it.copy(role = role) },
                        warning = "Role changes immediately impact RBAC permissions after posting.",
                        requiresConfirmation = true
                    )
                )
            }
            else -> Result.failure(IllegalArgumentException("Operation $op does not apply to Employees."))
        }
    }

    fun previewSaleAnnotation(
        sales: List<Sale>,
        selectedIds: Set<String>,
        auditNote: String
    ): Result<BulkPreviewResult> {
        val clean = auditNote.trim()
        if (clean.length < 3) return Result.failure(IllegalArgumentException("Audit annotation must be at least 3 chars."))
        val targets = sales.filter { it.id in selectedIds }
        if (targets.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one sale."))
        val rows = targets.map { BulkChangeRow(it.id, it.receiptNumber.ifBlank { it.id }, "auditAnnotation", "", clean) }
        return Result.success(
            BulkPreviewResult(
                operationType = BulkOperationType.SALE_ANNOTATE_ONLY,
                rows = rows,
                updatedSales = targets,
                warning = "Accounting Lock: Completed sales are never hard-deleted or overwritten in bulk; only an audit annotation is logged."
            )
        )
    }

    fun encodeDiffJson(rows: List<BulkChangeRow>): String {
        val arr = JSONArray()
        rows.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.entityId)
                    .put("label", r.label)
                    .put("field", r.field)
                    .put("before", r.beforeValue)
                    .put("after", r.afterValue)
            )
        }
        return arr.toString()
    }

    fun encodeRollbackJson(rows: List<BulkChangeRow>): String {
        val arr = JSONArray()
        rows.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.entityId)
                    .put("field", r.field)
                    .put("restoreValue", r.beforeValue)
            )
        }
        return arr.toString()
    }

    fun encodeDiffCsv(rows: List<BulkChangeRow>): String = buildString {
        appendLine("entity_id,label,field,before_value,after_value")
        rows.forEach { r ->
            fun esc(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
            appendLine("${esc(r.entityId)},${esc(r.label)},${esc(r.field)},${esc(r.beforeValue)},${esc(r.afterValue)}")
        }
    }
}
