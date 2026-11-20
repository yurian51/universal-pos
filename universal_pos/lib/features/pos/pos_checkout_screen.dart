import 'dart:convert';
import 'dart:typed_data';
import 'package:flutter/material.dart';
import '../../core/app_brand.dart';
import '../../core/security/rbac_guard.dart';
import '../../domain/engines/transaction_engine.dart';
import '../../domain/models/pos_models.dart';
import '../../integrations/pigeon_generated/universal_pos_bridges.g.dart';
import '../../integrations/platform/platform_bridge_registry.dart';

class PosCheckoutScreen extends StatefulWidget {
  const PosCheckoutScreen({
    super.key,
    required this.bridges,
    required this.activeRole,
    required this.activeShift,
    required this.catalog,
    this.isOnline = true,
  });

  final UniversalPosBridgeSet bridges;
  final PosRole activeRole;
  final CashShiftModel activeShift;
  final List<ProductModel> catalog;
  final bool isOnline;

  @override
  State<PosCheckoutScreen> createState() => _PosCheckoutScreenState();
}

class _PosCheckoutScreenState extends State<PosCheckoutScreen> {
  final _engine = PosTransactionEngine();
  final _barcodeController = TextEditingController();
  final List<CartLineItem> _cart = [];
  String _selectedMethod = 'CASH';
  String _statusBanner = '';
  CompletedSaleResult? _lastSale;
  bool _submitting = false;

  int get _cartTotalMinor => _cart.fold(0, (sum, line) => sum + line.lineTotalMinor);

  @override
  void dispose() {
    _barcodeController.dispose();
    super.dispose();
  }

  Future<void> _parseBarcodeViaBridge(String raw) async {
    final res = await widget.bridges.scanner.parseScannedCode(
      ScannerParseRequest(
        operationId: 'scan-${DateTime.now().millisecondsSinceEpoch}',
        rawPayload: raw,
      ),
    );
    if (!mounted) return;
    if (res.error != null) {
      setState(() => _statusBanner = 'Scan error (${res.error!.code.name}): ${res.error!.message}');
      return;
    }
    final match = widget.catalog.where(
      (p) => p.sku == res.primaryLookupCode || p.barcode == res.primaryLookupCode,
    );
    if (match.isEmpty) {
      setState(() => _statusBanner = 'Scanned ${res.summaryLabel} — not in active branch catalog');
      return;
    }
    _addToCart(match.first);
    setState(() => _statusBanner = 'Added ${match.first.name} (${res.kind})');
  }

  void _addToCart(ProductModel product) {
    final idx = _cart.indexWhere((e) => e.product.id == product.id);
    setState(() {
      if (idx >= 0) {
        final cur = _cart[idx];
        _cart[idx] = CartLineItem(product: cur.product, quantity: cur.quantity + 1);
      } else {
        _cart.add(CartLineItem(product: product, quantity: 1));
      }
    });
  }

  Future<void> _finalizeSale() async {
    if (_cart.isEmpty || _submitting) return;
    setState(() {
      _submitting = true;
      _statusBanner = 'Executing 9-stage checkout pipeline...';
    });
    final txId = 'tx-${DateTime.now().millisecondsSinceEpoch}';
    try {
      final result = await _engine.executeSale(
        transactionId: txId,
        idempotencyKey: 'idem-$txId',
        businessId: widget.activeShift.businessId,
        branchId: widget.activeShift.branchId,
        activeShift: widget.activeShift,
        actorRole: widget.activeRole,
        items: List<CartLineItem>.from(_cart),
        payments: [
          PaymentSplitRequest(
            idempotencyKey: 'pay-$txId-1',
            methodCode: _selectedMethod,
            amountMinor: _cartTotalMinor,
          ),
        ],
        currency: AppBrand.defaultCurrency,
        paymentBridge: widget.bridges.paymentTerminal,
        isOnline: widget.isOnline,
      );
      if (!mounted) return;
      setState(() {
        _lastSale = result;
        _cart.clear();
        _statusBanner = result.balanceDueMinor == 0
            ? 'Sale ${result.receiptNumber} finalized & balanced.'
            : 'Sale ${result.receiptNumber} recorded PENDING verification (${result.allocations.first.status}).';
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _statusBanner = 'Checkout blocked: $e');
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  Future<void> _printLastReceipt() async {
    final sale = _lastSale;
    if (sale == null) return;
    final bytes = Uint8List.fromList(
      utf8.encode('${AppBrand.appName}\nReceipt: ${sale.receiptNumber}\nTotal: ${sale.totalMinor}\nQR: ${sale.qrVerificationPayload}\n\n'),
    );
    final res = await widget.bridges.printer.printEscPos(
      PrinterPrintRequest(
        operationId: 'print-${sale.transactionId}',
        printerId: 'default-thermal',
        transport: PrinterTransport.bluetooth,
        escPosPayload: bytes,
      ),
    );
    if (!mounted) return;
    setState(() {
      _statusBanner = res.confirmed
          ? 'Printer confirmed ${res.bytesTransferred} bytes: ${res.confirmationMessage}'
          : 'Print NOT confirmed (${res.error?.code.name ?? 'DISCONNECTED'}): ${res.error?.message ?? ''}';
    });
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.all(12),
          child: Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _barcodeController,
                  decoration: const InputDecoration(
                    labelText: 'Scan Barcode / QR Payload',
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                  onSubmitted: _parseBarcodeViaBridge,
                ),
              ),
              const SizedBox(width: 8),
              FilledButton.icon(
                onPressed: () => _parseBarcodeViaBridge(_barcodeController.text),
                icon: const Icon(Icons.qr_code_scanner),
                label: const Text('Parse'),
              ),
            ],
          ),
        ),
        if (_statusBanner.isNotEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12),
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(10),
                child: Text(_statusBanner),
              ),
            ),
          ),
        Expanded(
          child: Row(
            children: [
              Expanded(
                flex: 3,
                child: ListView.builder(
                  padding: const EdgeInsets.all(12),
                  itemCount: widget.catalog.length,
                  itemBuilder: (_, idx) {
                    final item = widget.catalog[idx];
                    return Card(
                      child: ListTile(
                        title: Text(item.name),
                        subtitle: Text('SKU ${item.sku} • Stock: ${item.stockQty}'),
                        trailing: FilledButton(
                          onPressed: item.stockQty > 0 ? () => _addToCart(item) : null,
                          child: Text('${AppBrand.defaultCurrency} ${item.priceMinor}'),
                        ),
                      ),
                    );
                  },
                ),
              ),
              Expanded(
                flex: 2,
                child: Card(
                  margin: const EdgeInsets.all(12),
                  child: Padding(
                    padding: const EdgeInsets.all(12),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Text('Current Cart (${_cart.length})', style: Theme.of(context).textTheme.titleMedium),
                        const Divider(),
                        Expanded(
                          child: ListView(
                            children: _cart
                                .map((l) => ListTile(
                                      dense: true,
                                      title: Text('${l.product.name} x${l.quantity}'),
                                      trailing: Text('${l.lineTotalMinor}'),
                                    ))
                                .toList(),
                          ),
                        ),
                        DropdownButton<String>(
                          value: _selectedMethod,
                          isExpanded: true,
                          items: const [
                            DropdownMenuItem(value: 'CASH', child: Text('Cash Settlement')),
                            DropdownMenuItem(value: 'MPESA', child: Text('M-Pesa Mobile Money')),
                            DropdownMenuItem(value: 'CARD', child: Text('EMV Card Terminal')),
                          ],
                          onChanged: (v) {
                            if (v != null) setState(() => _selectedMethod = v);
                          },
                        ),
                        const SizedBox(height: 8),
                        FilledButton(
                          onPressed: _cart.isEmpty || _submitting ? null : _finalizeSale,
                          child: Text('Charge ${AppBrand.defaultCurrency} $_cartTotalMinor'),
                        ),
                        if (_lastSale != null) ...[
                          const SizedBox(height: 8),
                          OutlinedButton.icon(
                            onPressed: _printLastReceipt,
                            icon: const Icon(Icons.print),
                            label: Text('Print ${_lastSale!.receiptNumber}'),
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
