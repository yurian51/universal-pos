"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { completeCashSale, parseSaleRequest } = require("./complete-cash-sale");

const input = { businessId: "biz", branchId: "branch", items: [{ productId: "p1", quantity: "2" }],
  idempotencyKey: "request_1", cashSessionId: "session", expectedTotalMinor: 2360, cashTenderedMinor: 2500 };
const auth = { uid: "cashier", token: { email_verified: true, name: "Cashier" } };
const initial = {
  "businesses/biz": { ownerId: "owner", memberUids: ["owner", "cashier"], taxInclusivePricing: false },
  "businesses/biz/members/cashier": { userId: "cashier", isActive: true, role: "CASHIER", branchId: "branch", permissions: [] },
  "businesses/biz/branches/branch": { businessId: "biz", isActive: true },
  "businesses/biz/cash_sessions/session": { businessId: "biz", branchId: "branch", cashierUid: "cashier", status: "OPEN",
    cashSalesMinor: 50, openingBalanceMinor: 100, cashInMinor: 0, cashOutMinor: 0 },
  "businesses/biz/products/p1": { businessId: "biz", branchId: "branch", name: "Product", sellingPriceMinor: 1000,
    purchasePriceMinor: 500, stockQty: 3, taxRateBps: 1800 },
};

function fakeDatabase() {
  const records = structuredClone(initial);
  const ref = (path) => ({ path, collection: (name) => ({ doc: (id) => ref(`${path}/${name}/${id}`) }) });
  const db = { collection: (name) => ({ doc: (id) => ref(`${name}/${id}`) }),
    runTransaction: async (callback) => {
      const writes = [];
      let writing = false;
      const result = await callback({
        get: async (doc) => {
          if (writing) throw new Error("Firestore requires reads before writes");
          return { exists: Object.hasOwn(records, doc.path), data: () => records[doc.path] };
        },
        set: (doc, data) => { writing = true; writes.push(() => { records[doc.path] = data; }); },
        update: (doc, data) => { writing = true; writes.push(() => { records[doc.path] = { ...records[doc.path], ...data }; }); },
      });
      writes.forEach((apply) => apply());
      return result;
    } };
  return { db, records };
}

test("rejects untrusted prices, invalid amounts, fractional quantities, and duplicate items", () => {
  assert.deepEqual(parseSaleRequest(input), input);
  for (const invalid of [
    { ...input, totalMinor: 1 }, { ...input, cashTenderedMinor: -1 },
    { ...input, expectedTotalMinor: 1.2 }, { ...input, cashSessionId: "../other" },
    { ...input, items: [{ productId: "p1", quantity: "1.5" }] },
    { ...input, items: [...input.items, ...input.items] },
  ]) assert.throws(() => parseSaleRequest(invalid), { code: "invalid-argument" });
});

test("commits catalog-priced sale, stock movement, drawer, payment, audit and balanced journal once", async () => {
  const { db, records } = fakeDatabase();
  const result = await completeCashSale(db, auth, input);
  const sale = records[`businesses/biz/sales/${result.saleId}`];
  const movement = records[`businesses/biz/stock_movements/${result.saleId}_0`];
  const payment = records[`businesses/biz/payments/${result.saleId}`];
  const journal = records[`businesses/biz/journal_entries/${result.saleId}`];
  assert.equal(result.isReplay, false);
  assert.equal(sale.totalMinor, 2360);
  assert.equal(sale.paidMinor, 2360);
  assert.equal(sale.balanceMinor, 0);
  assert.equal(sale.cashTenderedMinor, 2500);
  assert.equal(sale.changeDueMinor, 140);
  assert.equal(sale.items[0].unitPriceMinor, 1000);
  assert.equal(records["businesses/biz/products/p1"].stockQty, 1);
  assert.deepEqual([movement.previousQty, movement.quantityDelta, movement.newQty], [3, -2, 1]);
  assert.equal(records["businesses/biz/cash_sessions/session"].cashSalesMinor, 2410);
  assert.equal(records["businesses/biz/cash_sessions/session"].expectedClosingMinor, 2510);
  assert.equal(payment.status, "CONFIRMED");
  assert.equal(payment.amountMinor, 2360);
  assert.equal(payment.cashTenderedMinor, 2500);
  assert.equal(payment.changeDueMinor, 140);
  assert.equal(journal.cashSessionId, input.cashSessionId);
  assert.equal(journal.totalDebitMinor, 3360);
  assert.equal(journal.totalDebitMinor, journal.totalCreditMinor);
  assert.equal(journal.lines.reduce((sum, line) => sum + line.debitMinor - line.creditMinor, 0), 0);
  assert.equal(records[`businesses/biz/audit_logs/${result.saleId}`].action, "COMPLETE_SALE");
  records["businesses/biz/products/p1"].sellingPriceMinor = 9000;
  records["businesses/biz/cash_sessions/session"].status = "CLOSED";
  assert.equal((await completeCashSale(db, auth, input)).isReplay, true);
  assert.equal(records["businesses/biz/products/p1"].stockQty, 1);
  await assert.rejects(() => completeCashSale(db, auth, { ...input, cashTenderedMinor: 3000 }), { code: "already-exists" });
});

test("rejects unauthorized, stale, underpaid, out-of-stock, and wrong-session sales without writes", async () => {
  for (const [mutate, request, caller, code] of [
    [(records) => { records["businesses/biz/members/cashier"].isActive = false; }, input, auth, "permission-denied"],
    [(records) => { records["businesses/biz/members/cashier"].role = "PLATFORM_SUPER_ADMIN"; }, input, auth, "permission-denied"],
    [(records) => { records["businesses/biz/products/p1"].sellingPriceMinor = 1500; }, input, auth, "failed-precondition"],
    [() => {}, { ...input, cashTenderedMinor: 2000 }, auth, "failed-precondition"],
    [(records) => { records["businesses/biz/products/p1"].stockQty = 1; }, input, auth, "failed-precondition"],
    [(records) => { records["businesses/biz/cash_sessions/session"].cashierUid = "other"; }, input, auth, "failed-precondition"],
    [() => {}, input, { uid: "cashier", token: {} }, "unauthenticated"],
  ]) {
    const { db, records } = fakeDatabase();
    mutate(records);
    const before = structuredClone(records);
    await assert.rejects(() => completeCashSale(db, caller, request), { code });
    assert.deepEqual(records, before);
  }
});

test("emulator serializes concurrent stock deductions and idempotent retries", { skip: !process.env.FIRESTORE_EMULATOR_HOST }, async () => {
  const { initializeApp, deleteApp } = require("firebase-admin/app");
  const { getFirestore } = require("firebase-admin/firestore");
  const app = initializeApp({ projectId: process.env.GCLOUD_PROJECT || "demo-no-project" }, "sale-emulator");
  const db = getFirestore(app);
  const biz = db.collection("businesses").doc(`sale_test_${Date.now()}`);
  const paths = Object.entries(initial).map(([path, value]) => [path.replace("businesses/biz", biz.path), value]);
  const req = { ...input, businessId: biz.id };
  try {
    for (const [path, value] of paths) await db.doc(path).set({ ...value, ...(value.businessId ? { businessId: biz.id } : {}) });
    const retries = await Promise.all([completeCashSale(db, auth, req), completeCashSale(db, auth, req)]);
    assert.deepEqual(retries.map((result) => result.isReplay).sort(), [false, true]);
    assert.equal((await biz.collection("products").doc("p1").get()).get("stockQty"), 1);
    await assert.rejects(() => completeCashSale(db, auth, { ...req, idempotencyKey: "request_2" }), { code: "failed-precondition" });
    assert.equal((await biz.collection("sales").get()).size, 1);
    assert.equal((await biz.collection("stock_movements").get()).size, 1);
  } finally {
    const collections = await biz.listCollections();
    for (const collection of collections) {
      for (const doc of (await collection.get()).docs) await doc.ref.delete();
    }
    await biz.delete();
    await deleteApp(app);
  }
});
