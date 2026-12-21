# Universal POS Messaging Engine — Baseline Audit

**Audit date:** 2026-12-21  
**Repository:** `yurian51/universal-pos`  
**Audited ref:** `main` at `669fdd3a059048537c14b9fa64fd80117a72e2d2`  
**Working branch:** `feat/universal-pos-messaging-engine-2026-12-21`

## Scope and evidence

This is a source-level baseline inspection. It is not a claim that Android, backend, or production integrations were executed. The working branch was created from the current `main`; the existing open draft PR #44 is left untouched.

## Confirmed existing capabilities

- Android SMS domain includes bilingual default templates, placeholder rendering/validation, SMS segmentation, language detection, sensitive-content scanning, and duplicate-send checks.
- Android SMS persistence already has records, templates, automation rules, business gateway configuration, queue/retry fields, and delivery status tracking.
- Android integrates with the UPESI gateway through `SmsRepository` and `UpesiSmsGatewayClient`.
- A debt reminder monitor exists and computes overdue invoice counts, due-today counts, missed promises, and total overdue balances for local notifications.
- A backend SMS module exists with UPESI provider integration, tenant authorization, template CRUD, bulk send, message history, and retry queue processing.
- Backend default templates currently store Swahili and English bodies.
- Existing Android tests cover SMS segmentation, template rendering, queue behavior, and sensitive-content checks.

## Confirmed gaps against the approved specification

1. **Message language is coupled to application language in the Android compose UI.** Template selection uses the screen's `isSwahili` flag, so changing app language also changes the message body language. There is no independent per-message language control in the inspected compose flow.
2. **Customer language preference is not modelled in the inspected `Customer` Firestore data class.** Bulk targets also do not carry a language preference, and the bulk compose flow currently renders one body for all recipients.
3. **The single and bulk compose flows currently inject `Leo` / `Today` as a due-date sample value.** That is not a real customer due date and must not be sent as transaction data.
4. **Android SMS records default `maxRetries` to 5.** The dispatch path compares retry count against that field, which exceeds the approved three-total-attempt policy.
5. **Backend retry policy is configurable up to 8 retries and defaults to 4.** The service uses a retry-count comparison that can permit more than three total attempts. This needs a hard platform cap of three total submission attempts.
6. **The default template registry is bilingual but relatively small.** It needs expansion and consistent Swahili-first wording, while retaining English alternatives.
7. **The existing template variable registry does not yet include the full approved debt summary set**, including debt age, days overdue, remaining balance, combined debt count, overdue debt count, and total outstanding balance.
8. **Support contact is represented by a generic `support_contact` placeholder in parts of the Android template engine.** There is no demonstrated end-to-end mandatory tenant business-support-footer policy across all customer-facing message categories.
9. **The existing debt reminder worker is a local notification monitor.** The inspected worker does not establish the complete approved scheduled SMS reminder lifecycle, including combined debt aggregation and per-customer language resolution.
10. **Room schema artifacts require reconciliation before adding migrations.** The runtime source declares `APP_DATABASE_VERSION = 29`, while an exported `30.json` schema artifact is also present. No new Room migration should be added until this mismatch is explained and the canonical schema chain is verified.

## Safe implementation order

1. Fix the language-selection boundary without changing the application locale.
2. Remove fabricated due-date values and add explicit full-date formatting.
3. Enforce three total SMS submission attempts in Android and backend retry paths.
4. Add customer language preference and per-recipient bulk language resolution.
5. Expand and normalize the Swahili-first template catalogue and variable registry.
6. Implement debt aging and combined-debt reminder composition from verified debt records.
7. Add tenant-scoped support identity/footer policy.
8. Add template versioning, schedule policy, delivery reconciliation, and campaign analytics.
9. Reconcile Room schema history before any schema migration.
10. Run focused tests, Android/backend quality gates, regression tests, and security verification.

## Non-negotiable safeguards

- No fabricated dates, balances, debt ages, delivery states, or support numbers.
- Tenant-scoped customer, template, sender, and business identity resolution.
- No retry of confirmed deliveries; unknown provider outcomes must be reconciled before resubmission.
- Promotional consent and opt-out controls remain distinct from transactional notices.
- Existing working modules and the unrelated open PR #44 must not be overwritten.
- No production deployment or live SMS send as part of source implementation verification.
