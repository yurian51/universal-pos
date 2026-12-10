"use strict";

const { createHash } = require("node:crypto");
const { FieldValue } = require("firebase-admin/firestore");
const { HttpsError } = require("firebase-functions/v2/https");
const { parsePreviewRequest, assertCheckoutAccess, prepareTrustedCheckout } = require("./checkout-preview");

const ID = /^[A-Za-z0-9_-]{1,128}$/;
const hash = (value) => createHash("sha256").update(value).digest("hex");

function parseSaleRequest(data) {
  const allowed = ["businessId", "branchId", "items", "idempotencyKey", "cashSessionId", "expectedTotalMinor", "cashTenderedMinor"];
  if (!data || typeof data !== "object" || Array.isArray(data) ||
      Object.keys(data).some((key) => !allowed.includes(key)) ||
      typeof data.idempotencyKey !== "string" || !ID.test(data.idempotencyKey) ||
      typeof data.cashSessionId !== "string" || !ID.test(data.cashSessionId) ||
      !Number.isSafeInteger(data.expectedTotalMinor) || data.expectedTotalMinor < 1 ||
      !Number.isSafeInteger(data.cashTenderedMinor) || data.cashTenderedMinor < 1) {
    throw new HttpsError("invalid-argument", "Cash sale request is invalid.");
  }
  const base = parsePreviewRequest({ businessId: data.businessId, branchId: data.branchId, items: data.items });
  return { ...base, idempotencyKey: data.idempotencyKey, cashSessionId: data.cashSessionId,
    expectedTotalMinor: data.expectedTotalMinor, cashTenderedMinor: data.cashTenderedMinor };
}

function safeInteger(value) {
  return Number.isSafeInteger(value) && value >= 0;
}

function checkedSum(...values) {
  const sum = values.reduce((total, value) => total + BigInt(value), 0n);
  if (sum < 0n || sum > BigInt(Number.MAX_SAFE_INTEGER)) {
    throw new HttpsError("failed-precondition", "Cash session or journal amount is invalid.");
  }
  return Number(sum);
}

async function completeCashSale(firestore, auth, data) {
  if (!auth?.uid || auth.token?.email_verified !== true) {
    throw new HttpsError("unauthenticated", "Sign in with a verified email to complete a sale.");
  }
  const request = parseSaleRequest(data);
  const fingerprint = hash(JSON.stringify({ uid: auth.uid, ...request }));
  const saleId = `sale_${hash(request.idempotencyKey)}`;
  const businessRef = firestore.collection("businesses").doc(request.businessId);
  const saleRef = businessRef.collection("sales").doc(saleId);
  return firestore.runTransaction(async (tx) => {
    const [businessSnap, memberSnap, saleSnap] = await Promise.all([
      tx.get(businessRef), tx.get(businessRef.collection("members").doc(auth.uid)), tx.get(saleRef),
    ]);
    const business = businessSnap.exists ? businessSnap.data() : null;
    const member = memberSnap.exists ? memberSnap.data() : null;
    assertCheckoutAccess(auth, business, member, request.branchId);
    if (saleSnap.exists) {
      const sale = saleSnap.data();
      if (sale.requestFingerprint !== fingerprint || sale.cashierUid !== auth.uid) {
        throw new HttpsError("already-exists", "This idempotency key belongs to a different checkout.");
      }
      if (!["COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED"].includes(sale.status)) {
        throw new HttpsError("failed-precondition", "The existing sale must be reconciled before retrying.");
      }
      return { saleId, receiptNumber: sale.receiptNumber, isReplay: true };
    }
    const branchRef = businessRef.collection("branches").doc(request.branchId);
    const sessionRef = businessRef.collection("cash_sessions").doc(request.cashSessionId);
    const productRefs = request.items.map((item) => businessRef.collection("products").doc(item.productId));
    const [branchSnap, sessionSnap, ...productSnaps] = await Promise.all([
      tx.get(branchRef), tx.get(sessionRef), ...productRefs.map((ref) => tx.get(ref)),
    ]);
    const session = sessionSnap.exists ? sessionSnap.data() : null;
    if (!session || session.businessId !== request.businessId || session.branchId !== request.branchId ||
        session.cashierUid !== auth.uid || session.status !== "OPEN") {
      throw new HttpsError("failed-precondition", "An open cash session for this cashier and branch is required.");
    }
    const products = new Map(request.items.map((item, index) => [item.productId,
      productSnaps[index].exists ? productSnaps[index].data() : null]));
    const { lines, totals } = prepareTrustedCheckout({ request, business,
      branch: branchSnap.exists ? branchSnap.data() : null, products });
    if (totals.totalMinor !== request.expectedTotalMinor) {
      throw new HttpsError("failed-precondition", "Checkout total changed. Refresh the preview before completing the sale.");
    }
    if (request.cashTenderedMinor < totals.totalMinor || totals.taxMinor > totals.totalMinor) {
      throw new HttpsError("failed-precondition", "The cash tender or tax configuration is invalid.");
    }
    const sessionFields = ["cashSalesMinor", "openingBalanceMinor", "cashInMinor", "cashOutMinor"];
    if (sessionFields.some((field) => !safeInteger(session[field] ?? 0))) {
      throw new HttpsError("failed-precondition", "Cash session amounts are invalid.");
    }
    const cashSales = checkedSum(session.cashSalesMinor ?? 0, totals.totalMinor);
    const expectedClosing = checkedSum(session.openingBalanceMinor ?? 0, cashSales,
      session.cashInMinor ?? 0, -(session.cashOutMinor ?? 0));
    const journalTotal = checkedSum(totals.totalMinor, totals.costOfGoodsMinor);
    const stamp = FieldValue.serverTimestamp();
    const tenant = { businessId: request.businessId, ownerId: business.ownerId, memberUids: business.memberUids };
    const cashierName = String(member?.displayName || auth.token.name || "Cashier").slice(0, 100);
    const receiptNumber = `S-${hash(request.idempotencyKey).slice(0, 20).toUpperCase()}`;
    const itemMaps = lines.map((line) => {
      const product = products.get(line.productId);
      const qty = Number(line.quantity);
      return { productId: line.productId, isService: String(product.itemType ?? "PRODUCT").toUpperCase() === "SERVICE",
        name: String(product.name ?? "").slice(0, 160), sku: String(product.sku ?? ""), barcode: String(product.barcode ?? ""),
        qty, qtyDecimal: line.quantity, unitPriceMinor: line.unitPriceMinor, originalUnitPriceMinor: line.unitPriceMinor,
        isPriceOverridden: false, unitCostMinor: line.unitCostMinor, lineDiscountMinor: 0, lineDiscountPercent: 0,
        discountAppliedBy: "", taxRateBps: line.taxRateBps, taxCalculationType: line.taxCalculationType,
        fixedTaxMinorPerUnit: line.fixedTaxMinorPerUnit, taxEnabled: true, netLineMinor: line.unitPriceMinor * qty };
    });
    for (let index = 0; index < lines.length; index++) {
      const line = lines[index];
      const product = products.get(line.productId);
      if (String(product.itemType ?? "PRODUCT").toUpperCase() === "SERVICE") continue;
      const previousQty = product.stockQty ?? 0;
      const newQty = previousQty - Number(line.quantity);
      if (!Number.isSafeInteger(newQty)) throw new HttpsError("failed-precondition", "Stock quantity is invalid.");
      tx.update(productRefs[index], { stockQty: newQty, updatedAt: stamp });
      tx.set(businessRef.collection("stock_movements").doc(`${saleId}_${index}`), {
        ...tenant, branchId: request.branchId, productId: line.productId,
        productName: itemMaps[index].name, warehouseId: product.warehouseId ?? "", targetBranchId: "",
        type: "SALE", quantityDelta: -Number(line.quantity), previousQty, newQty,
        reason: `POS Sale ${receiptNumber}`, referenceId: saleId, batchNumber: product.batchNumber ?? "",
        performedByUid: auth.uid, performedByName: cashierName, createdAt: stamp,
      });
    }
    tx.update(sessionRef, { cashSalesMinor: cashSales, expectedClosingMinor: expectedClosing, updatedAt: stamp });
    tx.set(saleRef, { ...tenant, receiptNumber, invoicePrefix: "S", idempotencyKey: request.idempotencyKey,
      requestFingerprint: fingerprint, branchId: request.branchId, cashierUid: auth.uid, cashierName,
      customerId: "", customerName: "Walk-in Customer", customerPhone: "", status: "COMPLETED",
      taxEnabled: true, subtotalMinor: totals.subtotalMinor, discountMinor: 0, taxMinor: totals.taxMinor,
      additionalChargeMinor: 0, additionalChargeLabel: "", roundOffMinor: totals.roundOffMinor,
      totalMinor: totals.totalMinor, paidMinor: totals.totalMinor, balanceMinor: 0,
      cashTenderedMinor: request.cashTenderedMinor, changeDueMinor: request.cashTenderedMinor - totals.totalMinor,
      refundedMinor: 0,
      costOfGoodsMinor: totals.costOfGoodsMinor, paymentSummary: "Cash", syncStatus: "SYNCHRONIZED",
      items: itemMaps, createdAt: stamp, updatedAt: stamp });
    tx.set(businessRef.collection("payments").doc(saleId), { ...tenant, saleId, receiptNumber, method: "CASH",
      amountMinor: totals.totalMinor, cashTenderedMinor: request.cashTenderedMinor,
      changeDueMinor: request.cashTenderedMinor - totals.totalMinor,
      status: "CONFIRMED", providerRef: `CASH-${saleId}`, providerTxId: "",
      gatewayConfigured: true, isOfflineRecorded: false, branchId: request.branchId, cashierUid: auth.uid,
      createdAt: stamp, updatedAt: stamp });
    const journalLines = [
      { accountCode: "1010", accountName: "Cash on Hand & Drawer", debitMinor: totals.totalMinor, creditMinor: 0 },
      { accountCode: "4000", accountName: "Sales Revenue", debitMinor: 0, creditMinor: totals.totalMinor - totals.taxMinor },
      { accountCode: "2100", accountName: "Output VAT Payable", debitMinor: 0, creditMinor: totals.taxMinor },
      { accountCode: "5000", accountName: "Cost of Goods Sold", debitMinor: totals.costOfGoodsMinor, creditMinor: 0 },
      { accountCode: "1300", accountName: "Inventory Asset", debitMinor: 0, creditMinor: totals.costOfGoodsMinor },
    ].filter((line) => line.debitMinor || line.creditMinor);
    tx.set(businessRef.collection("journal_entries").doc(saleId), { ...tenant, branchId: request.branchId,
      cashSessionId: request.cashSessionId,
      entryNumber: `JRN-S-${receiptNumber.slice(-8)}`, sourceType: "SALE", sourceId: saleId,
      description: `POS Sale ${receiptNumber}`, totalDebitMinor: journalTotal, totalCreditMinor: journalTotal,
      lines: journalLines, createdByUid: auth.uid, createdAt: stamp });
    tx.set(businessRef.collection("audit_logs").doc(saleId), { ...tenant, branchId: request.branchId,
      actorUid: auth.uid, actorName: cashierName, actorRole: member?.role ?? "BUSINESS_OWNER",
      action: "COMPLETE_SALE", entityType: "SALE", entityId: saleId,
      details: `Completed ${receiptNumber} total=${totals.totalMinor} (Cash)`, createdAt: stamp });
    return { saleId, receiptNumber, isReplay: false };
  });
}

module.exports = { completeCashSale, parseSaleRequest };
