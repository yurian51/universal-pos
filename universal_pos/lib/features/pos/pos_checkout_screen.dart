import 'dart:convert';
import 'dart:typed_data';
import 'package:material_ui/material_ui.dart';
import 'package:intl/intl.dart';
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

  String _formatMinor(int minor) {
    final formatter = NumberFormat.decimalPattern('sw_TZ');
    return '${AppBrand.defaultCurrency} ${formatter.format(minor / 100)}';
  }

  int _quantityInCart(ProductModel product) {
    for (final line in _cart) {
      if (line.product.id == product.id) return line.quantity;
    }
    return 0;
  }

  @override
  void dispose() {
    _barcodeController.dispose();
    super.dispose();
  }

  Future<void> _parseBarcodeViaBridge(String raw) async {
    final payload = raw.trim();
    if (payload.isEmpty) {
      setState(() => _statusBanner = 'Enter or scan a barcode first');
      return;
    }
    try {
      final res = await widget.bridges.scanner.parseScannedCode(
        ScannerParseRequest(
          operationId: 'scan-${DateTime.now().millisecondsSinceEpoch}',
          rawPayload: payload,
        ),
      );
      if (!mounted) return;
      if (res.error != null) {
        setState(() => _statusBanner = 'Scan error (${res.error!.code.name}): ${res.error!.message}');
        return;
      }
      final lookupCode = [
        res.primaryLookupCode,
        res.barcode,
        res.sku,
        if (widget.bridges.platformLabel == 'android-kotlin') payload,
      ].firstWhere((value) => value.trim().isNotEmpty, orElse: () => '').trim();
      final matches = widget.catalog.where(
        (product) =>
            product.sku.trim().toLowerCase() == lookupCode.toLowerCase() ||
            product.barcode.trim().toLowerCase() == lookupCode.toLowerCase(),
      );
      if (matches.isEmpty) {
        setState(() => _statusBanner =
            'Scanned ${res.summaryLabel.isEmpty ? lookupCode : res.summaryLabel} — not in active branch catalog');
        return;
      }
      final product = matches.first;
      _addToCart(product);
      if (!mounted) return;
      _barcodeController.clear();
      setState(() => _statusBanner = 'Added ${product.name} (${res.kind})');
    } catch (error) {
      if (!mounted) return;
      setState(() => _statusBanner = 'Scanner unavailable: $error');
    }
  }

  void _addToCart(ProductModel product) {
    if (!product.isActive || product.stockQty <= 0) {
      setState(() => _statusBanner = '${product.name} is out of stock');
      return;
    }
    final idx = _cart.indexWhere((e) => e.product.id == product.id);
    final quantityInCart = idx >= 0 ? _cart[idx].quantity : 0;
    if (quantityInCart >= product.stockQty) {
      setState(() => _statusBanner =
          'Maximum available stock reached for ${product.name}: ${product.stockQty}');
      return;
    }
    setState(() {
      if (idx >= 0) {
        final cur = _cart[idx];
        _cart[idx] = CartLineItem(product: cur.product, quantity: cur.quantity + 1);
      } else {
        _cart.add(CartLineItem(product: product, quantity: 1));
      }
      _statusBanner = 'Added ${product.name}';
    });
  }

  void _changeCartQuantity(CartLineItem line, int delta) {
    final idx = _cart.indexWhere((e) => e.product.id == line.product.id);
    if (idx < 0) return;
    final nextQuantity = line.quantity + delta;
    if (nextQuantity <= 0) {
      setState(() => _cart.removeAt(idx));
      return;
    }
    if (nextQuantity > line.product.stockQty) {
      setState(() => _statusBanner =
          'Maximum available stock reached: ${line.product.stockQty}');
      return;
    }
    setState(() {
      _cart[idx] = CartLineItem(
        product: line.product,
        quantity: nextQuantity,
        discountMinor: line.discountMinor,
      );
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
    return LayoutBuilder(
      builder: (context, constraints) {
        final mobile = constraints.maxWidth < 600;
        final scanner = Padding(
          padding: const EdgeInsets.all(12),
          child: Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _barcodeController,
                  textInputAction: TextInputAction.search,
                  decoration: const InputDecoration(
                    labelText: 'Scan Barcode / QR Payload',
                    prefixIcon: Icon(Icons.qr_code),
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                  onSubmitted: _parseBarcodeViaBridge,
                ),
              ),
              const SizedBox(width: 8),
              FilledButton(
                onPressed: _submitting
                    ? null
                    : () => _parseBarcodeViaBridge(_barcodeController.text),
                child: const Text('Search'),
              ),
            ],
          ),
        );

        final catalog = ListView.builder(
          padding: const EdgeInsets.fromLTRB(12, 4, 12, 12),
          itemCount: widget.catalog.length,
          itemBuilder: (_, idx) {
            final item = widget.catalog[idx];
            final inCart = _quantityInCart(item);
            final remaining = item.stockQty - inCart;
            return Card(
              child: ListTile(
                title: Text(item.name),
                subtitle: Text('SKU ${item.sku} • Stock: ${remaining.clamp(0, item.stockQty)}'),
                trailing: FilledButton(
                  onPressed: remaining > 0 ? () => _addToCart(item) : null,
                  child: Text(_formatMinor(item.priceMinor)),
                ),
              ),
            );
          },
        );

        final cart = Card(
          margin: mobile ? const EdgeInsets.fromLTRB(12, 0, 12, 12) : const EdgeInsets.all(12),
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        'Current Cart (${_cart.fold(0, (sum, line) => sum + line.quantity)})',
                        style: Theme.of(context).textTheme.titleMedium,
                      ),
                    ),
                    if (_cart.isNotEmpty)
                      TextButton(
                        onPressed: () => setState(() => _cart.clear()),
                        child: const Text('Clear'),
                      ),
                  ],
                ),
                const Divider(),
                Expanded(
                  child: _cart.isEmpty
                      ? const Center(child: Text('Cart is empty'))
                      : ListView(
                          children: _cart
                              .map(
                                (line) => ListTile(
                                  dense: true,
                                  contentPadding: EdgeInsets.zero,
                                  title: Text(line.product.name),
                                  subtitle: Text(_formatMinor(line.lineTotalMinor)),
                                  trailing: Row(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      IconButton(
                                        tooltip: 'Decrease quantity',
                                        onPressed: () => _changeCartQuantity(line, -1),
                                        icon: const Icon(Icons.remove_circle_outline),
                                      ),
                                      Text('${line.quantity}',
                                          style: Theme.of(context).textTheme.titleMedium),
                                      IconButton(
                                        tooltip: 'Increase quantity',
                                        onPressed: () => _changeCartQuantity(line, 1),
                                        icon: const Icon(Icons.add_circle_outline),
                                      ),
                                    ],
                                  ),
                                ),
                              )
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
                  child: Text(
                    _submitting
                        ? 'Processing...'
                        : 'Charge ${_formatMinor(_cartTotalMinor)}',
                  ),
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
        );

        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            scanner,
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
              child: mobile
                  ? Column(
                      children: [
                        Expanded(flex: 3, child: catalog),
                        SizedBox(height: constraints.maxHeight < 650 ? 220 : 280, child: cart),
                      ],
                    )
                  : Row(
                      children: [
                        Expanded(flex: 3, child: catalog),
                        Expanded(flex: 2, child: cart),
                      ],
                    ),
            ),
          ],
        );
      },
    );
  }
}
