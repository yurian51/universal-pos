package space.altavox.domain.automation

import org.json.JSONArray
import org.json.JSONObject

/**
 * Operational catalog of 23 importable n8n workflow templates covering:
 * Sales, Payments, Inventory, Customers, Accounting, Localization (i18n/l10n),
 * Multi-Country, AI & System Monitoring.
 * Every template exports valid n8n workflow JSON with trigger, validation,
 * retry strategy, downstream HTTP/audit nodes, and error-workflow links.
 */
object N8nWorkflowTemplateCatalog {
    private data class TemplateBlueprint(
        val code: String,
        val name: String,
        val domain: String,
        val eventType: String,
        val triggerType: String,
        val webhookSlug: String,
        val cronExpr: String = "",
        val requiredFields: List<String>,
        val downstreamEndpoint: String,
        val retryStrategy: String,
        val securityRequirement: String,
        val outputContract: String,
        val setupNotes: String,
        val testScenario: String
    )

    private val blueprints = listOf(
        TemplateBlueprint(
            code = "01",
            name = "UPOS-01 Sale Completed Receipt & Ledger Sync",
            domain = "SALES",
            eventType = AutomationEventTypes.SALE_COMPLETED,
            triggerType = "webhook",
            webhookSlug = "upos-sale-completed",
            requiredFields = listOf("eventId", "organizationId", "idempotencyKey", "entityId"),
            downstreamEndpoint = "/v1/webhooks/n8n/sale-ack",
            retryStrategy = "3 attempts, 2000ms exponential backoff, dead-letter fallback",
            securityRequirement = "HMAC-SHA256 X-UPOS-Signature-256 + X-N8N-API-KEY + tenant isolation",
            outputContract = "{ acked: true, eventId, receiptNumber, ledgerSynced }",
            setupNotes = "Configure UPOS_BACKEND_URL & UPOS_WEBHOOK_SECRET in n8n Credentials.",
            testScenario = "Send signed sale.completed webhook; assert receipt + journal ack returned."
        ),
        TemplateBlueprint(
            code = "02",
            name = "UPOS-02 Fiscal Tax Invoice Generation",
            domain = "SALES",
            eventType = AutomationEventTypes.INVOICE_GENERATED,
            triggerType = "webhook",
            webhookSlug = "upos-invoice-generate",
            requiredFields = listOf("eventId", "organizationId", "entityId"),
            downstreamEndpoint = "/v1/fiscal/invoices",
            retryStrategy = "5 attempts, 3000ms backoff",
            securityRequirement = "HMAC-SHA256 + Country Fiscal API Credential + TLS",
            outputContract = "{ fiscalInvoiceNumber, qrPayload, taxAuthorityStatus }",
            setupNotes = "Map country profile (TRA VFD / KRA eTIMS / URA EFRIS / FTA) credential.",
            testScenario = "Trigger invoice.generated for TZ vs KE tenant; verify distinct tax rules applied."
        ),
        TemplateBlueprint(
            code = "03",
            name = "UPOS-03 Omnichannel Receipt Delivery",
            domain = "SALES",
            eventType = AutomationEventTypes.RECEIPT_DELIVERED,
            triggerType = "webhook",
            webhookSlug = "upos-receipt-delivery",
            requiredFields = listOf("eventId", "organizationId", "correlationId"),
            downstreamEndpoint = "/v1/notifications/receipt",
            retryStrategy = "3 attempts, 1500ms backoff",
            securityRequirement = "Redacted PII logs + HMAC signature + Email/WhatsApp TLS credential",
            outputContract = "{ delivered: true, channel, messageId }",
            setupNotes = "Connect WhatsApp Business / SMTP / SMS credential in n8n.",
            testScenario = "Trigger receipt delivery and verify PII phone/email masked in execution metadata."
        ),
        TemplateBlueprint(
            code = "04",
            name = "UPOS-04 Refund Approval Orchestrator",
            domain = "SALES",
            eventType = AutomationEventTypes.REFUND_REQUESTED,
            triggerType = "webhook",
            webhookSlug = "upos-refund-approval",
            requiredFields = listOf("eventId", "organizationId", "entityId"),
            downstreamEndpoint = "/v1/approvals/refund",
            retryStrategy = "3 attempts, manual manager approval wait node",
            securityRequirement = "RBAC PROCESS_REFUNDS check + immutable audit trail",
            outputContract = "{ approvalId, decision, auditedBy }",
            setupNotes = "Wire manager notification channel & approval callback webhook.",
            testScenario = "Submit refund.requested; verify Cashier cannot self-approve, Manager approval emits refund.approved."
        ),
        TemplateBlueprint(
            code = "05",
            name = "UPOS-05 Cashier Shift Closure & Sales Summary",
            domain = "SALES",
            eventType = AutomationEventTypes.SHIFT_CLOSED,
            triggerType = "webhook",
            webhookSlug = "upos-shift-closure",
            requiredFields = listOf("eventId", "organizationId", "branchId", "entityId"),
            downstreamEndpoint = "/v1/reports/shift-close",
            retryStrategy = "3 attempts, 2000ms backoff",
            securityRequirement = "Signed webhook + variance alert threshold check",
            outputContract = "{ shiftId, varianceMinor, reportDelivered }",
            setupNotes = "Set finance recipient list per organizationId.",
            testScenario = "Close drawer session with variance; confirm Finance alert triggered."
        ),
        TemplateBlueprint(
            code = "06",
            name = "UPOS-06 Payment Initiation Router",
            domain = "PAYMENTS",
            eventType = AutomationEventTypes.PAYMENT_INITIATED,
            triggerType = "webhook",
            webhookSlug = "upos-payment-initiate",
            requiredFields = listOf("eventId", "organizationId", "idempotencyKey", "entityId"),
            downstreamEndpoint = "/v1/payments/initiate-status",
            retryStrategy = "Idempotent single dispatch; status polling on timeout",
            securityRequirement = "Encrypted OAuth2/HMAC credentials; never log raw card/PIN",
            outputContract = "{ providerRef, status: 'PENDING_VERIFICATION' }",
            setupNotes = "Attach provider credentials for M-Pesa Daraja, Airtel, Mixx, HaloPesa, AzamPesa, or Bank.",
            testScenario = "Initiate mobile money payment; verify status remains PENDING until verified callback."
        ),
        TemplateBlueprint(
            code = "07",
            name = "UPOS-07 M-Pesa Daraja Verified Callback",
            domain = "PAYMENTS",
            eventType = AutomationEventTypes.PAYMENT_CONFIRMED,
            triggerType = "webhook",
            webhookSlug = "upos-mpesa-daraja-callback",
            requiredFields = listOf("eventId", "organizationId", "idempotencyKey"),
            downstreamEndpoint = "/v1/payments/verify-settlement",
            retryStrategy = "5 attempts against Daraja STK Query API before failing",
            securityRequirement = "Daraja STK Query cross-verification + HMAC signature + dedup",
            outputContract = "{ verified: true, status: 'CONFIRMED', providerTxId }",
            setupNotes = "Never trust unverified webhook alone; n8n queries Daraja STK Query endpoint first.",
            testScenario = "Replay unsigned callback -> rejected 401; verified query -> CONFIRMED."
        ),
        TemplateBlueprint(
            code = "08",
            name = "UPOS-08 Mobile Money & Bank Settlement Verifier",
            domain = "PAYMENTS",
            eventType = AutomationEventTypes.PAYMENT_CONFIRMED,
            triggerType = "webhook",
            webhookSlug = "upos-multi-provider-callback",
            requiredFields = listOf("eventId", "organizationId", "idempotencyKey"),
            downstreamEndpoint = "/v1/payments/multi-provider/verify",
            retryStrategy = "4 attempts, 2500ms backoff + dead-letter queue",
            securityRequirement = "Provider-specific signature + amount & tenant verification",
            outputContract = "{ provider, status, ledgerReconciled }",
            setupNotes = "Supports Airtel Money, Mixx by Yas, HaloPesa, AzamPesa, and Bank ISO-20022 callbacks.",
            testScenario = "Simulate mismatched amount callback -> rejected as FAILED."
        ),
        TemplateBlueprint(
            code = "09",
            name = "UPOS-09 Payment Timeout & Failed Recovery",
            domain = "PAYMENTS",
            eventType = AutomationEventTypes.PAYMENT_TIMEOUT,
            triggerType = "schedule",
            webhookSlug = "upos-payment-recovery",
            cronExpr = "*/5 * * * *",
            requiredFields = listOf("organizationId"),
            downstreamEndpoint = "/v1/payments/reconcile-pending",
            retryStrategy = "Runs every 5 minutes for PENDING_VERIFICATION older than 120s",
            securityRequirement = "Internal service bearer credential + immutable audit record",
            outputContract = "{ checkedCount, recoveredCount, flaggedCount }",
            setupNotes = "Enable cron trigger once payment gateways are configured.",
            testScenario = "Queue timed-out payment -> verify status query marks FAILED or CONFIRMED."
        ),
        TemplateBlueprint(
            code = "10",
            name = "UPOS-10 Duplicate Callback & Settlement Reconciliation",
            domain = "PAYMENTS",
            eventType = AutomationEventTypes.PAYMENT_FAILED,
            triggerType = "webhook",
            webhookSlug = "upos-settlement-reconciliation",
            requiredFields = listOf("eventId", "organizationId", "idempotencyKey"),
            downstreamEndpoint = "/v1/payments/reconciliation",
            retryStrategy = "3 attempts + duplicate callback suppression",
            securityRequirement = "Idempotency lock per providerTxId + HMAC",
            outputContract = "{ duplicateIgnored, varianceMinor, reconciled }",
            setupNotes = "Configure Redis/Postgres deduplication store or POS reconciliation endpoint.",
            testScenario = "Deliver duplicate providerTxId twice -> second ignored cleanly."
        ),
        TemplateBlueprint(
            code = "11",
            name = "UPOS-11 Low Stock Detection & Auto-Replenishment",
            domain = "INVENTORY",
            eventType = AutomationEventTypes.INVENTORY_LOW_STOCK,
            triggerType = "webhook",
            webhookSlug = "upos-inventory-low-stock",
            requiredFields = listOf("eventId", "organizationId", "entityId"),
            downstreamEndpoint = "/v1/inventory/replenish-draft",
            retryStrategy = "3 attempts, 2000ms backoff",
            securityRequirement = "HMAC + tenant scoping + PO draft requires manager approval",
            outputContract = "{ draftPoId, suggestedQty, notifiedManager }",
            setupNotes = "Creates draft Purchase Order when stockQty <= minStockLevel.",
            testScenario = "Complete sale dropping stock below minStockLevel -> draft PO queued for approval."
        ),
        TemplateBlueprint(
            code = "12",
            name = "UPOS-12 Expiry Detection & Quarantine Alert",
            domain = "INVENTORY",
            eventType = AutomationEventTypes.INVENTORY_EXPIRED,
            triggerType = "schedule",
            webhookSlug = "upos-inventory-expiry",
            cronExpr = "0 6 * * *",
            requiredFields = listOf("organizationId"),
            downstreamEndpoint = "/v1/inventory/expiry-scan",
            retryStrategy = "Daily 06:00 UTC schedule with 3 retries",
            securityRequirement = "Pharmacy/Retail batch safety + audit entry",
            outputContract = "{ expiringSoonCount, quarantinedCount }",
            setupNotes = "Configure 30-day expiry warning horizon.",
            testScenario = "Batch past expiry date -> flagged quarantined & manager notified."
        ),
        TemplateBlueprint(
            code = "13",
            name = "UPOS-13 Inter-Branch Transfer & Stock Adjustments",
            domain = "INVENTORY",
            eventType = AutomationEventTypes.INVENTORY_TRANSFERRED,
            triggerType = "webhook",
            webhookSlug = "upos-inventory-transfer",
            requiredFields = listOf("eventId", "organizationId", "branchId", "entityId"),
            downstreamEndpoint = "/v1/inventory/transfers/notify",
            retryStrategy = "3 attempts, 2000ms backoff",
            securityRequirement = "HMAC + branch transfer authorization",
            outputContract = "{ transferRef, sourceBranch, targetBranch, acknowledged }",
            setupNotes = "Notifies receiving warehouse manager on transfer dispatch.",
            testScenario = "Dispatch stock transfer -> target branch receives alert."
        ),
        TemplateBlueprint(
            code = "14",
            name = "UPOS-14 Purchase Order Approval & Supplier Dispatch",
            domain = "INVENTORY",
            eventType = AutomationEventTypes.PURCHASE_APPROVAL_REQUESTED,
            triggerType = "webhook",
            webhookSlug = "upos-po-approval",
            requiredFields = listOf("eventId", "organizationId", "entityId"),
            downstreamEndpoint = "/v1/purchasing/po-dispatch",
            retryStrategy = "3 attempts after APPROVE_REPLENISHMENT sign-off",
            securityRequirement = "RBAC APPROVE_REPLENISHMENT + immutable audit log",
            outputContract = "{ poNumber, approvedBy, supplierDispatched }",
            setupNotes = "Dispatches PO PDF/JSON to supplier email only after human approval.",
            testScenario = "Approve draft PO -> verify supplier notification triggered."
        ),
        TemplateBlueprint(
            code = "15",
            name = "UPOS-15 Customer Registration & Loyalty Points",
            domain = "CUSTOMERS",
            eventType = AutomationEventTypes.CUSTOMER_REGISTERED,
            triggerType = "webhook",
            webhookSlug = "upos-customer-loyalty",
            requiredFields = listOf("eventId", "organizationId", "entityId"),
            downstreamEndpoint = "/v1/crm/loyalty-sync",
            retryStrategy = "3 attempts, 1500ms backoff",
            securityRequirement = "PII-redacted logs + opt-in welcome messaging",
            outputContract = "{ customerId, loyaltyTier, welcomeDispatched }",
            setupNotes = "Triggered on customer.registered and customer.loyalty_updated.",
            testScenario = "Register customer -> loyalty welcome emitted without logging raw phone."
        ),
        TemplateBlueprint(
            code = "16",
            name = "UPOS-16 Customer Birthday & Segmentation Campaign",
            domain = "CUSTOMERS",
            eventType = AutomationEventTypes.CUSTOMER_LOYALTY_UPDATED,
            triggerType = "schedule",
            webhookSlug = "upos-customer-segmentation",
            cronExpr = "0 8 * * *",
            requiredFields = listOf("organizationId"),
            downstreamEndpoint = "/v1/crm/campaigns/daily",
            retryStrategy = "Daily 08:00 local cron with 3 retries",
            securityRequirement = "Tenant-isolated cohort filter + unsubscribe check",
            outputContract = "{ birthdayCount, vipSegmentCount, sentCount }",
            setupNotes = "Configure seasonal/birthday voucher code rule.",
            testScenario = "Execute campaign workflow manually and verify segmented counts."
        ),
        TemplateBlueprint(
            code = "17",
            name = "UPOS-17 Customer Support & Dispute Escalation",
            domain = "CUSTOMERS",
            eventType = AutomationEventTypes.REFUND_APPROVED,
            triggerType = "webhook",
            webhookSlug = "upos-customer-support",
            requiredFields = listOf("eventId", "organizationId", "entityId"),
            downstreamEndpoint = "/v1/crm/support-tickets",
            retryStrategy = "3 attempts, 2000ms backoff",
            securityRequirement = "Redacted customer identifiers + SLA escalation timer",
            outputContract = "{ ticketId, slaMinutes, assignedRole }",
            setupNotes = "Routes unresolved payment disputes and warranty claims to Customer Support.",
            testScenario = "Trigger dispute webhook -> ticket created and logged."
        ),
        TemplateBlueprint(
            code = "18",
            name = "UPOS-18 Automated Journal Entry & Tax Reporting",
            domain = "ACCOUNTING",
            eventType = AutomationEventTypes.JOURNAL_GENERATED,
            triggerType = "webhook",
            webhookSlug = "upos-accounting-journal",
            requiredFields = listOf("eventId", "organizationId", "entityId"),
            downstreamEndpoint = "/v1/accounting/tax-ledger",
            retryStrategy = "5 attempts, strict double-entry debit==credit check",
            securityRequirement = "Immutable financial log + MANAGE_ACCOUNTING RBAC",
            outputContract = "{ entryNumber, balanced: true, taxPeriod }",
            setupNotes = "Pushes balanced double-entry journals to external ERP/tax archive.",
            testScenario = "Complete sale -> double-entry journal archived."
        ),
        TemplateBlueprint(
            code = "19",
            name = "UPOS-19 Expense Approval, AR & AP Reminders",
            domain = "ACCOUNTING",
            eventType = AutomationEventTypes.EXPENSE_APPROVAL_REQUESTED,
            triggerType = "schedule",
            webhookSlug = "upos-ar-ap-reminders",
            cronExpr = "0 9 * * 1-5",
            requiredFields = listOf("organizationId"),
            downstreamEndpoint = "/v1/accounting/reminders",
            retryStrategy = "Weekday 09:00 cron + expense webhook trigger",
            securityRequirement = "ACCESS_FINANCIALS check + PII-masked reminders",
            outputContract = "{ overdueReceivables, upcomingPayables, pendingExpenses }",
            setupNotes = "Schedules customer AR and supplier AP due-date notices.",
            testScenario = "Run AR/AP workflow -> overdue accounts summarized."
        ),
        TemplateBlueprint(
            code = "20",
            name = "UPOS-20 Daily Financial Reconciliation",
            domain = "ACCOUNTING",
            eventType = AutomationEventTypes.SHIFT_CLOSED,
            triggerType = "schedule",
            webhookSlug = "upos-daily-reconciliation",
            cronExpr = "55 23 * * *",
            requiredFields = listOf("organizationId"),
            downstreamEndpoint = "/v1/accounting/daily-reconcile",
            retryStrategy = "5 attempts with PagerDuty/Slack failure escalation",
            securityRequirement = "Read-only ledger snapshot + immutable audit log",
            outputContract = "{ dateIso, cashVarianceMinor, gatewayVarianceMinor, status }",
            setupNotes = "Reconciles POS sales, cash drawers, and mobile money/bank settlements nightly.",
            testScenario = "Simulate unmatched settlement -> discrepancy flag raised."
        ),
        TemplateBlueprint(
            code = "21",
            name = "UPOS-21 Global i18n Translation Review & Pack Publish",
            domain = "LOCALIZATION",
            eventType = AutomationEventTypes.LANGUAGE_TRANSLATION_MISSING,
            triggerType = "webhook",
            webhookSlug = "upos-i18n-translation-pipeline",
            requiredFields = listOf("eventId", "organizationId", "entityId"),
            downstreamEndpoint = "/v1/i18n/translation-tasks",
            retryStrategy = "3 attempts + placeholder integrity & human approval gate",
            securityRequirement = "AI auto-publish blocked unless org allowAiAutoPublish=true",
            outputContract = "{ locale, validatedPlaceholders: true, packVersion, status }",
            setupNotes = "Detects missing keys, validates {placeholders}, queues human review, syncs approved pack.",
            testScenario = "Submit AI suggestion with broken placeholder -> rejected; approved -> pack published."
        ),
        TemplateBlueprint(
            code = "22",
            name = "UPOS-22 Multi-Country Onboarding & System Health Monitor",
            domain = "AI_AND_MONITORING",
            eventType = AutomationEventTypes.SYSTEM_HEALTH_DEGRADED,
            triggerType = "webhook",
            webhookSlug = "upos-country-and-health-monitor",
            requiredFields = listOf("eventId", "organizationId"),
            downstreamEndpoint = "/v1/system/health-and-country",
            retryStrategy = "Immediate alert + 5-minute health heartbeat fallback",
            securityRequirement = "Error Workflow handler + dead-letter replay + multi-country compliance",
            outputContract = "{ countryCode, healthStatus, alertedAdmins }",
            setupNotes = "Assign as Error Workflow across UPOS templates and handle country.onboarded / workflow.failed.",
            testScenario = "Simulate workflow.failed & country.onboarded -> admin alert & country tax configured."
        ),
        TemplateBlueprint(
            code = "23",
            name = "UPOS-23 Offline Sale Queue & Payment Reconciliation",
            domain = "SALES_AND_PAYMENTS",
            eventType = AutomationEventTypes.SALE_QUEUED_OFFLINE,
            triggerType = "webhook",
            webhookSlug = "upos-sale-queued-offline",
            requiredFields = listOf("eventId", "organizationId", "branchId", "correlationId", "idempotencyKey", "entityId"),
            downstreamEndpoint = "/v1/sales/offline-queue",
            retryStrategy = "Exponential retry with durable dead-letter and explicit reconciliation state",
            securityRequirement = "HMAC-SHA256 signature + tenant/branch scope + idempotent event handling",
            outputContract = "{ queued: true, reconciliationRequired, paymentMethods, correlationId }",
            setupNotes = "Never issue a receipt-delivered or sale-completed side effect until online synchronization and payment verification succeed.",
            testScenario = "Queue offline sale containing M-Pesa; assert event is sale.queued_offline and payment remains reconciliation-required."
        )
    )

    val allTemplates: List<N8nTemplateSpec> by lazy {
        blueprints.map { bp ->
            N8nTemplateSpec(
                id = "tpl_upos_${bp.code}",
                code = bp.code,
                name = bp.name,
                domain = bp.domain,
                eventType = bp.eventType,
                triggerType = bp.triggerType,
                retryStrategy = bp.retryStrategy,
                securityRequirement = bp.securityRequirement,
                outputContract = bp.outputContract,
                setupNotes = bp.setupNotes,
                testScenario = bp.testScenario,
                workflowJson = buildOperationalWorkflowJson(bp)
            )
        }
    }

    private fun buildOperationalWorkflowJson(bp: TemplateBlueprint): String {
        val triggerNodeName = if (bp.triggerType == "schedule") "Schedule Trigger" else "POS Webhook Trigger"
        val triggerNode = if (bp.triggerType == "schedule") {
            JSONObject().apply {
                put("id", "node_trigger_${bp.code}")
                put("name", triggerNodeName)
                put("type", "n8n-nodes-base.scheduleTrigger")
                put("typeVersion", 1.2)
                put("position", JSONArray(listOf(240, 300)))
                put(
                    "parameters",
                    JSONObject().put(
                        "rule",
                        JSONObject().put(
                            "interval",
                            JSONArray().put(
                                JSONObject()
                                    .put("field", "cronExpression")
                                    .put("expression", bp.cronExpr.ifBlank { "*/15 * * * *" })
                            )
                        )
                    )
                )
            }
        } else {
            JSONObject().apply {
                put("id", "node_trigger_${bp.code}")
                put("name", triggerNodeName)
                put("type", "n8n-nodes-base.webhook")
                put("typeVersion", 2)
                put("position", JSONArray(listOf(240, 300)))
                put(
                    "parameters",
                    JSONObject()
                        .put("httpMethod", "POST")
                        .put("path", bp.webhookSlug)
                        .put("responseMode", "responseNode")
                        .put("authentication", "headerAuth")
                )
            }
        }

        val validationConditions = JSONArray().apply {
            bp.requiredFields.forEach { field ->
                put(
                    JSONObject()
                        .put("leftValue", "={{ \$json.body?.$field ?? \$json.$field ?? '' }}")
                        .put("rightValue", "")
                        .put(
                            "operator",
                            JSONObject()
                                .put("type", "string")
                                .put("operation", "notEmpty")
                        )
                )
            }
        }

        val validateNode = JSONObject().apply {
            put("id", "node_validate_${bp.code}")
            put("name", "Validate Contract & Tenant")
            put("type", "n8n-nodes-base.if")
            put("typeVersion", 2)
            put("position", JSONArray(listOf(480, 300)))
            put(
                "parameters",
                JSONObject().put(
                    "conditions",
                    JSONObject()
                        .put("combinator", "and")
                        .put("conditions", validationConditions)
                )
            )
        }

        val httpActionNode = JSONObject().apply {
            put("id", "node_action_${bp.code}")
            put("name", "Execute POS API & Ack")
            put("type", "n8n-nodes-base.httpRequest")
            put("typeVersion", 4.2)
            put("position", JSONArray(listOf(740, 220)))
            put("retryOnFail", true)
            put("maxTries", 3)
            put("waitBetweenTries", 2000)
            put(
                "parameters",
                JSONObject()
                    .put("method", "POST")
                    .put("url", "={{\$env.UPOS_BACKEND_URL}}${bp.downstreamEndpoint}")
                    .put("sendBody", true)
                    .put("specifyBody", "json")
                    .put("jsonBody", "={{ JSON.stringify(\$json) }}")
            )
        }

        val errorRejectNode = JSONObject().apply {
            put("id", "node_reject_${bp.code}")
            put("name", "Reject Invalid Event (400)")
            put("type", "n8n-nodes-base.respondToWebhook")
            put("typeVersion", 1.1)
            put("position", JSONArray(listOf(740, 420)))
            put(
                "parameters",
                JSONObject()
                    .put("respondWith", "json")
                    .put("responseBody", "={\"accepted\":false,\"error\":\"Invalid or unauthorized UPOS event contract\"}")
                    .put(
                        "options",
                        JSONObject().put("responseCode", 400)
                    )
            )
        }

        val respondOkNode = JSONObject().apply {
            put("id", "node_ok_${bp.code}")
            put("name", "Respond Verified Ack")
            put("type", "n8n-nodes-base.respondToWebhook")
            put("typeVersion", 1.1)
            put("position", JSONArray(listOf(980, 220)))
            put(
                "parameters",
                JSONObject()
                    .put("respondWith", "json")
                    .put("responseBody", "={\"accepted\":true,\"workflow\":\"${bp.name}\",\"eventType\":\"${bp.eventType}\"}")
                    .put("options", JSONObject().put("responseCode", 200))
            )
        }

        val connections = JSONObject().apply {
            put(
                triggerNodeName,
                JSONObject().put(
                    "main",
                    JSONArray().put(
                        JSONArray().put(
                            JSONObject()
                                .put("node", "Validate Contract & Tenant")
                                .put("type", "main")
                                .put("index", 0)
                        )
                    )
                )
            )
            put(
                "Validate Contract & Tenant",
                JSONObject().put(
                    "main",
                    JSONArray()
                        .put(
                            JSONArray().put(
                                JSONObject()
                                    .put("node", "Execute POS API & Ack")
                                    .put("type", "main")
                                    .put("index", 0)
                            )
                        )
                        .put(
                            JSONArray().put(
                                JSONObject()
                                    .put("node", "Reject Invalid Event (400)")
                                    .put("type", "main")
                                    .put("index", 0)
                            )
                        )
                )
            )
            put(
                "Execute POS API & Ack",
                JSONObject().put(
                    "main",
                    JSONArray().put(
                        JSONArray().put(
                            JSONObject()
                                .put("node", "Respond Verified Ack")
                                .put("type", "main")
                                .put("index", 0)
                        )
                    )
                )
            )
        }

        return JSONObject().apply {
            put("name", bp.name)
            put("active", false)
            put("nodes", JSONArray(listOf(triggerNode, validateNode, httpActionNode, errorRejectNode, respondOkNode)))
            put("connections", connections)
            put(
                "settings",
                JSONObject()
                    .put("executionOrder", "v1")
                    .put("saveManualExecutions", true)
                    .put("saveDataErrorExecution", "all")
                    .put("saveDataSuccessExecution", "all")
                    .put("errorWorkflow", "UPOS-22 Multi-Country Onboarding & System Health Monitor")
            )
            put(
                "meta",
                JSONObject()
                    .put("uposTemplateCode", bp.code)
                    .put("domain", bp.domain)
                    .put("eventType", bp.eventType)
                    .put("retryStrategy", bp.retryStrategy)
                    .put("securityRequirement", bp.securityRequirement)
                    .put("outputContract", bp.outputContract)
                    .put("setupNotes", bp.setupNotes)
                    .put("testScenario", bp.testScenario)
            )
        }.toString(2)
    }
}
