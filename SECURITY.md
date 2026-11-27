# Security Policy

## Reporting a vulnerability

Do not open a public issue for security problems. Email the maintainers (ALTAVOX TECH) with a description, reproduction steps, and the affected version. We aim to acknowledge reports within 3 business days.

## Secrets and configuration

- `app/google-services.json` is intentionally tracked as the Android Firebase client configuration for the current app. It contains client identifiers and an API key intended for the mobile client, not service-account credentials. Restrict the API key in Google Cloud Console to the Android package/signing fingerprints and the Firebase APIs the app uses.
- Never commit `GoogleService-Info.plist`, keystores (`*.jks`, `*.keystore`), `keystore.properties`, `local.properties`, `.env` files, or Firebase service-account credentials. Release signing material is supplied to CI through GitHub encrypted secrets only.
- Copy `.env.example` to `.env` for local values. Keep `.env.example` free of real values.
- CI runs a gitleaks secret scan on every push and pull request (`.github/workflows/quality.yml`). A finding blocks the merge.

### Firebase Authentication support

- Firebase Authentication uses the app's tracked client config at `app/google-services.json`. Never commit Firebase service-account credentials.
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
