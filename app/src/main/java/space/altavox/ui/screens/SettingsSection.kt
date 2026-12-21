package space.altavox.ui.screens

/**
 * Real destinations currently exposed by SettingsScreen.
 * Search only routes to sections that exist; it never advertises an unimplemented settings page.
 */
internal enum class SettingsSection(
    val tabIndex: Int,
    val title: String,
    private val keywords: Set<String>
) {
    OVERVIEW(0, "Command Center", setOf("home", "overview", "dashboard", "muhtasari", "nyumbani", "kituo")),
    BUSINESS(1, "Business OS", setOf("business", "biashara", "profile", "wasifu", "tax", "tax rate", "tax group", "vat", "tin", "ushuru", "kodi", "currency", "multi currency", "fx", "sarafu", "receipt", "risiti", "logo", "nembo", "brand", "fiscal", "timezone", "date", "date format", "decimal", "precision", "separator", "locale", "address", "anwani", "phone", "simu", "industry", "restaurant", "pharmacy", "module", "inclusive", "profit", "margin", "discount", "prefix", "prefixes", "numbering", "reminder", "reminders", "whatsapp", "sms", "auto backup", "pos", "pin", "override", "negative stock", "parked", "round off", "conflict", "mobile money ref")),
    BRANCHES(2, "Branches & Warehouses", setOf("branch", "branches", "matawi", "tawi", "warehouse", "warehouses", "ghala", "maghala", "location", "store", "duka")),
    PEOPLE(3, "People & Access", setOf("staff", "employee", "employees", "wafanyakazi", "mfanyakazi", "team", "timu", "user", "users", "mtumiaji", "role", "roles", "preset", "presets", "rbac", "admin", "cashier", "accountant", "viewer", "permission", "permissions", "ruhusa", "access", "ufikiaji")),
    AUDIT(4, "Audit Trail", setOf("audit", "logs", "activity", "history", "ukaguzi", "rekodi", "matukio", "mabadiliko")),
    SECURITY_DEVICES(5, "Security & Devices", setOf("security", "usalama", "printer", "print", "kichapishi", "printa", "device", "devices", "vifaa", "backup", "json", "excel", "xlsx", "csv", "import", "export", "nakala", "restore", "rejesha", "keystore", "session", "diagnostics", "scanner", "skana", "bluetooth", "nfc", "biometric", "account", "delete", "deletion", "password", "cash drawer", "sync", "synchronization", "offline queue")),
    INVOICE_TEMPLATES(6, "Invoice Templates", setOf("invoice", "invoices", "ankara", "template", "templates", "muundo", "receipt design", "receipt template", "paper width", "thermal", "a4", "risiti", "printer layout", "qr", "footer")),
    INTEGRATIONS(7, "Integrations", setOf("integration", "integrations", "miunganisho", "muunganisho", "provider", "mtoa huduma", "payment", "payments", "malipo", "payment gateway", "fimipay", "hosted checkout", "payment link", "refund", "settlement", "reconciliation", "payout", "mpesa", "airtel money", "mixx", "yas", "halopesa", "azampesa", "vault", "credential reference", "connection status", "api", "sms", "upesi", "upesisms", "sms gateway", "otp", "sender id", "ujumbe", "bulk sms")),
    GENERAL(8, "General Preferences", setOf("general", "preferences", "language", "lugha", "theme", "appearance", "muonekano", "light", "dark", "system", "font", "date", "currency")),
    RECYCLE_BIN(9, "Recycle Bin", setOf("recycle bin", "recycle", "trash", "archived products", "restore product", "rejesha bidhaa")),
    FINANCIAL_YEAR_CLOSE(10, "Financial Year Close", setOf("financial year", "year end", "closing", "close books", "funga mwaka", "mwaka wa fedha")),
    DATA_VERIFICATION(11, "Data Verification", setOf("data verification", "verify data", "integrity", "reconciliation", "uhakiki wa data", "uhakiki", "makosa ya data")),
    TALLY_XML_EXPORT(12, "Tally XML Export", setOf("tally", "xml export", "tally export", "journal export")),
    DESIGN_IDENTITY(13, "Design & Identity", setOf("design", "identity", "branding", "brand", "template", "templates", "certificate", "certificates", "cheti", "vyeti", "business card", "business cards", "kadi ya biashara", "qr", "creative studio", "invoice design", "document design"));

    companion object {
        fun search(query: String): List<SettingsSection> {
            val normalized = query.trim().lowercase()
            if (normalized.isBlank()) return entries.toList()
            val queryTokens = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }
            return entries.filter { section ->
                val searchableFields = (listOf(section.title) + section.keywords)
                    .map { it.lowercase().trim() }
                    .toSet()
                if (searchableFields.any { field ->
                        field == normalized || (queryTokens.size > 1 && field.contains(normalized))
                    }
                ) return@filter true
                queryTokens.isNotEmpty() && queryTokens.all { token ->
                    searchableFields.any { field ->
                        field == token || field.split(Regex("\\s+")).any { word ->
                            word.startsWith(token) || (word.length >= 3 && token.startsWith(word))
                        }
                    }
                }
            }
        }
    }
}

internal fun searchSettingsSections(query: String): List<SettingsSection> =
    SettingsSection.search(query)
