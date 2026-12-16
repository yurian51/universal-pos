package space.altavox.data.automation

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import space.altavox.domain.automation.N8nConnectionConfig
import space.altavox.domain.automation.N8nDeploymentMode
import space.altavox.domain.automation.N8nWebhookEnvironment
import space.altavox.domain.finance.PaymentProviderConfig
import space.altavox.domain.finance.PaymentProviderType
import java.io.File
import java.io.FileOutputStream

/**
 * Snapshot of non-secret per-tenant automation configuration stored on disk.
 * API keys and webhook secrets live exclusively inside encrypted
 * `n8n_vault_<orgId>.enc` files managed via AndroidKeystoreVault.
 */
internal data class PersistedTenantAutomationConfig(
    val connectionConfig: N8nConnectionConfig? = null,
    val paymentConfigs: Map<PaymentProviderType, PaymentProviderConfig> = emptyMap(),
    val countryCode: String? = null
)

/**
 * Atomic file-backed store (`n8n_config_<orgId>.json`) so non-secret n8n,
 * payment provider, and country onboarding settings survive process restarts
 * while keeping synchronous repository readers free of Room main-thread I/O.
 */
internal class AutomationConfigStore(private val context: Context) {
    private val ioLock = Any()

    internal fun configFile(orgId: String): File =
        File(context.filesDir, "$FILE_PREFIX${sanitizeOrgId(orgId)}$FILE_SUFFIX")

    fun load(orgId: String): PersistedTenantAutomationConfig? {
        if (orgId.isBlank()) return null
        return synchronized(ioLock) {
            runCatching {
                val file = configFile(orgId)
                if (!file.isFile) return@runCatching null
                val root = JSONObject(file.readText(Charsets.UTF_8))
                if (root.optInt("schemaVersion", 0) != SCHEMA_VERSION) return@runCatching null
                val connection = root.optJSONObject("connection")?.let { parseConnection(orgId, it) }
                val payments = linkedMapOf<PaymentProviderType, PaymentProviderConfig>()
                val paymentsArr = root.optJSONArray("payments")
                if (paymentsArr != null) {
                    for (i in 0 until paymentsArr.length()) {
                        val obj = paymentsArr.optJSONObject(i) ?: continue
                        val parsed = parsePayment(orgId, obj) ?: continue
                        payments[parsed.provider] = parsed
                    }
                }
                val countryCode = root.optString("countryCode", "").trim().takeIf { it.isNotEmpty() }
                PersistedTenantAutomationConfig(
                    connectionConfig = connection,
                    paymentConfigs = payments,
                    countryCode = countryCode
                )
            }.getOrNull()
        }
    }

    fun save(
        orgId: String,
        connectionConfig: N8nConnectionConfig?,
        paymentConfigs: Map<PaymentProviderType, PaymentProviderConfig>,
        countryCode: String?
    ): Result<Unit> {
        if (orgId.isBlank()) {
            return Result.failure(IllegalArgumentException("Organization ID is required"))
        }
        return synchronized(ioLock) {
            runCatching {
                val root = JSONObject().apply {
                    put("schemaVersion", SCHEMA_VERSION)
                    if (connectionConfig != null) {
                        put("connection", serializeConnection(connectionConfig))
                    }
                    val arr = JSONArray()
                    paymentConfigs.values.sortedBy { it.provider.name }.forEach { cfg ->
                        arr.put(serializePayment(cfg))
                    }
                    put("payments", arr)
                    if (!countryCode.isNullOrBlank()) {
                        put("countryCode", countryCode.trim())
                    }
                }
                val payload = root.toString().toByteArray(Charsets.UTF_8)
                val target = configFile(orgId)
                target.parentFile?.mkdirs()
                val temp = File(target.parentFile, "${target.name}.tmp")
                try {
                    FileOutputStream(temp).use { out ->
                        out.write(payload)
                        out.fd.sync()
                    }
                    if (!temp.renameTo(target)) {
                        FileOutputStream(target).use { out ->
                            out.write(payload)
                            out.fd.sync()
                        }
                    }
                } finally {
                    if (temp.exists()) temp.delete()
                }
            }
        }
    }

    private fun serializeConnection(cfg: N8nConnectionConfig): JSONObject = JSONObject().apply {
        put("mode", cfg.mode.name)
        put("baseUrl", cfg.baseUrl)
        put("allowInsecureLocalHttp", cfg.allowInsecureLocalHttp)
        put("webhookEnvironment", cfg.webhookEnvironment.name)
        put("requestTimeoutMs", cfg.requestTimeoutMs)
        put("maxRetries", cfg.maxRetries)
        put("executionRetentionDays", cfg.executionRetentionDays)
        if (cfg.lastVerifiedEpochMs != null) {
            put("lastVerifiedEpochMs", cfg.lastVerifiedEpochMs)
        }
        put("lastConnectionMessage", cfg.lastConnectionMessage)
        put("isConnected", cfg.isConnected)
    }

    private fun parseConnection(orgId: String, obj: JSONObject): N8nConnectionConfig {
        val mode = N8nDeploymentMode.entries.firstOrNull { it.name == obj.optString("mode") }
            ?: N8nDeploymentMode.SELF_HOSTED
        val env = N8nWebhookEnvironment.entries.firstOrNull { it.name == obj.optString("webhookEnvironment") }
            ?: N8nWebhookEnvironment.PRODUCTION
        val lastVerified = if (obj.has("lastVerifiedEpochMs") && !obj.isNull("lastVerifiedEpochMs")) {
            obj.optLong("lastVerifiedEpochMs")
        } else {
            null
        }
        return N8nConnectionConfig(
            organizationId = orgId,
            mode = mode,
            baseUrl = obj.optString("baseUrl", ""),
            allowInsecureLocalHttp = obj.optBoolean("allowInsecureLocalHttp", false),
            webhookEnvironment = env,
            requestTimeoutMs = obj.optInt("requestTimeoutMs", 15_000).coerceIn(1_000, 120_000),
            maxRetries = obj.optInt("maxRetries", 5).coerceIn(1, 10),
            executionRetentionDays = obj.optInt("executionRetentionDays", 30).coerceIn(1, 365),
            lastVerifiedEpochMs = lastVerified,
            lastConnectionMessage = obj.optString("lastConnectionMessage", "Not configured"),
            isConnected = obj.optBoolean("isConnected", false)
        )
    }

    private fun serializePayment(cfg: PaymentProviderConfig): JSONObject = JSONObject().apply {
        put("provider", cfg.provider.name)
        put("environment", cfg.environment)
        put("endpointBaseUrl", cfg.endpointBaseUrl)
        put("merchantShortCode", cfg.merchantShortCode)
        put("hasEncryptedCredentials", cfg.hasEncryptedCredentials)
        put("isEnabled", cfg.isEnabled)
    }

    private fun parsePayment(orgId: String, obj: JSONObject): PaymentProviderConfig? {
        val provider = PaymentProviderType.entries.firstOrNull { it.name == obj.optString("provider") }
            ?: return null
        return PaymentProviderConfig(
            provider = provider,
            organizationId = orgId,
            environment = obj.optString("environment", "SANDBOX").ifBlank { "SANDBOX" },
            endpointBaseUrl = obj.optString("endpointBaseUrl", ""),
            merchantShortCode = obj.optString("merchantShortCode", ""),
            hasEncryptedCredentials = obj.optBoolean("hasEncryptedCredentials", false),
            isEnabled = obj.optBoolean("isEnabled", false)
        )
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        internal const val FILE_PREFIX = "n8n_config_"
        internal const val FILE_SUFFIX = ".json"

        internal fun sanitizeOrgId(orgId: String): String =
            orgId.replace(Regex("[^a-zA-Z0-9_-]"), "_")

        internal fun isConfigFileName(name: String): Boolean =
            name.startsWith(FILE_PREFIX) && (name.endsWith(FILE_SUFFIX) || name.endsWith("$FILE_SUFFIX.tmp"))
    }
}
