# HYBRID ARCHITECTURE SPECIFICATION — UNIVERSAL POS
**Developer:** ALTAVOX TECH (`https://altavox.space`)  
**Product:** UNIVERSAL POS — Ultimate Enterprise  

## 1. Hybrid Separation of Responsibilities
- **Flutter Application Engine (`lib/`)**:
  - Cross-platform Material 3 adaptive UI (`PosCheckoutScreen`, `EnterpriseModuleView`, navigation rail/drawer).
  - 9-stage atomic POS transaction engine (`PosTransactionEngine`), double-entry accounting ledger posting validation, idempotency cache & conflict checks, RBAC matrix, and offline-first SQLite outbox queueing.
- **Kotlin Android Native Engine (`app/src/main/java/space/altavox/nativebridge/` + `universal_pos/android/`)**:
  - Real Android OS hardware integration (`UsbManager`, `BluetoothManager`, TCP `Socket`, `NfcAdapter`, `BiometricManager`, `PackageManager`, `ConnectivityManager`, `AndroidKeyStore` AES-256-GCM).
  - Background sync scheduler, lifecycle cleanup, and diagnostic coordinator (`BridgeOperationCoordinator`).
- **Platform Adapters (Non-Android Targets)**:
  - **iOS (`ios/Runner/UniversalPosBridgePlugin.swift`)**: `LocalAuthentication`, `CoreNFC`, `Network.NWConnection`.
  - **Windows (`windows/runner/universal_pos_windows_bridge.*`)**: Win32 APIs, WinSock2 TCP ESC/POS, DPAPI.
  - **macOS (`macos/Runner/UniversalPosMacBridgePlugin.swift`)**: `LocalAuthentication`, `Host` info, macOS Keychain.
  - **Linux (`linux/runner/universal_pos_linux_bridge.*`)**: POSIX sockets TCP ESC/POS, `uname`, CUPS detection.
  - **Web (`web/pos_web_bridge.js`)**: Capability-gated WebUSB / WebSerial / WebNFC / WebAuthn / Navigator connectivity.

## 2. Truthfulness & Hardware Integrity
No hardware bridge, payment terminal, printer, or cash drawer returns confirmation unless actual physical/socket transfer or gateway settlement confirmation occurred.
