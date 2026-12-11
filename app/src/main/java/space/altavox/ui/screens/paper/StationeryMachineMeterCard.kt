package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.paper.MeterReconciliationStatus
import space.altavox.domain.paper.StationeryStudioEngine
import space.altavox.ui.theme.LocalPosColors

@Composable
internal fun StationeryMachineMeterCard(
    businessId: String,
    branchId: String,
    actorUid: String,
    actorName: String,
    currency: String,
    isSwahili: Boolean,
    isBusy: Boolean,
    canOperatePaper: Boolean,
    paperViewModel: PaperViewModel
) {
    val posColors = LocalPosColors.current
    var machineName by remember { mutableStateOf("Main Copier #1") }
    var startCounterInput by remember { mutableStateOf("1000") }
    var endCounterInput by remember { mutableStateOf("1250") }
    var jamSheetsInput by remember { mutableStateOf("4") }
    var cashierRecordedInput by remember { mutableStateOf("240") }
    var rateInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }

    val startVal = startCounterInput.toLongOrNull() ?: 0L
    val endVal = endCounterInput.toLongOrNull() ?: 0L
    val jamVal = jamSheetsInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val cashierVal = cashierRecordedInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val rateMinor = MoneyFormatter.parseInputToMinor(rateInput, currency)
    val counterValid = endVal >= startVal && businessId.isNotBlank()

    val reconciliation = remember(machineName, startVal, endVal, jamVal, cashierVal, rateMinor, counterValid) {
        if (!counterValid) null
        else StationeryStudioEngine.reconcileMachineMeter(
            machineName = machineName,
            startCounter = startVal,
            endCounter = endVal,
            testOrJamSheets = jamVal,
            cashierRecordedImpressions = cashierVal,
            chargePerImpressionMinor = rateMinor
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("stationery_machine_meter_card"),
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
                    "Ulinzi wa Mita ya Mashine (Photocopy / Printer Counter)"
                } else {
                    "Machine Meter & Leakage Guard"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = machineName,
                onValueChange = { machineName = it.take(60) },
                label = { Text(if (isSwahili) "Jina la Mashine" else "Machine Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("stationery_meter_machine_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = startCounterInput,
                    onValueChange = { startCounterInput = it.filter(Char::isDigit).take(9) },
                    label = { Text(if (isSwahili) "Mita ya Mwanzo" else "Start Counter") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("stationery_meter_start_input")
                )
                OutlinedTextField(
                    value = endCounterInput,
                    onValueChange = { endCounterInput = it.filter(Char::isDigit).take(9) },
                    label = { Text(if (isSwahili) "Mita ya Mwisho" else "End Counter") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("stationery_meter_end_input")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = jamSheetsInput,
                    onValueChange = { jamSheetsInput = it.filter(Char::isDigit).take(5) },
                    label = { Text(if (isSwahili) "Test / Jam" else "Test / Jam Sheets") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cashierRecordedInput,
                    onValueChange = { cashierRecordedInput = it.filter(Char::isDigit).take(7) },
                    label = { Text(if (isSwahili) "Zilizorekodiwa" else "Cashier Recorded") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("stationery_meter_cashier_input")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = rateInput,
                    onValueChange = { rateInput = it },
                    label = { Text(if (isSwahili) "Bei / Nakala ($currency)" else "Rate / Copy ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it.take(120) },
                    label = { Text(if (isSwahili) "Maelezo ya Zamu" else "Shift Notes") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            if (reconciliation == null) {
                Text(
                    text = if (isSwahili) {
                        "Mita ya mwisho lazima iwe kubwa au sawa na mita ya mwanzo."
                    } else {
                        "End counter must be greater than or equal to start counter."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.danger
                )
            } else {
                val statusColor = when (reconciliation.status) {
                    MeterReconciliationStatus.BALANCED -> posColors.success
                    MeterReconciliationStatus.UNRECORDED_COPIES_WARNING -> posColors.danger
                    MeterReconciliationStatus.OVER_RECORDED_INFO -> posColors.warning
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Nakala halisi za mita" else "Net metered copies")
                            Text("${reconciliation.netExpectedImpressions}", fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Tofauti (Variance)" else "Variance (Meter - POS)")
                            Text(
                                "${reconciliation.varianceImpressions}",
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Hali" else "Status")
                            Text(
                                if (isSwahili) reconciliation.status.labelSw else reconciliation.status.labelEn,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )
                        }
                        if (reconciliation.estimatedLeakageMinor > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (isSwahili) "Thamani isiyorekodiwa" else "Estimated unrecorded value")
                                Text(
                                    MoneyFormatter.format(reconciliation.estimatedLeakageMinor, currency),
                                    fontWeight = FontWeight.Bold,
                                    color = posColors.danger
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val rec = reconciliation ?: return@Button
                    paperViewModel.recordMachineMeterCheck(
                        businessId = businessId,
                        branchId = branchId,
                        machineName = machineName,
                        reconciliation = rec,
                        notes = notesInput,
                        actorUid = actorUid,
                        actorName = actorName
                    ) {
                        notesInput = ""
                    }
                },
                enabled = canOperatePaper && reconciliation != null && !isBusy,
                modifier = Modifier.fillMaxWidth().testTag("stationery_log_meter_audit_button")
            ) {
                Text(if (isSwahili) "Hifadhi Ukaguzi wa Mita" else "Log Meter Audit")
            }
        }
    }
}
