import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:universal_pos/domain/models/pos_models.dart';
import 'package:universal_pos/features/pos/pos_checkout_screen.dart';
import 'package:universal_pos/integrations/pigeon_generated/universal_pos_bridges.g.dart';
import 'package:universal_pos/integrations/platform/platform_bridge_registry.dart';

class _ScannerBridge implements ScannerBridge {
  @override
  Future<ScannerParseResponse> parseScannedCode(ScannerParseRequest request) async {
    return ScannerParseResponse(
      operationId: request.operationId,
      kind: 'UNKNOWN',
      primaryLookupCode: '',
      barcode: '',
      sku: '',
      productName: '',
      receiptNumber: '',
      summaryLabel: '',
    );
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

class _UnusedBridge implements
    PrinterBridge,
    CashDrawerBridge,
    NFCBridge,
    PaymentTerminalBridge,
    DeviceManagementBridge,
    BiometricBridge,
    BackgroundServiceBridge,
    NativeStorageBridge {
  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  const product = ProductModel(
    id: 'product-1',
    businessId: 'business-1',
    branchId: 'branch-1',
    sku: 'SKU-1',
    barcode: '0123456789',
    name: 'Test product',
    costMinor: 400,
    priceMinor: 1000,
    stockQty: 2,
  );
  const shift = CashShiftModel(
    id: 'shift-1',
    businessId: 'business-1',
    branchId: 'branch-1',
    cashierId: 'cashier-1',
    openingFloatMinor: 50000,
    status: 'OPEN',
  );

  testWidgets('Android checkout resolves a raw scanner payload when the host omits a lookup code', (tester) async {
    final unusedBridge = _UnusedBridge();
    final bridges = UniversalPosBridgeSet(
      platformLabel: 'android-kotlin',
      printer: unusedBridge,
      scanner: _ScannerBridge(),
      cashDrawer: unusedBridge,
      nfc: unusedBridge,
      paymentTerminal: unusedBridge,
      deviceManagement: unusedBridge,
      biometric: unusedBridge,
      backgroundService: unusedBridge,
      nativeStorage: unusedBridge,
    );

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: SizedBox(
            height: 800,
            child: PosCheckoutScreen(
              bridges: bridges,
              activeRole: PosRole.owner,
              activeShift: shift,
              catalog: const [product],
            ),
          ),
        ),
      ),
    );

    final scannerInput = find.byType(TextField).first;
    await tester.enterText(scannerInput, '  0123456789 \n');
    await tester.tap(find.text('Search'));
    await tester.pumpAndSettle();

    expect(find.textContaining('Current Cart (1)'), findsOneWidget);
    expect(find.text('Added Test product (UNKNOWN)'), findsOneWidget);
    expect(tester.widget<TextField>(scannerInput).controller!.text, isEmpty);
  });
}
