package space.altavox.ui.screens.v4p1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.operations.AppointmentBookingEngine
import space.altavox.domain.operations.AppointmentStatus
import space.altavox.domain.operations.BillingBracket
import space.altavox.domain.operations.DepositPolicy
import space.altavox.domain.operations.DsdLineInput
import space.altavox.domain.operations.DsdReceivingEngine
import space.altavox.domain.operations.MedSyncEngine
import space.altavox.domain.operations.PrescriptionSchedule
import space.altavox.domain.operations.ResourceBooking
import space.altavox.domain.operations.SaasTierBillingEngine
import space.altavox.domain.operations.ScaleBarcodeParser
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DsdAndBillingToolCard(isSw: Boolean) {
    val posColors = LocalPosColors.current
    var ordered by remember { mutableStateOf("20") }
    var delivered by remember { mutableStateOf("20") }
    var damaged by remember { mutableStateOf("1") }
    var unitCost by remember { mutableStateOf("1000") }
    var allowance by remember { mutableStateOf("50") }
    var monthlyRev by remember { mutableStateOf("3500000") }

    val dsd = remember(ordered, delivered, damaged, unitCost, allowance) {
        runCatching {
            DsdReceivingEngine.settleDelivery(
                listOf(
                    DsdLineInput(
                        sku = "DSD-ITEM",
                        orderedQty = ordered.toInt(),
                        deliveredQty = delivered.toInt(),
                        damagedQty = damaged.toInt(),
                        invoiceUnitCostMinor = unitCost.toLong(),
                        offInvoiceAllowancePerUnitMinor = allowance.toLong()
                    )
                )
            )
        }.getOrNull()
    }
    val quote = remember(monthlyRev) {
        val brackets = listOf(
            BillingBracket("Starter", 5_000_000L, 0L),
            BillingBracket("Growth", 25_000_000L, 25_000L),
            BillingBracket("Enterprise", null, 75_000L)
        )
        runCatching { SaasTierBillingEngine.evaluateQuote(monthlyRev.toLong(), brackets) }.getOrNull()
    }

    OpsExtraCard(
        title = if (isSw) "DSD Receiving (UNQ-04) & Makadirio ya Tier (UNQ-08)" else "DSD Receiving (UNQ-04) & Starter Tier Estimator (UNQ-08)",
        subtitle = if (isSw) "Vikokotoo vya kupokea mzigo na madaraja ya mfumo (bila malipo halisi)." else "Settlement & configurable bracket calculators (no live billing charged).",
        icon = { Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "dsd_and_billing_tool_card"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExtraNumField("Ordered", ordered, { ordered = it }, Modifier.fillMaxWidth(0.30f))
            ExtraNumField("Delivered", delivered, { delivered = it }, Modifier.fillMaxWidth(0.30f))
            ExtraNumField("Damaged", damaged, { damaged = it }, Modifier.fillMaxWidth(0.30f))
            ExtraNumField("Unit Cost", unitCost, { unitCost = it }, Modifier.fillMaxWidth(0.47f))
            ExtraNumField("Allow/Unit", allowance, { allowance = it }, Modifier.fillMaxWidth(0.47f))
        }
        dsd?.lines?.firstOrNull()?.let { line ->
            Text(
                "Accepted: ${line.acceptedQty} • Variance: ${line.varianceQty} • Allowance: ${line.totalAllowanceMinor} • Net Payable: ${line.netPayableMinor}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = if (line.hasDiscrepancy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
        Text(
            if (isSw) "Kikokotoo cha Bei Kulingana na Mapato (Mfano)" else "Revenue-Scaled Billing Bracket (Sample Schedule)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = posColors.mutedText
        )
        ExtraNumField("Monthly Revenue (minor)", monthlyRev, { monthlyRev = it }, Modifier.fillMaxWidth())
        quote?.let {
            Text(
                "Tier: ${it.tierName} • Fee: ${it.monthlyFeeMinor} • Free Starter: ${it.isFreeStarter} • Headroom: ${it.remainingHeadroomMinor ?: "Uncapped"}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppointmentsToolCard(isSw: Boolean, onNotify: (String) -> Unit) {
    val policy = remember { DepositPolicy() }
    var servicePrice by remember { mutableStateOf("40000") }
    var depositPaid by remember { mutableStateOf("10000") }
    var booking by remember {
        mutableStateOf(
            ResourceBooking("b1", "chair_1", "c1", "Service Slot", 5000L, 5060L, 40000L, 10000L, AppointmentStatus.REQUESTED)
        )
    }
    val requiredDeposit = remember(servicePrice) {
        AppointmentBookingEngine.calculateRequiredDepositMinor(servicePrice.toLongOrNull() ?: 0L, policy)
    }
    val syncedBooking = remember(booking, servicePrice, depositPaid) {
        booking.copy(
            servicePriceMinor = servicePrice.toLongOrNull() ?: 0L,
            depositPaidMinor = depositPaid.toLongOrNull() ?: 0L
        )
    }
    val lateSettlement = remember(syncedBooking) {
        AppointmentBookingEngine.settleCancellationOrNoShow(syncedBooking, false, 4500L, policy)
    }
    val noShowSettlement = remember(syncedBooking) {
        AppointmentBookingEngine.settleCancellationOrNoShow(syncedBooking, true, 5000L, policy)
    }

    OpsExtraCard(
        title = if (isSw) "Miadi & Ulinzi wa Amana (UNQ-09)" else "Appointments & No-Show Deposit Guard (UNQ-09)",
        subtitle = if (isSw) "Mtiririko wa saluni/kliniki — huzuia kuweka miadi miwili pamoja." else "Salon/clinic slot guard with 25% deposit, late-cancel & no-show math.",
        icon = { Icon(Icons.Filled.EventAvailable, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "appointments_tool_card"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExtraNumField("Service Price", servicePrice, { servicePrice = it }, Modifier.fillMaxWidth(0.47f))
            ExtraNumField("Deposit Paid", depositPaid, { depositPaid = it }, Modifier.fillMaxWidth(0.47f))
        }
        Text(
            "Status: ${booking.status.name} • Required Deposit (25%): $requiredDeposit",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(AppointmentStatus.DEPOSIT_PENDING, AppointmentStatus.CONFIRMED, AppointmentStatus.CHECKED_IN, AppointmentStatus.COMPLETED, AppointmentStatus.NO_SHOW).forEach { next ->
                OutlinedButton(
                    onClick = {
                        AppointmentBookingEngine.transition(syncedBooking, next, requiredDeposit)
                            .onSuccess { booking = it }
                            .onFailure { onNotify(it.message ?: "Blocked") }
                    },
                    modifier = Modifier.testTag("appt_transition_${next.name.lowercase()}")
                ) {
                    Text(next.name.replace('_', ' '))
                }
            }
        }
        Text(
            "Late cancel → Forfeit ${lateSettlement.forfeitedMinor} / Refund ${lateSettlement.refundableMinor} • No-show → Forfeit ${noShowSettlement.forfeitedMinor}",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFamily,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
internal fun MedSyncToolCard(isSw: Boolean) {
    val posColors = LocalPosColors.current
    var rxDaysLeft by remember { mutableStateOf("12") }
    var targetOffset by remember { mutableStateOf("30") }
    val plan = remember(rxDaysLeft, targetOffset) {
        MedSyncEngine.buildSyncPlan(
            prescriptions = listOf(PrescriptionSchedule("rx_preview", "Prescription A", rxDaysLeft.toIntOrNull() ?: 0, 30)),
            todayEpochDay = 20000L,
            targetSyncOffsetDays = targetOffset.toIntOrNull() ?: 30
        )
    }

    OpsExtraCard(
        title = if (isSw) "Mpangilio wa Dawa za Kurudia (UNQ-10)" else "Pharmacy Med Sync & Counseling (UNQ-10)",
        subtitle = plan.disclaimer,
        icon = { Icon(Icons.Filled.Medication, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "med_sync_tool_card"
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExtraNumField("Days Left (Rx A)", rxDaysLeft, { rxDaysLeft = it }, Modifier.weight(1f))
            ExtraNumField("Target Sync (days)", targetOffset, { targetOffset = it }, Modifier.weight(1f))
        }
        Text(
            "Short-fill needed: ${plan.items.first().shortFillDaysNeeded} day(s)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFamily,
            color = MaterialTheme.colorScheme.primary
        )
        val checklist = if (isSw) plan.counselingChecklistSw else plan.counselingChecklistEn
        checklist.forEach { item ->
            Text("• $item", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
        }
    }
}

@Composable
internal fun ScaleBarcodeToolCard(isSw: Boolean) {
    val posColors = LocalPosColors.current
    val defaultCode = remember { "231234501250" + ScaleBarcodeParser.computeCheckDigit("231234501250") }
    var inputCode by remember { mutableStateOf(defaultCode) }
    val parsed = remember(inputCode) { ScaleBarcodeParser.parse(inputCode) }

    OpsExtraCard(
        title = if (isSw) "Kisoma Barcode ya Mizani EAN-13 (UNQ-02 TZ)" else "Variable-Weight Scale EAN-13 Parser (UNQ-02 TZ)",
        subtitle = if (isSw) "Inahakiki check digit ya GS1 Mod-10 kwa mizani ya maduka makubwa." else "Validates GS1 Mod-10 check digit for supermarket scale labels (20–29).",
        icon = { Icon(Icons.Filled.Scale, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "scale_barcode_tool_card"
    ) {
        OutlinedTextField(
            value = inputCode,
            onValueChange = { if (it.length <= 13 && it.all(Char::isDigit)) inputCode = it },
            label = { Text(if (isSw) "Namba 13 za barcode (mfano 23...)" else "13-digit scale barcode (prefix 20–29)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("scale_barcode_input")
        )
        if (parsed == null) {
            Text(
                if (isSw) "Ingiza barcode ya tarakimu 13 inayoanza na 20–29." else "Enter a 13-digit variable-measure barcode starting with 20–29.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        } else {
            Text(
                "PLU: ${parsed.pluCode} • Mode: ${parsed.mode.name} • Value: ${parsed.embeddedValue} • Checksum: ${if (parsed.checksumValid) "VALID" else "INVALID"}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold,
                color = if (parsed.checksumValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun OpsExtraCard(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                icon()
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                }
            }
            content()
        }
    }
}

@Composable
private fun ExtraNumField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> if (next.all(Char::isDigit)) onValueChange(next) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}
