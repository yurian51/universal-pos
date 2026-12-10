# Vyapar Feature Parity and Channel Sharing

Reviewed on 2026-12-05 against Vyapar's public [invoicing](https://vyaparapp.in/free/invoicing-software), [inventory](https://vyaparapp.in/free/inventory-management-software), and [POS](https://vyaparapp.in/free/pos-billing-software) feature pages. This is a comparison of public product claims with Universal POS source code, not a claim about every paid plan, private API, or future Vyapar release.

## Public feature comparison

| Vyapar capability | Universal POS status |
|---|---|
| POS billing, discounts, tax calculation, payment modes, sales history | Implemented, with deterministic money calculations, split/partial payments, refunds, and exchanges. |
| Stock updates, low-stock monitoring, warehouses, suppliers, purchase orders, stock counts, and adjustments | Implemented across inventory, CRM/supply, and reporting workflows. |
| Barcode scanning and product labels | Camera/USB barcode scanning is supported. Barcode sticker PDFs now render standards-based Code 39 for supported product barcodes/SKUs; unsupported or too-long values are identified rather than printed as fake scannable stripes. |
| Invoices, quotations/pro-forma, delivery documents, recurring invoices, and payment follow-up | Implemented. Invoice and reminder text can be shared from the Android chooser; a phone-prefilled WhatsApp shortcut is included when a recipient number is supplied. |
| Offline billing, multiple users, and multi-location operations | Offline-first local queues and sync, role-based access, branches, and warehouses are implemented. |
| Customer/supplier balances, accounting, and business reports | Implemented with double-entry journals, financial statements, receivable/payable aging, and exports. |
| Custom item attributes and industry workflows | Product custom fields, variants, batch/expiry attributes, and configurable industry profiles are available. |
| Stock valuation using FIFO purchase lots | **Not implemented.** Current stock valuation uses the product's stored purchase cost; batch/expiry fields do not constitute a remaining-quantity lot ledger. |
| India GST returns, GST e-invoice IRN issuance, and e-way bill submission | **Not equivalent or production-connected.** Universal POS targets Tanzania/East Africa first. TRA/KRA/URA fiscal engines expose readiness/status boundaries; official credentials and fiscal services are required before real submission. |

## Sharing across WhatsApp, Telegram, Facebook, and other apps

Text shares use Android's system chooser, so installed apps that accept `text/plain`—for example WhatsApp, Telegram, Facebook/Messenger, email, and SMS apps—can be selected by the user. For an explicit international phone number, the chooser also offers a WhatsApp deep link with the message and number prefilled; local numbers are not guessed because the business country may differ. Invoice files continue to use Android's file-sharing chooser.

This is user-directed sharing, not server-side messaging or publishing. Universal POS does not sign in to a customer's social accounts, read contacts, auto-send messages, or publish to a Facebook feed. Official WhatsApp Business, Telegram Bot, or Meta Graph API delivery requires separately configured official providers, consent, and credentials; it must not be reported as active merely because an app is installed.

## Login provider readiness

The login screen supports email/password sign-in and account creation, with Google Sign-In as an alternative. New email/password accounts receive a Firebase verification email and must verify it before accessing tenant data; unverified users are signed out. Password reset is also available from the sign-in tab. Firestore rules continue to require a verified email for password-provider accounts and accept Firebase's Google provider identity. These rules do not make tenant data public or permit unverified users to bootstrap a workspace.

Firebase Console must have Email/Password and Google providers enabled. Google sign-in also requires a matching Android app registration, OAuth signing certificate fingerprints, and a Google Services configuration that supplies `default_web_client_id`. Production release scripts require the Firebase configuration secret; this repository does not contain production OAuth secrets, so sign-in must still be verified against the configured Firebase project.

Product barcode labels can print supported Code 39 values alongside the app's product-provenance QR. Each tenant can choose whether its uploaded business logo is embedded in generated QR artwork from receipt settings; logos are off by default. Receipt QR generation uses the same genuine QR encoder, and barcode values outside the supported Code 39 alphabet remain clearly marked rather than presented as scannable.

## Existing Universal POS differentiators

The codebase already includes functionality beyond the public Vyapar feature pages reviewed here: offline/idempotent sync recovery, tenant-scoped permissions and audit trails, double-entry statements, multi-currency handling, East African mobile-money/fiscal integration boundaries, encrypted backup, automation workflows, and business intelligence/AI engines.

## High-value follow-up for literal parity

1. Add a transactional, append-only inventory-lot ledger and implement FIFO costing for receipts, sales, returns, transfers, and stock valuation.
2. Select a target tax jurisdiction before implementing production e-invoice, tax-return, or transport-document submissions.
3. Configure official messaging providers only after business consent, API ownership, webhook verification, and credential storage are in place.
