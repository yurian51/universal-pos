"use strict";

const ROLE_PERMISSIONS = Object.freeze({
  PLATFORM_OWNER: Object.freeze([
    "platform.overview.read", "platform.businesses.read", "platform.businesses.manage",
    "platform.billing.read", "platform.health.read", "platform.security.read",
    "platform.features.read", "platform.features.manage", "platform.audit.read",
    "platform.support.read", "platform.support.manage", "platform.announcements.manage",
    "platform.releases.read", "platform.staff.manage"
  ]),
  PLATFORM_ADMINISTRATOR: Object.freeze([
    "platform.overview.read", "platform.businesses.read", "platform.businesses.manage",
    "platform.billing.read", "platform.health.read", "platform.features.read",
    "platform.features.manage", "platform.audit.read", "platform.support.read",
    "platform.support.manage", "platform.announcements.manage", "platform.releases.read"
  ]),
  SECURITY_ADMINISTRATOR: Object.freeze([
    "platform.overview.read", "platform.health.read", "platform.security.read",
    "platform.audit.read", "platform.staff.manage"
  ]),
  FINANCE_ADMINISTRATOR: Object.freeze([
    "platform.overview.read", "platform.billing.read", "platform.audit.read"
  ]),
  TECHNICAL_OPERATOR: Object.freeze([
    "platform.overview.read", "platform.health.read", "platform.releases.read",
    "platform.audit.read"
  ]),
  SUPPORT_AGENT: Object.freeze([
    "platform.overview.read", "platform.businesses.read", "platform.support.read",
    "platform.support.manage"
  ]),
  AUDITOR: Object.freeze([
    "platform.overview.read", "platform.businesses.read", "platform.billing.read",
    "platform.health.read", "platform.security.read", "platform.features.read",
    "platform.audit.read", "platform.releases.read"
  ])
});

function resolvePlatformAdmin(auth, staffRecord) {
  if (!auth || typeof auth.uid !== "string" || !auth.uid.trim()) {
    return { ok: false, reason: "UNAUTHENTICATED" };
  }
  if (auth.token?.email_verified !== true) {
    return { ok: false, reason: "EMAIL_NOT_VERIFIED" };
  }
  if (!staffRecord || staffRecord.active !== true) {
    return { ok: false, reason: "STAFF_INACTIVE_OR_UNPROVISIONED" };
  }
  const role = typeof staffRecord.role === "string" ? staffRecord.role : "";
  const permissions = ROLE_PERMISSIONS[role];
  if (!permissions) return { ok: false, reason: "INVALID_PLATFORM_ROLE" };
  return {
    ok: true,
    uid: auth.uid,
    role,
    displayName: typeof staffRecord.displayName === "string" ? staffRecord.displayName.slice(0, 100) : "",
    permissions: [...permissions]
  };
}

function hasPermission(context, permission) {
  return Boolean(context?.ok && context.permissions.includes(permission));
}

function boundedPageSize(value, fallback = 25, maximum = 50) {
  if (!Number.isInteger(value)) return fallback;
  return Math.min(maximum, Math.max(1, value));
}

const SUPPORT_SESSION_MIN_MINUTES = 5;
const SUPPORT_SESSION_MAX_MINUTES = 60;
const SUPPORT_SESSION_DEFAULT_MINUTES = 30;
const BUSINESS_ID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;

function isValidBusinessId(value) {
  return typeof value === "string" && BUSINESS_ID_PATTERN.test(value);
}

function supportSessionId(adminUid, businessId) {
  return `${adminUid}_${businessId}`;
}

function parseSupportSessionRequest(data) {
  const businessId = typeof data?.businessId === "string" ? data.businessId.trim() : "";
  if (!isValidBusinessId(businessId)) return { ok: false, message: "A valid businessId is required." };

  const reason = typeof data?.reason === "string" ? data.reason.trim() : "";
  if (reason.length < 10 || reason.length > 500) {
    return { ok: false, message: "A support reason of 10 to 500 characters is required." };
  }

  const durationMinutes = data?.durationMinutes === undefined ? SUPPORT_SESSION_DEFAULT_MINUTES : data.durationMinutes;
  if (
    !Number.isInteger(durationMinutes) ||
    durationMinutes < SUPPORT_SESSION_MIN_MINUTES ||
    durationMinutes > SUPPORT_SESSION_MAX_MINUTES
  ) {
    return { ok: false, message: "durationMinutes must be a whole number from 5 to 60." };
  }

  return { ok: true, value: { businessId, reason, durationMinutes } };
}

module.exports = {
  ROLE_PERMISSIONS,
  resolvePlatformAdmin,
  hasPermission,
  boundedPageSize,
  isValidBusinessId,
  supportSessionId,
  parseSupportSessionRequest
};
