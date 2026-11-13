package com.example.ui.export

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.AppBrand
import com.example.domain.model.Branch
import com.example.domain.model.Business
import com.example.domain.model.Product
import com.example.domain.model.Sale

object ReceiptAndExportHelper {

    fun buildThermalReceiptText(
        business: Business,
        branch: Branch?,
        sale: Sale
    ): String {
        val currency = business.currency.ifBlank { "TZS" }
        val width = if (business.printerWidthMm == 58L) 32 else 42
        val divider = "-".repeat(width)
        val sb = StringBuilder()
        sb.appendLine(business.name.uppercase())
        if (branch != null) sb.appendLine("Branch: ${branch.name} (${branch.code})")
        if (business.address.isNotBlank()) sb.appendLine(business.address)
        if (business.phone.isNotBlank()) sb.appendLine("Tel: ${business.phone}")
        if (business.tinNumber.isNotBlank()) sb.appendLine("TIN: ${business.tinNumber}")
        if (business.vatNumber.isNotBlank()) sb.appendLine("VRN/VAT: ${business.vatNumber}")
        sb.appendLine(divider)
        sb.appendLine("Receipt: ${sale.receiptNumber}")
        sb.appendLine("Date: ${MoneyFormatter.formatTimestamp(sale.createdAt, business.timezone)}")
        sb.appendLine("Cashier: ${sale.cashierName}")
        sb.appendLine("Customer: ${sale.customerName.ifBlank { "Walk-in" }}")
        sb.appendLine(divider)
        sale.items.forEach { item ->
            val name = item["name"] as? String ?: "Item"
            val qty = (item["qty"] as? Number)?.toLong() ?: 1L
            val price = (item["unitPriceMinor"] as? Number)?.toLong() ?: 0L
            val net = (item["netLineMinor"] as? Number)?.toLong() ?: (qty * price)
            sb.appendLine(name.take(width))
            sb.appendLine("  $qty x ${MoneyFormatter.format(price, currency)} = ${MoneyFormatter.format(net, currency)}")
        }
        sb.appendLine(divider)
        sb.appendLine("Subtotal: ${MoneyFormatter.format(sale.subtotalMinor, currency)}")
        if (sale.discountMinor > 0L) {
            sb.appendLine("Discount: -${MoneyFormatter.format(sale.discountMinor, currency)}")
        }
        sb.appendLine("Tax/VAT:  ${MoneyFormatter.format(sale.taxMinor, currency)}")
        sb.appendLine("TOTAL:    ${MoneyFormatter.format(sale.totalMinor, currency)}")
        sb.appendLine("Paid (${sale.paymentSummary}): ${MoneyFormatter.format(sale.paidMinor, currency)}")
        if (sale.balanceMinor > 0L) {
            sb.appendLine("Change:   ${MoneyFormatter.format(sale.balanceMinor, currency)}")
        }
        if (sale.refundedMinor > 0L) {
            sb.appendLine("Refunded: ${MoneyFormatter.format(sale.refundedMinor, currency)}")
        }
        sb.appendLine(divider)
        sb.appendLine("REF: ${sale.idempotencyKey.take(18)}")
        if (business.receiptFooter.isNotBlank()) {
            sb.appendLine(business.receiptFooter)
        }
        sb.appendLine(AppBrand.DEVELOPER_ATTRIBUTION)
        sb.appendLine(AppBrand.OFFICIAL_WEBSITE)
        return sb.toString()
    }

    fun printReceiptHtml(
        context: Context,
        business: Business,
        branch: Branch?,
        sale: Sale,
        isA4Invoice: Boolean
    ) {
        val currency = business.currency.ifBlank { "TZS" }
        val maxWidth = if (isA4Invoice) "760px" else if (business.printerWidthMm == 58L) "210px" else "300px"
        val rows = sale.items.joinToString("") { item ->
            val name = escapeHtml(item["name"] as? String ?: "Item")
            val qty = (item["qty"] as? Number)?.toLong() ?: 1L
            val price = (item["unitPriceMinor"] as? Number)?.toLong() ?: 0L
            val net = (item["netLineMinor"] as? Number)?.toLong() ?: (qty * price)
            "<tr><td>$name</td><td style='text-align:right;'>$qty</td><td style='text-align:right;'>${MoneyFormatter.format(price, currency)}</td><td style='text-align:right;'>${MoneyFormatter.format(net, currency)}</td></tr>"
        }
        val title = if (isA4Invoice) "TAX INVOICE" else "POS RECEIPT"
        val html = """
            <html><head><style>
            body { font-family: monospace; max-width: $maxWidth; margin: 0 auto; padding: 12px; color: #0F172A; }
            h2, p { margin: 2px 0; text-align: center; }
            table { width: 100%; border-collapse: collapse; margin-top: 8px; font-size: 12px; }
            th, td { padding: 4px 2px; border-bottom: 1px dashed #CBD5E1; text-align: left; }
            .totals { margin-top: 8px; font-size: 13px; }
            .bold { font-weight: bold; font-size: 15px; }
            .brand { margin-top: 10px; font-size: 11px; color: #475569; text-align: center; }
            </style></head><body>
            <h2>${escapeHtml(business.name)}</h2>
            <p>${escapeHtml(branch?.name ?: "")} | ${escapeHtml(business.address)}</p>
            <p>Tel: ${escapeHtml(business.phone)} | TIN: ${escapeHtml(business.tinNumber)} | VAT: ${escapeHtml(business.vatNumber)}</p>
            <hr/>
            <p class="bold">$title #${escapeHtml(sale.receiptNumber)}</p>
            <p>${MoneyFormatter.formatTimestamp(sale.createdAt, business.timezone)}</p>
            <p>Cashier: ${escapeHtml(sale.cashierName)} | Customer: ${escapeHtml(sale.customerName.ifBlank { "Walk-in" })}</p>
            <table>
              <tr><th>Item</th><th style='text-align:right;'>Qty</th><th style='text-align:right;'>Price</th><th style='text-align:right;'>Total</th></tr>
              $rows
            </table>
            <div class="totals">
              <div>Subtotal: ${MoneyFormatter.format(sale.subtotalMinor, currency)}</div>
              <div>Discount: -${MoneyFormatter.format(sale.discountMinor, currency)}</div>
              <div>Tax/VAT: ${MoneyFormatter.format(sale.taxMinor, currency)}</div>
              <div class="bold">GRAND TOTAL: ${MoneyFormatter.format(sale.totalMinor, currency)}</div>
              <div>Payment (${escapeHtml(sale.paymentSummary)}): ${MoneyFormatter.format(sale.paidMinor, currency)}</div>
              <div>Change: ${MoneyFormatter.format(sale.balanceMinor, currency)}</div>
            </div>
            <hr/>
            <p>Barcode Ref: ${escapeHtml(sale.receiptNumber)} (${escapeHtml(sale.idempotencyKey.take(12))})</p>
            <p>${escapeHtml(business.receiptFooter)}</p>
            <div class="brand">${escapeHtml(AppBrand.DEVELOPER_ATTRIBUTION)} &bull; ${escapeHtml(AppBrand.OFFICIAL_WEBSITE)}</div>
            </body></html>
        """.trimIndent()

        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val jobName = "${business.name} - ${sale.receiptNumber}"
                val adapter = view.createPrintDocumentAdapter(jobName)
                val attrs = if (isA4Invoice) {
                    PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
                } else {
                    PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.NA_INDEX_3X5).build()
                }
                printManager.print(jobName, adapter, attrs)
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/HTML", "UTF-8", null)
    }

    fun writeInvoicePdfToUri(
        context: Context,
        uri: Uri,
        business: Business,
        branch: Branch?,
        sale: Sale
    ): Result<Unit> {
        val receiptText = buildThermalReceiptText(business, branch, sale)
        return writeReportPdfToUri(
            context = context,
            uri = uri,
            title = "${business.name} — TAX INVOICE ${sale.receiptNumber}",
            lines = receiptText.lines()
        )
    }

    fun exportProductsCsv(products: List<Product>): String {
        val sb = StringBuilder()
        sb.appendLine("name,sku,barcode,category,brand,unit,purchasePriceMinor,sellingPriceMinor,wholesalePriceMinor,taxRateBps,stockQty,minStockLevel,batchNumber,expiryDateIso,requiresPrescription,manufacturer,registrationRef,isQuarantined")
        products.forEach { p ->
            sb.appendLine(
                listOf(
                    csvCell(p.name),
                    csvCell(p.sku),
                    csvCell(p.barcode),
                    csvCell(p.category),
                    csvCell(p.brand),
                    csvCell(p.unit),
                    p.purchasePriceMinor.toString(),
                    p.sellingPriceMinor.toString(),
                    p.wholesalePriceMinor.toString(),
                    p.taxRateBps.toString(),
                    p.stockQty.toString(),
                    p.minStockLevel.toString(),
                    csvCell(p.batchNumber),
                    csvCell(p.expiryDateIso),
                    p.requiresPrescription.toString(),
                    csvCell(p.manufacturer),
                    csvCell(p.registrationRef),
                    p.isQuarantined.toString()
                ).joinToString(",")
            )
        }
        sb.appendLine("# ${AppBrand.FOOTER_LINE}")
        return sb.toString()
    }

    fun parseProductsCsv(csvContent: String, branchId: String): List<Product> {
        val lines = csvContent.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        if (lines.size <= 1) return emptyList()
        return lines.drop(1).mapNotNull { line ->
            val cols = parseCsvLine(line)
            if (cols.size < 8) return@mapNotNull null
            Product(
                branchId = branchId,
                name = cols.getOrElse(0) { "" }.ifBlank { return@mapNotNull null },
                sku = cols.getOrElse(1) { "SKU-${System.currentTimeMillis()}" },
                barcode = cols.getOrElse(2) { "" },
                category = cols.getOrElse(3) { "General" },
                brand = cols.getOrElse(4) { "" },
                unit = cols.getOrElse(5) { "Pcs" },
                purchasePriceMinor = cols.getOrElse(6) { "0" }.toLongOrNull() ?: 0L,
                sellingPriceMinor = cols.getOrElse(7) { "0" }.toLongOrNull() ?: 0L,
                wholesalePriceMinor = cols.getOrElse(8) { cols.getOrElse(7) { "0" } }.toLongOrNull() ?: 0L,
                taxRateBps = cols.getOrElse(9) { "1800" }.toLongOrNull() ?: 1800L,
                stockQty = cols.getOrElse(10) { "0" }.toLongOrNull() ?: 0L,
                minStockLevel = cols.getOrElse(11) { "5" }.toLongOrNull() ?: 5L,
                batchNumber = cols.getOrElse(12) { "" },
                expiryDateIso = cols.getOrElse(13) { "" },
                requiresPrescription = cols.getOrElse(14) { "false" }.equals("true", ignoreCase = true),
                manufacturer = cols.getOrElse(15) { "" },
                registrationRef = cols.getOrElse(16) { "" },
                isQuarantined = cols.getOrElse(17) { "false" }.equals("true", ignoreCase = true),
                isActive = true
            )
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    fun exportSalesCsv(business: Business, sales: List<Sale>): String {
        val sb = StringBuilder()
        sb.appendLine("# ${AppBrand.APP_NAME} Sales Export | ${AppBrand.FOOTER_LINE}")
        sb.appendLine("receiptNumber,date,branchId,cashier,customer,status,subtotalMinor,discountMinor,taxMinor,totalMinor,paidMinor,refundedMinor,cogsMinor,paymentSummary,syncStatus")
        sales.forEach { s ->
            sb.appendLine(
                listOf(
                    csvCell(s.receiptNumber),
                    csvCell(MoneyFormatter.formatTimestamp(s.createdAt, business.timezone)),
                    csvCell(s.branchId),
                    csvCell(s.cashierName),
                    csvCell(s.customerName),
                    csvCell(s.status),
                    s.subtotalMinor.toString(),
                    s.discountMinor.toString(),
                    s.taxMinor.toString(),
                    s.totalMinor.toString(),
                    s.paidMinor.toString(),
                    s.refundedMinor.toString(),
                    s.costOfGoodsMinor.toString(),
                    csvCell(s.paymentSummary),
                    csvCell(s.syncStatus)
                ).joinToString(",")
            )
        }
        sb.appendLine("# ${AppBrand.FOOTER_LINE}")
        return sb.toString()
    }

    fun writeReportPdfToUri(
        context: Context,
        uri: Uri,
        title: String,
        lines: List<String>
    ): Result<Unit> {
        return try {
            val doc = PdfDocument()
            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageNum).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas

            val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true }
            val bodyPaint = Paint().apply { textSize = 11f }
            val footerPaint = Paint().apply { textSize = 9f; alpha = 180 }

            fun drawPageFooter(c: android.graphics.Canvas, pageIdx: Int) {
                c.drawText(
                    "${AppBrand.APP_NAME} | ${AppBrand.FOOTER_LINE} | Page $pageIdx",
                    40f,
                    824f,
                    footerPaint
                )
            }

            var y = 48f
            canvas.drawText(title, 40f, y, titlePaint)
            y += 28f

            for (line in lines) {
                if (y > 790f) {
                    drawPageFooter(canvas, pageNum)
                    doc.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageNum).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    y = 48f
                }
                canvas.drawText(line.take(92), 40f, y, bodyPaint)
                y += 18f
            }
            drawPageFooter(canvas, pageNum)
            doc.finishPage(page)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                doc.writeTo(out)
            }
            doc.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun csvCell(raw: String): String = "\"${raw.replace("\"", "\"\"")}\""

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
