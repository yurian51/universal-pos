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

module.exports = { ROLE_PERMISSIONS, resolvePlatformAdmin, hasPermission, boundedPageSize };
