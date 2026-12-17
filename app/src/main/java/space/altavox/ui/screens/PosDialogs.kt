package space.altavox.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.domain.finance.PaymentMethod
import space.altavox.domain.finance.PromoCodeValidation
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.finance.PhoneNormalizer
import space.altavox.domain.finance.QuickCashTenderCalculator
import space.altavox.domain.finance.SplitPaymentEntry
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.ReturnLineItem
import space.altavox.domain.model.RepeatVisitCoupon
import space.altavox.domain.model.Sale
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.components.BusinessLogoUtils
import space.altavox.ui.components.ContactPhonePickerIconButton
import space.altavox.ui.components.ManagerPinOverrideDialog
import space.altavox.ui.components.PosNumericKeypad
import space.altavox.data.security.PosPreferencesStore
import space.altavox.ui.export.NumberToWordsConverter
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.export.UniversalInvoiceTemplateEngine
import space.altavox.ui.export.UniversalInvoiceTemplateStyle
import space.altavox.ui.hardware.ReceiptPrinterStatusPill
import space.altavox.ui.hardware.ReceiptPrinterUtilityDialog
import space.altavox.ui.hardware.rememberSeamlessReceiptPrinter
import space.altavox.ui.screens.engines.QrMatrixCanvas
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

internal object CheckoutValidationHelper {
    private val RAW_CARD_PAN_REGEX = Regex("(?:\\d[ -]?){13,19}")

    fun containsRawCardNumber(input: String): Boolean =
        RAW_CARD_PAN_REGEX.containsMatchIn(input.trim())

    fun isMobileMoneyRefValid(method: PaymentMethod, ref: String, requireRef: Boolean): Boolean {
        if (!method.isMobileMoney || !requireRef) return true
        return ref.trim().length >= 3
    }

    fun isCardRefSafe(method: PaymentMethod, ref: String): Boolean {
        if (method != PaymentMethod.CARD) return true
        return !containsRawCardNumber(ref)
    }

    fun remainingCreditLimitMinor(customer: Customer?): Long {
        if (customer == null) return 0L
        return (customer.creditLimitMinor - customer.outstandingBalanceMinor).coerceAtLeast(0L)
    }

    /**
     * Sanitizes direct keyboard input for payment amounts while allowing empty input during typing,
     * preserving at most one decimal point and two fractional digits for decimal currencies, and
     * stripping redundant leading zeros.
     */
    fun sanitizePaymentAmountInput(raw: String, allowDecimal: Boolean, maxIntegerDigits: Int = 12): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val builder = StringBuilder()
        var seenDot = false
        var intDigits = 0
        var fracDigits = 0
        for (ch in trimmed) {
            when {
                ch in '0'..'9' -> {
                    if (seenDot) {
                        if (fracDigits < 2) {
                            builder.append(ch)
                            fracDigits++
                        }
                    } else if (intDigits < maxIntegerDigits) {
                        builder.append(ch)
                        intDigits++
                    }
                }
                allowDecimal && ch == '.' && !seenDot -> {
                    if (builder.isEmpty()) {
                        builder.append('0')
                        intDigits = 1
                    }
                    builder.append('.')
                    seenDot = true
                }
            }
        }
        val result = builder.toString()
        if (result.isEmpty()) return ""
        val dotIdx = result.indexOf('.')
        val intPart = if (dotIdx >= 0) result.substring(0, dotIdx) else result
        val fracPart = if (dotIdx >= 0) result.substring(dotIdx) else ""
        val normalizedInt = intPart.trimStart('0').ifEmpty { "0" }
        return normalizedInt + fracPart
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CheckoutDialog(
    currency: String,
    totalMinor: Long,
    isOfflineMode: Boolean,
    hasCustomer: Boolean,
    requiresPrescription: Boolean = false,
    tableNames: List<String> = emptyList(),
    selectedCustomer: Customer? = null,
    loyaltyPointsRedeemed: Long = 0L,
    customers: List<Customer> = emptyList(),
    onRecognizedCustomer: (Customer) -> Unit = {},
    onLookupRepeatVisitCoupon: suspend (String, String) -> Result<RepeatVisitCoupon> = { _, _ -> Result.failure(IllegalStateException("Coupon lookup unavailable.")) },
    onApplyRepeatVisitCouponDiscount: (discountMinor: Long, discountPercent: Int, codeLabel: String) -> Unit = { _, _, _ -> },
    onConfirmSaleWithCustomer: ((List<SplitPaymentEntry>, String, String, String, String, String, Boolean) -> Unit)? = null,
    onConfirmSaleSaveOnlyWithCustomer: ((List<SplitPaymentEntry>, String, String, String, String, String, Boolean) -> Unit)? = null,
    currentCartDiscountMinor: Long = 0L,
    currentCartDiscountPercent: Int = 0,
    discountBaseMinor: Long = totalMinor,
    promoCodes: List<space.altavox.domain.model.BusinessPromoCode> = space.altavox.domain.model.BusinessPromoDefaults.codes,
    businessTimeZone: String = "UTC",
    loyaltyPointValueMinor: Long = 100L,
    effectiveDiscountMinor: Long = currentCartDiscountMinor,
    isSwahili: Boolean = false,
    onApplyManualDiscount: (discountMinor: Long, discountPercent: Int, pinOverrideAuthorized: Boolean) -> Unit = { _, _, _ -> },
    onRedeemLoyaltyPoints: (points: Long, discountMinor: Long) -> Unit = { _, _ -> },
    onApplyPromoDiscount: (discountMinor: Long, discountPercent: Int, codeLabel: String) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
    onConfirmSaleSaveOnly: ((payments: List<SplitPaymentEntry>, note: String, prescriptionRef: String, tableName: String) -> Unit)? = null,
    onConfirmSale: (payments: List<SplitPaymentEntry>, note: String, prescriptionRef: String, tableName: String) -> Unit,
    requireMobileMoneyRef: Boolean = false,
    hasApplyCreditPermission: Boolean = true,
    defaultDueDateIso: String = "",
    defaultCreditTermsDays: Int = 14,
    onDueDateChanged: (String) -> Unit = {},
    onConfirmSaleWithCreditMeta: ((List<SplitPaymentEntry>, String, String, String, String, String, Boolean, Long, Boolean, Boolean) -> Unit)? = null,
    customerSales: List<Sale> = emptyList(),
    onVerifyManagerPin: ((String, (Boolean) -> Unit) -> Unit)? = null
) {
    val posColors = LocalPosColors.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val twoDec = MoneyFormatter.isTwoDecimalCurrency(currency)
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var amountEditedManually by remember { mutableStateOf(false) }
    var amountInput by remember {
        mutableStateOf(MoneyFormatter.minorToPlainInput(totalMinor, currency))
    }
    var refInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var walkInCustomerNameInput by remember { mutableStateOf("") }
    var walkInCustomerPhoneInput by remember { mutableStateOf("") }
    var allowSeparateSharedPhone by remember { mutableStateOf(false) }
    var showCustomerQuickSearch by remember { mutableStateOf(false) }
    var customerSearchQuery by remember { mutableStateOf("") }
    var marketingConsent by remember { mutableStateOf(false) }
    var promoInput by remember { mutableStateOf("") }
    var promoStatus by remember { mutableStateOf<String?>(null) }
    var couponLookupInProgress by remember { mutableStateOf(false) }
    var discountAsPercent by remember { mutableStateOf(currentCartDiscountPercent > 0) }
    var discountInput by remember {
        mutableStateOf(if (currentCartDiscountPercent > 0) currentCartDiscountPercent.toString() else currentCartDiscountMinor.toString())
    }
    var pointsToRedeemInput by remember { mutableStateOf(if (loyaltyPointsRedeemed > 0L) loyaltyPointsRedeemed.toString() else "") }
    var prescriptionRef by remember { mutableStateOf("") }
    var selectedTable by remember { mutableStateOf("") }
    val splitEntries = remember { mutableStateListOf<SplitPaymentEntry>() }
    var markRemainingAsCredit by remember { mutableStateOf(false) }
    var dueDateInput by remember(defaultDueDateIso, defaultCreditTermsDays) {
        mutableStateOf(
            defaultDueDateIso.ifBlank {
                LocalDate.now().plusDays(defaultCreditTermsDays.coerceIn(1, 365).toLong()).toString()
            }
        )
    }
    var reminderOption by remember { mutableStateOf("DUE_MORNING") } // NONE, DUE_MORNING, TOMORROW_9AM, PLUS_3D_9AM
    var creditOverrideApproved by remember { mutableStateOf(false) }
    var showCreditPinDialog by remember { mutableStateOf(false) }
    var discountPinRequest by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var showExtrasSection by remember { mutableStateOf(requiresPrescription || tableNames.isNotEmpty()) }
    var pendingCreditAfterCustomer by remember { mutableStateOf(false) }
    val bodyScrollState = rememberScrollState()
    var customerCardOffsetPx by remember { mutableStateOf(0) }

    LaunchedEffect(totalMinor) {
        if (!amountEditedManually && splitEntries.isEmpty()) {
            amountInput = MoneyFormatter.minorToPlainInput(totalMinor, currency)
        }
    }

    val normalizedWalkInPhone = remember(walkInCustomerPhoneInput) {
        PhoneNormalizer.toE164Tz(walkInCustomerPhoneInput)
    }
    val walkInPhoneInvalid = walkInCustomerPhoneInput.isNotBlank() && normalizedWalkInPhone == null
    val phoneMatches = remember(walkInCustomerPhoneInput, customers, selectedCustomer?.id) {
        CustomerDebtEngine.findPhoneConflicts(walkInCustomerPhoneInput, customers, selectedCustomer?.id)
    }
    val effectiveHasCustomer = hasCustomer ||
        selectedCustomer != null ||
        walkInCustomerNameInput.trim().isNotEmpty() ||
        normalizedWalkInPhone != null

    val enteredMinor = MoneyFormatter.parseInputToMinor(amountInput, currency)
    val currentSplitRefValid = CheckoutValidationHelper.isMobileMoneyRefValid(selectedMethod, refInput, requireMobileMoneyRef) &&
        CheckoutValidationHelper.isCardRefSafe(selectedMethod, refInput)
    val effectivePayments: List<SplitPaymentEntry> = remember(
        splitEntries.toList(),
        selectedMethod,
        enteredMinor,
        refInput,
        currentSplitRefValid,
        markRemainingAsCredit,
        totalMinor,
        effectiveHasCustomer
    ) {
        val baseList = if (splitEntries.isEmpty()) {
            if (enteredMinor > 0L) listOf(SplitPaymentEntry(selectedMethod, enteredMinor, refInput.trim()))
            else emptyList()
        } else {
            val committed = splitEntries.toList()
            val committedSum = committed.sumOf { it.amountMinor }
            if (!markRemainingAsCredit &&
                committedSum < totalMinor &&
                enteredMinor > 0L &&
                currentSplitRefValid
            ) {
                committed + SplitPaymentEntry(selectedMethod, enteredMinor, refInput.trim())
            } else {
                committed
            }
        }
        if (markRemainingAsCredit && effectiveHasCustomer) {
            val covered = baseList.sumOf { it.amountMinor }
            val rem = (totalMinor - covered).coerceAtLeast(0L)
            if (rem > 0L) {
                baseList + SplitPaymentEntry(PaymentMethod.CUSTOMER_CREDIT, rem, "CREDIT")
            } else baseList
        } else baseList
    }

    val calcResult = PosCalculator.calculatePayments(
        totalDueMinor = totalMinor,
        payments = effectivePayments
    )

    val adapterPreview = remember(selectedMethod) { PaymentGatewayRegistry.adapterFor(selectedMethod) }
    val rxSatisfied = !requiresPrescription || prescriptionRef.trim().isNotEmpty()

    val momoMissingRef = effectivePayments.any {
        it.amountMinor > 0L && !CheckoutValidationHelper.isMobileMoneyRefValid(it.method, it.reference, requireMobileMoneyRef)
    }
    val cardPanBlocked = effectivePayments.any {
        !CheckoutValidationHelper.isCardRefSafe(it.method, it.reference)
    } || !CheckoutValidationHelper.isCardRefSafe(selectedMethod, refInput)

    val creditAllocatedMinor = effectivePayments
        .filter { it.method == PaymentMethod.CUSTOMER_CREDIT }
        .sumOf { it.amountMinor }
    val usesCredit = creditAllocatedMinor > 0L || selectedMethod == PaymentMethod.CUSTOMER_CREDIT
    val openCustomerBills = remember(selectedCustomer?.id, customerSales) {
        val custId = selectedCustomer?.id
        if (custId.isNullOrBlank()) emptyList()
        else customerSales.filter { s ->
            s.customerId == custId &&
                s.status in setOf("COMPLETED", "PARTIALLY_REFUNDED") &&
                ((s.totalMinor - s.paidMinor).coerceAtLeast(s.dueAmountMinor)) > 0L
        }.map { s ->
            val unpaid = (s.totalMinor - s.paidMinor).coerceAtLeast(s.dueAmountMinor).coerceAtLeast(0L)
            space.altavox.domain.finance.OpenBill(
                partyId = s.customerId,
                partyName = s.customerName,
                reference = s.receiptNumber,
                dueDateIso = s.dueDateIso,
                balanceMinor = unpaid
            )
        }
    }
    val creditAssessment = remember(selectedCustomer?.id, creditAllocatedMinor, openCustomerBills) {
        space.altavox.domain.finance.CreditControlEngine.assessCheckoutCredit(
            customerId = selectedCustomer?.id,
            creditLimitMinor = selectedCustomer?.creditLimitMinor ?: 0L,
            outstandingMinor = selectedCustomer?.outstandingBalanceMinor ?: 0L,
            newCreditChargeMinor = creditAllocatedMinor,
            customerOpenSales = openCustomerBills
        )
    }
    val remainingCreditLimit = CheckoutValidationHelper.remainingCreditLimitMinor(selectedCustomer)
    val accountIneligible = selectedCustomer != null && (!selectedCustomer.creditEligible || selectedCustomer.status in setOf("ON_HOLD", "SUSPENDED"))
    val creditLimitExceeded = selectedCustomer != null && selectedCustomer.creditLimitMinor > 0L && creditAllocatedMinor > remainingCreditLimit
    val hasOverdueInvoices = creditAssessment.overdueInvoiceCount > 0
    val creditPermissionMissing = creditAllocatedMinor > 0L && !hasApplyCreditPermission
    val creditNeedsOverride = creditAllocatedMinor > 0L && (accountIneligible || creditLimitExceeded || hasOverdueInvoices || creditPermissionMissing) && !creditOverrideApproved
    val creditSatisfied = if (creditAllocatedMinor <= 0L) true else (effectiveHasCustomer && !creditNeedsOverride)
    val unpaidMinor = calcResult.creditChargeMinor.takeIf { it > 0L } ?: calcResult.balanceDueMinor
    val rawPaymentStatus = CustomerDebtEngine.resolvePaymentStatus(
        totalMinor = totalMinor,
        paidMinor = calcResult.settledCashAndNonCashMinor,
        dueAmountMinor = unpaidMinor
    )
    val paymentStatusLabel = when (rawPaymentStatus) {
        "PAID" -> if (isSwahili) "IMELIPWA" else "PAID"
        "PARTIALLY_PAID" -> if (isSwahili) "SEHEMU" else "PARTIALLY PAID"
        "UNPAID" -> if (isSwahili) "HAIJALIPWA" else "UNPAID"
        else -> rawPaymentStatus.replace("_", " ")
    }

    LaunchedEffect(effectiveHasCustomer, pendingCreditAfterCustomer, unpaidMinor) {
        if (unpaidMinor <= 0L) {
            pendingCreditAfterCustomer = false
        } else if (effectiveHasCustomer && pendingCreditAfterCustomer) {
            markRemainingAsCredit = true
            pendingCreditAfterCustomer = false
        }
    }

    val resolvedReminderEpochMs = remember(usesCredit, calcResult.creditChargeMinor, dueDateInput, reminderOption) {
        if (calcResult.creditChargeMinor <= 0L || reminderOption == "NONE") 0L
        else {
            val zone = ZoneId.systemDefault()
            val targetDate = when (reminderOption) {
                "TOMORROW_9AM" -> LocalDate.now().plusDays(1)
                "PLUS_3D_9AM" -> LocalDate.now().plusDays(3)
                else -> runCatching { LocalDate.parse(dueDateInput.take(10)) }.getOrElse { LocalDate.now().plusDays(1) }
            }
            targetDate.atTime(LocalTime.of(9, 0)).atZone(zone).toInstant().toEpochMilli()
        }
    }

    val canCompletePay = (calcResult.isFullyCovered || (markRemainingAsCredit && effectiveHasCustomer)) &&
        !calcResult.isOverpaymentBlocked &&
        rxSatisfied &&
        !momoMissingRef &&
        !cardPanBlocked &&
        !walkInPhoneInvalid &&
        creditSatisfied

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .heightIn(max = 650.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSwahili) "Kamilisha Malipo" else "Complete Payment",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = when {
                            unpaidMinor <= 0L && calcResult.settledCashAndNonCashMinor >= totalMinor -> posColors.successContainer
                            calcResult.settledCashAndNonCashMinor > 0L -> posColors.warningContainer
                            else -> MaterialTheme.colorScheme.errorContainer
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.testTag("checkout_payment_status_badge")
                    ) {
                        Text(
                            text = paymentStatusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                // Always visible sticky KPI bar: Total Amount | Amount Paid | Remaining (Debt) + editable input
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (unpaidMinor > 0L) posColors.warning.copy(alpha = 0.6f) else posColors.border),
                    modifier = Modifier.fillMaxWidth().testTag("checkout_kpi_bar")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(if (isSwahili) "Jumla" else "Total Amount", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                Text(
                                    text = MoneyFormatter.format(totalMinor, currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("checkout_amount_due")
                                )
                            }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (isSwahili) "Imelipwa" else "Amount Paid", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                Text(
                                    text = MoneyFormatter.format(calcResult.settledCashAndNonCashMinor, currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = posColors.success,
                                    modifier = Modifier.testTag("checkout_paid_so_far")
                                )
                            }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (unpaidMinor > 0L) {
                                        if (isSwahili) "Baki (Deni)" else "Remaining (Debt)"
                                    } else {
                                        if (isSwahili) "Salio" else "Remaining"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (unpaidMinor > 0L) posColors.danger else posColors.mutedText
                                )
                                Text(
                                    text = MoneyFormatter.format(unpaidMinor, currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (unpaidMinor > 0L) posColors.danger else posColors.success,
                                    modifier = Modifier.testTag("checkout_balance_due")
                                )
                            }
                        }
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { raw ->
                                val sanitized = CheckoutValidationHelper.sanitizePaymentAmountInput(raw, allowDecimal = twoDec)
                                amountEditedManually = true
                                amountInput = sanitized
                                if (selectedMethod == PaymentMethod.CUSTOMER_CREDIT &&
                                    MoneyFormatter.parseInputToMinor(sanitized, currency) > 0L
                                ) {
                                    selectedMethod = PaymentMethod.CASH
                                }
                            },
                            label = {
                                Text(
                                    if (splitEntries.isEmpty()) {
                                        if (isSwahili) "Kiasi kilicholipwa ($currency)" else "Amount paid ($currency)"
                                    } else {
                                        if (isSwahili) "Malipo ya sasa — ${selectedMethod.label} ($currency)" else "Current payment — ${selectedMethod.label} ($currency)"
                                    }
                                )
                            },
                            placeholder = { Text("0") },
                            prefix = { Text("$currency ") },
                            trailingIcon = {
                                if (amountInput.isNotEmpty() && amountInput != "0") {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            amountEditedManually = true
                                            amountInput = ""
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("checkout_amount_paid_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = if (isSwahili) "Futa kiasi" else "Clear amount",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            isError = calcResult.isOverpaymentBlocked,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (twoDec) KeyboardType.Decimal else KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("checkout_amount_paid_input")
                        )
                        if (unpaidMinor > 0L) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_remaining_debt_banner"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        !effectiveHasCustomer ->
                                            if (isSwahili) "Baki kama deni — weka mteja kuendelea" else "Remaining as debt — add customer to continue"
                                        markRemainingAsCredit ->
                                            if (isSwahili) "Baki hili litarekodiwa kama deni la mteja" else "Remaining balance will be recorded as debt"
                                        else ->
                                            if (isSwahili) "Rekodi baki hili kama deni la mteja?" else "Record remaining balance as debt?"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (markRemainingAsCredit && effectiveHasCustomer) posColors.warning else posColors.danger,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                when {
                                    !effectiveHasCustomer -> {
                                        TextButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showCustomerQuickSearch = true
                                                pendingCreditAfterCustomer = true
                                                coroutineScope.launch { bodyScrollState.animateScrollTo(customerCardOffsetPx) }
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("checkout_kpi_add_customer_button")
                                        ) {
                                            Text(if (isSwahili) "Weka Mteja" else "Add Customer", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    !markRemainingAsCredit -> {
                                        TextButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                markRemainingAsCredit = true
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("checkout_kpi_record_debt_button")
                                        ) {
                                            Text(if (isSwahili) "Rekodi Deni" else "Record Debt", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(bodyScrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, posColors.border),
                        modifier = Modifier.fillMaxWidth().testTag("checkout_discount_line")
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(if (isSwahili) "Punguzo / Discount" else "Discount", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(MoneyFormatter.format(effectiveDiscountMinor, currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(selected = !discountAsPercent, onClick = {
                                        discountAsPercent = false
                                        discountInput = currentCartDiscountMinor.toString()
                                    }, label = { Text(if (isSwahili) "Kiasi" else "Amount") })
                                    FilterChip(selected = discountAsPercent, onClick = {
                                        discountAsPercent = true
                                        discountInput = currentCartDiscountPercent.toString()
                                    }, label = { Text("%") })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = discountInput,
                                    onValueChange = { discountInput = it.filter { character -> character.isDigit() } },
                                    label = { Text(if (discountAsPercent) (if (isSwahili) "Punguzo %" else "Discount %") else (if (isSwahili) "Punguzo la kiasi" else "Discount amount")) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("checkout_discount_input")
                                )
                                Column(horizontalAlignment = Alignment.End) {
                                    OutlinedButton(onClick = {
                                        val value = discountInput.toLongOrNull() ?: 0L
                                        onApplyManualDiscount(if (discountAsPercent) 0L else value, if (discountAsPercent) value.coerceIn(0L, 100L).toInt() else 0, false)
                                    }, modifier = Modifier.testTag("checkout_apply_discount_button")) {
                                        Text(if (isSwahili) "Tumia" else "Apply")
                                    }
                                    if (onVerifyManagerPin != null) {
                                        TextButton(onClick = {
                                            val value = discountInput.toLongOrNull() ?: 0L
                                            discountPinRequest = (if (discountAsPercent) 0L else value) to (if (discountAsPercent) value.coerceIn(0L, 100L).toInt() else 0)
                                        }, modifier = Modifier.testTag("checkout_discount_manager_pin_button")) {
                                            Text(if (isSwahili) "PIN ya Meneja" else "Manager PIN")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Inline Customer & Credit Selector (always accessible without opening Extras)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, posColors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { customerCardOffsetPx = it.positionInParent().y.toInt() }
                            .testTag("checkout_customer_selector_card")
                    ) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = selectedCustomer?.let { "${it.name} (${it.phone.ifBlank { "No phone" }})" }
                                            ?: walkInCustomerNameInput.takeIf { it.isNotBlank() }?.let { "New: $it" }
                                            ?: if (isSwahili) "Mteja: Rejareja (Walk-in)" else "Customer: Walk-in (Cash)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (selectedCustomer != null) {
                                        Text(
                                            text = "Balance: ${MoneyFormatter.format(selectedCustomer.outstandingBalanceMinor, currency)} • Limit: ${MoneyFormatter.format(selectedCustomer.creditLimitMinor, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val next = !showCustomerQuickSearch
                                        showCustomerQuickSearch = next
                                        if (!next) pendingCreditAfterCustomer = false
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_toggle_customer_picker")
                                ) {
                                    Text(
                                        when {
                                            showCustomerQuickSearch -> if (isSwahili) "Ficha" else "Hide"
                                            selectedCustomer != null -> if (isSwahili) "Badili" else "Change"
                                            else -> if (isSwahili) "Chagua / Ongeza" else "Select / Add"
                                        }
                                    )
                                }
                            }
                            if (showCustomerQuickSearch) {
                                OutlinedTextField(
                                    value = customerSearchQuery,
                                    onValueChange = { customerSearchQuery = it },
                                    label = { Text(if (isSwahili) "Tafuta mteja (jina / +255 / 07...)" else "Search customer (name / phone)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("checkout_customer_search_input")
                                )
                                val normQ = PhoneNormalizer.normalizeForSearch(customerSearchQuery)
                                val hits = remember(customers, customerSearchQuery, normQ) {
                                    customers.filter { c ->
                                        customerSearchQuery.isBlank() ||
                                            c.name.contains(customerSearchQuery.trim(), ignoreCase = true) ||
                                            c.phone.contains(customerSearchQuery.trim(), ignoreCase = true) ||
                                            (normQ.isNotBlank() && PhoneNormalizer.normalizeForSearch(c.phone).contains(normQ))
                                    }.take(4)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    hits.forEach { hit ->
                                        FilterChip(
                                            selected = selectedCustomer?.id == hit.id,
                                            onClick = {
                                                onRecognizedCustomer(hit)
                                                showCustomerQuickSearch = false
                                            },
                                            label = { Text("${hit.name} (${hit.phone.ifBlank { "No tel" }})", style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_customer_hit_${hit.id}")
                                        )
                                    }
                                }
                                if (selectedCustomer == null) {
                                    OutlinedTextField(
                                        value = walkInCustomerNameInput,
                                        onValueChange = { walkInCustomerNameInput = it.take(120) },
                                        label = { Text(if (isSwahili) "Au andika jina jipya la mteja" else "Or enter new customer name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("checkout_quick_customer_name")
                                    )
                                    OutlinedTextField(
                                        value = walkInCustomerPhoneInput,
                                        onValueChange = { raw ->
                                            walkInCustomerPhoneInput = raw.take(40)
                                            allowSeparateSharedPhone = false
                                        },
                                        label = { Text(if (isSwahili) "Simu (andika au chagua, +255 / 07...)" else "Phone (type or pick, +255 / 07...)") },
                                        trailingIcon = {
                                            ContactPhonePickerIconButton(
                                                isSwahili = isSwahili,
                                                tag = "checkout_quick_phone_book_button",
                                                onContactPicked = { picked ->
                                                    walkInCustomerPhoneInput = picked.phone.take(40)
                                                    allowSeparateSharedPhone = false
                                                    if (walkInCustomerNameInput.isBlank() && picked.displayName.isNotBlank()) {
                                                        walkInCustomerNameInput = picked.displayName.take(120)
                                                    }
                                                }
                                            )
                                        },
                                        isError = walkInPhoneInvalid,
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        modifier = Modifier.fillMaxWidth().testTag("checkout_quick_customer_phone")
                                    )
                                    if (phoneMatches.isNotEmpty() && !allowSeparateSharedPhone) {
                                        Surface(
                                            color = posColors.warningContainer,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth().testTag("checkout_shared_phone_warning")
                                        ) {
                                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = "Phone matches existing customer: ${phoneMatches.first().customer.name}.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = posColors.warning
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            onRecognizedCustomer(phoneMatches.first().customer)
                                                            walkInCustomerNameInput = ""
                                                            walkInCustomerPhoneInput = ""
                                                            showCustomerQuickSearch = false
                                                        },
                                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_use_matched_customer")
                                                    ) { Text("Use Existing", style = MaterialTheme.typography.labelSmall) }
                                                    TextButton(
                                                        onClick = { allowSeparateSharedPhone = true },
                                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_allow_shared_phone")
                                                    ) { Text("Save Separate Profile", style = MaterialTheme.typography.labelSmall) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PaymentMethod.entries.forEach { method ->
                            val enabled = method != PaymentMethod.CUSTOMER_CREDIT || effectiveHasCustomer
                            FilterChip(
                                selected = selectedMethod == method,
                                onClick = {
                                    if (enabled) {
                                        selectedMethod = method
                                        if (method == PaymentMethod.CUSTOMER_CREDIT) {
                                            markRemainingAsCredit = true
                                            if (!amountEditedManually && splitEntries.isEmpty()) {
                                                amountInput = "0"
                                            }
                                        } else {
                                            markRemainingAsCredit = false
                                        }
                                    }
                                },
                                enabled = enabled,
                                label = { Text(method.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pay_method_${method.name.lowercase()}")
                            )
                        }
                    }
                    if (effectiveHasCustomer) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = !markRemainingAsCredit && calcResult.creditChargeMinor == 0L,
                                onClick = {
                                    markRemainingAsCredit = false
                                    if (selectedMethod == PaymentMethod.CUSTOMER_CREDIT) selectedMethod = PaymentMethod.CASH
                                    amountEditedManually = false
                                    amountInput = MoneyFormatter.minorToPlainInput((totalMinor - splitEntries.sumOf { it.amountMinor }).coerceAtLeast(0L), currency)
                                },
                                label = { Text(if (isSwahili) "Malipo Kamili" else "Full Payment", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_mode_full_pay")
                            )
                            FilterChip(
                                selected = markRemainingAsCredit && calcResult.settledCashAndNonCashMinor > 0L,
                                onClick = {
                                    if (selectedMethod == PaymentMethod.CUSTOMER_CREDIT) selectedMethod = PaymentMethod.CASH
                                    markRemainingAsCredit = true
                                    if (enteredMinor >= totalMinor) {
                                        amountEditedManually = true
                                        amountInput = "0"
                                    }
                                },
                                label = { Text(if (isSwahili) "Sehemu + Mkopo" else "Partial + Credit", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_mode_partial_credit")
                            )
                            FilterChip(
                                selected = markRemainingAsCredit && calcResult.settledCashAndNonCashMinor == 0L && calcResult.creditChargeMinor > 0L,
                                onClick = {
                                    splitEntries.clear()
                                    selectedMethod = PaymentMethod.CUSTOMER_CREDIT
                                    markRemainingAsCredit = true
                                    amountEditedManually = true
                                    amountInput = "0"
                                },
                                label = { Text(if (isSwahili) "Mkopo Wote (0)" else "Full Credit (0 Paid)", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_mode_full_credit")
                            )
                        }
                    }

                    if (selectedMethod == PaymentMethod.CASH) {
                        val targetForExact = if (splitEntries.isEmpty()) totalMinor else (totalMinor - splitEntries.sumOf { it.amountMinor }).coerceAtLeast(0L)
                        val smartAmounts = remember(targetForExact, currency) {
                            QuickCashTenderCalculator.suggestAdditionalTenders(
                                targetMinor = targetForExact,
                                currency = currency,
                                maxSuggestions = 4
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    amountEditedManually = true
                                    amountInput = MoneyFormatter.minorToPlainInput(targetForExact, currency)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("quick_cash_exact")
                            ) {
                                Text(
                                    if (isSwahili) "Kamili" else "Exact",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            smartAmounts.forEach { amt ->
                                val label = QuickCashTenderCalculator.formatCompactLabel(amt, currency)
                                FilledTonalButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        amountEditedManually = true
                                        amountInput = MoneyFormatter.minorToPlainInput(amt, currency)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("quick_cash_$amt")
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        if (calcResult.changeDueMinor > 0L) {
                            Surface(
                                color = posColors.successContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (isSwahili) "Chenji ya Kurudisha" else "Change Due",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = posColors.success
                                    )
                                    Text(
                                        text = MoneyFormatter.format(calcResult.changeDueMinor, currency),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = posColors.success,
                                        modifier = Modifier.testTag("checkout_change_due")
                                    )
                                }
                            }
                        }
                    }

                    if (selectedMethod.isMobileMoney) {
                        Surface(
                            color = posColors.warningContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, posColors.warning.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth().testTag("checkout_mobile_money_status")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isOfflineMode) Icons.Filled.CloudOff else Icons.Filled.WarningAmber,
                                    contentDescription = if (isOfflineMode) "Offline payment" else "Verification required",
                                    tint = posColors.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (isOfflineMode) "OFFLINE · RECONCILIATION REQUIRED" else "${selectedMethod.label.uppercase()} · ${adapterPreview.configStatus.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = posColors.warning
                                    )
                                    Text(
                                        text = if (isOfflineMode) {
                                            "${selectedMethod.label}: Offline — marked RECONCILIATION_REQUIRED."
                                        } else {
                                            "${selectedMethod.label} (${adapterPreview.configStatus.name})${if (requireMobileMoneyRef) " — Transaction Ref required before confirming." else ""}"
                                        },
                                        color = posColors.warning,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    if (usesCredit && effectiveHasCustomer) {
                        val custDisplayName = selectedCustomer?.name ?: walkInCustomerNameInput.ifBlank { "New Credit Customer" }
                        val custPhoneDisplay = selectedCustomer?.phone?.ifBlank { "No phone" } ?: walkInCustomerPhoneInput.ifBlank { "No phone" }
                        Surface(
                            color = if (creditNeedsOverride) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("checkout_credit_panel")
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Credit: $custDisplayName ($custPhoneDisplay)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (selectedCustomer != null) {
                                    Text(
                                        text = "Credit Limit: ${MoneyFormatter.format(selectedCustomer.creditLimitMinor, currency)} • Remaining: ${MoneyFormatter.format(remainingCreditLimit, currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.testTag("checkout_credit_remaining")
                                    )
                                }
                                Text(
                                    text = if (isSwahili) "Tarehe ya Mwisho & Ukumbusho" else "Due Date & Smart Reminder",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(0 to "Today", 3 to "+3d", 7 to "+7d", 14 to "+14d", 30 to "+30d").forEach { (days, lbl) ->
                                        val iso = LocalDate.now().plusDays(days.toLong()).toString()
                                        FilterChip(
                                            selected = dueDateInput == iso,
                                            onClick = {
                                                dueDateInput = iso
                                                onDueDateChanged(iso)
                                            },
                                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_due_preset_$days")
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = dueDateInput,
                                    onValueChange = {
                                        dueDateInput = it.take(10)
                                        onDueDateChanged(dueDateInput)
                                    },
                                    label = { Text(if (isSwahili) "Tarehe ya malipo (YYYY-MM-DD)" else "Due Date (YYYY-MM-DD)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("checkout_due_date_input")
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(
                                        "DUE_MORNING" to "Due 9AM",
                                        "TOMORROW_9AM" to "Tomorrow 9AM",
                                        "PLUS_3D_9AM" to "+3d 9AM",
                                        "NONE" to "No Auto Reminder"
                                    ).forEach { (opt, lbl) ->
                                        FilterChip(
                                            selected = reminderOption == opt,
                                            onClick = { reminderOption = opt },
                                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_reminder_opt_${opt.lowercase()}")
                                        )
                                    }
                                }
                                if (hasOverdueInvoices) {
                                    Text(
                                        text = if (isSwahili) {
                                            "Onyo: Mteja ana ankara ${creditAssessment.overdueInvoiceCount} zilizochelewa (${MoneyFormatter.format(creditAssessment.overdueBalanceMinor, currency)})."
                                        } else {
                                            "Overdue warning: ${creditAssessment.overdueInvoiceCount} overdue invoice(s) totaling ${MoneyFormatter.format(creditAssessment.overdueBalanceMinor, currency)}."
                                        },
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.testTag("checkout_overdue_warning")
                                    )
                                }
                                if (creditNeedsOverride) {
                                    val reasonText = buildString {
                                        if (accountIneligible) append("Account credit disabled or ${selectedCustomer?.status}. ")
                                        if (creditPermissionMissing) append("Role lacks APPLY_CREDIT. ")
                                        if (creditLimitExceeded) {
                                            val over = creditAllocatedMinor - remainingCreditLimit
                                            append("Exceeds remaining credit limit by ${MoneyFormatter.format(over, currency)}. ")
                                        }
                                        if (hasOverdueInvoices) {
                                            append("Customer has overdue invoices requiring Manager PIN.")
                                        }
                                    }
                                    Text(
                                        text = reasonText.trim(),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("checkout_credit_warning")
                                    )
                                    if (onVerifyManagerPin != null) {
                                        OutlinedButton(
                                            onClick = { showCreditPinDialog = true },
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_credit_pin_override_btn")
                                        ) {
                                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Manager PIN Override")
                                        }
                                    }
                                } else if (creditOverrideApproved) {
                                    Text(
                                        text = "Manager PIN override authorized for Credit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.success,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Custom Keypad Amount Display + Numeric Keypad (avoids system keyboard)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (calcResult.isOverpaymentBlocked) posColors.danger else posColors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Tendered (${selectedMethod.label})", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(
                                text = "$currency ${amountInput.ifBlank { "0" }}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.testTag("checkout_amount_display")
                            )
                        }
                    }

                    PosNumericKeypad(
                        value = amountInput,
                        onValueChange = {
                            amountEditedManually = true
                            amountInput = it
                        },
                        allowDecimal = twoDec,
                        showDoubleZeroWhenNoDecimal = !twoDec
                    )

                    if (calcResult.isOverpaymentBlocked) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("checkout_overpayment_error")
                        ) {
                            Text(
                                text = "Overpayment (${MoneyFormatter.format(calcResult.nonCashOverpaymentMinor, currency)}) is only allowed in Cash. Reduce non-cash amount.",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    if (selectedMethod != PaymentMethod.CASH) {
                        val refLabel = when {
                            selectedMethod == PaymentMethod.CARD -> "Terminal Auth Ref (never card number)"
                            selectedMethod.isMobileMoney && requireMobileMoneyRef -> "${selectedMethod.label} Transaction Ref *"
                            selectedMethod.isMobileMoney -> "${selectedMethod.label} Transaction Ref (optional)"
                            else -> "Provider / Receipt Reference"
                        }
                        val refError = !currentSplitRefValid
                        val refSupportingMsg = when {
                            selectedMethod == PaymentMethod.CARD && CheckoutValidationHelper.containsRawCardNumber(refInput) ->
                                "Do not store card numbers; enter terminal auth code only."
                            selectedMethod.isMobileMoney && requireMobileMoneyRef && !CheckoutValidationHelper.isMobileMoneyRefValid(selectedMethod, refInput, true) ->
                                "Required by business settings before confirming payment."
                            else -> null
                        }
                        OutlinedTextField(
                            value = refInput,
                            onValueChange = { refInput = it },
                            label = { Text(refLabel) },
                            isError = refError,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("checkout_ref_input")
                        )
                        refSupportingMsg?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (refError) MaterialTheme.colorScheme.error else posColors.mutedText
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            enabled = enteredMinor > 0L && currentSplitRefValid,
                            onClick = {
                                if (enteredMinor > 0L && currentSplitRefValid) {
                                    splitEntries.add(SplitPaymentEntry(selectedMethod, enteredMinor, refInput.trim()))
                                    val remaining = (totalMinor - splitEntries.sumOf { it.amountMinor }).coerceAtLeast(0L)
                                    amountInput = MoneyFormatter.minorToPlainInput(remaining, currency)
                                    refInput = ""
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_add_split_button")
                        ) {
                            Text("+ Add Split")
                        }
                        if (effectiveHasCustomer && (calcResult.balanceDueMinor > 0L || calcResult.creditChargeMinor > 0L)) {
                            FilterChip(
                                selected = markRemainingAsCredit,
                                onClick = {
                                    markRemainingAsCredit = !markRemainingAsCredit
                                    if (!markRemainingAsCredit) pendingCreditAfterCustomer = false
                                },
                                label = { Text(if (isSwahili) "Salio kama Deni" else "Balance as Credit", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_mark_credit_chip")
                            )
                        }
                        if (splitEntries.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    splitEntries.clear()
                                    markRemainingAsCredit = false
                                    amountInput = MoneyFormatter.minorToPlainInput(totalMinor, currency)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("Clear") }
                        }
                    }

                    if (splitEntries.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            splitEntries.forEachIndexed { idx, entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${entry.method.label}${if (entry.reference.isNotBlank()) " · ${entry.reference}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(MoneyFormatter.format(entry.amountMinor, currency), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    IconButton(
                                        onClick = {
                                            splitEntries.removeAt(idx)
                                            val remaining = (totalMinor - splitEntries.sumOf { it.amountMinor }).coerceAtLeast(0L)
                                            amountInput = MoneyFormatter.minorToPlainInput(remaining, currency)
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .semantics { contentDescription = "Remove ${entry.method.label} split" }
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove split payment", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    TextButton(
                        onClick = { showExtrasSection = !showExtrasSection },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(if (showExtrasSection) "Hide Note / Promo / Table" else "Add Note, Promo, Loyalty or Table")
                    }

                    if (showExtrasSection) {
                        if (requiresPrescription) {
                            OutlinedTextField(
                                value = prescriptionRef,
                                onValueChange = { prescriptionRef = it },
                                label = { Text("Prescription Ref / Rx No. *") },
                                singleLine = true,
                                isError = prescriptionRef.isBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_prescription_input")
                            )
                        }

                        if (tableNames.isNotEmpty()) {
                            Text("Dining Table (optional)", style = MaterialTheme.typography.labelMedium)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedTable.isBlank(),
                                    onClick = { selectedTable = "" },
                                    label = { Text("Takeaway / Counter") }
                                )
                                tableNames.forEach { tName ->
                                    FilterChip(
                                        selected = selectedTable == tName,
                                        onClick = { selectedTable = tName },
                                        label = { Text(tName) }
                                    )
                                }
                            }
                        }

                        if (selectedCustomer == null) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    if (isSwahili) "Mteja wa kupita (hiari)" else "Walk-in customer (optional)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedTextField(
                                    value = walkInCustomerNameInput,
                                    onValueChange = { walkInCustomerNameInput = it.take(120) },
                                    label = { Text("Jina la mteja / Customer name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("checkout_walkin_customer_name")
                                )
                                OutlinedTextField(
                                    value = walkInCustomerPhoneInput,
                                    onValueChange = { raw ->
                                        walkInCustomerPhoneInput = raw.take(40)
                                        PhoneNormalizer.toE164Tz(raw)?.let { normalized ->
                                            customers.firstOrNull { PhoneNormalizer.toE164Tz(it.phone) == normalized }
                                                ?.let(onRecognizedCustomer)
                                        }
                                    },
                                    label = { Text(if (isSwahili) "Simu (andika au chagua)" else "Phone (type or pick, optional)") },
                                    trailingIcon = {
                                        ContactPhonePickerIconButton(
                                            isSwahili = isSwahili,
                                            tag = "checkout_walkin_phone_book_button",
                                            onContactPicked = { picked ->
                                                walkInCustomerPhoneInput = picked.phone.take(40)
                                                if (walkInCustomerNameInput.isBlank() && picked.displayName.isNotBlank()) {
                                                    walkInCustomerNameInput = picked.displayName.take(120)
                                                }
                                                PhoneNormalizer.toE164Tz(picked.phone)?.let { normalized ->
                                                    customers.firstOrNull { PhoneNormalizer.toE164Tz(it.phone) == normalized }
                                                        ?.let(onRecognizedCustomer)
                                                }
                                            }
                                        )
                                    },
                                    isError = walkInPhoneInvalid,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    modifier = Modifier.fillMaxWidth().testTag("checkout_walkin_customer_phone")
                                )
                                Text(
                                    text = if (walkInPhoneInvalid) {
                                        if (isSwahili) "Weka namba halali ya Tanzania: 0XXXXXXXXX au +255XXXXXXXXX." else "Enter a valid Tanzanian number: 0XXXXXXXXX or +255XXXXXXXXX."
                                    } else {
                                        if (isSwahili) "Namba itahifadhiwa katika muundo wa +255." else "Phone is saved in normalized +255 format."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (walkInPhoneInvalid) MaterialTheme.colorScheme.error else posColors.mutedText
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = marketingConsent, onCheckedChange = { marketingConsent = it })
                                    Text(
                                        if (isSwahili) "Nimeruhusiwa kutuma matangazo kwa mteja huyu." else "Customer explicitly agreed to receive marketing messages.",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }

                        if (selectedCustomer != null && selectedCustomer.loyaltyPoints > 0L) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = pointsToRedeemInput,
                                    onValueChange = { pointsToRedeemInput = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Redeem pts (${selectedCustomer.loyaltyPoints} avail)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("checkout_loyalty_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        val pts = (pointsToRedeemInput.toLongOrNull() ?: 0L)
                                            .coerceIn(0L, selectedCustomer.loyaltyPoints)
                                        val discValue = pts * loyaltyPointValueMinor.coerceAtLeast(0L)
                                        amountEditedManually = false
                                        onRedeemLoyaltyPoints(pts, discValue)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_apply_loyalty_button")
                                ) {
                                    Text("Redeem")
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = promoInput,
                                onValueChange = { promoInput = it.uppercase() },
                                label = { Text(if (isSwahili) "Msimbo wa punguzo" else "Promo code") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("checkout_promo_input")
                            )
                            OutlinedButton(
                                enabled = promoInput.isNotBlank() && !couponLookupInProgress,
                                onClick = {
                                    val code = promoInput.trim().uppercase()
                                    amountEditedManually = false
                                    val configuredPromo = promoCodes.firstOrNull { it.code.trim().equals(code, ignoreCase = true) }
                                    if (configuredPromo != null && !PromoCodeValidation.isActiveToday(configuredPromo, businessTimeZone)) {
                                        promoStatus = if (isSwahili) "Muda wa msimbo $code haujaanza au umeisha." else "Promo code $code is outside its active dates."
                                    } else if (configuredPromo != null && isOfflineMode && configuredPromo.maxUses > 0L) {
                                        promoStatus = if (isSwahili) "Msimbo huu wenye kikomo unahitaji muunganisho." else "Capped promo codes require an online connection."
                                    } else if (configuredPromo != null) {
                                        when (configuredPromo.type.name) {
                                            "PERCENT" -> onApplyPromoDiscount(0L, configuredPromo.value.coerceIn(0L, 100L).toInt(), code)
                                            else -> onApplyPromoDiscount(configuredPromo.value.coerceAtLeast(0L), 0, code)
                                        }
                                        promoStatus = if (isSwahili) "Punguzo $code limetumika." else "Promo $code applied."
                                    } else if (selectedCustomer == null) {
                                        promoStatus = if (isSwahili) "Tambua mteja aliyesajiliwa kwa simu ili kutumia kuponi." else "Recognize a registered customer by phone before redeeming a coupon."
                                    } else if (isOfflineMode) {
                                        promoStatus = if (isSwahili) "Kuponi za ziara zinahitaji muunganisho." else "Repeat-visit coupons require an online connection."
                                    } else {
                                        couponLookupInProgress = true
                                        promoStatus = if (isSwahili) "Inakagua kuponi..." else "Checking coupon..."
                                        coroutineScope.launch {
                                            val result = onLookupRepeatVisitCoupon(code, selectedCustomer.id)
                                            val coupon = result.getOrNull()
                                            if (coupon != null) {
                                                onApplyRepeatVisitCouponDiscount(0L, coupon.percent.toInt(), code)
                                                promoStatus = if (isSwahili) "Kuponi $code imetumika." else "Coupon $code applied."
                                            } else {
                                                promoStatus = if (isSwahili) "Kuponi haipo, imeisha muda au tayari imetumika." else "Coupon is missing, expired, or already used."
                                            }
                                            couponLookupInProgress = false
                                        }
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("checkout_apply_promo_button")
                            ) {
                                Text(if (couponLookupInProgress) "…" else if (isSwahili) "Tumia" else "Apply")
                            }
                        }
                        promoStatus?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                        }
                        OutlinedTextField(
                            value = noteInput,
                            onValueChange = { noteInput = it },
                            label = { Text("Order Note (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                val buildFinalPayments: () -> List<SplitPaymentEntry> = {
                    effectivePayments
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) { Text(if (isSwahili) "Ghairi" else "Cancel") }
                    if (onConfirmSaleSaveOnly != null) {
                        OutlinedButton(
                            enabled = canCompletePay,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("confirm_save_new_sale_button"),
                            onClick = {
                                if (calcResult.creditChargeMinor > 0L) onDueDateChanged(dueDateInput)
                                val name = selectedCustomer?.name ?: walkInCustomerNameInput.trim()
                                val phone = selectedCustomer?.phone?.let(PhoneNormalizer::toE164Tz).orEmpty()
                                    .ifBlank { normalizedWalkInPhone.orEmpty() }
                                val payments = buildFinalPayments()
                                if (onConfirmSaleWithCreditMeta != null) {
                                    onConfirmSaleWithCreditMeta(
                                        payments, noteInput.trim(), prescriptionRef.trim(), selectedTable,
                                        name, phone, marketingConsent, resolvedReminderEpochMs,
                                        allowSeparateSharedPhone, false
                                    )
                                } else if (onConfirmSaleSaveOnlyWithCustomer != null) {
                                    onConfirmSaleSaveOnlyWithCustomer(payments, noteInput.trim(), prescriptionRef.trim(), selectedTable, name, phone, marketingConsent)
                                } else {
                                    onConfirmSaleSaveOnly(payments, noteInput.trim(), prescriptionRef.trim(), selectedTable)
                                }
                            }
                        ) {
                            Text(if (isSwahili) "Hifadhi" else "Save & New")
                        }
                    }
                    Button(
                        enabled = canCompletePay,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("confirm_complete_sale_button"),
                        onClick = {
                            if (calcResult.creditChargeMinor > 0L) onDueDateChanged(dueDateInput)
                            val name = selectedCustomer?.name ?: walkInCustomerNameInput.trim()
                            val phone = selectedCustomer?.phone?.let(PhoneNormalizer::toE164Tz).orEmpty()
                                .ifBlank { normalizedWalkInPhone.orEmpty() }
                            val payments = buildFinalPayments()
                            if (onConfirmSaleWithCreditMeta != null) {
                                onConfirmSaleWithCreditMeta(
                                    payments, noteInput.trim(), prescriptionRef.trim(), selectedTable,
                                    name, phone, marketingConsent, resolvedReminderEpochMs,
                                    allowSeparateSharedPhone, true
                                )
                            } else if (onConfirmSaleWithCustomer != null) {
                                onConfirmSaleWithCustomer(payments, noteInput.trim(), prescriptionRef.trim(), selectedTable, name, phone, marketingConsent)
                            } else {
                                onConfirmSale(payments, noteInput.trim(), prescriptionRef.trim(), selectedTable)
                            }
                        }
                    ) {
                        Text(
                            if (onConfirmSaleSaveOnly != null) {
                                if (isSwahili) "Thibitisha" else "Save & Confirm"
                            } else {
                                if (isSwahili) "Lipa" else "Pay"
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreditPinDialog && onVerifyManagerPin != null) {
        ManagerPinOverrideDialog(
            reason = "Authorize Customer Credit for ${selectedCustomer?.name.orEmpty()}",
            onVerifyPin = onVerifyManagerPin,
            onApproved = {
                creditOverrideApproved = true
                showCreditPinDialog = false
            },
            onDismiss = { showCreditPinDialog = false }
        )
    }
    discountPinRequest?.let { request ->
        if (onVerifyManagerPin != null) {
            ManagerPinOverrideDialog(
                reason = if (isSwahili) "Idhinisha punguzo kwa PIN ya meneja" else "Authorize checkout discount with Manager PIN",
                onVerifyPin = onVerifyManagerPin,
                onApproved = {
                    onApplyManualDiscount(request.first, request.second, true)
                    discountPinRequest = null
                },
                onDismiss = { discountPinRequest = null }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceiptPreviewDialog(
    business: Business?,
    branch: Branch?,
    sale: Sale,
    preferredPrinterAddress: String = "",
    preferredPrinterName: String = "",
    prefsStore: PosPreferencesStore? = null,
    onDismiss: () -> Unit,
    pendingSyncCount: Int = 0,
    isSwahili: Boolean = false,
    onNewSale: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val posColors = LocalPosColors.current
    val biz = business ?: Business(name = "Universal POS")
    val currency = biz.currency.ifBlank { "TZS" }
    val receiptText = remember(biz, branch, sale) {
        ReceiptAndExportHelper.buildThermalReceiptText(biz, branch, sale)
    }
    var hardwareStatus by remember { mutableStateOf<String?>(null) }
    var showFullReceipt by remember { mutableStateOf(false) }
    var showPrinterUtility by remember { mutableStateOf(false) }
    var selectedTemplate by remember(biz.id, biz.invoiceTemplateStyle) {
        mutableStateOf(UniversalInvoiceTemplateStyle.fromCode(biz.invoiceTemplateStyle))
    }

    val printerController = rememberSeamlessReceiptPrinter(
        preferredPrinterAddress = preferredPrinterAddress,
        preferredPrinterName = preferredPrinterName,
        prefsStore = prefsStore
    )

    val isOfflineQueued = sale.syncStatus == "PENDING" ||
        sale.status == "QUEUED_OFFLINE" ||
        sale.receiptNumber.startsWith("OFF-")
    val displayPendingCount = pendingSyncCount.coerceAtLeast(if (isOfflineQueued) 1 else 0)
    val changeDueMinor = sale.changeDueMinor.takeIf { it > 0L }
        ?: (sale.paidMinor - sale.totalMinor).coerceAtLeast(0L)
    val balanceDueMinor = sale.balanceDueMinor.takeIf { it > 0L }
        ?: (sale.totalMinor - sale.paidMinor).coerceAtLeast(0L)
    val isPrinterConnected = printerController.hasAnyThermalPrinter

    val qrPayload = remember(biz, sale) {
        CommerceIdentityEngine.buildReceiptVerificationPayload(sale, currency)
    }
    val upiCode = remember(biz, sale) {
        CommerceIdentityEngine.generateUpiCode(
            "REC",
            sale.businessId.ifBlank { biz.id },
            sale.id.ifBlank { sale.receiptNumber }
        )
    }

    val pdfInvoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val styledBiz = biz.copy(invoiceTemplateStyle = selectedTemplate.code)
            val res = ReceiptAndExportHelper.writeInvoicePdfToUri(
                context = context,
                uri = uri,
                business = styledBiz,
                branch = branch,
                sale = sale,
                overrideStyle = selectedTemplate
            )
            hardwareStatus = if (res.isSuccess) "PDF invoice (${selectedTemplate.displayName}) saved." else "PDF save failed: ${res.exceptionOrNull()?.message}"
        }
    }

    fun triggerPrintAction() {
        printerController.printSale(
            business = biz,
            branch = branch,
            sale = sale,
            fallbackStyle = UniversalInvoiceTemplateStyle.THERMAL_80MM,
            isA4Fallback = false
        ) { msg ->
            hardwareStatus = msg
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isOfflineQueued) Icons.Filled.CloudOff else Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (isOfflineQueued) posColors.warning else posColors.success
            )
        },
        title = {
            Text(
                text = if (isOfflineQueued) "Sale Saved Offline" else "Sale Completed",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isOfflineQueued) {
                    Surface(
                        color = posColors.warningContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("receipt_offline_pending_banner")
                    ) {
                        Text(
                            text = "Saved offline, will sync when online ($displayPendingCount pending)",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.warning,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth().testTag("receipt_confirmation_summary")
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Invoice #", style = MaterialTheme.typography.labelMedium, color = posColors.mutedText)
                            Text(sale.receiptNumber, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = posColors.border)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(MoneyFormatter.format(sale.totalMinor, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Paid", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            Text(MoneyFormatter.format(sale.paidMinor, currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = posColors.success)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Change", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            Text(MoneyFormatter.format(changeDueMinor, currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Balance", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            Text(
                                text = MoneyFormatter.format(balanceDueMinor, currency),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (balanceDueMinor > 0L) posColors.danger else posColors.mutedText
                            )
                        }
                        val payStatusText = CustomerDebtEngine.resolvePaymentStatus(
                            totalMinor = sale.totalMinor,
                            paidMinor = sale.paidMinor,
                            dueAmountMinor = balanceDueMinor,
                            saleStatus = sale.status
                        ).replace("_", " ")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Hali ya Malipo" else "Payment Status", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            Text(
                                text = payStatusText + if (sale.dueDateIso.isNotBlank() && balanceDueMinor > 0L) " • Due ${sale.dueDateIso.take(10)}" else "",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (balanceDueMinor > 0L) posColors.warning else posColors.success,
                                modifier = Modifier.testTag("receipt_payment_status")
                            )
                        }
                        if (sale.customerName.isNotBlank()) {
                            Text("${if (isSwahili) "Mteja" else "Customer"}: ${sale.customerName}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (sale.customerPhone.isNotBlank()) {
                            Text("${if (isSwahili) "Simu" else "Phone"}: ${sale.customerPhone}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (sale.repeatVisitCouponCode.isNotBlank()) {
                            Surface(color = posColors.successContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().testTag("receipt_repeat_coupon_code")) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(if (isSwahili) "Kuponi yako ya ziara inayofuata" else "Your repeat-visit coupon", style = MaterialTheme.typography.labelMedium)
                                    Text(sale.repeatVisitCouponCode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Quick Share & View actions
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (balanceDueMinor > 0L) {
                        OutlinedButton(
                            onClick = {
                                val reminderText = CustomerDebtEngine.renderReminderMessage(
                                    business = biz,
                                    customer = Customer(name = sale.customerName, phone = sale.customerPhone),
                                    amountDueMinor = balanceDueMinor,
                                    dueDateIso = sale.dueDateIso,
                                    invoiceRef = sale.receiptNumber,
                                    isSwahili = isSwahili
                                )
                                ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                    context = context,
                                    phone = sale.customerPhone,
                                    subject = "Payment Reminder ${sale.receiptNumber}",
                                    message = reminderText
                                )
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_send_reminder_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Send balance reminder", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Tuma Ukumbusho" else "Remind Balance")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                context = context,
                                phone = sale.customerPhone,
                                subject = "Receipt ${sale.receiptNumber}",
                                message = receiptText
                            )
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_share_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = if (isSwahili) "Shiriki kupitia WhatsApp au app nyingine" else "Share via WhatsApp or other app", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSwahili) "Shiriki" else "Share")
                    }
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(receiptText))
                            hardwareStatus = if (isSwahili) "Risiti imenakiliwa." else "Receipt copied to clipboard."
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_copy_button")
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = if (isSwahili) "Nakili maandishi ya risiti" else "Copy receipt text",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSwahili) "Nakili" else "Copy")
                    }
                    OutlinedButton(
                        onClick = { pdfInvoiceLauncher.launch("invoice_${sale.receiptNumber}.pdf") },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_save_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export PDF invoice", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                    OutlinedButton(
                        onClick = { showFullReceipt = !showFullReceipt },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_toggle_view_button")
                    ) {
                        Icon(
                            imageVector = if (showFullReceipt) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = when {
                                showFullReceipt && isSwahili -> "Ficha maelezo ya risiti"
                                showFullReceipt -> "Hide receipt details"
                                isSwahili -> "Onyesha maelezo ya risiti"
                                else -> "View receipt details"
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            when {
                                showFullReceipt && isSwahili -> "Ficha"
                                showFullReceipt -> "Hide"
                                isSwahili -> "Onyesha"
                                else -> "View"
                            }
                        )
                    }
                }

                ReceiptPrinterStatusPill(
                    controller = printerController,
                    onClick = { showPrinterUtility = true }
                )

                val displayStatus = hardwareStatus ?: printerController.statusMessage
                displayStatus?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (printerController.isErrorStatus) posColors.danger else posColors.accentBlue
                    )
                }

                AnimatedVisibility(
                    visible = showFullReceipt,
                    enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(140)) + fadeOut(tween(120))
                ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val typeCategoryLabel = UniversalInvoiceTemplateEngine.buildBusinessTypeCategoryLabel(biz)
                    if (biz.showLogoOnReceipt || biz.receiptHeaderNote.isNotBlank() || typeCategoryLabel.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (biz.showLogoOnReceipt && (biz.logoBase64.isNotBlank() || biz.logoUrl.isNotBlank())) {
                                BusinessLogoBadge(
                                    logoBase64 = biz.logoBase64,
                                    businessName = biz.name,
                                    logoUrl = biz.logoUrl,
                                    sizeDp = 36.dp,
                                    cornerRadius = 8.dp,
                                    modifier = Modifier.testTag("receipt_logo_badge")
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column {
                                Text(biz.name.ifBlank { "Universal POS" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (typeCategoryLabel.isNotBlank()) {
                                    Text(typeCategoryLabel, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                if (biz.receiptHeaderNote.isNotBlank()) {
                                    Text(biz.receiptHeaderNote, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = receiptText,
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp).testTag(if (sale.discountMinor > 0L) "receipt_discount_line" else "receipt_body")
                        )
                    }
                    if (biz.showQrOnReceipt) {
                        val qrSizeDp = BusinessLogoUtils.resolveReceiptQrSizeDp(biz.receiptQrSize)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                QrMatrixCanvas(
                                    content = qrPayload,
                                    sizeDp = qrSizeDp,
                                    showBrandLogo = biz.showLogoOnQr,
                                    logoBase64 = biz.logoBase64,
                                    modifier = Modifier.testTag("receipt_qr_canvas")
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Scan to Verify Receipt", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = posColors.accentBlue)
                                    Text("UPI: $upiCode", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                                    Text("Ref: ${sale.idempotencyKey.take(14)}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1)
                                }
                            }
                        }
                    }
                    val sigBitmap = remember(biz.signatureBase64) {
                        BusinessLogoUtils.decodeSignatureBitmap(biz.signatureBase64, autoTrimWhitespace = true)
                    }
                    val trustedSigUrl = remember(biz.signatureUrl) {
                        BusinessLogoUtils.trustedStorageImageUrl(biz.signatureUrl)
                    }
                    val remoteSigPainter = rememberAsyncImagePainter(model = trustedSigUrl)
                    val remoteSigReady = sigBitmap == null &&
                        trustedSigUrl.isNotBlank() &&
                        remoteSigPainter.state is AsyncImagePainter.State.Success
                    if (biz.showSignatureOnInvoice && (sigBitmap != null || remoteSigReady)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth().testTag("receipt_signature_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (sigBitmap != null) {
                                        Image(
                                            bitmap = sigBitmap,
                                            contentDescription = "Authorized business signature",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Image(
                                            painter = remoteSigPainter,
                                            contentDescription = "Authorized business signature",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                HorizontalDivider(color = Color(0xFFCBD5E1))
                                Text(
                                    text = "${biz.invoiceSignatureLabel.ifBlank { "Authorized Signatory" }} • ${biz.name.ifBlank { "Universal POS" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF334155),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        UniversalInvoiceTemplateStyle.entries.forEach { tpl ->
                            FilterChip(
                                selected = selectedTemplate == tpl,
                                onClick = { selectedTemplate = tpl },
                                label = { Text(tpl.displayName.substringBefore(" "), style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("receipt_tpl_${tpl.code}")
                            )
                        }
                    }
                    if (biz.invoiceShowAmountInWords) {
                        Text(
                            "Words: ${NumberToWordsConverter.toCurrencyWords(sale.totalMinor, currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(qrPayload))
                                hardwareStatus = if (isSwahili) "Msimbo wa QR umenakiliwa." else "QR payload copied."
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_copy_qr_button")
                        ) { Text(if (isSwahili) "Nakili QR" else "Copy QR") }
                        OutlinedButton(
                            onClick = {
                                ReceiptAndExportHelper.printReceiptHtml(
                                    context, biz, branch, sale,
                                    isA4Invoice = true,
                                    overrideStyle = if (selectedTemplate == UniversalInvoiceTemplateStyle.THERMAL_80MM) {
                                        UniversalInvoiceTemplateStyle.MODERN_ACCENT
                                    } else selectedTemplate
                                )
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) { Text("A4 Invoice") }
                    }
                }
                }
            }
        },
        confirmButton = {
            val printClick: () -> Unit = {
                triggerPrintAction()
            }
            val newSaleClick: () -> Unit = {
                onNewSale?.invoke() ?: onDismiss()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isPrinterConnected) {
                    OutlinedButton(
                        onClick = newSaleClick,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_new_sale_button")
                    ) { Text("New Sale") }
                    Button(
                        enabled = !printerController.isPrinting,
                        onClick = printClick,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_primary_print_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "Print receipt", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (printerController.isPrinting) "Printing..." else "Print")
                    }
                } else {
                    OutlinedButton(
                        enabled = !printerController.isPrinting,
                        onClick = printClick,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_primary_print_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "Print receipt", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (printerController.isPrinting) "Printing..." else "Print")
                    }
                    Button(
                        onClick = newSaleClick,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_new_sale_button")
                    ) { Text("New Sale") }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) { Text("Close") }
        }
    )

    if (showPrinterUtility) {
        ReceiptPrinterUtilityDialog(
            controller = printerController,
            business = biz,
            onDismiss = { showPrinterUtility = false }
        )
    }
}


@Composable
fun CustomerPickerDialog(
    customers: List<Customer>,
    onSelect: (Customer?) -> Unit,
    onDismiss: () -> Unit,
    isSwahili: Boolean = false
) {
    var query by remember { mutableStateOf("") }
    val normalizedQuery = remember(query) { PhoneNormalizer.normalizeForSearch(query) }
    val filteredCustomers = remember(customers, query, normalizedQuery) {
        customers.filter { customer ->
            query.isBlank() ||
                customer.name.contains(query.trim(), ignoreCase = true) ||
                (normalizedQuery.isNotBlank() && PhoneNormalizer.normalizeForSearch(customer.phone).contains(normalizedQuery)) ||
                customer.phone.contains(query.trim(), ignoreCase = true)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Chagua mteja (F2)" else "Select Customer (F2)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(if (isSwahili) "Tafuta jina au simu" else "Search name or phone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (isSwahili) "Inaonyesha ${filteredCustomers.size} kati ya ${customers.size}. Boresha utafutaji." else "Showing ${filteredCustomers.size} of ${customers.size} customers. Refine your search.",
                    style = MaterialTheme.typography.labelSmall
                )
                OutlinedButton(
                    onClick = { onSelect(null) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isSwahili) "Mteja wa kupita (rejareja)" else "Walk-in Customer (Retail)") }
                filteredCustomers.forEach { cust ->
                    Surface(
                        onClick = { onSelect(cust) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(cust.name, fontWeight = FontWeight.SemiBold)
                            Text("${cust.phone} • ${cust.priceTier} • Pts: ${cust.loyaltyPoints}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (isSwahili) "Funga" else "Close") }
        }
    )
}

private data class EditableReturnRow(
    val productId: String,
    val name: String,
    val sku: String,
    val soldQty: Long,
    val unitPriceMinor: Long,
    val unitCostMinor: Long,
    val returnedQty: Long = 0L,
    val disposition: String = "SELLABLE"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RefundDialog(
    sale: Sale,
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, Boolean, Boolean, List<ReturnLineItem>) -> Unit
) {
    val maxRefundable = PosCalculator.maxRefundableAmount(sale.totalMinor, sale.refundedMinor)
    val initialLines = remember(sale.id) {
        sale.items.mapNotNull { m ->
            val pid = m["productId"] as? String ?: return@mapNotNull null
            val name = m["name"] as? String ?: "Item"
            val sku = m["sku"] as? String ?: ""
            val qty = (m["qty"] as? Number)?.toLong() ?: 1L
            val price = (m["unitPriceMinor"] as? Number)?.toLong() ?: 0L
            val cost = (m["unitCostMinor"] as? Number)?.toLong() ?: 0L
            EditableReturnRow(pid, name, sku, qty, price, cost, returnedQty = 0L, disposition = "SELLABLE")
        }
    }
    var returnRows by remember(sale.id) { mutableStateOf(initialLines) }
    var amountEditedManually by remember { mutableStateOf(false) }
    var amountInput by remember {
        mutableStateOf(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(maxRefundable / 100.0)
            else maxRefundable.toString()
        )
    }
    var reason by remember { mutableStateOf("") }
    var isExchange by remember { mutableStateOf(false) }
    var restoreInventory by remember { mutableStateOf(true) }

    val selectedReturnLines = remember(returnRows) {
        returnRows.filter { it.returnedQty > 0L }.map {
            ReturnLineItem(
                productId = it.productId,
                name = it.name,
                sku = it.sku,
                soldQty = it.soldQty,
                returnedQty = it.returnedQty,
                unitPriceMinor = it.unitPriceMinor,
                unitCostMinor = it.unitCostMinor,
                disposition = it.disposition
            )
        }
    }
    val lineComputedTotal = remember(selectedReturnLines, maxRefundable) {
        selectedReturnLines.sumOf { it.lineRefundMinor }.coerceAtMost(maxRefundable)
    }
    LaunchedEffect(lineComputedTotal, selectedReturnLines.size) {
        if (!amountEditedManually && selectedReturnLines.isNotEmpty()) {
            amountInput = if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(lineComputedTotal / 100.0)
            else lineComputedTotal.toString()
        }
    }

    val parsedAmt = MoneyFormatter.parseInputToMinor(amountInput, currency)
    val isValid = PosCalculator.isRefundValid(parsedAmt, sale.totalMinor, sale.refundedMinor) && reason.trim().length >= 2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Credit Note / Return ${sale.receiptNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Max refundable: ${MoneyFormatter.format(maxRefundable, currency)}", style = MaterialTheme.typography.bodySmall)
                if (returnRows.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Item-level Partial Return", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = {
                            amountEditedManually = false
                            val allSelected = returnRows.all { it.returnedQty == it.soldQty }
                            returnRows = returnRows.map { r ->
                                r.copy(returnedQty = if (allSelected) 0L else r.soldQty)
                            }
                        }) {
                            Text(if (returnRows.all { it.returnedQty == it.soldQty }) "Clear All" else "Select All")
                        }
                    }
                    returnRows.forEachIndexed { idx, row ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(row.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text("Sold: ${row.soldQty} × ${MoneyFormatter.format(row.unitPriceMinor, currency)}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (row.returnedQty > 0L) {
                                                    amountEditedManually = false
                                                    returnRows = returnRows.toMutableList().also {
                                                        it[idx] = row.copy(returnedQty = row.returnedQty - 1L)
                                                    }
                                                }
                                            }
                                        ) { Icon(Icons.Filled.Remove, contentDescription = "Decrease return qty") }
                                        Text("${row.returnedQty}", fontWeight = FontWeight.Bold)
                                        IconButton(
                                            onClick = {
                                                if (row.returnedQty < row.soldQty) {
                                                    amountEditedManually = false
                                                    returnRows = returnRows.toMutableList().also {
                                                        it[idx] = row.copy(returnedQty = row.returnedQty + 1L)
                                                    }
                                                }
                                            }
                                        ) { Icon(Icons.Filled.Add, contentDescription = "Increase return qty") }
                                    }
                                }
                                if (row.returnedQty > 0L) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("SELLABLE", "DAMAGED", "EXPIRED", "NO_RESTOCK").forEach { disp ->
                                            FilterChip(
                                                selected = row.disposition == disp,
                                                onClick = {
                                                    returnRows = returnRows.toMutableList().also {
                                                        it[idx] = row.copy(disposition = disp)
                                                    }
                                                },
                                                label = { Text(disp, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountEditedManually = true
                        amountInput = it
                    },
                    label = { Text("Refund Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("refund_amount_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason (required)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("refund_reason_input")
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Mark as Exchange")
                    Switch(checked = isExchange, onCheckedChange = { isExchange = it })
                }
                if (selectedReturnLines.isEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Restore Stock to Inventory")
                        Switch(checked = restoreInventory, onCheckedChange = { restoreInventory = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                modifier = Modifier.testTag("confirm_refund_button"),
                onClick = { onConfirm(parsedAmt, reason.trim(), isExchange, restoreInventory, selectedReturnLines) }
            ) { Text("Process Credit Note") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
