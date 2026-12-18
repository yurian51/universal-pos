# UNIVERSAL TRUST 1.0 — Engineering & Compliance Verification Report

## 1. Module Overview
Universal Trust 1.0 integrates end-to-end **KYC (Know Your Customer)**, **KYB (Know Your Business)**, **UBO/Director ownership disclosure**, **encrypted local & cloud document vaulting**, **assistive on-device OCR**, **explainable AML/KYC risk scoring**, **Maker-Checker review workflows**, **PDPA 2022 data subject rights (DSR)**, and **append-only audit logging** directly inside Universal POS.

## 2. Core Components & Architecture
- **Domain Engine (`app/src/main/java/space/altavox/domain/trust/`):**
  - `UniversalTrustModels.kt`: Typed enums (`TrustVerificationStatus`, `TrustCaseType`, `TrustSubjectScope`, `TrustDocumentType`, `LegalEntityStructure`, `TrustRiskLevel`, `TrustVerificationMethod`, `TrustProviderKind`, `TrustProviderMode`, `TrustDraftSyncState`, `TrustRetentionBasis`, `DataSubjectRequestType`) and immutable evaluation/policy models.
  - `UniversalTrustStateMachine.kt`: Transition validator enforcing Maker-Checker isolation, mandatory rejection reasons (>= 6 characters), and invariants preventing offline drafts, OCR extraction, or sandbox checks from granting `VERIFIED` status. Includes `canProceedWithPosCheckout` ensuring core POS cash/card/mobile checkout is never blocked.
  - `UniversalTrustRiskEngine.kt`: Deterministic scoring engine (0–100) evaluating sanctions/watchlist flags, duplicate SHA-256 hashes/document numbers across profiles, expired/expiring documents, OCR vs submitted mismatches, missing UBO or >100% ownership sums, frequent ownership changes, and compliant Compliance Officer overrides.
  - `UniversalTrustOcrParser.kt`: Regex and label parser extracting Tanzania NIDA (`19920514-12345-00001-12`), TRA TIN (`123-456-789`), BRELA registration, business licences, passports, and ISO/DMY dates while enforcing `grantsVerification = false`.
  - `UniversalTrustAdapters.kt`: `StandardTrustProviderAdapter` + `TrustProviderAdapterRegistry` supporting `DISABLED`, `MANUAL_VERIFICATION`, `SANDBOX` (explicitly non-binding), and `PRODUCTION` (failing closed unless server credentials/endpoints exist, and requiring explicit biometric consent for `FACE_LIVENESS_PROVIDER`).
- **Encrypted Vault, OCR Service, Repository & Sync (`app/src/main/java/space/altavox/data/trust/` & `nativebridge/services/`):**
  - `UniversalTrustVault.kt`: Magic-byte verification (`JPEG`, `PNG`, `WEBP`, `PDF`), 5 MiB limit, MIME spoofing check, SHA-256 content hashing, salted identifier hashing (`UT_ID_V1:...`), masking (`1992****12`), AES-256-GCM sealing via `AndroidKeystoreVault`, and overwrite-before-delete shredding (`secureDeleteEncryptedFile`).
  - `UniversalTrustOcrService.kt`: ML Kit on-device text recognition wrapper with bounded downsampling.
  - `UniversalTrustRepository.kt`: Local Room transactions, Firestore case submission, encrypted Storage upload, WorkManager synchronization, PDPA DSR handling (with 5-year AML retention hold on `VERIFIED` cases), and POS credit-gating check.
  - `UniversalTrustSyncWorker.kt`: Connectivity-constrained WorkManager background sync for encrypted drafts, metadata, and audit trails.
- **Database Schema (`AppDatabase.kt`, `TrustEntities.kt`, `UniversalTrustDao.kt`):**
  - 18 `trust_*` tables introduced in `MIGRATION_23_24`, verified against exported schema `24.json` and preserved intact in `25.json`.
- **UI & Navigation (`ui/screens/trust/`, `PosScaffold.kt`, `MenuHubScreen.kt`, `VoiceAndIdentityOverlays.kt`, `shared_invoice_paths.xml`):**
  - `UniversalTrustHostScreen`, `UniversalTrustDashboard`, `TrustRegistrationScreens`, `TrustDocumentScreens`, `DocumentCaptureScreen` (with `trust_cam` FileProvider path), `BusinessOwnershipScreen`, `TrustReviewScreens`, `TrustRiskComplianceScreens`, `TrustGovernanceScreens`, and `UniversalTrustViewModel`.
  - Integrated into `PosNavDestination.UNIVERSAL_TRUST`, Menu Hub (`Workspace & Settings`), and RBAC-gated `GlobalCommandSearchDialog`.
- **Firebase Backend (`firestore.rules`, `storage.rules`, `functions/universal-trust-core.js`, `functions/index.js`):**
  - Zero-trust Firestore rules preventing client spoofing of `VERIFIED`/`REJECTED`, `nationalIdRaw`, or provider secrets.
  - Private per-tenant Storage vault path (`/users/{uid}/businesses/{businessId}/trust_vault/{caseId}/{docFile}`, 5 MiB + GCM ceiling).
  - Server-authoritative Cloud Functions (`reviewTrustCase`, `runTrustProviderCheck`, `submitTrustDataSubjectRequest`) enforcing RBAC (`TRUST_APPROVE_CASES`), Maker-Checker, fail-closed `PRODUCTION` checks (`UNIVERSAL_TRUST_<PROVIDER>_TOKEN` in `process.env`), and 5-year AML erasure holds.

## 3. Verified Security & Compliance Invariants
- Offline drafts, local OCR extraction (`LOCAL_OCR_ASSISTED`), and sandbox checks (`SANDBOX_SIMULATION`) cannot transition a case to `VERIFIED`.
- Submitters cannot self-approve their own KYC/KYB submissions (`MAKER_CHECKER_VIOLATION`).
- `CASHIER` cannot access Trust screens or approve cases; `VERIFICATION_AGENT` can prepare/review without approving; `COMPLIANCE_OFFICER` holds review, approval, risk-override, document-decryption, and policy permissions.
- Core cash/mobile/card POS checkout always proceeds independently of KYC/KYB verification state.

## 4. Verification Results
- **Android Build:** `compile_applet` succeeded; `./gradlew :app:assembleDebug` succeeded; `./gradlew :app:kspDebugKotlin --rerun-tasks` succeeded with zero Room FK index warnings.
- **Kotlin JVM & Robolectric Trust Tests:**
  - `UniversalTrustDomainTest`: **6/6 passed** (`stateMachine_enforcesMakerCheckerOfflineInvariantOcrAndRejectionReason`, `posCheckoutProtection_neverBlocksCashSalesEvenWhenCreditGated`, `riskEngine_scoresUboViolationsWatchlistDuplicatesAndHumanOverrides`, `ocrParser_extractsTanzaniaIdsDetectsMismatchesAndNeverGrantsVerification`, `providerAdapters_failClosedInProductionAndEnforceBiometricConsent`, `rbacRoles_isolateCashierAgentAndComplianceOfficerPermissions`).
  - `UniversalTrustVaultTest`: **2/2 passed** (`encryptDocumentBytes_enforcesMagicBytesSizeLimitAndRoundTripDecryption`, `identifierMaskingAndHashing_normalizesFormattingAndHidesPii`).
- **Node Backend Trust Tests:**
  - `functions/universal-trust.test.js`: **6/6 passed** (RBAC isolation, Maker-Checker enforcement, OCR/Sandbox/offline denial, rejection reason requirement, fail-closed production provider + biometric consent gate, PDPA erasure AML 5-year hold).
