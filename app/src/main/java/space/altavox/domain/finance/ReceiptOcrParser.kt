package space.altavox.domain.finance

data class ReceiptOcrResult(
    val merchantName: String,
    val totalAmountInput: String,
    val recognizedText: String
)

object ReceiptOcrParser {
    private val totalAmountPattern = Regex(
        """(?i)\b(?:grand\s+total|total\s+due|amount\s+due|balance\s+due|net\s+total|total)\b[\s:=-]*(?:(?:TZS|KSH|KES|UGX|USD|INR|₹|Rs\.?)\s*)?([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val receiptMetadataPattern = Regex(
        """(?i)\b(?:receipt|tax invoice|invoice|cash memo|bill no|date|time|phone|tel|tin|vat|customer|cashier|thank)\b"""
    )

    fun parse(text: String): ReceiptOcrResult {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val merchantName = lines.firstOrNull { line ->
            line.any(Char::isLetter) &&
                line.length <= 100 &&
                !receiptMetadataPattern.containsMatchIn(line)
        }.orEmpty()
        val totalAmountInput = lines.firstNotNullOfOrNull { line ->
            totalAmountPattern.find(line)?.groupValues?.getOrNull(1)
                ?.replace(",", "")
                ?.takeIf { it.isNotBlank() }
        }.orEmpty()

        return ReceiptOcrResult(
            merchantName = merchantName,
            totalAmountInput = totalAmountInput,
            recognizedText = text.trim()
        )
    }
}
