package space.altavox.ui.screens.trust

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun UniversalTrustHostScreen(
    posState: PosUiState,
    initialSection: TrustScreenSection? = null,
    onConsumeInitialSection: () -> Unit = {},
    trustViewModel: UniversalTrustViewModel = hiltViewModel()
) {
    val business = posState.activeBusiness
    val member = posState.activeMember
    val actorUid = posState.userProfile?.userId.orEmpty()
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current

    LaunchedEffect(business?.id, actorUid) {
        val bizId = business?.id.orEmpty()
        if (bizId.isNotBlank()) {
            trustViewModel.bindBusiness(bizId, actorUid)
        }
    }
    LaunchedEffect(initialSection) {
        if (initialSection != null) {
            trustViewModel.selectSection(initialSection)
            onConsumeInitialSection()
        }
    }

    val trustState by trustViewModel.uiState.collectAsStateWithLifecycle()

    if (trustState.activeSection != TrustScreenSection.DASHBOARD) {
        BackHandler { trustViewModel.selectSection(TrustScreenSection.DASHBOARD) }
    }

    if (business == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                if (isSw) "Chagua biashara kwanza kufungua Universal Trust." else "Select an active business workspace to access Universal Trust.",
                style = MaterialTheme.typography.bodyMedium,
                color = posColors.mutedText
            )
        }
        return
    }

    val canViewTrust = RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_VIEW) ||
        RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_SUBMIT_KYC) ||
        RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_SUBMIT_KYB)

    if (!canViewTrust) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = posColors.dangerContainer,
                border = BorderStroke(1.dp, posColors.danger.copy(alpha = 0.4f))
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSw) "Ruhusa Imekataliwa" else "Access Restricted",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = posColors.danger
                    )
                    Text(
                        if (isSw) "Huna ruhusa ya TRUST_VIEW au TRUST_SUBMIT_KYC kwenye jukumu lako."
                        else "Your role does not hold Universal Trust permissions (TRUST_VIEW / TRUST_SUBMIT_KYC).",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().testTag("universal_trust_host")) {
        // Header strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = "Universal Trust",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                "Universal Trust 1.0",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isSw) "KYC, KYB, Hatari & Uzingatiaji · ${business.name}"
                                else "KYC, KYB, Risk & Compliance · ${business.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                    TextButton(
                        onClick = { trustViewModel.syncNow(business, actorUid) },
                        enabled = !posState.isOfflineMode && !trustState.isBusy,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("trust_sync_now_button")
                    ) {
                        Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (trustState.unsyncedDraftCount > 0) "Sync (${trustState.unsyncedDraftCount})" else "Sync",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrustScreenSection.entries.forEach { section ->
                        FilterChip(
                            selected = trustState.activeSection == section,
                            onClick = { trustViewModel.selectSection(section) },
                            label = {
                                Text(
                                    if (isSw) section.labelSw else section.labelEn,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("trust_tab_${section.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (trustState.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        trustState.feedbackMessage?.let { msg ->
            Surface(
                color = if (trustState.isErrorFeedback) posColors.dangerContainer else posColors.accentBlueContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("trust_feedback_banner"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (trustState.isErrorFeedback) posColors.danger else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { trustViewModel.clearFeedback() }) {
                        Text(if (isSw) "Funga" else "Dismiss")
                    }
                }
            }
        }

        HorizontalDivider(color = posColors.border)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (trustState.activeSection) {
                TrustScreenSection.DASHBOARD -> UniversalTrustDashboard(
                    posState = posState,
                    trustState = trustState,
                    onNavigateSection = trustViewModel::selectSection,
                    onSelectCase = trustViewModel::selectCase
                )
                TrustScreenSection.KYC_REGISTRATION -> KycRegistrationScreen(
                    posState = posState,
                    trustState = trustState,
                    onSubmitKyc = { fullName, dob, nat, idNum, phone, email, addr, occ, scope, pdpa, bio, submit ->
                        trustViewModel.submitKyc(
                            business = business,
                            member = member,
                            fullName = fullName,
                            dobIso = dob,
                            nationality = nat,
                            nationalIdRaw = idNum,
                            phone = phone,
                            email = email,
                            address = addr,
                            occupation = occ,
                            scope = scope,
                            consentPdpa = pdpa,
                            consentBiometric = bio,
                            submitForVerification = submit,
                            isOfflineMode = posState.isOfflineMode
                        )
                    }
                )
                TrustScreenSection.KYB_REGISTRATION -> KybRegistrationScreen(
                    posState = posState,
                    trustState = trustState,
                    onSubmitKyb = { legal, trade, structure, regNo, tin, lic, auth, regAddr, opAddr, sec, incDate, submit ->
                        trustViewModel.submitKyb(
                            business = business,
                            member = member,
                            legalName = legal,
                            tradingName = trade,
                            entityStructure = structure,
                            registrationNumber = regNo,
                            tinNumber = tin,
                            licenceNumber = lic,
                            authority = auth,
                            registeredAddress = regAddr,
                            operatingAddress = opAddr,
                            sector = sec,
                            incorporationDateIso = incDate,
                            submitForVerification = submit,
                            isOfflineMode = posState.isOfflineMode
                        )
                    }
                )
                TrustScreenSection.IDENTITY_DOCUMENTS -> IdentityDocumentScreen(
                    posState = posState,
                    trustState = trustState,
                    onOpenCapture = { trustViewModel.selectSection(TrustScreenSection.DOCUMENT_CAPTURE) }
                )
                TrustScreenSection.BUSINESS_OWNERSHIP -> BusinessOwnershipScreen(
                    posState = posState,
                    trustState = trustState,
                    onAddParty = { profileId, caseId, role, name, nat, idNum, pct, indirect, mech, title, phone ->
                        trustViewModel.addOwnershipParty(
                            businessId = business.id,
                            member = member,
                            businessProfileId = profileId,
                            kybCaseId = caseId,
                            ownerRole = role,
                            fullName = name,
                            nationality = nat,
                            nationalIdRaw = idNum,
                            ownershipPercent = pct,
                            isIndirect = indirect,
                            controlMechanism = mech,
                            titleOrDesignation = title,
                            phoneOrMandate = phone
                        )
                    }
                )
                TrustScreenSection.DOCUMENT_CAPTURE -> DocumentCaptureScreen(
                    posState = posState,
                    trustState = trustState,
                    onAttachDocument = { caseId, caseType, profileId, docType, docNum, expiry, auth, uri, ocr, bioConsent ->
                        trustViewModel.attachDocument(
                            business = business,
                            member = member,
                            caseId = caseId,
                            caseType = caseType,
                            profileId = profileId,
                            documentType = docType,
                            documentNumberRaw = docNum,
                            expiryDateIso = expiry,
                            issuingAuthorityOrCountry = auth,
                            documentUri = uri,
                            runOcr = ocr,
                            biometricConsentConfirmed = bioConsent,
                            isOfflineMode = posState.isOfflineMode
                        )
                    }
                )
                TrustScreenSection.VERIFICATION_STATUS -> VerificationStatusScreen(
                    posState = posState,
                    trustState = trustState,
                    onSelectCase = { cid, ctype -> trustViewModel.selectCase(cid, ctype) },
                    onRunProviderCheck = { cid, ctype, provider ->
                        trustViewModel.runProviderCheck(business, member, cid, ctype, provider, posState.isOfflineMode)
                    }
                )
                TrustScreenSection.MANUAL_REVIEW -> ManualReviewScreen(
                    posState = posState,
                    trustState = trustState,
                    onDecide = { cid, ctype, target, reason ->
                        trustViewModel.decideCase(business, member, cid, ctype, target, reason, posState.isOfflineMode)
                    }
                )
                TrustScreenSection.RISK_ASSESSMENT -> RiskAssessmentScreen(
                    posState = posState,
                    trustState = trustState,
                    onOverrideSignal = { cid, ctype, code, reason ->
                        trustViewModel.overrideRiskSignal(business.id, member, cid, ctype, code, reason)
                    }
                )
                TrustScreenSection.COMPLIANCE -> ComplianceDashboard(
                    posState = posState,
                    trustState = trustState,
                    onSubmitDsr = { cid, name, reqType, detail ->
                        trustViewModel.submitDsr(business.id, member, cid, name, reqType, detail)
                    }
                )
                TrustScreenSection.AUDIT_HISTORY -> AuditHistoryScreen(
                    posState = posState,
                    trustState = trustState
                )
                TrustScreenSection.DOCUMENT_EXPIRY -> DocumentExpiryScreen(
                    posState = posState,
                    trustState = trustState,
                    onRunSweep = { trustViewModel.runExpirySweep(business.id, member) }
                )
                TrustScreenSection.TRUST_SETTINGS -> TrustSettingsScreen(
                    posState = posState,
                    trustState = trustState,
                    onSaveProvider = { cfg -> trustViewModel.saveProviderConfig(business.id, member, cfg) },
                    onSavePolicy = { cat, days, makerChecker, creditCap, warnDays ->
                        trustViewModel.saveRetentionPolicy(
                            business.id, member, cat, days, makerChecker, creditCap, warnDays
                        )
                    }
                )
            }
        }
    }
}
