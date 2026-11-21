# Universal POS Settings — Vyapar Benchmark Matrix

Benchmark basis: Vyapar's public product pages and its published feature guide. This matrix is deliberately limited to settings and adjacent business-control surfaces; it is not a claim of complete product-wide parity.

## Verified in the current Universal POS branch

| Area | Universal POS implementation observed in source | Assessment |
|---|---|---|
| Business identity | Business name, country, address, phone, logo, business profile | Implemented |
| Tax and finance preferences | Currency/base currency, tax rate, TIN, VAT/VRN, FX summary, fiscal period, timezone, tax-inclusive pricing | Implemented in current settings model; jurisdiction-specific compliance still needs separate verification |
| Invoice/receipt configuration | Header/footer, logo toggle, QR toggle/size, 58/80mm thermal width, receipt preview | Implemented |
| Multi-business | Multiple workspaces, create/switch business | Implemented |
| Branches/warehouses | Branch list and branch creation; warehouse count shown in branch header | Partial: warehouse lifecycle/transfer workflows need separate audit |
| Staff and access | 14-role RBAC, granular permissions, staff create/edit | Implemented in current settings UI |
| Audit | Loaded audit event list with actor/action/time | Implemented; filtering/export/retention controls need audit |
| Security | Android Keystore status, device session ID and rotation, account re-authentication before permanent deletion | Implemented |
| Backup | Encrypted manual JSON snapshot export using Android Keystore envelope | Partial: scheduled automatic backup, cloud destination management and tested restore workflow are not present in this screen |
| Devices | Paired Bluetooth/USB ESC/POS discovery and printer selection; hardware bridge diagnostics for scanner/NFC/biometrics/device capabilities | Implemented in part; real device compatibility must be tested on hardware |
| Offline operation | Offline queue count surfaced; offline workflows exist elsewhere in the app | Implemented in adjacent POS flows; this page does not pretend to show cloud sync health |

## Vyapar capabilities to match or exceed

Based on Vyapar's published materials, the benchmark includes app language/currency/decimal/date/theme preferences, passcode/biometric protection, multi-firm management, automatic backup and restore, customized invoices, user roles, multi-device synchronization, multi-warehouse stock control, payment reminders, online/offline billing, tax reports, and exports.

## Remaining parity work — do not mark complete until implemented and tested

1. Persisted date format, decimal precision, unsaved-change warning and user-selectable theme preferences in the Settings experience.
2. Scheduled automatic backup, backup destination configuration, backup history, integrity verification and a tested restore flow.
3. Multi-device/session inventory and an explicit, observable sync/reconciliation screen.
4. Full warehouse lifecycle, stock transfer and branch-level access/configuration.
5. Tax jurisdiction profiles and certified local integrations. Tanzania TRA/EFD support must use official/certified interfaces; a generic VAT field is not tax compliance.
6. Invoice template library/designer with print/share preview and verified WhatsApp/email handoff.
7. Payment reminder policies and delivery-provider configuration, with real delivery receipts rather than optimistic success states.
8. Integrations catalogue, credential vault, webhook signatures, retry/dead-letter handling and connection tests for supported providers.
9. Settings audit search, date/user/action filters, export and retention policy.
10. Full end-to-end tests for permission boundaries, multi-tenant isolation, offline/online transitions, backup restore and printer workflows.

## Product integrity rules

- Do not show a provider as connected unless a real connection check succeeded.
- Do not show backup as healthy unless the latest backup is confirmed and restorable.
- Do not equate a locally queued operation with a cloud-synchronized operation.
- Keep monetary values in integer minor units / exact decimal arithmetic.
- Apply business and branch scoping to every read and write.
- Require explicit confirmation and re-authentication for destructive account/workspace actions.

## Sources

- Vyapar product overview: https://vyapar.com/
- Vyapar business-management capabilities: https://vyaparapp.in/business-management-software
- Vyapar public feature guide (18 Dec 2025): https://vyaparapp.in/blog/vyapar-app-features/
- Vyapar settings deep link / feature overview: https://vyaparapp.in/deeplinks/gst_settings
