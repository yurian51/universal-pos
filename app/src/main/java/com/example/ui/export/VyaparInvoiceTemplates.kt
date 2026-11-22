package com.example.ui.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Base64
import com.example.domain.engines.CommerceIdentityEngine
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.AppBrand
import com.example.domain.model.BankAccount
import com.example.domain.model.Branch
import com.example.domain.model.Business
import com.example.domain.model.Customer
import com.example.domain.model.Sale
import com.example.domain.model.SaleDocument
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.max

enum class InvoiceTemplateCategory(val label: String, val swLabel: String) {
    PROFESSIONAL("Professional", "Kitaalamu"),
    MINIMAL("Minimal", "Rahisi"),
    CLASSIC("Classic", "Klasiki")
}

enum class VyaparInvoiceTemplateStyle(
    val code: String,
    val displayName: String,
    val swahiliName: String,
    val description: String,
    val paperLabel: String,
    val defaultAccentHex: String,
    val category: InvoiceTemplateCategory
) {
    MODERN_ACCENT(
        code = "MODERN_ACCENT",
        displayName = "Modern Color Banner",
        swahiliName = "Ankara ya Kisasa",
        description = "Colored top banner with logo badge, zebra table & highlighted total",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#1D4ED8",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    EXECUTIVE_SIDEBAR(
        code = "EXECUTIVE_SIDEBAR",
        displayName = "Executive Sidebar",
        swahiliName = "Ankara ya Kiongozi (Sidebar)",
        description = "Bold left accent stripe, executive two-column header & badge totals",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#0F766E",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    LANDSCAPE_PRO(
        code = "LANDSCAPE_PRO",
        displayName = "Wide Landscape Pro",
        swahiliName = "Ankara ya Upana (Landscape)",
        description = "Spacious landscape grid (842x595) ideal for detailed line items & tax",
        paperLabel = "A4 Wide",
        defaultAccentHex = "#1E40AF",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    MINIMAL_ELEGANT(
        code = "MINIMAL_ELEGANT",
        displayName = "Minimal Executive",
        swahiliName = "Ankara Rahisi ya Kisasa",
        description = "Clean hairline dividers & generous executive whitespace",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#4338CA",
        category = InvoiceTemplateCategory.MINIMAL
    ),
    COMPACT_HALF_PAGE(
        code = "COMPACT_HALF_PAGE",
        displayName = "Compact Half-Page (A5)",
        swahiliName = "Nusu Ukurasa (A5 Compact)",
        description = "Space-saving half-page invoice built for fast daily dispatch",
        paperLabel = "A5 / Half",
        defaultAccentHex = "#B45309",
        category = InvoiceTemplateCategory.MINIMAL
    ),
    THERMAL_80MM(
        code = "THERMAL_80MM",
        displayName = "Thermal POS Roll",
        swahiliName = "Risiti ya Thermal POS",
        description = "Crisp 58mm / 80mm thermal strip layout with compact logo & QR",
        paperLabel = "58 / 80mm",
        defaultAccentHex = "#0F172A",
        category = InvoiceTemplateCategory.MINIMAL
    ),
    CLASSIC_GST(
        code = "CLASSIC_GST",
        displayName = "Classic Tax Invoice",
        swahiliName = "Ankara ya Kodi (Classic)",
        description = "Boxed Seller/Buyer grid, itemized VAT slabs, bank block & signatory",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#1E293B",
        category = InvoiceTemplateCategory.CLASSIC
    ),
    TALLY_DOUBLE_BORDER(
        code = "TALLY_DOUBLE_BORDER",
        displayName = "Double-Border Tally",
        swahiliName = "Ankara ya Jumla (Double Frame)",
        description = "Traditional double-ruled wholesale ledger layout with party balance",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#047857",
        category = InvoiceTemplateCategory.CLASSIC
    ),
    CORPORATE_CLASSIC(
        code = "CORPORATE_CLASSIC",
        displayName = "Corporate Classic",
        swahiliName = "Korporate Klasiki",
        description = "Refined business header, balanced party panels and a clear financial summary",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#173B73",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    PREMIUM_GRADIENT(
        code = "PREMIUM_GRADIENT",
        displayName = "Premium Gradient",
        swahiliName = "Gradient ya Premium",
        description = "Bold branded masthead with high-contrast document identity",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#6D3CC8",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    EXECUTIVE_DARK(
        code = "EXECUTIVE_DARK",
        displayName = "Executive Dark",
        swahiliName = "Executive Nyeusi",
        description = "Dark executive masthead with precise, high-contrast invoice sections",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#172033",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    TEAL_WAVE(
        code = "TEAL_WAVE",
        displayName = "Modern Teal",
        swahiliName = "Teal ya Kisasa",
        description = "Contemporary teal identity with clean information hierarchy",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#087F8C",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    PREMIUM_GOLD(
        code = "PREMIUM_GOLD",
        displayName = "Premium Gold",
        swahiliName = "Dhahabu ya Premium",
        description = "Luxury-inspired gold accents with restrained corporate typography",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#A66B16",
        category = InvoiceTemplateCategory.PROFESSIONAL
    );

    companion object {
        fun fromCode(code: String?): VyaparInvoiceTemplateStyle =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MODERN_ACCENT
    }
}

data class InvoiceAccentColorPreset(val hex: String, val label: String)

val VYAPAR_ACCENT_PRESETS = listOf(
    InvoiceAccentColorPreset("#1D4ED8", "Royal Blue"),
    InvoiceAccentColorPreset("#047857", "Emerald"),
    InvoiceAccentColorPreset("#B91C1C", "Crimson"),
    InvoiceAccentColorPreset("#4338CA", "Indigo"),
    InvoiceAccentColorPreset("#0F172A", "Obsidian"),
    InvoiceAccentColorPreset("#B45309", "Amber"),
    InvoiceAccentColorPreset("#173B73", "Corporate Navy"),
    InvoiceAccentColorPreset("#6D3CC8", "Royal Violet"),
    InvoiceAccentColorPreset("#087F8C", "Modern Teal"),
    InvoiceAccentColorPreset("#A66B16", "Premium Gold"),
    InvoiceAccentColorPreset("#BE185D", "Rose"),
    InvoiceAccentColorPreset("#0E7490", "Ocean"),
    InvoiceAccentColorPreset("#4D7C0F", "Olive"),
    InvoiceAccentColorPreset("#475569", "Slate")
)

object NumberToWordsConverter {
    private val ones = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )
    private val tens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    fun toCurrencyWords(amountMinor: Long, currency: String): String {
        // BigInteger is required because abs(Long.MIN_VALUE) cannot be represented as a Long.
        val absolute = BigInteger.valueOf(amountMinor).abs()
        val isTwoDec = MoneyFormatter.isTwoDecimalCurrency(currency)
        val divisor = if (isTwoDec) BigInteger.valueOf(100L) else BigInteger.ONE
        val parts = absolute.divideAndRemainder(divisor)
        val wholeWords = convertLong(parts[0])
        val unitLabel = when (currency.uppercase(Locale.US)) {
            "TZS" -> "Tanzanian Shillings"
            "KES" -> "Kenyan Shillings"
            "UGX" -> "Ugandan Shillings"
            "RWF" -> "Rwandan Francs"
            "USD" -> "US Dollars"
            "EUR" -> "Euros"
            "GBP" -> "Pounds Sterling"
            "INR" -> "Rupees"
            else -> currency.uppercase(Locale.US)
        }
        val prefix = if (amountMinor < 0L) "Minus " else ""
        val fraction = parts[1].toLong()
        return if (fraction > 0L) {
            "$prefix$wholeWords $unitLabel and ${convertLong(BigInteger.valueOf(fraction))} Cents Only"
        } else {
            "$prefix$wholeWords $unitLabel Only"
        }
    }

    private fun convertLong(n: BigInteger): String {
        val twenty = BigInteger.valueOf(20L)
        val hundred = BigInteger.valueOf(100L)
        val thousand = BigInteger.valueOf(1_000L)
        if (n < twenty) return ones[n.toInt()]
        if (n < hundred) {
            val parts = n.divideAndRemainder(BigInteger.TEN)
            val t = tens[parts[0].toInt()]
            val r = parts[1].toInt()
            return if (r == 0) t else "$t ${ones[r]}"
        }
        if (n < thousand) {
            val parts = n.divideAndRemainder(hundred)
            return "${ones[parts[0].toInt()]} Hundred" +
                if (parts[1] > BigInteger.ZERO) " ${convertLong(parts[1])}" else ""
        }
        val scales = listOf(
            BigInteger("1000000000000000000") to "Quintillion",
            BigInteger("1000000000000000") to "Quadrillion",
            BigInteger("1000000000000") to "Trillion",
            BigInteger("1000000000") to "Billion",
            BigInteger("1000000") to "Million",
            thousand to "Thousand"
        )
        val (scale, label) = scales.first { n >= it.first }
        val parts = n.divideAndRemainder(scale)
        return "${convertLong(parts[0])} $label" +
            if (parts[1] > BigInteger.ZERO) " ${convertLong(parts[1])}" else ""
    }
}

data class VyaparInvoiceRenderPayload(
    val docTitle: String,
    val docNumber: String,
    val status: String,
    val dateText: String,
    val validUntilText: String,
    val deliveryAddress: String,
    val vehicleNumber: String,
    val cashierOrActor: String,
    val customerName: String,
    val customerPhone: String,
    val customerOutstandingMinor: Long?,
    val paymentSummary: String,
    val subtotalMinor: Long,
    val discountMinor: Long,
    val taxMinor: Long,
    val totalMinor: Long,
    val paidMinor: Long,
    val balanceMinor: Long,
    val items: List<Map<String, Any>>,
    val notes: String,
    val qrPayload: String,
    val upiCode: String,
    val idempotencyRef: String
)

object VyaparInvoiceTemplateEngine {

    fun fromSale(
        business: Business,
        sale: Sale,
        customer: Customer? = null
    ): VyaparInvoiceRenderPayload {
        val currency = business.currency.ifBlank { "TZS" }
        val docTitle = when (sale.status) {
            "QUOTATION" -> "ESTIMATE / QUOTATION"
            else -> "TAX INVOICE"
        }
        val upiCode = CommerceIdentityEngine.generateUpiCode(
            "REC",
            sale.businessId.ifBlank { business.id },
            sale.id.ifBlank { sale.receiptNumber }
        )
        return VyaparInvoiceRenderPayload(
            docTitle = docTitle,
            docNumber = sale.receiptNumber,
            status = sale.status,
            dateText = MoneyFormatter.formatTimestamp(sale.createdAt, business.timezone, business.dateFormat),
            validUntilText = "",
            deliveryAddress = "",
            vehicleNumber = "",
            cashierOrActor = sale.cashierName,
            customerName = sale.customerName.ifBlank { "Walk-in Customer" },
            customerPhone = customer?.phone.orEmpty(),
            customerOutstandingMinor = customer?.outstandingBalanceMinor,
            paymentSummary = sale.paymentSummary,
            subtotalMinor = sale.subtotalMinor,
            discountMinor = sale.discountMinor,
            taxMinor = sale.taxMinor,
            totalMinor = sale.totalMinor,
            paidMinor = sale.paidMinor,
            balanceMinor = sale.balanceMinor,
            items = sale.items,
            notes = sale.notes,
            qrPayload = CommerceIdentityEngine.buildReceiptVerificationPayload(sale, currency),
            upiCode = upiCode,
            idempotencyRef = sale.idempotencyKey.take(14)
        )
    }

    fun fromSaleDocument(
        business: Business,
        doc: SaleDocument,
        customer: Customer? = null
    ): VyaparInvoiceRenderPayload {
        val docTitle = when (doc.docType) {
            "DELIVERY_CHALLAN" -> "DELIVERY CHALLAN"
            "RECURRING_INVOICE" -> "RECURRING TAX INVOICE"
            "SALE_ORDER" -> "SALE ORDER"
            else -> "PROFORMA INVOICE"
        }
        val upiCode = CommerceIdentityEngine.generateUpiCode(
            "DOC",
            doc.businessId.ifBlank { business.id },
            doc.id.ifBlank { doc.docNumber }
        )
        return VyaparInvoiceRenderPayload(
            docTitle = docTitle,
            docNumber = doc.docNumber,
            status = doc.status,
            dateText = MoneyFormatter.formatTimestamp(doc.createdAt, business.timezone, business.dateFormat),
            validUntilText = doc.dueDateIso,
            deliveryAddress = doc.shippingAddress,
            vehicleNumber = listOf(doc.driverName, doc.vehicleNumber).filter { it.isNotBlank() }.joinToString(" • "),
            cashierOrActor = doc.createdByName,
            customerName = doc.customerName.ifBlank { "Walk-in Customer" },
            customerPhone = doc.customerPhone.ifBlank { customer?.phone.orEmpty() },
            customerOutstandingMinor = customer?.outstandingBalanceMinor,
            paymentSummary = doc.docType.replace("_", " "),
            subtotalMinor = doc.subtotalMinor,
            discountMinor = doc.discountMinor,
            taxMinor = doc.taxMinor,
            totalMinor = doc.totalMinor,
            paidMinor = doc.advancePaidMinor,
            balanceMinor = remainingBalanceMinor(doc.totalMinor, doc.advancePaidMinor),
            items = doc.items,
            notes = doc.notes,
            qrPayload = "UPOS|DOC|${doc.docNumber}|${doc.totalMinor}|${business.currency}",
            upiCode = upiCode,
            idempotencyRef = doc.id.take(14)
        )
    }

    fun buildStyledHtml(
        business: Business,
        branch: Branch?,
        payload: VyaparInvoiceRenderPayload,
        overrideStyle: VyaparInvoiceTemplateStyle? = null,
        bankAccounts: List<BankAccount> = emptyList()
    ): String {
        val style = overrideStyle ?: VyaparInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle)
        if (style == VyaparInvoiceTemplateStyle.THERMAL_80MM) {
            return buildThermalHtml(business, branch, payload)
        }

        val currency = business.currency.ifBlank { "TZS" }
        val taxPricingLabel = if (business.taxInclusivePricing) "Inclusive — tax is already included in item prices" else "Exclusive — tax is added to item prices"
        val taxRateSummary = formatTaxRateSummary(business, payload)
        val accent = safeColorHex(business.invoiceAccentColorHex, style.defaultAccentHex)
        val maxWidth = when (style) {
            VyaparInvoiceTemplateStyle.COMPACT_HALF_PAGE -> "540px"
            VyaparInvoiceTemplateStyle.LANDSCAPE_PRO -> "980px"
            else -> "780px"
        }
        val pageSize = when (style) {
            VyaparInvoiceTemplateStyle.LANDSCAPE_PRO -> "A4 landscape"
            VyaparInvoiceTemplateStyle.COMPACT_HALF_PAGE -> "A5 portrait"
            else -> "A4 portrait"
        }
        val outerBorderCss = when (style) {
            VyaparInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> "border: 4px double $accent; padding: 14px;"
            VyaparInvoiceTemplateStyle.CLASSIC_GST -> "border: 1.5px solid #334155; padding: 14px;"
            VyaparInvoiceTemplateStyle.MINIMAL_ELEGANT -> "border-top: 3px solid $accent; padding: 18px;"
            VyaparInvoiceTemplateStyle.EXECUTIVE_SIDEBAR -> "border: 1px solid #CBD5E1; border-left: 12px solid $accent; border-radius: 6px; padding: 16px;"
            VyaparInvoiceTemplateStyle.LANDSCAPE_PRO -> "border: 1px solid #CBD5E1; border-top: 6px solid $accent; border-radius: 6px; padding: 16px;"
            VyaparInvoiceTemplateStyle.CORPORATE_CLASSIC -> "border: 1px solid #D7DFEA; border-top: 5px solid $accent; padding: 18px;"
            VyaparInvoiceTemplateStyle.PREMIUM_GRADIENT -> "border: 1px solid #D9D2EA; border-radius: 10px; overflow: hidden; box-shadow: 0 8px 24px #6D3CC822;"
            VyaparInvoiceTemplateStyle.EXECUTIVE_DARK -> "border: 1px solid #273449; border-radius: 8px; overflow: hidden;"
            VyaparInvoiceTemplateStyle.TEAL_WAVE -> "border: 1px solid #B8DCDD; border-top: 7px solid $accent; border-radius: 8px; padding: 16px;"
            VyaparInvoiceTemplateStyle.PREMIUM_GOLD -> "border: 1px solid #D8C29B; border-top: 4px solid $accent; padding: 18px;"
            else -> "border: 1px solid #CBD5E1; border-radius: 8px; overflow: hidden;"
        }

        val logoHtml = buildSafeLogoHtml(business, thermal = false)

        val bankText = business.invoiceBankDetails.ifBlank {
            (bankAccounts.firstOrNull { it.isDefault } ?: bankAccounts.firstOrNull())?.let { b ->
                "${b.bankName} • ${b.accountName} • A/C: ${b.accountNumber}"
            }.orEmpty()
        }

        val qrModulePx = when (business.receiptQrSize.uppercase(Locale.US)) {
            "SMALL" -> 1
            "STANDARD" -> 3
            else -> 2
        }
        val qrSvg = if (business.showQrOnReceipt) {
            CommerceIdentityEngine.encodeQrSvg(payload.qrPayload, modulePx = qrModulePx, quietZoneModules = 1)
        } else ""

        val itemRowsHtml = payload.items.mapIndexed { idx, item ->
            val name = escapeHtml(item["name"] as? String ?: "Item")
            val sku = escapeHtml((item["sku"] as? String).orEmpty())
            val qty = (item["qty"] as? Number)?.toLong() ?: 1L
            val price = (item["unitPriceMinor"] as? Number)?.toLong() ?: 0L
            val disc = (item["lineDiscountMinor"] as? Number)?.toLong() ?: 0L
            val taxRate = (item["taxRateBps"] as? Number)?.toLong() ?: business.taxRateBps
            val taxKind = (item["taxCalculationType"] as? String)?.uppercase(Locale.US) ?: "PERCENTAGE"
            val fixedTax = ((item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val net = lineNetMinor(item, qty, price, disc)
            val zebra = if (style == VyaparInvoiceTemplateStyle.MODERN_ACCENT && idx % 2 == 1) "background:#F8FAFC;" else ""
            val skuSub = if (sku.isNotBlank()) "<div style='font-size:10px;color:#64748B;'>SKU: $sku</div>" else ""
            """
            <tr style="$zebra">
              <td style="text-align:center;">${idx + 1}</td>
              <td><strong>$name</strong>$skuSub</td>
              <td style="text-align:right;">$qty</td>
              <td style="text-align:right;">${MoneyFormatter.format(price, currency)}</td>
              <td style="text-align:right;">${if (disc > 0L) MoneyFormatter.format(disc, currency) else "-"}</td>
              <td style="text-align:right;">${if (taxKind == "FIXED_AMOUNT") "${MoneyFormatter.format(fixedTax, currency)}/unit" else String.format(Locale.US, "%.1f%%", taxRate / 100.0)}</td>
              <td style="text-align:right;font-weight:600;">${MoneyFormatter.format(net, currency)}</td>
            </tr>
            """.trimIndent()
        }.joinToString("")

        // Keep fixed-per-unit tax separate from percentage VAT slabs. Allocate the final
        // transaction tax back across lines so rounding and cart discounts reconcile exactly.
        val rawTaxRows = payload.items.map { item ->
            val q = ((item["qty"] as? Number)?.toLong() ?: 1L).coerceAtLeast(0L)
            val p = ((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val d = ((item["lineDiscountMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val net = lineNetMinor(item, q, p, d)
            val kind = (item["taxCalculationType"] as? String)?.uppercase(Locale.US) ?: "PERCENTAGE"
            val label: String
            val rawTax: BigInteger
            if (kind == "FIXED_AMOUNT") {
                val perUnit = ((item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                rawTax = BigInteger.valueOf(perUnit).multiply(BigInteger.valueOf(q))
                label = "Fixed ${MoneyFormatter.format(perUnit, currency)} / unit"
            } else {
                val rate = ((item["taxRateBps"] as? Number)?.toLong() ?: business.taxRateBps).coerceAtLeast(0L)
                val denominator = BigDecimal.valueOf(10_000L).add(BigDecimal.valueOf(if (business.taxInclusivePricing) rate else 0L))
                rawTax = BigDecimal.valueOf(net).multiply(BigDecimal.valueOf(rate))
                    .divide(denominator, 0, RoundingMode.HALF_UP).toBigInteger()
                label = "VAT / Tax ${String.format(Locale.US, "%.1f%%", rate / 100.0)}"
            }
            Triple(label, net, rawTax.max(BigInteger.ZERO))
        }
        val rawTaxTotal = rawTaxRows.fold(BigInteger.ZERO) { sum, row -> sum.add(row.third) }
        val slabMap = linkedMapOf<String, Pair<Long, Long>>()
        var allocatedTax = 0L
        rawTaxRows.forEachIndexed { index, row ->
            val remainingTax = (payload.taxMinor - allocatedTax).coerceAtLeast(0L)
            val lineTax = when {
                remainingTax == 0L -> 0L
                index == rawTaxRows.lastIndex -> remainingTax
                rawTaxTotal <= BigInteger.ZERO -> 0L
                else -> BigDecimal(row.third).multiply(BigDecimal.valueOf(payload.taxMinor.coerceAtLeast(0L)))
                    .divide(BigDecimal(rawTaxTotal), 0, RoundingMode.HALF_UP)
                    .toBigInteger().coerceIn(BigInteger.ZERO, BigInteger.valueOf(remainingTax)).toLong()
            }
            allocatedTax = safeAddMinor(allocatedTax, lineTax)
            val taxableValue = if (business.taxInclusivePricing) {
                (row.second - lineTax.coerceAtMost(row.second)).coerceAtLeast(0L)
            } else row.second
            val current = slabMap[row.first] ?: (0L to 0L)
            slabMap[row.first] = safeAddMinor(current.first, taxableValue) to safeAddMinor(current.second, lineTax)
        }

        val taxTableHtml = if (business.invoiceShowTaxTable && slabMap.isNotEmpty()) {
            val slabRows = slabMap.entries.joinToString("") { (label, pair) ->
                "<tr><td>${escapeHtml(label)}</td><td style='text-align:right;'>${MoneyFormatter.format(pair.first, currency)}</td><td style='text-align:right;'>${MoneyFormatter.format(pair.second, currency)}</td></tr>"
            }
            """
            <div style="margin-top:10px;">
              <div style="font-size:11px;font-weight:700;color:$accent;margin-bottom:4px;">TAX / VAT BREAKDOWN</div>
              <div style="font-size:10px;color:#475569;margin-bottom:4px;">Tax type: ${escapeHtml(taxRateSummary)} • Pricing: ${escapeHtml(if (business.taxInclusivePricing) "Inclusive (included in item prices)" else "Exclusive (added to item prices)")}</div>
              <table class="mini-tbl">
                <tr><th>Tax Method / Rate</th><th style='text-align:right;'>Taxable Value</th><th style='text-align:right;'>Tax Amount</th></tr>
                $slabRows
              </table>
            </div>
            """.trimIndent()
        } else ""

        val amountInWordsHtml = if (business.invoiceShowAmountInWords) {
            """
            <div class="words-box">
              <span style="font-size:10px;color:#64748B;text-transform:uppercase;">Invoice Amount in Words:</span><br/>
              <strong>${escapeHtml(NumberToWordsConverter.toCurrencyWords(payload.totalMinor, currency))}</strong>
            </div>
            """.trimIndent()
        } else ""

        val partyBalanceHtml = if (business.invoiceShowPartyBalance && payload.customerOutstandingMinor != null) {
            """<div>Party Due Balance: <strong>${MoneyFormatter.format(payload.customerOutstandingMinor, currency)}</strong></div>"""
        } else ""

        val headerHtml = if (style in setOf(
                VyaparInvoiceTemplateStyle.MODERN_ACCENT,
                VyaparInvoiceTemplateStyle.PREMIUM_GRADIENT,
                VyaparInvoiceTemplateStyle.EXECUTIVE_DARK
            )) {
            val headerBackground = when (style) {
                VyaparInvoiceTemplateStyle.PREMIUM_GRADIENT -> "linear-gradient(120deg, $accent, #312E81)"
                VyaparInvoiceTemplateStyle.EXECUTIVE_DARK -> "linear-gradient(120deg, #111827, $accent)"
                else -> accent
            }
            """
            <div style="background:$headerBackground;color:#FFFFFF;padding:14px 18px;display:flex;justify-content:space-between;align-items:center;">
              <div style="display:flex;align-items:center;gap:12px;">
                $logoHtml
                <div>
                  <div style="font-size:18px;font-weight:700;">${escapeHtml(business.name)}</div>
                  <div style="font-size:11px;opacity:0.9;">${escapeHtml(branch?.name ?: "")} ${if (business.address.isNotBlank()) "&bull; ${escapeHtml(business.address)}" else ""}</div>
                  <div style="font-size:10px;opacity:0.85;">Tel: ${escapeHtml(business.phone)} | TIN: ${escapeHtml(business.tinNumber)} | VRN: ${escapeHtml(business.vatNumber)}</div>
                </div>
              </div>
              <div style="text-align:right;">
                <div style="font-size:15px;font-weight:700;letter-spacing:0.6px;">${escapeHtml(payload.docTitle)}</div>
                <div style="font-size:13px;font-weight:600;">#${escapeHtml(payload.docNumber)}</div>
                <div style="font-size:10px;opacity:0.9;">${escapeHtml(payload.dateText)}</div>
              </div>
            </div>
            """.trimIndent()
        } else {
            """
            <div style="border-bottom:2px solid $accent;padding-bottom:10px;margin-bottom:10px;display:flex;justify-content:space-between;align-items:center;">
              <div style="display:flex;align-items:center;gap:10px;">
                $logoHtml
                <div>
                  <div style="font-size:18px;font-weight:700;color:$accent;">${escapeHtml(business.name)}</div>
                  <div style="font-size:11px;color:#334155;">${escapeHtml(branch?.name ?: "")} | ${escapeHtml(business.address)}</div>
                  <div style="font-size:10px;color:#475569;">Tel: ${escapeHtml(business.phone)} | TIN: ${escapeHtml(business.tinNumber)} | VAT: ${escapeHtml(business.vatNumber)}</div>
                </div>
              </div>
              <div style="text-align:right;">
                <div style="font-size:15px;font-weight:700;color:$accent;">${escapeHtml(payload.docTitle)}</div>
                <div style="font-size:13px;font-weight:600;">#${escapeHtml(payload.docNumber)}</div>
                <div style="font-size:10px;color:#475569;">Date: ${escapeHtml(payload.dateText)}</div>
                <div style="font-size:10px;color:#475569;">Status: ${escapeHtml(payload.status)}</div>
              </div>
            </div>
            """.trimIndent()
        }

        val bodyPad = if (style in setOf(
            VyaparInvoiceTemplateStyle.MODERN_ACCENT,
            VyaparInvoiceTemplateStyle.PREMIUM_GRADIENT,
            VyaparInvoiceTemplateStyle.EXECUTIVE_DARK
        )) "padding:14px 18px;" else ""
        val termsText = business.invoiceTermsAndConditions.ifBlank { business.receiptFooter }
        val sigLabel = business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" }

        return """
            <html><head><style>
              body { font-family: 'Helvetica Neue', Arial, sans-serif; color: #0F172A; margin: 0 auto; max-width: $maxWidth; padding: 12px; font-size: 12px; }
              .frame { $outerBorderCss background: #FFFFFF; }
              .grid-2 { display: flex; gap: 10px; margin-bottom: 10px; }
              .box { flex: 1; border: 1px solid #CBD5E1; border-radius: 5px; padding: 8px 10px; font-size: 11px; line-height: 1.45; }
              .box-title { font-size: 10px; font-weight: 700; color: $accent; text-transform: uppercase; margin-bottom: 4px; }
              table.items { width: 100%; border-collapse: collapse; font-size: 11px; margin-top: 6px; }
              table.items th { background: ${accent}18; color: #0F172A; border: 1px solid #CBD5E1; padding: 6px 5px; text-align: left; font-weight: 700; }
              table.items td { border: 1px solid #E2E8F0; padding: 6px 5px; vertical-align: top; }
              table.mini-tbl { width: 100%; border-collapse: collapse; font-size: 10px; }
              table.mini-tbl th, table.mini-tbl td { border: 1px solid #E2E8F0; padding: 4px 6px; text-align: left; }
              .split-bottom { display: flex; gap: 12px; margin-top: 12px; align-items: flex-start; }
              .totals-card { width: 250px; border: 1px solid #CBD5E1; border-radius: 6px; padding: 8px 10px; font-size: 11px; }
              .tot-row { display: flex; justify-content: space-between; padding: 3px 0; }
              .tot-grand { display: flex; justify-content: space-between; padding: 6px 8px; margin-top: 4px; background: $accent; color: #FFFFFF; font-weight: 700; font-size: 13px; border-radius: 4px; }
              .words-box { background: #F8FAFC; border: 1px dashed #CBD5E1; border-radius: 5px; padding: 7px 10px; margin-top: 10px; font-size: 11px; }
              .footer-grid { display: flex; justify-content: space-between; align-items: flex-end; gap: 10px; margin-top: 12px; padding-top: 10px; border-top: 1px solid #E2E8F0; }
              .sig-box { text-align: center; min-width: 150px; padding-top: 26px; border-top: 1px solid #475569; font-size: 10px; font-weight: 600; color: #334155; }
              .qr-wrap { display: flex; align-items: center; gap: 8px; border: 1px solid #E2E8F0; border-radius: 6px; padding: 5px 8px; }
              .brand { margin-top: 10px; text-align: center; font-size: 9px; color: #64748B; }
              .items tr, .box, .totals-card, .footer-grid, .qr-wrap { break-inside: avoid; page-break-inside: avoid; }
              .items thead { display: table-header-group; }
              @page { size: $pageSize; margin: 10mm; }
              @media screen and (max-width: 560px) {
                body { padding: 4px; font-size: 11px; }
                .grid-2, .split-bottom, .footer-grid { flex-direction: column; }
                .totals-card { width: auto; }
                table.items { font-size: 9px; }
                table.items th, table.items td { padding: 4px 3px; }
              }
              @media print {
                body { max-width: none; margin: 0; padding: 0; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
                .frame { box-shadow: none !important; }
                .items tr, .box, .totals-card, .footer-grid { break-inside: avoid; page-break-inside: avoid; }
              }
            </style></head><body>
              <div class="frame">
                $headerHtml
                <div style="$bodyPad">
                  ${if (business.receiptHeaderNote.isNotBlank()) "<div style='font-size:11px;color:#475569;font-style:italic;margin-bottom:8px;'>${escapeHtml(business.receiptHeaderNote)}</div>" else ""}
                  <div class="grid-2">
                    <div class="box">
                      <div class="box-title">Bill To / Party Details</div>
                      <div><strong>${escapeHtml(payload.customerName)}</strong></div>
                      ${if (payload.customerPhone.isNotBlank()) "<div>Phone: ${escapeHtml(payload.customerPhone)}</div>" else ""}
                      ${if (payload.deliveryAddress.isNotBlank()) "<div>Ship To: ${escapeHtml(payload.deliveryAddress)}</div>" else ""}
                      $partyBalanceHtml
                    </div>
                    <div class="box">
                      <div class="box-title">Document & Dispatch Metadata</div>
                      <div>Invoice / Doc #: <strong>${escapeHtml(payload.docNumber)}</strong></div>
                      <div>Payment / Mode: ${escapeHtml(payload.paymentSummary)}</div>
                      ${if (payload.cashierOrActor.isNotBlank()) "<div>Cashier: ${escapeHtml(payload.cashierOrActor)}</div>" else ""}
                      ${if (payload.validUntilText.isNotBlank()) "<div>Valid Until: ${escapeHtml(payload.validUntilText)}</div>" else ""}
                      ${if (payload.vehicleNumber.isNotBlank()) "<div>Vehicle / Waybill: ${escapeHtml(payload.vehicleNumber)}</div>" else ""}
                    </div>
                  </div>

                  <table class="items">
                    <tr>
                      <th style="width:28px;text-align:center;">#</th>
                      <th>Item / Description</th>
                      <th style="text-align:right;width:44px;">Qty</th>
                      <th style="text-align:right;">Rate</th>
                      <th style="text-align:right;">Disc</th>
                      <th style="text-align:right;">Tax %</th>
                      <th style="text-align:right;">Amount</th>
                    </tr>
                    $itemRowsHtml
                  </table>

                  <div class="split-bottom">
                    <div style="flex:1;">
                      $amountInWordsHtml
                      $taxTableHtml
                      ${if (bankText.isNotBlank()) "<div class='words-box' style='margin-top:8px;'><strong style='color:$accent;'>Bank / Payment Details:</strong><br/>${escapeHtml(bankText)}</div>" else ""}
                    </div>
                    <div class="totals-card">
                      <div class="tot-row"><span>${if (business.taxInclusivePricing) "Subtotal (tax inclusive)" else "Subtotal"}</span><span>${MoneyFormatter.format(payload.subtotalMinor, currency)}</span></div>
                      ${if (payload.discountMinor > 0L) "<div class='tot-row'><span>Discount</span><span>-${MoneyFormatter.format(payload.discountMinor, currency)}</span></div>" else ""}
                      <div class="tot-row"><span>Tax / VAT (${if (business.taxInclusivePricing) "included" else "added"})</span><span>${MoneyFormatter.format(payload.taxMinor, currency)}</span></div>
                      <div style="font-size:9px;color:#64748B;text-align:right;">${escapeHtml(taxRateSummary)} • $taxPricingLabel</div>
                      <div class="tot-grand"><span>TOTAL</span><span>${MoneyFormatter.format(payload.totalMinor, currency)}</span></div>
                      <div class="tot-row" style="margin-top:4px;"><span>Paid</span><span>${MoneyFormatter.format(payload.paidMinor, currency)}</span></div>
                      <div class="tot-row"><span>Balance</span><span>${MoneyFormatter.format(payload.balanceMinor, currency)}</span></div>
                    </div>
                  </div>

                  ${if (payload.notes.isNotBlank()) "<div style='margin-top:8px;font-size:11px;'><strong>Notes:</strong> ${escapeHtml(payload.notes)}</div>" else ""}

                  <div class="footer-grid">
                    <div style="flex:1;">
                      <div style="font-size:10px;font-weight:700;color:$accent;">Terms & Conditions</div>
                      <div style="font-size:10px;color:#475569;margin-top:2px;">${escapeHtml(termsText)}</div>
                    </div>
                    ${if (business.showQrOnReceipt) "<div class='qr-wrap'><div style='line-height:0;'>$qrSvg</div><div style='font-size:9px;color:#334155;'><strong>Verify</strong><br/>UPI: ${escapeHtml(payload.upiCode)}<br/>Ref: ${escapeHtml(payload.idempotencyRef)}</div></div>" else ""}
                    <div class="sig-box">For ${escapeHtml(business.name)}<br/>${escapeHtml(sigLabel)}</div>
                  </div>
                  <div class="brand">${escapeHtml(AppBrand.DEVELOPER_ATTRIBUTION)} &bull; ${escapeHtml(AppBrand.OFFICIAL_WEBSITE)}</div>
                </div>
              </div>
            </body></html>
        """.trimIndent()
    }

    private fun buildThermalHtml(
        business: Business,
        branch: Branch?,
        payload: VyaparInvoiceRenderPayload
    ): String {
        val currency = business.currency.ifBlank { "TZS" }
        val taxPricingLabel = if (business.taxInclusivePricing) "Tax included in item prices" else "Tax added to item prices"
        val taxRateSummary = formatTaxRateSummary(business, payload)
        val printerWidth = if (business.printerWidthMm == 58L) 58 else 80
        val maxWidth = if (printerWidth == 58) "210px" else "300px"
        val pageWidth = "${printerWidth}mm"
        val qrModulePx = when (business.receiptQrSize.uppercase(Locale.US)) {
            "SMALL" -> 1
            "STANDARD" -> 2
            else -> 2
        }
        val qrSvg = if (business.showQrOnReceipt) {
            CommerceIdentityEngine.encodeQrSvg(payload.qrPayload, modulePx = qrModulePx, quietZoneModules = 1)
        } else ""
        val logoHtml = buildSafeLogoHtml(business, thermal = true)
        val rows = payload.items.joinToString("") { item ->
            val name = escapeHtml(item["name"] as? String ?: "Item")
            val qty = (item["qty"] as? Number)?.toLong() ?: 1L
            val price = (item["unitPriceMinor"] as? Number)?.toLong() ?: 0L
            val discount = (item["lineDiscountMinor"] as? Number)?.toLong() ?: 0L
            val net = lineNetMinor(item, qty, price, discount)
            "<tr><td>$name</td><td style='text-align:right;'>$qty</td><td style='text-align:right;'>${MoneyFormatter.format(price, currency)}</td><td style='text-align:right;'>${MoneyFormatter.format(net, currency)}</td></tr>"
        }
        return """
            <html><head><style>
            * { box-sizing: border-box; }
            body { font-family: monospace; width: 100%; max-width: $maxWidth; margin: 0 auto; padding: 8px; color: #0F172A; font-size: 11px; overflow-wrap: anywhere; }
            .meta { display: flex; justify-content: space-between; gap: 6px; border-bottom: 1px dashed #94A3B8; padding: 3px 0; }
            .totals { border-top: 1px dashed #64748B; margin-top: 6px; padding-top: 5px; }
            .balance { border: 1px solid #0F172A; padding: 5px; margin-top: 5px; }
            h2, p { margin: 2px 0; text-align: center; }
            table { width: 100%; table-layout: fixed; border-collapse: collapse; margin-top: 6px; font-size: 11px; }
            thead { display: table-header-group; }
            th, td { padding: 3px 2px; border-bottom: 1px dashed #CBD5E1; text-align: left; overflow-wrap: anywhere; }
            th:first-child, td:first-child { width: 42%; }
            th:nth-child(2), td:nth-child(2) { width: 10%; }
            th:nth-child(3), td:nth-child(3) { width: 23%; }
            th:nth-child(4), td:nth-child(4) { width: 25%; }
            .bold { font-weight: bold; font-size: 13px; }
            .qr-row { display: flex; align-items: center; justify-content: center; gap: 8px; margin: 8px auto; padding: 5px; border: 1px solid #E2E8F0; border-radius: 5px; }
            @page { size: ${pageWidth} auto; margin: 2mm; }
            @media print {
              html, body { width: calc($pageWidth - 4mm); max-width: calc($pageWidth - 4mm); margin: 0; padding: 0; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
              table, tr, .qr-row, .totals, .balance { break-inside: avoid; page-break-inside: avoid; }
            }
            </style></head><body>
            $logoHtml
            <h2>${escapeHtml(business.name)}</h2>
            ${if (business.receiptHeaderNote.isNotBlank()) "<p style='font-size:10px;color:#475569;'>${escapeHtml(business.receiptHeaderNote)}</p>" else ""}
            <p>${escapeHtml(branch?.name ?: "")} | ${escapeHtml(business.address)}</p>
            <p>Tel: ${escapeHtml(business.phone)} | TIN: ${escapeHtml(business.tinNumber)}</p>
            <hr/>
            <p class="bold">${escapeHtml(payload.docTitle)} #${escapeHtml(payload.docNumber)}</p>
            <p>${escapeHtml(payload.dateText)}</p>
            <div class="meta"><span>Customer</span><strong>${escapeHtml(payload.customerName)}</strong></div>
            ${if (payload.customerPhone.isNotBlank()) "<div class=\"meta\"><span>Phone</span><span>${escapeHtml(payload.customerPhone)}</span></div>" else ""}
            ${if (payload.cashierOrActor.isNotBlank()) "<div class=\"meta\"><span>Served by</span><span>${escapeHtml(payload.cashierOrActor)}</span></div>" else ""}
            <table>
              <thead><tr><th>Item</th><th style='text-align:right;'>Qty</th><th style='text-align:right;'>Price</th><th style='text-align:right;'>Total</th></tr></thead>
              <tbody>$rows</tbody>
            </table>
            <div class="totals">
              <div>${if (business.taxInclusivePricing) "Subtotal (tax inclusive)" else "Subtotal"}: ${MoneyFormatter.format(payload.subtotalMinor, currency)}</div>
              ${if (payload.discountMinor > 0L) "<div>Discount: -${MoneyFormatter.format(payload.discountMinor, currency)}</div>" else ""}
              <div>Tax/VAT (${if (business.taxInclusivePricing) "included" else "added"}): ${MoneyFormatter.format(payload.taxMinor, currency)}</div>
              <div style="font-size:10px;">Tax type: ${escapeHtml(taxRateSummary)} • $taxPricingLabel</div>
              <div class="bold">GRAND TOTAL: ${MoneyFormatter.format(payload.totalMinor, currency)}</div>
              <div>Paid (${escapeHtml(payload.paymentSummary)}): ${MoneyFormatter.format(payload.paidMinor, currency)}</div>
              <div class="balance"><strong>Balance Due: ${MoneyFormatter.format(payload.balanceMinor, currency)}</strong></div>
            </div>
            ${if (payload.notes.isNotBlank()) "<p style=\"text-align:left;margin-top:6px;\"><strong>Note:</strong> ${escapeHtml(payload.notes)}</p>" else ""}
            ${if (payload.validUntilText.isNotBlank()) "<p>Valid until: ${escapeHtml(payload.validUntilText)}</p>" else ""}
            ${if (business.showQrOnReceipt) """<div class="qr-row"><div>$qrSvg</div><div style="font-size:9px;">Verify Receipt<br/>${escapeHtml(payload.upiCode)}</div></div>""" else ""}
            <p>${escapeHtml(business.receiptFooter)}</p>
            <p style="font-size:9px;color:#64748B;">${escapeHtml(AppBrand.DEVELOPER_ATTRIBUTION)}</p>
            </body></html>
        """.trimIndent()
    }

    fun writeStyledInvoicePdfToUri(
        context: Context,
        uri: Uri,
        business: Business,
        branch: Branch?,
        payload: VyaparInvoiceRenderPayload,
        bankAccounts: List<BankAccount> = emptyList(),
        overrideStyle: VyaparInvoiceTemplateStyle? = null
    ): Result<Unit> {
        val templateStyle = overrideStyle ?: VyaparInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle)
        val currency = business.currency.ifBlank { "TZS" }
        val accentInt = parseColorInt(safeColorHex(business.invoiceAccentColorHex, templateStyle.defaultAccentHex))

        return try {
            val pdfBytesResult = runCatching {
                val doc = PdfDocument()
                try {
                    val isLandscape = templateStyle == VyaparInvoiceTemplateStyle.LANDSCAPE_PRO
                    val pageWidth = if (isLandscape) 842 else 595
                    val pageHeight = if (isLandscape) 595 else 842
                    var pageNum = 1
                    var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    var canvas = page.canvas

                    val accentPaint = Paint().apply { color = accentInt; style = Paint.Style.FILL }
                    val accentStroke = Paint().apply { color = accentInt; style = Paint.Style.STROKE; strokeWidth = 1.5f }
                    val lightBandPaint = Paint().apply { color = android.graphics.Color.rgb(241, 245, 249); style = Paint.Style.FILL }
                    val borderPaint = Paint().apply { color = android.graphics.Color.rgb(203, 213, 225); style = Paint.Style.STROKE; strokeWidth = 0.8f }
                    val whiteBold = Paint().apply { color = android.graphics.Color.WHITE; textSize = 15f; isFakeBoldText = true }
                    val whiteSub = Paint().apply { color = android.graphics.Color.WHITE; textSize = 9.5f }
                    val titlePaint = Paint().apply { color = accentInt; textSize = 16f; isFakeBoldText = true }
                    val sectionPaint = Paint().apply { color = accentInt; textSize = 10f; isFakeBoldText = true }
                    val boldPaint = Paint().apply { color = android.graphics.Color.rgb(15, 23, 42); textSize = 10f; isFakeBoldText = true }
                    val bodyPaint = Paint().apply { color = android.graphics.Color.rgb(30, 41, 59); textSize = 9.5f }
                    val mutedPaint = Paint().apply { color = android.graphics.Color.rgb(100, 116, 139); textSize = 8.5f }
                    val qrDark = Paint().apply { color = android.graphics.Color.BLACK; style = Paint.Style.FILL }
                    val rightEdge = pageWidth - 36f

                    fun drawFrame() {
                        when (templateStyle) {
                            VyaparInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> {
                                canvas.drawRect(22f, 22f, pageWidth - 22f, pageHeight - 22f, accentStroke)
                                canvas.drawRect(26f, 26f, pageWidth - 26f, pageHeight - 26f, borderPaint)
                            }
                            VyaparInvoiceTemplateStyle.CLASSIC_GST -> {
                                canvas.drawRect(28f, 28f, pageWidth - 28f, pageHeight - 28f, borderPaint)
                            }
                            VyaparInvoiceTemplateStyle.EXECUTIVE_SIDEBAR -> {
                                canvas.drawRect(18f, 18f, 30f, pageHeight - 18f, accentPaint)
                                canvas.drawRect(30f, 18f, pageWidth - 24f, pageHeight - 18f, borderPaint)
                            }
                            VyaparInvoiceTemplateStyle.LANDSCAPE_PRO -> {
                                canvas.drawRect(24f, 24f, pageWidth - 24f, 30f, accentPaint)
                                canvas.drawRect(24f, 24f, pageWidth - 24f, pageHeight - 24f, borderPaint)
                            }
                            VyaparInvoiceTemplateStyle.CORPORATE_CLASSIC,
                            VyaparInvoiceTemplateStyle.PREMIUM_GOLD,
                            VyaparInvoiceTemplateStyle.TEAL_WAVE -> {
                                canvas.drawRect(32f, 32f, pageWidth - 32f, 38f, accentPaint)
                                canvas.drawRect(32f, 32f, pageWidth - 32f, pageHeight - 32f, borderPaint)
                            }
                            VyaparInvoiceTemplateStyle.PREMIUM_GRADIENT,
                            VyaparInvoiceTemplateStyle.EXECUTIVE_DARK -> {
                                canvas.drawRoundRect(RectF(32f, 32f, rightEdge, 108f), 6f, 6f, accentPaint)
                            }
                            else -> Unit
                        }
                    }

                    drawFrame()
                    var y = 40f
                    val logoBmp = if (business.showLogoOnReceipt && business.logoBase64.isNotBlank()) {
                        runCatching {
                            val bytes = Base64.decode(business.logoBase64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }.getOrNull()
                    } else null

                    if (templateStyle in setOf(
                            VyaparInvoiceTemplateStyle.MODERN_ACCENT,
                            VyaparInvoiceTemplateStyle.PREMIUM_GRADIENT,
                            VyaparInvoiceTemplateStyle.EXECUTIVE_DARK
                        )) {
                        canvas.drawRoundRect(RectF(32f, 32f, rightEdge, 108f), 6f, 6f, accentPaint)
                        var textStartX = 44f
                        if (logoBmp != null) {
                            canvas.drawBitmap(logoBmp, null, RectF(44f, 44f, 84f, 84f), null)
                            textStartX = 94f
                        }
                        canvas.drawText(business.name.take(36), textStartX, 58f, whiteBold)
                        canvas.drawText("${branch?.name.orEmpty()} ${business.address}".take(52), textStartX, 74f, whiteSub)
                        canvas.drawText("Tel: ${business.phone} | TIN: ${business.tinNumber}", textStartX, 89f, whiteSub)
                        canvas.drawText(payload.docTitle, rightEdge - 156f, 56f, whiteBold)
                        canvas.drawText("#${payload.docNumber}", rightEdge - 156f, 73f, whiteSub)
                        canvas.drawText(payload.dateText.take(22), rightEdge - 156f, 89f, whiteSub)
                        y = 122f
                    } else {
                        var textStartX = 40f
                        if (logoBmp != null) {
                            canvas.drawBitmap(logoBmp, null, RectF(40f, 38f, 76f, 74f), null)
                            textStartX = 86f
                        }
                        canvas.drawText(business.name.take(38), textStartX, 54f, titlePaint)
                        canvas.drawText("${branch?.name.orEmpty()} | ${business.address}".take(58), textStartX, 68f, bodyPaint)
                        canvas.drawText("Tel: ${business.phone} | TIN: ${business.tinNumber} | VAT: ${business.vatNumber}".take(62), textStartX, 81f, mutedPaint)
                        canvas.drawText(payload.docTitle, rightEdge - 160f, 52f, sectionPaint)
                        canvas.drawText("#${payload.docNumber}", rightEdge - 160f, 66f, boldPaint)
                        canvas.drawText("Date: ${payload.dateText.take(20)}", rightEdge - 160f, 80f, mutedPaint)
                        canvas.drawLine(36f, 90f, rightEdge, 90f, accentStroke)
                        y = 104f
                    }

                    // Party + Doc Boxes
                    val midBoxX = (36f + rightEdge) / 2f
                    canvas.drawRect(36f, y, midBoxX - 4f, y + 60f, borderPaint)
                    canvas.drawRect(midBoxX + 4f, y, rightEdge, y + 60f, borderPaint)
                    canvas.drawText("BILL TO / PARTY", 44f, y + 14f, sectionPaint)
                    canvas.drawText(payload.customerName.take(36), 44f, y + 29f, boldPaint)
                    canvas.drawText("Tel: ${payload.customerPhone.ifBlank { "-" }}", 44f, y + 42f, bodyPaint)
                    if (payload.customerOutstandingMinor != null && business.invoiceShowPartyBalance) {
                        canvas.drawText("Due Balance: ${MoneyFormatter.format(payload.customerOutstandingMinor, currency)}", 44f, y + 54f, mutedPaint)
                    } else if (payload.deliveryAddress.isNotBlank()) {
                        canvas.drawText("Ship: ${payload.deliveryAddress.take(34)}", 44f, y + 54f, mutedPaint)
                    }

                    val rightBoxStartX = midBoxX + 12f
                    canvas.drawText("DETAILS", rightBoxStartX, y + 14f, sectionPaint)
                    canvas.drawText("Mode: ${payload.paymentSummary.take(28)}", rightBoxStartX, y + 29f, bodyPaint)
                    canvas.drawText("Status: ${payload.status}", rightBoxStartX, y + 42f, bodyPaint)
                    if (payload.vehicleNumber.isNotBlank()) {
                        canvas.drawText("Vehicle: ${payload.vehicleNumber.take(24)}", rightBoxStartX, y + 54f, mutedPaint)
                    } else if (payload.validUntilText.isNotBlank()) {
                        canvas.drawText("Valid: ${payload.validUntilText}", rightBoxStartX, y + 54f, mutedPaint)
                    }
                    y += 74f

                    // Item Table Header
                    val qtyColX = rightEdge - 255f
                    val rateColX = rightEdge - 210f
                    val totalColX = rightEdge - 90f
                    canvas.drawRect(36f, y, rightEdge, y + 20f, lightBandPaint)
                    canvas.drawRect(36f, y, rightEdge, y + 20f, borderPaint)
                    canvas.drawText("#", 42f, y + 13f, boldPaint)
                    canvas.drawText("Item", 64f, y + 13f, boldPaint)
                    canvas.drawText("Qty", qtyColX, y + 13f, boldPaint)
                    canvas.drawText("Rate", rateColX, y + 13f, boldPaint)
                    canvas.drawText("Total", totalColX, y + 13f, boldPaint)
                    y += 20f

                    val pageBreakY = pageHeight - 135f
                    payload.items.forEachIndexed { idx, item ->
                        if (y + 18f > pageBreakY) {
                            canvas.drawText("${AppBrand.APP_NAME} | Page $pageNum", 40f, pageHeight - 30f, mutedPaint)
                            doc.finishPage(page)
                            pageNum++
                            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                            canvas = page.canvas
                            drawFrame()
                            // Repeat a compact document identity and item-column header on every continuation page.
                            canvas.drawText(business.name.take(34), 36f, 42f, titlePaint)
                            canvas.drawText("${payload.docTitle} #${payload.docNumber}  •  Continued", rightEdge - 220f, 42f, sectionPaint)
                            canvas.drawLine(36f, 50f, rightEdge, 50f, accentStroke)
                            y = 62f
                            canvas.drawRect(36f, y, rightEdge, y + 20f, lightBandPaint)
                            canvas.drawRect(36f, y, rightEdge, y + 20f, borderPaint)
                            canvas.drawText("#", 42f, y + 13f, boldPaint)
                            canvas.drawText("Item", 64f, y + 13f, boldPaint)
                            canvas.drawText("Qty", qtyColX, y + 13f, boldPaint)
                            canvas.drawText("Rate", rateColX, y + 13f, boldPaint)
                            canvas.drawText("Total", totalColX, y + 13f, boldPaint)
                            y += 20f
                        }
                        val name = (item["name"] as? String ?: "Item").take(if (isLandscape) 52 else 34)
                        val qty = (item["qty"] as? Number)?.toLong() ?: 1L
                        val price = (item["unitPriceMinor"] as? Number)?.toLong() ?: 0L
                        val net = (item["netLineMinor"] as? Number)?.toLong() ?: (qty * price)
                        canvas.drawRect(36f, y, rightEdge, y + 18f, borderPaint)
                        canvas.drawText("${idx + 1}", 42f, y + 12f, bodyPaint)
                        canvas.drawText(name, 64f, y + 12f, bodyPaint)
                        canvas.drawText(qty.toString(), qtyColX, y + 12f, bodyPaint)
                        canvas.drawText(MoneyFormatter.format(price, currency), rateColX, y + 12f, bodyPaint)
                        canvas.drawText(MoneyFormatter.format(net, currency), totalColX, y + 12f, boldPaint)
                        y += 18f
                    }

                    y += 12f
                    // Summary + Words + Bank
                    val bankInfo = business.invoiceBankDetails.ifBlank {
                        (bankAccounts.firstOrNull { it.isDefault } ?: bankAccounts.firstOrNull())?.let { b ->
                            "${b.bankName} | ${b.accountName} | A/C ${b.accountNumber}"
                        }.orEmpty()
                    }

                    val summaryLeft = rightEdge - 220f
                    canvas.drawRect(summaryLeft, y, rightEdge, y + 92f, borderPaint)
                    canvas.drawText(if (business.taxInclusivePricing) "Subtotal (incl. tax):" else "Subtotal:", summaryLeft + 8f, y + 16f, bodyPaint)
                    canvas.drawText(MoneyFormatter.format(payload.subtotalMinor, currency), summaryLeft + 112f, y + 16f, bodyPaint)
                    canvas.drawText("Discount:", summaryLeft + 8f, y + 31f, bodyPaint)
                    canvas.drawText("-${MoneyFormatter.format(payload.discountMinor, currency)}", summaryLeft + 112f, y + 31f, bodyPaint)
                    canvas.drawText("Tax/VAT (${if (business.taxInclusivePricing) "incl." else "added"}):", summaryLeft + 8f, y + 46f, bodyPaint)
                    canvas.drawText(MoneyFormatter.format(payload.taxMinor, currency), summaryLeft + 112f, y + 46f, bodyPaint)
                    canvas.drawText("Tax type: ${formatTaxRateSummary(business, payload)}", summaryLeft + 8f, y + 60f, mutedPaint)
                    canvas.drawText(if (business.taxInclusivePricing) "Included in prices" else "Added to prices", summaryLeft + 112f, y + 60f, mutedPaint)
                    canvas.drawRect(summaryLeft, y + 68f, rightEdge, y + 92f, accentPaint)
                    canvas.drawText("TOTAL:", summaryLeft + 8f, y + 84f, whiteSub.apply { isFakeBoldText = true })
                    canvas.drawText(MoneyFormatter.format(payload.totalMinor, currency), summaryLeft + 92f, y + 84f, whiteSub)

                    if (business.invoiceShowAmountInWords) {
                        val words = NumberToWordsConverter.toCurrencyWords(payload.totalMinor, currency)
                        canvas.drawText("Amount in Words:", 38f, y + 14f, sectionPaint)
                        canvas.drawText(words.take(48), 38f, y + 28f, boldPaint)
                        if (words.length > 48) canvas.drawText(words.drop(48).take(48), 38f, y + 40f, boldPaint)
                    }
                    if (bankInfo.isNotBlank()) {
                        canvas.drawText("Bank: ${bankInfo.take(46)}", 38f, y + 58f, mutedPaint)
                    }
                    y += 108f

                    // Compact QR + Terms + Signatory
                    if (business.showQrOnReceipt && y < (pageHeight - 88f)) {
                        val qrSize = 60f
                        canvas.drawRect(38f, y, 38f + qrSize, y + qrSize, borderPaint)
                        val matrix = CommerceIdentityEngine.encodeQrMatrix(payload.qrPayload)
                        val n = matrix.size
                        if (n > 0) {
                            val pad = 5f
                            val cell = (qrSize - pad * 2f) / n.toFloat()
                            for (r in 0 until n) {
                                for (c in 0 until n) {
                                    if (matrix[r][c]) {
                                        val x0 = 38f + pad + c * cell
                                        val y0 = y + pad + r * cell
                                        canvas.drawRect(x0, y0, x0 + cell + 0.35f, y0 + cell + 0.35f, qrDark)
                                    }
                                }
                            }
                        }
                        canvas.drawText("Verify: ${payload.upiCode}", 108f, y + 18f, boldPaint)
                        canvas.drawText("Terms: ${business.invoiceTermsAndConditions.take(42)}", 108f, y + 34f, mutedPaint)
                        val sigLeft = rightEdge - 160f
                        canvas.drawText("For ${business.name.take(24)}", sigLeft + 10f, y + 42f, mutedPaint)
                        canvas.drawLine(sigLeft, y + 48f, rightEdge - 4f, y + 48f, borderPaint)
                        canvas.drawText(business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" }.take(24), sigLeft + 10f, y + 60f, boldPaint)
                    }

                    canvas.drawText("${AppBrand.APP_NAME} | ${AppBrand.FOOTER_LINE} | Template: ${templateStyle.displayName}", 38f, pageHeight - 30f, mutedPaint)
                    canvas.drawText("Page $pageNum", rightEdge - 58f, pageHeight - 30f, mutedPaint)
                    doc.finishPage(page)

                    val baos = java.io.ByteArrayOutputStream()
                    doc.writeTo(baos)
                    baos.toByteArray()
                } finally {
                    runCatching { doc.close() }
                }
            }

            val bytes = pdfBytesResult.getOrElse { err ->
                if (err is IllegalStateException || err is UnsatisfiedLinkError) {
                    ReceiptAndExportHelper.buildMinimalPdfFallback(
                        title = "${business.name} — ${payload.docTitle} #${payload.docNumber}",
                        lines = listOf(
                            "Template: ${templateStyle.displayName}",
                            "Party: ${payload.customerName}",
                            "Subtotal: ${MoneyFormatter.format(payload.subtotalMinor, currency)}",
                            "Tax type: ${formatTaxRateSummary(business, payload)}",
                            "Tax pricing: ${if (business.taxInclusivePricing) "Inclusive (included in item prices)" else "Exclusive (added to item prices)"}",
                            "Tax: ${MoneyFormatter.format(payload.taxMinor, currency)}",
                            "Total: ${MoneyFormatter.format(payload.totalMinor, currency)}"
                        ),
                        qrContent = if (business.showQrOnReceipt) payload.qrPayload else null,
                        qrCaption = if (business.showQrOnReceipt) "UPI: ${payload.upiCode}" else null
                    )
                } else {
                    throw err
                }
            }

            val outStream = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val target = java.io.File(uri.path!!)
                target.parentFile?.mkdirs()
                target.outputStream()
            } else {
                context.contentResolver.openOutputStream(uri)
                    ?: error("Unable to open output stream for $uri")
            }
            outStream.use { it.write(bytes) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun formatTaxRateSummary(business: Business, payload: VyaparInvoiceRenderPayload): String {
        val taxKinds = payload.items.map { item ->
            val kind = (item["taxCalculationType"] as? String)?.uppercase(Locale.US)
            if (kind == "FIXED_AMOUNT") {
                val amount = ((item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                "Fixed amount (${MoneyFormatter.format(amount, business.currency.ifBlank { "TZS" })} per unit)"
            } else {
                val rate = ((item["taxRateBps"] as? Number)?.toLong() ?: business.taxRateBps).coerceAtLeast(0L)
                "Percentage (${String.format(Locale.US, "%.1f%%", rate / 100.0)})"
            }
        }.distinct()
        return taxKinds.ifEmpty {
            listOf("Percentage (${String.format(Locale.US, "%.1f%%", business.taxRateBps.coerceAtLeast(0L) / 100.0)})")
        }.joinToString(" + ")
    }

    private fun safeColorHex(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        return if (Regex("^#[0-9A-Fa-f]{6}$").matches(trimmed)) trimmed else fallback
    }

    private fun parseColorInt(hex: String): Int =
        runCatching { android.graphics.Color.parseColor(hex) }
            .getOrDefault(android.graphics.Color.rgb(29, 78, 216))

    private fun lineNetMinor(item: Map<String, Any>, quantity: Long, unitPriceMinor: Long, discountMinor: Long): Long {
        val explicit = (item["netLineMinor"] as? Number)?.toLong()
        if (explicit != null) return explicit.coerceAtLeast(0L)
        val calculated = BigInteger.valueOf(quantity)
            .multiply(BigInteger.valueOf(unitPriceMinor))
            .subtract(BigInteger.valueOf(discountMinor))
            .max(BigInteger.ZERO)
            .min(BigInteger.valueOf(Long.MAX_VALUE))
        return calculated.toLong()
    }

    private fun remainingBalanceMinor(totalMinor: Long, paidMinor: Long): Long =
        BigInteger.valueOf(totalMinor)
            .subtract(BigInteger.valueOf(paidMinor))
            .max(BigInteger.ZERO)
            .min(BigInteger.valueOf(Long.MAX_VALUE))
            .toLong()

    private fun safeAddMinor(left: Long, right: Long): Long =
        BigInteger.valueOf(left)
            .add(BigInteger.valueOf(right))
            .coerceIn(BigInteger.valueOf(Long.MIN_VALUE), BigInteger.valueOf(Long.MAX_VALUE))
            .toLong()

    private fun buildSafeLogoHtml(business: Business, thermal: Boolean): String {
        if (!business.showLogoOnReceipt) return ""
        // Only accept raw Base64 image data; never interpolate arbitrary stored text into an HTML attribute.
        val encoded = business.logoBase64.filterNot(Char::isWhitespace)
        if (encoded.isBlank() || encoded.length > 2_000_000 ||
            !Regex("^[A-Za-z0-9+/]*={0,2}$").matches(encoded) ||
            encoded.length % 4 != 0
        ) return ""
        val mime = if (encoded.startsWith("iVBOR")) "image/png" else "image/jpeg"
        val style = if (thermal) {
            "width:42px;height:42px;object-fit:contain;border-radius:6px;display:block;margin:0 auto 6px;border:1px solid #E2E8F0;background:#FFFFFF;padding:2px;"
        } else {
            "width:42px;height:42px;object-fit:contain;border-radius:6px;background:#FFFFFF;padding:2px;border:1px solid #E2E8F0;"
        }
        return """<img src="data:$mime;base64,$encoded" style="$style" alt="Logo" />"""
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace(34.toChar(), "&quot;")
            .replace(39.toChar(), "&#39;")
}
