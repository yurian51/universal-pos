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


## Implementation progress on the feature branch

The following source changes have been made on `feat/universal-pos-messaging-engine-2026-12-21` (not merged to `main`):

- Added an Android retry policy capped at three total provider submissions, including a hard cap for older records whose persisted retry setting was higher.
- Added a backend retry policy capped at three total submissions; the configurable backend retry count can reduce but cannot exceed that cap. The example environment now defaults to two retries after the first attempt.
- Added an independent message-language resolver: explicit per-message choice, then customer preference, then Kiswahili.
- Added `Customer.preferredMessageLanguage` with a Kiswahili default.
- Added single-message language controls and bulk-campaign language resolution per recipient, with separate Swahili and English template bodies.
- Changed the template editor's initial editing language to Kiswahili without changing the app UI language.
- Added localized full-date formatting (for example, `25 Desemba 2026` / `25 December 2026`) and tests for valid/invalid date input.
- Removed the fabricated `Leo` / `Today` due-date sample from compose variable maps. Unresolved placeholders now block sends.
- Added tenant business phone/secondary phone to eligible single and bulk message variables as the initial support-contact source.
- Expanded debt template variables and added a combined debt summary template in Android and backend registries.
- Added combined debt reminder composition that joins all open sales for the customer, excludes fully paid sales, calculates debt age and overdue days, and includes each debt's full due date in the detail string.
- Decoupled the automated sale receipt language from the application locale and pass customer preference and tenant support contact to the automated event sender.
- Added backend rejection for unresolved template variables before provider submission.
- Added focused unit tests for retry policy, language resolution, full-date formatting, unresolved variables, and combined debt aging.

## Remaining work before implementation can be considered complete

- Add a customer-profile UI and authorized persistence flow for changing the saved preferred message language; the model and send-time resolver exist, but the preference editor is not yet complete.
- Add a dedicated business support phone/WhatsApp settings UI and enforce footer policy centrally for every customer-facing category; the current compose path uses the business phone with secondary-phone fallback.
- Complete the full Swahili-first catalogue for every requested module and ensure the backend and Android template registries stay in sync.
- Implement tenant-editable hybrid reminder schedules, including the seven/three/one-day and overdue rules, with persisted execution/idempotency records.
- Reconcile the Room runtime version (29) against the checked-in exported schema artifact (30) before any schema migration.
- Complete the remaining template versioning, campaign governance, analytics, provider reconciliation, and multi-channel adapters.
- Run Android and backend tests plus regression/security gates. GitHub Actions runs created during this work have shown runner startup failures with zero steps in several jobs; this is an infrastructure/runner issue until a job actually starts and reports a source-level failure. Re-run the gates and inspect their logs before treating them as passed.

No production SMS was sent and no production deployment was performed.


### Additional implementation updates

- Added a shared support-footer policy. Customer-facing SMS categories append the tenant's normalized support phone when it is not already present; OTP, security alerts, and internal low-stock alerts are exempt.
- Single-message and bulk previews now include the footer before calculating SMS segments and estimated cost.
- The backend validates that customer-facing single and bulk SMS include a Tanzanian contact number, in addition to rejecting unresolved template variables. The Android app appends the configured tenant contact; backend-side lookup to prove that a supplied number belongs to the tenant remains outstanding.
- Added bilingual debt-detail variables so a bulk campaign can render each recipient's debt detail in the selected language, including explicit per-message English override.
- The single-message composer resolves open debts from current sales, reconciles their total against the customer aggregate balance, and blocks debt templates when records cannot be reconciled.
- The bulk composer automatically changes a selected single-debt reminder to the combined debt-summary template when any selected recipient has multiple open debts.
- Debt aging detail now distinguishes an unverified due date from a genuine zero-day overdue state.
- Scheduled debt reminder work can run independently of push-notification display; SMS dispatch remains gated by the tenant's enabled SMS automation rule.

### Latest verification observation

The latest Android release workflow and Quality Gates reruns still terminate before any job step starts (the Android job has an empty step list; the Quality Gates rerun returned no jobs). This remains an infrastructure/runner startup failure, not a passing test result and not a source-level test failure. Build and test status is therefore **unverified** until GitHub Actions can execute actual steps.


### Template catalogue expansion

- Expanded the Android and backend default registries to 38 matching template codes.
- Added templates for debt clearance/statements, pending and reversed payments, out-of-stock and stock receipt alerts, purchase orders, supplier payments, loyalty rewards, subscription lifecycle, SMS wallet and campaign notices, backup outcomes, staff tasks, attendance, payroll, system maintenance, and account recovery.
- Added an explicit `INTERNAL_ALERT` category so internal tenant notifications are not forced to use a customer business-support footer.
- Added the new variables to the Android registry and sample preview values.
- Added a test that every placeholder in every default Android template is registered, and tests that customer-facing default templates include support contact in both languages.
- Verified by source comparison that Android and backend template code sets currently match (38 unique codes each), with no duplicate template codes.


## Follow-up execution (10:20 EAT)

- Added customer message-language preference to the actual `Customer` Firestore model (not the user profile) and exposed Kiswahili/English selection in the CRM customer editor.
- Connected the saved preference to the existing single-recipient and bulk-recipient language resolver.
- Connected the tenant's existing SMS reminder and push reminder settings to the manual debt-check worker invocation.
- Added recurring six-hour debt-monitor scheduling after successful business-settings saves. The scheduler cancels its unique work when both channels are disabled.
- Moved worker quiet-hours evaluation to the tenant's configured timezone rather than the device timezone.
- Added a strict aggregate balance reconciliation guard to scheduled combined debt reminders. The worker will not send a calculated summary when loaded open sales do not reconcile to the customer's stored outstanding balance.
- Added a test covering that mismatch guard.
- Removed fabricated support phone and support email values from template preview variables.

Verification remains blocked by GitHub Actions runner startup failures: latest attempts failed with empty step lists, and no test commands executed. Failed jobs were retried; the retry status must be checked again before any verification claim.


### Reminder activation note

- The recurring WorkManager schedule is controlled by the tenant's Business Settings SMS/push reminder toggles.
- Actual SMS dispatch is also gated by the tenant's `DEBT_REMINDER` rule in Messaging → Automations. Both the channel toggle and the automation rule must be enabled; this prevents a scheduled worker from sending when the tenant has not enabled that message automation.
