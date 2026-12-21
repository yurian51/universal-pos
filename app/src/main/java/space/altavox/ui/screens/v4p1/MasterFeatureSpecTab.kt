package space.altavox.ui.screens.v4p1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.catalog.FeatureRepoStatus
import space.altavox.domain.catalog.FeatureSpecEntry
import space.altavox.domain.catalog.MasterFeatureSpecCatalog
import space.altavox.domain.catalog.SpecDomain
import space.altavox.domain.model.Business
import space.altavox.domain.model.IndustryCapabilityResolver
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterFeatureSpecTab(
    business: Business?,
    isSw: Boolean
) {
    val posColors = LocalPosColors.current
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<FeatureRepoStatus?>(null) }
    var domainFilter by remember { mutableStateOf<SpecDomain?>(null) }
    var tanzaniaOnly by remember { mutableStateOf(false) }
    var businessOnly by remember { mutableStateOf(false) }

    val activeCapabilities = remember(business) {
        IndustryCapabilityResolver.resolveForBusiness(business)
    }

    val overallSummary = remember { MasterFeatureSpecCatalog.summarize() }
    val filtered = remember(query, statusFilter, domainFilter, tanzaniaOnly, businessOnly, activeCapabilities) {
        MasterFeatureSpecCatalog.filter(
            query = query,
            domain = domainFilter,
            repoStatus = statusFilter,
            tanzaniaPriorityOnly = tanzaniaOnly,
            activeCapabilities = if (businessOnly) activeCapabilities else null
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("master_feature_spec_tab"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isSw) {
                                "Master Feature Spec v${MasterFeatureSpecCatalog.SPEC_VERSION} (${MasterFeatureSpecCatalog.BENCHMARK_DOMAIN_COUNT} Moduli)"
                            } else {
                                "Master Feature Spec v${MasterFeatureSpecCatalog.SPEC_VERSION} (${MasterFeatureSpecCatalog.BENCHMARK_DOMAIN_COUNT} Domains)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (isSw) {
                            "Hali halisi ya msimbo (${overallSummary.total} vipengele vilivyounganishwa kutoka benchmark ya ~${MasterFeatureSpecCatalog.BENCHMARK_CAPABILITY_COUNT}). Hakuna madai bandia ya TRA/TCRA/malipo."
                        } else {
                            "Verified codebase audit (${overallSummary.total} consolidated specs mapped from ~${MasterFeatureSpecCatalog.BENCHMARK_CAPABILITY_COUNT} benchmark capabilities). External providers stay flagged honestly."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SpecMetricPill(
                            label = if (isSw) "Imekamilika" else "Implemented",
                            value = "${overallSummary.implemented}",
                            tint = posColors.success
                        )
                        SpecMetricPill(
                            label = if (isSw) "Sehemu" else "Partial",
                            value = "${overallSummary.partial}",
                            tint = posColors.warning
                        )
                        SpecMetricPill(
                            label = if (isSw) "Mtoa Huduma" else "Provider Req",
                            value = "${overallSummary.providerRequired}",
                            tint = posColors.danger
                        )
                        SpecMetricPill(
                            label = if (isSw) "Imepangwa" else "Planned",
                            value = "${overallSummary.planned}",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        SpecMetricPill(
                            label = "TZ Priority",
                            value = "${overallSummary.tanzaniaPriorityCount}",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search specs") },
                placeholder = {
                    Text(if (isSw) "Tafuta ID, moduli, TRA, SMS, M-Pesa…" else "Search ID, module, TRA, SMS, M-Pesa…")
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("spec_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = tanzaniaOnly,
                    onClick = { tanzaniaOnly = !tanzaniaOnly },
                    label = { Text(if (isSw) "Kipaumbele TZ" else "TZ Priority") },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("spec_filter_tz")
                )
                FilterChip(
                    selected = businessOnly,
                    onClick = { businessOnly = !businessOnly },
                    label = { Text(if (isSw) "Biashara Yangu" else "My Profile") },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("spec_filter_profile")
                )
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text(if (isSw) "Zote (${overallSummary.total})" else "All (${overallSummary.total})") },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
                FeatureRepoStatus.entries.forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text(if (isSw) st.labelSw else st.labelEn) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = domainFilter == null,
                    onClick = { domainFilter = null },
                    label = { Text(if (isSw) "Moduli Zote (22)" else "All Domains (22)") },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
                SpecDomain.entries.forEach { dom ->
                    FilterChip(
                        selected = domainFilter == dom,
                        onClick = { domainFilter = if (domainFilter == dom) null else dom },
                        label = { Text(dom.code) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }

        item {
            Text(
                text = if (isSw) {
                    "Inaonyesha rekodi ${filtered.size} kati ya ${overallSummary.total}"
                } else {
                    "Showing ${filtered.size} of ${overallSummary.total} specification entries"
                },
                style = MaterialTheme.typography.labelMedium,
                color = posColors.mutedText
            )
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isSw) "Hakuna kipengele kinacholingana na vichujio vyako." else "No specifications match the active filters.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp),
                        color = posColors.mutedText
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { entry ->
                FeatureSpecEntryCard(entry = entry, isSw = isSw)
            }
        }
    }
}

@Composable
private fun SpecMetricPill(
    label: String,
    value: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun FeatureSpecEntryCard(
    entry: FeatureSpecEntry,
    isSw: Boolean
) {
    val posColors = LocalPosColors.current
    val statusColor = when (entry.repoStatus) {
        FeatureRepoStatus.IMPLEMENTED -> posColors.success
        FeatureRepoStatus.PARTIAL -> posColors.warning
        FeatureRepoStatus.PROVIDER_REQUIRED -> posColors.danger
        FeatureRepoStatus.PLANNED -> MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spec_entry_${entry.id}")
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.id,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${entry.domain.code} • ${entry.submodule}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
                Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.14f)) {
                    Text(
                        text = if (isSw) entry.repoStatus.labelSw else entry.repoStatus.labelEn,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = if (isSw) entry.titleSw else entry.titleEn,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${if (isSw) entry.classification.labelSw else entry.classification.labelEn} • Offline: ${entry.offlineSupport} • RBAC: ${entry.permissionKey}",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText
            )
            Text(
                text = "Module: ${entry.routeOrModule}",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = entry.securityNote,
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
            if (entry.externalDependency != "None") {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = posColors.warning.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "External dependency: ${entry.externalDependency}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.warning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (entry.testEvidence != "Manual/UI inspection") {
                Text(
                    text = "Verified test: ${entry.testEvidence}",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.success
                )
            }
        }
    }
}
