package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.paper.StationeryStudioEngine
import space.altavox.domain.paper.UniqueStationeryServicePreset
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationeryKitsAndBundlesTab(
    posState: PosUiState,
    currency: String,
    isSwahili: Boolean,
    onAddMatchedKitToCart: (List<Pair<Product, Long>>) -> Unit,
    onOpenInventory: () -> Unit
) {
    val posColors = LocalPosColors.current
    val templates = StationeryStudioEngine.PREBUILT_KIT_TEMPLATES
    var selectedTemplate by remember { mutableStateOf(templates.first()) }
    var discountPctInput by remember(selectedTemplate.id) {
        mutableStateOf((selectedTemplate.defaultBundleDiscountBps / 100L).toString())
    }
    val qtyOverrides = remember(selectedTemplate.id) { mutableStateMapOf<Int, Long>() }

    val customDiscountBps = ((discountPctInput.toLongOrNull() ?: 0L).coerceIn(0L, 50L)) * 100L
    val evaluation = remember(selectedTemplate, posState.products, customDiscountBps, qtyOverrides.toMap()) {
        StationeryStudioEngine.evaluateKitTemplate(
            template = selectedTemplate,
            products = posState.products,
            customDiscountBps = customDiscountBps,
            qtyOverrides = qtyOverrides
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSwahili) {
                        "Vifurushi vya Shule & Ofisi (Live Inventory Kits)"
                    } else {
                        "School & Office Kit Builder (Live Stock)"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isSwahili) {
                        "Chagua kifurushi; mfumo unalinganisha kiotomatiki na bidhaa zilizopo stoo na kukuwezesha kupeleka kikapu POS kwa bonyezo moja."
                    } else {
                        "Select a pack template to automatically match against your real stock, adjust quantities, and push available items straight to the POS cart."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    templates.forEach { tpl ->
                        FilterChip(
                            selected = selectedTemplate.id == tpl.id,
                            onClick = { selectedTemplate = tpl },
                            label = { Text(if (isSwahili) tpl.titleSw else tpl.titleEn) },
                            modifier = Modifier.testTag("stationery_kit_chip_${tpl.id}")
                        )
                    }
                }

                OutlinedTextField(
                    value = discountPctInput,
                    onValueChange = { discountPctInput = it.filter(Char::isDigit).take(2) },
                    label = {
                        Text(if (isSwahili) "Punguzo la Kifurushi (%)" else "Bundle Discount (%)")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stationery_kit_discount_input")
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSwahili) selectedTemplate.titleSw else selectedTemplate.titleEn,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isSwahili) selectedTemplate.subtitleSw else selectedTemplate.subtitleEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )

                evaluation.lines.forEachIndexed { idx, line ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, posColors.border)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isSwahili) line.spec.labelSw else line.spec.labelEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (line.matchedProduct != null) {
                                    Text(
                                        text = "${line.matchedProduct.name} • ${
                                            MoneyFormatter.format(line.matchedProduct.sellingPriceMinor, currency)
                                        } • ${if (isSwahili) "Stoo" else "Stock"}: ${line.availableQty}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (line.isAvailableForCart) posColors.success else posColors.warning
                                    )
                                } else {
                                    Text(
                                        text = if (isSwahili) {
                                            "Haijapatikana stoo — ongeza kwenye Bidhaa"
                                        } else {
                                            "Not found in stock — add matching item in Inventory"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = posColors.mutedText
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val next = (line.qty - 1L).coerceAtLeast(1L)
                                        qtyOverrides[idx] = next
                                    },
                                    modifier = Modifier.widthIn(min = 48.dp)
                                ) { Text("-") }
                                Text(
                                    text = line.qty.toString(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = {
                                        val next = (line.qty + 1L).coerceAtMost(999L)
                                        qtyOverrides[idx] = next
                                    },
                                    modifier = Modifier.widthIn(min = 48.dp)
                                ) { Text("+") }
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Bidhaa zilizopo" else "Ready items matched")
                            Text(
                                "${evaluation.readyCartItemsCount} / ${evaluation.lines.size}",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Jumla kabla ya punguzo" else "Gross item total")
                            Text(MoneyFormatter.format(evaluation.grossTotalMinor, currency))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Punguzo la kifurushi" else "Bundle discount")
                            Text("-${MoneyFormatter.format(evaluation.discountMinor, currency)}", color = posColors.success)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (isSwahili) "Makadirio ya Kifurushi" else "Estimated Kit Total",
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                MoneyFormatter.format(evaluation.bundleNetMinor, currency),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                val cartReadyPairs = evaluation.lines.mapNotNull { line ->
                    if (line.isAvailableForCart && line.matchedProduct != null) {
                        line.matchedProduct to line.qty
                    } else null
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onAddMatchedKitToCart(cartReadyPairs) },
                        enabled = cartReadyPairs.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("stationery_add_kit_to_cart_button")
                    ) {
                        Icon(Icons.Filled.AddShoppingCart, contentDescription = null)
                        Spacer(Modifier.widthIn(min = 6.dp))
                        Text(
                            if (isSwahili) "Weka Kifurushi POS" else "Push Kit to POS Cart"
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenInventory,
                        modifier = Modifier.testTag("stationery_kit_open_inventory_button")
                    ) {
                        Icon(Icons.Filled.Inventory2, contentDescription = null)
                        Spacer(Modifier.widthIn(min = 6.dp))
                        Text(if (isSwahili) "Stoo" else "Items")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationeryUniqueServicesTab(
    posState: PosUiState,
    currency: String,
    isSwahili: Boolean,
    onAddPresetToCatalog: (UniqueStationeryServicePreset, Long) -> Unit,
    onNavigateRoute: (String) -> Unit
) {
    val posColors = LocalPosColors.current
    val canManageInventory = posState.hasPermission(PosPermission.MANAGE_INVENTORY)
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedPresetForPrice by remember { mutableStateOf<UniqueStationeryServicePreset?>(null) }
    var priceInput by remember { mutableStateOf("") }

    val existingServiceNames = remember(posState.products) {
        posState.products.filter { it.isActive }.map { it.name.trim().lowercase() }.toSet()
    }
    val existingSkus = remember(posState.products) {
        posState.products.map { it.sku.trim().lowercase() }.toSet()
    }
    val categories = remember {
        listOf("ALL") + StationeryStudioEngine.UNIQUE_STATIONERY_SERVICES.map { it.category }.distinct()
    }
    val filteredServices = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        StationeryStudioEngine.UNIQUE_STATIONERY_SERVICES.filter { svc ->
            (selectedCategory == "ALL" || svc.category == selectedCategory) &&
                (q.isBlank() ||
                    svc.nameEn.lowercase().contains(q) ||
                    svc.nameSw.lowercase().contains(q) ||
                    svc.category.lowercase().contains(q) ||
                    svc.descriptionEn.lowercase().contains(q) ||
                    svc.descriptionSw.lowercase().contains(q))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSwahili) {
                        "Huduma za Kipekee za Stationary & Secretarial"
                    } else {
                        "Signature Stationery & Secretarial Services"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isSwahili) {
                        "Ongeza huduma hizi kwenye orodha yako kwa kuweka bei yako ya tawi (bila bei za kubuni)."
                    } else {
                        "Activate specialized stationery, portal filing, thesis hardcover, CAD plotting, and batch ID services with your branch pricing."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text(if (isSwahili) "Tafuta huduma ya kipekee..." else "Search signature service...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stationery_unique_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = {
                                Text(if (cat == "ALL") (if (isSwahili) "Zote" else "All") else cat)
                            }
                        )
                    }
                }
            }
        }

        if (selectedPresetForPrice != null) {
            val preset = selectedPresetForPrice!!
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isSwahili) {
                            "Weka Bei ya Huduma: ${preset.nameSw}"
                        } else {
                            "Set Branch Selling Price: ${preset.nameEn}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = priceInput,
                        onValueChange = { priceInput = it },
                        label = {
                            Text(
                                if (isSwahili) {
                                    "Bei kwa ${preset.unit} ($currency)"
                                } else {
                                    "Selling Price per ${preset.unit} ($currency)"
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("stationery_preset_price_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val priceMinor = MoneyFormatter.parseInputToMinor(priceInput, currency)
                                onAddPresetToCatalog(preset, priceMinor)
                                selectedPresetForPrice = null
                                priceInput = ""
                            },
                            enabled = canManageInventory && MoneyFormatter.parseInputToMinor(priceInput, currency) > 0L,
                            modifier = Modifier.testTag("stationery_confirm_add_service_button")
                        ) {
                            Text(if (isSwahili) "Hifadhi Kwenye Orodha" else "Save to Service Catalog")
                        }
                        OutlinedButton(onClick = {
                            selectedPresetForPrice = null
                            priceInput = ""
                        }) {
                            Text(if (isSwahili) "Ghairi" else "Cancel")
                        }
                    }
                }
            }
        }

        filteredServices.forEach { svc ->
            val alreadyInCatalog = svc.nameEn.lowercase() in existingServiceNames ||
                svc.skuCode.lowercase() in existingSkus
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSwahili) svc.nameSw else svc.nameEn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${svc.category} • ${if (isSwahili) "Kipimo" else "Unit"}: ${svc.unit} • SKU: ${svc.skuCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (alreadyInCatalog) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = if (isSwahili) "Tayari ipo" else "Active in catalog",
                                tint = posColors.success
                            )
                        }
                    }
                    Text(
                        text = if (isSwahili) svc.descriptionSw else svc.descriptionEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (alreadyInCatalog) {
                            OutlinedButton(
                                onClick = { onNavigateRoute("SERVICE_ORDERS") },
                                modifier = Modifier.testTag("stationery_open_orders_${svc.id}")
                            ) {
                                Text(if (isSwahili) "Fungua Oda za Huduma" else "Create Job Order")
                            }
                        } else {
                            Button(
                                onClick = {
                                    selectedPresetForPrice = svc
                                    priceInput = ""
                                },
                                enabled = canManageInventory,
                                modifier = Modifier.testTag("stationery_add_preset_${svc.id}")
                            ) {
                                Text(if (isSwahili) "Ongeza Kwenye Orodha" else "Add to Catalog")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StationeryConnectedStudiosTab(
    isSwahili: Boolean,
    activeReamProductsCount: Int,
    remainingSheets: Long,
    openServiceOrdersCount: Int,
    onNavigateRoute: (String) -> Unit
) {
    val posColors = LocalPosColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = if (isSwahili) {
                "Moduli Zilizounganishwa za Stationary"
            } else {
                "Connected Stationery Studios & Workspaces"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = if (isSwahili) {
                "Kituo cha Stationary kinaunganisha rimu za karatasi, oda za uchapaji, studio ya QR na vyeti vyenye uhakiki wa QR."
            } else {
                "Stationery Studio connects live paper lot balances, print job queues, QR creative branding, and tamper-evident certificate workflows."
            },
            style = MaterialTheme.typography.bodySmall,
            color = posColors.mutedText
        )

        ConnectedStudioCard(
            title = if (isSwahili) "Usimamizi wa Karatasi & Rimu" else "Paper & Ream Lot Ledger",
            subtitle = if (isSwahili) {
                "Bidhaa $activeReamProductsCount • Karatasi zilizobaki: $remainingSheets"
            } else {
                "$activeReamProductsCount paper SKU(s) • $remainingSheets sheets currently available"
            },
            buttonLabel = if (isSwahili) "Fungua Karatasi & Rimu" else "Open Paper Ledger",
            icon = Icons.Filled.Description,
            testTag = "stationery_link_paper_management",
            onClick = { onNavigateRoute("PAPER_MANAGEMENT") }
        )

        ConnectedStudioCard(
            title = if (isSwahili) "Oda za Uchapaji & Huduma" else "Print & Service Orders Queue",
            subtitle = if (isSwahili) {
                "Oda $openServiceOrdersCount zinazoendelea • Weka oda, chora/design, ruhusu & kamilisha"
            } else {
                "$openServiceOrdersCount active job order(s) • Track Design, Approval, Production & Delivery"
            },
            buttonLabel = if (isSwahili) "Fungua Oda za Huduma" else "Open Service Orders",
            icon = Icons.Filled.Print,
            testTag = "stationery_link_service_orders",
            onClick = { onNavigateRoute("SERVICE_ORDERS") }
        )

        ConnectedStudioCard(
            title = if (isSwahili) "Creative QR & Brand Studio" else "Universal Creative QR Studio",
            subtitle = if (isSwahili) {
                "Tengeneza QR codes za kadi za harusi, mabango, vitambulisho na mifuko ya biashara"
            } else {
                "Generate custom QR branding templates for wedding cards, PVC IDs, flyers & banners"
            },
            buttonLabel = if (isSwahili) "Fungua Creative Studio" else "Open Creative Studio",
            icon = Icons.Filled.QrCode2,
            testTag = "stationery_link_creative_studio",
            onClick = { onNavigateRoute("CREATIVE_STUDIO") }
        )

        ConnectedStudioCard(
            title = if (isSwahili) "Studio ya Vyeti vya QR (Certificate)" else "Certificate & QR Verification Studio",
            subtitle = if (isSwahili) {
                "Chapisha vyeti vya shule, kozi na wafanyakazi vyenye uhakiki wa QR"
            } else {
                "Design and print tamper-evident school, training, and staff certificates with QR verification"
            },
            buttonLabel = if (isSwahili) "Fungua Certificate Studio" else "Open Certificate Studio",
            icon = Icons.Filled.Verified,
            testTag = "stationery_link_certificate_studio",
            onClick = { onNavigateRoute("CERTIFICATE_STUDIO") }
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = if (isSwahili) {
                        "Kidokezo: Makadirio yote kwenye Quoter yanatumia bei halisi ya FIFO kutoka karatasi zako za Room bila kupoteza hata shilingi moja."
                    } else {
                        "Tip: Every Quoter estimate reads real FIFO lot sheet costs directly from your Paper Ledger for exact margin accuracy."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun ConnectedStudioCard(
    title: String,
    subtitle: String,
    buttonLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    val posColors = LocalPosColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                }
            }
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.testTag(testTag)
            ) {
                Text(buttonLabel)
            }
        }
    }
}
