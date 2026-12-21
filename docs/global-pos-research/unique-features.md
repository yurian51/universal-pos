# Unique Vertical Features Discovered (Global 105 Audit)

Only capabilities verified from researched sources are listed — never invented to inflate count.

| ID | Discovered Feature | Source Platform(s) | Business Value | Complexity | Include in Universal POS? | Status |
| --- | --- | --- | --- | --- | --- | --- |
| UNQ-01 | **Ream-to-Sheet (500 Sheets) & Print Cost/Wastage** | East Africa Stationery need *(differentiator)* | Very High (TZ) | Medium | **Yes — Core Differentiator** | `IMPLEMENTED_AND_VERIFIED` (`PaperCalculationEngine.kt`) |
| UNQ-02 | **EBT/eWIC, Bottle Deposits & Scanner-Scales** | IT Retail | Medium (Grocery/US) | High | `NEXT_PHASE` (Scale only for TZ) | `PARTIALLY_IMPLEMENTED` (`ScaleBarcodeParser` EAN-13 + UI ready; US EBT/eWIC out of scope for TZ) |
| UNQ-03 | **AI Invoice Scanning (OCR → PO/Stock)** | IT Retail | High | Medium | Yes (`mlkit.text.recognition` already in repo!) | `PARTIALLY_IMPLEMENTED` (`InvoiceOcrToPoMapper.kt` + `VerticalOperationsV4Tab` UI) |
| UNQ-04 | **Direct Store Delivery (DSD) & Vendor Allowances** | LOC Software | Medium–High (Supermarket) | High | Yes (`SUBSCRIPTION_TIER`) | `PARTIALLY_IMPLEMENTED` (`DsdReceivingEngine` + `DSD & Billing` UI card) |
| UNQ-05 | **Case vs Single Bottle Mixed Pricing + Age ID Scan** | Bottle POS | High (Liquor/Wholesale) | Low–Medium | Yes (Wholesale/Retail unit tier) | `PARTIALLY_IMPLEMENTED` (`CaseUnitPricingEngine` + UI calculator; age scan pending) |
| UNQ-06 | **Board-Foot / Lineal Cut-Length Conversion** | RockSolid MAX, Celerant | High (Hardware/Timber TZ) | Medium | Yes (`CUT_LENGTH_UNITS` capability) | `PARTIALLY_IMPLEMENTED` (`CutLengthEngine` + UI calculator) |
| UNQ-07 | **ABC Inventory Velocity Analysis & Auto-Order Drafts** | KORONA POS | High | Medium | Yes (`LocalAutomationEngine` + BI) | `PARTIALLY_IMPLEMENTED` (`AbcVelocityEngine` + live sales UI) |
| UNQ-08 | **Revenue-Scaled Free Starter Billing (€0 < threshold)** | Tebi | Very High (SME TZ adoption) | Medium | Yes (SaaS Pricing Model) | `PARTIALLY_IMPLEMENTED` (`SaasTierBillingEngine` + `DSD & Billing` UI; live gateway pending) |
| UNQ-09 | **No-Show Deposit Protection & Bookable Resources** | Fresha, Vagaro | High (Salon/Clinic) | Medium | Yes (`SERVICE_ORDERS` / `APPOINTMENTS`) | `PARTIALLY_IMPLEMENTED` (`AppointmentBookingEngine` + `Appointments` UI card) |
| UNQ-10 | **Medication Sync (Med Sync), MTM & Multi-Lang Counseling** | PioneerRx, PrimeRx | High (Pharmacy) | High | Optional (`PHARMACY` tier) | `PARTIALLY_IMPLEMENTED` (`MedSyncEngine` + EN/SW counseling UI; EHR pending) |
| UNQ-11 | **Separate Contact Phone vs Mobile Money SIM + Combined Debt Reminder** | East Africa Market (TZ) | Critical (TZ) | Low | **Yes — Core** | `IMPLEMENTED_AND_VERIFIED` |
| UNQ-12 | **Zero-DCL SHA-256 Plugin Manifest Sandbox** | Universal POS V4 *(differentiator)* | High (Play Policy & Security) | High | **Yes — Core Platform** | `IMPLEMENTED_AND_VERIFIED` (`EnterpriseV4P1EnginesTest`) |
