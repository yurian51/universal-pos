# Production Readiness Checklist

**Status:** **CONDITIONAL — DO NOT LAUNCH UNCERTIFIED FISCAL / SMS RESELLER CLAIMS YET.**

## Go / No-Go Gates
- [x] Offline-first Room v32 DB compiles with 30 additive migrations & 77 entities.
- [x] `app-debug.apk` builds cleanly with zero compile errors (`164M`, `2026-12-21`).
- [x] Android Manifest uses zero broad storage permissions & `allowBackup="false"`.
- [x] Core Master Feature Spec catalog + in-app Explorer verified (`19/19` targeted tests green).
- [ ] **P0 BLOCKER:** Fix `SUPER_ADMIN` drift & `permissions.size() <= 30` cap in `firestore.rules` + `functions/index.js`, and pass `firestore.test.js` + `functions/*.test.js`.
- [ ] **P0 BLOCKER:** Re-run full backup/restore drill & cross-tenant isolation tests.
- [ ] **COMMERCIAL BLOCKER (SMS Resale):** Obtain written **UpesiSMS reseller authorization**, confirm **TCRA Application Services Licensing** obligations (incl. Dec 11, 2026 notice), and register every Sender ID.
- [ ] **REGULATORY BLOCKER (Fiscalization):** Complete **TRA EFD/VFD** API certification before claiming tax-compliant fiscal receipts.
- [ ] **INTEGRATION BLOCKER (Mobile Money):** Provision real merchant APIs & webhook verification for M-Pesa / Airtel Money / Mixx by Yas / HaloPesa.
- [ ] **DEVICE QA:** Run physical hardware checks (Bluetooth ESC/POS 58mm/80mm, USB printers, camera barcode scanner, low-RAM Android devices).
- [ ] **RELEASE SIGNING:** Build signed release AAB via CI (`build_release.sh`) with verified upload keystore stored outside source control.
