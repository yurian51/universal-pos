package space.altavox.domain.engines

import space.altavox.domain.model.IntegrationConnection
import space.altavox.domain.model.MarketplaceAppSpec

/**
 * Engine 10: Universal POS Marketplace.
 * Honest curated integration & extension catalog. External gateways explicitly declare
 * CATALOG_ONLY / CONFIGURED / SANDBOX_TESTED states and never claim live payment settlement
 * or live government tax-authority submission unless a real server connector is configured.
 */
object MarketplaceCatalogEngine {

    val catalog: List<MarketplaceAppSpec> = listOf(
        MarketplaceAppSpec(
            appKey = "mpesa_daraja",
            name = "M-Pesa Business Till / STK",
            category = "PAYMENTS",
            shortDescription = "STK Push & C2B reconciliation hooks via tenant Daraja webhook endpoint.",
            requiredScopes = listOf("payments.initiate", "payments.reconcile"),
            requiresWebhookSecret = true,
            disclaimerNote = "Requires tenant merchant credentials & HTTPS callback URL. Offline/unverified payments stay PENDING_VERIFICATION."
        ),
        MarketplaceAppSpec(
            appKey = "airtel_mixx_collect",
            name = "Airtel Money & Mixx by Yas",
            category = "PAYMENTS",
            shortDescription = "Mobile money collection & transaction reference verification bridge.",
            requiredScopes = listOf("payments.reconcile", "sales.read"),
            requiresWebhookSecret = true,
            disclaimerNote = "Catalog connector; configure tenant gateway endpoint for automated callback reconciliation."
        ),
        MarketplaceAppSpec(
            appKey = "vfd_fiscal_bridge",
            name = "Tax Authority VFD / EFD Bridge",
            category = "REPORTING",
            shortDescription = "Fiscal receipt signing & daily Z-report payload formatter.",
            requiredScopes = listOf("sales.read", "tax.export"),
            requiresWebhookSecret = true,
            disclaimerNote = "Formats receipts & Z-reports locally; direct live submission requires an authorized tenant fiscal middleware URL."
        ),
        MarketplaceAppSpec(
            appKey = "accounting_xero_qb",
            name = "QuickBooks & Xero Journal Sync",
            category = "ACCOUNTING",
            shortDescription = "Double-entry General Ledger CSV & webhook journal export.",
            requiredScopes = listOf("ledger.read", "expenses.read"),
            requiresWebhookSecret = false,
            disclaimerNote = "Generates balanced double-entry journal exports and webhook payloads."
        ),
        MarketplaceAppSpec(
            appKey = "ecommerce_storefront",
            name = "WooCommerce / Shopify Stock Bridge",
            category = "ECOMMERCE",
            shortDescription = "Two-way SKU stock availability & QR catalog verification feed.",
            requiredScopes = listOf("inventory.read", "inventory.write"),
            requiresWebhookSecret = true,
            disclaimerNote = "Configure storefront webhook URL to dispatch stock delta notifications."
        ),
        MarketplaceAppSpec(
            appKey = "delivery_dispatch",
            name = "Last-Mile Delivery Dispatch",
            category = "DELIVERY",
            shortDescription = "Send delivery manifests & driver tracking webhooks upon POS order completion.",
            requiredScopes = listOf("sales.read", "customers.read"),
            requiresWebhookSecret = true,
            disclaimerNote = "Dispatches JSON order webhooks when configured with a logistics endpoint."
        )
    )

    fun maskApiKey(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.length <= 6) "****${trimmed.takeLast(2)}" else "${trimmed.take(3)}****${trimmed.takeLast(4)}"
    }

    fun buildSandboxTestPayload(spec: MarketplaceAppSpec, businessId: String, connection: IntegrationConnection?): String {
        return """
            {
              "event": "marketplace.sandbox.ping",
              "appKey": "${spec.appKey}",
              "businessId": "$businessId",
              "webhookTarget": "${connection?.webhookUrl ?: "unconfigured"}",
              "scopes": ${spec.requiredScopes.joinToString(prefix = "[\"", postfix = "\"]", separator = "\", \"")},
              "authoritativeFinancialSettlement": false
            }
        """.trimIndent()
    }
}
