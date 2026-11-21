# Universal POS Ultimate — Enterprise Settings Implementation

## Scope and integrity
This work is staged as domain contracts first, then persistence/provider adapters, then UI integration and device/provider verification. A feature is not complete merely because a settings control exists.

## 1. Scheduled backup and restore
- Current app backup control exports only business metadata counts encrypted with the local Android Keystore. It is not a full business-data backup.
- The local Room database currently stores product/customer caches, offline sales, parked carts, outbox events and simulation scenarios. It does not contain the complete Firestore business ledger.
- A scheduled device backup must therefore be labelled **device cache/outbox backup**, encrypted per device, checksummed, retained under a bounded policy and restored only to the originating business/device unless a portable key-encryption design is approved.
- Full cloud backup requires a trusted server-side Firestore export/storage workflow and verified restore drills. It is not claimed implemented by the local backup contract.

## 2. Date and decimal precision
- Business-scoped display settings are persisted on the Firestore business document: date format, quantity decimal places (0–4), decimal separator and grouping separator.
- Money remains integer minor units. Quantity display precision must never change ledger values or silently round stock during persistence.

## 3. Multi-device synchronization
- Device sync health distinguishes OFFLINE, SYNCHRONIZED, PENDING, CONFLICT and STALE.
- Pending operations or unresolved conflicts can never be displayed as synchronized.
- Existing sync state is device-local; a cross-device inventory requires a server-side registered-device/session collection and explicit revocation semantics.

## 4. Warehouse lifecycle and stock transfers
- Transfers use a strict DRAFT → APPROVED → IN_TRANSIT → RECEIVED lifecycle, with REJECTED/CANCELLED terminal paths.
- Source and destination must be distinct, same-tenant warehouses; quantity must be positive and available; final stock movements must be idempotent and atomic.
- Existing code currently transfers between branches and records paired movements, but it does not yet implement warehouse-to-warehouse dispatch/receipt confirmation.

## 5. Invoice template designer
- Template validation supports 58mm, 80mm and A4; template records must be business-scoped and preview output must match the selected print renderer.
- Fiscal QR/verification elements must only render verified authority references, not preview placeholders on live receipts.

## 6. Integrations
- Integration records store provider codes and credential references only; raw API secrets must remain in Android Keystore/server secret storage.
- CONNECTED requires a successful provider health/auth check with evidence. Timeouts or invalid credentials become DEGRADED; no static green connected badge.

## 7. Tax jurisdiction / TRA EFD
- The app already contains a local fiscal payload builder that deliberately does not claim authority fiscalization.
- TRA has a public EFD receipt API test portal, but production access/certificate registration and authority verification are prerequisites. Official TRA regulations and the National Audit Office report describe licensing/certification controls. The product must integrate through an approved/certified route or a provider contract; it cannot self-declare TRA certification.
- Fiscal receipt status must only become accepted/fiscalized after an authenticated authority response and a persisted authority receipt/reference.

## 8. Audit filtering/export
- Filtering is tenant-local against the already-authorized audit stream. CSV output quotes fields and escapes embedded quotes.
- Server-side date-range pagination and immutable retention/export policies remain follow-up work for large audit histories.

## Verified in this change
- Domain validation contracts and unit tests cover settings precision, backup manifest business/integrity checks, sync health, warehouse transfer state transitions, invoice template validation, integration verification evidence, fiscalization evidence, and audit filtering/CSV escaping.
- Date and quantity presentation settings are persisted with business configuration; Firestore rules validate and allowlist these fields.
- Audit search/action filters and CSV export are exposed in Settings.
- Unit tests have been added for the pure domain policies; execution is pending because the current GitHub Actions runs fail during workflow startup before jobs are created.
- No scheduled worker, full cloud backup, full restore, cross-device device registry, warehouse dispatch/receive Firestore transaction, invoice template Firestore CRUD, live provider credential verification, or TRA production certification is claimed complete yet.

## TRA references
- TRA EFD receipt API test portal: https://virtual.tra.go.tz/efdmsRctApi
- Tax Administration (General) Regulations: https://www.trat.go.tz/uploads/documents/en-1691743987-en-1662107221-tax%20administration%20general%20regulations.pdf
- National Audit Office of Tanzania EFD performance audit (16 Apr 2025): https://www.nao.go.tz/reports/view/performance-audit-report-on-the-administration-of-electronic-fiscal-devices
