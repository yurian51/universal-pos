"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { PLAN_FEATURES, PLAN_LIMITS, parseIssueRequest, generateLicenseKey, hashLicenseKey, parseActivationRequest, addDays } = require("./license-service");

test("license issuance accepts only configured paid plans and bounded limits", () => {
  assert.deepEqual(parseIssueRequest({
    targetUid: "user_123", planId: "pro", durationDays: 365, maxDevices: 2, paymentReference: "MPESA-001",
  }), { targetUid: "user_123", planId: "PRO", durationDays: 365, maxDevices: 2, paymentReference: "MPESA-001" });
  assert.throws(() => parseIssueRequest({ targetUid: "u", planId: "FREE", durationDays: 30, maxDevices: 1, paymentReference: "x" }));
  assert.throws(() => parseIssueRequest({ targetUid: "u", planId: "PRO", durationDays: 0, maxDevices: 1, paymentReference: "x" }));
  assert.throws(() => parseIssueRequest({ targetUid: "u", planId: "PRO", durationDays: 30, maxDevices: 4, paymentReference: "x" }));
  assert.throws(() => parseIssueRequest({ targetUid: "u", planId: "PRO", durationDays: 30, maxDevices: 1, paymentReference: "x", paid: true }));
});

test("license keys are random-looking, normalized and stored by one-way hash", () => {
  const key = generateLicenseKey((size) => Buffer.alloc(size, 0xab));
  assert.match(key, /^UPOS-[A-F0-9]{10}-[A-F0-9]{10}-[A-F0-9]{10}$/);
  assert.equal(hashLicenseKey(key), hashLicenseKey(key.toLowerCase()));
  assert.notEqual(hashLicenseKey(key), key);
  assert.throws(() => hashLicenseKey("not-a-license"));
});

test("activation accepts a bounded opaque device identifier", () => {
  const key = generateLicenseKey();
  assert.deepEqual(parseActivationRequest({ licenseKey: key, deviceId: "device_install_123456", deviceName: "Office tablet" }), {
    keyHash: hashLicenseKey(key), deviceId: "device_install_123456", deviceName: "Office tablet",
  });
  assert.throws(() => parseActivationRequest({ licenseKey: key, deviceId: "short" }));
  assert.throws(() => parseActivationRequest({ licenseKey: key, deviceId: "device_install_123456", isPaid: true }));
});

test("feature definitions and subscription expiry use stable UTC milliseconds", () => {
  assert.ok(PLAN_FEATURES.PRO.includes("ADVANCED_REPORTS"));
  assert.ok(!PLAN_FEATURES.FREE.includes("MULTI_BRANCH"));\n  assert.equal(PLAN_LIMITS.FREE.devices, 1);\n  assert.equal(PLAN_LIMITS.PRO.devices, 3);\n  assert.equal(PLAN_LIMITS.ENTERPRISE.devices, 20);\n  assert.equal(PLAN_LIMITS.ENTERPRISE.products, null);
  assert.equal(addDays(new Date("2026-01-01T00:00:00.000Z"), 30).toISOString(), "2026-01-31T00:00:00.000Z");
});
