package space.altavox.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HybridExportToolbar(
    onExportExcel: () -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit,
    onPrintA4: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = onExportExcel,
            modifier = Modifier.testTag("export_excel_report_button")
        ) {
            Icon(Icons.Filled.GridOn, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Excel (.xlsx)")
        }
        OutlinedButton(
            onClick = onExportPdf,
            modifier = Modifier.testTag("export_pdf_report_button")
        ) {
            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("PDF")
        }
        OutlinedButton(
            onClick = onExportCsv,
            modifier = Modifier.testTag("export_csv_report_button")
        ) {
            Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("CSV")
        }
        OutlinedButton(
            onClick = onPrintA4,
            modifier = Modifier.testTag("print_a4_report_button")
        ) {
            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Print")
        }
        OutlinedButton(
            onClick = onShare,
            modifier = Modifier.testTag("share_report_button")
        ) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Share")
        }
    }
}

/**
 * Structured, accounting-grade ledger & report grid with column alignment,
 * tabular numerals, zebra row shading, vertical/horizontal hairlines, and a
 * bold closing totals row.
 */
@Composable
fun ProfessionalLedgerTable(
    headers: List<String>,
    rows: List<List<String>>,
    totalsRow: List<String> = emptyList(),
    rightAlignedColumns: Set<Int> = emptySet(),
    emptyMessage: String = "No ledger entries recorded.",
    maxVisibleRows: Int = 80,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    if (headers.isEmpty()) return

    if (rows.isEmpty()) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Box(Modifier.padding(20.dp), contentAlignment = Alignment.Center) {
                Text(emptyMessage, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
            }
        }
        return
    }

    val colWidths = rememberColumnWidths(headers, rows, totalsRow)
    val visibleRows = rows.take(maxVisibleRows)
    val tabularStyle = TextStyle(fontFeatureSettings = "tnum", fontFamily = FontFamily.Monospace)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, posColors.border),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            // Header Band
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                    .padding(vertical = 10.dp, horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                headers.forEachIndexed { colIdx, header ->
                    val isRight = colIdx in rightAlignedColumns
                    Text(
                        text = header.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = if (isRight) TextAlign.End else TextAlign.Start,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .width(colWidths[colIdx])
                            .padding(horizontal = 6.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))

            // Data Rows
            visibleRows.forEachIndexed { rowIdx, row ->
                val bg = if (rowIdx % 2 == 1) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
                Row(
                    modifier = Modifier
                        .background(bg)
                        .padding(vertical = 8.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    headers.indices.forEach { colIdx ->
                        val cell = row.getOrElse(colIdx) { "" }
                        val isRight = colIdx in rightAlignedColumns || isNumericPresentation(cell)
                        val cellColor = when {
                            cell.startsWith("-") -> posColors.danger
                            cell.equals("OUT OF STOCK", true) || cell.equals("EXPIRED", true) || cell.equals("BOUNCED", true) || cell.equals("UNBALANCED", true) -> posColors.danger
                            cell.equals("CLEARED", true) || cell.equals("VALID", true) || cell.equals("BALANCED", true) -> posColors.success
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(
                            text = cell,
                            style = if (isRight) MaterialTheme.typography.bodySmall.merge(tabularStyle) else MaterialTheme.typography.bodySmall,
                            fontWeight = if (colIdx == 0 || isRight) FontWeight.Medium else FontWeight.Normal,
                            color = cellColor,
                            textAlign = if (isRight) TextAlign.End else TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .width(colWidths[colIdx])
                                .padding(horizontal = 6.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = posColors.border.copy(alpha = 0.65f))
            }

            // Totals / Closing Footer Row
            if (totalsRow.isNotEmpty()) {
                HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                        .padding(vertical = 10.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    headers.indices.forEach { colIdx ->
                        val cell = totalsRow.getOrElse(colIdx) { "" }
                        val isRight = colIdx in rightAlignedColumns || isNumericPresentation(cell)
                        Text(
                            text = cell,
                            style = if (isRight) MaterialTheme.typography.labelMedium.merge(tabularStyle) else MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            textAlign = if (isRight) TextAlign.End else TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .width(colWidths[colIdx])
                                .padding(horizontal = 6.dp)
                        )
                    }
                }
            }

            if (rows.size > maxVisibleRows) {
                Text(
                    text = "Showing $maxVisibleRows of ${rows.size} entries — export Excel or PDF for full register.",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

private fun rememberColumnWidths(
    headers: List<String>,
    rows: List<List<String>>,
    totalsRow: List<String>
): List<Dp> = headers.indices.map { colIdx ->
    val maxChars = maxOf(
        headers[colIdx].length,
        rows.take(50).maxOfOrNull { it.getOrElse(colIdx) { "" }.length } ?: 0,
        totalsRow.getOrElse(colIdx) { "" }.length
    )
    ((maxChars * 7.4f) + 24f).coerceIn(88f, 220f).dp
}

private fun isNumericPresentation(cell: String): Boolean {
    val t = cell.trim()
    if (t.isEmpty() || t == "-") return false
    return t.endsWith("%") ||
        t.startsWith("DR ") ||
        t.startsWith("CR ") ||
        t.matches(Regex("^-?(TZS|KES|USD|EUR|GBP|UGX|AED)?\\s?[0-9,]+(\\.[0-9]+)?$"))
}
