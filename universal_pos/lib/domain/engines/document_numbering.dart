/// Gap-controlled sequential document numbering per
/// business + branch + document type + financial year.
/// Mirrors `space.altavox.domain.numbering` on the Android side.
enum DocumentType {
  sale('SALE', 'INV'),
  receipt('RECEIPT', 'RCP'),
  quotation('QUOTATION', 'QTN'),
  order('ORDER', 'SO'),
  proforma('PROFORMA', 'PF'),
  challan('CHALLAN', 'DC'),
  purchase('PURCHASE', 'PUR'),
  expense('EXPENSE', 'EXP'),
  paymentIn('PAYMENT_IN', 'PIN'),
  paymentOut('PAYMENT_OUT', 'POUT'),
  offlineSale('OFFLINE_SALE', 'OFF');

  const DocumentType(this.key, this.defaultPrefix);
  final String key;
  final String defaultPrefix;

  static DocumentType? fromKey(String key) {
    final normalized = key.trim().toUpperCase();
    for (final type in DocumentType.values) {
      if (type.key == normalized) return type;
    }
    return null;
  }
}

class FinancialYear {
  const FinancialYear._();

  /// `2026` for calendar years, `2026-27` when the year starts after January.
  static String labelFor(DateTime date, {int startMonth = 1}) {
    if (startMonth < 1 || startMonth > 12) {
      throw ArgumentError.value(startMonth, 'startMonth', 'must be between 1 and 12');
    }
    if (startMonth == 1) return date.year.toString();
    final startYear = date.month >= startMonth ? date.year : date.year - 1;
    final endShort = ((startYear + 1) % 100).toString().padLeft(2, '0');
    return '$startYear-$endShort';
  }
}

class DocumentNumberFormatter {
  const DocumentNumberFormatter._();

  static final RegExp _unsafe = RegExp(r'[^A-Za-z0-9]');
  static final RegExp _unsafeYear = RegExp(r'[^0-9-]');

  static String sanitizeSegment(String raw, {int maxLength = 12}) {
    final cleaned = raw.trim().toUpperCase().replaceAll(_unsafe, '');
    return cleaned.length > maxLength ? cleaned.substring(0, maxLength) : cleaned;
  }

  /// Formats `PREFIX-BRANCH-FY-000001`; blank branch codes are omitted.
  static String format({
    required String prefix,
    required String branchCode,
    required String financialYear,
    required int sequence,
    int padding = 6,
  }) {
    if (sequence <= 0) throw ArgumentError.value(sequence, 'sequence', 'must be positive');
    if (padding < 1 || padding > 12) throw ArgumentError.value(padding, 'padding', 'must be 1..12');
    final cleanPrefix = sanitizeSegment(prefix);
    final cleanBranch = sanitizeSegment(branchCode, maxLength: 8);
    var cleanYear = financialYear.trim().replaceAll(_unsafeYear, '');
    if (cleanYear.length > 9) cleanYear = cleanYear.substring(0, 9);
    return [
      cleanPrefix.isEmpty ? 'DOC' : cleanPrefix,
      cleanBranch,
      cleanYear,
      sequence.toString().padLeft(padding, '0'),
    ].where((segment) => segment.isNotEmpty).join('-');
  }

  static String resolvePrefix(DocumentType type, Map<String, String> businessPrefixes) {
    final custom = businessPrefixes[type.key];
    return (custom == null || custom.trim().isEmpty) ? type.defaultPrefix : custom;
  }
}

class DocumentSequenceScope {
  const DocumentSequenceScope({
    required this.businessId,
    required this.branchId,
    required this.documentType,
    required this.financialYear,
  });

  final String businessId;
  final String branchId;
  final DocumentType documentType;
  final String financialYear;

  String get storageKey => '$businessId|$branchId|${documentType.key}|$financialYear';
}

/// Persistence contract for counters. Implementations must make
/// [allocateNext] atomic (e.g. a SQLite transaction).
abstract class DocumentSequenceStore {
  Future<int> allocateNext(DocumentSequenceScope scope, {required String prefix});

  /// Moves the counter forward, never backward. Returns true when it changed.
  Future<bool> advanceTo(DocumentSequenceScope scope, {required String prefix, required int nextNumber});
}

class InMemoryDocumentSequenceStore implements DocumentSequenceStore {
  final Map<String, int> _next = {};

  @override
  Future<int> allocateNext(DocumentSequenceScope scope, {required String prefix}) async {
    if (scope.businessId.trim().isEmpty) {
      throw ArgumentError('businessId is required for document numbering');
    }
    final allocated = _next[scope.storageKey] ?? 1;
    _next[scope.storageKey] = allocated + 1;
    return allocated;
  }

  @override
  Future<bool> advanceTo(DocumentSequenceScope scope, {required String prefix, required int nextNumber}) async {
    if (nextNumber <= 0) throw ArgumentError.value(nextNumber, 'nextNumber', 'must be positive');
    final current = _next[scope.storageKey];
    if (current != null && nextNumber <= current) return false;
    _next[scope.storageKey] = nextNumber;
    return true;
  }
}

class DocumentNumberService {
  DocumentNumberService(this._store, {this.financialYearStartMonth = 1, this.prefixes = const {}});

  final DocumentSequenceStore _store;
  final int financialYearStartMonth;
  final Map<String, String> prefixes;

  Future<String> next({
    required String businessId,
    required String branchId,
    required DocumentType type,
    String branchCode = '',
    DateTime? at,
  }) async {
    final year = FinancialYear.labelFor(at ?? DateTime.now(), startMonth: financialYearStartMonth);
    final prefix = DocumentNumberFormatter.resolvePrefix(type, prefixes);
    final sequence = await _store.allocateNext(
      DocumentSequenceScope(businessId: businessId, branchId: branchId, documentType: type, financialYear: year),
      prefix: prefix,
    );
    return DocumentNumberFormatter.format(
      prefix: prefix,
      branchCode: branchCode,
      financialYear: year,
      sequence: sequence,
    );
  }
}
