import 'package:flutter/foundation.dart';
import '../../core/security/rbac_guard.dart';
import '../pigeon_generated/universal_pos_bridges.g.dart';

class UniversalPosBridgeSet {
  const UniversalPosBridgeSet({
    required this.platformLabel,
    required this.printer,
    required this.scanner,
    required this.cashDrawer,
    required this.nfc,
    required this.paymentTerminal,
    required this.deviceManagement,
    required this.biometric,
    required this.backgroundService,
    required this.nativeStorage,
  });

  final String platformLabel;
  final PrinterBridge printer;
  final ScannerBridge scanner;
  final CashDrawerBridge cashDrawer;
  final NFCBridge nfc;
  final PaymentTerminalBridge paymentTerminal;
  final DeviceManagementBridge deviceManagement;
  final BiometricBridge biometric;
  final BackgroundServiceBridge backgroundService;
  final NativeStorageBridge nativeStorage;
}

/// Selects the runtime platform bridge implementation cleanly without ever
/// assuming Android Kotlin native engines exist on iOS, Desktop, or Web.
class PlatformBridgeRegistry {
  static UniversalPosBridgeSet create({MethodChannelHostBridgeDispatcher? dispatcher}) {
    final host = dispatcher ?? MethodChannelHostBridgeDispatcher();
    final label = kIsWeb
        ? 'web'
        : switch (defaultTargetPlatform) {
            TargetPlatform.android => 'android-kotlin',
            TargetPlatform.iOS => 'ios-swift',
            TargetPlatform.windows => 'windows-cpp',
            TargetPlatform.macOS => 'macos-swift',
            TargetPlatform.linux => 'linux-cpp',
            TargetPlatform.fuchsia => 'fuchsia',
          };

    return UniversalPosBridgeSet(
      platformLabel: label,
      printer: _ChannelPrinterBridge(host, label),
      scanner: _ChannelScannerBridge(host),
      cashDrawer: _ChannelCashDrawerBridge(host),
      nfc: _ChannelNfcBridge(host, label),
      paymentTerminal: _ChannelPaymentTerminalBridge(host),
      deviceManagement: _ChannelDeviceManagementBridge(host, label),
      biometric: _ChannelBiometricBridge(host, label),
      backgroundService: _ChannelBackgroundServiceBridge(host),
      nativeStorage: _ChannelNativeStorageBridge(host, label),
    );
  }
}

class _ChannelPrinterBridge implements PrinterBridge {
  _ChannelPrinterBridge(this._host, this._platform);
  final MethodChannelHostBridgeDispatcher _host;
  final String _platform;

  @override
  Future<PrinterDiscoveryResponse> discoverPrinters(PrinterDiscoveryRequest request) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.PrinterBridge.discoverPrinters', {
      'operationId': request.operationId,
      'timeoutMs': request.timeoutMs,
      'platform': _platform,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return PrinterDiscoveryResponse(
      operationId: request.operationId,
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  Future<PrinterPrintResponse> printEscPos(PrinterPrintRequest request) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.PrinterBridge.printEscPos', {
      'operationId': request.operationId,
      'printerId': request.printerId,
      'transport': request.transport.name,
      'escPosPayload': request.escPosPayload,
      'networkHost': request.networkHost,
      'networkPort': request.networkPort,
      'timeoutMs': request.timeoutMs,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return PrinterPrintResponse(
      operationId: request.operationId,
      confirmed: (map['confirmed'] as bool?) ?? false,
      bytesTransferred: (map['bytesTransferred'] as int?) ?? 0,
      confirmationMessage: (map['confirmationMessage'] as String?) ?? '',
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  Future<PrinterStatusResponse> checkStatus(PrinterStatusRequest request) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.PrinterBridge.checkStatus', {
      'operationId': request.operationId,
      'printerId': request.printerId,
      'transport': request.transport.name,
      'networkHost': request.networkHost,
      'networkPort': request.networkPort,
    });
    return PrinterStatusResponse(
      operationId: request.operationId,
      connected: (map['connected'] as bool?) ?? false,
      paperOk: (map['paperOk'] as bool?) ?? false,
      statusDetail: (map['statusDetail'] as String?) ?? '',
    );
  }

  @override
  bool cancel(String operationId) => true;
}

class _ChannelScannerBridge implements ScannerBridge {
  _ChannelScannerBridge(this._host);
  final MethodChannelHostBridgeDispatcher _host;

  @override
  Future<ScannerCapabilityResponse> getCapabilities(String operationId) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.ScannerBridge.getCapabilities', {
      'operationId': operationId,
    });
    return ScannerCapabilityResponse(
      operationId: operationId,
      cameraAvailable: (map['cameraAvailable'] as bool?) ?? false,
      mlKitBarcodeSupported: (map['mlKitBarcodeSupported'] as bool?) ?? false,
      cameraPermissionGranted: (map['cameraPermissionGranted'] as bool?) ?? false,
      usbHidScannerAttached: (map['usbHidScannerAttached'] as bool?) ?? false,
    );
  }

  @override
  Future<ScannerParseResponse> parseScannedCode(ScannerParseRequest request) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.ScannerBridge.parseScannedCode', {
      'operationId': request.operationId,
      'rawPayload': request.rawPayload,
      'formatLabel': request.formatLabel,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return ScannerParseResponse(
      operationId: request.operationId,
      kind: (map['kind'] as String?) ?? 'UNKNOWN',
      primaryLookupCode: (map['primaryLookupCode'] as String?) ?? '',
      barcode: (map['barcode'] as String?) ?? '',
      sku: (map['sku'] as String?) ?? '',
      productName: (map['productName'] as String?) ?? '',
      receiptNumber: (map['receiptNumber'] as String?) ?? '',
      summaryLabel: (map['summaryLabel'] as String?) ?? '',
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  bool cancel(String operationId) => true;
}

class _ChannelCashDrawerBridge implements CashDrawerBridge {
  _ChannelCashDrawerBridge(this._host);
  final MethodChannelHostBridgeDispatcher _host;

  @override
  Future<CashDrawerResponse> openDrawer(CashDrawerOpenRequest request) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.CashDrawerBridge.openDrawer', {
      'operationId': request.operationId,
      'printerId': request.printerId,
      'transport': request.transport.name,
      'networkHost': request.networkHost,
      'networkPort': request.networkPort,
      'pin': request.pin,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return CashDrawerResponse(
      operationId: request.operationId,
      supported: (map['supported'] as bool?) ?? false,
      pulseConfirmed: (map['pulseConfirmed'] as bool?) ?? false,
      message: (map['message'] as String?) ?? '',
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  Future<CashDrawerResponse> checkDrawerSupport(String operationId, String printerId, PrinterTransport transport) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.CashDrawerBridge.checkDrawerSupport', {
      'operationId': operationId,
      'printerId': printerId,
      'transport': transport.name,
    });
    return CashDrawerResponse(
      operationId: operationId,
      supported: (map['supported'] as bool?) ?? false,
      pulseConfirmed: false,
      message: (map['message'] as String?) ?? '',
    );
  }

  @override
  bool cancel(String operationId) => true;
}

class _ChannelNfcBridge implements NFCBridge {
  _ChannelNfcBridge(this._host, this._platform);
  final MethodChannelHostBridgeDispatcher _host;
  final String _platform;

  @override
  Future<NfcCapabilityResponse> getCapabilities(String operationId) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.NFCBridge.getCapabilities', {
      'operationId': operationId,
      'platform': _platform,
    });
    return NfcCapabilityResponse(
      operationId: operationId,
      hardwarePresent: (map['hardwarePresent'] as bool?) ?? false,
      nfcEnabled: (map['nfcEnabled'] as bool?) ?? false,
      permissionDeclared: (map['permissionDeclared'] as bool?) ?? false,
    );
  }

  @override
  Future<NfcReadResponse> awaitTagRead(String operationId, int timeoutMs) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.NFCBridge.awaitTagRead', {
      'operationId': operationId,
      'timeoutMs': timeoutMs,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return NfcReadResponse(
      operationId: operationId,
      tagDetected: (map['tagDetected'] as bool?) ?? false,
      uidHex: (map['uidHex'] as String?) ?? '',
      ndefPayload: (map['ndefPayload'] as String?) ?? '',
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  bool cancel(String operationId) => true;
}

class _ChannelPaymentTerminalBridge implements PaymentTerminalBridge {
  _ChannelPaymentTerminalBridge(this._host);
  final MethodChannelHostBridgeDispatcher _host;

  @override
  Future<TerminalTransactionResponse> getTerminalStatus(String operationId, String paymentMethodCode) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.getTerminalStatus', {
      'operationId': operationId,
      'paymentMethodCode': paymentMethodCode,
    });
    return TerminalTransactionResponse(
      operationId: operationId,
      idempotencyKey: '',
      confirmed: (map['confirmed'] as bool?) ?? false,
      status: (map['status'] as String?) ?? 'NOT_CONFIGURED',
      gatewayConfigured: (map['gatewayConfigured'] as bool?) ?? false,
      message: (map['message'] as String?) ?? '',
    );
  }

  @override
  Future<TerminalTransactionResponse> initiateCharge(TerminalChargeRequest request) async {
    RbacGuard.assertNoRawCardSecrets(rawCardNumber: request.rawCardNumber, rawCvv: request.rawCvv);
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.initiateCharge', {
      'operationId': request.operationId,
      'idempotencyKey': request.idempotencyKey,
      'saleId': request.saleId,
      'paymentMethodCode': request.paymentMethodCode,
      'amountMinor': request.amountMinor,
      'currency': request.currency,
      'reference': request.reference,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return TerminalTransactionResponse(
      operationId: request.operationId,
      idempotencyKey: request.idempotencyKey,
      confirmed: (map['confirmed'] as bool?) ?? false,
      status: (map['status'] as String?) ?? 'PENDING_VERIFICATION',
      gatewayConfigured: (map['gatewayConfigured'] as bool?) ?? false,
      externalReference: (map['externalReference'] as String?) ?? '',
      message: (map['message'] as String?) ?? '',
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  Future<TerminalTransactionResponse> initiateRefund(
    String operationId,
    String idempotencyKey,
    String originalTransactionRef,
    int amountMinor,
    String currency,
    String reason,
  ) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.PaymentTerminalBridge.initiateRefund', {
      'operationId': operationId,
      'idempotencyKey': idempotencyKey,
      'originalTransactionRef': originalTransactionRef,
      'amountMinor': amountMinor,
      'currency': currency,
      'reason': reason,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return TerminalTransactionResponse(
      operationId: operationId,
      idempotencyKey: idempotencyKey,
      confirmed: (map['confirmed'] as bool?) ?? false,
      status: (map['status'] as String?) ?? 'PENDING_VERIFICATION',
      gatewayConfigured: (map['gatewayConfigured'] as bool?) ?? false,
      externalReference: (map['externalReference'] as String?) ?? '',
      message: (map['message'] as String?) ?? '',
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  bool cancel(String operationId) => true;
}

class _ChannelDeviceManagementBridge implements DeviceManagementBridge {
  _ChannelDeviceManagementBridge(this._host, this._platform);
  final MethodChannelHostBridgeDispatcher _host;
  final String _platform;

  @override
  Future<DeviceDiagnosticsResponse> getDiagnostics(String operationId) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.DeviceManagementBridge.getDiagnostics', {
      'operationId': operationId,
    });
    return DeviceDiagnosticsResponse(
      operationId: operationId,
      platform: (map['platform'] as String?) ?? _platform,
      deviceModel: (map['deviceModel'] as String?) ?? 'Unknown',
      osVersion: (map['osVersion'] as String?) ?? 'Unknown',
      appId: (map['appId'] as String?) ?? 'space.altavox.universalpos',
      deviceRegistrationId: (map['deviceRegistrationId'] as String?) ?? '',
      online: (map['online'] as bool?) ?? false,
      networkTransport: (map['transport'] as String?) ?? 'UNKNOWN',
      freeStorageBytes: (map['freeStorageBytes'] as int?) ?? 0,
      batteryPercent: (map['batteryPercent'] as int?) ?? -1,
    );
  }

  @override
  bool cancel(String operationId) => true;
}

class _ChannelBiometricBridge implements BiometricBridge {
  _ChannelBiometricBridge(this._host, this._platform);
  final MethodChannelHostBridgeDispatcher _host;
  final String _platform;

  @override
  Future<BiometricCapabilityResponse> checkCapabilities(String operationId) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.BiometricBridge.checkCapabilities', {
      'operationId': operationId,
      'platform': _platform,
    });
    return BiometricCapabilityResponse(
      operationId: operationId,
      biometricHardwareAvailable: (map['biometricHardwareAvailable'] as bool?) ?? false,
      deviceSecureLockEnabled: (map['deviceSecureLockEnabled'] as bool?) ?? false,
      permissionGranted: (map['permissionGranted'] as bool?) ?? false,
    );
  }

  @override
  Future<BiometricAuthResponse> authenticate(
    String operationId,
    String title,
    String subtitle,
    bool allowDeviceCredentialFallback,
  ) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.BiometricBridge.authenticate', {
      'operationId': operationId,
      'title': title,
      'subtitle': subtitle,
      'allowDeviceCredentialFallback': allowDeviceCredentialFallback,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return BiometricAuthResponse(
      operationId: operationId,
      authenticated: (map['authenticated'] as bool?) ?? false,
      authMethod: (map['authMethod'] as String?) ?? '',
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  bool cancel(String operationId) => true;
}

class _ChannelBackgroundServiceBridge implements BackgroundServiceBridge {
  _ChannelBackgroundServiceBridge(this._host);
  final MethodChannelHostBridgeDispatcher _host;

  @override
  Future<SyncStatusResponse> schedulePeriodicSync(
    String operationId,
    String businessId,
    int intervalMinutes,
    bool requireUnmeteredNetwork,
  ) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.BackgroundServiceBridge.schedulePeriodicSync', {
      'operationId': operationId,
      'businessId': businessId,
      'intervalMinutes': intervalMinutes,
      'requireUnmeteredNetwork': requireUnmeteredNetwork,
    });
    return SyncStatusResponse(
      operationId: operationId,
      scheduled: (map['scheduled'] as bool?) ?? false,
      running: (map['running'] as bool?) ?? false,
      pendingQueueCount: (map['pendingQueueCount'] as int?) ?? 0,
      lastSyncEpochMs: (map['lastSyncEpochMs'] as int?) ?? 0,
      statusMessage: (map['statusMessage'] as String?) ?? '',
    );
  }

  @override
  Future<SyncStatusResponse> triggerImmediateSync(String operationId, String businessId, bool notifyOnCompletion) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.BackgroundServiceBridge.triggerImmediateSync', {
      'operationId': operationId,
      'businessId': businessId,
      'notifyOnCompletion': notifyOnCompletion,
    });
    return SyncStatusResponse(
      operationId: operationId,
      scheduled: (map['scheduled'] as bool?) ?? false,
      running: (map['running'] as bool?) ?? false,
      pendingQueueCount: (map['pendingQueueCount'] as int?) ?? 0,
      lastSyncEpochMs: (map['lastSyncEpochMs'] as int?) ?? 0,
      statusMessage: (map['statusMessage'] as String?) ?? '',
    );
  }

  @override
  Future<SyncStatusResponse> getSyncStatus(String operationId) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.BackgroundServiceBridge.getSyncStatus', {
      'operationId': operationId,
    });
    return SyncStatusResponse(
      operationId: operationId,
      scheduled: (map['scheduled'] as bool?) ?? false,
      running: (map['running'] as bool?) ?? false,
      pendingQueueCount: (map['pendingQueueCount'] as int?) ?? 0,
      lastSyncEpochMs: (map['lastSyncEpochMs'] as int?) ?? 0,
      statusMessage: (map['statusMessage'] as String?) ?? '',
    );
  }

  @override
  bool cancel(String operationId) => true;
}

class _ChannelNativeStorageBridge implements NativeStorageBridge {
  _ChannelNativeStorageBridge(this._host, this._platform);
  final MethodChannelHostBridgeDispatcher _host;
  final String _platform;

  @override
  Future<SecureStorageResponse> writeEncrypted(String operationId, String key, String plaintextValue) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.NativeStorageBridge.writeEncrypted', {
      'operationId': operationId,
      'key': key,
      'plaintextValue': plaintextValue,
      'platform': _platform,
    });
    final errMap = map['error'] as Map<Object?, Object?>?;
    return SecureStorageResponse(
      operationId: operationId,
      success: (map['success'] as bool?) ?? false,
      keystoreSummary: (map['keystoreSummary'] as String?) ?? '',
      error: errMap != null ? BridgeError.fromMap(errMap) : null,
    );
  }

  @override
  Future<SecureStorageResponse> readEncrypted(String operationId, String key) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.NativeStorageBridge.readEncrypted', {
      'operationId': operationId,
      'key': key,
    });
    return SecureStorageResponse(
      operationId: operationId,
      success: (map['success'] as bool?) ?? false,
      value: map['value'] as String?,
    );
  }

  @override
  Future<SecureStorageResponse> deleteEncrypted(String operationId, String key) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.NativeStorageBridge.deleteEncrypted', {
      'operationId': operationId,
      'key': key,
    });
    return SecureStorageResponse(operationId: operationId, success: (map['success'] as bool?) ?? false);
  }

  @override
  Future<SecureStorageResponse> sealBackup(
    String operationId,
    String businessId,
    String businessName,
    String jsonPayload,
  ) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.NativeStorageBridge.sealBackup', {
      'operationId': operationId,
      'businessId': businessId,
      'businessName': businessName,
      'jsonPayload': jsonPayload,
    });
    return SecureStorageResponse(
      operationId: operationId,
      success: (map['success'] as bool?) ?? false,
      value: map['value'] as String?,
    );
  }

  @override
  Future<SecureStorageResponse> unsealBackup(String operationId, String envelopeOrBusinessId) async {
    final map = await _host.invoke('dev.flutter.pigeon.universal_pos.NativeStorageBridge.unsealBackup', {
      'operationId': operationId,
      'key': envelopeOrBusinessId,
    });
    return SecureStorageResponse(
      operationId: operationId,
      success: (map['success'] as bool?) ?? false,
      value: map['value'] as String?,
    );
  }

  @override
  bool cancel(String operationId) => true;
}
