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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import space.altavox.domain.trust.TrustOwnerRole
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun BusinessOwnershipScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onAddParty: (
        profileId: String,
        kybCaseId: String,
        role: TrustOwnerRole,
        fullName: String,
        nationality: String,
        idNum: String,
        ownershipPct: Double,
        isIndirect: Boolean,
        controlMechanism: String,
        titleOrDesignation: String,
        phoneOrMandate: String
    ) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current

    val activeKyb = trustState.kybCases.firstOrNull { it.id == trustState.selectedCaseId }
        ?: trustState.kybCases.firstOrNull()
    val profileId = activeKyb?.businessProfileId.orEmpty()
    val kybCaseId = activeKyb?.id.orEmpty()

    var ownerRole by remember { mutableStateOf(TrustOwnerRole.BENEFICIAL_OWNER) }
    var fullName by remember { mutableStateOf("") }
    var nationality by remember { mutableStateOf("TZ") }
    var idNum by remember { mutableStateOf("") }
    var ownershipPctStr by remember { mutableStateOf("25") }
    var isIndirect by remember { mutableStateOf(false) }
    var controlMechanism by remember { mutableStateOf("Direct Shareholding") }
    var titleOrDesignation by remember { mutableStateOf("") }
    var phoneOrMandate by remember { mutableStateOf("") }

    val totalUboPct = remember(trustState.beneficialOwners, profileId) {
        trustState.beneficialOwners
            .filter { profileId.isBlank() || it.businessProfileId == profileId }
            .sumOf { it.ownershipPercent }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("business_ownership_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Umiliki, Wakurugenzi & Wamiliki Wanufaika (UBO)" else "Ownership, UBO & Governance",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (activeKyb != null) "Active KYB: ${activeKyb.businessDisplayName} (${activeKyb.entityStructure})"
                else "Create a KYB Business Registration first to link ownership records.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (totalUboPct > 100.01) posColors.dangerContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isSw) "Jumla ya Hisa za UBO" else "Declared UBO Shareholding", style = MaterialTheme.typography.labelMedium)
                        Text("${"%.1f".format(totalUboPct)}%", fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { (totalUboPct.toFloat() / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (totalUboPct > 100.01) {
                        Text(
                            if (isSw) "Tahadhari: Jumla ya hisa imezidi 100%!" else "Warning: Total declared ownership exceeds 100%!",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.danger
                        )
                    }
                }
            }
        }

        if (activeKyb != null) {
            item {
                Text(if (isSw) "Ongeza Mhusika" else "Add Ownership / Governance Party", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrustOwnerRole.entries.forEach { r ->
                        FilterChip(
                            selected = ownerRole == r,
                            onClick = { ownerRole = r },
                            label = { Text(if (isSw) r.labelSw else r.labelEn, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(if (isSw) "Jina Kamili*" else "Full Name*") },
                    modifier = Modifier.fillMaxWidth().testTag("ownership_full_name_input"),
                    singleLine = true
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nationality,
                        onValueChange = { nationality = it },
                        label = { Text(if (isSw) "Uraia" else "Nationality") },
                        modifier = Modifier.weight(0.7f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = ownershipPctStr,
                        onValueChange = { ownershipPctStr = it },
                        label = { Text(if (isSw) "Hisa %" else "Ownership %") },
                        modifier = Modifier.weight(0.8f),
                        singleLine = true
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = idNum,
                    onValueChange = { idNum = it },
                    label = { Text("NIDA / Passport No.") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            if (ownerRole == TrustOwnerRole.BENEFICIAL_OWNER) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = isIndirect,
                            onCheckedChange = { isIndirect = it },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        Text(if (isSw) "Umiliki Usio wa Moja kwa Moja (Indirect)" else "Indirect Ownership / Holding Entity", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = controlMechanism,
                        onValueChange = { controlMechanism = it },
                        label = { Text(if (isSw) "Njia ya Udhibiti" else "Control Mechanism") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
            if (ownerRole == TrustOwnerRole.DIRECTOR || ownerRole == TrustOwnerRole.AUTHORIZED_REPRESENTATIVE) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = titleOrDesignation,
                            onValueChange = { titleOrDesignation = it },
                            label = { Text(if (isSw) "Cheo" else "Title / Designation") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = phoneOrMandate,
                            onValueChange = { phoneOrMandate = it },
                            label = { Text(if (isSw) "Simu / Rejea ya Mamlaka" else "Phone / Mandate Ref") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        onAddParty(
                            profileId,
                            kybCaseId,
                            ownerRole,
                            fullName,
                            nationality,
                            idNum,
                            ownershipPctStr.toDoubleOrNull() ?: 0.0,
                            isIndirect,
                            controlMechanism,
                            titleOrDesignation,
                            phoneOrMandate
                        )
                        fullName = ""
                        idNum = ""
                    },
                    enabled = !trustState.isBusy,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("ownership_add_button")
                ) {
                    Text(if (isSw) "Ongeza Mhusika" else "Add ${ownerRole.labelEn}")
                }
            }
        }

        item {
            Text(
                if (isSw) "Wamiliki Wanufaika (${trustState.beneficialOwners.size})" else "Beneficial Owners (${trustState.beneficialOwners.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(trustState.beneficialOwners, key = { it.id }) { ubo ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text("${ubo.fullName} — ${ubo.ownershipPercent}%", fontWeight = FontWeight.SemiBold)
                    Text(
                        "${if (ubo.isIndirectOwnership) "Indirect" else "Direct"} • ${ubo.controlMechanism} • ID ${ubo.idDocumentMasked.ifBlank { "—" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        item {
            Text(
                if (isSw) "Wakurugenzi & Wawakilishi (${trustState.directors.size + trustState.authorizedRepresentatives.size})"
                else "Directors & Authorized Representatives (${trustState.directors.size + trustState.authorizedRepresentatives.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(trustState.directors, key = { it.id }) { dir ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text("${dir.fullName} • ${dir.title}", fontWeight = FontWeight.SemiBold)
                    Text("Director • ID ${dir.idDocumentMasked.ifBlank { "—" }} • ${dir.nationality}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
            }
        }
        items(trustState.authorizedRepresentatives, key = { it.id }) { rep ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text("${rep.fullName} • ${rep.designation}", fontWeight = FontWeight.SemiBold)
                    Text("Authorized Rep • Mandate ${rep.mandateReference.ifBlank { "—" }}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
            }
        }
    }
}
