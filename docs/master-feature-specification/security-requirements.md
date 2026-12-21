# Security Requirements & Verified Audit Findings

**Audit Date:** `2026-12-21`

## 1. Real P0 / P1 Findings Discovered in Repository

| Severity | Finding | Exact Location | Required Fix |
| --- | --- | --- | --- |
| **P0** | **`SUPER_ADMIN` role drift (Fixed `2026-12-21`)** | `firestore.rules`, `functions/`, `EnterpriseV4StudioScreen.kt`, `CommandCenterScreen.kt`, `EngineViewModelDelegate.kt` | **FIXED:** Removed legacy `'SUPER_ADMIN'` / `'PLATFORM_SUPER_ADMIN'` from tenant elevated role lists across client, rules, and functions so legacy values fail closed everywhere |
| **P0** | **Permission list cap overflow (Fixed `2026-12-21`)** | `firestore.rules:541, 1430, 1441` (`<= 64`) | **FIXED:** Raised cap from `<= 30` to `<= 64` to cover all **52** `PosPermission` entries |
| **P1** | **Missing role enums in Firestore rules (Fixed `2026-12-21`)** | `firestore.rules:539, 1418` | **FIXED:** Added `COMPLIANCE_OFFICER` and `VERIFICATION_AGENT` to `isValidMember` and `isValidStaffRoleName` |
| **P1** | **Removed SMS permissions & Firestore rules split** | `RbacModels.kt`, `firestore.rules` (`HAS_SMS_RULES = False`) | Decide explicitly whether to keep SMS local/Cloud-Run-only or restore least-privilege tenant SMS rules + `SMS_MANAGE_RESELLER` claim-only gate |
| **P1** | **Manager PIN legacy field check** | `functions/index.js:54` deletes `managerOverridePin` on migration | Verify no legacy plaintext PIN remains on existing Firestore `businesses` docs |
| **P1** | **Platform Admin email whitelist coupling** | `firestore.rules:30-35` & `RbacModels.kt:73-76` | Hardcodes 2 Google emails alongside verified `email_verified` + `google.com` checks — migrate to server-issued custom claims (`platform_admin: true`) for long-term ops flexibility |
| **P2** | **Duplicate `conversation_preferences` match block (Fixed `2026-12-21`)** | `firestore.rules:1603` | **FIXED:** Removed duplicate looser block; stricter delete-validated block retained |

## 2. Verified Strong Controls Already in Place
- Global default-deny rule at `firestore.rules:9-11`.
- Time-boxed, revocable `support_sessions` (`firestore.rules:88-101`, `functions/platform-admin.js`).
- `AndroidKeystoreVault` AES-GCM encryption with owner-scoped AAD in `DeviceBackupRestoreManager.kt`.
- Zero-DCL Plugin SDK blocking `.dex`/`.jar`/`.so` and private/loopback SSRF URLs (`EnterpriseV4P1EnginesTest` passed).
- `android:allowBackup="false"` in `AndroidManifest.xml`.
- Zero broad storage permissions (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` absent); Photo Picker used.
- `storage.rules` enforces verified owner UID, regex-validated filenames, and strict byte size caps (768 KiB avatar, 1 MiB logo, 2 MiB catalog, 5 MiB encrypted Trust vault).
- `.env.example` contains **no** committed API keys or secrets.
