package space.altavox.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import space.altavox.domain.model.AppBrand
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.posSettingsDataStore by preferencesDataStore(name = "altavox_universal_pos_prefs")

object AndroidKeystoreVault {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "altavox_universal_pos_aes256_master"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_LENGTH_BITS = 128

    @Volatile
    private var jvmTestFallbackKey: SecretKey? = null

    fun isAndroidKeystoreKeyActive(): Boolean =
        runCatching { getOrCreateKey().second == ANDROID_KEYSTORE }.getOrDefault(false)

    fun isHardwareKeystoreAvailable(): Boolean = runCatching {
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        true
    }.getOrDefault(false)

    private fun getOrCreateKey(): Pair<SecretKey, String> {
        val ksResult = runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing to ANDROID_KEYSTORE
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey() to ANDROID_KEYSTORE
        }
        return ksResult.getOrElse {
            val key = jvmTestFallbackKey ?: synchronized(this) {
                jvmTestFallbackKey ?: ByteArray(32).also { SecureRandom().nextBytes(it) }.let {
                    SecretKeySpec(it, "AES")
                }.also { jvmTestFallbackKey = it }
            }
            key to "JVM_EPHEMERAL_TEST_KEY"
        }
    }

    fun isKeyHardwareBacked(): Boolean = runCatching {
        val (key, provider) = getOrCreateKey()
        if (provider != ANDROID_KEYSTORE) return@runCatching false
        val keyInfo = javax.crypto.SecretKeyFactory
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .getKeySpec(key, KeyInfo::class.java) as KeyInfo
        keyInfo.isInsideSecureHardware
    }.getOrDefault(false)

    fun getKeystoreStatusSummary(): String {
        val (_, provider) = getOrCreateKey()
        return if (provider == ANDROID_KEYSTORE) {
            val hardware = if (isKeyHardwareBacked()) "hardware-backed" else "software-backed"
            "AndroidKeyStore AES-256-GCM active ($hardware, $KEY_ALIAS)"
        } else {
            "Local AES-256-GCM active ($provider)"
        }
    }

    fun encrypt(plaintext: String): String {
        val (key, provider) = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "v1|$provider|$ivB64|$ctB64"
    }

    fun decrypt(sealedPayload: String): String {
        val parts = sealedPayload.split("|")
        require(parts.size == 4 && parts[0] == "v1") { "Invalid encrypted payload envelope" }
        val (key, _) = getOrCreateKey()
        val iv = Base64.decode(parts[2], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[3], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val plain = cipher.doFinal(ciphertext)
        return String(plain, Charsets.UTF_8)
    }

    fun sealBackupEnvelope(businessId: String, businessName: String, jsonPayload: String): String {
        require(businessId.isNotBlank()) { "Backup account scope is required." }
        val authenticatedPayload = JSONObject().apply {
            put("businessId", businessId)
            put("businessName", businessName)
            put("payload", jsonPayload)
        }.toString()
        val encrypted = encrypt(authenticatedPayload)
        val sha = MessageDigest.getInstance("SHA-256")
            .digest(authenticatedPayload.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        return JSONObject().apply {
            put("format", "UNIVERSAL_POS_ENCRYPTED_BACKUP_V2")
            put("developer", AppBrand.APP_NAME)
            put("website", "https://altavox.space")
            put("businessId", businessId)
            put("businessName", businessName)
            put("algorithm", TRANSFORMATION)
            put("plaintextSha256", sha)
            put("createdEpochMs", System.currentTimeMillis())
            put("ciphertextEnvelope", encrypted)
        }.toString(2)
    }

    fun unsealBackupEnvelope(envelopeJson: String): Result<String> = runCatching {
        val obj = JSONObject(envelopeJson)
        require(obj.optString("format") == "UNIVERSAL_POS_ENCRYPTED_BACKUP_V2") {
            "Unsupported or legacy backup envelope format."
        }
        val encrypted = obj.getString("ciphertextEnvelope")
        val authenticatedPayload = decrypt(encrypted)
        val expectedSha = obj.optString("plaintextSha256")
        require(expectedSha.matches(Regex("[0-9a-f]{64}"))) {
            "Backup integrity checksum is missing or malformed."
        }
        val actualSha = MessageDigest.getInstance("SHA-256")
            .digest(authenticatedPayload.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        require(actualSha == expectedSha) { "Backup integrity checksum mismatch" }
        val bound = JSONObject(authenticatedPayload)
        require(bound.optString("businessId") == obj.optString("businessId")) {
            "Backup account scope authentication failed."
        }
        require(bound.optString("businessName") == obj.optString("businessName")) {
            "Backup business identity authentication failed."
        }
        bound.getString("payload")
    }
}

data class PosLocalPreferences(
    val preferredLanguage: String = "",
    val darkTheme: Boolean? = null,
    val preferredPrinterAddress: String = "",
    val preferredPrinterName: String = "",
    val deviceSessionId: String = "",
    val lowStockNotificationsEnabled: Boolean = true,
    val notificationsPermissionPrompted: Boolean = false,
    val lowStockThresholdOverride: Long = 0L,
    val dailyRevenueGoalMinor: Long = 0L,
    val monthlyRevenueGoalMinor: Long = 0L,
    val analyticsConsentEnabled: Boolean = false,
    val diagnosticsSharingEnabled: Boolean = false,
    val hideFinancialAmounts: Boolean = false,
    val posCatalogListView: Boolean = false,
    val recentMenuRoutes: List<String> = emptyList(),
    val showFinancialPulse: Boolean = true,
    val showSyncAndBackupHealth: Boolean = true,
    val showAlertsAndTasks: Boolean = true,
    val showBiHighlights: Boolean = true,
    val showQuickActions: Boolean = true,
    val smsBackendBaseUrl: String = "",
    val smsFeatureEnabled: Boolean = false
)

class PosPreferencesStore(private val context: Context) {
    private val keyPreferredLanguage = stringPreferencesKey("preferred_language")
    private val keyDarkTheme = booleanPreferencesKey("dark_theme")
    private val keyHasThemeOverride = booleanPreferencesKey("has_theme_override")
    private val keyPrinterAddr = stringPreferencesKey("printer_address")
    private val keyPrinterName = stringPreferencesKey("printer_name")
    private val keyDeviceSessionId = stringPreferencesKey("device_session_id")
    private val keyLowStockNotifsEnabled = booleanPreferencesKey("low_stock_notifs_enabled")
    private val keyNotifsPermissionPrompted = booleanPreferencesKey("notifs_permission_prompted")
    private val keyLowStockThresholdOverride = androidx.datastore.preferences.core.longPreferencesKey("low_stock_threshold_override")
    private val keyDailyRevenueGoalMinor = androidx.datastore.preferences.core.longPreferencesKey("daily_revenue_goal_minor")
    private val keyMonthlyRevenueGoalMinor = androidx.datastore.preferences.core.longPreferencesKey("monthly_revenue_goal_minor")
    private val keyAiAnalystServiceUrl = stringPreferencesKey("ai_analyst_service_url")
    private val keyDeviceLocalizationPacks = stringPreferencesKey("device_localization_packs_v1")
    private val keyAnalyticsConsentEnabled = booleanPreferencesKey("analytics_consent_enabled")
    private val keyDiagnosticsSharingEnabled = booleanPreferencesKey("diagnostics_sharing_enabled")
    private val keyHideFinancialAmounts = booleanPreferencesKey("hide_financial_amounts")
    private val keyPosCatalogListView = booleanPreferencesKey("pos_catalog_list_view")
    private val keyRecentMenuRoutes = stringPreferencesKey("recent_menu_routes_v1")
    private val keyShowFinancialPulse = booleanPreferencesKey("dash_show_financial_pulse")
    private val keyShowSyncBackupHealth = booleanPreferencesKey("dash_show_sync_backup_health")
    private val keyShowAlertsTasks = booleanPreferencesKey("dash_show_alerts_tasks")
    private val keyShowBiHighlights = booleanPreferencesKey("dash_show_bi_highlights")
    private val keyShowQuickActions = booleanPreferencesKey("dash_show_quick_actions")
    private val keySmsBackendBaseUrl = stringPreferencesKey("sms_backend_base_url")
    private val keySmsFeatureEnabled = booleanPreferencesKey("sms_feature_enabled")

    val aiAnalystServiceUrlFlow: Flow<String> = context.posSettingsDataStore.data.map { prefs ->
        prefs[keyAiAnalystServiceUrl] ?: ""
    }

    suspend fun setAiAnalystServiceUrl(url: String) {
        context.posSettingsDataStore.edit { prefs -> prefs[keyAiAnalystServiceUrl] = url.trim().trimEnd('/') }
    }

    suspend fun setPreferredLanguage(localeTag: String) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyPreferredLanguage] = normalizeLocaleKey(localeTag)
        }
    }

    suspend fun loadDeviceLocalizationPack(localeTag: String): Map<String, String> {
        val localeKey = normalizeLocaleKey(localeTag)
        val stored = context.posSettingsDataStore.data.first()[keyDeviceLocalizationPacks] ?: return emptyMap()
        return runCatching {
            val pack = JSONObject(stored).optJSONObject(localeKey) ?: return@runCatching emptyMap()
            buildMap {
                val keys = pack.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, pack.optString(key))
                }
            }
        }.getOrDefault(emptyMap())
    }

    suspend fun saveDeviceLocalizationPack(localeTag: String, entries: Map<String, String>) {
        val localeKey = normalizeLocaleKey(localeTag)
        context.posSettingsDataStore.edit { prefs ->
            val packs = runCatching { JSONObject(prefs[keyDeviceLocalizationPacks] ?: "{}") }
                .getOrElse { JSONObject() }
            val pack = JSONObject()
            entries.forEach { (key, value) -> pack.put(key, value) }
            packs.put(localeKey, pack)
            prefs[keyDeviceLocalizationPacks] = packs.toString()
        }
    }

    private fun normalizeLocaleKey(localeTag: String): String =
        java.util.Locale.forLanguageTag(localeTag.trim().replace('_', '-'))
            .toLanguageTag().lowercase(java.util.Locale.ROOT)

    val preferencesFlow: Flow<PosLocalPreferences> = context.posSettingsDataStore.data.map { prefs ->
        val hasOverride = prefs[keyHasThemeOverride] ?: false
        PosLocalPreferences(
            preferredLanguage = prefs[keyPreferredLanguage] ?: "",
            darkTheme = if (hasOverride) (prefs[keyDarkTheme] ?: false) else null,
            preferredPrinterAddress = prefs[keyPrinterAddr] ?: "",
            preferredPrinterName = prefs[keyPrinterName] ?: "",
            deviceSessionId = prefs[keyDeviceSessionId] ?: "",
            lowStockNotificationsEnabled = prefs[keyLowStockNotifsEnabled] ?: true,
            notificationsPermissionPrompted = prefs[keyNotifsPermissionPrompted] ?: false,
            lowStockThresholdOverride = prefs[keyLowStockThresholdOverride] ?: 0L,
            dailyRevenueGoalMinor = prefs[keyDailyRevenueGoalMinor] ?: 0L,
            monthlyRevenueGoalMinor = prefs[keyMonthlyRevenueGoalMinor] ?: 0L,
            analyticsConsentEnabled = prefs[keyAnalyticsConsentEnabled] ?: false,
            diagnosticsSharingEnabled = prefs[keyDiagnosticsSharingEnabled] ?: false,
            hideFinancialAmounts = prefs[keyHideFinancialAmounts] ?: false,
            posCatalogListView = prefs[keyPosCatalogListView] ?: false,
            recentMenuRoutes = space.altavox.domain.finance.RecentRoutesHelper.parse(
                prefs[keyRecentMenuRoutes] ?: ""
            ),
            showFinancialPulse = prefs[keyShowFinancialPulse] ?: true,
            showSyncAndBackupHealth = prefs[keyShowSyncBackupHealth] ?: true,
            showAlertsAndTasks = prefs[keyShowAlertsTasks] ?: true,
            showBiHighlights = prefs[keyShowBiHighlights] ?: true,
            showQuickActions = prefs[keyShowQuickActions] ?: true,
            smsBackendBaseUrl = prefs[keySmsBackendBaseUrl] ?: "",
            smsFeatureEnabled = prefs[keySmsFeatureEnabled] ?: false
        )
    }

    suspend fun setSmsGatewayPreferences(backendBaseUrl: String, featureEnabled: Boolean) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keySmsBackendBaseUrl] = backendBaseUrl.trim().trimEnd('/')
            prefs[keySmsFeatureEnabled] = featureEnabled
        }
    }

    suspend fun setDashboardWidgets(
        showFinancialPulse: Boolean,
        showSyncAndBackupHealth: Boolean,
        showAlertsAndTasks: Boolean,
        showBiHighlights: Boolean,
        showQuickActions: Boolean
    ) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyShowFinancialPulse] = showFinancialPulse
            prefs[keyShowSyncBackupHealth] = showSyncAndBackupHealth
            prefs[keyShowAlertsTasks] = showAlertsAndTasks
            prefs[keyShowBiHighlights] = showBiHighlights
            prefs[keyShowQuickActions] = showQuickActions
        }
    }

    suspend fun setHideFinancialAmounts(hidden: Boolean) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyHideFinancialAmounts] = hidden
        }
    }

    suspend fun setPosCatalogListView(isListView: Boolean) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyPosCatalogListView] = isListView
        }
    }

    suspend fun recordRecentMenuRoute(route: String) {
        context.posSettingsDataStore.edit { prefs ->
            val current = space.altavox.domain.finance.RecentRoutesHelper.parse(
                prefs[keyRecentMenuRoutes] ?: ""
            )
            val updated = space.altavox.domain.finance.RecentRoutesHelper.record(current, route)
            prefs[keyRecentMenuRoutes] =
                space.altavox.domain.finance.RecentRoutesHelper.serialize(updated)
        }
    }

    suspend fun clearRecentMenuRoutes() {
        context.posSettingsDataStore.edit { prefs ->
            prefs.remove(keyRecentMenuRoutes)
        }
    }

    suspend fun setAnalyticsConsent(enabled: Boolean) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyAnalyticsConsentEnabled] = enabled
        }
    }

    suspend fun setDiagnosticsSharing(enabled: Boolean) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyDiagnosticsSharingEnabled] = enabled
        }
    }

    suspend fun wasNotificationsPermissionPrompted(): Boolean {
        return context.posSettingsDataStore.data.first()[keyNotifsPermissionPrompted] ?: false
    }

    suspend fun markNotificationsPermissionPrompted() {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyNotifsPermissionPrompted] = true
        }
    }

    suspend fun setRevenueGoals(dailyMinor: Long, monthlyMinor: Long) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyDailyRevenueGoalMinor] = dailyMinor.coerceAtLeast(0L)
            prefs[keyMonthlyRevenueGoalMinor] = monthlyMinor.coerceAtLeast(0L)
        }
    }

    suspend fun setLowStockAlerts(enabled: Boolean, thresholdOverride: Long) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyLowStockNotifsEnabled] = enabled
            prefs[keyLowStockThresholdOverride] = thresholdOverride.coerceAtLeast(0L)
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyHasThemeOverride] = true
            prefs[keyDarkTheme] = enabled
        }
    }

    suspend fun useSystemTheme() {
        context.posSettingsDataStore.edit { prefs ->
            prefs.remove(keyHasThemeOverride)
            prefs.remove(keyDarkTheme)
        }
    }

    suspend fun setPreferredPrinter(address: String, name: String) {
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyPrinterAddr] = address
            prefs[keyPrinterName] = name
        }
    }

    suspend fun ensureDeviceSessionId(): String {
        var resolved = ""
        context.posSettingsDataStore.edit { prefs ->
            val current = prefs[keyDeviceSessionId]
            if (current.isNullOrBlank()) {
                val created = "POS-DEV-${UUID.randomUUID().toString().take(8).uppercase()}"
                prefs[keyDeviceSessionId] = created
                resolved = created
            } else {
                resolved = current
            }
        }
        return resolved
    }

    suspend fun rotateDeviceSessionId(): String {
        val next = "POS-DEV-${UUID.randomUUID().toString().take(8).uppercase()}"
        context.posSettingsDataStore.edit { prefs ->
            prefs[keyDeviceSessionId] = next
        }
        return next
    }

    suspend fun clearAll() {
        context.posSettingsDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
