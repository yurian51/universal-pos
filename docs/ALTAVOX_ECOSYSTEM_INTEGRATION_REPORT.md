# Universal POS × Altavox Tech Ecosystem Integration Report

## 1. Workspace Scope & Integrity Disclosure

This workspace (`/app/applet`) contains the **Universal POS** repository (Android Kotlin/Compose app, Cloud Functions v2, Firestore Security Rules, CI/CD workflows, release manifest scripts, and AI Data Analyst service).

The external website repository **`https://github.com/yurian51/altavox-tech`** (`https://altavox.space`) is **not** present in this container workspace, and there is no Git remote/SSH/Firebase deploy token or Android Emulator/ADB attached here. Accordingly:

- All changes to Universal POS, Cloud Functions, Firestore Rules, release scripts, and CI workflows are **directly implemented** in this workspace.
- No edits were made to `https://github.com/yurian51/altavox-tech` (marked `BLOCKED` by workspace isolation).
- Instead, Section 4 below supplies the **exact verified data contract, Firestore schema, and callable API contract** ready for `altavox-tech` (`altavox.space`) to consume without fabrication.

---

## 2. Capability Classification Matrix

| Capability | Classification | Verified Evidence |
| :--- | :--- | :--- |
| Stationery Studio v2: Machine Meter & Leakage Guard (`reconcileMachineMeter`) + `PaperRepository.recordMachineMeterCheck` audit log & outbox | **IMPLEMENTED / TESTED** | `StationeryStudioEngine.kt`, `PaperRepository.kt`, `PaperViewModel.kt`, `StationeryMachineMeterCard.kt`, `StationeryStudioEngineTest.kt` |
| Stationery Smart Quoter: Bilingual EN/SW Share Quote (`Intent.ACTION_SEND`) | **IMPLEMENTED / TESTED** | `StationeryStudioEngine.formatCustomerQuoteSlip`, `StationeryHubScreen.kt`, `StationeryStudioEngineTest.kt` |
| Stationery & Print Job POS Settlement (`addServiceOrderToPosCart`) from `StationeryHubScreen` & `ServiceOrdersScreen` | **IMPLEMENTED / VERIFIED** | `PosViewModel.kt`, `ServiceOrdersScreen.kt`, `StationeryHubScreen.kt`, `PosScaffold.kt` (`compile_applet`) |
| Verified Release Manifest (`sha256Checksum`, `aabSha256Checksum`, `signatureVerified`, `altavoxDownloadUrl`, `portalUrl`) | **IMPLEMENTED / TESTED** | `scripts/release-manifest-core.js`, `scripts/publish-release-manifest.js`, `scripts/release-manifest-core.test.js`, `firestore.rules` |
| CI Pipeline SHA-256 Propagation (`build_and_test` -> `deploy_firebase_and_notify`) | **IMPLEMENTED / VERIFIED** | `.github/workflows/android-release.yml`, `.github/workflows/quality.yml` |
| Android Release Integrity & Altavox Account Portal Entry (`AppReleaseInfo`, `AppBrand`, `AboutScreen`) | **IMPLEMENTED / TESTED** | `AppBrand.kt`, `BusinessSuiteModels.kt`, `AboutScreen.kt`, `StationeryAndEcosystemContractTest` (`hasVerifiedSha256`) |
| Customer Account Portal Callable (`getMyAccountPortalOverview`) with Secret Stripping | **IMPLEMENTED / TESTED** | `functions/portal-core.js`, `functions/index.js`, `functions/index.test.js` |
| `FIRESTORE_DATABASE_ID` Environment Portability across Cloud Functions & Release Scripts | **IMPLEMENTED / TESTED** | `functions/index.js`, `functions/platform-admin.js`, `scripts/release-manifest-core.js` |
| Direct Commits to `yurian51/altavox-tech` (`altavox.space` Next.js site) | **BLOCKED (External Repo)** | External repo is not checked out in this container |
| Live Firebase Deploy / Play Console Upload / Signed Release APK Build | **BLOCKED (Secrets / Runtime)** | Requires GitHub Actions / Firebase service account & release keystore |
| Live M-Pesa / Airtel Money / Tigo Pesa Settlement | **PARTIALLY IMPLEMENTED** | Domain/UI & Cloud Function stubs exist; live aggregator credentials must be provisioned in Firebase/Cloud secrets |

---

## 3. Security & Architecture Audit Summary

1. **Tenant Isolation & Portal Data Projection (`functions/portal-core.js`, `functions/index.js`)**
   - `getMyAccountPortalOverview` requires verified Firebase authentication (`assertDiscoveryAuth`: `auth.uid` + `email_verified == true`) and resolves memberships only via `listActiveBusinessIds`.
   - `buildPortalOverviewPayload` whitelists public/operational fields (`businessId`, `name`, `businessType`, `currency`, `countryCode`, `roleLabel`, `subscriptionTier`, `subscriptionStatus`, `devices`) and never forwards gateway/webhook secrets.
2. **Release Supply-Chain Integrity (`scripts/release-manifest-core.js`, `firestore.rules`, `BusinessSuiteModels.kt`)**
   - `buildAndroidReleaseManifest` enforces strict 64-character lowercase hex validation on `APK_SHA256` and `AAB_SHA256`, rejects non-`https://` URLs, and only sets `signatureVerified = true` when both `SIGNATURE_VERIFIED == "true"` (after `apksigner verify`) and a valid SHA-256 checksum exist.
   - `firestore.rules` enforces `isValidAppRelease` + `isValidSha256OrEmpty` for `/platform_releases/{platformId}` and exposes read-only `/platform_releases/{platformId}/channels/{channelId}` history for verified signed-in clients.
   - `AppReleaseInfo.resolveUpdateUrl()` rejects non-HTTPS URLs and supports `altavoxDownloadUrl` as a verified fallback.
3. **Database ID Configuration Drift Mitigated**
   - `functions/index.js`, `functions/platform-admin.js`, and `scripts/release-manifest-core.js` read `process.env.FIRESTORE_DATABASE_ID` cleanly while keeping their existing environment defaults.

---

## 4. Integration Contract for `yurian51/altavox-tech` (`https://altavox.space`)

Once opened in the `altavox-tech` Next.js workspace, wire the following routes directly to the shared Firebase project:

1. **Public Product & Releases Routes (`/products/universal-pos`, `/products/universal-pos/releases`, `/products/universal-pos/download`)**
   - **Data Source:** Firestore document `/platform_releases/android` and channel history `/platform_releases/android/channels/{channelId}` (or a server-side public cache backed by Firebase Admin SDK because Firestore rules require signed-in users for direct client reads).
   - **Verified Fields:**
     ```json
     {
       "platform": "android",
       "latestVersionCode": 42,
       "latestVersionName": "1.1.40",
       "minSupportedVersionCode": 2,
       "releaseChannel": "MAIN_CI",
       "commitSha": "<git_sha>",
       "releaseNotes": "...",
       "downloadUrl": "https://github.com/yurian51/universal-pos/releases/latest",
       "playStoreUrl": "https://play.google.com/store/apps/details?id=space.altavox.universalpos",
       "altavoxDownloadUrl": "https://altavox.space/products/universal-pos/download",
       "portalUrl": "https://altavox.space/account",
       "sha256Checksum": "<64-char-sha256>",
       "aabSha256Checksum": "<64-char-sha256>",
       "signatureVerified": true
     }
     ```
2. **Customer Account & Device Portal (`/account`, `/account/devices`)**
   - **Auth:** Firebase Web SDK with Email/Password (verified email) or Google Sign-In (`google.com`) matching the Android `CredentialManager` account.
   - **Data Call:** Invoke Cloud Function `getMyAccountPortalOverview` (`region: "us-central1"`).
   - **Response Shape:**
     ```json
     {
       "uid": "<firebase_uid>",
       "generatedAtIso": "2026-12-10T00:00:00.000Z",
       "portalUrl": "https://altavox.space/account",
       "businessCount": 1,
       "businesses": [
         {
           "businessId": "...",
           "name": "...",
           "businessType": "STATIONERY_AND_SERVICES",
           "currency": "TZS",
           "countryCode": "TZ",
           "roleLabel": "OWNER",
           "subscriptionTier": "STANDARD",
           "subscriptionStatus": "ACTIVE",
           "activeDeviceCount": 1,
           "totalDeviceCount": 1,
           "devices": []
         }
       ],
       "latestRelease": { "...": "..." }
     }
     ```

---

## 5. Deployment & Verification Checklist

1. Configure GitHub Actions repository variable `FIRESTORE_DATABASE_ID` (matching the target project's database ID) and secrets (`FIREBASE_SERVICE_ACCOUNT`, `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, `GOOGLE_SERVICES_JSON_BASE64`).
2. Run Cloud Functions & release manifest unit tests:
   - `(cd functions && node --test)`
   - `node --test scripts/release-manifest-core.test.js`
3. Run Firestore security rules emulator tests in CI (`firestore.test.js`).
4. Deploy rules and functions (`firebase deploy --only firestore:rules,firestore:indexes,functions`).
