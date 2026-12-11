"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { buildPortalOverviewPayload, sanitizeDeviceRecord } = require("./portal-core");

test("sanitizeDeviceRecord bounds fields and normalizes missing timestamps", () => {
  const rec = sanitizeDeviceRecord({
    id: "dev_9",
    deviceName: "  Register 1 ",
    revoked: false,
    appVersionCode: 12,
  });
  assert.equal(rec.deviceId, "dev_9");
  assert.equal(rec.deviceName, "Register 1");
  assert.equal(rec.revoked, false);
  assert.equal(rec.appVersionCode, 12);
  assert.equal(rec.lastSeenEpochMs, 0);
});

test("buildPortalOverviewPayload strips merchant secrets and projects active devices and verified release metadata", () => {
  const payload = buildPortalOverviewPayload(
    "uid_owner_1",
    [
      {
        id: "biz_1",
        name: "Altavox Stationery",
        ownerId: "uid_owner_1",
        currency: "TZS",
        subscriptionTier: "PRO",
        subscriptionStatus: "ACTIVE",
        mpesaConsumerSecret: "TOP_SECRET_MUST_NOT_LEAK",
        webhookSecret: "SECRET_2",
      },
    ],
    {
      biz_1: [
        { deviceId: "dev_1", deviceName: "Front Counter", revoked: false, appVersionCode: 42 },
        { deviceId: "dev_2", deviceName: "Old Tablet", revoked: true, appVersionCode: 30 },
      ],
    },
    {
      platform: "android",
      latestVersionCode: 42,
      latestVersionName: "1.1.40",
      downloadUrl: "https://github.com/yurian51/universal-pos/releases/latest",
      sha256Checksum: "F".repeat(64),
      signatureVerified: true,
    },
    new Date("2026-12-10T00:00:00.000Z")
  );

  assert.equal(payload.uid, "uid_owner_1");
  assert.equal(payload.portalUrl, "https://altavox.space/account");
  assert.equal(payload.businessCount, 1);
  assert.equal(payload.businesses[0].roleLabel, "OWNER");
  assert.equal(payload.businesses[0].activeDeviceCount, 1);
  assert.equal(payload.businesses[0].totalDeviceCount, 2);
  assert.equal("mpesaConsumerSecret" in payload.businesses[0], false);
  assert.equal("webhookSecret" in payload.businesses[0], false);
  assert.equal(payload.latestRelease.sha256Checksum, "f".repeat(64));
  assert.equal(payload.latestRelease.signatureVerified, true);
});
