package space.altavox.ui.screens

import android.Manifest
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import space.altavox.domain.omnia.OmniaIds
import space.altavox.ui.omnia.UniversalActionMenuButton
import space.altavox.ui.omnia.toOmniaRef
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageSaveOutcome
import space.altavox.domain.catalog.CatalogImageStoragePath
import space.altavox.domain.catalog.CatalogImageSyncStatus
import space.altavox.domain.catalog.ProductImageState
import space.altavox.domain.catalog.StagedCatalogImage
import space.altavox.ui.components.CatalogImageUtils
import space.altavox.ui.components.CatalogItemThumbnail
import space.altavox.ui.components.rememberCatalogThumbSizePx
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.nativebridge.services.InventoryAlertEvaluator
import space.altavox.nativebridge.services.InventoryMonitorScheduler
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import java.io.File
import java.time.LocalDate
import space.altavox.domain.engines.BusinessDnaEngine
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.domain.finance.CatalogAndPartySortHelper
import space.altavox.domain.finance.CostEntryMode
import space.altavox.domain.finance.InventorySortOption
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PurchaseCostCalculator
import space.altavox.domain.inventory.InventoryExpiryEvaluator
import space.altavox.domain.inventory.InventoryExpiryStatus
import space.altavox.domain.inventory.ProductImportValidationEngine
import space.altavox.domain.inventory.ProductImportValidationResult
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessCategoryCatalog
import space.altavox.domain.model.BusinessServiceCatalog
import space.altavox.domain.model.IndustryProfile
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.StockCountLineInput
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferStatus
import space.altavox.domain.model.Warehouse
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.export.ExcelWorkbookEngine
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.export.UniversalReportExportHelper
import space.altavox.ui.hardware.BarcodeScannerDialog
import space.altavox.ui.hardware.rememberCameraPermissionForScanner
import space.altavox.ui.components.ClearSearchIconButton
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.screens.engines.QrMatrixCanvas
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null,
    initialStockHealthFilter: String? = null,
    onConsumeInitialStockHealthFilter: () -> Unit = {},
    onOpenPurchaseOrders: () -> Unit = {}
) {
    val context = LocalContext.current
    val suiteState by viewModel.suite.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val monitorScheduler = remember(context) { InventoryMonitorScheduler(context.applicationContext) }
    var alertsEnabled by remember(prefs.lowStockNotificationsEnabled) {
        mutableStateOf(prefs.lowStockNotificationsEnabled)
    }
    var customThresholdInput by remember(prefs.lowStockThresholdOverride) {
        mutableStateOf(if (prefs.lowStockThresholdOverride > 0L) prefs.lowStockThresholdOverride.toString() else "")
    }
    var notifPermissionGranted by remember(context) {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var showMonitorConfig by remember { mutableStateOf(false) }
    var inventoryToolsExpanded by remember { mutableStateOf(false) }
    val requestNotifPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifPermissionGranted = granted
        val biz = state.activeBusiness
        val parsedOverride = customThresholdInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        if (granted) {
            if (biz != null && alertsEnabled) {
                monitorScheduler.schedulePeriodicMonitor(
                    businessId = biz.id,
                    businessName = biz.name,
                    thresholdOverride = parsedOverride,
                    language = state.language
                )
            }
            viewModel.notify(
                if (state.language == "sw") "Arifa za kiotomatiki za stoo zimewashwa."
                else "Automatic low-stock notifications enabled."
            )
        } else {
            viewModel.notify(
                if (state.language == "sw") "Ruhusu Arifa kwenye Mipangilio ya Android ili kupata tahadhari za stoo."
                else "Allow Notifications in Android Settings for background low-stock alerts."
            )
        }
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember(state.activeBusiness?.id, state.activeBranch?.id) { mutableStateOf("") }
    var selectedCategory by remember(state.activeBusiness?.id, state.activeBranch?.id) { mutableStateOf("ALL") }
    var selectedUnit by remember(state.activeBusiness?.id) { mutableStateOf("ALL") }
    var selectedProductStatus by remember(state.activeBusiness?.id, state.activeBranch?.id) { mutableStateOf("ACTIVE") }
    var stockHealthFilter by remember(state.activeBusiness?.id, state.activeBranch?.id) { mutableStateOf("ALL") }
    LaunchedEffect(initialStockHealthFilter) {
        val target = initialStockHealthFilter?.uppercase()
        if (target in setOf("LOW", "OUT", "ALL")) {
            selectedTab = 0
            selectedProductStatus = "ACTIVE"
            stockHealthFilter = target!!
            onConsumeInitialStockHealthFilter()
        }
    }
    var expiryFilter by remember(state.activeBusiness?.id, state.activeBranch?.id) { mutableStateOf("ALL") }
    val expandedProductIds = remember(state.activeBusiness?.id) { mutableStateMapOf<String, Boolean>() }
    var movementSearch by remember(state.activeBusiness?.id) { mutableStateOf("") }
    var movementTypeFilter by remember(state.activeBusiness?.id) { mutableStateOf("ALL") }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var prefillDraft by remember { mutableStateOf<Product?>(null) }
    var showAddProduct by remember { mutableStateOf(false) }
    var addingItemType by remember { mutableStateOf("PRODUCT") }
    var adjustTarget by remember { mutableStateOf<Product?>(null) }
    var transferTarget by remember { mutableStateOf<Product?>(null) }
    var qrPreviewProduct by remember { mutableStateOf<Product?>(null) }
    var actionCenterProduct by remember { mutableStateOf<Product?>(null) }
    var showSearchScanner by remember { mutableStateOf(false) }
    var showScanAndLoadScanner by remember { mutableStateOf(false) }
    var showStockCountDialog by remember { mutableStateOf(false) }
    var showWarehouseManagementDialog by remember { mutableStateOf(false) }
    var warehouseTransferTarget by remember { mutableStateOf<Product?>(null) }
    var selectedWarehouseId by remember(state.activeBranch?.id) { mutableStateOf("ALL") }
    var warehouseFilterExpanded by remember { mutableStateOf(false) }
    var categoryFilterExpanded by remember { mutableStateOf(false) }
    var pendingImportProducts by remember(state.activeBusiness?.id) { mutableStateOf<List<Product>>(emptyList()) }
    var importPreview by remember(state.activeBusiness?.id) { mutableStateOf<ProductImportValidationResult?>(null) }
    var showBarcodeBatchDialog by remember { mutableStateOf(false) }
    var showBulkPriceDialog by remember { mutableStateOf(false) }
    var showBulkCategoryDialog by remember { mutableStateOf(false) }
    var showBulkStockAlertDialog by remember { mutableStateOf(false) }
    var bulkMinimumStock by remember { mutableStateOf("5") }
    var bulkCategoryName by remember { mutableStateOf("") }
    var bulkPricePercent by remember { mutableStateOf("5") }
    var stickerScope by remember { mutableStateOf("ALL") }
    var stickerCopies by remember { mutableIntStateOf(1) }
    var singleStickerProduct by remember { mutableStateOf<Product?>(null) }
    val launchSearchScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showSearchScanner = true }
    )
    val launchScanAndLoadScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showScanAndLoadScanner = true }
    )

    val canManage = state.hasPermission(PosPermission.MANAGE_INVENTORY)
    val currency = state.activeBusiness?.currency ?: "TZS"
    val posColors = LocalPosColors.current
    val isSw = state.language == "sw"
    val haptic = LocalHapticFeedback.current
    var sortOption by remember(state.activeBusiness?.id, state.activeBranch?.id) {
        mutableStateOf<InventorySortOption?>(null)
    }
    var localHideOverride by remember(prefs.hideFinancialAmounts) { mutableStateOf<Boolean?>(null) }
    val hideAmounts = localHideOverride ?: prefs.hideFinancialAmounts
    val quantityPrecision = (state.activeBusiness?.quantityDecimalPlaces ?: 0L).toInt().coerceIn(0, 4)
    val quantityDecimalSeparator = state.activeBusiness?.decimalSeparator?.firstOrNull() ?: '.'
    val quantityGroupingSeparator = state.activeBusiness?.groupingSeparator?.firstOrNull() ?: ','
    val branchWarehouses = remember(state.warehouses, state.activeBranch?.id) {
        state.warehouses.filter { it.branchId == state.activeBranch?.id }
    }
    val warehouseNameById = remember(state.warehouses) { state.warehouses.associate { it.id to it.name } }
    val defaultWarehouseId = remember(branchWarehouses) { (branchWarehouses.firstOrNull { it.isDefault } ?: branchWarehouses.firstOrNull())?.id.orEmpty() }
    val formatQuantity: (Long) -> String = { value ->
        MoneyFormatter.formatQuantity(
            java.math.BigDecimal.valueOf(value),
            quantityPrecision,
            quantityDecimalSeparator,
            quantityGroupingSeparator
        )
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val csv = ReceiptAndExportHelper.exportProductsCsv(state.products.filterNot { it.isService })
            context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
            viewModel.notify("Products exported to CSV")
        }
    }

    val exportExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildProductsWorkbook(state.activeBusiness, state.products.filterNot { it.isService })
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess { viewModel.notify("Products exported to Excel (.xlsx)") }
                .onFailure { viewModel.notify("Excel export failed: ${it.message}") }
        }
    }

    val exportCatalogPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val biz = state.activeBusiness ?: Business(name = "Universal POS")
            UniversalReportExportHelper.writeDigitalCatalogPdfToUri(context, uri, biz, state.products.filterNot { it.isService })
                .onSuccess { viewModel.notify("Price List Catalog PDF saved") }
                .onFailure { viewModel.notify("Catalog PDF failed: ${it.message}") }
        }
    }

    val exportStickersPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val biz = state.activeBusiness ?: Business(name = "Universal POS")
            val chosen = when (stickerScope) {
                "LOW" -> state.products.filter { !it.isService && it.isActive && it.stockQty <= it.minStockLevel }
                "SINGLE" -> listOfNotNull(singleStickerProduct ?: state.products.firstOrNull { !it.isService })
                else -> state.products.filter { !it.isService && it.isActive }
            }.flatMap { p -> List(stickerCopies.coerceIn(1, 10)) { p } }
            UniversalReportExportHelper.writeBarcodeLabelsPdfToUri(context, uri, biz, chosen)
                .onSuccess { viewModel.notify("Barcode Sticker Sheet PDF saved (${chosen.size} labels)") }
                .onFailure { viewModel.notify("Sticker PDF failed: ${it.message}") }
        }
    }

    val importSpreadsheetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val parsedResult = runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Could not read the selected spreadsheet")
                require(bytes.isNotEmpty()) { "The selected file is empty" }
                ExcelWorkbookEngine.parseProductsFromSpreadsheetBytes(bytes, state.activeBranch?.id.orEmpty())
            }
            parsedResult.onSuccess { parsed ->
                if (parsed.isEmpty()) {
                    viewModel.notify("No product rows found. Check the spreadsheet headers and data.")
                } else {
                    pendingImportProducts = parsed
                    importPreview = ProductImportValidationEngine.validate(
                        incoming = parsed,
                        existing = state.products,
                        defaultBranchId = state.activeBranch?.id.orEmpty()
                    )
                }
            }.onFailure { error ->
                viewModel.notify("Spreadsheet could not be read: ${error.message ?: "unknown error"}")
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            if (canManage && (selectedTab in 0..1 || selectedTab == 5)) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 5) {
                            showStockCountDialog = true
                        } else {
                            addingItemType = if (selectedTab == 1) "SERVICE" else "PRODUCT"
                            showAddProduct = true
                        }
                    },
                    modifier = Modifier.testTag(if (selectedTab == 5) "schedule_stocktake_fab" else if (selectedTab == 1) "add_service_fab" else "add_product_fab")
                ) {
                    if (selectedTab == 5) {
                        Icon(Icons.Filled.FactCheck, contentDescription = if (state.language == "sw") "Panga hesabu ya stoo" else "Schedule stocktake")
                    } else {
                        Icon(Icons.Filled.Add, contentDescription = if (selectedTab == 1) "Add service" else state.strings.addProduct)
                    }
                }
            }
        }
    ) { pad ->
        Column(modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val (productCountTotal, serviceCountTotal) = remember(state.products) {
                var pCount = 0
                var sCount = 0
                for (item in state.products) {
                    if (item.isService) sCount++ else pCount++
                }
                pCount to sCount
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isSw) "UENDESHAJI" else "OPERATIONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.accentBlue,
                        fontWeight = FontWeight.Bold
                    )
                    PosPageHeader(
                        title = state.strings.inventory,
                        subtitle = if (isSw) "$productCountTotal bidhaa • $serviceCountTotal huduma • ${state.stockMovements.size} miamala ya stoo" else "$productCountTotal products • $serviceCountTotal services • ${state.stockMovements.size} stock movements"
                    )
                }
                PrivacyBalanceToggleButton(
                    hidden = hideAmounts,
                    isSw = isSw,
                    onToggle = {
                        val next = !hideAmounts
                        localHideOverride = next
                        if (prefsStore != null) {
                            scope.launch { prefsStore.setHideFinancialAmounts(next) }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "inventory_privacy_toggle_button"
                )
            }
            SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 0
                    },
                    text = {
                        Text(
                            if (isSw) "Bidhaa $productCountTotal" else "Products $productCountTotal",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 1
                    },
                    text = {
                        Text(
                            if (isSw) "Huduma $serviceCountTotal" else "Services $serviceCountTotal",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 2
                    },
                    text = {
                        Text(
                            if (isSw) "Miamala ${state.stockMovements.size}" else "Moves ${state.stockMovements.size}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 3
                    },
                    text = { Text(if (isSw) "Katalogi" else "Catalog", maxLines = 1) }
                )
                Tab(
                    selected = selectedTab == 4,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 4
                    },
                    text = { Text(if (isSw) "Thamani" else "Value", maxLines = 1) }
                )
                Tab(
                    selected = selectedTab == 5,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 5
                    },
                    text = { Text(if (isSw) "Hesabu" else "Stocktakes", maxLines = 1) }
                )
                val activeBranchTransferCount = state.stockTransfers.count {
                    it.status in StockTransferStatus.ACTIVE_WORKFLOW_STATUSES
                }
                Tab(
                    selected = selectedTab == 6,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 6
                    },
                    modifier = Modifier.testTag("inventory_tab_branch_sync"),
                    text = {
                        Text(
                            text = if (isSw) {
                                if (activeBranchTransferCount > 0) "Matawi ($activeBranchTransferCount)" else "Matawi"
                            } else {
                                if (activeBranchTransferCount > 0) "Branch Sync ($activeBranchTransferCount)" else "Branch Sync"
                            },
                            maxLines = 1
                        )
                    }
                )
            }

            PullToRefreshBox(
                isRefreshing = state.isDashboardRefreshing,
                onRefresh = { viewModel.refreshDashboardFromFirestore() },
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                label = "inventory_tab_content"
            ) { activeTab ->
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (activeTab == 0) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(if (isSw) "Chuja SKU, barkodi, jina" else "Filter SKU, barcode, name") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ClearSearchIconButton(
                                query = search,
                                isSw = isSw,
                                onClear = { search = "" },
                                tag = "inventory_search_clear_button"
                            )
                            IconButton(
                                onClick = launchSearchScanner,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("inventory_camera_scan_button")
                            ) {
                                Icon(
                                    Icons.Filled.QrCodeScanner,
                                    contentDescription = if (isSw) "Skani barkodi au QR kuchuja stoo" else "Scan barcode or QR to filter inventory"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = posColors.accentBlue,
                        unfocusedBorderColor = posColors.border
                    )
                )
                val overrideVal = customThresholdInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val productStock = remember(state.products) { state.products.filterNot { it.isService } }
                val today = remember { LocalDate.now() }
                val expiryBucket: (Product) -> InventoryExpiryStatus? = { product ->
                    if (product.stockQty > 0L) InventoryExpiryEvaluator.status(product.expiryDateIso, today) else null
                }
                val expiringProductIds = remember(productStock, today) {
                    productStock.filter { it.isActive && expiryBucket(it) == InventoryExpiryStatus.EXPIRING_SOON }
                        .map { it.id }.toSet()
                }
                val expiredProductIds = remember(productStock, today) {
                    productStock.filter { it.isActive && expiryBucket(it) == InventoryExpiryStatus.EXPIRED }
                        .map { it.id }.toSet()
                }
                val currentBreaches = remember(productStock, overrideVal) {
                    InventoryAlertEvaluator.findThresholdBreaches(productStock, overrideVal)
                }
                val lowStockOrder = remember(currentBreaches) {
                    currentBreaches.mapIndexed { index, breach -> breach.productId to index }.toMap()
                }
                val outOfStockIds = remember(currentBreaches) {
                    currentBreaches.filter { it.isOutOfStock }.map { it.productId }.toSet()
                }
                val activeProductCount = remember(productStock) { productStock.count { it.isActive } }
                val outOfStockCount = remember(currentBreaches) { currentBreaches.count { it.isOutOfStock } }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canManage) {
                        FilledTonalButton(
                            onClick = launchScanAndLoadScanner,
                            modifier = Modifier.weight(1f).testTag("inventory_scan_load_button")
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isSw) "Skani & Pakia" else "Scan & Load", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = { showMonitorConfig = !showMonitorConfig },
                        colors = if (showMonitorConfig || currentBreaches.isNotEmpty()) {
                            ButtonDefaults.outlinedButtonColors(
                                contentColor = if (outOfStockCount > 0) posColors.danger else posColors.warning
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("inventory_quick_alerts_button")
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        if (currentBreaches.isNotEmpty()) {
                            Spacer(Modifier.width(4.dp))
                            Text("${currentBreaches.size}", fontWeight = FontWeight.Bold)
                        }
                    }
                    Box {
                        OutlinedButton(
                            onClick = { inventoryToolsExpanded = true },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("inventory_more_tools_button")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Zana" else "Tools")
                        }
                        DropdownMenu(
                            expanded = inventoryToolsExpanded,
                            onDismissRequest = { inventoryToolsExpanded = false }
                        ) {
                            if (canManage) {
                                DropdownMenuItem(
                                    text = { Text(state.strings.stockCount) },
                                    leadingIcon = { Icon(Icons.Filled.FactCheck, contentDescription = null) },
                                    onClick = { inventoryToolsExpanded = false; showStockCountDialog = true },
                                    modifier = Modifier.testTag("inventory_stock_count_button")
                                )
                            }
                            DropdownMenuItem(
                                enabled = state.products.isNotEmpty(),
                                text = { Text("Barcode Labels") },
                                leadingIcon = { Icon(Icons.Filled.Print, contentDescription = null) },
                                onClick = { inventoryToolsExpanded = false; showBarcodeBatchDialog = true },
                                modifier = Modifier.testTag("inventory_print_labels_button")
                            )
                            DropdownMenuItem(
                                enabled = state.products.isNotEmpty(),
                                text = { Text("Price List PDF") },
                                leadingIcon = { Icon(Icons.Filled.Upload, contentDescription = null) },
                                onClick = {
                                    inventoryToolsExpanded = false
                                    exportCatalogPdfLauncher.launch("universal_pos_price_catalog.pdf")
                                },
                                modifier = Modifier.testTag("inventory_catalog_pdf_button")
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text("Export Excel (.xlsx)") },
                                leadingIcon = { Icon(Icons.Filled.Upload, contentDescription = null) },
                                onClick = { inventoryToolsExpanded = false; exportExcelLauncher.launch("universal_pos_products.xlsx") },
                                modifier = Modifier.testTag("inventory_export_xlsx_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Export CSV") },
                                leadingIcon = { Icon(Icons.Filled.Upload, contentDescription = null) },
                                onClick = { inventoryToolsExpanded = false; exportCsvLauncher.launch("universal_pos_products.csv") },
                                modifier = Modifier.testTag("inventory_export_csv_button")
                            )
                            if (canManage) {
                                DropdownMenuItem(
                                    text = { Text("Import Excel / CSV") },
                                    leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                    onClick = {
                                        inventoryToolsExpanded = false
                                        importSpreadsheetLauncher.launch(ExcelWorkbookEngine.SPREADSHEET_IMPORT_MIMES)
                                    },
                                    modifier = Modifier.testTag("inventory_import_spreadsheet_button")
                                )
                            }
                            if (canManage) {
                                DropdownMenuItem(
                                    text = { Text(if (state.language == "sw") "Oda za ununuzi" else "Purchase orders") },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                    onClick = { inventoryToolsExpanded = false; onOpenPurchaseOrders() },
                                    modifier = Modifier.testTag("inventory_open_purchase_orders_button")
                                )
                            }
                            if (state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
                                DropdownMenuItem(
                                    text = { Text(if (state.language == "sw") "Simamia maghala" else "Manage warehouses") },
                                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                    onClick = { inventoryToolsExpanded = false; showWarehouseManagementDialog = true },
                                    modifier = Modifier.testTag("inventory_manage_warehouses_button")
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (currentBreaches.isNotEmpty()) {
                                            if (isSw) "Tahadhari za Stoo (${currentBreaches.size})" else "Stock Alerts (${currentBreaches.size})"
                                        } else {
                                            if (isSw) "Kifuatiliaji cha Stoo" else "Stock Monitor"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Filled.NotificationsActive, contentDescription = null) },
                                onClick = { inventoryToolsExpanded = false; showMonitorConfig = !showMonitorConfig },
                                modifier = Modifier.testTag("inventory_alerts_toggle_card_button")
                            )
                        }
                    }
                }
                if (currentBreaches.isNotEmpty() && stockHealthFilter != "LOW" && stockHealthFilter != "OUT") {
                    val hasOut = outOfStockCount > 0
                    val lowOnlyCount = (currentBreaches.size - outOfStockCount).coerceAtLeast(0)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasOut) posColors.dangerContainer.copy(alpha = 0.72f) else posColors.warningContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, if (hasOut) posColors.danger.copy(alpha = 0.4f) else posColors.warning.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth().testTag("inventory_low_stock_alert_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = if (hasOut) posColors.danger else posColors.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isSw) {
                                        when {
                                            hasOut && lowOnlyCount > 0 -> "$outOfStockCount zimeisha • $lowOnlyCount zinakaribia kuisha"
                                            hasOut -> "Bidhaa $outOfStockCount zimeisha stoo"
                                            else -> "Bidhaa $lowOnlyCount zinakaribia kuisha stoo"
                                        }
                                    } else {
                                        when {
                                            hasOut && lowOnlyCount > 0 -> "$outOfStockCount out of stock • $lowOnlyCount running low"
                                            hasOut -> "$outOfStockCount item(s) out of stock"
                                            else -> "$lowOnlyCount item(s) running low"
                                        }
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasOut) posColors.danger else posColors.warning
                                )
                                Text(
                                    text = currentBreaches.take(2).joinToString(", ") { "${it.name} (${it.stockQty})" } +
                                        if (currentBreaches.size > 2) {
                                            if (isSw) " +${currentBreaches.size - 2} zaidi" else " +${currentBreaches.size - 2} more"
                                        } else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = {
                                    selectedProductStatus = "ACTIVE"
                                    stockHealthFilter = if (hasOut && lowOnlyCount == 0) "OUT" else "LOW"
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("inventory_banner_view_low_button")
                            ) {
                                Text(if (isSw) "Onyesha" else "View", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (showMonitorConfig) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                        border = BorderStroke(1.dp, posColors.border),
                        modifier = Modifier.fillMaxWidth().testTag("inventory_monitor_card")
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (isSw) "Arifa za Kiotomatiki za Stoo" else "Automatic Low-Stock Alerts",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        when {
                                            !alertsEnabled -> if (isSw) "Arifa za kiotomatiki zimesimamishwa" else "Automatic alerts paused"
                                            !notifPermissionGranted -> if (isSw) "Ruhusa ya arifa inahitajika • bidhaa ${currentBreaches.size} chini ya kiwango" else "Notification permission needed • ${currentBreaches.size} item(s) low"
                                            else -> if (isSw) "Inakagua baada ya mauzo na kila dakika 15 (hata bila mtandao) • ${currentBreaches.size} chini ya kiwango"
                                            else "Checks after sales & every 15 min (offline-ready) • ${currentBreaches.size} item(s) at/below limit"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if ((currentBreaches.isNotEmpty() || !notifPermissionGranted) && alertsEnabled) posColors.warning else posColors.mutedText
                                    )
                                }
                                Switch(
                                    checked = alertsEnabled,
                                    onCheckedChange = { checked ->
                                        alertsEnabled = checked
                                        val biz = state.activeBusiness
                                        val parsedOverride = customThresholdInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                                        scope.launch {
                                            prefsStore?.setLowStockAlerts(checked, parsedOverride)
                                            if (checked) prefsStore?.markNotificationsPermissionPrompted()
                                        }
                                        if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS
                                            ) == PackageManager.PERMISSION_GRANTED
                                            notifPermissionGranted = granted
                                            if (!granted) {
                                                requestNotifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }
                                        if (biz != null) {
                                            if (checked) {
                                                monitorScheduler.schedulePeriodicMonitor(
                                                    businessId = biz.id,
                                                    businessName = biz.name,
                                                    thresholdOverride = parsedOverride,
                                                    language = state.language
                                                )
                                            } else {
                                                monitorScheduler.cancelMonitor(biz.id)
                                                space.altavox.nativebridge.services.InventoryThresholdMonitorWorker.clearAlertState(context, biz.id)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("inventory_alerts_switch")
                                )
                            }
                            if (alertsEnabled && !notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                OutlinedButton(
                                    onClick = { requestNotifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("inventory_request_notif_permission_button")
                                ) {
                                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isSw) "Ruhusu Arifa za Android" else "Allow Android Notifications")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customThresholdInput,
                                    onValueChange = { raw ->
                                        if (raw.all { it.isDigit() } && raw.length <= 6) {
                                            customThresholdInput = raw
                                        }
                                    },
                                    label = {
                                        Text(
                                            if (isSw) "Kiwango cha jumla (wazi = cha bidhaa)"
                                            else "Override Threshold (blank = SKU min)"
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("inventory_threshold_override_input")
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val parsedOverride = customThresholdInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                                        val biz = state.activeBusiness
                                        scope.launch {
                                            prefsStore?.setLowStockAlerts(alertsEnabled, parsedOverride)
                                            prefsStore?.markNotificationsPermissionPrompted()
                                        }
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS
                                            ) == PackageManager.PERMISSION_GRANTED
                                            notifPermissionGranted = granted
                                            if (!granted) {
                                                requestNotifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }
                                        if (biz != null) {
                                            val liveBreaches = space.altavox.nativebridge.services.InventoryThresholdMonitorWorker.evaluateAndNotifyLocal(
                                                context = context,
                                                businessId = biz.id,
                                                businessName = biz.name,
                                                products = state.products,
                                                thresholdOverride = parsedOverride,
                                                language = state.language,
                                                force = true
                                            )
                                            monitorScheduler.triggerImmediateCheck(
                                                businessId = biz.id,
                                                businessName = biz.name,
                                                thresholdOverride = parsedOverride,
                                                language = state.language,
                                                forceNotify = false
                                            )
                                            val msg = if (liveBreaches.isEmpty()) {
                                                if (isSw) "Ukaguzi umekamilika — bidhaa zote zina stoo ya kutosha."
                                                else "Stock check complete — all active items are healthy."
                                            } else {
                                                if (isSw) "Tahadhari: bidhaa ${liveBreaches.size} ziko chini au zimeisha stoo."
                                                else "Alert: ${liveBreaches.size} item(s) at or below threshold."
                                            }
                                            viewModel.notify(msg)
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("inventory_check_alerts_button")
                                ) {
                                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isSw) "Kagua" else "Check Now")
                                }
                            }
                        }
                    }
                }

                val pharmacyEnabled = state.activeBusiness?.enablePharmacyModule == true
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InventoryHealthMetricCard(
                        title = if (state.language == "sw") "BIDHAA HAI" else "ACTIVE ITEMS",
                        value = activeProductCount.toString(),
                        detail = if (state.language == "sw") "Zilizo kwenye orodha" else "In your catalog",
                        accessibilityLabel = if (state.language == "sw") "Onyesha bidhaa hai" else "Show active products",
                        accentColor = posColors.accentBlue,
                        selected = selectedProductStatus == "ACTIVE" && stockHealthFilter == "ALL",
                        enabled = true,
                        testTag = "inventory_health_active_card",
                        onClick = {
                            selectedProductStatus = "ACTIVE"
                            stockHealthFilter = "ALL"
                        }
                    )
                    InventoryHealthMetricCard(
                        title = if (state.language == "sw") "STOO CHINI" else "LOW STOCK",
                        value = currentBreaches.size.toString(),
                        detail = if (state.language == "sw") "Chini ya kiwango" else "At or below limit",
                        accessibilityLabel = if (state.language == "sw") "Onyesha bidhaa zenye stoo chini" else "Show low stock products",
                        accentColor = posColors.warning,
                        selected = stockHealthFilter == "LOW",
                        enabled = currentBreaches.isNotEmpty() || stockHealthFilter == "LOW",
                        testTag = "inventory_low_stock_filter",
                        onClick = {
                            val nextFilter = if (stockHealthFilter == "LOW") "ALL" else "LOW"
                            stockHealthFilter = nextFilter
                            if (nextFilter != "ALL") selectedProductStatus = "ACTIVE"
                        }
                    )
                    InventoryHealthMetricCard(
                        title = if (state.language == "sw") "STOO IMEISHA" else "OUT OF STOCK",
                        value = outOfStockCount.toString(),
                        detail = if (state.language == "sw") "Inahitaji kujazwa" else "Restock needed",
                        accessibilityLabel = if (state.language == "sw") "Onyesha bidhaa zilizoisha stoo" else "Show out of stock products",
                        accentColor = MaterialTheme.colorScheme.error,
                        selected = stockHealthFilter == "OUT",
                        enabled = outOfStockCount > 0 || stockHealthFilter == "OUT",
                        testTag = "inventory_health_out_of_stock_card",
                        onClick = {
                            val nextFilter = if (stockHealthFilter == "OUT") "ALL" else "OUT"
                            stockHealthFilter = nextFilter
                            if (nextFilter != "ALL") selectedProductStatus = "ACTIVE"
                        }
                    )
                    InventoryHealthMetricCard(
                        title = if (state.language == "sw") "KARIBU KUISHI" else "EXPIRING SOON",
                        value = expiringProductIds.size.toString(),
                        detail = if (state.language == "sw") "Ndani ya siku 30" else "Within 30 days",
                        accessibilityLabel = if (state.language == "sw") "Onyesha bidhaa zinazokaribia ku-expire" else "Show products expiring soon",
                        accentColor = posColors.warning,
                        selected = expiryFilter == "EXPIRING",
                        enabled = expiringProductIds.isNotEmpty() || expiryFilter == "EXPIRING",
                        testTag = "inventory_expiring_soon_filter",
                        onClick = {
                            expiryFilter = if (expiryFilter == "EXPIRING") "ALL" else "EXPIRING"
                            if (expiryFilter != "ALL") selectedProductStatus = "ACTIVE"
                        }
                    )
                    InventoryHealthMetricCard(
                        title = if (state.language == "sw") "MUDA UMEPITA" else "EXPIRED",
                        value = expiredProductIds.size.toString(),
                        detail = if (state.language == "sw") "Bidhaa zenye stoku" else "Items with stock",
                        accessibilityLabel = if (state.language == "sw") "Onyesha bidhaa zilizopita muda" else "Show expired products",
                        accentColor = MaterialTheme.colorScheme.error,
                        selected = expiryFilter == "EXPIRED",
                        enabled = expiredProductIds.isNotEmpty() || expiryFilter == "EXPIRED",
                        testTag = "inventory_expired_filter",
                        onClick = {
                            expiryFilter = if (expiryFilter == "EXPIRED") "ALL" else "EXPIRED"
                            if (expiryFilter != "ALL") selectedProductStatus = "ACTIVE"
                        }
                    )
                }
                val categories = remember(productStock) {
                    productStock.map { it.category.trim() }.filter { it.isNotBlank() }.distinct().sorted()
                }
                val categoryCounts = remember(productStock) {
                    productStock.groupingBy { it.category.trim().lowercase(java.util.Locale.ROOT) }.eachCount()
                }
                val archivedProductCount = remember(productStock, activeProductCount) {
                    (productStock.size - activeProductCount).coerceAtLeast(0)
                }
                val units = remember(productStock) {
                    productStock.map { it.unit.trim() }.filter { it.isNotBlank() }.distinct().sorted()
                }
                var unitFilterExpanded by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("ACTIVE", "ARCHIVED", "ALL").forEach { status ->
                        val count = when (status) {
                            "ACTIVE" -> activeProductCount
                            "ARCHIVED" -> archivedProductCount
                            else -> productStock.size
                        }
                        FilterChip(
                            selected = selectedProductStatus == status,
                            onClick = {
                                selectedProductStatus = status
                                if (status != "ACTIVE") {
                                    stockHealthFilter = "ALL"
                                    expiryFilter = "ALL"
                                }
                            },
                            label = {
                                Text(
                                    when (status) {
                                        "ACTIVE" -> "Active ($count)"
                                        "ARCHIVED" -> "Archived ($count)"
                                        else -> "All ($count)"
                                    },
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                    if (branchWarehouses.isNotEmpty()) {
                        Box {
                            FilterChip(
                                selected = selectedWarehouseId != "ALL",
                                onClick = { warehouseFilterExpanded = true },
                                label = {
                                    Text(
                                        if (selectedWarehouseId == "ALL") {
                                            if (state.language == "sw") "Maghala yote" else "Warehouses"
                                        } else {
                                            branchWarehouses.firstOrNull { it.id == selectedWarehouseId }?.name
                                                ?: if (state.language == "sw") "Maghala yote" else "Warehouses"
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                trailingIcon = {
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("inventory_warehouse_filter")
                            )
                            DropdownMenu(
                                expanded = warehouseFilterExpanded,
                                onDismissRequest = { warehouseFilterExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (state.language == "sw") "Maghala yote" else "All warehouses") },
                                    onClick = {
                                        selectedWarehouseId = "ALL"
                                        warehouseFilterExpanded = false
                                    }
                                )
                                branchWarehouses.forEach { warehouse ->
                                    DropdownMenuItem(
                                        text = { Text(warehouse.name) },
                                        onClick = {
                                            selectedWarehouseId = if (selectedWarehouseId == warehouse.id) "ALL" else warehouse.id
                                            warehouseFilterExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Box {
                        val selectedCategoryCount = categories.firstOrNull { it.equals(selectedCategory, ignoreCase = true) }
                            ?.let { categoryName -> categoryCounts[categoryName.lowercase(java.util.Locale.ROOT)] ?: 0 }
                        FilterChip(
                            selected = selectedCategory != "ALL",
                            onClick = { categoryFilterExpanded = true },
                            label = {
                                Text(
                                    if (selectedCategory == "ALL") {
                                        if (state.language == "sw") "Makundi (${categories.size})" else "Categories (${categories.size})"
                                    } else {
                                        "$selectedCategory (${selectedCategoryCount ?: 0})"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("inventory_category_filter")
                        )
                        DropdownMenu(
                            expanded = categoryFilterExpanded,
                            onDismissRequest = { categoryFilterExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All categories (${categories.size})") },
                                onClick = {
                                    selectedCategory = "ALL"
                                    categoryFilterExpanded = false
                                }
                            )
                            categories.forEach { categoryName ->
                                val count = categoryCounts[categoryName.lowercase(java.util.Locale.ROOT)] ?: 0
                                DropdownMenuItem(
                                    text = { Text("$categoryName ($count)") },
                                    onClick = {
                                        selectedCategory = if (selectedCategory.equals(categoryName, ignoreCase = true)) "ALL" else categoryName
                                        categoryFilterExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    if (units.size > 1) {
                        Box {
                            FilterChip(
                                selected = selectedUnit != "ALL",
                                onClick = { unitFilterExpanded = true },
                                label = {
                                    Text(
                                        if (selectedUnit == "ALL") {
                                            if (state.language == "sw") "Vipimo" else "Units"
                                        } else {
                                            selectedUnit
                                        },
                                        maxLines = 1,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                trailingIcon = {
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                            DropdownMenu(
                                expanded = unitFilterExpanded,
                                onDismissRequest = { unitFilterExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All units") },
                                    onClick = {
                                        selectedUnit = "ALL"
                                        unitFilterExpanded = false
                                    }
                                )
                                units.forEach { unitName ->
                                    DropdownMenuItem(
                                        text = { Text(unitName) },
                                        onClick = {
                                            selectedUnit = if (selectedUnit.equals(unitName, true)) "ALL" else unitName
                                            unitFilterExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (
                        search.isNotBlank() || selectedCategory != "ALL" || selectedUnit != "ALL" || selectedWarehouseId != "ALL" ||
                        selectedProductStatus != "ACTIVE" || stockHealthFilter != "ALL" || expiryFilter != "ALL"
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                search = ""
                                selectedCategory = "ALL"
                                selectedUnit = "ALL"
                                selectedWarehouseId = "ALL"
                                selectedProductStatus = "ACTIVE"
                                stockHealthFilter = "ALL"
                                expiryFilter = "ALL"
                            },
                            label = {
                                Text(
                                    if (state.language == "sw") "Safisha" else "Clear",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("inventory_clear_filters_chip")
                        )
                    }
                }
                val filtered = remember(
                    productStock,
                    search,
                    selectedCategory,
                    selectedUnit,
                    selectedWarehouseId,
                    defaultWarehouseId,
                    selectedProductStatus,
                    stockHealthFilter,
                    expiryFilter,
                    lowStockOrder,
                    outOfStockIds,
                    expiringProductIds,
                    expiredProductIds,
                    pharmacyEnabled,
                    sortOption
                ) {
                    val cleanSearch = search.trim()
                    productStock.filter { product ->
                        val matchesSearch = cleanSearch.isEmpty() || product.name.contains(cleanSearch, true) ||
                            product.sku.contains(cleanSearch, true) || product.barcode.contains(cleanSearch, true)
                        val matchesCategory = selectedCategory == "ALL" ||
                            product.category.equals(selectedCategory, ignoreCase = true)
                        val matchesUnit = selectedUnit == "ALL" ||
                            product.unit.equals(selectedUnit, ignoreCase = true)
                        val matchesWarehouse = selectedWarehouseId == "ALL" ||
                            product.warehouseId == selectedWarehouseId ||
                            (product.warehouseId.isBlank() && defaultWarehouseId == selectedWarehouseId)
                        val matchesStatus = when (selectedProductStatus) {
                            "ACTIVE" -> product.isActive
                            "ARCHIVED" -> !product.isActive
                            else -> true
                        }
                        val matchesStockHealth = when (stockHealthFilter) {
                            "LOW" -> product.id in lowStockOrder
                            "OUT" -> product.id in outOfStockIds
                            else -> true
                        }
                        val matchesExpiry = when (expiryFilter) {
                            "EXPIRING" -> product.id in expiringProductIds
                            "EXPIRED" -> product.id in expiredProductIds
                            else -> true
                        }
                        matchesSearch && matchesCategory && matchesUnit && matchesWarehouse && matchesStatus && matchesStockHealth && matchesExpiry
                    }.let { list ->
                        when {
                            sortOption != null -> CatalogAndPartySortHelper.sortProducts(list, sortOption!!)
                            expiryFilter != "ALL" -> list.sortedBy { it.expiryDateIso.ifBlank { "9999-12-31" } }
                            stockHealthFilter != "ALL" -> list.sortedBy { lowStockOrder[it.id] ?: Int.MAX_VALUE }
                            pharmacyEnabled -> list.sortedBy { it.expiryDateIso.ifBlank { "9999-12-31" } }
                            else -> list
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSw) "Panga:" else "Sort:",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                    InventorySortOption.entries.forEach { option ->
                        val isSelected = sortOption == option
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                sortOption = if (isSelected) null else option
                            },
                            label = { Text(option.label(isSw), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("inventory_sort_${option.name.lowercase()}")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.language == "sw") "Bidhaa ${filtered.size} zimeonyeshwa" else "Showing ${filtered.size} products",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                    if (canManage && filtered.any { it.isActive }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = { showBulkPriceDialog = true }, modifier = Modifier.testTag("inventory_bulk_price_button")) {
                                Text(if (state.language == "sw") "Bei" else "Prices")
                            }
                            TextButton(onClick = {
                                bulkCategoryName = if (selectedCategory == "ALL") "" else selectedCategory
                                showBulkCategoryDialog = true
                            }, modifier = Modifier.testTag("inventory_bulk_category_button")) {
                                Text(if (state.language == "sw") "Kundi" else "Category")
                            }
                            TextButton(onClick = {
                                bulkMinimumStock = "5"
                                showBulkStockAlertDialog = true
                            }, modifier = Modifier.testTag("inventory_bulk_stock_alert_button")) {
                                Text(if (state.language == "sw") "Tahadhari ya stoo" else "Stock alerts")
                            }
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item(key = "inventory_products_empty_state") {
                            val noProductsYet = productStock.isEmpty()
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, posColors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (noProductsYet) Icons.Filled.QrCode2 else Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = posColors.accentBlue,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = when {
                                            noProductsYet && state.language == "sw" -> "Bado hakuna bidhaa"
                                            noProductsYet -> "No products yet"
                                            state.language == "sw" -> "Hakuna bidhaa zinazolingana na vichujio"
                                            else -> "No products match these filters"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = when {
                                            noProductsYet && state.language == "sw" -> "Ongeza bidhaa ili uanze kufuatilia stoo."
                                            noProductsYet -> "Add products to start tracking stock."
                                            state.language == "sw" -> "Jaribu utafutaji tofauti au safisha vichujio."
                                            else -> "Try a different search or reset your filters."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = posColors.mutedText,
                                        textAlign = TextAlign.Center
                                    )
                                    if (noProductsYet && canManage) {
                                        FilledTonalButton(
                                            onClick = {
                                                addingItemType = "PRODUCT"
                                                showAddProduct = true
                                            },
                                            modifier = Modifier.testTag("inventory_empty_add_product_button")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(if (state.language == "sw") "Ongeza bidhaa" else "Add a product")
                                        }
                                    } else if (!noProductsYet) {
                                        OutlinedButton(
                                            onClick = {
                                                search = ""
                                                selectedCategory = "ALL"
                                                selectedUnit = "ALL"
                                                selectedProductStatus = "ACTIVE"
                                                stockHealthFilter = "ALL"
                                                expiryFilter = "ALL"
                                            },
                                            modifier = Modifier.testTag("inventory_reset_filters_button")
                                        ) {
                                            Text(if (state.language == "sw") "Safisha vichujio" else "Reset filters")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = filtered,
                            key = { it.id },
                            contentType = { "inventory_product_row" }
                        ) { prod ->
                            val (thumbWidthPx, thumbHeightPx) = rememberCatalogThumbSizePx()
                            Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            border = BorderStroke(1.dp, posColors.border)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CatalogItemThumbnail(
                                        productId = prod.id,
                                        name = prod.name,
                                        imageUrl = prod.imageUrl,
                                        imageUpdatedEpochMs = prod.imageUpdatedEpochMs,
                                        isService = prod.isService,
                                        localStagedFilePath = state.pendingImagePathsByProductId[prod.id].orEmpty(),
                                        thumbWidthPx = thumbWidthPx,
                                        thumbHeightPx = thumbHeightPx,
                                        shape = RoundedCornerShape(10.dp),
                                        iconSize = 22.dp,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .testTag("inventory_product_image_${prod.sku}")
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            prod.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "SKU: ${prod.sku} • ${prod.category} • ${prod.brand.ifBlank { "Standard" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val productWarehouseName = warehouseNameById[prod.warehouseId]
                                            ?: if (prod.warehouseId.isBlank()) warehouseNameById[defaultWarehouseId] else null
                                        if (!productWarehouseName.isNullOrBlank()) {
                                            Text("Warehouse: $productWarehouseName", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        PosStatusBadge(
                                            label = "${formatQuantity(prod.stockQty)} ${prod.unit}",
                                            foreground = if (prod.stockQty <= 0) posColors.danger else if (prod.stockQty <= prod.minStockLevel) posColors.warning else posColors.success,
                                            container = if (prod.stockQty <= 0) posColors.dangerContainer else if (prod.stockQty <= prod.minStockLevel) posColors.warningContainer else posColors.successContainer
                                        )
                                        if (prod.sellingPriceMinor > 0L) {
                                            Text(
                                                text = MoneyFormatter.format(prod.sellingPriceMinor, currency),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                if (canManage && prod.stockQty <= prod.minStockLevel) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = { adjustTarget = prod },
                                            modifier = Modifier.weight(1f).testTag("inventory_restock_${prod.sku}")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                if (state.language == "sw") {
                                                    if (prod.stockQty <= 0) "Stoo imeisha — ongeza sasa" else "Ongeza stoo"
                                                } else {
                                                    if (prod.stockQty <= 0) "Out of stock — restock now" else "Restock item"
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = onOpenPurchaseOrders,
                                            modifier = Modifier.testTag("inventory_order_${prod.sku}")
                                        ) {
                                            Text(if (state.language == "sw") "Oda" else "Order")
                                        }
                                    }
                                }
                                if (expandedProductIds[prod.id] == true) {
                                    Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                if (state.language == "sw") "GHARAMA" else "COST",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = posColors.mutedText
                                            )
                                            Text(
                                                MoneyFormatter.format(prod.purchasePriceMinor, currency),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                if (state.language == "sw") "BEI YA KUUZA" else "SELLING PRICE",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = posColors.mutedText
                                            )
                                            if (prod.sellingPriceMinor <= 0L && canManage) {
                                                TextButton(
                                                    onClick = { editingProduct = prod },
                                                    modifier = Modifier.testTag("inventory_set_price_${prod.sku}")
                                                ) {
                                                    Text(
                                                        if (state.language == "sw") "Weka bei" else "Set price",
                                                        color = posColors.danger,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    if (prod.sellingPriceMinor <= 0L) {
                                                        if (state.language == "sw") "HAIJAWEKWA" else "NOT SET"
                                                    } else {
                                                        MoneyFormatter.format(prod.sellingPriceMinor, currency)
                                                    },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (prod.sellingPriceMinor <= 0L) posColors.danger else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                                }
                                if (prod.expiryDateIso.isNotBlank() || prod.batchNumber.isNotBlank()) {
                                    val expiryStatus = expiryBucket(prod)
                                    val expiryLabel = when (expiryStatus) {
                                        InventoryExpiryStatus.EXPIRED -> if (state.language == "sw") " • MUDA UMEPITA" else " • EXPIRED"
                                        InventoryExpiryStatus.EXPIRING_SOON -> if (state.language == "sw") " • KARIBU KUISHI" else " • EXPIRING SOON"
                                        InventoryExpiryStatus.INVALID -> if (state.language == "sw") " • TAREHE SI SAHIHI" else " • INVALID DATE"
                                        else -> ""
                                    }
                                    Text(
                                        "Batch ${prod.batchNumber.ifBlank { "—" }} • Exp ${prod.expiryDateIso.ifBlank { "—" }}$expiryLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (expiryStatus) {
                                            InventoryExpiryStatus.EXPIRED, InventoryExpiryStatus.INVALID -> MaterialTheme.colorScheme.error
                                            InventoryExpiryStatus.EXPIRING_SOON -> posColors.warning
                                            else -> posColors.mutedText
                                        }
                                    )
                                }
                                if (expandedProductIds[prod.id] == true) {
                                if (PurchaseCostCalculator.isSuspiciousBatchTotalCost(prod.purchasePriceMinor, prod.sellingPriceMinor, prod.stockQty)) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = posColors.warningContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val estUnitFromTotal = PurchaseCostCalculator.suggestUnitCostFromBatchTotal(prod.purchasePriceMinor, prod.stockQty)
                                        Text(
                                            text = if (state.language == "sw")
                                                "Tahadhari: Bei ya kununua (${MoneyFormatter.format(prod.purchasePriceMinor, currency)}) ni kubwa kuliko ya kuuza (${MoneyFormatter.format(prod.sellingPriceMinor, currency)}). Thamani ya stoo inahesabika ${MoneyFormatter.format(prod.stockQty * prod.purchasePriceMinor, currency)}. Kama ni jumla ya ${prod.stockQty} ${prod.unit}, hariri ili iwe ${MoneyFormatter.format(estUnitFromTotal, currency)}/kimoja."
                                            else
                                                "Review Cost: Unit cost (${MoneyFormatter.format(prod.purchasePriceMinor, currency)}) > selling (${MoneyFormatter.format(prod.sellingPriceMinor, currency)}). Stock value = ${MoneyFormatter.format(prod.stockQty * prod.purchasePriceMinor, currency)}. Edit if that was batch total (${MoneyFormatter.format(estUnitFromTotal, currency)}/unit).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.warning,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (prod.taxCalculationType == "FIXED_AMOUNT") {
                                        "Tax: Fixed ${MoneyFormatter.format(prod.fixedTaxMinorPerUnit.coerceAtLeast(0L), currency)} per unit"
                                    } else {
                                        "Tax: Percentage ${String.format(java.util.Locale.US, "%.1f%%", prod.taxRateBps.coerceAtLeast(0L) / 100.0)}"
                                    } + if (state.activeBusiness?.taxInclusivePricing == true) " • Included in selling price" else " • Added to selling price",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                                if (prod.hsnCode.isNotBlank() || prod.mrpMinor > 0L) {
                                    Text(
                                        listOfNotNull(
                                            prod.hsnCode.takeIf { it.isNotBlank() }?.let { "HSN: $it" },
                                            prod.mrpMinor.takeIf { it > 0L }?.let { "MRP: ${MoneyFormatter.format(it, currency)}" }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                                val attrSummary = listOfNotNull(
                                    prod.size.takeIf { it.isNotBlank() }?.let { "Size: $it" },
                                    prod.color.takeIf { it.isNotBlank() }?.let { "Color: $it" },
                                    prod.weightOrMeasure.takeIf { it.isNotBlank() }?.let { "Measure: $it" },
                                    prod.warrantyMonths.takeIf { it > 0L }?.let { "Warranty: ${it}m" }
                                ).joinToString(" • ")
                                if (attrSummary.isNotBlank()) {
                                    Text(attrSummary, style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                                }
                                if (pharmacyEnabled && (prod.requiresPrescription || prod.isQuarantined || prod.registrationRef.isNotBlank())) {
                                    Text(
                                        text = listOfNotNull(
                                            if (prod.requiresPrescription) "Rx Controlled" else null,
                                            if (prod.isQuarantined) "QUARANTINED" else null,
                                            prod.manufacturer.takeIf { it.isNotBlank() },
                                            prod.registrationRef.takeIf { it.isNotBlank() }?.let { "Reg: $it" }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (prod.isQuarantined) posColors.danger else MaterialTheme.colorScheme.primary
                                    )
                                }
                                }
                                if (canManage && prod.sellingPriceMinor <= 0L) {
                                    TextButton(
                                        onClick = { editingProduct = prod },
                                        modifier = Modifier.testTag("inventory_set_price_compact_${prod.sku}")
                                    ) {
                                        Text(if (state.language == "sw") "Weka bei ya kuuza" else "Set selling price", color = posColors.danger)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = { expandedProductIds[prod.id] = expandedProductIds[prod.id] != true },
                                        modifier = Modifier.testTag("inventory_product_details_${prod.sku}")
                                    ) {
                                        Text(
                                            if (expandedProductIds[prod.id] == true) {
                                                if (state.language == "sw") "Ficha maelezo" else "Hide details"
                                            } else {
                                                if (state.language == "sw") "Maelezo zaidi" else "More details"
                                            }
                                        )
                                    }
                                    UniversalActionMenuButton(
                                        record = prod.toOmniaRef(currency),
                                        localHandlers = mapOf(
                                            OmniaIds.GENERATE_QR to { qrPreviewProduct = prod },
                                            OmniaIds.PRODUCT_FULL_EDIT to { editingProduct = prod },
                                            OmniaIds.PRODUCT_ADJUST_STOCK to { adjustTarget = prod }
                                        )
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { qrPreviewProduct = prod },
                                        modifier = Modifier.testTag("product_qr_button_${prod.sku}")
                                    ) {
                                        Icon(Icons.Filled.QrCode2, contentDescription = "Show product QR code")
                                    }
                                    if (canManage) {
                                        IconButton(onClick = { editingProduct = prod }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit product")
                                        }
                                        IconButton(onClick = { adjustTarget = prod }) {
                                            Icon(Icons.Filled.Tune, contentDescription = "Adjust stock")
                                        }
                                        if (state.warehouses.count { it.branchId == prod.branchId } > 1) {
                                            IconButton(
                                                onClick = { warehouseTransferTarget = prod },
                                                modifier = Modifier.testTag("transfer_warehouse_${prod.sku}")
                                            ) {
                                                Icon(Icons.Filled.SwapHoriz, contentDescription = if (state.language == "sw") "Hamisha stoku kati ya maghala" else "Transfer stock between warehouses")
                                            }
                                        }
                                        if (state.branches.size > 1) {
                                            IconButton(onClick = { transferTarget = prod }) {
                                                Icon(Icons.Filled.SwapHoriz, contentDescription = "Transfer stock to another branch")
                                            }
                                        }
                                        if (pharmacyEnabled) {
                                            TextButton(
                                                onClick = {
                                                    viewModel.toggleProductQuarantine(
                                                        prod,
                                                        !prod.isQuarantined,
                                                        if (!prod.isQuarantined) "FEFO expiry quarantine" else "Batch cleared"
                                                    )
                                                }
                                            ) {
                                                Text(if (prod.isQuarantined) "Release" else "Quarantine")
                                            }
                                        }
                                        IconButton(onClick = { viewModel.archiveProduct(prod) }) {
                                            Icon(Icons.Filled.Archive, contentDescription = "Archive product")
                                        }
                                    }
                                    IconButton(
                                        onClick = { actionCenterProduct = prod },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("product_action_center_${prod.sku}")
                                    ) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = if (state.language == "sw") "Fungua kituo cha vitendo" else "Open action center"
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            } else if (activeTab == 1) {
                val services = remember(state.products, search) {
                    val cleanSearch = search.trim()
                    state.products.filter { service ->
                        service.isService && service.isActive &&
                            (cleanSearch.isEmpty() || service.name.contains(cleanSearch, true) ||
                                service.sku.contains(cleanSearch, true) || service.description.contains(cleanSearch, true))
                    }
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(if (state.language == "sw") "Tafuta huduma kwa jina au msimbo" else "Search services by name or code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("service_search_input")
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.language == "sw") "Huduma ${services.size} zimeonyeshwa" else "Showing ${services.size} services", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    Text(if (state.language == "sw") "Hazipunguzi stock" else "No stock deduction", style = MaterialTheme.typography.labelSmall, color = posColors.success)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = services,
                        key = { it.id },
                        contentType = { "inventory_service_row" }
                    ) { service ->
                        val (thumbWidthPx, thumbHeightPx) = rememberCatalogThumbSizePx()
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CatalogItemThumbnail(
                                        productId = service.id,
                                        name = service.name,
                                        imageUrl = service.imageUrl,
                                        imageUpdatedEpochMs = service.imageUpdatedEpochMs,
                                        isService = true,
                                        localStagedFilePath = state.pendingImagePathsByProductId[service.id].orEmpty(),
                                        thumbWidthPx = thumbWidthPx,
                                        thumbHeightPx = thumbHeightPx,
                                        shape = RoundedCornerShape(10.dp),
                                        iconSize = 22.dp,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .testTag("inventory_service_image_${service.sku}")
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(service.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        if (service.description.isNotBlank()) Text(service.description, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                        Text("${service.sku} • ${service.category} • ${service.unit}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    }
                                    PosStatusBadge(label = "SERVICE", foreground = posColors.success, container = posColors.successContainer)
                                }
                                Text(
                                    "Charge: ${MoneyFormatter.format(service.sellingPriceMinor, currency)}" +
                                        if (service.taxCalculationType == "FIXED_AMOUNT") " • Fixed tax: ${MoneyFormatter.format(service.fixedTaxMinorPerUnit, currency)}" else " • Tax: ${String.format(java.util.Locale.US, "%.1f%%", service.taxRateBps / 100.0)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (canManage) {
                                        TextButton(onClick = { editingProduct = service }) { Text("Edit service") }
                                        TextButton(onClick = { viewModel.archiveProduct(service) }) { Text("Archive") }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(
                                        onClick = { actionCenterProduct = service },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("service_action_center_${service.sku}")
                                    ) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = if (state.language == "sw") "Fungua kituo cha vitendo" else "Open action center"
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (services.isEmpty()) {
                        item {
                            Card {
                                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(if (state.language == "sw") "Bado hakuna huduma" else "No services yet", style = MaterialTheme.typography.titleMedium)
                                    Text(if (state.language == "sw") "Ongeza Printing, Photocopy, Scanning au huduma nyingine hapa." else "Add Printing, Photocopy, Scanning or any other service here.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                    if (canManage) OutlinedButton(onClick = { addingItemType = "SERVICE"; showAddProduct = true }) { Text(if (state.language == "sw") "Ongeza huduma" else "Add service") }
                                }
                            }
                        }
                    }
                }
            } else if (activeTab == 2) {
                val movementTypes = remember(state.stockMovements) {
                    state.stockMovements.map { it.type }.filter { it.isNotBlank() }.distinct().sorted()
                }
                val filteredMovements = remember(state.stockMovements, movementSearch, movementTypeFilter) {
                    state.stockMovements.filter { movement ->
                        (movementTypeFilter == "ALL" || movement.type == movementTypeFilter) &&
                            (movementSearch.isBlank() || movement.productName.contains(movementSearch, true) ||
                                movement.reason.contains(movementSearch, true) || movement.performedByName.contains(movementSearch, true))
                    }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                OutlinedTextField(
                    value = movementSearch,
                    onValueChange = { movementSearch = it },
                    label = { Text(if (state.language == "sw") "Tafuta bidhaa, sababu au mtumiaji" else "Search product, reason or user") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("inventory_movement_search")
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = movementTypeFilter == "ALL",
                        onClick = { movementTypeFilter = "ALL" },
                        label = { Text(if (state.language == "sw") "Aina zote" else "All types") }
                    )
                    movementTypes.forEach { type ->
                        FilterChip(
                            selected = movementTypeFilter == type,
                            onClick = { movementTypeFilter = if (movementTypeFilter == type) "ALL" else type },
                            label = { Text(type.replace('_', ' '), maxLines = 1) }
                        )
                    }
                }
                Text(
                    if (state.language == "sw") "Marekebisho ${filteredMovements.size}" else "${filteredMovements.size} stock movements",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredMovements.isEmpty()) {
                        item(key = "inventory_movements_empty") {
                            Text(
                                if (state.language == "sw") "Hakuna marekebisho yanayolingana." else "No matching stock movements.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = posColors.mutedText,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                    items(
                        items = filteredMovements,
                        key = { it.id },
                        contentType = { "stock_movement_row" }
                    ) { mov ->
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${mov.productName} (${mov.type})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${mov.reason} • By ${mov.performedByName}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Text(
                                    text = "${if (mov.quantityDelta >= 0) "+" else ""}${formatQuantity(mov.quantityDelta)} (${formatQuantity(mov.previousQty)} -> ${formatQuantity(mov.newQty)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (mov.quantityDelta >= 0) posColors.success else posColors.danger
                                )
                            }
                        }
                    }
                }
            } else if (activeTab == 4) {
                InventoryValuationPanel(
                    products = state.products.filterNot { it.isService },
                    warehouses = state.warehouses,
                    branches = state.branches,
                    currency = currency,
                    isSwahili = isSw,
                    hideAmounts = hideAmounts,
                    sales = state.sales,
                    refunds = state.refunds,
                    purchases = state.purchases,
                    stockMovements = state.stockMovements
                )
            } else if (activeTab == 5) {
                InventoryStocktakeQueue(
                    stocktakes = suiteState.inventoryStocktakes,
                    warehouses = state.warehouses,
                    isSwahili = isSw,
                    canManage = canManage,
                    onSchedule = { showStockCountDialog = true },
                    onApprove = viewModel.suite::approveInventoryStocktake
                )
            } else if (activeTab == 6) {
                MultiBranchStockSyncPanel(
                    state = state,
                    currency = currency,
                    formatQuantity = formatQuantity,
                    onCreateTransferRequest = { srcId, dstId, lines, reason, notes ->
                        viewModel.createStockTransferRequest(srcId, dstId, lines, reason, notes)
                    },
                    onInstantTransfer = viewModel::transferStock,
                    onApproveTransfer = { tr -> viewModel.approveStockTransferRequest(tr) },
                    onDispatchTransfer = viewModel::dispatchStockTransfer,
                    onReceiveTransfer = viewModel::receiveStockTransfer,
                    onRejectOrCancelTransfer = viewModel::rejectOrCancelStockTransfer,
                    onSyncCatalogToBranches = viewModel::syncProductCatalogToBranches,
                    onSyncQueuedNow = viewModel::syncOfflineQueueNow
                )
            } else {
                ProductListScreen(modifier = Modifier.fillMaxSize())
            }
            }
            }
            }
        }
    }

    actionCenterProduct?.let { target ->
        space.altavox.ui.screens.actions.ProductActionSheetHost(
            product = target,
            state = state,
            viewModel = viewModel,
            currency = currency,
            isSw = isSw,
            onEdit = { editingProduct = it },
            onAdjustStock = { adjustTarget = it },
            onDuplicateDraft = { prefillDraft = it },
            onOpenQr = { qrPreviewProduct = it },
            onDismiss = { actionCenterProduct = null }
        )
    }

    if (showAddProduct || editingProduct != null || prefillDraft != null) {
        val seedProduct = editingProduct ?: prefillDraft
        val pendingStagedPath = seedProduct?.id?.let { state.pendingImagePathsByProductId[it] }.orEmpty()
        val pendingJob = seedProduct?.id?.let { id ->
            state.catalogImageJobs.firstOrNull { it.productId == id }
        }
        ProductEditorDialog(
            existing = editingProduct,
            prefillDraft = prefillDraft,
            initialItemType = editingProduct?.itemType ?: prefillDraft?.itemType ?: addingItemType,
            branchId = state.activeBranch?.id ?: "",
            businessId = state.activeBusiness?.id.orEmpty(),
            currency = currency,
            isSwahili = state.language == "sw",
            defaultTaxBps = state.activeBusiness?.taxRateBps ?: 1800L,
            pharmacyEnabled = state.activeBusiness?.enablePharmacyModule == true,
            industryProfiles = BusinessDnaEngine.activeProfiles(state.activeBusiness),
            businessCategory = state.activeBusiness?.businessCategory.orEmpty(),
            categoryOptions = state.products.map { it.category.trim() }.filter { it.isNotBlank() }.distinct().sorted(),
            unitOptions = state.products.map { it.unit.trim() }.filter { it.isNotBlank() }.distinct().sorted(),
            existingProducts = state.products,
            warehouses = state.warehouses.filter { it.branchId == (editingProduct?.branchId ?: state.activeBranch?.id) },
            pendingStagedPath = pendingStagedPath,
            pendingImageError = pendingJob?.lastErrorMessage?.takeIf { it.isNotBlank() },
            onStageImage = { uri, previousPath -> viewModel.stageCatalogImage(uri, previousPath) },
            onDiscardStagedImage = viewModel::discardStagedCatalogImage,
            onVerifyRemoteImage = { url, path -> viewModel.verifyExistingCatalogImage(url, path) },
            onSaveProductWithImage = { prod, imgState, queuePending, useCompactInline, onProgress ->
                viewModel.saveProductWithImageLifecycle(
                    product = prod,
                    imageState = imgState,
                    previousImageUrl = seedProduct?.imageUrl.orEmpty(),
                    previousUpdatedEpochMs = seedProduct?.imageUpdatedEpochMs ?: 0L,
                    queuePendingOnUploadFailure = queuePending,
                    useCompactInlineFallback = useCompactInline,
                    onUploadProgress = onProgress
                )
            },
            onDismiss = {
                showAddProduct = false
                editingProduct = null
                prefillDraft = null
            }
        )
    }

    if (showBulkPriceDialog) {
        val targets = state.products.filter { product ->
            !product.isService && product.isActive &&
                (selectedCategory == "ALL" || product.category.equals(selectedCategory, ignoreCase = true)) &&
                (selectedUnit == "ALL" || product.unit.equals(selectedUnit, ignoreCase = true)) &&
                (search.isBlank() || product.name.contains(search, true) || product.sku.contains(search, true) || product.barcode.contains(search, true))
        }
        val percent = bulkPricePercent.trim().replace(',', '.').toDoubleOrNull()
        val validPercent = percent != null && percent.isFinite() && percent in -99.0..500.0
        AlertDialog(
            onDismissRequest = { showBulkPriceDialog = false },
            title = { Text(if (state.language == "sw") "Marekebisho ya bei kwa pamoja" else "Bulk price adjustment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (state.language == "sw")
                            "Bidhaa hai ${targets.size} zitakazolingana na kichujio cha sasa zitabadilishwa. Tumia thamani hasi kupunguza bei."
                        else
                            "${targets.size} active products matching the current search/category/unit filters will be updated. Use a negative value to reduce prices."
                    )
                    OutlinedTextField(
                        value = bulkPricePercent,
                        onValueChange = { bulkPricePercent = it.filter { ch -> ch.isDigit() || ch == '-' || ch == '.' || ch == ',' } },
                        label = { Text(if (state.language == "sw") "Mabadiliko (%)" else "Price change (%)") },
                        supportingText = { Text("Allowed: -99% to +500%. Selling, wholesale and existing MRP prices are adjusted.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = !validPercent,
                        modifier = Modifier.fillMaxWidth().testTag("bulk_price_percent_input")
                    )
                    Text(
                        if (validPercent) "Preview: ${if (percent!! > 0) "+" else ""}${String.format(java.util.Locale.US, "%.2f", percent)}% • ${targets.size} products"
                        else "Enter a valid percentage from -99 to +500.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (validPercent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = validPercent && targets.isNotEmpty(),
                    onClick = {
                        viewModel.bulkAdjustProductPrices(targets, percent!!)
                        showBulkPriceDialog = false
                    },
                    modifier = Modifier.testTag("confirm_bulk_price_update")
                ) { Text(if (state.language == "sw") "Tekeleza" else "Apply update") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkPriceDialog = false }) { Text(if (state.language == "sw") "Ghairi" else "Cancel") }
            }
        )
    }

    if (showBulkCategoryDialog) {
        val targets = state.products.filter { product ->
            !product.isService && product.isActive &&
                (selectedCategory == "ALL" || product.category.equals(selectedCategory, ignoreCase = true)) &&
                (selectedUnit == "ALL" || product.unit.equals(selectedUnit, ignoreCase = true)) &&
                (search.isBlank() || product.name.contains(search, true) || product.sku.contains(search, true) || product.barcode.contains(search, true))
        }
        val normalizedCategory = bulkCategoryName.trim().replace(Regex("\\s+"), " ")
        val validCategory = normalizedCategory.isNotBlank() && normalizedCategory.length <= 80
        AlertDialog(
            onDismissRequest = { showBulkCategoryDialog = false },
            title = { Text(if (state.language == "sw") "Badili kundi la bidhaa" else "Bulk category assignment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (state.language == "sw")
                            "Bidhaa hai ${targets.size} zenye vichujio vya sasa zitahamishwa kwenda kundi jipya."
                        else
                            "${targets.size} active products matching the current filters will be assigned to the new category."
                    )
                    OutlinedTextField(
                        value = bulkCategoryName,
                        onValueChange = { bulkCategoryName = it.take(100) },
                        label = { Text(if (state.language == "sw") "Jina la kundi" else "New category name") },
                        supportingText = { Text("1–80 characters. Existing category names can be reused.") },
                        singleLine = true,
                        isError = !validCategory,
                        modifier = Modifier.fillMaxWidth().testTag("bulk_category_name_input")
                    )
                    if (targets.isNotEmpty()) {
                        Text("Preview: ${targets.take(3).joinToString { it.name }}${if (targets.size > 3) " + ${targets.size - 3} more" else ""}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = validCategory && targets.isNotEmpty(),
                    onClick = {
                        viewModel.bulkAssignProductCategory(targets, normalizedCategory)
                        showBulkCategoryDialog = false
                    },
                    modifier = Modifier.testTag("confirm_bulk_category_update")
                ) { Text(if (state.language == "sw") "Tekeleza" else "Apply category") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkCategoryDialog = false }) { Text(if (state.language == "sw") "Ghairi" else "Cancel") }
            }
        )
    }

    if (showBulkStockAlertDialog) {
        val targets = state.products.filter { product ->
            product.isActive &&
                (selectedCategory == "ALL" || product.category.equals(selectedCategory, ignoreCase = true)) &&
                (selectedUnit == "ALL" || product.unit.equals(selectedUnit, ignoreCase = true)) &&
                (search.isBlank() || product.name.contains(search, true) || product.sku.contains(search, true) || product.barcode.contains(search, true))
        }
        val threshold = bulkMinimumStock.toLongOrNull()
        val validThreshold = threshold != null && threshold in 0L..1_000_000_000L
        AlertDialog(
            onDismissRequest = { showBulkStockAlertDialog = false },
            title = { Text(if (state.language == "sw") "Kiwango cha tahadhari ya stoo" else "Bulk low-stock threshold") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (state.language == "sw")
                            "Bidhaa hai ${targets.size} zitapewa kiwango kimoja cha tahadhari. Kiasi cha sasa cha stoo hakitabadilishwa."
                        else
                            "${targets.size} active products will receive the same low-stock threshold. Current stock quantities will not change."
                    )
                    OutlinedTextField(
                        value = bulkMinimumStock,
                        onValueChange = { bulkMinimumStock = it.filter { ch -> ch.isDigit() }.take(10) },
                        label = { Text(if (state.language == "sw") "Kiwango cha chini" else "Minimum stock quantity") },
                        supportingText = { Text("Allowed: 0–1,000,000,000 units.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = !validThreshold,
                        modifier = Modifier.fillMaxWidth().testTag("bulk_minimum_stock_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = validThreshold && targets.isNotEmpty(),
                    onClick = {
                        viewModel.bulkSetMinimumStockLevel(targets, threshold!!)
                        showBulkStockAlertDialog = false
                    },
                    modifier = Modifier.testTag("confirm_bulk_stock_alert_update")
                ) { Text(if (state.language == "sw") "Tekeleza" else "Apply threshold") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkStockAlertDialog = false }) { Text(if (state.language == "sw") "Ghairi" else "Cancel") }
            }
        )
    }

    if (showBarcodeBatchDialog) {
        val biz = state.activeBusiness ?: Business(name = "Universal POS")
        val lowProducts = remember(state.products) { state.products.filter { !it.isService && it.isActive && it.stockQty <= it.minStockLevel } }
        val chosenProducts = when (stickerScope) {
            "LOW" -> lowProducts
            "SINGLE" -> listOfNotNull(singleStickerProduct ?: state.products.firstOrNull { !it.isService })
            else -> state.products.filter { !it.isService && it.isActive }.take(30)
        }
        AlertDialog(
            onDismissRequest = { showBarcodeBatchDialog = false },
            title = { Text("Barcode & Price Sticker Batch") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select items & copies to print or export as A4 sticker sheet PDF:", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = stickerScope == "ALL", onClick = { stickerScope = "ALL" }, label = { Text("All Active (${state.products.count { !it.isService && it.isActive }})") })
                        FilterChip(selected = stickerScope == "LOW", onClick = { stickerScope = "LOW" }, label = { Text("Low Stock (${lowProducts.size})") })
                        FilterChip(selected = stickerScope == "SINGLE", onClick = { stickerScope = "SINGLE" }, label = { Text("Single SKU") })
                    }
                    if (stickerScope == "SINGLE" && state.products.any { !it.isService }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.products.filterNot { it.isService }.take(8).forEach { prod ->
                                val activeSingle = (singleStickerProduct ?: state.products.firstOrNull { !it.isService })?.id == prod.id
                                FilterChip(selected = activeSingle, onClick = { singleStickerProduct = prod }, label = { Text(prod.name.take(18)) })
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Copies per SKU:", style = MaterialTheme.typography.labelMedium)
                        listOf(1, 2, 5, 10).forEach { c ->
                            FilterChip(selected = stickerCopies == c, onClick = { stickerCopies = c }, label = { Text("${c}x") })
                        }
                    }
                    Text("${chosenProducts.size * stickerCopies} stickers queued", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        enabled = chosenProducts.isNotEmpty(),
                        onClick = {
                            showBarcodeBatchDialog = false
                            exportStickersPdfLauncher.launch("universal_pos_barcode_stickers.pdf")
                        }
                    ) { Text("Save PDF") }
                    Button(
                        enabled = chosenProducts.isNotEmpty(),
                        onClick = {
                            ReceiptAndExportHelper.printBarcodeLabels(context, biz, chosenProducts, copiesEach = stickerCopies)
                            showBarcodeBatchDialog = false
                        }
                    ) { Text("Print Labels") }
                }
            },
            dismissButton = { TextButton(onClick = { showBarcodeBatchDialog = false }) { Text("Cancel") } }
        )
    }

    adjustTarget?.let { prod ->
        var type by remember { mutableStateOf("ADJUSTMENT") }
        var qtyStr by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjustTarget = null },
            title = {
                Text(
                    if (state.language == "sw") "Ongeza au rekebisha stoo: ${prod.name}"
                    else "Add or adjust stock: ${prod.name}"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf("ADJUSTMENT", "STOCK_COUNT", "DAMAGED", "EXPIRED").forEach { t ->
                            val label = when (t) {
                                "ADJUSTMENT" -> if (state.language == "sw") "Ongeza/Punguza" else "Adjust"
                                "STOCK_COUNT" -> if (state.language == "sw") "Hesabu stoo" else "Stock count"
                                "DAMAGED" -> if (state.language == "sw") "Iliharibika" else "Damaged"
                                else -> if (state.language == "sw") "Muda umeisha" else "Expired"
                            }
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    if (type == "ADJUSTMENT") {
                        Text(
                            if (state.language == "sw") "Kuongeza stoo, andika idadi uliyopokea kama namba chanya. Sababu ya marekebisho inahitajika."
                            else "To restock, enter the quantity received as a positive number. A reason is required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it },
                        label = {
                            Text(
                                if (type == "DAMAGED" || type == "EXPIRED") {
                                    if (state.language == "sw") "Idadi iliyopotea (mf. 2)" else "Quantity lost (e.g. 2)"
                                } else {
                                    if (state.language == "sw") "Mabadiliko: ongeza au punguza" else "Change: add or subtract"
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (state.language == "sw") "Sababu ya marekebisho (inahitajika)" else "Reason (required)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = (qtyStr.toLongOrNull() ?: 0L) != 0L && reason.trim().length >= 2,
                    onClick = {
                        val raw = qtyStr.toLongOrNull() ?: 0L
                        val delta = if ((type == "DAMAGED" || type == "EXPIRED") && raw > 0) -raw else raw
                        viewModel.adjustStock(prod.id, type, delta, reason.trim())
                        adjustTarget = null
                    }
                ) { Text(if (state.language == "sw") "Hifadhi" else "Save") }
            },
            dismissButton = { TextButton(onClick = { adjustTarget = null }) { Text(if (state.language == "sw") "Ghairi" else "Cancel") } }
        )
    }

    transferTarget?.let { prod ->
        val otherBranches = state.branches.filter { it.id != prod.branchId }
        var selectedBranchId by remember { mutableStateOf(otherBranches.firstOrNull()?.id ?: "") }
        var qtyStr by remember { mutableStateOf("1") }
        var reason by remember { mutableStateOf("Branch restock") }
        var trackedRequestMode by remember { mutableStateOf(true) }
        val targetMatchId = remember(state.products, prod.sku, selectedBranchId) {
            state.products.firstOrNull {
                !it.isService &&
                    it.branchId == selectedBranchId &&
                    it.sku.equals(prod.sku, ignoreCase = true)
            }?.id.orEmpty()
        }
        AlertDialog(
            onDismissRequest = { transferTarget = null },
            title = { Text("Transfer ${prod.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Available: ${formatQuantity(prod.stockQty)} ${prod.unit}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = trackedRequestMode,
                            onClick = { trackedRequestMode = true },
                            modifier = Modifier.testTag("product_transfer_mode_tracked"),
                            label = { Text("Tracked Request") }
                        )
                        FilterChip(
                            selected = !trackedRequestMode,
                            onClick = { trackedRequestMode = false },
                            modifier = Modifier.testTag("product_transfer_mode_instant"),
                            label = { Text("Instant Move") }
                        )
                    }
                    otherBranches.forEach { br ->
                        FilterChip(
                            selected = selectedBranchId == br.id,
                            onClick = { selectedBranchId = br.id },
                            modifier = Modifier.testTag("product_transfer_branch_${br.id}"),
                            label = { Text(br.name) }
                        )
                    }
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_transfer_qty_input")
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Transfer Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_transfer_reason_input")
                    )
                }
            },
            confirmButton = {
                val parsedQty = qtyStr.toLongOrNull() ?: 0L
                Button(
                    enabled = selectedBranchId.isNotBlank() && parsedQty > 0L,
                    modifier = Modifier.testTag("product_transfer_confirm_button"),
                    onClick = {
                        if (trackedRequestMode) {
                            viewModel.createStockTransferRequest(
                                sourceBranchId = prod.branchId,
                                targetBranchId = selectedBranchId,
                                lines = listOf(
                                    StockTransferLine(
                                        sourceProductId = prod.id,
                                        targetProductId = targetMatchId,
                                        sku = prod.sku,
                                        productName = prod.name,
                                        unit = prod.unit,
                                        requestedQty = parsedQty,
                                        unitCostMinor = prod.purchasePriceMinor
                                    )
                                ),
                                reason = reason.ifBlank { "Branch restock" }
                            )
                        } else {
                            viewModel.transferStock(prod, selectedBranchId, parsedQty, reason)
                        }
                        transferTarget = null
                    }
                ) { Text(if (trackedRequestMode) "Submit Request" else "Transfer Now") }
            },
            dismissButton = { TextButton(onClick = { transferTarget = null }) { Text("Cancel") } }
        )
    }

    if (showSearchScanner) {
        BarcodeScannerDialog(
            title = "Find Product by Barcode / QR",
            products = state.products.filterNot { it.isService },
            currency = currency,
            onBarcodeDetected = { code ->
                search = ScannedCodeParser.parse(code).primaryLookupCode
                showSearchScanner = false
            },
            onScanResult = { result ->
                search = result.parsedCode.primaryLookupCode
                showSearchScanner = false
            },
            onDismiss = { showSearchScanner = false }
        )
    }

    if (showScanAndLoadScanner) {
        BarcodeScannerDialog(
            title = "Scan Barcode / QR to Load Product",
            products = state.products.filterNot { it.isService },
            currency = currency,
            onBarcodeDetected = { code ->
                showScanAndLoadScanner = false
                val matched = viewModel.findProductByScannedCode(code)
                if (matched != null) {
                    editingProduct = matched
                    viewModel.notify("Loaded ${matched.name} for editing")
                } else {
                    val parsed = ScannedCodeParser.parse(code)
                    prefillDraft = Product(
                        branchId = state.activeBranch?.id ?: "",
                        name = parsed.name,
                        sku = parsed.sku.ifBlank { "SKU-${(1000..9999).random()}" },
                        barcode = parsed.barcode.ifBlank { parsed.sku }.ifBlank { code.trim() },
                        category = parsed.category.ifBlank { "General" },
                        brand = parsed.brand,
                        unit = parsed.unit.ifBlank { "Pcs" },
                        purchasePriceMinor = parsed.purchasePriceMinor ?: 0L,
                        sellingPriceMinor = parsed.sellingPriceMinor ?: 0L,
                        wholesalePriceMinor = parsed.sellingPriceMinor ?: 0L,
                        stockQty = parsed.stockQty ?: 0L,
                        batchNumber = parsed.batchNumber,
                        expiryDateIso = parsed.expiryDateIso,
                        serialNumber = parsed.serialNumber
                    )
                    viewModel.notify(
                        if (parsed.name.isNotBlank()) "Loaded QR data for ${parsed.name}"
                        else "Pre-filled barcode ${parsed.primaryLookupCode}"
                    )
                }
            },
            onScanResult = { result ->
                showScanAndLoadScanner = false
                val matched = result.matchedProduct ?: viewModel.findProductByScannedCode(result.rawValue)
                if (matched != null) {
                    editingProduct = matched
                    viewModel.notify("Loaded ${matched.name} for editing")
                } else {
                    val parsed = result.parsedCode
                    prefillDraft = Product(
                        branchId = state.activeBranch?.id ?: "",
                        name = parsed.name,
                        sku = parsed.sku.ifBlank { "SKU-${(1000..9999).random()}" },
                        barcode = parsed.barcode.ifBlank { parsed.sku }.ifBlank { result.rawValue.trim() },
                        category = parsed.category.ifBlank { "General" },
                        brand = parsed.brand,
                        unit = parsed.unit.ifBlank { "Pcs" },
                        purchasePriceMinor = parsed.purchasePriceMinor ?: 0L,
                        sellingPriceMinor = parsed.sellingPriceMinor ?: 0L,
                        wholesalePriceMinor = parsed.sellingPriceMinor ?: 0L,
                        stockQty = parsed.stockQty ?: 0L,
                        batchNumber = parsed.batchNumber,
                        expiryDateIso = parsed.expiryDateIso,
                        serialNumber = parsed.serialNumber
                    )
                    viewModel.notify(
                        if (parsed.name.isNotBlank()) "Loaded QR data for ${parsed.name}"
                        else "Pre-filled barcode ${parsed.primaryLookupCode}"
                    )
                }
            },
            onDismiss = { showScanAndLoadScanner = false }
        )
    }

    qrPreviewProduct?.let { prod ->
        ProductQrPreviewDialog(
            product = prod,
            business = state.activeBusiness,
            currency = currency,
            onDismiss = { qrPreviewProduct = null }
        )
    }

    if (importPreview != null) {
        val preview = importPreview!!
        AlertDialog(
            onDismissRequest = {
                importPreview = null
                pendingImportProducts = emptyList()
            },
            title = { Text(if (state.language == "sw") "Hakiki kabla ya kuingiza bidhaa" else "Review product import") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("product_import_preview"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (state.language == "sw")
                            "Jumla: ${preview.totalRows} • Zimekubaliwa: ${preview.accepted.size} • Zimekataliwa: ${preview.rejected.size}"
                        else "Rows: ${preview.totalRows} • Ready: ${preview.accepted.size} • Rejected: ${preview.rejected.size}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        if (state.language == "sw") "Hakiki hii haijahifadhi bidhaa bado. Unaweza kughairi au kuendelea na zilizo tayari." else "Nothing has been saved yet. Cancel or continue with the rows that passed validation.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (preview.accepted.isNotEmpty()) {
                        Text(if (state.language == "sw") "Mifano ya bidhaa zitakazoingizwa" else "Ready to import", style = MaterialTheme.typography.titleSmall)
                        preview.accepted.take(8).forEach { product ->
                            Text("• ${product.name}  |  SKU: ${product.sku}  |  ${product.category}")
                        }
                        if (preview.accepted.size > 8) Text("…and ${preview.accepted.size - 8} more ready rows")
                    }
                    if (preview.rejected.isNotEmpty()) {
                        HorizontalDivider()
                        Text(if (state.language == "sw") "Safu zilizokataliwa" else "Rejected rows", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                        preview.rejected.take(12).forEach { rejected ->
                            Text(
                                "Row ${rejected.rowNumber}: ${rejected.product.name.ifBlank { "(unnamed)" }} — ${rejected.reasons.joinToString { it.name }}",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (preview.rejected.size > 12) Text("…and ${preview.rejected.size - 12} more rejected rows")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = preview.accepted.isNotEmpty(),
                    modifier = Modifier.testTag("confirm_product_import"),
                    onClick = {
                        viewModel.importProducts(pendingImportProducts)
                        importPreview = null
                        pendingImportProducts = emptyList()
                    }
                ) { Text(if (state.language == "sw") "Ingiza zilizokubaliwa (${preview.accepted.size})" else "Import ready rows (${preview.accepted.size})") }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.testTag("cancel_product_import"),
                    onClick = {
                        importPreview = null
                        pendingImportProducts = emptyList()
                    }
                ) { Text(if (state.language == "sw") "Ghairi" else "Cancel") }
            }
        )
    }

    if (showStockCountDialog) {
        InventoryStocktakeDialog(
            products = state.products.filter { !it.isService && it.branchId == state.activeBranch?.id },
            warehouses = branchWarehouses,
            branchId = state.activeBranch?.id.orEmpty(),
            isSwahili = state.language == "sw",
            onDismiss = { showStockCountDialog = false },
            onSubmit = { scheduledDateIso, warehouseId, reason, lines ->
                viewModel.suite.scheduleInventoryStocktake(
                    branchId = state.activeBranch?.id.orEmpty(),
                    warehouseId = warehouseId,
                    scheduledDateIso = scheduledDateIso,
                    reason = reason,
                    lines = lines
                )
                showStockCountDialog = false
            }
        )
    }

    if (showWarehouseManagementDialog && state.activeBranch != null) {
        WarehouseManagementDialog(
            warehouses = branchWarehouses,
            branchId = state.activeBranch.id,
            isSwahili = state.language == "sw",
            onDismiss = { showWarehouseManagementDialog = false },
            onSave = { warehouseId, name, location, makeDefault ->
                val branchId = state.activeBranch.id
                if (warehouseId == null) viewModel.createWarehouse(branchId, name, location, makeDefault)
                else viewModel.updateWarehouse(warehouseId, branchId, name, location, makeDefault)
                showWarehouseManagementDialog = false
            }
        )
    }

    warehouseTransferTarget?.let { product ->
        WarehouseTransferDialog(
            product = product,
            warehouses = state.warehouses,
            isSwahili = state.language == "sw",
            onDismiss = { warehouseTransferTarget = null },
            onTransfer = { targetWarehouseId, quantity, reason ->
                viewModel.transferWarehouseStock(product, targetWarehouseId, quantity, reason)
                warehouseTransferTarget = null
            }
        )
    }
}

@Composable
private fun StockCountDialog(
    products: List<Product>,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (List<StockCountLineInput>, String) -> Unit
) {
    val countedMap = remember(products) {
        mutableStateMapOf<String, String>().apply {
            products.forEach { put(it.id, it.stockQty.toString()) }
        }
    }
    var reason by remember { mutableStateOf("Cycle physical stock count") }
    val changedLines = remember(countedMap.toMap(), products) {
        products.mapNotNull { prod ->
            val entered = countedMap[prod.id]?.toLongOrNull() ?: prod.stockQty
            if (entered != prod.stockQty) StockCountLineInput(prod.id, entered) else null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Hesabu Halisi ya Stoo" else "Physical Stock Count (${changedLines.size} changes)") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Audit Reason*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider()
                products.take(30).forEach { prod ->
                    val entered = countedMap[prod.id]?.toLongOrNull() ?: prod.stockQty
                    val diff = entered - prod.stockQty
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(prod.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Book: ${prod.stockQty} • Diff: ${if (diff > 0) "+$diff" else "$diff"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (diff == 0L) LocalPosColors.current.mutedText else if (diff > 0) LocalPosColors.current.success else LocalPosColors.current.danger
                            )
                        }
                        OutlinedTextField(
                            value = countedMap[prod.id] ?: prod.stockQty.toString(),
                            onValueChange = { raw -> countedMap[prod.id] = raw.filter { it.isDigit() } },
                            label = { Text("Counted") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.width(104.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = changedLines.isNotEmpty() && reason.trim().length >= 2,
                modifier = Modifier.testTag("confirm_stock_count_button"),
                onClick = { onSubmit(changedLines, reason.trim()) }
            ) {
                Text(if (isSwahili) "Sahihisha Stoo (${changedLines.size})" else "Reconcile (${changedLines.size})")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ProductQrPreviewDialog(
    product: Product,
    business: Business?,
    currency: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val posColors = LocalPosColors.current
    val payload = remember(product, currency) {
        CommerceIdentityEngine.buildProductProvenancePayload(product, currency)
    }
    val upi = remember(product) {
        CommerceIdentityEngine.generateUpiCode("PRD", product.businessId, product.id.ifBlank { product.sku })
    }
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${product.name} QR Label") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QrMatrixCanvas(
                    content = payload,
                    sizeDp = 156.dp,
                    showBrandLogo = business?.showLogoOnQr == true,
                    logoBase64 = business?.logoBase64.orEmpty(),
                    modifier = Modifier.testTag("product_qr_preview_canvas")
                )
                Text(
                    text = "SKU: ${product.sku} • ${MoneyFormatter.format(product.sellingPriceMinor, currency)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "UPI: $upi",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.accentBlue
                )
                Text(
                    text = payload,
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = posColors.mutedText
                )
                if (copied) {
                    Text("QR payload copied to clipboard", style = MaterialTheme.typography.labelSmall, color = posColors.success)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        ReceiptAndExportHelper.printBarcodeLabels(
                            context = context,
                            business = business ?: Business(name = "Universal POS"),
                            products = listOf(product),
                            copiesEach = 4
                        )
                    }
                ) { Text("Print Sticker") }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(payload))
                        copied = true
                    }
                ) { Text("Copy QR Data") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ProductEditorDialog(
    existing: Product?,
    prefillDraft: Product? = null,
    initialItemType: String = "PRODUCT",
    branchId: String,
    businessId: String,
    currency: String,
    isSwahili: Boolean = false,
    defaultTaxBps: Long,
    pharmacyEnabled: Boolean,
    industryProfiles: Set<IndustryProfile>,
    businessCategory: String,
    categoryOptions: List<String>,
    unitOptions: List<String>,
    existingProducts: List<Product>,
    warehouses: List<Warehouse>,
    pendingStagedPath: String = "",
    pendingImageError: String? = null,
    onStageImage: suspend (Uri, String?) -> Result<StagedCatalogImage>,
    onDiscardStagedImage: (String?) -> Unit = {},
    onVerifyRemoteImage: suspend (String, String) -> Result<Boolean> = { _, _ -> Result.success(true) },
    onSaveProductWithImage: suspend (Product, ProductImageState, Boolean, Boolean, (Float) -> Unit) -> Result<CatalogImageSaveOutcome>,
    onDismiss: () -> Unit
) {
    val seed = existing ?: prefillDraft
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val initialImageState = remember(seed?.id, seed?.imageUrl, seed?.imageStoragePath, seed?.imageStatus) {
        val url = seed?.imageUrl.orEmpty().trim()
        if (url.isNotBlank()) {
            val resolvedPath = seed?.imageStoragePath.orEmpty().ifBlank {
                CatalogImageStoragePath.extractStoragePathFromUrl(url).orEmpty()
            }
            ProductImageState.ExistingImage(
                imageUrl = url,
                storagePath = resolvedPath,
                updatedEpochMs = seed?.imageUpdatedEpochMs ?: 0L,
                isMissingRemote = seed?.imageStatus == CatalogImageSyncStatus.MISSING_REMOTE.name
            )
        } else {
            ProductImageState.NoImage
        }
    }
    var imageState by remember(seed?.id) { mutableStateOf(initialImageState) }
    var isStagingImage by remember(seed?.id) { mutableStateOf(false) }
    var isVerifyingRemote by remember(seed?.id) { mutableStateOf(false) }
    var uploadProgress by remember(seed?.id) { mutableStateOf<Float?>(null) }
    var imageDiagnostic by remember(seed?.id) {
        mutableStateOf<CatalogImageDiagnostic?>(
            pendingImageError?.let {
                CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_FAILED,
                    userMessage = it,
                    stage = "pending_sync_job",
                    retryable = true
                )
            }
        )
    }
    var isSaving by remember { mutableStateOf(false) }

    // Proactively verify existing cloud image availability without blocking edits or form submission.
    LaunchedEffect(seed?.id, seed?.imageUrl, seed?.imageStoragePath) {
        val current = imageState as? ProductImageState.ExistingImage ?: return@LaunchedEffect
        val target = current.storagePath.ifBlank { current.imageUrl }
        if (target.isBlank() || target.startsWith("data:image/", ignoreCase = true)) return@LaunchedEffect
        isVerifyingRemote = true
        val verifyRes = onVerifyRemoteImage(current.imageUrl, current.storagePath)
        isVerifyingRemote = false
        verifyRes.onSuccess { exists ->
            val latest = imageState
            if (latest is ProductImageState.ExistingImage && latest.imageUrl == current.imageUrl) {
                if (!exists) {
                    imageState = latest.copy(isMissingRemote = true)
                } else if (latest.isMissingRemote) {
                    imageState = latest.copy(isMissingRemote = false)
                }
            }
        }.onFailure { err ->
            if (CatalogImageUtils.isRemoteObjectMissingError(err)) {
                val latest = imageState
                if (latest is ProductImageState.ExistingImage && latest.imageUrl == current.imageUrl) {
                    imageState = latest.copy(isMissingRemote = true)
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val prevStaged = (imageState as? ProductImageState.NewImageSelected)?.stagedImage?.stagedFilePath
            coroutineScope.launch {
                isStagingImage = true
                imageDiagnostic = null
                val stageRes = onStageImage(uri, prevStaged)
                isStagingImage = false
                stageRes.onSuccess { staged ->
                    imageState = ProductImageState.NewImageSelected(staged)
                    imageDiagnostic = null
                }.onFailure { err ->
                    val diag = (err as? CatalogImageDiagnosticException)?.diagnostic
                        ?: CatalogImageDiagnostic(
                            errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                            userMessage = err.message ?: "Unable to read selected image.",
                            stage = "image_staging",
                            retryable = false
                        )
                    imageDiagnostic = diag
                }
            }
        }
    }
    fun minorToInputOrBlank(minor: Long?): String =
        minor?.takeIf { it > 0L }?.let { MoneyFormatter.minorToPlainInput(it, currency) } ?: ""

    var name by remember { mutableStateOf(seed?.name ?: "") }
    var itemType by remember { mutableStateOf(seed?.itemType?.takeIf { it == "SERVICE" || it == "PRODUCT" } ?: initialItemType) }
    var description by remember { mutableStateOf(seed?.description ?: "") }
    var serviceUnit by remember { mutableStateOf(seed?.unit?.takeIf { it.isNotBlank() } ?: "Job") }
    var serviceSearchQuery by remember(seed?.id) {
        mutableStateOf(seed?.takeIf { it.isService }?.name.orEmpty())
    }
    var serviceCategoryFilter by remember(seed?.id) {
        mutableStateOf(if (isSwahili) "Aina zote" else "All types")
    }
    var servicePresetMenuExpanded by remember { mutableStateOf(false) }
    var serviceCategoryMenuExpanded by remember { mutableStateOf(false) }
    var sku by remember { mutableStateOf(seed?.sku?.takeIf { it.isNotBlank() } ?: "SKU-${(1000..9999).random()}") }
    var barcode by remember { mutableStateOf(seed?.barcode ?: "") }
    var hsnCode by remember { mutableStateOf(seed?.hsnCode ?: "") }
    var mrpPrice by remember { mutableStateOf(minorToInputOrBlank(seed?.mrpMinor)) }
    var category by remember { mutableStateOf(seed?.category?.takeIf { it.isNotBlank() } ?: "General") }
    var brand by remember { mutableStateOf(seed?.brand ?: "") }
    var unit by remember { mutableStateOf(seed?.unit?.takeIf { it.isNotBlank() } ?: "Pcs") }
    var costEntryMode by remember { mutableStateOf(CostEntryMode.UNIT_COST) }
    var buyPrice by remember { mutableStateOf(minorToInputOrBlank(seed?.purchasePriceMinor)) }
    var sellPrice by remember { mutableStateOf(minorToInputOrBlank(seed?.sellingPriceMinor)) }
    var taxKind by remember { mutableStateOf(seed?.taxCalculationType?.takeIf { it == "FIXED_AMOUNT" } ?: "PERCENTAGE") }
    var percentageTaxText by remember { mutableStateOf(String.format(java.util.Locale.US, "%.2f", (seed?.taxRateBps ?: defaultTaxBps).coerceAtLeast(0L) / 100.0)) }
    var fixedTaxText by remember { mutableStateOf(minorToInputOrBlank(seed?.fixedTaxMinorPerUnit)) }
    var wholesalePrice by remember { mutableStateOf(minorToInputOrBlank(seed?.wholesalePriceMinor)) }
    var stockQty by remember { mutableStateOf(seed?.stockQty?.toString() ?: "0") }
    val defaultWarehouseId = remember(warehouses) { warehouses.firstOrNull { it.isDefault }?.id ?: warehouses.firstOrNull()?.id.orEmpty() }
    var selectedWarehouseId by remember(seed?.id, warehouses) {
        mutableStateOf(seed?.warehouseId?.takeIf { id -> warehouses.any { it.id == id } } ?: defaultWarehouseId)
    }
    var minStock by remember { mutableStateOf(seed?.minStockLevel?.takeIf { it > 0L }?.toString() ?: "5") }
    var batch by remember { mutableStateOf(seed?.batchNumber ?: "") }
    var expiry by remember { mutableStateOf(seed?.expiryDateIso ?: "") }
    var requiresRx by remember { mutableStateOf(seed?.requiresPrescription ?: false) }
    var manufacturer by remember { mutableStateOf(seed?.manufacturer ?: "") }
    var regRef by remember { mutableStateOf(seed?.registrationRef ?: "") }
    var sizeAttr by remember { mutableStateOf(seed?.size ?: "") }
    var colorAttr by remember { mutableStateOf(seed?.color ?: "") }
    var weightAttr by remember { mutableStateOf(seed?.weightOrMeasure ?: "") }
    var warrantyMonths by remember { mutableStateOf(seed?.warrantyMonths?.takeIf { it > 0L }?.toString() ?: "") }
    var showAdvancedDetails by remember(seed?.id) {
        mutableStateOf(
            seed?.let {
                it.hsnCode.isNotBlank() || it.mrpMinor > 0L || it.batchNumber.isNotBlank() ||
                    it.expiryDateIso.isNotBlank() || it.size.isNotBlank() || it.color.isNotBlank() ||
                    it.weightOrMeasure.isNotBlank() || it.warrantyMonths > 0L
            } ?: false
        )
    }
    val normalizedSku = sku.trim()
    val normalizedBarcode = barcode.trim()
    val duplicateSku = normalizedSku.isNotBlank() && existingProducts.any {
        it.id != seed?.id && it.branchId == branchId && it.sku.trim().equals(normalizedSku, ignoreCase = true) &&
            (warehouses.isEmpty() || it.warehouseId == selectedWarehouseId || (it.warehouseId.isBlank() && selectedWarehouseId == defaultWarehouseId))
    }
    val duplicateBarcode = normalizedBarcode.isNotBlank() && existingProducts.any {
        it.id != seed?.id && it.branchId == branchId && it.barcode.trim().equals(normalizedBarcode, ignoreCase = true) &&
            (warehouses.isEmpty() || it.warehouseId == selectedWarehouseId || (it.warehouseId.isBlank() && selectedWarehouseId == defaultWarehouseId))
    }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    val launchProductBarcodeScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showBarcodeScanner = true }
    )

    val validExpiry = expiry.isBlank() || runCatching { LocalDate.parse(expiry.trim()) }.isSuccess

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            title = "Scan Barcode / QR to Auto-Fill",
            currency = currency,
            onBarcodeDetected = { code ->
                val parsed = ScannedCodeParser.parse(code)
                barcode = parsed.barcode.ifBlank { parsed.sku }.ifBlank { code.trim() }
                if (parsed.name.isNotBlank() && name.isBlank()) name = parsed.name
                if (parsed.sku.isNotBlank() && (sku.startsWith("SKU-") || sku.isBlank())) sku = parsed.sku
                if (parsed.sellingPriceMinor != null && sellPrice.isBlank()) sellPrice = parsed.sellingPriceMinor.toString()
                if (parsed.purchasePriceMinor != null && buyPrice.isBlank()) buyPrice = parsed.purchasePriceMinor.toString()
                if (parsed.category.isNotBlank()) category = parsed.category
                if (parsed.brand.isNotBlank()) brand = parsed.brand
                if (parsed.unit.isNotBlank()) unit = parsed.unit
                if (parsed.batchNumber.isNotBlank() && batch.isBlank()) batch = parsed.batchNumber
                if (parsed.expiryDateIso.isNotBlank() && expiry.isBlank()) expiry = parsed.expiryDateIso
                if (parsed.stockQty != null && existing == null) stockQty = parsed.stockQty.toString()
                showBarcodeScanner = false
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    AlertDialog(
        onDismissRequest = {
            if (!isSaving) {
                val stagedToCleanup = (imageState as? ProductImageState.NewImageSelected)?.stagedImage?.stagedFilePath
                onDiscardStagedImage(stagedToCleanup)
                onDismiss()
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Text(if (itemType == "SERVICE") { if (existing == null) "Add Service" else "Edit Service" } else { if (existing == null) "Add Product" else "Edit Product" })
            }
        },
        text = {
            val buildDraftProduct: () -> Product = {
                val sell = MoneyFormatter.parseInputToMinor(sellPrice, currency)
                val qty = (existing?.stockQty ?: stockQty.toLongOrNull() ?: 0L).coerceAtLeast(0L)
                val buy = PurchaseCostCalculator.resolveUnitCostMinor(
                    enteredAmountMinor = MoneyFormatter.parseInputToMinor(buyPrice, currency),
                    quantity = qty,
                    mode = costEntryMode
                )
                val whole = if (wholesalePrice.isBlank()) sell else MoneyFormatter.parseInputToMinor(wholesalePrice, currency)
                (seed ?: Product()).copy(
                    itemType = itemType,
                    description = description.trim(),
                    branchId = existing?.branchId?.ifBlank { branchId } ?: branchId,
                    warehouseId = if (itemType == "SERVICE") "" else selectedWarehouseId,
                    name = name.trim(),
                    sku = sku.trim(),
                    barcode = barcode.trim(),
                    hsnCode = hsnCode.trim(),
                    mrpMinor = MoneyFormatter.parseInputToMinor(mrpPrice, currency).coerceAtLeast(0L),
                    category = category.trim().ifBlank { "General" },
                    brand = brand.trim(),
                    unit = if (itemType == "SERVICE") {
                        val normalized = BusinessServiceCatalog.normalizeServiceUnit(serviceUnit, industryProfiles)
                        if (normalized == "Service" && serviceUnit.isNotBlank()) {
                            serviceUnit.trim().take(40)
                        } else normalized
                    } else unit.trim().ifBlank { "Pcs" },
                    purchasePriceMinor = if (itemType == "SERVICE") 0L else buy,
                    sellingPriceMinor = sell,
                    wholesalePriceMinor = whole,
                    taxRateBps = if (taxKind == "PERCENTAGE") ((percentageTaxText.replace(',', '.').toDoubleOrNull() ?: (defaultTaxBps / 100.0)) * 100.0).toLong().coerceIn(0L, 5000L) else (existing?.taxRateBps ?: defaultTaxBps),
                    taxCalculationType = taxKind,
                    fixedTaxMinorPerUnit = if (taxKind == "FIXED_AMOUNT") MoneyFormatter.parseInputToMinor(fixedTaxText, currency).coerceAtLeast(0L) else 0L,
                    stockQty = if (itemType == "SERVICE") 0L else existing?.stockQty ?: (stockQty.toLongOrNull() ?: 0L),
                    minStockLevel = if (itemType == "SERVICE") 0L else minStock.toLongOrNull() ?: 5L,
                    batchNumber = if (itemType == "SERVICE") "" else batch.trim(),
                    expiryDateIso = if (itemType == "SERVICE") "" else expiry.trim(),
                    requiresPrescription = requiresRx,
                    manufacturer = manufacturer.trim(),
                    registrationRef = regRef.trim(),
                    size = sizeAttr.trim(),
                    color = colorAttr.trim(),
                    weightOrMeasure = weightAttr.trim(),
                    warrantyMonths = warrantyMonths.toLongOrNull() ?: 0L,
                    isActive = true
                )
            }
            val submitSave: (Boolean, Boolean) -> Unit = { queuePendingOnFailure, useCompactInline ->
                coroutineScope.launch {
                    isSaving = true
                    imageDiagnostic = null
                    uploadProgress = if (imageState is ProductImageState.NewImageSelected && !useCompactInline) 0f else null
                    val result = onSaveProductWithImage(
                        buildDraftProduct(),
                        imageState,
                        queuePendingOnFailure,
                        useCompactInline
                    ) { progress -> uploadProgress = progress }
                    isSaving = false
                    uploadProgress = null
                    result.onSuccess {
                        onDismiss()
                    }.onFailure { err ->
                        val diag = (err as? CatalogImageDiagnosticException)?.diagnostic
                            ?: CatalogImageDiagnostic(
                                errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_FAILED,
                                userMessage = err.message ?: "Catalog image upload failed. Check connection and Storage permissions.",
                                stage = "save_product",
                                retryable = true
                            )
                        imageDiagnostic = diag
                    }
                }
            }

            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().testTag("catalog_image_editor")
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val activeNew = imageState as? ProductImageState.NewImageSelected
                        val activeExisting = imageState as? ProductImageState.ExistingImage
                        val pendingLocalFile = pendingStagedPath.takeIf {
                            imageState !is ProductImageState.ImageRemoved &&
                                activeNew == null &&
                                it.isNotBlank() &&
                                File(it).let { f -> f.exists() && f.length() > 0L }
                        }.orEmpty()
                        val previewModel = remember(activeNew, activeExisting, pendingLocalFile) {
                            when {
                                activeNew != null -> File(activeNew.stagedImage.stagedFilePath)
                                pendingLocalFile.isNotBlank() -> File(pendingLocalFile)
                                activeExisting != null -> CatalogImageUtils.resolveCatalogImageSource(activeExisting.imageUrl)
                                else -> null
                            }
                        }
                        val previewVersion = activeNew?.stagedImage?.createdEpochMs
                            ?: activeExisting?.updatedEpochMs
                            ?: 0L
                        val previewRequest = remember(context, previewModel, seed?.id, previewVersion) {
                            CatalogImageUtils.buildCatalogImageRequest(
                                context = context,
                                model = previewModel,
                                productId = seed?.id.orEmpty(),
                                updatedEpochMs = previewVersion,
                                targetWidthPx = 640,
                                targetHeightPx = 360
                            )
                        }
                        val painter = rememberAsyncImagePainter(model = previewRequest)
                        val painterState = painter.state
                        val coilMissingError = (painterState as? AsyncImagePainter.State.Error)?.result?.throwable
                        val isRemoteUnavailable = activeExisting?.isMissingRemote == true ||
                            (activeNew == null && pendingLocalFile.isBlank() && coilMissingError != null)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (previewRequest != null) 144.dp else 104.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isStagingImage -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                                        Text("Preparing image…", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                previewRequest != null && !isRemoteUnavailable -> {
                                    Image(
                                        painter = painter,
                                        contentDescription = if (itemType == "SERVICE") "Service catalog image preview" else "Product catalog image preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (painterState is AsyncImagePainter.State.Loading) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                    }
                                    val statusLabel = when {
                                        activeNew != null -> "Ready · ${activeNew.stagedImage.widthPx}×${activeNew.stagedImage.heightPx} · ${activeNew.stagedImage.byteSize / 1024} KB"
                                        pendingLocalFile.isNotBlank() -> "Queued offline"
                                        isVerifyingRemote -> "Verifying cloud image…"
                                        else -> "Synced"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                activeExisting != null && isRemoteUnavailable -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.BrokenImage,
                                            contentDescription = "Stored cloud image unavailable",
                                            modifier = Modifier.size(30.dp),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            "Cloud image missing or unavailable (404). Product fields can still be edited safely.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                                imageState is ProductImageState.ImageRemoved -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            "Image will be removed when you tap Save",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                else -> {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            if (itemType == "SERVICE") "Add a photo that represents this service" else "Add a photo of this product",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (uploadProgress != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { uploadProgress ?: 0f },
                                    modifier = Modifier.fillMaxWidth().testTag("catalog_image_upload_progress")
                                )
                                Text(
                                    "Uploading image (${((uploadProgress ?: 0f) * 100).toInt()}%)…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        val hasAnyImageOrPending = previewRequest != null || activeExisting != null || pendingLocalFile.isNotBlank()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                enabled = !isSaving && !isStagingImage,
                                onClick = {
                                    imagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f).testTag("catalog_image_pick_button")
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (hasAnyImageOrPending) "Change image" else "Choose image",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (hasAnyImageOrPending) {
                                TextButton(
                                    enabled = !isSaving && !isStagingImage,
                                    onClick = {
                                        val stagedToDiscard = (imageState as? ProductImageState.NewImageSelected)?.stagedImage?.stagedFilePath
                                        onDiscardStagedImage(stagedToDiscard)
                                        imageDiagnostic = null
                                        val hadPersisted = !seed?.imageUrl.isNullOrBlank() || pendingLocalFile.isNotBlank()
                                        imageState = if (hadPersisted) {
                                            ProductImageState.ImageRemoved(
                                                previousImageUrl = seed?.imageUrl.orEmpty(),
                                                previousStoragePath = seed?.imageStoragePath.orEmpty()
                                            )
                                        } else {
                                            ProductImageState.NoImage
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("catalog_image_remove_button")
                                ) {
                                    Text("Remove", maxLines = 1, softWrap = false)
                                }
                            } else if (imageState is ProductImageState.ImageRemoved) {
                                TextButton(
                                    enabled = !isSaving && !isStagingImage,
                                    onClick = {
                                        imageState = initialImageState
                                        imageDiagnostic = null
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("catalog_image_undo_remove_button")
                                ) {
                                    Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Undo", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        Text(
                            "JPEG or PNG · up to 2 MB. Syncs to Cloud Storage or compact cloud photo automatically.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val activeDiag = imageDiagnostic
                        if (activeDiag != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${activeDiag.errorCode.name}: ${activeDiag.userMessage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.testTag("catalog_image_error")
                                    )
                                    val isStorageUnprovisioned = activeDiag.errorCode == CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND ||
                                        activeDiag.errorCode == CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH
                                    if (imageState is ProductImageState.NewImageSelected && !isSaving) {
                                        if (isStorageUnprovisioned) {
                                            Text(
                                                text = "Cloud Storage is not enabled in Firebase Console yet. You can tap Save Compact Photo to store & sync this photo in Firestore right now.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            if (isStorageUnprovisioned) {
                                                FilledTonalButton(
                                                    onClick = { submitSave(false, true) },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    modifier = Modifier.testTag("catalog_image_save_compact_button")
                                                ) {
                                                    Text("Save Compact Photo", maxLines = 1, softWrap = false)
                                                }
                                            }
                                            TextButton(
                                                onClick = { submitSave(false, false) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("catalog_image_retry_button")
                                            ) {
                                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Retry Upload", maxLines = 1, softWrap = false)
                                            }
                                            TextButton(
                                                onClick = { submitSave(true, false) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("catalog_image_queue_offline_button")
                                            ) {
                                                Icon(Icons.Filled.CloudQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Save & Upload Later", maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (itemType == "PRODUCT") OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("product_name_input"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = itemType == "PRODUCT", enabled = existing == null, onClick = { itemType = "PRODUCT" }, label = { Text("Product") }, modifier = Modifier.testTag("item_type_product"))
                    FilterChip(selected = itemType == "SERVICE", enabled = existing == null, onClick = { itemType = "SERVICE" }, label = { Text("Service") }, modifier = Modifier.testTag("item_type_service"))
                }
                if (itemType == "PRODUCT" && warehouses.isNotEmpty()) {
                    Text(if (isSwahili) "Mahali pa stoku" else "Stock location", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        warehouses.forEach { warehouse ->
                            FilterChip(
                                selected = selectedWarehouseId == warehouse.id,
                                onClick = { selectedWarehouseId = warehouse.id },
                                label = { Text(warehouse.name) }
                            )
                        }
                    }
                }
                if (itemType == "SERVICE") {
                    Text(if (isSwahili) "Huduma zinazolingana na biashara yako" else "Services for your business profiles", style = MaterialTheme.typography.labelSmall)
                    val printServicePresets = listOf(
                        Triple("Typing", "Typing & Documentation", "Page") to "Typing letters, reports and documents",
                        Triple("Printing (B/W)", "Printing", "Page") to "Black and white document printing",
                        Triple("Colour Printing", "Printing", "Page") to "Full-colour document printing",
                        Triple("Photocopy", "Photocopy", "Copy") to "Document photocopying",
                        Triple("Scanning", "Scanning", "Page") to "Scan documents to digital files",
                        Triple("Lamination", "Finishing", "Page") to "Document and card lamination",
                        Triple("Passport-size Photos", "Photography", "Set") to "Passport and ID-size photo service",
                        Triple("Photo Printing", "Photography", "Print") to "Print photographs in selected sizes",
                        Triple("Binding", "Binding & Finishing", "Book") to "Document binding",
                        Triple("Spiral Binding", "Binding & Finishing", "Book") to "Spiral/comb binding",
                        Triple("Hard Cover Binding", "Binding & Finishing", "Book") to "Hard-cover book binding",
                        Triple("Typesetting", "Typing & Documentation", "Page") to "Document layout and typesetting",
                        Triple("CV Writing", "Typing & Documentation", "Job") to "CV and resume preparation",
                        Triple("Letter Writing", "Typing & Documentation", "Job") to "Business and personal letter preparation",
                        Triple("Data Entry", "Digital Services", "Hour") to "Data entry and spreadsheet preparation",
                        Triple("Online Applications", "Online Services", "Application") to "Online forms and application assistance",
                        Triple("Email Services", "Online Services", "Job") to "Email setup and document sending",
                        Triple("Internet Services", "Online Services", "Hour") to "Internet access and browsing assistance",
                        Triple("Graphic Design", "Design & Creative", "Design") to "Flyers, posters and artwork design",
                        Triple("Business Cards", "Design & Printing", "Set") to "Business card design and printing",
                        Triple("Invitation Cards", "Design & Printing", "Set") to "Invitation card design and printing",
                        Triple("Certificates", "Design & Printing", "Copy") to "Certificate design and printing",
                        Triple("Document Editing", "Typing & Documentation", "Page") to "Editing and formatting documents",
                        Triple("PDF Conversion", "Digital Services", "File") to "Convert documents to and from PDF",
                        Triple("Photo Editing", "Photography", "Photo") to "Photo retouching and editing",
                        Triple("Document Binding", "Binding & Finishing", "Book") to "Bind reports, projects and documents",
                        Triple("A4 Printing (B/W)", "Printing", "Page") to "A4 black and white printing",
                        Triple("A4 Printing (Colour)", "Printing", "Page") to "A4 colour printing",
                        Triple("A3 Printing (B/W)", "Printing", "Page") to "A3 black and white printing",
                        Triple("A3 Printing (Colour)", "Printing", "Page") to "A3 colour printing",
                        Triple("A4 Photocopy (B/W)", "Photocopy", "Copy") to "A4 black and white photocopying",
                        Triple("Colour Photocopy", "Photocopy", "Copy") to "Colour document photocopying",
                        Triple("Double-sided Photocopy", "Photocopy", "Copy") to "Two-sided document photocopying",
                        Triple("Document Formatting", "Typing & Documentation", "Document") to "Format reports, projects and office documents",
                        Triple("Project & Report Preparation", "Typing & Documentation", "Document") to "Prepare and format projects and reports",
                        Triple("Proofreading", "Typing & Documentation", "Page") to "Proofread and correct document text",
                        Triple("CV Design", "Typing & Documentation", "Document") to "Design and format a professional CV",
                        Triple("Spreadsheet Preparation", "Digital Services", "File") to "Create and format spreadsheet files",
                        Triple("Data Processing", "Digital Services", "Hour") to "Process and organise customer data",
                        Triple("File Download & Upload", "Digital Services", "File") to "Download or upload customer files",
                        Triple("Email Setup & Support", "Online Services", "Job") to "Set up and assist with email use",
                        Triple("Online Form Filling", "Online Services", "Form") to "Assist with filling online forms",
                        Triple("Online Registration Assistance", "Online Services", "Application") to "Assist with online registrations",
                        Triple("ID Photo", "Photography", "Set") to "ID-size photo capture and printing",
                        Triple("Photo Retake", "Photography", "Session") to "Retake customer identification photos",
                        Triple("A4 Lamination", "Finishing", "Piece") to "A4 document lamination",
                        Triple("A3 Lamination", "Finishing", "Piece") to "A3 document lamination",
                        Triple("ID/Card Lamination", "Finishing", "Piece") to "Small card and ID lamination",
                        Triple("Paper Cutting & Trimming", "Finishing", "Job") to "Cut and trim printed materials",
                        Triple("Folding", "Finishing", "Piece") to "Fold documents and printed materials",
                        Triple("Saddle-stitch Booklet", "Binding & Finishing", "Book") to "Stapled booklet finishing",
                        Triple("Perfect Binding", "Binding & Finishing", "Book") to "Perfect-bound book finishing",
                        Triple("Wire-O Binding", "Binding & Finishing", "Book") to "Wire-O notebook and document binding",
                        Triple("Flyer Design & Printing", "Design & Printing", "Set") to "Design and print promotional flyers",
                        Triple("Brochure Design & Printing", "Design & Printing", "Set") to "Design and print brochures",
                        Triple("Poster Design & Printing", "Design & Printing", "Piece") to "Design and print posters",
                        Triple("Banner Printing", "Large Format Printing", "Piece") to "Print promotional banners",
                        Triple("Roll-up Banner", "Large Format Printing", "Piece") to "Design and produce roll-up banners",
                        Triple("Signboard Design & Printing", "Large Format Printing", "Piece") to "Design and print business signboards",
                        Triple("Sticker & Label Printing", "Design & Printing", "Set") to "Print stickers and product labels",
                        Triple("PVC ID Card Printing", "Card & Stamp Services", "Card") to "Design and print PVC identification cards",
                        Triple("Rubber Stamp Making", "Card & Stamp Services", "Piece") to "Prepare custom rubber stamps",
                        Triple("Letterhead Printing", "Business Printing", "Set") to "Print branded company letterheads",
                        Triple("Business Form Printing", "Business Printing", "Set") to "Print business forms and office documents",
                        Triple("Receipt Book Printing", "Business Printing", "Book") to "Print receipt and invoice books",
                        Triple("Invoice Book Printing", "Business Printing", "Book") to "Print duplicate or custom invoice books",
                        Triple("Envelope Printing", "Business Printing", "Set") to "Print branded envelopes",
                        Triple("Calendar Printing", "Promotional Printing", "Piece") to "Print wall or desk calendars",
                        Triple("T-shirt & Promotional Design", "Promotional Printing", "Job") to "Prepare artwork for promotional materials",
                        Triple("Offset Print Order", "Commercial Printing", "Job") to "Prepare customer orders for offset printing",
                        Triple("Printing Consultation", "Commercial Printing", "Session") to "Advise on print size, paper and finishing options",
                        Triple("Stock Register Book Printing", "Business Books & Registers", "Book") to "Print custom stock control and inventory register books",
                        Triple("Sales Book Printing", "Business Books & Registers", "Book") to "Print sales record books",
                        Triple("Purchase Book Printing", "Business Books & Registers", "Book") to "Print purchase record books",
                        Triple("Delivery Book Printing", "Business Books & Registers", "Book") to "Print delivery note and delivery record books",
                        Triple("Order Book Printing", "Business Books & Registers", "Book") to "Print customer order books",
                        Triple("Goods Received Note Book", "Business Books & Registers", "Book") to "Print goods received note books",
                        Triple("Stores Requisition Book", "Business Books & Registers", "Book") to "Print stores requisition and issue books",
                        Triple("Stocktaking Sheets & Books", "Business Books & Registers", "Set") to "Print stocktaking forms and books",
                        Triple("Bin Card Printing", "Business Books & Registers", "Set") to "Print inventory bin cards",
                        Triple("Cash Book Printing", "Business Books & Registers", "Book") to "Print cash book registers",
                        Triple("Petty Cash Voucher Book", "Business Books & Registers", "Book") to "Print petty cash voucher books",
                        Triple("LPO Book Printing", "Business Books & Registers", "Book") to "Print local purchase order books",
                        Triple("Waybill Book Printing", "Business Books & Registers", "Book") to "Print waybill and dispatch books",
                        Triple("NCR Duplicate Books", "NCR & Business Forms", "Book") to "Print duplicate carbonless business forms",
                        Triple("NCR Triplicate Books", "NCR & Business Forms", "Book") to "Print triplicate carbonless business forms",
                        Triple("Custom Receipt & Invoice Books", "NCR & Business Forms", "Book") to "Print numbered or customised receipt and invoice books",
                        Triple("Wedding Invitation Cards", "Wedding & Event Printing", "Set") to "Design and print wedding invitation cards",
                        Triple("Ribbon Wedding Cards", "Wedding & Event Printing", "Set") to "Print and finish ribbon-style wedding cards",
                        Triple("Laminated Wedding Cards", "Wedding & Event Printing", "Set") to "Print and laminate wedding invitation cards",
                        Triple("Luxury Wedding Cards", "Wedding & Event Printing", "Set") to "Produce premium wedding invitation cards",
                        Triple("Wedding RSVP Cards", "Wedding & Event Printing", "Set") to "Print wedding response cards",
                        Triple("Wedding Programme Cards", "Wedding & Event Printing", "Set") to "Print wedding ceremony programme cards",
                        Triple("Wedding Thank-you Cards", "Wedding & Event Printing", "Set") to "Print wedding appreciation cards",
                        Triple("Engagement Invitation Cards", "Wedding & Event Printing", "Set") to "Print engagement ceremony invitations",
                        Triple("Send-off Invitation Cards", "Wedding & Event Printing", "Set") to "Print send-off ceremony invitations",
                        Triple("Birthday Invitation Cards", "Event Printing", "Set") to "Print birthday party invitations",
                        Triple("Graduation Invitation Cards", "Event Printing", "Set") to "Print graduation ceremony invitations",
                        Triple("Corporate Event Invitations", "Event Printing", "Set") to "Print corporate and business event invitations",
                        Triple("Funeral Programme & Memorial Cards", "Event Printing", "Set") to "Design and print memorial programmes and cards",
                        Triple("Greeting Cards", "Event Printing", "Set") to "Print personalised greeting cards",
                        Triple("Thank-you Cards", "Event Printing", "Set") to "Print personalised appreciation cards",
                        Triple("Event Tickets & Entry Cards", "Event Printing", "Set") to "Print event tickets and entry cards",
                        Triple("Table Number & Place Cards", "Wedding & Event Printing", "Set") to "Print table numbers and guest place cards",
                        Triple("Wedding Menu Cards", "Wedding & Event Printing", "Set") to "Print wedding reception menu cards",
                        Triple("Wedding Save-the-date Cards", "Wedding & Event Printing", "Set") to "Print save-the-date announcement cards",
                        Triple("School Register Printing", "School & Office Registers", "Book") to "Print class and school registers",
                        Triple("Attendance Register Printing", "School & Office Registers", "Book") to "Print staff or student attendance registers",
                        Triple("Visitors Book Printing", "School & Office Registers", "Book") to "Print visitor and guest register books",
                        Triple("Lesson Plan & Scheme Books", "School & Office Registers", "Book") to "Print lesson plan and scheme of work books",
                        Triple("Job Card & Work Order Books", "Business Books & Registers", "Book") to "Print job cards and work order books",
                        Triple("Share Certificate Books", "Business Books & Registers", "Book") to "Print share certificate books",
                    )
                    val printProfiles = setOf(IndustryProfile.STATIONERY, IndustryProfile.STATIONERY_AND_SERVICES)
                    val servicePresets = buildList {
                        if (industryProfiles.any { it in printProfiles }) addAll(printServicePresets)
                        addAll(BusinessServiceCatalog.forProfiles(industryProfiles).map { preset ->
                            Triple(preset.name, preset.category, preset.unit) to preset.description
                        })
                    }.distinctBy { it.first.first }
                    val allServiceTypesLabel = if (isSwahili) "Aina zote" else "All service types"
                    val serviceCategories = remember(servicePresets, isSwahili) {
                        listOf(allServiceTypesLabel) + servicePresets.map { it.first.second }.distinct().sorted()
                    }
                    val searchText = serviceSearchQuery.trim()
                    val matchingServicePresets = servicePresets.filter { (preset, presetDescription) ->
                        val (presetName, presetCategory, presetUnit) = preset
                        (serviceCategoryFilter == allServiceTypesLabel || presetCategory == serviceCategoryFilter) &&
                            (searchText.isBlank() || presetName.contains(searchText, ignoreCase = true) ||
                                presetCategory.contains(searchText, ignoreCase = true) ||
                                presetUnit.contains(searchText, ignoreCase = true) ||
                                presetDescription.contains(searchText, ignoreCase = true))
                    }.take(40)

                    ExposedDropdownMenuBox(
                        expanded = servicePresetMenuExpanded,
                        onExpandedChange = { servicePresetMenuExpanded = it },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = serviceSearchQuery,
                            onValueChange = {
                                serviceSearchQuery = it
                                servicePresetMenuExpanded = true
                            },
                            label = { Text(if (isSwahili) "Tafuta huduma" else "Search service") },
                            placeholder = { Text(if (isSwahili) "Mfano: graphics, typing, printing" else "Try graphics, typing, or printing") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = servicePresetMenuExpanded) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().menuAnchor().testTag("service_catalog_search_input")
                        )
                        ExposedDropdownMenu(
                            expanded = servicePresetMenuExpanded,
                            onDismissRequest = { servicePresetMenuExpanded = false }
                        ) {
                            matchingServicePresets.groupBy { it.first.second }.toSortedMap().forEach { (serviceType, typePresets) ->
                                Text(
                                    serviceType,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalPosColors.current.accentBlue,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                                typePresets.forEach { (preset, presetDescription) ->
                                    val (presetName, presetCategory, presetUnit) = preset
                                    DropdownMenuItem(
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(presetName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                Text("$presetUnit · $presetDescription", style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        },
                                        onClick = {
                                            name = presetName
                                            category = presetCategory
                                            serviceUnit = presetUnit
                                            description = presetDescription
                                            serviceSearchQuery = presetName
                                            serviceCategoryFilter = presetCategory
                                            servicePresetMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("service_preset_${presetName.lowercase().replace(" ", "_").replace("(", "").replace(")", "").replace("-", "_")}")
                                    )
                                }
                            }
                            DropdownMenuItem(
                                text = { Text(if (isSwahili) "Huduma nyingine / maalum" else "Other / custom service") },
                                onClick = {
                                    name = ""
                                    description = ""
                                    category = "Other Services"
                                    serviceUnit = "Job"
                                    serviceSearchQuery = ""
                                    serviceCategoryFilter = allServiceTypesLabel
                                    servicePresetMenuExpanded = false
                                },
                                modifier = Modifier.testTag("service_preset_custom")
                            )
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = serviceCategoryMenuExpanded,
                        onExpandedChange = { serviceCategoryMenuExpanded = it },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = serviceCategoryFilter,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(if (isSwahili) "Chuja kwa aina" else "Filter by service type") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = serviceCategoryMenuExpanded) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().menuAnchor().testTag("service_category_filter")
                        )
                        ExposedDropdownMenu(
                            expanded = serviceCategoryMenuExpanded,
                            onDismissRequest = { serviceCategoryMenuExpanded = false }
                        ) {
                            serviceCategories.forEach { serviceType ->
                                DropdownMenuItem(
                                    text = { Text(serviceType) },
                                    onClick = {
                                        serviceCategoryFilter = serviceType
                                        serviceCategoryMenuExpanded = false
                                        servicePresetMenuExpanded = true
                                    },
                                    modifier = Modifier.testTag("service_category_${serviceType.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it; serviceSearchQuery = "" }, label = { Text("Service Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("product_name_input"))
                    OutlinedTextField(value = description, onValueChange = { description = it.take(500) }, label = { Text("Service description (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth().testTag("service_description_input"))
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Service category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Service unit", style = MaterialTheme.typography.labelSmall)
                    val profileServiceUnits = remember(industryProfiles, businessCategory) {
                        (BusinessServiceCatalog.supportedUnitsForProfiles(industryProfiles) +
                            BusinessCategoryCatalog.supportedUnits(businessCategory)).distinct()
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        profileServiceUnits.forEach { option ->
                            FilterChip(
                                selected = serviceUnit.equals(option, ignoreCase = true),
                                onClick = { serviceUnit = option },
                                label = { Text(option) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = serviceUnit,
                        onValueChange = { serviceUnit = it.take(40) },
                        label = { Text(if (isSwahili) "Chaguo maalum / kifaa cha huduma" else "Custom service unit") },
                        supportingText = { Text(if (isSwahili) "Mfano: matibabu, tunda, mzunguko, mteja" else "Example: visit, prescription, test, project") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("service_unit_input")
                    )
                    OutlinedTextField(value = sellPrice, onValueChange = { sellPrice = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, label = { Text("Service charge / unit ($currency)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth().testTag("service_charge_input"))
                    Text("Service tax", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = taxKind == "PERCENTAGE", onClick = { taxKind = "PERCENTAGE" }, label = { Text("Percentage (%)") })
                        FilterChip(selected = taxKind == "FIXED_AMOUNT", onClick = { taxKind = "FIXED_AMOUNT" }, label = { Text("Fixed amount") })
                    }
                    if (taxKind == "FIXED_AMOUNT") {
                        OutlinedTextField(value = fixedTaxText, onValueChange = { fixedTaxText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, label = { Text("Fixed tax per service ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else {
                        OutlinedTextField(value = percentageTaxText, onValueChange = { percentageTaxText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, label = { Text("Tax rate (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Text("Services do not create stock balances or stock movements. Enter quantity when adding a service to a sale.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU*") },
                        supportingText = { if (duplicateSku) Text("This SKU already exists in this business.") },
                        isError = duplicateSku,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode") },
                        supportingText = { if (duplicateBarcode) Text("This barcode is already assigned to another product.") },
                        isError = duplicateBarcode,
                        trailingIcon = {
                            IconButton(onClick = launchProductBarcodeScanner) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan barcode")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (showAdvancedDetails) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = hsnCode, onValueChange = { hsnCode = it.take(40) }, label = { Text("HSN / Item Code") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = mrpPrice, onValueChange = { mrpPrice = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, label = { Text("MRP ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                if (categoryOptions.isNotEmpty()) {
                    Text("Existing categories", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        categoryOptions.take(12).forEach { option ->
                            FilterChip(
                                selected = category.equals(option, ignoreCase = true),
                                onClick = { category = option },
                                label = { Text(option) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                TextButton(
                    onClick = { showAdvancedDetails = !showAdvancedDetails },
                    modifier = Modifier.testTag("product_advanced_fields_toggle")
                ) {
                    Text(if (showAdvancedDetails) "Hide optional details" else "Add optional details")
                }
                val enteredStockQty = (existing?.stockQty ?: stockQty.toLongOrNull() ?: 0L).coerceAtLeast(0L)
                val rawBuyMinor = MoneyFormatter.parseInputToMinor(buyPrice, currency)
                val resolvedUnitCostMinor = PurchaseCostCalculator.resolveUnitCostMinor(
                    enteredAmountMinor = rawBuyMinor,
                    quantity = enteredStockQty,
                    mode = costEntryMode
                )
                val resolvedSellMinor = MoneyFormatter.parseInputToMinor(sellPrice, currency)

                Text(
                    text = if (isSwahili) "Njia ya kuingiza gharama ya manunuzi" else "Purchase cost entry mode",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = costEntryMode == CostEntryMode.UNIT_COST,
                        onClick = { costEntryMode = CostEntryMode.UNIT_COST },
                        label = { Text(if (isSwahili) "Bei / Kimoja" else "Unit Cost") },
                        modifier = Modifier.testTag("cost_mode_unit")
                    )
                    FilterChip(
                        selected = costEntryMode == CostEntryMode.TOTAL_BATCH_COST,
                        onClick = { costEntryMode = CostEntryMode.TOTAL_BATCH_COST },
                        label = { Text(if (isSwahili) "Jumla ya Stoo" else "Total Batch Cost") },
                        modifier = Modifier.testTag("cost_mode_total")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyPrice,
                        onValueChange = { buyPrice = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = {
                            Text(
                                if (costEntryMode == CostEntryMode.TOTAL_BATCH_COST)
                                    (if (isSwahili) "Jumla ya Manunuzi ($currency)" else "Total Batch Cost ($currency)")
                                else
                                    (if (isSwahili) "Bei ya Kununua / Kimoja ($currency)" else "Unit Cost ($currency)")
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("product_cost_input")
                    )
                    OutlinedTextField(
                        value = sellPrice,
                        onValueChange = { sellPrice = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text(if (isSwahili) "Bei ya Kuuza / Kimoja ($currency)*" else "Sell / Unit ($currency)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("product_sell_input")
                    )
                }
                if (costEntryMode == CostEntryMode.TOTAL_BATCH_COST && enteredStockQty <= 0L) {
                    Text(
                        text = if (isSwahili) "Weka idadi ya Opening Stock (> 0) ili gharama igawanywe kwa kila kimoja." else "Enter Opening Stock (> 0) so Total Batch Cost divides into a per-unit cost.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (rawBuyMinor > 0L || resolvedSellMinor > 0L) {
                    val totalCostPreview = resolvedUnitCostMinor * enteredStockQty
                    val totalRetailPreview = resolvedSellMinor * enteredStockQty
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth().testTag("product_valuation_preview")
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isSwahili)
                                    "Bei ya kununua / kimoja: ${MoneyFormatter.format(resolvedUnitCostMinor, currency)}"
                                else
                                    "Saved unit cost: ${MoneyFormatter.format(resolvedUnitCostMinor, currency)} per $unit",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isSwahili)
                                    "Thamani ya stoo ($enteredStockQty $unit): Manunuzi ${MoneyFormatter.format(totalCostPreview, currency)} • Mauzo ${MoneyFormatter.format(totalRetailPreview, currency)}"
                                else
                                    "Stock valuation ($enteredStockQty $unit): Cost ${MoneyFormatter.format(totalCostPreview, currency)} • Retail ${MoneyFormatter.format(totalRetailPreview, currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (costEntryMode == CostEntryMode.UNIT_COST &&
                    PurchaseCostCalculator.isSuspiciousBatchTotalCost(resolvedUnitCostMinor, resolvedSellMinor, enteredStockQty)
                ) {
                    val suggestedUnit = PurchaseCostCalculator.suggestUnitCostFromBatchTotal(resolvedUnitCostMinor, enteredStockQty)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth().testTag("product_cost_mismatch_warning")
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isSwahili)
                                    "Bei ya kununua kwa kimoja (${MoneyFormatter.format(resolvedUnitCostMinor, currency)}) ni kubwa kuliko ya kuuza (${MoneyFormatter.format(resolvedSellMinor, currency)}), hivyo thamani ya manunuzi kwenye ripoti itakuwa ${MoneyFormatter.format(resolvedUnitCostMinor * enteredStockQty, currency)}. Kama ${MoneyFormatter.format(resolvedUnitCostMinor, currency)} ilikuwa JUMLA ya $enteredStockQty $unit, bonyeza chini:"
                                else
                                    "Unit cost (${MoneyFormatter.format(resolvedUnitCostMinor, currency)}) exceeds selling price (${MoneyFormatter.format(resolvedSellMinor, currency)}), making report Cost Value ${MoneyFormatter.format(resolvedUnitCostMinor * enteredStockQty, currency)}. If ${MoneyFormatter.format(resolvedUnitCostMinor, currency)} was the TOTAL for $enteredStockQty $unit, convert it below:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            OutlinedButton(
                                onClick = { costEntryMode = CostEntryMode.TOTAL_BATCH_COST },
                                modifier = Modifier.testTag("convert_batch_cost_button")
                            ) {
                                Text(
                                    if (isSwahili)
                                        "Tumia kama Jumla ($enteredStockQty $unit → ${MoneyFormatter.format(suggestedUnit, currency)}/kimoja)"
                                    else
                                        "Use as Total for $enteredStockQty $unit (${MoneyFormatter.format(suggestedUnit, currency)}/unit)"
                                )
                            }
                        }
                    }
                }
                Text("Product tax calculation", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = taxKind == "PERCENTAGE", onClick = { taxKind = "PERCENTAGE" }, label = { Text("Percentage (%)") })
                    FilterChip(selected = taxKind == "FIXED_AMOUNT", onClick = { taxKind = "FIXED_AMOUNT" }, label = { Text("Fixed amount / unit") })
                }
                if (taxKind == "FIXED_AMOUNT") {
                    OutlinedTextField(
                        value = fixedTaxText,
                        onValueChange = { fixedTaxText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Fixed tax per unit ($currency)") },
                        supportingText = { Text("Charged once for each unit sold; this is not a percentage.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = percentageTaxText,
                        onValueChange = { percentageTaxText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Tax rate (%)") },
                        supportingText = { Text("Enter 0 for tax-exempt products. Default: ${String.format(java.util.Locale.US, "%.1f%%", defaultTaxBps / 100.0)}.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val allUnitChoices = remember(unitOptions) {
                    val presetUnits = listOf(
                        "Pcs", "Unit", "Packet", "Box", "Carton", "Ream", "Dozen",
                        "Set", "Pair", "Roll", "Bundle", "Pad", "Book",
                        "Bottle", "Can", "Jar", "Bag", "Sack",
                        "Kg", "Gram", "Litre", "ml", "Meter", "Sqm",
                        "Page", "Copy", "Print", "Sheet", "Service", "Hour", "Day", "Job"
                    )
                    (unitOptions + presetUnits)
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinctBy { it.lowercase() }
                }
                var unitDropdownExpanded by remember { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wholesalePrice,
                        onValueChange = { wholesalePrice = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Wholesale") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    @OptIn(ExperimentalMaterial3Api::class)
                    ExposedDropdownMenuBox(
                        expanded = unitDropdownExpanded,
                        onExpandedChange = { unitDropdownExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text("Unit") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitDropdownExpanded) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                                .testTag("product_unit_input")
                        )
                        ExposedDropdownMenu(
                            expanded = unitDropdownExpanded,
                            onDismissRequest = { unitDropdownExpanded = false }
                        ) {
                            allUnitChoices.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        unit = option
                                        unitDropdownExpanded = false
                                    },
                                    modifier = Modifier.testTag("product_unit_option_${option.lowercase()}")
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = stockQty, onValueChange = { stockQty = it.filter { c -> c.isDigit() } }, enabled = existing == null, label = { Text("Opening Stock") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f).testTag("product_opening_stock_input"))
                    OutlinedTextField(value = minStock, onValueChange = { minStock = it.filter { c -> c.isDigit() } }, label = { Text("Min Alert") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                if (showAdvancedDetails) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = batch, onValueChange = { batch = it.take(64) }, label = { Text("Batch #") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = expiry,
                            onValueChange = { expiry = it.take(10) },
                            label = { Text("Expiry YYYY-MM-DD") },
                            supportingText = { if (!validExpiry) Text("Use a valid date in YYYY-MM-DD format.") },
                            isError = !validExpiry,
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("product_expiry_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = sizeAttr, onValueChange = { sizeAttr = it }, label = { Text("Size (Fashion/Pack)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = colorAttr, onValueChange = { colorAttr = it }, label = { Text("Color / Finish") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = weightAttr, onValueChange = { weightAttr = it }, label = { Text("Weight / Measure") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = warrantyMonths, onValueChange = { warrantyMonths = it.filter { c -> c.isDigit() } }, label = { Text("Warranty (Months)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                if (pharmacyEnabled) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Requires Prescription (Rx)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = requiresRx, onCheckedChange = { requiresRx = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = manufacturer, onValueChange = { manufacturer = it }, label = { Text("Manufacturer") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = regRef, onValueChange = { regRef = it }, label = { Text("TFDA / TMDA Ref") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && (itemType == "SERVICE" || sku.isNotBlank()) && !duplicateSku && !duplicateBarcode &&
                    (itemType == "SERVICE" || validExpiry) &&
                    (itemType != "SERVICE" || MoneyFormatter.parseInputToMinor(sellPrice, currency) > 0L) &&
                    !isSaving && !isStagingImage,
                modifier = Modifier.testTag("save_product_button"),
                onClick = {
                    val sell = MoneyFormatter.parseInputToMinor(sellPrice, currency)
                    val qty = (existing?.stockQty ?: stockQty.toLongOrNull() ?: 0L).coerceAtLeast(0L)
                    val buy = PurchaseCostCalculator.resolveUnitCostMinor(
                        enteredAmountMinor = MoneyFormatter.parseInputToMinor(buyPrice, currency),
                        quantity = qty,
                        mode = costEntryMode
                    )
                    val whole = if (wholesalePrice.isBlank()) sell else MoneyFormatter.parseInputToMinor(wholesalePrice, currency)
                    val draftProduct = (seed ?: Product()).copy(
                        itemType = itemType,
                        description = description.trim(),
                        branchId = existing?.branchId?.ifBlank { branchId } ?: branchId,
                        warehouseId = if (itemType == "SERVICE") "" else selectedWarehouseId,
                        name = name.trim(),
                        sku = sku.trim(),
                        barcode = barcode.trim(),
                        hsnCode = hsnCode.trim(),
                        mrpMinor = MoneyFormatter.parseInputToMinor(mrpPrice, currency).coerceAtLeast(0L),
                        category = category.trim().ifBlank { "General" },
                        brand = brand.trim(),
                        unit = if (itemType == "SERVICE") {
                            val normalized = BusinessServiceCatalog.normalizeServiceUnit(serviceUnit, industryProfiles)
                            if (normalized == "Service" && serviceUnit.isNotBlank()) {
                                serviceUnit.trim().take(40)
                            } else normalized
                        } else unit.trim().ifBlank { "Pcs" },
                        purchasePriceMinor = if (itemType == "SERVICE") 0L else buy,
                        sellingPriceMinor = sell,
                        wholesalePriceMinor = whole,
                        taxRateBps = if (taxKind == "PERCENTAGE") ((percentageTaxText.replace(',', '.').toDoubleOrNull() ?: (defaultTaxBps / 100.0)) * 100.0).toLong().coerceIn(0L, 5000L) else (existing?.taxRateBps ?: defaultTaxBps),
                        taxCalculationType = taxKind,
                        fixedTaxMinorPerUnit = if (taxKind == "FIXED_AMOUNT") MoneyFormatter.parseInputToMinor(fixedTaxText, currency).coerceAtLeast(0L) else 0L,
                        stockQty = if (itemType == "SERVICE") 0L else existing?.stockQty ?: (stockQty.toLongOrNull() ?: 0L),
                        minStockLevel = if (itemType == "SERVICE") 0L else minStock.toLongOrNull() ?: 5L,
                        batchNumber = if (itemType == "SERVICE") "" else batch.trim(),
                        expiryDateIso = if (itemType == "SERVICE") "" else expiry.trim(),
                        requiresPrescription = requiresRx,
                        manufacturer = manufacturer.trim(),
                        registrationRef = regRef.trim(),
                        size = sizeAttr.trim(),
                        color = colorAttr.trim(),
                        weightOrMeasure = weightAttr.trim(),
                        warrantyMonths = warrantyMonths.toLongOrNull() ?: 0L,
                        isActive = true
                    )
                    coroutineScope.launch {
                        isSaving = true
                        imageDiagnostic = null
                        uploadProgress = if (imageState is ProductImageState.NewImageSelected) 0f else null
                        val result = onSaveProductWithImage(
                            draftProduct,
                            imageState,
                            false,
                            false
                        ) { progress -> uploadProgress = progress }
                        isSaving = false
                        uploadProgress = null
                        result.onSuccess {
                            onDismiss()
                        }.onFailure { err ->
                            val diag = (err as? CatalogImageDiagnosticException)?.diagnostic
                                ?: CatalogImageDiagnostic(
                                    errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_FAILED,
                                    userMessage = err.message ?: "Catalog image upload failed. Check connection and Storage permissions.",
                                    stage = "save_product",
                                    retryable = true
                                )
                            imageDiagnostic = diag
                        }
                    }
                }
            ) { Text(if (isSaving) "Saving…" else "Save") }
        },
        dismissButton = {
            TextButton(
                enabled = !isSaving,
                onClick = {
                    val stagedToCleanup = (imageState as? ProductImageState.NewImageSelected)?.stagedImage?.stagedFilePath
                    onDiscardStagedImage(stagedToCleanup)
                    onDismiss()
                }
            ) { Text("Cancel") }
        }
    )
}

@Composable
private fun InventoryHealthMetricCard(
    title: String,
    value: String,
    detail: String,
    accessibilityLabel: String,
    accentColor: Color,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val posColors = LocalPosColors.current
    Card(
        modifier = Modifier
            .width(106.dp)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = accessibilityLabel,
                onClick = onClick
            )
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                accentColor.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
            }
        ),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor.copy(alpha = 0.72f) else posColors.border
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        color = accentColor.copy(alpha = if (selected) 0.12f else 0.06f),
                        radius = size.width * 0.4f,
                        center = Offset(size.width * 0.9f, 0f)
                    )
                }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
