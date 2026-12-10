package space.altavox.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.graphics.BitmapFactory
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.altavox.R
import space.altavox.domain.model.AppBrand
import space.altavox.ui.theme.AzureContainerDark
import space.altavox.ui.theme.AzurePrimary500
import space.altavox.ui.theme.AzurePrimary600
import space.altavox.ui.theme.Emerald500
import space.altavox.ui.theme.Emerald600
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import space.altavox.ui.theme.SlateNavy900

@Composable
fun AuthScreen(
    authViewModel: AuthViewModel = hiltViewModel(),
    onAuthSuccess: () -> Unit = {}
) {
    val context = LocalContext.current
    var credentialManager by remember(context) { mutableStateOf<CredentialManager?>(null) }
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        withFrameNanos { }
        credentialManager = withContext(Dispatchers.IO) {
            runCatching { CredentialManager.create(context) }.getOrNull()
        }
    }

    LaunchedEffect(authState.currentUser?.uid) {
        if (authState.currentUser != null) {
            onAuthSuccess()
        }
    }

    AuthScreenContent(
        authState = authState,
        onGoogleSignIn = {
            val manager = credentialManager
                ?: runCatching { CredentialManager.create(context) }.getOrNull()
            if (manager == null) {
                authViewModel.showGoogleSignInUnavailable()
            } else {
                credentialManager = manager
                authViewModel.signInWithGoogle(context, manager)
            }
        },
        onEmailPasswordAuth = { email, password, confirmPassword, isSignUp ->
            authViewModel.authenticateWithEmailPassword(email, password, confirmPassword, isSignUp)
        },
        onSendPhoneCode = { phone ->
            authViewModel.sendPhoneVerificationCode(context, phone, isResend = false)
        },
        onResendPhoneCode = { phone ->
            authViewModel.sendPhoneVerificationCode(context, phone, isResend = true)
        },
        onVerifyPhoneCode = authViewModel::verifyPhoneOtpCode,
        onResetPhoneVerification = authViewModel::resetPhoneVerification,
        onPasswordReset = authViewModel::sendPasswordResetEmail,
        onClearError = { authViewModel.clearError() }
    )
}

private data class ShowcasePillar(
    val icon: ImageVector,
    val titleEn: String,
    val titleSw: String,
    val badgeEn: String,
    val badgeSw: String,
    val detailEn: String,
    val detailSw: String
)

private val AUTH_PILLARS = listOf(
    ShowcasePillar(
        icon = Icons.Filled.PointOfSale,
        titleEn = "POS & Billing",
        titleSw = "POS & Ankara",
        badgeEn = "8 Invoice Themes",
        badgeSw = "Miundo 8 ya Ankara",
        detailEn = "Split Mobile Money & Cash, Pro-forma, Sale Orders, Delivery Challans, Round-off & Additional Charges.",
        detailSw = "Malipo Mseto (M-Pesa/Fedha), Oda za Mauzo, Delivery Challan, Makadirio na Ankara za Kibiashara."
    ),
    ShowcasePillar(
        icon = Icons.Filled.Inventory2,
        titleEn = "Stock & Godowns",
        titleSw = "Stoo & Matawi",
        badgeEn = "Batch / FEFO / QR",
        badgeSw = "Bachi / FEFO / QR",
        detailEn = "Multi-branch transfers, physical stock count reconciliation, purchase orders, debit notes & Excel import.",
        detailSw = "Uhamisho wa matawi, hesabu halisi ya stoo, manunuzi, debit notes na kuingiza bidhaa kwa Excel."
    ),
    ShowcasePillar(
        icon = Icons.Filled.AccountBalance,
        titleEn = "Ledger & Tax",
        titleSw = "Leja & Kodi (VAT)",
        badgeEn = "22 Financial Reports",
        badgeSw = "Ripoti 22 za Fedha",
        detailEn = "Automated double-entry journals, Trial Balance, P&L, Balance Sheet, Cheques, Bank Contra & Loan EMIs.",
        detailSw = "Leja pacha, Mizania, Faida & Hasara, Hundi, akaunti za Benki, Mikopo (EMI) na ripoti za VAT."
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreenContent(
    authState: AuthUiState,
    onGoogleSignIn: () -> Unit,
    onEmailPasswordAuth: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onSendPhoneCode: (String) -> Unit = {},
    onResendPhoneCode: (String) -> Unit = {},
    onVerifyPhoneCode: (String) -> Unit = {},
    onResetPhoneVerification: () -> Unit = {},
    onPasswordReset: (String) -> Unit = {},
    onClearError: () -> Unit = {}
) {
    var selectedAuthTab by remember { mutableIntStateOf(0) }
    var selectedAuthMethod by remember { mutableIntStateOf(0) }
    var selectedPillar by remember { mutableIntStateOf(0) }
    var isSwahili by remember { mutableStateOf(false) }

    val brandNavyDeep = SlateNavy900
    val brandNavyMid = Color(0xFF1B3548)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(brandNavyDeep, brandNavyMid, AzureContainerDark)
                )
            )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            val isWideShowcase = maxWidth >= 860.dp

            if (isWideShowcase) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1220.dp)
                        .align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AuthHeroShowcasePane(
                        isSwahili = isSwahili,
                        onToggleLanguage = { isSwahili = !isSwahili },
                        selectedPillar = selectedPillar,
                        onSelectPillar = { selectedPillar = it },
                        modifier = Modifier
                            .weight(1.12f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    )
                    AuthPortalCard(
                        authState = authState,
                        selectedAuthTab = selectedAuthTab,
                        selectedAuthMethod = selectedAuthMethod,
                        isSwahili = isSwahili,
                        onSelectTab = {
                            selectedAuthTab = it
                            onClearError()
                        },
                        onSelectMethod = {
                            selectedAuthMethod = it
                            onClearError()
                        },
                        onGoogleSignIn = onGoogleSignIn,
                        onEmailPasswordAuth = onEmailPasswordAuth,
                        onSendPhoneCode = onSendPhoneCode,
                        onResendPhoneCode = onResendPhoneCode,
                        onVerifyPhoneCode = onVerifyPhoneCode,
                        onResetPhoneVerification = onResetPhoneVerification,
                        onPasswordReset = onPasswordReset,
                        onClearError = onClearError,
                        modifier = Modifier
                            .weight(0.88f)
                            .widthIn(max = 470.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AuthCompactHeroHeader(
                            isSwahili = isSwahili,
                            onToggleLanguage = { isSwahili = !isSwahili },
                            selectedPillar = selectedPillar,
                            onSelectPillar = { selectedPillar = it }
                        )
                        AuthPortalCard(
                            authState = authState,
                            selectedAuthTab = selectedAuthTab,
                            selectedAuthMethod = selectedAuthMethod,
                            isSwahili = isSwahili,
                            onSelectTab = {
                                selectedAuthTab = it
                                onClearError()
                            },
                            onSelectMethod = {
                                selectedAuthMethod = it
                                onClearError()
                            },
                            onGoogleSignIn = onGoogleSignIn,
                            onEmailPasswordAuth = onEmailPasswordAuth,
                            onSendPhoneCode = onSendPhoneCode,
                            onResendPhoneCode = onResendPhoneCode,
                            onVerifyPhoneCode = onVerifyPhoneCode,
                            onResetPhoneVerification = onResetPhoneVerification,
                            onPasswordReset = onPasswordReset,
                            onClearError = onClearError,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuthHeroShowcasePane(
    isSwahili: Boolean,
    onToggleLanguage: () -> Unit,
    selectedPillar: Int,
    onSelectPillar: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val activePillar = AUTH_PILLARS[selectedPillar.coerceIn(0, AUTH_PILLARS.lastIndex)]
    Column(
        modifier = modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BrandTopRibbon(isSwahili = isSwahili, onToggleLanguage = onToggleLanguage)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isSwahili) "Jukwaa Moja.\nKila Biashara." else "One Platform.\nEvery Business.",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 36.sp,
                        lineHeight = 42.sp
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = if (isSwahili) {
                        "Endesha maduka mengi, famasia, mgahawa na jumla kwa udhibiti wa stoo, ankara za kibiashara na uhasibu kamili."
                    } else {
                        "Run multi-branch retail, wholesale, pharmacy, and dining operations with atomic stock ledgers, styled invoicing, and automated double-entry accounting."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB7C6D9)
                )
            }

            FramedShowcaseArtwork(
                heightDp = 240,
                isSwahili = isSwahili
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AUTH_PILLARS.forEachIndexed { idx, pillar ->
                    val selected = idx == selectedPillar
                    Surface(
                        onClick = { onSelectPillar(idx) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) AzurePrimary500.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(
                            1.dp,
                            if (selected) AzurePrimary500 else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("auth_pillar_tab_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = pillar.icon,
                                contentDescription = null,
                                tint = if (selected) AzurePrimary500 else Color(0xFF9EB0C7),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isSwahili) pillar.titleSw else pillar.titleEn,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = activePillar to isSwahili,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "pillarDetail"
            ) { (pillar, sw) ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.07f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth()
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
                            Text(
                                text = if (sw) pillar.titleSw else pillar.titleEn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Emerald500.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, Emerald500.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = if (sw) pillar.badgeSw else pillar.badgeEn,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF6EE7B7),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = if (sw) pillar.detailSw else pillar.detailEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuthCompactHeroHeader(
    isSwahili: Boolean,
    onToggleLanguage: () -> Unit,
    selectedPillar: Int,
    onSelectPillar: (Int) -> Unit
) {
    val activePillar = AUTH_PILLARS[selectedPillar.coerceIn(0, AUTH_PILLARS.lastIndex)]
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BrandTopRibbon(isSwahili = isSwahili, onToggleLanguage = onToggleLanguage)

        FramedShowcaseArtwork(
            heightDp = 172,
            isSwahili = isSwahili
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (isSwahili) "Jukwaa Moja. Kila Biashara." else "One Platform. Every Business.",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = if (isSwahili) activePillar.detailSw else activePillar.detailEn,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFC2D0E0)
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AUTH_PILLARS.forEachIndexed { idx, pillar ->
                val selected = idx == selectedPillar
                Surface(
                    onClick = { onSelectPillar(idx) },
                    shape = RoundedCornerShape(50),
                    color = if (selected) AzurePrimary500.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.07f),
                    border = BorderStroke(
                        1.dp,
                        if (selected) AzurePrimary500 else Color.White.copy(alpha = 0.16f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("auth_pillar_tab_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = pillar.icon,
                            contentDescription = null,
                            tint = if (selected) AzurePrimary500 else Color(0xFF9EB0C7),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isSwahili) pillar.titleSw else pillar.titleEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandTopRibbon(
    isSwahili: Boolean,
    onToggleLanguage: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AzurePrimary600.copy(alpha = 0.28f),
                border = BorderStroke(1.dp, AzurePrimary500.copy(alpha = 0.65f)),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PointOfSale,
                        contentDescription = AppBrand.APP_NAME,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = AppBrand.APP_NAME,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
                color = Color.White
            )
        }

        Surface(
            onClick = onToggleLanguage,
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("auth_language_toggle")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Language,
                    contentDescription = "Switch language",
                    tint = AzurePrimary500,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isSwahili) "SW" else "EN",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun FramedShowcaseArtwork(
    heightDp: Int,
    isSwahili: Boolean
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
    ) {
        val context = LocalContext.current
        val showcaseBitmap by produceState<ImageBitmap?>(initialValue = null, context) {
            withFrameNanos { }
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeResource(
                        context.resources,
                        R.drawable.auth_showcase_1795337224172,
                        opts
                    )?.asImageBitmap()
                }.getOrNull()
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            val loadedBitmap = showcaseBitmap
            if (loadedBitmap != null) {
                Image(
                    bitmap = loadedBitmap,
                    contentDescription = "Universal POS enterprise counter, scanner, and analytics showcase",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF0D213A), Color(0xFF132D4A))
                            )
                        )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF070F1C).copy(alpha = 0.10f),
                                Color(0xFF070F1C).copy(alpha = 0.78f)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF070F1C).copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudDone,
                            contentDescription = null,
                            tint = Emerald500,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isSwahili) "Hifadhi Mtandaoni & Nje ya Mtandao" else "Offline-First • Cloud Sync",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF070F1C).copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = AzurePrimary500,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "14-Role RBAC",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuthPortalCard(
    authState: AuthUiState,
    selectedAuthTab: Int,
    selectedAuthMethod: Int,
    isSwahili: Boolean,
    onSelectTab: (Int) -> Unit,
    onSelectMethod: (Int) -> Unit,
    onGoogleSignIn: () -> Unit,
    onEmailPasswordAuth: (String, String, String, Boolean) -> Unit,
    onSendPhoneCode: (String) -> Unit,
    onResendPhoneCode: (String) -> Unit,
    onVerifyPhoneCode: (String) -> Unit,
    onResetPhoneVerification: () -> Unit,
    onPasswordReset: (String) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    val isOtpSent = !authState.phoneVerificationId.isNullOrBlank()

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, AzurePrimary500.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(AzurePrimary500, Emerald500, Color.Transparent)
                        )
                    )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.testTag("auth_session_status")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    if (authState.isLoading) AzurePrimary500 else Emerald600,
                                    CircleShape
                                )
                        )
                        Text(
                            text = if (authState.isLoading) {
                                if (isSwahili) "INATHIBITISHA" else "VERIFYING IDENTITY"
                            } else {
                                if (isSwahili) "INGIA KWENYE BIASHARA" else "MERCHANT ACCESS / 01"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.65.sp,
                            color = if (authState.isLoading) AzurePrimary600 else Emerald600,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (isSwahili) {
                            if (selectedAuthMethod == 1 || selectedAuthTab == 0) "Karibu Tena" else "Fungua Biashara"
                        } else {
                            if (selectedAuthMethod == 1 || selectedAuthTab == 0) "Workspace Access" else "Create Business"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isSwahili) {
                            "Ingia kwa barua pepe, namba ya simu, au Google"
                        } else {
                            "Sign in with Email, Phone Number, or Google"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (authState.isLoading) {
                        AzurePrimary500.copy(alpha = 0.12f)
                    } else {
                        posColors.successContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (authState.isLoading) AzurePrimary500.copy(alpha = 0.30f) else posColors.success.copy(alpha = 0.18f)
                    ),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = if (isSwahili) "Utambulisho salama" else "Secure identity",
                            tint = if (authState.isLoading) AzurePrimary600 else posColors.success,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            // Primary method switcher: Email vs Phone Number (plus Google below)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AuthMethodPill(
                        icon = Icons.Filled.Email,
                        label = if (isSwahili) "Barua pepe" else "Email",
                        selected = selectedAuthMethod == 0,
                        onClick = { onSelectMethod(0) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_method_email")
                    )
                    AuthMethodPill(
                        icon = Icons.Filled.Phone,
                        label = if (isSwahili) "Simu" else "Phone",
                        selected = selectedAuthMethod == 1,
                        onClick = { onSelectMethod(1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_method_phone")
                    )
                }
            }

            if (selectedAuthMethod == 0) {
                // Email Sign In / Sign Up segmented switcher
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AuthModePill(
                            label = if (isSwahili) "Ingia" else "Sign In",
                            selected = selectedAuthTab == 0,
                            onClick = { onSelectTab(0) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auth_tab_sign_in")
                        )
                        AuthModePill(
                            label = if (isSwahili) "Jisajili" else "Sign Up",
                            selected = selectedAuthTab == 1,
                            onClick = { onSelectTab(1) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auth_tab_sign_up")
                        )
                    }
                }

                Text(
                    text = if (selectedAuthTab == 0) {
                        if (isSwahili) {
                            "Ingia kwa barua pepe na nenosiri, au endelea na Google."
                        } else {
                            "Sign in with your email and password, or continue with Google."
                        }
                    } else {
                        if (isSwahili) {
                            "Tengeneza akaunti kwa barua pepe na nenosiri, au jisajili kwa Google."
                        } else {
                            "Create an account with email and password, or sign up with Google."
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; onClearError() },
                    enabled = !authState.isLoading,
                    label = { Text(if (isSwahili) "Barua pepe" else "Email") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("auth_email_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; onClearError() },
                    enabled = !authState.isLoading,
                    label = { Text(if (isSwahili) "Nenosiri" else "Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("auth_password_input")
                )
                if (selectedAuthTab == 1) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; onClearError() },
                        enabled = !authState.isLoading,
                        label = { Text(if (isSwahili) "Rudia nenosiri" else "Confirm password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("auth_confirm_password_input")
                    )
                }
            } else {
                Text(
                    text = if (isOtpSent) {
                        if (isSwahili) {
                            "Ingiza msimbo wa SMS uliotumwa kwenda ${authState.pendingPhoneNumber}."
                        } else {
                            "Enter the SMS verification code sent to ${authState.pendingPhoneNumber}."
                        }
                    } else {
                        if (isSwahili) {
                            "Ingiza namba yako ya simu pamoja na msimbo wa nchi (mfano +255712345678)."
                        } else {
                            "Enter your mobile number with country code (e.g. +255712345678) to verify via SMS."
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!isOtpSent) {
                    OutlinedTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it; onClearError() },
                        enabled = !authState.isLoading,
                        label = { Text(if (isSwahili) "Namba ya simu" else "Phone number") },
                        placeholder = { Text("+255712345678") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("auth_phone_input")
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, posColors.border)
                        ) {
                            Text(
                                text = authState.pendingPhoneNumber,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        TextButton(
                            enabled = !authState.isLoading,
                            onClick = {
                                otpCode = ""
                                onResetPhoneVerification()
                            },
                            modifier = Modifier.testTag("auth_phone_change_button")
                        ) {
                            Text(if (isSwahili) "Badili namba" else "Change number")
                        }
                    }
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { next -> otpCode = next.filter { it.isDigit() }.take(8); onClearError() },
                        enabled = !authState.isLoading,
                        label = { Text(if (isSwahili) "Msimbo wa SMS (OTP)" else "SMS verification code") },
                        placeholder = { Text("123456") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("auth_phone_otp_input")
                    )
                }
            }

            AnimatedVisibility(visible = !authState.errorMessage.isNullOrBlank()) {
                Surface(
                    color = posColors.dangerContainer,
                    border = BorderStroke(1.dp, posColors.danger.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_error_banner")
                        .semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    Text(
                        text = authState.errorMessage.orEmpty(),
                        color = posColors.danger,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            AnimatedVisibility(visible = !authState.noticeMessage.isNullOrBlank()) {
                Surface(
                    color = posColors.successContainer,
                    border = BorderStroke(1.dp, posColors.success.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_notice_banner")
                        .semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    Text(
                        text = authState.noticeMessage.orEmpty(),
                        color = posColors.success,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (selectedAuthMethod == 0) {
                Button(
                    onClick = {
                        onEmailPasswordAuth(email, password, confirmPassword, selectedAuthTab == 1)
                    },
                    enabled = !authState.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("email_password_auth_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AzurePrimary600)
                ) {
                    if (authState.isLoading) {
                        AuthProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .testTag("email_auth_progress_indicator"),
                            tint = Color.White,
                            contentDescription = if (isSwahili) "Inathibitisha akaunti" else "Verifying account"
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(if (isSwahili) "Inachakata..." else "Please wait...")
                    } else {
                        Text(
                            text = if (selectedAuthTab == 0) {
                                if (isSwahili) "Ingia" else "Sign in"
                            } else {
                                if (isSwahili) "Tengeneza akaunti" else "Create account"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (selectedAuthTab == 0) {
                    Text(
                        text = if (isSwahili) "Umesahau nenosiri?" else "Forgot password?",
                        color = AzurePrimary600,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .align(Alignment.End)
                            .clickable(enabled = !authState.isLoading) { onPasswordReset(email) }
                            .testTag("auth_forgot_password")
                    )
                }
            } else if (!isOtpSent) {
                Button(
                    onClick = { onSendPhoneCode(phoneNumber) },
                    enabled = !authState.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("auth_phone_send_code_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AzurePrimary600)
                ) {
                    if (authState.isLoading) {
                        AuthProgressIndicator(
                            modifier = Modifier.size(20.dp).testTag("phone_auth_progress_indicator"),
                            tint = Color.White,
                            contentDescription = if (isSwahili) "Inatuma msimbo" else "Sending SMS code"
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(if (isSwahili) "Inachakata..." else "Please wait...")
                    } else {
                        Text(
                            text = if (isSwahili) "Tuma Msimbo wa SMS" else "Send SMS Code",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Button(
                    onClick = { onVerifyPhoneCode(otpCode) },
                    enabled = !authState.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("auth_phone_verify_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AzurePrimary600)
                ) {
                    if (authState.isLoading) {
                        AuthProgressIndicator(
                            modifier = Modifier.size(20.dp).testTag("phone_auth_progress_indicator"),
                            tint = Color.White,
                            contentDescription = if (isSwahili) "Inathibitisha msimbo" else "Verifying SMS code"
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(if (isSwahili) "Inachakata..." else "Please wait...")
                    } else {
                        Text(
                            text = if (isSwahili) "Thibitisha & Ingia" else "Verify & Sign In",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                TextButton(
                    enabled = !authState.isLoading,
                    onClick = { onResendPhoneCode(authState.pendingPhoneNumber.ifBlank { phoneNumber }) },
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("auth_phone_resend_button")
                ) {
                    Text(if (isSwahili) "Tuma msimbo tena" else "Resend SMS code")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = posColors.border)
                Text(
                    text = if (isSwahili) "AU ENDELEA NA" else "OR CONTINUE WITH",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = posColors.border)
            }
            OutlinedButton(
                onClick = onGoogleSignIn,
                enabled = !authState.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("google_sign_in_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (authState.isLoading) {
                    AuthProgressIndicator(
                        modifier = Modifier.size(20.dp).testTag("google_sign_in_progress_indicator"),
                        tint = SlateNavy900,
                        contentDescription = if (isSwahili) "Inathibitisha akaunti" else "Verifying account"
                    )
                    Spacer(Modifier.width(10.dp))
                } else {
                    Surface(shape = CircleShape, color = Color.White, modifier = Modifier.size(24.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            GoogleGEmblem(modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = if (selectedAuthTab == 0) "Sign in with Google" else "Sign up with Google",
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Compact enterprise readiness strip
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PortalReadinessTag(Icons.Filled.Storefront, if (isSwahili) "Matawi & Duka" else "Multi-Branch")
                PortalReadinessTag(Icons.Filled.ReceiptLong, if (isSwahili) "Excel & PDF" else "Excel & PDF")
                PortalReadinessTag(Icons.Filled.Security, if (isSwahili) "Ukaguzi wa Leja" else "Audit Trail")
            }

            HorizontalDivider(color = posColors.border)

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Universal POS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Developed by Altavox Tech",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }

        }
    }
}

@Composable
private fun AuthMethodPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) AzurePrimary600 else LocalPosColors.current.mutedText,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) AzurePrimary600 else LocalPosColors.current.mutedText
            )
        }
    }
}

@Composable
private fun AuthModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) AzurePrimary600 else LocalPosColors.current.mutedText
            )
        }
    }
}

@Composable
private fun PortalReadinessTag(icon: ImageVector, label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, LocalPosColors.current.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Emerald600,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GoogleGEmblem(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        // Google Blue right & top-right arc + crossbar
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -35f,
            sweepAngle = 82f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Google Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 47f,
            sweepAngle = 98f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Google Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 145f,
            sweepAngle = 68f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Google Red top arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 213f,
            sweepAngle = 112f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue horizontal bar inside G
        val midY = size.height * 0.50f
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.52f, midY),
            end = Offset(size.width - inset * 0.6f, midY),
            strokeWidth = strokeWidth * 0.92f,
            cap = StrokeCap.Butt
        )
    }
}
