# Master Feature Catalog (22 Modules · 90 Consolidated Specs)

**Verified Counts from `MasterFeatureSpecDomainsA.kt` + `MasterFeatureSpecDomainsB.kt`:**
- **Total Consolidated Specs:** **90** (mapped from the ~595 benchmark capability scope)
- **`IMPLEMENTED` (in catalog):** **60**
- **`PARTIAL`:** **14**
- **`PROVIDER_REQUIRED`:** **7**
- **`PLANNED`:** **9**
- **Tanzania Priority:** **68**
- **Classifications:** `CORE_REQUIRED` (44), `SUBSCRIPTION_TIER` (23), `BUSINESS_TYPE_CONFIGURABLE` (13), `EXTERNAL_PROVIDER_REQUIRED` (8), `NEXT_PHASE` (2)

> Note: Granular 595+ sub-capabilities are grouped into these 90 auditable feature IDs so every ID maps cleanly to code files, permissions, tests, and real status — eliminating duplicate bloat across 105 platforms. See [`../../app/MASTER_FEATURE_SPEC_V1.md`](../../app/MASTER_FEATURE_SPEC_V1.md) for the summary table and open `MasterFeatureSpecCatalog.kt` for every individual entry.

## Module Coverage Map (DOM-01 .. DOM-22)

| Code | Domain | Consolidated IDs | Key Anchored Modules |
| --- | --- | --- | --- |
| `DOM-01` | Sales & POS Terminal | `POS-001`..`POS-008` | `PosTerminalScreen.kt`, `PosTerminalDialogs.kt`, `CashInHandPanel.kt` |
| `DOM-02` | Product & Catalog | `CAT-001`..`CAT-006` | `ProductListScreen.kt`, `BulkOperationsStudioEngine.kt`, `DataImportStudioEngine.kt` |
| `DOM-03` | Inventory & Warehouse | `INV-001`..`INV-006` | `InventoryScreen.kt`, `MultiBranchStockSyncPanel.kt`, `InventoryReportsPanel.kt` |
| `DOM-04` | Procurement & Suppliers | `PRC-001`..`PRC-004` | `CrmSupplyScreen.kt`, `CrmSupplyDialogs.kt`, `LocalAutomationEngine.kt` |
| `DOM-05` | Customers, Debt & CRM | `CRM-001`..`CRM-005` | `CustomerDebtCommandPanel.kt`, `CustomerDebtLedgerDialog.kt` |
| `DOM-06` | Accounting & Finance | `FIN-001`..`FIN-006` | `FinanceScreen.kt`, `FinanceOperationsPanels.kt`, `FinancialYearClosingReviewScreen.kt`, `TallyXmlExportScreen.kt` |
| `DOM-07` | Staff, RBAC & HR | `HR-001`..`HR-004` | `RbacModels.kt`, `StaffGovernanceDialogs.kt`, `HR_PAYROLL` |
| `DOM-08` | Reports, BI & Analytics | `BI-001`..`BI-004` | `ReportsScreen.kt`, `UniversalReportBuilder.kt`, `DashboardScreen.kt` |
| `DOM-09` | Multi-Tenant SaaS | `SAAS-001`..`SAAS-003` | `firestore.rules`, `IndustryCapabilityResolver.kt` |
| `DOM-10` | Super Admin Console | `ADM-001`..`ADM-002` | `PlatformAdminScreen.kt`, `functions/platform-admin.js` |
| `DOM-11` | Offline-First & Sync | `SYN-001`..`SYN-003` | `AppDatabase.kt` (v32), `SyncDiagnosticsEngine`, `DataVerificationScreen.kt` |
| `DOM-12` | Payments & Fiscalization | `PAY-001`..`PAY-004` | `MpesaBusinessHubScreen.kt`, `SettingsIntegrationsSection.kt` |
| `DOM-13` | SMS, WhatsApp & Comm | `MSG-001`..`MSG-004` | `SmsCenterScreen.kt`, `SmsRepository.kt`, `UpesiSmsGatewayClient.kt` |
| `DOM-14` | Restaurant & Hospitality | `RST-001`..`RST-003` | `IndustryCapability.TABLES_AND_KDS`, `SERVICE_CHARGES` |
| `DOM-15` | Pharmacy & Healthcare | `PHM-001`..`PHM-003` | `PosPermission.DISPENSE_PRESCRIPTION`, `EXPIRY_FEFO`, `PHM-01` |
| `DOM-16` | E-commerce & Omnichannel | `ECM-001`..`ECM-002` | `OnlineStoreScreen.kt`, `MarketplaceCatalogEngine.kt` |
| `DOM-17` | Security, Compliance & Audit | `SEC-001`..`SEC-004` | `DeviceBackupRestoreManager.kt`, `CommandPluginComplianceEngines.kt`, `ui/screens/trust/` |
| `DOM-18` | Automation & AI Copilot | `AUT-001`..`AUT-004` | `LocalAutomationEngine.kt`, `EnterpriseV4StudioScreen.kt`, `BiCopilotV4Tab.kt`, `N8nWorkflowTemplateCatalog.kt` |
| `DOM-19` | Hardware & Peripherals | `HW-001`..`HW-003` | `BarcodeTransactionScreen.kt`, `BluetoothPrinterManager.kt`, `UsbPrinterUtility.kt` |
| `DOM-20` | Stationery & Print Studio | `STN-001`..`STN-003` | `PaperCalculationEngine.kt`, `PaperStockAccounting.kt`, `print-studio/` |
| `DOM-21` | Franchise & Enterprise Ops | `ENT-001`..`ENT-003` | `ApprovalWorkflowEngine.kt`, `BusinessRulesEngine.kt`, `RecordAndFeatureIntelligenceEngine.kt` |
| `DOM-22` | Backup, Recovery & Portability | `BKP-001`..`BKP-006` | `DeviceBackupRestoreManager.kt`, `PortableBackupArchive`, `RecycleBinScreen.kt` |
