const { initializeApp } = require("firebase-admin/app");
const { getStorage } = require("firebase-admin/storage");
const { FieldValue, Timestamp, getFirestore } = require("firebase-admin/firestore");
const { HttpsError, onCall } = require("firebase-functions/v2/https");
const {
  attemptOutcome, hashManagerPin, isLockedOut, isValidBusinessId, isValidManagerPin, matchesManagerPin
} = require("./manager-pin");

const { buildPortalOverviewPayload } = require("./portal-core");

initializeApp();
const DEFAULT_DATABASE_ID = "ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605";
const DATABASE_ID = (process.env.FIRESTORE_DATABASE_ID || "").trim() || DEFAULT_DATABASE_ID;
const db = getFirestore(undefined, DATABASE_ID);

const MANAGER_ROLES = ["ORGANIZATION_OWNER", "BUSINESS_OWNER"];

function managerPinRef(businessId) {
  return db.collection("businesses").doc(businessId).collection("security").doc("manager_pin");
}

async function requireBusinessMember(uid, businessId, { settingsAccess = false } = {}) {
  const businessRef = db.collection("businesses").doc(businessId);
  const [business, member] = await Promise.all([
    businessRef.get(),
    businessRef.collection("members").doc(uid).get()
  ]);
  if (!business.exists) throw new HttpsError("not-found", "Business not found.");
  if (business.data().ownerId === uid) return;

  const memberData = member.exists ? member.data() : null;
  if (memberData?.isActive !== true) {
    throw new HttpsError("permission-denied", "You are not an active member of this business.");
  }
  if (!settingsAccess) return;

  const hasSettingsAccess = MANAGER_ROLES.includes(memberData.role) ||
    (Array.isArray(memberData.permissions) && memberData.permissions.includes("MANAGE_SETTINGS"));
  if (!hasSettingsAccess) {
    throw new HttpsError("permission-denied", "Changing the manager PIN requires settings access.");
  }
}

exports.setManagerOverridePin = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to change the manager PIN.");
  const { businessId, pin } = request.data ?? {};
  if (!isValidBusinessId(businessId)) throw new HttpsError("invalid-argument", "A valid businessId is required.");
  if (!isValidManagerPin(pin)) throw new HttpsError("invalid-argument", "Manager PIN must be 4 to 8 digits.");

  await requireBusinessMember(uid, businessId, { settingsAccess: true });
  const record = await hashManagerPin(pin);
  const batch = db.batch();
  batch.set(managerPinRef(businessId), { ...record, updatedBy: uid, updatedAt: FieldValue.serverTimestamp() });
  batch.update(db.collection("businesses").doc(businessId), { managerOverridePin: FieldValue.delete() });
  await batch.commit();
  return { configured: true };
});

exports.verifyManagerOverridePin = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to authorize this action.");
  const { businessId, pin } = request.data ?? {};
  if (!isValidBusinessId(businessId)) throw new HttpsError("invalid-argument", "A valid businessId is required.");
  if (!isValidManagerPin(pin)) return { approved: false };

  await requireBusinessMember(uid, businessId);
  const ref = managerPinRef(businessId);
  return db.runTransaction(async (transaction) => {
    const snapshot = await transaction.get(ref);
    if (!snapshot.exists) {
      throw new HttpsError("failed-precondition", "Manager PIN is not set. Ask the business owner to set it in Settings.");
    }
    const record = snapshot.data();
    const nowMs = Date.now();
    if (isLockedOut(record, nowMs)) {
      throw new HttpsError("resource-exhausted", "Too many incorrect attempts. Try again in 15 minutes.");
    }
    const matched = await matchesManagerPin(pin, record);
    transaction.set(ref, attemptOutcome(record, matched, nowMs), { merge: true });
    return { approved: matched };
  });
});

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

exports.getMyAccountPortalOverview = onCall({ region: "us-central1" }, async (request) => {
  const uid = assertDiscoveryAuth(request.auth);
  const businessIds = await listActiveBusinessIds(db, uid);
  const releaseSnap = await db.collection("platform_releases").doc("android").get();
  const androidRelease = releaseSnap.exists ? releaseSnap.data() : null;

  if (businessIds.length === 0) {
    return buildPortalOverviewPayload(uid, [], {}, androidRelease);
  }

  const businessSnaps = await db.getAll(
    ...businessIds.slice(0, 50).map((id) => db.collection("businesses").doc(id))
  );
  const businesses = [];
  const devicesByBiz = {};

  await Promise.all(
    businessSnaps
      .filter((snap) => snap.exists)
      .map(async (snap) => {
        const data = snap.data() || {};
        businesses.push({ id: snap.id, ...data });
        const devSnap = await db
          .collection("businesses")
          .doc(snap.id)
          .collection("devices")
          .limit(50)
          .get();
        devicesByBiz[snap.id] = devSnap.docs.map((doc) => ({ id: doc.id, ...doc.data() }));
      })
  );

  return buildPortalOverviewPayload(uid, businesses, devicesByBiz, androidRelease);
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

function isElevatedTenantRole(role) {
  return ["ORGANIZATION_OWNER", "BUSINESS_OWNER"].includes(role);
}

function assertPromoAuth(auth) {
  if (!auth?.uid || auth.token?.email_verified !== true) {
    throw new HttpsError("unauthenticated", "Sign in with a verified email before managing promo reservations.");
  }
  return auth.uid;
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
  const uid = assertPromoAuth(request.auth);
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
      const elevatedRole = isElevatedTenantRole(member?.role);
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
  const uid = assertPromoAuth(request.auth);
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
const { createTrustVerificationHandlers } = require("./trust-verification");

exports.completeCashSale = onCall({ region: "us-central1" }, async (request) => {
  return completeCashSale(db, request.auth, request.data);
});

const {
  hasTrustPermission,
  validateReviewTransition,
  resolveProviderCheckOutcome,
  evaluateDataSubjectRequest
} = require("./universal-trust-core");

async function loadTenantAndMember(uid, businessId) {
  if (!isValidBusinessId(businessId)) {
    throw new HttpsError("invalid-argument", "A valid businessId is required.");
  }
  const businessRef = db.collection("businesses").doc(businessId);
  const [businessSnap, memberSnap] = await Promise.all([
    businessRef.get(),
    businessRef.collection("members").doc(uid).get()
  ]);
  if (!businessSnap.exists) {
    throw new HttpsError("not-found", "Business not found.");
  }
  const business = businessSnap.data() || {};
  if (business.isSuspended === true) {
    throw new HttpsError("failed-precondition", "Business tenant is suspended.");
  }
  const member = memberSnap.exists ? memberSnap.data() : null;
  const isOwner = business.ownerId === uid;
  const isMember = Array.isArray(business.memberUids) && business.memberUids.includes(uid);
  if (!isOwner && (!isMember || member?.isActive !== true)) {
    throw new HttpsError("permission-denied", "Active business membership is required.");
  }
  return { businessRef, business, member };
}

exports.reviewTrustCase = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");

  const data = request.data ?? {};
  const businessId = typeof data.businessId === "string" ? data.businessId.trim() : "";
  const caseId = typeof data.caseId === "string" ? data.caseId.trim() : "";
  const caseType = data.caseType === "KYB" ? "KYB" : "KYC";
  const targetStatus = typeof data.targetStatus === "string" ? data.targetStatus.trim().toUpperCase() : "";
  const reason = typeof data.reason === "string" ? data.reason.trim().slice(0, 500) : "";
  const requireMakerChecker = data.requireMakerChecker !== false;

  if (!isValidBusinessId(businessId) || !/^[A-Za-z0-9_-]{1,128}$/.test(caseId)) {
    throw new HttpsError("invalid-argument", "Valid businessId and caseId are required.");
  }

  const { businessRef, business, member } = await loadTenantAndMember(uid, businessId);
  const neededPerm = (targetStatus === "VERIFIED" || targetStatus === "REJECTED")
    ? "TRUST_APPROVE_CASES"
    : "TRUST_REVIEW_CASES";
  if (!hasTrustPermission(business, member, uid, neededPerm)) {
    throw new HttpsError("permission-denied", `Permission ${neededPerm} is required.`);
  }

  const collectionName = caseType === "KYB" ? "trust_kyb_cases" : "trust_kyc_cases";
  const caseRef = businessRef.collection(collectionName).doc(caseId);

  return db.runTransaction(async (tx) => {
    const snap = await tx.get(caseRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", `${caseType} case ${caseId} not found on server.`);
    }
    const existing = snap.data() || {};
    const decision = validateReviewTransition({
      currentStatus: String(existing.status || "PENDING_VERIFICATION"),
      targetStatus,
      actorUid: uid,
      submittedByUid: String(existing.submittedByUid || ""),
      reason,
      verificationMethod: String(existing.verificationMethod || "MANUAL_REVIEW"),
      isOfflineDraft: false,
      requireMakerChecker
    });

    if (!decision.allowed) {
      throw new HttpsError("failed-precondition", decision.reason, { code: decision.code });
    }

    const now = FieldValue.serverTimestamp();
    tx.set(caseRef, {
      status: targetStatus,
      decidedByUid: uid,
      decisionReason: reason,
      serverAuthoritative: true,
      updatedAt: now
    }, { merge: true });

    const profileId = caseType === "KYB" ? existing.businessProfileId : existing.individualProfileId;
    if (typeof profileId === "string" && profileId) {
      const profileCol = caseType === "KYB" ? "trust_business_profiles" : "trust_individual_profiles";
      const profileStatusKey = caseType === "KYB" ? "kybStatus" : "kycStatus";
      tx.set(businessRef.collection(profileCol).doc(profileId), {
        [profileStatusKey]: targetStatus,
        updatedAt: now
      }, { merge: true });
    }

    const memberUids = Array.isArray(business.memberUids) ? business.memberUids : [business.ownerId];
    const auditRef = businessRef.collection("trust_audit_events").doc();
    tx.set(auditRef, {
      businessId,
      ownerId: business.ownerId,
      memberUids,
      targetCaseId: caseId,
      entityType: `${caseType}_CASE`,
      action: `SERVER_STATUS_${targetStatus}`,
      actorUid: uid,
      actorName: String(member?.displayName || ""),
      previousState: String(existing.status || ""),
      newState: targetStatus,
      detail: reason || `Server transition to ${targetStatus}`,
      createdAt: now
    });

    return { ok: true, status: targetStatus, caseId };
  });
});

exports.runTrustProviderCheck = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");

  const data = request.data ?? {};
  const businessId = typeof data.businessId === "string" ? data.businessId.trim() : "";
  const caseId = typeof data.caseId === "string" ? data.caseId.trim() : "";
  const caseType = data.caseType === "KYB" ? "KYB" : "KYC";
  const providerKind = typeof data.providerKind === "string" ? data.providerKind.trim().toUpperCase() : "";

  const { businessRef, business, member } = await loadTenantAndMember(uid, businessId);
  if (!hasTrustPermission(business, member, uid, "TRUST_REVIEW_CASES")) {
    throw new HttpsError("permission-denied", "Permission TRUST_REVIEW_CASES is required.");
  }

  const cfgSnap = await businessRef.collection("trust_provider_integrations").doc(`${businessId}_${providerKind}`).get();
  const cfg = cfgSnap.exists ? cfgSnap.data() : {};

  // Server environment secret check only (never read from Firestore or hardcode)
  const envCredKey = `UNIVERSAL_TRUST_${providerKind}_TOKEN`;
  const hasServerCredential = Boolean((process.env[envCredKey] || "").trim());

  let biometricConsentGranted = false;
  if (caseType === "KYC" && caseId) {
    const caseSnap = await businessRef.collection("trust_kyc_cases").doc(caseId).get();
    const profId = caseSnap.exists ? caseSnap.data()?.individualProfileId : "";
    if (profId) {
      const profSnap = await businessRef.collection("trust_individual_profiles").doc(profId).get();
      biometricConsentGranted = profSnap.exists && profSnap.data()?.consentBiometricGranted === true;
    }
  }

  const result = resolveProviderCheckOutcome({
    providerKind,
    providerMode: String(cfg?.mode || "MANUAL_VERIFICATION"),
    endpointUrl: String(cfg?.endpointUrl || ""),
    hasServerCredential,
    biometricConsentGranted
  });

  if (!result.ok) {
    throw new HttpsError("failed-precondition", result.summary);
  }

  const memberUids = Array.isArray(business.memberUids) ? business.memberUids : [business.ownerId];
  await businessRef.collection("trust_audit_events").add({
    businessId,
    ownerId: business.ownerId,
    memberUids,
    targetCaseId: caseId,
    entityType: `${caseType}_CHECK`,
    action: `SERVER_PROVIDER_CHECK_${providerKind}`,
    actorUid: uid,
    newState: result.outcome,
    detail: result.summary,
    createdAt: FieldValue.serverTimestamp()
  });

  return result;
});

exports.submitTrustDataSubjectRequest = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required.");

  const data = request.data ?? {};
  const businessId = typeof data.businessId === "string" ? data.businessId.trim() : "";
  const caseId = typeof data.caseId === "string" ? data.caseId.trim() : "";
  const requestType = typeof data.requestType === "string" ? data.requestType.trim().toUpperCase() : "ACCESS";

  const { businessRef, business, member } = await loadTenantAndMember(uid, businessId);
  if (!hasTrustPermission(business, member, uid, "TRUST_MANAGE_RISK") &&
      !hasTrustPermission(business, member, uid, "TRUST_APPROVE_CASES")) {
    throw new HttpsError("permission-denied", "TRUST_MANAGE_RISK or TRUST_APPROVE_CASES required.");
  }

  let caseStatus = "";
  if (caseId) {
    const kycSnap = await businessRef.collection("trust_kyc_cases").doc(caseId).get();
    if (kycSnap.exists) {
      caseStatus = String(kycSnap.data()?.status || "");
    }
  }

  const outcome = evaluateDataSubjectRequest({ requestType, caseStatus });
  const memberUids = Array.isArray(business.memberUids) ? business.memberUids : [business.ownerId];
  await businessRef.collection("trust_compliance_events").add({
    businessId,
    ownerId: business.ownerId,
    memberUids,
    caseId,
    eventType: `DSR_${requestType}`,
    status: outcome.status,
    legalBasis: outcome.legalBasis,
    detail: outcome.summary,
    actorUid: uid,
    createdAt: FieldValue.serverTimestamp()
  });

  return outcome;
});

exports.__test = {
  businessToday,
  findPromo,
  normalizeCode,
  assertPromoWindow,
  assertDiscountMatchesPromo,
  getPromoMaxUses,
  assertDiscoveryAuth,
  assertPromoAuth,
  isElevatedTenantRole,
  listActiveBusinessIds,
};

// Universal Command platform-control-plane API (separate from merchant business permissions).
Object.assign(exports, require("./platform-admin"));

// Meta WhatsApp Business Cloud API (server-side secret boundary; never exposes ACCESS_TOKEN to client).
Object.assign(exports, require("./whatsapp"));
