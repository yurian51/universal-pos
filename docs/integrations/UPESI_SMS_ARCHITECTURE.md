# UPESI SMS Architecture in Universal POS

## Overview
Universal POS integrates with **UPESI SMS** (`https://upesisms.com`) using a zero-client-secret, offline-first architecture:

```
Android App (Room v27 + WorkManager + OkHttp)
   │  Firebase ID Token (Bearer) — NO UPESI API Key on device
   ▼
Cloud Run SMS Gateway (Node.js 22 / TypeScript / Express)
   │  1. Verifies Firebase ID token via Admin SDK
   │  2. Checks active tenant membership & SMS_* RBAC permissions
   │  3. Loads per-tenant AES-256-GCM encrypted key (or Secret Manager UPESI_SMS_API_KEY fallback)
   │  4. Enforces TZ E.164 normalization & 5-part GSM-7 / Unicode validation
   │  5. Enforces idempotency via businessId + reference
   ▼
UPESI SMS REST API (https://upesisms.com/v1/*)
```

## Android Offline-First Components
- **Domain Models & Validators:**
  - `SmsModels.kt`: `SmsCategory`, `SmsDeliveryStatus`, `SmsEncodingType`, `SmsPartsMetrics`, `SmsSenderIdInfo`, `SmsBalanceInfo`, `SmsAnalyticsSummary`, `SmsAutomationRuleConfig`, `SmsGatewayHealthState`
  - `SmsPartsCalculator.kt`: Tanzania phone normalization (`255XXXXXXXXX` for `07XX`/`06XX`) and exact GSM-7 (160/153 up to 5 parts / 765 septets) vs Unicode UTF-16 (70/67 up to 5 parts / 335 chars) segmentation
  - `SmsTemplateEngine.kt`: 11 bilingual English/Swahili templates (`WELCOME`, `DEBT_REMINDER`, `PAYMENT_CONFIRMATION`, `PARTIAL_PAYMENT`, `INVOICE_NOTIFICATION`, `INVOICE_OVERDUE`, `SALES_RECEIPT`, `ACCOUNT_VERIFICATION`, `OTP` [system-protected], `LOW_STOCK_ALERT`, `SECURITY_ALERT`)
- **Room v27 Schema (`AppDatabase` + `MIGRATION_26_27`):**
  - `sms_records`: Offline queue, delivery tracking, unique `(businessId, reference)` index
  - `sms_templates`: Per-business EN/SW templates, unique `(businessId, code)` index
  - `sms_automation_rules`: Post-commit rules with cooldowns & EAT quiet hours (`21:00–07:00`)
  - `sms_business_configs`: Cached non-secret connection health, masked key (`usms_liv...cdef`), approved Sender IDs, and balance snapshot
- **Background Sync (`SmsSyncWorker` & `SmsSyncScheduler`):**
  - Drains `LOCALLY_QUEUED` and due `AWAITING_RETRY` rows when `NetworkType.CONNECTED`
  - Handles UPESI `503 sending_paused` with 5-minute backoff (`nextAttemptEpochMs`), preserving the original `reference`
  - Refreshes non-terminal `QUEUED`/`PROCESSING`/`SENT` delivery statuses via gateway polling
- **Non-Blocking POS Event Hooks:**
  - `PosViewModel.submitSale` -> `SALES_RECEIPT`
  - `PosViewModel.evaluateLowStockAlertsAfterChange` -> `LOW_STOCK_ALERT`
  - `BusinessSuiteViewModelDelegate.saveSaleDocument` -> `INVOICE_NOTIFICATION`
  - `BusinessSuiteViewModelDelegate.recordPartyPayment` -> `PAYMENT_CONFIRMATION` / `PARTIAL_PAYMENT`
  - `DebtReminderMonitorWorker` -> `DEBT_REMINDER`
  - `CrmSupplyScreen` / `CustomerDebtCommandPanel` / `CustomerDebtLedgerDialog` -> explicit `UPESI SMS` follow-up action
