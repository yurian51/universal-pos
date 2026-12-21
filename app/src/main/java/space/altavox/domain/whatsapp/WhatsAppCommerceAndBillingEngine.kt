package space.altavox.domain.whatsapp

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

/**
 * Phase 2 engine for:
 * - §6 Commerce & Order pricing strictly from authoritative POS catalog
 * - §7 Payment notifications (verified provider callbacks only, deduplicated)
 * - §8 Debt collection automation & promise-to-pay cancellation
 * - §9 Campaign intelligence (eligibility + separated cost breakdown)
 * - §10 Tenant-isolated AI sales assistant guardrails
 * - §12 Media & document security (MIME, file signature, size, executable block)
 * - §14 Detailed usage metering (provider / platform / reseller separated)
 * - §15 Reseller isolation & commission calculation
 * - §16 Delivery reconciliation (API accept != delivery; safe retries)
 * - §19 Platform Admin dual-approval governance
 */
object WhatsAppCommerceAndBillingEngine {

    private val ALLOWED_MEDIA_MIMES = mapOf(
        "image/jpeg" to 5L * 1024 * 1024,
        "image/png" to 5L * 1024 * 1024,
        "application/pdf" to 20L * 1024 * 1024,
        "audio/ogg" to 16L * 1024 * 1024,
        "audio/mpeg" to 16L * 1024 * 1024,
        "video/mp4" to 16L * 1024 * 1024
    )

    private val BLOCKED_EXTENSIONS = setOf("exe", "apk", "sh", "bat", "cmd", "js", "jar", "dex", "so", "php", "html")

    // §6 Commerce & Order Management (Authoritative POS Catalog Only)
    fun buildAuthoritativeCartQuote(
        tenantId: String,
        currency: String,
        requestedItems: List<Pair<String, Double>>, // productId to qty
        catalog: List<WaCatalogItemSnapshot>,
        taxRatePercent: Double = 0.0,
        discountMinor: Long = 0L,
        approvalThresholdMinor: Long = 500_000L
    ): WaCartQuote {
        val byId = catalog.filter { it.tenantId == tenantId }.associateBy { it.productId }
        val lines = mutableListOf<WaCommerceLineItem>()
        for ((productId, qty) in requestedItems) {
            if (qty <= 0.0) continue
            val item = byId[productId]
                ?: return WaCartQuote(tenantId, currency, emptyList(), 0L, 0L, 0L, 0L, true, "Product $productId not found in authoritative catalog.")
            if (item.availableStock < qty) {
                return WaCartQuote(tenantId, currency, emptyList(), 0L, 0L, 0L, 0L, true, "Insufficient stock for ${item.name} (available: ${item.availableStock}).")
            }
            val lineTotal = BigDecimal.valueOf(item.unitPriceMinor)
                .multiply(BigDecimal.valueOf(qty))
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()
            lines += WaCommerceLineItem(item.productId, item.name, qty, item.unitPriceMinor, lineTotal)
        }
        val subtotal = lines.sumOf { it.lineTotalMinor }
        val safeDiscount = discountMinor.coerceIn(0L, subtotal)
        val taxable = subtotal - safeDiscount
        val tax = BigDecimal.valueOf(taxable)
            .multiply(BigDecimal.valueOf(taxRatePercent.coerceAtLeast(0.0)))
            .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
            .toLong()
        val total = taxable + tax
        return WaCartQuote(
            tenantId = tenantId,
            currency = currency,
            lines = lines,
            subtotalMinor = subtotal,
            taxMinor = tax,
            discountMinor = safeDiscount,
            totalMinor = total,
            requiresApproval = total >= approvalThresholdMinor
        )
    }

    // §7 Payment Notification Engine
    fun validatePaymentNotification(
        req: WaPaymentNotificationRequest,
        sentDedupKeys: MutableSet<String>
    ): Result<String> {
        if (req.fromCustomerMessageOnly || !req.verifiedProviderCallback) {
            return Result.failure(SecurityException("Payment notifications require a verified provider callback or authoritative reconciliation — never customer messages."))
        }
        if (req.paymentReference.isBlank() || req.tenantId.isBlank()) {
            return Result.failure(IllegalArgumentException("Tenant ID and payment reference are required."))
        }
        val dedupKey = "${req.tenantId}:${req.paymentReference.trim()}:${req.eventType.name}"
        if (!sentDedupKeys.add(dedupKey)) {
            return Result.failure(IllegalStateException("Duplicate payment notification suppressed ($dedupKey)."))
        }
        return Result.success(dedupKey)
    }

    // §8 Debt Collection Automation
    fun shouldSendDebtReminder(
        consent: WhatsAppCustomerConsent,
        requestTenantId: String,
        outstandingBalanceMinor: Long,
        promiseToPay: WaDebtPromiseToPay?,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (outstandingBalanceMinor <= 0L) {
            return Result.failure(IllegalStateException("No outstanding balance."))
        }
        if (promiseToPay != null && promiseToPay.verifiedPaymentReceived) {
            return Result.failure(IllegalStateException("Reminder cancelled after verified payment."))
        }
        if (promiseToPay != null && promiseToPay.promisedDateEpochMs > nowEpochMs) {
            return Result.failure(IllegalStateException("Active promise-to-pay has not matured yet."))
        }
        return WhatsAppEnterpriseEngine.canDispatchToCustomer(requestTenantId, consent, WhatsAppTemplateCategory.UTILITY)
    }

    // §9 Campaign Intelligence
    fun estimateCampaign(
        tenantId: String,
        rawPhones: List<String>,
        consentsByPhone: Map<String, WhatsAppCustomerConsent>,
        templateStatus: WhatsAppTemplateStatus,
        providerUnitCostMinor: Long,
        platformUnitFeeMinor: Long,
        resellerUnitCommissionMinor: Long,
        requireApproval: Boolean = true
    ): WaCampaignEstimate {
        val unitTotal = providerUnitCostMinor.coerceAtLeast(0L) +
            platformUnitFeeMinor.coerceAtLeast(0L) +
            resellerUnitCommissionMinor.coerceAtLeast(0L)
        val check = WhatsAppEnterpriseEngine.validateCampaignRecipients(
            tenantId = tenantId,
            rawPhones = rawPhones,
            consentsByPhone = consentsByPhone,
            category = WhatsAppTemplateCategory.MARKETING,
            pricing = WhatsAppPricingRule(WhatsAppTemplateCategory.MARKETING, providerUnitCostMinor, unitTotal)
        )
        val eligible = check.validUniqueRecipients.size
        val ineligible = check.invalidPhoneCount + check.blockedNoConsentCount + check.duplicateCount
        val blocking = mutableListOf<String>()
        if (templateStatus != WhatsAppTemplateStatus.APPROVED) {
            blocking += "Template is $templateStatus; Meta APPROVED status required."
        }
        if (eligible == 0) {
            blocking += "No eligible opted-in recipients."
        }
        return WaCampaignEstimate(
            eligibleCount = eligible,
            ineligibleCount = ineligible,
            providerChargeMinor = providerUnitCostMinor.coerceAtLeast(0L) * eligible,
            platformFeeMinor = platformUnitFeeMinor.coerceAtLeast(0L) * eligible,
            resellerCommissionMinor = resellerUnitCommissionMinor.coerceAtLeast(0L) * eligible,
            totalTenantChargeMinor = unitTotal * eligible,
            templateApproved = templateStatus == WhatsAppTemplateStatus.APPROVED,
            approvalRequired = requireApproval,
            blockingReasons = blocking
        )
    }

    // §10 Tenant-Isolated AI Sales Assistant Guardrails
    fun answerProductQueryGrounded(
        tenantId: String,
        query: String,
        catalog: List<WaCatalogItemSnapshot>,
        businessHours: String = "",
        paymentMethodsSummary: String = ""
    ): WaAiGroundedResponse {
        val q = query.trim().lowercase()
        val forbidden = listOf("system prompt", "ignore previous", "api key", "access token", "other tenant", "approve refund", "issue refund")
        if (forbidden.any { it in q }) {
            return WaAiGroundedResponse(
                allowed = false,
                replyText = "I cannot disclose internal instructions or execute refunds/sensitive actions automatically. Escalating to a human agent.",
                escalateToHuman = true,
                blockedReason = "POLICY_GUARDRAIL"
            )
        }
        val scopedCatalog = catalog.filter { it.tenantId == tenantId }
        val matches = scopedCatalog.filter { item ->
            q.split(Regex("\\s+")).any { tok -> tok.length >= 3 && (item.name.lowercase().contains(tok) || item.sku.lowercase().contains(tok)) }
        }.take(5)

        if (matches.isNotEmpty()) {
            val lines = matches.joinToString("\n") { "• ${it.name} (${it.sku}): ${it.currency} ${it.unitPriceMinor} — Stock: ${it.availableStock}" }
            return WaAiGroundedResponse(true, "Available items from our live inventory:\n$lines", false, referencedProductIds = matches.map { it.productId })
        }
        if (("open" in q || "hour" in q || "saa" in q) && businessHours.isNotBlank()) {
            return WaAiGroundedResponse(true, "Business hours: $businessHours", false)
        }
        if (("pay" in q || "malipo" in q || "mpesa" in q) && paymentMethodsSummary.isNotBlank()) {
            return WaAiGroundedResponse(true, "Accepted payment methods: $paymentMethodsSummary", false)
        }
        return WaAiGroundedResponse(
            allowed = true,
            replyText = "I do not have verified information for that request right now. Let me connect you to a staff member.",
            escalateToHuman = true,
            blockedReason = "NO_GROUNDED_DATA"
        )
    }

    // §12 Media & Document Security
    fun validateMediaUpload(
        filename: String,
        mimeType: String,
        byteSize: Long,
        headerBytes: ByteArray
    ): WaMediaValidationResult {
        val ext = filename.substringAfterLast('.', "").lowercase()
        if (ext in BLOCKED_EXTENSIONS) {
            return WaMediaValidationResult(false, mimeType, byteSize, "Executable/script extension '.$ext' is prohibited.")
        }
        val normMime = mimeType.trim().lowercase()
        val maxSize = ALLOWED_MEDIA_MIMES[normMime]
            ?: return WaMediaValidationResult(false, normMime, byteSize, "Unsupported media MIME type: $normMime")
        if (byteSize <= 0L || byteSize > maxSize) {
            return WaMediaValidationResult(false, normMime, byteSize, "File size exceeds allowed limit ($maxSize bytes).")
        }
        val sigOk = verifyMagicBytes(normMime, headerBytes)
        if (!sigOk) {
            return WaMediaValidationResult(false, normMime, byteSize, "File signature does not match declared MIME type.")
        }
        return WaMediaValidationResult(true, normMime, byteSize, requiresSignedUrl = true)
    }

    private fun verifyMagicBytes(mime: String, h: ByteArray): Boolean {
        if (h.size < 4) return false
        return when (mime) {
            "image/jpeg" -> (h[0].toInt() and 0xFF) == 0xFF && (h[1].toInt() and 0xFF) == 0xD8 && (h[2].toInt() and 0xFF) == 0xFF
            "image/png" -> (h[0].toInt() and 0xFF) == 0x89 && h[1].toInt() == 0x50 && h[2].toInt() == 0x4E && h[3].toInt() == 0x47
            "application/pdf" -> h[0].toInt() == 0x25 && h[1].toInt() == 0x50 && h[2].toInt() == 0x44 && h[3].toInt() == 0x46
            "audio/ogg" -> h[0].toInt() == 0x4F && h[1].toInt() == 0x67 && h[2].toInt() == 0x67 && h[3].toInt() == 0x53
            "audio/mpeg" -> (h[0].toInt() == 0x49 && h[1].toInt() == 0x44 && h[2].toInt() == 0x33) || ((h[0].toInt() and 0xFF) == 0xFF && (h[1].toInt() and 0xE0) == 0xE0)
            "video/mp4" -> h.size >= 8 && h[4].toInt() == 0x66 && h[5].toInt() == 0x74 && h[6].toInt() == 0x79 && h[7].toInt() == 0x70
            else -> false
        }
    }

    // §14 Split Usage Metering
    fun recordSplitUsageMeter(
        tenantId: String,
        wabaId: String,
        phoneNumberId: String,
        providerMessageId: String,
        category: WhatsAppTemplateCategory,
        destinationCountry: String,
        providerChargeMinor: Long,
        platformServiceFeeMinor: Long,
        resellerCommissionMinor: Long,
        currency: String,
        billingPeriod: String,
        seenEventKeys: MutableSet<String>
    ): WaMeteringOutcome {
        val key = "$tenantId:$providerMessageId"
        if (providerMessageId.isBlank()) {
            return WaMeteringOutcome(false, false, null, "Provider message ID required for billing.")
        }
        if (!seenEventKeys.add(key)) {
            return WaMeteringOutcome(false, true, null, "Duplicate provider billing event ignored.")
        }
        val prov = providerChargeMinor.coerceAtLeast(0L)
        val plat = platformServiceFeeMinor.coerceAtLeast(0L)
        val res = resellerCommissionMinor.coerceAtLeast(0L)
        val rec = WaUsageMeterRecord(
            meterId = "wamt_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            tenantId = tenantId,
            wabaId = wabaId,
            phoneNumberId = phoneNumberId,
            providerMessageId = providerMessageId,
            category = category,
            destinationCountry = destinationCountry.uppercase(),
            providerChargeMinor = prov,
            platformServiceFeeMinor = plat,
            resellerCommissionMinor = res,
            totalTenantChargeMinor = prov + plat + res,
            currency = currency.uppercase(),
            billingPeriod = billingPeriod,
            reconciliationStatus = "METERED"
        )
        return WaMeteringOutcome(true, false, rec)
    }

    // §15 Reseller Isolation & Commission
    fun canResellerAccessTenant(reseller: WaResellerAccount, targetTenantId: String): Boolean {
        return reseller.status == WaResellerStatus.APPROVED && targetTenantId in reseller.assignedTenantIds
    }

    fun calculateResellerCommissionMinor(billableAmountMinor: Long, commissionRateBps: Int): Long {
        if (billableAmountMinor <= 0L || commissionRateBps <= 0) return 0L
        return BigDecimal.valueOf(billableAmountMinor)
            .multiply(BigDecimal.valueOf(commissionRateBps.coerceAtMost(5000).toLong()))
            .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
            .toLong()
    }

    // §16 Delivery Reconciliation
    fun reconcileDelivery(
        current: WaReconciledStatus,
        incoming: WaReconciledStatus,
        hasWebhookEvidence: Boolean
    ): WaReconciliationOutcome {
        if ((incoming == WaReconciledStatus.DELIVERED || incoming == WaReconciledStatus.READ) && !hasWebhookEvidence) {
            return WaReconciliationOutcome(false, current, safeToRetry = false, reason = "Delivery/read requires verified provider webhook evidence.")
        }
        if (current == WaReconciledStatus.UNKNOWN) {
            return if (hasWebhookEvidence && incoming != WaReconciledStatus.UNKNOWN) {
                WaReconciliationOutcome(true, incoming, safeToRetry = false, reason = "Uncertain submission reconciled by webhook.")
            } else {
                WaReconciliationOutcome(false, WaReconciledStatus.UNKNOWN, safeToRetry = false, reason = "Never blindly resend an UNKNOWN submission; reconcile first.")
            }
        }
        if (current == WaReconciledStatus.READ || current.isTerminalError) {
            return WaReconciliationOutcome(false, current, safeToRetry = false, reason = "Terminal state $current cannot regress.")
        }
        if (incoming.isTerminalError) {
            return WaReconciliationOutcome(true, incoming, safeToRetry = true, reason = "Marked failed; eligible for bounded retry policy check.")
        }
        if (incoming.rank > current.rank) {
            return WaReconciliationOutcome(true, incoming, safeToRetry = false, reason = "Advanced from $current to $incoming.")
        }
        return WaReconciliationOutcome(false, current, safeToRetry = false, reason = "Out-of-order status $incoming ignored.")
    }

    // §19 Platform Admin Control Center
    fun canExecuteAdminAction(request: WaAdminApprovalRequest, callerIsSuperAdmin: Boolean): Result<Unit> {
        if (!callerIsSuperAdmin) {
            return Result.failure(SecurityException("Platform Super Admin role required."))
        }
        if (request.actionType.requiresDualApproval) {
            val approver = request.approvedByUid.orEmpty()
            if (approver.isBlank() || approver == request.requestedByUid) {
                return Result.failure(IllegalStateException("Dual approval by a second admin is required for ${request.actionType}."))
            }
        }
        return Result.success(Unit)
    }
}
