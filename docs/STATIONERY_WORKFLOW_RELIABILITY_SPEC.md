# Stationery Workflow Reliability & Template Studio Specification

Status: implementation contract / acceptance criteria (not a claim that the features are already shipped).

## 1. Certificate and document templates

Deliver ten original, professional stationery templates, each with a preview thumbnail, live sample data, print-safe margins, editable fields, and export/print preview. Template families:
1. Business receipt
2. Tax invoice (clearly non-government-issued)
3. Payment receipt
4. Quotation
5. Delivery note
6. Purchase order
7. Credit note
8. Customer statement
9. Job/work order
10. Stationery stock issue voucher

Do not reproduce TRA certificate artwork, seals, QR codes, TIN certificates, or official government document styling. The uploaded TRA certificate is a visual quality reference only. Templates must identify the issuing business and never imply government issuance.

Acceptance:
- 10 distinct selectable template cards with thumbnails and preview.
- Persist selection per business/document type.
- Preview sample and real transaction data without mutating records.
- Print/PDF output has selectable text, correct page sizing, no clipped footer/QR/barcode, and accessible contrast.
- Template selection has explicit Save/Apply and Cancel.

## 2. Template Studio -> receipt behavior

The current selected template must be persisted as a business-scoped setting with a version and effective timestamp. Studio must not silently imply existing receipts changed.

On Save/Apply show confirmation:
“Template [name] will be used for NEW receipts created after [time]. Previously issued receipts remain unchanged unless you explicitly reprint them using the original or current template.”
Provide actions: Apply to new receipts; Cancel.

At transaction creation, snapshot template ID + template version + rendered business identity fields into the receipt record or immutable receipt payload. Reprint policy:
- Original receipt: render from its stored snapshot.
- Reprint with current template: explicit user action, mark “COPY / REPRINT”, retain original transaction number/date and log operator, time, selected template/version.
- Never alter historical financial transaction data when a template is changed.
- Emit a success/error snackbar and audit entry; handle persistence failure visibly.

Acceptance:
- Settings selection survives app restart and business switch.
- Creating a subsequent sale uses selected template and stable version.
- Existing receipt reprint remains reproducible.
- UI states show Saved/Unsaved, saving, failure, and effective-from time.

## 3. Business card profile integration

Business Card settings must be a dedicated editable preview surface, not merely an isolated profile screen. Save business-card preferences (layout, logo, accent, contact visibility, QR payload, card size) to business-scoped settings. After saving, profile and card preview refresh from persisted state.

Acceptance:
- Open settings -> Business Card -> edit -> preview -> Save -> navigate away/back -> persisted preview remains.
- Show save success/failure and unsaved-change warning.
- QR contains only explicitly selected public business contact/profile fields; no private owner/customer data.

## 4. Paper/ream stock purpose and consumption

Existing paper inventory domain has products, lots, movements, consumptions and office usage. Extend/verify it with explicit stock purpose at lot purchase:
- SALE_STOCK: inventory available for sale (whole ream and sheet/unit sale).
- BUSINESS_OPERATION: internal operational stock (photocopy/printing/typing/office).
- MIXED: explicitly enabled split allocation with auditable transfers; never infer purpose.

Each purchase lot records purchase purpose, purchased reams, sheets per ream (default 500 but configurable per SKU), total sheets, supplier/cost and business/branch. Keep inventory segregated by purpose and expose purpose as a filter/badge.

Actual paper consumption:
- Job entry records input pages, copies, print sides, pages-per-sheet, setup/waste sheets and operator-confirmed actual sheet count.
- Deduct actual sheets by lot allocation, not only theoretical estimate; show estimate vs actual and variance.
- Photocopy/print jobs consume operational-purpose stock unless operator explicitly chooses sale-stock transfer with permission and reason.
- Internal office use must be recorded as OFFICE_USE with department/category, requester/operator, quantity, source lot and note. Automatically deduct; don't create revenue.
- If one ream is fully exhausted, status becomes EXHAUSTED and dashboard says “1 ream exhausted”; partial consumption shows “X sheets consumed; Y sheets remaining”. Do not round a partial ream up to a full ream.
- When actual consumption exceeds available balance, block transaction and show stock shortage, unless authorized manager performs a recorded adjustment/transfer.
- Every mutation creates atomic movement + audit event; idempotency prevents double deduction on retries.
- Reverse/cancel consumption via compensating movement, never delete history.

Acceptance:
- Buy 2 reams (1000 sheets), purpose BUSINESS_OPERATION; record job consuming 1 ream + 23 sheets; remaining is 477 sheets, consumed 523, lot status IN_USE.
- Consume remaining 477; lot status EXHAUSTED; dashboard/report/audit reflect exact totals.
- Purchase for SALE_STOCK does not silently feed office-use accounting.
- Reports reconcile lot purchased = remaining + consumed + wasted + approved adjustment.
- UI shows consumed sheets, estimated reams, exact remaining sheets, exhaustion status and purchase purpose.

## 5. Migration, tests and rollout

- Use Room schema migration; no destructive migration and no defaulting existing lots to an assumed purpose without explicit legacy classification.
- Existing records should be tagged LEGACY_UNCLASSIFIED and prompt manager to classify; do not silently call them sale or office stock.
- Add DAO/repository transaction tests, migration tests, ViewModel state tests and Compose UI tests.
- Test business isolation, branch isolation, concurrent duplicate taps, idempotent retry, reversals, exact ream depletion, settings persistence and receipt version snapshot.
- Build/lint/test the Android app before declaring delivery. Attach verified CI links and summarize any remaining failures.

## 6. Required UX feedback

Every Studio/profile/paper mutation must have:
- disabled/loading state during persistence,
- success message with what was saved and what future records are affected,
- actionable error message on failure,
- audit record where applicable,
- no silent no-op.
