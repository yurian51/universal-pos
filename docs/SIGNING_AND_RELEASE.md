# Universal POS — Android Signing, Release & Distribution Guide

**Developer:** Altavox Tech  
**Application ID:** `space.altavox.universalpos`  
**Version:** `1.0.0` (`versionCode = 1`)  
**SDK Compatibility:** `minSdk = 26` (Android 8.0) / `targetSdk = 36` (Android 16)  
**Supported ABIs:** `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`

---

## 1. Upload Keystore Generation (One-Time Setup)

Production release builds (`assembleRelease` and `bundleRelease`) require a real upload keystore with alias `upload` (`app/build.gradle.kts` reads `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` from environment variables; never hardcode passwords or commit `.jks`/`.keystore` files to Git).

Generate a compliant upload keystore locally:

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -storetype PKCS12 \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -alias upload
```

Store `my-upload-key.jks` outside version control (for example, in an encrypted secrets vault / hardware backup).

---

## 2. Firebase Build Configuration

Do not store `google-services.json` in the repository. Set `GOOGLE_SERVICES_JSON_BASE64` in the local build environment or as a GitHub Actions secret; its value is the base64-encoded Firebase Android client config. For local builds, encode the file from a secure path without printing its contents (for example, `export GOOGLE_SERVICES_JSON_BASE64="$(base64 < /secure/path/google-services.json | tr -d '\r\n')"` on Linux/macOS). Build through `scripts/with-firebase-config.sh` (or `scripts/with-firebase-config.bat` on Windows); the helper creates a temporary config for the Gradle command and removes it afterward. Production release builds require this variable. The Firebase client config is not a service-account credential, but restrict its API key in Google Cloud Console to the Android package/signing fingerprints and the Firebase APIs the app uses.

Do not restore the historical AI Studio dump or commit Firebase client or service-account credentials.

## 3. Automated Release Build Commands

### Linux / macOS
```bash
export KEYSTORE_PATH="/secure/vault/my-upload-key.jks"
export STORE_PASSWORD="<your-keystore-password>"
export KEY_PASSWORD="<your-key-password>"

./scripts/build-release.sh
```

For local debug-only testing builds (`app-debug.apk` / `app-debug.aab`):
```bash
./scripts/build-release.sh --debug-only
```

### Windows
Set the environment values and invoke the batch build from the same PowerShell session:
```powershell
$env:GOOGLE_SERVICES_JSON_BASE64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\secure\vault\google-services.json"))
$env:KEYSTORE_PATH = "C:\secure\vault\my-upload-key.jks"
$env:STORE_PASSWORD = "<your-keystore-password>"
$env:KEY_PASSWORD = "<your-key-password>"
.\scripts\build-release.bat
```


### GitHub Actions Secrets (Automated CI/CD on `main`)
Configure these repository secrets in **GitHub -> Settings -> Secrets and variables -> Actions** for `.github/workflows/android-release.yml`:

**Core Build & Signing (Required for signed APK/AAB):**
- `GOOGLE_SERVICES_JSON_BASE64`: base64-encoded Firebase Android client config (`app/google-services.json`)
- `KEYSTORE_BASE64`: base64-encoded upload keystore (`.jks`)
- `STORE_PASSWORD`: upload keystore password
- `KEY_PASSWORD`: `upload` key password

**Automated Firebase & Update Delivery on `main` (Optional, enabled automatically when set):**
- `FIREBASE_SERVICE_ACCOUNT`: JSON content of a Firebase/GCP Service Account with Cloud Functions Developer, Firebase Rules Admin, App Distribution Admin, and Cloud Datastore User roles. Automatically deploys `firestore.rules`, `firestore.indexes.json`, `functions`, and updates Firestore `/platform_releases/android` so installed apps detect new `main` releases immediately.
- `FIREBASE_APP_ID`: `1:754456491575:android:38e2a0915e85a90a85b1b2` (pushes new APK builds directly to tester devices via Firebase App Distribution).
- `FIREBASE_TESTER_GROUPS`: Comma-separated tester group aliases (defaults to `testers`).
- `PLAY_SERVICE_ACCOUNT_JSON`: Google Play Console API service account JSON (uploads signed `.aab` builds directly to the `internal` track for Google Play In-App Updates).

---

## 4. Direct APK Installation Guide (Android Devices)

1. Verify the downloaded APK SHA-256 checksum matches `src/releases/SHA256SUMS.txt`:
   ```bash
   sha256sum -c src/releases/app-release.apk.sha256
   ```
2. **Option A — Direct device install:**
   - Transfer `app-release.apk` (or `app-debug.apk` for internal QA) to the Android device.
   - Open the file in the device **Files** app.
   - When prompted, open **Settings -> Install unknown apps** and enable permission for your file manager/browser.
   - Tap **Install** and launch **Universal POS**.
3. **Option B — ADB install (USB Debugging enabled):**
   ```bash
   adb install -r src/releases/app-release.apk
   ```
   *(If switching from a debug build to a release build signed with a different certificate, run `adb uninstall space.altavox.universalpos` first.)*

---

## 5. Google Play Console App Bundle (`.aab`) Upload Guide

1. Sign in to **Google Play Console** (`https://play.google.com/console`) and select **Universal POS** (`space.altavox.universalpos`).
2. Enroll in **Play App Signing** (recommended default; Google manages the production App Signing Key while you sign uploads with `my-upload-key.jks`).
3. Navigate to **Release -> Testing -> Internal testing** (or **Production** after QA sign-off) and click **Create new release**.
4. Upload `src/releases/app-release.aab` (never upload a debug `.aab`; Play Console rejects debug-signed bundles).
5. Enter **Release name** (`1.0.0`) and release notes, verify **App content / Data safety / Permissions** declarations (`CAMERA`, `NFC`, `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `USE_BIOMETRIC`, `POST_NOTIFICATIONS`), click **Next -> Save -> Start rollout**.

---

## 6. Key Storage, Rotation & Recovery Plan

- **Primary & Secondary Backup:** Store `my-upload-key.jks` and credentials in an organization password manager plus an offline encrypted backup.
- **If an Upload Key Is Lost or Compromised:**
  1. Generate a new upload key (`keytool -genkeypair ...`) and export its public certificate:
     ```bash
     keytool -export -rfc -keystore new-upload-key.jks -alias upload -file upload_certificate.pem
     ```
  2. In **Google Play Console -> Setup -> App integrity -> App signing**, select **Request upload key reset** and upload `upload_certificate.pem`.
  3. Update `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` in GitHub Secrets once Google activates the new upload key.
