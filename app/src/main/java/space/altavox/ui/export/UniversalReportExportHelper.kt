package space.altavox.ui.export

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.finance.DayBookEntry
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.inventory.Code39BarcodeEngine
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import space.altavox.domain.model.SaleDocument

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
        val templateStyle = UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle)
        val accentInt = UniversalInvoiceTemplateEngine.resolveAccentColorInt(business, templateStyle)
        val logoBmp = if (business.showLogoOnReceipt || business.showLogoOnQr) {
            UniversalInvoiceTemplateEngine.decodeLogoBitmap(business)
        } else null
        return try {
            val doc = PdfDocument()
            try {
                val cols = 3
                val rows = 7
                val perPage = cols * rows
                val colW = 170f
                val rowH = 104f
                val leftMargin = 36f
                val topMargin = 62f

                val bannerPaint = Paint().apply { color = accentInt; style = Paint.Style.FILL }
                val accentStroke = Paint().apply { color = accentInt; style = Paint.Style.STROKE; strokeWidth = 1.4f }
                val headerPaint = Paint().apply { color = android.graphics.Color.WHITE; textSize = 11.5f; isFakeBoldText = true }
                val titlePaint = Paint().apply { color = android.graphics.Color.rgb(15, 23, 42); textSize = 10.5f; isFakeBoldText = true }
                val skuPaint = Paint().apply { color = android.graphics.Color.rgb(71, 85, 105); textSize = 8.2f }
                val pricePaint = Paint().apply { color = accentInt; textSize = 11f; isFakeBoldText = true }
                val borderPaint = Paint().apply {
                    color = android.graphics.Color.rgb(203, 213, 225)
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
                    UniversalInvoiceTemplateEngine.drawTemplateFrame(
                        canvas = canvas,
                        pageWidth = 595,
                        pageHeight = 842,
                        style = templateStyle,
                        accentPaint = bannerPaint,
                        accentStroke = accentStroke,
                        borderPaint = borderPaint
                    )
                    canvas.drawRoundRect(android.graphics.RectF(leftMargin, 24f, 595f - leftMargin, 52f), 4f, 4f, bannerPaint)
                    var hdrX = leftMargin + 8f
                    if (logoBmp != null) {
                        UniversalInvoiceTemplateEngine.drawCircularLogo(
                            canvas,
                            logoBmp,
                            android.graphics.RectF(leftMargin + 6f, 27f, leftMargin + 28f, 49f),
                            borderPaint
                        )
                        hdrX = leftMargin + 34f
                    }
                    canvas.drawText(
                        "${business.name.ifBlank { AppBrand.APP_NAME }} — Barcode & Price Stickers (${pageIdx + 1}/${pages.size})",
                        hdrX,
                        42f,
                        headerPaint
                    )
                    chunk.forEachIndexed { idx, prod ->
                        val r = idx / cols
                        val c = idx % cols
                        val x = leftMargin + c * (colW + 8f)
                        val y = topMargin + r * (rowH + 6f)
                        canvas.drawRect(x, y, x + colW, y + rowH, borderPaint)
                        canvas.drawRect(x, y, x + colW, y + 3f, bannerPaint)
                        canvas.drawText(prod.name.take(22), x + 8f, y + 18f, titlePaint)
                        canvas.drawText("SKU: ${prod.sku.take(18)}", x + 8f, y + 32f, skuPaint)

                        val code = prod.barcode.ifBlank { prod.sku }.ifBlank { prod.id.take(10) }
                        val barcodeRuns = Code39BarcodeEngine.encode(code)
                        val barcodeWidth = colW - 58f
                        val totalModules = barcodeRuns?.sumOf { it.modules } ?: 0
                        val moduleWidth = if (totalModules > 0) barcodeWidth / totalModules else 0f
                        if (barcodeRuns != null && moduleWidth >= 0.35f) {
                            var barcodeX = x + 8f
                            barcodeRuns.forEach { run ->
                                val runWidth = moduleWidth * run.modules
                                if (run.isBar) {
                                    canvas.drawRect(barcodeX, y + 38f, barcodeX + runWidth, y + 66f, barPaint)
                                }
                                barcodeX += runWidth
                            }
                        } else {
                            val reason = if (barcodeRuns == null) "Unsupported Code 39 value" else "Code too long for label"
                            canvas.drawText(reason, x + 8f, y + 54f, skuPaint)
                        }
                        val qrSize = 36f
                        val qrLeft = x + colW - qrSize - 7f
                        val qrTop = y + 36f
                        val qrMatrix = CommerceIdentityEngine.encodeQrMatrix(
                            CommerceIdentityEngine.buildProductProvenancePayload(prod, currency)
                        )
                        val qrCell = qrSize / qrMatrix.size
                        qrMatrix.forEachIndexed { qrRow, row ->
                            row.forEachIndexed { qrCol, dark ->
                                if (dark) {
                                    canvas.drawRect(
                                        qrLeft + qrCol * qrCell,
                                        qrTop + qrRow * qrCell,
                                        qrLeft + (qrCol + 1) * qrCell + 0.1f,
                                        qrTop + (qrRow + 1) * qrCell + 0.1f,
                                        barPaint
                                    )
                                }
                            }
                        }
                        if (business.showLogoOnQr && logoBmp != null) {
                            val logoSize = qrSize * 0.19f
                            val logoRect = android.graphics.RectF(
                                qrLeft + (qrSize - logoSize) / 2f,
                                qrTop + (qrSize - logoSize) / 2f,
                                qrLeft + (qrSize + logoSize) / 2f,
                                qrTop + (qrSize + logoSize) / 2f
                            )
                            canvas.drawRect(logoRect, Paint().apply { color = android.graphics.Color.WHITE })
                            canvas.drawBitmap(logoBmp, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                        }
                        val displayCode = if (code.length > 22) "${code.take(19)}..." else code
                        canvas.drawText(displayCode, x + 8f, y + 78f, skuPaint)
                        canvas.drawText(MoneyFormatter.format(prod.sellingPriceMinor, currency), x + 8f, y + 95f, pricePaint)
                    }
                    val footerExtra = business.receiptFooter.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                    canvas.drawText("${business.name.ifBlank { AppBrand.APP_NAME }} | ${AppBrand.FOOTER_LINE}$footerExtra", leftMargin, 824f, skuPaint)
                    doc.finishPage(page)
                }

                val baos = java.io.ByteArrayOutputStream()
                doc.writeTo(baos)
                val outStream = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    val f = java.io.File(uri.path!!)
                    f.parentFile?.mkdirs()
                    f.outputStream()
                } else {
                    context.contentResolver.openOutputStream(uri) ?: error("Unable to open output stream")
                }
                outStream.use { it.write(baos.toByteArray()) }
                Result.success(Unit)
            } finally {
                logoBmp?.recycle()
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
        val meta = listOfNotNull(
            business.phone.takeIf { it.isNotBlank() }?.let { "Tel: $it" },
            business.address.takeIf { it.isNotBlank() },
            business.tinNumber.takeIf { it.isNotBlank() }?.let { "TIN: $it" },
            "Currency: $currency"
        ).joinToString(" | ")
        val headers = listOf("SKU", "Product Name", "Category", "Unit", "Price ($currency)", "Stock")
        val rows = active.map { p ->
            listOf(
                p.sku,
                p.name,
                p.category.ifBlank { "General" },
                p.unit.ifBlank { "Pcs" },
                MoneyFormatter.format(p.sellingPriceMinor, currency),
                p.stockQty.toString()
            )
        }
        val inStockCount = active.count { it.stockQty > 0L }
        return ReceiptAndExportHelper.writeTabularReportPdfToUri(
            context = context,
            uri = uri,
            businessName = business.name.ifBlank { AppBrand.APP_NAME },
            businessMeta = meta,
            title = "Product Price List & Catalog",
            subtitle = "${active.size} active items",
            kpis = listOf(
                "Catalog Items" to active.size.toString(),
                "In Stock SKUs" to inStockCount.toString()
            ),
            headers = headers,
            rows = rows,
            rightAlignedColumns = setOf(4, 5),
            business = business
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
