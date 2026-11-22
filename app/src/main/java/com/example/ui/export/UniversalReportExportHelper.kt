package com.example.ui.export

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.domain.finance.DayBookEntry
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.AppBrand
import com.example.domain.model.BankAccount
import com.example.domain.model.Branch
import com.example.domain.model.Business
import com.example.domain.model.Customer
import com.example.domain.model.Product
import com.example.domain.model.SaleDocument

object UniversalReportExportHelper {

    fun shareText(context: Context, subject: String, body: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(intent, subject).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun printSaleDocumentHtml(
        context: Context,
        business: Business,
        branch: Branch?,
        document: SaleDocument,
        overrideStyle: UniversalInvoiceTemplateStyle? = null,
        customer: Customer? = null,
        bankAccounts: List<BankAccount> = emptyList()
    ) {
        val payload = UniversalInvoiceTemplateEngine.fromSaleDocument(business, document, customer)
        val style = overrideStyle ?: UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle).let {
            if (it == UniversalInvoiceTemplateStyle.THERMAL_80MM) UniversalInvoiceTemplateStyle.MODERN_ACCENT else it
        }
        val html = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business,
            branch = branch,
            payload = payload,
            overrideStyle = style,
            bankAccounts = bankAccounts
        )
        ReceiptAndExportHelper.printHtmlDocument(
            context = context,
            jobName = "${business.name} - ${document.docNumber}",
            html = html,
            isA4 = style != UniversalInvoiceTemplateStyle.THERMAL_80MM
        )
    }

    fun writeSaleDocumentPdfToUri(
        context: Context,
        uri: Uri,
        business: Business,
        branch: Branch?,
        document: SaleDocument,
        customer: Customer? = null,
        bankAccounts: List<BankAccount> = emptyList()
    ): Result<Unit> {
        val payload = UniversalInvoiceTemplateEngine.fromSaleDocument(business, document, customer)
        return UniversalInvoiceTemplateEngine.writeStyledInvoicePdfToUri(
            context = context,
            uri = uri,
            business = business,
            branch = branch,
            payload = payload,
            bankAccounts = bankAccounts
        )
    }

    fun writeBarcodeLabelsPdfToUri(
        context: Context,
        uri: Uri,
        business: Business,
        products: List<Product>
    ): Result<Unit> {
        val currency = business.currency.ifBlank { "TZS" }
        val items = products.filter { it.isActive }.take(120)
        return try {
            val doc = PdfDocument()
            try {
                val cols = 3
                val rows = 7
                val perPage = cols * rows
                val colW = 170f
                val rowH = 104f
                val leftMargin = 36f
                val topMargin = 48f

                val titlePaint = Paint().apply { textSize = 11f; isFakeBoldText = true }
                val skuPaint = Paint().apply { textSize = 8.5f }
                val pricePaint = Paint().apply { textSize = 11f; isFakeBoldText = true }
                val borderPaint = Paint().apply {
                    color = android.graphics.Color.LTGRAY
                    style = Paint.Style.STROKE
                    strokeWidth = 0.8f
                }
                val barPaint = Paint().apply {
                    color = android.graphics.Color.BLACK
                    style = Paint.Style.FILL
                }

                val pages = items.chunked(perPage).ifEmpty { listOf(emptyList()) }
                pages.forEachIndexed { pageIdx, chunk ->
                    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageIdx + 1).create()
                    val page = doc.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawText(
                        "${business.name} — Barcode & Price Stickers (${pageIdx + 1}/${pages.size})",
                        leftMargin,
                        30f,
                        titlePaint
                    )
                    chunk.forEachIndexed { idx, prod ->
                        val r = idx / cols
                        val c = idx % cols
                        val x = leftMargin + c * (colW + 8f)
                        val y = topMargin + r * (rowH + 6f)
                        canvas.drawRect(x, y, x + colW, y + rowH, borderPaint)
                        canvas.drawText(prod.name.take(22), x + 8f, y + 18f, titlePaint)
                        canvas.drawText("SKU: ${prod.sku.take(18)}", x + 8f, y + 32f, skuPaint)

                        // Deterministic 1D-style barcode stripes from barcode/SKU string
                        val code = prod.barcode.ifBlank { prod.sku }.ifBlank { prod.id.take(10) }
                        var bx = x + 8f
                        val maxBx = x + colW - 10f
                        code.forEach { ch ->
                            val v = ch.code
                            for (bit in 0..4) {
                                if (bx + 2f > maxBx) break
                                val isDark = ((v shr bit) and 1) == 1 || bit == 0
                                val w = if ((v + bit) % 2 == 0) 2.2f else 1.3f
                                if (isDark) {
                                    canvas.drawRect(bx, y + 38f, bx + w, y + 66f, barPaint)
                                }
                                bx += w + 1.1f
                            }
                        }
                        canvas.drawText(code.take(20), x + 8f, y + 78f, skuPaint)
                        canvas.drawText(MoneyFormatter.format(prod.sellingPriceMinor, currency), x + 8f, y + 95f, pricePaint)
                    }
                    canvas.drawText("${AppBrand.APP_NAME} | ${AppBrand.FOOTER_LINE}", leftMargin, 824f, skuPaint)
                    doc.finishPage(page)
                }

                val baos = java.io.ByteArrayOutputStream()
                doc.writeTo(baos)
                val out = context.contentResolver.openOutputStream(uri) ?: error("Unable to open output stream")
                out.use { it.write(baos.toByteArray()) }
                Result.success(Unit)
            } finally {
                runCatching { doc.close() }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun writeDigitalCatalogPdfToUri(
        context: Context,
        uri: Uri,
        business: Business,
        products: List<Product>
    ): Result<Unit> {
        val currency = business.currency.ifBlank { "TZS" }
        val active = products.filter { it.isActive }
        val lines = buildList {
            add("Business: ${business.name} | Tel: ${business.phone}")
            if (business.address.isNotBlank()) add("Address: ${business.address}")
            add("Catalog Items: ${active.size}")
            add("------------------------------------------------------------")
            active.forEachIndexed { idx, p ->
                add("${idx + 1}. ${p.name} [${p.category}] | ${MoneyFormatter.format(p.sellingPriceMinor, currency)}/${p.unit} | Stock: ${p.stockQty}")
            }
        }
        return ReceiptAndExportHelper.writeReportPdfToUri(
            context = context,
            uri = uri,
            title = "${business.name} — Product Price List & Catalog",
            lines = lines
        )
    }

    fun exportDayBookCsv(business: Business, entries: List<DayBookEntry>): String {
        val sb = StringBuilder()
        sb.appendLine("# ${business.name} Day Book Export | ${AppBrand.FOOTER_LINE}")
        sb.appendLine("type,reference,party,paymentMode,direction,amountMinor,epochSeconds")
        entries.forEach { e ->
            val dir = if (e.isInflow) "INFLOW" else "OUTFLOW"
            sb.appendLine(
                listOf(
                    csv(e.type),
                    csv(e.referenceNumber),
                    csv(e.partyName),
                    csv(e.paymentMode),
                    csv(dir),
                    e.amountMinor.toString(),
                    e.epochSeconds.toString()
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun csv(raw: String): String = "\"${raw.replace("\"", "\"\"")}\""
}
