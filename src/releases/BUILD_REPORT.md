# Universal POS — Android Build & Verification Report

- **Developer:** Altavox Tech
- **Application Name:** `Universal POS`
- **Application ID:** `space.altavox.universalpos`
- **Version Name:** `1.0.0`
- **Version Code:** `1`
- **Compile SDK / Target SDK / Min SDK:** `36` (`Android 16`) / `36` / `26` (`Android 8.0`)
- **Included Native ABIs:** `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`

---

## 1. Build Artifacts & Exact Metrics

### Verified Generated Artifacts (Debug-Signed Testing Builds)
| Artifact | Staged Path | Gradle Source Path | Size (Bytes) | Size (MB) | Signature |
| :--- | :--- | :--- | ---: | ---: | :--- |
| Testing APK | `src/releases/app-debug.apk` | `app/build/outputs/apk/debug/app-debug.apk` | `53,408,974` | `50.93 MiB` | `CN=Android Debug` (APK Signature Scheme v2) |
| Testing AAB | `src/releases/app-debug.aab` | `app/build/outputs/bundle/debug/app-debug.aab` | `37,502,215` | `35.76 MiB` | `CN=Android Debug` |

### SHA-256 Checksums
```text
ddbe01d6fe0842d21b6e1ae7b2290e931291dd7386de5a4363937a1316703312  app-debug.apk
79824fd3cdd5c689cfbdecc0a35924975cc01c53b375deef5d6a89ab91fcd384  app-debug.aab
```

### Signed Release Artifacts (`app-release.apk` / `app-release.aab`)
- **Compilation & Resource Packaging:** **PASSED** (`compileReleaseKotlin`, `hiltJavaCompileRelease`, `lintVitalRelease`, and `packageReleaseBundle` all completed cleanly).
- **Release Signing Status:** **NOT GENERATED IN THIS ENVIRONMENT** because production upload signing credentials (`my-upload-key.jks`, `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) are absent in the build container. Per security & distribution policy, debug-signed artifacts are **not** renamed or misrepresented as production releases.

---

## 2. Verification & Quality Checks

- **`aapt2 dump badging app-debug.apk`:** Verified `package: name='space.altavox.universalpos' versionCode='1' versionName='1.0.0'`, `targetSdkVersion:'36'`, `application-label:'Universal POS'`, multi-ABI native libraries (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`), and declared permissions (`CAMERA`, `NFC`, `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `USE_BIOMETRIC`, `POST_NOTIFICATIONS`, `INTERNET`, `RECORD_AUDIO`, `ACCESS_NETWORK_STATE`).
- **`apksigner verify --verbose --print-certs app-debug.apk`:** `Verifies` (`v2 scheme: true`, `RSA 2048`).
- **Release Pipeline Automation:** Configured in `scripts/build-release.sh` (Linux/macOS), `scripts/build-release.bat` (Windows), and `.github/workflows/android-release.yml` (GitHub Actions CI).
- **Physical Device / ADB Verification:** **Not executed** in this cloud container (no Android Emulator or `adb` runtime is attached). Validate runtime installation on target hardware using `docs/SIGNING_AND_RELEASE.md`.
