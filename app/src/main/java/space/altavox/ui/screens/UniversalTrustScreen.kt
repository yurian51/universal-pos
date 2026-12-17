package space.altavox.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.domain.identity.BusinessEntityType
import space.altavox.domain.identity.IdentityDocumentType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalTrustScreen(
    businessId: String,
    isSwahili: Boolean,
    isBusinessOwner: Boolean,
    onBack: () -> Unit,
    viewModel: UniversalTrustViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(isBusinessOwner) { if (!isBusinessOwner) selectedTab = 0 }
    val kycPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.uploadKycDocument(businessId, uri)
    }
    val kybPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.uploadKybDocument(businessId, uri)
    }

    LaunchedEffect(state.successMessage, state.errorMessage) {
        val message = state.errorMessage ?: state.successMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearMessages()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Universal Trust") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isSwahili) "Rudi" else "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (businessId.isBlank()) {
                Text(
                    if (isSwahili) "Chagua biashara kwanza ili kuendelea." else "Select a business workspace to continue.",
                    modifier = Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
                return@Column
            }

            Text(
                text = if (isSwahili) "Uthibitisho wa mtu na biashara" else "Identity and business verification",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Text(
                text = if (isSwahili) "Nyaraka hupakiwa kwenye hifadhi binafsi. Mauzo ya kawaida hayaathiriwi na hatua hizi." else "Documents are uploaded to private storage. These checks do not block ordinary POS sales.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("KYC") }
                )
                if (isBusinessOwner) {
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("KYB") }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (selectedTab == 0) {
                    KycForm(
                        state = state,
                        isSwahili = isSwahili,
                        onPickDocument = { kycPicker.launch("*/*") },
                        onSubmit = { viewModel.submitKyc(businessId) },
                        onName = viewModel::updateKycFullName,
                        onDob = viewModel::updateKycDateOfBirth,
                        onNationality = viewModel::updateKycNationality,
                        onPhone = viewModel::updateKycPhone,
                        onAddress = viewModel::updateKycAddress,
                        onDocumentType = viewModel::updateKycDocumentType,
                        onExpiry = viewModel::updateKycDocumentExpiry
                    )
                } else {
                    KybForm(
                        state = state,
                        isSwahili = isSwahili,
                        onPickDocument = { kybPicker.launch("*/*") },
                        onSubmit = { viewModel.submitKyb(businessId) },
                        onLegalName = viewModel::updateKybLegalName,
                        onTradingName = viewModel::updateKybTradingName,
                        onEntityType = viewModel::updateKybEntityType,
                        onRegistration = viewModel::updateKybRegistrationNumber,
                        onTin = viewModel::updateKybTin,
                        onLicence = viewModel::updateKybLicenceNumber,
                        onCountry = viewModel::updateKybCountryCode,
                        onAddress = viewModel::updateKybAddress,
                        onDisclosure = viewModel::updateOwnershipDisclosureComplete,
                        onAddOwner = viewModel::addOwner,
                        onRemoveOwner = viewModel::removeOwner,
                        onUpdateOwner = viewModel::updateOwner
                    )
                }
            }
        }
    }
}

@Composable
private fun KycForm(
    state: UniversalTrustUiState,
    isSwahili: Boolean,
    onPickDocument: () -> Unit,
    onSubmit: () -> Unit,
    onName: (String) -> Unit,
    onDob: (String) -> Unit,
    onNationality: (String) -> Unit,
    onPhone: (String) -> Unit,
    onAddress: (String) -> Unit,
    onDocumentType: (IdentityDocumentType) -> Unit,
    onExpiry: (String) -> Unit
) {
    FormSection(if (isSwahili) "Taarifa za mtu binafsi" else "Individual identity")
    OutlinedTextField(state.kycFullName, onName, label = { Text(if (isSwahili) "Majina kamili ya kisheria" else "Full legal name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kycDateOfBirth, onDob, label = { Text("Date of birth (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kycNationality, onNationality, label = { Text(if (isSwahili) "Uraia (ISO, mfano TZ)" else "Nationality (ISO, e.g. TZ)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kycPhone, onPhone, label = { Text(if (isSwahili) "Simu (+255...)" else "Phone (+255...)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kycAddress, onAddress, label = { Text(if (isSwahili) "Anuani ya makazi" else "Residential address") }, modifier = Modifier.fillMaxWidth(), minLines = 2)

    FormSection(if (isSwahili) "Aina ya kitambulisho" else "Identity document type")
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IdentityDocumentType.entries.forEach { type ->
            FilterChip(
                selected = state.kycDocumentType == type,
                onClick = { onDocumentType(type) },
                label = { Text(type.name.replace('_', ' ')) }
            )
        }
    }
    OutlinedTextField(state.kycDocumentExpiry, onExpiry, label = { Text("Document expiry (YYYY-MM-DD, optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Button(onClick = onPickDocument, enabled = !state.isUploading, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.CloudUpload, contentDescription = null)
        Text(if (isSwahili) "Pakia kitambulisho" else "Upload identity document", modifier = Modifier.padding(start = 8.dp))
    }
    Text(
        text = state.kycDocument?.storagePath?.substringAfterLast('/') ?: if (isSwahili) "Hakuna nyaraka iliyopakiwa" else "No document uploaded",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Button(onClick = onSubmit, enabled = !state.isSubmitting && !state.isUploading, modifier = Modifier.fillMaxWidth()) {
        Text(if (state.isSubmitting) "Submitting…" else if (isSwahili) "Wasilisha KYC" else "Submit KYC")
    }
}

@Composable
private fun KybForm(
    state: UniversalTrustUiState,
    isSwahili: Boolean,
    onPickDocument: () -> Unit,
    onSubmit: () -> Unit,
    onLegalName: (String) -> Unit,
    onTradingName: (String) -> Unit,
    onEntityType: (BusinessEntityType) -> Unit,
    onRegistration: (String) -> Unit,
    onTin: (String) -> Unit,
    onLicence: (String) -> Unit,
    onCountry: (String) -> Unit,
    onAddress: (String) -> Unit,
    onDisclosure: (Boolean) -> Unit,
    onAddOwner: () -> Unit,
    onRemoveOwner: (String) -> Unit,
    onUpdateOwner: (String, (TrustOwnerDraft) -> TrustOwnerDraft) -> Unit
) {
    FormSection(if (isSwahili) "Taarifa za biashara" else "Business identity")
    OutlinedTextField(state.kybLegalName, onLegalName, label = { Text(if (isSwahili) "Jina rasmi la biashara" else "Registered legal name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kybTradingName, onTradingName, label = { Text(if (isSwahili) "Jina la biashara (trading name)" else "Trading name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

    Text(if (isSwahili) "Muundo wa kisheria" else "Legal entity type", style = MaterialTheme.typography.labelLarge)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BusinessEntityType.entries.chunked(2).forEach { rowTypes ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowTypes.forEach { type ->
                    FilterChip(
                        selected = state.kybEntityType == type,
                        onClick = { onEntityType(type) },
                        label = { Text(type.name.replace('_', ' ')) }
                    )
                }
            }
        }
    }

    OutlinedTextField(state.kybRegistrationNumber, onRegistration, label = { Text(if (isSwahili) "Namba ya usajili BRELA" else "Business registration number") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kybTin, onTin, label = { Text("TIN") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kybLicenceNumber, onLicence, label = { Text(if (isSwahili) "Namba ya leseni ya biashara" else "Business licence number") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kybCountryCode, onCountry, label = { Text(if (isSwahili) "Nchi (ISO, mfano TZ)" else "Country code (ISO, e.g. TZ)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(state.kybAddress, onAddress, label = { Text(if (isSwahili) "Anuani iliyosajiliwa" else "Registered business address") }, modifier = Modifier.fillMaxWidth(), minLines = 2)

    FormSection(if (isSwahili) "Wamiliki na beneficial owners" else "Owners and beneficial owners")
    state.kybOwners.forEach { owner ->
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isSwahili) "Mmiliki" else "Owner", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { onRemoveOwner(owner.id) }, enabled = state.kybOwners.size > 1) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null)
                        Text(if (isSwahili) "Ondoa" else "Remove")
                    }
                }
                OutlinedTextField(
                    value = owner.fullName,
                    onValueChange = { value -> onUpdateOwner(owner.id) { it.copy(fullName = value) } },
                    label = { Text(if (isSwahili) "Jina kamili" else "Full legal name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = owner.ownershipPercent,
                    onValueChange = { value -> onUpdateOwner(owner.id) { it.copy(ownershipPercent = value) } },
                    label = { Text(if (isSwahili) "Umiliki (%)" else "Ownership (%)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = owner.isBeneficialOwner,
                        onCheckedChange = { value -> onUpdateOwner(owner.id) { it.copy(isBeneficialOwner = value) } }
                    )
                    Text(if (isSwahili) "Mmiliki halisi (beneficial owner)" else "Beneficial owner")
                }
            }
        }
    }
    TextButton(onClick = onAddOwner, enabled = state.kybOwners.size < 20) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Text(if (isSwahili) "Ongeza mmiliki" else "Add another owner")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = state.ownershipDisclosureComplete, onCheckedChange = onDisclosure)
        Text(if (isSwahili) "Nimetoa taarifa kamili za umiliki (jumla 100%)" else "Ownership disclosure is complete (total 100%)")
    }

    FormSection(if (isSwahili) "Nyaraka za biashara" else "Business documents")
    Button(onClick = onPickDocument, enabled = !state.isUploading, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.CloudUpload, contentDescription = null)
        Text(if (isSwahili) "Pakia nyaraka za biashara" else "Upload business document", modifier = Modifier.padding(start = 8.dp))
    }
    state.kybDocumentReferences.forEach { path ->
        Text(path.substringAfterLast('/'), style = MaterialTheme.typography.bodySmall)
    }
    if (state.kybDocumentReferences.isEmpty()) {
        Text(if (isSwahili) "Pakia angalau nyaraka moja." else "Upload at least one supporting document.", color = MaterialTheme.colorScheme.error)
    }
    Button(onClick = onSubmit, enabled = !state.isSubmitting && !state.isUploading, modifier = Modifier.fillMaxWidth()) {
        Text(if (state.isSubmitting) "Submitting…" else if (isSwahili) "Wasilisha KYB" else "Submit KYB")
    }
}

@Composable
private fun FormSection(title: String) {
    Spacer(modifier = Modifier.height(4.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    HorizontalDivider()
}
