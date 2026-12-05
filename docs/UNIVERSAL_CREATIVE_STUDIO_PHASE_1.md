# Universal Creative Studio — Phase 1 Engineering Foundation

## Scope delivered

- Introduces a shared, tenant-neutral QR design catalog with 12 starter styles across Classic, Corporate, Premium, Creative and Futuristic categories.
- Adds Square, Rounded and Dots module rendering while retaining square finder patterns.
- Adds an SVG renderer that uses the existing Commerce Identity QR matrix generator and a default four-module quiet zone.
- Adds input validation for hex colors, template IDs, quiet-zone bounds, optional center-label length and a minimum 4.5:1 foreground/background contrast ratio.
- Adds an Android Jetpack Compose screen with live QR preview, three editing levels, preset selection, custom palette and module-shape controls; primary workflow labels support Swahili and English.
- Saves the selected design in device-local preferences namespaced by the active business ID, so switching tenants does not overwrite another tenant's local design.
- Adds a non-PII certificate QR reference payload. The subject's display name is deliberately excluded.
- Adds a tenant-scoped Certificate Studio with five visual themes, live certificate preview, editable issuer/recipient/title/date fields, QR reference generation, local draft persistence and Android share-sheet support for the verification reference.
- Adds unit coverage for certificate payload privacy, tenant binding, record-detail integrity and required identifiers.

## Tenant isolation contract

The catalog is immutable shared product data. A selected design and all customizations must be persisted under the active business/tenant ID; never store tenant choices in a global preference shared by all businesses. Super Admin templates may be published globally, while tenant-created designs remain tenant-scoped.

## Important implementation boundaries

- QR design choices and the latest certificate draft are stored in device-local preferences namespaced by tenant ID. They are not yet synced to the cloud or encrypted as tenant records.
- Certificate Studio currently creates a preview and a deterministic reference payload; it is not a full certificate issuance ledger. PNG export, server-backed verification, certificate lifecycle management and invoice/receipt integration remain outstanding.
- Certificate Studio can now create a landscape PDF and share it through Android's system share sheet. PNG export and editable multi-page print layouts remain outstanding.
- The certificate digest is a deterministic integrity reference, not a digital signature. A production verification service must authenticate the issuer and status using server-controlled records; a client-generated SHA-256 digest alone must not be presented as proof of authenticity.
- QR artwork is not a substitute for QR validation. Every export path must preserve the quiet zone, strong foreground/background contrast, adequate physical size and a scanner-tested payload.
- Existing receipt/product QR formats and invoice rendering are not changed in this phase.

## Next implementation slices

1. Promote tenant-scoped design preferences from device-local storage to encrypted/synced tenant settings with Firestore rules and conflict-safe offline synchronization.
2. Add logo/image import, file export/share, and scanner-based QR regression tests across representative Android devices and print sizes.
3. Extend Certificate Studio into a full certificate register with server-backed verification, revocation/expiry lifecycle and print-ready PNG export.
4. Add membership, employee ID and business-document studios with reusable tenant-scoped templates.
5. Integrate selected tenant styles into receipts, invoices, labels and digital identity exports, with regression tests for existing QR payloads.
