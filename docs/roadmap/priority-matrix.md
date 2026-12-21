# Priority Matrix (P0–P4)

Scoring scale: `1` (Low) to `5` (Critical).

| Tier | Item | Value | Demand | Comp. Imp. | Complexity | Sec. Risk | Dependencies | Cost |
| --- | --- | ---: | ---: | ---: | ---: | ---: | --- | --- |
| **P0** | Fix `firestore.rules` & `functions/index.js` RBAC drift (`SUPER_ADMIN`, cap 30→64, 2 missing roles) | 5 | 5 | 4 | 2 | **5** | None | Low |
| **P0** | Automated backup restore-drill & cross-tenant access test coverage | 5 | 4 | 4 | 2 | **5** | Room v32, emulator | Low |
| **P1** | Live Mobile Money STK + webhook reconciliation (M-Pesa/Airtel/Mixx/HaloPesa) | 5 | 5 | 5 | 4 | 4 | Merchant APIs + backend | Med |
| **P1** | Cloud Run UpesiSMS Gateway + TCRA/UpesiSMS Reseller Authorization | 5 | 5 | 5 | 4 | 4 | Written auth + TCRA | Med |
| **P1** | TRA EFD/VFD Certified Fiscal Integration | 5 | 5 | 5 | 5 | 4 | TRA cert + API | High |
| **P2** | WhatsApp Business Cloud API receipts & reminders | 4 | 5 | 4 | 3 | 3 | Meta BSP + PDPA opt-in | Med |
| **P2** | ML Kit OCR Invoice → Purchase Order Draft (`UNQ-03`) | 4 | 4 | 4 | 3 | 2 | Existing ML Kit dep | Low |
| **P2** | Revenue-Scaled SaaS Subscription Billing (Tebi-inspired) | 5 | 4 | 4 | 4 | 4 | Live payment gateway | Med |
| **P2** | Loyalty Points Server Ledger & Gift Cards | 4 | 4 | 4 | 3 | 3 | Server atomic balance | Med |
| **P3** | Restaurant Floor Map + LAN/WebSocket KDS | 3 | 3 | 4 | 4 | 2 | Local station sync | Med |
| **P3** | Hardware Cut-Length / Lumber & DSD Allowances | 3 | 3 | 3 | 3 | 1 | `IndustryCapability` | Low |
| **P3** | Pharmacy Clinical (TMDA export, EHR, Med Sync) | 3 | 3 | 4 | 5 | 5 | PDPC sensitive data | High |
| **P4** | Franchise HQ Royalties & Intercompany Consolidation | 3 | 2 | 3 | 5 | 4 | Multi-entity GL | High |
| **P4** | Self-Checkout Kiosk Mode | 2 | 2 | 3 | 4 | 3 | Kiosk lock + card SDK | High |
