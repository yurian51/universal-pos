# UPESI SMS Security Model

## Zero-Secret Android Client Guarantee
- **No UPESI API key** is bundled in `BuildConfig`, `.env`, `google-services.json`, Room entities, `PosPreferencesStore` (DataStore), or Firestore client documents.
- **No device SMS permissions:** `AndroidManifest.xml` does **not** declare `SEND_SMS`, `READ_SMS`, `RECEIVE_SMS`, or `WRITE_SMS` (Google Play compliant).
- Every outbound request from `UpesiSmsGatewayClient` attaches a short-lived **Firebase Auth ID Token** (`Authorization: Bearer <idToken>`) over **HTTPS** (cleartext HTTP is rejected except `localhost`/`10.0.2.2` in debug builds).

## Cloud Run Server-Side Secret Vault
- **Per-Tenant Encryption:** User-supplied UPESI keys are encrypted at rest with **AES-256-GCM** using `APP_ENCRYPTION_KEY` (32-byte key from Google Secret Manager) bound with authenticated additional data (AAD) tied to the `businessId`.
- **Platform Fallback Key:** When `usePlatformManagedKey` is enabled, Cloud Run reads `UPESI_SMS_API_KEY` directly from Google Secret Manager environment injection.
- **Log Redaction:** Express middleware and logger helpers strip/redact `Authorization`, `x-api-key`, `apiKey`, `secretKey`, and `usms_*` tokens from structured logs.
- **SSRF Protection:** `UPESI_SMS_BASE_URL` is strictly validated against HTTPS and allowed UPESI hosts (`upesisms.com`), preventing internal metadata SSRF.
- **OTP Protection:** `POST /api/v1/sms/otp/send` never persists plaintext OTP codes or PINs in logs, Room, or Firestore; only `otp_id` and recipient reference metadata are returned.

## Firestore Rules & RBAC Isolation
- **Root Secrets Deny:** `/sms_server_secrets/{docId}` has `allow read, write: if false;` in `firestore.rules` (Admin SDK only).
- **Client Field Guard:** `/businesses/{businessId}/sms_configs/{docId}` explicitly rejects writes containing `apiKey`, `secretKey`, `apiKeyEncrypted`, or `encryptionKey`.
- **Granular `PosPermission` Matrix:**
  - `SMS_VIEW`, `SMS_SEND`, `SMS_SEND_BULK`, `SMS_MANAGE_TEMPLATES`, `SMS_VIEW_REPORTS`, `SMS_MANAGE_SETTINGS`, `SMS_MANAGE_SENDER_IDS`, `SMS_MANAGE_RESELLER`.
  - `SMS_MANAGE_RESELLER` is restricted strictly to `isPlatformAdmin == true` and excluded from `TENANT_ALL_PERMISSIONS` and business owner/staff assignment UI.
