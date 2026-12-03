# Universal POS Repository Audit — 2026-12-03

**Repository:** `yurian51/universal-pos`  
**Branch inspected:** `feature/universal-command-architecture`  
**Branch HEAD:** `eb39f313a34809509acd9a5c019603bf0d97a4f3`  
**Default branch:** `main`  
**Audit type:** Read-only repository, architecture, source-tree, documentation and GitHub Actions metadata review.  
**Limitations:** No repository checkout or local build was executed in this audit. GitHub Actions job logs were not retrievable through the available GitHub endpoint, so exact failure causes remain unconfirmed. This report distinguishes verified repository evidence from recommendations.

## 1. Executive summary

The repository has substantial working foundations, but it is not yet a completed unified ERP platform. It contains a sizeable native Android POS application, Firebase/Firestore rules and tests, Room offline storage, backup utilities, accounting and inventory engines, automation, a Flutter source tree, optional PostgreSQL/API blueprints, a server-side AI analyst and a first read-only Universal Command API slice.

The immediate risk is not a lack of ideas or module names. It is implementation and contract divergence across multiple application/runtime surfaces, unresolved CI failures, incomplete cloud sync/backup workflows, and a gap between documented ERP scope and runtime modules.

**Recommendation:** Keep the existing product and its data. Stabilize the current runtime and shared contracts first; do not start a replacement ERP or migrate the live cloud source of truth as part of the architecture exercise.

## 2. Repository facts verified

- Repository exists and is public; default branch is `main`.
- Feature branch `feature/universal-command-architecture` exists and was at `eb39f313a34809509acd9a5c019603bf0d97a4f3` during this inspection.
- Root contains a native Kotlin/Jetpack Compose Android app under `app/`.
- A separate Flutter source tree exists under `universal_pos/`, with an Android native bridge subproject.
- Firebase configuration points Firestore rules and indexes to the configured named database; Storage rules are also configured.
- Room `AppDatabase` declares schema version 16 on the inspected feature branch.
- `firestore.rules` and `firestore.test.js` are substantial; rule tests require the Firestore emulator.
- `functions/platform-admin.js` and `functions/platform-admin-core.js` provide a first Firebase Functions v2 callable Admin API slice.
- `services/ai-data-analyst/` exists as a separate service source tree.
- `infra/postgres/`, Docker assets and `infra/openapi.yaml` are explicitly reference/companion infrastructure; `infra/README.md` states they are not part of the active Android runtime or CI deployment by default.
- Existing docs include a 12-module ERP architecture marked DESIGN ONLY, and a Universal Command architecture baseline.

## 3. Critical and high-priority findings

### F-01 — CI is currently red on the inspected feature branch
**Severity: Critical / release blocker**

The latest inspected Quality Gates run (ID `47022183535`, pull_request event, commit `eb39f313...`) concluded failure. All five reported jobs failed:
- Secret scan (gitleaks)
- Firestore security rules tests
- Universal Command API authorization tests
- Flutter analyze and test
- AI Data Analyst service

The latest Android Release CI run on the same branch/commit also concluded failure. Several repeated runs on this branch were red. Exact causes are not stated here because job logs could not be retrieved; the first action is to restore access to logs or reproduce each job in CI/local tooling and fix root causes, not suppress checks.

### F-02 — Multiple client/runtime surfaces need an explicit source-of-truth decision
**Severity: Critical**

The tree contains:
- Native Android/Kotlin app under `app/`.
- Flutter app under `universal_pos/`.
- A Kotlin Android bridge under `universal_pos/android/`.

The root Gradle settings include only `:app`; Flutter has its own `pubspec.yaml` and its own RBAC/sync code. The root Quality workflow also runs Flutter checks, while the Android release workflow builds the native app. This creates risk of duplicate features and divergent authorization/sync behavior.

**Recommendation:** Treat the native Kotlin app as the current merchant production runtime unless a release/deployment audit proves the Flutter app is the shipped client. Keep Flutter as a clearly labelled secondary/experimental client until parity is demonstrated; do not delete it without owner approval. Publish one versioned domain/API contract shared by all clients.

### F-03 — RBAC contract drift and role-count documentation mismatch
**Severity: Critical**

On the inspected branch:
- Kotlin `RbacModels.kt` defines 16 `PosRole` values and 26 `PosPermission` values.
- `README.md` describes 14 roles and 19 granular permissions.
- `docs/SECURITY_AND_RECOVERY.md` describes 14 roles and 20 granular permissions.
- Flutter `rbac_guard.dart` defines 10 roles and 12 permissions with a different permission vocabulary.

The app also has four simplified role presets. This makes it possible for clients, rules and documentation to disagree about effective access.

**Recommendation:** Create a single versioned RBAC contract and test generated/mapped parity across Kotlin, Flutter and Firestore rules. Separate platform roles from merchant roles. Add custom roles, invitations, membership scopes, branch scope and owner protections only after parity tests exist.

### F-04 — Team management is not a complete user lifecycle
**Severity: High**

The repository contains role/permission models and business-member references, but the inspected source tree did not reveal a complete dedicated team-management workflow with user invitation, pending invitation lifecycle, accept/reject/expiry, membership assignment UI, branch scoping and access revocation.

**Recommendation:** Implement merchant membership lifecycle: invite by verified identity, expiry and single-use token, accept flow, role assignment, branch/warehouse scope, deactivate/reactivate, session/device revocation, last-owner protection and audit trail. Keep platform staff provisioning separate.

### F-05 — Existing platform-admin path must be migrated, not expanded as-is
**Severity: Critical**

The Kotlin `PlatformAdminAccess` object contains a hard-coded email allowlist. The merchant app has a legacy `PlatformAdminScreen`. The new Admin API uses a server-side `platform_admins/{uid}` registry and permission checks, but the documented first slice is read-only and not deployed. The architecture doc explicitly warns that the legacy email bypass must be removed only after migration.

**Recommendation:** Provision platform staff by immutable Firebase UID through a trusted process; enforce API authorization on every endpoint; migrate web and separate Android clients; test merchant denial against platform collections; then remove email-based bypasses. Do not grant all tenant data to platform staff by default.

### F-06 — Universal Command is a foundation, not a complete console
**Severity: High**

The inspected API exposes profile, overview, business listing and health read functions. Business metrics and health depend on precomputed projection documents. Projection producers, billing mutation, subscription lifecycle, feature-flag writes, staff lifecycle, support case operations and deployment/incident automation are not implemented by this slice. The web and separate Android client directories were not present in the inspected tree.

**Recommendation:** Build projection producers and read-only web UI first; then add controlled write operations with dual approval, idempotency, audit and rollback.

### F-07 — Offline sync requires end-to-end proof
**Severity: Critical**

The native `PosSyncWorker` enumerates pending offline sales and outbox records. In the inspected worker implementation, the remote flush shown is the n8n automation outbox; pending sales are counted/inspected but are not committed by that worker. The Flutter `SyncOrchestrator` reports `conflictCount` as a constant zero and accepts a boolean remote-upload callback, which is insufficient evidence of conflict classification and durable per-event acknowledgement.

**Recommendation:** Prove the complete business-data path end-to-end: local commit → durable outbox → authenticated tenant-scoped server command → idempotent server transaction → server acknowledgement → local state transition. Add real conflict records, retry/dead-letter state, multi-device tests and sync-lag metrics. Do not call a webhook drain “full data sync”.

### F-08 — Backup foundation is device-oriented; cloud/Drive Smart Backup is not verified
**Severity: High**

The repository has device backup/restore classes, encrypted portable archive code and tests. The inspected tree did not reveal a production Google Drive OAuth/storage adapter or a verified cloud business-backup scheduler/restore service.

**Recommendation:** Add a provider-neutral backup service with a typed manifest, checksums, encryption, full/incremental backups, resumable upload, retention, restore preview, dependency ordering and restore drills. Google Drive should be an optional customer-owned backup destination (BYOS), not the operational database or a requirement to use POS.

## 4. ERP implementation status by domain

| Domain | Repository evidence | Audit status |
|---|---|---|
| POS / sales | Native POS screens, checkout, payments, returns and printing | Existing foundation; verify production flows |
| Product / services | Inventory screen, service-order engine, catalogue models and import validation | Existing foundation; complete lifecycle and data contracts |
| Accounting | Double-entry engine, reports, finance tests and year-close pre-validation | Strong foundation; year-close journals/period lock are explicitly incomplete in README |
| Procurement | Purchase models and SQL schema blueprints | Partial; approval and complete receiving/payables lifecycle require verification |
| Warehouse | Branch/warehouse models, stock movements and replenishment engines | Partial; location-level WMS workflows need implementation evidence |
| CRM / parties | Customer/supplier models and screens | Partial; unified party lifecycle and imports need verification |
| HR / payroll | No complete HR/payroll runtime module surfaced in inspected tree | Not verified / planned |
| Manufacturing | BOM/business-DNA concepts and production permission exist | Not a complete production runtime; work orders, WIP, costing and quality flow need implementation |
| Quality / safety | QHSE models/screens/tests exist | Partial; production workflow and compliance evidence need audit |
| Assets / fleet / projects | No complete runtime modules surfaced in inspected tree | Not verified / planned |
| E-commerce | Online store model/screen references in product blueprint | Partial; public channel, stock reservation and verified payment integration need verification |
| BI / AI | Several deterministic engines and AI data analyst service | Foundation exists; service deployment and permission-filtered tenant analytics need verification |
| Universal Command | Admin API read-only foundation and architecture docs | Partial / not deployed |
| Storage / backup | Device backup/archive | Cloud and customer Drive integration not verified |

## 5. Additional architecture risks

1. **Schema versioning:** Room is version 16 in the inspected branch, while older docs and README sections refer to earlier versions. Exported Room schema history is disabled in the shown `@Database(exportSchema = false)`; add versioned schema artifacts and migration tests for every supported upgrade path.
2. **Named database consistency:** Firebase configuration and Admin API hard-code a named Firestore database and region. Validate these against the actual Firebase project and deployment environment; move environment-specific identifiers into validated configuration.
3. **Platform metrics freshness:** Health/overview values must expose `asOf`, stale state and source; never present unpopulated projections as zero or “healthy”.
4. **Data model parity:** Kotlin, Firestore, Flutter and PostgreSQL blueprints need contract tests and migration compatibility rules.
5. **Financial close:** README states financial-year close currently performs pre-close validation only; it does not post closing journals or lock the period.
6. **External integrations:** Mobile-money and fiscal provider credentials are explicitly unconfigured; pending/unverified states must remain honest until provider callbacks are verified.
7. **Scale:** A target of hundreds or thousands of businesses requires load tests for tenant queries, indexes, outbox throughput, storage costs, backup recovery, rate limits and observability. Repository presence alone does not prove capacity.

## 6. Required next actions

### Gate 0 — Stabilize and verify
1. Retrieve/reproduce the five failed Quality Gates jobs and Android Release CI failures; fix root causes.
2. Identify the actual production client and declare Kotlin/Flutter ownership.
3. Reconcile role and permission counts; generate a canonical RBAC contract and parity tests.
4. Run Firestore emulator security tests, Android unit/Robolectric tests, Flutter analyze/tests and AI analyst service tests in a reproducible environment.
5. Audit all tenant queries and server endpoints for business/branch/warehouse scope.

### Gate 1 — Complete business foundation
1. Complete membership invitation and Add User lifecycle.
2. Complete business-data sync and conflict resolution with idempotent replay.
3. Complete cloud backup/restore and customer Google Drive BYOS.
4. Add schema export and migration verification.
5. Complete financial-year closing journals and period locks.

### Gate 2 — Unified ERP core
1. Procurement approvals and receiving.
2. Warehouse locations, transfers, counts and reservations.
3. Treasury and bank reconciliation.
4. Service/job management and project costing.
5. Manufacturing BOM → work order → WIP → finished goods → costing.

### Gate 3 — Advanced ERP and platform
1. HR, attendance and payroll.
2. Quality, asset and fleet management.
3. Universal Command projections, web/Android clients and controlled platform operations.
4. Subscription/billing and feature entitlements.
5. AI Copilot and verified ecosystem integrations.

## 7. Acceptance standard

A feature is only marked **Complete** when all applicable items exist:
- Production code and navigation entry point.
- Tenant-scoped data model and versioned migration.
- Server-side authorization and validation.
- Offline behavior and sync contract where relevant.
- Unit, integration, security and migration tests.
- Observable success/failure state and audit event.
- Documentation, deployment configuration and rollback plan.
- Restore or reconciliation evidence for data-critical workflows.

**Audit conclusion:** The repository is a substantial POS/business-platform foundation with ERP design assets, not yet a fully implemented ERP. The safest path is a unified architecture with a stable merchant plane and a separate Universal Command control plane, delivered through explicit quality gates.
