package space.altavox.domain.analyst

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object CsvAndGcsLoader {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val missingSentinels = setOf("", "na", "n/a", "null", "none", "nan", "-", "--")

    private val dateFormats = listOf(
        "yyyy-MM-dd",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss",
        "dd/MM/yyyy",
        "MM/dd/yyyy",
        "yyyy/MM/dd",
        "dd-MM-yyyy",
        "MM-dd-yyyy",
        "yyyy-MM",
        "MMM yyyy",
        "MMMM yyyy"
    )

    fun isMissingValue(raw: String?): Boolean {
        if (raw == null) return true
        return raw.trim().lowercase(Locale.ROOT) in missingSentinels
    }

    fun parseCleanNumber(raw: String?): Double? {
        if (isMissingValue(raw)) return null
        var s = raw!!.trim()
        var isNeg = false
        if (s.startsWith("(") && s.endsWith(")") && s.length >= 3) {
            isNeg = true
            s = s.substring(1, s.length - 1).trim()
        }
        s = s.replace(Regex("[TZSKEUGXRWFtzskewgf$€£₹¥\\s_%]"), "")
        if (s.isEmpty() || s == "-" || s == "." || s == ",") return null

        // Handle European vs US thousands/decimal separators cleanly
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        s = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastComma > lastDot) {
                    // e.g. 1.234,56 -> remove '.', replace ',' with '.'
                    s.replace(".", "").replace(',', '.')
                } else {
                    // e.g. 1,234.56 -> remove ','
                    s.replace(",", "")
                }
            }
            lastComma >= 0 -> {
                val digitsAfter = s.length - lastComma - 1
                if (digitsAfter == 3 && s.count { it == ',' } >= 1) {
                    s.replace(",", "")
                } else {
                    s.replace(',', '.')
                }
            }
            else -> s
        }
        val parsed = runCatching { BigDecimal(s).toDouble() }.getOrNull() ?: return null
        if (!parsed.isFinite()) return null
        return if (isNeg) -kotlin.math.abs(parsed) else parsed
    }

    fun parseCleanDateEpochMillis(raw: String?): Long? {
        if (isMissingValue(raw)) return null
        val trimmed = raw!!.trim()
        if (trimmed.length < 6 || trimmed.all { it.isDigit() }) {
            // Pure 4-digit year alone isn't treated as full date epoch unless 8-digit YYYYMMDD
            if (trimmed.length == 8 && trimmed.all { it.isDigit() }) {
                return runCatching {
                    SimpleDateFormat("yyyyMMdd", Locale.US).apply {
                        isLenient = false
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.parse(trimmed)?.time
                }.getOrNull()
            }
            return null
        }
        for (pattern in dateFormats) {
            val res = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(trimmed)?.time
            }.getOrNull()
            if (res != null) return res
        }
        return null
    }

    fun buildYearMonthEpoch(yearRaw: String?, monthRaw: String?): Long? {
        val y = parseCleanNumber(yearRaw)?.toInt() ?: return null
        if (y !in 1900..2100) return null
        val mStr = monthRaw?.trim().orEmpty()
        val m = parseCleanNumber(mStr)?.toInt() ?: when (mStr.take(3).lowercase(Locale.US)) {
            "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "may" -> 5; "jun" -> 6
            "jul" -> 7; "aug" -> 8; "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
            else -> 1
        }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.set(y, (m - 1).coerceIn(0, 11), 1, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun detectDelimiter(sample: String): Char {
        val firstLine = sample.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        val candidates = listOf(',', ';', '\t', '|')
        var bestChar = ','
        var bestCount = -1
        for (c in candidates) {
            var inQuotes = false
            var count = 0
            for (ch in firstLine) {
                when (ch) {
                    '"' -> inQuotes = !inQuotes
                    c -> if (!inQuotes) count++
                }
            }
            if (count > bestCount) {
                bestCount = count
                bestChar = c
            }
        }
        return bestChar
    }

    fun parseCsvText(
        csvContent: String,
        tableName: String,
        sourceType: String
    ): AnalystTable {
        val cleanText = csvContent.removePrefix("\uFEFF")
        val delimiter = detectDelimiter(cleanText)
        val parsedRows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < cleanText.length) {
            val ch = cleanText[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < cleanText.length && cleanText[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    currentRow.add(cell.toString().trim())
                    cell.setLength(0)
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < cleanText.length && cleanText[i + 1] == '\n') i++
                    currentRow.add(cell.toString().trim())
                    cell.setLength(0)
                    if (currentRow.any { it.isNotEmpty() }) {
                        parsedRows.add(currentRow.toList())
                    }
                    currentRow.clear()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) {
                parsedRows.add(currentRow.toList())
            }
        }

        require(parsedRows.isNotEmpty()) { "CSV '$tableName' contains no readable rows." }
        val rawHeaders = parsedRows.first()
        val seenNames = mutableMapOf<String, Int>()
        val headers = rawHeaders.mapIndexed { idx, h ->
            val base = h.ifBlank { "column_${idx + 1}" }
            val seen = seenNames.getOrDefault(base, 0)
            seenNames[base] = seen + 1
            if (seen == 0) base else "${base}_${seen + 1}"
        }
        val dataRows = parsedRows.drop(1).map { row ->
            if (row.size == headers.size) row
            else if (row.size > headers.size) row.take(headers.size)
            else row + List(headers.size - row.size) { "" }
        }
        return AnalystTable(
            name = tableName,
            sourceType = sourceType,
            headers = headers,
            rows = dataRows
        )
    }

    /**
     * Mirrors download_gcs.py candidate URL resolution for anonymous public GCS objects.
     */
    fun buildGcsCandidateUrls(uriString: String): Pair<String, List<String>> {
        val trimmed = uriString.trim()
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            val fileName = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { "remote_dataset.csv" }
            return fileName to listOf(trimmed)
        }
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            val host = runCatching { java.net.URI(trimmed).host?.lowercase(Locale.ROOT) }.getOrNull()
            require(host in setOf("localhost", "127.0.0.1", "10.0.2.2")) {
                "Remote CSV URLs must use HTTPS for transport security (cleartext HTTP is restricted to localhost)."
            }
            val fileName = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { "remote_dataset.csv" }
            return fileName to listOf(trimmed)
        }
        require(trimmed.startsWith("gs://", ignoreCase = true)) {
            "Expected gs://bucket/object.csv or https:// URL"
        }
        val withoutScheme = trimmed.removePrefix("gs://").removePrefix("GS://")
        val slash = withoutScheme.indexOf('/')
        require(slash > 0 && slash < withoutScheme.length - 1) {
            "GCS URI must include both bucket and object path (gs://bucket/file.csv)"
        }
        val bucket = withoutScheme.substring(0, slash)
        val objPath = withoutScheme.substring(slash + 1).trimStart('/')
        val encodedObj = URLEncoder.encode(objPath, StandardCharsets.UTF_8.name()).replace("+", "%20")
        val encodedPathSegments = objPath.split('/').joinToString("/") { seg ->
            URLEncoder.encode(seg, StandardCharsets.UTF_8.name()).replace("+", "%20")
        }
        val fileName = objPath.substringAfterLast('/').ifBlank { "gcs_dataset.csv" }
        val candidates = listOf(
            "https://storage.googleapis.com/storage/v1/b/$bucket/o/$encodedObj?alt=media",
            "https://storage.googleapis.com/$bucket/$encodedPathSegments"
        )
        return fileName to candidates
    }

    suspend fun loadCsvFromSafUri(
        context: Context,
        uri: Uri,
        fallbackName: String = "uploaded_dataset.csv"
    ): Result<AnalystTable> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = querySafFileName(context, uri) ?: fallbackName
            val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(StandardCharsets.UTF_8).readText()
            } ?: throw IllegalStateException("Unable to open selected CSV file.")
            val tableName = displayName.substringBeforeLast('.').ifBlank { "dataset" }
            val table = parseCsvText(rawText, tableName, "LOCAL_CSV")
            persistLocalCopy(context, displayName, rawText)
            table
        }
    }

    suspend fun downloadRemoteCsv(
        context: Context,
        uriInput: String
    ): Result<AnalystTable> = withContext(Dispatchers.IO) {
        runCatching {
            val (fileName, candidates) = buildGcsCandidateUrls(uriInput)
            val isGcs = uriInput.trim().startsWith("gs://", ignoreCase = true)
            var lastError: Throwable? = null
            var downloadedText: String? = null
            for (url in candidates) {
                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("Accept", "text/csv, text/plain, */*")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("HTTP ${resp.code} from $url")
                        }
                        val body = resp.body?.string()
                            ?: throw IllegalStateException("Empty response body from $url")
                        if (body.isBlank()) throw IllegalStateException("Downloaded file is empty")
                        downloadedText = body
                    }
                    if (downloadedText != null) break
                } catch (e: Exception) {
                    lastError = e
                }
            }
            val content = downloadedText
                ?: throw IllegalStateException(lastError?.message ?: "Failed to download dataset from $uriInput")
            persistLocalCopy(context, fileName, content)
            parseCsvText(
                csvContent = content,
                tableName = fileName.substringBeforeLast('.').ifBlank { "remote_dataset" },
                sourceType = if (isGcs) "GCS_CSV" else "HTTPS_CSV"
            )
        }
    }

    private fun persistLocalCopy(context: Context, fileName: String, content: String) {
        val dir = File(context.filesDir, "analyst_datasets").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val partFile = File(dir, "$safeName.part")
        val targetFile = File(dir, safeName)
        FileOutputStream(partFile).use { fos ->
            fos.write(content.toByteArray(StandardCharsets.UTF_8))
            fos.flush()
        }
        if (targetFile.exists()) targetFile.delete()
        partFile.renameTo(targetFile)
    }

    private fun querySafFileName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    /**
     * Converts live persisted Universal POS workspace records into relational CSV-compatible
     * AnalystTables so users can query their own business data using the AI Data Analyst.
     */
    fun buildLivePosTables(
        sales: List<space.altavox.domain.model.Sale>,
        products: List<space.altavox.domain.model.Product>,
        purchases: List<space.altavox.domain.model.PurchaseOrder>,
        expenses: List<space.altavox.domain.model.Expense>,
        customers: List<space.altavox.domain.model.Customer>,
        suppliers: List<space.altavox.domain.model.Supplier>,
        bankAccounts: List<space.altavox.domain.model.BankAccount>
    ): List<AnalystTable> {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = mutableListOf<AnalystTable>()

        if (sales.isNotEmpty()) {
            out += AnalystTable(
                name = "pos_sales",
                sourceType = "POS_LIVE",
                headers = listOf(
                    "receipt_number", "date", "customer_id", "customer_name", "cashier",
                    "status", "subtotal", "discount", "tax", "total", "paid", "due",
                    "cogs", "gross_profit", "payment_method"
                ),
                rows = sales.map { s ->
                    val d = dateFmt.format(s.createdAt?.toDate() ?: Date())
                    val gross = (s.totalMinor - s.refundedMinor - s.costOfGoodsMinor)
                    listOf(
                        s.receiptNumber,
                        d,
                        s.customerId.ifBlank { "walk_in" },
                        s.customerName.ifBlank { "Walk-in" },
                        s.cashierName,
                        s.status,
                        minorToDecimalString(s.subtotalMinor),
                        minorToDecimalString(s.discountMinor),
                        minorToDecimalString(s.taxMinor),
                        minorToDecimalString(s.totalMinor),
                        minorToDecimalString(s.paidMinor),
                        minorToDecimalString(s.dueAmountMinor),
                        minorToDecimalString(s.costOfGoodsMinor),
                        minorToDecimalString(gross),
                        s.paymentSummary.ifBlank { "CASH" }
                    )
                }
            )
        }

        if (products.isNotEmpty()) {
            out += AnalystTable(
                name = "pos_products",
                sourceType = "POS_LIVE",
                headers = listOf(
                    "sku", "name", "category", "item_type", "unit",
                    "purchase_price", "selling_price", "wholesale_price",
                    "stock_qty", "min_stock", "stock_cost_value", "stock_retail_value"
                ),
                rows = products.map { p ->
                    listOf(
                        p.sku.ifBlank { p.id },
                        p.name,
                        p.category.ifBlank { "General" },
                        p.itemType,
                        p.unit,
                        minorToDecimalString(p.purchasePriceMinor),
                        minorToDecimalString(p.sellingPriceMinor),
                        minorToDecimalString(p.wholesalePriceMinor),
                        p.stockQty.toString(),
                        p.minStockLevel.toString(),
                        minorToDecimalString(p.purchasePriceMinor * p.stockQty.coerceAtLeast(0L)),
                        minorToDecimalString(p.sellingPriceMinor * p.stockQty.coerceAtLeast(0L))
                    )
                }
            )
        }

        if (purchases.isNotEmpty()) {
            out += AnalystTable(
                name = "pos_purchases",
                sourceType = "POS_LIVE",
                headers = listOf("po_number", "date", "supplier_id", "supplier_name", "status", "total_cost", "paid", "balance"),
                rows = purchases.map { po ->
                    val d = dateFmt.format(po.createdAt?.toDate() ?: Date())
                    listOf(
                        po.poNumber,
                        d,
                        po.supplierId,
                        po.supplierName,
                        po.status,
                        minorToDecimalString(po.totalCostMinor),
                        minorToDecimalString(po.paidAmountMinor),
                        minorToDecimalString(po.balanceMinor)
                    )
                }
            )
        }

        if (expenses.isNotEmpty()) {
            out += AnalystTable(
                name = "pos_expenses",
                sourceType = "POS_LIVE",
                headers = listOf("title", "category", "date", "payment_method", "amount"),
                rows = expenses.map { e ->
                    val d = dateFmt.format(e.createdAt?.toDate() ?: Date())
                    listOf(
                        e.title,
                        e.category,
                        d,
                        e.paymentMethod,
                        minorToDecimalString(e.amountMinor)
                    )
                }
            )
        }

        if (customers.isNotEmpty() || suppliers.isNotEmpty()) {
            val partyRows = customers.map { c ->
                listOf(
                    "CUSTOMER", c.id, c.name, c.category,
                    minorToDecimalString(c.creditLimitMinor),
                    minorToDecimalString(c.outstandingBalanceMinor),
                    minorToDecimalString(c.totalSpentMinor)
                )
            } + suppliers.map { s ->
                listOf(
                    "SUPPLIER", s.id, s.name, "Supplier",
                    "0.00",
                    minorToDecimalString(s.outstandingBalanceMinor),
                    minorToDecimalString(s.totalPurchasedMinor)
                )
            }
            out += AnalystTable(
                name = "pos_parties",
                sourceType = "POS_LIVE",
                headers = listOf("party_type", "party_id", "name", "segment", "credit_limit", "outstanding_balance", "total_volume"),
                rows = partyRows
            )
        }

        if (bankAccounts.isNotEmpty()) {
            out += AnalystTable(
                name = "pos_bank_accounts",
                sourceType = "POS_LIVE",
                headers = listOf("account_name", "bank_name", "status", "current_balance"),
                rows = bankAccounts.map { b ->
                    listOf(
                        b.accountName,
                        b.bankName,
                        if (b.isDefault) "DEFAULT" else "ACTIVE",
                        minorToDecimalString(b.balanceMinor)
                    )
                }
            )
        }

        return out
    }

    private fun minorToDecimalString(minor: Long): String =
        String.format(Locale.US, "%.2f", minor / 100.0)

    fun writeReportBundleZip(
        outputStream: OutputStream,
        report: AnalyticalReport,
        profile: DatasetProfile?,
        businessName: String
    ) {
        ZipOutputStream(outputStream).use { zip ->
            zip.putNextEntry(ZipEntry("report.json"))
            zip.write(report.toReportJson().toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            if (profile != null) {
                zip.putNextEntry(ZipEntry("profile.json"))
                zip.write(profile.toProfileJson().toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }

            report.tables.forEachIndexed { idx, tbl ->
                val slug = tbl.title.lowercase(Locale.ROOT)
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifBlank { "table_${idx + 1}" }
                zip.putNextEntry(ZipEntry("analysis/$slug.csv"))
                val csvBytes = buildCsvForAnalysisTable(tbl).toByteArray(StandardCharsets.UTF_8)
                zip.write(csvBytes)
                zip.closeEntry()
            }

            report.charts.forEachIndexed { idx, ch ->
                val pngBytes = renderChartPngBytesOrNull(ch)
                if (pngBytes != null && pngBytes.isNotEmpty()) {
                    val chartSlug = ch.id.lowercase(Locale.ROOT)
                        .replace(Regex("[^a-z0-9_]+"), "_")
                        .ifBlank { "chart_${idx + 1}" }
                    zip.putNextEntry(ZipEntry("charts/$chartSlug.png"))
                    zip.write(pngBytes)
                    zip.closeEntry()
                }
            }

            zip.putNextEntry(ZipEntry("report.html"))
            zip.write(buildHtmlReportDocument(report, profile, businessName).toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
    }

    fun buildSafeCsvFileName(rawTitle: String, fallback: String = "analyzed_table"): String {
        val withoutExt = rawTitle.trim().replace(Regex("\\.csv$", RegexOption.IGNORE_CASE), "")
        val slug = withoutExt.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { fallback }
        return "$slug.csv"
    }

    fun buildCsvForAnalysisTable(tbl: AnalysisTableSpec): String =
        buildCsvText(tbl.headers, tbl.rows)

    fun buildCsvForAnalystTable(tbl: AnalystTable): String =
        buildCsvText(tbl.headers, tbl.rows)

    fun sanitizeCsvCell(raw: String): String {
        val trimmedLeading = raw.trimStart()
        val firstNonBlank = trimmedLeading.firstOrNull()
        val isPlainNegativeNumber = trimmedLeading.matches(Regex("^-[0-9]+(\\.[0-9]+)?$"))
        val startsWithControlTrigger = raw.firstOrNull()?.let { it == '\t' || it == '\r' } == true
        val startsWithFormula = startsWithControlTrigger ||
            (firstNonBlank != null &&
                (firstNonBlank in setOf('=', '+', '@') || (firstNonBlank == '-' && !isPlainNegativeNumber)))
        val safe = if (startsWithFormula) "'$raw" else raw
        return if (safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r')) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else {
            safe
        }
    }

    private fun buildCsvText(headers: List<String>, rows: List<List<String>>): String {
        return buildString {
            if (headers.isNotEmpty()) {
                appendLine(headers.joinToString(",", transform = ::sanitizeCsvCell))
            }
            rows.forEach { r ->
                appendLine(r.joinToString(",", transform = ::sanitizeCsvCell))
            }
        }
    }

    private fun renderChartPngBytesOrNull(chart: AnalysisChartSpec): ByteArray? = runCatching {
        val width = 900
        val height = 520
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)

        val palette = intArrayOf(
            0xFF4F46E5.toInt(), 0xFF06B6D4.toInt(), 0xFF10B981.toInt(), 0xFFF59E0B.toInt(), 0xFFEF4444.toInt(),
            0xFF8B5CF6.toInt(), 0xFFEC4899.toInt(), 0xFF14B8A6.toInt(), 0xFFF97316.toInt(), 0xFF3B82F6.toInt()
        )
        val titlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 26f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF334155.toInt()
            textSize = 18f
        }
        val axisPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            strokeWidth = 2f
        }
        val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
        }

        canvas.drawText(chart.title.take(64), 48f, 48f, titlePaint)
        val left = 110f
        val top = 84f
        val right = width - 48f
        val bottom = height - 80f
        val plotW = (right - left).coerceAtLeast(100f)
        val plotH = (bottom - top).coerceAtLeast(100f)

        when (chart.type.lowercase(Locale.US)) {
            "barh" -> {
                val pairs = chart.labels.zip(chart.values).take(10)
                val maxV = pairs.maxOfOrNull { kotlin.math.abs(it.second) }?.takeIf { it > 0.0 } ?: 1.0
                val rowH = plotH / pairs.size.coerceAtLeast(1)
                pairs.forEachIndexed { idx, (lbl, v) ->
                    val yCenter = top + idx * rowH + rowH * 0.5f
                    canvas.drawText(lbl.take(14), 24f, yCenter + 6f, labelPaint)
                    fillPaint.color = palette[idx % palette.size]
                    val barLen = ((kotlin.math.abs(v) / maxV).toFloat() * (plotW - 110f)).coerceAtLeast(6f)
                    canvas.drawRect(left + 60f, yCenter - rowH * 0.3f, left + 60f + barLen, yCenter + rowH * 0.3f, fillPaint)
                }
            }
            "pie" -> {
                val pairs = chart.labels.zip(chart.values).take(8)
                val total = pairs.sumOf { kotlin.math.abs(it.second) }.takeIf { it > 0.0 } ?: 1.0
                val rect = android.graphics.RectF(100f, 100f, 420f, 420f)
                var startAngle = -90f
                pairs.forEachIndexed { idx, (lbl, v) ->
                    val sweep = ((kotlin.math.abs(v) / total) * 360.0).toFloat().coerceAtLeast(2f)
                    fillPaint.color = palette[idx % palette.size]
                    canvas.drawArc(rect, startAngle, sweep, true, fillPaint)
                    startAngle += sweep
                    canvas.drawRect(470f, 110f + idx * 36f, 490f, 130f + idx * 36f, fillPaint)
                    canvas.drawText(lbl.take(26), 500f, 127f + idx * 36f, labelPaint)
                }
            }
            "line" -> {
                canvas.drawLine(left, top, left, bottom, axisPaint)
                canvas.drawLine(left, bottom, right, bottom, axisPaint)
                val all = chart.values + chart.secondaryValues
                val minV = all.minOrNull() ?: 0.0
                val maxV = all.maxOrNull()?.takeIf { it > minV } ?: (minV + 1.0)
                val n = chart.values.size.coerceAtLeast(2)
                val linePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette[0]
                    strokeWidth = 4f
                    style = android.graphics.Paint.Style.STROKE
                }
                val path = android.graphics.Path()
                fillPaint.color = palette[0]
                chart.values.forEachIndexed { i, v ->
                    val px = left + plotW * i / (n - 1).coerceAtLeast(1)
                    val py = bottom - (((v - minV) / (maxV - minV)).toFloat() * plotH)
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    canvas.drawCircle(px, py, 5f, fillPaint)
                }
                canvas.drawPath(path, linePaint)
            }
            "scatter" -> {
                canvas.drawLine(left, top, left, bottom, axisPaint)
                canvas.drawLine(left, bottom, right, bottom, axisPaint)
                val xs = chart.secondaryValues
                val ys = chart.values
                val minX = xs.minOrNull() ?: 0.0
                val maxX = xs.maxOrNull()?.takeIf { it > minX } ?: (minX + 1.0)
                val minY = ys.minOrNull() ?: 0.0
                val maxY = ys.maxOrNull()?.takeIf { it > minY } ?: (minY + 1.0)
                fillPaint.color = palette[5]
                xs.zip(ys).forEach { (xv, yv) ->
                    val px = left + (((xv - minX) / (maxX - minX)).toFloat() * plotW)
                    val py = bottom - (((yv - minY) / (maxY - minY)).toFloat() * plotH)
                    canvas.drawCircle(px, py, 6f, fillPaint)
                }
            }
            "heatmap" -> {
                val rows = chart.heatmapMatrix.size.coerceAtLeast(1)
                val cols = chart.heatmapMatrix.firstOrNull()?.size?.coerceAtLeast(1) ?: 1
                val cellW = (plotW - 60f) / cols
                val cellH = plotH / rows
                chart.heatmapMatrix.forEachIndexed { rIdx, row ->
                    canvas.drawText(chart.heatmapRowLabels.getOrElse(rIdx) { "" }.take(10), 24f, top + rIdx * cellH + cellH * 0.6f, labelPaint)
                    row.forEachIndexed { cIdx, v ->
                        fillPaint.color = when {
                            v >= 0.5 -> 0xFF86EFAC.toInt()
                            v <= -0.5 -> 0xFFFCA5A5.toInt()
                            else -> 0xFFCBD5E1.toInt()
                        }
                        val x0 = left + 40f + cIdx * cellW
                        val y0 = top + rIdx * cellH
                        canvas.drawRect(x0 + 2f, y0 + 2f, x0 + cellW - 2f, y0 + cellH - 2f, fillPaint)
                        canvas.drawText(String.format(Locale.US, "%.2f", v), x0 + 12f, y0 + cellH * 0.6f, labelPaint)
                    }
                }
            }
            else -> {
                canvas.drawLine(left, top, left, bottom, axisPaint)
                canvas.drawLine(left, bottom, right, bottom, axisPaint)
                val pairs = chart.labels.zip(chart.values).take(10)
                val maxV = pairs.maxOfOrNull { kotlin.math.abs(it.second) }?.takeIf { it > 0.0 } ?: 1.0
                val colW = plotW / pairs.size.coerceAtLeast(1)
                pairs.forEachIndexed { idx, (lbl, v) ->
                    fillPaint.color = palette[idx % palette.size]
                    val x0 = left + idx * colW + colW * 0.18f
                    val x1 = left + (idx + 1) * colW - colW * 0.18f
                    val barH = ((kotlin.math.abs(v) / maxV).toFloat() * plotH).coerceAtLeast(4f)
                    canvas.drawRect(x0, bottom - barH, x1, bottom, fillPaint)
                    canvas.drawText(lbl.take(8), x0, bottom + 24f, labelPaint)
                }
            }
        }

        val baos = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 92, baos)
        bitmap.recycle()
        baos.toByteArray()
    }.getOrNull()

    fun buildHtmlReportDocument(
        report: AnalyticalReport,
        profile: DatasetProfile?,
        businessName: String
    ): String {
        val esc = { s: String ->
            s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
        }
        return buildString {
            appendLine("<!DOCTYPE html><html lang='en'><head><meta charset='utf-8'>")
            appendLine("<meta name='viewport' content='width=device-width,initial-scale=1'>")
            appendLine("<title>${esc(report.title)}</title>")
            appendLine("<style>body{font-family:-apple-system,Segoe UI,Roboto,sans-serif;max-width:960px;margin:24px auto;padding:0 16px;color:#0f172a;background:#f8fafc;line-height:1.55}")
            appendLine(".card{background:#fff;border:1px solid #e2e8f0;border-radius:12px;padding:18px;margin-bottom:16px}")
            appendLine("h1{margin:0 0 6px;color:#0f172a}h2{margin:0 0 10px;font-size:1.1rem;color:#1d4ed8}")
            appendLine(".meta{color:#475569;font-size:.88rem;margin-bottom:12px}")
            appendLine("table{width:100%;border-collapse:collapse;font-size:.86rem}th,td{border:1px solid #e2e8f0;padding:7px 9px;text-align:left}th{background:#eff6ff}")
            appendLine(".bar-row{display:flex;align-items:center;gap:8px;margin:5px 0}.bar-track{flex:1;height:14px;background:#e2e8f0;border-radius:7px;overflow:hidden}.bar-fill{height:100%;background:#2563eb}</style></head><body>")
            appendLine("<div class='card'><div class='meta'>${esc(businessName)} • Dataset: ${esc(report.datasetName)} • ${esc(report.generatedAt)}</div>")
            appendLine("<h1>${esc(report.title)}</h1>")
            appendLine("<p><strong>Question:</strong> ${esc(report.question)}</p>")
            appendLine("<p>${esc(report.executiveSummary)}</p></div>")

            if (report.insights.isNotEmpty()) {
                appendLine("<div class='card'><h2>Key Insights</h2><ul>")
                report.insights.forEach { ins ->
                    appendLine("<li><strong>${esc(ins.title)}</strong> (${esc(ins.metricBadge)}): ${esc(ins.detail)}</li>")
                }
                appendLine("</ul></div>")
            }

            report.charts.forEach { ch ->
                val maxVal = ch.values.maxOfOrNull { kotlin.math.abs(it) }?.takeIf { it > 0.0 } ?: 1.0
                appendLine("<div class='card'><h2>${esc(ch.title)} (${esc(ch.type.uppercase(Locale.US))})</h2>")
                ch.labels.zip(ch.values).take(15).forEach { (lbl, v) ->
                    val pct = ((kotlin.math.abs(v) / maxVal) * 100.0).coerceIn(2.0, 100.0)
                    appendLine("<div class='bar-row'><span style='min-width:140px;font-size:.84rem'>${esc(lbl)}</span><div class='bar-track'><div class='bar-fill' style='width:${String.format(Locale.US, "%.1f", pct)}%'></div></div><span style='min-width:80px;text-align:right;font-size:.84rem'>${String.format(Locale.US, "%,.2f", v)}</span></div>")
                }
                appendLine("</div>")
            }

            report.tables.forEach { tbl ->
                appendLine("<div class='card'><h2>${esc(tbl.title)}</h2><table><thead><tr>")
                tbl.headers.forEach { h -> append("<th>${esc(h)}</th>") }
                appendLine("</tr></thead><tbody>")
                tbl.rows.take(20).forEach { r ->
                    append("<tr>")
                    r.forEach { cell -> append("<td>${esc(cell)}</td>") }
                    appendLine("</tr>")
                }
                appendLine("</tbody></table>")
                if (tbl.note.isNotBlank()) appendLine("<p class='meta'>${esc(tbl.note)}</p>")
                appendLine("</div>")
            }

            appendLine("<div class='card'><h2>Methodology & Limitations</h2><p>${esc(report.methodology)}</p>")
            if (report.limitations.isNotEmpty()) {
                appendLine("<ul>")
                report.limitations.forEach { appendLine("<li>${esc(it)}</li>") }
                appendLine("</ul>")
            }
            if (report.recommendations.isNotEmpty()) {
                appendLine("<h2>Actionable Recommendations</h2><ul>")
                report.recommendations.forEach { appendLine("<li>${esc(it)}</li>") }
                appendLine("</ul>")
            }
            if (profile != null) {
                appendLine("<p class='meta'>Profiled ${profile.tables.size} table(s), ${profile.totalRows()} total rows.</p>")
            }
            appendLine("</div></body></html>")
        }
    }
}
