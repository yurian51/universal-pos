# Universal POS — Release Notes (v1.0.0)

**Developed by Altavox Tech** · [https://altavox.space](https://altavox.space)  
**Package / Application ID:** `space.altavox.universalpos`  
**Minimum Android SDK:** API 26 (Android 8.0) · **Target SDK:** API 36

---

## Highlights in v1.0.0

1. **Altavox Tech Identity & Full Attribution**
   - Branded launch Splash Screen, Auth Screen footer, Settings, dedicated **About & App Info** screen, 58mm/80mm thermal receipts, A4 HTML & PDF tax invoices, PDF reports, and CSV exports displaying `"Developed by Altavox Tech"` and clickable `https://altavox.space`.
2. **Native Hardware & Security**
   - **CameraX + ML Kit Barcode Scanning** (`CAMERA` runtime permission + manual/USB keyboard-wedge entry fallback).
   - **Bluetooth SPP & USB ESC/POS Thermal Printing** with runtime `BLUETOOTH_CONNECT` permission handling on Android 12+.
   - **Android Keystore AES-256-GCM** encrypted backup sealing with SHA-256 integrity checks and **DataStore** persistent preferences.
3. **Tanzania Multi-Rail Payments (Including AzamPesa)**
   - Supports Cash, Bank Transfer, Card, M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, and **AzamPesa** with explicit `PaymentTransactionStatus` states (`PENDING`, `PROCESSING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`) enforced in Kotlin and Cloud Firestore rules.
4. **Multi-Tenant POS, Double-Entry Accounting, Offline Room v5 & 10 Engines**
   - 14-role RBAC (19 permissions), 15 configurable business profiles, atomic Firestore transactions, deterministic `BigDecimal` tax/discount/FX/fiscal engines (`PosCalculator`, `CurrencyExchangeEngine`, `TraFiscalEngine`), Room v5 (`AppDatabase`) offline queue + `LocalEventBus` outbox with interactive retry/dismiss controls, OkHttp `N8nClientManager` automation center, and 10 intelligence/operations engines powered by grounded Firebase AI Logic (`AppCheck`-protected).
5. **Reproducible Android Release & CI/CD Pipeline**
   - ProGuard/R8 release shrink rules (`app/proguard-rules.pro`), `build_release.sh`, and automated GitHub Actions release signing, SHA-256 checksum generation, artifact upload, and tag publishing configured in `.github/workflows/android-release.yml`.
