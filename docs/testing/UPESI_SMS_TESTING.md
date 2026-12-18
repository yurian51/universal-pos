# UPESI SMS Testing & Verification Guide

## 1. Backend Automated Tests (`universal_pos/backend/`)
Run TypeScript type-checking, unit/API integration tests, and dependency vulnerability audit:
```bash
npm --prefix universal_pos/backend test
npm --prefix universal_pos/backend run lint
npm --prefix universal_pos/backend audit --audit-level=high
```
Verified coverage in `universal_pos/backend/tests/`:
- **Validation, Parts & Vault (`validation.test.ts`):** Tanzania E.164 normalization, GSM-7 vs Unicode 5-part boundary limits, AES-256-GCM AAD encrypt/decrypt isolation across `businessId`, SSRF base-URL check, and sensitive token log redaction.
- **API Auth, RBAC & UPESI Flows (`app.test.ts`):** Unauthenticated `401`, missing `SMS_*` permission `403`, cross-tenant denial, encrypted `/connect`, idempotent `/send` replay on duplicate `reference`, `503 sending_paused` mapping, `402` insufficient credits handling, and non-persistence of OTP codes.

## 2. Android Unit & Robolectric Tests
Run Room KSP schema export and unit/Robolectric tests:
```bash
./gradlew :app:kspDebugKotlin --rerun-tasks
./gradlew :app:testDebugUnitTest
```
Verified coverage:
- `AppDatabaseMigrationTest.kt`: `MIGRATION_26_27` idempotency, creation of `sms_records`, `sms_templates`, `sms_automation_rules`, `sms_business_configs`, and unique `(businessId, reference)` rejection.
- `OfflineSaleSyncPolicyTest.kt`: `APP_DATABASE_VERSION == 27` and exported Room schema `27.json`.
- `SmsDomainAndOfflineQueueTest.kt`: Tanzania E.164 normalization, GSM-7/Unicode 5-part limits, template placeholder detection, least-privilege RBAC + `SMS_MANAGE_RESELLER` admin isolation, offline enqueue `LOCALLY_QUEUED` + duplicate `reference` idempotency, `MockWebServer` `503 sending_paused` backoff, `402` credit failure, `retryRecordPreservingReference()` vs `resendWithNewReference()`, and OTP retry blocking.

## 3. Production Live Smoke Checklist (Operator)
1. Deploy backend to Cloud Run with Secret Manager `APP_ENCRYPTION_KEY`.
2. Connect sandbox/live key in **SMS Center -> Connect UPESI** and confirm masked key + Sender IDs load.
3. Send one test SMS to a verified TZ number (`07XXXXXXXX`), then switch airplane mode ON, record a POS cash/credit sale, verify row appears in **History & Failed -> Queued**, reconnect network, and verify WorkManager drains to `SENT`/`DELIVERED`.
