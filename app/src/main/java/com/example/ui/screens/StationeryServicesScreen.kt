package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BillableServiceEntity
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.PosPermission
import com.example.ui.PosUiState
import com.example.ui.StationeryServicesViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationeryServicesScreen(
    state: PosUiState,
    viewModel: StationeryServicesViewModel = hiltViewModel()
) {
    val businessId = state.activeBusiness?.id.orEmpty()
    val branchId = state.activeBranch?.id.orEmpty()
    val currency = state.activeBusiness?.currency ?: "TZS"
    val isSw = state.language == "sw"
    val canManage = state.hasPermission(PosPermission.MANAGE_INVENTORY) || state.hasPermission(PosPermission.MANAGE_SETTINGS)
    val servicesFlow = remember(businessId, branchId) {
        viewModel.observeServices(businessId, branchId)
    }
    val services by servicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(businessId, branchId) { viewModel.syncNow(businessId, branchId) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editing by remember(businessId, branchId) { mutableStateOf<BillableServiceEntity?>(null) }
    var showEditor by remember(businessId, branchId) { mutableStateOf(false) }
    var categoryFilter by remember(businessId, branchId) { mutableStateOf("ALL") }

    val visible = services.filter { it.active && (categoryFilter == "ALL" || it.category == categoryFilter) }
    val totalActive = services.count { it.active }
    val totalCategories = services.filter { it.active }.map { it.category }.distinct().size

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(title = {
                Column {
                    Text(if (isSw) "Stationery & Huduma" else "Stationery & Services")
                    Text(
                        if (isSw) "Huduma za duka na bei zake" else "Manage billable shop services and rates",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            })
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile(if (isSw) "Huduma hai" else "Active services", totalActive.toString(), Modifier.weight(1f))
                MetricTile(if (isSw) "Makundi" else "Categories", totalCategories.toString(), Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(if (isSw) "Orodha ya huduma" else "Service catalogue", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Button(onClick = { editing = null; showEditor = true }, enabled = businessId.isNotBlank() && canManage) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(if (isSw) " Ongeza" else " Add")
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL", "PHOTOCOPY", "PRINTING", "SCANNING", "TYPING", "LAMINATION", "BINDING", "OTHER").forEach { category ->
                    FilterChip(
                        selected = categoryFilter == category,
                        onClick = { categoryFilter = category },
                        label = { Text(if (category == "ALL") (if (isSw) "Zote" else "All") else category.replace('_', ' ')) }
                    )
                }
            }
            if (businessId.isBlank()) {
                Text(if (isSw) "Chagua biashara ili kuendelea." else "Select a business workspace to manage its service catalogue.")
            } else if (visible.isEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Print, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(if (isSw) "Bado hakuna huduma" else "No services configured yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (isSw) "Ongeza photocopy, printing, scanning, typing, lamination au binding. Bei zinawekwa na biashara yako."
                            else "Add photocopying, printing, scanning, typing, lamination, binding or other services. Your business sets its own rates.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(visible, key = { it.id }) { service ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(service.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${service.category.replace('_', ' ')} • ${service.unit.lowercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(MoneyFormatter.format(service.sellingRateMinor, currency), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    if (service.syncStatus == "PENDING") Text(if (isSw) "Inasubiri kusawazishwa mtandaoni" else "Waiting to sync online", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                    Text(
                                        (if (isSw) "Gharama ya makadirio: " else "Estimated cost: ") + MoneyFormatter.format(service.estimatedCostMinor, currency),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (canManage) {
                                    IconButton(onClick = { editing = service; showEditor = true }) {
                                        Icon(Icons.Default.Edit, contentDescription = if (isSw) "Hariri" else "Edit")
                                    }
                                    IconButton(onClick = {
                                        viewModel.archiveService(service) { result ->
                                            scope.launch { snackbar.showSnackbar(result.fold(
                                                { if (isSw) "Huduma imehifadhiwa kwenye kumbukumbu" else "Service archived" },
                                                { it.message ?: "Unable to archive service" }
                                            )) }
                                        }
                                    }) {
                                        Icon(Icons.Default.Archive, contentDescription = if (isSw) "Hifadhi" else "Archive")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!canManage) {
                Text(
                    if (isSw) "Una ruhusa ya kuona huduma pekee. Wasiliana na msimamizi ili kubadilisha katalogi."
                    else "You have view-only access. Ask a business manager for permission to edit the service catalogue.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                if (isSw) "Kumbuka: huduma hizi zinahifadhiwa ndani ya kifaa na zinafanya kazi bila intaneti. Kuziunganisha na mauzo na usawazishaji wa cloud ni hatua inayofuata."
                else "Note: this catalogue is stored locally and works offline. Checkout posting and cloud synchronisation are separate integration work.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showEditor) {
        ServiceEditorDialog(
            existing = editing,
            currency = currency,
            isSw = isSw,
            onDismiss = { showEditor = false },
            onSave = { name, category, unit, rate, cost, onComplete ->
                viewModel.saveService(
                    businessId = businessId,
                    branchId = branchId,
                    existing = editing,
                    name = name,
                    category = category,
                    unit = unit,
                    sellingRateMinor = MoneyFormatter.parseInputToMinor(rate, currency),
                    estimatedCostMinor = MoneyFormatter.parseInputToMinor(cost, currency)
                ) { result ->
                    onComplete(result)
                    if (result.isSuccess) {
                        scope.launch {
                            snackbar.showSnackbar(if (isSw) "Huduma imehifadhiwa" else "Service saved")
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ServiceEditorDialog(
    existing: BillableServiceEntity?,
    currency: String,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, (Result<Unit>) -> Unit) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "PHOTOCOPY") }
    var unit by remember(existing?.id) { mutableStateOf(existing?.unit ?: "PAGE") }
    var rate by remember(existing?.id) { mutableStateOf(existing?.let { if (MoneyFormatter.isTwoDecimalCurrency(currency)) (it.sellingRateMinor / 100.0).toString() else it.sellingRateMinor.toString() }.orEmpty()) }
    var cost by remember(existing?.id) { mutableStateOf(existing?.let { if (MoneyFormatter.isTwoDecimalCurrency(currency)) (it.estimatedCostMinor / 100.0).toString() else it.estimatedCostMinor.toString() }.orEmpty()) }
    var error by remember(existing?.id) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) (if (isSw) "Ongeza huduma" else "Add service") else (if (isSw) "Hariri huduma" else "Edit service")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; error = null }, label = { Text(if (isSw) "Jina la huduma" else "Service name") }, singleLine = true)
                Text(if (isSw) "Aina ya huduma" else "Service category", style = MaterialTheme.typography.labelMedium)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("PHOTOCOPY", "PRINTING", "SCANNING", "TYPING", "LAMINATION", "BINDING", "PASSPORT_PHOTO", "INTERNET", "OTHER").chunked(3).forEach { group ->
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            group.forEach { option ->
                                FilterChip(selected = category == option, onClick = { category = option }, label = { Text(option.replace('_', ' '), style = MaterialTheme.typography.labelSmall) })
                            }
                        }
                    }
                }
                Text(if (isSw) "Kipimo cha malipo" else "Billing unit", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("PAGE", "COPY", "SET", "PHOTO", "MINUTE", "HOUR", "JOB").forEach { option ->
                        FilterChip(selected = unit == option, onClick = { unit = option }, label = { Text(option, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(value = rate, onValueChange = { rate = it; error = null }, label = { Text("${if (isSw) "Bei ya kuuza" else "Selling rate"} ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = cost, onValueChange = { cost = it; error = null }, label = { Text("${if (isSw) "Gharama ya makadirio" else "Estimated unit cost"} ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsedRate = parseServiceMoney(rate, currency)
                val parsedCost = parseServiceMoney(cost, currency)
                when {
                    name.isBlank() -> error = if (isSw) "Jina linahitajika" else "Service name is required"
                    parsedRate == null || parsedRate <= 0L -> error = if (isSw) "Bei ya kuuza lazima iwe zaidi ya sifuri" else "Selling rate must be greater than zero"
                    parsedCost == null -> error = if (isSw) "Weka gharama sahihi" else "Enter a valid cost"
                    else -> onSave(name, category, unit, rate, cost) { result ->
                        result.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { error = it.message ?: if (isSw) "Imeshindikana kuhifadhi huduma" else "Unable to save service" }
                        )
                    }
                }
            }) { Text(if (isSw) "Hifadhi" else "Save service") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") } }
    )
}


private fun parseServiceMoney(raw: String, currency: String): Long? {
    val cleaned = raw.trim().replace(",", "")
    if (cleaned.isEmpty()) return null
    return runCatching {
        val value = cleaned.toBigDecimal()
        require(value.signum() >= 0) { "Amount cannot be negative" }
        val minor = if (MoneyFormatter.isTwoDecimalCurrency(currency)) {
            value.movePointRight(2).setScale(0, java.math.RoundingMode.UNNECESSARY)
        } else {
            value.setScale(0, java.math.RoundingMode.UNNECESSARY)
        }
        minor.longValueExact()
    }.getOrNull()
}
