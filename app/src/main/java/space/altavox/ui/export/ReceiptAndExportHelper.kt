package space.altavox.ui.export

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.content.FileProvider
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument

enum class InvoiceShareFormat(val extension: String, val mimeType: String) {
    PNG("png", "image/png"),
    JPG("jpg", "image/jpeg"),
    PDF("pdf", "application/pdf")
}

object ReceiptAndExportHelper {

    private const val MAX_SHARED_IMAGE_PIXELS = 12_000_000
    private const val SHARE_TAG = "ReceiptAndExport"

    fun shareInvoiceFile(
        context: Context,
        business: Business,
        branch: Branch?,
        sale: Sale,
        format: InvoiceShareFormat,
        templateStyle: UniversalInvoiceTemplateStyle? = null,
        customer: Customer? = null,
        bankAccounts: List<BankAccount> = emptyList(),
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        runCatching {
            val outputDirectory = java.io.File(context.cacheDir, "shared_invoices")
            if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
                error("Unable to prepare invoice sharing")
            }
            val expiry = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            outputDirectory.listFiles()?.filter { it.lastModified() < expiry }?.forEach { it.delete() }
            val baseName = sale.receiptNumber
                .ifBlank { "invoice" }
                .replace(Regex("[^A-Za-z0-9._-]+"), "_")
                .trim('_', '.', '-')
                .take(48)
                .ifBlank { "invoice" }
            val outputFile = java.io.File(
                outputDirectory,
                "${baseName}_${System.currentTimeMillis()}.${format.extension}"
            )

            val selectedStyle = templateStyle ?: UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle)
            val exportBusiness = if (selectedStyle == UniversalInvoiceTemplateStyle.THERMAL_80MM) {
                business.copy(invoiceTemplateStyle = selectedStyle.code)
            } else {
                business
            }
            val exportStyle = selectedStyle.takeUnless { it == UniversalInvoiceTemplateStyle.THERMAL_80MM }
            if (format == InvoiceShareFormat.PDF) {
                val result = writeInvoicePdfToUri(
                    context = context,
                    uri = Uri.fromFile(outputFile),
                    business = exportBusiness,
                    branch = branch,
                    sale = sale,
                    overrideStyle = exportStyle,
                    customer = customer,
                    bankAccounts = bankAccounts
                )
                result.fold(
                    onSuccess = { shareGeneratedInvoice(context, outputFile, format, onResult) },
                    onFailure = { outputFile.delete(); onResult(Result.failure(it)) }
                )
            } else {
                val temporaryPdf = java.io.File(outputDirectory, "${baseName}_${System.currentTimeMillis()}_render.pdf")
                Thread({
                    val result = runCatching {
                        writeInvoicePdfToUri(
                            context = context,
                            uri = Uri.fromFile(temporaryPdf),
                            business = exportBusiness,
                            branch = branch,
                            sale = sale,
                            overrideStyle = exportStyle,
                            customer = customer,
                            bankAccounts = bankAccounts
                        ).getOrThrow()
                        renderInvoiceImageFromPdf(temporaryPdf, outputFile, format).getOrThrow()
                    }
                    temporaryPdf.delete()
                    result.onFailure { outputFile.delete() }
                    Handler(Looper.getMainLooper()).post {
                        result.fold(
                            onSuccess = { shareGeneratedInvoice(context, outputFile, format, onResult) },
                            onFailure = { onResult(Result.failure(it)) }
                        )
                    }
                }, "invoice-image-export").start()
            }
        }.onFailure { onResult(Result.failure(it)) }
    }

    private fun shareGeneratedInvoice(
        context: Context,
        file: java.io.File,
        format: InvoiceShareFormat,
        onResult: (Result<Unit>) -> Unit
    ) {
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
                clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Share invoice as ${format.name}").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.fold(
            onSuccess = { onResult(Result.success(Unit)) },
            onFailure = { file.delete(); onResult(Result.failure(it)) }
        )
    }

    private fun renderInvoiceImageFromPdf(
        pdfFile: java.io.File,
        outputFile: java.io.File,
        format: InvoiceShareFormat
    ): Result<Unit> = runCatching {
        require(format != InvoiceShareFormat.PDF) { "Choose an image format for image rendering." }
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                require(renderer.pageCount > 0) { "The invoice PDF has no pages." }
                val pageSizes = (0 until renderer.pageCount).map { index ->
                    val page = renderer.openPage(index)
                    try {
                        page.width to page.height
                    } finally {
                        page.close()
                    }
                }
                val totalPageArea = pageSizes.sumOf { (width, height) -> width.toLong() * height.toLong() }
                val totalNativeHeight = pageSizes.sumOf { it.second.toLong() }
                val widestPage = pageSizes.maxOf { it.first }
                val scaleForPixels = kotlin.math.sqrt(MAX_SHARED_IMAGE_PIXELS.toDouble() / totalPageArea).toFloat()
                val scaleForDimensions = 12_000f / maxOf(widestPage.toFloat(), totalNativeHeight.toFloat())
                val scale = minOf(1.5f, scaleForPixels * 0.96f, scaleForDimensions * 0.98f)
                    .coerceAtLeast(0.05f)
                val pageWidths = pageSizes.map { (width, _) -> (width * scale).toInt().coerceAtLeast(1) }
                val pageHeights = pageSizes.map { (_, height) -> (height * scale).toInt().coerceAtLeast(1) }
                val bitmapWidth = pageWidths.maxOrNull() ?: error("The invoice PDF has no pages.")
                val bitmapHeight = pageHeights.sum()
                check(bitmapWidth.toLong() * bitmapHeight <= MAX_SHARED_IMAGE_PIXELS) {
                    "Invoice image is too large to share. Choose PDF or a shorter invoice."
                }
                val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    var top = 0
                    pageSizes.indices.forEach { index ->
                        val page = renderer.openPage(index)
                        try {
                            val pageWidth = pageWidths[index]
                            val pageHeight = pageHeights[index]
                            val left = (bitmapWidth - pageWidth) / 2
                            val clip = Rect(left, top, left + pageWidth, top + pageHeight)
                            val transform = Matrix().apply {
                                setScale(scale, scale)
                                postTranslate(left.toFloat(), top.toFloat())
                            }
                            page.render(bitmap, clip, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            top += pageHeight
                        } finally {
                            page.close()
                        }
                    }
                    check(bitmapContainsInvoiceContent(bitmap)) {
                        "The invoice image rendered blank. Try another template or share as PDF."
                    }
                    val imageFormat = if (format == InvoiceShareFormat.PNG) {
                        Bitmap.CompressFormat.PNG
                    } else {
                        Bitmap.CompressFormat.JPEG
                    }
                    outputFile.outputStream().use { stream ->
                        check(bitmap.compress(imageFormat, 94, stream)) {
                            "Unable to encode invoice image"
                        }
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun bitmapContainsInvoiceContent(bitmap: Bitmap): Boolean {
        for (y in 0 until bitmap.height step 2) {
            for (x in 0 until bitmap.width step 2) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.red(pixel) < 248 || Color.green(pixel) < 248 || Color.blue(pixel) < 248) return true
            }
        }
        return false
    }

    private fun taxBreakdownLines(business: Business, sale: Sale, currency: String): List<String> {
        if (!sale.taxEnabled) return listOf("Tax/VAT (off): ${MoneyFormatter.format(0L, currency)}")
        if (!business.taxInclusivePricing) {
            return listOf("Tax/VAT added: ${MoneyFormatter.format(sale.taxMinor, currency)}")
        }

        val taxableValue = (sale.subtotalMinor - sale.discountMinor - sale.taxMinor).coerceAtLeast(0L)
        val rateBps = sale.items.asSequence()
            .filter { it["taxEnabled"] as? Boolean != false }
            .mapNotNull { (it["taxRateBps"] as? Number)?.toLong() }
            .distinct()
            .sorted()
            .toList()
            .ifEmpty { listOf(business.taxRateBps) }
        val rateLabel = rateBps.joinToString(", ") { rate ->
            String.format(java.util.Locale.US, "%.1f%%", rate / 100.0)
        }
        return listOf(
            "Taxable value (excluding VAT): ${MoneyFormatter.format(taxableValue, currency)}",
            "VAT included ($rateLabel): ${MoneyFormatter.format(sale.taxMinor, currency)}"
        )
    }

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
        sb.appendLine("Date: ${MoneyFormatter.formatTimestamp(sale.createdAt, business.timezone, business.dateFormat, business.timeFormat)}")
        sb.appendLine("Cashier: ${sale.cashierName}")
        sb.appendLine("Mteja / Customer: ${sale.customerName.ifBlank { "Walk-in" }}")
        if (sale.customerPhone.isNotBlank()) sb.appendLine("Simu / Phone: ${sale.customerPhone}")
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
        val subtotalLabel = if (sale.taxEnabled && business.taxInclusivePricing) "Subtotal (tax inclusive)" else "Subtotal"
        sb.appendLine("$subtotalLabel: ${MoneyFormatter.format(sale.subtotalMinor, currency)}")
        if (sale.discountMinor > 0L) {
            sb.appendLine("Discount: -${MoneyFormatter.format(sale.discountMinor, currency)}")
        }
        taxBreakdownLines(business, sale, currency).forEach(sb::appendLine)
        sb.appendLine("TOTAL:    ${MoneyFormatter.format(sale.totalMinor, currency)}")
        sb.appendLine("Paid (${sale.paymentSummary}): ${MoneyFormatter.format(sale.paidMinor, currency)}")
  val balanceDueMinor = sale.balanceDueMinor.takeIf { it > 0L }
  ?: (sale.totalMinor - sale.paidMinor).coerceAtLeast(0L)
  val changeDueMinor = sale.changeDueMinor.takeIf { it > 0L }
  ?: (sale.paidMinor - sale.totalMinor).coerceAtLeast(0L)
  sb.appendLine("Change:   ${MoneyFormatter.format(changeDueMinor, currency)}")
        sb.appendLine("Balance:  ${MoneyFormatter.format(balanceDueMinor, currency)}")
        if (sale.repeatVisitCouponCode.isNotBlank()) {
            sb.appendLine("Your repeat-visit coupon: ${sale.repeatVisitCouponCode}")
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
            CommerceIdentityEngine.encodeQrSvg(
                qrPayload,
                modulePx = qrModulePx,
                quietZoneModules = 1,
                logoBase64 = business.logoBase64.takeIf { business.showLogoOnQr }
            )
        } else ""
        val logoHtml = if (business.showLogoOnReceipt && (business.logoBase64.isNotBlank() || business.logoUrl.isNotBlank())) {
            val remoteUrl = business.logoUrl.trim().takeIf {
                it.startsWith("https://firebasestorage.googleapis.com/") && !it.contains('"')
            }
            val imageSource = remoteUrl ?: run {
                val mime = if (business.logoBase64.trimStart().startsWith("iVBOR")) "image/png" else "image/jpeg"
                "data:$mime;base64,${business.logoBase64}"
            }
            """<img src="${escapeHtml(imageSource)}" style="width:42px;height:42px;object-fit:cover;border-radius:50%;display:block;margin:0 auto 6px;border:1px solid #CBD5E1;background:#FFFFFF;" alt="Logo" />"""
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
        val taxSummaryHtml = taxBreakdownLines(business, sale, currency).joinToString("") { line ->
            "<div>${escapeHtml(line)}</div>"
        }
        val title = if (isA4Invoice) "TAX INVOICE" else "POS RECEIPT"
        val subtotalLabel = if (sale.taxEnabled && business.taxInclusivePricing) "Subtotal (tax inclusive)" else "Subtotal"
        val style = UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle)
        val accent = UniversalInvoiceTemplateEngine.resolveAccentColorHex(business, style)
        val frameCss = if (isA4Invoice) {
            when (style) {
                UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> "border: 3px double $accent; padding: 14px;"
                UniversalInvoiceTemplateStyle.EXECUTIVE_SIDEBAR -> "border: 1px solid #CBD5E1; border-left: 8px solid $accent; padding: 14px;"
                UniversalInvoiceTemplateStyle.PREMIUM_GOLD -> "border: 1.5px solid $accent; background: #FFFDF7; padding: 14px;"
                else -> "border: 1px solid #CBD5E1; border-top: 4px solid $accent; border-radius: 6px; padding: 14px;"
            }
        } else {
            "border-top: 3px solid $accent; border-bottom: 3px solid $accent; padding-top: 8px; padding-bottom: 8px;"
        }
        val typeCategoryLabel = UniversalInvoiceTemplateEngine.buildBusinessTypeCategoryLabel(business)
        val signatureImgHtml = UniversalInvoiceTemplateEngine.buildSafeSignatureImgHtml(
            business = business,
            inlineStyle = "max-width:150px;max-height:46px;object-fit:contain;display:block;margin:0 auto 4px;background:#FFFFFF;padding:2px;border-radius:3px;"
        )
        val sigBlockHtml = if (business.showSignatureOnInvoice) {
            """<div style="text-align:center;margin:8px 0 4px;">$signatureImgHtml<div style="font-size:9.5px;color:#334155;border-top:1px dashed #94A3B8;display:inline-block;padding:3px 12px 0;margin-top:2px;">${escapeHtml(business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" })}</div></div>"""
        } else ""
        return """
            <html><head><style>
            body { font-family: monospace; max-width: $maxWidth; margin: 0 auto; padding: 12px; color: #0F172A; }
            .receipt-frame { $frameCss }
            h2, p { margin: 2px 0; text-align: center; }
            h2 { color: $accent; }
            table { width: 100%; border-collapse: collapse; margin-top: 8px; font-size: 12px; }
            th, td { padding: 4px 2px; border-bottom: 1px dashed #CBD5E1; text-align: left; }
            th { color: $accent; }
            .totals { margin-top: 8px; font-size: 13px; }
            .bold { font-weight: bold; font-size: 15px; color: $accent; }
            .qr-row { display: flex; align-items: center; justify-content: center; gap: 10px; margin: 10px auto 6px; padding: 6px 8px; border: 1px solid ${accent}44; border-radius: 6px; background: #FFFFFF; }
            .qr-svg-wrap { flex-shrink: 0; line-height: 0; }
            .qr-caption { font-size: 9px; color: #334155; text-align: left; line-height: 1.35; word-break: break-word; }
            </style></head><body><div class="receipt-frame">
            $logoHtml
            <h2>${escapeHtml(business.name)}</h2>
            ${if (typeCategoryLabel.isNotBlank()) """<p style="font-size:10px;color:#475569;">${escapeHtml(typeCategoryLabel)}</p>""" else ""}
            $headerNoteHtml
            <p>${escapeHtml(branch?.name ?: "")} | ${escapeHtml(business.address)}</p>
            <p>Tel: ${escapeHtml(business.phone)} | TIN: ${escapeHtml(business.tinNumber)} | VAT: ${escapeHtml(business.vatNumber)}</p>
            <hr style="border:none;border-top:1px dashed ${accent}88;"/>
            <p class="bold">$title #${escapeHtml(sale.receiptNumber)}</p>
            <p>${MoneyFormatter.formatTimestamp(sale.createdAt, business.timezone, business.dateFormat, business.timeFormat)}</p>
            <p>Cashier: ${escapeHtml(sale.cashierName)} | Customer: ${escapeHtml(sale.customerName.ifBlank { "Walk-in" })}</p>
            ${if (sale.customerPhone.isNotBlank()) "<p>Simu / Phone: ${escapeHtml(sale.customerPhone)}</p>" else ""}
            ${if (sale.repeatVisitCouponCode.isNotBlank()) "<p><strong>Kuponi ya ziara inayofuata / Repeat-visit coupon: ${escapeHtml(sale.repeatVisitCouponCode)}</strong></p>" else ""}
            <table>
              <tr><th>Item</th><th style='text-align:right;'>Qty</th><th style='text-align:right;'>Price</th><th style='text-align:right;'>Total</th></tr>
              $rows
            </table>
            <div class="totals">
              <div>$subtotalLabel: ${MoneyFormatter.format(sale.subtotalMinor, currency)}</div>
              <div>Discount: -${MoneyFormatter.format(sale.discountMinor, currency)}</div>
              $taxSummaryHtml
              <div class="bold">GRAND TOTAL: ${MoneyFormatter.format(sale.totalMinor, currency)}</div>
              <div>Payment (${escapeHtml(sale.paymentSummary)}): ${MoneyFormatter.format(sale.paidMinor, currency)}</div>
              <div>Change: ${MoneyFormatter.format(sale.changeDueMinor.takeIf { it > 0L } ?: (sale.paidMinor - sale.totalMinor).coerceAtLeast(0L), currency)}</div>
  <div>Balance: ${MoneyFormatter.format(sale.balanceDueMinor.takeIf { it > 0L } ?: (sale.totalMinor - sale.paidMinor).coerceAtLeast(0L), currency)}</div>
            </div>
            <hr style="border:none;border-top:1px dashed ${accent}88;"/>
            $qrSectionHtml
            $sigBlockHtml
            <p>${escapeHtml(business.receiptFooter)}</p>
            </div></body></html>
        """.trimIndent()
    }

    fun printReceiptHtml(
        context: Context,
        business: Business,
        branch: Branch?,
        sale: Sale,
        isA4Invoice: Boolean,
        overrideStyle: UniversalInvoiceTemplateStyle? = null,
        customer: Customer? = null,
        bankAccounts: List<BankAccount> = emptyList()
    ) {
        val style = overrideStyle ?: if (isA4Invoice) {
            UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle).let {
                if (it == UniversalInvoiceTemplateStyle.THERMAL_80MM) UniversalInvoiceTemplateStyle.MODERN_ACCENT else it
            }
        } else null
        val html = if (style != null) {
            val payload = UniversalInvoiceTemplateEngine.fromSale(business, sale, customer)
            UniversalInvoiceTemplateEngine.buildStyledHtml(
                business = business,
                branch = branch,
                payload = payload,
                overrideStyle = style,
                bankAccounts = bankAccounts
            )
        } else {
            buildReceiptHtml(business, branch, sale, isA4Invoice)
        }
        val printAsA4 = if (style != null) style != UniversalInvoiceTemplateStyle.THERMAL_80MM else isA4Invoice
        printHtmlDocument(context, "${business.name} - ${sale.receiptNumber}", html, printAsA4)
    }

    @Suppress("DEPRECATION")
    fun printHtmlDocument(
        context: Context,
        jobName: String,
        html: String,
        isA4: Boolean = true
    ) {
        val webView = WebView(context).apply {
            settings.apply {
                javaScriptEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                allowFileAccessFromFileURLs = false
                allowUniversalAccessFromFileURLs = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = true

            override fun onPageFinished(view: WebView, url: String) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val adapter = view.createPrintDocumentAdapter(jobName)
                val attrs = if (isA4) {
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
        sale: Sale,
        overrideStyle: UniversalInvoiceTemplateStyle? = null,
        customer: Customer? = null,
        bankAccounts: List<BankAccount> = emptyList()
    ): Result<Unit> {
        val resolvedStyle = overrideStyle ?: UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle)
        if (overrideStyle != null || resolvedStyle != UniversalInvoiceTemplateStyle.THERMAL_80MM) {
            val payload = UniversalInvoiceTemplateEngine.fromSale(business, sale, customer)
            return UniversalInvoiceTemplateEngine.writeStyledInvoicePdfToUri(
                context = context,
                uri = uri,
                business = business,
                branch = branch,
                payload = payload,
                bankAccounts = bankAccounts,
                overrideStyle = resolvedStyle
            )
        }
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
        sb.appendLine("# ${AppBrand.APP_NAME} Sales Export")
        sb.appendLine("receiptNumber,date,branchId,cashier,customer,status,subtotalMinor,discountMinor,taxMinor,totalMinor,paidMinor,refundedMinor,cogsMinor,paymentSummary,syncStatus")
        sales.forEach { s ->
            sb.appendLine(
                listOf(
                    csvCell(s.receiptNumber),
                    csvCell(MoneyFormatter.formatTimestamp(s.createdAt, business.timezone, business.dateFormat, business.timeFormat)),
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
                            "${AppBrand.APP_NAME} | Page $pageIdx",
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

    internal fun buildMinimalPdfFallback(
        title: String,
        lines: List<String>,
        qrContent: String?,
        qrCaption: String?
    ): ByteArray = buildMinimalPdfWithQrBytes(title, lines, qrContent, qrCaption)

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

    fun createMultiChannelTextShareIntent(phone: String, subject: String, text: String): Intent {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(
            shareIntent,
            "$subject — WhatsApp, Telegram, Facebook, or more"
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val digits = toInternationalPhoneDigits(phone)
        if (digits != null) {
            val whatsappIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/$digits?text=${Uri.encode(text)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(whatsappIntent))
        }
        return chooser
    }

    private fun toInternationalPhoneDigits(phone: String): String? {
        val trimmed = phone.trim()
        if (trimmed.isEmpty() || trimmed.any { it !in '0'..'9' && it !in "+ -()" }) {
            return null
        }
        if (trimmed.count { it == '+' } > 1 || ('+' in trimmed && !trimmed.startsWith('+'))) return null

        val digits = trimmed.filter(Char::isDigit)
        val explicitInternational = trimmed.startsWith('+') || (digits.length in 11..15 && digits.firstOrNull() != '0')
        return digits.takeIf { explicitInternational && it.length in 8..15 && it.firstOrNull() != '0' }
    }

    fun shareTextViaIntent(context: Context, subject: String, text: String) {
        val chooser = createMultiChannelTextShareIntent("", subject, text)
        startShareActivity(context, chooser)
    }

    fun shareWhatsAppOrReminder(context: Context, phone: String, subject: String, message: String) {
        val chooser = createMultiChannelTextShareIntent(phone, subject, message)
        startShareActivity(context, chooser)
    }

    private fun startShareActivity(context: Context, chooser: Intent) {
        try {
            context.startActivity(chooser)
        } catch (error: ActivityNotFoundException) {
            Log.e(SHARE_TAG, "No compatible app is available to share this content", error)
            Toast.makeText(context, "No compatible app is available to share this content.", Toast.LENGTH_LONG).show()
        } catch (error: SecurityException) {
            Log.e(SHARE_TAG, "Sharing this content was blocked by the system", error)
            Toast.makeText(context, "Sharing this content was blocked by the system.", Toast.LENGTH_LONG).show()
        }
    }

    fun buildSaleDocumentText(business: Business, doc: SaleDocument): String {
        val currency = business.currency.ifBlank { "TZS" }
        val docLabel = when (doc.docType) {
            "SALE_ORDER" -> "SALE ORDER"
            "PROFORMA" -> "PRO-FORMA INVOICE"
            "DELIVERY_CHALLAN" -> "DELIVERY CHALLAN"
            else -> "RECURRING INVOICE"
        }
        val sb = StringBuilder()
        sb.appendLine("${business.name.uppercase()} — $docLabel")
        sb.appendLine("Doc #: ${doc.docNumber} | Status: ${doc.status}")
        sb.appendLine("Customer: ${doc.customerName.ifBlank { "Walk-in" }} ${if (doc.customerPhone.isNotBlank()) "(${doc.customerPhone})" else ""}")
        if (doc.shippingAddress.isNotBlank()) sb.appendLine("Address: ${doc.shippingAddress}")
        if (doc.driverName.isNotBlank() || doc.vehicleNumber.isNotBlank()) {
            sb.appendLine("Dispatch: ${doc.driverName} ${doc.vehicleNumber}".trim())
        }
        if (doc.dueDateIso.isNotBlank()) sb.appendLine("Due / Delivery: ${doc.dueDateIso}")
        sb.appendLine("----------------------------------------")
        doc.items.forEach { m ->
            val name = m["name"] as? String ?: "Item"
            val qty = (m["qty"] as? Number)?.toLong() ?: 1L
            val price = (m["unitPriceMinor"] as? Number)?.toLong() ?: 0L
            val net = (m["netLineMinor"] as? Number)?.toLong() ?: (qty * price)
            sb.appendLine("$name: $qty x ${MoneyFormatter.format(price, currency)} = ${MoneyFormatter.format(net, currency)}")
        }
        sb.appendLine("----------------------------------------")
        sb.appendLine("Total: ${MoneyFormatter.format(doc.totalMinor, currency)}")
        if (doc.advancePaidMinor > 0L) {
            sb.appendLine("Advance Paid: ${MoneyFormatter.format(doc.advancePaidMinor, currency)}")
        }
        if (doc.notes.isNotBlank()) sb.appendLine("Notes: ${doc.notes}")
        return sb.toString()
    }

    fun buildSaleDocumentHtml(business: Business, doc: SaleDocument): String {
        val payload = UniversalInvoiceTemplateEngine.fromSaleDocument(business, doc)
        val style = UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle).let {
            if (it == UniversalInvoiceTemplateStyle.THERMAL_80MM) UniversalInvoiceTemplateStyle.MODERN_ACCENT else it
        }
        return UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business,
            branch = null,
            payload = payload,
            overrideStyle = style
        )
    }

    fun printBarcodeLabels(
        context: Context,
        business: Business,
        products: List<Product>,
        copiesEach: Int = 1
    ) {
        val currency = business.currency.ifBlank { "TZS" }
        val accent = UniversalInvoiceTemplateEngine.resolveAccentColorHex(business)
        val logoHtml = UniversalInvoiceTemplateEngine.buildSafeLogoImgHtml(
            business = business,
            inlineStyle = "width:16px;height:16px;object-fit:cover;border-radius:50%;vertical-align:middle;margin-right:4px;"
        )
        val labelsHtml = buildString {
            products.forEach { prod ->
                val codeVal = prod.barcode.ifBlank { prod.sku }.ifBlank { prod.id.takeLast(8) }
                val qrSvg = CommerceIdentityEngine.encodeQrSvg(
                    CommerceIdentityEngine.buildProductProvenancePayload(prod, currency),
                    modulePx = 2,
                    quietZoneModules = 1,
                    logoBase64 = business.logoBase64.takeIf { business.showLogoOnQr }
                )
                repeat(copiesEach.coerceIn(1, 20)) {
                    append(
                        """
                        <div class='label'>
                          <div class='biz'>$logoHtml${escapeHtml(business.name.take(24))}</div>
                          <div class='pname'>${escapeHtml(prod.name.take(28))}</div>
                          <div class='mid'>
                            <div class='qr'>$qrSvg</div>
                            <div class='meta'>
                              <div class='price'>${escapeHtml(MoneyFormatter.format(prod.sellingPriceMinor, currency))}</div>
                              <div class='code'>${escapeHtml(codeVal)}</div>
                              <div class='sku'>SKU: ${escapeHtml(prod.sku)}</div>
                            </div>
                          </div>
                        </div>
                        """.trimIndent()
                    )
                }
            }
        }
        val html = """
            <!doctype html><html><head><meta charset='utf-8'/>
            <style>
              body{font-family:sans-serif;margin:8px;}
              .grid{display:flex;flex-wrap:wrap;gap:8px;}
              .label{width:210px;border:1px solid #CBD5E1;border-top:3px solid $accent;border-radius:6px;padding:8px;page-break-inside:avoid;}
              .biz{font-size:9px;color:$accent;font-weight:700;text-transform:uppercase;letter-spacing:0.5px;}
              .pname{font-size:12px;font-weight:700;margin:2px 0 6px;color:#0f172a;}
              .mid{display:flex;align-items:center;gap:8px;}
              .qr svg{width:54px;height:54px;}
              .price{font-size:13px;font-weight:800;color:$accent;}
              .code{font-family:monospace;font-size:10px;margin-top:2px;}
              .sku{font-size:9px;color:#64748b;}
            </style></head>
            <body><div class='grid'>$labelsHtml</div></body></html>
        """.trimIndent()
        printHtmlDocument(context, "Labels_${business.name}", html, isA4 = true)
    }

    fun writeTabularReportPdfToUri(
        context: Context,
        uri: Uri,
        businessName: String,
        businessMeta: String,
        title: String,
        subtitle: String,
        kpis: List<Pair<String, String>>,
        headers: List<String>,
        rows: List<List<String>>,
        totalsRow: List<String> = emptyList(),
        rightAlignedColumns: Set<Int> = emptySet(),
        business: Business? = null
    ): Result<Unit> {
        return try {
            val isLandscape = headers.size >= 6
            val pageW = if (isLandscape) 842 else 595
            val pageH = if (isLandscape) 595 else 842
            val margin = 28f
            val tableW = pageW - (margin * 2f)
            val templateStyle = UniversalInvoiceTemplateStyle.fromCode(business?.invoiceTemplateStyle)
            val brandColor = UniversalInvoiceTemplateEngine.resolveAccentColorInt(business, templateStyle)
            val kpiTintColor = UniversalInvoiceTemplateEngine.tintColorInt(brandColor, 0.10f)
            val logoBmp = if (business?.showLogoOnReceipt != false) UniversalInvoiceTemplateEngine.decodeLogoBitmap(business) else null
            val sigBmp = UniversalInvoiceTemplateEngine.decodeSignatureBitmap(business)

            val pdfBytesResult = runCatching {
                val doc = PdfDocument()
                try {
                    val bannerBg = Paint().apply { color = brandColor; style = Paint.Style.FILL }
                    val accentStroke = Paint().apply { color = brandColor; style = Paint.Style.STROKE; strokeWidth = 1.5f }
                    val thBg = Paint().apply { color = brandColor; style = Paint.Style.FILL }
                    val zebraBg = Paint().apply { color = android.graphics.Color.rgb(248, 250, 252); style = Paint.Style.FILL }
                    val totalBg = Paint().apply { color = android.graphics.Color.rgb(226, 232, 240); style = Paint.Style.FILL }
                    val kpiBg = Paint().apply { color = kpiTintColor; style = Paint.Style.FILL }
                    val borderPaint = Paint().apply {
                        color = android.graphics.Color.rgb(203, 213, 225)
                        style = Paint.Style.STROKE
                        strokeWidth = 0.8f
                    }
                    val totalRulePaint = Paint().apply {
                        color = brandColor
                        style = Paint.Style.STROKE
                        strokeWidth = 1.4f
                    }
                    val bannerTitlePaint = Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = 14f
                        isFakeBoldText = true
                    }
                    val bannerSubPaint = Paint().apply {
                        color = android.graphics.Color.rgb(226, 232, 240)
                        textSize = 8.5f
                    }
                    val thTextPaint = Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = 8.5f
                        isFakeBoldText = true
                    }
                    val cellTextPaint = Paint().apply {
                        color = android.graphics.Color.rgb(15, 23, 42)
                        textSize = 8.2f
                    }
                    val totalTextPaint = Paint().apply {
                        color = android.graphics.Color.rgb(15, 23, 42)
                        textSize = 8.5f
                        isFakeBoldText = true
                    }
                    val kpiLabelPaint = Paint().apply {
                        color = android.graphics.Color.rgb(71, 85, 105)
                        textSize = 7.5f
                    }
                    val kpiValPaint = Paint().apply {
                        color = brandColor
                        textSize = 10f
                        isFakeBoldText = true
                    }
                    val footerPaint = Paint().apply {
                        color = android.graphics.Color.rgb(100, 116, 139)
                        textSize = 7.8f
                    }

                    // Proportional column widths based on max text lengths
                    val colCount = headers.size.coerceAtLeast(1)
                    val weights = FloatArray(colCount) { c ->
                        val maxLen = maxOf(
                            headers.getOrElse(c) { "" }.length,
                            rows.take(80).maxOfOrNull { it.getOrElse(c) { "" }.length } ?: 0,
                            totalsRow.getOrElse(c) { "" }.length
                        ).coerceIn(6, 28)
                        maxLen.toFloat()
                    }
                    val weightSum = weights.sum().coerceAtLeast(1f)
                    val colWidths = FloatArray(colCount) { c -> (weights[c] / weightSum) * tableW }

                    fun clipTextToWidth(text: String, paint: Paint, maxPx: Float): String {
                        if (paint.measureText(text) <= maxPx) return text
                        var len = text.length
                        while (len > 1 && paint.measureText(text.substring(0, len) + "..") > maxPx) {
                            len--
                        }
                        return if (len <= 1) text.take(1) else text.substring(0, len) + ".."
                    }

                    fun drawBanner(c: android.graphics.Canvas, pageNum: Int): Float {
                        UniversalInvoiceTemplateEngine.drawTemplateFrame(
                            canvas = c,
                            pageWidth = pageW,
                            pageHeight = pageH,
                            style = templateStyle,
                            accentPaint = bannerBg,
                            accentStroke = accentStroke,
                            borderPaint = borderPaint
                        )
                        c.drawRoundRect(android.graphics.RectF(margin, margin, margin + tableW, margin + 48f), 5f, 5f, bannerBg)
                        var textStartX = margin + 12f
                        if (logoBmp != null) {
                            val logoDst = android.graphics.RectF(margin + 10f, margin + 7f, margin + 44f, margin + 41f)
                            UniversalInvoiceTemplateEngine.drawCircularLogo(c, logoBmp, logoDst, borderPaint)
                            textStartX = margin + 54f
                        }
                        val availableW = (margin + tableW - 12f) - textStartX
                        c.drawText(clipTextToWidth("$businessName — $title", bannerTitlePaint, availableW), textStartX, margin + 21f, bannerTitlePaint)
                        val metaLine = listOfNotNull(businessMeta.takeIf { it.isNotBlank() }, subtitle.takeIf { it.isNotBlank() }).joinToString("  |  ")
                        c.drawText(clipTextToWidth(metaLine, bannerSubPaint, availableW), textStartX, margin + 38f, bannerSubPaint)
                        return margin + 56f
                    }

                    fun drawTableHeaders(c: android.graphics.Canvas, topY: Float): Float {
                        val rowH = 22f
                        c.drawRect(margin, topY, margin + tableW, topY + rowH, thBg)
                        var x = margin
                        for (col in 0 until colCount) {
                            val w = colWidths[col]
                            val isRight = col in rightAlignedColumns
                            val label = clipTextToWidth(headers[col].uppercase(), thTextPaint, w - 10f)
                            if (isRight) {
                                val tw = thTextPaint.measureText(label)
                                c.drawText(label, x + w - 5f - tw, topY + 14.5f, thTextPaint)
                            } else {
                                c.drawText(label, x + 5f, topY + 14.5f, thTextPaint)
                            }
                            c.drawRect(x, topY, x + w, topY + rowH, borderPaint)
                            x += w
                        }
                        return topY + rowH
                    }

                    fun drawFooter(c: android.graphics.Canvas, pageNum: Int) {
                        val footerNote = business?.receiptFooter?.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                        c.drawText(
                            clipTextToWidth("${business?.name ?: AppBrand.APP_NAME} | ${AppBrand.FOOTER_LINE}$footerNote | Page $pageNum", footerPaint, tableW),
                            margin,
                            pageH - 14f,
                            footerPaint
                        )
                    }

                    var pageNum = 1
                    var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    var canvas = page.canvas
                    var y = drawBanner(canvas, pageNum)

                    // Draw KPI strip on Page 1
                    if (kpis.isNotEmpty()) {
                        val shownKpis = kpis.take(4)
                        val gap = 6f
                        val boxW = (tableW - gap * (shownKpis.size - 1)) / shownKpis.size.toFloat()
                        val boxH = 34f
                        shownKpis.forEachIndexed { idx, (k, v) ->
                            val bx = margin + idx * (boxW + gap)
                            canvas.drawRect(bx, y, bx + boxW, y + boxH, kpiBg)
                            canvas.drawRect(bx, y, bx + boxW, y + boxH, borderPaint)
                            canvas.drawText(clipTextToWidth(k, kpiLabelPaint, boxW - 10f), bx + 6f, y + 12f, kpiLabelPaint)
                            canvas.drawText(clipTextToWidth(v, kpiValPaint, boxW - 10f), bx + 6f, y + 26f, kpiValPaint)
                        }
                        y += boxH + 10f
                    }

                    y = drawTableHeaders(canvas, y)
                    val rowH = 19f
                    val maxBottomY = pageH - 34f

                    rows.forEachIndexed { rowIdx, row ->
                        if (y + rowH > maxBottomY) {
                            drawFooter(canvas, pageNum)
                            doc.finishPage(page)
                            pageNum++
                            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                            canvas = page.canvas
                            y = drawBanner(canvas, pageNum)
                            y = drawTableHeaders(canvas, y)
                        }
                        if (rowIdx % 2 == 1) {
                            canvas.drawRect(margin, y, margin + tableW, y + rowH, zebraBg)
                        }
                        var x = margin
                        for (col in 0 until colCount) {
                            val w = colWidths[col]
                            val valStr = row.getOrElse(col) { "" }
                            val isRight = col in rightAlignedColumns
                            val clipped = clipTextToWidth(valStr, cellTextPaint, w - 10f)
                            if (isRight) {
                                val tw = cellTextPaint.measureText(clipped)
                                canvas.drawText(clipped, x + w - 5f - tw, y + 13f, cellTextPaint)
                            } else {
                                canvas.drawText(clipped, x + 5f, y + 13f, cellTextPaint)
                            }
                            canvas.drawRect(x, y, x + w, y + rowH, borderPaint)
                            x += w
                        }
                        y += rowH
                    }

                    if (totalsRow.isNotEmpty()) {
                        val totalH = 22f
                        if (y + totalH > maxBottomY) {
                            drawFooter(canvas, pageNum)
                            doc.finishPage(page)
                            pageNum++
                            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                            canvas = page.canvas
                            y = drawBanner(canvas, pageNum)
                            y = drawTableHeaders(canvas, y)
                        }
                        canvas.drawRect(margin, y, margin + tableW, y + totalH, totalBg)
                        var x = margin
                        for (col in 0 until colCount) {
                            val w = colWidths[col]
                            val valStr = totalsRow.getOrElse(col) { "" }
                            val isRight = col in rightAlignedColumns
                            val clipped = clipTextToWidth(valStr, totalTextPaint, w - 10f)
                            if (isRight) {
                                val tw = totalTextPaint.measureText(clipped)
                                canvas.drawText(clipped, x + w - 5f - tw, y + 14.5f, totalTextPaint)
                            } else {
                                canvas.drawText(clipped, x + 5f, y + 14.5f, totalTextPaint)
                            }
                            canvas.drawRect(x, y, x + w, y + totalH, borderPaint)
                            x += w
                        }
                        canvas.drawLine(margin, y, margin + tableW, y, totalRulePaint)
                        canvas.drawLine(margin, y + totalH, margin + tableW, y + totalH, totalRulePaint)
                        canvas.drawLine(margin, y + totalH + 2f, margin + tableW, y + totalH + 2f, totalRulePaint)
                        y += totalH + 6f
                    }

                    if (sigBmp != null && y + 58f <= pageH - 22f) {
                        val sigBoxW = 140f
                        val sigRight = margin + tableW - 4f
                        val sigLeft = sigRight - sigBoxW
                        val scale = minOf((sigBoxW - 8f) / sigBmp.width.coerceAtLeast(1), 30f / sigBmp.height.coerceAtLeast(1))
                        val drawW = sigBmp.width * scale
                        val drawH = sigBmp.height * scale
                        val sigTop = y + 6f
                        val dst = android.graphics.RectF(
                            sigLeft + (sigBoxW - drawW) / 2f,
                            sigTop,
                            sigLeft + (sigBoxW + drawW) / 2f,
                            sigTop + drawH
                        )
                        canvas.drawBitmap(sigBmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                        val lineY = sigTop + drawH + 3f
                        canvas.drawLine(sigLeft, lineY, sigRight, lineY, borderPaint)
                        val sigLabel = business?.invoiceSignatureLabel?.takeIf { it.isNotBlank() } ?: "Authorized Signatory"
                        canvas.drawText(clipTextToWidth(sigLabel, footerPaint, sigBoxW), sigLeft + 6f, lineY + 10f, footerPaint)
                    }

                    drawFooter(canvas, pageNum)
                    doc.finishPage(page)

                    val baos = java.io.ByteArrayOutputStream()
                    doc.writeTo(baos)
                    baos.toByteArray()
                } finally {
                    sigBmp?.recycle()
                    logoBmp?.recycle()
                    runCatching { doc.close() }
                }
            }

            val bytes = pdfBytesResult.getOrElse { err ->
                if (err is IllegalStateException || err is UnsatisfiedLinkError) {
                    val fallbackLines = buildList {
                        add(businessName)
                        if (businessMeta.isNotBlank()) add(businessMeta)
                        kpis.forEach { (k, v) -> add("$k: $v") }
                        add(headers.joinToString(" | "))
                        rows.forEach { add(it.joinToString(" | ")) }
                        if (totalsRow.isNotEmpty()) add(totalsRow.joinToString(" | "))
                    }
                    buildMinimalPdfWithQrBytes(title, fallbackLines, null, null)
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

    fun buildTabularReportHtml(
        businessName: String,
        businessMeta: String,
        title: String,
        subtitle: String,
        kpis: List<Pair<String, String>>,
        headers: List<String>,
        rows: List<List<String>>,
        totalsRow: List<String> = emptyList(),
        rightAlignedColumns: Set<Int> = emptySet(),
        business: Business? = null
    ): String {
        val style = UniversalInvoiceTemplateStyle.fromCode(business?.invoiceTemplateStyle)
        val accent = UniversalInvoiceTemplateEngine.resolveAccentColorHex(business, style)
        val logoHtml = business?.let {
            UniversalInvoiceTemplateEngine.buildSafeLogoImgHtml(
                business = it,
                inlineStyle = "width:42px;height:42px;object-fit:cover;border-radius:50%;background:#FFFFFF;border:1px solid #CBD5E1;flex-shrink:0;"
            )
        }.orEmpty()
        val frameCss = when (style) {
            UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> "border: 4px double $accent; padding: 14px; background: #FFFFFF;"
            UniversalInvoiceTemplateStyle.EXECUTIVE_SIDEBAR -> "border: 1px solid #CBD5E1; border-left: 12px solid $accent; border-radius: 6px; padding: 16px; background: #FFFFFF;"
            UniversalInvoiceTemplateStyle.PREMIUM_GOLD -> "border: 1.5px solid $accent; border-radius: 4px; padding: 16px; background: #FFFDF7;"
            UniversalInvoiceTemplateStyle.CLASSIC_GST -> "border: 1.5px solid #334155; padding: 14px; background: #FFFFFF;"
            else -> "border: 1px solid #CBD5E1; border-radius: 8px; padding: 14px; background: #FFFFFF;"
        }
        val sigLabel = business?.invoiceSignatureLabel?.takeIf { it.isNotBlank() } ?: "Authorized Signatory"
        val sigImgHtml = business?.let {
            UniversalInvoiceTemplateEngine.buildSafeSignatureImgHtml(
                business = it,
                inlineStyle = "max-width:140px;max-height:42px;object-fit:contain;display:block;margin:0 auto 4px;background:#FFFFFF;padding:2px;"
            )
        }.orEmpty()
        val typeCatLabel = UniversalInvoiceTemplateEngine.buildBusinessTypeCategoryLabel(business)
        val footerNote = business?.receiptFooter?.takeIf { it.isNotBlank() }.orEmpty()

        val kpiCards = kpis.joinToString("") { (k, v) ->
            "<div class='kpi'><div class='kl'>${escapeHtml(k)}</div><div class='kv'>${escapeHtml(v)}</div></div>"
        }
        val thHtml = headers.mapIndexed { idx, h ->
            val align = if (idx in rightAlignedColumns) "right" else "left"
            "<th style='text-align:$align;'>${escapeHtml(h)}</th>"
        }.joinToString("")
        val bodyHtml = rows.joinToString("") { row ->
            val tds = headers.indices.joinToString("") { idx ->
                val align = if (idx in rightAlignedColumns) "right" else "left"
                "<td style='text-align:$align;'>${escapeHtml(row.getOrElse(idx) { "" })}</td>"
            }
            "<tr>$tds</tr>"
        }
        val tfootHtml = if (totalsRow.isNotEmpty()) {
            val tds = headers.indices.joinToString("") { idx ->
                val align = if (idx in rightAlignedColumns) "right" else "left"
                "<td style='text-align:$align;'>${escapeHtml(totalsRow.getOrElse(idx) { "" })}</td>"
            }
            "<tfoot><tr>$tds</tr></tfoot>"
        } else ""

        return """
            <!doctype html><html><head><meta charset='utf-8'/>
            <style>
              body{font-family:'Helvetica Neue',Arial,sans-serif;margin:16px;color:#0f172a;font-size:12px;}
              .frame{ $frameCss }
              .hdr{background:$accent;color:#fff;padding:14px 16px;border-radius:6px;margin-bottom:12px;display:flex;align-items:center;gap:12px;}
              .hdr h2{margin:0;font-size:16px;}
              .hdr p{margin:4px 0 0;font-size:10px;opacity:0.9;}
              .kpis{display:flex;flex-wrap:wrap;gap:8px;margin-bottom:12px;}
              .kpi{flex:1 1 130px;background:${accent}14;border:1px solid ${accent}44;border-radius:6px;padding:8px 10px;}
              .kl{font-size:9px;color:#475569;text-transform:uppercase;}
              .kv{font-size:13px;font-weight:700;color:$accent;margin-top:2px;}
              table{width:100%;border-collapse:collapse;font-size:11px;}
              th{background:$accent;color:#fff;padding:7px 8px;border:1px solid ${accent};font-size:10px;text-transform:uppercase;}
              td{padding:6px 8px;border:1px solid #cbd5e1;font-variant-numeric:tabular-nums;}
              tbody tr:nth-child(even){background:#f8fafc;}
              tfoot td{background:#e2e8f0;font-weight:700;border-top:2px solid $accent;border-bottom:3px double $accent;}
              .foot-row{margin-top:14px;padding-top:10px;border-top:1px solid #e2e8f0;display:flex;justify-content:space-between;align-items:flex-end;font-size:9.5px;color:#64748b;}
              .sig{text-align:center;min-width:140px;color:#334155;font-weight:600;}
              .sig-line{border-top:1px solid #475569;padding-top:4px;margin-top:4px;}
            </style></head><body><div class='frame'>
              <div class='hdr'>
                $logoHtml
                <div>
                  <h2>${escapeHtml(businessName)} — ${escapeHtml(title)}</h2>
                  ${if (typeCatLabel.isNotBlank()) "<p>${escapeHtml(typeCatLabel)}</p>" else ""}
                  <p>${escapeHtml(businessMeta)} | ${escapeHtml(subtitle)}</p>
                </div>
              </div>
              <div class='kpis'>$kpiCards</div>
              <table>
                <thead><tr>$thHtml</tr></thead>
                <tbody>$bodyHtml</tbody>
                $tfootHtml
              </table>
              <div class='foot-row'>
                <div>${if (footerNote.isNotBlank()) "<div>${escapeHtml(footerNote)}</div>" else ""}<div>${escapeHtml(AppBrand.APP_NAME)}</div></div>
                ${if (business?.showSignatureOnInvoice != false || sigImgHtml.isBlank()) """<div class='sig'>${if (sigImgHtml.isNotBlank()) sigImgHtml else "<div style='height:18px;'></div>"}<div class='sig-line'>For ${escapeHtml(businessName)}<br/>${escapeHtml(sigLabel)}</div></div>""" else ""}
              </div>
            </div></body></html>
        """.trimIndent()
    }

    fun buildGenericCsv(
        title: String,
        headers: List<String>,
        rows: List<List<String>>,
        totalsRow: List<String> = emptyList(),
        metadata: List<String> = emptyList()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# ${AppBrand.APP_NAME} - $title")
        metadata.filter { it.isNotBlank() }.forEach { value ->
            sb.appendLine("# ${value.replace("\r", " ").replace("\n", " ")}")
        }
        sb.appendLine(headers.joinToString(",") { csvCell(it) })
        rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { csvCell(it) })
        }
        if (totalsRow.isNotEmpty()) {
            sb.appendLine(totalsRow.joinToString(",") { csvCell(it) })
        }
        return sb.toString()
    }

    internal fun csvCell(raw: String): String {
        val trimmedLeading = raw.trimStart()
        val firstNonBlank = trimmedLeading.firstOrNull()
        val isPlainNegativeNumber = trimmedLeading.matches(Regex("^-[0-9]+(\\.[0-9]+)?$"))
        val startsWithControlTrigger = raw.firstOrNull()?.let { it == '\t' || it == '\r' } == true
        val startsWithFormula = startsWithControlTrigger ||
            (firstNonBlank != null &&
                (firstNonBlank in setOf('=', '+', '@') || (firstNonBlank == '-' && !isPlainNegativeNumber)))
        val safe = if (startsWithFormula) "'$raw" else raw
        return "\"${safe.replace("\"", "\"\"")}\""
    }

    internal fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
}
