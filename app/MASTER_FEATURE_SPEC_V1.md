# Universal POS — Master Feature Specification v1.0

**Version:** `1.0.0`  
**Scope:** 22 enterprise POS/ERP capability domains consolidated from the ~595 benchmark capability universe into **90 auditable specification entries** mapped directly to this Android/Kotlin repository (`space.altavox`).  
**Source of Truth (Code):**
- `app/src/main/java/space/altavox/domain/catalog/MasterFeatureSpecCatalog.kt`
- `app/src/main/java/space/altavox/domain/catalog/MasterFeatureSpecDomainsA.kt` (`DOM-01` – `DOM-11`)
- `app/src/main/java/space/altavox/domain/catalog/MasterFeatureSpecDomainsB.kt` (`DOM-12` – `DOM-22`)
- **In-App Explorer:** `ENTERPRISE_V4_STUDIO` → Tab `Feature Spec` / `Katalogi` (`MasterFeatureSpecTab.kt`)

> **Honesty & Zero-Fake-Claims Rule:** No feature is marked `IMPLEMENTED` unless backed by real code on disk in this repository. External integrations requiring credentials, provider contracts, or regulator certification are strictly marked `PROVIDER_REQUIRED`.

---

## 1. Architecture Strategy — Modular Core Instead of Tenant Bloat

Universal POS **does not** force all ~595 capabilities onto every small shop. Every capability belongs to one of five classifications and is gated by:

1. **Core Engine (`CORE_REQUIRED`):** Sales/POS, Catalog, Stock, Procurement, Customer/Debt, Accounting, RBAC, Reports, Offline Room v32 + Sync, Backup/Recovery.
2. **Industry Modules (`BUSINESS_TYPE_CONFIGURABLE`):** Activated dynamically via `IndustryCapabilityResolver.kt` across **18 `IndustryProfile` presets** and **33 `IndustryCapability` keys** (e.g., `PAPER_REAM_TRACKING` for Stationery, `PRESCRIPTION_WORKFLOW` + `EXPIRY_FEFO` for Pharmacy, `TABLES_AND_KDS` for Restaurant).
3. **Subscription Modules (`SUBSCRIPTION_TIER`):** Bulk Operations Studio, Data Import/ETL Studio, Digital Twin, Profit Protection, Zero-DCL Plugin SDK, Compliance Center, Multi-Branch Sync, Tally XML Export.
4. **External Providers (`EXTERNAL_PROVIDER_REQUIRED`):** Live M-Pesa/Airtel/Mixx by Yas/HaloPesa callbacks, TRA EFD/VFD, UpesiSMS Cloud Run gateway & reseller platform, WhatsApp Business API, Stripe/PayPal, n8n webhooks.
5. **Next Phase (`NEXT_PHASE`):** Self-Checkout Kiosk, Centralized Franchise Royalties.

---

## 2. Verified Implementation Summary (90 Consolidated Entries, 22 Domains)

| Status | Count | Meaning |
| --- | ---: | --- |
| `IMPLEMENTED` | **60** | Real code verified in repository (Room/Compose/Domain) |
| `PARTIAL` | **14** | Core UI/domain/flags exist; additional workflows or live links pending |
| `PROVIDER_REQUIRED` | **7** | Requires real external API keys, merchant contracts, or regulator certification |
| `PLANNED` | **9** | Defined in specification roadmap; not yet implemented |
| **Total** | **90** | Mapped across **DOM-01 .. DOM-22** (**68** marked Tanzania Priority) |

*(Classification: 44 `CORE_REQUIRED`, 23 `SUBSCRIPTION_TIER`, 13 `BUSINESS_TYPE_CONFIGURABLE`, 8 `EXTERNAL_PROVIDER_REQUIRED`, 2 `NEXT_PHASE`. Exact live counts are validated by `MasterFeatureSpecCatalogTest` and displayed inside the app's `Feature Spec` tab.)*

---

## 3. Tanzania Priority Matrix

| Priority Area | Feature IDs | Status | Mandatory Verification / Blocker |
| --- | --- | --- | --- |
| **TZS/USD & Offline-First POS** | `POS-001`..`POS-007`, `SYN-001`..`SYN-003` | `IMPLEMENTED` | Room v32 (`AppDatabaseMigrationTest` 23/23), `OfflineSaleSyncPolicyTest` (6/6) |
| **Customer Debt + Separate Payment SIM** | `CRM-001`..`CRM-004` | `IMPLEMENTED` | Never marks debt paid on reminder send |
| **Stationery Ream → 500 Sheets** | `STN-001`..`STN-003` | `IMPLEMENTED` | `PaperCalculationEngine.kt` & `PaperStockAccounting.kt` |
| **Mobile Money (M-Pesa / Airtel / Mixx / HaloPesa)** | `PAY-001`, `PAY-002` | `PARTIAL` / `PROVIDER_REQUIRED` | Requires live operator merchant APIs & server-side webhook verification |
| **TRA EFD / VFD Fiscal Receipts** | `PAY-003` | `PROVIDER_REQUIRED` | Do **not** claim TRA compliance until certified VFD API integration passes |
| **UpesiSMS Gateway & Commercial Reseller** | `MSG-001`, `MSG-002`, `MSG-003` | `IMPLEMENTED` (Queue) / `PROVIDER_REQUIRED` / `PLANNED` | **Blocker before commercial resale (TSh 17 → 20–23):** Obtain **written UpesiSMS reseller authorization** and verify **TCRA licensing** requirements (including review of TCRA's Dec 11, 2026 Public Notice) |
| **WhatsApp Business** | `MSG-004` | `PROVIDER_REQUIRED` | Requires Meta Cloud API / BSP + explicit user consent |
| **Thermal Bluetooth + PDF Receipts** | `HW-001`, `HW-002` | `IMPLEMENTED` | Runtime `CAMERA` permission handled gracefully |
| **Bilingual EN / SW & Audit/RBAC** | `HR-001`, `SEC-001`..`SEC-004` | `IMPLEMENTED` | Zero DCL (`.dex`/`.jar`/`.so`), Keystore AES-GCM backup vault |
| **BI Copilot (Local Ledger Grounded)** | `AUT-003` | `PARTIAL` | Requires Firebase AI Logic provisioning |

---

## 4. Security, Offline & External-Edit Audit Notes

- **Zero DCL / Safe Storage:** Plugin SDK blocks executable code loading and private/loopback SSRF URLs; product images use the zero-permission Photo Picker.
- **External Edits Reconciled:** An external session removed `PosPermission.SMS_*` from `RbacModels.kt`, removed SMS collection rules from `firestore.rules`, and trimmed preview helpers in `DeviceBackupRestoreManager.kt`.
  - Read-only `BackupHealthSnapshot`, `DatabaseRestorePreview`, `getBackupHealthSnapshot`, `previewSameDeviceEnvelope`, and `previewLatestScheduledBackup` were restored cleanly to keep `DashboardScreen`, `LocalAutomationEngine`, and `SettingsSecurityBackupSection` honest and compiling.
  - SMS callers now map to existing least-privilege permissions (`USE_COMMAND_CENTER` / `MANAGE_SETTINGS`); removed `firestore.rules` SMS sections were **not** silently re-added.
- **Build & Test Discipline:** Always run `./gradlew ... --console=plain` against the warm daemon; never claim a feature passes tests unless the exact test command executed green.
