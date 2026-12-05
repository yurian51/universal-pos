# Universal POS — Security Findings

## Scope and limitations

This is a source-based review of the current checkout's authentication/authorization boundaries, payment callback helper, Firestore rules/tests, and existing security documentation. It is not a penetration test, a Firebase Console inspection, or proof of production configuration. No credentials or customer data were accessed.

The Android Kotlin compile passed. The Cloud Functions unit suite passed 29 tests; 3 emulator-dependent tests were skipped. The Firestore emulator started but the rule test process could not load `@firebase/rules-unit-testing`, so no claim is made that the current rules test suite passed. Flutter analysis was unavailable because the Flutter CLI was not installed/on PATH.

## Findings

### S-01 — Payment callback duplicate guard is process-local

- **Finding ID:** S-01
- **Severity:** Medium
- **File path:** `app/src/main/java/space/altavox/domain/finance/PaymentAdapter.kt`
- **Relevant lines:** 193-237
- **Actual observed behavior:** `PaymentGatewayRegistry` stores processed callback identifiers in a mutable in-memory set. The guard can reject a repeated identifier during the current process lifetime, but it does not persist the idempotency record or establish server-authoritative uniqueness.
- **Reproduction procedure:** Call the registry's callback-marking method with a provider reference, recreate the process/registry, then submit the same reference. The in-memory set is empty after recreation.
- **Business impact:** A callback consumer that relies only on this helper can process a replay after restart or on another instance, potentially duplicating a payment/refund transition.
- **Recommended correction:** Enforce callback idempotency at the trusted server boundary using a durable unique provider-event key and a transaction that records the event and applies the financial transition atomically. Keep client-side state as a UX aid only.
- **Verification method:** Add server integration tests for exact replay, concurrent replay, process restart, and provider-event reuse with conflicting payloads; assert one financial transition and an auditable rejection for conflicts.
- **Current status:** Open; no evidence here establishes whether every caller also performs a durable server check.

### S-02 — Historical Firebase Android client configuration requires maintainer action

- **Finding ID:** S-02
- **Severity:** Low (operational exposure; client key is not an authorization credential)
- **File path:** `SECURITY.md`
- **Relevant lines:** `SECURITY.md:21-23`
- **Actual observed behavior:** Repository security documentation records a Firebase Android client configuration in Git history. It distinguishes this public client configuration from service-account credentials and recommends API-key restrictions or rotation.
- **Reproduction procedure:** Review the history identified in `SECURITY.md` and verify the corresponding API-key restrictions in Google Cloud Console. Do not copy the key into logs or this report.
- **Business impact:** An unrestricted public project API key can be abused for quota/billing exhaustion or unintended API access. Firestore authorization must continue to rely on security rules and verified identity, not secrecy of this client key.
- **Recommended correction:** Restrict the key by package/signing fingerprints and required APIs, rotate if the restrictions cannot be confirmed, and keep privileged credentials out of Git.
- **Verification method:** Maintainer confirms Console restrictions/rotation and CI secret scanning passes on the full relevant history.
- **Current status:** External maintainer action required; no privileged credential was observed in this review.

### S-03 — Firestore rules verification is blocked in this environment

- **Finding ID:** S-03
- **Severity:** Medium (verification gap)
- **File path:** `firestore.rules`, `firestore.test.js`, `package.json`
- **Relevant lines:** `package.json:13`; `firestore.test.js:5` and `firestore.test.js:2923-2962`
- **Actual observed behavior:** The Firestore emulator started, but `node --test firestore.test.js` failed before assertions with `Cannot find module '@firebase/rules-unit-testing'`. Rules coverage therefore remains unverified for this worktree.
- **Reproduction procedure:** Run `npx --yes firebase-tools@13.35.1 emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"` in the current environment without restoring root npm dependencies.
- **Business impact:** Recent tenant and platform-entitlement rule changes lack a passing emulator result in this validation session; a compile or Functions unit test does not prove Firestore rule behavior.
- **Recommended correction:** Restore the exact root lockfile dependencies with `npm ci`, rerun the emulator suite, and fix any assertion or rules compilation failures.
- **Verification method:** Full Firestore emulator test suite passes from a clean dependency install, including cross-tenant denials, active-member checks, and platform entitlement field restrictions.
- **Current status:** Blocked by missing local dependency; not evidence of a rules bypass.

## Controls observed

- Firestore rules use verified identity and active business membership checks, granular permissions, immutable financial/audit records in selected collections, and a `platform_admin` custom claim.
- The platform entitlement update helper restricts changed fields and is covered by a Firestore test in source.
- Android includes an Android Keystore AES-GCM vault implementation.

These are source observations, not proof that Firebase, release signing, or production app configuration is correctly deployed.
