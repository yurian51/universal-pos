package space.altavox.ui.screens.trust

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.trust.LegalEntityStructure
import space.altavox.domain.trust.TrustSubjectScope
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun KycRegistrationScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onSubmitKyc: (
        fullName: String,
        dobIso: String,
        nationality: String,
        nationalIdRaw: String,
        phone: String,
        email: String,
        address: String,
        occupation: String,
        scope: TrustSubjectScope,
        consentPdpa: Boolean,
        consentBiometric: Boolean,
        submitForVerification: Boolean
    ) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current

    var fullName by remember { mutableStateOf("") }
    var dobIso by remember { mutableStateOf("") }
    var nationality by remember { mutableStateOf("TZ") }
    var nationalId by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var occupation by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(TrustSubjectScope.BUSINESS_ONBOARDING) }
    var consentPdpa by remember { mutableStateOf(false) }
    var consentBiometric by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("kyc_registration_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Usajili wa KYC ya Mtu Binafsi" else "Individual KYC Registration",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "NIDA / Pasipoti / Leseni huhifadhiwa kwa usimbaji fiche wa AES-256-GCM."
                else "Sensitive IDs are masked in summaries and encrypted via AndroidKeyStore AES-256-GCM.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }

        item {
            Text(if (isSw) "Lengo la KYC" else "Verification Scope", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TrustSubjectScope.entries.forEach { s ->
                    FilterChip(
                        selected = scope == s,
                        onClick = { scope = s },
                        label = { Text(if (isSw) s.labelSw else s.labelEn, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text(if (isSw) "Jina Kamili*" else "Full Legal Name*") },
                modifier = Modifier.fillMaxWidth().testTag("kyc_full_name_input"),
                singleLine = true
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dobIso,
                    onValueChange = { dobIso = it },
                    label = { Text(if (isSw) "Tarehe ya Kuzaliwa (YYYY-MM-DD)" else "DOB (YYYY-MM-DD)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = nationality,
                    onValueChange = { nationality = it },
                    label = { Text(if (isSw) "Uraia" else "Nationality") },
                    modifier = Modifier.weight(0.7f),
                    singleLine = true
                )
            }
        }
        item {
            OutlinedTextField(
                value = nationalId,
                onValueChange = { nationalId = it },
                label = { Text(if (isSw) "Namba ya NIDA / Pasipoti / Leseni" else "NIDA / Passport / Licence Number") },
                placeholder = { Text("YYYYMMDD-XXXXX-XXXXX-XX") },
                modifier = Modifier.fillMaxWidth().testTag("kyc_id_number_input"),
                singleLine = true
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(if (isSw) "Simu" else "Phone") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
        }
        item {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(if (isSw) "Anwani ya Makazi" else "Residential Address") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = occupation,
                onValueChange = { occupation = it },
                label = { Text(if (isSw) "Kazi / Wadhifa" else "Occupation / Role") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = consentPdpa,
                            onCheckedChange = { consentPdpa = it },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("kyc_pdpa_consent_checkbox")
                        )
                        Text(
                            if (isSw) "Nakubali uchakataji wa taarifa za utambulisho kwa mujibu wa PDPA 2022 na AML/KYC."
                            else "I acknowledge PDPA 2022 notice and consent to identity processing for KYC/AML compliance.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = consentBiometric,
                            onCheckedChange = { consentBiometric = it },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        Text(
                            if (isSw) "(Hiari) Nakubali uhakiki wa picha ya uso; mbadala wa ukaguzi wa kawaida upo."
                            else "(Optional) Consent to selfie/liveness check; manual document review remains available without biometrics.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        onSubmitKyc(fullName, dobIso, nationality, nationalId, phone, email, address, occupation, scope, consentPdpa, consentBiometric, false)
                    },
                    enabled = !trustState.isBusy,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("kyc_save_draft_button")
                ) {
                    Text(if (isSw) "Hifadhi Rasimu" else "Save Draft")
                }
                Button(
                    onClick = {
                        onSubmitKyc(fullName, dobIso, nationality, nationalId, phone, email, address, occupation, scope, consentPdpa, consentBiometric, true)
                    },
                    enabled = !trustState.isBusy,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("kyc_submit_button")
                ) {
                    Text(if (isSw) "Wasilisha Uhakiki" else "Submit KYC")
                }
            }
        }
    }
}

@Composable
fun KybRegistrationScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onSubmitKyb: (
        legalName: String,
        tradingName: String,
        entityStructure: LegalEntityStructure,
        regNo: String,
        tin: String,
        licenceNo: String,
        authority: String,
        registeredAddr: String,
        operatingAddr: String,
        sector: String,
        incorporationDateIso: String,
        submitForVerification: Boolean
    ) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current
    val activeBiz = posState.activeBusiness

    var legalName by remember(activeBiz?.id) { mutableStateOf(activeBiz?.name.orEmpty()) }
    var tradingName by remember(activeBiz?.id) { mutableStateOf(activeBiz?.name.orEmpty()) }
    var structure by remember { mutableStateOf(LegalEntityStructure.LIMITED_COMPANY) }
    var regNo by remember { mutableStateOf("") }
    var tin by remember(activeBiz?.id) { mutableStateOf(activeBiz?.tinNumber.orEmpty()) }
    var licenceNo by remember { mutableStateOf("") }
    var authority by remember { mutableStateOf("BRELA") }
    var registeredAddr by remember(activeBiz?.id) { mutableStateOf(activeBiz?.address.orEmpty()) }
    var operatingAddr by remember(activeBiz?.id) { mutableStateOf(activeBiz?.address.orEmpty()) }
    var sector by remember(activeBiz?.id) { mutableStateOf(activeBiz?.businessType.orEmpty()) }
    var incDate by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("kyb_registration_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Usajili wa KYB ya Biashara" else "Business KYB Registration",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "Inasaidia Sole Proprietorship, Partnership, Limited Company, NGO & Custom."
                else "Supports Sole Proprietorship, Partnership, Limited Company, NGO/Trust & Cooperative.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }

        item {
            Text(if (isSw) "Muundo wa Kisheria" else "Legal Entity Structure", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LegalEntityStructure.entries.forEach { st ->
                    FilterChip(
                        selected = structure == st,
                        onClick = { structure = st },
                        label = { Text(if (isSw) st.labelSw else st.labelEn, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
            Text(
                if (isSw) "Nyaraka Zinazohitajika: ${structure.requiredBusinessDocTypes.joinToString { it.labelSw }}"
                else "Required Docs: ${structure.requiredBusinessDocTypes.joinToString { it.labelEn }}",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.accentBlue
            )
        }

        item {
            OutlinedTextField(
                value = legalName,
                onValueChange = { legalName = it },
                label = { Text(if (isSw) "Jina Rasmi la Kisheria*" else "Registered Legal Name*") },
                modifier = Modifier.fillMaxWidth().testTag("kyb_legal_name_input"),
                singleLine = true
            )
        }
        item {
            OutlinedTextField(
                value = tradingName,
                onValueChange = { tradingName = it },
                label = { Text(if (isSw) "Jina la Biashara" else "Trading Name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = regNo,
                    onValueChange = { regNo = it },
                    label = { Text(if (isSw) "Namba ya BRELA" else "BRELA / Reg No.") },
                    modifier = Modifier.weight(1f).testTag("kyb_reg_no_input"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = tin,
                    onValueChange = { tin = it },
                    label = { Text("TRA TIN (XXX-XXX-XXX)") },
                    modifier = Modifier.weight(1f).testTag("kyb_tin_input"),
                    singleLine = true
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = licenceNo,
                    onValueChange = { licenceNo = it },
                    label = { Text(if (isSw) "Leseni ya Biashara" else "Business Licence No.") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = authority,
                    onValueChange = { authority = it },
                    label = { Text(if (isSw) "Mamlaka" else "Authority") },
                    modifier = Modifier.weight(0.8f),
                    singleLine = true
                )
            }
        }
        item {
            OutlinedTextField(
                value = registeredAddr,
                onValueChange = { registeredAddr = it },
                label = { Text(if (isSw) "Anwani Iliyosajiliwa" else "Registered Address") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = operatingAddr,
                onValueChange = { operatingAddr = it },
                label = { Text(if (isSw) "Anwani ya Uendeshaji" else "Operating Address") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = sector,
                    onValueChange = { sector = it },
                    label = { Text(if (isSw) "Sekta" else "Industry Sector") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = incDate,
                    onValueChange = { incDate = it },
                    label = { Text("Inc. Date (YYYY-MM-DD)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        onSubmitKyb(legalName, tradingName, structure, regNo, tin, licenceNo, authority, registeredAddr, operatingAddr, sector, incDate, false)
                    },
                    enabled = !trustState.isBusy,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("kyb_save_draft_button")
                ) {
                    Text(if (isSw) "Hifadhi Rasimu" else "Save Draft")
                }
                Button(
                    onClick = {
                        onSubmitKyb(legalName, tradingName, structure, regNo, tin, licenceNo, authority, registeredAddr, operatingAddr, sector, incDate, true)
                    },
                    enabled = !trustState.isBusy,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("kyb_submit_button")
                ) {
                    Text(if (isSw) "Wasilisha KYB" else "Submit KYB")
                }
            }
        }
    }
}
