package space.altavox.domain.engines

import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import space.altavox.domain.model.VoiceActionType
import space.altavox.domain.model.VoiceIntentResult
import space.altavox.domain.model.VoiceParsedLine

/**
 * Engine 05: Smart Voice Commerce (Swahili + English).
 * Deterministic bilingual command parser handling commands such as:
 * - "Ongeza soda tano, maji matatu na sukari kilo mbili"
 * - "Add 3 Coca Cola and 2 bread"
 * - "Mteja Amina Hassan" / "Customer John"
 * - "Fungua ripoti" / "Open inventory"
 * - "Mauzo ya leo" / "Show profit today"
 * Always returns requiresUserConfirmation = true for transactional actions.
 */
object VoiceCommerceParser {

    private val numberWords = mapOf(
        // English
        "one" to 1L, "a" to 1L, "an" to 1L,
        "two" to 2L, "three" to 3L, "four" to 4L, "five" to 5L,
        "six" to 6L, "seven" to 7L, "eight" to 8L, "nine" to 9L, "ten" to 10L,
        "eleven" to 11L, "twelve" to 12L, "fifteen" to 15L, "twenty" to 20L,
        // Swahili base + common noun-class concords (tano/matano/watano, tatu/matatu, mbili/wawili)
        "moja" to 1L, "mmoja" to 1L, "kimoja" to 1L, "limoja" to 1L,
        "mbili" to 2L, "wawili" to 2L, "miwili" to 2L, "mawili" to 2L, "viwili" to 2L,
        "tatu" to 3L, "watatu" to 3L, "matatu" to 3L, "mitatu" to 3L, "vitatu" to 3L,
        "nne" to 4L, "wanne" to 4L, "manne" to 4L, "minne" to 4L, "vinne" to 4L,
        "tano" to 5L, "watano" to 5L, "matano" to 5L, "mitano" to 5L, "vitano" to 5L,
        "sita" to 6L, "wasita" to 6L, "masita" to 6L,
        "saba" to 7L, "wasaba" to 7L, "masaba" to 7L,
        "nane" to 8L, "wanane" to 8L, "manane" to 8L,
        "tisa" to 9L, "watisa" to 9L, "matisa" to 9L,
        "kumi" to 10L, "ishirini" to 20L, "thelathini" to 30L, "hamsini" to 50L
    )

    private val unitWords = setOf(
        "kilo", "kg", "kgs", "gram", "g", "lita", "litre", "litres", "liter",
        "chupa", "bottle", "bottles", "pakiti", "packet", "pack", "katoni", "carton",
        "box", "pcs", "piece", "pieces", "pc", "mita", "meter", "dozen", "dazeni"
    )

    private val swahiliMarkers = setOf(
        "ongeza", "weka", "uza", "toa", "ondoa", "mteja", "fungua", "ripoti", "stoo",
        "mauzo", "faida", "kilo", "chupa", "mbili", "tatu", "nne", "tano", "moja", "na", "kuna", "ngapi"
    )

    fun parse(
        rawTranscript: String,
        products: List<Product>,
        customers: List<Customer>
    ): VoiceIntentResult {
        val cleaned = rawTranscript.trim()
        if (cleaned.isEmpty()) {
            return VoiceIntentResult(
                rawText = rawTranscript,
                detectedLanguage = "en",
                actionType = VoiceActionType.UNKNOWN,
                humanReadableSummary = "No voice or command input detected."
            )
        }

        val lower = cleaned.lowercase()
        val tokens = lower.split(Regex("[\\s,]+")).filter { it.isNotBlank() }
        val swCount = tokens.count { swahiliMarkers.contains(it) }
        val detectedLang = when {
            swCount >= 2 -> "sw"
            swCount == 1 -> "mixed"
            else -> "en"
        }

        // 1. Navigation commands
        if (lower.startsWith("open ") || lower.startsWith("go to ") || lower.startsWith("fungua ") || lower.startsWith("nenda ")) {
            val route = when {
                lower.contains("report") || lower.contains("ripoti") -> "REPORTS"
                lower.contains("inventory") || lower.contains("stock") || lower.contains("stoo") || lower.contains("bidhaa") -> "INVENTORY"
                lower.contains("finance") || lower.contains("fedha") || lower.contains("ledger") -> "FINANCE"
                lower.contains("intel") || lower.contains("analytics") || lower.contains("bi") -> "INTELLIGENCE"
                lower.contains("twin") || lower.contains("simul") -> "DIGITAL_TWIN"
                lower.contains("risk") || lower.contains("alert") || lower.contains("profit protection") -> "PROFIT_PROTECTION"
                lower.contains("chat") || lower.contains("command") || lower.contains("ujumbe") -> "COMMAND_CENTER"
                lower.contains("health") || lower.contains("afya") -> "HEALTH_SCORE"
                lower.contains("market") || lower.contains("integr") -> "MARKETPLACE"
                lower.contains("pos") || lower.contains("checkout") || lower.contains("mauzo") -> "POS"
                lower.contains("setting") || lower.contains("mipangilio") -> "SETTINGS"
                else -> "DASHBOARD"
            }
            return VoiceIntentResult(
                rawText = rawTranscript,
                detectedLanguage = detectedLang,
                actionType = VoiceActionType.NAVIGATE_SCREEN,
                targetScreenRoute = route,
                humanReadableSummary = "Navigate to $route screen",
                requiresUserConfirmation = true
            )
        }

        // 2. Customer attachment
        if (lower.startsWith("customer ") || lower.startsWith("select customer ") || lower.startsWith("mteja ")) {
            val query = lower.removePrefix("select customer ").removePrefix("customer ").removePrefix("mteja ").trim()
            val match = customers.firstOrNull {
                it.name.lowercase().contains(query) || it.phone.lowercase().contains(query)
            }
            return VoiceIntentResult(
                rawText = rawTranscript,
                detectedLanguage = detectedLang,
                actionType = VoiceActionType.SELECT_CUSTOMER,
                matchedCustomerId = match?.id,
                matchedCustomerName = match?.name ?: query,
                humanReadableSummary = if (match != null) {
                    "Attach customer '${match.name}' to active POS cart"
                } else {
                    "No customer matched '$query'"
                },
                warnings = if (match == null) listOf("Customer '$query' was not found in directory.") else emptyList()
            )
        }

        // 3. Business intelligence query routing
        if (lower.contains("profit") || lower.contains("mauzo ya") || lower.contains("faida") ||
            lower.contains("how much did") || lower.startsWith("what is ") || lower.startsWith("show ")
        ) {
            return VoiceIntentResult(
                rawText = rawTranscript,
                detectedLanguage = detectedLang,
                actionType = VoiceActionType.QUERY_BI,
                queryPrompt = cleaned,
                humanReadableSummary = "Ask Business Intelligence: \"$cleaned\""
            )
        }

        // 4. Stock lookup
        if (lower.contains("kuna stock") || lower.contains("stock ngapi") || lower.contains("check stock") || lower.contains("how many ")) {
            val matched = findBestProductMatch(lower, products)
            return VoiceIntentResult(
                rawText = rawTranscript,
                detectedLanguage = detectedLang,
                actionType = VoiceActionType.QUERY_STOCK,
                parsedLines = matched?.let {
                    listOf(
                        VoiceParsedLine(
                            rawPhrase = cleaned,
                            matchedProductId = it.id,
                            matchedProductName = it.name,
                            quantity = it.stockQty,
                            unitHint = it.unit,
                            unitPriceMinor = it.sellingPriceMinor,
                            confidence = 0.9
                        )
                    )
                } ?: emptyList(),
                humanReadableSummary = if (matched != null) {
                    "${matched.name}: ${matched.stockQty} ${matched.unit} available in stock"
                } else {
                    "Could not match a catalog product for stock lookup."
                }
            )
        }

        // 5. Remove item intent vs Add items intent
        val isRemove = lower.startsWith("remove ") || lower.startsWith("ondoa ") || lower.startsWith("toa ")
        val actionType = if (isRemove) VoiceActionType.REMOVE_FROM_CART else VoiceActionType.ADD_TO_CART

        // Strip leading command verbs and split segments by commas, semicolons, "na", "and", "plus"
        val stripped = lower
            .replace(Regex("^(ongeza|weka|niwekee|nataka|nipe|add|sell|put|remove|ondoa|toa)\\s+"), "")
        val segments = stripped.split(Regex("\\s*,\\s*|\\s*;\\s*|\\s+na\\s+|\\s+and\\s+|\\s+plus\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val lines = mutableListOf<VoiceParsedLine>()
        val warnings = mutableListOf<String>()

        for (seg in segments) {
            val segTokens = seg.split(Regex("\\s+")).filter { it.isNotBlank() }
            var qty = 1L
            var unitHint = ""
            val nameTokens = mutableListOf<String>()

            for (tok in segTokens) {
                val numeric = tok.toLongOrNull()
                val wordNum = numberWords[tok]
                when {
                    numeric != null && numeric > 0L -> qty = numeric
                    wordNum != null -> qty = wordNum
                    unitWords.contains(tok) -> unitHint = tok
                    else -> nameTokens.add(tok)
                }
            }

            val productQuery = nameTokens.joinToString(" ").trim()
            val matched = if (productQuery.isNotBlank()) findBestProductMatch(productQuery, products) else null
            if (matched != null) {
                if (matched.isQuarantined) {
                    warnings.add("${matched.name} is quarantined and cannot be added.")
                }
                lines.add(
                    VoiceParsedLine(
                        rawPhrase = seg,
                        matchedProductId = matched.id,
                        matchedProductName = matched.name,
                        quantity = qty,
                        unitHint = unitHint.ifBlank { matched.unit },
                        unitPriceMinor = matched.sellingPriceMinor,
                        confidence = scoreMatchConfidence(productQuery, matched)
                    )
                )
            } else if (productQuery.isNotBlank()) {
                warnings.add("Unmatched phrase: \"$seg\"")
                lines.add(
                    VoiceParsedLine(
                        rawPhrase = seg,
                        matchedProductId = null,
                        matchedProductName = productQuery.replaceFirstChar { it.uppercase() },
                        quantity = qty,
                        unitHint = unitHint.ifBlank { "Pcs" },
                        unitPriceMinor = 0L,
                        confidence = 0.0
                    )
                )
            }
        }

        val resolvedCount = lines.count { it.matchedProductId != null }
        val summary = if (lines.isEmpty()) {
            "Could not parse cart items. Try: \"Ongeza soda tano na maji matatu\" or \"Add 2 sugar\"."
        } else {
            val prefix = if (actionType == VoiceActionType.REMOVE_FROM_CART) "Remove from cart" else "Add to cart"
            "$prefix ($resolvedCount matched): " + lines.joinToString(", ") { "${it.quantity}x ${it.matchedProductName}" }
        }

        return VoiceIntentResult(
            rawText = rawTranscript,
            detectedLanguage = detectedLang,
            actionType = if (lines.isEmpty()) VoiceActionType.UNKNOWN else actionType,
            parsedLines = lines,
            humanReadableSummary = summary,
            warnings = warnings,
            requiresUserConfirmation = true
        )
    }

    private fun findBestProductMatch(query: String, products: List<Product>): Product? {
        val q = query.lowercase().trim()
        if (q.isBlank()) return null
        val qTokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
        var best: Product? = null
        var bestScore = 0
        for (p in products.filter { it.isActive }) {
            val hay = "${p.name} ${p.sku} ${p.barcode} ${p.category} ${p.brand}".lowercase()
            var score = 0
            if (p.name.lowercase() == q || p.sku.lowercase() == q) score += 100
            if (p.name.lowercase().contains(q)) score += 60
            for (tok in qTokens) {
                if (hay.contains(tok)) score += 20
            }
            if (score > bestScore) {
                bestScore = score
                best = p
            }
        }
        return if (bestScore >= 20) best else null
    }

    private fun scoreMatchConfidence(query: String, product: Product): Double {
        val q = query.lowercase()
        val pName = product.name.lowercase()
        return when {
            pName == q -> 0.99
            pName.contains(q) || q.contains(pName) -> 0.92
            else -> 0.76
        }
    }
}
