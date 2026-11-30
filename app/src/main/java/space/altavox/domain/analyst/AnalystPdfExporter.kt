package space.altavox.domain.analyst

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.util.Base64
import java.io.OutputStream

object AnalystPdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 42f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

    fun write(outputStream: OutputStream, businessName: String, report: AnalyticalReport) {
        val document = PdfDocument()
        var pageNumber = 0
        var currentPage: PdfDocument.Page? = null
        lateinit var canvas: Canvas
        var y = MARGIN

        fun beginPage() {
            pageNumber += 1
            currentPage = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            )
            canvas = currentPage!!.canvas
            canvas.drawColor(android.graphics.Color.WHITE)
            val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(37, 99, 235) }
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 5f, accent)
            y = MARGIN
            if (pageNumber > 1) {
                val continuationPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.rgb(75, 85, 99)
                    textSize = 10f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("${report.title} · continued", MARGIN, y + 10f, continuationPaint)
                y += 18f
            }
        }

        fun finishPage() {
            val page = currentPage ?: return
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(107, 114, 128)
                textSize = 8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            canvas.drawLine(MARGIN, PAGE_HEIGHT - 29f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 29f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(229, 231, 235)
                strokeWidth = 0.8f
            })
            canvas.drawText("Universal POS · ${report.generatedAt.take(10)}", MARGIN, PAGE_HEIGHT - 16f, footerPaint)
            val pageText = "Page $pageNumber"
            canvas.drawText(pageText, PAGE_WIDTH - MARGIN - footerPaint.measureText(pageText), PAGE_HEIGHT - 16f, footerPaint)
            document.finishPage(page)
            currentPage = null
        }

        fun ensureSpace(height: Float) {
            if (y + height > PAGE_HEIGHT - MARGIN) {
                finishPage()
                beginPage()
            }
        }

        fun drawParagraph(
            text: String,
            textSize: Float = 10f,
            bold: Boolean = false,
            color: Int = android.graphics.Color.rgb(55, 65, 81),
            lineHeight: Float = textSize * 1.45f
        ) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                this.textSize = textSize
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
            val lines = wrapText(text, paint, CONTENT_WIDTH)
            lines.forEach { line ->
                ensureSpace(lineHeight)
                canvas.drawText(line, MARGIN, y + textSize, paint)
                y += lineHeight
            }
            y += 3f
        }

        fun drawSection(title: String) {
            ensureSpace(30f)
            y += 5f
            drawParagraph(title, 13f, true, android.graphics.Color.rgb(31, 41, 55), 18f)
        }

        beginPage()
        drawParagraph("${businessName.ifBlank { "Universal POS" }}  /  DATA ANALYST", 9f, true, android.graphics.Color.rgb(37, 99, 235), 14f)
        drawParagraph(report.title.ifBlank { "Analysis report" }, 22f, true, android.graphics.Color.rgb(17, 24, 39), 27f)
        if (report.question.isNotBlank()) {
            drawParagraph("Business question: ${report.question}", 10f, false, android.graphics.Color.rgb(75, 85, 99), 15f)
        }
        drawParagraph("Generated ${report.generatedAt.take(10)}  ·  ${report.datasetName}", 9f, false, android.graphics.Color.rgb(107, 114, 128), 14f)
        y += 7f
        if (report.executiveSummary.isNotBlank()) {
            drawSection("Executive summary")
            drawParagraph(report.executiveSummary, 10f)
        }

        if (report.insights.isNotEmpty()) {
            drawSection("Key findings")
            report.insights.forEachIndexed { index, insight ->
                val metric = insight.metricBadge.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
                drawParagraph("${index + 1}. ${insight.title}$metric", 10f, true, android.graphics.Color.rgb(31, 41, 55), 14f)
                drawParagraph(insight.detail, 9f, false, android.graphics.Color.rgb(75, 85, 99), 13f)
            }
        }

        if (report.charts.isNotEmpty()) {
            drawSection("Visual analysis")
            report.charts.forEach { chart ->
                drawParagraph(chart.title, 10f, true, android.graphics.Color.rgb(31, 41, 55), 14f)
                chart.caption?.takeIf(String::isNotBlank)?.let { drawParagraph(it, 8.5f, false, android.graphics.Color.rgb(107, 114, 128), 12f) }
                val bitmap = chart.imageDataUrl?.let(::decodeImage)
                if (bitmap != null) {
                    val scale = minOf(CONTENT_WIDTH.toFloat() / bitmap.width, 220f / bitmap.height)
                    val width = bitmap.width * scale
                    val height = bitmap.height * scale
                    ensureSpace(height + 12f)
                    val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    val left = MARGIN + (CONTENT_WIDTH - width) / 2f
                    canvas.drawBitmap(bitmap, null, RectF(left, y, left + width, y + height), imagePaint)
                    y += height + 10f
                    bitmap.recycle()
                } else {
                    val values = chart.labels.zip(chart.values).take(12)
                    if (values.isNotEmpty()) {
                        values.forEach { (label, value) ->
                            drawParagraph("$label: ${"%.2f".format(java.util.Locale.US, value)}", 8f, false, android.graphics.Color.rgb(75, 85, 99), 11f)
                        }
                    } else {
                        drawParagraph("${chart.type.uppercase(java.util.Locale.US)} chart", 8f, false, android.graphics.Color.rgb(107, 114, 128), 11f)
                    }
                }
            }
        }

        if (report.tables.isNotEmpty()) {
            drawSection("Supporting tables")
            report.tables.forEach { table ->
                drawParagraph(table.title, 10f, true, android.graphics.Color.rgb(31, 41, 55), 14f)
                if (table.headers.isNotEmpty()) {
                    drawParagraph(table.headers.joinToString("  |  "), 8f, true, android.graphics.Color.rgb(37, 99, 235), 11f)
                }
                table.rows.take(20).forEach { row ->
                    drawParagraph(row.joinToString("  |  ").ifBlank { "—" }, 7.5f, false, android.graphics.Color.rgb(55, 65, 81), 10f)
                }
                table.note.takeIf(String::isNotBlank)?.let { drawParagraph(it, 8f, false, android.graphics.Color.rgb(107, 114, 128), 11f) }
                y += 3f
            }
        }

        if (report.methodology.isNotBlank()) {
            drawSection("Methodology")
            drawParagraph(report.methodology, 9f)
        }
        if (report.limitations.isNotEmpty()) {
            drawSection("Limitations")
            report.limitations.forEach { drawParagraph("• $it", 9f) }
        }
        if (report.recommendations.isNotEmpty()) {
            drawSection("Recommendations")
            report.recommendations.forEachIndexed { index, recommendation ->
                drawParagraph("${index + 1}. $recommendation", 9f)
            }
        }

        finishPage()
        try {
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun wrapText(text: String, paint: Paint, width: Float): List<String> {
        val result = mutableListOf<String>()
        text.lineSequence().forEach { paragraph ->
            var remaining = paragraph.trim()
            if (remaining.isEmpty()) {
                result += " "
            }
            while (remaining.isNotEmpty()) {
                var count = paint.breakText(remaining, true, width, null).coerceAtLeast(1)
                if (count < remaining.length) {
                    val lastSpace = remaining.lastIndexOf(' ', count)
                    if (lastSpace > 0) count = lastSpace
                }
                result += remaining.substring(0, count).trim()
                remaining = remaining.substring(count).trimStart()
            }
        }
        return result
    }

    private fun decodeImage(dataUrl: String): Bitmap? {
        val encoded = dataUrl.substringAfter(',', "")
        if (encoded.isBlank() || encoded.length > MAX_ENCODED_IMAGE_CHARS) return null
        val bytes = runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull() ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > 1400 || bounds.outHeight / sampleSize > 1000) sampleSize *= 2
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sampleSize })
        }.getOrNull()
    }

    private const val MAX_ENCODED_IMAGE_CHARS = 6_000_000
}
