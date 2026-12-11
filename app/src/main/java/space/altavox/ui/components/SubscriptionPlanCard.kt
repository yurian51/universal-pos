package space.altavox.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import space.altavox.domain.model.Business
import space.altavox.domain.model.SubscriptionPlanCatalog
import space.altavox.domain.model.SubscriptionTierCode
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun SubscriptionTierPill(
    tierCode: SubscriptionTierCode,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val (bg, fg) = when (tierCode) {
        SubscriptionTierCode.ENTERPRISE ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        SubscriptionTierCode.STANDARD ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        SubscriptionTierCode.FREE ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(8.dp),
            color = bg,
            border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
            modifier = modifier
        ) {
            TierPillContent(tierCode = tierCode, fg = fg)
        }
    } else {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = bg,
            border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
            modifier = modifier
        ) {
            TierPillContent(tierCode = tierCode, fg = fg)
        }
    }
}

@Composable
private fun TierPillContent(tierCode: SubscriptionTierCode, fg: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.WorkspacePremium,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = tierCode.code,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = JetBrainsMonoFamily,
            color = fg
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubscriptionPlanComparisonCard(
    business: Business?,
    isSw: Boolean,
    onOpenModuleRoute: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    val activeTier = SubscriptionPlanCatalog.tierOf(business)
    var inspectedTier by remember(activeTier) { mutableStateOf(activeTier) }
    val inspectedSpec = remember(inspectedTier) { SubscriptionPlanCatalog.specFor(inspectedTier) }
    val entitlements = remember(business) { SubscriptionPlanCatalog.entitlementsOf(business) }

    Card(
        modifier = modifier.fillMaxWidth().testTag("settings_subscription_tier_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isSw) "Mpango wa Usajili & Moduli" else "Subscription Plan & Modules",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isSw) {
                            "Viwango vyote vya jukwaa na moduli za biashara yako."
                        } else {
                            "Compare platform tiers and inspect your active workspace modules."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SubscriptionTierPill(
                        tierCode = activeTier,
                        modifier = Modifier.testTag("settings_active_tier_badge")
                    )
                    if (business?.isSuspended == true) {
                        PosStatusBadge(
                            label = if (isSw) "IMESITISHWA" else "SUSPENDED",
                            foreground = posColors.danger,
                            container = posColors.dangerContainer
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubscriptionTierCatalogChips(
                    activeTier = activeTier,
                    inspectedTier = inspectedTier,
                    isSw = isSw,
                    onSelectTier = { inspectedTier = it }
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (inspectedTier == activeTier) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                },
                border = BorderStroke(
                    1.dp,
                    if (inspectedTier == activeTier) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    } else {
                        posColors.border
                    }
                ),
                modifier = Modifier.fillMaxWidth().testTag("subscription_tier_detail_${inspectedTier.code}")
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = inspectedSpec.title(isSw),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        PosStatusBadge(
                            label = if (inspectedTier == activeTier) {
                                if (isSw) "MPANGO WAKO" else "CURRENT PLAN"
                            } else {
                                inspectedTier.code
                            },
                            foreground = if (inspectedTier == activeTier) posColors.success else posColors.accentBlue,
                            container = if (inspectedTier == activeTier) posColors.successContainer else posColors.accentBlueContainer
                        )
                    }
                    Text(
                        text = inspectedSpec.summary(isSw),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    inspectedSpec.highlights(isSw).forEach { line ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = posColors.success,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(line, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (entitlements.isNotEmpty()) {
                HorizontalDivider(color = posColors.border)
                Text(
                    text = if (isSw) "Hali ya Moduli za Biashara" else "Workspace Module Entitlements",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    entitlements.forEach { mod ->
                        val fg = if (mod.enabled) posColors.success else posColors.mutedText
                        val bg = if (mod.enabled) posColors.successContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceVariant
                        Surface(
                            onClick = { onOpenModuleRoute?.invoke(mod.route) },
                            enabled = onOpenModuleRoute != null,
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = BorderStroke(1.dp, if (mod.enabled) posColors.success.copy(alpha = 0.35f) else posColors.border),
                            modifier = Modifier.testTag("module_entitlement_chip_${mod.key}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (mod.enabled) Icons.Filled.Verified else Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${mod.title(isSw)} · ${if (mod.enabled) (if (isSw) "IMEWASHWA" else "ACTIVE") else (if (isSw) "IMEFUNGWA" else "LOCKED")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fg
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = if (isSw) {
                    "Kumbuka: Viwango (FREE / STANDARD / ENTERPRISE) na moduli za Enterprise ERP huwashwa na Msimamizi Mkuu wa jukwaa."
                } else {
                    "Note: Subscription tiers (FREE / STANDARD / ENTERPRISE) and Enterprise ERP modules are provisioned by your Platform Administrator."
                },
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText
            )
        }
    }
}

@Composable
private fun SubscriptionTierCatalogChips(
    activeTier: SubscriptionTierCode,
    inspectedTier: SubscriptionTierCode,
    isSw: Boolean,
    onSelectTier: (SubscriptionTierCode) -> Unit
) {
    SubscriptionTierCode.entries.forEach { tier ->
        val isActive = tier == activeTier
        val label = buildString {
            append(tier.code)
            if (isActive) {
                append(if (isSw) " · Sasa" else " · Active")
            }
        }
        FilterChip(
            selected = inspectedTier == tier,
            onClick = { onSelectTier(tier) },
            label = { Text(label, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium) },
            modifier = Modifier.testTag("subscription_tier_tab_${tier.code}")
        )
    }
}

@Composable
fun LockedEnterpriseModuleScreen(
    moduleTitle: String,
    moduleDescription: String,
    highlights: List<String>,
    currentTier: SubscriptionTierCode,
    isSw: Boolean,
    onViewPlans: () -> Unit,
    onBackToMenu: () -> Unit
) {
    val posColors = LocalPosColors.current
    Box(
        modifier = Modifier.fillMaxSize().padding(18.dp).testTag("locked_enterprise_module_screen"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = if (isSw) "Moduli imefungwa" else "Module locked",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    SubscriptionTierPill(tierCode = currentTier)
                }
                Text(moduleTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(moduleDescription, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isSw) "Unachopata ukifunguliwa:" else "Included when activated:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        highlights.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = posColors.accentBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(item, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Text(
                    text = if (isSw) {
                        "Moduli hii iko kwenye mpango wa ENTERPRISE na inawashwa na Msimamizi Mkuu kwa biashara yako."
                    } else {
                        "This Enterprise ERP module is currently locked on your ${currentTier.code} workspace. Contact your Platform Administrator to activate it."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onBackToMenu,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("locked_module_back_button")
                    ) {
                        Text(if (isSw) "Rudi Menyu" else "Back to Menu")
                    }
                    Button(
                        onClick = onViewPlans,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("locked_module_view_plans_button")
                    ) {
                        Icon(Icons.Filled.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSw) "Angalia Mipango" else "View Plans")
                    }
                }
            }
        }
    }
}
