package space.altavox.ui.screens.v4p1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.operations.BinLocation
import space.altavox.domain.operations.BomComponentUsage
import space.altavox.domain.operations.BomVarianceEngine
import space.altavox.domain.operations.BranchFinancialInput
import space.altavox.domain.operations.ConfigurablePayrollEngine
import space.altavox.domain.operations.FranchiseConsolidationEngine
import space.altavox.domain.operations.PayeBracket
import space.altavox.domain.operations.SelfCheckoutCartLine
import space.altavox.domain.operations.SelfCheckoutPolicyEngine
import space.altavox.domain.operations.SupplierDebitNoteEngine
import space.altavox.domain.operations.SupplierReturnLine
import space.altavox.domain.operations.VariantAndImeiEngine
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
internal fun WarehouseAndCatalogToolCard(isSw: Boolean) {
    var binCode by remember { mutableStateOf("A-02-R3-S1") }
    var baseSku by remember { mutableStateOf("SHIRT") }
    var sizesCsv by remember { mutableStateOf("M, L, XL") }
    var colorsCsv by remember { mutableStateOf("Black, White") }
    var imei by remember { mutableStateOf("490154203237518") }

    val parsedBin = remember(binCode) { BinLocation.parse(binCode) }
    val matrix = remember(baseSku, sizesCsv, colorsCsv) {
        VariantAndImeiEngine.buildMatrix(baseSku, sizesCsv.split(","), colorsCsv.split(","))
    }
    val imeiOk = remember(imei) { VariantAndImeiEngine.isValidImei(imei) }

    OpsBackofficeCard(
        title = if (isSw) "Rafu za Ghala (INV-005), Matrix & IMEI (CAT-005)" else "Warehouse Bins (INV-005), Matrix & IMEI (CAT-005)",
        subtitle = if (isSw) "Uhakiki wa eneo la rafu, SKU matrix na GS1 Luhn IMEI." else "Bin locator format check, SKU matrix generator & Luhn IMEI check.",
        icon = { Icon(Icons.Filled.Warehouse, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "warehouse_catalog_tool_card"
    ) {
        OutlinedTextField(
            value = binCode,
            onValueChange = { binCode = it.uppercase() },
            label = { Text("Bin Code (ZONE-AISLE-R#-S#)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bin_code_input")
        )
        Text(
            if (parsedBin != null) "Valid Bin: ${parsedBin.code}" else "Invalid format (expected e.g. A-02-R3-S1)",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFamily,
            color = if (parsedBin != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = baseSku, onValueChange = { baseSku = it }, label = { Text("Base SKU") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = sizesCsv, onValueChange = { sizesCsv = it }, label = { Text("Sizes") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = colorsCsv, onValueChange = { colorsCsv = it }, label = { Text("Colors (comma separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text(
            "Generated SKUs (${matrix.size}): ${matrix.take(6).joinToString { it.sku }}",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFamily
        )
        OutlinedTextField(
            value = imei,
            onValueChange = { if (it.length <= 15 && it.all(Char::isDigit)) imei = it },
            label = { Text("15-Digit IMEI Check (Luhn)") },
            leadingIcon = { Icon(Icons.Filled.QrCode2, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("imei_check_input")
        )
        Text(
            "IMEI Checksum: ${if (imeiOk) "VALID" else "INVALID"}",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFamily,
            color = if (imeiOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManufacturingAndDebitNoteCard(isSw: Boolean) {
    var stdQty by remember { mutableStateOf("10") }
    var actQty by remember { mutableStateOf("11") }
    var unitCost by remember { mutableStateOf("2000") }
    var returnQty by remember { mutableStateOf("2") }

    val bom = remember(stdQty, actQty, unitCost) {
        runCatching {
            BomVarianceEngine.evaluate(100L, 96L, listOf(BomComponentUsage("Material", stdQty.toLong(), actQty.toLong(), unitCost.toLong())))
        }.getOrNull()
    }
    val dn = remember(returnQty, unitCost) {
        runCatching {
            SupplierDebitNoteEngine.buildDraft(
                supplierName = "Supplier",
                sourcePoRef = "PO-DRAFT",
                lines = listOf(SupplierReturnLine("SKU-1", returnQty.toInt(), unitCost.toLong(), 1800, "Damaged"))
            )
        }.getOrNull()
    }

    OpsBackofficeCard(
        title = if (isSw) "BOM Variance (INV-006) & Debit Note (PRC-003)" else "BOM Cost Variance (INV-006) & Debit Note (PRC-003)",
        subtitle = if (isSw) "Tofauti ya gharama za uzalishaji na marejesho kwa msambazaji." else "Production cost overrun & supplier return debit note math.",
        icon = { Icon(Icons.Filled.Factory, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "bom_debit_tool_card"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BackNumField("Std Qty", stdQty, { stdQty = it }, Modifier.fillMaxWidth(0.30f))
            BackNumField("Actual Qty", actQty, { actQty = it }, Modifier.fillMaxWidth(0.30f))
            BackNumField("Unit Cost", unitCost, { unitCost = it }, Modifier.fillMaxWidth(0.30f))
            BackNumField("Return Qty", returnQty, { returnQty = it }, Modifier.fillMaxWidth(0.47f))
        }
        bom?.let {
            Text(
                "BOM Std: ${it.standardCostMinor} • Actual: ${it.actualCostMinor} • Variance: ${it.costVarianceMinor} • Yield: ${it.yieldPercentBps / 100}%",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = if (it.isOverBudget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
        dn?.let {
            Text(
                "Debit Note → Sub: ${it.subtotalMinor} • VAT Rev: ${it.taxReversalMinor} • Total: ${it.totalDebitMinor} (Approval Req)",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FranchisePayrollKioskCard(isSw: Boolean) {
    var branchRev by remember { mutableStateOf("1200000") }
    var intercoRev by remember { mutableStateOf("200000") }
    var grossPay by remember { mutableStateOf("1000000") }
    var laneTotal by remember { mutableStateOf("150000") }

    val consolidation = remember(branchRev, intercoRev) {
        runCatching {
            FranchiseConsolidationEngine.consolidate(
                listOf(BranchFinancialInput("branch_1", branchRev.toLong(), intercoRev.toLong(), 500, 100))
            )
        }.getOrNull()
    }
    val payroll = remember(grossPay) {
        val sampleBrackets = listOf(PayeBracket(270_000L, 0), PayeBracket(520_000L, 800), PayeBracket(null, 2000))
        runCatching { ConfigurablePayrollEngine.calculate(grossPay.toLong(), 1000, 1000, sampleBrackets) }.getOrNull()
    }
    val kiosk = remember(laneTotal) {
        runCatching {
            SelfCheckoutPolicyEngine.evaluateCart(listOf(SelfCheckoutCartLine("CART", 3, laneTotal.toLong())))
        }.getOrNull()
    }

    OpsBackofficeCard(
        title = if (isSw) "Franchise (ENT-003), Payroll (HR-004) & Kiosk (POS-008)" else "Franchise (ENT-003), Payroll (HR-004) & Kiosk Policy (POS-008)",
        subtitle = if (isSw) "Vikokotoo vya ndani (viwango vya kodi vinaweza kusanidiwa)." else "Sample configurable estimators — verify official tax rates before filing.",
        icon = { Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "franchise_payroll_kiosk_card"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BackNumField("Branch Sales", branchRev, { branchRev = it }, Modifier.fillMaxWidth(0.47f))
            BackNumField("Interco Elim", intercoRev, { intercoRev = it }, Modifier.fillMaxWidth(0.47f))
            BackNumField("Gross Pay", grossPay, { grossPay = it }, Modifier.fillMaxWidth(0.47f))
            BackNumField("Kiosk Cart", laneTotal, { laneTotal = it }, Modifier.fillMaxWidth(0.47f))
        }
        consolidation?.let {
            Text(
                "Franchise Ext Rev: ${it.consolidatedExternalRevenueMinor} • Royalty Due (6%): ${it.totalRoyaltyDueMinor}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily
            )
        }
        payroll?.let {
            Text(
                "Sample Payroll → Pension: ${it.employeePensionMinor} • PAYE: ${it.payeTaxMinor} • Net: ${it.netPayMinor}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily
            )
        }
        kiosk?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = if (it.allowedUnattended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                Text(
                    "Self-Checkout Allowed: ${it.allowedUnattended}" + (if (it.staffApprovalReasons.isNotEmpty()) " (${it.staffApprovalReasons.first()})" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFamily
                )
            }
        }
    }
}

@Composable
private fun OpsBackofficeCard(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                icon()
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                }
            }
            content()
        }
    }
}

@Composable
private fun BackNumField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> if (next.all(Char::isDigit)) onValueChange(next) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}
