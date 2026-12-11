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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
    var tenantStatusFilter by remember { mutableStateOf("ALL") }
    var tenantTierFilter by remember { mutableStateOf("ALL") }
    var tenantCountryFilter by remember { mutableStateOf("ALL") }
    var announcementTitle by remember { mutableStateOf("") }
    var announcementMessage by remember { mutableStateOf("") }
    var announcementSwahiliTitle by remember { mutableStateOf("") }
    var announcementSwahiliMessage by remember { mutableStateOf("") }
    var selectedSeverity by remember { mutableStateOf("INFO") }
    var selectedRoute by remember { mutableStateOf("DASHBOARD") }
    var managingEntitlementBiz by remember { mutableStateOf<Business?>(null) }

    val countryOptions = remember(state.businesses) {
        listOf("ALL") + state.businesses
            .map { it.country.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    val filteredBusinesses = remember(state.businesses, tenantQuery, tenantStatusFilter, tenantTierFilter, tenantCountryFilter) {
        val q = tenantQuery.trim()
        val sorted = state.businesses.sortedWith(
            compareByDescending<Business> { it.ownerId == currentUid || currentUid in it.memberUids }
                .thenBy { it.name.lowercase() }
        )
        sorted.filter { business ->
            val matchesQuery = q.isBlank() || listOf(
                business.name,
                business.businessType,
                business.currency,
                business.country,
                business.syncShareCode,
                business.id,
                business.phone,
                business.email
            ).any { it.contains(q, ignoreCase = true) }
            val matchesStatus = when (tenantStatusFilter) {
                "ACTIVE" -> !business.isSuspended
                "SUSPENDED" -> business.isSuspended
                else -> true
            }
            val matchesTier = tenantTierFilter == "ALL" ||
                business.subscriptionTier.ifBlank { "STANDARD" }.equals(tenantTierFilter, ignoreCase = true)
            val matchesCountry = tenantCountryFilter == "ALL" ||
                business.country.equals(tenantCountryFilter, ignoreCase = true)
            matchesQuery && matchesStatus && matchesTier && matchesCountry
        }
    }

    val activeTenantCount = remember(state.businesses) {
        state.businesses.count { !it.isSuspended }
    }
    val suspendedTenantCount = remember(state.businesses) {
        state.businesses.count { it.isSuspended }
    }
    val setupDoneCount = remember(state.businesses) {
        state.businesses.count { it.initialSetupComplete }
    }
    val publishedCount = remember(state.globalAnnouncements) {
        state.globalAnnouncements.count { it.status == "PUBLISHED" }
    }
    val countriesCount = remember(state.businesses) {
        state.businesses.map { it.country.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.size
    }
    val enterpriseCount = remember(state.businesses) {
        state.businesses.count { it.subscriptionTier == "ENTERPRISE" }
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
                                label = if (isSw) "Hai" else "Active",
                                value = "$activeTenantCount",
                                modifier = Modifier.testTag("admin_metric_active_tenants")
                            )
                            AdminMetricPill(
                                label = if (isSw) "Zimesimamishwa" else "Suspended",
                                value = "$suspendedTenantCount",
                                modifier = Modifier.testTag("admin_metric_suspended_tenants")
                            )
                            AdminMetricPill(
                                label = if (isSw) "Nchi" else "Countries",
                                value = "$countriesCount"
                            )
                            AdminMetricPill(
                                label = "Enterprise",
                                value = "$enterpriseCount",
                                modifier = Modifier.testTag("admin_metric_enterprise")
                            )
                            AdminMetricPill(
                                label = if (isSw) "Setup Tayari" else "Setup Done",
                                value = "$setupDoneCount/${state.businesses.size}"
                            )
                            AdminMetricPill(
                                label = if (isSw) "Matangazo Hai" else "Broadcasts",
                                value = "$publishedCount",
                                modifier = Modifier.testTag("admin_metric_broadcasts")
                            )
                            AdminMetricPill(
                                label = if (isSw) "Matoleo" else "Releases",
                                value = "${state.platformReleases.size}",
                                modifier = Modifier.testTag("admin_metric_releases")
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
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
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
                    text = { Text(if (isSw) "Matoleo (${state.platformReleases.size})" else "Releases (${state.platformReleases.size})") },
                    modifier = Modifier.testTag("admin_tab_releases")
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text(if (isSw) "Usalama" else "Security") },
                    modifier = Modifier.testTag("admin_tab_security")
                )
                Tab(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    text = { Text("AI Copilot") },
                    modifier = Modifier.testTag("admin_tab_ai_copilot")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                if (state.businesses.isNotEmpty()) {
                    item {
                        ModuleAdoptionStrip(businesses = state.businesses, isSw = isSw)
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tenantQuery,
                            onValueChange = { tenantQuery = it },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            placeholder = {
                                Text(if (isSw) "Tafuta biashara, sarafu, nchi, simu, barua au Sync ID..." else "Search tenant, currency, country, phone, email or sync ID...")
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_tenant_search_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        Text(
                            if (isSw) "Chuja hali" else "Status",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ALL", "ACTIVE", "SUSPENDED").forEach { status ->
                                val label = when (status) {
                                    "ACTIVE" -> if (isSw) "Hai" else "Active"
                                    "SUSPENDED" -> if (isSw) "Imesimamishwa" else "Suspended"
                                    else -> if (isSw) "Zote" else "All"
                                }
                                FilterChip(
                                    selected = tenantStatusFilter == status,
                                    onClick = { tenantStatusFilter = status },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("admin_status_filter_$status")
                                )
                            }
                        }
                        Text(
                            if (isSw) "Chuja mpango" else "Subscription",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ALL", "FREE", "STANDARD", "ENTERPRISE").forEach { tier ->
                                FilterChip(
                                    selected = tenantTierFilter == tier,
                                    onClick = { tenantTierFilter = tier },
                                    label = { Text(if (tier == "ALL") (if (isSw) "Zote" else "All") else tier) },
                                    modifier = Modifier.testTag("admin_tier_filter_$tier")
                                )
                            }
                        }
                        if (countryOptions.size > 1) {
                            Text(
                                if (isSw) "Chuja nchi" else "Country",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                countryOptions.take(12).forEach { country ->
                                    FilterChip(
                                        selected = tenantCountryFilter == country,
                                        onClick = { tenantCountryFilter = country },
                                        label = { Text(if (country == "ALL") (if (isSw) "Zote" else "All") else country) },
                                        modifier = Modifier.testTag("admin_country_filter_${country.hashCode()}")
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (isSw) {
                                    "${filteredBusinesses.size} kati ya ${state.businesses.size} biashara"
                                } else {
                                    "${filteredBusinesses.size} of ${state.businesses.size} tenants"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = {
                                tenantQuery = ""
                                tenantStatusFilter = "ALL"
                                tenantTierFilter = "ALL"
                                tenantCountryFilter = "ALL"
                            }) {
                                Text(if (isSw) "Futa vichujio" else "Clear filters")
                            }
                        }
                    }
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
                            onManageEntitlements = { managingEntitlementBiz = biz },
                            onToggleSuspension = { viewModel.quickToggleTenantSuspension(biz) },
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
                                label = { Text(if (isSw) "Ujumbe wa Tangazo (English)" else "Broadcast Message (English)") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth().testTag("admin_announcement_message_input")
                            )
                            Text(
                                if (isSw) "Toleo la Kiswahili (si lazima)" else "Swahili variant (optional)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = announcementSwahiliTitle,
                                onValueChange = { announcementSwahiliTitle = it },
                                label = { Text("Kichwa cha Tangazo (Kiswahili)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_announcement_swahili_title_input")
                            )
                            OutlinedTextField(
                                value = announcementSwahiliMessage,
                                onValueChange = { announcementSwahiliMessage = it },
                                label = { Text("Ujumbe wa Tangazo (Kiswahili)") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth().testTag("admin_announcement_swahili_message_input")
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
                                        swahiliTitle = announcementSwahiliTitle,
                                        swahiliMessage = announcementSwahiliMessage,
                                        severity = selectedSeverity,
                                        targetRoute = selectedRoute
                                    )
                                    if (announcementTitle.trim().length >= 2 && announcementMessage.trim().length >= 3) {
                                        announcementTitle = ""
                                        announcementMessage = ""
                                        announcementSwahiliTitle = ""
                                        announcementSwahiliMessage = ""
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
                    PlatformReleasesSection(
                        releases = state.platformReleases,
                        isSw = isSw,
                        onPublishRelease = { platformId, latestCode, latestName, minCode, channel, notes, downloadUrl, playStoreUrl ->
                            viewModel.publishPlatformRelease(
                                platformId = platformId,
                                latestVersionCode = latestCode,
                                latestVersionName = latestName,
                                minSupportedVersionCode = minCode,
                                releaseChannel = channel,
                                releaseNotes = notes,
                                downloadUrl = downloadUrl,
                                playStoreUrl = playStoreUrl
                            )
                        }
                    )
                }
            }

            4 -> {
                item {
                    PlatformAdminCopilotSection(
                        isSw = isSw,
                        isBusy = state.isAdminCopilotBusy,
                        responseText = state.adminCopilotResponse,
                        errorText = state.adminCopilotError,
                        onAskPrompt = { prompt -> viewModel.askAdminCopilot(prompt) }
                    )
                }
            }

            else -> {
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
        }
    }

    managingEntitlementBiz?.let { biz ->
        TenantEntitlementDialog(
            business = biz,
            isSw = isSw,
            onDismiss = { managingEntitlementBiz = null },
            onSave = { tier, susp, hr, assets, fleet, proj, qc, bom ->
                viewModel.updateTenantEntitlements(
                    businessId = biz.id,
                    subscriptionTier = tier,
                    isSuspended = susp,
                    enableHrPayroll = hr,
                    enableAssets = assets,
                    enableFleet = fleet,
                    enableProjects = proj,
                    enableQuality = qc,
                    enableManufacturingBom = bom
                )
            }
        )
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
private fun ModuleAdoptionStrip(
    businesses: List<Business>,
    isSw: Boolean
) {
    val adoptionCounts = remember(businesses) {
        listOf(
            "HR" to businesses.count { it.enableHrPayroll },
            "Assets" to businesses.count { it.enableAssets },
            "Fleet" to businesses.count { it.enableFleet },
            "Projects" to businesses.count { it.enableProjects },
            "QC" to businesses.count { it.enableQuality },
            "BOM" to businesses.count { it.enableManufacturingBom },
            "Restaurant" to businesses.count { it.enableRestaurantModule },
            "Pharmacy" to businesses.count { it.enablePharmacyModule },
            "Online Store" to businesses.count { it.onlineStoreEnabled }
        )
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("admin_module_adoption_strip")
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isSw) "Matumizi ya Moduli Katika Biashara" else "Platform Module Adoption",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                adoptionCounts.forEach { (label, count) ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (count > 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "$label: $count",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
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
    onManageEntitlements: () -> Unit,
    onToggleSuspension: () -> Unit,
    onSwitchInto: () -> Unit
) {
    val posColors = LocalPosColors.current
    var showDetails by remember(business.id) { mutableStateOf(false) }
    val currency = business.currency.ifBlank { "TZS" }
    val tierLabel = business.subscriptionTier.ifBlank { "STANDARD" }
    Card(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isActiveWorkspace) 2.dp else 1.dp,
            color = when {
                business.isSuspended -> posColors.danger
                isActiveWorkspace -> MaterialTheme.colorScheme.tertiary
                else -> posColors.border
            }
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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (tierLabel) {
                            "ENTERPRISE" -> MaterialTheme.colorScheme.tertiaryContainer
                            "FREE" -> MaterialTheme.colorScheme.surfaceVariant
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = tierLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                    if (business.isSuspended) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = posColors.dangerContainer
                        ) {
                            Text(
                                text = if (isSw) "IMESIMAMISHWA" else "SUSPENDED",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = posColors.danger,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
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
                            Text("${if (isSw) "Matawi" else "Branches"}: ${diagnostics.branchCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text("${if (isSw) "Wafanyakazi" else "Staff"}: ${diagnostics.memberCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text("SKUs: ${diagnostics.productCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text("${if (isSw) "Wateja" else "Customers"}: ${diagnostics.customerCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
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

            AnimatedVisibility(visible = showDetails) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().testTag("admin_tenant_details_panel_${business.id}")
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "ID: ${business.id} · Owner: ${business.ownerId.take(12)}…",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = posColors.mutedText
                        )
                        Text(
                            text = listOf(
                                if (business.initialSetupComplete) "Setup: Complete" else "Setup: Pending",
                                "Fiscal: ${business.fiscalPeriodLabel.ifBlank { "—" }}",
                                "Tax: ${String.format(java.util.Locale.US, "%.1f%%", business.taxRateBps / 100.0)}"
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val enabledModules = listOfNotNull(
                            if (business.enableHrPayroll) "HR" else null,
                            if (business.enableAssets) "Assets" else null,
                            if (business.enableFleet) "Fleet" else null,
                            if (business.enableProjects) "Projects" else null,
                            if (business.enableQuality) "QC" else null,
                            if (business.enableManufacturingBom) "BOM" else null,
                            if (business.enableRestaurantModule) "Restaurant" else null,
                            if (business.enablePharmacyModule) "Pharmacy" else null,
                            if (business.onlineStoreEnabled) "Online Store" else null
                        )
                        Text(
                            text = if (enabledModules.isEmpty()) {
                                if (isSw) "Moduli: Msingi pekee (POS)" else "Modules: Core POS only"
                            } else {
                                "${if (isSw) "Moduli" else "Modules"}: ${enabledModules.joinToString(", ")}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isOwnWorkspace) {
                            Text(
                                text = if (isSw) {
                                    "Ulinzi wa Faragha: Mauzo, bidhaa na ujumbe wa mteja vimefungwa kwa wanachama wa biashara hii pekee."
                                } else {
                                    "Tenant Privacy Isolation: Operational sales, inventory, and chat records are restricted to active workspace members."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isOwnWorkspace) {
                    OutlinedButton(
                        onClick = onInspect,
                        enabled = !isInspecting,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_inspect_tenant_${business.id}")
                    ) {
                        if (isInspecting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSw) "Takwimu" else "Inspect")
                    }
                } else {
                    OutlinedButton(
                        onClick = { showDetails = !showDetails },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_details_tenant_${business.id}")
                    ) {
                        Icon(
                            if (showDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSw) "Maelezo" else "Details")
                    }
                }
                OutlinedButton(
                    onClick = onManageEntitlements,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_entitlements_tenant_${business.id}")
                ) {
                    Text(if (isSw) "Moduli" else "Tier & Modules")
                }
                if (isOwnWorkspace) {
                    Button(
                        onClick = onSwitchInto,
                        enabled = !isActiveWorkspace,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_switch_tenant_${business.id}")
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
                } else {
                    OutlinedButton(
                        onClick = onToggleSuspension,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (business.isSuspended) posColors.success else posColors.danger
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_toggle_suspend_${business.id}")
                    ) {
                        Icon(
                            if (business.isSuspended) Icons.Filled.PlayArrow else Icons.Filled.Block,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (business.isSuspended) {
                                if (isSw) "Washa" else "Activate"
                            } else {
                                if (isSw) "Simamisha" else "Suspend"
                            }
                        )
                    }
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
            Text(announcement.localizedTitle(isSw), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(announcement.localizedMessage(isSw), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Target: ${announcement.targetRoute} · By: ${announcement.createdByEmail.ifBlank { announcement.createdByUid }}",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText
            )
        }
    }
}
