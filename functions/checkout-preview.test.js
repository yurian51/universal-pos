"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { parsePreviewRequest, assertCheckoutAccess, preparePreview, previewCheckout } = require("./checkout-preview");

const request = { businessId: "biz", branchId: "branch", items: [{ productId: "p1", quantity: "2" }] };
const business = { ownerId: "owner", memberUids: ["cashier"], taxInclusivePricing: false };
const auth = { uid: "cashier", token: { email_verified: true } };
const member = { userId: "cashier", isActive: true, role: "CASHIER", branchId: "branch", permissions: [] };
const product = { businessId: "biz", branchId: "branch", sellingPriceMinor: 1000, purchasePriceMinor: 500, stockQty: 3, taxRateBps: 1800 };

function preview(overrides = {}) {
  return preparePreview({ request, business, branch: { businessId: "biz" }, products: new Map([["p1", product]]), ...overrides });
}

test("accepts only product IDs and whole quantities, without client pricing or totals", () => {
  assert.deepEqual(parsePreviewRequest(request), request);
  for (const value of [
    { ...request, totalMinor: 1 },
    { ...request, items: [{ ...request.items[0], unitPriceMinor: 1 }] },
    { ...request, items: [{ productId: "p1", quantity: "1.5" }] },
    { ...request, items: [{ productId: "p1", quantity: "0" }] },
    { ...request, items: [...request.items, ...request.items] },
    { ...request, branchId: "../branch" },
  ]) assert.throws(() => parsePreviewRequest(value), { code: "invalid-argument" });
});

test("requires verified active membership and branch-specific sale permission", () => {
  assert.doesNotThrow(() => assertCheckoutAccess(auth, business, member, "branch"));
  assert.doesNotThrow(() => assertCheckoutAccess({ uid: "owner", token: { email_verified: true } }, business, null, "branch"));
  assert.throws(() => assertCheckoutAccess({ uid: "cashier", token: {} }, business, member, "branch"), { code: "unauthenticated" });
  assert.throws(() => assertCheckoutAccess(auth, { ...business, memberUids: [] }, member, "branch"), { code: "permission-denied" });
  assert.throws(() => assertCheckoutAccess(auth, business, { ...member, isActive: false }, "branch"), { code: "permission-denied" });
  assert.throws(() => assertCheckoutAccess(auth, business, { ...member, userId: "other" }, "branch"), { code: "permission-denied" });
  assert.throws(() => assertCheckoutAccess(auth, business, { ...member, permissions: ["VIEW_SALES"] }, "branch"), { code: "permission-denied" });
  assert.throws(() => assertCheckoutAccess(auth, business, member, "other"), { code: "permission-denied" });
});

test("callable elevated roles match the canonical tenant role allowlist", () => {
  for (const role of ["ADMIN", "ADMINISTRATOR", "ROOT_ADMIN", "OWNER", "STORE_ADMIN", "SUPER_ADMIN", "SUPER_ADMINISTRATOR"]) {
    assert.throws(() => assertCheckoutAccess(auth, business, { ...member, role, permissions: [] }, "branch"), { code: "permission-denied" });
  }
  assert.throws(() => assertCheckoutAccess(auth, business, { ...member, role: "ADMIN", permissions: ["CREATE_SALES"], branchId: "other" }, "branch"), { code: "permission-denied" });
  assert.doesNotThrow(() => assertCheckoutAccess(auth, business, { ...member, role: "ADMIN", permissions: ["CREATE_SALES"] }, "branch"));
  assert.doesNotThrow(() => assertCheckoutAccess(auth, business, { ...member, role: "BUSINESS_OWNER", permissions: [] }, "other"));
});

test("legacy platform-admin role grants no implicit tenant checkout privilege", () => {
  const platformAdminMember = { ...member, role: "PLATFORM_SUPER_ADMIN", permissions: [] };
  assert.throws(() => assertCheckoutAccess(auth, business, platformAdminMember, "branch"), { code: "permission-denied" });
});

test("uses catalog price, tax and business rounding without exposing cost", () => {
  const result = preview();
  assert.deepEqual(result.items, [{ productId: "p1", quantity: "2", unitPriceMinor: 1000 }]);
  assert.equal(result.totals.subtotalMinor, 2000);
  assert.equal(result.totals.taxMinor, 360);
  assert.equal(result.totals.totalMinor, 2360);
  assert.equal("costOfGoodsMinor" in result.totals, false);
  assert.equal("unitCostMinor" in result.items[0], false);
  assert.equal(preview({ business: { ...business, taxInclusivePricing: true } }).totals.totalMinor, 2000);
});

test("fails closed for unavailable products, stock, branch, prescription and bad pricing", () => {
  assert.throws(() => preview({ branch: null }), { code: "failed-precondition" });
  for (const changed of [
    { ...product, branchId: "other" }, { ...product, businessId: "other" },
    { ...product, isActive: false }, { ...product, isQuarantined: true },
    { ...product, requiresPrescription: true }, { ...product, stockQty: 1 },
    { ...product, itemType: 3 }, { ...product, sellingPriceMinor: -1 },
  ]) assert.throws(() => preview({ products: new Map([["p1", changed]]) }), { code: "failed-precondition" });
  assert.doesNotThrow(() => preview({ business: { ...business, allowNegativeStock: true }, products: new Map([["p1", { ...product, stockQty: 0 }]]) }));
  assert.doesNotThrow(() => preview({ products: new Map([["p1", { ...product, itemType: "SERVICE", stockQty: 0 }]]) }));
});

test("reads the business, member, branch and products within one read-only transaction", async () => {
  const records = {
    "businesses/biz": business,
    "businesses/biz/members/cashier": member,
    "businesses/biz/branches/branch": { businessId: "biz" },
    "businesses/biz/products/p1": product,
  };
  const reads = [];
  const ref = (path) => ({ path, collection: (name) => ({ doc: (id) => ref(`${path}/${name}/${id}`) }) });
  const db = {
    collection: (name) => ({ doc: (id) => ref(`${name}/${id}`) }),
    runTransaction: (callback) => callback({ get: async (doc) => {
      reads.push(doc.path);
      return { exists: Object.hasOwn(records, doc.path), data: () => records[doc.path] };
    } }),
  };
  const result = await previewCheckout(db, auth, request);
  assert.equal(result.totals.totalMinor, 2360);
  assert.deepEqual(reads.sort(), Object.keys(records).sort());
  await assert.rejects(() => previewCheckout(db, { ...auth, token: {} }, request), { code: "unauthenticated" });
});

test("emulator preview follows live prices and membership without writing a sale", { skip: !process.env.FIRESTORE_EMULATOR_HOST }, async () => {
  const { initializeApp, deleteApp } = require("firebase-admin/app");
  const { getFirestore } = require("firebase-admin/firestore");
  const app = initializeApp({ projectId: process.env.GCLOUD_PROJECT || "demo-no-project" }, "checkout-preview-emulator");
  const db = getFirestore(app);
  const businessRef = db.collection("businesses").doc("preview_emulator_biz");
  const memberRef = businessRef.collection("members").doc("cashier");
  const branchRef = businessRef.collection("branches").doc("branch");
  const productRef = businessRef.collection("products").doc("p1");
  const input = { ...request, businessId: businessRef.id };
  try {
    await businessRef.set(business);
    await memberRef.set(member);
    await branchRef.set({ businessId: businessRef.id });
    await productRef.set({ ...product, businessId: businessRef.id });
    assert.equal((await previewCheckout(db, auth, input)).totals.totalMinor, 2360);
    await productRef.update({ sellingPriceMinor: 2000 });
    assert.equal((await previewCheckout(db, auth, input)).totals.totalMinor, 4720);
    assert.equal((await productRef.get()).get("stockQty"), 3);
    assert.equal((await businessRef.collection("sales").get()).size, 0);
    await memberRef.update({ isActive: false });
    await assert.rejects(() => previewCheckout(db, auth, input), { code: "permission-denied" });
  } finally {
    await Promise.all([memberRef.delete(), branchRef.delete(), productRef.delete()]);
    await businessRef.delete();
    await deleteApp(app);
  }
});
