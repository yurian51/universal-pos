const test = require("node:test");
const assert = require("node:assert/strict");
const { __test } = require("./index");
const { buildPortalOverviewPayload } = require("./portal-core");

test("promo reservation endpoints require verified authentication", () => {
  assert.throws(() => __test.assertPromoAuth(null), /verified email/);
  assert.throws(() => __test.assertPromoAuth({ uid: "staff", token: { email_verified: false } }), /verified email/);
  assert.equal(__test.assertPromoAuth({ uid: "staff", token: { email_verified: true } }), "staff");
});

test("business discovery requires a verified caller", () => {
  assert.throws(() => __test.assertDiscoveryAuth(null), /verified email/);
  assert.throws(() => __test.assertDiscoveryAuth({ uid: "staff", token: { email_verified: false } }), /verified email/);
  assert.equal(__test.assertDiscoveryAuth({ uid: "staff", token: { email_verified: true } }), "staff");
});

test("business discovery returns only active memberships still present on their business", async () => {
  const uid = "staff";
  const ref = (id, parent = "businesses") => ({ id, parent: { path: parent } });
  const active = ref("active");
  const removed = ref("removed");
  const owner = ref("owner");
  const foreign = ref("foreign", "other");
  const member = (id, business) => ({ id, ref: { parent: { parent: business } } });
  const clauses = [];
  const query = {
    where(field, op, value) { clauses.push([field, op, value]); return this; },
    async get() { return { docs: [member(uid, active), member(uid, removed), member(uid, owner), member("someone-else", active), member(uid, foreign)] }; },
  };
  const firestore = {
    collectionGroup(name) { assert.equal(name, "members"); return query; },
    async getAll(...refs) {
      return refs.map((business) => ({
        id: business.id,
        exists: true,
        data: () => business.id === "active" ? { ownerId: "other", memberUids: [uid] }
          : business.id === "owner" ? { ownerId: uid, memberUids: [] }
          : { ownerId: "other", memberUids: [] },
      }));
    },
  };
  assert.deepEqual(await __test.listActiveBusinessIds(firestore, uid), ["active", "owner"]);
  assert.deepEqual(clauses, [["userId", "==", uid], ["isActive", "==", true]]);
});

test("business discovery checks live tenant membership in Firestore", { skip: !process.env.FIRESTORE_EMULATOR_HOST }, async () => {
  const { initializeApp, deleteApp } = require("firebase-admin/app");
  const { getFirestore } = require("firebase-admin/firestore");
  const app = initializeApp({ projectId: process.env.GCLOUD_PROJECT || "demo-no-project" }, "discovery-emulator-test");
  const db = getFirestore(app);
  const uid = "discovery_emulator_staff";
  const cases = [
    { id: "discovery_active", active: true, memberUids: [uid] },
    { id: "discovery_inactive", active: false, memberUids: [uid] },
    { id: "discovery_removed", active: true, memberUids: [] },
  ];
  try {
    for (const item of cases) {
      const business = db.collection("businesses").doc(item.id);
      await business.set({ ownerId: "owner", memberUids: item.memberUids });
      await business.collection("members").doc(uid).set({ userId: uid, isActive: item.active });
    }
    assert.deepEqual(await __test.listActiveBusinessIds(db, uid), ["discovery_active"]);
    await db.collection("businesses").doc("discovery_active").collection("members").doc(uid).update({ isActive: false });
    assert.deepEqual(await __test.listActiveBusinessIds(db, uid), []);
  } finally {
    for (const item of cases) {
      const business = db.collection("businesses").doc(item.id);
      await business.collection("members").doc(uid).delete();
      await business.delete();
    }
    await deleteApp(app);
  }
});

test("normalizes codes consistently for case-insensitive lookup", () => {
  assert.equal(__test.normalizeCode(" save5 "), "SAVE5");
  assert.equal(__test.findPromo({ promoCodes: [{ code: "Save5" }] }, "SAVE5").code, "Save5");
});

test("uses the business timezone when deriving the active promo date", () => {
  const instant = new Date("2026-12-01T01:00:00.000Z");
  assert.equal(__test.businessToday("America/Los_Angeles", instant), "2026-11-30");
});

test("promo windows are inclusive on their configured start and end dates", () => {
  const promo = { validFrom: "2026-12-01", validTo: "2026-12-01" };
  const business = { timezone: "UTC" };
  assert.doesNotThrow(() => __test.assertPromoWindow(promo, business, new Date("2026-12-01T12:00:00.000Z")));
  assert.throws(() => __test.assertPromoWindow(promo, business, new Date("2026-12-02T00:00:00.000Z")), /expired/);
  assert.throws(() => __test.assertPromoWindow({ validFrom: "2026-02-30" }, business), /YYYY-MM-DD/);
});

test("a client cannot change configured promo value or discount type", () => {
  assert.doesNotThrow(() => __test.assertDiscountMatchesPromo({ type: "PERCENT", value: 10 }, 0, 10));
  assert.throws(() => __test.assertDiscountMatchesPromo({ type: "PERCENT", value: 10 }, 0, 50), /terms changed/);
  assert.throws(() => __test.assertDiscountMatchesPromo({ type: "FIXED", value: 1000 }, 500, 0), /terms changed/);
});

test("promo usage limits default to uncapped only when absent or zero", () => {
  assert.equal(__test.getPromoMaxUses({}), 0);
  assert.equal(__test.getPromoMaxUses({ maxUses: 0 }), 0);
  assert.equal(__test.getPromoMaxUses({ maxUses: 5 }), 5);
});

test("invalid configured promo usage limits fail closed", () => {
  for (const maxUses of ["5", -1, 1.5, Number.MAX_SAFE_INTEGER + 1, null]) {
    assert.throws(() => __test.getPromoMaxUses({ maxUses }), /usage limit configuration is invalid/);
  }
});


test("platform admin legacy role is not elevated in tenant promo authorization", () => {
  assert.equal(__test.isElevatedTenantRole("PLATFORM_SUPER_ADMIN"), false);
  assert.equal(__test.isElevatedTenantRole("ORGANIZATION_OWNER"), true);
  assert.equal(__test.isElevatedTenantRole("BUSINESS_OWNER"), true);
  assert.equal(__test.isElevatedTenantRole("SUPER_ADMIN"), false);
  assert.equal(__test.isElevatedTenantRole("CASHIER"), false);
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
