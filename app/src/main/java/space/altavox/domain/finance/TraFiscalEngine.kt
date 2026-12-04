package space.altavox.domain.finance

import space.altavox.domain.model.Business
import space.altavox.domain.model.Sale
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

enum class FiscalSubmissionStatus {
    NOT_CONFIGURED,
    PENDING_SUBMISSION,
    FISCALIZED,
    REJECTED
}

enum class CountryFiscalStandard(
    val countryCode: String,
    val authorityName: String,
    val protocolName: String
) {
    TANZANIA_TRA_VFD("TZ", "Tanzania Revenue Authority (TRA)", "TRA VFD / EFD Protocol"),
    KENYA_KRA_ETIMS("KE", "Kenya Revenue Authority (KRA)", "eTIMS VSCU/OSCU"),
    UGANDA_URA_EFRIS("UG", "Uganda Revenue Authority (URA)", "EFRIS e-Invoicing"),
    INTERNATIONAL_VAT("GLOBAL", "Standard Tax Authority", "JSON Tax Receipt & Z-Report")
}

data class FiscalReceiptPayload(
    val saleId: String,
    val receiptNumber: String,
    val standard: CountryFiscalStandard,
    val status: FiscalSubmissionStatus,
    val tinNumber: String,
    val vatNumber: String,
    val taxExclusiveMinor: Long,
    val taxAmountMinor: Long,
    val totalGrossMinor: Long,
    val currency: String,
    val verificationDigestSha256: String,
    val verificationNotice: String,
    val payloadJson: String
)

data class DailyZReportSummary(
    val businessId: String,
    val businessName: String,
    val tinNumber: String,
    val fiscalStandard: CountryFiscalStandard,
    val completedReceiptCount: Int,
    val refundedReceiptCount: Int,
    val grossSalesMinor: Long,
    val refundsMinor: Long,
    val netTaxableMinor: Long,
    val netVatMinor: Long,
    val zReportDigestSha256: String,
    val status: FiscalSubmissionStatus
)

/**
 * Country Fiscalization Adapter (TRA VFD/EFD, KRA eTIMS, URA EFRIS, and Global Tax Invoices).
 * SECURITY MANDATE: Never marks a receipt as FISCALIZED without a verified authority certificate/callback.
 */
object TraFiscalEngine {

    fun resolveStandard(country: String): CountryFiscalStandard = when (country.trim().lowercase(Locale.US)) {
        "tanzania", "tz" -> CountryFiscalStandard.TANZANIA_TRA_VFD
        "kenya", "ke" -> CountryFiscalStandard.KENYA_KRA_ETIMS
        "uganda", "ug" -> CountryFiscalStandard.UGANDA_URA_EFRIS
        else -> CountryFiscalStandard.INTERNATIONAL_VAT
    }

    fun buildFiscalReceipt(
        business: Business,
        sale: Sale,
        vfdCertConfigured: Boolean = false
    ): FiscalReceiptPayload {
        val standard = resolveStandard(business.country)
        val taxExcl = (sale.totalMinor - sale.taxMinor).coerceAtLeast(0L)
        val status = when {
            !vfdCertConfigured || business.tinNumber.isBlank() -> FiscalSubmissionStatus.NOT_CONFIGURED
            else -> FiscalSubmissionStatus.PENDING_SUBMISSION
        }
        val notice = when (status) {
            FiscalSubmissionStatus.NOT_CONFIGURED ->
                "${standard.authorityName} fiscal credentials/TIN not configured — local tax breakdown only."
            FiscalSubmissionStatus.PENDING_SUBMISSION ->
                "Signed local tax payload queued for ${standard.protocolName} submission."
            FiscalSubmissionStatus.FISCALIZED ->
                "Verified by ${standard.authorityName}."
            FiscalSubmissionStatus.REJECTED ->
                "Rejected by fiscal gateway — inspect payload."
        }

        val itemsArray = JSONArray().apply {
            sale.items.forEach { line ->
                put(JSONObject().apply {
                    put("name", line["name"] ?: "")
                    put("sku", line["sku"] ?: "")
                    put("qty", (line["qty"] as? Number)?.toLong() ?: 1L)
                    put("unitPriceMinor", (line["unitPriceMinor"] as? Number)?.toLong() ?: 0L)
                    put("taxRateBps", (line["taxRateBps"] as? Number)?.toLong() ?: business.taxRateBps)
                })
            }
        }

        val canonicalObj = JSONObject().apply {
            put("standard", standard.name)
            put("businessId", business.id)
            put("tinNumber", business.tinNumber)
            put("vatNumber", business.vatNumber)
            put("saleId", sale.id)
            put("receiptNumber", sale.receiptNumber)
            put("idempotencyKey", sale.idempotencyKey)
            put("currency", business.currency)
            put("taxExclusiveMinor", taxExcl)
            put("taxMinor", sale.taxMinor)
            put("totalMinor", sale.totalMinor)
            put("status", status.name)
            put("items", itemsArray)
        }
        val payloadJson = canonicalObj.toString()
        val digest = sha256Hex(payloadJson)

        return FiscalReceiptPayload(
            saleId = sale.id,
            receiptNumber = sale.receiptNumber,
            standard = standard,
            status = status,
            tinNumber = business.tinNumber,
            vatNumber = business.vatNumber,
            taxExclusiveMinor = taxExcl,
            taxAmountMinor = sale.taxMinor,
            totalGrossMinor = sale.totalMinor,
            currency = business.currency,
            verificationDigestSha256 = digest,
            verificationNotice = notice,
            payloadJson = payloadJson
        )
    }

    fun buildDailyZReport(
        business: Business,
        sales: List<Sale>,
        vfdCertConfigured: Boolean = false
    ): DailyZReportSummary {
        val standard = resolveStandard(business.country)
        val activeSales = sales.filter {
            it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" || it.status == "REFUNDED"
        }
        val completedCount = activeSales.count { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" }
        val refundedCount = activeSales.count { it.status == "REFUNDED" || it.status == "PARTIALLY_REFUNDED" }
        val gross = activeSales.sumOf { it.totalMinor }
        val refunded = activeSales.sumOf { it.refundedMinor }
        val totalTax = activeSales.sumOf { it.taxMinor }
        val netGross = (gross - refunded).coerceAtLeast(0L)
        val netTaxable = (netGross - totalTax).coerceAtLeast(0L)

        val canonical = "${business.id}|${business.tinNumber}|$completedCount|$refundedCount|$netGross|$totalTax"
        val status = if (vfdCertConfigured && business.tinNumber.isNotBlank()) {
            FiscalSubmissionStatus.PENDING_SUBMISSION
        } else {
            FiscalSubmissionStatus.NOT_CONFIGURED
        }
        return DailyZReportSummary(
            businessId = business.id,
            businessName = business.name,
            tinNumber = business.tinNumber,
            fiscalStandard = standard,
            completedReceiptCount = completedCount,
            refundedReceiptCount = refundedCount,
            grossSalesMinor = gross,
            refundsMinor = refunded,
            netTaxableMinor = netTaxable,
            netVatMinor = totalTax,
            zReportDigestSha256 = sha256Hex(canonical),
            status = status
        )
    }

    fun buildTraVerificationUrl(
        vfdSerialOrRegId: String,
        receiptCounterOrNumber: String,
        verificationDigestSha256: String
    ): String {
        val regId = vfdSerialOrRegId.trim().ifBlank { "UNCONFIGURED" }.replace(Regex("[^A-Za-z0-9_-]"), "")
        val rcptNum = receiptCounterOrNumber.trim().ifBlank { "0" }.replace(Regex("[^A-Za-z0-9_-]"), "")
        val shortCode = verificationDigestSha256.take(10).uppercase(Locale.US)
        return "https://verify.tra.go.tz/$regId/$rcptNum/$shortCode"
    }

    fun buildTraVfdXmlPayload(
        business: Business,
        sale: Sale,
        zNumber: String = "0001",
        vfdCertConfigured: Boolean = false
    ): String {
        val fiscal = buildFiscalReceipt(business, sale, vfdCertConfigured)
        fun esc(v: String) = v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val itemsXml = sale.items.joinToString("\n") { line ->
            val name = esc(line["name"]?.toString().orEmpty())
            val qty = (line["qty"] as? Number)?.toLong() ?: 1L
            val amt = ((line["unitPriceMinor"] as? Number)?.toLong() ?: 0L) * qty
            """    <ITEM><DESC>$name</DESC><QTY>$qty</QTY><AMT>$amt</AMT></ITEM>"""
        }
        return buildString {
            appendLine("""<REGDATA>""")
            appendLine("""  <TIN>${esc(business.tinNumber)}</TIN>""")
            appendLine("""  <VRN>${esc(business.vatNumber)}</VRN>""")
            appendLine("""  <ZNUM>${esc(zNumber)}</ZNUM>""")
            appendLine("""  <RCTNUM>${esc(sale.receiptNumber)}</RCTNUM>""")
            appendLine("""  <STATUS>${fiscal.status.name}</STATUS>""")
            appendLine("""  <TOTALTAXEXCL>${fiscal.taxExclusiveMinor}</TOTALTAXEXCL>""")
            appendLine("""  <TOTALTAXINCL>${fiscal.totalGrossMinor}</TOTALTAXINCL>""")
            appendLine("""  <TOTALVAT>${fiscal.taxAmountMinor}</TOTALVAT>""")
            appendLine("""  <VERIFICATIONDIGEST>${fiscal.verificationDigestSha256}</VERIFICATIONDIGEST>""")
            appendLine("""  <ITEMS>""")
            if (itemsXml.isNotBlank()) appendLine(itemsXml)
            appendLine("""  </ITEMS>""")
            append("""</REGDATA>""")
        }
    }

    private fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
