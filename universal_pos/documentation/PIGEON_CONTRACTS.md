# PIGEON TYPE-SAFE BRIDGE CONTRACTS (9 BRIDGES / 23 CHANNELS)

| # | Bridge Interface | Channel Namespace Prefix | Key Capabilities |
|---|---|---|---|
| 1 | `PrinterBridge` | `dev.flutter.pigeon.universal_pos.PrinterBridge.*` | USB/Bluetooth discovery, raw ESC/POS & QR socket/USB/SPP transfer, status probes |
| 2 | `ScannerBridge` | `dev.flutter.pigeon.universal_pos.ScannerBridge.*` | Camera/ML Kit/USB-HID capability detection, `ScannedCodeParser` payload parsing |
| 3 | `CashDrawerBridge` | `dev.flutter.pigeon.universal_pos.CashDrawerBridge.*` | RJ11 ESC/POS solenoid kick (`0x1B 0x70`) with confirmed-transfer guard |
| 4 | `NFCBridge` | `dev.flutter.pigeon.universal_pos.NFCBridge.*` | NFC controller/permission status, await real physical tag tap with timeout |
| 5 | `PaymentTerminalBridge` | `dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.*` | Terminal status, idempotent charge/refund, raw PAN/CVV `SECURITY_VIOLATION` block |
| 6 | `DeviceManagementBridge` | `dev.flutter.pigeon.universal_pos.DeviceManagementBridge.*` | Device model, OS/API level, registration ID, connectivity, storage, battery |
| 7 | `BiometricBridge` | `dev.flutter.pigeon.universal_pos.BiometricBridge.*` | Fingerprint/Face/Device lock availability, gated biometric auth |
| 8 | `BackgroundServiceBridge` | `dev.flutter.pigeon.universal_pos.BackgroundServiceBridge.*` | Network callback monitoring, periodic/immediate offline queue sync, notifications |
| 9 | `NativeStorageBridge` | `dev.flutter.pigeon.universal_pos.NativeStorageBridge.*` | `AndroidKeyStore` AES-256-GCM encrypted read/write, SHA-256 sealed backups |

All contracts enforce `operationId`, bounded timeouts, caller cancellation (`cancel(operationId)`), standardized `BridgeErrorCode`, permission checks, and ring-buffered diagnostic telemetry.
