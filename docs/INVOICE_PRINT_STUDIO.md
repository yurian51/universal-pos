# Universal POS — Native Invoice Print Studio

The native Android Invoice Template Studio is the app-facing print configuration surface. It extends the existing Compose screen and keeps the established Kotlin HTML/PDF/thermal renderer as the single source of output.

## Theme catalogue

18 registered styles are exposed through the category gallery:

- Professional: Modern Color Banner, Executive Sidebar, A4 Landscape Pro, Corporate Classic, Executive Dark, Teal Wave, A5 Landscape.
- Minimal: Minimal Executive, A5 Compact, Thermal 80mm, Thermal 58mm.
- Tax focused: Classic Tax Invoice, Double-Border Tally, Dual Tax Ledger, Taxable Value Register.
- Premium: Premium Gradient, Premium Gold, Signature & Acknowledgement.

The tax renderer uses generic Tax 1 and Tax 2 display labels for the split-tax theme. It does not infer jurisdiction or change the underlying transaction tax calculation. The Taxable Value Register adds a taxable-value item column. Tax-inclusive/exclusive behaviour continues to follow the business tax configuration.

## Persistence

Advanced per-business visibility preferences are stored in Business.invoicePrintSettingsJson. This is a backward-compatible optional Firestore string field; older business records use safe defaults. The Compose studio edits a draft and writes the JSON only when the user saves the business settings.

Supported preference keys: showAddress, showEmail, showPhone, showTaxId, showSerial, showItemTax, showItemDiscount, showReceived, showBalance, showPaymentMode, repeatHeader, pageNumbers, and acknowledgement.

## Rendering

- HTML printing uses the existing UniversalInvoiceTemplateEngine buildStyledHtml / buildThermalHtml paths.
- PDF export remains on the existing native PdfDocument renderer. The new visibility JSON preferences are currently applied to the HTML print path; matching every preference in the native PDF drawing path is still pending.
- Thermal 58mm forces 58mm output; Thermal 80mm respects the configured printer width.
- Landscape A4 and A5 use separate page dimensions.
- HTML print output requests repeated table headers and avoids splitting table rows.
- The existing business logo, QR, terms, signature, bank details, tax breakdown, and amount-in-words logic are retained.

## Validation

UniversalInvoiceTemplateCatalogTest checks the 18-style registry, required theme-family counts, case-insensitive style lookup, safe fallback, and amount-in-words handling for zero and large values. Run Android unit tests with: ./gradlew :app:testDebugUnitTest

A full Android build and device/printer validation are still required. The Android/quality workflows reported failure on the draft PR before any job steps ran (runner IDs were 0 and the jobs contained no steps); logs were unavailable, so this is not evidence of a source-level test failure and the runner-side cause remains unconfirmed. Verify WebView pagination, finish native PDF parity for the new preferences, and test ESC/POS cutter / drawer behaviour on supported hardware.
