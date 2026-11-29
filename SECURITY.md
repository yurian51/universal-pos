# Security Policy

## Reporting a vulnerability

Do not open a public issue for security problems. Email the maintainers (ALTAVOX TECH) with a description, reproduction steps, and the affected version. We aim to acknowledge reports within 3 business days.

## Secrets and configuration

- Do not commit `google-services.json`. Android builds receive the Firebase client configuration through `GOOGLE_SERVICES_JSON_BASE64`; the build helper materializes it only for the duration of the Gradle command and removes it afterward. This client config is not a service-account credential, but restrict its API key in Google Cloud Console to the Android package/signing fingerprints and the Firebase APIs the app uses.
- Never commit `GoogleService-Info.plist`, keystores (`*.jks`, `*.keystore`), `keystore.properties`, `local.properties`, `.env` files, or Firebase service-account credentials. Release signing material is supplied to CI through GitHub encrypted secrets only.
- Copy `.env.example` to `.env` for local values. Keep `.env.example` free of real values.
- CI runs a gitleaks secret scan on every push and pull request (`.github/workflows/quality.yml`). A finding blocks the merge.

### Firebase Authentication support

- Firebase Authentication uses the client config injected at build time through `GOOGLE_SERVICES_JSON_BASE64`. Never commit Firebase client config files or service-account credentials.
- Google Sign-In requires Google to be enabled in Firebase Authentication, the registered Android application ID, configured OAuth clients, and SHA-1/SHA-256 fingerprints for each debug and release signing certificate. The `default_web_client_id` must be present in the generated Google Services resources. Google Credential Manager also requires a compatible device or emulator with Google Play services and an active Google account.
- Email/password is the Play Services-independent alternative. Enable the Email/Password provider in Firebase Authentication. The app requires passwords of at least 8 characters and verifies email ownership before granting access.
- Missing or incompatible Google Play services cannot be fixed by weakening repository security rules; users can use email/password instead.

### Known historical exposure

A Firebase Android client config (`public/assets/aistudio/google-services_1261287a.json`, project `space-altavox-universalp-ea47a`) was committed in an AI Studio export and has been removed from the working tree. It remains in Git history. Maintainers must:

1. Restrict that API key in Google Cloud Console to the Android package name and SHA-1 signing fingerprints, and to the Firebase APIs actually used, or rotate it.
2. Rely on `firestore.rules` (not the API key) for data access control. Firebase API keys identify a project; they do not authorize data access.

## Data access controls

- Firestore access is enforced by `firestore.rules` and verified by `firestore.test.js` against the emulator in CI.
- On-device secrets use the Android Keystore (`AndroidKeystoreVault`).
- Document numbers (invoices, receipts) are allocated atomically per branch and financial year so they cannot be duplicated or reused.

## Supported versions

Only the latest release on `main` receives security fixes.
