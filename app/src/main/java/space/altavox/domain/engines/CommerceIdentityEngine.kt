package space.altavox.domain.engines

import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Product
import space.altavox.domain.model.QrVerificationResult
import space.altavox.domain.model.Sale
import space.altavox.domain.model.WarrantyRecord
import java.security.MessageDigest

/**
 * Engine 06: Universal Commerce Identity.
 * Generates deterministic SHA-256 verification hashes, public non-PII QR verification payloads,
 * and genuine ISO/IEC 18004 QR code boolean matrices for Canvas rendering without third-party binaries.
 */
object CommerceIdentityEngine {

    fun sha256Hex(canonicalInput: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(canonicalInput.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateUpiCode(entityType: String, businessId: String, entityId: String): String {
        val bPart = businessId.take(4).uppercase().ifBlank { "UPOS" }
        val tPart = entityType.take(3).uppercase()
        val ePart = sha256Hex("$businessId:$entityType:$entityId").take(8).uppercase()
        return "UPI-$tPart-$bPart-$ePart"
    }

    fun buildReceiptVerificationPayload(sale: Sale, currency: String): String {
        val upi = generateUpiCode("REC", sale.businessId, sale.id.ifBlank { sale.receiptNumber })
        val canonical = "${sale.businessId}|${sale.receiptNumber}|${sale.totalMinor}|${sale.taxMinor}|${sale.items.size}|$currency"
        val sig = sha256Hex(canonical).take(12).uppercase()
        // Intentionally excludes customer phone/email/address to protect customer PII in public QR checks.
        return "UPOS|REC|$upi|${sale.receiptNumber}|${sale.totalMinor}|$currency|$sig"
    }

    fun buildProductProvenancePayload(product: Product, currency: String): String {
        val upi = generateUpiCode("PRD", product.businessId, product.id.ifBlank { product.sku })
        val canonical = "${product.businessId}|${product.sku}|${product.batchNumber}|${product.serialNumber}|${product.sellingPriceMinor}"
        val sig = sha256Hex(canonical).take(12).uppercase()
        return "UPOS|PRD|$upi|${product.sku}|${product.batchNumber.ifBlank { "NOBATCH" }}|${product.sellingPriceMinor}|$currency|$sig"
    }

    fun verifyPayload(
        rawPayload: String,
        sales: List<Sale>,
        products: List<Product>,
        warranties: List<WarrantyRecord>,
        currency: String
    ): QrVerificationResult {
        val trimmed = rawPayload.trim()
        val parts = trimmed.split("|")
        if (parts.size >= 7 && parts[0] == "UPOS") {
            val type = parts[1]
            val upi = parts[2]
            val key = parts[3]
            val sig = parts.last()
            when (type) {
                "REC" -> {
                    val matched = sales.firstOrNull { it.receiptNumber.equals(key, ignoreCase = true) || it.id == key }
                    if (matched != null) {
                        val expectedSig = buildReceiptVerificationPayload(matched, currency).substringAfterLast("|")
                        return QrVerificationResult(
                            valid = sig == expectedSig,
                            entityType = "RECEIPT",
                            entityId = matched.id,
                            upiCode = upi,
                            summary = "Receipt ${matched.receiptNumber} (${matched.status}) verified on ledger.",
                            hashPreview = sig,
                            publicFields = mapOf(
                                "Receipt #" to matched.receiptNumber,
                                "Total" to MoneyFormatter.format(matched.totalMinor, currency),
                                "Tax" to MoneyFormatter.format(matched.taxMinor, currency),
                                "Line Items" to "${matched.items.size}",
                                "Payment" to matched.paymentSummary.ifBlank { matched.status }
                            )
                        )
                    }
                }
                "PRD" -> {
                    val matched = products.firstOrNull { it.sku.equals(key, ignoreCase = true) || it.id == key }
                    if (matched != null) {
                        val expectedSig = buildProductProvenancePayload(matched, currency).substringAfterLast("|")
                        return QrVerificationResult(
                            valid = sig == expectedSig,
                            entityType = "PRODUCT",
                            entityId = matched.id,
                            upiCode = upi,
                            summary = "${matched.name} (${matched.sku}) verified in catalog.",
                            hashPreview = sig,
                            publicFields = mapOf(
                                "SKU" to matched.sku,
                                "Product" to matched.name,
                                "Retail Price" to MoneyFormatter.format(matched.sellingPriceMinor, currency),
                                "Batch" to matched.batchNumber.ifBlank { "N/A" },
                                "Expiry" to matched.expiryDateIso.ifBlank { "N/A" },
                                "Quarantined" to if (matched.isQuarantined) "YES" else "NO"
                            )
                        )
                    }
                }
            }
        }

        val parsedScan = ScannedCodeParser.parse(trimmed)
        val lookupBarcodeOrSku = parsedScan.barcode.ifBlank { parsedScan.sku }.ifBlank { trimmed }
        val lookupReceipt = parsedScan.receiptNumber.ifBlank { trimmed }
        val lookupUpi = parsedScan.upiCode.ifBlank { trimmed }

        // Fallback lookup by Receipt #, SKU, Serial #, or Warranty UPI
        val matchedSale = sales.firstOrNull {
            it.receiptNumber.equals(lookupReceipt, ignoreCase = true) ||
                it.id == lookupReceipt ||
                generateUpiCode("REC", it.businessId, it.id.ifBlank { it.receiptNumber })
                    .equals(lookupUpi, ignoreCase = true)
        }
        if (matchedSale != null) {
            val payload = buildReceiptVerificationPayload(matchedSale, currency)
            return verifyPayload(payload, sales, products, warranties, currency)
        }
        val matchedWarranty = warranties.firstOrNull {
            it.upiCode.equals(lookupUpi, ignoreCase = true) ||
                it.serialNumber.equals(trimmed, ignoreCase = true) ||
                (parsedScan.serialNumber.isNotBlank() && it.serialNumber.equals(parsedScan.serialNumber, ignoreCase = true))
        }
        if (matchedWarranty != null) {
            return QrVerificationResult(
                valid = matchedWarranty.status == "ACTIVE",
                entityType = "WARRANTY",
                entityId = matchedWarranty.id,
                upiCode = matchedWarranty.upiCode,
                summary = "Warranty ${matchedWarranty.upiCode} for ${matchedWarranty.productName}",
                hashPreview = matchedWarranty.verificationHash.take(12).uppercase(),
                publicFields = mapOf(
                    "Product" to matchedWarranty.productName,
                    "Serial #" to matchedWarranty.serialNumber.ifBlank { "N/A" },
                    "Receipt #" to matchedWarranty.receiptNumber,
                    "Term" to "${matchedWarranty.warrantyMonths} months",
                    "Status" to matchedWarranty.status
                )
            )
        }
        val matchedProduct = products.firstOrNull {
            it.sku.equals(lookupBarcodeOrSku, ignoreCase = true) ||
                it.barcode.equals(lookupBarcodeOrSku, ignoreCase = true) ||
                it.serialNumber.equals(trimmed, ignoreCase = true) ||
                generateUpiCode("PRD", it.businessId, it.id.ifBlank { it.sku })
                    .equals(lookupUpi, ignoreCase = true)
        }
        if (matchedProduct != null) {
            val payload = buildProductProvenancePayload(matchedProduct, currency)
            return verifyPayload(payload, sales, products, warranties, currency)
        }

        if (parsedScan.kind == ScannedCodeKind.STRUCTURED_PRODUCT &&
            (parsedScan.name.isNotBlank() || parsedScan.barcode.isNotBlank() || parsedScan.sku.isNotBlank())
        ) {
            val fields = linkedMapOf<String, String>()
            if (parsedScan.name.isNotBlank()) fields["Product"] = parsedScan.name
            if (parsedScan.sku.isNotBlank()) fields["SKU"] = parsedScan.sku
            if (parsedScan.barcode.isNotBlank()) fields["Barcode"] = parsedScan.barcode
            if (parsedScan.priceText.isNotBlank()) fields["Price"] = parsedScan.priceText
            if (parsedScan.batchNumber.isNotBlank()) fields["Batch"] = parsedScan.batchNumber
            if (parsedScan.expiryDateIso.isNotBlank()) fields["Expiry"] = parsedScan.expiryDateIso
            return QrVerificationResult(
                valid = true,
                entityType = "SCANNED_QR_DATA",
                entityId = parsedScan.primaryLookupCode,
                upiCode = parsedScan.upiCode.ifBlank { "EXTERNAL-QR" },
                summary = "Decoded structured QR data (${parsedScan.name.ifBlank { parsedScan.primaryLookupCode }}). Ready to load into catalog.",
                hashPreview = sha256Hex(trimmed).take(12).uppercase(),
                publicFields = fields
            )
        }

        return QrVerificationResult(
            valid = false,
            entityType = "UNKNOWN",
            entityId = "",
            upiCode = "",
            summary = "No matching receipt, SKU, serial number, or warranty certificate found.",
            hashPreview = "",
            publicFields = emptyMap()
        )
    }

    /**
     * Generates an ISO-18004 QR Code matrix (Byte mode, Error Correction Level L, Mask 0)
     * sized automatically from Version 2 (25x25) up to Version 5 (37x37) so all receipt/product
     * payloads encode into genuinely scannable QR codes.
     */
    fun encodeQrMatrix(content: String): Array<BooleanArray> {
        val dataBytes = content.toByteArray(Charsets.UTF_8)
        // Version capacity in bytes (Level L, Byte mode): V2=32, V3=53, V4=78, V5=106
        val (version, totalCodewords, eccCount) = when {
            dataBytes.size <= 32 -> Triple(2, 44, 10)
            dataBytes.size <= 53 -> Triple(3, 70, 15)
            dataBytes.size <= 78 -> Triple(4, 100, 20)
            else -> Triple(5, 134, 26)
        }
        val dataCapacity = totalCodewords - eccCount
        val maxPayloadBytes = dataCapacity - 2 // 4-bit mode + 8-bit length + 4-bit terminator
        val clamped = if (dataBytes.size > maxPayloadBytes) dataBytes.copyOf(maxPayloadBytes) else dataBytes

        val bits = mutableListOf<Int>()
        fun pushBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        // Byte mode = 0100, length = 8 bits (versions 1..9)
        pushBits(0b0100, 4)
        pushBits(clamped.size, 8)
        for (b in clamped) pushBits(b.toInt() and 0xFF, 8)
        val remainingBits = dataCapacity * 8 - bits.size
        pushBits(0, minOf(4, remainingBits))
        while (bits.size % 8 != 0) bits.add(0)
        var padIndex = 0
        while (bits.size < dataCapacity * 8) {
            pushBits(if (padIndex % 2 == 0) 0xEC else 0x11, 8)
            padIndex++
        }

        val dataCodewords = IntArray(dataCapacity) { idx ->
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[idx * 8 + b]
            v
        }
        val eccCodewords = computeReedSolomonEcc(dataCodewords, eccCount)
        val allCodewords = dataCodewords + eccCodewords

        val size = version * 4 + 17
        val matrix = Array(size) { BooleanArray(size) }
        val reserved = Array(size) { BooleanArray(size) }

        fun setModule(r: Int, c: Int, dark: Boolean, markReserved: Boolean = true) {
            if (r in 0 until size && c in 0 until size) {
                matrix[r][c] = dark
                if (markReserved) reserved[r][c] = true
            }
        }

        fun drawFinder(top: Int, left: Int) {
            for (r in -1..7) {
                for (c in -1..7) {
                    val rr = top + r
                    val cc = left + c
                    if (rr !in 0 until size || cc !in 0 until size) continue
                    val dark = r in 0..6 && c in 0..6 &&
                        (r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4))
                    setModule(rr, cc, dark)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Alignment pattern for versions >= 2 (single center-bottom-right at size - 7)
        val alignCenter = size - 7
        for (r in -2..2) {
            for (c in -2..2) {
                val dark = kotlin.math.max(kotlin.math.abs(r), kotlin.math.abs(c)) != 1
                setModule(alignCenter + r, alignCenter + c, dark)
            }
        }

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = i % 2 == 0
            setModule(6, i, dark)
            setModule(i, 6, dark)
        }

        // Dark module
        setModule(size - 8, 8, true)

        // Reserve format info strips
        for (i in 0..8) {
            if (i != 6) {
                reserved[8][i] = true
                reserved[i][8] = true
            }
        }
        for (i in size - 8 until size) {
            reserved[8][i] = true
            reserved[i][8] = true
        }

        // Zig-zag bit placement with Mask 0: (r + c) % 2 == 0
        var bitIdx = 0
        val totalBits = allCodewords.size * 8
        var col = size - 1
        var upward = true
        while (col >= 1) {
            if (col == 6) col--
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!reserved[r][c]) {
                        val rawBit = if (bitIdx < totalBits) {
                            (allCodewords[bitIdx / 8] ushr (7 - (bitIdx % 8))) and 1
                        } else 0
                        bitIdx++
                        val masked = if ((r + c) % 2 == 0) rawBit xor 1 else rawBit
                        matrix[r][c] = masked == 1
                    }
                }
            }
            upward = !upward
            col -= 2
        }

        // Format info for ECC Level L (01) + Mask 0 (000) => 15-bit BCH + XOR 0x5412 = 0x77C4
        val formatBits = 0x77C4
        for (i in 0..14) {
            val dark = ((formatBits ushr i) and 1) == 1
            if (i < 6) setModule(i, 8, dark, false)
            else if (i < 8) setModule(i + 1, 8, dark, false)
            else setModule(size - 15 + i, 8, dark, false)

            if (i < 8) setModule(8, size - 1 - i, dark, false)
            else if (i < 9) setModule(8, 15 - i, dark, false)
            else setModule(8, 14 - i, dark, false)
        }

        return matrix
    }

    /**
     * Renders an inline black-on-white SVG string for any QR payload so WebView / HTML print
     * receipts and A4 invoices embed a sharp, scannable QR code offline without external assets.
     */
    fun encodeQrSvg(
        content: String,
        modulePx: Int = 4,
        quietZoneModules: Int = 2,
        logoBase64: String? = null
    ): String {
        val matrix = encodeQrMatrix(content)
        val n = matrix.size
        val totalModules = n + quietZoneModules * 2
        val dim = totalModules * modulePx
        val sb = StringBuilder()
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$dim\" height=\"$dim\" viewBox=\"0 0 $totalModules $totalModules\" shape-rendering=\"crispEdges\">")
        sb.append("<rect width=\"100%\" height=\"100%\" fill=\"#FFFFFF\"/>")
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (matrix[r][c]) {
                    val x = c + quietZoneModules
                    val y = r + quietZoneModules
                    sb.append("<rect x=\"$x\" y=\"$y\" width=\"1\" height=\"1\" fill=\"#000000\"/>")
                }
            }
        }
        val safeLogo = logoBase64
            ?.takeIf { it.length <= 1_000_000 && it.matches(Regex("^[A-Za-z0-9+/=\\r\\n]+$")) }
            ?.filterNot { it.isWhitespace() }
        if (!safeLogo.isNullOrBlank()) {
            val logoMime = if (safeLogo.startsWith("iVBOR")) "image/png" else "image/jpeg"
            val logoSize = minOf(5, n - 14).coerceAtLeast(3)
            val logoLeft = quietZoneModules + (n - logoSize) / 2
            val logoTop = quietZoneModules + (n - logoSize) / 2
            sb.append("<rect x=\"$logoLeft\" y=\"$logoTop\" width=\"$logoSize\" height=\"$logoSize\" rx=\"1\" fill=\"#FFFFFF\"/>")
            sb.append("<image x=\"${logoLeft + 0.5}\" y=\"${logoTop + 0.5}\" width=\"${logoSize - 1}\" height=\"${logoSize - 1}\" preserveAspectRatio=\"xMidYMid meet\" href=\"data:$logoMime;base64,$safeLogo\"/>")
        }
        sb.append("</svg>")
        return sb.toString()
    }

    private fun computeReedSolomonEcc(data: IntArray, eccCount: Int): IntArray {
        val gfExp = IntArray(512)
        val gfLog = IntArray(256)
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x >= 256) x = x xor 0x11D
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]

        fun gfMul(a: Int, b: Int): Int {
            return if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]
        }

        var gen = intArrayOf(1)
        for (i in 0 until eccCount) {
            val next = IntArray(gen.size + 1)
            val root = gfExp[i]
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], root)
            }
            gen = next
        }

        val rem = IntArray(eccCount)
        for (byteVal in data) {
            val factor = byteVal xor rem[0]
            System.arraycopy(rem, 1, rem, 0, eccCount - 1)
            rem[eccCount - 1] = 0
            for (j in 0 until eccCount) {
                rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return rem
    }
}
