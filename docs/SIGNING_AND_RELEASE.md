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

Never add `google-services.json` or the historical AI Studio dump to the repository. For Firebase-enabled local builds, source the JSON from a secure location outside the repository and export it as base64 before running Gradle:

```bash
export GOOGLE_SERVICES_JSON_BASE64="$(base64 < /secure/path/google-services.json | tr -d '\n')"
gradle :app:assembleDebug
```

For CI, add the same base64-encoded JSON as the encrypted GitHub Actions secret `GOOGLE_SERVICES_JSON_BASE64`. The Android workflows pass it to Gradle, which creates the ignored `app/google-services.json` only while Google Services is processed, then removes the generated file. If the variable is not set, builds retain the existing missing-config warning behavior.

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
```bat
set KEYSTORE_PATH=C:\secure\vault\my-upload-key.jks
set STORE_PASSWORD=<your-keystore-password>
set KEY_PASSWORD=<your-key-password>

scripts\build-release.bat
```

### GitHub Actions Secrets
Configure these three repository secrets for `.github/workflows/android-release.yml`:
- `KEYSTORE_BASE64`: `base64 -w 0 my-upload-key.jks`
- `STORE_PASSWORD`: upload keystore password
- `KEY_PASSWORD`: `upload` key password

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
