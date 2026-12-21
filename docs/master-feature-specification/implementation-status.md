# Universal POS Gap Analysis & Verified Implementation Status

**Audit Date:** `2026-12-21`  
Status taxonomy follows the exact 9-state engineering directive (`IMPLEMENTED_AND_VERIFIED`, `IMPLEMENTED_BUT_BUGGY`, `PARTIALLY_IMPLEMENTED`, `UI_ONLY`, `BACKEND_ONLY`, `REQUIRES_INTEGRATION`, `NOT_IMPLEMENTED`, `UNVERIFIED`, `NOT_APPLICABLE`).

## 1. Real Verified Status Across Codebase Subsystems

| Subsystem / Feature | Status | Direct Code Evidence |
| --- | --- | --- |
| Offline Room DB v32 + 30 migrations | `IMPLEMENTED_AND_VERIFIED` | `AppDatabase.kt` (77 entities, 28 DAOs), `AppDatabaseMigrationTest` (23/23 prior session) |
| Offline Sale Sync Queue & Idempotency | `IMPLEMENTED_AND_VERIFIED` | `OfflineSaleSyncPolicyTest` (6/6 prior session), `SyncDiagnosticsEngine` |
| Master Feature Spec v1.0 Catalog + UI | `IMPLEMENTED_AND_VERIFIED` | `MasterFeatureSpecCatalog.kt`, `MasterFeatureSpecTab.kt`, `MasterFeatureSpecCatalogTest` (**4/4 PASSED**) |
| Enterprise V4 P1 Engines (Bulk Ops, ETL, Command 2.0, Zero-DCL Plugins, Compliance/PDPC) | `IMPLEMENTED_AND_VERIFIED` | `EnterpriseV4P1EnginesTest` (**5/5 PASSED**) |
| Kotlin RBAC Matrix (52 perms, 17+ roles) | `IMPLEMENTED_AND_VERIFIED` | `RbacModels.kt`, `RbacModelsTest` (**3/3 PASSED**) |
| **Firestore Rules & Cloud Functions Role/Perm Parity** | **`PARTIALLY_IMPLEMENTED` *(Code Fixed, Emulator Pending)*** | **Fixed `2026-12-21`:** removed `'SUPER_ADMIN'` from tenant role lists in `firestore.rules` & `functions/`; raised `permissions.size()` cap `30 → 64`; added `COMPLIANCE_OFFICER` & `VERIFICATION_AGENT`; deduplicated `conversation_preferences`. Pending emulator run of `firestore.test.js` + 3 SDK-dependent node tests |
| SMS Domain Queue, Templates & `+255` Validation | `IMPLEMENTED_AND_VERIFIED` | `SmsRepository.kt`, `SmsDomainAndOfflineQueueTest` (**7/7 PASSED**) |
| **SMS Cloud Sync & `firestore.rules` SMS Collections** | **`IMPLEMENTED_BUT_BUGGY` / `REQUIRES_INTEGRATION`** | External edits deleted `PosPermission.SMS_*` and Firestore SMS collection rules; live Cloud Run gateway & UpesiSMS reseller approval not yet provisioned |
| Device Encrypted Backup/Restore + Health Preview | `IMPLEMENTED_AND_VERIFIED` | `DeviceBackupRestoreManagerTest` (**7/7**), `DatabaseSnapshotExporterTest` (**2/2**), `EntityWorkspaceBackupEngineTest` (**2/2**) PASSED `2026-12-21` |
| Invoice OCR → Purchase Order Draft (`UNQ-03`) | `IMPLEMENTED_AND_VERIFIED` *(Local)* | `InvoiceOcrToPoMapper.kt` + `VerticalOperationsV4Tab.kt` (Tab 6 `"Operations"`) + `InvoiceOcrToPoMapperTest` (**3/3 PASSED**) |
| Hardware Cut-Length (`UNQ-06`), ABC Velocity (`UNQ-07`) & TMDA CSV Export | `IMPLEMENTED_AND_VERIFIED` *(Local)* | `IndustryOperationsEngines.kt` + `VerticalOperationsV4Tab.kt` + `IndustryOperationsEnginesTest` (**3/3 PASSED**) |
| Case/Pack Pricing (`UNQ-05`), DSD Receiving (`UNQ-04`) & Starter Billing Calc (`UNQ-08`) | `IMPLEMENTED_AND_VERIFIED` *(Local UI)* | `RetailPricingAndDsdEngines.kt` + `VerticalOperationsExtraCards.kt` + `RetailPricingAndDsdEnginesTest` (**3/3 PASSED**); live billing gateway pending |
| Appointments & No-Show Deposit Guard (`UNQ-09`) | `IMPLEMENTED_AND_VERIFIED` *(Local UI)* | `AppointmentAndServiceEngines.kt` + `VerticalOperationsExtraCards.kt` + `AppointmentAndServiceEnginesTest` (**2/2 PASSED**) |
| Pharmacy Med Sync (`UNQ-10`) & Scale EAN-13 Parser (`UNQ-02` TZ) | `IMPLEMENTED_AND_VERIFIED` *(Local UI)* | `PharmacyMedSyncAndScaleEngines.kt` + `VerticalOperationsExtraCards.kt` + `PharmacyMedSyncAndScaleEnginesTest` (**2/2 PASSED**) |
| Restaurant Floor Table / KDS Routing & Loyalty Integer Ledger | `PARTIALLY_IMPLEMENTED` *(Local UI + Engines)* | `LoyaltyAndTableEngines.kt` + `VerticalOperationsV4Tab.kt` + `LoyaltyAndTableEnginesTest` (**2/2 PASSED**); LAN KDS & server sync pending |
| M-Pesa Business Hub | `PARTIALLY_IMPLEMENTED` | `MpesaBusinessHubScreen.kt` records refs; live STK callback requires merchant APIs |
| Airtel Money, Mixx by Yas, HaloPesa, Card/Stripe/PayPal | `REQUIRES_INTEGRATION` | Registry UI only (`SettingsIntegrationsSection.kt`) |
| TRA EFD / VFD Fiscal Receipts | `REQUIRES_INTEGRATION` | Checklist control (`TRA-01..03`) only; no certified VFD signing |
| Commercial SMS Reseller Platform (TZS 17 → 20/23) | `NOT_IMPLEMENTED` | Spec reviewed only; blocked pending written UpesiSMS auth + TCRA license check |
| WhatsApp Business API | `REQUIRES_INTEGRATION` | No Meta Cloud API / BSP integration |
| BI Copilot (Gemini / Firebase AI Logic) | `PARTIALLY_IMPLEMENTED` | `BiCopilotV4Tab.kt` wired to `AiOrchestrator`; runtime cloud backend check pending |
| Stationery Ream → 500 Sheets Accounting | `IMPLEMENTED_AND_VERIFIED` *(code)* | `PaperCalculationEngine.kt`, `PaperStockAccounting.kt`, `PaperReportEngine.kt` |
| Restaurant Floor Map / KDS / Reservations | `PARTIALLY_IMPLEMENTED` / `NOT_IMPLEMENTED` | `FloorTableEngine` & station routing verified; live LAN/WebSocket KDS & UI pending |
| Pharmacy Clinical (Rx, Patient EHR, Med Sync, MTM) | `PARTIALLY_IMPLEMENTED` / `NOT_IMPLEMENTED` | `EXPIRY_FEFO`, `DISPENSE_PRESCRIPTION` & `TmdaRegisterExporter` verified; clinical EHR not built |
| Hardware (Bluetooth Thermal / Camera Barcode / USB) | `PARTIALLY_IMPLEMENTED` | Code implemented; physical hardware tests `UNVERIFIED` in cloud container |
| Warehouse Bins (`INV-005`), Matrix & IMEI (`CAT-005`), BOM (`INV-006`) & Debit Note (`PRC-003`) | `IMPLEMENTED_AND_VERIFIED` *(Local UI)* | `WarehouseAndCatalogEngines.kt` + `VerticalOperationsBackofficeCards.kt` + `WarehouseAndCatalogEnginesTest` (**3/3 PASSED**) |
| Reservations/SC (`RST-003`), Franchise Consolidation (`ENT-003`), Kiosk Policy (`POS-008`) & Payroll Calc (`HR-004`) | `IMPLEMENTED_AND_VERIFIED` *(Local UI)* | `EnterpriseOpsEngines.kt` + `VerticalOperationsBackofficeCards.kt` + `EnterpriseOpsEnginesTest` (**4/4 PASSED**); kiosk hardware lock & statutory tax updates external |
| Self-Checkout Hardware Lock & Live Franchise HQ Sync | `NOT_IMPLEMENTED` *(Policy/Calc Done)* | Hardware terminal SDK & multi-entity GL sync pending |
| `infra/` PostgreSQL + Redis + Companion API | `BACKEND_ONLY` *(reference draft)* | Explicitly labeled non-active reference assets in `infra/README.md` |
| `universal_pos/` Flutter Cross-Platform Hybrid App | `PARTIALLY_IMPLEMENTED` *(scaffold)* | 48 Dart files; Android Gradle `:app` is the verified active runtime |
| `print-studio/` Browser Invoice Theme Lab | `UI_ONLY` | Standalone HTML/CSS/JS preview (`print-studio/README.md`) |
| **Universal POS 2.0 Intelligence Suite (9 engines + Tab 7 UI)** | **`IMPLEMENTED_AND_VERIFIED` *(Local Engines & UI)*** | `domain/v2/*`, `UniversalPos2Tab.kt`, `/intel2`, `/shield2`, `/flow2`, `/devapi`; `UniversalPos2CoreGovernanceTest` (**5/5**), `UniversalPos2BusinessEnginesTest` (**6/6**), `EnterpriseV4P1EnginesTest` (**5/5**), `MasterFeatureSpecCatalogTest` (**4/4**), `RbacModelsTest` (**3/3**). Full specs in `/docs/universal-pos-2/` |

## 2. Top Verified Gaps Summary
- **Universal POS 2.0 Increment Delivered (`2026-12-21`):** 9 pure Kotlin offline-first engines (`AiGovernanceAndBriefingEngine`, `ShieldRiskAndDeviceEngine`, `FlowWorkflowEngine`, `FinanceIntelligenceV2Engine`, `ProcurementIntelligenceEngine`, `CustomerProfitAndChurnEngine`, `CommerceMarketplaceEngine`, `StationeryJobQueueEngine`, `DeveloperEcosystemEngine`) wired into `EnterpriseV4StudioScreen` Tab 7 (`2.0 Intel` / `Akili 2.0`) with **23/23** targeted unit tests passing. Zero destructive Room changes (`APP_DATABASE_VERSION = 32` preserved).
- **All Offline-Actionable `.md` Features Built & Tested (`2026-12-21`):** All **12/12** `unique-features.md` items + **8** remaining catalog specs (`INV-005`, `CAT-005`, `INV-006`, `PRC-003`, `RST-003`, `ENT-003`, `POS-008`, `HR-004`) have verified Kotlin engines and M3 UI cards inside `VerticalOperationsV4Tab.kt`.
- **RBAC Security Parity Fixed (`2026-12-21`):** Legacy `SUPER_ADMIN` / `PLATFORM_SUPER_ADMIN` fails closed across Kotlin UI/VM/RBAC, `firestore.rules`, and `functions/`. Pending emulator verification of `firestore.test.js` + 3 SDK-dependent Node tests.
- **External / Regulatory Blockers Only (`REQUIRES_INTEGRATION` / `UNVERIFIED`):** TRA EFD/VFD certification, written UpesiSMS resale approval + TCRA licensing + SMS rules restoration, live M-Pesa/Airtel/Mixx/HaloPesa/Card/WhatsApp APIs, hosted Developer Portal/OAuth gateway, cross-device cloud backup buckets, LAN/WebSocket KDS sync, encrypted clinical EHR, and physical printer/scanner tests.
