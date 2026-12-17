# Universal POS — Full Repository Audit (2026-12-18)

**Repository:** `yurian51/universal-pos`  
**Audited base:** `main`  
**Base commit:** `e985030e05212ce7f4df38454e05797ebadbd227`  
**Latest commit message:** `feat: bump app version to 1.2.1 and add notification routing support`  
**Default branch:** `main`  
**Audit method:** GitHub repository metadata, recursive source tree, current README, architecture and audit documents, selected Kotlin/Gradle/Firestore files, recent commits, pull-request metadata, and GitHub Actions run metadata.  
**Important limitation:** This is a source and GitHub metadata audit. It is not a local checkout/build, live Firebase project inspection, production penetration test, or customer-data audit. Job-log downloads for the inspected failed workflow runs were unavailable (GitHub returned BlobNotFound), so exact CI failure causes are not asserted.

## 1. Executive assessment

Universal POS has grown into a broad business operating platform rather than a minimal checkout app. The repository contains substantial Kotlin/Jetpack Compose Android functionality, Room persistence, Firebase/Firestore integration, offline queues and workers, inventory, finance/accounting, customer debt workflows, stationery/paper management, service orders, reports/export, hardware integration, automation, AI/analytics, admin functions, and a secondary Flutter client.

The immediate engineering risk is not a shortage of modules. It is proving that all modules remain correct together: financial posting and reconciliation, tenant boundaries, offline replay, Room upgrades, image/media performance, Flutter/Kotlin contract parity, and a reproducible green release pipeline.

**Do not replace the app, rewrite the database, or remove modules as a shortcut. Stabilize and improve the existing implementation in vertical slices.**

## 2. Repository facts verified

- Public repository: `yurian51/universal-pos`.
- Default branch: `main`; audited HEAD: `e985030e05`.
- Recursive tree: 1,014 entries; tree response was not truncated.
- Declared Android app version in `app/build.gradle.kts`: `1.2.1`; application ID `space.altavox.universalpos`; min SDK 26; target SDK 36.
- Native Android runtime: Kotlin, Jetpack Compose, Hilt, Room, WorkManager, Firebase Auth/Firestore/Functions/Storage, Android Keystore, Coil and ML Kit dependencies.
- Current Room source: `APP_DATABASE_VERSION = 23`, `exportSchema = true`; checked-in schema folder currently exposes `23.json`.
- Secondary Flutter project exists under `universal_pos/`, with its own `pubspec.yaml`, Riverpod, sqflite and native bridge. It is not the root Gradle Android application module.
- Firestore rules and emulator test harness exist (`firestore.rules`, `firestore.test.js`).
- Companion service code exists under `functions/` and `services/ai-data-analyst/`.
- PostgreSQL/OpenAPI/Cloud Run assets are companion/reference infrastructure; their presence is not evidence that a production PostgreSQL backend is deployed or is the Android source of truth.
- Repository has a substantial Kotlin unit-test tree and a separate Flutter test/analyze pipeline.
- Recent main commits include database migration/stability work, image loader/catalog cache changes, app version bump, notification routing and broad POS/UI/report changes.

## 3. Release and CI state

The inspected latest main commit has failing workflow runs:

- Quality Gates run `50122037065`: failed.
  - Firestore security rules tests: failed.
  - Flutter analyze and test: failed.
  - Secret scan (Gitleaks): failed.
  - Universal Command API authorization tests: failed.
  - AI Data Analyst service: failed.
- Android Release & Auto-Deploy run `50122037055`: failed at `Build, Test and Package Android APK/AAB`; deploy/release job skipped.
- Build Debug APK run `50122037119`: failed.

A retry of failed jobs for Quality Gates run `50122037065` was accepted during this audit. The retry result must be checked before any claims about recovery.

**No root cause is assigned to these failures yet.** The GitHub job-log endpoint returned BlobNotFound in this inspection. Do not suppress a gate, weaken a test, skip a scanner, or declare a failure environmental until fresh logs or deterministic reproduction prove that.

## 4. Feature surface discovered

The source tree and repository docs show implementation surfaces for:

1. Authentication, business setup, business profile and tenant membership.
2. Branches, staff governance, roles, permissions and platform administration.
3. POS terminal, product search, cart, parked carts, checkout, discounts and partial payment.
4. Sales, invoices, quotations, receipts, returns/refunds and transaction history.
5. Products, catalog, barcode/QR, product import, stock thresholds and replenishment.
6. Suppliers, purchase/supply workflows, CRM and service orders.
7. Customer profiles, opening balances, receivables, debt ledger, follow-ups and reminders.
8. Expenses, cash drawer, payment records, accounting engines and financial reports.
9. Paper/stationery products, lots, movements, consumption, allocation, office usage and paper analytics.
10. Multi-branch stock movement and synchronization.
11. Printers, camera/barcode scanning, document/Excel/PDF/CSV export and invoice templates.
12. Backup/restore, Google Drive authorization/uploader, operational backups and entity workspace backups.
13. Offline sale/expense/debt-payment queues, sync workers, outbox, retries and payment callback idempotency.
14. Notifications, automation, optional n8n integration and event routing.
15. AI/BI, CSV analyst, business intelligence, business health, autopilot, digital twin and command center.
16. Online store, marketplace, localization and industry/business capability profiles.
17. Flutter client and Android native bridge.
18. Companion Cloud Functions, Firestore rules, AI Data Analyst service and PostgreSQL/OpenAPI reference assets.

This is a discovery inventory, not a statement that every lifecycle is production-complete.

## 5. Confirmed inconsistencies and risks

### P0 — CI release blocker
All five Quality Gates jobs and the inspected Android build/package job were failing on the audited main commit. Exact causes remain unverified until fresh logs are available.

### P0 — Financial and transaction integrity
The repository has dedicated accounting, payment, debt and offline-sync engines. Audit each user-visible workflow end-to-end, not only pure calculation helpers. Prove that every accepted sale, split/partial payment, debt payment, refund, return, expense and stock movement has a single durable identity, correct ledger impact and idempotent retry/recovery behavior.

### P0 — Tenant security and authorization
A prior security remediation PR (#31) is merged, and current Firestore rules include tenant membership and platform-admin controls. Continue adversarial testing across Firestore, Cloud Functions, Kotlin RBAC, Room DAOs, queued commands and Flutter. Never rely on hidden UI or client-only permission checks.

### P0 — Offline queue lifecycle
The code has offline queues, WorkManager and replay policies. Verify state transitions, tenant binding, auth changes, retries, idempotency, duplicate prevention, permanent errors, reconciliation UI and restart recovery. Offline acceptance must never be confused with remote settlement.

### P1 — Room schema history and migration proof
Current source is version 23 and exports schema. The checked-in schema directory exposed 23.json only. A contiguous migration list test and selected migration tests do not prove every supported historic database can upgrade with all existing data intact. Add historical snapshots and representative end-to-end migration fixtures for supported upgrade paths.

### P1 — CI reproducibility
The Quality workflow runs Flutter, Firestore emulator, Gitleaks, Cloud/AI service and authorization tests. Make every failure produce actionable logs/artifacts. Keep all checks mandatory until root causes are fixed; do not make pipelines green by removing checks.

### P1 — Kotlin/Flutter contract parity
The two clients have separate code and persistence stacks. Establish which client is production-supported and publish a versioned contract for roles/permissions, money, stock, debt, documents, sync states and error semantics. Do not claim parity until tests demonstrate it.

### P1 — Catalog image and startup performance
Recent commits specifically changed the theme, image loader and catalog cache. Re-test on a realistic catalog with many products and images. Use thumbnail variants, bounded concurrency, disk/memory cache, lazy loading, lifecycle cancellation, stable placeholders, retry/backoff and upload compression. Avoid decoding full-resolution images in list rows. Never make image download a blocking prerequisite for checkout or product list startup.

### P1 — Backup and recovery
Backup code exists, but production readiness requires verified restore, checksum/manifest validation, schema compatibility, partial/corrupt archive handling, encryption, tenant ownership, duplicate-safe restore and a human-readable restore report. A successful upload alone is not proof of a recoverable backup.

### P1 — External integrations
Mobile-money, fiscalization, n8n, Drive, email/WhatsApp sharing and PostgreSQL companion assets must show honest states: configured, connected, pending, failed, unavailable or not configured. Do not fabricate provider settlement, TRA approval, webhook success or deployment status.

### P2 — Documentation drift
The feature matrix contained Room v17 references while current source is v23. This branch updates those references and clarifies that historical migration evidence remains incomplete. Audit README, release notes, architecture, feature matrix, upgrade plan and code contracts together.

## 6. Immediate engineering order

1. Retrieve/reproduce fresh CI failures and restore all release gates.
2. Establish a reproducible Android and Flutter baseline.
3. Validate Room v1-v23 supported upgrade paths and backup/restore.
4. Verify tenant isolation and server-side RBAC across all data surfaces.
5. Prove financial invariants and offline replay/idempotency.
6. Optimize catalog images and startup/scroll/checkout performance.
7. Complete inventory, supplier, customer/debt and stationery lifecycle tests.
8. Verify reports/exports, notifications, automation, AI and admin workflows.
9. Establish Kotlin/Flutter contract parity or formally classify Flutter as secondary.
10. Update docs and create a release evidence pack.

## 7. Change safety

- Work only on a feature branch and use pull requests.
- No direct edits to `main`.
- No destructive migrations, data wipes, silent defaults or schema downgrade.
- No feature deletion or navigation removal without explicit approval.
- Preserve current public APIs and data formats unless an additive compatibility layer is provided.
- Add regression tests before behavior changes.
- Do not merge or release while required CI/security checks fail.
- Keep credentials and Firebase configuration out of Git.
- Treat the current audit as a dated snapshot; re-check HEAD before subsequent implementation.
