package com.example.ui.export

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.domain.engines.CommerceIdentityEngine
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
        val upiCode = CommerceIdentityEngine.generateUpiCode(
            "REC",
            sale.businessId.ifBlank { business.id },
            sale.id.ifBlank { sale.receiptNumber }
        )
        sb.appendLine("REF: ${sale.idempotencyKey.take(18)}")
        sb.appendLine("QR UPI: $upiCode")
        if (business.receiptFooter.isNotBlank()) {
            sb.appendLine(business.receiptFooter)
        }
        sb.appendLine(AppBrand.DEVELOPER_ATTRIBUTION)
        sb.appendLine(AppBrand.OFFICIAL_WEBSITE)
        return sb.toString()
    }

    fun buildReceiptHtml(
        business: Business,
        branch: Branch?,
        sale: Sale,
        isA4Invoice: Boolean
    ): String {
        val currency = business.currency.ifBlank { "TZS" }
        val maxWidth = if (isA4Invoice) "760px" else if (business.printerWidthMm == 58L) "210px" else "300px"
        val qrModulePx = when (business.receiptQrSize.uppercase()) {
            "SMALL" -> 1
            "STANDARD" -> if (isA4Invoice) 3 else 2
            else -> 2
        }
        val qrPayload = CommerceIdentityEngine.buildReceiptVerificationPayload(sale, currency)
        val upiCode = CommerceIdentityEngine.generateUpiCode(
            "REC",
            sale.businessId.ifBlank { business.id },
            sale.id.ifBlank { sale.receiptNumber }
        )
        val qrSvg = if (business.showQrOnReceipt) {
            CommerceIdentityEngine.encodeQrSvg(qrPayload, modulePx = qrModulePx, quietZoneModules = 1)
        } else ""
        val logoHtml = if (business.showLogoOnReceipt && business.logoBase64.isNotBlank()) {
            val mime = if (business.logoBase64.trimStart().startsWith("iVBOR")) "image/png" else "image/jpeg"
            """<img src="data:$mime;base64,${business.logoBase64}" style="width:42px;height:42px;object-fit:contain;border-radius:6px;display:block;margin:0 auto 6px;border:1px solid #E2E8F0;background:#FFFFFF;padding:2px;" alt="Logo" />"""
        } else ""
        val headerNoteHtml = if (business.receiptHeaderNote.isNotBlank()) {
            """<p style="font-size:10px;color:#475569;font-style:italic;">${escapeHtml(business.receiptHeaderNote)}</p>"""
        } else ""
        val qrSectionHtml = if (business.showQrOnReceipt) {
            """
            <div class="qr-row">
              <div class="qr-svg-wrap">$qrSvg</div>
              <div class="qr-caption"><strong>Verify Receipt</strong><br/>UPI: ${escapeHtml(upiCode)}<br/>Ref: ${escapeHtml(sale.idempotencyKey.take(12))}</div>
            </div>
            """.trimIndent()
        } else ""
        val rows = sale.items.joinToString("") { item ->
            val name = escapeHtml(item["name"] as? String ?: "Item")
            val qty = (item["qty"] as? Number)?.toLong() ?: 1L
            val price = (item["unitPriceMinor"] as? Number)?.toLong() ?: 0L
            val net = (item["netLineMinor"] as? Number)?.toLong() ?: (qty * price)
            "<tr><td>$name</td><td style='text-align:right;'>$qty</td><td style='text-align:right;'>${MoneyFormatter.format(price, currency)}</td><td style='text-align:right;'>${MoneyFormatter.format(net, currency)}</td></tr>"
        }
        val title = if (isA4Invoice) "TAX INVOICE" else "POS RECEIPT"
        return """
            <html><head><style>
            body { font-family: monospace; max-width: $maxWidth; margin: 0 auto; padding: 12px; color: #0F172A; }
            h2, p { margin: 2px 0; text-align: center; }
            table { width: 100%; border-collapse: collapse; margin-top: 8px; font-size: 12px; }
            th, td { padding: 4px 2px; border-bottom: 1px dashed #CBD5E1; text-align: left; }
            .totals { margin-top: 8px; font-size: 13px; }
            .bold { font-weight: bold; font-size: 15px; }
            .qr-row { display: flex; align-items: center; justify-content: center; gap: 10px; margin: 10px auto 6px; padding: 6px 8px; border: 1px solid #E2E8F0; border-radius: 6px; background: #FFFFFF; }
            .qr-svg-wrap { flex-shrink: 0; line-height: 0; }
            .qr-caption { font-size: 9px; color: #334155; text-align: left; line-height: 1.35; word-break: break-word; }
            .brand { margin-top: 8px; font-size: 10px; color: #64748B; text-align: center; }
            </style></head><body>
            $logoHtml
            <h2>${escapeHtml(business.name)}</h2>
            $headerNoteHtml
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
            $qrSectionHtml
            <p>${escapeHtml(business.receiptFooter)}</p>
            <div class="brand">${escapeHtml(AppBrand.DEVELOPER_ATTRIBUTION)} &bull; ${escapeHtml(AppBrand.OFFICIAL_WEBSITE)}</div>
            </body></html>
        """.trimIndent()
    }

    fun printReceiptHtml(
        context: Context,
        business: Business,
        branch: Branch?,
        sale: Sale,
        isA4Invoice: Boolean
    ) {
        val html = buildReceiptHtml(business, branch, sale, isA4Invoice)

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
        val currency = business.currency.ifBlank { "TZS" }
        val receiptText = buildThermalReceiptText(business, branch, sale)
        val qrPayload = CommerceIdentityEngine.buildReceiptVerificationPayload(sale, currency)
        val upiCode = CommerceIdentityEngine.generateUpiCode(
            "REC",
            sale.businessId.ifBlank { business.id },
            sale.id.ifBlank { sale.receiptNumber }
        )
        return writeReportPdfToUri(
            context = context,
            uri = uri,
            title = "${business.name} — TAX INVOICE ${sale.receiptNumber}",
            lines = receiptText.lines(),
            qrContent = if (business.showQrOnReceipt) qrPayload else null,
            qrCaption = if (business.showQrOnReceipt) "Scan QR to verify receipt • $upiCode" else null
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
        lines: List<String>,
        qrContent: String? = null,
        qrCaption: String? = null
    ): Result<Unit> {
        return try {
            val pdfBytesResult = runCatching {
                val doc = PdfDocument()
                try {
                    var pageNum = 1
                    var pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageNum).create()
                    var page = doc.startPage(pageInfo)
                    var canvas = page.canvas

                    val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true }
                    val bodyPaint = Paint().apply { textSize = 11f }
                    val footerPaint = Paint().apply { textSize = 9f; alpha = 180 }
                    val qrDarkPaint = Paint().apply { color = android.graphics.Color.BLACK; style = Paint.Style.FILL }
                    val qrLightPaint = Paint().apply { color = android.graphics.Color.WHITE; style = Paint.Style.FILL }
                    val qrBorderPaint = Paint().apply {
                        color = android.graphics.Color.LTGRAY
                        style = Paint.Style.STROKE
                        strokeWidth = 1f
                    }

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

                    if (!qrContent.isNullOrBlank()) {
                        val qrBoxSize = 72f
                        if (y + qrBoxSize + 36f > 800f) {
                            drawPageFooter(canvas, pageNum)
                            doc.finishPage(page)
                            pageNum++
                            pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageNum).create()
                            page = doc.startPage(pageInfo)
                            canvas = page.canvas
                            y = 48f
                        }
                        y += 10f
                        val qrLeft = 40f
                        canvas.drawRect(qrLeft, y, qrLeft + qrBoxSize, y + qrBoxSize, qrLightPaint)
                        canvas.drawRect(qrLeft, y, qrLeft + qrBoxSize, y + qrBoxSize, qrBorderPaint)
                        val matrix = CommerceIdentityEngine.encodeQrMatrix(qrContent)
                        val n = matrix.size
                        if (n > 0) {
                            val pad = 8f
                            val cell = (qrBoxSize - pad * 2f) / n.toFloat()
                            for (r in 0 until n) {
                                for (c in 0 until n) {
                                    if (matrix[r][c]) {
                                        val x0 = qrLeft + pad + c * cell
                                        val y0 = y + pad + r * cell
                                        canvas.drawRect(x0, y0, x0 + cell + 0.35f, y0 + cell + 0.35f, qrDarkPaint)
                                    }
                                }
                            }
                        }
                        if (!qrCaption.isNullOrBlank()) {
                            canvas.drawText(qrCaption.take(64), qrLeft + qrBoxSize + 14f, y + 26f, bodyPaint)
                            canvas.drawText(qrContent.take(56), qrLeft + qrBoxSize + 14f, y + 46f, footerPaint)
                        }
                    }

                    drawPageFooter(canvas, pageNum)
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
                    buildMinimalPdfWithQrBytes(title, lines, qrContent, qrCaption)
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

    private fun buildMinimalPdfWithQrBytes(
        title: String,
        lines: List<String>,
        qrContent: String?,
        qrCaption: String?
    ): ByteArray {
        fun pdfAscii(s: String): String = buildString {
            for (ch in s) {
                val c = if (ch.code in 32..126) ch else ' '
                if (c == '\\' || c == '(' || c == ')') append('\\')
                append(c)
            }
        }

        val stream = StringBuilder()
        stream.append("BT\n/F1 14 Tf\n40 796 Td\n(").append(pdfAscii(title.take(78))).append(") Tj\nET\n")
        var y = 770f
        for (line in lines.take(36)) {
            if (y < 190f) break
            stream.append("BT\n/F1 10 Tf\n40 ").append(y).append(" Td\n(")
                .append(pdfAscii(line.take(86))).append(") Tj\nET\n")
            y -= 14f
        }
        if (!qrContent.isNullOrBlank()) {
            val qrSize = 72f
            val qrLeft = 40f
            val qrBottom = (y - qrSize - 12f).coerceAtLeast(52f)
            stream.append("q\n1 1 1 rg\n").append(qrLeft).append(' ').append(qrBottom).append(' ')
                .append(qrSize).append(' ').append(qrSize).append(" re f\n0 0 0 rg\n")
            val matrix = CommerceIdentityEngine.encodeQrMatrix(qrContent)
            val n = matrix.size
            if (n > 0) {
                val pad = 6f
                val cell = (qrSize - pad * 2f) / n.toFloat()
                for (r in 0 until n) {
                    for (c in 0 until n) {
                        if (matrix[r][c]) {
                            val x0 = qrLeft + pad + c * cell
                            val y0 = qrBottom + qrSize - pad - (r + 1) * cell
                            stream.append(x0).append(' ').append(y0).append(' ')
                                .append(cell).append(' ').append(cell).append(" re f\n")
                        }
                    }
                }
            }
            stream.append("Q\n")
            if (!qrCaption.isNullOrBlank()) {
                stream.append("BT\n/F1 10 Tf\n").append(qrLeft + qrSize + 14f).append(' ')
                    .append(qrBottom + qrSize - 20f).append(" Td\n(")
                    .append(pdfAscii(qrCaption.take(64))).append(") Tj\nET\n")
                stream.append("BT\n/F1 8 Tf\n").append(qrLeft + qrSize + 14f).append(' ')
                    .append(qrBottom + qrSize - 36f).append(" Td\n(")
                    .append(pdfAscii(qrContent.take(64))).append(") Tj\nET\n")
            }
        }
        stream.append("BT\n/F1 8 Tf\n40 24 Td\n(")
            .append(pdfAscii("${AppBrand.APP_NAME} | ${AppBrand.FOOTER_LINE}"))
            .append(") Tj\nET\n")

        val contentBytes = stream.toString().toByteArray(Charsets.US_ASCII)
        val out = java.io.ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        writeAscii("%PDF-1.4\n")
        offsets.add(out.size())
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        offsets.add(out.size())
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")
        offsets.add(out.size())
        writeAscii("3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n")
        offsets.add(out.size())
        writeAscii("4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")
        offsets.add(out.size())
        writeAscii("5 0 obj\n<< /Length ${contentBytes.size} >>\nstream\n")
        out.write(contentBytes)
        writeAscii("\nendstream\nendobj\n")
        val xrefPos = out.size()
        writeAscii("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { off ->
            writeAscii(off.toString().padStart(10, '0') + " 00000 n \n")
        }
        writeAscii("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        return out.toByteArray()
    }

    private fun csvCell(raw: String): String = "\"${raw.replace("\"", "\"\"")}\""

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
