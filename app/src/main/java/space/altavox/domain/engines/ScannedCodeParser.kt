package space.altavox.domain.engines

import space.altavox.domain.finance.MoneyFormatter
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

enum class ScannedCodeKind {
    RECEIPT_QR,
    PRODUCT_QR,
    WARRANTY_CODE,
    STRUCTURED_PRODUCT,
    RETAIL_BARCODE
}

data class ParsedScannedCode(
    val rawValue: String,
    val kind: ScannedCodeKind,
    val barcode: String = "",
    val sku: String = "",
    val name: String = "",
    val priceText: String = "",
    val sellingPriceMinor: Long? = null,
    val purchasePriceMinor: Long? = null,
    val category: String = "",
    val brand: String = "",
    val unit: String = "",
    val batchNumber: String = "",
    val expiryDateIso: String = "",
    val serialNumber: String = "",
    val stockQty: Long? = null,
    val receiptNumber: String = "",
    val upiCode: String = "",
    val currency: String = "",
    val signaturePreview: String = "",
    val summaryLabel: String = ""
) {
    /**
     * Best candidate token for catalog / database lookup.
     */
    val primaryLookupCode: String
        get() = barcode.ifBlank { sku }.ifBlank { receiptNumber }.ifBlank { upiCode }.ifBlank { rawValue.trim() }
}

/**
 * Parses 1D retail barcodes and 2D QR payloads (`UPOS|REC|...`, `UPOS|PRD|...`, JSON objects,
 * URL query links, or key-value / semicolon payloads) in pure Kotlin without platform dependencies.
 */
object ScannedCodeParser {

    fun parse(rawInput: String): ParsedScannedCode {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ParsedScannedCode(
                rawValue = "",
                kind = ScannedCodeKind.RETAIL_BARCODE,
                summaryLabel = "Empty code"
            )
        }

        // 1. Universal POS Receipt / Product Verification Payloads
        if (trimmed.startsWith("UPOS|")) {
            val parts = trimmed.split("|")
            val type = parts.getOrNull(1).orEmpty()
            if (type == "REC" && parts.size >= 7) {
                val upi = parts[2].trim()
                val receiptNo = parts[3].trim()
                val totalMinor = parts[4].trim().toLongOrNull()
                val currency = parts[5].trim()
                val sig = parts.last().trim()
                val amountLabel = if (totalMinor != null && currency.isNotBlank()) {
                    " • ${MoneyFormatter.format(totalMinor, currency)}"
                } else ""
                return ParsedScannedCode(
                    rawValue = trimmed,
                    kind = ScannedCodeKind.RECEIPT_QR,
                    sellingPriceMinor = totalMinor,
                    receiptNumber = receiptNo,
                    upiCode = upi,
                    currency = currency,
                    signaturePreview = sig,
                    summaryLabel = "Receipt QR: $receiptNo$amountLabel"
                )
            }
            if (type == "PRD" && parts.size >= 8) {
                val upi = parts[2].trim()
                val sku = parts[3].trim()
                val batchRaw = parts[4].trim()
                val batch = if (batchRaw.equals("NOBATCH", ignoreCase = true)) "" else batchRaw
                val priceMinor = parts[5].trim().toLongOrNull()
                val currency = parts[6].trim()
                val sig = parts.last().trim()
                return ParsedScannedCode(
                    rawValue = trimmed,
                    kind = ScannedCodeKind.PRODUCT_QR,
                    barcode = sku,
                    sku = sku,
                    priceText = priceMinor?.let { formatMinorInput(it, currency) } ?: "",
                    sellingPriceMinor = priceMinor,
                    batchNumber = batch,
                    upiCode = upi,
                    currency = currency,
                    signaturePreview = sig,
                    summaryLabel = "Product QR: $sku" + (if (batch.isNotBlank()) " • Batch $batch" else "")
                )
            }
        }

        // 2. JSON object QR payload
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            val map = parseFlatJsonObject(trimmed)
            if (map.isNotEmpty()) {
                return buildFromFieldMap(trimmed, map)
            }
        }

        // 3. URL / Deep link query parameters
        if ((trimmed.contains("://") || trimmed.startsWith("?")) && trimmed.contains("=")) {
            val queryPart = trimmed.substringAfter("?", "")
            if (queryPart.isNotBlank()) {
                val map = parseKeyValuePairs(queryPart, '&')
                if (map.isNotEmpty()) {
                    return buildFromFieldMap(trimmed, map)
                }
            }
        }

        // 4. Key-value text (semicolon, newline, or pipe-separated)
        if ((trimmed.contains("=") || trimmed.contains(":")) &&
            (trimmed.contains(";") || trimmed.contains("\n") || trimmed.contains("&"))
        ) {
            val map = parseKeyValueBlock(trimmed)
            if (map.isNotEmpty()) {
                return buildFromFieldMap(trimmed, map)
            }
        }

        // 5. Warranty UPI code
        if (trimmed.startsWith("UPI-WAR-", ignoreCase = true) || trimmed.startsWith("UPI-REC-", ignoreCase = true)) {
            val kind = if (trimmed.startsWith("UPI-REC-", ignoreCase = true)) {
                ScannedCodeKind.RECEIPT_QR
            } else {
                ScannedCodeKind.WARRANTY_CODE
            }
            return ParsedScannedCode(
                rawValue = trimmed,
                kind = kind,
                upiCode = trimmed,
                summaryLabel = if (kind == ScannedCodeKind.RECEIPT_QR) "Receipt UPI: $trimmed" else "Warranty UPI: $trimmed"
            )
        }

        // 6. Receipt or Quotation reference number
        if (trimmed.startsWith("RCP-", ignoreCase = true) || trimmed.startsWith("QT-", ignoreCase = true)) {
            return ParsedScannedCode(
                rawValue = trimmed,
                kind = ScannedCodeKind.RECEIPT_QR,
                receiptNumber = trimmed,
                summaryLabel = "Receipt Ref: $trimmed"
            )
        }

        // 7. Standard 1D barcode or SKU
        return ParsedScannedCode(
            rawValue = trimmed,
            kind = ScannedCodeKind.RETAIL_BARCODE,
            barcode = trimmed,
            sku = trimmed,
            summaryLabel = "Barcode / SKU: $trimmed"
        )
    }

    private fun buildFromFieldMap(raw: String, rawMap: Map<String, String>): ParsedScannedCode {
        val normalized = rawMap.entries.associate { (k, v) ->
            k.trim().lowercase().replace("_", "").replace("-", "") to v.trim()
        }

        val receiptNo = normalized["receipt"]
            ?: normalized["receiptnumber"]
            ?: normalized["receiptno"]
            ?: normalized["invoiceno"]
            ?: ""
        val upi = normalized["upi"] ?: normalized["upicode"] ?: ""
        val barcode = normalized["barcode"]
            ?: normalized["ean"]
            ?: normalized["ean13"]
            ?: normalized["upc"]
            ?: normalized["gtin"]
            ?: normalized["code"]
            ?: ""
        val sku = normalized["sku"] ?: normalized["itemcode"] ?: barcode
        val name = normalized["name"]
            ?: normalized["product"]
            ?: normalized["productname"]
            ?: normalized["title"]
            ?: ""
        val currency = normalized["currency"] ?: normalized["curr"] ?: ""
        val priceMinorRaw = normalized["sellingpriceminor"] ?: normalized["priceminor"]
        val priceHumanRaw = normalized["price"] ?: normalized["sellingprice"] ?: normalized["amount"]
        val sellingMinor = priceMinorRaw?.toLongOrNull()
            ?: priceHumanRaw?.let { parseDecimalOrMinor(it, currency) }
        val priceText = when {
            !priceHumanRaw.isNullOrBlank() -> priceHumanRaw
            sellingMinor != null -> formatMinorInput(sellingMinor, currency)
            else -> ""
        }
        val costMinor = (normalized["purchasepriceminor"] ?: normalized["costminor"])?.toLongOrNull()
            ?: (normalized["cost"] ?: normalized["buyprice"])?.let { parseDecimalOrMinor(it, currency) }
        val category = normalized["category"] ?: normalized["cat"] ?: ""
        val brand = normalized["brand"] ?: normalized["manufacturer"] ?: ""
        val unit = normalized["unit"] ?: normalized["uom"] ?: ""
        val batch = normalized["batch"] ?: normalized["batchnumber"] ?: normalized["lot"] ?: ""
        val expiry = normalized["expiry"] ?: normalized["expirydate"] ?: normalized["exp"] ?: ""
        val serial = normalized["serial"] ?: normalized["serialnumber"] ?: normalized["imei"] ?: ""
        val stock = (normalized["stock"] ?: normalized["qty"] ?: normalized["quantity"] ?: normalized["stockqty"])?.toLongOrNull()

        if (receiptNo.isNotBlank() && barcode.isBlank() && sku.isBlank() && name.isBlank()) {
            return ParsedScannedCode(
                rawValue = raw,
                kind = ScannedCodeKind.RECEIPT_QR,
                receiptNumber = receiptNo,
                upiCode = upi,
                currency = currency,
                sellingPriceMinor = sellingMinor,
                summaryLabel = "Receipt QR: $receiptNo"
            )
        }

        val resolvedBarcode = barcode.ifBlank { sku }.ifBlank { serial }
        val resolvedSku = sku.ifBlank { resolvedBarcode }
        val labelParts = listOfNotNull(
            name.takeIf { it.isNotBlank() },
            resolvedBarcode.takeIf { it.isNotBlank() },
            priceText.takeIf { it.isNotBlank() }?.let { if (currency.isNotBlank()) "$currency $it" else it }
        )

        return ParsedScannedCode(
            rawValue = raw,
            kind = ScannedCodeKind.STRUCTURED_PRODUCT,
            barcode = resolvedBarcode,
            sku = resolvedSku,
            name = name,
            priceText = priceText,
            sellingPriceMinor = sellingMinor,
            purchasePriceMinor = costMinor,
            category = category,
            brand = brand,
            unit = unit,
            batchNumber = batch,
            expiryDateIso = expiry,
            serialNumber = serial,
            stockQty = stock,
            receiptNumber = receiptNo,
            upiCode = upi,
            currency = currency,
            summaryLabel = if (labelParts.isNotEmpty()) {
                "Loaded QR Data: ${labelParts.joinToString(" • ")}"
            } else {
                "Structured QR Payload"
            }
        )
    }

    private fun parseDecimalOrMinor(raw: String, currency: String): Long? {
        val clean = raw.trim().replace(",", "")
        if (clean.isEmpty()) return null
        val effectiveCurrency = currency.ifBlank { "TZS" }
        return if (MoneyFormatter.isTwoDecimalCurrency(effectiveCurrency) || clean.contains(".")) {
            val dbl = clean.toDoubleOrNull() ?: return null
            if (MoneyFormatter.isTwoDecimalCurrency(effectiveCurrency)) kotlin.math.round(dbl * 100.0).toLong() else dbl.toLong()
        } else {
            clean.toLongOrNull()
        }
    }

    private fun formatMinorInput(minor: Long, currency: String): String {
        val effectiveCurrency = currency.ifBlank { "TZS" }
        return if (MoneyFormatter.isTwoDecimalCurrency(effectiveCurrency)) {
            "%.2f".format(java.util.Locale.US, minor / 100.0)
        } else {
            minor.toString()
        }
    }

    private fun parseKeyValuePairs(query: String, delimiter: Char): Map<String, String> {
        val result = linkedMapOf<String, String>()
        query.split(delimiter).forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = urlDecode(pair.substring(0, idx))
                val value = urlDecode(pair.substring(idx + 1))
                if (key.isNotBlank() && value.isNotBlank()) {
                    result[key] = value
                }
            }
        }
        return result
    }

    private fun parseKeyValueBlock(text: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val entries = text.split(';', '\n', '&')
        entries.forEach { entry ->
            val trimmed = entry.trim()
            if (trimmed.isEmpty()) return@forEach
            val sep = when {
                trimmed.contains('=') -> '='
                trimmed.contains(':') -> ':'
                else -> return@forEach
            }
            val idx = trimmed.indexOf(sep)
            if (idx > 0) {
                val key = trimmed.substring(0, idx).trim()
                val value = trimmed.substring(idx + 1).trim()
                if (key.isNotBlank() && value.isNotBlank()) {
                    result[key] = value
                }
            }
        }
        return result
    }

    private fun parseFlatJsonObject(json: String): Map<String, String> {
        val body = json.trim().removePrefix("{").removeSuffix("}").trim()
        if (body.isEmpty()) return emptyMap()
        val result = linkedMapOf<String, String>()
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var escaped = false
        for (ch in body) {
            when {
                escaped -> {
                    current.append(ch)
                    escaped = false
                }
                ch == '\\' && inQuotes -> {
                    current.append(ch)
                    escaped = true
                }
                ch == '"' -> {
                    inQuotes = !inQuotes
                    current.append(ch)
                }
                ch == ',' && !inQuotes -> {
                    tokens.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())

        for (token in tokens) {
            var colonIdx = -1
            var quoted = false
            var esc = false
            for (i in token.indices) {
                val c = token[i]
                when {
                    esc -> esc = false
                    c == '\\' && quoted -> esc = true
                    c == '"' -> quoted = !quoted
                    c == ':' && !quoted -> {
                        colonIdx = i
                        break
                    }
                }
            }
            if (colonIdx <= 0) continue
            val rawKey = unquoteJsonString(token.substring(0, colonIdx).trim())
            val rawVal = unquoteJsonString(token.substring(colonIdx + 1).trim())
            if (rawKey.isNotBlank() && rawVal.isNotBlank() && !rawVal.equals("null", ignoreCase = true)) {
                result[rawKey] = rawVal
            }
        }
        return result
    }

    private fun unquoteJsonString(token: String): String {
        val t = token.trim()
        if (t.length >= 2 && t.startsWith('"') && t.endsWith('"')) {
            val inner = t.substring(1, t.length - 1)
            return inner
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\/", "/")
                .replace("\\n", " ")
        }
        return t
    }

    private fun urlDecode(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
}
