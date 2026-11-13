# Security, Privacy & Recovery Guide

## 1. Authentication & App Check
- **Identity Provider**: Google Sign-In via Android Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) federated to Firebase Auth. Legacy anonymous and email/password authentication flows are disallowed in application code.
- **Firebase App Check**: Initialized in `MainActivity.onCreate()` via `configureAppCheck(this, intent)` (`AppCheckInit.kt`) before Compose UI mounting or Firebase calls, protecting Firebase AI Logic endpoints (`PlayIntegrity`/`ReCaptchaEnterprise` in release, `DebugAppCheckProviderFactory` with `FIREBASE_APPCHECK_DEBUG_TOKEN` extra in debug).

## 2. Multi-Tenant & RBAC Authorization
- All tenant subcollections under `businesses/{businessId}` require `businessId`, `ownerId`, and `memberUids` membership (`whereArrayContains("memberUids", uid)`).
- Staff roles (14 enterprise roles) and 20 granular `PosPermission` flags are enforced both in UI/ViewModel (`PosUiState.hasPermission`) and server-side in `firestore.rules` (`hasPermission` / `hasAnyPermission`).
- Privilege escalation protection: non-owners cannot create or mutate `businesses/{id}/members/*` documents.

## 3. Immutable Financial & Compliance Records
- `journal_entries` enforce `totalDebitMinor > 0 && totalDebitMinor == totalCreditMinor && lines.size() >= 2` and forbid updates/deletes.
- `audit_logs`, `stock_movements`, `refunds`, and `expenses` reject all updates and deletes.
- Terminal `sales` (`REFUNDED`, `CANCELLED`) are write-locked against further edits or deletions.

## 4. Public QR Verification Privacy (Engine 06)
- `CommerceIdentityEngine.buildReceiptVerificationPayload` encodes only `UPOS|REC|<UPI>|<Receipt#>|<TotalMinor>|<Currency>|<SHA256_12>`. Customer names, phone numbers, and emails are intentionally excluded from public QR strings to protect PII.

## 5. Offline Recovery & Room Migration
- `PosLocalDatabase` uses explicit non-destructive `MIGRATION_2_3` so queued offline sales (`OfflineSaleQueueEntity`), parked carts (`ParkedCartEntity`), cached catalog SKUs, and `OutboxEventEntity` logs survive app upgrades without data loss.
- Replay uses deterministic document IDs derived from client `idempotencyKey` (`saleIdempotencyKey`) verified inside `db.runTransaction` (`tx.get(saleRef)`), preventing duplicate stock deduction or double revenue posting on flaky mobile networks.
