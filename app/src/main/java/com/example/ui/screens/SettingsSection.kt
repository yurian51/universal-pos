package com.example.ui.screens

/**
 * Real destinations currently exposed by SettingsScreen.
 * Search only routes to sections that exist; it never advertises an unimplemented settings page.
 */
internal enum class SettingsSection(
    val tabIndex: Int,
    val title: String,
    private val keywords: Set<String>
) {
    OVERVIEW(0, "Command Center", setOf("home", "overview", "dashboard", "muhtasari", "nyumbani")),
    BUSINESS(1, "Business OS", setOf("business", "biashara", "tax", "vat", "tin", "ushuru", "currency", "sarafu", "receipt", "risiti", "logo", "fiscal", "timezone", "date", "date format", "decimal", "precision", "separator", "locale")),
    BRANCHES(2, "Branches & Warehouses", setOf("branch", "branches", "matawi", "warehouse", "warehouses", "ghala", "location", "store")),
    PEOPLE(3, "People & Access", setOf("staff", "employee", "employees", "wafanyakazi", "team", "role", "roles", "permission", "permissions", "ruhusa")),
    AUDIT(4, "Audit Trail", setOf("audit", "logs", "activity", "history", "ukaguzi", "rekodi")),
    SECURITY_DEVICES(5, "Security & Devices", setOf("security", "usalama", "printer", "print", "kichapishi", "device", "devices", "vifaa", "backup", "restore", "keystore", "session", "diagnostics", "scanner")),
    INVOICE_TEMPLATES(6, "Invoice Templates", setOf("invoice", "template", "templates", "receipt design", "paper width", "thermal", "a4", "risiti")),
    INTEGRATIONS(7, "Integrations", setOf("integration", "provider", "payment gateway", "mpesa", "airtel money", "mixx", "halopesa", "azampesa", "vault", "credential reference", "connection status"));

    companion object {
        fun search(query: String): List<SettingsSection> {
            val normalized = query.trim().lowercase()
            if (normalized.isBlank()) return entries.toList()
            val queryTokens = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }
            return entries.filter { section ->
                val searchableFields = listOf(section.title.lowercase()) + section.keywords.map { it.lowercase() }
                searchableFields.any { field -> field.contains(normalized) } ||
                    (queryTokens.isNotEmpty() && queryTokens.all { token ->
                        searchableFields.any { field ->
                            field.contains(token) ||
                                field.split(Regex("\\s+")).any { word ->
                                    word.length >= 3 && token.startsWith(word)
                                }
                        }
                    })
            }
        }
    }
}

internal fun searchSettingsSections(query: String): List<SettingsSection> =
    SettingsSection.search(query)
