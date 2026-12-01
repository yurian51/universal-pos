const test = require("node:test");
const assert = require("node:assert/strict");
const { __test } = require("./index");

test("normalizes codes consistently for case-insensitive lookup", () => {
  assert.equal(__test.normalizeCode(" save5 "), "SAVE5");
  assert.equal(__test.findPromo({ promoCodes: [{ code: "Save5" }] }, "SAVE5").code, "Save5");
});

test("uses the business timezone when deriving the active promo date", () => {
  const instant = new Date("2026-12-01T01:00:00.000Z");
  assert.equal(__test.businessToday("America/Los_Angeles", instant), "2026-11-30");
});

test("promo windows are inclusive on their configured start and end dates", () => {
  const promo = { validFrom: "2026-12-01", validTo: "2026-12-01" };
  const business = { timezone: "UTC" };
  assert.doesNotThrow(() => __test.assertPromoWindow(promo, business, new Date("2026-12-01T12:00:00.000Z")));
  assert.throws(() => __test.assertPromoWindow(promo, business, new Date("2026-12-02T00:00:00.000Z")), /expired/);
  assert.throws(() => __test.assertPromoWindow({ validFrom: "2026-02-30" }, business), /YYYY-MM-DD/);
});

test("a client cannot change configured promo value or discount type", () => {
  assert.doesNotThrow(() => __test.assertDiscountMatchesPromo({ type: "PERCENT", value: 10 }, 0, 10));
  assert.throws(() => __test.assertDiscountMatchesPromo({ type: "PERCENT", value: 10 }, 0, 50), /terms changed/);
  assert.throws(() => __test.assertDiscountMatchesPromo({ type: "FIXED", value: 1000 }, 500, 0), /terms changed/);
});

test("promo usage limits default to uncapped only when absent or zero", () => {
  assert.equal(__test.getPromoMaxUses({}), 0);
  assert.equal(__test.getPromoMaxUses({ maxUses: 0 }), 0);
  assert.equal(__test.getPromoMaxUses({ maxUses: 5 }), 5);
});

test("invalid configured promo usage limits fail closed", () => {
  for (const maxUses of ["5", -1, 1.5, Number.MAX_SAFE_INTEGER + 1, null]) {
    assert.throws(() => __test.getPromoMaxUses({ maxUses }), /usage limit configuration is invalid/);
  }
});
