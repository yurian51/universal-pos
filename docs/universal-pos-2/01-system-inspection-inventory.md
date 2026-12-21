# Universal POS 2.0 — Phase 1: Current System Inspection & Evidence-Based Inventory

**Inspection Date:** `2026-12-21`  
**Active Runtime:** Android Kotlin / Jetpack Compose / Material 3 / Room v32 / Hilt / Coroutines / Firebase / OkHttp (`space.altavox.universalpos`)

## 1. Repository Layers Inspected
- **Android Application (`app/`):** 24 domain subpackages under `app/src/main/java/space/altavox/domain/`, 11 data subpackages under `app/src/main/java/space/altavox/data/`, 13 UI subpackages + 48 top-level screens under `app/src/main/java/space/altavox/ui/screens/`.
- **Offline Database (`AppDatabase.kt`):** Room v32 (`APP_DATABASE_VERSION = 32`, `exportSchema = true`), 77 entities, 28 DAOs, 30 migrations preserving historical records. `PosDatabase` is a typealias to `AppDatabase`.
- **Cloud Backend (`functions/`, `firestore.rules`, `storage.rules`):** 18 files in `functions/` including `checkout-preview.js`, `complete-cash-sale.js`, `manager-pin.js`, `platform-admin.js`, `portal-core.js`, `universal-trust-core.js`.
- **Companion Workspaces:** `universal_pos/` (Flutter cross-platform scaffold, not the active Gradle Android runtime), `services/ai-data-analyst` & `services/pos-research-agent`, `infra/` (reference PostgreSQL/Redis draft), `print-studio/` (standalone HTML/CSS/JS theme lab).
- **AI Integration (`app/build.gradle.kts`, `AiOrchestrator.kt`):** Firebase AI Logic (`libs.firebase.ai`, `gemini-4-hydrogen` primary + `gemini-3.5-flash-lite` failover), App Check coordination (`AppCheckCoordinator`), prompt sanitization, structured JSON schemas, and numeric-claim anti-hallucination filter (`unsupportedNumericClaims`).

## 2. Pre-Existing 15-Module Baseline Inventory

| # | Module | Existing Evidence on Disk | Gap Targeted in 2.0 Increment |
|---|---|---|---|
| 1 | Universal Intelligence AI | `AiOrchestrator.kt`, `BusinessIntelligenceEngine.kt`, `UniversalKnowledgeEngine.kt`, `CsvDatasetAnalyzer.kt`, `BiCopilotV4Tab.kt` | Role-scoped grounded context redaction, `ACTUAL_FACT` vs `STATISTICAL_FORECAST` tagging, uncertainty disclosure, daily briefing & read-only action proposal audit trail (`AiGovernanceAndBriefingEngine.kt`) |
| 2 | Universal Shield 2.0 | `SecurityMonitorEngine.kt`, `AuditHashChain.kt`, `ManagerPinCodec.kt`, `RiskCaseAndCashEngine.kt` | Weighted 0–100 risk score with low-sample false-positive suppression (never auto-block customers), discount abuse & cashier peer-median anomaly checks, incident approval workflow (`ShieldRiskAndDeviceEngine.kt`) |
| 3 | Universal Flow Automation | `LocalAutomationEngine.kt`, `OutboxBackoff.kt`, `AutomationSecurity.kt`, `N8nWorkflowTemplateCatalog.kt` | Versioned trigger→condition→action→approval workflows, strict idempotency dedup store, retry backoff→DLQ transition, manual replay (`FlowWorkflowEngine.kt`) |
| 4 | Universal Finance Intelligence | `TreasuryAndRunwayEngine.kt`, `AccountingEngine.kt`, `BusinessAnalyticsEngine.kt`, `FinancialYearClosingEngine.kt` | Bank statement auto-reconciliation (exact/tolerance/unmatched), profit leakage breakdown, `BigDecimal` budget variance, CCC/DIO/DSO/DPO working capital (`FinanceIntelligenceV2Engine.kt`) |
| 5 | Universal Procurement Intelligence | `InvoiceOcrToPoMapper.kt`, `DsdReceivingEngine` (`RetailPricingAndDsdEngines.kt`), `SupplierDebitNoteEngine` (`WarehouseAndCatalogEngines.kt`) | 3-way matching (PO↔GRN↔Invoice with tolerance), composite supplier scorecard, cross-supplier price comparison & alternate ranking (`ProcurementIntelligenceEngine.kt`) |
| 6 | Universal Customer Intelligence | `CustomerIntelligenceEngine.kt`, `CustomerDebtEngine.kt`, `LoyaltyLedgerEngine` (`LoyaltyAndTableEngines.kt`) | Gross profitability (revenue−COGS−discounts−refunds), explainable churn risk, PDPA consent-gated promo matching, self-service statement snapshot (`CustomerProfitAndChurnEngine.kt`) |
| 7 | Universal Commerce Marketplace | `MarketplaceCatalogEngine.kt`, `PluginSdkEngine` (`CommandPluginComplianceEngines.kt`) | Multi-vendor B2B order allocation, bps commission calculator, strict cross-tenant isolation guard, seller onboarding readiness (`CommerceMarketplaceEngine.kt`) |
| 8 | Universal Branch Intelligence | `BranchStockSyncEngine.kt`, `StockTransferEngine`, `FranchiseConsolidationEngine` (`EnterpriseOpsEngines.kt`) | Existing baseline strong; integrated in 2.0 spec & branch briefing |
| 9 | Universal Device Intelligence | `SyncDiagnosticsEngine.kt`, `DeviceBackupRestoreManager.kt`, `SecurityMonitorEngine.kt` | Device registration/approval lifecycle, heartbeat staleness & peripheral diagnostics, remote revocation guard (`ShieldRiskAndDeviceEngine.kt`) |
| 10 | Universal Stationery Pro | `PaperCalculationEngine.kt`, `PaperStockAccounting.kt`, `StationeryStudioEngine.kt`, `PaperManagementScreen.kt`, `StationeryMachineMeterCard.kt` | Print job queue state machine with deposit & pickup balance tracking + toner/ink cost-per-page calculation (`StationeryJobQueueEngine.kt`) |
| 11 | Universal Recovery & Continuity | `DeviceBackupRestoreManager.kt`, `DatabaseSnapshotExporter.kt`, `EntityWorkspaceBackupEngine.kt`, `DeviceOperationalBackupWorker.kt` | Verified encrypted local backups & crash rollback (11/11 unit tests passing); incremental/cross-device cloud recovery requires cloud storage provisioning |
| 12 | Universal API & Developer Ecosystem | `PluginSdkEngine`, `PaymentWebhookVerificationEngine.kt`, `AutomationSecurity.kt` | Scoped API key hashing (SHA-256, never plaintext), expiry/revocation, window rate limiter, webhook retry & replay policy (`DeveloperEcosystemEngine.kt`) |
| 13 | Universal Command Center | `CommandPaletteEngine`, `EnterpriseV4StudioScreen.kt`, `CommandCenterScreen.kt` | New Tab 7 (`2.0 Intel` / `Akili 2.0`) + slash shortcuts `/intel2`, `/shield2`, `/flow2`, `/devapi` |
| 14 | Universal Wallet | `MpesaBusinessEngine.kt`, `PaymentWebhookVerificationEngine.kt`, `TanzaniaIntegrationAdapters.kt` | Honest integration boundary: no live STK/bank settlement without merchant API credentials |
| 15 | Universal Cloud | `PosRepository.kt`, `OfflineSaleSyncPolicy.kt`, `firestore.rules`, `functions/` | Offline-first Room v32 + 6 sync queues verified; live multi-tenant rule tests require emulator/SDK install |

## 3. Non-Negotiable Constraints Verified
- **Zero Destructive DB Changes:** `APP_DATABASE_VERSION` remains `32` with all 77 entities and existing records untouched.
- **Zero Hardcoded Secrets:** No API keys, OAuth tokens, or payment secrets added to source code.
- **Zero Fake Data:** All 2.0 UI summaries compute strictly from live persisted `PosUiState` records and display empty-state guidance when no records exist.
- **Super Admin & RBAC Policy Preserved:** Legacy tenant `SUPER_ADMIN` / `PLATFORM_SUPER_ADMIN` remains fail-closed across Kotlin, `firestore.rules`, and `functions/`.
