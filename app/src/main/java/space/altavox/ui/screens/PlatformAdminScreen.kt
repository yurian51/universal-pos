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
import androidx.compose.material3.Switch
import androidx.compose.runtime.DisposableEffect
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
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
                Tab(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    text = { Text(if (isSw) "Uendeshaji" else "Operations") },
                    modifier = Modifier.testTag("admin_tab_operations")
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
            3 -> {
                item {
                    AdminIntelligencePanel(
                        businesses = state.businesses,
                        announcements = state.globalAnnouncements,
                        currentUid = currentUid,
                        isSw = isSw
                    )
                }
            }
            else -> {
                item {
                    AdminOperationsCenter(
                        businesses = state.businesses,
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
private fun AdminOperationsCenter(
    businesses: List<Business>,
    isSw: Boolean
) {
    val db = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    val root = remember { db.collection("platform_admin").document("control_center") }
    var firebaseStatus by remember { mutableStateOf(if (isSw) "Inakagua..." else "Checking...") }
    var controlLoaded by remember { mutableStateOf(false) }
    var maintenance by remember { mutableStateOf(false) }
    var savedMaintenance by remember { mutableStateOf(false) }
    var rolloutVersion by remember { mutableStateOf("") }
    var rolloutPercent by remember { mutableStateOf("0") }
    var savedRolloutVersion by remember { mutableStateOf("") }
    var savedRolloutPercent by remember { mutableStateOf("0") }
    var flags by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var paymentCount by remember { mutableStateOf(0) }
    var revenueMinor by remember { mutableStateOf(0L) }
    var activeSubscriptions by remember { mutableStateOf(0) }
    var overdueAccounts by remember { mutableStateOf(0) }
    var renewalsDue by remember { mutableStateOf(0) }
    var planLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var auditLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var copilotQuestion by remember { mutableStateOf("") }
    var copilotAnswer by remember { mutableStateOf("") }
    var actionMessage by remember { mutableStateOf("") }
    val uid = auth.currentUser?.uid.orEmpty()
    val email = auth.currentUser?.email.orEmpty()

    DisposableEffect(root) {
        val healthListener = root.get().addOnSuccessListener { snapshot ->
            firebaseStatus = if (snapshot.exists()) {
                if (isSw) "Firebase Firestore inapatikana" else "Firebase Firestore reachable"
            } else {
                if (isSw) "Firebase inapatikana; control center bado haijaanzishwa" else "Firebase reachable; control center not initialized yet"
            }
        }.addOnFailureListener { error ->
            firebaseStatus = (if (isSw) "Haikuweza kuthibitisha Firebase: " else "Firebase check failed: ") + (error.localizedMessage ?: "unknown")
        }
        val controlReg = root.addSnapshotListener { snap, error ->
            if (error == null && snap != null && snap.exists()) {
                maintenance = snap.getBoolean("maintenanceMode") ?: false
                savedMaintenance = maintenance
                rolloutVersion = snap.getString("targetVersion").orEmpty()
                savedRolloutVersion = rolloutVersion
                rolloutPercent = (snap.getLong("rolloutPercent") ?: 0L).toString()
                savedRolloutPercent = rolloutPercent
                controlLoaded = true
            } else if (error == null && snap != null) {
                controlLoaded = true
            } else if (error != null) {
                actionMessage = (if (isSw) "Hitilafu ya control center: " else "Control center error: ") + (error.localizedMessage ?: "unknown")
            }
        }
        val flagsReg = root.collection("feature_flags").addSnapshotListener { snap, _ ->
            if (snap != null) flags = snap.documents.associate { it.id to (it.getBoolean("enabled") ?: false) }
        }
        val paymentsReg = root.collection("subscription_payments").addSnapshotListener { snap, _ ->
            if (snap != null) {
                paymentCount = snap.size()
                revenueMinor = snap.documents.filter {
                    it.getString("status") in setOf("PAID", "CONFIRMED", "SETTLED")
                }.sumOf { it.getLong("amountMinor") ?: 0L }
            }
        }
        val accountsReg = root.collection("subscription_accounts").addSnapshotListener { snap, _ ->
            if (snap != null) {
                activeSubscriptions = snap.documents.count { it.getString("status") == "ACTIVE" }
                overdueAccounts = snap.documents.count { (it.getLong("balanceDueMinor") ?: 0L) > 0L || it.getString("status") == "OVERDUE" }
                val horizon = System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L
                renewalsDue = snap.documents.count { doc ->
                    val renewal = doc.getTimestamp("renewalAt")?.toDate()?.time ?: Long.MAX_VALUE
                    doc.getString("status") == "ACTIVE" && renewal in System.currentTimeMillis()..horizon
                }
            }
        }
        val plansReg = root.collection("subscription_plans").addSnapshotListener { snap, _ ->
            if (snap != null) planLines = snap.documents.map { doc ->
                "${doc.getString("name") ?: doc.id} · ${doc.getLong("priceMinor") ?: 0L} · ${doc.getString("billingCycle") ?: "MONTHLY"}"
            }
        }
        val auditReg = root.collection("audit_events").orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(12)
            .addSnapshotListener { snap, _ ->
                if (snap != null) auditLines = snap.documents.map {
                    "${it.getString("action").orEmpty()} · ${it.getString("actorEmail").orEmpty()} · ${it.getString("createdAt") ?: "—"}"
                }
            }
        onDispose {
            controlReg.remove()
            flagsReg.remove()
            paymentsReg.remove()
            accountsReg.remove()
            plansReg.remove()
            auditReg.remove()
        }
    }

    fun recordAdminAction(action: String, details: String) {
        root.collection("audit_events").add(
            mapOf(
                "action" to action,
                "details" to details.take(500),
                "actorUid" to uid,
                "actorEmail" to email,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
    }

    fun saveControlCenter() {
        val percent = rolloutPercent.toIntOrNull()
        if (percent == null || percent !in 0..100) {
            actionMessage = if (isSw) "Asilimia ya rollout iwe kati ya 0 na 100." else "Rollout percentage must be between 0 and 100."
            return
        }
        root.set(
            mapOf(
                "maintenanceMode" to maintenance,
                "targetVersion" to rolloutVersion.trim(),
                "rolloutPercent" to percent,
                "updatedByUid" to uid,
                "updatedByEmail" to email,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            com.google.firebase.firestore.SetOptions.merge()
        ).addOnSuccessListener {
            savedMaintenance = maintenance
            savedRolloutVersion = rolloutVersion
            savedRolloutPercent = percent.toString()
            actionMessage = if (isSw) "Mipangilio ya jukwaa imehifadhiwa." else "Platform controls saved."
            recordAdminAction("UPDATE_PLATFORM_CONTROLS", "maintenance=$maintenance; version=$rolloutVersion; rollout=$percent%")
        }.addOnFailureListener {
            actionMessage = (if (isSw) "Imeshindikana kuhifadhi: " else "Save failed: ") + (it.localizedMessage ?: "unknown")
        }
    }

    val knownFlags = listOf(
        "ai_copilot" to (if (isSw) "AI Admin Copilot" else "AI Admin Copilot"),
        "new_checkout" to (if (isSw) "Checkout mpya" else "New checkout"),
        "whatsapp_integration" to "WhatsApp integration",
        "advanced_reports" to (if (isSw) "Ripoti za kina" else "Advanced reports"),
        "beta_features" to "Beta features"
    )

    Column(Modifier.fillMaxWidth().testTag("admin_operations_center"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (isSw) "Kituo cha Uendeshaji wa Jukwaa" else "Platform Operations Center", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(if (isSw) "Udhibiti wa mifumo, mapato, usalama, AI na utoaji wa matoleo." else "Central controls for infrastructure, subscriptions, security, intelligence and releases.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        AdminOperationsCard(if (isSw) "1. Afya ya Mfumo" else "1. Live System Health") {
            AdminInsightLine("Firebase / Firestore", firebaseStatus)
            AdminInsightLine("API", if (isSw) "HAIJATHIBITISHWA — telemetry haijaunganishwa" else "UNVERIFIED — API telemetry not connected")
            AdminInsightLine("Database", if (isSw) "Firestore pekee imekaguliwa" else "Firestore connectivity only")
            AdminInsightLine("Offline sync", if (isSw) "Hali ya vifaa haikusanywi hapa bado" else "Device sync telemetry not ingested yet")
            AdminInsightLine("Background jobs", if (isSw) "Job heartbeat haijaunganishwa" else "Worker heartbeat not connected")
            Text(if (isSw) "Hali ya API, worker na vifaa itakuwa live baada ya kuunganisha heartbeat agents/server monitoring." else "API, worker and device-level health becomes live after heartbeat agents and server monitoring are connected.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        AdminOperationsCard(if (isSw) "2. Usajili na Mapato" else "2. Subscription & Revenue Center") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminMetricPill(if (isSw) "Malipo yaliyorekodiwa" else "Payment records", "$paymentCount")
                AdminMetricPill(if (isSw) "Usajili hai" else "Active subscriptions", "$activeSubscriptions")
                AdminMetricPill(if (isSw) "Madeni" else "Overdue accounts", "$overdueAccounts")
                AdminMetricPill(if (isSw) "Renewal siku 30" else "Renewals in 30 days", "$renewalsDue")
                AdminMetricPill(if (isSw) "Mapato (minor units)" else "Revenue (minor units)", revenueMinor.toString())
            }
            Text(if (isSw) "Mipango ya usajili" else "Subscription plans", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (planLines.isEmpty()) Text(if (isSw) "Hakuna mipango iliyosajiliwa bado." else "No subscription plans configured yet.", style = MaterialTheme.typography.bodySmall)
            planLines.forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
            Text(if (isSw) "Renewal, madeni na malipo ya gateway yataonekana baada ya kuunganisha billing provider na kuingiza subscription_payments. Takwimu hizi ni rekodi zilizopo tu." else "Renewals, arrears and gateway settlements require a billing provider integration. Figures above are only records currently stored in subscription_payments.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        AdminOperationsCard(if (isSw) "3. Kituo cha Usalama" else "3. Security Command Center") {
            AdminInsightLine(if (isSw) "Akaunti ya msimamizi" else "Current admin", email.ifBlank { "—" })
            AdminInsightLine(if (isSw) "Uthibitisho wa barua pepe" else "Email verification", if (auth.currentUser?.isEmailVerified == true) "VERIFIED" else "NOT VERIFIED")
            Text(if (isSw) "Audit trail hapa inahifadhi vitendo vya Admin Console. Login history, suspicious sign-ins na device sessions bado vinahitaji Firebase Authentication audit pipeline." else "This audit trail records Admin Console actions. Login history, suspicious sign-ins and device sessions still require an Authentication audit pipeline.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (auditLines.isEmpty()) Text(if (isSw) "Bado hakuna vitendo vya admin vilivyorekodiwa." else "No admin actions recorded yet.", style = MaterialTheme.typography.bodySmall)
            auditLines.forEach { Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }

        AdminOperationsCard(if (isSw) "4. AI Admin Copilot" else "4. AI Admin Copilot") {
            OutlinedTextField(
                value = copilotQuestion,
                onValueChange = { copilotQuestion = it },
                label = { Text(if (isSw) "Uliza kuhusu ukuaji au changamoto" else "Ask about growth or risks") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
            Button(onClick = {
                val total = businesses.size
                val categories = businesses.groupingBy { it.businessType.ifBlank { "Unclassified" } }.eachCount()
                val top = categories.maxByOrNull { it.value }
                copilotAnswer = when {
                    copilotQuestion.isBlank() -> if (isSw) "Andika swali kwanza." else "Enter a question first."
                    total == 0 -> if (isSw) "Hakuna biashara zilizopakiwa ili kufanya uchanganuzi." else "No tenant data is loaded for analysis."
                    else -> if (isSw) "Uchanganuzi wa awali (heuristic, si AI ya modeli): biashara $total zimepakiwa. Aina inayoongoza ni ${top?.key ?: "—"} (${top?.value ?: 0}). Chunguza ukuaji kwa kulinganisha vipindi, mapato ya subscription na retention kabla ya kufanya uamuzi." else "Preliminary rule-based insight (not model-generated AI): $total tenants are loaded. Leading category: ${top?.key ?: "—"} (${top?.value ?: 0}). Compare period growth, subscription revenue and retention before making decisions."
                }
                recordAdminAction("RUN_ADMIN_INSIGHT", copilotQuestion)
            }, enabled = copilotQuestion.isNotBlank()) { Text(if (isSw) "Changanua" else "Analyze") }
            if (copilotAnswer.isNotBlank()) Text(copilotAnswer, style = MaterialTheme.typography.bodySmall)
            Text(if (isSw) "Hii ni rule-based insight ya awali. AI model/API itaunganishwa tofauti kabla ya kuitwa AI Copilot kamili." else "This is a preliminary rule-based insight. A model/API integration is required before this becomes a full AI copilot.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        AdminOperationsCard(if (isSw) "5. Feature Flags" else "5. Feature Flags") {
            knownFlags.forEach { (key, label) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = flags[key] ?: false,
                        onCheckedChange = { enabled ->
                            root.collection("feature_flags").document(key).set(
                                mapOf("enabled" to enabled, "updatedByUid" to uid, "updatedAt" to FieldValue.serverTimestamp()),
                                com.google.firebase.firestore.SetOptions.merge()
                            ).addOnSuccessListener {
                                recordAdminAction("SET_FEATURE_FLAG", "$key=$enabled")
                                actionMessage = "$label: $enabled"
                            }.addOnFailureListener { actionMessage = it.localizedMessage ?: "Feature flag update failed" }
                        }
                    )
                }
            }
            Text(if (isSw) "Flags hizi zinahifadhiwa kwenye Firestore. App clients lazima zisome flags kabla ya feature husika kuathiriwa." else "Flags are persisted in Firestore. Client apps must consume them before a flag changes feature behaviour.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        AdminOperationsCard(if (isSw) "6. Udhibiti wa Platform" else "6. Platform Control Center") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (isSw) "Maintenance mode" else "Maintenance mode", fontWeight = FontWeight.SemiBold)
                    Text(if (isSw) "Weka jukwaa kwenye matengenezo" else "Place the platform into maintenance mode", style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = maintenance, onCheckedChange = { maintenance = it })
            }
            OutlinedTextField(value = rolloutVersion, onValueChange = { rolloutVersion = it }, label = { Text(if (isSw) "Toleo lengwa" else "Target version") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = rolloutPercent, onValueChange = { rolloutPercent = it.filter(Char::isDigit).take(3) }, label = { Text("Rollout percentage (0–100)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = { saveControlCenter() }, enabled = controlLoaded && (maintenance != savedMaintenance || rolloutVersion != savedRolloutVersion || rolloutPercent != savedRolloutPercent), modifier = Modifier.fillMaxWidth()) {
                Text(if (isSw) "Hifadhi udhibiti wa jukwaa" else "Save platform controls")
            }
            Text(if (isSw) "Maintenance na rollout huhifadhi sera. Enforcement kwenye API, web na app clients lazima iunganishwe kabla ya kuathiri watumiaji." else "Maintenance and rollout policies are persisted here. API, web and app clients must enforce them before users are affected.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (actionMessage.isNotBlank()) Text(actionMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun AdminOperationsCard(title: String, content: @Composable () -> Unit) {
    Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, LocalPosColors.current.border)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            content()
        }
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
