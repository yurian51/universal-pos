# Universal POS — Feature Completeness Matrix

## Classification

- `IMPLEMENTED_AND_TESTED`: implementation is wired and relevant tests passed in this validation snapshot.
- `IMPLEMENTED_UNVERIFIED`: code paths are connected, but behavior has not been verified by a passing focused test here.
- `PARTIALLY_IMPLEMENTED`: important lifecycle, operational, platform, persistence, or recovery work is missing.
- `UI_ONLY`: visible interface exists without demonstrated working business logic.
- `STUBBED`: placeholder or non-operational implementation.
- `NOT_IMPLEMENTED`: no implementation found in the audited runtime.
- `BLOCKED_BY_EXTERNAL_CONFIGURATION`: implementation depends on credentials, provider approval, or deployment configuration unavailable in this checkout.

“No test run” is not equivalent to a passing test. A feature that has a screen or model alone is not marked complete.

## Traceability matrix

| Feature | UI | Domain logic | Persistence | API / integration | Authorization | Tests and status |
|---|---|---|---|---|---|---|
| Sign-in and account lifecycle | Android auth screens | Firebase email/password and Google sign-in flows | Firebase Auth; local preferences | Firebase Auth | Verified identity/email gating and tenant rules | Compile passed; focused auth tests not run — `IMPLEMENTED_UNVERIFIED` |
| Tenant, branch, roles | Settings and staff surfaces | Kotlin RBAC and staff governance repositories | Firestore business/member records | Firestore rules; callable Functions in selected flows | Active membership, permission checks, platform-admin claim | Functions suite 29 passed; 3 emulator tests skipped; Firestore suite blocked by missing test dependency — `PARTIALLY_IMPLEMENTED` |
| POS checkout and sales | Compose POS and transaction screens | Decimal-safe calculation, payment-state helpers, sale repository | Firestore sales plus Room offline queue | Firestore; external payment providers are not live here | Firestore sale permission and schema rules | Android compile passed; full financial/concurrency tests not rerun — `PARTIALLY_IMPLEMENTED` |
| Offline sales synchronization | Sync status and recovery UI | Queue metadata, WorkManager retry | Room `offline_sale_queue` | Current worker flushes n8n outbox, not queued sales | Business-scoped queue reads | A-01; no end-to-end sale sync test — `PARTIALLY_IMPLEMENTED` |
| Automation outbox / n8n | Automation Center and sync controls | Event bus, retry/backoff, workflow templates | Room outbox | Tenant-configured n8n webhook | Business-scoped events and webhook security helpers | Android compile passed; external endpoint not configured — `PARTIALLY_IMPLEMENTED` |
| Inventory and catalog | Product screens, scanning/import tools | Product, stock, replenishment and validation engines | Firestore and Room product/cache data | Firestore | Inventory permissions and tenant rules | Targeted current inventory tests not run — `PARTIALLY_IMPLEMENTED` (FIFO/landed cost and robust multi-warehouse valuation not established) |
| Accounting and reports | Accounting, ledger and report screens | Double-entry and trial-balance engines | Firestore journal/expense records | Firestore | Accounting permissions and immutable journal rules | Rules test suite exists but is currently blocked; full accounting tests not rerun — `PARTIALLY_IMPLEMENTED` |
| Financial year closing | Pre-close review UI | Read-only period validation | Reads journal/account data | No demonstrated posting/period-lock service | No server-enforced close lifecycle demonstrated | Source explicitly limits engine to read-only checks — `PARTIALLY_IMPLEMENTED` |
| External payments | Payment selection and reconciliation UI | Provider adapter registry records pending/unverified states | Payment/sale records | Provider callbacks/credentials not verified in this environment | Server verification required for confirmed external funds | No live provider test; provider integrations are not evidenced as live — `BLOCKED_BY_EXTERNAL_CONFIGURATION` |
| Fiscalization and tax submission | Fiscal receipt/status surfaces | Jurisdiction engine can identify unconfigured/pending states | Receipt and tax records | Official TRA/KRA/URA endpoints not configured | Provider-authoritative signing/verification unavailable | No official test credentials — `BLOCKED_BY_EXTERNAL_CONFIGURATION` |
| Backup/export/restore | Settings backup/export UI | Archive validation, tenant/permission checks, restore flow | Room and Firestore paths | No demonstrated atomic cross-module restore | Permission and tenant checks in client; server checks remain required | Android compile passed; restore integration tests not run — `PARTIALLY_IMPLEMENTED` |
| Business Autopilot | Dashboard recommendations and confirm dialog | Evidence-based risk/restock ranking | Existing risk and purchase-order records | Uses current repository operations; does not send/pay/receive orders automatically | Confirmation requires authorized user action | Kotlin compile passed; focused unit test run pending — `IMPLEMENTED_UNVERIFIED` |
| AI business analysis | Analyst/command surfaces | Grounded and deterministic-fallback engines exist | Existing business records and analyst inputs | Firebase AI Logic and separate AI analyst service | Tenant scoping depends on caller/data path | No current AI-service suite run — `PARTIALLY_IMPLEMENTED` |
| Staff invitations and device governance | Settings staff/device surfaces | Invitation, role-template, activation and device actions wired to repositories | Firestore governance records | Firestore | Staff management permission; audit records | Android compile passed; workflow tests not run — `IMPLEMENTED_UNVERIFIED` |
| Command/Admin authorization core | Admin API callables and test fixtures | Server-defined active-role permission mapping and bounded directory reads | Firebase Admin SDK | Cloud Functions callable/API handlers | Verified identity, allowed role claims, caller-supplied permissions ignored | `functions` suite: 29 passed; 3 emulator-dependent cases skipped — `IMPLEMENTED_AND_TESTED` for the tested core only |
| Customer messaging and social sharing | Share chooser for invoice/statement/catalog text | Creates user-reviewed share content | Existing invoice/customer records | Android chooser and installed apps | User initiates each share | No automated publishing or direct social API; current behavior documented — `IMPLEMENTED_UNVERIFIED` |
| Payroll, fixed assets, fleet and business suite | Operations/settings screens | Country payroll and ERP domain engines exist | Firestore business-suite collections | No complete external statutory/payment integrations demonstrated | Module permissions and tenant rules | Current end-to-end tests not run — `PARTIALLY_IMPLEMENTED` |
| Subscriptions and entitlements | Admin and settings surfaces | Selected entitlement update path | Firestore business fields/audit log | Claim-gated platform-admin update | Custom claim plus restricted field allowlist | Rules test is present but not yet passing in this environment — `PARTIALLY_IMPLEMENTED` |
| Flutter client | Flutter screens and navigation | Separate Riverpod/domain implementation | sqflite | Native bridge and HTTP packages | Parity with Android/Firestore rules not demonstrated | Flutter CLI unavailable — `IMPLEMENTED_UNVERIFIED` for code presence, not feature parity |
| PostgreSQL/OpenAPI companion | No Android UI path established | SQL schema and API templates | PostgreSQL schema templates | OpenAPI/Docker/Cloud Run assets | RLS defined in templates; deployment unverified | Not built or deployed in current validation — `STUBBED` as a production service |
| Internationalization | English/Swahili configuration and localized surfaces | Locale-aware formats exist in selected paths | Preferences/business config | No complete translation-resource pipeline demonstrated | Not applicable | Full locale coverage/accessibility tests not run — `PARTIALLY_IMPLEMENTED` |

## Validation notes

- `:app:compileDebugKotlin --no-daemon`: passed; Firebase client configuration was absent and generated a warning.
- `functions` `npm test`: 29 passed, 0 failed, 3 emulator-dependent tests skipped.
- Firestore rules emulator: failed before assertions because `@firebase/rules-unit-testing` was missing from the installed root dependencies. Restore dependencies and rerun before claiming rules validation.
- `flutter analyze` and `flutter test tests`: unavailable because `flutter` was not on PATH.
- The focused Autopilot Gradle test was still running when this snapshot was written; its result must be updated before release decisions.
