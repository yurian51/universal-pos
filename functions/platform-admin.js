"use strict";

const { FieldValue, getFirestore } = require("firebase-admin/firestore");
const { HttpsError, onCall } = require("firebase-functions/v2/https");
const { resolvePlatformAdmin, hasPermission, boundedPageSize } = require("./platform-admin-core");

const REGION = "us-central1";
const DATABASE_ID = "ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605";
const db = getFirestore(undefined, DATABASE_ID);

async function requireAdmin(auth, permission) {
  if (!auth?.uid) throw new HttpsError("unauthenticated", "Sign in to Universal Command.");
  const staff = await db.collection("platform_admins").doc(auth.uid).get();
  const context = resolvePlatformAdmin(auth, staff.exists ? staff.data() : null);
  if (!context.ok) {
    if (context.reason === "EMAIL_NOT_VERIFIED") {
      throw new HttpsError("permission-denied", "A verified staff identity is required.");
    }
    throw new HttpsError("permission-denied", "This account is not provisioned for Universal Command.");
  }
  if (permission && !hasPermission(context, permission)) {
    throw new HttpsError("permission-denied", "Your platform role does not allow this operation.");
  }
  return context;
}

async function writeAudit(context, action, targetType, targetId, metadata = {}) {
  await db.collection("platform_audit_events").add({
    actorUid: context.uid,
    actorRole: context.role,
    action,
    targetType,
    targetId: targetId || null,
    metadata,
    source: "universal-command-api",
    createdAt: FieldValue.serverTimestamp()
  });
}

function timestampToIso(value) {
  return value && typeof value.toDate === "function" ? value.toDate().toISOString() : null;
}

function pick(source, keys) {
  const result = {};
  for (const key of keys) {
    const value = source?.[key];
    if (value !== undefined && value !== null) result[key] = value;
  }
  return result;
}

exports.getPlatformAdminProfile = onCall({ region: REGION }, async (request) => {
  const context = await requireAdmin(request.auth);
  await writeAudit(context, "admin.profile.read", "platform_admin", context.uid);
  return {
    uid: context.uid,
    role: context.role,
    displayName: context.displayName,
    permissions: context.permissions
  };
});

exports.getPlatformOverview = onCall({ region: REGION }, async (request) => {
  const context = await requireAdmin(request.auth, "platform.overview.read");
  const [metricsSnap, healthSnap] = await Promise.all([
    db.collection("platform_metrics").doc("current").get(),
    db.collection("platform_health").doc("current").get()
  ]);
  await writeAudit(context, "platform.overview.read", "platform", "current");
  const metrics = metricsSnap.exists ? pick(metricsSnap.data(), [
    "businessesTotal", "businessesActive", "businessesCreatedToday",
    "activeUsersToday", "transactionsToday", "subscriptionsFree",
    "subscriptionsPro", "subscriptionsEnterprise", "monthlyRecurringRevenueMinor",
    "currency", "asOf"
  ]) : null;
  const health = healthSnap.exists ? pick(healthSnap.data(), [
    "status", "api", "database", "firebase", "sync", "backgroundJobs",
    "uptimePercent", "errorRate", "asOf"
  ]) : null;
  return {
    metrics,
    health,
    availability: {
      metrics: metricsSnap.exists ? "AVAILABLE" : "NOT_CONFIGURED",
      health: healthSnap.exists ? "AVAILABLE" : "NOT_CONFIGURED"
    }
  };
});

exports.listPlatformBusinesses = onCall({ region: REGION }, async (request) => {
  const context = await requireAdmin(request.auth, "platform.businesses.read");
  const pageSize = boundedPageSize(request.data?.pageSize);
  const cursor = typeof request.data?.cursor === "string" ? request.data.cursor.trim() : "";
  if (cursor && !/^[A-Za-z0-9_-]{1,128}$/.test(cursor)) {
    throw new HttpsError("invalid-argument", "Invalid pagination cursor.");
  }
  let query = db.collection("businesses").orderBy("createdAt", "desc");
  if (cursor) {
    const cursorSnap = await db.collection("businesses").doc(cursor).get();
    if (!cursorSnap.exists) throw new HttpsError("invalid-argument", "Pagination cursor no longer exists.");
    query = query.startAfter(cursorSnap);
  }
  const snapshot = await query.limit(pageSize).get();
  await writeAudit(context, "platform.businesses.list", "business_collection", null, {
    pageSize,
    resultCount: snapshot.size
  });
  const businesses = snapshot.docs.map((doc) => {
    const data = doc.data();
    return {
      id: doc.id,
      name: typeof data.name === "string" ? data.name.slice(0, 160) : "",
      businessType: typeof data.businessType === "string" ? data.businessType.slice(0, 80) : "",
      country: typeof data.country === "string" ? data.country.slice(0, 80) : "",
      currency: typeof data.currency === "string" ? data.currency.slice(0, 8) : "",
      status: typeof data.status === "string" ? data.status : "UNKNOWN",
      createdAt: timestampToIso(data.createdAt),
      updatedAt: timestampToIso(data.updatedAt)
    };
  });
  return {
    businesses,
    nextCursor: snapshot.size === pageSize ? snapshot.docs[snapshot.docs.length - 1].id : null
  };
});

exports.getPlatformHealth = onCall({ region: REGION }, async (request) => {
  const context = await requireAdmin(request.auth, "platform.health.read");
  const [healthSnap, incidentsSnap] = await Promise.all([
    db.collection("platform_health").doc("current").get(),
    db.collection("platform_incidents").where("status", "in", ["OPEN", "ACKNOWLEDGED"]).limit(20).get()
  ]);
  await writeAudit(context, "platform.health.read", "platform", "current");
  const health = healthSnap.exists ? pick(healthSnap.data(), [
    "status", "api", "database", "firebase", "sync", "backgroundJobs",
    "uptimePercent", "errorRate", "asOf"
  ]) : null;
  return {
    health,
    healthAvailability: healthSnap.exists ? "AVAILABLE" : "NOT_CONFIGURED",
    openIncidents: incidentsSnap.docs.map((doc) => {
      const data = doc.data();
      return {
        id: doc.id,
        title: typeof data.title === "string" ? data.title.slice(0, 160) : "",
        severity: data.severity || "UNKNOWN",
        status: data.status,
        createdAt: timestampToIso(data.createdAt)
      };
    })
  };
});

module.exports.__test = { requireAdmin, timestampToIso, pick };
