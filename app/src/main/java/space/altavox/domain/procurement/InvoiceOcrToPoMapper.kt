package space.altavox.domain.procurement

import space.altavox.domain.finance.ReceiptOcrParser
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

data class PoCatalogCandidate(
    val productId: String,
    val sku: String,
    val name: String,
    val lastPurchaseUnitCostMinor: Long
)

data class OcrPoDraftLine(
    val rawLine: String,
    val description: String,
    val quantity: BigDecimal,
    val unitCostMinor: Long,
    val lineTotalMinor: Long,
    val matchedProductId: String? = null,
    val matchedSku: String? = null,
    val matchScore: Double = 0.0,
    val needsReview: Boolean = true
)

data class InvoiceOcrPoDraft(
    val supplierName: String,
    val invoiceNumber: String,
    val invoiceDateIso: String,
    val lines: List<OcrPoDraftLine>,
    val computedSubtotalMinor: Long,
    val parsedGrandTotalMinor: Long?,
    val totalsMatch: Boolean,
    val requiresHumanReview: Boolean = true,
    val reviewReasons: List<String>,
    val rawText: String
)

/**
 * UNQ-03: Deterministic parser that converts on-device ML Kit OCR text lines into a
 * review-gated Purchase Order draft using integer minor units (never Double money math).
 * Never auto-commits stock or payments; a human buyer must review and confirm every draft.
 */
object InvoiceOcrToPoMapper {
    private val invoiceNoPattern = Regex(
        """(?i)\b(?:invoice|inv|bill|ref)\s*(?:no\.?|number|#)?[\s:=-]*([A-Z0-9][A-Z0-9/_-]{2,31})"""
    )
    private val dateIsoPattern = Regex("""\b(20\d{2}-\d{2}-\d{2})\b""")
    private val dateSlashPattern = Regex("""\b(\d{1,2})[/.](\d{1,2})[/.](20\d{2})\b""")

    // Matches common invoice line shapes:
    //   "A4 Paper Ream 5 x 12,500 62,500"
    //   "Sugar 1kg  10  3200  32000"
    //   "Pen Blue  20 @ 500  10,000"
    private val lineItemPattern = Regex(
        """^([A-Za-z][A-Za-z0-9\s./()_-]{1,80}?)\s+(\d+(?:\.\d{1,3})?)\s*(?:x|X|×|@|\s)\s*(?:(?:TZS|USD|KES|UGX)\s*)?(\d[\d,]*(?:\.\d{1,2})?)\s+(?:(?:TZS|USD|KES|UGX)\s*)?(\d[\d,]*(?:\.\d{1,2})?)$"""
    )
    private val summaryNoisePattern = Regex(
        """(?i)\b(?:subtotal|sub\s+total|grand\s+total|total\s+due|amount\s+due|balance\s+due|vat|tax|discount|change|cash\s+received|paid|balance)\b"""
    )

    fun mapToDraft(
        recognizedText: String,
        catalog: List<PoCatalogCandidate> = emptyList(),
        minorUnitScale: Int = 0
    ): InvoiceOcrPoDraft {
        val cleaned = recognizedText.trim()
        if (cleaned.isEmpty()) {
            return InvoiceOcrPoDraft(
                supplierName = "",
                invoiceNumber = "",
                invoiceDateIso = "",
                lines = emptyList(),
                computedSubtotalMinor = 0L,
                parsedGrandTotalMinor = null,
                totalsMatch = false,
                requiresHumanReview = true,
                reviewReasons = listOf("OCR produced no readable text."),
                rawText = ""
            )
        }

        val receiptSummary = ReceiptOcrParser.parse(cleaned)
        val rawLines = cleaned.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val invoiceNumber = rawLines.firstNotNullOfOrNull { line ->
            invoiceNoPattern.find(line)?.groupValues?.getOrNull(1)?.trim()
        }.orEmpty()
        val invoiceDateIso = extractIsoDate(rawLines)

        val draftLines = mutableListOf<OcrPoDraftLine>()
        val reviewReasons = mutableListOf<String>()

        for (line in rawLines) {
            if (summaryNoisePattern.containsMatchIn(line)) continue
            val match = lineItemPattern.matchEntire(line) ?: continue
            val description = match.groupValues[1].trim()
            val qty = runCatching { BigDecimal(match.groupValues[2]) }.getOrNull() ?: continue
            val unitCostMinor = parseMinorUnits(match.groupValues[3], minorUnitScale) ?: continue
            val lineTotalMinor = parseMinorUnits(match.groupValues[4], minorUnitScale) ?: continue
            if (qty <= BigDecimal.ZERO || unitCostMinor < 0L || lineTotalMinor < 0L) continue

            val expectedTotalMinor = qty.multiply(BigDecimal.valueOf(unitCostMinor))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExactSafe()
            val mathMatches = expectedTotalMinor == lineTotalMinor
            val bestMatch = findBestCatalogMatch(description, catalog)

            draftLines += OcrPoDraftLine(
                rawLine = line,
                description = description,
                quantity = qty.stripTrailingZeros(),
                unitCostMinor = unitCostMinor,
                lineTotalMinor = lineTotalMinor,
                matchedProductId = bestMatch?.first?.productId,
                matchedSku = bestMatch?.first?.sku,
                matchScore = bestMatch?.second ?: 0.0,
                needsReview = !mathMatches || bestMatch == null || bestMatch.second < 0.75
            )
            if (!mathMatches) {
                reviewReasons += "Line math mismatch for '$description' (expected $expectedTotalMinor, read $lineTotalMinor)."
            }
        }

        val computedSubtotal = draftLines.fold(0L) { acc, item -> safeAdd(acc, item.lineTotalMinor) }
        val parsedGrandTotal = receiptSummary.totalAmountInput
            .takeIf { it.isNotBlank() }
            ?.let { parseMinorUnits(it, minorUnitScale) }

        val totalsMatch = parsedGrandTotal != null && draftLines.isNotEmpty() && computedSubtotal == parsedGrandTotal

        if (draftLines.isEmpty()) {
            reviewReasons += "No structured line items detected; enter lines manually."
        }
        if (parsedGrandTotal == null) {
            reviewReasons += "Invoice grand total was not clearly recognized."
        } else if (draftLines.isNotEmpty() && !totalsMatch) {
            reviewReasons += "Sum of extracted lines ($computedSubtotal) does not match grand total ($parsedGrandTotal)."
        }
        if (draftLines.any { it.matchedProductId == null }) {
            reviewReasons += "One or more lines are not matched to existing catalog SKUs."
        }
        if (invoiceNumber.isBlank()) {
            reviewReasons += "Supplier invoice number missing."
        }

        return InvoiceOcrPoDraft(
            supplierName = receiptSummary.merchantName,
            invoiceNumber = invoiceNumber,
            invoiceDateIso = invoiceDateIso,
            lines = draftLines,
            computedSubtotalMinor = computedSubtotal,
            parsedGrandTotalMinor = parsedGrandTotal,
            totalsMatch = totalsMatch,
            requiresHumanReview = true,
            reviewReasons = reviewReasons,
            rawText = cleaned
        )
    }

    internal fun parseMinorUnits(raw: String, minorUnitScale: Int): Long? {
        val normalized = raw.replace(",", "").trim()
        if (normalized.isEmpty()) return null
        val decimal = runCatching { BigDecimal(normalized) }.getOrNull() ?: return null
        if (decimal < BigDecimal.ZERO) return null
        val scaled = decimal.movePointRight(minorUnitScale.coerceIn(0, 4))
            .setScale(0, RoundingMode.HALF_UP)
        return runCatching { scaled.longValueExact() }.getOrNull()
    }

    private fun extractIsoDate(lines: List<String>): String {
        for (line in lines) {
            dateIsoPattern.find(line)?.groupValues?.getOrNull(1)?.let { return it }
            val slash = dateSlashPattern.find(line)
            if (slash != null) {
                val day = slash.groupValues[1].toIntOrNull() ?: continue
                val month = slash.groupValues[2].toIntOrNull() ?: continue
                val year = slash.groupValues[3].toIntOrNull() ?: continue
                if (month in 1..12 && day in 1..31) {
                    return String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, day)
                }
            }
        }
        return ""
    }

    private fun findBestCatalogMatch(
        description: String,
        catalog: List<PoCatalogCandidate>
    ): Pair<PoCatalogCandidate, Double>? {
        if (catalog.isEmpty()) return null
        val queryTokens = tokenize(description)
        if (queryTokens.isEmpty()) return null

        var best: PoCatalogCandidate? = null
        var bestScore = 0.0
        for (candidate in catalog) {
            if (description.contains(candidate.sku, ignoreCase = true) && candidate.sku.length >= 3) {
                return candidate to 1.0
            }
            val candidateTokens = tokenize(candidate.name)
            if (candidateTokens.isEmpty()) continue
            val overlap = queryTokens.intersect(candidateTokens).size.toDouble()
            val union = queryTokens.union(candidateTokens).size.toDouble()
            val score = if (union == 0.0) 0.0 else overlap / union
            if (score > bestScore) {
                bestScore = score
                best = candidate
            }
        }
        return if (best != null && bestScore >= 0.4) best to bestScore else null
    }

    private fun tokenize(value: String): Set<String> =
        value.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .toSet()

    private fun BigDecimal.longValueExactSafe(): Long =
        runCatching { longValueExact() }.getOrDefault(Long.MAX_VALUE)

    private fun safeAdd(a: Long, b: Long): Long =
        try {
            Math.addExact(a, b)
        } catch (_: ArithmeticException) {
            Long.MAX_VALUE
        }
}
