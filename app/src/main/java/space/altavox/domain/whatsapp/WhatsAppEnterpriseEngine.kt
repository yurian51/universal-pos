package space.altavox.domain.whatsapp

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

/**
 * Pure, offline-first enterprise WhatsApp Cloud API domain engine.
 * Shares E.164 Tanzania conventions with SMS while keeping strict tenant isolation,
 * consent gating, immutable wallet ledgers, and zero fabricated prices/delivery states.
 */
object WhatsAppEnterpriseEngine {

    private val PLACEHOLDER_REGEX = Regex("\\{\\{([0-9]+)\\}\\}|\\{([a-zA-Z0-9_]+)\\}")
    private val TEMPLATE_NAME_REGEX = Regex("^[a-z0-9_]{1,64}$")
    private val PHONE_ID_REGEX = Regex("^\\d{5,30}$")

    val DEFAULT_AUTOMATION_RULES: List<WhatsAppAutomationRuleSpec> = listOf(
        WhatsAppAutomationRuleSpec("SALE_RECEIPT", "Sales Receipt", "Risiti ya Mauzo", "pos_receipt_tz_v1", WhatsAppTemplateCategory.UTILITY, true),
        WhatsAppAutomationRuleSpec("PAYMENT_CONFIRMED", "Payment Confirmation", "Uthibitisho wa Malipo", "payment_confirmation_tz_v1", WhatsAppTemplateCategory.UTILITY, true),
        WhatsAppAutomationRuleSpec("COMBINED_DEBT_REMINDER", "Combined Debt Summary", "Muhtasari wa Madeni", "debt_summary_tz_v1", WhatsAppTemplateCategory.UTILITY, true),
        WhatsAppAutomationRuleSpec("OVERDUE_DEBT", "Overdue Reminder", "Kumbusho la Deni Lililochelewa", "debt_reminder_tz_v1", WhatsAppTemplateCategory.UTILITY, true),
        WhatsAppAutomationRuleSpec("LOW_STOCK_ALERT", "Low Stock Alert", "Tahadhari ya Stoo", "low_stock_alert_tz_v1", WhatsAppTemplateCategory.UTILITY, false),
        WhatsAppAutomationRuleSpec("DAILY_SUMMARY", "Daily Sales Summary", "Muhtasari wa Mauzo ya Siku", "daily_summary_tz_v1", WhatsAppTemplateCategory.UTILITY, false)
    )

    fun normalizePhoneToE164Digits(rawPhone: String): String? {
        val digits = rawPhone.filter(Char::isDigit)
        return when {
            digits.length == 10 && digits.startsWith("0") && (digits[1] == '6' || digits[1] == '7') -> "255${digits.drop(1)}"
            digits.length == 9 && (digits[0] == '6' || digits[0] == '7') -> "255$digits"
            digits.length in 8..15 && !digits.startsWith("0") -> digits
            else -> null
        }
    }

    fun maskCredential(raw: String, visiblePrefix: Int = 4): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        return if (clean.length <= visiblePrefix) "••••" else "${clean.take(visiblePrefix)}••••••••"
    }

    fun resolveChannelRoute(
        tenantAccount: WhatsAppTenantAccountConfig,
        platformAvailable: Boolean,
        estimatedChargeMinor: Long
    ): WhatsAppRouteDecision {
        val tenantValid = tenantAccount.enabled &&
            tenantAccount.tokenHealthy &&
            !tenantAccount.revoked &&
            PHONE_ID_REGEX.matches(tenantAccount.phoneNumberId)

        return when (tenantAccount.routingPolicy) {
            WhatsAppRoutingPolicy.TENANT_ONLY -> {
                if (tenantValid) WhatsAppRouteDecision(true, WhatsAppConnectionMode.TENANT_OWNED, "Tenant-owned WABA active.")
                else WhatsAppRouteDecision(false, WhatsAppConnectionMode.UNCONFIGURED, "NEEDS_CONFIGURATION")
            }
            WhatsAppRoutingPolicy.PLATFORM_ONLY -> {
                when {
                    !platformAvailable || !tenantAccount.platformAuthorized ->
                        WhatsAppRouteDecision(false, WhatsAppConnectionMode.UNCONFIGURED, "NEEDS_CONFIGURATION")
                    tenantAccount.creditBalanceMinor < estimatedChargeMinor.coerceAtLeast(0L) ->
                        WhatsAppRouteDecision(false, WhatsAppConnectionMode.PLATFORM_OWNED, "INSUFFICIENT_CREDITS")
                    else -> WhatsAppRouteDecision(true, WhatsAppConnectionMode.PLATFORM_OWNED, "Platform-owned WABA selected.")
                }
            }
            WhatsAppRoutingPolicy.TENANT_FIRST -> {
                when {
                    tenantValid -> WhatsAppRouteDecision(true, WhatsAppConnectionMode.TENANT_OWNED, "Tenant-owned WABA active.")
                    platformAvailable && tenantAccount.platformAuthorized && tenantAccount.creditBalanceMinor >= estimatedChargeMinor.coerceAtLeast(0L) ->
                        WhatsAppRouteDecision(true, WhatsAppConnectionMode.PLATFORM_OWNED, "Fallback to platform-owned WABA.")
                    platformAvailable && tenantAccount.platformAuthorized ->
                        WhatsAppRouteDecision(false, WhatsAppConnectionMode.PLATFORM_OWNED, "INSUFFICIENT_CREDITS")
                    else -> WhatsAppRouteDecision(false, WhatsAppConnectionMode.UNCONFIGURED, "NEEDS_CONFIGURATION")
                }
            }
        }
    }

    fun validateTemplateForSend(template: WhatsAppTemplateSpec, variables: Map<String, String>): Result<String> {
        if (!TEMPLATE_NAME_REGEX.matches(template.templateName)) {
            return Result.failure(IllegalArgumentException("Invalid Meta template name."))
        }
        if (template.status != WhatsAppTemplateStatus.APPROVED) {
            return Result.failure(IllegalStateException("Template '${template.templateName}' is ${template.status}; only APPROVED templates can be sent."))
        }
        val rendered = PLACEHOLDER_REGEX.replace(template.bodyText) { match ->
            val key = match.groupValues[1].ifBlank { match.groupValues[2] }
            variables[key] ?: match.value
        }
        if (PLACEHOLDER_REGEX.containsMatchIn(rendered)) {
            return Result.failure(IllegalArgumentException("Unresolved template variable(s) remain."))
        }
        val full = if (template.footerText.isNotBlank()) "$rendered\n\n${template.footerText.trim()}" else rendered
        return Result.success(full)
    }

    fun canDispatchToCustomer(
        requestTenantId: String,
        consent: WhatsAppCustomerConsent,
        category: WhatsAppTemplateCategory
    ): Result<Unit> {
        if (requestTenantId != consent.tenantId) {
            return Result.failure(SecurityException("Cross-tenant WhatsApp contact access denied."))
        }
        if (consent.optedOut || !consent.whatsappEnabled) {
            return Result.failure(IllegalStateException("Customer opted out or WhatsApp disabled."))
        }
        if (category == WhatsAppTemplateCategory.MARKETING && !consent.marketingConsent) {
            return Result.failure(IllegalStateException("Marketing consent required before sending promotions."))
        }
        if (category == WhatsAppTemplateCategory.UTILITY && !consent.transactionalConsent) {
            return Result.failure(IllegalStateException("Transactional notification consent is disabled."))
        }
        if (normalizePhoneToE164Digits(consent.normalizedPhoneDigits) == null) {
            return Result.failure(IllegalArgumentException("Invalid E.164 recipient phone number."))
        }
        return Result.success(Unit)
    }

    /**
     * Honors Universal POS debt messaging rules: combined debts automatic, hybrid language,
     * configurable long message splitting, and customizable support footer.
     */
    fun formatCombinedDebtReminder(
        customerName: String,
        businessName: String,
        invoiceBalances: List<Pair<String, String>>,
        totalFormatted: String,
        language: String, // "en", "sw", "hybrid"
        supportFooter: String = "",
        compactIfLong: Boolean = true
    ): String {
        val header = when (language.lowercase()) {
            "en" -> "Dear $customerName, reminder of your balance at $businessName:"
            "hybrid" -> "Habari / Dear $customerName, muhtasari wa salio lako ($businessName):"
            else -> "Ndugu $customerName, tunakukumbusha salio lako kwa $businessName:"
        }
        val lines = if (compactIfLong && invoiceBalances.size > 4) {
            invoiceBalances.take(3).map { "• ${it.first}: ${it.second}" } +
                listOf("• +${invoiceBalances.size - 3} more / nyinginezo")
        } else {
            invoiceBalances.map { "• ${it.first}: ${it.second}" }
        }
        val footerLine = if (supportFooter.isNotBlank()) "\n${supportFooter.trim()}" else ""
        return (listOf(header) + lines + listOf("TOTAL: $totalFormatted")).joinToString("\n") + footerLine
    }

    fun canAdvanceLifecycle(current: WhatsAppMessageLifecycle, next: WhatsAppMessageLifecycle): Boolean {
        if (current == next) return false
        if (current == WhatsAppMessageLifecycle.READ || current.isTerminalError) return false
        if (next.isTerminalError) return true
        return if (current.rank >= 0 && next.rank >= 0) next.rank > current.rank else true
    }

    fun deductWalletIdempotently(
        tenantId: String,
        currentBalanceMinor: Long,
        idempotencyKey: String,
        seenKeys: MutableSet<String>,
        pricing: WhatsAppPricingRule,
        unitCount: Int = 1,
        nowEpochMs: Long = System.currentTimeMillis()
    ): WhatsAppBillingOutcome {
        val scopedKey = "$tenantId:$idempotencyKey"
        if (scopedKey in seenKeys) {
            return WhatsAppBillingOutcome(false, true, null, 0L, "Duplicate charge blocked by idempotency key.")
        }
        val qty = unitCount.coerceAtLeast(0).toLong()
        val charge = BigDecimal.valueOf(pricing.tenantSellingPriceMinor.coerceAtLeast(0L)).multiply(BigDecimal.valueOf(qty)).toLong()
        val cost = BigDecimal.valueOf(pricing.providerCostMinor.coerceAtLeast(0L)).multiply(BigDecimal.valueOf(qty)).toLong()
        if (currentBalanceMinor < charge) {
            return WhatsAppBillingOutcome(false, false, null, 0L, "INSUFFICIENT_CREDITS")
        }
        seenKeys.add(scopedKey)
        val after = currentBalanceMinor - charge
        val entry = WhatsAppLedgerEntry(
            ledgerId = "waled_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            tenantId = tenantId,
            idempotencyKey = scopedKey,
            entryType = "DEBIT_MESSAGE",
            category = pricing.category,
            providerCostMinor = cost,
            tenantChargeMinor = charge,
            balanceAfterMinor = after,
            createdEpochMs = nowEpochMs
        )
        return WhatsAppBillingOutcome(true, false, entry, charge - cost)
    }

    fun validateCampaignRecipients(
        tenantId: String,
        rawPhones: List<String>,
        consentsByPhone: Map<String, WhatsAppCustomerConsent>,
        category: WhatsAppTemplateCategory,
        pricing: WhatsAppPricingRule
    ): WhatsAppCampaignRecipientCheck {
        val seen = mutableSetOf<String>()
        val valid = mutableListOf<String>()
        var dup = 0
        var invalid = 0
        var noConsent = 0

        for (raw in rawPhones) {
            val norm = normalizePhoneToE164Digits(raw)
            if (norm == null) {
                invalid++
                continue
            }
            if (!seen.add(norm)) {
                dup++
                continue
            }
            val consent = consentsByPhone[norm]
            if (consent == null || canDispatchToCustomer(tenantId, consent, category).isFailure) {
                noConsent++
                continue
            }
            valid += norm
        }

        val estCost = BigDecimal.valueOf(valid.size.toLong())
            .multiply(BigDecimal.valueOf(pricing.tenantSellingPriceMinor.coerceAtLeast(0L)))
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()

        return WhatsAppCampaignRecipientCheck(valid, dup, invalid, noConsent, estCost)
    }

    fun aggregateAnalytics(messages: List<WhatsAppMessageRecord>, tenantId: String): WhatsAppAnalyticsSnapshot {
        val scoped = messages.filter { it.tenantId == tenantId }
        return WhatsAppAnalyticsSnapshot(
            totalMessages = scoped.size,
            acceptedCount = scoped.count { it.status == WhatsAppMessageLifecycle.ACCEPTED },
            sentCount = scoped.count { it.status == WhatsAppMessageLifecycle.SENT },
            deliveredCount = scoped.count { it.status == WhatsAppMessageLifecycle.DELIVERED },
            readCount = scoped.count { it.status == WhatsAppMessageLifecycle.READ },
            failedCount = scoped.count { it.status.isTerminalError },
            pendingOfflineCount = scoped.count {
                it.status == WhatsAppMessageLifecycle.LOCAL_PENDING || it.status == WhatsAppMessageLifecycle.SYNC_PENDING
            }
        )
    }
}
