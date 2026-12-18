package space.altavox.domain.sms

import space.altavox.domain.finance.PhoneNormalizer

/**
 * Exact GSM-7 vs UTF-16 Unicode SMS segmentation rules matching UPESI SMS limits:
 * - GSM-7: 160 chars for 1 part, 153 chars/part up to 5 parts (max 765 septets)
 * - Unicode: 70 chars for 1 part, 67 chars/part up to 5 parts (max 335 chars)
 */
object SmsPartsCalculator {
    const val MAX_PARTS = 5

    private val GSM7_BASIC_CHARS: Set<Char> = (
        "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001BÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?" +
            "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
        ).toSet()

    private val GSM7_EXTENDED_CHARS: Set<Char> = setOf('^', '{', '}', '\\', '[', '~', ']', '|', '€')

    fun normalizeTanzaniaPhone(raw: String): String? = PhoneNormalizer.toE164Tz(raw)

    fun isValidSenderId(raw: String): Boolean {
        val clean = raw.trim()
        return clean.isNotEmpty() &&
            clean.length <= 11 &&
            clean.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == ' ' }
    }

    fun calculate(message: String): SmsPartsMetrics {
        if (message.isEmpty()) {
            return SmsPartsMetrics(
                encoding = SmsEncodingType.GSM7,
                length = 0,
                septetCount = 0,
                partsCount = 0,
                remainingInCurrentPart = 160,
                maxCharacters = 765,
                isValid = false,
                rejectionReason = "Message cannot be empty"
            )
        }

        var isGsm7 = true
        var septets = 0
        for (ch in message) {
            when {
                ch in GSM7_BASIC_CHARS -> septets += 1
                ch in GSM7_EXTENDED_CHARS -> septets += 2
                else -> {
                    isGsm7 = false
                    break
                }
            }
        }

        if (isGsm7) {
            val parts = if (septets <= 160) 1 else ((septets + 152) / 153)
            val maxChars = 765
            val valid = parts <= MAX_PARTS && septets <= maxChars
            val capacity = if (parts <= 1) 160 else parts * 153
            return SmsPartsMetrics(
                encoding = SmsEncodingType.GSM7,
                length = message.length,
                septetCount = septets,
                partsCount = parts,
                remainingInCurrentPart = (capacity - septets).coerceAtLeast(0),
                maxCharacters = maxChars,
                isValid = valid,
                rejectionReason = if (!valid) "GSM-7 message exceeds maximum $MAX_PARTS SMS parts ($maxChars chars)" else ""
            )
        }

        val length = message.length
        val parts = if (length <= 70) 1 else ((length + 66) / 67)
        val maxChars = 335
        val valid = parts <= MAX_PARTS && length <= maxChars
        val capacity = if (parts <= 1) 70 else parts * 67
        return SmsPartsMetrics(
            encoding = SmsEncodingType.UNICODE,
            length = length,
            septetCount = length,
            partsCount = parts,
            remainingInCurrentPart = (capacity - length).coerceAtLeast(0),
            maxCharacters = maxChars,
            isValid = valid,
            rejectionReason = if (!valid) "Unicode message exceeds maximum $MAX_PARTS SMS parts ($maxChars chars)" else ""
        )
    }
}
