import 'dart:convert';

enum TranslationReviewStatus { missing, aiSuggested, inReview, approved, rejected, published }

class TranslationGapReport {
  const TranslationGapReport({
    required this.organizationId,
    required this.targetLocale,
    required this.totalKeys,
    required this.translatedKeys,
    required this.missingKeys,
    required this.invalidPlaceholderKeys,
    required this.completionPct,
  });

  final String organizationId;
  final String targetLocale;
  final int totalKeys;
  final int translatedKeys;
  final List<String> missingKeys;
  final List<String> invalidPlaceholderKeys;
  final double completionPct;
}

class LanguagePackManifest {
  const LanguagePackManifest({
    required this.organizationId,
    required this.localeCode,
    required this.version,
    required this.isRtl,
    required this.entries,
  });

  final String organizationId;
  final String localeCode;
  final int version;
  final bool isRtl;
  final Map<String, String> entries;
}

/// Cross-platform Global i18n/l10n Engine extending Flutter Universal POS
/// with placeholder integrity checks, AI auto-publish guardrails, and RTL metadata.
class GlobalLocalizationEngine {
  static final RegExp _placeholderRegex = RegExp(r'(\{\{[^{}]+\}\}|\{[a-zA-Z0-9_]+\}|%\d*\$?[sdif])');

  static const Map<String, String> baselineEnglish = {
    'nav.dashboard': 'Dashboard',
    'nav.pos': 'POS',
    'nav.inventory': 'Inventory',
    'nav.automation': 'n8n Automation',
    'pos.total_items_notice': 'Scanned {count} items for {branch}',
    'pos.receipt_total': 'Receipt #{receiptNumber} total: {amount}',
    'payment.pending_notice': 'Awaiting {provider} confirmation for %s',
  };

  static List<String> extractPlaceholders(String text) {
    final items = _placeholderRegex.allMatches(text).map((m) => m.group(0)!).toList();
    items.sort();
    return items;
  }

  static List<String> validatePlaceholders(String sourceText, String translatedText) {
    final expected = extractPlaceholders(sourceText);
    final actual = extractPlaceholders(translatedText);
    if (jsonEncode(expected) == jsonEncode(actual)) return const [];
    final missing = expected.where((p) => !actual.contains(p)).toList();
    final extra = actual.where((p) => !expected.contains(p)).toList();
    return [
      if (missing.isNotEmpty) 'Missing placeholders: ${missing.join(', ')}',
      if (extra.isNotEmpty) 'Unexpected placeholders: ${extra.join(', ')}',
    ];
  }

  static TranslationGapReport detectGaps({
    required String organizationId,
    required String targetLocale,
    required Map<String, String> currentEntries,
  }) {
    final missing = <String>[];
    final invalidPlaceholders = <String>[];
    baselineEnglish.forEach((key, source) {
      final candidate = (currentEntries[key] ?? '').trim();
      if (candidate.isEmpty) {
        missing.add(key);
      } else if (validatePlaceholders(source, candidate).isNotEmpty) {
        invalidPlaceholders.add(key);
      }
    });
    final total = baselineEnglish.length;
    final valid = (total - missing.length - invalidPlaceholders.length).clamp(0, total);
    return TranslationGapReport(
      organizationId: organizationId,
      targetLocale: targetLocale,
      totalKeys: total,
      translatedKeys: valid,
      missingKeys: missing,
      invalidPlaceholderKeys: invalidPlaceholders,
      completionPct: total == 0 ? 100.0 : (valid / total) * 100.0,
    );
  }

  static bool canAutoPublishAiTranslation({
    required bool allowAiAutoPublishPolicy,
    required List<String> placeholderErrors,
  }) {
    return allowAiAutoPublishPolicy && placeholderErrors.isEmpty;
  }
}
