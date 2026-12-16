# Universal POS 2.0 — Prioritized Migration & Modernization Plan

- **Date:** 2026-12-16
- **Companion Audit:** `docs/UNIVERSAL_POS_2_0_BASELINE_AUDIT.md`
- **Guiding Principles:** Zero data loss, incremental strangler-fig refactoring (no big-bang rewrite), strict tenant isolation, never fabricate payments/fiscalization/verification results, preserve `applicationId = "space.altavox.universalpos"` and signing configs.

## Priority Roadmap (P0 – P4)

### P0 — Stabilization, Safety & CI Green (Partially Completed 2026-12-16)

| Task | Status | Target Files / Owner | Verification Gate |
| --- | --- | --- | --- |
| Stop debug APK workflow from clobbering `--latest` GitHub Release | Done | `.github/workflows/build-apk.yml` | Verify next `main` push creates prerelease only. |
| Unblock `npm ci` / `cache: npm` / `npm audit` when lockfiles are absent | Done | `.github/workflows/quality.yml`, `android-release.yml` | Next GitHub Actions run. |
| Resolve `apksigner` from SDK `build-tools` | Done | `.github/workflows/android-release.yml` | Next signed release build. |
| Fix failing `AltavoxPlatformTests` scroll-before-click & disable `failFast` | Done | `AltavoxPlatformTests.kt`, `app/build.gradle.kts` | `./gradlew :app:testDebugUnitTest`. |
| Exclude `firebase-appcheck-debug` from release builds | Done | `app/build.gradle.kts`, `AppCheckInit.kt`, `src/{debug,release}/.../AppCheckDebugProvider.kt` | Verify release compile & APK class check. |
| Enable Room schema export (`v22.json`) | Done | `app/build.gradle.kts`, `AppDatabase.kt` | Confirm `app/schemas/.../22.json` generated and committed. |
| Eagerly bind `RoomPaymentCallbackIdempotencyStore` | Done | `DatabaseModule.kt`, `BackgroundSyncService.kt` | `OfflineSaleSyncPolicyTest`. |
| Serialize `syncPendingOfflineSales` & remove hardcoded `managerPinOverrideAuthorized = true` | Done | `PosRepository.kt`, `OfflineSaleSyncPolicy.kt` | `OfflineSaleSyncPolicyTest` + full offline sync test. |
| Prevent `triggerImmediateSync` from cancelling in-flight syncs | Done | `BackgroundSyncService.kt` | `HiltAndDatabaseModuleTest`. |
| Align Cloud Functions default DB ID & honor `FIRESTORE_DATABASE_ID` | Done | `functions/platform-admin.js`, `functions/index.js` | Run `cd functions && npm test` on Node 22. |
| Generate and commit `package-lock.json` (root, `functions/`, `services/ai-data-analyst/`) | Pending (requires Node) | Repo root, `functions/`, `services/ai-data-analyst/` | `npm ci` + `npm audit` pass in CI. |
| Persist `FIRESTORE_DATABASE_ID` into Cloud Functions runtime deploy | Done (v1.2.0) | `.github/workflows/android-release.yml` | Writes temporary `functions/.env` from `vars.FIRESTORE_DATABASE_ID` before deploy and removes it on `EXIT`. |
| Update remaining stale DB ID references (`faa3f273-...`) | Done (v1.2.0) | `functions/scripts/migrate-manager-pin.js`, `FirestoreEmulatorTestBase.kt` | `grep` check outside `docs/` returns zero stale matches. |
| Re-run `firestore.test.js` and `functions` tests in CI | Pending (requires Node) | GitHub Actions `quality.yml` / `android-release.yml` | All Node & Firestore emulator tests green. |

### P1 — Data Integrity, Durability & Auth Hardening

1. **Persist `N8nAutomationRepository` Configuration Durably** — *Core configs Done (v1.2.0)*
   - Non-secret `connectionConfigs`, `paymentConfigsByTenant`, and onboarded country code now persist atomically via `AutomationConfigStore` (`n8n_config_<orgId>.json`) while secrets stay in `AndroidKeystoreVault`. Both files are deleted on local account wipe.
   - *Remaining:* move audit logs, workflow metadata, and approval records out of volatile `ConcurrentHashMap`s into Room/Firestore.
2. **Replace Unbounded `businesses/{id}/sales` Scan During Offline Sync** — *Done (v1.2.0)*
   - Added composite index on `sales` (`memberUids` `CONTAINS`, `receiptNumber` `DESCENDING`) in `firestore.indexes.json` and bounded `syncPendingOfflineSales` to the top 25 matching receipts via `OfflineSaleReceiptSequencer`, with `DocumentSequenceDao` fallback on `FAILED_PRECONDITION`.
   - *Note:* Deploy `firestore.indexes.json` via Firebase CLI / `android-release.yml` before heavy offline sync load; consider a server-side atomic counter document later if multi-terminal concurrent offline bursts exceed 25 unpadded receipts.
3. **Link Offline Cash Sales to Originating Cash Session & Explicit Offline Override Provenance** — *Session linkage Done (v1.2.0)*
   - Added `cashSessionId` to `OfflineSaleQueueEntity` in `MIGRATION_22_23` (exported `23.json`), preserved `origSession=` in sync notes, and passed `activeCashSessionId` on replay (which `completeSaleAtomic` only applies when the shift is still `OPEN`).
   - *Remaining:* add a dedicated variance/adjustment log for closed-shift offline sales and explicit `requiresManagerPinReview` provenance if offline PIN approval is introduced.
4. **Harden Staged Restore Package & App Check / Functions Enforcement** — *Staged restore encryption Done (v1.2.0)*
   - `pending-device-restore.pkg` now uses streaming AES-256-GCM envelope encryption (v2, per-package DEK wrapped via `AndroidKeystoreVault`, `ownerScope` AAD) with legacy v1 read compatibility.
   - *Remaining:* evaluate Play Integrity App Check for Play Store release builds, roll out `enforceAppCheck: true` on `functions/index.js` and `functions/platform-admin.js` callables after confirming token delivery on live builds, and add Firebase ID token / Cloud Run IAM auth before exposing `services/ai-data-analyst` beyond a private network.
5. **Multi-Staff Cloud Storage Paths** — *Pending*
   - Design a tenant-scoped Storage path (`/businesses/{businessId}/catalog/{productId}/{imageFile}`) backed by Cloud Functions signed upload URLs or custom claims (keeping legacy `/users/{uid}/...` readable for migration) so active cashiers/managers can manage shared catalog media safely.
6. **Align CI SDK & Flutter Checks** — *Partially Done (v1.2.0)*
   - Updated `.github/workflows/quality.yml` to run `flutter test test tests` and added unsigned `:app:compileReleaseKotlin` verification to `.github/workflows/android-release.yml` when release signing secrets are absent.
   - *Remaining:* update `.github/workflows/android-startup.yml:57` if needed to install `platforms;android-36.1` (matching `compileSdk 36.1`).

### P2 — Incremental Modularization (Strangler-Fig)

Do **not** create empty placeholder modules. Extract only cohesive, tested seams when actively modifying them, keeping `:app` green at every commit:

1. **Split `PosRepository.kt` (8,607 LOC) into focused repositories inside `:app` first:**
   - `SalesCheckoutRepository` (already started via `OfflineSaleSyncPolicy.kt`)
   - `OfflineSyncCoordinator` (unifying sales, expenses, debt payments, catalog images, and outbox draining under shared state & backoff)
   - `CustomerCreditRepository` (customer profiles, normalized phones, debt ledger, partial payments, reminders)
   - `CatalogRepository` & `InventoryTransferRepository`
   - `StaffRbacRepository` & `PlatformAdminRepository`
2. **Split `PosViewModel.kt` (5,470+ LOC) by feature screen:**
   - `CheckoutViewModel`, `DashboardViewModel`, `InventoryViewModel`, `CustomersViewModel`, `ReportsViewModel`, `SettingsViewModel`, `PlatformAdminViewModel`.
3. **Extract Pure JVM Modules Once Package Seams Are Clean:**
   - `:core:model` (domain DTOs, minor-unit money primitives, RBAC models)
   - `:core:finance` (`PosCalculator`, `AccountingEngine`, `TraFiscalEngine`, `PaymentAdapter`, `CustomerDebtEngine`)
   - `:core:security` (redaction, CSV/HTML escaping, pure validation)
   - `:core:database` (Room `AppDatabase`, entities, DAOs, migrations, exported schemas)
   - Dependency rule: `:feature:*` -> `:core:domain` / `:core:model` / `:core:ui`; never `:core:model` -> Android framework.

### P3 — Server-Authoritative Commerce & External Integrations

1. **Unify Checkout Authority**
   - Promote server-verified pricing/totals (`functions/complete-cash-sale.js` & `preview-checkout.js`) to cover multi-tender, discount, coupon, and credit sales when online, leaving client-side Firestore writes restricted to offline replay reconciliation or guarded server rules (which also shrinks `firestore.rules` well below the 256 KB compiled limit).
2. **Real Payment & Fiscal Integrations (Behind Backend Adapters)**
   - Keep merchant API secrets and signing certificates strictly server-side (never inside the APK).
   - Integrate M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, AzamPesa via backend webhook endpoints verifying provider HMAC/signatures and posting idempotent settlement updates.
   - Integrate TRA VFD / KRA eTIMS / URA EFRIS submission workers transitioning `PENDING_SUBMISSION -> FISCALIZED` only on verified authority signature/receipt code.
3. **PostgreSQL / OpenAPI Target Evaluation**
   - Decide explicitly (via ADR) whether Firestore remains the authoritative primary store for Universal POS 2.0 or whether an API server implementing `infra/openapi.yaml` + `infra/postgres/001..003` is funded and deployed. Avoid maintaining two divergent schemas without a single source of truth.

### P4 — Enterprise Scale, Verticals & Release Governance

1. **Configurable Industry Capabilities**
   - Consolidate existing vertical hooks (stationery/paper lots, pharmacy expiry/prescription ref, restaurant tables, service orders, retail/wholesale price tiers) behind a single tested `IndustryCapabilityProfile` registry with parity across Android and Flutter.
2. **Contract Testing & Branch Protection**
   - Require passing status checks on `main`: `quality.yml` (`secret-scan`, `firestore-rules`, `universal-command-api`, `flutter`, `ai-data-analyst`), `android-startup.yml`, and `android-release.yml` (`build_and_test` lint + unit tests + `compileReleaseKotlin`).
   - Protect `main` against force pushes and require at least one review plus zero unverified release tags.
3. **Observability & Performance Benchmarks**
   - Add startup, 10k-SKU search, and offline queue drain benchmarks to CI; track Room migration execution times and Firestore rule compiled size as part of PR checks.

## Immediate Next Execution Checklist (Outside This Container)

1. Sync this workspace to the GitHub repository (`yurian51/universal-pos`) on a dedicated branch (e.g., `chore/upos-2-0-p0-baseline-and-hardening`).
2. Run `npm install --package-lock-only` in root, `functions/`, and `services/ai-data-analyst/`, and commit the three `package-lock.json` files.
3. Run `npx firebase-tools emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"` and `(cd functions && npm test)`.
4. Verify GitHub Actions repository variable `FIRESTORE_DATABASE_ID` and secrets (`FIREBASE_SERVICE_ACCOUNT`, `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, `GOOGLE_SERVICES_JSON_BASE64`).
5. Confirm PR #43 / other open branches on GitHub are reconciled before starting P1.
