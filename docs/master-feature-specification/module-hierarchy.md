# Module Hierarchy & Configurable Packaging

Universal POS uses a **modular monolith** layered by 5 activation gates so a small retail shop never sees enterprise ERP clutter:

1. **Core Kernel (`CORE_REQUIRED` — 44 specs):** Identity/RBAC, Multi-Tenant Business Context, Sales/POS, Product Catalog, Stock Movements, Procurement, Customer/Debt, Double-Entry Accounting, Reports, Offline Room v32 + 6-Queue Sync, Encrypted Backup/Restore.
2. **Industry Capability Union (`BUSINESS_TYPE_CONFIGURABLE` — 13 specs):** Driven by `IndustryCapabilityResolver.kt` across **18 `IndustryProfile` presets** and **33 `IndustryCapability` keys**:
   - `RETAIL`, `SUPERMARKET`, `WHOLESALE`, `RESTAURANT`, `HOSPITALITY`, `PHARMACY`, `HEALTHCARE`, `HARDWARE`, `FASHION`, `ELECTRONICS`, `MANUFACTURING`, `DISTRIBUTION`, `LOGISTICS`, `STATIONERY`, `STATIONERY_AND_SERVICES`, `SERVICES`, `ECOMMERCE`, `AGRICULTURE`.
   - **Rule:** Capability visibility **never** grants RBAC permission.
3. **Subscription / Enterprise Tier (`SUBSCRIPTION_TIER` — 23 specs):** Bulk Ops Studio, ETL Import Studio, BI Copilot, Zero-DCL Plugin SDK, Compliance Center, Trust KYC/KYB, Digital Twin, Profit Protection, Tally XML, Multi-Branch Transfers, Treasury, Year Close.
4. **External Provider Adapters (`EXTERNAL_PROVIDER_REQUIRED` — 8 specs):** Live Mobile Money APIs, TRA EFD/VFD, Card Acquirers, UpesiSMS Gateway/Reseller, WhatsApp Business Cloud API, Marketplace APIs, n8n Webhooks.
5. **Next Phase (`NEXT_PHASE` — 2 specs):** Self-Checkout Kiosk, Franchise HQ Royalties & Intercompany Billing.
