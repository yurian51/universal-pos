package space.altavox.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import space.altavox.domain.engines.BasketSuggestion
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Product
import space.altavox.ui.components.CatalogImageUtils
import space.altavox.ui.theme.BrandDeepNavy
import space.altavox.ui.theme.BrandEmerald
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
internal fun CatalogPane(
    modifier: Modifier,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onScanSubmit: () -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit,
    onClearFilters: () -> Unit,
    products: List<Product>,
    pendingImagePathsByProductId: Map<String, String> = emptyMap(),
    basketSuggestions: List<BasketSuggestion>,
    isSw: Boolean,
    warehouseNames: Map<String, String>,
    defaultWarehouseName: String?,
    currency: String,
    useWholesale: Boolean,
    pharmacyEnabled: Boolean,
    searchHint: String,
    searchFocus: FocusRequester,
    onOpenCameraScanner: () -> Unit,
    onOpenScanCheckout: () -> Unit,
    onProductTap: (Product) -> Unit,
    cartQtyByProductId: Map<String, Long> = emptyMap(),
    categoryCounts: Map<String, Int> = emptyMap(),
    isListView: Boolean? = null,
    onToggleListView: ((Boolean) -> Unit)? = null
) {
    val posColors = LocalPosColors.current
    val haptic = LocalHapticFeedback.current
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var internalListView by remember { mutableStateOf(false) }
    val activeListView = isListView ?: internalListView
    var inStockOnly by remember { mutableStateOf(false) }
    val displayedProducts = remember(products, inStockOnly) {
        if (!inStockOnly) products else products.filter { it.isService || it.stockQty > 0L }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (isSw) "Katalogi ya bidhaa" else "Product catalog",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (isSw) "${displayedProducts.size} bidhaa · gusa kuongeza" else "${displayedProducts.size} items · tap to add",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val next = !activeListView
                    if (onToggleListView != null) {
                        onToggleListView(next)
                    } else {
                        internalListView = next
                    }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pos_catalog_view_toggle")
            ) {
                Icon(
                    imageVector = if (activeListView) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                    contentDescription = when {
                        activeListView && isSw -> "Onyesha kama gridi"
                        activeListView -> "Switch to grid view"
                        isSw -> "Onyesha kama orodha"
                        else -> "Switch to list view"
                    },
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Box {
                OutlinedButton(
                    onClick = { categoryMenuExpanded = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .widthIn(max = 148.dp)
                        .heightIn(min = 48.dp)
                        .testTag("pos_category_dropdown"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (selectedCategory == "All" && isSw) "Zote" else selectedCategory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(Icons.Filled.Tune, contentDescription = "Choose product category", modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = categoryMenuExpanded,
                    onDismissRequest = { categoryMenuExpanded = false }
                ) {
                    categories.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(if (category == "All" && isSw) "Zote" else category) },
                            onClick = {
                                onCategorySelect(category)
                                categoryMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(searchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search catalog") },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_search_clear_button")
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = if (isSw) "Futa utafutaji" else "Clear search"
                                )
                            }
                        }
                        if (searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = onScanSubmit,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_submit_scan_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Submit barcode or SKU",
                                    tint = posColors.accentBlue
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onOpenCameraScanner,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_camera_scan_button")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = "Scan barcode with camera")
                            }
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onScanSubmit() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(searchFocus)
                    .testTag("pos_search_input"),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = posColors.accentBlue,
                    unfocusedBorderColor = posColors.border
                )
            )
            FilledTonalButton(
                onClick = onOpenScanCheckout,
                contentPadding = PaddingValues(horizontal = 12.dp),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(52.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("pos_open_scan_checkout_button")
            ) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = "Open Scan and Sell", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isSw) "Uza" else "Sell",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "instock_filter") {
                FilterChip(
                    selected = inStockOnly,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        inStockOnly = !inStockOnly
                    },
                    label = {
                        Text(
                            if (isSw) "Zilizopo tu" else "In stock",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_filter_instock_chip")
                )
            }
            if (categories.size > 1) {
                items(categories, key = { "cat_$it" }) { category ->
                    val count = categoryCounts[category]
                    val baseLabel = if (category == "All" && isSw) "Zote" else category
                    val label = if (count != null) "$baseLabel ($count)" else baseLabel
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCategorySelect(category)
                        },
                        label = {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pos_category_chip_${category.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = basketSuggestions.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val hasCoPurchase = basketSuggestions.any { it.isCoPurchase }
            Column(
                modifier = Modifier.fillMaxWidth().testTag("pos_smart_companion_bar"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = when {
                            hasCoPurchase && isSw -> "Huuzwa pamoja mara nyingi"
                            hasCoPurchase -> "Frequently bought together"
                            isSw -> "Bidhaa zinazotoka haraka"
                            else -> "Fast movers in this branch"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(basketSuggestions, key = { it.product.id }) { suggestion ->
                        val sPrice = if (useWholesale && suggestion.product.wholesalePriceMinor > 0L) {
                            suggestion.product.wholesalePriceMinor
                        } else {
                            suggestion.product.sellingPriceMinor
                        }
                        Surface(
                            onClick = { onProductTap(suggestion.product) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (suggestion.isCoPurchase) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (suggestion.isCoPurchase) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                } else {
                                    posColors.border
                                }
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pos_companion_chip_${suggestion.product.sku}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "+ ${suggestion.product.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 140.dp)
                                )
                                Text(
                                    text = MoneyFormatter.format(sPrice, currency),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                                ) {
                                    Text(
                                        text = suggestion.badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (displayedProducts.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (searchQuery.isNotBlank()) Icons.Filled.Search else Icons.Filled.Storefront,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when {
                            searchQuery.isNotBlank() && isSw -> "Hakuna bidhaa zinazolingana na ‘${searchQuery.trim()}’"
                            searchQuery.isNotBlank() -> "No catalog items match ‘${searchQuery.trim()}’"
                            inStockOnly && isSw -> "Hakuna bidhaa zilizopo stoo hapa"
                            inStockOnly -> "No in-stock items match this filter"
                            selectedCategory != "All" && isSw -> "Hakuna bidhaa katika $selectedCategory"
                            selectedCategory != "All" -> "No items in $selectedCategory"
                            isSw -> "Hakuna bidhaa katika tawi hili"
                            else -> "No catalog items in this branch"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (isSw) "Jaribu utafutaji au kategoria nyingine, au ongeza stoo."
                        else "Try another search or category, or add stock in Inventory.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    if (searchQuery.isNotBlank() || selectedCategory != "All" || inStockOnly) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                inStockOnly = false
                                onClearFilters()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_clear_catalog_filters_button")
                        ) {
                            Text(if (isSw) "Ondoa vichujio vyote" else "Clear search and filters")
                        }
                    }
                }
            }
        } else if (activeListView) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.fillMaxSize().testTag("pos_catalog_list_view")
            ) {
                items(
                    items = displayedProducts,
                    key = { it.id },
                    contentType = { if (it.isService) "service_row" else "product_row" }
                ) { prod ->
                    CatalogProductListRow(
                        prod = prod,
                        inCartQty = cartQtyByProductId[prod.id] ?: 0L,
                        currency = currency,
                        useWholesale = useWholesale,
                        isSw = isSw,
                        onProductTap = onProductTap
                    )
                }
            }
        } else {
            val density = LocalDensity.current
            val (thumbWidthPx, thumbHeightPx) = remember(density.density) {
                if (density.density >= 2.5f) 360 to 240 else 280 to 220
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 152.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = displayedProducts,
                    key = { it.id },
                    contentType = { if (it.isService) "service_card" else "product_card" }
                ) { prod ->
                    CatalogProductGridCard(
                        prod = prod,
                        inCartQty = cartQtyByProductId[prod.id] ?: 0L,
                        stagedPath = pendingImagePathsByProductId[prod.id].orEmpty(),
                        thumbWidthPx = thumbWidthPx,
                        thumbHeightPx = thumbHeightPx,
                        currency = currency,
                        useWholesale = useWholesale,
                        isSw = isSw,
                        pharmacyEnabled = pharmacyEnabled,
                        warehouseNames = warehouseNames,
                        defaultWarehouseName = defaultWarehouseName,
                        onProductTap = onProductTap
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogProductListRow(
    prod: Product,
    inCartQty: Long,
    currency: String,
    useWholesale: Boolean,
    isSw: Boolean,
    onProductTap: (Product) -> Unit
) {
    val posColors = LocalPosColors.current
    val price = if (useWholesale && prod.wholesalePriceMinor > 0L) prod.wholesalePriceMinor else prod.sellingPriceMinor
    val formattedPrice = remember(price, currency) { MoneyFormatter.format(price, currency) }
    val isZeroPrice = price <= 0L
    val isLowOrOut = !prod.isService && prod.stockQty <= prod.minStockLevel
    val isOut = !prod.isService && prod.stockQty <= 0L
    Card(
        onClick = { onProductTap(prod) },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (inCartQty > 0L) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (inCartQty > 0L) 1.5.dp else 1.dp,
            color = when {
                inCartQty > 0L -> MaterialTheme.colorScheme.primary
                isZeroPrice -> posColors.warning
                else -> posColors.border
            }
        ),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("pos_product_card_${prod.sku}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (prod.isService) posColors.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (prod.isService) Icons.Filled.AutoAwesome else Icons.Filled.Storefront,
                        contentDescription = null,
                        tint = if (prod.isService) posColors.success else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    prod.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (prod.isService) {
                        "${if (isSw) "HUDUMA" else "SERVICE"} · ${prod.unit}"
                    } else {
                        "SKU: ${prod.sku} · ${prod.stockQty} ${prod.unit}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = when {
                        prod.isService -> posColors.success
                        isOut -> posColors.danger
                        isLowOrOut -> posColors.warning
                        else -> posColors.mutedText
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    formattedPrice,
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (inCartQty > 0L) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = BrandEmerald,
                        modifier = Modifier.testTag("pos_product_in_cart_badge_${prod.sku}")
                    ) {
                        Text(
                            text = "×$inCartQty",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandDeepNavy,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogProductGridCard(
    prod: Product,
    inCartQty: Long,
    stagedPath: String,
    thumbWidthPx: Int,
    thumbHeightPx: Int,
    currency: String,
    useWholesale: Boolean,
    isSw: Boolean,
    pharmacyEnabled: Boolean,
    warehouseNames: Map<String, String>,
    defaultWarehouseName: String?,
    onProductTap: (Product) -> Unit
) {
    val posColors = LocalPosColors.current
    val context = LocalContext.current
    val price = if (useWholesale && prod.wholesalePriceMinor > 0L) prod.wholesalePriceMinor else prod.sellingPriceMinor
    val formattedPrice = remember(price, currency) { MoneyFormatter.format(price, currency) }
    val isZeroPrice = price <= 0L
    val isLowOrOut = !prod.isService && prod.stockQty <= prod.minStockLevel
    val isOut = !prod.isService && prod.stockQty <= 0L

    Card(
        onClick = { onProductTap(prod) },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (inCartQty > 0L) 3.dp else 1.dp),
        border = BorderStroke(
            width = if (inCartQty > 0L) 2.dp else 1.dp,
            color = when {
                inCartQty > 0L -> MaterialTheme.colorScheme.primary
                isZeroPrice -> posColors.warning
                else -> posColors.border
            }
        ),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_product_card_${prod.sku}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .testTag("pos_catalog_image_${prod.sku}")
            ) {
                val imageModel = remember(prod.imageUrl, stagedPath) {
                    CatalogImageUtils.resolveCatalogImageSource(
                        rawUrl = prod.imageUrl,
                        localStagedFilePath = stagedPath
                    )
                }
                val imageRequest = remember(context, imageModel, prod.id, prod.imageUpdatedEpochMs, thumbWidthPx, thumbHeightPx) {
                    CatalogImageUtils.buildCatalogImageRequest(
                        context = context,
                        model = imageModel,
                        productId = prod.id,
                        updatedEpochMs = prod.imageUpdatedEpochMs,
                        targetWidthPx = thumbWidthPx,
                        targetHeightPx = thumbHeightPx,
                        preferRgb565 = true
                    )
                }
                val painter = rememberAsyncImagePainter(model = imageRequest)
                val painterState = painter.state
                if (imageRequest != null && painterState !is AsyncImagePainter.State.Error) {
                    Image(
                        painter = painter,
                        contentDescription = if (prod.isService) "${prod.name} service image" else "${prod.name} product image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (prod.isService) Icons.Filled.AutoAwesome else Icons.Filled.Storefront,
                            contentDescription = if (prod.isService) "Service image unavailable" else "Product image unavailable",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.03f), Color.Black.copy(alpha = 0.72f))
                        )
                    )
                )
                if (prod.isService) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                        shape = RoundedCornerShape(7.dp),
                        color = posColors.successContainer.copy(alpha = 0.96f)
                    ) {
                        Text(
                            text = if (isSw) "HUDUMA" else "SERVICE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = posColors.success,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (inCartQty > 0L) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .testTag("pos_product_in_cart_badge_${prod.sku}"),
                        shape = RoundedCornerShape(999.dp),
                        color = BrandEmerald,
                        shadowElevation = 2.dp
                    ) {
                        Text(
                            text = "×$inCartQty",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandDeepNavy,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        prod.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        formattedPrice,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (prod.isService) prod.unit else "SKU: ${prod.sku}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = if (prod.isService) posColors.success else posColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when {
                            prod.isService -> posColors.successContainer
                            isOut -> posColors.dangerContainer
                            isLowOrOut -> posColors.warningContainer
                            else -> posColors.successContainer
                        }
                    ) {
                        Text(
                            text = if (prod.isService) "SVC" else "${prod.stockQty} ${prod.unit}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                prod.isService -> posColors.success
                                isOut -> posColors.danger
                                isLowOrOut -> posColors.warning
                                else -> posColors.success
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                if (!prod.isService) {
                    val warehouseName = warehouseNames[prod.warehouseId]
                        ?: if (prod.warehouseId.isBlank()) defaultWarehouseName else null
                    if (!warehouseName.isNullOrBlank()) {
                        Text(
                            (if (isSw) "Ghala: " else "Warehouse: ") + warehouseName,
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.accentBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (prod.isService && prod.description.isNotBlank()) {
                    Text(
                        prod.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (pharmacyEnabled && (prod.requiresPrescription || prod.isQuarantined)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (prod.requiresPrescription) {
                            Text("Rx", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        if (prod.isQuarantined) {
                            Text(if (isSw) "KARANTINI" else "QUARANTINED", style = MaterialTheme.typography.labelSmall, color = posColors.danger, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
