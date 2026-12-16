package space.altavox.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.engines.BusinessDnaEngine
import space.altavox.domain.model.Business
import space.altavox.domain.settings.parseTaxRateBasisPoints
import space.altavox.ui.components.BrandMarkStyle
import space.altavox.ui.components.UniversalPosLogoMark
import space.altavox.ui.theme.BrandDeepGreen
import space.altavox.ui.theme.LocalPosColors

private data class BusinessTypeChoice(
    val value: String,
    val swahiliLabel: String,
    val englishLabel: String,
    val icon: ImageVector
)

private val businessTypeChoices = listOf(
    BusinessTypeChoice("Retail", "Rejareja", "Retail", Icons.Outlined.Store),
    BusinessTypeChoice("Wholesale", "Uuzaji wa jumla", "Wholesale", Icons.Outlined.ShoppingCart),
    BusinessTypeChoice("Service", "Huduma", "Services", Icons.Outlined.Build),
    BusinessTypeChoice("Stationery & Services", "Vifaa vya ofisi na huduma", "Stationery & services", Icons.Outlined.Description),
    BusinessTypeChoice("Manufacturing", "Uzalishaji", "Manufacturing", Icons.Outlined.PrecisionManufacturing),
    BusinessTypeChoice("Restaurant", "Mgahawa", "Restaurant", Icons.Outlined.Restaurant),
    BusinessTypeChoice("Pharmacy", "Duka la dawa", "Pharmacy", Icons.Outlined.LocalPharmacy)
)

private data class SetupMarket(
    val country: String,
    val currency: String,
    val timezone: String,
    val defaultTaxRateBps: Long,
    val swahiliLabel: String,
    val englishLabel: String
)

private val setupMarkets = listOf(
    SetupMarket("Tanzania", "TZS", "Africa/Dar_es_Salaam", 1800L, "Tanzania · TZS", "Tanzania · TZS"),
    SetupMarket("Kenya", "KES", "Africa/Nairobi", 1600L, "Kenya · KES", "Kenya · KES"),
    SetupMarket("Uganda", "UGX", "Africa/Kampala", 1800L, "Uganda · UGX", "Uganda · UGX")
)

@Composable
fun WorkspaceLoadingScreen(
    isSwahili: Boolean,
    isSavingSetup: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "workspace_loading")
    val pulse by transition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(tween(1200), repeatMode = RepeatMode.Reverse),
        label = "workspace_loading_pulse"
    )
    val orbitRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "workspace_loading_orbit"
    )
    val title = when {
        isSwahili && isSavingSetup -> "Tunatunza mipangilio yako"
        isSwahili -> "Tunaandaa biashara yako"
        isSavingSetup -> "Saving your business setup"
        else -> "Preparing your workspace"
    }
    val description = when {
        isSwahili && isSavingSetup -> "Tunathibitisha taarifa na kusawazisha mipangilio salama."
        isSwahili -> "Tunakagua akaunti na kupakia taarifa za biashara yako."
        isSavingSetup -> "Validating details and syncing your business settings securely."
        else -> "Checking your account and loading your business details."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.primary.copy(alpha = 0.035f))
            .testTag(if (isSavingSetup) "setup_syncing_screen" else "workspace_loading_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(104.dp),
                    shape = CircleShape,
                    color = colors.surface.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.18f))
                ) {}
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .graphicsLayer { rotationZ = orbitRotation },
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        modifier = Modifier.offset(y = (-2).dp).size(13.dp),
                        shape = CircleShape,
                        color = colors.secondary,
                        border = BorderStroke(2.dp, colors.surface)
                    ) {}
                }
                Surface(
                    modifier = Modifier.size(80.dp),
                    shape = CircleShape,
                    color = BrandDeepGreen,
                    border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.25f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        UniversalPosLogoMark(
                            style = BrandMarkStyle.THREE_D,
                            size = 78.dp,
                            modifier = Modifier.testTag("workspace_loading_brand_logo")
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (isSwahili) "UNIVERSAL POS · WORKSPACE" else "UNIVERSAL POS · WORKSPACE",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary
                )
                Spacer(Modifier.height(8.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, colors.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LoadingStepRow(
                        number = "01",
                        label = if (isSwahili) "Akaunti yako" else "Your account",
                        state = if (isSavingSetup) StepState.COMPLETE else StepState.ACTIVE,
                        isSwahili = isSwahili
                    )
                    LoadingStepRow(
                        number = "02",
                        label = if (isSwahili) "Wasifu wa biashara" else "Business profile",
                        state = if (isSavingSetup) StepState.ACTIVE else StepState.WAITING,
                        isSwahili = isSwahili
                    )
                    LoadingStepRow(
                        number = "03",
                        label = if (isSwahili) "Mipangilio ya msingi" else "Essential settings",
                        state = if (isSavingSetup) StepState.ACTIVE else StepState.WAITING,
                        isSwahili = isSwahili
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

private enum class StepState { COMPLETE, ACTIVE, WAITING }

@Composable
private fun LoadingStepRow(
    number: String,
    label: String,
    state: StepState,
    isSwahili: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val detail = when (state) {
        StepState.COMPLETE -> if (isSwahili) "Imekamilika" else "Complete"
        StepState.ACTIVE -> if (isSwahili) "Inaendelea" else "In progress"
        StepState.WAITING -> if (isSwahili) "Inasubiri" else "Waiting"
    }
    val color = if (state == StepState.WAITING) colors.onSurfaceVariant else colors.primary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = CircleShape, color = color.copy(alpha = 0.1f)) {
            Text(
                text = number,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessSetupScreen(
    business: Business,
    isSwahili: Boolean,
    onSaveBusiness: (Business, (Result<Unit>) -> Unit) -> Unit
) {
    var businessName by remember(business.id) { mutableStateOf(business.name) }
    var selectedBusinessType by remember(business.id) { mutableStateOf("") }
    var businessCategory by remember(business.id) { mutableStateOf("") }
    var selectedMarket by remember(business.id, business.country, business.currency) {
        mutableStateOf(setupMarkets.firstOrNull { it.currency == business.currency || it.country == business.country } ?: setupMarkets.first())
    }
    var taxEnabled by remember(business.id) { mutableStateOf(business.taxRateBps > 0L) }
    var taxRateInput by remember(business.id) { mutableStateOf((business.taxRateBps / 100.0).toString().removeSuffix(".0")) }
    var taxInclusivePricing by remember(business.id) { mutableStateOf(business.taxInclusivePricing) }
    var stockTrackingEnabled by remember(business.id) { mutableStateOf(business.enableStockMaintenance) }
    var allowNegativeStock by remember(business.id) { mutableStateOf(business.allowNegativeStock) }
    var phone by remember(business.id) { mutableStateOf(business.phone) }
    var tinNumber by remember(business.id) { mutableStateOf(business.tinNumber) }
    var isSaving by remember(business.id) { mutableStateOf(false) }
    var errorMessage by remember(business.id) { mutableStateOf<String?>(null) }

    if (isSaving) {
        WorkspaceLoadingScreen(isSwahili = isSwahili, isSavingSetup = true)
        return
    }

    val taxRateResult = remember(taxEnabled, taxRateInput) {
        if (taxEnabled) parseTaxRateBasisPoints(taxRateInput) else Result.success(0L)
    }
    val canSave = businessName.isNotBlank() && selectedBusinessType.isNotBlank() && taxRateResult.isSuccess
    val posColors = LocalPosColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("business_setup_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = if (isSwahili) "KABLA YA KUANZA · HATUA 1/1" else "BEFORE YOU START · STEP 1/1",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = if (isSwahili) "Tuanzishe biashara yako" else "Set up your business",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isSwahili) {
                        "Chagua aina ya biashara na uhakiki mipangilio muhimu kabla ya kutumia POS."
                    } else {
                        "Choose your business type and confirm the essentials before opening your POS."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = posColors.mutedText
                )
            }
        }

        item {
            SetupCard {
                SetupSectionTitle(
                    number = "01",
                    title = if (isSwahili) "Aina ya biashara" else "Business type",
                    subtitle = if (isSwahili) "Hii husaidia kupanga menyu na huduma zinazokufaa." else "This tailors the tools and workflows you see."
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    businessTypeChoices.chunked(2).forEach { rowChoices ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowChoices.forEach { choice ->
                                BusinessTypeCard(
                                    choice = choice,
                                    selected = selectedBusinessType == choice.value,
                                    isSwahili = isSwahili,
                                    onClick = { selectedBusinessType = choice.value },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowChoices.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            SetupCard {
                SetupSectionTitle(
                    number = "02",
                    title = if (isSwahili) "Taarifa za msingi" else "Business details",
                    subtitle = if (isSwahili) "Jina, eneo na sarafu zitakazoonekana kwenye mauzo." else "Set the name, location and currency used for sales."
                )
                OutlinedTextField(
                    value = businessName,
                    onValueChange = { businessName = it.take(120) },
                    modifier = Modifier.fillMaxWidth().testTag("business_setup_name"),
                    label = { Text(if (isSwahili) "Jina la biashara *" else "Business name *") },
                    singleLine = true
                )
                BusinessCategoryField(value = businessCategory, onValueChange = { businessCategory = it }, isSwahili = isSwahili)
                Text(
                    if (isSwahili) "Nchi na sarafu" else "Country and currency",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    setupMarkets.forEach { market ->
                        FilterChip(
                            selected = selectedMarket == market,
                            onClick = {
                                selectedMarket = market
                                taxRateInput = (market.defaultTaxRateBps / 100.0).toString().removeSuffix(".0")
                            },
                            label = { Text(if (isSwahili) market.swahiliLabel else market.englishLabel) },
                            modifier = Modifier.testTag("setup_market_${market.currency.lowercase()}")
                        )
                    }
                }
            }
        }

        item {
            SetupCard {
                SetupSectionTitle(
                    number = "03",
                    title = if (isSwahili) "Kodi na risiti" else "Tax and pricing",
                    subtitle = if (isSwahili) "Weka namna kodi inavyohesabiwa kwenye mauzo." else "Choose how tax should be calculated on sales."
                )
                SetupSwitchRow(
                    title = if (isSwahili) "Tumia kodi kwenye mauzo" else "Apply tax to sales",
                    subtitle = if (isSwahili) "Unaweza kubadilisha kiwango hapa chini." else "Set the rate below or turn tax off.",
                    checked = taxEnabled,
                    onCheckedChange = { taxEnabled = it },
                    testTag = "setup_tax_enabled"
                )
                if (taxEnabled) {
                    OutlinedTextField(
                        value = taxRateInput,
                        onValueChange = { input ->
                            if (input.matches(Regex("^\\d{0,2}(\\.\\d{0,2})?$"))) taxRateInput = input
                        },
                        modifier = Modifier.fillMaxWidth().testTag("setup_tax_rate"),
                        label = { Text(if (isSwahili) "Kiwango cha kodi (%)" else "Tax rate (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = taxEnabled && taxRateResult.isFailure,
                        supportingText = if (taxEnabled && taxRateResult.isFailure) {
                            { Text(taxRateResult.exceptionOrNull()?.localizedMessage ?: if (isSwahili) "Kiwango cha kodi si sahihi." else "Enter a valid tax rate.") }
                        } else null
                    )
                }
                SetupSwitchRow(
                    title = if (isSwahili) "Bei zinajumuisha kodi" else "Prices include tax",
                    subtitle = if (isSwahili) "Washa ikiwa bei zako tayari zina kodi." else "Turn on if listed prices already include tax.",
                    checked = taxInclusivePricing,
                    onCheckedChange = { taxInclusivePricing = it },
                    testTag = "setup_tax_inclusive"
                )
            }
        }

        item {
            SetupCard {
                SetupSectionTitle(
                    number = "04",
                    title = if (isSwahili) "Bidhaa na stoo" else "Items and inventory",
                    subtitle = if (isSwahili) "Chagua kama mfumo ufuatilie bidhaa na salio la stoo." else "Decide whether the POS should track item stock."
                )
                SetupSwitchRow(
                    title = if (isSwahili) "Fuatilia stoo ya bidhaa" else "Track inventory",
                    subtitle = if (isSwahili) "Hifadhi salio na arifa za bidhaa." else "Keep stock balances and low-stock alerts.",
                    checked = stockTrackingEnabled,
                    onCheckedChange = { stockTrackingEnabled = it },
                    testTag = "setup_stock_tracking"
                )
                SetupSwitchRow(
                    title = if (isSwahili) "Ruhusu stoo kwenda chini ya sifuri" else "Allow negative stock",
                    subtitle = if (isSwahili) "Tumia tu ikiwa unaruhusu mauzo kabla ya kupokea bidhaa." else "Use only if you sell before stock is received.",
                    checked = allowNegativeStock,
                    onCheckedChange = { allowNegativeStock = it },
                    enabled = stockTrackingEnabled,
                    testTag = "setup_negative_stock"
                )
            }
        }

        item {
            SetupCard {
                SetupSectionTitle(
                    number = "05",
                    title = if (isSwahili) "Mawasiliano (hiari)" else "Contact details (optional)",
                    subtitle = if (isSwahili) "Taarifa hizi zinaweza kuonekana kwenye risiti zako." else "These details can appear on your receipts."
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(40) },
                    modifier = Modifier.fillMaxWidth().testTag("business_setup_phone"),
                    label = { Text(if (isSwahili) "Namba ya simu" else "Business phone") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true
                )
                OutlinedTextField(
                    value = tinNumber,
                    onValueChange = { tinNumber = it.take(60) },
                    modifier = Modifier.fillMaxWidth().testTag("business_setup_tin"),
                    label = { Text(if (isSwahili) "TIN / Namba ya kodi (hiari)" else "TIN / tax ID (optional)") },
                    singleLine = true
                )
            }
        }

        }
        Surface(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                errorMessage?.let { message ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = message,
                            modifier = Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                Button(
                    onClick = {
                        val profile = BusinessDnaEngine.findMatchingProfile(selectedBusinessType)
                        val rateBps = taxRateResult.getOrElse {
                            errorMessage = it.localizedMessage
                                ?: if (isSwahili) "Kiwango cha kodi si sahihi." else "Enter a valid tax rate."
                            return@Button
                        }
                        val updatedBusiness = business.copy(
                            name = businessName.trim(),
                            businessType = selectedBusinessType,
                            businessCategory = businessCategory.trim().ifBlank { selectedBusinessType },
                            industryProfiles = (business.industryProfiles + listOfNotNull(profile?.name)).distinct(),
                            country = selectedMarket.country,
                            currency = selectedMarket.currency,
                            baseCurrency = selectedMarket.currency,
                            timezone = selectedMarket.timezone,
                            taxRateBps = rateBps,
                            phone = phone.trim(),
                            tinNumber = tinNumber.trim(),
                            taxInclusivePricing = taxInclusivePricing,
                            enableItemModule = true,
                            enableStockMaintenance = stockTrackingEnabled,
                            allowNegativeStock = stockTrackingEnabled && allowNegativeStock,
                            enableRestaurantModule = selectedBusinessType == "Restaurant",
                            enablePharmacyModule = selectedBusinessType == "Pharmacy",
                            enableManufacturingBom = selectedBusinessType == "Manufacturing",
                            initialSetupComplete = true
                        )
                        errorMessage = null
                        isSaving = true
                        onSaveBusiness(updatedBusiness) { result ->
                            result.exceptionOrNull()?.let { error ->
                                isSaving = false
                                errorMessage = error.localizedMessage
                                    ?: if (isSwahili) "Mipangilio haikuhifadhiwa. Jaribu tena." else "Setup could not be saved. Please try again."
                            }
                        }
                    },
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("setup_continue_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        if (isSwahili) "Hifadhi mipangilio na uendelee" else "Save setup and continue",
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    if (isSwahili) "Unaweza kubadilisha mipangilio hii baadaye kwenye Settings." else "You can update these settings later from Settings.",
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
            }
        }
    }
}

@Composable
private fun BusinessTypeCard(
    choice: BusinessTypeChoice,
    selected: Boolean,
    isSwahili: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val label = if (isSwahili) choice.swahiliLabel else choice.englishLabel
    val selectionTag = choice.value.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    Card(
        modifier = modifier
            .heightIn(min = 92.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("business_type_$selectionTag"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.primaryContainer.copy(alpha = 0.7f) else colors.surface
        ),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.primary else colors.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) colors.primary.copy(alpha = 0.12f) else colors.surfaceVariant
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = choice.icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = if (selected) colors.primary else colors.onSurfaceVariant
                        )
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = if (isSwahili) "Imechaguliwa" else "Selected",
                        modifier = Modifier.size(19.dp),
                        tint = colors.primary
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = colors.onSurface
            )
        }
    }
}

@Composable
private fun SetupCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun SetupSectionTitle(number: String, title: String, subtitle: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Text(
                text = number,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SetupSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}
