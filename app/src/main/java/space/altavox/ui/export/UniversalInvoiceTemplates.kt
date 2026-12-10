package space.altavox.ui.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Base64
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument
import space.altavox.ui.components.BusinessLogoUtils
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.Locale
import org.json.JSONObject

enum class InvoiceTemplateCategory(val label: String, val swLabel: String) {
    PROFESSIONAL("Professional", "Kitaalamu"),
    TAX_FOCUSED("Tax & Ledger", "Kodi na Rejesta"),
    PREMIUM("Premium", "Bora Zaidi"),
    MINIMAL("Minimal", "Rahisi")
}

enum class UniversalInvoiceTemplateStyle(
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
    CORPORATE_CLASSIC(
        code = "CORPORATE_CLASSIC",
        displayName = "Corporate Classic",
        swahiliName = "Ankara ya Shirika",
        description = "Clean slate header rule, balanced metadata & structured corporate grid",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#1E3A8A",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    PREMIUM_GRADIENT(
        code = "PREMIUM_GRADIENT",
        displayName = "Premium Gradient",
        swahiliName = "Ankara ya Kisasa (Gradient)",
        description = "Rich dual-tone gradient banner with executive summary cards",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#2563EB",
        category = InvoiceTemplateCategory.PREMIUM
    ),
    EXECUTIVE_DARK(
        code = "EXECUTIVE_DARK",
        displayName = "Executive Dark Header",
        swahiliName = "Ankara ya Kiongozi (Dark)",
        description = "High-contrast obsidian header paired with crisp tabular item ledger",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#0F172A",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    TEAL_WAVE(
        code = "TEAL_WAVE",
        displayName = "Teal Wave Modern",
        swahiliName = "Ankara ya Wimbi la Kijani",
        description = "Soft teal-tinted header accent with zebra-striped line items",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#0D9488",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    PREMIUM_GOLD(
        code = "PREMIUM_GOLD",
        displayName = "Premium Gold Luxury",
        swahiliName = "Ankara ya Dhahabu (Premium)",
        description = "Warm cream & brushed gold header framing for signature invoices",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#A66B16",
        category = InvoiceTemplateCategory.PREMIUM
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
        category = InvoiceTemplateCategory.TAX_FOCUSED
    ),
    TALLY_DOUBLE_BORDER(
        code = "TALLY_DOUBLE_BORDER",
        displayName = "Double-Border Tally",
        swahiliName = "Ankara ya Jumla (Double Frame)",
        description = "Traditional double-ruled wholesale ledger layout with party balance",
        paperLabel = "A4 / PDF",
        defaultAccentHex = "#047857",
        category = InvoiceTemplateCategory.TAX_FOCUSED
    ),
    LANDSCAPE_A5(
        code = "LANDSCAPE_A5",
        displayName = "Compact Landscape A5",
        swahiliName = "A5 ya Upana",
        description = "Compact A5 landscape invoice for short item lists and counter dispatch",
        paperLabel = "A5 Wide",
        defaultAccentHex = "#315B72",
        category = InvoiceTemplateCategory.PROFESSIONAL
    ),
    TAX_SPLIT(
        code = "TAX_SPLIT",
        displayName = "Dual Tax Ledger",
        swahiliName = "Kodi ya Sehemu Mbili",
        description = "Separate Tax 1 and Tax 2 lines with a clean tax reconciliation block",
        paperLabel = "A4 Tax",
        defaultAccentHex = "#285C55",
        category = InvoiceTemplateCategory.TAX_FOCUSED
    ),
    TAX_REGISTER(
        code = "TAX_REGISTER",
        displayName = "Taxable Value Register",
        swahiliName = "Rejesta ya Kodi",
        description = "Item-level taxable amount column and structured tax summary",
        paperLabel = "A4 Tax",
        defaultAccentHex = "#48566A",
        category = InvoiceTemplateCategory.TAX_FOCUSED
    ),
    PREMIUM_ACK(
        code = "PREMIUM_ACK",
        displayName = "Signature & Acknowledgement",
        swahiliName = "Sahihi na Uthibitisho",
        description = "Premium header band with a detachable customer acknowledgement panel",
        paperLabel = "A4 Premium",
        defaultAccentHex = "#765A2B",
        category = InvoiceTemplateCategory.PREMIUM
    ),
    THERMAL_58MM(
        code = "THERMAL_58MM",
        displayName = "Counter Receipt 58",
        swahiliName = "Risiti ya Kaunta 58",
        description = "Narrow monochrome receipt layout optimised for 58mm paper",
        paperLabel = "58mm Roll",
        defaultAccentHex = "#202A33",
        category = InvoiceTemplateCategory.MINIMAL
    );

    companion object {
        fun fromCode(code: String?): UniversalInvoiceTemplateStyle =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MODERN_ACCENT
    }
}

data class InvoiceAccentColorPreset(val hex: String, val label: String)

val INVOICE_ACCENT_PRESETS = listOf(
    InvoiceAccentColorPreset("#1D4ED8", "Royal Blue"),
    InvoiceAccentColorPreset("#2563EB", "Cobalt"),
    InvoiceAccentColorPreset("#047857", "Emerald"),
    InvoiceAccentColorPreset("#0D9488", "Teal"),
    InvoiceAccentColorPreset("#059669", "Mint"),
    InvoiceAccentColorPreset("#A66B16", "Gold"),
    InvoiceAccentColorPreset("#B45309", "Amber"),
    InvoiceAccentColorPreset("#B91C1C", "Crimson"),
    InvoiceAccentColorPreset("#DB2777", "Rose"),
    InvoiceAccentColorPreset("#4338CA", "Indigo"),
    InvoiceAccentColorPreset("#7C3AED", "Violet"),
    InvoiceAccentColorPreset("#0F172A", "Obsidian")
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
    private val thousands = BigInteger.valueOf(1_000L)
    private val scaleNames = listOf(
        BigInteger.TEN.pow(18) to "Quintillion",
        BigInteger.TEN.pow(15) to "Quadrillion",
        BigInteger.TEN.pow(12) to "Trillion",
        BigInteger.TEN.pow(9) to "Billion",
        BigInteger.TEN.pow(6) to "Million",
        BigInteger.TEN.pow(3) to "Thousand"
    )

    fun toCurrencyWords(amountMinor: Long, currency: String): String {
        val signedBig = BigInteger.valueOf(amountMinor)
        val absBig = signedBig.abs()
        val isTwoDec = MoneyFormatter.isTwoDecimalCurrency(currency)
        val hundred = BigInteger.valueOf(100L)
        val whole = if (isTwoDec) absBig.divide(hundred) else absBig
        val frac = if (isTwoDec) absBig.remainder(hundred).toInt() else 0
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
        val wholeWords = if (whole == BigInteger.ZERO) "Zero" else convertBigInt(whole)
        val prefix = if (amountMinor < 0L) "Minus " else ""
        return if (frac > 0) {
            "$prefix$wholeWords $unitLabel and ${convertUnderThousand(frac)} Cents Only"
        } else {
            "$prefix$wholeWords $unitLabel Only"
        }
    }

    private fun convertBigInt(n: BigInteger): String {
        if (n == BigInteger.ZERO) return ""
        if (n < thousands) return convertUnderThousand(n.toInt())
        for ((divisor, label) in scaleNames) {
            if (n >= divisor) {
                val (q, r) = n.divideAndRemainder(divisor)
                val head = "${convertBigInt(q)} $label"
                return if (r == BigInteger.ZERO) head else "$head ${convertBigInt(r)}"
            }
        }
        return convertUnderThousand(n.toInt())
    }

    private fun convertUnderThousand(n: Int): String {
        if (n < 20) return ones[n]
        if (n < 100) {
            val t = tens[n / 10]
            val r = n % 10
            return if (r == 0) t else "$t ${ones[r]}"
        }
        val rem = n % 100
        return "${ones[n / 100]} Hundred" + if (rem > 0) " ${convertUnderThousand(rem)}" else ""
    }
}

data class UniversalInvoiceRenderPayload(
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
    val idempotencyRef: String,
    val taxEnabled: Boolean = true,
    val repeatVisitCouponCode: String = ""
)

object UniversalInvoiceTemplateEngine {

    private val maxLongBig = BigInteger.valueOf(Long.MAX_VALUE)

    fun fromSale(
        business: Business,
        sale: Sale,
        customer: Customer? = null
    ): UniversalInvoiceRenderPayload {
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
        return UniversalInvoiceRenderPayload(
            docTitle = docTitle,
            docNumber = sale.receiptNumber,
            status = sale.status,
            dateText = MoneyFormatter.formatTimestamp(sale.createdAt, business.timezone, business.dateFormat),
            validUntilText = "",
            deliveryAddress = "",
            vehicleNumber = "",
            cashierOrActor = sale.cashierName,
            customerName = sale.customerName.ifBlank { "Walk-in Customer" },
            customerPhone = sale.customerPhone.ifBlank { customer?.phone.orEmpty() },
            customerOutstandingMinor = customer?.outstandingBalanceMinor,
            paymentSummary = sale.paymentSummary,
            subtotalMinor = sale.subtotalMinor,
            discountMinor = sale.discountMinor,
            taxMinor = sale.taxMinor,
            taxEnabled = sale.taxEnabled,
            totalMinor = sale.totalMinor,
            paidMinor = sale.paidMinor,
            balanceMinor = sale.balanceMinor,
            items = sale.items,
            notes = sale.notes,
            qrPayload = CommerceIdentityEngine.buildReceiptVerificationPayload(sale, currency),
            upiCode = upiCode,
            idempotencyRef = sale.idempotencyKey.take(14),
            repeatVisitCouponCode = sale.repeatVisitCouponCode
        )
    }

    fun fromSaleDocument(
        business: Business,
        doc: SaleDocument,
        customer: Customer? = null
    ): UniversalInvoiceRenderPayload {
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
        val safeBalance = BigInteger.valueOf(doc.totalMinor)
            .subtract(BigInteger.valueOf(doc.advancePaidMinor))
            .max(BigInteger.ZERO)
            .min(maxLongBig)
            .toLong()
        return UniversalInvoiceRenderPayload(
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
            balanceMinor = safeBalance,
            items = doc.items,
            notes = doc.notes,
            qrPayload = "UPOS|DOC|${doc.docNumber}|${doc.totalMinor}|${business.currency}",
            upiCode = upiCode,
            idempotencyRef = doc.id.take(14)
        )
    }

    private fun readInvoicePrintOptions(business: Business): JSONObject =
        runCatching {
            business.invoicePrintSettingsJson.takeIf { it.isNotBlank() }?.let(::JSONObject)
        }.getOrNull() ?: JSONObject()

    fun buildStyledHtml(
        business: Business,
        branch: Branch?,
        payload: UniversalInvoiceRenderPayload,
        overrideStyle: UniversalInvoiceTemplateStyle? = null,
        bankAccounts: List<BankAccount> = emptyList()
    ): String {
        val style = overrideStyle ?: UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle)
        val printOptions = readInvoicePrintOptions(business)
        if (style == UniversalInvoiceTemplateStyle.THERMAL_80MM || style == UniversalInvoiceTemplateStyle.THERMAL_58MM) {
            val thermalBusiness = if (style == UniversalInvoiceTemplateStyle.THERMAL_58MM) business.copy(printerWidthMm = 58L) else business
            return buildThermalHtml(thermalBusiness, branch, payload)
        }

        val showAddress = printOptions.optBoolean("showAddress", true); val showEmail = printOptions.optBoolean("showEmail", true); val showPhone = printOptions.optBoolean("showPhone", true); val showTaxId = printOptions.optBoolean("showTaxId", true); val showSerial = printOptions.optBoolean("showSerial", true); val showItemTax = printOptions.optBoolean("showItemTax", true); val showItemDiscount = printOptions.optBoolean("showItemDiscount", true); val showReceived = printOptions.optBoolean("showReceived", true); val showBalance = printOptions.optBoolean("showBalance", true); val showPaymentMode = printOptions.optBoolean("showPaymentMode", true); val repeatHeader = printOptions.optBoolean("repeatHeader", true); val showPageNumbers = printOptions.optBoolean("pageNumbers", true); val showAcknowledgement = printOptions.optBoolean("acknowledgement", false)
        val currency = business.currency.ifBlank { "TZS" }
        val accent = safeColorHex(business.invoiceAccentColorHex, style.defaultAccentHex)
        val pageRuleCss = when (style) {
            UniversalInvoiceTemplateStyle.LANDSCAPE_PRO -> "@page { size: A4 landscape; margin: 10mm; }"
            UniversalInvoiceTemplateStyle.LANDSCAPE_A5 -> "@page { size: A5 landscape; margin: 7mm; }"
            UniversalInvoiceTemplateStyle.COMPACT_HALF_PAGE -> "@page { size: A5 portrait; margin: 8mm; }"
            else -> "@page { size: A4 portrait; margin: 10mm; }"
        }
        val maxWidth = when (style) {
            UniversalInvoiceTemplateStyle.COMPACT_HALF_PAGE -> "540px"
            UniversalInvoiceTemplateStyle.LANDSCAPE_PRO -> "980px"
            UniversalInvoiceTemplateStyle.LANDSCAPE_A5 -> "760px"
            else -> "780px"
        }
        val outerBorderCss = when (style) {
            UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> "border: 4px double $accent; padding: 14px;"
            UniversalInvoiceTemplateStyle.CLASSIC_GST -> "border: 1.5px solid #334155; padding: 14px;"
            UniversalInvoiceTemplateStyle.MINIMAL_ELEGANT -> "border-top: 3px solid $accent; padding: 18px;"
            UniversalInvoiceTemplateStyle.EXECUTIVE_SIDEBAR -> "border: 1px solid #CBD5E1; border-left: 12px solid $accent; border-radius: 6px; padding: 16px;"
            UniversalInvoiceTemplateStyle.LANDSCAPE_PRO -> "border: 1px solid #CBD5E1; border-top: 6px solid $accent; border-radius: 6px; padding: 16px;"
            UniversalInvoiceTemplateStyle.LANDSCAPE_A5 -> "border: 1px solid #CBD5E1; border-top: 4px solid $accent; padding: 12px;"
            UniversalInvoiceTemplateStyle.PREMIUM_ACK -> "border: 2px solid $accent; background: #FFFEFA; padding: 18px;"
            UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC -> "border: 1px solid #CBD5E1; border-top: 4px solid $accent; border-radius: 4px; padding: 16px;"
            UniversalInvoiceTemplateStyle.PREMIUM_GOLD -> "border: 1.5px solid $accent; background: #FFFDF7; border-radius: 4px; padding: 16px;"
            else -> "border: 1px solid #CBD5E1; border-radius: 8px; overflow: hidden;"
        }

        val printCss = buildString { if (!showAddress) append(".business-address{display:none!important;}"); if (!showEmail) append(".business-email{display:none!important;}"); if (!showPhone) append(".business-phone{display:none!important;}"); if (!showTaxId) append(".business-tax-id{display:none!important;}"); if (!showSerial) append(".col-serial{display:none!important;}"); if (!showItemTax) append(".col-tax{display:none!important;}"); if (!showItemDiscount) append(".col-discount{display:none!important;}"); if (!showReceived) append(".paid-row{display:none!important;}"); if (!showBalance) append(".balance-row{display:none!important;}"); if (!showPaymentMode) append(".payment-row{display:none!important;}"); if (!repeatHeader) append("table.items thead{display:table-row-group;}"); if (!showPageNumbers) append(".page-number{display:none!important;}"); else append(".page-number-value:before{content:counter(page);}"); if (showAcknowledgement) append(".acknowledgement{display:block!important;}") }
        val logoHtml = buildSafeLogoImgHtml(
            business = business,
            inlineStyle = "width:44px;height:44px;object-fit:cover;border-radius:50%;background:#FFFFFF;border:1px solid #CBD5E1;"
        )
        val typeCategoryLabel = buildBusinessTypeCategoryLabel(business)
        val signatureImgHtml = buildSafeSignatureImgHtml(
            business = business,
            inlineStyle = "max-width:160px;max-height:52px;object-fit:contain;display:block;margin:0 auto 4px;background:#FFFFFF;padding:2px;border-radius:4px;"
        )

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
            CommerceIdentityEngine.encodeQrSvg(
                payload.qrPayload,
                modulePx = qrModulePx,
                quietZoneModules = 1,
                logoBase64 = business.logoBase64.takeIf { business.showLogoOnQr }
            )
        } else ""

        val taxedItems = payload.items.filter { item ->
            payload.taxEnabled && (item["taxEnabled"] as? Boolean ?: true)
        }
        val hasFixedTaxItems = taxedItems.any { item ->
            val typeStr = (item["taxCalculationType"] as? String).orEmpty()
            val fixedPerUnit = (item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L
            typeStr.equals("FIXED_AMOUNT", ignoreCase = true) || fixedPerUnit > 0L
        }

        val itemRowsHtml = payload.items.mapIndexed { idx, item ->
            val name = escapeHtml(item["name"] as? String ?: "Item")
            val sku = escapeHtml((item["sku"] as? String).orEmpty())
            val qty = ((item["qty"] as? Number)?.toLong() ?: 1L).coerceAtLeast(0L)
            val price = ((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val disc = ((item["lineDiscountMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val taxRate = (item["taxRateBps"] as? Number)?.toLong() ?: business.taxRateBps
            val isFixedLine = (item["taxCalculationType"] as? String).equals("FIXED_AMOUNT", ignoreCase = true) ||
                ((item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L) > 0L
            val fixedPerUnit = ((item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)

            val net = (item["netLineMinor"] as? Number)?.toLong() ?: computeSaturatedLineNet(qty, price, disc)
            val taxableValue = if (business.taxInclusivePricing && taxRate > 0L) BigDecimal.valueOf(net).multiply(BigDecimal.valueOf(10_000L)).divide(BigDecimal.valueOf(10_000L + taxRate), 0, RoundingMode.HALF_UP).toBigInteger().let(::clampLong) else net
            val taxableCell = if (style == UniversalInvoiceTemplateStyle.TAX_REGISTER) "<td style=\"text-align:right;\">${MoneyFormatter.format(taxableValue, currency)}</td>" else ""
            val zebra = if ((style == UniversalInvoiceTemplateStyle.MODERN_ACCENT || style == UniversalInvoiceTemplateStyle.TEAL_WAVE) && idx % 2 == 1) {
                "background:#F8FAFC;"
            } else ""
            val skuSub = if (sku.isNotBlank()) "<div style='font-size:10px;color:#64748B;'>SKU: $sku</div>" else ""
            val itemTaxEnabled = payload.taxEnabled && (item["taxEnabled"] as? Boolean ?: true)
            val taxCell = when {
                !itemTaxEnabled -> "No tax"
                isFixedLine -> "Fixed ${MoneyFormatter.format(fixedPerUnit, currency)}/unit"
                business.taxInclusivePricing -> "${String.format(Locale.US, "%.1f%%", taxRate / 100.0)} included"
                else -> String.format(Locale.US, "%.1f%%", taxRate / 100.0)
            }
            """
            <tr style="$zebra">
              <td class="col-serial" style="text-align:center;">${idx + 1}</td>
              <td><strong>$name</strong>$skuSub</td>
              <td style="text-align:right;">$qty</td>
              <td style="text-align:right;">${MoneyFormatter.format(price, currency)}</td>
              <td class="col-discount" style="text-align:right;">${if (disc > 0L) MoneyFormatter.format(disc, currency) else "-"}</td>
              <td class="col-tax" style="text-align:right;">$taxCell</td>
              $taxableCell
              <td style="text-align:right;font-weight:600;">${MoneyFormatter.format(net, currency)}</td>
            </tr>
            """.trimIndent()
        }.joinToString("")

        // Tax slab aggregation using BigInteger to prevent Long overflow
        val percentageSlabs = linkedMapOf<Long, Pair<BigInteger, BigInteger>>()
        var fixedTaxTotalBig = BigInteger.ZERO
        var fixedTaxableBig = BigInteger.ZERO
        taxedItems.forEach { item ->
            val qty = ((item["qty"] as? Number)?.toLong() ?: 1L).coerceAtLeast(0L)
            val price = ((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val disc = ((item["lineDiscountMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val net = (item["netLineMinor"] as? Number)?.toLong() ?: computeSaturatedLineNet(qty, price, disc)
            val isFixedLine = (item["taxCalculationType"] as? String).equals("FIXED_AMOUNT", ignoreCase = true) ||
                ((item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L) > 0L

            if (isFixedLine) {
                val fixedPerUnit = ((item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val lineTax = BigInteger.valueOf(qty).multiply(BigInteger.valueOf(fixedPerUnit))
                fixedTaxableBig = fixedTaxableBig.add(BigInteger.valueOf(net))
                fixedTaxTotalBig = fixedTaxTotalBig.add(lineTax)
            } else {
                val bps = (item["taxRateBps"] as? Number)?.toLong() ?: business.taxRateBps
                val netDec = BigDecimal.valueOf(net)
                val (taxableAmt, taxAmt) = if (business.taxInclusivePricing && bps > 0L) {
                    val taxable = netDec
                        .multiply(BigDecimal.valueOf(10_000L))
                        .divide(BigDecimal.valueOf(10_000L + bps), 0, RoundingMode.HALF_UP)
                        .toBigInteger()
                    val tax = BigInteger.valueOf(net).subtract(taxable).max(BigInteger.ZERO)
                    taxable to tax
                } else {
                    val tax = netDec
                        .multiply(BigDecimal.valueOf(bps))
                        .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
                        .toBigInteger()
                    BigInteger.valueOf(net) to tax
                }
                val cur = percentageSlabs[bps] ?: (BigInteger.ZERO to BigInteger.ZERO)
                percentageSlabs[bps] = cur.first.add(taxableAmt) to cur.second.add(taxAmt)
            }
        }

        val taxModeText = when {
            !payload.taxEnabled -> "Tax disabled for this sale"
            hasFixedTaxItems -> "Tax type: Fixed amount ($currency per unit)"
            business.taxInclusivePricing -> "Tax type: Percentage-based tax • Inclusive (included in item prices)"
            else -> "Tax type: Percentage-based tax • Exclusive (added to item prices)"
        }

        val taxTableHtml = if (business.invoiceShowTaxTable && (percentageSlabs.isNotEmpty() || fixedTaxTotalBig > BigInteger.ZERO)) {
            val slabRows = buildString {
                if (fixedTaxTotalBig > BigInteger.ZERO) {
                    append(
                        "<tr><td>Fixed $currency levy (per unit)</td>" +
                            "<td style='text-align:right;'>${MoneyFormatter.format(clampLong(fixedTaxableBig), currency)}</td>" +
                            "<td style='text-align:right;'>${MoneyFormatter.format(clampLong(fixedTaxTotalBig), currency)}</td></tr>"
                    )
                }
                percentageSlabs.entries.forEach { (bps, pair) ->
                    val rateLabel = String.format(Locale.US, "%.1f%%", bps / 100.0)
                    if (style == UniversalInvoiceTemplateStyle.TAX_SPLIT) {
                        val taxOne = pair.second.divide(BigInteger.valueOf(2L))
                        val taxTwo = pair.second.subtract(taxOne)
                        listOf("Tax 1" to taxOne, "Tax 2" to taxTwo).forEach { (label, amount) ->
                            append("<tr><td>$label ($rateLabel)</td>" +
                                "<td style='text-align:right;'>${MoneyFormatter.format(clampLong(pair.first), currency)}</td>" +
                                "<td style='text-align:right;'>${MoneyFormatter.format(clampLong(amount), currency)}</td></tr>")
                        }
                    } else {
                        append("<tr><td>VAT / Tax $rateLabel</td>" +
                            "<td style='text-align:right;'>${MoneyFormatter.format(clampLong(pair.first), currency)}</td>" +
                            "<td style='text-align:right;'>${MoneyFormatter.format(clampLong(pair.second), currency)}</td></tr>")
                    }
                }
            }
            """
            <div style="margin-top:10px;">
              <div style="font-size:11px;font-weight:700;color:$accent;margin-bottom:4px;">TAX / VAT BREAKDOWN</div>
              <div style="font-size:10px;color:#475569;margin-bottom:4px;">${escapeHtml(taxModeText)}</div>
              <table class="mini-tbl">
                <tr><th>Rate Slab</th><th style='text-align:right;'>Taxable Value</th><th style='text-align:right;'>Tax Amount</th></tr>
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

        val headerHtml = when (style) {
            UniversalInvoiceTemplateStyle.MODERN_ACCENT,
            UniversalInvoiceTemplateStyle.PREMIUM_GRADIENT,
            UniversalInvoiceTemplateStyle.PREMIUM_ACK,
            UniversalInvoiceTemplateStyle.EXECUTIVE_DARK -> {
                val bannerBg = when (style) {
                    UniversalInvoiceTemplateStyle.PREMIUM_GRADIENT -> "linear-gradient(135deg, $accent, #0F172A)"
                    UniversalInvoiceTemplateStyle.EXECUTIVE_DARK -> "#0F172A"
                    else -> accent
                }
                """
                <div style="background:$bannerBg;color:#FFFFFF;padding:14px 18px;display:flex;justify-content:space-between;align-items:center;">
                  <div style="display:flex;align-items:center;gap:12px;">
                    $logoHtml
                    <div>
                      <div style="font-size:18px;font-weight:700;">${escapeHtml(business.name)}</div>
                      ${if (typeCategoryLabel.isNotBlank()) "<div style=\"font-size:10px;opacity:0.9;margin-bottom:2px;\">${escapeHtml(typeCategoryLabel)}</div>" else ""}
                      <div class="business-address" style="font-size:11px;opacity:0.9;">${escapeHtml(branch?.name ?: "")} ${if (business.address.isNotBlank()) "&bull; ${escapeHtml(business.address)}" else ""}</div>
                      <div style="font-size:10px;opacity:0.85;"><span class="business-phone">Tel: ${escapeHtml(business.phone)}</span><span class="business-email"> | ${escapeHtml(business.email)}</span><span class="business-tax-id"> | TIN: ${escapeHtml(business.tinNumber)} | VRN: ${escapeHtml(business.vatNumber)}</span></div>
                    </div>
                  </div>
                  <div style="text-align:right;">
                    <div style="font-size:15px;font-weight:700;letter-spacing:0.6px;">${escapeHtml(payload.docTitle)}</div>
                    <div style="font-size:13px;font-weight:600;">#${escapeHtml(payload.docNumber)}</div>
                    <div style="font-size:10px;opacity:0.9;">${escapeHtml(payload.dateText)}</div>
                  </div>
                </div>
                """.trimIndent()
            }
            UniversalInvoiceTemplateStyle.TEAL_WAVE -> {
                """
                <div style="background:${accent}14;border-bottom:2.5px solid $accent;padding:12px 16px;display:flex;justify-content:space-between;align-items:center;">
                  <div style="display:flex;align-items:center;gap:10px;">
                    $logoHtml
                    <div>
                      <div style="font-size:18px;font-weight:700;color:$accent;">${escapeHtml(business.name)}</div>
                      ${if (typeCategoryLabel.isNotBlank()) "<div style=\"font-size:10px;color:#475569;margin-bottom:2px;\">${escapeHtml(typeCategoryLabel)}</div>" else ""}
                      <div class="business-address" style="font-size:11px;color:#334155;">${escapeHtml(branch?.name ?: "")} | ${escapeHtml(business.address)}</div>
                      <div style="font-size:10px;color:#475569;"><span class="business-phone">Tel: ${escapeHtml(business.phone)}</span><span class="business-email"> | ${escapeHtml(business.email)}</span><span class="business-tax-id"> | TIN: ${escapeHtml(business.tinNumber)} | VAT: ${escapeHtml(business.vatNumber)}</span></div>
                    </div>
                  </div>
                  <div style="text-align:right;">
                    <div style="font-size:15px;font-weight:700;color:$accent;">${escapeHtml(payload.docTitle)}</div>
                    <div style="font-size:13px;font-weight:600;">#${escapeHtml(payload.docNumber)}</div>
                    <div style="font-size:10px;color:#475569;">Date: ${escapeHtml(payload.dateText)}</div>
                  </div>
                </div>
                """.trimIndent()
            }
            else -> {
                """
                <div style="border-bottom:2px solid $accent;padding-bottom:10px;margin-bottom:10px;display:flex;justify-content:space-between;align-items:center;">
                  <div style="display:flex;align-items:center;gap:10px;">
                    $logoHtml
                    <div>
                      <div style="font-size:18px;font-weight:700;color:$accent;">${escapeHtml(business.name)}</div>
                      ${if (typeCategoryLabel.isNotBlank()) "<div style=\"font-size:10px;color:#475569;margin-bottom:2px;\">${escapeHtml(typeCategoryLabel)}</div>" else ""}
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
        }

        val usesFullBanner = style == UniversalInvoiceTemplateStyle.PREMIUM_ACK || style == UniversalInvoiceTemplateStyle.MODERN_ACCENT ||
            style == UniversalInvoiceTemplateStyle.PREMIUM_GRADIENT ||
            style == UniversalInvoiceTemplateStyle.EXECUTIVE_DARK ||
            style == UniversalInvoiceTemplateStyle.TEAL_WAVE
        val bodyPad = if (usesFullBanner) "padding:14px 18px;" else ""
        val termsText = business.invoiceTermsAndConditions.ifBlank { business.receiptFooter }
        val sigLabel = business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" }
        val subtotalLabel = if (payload.taxEnabled && !hasFixedTaxItems && business.taxInclusivePricing) "Subtotal (tax inclusive)" else "Subtotal"
        val taxTotalLabel = when {
            !payload.taxEnabled -> "Tax / VAT (off)"
            hasFixedTaxItems -> "Tax / Fixed Levy"
            business.taxInclusivePricing -> "Tax / VAT (included)"
            else -> "Tax / VAT (added)"
        }

        return """
            <html><head><style>
              $pageRuleCss
              $printCss
              body { font-family: 'Helvetica Neue', Arial, sans-serif; color: #0F172A; margin: 0 auto; max-width: $maxWidth; padding: 12px; font-size: 12px; }
              .frame { $outerBorderCss background: #FFFFFF; }
              .grid-2 { display: flex; gap: 10px; margin-bottom: 10px; }
              .box { flex: 1; border: 1px solid #CBD5E1; border-radius: 5px; padding: 8px 10px; font-size: 11px; line-height: 1.45; }
              .box-title { font-size: 10px; font-weight: 700; color: $accent; text-transform: uppercase; margin-bottom: 4px; }
              table.items { width: 100%; border-collapse: collapse; font-size: 11px; margin-top: 6px; }
              table.items thead { display: table-header-group; } table.items tr { break-inside: avoid; page-break-inside: avoid; }
              table.items th { background: ${accent}18; color: #0F172A; border: 1px solid #CBD5E1; padding: 6px 5px; text-align: left; font-weight: 700; }
              table.items td { border: 1px solid #E2E8F0; padding: 6px 5px; vertical-align: top; }
              table.mini-tbl { width: 100%; border-collapse: collapse; font-size: 10px; }
              table.mini-tbl th, table.mini-tbl td { border: 1px solid #E2E8F0; padding: 4px 6px; text-align: left; }
              .split-bottom { display: flex; gap: 12px; margin-top: 12px; align-items: flex-start; }
              .totals-card { width: 265px; border: 1px solid #CBD5E1; border-radius: 6px; padding: 8px 10px; font-size: 11px; }
              .tot-row { display: flex; justify-content: space-between; padding: 3px 0; }
              .tot-grand { display: flex; justify-content: space-between; padding: 6px 8px; margin-top: 4px; background: $accent; color: #FFFFFF; font-weight: 700; font-size: 13px; border-radius: 4px; }
              .words-box { background: #F8FAFC; border: 1px dashed #CBD5E1; border-radius: 5px; padding: 7px 10px; margin-top: 10px; font-size: 11px; }
              .footer-grid { display: flex; justify-content: space-between; align-items: flex-end; gap: 10px; margin-top: 12px; padding-top: 10px; border-top: 1px solid #E2E8F0; }
              .sig-box { text-align: center; min-width: 156px; font-size: 10px; font-weight: 600; color: #334155; }
              .sig-line { border-top: 1px solid #475569; padding-top: 4px; margin-top: 4px; }
              .qr-wrap { display: flex; align-items: center; gap: 8px; border: 1px solid #E2E8F0; border-radius: 6px; padding: 5px 8px; }
            </style></head><body>
              <div class="frame">
                $headerHtml
                <div style="$bodyPad">
                  ${if (business.receiptHeaderNote.isNotBlank()) "<div style='font-size:11px;color:#475569;font-style:italic;margin-bottom:8px;'>${escapeHtml(business.receiptHeaderNote)}</div>" else ""}
                  <div class="grid-2">
                    <div class="box">
                      <div class="box-title">Bill To / Party Details</div>
                      <div><strong>${escapeHtml(payload.customerName)}</strong></div>
  ${if (payload.customerPhone.isNotBlank()) "<div>Simu / Phone: ${escapeHtml(payload.customerPhone)}</div>" else ""}
  ${if (payload.repeatVisitCouponCode.isNotBlank()) "<div><strong>Kuponi ya ziara inayofuata / Repeat-visit coupon: ${escapeHtml(payload.repeatVisitCouponCode)}</strong></div>" else ""}
  ${if (payload.deliveryAddress.isNotBlank()) "<div>Ship To: ${escapeHtml(payload.deliveryAddress)}</div>" else ""}

                      $partyBalanceHtml
                    </div>
                    <div class="box">
                      <div class="box-title">Document & Dispatch Metadata</div>
                      <div>Invoice / Doc #: <strong>${escapeHtml(payload.docNumber)}</strong></div>
                      <div class="payment-row">Payment / Mode: ${escapeHtml(payload.paymentSummary)}</div>
                      ${if (payload.cashierOrActor.isNotBlank()) "<div>Cashier: ${escapeHtml(payload.cashierOrActor)}</div>" else ""}
                      ${if (payload.validUntilText.isNotBlank()) "<div>Valid Until: ${escapeHtml(payload.validUntilText)}</div>" else ""}
                      ${if (payload.vehicleNumber.isNotBlank()) "<div>Vehicle / Waybill: ${escapeHtml(payload.vehicleNumber)}</div>" else ""}
                    </div>
                  </div>

                  <table class="items">
                    <thead>
                      <tr>
                        <th class="col-serial" style="width:28px;text-align:center;">#</th>
                        <th>Item / Description</th>
                        <th style="text-align:right;width:44px;">Qty</th>
                        <th style="text-align:right;">Rate</th>
                        <th class="col-discount" style="text-align:right;">Disc</th>
                        <th class="col-tax" style="text-align:right;">Tax</th>${if (style == UniversalInvoiceTemplateStyle.TAX_REGISTER) "<th style='text-align:right;'>Taxable Value</th>" else ""}
                        <th style="text-align:right;">Amount</th>
                      </tr>
                    </thead>
                    <tbody>
                      $itemRowsHtml
                    </tbody>
                  </table>

                  <div class="split-bottom">
                    <div style="flex:1;">
                      $amountInWordsHtml
                      $taxTableHtml
                      ${if (bankText.isNotBlank()) "<div class='words-box' style='margin-top:8px;'><strong style='color:$accent;'>Bank / Payment Details:</strong><br/>${escapeHtml(bankText)}</div>" else ""}
                    </div>
                    <div class="totals-card">
                      <div class="tot-row"><span>$subtotalLabel</span><span>${MoneyFormatter.format(payload.subtotalMinor, currency)}</span></div>
                      ${if (payload.discountMinor > 0L) "<div class='tot-row'><span>Discount</span><span>-${MoneyFormatter.format(payload.discountMinor, currency)}</span></div>" else ""}
                      <div class="tot-row"><span>$taxTotalLabel</span><span>${MoneyFormatter.format(payload.taxMinor, currency)}</span></div>
                      <div style="font-size:9px;color:#64748B;margin-top:2px;">${escapeHtml(taxModeText)}</div>
                      <div class="tot-grand"><span>TOTAL</span><span>${MoneyFormatter.format(payload.totalMinor, currency)}</span></div>
                      <div class="tot-row paid-row" style="margin-top:4px;"><span>Paid</span><span>${MoneyFormatter.format(payload.paidMinor, currency)}</span></div>
                      <div class="tot-row balance-row"><span>Balance</span><span>${MoneyFormatter.format(payload.balanceMinor, currency)}</span></div>
                    </div>
                  </div>

                  ${if (payload.notes.isNotBlank()) "<div style='margin-top:8px;font-size:11px;'><strong>Notes:</strong> ${escapeHtml(payload.notes)}</div>" else ""}
                  ${if (showAcknowledgement) "<div style='margin-top:18px;padding:12px;border:1px dashed $accent;border-radius:6px;break-inside:avoid;'><strong>CUSTOMER ACKNOWLEDGEMENT</strong><div style='margin-top:5px;font-size:10px;'>Received the goods / services listed in this document in acceptable condition.</div><div style='display:flex;justify-content:space-between;margin-top:24px;font-size:10px;'><span>Received by: __________________</span><span>Date: ______________</span></div></div>" else ""}

                  <div class="footer-grid">
                    <div style="flex:1;">
                      <div style="font-size:10px;font-weight:700;color:$accent;">Terms & Conditions</div>
                      <div style="font-size:10px;color:#475569;margin-top:2px;">${escapeHtml(termsText)}</div>
                    </div>
                    ${if (business.showQrOnReceipt) "<div class='qr-wrap'><div style='line-height:0;'>$qrSvg</div><div style='font-size:9px;color:#334155;'><strong>Verify</strong><br/>UPI: ${escapeHtml(payload.upiCode)}<br/>Ref: ${escapeHtml(payload.idempotencyRef)}</div></div>" else ""}
                    ${if (business.showSignatureOnInvoice || signatureImgHtml.isBlank()) """<div class="sig-box">${if (signatureImgHtml.isNotBlank()) signatureImgHtml else "<div style='height:24px;'></div>"}<div class="sig-line">For ${escapeHtml(business.name)}<br/>${escapeHtml(sigLabel)}</div></div>""" else ""}
                  </div>
                </div>
              </div>
            ${if (showPageNumbers) "<div class='page-number' style='text-align:center;font-size:9px;margin-top:8px;'>Page <span class='page-number-value'></span></div>" else ""}</body></html>
        """.trimIndent()
    }

    private fun buildThermalHtml(
        business: Business,
        branch: Branch?,
        payload: UniversalInvoiceRenderPayload
    ): String {
        val currency = business.currency.ifBlank { "TZS" }
        val rollWidthMm = if (business.printerWidthMm == 58L) 58L else 80L
        val maxWidth = if (rollWidthMm == 58L) "210px" else "300px"
        val qrModulePx = when (business.receiptQrSize.uppercase(Locale.US)) {
            "SMALL" -> 1
            else -> 2
        }
        val qrSvg = if (business.showQrOnReceipt) {
            CommerceIdentityEngine.encodeQrSvg(
                payload.qrPayload,
                modulePx = qrModulePx,
                quietZoneModules = 1,
                logoBase64 = business.logoBase64.takeIf { business.showLogoOnQr }
            )
        } else ""
        val logoHtml = buildSafeLogoImgHtml(
            business = business,
            inlineStyle = "width:42px;height:42px;object-fit:cover;border-radius:50%;display:block;margin:0 auto 6px;border:1px solid #CBD5E1;background:#FFFFFF;"
        )
        val taxedItems = payload.items.filter { item ->
            payload.taxEnabled && (item["taxEnabled"] as? Boolean ?: true)
        }
        val hasFixedTaxItems = taxedItems.any { item ->
            val typeStr = (item["taxCalculationType"] as? String).orEmpty()
            val fixedPerUnit = (item["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: 0L
            typeStr.equals("FIXED_AMOUNT", ignoreCase = true) || fixedPerUnit > 0L
        }
        val subtotalLabel = if (payload.taxEnabled && !hasFixedTaxItems && business.taxInclusivePricing) "Subtotal (tax inclusive)" else "Subtotal"
        val taxNote = when {
            !payload.taxEnabled -> "Tax disabled for this sale"
            hasFixedTaxItems -> "Tax type: Fixed amount per unit"
            business.taxInclusivePricing -> "Tax type: Percentage • Tax included in item prices"
            else -> "Tax type: Percentage • Tax added to item prices"
        }
        val inclusiveTaxableValue = BigInteger.valueOf(payload.subtotalMinor)
            .subtract(BigInteger.valueOf(payload.discountMinor))
            .subtract(BigInteger.valueOf(payload.taxMinor))
            .max(BigInteger.ZERO)
        val inclusiveTaxRates = taxedItems.mapNotNull { item ->
            (item["taxRateBps"] as? Number)?.toLong()
        }.distinct().joinToString(", ") { rate -> String.format(Locale.US, "%.1f%%", rate / 100.0) }
        val inclusiveVatBreakdown = if (
            payload.taxEnabled && business.taxInclusivePricing && !hasFixedTaxItems && business.invoiceShowTaxTable
        ) {
            "<div>Taxable value (excluding VAT): ${MoneyFormatter.format(clampLong(inclusiveTaxableValue), currency)}</div>" +
                "<div>VAT included${inclusiveTaxRates.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}: ${MoneyFormatter.format(payload.taxMinor, currency)}</div>"
        } else ""
        val taxLabel = if (payload.taxEnabled) "Tax/VAT" else "Tax/VAT (off)"
        val rows = payload.items.joinToString("") { item ->
            val name = escapeHtml(item["name"] as? String ?: "Item")
            val qty = ((item["qty"] as? Number)?.toLong() ?: 1L).coerceAtLeast(0L)
            val price = ((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val disc = ((item["lineDiscountMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val net = (item["netLineMinor"] as? Number)?.toLong() ?: computeSaturatedLineNet(qty, price, disc)
            "<tr><td style='word-wrap:break-word;'>$name</td><td style='text-align:right;'>$qty</td><td style='text-align:right;'>${MoneyFormatter.format(price, currency)}</td><td style='text-align:right;'>${MoneyFormatter.format(net, currency)}</td></tr>"
        }
        val typeCategoryLabel = buildBusinessTypeCategoryLabel(business)
        val signatureImgHtml = buildSafeSignatureImgHtml(
            business = business,
            inlineStyle = "max-width:140px;max-height:42px;object-fit:contain;display:block;margin:6px auto 2px;background:#FFFFFF;padding:2px;border-radius:3px;"
        )
        val sigBlockHtml = if (business.showSignatureOnInvoice) {
            """<div style="text-align:center;margin-top:8px;">$signatureImgHtml<div style="font-size:9px;color:#334155;border-top:1px dashed #94A3B8;display:inline-block;padding:2px 12px 0;margin-top:2px;">${escapeHtml(business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" })}</div></div>"""
        } else ""
        return """
            <html><head><style>
            @page { size: ${rollWidthMm}mm auto; margin: 2mm; }
            body { font-family: monospace; max-width: $maxWidth; margin: 0 auto; padding: 10px; color: #0F172A; font-size: 11px; }
            h2, p { margin: 2px 0; text-align: center; }
            table { width: 100%; border-collapse: collapse; margin-top: 6px; font-size: 11px; table-layout: fixed; }
            th, td { padding: 3px 2px; border-bottom: 1px dashed #CBD5E1; text-align: left; }
            .bold { font-weight: bold; font-size: 13px; }
            .qr-row { display: flex; align-items: center; justify-content: center; gap: 8px; margin: 8px auto; padding: 5px; border: 1px solid #E2E8F0; border-radius: 5px; }
            </style></head><body>
            $logoHtml
            <h2>${escapeHtml(business.name)}</h2>
            ${if (typeCategoryLabel.isNotBlank()) "<p style='font-size:9.5px;color:#475569;'>${escapeHtml(typeCategoryLabel)}</p>" else ""}
            ${if (business.receiptHeaderNote.isNotBlank()) "<p style='font-size:10px;color:#475569;'>${escapeHtml(business.receiptHeaderNote)}</p>" else ""}
            <p>${escapeHtml(branch?.name ?: "")} | ${escapeHtml(business.address)}</p>
            <p>Tel: ${escapeHtml(business.phone)} | TIN: ${escapeHtml(business.tinNumber)}</p>
            <hr/>
            <p class="bold">${escapeHtml(payload.docTitle)} #${escapeHtml(payload.docNumber)}</p>
            <p>${escapeHtml(payload.dateText)} | ${escapeHtml(payload.customerName)}</p>
            <table>
              <thead>
                <tr><th style="width:42%;">Item</th><th style='width:12%;text-align:right;'>Qty</th><th style='width:22%;text-align:right;'>Price</th><th style='width:24%;text-align:right;'>Total</th></tr>
              </thead>
              <tbody>
                $rows
              </tbody>
            </table>
            <div style="margin-top:6px;">
              <div>$subtotalLabel: ${MoneyFormatter.format(payload.subtotalMinor, currency)}</div>
              ${if (payload.discountMinor > 0L) "<div>Discount: -${MoneyFormatter.format(payload.discountMinor, currency)}</div>" else ""}
              <div>$taxLabel: ${MoneyFormatter.format(payload.taxMinor, currency)}</div>
              $inclusiveVatBreakdown
              <div style="font-size:9.5px;color:#475569;">${escapeHtml(taxNote)}</div>
              <div class="bold">GRAND TOTAL: ${MoneyFormatter.format(payload.totalMinor, currency)}</div>
              <div>Paid (${escapeHtml(payload.paymentSummary)}): ${MoneyFormatter.format(payload.paidMinor, currency)}</div>
            </div>
            ${if (business.showQrOnReceipt) """<div class="qr-row"><div>$qrSvg</div><div style="font-size:9px;">Verify Receipt<br/>${escapeHtml(payload.upiCode)}</div></div>""" else ""}
            $sigBlockHtml
            <p>${escapeHtml(business.receiptFooter)}</p>
            </body></html>
        """.trimIndent()
    }

    fun writeStyledInvoicePdfToUri(
        context: Context,
        uri: Uri,
        business: Business,
        branch: Branch?,
        payload: UniversalInvoiceRenderPayload,
        bankAccounts: List<BankAccount> = emptyList(),
        overrideStyle: UniversalInvoiceTemplateStyle? = null
    ): Result<Unit> {
        val templateStyle = overrideStyle ?: UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle)
        val currency = business.currency.ifBlank { "TZS" }
        val accentInt = parseColorInt(safeColorHex(business.invoiceAccentColorHex, templateStyle.defaultAccentHex))

        return try {
            val pdfBytesResult = runCatching {
                val doc = PdfDocument()
                val logoBmp = if (business.showLogoOnReceipt || business.showLogoOnQr) decodeLogoBitmap(business) else null
                val sigBmp = decodeSignatureBitmap(business)
                try {
                    val isLandscape = templateStyle == UniversalInvoiceTemplateStyle.LANDSCAPE_PRO || templateStyle == UniversalInvoiceTemplateStyle.LANDSCAPE_A5
                    val isA5Landscape = templateStyle == UniversalInvoiceTemplateStyle.LANDSCAPE_A5
                    val pageWidth = if (isA5Landscape) 595 else if (isLandscape) 842 else 595
                    val pageHeight = if (isA5Landscape) 420 else if (isLandscape) 595 else 842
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
                        drawTemplateFrame(canvas, pageWidth, pageHeight, templateStyle, accentPaint, accentStroke, borderPaint)
                    }

                    drawFrame()
                    var y = 40f
                    val typeCategoryLabel = buildBusinessTypeCategoryLabel(business)

                    val bannerHeader = templateStyle == UniversalInvoiceTemplateStyle.MODERN_ACCENT ||
                        templateStyle == UniversalInvoiceTemplateStyle.PREMIUM_GRADIENT ||
                        templateStyle == UniversalInvoiceTemplateStyle.PREMIUM_ACK ||
                        templateStyle == UniversalInvoiceTemplateStyle.EXECUTIVE_DARK
                    if (bannerHeader) {
                        canvas.drawRoundRect(RectF(32f, 32f, rightEdge, 112f), 6f, 6f, accentPaint)
                        var textStartX = 44f
                        if (logoBmp != null) {
                            drawCircularLogo(canvas, logoBmp, RectF(44f, 44f, 84f, 84f), borderPaint)
                            textStartX = 94f
                        }
                        canvas.drawText(business.name.take(36), textStartX, 55f, whiteBold)
                        var infoY = 70f
                        if (typeCategoryLabel.isNotBlank()) {
                            canvas.drawText(typeCategoryLabel.take(52), textStartX, infoY, whiteSub)
                            infoY += 13f
                        }
                        canvas.drawText("${branch?.name.orEmpty()} ${business.address}".take(52), textStartX, infoY, whiteSub)
                        canvas.drawText("Tel: ${business.phone} | TIN: ${business.tinNumber}", textStartX, infoY + 13f, whiteSub)
                        canvas.drawText(payload.docTitle, rightEdge - 156f, 56f, whiteBold)
                        canvas.drawText("#${payload.docNumber}", rightEdge - 156f, 73f, whiteSub)
                        canvas.drawText(payload.dateText.take(22), rightEdge - 156f, 89f, whiteSub)
                        y = 124f
                    } else {
                        var textStartX = 40f
                        if (logoBmp != null) {
                            drawCircularLogo(canvas, logoBmp, RectF(40f, 38f, 76f, 74f), borderPaint)
                            textStartX = 86f
                        }
                        canvas.drawText(business.name.take(38), textStartX, 52f, titlePaint)
                        var infoY = 66f
                        if (typeCategoryLabel.isNotBlank()) {
                            canvas.drawText(typeCategoryLabel.take(58), textStartX, infoY, mutedPaint)
                            infoY += 12f
                        }
                        canvas.drawText("${branch?.name.orEmpty()} | ${business.address}".take(58), textStartX, infoY, bodyPaint)
                        canvas.drawText("Tel: ${business.phone} | TIN: ${business.tinNumber} | VAT: ${business.vatNumber}".take(62), textStartX, infoY + 13f, mutedPaint)
                        canvas.drawText(payload.docTitle, rightEdge - 160f, 52f, sectionPaint)
                        canvas.drawText("#${payload.docNumber}", rightEdge - 160f, 66f, boldPaint)
                        canvas.drawText("Date: ${payload.dateText.take(20)}", rightEdge - 160f, 80f, mutedPaint)
                        val ruleY = (infoY + 21f).coerceAtLeast(90f)
                        canvas.drawLine(36f, ruleY, rightEdge, ruleY, accentStroke)
                        y = ruleY + 14f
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
                        if (y > pageBreakY) {
                            canvas.drawText("${AppBrand.APP_NAME} | Page $pageNum", 40f, pageHeight - 30f, mutedPaint)
                            doc.finishPage(page)
                            pageNum++
                            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                            canvas = page.canvas
                            drawFrame()
                            y = 48f
                        }
                        val name = (item["name"] as? String ?: "Item").take(if (isLandscape) 52 else 34)
                        val qty = ((item["qty"] as? Number)?.toLong() ?: 1L).coerceAtLeast(0L)
                        val price = ((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                        val net = (item["netLineMinor"] as? Number)?.toLong() ?: computeSaturatedLineNet(qty, price, 0L)
                        canvas.drawRect(36f, y, rightEdge, y + 18f, borderPaint)
                        canvas.drawText("${idx + 1}", 42f, y + 12f, bodyPaint)
                        canvas.drawText(name, 64f, y + 12f, bodyPaint)
                        canvas.drawText(qty.toString(), qtyColX, y + 12f, bodyPaint)
                        canvas.drawText(MoneyFormatter.format(price, currency), rateColX, y + 12f, bodyPaint)
                        canvas.drawText(MoneyFormatter.format(net, currency), totalColX, y + 12f, boldPaint)
                        y += 18f
                    }

                    y += 12f
                    val bankInfo = business.invoiceBankDetails.ifBlank {
                        (bankAccounts.firstOrNull { it.isDefault } ?: bankAccounts.firstOrNull())?.let { b ->
                            "${b.bankName} | ${b.accountName} | A/C ${b.accountNumber}"
                        }.orEmpty()
                    }

                    val summaryLeft = rightEdge - 220f
                    canvas.drawRect(summaryLeft, y, rightEdge, y + 72f, borderPaint)
                    canvas.drawText("Subtotal:", summaryLeft + 8f, y + 16f, bodyPaint)
                    canvas.drawText(MoneyFormatter.format(payload.subtotalMinor, currency), summaryLeft + 100f, y + 16f, bodyPaint)
                    canvas.drawText("Discount:", summaryLeft + 8f, y + 31f, bodyPaint)
                    canvas.drawText("-${MoneyFormatter.format(payload.discountMinor, currency)}", summaryLeft + 100f, y + 31f, bodyPaint)
                    canvas.drawText("Tax/VAT:", summaryLeft + 8f, y + 46f, bodyPaint)
                    canvas.drawText(MoneyFormatter.format(payload.taxMinor, currency), summaryLeft + 100f, y + 46f, bodyPaint)
                    canvas.drawRect(summaryLeft, y + 52f, rightEdge, y + 72f, accentPaint)
                    canvas.drawText("TOTAL:", summaryLeft + 8f, y + 66f, whiteSub.apply { isFakeBoldText = true })
                    canvas.drawText(MoneyFormatter.format(payload.totalMinor, currency), summaryLeft + 92f, y + 66f, whiteSub)

                    if (business.invoiceShowAmountInWords) {
                        val words = NumberToWordsConverter.toCurrencyWords(payload.totalMinor, currency)
                        canvas.drawText("Amount in Words:", 38f, y + 14f, sectionPaint)
                        canvas.drawText(words.take(48), 38f, y + 28f, boldPaint)
                        if (words.length > 48) canvas.drawText(words.drop(48).take(48), 38f, y + 40f, boldPaint)
                    }
                    if (bankInfo.isNotBlank()) {
                        canvas.drawText("Bank: ${bankInfo.take(46)}", 38f, y + 58f, mutedPaint)
                    }
                    y += 88f

                    if (y < (pageHeight - 88f)) {
                        var termsLeftX = 38f
                        if (business.showQrOnReceipt) {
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
                            if (business.showLogoOnQr && logoBmp != null) {
                                val logoSize = qrSize * 0.19f
                                val logoRect = RectF(
                                    38f + (qrSize - logoSize) / 2f,
                                    y + (qrSize - logoSize) / 2f,
                                    38f + (qrSize + logoSize) / 2f,
                                    y + (qrSize + logoSize) / 2f
                                )
                                canvas.drawRect(logoRect, Paint().apply { color = android.graphics.Color.WHITE })
                                canvas.drawBitmap(logoBmp, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                            }
                            termsLeftX = 108f
                            canvas.drawText("Verify: ${payload.upiCode}", termsLeftX, y + 18f, boldPaint)
                        }
                        canvas.drawText("Terms: ${business.invoiceTermsAndConditions.take(42)}", termsLeftX, y + 34f, mutedPaint)
                        val sigLeft = rightEdge - 164f
                        val sigRight = rightEdge - 4f
                        val sigBoxW = sigRight - sigLeft
                        val lineY = y + 48f
                        if (sigBmp != null) {
                            val maxH = 40f
                            val maxW = sigBoxW - 12f
                            val scale = minOf(maxW / sigBmp.width.coerceAtLeast(1), maxH / sigBmp.height.coerceAtLeast(1))
                            val drawW = sigBmp.width * scale
                            val drawH = sigBmp.height * scale
                            val dst = RectF(
                                sigLeft + (sigBoxW - drawW) / 2f,
                                lineY - drawH - 3f,
                                sigLeft + (sigBoxW + drawW) / 2f,
                                lineY - 3f
                            )
                            canvas.drawBitmap(sigBmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                        }
                        canvas.drawLine(sigLeft, lineY, sigRight, lineY, borderPaint)
                        canvas.drawText("For ${business.name.take(24)}", sigLeft + 10f, lineY + 11f, mutedPaint)
                        canvas.drawText(business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" }.take(24), sigLeft + 10f, lineY + 23f, boldPaint)
                    }

                    canvas.drawText("${AppBrand.APP_NAME} | Template: ${templateStyle.displayName}", 38f, pageHeight - 30f, mutedPaint)
                    doc.finishPage(page)

                    val baos = java.io.ByteArrayOutputStream()
                    doc.writeTo(baos)
                    baos.toByteArray()
                } finally {
                    runCatching { logoBmp?.recycle() }
                    runCatching { sigBmp?.recycle() }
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

    private fun computeSaturatedLineNet(qty: Long, unitPriceMinor: Long, discountMinor: Long): Long =
        BigInteger.valueOf(qty)
            .multiply(BigInteger.valueOf(unitPriceMinor))
            .subtract(BigInteger.valueOf(discountMinor))
            .max(BigInteger.ZERO)
            .min(maxLongBig)
            .toLong()

    private fun clampLong(value: BigInteger): Long =
        value.max(BigInteger.ZERO).min(maxLongBig).toLong()

    fun resolveAccentColorHex(
        business: Business?,
        overrideStyle: UniversalInvoiceTemplateStyle? = null
    ): String {
        val style = overrideStyle ?: UniversalInvoiceTemplateStyle.fromCode(business?.invoiceTemplateStyle)
        return safeColorHex(business?.invoiceAccentColorHex.orEmpty(), style.defaultAccentHex)
    }

    fun resolveAccentColorInt(
        business: Business?,
        overrideStyle: UniversalInvoiceTemplateStyle? = null
    ): Int = parseColorInt(resolveAccentColorHex(business, overrideStyle))

    fun tintColorInt(colorInt: Int, accentWeight: Float = 0.12f): Int {
        val w = accentWeight.coerceIn(0f, 1f)
        val r = (android.graphics.Color.red(colorInt) * w + 255f * (1f - w)).toInt().coerceIn(0, 255)
        val g = (android.graphics.Color.green(colorInt) * w + 255f * (1f - w)).toInt().coerceIn(0, 255)
        val b = (android.graphics.Color.blue(colorInt) * w + 255f * (1f - w)).toInt().coerceIn(0, 255)
        return android.graphics.Color.rgb(r, g, b)
    }

    fun decodeLogoBitmap(business: Business?): android.graphics.Bitmap? {
        val raw = business?.logoBase64.orEmpty()
        if (!isValidBase64Payload(raw)) return null
        return runCatching {
            val bytes = Base64.decode(raw.trim(), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun drawCircularLogo(
        canvas: android.graphics.Canvas,
        bmp: android.graphics.Bitmap,
        dst: RectF,
        borderPaint: Paint? = null
    ) {
        val side = kotlin.math.min(bmp.width, bmp.height).coerceAtLeast(1)
        val left = (bmp.width - side) / 2
        val top = (bmp.height - side) / 2
        val src = android.graphics.Rect(left, top, left + side, top + side)
        val clipPath = android.graphics.Path().apply {
            addOval(dst, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bmp, src, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
        borderPaint?.let { canvas.drawOval(dst, it) }
    }

    fun drawTemplateFrame(
        canvas: android.graphics.Canvas,
        pageWidth: Int,
        pageHeight: Int,
        style: UniversalInvoiceTemplateStyle,
        accentPaint: Paint,
        accentStroke: Paint,
        borderPaint: Paint
    ) {
        when (style) {
            UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> {
                canvas.drawRect(18f, 18f, pageWidth - 18f, pageHeight - 18f, accentStroke)
                canvas.drawRect(22f, 22f, pageWidth - 22f, pageHeight - 22f, borderPaint)
            }
            UniversalInvoiceTemplateStyle.CLASSIC_GST -> {
                canvas.drawRect(22f, 22f, pageWidth - 22f, pageHeight - 22f, borderPaint)
            }
            UniversalInvoiceTemplateStyle.EXECUTIVE_SIDEBAR -> {
                canvas.drawRect(14f, 14f, 24f, pageHeight - 14f, accentPaint)
                canvas.drawRect(24f, 14f, pageWidth - 20f, pageHeight - 14f, borderPaint)
            }
            UniversalInvoiceTemplateStyle.LANDSCAPE_PRO,
            UniversalInvoiceTemplateStyle.LANDSCAPE_A5,
            UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC -> {
                canvas.drawRect(20f, 20f, pageWidth - 20f, 25f, accentPaint)
                canvas.drawRect(20f, 20f, pageWidth - 20f, pageHeight - 20f, borderPaint)
            }
            UniversalInvoiceTemplateStyle.PREMIUM_GOLD -> {
                canvas.drawRect(20f, 20f, pageWidth - 20f, pageHeight - 20f, accentStroke)
            }
            else -> Unit
        }
    }

    fun buildBusinessTypeCategoryLabel(business: Business?): String {
        if (business == null) return ""
        return listOfNotNull(
            business.businessType.trim().takeIf { business.showBusinessTypeOnInvoice && it.isNotBlank() },
            business.businessCategory.trim().takeIf { business.showBusinessCategoryOnInvoice && it.isNotBlank() }
        ).distinct().joinToString(" • ")
    }

    fun decodeSignatureBitmap(business: Business?): android.graphics.Bitmap? {
        if (business == null || !business.showSignatureOnInvoice) return null
        val raw = business.signatureBase64
        if (!isValidBase64Payload(raw)) return null
        return BusinessLogoUtils.decodeAndroidSignatureBitmap(raw, autoTrimWhitespace = true)
    }

    fun buildSafeSignatureImgHtml(business: Business, inlineStyle: String): String {
        if (!business.showSignatureOnInvoice) return ""
        val remoteUrl = business.signatureUrl.trim().takeIf {
            it.startsWith("https://firebasestorage.googleapis.com/") && !it.contains('"')
        }
        if (remoteUrl != null) {
            return """<img src="${escapeHtml(remoteUrl)}" style="$inlineStyle" alt="Authorized Signature" />"""
        }
        val clean = business.signatureBase64.replace("\\s".toRegex(), "")
        if (!isValidBase64Payload(clean)) return ""
        val croppedBase64 = runCatching {
            val bmp = BusinessLogoUtils.decodeAndroidSignatureBitmap(clean, autoTrimWhitespace = true) ?: return@runCatching clean
            try {
                val out = java.io.ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } finally {
                bmp.recycle()
            }
        }.getOrDefault(clean)
        val mime = if (croppedBase64.startsWith("iVBOR")) "image/png" else "image/jpeg"
        return """<img src="data:$mime;base64,$croppedBase64" style="$inlineStyle" alt="Authorized Signature" />"""
    }

    fun buildSafeLogoImgHtml(business: Business, inlineStyle: String): String {
        if (!business.showLogoOnReceipt) return ""
        val remoteUrl = business.logoUrl.trim().takeIf {
            it.startsWith("https://firebasestorage.googleapis.com/") && !it.contains('"')
        }
        if (remoteUrl != null) {
            return """<img src="${escapeHtml(remoteUrl)}" style="$inlineStyle" alt="Logo" />"""
        }
        val clean = business.logoBase64.replace("\\s".toRegex(), "")
        if (!isValidBase64Payload(clean)) return ""
        val mime = if (clean.startsWith("iVBOR")) "image/png" else "image/jpeg"
        return """<img src="data:$mime;base64,$clean" style="$inlineStyle" alt="Logo" />"""
    }

    private fun isValidBase64Payload(raw: String): Boolean {
        val clean = raw.replace("\\s".toRegex(), "")
        if (clean.isBlank() || clean.length % 4 != 0) return false
        if (!Regex("^[A-Za-z0-9+/]+={0,2}$").matches(clean)) return false
        return runCatching { Base64.decode(clean, Base64.DEFAULT).isNotEmpty() }.getOrDefault(false)
    }

    private fun safeColorHex(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        return if (Regex("^#[0-9A-Fa-f]{6}$").matches(trimmed)) trimmed else fallback
    }

    private fun parseColorInt(hex: String): Int =
        runCatching { android.graphics.Color.parseColor(hex) }
            .getOrDefault(android.graphics.Color.rgb(29, 78, 216))

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
}
