# Universal POS — Repository Audit (2026-12-03)

Scope: Phase 0 "Repository Stabilization" audit as defined in the Master Development Prompt.
This document records what was verified in the repository, what could not be verified in the
audit environment, and what must happen before Phase 1 begins. It does not claim that any
feature is complete unless the evidence listed for it supports that claim.

## 1. Method and limits

Evidence was gathered by reading source, running the Node test suite, and running targeted
searches over the repository at `main` (commit `5b6d01e`). Local branches: only `main` exists
(`origin/main` is the only remote branch fetched). No feature branches are active.

Could not be run in the audit environment:

- Gradle / Android unit, Robolectric, and Lint suites (no JDK or Gradle installed).
- Flutter `analyze` and `flutter test` (no Flutter SDK installed).
- Firestore rules suite `firestore.test.js` (requires the Firebase emulator and Java 21).
- The emulator-backed tests inside `functions/` (skipped by design without the emulator).
- GitHub Actions run history (the GitHub integration is not connected to this project, so
  CI status is unverified).

Every test count quoted below comes from either a command run in this audit or a count of
files/annotations in the repository. Counts of tests that were not executed are not claims
that they pass.

## 2. Canonical production client

Verified evidence:

- The root Gradle project (`settings.gradle.kts` includes only `:app`) contains the production
  Android application: about 98,000 lines of Kotlin under `app/src/main`, 293 `.kt` files
  across the repository, and 437 `@Test` annotations across `app/src/test` and
  `app/src/androidTest`.
- `android-release.yml` and `build-apk.yml` build only the root Gradle `:app` module. Neither
  builds the Flutter app.
- `app/src/main/res/values/firebase_applet_config.xml` sets the Firestore database ID used at
  runtime to `ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605`. This matches
  `firebase.json`.
- The Flutter application (`universal_pos/`) is about 3,100 lines of Dart with 9 `test(` /
  `testWidgets(` cases. It uses its own SQLite (`sqflite`) store, its own RBAC enum and its own
  transaction engine. It is not built by any release workflow. The `quality.yml` workflow runs
  `flutter analyze` and `flutter test tests` on it, but CI status could not be verified.
- `universal_pos/android/` is a separate Gradle module (about 500 lines, Room database version 1)
  that is not included in `settings.gradle.kts`. It is orphaned.

Conclusion: **the native Android app at the repository root is the only client with release
evidence.** The Flutter app is a parallel implementation of the same domain logic and must be
either retired or formally designated as a second client with a shared contract. This decision
is required before Phase 1 (see Section 8).

## 3. Verification matrix

| Check | Result | Evidence |
|---|---|---|
| Server-side checkout and promo unit logic (`functions/`) | **PASS: 20 / 20 executed, 0 failed, 3 skipped** | `cd functions && node --test` (emulator-only cases skipped) |
| Emulator-backed sale commit, concurrency, idempotency | **NOT VERIFIED** | Skipped in functions suite; requires emulator |
| Firestore rules suite (`firestore.test.js`, 2,801 lines) | **NOT VERIFIED** | Requires emulator + Java 21 |
| Android unit / Robolectric suites (437 test annotations) | **NOT VERIFIED** | Requires Gradle + JDK 17 |
| Flutter analyze/tests (9 test cases) | **NOT VERIFIED** | Requires Flutter SDK |
| Secret scan | Partial: no live API keys found in source; test fixtures contain synthetic `sk_live_` strings only | Grep over repository. Gitleaks CI status not verified |
| Room schema version | **Version 16** in `AppDatabase.kt` (`APP_DATABASE_VERSION = 16`) | Source |

Note on claims in existing documents: `docs/ARCHITECTURE_AUDIT.md` reports "74 / 74 PASSED"
and a successful compile. Those results could not be reproduced in this environment and should
be treated as historical until the CI run is linked. `docs/ARCHITECTURE.md` and
`docs/ADR_001_HYBRID_ARCHITECTURE.md` describe Room `v3`; the code is at `v16`.

## 4. Feature classification

Classification follows the six categories in the master prompt. Where a row is "not reviewed",
the audit did not inspect it deeply enough to classify it, and it is listed as remaining work.

| Area | Classification | Evidence and gap |
|---|---|---|
| Server-side checkout (`previewCheckout`, `completeCashSale`) | IMPLEMENTED BUT INCOMPLETE | 5 callable functions; unit tests pass; emulator tests for stock concurrency and idempotent retry are skipped |
| Promo codes (`reservePromoUse` / `releasePromoUse`) | IMPLEMENTED BUT INCOMPLETE | Unit tests pass; concurrent-use emulator tests skipped |
| Tenant isolation in Firestore rules | IMPLEMENTED WITH BUGS | Membership checks are present across 57 `match` blocks, but see S1 and S2 |
| Immutable stock movements | COMPLETE AND VERIFIED (rule-level) | `stock_movements` has `allow update, delete: if false;` (rules file). Not verified by running the rules suite |
| Roles and permissions (RBAC) | IMPLEMENTED WITH BUGS | Three divergent role models (see D2); see S3 and S4 |
| Team lifecycle: invite, accept, expire, resend, suspend, reactivate, remove, last-owner guard | NOT IMPLEMENTED | No invitation, suspension, or removal flow found in Kotlin, rules, or functions. The only "invite" references are CRM supplier invite links |
| Subscription entitlement service | NOT IMPLEMENTED | No entitlement code found |
| Products vs services as separate domains | IMPLEMENTED BUT INCOMPLETE | `ServiceOrderEntity`, `ServiceOrderEngine` and `Product` are distinct types |
| Double-entry accounting | IMPLEMENTED BUT INCOMPLETE | `FinancialYearClosingEngine` and `FinancialYearClosingEngineTest` exist; `AccountingEngine` is referenced by the repositories. Period locks and closing journals not verified |
| Local encrypted backup | IMPLEMENTED BUT INCOMPLETE | `PortableBackupArchive` uses AES-GCM, `AndroidKeystoreVault` uses AndroidKeyStore, unit tests exist. Restore-validation and preview not verified |
| Google Drive backup (OAuth) | NOT IMPLEMENTED | No Drive scope or client found |
| Firebase/Google Cloud managed backup | NOT IMPLEMENTED | Not found |
| Offline outbox and event bus | IMPLEMENTED BUT INCOMPLETE | `LocalEventBus`, `EventDao`, outbox and dead-letter/conflict references exist. Last-write-wins protections for financial records not verified |
| Purchases / procurement | IMPLEMENTED BUT INCOMPLETE | `PurchaseOrder` model exists. No approval workflow or supplier-quotation flow found |
| CRM (customers, suppliers) | IMPLEMENTED BUT INCOMPLETE | `CrmSupplyScreen`, supplier invite tokens. Loyalty, credit limits and follow-ups not verified |
| Online store | UI ONLY / PLACEHOLDER (pending review) | `OnlineStoreScreen.kt` (419 lines) and no e-commerce backend found. Not inspected further |
| Quality management (QHSE) | UI ONLY / PLACEHOLDER (pending review) | `QhseCenterScreen.kt` (514 lines). No inspection, defect or CAPA domain model found |
| Manufacturing / BOM / work orders | NOT IMPLEMENTED | BOM is mentioned in `BusinessDnaEngine` and `EngineRepository`, but there is no BOM, routing or work-order model |
| HR, payroll, attendance, employee records | NOT IMPLEMENTED | No domain classes found |
| Assets, fleet, project management | NOT IMPLEMENTED | No domain classes found |
| Tanzania payment rails (M-Pesa, Airtel Money, Mixx by Yas) | IMPLEMENTED BUT INCOMPLETE (adapters only) | `PaymentAdapter` returns `PENDING_VERIFICATION` / `RECONCILIATION_REQUIRED`. No live provider integration and no verified signed-callback handling |
| TRA / EFD fiscal | IMPLEMENTED BUT INCOMPLETE | `TraFiscalEngine` reports `NOT_CONFIGURED` for unconfigured receipts, which is honest. No certified device integration |
| AI assistant (`AiOrchestrator`) | IMPLEMENTED BUT INCOMPLETE | Deterministic fallback and structured output exist. Figure traceability to ledger periods not verified |
| Universal Command (platform admin) | IMPLEMENTED WITH BUGS | `PlatformAdminScreen` and `PlatformAdminFirestore` exist, backed by the hardcoded allowlist in S1. Other command-center capabilities (feature flags, incidents, storage) were not reviewed. |
| Printing, barcode scanning | IMPLEMENTED BUT INCOMPLETE | Bluetooth/USB and CameraX code present. Hardware behaviour not verifiable here |
| Multi-business membership and switching | IMPLEMENTED BUT INCOMPLETE | `listMyBusinessIds` callable and membership checks exist. Live membership check in Firestore has an emulator test that is skipped |

Not reviewed in this pass and must be inspected in Phase 0 follow-up: notifications, document
numbering conflicts across Kotlin and Flutter, sync conflict resolution, Pigeon bridge
contracts, `services/ai-data-analyst`, `print-studio`, `infra/postgres` DDL, `infra/n8n`
workflows, and Firebase Auth provider configuration.

## 5. Security findings

Severity is the audit's assessment of the code as written. Items marked "confirm" depend on
Firebase console settings that are not visible in the repository.

**S1 — High: platform administrator access is hardcoded and over-broad.**
`firestore.rules` defines `isPlatformAdmin()` as membership in a literal allowlist of two email
addresses. The function is referenced 58 times. Many business-scoped `allow list` and
`allow get` rules include `isPlatformAdmin() ||`, which gives those two identities read access
to operational subcollections such as sales-related, stock and staff data across all businesses.
This conflicts with the master prompt's requirement that platform administrators must not
automatically inherit unrestricted access to merchant data.
Additionally, the check reads `request.auth.token.email` without requiring
`request.auth.token.email_verified == true`. `email_verified` appears only once in the rules
file. Confirm in the Firebase console whether unverified email/password accounts can be created.
If they can, anyone can register one of the allowlisted addresses and obtain these rights.

**S2 — High: no last-owner protection and no membership lifecycle.**
No code path removes, suspends or demotes a business member with a last-owner check. The rules
allow membership array changes gated by business-level checks, but the master prompt's
"protect the last business owner from accidental removal" invariant is not enforced anywhere
that was found.

**S3 — Medium: platform role inside the business role enum.**
`PosRole.PLATFORM_SUPER_ADMIN` is one of the business-level `PosRole` values. Platform
administration must be a separate identity domain. Any code that accepts a `PosRole` from a
business membership can therefore carry a platform role.

**S4 — Medium: role preset mapping may over-grant.**
`CoreRolePreset.fromPosRole` maps `GENERAL_MANAGER`, `MANAGER` and `BRANCH_MANAGER` to the
`ADMIN` preset, whose description is "Full workspace, billing, inventory, finance, tax, users &
backup control". If presets are used to grant permissions, a branch manager receives
company-wide administration. Enforcement path not verified.

**S5 — Medium: RBAC is duplicated and can drift.**
The Kotlin `PosRole` enum has 16 values. The Flutter `PosRole` has 10 values and its own
`PosPermission` enum with 12 values. The documentation describes 14 roles and 20 permissions.
Permission evaluation must be server-side, and the Kotlin client's checks are advisory only.

**S6 — Low: documentation claims are stale and unverifiable.**
Historical audit numbers (74/74 tests, successful compile) cannot be reproduced here. See
Section 3.

## 6. Duplication and obsolete code

- **D1. Two clients with parallel domain logic.** The Flutter app duplicates RBAC, document
  numbering, transaction engine and local storage that exist in the Kotlin app. There are two
  local stores: Room (Kotlin, version 16) and SQLite via `sqflite` (Flutter).
- **D2. Three role models.** Kotlin `PosRole` (16), Flutter `PosRole` (10), and the 14-role
  description in docs. See S5.
- **D3. Orphaned Gradle module.** `universal_pos/android/` (Room v1, about 500 lines) is not in
  `settings.gradle.kts`.
- **D4. Stale architecture documents.** `ARCHITECTURE.md` and the ADR describe Room v3, and
  `ARCHITECTURE_AUDIT.md` describes v5. Actual version is v16.
- **D5. Three Firestore database IDs in the repository.** `d0ae9c0b` is the live ID: it appears in
  `firebase.json`, `functions/index.js`, the Android config `firebase_applet_config.xml` and
  `FirestoreEmulatorTestBase.kt`. `d4177dc6` and `faa3f273` appear only in
  `ADR_001_HYBRID_ARCHITECTURE.md`, `ARCHITECTURE_AUDIT.md` and `ACCEPTANCE_AND_DEPLOYMENT.md`
  and should be corrected.
- **D6. Missing referenced documents.** The master prompt refers to
  `docs/UNIVERSAL_ERP_MASTER_ARCHITECTURE.md`, which does not exist in the repository. The
  nearest equivalent is `docs/UNIVERSAL_POS_12_MODULE_ARCHITECTURE.md`. This audit document is
  the requested `UNIVERSAL_POS_REPOSITORY_AUDIT_2026-12-03.md`.
- **D7. Companion backend is blueprint-only.** `universal_pos/backend/src/transactionSyncService.ts`
  and `infra/` (PostgreSQL DDL, OpenAPI, n8n workflows) are not deployed. The ADR says they are
  "Blueprint Only". They are not a second writable source of truth and should stay marked as such.
- **D8. Duplicate Firebase functions surface.** `functions/` is the only deployed callable
  surface found. No duplicate callable implementations were found in the audited code.

## 7. Requirements status against the master prompt

| Requirement | Status |
|---|---|
| Phase 0: audit all branches | Done for `main` only; no active feature branches exist in the repository |
| Phase 0: identify canonical production client | Done: root Android app (Section 2). Decision on Flutter pending |
| Phase 0: fix existing CI failures | **Not done.** CI run status could not be read. Local Node tests pass |
| Phase 0: reconcile Kotlin and Flutter contracts | **Not done.** Decision pending |
| Phase 0: reconcile RBAC | **Not done.** See S3–S5 |
| Phase 0: verify tenant isolation | **Partially done.** Rules reviewed; emulator suite not run. See S1, S2 |
| Phase 0: verify database migrations | **Not done.** Room v16 migrations not reviewed; migration tests not run |
| Phase 0: review Firebase configuration | **Partially done.** Database ID consistent. Auth provider settings not visible |
| Phase 1 onward | Not started. See Section 8 |

## 8. Required decisions and next steps

Decisions required from the product owner before code changes that affect architecture:

1. **Canonical client.** Confirm the Kotlin Android app is the production client. Decide whether
   the Flutter app is retired, frozen, or kept as a second client with a generated shared
   contract. This determines whether the Flutter duplicate of RBAC and transaction logic is
   deleted or migrated.
2. **Platform administration model.** Confirm that platform administrators should be a separate
   identity set (for example, Firebase custom claims set by a server-side admin process) with
   no default read access to merchant subcollections, and that support access should be
   time-limited and audited.

Recommended immediate actions, in order, once the decisions above are made:

1. Fix S1: require `email_verified` and move the admin allowlist out of the rules into a
   custom-claim model. Remove default merchant-data reads from platform admin. Update
   `firestore.test.js` to assert denial, and run it in the emulator. Do not weaken existing tests.
2. Fix S2: implement a server-side membership-removal and role-change callable that refuses to
   remove or demote the last active owner, with an emulator test.
3. Fix S3 and S4: remove `PLATFORM_SUPER_ADMIN` from `PosRole`, and map branch-level roles to a
   narrower preset with permission tests.
4. Get CI green: run `gradle :app:testDebugUnitTest` and `flutter test tests` on the branch and
   record results here.
5. Correct the stale documents (D4, D5, D6) so future audits start from accurate facts.

Phases 2 to 7 of the master prompt (business operations, backup, advanced ERP, Universal
Command, ecosystem, scale) remain not started. The ERP domains listed as NOT IMPLEMENTED in
Section 4 require new domain models, schemas, rules and tests; they cannot be claimed complete
from the current code.

## 9. Final engineering report (this cycle)

**Repository changes:** This document added at `docs/UNIVERSAL_POS_REPOSITORY_AUDIT_2026-12-03.md`.
No application code, rules, migrations or configuration were changed.

**Database migrations:** None.

**API changes:** None.

**Tests executed:** `functions/` Node suite: 23 cases, 20 passed, 0 failed, 3 skipped
(emulator-only).

**Tests not executed:** Gradle/Android suites, Flutter suites, Firestore rules suite, and CI
history (see Section 1).

**Deployment:** No deployment changes. Required before any Phase 1 deployment: confirm the
Firebase Auth email verification setting (S1).

**Security risks:** S1 (high), S2 (high), S3–S5 (medium). See Section 5.

**Data integrity risks:** No last-owner guard (S2). Duplicate local stores in Kotlin and Flutter
(D1) can diverge for offline sales.

**Performance risks:** Not assessed in this pass.

**Compatibility risks:** Room migrations through v16 not verified. Two Firestore IDs appear in
docs; only `d0ae9c0b` is live (D5).
