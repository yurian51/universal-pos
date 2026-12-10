"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  ROLE_PERMISSIONS, resolvePlatformAdmin, hasPermission, boundedPageSize, supportSessionId, parseSupportSessionRequest
} = require("./platform-admin-core");

test("unprovisioned, unauthenticated and unverified users are denied", () => {
  assert.equal(resolvePlatformAdmin(null, {}).reason, "UNAUTHENTICATED");
  assert.equal(resolvePlatformAdmin({ uid: "u1", token: { email_verified: false } }, { active: true, role: "PLATFORM_OWNER" }).reason, "EMAIL_NOT_VERIFIED");
  assert.equal(resolvePlatformAdmin({ uid: "u1", token: { email_verified: true } }, null).reason, "STAFF_INACTIVE_OR_UNPROVISIONED");
  assert.equal(resolvePlatformAdmin({ uid: "u1", token: { email_verified: true } }, { active: false, role: "PLATFORM_OWNER" }).reason, "STAFF_INACTIVE_OR_UNPROVISIONED");
});

test("only known active platform roles receive server-defined permissions", () => {
  const context = resolvePlatformAdmin(
    { uid: "admin-1", token: { email_verified: true } },
    { active: true, role: "SUPPORT_AGENT", displayName: "Support" }
  );
  assert.equal(context.ok, true);
  assert.equal(hasPermission(context, "platform.support.manage"), true);
  assert.equal(hasPermission(context, "platform.billing.read"), false);
  assert.equal(resolvePlatformAdmin(
    { uid: "admin-2", token: { email_verified: true } },
    { active: true, role: "BUSINESS_OWNER" }
  ).reason, "INVALID_PLATFORM_ROLE");
});

test("client supplied permissions are ignored", () => {
  const context = resolvePlatformAdmin(
    { uid: "support-1", token: { email_verified: true } },
    { active: true, role: "SUPPORT_AGENT", permissions: ["platform.staff.manage", "*"] }
  );
  assert.equal(hasPermission(context, "platform.staff.manage"), false);
});

test("page size is bounded to prevent unbounded directory reads", () => {
  assert.equal(boundedPageSize(undefined), 25);
  assert.equal(boundedPageSize(10), 10);
  assert.equal(boundedPageSize(5000), 50);
  assert.equal(boundedPageSize(0), 1);
  assert.equal(boundedPageSize("50"), 25);
});

test("all declared roles have unique, non-empty permission sets", () => {
  for (const [role, permissions] of Object.entries(ROLE_PERMISSIONS)) {
    assert.ok(["PLATFORM_OWNER", "PLATFORM_ADMINISTRATOR", "SECURITY_ADMINISTRATOR", "FINANCE_ADMINISTRATOR", "TECHNICAL_OPERATOR", "SUPPORT_AGENT", "AUDITOR"].includes(role));
    assert.ok(permissions.length > 0);
    assert.equal(new Set(permissions).size, permissions.length);
  }
});

test("support session requests need a valid business, a real reason and a bounded duration", () => {
  const valid = parseSupportSessionRequest({ businessId: "biz_1", reason: "Investigating a sync failure" });
  assert.equal(valid.ok, true);
  assert.equal(valid.value.durationMinutes, 30);
  assert.equal(parseSupportSessionRequest({ businessId: "../biz", reason: "Investigating a sync failure" }).ok, false);
  assert.equal(parseSupportSessionRequest({ businessId: "biz_1", reason: "short" }).ok, false);
  assert.equal(parseSupportSessionRequest({ businessId: "biz_1", reason: "          " }).ok, false);
  assert.equal(parseSupportSessionRequest({ businessId: "biz_1", reason: "Investigating a sync failure", durationMinutes: 240 }).ok, false);
  assert.equal(parseSupportSessionRequest({ businessId: "biz_1", reason: "Investigating a sync failure", durationMinutes: 4.5 }).ok, false);
});

test("support session ids are derived from the admin and the business", () => {
  assert.equal(supportSessionId("admin-1", "biz_1"), "admin-1_biz_1");
});
