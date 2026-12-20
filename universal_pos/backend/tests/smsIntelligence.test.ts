import assert from 'node:assert/strict';
import { describe, test } from 'node:test';
import {
  analyzeMessageIntelligence,
  detectMessageLanguage,
  scanSensitiveMessageContent,
  suggestSmsCategory,
} from '../src/modules/sms/sms.intelligence';

describe('SMS Intelligence Engine (Backend)', () => {
  test('detects Swahili, English, and Mixed messages accurately', () => {
    assert.equal(detectMessageLanguage('Habari ndugu Asha, asante kwa malipo yako leo.'), 'SWAHILI');
    assert.equal(detectMessageLanguage('Hello dear customer, thank you for your payment today.'), 'ENGLISH');
    assert.equal(detectMessageLanguage('Habari Asha, your invoice payment imepokelewa leo.'), 'MIXED');
  });

  test('suggests categories based on message text', () => {
    assert.equal(suggestSmsCategory('Reminder of your debt balance'), 'DEBT_REMINDER');
    assert.equal(suggestSmsCategory('Ankara yako imepita muda'), 'INVOICE_OVERDUE');
    assert.equal(suggestSmsCategory('Low stock alert for A4 Paper'), 'LOW_STOCK_ALERT');
  });

  test('blocks leaked API keys, passwords, and Luhn-valid card PANs', () => {
    const keyReport = analyzeMessageIntelligence('Token sk_live_1234567890abcdef');
    assert.equal(keyReport.hasBlockingRisk, true);
    assert.equal(keyReport.sensitiveFindings[0]?.code, 'SECRET_TOKEN_LEAK');

    const pwdFindings = scanSensitiveMessageContent('password=TopSecretValue');
    assert.equal(pwdFindings.some((f) => f.code === 'PASSWORD_OR_CVV_LEAK'), true);

    const cardFindings = scanSensitiveMessageContent('Card 4242 4242 4242 4242');
    assert.equal(cardFindings.some((f) => f.code === 'CARD_PAN_LEAK'), true);

    const safe = analyzeMessageIntelligence('Habari Asha, risiti #204 imelipwa.');
    assert.equal(safe.hasBlockingRisk, false);
  });
});
