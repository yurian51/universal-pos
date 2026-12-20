package space.altavox.domain.settings

import android.content.Context
import com.google.firebase.FirebaseApp
import java.io.File
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.SmsBusinessConfigEntity

enum class SetupStepState {
    COMPLETED,
    ACTION_REQUIRED,
    OFFLINE_PAUSED
}

data class CloudSetupChecklistItem(
    val id: String,
    val titleEn: String,
    val titleSw: String,
    val detailEn: String,
    val detailSw: String,
    val state: SetupStepState
)

data class CloudReadinessReport(
    val firebaseConfigured: Boolean,
    val localDatabaseReady: Boolean,
    val localDatabaseFileExists: Boolean,
    val smsGatewayUrlConfigured: Boolean,
    val smsGatewayConnected: Boolean,
    val smsGatewaySendingPaused: Boolean,
    val smsUsingPlatformManagedKey: Boolean,
    val queuedSalesCount: Int = 0,
    val queuedSmsCount: Int = 0,
    val firebaseChecklist: List<CloudSetupChecklistItem>,
    val cloudRunSmsChecklist: List<CloudSetupChecklistItem>
) {
    val totalQueuedOfflineItems: Int
        get() = (queuedSalesCount.coerceAtLeast(0) + queuedSmsCount.coerceAtLeast(0))

    val isCloudFullyOperational: Boolean
        get() = firebaseConfigured && smsGatewayUrlConfigured && smsGatewayConnected && !smsGatewaySendingPaused
}

object CloudReadinessDiagnostics {

    fun inspectRuntime(
        context: Context,
        smsConfig: SmsBusinessConfigEntity? = null,
        queuedSalesCount: Int = 0,
        queuedSmsCount: Int = 0,
        hasInternet: Boolean = true
    ): CloudReadinessReport {
        val appCtx = context.applicationContext
        val firebaseConfigured = runCatching {
            FirebaseApp.getApps(appCtx).isNotEmpty() || FirebaseApp.initializeApp(appCtx) != null
        }.getOrDefault(false)

        val dbPath: File? = runCatching { appCtx.getDatabasePath("universal_pos.db") }.getOrNull()
        val localDatabaseReady = runCatching {
            AppDatabase.getInstance(appCtx)
            true
        }.getOrDefault(false)

        return evaluate(
            firebaseConfigured = firebaseConfigured,
            localDatabaseReady = localDatabaseReady,
            localDatabaseFileExists = dbPath?.exists() == true,
            smsBackendUrl = smsConfig?.backendBaseUrl.orEmpty(),
            smsConnected = smsConfig?.connected == true,
            smsSendingPaused = smsConfig?.sendingPaused == true,
            smsUsePlatformManagedKey = smsConfig?.usePlatformManagedKey == true,
            smsDefaultSenderId = smsConfig?.defaultSenderId.orEmpty(),
            queuedSalesCount = queuedSalesCount,
            queuedSmsCount = queuedSmsCount,
            hasInternet = hasInternet
        )
    }

    fun evaluate(
        firebaseConfigured: Boolean,
        localDatabaseReady: Boolean,
        localDatabaseFileExists: Boolean,
        smsBackendUrl: String = "",
        smsConnected: Boolean = false,
        smsSendingPaused: Boolean = false,
        smsUsePlatformManagedKey: Boolean = false,
        smsDefaultSenderId: String = "",
        queuedSalesCount: Int = 0,
        queuedSmsCount: Int = 0,
        hasInternet: Boolean = true
    ): CloudReadinessReport {
        val validHttpsUrl = smsBackendUrl.trim().startsWith("https://", ignoreCase = true)

        val firebaseSteps = listOf(
            CloudSetupChecklistItem(
                id = "fb_config",
                titleEn = "Firebase Project & google-services.json",
                titleSw = "Mradi wa Firebase & google-services.json",
                detailEn = if (firebaseConfigured) {
                    "FirebaseApp initialized for auth, Firestore sync, and App Check."
                } else {
                    "Add app/google-services.json (or set GOOGLE_SERVICES_JSON_BASE64 in Secrets/CI) to enable Google Sign-In and cloud sync."
                },
                detailSw = if (firebaseConfigured) {
                    "FirebaseApp imeanzishwa kwa kuingia, usawazishaji wa Firestore, na App Check."
                } else {
                    "Ongeza app/google-services.json (au weka GOOGLE_SERVICES_JSON_BASE64 kwenye Secrets/CI) ili kuwezesha Google Sign-In na cloud sync."
                },
                state = if (firebaseConfigured) SetupStepState.COMPLETED else SetupStepState.ACTION_REQUIRED
            ),
            CloudSetupChecklistItem(
                id = "offline_room",
                titleEn = "Offline-First Local Room Database",
                titleSw = "Hifadhidata ya Ndani (Offline-First Room)",
                detailEn = if (localDatabaseReady) {
                    val queueNote = if (queuedSalesCount > 0 || queuedSmsCount > 0) {
                        " Queued safely: $queuedSalesCount sales, $queuedSmsCount SMS."
                    } else {
                        " Local sales, inventory, and outbox queues are protected."
                    }
                    "Active on this device.$queueNote"
                } else {
                    "Local storage could not be opened."
                },
                detailSw = if (localDatabaseReady) {
                    val queueNote = if (queuedSalesCount > 0 || queuedSmsCount > 0) {
                        " Foleni salama: mauzo $queuedSalesCount, SMS $queuedSmsCount."
                    } else {
                        " Mauzo ya ndani, stoo, na foleni za usawazishaji ziko salama."
                    }
                    "Inafanya kazi kwenye kifaa hiki.$queueNote"
                } else {
                    "Hifadhidata ya ndani haikuweza kufunguliwa."
                },
                state = if (localDatabaseReady) SetupStepState.COMPLETED else SetupStepState.ACTION_REQUIRED
            ),
            CloudSetupChecklistItem(
                id = "cloud_sync",
                titleEn = "Network & Automatic Sync Queue",
                titleSw = "Mtandao & Foleni ya Usawazishaji",
                detailEn = when {
                    !firebaseConfigured -> "Waiting for Firebase configuration. Offline records stay queued safely."
                    !hasInternet -> "Device is offline; WorkManager will replay queued items once internet returns."
                    else -> "Firebase Cloud Sync ready to reconcile sales, inventory, and customers."
                },
                detailSw = when {
                    !firebaseConfigured -> "Inasubiri usanidi wa Firebase. Rekodi za nje ya mtandao zinahifadhiwa salama."
                    !hasInternet -> "Kifaa kiko nje ya mtandao; WorkManager itatuma foleni mtandao ukirudi."
                    else -> "Usawazishaji wa Firebase uko tayari kuoanisha mauzo, stoo, na wateja."
                },
                state = when {
                    !firebaseConfigured -> SetupStepState.ACTION_REQUIRED
                    !hasInternet -> SetupStepState.OFFLINE_PAUSED
                    else -> SetupStepState.COMPLETED
                }
            )
        )

        val isDirectUpesi = space.altavox.data.sms.UpesiSmsGatewayClient.isDirectUpesiUrl(smsBackendUrl)

        val smsSteps = if (isDirectUpesi) {
            listOf(
                CloudSetupChecklistItem(
                    id = "sms_url",
                    titleEn = "1. UPESI Direct API Endpoint",
                    titleSw = "1. Anuani ya UPESI Direct API",
                    detailEn = "HTTPS endpoint https://upesisms.com/v1 selected.",
                    detailSw = "Anuani ya HTTPS https://upesisms.com/v1 imechaguliwa.",
                    state = if (validHttpsUrl) SetupStepState.COMPLETED else SetupStepState.ACTION_REQUIRED
                ),
                CloudSetupChecklistItem(
                    id = "sms_auth",
                    titleEn = "2. Save & Verify UPESI API Key",
                    titleSw = "2. Hifadhi & Thibitisha UPESI API Key",
                    detailEn = if (smsConnected) {
                        "Verified against /v1/me. Key is encrypted locally using Android Keystore (AES-256-GCM)."
                    } else {
                        "Paste your key from upesisms.com -> API & developers -> API keys and tap Save & Verify Live."
                    },
                    detailSw = if (smsConnected) {
                        "Imethibitishwa kupitia /v1/me. Ufunguo umesimbwa kwenye Android Keystore (AES-256-GCM)."
                    } else {
                        "Bandika ufunguo wako kutoka upesisms.com -> API keys kisha gusa Hifadhi na Thibitisha."
                    },
                    state = if (smsConnected) SetupStepState.COMPLETED else SetupStepState.ACTION_REQUIRED
                ),
                CloudSetupChecklistItem(
                    id = "sms_sender",
                    titleEn = "3. Verify Sender ID & Offline SMS Queue",
                    titleSw = "3. Thibitisha Sender ID & Foleni ya SMS",
                    detailEn = when {
                        smsSendingPaused -> "UPESI sending paused (503). New messages remain queued in Room ($queuedSmsCount waiting)."
                        smsConnected && smsDefaultSenderId.isNotBlank() ->
                            "Default Sender ID \"$smsDefaultSenderId\" ready. Offline messages queue automatically."
                        smsConnected -> "Select an approved Sender ID and run a live test SMS."
                        else -> "Offline SMS messages stay safely queued in Room ($queuedSmsCount waiting) until verified."
                    },
                    detailSw = when {
                        smsSendingPaused -> "Utumaji wa UPESI umesimamishwa (503). Ujumbe unabaki kwenye foleni ($queuedSmsCount unasubiri)."
                        smsConnected && smsDefaultSenderId.isNotBlank() ->
                            "Sender ID \"$smsDefaultSenderId\" iko tayari. Ujumbe wa nje ya mtandao unahifadhiwa kwenye foleni."
                        smsConnected -> "Chagua Sender ID iliyoidhinishwa na tuma SMS ya majaribio."
                        else -> "SMS za nje ya mtandao zinahifadhiwa salama kwenye Room ($queuedSmsCount zinasubiri) hadi ziunganishwe."
                    },
                    state = when {
                        smsSendingPaused -> SetupStepState.OFFLINE_PAUSED
                        smsConnected && smsDefaultSenderId.isNotBlank() -> SetupStepState.COMPLETED
                        else -> SetupStepState.ACTION_REQUIRED
                    }
                )
            )
        } else listOf(
            CloudSetupChecklistItem(
                id = "sms_url",
                titleEn = "1. Deploy Cloud Run Gateway URL",
                titleSw = "1. Weka Anuani ya Cloud Run Gateway",
                detailEn = if (validHttpsUrl) {
                    "Gateway HTTPS endpoint configured."
                } else {
                    "Deploy universal_pos/backend to Google Cloud Run and enter its HTTPS URL in SMS Center -> Connect."
                },
                detailSw = if (validHttpsUrl) {
                    "Anuani ya HTTPS ya Cloud Run imehifadhiwa."
                } else {
                    "Weka universal_pos/backend kwenye Google Cloud Run kisha ingiza anuani yake ya HTTPS kwenye SMS Center -> Connect."
                },
                state = if (validHttpsUrl) SetupStepState.COMPLETED else SetupStepState.ACTION_REQUIRED
            ),
            CloudSetupChecklistItem(
                id = "sms_auth",
                titleEn = "2. Bind UPESI API Key or Platform Account",
                titleSw = "2. Unganisha UPESI API Key au Akaunti ya Jukwaa",
                detailEn = when {
                    smsConnected && smsUsePlatformManagedKey -> "Verified using server-side Secret Manager UPESI key."
                    smsConnected -> "Verified using encrypted merchant UPESI key (AES-256-GCM on Cloud Run)."
                    validHttpsUrl -> "Enter your UPESI key or enable Platform-Managed mode and tap Save & Verify Live."
                    else -> "Requires Cloud Run gateway URL first; raw API keys are never stored on the device."
                },
                detailSw = when {
                    smsConnected && smsUsePlatformManagedKey -> "Imethibitishwa kwa ufunguo wa Secret Manager kwenye seva."
                    smsConnected -> "Imethibitishwa kwa ufunguo uliosimbwa wa mfanyabiashara (AES-256-GCM)."
                    validHttpsUrl -> "Weka ufunguo wa UPESI au washa Akaunti ya Jukwaa kisha gusa Hifadhi na Thibitisha."
                    else -> "Inahitaji anuani ya Cloud Run kwanza; API key haihifadhiwi kamwe kwenye simu."
                },
                state = if (smsConnected) SetupStepState.COMPLETED else SetupStepState.ACTION_REQUIRED
            ),
            CloudSetupChecklistItem(
                id = "sms_sender",
                titleEn = "3. Verify Sender ID & Offline SMS Queue",
                titleSw = "3. Thibitisha Sender ID & Foleni ya SMS",
                detailEn = when {
                    smsSendingPaused -> "Gateway paused (503). New messages remain queued in Room ($queuedSmsCount waiting)."
                    smsConnected && smsDefaultSenderId.isNotBlank() ->
                        "Default Sender ID \"$smsDefaultSenderId\" ready. Offline messages queue automatically."
                    smsConnected -> "Select an approved Sender ID and run a live test SMS."
                    else -> "Offline SMS messages stay safely queued in Room ($queuedSmsCount waiting) until verified."
                },
                detailSw = when {
                    smsSendingPaused -> "Lango limesimamishwa (503). Ujumbe mpya unabaki kwenye foleni ($queuedSmsCount unasubiri)."
                    smsConnected && smsDefaultSenderId.isNotBlank() ->
                        "Sender ID \"$smsDefaultSenderId\" iko tayari. Ujumbe wa nje ya mtandao unahifadhiwa kwenye foleni."
                    smsConnected -> "Chagua Sender ID iliyoidhinishwa na tuma SMS ya majaribio."
                    else -> "SMS za nje ya mtandao zinahifadhiwa salama kwenye Room ($queuedSmsCount zinasubiri) hadi ziunganishwe."
                },
                state = when {
                    smsSendingPaused -> SetupStepState.OFFLINE_PAUSED
                    smsConnected && smsDefaultSenderId.isNotBlank() -> SetupStepState.COMPLETED
                    else -> SetupStepState.ACTION_REQUIRED
                }
            )
        )

        return CloudReadinessReport(
            firebaseConfigured = firebaseConfigured,
            localDatabaseReady = localDatabaseReady,
            localDatabaseFileExists = localDatabaseFileExists,
            smsGatewayUrlConfigured = validHttpsUrl,
            smsGatewayConnected = smsConnected,
            smsGatewaySendingPaused = smsSendingPaused,
            smsUsingPlatformManagedKey = smsUsePlatformManagedKey,
            queuedSalesCount = queuedSalesCount.coerceAtLeast(0),
            queuedSmsCount = queuedSmsCount.coerceAtLeast(0),
            firebaseChecklist = firebaseSteps,
            cloudRunSmsChecklist = smsSteps
        )
    }
}
