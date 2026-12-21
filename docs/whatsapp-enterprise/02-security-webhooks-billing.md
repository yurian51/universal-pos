# Universal POS — WhatsApp Security, Webhooks, Billing & Observability

## 1. Credential Protection & Secret Isolation
- **No secrets in Android APK:** Meta credentials (`WHATSAPP_ACCESS_TOKEN`, `WHATSAPP_APP_SECRET`, `WHATSAPP_WEBHOOK_VERIFY_TOKEN`) are strictly server-side (`functions/.env.example` / Firebase Secret Manager / Cloud Functions `process.env`).
- **Masked status only:** Both `functions/whatsapp-core.js` (`maskSecret`, `maskPhone`) and `WhatsAppEnterpriseEngine` ensure API responses and UI panels never display full tokens, full Phone Number IDs, or unmasked recipient numbers in logs.
- **URL host pinning:** `buildGraphMessagesUrl` strictly restricts outbound calls to `https://graph.facebook.com/<vX.Y>/<digits>/messages` and rejects path traversal, arbitrary hosts, or malformed API versions.
- **Media URL restriction:** Direct media payloads (`image`, `document`, `video`, `audio`) require `https://` URLs.
- **Tenant isolation & RBAC:** Cloud Functions require Firebase Auth, active membership in `businessId`, and messaging permission. `WhatsAppEnterpriseEngine` enforces explicit cross-tenant access rejection and PDPA customer opt-in checks before campaign or automated debt sends.

## 2. Webhook Security & Integrity (`whatsappMetaWebhook`)
- **GET verification handshake:** Validates `hub.mode === "subscribe"` and compares `hub.verify_token` against `process.env.WHATSAPP_WEBHOOK_VERIFY_TOKEN` using `crypto.timingSafeEqual`.
- **POST authenticity check:** Verifies `X-Hub-Signature-256` HMAC-SHA256 digest computed over the raw request body using `process.env.WHATSAPP_APP_SECRET` and `crypto.timingSafeEqual`. Requests without a valid signature fail closed.
- **Deduplication:** Each normalized event computes a deterministic SHA-256 `dedupKey` recorded in `whatsappWebhooks` so Meta webhook retries never duplicate status transitions or billing events.
- **Forward-only lifecycle state machine:** `canTransitionLifecycle` blocks backward regressions (e.g., `READ` cannot revert to `SENT` or `DELIVERED`, and terminal errors cannot overwrite completed deliveries).

## 3. Immutable Wallet Billing Ledger
- **Configurable pricing only:** Zero hardcoded Meta message rates exist in source code. `calculateUsageCharge` (Node) and `WhatsAppPricingRule` (Kotlin) compute `providerCostMinor`, `tenantPriceMinor`, and gross spread strictly from configured minor-unit rates.
- **Idempotent deductions:** `WhatsAppEnterpriseEngine.applyUsageCharge` keys every debit by an idempotency/correlation key so retries or webhook replays never double-charge a tenant wallet.
- **Pre-send balance gate:** Platform-mode routing fails with `INSUFFICIENT_CREDITS` rather than dispatching unbacked billable traffic.
- **Consent-aware retries:** `planWhatsAppRetry` caps transient retries at 3 attempts with exponential backoff and halts immediately when `consentActive === false` or on permanent Meta errors.

## 4. Observability & Alerts
- Every outbound dispatch attaches `X-Correlation-Id` and records masked metadata in `businesses/{businessId}/messaging_audit_logs`.
- Live operational metrics (delivery rate, failure breakdown, latency p95, wallet burn rate, webhook signature rejection count) require Cloud Functions deployment and Cloud Monitoring alerts connected to the production Firebase project.
