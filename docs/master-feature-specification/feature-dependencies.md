# Feature Dependencies

| Upstream Foundation | Dependent Features | Failure Mode if Missing |
| --- | --- | --- |
| Firebase Auth + Verified Email/Google (`isSignedIn()`) | Cloud sync, `listMyBusinessIds`, Trust review, Platform Admin | Unauthenticated access denied (fail-closed) |
| Tenant Isolation (`businessId`, `ownerId`, `memberUids`) | All 91 Firestore collections & 77 Room entities | Cross-tenant data leak (P0 risk) |
| `RbacModels.kt` ↔ `firestore.rules` ↔ `functions/index.js` | Staff roles, approvals, settings, discounts, voids | **ACTIVE DRIFT:** `SUPER_ADMIN` & `permissions.size() <= 30` mismatch (see `security-requirements.md`) |
| Room `AppDatabase` v32 + Migrations (`MIGRATION_2_3..31_32`) | All offline operations, Bulk Ops, ETL, Compliance, Backup | Startup crash / data loss |
| `AndroidKeystoreVault` + `PortableBackupArchive` | Same-device snapshots, portable restore, Trust vault | Unencrypted sensitive data |
| Cloud Run SMS Gateway + Written UpesiSMS Approval + TCRA | `MSG-002`, `MSG-003` | Illegal resale / exposed API key / blocked Sender ID |
| Certified TRA EFD/VFD API + Cert | `PAY-003` | Non-compliant fiscal receipts |
| Live Vodacom/Airtel/Mixx/HaloPesa Merchant APIs | `PAY-001`, `PAY-002` | Unverified payment confirmations |
| Firebase AI Logic Provisioning | `AUT-003` (BI Copilot), `ADM-002` | AI panel unavailable / degraded |
