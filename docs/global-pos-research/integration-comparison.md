# Integration Comparison — Global Benchmarks vs Universal POS

| Integration Layer | Global Leaders Observed | Universal POS Current State (Verified) | Key Gap |
| --- | --- | --- | --- |
| **Card / Terminal Acquirers** | Square, Stripe/WisePOS, Adyen, Shift4, PayPal/Zettle | `PROVIDER_REQUIRED` — registry UI only | Certified acquirer SDK + webhooks |
| **East Africa Mobile Money** | Regional specialists (not native to US/EU leaders) | `PARTIAL` (M-Pesa Hub records) / `PROVIDER_REQUIRED` (live STK) | Vodacom/Airtel/Mixx/HaloPesa live APIs + webhook verification |
| **Fiscalization (Tax Authorities)** | Nordic (`POSBE`, `DiggiPOS`), EU (`SAP`, `GK`) | `PROVIDER_REQUIRED` (TRA-01..03 checklist only) | **TRA VFD/EFDMS** certification & QR/GCN signing |
| **Accounting / ERP** | Odoo, ERPNext, SAP, Dynamics, QuickBooks, Fortnox | **Tally XML export** (`TallyXmlExportScreen.kt`) + built-in double-entry | QuickBooks/Xero/Sage connectors (`PLANNED`) |
| **E-Commerce & Marketplaces** | Shopify POS, Celerant, Hike, Lightspeed | `PARTIAL` (`OnlineStoreScreen.kt`) / `PROVIDER_REQUIRED` (`MarketplaceCatalogEngine`) | Live public storefront & courier webhooks |
| **SMS & WhatsApp** | Phorest, PrimeRx, IT Retail, Bottle POS | Offline queue & templates (`SmsRepository.kt`); Cloud Run client (`UpesiSmsGatewayClient.kt`) | Live Cloud Run deploy, UpesiSMS reseller approval, TCRA Sender ID + Meta WhatsApp BSP |
| **Automation / Webhooks** | KORONA open API, IT Retail open API, Zapier/n8n | `N8nWorkflowTemplateCatalog.kt` + Zero-DCL Plugin SDK | External customer-hosted n8n instance |
