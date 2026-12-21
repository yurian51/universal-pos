package space.altavox.domain.enterprise.v4

import org.json.JSONArray
import org.json.JSONObject
import space.altavox.domain.model.PosPermission
import java.net.URI
import java.security.MessageDigest

// ── Command Center 2.0 Slash-Command Shortcuts ───────────────────────────
data class CommandShortcut(
    val slash: String,
    val titleEn: String,
    val titleSw: String,
    val descriptionEn: String,
    val descriptionSw: String,
    val targetRoute: String,
    val requiredPermission: PosPermission? = null,
    val v4P1TabIndex: Int? = null,
    val keyHint: String = "",
    val requiresConfirmation: Boolean = false,
    val isCustom: Boolean = false
)

object CommandPaletteEngine {
    val catalog: List<CommandShortcut> = listOf(
        CommandShortcut("/pos", "New Sale / Cashier", "Mauzo Mapya", "Open POS checkout terminal", "Fungua keshia wa POS", "POS", PosPermission.CREATE_SALES, keyHint = "Alt+2"),
        CommandShortcut("/items", "Inventory & Products", "Bidhaa & Stoo", "Manage items and stock", "Simamia bidhaa na stoo", "INVENTORY", PosPermission.MANAGE_INVENTORY, keyHint = "Alt+3"),
        CommandShortcut("/crm", "Customers & Debts", "Wateja & Madeni", "View customer credit & suppliers", "Ona wateja na madeni", "CRM_SUPPLY", PosPermission.VIEW_CUSTOMER_DEBTS, keyHint = "Alt+4"),
        CommandShortcut("/reports", "Reports & Profit", "Ripoti & Faida", "Generate profit, tax & ledger reports", "Tengeneza ripoti za faida na kodi", "REPORTS", PosPermission.VIEW_INTELLIGENCE, keyHint = "Alt+5"),
        CommandShortcut("/rules", "Business Rules Engine", "Sheria za Biashara", "Dry-run and edit JSON rules", "Jaribu na hariri sheria", "ENTERPRISE_CONTROL_V4", PosPermission.MANAGE_SETTINGS),
        CommandShortcut("/close", "Period Close & Recon", "Funga Kipindi & Recon", "Financial period locks & variances", "Funga kipindi cha fedha", "ENTERPRISE_CONTROL_V4", PosPermission.ACCESS_FINANCIALS, requiresConfirmation = true),
        CommandShortcut("/bulk", "Bulk Operations Studio", "Marekebisho kwa Wingi", "Price, tax, category, PO, expense diffs", "Bei, kodi, makundi, PO & matumizi", "ENTERPRISE_V4_STUDIO", PosPermission.MANAGE_INVENTORY, 0),
        CommandShortcut("/import", "Data Import & Migration", "Uingizaji wa Data (ETL)", "CSV/JSON/XML dry-run, profiling & recon", "Kagua na uingize CSV/JSON/XML", "ENTERPRISE_V4_STUDIO", PosPermission.MANAGE_INVENTORY, 1),
        CommandShortcut("/copilot", "BI Copilot (Gemini AI)", "BI Copilot (Gemini AI)", "Ask grounded business questions", "Uliza maswali ya biashara", "ENTERPRISE_V4_STUDIO", PosPermission.VIEW_INTELLIGENCE, 2),
        CommandShortcut("/plugins", "Marketplace & Plugin SDK", "Soko la Programu-Jalizi", "Manifest-validated safe extensions", "Viongezi salama (bila DCL)", "ENTERPRISE_V4_STUDIO", PosPermission.MANAGE_MARKETPLACE, 3),
        CommandShortcut("/compliance", "Compliance Center (TRA/PDPA)", "Kituo cha Utiifu (TRA/PDPA)", "Fiscal, PDPC privacy & audit controls", "TRA, PDPC faragha & ukaguzi", "ENTERPRISE_V4_STUDIO", PosPermission.ACCESS_FINANCIALS, 4),
        CommandShortcut("/intel2", "Universal POS 2.0 Brain", "Akili ya Universal POS 2.0", "Scoped AI briefing, leakage, churn & 3-way match", "AI yenye ruhusa, uvujaji & wateja 360", "ENTERPRISE_V4_STUDIO", PosPermission.VIEW_INTELLIGENCE, 7),
        CommandShortcut("/shield2", "Universal Shield 2.0", "Ulinzi 2.0", "Risk scoring & anomaly monitor", "Hatari na ukaguzi wa miamala", "ENTERPRISE_V4_STUDIO", PosPermission.VIEW_INTELLIGENCE, 7),
        CommandShortcut("/flow2", "Universal Flow Automation", "Otomatiki 2.0", "Idempotent workflows & DLQ replay", "Mtiririko wa otomatiki & DLQ", "ENTERPRISE_V4_STUDIO", PosPermission.MANAGE_SETTINGS, 7),
        CommandShortcut("/devapi", "Developer API & Keys", "API & Wasanidi", "Hashed scoped keys & rate limits", "Funguo za SHA-256 & rate limits", "ENTERPRISE_V4_STUDIO", PosPermission.MANAGE_MARKETPLACE, 7),
        CommandShortcut("/whatsapp", "WhatsApp Business Hub", "Kituo cha WhatsApp Business", "Cloud API, templates, campaigns & billing", "Cloud API, violezo, kampeni & pochi", "ENTERPRISE_V4_STUDIO", PosPermission.USE_COMMAND_CENTER, 7),
        CommandShortcut("/loyalty", "Loyalty & Rewards 2.0", "Loyalty & Zawadi", "Points, tiers & coupons", "Pointi, madaraja & kuponi", "ENTERPRISE_OPS", PosPermission.CREATE_SALES),
        CommandShortcut("/sms", "UPESI SMS Center", "Kituo cha SMS", "Receipts & overdue reminders", "Risiti & vikumbusho", "SMS_CENTER", PosPermission.USE_COMMAND_CENTER),
        CommandShortcut("/chat", "Team Command Chat", "Mazungumzo ya Timu", "Branch staff collaboration", "Ushirikiano wa matawi", "COMMAND_CENTER", PosPermission.USE_COMMAND_CENTER, keyHint = "Ctrl+/")
    )

    fun filter(
        query: String,
        grantedPermissions: Set<PosPermission>,
        isOwnerOrAdmin: Boolean,
        customCommands: List<CommandShortcut> = emptyList(),
        favoriteSlashes: Set<String> = emptySet()
    ): List<CommandShortcut> {
        val q = query.trim().lowercase()
        val combined = (catalog + customCommands).distinctBy { it.slash.lowercase() }
        return combined.filter { cmd ->
            val allowed = isOwnerOrAdmin || cmd.requiredPermission == null || cmd.requiredPermission in grantedPermissions
            allowed && (q.isEmpty() || q == "/" ||
                cmd.slash.contains(q) ||
                cmd.titleEn.lowercase().contains(q) ||
                cmd.titleSw.lowercase().contains(q) ||
                cmd.descriptionEn.lowercase().contains(q) ||
                cmd.descriptionSw.lowercase().contains(q))
        }.sortedByDescending { if (it.slash in favoriteSlashes) 1 else 0 }
    }
}

// ── Declarative Marketplace / Plugin SDK (ZERO Dynamic Code Loading) ─────
data class PluginManifestSpec(
    val pluginId: String,
    val name: String,
    val version: String,
    val author: String,
    val category: String,
    val scopes: List<String>,
    val hooks: List<String>,
    val webhookUrl: String,
    val minPosVersion: Int = 1,
    val manifestSha256: String = ""
)

object PluginSdkEngine {
    val ALLOWED_CATEGORIES = setOf(
        "PAYMENT", "ACCOUNTING", "FISCAL", "MESSAGING", "ECOMMERCE", "DELIVERY",
        "CRM", "ANALYTICS", "AI", "HARDWARE", "BANKING", "INVENTORY", "INDUSTRY",
        "BACKUP", "UTILITY"
    )
    val ALLOWED_SCOPES = setOf(
        "READ_PRODUCTS", "READ_SALES", "READ_CUSTOMERS", "READ_INVENTORY",
        "WEBHOOK_RECEIPT", "WEBHOOK_LOW_STOCK", "WEBHOOK_DEBT_REMINDER", "EXPORT_ACCOUNTING"
    )
    val ALLOWED_HOOKS = setOf("ON_SALE_COMPLETED", "ON_STOCK_LOW", "ON_PERIOD_CLOSED", "ON_DEBT_OVERDUE", "ON_DAILY_BRIEF")

    fun validateManifestJson(rawJson: String, currentAppVersionCode: Int = 100): Result<PluginManifestSpec> {
        if (rawJson.isBlank()) return Result.failure(IllegalArgumentException("Plugin manifest JSON is empty."))
        if (rawJson.contains(".dex", true) || rawJson.contains(".jar", true) || rawJson.contains(".so", true) || rawJson.contains("DexClassLoader", true)) {
            return Result.failure(IllegalArgumentException("Dynamic Code Loading artifacts (.dex/.jar/.so) are strictly prohibited."))
        }
        val obj = runCatching { JSONObject(rawJson) }
            .getOrElse { return Result.failure(IllegalArgumentException("Invalid JSON syntax: ${it.message}")) }
        val pluginId = obj.optString("pluginId").trim()
        val name = obj.optString("name").trim()
        val version = obj.optString("version").trim()
        val author = obj.optString("author").trim().ifBlank { "External Partner" }
        val rawCategory = obj.optString("category").trim().uppercase().ifBlank { "UTILITY" }
        val category = if (rawCategory in ALLOWED_CATEGORIES) rawCategory else "UTILITY"
        val webhook = obj.optString("webhookUrl").trim()
        val minPosVersion = obj.optInt("minPosVersion", 1).coerceAtLeast(1)

        if (!Regex("^[a-z0-9][a-z0-9._-]{2,63}$").matches(pluginId)) {
            return Result.failure(IllegalArgumentException("pluginId must be 3-64 lowercase chars (a-z, 0-9, ., _, -)."))
        }
        if (name.length < 3) return Result.failure(IllegalArgumentException("Plugin name is required."))
        if (!Regex("^\\d+\\.\\d+\\.\\d+$").matches(version)) {
            return Result.failure(IllegalArgumentException("Version must follow semver (e.g. 1.0.0)."))
        }
        if (minPosVersion > currentAppVersionCode) {
            return Result.failure(IllegalArgumentException("Plugin requires app version code >= $minPosVersion (current: $currentAppVersionCode)."))
        }
        val scopes = parseStringArray(obj.optJSONArray("scopes"))
        val badScopes = scopes.filter { it !in ALLOWED_SCOPES }
        if (badScopes.isNotEmpty()) {
            return Result.failure(IllegalArgumentException("Disallowed scope(s): ${badScopes.joinToString()}"))
        }
        val hooks = parseStringArray(obj.optJSONArray("hooks"))
        val badHooks = hooks.filter { it !in ALLOWED_HOOKS }
        if (badHooks.isNotEmpty()) {
            return Result.failure(IllegalArgumentException("Disallowed hook(s): ${badHooks.joinToString()}"))
        }
        if (webhook.isNotBlank()) {
            val uri = runCatching { URI(webhook) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Malformed webhook URL."))
            val host = uri.host.orEmpty().lowercase()
            if (!uri.scheme.equals("https", ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("Webhook URL must use HTTPS (TLS required)."))
            }
            if (isBlockedSsrfHost(host)) {
                return Result.failure(IllegalArgumentException("Private/localhost webhook endpoints are blocked (SSRF protection)."))
            }
        }
        val sha = MessageDigest.getInstance("SHA-256").digest(rawJson.trim().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return Result.success(
            PluginManifestSpec(pluginId, name, version, author, category, scopes, hooks, webhook, minPosVersion, sha)
        )
    }

    private fun isBlockedSsrfHost(host: String): Boolean {
        if (host.isBlank() || host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "0.0.0.0") return true
        if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.") || host.endsWith(".local")) return true
        val match172 = Regex("^172\\.(\\d+)\\.").find(host)
        if (match172 != null) {
            val second = match172.groupValues[1].toIntOrNull() ?: return true
            if (second in 16..31) return true
        }
        return false
    }

    private fun parseStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim().uppercase()
                if (item.isNotBlank()) add(item)
            }
        }.distinct()
    }
}

// ── Regulatory Compliance Center Engine (Tanzania TRA + PDPA No. 11/2022) ─
data class ComplianceControlTemplate(
    val framework: String,
    val controlCode: String,
    val titleEn: String,
    val titleSw: String
)

object ComplianceCenterEngine {
    val ALLOWED_PDPC_REQUEST_TYPES = setOf(
        "ACCESS", "CORRECTION", "DELETION_REQUEST", "CONSENT_UPDATE", "BREACH_REGISTER", "CROSS_BORDER_TRANSFER"
    )

    val defaultControls: List<ComplianceControlTemplate> = listOf(
        ComplianceControlTemplate("TRA_FISCAL", "TRA-01", "TIN / VRN Registration Verified", "Usajili wa TIN / VRN Umethibitishwa"),
        ComplianceControlTemplate("TRA_FISCAL", "TRA-02", "VFD / EFD Certified Integration Readiness", "Utayari wa Risiti ya VFD/EFD Iliyoidhinishwa"),
        ComplianceControlTemplate("TRA_FISCAL", "TRA-03", "Sequential Receipt Numbering Integrity", "Mfuatano Sahihi wa Namba za Risiti"),
        ComplianceControlTemplate("PDPA_PRIVACY", "PDPA-01", "Data Retention & Legal Hold Policy", "Sera ya Kuhifadhi Data & Muda wa Kisheria"),
        ComplianceControlTemplate("PDPA_PRIVACY", "PDPA-02", "SMS / WhatsApp Consent Tracking", "Idhini ya Kutuma SMS / WhatsApp"),
        ComplianceControlTemplate("PDPA_PRIVACY", "PDPA-03", "PDPC Controller / Processor Registration", "Usajili wa PDPC (Data Controller/Processor)"),
        ComplianceControlTemplate("PDPA_PRIVACY", "PDPA-04", "Cross-Border Data Transfer Permit & Safeguards", "Kibali cha Kuhamisha Data Nje ya Nchi"),
        ComplianceControlTemplate("PDPA_PRIVACY", "PDPA-05", "DPO Appointment & Breach Register", "Uteuzi wa DPO & Rejista ya Breach"),
        ComplianceControlTemplate("FINANCIAL_AUDIT", "FIN-01", "Monthly Financial Period Lock Policy", "Sera ya Kufunga Vipindi vya Fedha Kila Mwezi"),
        ComplianceControlTemplate("FINANCIAL_AUDIT", "FIN-02", "Four-Eyes Approval Enforcement", "Udhibiti wa Idhini ya Watu Wawili (Four-Eyes)"),
        ComplianceControlTemplate("PHARMACY_REG", "PHM-01", "Controlled Substance & Expiry FEFO Log", "Kumbukumbu ya Dawa & Tarehe za Kuisha Muda")
    )

    fun evaluateReadinessScorePct(statuses: List<String>): Int {
        if (statuses.isEmpty()) return 0
        val points = statuses.sumOf {
            when (it.uppercase()) {
                "COMPLIANT" -> 100
                "PARTIAL" -> 50
                else -> 0
            }
        }
        return points / statuses.size
    }

    fun validatePdpcRequest(requestType: String, subjectName: String, summary: String): Result<Unit> {
        val cleanType = requestType.trim().uppercase()
        if (cleanType !in ALLOWED_PDPC_REQUEST_TYPES) {
            return Result.failure(IllegalArgumentException("Unsupported PDPC request type: $cleanType"))
        }
        if (subjectName.trim().length < 2) {
            return Result.failure(IllegalArgumentException("Subject or incident title is required."))
        }
        if (summary.trim().length < 5) {
            return Result.failure(IllegalArgumentException("Provide a clear factual summary (min 5 chars)."))
        }
        return Result.success(Unit)
    }
}
