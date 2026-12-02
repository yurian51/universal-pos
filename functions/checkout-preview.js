"use strict";

const { HttpsError } = require("firebase-functions/v2/https");
const { calculateCheckoutTotals } = require("./checkout-totals");

const ID = /^[A-Za-z0-9_-]{1,128}$/;
const DEFAULT_SALE_ROLES = new Set([
  "GENERAL_MANAGER", "MANAGER", "BRANCH_MANAGER", "CASHIER", "SALESPERSON",
]);
const ADMIN_ROLES = new Set([
  "PLATFORM_SUPER_ADMIN", "ORGANIZATION_OWNER", "BUSINESS_OWNER", "ADMIN",
  "SUPER_ADMIN", "SUPER_ADMINISTRATOR", "ROOT_ADMIN", "OWNER", "ADMINISTRATOR", "STORE_ADMIN",
]);

function invalid(message) {
  throw new HttpsError("invalid-argument", message);
}

function hasOnlyKeys(value, keys) {
  return value !== null && typeof value === "object" && !Array.isArray(value) &&
    Object.keys(value).every((key) => keys.includes(key));
}

function parsePreviewRequest(data) {
  if (!hasOnlyKeys(data, ["businessId", "branchId", "items"]) ||
      typeof data.businessId !== "string" || !ID.test(data.businessId) ||
      typeof data.branchId !== "string" || !ID.test(data.branchId) ||
      !Array.isArray(data.items) || data.items.length < 1 || data.items.length > 100) {
    invalid("Checkout preview request is invalid.");
  }
  const seen = new Set();
  const items = data.items.map((item) => {
    if (!hasOnlyKeys(item, ["productId", "quantity"]) ||
        typeof item.productId !== "string" || !ID.test(item.productId) ||
        typeof item.quantity !== "string" || !/^[1-9]\d{0,6}$/.test(item.quantity) ||
        seen.has(item.productId)) {
      invalid("Checkout preview items must contain unique product IDs and positive whole-unit quantities.");
    }
    seen.add(item.productId);
    return { productId: item.productId, quantity: item.quantity };
  });
  return { businessId: data.businessId, branchId: data.branchId, items };
}

function assertCheckoutAccess(auth, business, member, branchId) {
  if (!auth?.uid || auth.token?.email_verified !== true) {
    throw new HttpsError("unauthenticated", "Sign in with a verified email to preview checkout.");
  }
  if (!business) throw new HttpsError("not-found", "Business not found.");
  if (business.ownerId === auth.uid) return;
  if (!member || member.userId !== auth.uid || member.isActive !== true ||
      !Array.isArray(business.memberUids) || !business.memberUids.includes(auth.uid)) {
    throw new HttpsError("permission-denied", "Active business membership is required.");
  }
  const role = typeof member.role === "string" ? member.role.trim().toUpperCase().replace(/[ -]/g, "_") : "";
  const normalizedRole = ({ STORE_MANAGER: "MANAGER" })[role] || role;
  const permissions = Array.isArray(member.permissions) ? member.permissions : [];
  const canSell = ADMIN_ROLES.has(normalizedRole) ||
    (permissions.length > 0 ? permissions.includes("CREATE_SALES") : DEFAULT_SALE_ROLES.has(normalizedRole));
  if (!canSell || (member.branchId && member.branchId !== branchId && !ADMIN_ROLES.has(normalizedRole))) {
    throw new HttpsError("permission-denied", "Sale permission for this branch is required.");
  }
}

function prepareTrustedCheckout({ request, business, branch, products }) {
  if (!branch || branch.isActive === false || (branch.businessId && branch.businessId !== request.businessId)) {
    throw new HttpsError("failed-precondition", "The branch is not active for this business.");
  }
  const lines = request.items.map(({ productId, quantity }) => {
    const product = products.get(productId);
    if (!product || (product.businessId && product.businessId !== request.businessId) ||
        (product.branchId && product.branchId !== request.branchId) ||
        product.isActive === false || product.isQuarantined === true) {
      throw new HttpsError("failed-precondition", `Product ${productId} is unavailable for this branch.`);
    }
    if (product.requiresPrescription === true) {
      throw new HttpsError("failed-precondition", "Prescription products are not supported in checkout preview yet.");
    }
    const itemType = product.itemType ?? "PRODUCT";
    const type = typeof itemType === "string" ? itemType.toUpperCase() : "";
    if (type !== "PRODUCT" && type !== "SERVICE") {
      throw new HttpsError("failed-precondition", "Product type is invalid.");
    }
    if (type === "PRODUCT") {
      if (!Number.isSafeInteger(product.stockQty ?? 0)) {
        throw new HttpsError("failed-precondition", "Product stock is invalid.");
      }
      if (business.allowNegativeStock !== true && (product.stockQty ?? 0) < Number(quantity)) {
        throw new HttpsError("failed-precondition", `Insufficient stock for product ${productId}.`);
      }
    }
    return {
      productId,
      quantity,
      unitPriceMinor: product.sellingPriceMinor ?? 0,
      unitCostMinor: product.purchasePriceMinor ?? 0,
      taxRateBps: product.taxRateBps ?? 1800,
      taxCalculationType: product.taxCalculationType ?? "PERCENTAGE",
      fixedTaxMinorPerUnit: product.fixedTaxMinorPerUnit ?? 0,
      taxEnabled: true,
    };
  });
  try {
    const totals = calculateCheckoutTotals({
      items: lines,
      taxInclusivePricing: business.taxInclusivePricing ?? false,
      roundOffStep: business.roundOffStepMinor ?? 0,
    });
    return { lines, totals };
  } catch (error) {
    if (!(error instanceof RangeError)) throw error;
    throw new HttpsError("failed-precondition", "The business or product pricing configuration is invalid.");
  }
}

function preparePreview(input) {
  const { lines, totals } = prepareTrustedCheckout(input);
  const { costOfGoodsMinor, ...publicTotals } = totals;
  return {
    items: lines.map(({ productId, quantity, unitPriceMinor }) => ({ productId, quantity, unitPriceMinor })),
    totals: publicTotals,
  };
}

async function previewCheckout(firestore, auth, data) {
  if (!auth?.uid || auth.token?.email_verified !== true) {
    throw new HttpsError("unauthenticated", "Sign in with a verified email to preview checkout.");
  }
  const request = parsePreviewRequest(data);
  const businessRef = firestore.collection("businesses").doc(request.businessId);
  return firestore.runTransaction(async (transaction) => {
    const [businessSnap, memberSnap, branchSnap, ...productSnaps] = await Promise.all([
      transaction.get(businessRef),
      transaction.get(businessRef.collection("members").doc(auth.uid)),
      transaction.get(businessRef.collection("branches").doc(request.branchId)),
      ...request.items.map((item) => transaction.get(businessRef.collection("products").doc(item.productId))),
    ]);
    const business = businessSnap.exists ? businessSnap.data() : null;
    assertCheckoutAccess(auth, business, memberSnap.exists ? memberSnap.data() : null, request.branchId);
    return preparePreview({
      request,
      business,
      branch: branchSnap.exists ? branchSnap.data() : null,
      products: new Map(request.items.map((item, index) => [item.productId,
        productSnaps[index].exists ? productSnaps[index].data() : null])),
    });
  });
}

module.exports = { previewCheckout, parsePreviewRequest, assertCheckoutAccess, preparePreview, prepareTrustedCheckout };
