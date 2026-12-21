# Universal POS — WhatsApp Implementation Status & Setup Guide

## 1. Honest Status Matrix
| Capability | Status | Notes |
|---|---|---|
| Server-side dual-mode routing, URL pinning, masking, payload builders (`functions/whatsapp-core.js`) | **IMPLEMENTED & TESTED** | 8/8 Node unit tests pass via `node --test functions/whatsapp.test.js`. |
| HMAC-SHA256 webhook verification & challenge handshake (`whatsapp-core.js` / `whatsapp.js`) | **IMPLEMENTED & TESTED** | Constant-time checks verified in Node unit tests; `whatsapp.js` syntax-checked (`node --check`). |
| Cloud Functions callables & webhook handler (`functions/whatsapp.js`) | **IMPLEMENTED** | Syntax-checked. `functions/node_modules` (`firebase-admin`, `firebase-functions`) not installed in container; deployment required for live execution. |
| Android offline-first engine (`WhatsAppEnterpriseEngine.kt` + `WhatsAppModels.kt`) | **IMPLEMENTED & TESTED** | Verified via JUnit unit tests (`WhatsAppEnterpriseEngineTest`). |
| Android client & M3 bilingual UI (`WhatsAppCloudClient.kt`, `WhatsAppEnterpriseHubScreen.kt`) | **IMPLEMENTED** | Wired into `UniversalPos2Tab.kt` (Tab 7) and `/whatsapp` slash command. Dead legacy `WhatsAppCloudApiCard` removed. |
| Existing SMS subsystem (`SMS_CENTER`) | **IMPLEMENTED** | Preserved untouched alongside WhatsApp. |
| Live Meta Graph API message delivery & inbound webhooks | **CONFIGURATION REQUIRED / NOT VERIFIED LIVE** | Requires Meta Business App, WABA, Phone Number ID, System User token, App Secret, Verify Token, and Cloud Functions deploy. |
| Firestore security rules for new WhatsApp collections + emulator tests | **BLOCKED** | `@firebase/rules-unit-testing` and `functions/node_modules` are not installed in this environment. |
| Meta Embedded Signup (automated self-serve tenant WABA onboarding) | **NOT IMPLEMENTED** | Phase 2 feature requiring Meta Tech Provider approval and server OAuth callback. |
| Automated Meta template submission/sync & live campaign worker | **NOT IMPLEMENTED** | Client validation/UI and server template dispatch exist; scheduled bulk queue worker & Graph template-management sync remain Phase 2. |

## 2. Owner Configuration Required (Before Live Go-Live)
1. **Meta for Developers:** Create or open the Business App, add the WhatsApp product, create a permanent System User access token (`whatsapp_business_messaging`, `whatsapp_business_management`), and record:
   - `WHATSAPP_API_VERSION=v22.0`
   - `WHATSAPP_WABA_ID`
   - `WHATSAPP_PHONE_NUMBER_ID`
   - `WHATSAPP_ACCESS_TOKEN`
   - `WHATSAPP_APP_ID`
   - `WHATSAPP_APP_SECRET`
   - `WHATSAPP_WEBHOOK_VERIFY_TOKEN` (high-entropy random string)
2. **Firebase Secrets / Cloud Functions Config:** Store all variables above in Firebase Secret Manager or `functions/.env` (never in root `.env.example` or Android source).
3. **Install & Deploy Functions:**
   - Run `npm install` inside `functions/`.
   - Deploy `firebase deploy --only functions` against project `space-altavox-universalp-c28ef`.
4. **Subscribe Meta Webhook:**
   - Point the Meta Webhook Callback URL to the deployed `whatsappMetaWebhook` HTTPS endpoint.
   - Enter the exact `WHATSAPP_WEBHOOK_VERIFY_TOKEN`.
   - Subscribe to `messages` and `message_template_status_updates`.
5. **Approve Templates & Pricing:**
   - Submit required templates (`pos_receipt_tz_v1`, `payment_confirmation_tz_v1`, `debt_reminder_tz_v1`, `debt_summary_tz_v1`, `order_ready_tz_v1`, `low_stock_alert_tz_v1`, `daily_summary_tz_v1`) in Meta WhatsApp Manager.
   - Configure tenant pricing rules (provider cost vs selling price per conversation/message category) and fund tenant wallets before enabling `PLATFORM_ONLY` / fallback mode.
6. **Firestore Rules & Verification:**
   - Add least-privilege Firestore rules for `whatsappMessages`, `whatsappWebhooks`, and upcoming billing/campaign collections, then verify with `@firebase/rules-unit-testing`.
   - Run end-to-end live test send to a verified Meta test number and confirm `SENT` → `DELIVERED` → `READ` webhook progression.
