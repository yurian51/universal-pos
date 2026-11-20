package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.PosPageHeader
import com.example.domain.finance.MoneyFormatter
import com.example.domain.finance.PosCalculator
import com.example.domain.model.PosPermission
import com.example.ui.PosUiState
import com.example.ui.export.ReceiptAndExportHelper
import com.example.ui.theme.LocalPosColors
import java.util.Calendar
import java.util.Date

@Composable
fun ReportsScreen(state: PosUiState) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    if (!state.hasPermission(PosPermission.VIEW_REPORTS)) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Access Denied", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("VIEW_REPORTS permission is required.", color = posColors.mutedText)
        }
        return
    }

    val currency = state.activeBusiness?.currency ?: "TZS"
    var dateRange by remember { mutableStateOf("MONTH") } // TODAY, 7D, MONTH, ALL
    var branchFilter by remember { mutableStateOf("ALL") }
    var methodFilter by remember { mutableStateOf("ALL") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val now = System.currentTimeMillis()
    val filteredSales = remember(state.sales, dateRange, branchFilter, methodFilter) {
        val cutoffMillis = when (dateRange) {
            "TODAY" -> Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            }.timeInMillis
            "7D" -> now - 7L * 24 * 60 * 60 * 1000
            "MONTH" -> Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            }.timeInMillis
            else -> 0L
        }
        state.sales.filter { s ->
            val ts = (s.createdAt?.toDate() ?: Date()).time
            val matchDate = ts >= cutoffMillis
            val matchBranch = branchFilter == "ALL" || s.branchId == branchFilter
            val matchMethod = methodFilter == "ALL" || s.paymentSummary.contains(methodFilter, ignoreCase = true)
            matchDate && matchBranch && matchMethod
        }
    }

    val grossSales = filteredSales.sumOf { it.totalMinor }
    val refunds = filteredSales.sumOf { it.refundedMinor }
    val cogs = filteredSales.sumOf { it.costOfGoodsMinor }
    val taxTotal = filteredSales.sumOf { it.taxMinor }
    val grossProfit = PosCalculator.grossProfit(grossSales, cogs, refunds)
    val filteredExpenses = state.expenses.filter { branchFilter == "ALL" || it.branchId == branchFilter }
    val expenseTotal = filteredExpenses.sumOf { it.amountMinor }
    val netProfit = PosCalculator.netProfit(grossProfit, expenseTotal)

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null && state.activeBusiness != null) {
            val csv = ReceiptAndExportHelper.exportSalesCsv(state.activeBusiness, filteredSales)
            context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
            statusBanner = "Sales report exported to CSV"
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            val lines = buildList {
                add("Business: ${state.activeBusiness?.name ?: "Universal POS"}")
                add("Range: $dateRange | Branch: $branchFilter | Method: $methodFilter")
                add("Transactions: ${filteredSales.size}")
                add("Gross Sales: ${MoneyFormatter.format(grossSales, currency)}")
                add("Refunds: ${MoneyFormatter.format(refunds, currency)}")
                add("COGS: ${MoneyFormatter.format(cogs, currency)}")
                add("Gross Profit: ${MoneyFormatter.format(grossProfit, currency)}")
                add("Expenses: ${MoneyFormatter.format(expenseTotal, currency)}")
                add("Net Profit: ${MoneyFormatter.format(netProfit, currency)}")
                add("Tax / VAT Collected: ${MoneyFormatter.format(taxTotal, currency)}")
                add("------------------------------------------------------------")
                filteredSales.take(35).forEach { s ->
                    add("${s.receiptNumber} | ${s.cashierName} | ${s.paymentSummary} | ${MoneyFormatter.format(s.totalMinor, currency)}")
                }
            }
            val res = ReceiptAndExportHelper.writeReportPdfToUri(context, uri, "Universal POS Financial Report", lines)
            statusBanner = if (res.isSuccess) "PDF report exported" else "PDF export failed"
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PosPageHeader(
                title = "Reports & Analytics",
                subtitle = "${filteredSales.size} sales • ${filteredExpenses.size} expenses • ${currency}"
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Analytics & Reports", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { csvLauncher.launch("pos_sales_report.csv") }, modifier = Modifier.testTag("export_csv_report_button")) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV")
                    }
                    OutlinedButton(onClick = { pdfLauncher.launch("pos_financial_report.pdf") }, modifier = Modifier.testTag("export_pdf_report_button")) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                }
            }
            statusBanner?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = posColors.success)
            }
        }

        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("TODAY" to "Today", "7D" to "7 Days", "MONTH" to "This Month", "ALL" to "All Time").forEach { (k, label) ->
                    FilterChip(selected = dateRange == k, onClick = { dateRange = k }, label = { Text(label) })
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = branchFilter == "ALL", onClick = { branchFilter = "ALL" }, label = { Text("All Branches") })
                state.branches.forEach { br ->
                    FilterChip(selected = branchFilter == br.id, onClick = { branchFilter = br.id }, label = { Text(br.name) })
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL", "Cash", "M-Pesa", "Airtel", "Card", "Credit").forEach { m ->
                    FilterChip(selected = methodFilter == m, onClick = { methodFilter = m }, label = { Text(m) })
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Filtered Financial Summary (${filteredSales.size} sales)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    ReportRow("Gross Sales", MoneyFormatter.format(grossSales, currency))
                    ReportRow("Refunds", "-${MoneyFormatter.format(refunds, currency)}")
                    ReportRow("Cost of Goods", "-${MoneyFormatter.format(cogs, currency)}")
                    ReportRow("Gross Profit", MoneyFormatter.format(grossProfit, currency), bold = true)
                    ReportRow("Expenses", "-${MoneyFormatter.format(expenseTotal, currency)}")
                    ReportRow("Net Profit", MoneyFormatter.format(netProfit, currency), bold = true)
                    ReportRow("VAT / Tax Collected", MoneyFormatter.format(taxTotal, currency))
                    ReportRow("Inventory Valuation", MoneyFormatter.format(state.dashboard.inventoryValuationMinor, currency))
                }
            }
        }

        item {
            val byCashier = filteredSales.groupBy { it.cashierName.ifBlank { "Unknown" } }
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Cashier Performance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (byCashier.isEmpty()) {
                        Text("No transactions in selected filter.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    } else {
                        byCashier.forEach { (cashier, list) ->
                            val sum = list.sumOf { it.totalMinor - it.refundedMinor }
                            ReportRow("$cashier (${list.size} tx)", MoneyFormatter.format(sum, currency))
                        }
                    }
                }
            }
        }

        item {
            val byCategory = state.products.groupBy { it.category.ifBlank { "General" } }
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Inventory Valuation by Category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    byCategory.forEach { (cat, list) ->
                        val valMinor = list.sumOf { it.stockQty * it.purchasePriceMinor }
                        ReportRow("$cat (${list.size} SKUs)", MoneyFormatter.format(valMinor, currency))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}
