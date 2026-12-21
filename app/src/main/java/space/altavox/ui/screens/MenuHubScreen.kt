package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.model.IndustryCapability
import space.altavox.domain.model.IndustryCapabilityResolver
import space.altavox.domain.model.PosRole
import space.altavox.ui.PosUiState
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.components.ClearSearchIconButton
import space.altavox.ui.theme.LocalPosColors

private data class MenuModuleEntry(
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: ImageVector,
    val section: String,
    val specializedCapability: IndustryCapability? = null,
    val searchKeywords: String = ""
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MenuHubScreen(
    state: PosUiState,
    unreadNotifications: Int,
    onNavigateRoute: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    recentRoutes: List<String> = emptyList()
) {
    val posColors = LocalPosColors.current
    val haptic = LocalHapticFeedback.current
    val isSw = state.language == "sw"
    val biz = state.activeBusiness
    val completionPct = biz?.profileCompletionPercent() ?: 20
    var query by remember { mutableStateOf("") }

    val resolvedCapabilities = remember(
        biz?.id,
        biz?.businessType,
        biz?.industryProfiles,
        biz?.enableRestaurantModule,
        biz?.enablePharmacyModule
    ) {
        IndustryCapabilityResolver.resolveForBusiness(biz)
    }

    val modules = remember(
        unreadNotifications,
        completionPct,
        state.language,
        state.isPlatformAdmin,
        state.businesses.size,
        biz?.id
    ) {
        val sw = state.language == "sw"
        buildList {
            if (state.isPlatformAdmin) {
                add(
                    MenuModuleEntry(
                        title = if (sw) "Utawala Mkuu (Super Admin)" else "Super Admin Control Center",
                        subtitle = if (sw) {
                            "Biashara ${state.businesses.size} za jukwaa, takwimu & matangazo"
                        } else {
                            "${state.businesses.size} platform tenants, telemetry & global broadcasts"
                        },
                        route = "PLATFORM_ADMIN",
                        icon = Icons.Filled.AdminPanelSettings,
                        section = "Platform Super Admin",
                        searchKeywords = "super admin platform tenants"
                    )
                )
            }
            add(MenuModuleEntry(
                if (sw) "Kaunta ya Mauzo (POS)" else "POS Billing Terminal",
                if (sw) "Kikapu cha haraka, punguzo & malipo mseto" else "Fast cart, discounts, split pay",
                "POS", Icons.Filled.PointOfSale, "Sales & Billing",
                searchKeywords = "POS Billing Terminal cart checkout"
            ))
            add(MenuModuleEntry(
                if (sw) "Skana & Uza (Barkodi)" else "Scan & Sell Checkout",
                if (sw) "Malipo ya haraka kwa kamera & USB skana" else "Camera & USB barcode checkout",
                "SCAN_CHECKOUT", Icons.Filled.QrCodeScanner, "Sales & Billing",
                IndustryCapability.BARCODE_CHECKOUT,
                searchKeywords = "Scan Sell Checkout barcode qr camera"
            ))
            add(MenuModuleEntry(
                if (sw) "Oda za Uchapishaji & Huduma" else "Print & Service Orders",
                if (sw) "Steshenari, uchapishaji, kufunga & kazi" else "Stationery, printing, binding & jobs",
                "SERVICE_ORDERS", Icons.Filled.Print, "Sales & Billing",
                IndustryCapability.SERVICE_ORDERS,
                searchKeywords = "Print Service Orders stationery binding"
            ))
            add(
                MenuModuleEntry(
                    title = if (sw) "Kituo cha Stationary & Print Studio" else "Stationery & Print Studio",
                    subtitle = if (sw) "Kadiria faida, vijitabu, namba za NCR, vifurushi & huduma kipekee" else "Smart quoter, booklet spine, NCR serials, school kits & signature services",
                    route = "STATIONERY_STUDIO",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    section = "Sales & Billing",
                    specializedCapability = IndustryCapability.PRINT_COPY_JOBS,
                    searchKeywords = "Stationery Print Studio quoter NCR booklet"
                )
            )
            add(MenuModuleEntry(
                if (sw) "Usimamizi wa Karatasi & Rimu" else "Paper & Ream Management",
                if (sw) "Rimu, fotokopi, uchapishaji & matumizi ofisini" else "Ream lots, photocopy, print & office usage",
                "PAPER_MANAGEMENT", Icons.Filled.Description, "Inventory & Parties",
                IndustryCapability.PAPER_REAM_TRACKING,
                searchKeywords = "Paper Ream Management photocopy sheets"
            ))
            add(MenuModuleEntry(
                if (sw) "Ankara, Nukuu & Oda" else "Bills, Quotes & Orders",
                if (sw) "Oda za mauzo, pro-forma, delivery challan" else "Sale orders, pro-forma, challans",
                "DOCUMENTS", Icons.AutoMirrored.Filled.ReceiptLong, "Sales & Billing",
                searchKeywords = "Bills Quotes Orders Invoice proforma challan credit note"
            ))
            add(MenuModuleEntry(
                if (sw) "Duka la Mtandaoni" else "Online Storefront",
                if (sw) "Katalogi ya kidijitali & oda za mtandaoni" else "Digital catalog & online orders",
                "ONLINE_STORE", Icons.Filled.Storefront, "Sales & Billing",
                IndustryCapability.ONLINE_CATALOG,
                searchKeywords = "Online Storefront catalog whatsapp orders"
            ))
            add(MenuModuleEntry(
                if (sw) "Muundo & Templeti za Ankara" else "Invoice Themes & Style",
                if (sw) "Mpangilio wa kisasa, kawaida & safi" else "Modern, Classic & Minimal layouts",
                "INVOICE_TEMPLATES", Icons.Filled.Palette, "Sales & Billing",
                searchKeywords = "Invoice Themes Style templates print"
            ))

            add(MenuModuleEntry(
                if (sw) "Stoo & Bidhaa" else "Inventory & Items",
                if (sw) "Bidhaa, huduma, vipimo & barkodi" else "Products, services, units & barcodes",
                "INVENTORY", Icons.Filled.Inventory2, "Inventory & Parties",
                searchKeywords = "Inventory Items products stock barcode"
            ))
            add(MenuModuleEntry(
                if (sw) "Uzalishaji (BOM) & Ubora (QC)" else "BOM, Manufacturing & QC",
                if (sw) "Uzalishaji, mapishi & ukaguzi wa ubora" else "Production WIP, recipes & quality checks",
                "OPERATIONS_HUB", Icons.Filled.Factory, "Inventory & Parties",
                IndustryCapability.BOM_PRODUCTION,
                searchKeywords = "BOM Manufacturing QC operations production"
            ))
            add(MenuModuleEntry(
                if (sw) "Wateja, Wauzaji & Uhamisho" else "Parties & Transfers",
                if (sw) "Wateja, wasambazaji & bei maalum" else "Customers, suppliers, item rates",
                "CRM_SUPPLY", Icons.Filled.Groups, "Inventory & Parties",
                searchKeywords = "Parties Transfers customers suppliers debt CRM"
            ))
            add(MenuModuleEntry(
                title = if (sw) "Wafanyakazi & Mishahara (TRA)" else "HR & Tanzania Payroll",
                subtitle = if (sw) "PAYE, NSSF, SDL, WCF, mahudhurio & likizo" else "PAYE brackets, NSSF, SDL, WCF, attendance & leave",
                route = "HR_PAYROLL",
                icon = Icons.Filled.Badge,
                section = "Enterprise ERP",
                searchKeywords = "HR Tanzania Payroll PAYE NSSF SDL WCF ERP"
            ))
            add(MenuModuleEntry(
                title = if (sw) "Mali za Kudumu (Assets)" else "Fixed Assets & Depreciation",
                subtitle = if (sw) "NBV, uchakavu kwenda GL & matengenezo" else "Asset register, monthly depreciation & GL journal",
                route = "FIXED_ASSETS",
                icon = Icons.Filled.BusinessCenter,
                section = "Enterprise ERP",
                searchKeywords = "Fixed Assets Depreciation NBV ERP"
            ))
            add(MenuModuleEntry(
                title = if (sw) "Magari & Miradi (ERP)" else "Fleet & Projects ERP",
                subtitle = if (sw) "Safari, mafuta, huduma & bajeti ya miradi" else "Delivery fleet fuel/odometer & project task budgets",
                route = "FLEET_PROJECTS",
                icon = Icons.Filled.LocalShipping,
                section = "Enterprise ERP",
                searchKeywords = "Fleet Projects fuel odometer ERP"
            ))
            add(MenuModuleEntry(
                if (sw) "QHSE na Usalama" else "QHSE & Field Safety",
                if (sw) "Ripoti hatari na fuatilia hatua za usalama" else "Report hazards and track corrective actions",
                "QHSE_CENTER",
                Icons.Filled.Shield,
                "Operations & Safety",
                searchKeywords = "QHSE safety hazard audit"
            ))

            add(MenuModuleEntry(
                if (sw) "Fedha, Benki & Mikopo" else "Cash, Bank & Loans",
                if (sw) "Uhakiki wa salio, hundi & marejesho" else "Reconciliation, cheques & EMIs",
                "FINANCE", Icons.Filled.AccountBalance, "Cash, Bank & Reports",
                searchKeywords = "Cash Bank Loans finance expenses EMI"
            ))
            add(MenuModuleEntry(
                if (sw) "M-Pesa Biashara, QR & Kibubu" else "Lipa Namba, Vault & M-Pesa Hub",
                if (sw) "Lipa QR, hakiki SMS, kibubu cha kodi & Wakala float" else "Lipa Namba QR, SMS verify, PesaLock vaults & float contra",
                "MPESA_HUB",
                Icons.Filled.QrCode2,
                "Cash, Bank & Reports",
                searchKeywords = "M-Pesa Lipa Namba QR Vault float SMS"
            ))
            add(MenuModuleEntry(
                if (sw) "Hazina, Runway 30d & Kodi" else "Treasury Runway & Tax Audit",
                if (sw) "Utabiri wa fedha, mtaji stoo, madeni & Double-Entry" else "30d cashflow forecast, dead stock, VAT & Tally proof",
                "TREASURY",
                Icons.Filled.Payments,
                "Cash, Bank & Reports",
                searchKeywords = "Treasury Runway Tax Audit VAT cashflow"
            ))
            add(MenuModuleEntry(
                if (sw) "Templeti & Matumizi Mengi" else "Expense Template & Bulk Log",
                if (sw) "Pakia CSV/Excel, jaza & hamisha matumizi" else "CSV/Excel fill-in, bulk upload & export",
                "EXPENSE_TEMPLATES", Icons.Filled.TableChart, "Cash, Bank & Reports",
                searchKeywords = "Expense Template Bulk CSV Excel"
            ))
            add(MenuModuleEntry(
                if (sw) "Ripoti Zote za Fedha" else "All Financial Reports",
                if (sw) "Ripoti 20+ za PDF & Excel za uchambuzi" else "20+ PDF & Excel analytics reports",
                "REPORTS", Icons.Filled.Assessment, "Cash, Bank & Reports",
                searchKeywords = "Financial Reports PDF Excel analytics P&L"
            ))
            add(MenuModuleEntry(
                if (sw) "Otomatiki ya n8n" else "n8n Workflow Automation",
                if (sw) "Webhooks & kazi zilizopangwa" else "Webhooks & scheduled jobs",
                "AUTOMATION", Icons.Filled.Hub, "Cash, Bank & Reports",
                searchKeywords = "n8n Workflow Automation webhooks"
            ))

            add(MenuModuleEntry(
                if (sw) "Wasifu wa Biashara" else "Business Profile",
                if (sw) "Nembo, TIN, sahihi ($completionPct% tayari)" else "Logo, TIN, signature ($completionPct% ready)",
                "BUSINESS_PROFILE", Icons.Filled.Business, "Workspace & Settings",
                searchKeywords = "Business Profile logo TIN signature"
            ))
            add(MenuModuleEntry(
                if (sw) "Sync & App ya Kompyuta" else "Sync & Desktop App",
                if (sw) "Namba ya Sync & programu ya PC" else "Workspace Sync ID & PC companion",
                "DESKTOP_APP", Icons.Filled.DesktopWindows, "Workspace & Settings",
                searchKeywords = "Sync Desktop App PC companion"
            ))
            add(MenuModuleEntry(
                if (sw) "Watumiaji, Ruhusa & Kodi" else "Users, Roles & Taxes",
                if (sw) "Mipangilio 4, Majukumu ${PosRole.entries.size}, Kodi" else "4 Core Presets, ${PosRole.entries.size} Roles, Tax Groups",
                "SETTINGS", Icons.Filled.Settings, "Workspace & Settings",
                searchKeywords = "Users Roles Taxes Settings permissions"
            ))
            add(MenuModuleEntry(
                if (sw) "Kituo cha QR & Dhamana" else "QR & Warranty Hub",
                if (sw) "Risiti zilizothibitishwa & namba za seri" else "Verified receipts & serial lookup",
                "IDENTITY_HUB", Icons.Filled.QrCode2, "Workspace & Settings",
                searchKeywords = "QR Warranty Hub verified receipts serial"
            ))
            add(MenuModuleEntry(
                if (sw) "Universal Trust (KYC & KYB)" else "Universal Trust (KYC & KYB)",
                if (sw) "Uhakiki wa utambulisho, biashara, UBO, hatari & ukaguzi" else "KYC, KYB, UBO, encrypted vault, risk scoring & audit",
                "UNIVERSAL_TRUST", Icons.Filled.VerifiedUser, "Workspace & Settings",
                searchKeywords = "Universal Trust KYC KYB NIDA BRELA TRA TIN UBO verification compliance"
            ))
            add(MenuModuleEntry(
                if (sw) "Kituo cha Vitendo (Omnia)" else "Action Center (Omnia)",
                if (sw) "Foleni, idhini, urejeshaji, uhamisho, ukaguzi & sera" else "Activity queue, approvals, recovery, transfers, audit & policies",
                "OMNIA_ACTION_CENTER", Icons.Filled.Tune, "Workspace & Settings",
                searchKeywords = "Omnia Action Center approvals audit recovery recycle bin undo history policies"
            ))
            add(MenuModuleEntry(
                if (sw) "Ulinzi wa Faida & Hatari" else "Profit & Risk Guard",
                if (sw) "Vikomo vya punguzo & makosa ya faida" else "Discount caps & margin anomalies",
                "PROFIT_PROTECTION", Icons.Filled.Shield, "Intelligence & Team",
                searchKeywords = "Profit Risk Guard discount margin"
            ))
            add(MenuModuleEntry(
                if (sw) "Studio ya Mdundo wa Biashara" else "Pulse Studio & Heatmap",
                if (sw) "Malengo ya mauzo, ramani ya saa 7×4 & faida" else "Goal arcs, 7×4 sales rhythm & SKU margins",
                "PULSE_STUDIO",
                Icons.Filled.Flag,
                "Intelligence & Team",
                searchKeywords = "Pulse Studio Heatmap goals margin"
            ))
            add(MenuModuleEntry(
                if (sw) "Mchambuzi wa BI & CSV AI" else "BI & CSV AI Analyst",
                if (sw) "Utabiri, mazungumzo ya CSV & chati" else "Forecasting, CSV chat, charts & reports",
                "INTELLIGENCE", Icons.Filled.AutoAwesome, "Intelligence & Team",
                searchKeywords = "BI CSV AI Analyst forecasting charts"
            ))
            add(MenuModuleEntry(
                if (sw) "Maabara ya Digital Twin" else "Digital Twin Lab",
                if (sw) "Jaribu mabadiliko ya bei & stoo" else "What-if pricing & stock simulation",
                "DIGITAL_TWIN", Icons.Filled.Science, "Intelligence & Team",
                searchKeywords = "Digital Twin Lab simulation what-if"
            ))
            add(MenuModuleEntry(
                if (sw) "Mazungumzo ya Timu" else "Team Command Chat",
                if (sw) "Ushirikiano wa wafanyakazi wa matawi" else "Branch staff collaboration",
                "COMMAND_CENTER", Icons.Filled.Forum, "Intelligence & Team",
                searchKeywords = "Team Command Chat branch collaboration"
            ))
            add(MenuModuleEntry(
                if (sw) "Kituo cha SMS (UPESI)" else "UPESI SMS Center",
                if (sw) "Tuma SMS, kampeni kwa wengi, templeti & salio" else "Receipts, debt reminders, bulk SMS, templates & Cloud gateway",
                "SMS_CENTER", Icons.Filled.Sms, "Intelligence & Team",
                searchKeywords = "SMS UPESI bulk reminder receipts templates credits"
            ))
            add(MenuModuleEntry(
                if (sw) "Operesheni za V3 (Loyalty & Fedha)" else "Enterprise Ops Hub (v3)",
                if (sw) "Loyalty 2.0, Usajili, Kesi za Hatari & Hesabu za TZS" else "Loyalty 2.0, Subscriptions, Risk Cases & TZS Cash Counts",
                "ENTERPRISE_OPS", Icons.Filled.Shield, "Intelligence & Team",
                searchKeywords = "Loyalty coupons gift card subscriptions recurring risk fraud cash denomination count"
            ))
            add(MenuModuleEntry(
                if (sw) "Kituo cha Udhibiti V4" else "Control Center V4",
                if (sw) "Sheria za Biashara, Funga Kipindi, Hitilafu & Idhini" else "Rules Engine, Period Close, Recon, Exceptions & Approvals",
                "ENTERPRISE_CONTROL_V4", Icons.Filled.Shield, "Intelligence & Team",
                searchKeywords = "Rules Engine dry run period lock close reconciliation exceptions approvals four eyes feature intelligence"
            ))
            add(MenuModuleEntry(
                if (sw) "Studio ya V4 & BI Copilot" else "V4 Studio & BI Copilot",
                if (sw) "Bulk Ops, CSV Import, Copilot AI, Plugins & Utiifu" else "Bulk Ops, CSV Import, Command Shortcuts, AI Copilot, Plugins & Compliance",
                "ENTERPRISE_V4_STUDIO", Icons.Filled.AutoAwesome, "Intelligence & Team",
                searchKeywords = "bulk operations csv import migration command palette bi copilot gemini plugins sdk compliance tra pdpa"
            ))
            add(MenuModuleEntry(
                if (sw) "Afya ya Duka & Viongezi" else "Health & Extensions",
                if (sw) "Hali ya duka & programu-jalizi" else "Store health & utility plugins",
                "HEALTH_MARKET", Icons.Filled.Favorite, "Intelligence & Team",
                searchKeywords = "Health Extensions marketplace plugins"
            ))
            add(MenuModuleEntry(
                if (sw) "Kituo cha Arifa" else "Notifications Center",
                if (sw) "Arifa $unreadNotifications ambazo hazijasomwa" else "$unreadNotifications unread alert(s)",
                "__NOTIFICATIONS__", Icons.Filled.Notifications, "Support & Updates",
                searchKeywords = "Notifications Center alerts"
            ))
            add(MenuModuleEntry(
                if (sw) "Kuhusu Universal POS" else "About Universal POS",
                if (sw) "Toleo, leseni & taarifa za printa" else "Build, license & printer info",
                "ABOUT", Icons.Filled.Info, "Support & Updates",
                searchKeywords = "About Universal POS version license printer"
            ))
        }
    }

    val filtered = remember(modules, query, isSw) {
        val q = query.trim()
        if (q.isBlank()) modules else modules.filter {
            it.title.contains(q, true) ||
                it.subtitle.contains(q, true) ||
                it.section.contains(q, true) ||
                it.searchKeywords.contains(q, true)
        }
    }
    val sections = remember(filtered) { filtered.groupBy { it.section } }

    fun localizedSectionTitle(raw: String): String {
        if (!isSw) return raw
        return when (raw) {
            "Platform Super Admin" -> "Utawala Mkuu wa Jukwaa"
            "Sales & Billing" -> "Mauzo na Ankara"
            "Inventory & Parties" -> "Stoo na Wahusika"
            "Enterprise ERP" -> "ERP ya Biashara"
            "Operations & Safety" -> "Uendeshaji na Usalama"
            "Cash, Bank & Reports" -> "Fedha, Benki na Ripoti"
            "Workspace & Settings" -> "Biashara na Mipangilio"
            "Intelligence & Team" -> "Uchambuzi na Timu"
            "Support & Updates" -> "Msaada na Taarifa"
            else -> raw
        }
    }
    val recentEntries = remember(modules, recentRoutes) {
        val byRoute = modules.associateBy { it.route.uppercase() }
        recentRoutes.mapNotNull { byRoute[it.uppercase()] }.distinctBy { it.route }.take(6)
    }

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
                                "${biz?.businessType ?: "Retail"} · Sync ID: ${biz?.syncShareCode?.ifBlank { if (isSw) "Gusa App ya Kompyuta" else "Tap Desktop App" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        OutlinedButton(
                            onClick = { onNavigateRoute("BUSINESS_PROFILE") },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("menu_edit_profile_button")
                        ) { Text(if (isSw) "Wasifu" else "Profile") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isSw) "Ukamilifu wa Wasifu" else "Profile Completion", style = MaterialTheme.typography.labelSmall)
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
                trailingIcon = {
                    ClearSearchIconButton(
                        query = query,
                        isSw = isSw,
                        onClear = { query = "" },
                        tag = "menu_hub_search_clear_button"
                    )
                },
                placeholder = {
                    Text(
                        if (isSw) "Tafuta moduli 20+, ripoti na zana zote"
                        else "Search all 20+ modules, reports & tools"
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("menu_hub_search_input"),
                shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = posColors.accentBlue,
                    unfocusedBorderColor = posColors.border
                )
            )
        }

        if (query.isBlank() && recentEntries.isNotEmpty()) {
            item(key = "menu_recent_shortcuts") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isSw) "Zilizotumika Hivi Karibuni" else "Recently Used",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = posColors.accentBlue
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        recentEntries.forEach { entry ->
                            AssistChip(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNavigateRoute(entry.route)
                                },
                                leadingIcon = {
                                    Icon(entry.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("menu_recent_${entry.route}")
                            )
                        }
                    }
                }
            }
        }

        if (sections.isEmpty() && query.isNotBlank()) {
            item(key = "menu_search_empty") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth().testTag("menu_hub_empty_state")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = posColors.mutedText,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            if (isSw) "Hakuna moduli inayolingana" else "No matching modules",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (isSw) "Jaribu neno jingine au safisha utafutaji kuona moduli zote."
                            else "Try a different keyword or clear search to view all modules.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                        OutlinedButton(
                            onClick = { query = "" },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("menu_hub_clear_empty_button")
                        ) {
                            Text(if (isSw) "Safisha utafutaji" else "Clear search")
                        }
                    }
                }
            }
        }

        sections.forEach { (sectionTitle, items) ->
            item(key = sectionTitle) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(localizedSectionTitle(sectionTitle), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = posColors.accentBlue)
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
                                                Icon(
                                                    entry.icon,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(entry.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                                if (entry.specializedCapability != null && entry.specializedCapability in resolvedCapabilities) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = posColors.accentBlueContainer
                                                    ) {
                                                        Text(
                                                            text = if (isSw) "Mahususi" else "Profile",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = posColors.accentBlue,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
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
