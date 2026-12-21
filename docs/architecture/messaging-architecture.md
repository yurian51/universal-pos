# Messaging & SMS Commercial Subsystem Architecture

## Current Verified State
- **Local Domain & Offline Queue (`IMPLEMENTED_AND_VERIFIED`):** `SmsRepository.kt`, `SmsTemplateEngine`, `+255` phone normalization, GSM-7/Unicode 5-part limits, idempotent reference checks, 3-retry cap on retryable errors, OTP unknown-status resend guard (`SmsDomainAndOfflineQueueTest` **7/7 PASSED**).
- **Gateway Client (`REQUIRES_INTEGRATION`):** `UpesiSmsGatewayClient.kt` connects over HTTPS to a server-side Cloud Run gateway (zero API keys bundled in APK).
- **Firestore SMS Rules & Dedicated Permissions:** Externally removed (`HAS_SMS_RULES = False`, `PosPermission.SMS_*` removed); UI currently maps to `USE_COMMAND_CENTER` / `MANAGE_SETTINGS`.

## Target Commercial SMS Reseller Architecture (NOT YET IMPLEMENTED)
Configurable pricing example (never hardcoded): **Wholesale cost TZS 17/SMS → Tenant price TZS 20 or TZS 23/SMS**.
- **Required Components:** Platform master wallet, tenant credit wallets, reseller markup ledger (double-entry atomic debit on reserve, refund on definitive provider failure), hybrid reminder scheduling, tenant-level bulk SMS approval, combined customer debt reminders, hybrid EN/SW language, configurable support footer, long-message handling options.
- **Hard Regulatory Blockers (Before Commercial Resale):**
  1. Written reseller authorization from **UpesiSMS** allowing traffic resale/white-labeling.
  2. Verification of **TCRA Application Services Licensing** obligations (including review of TCRA's Dec 11, 2026 Public Notice).
  3. **TCRA + MNO Sender ID** registration for every alphanumeric Sender ID.
  4. **PDPA** explicit opt-in consent before promotional/marketing broadcasts.
