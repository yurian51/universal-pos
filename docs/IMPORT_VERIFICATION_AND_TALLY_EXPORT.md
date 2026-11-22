# Data Import, Verification and Tally Export

## Product spreadsheet import

The Inventory screen's Excel/CSV import flow is staged:

1. The user selects a spreadsheet through Android's document picker.
2. The parser converts product rows into import candidates.
3. The import validation engine checks required identity fields, SKU/barcode collisions, non-negative monetary values and stock, and supported tax values.
4. The preview displays accepted and rejected counts, a sample of accepted products, and row-numbered rejection reasons.
5. The user explicitly confirms before the existing audited product-save workflow runs.

The pending preview is scoped to the active business. Cancelling does not persist any product. Import persistence is still performed by the repository and its existing Firestore/offline handling; this UI does not claim an all-or-nothing multi-row database transaction.

## Data verification

The Settings > Data Verification screen runs a read-only scan over the currently loaded products, sales, purchases, customers, suppliers and journal entries. Findings are classified as Critical or Warning. It does not silently repair or delete records.

The scan is bounded by the data currently loaded into PosUiState; it is not a remote full-history audit or a server-side integrity attestation.

## Tally XML export

Settings > Tally XML Export creates a Tally import envelope containing Journal vouchers from the currently loaded journal entries. Each exported voucher preserves its journal number, date, narration and ledger names with debit/credit amounts.

- Money is emitted from minor units at two decimal places.
- Missing dates, invalid lines and unbalanced entries are skipped and reported.
- Ledger names must be present; account codes are not substituted as ledger names.
- The export is a client-generated file. It does not connect to a Tally installation or confirm that Tally accepted/imported the file.
- The user must map or create matching ledger names in the target Tally company before import.

## Financial year close review

Settings > Financial Year Close is a read-only pre-close review. It checks the selected period's journal line integrity, debit/credit totals, Trial Balance and Balance Sheet. It does not create closing entries or enforce a closed-period lock. Formal close remains unavailable until server-side period locking, immutable snapshots, closing journals and backdated-write enforcement are implemented and tested.
