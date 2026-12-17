package space.altavox.ui.screens.erp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.erp.AssetMaintenanceRecord
import space.altavox.domain.erp.FixedAssetEngine
import space.altavox.domain.erp.FixedAssetRecord
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.ui.ErpUiState
import space.altavox.ui.ErpViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.theme.LocalPosColors
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun FixedAssetsScreen(
    posState: PosUiState,
    erpState: ErpUiState,
    erpDelegate: ErpViewModelDelegate,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val sw = posState.language == "sw"
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val scale = MoneyFormatter.minorUnitScale(currency)
    val posColors = LocalPosColors.current
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), effectiveHide)
    var showAddAsset by remember { mutableStateOf(false) }
    var servicingAsset by remember { mutableStateOf<FixedAssetRecord?>(null) }
    val periodLabel = remember { YearMonth.now().toString() }

    val canManage = posState.hasPermission(PosPermission.MANAGE_INVENTORY) ||
        posState.hasPermission(PosPermission.MANAGE_ACCOUNTING) ||
        posState.hasPermission(PosPermission.MANAGE_SETTINGS)

    val totalCost = erpState.fixedAssets.sumOf { it.purchaseCostMinor }
    val totalNbv = erpState.fixedAssets.sumOf { (it.purchaseCostMinor - it.accumulatedDepreciationMinor).coerceAtLeast(0L) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).testTag("fixed_assets_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PosPageHeader(
            title = if (sw) "Mali za Kudumu (Assets)" else "Fixed Assets & Depreciation",
            subtitle = if (sw) "Thamani halisi (NBV), uchakavu wa mwezi & matengenezo" else "Asset register, straight-line/reducing-balance depreciation & GL posting",
            actions = {
                PrivacyBalanceToggleButton(
                    hidden = effectiveHide,
                    isSw = sw,
                    onToggle = {
                        val next = !effectiveHide
                        localHideOverride = next
                        onToggleHideAmounts?.invoke(next)
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "fixed_assets_privacy_toggle_button"
                )
                if (canManage) {
                    Button(onClick = { showAddAsset = true }, modifier = Modifier.testTag("add_fixed_asset_button")) {
                        Text(if (sw) "+ Mali" else "+ Asset")
                    }
                }
            }
        )

        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(if (sw) "Gharama ya Ununuzi" else "Gross Acquisition Cost", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Text(displayMoney(totalCost), fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text(if (sw) "Thamani Sasa (NBV)" else "Net Book Value", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Text(displayMoney(totalNbv), fontWeight = FontWeight.Bold, color = posColors.accentBlue)
                    }
                }
                if (canManage) {
                    OutlinedButton(
                        onClick = { erpDelegate.runMonthlyDepreciation(periodLabel) },
                        enabled = erpState.fixedAssets.any { it.status == "ACTIVE" && it.lastDepreciatedPeriod != periodLabel },
                        modifier = Modifier.fillMaxWidth().testTag("run_depreciation_button")
                    ) {
                        Text(if (sw) "Endesha Uchakavu ($periodLabel) & GL" else "Run Monthly Depreciation ($periodLabel) to GL")
                    }
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(erpState.fixedAssets, key = { it.id }) { asset ->
                val monthlyEst = FixedAssetEngine.computeMonthlyDepreciation(asset).depreciationMinor
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${asset.assetTag} • ${asset.name}", fontWeight = FontWeight.Bold)
                            Text(asset.status, style = MaterialTheme.typography.labelSmall, color = posColors.success)
                        }
                        Text("${asset.category} • ${asset.method} • Life ${asset.usefulLifeMonths}m", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Text(
                            "NBV: ${displayMoney(asset.netBookValueMinor)} | ${if (sw) "Uchakavu/mwezi" else "Est Monthly Dep"}: ${displayMoney(monthlyEst)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { servicingAsset = asset }, modifier = Modifier.testTag("service_asset_${asset.id}")) {
                                Text(if (sw) "+ Matengenezo" else "+ Log Maintenance")
                            }
                        }
                    }
                }
            }
            if (erpState.assetMaintenance.isNotEmpty()) {
                item { Text(if (sw) "Matengenezo ya Hivi Karibuni" else "Maintenance History", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                items(erpState.assetMaintenance.take(10), key = { it.id }) { mnt ->
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text("${mnt.assetName} • ${mnt.serviceDateIso}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                            Text("${mnt.description} (${displayMoney(mnt.costMinor)})", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    if (showAddAsset) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("POS & IT Equipment") }
        var costStr by remember { mutableStateOf("") }
        var salvageStr by remember { mutableStateOf("0") }
        var monthsStr by remember { mutableStateOf("36") }
        var method by remember { mutableStateOf("STRAIGHT_LINE") }

        AlertDialog(
            onDismissRequest = { showAddAsset = false },
            title = { Text(if (sw) "Sajili Mali Mpya" else "Register Fixed Asset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Asset Name") }, singleLine = true, modifier = Modifier.testTag("asset_name_input"))
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(value = costStr, onValueChange = { costStr = it }, label = { Text("Purchase Cost ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.testTag("asset_cost_input"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = salvageStr, onValueChange = { salvageStr = it }, label = { Text("Salvage") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = monthsStr, onValueChange = { monthsStr = it }, label = { Text("Life (Mo)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("STRAIGHT_LINE", "REDUCING_BALANCE").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.replace('_', ' ')) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cost = (costStr.toDoubleOrNull()?.times(scale))?.toLong() ?: 0L
                    val salvage = (salvageStr.toDoubleOrNull()?.times(scale))?.toLong() ?: 0L
                    erpDelegate.saveFixedAsset(
                        FixedAssetRecord(
                            name = name,
                            category = category,
                            branchId = posState.activeBranch?.id.orEmpty(),
                            acquisitionDateIso = LocalDate.now().toString(),
                            purchaseCostMinor = cost,
                            salvageValueMinor = salvage,
                            usefulLifeMonths = (monthsStr.toLongOrNull() ?: 60L).coerceAtLeast(1L),
                            method = method,
                            netBookValueMinor = cost
                        )
                    )
                    showAddAsset = false
                }, modifier = Modifier.testTag("save_fixed_asset_button")) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddAsset = false }) { Text("Cancel") } }
        )
    }

    servicingAsset?.let { asset ->
        var desc by remember { mutableStateOf("") }
        var costStr by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { servicingAsset = null },
            title = { Text("Maintenance: ${asset.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Work Performed") }, singleLine = true)
                    OutlinedTextField(value = costStr, onValueChange = { costStr = it }, label = { Text("Cost ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    erpDelegate.logAssetMaintenance(
                        AssetMaintenanceRecord(
                            assetId = asset.id,
                            assetName = asset.name,
                            serviceDateIso = LocalDate.now().toString(),
                            description = desc,
                            costMinor = (costStr.toDoubleOrNull()?.times(scale))?.toLong() ?: 0L
                        )
                    )
                    servicingAsset = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { servicingAsset = null }) { Text("Cancel") } }
        )
    }
}
