const { initializeApp } = require("firebase-admin/app");
const { FieldValue, Timestamp, getFirestore } = require("firebase-admin/firestore");
const { HttpsError, onCall } = require("firebase-functions/v2/https");

initializeApp();
const db = getFirestore(undefined, "ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605");

async function listActiveBusinessIds(firestore, uid) {
  const members = await firestore.collectionGroup("members")
    .where("userId", "==", uid).where("isActive", "==", true).get();
  const references = members.docs.flatMap((member) => {
    const business = member.ref.parent.parent;
    return member.id === uid && business?.parent.path === "businesses" ? [business] : [];
  });
  const allowed = [];
  for (let offset = 0; offset < references.length; offset += 100) {
    const businesses = await firestore.getAll(...references.slice(offset, offset + 100));
    for (const business of businesses) {
      const data = business.data();
      if (business.exists && (data.ownerId === uid ||
          (Array.isArray(data.memberUids) && data.memberUids.includes(uid)))) {
        allowed.push(business.id);
      }
    }
  }
  return [...new Set(allowed)];
}

function assertDiscoveryAuth(auth) {
  if (!auth?.uid || auth.token?.email_verified !== true) {
    throw new HttpsError("unauthenticated", "Sign in with a verified email to list businesses.");
  }
  return auth.uid;
}

exports.listMyBusinessIds = onCall({ region: "us-central1" }, async (request) => {
  return { businessIds: await listActiveBusinessIds(db, assertDiscoveryAuth(request.auth)) };
});

function normalizeCode(value) {
  if (typeof value !== "string") return "";
  return value.trim().toUpperCase();
}

function businessToday(timeZone, now = new Date()) {
  try {
    const parts = new Intl.DateTimeFormat("en", {
      timeZone: typeof timeZone === "string" && timeZone ? timeZone : "UTC",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
    }).formatToParts(now);
    const part = (type) => parts.find((entry) => entry.type === type)?.value ?? "";
    return `${part("year")}-${part("month")}-${part("day")}`;
  } catch {
    return now.toISOString().slice(0, 10);
  }
}

function findPromo(business, code) {
  const defaults = [
    { code: "SAVE5", type: "PERCENT", value: 5, validFrom: "", validTo: "", maxUses: 0 },
    { code: "VIP10", type: "PERCENT", value: 10, validFrom: "", validTo: "", maxUses: 0 },
    { code: "FLAT1000", type: "FIXED", value: 1000, validFrom: "", validTo: "", maxUses: 0 },
  ];
  const promos = Array.isArray(business.promoCodes) ? business.promoCodes : defaults;
  return promos.find((promo) => normalizeCode(promo?.code) === code) ?? null;
}

function isIsoDate(value) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const parsed = new Date(`${value}T00:00:00.000Z`);
  return !Number.isNaN(parsed.valueOf()) && parsed.toISOString().slice(0, 10) === value;
}

function assertPromoWindow(promo, business, now = new Date()) {
  const today = businessToday(business.timezone, now);
  const from = typeof promo.validFrom === "string" ? promo.validFrom.trim() : "";
  const to = typeof promo.validTo === "string" ? promo.validTo.trim() : "";
  if ((from && !isIsoDate(from)) || (to && !isIsoDate(to))) {
    throw new HttpsError("failed-precondition", "Promo dates must use YYYY-MM-DD.");
  }
  if (from && from > today) throw new HttpsError("failed-precondition", "Promo code is not active yet.");
  if (to && to < today) throw new HttpsError("failed-precondition", "Promo code has expired.");
}

function getPromoMaxUses(promo) {
  if (!Object.prototype.hasOwnProperty.call(promo, "maxUses")) return 0;
  const value = promo.maxUses;
  if (!Number.isSafeInteger(value) || value < 0) {
    throw new HttpsError("failed-precondition", "Promo usage limit configuration is invalid.");
  }
  return value;
}

function assertDiscountMatchesPromo(promo, requestedMinor, requestedPercent) {
  const value = Number(promo.value);
  if (!Number.isSafeInteger(value) || value < 0) {
    throw new HttpsError("failed-precondition", "Promo discount configuration is invalid.");
  }
  const type = typeof promo.type === "string" ? promo.type.toUpperCase() : "";
  const expectedPercent = type === "PERCENT" ? Math.min(value, 100) : 0;
  const expectedMinor = type === "FIXED" ? value : 0;
  if ((type !== "PERCENT" && type !== "FIXED") || requestedMinor !== expectedMinor || requestedPercent !== expectedPercent) {
    throw new HttpsError("failed-precondition", "Promo discount terms changed. Reapply the promo code.");
  }
}

function assertAuthorized(data, uid) {
  if (!uid) throw new HttpsError("unauthenticated", "Sign in before applying a promo code.");
  if (!data || typeof data !== "object") throw new HttpsError("invalid-argument", "Promo request is invalid.");
  const businessId = typeof data.businessId === "string" ? data.businessId.trim() : "";
  const saleId = typeof data.saleId === "string" ? data.saleId.trim() : "";
  const code = normalizeCode(data.promoCode);
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(businessId) || !/^sale_[A-Za-z0-9_-]{1,128}$/.test(saleId) || !/^[A-Z0-9_-]{2,32}$/.test(code)) {
    throw new HttpsError("invalid-argument", "Business, sale, or promo code is invalid.");
  }
  return { businessId, saleId, code };
}

exports.reservePromoUse = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  const { businessId, saleId, code } = assertAuthorized(request.data, uid);
  const businessRef = db.collection("businesses").doc(businessId);
  const memberRef = businessRef.collection("members").doc(uid);
  const saleRef = businessRef.collection("sales").doc(saleId);
  const redemptionRef = businessRef.collection("promo_redemptions").doc(saleId);
  const usageRef = businessRef.collection("promo_usage").doc(code);

  return db.runTransaction(async (transaction) => {
    const expiredQuery = businessRef.collection("promo_redemptions")
      .where("promoCode", "==", code)
      .where("expiresAt", "<=", Timestamp.now())
      .limit(100);
    const [businessSnap, memberSnap, saleSnap, redemptionSnap, usageSnap, expiredSnap] = await Promise.all([
      transaction.get(businessRef),
      transaction.get(memberRef),
      transaction.get(saleRef),
      transaction.get(redemptionRef),
      transaction.get(usageRef),
      transaction.get(expiredQuery),
    ]);
    const expiredSaleSnaps = await Promise.all(
      expiredSnap.docs.map((doc) => transaction.get(businessRef.collection("sales").doc(doc.id)))
    );
    if (!businessSnap.exists) throw new HttpsError("not-found", "Business not found.");
    const business = businessSnap.data();
    if (business.ownerId !== uid) {
      const member = memberSnap.data();
      const permissions = Array.isArray(member?.permissions) ? member.permissions : [];
      const elevatedRole = ["PLATFORM_SUPER_ADMIN", "ORGANIZATION_OWNER", "BUSINESS_OWNER", "SUPER_ADMIN"]
        .includes(member?.role);
      if (!(Array.isArray(business.memberUids) && business.memberUids.includes(uid)) ||
          !memberSnap.exists || member.isActive !== true ||
          (!elevatedRole && (!permissions.includes("CREATE_SALES") || !permissions.includes("APPLY_DISCOUNTS")))) {
        throw new HttpsError("permission-denied", "Active sale and discount permissions are required.");
      }
    }
    if (saleSnap.exists) {
      if (saleSnap.get("cashierUid") === uid && normalizeCode(saleSnap.get("promoCode")) === code) {
        return { reserved: true, replay: true };
      }
      throw new HttpsError("already-exists", "Sale identifier is already in use.");
    }
    const promo = findPromo(business, code);
    if (!promo) throw new HttpsError("failed-precondition", "Promo code is not configured for this business.");
    assertPromoWindow(promo, business);
    const requestedMinor = request.data.discountMinor;
    const requestedPercent = request.data.discountPercent;
    if (!Number.isSafeInteger(requestedMinor) || !Number.isInteger(requestedPercent)) {
      throw new HttpsError("invalid-argument", "Promo discount values are invalid.");
    }
    assertDiscountMatchesPromo(promo, requestedMinor, requestedPercent);
    const maxUses = getPromoMaxUses(promo);

    const expiredReservations = expiredSnap.docs.filter((_, index) => !expiredSaleSnaps[index].exists);
    const currentReservationExpired = expiredReservations.some((doc) => doc.id === saleId);
    if (redemptionSnap.exists && !currentReservationExpired) {
      const redemption = redemptionSnap.data();
      if (redemption.uid === uid && redemption.promoCode === code) {
        return { reserved: true, replay: true, maxUses };
      }
      throw new HttpsError("already-exists", "This checkout already has a different promo reservation.");
    }

    for (const expired of expiredSnap.docs) transaction.delete(expired.ref);
    const usedCount = usageSnap.exists ? usageSnap.get("usedCount") : 0;
    const reclaimedUses = expiredReservations.filter((doc) => Number(doc.get("maxUses")) > 0).length;
    if (!Number.isSafeInteger(usedCount)) {
      throw new HttpsError("internal", "Promo usage counter is invalid.");
    }
    const availableCount = Math.max(0, usedCount - reclaimedUses);
    if (maxUses > 0 && availableCount >= maxUses) {
      throw new HttpsError("resource-exhausted", "This promo code has reached its usage limit.");
    }
    if (maxUses > 0 || reclaimedUses > 0) {
      transaction.set(usageRef, {
        businessId,
        promoCode: code,
        usedCount: availableCount + (maxUses > 0 ? 1 : 0),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
    const now = Date.now();
    transaction.set(redemptionRef, {
      businessId,
      saleId,
      uid,
      promoCode: code,
      maxUses,
      createdAt: FieldValue.serverTimestamp(),
      expiresAt: Timestamp.fromMillis(now + 5 * 60 * 1000),
    });
    return { reserved: true, replay: false, maxUses };
  });
});

exports.releasePromoUse = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  const { businessId, saleId, code } = assertAuthorized(request.data, uid);
  const businessRef = db.collection("businesses").doc(businessId);
  const saleRef = businessRef.collection("sales").doc(saleId);
  const redemptionRef = businessRef.collection("promo_redemptions").doc(saleId);
  const usageRef = businessRef.collection("promo_usage").doc(code);

  return db.runTransaction(async (transaction) => {
    const [saleSnap, redemptionSnap, usageSnap] = await Promise.all([
      transaction.get(saleRef),
      transaction.get(redemptionRef),
      transaction.get(usageRef),
    ]);
    if (saleSnap.exists || !redemptionSnap.exists) return { released: false };
    const redemption = redemptionSnap.data();
    if (redemption.uid !== uid || redemption.promoCode !== code) {
      throw new HttpsError("permission-denied", "Promo reservation does not belong to this user.");
    }
    if (redemption.maxUses > 0 && usageSnap.exists) {
      const usedCount = usageSnap.get("usedCount");
      transaction.update(usageRef, {
        usedCount: Math.max(0, usedCount - 1),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
    transaction.delete(redemptionRef);
    return { released: true };
  });
});

const { previewCheckout } = require("./checkout-preview");

exports.previewCheckout = onCall({ region: "us-central1" }, async (request) => {
  return previewCheckout(db, request.auth, request.data);
});

const { completeCashSale } = require("./complete-cash-sale");

exports.completeCashSale = onCall({ region: "us-central1" }, async (request) => {
  return completeCashSale(db, request.auth, request.data);
});

exports.__test = { businessToday, findPromo, normalizeCode, assertPromoWindow, assertDiscountMatchesPromo, getPromoMaxUses, assertDiscoveryAuth, listActiveBusinessIds };


// -----------------------------------------------------------------------------
// Platform licensing & subscription service.
// Paid entitlements are created only by a verified platform administrator after
// independently confirming settlement with the payment provider.
// -----------------------------------------------------------------------------
const {
  PLAN_FEATURES,
  PLAN_LIMITS,
  parseIssueRequest,
  generateLicenseKey,
  hashLicenseKey,
  parseActivationRequest,
  addDays,
} = require("./license-service");
const { createHash } = require("node:crypto");

const PLATFORM_ADMIN_EMAILS = new Set([
  "yurianarshad@gmail.com",
  "altavoxtechnologies@gmail.com",
]);

function requireVerifiedAccount(auth) {
  if (!auth?.uid || auth.token?.email_verified !== true) {
    throw new HttpsError("unauthenticated", "Sign in with a verified email to manage a subscription.");
  }
  return auth.uid;
}

function requirePlatformAdmin(auth) {
  const uid = requireVerifiedAccount(auth);
  const email = typeof auth.token.email === "string" ? auth.token.email.trim().toLowerCase() : "";
  if (!PLATFORM_ADMIN_EMAILS.has(email)) {
    throw new HttpsError("permission-denied", "Platform administrator access is required.");
  }
  return { uid, email };
}

function mapLicenseInputError(error) {
  if (error instanceof TypeError) throw new HttpsError("invalid-argument", error.message);
  throw error;
}

exports.listSubscriptionPlans = onCall({ region: "us-central1" }, async (request) => {
  requireVerifiedAccount(request.auth);
  return {
    plans: Object.entries(PLAN_FEATURES).map(([id, features]) => ({
      id,
      features: [...features],
      billingCycles: ["MONTHLY", "ANNUAL"],
      deviceLimit: PLAN_LIMITS[id].devices,
      limits: PLAN_LIMITS[id],
    })),
  };
});

exports.issuePlatformLicense = onCall({ region: "us-central1" }, async (request) => {
  const admin = requirePlatformAdmin(request.auth);
  let input;
  try {
    input = parseIssueRequest(request.data);
  } catch (error) {
    mapLicenseInputError(error);
  }
  const licenseKey = generateLicenseKey();
  const keyHash = hashLicenseKey(licenseKey);
  const paymentHash = createHash("sha256").update(input.paymentReference).digest("hex");
  const keyRef = db.collection("platform_license_keys").doc(keyHash);
  const paymentRef = db.collection("platform_payment_references").doc(paymentHash);

  await db.runTransaction(async (transaction) => {
    const [keySnap, paymentSnap] = await Promise.all([
      transaction.get(keyRef),
      transaction.get(paymentRef),
    ]);
    if (keySnap.exists || paymentSnap.exists) {
      throw new HttpsError("already-exists", "This payment reference has already been used.");
    }
    transaction.create(keyRef, {
      assignedUid: input.targetUid,
      planId: input.planId,
      durationDays: input.durationDays,
      maxDevices: input.maxDevices,
      status: "ISSUED",
      paymentReference: input.paymentReference,
      createdAt: FieldValue.serverTimestamp(),
      createdByUid: admin.uid,
      createdByEmail: admin.email,
    });
    transaction.create(paymentRef, {
      licenseKeyHash: keyHash,
      targetUid: input.targetUid,
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  await db.collection("platform_admin").doc("control_center").collection("audit_events").add({
    action: "ISSUE_PLATFORM_LICENSE",
    actorUid: admin.uid,
    actorEmail: admin.email,
    targetUid: input.targetUid,
    planId: input.planId,
    paymentReference: input.paymentReference,
    createdAt: FieldValue.serverTimestamp(),
  });
  // The raw key is returned once. Only its SHA-256 hash is persisted.
  return { licenseKey, planId: input.planId, durationDays: input.durationDays, maxDevices: input.maxDevices };
});

exports.activatePlatformLicense = onCall({ region: "us-central1" }, async (request) => {
  const uid = requireVerifiedAccount(request.auth);
  let input;
  try {
    input = parseActivationRequest(request.data);
  } catch (error) {
    mapLicenseInputError(error);
  }
  const keyRef = db.collection("platform_license_keys").doc(input.keyHash);
  const subscriptionRef = db.collection("platform_subscriptions").doc(uid);
  const deviceRef = subscriptionRef.collection("devices").doc(input.deviceId);
  const activeDevicesQuery = subscriptionRef.collection("devices").where("active", "==", true);

  return db.runTransaction(async (transaction) => {
    const [keySnap, subscriptionSnap, deviceSnap, activeDevicesSnap] = await Promise.all([
      transaction.get(keyRef),
      transaction.get(subscriptionRef),
      transaction.get(deviceRef),
      transaction.get(activeDevicesQuery),
    ]);
    if (!keySnap.exists) throw new HttpsError("not-found", "License key was not found.");
    const key = keySnap.data();
    if (key.assignedUid !== uid) throw new HttpsError("permission-denied", "This license belongs to another account.");
    if (!["ISSUED", "REDEEMED"].includes(key.status)) {
      throw new HttpsError("failed-precondition", "This license is not available for activation.");
    }
    if (key.status === "REDEEMED" && key.redeemedByUid !== uid) {
      throw new HttpsError("permission-denied", "This license has already been redeemed.");
    }
    const existingDeviceActive = deviceSnap.exists && deviceSnap.get("active") === true;
    const activeCount = activeDevicesSnap.docs.filter((doc) => doc.id !== input.deviceId).length;
    if (!existingDeviceActive && activeCount >= key.maxDevices) {
      throw new HttpsError("resource-exhausted", "The device limit for this license has been reached.");
    }

    const now = new Date();
    if (key.status === "ISSUED") {
      const priorExpiry = subscriptionSnap.exists ? subscriptionSnap.get("expiresAt")?.toDate() : null;
      const start = priorExpiry && priorExpiry > now ? priorExpiry : now;
      const expiresAt = addDays(start, key.durationDays);
      transaction.set(subscriptionRef, {
        planId: key.planId,
        status: "ACTIVE",
        features: PLAN_FEATURES[key.planId],
        startsAt: subscriptionSnap.exists ? (subscriptionSnap.get("startsAt") || Timestamp.fromDate(now)) : Timestamp.fromDate(now),
        expiresAt: Timestamp.fromDate(expiresAt),
        maxDevices: key.maxDevices,
        updatedAt: FieldValue.serverTimestamp(),
        sourceLicenseHash: input.keyHash,
      }, { merge: true });
      transaction.update(keyRef, {
        status: "REDEEMED",
        redeemedByUid: uid,
        redeemedAt: FieldValue.serverTimestamp(),
      });
    } else if (!subscriptionSnap.exists || subscriptionSnap.get("status") !== "ACTIVE") {
      throw new HttpsError("failed-precondition", "The subscription linked to this license is not active.");
    }

    transaction.set(deviceRef, {
      deviceName: input.deviceName || "Universal POS device",
      active: true,
      activatedAt: FieldValue.serverTimestamp(),
      lastValidatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    return {
      activated: true,
      planId: key.planId,
      expiresAt: key.status === "ISSUED"
        ? addDays(subscriptionSnap.exists && subscriptionSnap.get("expiresAt")?.toDate() > now
          ? subscriptionSnap.get("expiresAt").toDate() : now, key.durationDays).toISOString()
        : subscriptionSnap.get("expiresAt")?.toDate()?.toISOString() || null,
      maxDevices: key.maxDevices,
    };
  });
});

exports.getMyPlatformSubscription = onCall({ region: "us-central1" }, async (request) => {
  const uid = requireVerifiedAccount(request.auth);
  const subscriptionRef = db.collection("platform_subscriptions").doc(uid);
  const [subscriptionSnap, devicesSnap] = await Promise.all([
    subscriptionRef.get(),
    subscriptionRef.collection("devices").where("active", "==", true).get(),
  ]);
  if (!subscriptionSnap.exists) {
    return { planId: "FREE", status: "FREE", features: PLAN_FEATURES.FREE, activeDeviceCount: 0, maxDevices: 1 };
  }
  const subscription = subscriptionSnap.data();
  const expiresAt = subscription.expiresAt?.toDate?.() || null;
  const active = subscription.status === "ACTIVE" && expiresAt && expiresAt.getTime() > Date.now();
  return {
    planId: active ? subscription.planId : "FREE",
    status: active ? "ACTIVE" : "EXPIRED",
    features: active ? subscription.features : PLAN_FEATURES.FREE,
    expiresAt: expiresAt ? expiresAt.toISOString() : null,
    activeDeviceCount: devicesSnap.size,
    maxDevices: active ? subscription.maxDevices : 1,
  };
});

exports.deactivatePlatformLicenseDevice = onCall({ region: "us-central1" }, async (request) => {
  const uid = requireVerifiedAccount(request.auth);
  const deviceId = typeof request.data?.deviceId === "string" ? request.data.deviceId.trim() : "";
  if (!/^[A-Za-z0-9_-]{16,128}$/.test(deviceId)) {
    throw new HttpsError("invalid-argument", "Device identifier is invalid.");
  }
  const deviceRef = db.collection("platform_subscriptions").doc(uid).collection("devices").doc(deviceId);
  return db.runTransaction(async (transaction) => {
    const snapshot = await transaction.get(deviceRef);
    if (!snapshot.exists || snapshot.get("active") !== true) return { deactivated: false };
    transaction.update(deviceRef, { active: false, deactivatedAt: FieldValue.serverTimestamp() });
    return { deactivated: true };
  });
});

exports.__test = {
  ...exports.__test,
  requireVerifiedAccount,
  requirePlatformAdmin,
};
