package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.data.remote.TenantDiagnosticsSummary
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Business
import space.altavox.domain.model.GlobalAnnouncement
import space.altavox.domain.model.PlatformAdminAccess
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlatformAdminScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    onOpenWorkspaceDashboard: () -> Unit
) {
    val posColors = LocalPosColors.current
    val isSw = state.language == "sw"
    val currentUid = state.userProfile?.userId.orEmpty()

    if (!state.isPlatformAdmin) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, posColors.danger.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = posColors.danger, modifier = Modifier.size(36.dp))
                    Text(
                        if (isSw) "Ufikiaji wa Super Admin Pekee" else "Platform Super Admin Access Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSw) "Akaunti yako haina ruhusa ya usimamizi mkuu wa jukwaa." else "Your verified account is not in the platform administrator allowlist.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var tenantQuery by remember { mutableStateOf("") }
    var announcementTitle by remember { mutableStateOf("") }
    var announcementMessage by remember { mutableStateOf("") }
    var selectedSeverity by remember { mutableStateOf("INFO") }
    var selectedRoute by remember { mutableStateOf("DASHBOARD") }

    val filteredBusinesses = remember(state.businesses, tenantQuery) {
        val q = tenantQuery.trim()
        val sorted = state.businesses.sortedWith(
            compareByDescending<Business> { it.ownerId == currentUid || currentUid in it.memberUids }
                .thenBy { it.name.lowercase() }
        )
        if (q.isBlank()) sorted else sorted.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.businessType.contains(q, ignoreCase = true) ||
                it.currency.contains(q, ignoreCase = true) ||
                it.country.contains(q, ignoreCase = true) ||
                it.syncShareCode.contains(q, ignoreCase = true) ||
                it.id.contains(q, ignoreCase = true)
        }
    }

    val publishedCount = remember(state.globalAnnouncements) {
        state.globalAnnouncements.count { it.status == "PUBLISHED" }
    }
    val currenciesCount = remember(state.businesses) {
        state.businesses.map { it.currency.ifBlank { "TZS" } }.distinct().size
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("platform_admin_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.AdminPanelSettings,
                                        contentDescription = "Platform Super Admin",
                                        tint = MaterialTheme.colorScheme.onTertiary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "PLATFORM SUPER ADMIN CONSOLE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                                Text(
                                    text = state.userProfile?.email?.ifBlank { state.userProfile.displayName } ?: "Admin",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isSw) {
                                        "Usimamizi wa biashara zote, takwimu mubashara na matangazo ya jukwaa"
                                    } else {
                                        "Cross-tenant oversight, live diagnostics & global platform broadcasts"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdminMetricPill(
                                label = if (isSw) "Biashara Zote" else "Total Tenants",
                                value = "${state.businesses.size}",
                                modifier = Modifier.testTag("admin_metric_tenants")
                            )
                            AdminMetricPill(
                                label = if (isSw) "Sarafu" else "Currencies",
                                value = "$currenciesCount"
                            )
                            AdminMetricPill(
                                label = if (isSw) "Matangazo Hai" else "Live Broadcasts",
                                value = "$publishedCount",
                                modifier = Modifier.testTag("admin_metric_broadcasts")
                            )
                            if (state.isInspectingExternalTenant) {
                                OutlinedButton(
                                    onClick = { viewModel.returnToOwnWorkspace() },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_console_return_own_btn")
                                ) {
                                    Text(if (isSw) "Rudi Kwenye Biashara Yangu" else "Return to My Workspace")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.crossTenantRulesPending) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, posColors.warning.copy(alpha = 0.55f)),
                    colors = CardDefaults.cardColors(containerColor = posColors.warning.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_rules_pending_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = posColors.warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isSw) {
                                    "Hali ya Biashara Yako (Sheria za Firebase Hazijachapishwa)"
                                } else {
                                    "Own-Workspace Fallback Active (Firestore Rules Pending)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = posColors.warning
                            )
                            Text(
                                text = if (isSw) {
                                    "Admin Console iko hewani kwa biashara zako. Ili kuona biashara za watumiaji wengine na kutuma matangazo kwa wote, chapisha faili la firestore.rules kwenye Firebase Console."
                                } else {
                                    "Admin Console is active for your own workspaces. To inspect other users' tenants and publish live global broadcasts, deploy the updated firestore.rules in Firebase Console."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        item {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(if (isSw) "Biashara (${state.businesses.size})" else "Tenants (${state.businesses.size})") },
                    modifier = Modifier.testTag("admin_tab_tenants")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(if (isSw) "Matangazo (${state.globalAnnouncements.size})" else "Broadcasts (${state.globalAnnouncements.size})") },
                    modifier = Modifier.testTag("admin_tab_broadcasts")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(if (isSw) "Usalama" else "Security") },
                    modifier = Modifier.testTag("admin_tab_security")
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text(if (isSw) "Uchanganuzi" else "Intelligence") },
                    modifier = Modifier.testTag("admin_tab_intelligence")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                item {
                    OutlinedTextField(
                        value = tenantQuery,
                        onValueChange = { tenantQuery = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        placeholder = {
                            Text(if (isSw) "Tafuta jina, sarafu, nchi au Sync ID..." else "Search tenant name, currency, country, sync ID...")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_tenant_search_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
                if (filteredBusinesses.isEmpty()) {
                    item {
                        Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, posColors.border)) {
                            Text(
                                text = if (isSw) "Hakuna biashara inayolingana na utafutaji." else "No matching workspaces found.",
                                modifier = Modifier.padding(16.dp),
                                color = posColors.mutedText
                            )
                        }
                    }
                } else {
                    items(filteredBusinesses, key = { it.id }) { biz ->
                        TenantOversightCard(
                            business = biz,
                            isOwnWorkspace = biz.ownerId == currentUid || currentUid in biz.memberUids,
                            isActiveWorkspace = biz.id == state.activeBusiness?.id,
                            diagnostics = state.tenantDiagnostics[biz.id],
                            isInspecting = state.inspectingDiagnosticsBusinessId == biz.id,
                            isSw = isSw,
                            onInspect = { viewModel.inspectTenantDiagnostics(biz.id) },
                            onSwitchInto = {
                                viewModel.switchBusiness(biz.id)
                                onOpenWorkspaceDashboard()
                            }
                        )
                    }
                }
            }

            1 -> {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    if (isSw) "Tuma Tangazo kwa Watumiaji Wote" else "Publish Global Platform Broadcast",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedTextField(
                                value = announcementTitle,
                                onValueChange = { announcementTitle = it },
                                label = { Text(if (isSw) "Kichwa cha Tangazo" else "Broadcast Title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_announcement_title_input")
                            )
                            OutlinedTextField(
                                value = announcementMessage,
                                onValueChange = { announcementMessage = it },
                                label = { Text(if (isSw) "Ujumbe wa Tangazo" else "Broadcast Message") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth().testTag("admin_announcement_message_input")
                            )
                            Text(if (isSw) "Kiwango cha Umuhimu" else "Severity", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("INFO", "WARNING", "CRITICAL").forEach { sev ->
                                    FilterChip(
                                        selected = selectedSeverity == sev,
                                        onClick = { selectedSeverity = sev },
                                        label = { Text(sev) },
                                        modifier = Modifier.testTag("admin_severity_chip_$sev")
                                    )
                                }
                            }
                            Text(if (isSw) "Skrini ya Kitendo" else "Target Action Screen", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("DASHBOARD", "POS", "INVENTORY", "FINANCE", "SETTINGS").forEach { route ->
                                    FilterChip(
                                        selected = selectedRoute == route,
                                        onClick = { selectedRoute = route },
                                        label = { Text(route) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    viewModel.publishGlobalAnnouncement(
                                        title = announcementTitle,
                                        message = announcementMessage,
                                        severity = selectedSeverity,
                                        targetRoute = selectedRoute
                                    )
                                    if (announcementTitle.trim().length >= 2 && announcementMessage.trim().length >= 3) {
                                        announcementTitle = ""
                                        announcementMessage = ""
                                    }
                                },
                                enabled = announcementTitle.trim().length >= 2 && announcementMessage.trim().length >= 3,
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("admin_publish_announcement_button")
                            ) {
                                Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isSw) "Chapisha Tangazo Sasa" else "Publish to All Tenants")
                            }
                        }
                    }
                }

                if (state.globalAnnouncements.isEmpty()) {
                    item {
                        Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, posColors.border)) {
                            Text(
                                text = if (isSw) "Hakuna matangazo yaliyotumwa bado." else "No platform announcements published yet.",
                                modifier = Modifier.padding(16.dp),
                                color = posColors.mutedText
                            )
                        }
                    }
                } else {
                    items(state.globalAnnouncements, key = { it.id }) { ann ->
                        AnnouncementAdminCard(
                            announcement = ann,
                            isSw = isSw,
                            onToggleStatus = { viewModel.toggleGlobalAnnouncementStatus(ann.id, ann.status) },
                            onDelete = { viewModel.deleteGlobalAnnouncement(ann.id) }
                        )
                    }
                }
            }

            2 -> {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, posColors.success.copy(alpha = 0.4f))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = posColors.success)
                                Text(
                                    if (isSw) "Uthibitisho wa Super Admin" else "Verified Super Admin Session",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text("Email: ${state.userProfile?.email.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                            Text("UID: ${state.userProfile?.userId.orEmpty()}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText)
                            Text(
                                text = if (isSw) {
                                    "Ruhusa zote ${PosPermission.entries.size} za mfumo zimefunguliwa. Mazungumzo binafsi ya DM yanabaki kuwa siri kwa wahusika pekee."
                                } else {
                                    "All ${PosPermission.entries.size} granular RBAC permissions active. Private 1:1 staff DM channels remain protected for participants only."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider()
                            Text(
                                if (isSw) "Barua pepe zilizoidhinishwa (Allowlist)" else "Authorized Platform Admin Allowlist",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            PlatformAdminAccess.allowedEmailsList().forEach { adminEmail ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                                    Text(adminEmail, style = MaterialTheme.typography.bodySmall, fontFamily = JetBrainsMonoFamily)
                                }
                            }
                            if (state.isInspectingExternalTenant) {
                                Button(
                                    onClick = { viewModel.returnToOwnWorkspace() },
                                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                                ) {
                                    Text(if (isSw) "Rudi Kwenye Biashara Yangu" else "Return to My Own Workspace")
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                item {
                    AdminIntelligencePanel(
                        businesses = state.businesses,
                        announcements = state.globalAnnouncements,
                        currentUid = currentUid,
                        isSw = isSw
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminIntelligencePanel(
    businesses: List<Business>,
    announcements: List<GlobalAnnouncement>,
    currentUid: String,
    isSw: Boolean
) {
    val posColors = LocalPosColors.current
    val ownCount = businesses.count { it.ownerId == currentUid || currentUid in it.memberUids }
    val externalCount = businesses.size - ownCount
    val memberCount = businesses.sumOf { it.memberUids.distinct().size }
    val branchReady = businesses.count { it.id.isNotBlank() && it.ownerId.isNotBlank() }
    val categories = businesses.groupingBy { it.businessType.ifBlank { if (isSw) "Haijabainishwa" else "Unclassified" } }
        .eachCount().entries.sortedByDescending { it.value }.take(6)
    val countries = businesses.groupingBy { it.country.ifBlank { if (isSw) "Haijabainishwa" else "Unspecified" } }
        .eachCount().entries.sortedByDescending { it.value }.take(6)
    val currencies = businesses.groupingBy { it.currency.ifBlank { "TZS" } }.eachCount()
    val published = announcements.count { it.status == "PUBLISHED" }
    val drafts = announcements.size - published
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().testTag("admin_intelligence_panel")) {
        Text(if (isSw) "Muhtasari wa Jukwaa" else "Platform Intelligence", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            if (isSw) "Muonekano wa jumla wa ukuaji, muundo wa wateja na shughuli za usimamizi." else "A cross-platform view of tenant composition, reach and administrator activity.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminMetricPill(if (isSw) "Biashara zako" else "Your workspaces", "$ownCount")
            AdminMetricPill(if (isSw) "Wateja wengine" else "Other tenants", "$externalCount")
            AdminMetricPill(if (isSw) "Watumiaji wanachama" else "Memberships", "$memberCount")
            AdminMetricPill(if (isSw) "Matangazo hai" else "Live broadcasts", "$published")
        }
        AdminInsightBreakdownCard(
            title = if (isSw) "Aina za Biashara Zinazoongoza" else "Top Business Categories",
            entries = categories.map { it.key to it.value },
            emptyLabel = if (isSw) "Hakuna data ya biashara bado." else "No business data yet."
        )
        AdminInsightBreakdownCard(
            title = if (isSw) "Usambazaji kwa Nchi" else "Tenant Reach by Country",
            entries = countries.map { it.key to it.value },
            emptyLabel = if (isSw) "Hakuna taarifa za nchi." else "No country information available."
        )
        AdminInsightBreakdownCard(
            title = if (isSw) "Sarafu Zinazotumika" else "Currencies in Use",
            entries = currencies.entries.sortedByDescending { it.value }.map { it.key to it.value },
            emptyLabel = if (isSw) "Hakuna sarafu zilizorekodiwa." else "No currency data available."
        )
        Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, posColors.border)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isSw) "Hali ya Usimamizi" else "Administration Snapshot", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                AdminInsightLine(if (isSw) "Biashara zenye taarifa za msingi" else "Workspaces with owner and ID", "$branchReady / ${businesses.size}")
                AdminInsightLine(if (isSw) "Matangazo yaliyohifadhiwa" else "Archived / draft broadcasts", "$drafts")
                AdminInsightLine(if (isSw) "Matangazo yaliyochapishwa" else "Published broadcasts", "$published")
            }
        }
    }
}

@Composable
private fun AdminInsightBreakdownCard(title: String, entries: List<Pair<String, Int>>, emptyLabel: String) {
    Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, LocalPosColors.current.border)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (entries.isEmpty()) {
                Text(emptyLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                entries.forEach { (label, count) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("$count", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminInsightLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
    }
}

@Composable
private fun AdminMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, fontFamily = JetBrainsMonoFamily)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TenantOversightCard(
    business: Business,
    isOwnWorkspace: Boolean,
    isActiveWorkspace: Boolean,
    diagnostics: TenantDiagnosticsSummary?,
    isInspecting: Boolean,
    isSw: Boolean,
    onInspect: () -> Unit,
    onSwitchInto: () -> Unit
) {
    val posColors = LocalPosColors.current
    val currency = business.currency.ifBlank { "TZS" }
    Card(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isActiveWorkspace) 2.dp else 1.dp,
            color = if (isActiveWorkspace) MaterialTheme.colorScheme.tertiary else posColors.border
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("admin_tenant_card_${business.id}")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Business,
                        contentDescription = null,
                        tint = if (isOwnWorkspace) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            business.name.ifBlank { "Unnamed Workspace" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${business.businessType} · $currency · ${business.country.ifBlank { "—" }} · ${business.memberUids.size} member(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isOwnWorkspace) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = when {
                            isActiveWorkspace -> if (isSw) "INAYOTUMIKA" else "ACTIVE"
                            isOwnWorkspace -> if (isSw) "YAKO" else "YOURS"
                            else -> if (isSw) "MPANGAJI" else "TENANT"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (business.syncShareCode.isNotBlank() || business.phone.isNotBlank() || business.email.isNotBlank()) {
                Text(
                    listOfNotNull(
                        business.syncShareCode.takeIf { it.isNotBlank() }?.let { "Sync: $it" },
                        business.phone.takeIf { it.isNotBlank() },
                        business.email.takeIf { it.isNotBlank() }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }

            if (diagnostics != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().testTag("admin_tenant_diagnostics_${business.id}")
                ) {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(10.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Branches: ${diagnostics.branchCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text("Staff: ${diagnostics.memberCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text("SKUs: ${diagnostics.productCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text("Customers: ${diagnostics.customerCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Sales (${diagnostics.salesCount}): ${MoneyFormatter.format(diagnostics.totalSalesVolumeMinor, currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFamily,
                                color = posColors.success
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onInspect,
                    enabled = !isInspecting,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("admin_inspect_tenant_${business.id}")
                ) {
                    if (isInspecting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSw) "Takwimu" else "Inspect")
                }
                Button(
                    onClick = onSwitchInto,
                    enabled = !isActiveWorkspace,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("admin_switch_tenant_${business.id}")
                ) {
                    Icon(
                        if (isActiveWorkspace) Icons.Filled.CheckCircle else Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            isActiveWorkspace -> if (isSw) "Imeunganishwa" else "Active"
                            else -> if (isSw) "Fungua" else "Switch In"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnouncementAdminCard(
    announcement: GlobalAnnouncement,
    isSw: Boolean,
    onToggleStatus: () -> Unit,
    onDelete: () -> Unit
) {
    val posColors = LocalPosColors.current
    val isPublished = announcement.status == "PUBLISHED"
    val accent = when (announcement.severity) {
        "CRITICAL" -> posColors.danger
        "WARNING" -> posColors.warning
        else -> posColors.accentBlue
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("admin_announcement_card_${announcement.id}")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${announcement.severity} · ${announcement.status}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onToggleStatus) {
                        Text(
                            if (isPublished) {
                                if (isSw) "Hifadhi" else "Archive"
                            } else {
                                if (isSw) "Chapisha Tena" else "Republish"
                            }
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete announcement",
                            tint = posColors.danger
                        )
                    }
                }
            }
            Text(announcement.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(announcement.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Target: ${announcement.targetRoute} · By: ${announcement.createdByEmail.ifBlank { announcement.createdByUid }}",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText
            )
        }
    }
}
