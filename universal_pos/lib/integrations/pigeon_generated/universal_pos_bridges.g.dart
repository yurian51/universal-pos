import 'package:flutter/services.dart';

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
  const BridgeError({
    required this.code,
    required this.message,
    this.details = '',
    this.retryable = false,
  });

  final BridgeErrorCode code;
  final String message;
  final String details;
  final bool retryable;

  factory BridgeError.fromMap(Map<Object?, Object?> map) {
    final codeName = (map['code'] as String?) ?? 'hardwareFailure';
    final matched = BridgeErrorCode.values.firstWhere(
      (e) => e.name.toLowerCase() == codeName.replaceAll('_', '').toLowerCase(),
      orElse: () => BridgeErrorCode.hardwareFailure,
    );
    return BridgeError(
      code: matched,
      message: (map['message'] as String?) ?? 'Bridge error',
      details: (map['details'] as String?) ?? '',
      retryable: (map['retryable'] as bool?) ?? false,
    );
  }
}

class PrinterDescriptor {
  const PrinterDescriptor({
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
  const PrinterDiscoveryRequest({required this.operationId, this.timeoutMs = 5000});
  final String operationId;
  final int timeoutMs;
}

class PrinterDiscoveryResponse {
  const PrinterDiscoveryResponse({required this.operationId, this.printers = const [], this.error});
  final String operationId;
  final List<PrinterDescriptor> printers;
  final BridgeError? error;
}

class PrinterPrintRequest {
  const PrinterPrintRequest({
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
  const PrinterPrintResponse({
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
  const PrinterStatusRequest({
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
  const PrinterStatusResponse({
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

abstract class PrinterBridge {
  Future<PrinterDiscoveryResponse> discoverPrinters(PrinterDiscoveryRequest request);
  Future<PrinterPrintResponse> printEscPos(PrinterPrintRequest request);
  Future<PrinterStatusResponse> checkStatus(PrinterStatusRequest request);
  bool cancel(String operationId);
}

class ScannerCapabilityResponse {
  const ScannerCapabilityResponse({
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
  const ScannerParseRequest({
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
  const ScannerParseResponse({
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

abstract class ScannerBridge {
  Future<ScannerCapabilityResponse> getCapabilities(String operationId);
  Future<ScannerParseResponse> parseScannedCode(ScannerParseRequest request);
  bool cancel(String operationId);
}

class CashDrawerOpenRequest {
  const CashDrawerOpenRequest({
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
  const CashDrawerResponse({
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

abstract class CashDrawerBridge {
  Future<CashDrawerResponse> openDrawer(CashDrawerOpenRequest request);
  Future<CashDrawerResponse> checkDrawerSupport(String operationId, String printerId, PrinterTransport transport);
  bool cancel(String operationId);
}

class NfcCapabilityResponse {
  const NfcCapabilityResponse({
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
  const NfcReadResponse({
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
  final List<String> techList;
  final String ndefPayload;
  final BridgeError? error;
}

abstract class NFCBridge {
  Future<NfcCapabilityResponse> getCapabilities(String operationId);
  Future<NfcReadResponse> awaitTagRead(String operationId, int timeoutMs);
  bool cancel(String operationId);
}

class TerminalChargeRequest {
  const TerminalChargeRequest({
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
  const TerminalTransactionResponse({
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

abstract class PaymentTerminalBridge {
  Future<TerminalTransactionResponse> getTerminalStatus(String operationId, String paymentMethodCode);
  Future<TerminalTransactionResponse> initiateCharge(TerminalChargeRequest request);
  Future<TerminalTransactionResponse> initiateRefund(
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
  const DeviceDiagnosticsResponse({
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

abstract class DeviceManagementBridge {
  Future<DeviceDiagnosticsResponse> getDiagnostics(String operationId);
  bool cancel(String operationId);
}

class BiometricCapabilityResponse {
  const BiometricCapabilityResponse({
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
  const BiometricAuthResponse({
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

abstract class BiometricBridge {
  Future<BiometricCapabilityResponse> checkCapabilities(String operationId);
  Future<BiometricAuthResponse> authenticate(
    String operationId,
    String title,
    String subtitle,
    bool allowDeviceCredentialFallback,
  );
  bool cancel(String operationId);
}

class SyncStatusResponse {
  const SyncStatusResponse({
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

abstract class BackgroundServiceBridge {
  Future<SyncStatusResponse> schedulePeriodicSync(
    String operationId,
    String businessId,
    int intervalMinutes,
    bool requireUnmeteredNetwork,
  );
  Future<SyncStatusResponse> triggerImmediateSync(String operationId, String businessId, bool notifyOnCompletion);
  Future<SyncStatusResponse> getSyncStatus(String operationId);
  bool cancel(String operationId);
}

class SecureStorageResponse {
  const SecureStorageResponse({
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

abstract class NativeStorageBridge {
  Future<SecureStorageResponse> writeEncrypted(String operationId, String key, String plaintextValue);
  Future<SecureStorageResponse> readEncrypted(String operationId, String key);
  Future<SecureStorageResponse> deleteEncrypted(String operationId, String key);
  Future<SecureStorageResponse> sealBackup(String operationId, String businessId, String businessName, String jsonPayload);
  Future<SecureStorageResponse> unsealBackup(String operationId, String envelopeOrBusinessId);
  bool cancel(String operationId);
}

/// MethodChannel / Pigeon wire transport binding matching Kotlin PigeonChannelNames
class MethodChannelHostBridgeDispatcher {
  static const MethodChannel channel = MethodChannel('dev.flutter.pigeon.universal_pos.host');

  Future<Map<Object?, Object?>> invoke(String pigeonChannelName, Map<String, Object?> args) async {
    final result = await channel.invokeMethod<Map<Object?, Object?>>(pigeonChannelName, args);
    return result ?? <Object?, Object?>{};
  }
}
