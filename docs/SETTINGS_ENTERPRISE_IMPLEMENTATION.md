# Universal POS Ultimate — Enterprise Settings Implementation

## Scope and integrity
This work is staged as domain contracts first, then persistence/provider adapters, then UI integration and device/provider verification. A feature is not complete merely because a settings control exists.

## 1. Scheduled backup and restore
- Added a WorkManager daily device-operational backup with a bounded retention count (1–30, default 7), battery/storage constraints, bounded retries, and a 128 MiB snapshot cap. SQLite WAL checkpointing plus `VACUUM INTO` produces a consistent snapshot. Backups use envelope V2: account scope and business identity are included inside the AES-256-GCM authenticated plaintext and compared against the outer metadata after decryption, preventing account-scope metadata substitution. The payload is encrypted with a hardware-backed Android Keystore key, scoped to the signed-in account using a pseudonymous SHA-256 UID digest, and stored in `noBackupFilesDir` so Android Auto Backup cannot restore ciphertext without its device-bound key. Legacy V1 envelopes without authenticated account metadata are rejected. Background runs skip safely while signed out.
- Settings exposes enable/stop controls and manual encrypted database export. Restore validates the authenticated envelope, SQLite integrity, required tables and exact Room schema version before staging; installation is deferred to the next app process start and preserves a rollback database.
- These are **same-device Room operational backups**, not full business backups. Room contains local product/customer caches, offline sales, parked carts, outbox events and simulation scenarios; it does not contain the complete Firestore business ledger. Restore cannot decrypt on a replacement device because the Android Keystore key is device-bound.
- Added password-protected portable archive export/import UI using PBKDF2-HMAC-SHA256 + AES-256-GCM. The passphrase is entered per operation, never persisted, and the archive is bound to a stable SHA-256 pseudonymous scope derived from the authenticated Firebase UID (the raw UID is not written to the archive). Import can restore on another compatible device after validating the passphrase, account scope, database integrity and schema. Unit tests cover round-trip, wrong password, tenant mismatch, schema mismatch and tamper rejection.
- `VACUUM INTO` requires SQLite 3.27.0 or newer; unsupported devices fail closed rather than copying a live database/WAL pair unsafely. Automated tests were added for snapshot integrity, private-path enforcement, restore staging, latest scheduled restore and scope rejection, but have not yet been executed. An actual on-device restore drill remains pending.

## 2. Date and decimal precision
- Business-scoped display settings are persisted on the Firestore business document: date format, quantity decimal places (0–4), decimal separator and grouping separator.
- Shared date formatting now consumes the business date format in Settings audit timestamps and Finance activity timestamps; supported patterns are DD/MM/YYYY, MM/DD/YYYY and YYYY-MM-DD.
- Inventory stock badges, stock movement quantities and available-stock text now use the configured decimal precision and separators.
- IMPORTANT: product and cached stock quantities are still stored as Long integers, and stock entry currently accepts digits only. The decimal precision preference therefore controls presentation of integer quantities only; fractional stock quantities require a separate scaled-integer model/migration and are not yet supported.
- Money remains integer minor units. Quantity display precision must never change ledger values or silently round stock during persistence.

## 3. Multi-device synchronization
- Device sync health distinguishes OFFLINE, SYNCHRONIZED, PENDING, CONFLICT and STALE.
- Pending operations or unresolved conflicts can never be displayed as synchronized.
- Existing sync state is device-local; a cross-device inventory requires a server-side registered-device/session collection and explicit revocation semantics.

## 4. Warehouse lifecycle and stock transfers
- Branch creation now provisions its own default warehouse in the same Firestore transaction as the branch and audit event.
- Settings supports business-scoped warehouse creation and editing, branch association display, location text, and default-warehouse selection.
- Selecting a default warehouse atomically clears the previous default only inside the same branch. Creating another branch preserves defaults in existing branches.
- The only default warehouse cannot be unset without another warehouse being available; moving a warehouse across branches is rejected so inventory cannot silently change ownership.
- Firestore transactions validate that both warehouse and branch belong to the active business. Create/update operations emit audit events.
- Full warehouse stock ledger, transfer request approval, dispatch, in-transit custody, receipt confirmation, discrepancy handling, and idempotent stock posting are still not implemented. Existing inter-branch transfer remains separate and must not be represented as warehouse dispatch/receipt.

## 5. Invoice template designer
- Added a business-scoped Firestore invoice-template library and Settings editor for 58mm, 80mm and A4 layouts, logo/tax/verified-QR options, footer text, active state and default selection.
- Default-template changes are performed transactionally, previous defaults are cleared, the only active default cannot be unset, default templates cannot be deleted, and save/delete operations emit audit events.
- Settings includes an explicitly labeled sample layout preview; it is not a fiscal receipt and does not fabricate live transaction data.
- Remaining: connect the selected template to thermal receipt, A4 PDF and print renderers; add margin/font/column/branding controls and actual rendered preview. Fiscal QR/verification elements must only render verified authority references, not preview placeholders on live receipts.

## 6. Integrations
- Integration records store provider codes and credential references only; raw API secrets must remain in Android Keystore/server secret storage.
- CONNECTED requires a successful provider health/auth check with evidence. Timeouts or invalid credentials become DEGRADED; no static green connected badge.

## 7. Tax jurisdiction / TRA EFD
- The app already contains a local fiscal payload builder that deliberately does not claim authority fiscalization.
- TRA has a public EFD receipt API test portal, but production access/certificate registration and authority verification are prerequisites. Official TRA regulations and the National Audit Office report describe licensing/certification controls. The product must integrate through an approved/certified route or a provider contract; it cannot self-declare TRA certification.
- Fiscal receipt status must only become accepted/fiscalized after an authenticated authority response and a persisted authority receipt/reference.

## 8. Audit filtering/export
- Filtering is tenant-local against the already-authorized audit stream and now supports free-text search, action/entity category, actor name or stable actor UID, inclusive date range interpreted in the business timezone, and CSV export using the same filters. CSV output quotes fields and escapes embedded quotes.
- Server-side date-range pagination and immutable retention/export policies remain follow-up work for large audit histories.

## Verified in this change
- Domain validation contracts and unit tests cover settings precision, backup manifest business/integrity checks, sync health, warehouse transfer state transitions, invoice template validation, integration verification evidence, fiscalization evidence, and audit filtering/CSV escaping.
- Date and quantity presentation settings are persisted with business configuration; Firestore rules validate and allowlist these fields. Date formatting is wired into Settings/Finance timestamps, and quantity formatting is wired into key Inventory views. Fractional stock storage/input remains an explicit gap.
- Audit search/action/actor-name-or-UID/date filters and CSV export using the same filter set are exposed in Settings.
- Unit tests have been added for the pure domain policies; execution is pending because the current GitHub Actions runs fail during workflow startup before jobs are created.
- Warehouse create/edit and branch-default invariants are implemented in Firestore transactions and exposed in Settings; an emulator regression test was added for per-branch defaults and audit events. Warehouse dispatch/receive stock lifecycle remains incomplete.
- Scheduled same-device Room backup, manual encrypted export, and next-launch staged restore code have been added; no successful on-device restore drill is claimed. Full cloud Firestore backup, portable archive UI/import, cross-device device registry, warehouse dispatch/receive Firestore transaction, invoice template Firestore CRUD, live provider credential verification, and TRA production certification remain incomplete.

## TRA references
- TRA EFD receipt API test portal: https://virtual.tra.go.tz/efdmsRctApi
- Tax Administration (General) Regulations: https://www.trat.go.tz/uploads/documents/en-1691743987-en-1662107221-tax%20administration%20general%20regulations.pdf
- National Audit Office of Tanzania EFD performance audit (16 Apr 2025): https://www.nao.go.tz/reports/view/performance-audit-report-on-the-administration-of-electronic-fiscal-devices

- Invoice template Firestore CRUD, branch-independent business scoping, default selection and Settings editor are now implemented with a Firestore emulator regression test. Thermal/PDF renderer integration remains open.

- Integration registry metadata CRUD is now implemented with vault-reference validation, fail-closed verification states, Firestore anti-forgery rules and emulator regression coverage. Live provider checks remain blocked on server-side adapters and credentials.
