import 'package:flutter_test/flutter_test.dart';
import 'package:universal_pos/domain/engines/document_numbering.dart';

void main() {
  group('FinancialYear', () {
    test('calendar year when starting in January', () {
      expect(FinancialYear.labelFor(DateTime(2026, 11, 26)), '2026');
    });

    test('split year when starting in July', () {
      expect(FinancialYear.labelFor(DateTime(2026, 6, 30), startMonth: 7), '2025-26');
      expect(FinancialYear.labelFor(DateTime(2026, 7, 1), startMonth: 7), '2026-27');
    });
  });

  group('DocumentNumberFormatter', () {
    test('formats padded number and sanitizes segments', () {
      expect(
        DocumentNumberFormatter.format(prefix: 'inv ', branchCode: 'dar-01', financialYear: '2026', sequence: 42),
        'INV-DAR01-2026-000042',
      );
    });

    test('omits blank branch code', () {
      expect(
        DocumentNumberFormatter.format(prefix: 'RCP', branchCode: '', financialYear: '2026', sequence: 1),
        'RCP-2026-000001',
      );
    });

    test('rejects non-positive sequence', () {
      expect(
        () => DocumentNumberFormatter.format(prefix: 'X', branchCode: '', financialYear: '2026', sequence: 0),
        throwsArgumentError,
      );
    });
  });

  group('DocumentNumberService', () {
    test('increments per scope and restarts for new year or branch', () async {
      final service = DocumentNumberService(InMemoryDocumentSequenceStore(), prefixes: const {'SALE': 'TZ'});
      final first = await service.next(businessId: 'b1', branchId: 'main', type: DocumentType.sale, at: DateTime(2026, 3));
      final second = await service.next(businessId: 'b1', branchId: 'main', type: DocumentType.sale, at: DateTime(2026, 4));
      final otherBranch = await service.next(businessId: 'b1', branchId: 'arusha', type: DocumentType.sale, at: DateTime(2026, 4));
      final nextYear = await service.next(businessId: 'b1', branchId: 'main', type: DocumentType.sale, at: DateTime(2027, 1));

      expect(first, 'TZ-2026-000001');
      expect(second, 'TZ-2026-000002');
      expect(otherBranch, 'TZ-2026-000001');
      expect(nextYear, 'TZ-2027-000001');
    });

    test('advanceTo never moves backward', () async {
      final store = InMemoryDocumentSequenceStore();
      const scope = DocumentSequenceScope(
        businessId: 'b1',
        branchId: 'main',
        documentType: DocumentType.receipt,
        financialYear: '2026',
      );
      expect(await store.advanceTo(scope, prefix: 'RCP', nextNumber: 10), isTrue);
      expect(await store.advanceTo(scope, prefix: 'RCP', nextNumber: 5), isFalse);
      expect(await store.allocateNext(scope, prefix: 'RCP'), 10);
    });
  });
}
