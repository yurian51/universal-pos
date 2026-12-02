"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { calculateCheckoutTotals } = require("./checkout-totals");

const item = (overrides = {}) => ({
  quantity: "2", unitPriceMinor: 12000, unitCostMinor: 8000,
  lineDiscountMinor: 2000, taxRateBps: 1800,
  taxCalculationType: "PERCENTAGE", taxEnabled: true, ...overrides,
});

test("matches Android exclusive VAT and proportional cart discounts", () => {
  const totals = calculateCheckoutTotals({ items: [item()], cartDiscountPercent: 10 });
  assert.equal(totals.subtotalMinor, 24000);
  assert.equal(totals.totalDiscountMinor, 4200);
  assert.equal(totals.taxableAmountMinor, 19800);
  assert.equal(totals.taxMinor, 3564);
  assert.equal(totals.totalMinor, 23364);
  assert.equal(totals.costOfGoodsMinor, 16000);
});

test("extracts inclusive VAT and handles fixed unit taxes", () => {
  const inclusive = calculateCheckoutTotals({ items: [item({ quantity: "1", unitPriceMinor: 11800, lineDiscountMinor: 0 })], taxInclusivePricing: true });
  assert.equal(inclusive.taxMinor, 1800);
  assert.equal(inclusive.taxableAmountMinor, 10000);
  assert.equal(inclusive.totalMinor, 11800);
  const fixed = item({ unitPriceMinor: 10000, lineDiscountMinor: 0, taxCalculationType: "FIXED_AMOUNT", fixedTaxMinorPerUnit: 500 });
  assert.equal(calculateCheckoutTotals({ items: [fixed] }).totalMinor, 21000);
  assert.equal(calculateCheckoutTotals({ items: [fixed], taxInclusivePricing: true }).taxableAmountMinor, 19000);
});

test("rounds fractional quantities, line taxes and explicit round-off", () => {
  const fractional = item({ quantity: "1.5", unitPriceMinor: 101, unitCostMinor: 3, lineDiscountMinor: 0, taxRateBps: 0 });
  const totals = calculateCheckoutTotals({ items: [fractional], roundOffStep: 10 });
  assert.equal(totals.subtotalMinor, 152);
  assert.equal(totals.costOfGoodsMinor, 5);
  assert.equal(totals.roundOffMinor, -2);
  assert.equal(totals.totalMinor, 150);
  const small = item({ quantity: "1", unitPriceMinor: 3, unitCostMinor: 0, lineDiscountMinor: 0, taxRateBps: 1800 });
  assert.equal(calculateCheckoutTotals({ items: [small, small] }).taxMinor, 2);
});

test("rejects malformed, negative, overflowing and ambiguous input", () => {
  for (const quantity of ["0", "-1", "1e3", "1.0000001", "01", "10000000"]) {
    assert.throws(() => calculateCheckoutTotals({ items: [item({ quantity })] }), RangeError);
  }
  assert.throws(() => calculateCheckoutTotals({ items: [item({ unitPriceMinor: -1 })] }), RangeError);
  assert.throws(() => calculateCheckoutTotals({ items: [item()], cartDiscountPercent: 101 }), RangeError);
  assert.throws(() => calculateCheckoutTotals({ items: [item({ quantity: "2", unitPriceMinor: Number.MAX_SAFE_INTEGER })] }), RangeError);
  assert.throws(() => calculateCheckoutTotals({ items: [] }), RangeError);
});
