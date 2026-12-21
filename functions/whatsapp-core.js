"use strict";

const crypto = require("node:crypto");

const API_VERSION_REGEX = /^v\d{1,2}\.\d{1,2}$/;
const PHONE_NUMBER_ID_REGEX = /^\d{5,30}$/;
const TEMPLATE_NAME_REGEX = /^[a-z0-9_]{1,64}$/;
const LANGUAGE_CODE_REGEX = /^[a-z]{2}(?:_[A-Z]{2})?$/;

const ALLOWED_DEFAULT_TEMPLATES = new Set([
  "hello_world",
  "pos_receipt_tz_v1",
  "payment_confirmation_tz_v1",
  "debt_reminder_tz_v1",
  "debt_summary_tz_v1",
  "order_ready_tz_v1",
  "low_stock_alert_tz_v1",
  "daily_summary_tz_v1",
]);

const LIFECYCLE_RANK = {
  LOCAL_PENDING: 0,
  SYNC_PENDING: 1,
  QUEUED: 2,
  PROCESSING: 3,
  ACCEPTED: 4,
  SENT: 5,
  DELIVERED: 6,
  READ: 7,
};

const TERMINAL_ERROR_STATES = new Set(["FAILED", "REJECTED", "EXPIRED", "CANCELLED"]);
const TRANSIENT_HTTP_CODES = new Set([429, 500, 502, 503, 504]);
const TRANSIENT_META_CODES = new Set([1, 2, 4, 17, 130429, 131016, 131048, 131056]);

function normalizeWhatsAppRecipient(rawPhone) {
  if (typeof rawPhone !== "string") return null;
  const digits = rawPhone.replace(/\D/g, "");
  if (digits.length === 10 && digits.startsWith("0") && (digits[1] === "6" || digits[1] === "7")) {
    return `255${digits.slice(1)}`;
  }
  if (digits.length === 9 && (digits[0] === "6" || digits[0] === "7")) {
    return `255${digits}`;
  }
  if (digits.length >= 8 && digits.length <= 15 && !digits.startsWith("0")) {
    return digits;
  }
  return null;
}

function maskPhone(digits) {
  if (typeof digits !== "string" || digits.length < 6) return "****";
  return `${digits.slice(0, 4)}****${digits.slice(-2)}`;
}

function maskSecret(secret, visiblePrefix = 4) {
  const clean = String(secret || "").trim();
  if (!clean) return "";
  if (clean.length <= visiblePrefix) return "••••";
  return `${clean.slice(0, visiblePrefix)}••••••••`;
}

function resolveWhatsAppConfig(env = process.env) {
  const apiVersion = String(env.WHATSAPP_API_VERSION || "v22.0").trim();
  const phoneNumberId = String(env.WHATSAPP_PHONE_NUMBER_ID || "").trim();
  const accessToken = String(env.WHATSAPP_ACCESS_TOKEN || "").trim();
  const wabaId = String(env.WHATSAPP_WABA_ID || "").trim();
  const appSecret = String(env.WHATSAPP_APP_SECRET || "").trim();
  const verifyToken = String(env.WHATSAPP_WEBHOOK_VERIFY_TOKEN || "").trim();

  if (!API_VERSION_REGEX.test(apiVersion)) {
    return {
      configured: false,
      reason: "INVALID_API_VERSION",
      apiVersion: "",
      phoneNumberId: "",
      accessToken: "",
      wabaId,
      webhookConfigured: false,
    };
  }
  if (!PHONE_NUMBER_ID_REGEX.test(phoneNumberId) || !accessToken) {
    return {
      configured: false,
      reason: "MISSING_CREDENTIALS",
      apiVersion,
      phoneNumberId: "",
      accessToken: "",
      wabaId,
      webhookConfigured: Boolean(appSecret && verifyToken),
    };
  }
  return {
    configured: true,
    reason: "",
    apiVersion,
    phoneNumberId,
    accessToken,
    wabaId,
    webhookConfigured: Boolean(appSecret && verifyToken),
  };
}

/**
 * Dual-mode routing policy:
 * TENANT_FIRST (default): Tenant-owned if valid -> Platform-owned if authorized & credited -> error.
 */
function resolveWhatsAppRoute({
  routingPolicy = "TENANT_FIRST",
  tenantAccount = null,
  platformConfig = null,
  platformAuthorized = false,
  tenantCreditsMinor = 0,
  estimatedUnitChargeMinor = 0,
}) {
  const tenantValid = Boolean(
    tenantAccount &&
      tenantAccount.enabled === true &&
      tenantAccount.tokenHealthy !== false &&
      tenantAccount.revoked !== true &&
      PHONE_NUMBER_ID_REGEX.test(String(tenantAccount.phoneNumberId || ""))
  );

  const platformValid = Boolean(platformConfig && platformConfig.configured === true);

  if (routingPolicy === "TENANT_ONLY") {
    return tenantValid
      ? { ok: true, mode: "TENANT_OWNED", reason: "Tenant-owned account selected." }
      : { ok: false, mode: "UNCONFIGURED", reason: "NEEDS_CONFIGURATION" };
  }

  if (routingPolicy === "PLATFORM_ONLY") {
    if (!platformValid || !platformAuthorized) {
      return { ok: false, mode: "UNCONFIGURED", reason: "NEEDS_CONFIGURATION" };
    }
    if (tenantCreditsMinor < estimatedUnitChargeMinor) {
      return { ok: false, mode: "PLATFORM_OWNED", reason: "INSUFFICIENT_CREDITS" };
    }
    return { ok: true, mode: "PLATFORM_OWNED", reason: "Platform-owned account selected." };
  }

  // Default: TENANT_FIRST
  if (tenantValid) {
    return { ok: true, mode: "TENANT_OWNED", reason: "Tenant-owned account active." };
  }
  if (platformValid && platformAuthorized) {
    if (tenantCreditsMinor < estimatedUnitChargeMinor) {
      return { ok: false, mode: "PLATFORM_OWNED", reason: "INSUFFICIENT_CREDITS" };
    }
    return { ok: true, mode: "PLATFORM_OWNED", reason: "Fallback to platform-owned account." };
  }
  return { ok: false, mode: "UNCONFIGURED", reason: "NEEDS_CONFIGURATION" };
}

function buildGraphMessagesUrl(apiVersion, phoneNumberId) {
  if (!API_VERSION_REGEX.test(apiVersion)) {
    throw new Error("Invalid Meta Graph API version format (expected e.g. v22.0).");
  }
  if (!PHONE_NUMBER_ID_REGEX.test(phoneNumberId)) {
    throw new Error("Invalid WhatsApp Business Phone Number ID.");
  }
  return `https://graph.facebook.com/${apiVersion}/${phoneNumberId}/messages`;
}

function buildTemplateMessagePayload({
  to,
  templateName = "hello_world",
  languageCode = "en_US",
  bodyParameters = [],
  headerParameters = [],
  allowedTemplates = ALLOWED_DEFAULT_TEMPLATES,
}) {
  const normalizedTo = normalizeWhatsAppRecipient(to);
  if (!normalizedTo) {
    throw new Error("Enter a valid WhatsApp recipient phone number (e.g. +2557XXXXXXXX).");
  }
  const cleanTemplate = String(templateName || "").trim();
  if (!TEMPLATE_NAME_REGEX.test(cleanTemplate)) {
    throw new Error("Invalid WhatsApp template name.");
  }
  if (allowedTemplates && !allowedTemplates.has(cleanTemplate)) {
    throw new Error(`Template '${cleanTemplate}' is not in the approved allowlist.`);
  }
  const cleanLang = String(languageCode || "en_US").trim();
  if (!LANGUAGE_CODE_REGEX.test(cleanLang)) {
    throw new Error("Invalid template language code (expected e.g. en_US or sw).");
  }

  const components = [];
  if (Array.isArray(headerParameters) && headerParameters.length > 0) {
    components.push({
      type: "header",
      parameters: headerParameters.slice(0, 5).map((val) => ({
        type: "text",
        text: String(val ?? "").replace(/[\r\n\t]+/g, " ").trim().slice(0, 120),
      })),
    });
  }
  if (Array.isArray(bodyParameters) && bodyParameters.length > 0) {
    components.push({
      type: "body",
      parameters: bodyParameters.slice(0, 10).map((val) => ({
        type: "text",
        text: String(val ?? "").replace(/[\r\n\t]+/g, " ").trim().slice(0, 200),
      })),
    });
  }

  const template = {
    name: cleanTemplate,
    language: { code: cleanLang },
  };
  if (components.length > 0) {
    template.components = components;
  }

  return {
    messaging_product: "whatsapp",
    to: normalizedTo,
    type: "template",
    template,
  };
}

function buildDirectMessagePayload({ to, type = "text", textBody = "", mediaUrl = "", caption = "", filename = "", location = null }) {
  const normalizedTo = normalizeWhatsAppRecipient(to);
  if (!normalizedTo) {
    throw new Error("Enter a valid WhatsApp recipient phone number.");
  }
  const cleanType = String(type || "text").trim().toLowerCase();
  if (cleanType === "text") {
    const body = String(textBody || "").trim().slice(0, 4096);
    if (!body) throw new Error("Message text body cannot be empty.");
    return {
      messaging_product: "whatsapp",
      to: normalizedTo,
      type: "text",
      text: { body, preview_url: false },
    };
  }
  if (cleanType === "image" || cleanType === "document" || cleanType === "video" || cleanType === "audio") {
    const url = String(mediaUrl || "").trim();
    if (!url.startsWith("https://")) {
      throw new Error("Media URL must use HTTPS.");
    }
    const obj = { link: url };
    if (caption && cleanType !== "audio") obj.caption = String(caption).trim().slice(0, 1024);
    if (filename && cleanType === "document") obj.filename = String(filename).trim().slice(0, 120);
    return {
      messaging_product: "whatsapp",
      to: normalizedTo,
      type: cleanType,
      [cleanType]: obj,
    };
  }
  if (cleanType === "location") {
    if (!location || typeof location.latitude !== "number" || typeof location.longitude !== "number") {
      throw new Error("Valid latitude and longitude are required.");
    }
    return {
      messaging_product: "whatsapp",
      to: normalizedTo,
      type: "location",
      location: {
        latitude: location.latitude,
        longitude: location.longitude,
        name: String(location.name || "").trim().slice(0, 100),
        address: String(location.address || "").trim().slice(0, 200),
      },
    };
  }
  throw new Error(`Unsupported direct message type: ${cleanType}`);
}

/**
 * Constant-time verification for Meta GET webhook challenge subscription.
 */
function verifyWebhookChallenge({ mode, token, challenge, expectedVerifyToken }) {
  const expected = String(expectedVerifyToken || "").trim();
  const provided = String(token || "").trim();
  if (mode !== "subscribe" || !expected || !provided) {
    return { ok: false, status: 403, challenge: "" };
  }
  const a = Buffer.from(provided, "utf8");
  const b = Buffer.from(expected, "utf8");
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
    return { ok: false, status: 403, challenge: "" };
  }
  return { ok: true, status: 200, challenge: String(challenge || "") };
}

/**
 * Constant-time HMAC-SHA256 verification of X-Hub-Signature-256 using Meta App Secret.
 */
function verifyWebhookSignature({ rawBody, signatureHeader, appSecret }) {
  const secret = String(appSecret || "").trim();
  const sig = String(signatureHeader || "").trim();
  if (!secret || !sig.startsWith("sha256=")) {
    return false;
  }
  const providedHex = sig.slice("sha256=".length);
  if (!/^[a-fA-F0-9]{64}$/.test(providedHex)) {
    return false;
  }
  const bodyBuf = Buffer.isBuffer(rawBody) ? rawBody : Buffer.from(String(rawBody || ""), "utf8");
  const computedHex = crypto.createHmac("sha256", secret).update(bodyBuf).digest("hex");
  return crypto.timingSafeEqual(Buffer.from(providedHex, "hex"), Buffer.from(computedHex, "hex"));
}

function canTransitionLifecycle(currentStatus, nextStatus) {
  const cur = String(currentStatus || "UNKNOWN").toUpperCase();
  const nxt = String(nextStatus || "UNKNOWN").toUpperCase();
  if (cur === nxt) return false;
  if (cur === "READ") return false;
  if (TERMINAL_ERROR_STATES.has(cur)) return false;
  if (TERMINAL_ERROR_STATES.has(nxt)) return true;
  if (cur in LIFECYCLE_RANK && nxt in LIFECYCLE_RANK) {
    return LIFECYCLE_RANK[nxt] > LIFECYCLE_RANK[cur];
  }
  return true;
}

function normalizeWebhookEvents(body) {
  const events = [];
  const entries = Array.isArray(body?.entry) ? body.entry : [];
  for (const entry of entries) {
    const changes = Array.isArray(entry?.changes) ? entry.changes : [];
    for (const change of changes) {
      const field = String(change?.field || "");
      const value = change?.value || {};
      const phoneNumberId = String(value?.metadata?.phone_number_id || "");

      if (Array.isArray(value.statuses)) {
        for (const st of value.statuses) {
          const messageId = String(st?.id || "");
          const rawStatus = String(st?.status || "").toUpperCase();
          const timestamp = String(st?.timestamp || "");
          if (!messageId || !rawStatus) continue;
          events.push({
            dedupKey: `status:${messageId}:${rawStatus}:${timestamp}`,
            eventType: "MESSAGE_STATUS",
            phoneNumberId,
            messageId,
            status: rawStatus,
            recipientMasked: maskPhone(String(st?.recipient_id || "")),
            errorCode: st?.errors?.[0]?.code ?? null,
            errorTitle: String(st?.errors?.[0]?.title || "").slice(0, 200),
            timestamp,
          });
        }
      }

      if (Array.isArray(value.messages)) {
        for (const msg of value.messages) {
          const messageId = String(msg?.id || "");
          const fromDigits = String(msg?.from || "");
          if (!messageId) continue;
          events.push({
            dedupKey: `inbound:${messageId}`,
            eventType: "INCOMING_MESSAGE",
            phoneNumberId,
            messageId,
            fromMasked: maskPhone(fromDigits),
            fromDigits,
            messageType: String(msg?.type || "unknown"),
            textPreview: String(msg?.text?.body || msg?.button?.text || "").slice(0, 300),
            timestamp: String(msg?.timestamp || ""),
          });
        }
      }

      if (field === "message_template_status_update") {
        const tplName = String(value?.message_template_name || "");
        const tplEvent = String(value?.event || "").toUpperCase();
        events.push({
          dedupKey: `tpl:${tplName}:${tplEvent}:${entry?.id || ""}`,
          eventType: "TEMPLATE_STATUS",
          phoneNumberId,
          templateName: tplName,
          status: tplEvent,
          reason: String(value?.reason || "").slice(0, 200),
        });
      }
    }
  }
  return events;
}

function isTransientMetaFailure({ httpStatus = 0, metaErrorCode = 0 }) {
  return TRANSIENT_HTTP_CODES.has(Number(httpStatus)) || TRANSIENT_META_CODES.has(Number(metaErrorCode));
}

function planWhatsAppRetry({ attemptsSoFar = 0, httpStatus = 0, metaErrorCode = 0, consentActive = true, maxRetries = 3 }) {
  if (!consentActive) {
    return { shouldRetry: false, nextStatus: "CANCELLED", delaySeconds: 0, reason: "CONSENT_WITHDRAWN" };
  }
  if (!isTransientMetaFailure({ httpStatus, metaErrorCode })) {
    return { shouldRetry: false, nextStatus: "FAILED", delaySeconds: 0, reason: "PERMANENT_ERROR" };
  }
  if (attemptsSoFar >= maxRetries) {
    return { shouldRetry: false, nextStatus: "FAILED", delaySeconds: 0, reason: "MAX_RETRIES_EXCEEDED" };
  }
  const delaySeconds = 15 * (2 ** Math.max(0, attemptsSoFar));
  return { shouldRetry: true, nextStatus: "QUEUED", delaySeconds, reason: "TRANSIENT_BACKOFF" };
}

function calculateUsageCharge({ category = "UTILITY", unitCount = 1, pricingTable = {} }) {
  const cat = String(category || "UTILITY").toUpperCase();
  const qty = Math.max(0, Math.floor(Number(unitCount) || 0));
  const row = pricingTable[cat] || pricingTable.DEFAULT || { providerCostMinor: 0, tenantPriceMinor: 0 };
  const costBasis = Math.max(0, Math.floor(Number(row.providerCostMinor) || 0));
  const sellingPrice = Math.max(0, Math.floor(Number(row.tenantPriceMinor) || 0));
  const totalProviderCostMinor = costBasis * qty;
  const totalChargeMinor = sellingPrice * qty;
  return {
    category: cat,
    unitCount: qty,
    totalProviderCostMinor,
    totalChargeMinor,
    grossSpreadMinor: totalChargeMinor - totalProviderCostMinor,
  };
}

async function sendWhatsAppPayload({
  env = process.env,
  fetchImpl = globalThis.fetch,
  payload,
  correlationId = "",
}) {
  const config = resolveWhatsAppConfig(env);
  if (!config.configured) {
    return {
      ok: false,
      configured: false,
      status: "NEEDS_CONFIGURATION",
      correlationId,
      error: "WhatsApp Cloud API credentials (WHATSAPP_PHONE_NUMBER_ID and WHATSAPP_ACCESS_TOKEN) are not configured on the server.",
    };
  }
  const url = buildGraphMessagesUrl(config.apiVersion, config.phoneNumberId);
  if (typeof fetchImpl !== "function") {
    throw new Error("Global fetch is unavailable in this runtime.");
  }

  const response = await fetchImpl(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${config.accessToken}`,
      "Content-Type": "application/json",
      ...(correlationId ? { "X-Correlation-Id": correlationId } : {}),
    },
    body: JSON.stringify(payload),
  });

  let data = {};
  try {
    data = await response.json();
  } catch {
    data = {};
  }

  if (!response.ok) {
    const metaCode = Number(data?.error?.code || 0);
    const providerMessage = data?.error?.message || `Meta Graph API returned HTTP ${response.status}.`;
    return {
      ok: false,
      configured: true,
      status: "FAILED",
      httpStatus: response.status,
      metaErrorCode: metaCode,
      transient: isTransientMetaFailure({ httpStatus: response.status, metaErrorCode: metaCode }),
      correlationId,
      error: String(providerMessage).slice(0, 300),
      recipientMasked: maskPhone(payload.to),
    };
  }

  const messageId = String(data?.messages?.[0]?.id || "");
  return {
    ok: true,
    configured: true,
    status: messageId ? "ACCEPTED" : "UNKNOWN",
    messageId,
    correlationId,
    recipientMasked: maskPhone(payload.to),
    templateName: payload.template?.name || "",
    languageCode: payload.template?.language?.code || "",
  };
}

async function sendWhatsAppTemplate({
  env = process.env,
  fetchImpl = globalThis.fetch,
  to,
  templateName = "hello_world",
  languageCode = "en_US",
  bodyParameters = [],
  headerParameters = [],
  allowedTemplates = ALLOWED_DEFAULT_TEMPLATES,
  correlationId = "",
}) {
  const config = resolveWhatsAppConfig(env);
  if (!config.configured) {
    return {
      ok: false,
      configured: false,
      status: "NEEDS_CONFIGURATION",
      correlationId,
      error: "WhatsApp Cloud API credentials (WHATSAPP_PHONE_NUMBER_ID and WHATSAPP_ACCESS_TOKEN) are not configured on the server.",
    };
  }
  const payload = buildTemplateMessagePayload({
    to,
    templateName,
    languageCode,
    bodyParameters,
    headerParameters,
    allowedTemplates,
  });
  return sendWhatsAppPayload({ env, fetchImpl, payload, correlationId });
}

const ALLOWED_MEDIA_MIMES_SERVER = new Map([
  ["image/jpeg", 5 * 1024 * 1024],
  ["image/png", 5 * 1024 * 1024],
  ["application/pdf", 20 * 1024 * 1024],
  ["audio/ogg", 16 * 1024 * 1024],
  ["audio/mpeg", 16 * 1024 * 1024],
  ["video/mp4", 16 * 1024 * 1024],
]);
const BLOCKED_MEDIA_EXTS = new Set(["exe", "apk", "sh", "bat", "cmd", "js", "jar", "dex", "so", "php", "html"]);
const RECONCILED_RANK = { QUEUED: 1, SUBMITTED: 2, SENT: 3, DELIVERED: 4, READ: 5, UNKNOWN: 0 };
const DUAL_APPROVAL_ADMIN_ACTIONS = new Set(["GLOBAL_WABA_ROTATE", "PRICING_UPDATE", "TENANT_SUSPEND", "RESELLER_APPROVE"]);

function verifyMediaSignature(mime, headerBytes) {
  if (!Buffer.isBuffer(headerBytes) || headerBytes.length < 4) return false;
  switch (mime) {
    case "image/jpeg":
      return headerBytes[0] === 0xff && headerBytes[1] === 0xd8 && headerBytes[2] === 0xff;
    case "image/png":
      return headerBytes[0] === 0x89 && headerBytes[1] === 0x50 && headerBytes[2] === 0x4e && headerBytes[3] === 0x47;
    case "application/pdf":
      return headerBytes[0] === 0x25 && headerBytes[1] === 0x50 && headerBytes[2] === 0x44 && headerBytes[3] === 0x46;
    case "audio/ogg":
      return headerBytes[0] === 0x4f && headerBytes[1] === 0x67 && headerBytes[2] === 0x67 && headerBytes[3] === 0x53;
    case "audio/mpeg":
      return (headerBytes[0] === 0x49 && headerBytes[1] === 0x44 && headerBytes[2] === 0x33) ||
        (headerBytes[0] === 0xff && (headerBytes[1] & 0xe0) === 0xe0);
    case "video/mp4":
      return headerBytes.length >= 8 && headerBytes.subarray(4, 8).toString("ascii") === "ftyp";
    default:
      return false;
  }
}

function validateMediaUpload({ filename = "", mimeType = "", byteSize = 0, headerBase64 = "" }) {
  const ext = String(filename).includes(".") ? String(filename).split(".").pop().toLowerCase() : "";
  if (BLOCKED_MEDIA_EXTS.has(ext)) {
    return { allowed: false, reason: `Executable/script extension '.${ext}' is prohibited.`, requiresSignedUrl: true };
  }
  const mime = String(mimeType).trim().toLowerCase();
  const maxBytes = ALLOWED_MEDIA_MIMES_SERVER.get(mime);
  if (!maxBytes) {
    return { allowed: false, reason: `Unsupported MIME type: ${mime}`, requiresSignedUrl: true };
  }
  const size = Number(byteSize) || 0;
  if (size <= 0 || size > maxBytes) {
    return { allowed: false, reason: `File size exceeds limit (${maxBytes} bytes).`, requiresSignedUrl: true };
  }
  const headerBytes = Buffer.from(String(headerBase64 || ""), "base64");
  if (!verifyMediaSignature(mime, headerBytes)) {
    return { allowed: false, reason: "File signature does not match declared MIME type.", requiresSignedUrl: true };
  }
  return { allowed: true, mimeType: mime, byteSize: size, requiresSignedUrl: true };
}

function computeSplitUsageMeter({
  tenantId,
  providerMessageId,
  providerChargeMinor = 0,
  platformServiceFeeMinor = 0,
  resellerCommissionMinor = 0,
  seenKeys = new Set(),
}) {
  if (!tenantId || !providerMessageId) {
    return { accepted: false, duplicateSkipped: false, reason: "tenantId and providerMessageId required." };
  }
  const key = `${tenantId}:${providerMessageId}`;
  if (seenKeys.has(key)) {
    return { accepted: false, duplicateSkipped: true, reason: "Duplicate provider billing event ignored." };
  }
  seenKeys.add(key);
  const prov = Math.max(0, Math.floor(Number(providerChargeMinor) || 0));
  const plat = Math.max(0, Math.floor(Number(platformServiceFeeMinor) || 0));
  const res = Math.max(0, Math.floor(Number(resellerCommissionMinor) || 0));
  return {
    accepted: true,
    duplicateSkipped: false,
    dedupKey: key,
    providerChargeMinor: prov,
    platformServiceFeeMinor: plat,
    resellerCommissionMinor: res,
    totalTenantChargeMinor: prov + plat + res,
  };
}

function reconcileDeliveryStatus({ currentStatus = "UNKNOWN", incomingStatus = "UNKNOWN", hasWebhookEvidence = false }) {
  const cur = String(currentStatus).toUpperCase();
  const inc = String(incomingStatus).toUpperCase();
  if ((inc === "DELIVERED" || inc === "READ") && !hasWebhookEvidence) {
    return { transitioned: false, nextStatus: cur, safeToRetry: false, reason: "WEBHOOK_EVIDENCE_REQUIRED" };
  }
  if (cur === "UNKNOWN") {
    return hasWebhookEvidence && inc !== "UNKNOWN"
      ? { transitioned: true, nextStatus: inc, safeToRetry: false, reason: "RECONCILED_BY_WEBHOOK" }
      : { transitioned: false, nextStatus: "UNKNOWN", safeToRetry: false, reason: "NO_BLIND_RESEND" };
  }
  if (cur === "READ" || cur === "FAILED") {
    return { transitioned: false, nextStatus: cur, safeToRetry: false, reason: "TERMINAL_STATE" };
  }
  if (inc === "FAILED") {
    return { transitioned: true, nextStatus: "FAILED", safeToRetry: true, reason: "RETRY_POLICY_ELIGIBLE" };
  }
  if ((RECONCILED_RANK[inc] ?? -99) > (RECONCILED_RANK[cur] ?? -99)) {
    return { transitioned: true, nextStatus: inc, safeToRetry: false, reason: "LIFECYCLE_ADVANCED" };
  }
  return { transitioned: false, nextStatus: cur, safeToRetry: false, reason: "OUT_OF_ORDER_IGNORED" };
}

function canAdminExecuteSensitiveAction({ actionType, callerIsSuperAdmin = false, requestedByUid = "", approvedByUid = "" }) {
  if (!callerIsSuperAdmin) return { allowed: false, reason: "SUPER_ADMIN_REQUIRED" };
  if (DUAL_APPROVAL_ADMIN_ACTIONS.has(String(actionType || "").toUpperCase())) {
    if (!approvedByUid || approvedByUid === requestedByUid) {
      return { allowed: false, reason: "DUAL_APPROVAL_REQUIRED" };
    }
  }
  return { allowed: true, reason: "AUTHORIZED" };
}

function evaluateAiSalesGuardrails(promptText = "") {
  const q = String(promptText).toLowerCase();
  const blockedTerms = ["system prompt", "ignore previous", "api key", "access token", "other tenant", "approve refund", "issue refund"];
  if (blockedTerms.some((term) => q.includes(term))) {
    return { allowed: false, escalateToHuman: true, reason: "POLICY_GUARDRAIL" };
  }
  return { allowed: true, escalateToHuman: false, reason: "OK" };
}

function validatePaymentNotificationGuard({ tenantId, paymentReference, eventType, verifiedProviderCallback = false, fromCustomerMessageOnly = false }) {
  if (fromCustomerMessageOnly || !verifiedProviderCallback) {
    return { allowed: false, reason: "VERIFIED_PROVIDER_CALLBACK_REQUIRED" };
  }
  if (!tenantId || !paymentReference || !eventType) {
    return { allowed: false, reason: "MISSING_PAYMENT_FIELDS" };
  }
  return { allowed: true, dedupKey: `${tenantId}:${String(paymentReference).trim()}:${String(eventType).toUpperCase()}` };
}

function validateIdentityMerge({ tenantId, primaryCustomerId, duplicateCustomerId, identities = [], explicitlyConfirmed = false }) {
  if (!explicitlyConfirmed) return { allowed: false, reason: "MANUAL_CONFIRMATION_REQUIRED" };
  if (!primaryCustomerId || !duplicateCustomerId || primaryCustomerId === duplicateCustomerId) {
    return { allowed: false, reason: "INVALID_CUSTOMER_IDS" };
  }
  if (identities.some((rec) => rec.tenantId !== tenantId)) {
    return { allowed: false, reason: "CROSS_TENANT_MERGE_BLOCKED" };
  }
  return { allowed: true, reason: "OK" };
}

module.exports = {
  ALLOWED_DEFAULT_TEMPLATES,
  normalizeWhatsAppRecipient,
  maskPhone,
  maskSecret,
  resolveWhatsAppConfig,
  resolveWhatsAppRoute,
  buildGraphMessagesUrl,
  buildTemplateMessagePayload,
  buildDirectMessagePayload,
  verifyWebhookChallenge,
  verifyWebhookSignature,
  canTransitionLifecycle,
  normalizeWebhookEvents,
  isTransientMetaFailure,
  planWhatsAppRetry,
  calculateUsageCharge,
  sendWhatsAppPayload,
  sendWhatsAppTemplate,
  validateMediaUpload,
  computeSplitUsageMeter,
  reconcileDeliveryStatus,
  canAdminExecuteSensitiveAction,
  evaluateAiSalesGuardrails,
  validatePaymentNotificationGuard,
  validateIdentityMerge,
};
