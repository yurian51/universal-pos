package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.ui.PosUiState
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.theme.LocalPosColors

private data class MenuModuleEntry(
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: ImageVector,
    val section: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MenuHubScreen(
    state: PosUiState,
    unreadNotifications: Int,
    onNavigateRoute: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenWhatsNew: () -> Unit
) {
    val posColors = LocalPosColors.current
    val biz = state.activeBusiness
    val completionPct = biz?.profileCompletionPercent() ?: 20
    var query by remember { mutableStateOf("") }

    val modules = remember(unreadNotifications, completionPct, state.language) {
        listOf(
            MenuModuleEntry("POS Billing Terminal", "Fast cart, discounts, split pay", "POS", Icons.Filled.PointOfSale, "Sales & Billing"),
            MenuModuleEntry("Scan & Sell Checkout", "Camera & USB barcode checkout", "SCAN_CHECKOUT", Icons.Filled.QrCodeScanner, "Sales & Billing"),
            MenuModuleEntry("Print & Service Orders", "Stationery, printing, binding & jobs", "SERVICE_ORDERS", Icons.Filled.Print, "Sales & Billing"),
            MenuModuleEntry("Bills, Quotes & Orders", "Sale orders, pro-forma, challans", "DOCUMENTS", Icons.AutoMirrored.Filled.ReceiptLong, "Sales & Billing"),
            MenuModuleEntry("Online Storefront", "Digital catalog & online orders", "ONLINE_STORE", Icons.Filled.Storefront, "Sales & Billing"),
            MenuModuleEntry("Invoice Themes & Style", "Modern, Classic & Minimal layouts", "INVOICE_TEMPLATES", Icons.Filled.Palette, "Sales & Billing"),

            MenuModuleEntry("Inventory & Items", "Products, services, units & barcodes", "INVENTORY", Icons.Filled.Inventory2, "Inventory & Parties"),
            MenuModuleEntry("BOM & Manufacturing", "Production recipes & restocking", "OPERATIONS_HUB", Icons.Filled.Factory, "Inventory & Parties"),
            MenuModuleEntry("Parties & Transfers", "Customers, suppliers, item rates", "CRM_SUPPLY", Icons.Filled.Groups, "Inventory & Parties"),
            MenuModuleEntry(
                if (state.language == "sw") "QHSE na Usalama" else "QHSE & Field Safety",
                if (state.language == "sw") "Ripoti hatari na fuatilia hatua za usalama" else "Report hazards and track corrective actions",
                "QHSE_CENTER",
                Icons.Filled.Shield,
                if (state.language == "sw") "Uendeshaji & Usalama" else "Operations & Safety"
            ),

            MenuModuleEntry("Cash, Bank & Loans", "Reconciliation, cheques & EMIs", "FINANCE", Icons.Filled.AccountBalance, "Cash, Bank & Reports"),
            MenuModuleEntry("Expense Template & Bulk Log", "CSV/Excel fill-in, bulk upload & export", "EXPENSE_TEMPLATES", Icons.Filled.TableChart, "Cash, Bank & Reports"),
            MenuModuleEntry("All Financial Reports", "20+ PDF & Excel analytics reports", "REPORTS", Icons.Filled.Assessment, "Cash, Bank & Reports"),
            MenuModuleEntry("n8n Workflow Automation", "Webhooks & scheduled jobs", "AUTOMATION", Icons.Filled.Hub, "Cash, Bank & Reports"),

            MenuModuleEntry("Business Profile", "Logo, TIN, signature ($completionPct% ready)", "BUSINESS_PROFILE", Icons.Filled.Business, "Workspace & Settings"),
            MenuModuleEntry("Sync & Desktop App", "Workspace Sync ID & PC companion", "DESKTOP_APP", Icons.Filled.DesktopWindows, "Workspace & Settings"),
            MenuModuleEntry("Users, Roles & Taxes", "4 Core Presets, 14 Roles, Tax Groups", "SETTINGS", Icons.Filled.Settings, "Workspace & Settings"),
            MenuModuleEntry("QR & Warranty Hub", "Verified receipts & serial lookup", "IDENTITY_HUB", Icons.Filled.QrCode2, "Workspace & Settings"),
            MenuModuleEntry("Profit & Risk Guard", "Discount caps & margin anomalies", "PROFIT_PROTECTION", Icons.Filled.Shield, "Intelligence & Team"),
            MenuModuleEntry("BI & CSV AI Analyst", "Forecasting, CSV chat, charts & reports", "INTELLIGENCE", Icons.Filled.AutoAwesome, "Intelligence & Team"),
            MenuModuleEntry("Digital Twin Lab", "What-if pricing & stock simulation", "DIGITAL_TWIN", Icons.Filled.Science, "Intelligence & Team"),
            MenuModuleEntry("Team Command Chat", "Branch staff collaboration", "COMMAND_CENTER", Icons.Filled.Forum, "Intelligence & Team"),
            MenuModuleEntry("Health & Extensions", "Store health & utility plugins", "HEALTH_MARKET", Icons.Filled.Favorite, "Intelligence & Team"),
            MenuModuleEntry("Notifications Center", "$unreadNotifications unread alert(s)", "__NOTIFICATIONS__", Icons.Filled.Notifications, "Support & Updates"),
            MenuModuleEntry("What's New", "Release highlights & capabilities", "__WHATS_NEW__", Icons.Filled.NewReleases, "Support & Updates"),
            MenuModuleEntry("About Universal POS", "Build, license & printer info", "ABOUT", Icons.Filled.Info, "Support & Updates")
        )
    }

    val filtered = remember(modules, query) {
        val q = query.trim()
        if (q.isBlank()) modules else modules.filter {
            it.title.contains(q, true) || it.subtitle.contains(q, true) || it.section.contains(q, true)
        }
    }
    val sections = remember(filtered) { filtered.groupBy { it.section } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("menu_hub_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("menu_business_profile_banner"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BusinessLogoBadge(
                            logoBase64 = biz?.logoBase64.orEmpty(),
                            businessName = biz?.name ?: "Universal POS",
                            logoUrl = biz?.logoUrl.orEmpty(),
                            sizeDp = 44.dp,
                            cornerRadius = 10.dp
                        )
                        Column(Modifier.weight(1f)) {
                            Text(biz?.name ?: "Universal POS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${biz?.businessType ?: "Retail"} · Sync ID: ${biz?.syncShareCode?.ifBlank { "Tap Desktop App" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        OutlinedButton(
                            onClick = { onNavigateRoute("BUSINESS_PROFILE") },
                            modifier = Modifier.testTag("menu_edit_profile_button")
                        ) { Text("Profile") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Profile Completion", style = MaterialTheme.typography.labelSmall)
                        Text("$completionPct%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { (completionPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search all 20+ modules, reports & tools") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("menu_hub_search_input"),
                shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = posColors.accentBlue,
                    unfocusedBorderColor = posColors.border
                )
            )
        }

        sections.forEach { (sectionTitle, items) ->
            item(key = sectionTitle) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(sectionTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = posColors.accentBlue)
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val cols = if (maxWidth >= 680.dp) 2 else 1
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            maxItemsInEachRow = cols
                        ) {
                            items.forEach { entry ->
                                Card(
                                    onClick = {
                                        when (entry.route) {
                                            "__NOTIFICATIONS__" -> onOpenNotifications()
                                            "__WHATS_NEW__" -> onOpenWhatsNew()
                                            else -> onNavigateRoute(entry.route)
                                        }
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, posColors.border),
                                    modifier = Modifier.weight(1f).testTag("menu_tile_${entry.route}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(entry.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(21.dp))
                                            }
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(entry.subtitle, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
