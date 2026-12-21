"use strict";

const crypto = require("node:crypto");
const { FieldValue, getFirestore } = require("firebase-admin/firestore");
const { HttpsError, onCall, onRequest } = require("firebase-functions/v2/https");
const { isValidBusinessId } = require("./manager-pin");
const {
  buildDirectMessagePayload,
  canTransitionLifecycle,
  maskSecret,
  normalizeWebhookEvents,
  resolveWhatsAppConfig,
  resolveWhatsAppRoute,
  sendWhatsAppPayload,
  sendWhatsAppTemplate,
  validateMediaUpload,
  validatePaymentNotificationGuard,
  verifyWebhookChallenge,
  verifyWebhookSignature,
} = require("./whatsapp-core");

const DEFAULT_DATABASE_ID = "ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605";
const MESSAGING_ROLES = new Set(["ORGANIZATION_OWNER", "BUSINESS_OWNER"]);
const MESSAGING_PERMS = new Set(["CREATE_SALES", "VIEW_CUSTOMER_DEBTS", "MANAGE_SETTINGS"]);

function getDb() {
  const databaseId = (process.env.FIRESTORE_DATABASE_ID || "").trim() || DEFAULT_DATABASE_ID;
  return getFirestore(undefined, databaseId);
}

async function requireMessagingMember(db, uid, businessId) {
  const businessRef = db.collection("businesses").doc(businessId);
  const [businessSnap, memberSnap] = await Promise.all([
    businessRef.get(),
    businessRef.collection("members").doc(uid).get(),
  ]);
  if (!businessSnap.exists) {
    throw new HttpsError("not-found", "Business not found.");
  }
  const businessData = businessSnap.data() || {};
  if (businessData.ownerId === uid) {
    return { businessRef, businessData };
  }
  const memberData = memberSnap.exists ? memberSnap.data() : null;
  if (memberData?.isActive !== true) {
    throw new HttpsError("permission-denied", "Active business membership required.");
  }
  const hasRole = MESSAGING_ROLES.has(memberData.role);
  const hasPerm = Array.isArray(memberData.permissions) &&
    memberData.permissions.some((p) => MESSAGING_PERMS.has(p));
  if (!hasRole && !hasPerm) {
    throw new HttpsError("permission-denied", "Messaging permission required.");
  }
  return { businessRef, businessData };
}

exports.getWhatsAppConfigStatus = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to check WhatsApp configuration.");
  const businessId = String(request.data?.businessId || "").trim();
  if (!isValidBusinessId(businessId)) {
    throw new HttpsError("invalid-argument", "A valid businessId is required.");
  }
  const db = getDb();
  await requireMessagingMember(db, uid, businessId);
  const cfg = resolveWhatsAppConfig(process.env);

  const tenantAcctSnap = await db.collection("whatsappAccounts").doc(businessId).get();
  const tenantAcct = tenantAcctSnap.exists ? tenantAcctSnap.data() : null;
  const route = resolveWhatsAppRoute({
    routingPolicy: tenantAcct?.routingPolicy || "TENANT_FIRST",
    tenantAccount: tenantAcct,
    platformConfig: cfg,
    platformAuthorized: Boolean(tenantAcct?.platformAuthorized),
    tenantCreditsMinor: Number(tenantAcct?.creditBalanceMinor || 0),
    estimatedUnitChargeMinor: 0,
  });

  return {
    configured: cfg.configured || route.mode === "TENANT_OWNED",
    status: route.ok ? "READY" : route.reason,
    mode: route.mode,
    apiVersion: cfg.apiVersion,
    phoneNumberIdConfigured: Boolean(cfg.phoneNumberId),
    webhookConfigured: cfg.webhookConfigured,
    maskedPhoneNumberId: cfg.phoneNumberId ? maskSecret(cfg.phoneNumberId, 6) : "",
    maskedToken: cfg.accessToken ? maskSecret(cfg.accessToken, 4) : "",
  };
});

exports.sendWhatsAppTemplateMessage = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to send WhatsApp messages.");

  const data = request.data ?? {};
  const businessId = String(data.businessId || "").trim();
  if (!isValidBusinessId(businessId)) {
    throw new HttpsError("invalid-argument", "A valid businessId is required.");
  }

  const to = String(data.to || "").trim();
  const templateName = String(data.templateName || "hello_world").trim();
  const languageCode = String(data.languageCode || "en_US").trim();
  const bodyParameters = Array.isArray(data.bodyParameters) ? data.bodyParameters : [];
  const headerParameters = Array.isArray(data.headerParameters) ? data.headerParameters : [];
  const correlationId = `wa_${crypto.randomUUID().replace(/-/g, "").slice(0, 16)}`;

  const db = getDb();
  const { businessRef, businessData } = await requireMessagingMember(db, uid, businessId);

  let result;
  try {
    result = await sendWhatsAppTemplate({
      env: process.env,
      to,
      templateName,
      languageCode,
      bodyParameters,
      headerParameters,
      correlationId,
    });
  } catch (err) {
    throw new HttpsError("invalid-argument", err?.message || "Invalid WhatsApp request.");
  }

  const memberUids = Array.isArray(businessData.memberUids)
    ? businessData.memberUids
    : [businessData.ownerId].filter(Boolean);

  await Promise.all([
    businessRef.collection("messaging_audit_logs").add({
      businessId,
      ownerId: businessData.ownerId || "",
      memberUids,
      correlationId,
      channel: "WHATSAPP_CLOUD_API",
      templateName,
      languageCode,
      recipientMasked: result.recipientMasked || "",
      status: result.status,
      providerMessageId: result.messageId || "",
      errorSummary: result.ok ? "" : String(result.error || "").slice(0, 240),
      actorUid: uid,
      createdAt: FieldValue.serverTimestamp(),
    }),
    db.collection("whatsappMessages").doc(correlationId).set({
      tenantId: businessId,
      correlationId,
      direction: "OUTBOUND",
      messageType: "template",
      templateName,
      languageCode,
      recipientMasked: result.recipientMasked || "",
      metaMessageId: result.messageId || "",
      status: result.status,
      errorSummary: result.ok ? "" : String(result.error || "").slice(0, 240),
      actorUid: uid,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    }),
  ]);

  if (!result.configured) {
    throw new HttpsError("failed-precondition", result.error);
  }
  if (!result.ok) {
    throw new HttpsError("unavailable", result.error || "WhatsApp delivery failed.");
  }

  return result;
});

exports.sendWhatsAppDirectMessage = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to send WhatsApp messages.");

  const data = request.data ?? {};
  const businessId = String(data.businessId || "").trim();
  if (!isValidBusinessId(businessId)) {
    throw new HttpsError("invalid-argument", "A valid businessId is required.");
  }

  const db = getDb();
  await requireMessagingMember(db, uid, businessId);
  const correlationId = `wa_${crypto.randomUUID().replace(/-/g, "").slice(0, 16)}`;

  let payload;
  try {
    payload = buildDirectMessagePayload({
      to: data.to,
      type: data.type || "text",
      textBody: data.textBody || "",
      mediaUrl: data.mediaUrl || "",
      caption: data.caption || "",
      filename: data.filename || "",
      location: data.location || null,
    });
  } catch (err) {
    throw new HttpsError("invalid-argument", err?.message || "Invalid direct message payload.");
  }

  const result = await sendWhatsAppPayload({
    env: process.env,
    payload,
    correlationId,
  });

  await db.collection("whatsappMessages").doc(correlationId).set({
    tenantId: businessId,
    correlationId,
    direction: "OUTBOUND",
    messageType: payload.type,
    recipientMasked: result.recipientMasked || "",
    metaMessageId: result.messageId || "",
    status: result.status,
    errorSummary: result.ok ? "" : String(result.error || "").slice(0, 240),
    actorUid: uid,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  if (!result.configured) {
    throw new HttpsError("failed-precondition", result.error);
  }
  if (!result.ok) {
    throw new HttpsError("unavailable", result.error || "WhatsApp delivery failed.");
  }
  return result;
});

/**
 * Meta WhatsApp Business Cloud API Webhook (GET challenge + POST HMAC-SHA256 verified events).
 * Uses rawBody + timingSafeEqual signature check; deduplicates every event idempotently.
 */
exports.whatsappMetaWebhook = onRequest({ region: "us-central1" }, async (req, res) => {
  if (req.method === "GET") {
    const challengeRes = verifyWebhookChallenge({
      mode: req.query?.["hub.mode"],
      token: req.query?.["hub.verify_token"],
      challenge: req.query?.["hub.challenge"],
      expectedVerifyToken: process.env.WHATSAPP_WEBHOOK_VERIFY_TOKEN,
    });
    if (!challengeRes.ok) {
      res.status(403).send("Forbidden");
      return;
    }
    res.status(200).send(challengeRes.challenge);
    return;
  }

  if (req.method !== "POST") {
    res.status(405).send("Method Not Allowed");
    return;
  }

  const signatureOk = verifyWebhookSignature({
    rawBody: req.rawBody || JSON.stringify(req.body || {}),
    signatureHeader: req.get("X-Hub-Signature-256"),
    appSecret: process.env.WHATSAPP_APP_SECRET,
  });
  if (!signatureOk) {
    res.status(401).send("Invalid webhook signature");
    return;
  }

  const db = getDb();
  const events = normalizeWebhookEvents(req.body || {});
  let processed = 0;

  for (const evt of events) {
    const dedupId = crypto.createHash("sha256").update(evt.dedupKey).digest("hex").slice(0, 32);
    const webhookRef = db.collection("whatsappWebhooks").doc(dedupId);

    const isNew = await db.runTransaction(async (tx) => {
      const existing = await tx.get(webhookRef);
      if (existing.exists) return false;
      tx.set(webhookRef, {
        ...evt,
        receivedAt: FieldValue.serverTimestamp(),
      });
      return true;
    });

    if (!isNew) continue;
    processed++;

    if (evt.eventType === "MESSAGE_STATUS" && evt.messageId) {
      const q = await db.collection("whatsappMessages")
        .where("metaMessageId", "==", evt.messageId)
        .limit(1)
        .get();
      if (!q.empty) {
        const doc = q.docs[0];
        const curStatus = String(doc.data()?.status || "UNKNOWN");
        if (canTransitionLifecycle(curStatus, evt.status)) {
          await doc.ref.update({
            status: evt.status,
            errorSummary: evt.errorTitle || "",
            updatedAt: FieldValue.serverTimestamp(),
          });
        }
      }
    } else if (evt.eventType === "INCOMING_MESSAGE" && evt.phoneNumberId) {
      const acctQ = await db.collection("whatsappAccounts")
        .where("phoneNumberId", "==", evt.phoneNumberId)
        .limit(1)
        .get();
      if (!acctQ.empty) {
        const tenantId = acctQ.docs[0].id;
        await db.collection("whatsappTickets").doc(`tk_${dedupId}`).set({
          tenantId,
          sourceMessageId: evt.messageId,
          customerPhoneMasked: evt.fromMasked || "",
          subject: (evt.textPreview || "Inbound WhatsApp message").slice(0, 120),
          status: "NEW",
          priority: "NORMAL",
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        }, { merge: true });
      }
    }
  }

  res.status(200).json({ ok: true, processed });
});

exports.getWhatsAppAccountHealth = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in required.");
  const businessId = String(request.data?.businessId || "").trim();
  if (!isValidBusinessId(businessId)) throw new HttpsError("invalid-argument", "Valid businessId required.");
  const db = getDb();
  await requireMessagingMember(db, uid, businessId);
  const cfg = resolveWhatsAppConfig(process.env);
  const snap = await db.collection("whatsappAccounts").doc(businessId).get();
  const data = snap.exists ? (snap.data() || {}) : {};
  return {
    tenantId: businessId,
    ownership: data.ownership || (cfg.configured ? "PLATFORM_OWNED" : "TENANT_OWNED"),
    state: data.state || (cfg.configured ? "CONNECTED" : "DISCONNECTED"),
    displayNameStatus: data.displayNameStatus || "UNKNOWN",
    phoneRegistered: Boolean(data.phoneRegistered),
    webhookSubscribed: Boolean(cfg.webhookConfigured && data.webhookSubscribed !== false),
    qualityRating: data.qualityRating || "UNKNOWN",
    messagingTierLimit: data.messagingTierLimit || "UNVERIFIED",
    permissionsHealthy: Boolean(cfg.configured || data.enabled === true),
    restrictedReason: String(data.restrictedReason || ""),
  };
});

exports.upsertWhatsAppTicket = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in required.");
  const data = request.data ?? {};
  const businessId = String(data.businessId || "").trim();
  if (!isValidBusinessId(businessId)) throw new HttpsError("invalid-argument", "Valid businessId required.");
  const subject = String(data.subject || "").trim().slice(0, 140);
  if (!subject) throw new HttpsError("invalid-argument", "Ticket subject is required.");
  const db = getDb();
  await requireMessagingMember(db, uid, businessId);
  const ticketId = isValidBusinessId(String(data.ticketId || ""))
    ? String(data.ticketId)
    : `tk_${crypto.randomUUID().replace(/-/g, "").slice(0, 16)}`;
  const ref = db.collection("whatsappTickets").doc(ticketId);
  const existing = await ref.get();
  if (existing.exists && existing.data()?.tenantId !== businessId) {
    throw new HttpsError("permission-denied", "Cross-tenant ticket update denied.");
  }
  const allowedStatuses = new Set(["NEW", "OPEN", "ASSIGNED", "WAITING_FOR_CUSTOMER", "ESCALATED", "RESOLVED", "CLOSED"]);
  const nextStatus = allowedStatuses.has(String(data.status || "").toUpperCase())
    ? String(data.status).toUpperCase()
    : "OPEN";
  await ref.set({
    tenantId: businessId,
    subject,
    status: nextStatus,
    priority: String(data.priority || "NORMAL").toUpperCase(),
    category: String(data.category || "GENERAL").slice(0, 60),
    assignedAgentUid: String(data.assignedAgentUid || "").slice(0, 128),
    actorUid: uid,
    updatedAt: FieldValue.serverTimestamp(),
    ...(existing.exists ? {} : { createdAt: FieldValue.serverTimestamp() }),
  }, { merge: true });
  return { ok: true, ticketId, status: nextStatus };
});

exports.validateWhatsAppMediaUpload = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in required.");
  const data = request.data ?? {};
  const businessId = String(data.businessId || "").trim();
  if (!isValidBusinessId(businessId)) throw new HttpsError("invalid-argument", "Valid businessId required.");
  const db = getDb();
  await requireMessagingMember(db, uid, businessId);
  return validateMediaUpload({
    filename: data.filename,
    mimeType: data.mimeType,
    byteSize: data.byteSize,
    headerBase64: data.headerBase64,
  });
});

exports.reconcileWhatsAppPaymentNotification = onCall({ region: "us-central1" }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in required.");
  const data = request.data ?? {};
  const businessId = String(data.businessId || "").trim();
  if (!isValidBusinessId(businessId)) throw new HttpsError("invalid-argument", "Valid businessId required.");
  const db = getDb();
  await requireMessagingMember(db, uid, businessId);
  const guard = validatePaymentNotificationGuard({
    tenantId: businessId,
    paymentReference: data.paymentReference,
    eventType: data.eventType,
    verifiedProviderCallback: data.verifiedProviderCallback === true,
    fromCustomerMessageOnly: data.fromCustomerMessageOnly === true,
  });
  if (!guard.allowed) {
    throw new HttpsError("failed-precondition", guard.reason);
  }
  const dedupId = crypto.createHash("sha256").update(guard.dedupKey).digest("hex").slice(0, 32);
  const ref = db.collection("whatsappPaymentNotifications").doc(dedupId);
  const created = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (snap.exists) return false;
    tx.set(ref, {
      tenantId: businessId,
      paymentReference: String(data.paymentReference).trim(),
      eventType: String(data.eventType).toUpperCase(),
      verifiedProviderCallback: true,
      actorUid: uid,
      createdAt: FieldValue.serverTimestamp(),
    });
    return true;
  });
  return { ok: created, duplicateSkipped: !created, dedupKey: guard.dedupKey };
});
