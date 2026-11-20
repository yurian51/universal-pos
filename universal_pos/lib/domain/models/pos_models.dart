enum TransactionLifecycleStage {
  cart,
  priceValidation,
  taxCalculation,
  paymentInitiation,
  paymentConfirmation,
  receiptGeneration,
  inventoryUpdate,
  accountingPosting,
  reconciliation,
}

enum SyncState { localOnly, queued, syncing, synced, conflict }

class ProductModel {
  const ProductModel({
    required this.id,
    required this.businessId,
    required this.branchId,
    required this.sku,
    this.barcode = '',
    required this.name,
    this.category = 'General',
    this.unit = 'pcs',
    required this.costMinor,
    required this.priceMinor,
    this.taxRateBps = 1800,
    required this.stockQty,
    this.minStockLevel = 5,
    this.isActive = true,
  });

  final String id;
  final String businessId;
  final String branchId;
  final String sku;
  final String barcode;
  final String name;
  final String category;
  final String unit;
  final int costMinor;
  final int priceMinor;
  final int taxRateBps;
  final int stockQty;
  final int minStockLevel;
  final bool isActive;

  ProductModel copyWith({int? stockQty, int? priceMinor}) => ProductModel(
        id: id,
        businessId: businessId,
        branchId: branchId,
        sku: sku,
        barcode: barcode,
        name: name,
        category: category,
        unit: unit,
        costMinor: costMinor,
        priceMinor: priceMinor ?? this.priceMinor,
        taxRateBps: taxRateBps,
        stockQty: stockQty ?? this.stockQty,
        minStockLevel: minStockLevel,
        isActive: isActive,
      );
}

class CartLineItem {
  const CartLineItem({
    required this.product,
    required this.quantity,
    this.discountMinor = 0,
  });

  final ProductModel product;
  final int quantity;
  final int discountMinor;

  int get grossMinor => product.priceMinor * quantity;
  int get netPreTaxMinor => (grossMinor - discountMinor).clamp(0, grossMinor);
  int get taxMinor => ((netPreTaxMinor * product.taxRateBps) / 10000).round();
  int get lineTotalMinor => netPreTaxMinor + taxMinor;
}

class PaymentSplitRequest {
  const PaymentSplitRequest({
    required this.idempotencyKey,
    required this.methodCode,
    required this.amountMinor,
    this.reference = '',
    this.rawCardNumber,
    this.rawCvv,
  });

  final String idempotencyKey;
  final String methodCode;
  final int amountMinor;
  final String reference;
  final String? rawCardNumber;
  final String? rawCvv;
}

class RecordedPaymentAllocation {
  const RecordedPaymentAllocation({
    required this.idempotencyKey,
    required this.methodCode,
    required this.amountMinor,
    required this.confirmed,
    required this.gatewayConfigured,
    required this.status,
    required this.externalReference,
    required this.message,
  });

  final String idempotencyKey;
  final String methodCode;
  final int amountMinor;
  final bool confirmed;
  final bool gatewayConfigured;
  final String status;
  final String externalReference;
  final String message;
}

class JournalPosting {
  const JournalPosting({
    required this.accountCode,
    required this.accountName,
    this.debitMinor = 0,
    this.creditMinor = 0,
  });

  final String accountCode;
  final String accountName;
  final int debitMinor;
  final int creditMinor;
}

class CashShiftModel {
  const CashShiftModel({
    required this.id,
    required this.businessId,
    required this.branchId,
    required this.cashierId,
    required this.openingFloatMinor,
    this.expectedCashMinor = 0,
    this.closingCountedMinor,
    this.status = 'OPEN',
  });

  final String id;
  final String businessId;
  final String branchId;
  final String cashierId;
  final int openingFloatMinor;
  final int expectedCashMinor;
  final int? closingCountedMinor;
  final String status;

  int get varianceMinor =>
      closingCountedMinor == null ? 0 : closingCountedMinor! - (openingFloatMinor + expectedCashMinor);
}

class CompletedSaleResult {
  const CompletedSaleResult({
    required this.transactionId,
    required this.idempotencyKey,
    required this.receiptNumber,
    required this.qrVerificationPayload,
    required this.stageReached,
    required this.subtotalMinor,
    required this.discountMinor,
    required this.taxMinor,
    required this.totalMinor,
    required this.paidConfirmedMinor,
    required this.balanceDueMinor,
    required this.allocations,
    required this.journalPostings,
    required this.syncState,
  });

  final String transactionId;
  final String idempotencyKey;
  final String receiptNumber;
  final String qrVerificationPayload;
  final TransactionLifecycleStage stageReached;
  final int subtotalMinor;
  final int discountMinor;
  final int taxMinor;
  final int totalMinor;
  final int paidConfirmedMinor;
  final int balanceDueMinor;
  final List<RecordedPaymentAllocation> allocations;
  final List<JournalPosting> journalPostings;
  final SyncState syncState;
}
