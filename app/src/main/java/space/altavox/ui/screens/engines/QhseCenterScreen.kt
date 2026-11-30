package space.altavox.ui.screens.engines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.QhseEvent
import space.altavox.ui.EngineUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.theme.LocalPosColors
import java.time.LocalDate

@Composable
fun QhseCenterScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    onCreateReport: (QhseEvent) -> Unit,
    onUpdateEventStatus: (QhseEvent, String, String) -> Unit
) {
    val isSw = posState.language == "sw"
    val canManage = posState.hasPermission(PosPermission.MANAGE_QHSE)
    val canReport = posState.hasPermission(PosPermission.REPORT_QHSE) || canManage
    val canViewAll = posState.hasPermission(PosPermission.VIEW_QHSE) || canManage
    val posColors = LocalPosColors.current
    val businessId = posState.activeBusiness?.id
    var statusFilter by rememberSaveable(businessId) { mutableStateOf("ALL") }
    var showReportDialog by remember { mutableStateOf(false) }
    var resolveTarget by remember { mutableStateOf<QhseEvent?>(null) }
    val todayIso = remember { LocalDate.now().toString() }
    val events = engineState.qhseEvents
    val filteredEvents = remember(events, statusFilter) {
        if (statusFilter == "ALL") events else events.filter { it.status == statusFilter }
    }
    val openCount = events.count { it.status == "OPEN" }
    val actionCount = events.count { it.status == "IN_PROGRESS" }
    val overdueCount = events.count { it.isOverdue(todayIso) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("qhse_center_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PosPageHeader(
                title = if (isSw) "QHSE na Usalama wa Kazi" else "QHSE & Field Safety",
                subtitle = if (isSw) "Ripoti hatari, ajali na hatua za marekebisho kwa kila tawi." else "Report hazards and incidents; track corrective actions by branch."
            )
        }

        if (!canReport && !canViewAll) {
            item {
                QhseMessageCard(
                    title = if (isSw) "Huna ruhusa ya kuona QHSE" else "QHSE access is restricted",
                    message = if (isSw) "Wasiliana na msimamizi wa biashara ili upewe ruhusa." else "Ask a business manager to grant QHSE access."
                )
            }
        } else {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("qhse_summary_card"),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            if (isSw) "MUHTASARI WA USALAMA" else "FIELD SAFETY SNAPSHOT",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            QhseSummaryStat(if (isSw) "Wazi" else "Open", openCount.toString(), Modifier.weight(1f))
                            QhseSummaryStat(if (isSw) "Hatua zinaendelea" else "In progress", actionCount.toString(), Modifier.weight(1f))
                            QhseSummaryStat(if (isSw) "Zilizochelewa" else "Overdue", overdueCount.toString(), Modifier.weight(1f))
                        }
                    }
                }
            }

            if (canReport) {
                item {
                    Button(
                        onClick = { showReportDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("qhse_report_event_button")
                    ) {
                        Text(if (isSw) "Ripoti tukio au hatari" else "Report an incident or hazard")
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("ALL", "OPEN", "IN_PROGRESS", "RESOLVED")) { filter ->
                        FilterChip(
                            selected = statusFilter == filter,
                            onClick = { statusFilter = filter },
                            label = { Text(statusLabel(filter, isSw)) },
                            modifier = Modifier.testTag("qhse_filter_${filter.lowercase()}")
                        )
                    }
                }
            }

            if (filteredEvents.isEmpty()) {
                item {
                    QhseMessageCard(
                        title = if (isSw) "Hakuna matukio katika kichujio hiki" else "No events in this view",
                        message = if (canReport) {
                            if (isSw) "Unaweza kuripoti hatari au tukio jipya hapa." else "You can report a new hazard or incident here."
                        } else {
                            if (isSw) "Matukio ya QHSE yataonekana hapa yakirekodiwa." else "QHSE events will appear here when reported."
                        }
                    )
                }
            } else {
                items(filteredEvents, key = { it.id }) { event ->
                    QhseEventCard(
                        event = event,
                        branchName = posState.branches.firstOrNull { it.id == event.branchId }?.name.orEmpty(),
                        isSw = isSw,
                        canManage = canManage,
                        todayIso = todayIso,
                        onStart = { onUpdateEventStatus(event, "IN_PROGRESS", "") },
                        onResolve = { resolveTarget = event }
                    )
                }
            }
        }
    }

    if (showReportDialog) {
        QhseReportDialog(
            posState = posState,
            isSw = isSw,
            onDismiss = { showReportDialog = false },
            onSubmit = { draft ->
                onCreateReport(draft)
                showReportDialog = false
            }
        )
    }

    resolveTarget?.let { event ->
        QhseResolveDialog(
            event = event,
            isSw = isSw,
            onDismiss = { resolveTarget = null },
            onConfirm = { note ->
                onUpdateEventStatus(event, "RESOLVED", note)
                resolveTarget = null
            }
        )
    }
}

@Composable
private fun QhseSummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun QhseMessageCard(title: String, message: String) {
    val colors = LocalPosColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(message, style = MaterialTheme.typography.bodySmall, color = colors.mutedText)
        }
    }
}

@Composable
private fun QhseEventCard(
    event: QhseEvent,
    branchName: String,
    isSw: Boolean,
    canManage: Boolean,
    todayIso: String,
    onStart: () -> Unit,
    onResolve: () -> Unit
) {
    val colors = LocalPosColors.current
    val severityColor = when (event.severity) {
        "CRITICAL" -> colors.danger
        "HIGH" -> colors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val statusColor = when (event.status) {
        "RESOLVED" -> colors.success
        "IN_PROGRESS" -> colors.accentBlue
        else -> colors.warning
    }
    val overdue = event.isOverdue(todayIso)
    val location = listOfNotNull(
        branchName.takeIf { it.isNotBlank() },
        event.worksiteName.takeIf { it.isNotBlank() }
    ).distinct().joinToString(" · ").ifBlank { if (isSw) "Eneo halijatajwa" else "Location not specified" }

    Card(
        modifier = Modifier.fillMaxWidth().testTag("qhse_event_${event.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${eventTypeLabel(event.eventType, isSw)} · $location",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                QhseStatusPill(label = severityLabel(event.severity, isSw), color = severityColor)
            }

            Text(event.description, style = MaterialTheme.typography.bodyMedium)
            if (event.correctiveAction.isNotBlank()) {
                Text(
                    (if (isSw) "Hatua: " else "Action: ") + event.correctiveAction,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
            }
            if (event.resolutionNote.isNotBlank()) {
                Text(
                    (if (isSw) "Suluhisho: " else "Resolution: ") + event.resolutionNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.success
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        (if (isSw) "Ameripoti: " else "Reported by: ") + event.reportedByName,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedText
                    )
                    if (event.assignedToName.isNotBlank()) {
                        Text(
                            (if (isSw) "Mhusika: " else "Assigned: ") + event.assignedToName,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedText
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    QhseStatusPill(label = statusLabel(event.status, isSw), color = statusColor)
                    if (event.dueDateIso.isNotBlank()) {
                        Text(
                            (if (overdue) if (isSw) "Imechelewa · " else "Overdue · " else if (isSw) "Mwisho · " else "Due · ") + event.dueDateIso,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (overdue) colors.danger else colors.mutedText
                        )
                    }
                }
            }

            if (canManage && event.status == "OPEN") {
                Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().testTag("qhse_start_${event.id}")
                ) {
                    Text(if (isSw) "Anza kushughulikia" else "Start corrective action")
                }
            } else if (canManage && event.status == "IN_PROGRESS") {
                Button(
                    onClick = onResolve,
                    modifier = Modifier.fillMaxWidth().testTag("qhse_resolve_${event.id}")
                ) {
                    Text(if (isSw) "Thibitisha imetatuliwa" else "Mark resolved")
                }
            }
        }
    }
}

@Composable
private fun QhseStatusPill(label: String, color: androidx.compose.ui.graphics.Color) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.12f)) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun QhseReportDialog(
    posState: PosUiState,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (QhseEvent) -> Unit
) {
    var eventType by rememberSaveable { mutableStateOf("HAZARD") }
    var severity by rememberSaveable { mutableStateOf("MEDIUM") }
    var worksiteName by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var correctiveAction by rememberSaveable { mutableStateOf("") }
    var dueDateIso by rememberSaveable { mutableStateOf("") }
    val cleanWorksiteName = worksiteName.trim().ifBlank { posState.activeBranch?.name.orEmpty() }
    val validDueDate = dueDateIso.isBlank() || runCatching { LocalDate.parse(dueDateIso.trim()) }.isSuccess
    val validForm = cleanWorksiteName.isNotBlank() && title.trim().length in 3..120 && description.trim().length in 5..1200 && validDueDate

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSw) "Ripoti ya usalama" else "Report a safety event") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (isSw) "Aina ya tukio" else "Event type", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("HAZARD", "NEAR_MISS", "INCIDENT", "AUDIT_FINDING")) { type ->
                        FilterChip(
                            selected = eventType == type,
                            onClick = { eventType = type },
                            label = { Text(eventTypeLabel(type, isSw)) }
                        )
                    }
                }
                Text(if (isSw) "Ukubwa wa hatari" else "Severity", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("LOW", "MEDIUM", "HIGH", "CRITICAL")) { level ->
                        FilterChip(
                            selected = severity == level,
                            onClick = { severity = level },
                            label = { Text(severityLabel(level, isSw)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = worksiteName,
                    onValueChange = { worksiteName = it.take(120) },
                    label = { Text(if (isSw) "Eneo / chantier" else "Worksite / area") },
                    placeholder = { Text(posState.activeBranch?.name ?: if (isSw) "Tawi" else "Branch") },
                    singleLine = true,
                    supportingText = {
                        if (cleanWorksiteName.isBlank()) Text(if (isSw) "Taja eneo au tawi." else "Enter a worksite or use the active branch.")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("qhse_worksite_input")
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text(if (isSw) "Kichwa" else "Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("qhse_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(1200) },
                    label = { Text(if (isSw) "Maelezo ya tukio" else "What happened?") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("qhse_description_input")
                )
                OutlinedTextField(
                    value = correctiveAction,
                    onValueChange = { correctiveAction = it.take(1000) },
                    label = { Text(if (isSw) "Hatua inayopendekezwa (hiari)" else "Suggested corrective action (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("qhse_action_input")
                )
                OutlinedTextField(
                    value = dueDateIso,
                    onValueChange = { dueDateIso = it.take(10) },
                    label = { Text(if (isSw) "Tarehe ya mwisho (YYYY-MM-DD)" else "Action due date (YYYY-MM-DD)") },
                    singleLine = true,
                    isError = !validDueDate,
                    supportingText = {
                        if (!validDueDate) Text(if (isSw) "Tumia tarehe halali." else "Enter a valid calendar date.")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("qhse_due_date_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        QhseEvent(
                            branchId = posState.activeBranch?.id.orEmpty(),
                            worksiteName = cleanWorksiteName,
                            eventType = eventType,
                            severity = severity,
                            title = title.trim(),
                            description = description.trim(),
                            correctiveAction = correctiveAction.trim(),
                            dueDateIso = dueDateIso.trim()
                        )
                    )
                },
                enabled = validForm,
                modifier = Modifier.testTag("qhse_submit_report_button")
            ) { Text(if (isSw) "Tuma ripoti" else "Submit report") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") }
        }
    )
}

@Composable
private fun QhseResolveDialog(
    event: QhseEvent,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var resolutionNote by rememberSaveable(event.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSw) "Funga hatua" else "Close corrective action") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(event.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = resolutionNote,
                    onValueChange = { resolutionNote = it.take(500) },
                    label = { Text(if (isSw) "Eleza suluhisho" else "Resolution note") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("qhse_resolution_note")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(resolutionNote.trim()) },
                enabled = resolutionNote.trim().length >= 3,
                modifier = Modifier.testTag("qhse_confirm_resolution")
            ) { Text(if (isSw) "Funga" else "Resolve") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") } }
    )
}

private fun QhseEvent.isOverdue(todayIso: String): Boolean {
    if (status == "RESOLVED" || dueDateIso.isBlank()) return false
    val dueDate = runCatching { LocalDate.parse(dueDateIso) }.getOrNull() ?: return false
    val today = runCatching { LocalDate.parse(todayIso) }.getOrNull() ?: return false
    return dueDate.isBefore(today)
}

private fun eventTypeLabel(type: String, isSw: Boolean): String = when (type) {
    "NEAR_MISS" -> if (isSw) "Karibu ajali" else "Near miss"
    "INCIDENT" -> if (isSw) "Ajali / tukio" else "Incident"
    "AUDIT_FINDING" -> if (isSw) "Matokeo ya ukaguzi" else "Audit finding"
    else -> if (isSw) "Hatari" else "Hazard"
}

private fun severityLabel(severity: String, isSw: Boolean): String = when (severity) {
    "CRITICAL" -> if (isSw) "MUHIMU SANA" else "CRITICAL"
    "HIGH" -> if (isSw) "JUU" else "HIGH"
    "LOW" -> if (isSw) "CHINI" else "LOW"
    else -> if (isSw) "WASTANI" else "MEDIUM"
}

private fun statusLabel(status: String, isSw: Boolean): String = when (status) {
    "IN_PROGRESS" -> if (isSw) "INAENDELEA" else "IN PROGRESS"
    "RESOLVED" -> if (isSw) "IMETATULIWA" else "RESOLVED"
    else -> if (isSw) "WAZI" else "OPEN"
}
