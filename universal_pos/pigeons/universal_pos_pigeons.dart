// Pigeon Schema Definitions for all 9 UNIVERSAL POS Native Bridges
// Generate with: dart run pigeon --input pigeons/universal_pos_pigeons.dart

import 'package:pigeon/pigeon.dart';

@ConfigurePigeon(
  PigeonOptions(
    dartOut: 'lib/integrations/pigeon_generated/universal_pos_bridges.g.dart',
    kotlinOut: 'android/app/src/main/kotlin/space/altavox/universal_pos/pigeon/UniversalPosBridges.g.kt',
    kotlinOptions: KotlinOptions(package: 'space.altavox.universal_pos.pigeon'),
    swiftOut: 'ios/Runner/UniversalPosBridges.g.swift',
    cppHeaderOut: 'windows/runner/universal_pos_bridges.g.h',
    cppSourceOut: 'windows/runner/universal_pos_bridges.g.cpp',
  ),
)
enum BridgeErrorCode {
  ok,
  permissionDenied,
  timeout,
  cancelled,
  unsupported,
  disconnected,
  invalidArgument,
  securityViolation,
  hardwareFailure,
  idempotencyConflict,
  notConfigured,
}

enum PrinterTransport { usb, bluetooth, networkTcp }

class BridgeError {
  BridgeError({
    required this.code,
    required this.message,
    this.details = '',
    this.retryable = false,
  });

  final BridgeErrorCode code;
  final String message;
  final String details;
  final bool retryable;
}

class PrinterDescriptor {
  PrinterDescriptor({
    required this.id,
    required this.name,
    required this.transport,
    required this.address,
    this.port = 9100,
    this.supportsEscPos = true,
    this.supportsQr = true,
    this.supportsCashDrawerKick = true,
  });

  final String id;
  final String name;
  final PrinterTransport transport;
  final String address;
  final int port;
  final bool supportsEscPos;
  final bool supportsQr;
  final bool supportsCashDrawerKick;
}

class PrinterDiscoveryRequest {
  PrinterDiscoveryRequest({required this.operationId, this.timeoutMs = 5000});
  final String operationId;
  final int timeoutMs;
}

class PrinterDiscoveryResponse {
  PrinterDiscoveryResponse({required this.operationId, this.printers = const [], this.error});
  final String operationId;
  final List<PrinterDescriptor?> printers;
  final BridgeError? error;
}

class PrinterPrintRequest {
  PrinterPrintRequest({
    required this.operationId,
    required this.printerId,
    required this.transport,
    required this.escPosPayload,
    this.networkHost = '',
    this.networkPort = 9100,
    this.timeoutMs = 8000,
  });

  final String operationId;
  final String printerId;
  final PrinterTransport transport;
  final Uint8List escPosPayload;
  final String networkHost;
  final int networkPort;
  final int timeoutMs;
}

class PrinterPrintResponse {
  PrinterPrintResponse({
    required this.operationId,
    required this.confirmed,
    this.bytesTransferred = 0,
    this.confirmationMessage = '',
    this.error,
  });

  final String operationId;
  final bool confirmed;
  final int bytesTransferred;
  final String confirmationMessage;
  final BridgeError? error;
}

class PrinterStatusRequest {
  PrinterStatusRequest({
    required this.operationId,
    required this.printerId,
    required this.transport,
    this.networkHost = '',
    this.networkPort = 9100,
    this.timeoutMs = 3000,
  });

  final String operationId;
  final String printerId;
  final PrinterTransport transport;
  final String networkHost;
  final int networkPort;
  final int timeoutMs;
}

class PrinterStatusResponse {
  PrinterStatusResponse({
    required this.operationId,
    required this.connected,
    this.paperOk = false,
    this.statusDetail = '',
    this.error,
  });

  final String operationId;
  final bool connected;
  final bool paperOk;
  final String statusDetail;
  final BridgeError? error;
}

@HostApi()
abstract class PrinterBridge {
  @async
  PrinterDiscoveryResponse discoverPrinters(PrinterDiscoveryRequest request);

  @async
  PrinterPrintResponse printEscPos(PrinterPrintRequest request);

  @async
  PrinterStatusResponse checkStatus(PrinterStatusRequest request);

  bool cancel(String operationId);
}

class ScannerCapabilityResponse {
  ScannerCapabilityResponse({
    required this.operationId,
    required this.cameraAvailable,
    required this.mlKitBarcodeSupported,
    required this.cameraPermissionGranted,
    required this.usbHidScannerAttached,
    this.error,
  });

  final String operationId;
  final bool cameraAvailable;
  final bool mlKitBarcodeSupported;
  final bool cameraPermissionGranted;
  final bool usbHidScannerAttached;
  final BridgeError? error;
}

class ScannerParseRequest {
  ScannerParseRequest({
    required this.operationId,
    required this.rawPayload,
    this.formatLabel = 'AUTO',
    this.timeoutMs = 2000,
  });

  final String operationId;
  final String rawPayload;
  final String formatLabel;
  final int timeoutMs;
}

class ScannerParseResponse {
  ScannerParseResponse({
    required this.operationId,
    required this.kind,
    required this.primaryLookupCode,
    required this.barcode,
    required this.sku,
    required this.productName,
    required this.receiptNumber,
    required this.summaryLabel,
    this.error,
  });

  final String operationId;
  final String kind;
  final String primaryLookupCode;
  final String barcode;
  final String sku;
  final String productName;
  final String receiptNumber;
  final String summaryLabel;
  final BridgeError? error;
}

@HostApi()
abstract class ScannerBridge {
  @async
  ScannerCapabilityResponse getCapabilities(String operationId);

  @async
  ScannerParseResponse parseScannedCode(ScannerParseRequest request);

  bool cancel(String operationId);
}

class CashDrawerOpenRequest {
  CashDrawerOpenRequest({
    required this.operationId,
    required this.printerId,
    required this.transport,
    this.networkHost = '',
    this.networkPort = 9100,
    this.pin = 0,
    this.timeoutMs = 5000,
  });

  final String operationId;
  final String printerId;
  final PrinterTransport transport;
  final String networkHost;
  final int networkPort;
  final int pin;
  final int timeoutMs;
}

class CashDrawerResponse {
  CashDrawerResponse({
    required this.operationId,
    required this.supported,
    required this.pulseConfirmed,
    this.message = '',
    this.error,
  });

  final String operationId;
  final bool supported;
  final bool pulseConfirmed;
  final String message;
  final BridgeError? error;
}

@HostApi()
abstract class CashDrawerBridge {
  @async
  CashDrawerResponse openDrawer(CashDrawerOpenRequest request);

  @async
  CashDrawerResponse checkDrawerSupport(String operationId, String printerId, PrinterTransport transport);

  bool cancel(String operationId);
}

class NfcCapabilityResponse {
  NfcCapabilityResponse({
    required this.operationId,
    required this.hardwarePresent,
    required this.nfcEnabled,
    required this.permissionDeclared,
    this.error,
  });

  final String operationId;
  final bool hardwarePresent;
  final bool nfcEnabled;
  final bool permissionDeclared;
  final BridgeError? error;
}

class NfcReadResponse {
  NfcReadResponse({
    required this.operationId,
    required this.tagDetected,
    this.uidHex = '',
    this.techList = const [],
    this.ndefPayload = '',
    this.error,
  });

  final String operationId;
  final bool tagDetected;
  final String uidHex;
  final List<String?> techList;
  final String ndefPayload;
  final BridgeError? error;
}

@HostApi()
abstract class NFCBridge {
  @async
  NfcCapabilityResponse getCapabilities(String operationId);

  @async
  NfcReadResponse awaitTagRead(String operationId, int timeoutMs);

  bool cancel(String operationId);
}

class TerminalChargeRequest {
  TerminalChargeRequest({
    required this.operationId,
    required this.idempotencyKey,
    required this.saleId,
    required this.paymentMethodCode,
    required this.amountMinor,
    required this.currency,
    this.reference = '',
    this.rawCardNumber,
    this.rawCvv,
    this.timeoutMs = 30000,
  });

  final String operationId;
  final String idempotencyKey;
  final String saleId;
  final String paymentMethodCode;
  final int amountMinor;
  final String currency;
  final String reference;
  final String? rawCardNumber;
  final String? rawCvv;
  final int timeoutMs;
}

class TerminalTransactionResponse {
  TerminalTransactionResponse({
    required this.operationId,
    required this.idempotencyKey,
    required this.confirmed,
    required this.status,
    required this.gatewayConfigured,
    this.externalReference = '',
    this.message = '',
    this.error,
  });

  final String operationId;
  final String idempotencyKey;
  final bool confirmed;
  final String status;
  final bool gatewayConfigured;
  final String externalReference;
  final String message;
  final BridgeError? error;
}

@HostApi()
abstract class PaymentTerminalBridge {
  @async
  TerminalTransactionResponse getTerminalStatus(String operationId, String paymentMethodCode);

  @async
  TerminalTransactionResponse initiateCharge(TerminalChargeRequest request);

  @async
  TerminalTransactionResponse initiateRefund(
    String operationId,
    String idempotencyKey,
    String originalTransactionRef,
    int amountMinor,
    String currency,
    String reason,
  );

  bool cancel(String operationId);
}

class DeviceDiagnosticsResponse {
  DeviceDiagnosticsResponse({
    required this.operationId,
    required this.platform,
    required this.deviceModel,
    required this.osVersion,
    required this.appId,
    required this.deviceRegistrationId,
    required this.online,
    required this.networkTransport,
    required this.freeStorageBytes,
    required this.batteryPercent,
    this.error,
  });

  final String operationId;
  final String platform;
  final String deviceModel;
  final String osVersion;
  final String appId;
  final String deviceRegistrationId;
  final bool online;
  final String networkTransport;
  final int freeStorageBytes;
  final int batteryPercent;
  final BridgeError? error;
}

@HostApi()
abstract class DeviceManagementBridge {
  @async
  DeviceDiagnosticsResponse getDiagnostics(String operationId);

  bool cancel(String operationId);
}

class BiometricCapabilityResponse {
  BiometricCapabilityResponse({
    required this.operationId,
    required this.biometricHardwareAvailable,
    required this.deviceSecureLockEnabled,
    required this.permissionGranted,
    this.error,
  });

  final String operationId;
  final bool biometricHardwareAvailable;
  final bool deviceSecureLockEnabled;
  final bool permissionGranted;
  final BridgeError? error;
}

class BiometricAuthResponse {
  BiometricAuthResponse({
    required this.operationId,
    required this.authenticated,
    this.authMethod = '',
    this.error,
  });

  final String operationId;
  final bool authenticated;
  final String authMethod;
  final BridgeError? error;
}

@HostApi()
abstract class BiometricBridge {
  @async
  BiometricCapabilityResponse checkCapabilities(String operationId);

  @async
  BiometricAuthResponse authenticate(
    String operationId,
    String title,
    String subtitle,
    bool allowDeviceCredentialFallback,
  );

  bool cancel(String operationId);
}

class SyncStatusResponse {
  SyncStatusResponse({
    required this.operationId,
    required this.scheduled,
    required this.running,
    required this.pendingQueueCount,
    required this.lastSyncEpochMs,
    required this.statusMessage,
    this.error,
  });

  final String operationId;
  final bool scheduled;
  final bool running;
  final int pendingQueueCount;
  final int lastSyncEpochMs;
  final String statusMessage;
  final BridgeError? error;
}

@HostApi()
abstract class BackgroundServiceBridge {
  @async
  SyncStatusResponse schedulePeriodicSync(
    String operationId,
    String businessId,
    int intervalMinutes,
    bool requireUnmeteredNetwork,
  );

  @async
  SyncStatusResponse triggerImmediateSync(String operationId, String businessId, bool notifyOnCompletion);

  @async
  SyncStatusResponse getSyncStatus(String operationId);

  bool cancel(String operationId);
}

class SecureStorageResponse {
  SecureStorageResponse({
    required this.operationId,
    required this.success,
    this.value,
    this.keystoreSummary = '',
    this.error,
  });

  final String operationId;
  final bool success;
  final String? value;
  final String keystoreSummary;
  final BridgeError? error;
}

@HostApi()
abstract class NativeStorageBridge {
  @async
  SecureStorageResponse writeEncrypted(String operationId, String key, String plaintextValue);

  @async
  SecureStorageResponse readEncrypted(String operationId, String key);

  @async
  SecureStorageResponse deleteEncrypted(String operationId, String key);

  @async
  SecureStorageResponse sealBackup(String operationId, String businessId, String businessName, String jsonPayload);

  @async
  SecureStorageResponse unsealBackup(String operationId, String envelopeOrBusinessId);

  bool cancel(String operationId);
}
