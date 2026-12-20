package space.altavox.domain.enterprise.v4

import org.json.JSONArray
import org.json.JSONObject
import space.altavox.domain.inventory.ProductImportValidationEngine
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.Supplier
import java.security.MessageDigest

enum class ImportSourceFormat { CSV, JSON, XML }

enum class ImportEntityType(val requiredHeaders: List<String>, val sampleCsv: String) {
    PRODUCT(
        requiredHeaders = listOf("name", "sku", "sellingPrice"),
        sampleCsv = "name,sku,barcode,category,sellingPrice,purchasePrice,stockQty,unit\nA4 Paper Ream,STA-001,6201001,Stationery,15000,11500,20,Ream"
    ),
    CUSTOMER(
        requiredHeaders = listOf("name", "phone"),
        sampleCsv = "name,phone,customerType,creditLimit,openingBalance\nJuma Traders,+255712345678,WHOLESALE,500000,0"
    ),
    SUPPLIER(
        requiredHeaders = listOf("name", "phone"),
        sampleCsv = "name,phone,tin,openingBalance,address\nKariakoo Paper Ltd,+255754112233,123-456-789,250000,Dar es Salaam"
    ),
    OPENING_STOCK(
        requiredHeaders = listOf("sku", "stockQty"),
        sampleCsv = "sku,stockQty,reason\nSTA-001,50,Opening count FY2026"
    ),
    EXPENSE(
        requiredHeaders = listOf("title", "amount"),
        sampleCsv = "title,category,amount,date,paymentMethod\nElectricity LUKU,Utilities,85000,2026-12-01,M_PESA"
    )
}

data class ImportRejectionItem(
    val rowNumber: Int,
    val label: String,
    val reasons: List<String>,
    val idempotencyKey: String = ""
)

data class OpeningStockAdjustment(
    val sku: String,
    val quantity: Long,
    val reason: String,
    val idempotencyKey: String = ""
)

data class DataProfileReport(
    val format: ImportSourceFormat,
    val totalDataRows: Int,
    val columnCount: Int,
    val missingValueCells: Int,
    val duplicateKeyCount: Int,
    val detectedHeaders: List<String>
)

data class ImportReconciliation(
    val sourceRows: Int,
    val acceptedRows: Int,
    val quarantinedRows: Int,
    val sourceTotalUnits: Long = 0L,
    val acceptedTotalMinor: Long = 0L,
    val chunkCount: Int = 1
)

data class ImportPreflightResult(
    val entityType: ImportEntityType,
    val sourceFormat: ImportSourceFormat = ImportSourceFormat.CSV,
    val contentSha256: String,
    val headers: List<String>,
    val columnMap: Map<String, Int>,
    val totalRows: Int,
    val acceptedProducts: List<Product> = emptyList(),
    val acceptedCustomers: List<Customer> = emptyList(),
    val acceptedSuppliers: List<Supplier> = emptyList(),
    val acceptedExpenses: List<Expense> = emptyList(),
    val acceptedOpeningStock: List<OpeningStockAdjustment> = emptyList(),
    val rejections: List<ImportRejectionItem> = emptyList(),
    val profile: DataProfileReport? = null,
    val reconciliation: ImportReconciliation? = null,
    val idempotencyKeys: List<String> = emptyList()
) {
    val acceptedCount: Int
        get() = acceptedProducts.size + acceptedCustomers.size + acceptedSuppliers.size +
            acceptedExpenses.size + acceptedOpeningStock.size
    val rejectedCount: Int get() = rejections.size
}

/**
 * Multi-format ETL Data Import & Migration Studio engine.
 * Supports CSV, JSON array, and flat XML record discovery, profiling, normalization,
 * idempotency keys, chunk counts, error quarantine, reconciliation, and rollback journals.
 */
object DataImportStudioEngine {

    const val DEFAULT_CHUNK_SIZE = 50

    fun detectFormat(fileName: String, content: String): ImportSourceFormat {
        val lower = fileName.trim().lowercase()
        val trimmed = content.trimStart()
        return when {
            lower.endsWith(".json") || trimmed.startsWith("[") || trimmed.startsWith("{") -> ImportSourceFormat.JSON
            lower.endsWith(".xml") || trimmed.startsWith("<") -> ImportSourceFormat.XML
            else -> ImportSourceFormat.CSV
        }
    }

    fun parseCsvRows(csvText: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < csvText.length) {
            val ch = csvText[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < csvText.length && csvText[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    currentRow += cell.toString().trim()
                    cell.setLength(0)
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < csvText.length && csvText[i + 1] == '\n') i++
                    currentRow += cell.toString().trim()
                    cell.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
                    currentRow.clear()
                }
                else -> cell.append(ch)
            }
            i++
        }
        currentRow += cell.toString().trim()
        if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
        return rows
    }

    private fun parseJsonRows(jsonText: String): List<List<String>> {
        val trimmed = jsonText.trim()
        val arr = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            val firstArrayKey = obj.keys().asSequence().firstOrNull { obj.optJSONArray(it) != null }
                ?: return emptyList()
            obj.getJSONArray(firstArrayKey)
        }
        if (arr.length() == 0) return emptyList()
        val headers = linkedSetOf<String>()
        val objects = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            objects += o
            o.keys().forEach { headers += it }
        }
        if (headers.isEmpty()) return emptyList()
        val headerList = headers.toList()
        return buildList {
            add(headerList)
            objects.forEach { o -> add(headerList.map { h -> o.optString(h, "").trim() }) }
        }
    }

    private fun parseFlatXmlRows(xmlText: String): List<List<String>> {
        val recordMatches = Regex("<(row|record|item|product|customer|supplier)[^>]*>(.*?)</\\1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(xmlText).toList()
        if (recordMatches.isEmpty()) return emptyList()
        val tagRegex = Regex("<([a-zA-Z0-9_]+)>([^<]*)</\\1>")
        val headers = linkedSetOf<String>()
        val maps = recordMatches.map { m ->
            val map = linkedMapOf<String, String>()
            tagRegex.findAll(m.groupValues[2]).forEach { t ->
                val k = t.groupValues[1].trim()
                val v = t.groupValues[2].trim()
                headers += k
                map[k] = v
            }
            map
        }
        val headerList = headers.toList()
        if (headerList.isEmpty()) return emptyList()
        return buildList {
            add(headerList)
            maps.forEach { map -> add(headerList.map { map[it].orEmpty() }) }
        }
    }

    fun normalizeTzPhone(raw: String): String {
        val digits = raw.filter(Char::isDigit)
        return when {
            digits.length == 10 && digits.startsWith("0") -> "255${digits.drop(1)}"
            digits.length == 9 && (digits.startsWith("7") || digits.startsWith("6")) -> "255$digits"
            else -> digits
        }
    }

    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun buildColumnMap(headerRow: List<String>): Map<String, Int> =
        headerRow.mapIndexedNotNull { idx, raw ->
            val key = raw.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
            if (key.isEmpty()) null else key to idx
        }.toMap()

    fun preflightCsv(
        entityType: ImportEntityType,
        csvText: String,
        existingProducts: List<Product> = emptyList(),
        existingCustomers: List<Customer> = emptyList(),
        defaultBranchId: String = "",
        fileName: String = "import.csv",
        existingSuppliers: List<Supplier> = emptyList()
    ): Result<ImportPreflightResult> {
        if (csvText.isBlank()) return Result.failure(IllegalArgumentException("Import content is empty."))
        val format = detectFormat(fileName, csvText)
        val allRows = runCatching {
            when (format) {
                ImportSourceFormat.CSV -> parseCsvRows(csvText)
                ImportSourceFormat.JSON -> parseJsonRows(csvText)
                ImportSourceFormat.XML -> parseFlatXmlRows(csvText)
            }
        }.getOrElse { return Result.failure(IllegalArgumentException("Failed to parse $format: ${it.message}")) }

        if (allRows.size < 2) return Result.failure(IllegalArgumentException("$format needs a header row and at least one data row."))
        val headers = allRows.first()
        val map = buildColumnMap(headers)
        val dataRows = allRows.drop(1)
        val hash = sha256Hex(csvText)
        val prefixKey = hash.take(16)
        val chunkCount = ((dataRows.size + DEFAULT_CHUNK_SIZE - 1) / DEFAULT_CHUNK_SIZE).coerceAtLeast(1)

        var missingCells = 0
        dataRows.forEach { row ->
            for (c in headers.indices) {
                if (c >= row.size || row[c].isBlank()) missingCells++
            }
        }

        fun cell(row: List<String>, vararg aliases: String): String {
            for (alias in aliases) {
                val idx = map[alias.lowercase().replace(Regex("[^a-z0-9]"), "")]
                if (idx != null && idx < row.size) return row[idx].trim()
            }
            return ""
        }

        fun rowKey(idx: Int): String = "${prefixKey}_${entityType.name}_r${idx + 2}"

        return when (entityType) {
            ImportEntityType.PRODUCT -> {
                val incoming = dataRows.map { r ->
                    val sellMajor = cell(r, "sellingPrice", "price", "retailPrice").toBigDecimalOrNull()
                    val buyMajor = cell(r, "purchasePrice", "cost", "costPrice").toBigDecimalOrNull()
                    val stock = cell(r, "stockQty", "stock", "qty").toLongOrNull()
                    val taxPct = cell(r, "taxRate", "vatPct").toBigDecimalOrNull()
                    Product(
                        name = cell(r, "name", "productName", "title"),
                        sku = cell(r, "sku", "code"),
                        barcode = cell(r, "barcode", "ean"),
                        category = cell(r, "category", "group").ifBlank { "General" },
                        unit = cell(r, "unit", "uom").ifBlank { "Pcs" },
                        sellingPriceMinor = sellMajor?.movePointRight(2)?.toLong() ?: -1L,
                        purchasePriceMinor = buyMajor?.movePointRight(2)?.toLong() ?: 0L,
                        stockQty = stock ?: 0L,
                        taxRateBps = taxPct?.movePointRight(2)?.toLong() ?: 0L,
                        branchId = defaultBranchId
                    )
                }
                val validated = ProductImportValidationEngine.validate(incoming, existingProducts, defaultBranchId)
                val rejItems = validated.rejected.map { rej ->
                    ImportRejectionItem(
                        rowNumber = rej.rowNumber,
                        label = rej.product.name.ifBlank { rej.product.sku.ifBlank { "Row ${rej.rowNumber}" } },
                        reasons = rej.reasons.map { it.name },
                        idempotencyKey = "${prefixKey}_PRODUCT_r${rej.rowNumber}"
                    )
                }
                val acceptedValue = validated.accepted.sumOf { it.sellingPriceMinor * it.stockQty.coerceAtLeast(0L) }
                val totalUnits = validated.accepted.sumOf { it.stockQty.coerceAtLeast(0L) }
                Result.success(
                    ImportPreflightResult(
                        entityType = entityType,
                        sourceFormat = format,
                        contentSha256 = hash,
                        headers = headers,
                        columnMap = map,
                        totalRows = validated.totalRows,
                        acceptedProducts = validated.accepted,
                        rejections = rejItems,
                        profile = DataProfileReport(format, dataRows.size, headers.size, missingCells, rejItems.count { "DUPLICATE_SKU" in it.reasons }, headers),
                        reconciliation = ImportReconciliation(dataRows.size, validated.accepted.size, rejItems.size, totalUnits, acceptedValue, chunkCount),
                        idempotencyKeys = dataRows.indices.map(::rowKey)
                    )
                )
            }
            ImportEntityType.CUSTOMER -> {
                val knownPhones = existingCustomers.mapNotNull { normalizeTzPhone(it.phone).takeIf(String::isNotBlank) }.toMutableSet()
                val accepted = mutableListOf<Customer>()
                val rejected = mutableListOf<ImportRejectionItem>()
                dataRows.forEachIndexed { idx, r ->
                    val name = cell(r, "name", "customerName", "fullName")
                    val phone = cell(r, "phone", "mobile", "telephone")
                    val digits = normalizeTzPhone(phone)
                    val tier = cell(r, "customerType", "tier").uppercase().ifBlank { "RETAIL" }
                    val creditMinor = cell(r, "creditLimit", "creditLimitMinor").toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
                    val openingMinor = cell(r, "openingBalance", "balance").toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
                    val reasons = mutableListOf<String>()
                    if (name.isBlank()) reasons += "MISSING_NAME"
                    if (digits.length < 7) reasons += "INVALID_PHONE"
                    if (digits.isNotBlank() && digits in knownPhones) reasons += "DUPLICATE_PHONE"
                    if (creditMinor < 0L || openingMinor < 0L) reasons += "NEGATIVE_AMOUNT"
                    if (reasons.isEmpty()) {
                        knownPhones += digits
                        accepted += Customer(
                            name = name,
                            phone = phone,
                            normalizedPhone = digits,
                            customerType = tier,
                            creditLimitMinor = creditMinor,
                            openingBalanceMinor = openingMinor,
                            outstandingBalanceMinor = openingMinor
                        )
                    } else {
                        rejected += ImportRejectionItem(idx + 2, name.ifBlank { phone.ifBlank { "Row ${idx + 2}" } }, reasons, rowKey(idx))
                    }
                }
                val acceptedAr = accepted.sumOf { it.openingBalanceMinor }
                Result.success(
                    ImportPreflightResult(
                        entityType, format, hash, headers, map, dataRows.size,
                        acceptedCustomers = accepted,
                        rejections = rejected,
                        profile = DataProfileReport(format, dataRows.size, headers.size, missingCells, rejected.count { "DUPLICATE_PHONE" in it.reasons }, headers),
                        reconciliation = ImportReconciliation(dataRows.size, accepted.size, rejected.size, 0L, acceptedAr, chunkCount),
                        idempotencyKeys = dataRows.indices.map(::rowKey)
                    )
                )
            }
            ImportEntityType.SUPPLIER -> {
                val knownPhones = existingSuppliers.mapNotNull { normalizeTzPhone(it.phone).takeIf(String::isNotBlank) }.toMutableSet()
                val accepted = mutableListOf<Supplier>()
                val rejected = mutableListOf<ImportRejectionItem>()
                dataRows.forEachIndexed { idx, r ->
                    val name = cell(r, "name", "supplierName", "vendor")
                    val phone = cell(r, "phone", "mobile")
                    val digits = normalizeTzPhone(phone)
                    val tin = cell(r, "tin", "gstin", "gstinOrTin")
                    val openingMinor = cell(r, "openingBalance", "balance").toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
                    val address = cell(r, "address", "location")
                    val reasons = mutableListOf<String>()
                    if (name.isBlank()) reasons += "MISSING_NAME"
                    if (digits.length < 7) reasons += "INVALID_PHONE"
                    if (digits.isNotBlank() && digits in knownPhones) reasons += "DUPLICATE_PHONE"
                    if (openingMinor < 0L) reasons += "NEGATIVE_AMOUNT"
                    if (reasons.isEmpty()) {
                        knownPhones += digits
                        accepted += Supplier(
                            name = name, phone = phone, gstinOrTin = tin, address = address,
                            openingBalanceMinor = openingMinor, outstandingBalanceMinor = openingMinor
                        )
                    } else {
                        rejected += ImportRejectionItem(idx + 2, name.ifBlank { "Row ${idx + 2}" }, reasons, rowKey(idx))
                    }
                }
                Result.success(
                    ImportPreflightResult(
                        entityType, format, hash, headers, map, dataRows.size,
                        acceptedSuppliers = accepted,
                        rejections = rejected,
                        profile = DataProfileReport(format, dataRows.size, headers.size, missingCells, rejected.count { "DUPLICATE_PHONE" in it.reasons }, headers),
                        reconciliation = ImportReconciliation(dataRows.size, accepted.size, rejected.size, 0L, accepted.sumOf { it.openingBalanceMinor }, chunkCount),
                        idempotencyKeys = dataRows.indices.map(::rowKey)
                    )
                )
            }
            ImportEntityType.OPENING_STOCK -> {
                val knownSkus = existingProducts.map { it.sku.trim().lowercase() }.toSet()
                val seenSkus = mutableSetOf<String>()
                val accepted = mutableListOf<OpeningStockAdjustment>()
                val rejected = mutableListOf<ImportRejectionItem>()
                dataRows.forEachIndexed { idx, r ->
                    val sku = cell(r, "sku", "code")
                    val qty = cell(r, "stockQty", "qty", "quantity").toLongOrNull()
                    val reason = cell(r, "reason", "note").ifBlank { "Opening stock migration" }
                    val reasons = mutableListOf<String>()
                    if (sku.isBlank()) reasons += "MISSING_SKU"
                    else {
                        if (sku.lowercase() !in knownSkus) reasons += "SKU_NOT_FOUND"
                        if (!seenSkus.add(sku.lowercase())) reasons += "DUPLICATE_SKU_IN_FILE"
                    }
                    if (qty == null || qty < 0L) reasons += "INVALID_QUANTITY"
                    if (reasons.isEmpty()) {
                        accepted += OpeningStockAdjustment(sku, qty!!, reason, rowKey(idx))
                    } else {
                        rejected += ImportRejectionItem(idx + 2, sku.ifBlank { "Row ${idx + 2}" }, reasons, rowKey(idx))
                    }
                }
                Result.success(
                    ImportPreflightResult(
                        entityType, format, hash, headers, map, dataRows.size,
                        acceptedOpeningStock = accepted,
                        rejections = rejected,
                        profile = DataProfileReport(format, dataRows.size, headers.size, missingCells, rejected.count { "DUPLICATE_SKU_IN_FILE" in it.reasons }, headers),
                        reconciliation = ImportReconciliation(dataRows.size, accepted.size, rejected.size, accepted.sumOf { it.quantity }, 0L, chunkCount),
                        idempotencyKeys = dataRows.indices.map(::rowKey)
                    )
                )
            }
            ImportEntityType.EXPENSE -> {
                val accepted = mutableListOf<Expense>()
                val rejected = mutableListOf<ImportRejectionItem>()
                dataRows.forEachIndexed { idx, r ->
                    val title = cell(r, "title", "description", "name")
                    val category = cell(r, "category", "type").ifBlank { "Operations" }
                    val amountMinor = cell(r, "amount", "amountMinor", "total").toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: -1L
                    val dateIso = cell(r, "date", "expenseDateIso")
                    val method = cell(r, "paymentMethod", "method").uppercase().ifBlank { "CASH" }
                    val reasons = mutableListOf<String>()
                    if (title.isBlank()) reasons += "MISSING_TITLE"
                    if (amountMinor <= 0L) reasons += "INVALID_AMOUNT"
                    if (dateIso.isNotBlank() && !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateIso)) reasons += "INVALID_DATE_ISO"
                    if (reasons.isEmpty()) {
                        accepted += Expense(
                            title = title, category = category, amountMinor = amountMinor,
                            expenseDateIso = dateIso, paymentMethod = method, branchId = defaultBranchId
                        )
                    } else {
                        rejected += ImportRejectionItem(idx + 2, title.ifBlank { "Row ${idx + 2}" }, reasons, rowKey(idx))
                    }
                }
                Result.success(
                    ImportPreflightResult(
                        entityType, format, hash, headers, map, dataRows.size,
                        acceptedExpenses = accepted,
                        rejections = rejected,
                        profile = DataProfileReport(format, dataRows.size, headers.size, missingCells, 0, headers),
                        reconciliation = ImportReconciliation(dataRows.size, accepted.size, rejected.size, 0L, accepted.sumOf { it.amountMinor }, chunkCount),
                        idempotencyKeys = dataRows.indices.map(::rowKey)
                    )
                )
            }
        }
    }

    fun encodeRejectionsJson(items: List<ImportRejectionItem>): String {
        val arr = JSONArray()
        items.take(50).forEach { item ->
            arr.put(
                JSONObject()
                    .put("row", item.rowNumber)
                    .put("label", item.label)
                    .put("idempotencyKey", item.idempotencyKey)
                    .put("reasons", JSONArray(item.reasons))
            )
        }
        return arr.toString()
    }

    fun encodeReconciliationJson(rec: ImportReconciliation?): String {
        if (rec == null) return "{}"
        return JSONObject()
            .put("sourceRows", rec.sourceRows)
            .put("acceptedRows", rec.acceptedRows)
            .put("quarantinedRows", rec.quarantinedRows)
            .put("sourceTotalUnits", rec.sourceTotalUnits)
            .put("acceptedTotalMinor", rec.acceptedTotalMinor)
            .put("chunkCount", rec.chunkCount)
            .toString()
    }

    fun encodeRollbackJournalJson(preflight: ImportPreflightResult): String {
        return JSONObject()
            .put("entityType", preflight.entityType.name)
            .put("contentSha256", preflight.contentSha256)
            .put("idempotencyCount", preflight.idempotencyKeys.size)
            .put("sampleKeys", JSONArray(preflight.idempotencyKeys.take(20)))
            .toString()
    }
}
