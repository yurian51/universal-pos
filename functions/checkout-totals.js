"use strict";

const MAX_SAFE = BigInt(Number.MAX_SAFE_INTEGER);

function integer(value, name, { min = 0, max = Number.MAX_SAFE_INTEGER } = {}) {
  if (!Number.isSafeInteger(value) || value < min || value > max) {
    throw new RangeError(`${name} is invalid`);
  }
  return BigInt(value);
}

function quantity(value) {
  if (typeof value !== "string" || !/^(?:0|[1-9]\d{0,6})(?:\.\d{1,6})?$/.test(value)) {
    throw new RangeError("quantity is invalid");
  }
  const [whole, decimal = ""] = value.split(".");
  const denominator = 10n ** BigInt(decimal.length);
  const numerator = BigInt(whole) * denominator + BigInt(decimal || "0");
  if (numerator === 0n) throw new RangeError("quantity must be positive");
  return { numerator, denominator };
}

function roundHalfUp(numerator, denominator) {
  return (numerator * 2n + denominator) / (2n * denominator);
}

function gcd(a, b) {
  while (b !== 0n) [a, b] = [b, a % b];
  return a;
}

function addFractions(a, b) {
  const divisor = gcd(a.denominator, b.denominator);
  const numerator = a.numerator * (b.denominator / divisor) + b.numerator * (a.denominator / divisor);
  const denominator = a.denominator * (b.denominator / divisor);
  const reduced = gcd(numerator, denominator);
  return { numerator: numerator / reduced, denominator: denominator / reduced };
}

function asSafeNumber(value, name) {
  if (value < 0n || value > MAX_SAFE) throw new RangeError(`${name} exceeds the safe range`);
  return Number(value);
}

/** Calculate from trusted catalog, business and authorized discount values, never client-supplied totals. */
function calculateCheckoutTotals({ items, cartDiscountMinor = 0, cartDiscountPercent = 0,
  taxInclusivePricing = false, additionalChargeMinor = 0, roundOffStep = 0 }) {
  if (!Array.isArray(items) || items.length === 0 || items.length > 100) throw new RangeError("items are invalid");
  if (typeof taxInclusivePricing !== "boolean") throw new RangeError("taxInclusivePricing is invalid");
  const cartFixed = integer(cartDiscountMinor, "cartDiscountMinor");
  const cartPercent = integer(cartDiscountPercent, "cartDiscountPercent", { max: 100 });
  const extra = integer(additionalChargeMinor, "additionalChargeMinor");
  const step = integer(roundOffStep, "roundOffStep");
  const lines = items.map((item) => {
    if (!item || typeof item !== "object") throw new RangeError("item is invalid");
    const qty = quantity(item.quantity);
    const price = integer(item.unitPriceMinor, "unitPriceMinor", { min: 1 });
    const cost = integer(item.unitCostMinor, "unitCostMinor");
    const fixed = integer(item.lineDiscountMinor ?? 0, "lineDiscountMinor");
    const percent = integer(item.lineDiscountPercent ?? 0, "lineDiscountPercent", { max: 100 });
    const rate = integer(item.taxRateBps ?? 0, "taxRateBps", { max: 100000 });
    const fixedTax = integer(item.fixedTaxMinorPerUnit ?? 0, "fixedTaxMinorPerUnit");
    if (typeof item.taxEnabled !== "boolean") throw new RangeError("taxEnabled is invalid");
    if (!["PERCENTAGE", "FIXED_AMOUNT"].includes(item.taxCalculationType)) throw new RangeError("taxCalculationType is invalid");
    const gross = roundHalfUp(price * qty.numerator, qty.denominator);
    const discount = fixed + roundHalfUp(gross * percent, 100n);
    const net = gross - (discount > gross ? gross : discount);
    return { qty, gross, net, cost: roundHalfUp(cost * qty.numerator, qty.denominator), rate, fixedTax,
      taxEnabled: item.taxEnabled, taxCalculationType: item.taxCalculationType };
  });
  const subtotal = lines.reduce((sum, line) => sum + line.gross, 0n);
  const afterLine = lines.reduce((sum, line) => sum + line.net, 0n);
  const lineDiscounts = subtotal - afterLine;
  const requestedCart = cartFixed + roundHalfUp(afterLine * cartPercent, 100n);
  const cartDiscount = requestedCart > afterLine ? afterLine : requestedCart;
  const afterDiscount = afterLine - cartDiscount;
  let inclusiveTax = { numerator: 0n, denominator: 1n };
  let exclusiveTax = 0n;
  if (afterLine > 0n) {
    for (const line of lines) {
      if (!line.taxEnabled || line.net === 0n) continue;
      const tax = line.taxCalculationType === "PERCENTAGE"
        ? { numerator: line.net * line.rate * afterDiscount,
          denominator: (taxInclusivePricing ? 10000n + line.rate : 10000n) * afterLine }
        : { numerator: line.fixedTax * line.qty.numerator * afterDiscount,
          denominator: line.qty.denominator * afterLine };
      if (taxInclusivePricing) inclusiveTax = addFractions(inclusiveTax, tax);
      else exclusiveTax += roundHalfUp(tax.numerator, tax.denominator);
    }
  }
  let tax = taxInclusivePricing ? roundHalfUp(inclusiveTax.numerator, inclusiveTax.denominator) : exclusiveTax;
  if (taxInclusivePricing && tax > afterDiscount) tax = afterDiscount;
  const taxable = taxInclusivePricing ? afterDiscount - tax : afterDiscount;
  const beforeRound = afterDiscount + (taxInclusivePricing ? 0n : tax) + extra;
  const rounded = step > 1n && beforeRound > 0n ? ((beforeRound + step / 2n) / step) * step : beforeRound;
  const cost = lines.reduce((sum, line) => sum + line.cost, 0n);
  const signedRound = rounded - beforeRound;
  if (signedRound > MAX_SAFE || signedRound < -MAX_SAFE) throw new RangeError("roundOffMinor exceeds the safe range");
  return {
    subtotalMinor: asSafeNumber(subtotal, "subtotalMinor"),
    lineDiscountsMinor: asSafeNumber(lineDiscounts, "lineDiscountsMinor"),
    cartDiscountMinor: asSafeNumber(cartDiscount, "cartDiscountMinor"),
    totalDiscountMinor: asSafeNumber(lineDiscounts + cartDiscount, "totalDiscountMinor"),
    taxableAmountMinor: asSafeNumber(taxable, "taxableAmountMinor"),
    taxMinor: asSafeNumber(tax, "taxMinor"),
    additionalChargeMinor: asSafeNumber(extra, "additionalChargeMinor"),
    roundOffMinor: Number(signedRound),
    totalMinor: asSafeNumber(rounded, "totalMinor"),
    costOfGoodsMinor: asSafeNumber(cost, "costOfGoodsMinor"),
  };
}

module.exports = { calculateCheckoutTotals };
