# Universal POS — Cross-Industry Feature Parity & Role-Specific Capability Contract

**Status:** Implementation contract / acceptance criteria  
**Target branch:** `feat/transactions-screen-ux`  
**Purpose:** Every supported business profile receives the complete shared POS foundation while industry workflows remain purpose-built. “Universal” must not mean displaying every module to every merchant.

## Product rule

Universal POS follows **shared-core parity + capability-driven vertical specialization**:

- All profiles share the same dependable commerce and financial foundation: workspace/branches, users and permissions, catalogue, units, customers/suppliers, checkout, documents, payments, returns, expenses, inventory controls where applicable, accounting/reporting, audit trail, backup/recovery, sync/offline state, and settings.
- Industry-specific capabilities are activated by explicit profile capabilities and permissions. They are not inferred only from screen visibility, a category label, or a client-supplied string.
- Multi-profile businesses can enable several profiles at once. Their capability set is the union, with no duplicate navigation entries and no cross-profile data leakage.
- Optional workflows must be configurable and safely disabled when prerequisites (credentials, licences, hardware, integrations, or staff qualification) are absent.
- A profile must never advertise a provider integration as live when it is only a UI, local calculation, or unconfigured adapter.

## Profile-to-workflow mapping

| Profile | Specialized workflows and controls |
|---|---|
| Retail | SKU/barcode, variants, price tiers, promotions, returns/exchanges, loyalty and retail replenishment |
| Supermarket | weighed/variable-weight goods, expiry/lot tracking, fast checkout, department/till operations, shrinkage |
| Wholesale | bulk/UOM conversions, customer-specific price lists, credit limits, order picking, delivery challans |
| Restaurant | menu/modifiers, recipe/BOM consumption, table/order lifecycle, kitchen ticket/KDS, split bills |
| Hospitality | room/guest folio, room service, occupancy/booking references, departmental charges and checkout |
| Pharmacy | batch/expiry/FEFO, prescription-controlled workflow, pharmacist authorization, recall and restricted-item audit |
| Healthcare | patient/visit/appointment billing, service/test catalogue, qualified-provider workflow, privacy-sensitive access |
| Hardware | dimension/length/area units, cut-to-size jobs, batch/serial warranty, delivery and installation |
| Fashion | size/colour matrix, variants, alterations, tailor job tracking and season/collection |
| Electronics | serial/IMEI, warranty, device diagnostics/repair, customer handover and service history |
| Manufacturing | BOM, work orders, production batches, raw material issue, yield/waste, finished goods costing |
| Distribution | route/territory, customer replenishment, sales rep/field visits, bulk dispatch and proof of delivery |
| Logistics | shipment/consignment, carrier, tracking milestones, freight/weight/volume billing, warehouse handling |
| Stationery | ream/sheet conversion (ream = 500 sheets configurable by SKU), sheet consumption by print/copy job, remaining sheets, waste, job costing, finishing, school/office kits, paper FIFO |
| Stationery & Services | print/copy/scan/typing/binding/photo/form jobs, job tickets, consumables, machine/electricity/labour costing and service margin |
| Professional Services | appointment/project/task, time & expense capture, milestone billing, retainers and service delivery status |
| E-commerce | online order import, channel-specific catalogue/price, fulfilment, shipping, returns and channel reconciliation |

The current service-preset catalogue contains a subset of profile workflows; it is not proof that every workflow in this table is implemented. Keep the capability contract honest and mark unsupported items as planned/blocked rather than presenting them as operational.

## Capability model requirements

Each capability should have a stable key and metadata:
- key, display label (English + Swahili), owning domain/module;
- eligible profiles and dependencies;
- required permissions and optional prerequisites;
- persistence and offline behavior;
- server-side authorization/validation boundary;
- audit event and recovery/reconciliation behavior;
- maturity status: `IMPLEMENTED_AND_TESTED`, `IMPLEMENTED_UNVERIFIED`, `PARTIALLY_IMPLEMENTED`, `UI_ONLY`, `STUBBED`, `NOT_IMPLEMENTED`, or `BLOCKED_BY_EXTERNAL_CONFIGURATION`.

Resolve enabled capabilities from persisted business profile selection + explicit feature toggles + verified prerequisites. Apply the same resolved capability set in navigation, ViewModels/use cases, repositories, Firestore/Functions rules and API contracts. UI hiding alone is not authorization.

## Role/permission policy

Profiles describe **what workflows are relevant**; RBAC describes **who may perform them**. Never conflate the two.

- Owner/Admin: business setup, access governance, sensitive settings, approvals.
- Manager: operational oversight, controlled overrides and reports according to granted permissions.
- Cashier: checkout, authorized tender/receipt operations; no unrestricted cost, payroll, or tenant administration.
- Inventory/Storekeeper: receiving, counts, transfers, expiry/lot/serial workflows; no unrestricted financial posting.
- Accountant: journals, reconciliation, tax/reporting and period controls; no arbitrary stock or user permission mutation.
- Specialist roles (pharmacist, clinician, kitchen, technician, tailor, production, driver, service operator): only the relevant assigned workflow and sensitive records, with qualification/approval checks where legally or operationally required.
- Auditor: read-only, scoped, export-controlled access.
- Custom roles: grant explicit permissions; deny by default. Branch/warehouse scope and active membership must be checked server-side.

## Definition of done for each profile capability

1. Business selects profile; capability resolver returns deterministic, tested capability set.
2. Relevant screens and workflows are discoverable; unrelated modules are not cluttering the operator's workspace.
3. End-to-end use case exists: UI → ViewModel/use case → domain validation → repository → durable persistence → sync/API.
4. Offline behavior, idempotency, conflict resolution, and recovery are specified and tested for writes.
5. RBAC and tenant/branch scope are enforced in local code **and** trusted server rules.
6. Audit history is emitted for sensitive/financial/stock-changing actions.
7. Profile-specific unit, tax, price, document, stock, and accounting rules are validated.
8. English/Swahili labels and accessible empty/error/loading states exist.
9. Unit, migration, repository, authorization and end-to-end tests cover happy path, invalid state, duplicate/replay, offline/reconnect, and unauthorized user.
10. Feature matrix reflects observed test evidence; no “complete” label from a screen or compile alone.

## Delivery sequence

1. Inventory all current profiles, screens, domain engines, persisted fields and permissions; build a traceability matrix with evidence.
2. Implement a central capability resolver and test profile combinations (single, multiple, unknown/custom category, no profile).
3. Wire existing profile-specific engines through capability-aware navigation and use cases, without duplicating shared POS logic.
4. Close highest-risk gaps: server-authoritative offline sync, durable provider payment transitions, stock/accounting consistency, migration/restore safety and enforced period closing.
5. Implement profile workflows in slices, prioritizing Stationery and Stationery & Services, then validate all other supported profiles with the same acceptance gate.
6. Run Android compile, all unit/Robolectric tests, Firestore emulator/security tests, Flutter parity checks if Flutter remains supported, and produce APK artifacts before calling the release verified.

## Non-negotiable

Do not manufacture a generic “all features enabled” dashboard. Universal POS is one shared platform with business-specific workflows, data constraints, and permission boundaries. Profiles tailor the experience; they do not weaken integrity, security, or completeness standards.
