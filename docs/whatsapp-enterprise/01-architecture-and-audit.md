# Universal POS — WhatsApp Business Cloud API Architecture & System Audit

## 1. Existing System Audit
- **Project:** Universal POS (`space.altavox.universalpos`) — Kotlin, Jetpack Compose, Material 3, Hilt, Coroutines/Flow, Room `APP_DATABASE_VERSION = 32` (zero destructive migrations).
- **Existing Firebase Project:** `space-altavox-universalp-c28ef`
- **Firestore Database ID:** `ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605` (configured in `firebase.json` and `functions/index.js`).
- **Existing Messaging Subsystem Preserved:** The SMS subsystem (`domain/sms/*`, `data/sms/*`, `ui/screens/sms/*`, `SMS_CENTER`) remains intact and untouched. WhatsApp runs alongside SMS as a parallel, shared-discipline messaging channel.
- **Secret Boundary (CRITICAL):** Root `.env.example` is ingested by the Android Secrets Gradle Plugin (`app/build.gradle.kts:82-88`) into `BuildConfig`. All Meta credentials therefore live **exclusively** in `functions/.env.example` and Cloud Functions runtime `process.env` — never in the Android APK or root `.env.example`.

## 2. Dual-Mode Multi-Tenant Architecture
Every tenant (`businessId`) operates under one of three routing policies via `resolveWhatsAppRoute` (`functions/whatsapp-core.js`) and `WhatsAppEnterpriseEngine.resolveRoute` (`domain/whatsapp/WhatsAppEnterpriseEngine.kt`):

| Policy | Behavior |
|---|---|
| `TENANT_FIRST` (default) | Uses tenant-owned WABA/Phone Number ID when `status == CONNECTED` and configured; otherwise falls back to platform-owned credentials if tenant has sufficient wallet credits. |
| `TENANT_ONLY` | Dispatches strictly via tenant-owned WABA; returns `NEEDS_CONFIGURATION` if missing/disconnected. |
| `PLATFORM_ONLY` | Dispatches strictly via platform-owned WABA; requires verified wallet credits before send. |

## 3. Code Modules Added / Extended
- **Server-Side Cloud Functions (`functions/`):**
  - `functions/.env.example` — Server-only secret placeholders (`WHATSAPP_API_VERSION=v22.0`, `WHATSAPP_WABA_ID`, `WHATSAPP_PHONE_NUMBER_ID`, `WHATSAPP_ACCESS_TOKEN`, `WHATSAPP_APP_ID`, `WHATSAPP_APP_SECRET`, `WHATSAPP_WEBHOOK_VERIFY_TOKEN`).
  - `functions/whatsapp-core.js` — Dependency-free core logic: E.164 normalization (TZ/international), credential masking, Graph URL host pinning (`https://graph.facebook.com/<vX.Y>/<digits>/messages`), dual-mode routing, template + direct/media/location payload builders, constant-time webhook challenge and HMAC-SHA256 signature verification, forward-only lifecycle guards, webhook event normalization & deduplication, consent-aware retry planning (max 3), configurable usage pricing math, and `X-Correlation-Id` dispatch.
  - `functions/whatsapp.js` — Mounted in `functions/index.js`: `getWhatsAppConfigStatus`, `sendWhatsAppTemplateMessage`, `sendWhatsAppDirectMessage`, and `whatsappMetaWebhook` (`onRequest` GET verification + POST HMAC-verified ingestion).
  - `functions/whatsapp.test.js` — Node built-in test runner suite covering routing, payloads, security, retries, billing, and token masking.
- **Android Client (`app/src/main/java/space/altavox/`):**
  - `domain/whatsapp/WhatsAppModels.kt` — Enums & models for dual-mode accounts, templates, consent, pricing rules, immutable ledger entries, billing outcomes, campaigns, analytics, and lifecycle records.
  - `domain/whatsapp/WhatsAppEnterpriseEngine.kt` — Pure offline-first engine enforcing E.164 normalization, masking, dual-mode routing, template approval/variable checks, PDPA consent & cross-tenant isolation guards, hybrid EN/SW debt summary formatting, forward-only lifecycle transitions, idempotent wallet deduction ledger, campaign recipient validation/deduplication/costing, and real analytics aggregation.
  - `data/remote/WhatsAppCloudClient.kt` — Authenticated Cloud Functions client returning dual-mode masked status (`mode`, `webhookConfigured`, `maskedPhoneNumberId`, `maskedToken`) and supporting `sendTemplateMessage` + `sendDirectTextMessage`.
  - `ui/screens/whatsapp/WhatsAppEnterpriseHubScreen.kt` — Native Material 3 bilingual (EN/SW) hub panel with 6 tabs (`Connect`, `Templates`, `Inbox`, `Auto`, `Campaigns`, `Wallet`), honest empty states, zero hardcoded hex, and `testTag`s.
  - `ui/screens/v4p1/UniversalPos2Tab.kt` — Hosts `WhatsAppEnterpriseHubPanel` (dead legacy `WhatsAppCloudApiCard` removed).
  - `domain/enterprise/v4/CommandPluginComplianceEngines.kt` — Added `/whatsapp` slash shortcut routing to Tab 7 (`ENTERPRISE_V4_STUDIO`).

## 4. Target Firestore Collections
| Collection | Purpose |
|---|---|
| `businesses/{businessId}/messaging_audit_logs` | Dispatch & configuration audit trail (masked recipient, correlationId, no tokens). |
| `whatsappMessages` | Outbound/inbound message records with forward-only lifecycle state (`LOCAL_PENDING` → `SYNC_PENDING` → `QUEUED` → `ACCEPTED` → `SENT` → `DELIVERED` → `READ`, or terminal error states). |
| `whatsappWebhooks` | Deduplicated raw event markers keyed by SHA-256 `dedupKey`. |
| *(Planned Phase 2 server collections)* | `whatsappAccounts`, `whatsappTemplates`, `whatsappWallets`, `whatsappLedger`, `whatsappCampaigns`, `whatsappPricingRules`. |

## 5. REST / Callable API v1 Contract
- `getWhatsAppConfigStatus({ businessId })` → `{ status, mode, apiVersion, webhookConfigured, maskedPhoneNumberId, maskedToken }`
- `sendWhatsAppTemplateMessage({ businessId, recipientPhone, templateName, languageCode, headerParams?, bodyParams?, correlationId? })` → `{ status, messageId, recipientMasked, correlationId, mode }`
- `sendWhatsAppDirectMessage({ businessId, recipientPhone, type, text?, mediaUrl?, caption?, location?, correlationId? })` → `{ status, messageId, recipientMasked, correlationId, mode }`
- `GET /whatsappMetaWebhook?hub.mode=subscribe&hub.verify_token=...&hub.challenge=...` → `200 challenge` (or `403`)
- `POST /whatsappMetaWebhook` (`X-Hub-Signature-256: sha256=<hmac>`) → `200 OK` (or `401/403` on invalid signature)
