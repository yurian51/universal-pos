const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const assert = require("node:assert/strict");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const nowTs = () => new Date(Date.now() - 1000);

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_123";
const BOB_UID = "bob_rival_456";
const CASHIER_UID = "carol_cashier_789";
const STAFF_MANAGER_UID = "dave_staff_manager_321";
const STAFF_TARGET_UID = "erin_staff_654";
const DM_MANAGER_UID = "dm_manager_321";
const NO_CHAT_UID = "no_chat_staff_654";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function verifiedAuthContext(uid) {
  return testEnv.authenticatedContext(uid, {
    email_verified: true,
    firebase: { sign_in_provider: "password" },
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function seedBusiness(bizId = "biz_1", members = [ALICE_UID]) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc(bizId).set({
      name: "Karibu Mart",
      businessType: "Supermarket",
      country: "Tanzania",
      currency: "TZS",
      timezone: "Africa/Dar_es_Salaam",
      taxRateBps: 1800,
      ownerId: ALICE_UID,
      memberUids: members,
      createdAt: new Date(),
      updatedAt: new Date(),
    });
    if (members.includes(CASHIER_UID)) {
      await db
        .collection("businesses")
        .doc(bizId)
        .collection("members")
        .doc(CASHIER_UID)
        .set({
          businessId: bizId,
          ownerId: ALICE_UID,
          memberUids: members,
          userId: CASHIER_UID,
          displayName: "Carol Cashier",
          email: "carol@karibu.co.tz",
          role: "CASHIER",
          branchId: "br_1",
          permissions: ["VIEW_SALES", "CREATE_SALES"],
          isActive: true,
          createdAt: new Date(),
          updatedAt: new Date(),
        });
    }
  });
}

function qhseEventData(reporterUid, memberUids) {
  return {
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids,
    branchId: "br_1",
    worksiteName: "Warehouse loading bay",
    eventType: "NEAR_MISS",
    severity: "HIGH",
    title: "Unsecured ladder",
    description: "A ladder was left unsecured near the loading area.",
    status: "OPEN",
    correctiveAction: "Secure the ladder and inspect storage points.",
    dueDateIso: "2026-12-15",
    resolutionNote: "",
    reportedByUid: reporterUid,
    reportedByName: reporterUid === ALICE_UID ? "Alice Owner" : "Carol Cashier",
    assignedToUid: "",
    assignedToName: "",
    updatedByUid: reporterUid,
    updatedByName: reporterUid === ALICE_UID ? "Alice Owner" : "Carol Cashier",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  };
}

test("QHSE reporters can submit and read their own reports while only managers resolve actions", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore()
      .collection("businesses")
      .doc("biz_1")
      .collection("members")
      .doc(CASHIER_UID)
      .update({ permissions: ["VIEW_SALES", "CREATE_SALES"] });
  });

  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const reporterDb = verifiedAuthContext(CASHIER_UID).firestore();
  const qhseCollection = (db) => db.collection("businesses").doc("biz_1").collection("qhse_events");
  const reporterEvent = qhseCollection(reporterDb).doc("qhse_reporter_1");
  const ownerEvent = qhseCollection(ownerDb).doc("qhse_owner_1");

  await assertFails(reporterEvent.set(qhseEventData(CASHIER_UID, [ALICE_UID, CASHIER_UID])));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore()
      .collection("businesses")
      .doc("biz_1")
      .collection("members")
      .doc(CASHIER_UID)
      .update({ permissions: ["VIEW_SALES", "CREATE_SALES", "REPORT_QHSE"] });
  });
  await assertSucceeds(reporterEvent.set(qhseEventData(CASHIER_UID, [ALICE_UID, CASHIER_UID])));
  await assertSucceeds(ownerEvent.set(qhseEventData(ALICE_UID, [ALICE_UID, CASHIER_UID])));

  const reporterResults = await assertSucceeds(
    qhseCollection(reporterDb).where("reportedByUid", "==", CASHIER_UID).get()
  );
  assert.equal(reporterResults.size, 1);
  await assertFails(qhseCollection(reporterDb).get());
  await assertFails(qhseCollection(reporterDb).doc("qhse_owner_1").get());
  await assertFails(reporterEvent.update({
    status: "IN_PROGRESS",
    assignedToUid: CASHIER_UID,
    assignedToName: "Carol Cashier",
    updatedByUid: CASHIER_UID,
    updatedByName: "Carol Cashier",
    updatedAt: nowTs(),
  }));

  await assertFails(ownerEvent.update({
    status: "RESOLVED",
    assignedToUid: ALICE_UID,
    assignedToName: "Alice Owner",
    resolutionNote: "Resolved before investigation",
    updatedByUid: ALICE_UID,
    updatedByName: "Alice Owner",
    updatedAt: nowTs(),
  }));
  await assertSucceeds(ownerEvent.update({
    status: "IN_PROGRESS",
    assignedToUid: ALICE_UID,
    assignedToName: "Alice Owner",
    updatedByUid: ALICE_UID,
    updatedByName: "Alice Owner",
    updatedAt: nowTs(),
  }));
  await assertSucceeds(ownerEvent.update({
    status: "RESOLVED",
    resolutionNote: "Barrier secured and verified.",
    updatedByUid: ALICE_UID,
    updatedByName: "Alice Owner",
    updatedAt: nowTs(),
  }));
  await assertFails(reporterEvent.delete());
  await assertSucceeds(ownerEvent.delete());
});

test("tenant reads and writes require current active membership even with stale document ACLs", async () => {
  const members = [ALICE_UID, CASHIER_UID];
  await seedBusiness("biz_1", members);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const biz = ctx.firestore().collection("businesses").doc("biz_1");
    for (const collection of ["products", "sales", "payments", "refunds", "stocktakes", "service_orders", "expenses", "journal_entries"]) {
      await biz.collection(collection).doc("historical").set({
        businessId: "biz_1", ownerId: ALICE_UID, memberUids: members,
        stockQty: 10, createdAt: nowTs(), updatedAt: nowTs(),
      });
    }
  });

  const cashier = verifiedAuthContext(CASHIER_UID).firestore().collection("businesses").doc("biz_1");
  const owner = verifiedAuthContext(ALICE_UID).firestore().collection("businesses").doc("biz_1");
  const rival = verifiedAuthContext(BOB_UID).firestore().collection("businesses").doc("biz_1");
  const operational = ["products", "sales", "payments", "refunds", "stocktakes", "service_orders"];
  const query = (biz, collection, uid) => biz.collection(collection).where("memberUids", "array-contains", uid).get();

  await assertSucceeds(cashier.get());
  for (const collection of operational) {
    await assertSucceeds(cashier.collection(collection).doc("historical").get());
    await assertSucceeds(query(cashier, collection, CASHIER_UID));
    await assertFails(rival.collection(collection).doc("historical").get());
    await assertFails(query(rival, collection, BOB_UID));
  }
  await assertSucceeds(cashier.collection("products").doc("historical").update({ stockQty: 9, updatedAt: nowTs() }));
  for (const collection of ["expenses", "journal_entries"]) {
    await assertFails(cashier.collection(collection).doc("historical").get());
    await assertFails(query(cashier, collection, CASHIER_UID));
    await assertSucceeds(owner.collection(collection).doc("historical").get());
    await assertSucceeds(query(owner, collection, ALICE_UID));
  }

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID)
      .update({ permissions: ["VIEW_SALES", "CREATE_SALES", "ACCESS_FINANCIALS"] });
  });
  for (const collection of ["expenses", "journal_entries"]) {
    await assertSucceeds(cashier.collection(collection).doc("historical").get());
    await assertSucceeds(query(cashier, collection, CASHIER_UID));
  }

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID)
      .update({ isActive: false });
  });
  await assertFails(cashier.get());
  await assertFails(cashier.collection("products").doc("historical").update({ stockQty: 8, updatedAt: nowTs() }));
  for (const collection of [...operational, "expenses", "journal_entries"]) {
    await assertFails(cashier.collection(collection).doc("historical").get());
    await assertFails(query(cashier, collection, CASHIER_UID));
    await assertSucceeds(owner.collection(collection).doc("historical").get());
  }

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID).delete();
  });
  await assertFails(cashier.collection("sales").doc("historical").get());
  await assertFails(query(cashier, "sales", CASHIER_UID));
});

test("removal from the business immediately revokes access even if the member record is still active", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const biz = ctx.firestore().collection("businesses").doc("biz_1");
    await biz.collection("sales").doc("historical").set({
      businessId: "biz_1", ownerId: ALICE_UID, memberUids: [ALICE_UID, CASHIER_UID],
    });
    await biz.update({ memberUids: [ALICE_UID] });
  });
  const biz = verifiedAuthContext(CASHIER_UID).firestore().collection("businesses").doc("biz_1");
  await assertFails(biz.collection("sales").doc("historical").get());
  await assertFails(biz.collection("sales").where("memberUids", "array-contains", CASHIER_UID).get());
});

test("business discovery only exposes owned businesses and the caller's active memberships", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const first = db.collection("businesses").doc("biz_1");
    const second = db.collection("businesses").doc("biz_2");
    const firstBusiness = (await first.get()).data();
    const firstMember = (await first.collection("members").doc(CASHIER_UID).get()).data();
    await second.set({ ...firstBusiness, ownerId: BOB_UID, memberUids: [BOB_UID, CASHIER_UID] });
    await second.collection("members").doc(CASHIER_UID).set({
      ...firstMember, businessId: "biz_2", ownerId: BOB_UID, memberUids: [BOB_UID, CASHIER_UID],
    });
  });
  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const rivalDb = verifiedAuthContext(BOB_UID).firestore();
  const owned = (db, uid) => db.collection("businesses").where("ownerId", "==", uid).get();
  const oldList = (db, uid) => db.collection("businesses").where("memberUids", "array-contains", uid).get();
  const memberships = (db, uid) => db.collectionGroup("members")
    .where("userId", "==", uid).where("isActive", "==", true).get();
  const biz = cashierDb.collection("businesses").doc("biz_1");

  assert.equal((await assertSucceeds(owned(ownerDb, ALICE_UID))).size, 1);
  assert.equal((await assertSucceeds(owned(cashierDb, CASHIER_UID))).size, 0);
  await assertFails(memberships(cashierDb, CASHIER_UID));
  const discovery = cashierDb.collection("users").doc(CASHIER_UID).collection("business_discovery");
  await assertSucceeds(discovery.doc("biz_1").set({ businessId: "biz_1" }));
  await assertSucceeds(discovery.get());
  await assertFails(discovery.doc("biz_2").set({ businessId: "biz_2", secret: "forbidden" }));
  await assertFails(rivalDb.collection("users").doc(CASHIER_UID).collection("business_discovery").get());
  await assertSucceeds(biz.get());
  await assertSucceeds(cashierDb.collection("businesses").doc("biz_2").get());
  await assertFails(oldList(cashierDb, CASHIER_UID));
  await assertFails(cashierDb.collection("businesses").get());
  await assertFails(rivalDb.collectionGroup("members").where("userId", "==", CASHIER_UID).where("isActive", "==", true).get());
  await assertFails(cashierDb.collectionGroup("members").where("userId", "==", CASHIER_UID).get());

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID)
      .update({ isActive: false });
  });
  await assertFails(memberships(cashierDb, CASHIER_UID));
  await assertSucceeds(discovery.doc("biz_1").get());
  await assertFails(biz.get());
  await assertSucceeds(cashierDb.collection("businesses").doc("biz_2").get());
  await assertFails(oldList(cashierDb, CASHIER_UID));
  assert.equal((await assertSucceeds(owned(ownerDb, ALICE_UID))).size, 1);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const ref = ctx.firestore().collection("businesses").doc("biz_1");
    await ref.collection("members").doc(CASHIER_UID).update({ isActive: true });
    await ref.update({ memberUids: [ALICE_UID] });
  });
  await assertFails(memberships(cashierDb, CASHIER_UID));
  await assertFails(biz.get());
  await assertSucceeds(cashierDb.collection("businesses").doc("biz_2").get());
  await assertFails(oldList(cashierDb, CASHIER_UID));
});

// 1. Unauthenticated access rejection
test("Unauthenticated user cannot read or write businesses, products, or sales", async () => {
  await seedBusiness();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("businesses").get());
  await assertFails(unauthDb.collection("businesses").doc("biz_1").get());
  await assertFails(
    unauthDb.collection("businesses").doc("biz_1").collection("products").get()
  );
  await assertFails(
    unauthDb.collection("businesses").doc("biz_1").collection("sales").get()
  );
});

test("Unverified email accounts cannot access Firestore", async () => {
  await seedBusiness();
  const unverifiedDb = testEnv.authenticatedContext(ALICE_UID, {
    email_verified: false,
    firebase: { sign_in_provider: "password" },
  }).firestore();

  await assertFails(unverifiedDb.collection("businesses").doc("biz_1").get());
  await assertFails(
    unverifiedDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Owner",
      email: "alice@karibu.co.tz",
      language: "en",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});

// 2. PII user profile isolation
test("User profile can only be read/written by owner and never listed", async () => {
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Owner",
      email: "alice@karibu.co.tz",
      language: "en",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      photoPath: `users/${ALICE_UID}/profile/avatar-test_123.jpg`,
      updatedAt: nowTs(),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      photoPath: `users/${BOB_UID}/profile/avatar-test_123.jpg`,
      updatedAt: nowTs(),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
});

// 3. Business creation & ownership spoofing defense
test("Business owner can create business; spoofing another ownerId fails", async () => {
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set({
      name: "Mlimani Retail",
      businessType: "Retail",
      country: "Tanzania",
      currency: "TZS",
      timezone: "Africa/Dar_es_Salaam",
      taxRateBps: 1800,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Bob tries to create a business pretending Alice is owner
  await assertFails(
    bobDb.collection("businesses").doc("biz_spoof").set({
      name: "Spoof Shop",
      businessType: "Retail",
      country: "Tanzania",
      currency: "TZS",
      timezone: "Africa/Dar_es_Salaam",
      taxRateBps: 1800,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});

// 4. Cross-business / cross-user isolation & Query Enforcer
test("Rival user cannot query or read another business's products or sales", async () => {
  await seedBusiness("biz_1", [ALICE_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("businesses")
      .doc("biz_1")
      .collection("products")
      .doc("prod_1")
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID],
        branchId: "branch_main",
        name: "Kilimanjaro Water 1L",
        sku: "KW-1000",
        category: "Beverages",
        unit: "Bottle",
        purchasePriceMinor: 500,
        sellingPriceMinor: 1000,
        wholesalePriceMinor: 800,
        taxRateBps: 1800,
        stockQty: 100,
        minStockLevel: 10,
        isActive: true,
        createdAt: new Date(),
        updatedAt: new Date(),
      });
  });

  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();

  // Aligned query succeeds for Alice
  await assertSucceeds(
    aliceDb
      .collection("businesses")
      .doc("biz_1")
      .collection("products")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Unfiltered query fails even for Alice (Rules are not filters)
  await assertFails(
    aliceDb.collection("businesses").doc("biz_1").collection("products").get()
  );

  // Rival Bob fails unfiltered query, query for Alice's UID, and direct doc get
  await assertFails(
    bobDb
      .collection("businesses")
      .doc("biz_1")
      .collection("products")
      .get()
  );
  await assertFails(
    bobDb
      .collection("businesses")
      .doc("biz_1")
      .collection("products")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    bobDb
      .collection("businesses")
      .doc("biz_1")
      .collection("products")
      .doc("prod_1")
      .get()
  );
});

// 5. Product tax, HSN and MRP configuration validation
test("Owner can create and update a product with fixed tax, HSN code and MRP", async () => {
  await seedBusiness();
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const productRef = aliceDb
    .collection("businesses")
    .doc("biz_1")
    .collection("products")
    .doc("fixed_tax_product");

  await assertSucceeds(productRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    branchId: "branch_main",
    warehouseId: "",
    name: "Beverage with fixed levy",
    sku: "FIX-500",
    barcode: "620000000500",
    hsnCode: "2202.10",
    mrpMinor: 12000,
    category: "Beverages",
    brand: "Karibu",
    variantName: "",
    size: "",
    color: "",
    weightOrMeasure: "",
    unit: "Bottle",
    purchasePriceMinor: 4000,
    sellingPriceMinor: 10000,
    wholesalePriceMinor: 8000,
    taxRateBps: 1800,
    taxCalculationType: "FIXED_AMOUNT",
    fixedTaxMinorPerUnit: 500,
    stockQty: 8,
    minStockLevel: 2,
    damagedQty: 0,
    expiredQty: 0,
    batchNumber: "",
    serialNumber: "",
    warrantyMonths: 0,
    expiryDateIso: "",
    requiresPrescription: false,
    manufacturer: "",
    registrationRef: "",
    isQuarantined: false,
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  await assertSucceeds(productRef.update({
    hsnCode: "2202.90",
    mrpMinor: 12500,
    taxCalculationType: "PERCENTAGE",
    fixedTaxMinorPerUnit: 0,
    updatedAt: nowTs(),
  }));
});

// 6. Privilege escalation guard on members
test("Non-owner staff cannot self-assign or escalate role in members collection", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();

  await assertFails(
    cashierDb
      .collection("businesses")
      .doc("biz_1")
      .collection("members")
      .doc(CASHIER_UID)
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID, CASHIER_UID],
        userId: CASHIER_UID,
        displayName: "Carol",
        role: "SUPER_ADMIN",
        permissions: ["MANAGE_EMPLOYEES"],
        isActive: true,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );
});

test("Employee managers cannot self-escalate or grant permissions they do not hold", async () => {
  const memberUids = [ALICE_UID, STAFF_MANAGER_UID, STAFF_TARGET_UID];
  await seedBusiness("biz_1", memberUids);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const members = ctx.firestore().collection("businesses").doc("biz_1").collection("members");
    const timestamps = { createdAt: nowTs(), updatedAt: nowTs() };
    await members.doc(STAFF_MANAGER_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids,
      userId: STAFF_MANAGER_UID,
      displayName: "Dave Manager",
      email: "dave@karibu.co.tz",
      role: "MANAGER",
      branchId: "br_1",
      permissions: ["MANAGE_EMPLOYEES", "VIEW_SALES"],
      isActive: true,
      ...timestamps,
    });
    await members.doc(STAFF_TARGET_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids,
      userId: STAFF_TARGET_UID,
      displayName: "Erin Staff",
      email: "erin@karibu.co.tz",
      role: "CASHIER",
      branchId: "br_1",
      permissions: ["VIEW_SALES"],
      isActive: true,
      ...timestamps,
    });
  });

  const managerDb = verifiedAuthContext(STAFF_MANAGER_UID).firestore();
  const members = managerDb.collection("businesses").doc("biz_1").collection("members");
  await assertFails(
    members.doc(STAFF_MANAGER_UID).update({
      permissions: ["MANAGE_EMPLOYEES", "ACCESS_FINANCIALS", "PROCESS_REFUNDS"],
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    members.doc(STAFF_MANAGER_UID).update({
      displayName: "Dave Updated",
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    members.doc(STAFF_MANAGER_UID).update({
      role: "FINANCE_MANAGER",
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    members.doc(STAFF_TARGET_UID).update({
      permissions: ["VIEW_SALES", "ACCESS_FINANCIALS"],
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    members.doc(STAFF_TARGET_UID).update({
      displayName: "Erin Updated",
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    members.doc("allowed_new_staff").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [...memberUids, "allowed_new_staff"],
      userId: "allowed_new_staff",
      displayName: "New Cashier",
      email: "new@karibu.co.tz",
      role: "CASHIER",
      branchId: "br_1",
      permissions: ["VIEW_SALES"],
      isActive: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    members.doc("unauthorized_finance_staff").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [...memberUids, "unauthorized_finance_staff"],
      userId: "unauthorized_finance_staff",
      displayName: "Finance Staff",
      email: "finance@karibu.co.tz",
      role: "CASHIER",
      branchId: "br_1",
      permissions: ["ACCESS_FINANCIALS"],
      isActive: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    members.doc("empty_default_role").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [...memberUids, "empty_default_role"],
      userId: "empty_default_role",
      displayName: "Empty Role",
      email: "empty@karibu.co.tz",
      role: "MANAGER",
      branchId: "br_1",
      permissions: [],
      isActive: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});

// 7. Financial Integrity: Completed sales cannot be deleted or tampered with, only refunded by authorized role
test("Completed sale cannot be deleted or edited arbitrarily, and refund requires PROCESS_REFUNDS permission", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();

  const cashierSaleRef = cashierDb
    .collection("businesses")
    .doc("biz_1")
    .collection("sales")
    .doc("sale_001");
  const ownerSaleRef = aliceDb
    .collection("businesses")
    .doc("biz_1")
    .collection("sales")
    .doc("sale_001");

  await assertSucceeds(
    cashierSaleRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      receiptNumber: "RCP-2026-0001",
      idempotencyKey: "idem_001",
      branchId: "branch_main",
      cashierUid: CASHIER_UID,
      cashierName: "Carol",
      status: "COMPLETED",
      subtotalMinor: 10000,
      discountMinor: 0,
      taxMinor: 1800,
      totalMinor: 11800,
      paidMinor: 11800,
      balanceMinor: 0,
      refundedMinor: 0,
      costOfGoodsMinor: 7000,
      paymentSummary: "CASH",
      syncStatus: "SYNCHRONIZED",
      items: [{ productId: "prod_1", name: "Item", qty: 1, unitPriceMinor: 10000 }],
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Silent deletion forbidden
  await assertFails(cashierSaleRef.delete());
  await assertFails(ownerSaleRef.delete());

  // Arbitrary total tampering forbidden
  await assertFails(
    cashierSaleRef.update({
      totalMinor: 100,
      updatedAt: nowTs(),
    })
  );

  // Cashier without PROCESS_REFUNDS permission cannot refund sale
  await assertFails(
    cashierSaleRef.update({
      status: "REFUNDED",
      refundedMinor: 11800,
      updatedAt: nowTs(),
    })
  );

  await assertFails(ownerSaleRef.update({ status: "REFUNDED", refundedMinor: -1, updatedAt: nowTs() }));
  await assertFails(ownerSaleRef.update({ status: "REFUNDED", refundedMinor: 11800, notes: "x".repeat(301), updatedAt: nowTs() }));

  // Refunds and the corresponding sale update must be committed together.
  const refundRef = aliceDb.collection("businesses").doc("biz_1").collection("refunds").doc("refund_001");
  const refund = {
    businessId: "biz_1", ownerId: ALICE_UID, memberUids: [ALICE_UID, CASHIER_UID],
    saleId: "sale_001", receiptNumber: "RCP-2026-0001", branchId: "branch_main",
    processedByUid: ALICE_UID, reason: "Customer return", amountMinor: 11800,
    isExchange: false, cumulativeReturnedItems: [], createdAt: nowTs(),
  };
  await assertFails(refundRef.set(refund));
  await assertFails(ownerSaleRef.update({ status: "REFUNDED", refundedMinor: 11800, lastRefundId: "refund_001", updatedAt: nowTs() }));
  const badBatch = aliceDb.batch();
  badBatch.set(refundRef, { ...refund, amountMinor: 11799 });
  badBatch.update(ownerSaleRef, { status: "REFUNDED", refundedMinor: 11800, lastRefundId: "refund_001", updatedAt: nowTs() });
  await assertFails(badBatch.commit());
  const invalidReturnHistoryBatch = aliceDb.batch();
  invalidReturnHistoryBatch.set(refundRef, { ...refund, cumulativeReturnedItems: "invalid" });
  invalidReturnHistoryBatch.update(ownerSaleRef, { status: "REFUNDED", refundedMinor: 11800, lastRefundId: "refund_001", updatedAt: nowTs() });
  await assertFails(invalidReturnHistoryBatch.commit());
  const batch = aliceDb.batch();
  batch.set(refundRef, refund);
  batch.update(ownerSaleRef, { status: "REFUNDED", refundedMinor: 11800, lastRefundId: "refund_001", updatedAt: nowTs() });
  await assertSucceeds(batch.commit());

  // Terminal state lock: once REFUNDED, cannot update again
  await assertFails(
    ownerSaleRef.update({
      status: "COMPLETED",
      refundedMinor: 0,
      updatedAt: nowTs(),
    })
  );
});

test("Sales permissions reject hidden discounts, unauthorized reads and held-sale completion", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const db = verifiedAuthContext(CASHIER_UID).firestore();
  const business = db.collection("businesses").doc("biz_1");
  const sale = {
    businessId: "biz_1", ownerId: ALICE_UID, memberUids: [ALICE_UID, CASHIER_UID],
    receiptNumber: "RCP-TEST", idempotencyKey: "idem_test", branchId: "br_1",
    cashierUid: CASHIER_UID, cashierName: "Carol", status: "COMPLETED",
    subtotalMinor: 10000, discountMinor: 1000, taxMinor: 0, totalMinor: 9000,
    paidMinor: 9000, balanceMinor: 0, refundedMinor: 0, costOfGoodsMinor: 5000,
    paymentSummary: "CASH", syncStatus: "SYNCHRONIZED",
    items: [{ productId: "prod_1", name: "Item", qty: 1, unitPriceMinor: 10000 }],
    createdAt: nowTs(), updatedAt: nowTs(),
  };
  await assertFails(business.collection("sales").doc("discounted").set(sale));
  const held = business.collection("sales").doc("held");
  await assertSucceeds(held.set({ ...sale, status: "HELD", discountMinor: 0 }));
  await assertFails(held.update({ status: "COMPLETED", updatedAt: nowTs() }));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID)
      .update({ permissions: ["CREATE_SALES"] });
  });
  await assertFails(held.get());
  await assertFails(business.collection("sales").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertFails(business.collection("payments").doc("any").get());
  await assertFails(business.collection("refunds").doc("any").get());
});

test("Promo-coded sales require a server-created reservation tied to the cashier", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID)
      .update({ permissions: ["VIEW_SALES", "CREATE_SALES", "APPLY_DISCOUNTS"] });
  });
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const saleRef = cashierDb.collection("businesses").doc("biz_1").collection("sales").doc("sale_promo_001");
  const saleData = {
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    receiptNumber: "RCP-PROMO-001",
    idempotencyKey: "idem_promo_001",
    branchId: "branch_main",
    cashierUid: CASHIER_UID,
    cashierName: "Carol",
    status: "COMPLETED",
    subtotalMinor: 10000,
    discountMinor: 500,
    taxMinor: 1710,
    totalMinor: 11210,
    paidMinor: 11210,
    balanceMinor: 0,
    refundedMinor: 0,
    costOfGoodsMinor: 7000,
    paymentSummary: "CASH",
    syncStatus: "SYNCHRONIZED",
    promoCode: "SAVE5",
    discountSource: "PROMO",
    items: [{ productId: "prod_1", name: "Item", qty: 1, unitPriceMinor: 10000 }],
    createdAt: nowTs(),
    updatedAt: nowTs(),
  };
  await assertFails(saleRef.set(saleData));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("promo_redemptions")
      .doc("sale_promo_001").set({
        businessId: "biz_1",
        saleId: "sale_promo_001",
        uid: CASHIER_UID,
        promoCode: "SAVE5",
        maxUses: 5,
        createdAt: nowTs(),
        expiresAt: new Date(Date.now() - 60_000),
      });
  });
  await assertFails(saleRef.set(saleData));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("promo_redemptions")
      .doc("sale_promo_001").update({ expiresAt: new Date(Date.now() + 60_000) });
  });
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID)
      .update({ permissions: ["VIEW_SALES", "CREATE_SALES"] });
  });
  await assertFails(saleRef.set(saleData));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID)
      .update({ permissions: ["VIEW_SALES", "CREATE_SALES", "APPLY_DISCOUNTS"] });
  });
  await assertSucceeds(saleRef.set(saleData));

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("promo_redemptions")
      .doc("sale_promo_full").set({
        businessId: "biz_1", saleId: "sale_promo_full", uid: CASHIER_UID,
        promoCode: "SAVE5", expiresAt: new Date(Date.now() + 60_000),
      });
  });
  await assertSucceeds(cashierDb.collection("businesses").doc("biz_1").collection("sales").doc("sale_promo_full").set({
    ...saleData,
    receiptNumber: "RCP-PROMO-FULL",
    idempotencyKey: "idem_promo_full",
    customerId: "cust_1", customerName: "Customer", customerPhone: "12345", repeatVisitCouponCode: "",
    dueAmountMinor: 0, notes: "", prescriptionRef: "", tableName: "", invoicePrefix: "",
    dueDateIso: "", transactionTimeLabel: "", taxEnabled: true, additionalChargeLabel: "",
    additionalChargeMinor: 0, roundOffMinor: 0, discountAppliedBy: "Carol",
    voidReason: "", voidedByUid: "", voidedByName: "",
  }));
});

// 8. Immutable ledger collections (audit_logs, stock_movements, refunds)
test("Audit logs and stock movements are append-only and reject updates/deletes", async () => {
  await seedBusiness("biz_1", [ALICE_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const logRef = aliceDb
    .collection("businesses")
    .doc("biz_1")
    .collection("audit_logs")
    .doc("log_1");

  await assertSucceeds(
    logRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      actorUid: ALICE_UID,
      actorName: "Alice",
      actorRole: "BUSINESS_OWNER",
      action: "CREATE_SALE",
      entityType: "SALE",
      entityId: "sale_001",
      details: "Completed sale RCP-2026-0001",
      createdAt: nowTs(),
    })
  );

  await assertFails(logRef.update({ details: "Tampered" }));
  await assertFails(logRef.delete());
});

// 9. Negative stock & ID poisoning guards
test("Negative stock and oversized invalid document IDs are rejected", async () => {
  await seedBusiness("biz_1", [ALICE_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();

  await assertFails(
    aliceDb
      .collection("businesses")
      .doc("biz_1")
      .collection("products")
      .doc("prod_neg")
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID],
        branchId: "branch_main",
        name: "Bad Stock",
        sku: "NEG-1",
        category: "General",
        unit: "Pcs",
        purchasePriceMinor: 100,
        sellingPriceMinor: 200,
        wholesalePriceMinor: 150,
        taxRateBps: 1800,
        stockQty: -5,
        minStockLevel: 1,
        isActive: true,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );

  const badId = "bad_id_" + "x".repeat(140);
  await assertFails(
    aliceDb
      .collection("businesses")
      .doc("biz_1")
      .collection("branches")
      .doc(badId)
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID],
        name: "Bad Branch",
        code: "BAD",
        isMain: false,
        isActive: true,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );
});

// 10. Workspace bootstrap (business created first, then branch + warehouse + member + audit_log)
test("Workspace owner can bootstrap business, branch, warehouse, member, and audit_log", async () => {
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const bizRef = aliceDb.collection("businesses").doc("biz_boot_1");
  await assertSucceeds(bizRef.set({
    name: "Alice Enterprise",
    businessType: "Retail",
    country: "Tanzania",
    currency: "TZS",
    timezone: "Africa/Dar_es_Salaam",
    taxRateBps: 1800,
    tinNumber: "",
    vatNumber: "",
    address: "Dar es Salaam, Tanzania",
    phone: "",
    receiptFooter: "Thank you for shopping with us! Karibu tena.",
    printerWidthMm: 80,
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  const batch = aliceDb.batch();
  batch.set(bizRef.collection("branches").doc("br_1"), {
    businessId: "biz_boot_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    name: "Headquarters Branch",
    code: "HQ-01",
    address: "Dar es Salaam",
    phone: "",
    managerName: "Alice",
    isMain: true,
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  });
  await assertSucceeds(batch.commit());
  await assertSucceeds(bizRef.collection("products").doc("non_existent_prd").get());
  await assertSucceeds(bizRef.collection("sales").doc("non_existent_sale").get());
});

// 11. Double-Entry General Ledger invariants & immutability
test("Balanced journal entries succeed and are immutable; unbalanced journal entries fail", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const journalRef = aliceDb
    .collection("businesses")
    .doc("biz_1")
    .collection("journal_entries")
    .doc("jrn_valid_1");

  await assertSucceeds(
    journalRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      branchId: "br_1",
      entryNumber: "JRN-S-0001",
      sourceType: "SALE",
      sourceId: "sale_1",
      description: "POS Sale RCP-0001",
      totalDebitMinor: 11800,
      totalCreditMinor: 11800,
      lines: [
        { accountCode: "1010", accountName: "Cash", debitMinor: 11800, creditMinor: 0 },
        { accountCode: "4000", accountName: "Sales Revenue", debitMinor: 0, creditMinor: 10000 },
        { accountCode: "2100", accountName: "Output VAT", debitMinor: 0, creditMinor: 1800 },
      ],
      createdByUid: ALICE_UID,
      createdAt: nowTs(),
    })
  );

  // Immutable ledger: cannot update or delete journal entries
  await assertFails(journalRef.update({ totalDebitMinor: 12000 }));
  await assertFails(journalRef.delete());

  // Unbalanced entry must be rejected by Firestore rules
  await assertFails(
    aliceDb
      .collection("businesses")
      .doc("biz_1")
      .collection("journal_entries")
      .doc("jrn_unbalanced")
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID],
        branchId: "br_1",
        entryNumber: "JRN-BAD",
        sourceType: "ADJUSTMENT",
        sourceId: "adj_1",
        description: "Unbalanced debit vs credit",
        totalDebitMinor: 5000,
        totalCreditMinor: 4500,
        lines: [
          { accountCode: "1010", accountName: "Cash", debitMinor: 5000, creditMinor: 0 },
          { accountCode: "4000", accountName: "Sales", debitMinor: 0, creditMinor: 4500 },
        ],
        createdByUid: ALICE_UID,
        createdAt: nowTs(),
      })
  );
});

// 12. Enterprise roles, restaurant dining tables, and quotation -> completed sale workflow
test("Enterprise RBAC roles, dining tables, and quotation conversion pass rules", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("businesses")
      .doc("biz_1")
      .collection("members")
      .doc("fin_user_1")
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID, CASHIER_UID],
        userId: "fin_user_1",
        displayName: "Neema Finance",
        email: "neema@karibu.co.tz",
        role: "FINANCE_MANAGER",
        branchId: "br_1",
        permissions: ["VIEW_SALES", "VIEW_REPORTS", "ACCESS_FINANCIALS", "MANAGE_ACCOUNTING"],
        isActive: true,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );

  await assertSucceeds(
    cashierDb
      .collection("businesses")
      .doc("biz_1")
      .collection("tables")
      .doc("tbl_1")
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID, CASHIER_UID],
        branchId: "br_1",
        name: "Table 01",
        seats: 4,
        status: "OCCUPIED",
        activeOrderSummary: "2x Nyama Choma",
        waiterName: "Carol",
        kitchenStatus: "PREPARING",
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );

  const quoteRef = cashierDb
    .collection("businesses")
    .doc("biz_1")
    .collection("sales")
    .doc("quote_001");
  await assertSucceeds(
    quoteRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      receiptNumber: "QT-2026-0001",
      idempotencyKey: "qt_001",
      branchId: "br_1",
      cashierUid: CASHIER_UID,
      cashierName: "Carol",
      status: "QUOTATION",
      subtotalMinor: 20000,
      discountMinor: 0,
      taxMinor: 3600,
      totalMinor: 23600,
      paidMinor: 0,
      balanceMinor: 23600,
      refundedMinor: 0,
      costOfGoodsMinor: 12000,
      paymentSummary: "QUOTATION",
      syncStatus: "SYNCHRONIZED",
      items: [{ productId: "prod_1", name: "Item", qty: 2, unitPriceMinor: 10000 }],
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertFails(
    quoteRef.update({
      status: "COMPLETED",
      paidMinor: 23600,
      balanceMinor: 0,
      paymentSummary: "CASH",
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(quoteRef.update({ status: "CANCELLED", notes: "Converted to sale", updatedAt: nowTs() }));
});

// 13. Server-side RBAC enforcement & expense immutability
test("Cashier cannot create chart accounts, record unauthorized expenses, or mutate posted expenses", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();

  // Cashier lacks MANAGE_ACCOUNTING -> cannot add ledger accounts
  await assertFails(
    cashierDb
      .collection("businesses")
      .doc("biz_1")
      .collection("accounts")
      .doc("acc_9999")
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID, CASHIER_UID],
        code: "9999",
        name: "Rogue Account",
        accountType: "EXPENSE",
        normalSide: "DEBIT",
        isSystem: false,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );

  // Cashier lacks ACCESS_FINANCIALS -> cannot record expenses
  await assertFails(
    cashierDb
      .collection("businesses")
      .doc("biz_1")
      .collection("expenses")
      .doc("exp_rogue")
      .set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID, CASHIER_UID],
        title: "Unauthorized Expense",
        category: "Misc",
        amountMinor: 5000,
        paymentMethod: "CASH",
        branchId: "br_1",
        recordedByUid: CASHIER_UID,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );

  // Owner creates expense, and expense cannot be silently updated or deleted afterward
  const expRef = aliceDb
    .collection("businesses")
    .doc("biz_1")
    .collection("expenses")
    .doc("exp_power");
  await assertSucceeds(
    expRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      title: "TANESCO Electricity",
      category: "Utilities",
      amountMinor: 50000,
      paymentMethod: "CASH",
      branchId: "br_1",
      recordedByUid: ALICE_UID,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  await assertFails(expRef.update({ amountMinor: 1000, updatedAt: nowTs() }));
  await assertFails(expRef.delete());

  // Expense posting audit event is append-only and tenant-scoped.
  const expenseAuditRef = aliceDb
    .collection("businesses")
    .doc("biz_1")
    .collection("audit_logs")
    .doc("audit_exp_power");
  await assertSucceeds(
    expenseAuditRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      actorUid: ALICE_UID,
      actorName: "Alice",
      actorRole: "BUSINESS_OWNER",
      action: "RECORD_EXPENSE",
      entityType: "EXPENSE",
      entityId: "exp_power",
      details: "Recorded Utilities expense: TANESCO Electricity; amount=50000; method=CASH",
      branchId: "br_1",
      createdAt: nowTs(),
    })
  );
  await assertFails(expenseAuditRef.update({ details: "Tampered expense audit" }));
  await assertFails(expenseAuditRef.delete());

  // Non-owner Manager WITH PROCESS_REFUNDS succeeds in refunding a completed sale
  const MANAGER_UID = "user_manager";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("businesses").doc("biz_1").update({
      memberUids: [ALICE_UID, CASHIER_UID, MANAGER_UID],
    });
    await db.collection("businesses").doc("biz_1").collection("members").doc(MANAGER_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, MANAGER_UID],
      userId: MANAGER_UID,
      displayName: "Grace Manager",
      email: "grace@karibu.co.tz",
      role: "BRANCH_MANAGER",
      branchId: "br_1",
      permissions: ["VIEW_SALES", "CREATE_SALES", "PROCESS_REFUNDS"],
      isActive: true,
      createdAt: new Date(),
      updatedAt: new Date(),
    });
    await db.collection("businesses").doc("biz_1").collection("sales").doc("sale_mgr_1").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, MANAGER_UID],
      receiptNumber: "RCP-2026-0099",
      idempotencyKey: "idem_mgr_0099",
      branchId: "br_1",
      cashierUid: CASHIER_UID,
      cashierName: "Carol",
      status: "COMPLETED",
      subtotalMinor: 10000,
      discountMinor: 0,
      taxMinor: 1800,
      totalMinor: 11800,
      paidMinor: 11800,
      balanceMinor: 0,
      refundedMinor: 0,
      costOfGoodsMinor: 7000,
      paymentSummary: "CASH",
      syncStatus: "SYNCHRONIZED",
      items: [{ productId: "prod_1", name: "Item", qty: 1, unitPriceMinor: 10000 }],
      createdAt: nowTs(),
      updatedAt: nowTs(),
    });
  });
  const managerDb = verifiedAuthContext(MANAGER_UID).firestore();
  const mgrBiz = managerDb.collection("businesses").doc("biz_1");
  const refundBatch = managerDb.batch();
  refundBatch.set(mgrBiz.collection("refunds").doc("refund_mgr_1"), {
    businessId: "biz_1", ownerId: ALICE_UID, memberUids: [ALICE_UID, CASHIER_UID, MANAGER_UID],
    saleId: "sale_mgr_1", receiptNumber: "RCP-2026-0099", branchId: "br_1",
    processedByUid: MANAGER_UID, reason: "Customer return", amountMinor: 11800,
    isExchange: false, createdAt: nowTs(),
  });
  refundBatch.update(mgrBiz.collection("sales").doc("sale_mgr_1"), {
    status: "REFUNDED", refundedMinor: 11800, lastRefundId: "refund_mgr_1", updatedAt: nowTs(),
  });
  await assertSucceeds(refundBatch.commit());
});

// 14. Innovation Engine collections: tenant isolation, RBAC gating & immutability
test("Engine collections enforce tenant isolation, RBAC permissions, and immutable audit logs", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID)
      .update({ permissions: ["VIEW_SALES", "CREATE_SALES", "USE_COMMAND_CENTER"] });
  });

  // Digital Twin simulation (cashier lacks RUN_SIMULATIONS -> fails; owner succeeds and cannot update/delete)
  const simData = {
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    name: "Branch 2 Expansion",
    scenarioType: "NEW_BRANCH",
    horizonDays: 90,
    parametersSummary: "Price +5%",
    baseProjectedNetMinor: 250000,
    bestProjectedNetMinor: 310000,
    worstProjectedNetMinor: 180000,
    status: "SAVED_ESTIMATE",
    createdByUid: ALICE_UID,
    createdAt: nowTs(),
  };
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1").collection("simulations").doc("sim_cashier").set(simData)
  );
  const simRef = aliceDb.collection("businesses").doc("biz_1").collection("simulations").doc("sim_1");
  await assertSucceeds(simRef.set(simData));
  await assertFails(simRef.update({ baseProjectedNetMinor: 999999 }));
  await assertFails(cashierDb.collection("businesses").doc("biz_1").collection("simulations").doc("sim_1").delete());
  await assertFails(bobDb.collection("businesses").doc("biz_1").collection("simulations").doc("sim_1").delete());
  await assertSucceeds(simRef.delete());

  // Risk alert create & resolve (cashier lacks MANAGE_RISK_ALERTS -> update fails)
  const alertRef = aliceDb.collection("businesses").doc("biz_1").collection("risk_alerts").doc("alert_1");
  await assertSucceeds(
    alertRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      branchId: "br_1",
      category: "EXCESSIVE_DISCOUNT",
      severity: "WARNING",
      title: "High discount 25%",
      explanation: "Exceeded 15% cap",
      evidenceSummary: "RCP-01",
      estimatedImpactMinor: 5000,
      status: "OPEN",
      resolutionNote: "",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1").collection("risk_alerts").doc("alert_1").update({
      status: "RESOLVED",
      resolutionNote: "Dismissed",
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    alertRef.update({ status: "RESOLVED", resolutionNote: "Verified by owner", updatedAt: nowTs() })
  );

  // Command Center messages keep bodies immutable while reactions, pins and personal read receipts remain scoped.
  const convRef = aliceDb.collection("businesses").doc("biz_1").collection("conversations").doc("ch_general");
  await assertSucceeds(
    convRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      name: "General Operations",
      channelType: "GROUP",
      branchId: "br_1",
      topic: "Shift updates",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  const mutePreferenceRef = cashierDb.collection("users").doc(CASHIER_UID)
    .collection("conversation_preferences").doc("mute_ch_general");
  await assertSucceeds(mutePreferenceRef.set({
    userId: CASHIER_UID,
    businessId: "biz_1",
    conversationId: "ch_general",
    isMuted: true,
    updatedAt: nowTs(),
  }));
  await assertSucceeds(mutePreferenceRef.update({ isMuted: false, updatedAt: nowTs() }));
  await assertSucceeds(
    cashierDb.collection("users").doc(CASHIER_UID).collection("conversation_preferences")
      .where("businessId", "==", "biz_1").get()
  );
  await assertFails(bobDb.collection("users").doc(CASHIER_UID)
    .collection("conversation_preferences").doc("mute_ch_general").get());
  await assertFails(mutePreferenceRef.update({ conversationId: "ch_other", updatedAt: nowTs() }));
  const msgRef = aliceDb.collection("businesses").doc("biz_1").collection("team_messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      conversationId: "ch_general",
      conversationType: "GROUP",
      senderUid: ALICE_UID,
      senderName: "Alice",
      senderRole: "BUSINESS_OWNER",
      body: "Drawer opened for morning shift",
      isPinned: false,
      isBotResponse: false,
      readByUids: [ALICE_UID],
      createdAt: nowTs(),
    })
  );
  // Receipts can append the authenticated member's own ID, but cannot forge another reader.
  await assertFails(msgRef.update({ readByUids: [ALICE_UID, CASHIER_UID] }));
  await assertSucceeds(cashierDb.collection("businesses").doc("biz_1").collection("team_messages").doc("msg_1")
    .update({ readByUids: [ALICE_UID, CASHIER_UID] }));
  await assertFails(msgRef.update({ readByUids: [ALICE_UID, CASHIER_UID, BOB_UID] }));
  // Cannot mutate message body after sending, only reactions, pinning or one's own read receipt.
  await assertFails(msgRef.update({ body: "Tampered history" }));
  await assertSucceeds(msgRef.update({ isPinned: true, reactionsSummary: "👍 1" }));

  // Health snapshot & warranty records & marketplace integration connections
  const hsRef = aliceDb.collection("businesses").doc("biz_1").collection("health_snapshots").doc("hs_1");
  await assertSucceeds(
    hsRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      overallScore: 84,
      confidencePct: 90,
      gradeLabel: "Healthy",
      summary: "Strong margin and balanced GL",
      createdByUid: ALICE_UID,
      createdAt: nowTs(),
    })
  );
  await assertFails(hsRef.update({ overallScore: 99 }));
  await assertFails(hsRef.delete());
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1").collection("integration_connections").doc("mpesa_daraja").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      appKey: "mpesa_daraja",
      appName: "M-Pesa",
      category: "PAYMENTS",
      status: "CONFIGURED",
      updatedByUid: CASHIER_UID,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("integration_connections").doc("mpesa_daraja").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      appKey: "mpesa_daraja",
      appName: "M-Pesa",
      category: "PAYMENTS",
      status: "SANDBOX_TESTED",
      updatedByUid: ALICE_UID,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // AzamPesa payment record accepted as PENDING_VERIFICATION when gateway is unconfigured
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("payments").doc("pay_azampesa_1").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      saleId: "sale_1",
      receiptNumber: "RCP-AZM-1",
      method: "AZAMPESA",
      amountMinor: 15000,
      status: "PENDING_VERIFICATION",
      providerRef: "AZAMPESA-sale_1",
      providerTxId: "",
      gatewayConfigured: false,
      isOfflineRecorded: false,
      branchId: "br_1",
      cashierUid: ALICE_UID,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Rival Bob cannot read any of Alice's engine collections
  await assertFails(bobDb.collection("businesses").doc("biz_1").collection("risk_alerts").doc("alert_1").get());
  await assertFails(bobDb.collection("businesses").doc("biz_1").collection("team_messages").doc("msg_1").get());
  await assertFails(bobDb.collection("businesses").doc("biz_1").collection("integration_connections").doc("mpesa_daraja").get());
});

test("private DM channels and messages are readable only by their two active participants", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID, DM_MANAGER_UID, NO_CHAT_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID).update({
      permissions: ["VIEW_SALES", "CREATE_SALES", "USE_COMMAND_CENTER"],
    });
    await db.collection("businesses").doc("biz_1").collection("members").doc(DM_MANAGER_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, DM_MANAGER_UID, NO_CHAT_UID],
      userId: DM_MANAGER_UID,
      displayName: "Grace Manager",
      email: "grace@karibu.co.tz",
      role: "BRANCH_MANAGER",
      branchId: "br_1",
      permissions: ["USE_COMMAND_CENTER"],
      isActive: true,
      createdAt: new Date(),
      updatedAt: new Date(),
    });
    await db.collection("businesses").doc("biz_1").collection("members").doc(NO_CHAT_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, DM_MANAGER_UID, NO_CHAT_UID],
      userId: NO_CHAT_UID,
      displayName: "No Chat Staff",
      email: "staff@karibu.co.tz",
      role: "CASHIER",
      branchId: "br_1",
      permissions: ["VIEW_SALES"],
      isActive: true,
      createdAt: new Date(),
      updatedAt: new Date(),
    });
  });

  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const managerDb = verifiedAuthContext(DM_MANAGER_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();
  const noChatDb = verifiedAuthContext(NO_CHAT_UID).firestore();
  const businessRef = (db) => db.collection("businesses").doc("biz_1");
  const restrictedGroupRef = businessRef(cashierDb).collection("conversations").doc("ch_restricted");
  await assertSucceeds(restrictedGroupRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID, NO_CHAT_UID],
    name: "Restricted group",
    channelType: "GROUP",
    branchId: "br_1",
    topic: "",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertFails(businessRef(noChatDb).collection("conversations").doc("ch_restricted").get());
  const restrictedMessageRef = businessRef(cashierDb).collection("team_messages").doc("msg_restricted");
  await assertSucceeds(restrictedMessageRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID, NO_CHAT_UID],
    conversationId: "ch_restricted",
    conversationType: "GROUP",
    senderUid: CASHIER_UID,
    senderName: "Carol Cashier",
    senderRole: "CASHIER",
    body: "Restricted group message",
    readByUids: [CASHIER_UID],
    createdAt: nowTs(),
  }));
  await assertFails(businessRef(noChatDb).collection("team_messages").doc("msg_restricted").get());

  const dmRef = businessRef(cashierDb).collection("conversations").doc("dm_private_1");

  await assertSucceeds(dmRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [CASHIER_UID, DM_MANAGER_UID],
    name: "Direct message",
    channelType: "DM",
    branchId: "br_1",
    topic: "Private direct chat",
    pinnedMessagePreview: "",
    lastMessagePreview: "",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertFails(businessRef(cashierDb).collection("conversations").doc("dm_with_rival").set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [CASHIER_UID, BOB_UID],
    name: "Forged DM",
    channelType: "DM",
    branchId: "br_1",
    topic: "",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertFails(businessRef(cashierDb).collection("conversations").doc("dm_without_chat_permission").set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [CASHIER_UID, NO_CHAT_UID],
    name: "Blocked DM",
    channelType: "DM",
    branchId: "br_1",
    topic: "",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  const dmMessageRef = businessRef(cashierDb).collection("team_messages").doc("dm_message_1");
  await assertSucceeds(dmMessageRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [CASHIER_UID, DM_MANAGER_UID],
    conversationId: "dm_private_1",
    conversationType: "DM",
    senderUid: CASHIER_UID,
    senderName: "Carol Cashier",
    senderRole: "CASHIER",
    body: "Please review the morning handoff.",
    readByUids: [CASHIER_UID],
    createdAt: nowTs(),
  }));
  await assertSucceeds(businessRef(managerDb).collection("conversations").doc("dm_private_1").get());
  await assertSucceeds(businessRef(managerDb).collection("team_messages").doc("dm_message_1").get());
  await assertFails(dmMessageRef.update({ readByUids: [CASHIER_UID, DM_MANAGER_UID] }));
  await assertSucceeds(businessRef(managerDb).collection("team_messages").doc("dm_message_1")
    .update({ readByUids: [CASHIER_UID, DM_MANAGER_UID] }));
  await assertFails(businessRef(ownerDb).collection("conversations").doc("dm_private_1").get());
  await assertFails(businessRef(ownerDb).collection("conversations").doc("dm_private_1").delete());
  await assertFails(businessRef(ownerDb).collection("team_messages").doc("dm_message_1").get());
  await assertFails(
    businessRef(ownerDb).collection("team_messages").where("conversationId", "==", "dm_private_1").get()
  );
  await assertFails(businessRef(bobDb).collection("conversations").doc("dm_private_1").get());
  await assertFails(businessRef(managerDb).collection("conversations").doc("dm_private_1").update({
    memberUids: [ALICE_UID, CASHIER_UID, DM_MANAGER_UID],
  }));
});

test("Business suite collections enforce tenant isolation and role/schema invariants", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("sale_documents").doc("doc_so_1").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      docType: "SALE_ORDER",
      docNumber: "SO-1001",
      branchId: "br_1",
      createdByUid: ALICE_UID,
      createdByName: "Alice Owner",
      customerId: "cust_1",
      customerName: "Juma Traders",
      customerPhone: "+255712345678",
      shippingAddress: "Kariakoo",
      driverName: "",
      vehicleNumber: "",
      dueDateIso: "2026-12-01",
      recurrenceDays: 0,
      status: "OPEN",
      convertedSaleId: "",
      subtotalMinor: 50000,
      discountMinor: 0,
      taxMinor: 9000,
      totalMinor: 59000,
      advancePaidMinor: 10000,
      items: [{ productId: "prod_1", name: "Rice 5kg", qty: 2, unitPriceMinor: 25000 }],
      notes: "Deliver morning",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("party_payments").doc("pp_1").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      direction: "IN",
      partyType: "CUSTOMER",
      partyId: "cust_1",
      partyName: "Juma Traders",
      branchId: "br_1",
      receiptNumber: "PI-1001",
      method: "CASH",
      bankAccountId: "",
      referenceNo: "INV-10",
      linkedDocId: "",
      amountMinor: 20000,
      notes: "Partial receipt",
      recordedByUid: ALICE_UID,
      recordedByName: "Alice Owner",
      createdAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("bank_accounts").doc("bank_1").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      bankName: "CRDB Bank",
      accountName: "Operating Account",
      accountNumber: "0150123456700",
      branchName: "Kariakoo",
      balanceMinor: 500000,
      isDefault: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("cheque_entries").doc("chq_1").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      chequeNumber: "CHQ-88421",
      direction: "RECEIVED",
      partyName: "Juma Traders",
      partyId: "cust_1",
      bankName: "CRDB Bank",
      bankAccountId: "bank_1",
      amountMinor: 120000,
      dueDateIso: "2026-12-05",
      status: "PENDING",
      notes: "",
      recordedByUid: ALICE_UID,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("store_orders").doc("so_web_1").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      orderNumber: "WEB-1001",
      branchId: "br_1",
      customerName: "Amina Hassan",
      customerPhone: "+255755112233",
      deliveryAddress: "Mikocheni B",
      fulfilmentType: "DELIVERY",
      status: "NEW",
      convertedSaleId: "",
      items: [{ productId: "prod_1", name: "Rice 5kg", qty: 1, unitPriceMinor: 25000 }],
      totalMinor: 25000,
      paymentNote: "Pay on delivery",
      notes: "",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Immutable party_payments & other_incomes cannot be updated
  await assertFails(
    aliceDb.collection("businesses").doc("biz_1").collection("party_payments").doc("pp_1").update({ amountMinor: 1 })
  );

  // Rival Bob cannot read or write any business suite collection
  await assertFails(bobDb.collection("businesses").doc("biz_1").collection("sale_documents").doc("doc_so_1").get());
  await assertFails(bobDb.collection("businesses").doc("biz_1").collection("bank_accounts").doc("bank_1").get());
  await assertFails(bobDb.collection("businesses").doc("biz_1").collection("store_orders").doc("so_web_1").get());
});

// 15. Invoice template settings & Loan accounts
test("Owner can update invoice template settings and manage loan_accounts with strict guards", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();

  // Valid invoice template update by owner succeeds
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      invoiceTemplateStyle: "EXECUTIVE_SIDEBAR",
      invoiceAccentColorHex: "#1D4ED8",
      invoiceBankDetails: "CRDB Bank A/C 0150123456700",
      invoiceTermsAndConditions: "Payment due within 14 days.",
      invoiceSignatureLabel: "Managing Director",
      invoiceShowTaxTable: true,
      invoiceShowAmountInWords: true,
      invoiceShowPartyBalance: true,
      updatedAt: nowTs(),
    })
  );

  // Full settings payload by owner must remain writable through the validated business rules.
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      name: "Karibu Mart Ltd",
      businessType: "Supermarket",
      industryProfiles: ["RETAIL", "WHOLESALE"],
      country: "Tanzania",
      currency: "TZS",
      baseCurrency: "TZS",
      fxRatesSummary: "USD=2600",
      fiscalPeriodLabel: "FY 2026",
      timezone: "Africa/Dar_es_Salaam",
      dateFormat: "DD/MM/YYYY",
      quantityDecimalPlaces: 2,
      decimalSeparator: ".",
      groupingSeparator: ",",
      taxRateBps: 1800,
      tinNumber: "123-456-789",
      vatNumber: "40-001122-Z",
      address: "Kariakoo, Dar es Salaam",
      phone: "+255712345678",
      logoBase64: "",
      receiptHeaderNote: "Karibu sana!",
      receiptFooter: "Asante kwa kutuunga mkono",
      showLogoOnReceipt: true,
      showQrOnReceipt: true,
      showLogoOnQr: true,
      receiptQrSize: "COMPACT",
      printerWidthMm: 80,
      invoiceTemplateStyle: "EXECUTIVE_SIDEBAR",
      invoiceAccentColorHex: "#1D4ED8",
      invoiceBankDetails: "CRDB Bank A/C 0150123456700",
      invoiceTermsAndConditions: "Payment due within 14 days.",
      invoiceSignatureLabel: "Managing Director",
      invoiceShowTaxTable: true,
      invoiceShowAmountInWords: true,
      invoiceShowPartyBalance: true,
      enableRestaurantModule: false,
      enablePharmacyModule: false,
      taxInclusivePricing: false,
      allowNegativeStock: false,
      profitAlertMaxDiscountPct: 20,
      profitAlertMinMarginPct: 10,
      profitAlertCashVarianceMinor: 5000,
      updatedAt: nowTs(),
    })
  );

  // Invalid hex color rejected
  await assertFails(
    aliceDb.collection("businesses").doc("biz_1").update({
      invoiceAccentColorHex: "NOT_HEX",
      updatedAt: nowTs(),
    })
  );

  // Loan creation by owner succeeds
  const loanRef = aliceDb.collection("businesses").doc("biz_1").collection("loan_accounts").doc("loan_1");
  await assertSucceeds(
    loanRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      lenderName: "NMB Bank",
      accountName: "Working Capital Term Loan",
      principalMinor: 5000000,
      outstandingMinor: 5000000,
      interestRateBps: 1400,
      emiMinor: 250000,
      dueDateIso: "2026-12-30",
      status: "ACTIVE",
      notes: "Equipment facility",
      recordedByUid: ALICE_UID,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Loan EMI repayment update succeeds for owner
  await assertSucceeds(
    loanRef.update({
      outstandingMinor: 4750000,
      status: "ACTIVE",
      updatedAt: nowTs(),
    })
  );

  // Cashier without financials permission cannot mutate loan
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1").collection("loan_accounts").doc("loan_1").update({
      outstandingMinor: 0,
      status: "CLOSED",
      updatedAt: nowTs(),
    })
  );

  // Principal cannot be altered post-creation
  await assertFails(
    loanRef.update({
      principalMinor: 9000000,
      updatedAt: nowTs(),
    })
  );

  // Rival Bob cannot read or write loan_accounts
  await assertFails(
    bobDb.collection("businesses").doc("biz_1").collection("loan_accounts").doc("loan_1").get()
  );
});

// 15. Full RBAC System: Admin, Manager, Cashier roles, user_directory lookup, anti-escalation, deactivation
test("RBAC system supports Admin/Manager/Cashier assignment, user_directory lookup, deactivation, and blocks privilege escalation", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const ADMIN_UID = "admin_user_001";
  const MGR_UID = "mgr_user_002";

  // Privacy-safe user_directory exact-match get vs list ban
  const fakeSha256 = "a".repeat(64);
  const mgrDb = verifiedAuthContext(MGR_UID).firestore();
  await assertSucceeds(
    mgrDb.collection("user_directory").doc(fakeSha256).set({
      userId: MGR_UID,
      displayName: "Neema Manager",
      email: "neema@karibu.co.tz",
      updatedAt: nowTs(),
    })
  );
  // Spoofing another UID in user_directory is rejected
  await assertFails(
    cashierDb.collection("user_directory").doc("b".repeat(64)).set({
      userId: ADMIN_UID,
      displayName: "Spoof",
      email: "spoof@karibu.co.tz",
      updatedAt: nowTs(),
    })
  );
  // Signed-in owner can get exact hash entry, never list directory
  await assertSucceeds(aliceDb.collection("user_directory").doc(fakeSha256).get());
  await assertFails(aliceDb.collection("user_directory").get());

  // Owner assigns ADMIN and MANAGER roles
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("members").doc(ADMIN_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, ADMIN_UID],
      userId: ADMIN_UID,
      displayName: "Juma Admin",
      email: "juma@karibu.co.tz",
      role: "ADMIN",
      branchId: "br_1",
      permissions: ["VIEW_SALES", "CREATE_SALES", "MANAGE_EMPLOYEES", "MANAGE_SETTINGS", "VIEW_REPORTS"],
      isActive: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      memberUids: [ALICE_UID, CASHIER_UID, ADMIN_UID],
      updatedAt: nowTs(),
    })
  );

  const adminDb = verifiedAuthContext(ADMIN_UID).firestore();
  // Admin can assign MANAGER role to a staff member
  await assertSucceeds(
    adminDb.collection("businesses").doc("biz_1").collection("members").doc(MGR_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, ADMIN_UID, MGR_UID],
      userId: MGR_UID,
      displayName: "Neema Manager",
      email: "neema@karibu.co.tz",
      role: "MANAGER",
      branchId: "br_1",
      permissions: ["VIEW_SALES", "CREATE_SALES", "MANAGE_INVENTORY", "VIEW_REPORTS", "PROCESS_REFUNDS"],
      isActive: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Member identity must match the document UID; otherwise a forged record can confuse identity-based lookups.
  await assertFails(
    adminDb.collection("businesses").doc("biz_1").collection("members").doc(MGR_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, ADMIN_UID, MGR_UID],
      userId: CASHIER_UID,
      displayName: "Forged Manager Identity",
      email: "forged@example.com",
      role: "MANAGER",
      branchId: "br_1",
      permissions: ["VIEW_SALES", "CREATE_SALES"],
      isActive: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Admin CANNOT escalate anyone to BUSINESS_OWNER or ADMIN, nor delete Owner
  await assertFails(
    adminDb.collection("businesses").doc("biz_1").collection("members").doc("rogue_admin").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, ADMIN_UID],
      userId: "rogue_admin",
      displayName: "Rogue Admin",
      email: "rogue@karibu.co.tz",
      role: "ADMIN",
      branchId: "br_1",
      permissions: ["MANAGE_EMPLOYEES"],
      isActive: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    adminDb.collection("businesses").doc("biz_1").collection("members").doc(ALICE_UID).delete()
  );

  // Owner deactivates Cashier and removes CASHIER_UID from business memberUids
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("members").doc(CASHIER_UID).update({
      isActive: false,
      memberUids: [ALICE_UID, ADMIN_UID, MGR_UID],
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      memberUids: [ALICE_UID, ADMIN_UID, MGR_UID],
      updatedAt: nowTs(),
    })
  );

  // Deactivated cashier cannot create sales anymore
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1").collection("sales").doc("sale_after_deactivation").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, ADMIN_UID, MGR_UID],
      receiptNumber: "RCP-BLOCKED",
      idempotencyKey: "idem_blocked",
      branchId: "br_1",
      cashierUid: CASHIER_UID,
      cashierName: "Carol",
      status: "COMPLETED",
      subtotalMinor: 1000,
      discountMinor: 0,
      taxMinor: 0,
      totalMinor: 1000,
      paidMinor: 1000,
      balanceMinor: 0,
      refundedMinor: 0,
      costOfGoodsMinor: 500,
      paymentSummary: "CASH",
      syncStatus: "SYNCHRONIZED",
      items: [{ productId: "prod_1", name: "Item", qty: 1, unitPriceMinor: 1000 }],
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});

// 16. Business logo supports up to 1MB Base64 and Stationery & Services industry profiles
test("Business accepts ~900KB logoBase64 and Stationery & Services profile while rejecting >1MB logoBase64", async () => {
  await seedBusiness("biz_1", [ALICE_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const nearOneMbLogo = "A".repeat(900000);
  const overLimitLogo = "A".repeat(1000001);

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      businessType: "Stationery & Services",
      industryProfiles: ["STATIONERY_AND_SERVICES", "STATIONERY"],
      logoBase64: nearOneMbLogo,
      updatedAt: nowTs(),
    })
  );

  await assertFails(
    aliceDb.collection("businesses").doc("biz_1").update({
      logoBase64: overLimitLogo,
      updatedAt: nowTs(),
    })
  );
});

// 17. POS Billing Terminal Policy, VOID_SALE, APPLY_CREDIT, and ACCEPT_NEGATIVE offline conflict rule
test("POS Terminal policy fields, VOID_SALE, APPLY_CREDIT, and ACCEPT_NEGATIVE rules enforce RBAC and validation", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const MGR_UID = "mgr_pos_policy";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_1").update({
      memberUids: [ALICE_UID, CASHIER_UID, MGR_UID],
    });
    await db.collection("businesses").doc("biz_1").collection("members").doc(MGR_UID).set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, MGR_UID],
      userId: MGR_UID,
      displayName: "Mary Manager",
      email: "mary@karibu.co.tz",
      role: "MANAGER",
      branchId: "br_1",
      permissions: ["VIEW_SALES", "CREATE_SALES", "VOID_SALE", "APPLY_CREDIT", "MANAGE_INVENTORY"],
      isActive: true,
      createdAt: new Date(),
      updatedAt: new Date(),
    });
    await db.collection("businesses").doc("biz_1").collection("products").doc("prod_last").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, MGR_UID],
      branchId: "br_1",
      name: "Thermal Paper Roll",
      sku: "TPR-80",
      category: "Stationery",
      unit: "Roll",
      purchasePriceMinor: 1500,
      sellingPriceMinor: 3000,
      wholesalePriceMinor: 2500,
      taxRateBps: 1800,
      stockQty: 1,
      minStockLevel: 2,
      isActive: true,
      createdAt: new Date(),
      updatedAt: new Date(),
    });
  });

  const mgrDb = verifiedAuthContext(MGR_UID).firestore();

  // Owner updates POS Terminal Policy fields successfully
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      roundOffStepMinor: 50,
      requireMobileMoneyRef: true,
      parkedBillStaleHours: 6,
      reserveStockForParkedBills: false,
      managerOverridePin: "4321",
      cashierMaxDiscountPct: 5,
      managerMaxDiscountPct: 20,
      offlineConflictPolicy: "ACCEPT_NEGATIVE",
      updatedAt: nowTs(),
    })
  );

  // Invalid offlineConflictPolicy rejected
  await assertFails(
    aliceDb.collection("businesses").doc("biz_1").update({
      offlineConflictPolicy: "SILENT_IGNORE",
      updatedAt: nowTs(),
    })
  );

  // ACCEPT_NEGATIVE allows stock update below 0 during offline sync reconciliation
  await assertSucceeds(
    mgrDb.collection("businesses").doc("biz_1").collection("products").doc("prod_last").update({
      stockQty: -1,
      updatedAt: nowTs(),
    })
  );

  // Switch back to RECONCILE -> negative stock update blocked (unless allowNegativeStock == true)
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      offlineConflictPolicy: "RECONCILE",
      allowNegativeStock: false,
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    mgrDb.collection("businesses").doc("biz_1").collection("products").doc("prod_last").update({
      stockQty: -2,
      updatedAt: nowTs(),
    })
  );

  // Create a completed sale by Cashier
  const cashierSaleRef = cashierDb.collection("businesses").doc("biz_1").collection("sales").doc("sale_void_test");
  await assertSucceeds(
    cashierSaleRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, MGR_UID],
      receiptNumber: "INV-000101",
      idempotencyKey: "idem_void_101",
      branchId: "br_1",
      cashierUid: CASHIER_UID,
      cashierName: "Carol Cashier",
      status: "COMPLETED",
      subtotalMinor: 10000,
      discountMinor: 0,
      taxMinor: 1800,
      roundOffMinor: 0,
      totalMinor: 11800,
      paidMinor: 11800,
      balanceMinor: 0,
      refundedMinor: 0,
      costOfGoodsMinor: 6000,
      paymentSummary: "CASH",
      syncStatus: "SYNCHRONIZED",
      items: [{ productId: "prod_last", name: "Thermal Paper Roll", qty: 1, unitPriceMinor: 10000 }],
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // APPLY_CREDIT enforcement: Cashier without APPLY_CREDIT cannot create CUSTOMER_CREDIT payment
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1").collection("payments").doc("pay_credit_denied").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, MGR_UID],
      saleId: "sale_void_test",
      receiptNumber: "INV-000101",
      method: "CUSTOMER_CREDIT",
      amountMinor: 11800,
      status: "CONFIRMED",
      providerRef: "CREDIT-101",
      providerTxId: "",
      gatewayConfigured: true,
      isOfflineRecorded: false,
      branchId: "br_1",
      cashierUid: CASHIER_UID,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Manager WITH APPLY_CREDIT succeeds
  await assertSucceeds(
    mgrDb.collection("businesses").doc("biz_1").collection("payments").doc("pay_credit_ok").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, MGR_UID],
      saleId: "sale_void_test",
      receiptNumber: "INV-000101",
      method: "CUSTOMER_CREDIT",
      amountMinor: 11800,
      status: "CONFIRMED",
      providerRef: "CREDIT-101",
      providerTxId: "",
      gatewayConfigured: true,
      isOfflineRecorded: false,
      branchId: "br_1",
      cashierUid: MGR_UID,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // VOID_SALE enforcement: Cashier without VOID_SALE cannot void sale
  await assertFails(
    cashierSaleRef.update({
      status: "CANCELLED",
      voidReason: "Customer changed mind",
      voidedByUid: CASHIER_UID,
      voidedByName: "Carol Cashier",
      updatedAt: nowTs(),
    })
  );

  // Manager WITH VOID_SALE cannot void with blank/short reason
  const mgrSaleRef = mgrDb.collection("businesses").doc("biz_1").collection("sales").doc("sale_void_test");
  await assertFails(
    mgrSaleRef.update({
      status: "CANCELLED",
      voidReason: "No",
      voidedByUid: MGR_UID,
      voidedByName: "Mary Manager",
      updatedAt: nowTs(),
    })
  );

  // Manager WITH VOID_SALE succeeds with valid audit reason & writes immutable VOID_SALE audit log
  await assertSucceeds(
    mgrSaleRef.update({
      status: "CANCELLED",
      voidReason: "Wrong item billed at counter",
      voidedByUid: MGR_UID,
      voidedByName: "Mary Manager",
      notes: "VOIDED: Wrong item billed at counter",
      updatedAt: nowTs(),
    })
  );

  const voidAuditRef = mgrDb.collection("businesses").doc("biz_1").collection("audit_logs").doc("audit_void_101");
  await assertSucceeds(
    voidAuditRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID, MGR_UID],
      actorUid: MGR_UID,
      actorName: "Mary Manager",
      actorRole: "MANAGER",
      action: "VOID_SALE",
      entityType: "SALE",
      entityId: "sale_void_test",
      details: "Voided INV-000101 (old=COMPLETED total=11800 -> CANCELLED): Wrong item billed at counter",
      branchId: "br_1",
      createdAt: nowTs(),
    })
  );
  await assertFails(voidAuditRef.update({ details: "Tampered" }));
  await assertFails(voidAuditRef.delete());
});

// 18. Service-order tenant isolation, production status controls and immutable history
test("Service orders are business-scoped, validated and cannot be deleted", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();
  const orderRef = aliceDb.collection("businesses").doc("biz_1")
    .collection("service_orders").doc("job_001");

  await assertSucceeds(orderRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    branchId: "br_1",
    orderNumber: "JOB-2026-001",
    customerId: "",
    customerName: "Neema Customer",
    customerPhone: "+255700000001",
    serviceProductId: "svc_wedding_cards",
    serviceName: "Wedding Invitation Cards",
    serviceCategory: "Wedding & Event Printing",
    quantity: 100,
    unit: "Cards",
    paperSize: "A5",
    paperType: "Matt",
    printSides: "Double-sided",
    colourMode: "Full colour",
    pageCount: 2,
    copyCount: 100,
    finishing: ["Cutting", "Folding"],
    eventDateIso: "2026-12-20",
    dueDateIso: "2026-12-15",
    designNotes: "Gold accent",
    customerInstructions: "Call before collection",
    quotedAmountMinor: 250000,
    depositAmountMinor: 100000,
    balanceAmountMinor: 150000,
    status: "RECEIVED",
    statusNote: "",
    createdByUid: ALICE_UID,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  await assertSucceeds(orderRef.update({
    status: "DESIGN",
    statusNote: "Artwork preparation started",
    updatedAt: nowTs(),
  }));

  await assertFails(orderRef.update({
    status: "DELIVERED",
    statusNote: "Skip production stages",
    updatedAt: nowTs(),
  }));

  await assertFails(
    bobDb.collection("businesses").doc("biz_1")
      .collection("service_orders").doc("job_001").get()
  );
  await assertFails(orderRef.delete());
});

// 19. Code-to-rules parity: business timeFormat, product itemType/description, sale/purchase settlement & cancelled payment
test("Business timeFormat, product itemType/description, party payment allocation, and cancelled payment follow rules", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      timeFormat: "12H",
      parkedBillStaleHours: 48,
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    aliceDb.collection("businesses").doc("biz_1").update({
      timeFormat: "99H",
      updatedAt: nowTs(),
    })
  );

  const prodRef = aliceDb.collection("businesses").doc("biz_1").collection("products").doc("svc_print");
  await assertSucceeds(prodRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    branchId: "br_1",
    itemType: "SERVICE",
    description: "A4 Colour Print",
    name: "A4 Print",
    sku: "PRT-A4",
    category: "Stationery",
    unit: "Page",
    purchasePriceMinor: 50,
    sellingPriceMinor: 500,
    wholesalePriceMinor: 400,
    taxRateBps: 1800,
    stockQty: 0,
    minStockLevel: 0,
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(prodRef.update({
    itemType: "SERVICE",
    description: "A4 Laser Colour Print",
    updatedAt: nowTs(),
  }));

  const saleRef = cashierDb.collection("businesses").doc("biz_1").collection("sales").doc("sale_credit_1");
  await assertSucceeds(saleRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    receiptNumber: "INV-2026-099",
    idempotencyKey: "idem_sale_credit_1",
    branchId: "br_1",
    cashierUid: CASHIER_UID,
    cashierName: "Carol Cashier",
    status: "COMPLETED",
    subtotalMinor: 10000,
    discountMinor: 0,
    taxMinor: 0,
    totalMinor: 10000,
    paidMinor: 4000,
    dueAmountMinor: 6000,
    balanceMinor: 0,
    refundedMinor: 0,
    costOfGoodsMinor: 5000,
    paymentSummary: "CASH 4000",
    syncStatus: "SYNCHRONIZED",
    items: [{ productId: "svc_print", name: "A4 Print", qty: 20, unitPriceMinor: 500 }],
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  await assertFails(saleRef.update({ dueAmountMinor: 0, paidMinor: 4000, updatedAt: nowTs() }));
  await assertFails(saleRef.update({ dueAmountMinor: 1000, paidMinor: 8000, updatedAt: nowTs() }));
  await assertSucceeds(saleRef.update({
    dueAmountMinor: 2000,
    paidMinor: 8000,
    updatedAt: nowTs(),
  }));

  const payRef = cashierDb.collection("businesses").doc("biz_1").collection("payments").doc("pay_pending_1");
  await assertSucceeds(payRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    saleId: "sale_credit_1",
    receiptNumber: "INV-2026-099",
    method: "MPESA",
    amountMinor: 4000,
    status: "PENDING_VERIFICATION",
    providerRef: "MPESA-REF-1",
    providerTxId: "",
    gatewayConfigured: true,
    isOfflineRecorded: false,
    branchId: "br_1",
    cashierUid: CASHIER_UID,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("payments").doc("pay_pending_1").update({
      status: "CANCELLED",
      providerTxId: "",
      updatedAt: nowTs(),
    })
  );
});

// 20. Business Suite subcollections (bank_transactions, party_item_rates, party_transfers, tax_rates, tax_groups, notifications, bank/loan updates)
test("Business suite subcollections enforce tenant isolation, schema validation, and RBAC", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const aliceDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const bobDb = verifiedAuthContext(BOB_UID).firestore();

  // bank_accounts + openingBalanceMinor update + bank_transactions
  const bankRef = aliceDb.collection("businesses").doc("biz_1").collection("bank_accounts").doc("bank_1");
  await assertSucceeds(bankRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    bankName: "CRDB Bank",
    accountName: "Operating",
    accountNumber: "0150001234",
    branchName: "Posta",
    openingBalanceMinor: 100000,
    balanceMinor: 100000,
    isDefault: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(bankRef.update({
    bankName: "CRDB Bank",
    accountName: "Operating Main",
    accountNumber: "0150001234",
    branchName: "Posta",
    openingBalanceMinor: 100000,
    balanceMinor: 150000,
    isDefault: true,
    updatedAt: nowTs(),
  }));

  const btxRef = aliceDb.collection("businesses").doc("biz_1").collection("bank_transactions").doc("btx_1");
  await assertSucceeds(btxRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    bankAccountId: "bank_1",
    bankName: "CRDB Bank",
    type: "DEPOSIT",
    amountMinor: 50000,
    referenceNo: "DEP-01",
    description: "Cash deposit",
    reconciled: false,
    recordedByUid: ALICE_UID,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(btxRef.update({ reconciled: true, updatedAt: nowTs() }));
  await assertFails(btxRef.delete());
  await assertFails(
    aliceDb.collection("businesses").doc("biz_1").collection("bank_transactions")
      .where("memberUids", "array-contains", ALICE_UID).get()
      .then(() => bobDb.collection("businesses").doc("biz_1").collection("bank_transactions").doc("btx_1").get())
  );

  // loan_accounts with direction, tenureMonths, installments
  const loanRef = aliceDb.collection("businesses").doc("biz_1").collection("loan_accounts").doc("loan_1");
  await assertSucceeds(loanRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    direction: "TAKEN",
    lenderName: "NMB Bank",
    accountName: "Working Capital",
    principalMinor: 1000000,
    outstandingMinor: 1000000,
    interestRateBps: 1200,
    tenureMonths: 12,
    emiMinor: 90000,
    startDateIso: "2026-11-01",
    dueDateIso: "2027-11-01",
    installments: [{ installmentNumber: 1, emiMinor: 90000, status: "PENDING" }],
    status: "ACTIVE",
    notes: "Initial",
    recordedByUid: ALICE_UID,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(loanRef.update({
    direction: "TAKEN",
    lenderName: "NMB Bank",
    accountName: "Working Capital",
    outstandingMinor: 910000,
    interestRateBps: 1200,
    tenureMonths: 12,
    emiMinor: 90000,
    dueDateIso: "2027-11-01",
    installments: [{ installmentNumber: 1, emiMinor: 90000, status: "PAID" }],
    status: "ACTIVE",
    notes: "EMI 1 paid",
    updatedAt: nowTs(),
  }));

  // party_item_rates & party_transfers
  const rateRef = aliceDb.collection("businesses").doc("biz_1").collection("party_item_rates").doc("cust_1__prod_1");
  await assertSucceeds(rateRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    partyId: "cust_1",
    partyType: "CUSTOMER",
    partyName: "Amina Corp",
    productId: "prod_1",
    productName: "A4 Ream",
    customRateMinor: 14500,
    discountBps: 500,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(rateRef.update({
    partyName: "Amina Corp",
    productName: "A4 Ream",
    customRateMinor: 14000,
    discountBps: 750,
    updatedAt: nowTs(),
  }));

  const ptrRef = aliceDb.collection("businesses").doc("biz_1").collection("party_transfers").doc("ptr_1");
  await assertSucceeds(ptrRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    transferNumber: "PT-000001",
    fromPartyType: "CUSTOMER",
    fromPartyId: "cust_1",
    fromPartyName: "Amina Corp",
    toPartyType: "SUPPLIER",
    toPartyId: "sup_1",
    toPartyName: "Paper Mills",
    amountMinor: 50000,
    journalEntryId: "jrn_1",
    notes: "Offset",
    recordedByUid: ALICE_UID,
    createdAt: nowTs(),
  }));
  await assertFails(ptrRef.delete());

  // tax_rates & tax_groups (cashier lacks MANAGE_SETTINGS/MANAGE_ACCOUNTING/ACCESS_FINANCIALS)
  const taxRef = aliceDb.collection("businesses").doc("biz_1").collection("tax_rates").doc("tax_vat");
  await assertFails(cashierDb.collection("businesses").doc("biz_1").collection("tax_rates").doc("tax_c").set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    name: "VAT 18%",
    rateBps: 1800,
    taxType: "PERCENTAGE",
    isDefault: true,
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(taxRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    name: "VAT 18%",
    rateBps: 1800,
    taxType: "PERCENTAGE",
    isDefault: true,
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  const tgRef = aliceDb.collection("businesses").doc("biz_1").collection("tax_groups").doc("tg_std");
  await assertSucceeds(tgRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    name: "Standard Group",
    componentRateIds: ["tax_vat"],
    combinedRateBps: 1800,
    isDefault: true,
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  // notifications: active member can read/create/mark read; rival cannot
  const notifRef = cashierDb.collection("businesses").doc("biz_1").collection("notifications").doc("ntf_1");
  await assertSucceeds(notifRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    tabType: "APP",
    severity: "INFO",
    category: "System",
    title: "Synced",
    message: "Cloud sync active",
    targetRoute: "DASHBOARD",
    isRead: false,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(notifRef.update({ isRead: true, updatedAt: nowTs() }));
  await assertFails(
    bobDb.collection("businesses").doc("biz_1").collection("notifications").doc("ntf_1").get()
  );

  // business setup & module flags update
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").update({
      initialSetupComplete: true,
      enableItemModule: true,
      enableStockMaintenance: true,
      enableManufacturingBom: false,
      updatedAt: nowTs(),
    })
  );

  // stocktakes member-scoped list succeeds for members and rejects unfiltered/rival queries
  const stRef = aliceDb.collection("businesses").doc("biz_1").collection("stocktakes").doc("st_1");
  await assertSucceeds(
    stRef.set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      branchId: "br_1",
      warehouseId: "wh_1",
      scheduledDateIso: "2026-11-29",
      status: "PENDING_APPROVAL",
      reason: "Monthly cycle count",
      lines: [{ productId: "prod_1", productName: "A4 Ream", expectedQty: 5, countedQty: 6 }],
      createdByUid: ALICE_UID,
      createdByName: "Alice Owner",
      approvedByUid: "",
      approvedByName: "",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_1").collection("stocktakes")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("businesses").doc("biz_1").collection("stocktakes").get()
  );
  await assertFails(
    bobDb.collection("businesses").doc("biz_1").collection("stocktakes")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("businesses").doc("biz_1").collection("stocktakes").doc("st_1").get()
  );
});

test("Platform Super Admin can read cross-tenant businesses and publish global announcements while private DMs remain private", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_1").collection("products").doc("prod_1").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      branchId: "br_1",
      name: "Thermal Paper 80mm",
      sku: "TP-80",
      category: "Supplies",
      unit: "Roll",
      purchasePriceMinor: 1500,
      sellingPriceMinor: 3000,
      wholesalePriceMinor: 2500,
      taxRateBps: 1800,
      stockQty: 40,
      minStockLevel: 5,
      isActive: true,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    });
    await db.collection("businesses").doc("biz_1").collection("conversations").doc("dm_secret").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      name: "Private DM",
      channelType: "DM",
      branchId: "br_1",
      topic: "Confidential",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    });
  });

  const adminUid = "super_admin_uid_1";
  const adminDb = testEnv.authenticatedContext(adminUid, {
    email: "altavoxtechnologies@gmail.com",
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const secondAdminDb = testEnv.authenticatedContext("super_admin_uid_2", {
    email: "yurianarshad@gmail.com",
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const unverifiedAdminDb = testEnv.authenticatedContext("super_admin_unverified", {
    email: "yurianarshad@gmail.com",
    email_verified: false,
    platform_admin: true,
    firebase: { sign_in_provider: "password" },
  }).firestore();
  const regularDb = testEnv.authenticatedContext(BOB_UID, {
    email: "rival@example.com",
    email_verified: true,
    firebase: { sign_in_provider: "password" },
  }).firestore();

  // A platform admin is not a tenant role: even a seeded legacy tenant-role record must not elevate access.
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_1").update({ memberUids: [ALICE_UID, CASHIER_UID] });
    await db.collection("businesses").doc("biz_1").collection("members").doc(adminUid).set({
      businessId: "biz_1", ownerId: ALICE_UID, memberUids: [ALICE_UID, CASHIER_UID],
      userId: adminUid, displayName: "Legacy Platform Role", email: "admin@example.com",
      role: "PLATFORM_SUPER_ADMIN", branchId: "br_1", permissions: [], isActive: true,
      createdAt: nowTs(), updatedAt: nowTs(),
    });
  });
  await assertFails(adminDb.collection("businesses").doc("biz_1").collection("products").get());

  // Both verified Google platform admin emails can list/get the business directory only
  await assertSucceeds(adminDb.collection("businesses").get());
  await assertSucceeds(adminDb.collection("businesses").doc("biz_1").get());
  await assertSucceeds(secondAdminDb.collection("businesses").get());
  await assertSucceeds(secondAdminDb.collection("businesses").doc("biz_1").get());

  // Verified platform admin gets no tenant operational data without membership
  await assertFails(adminDb.collection("businesses").doc("biz_1").collection("products").get());
  await assertFails(adminDb.collection("businesses").doc("biz_1").collection("products").doc("prod_1").get());
  await assertFails(adminDb.collection("businesses").doc("biz_1").collection("sales").get());

  // Unverified admin email cannot bypass tenant isolation
  await assertFails(unverifiedAdminDb.collection("businesses").get());
  await assertFails(unverifiedAdminDb.collection("businesses").doc("biz_1").get());

  // Non-allowlisted email even with platform_admin custom claim gets no cross-tenant access
  const otherClaimAdminDb = testEnv.authenticatedContext("other_claim_admin", {
    email: "intruder@gmail.com",
    email_verified: true,
    platform_admin: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  await assertFails(otherClaimAdminDb.collection("businesses").get());
  await assertFails(otherClaimAdminDb.collection("businesses").doc("biz_1").collection("products").get());

  // Non-Google password provider with admin email is also rejected
  const passwordAdminDb = testEnv.authenticatedContext("password_admin", {
    email: "altavoxtechnologies@gmail.com",
    email_verified: true,
    firebase: { sign_in_provider: "password" },
  }).firestore();
  await assertFails(passwordAdminDb.collection("businesses").get());

  // Private DMs remain hidden even from platform admins
  await assertFails(adminDb.collection("businesses").doc("biz_1").collection("conversations").doc("dm_secret").get());

  // Support access is document-level, read-only, and requires an active unexpired unrevoked session for this admin
  const supportSessionRef = (db) => db.collection("support_sessions").doc(`${adminUid}_biz_1`);
  const seedSupportSession = (overrides) => testEnv.withSecurityRulesDisabled((ctx) => supportSessionRef(ctx.firestore()).set({
    adminUid, businessId: "biz_1", reason: "Investigating a sync failure", durationMinutes: 30,
    startedAt: nowTs(), expiresAt: new Date(Date.now() + 30 * 60 * 1000), revokedAt: null, ...overrides,
  }));
  const productDoc = () => adminDb.collection("businesses").doc("biz_1").collection("products").doc("prod_1");
  await assertFails(productDoc().get());
  await seedSupportSession({});
  await assertSucceeds(productDoc().get());
  await assertFails(productDoc().set({ name: "Tampered" }, { merge: true }));
  await assertFails(adminDb.collection("businesses").doc("biz_1").collection("products").get());
  await assertFails(supportSessionRef(adminDb).set({ adminUid, businessId: "biz_1", expiresAt: new Date(Date.now() + 1e9) }));
  await assertSucceeds(supportSessionRef(adminDb).get());
  await seedSupportSession({ expiresAt: new Date(Date.now() - 60 * 1000) });
  await assertFails(productDoc().get());
  await seedSupportSession({ revokedAt: nowTs() });
  await assertFails(productDoc().get());
  await seedSupportSession({ adminUid: "someone_else" });
  await assertFails(productDoc().get());
  await testEnv.withSecurityRulesDisabled((ctx) => supportSessionRef(ctx.firestore()).delete());

  // Platform admin can publish, update, and delete global_announcements
  const annRef = adminDb.collection("global_announcements").doc("ann_1");
  await assertSucceeds(annRef.set({
    title: "System Upgrade Notice",
    message: "Inventory barcode scanner v2 is now live across all branches.",
    severity: "INFO",
    targetRoute: "DASHBOARD",
    status: "PUBLISHED",
    createdByUid: adminUid,
    createdByEmail: "altavoxtechnologies@gmail.com",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  // Regular users can read global announcements & save own read receipts, but cannot publish/edit/delete
  await assertSucceeds(regularDb.collection("global_announcements").get());
  await assertFails(regularDb.collection("global_announcements").doc("ann_fake").set({
    title: "Fake Alert",
    message: "Unauthorized announcement",
    severity: "CRITICAL",
    targetRoute: "DASHBOARD",
    status: "PUBLISHED",
    createdByUid: BOB_UID,
    createdByEmail: "rival@example.com",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertFails(regularDb.collection("global_announcements").doc("ann_1").update({
    status: "ARCHIVED",
    updatedAt: nowTs(),
  }));
  await assertSucceeds(
    regularDb.collection("users").doc(BOB_UID).collection("announcement_reads").doc("ann_1").set({
      announcementId: "ann_1",
      readAt: nowTs(),
    })
  );
  await assertFails(
    regularDb.collection("users").doc(ALICE_UID).collection("announcement_reads").doc("ann_1").set({
      announcementId: "ann_1",
      readAt: nowTs(),
    })
  );

  // Admin can archive and delete
  await assertSucceeds(annRef.update({ status: "ARCHIVED", updatedAt: nowTs() }));
  await assertSucceeds(annRef.delete());
});

test("POS cashiers can create walk-in profiles but cannot alter another customer’s marketing consent", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const customerPath = (db, id) => db.collection("businesses").doc("biz_1").collection("customers").doc(id);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("customers").doc("cust_existing").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, CASHIER_UID],
      name: "Existing Customer",
      phone: "255712345678",
      email: "",
      category: "Retail",
      priceTier: "RETAIL",
      creditLimitMinor: 0,
      outstandingBalanceMinor: 0,
      loyaltyPoints: 0,
      totalSpentMinor: 0,
      visitCount: 0,
      source: "CRM",
      marketingConsent: false,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    });
  });

  await assertSucceeds(customerPath(cashierDb, "cust_walkin").set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    name: "Walk-in Customer",
    phone: "255712345679",
    email: "",
    category: "Retail",
    priceTier: "RETAIL",
    openingBalanceMinor: 10_000,
    openingBalanceType: "RECEIVABLE",
    creditLimitMinor: 10_000,
    outstandingBalanceMinor: 10_000,
    loyaltyPoints: 0,
    totalSpentMinor: 0,
    visitCount: 0,
    source: "POS_WALKIN",
    marketingConsent: false,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertFails(customerPath(cashierDb, "cust_invalid_opening_balance").set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    name: "Invalid Opening Balance",
    phone: "255712345680",
    email: "",
    category: "Retail",
    priceTier: "RETAIL",
    openingBalanceMinor: -1,
    openingBalanceType: "RECEIVABLE",
    creditLimitMinor: 10_000,
    outstandingBalanceMinor: 0,
    loyaltyPoints: 0,
    totalSpentMinor: 0,
    visitCount: 0,
    source: "CRM",
    marketingConsent: false,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertFails(customerPath(cashierDb, "cust_existing").update({ marketingConsent: true, updatedAt: nowTs() }));
  await assertSucceeds(customerPath(ownerDb, "cust_existing").update({ marketingConsent: true, updatedAt: nowTs() }));
});


test("business owner membership governance fields cannot be changed by owner self-update", async () => {
  await seedBusiness("biz_1", [ALICE_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").collection("members").doc(ALICE_UID).set({
      businessId: "biz_1", ownerId: ALICE_UID, memberUids: [ALICE_UID], userId: ALICE_UID,
      displayName: "Alice Owner", email: "alice@example.com", role: "BUSINESS_OWNER",
      branchId: "", permissions: ["MANAGE_SETTINGS", "MANAGE_EMPLOYEES"], isActive: true,
      createdAt: nowTs(), updatedAt: nowTs(),
    });
  });
  const ownerMember = verifiedAuthContext(ALICE_UID).firestore()
    .collection("businesses").doc("biz_1").collection("members").doc(ALICE_UID);
  await assertFails(ownerMember.update({ isActive: false, updatedAt: nowTs() }));
  await assertFails(ownerMember.update({ role: "CASHIER", updatedAt: nowTs() }));
  await assertFails(ownerMember.update({ permissions: [], updatedAt: nowTs() }));
  await assertSucceeds(ownerMember.update({ displayName: "Alice Updated", updatedAt: nowTs() }));
});

test("Signed-in users can read /platform_releases/android while only verified platform admins can write valid HTTPS manifests", async () => {
  const adminDb = testEnv.authenticatedContext("platform_admin_rel_1", {
    email: "altavoxtechnologies@gmail.com",
    email_verified: true,
    platform_admin: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const regularDb = verifiedAuthContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const validRelease = {
    platform: "android",
    latestVersionCode: 12,
    latestVersionName: "1.1.12",
    minSupportedVersionCode: 2,
    releaseChannel: "MAIN_CI",
    commitSha: "abcdef123456",
    releaseNotes: "Automated release build from main",
    downloadUrl: "https://github.com/altavox/universal-pos/releases/latest",
    playStoreUrl: "https://play.google.com/store/apps/details?id=space.altavox.universalpos",
    publishedBy: "github-actions",
    updatedAt: nowTs(),
  };

  // Unauthenticated and regular users cannot publish releases
  await assertFails(unauthDb.collection("platform_releases").doc("android").set(validRelease));
  await assertFails(regularDb.collection("platform_releases").doc("android").set(validRelease));
  await assertFails(unauthDb.collection("platform_releases").doc("android").get());

  // Platform admin cannot publish unsafe non-HTTPS URLs or invalid versionCode
  await assertFails(adminDb.collection("platform_releases").doc("android").set({
    ...validRelease,
    downloadUrl: "http://insecure.example.com/app.apk",
  }));
  await assertFails(adminDb.collection("platform_releases").doc("android").set({
    ...validRelease,
    latestVersionCode: 0,
  }));

  // Valid manifest write succeeds for platform admin
  await assertSucceeds(adminDb.collection("platform_releases").doc("android").set(validRelease));

  // Regular signed-in user can read it, but cannot modify or delete it
  await assertSucceeds(regularDb.collection("platform_releases").doc("android").get());
  await assertFails(regularDb.collection("platform_releases").doc("android").update({
    latestVersionCode: 99,
    updatedAt: nowTs(),
  }));
  await assertFails(regularDb.collection("platform_releases").doc("android").delete());
});

test("platform admins can update only tenant entitlements and append audit logs", async () => {
  await seedBusiness("biz_1", [ALICE_UID]);
  const adminUid = "entitlement_admin_123";
  const adminDb = testEnv.authenticatedContext(adminUid, {
    email: "yurianarshad@gmail.com",
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const businessRef = adminDb.collection("businesses").doc("biz_1");

  await assertSucceeds(businessRef.update({
    subscriptionTier: "ENTERPRISE",
    isSuspended: true,
    enableHrPayroll: true,
    enableAssets: true,
    enableFleet: false,
    enableProjects: true,
    enableQuality: false,
    enableManufacturingBom: true,
    updatedAt: nowTs(),
  }));
  await assertFails(businessRef.update({ name: "Changed by platform admin", updatedAt: nowTs() }));
  await assertFails(ownerDb.collection("businesses").doc("biz_1").update({
    subscriptionTier: "FREE",
    updatedAt: nowTs(),
  }));

  await assertSucceeds(
    businessRef.collection("audit_logs").doc("admin_entitlement_change").set({
      businessId: "biz_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      actorUid: adminUid,
      actorName: "Platform Admin",
      actorRole: "PLATFORM_SUPER_ADMIN",
      action: "UPDATE_TENANT_ENTITLEMENTS",
      entityType: "BUSINESS",
      entityId: "biz_1",
      details: "Updated tenant entitlements",
      branchId: "",
      createdAt: nowTs(),
    })
  );
});

test("only verified Email, Phone Auth, and Google Sign-In satisfy isSignedIn while unverified password and removed OAuth providers are blocked", async () => {
  await seedBusiness("biz_1", [ALICE_UID]);

  const verifiedPasswordDb = testEnv.authenticatedContext(ALICE_UID, {
    email_verified: true,
    firebase: { sign_in_provider: "password" },
  }).firestore();
  await assertSucceeds(verifiedPasswordDb.collection("businesses").doc("biz_1").get());

  const googleDb = testEnv.authenticatedContext(ALICE_UID, {
    email_verified: false,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  await assertSucceeds(googleDb.collection("businesses").doc("biz_1").get());

  const phoneDb = testEnv.authenticatedContext(ALICE_UID, {
    email_verified: false,
    phone_number: "+255712345678",
    firebase: { sign_in_provider: "phone" },
  }).firestore();
  await assertSucceeds(phoneDb.collection("businesses").doc("biz_1").get());

  const unverifiedPasswordDb = testEnv.authenticatedContext(ALICE_UID, {
    email_verified: false,
    firebase: { sign_in_provider: "password" },
  }).firestore();
  await assertFails(unverifiedPasswordDb.collection("businesses").doc("biz_1").get());

  for (const removedProvider of ["github.com", "facebook.com", "microsoft.com", "apple.com", "twitter.com"]) {
    const removedDb = testEnv.authenticatedContext(ALICE_UID, {
      email_verified: false,
      firebase: { sign_in_provider: removedProvider },
    }).firestore();
    await assertFails(removedDb.collection("businesses").doc("biz_1").get());
  }
});

test("ERP HR, Payroll, Assets, Fleet, Projects, Quality, and Vault collections enforce tenant isolation and RBAC", async () => {
  const members = [ALICE_UID, CASHIER_UID];
  await seedBusiness("biz_1", members);
  await seedBusiness("biz_other", [BOB_UID]);

  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const rivalDb = verifiedAuthContext(BOB_UID).firestore();
  const ownerBiz = ownerDb.collection("businesses").doc("biz_1");
  const cashierBiz = cashierDb.collection("businesses").doc("biz_1");
  const rivalBiz = rivalDb.collection("businesses").doc("biz_1");

  const tenantFields = {
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: members,
  };

  // Employees
  await assertSucceeds(ownerBiz.collection("employees").doc("emp_1").set({
    ...tenantFields,
    staffUid: CASHIER_UID,
    employeeCode: "EMP-001",
    fullName: "Carol Cashier",
    phone: "+255711111111",
    email: "carol@karibu.co.tz",
    department: "Sales",
    jobTitle: "Cashier",
    branchId: "br_1",
    basicSalaryMinor: 50000000,
    allowancesMinor: 5000000,
    tinNumber: "",
    nssfNumber: "",
    employmentType: "FULL_TIME",
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertFails(cashierBiz.collection("employees").doc("emp_2").set({
    ...tenantFields,
    staffUid: "",
    employeeCode: "EMP-002",
    fullName: "Unauthorized Staff",
    phone: "",
    email: "",
    department: "Sales",
    jobTitle: "Clerk",
    branchId: "br_1",
    basicSalaryMinor: 100000,
    allowancesMinor: 0,
    tinNumber: "",
    nssfNumber: "",
    employmentType: "FULL_TIME",
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("employees").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertFails(rivalBiz.collection("employees").where("memberUids", "array-contains", BOB_UID).get());

  // Attendance Logs (any active member can log own attendance; immutable)
  await assertSucceeds(cashierBiz.collection("attendance_logs").doc("att_1").set({
    ...tenantFields,
    employeeId: "emp_1",
    employeeName: "Carol Cashier",
    dateIso: "2026-12-07",
    checkInLabel: "08:00",
    checkOutLabel: "17:00",
    hoursWorked: 8,
    overtimeHours: 0,
    status: "PRESENT",
    notes: "On time",
    createdByUid: CASHIER_UID,
    createdAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("attendance_logs").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertFails(ownerBiz.collection("attendance_logs").doc("att_1").update({ notes: "Tampered" }));

  // Leave Requests (member creates PENDING; only HR/Settings/Owner approves/rejects)
  await assertSucceeds(cashierBiz.collection("leave_requests").doc("leave_1").set({
    ...tenantFields,
    employeeId: "emp_1",
    employeeName: "Carol Cashier",
    leaveType: "ANNUAL",
    startDateIso: "2026-12-20",
    endDateIso: "2026-12-24",
    daysCount: 5,
    reason: "Family travel",
    status: "PENDING",
    reviewedByName: "",
    createdByUid: CASHIER_UID,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertFails(cashierBiz.collection("leave_requests").doc("leave_1").update({
    status: "APPROVED",
    reviewedByName: "Carol Cashier",
    updatedAt: nowTs(),
  }));
  await assertSucceeds(ownerBiz.collection("leave_requests").doc("leave_1").update({
    status: "APPROVED",
    reviewedByName: "Alice Owner",
    updatedAt: nowTs(),
  }));

  // Payroll Runs (restricted to HR/Finance/Owner; Cashier cannot list/get/create)
  await assertSucceeds(ownerBiz.collection("payroll_runs").doc("pay_1").set({
    ...tenantFields,
    periodLabel: "2026-12",
    currency: "TZS",
    employeeCount: 1,
    grossPayMinor: 55000000,
    payeMinor: 3500000,
    nssfEmployeeMinor: 5500000,
    nssfEmployerMinor: 5500000,
    sdlMinor: 1925000,
    wcfMinor: 275000,
    netPayMinor: 46000000,
    totalEmployerCostMinor: 62700000,
    journalEntryId: "je_pay_1",
    status: "POSTED",
    runByUid: ALICE_UID,
    runByName: "Alice Owner",
    createdAt: nowTs(),
  }));
  await assertSucceeds(ownerBiz.collection("payroll_runs").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(cashierBiz.collection("payroll_runs").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertFails(cashierBiz.collection("payroll_runs").doc("pay_1").get());

  // Fixed Assets & Maintenance
  await assertSucceeds(ownerBiz.collection("fixed_assets").doc("ast_1").set({
    ...tenantFields,
    assetTag: "AST-001",
    name: "Thermal POS Printer",
    category: "Equipment",
    branchId: "br_1",
    assignedToName: "Front Desk",
    acquisitionDateIso: "2026-01-10",
    purchaseCostMinor: 45000000,
    salvageValueMinor: 5000000,
    usefulLifeMonths: 36,
    method: "STRAIGHT_LINE",
    annualRateBps: 2500,
    accumulatedDepreciationMinor: 0,
    netBookValueMinor: 45000000,
    lastDepreciatedPeriod: "",
    status: "ACTIVE",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("fixed_assets").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertSucceeds(cashierBiz.collection("asset_maintenance").doc("maint_1").set({
    ...tenantFields,
    assetId: "ast_1",
    assetName: "Thermal POS Printer",
    serviceDateIso: "2026-12-07",
    description: "Cleaned print head",
    costMinor: 1500000,
    vendorName: "TechCare Ltd",
    nextDueDateIso: "2027-06-07",
    status: "COMPLETED",
    recordedByUid: CASHIER_UID,
    createdAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("asset_maintenance").where("memberUids", "array-contains", CASHIER_UID).get());

  // Fleet Vehicles & Logs
  await assertSucceeds(ownerBiz.collection("fleet_vehicles").doc("veh_1").set({
    ...tenantFields,
    plateNumber: "T123ABC",
    makeModel: "Toyota Hiace",
    vehicleType: "Delivery Van",
    branchId: "br_1",
    driverName: "Juma Driver",
    currentOdometerKm: 12000,
    nextServiceOdometerKm: 17000,
    status: "AVAILABLE",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("fleet_vehicles").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertSucceeds(cashierBiz.collection("fleet_logs").doc("flog_1").set({
    ...tenantFields,
    vehicleId: "veh_1",
    plateNumber: "T123ABC",
    logType: "FUEL",
    dateIso: "2026-12-07",
    routeOrStation: "Arusha Depot",
    distanceKm: 120,
    fuelLiters: 18.5,
    costMinor: 5500000,
    notes: "Full tank",
    recordedByUid: CASHIER_UID,
    createdAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("fleet_logs").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertSucceeds(cashierBiz.collection("fleet_vehicles").doc("veh_1").update({
    currentOdometerKm: 12120,
    nextServiceOdometerKm: 17000,
    status: "AVAILABLE",
    updatedAt: nowTs(),
  }));

  // Projects & Tasks
  await assertSucceeds(ownerBiz.collection("projects").doc("prj_1").set({
    ...tenantFields,
    projectCode: "PRJ-01",
    name: "Branch Fitout",
    clientName: "Internal",
    branchId: "br_1",
    managerName: "Alice Owner",
    budgetMinor: 500000000,
    spentCostMinor: 0,
    billedMinor: 0,
    startDateIso: "2026-12-01",
    dueDateIso: "2027-01-31",
    status: "ACTIVE",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("projects").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertSucceeds(cashierBiz.collection("project_tasks").doc("tsk_1").set({
    ...tenantFields,
    projectId: "prj_1",
    title: "Install counter wiring",
    assigneeName: "Carol Cashier",
    estimatedCostMinor: 25000000,
    actualCostMinor: 0,
    dueDateIso: "2026-12-12",
    status: "TODO",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("project_tasks").where("memberUids", "array-contains", CASHIER_UID).get());

  // Quality Inspections (create + update preserving createdAt)
  const qcCreated = nowTs();
  await assertSucceeds(ownerBiz.collection("quality_inspections").doc("qc_1").set({
    ...tenantFields,
    inspectionType: "INCOMING_GRN",
    referenceNumber: "GRN-100",
    productName: "A4 Paper Box",
    inspectorName: "Alice Owner",
    inspectedQty: 50,
    defectQty: 0,
    status: "PASSED",
    findings: "All cartons intact",
    createdByUid: ALICE_UID,
    createdAt: qcCreated,
    updatedAt: nowTs(),
  }));
  await assertSucceeds(ownerBiz.collection("quality_inspections").doc("qc_1").update({
    status: "HOLD",
    defectQty: 2,
    findings: "2 cartons damp",
    updatedAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("quality_inspections").where("memberUids", "array-contains", CASHIER_UID).get());

  // Business Vault Goals
  await assertSucceeds(ownerBiz.collection("vault_goals").doc("vault_1").set({
    ...tenantFields,
    title: "TRA VAT Reserve",
    category: "TAX_RESERVE",
    targetAmountMinor: 100000000,
    savedAmountMinor: 25000000,
    unlockDateIso: "2026-12-20",
    lockedUntilGoal: true,
    status: "ACTIVE",
    lastContributionMethod: "CASH",
    notes: "Monthly VAT reserve",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(cashierBiz.collection("vault_goals").where("memberUids", "array-contains", CASHIER_UID).get());
  await assertFails(cashierBiz.collection("vault_goals").doc("vault_2").set({
    ...tenantFields,
    title: "Unauthorized Goal",
    category: "CUSTOM",
    targetAmountMinor: 100000,
    savedAmountMinor: 0,
    unlockDateIso: "",
    lockedUntilGoal: false,
    status: "ACTIVE",
    lastContributionMethod: "CASH",
    notes: "",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
});

test("Staff Governance invitations, user_invitations, role_templates, and devices support atomic acceptance", async () => {
  await seedBusiness("biz_1", [ALICE_UID]);
  const crypto = require("node:crypto");
  const inviteeEmail = "erin.staff@karibu.co.tz";
  const emailHash = crypto.createHash("sha256").update(inviteeEmail).digest("hex");

  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const erinDb = testEnv.authenticatedContext(STAFF_TARGET_UID, {
    email: inviteeEmail,
    email_verified: true,
    firebase: { sign_in_provider: "password" },
  }).firestore();
  const rivalDb = verifiedAuthContext(BOB_UID).firestore();

  const invitePayload = {
    businessId: "biz_1",
    businessName: "Karibu Mart",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    inviteeEmail,
    inviteeEmailHash: emailHash,
    inviteeName: "Erin Staff",
    role: "CASHIER",
    branchId: "br_1",
    permissions: ["VIEW_SALES", "CREATE_SALES"],
    status: "PENDING",
    invitedByUid: ALICE_UID,
    invitedByName: "Alice Owner",
    acceptedByUid: "",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  };

  // Owner creates business invitation + user_invitations mirror
  await assertSucceeds(ownerDb.collection("businesses").doc("biz_1").collection("invitations").doc("inv_1").set(invitePayload));
  await assertSucceeds(ownerDb.collection("user_invitations").doc(emailHash).collection("items").doc("inv_1").set(invitePayload));

  // Role templates
  await assertSucceeds(ownerDb.collection("businesses").doc("biz_1").collection("role_templates").doc("tpl_1").set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    name: "Shift Cashier",
    description: "Front counter POS access",
    baseRole: "CASHIER",
    permissions: ["VIEW_SALES", "CREATE_SALES"],
    createdByUid: ALICE_UID,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  // Invitee lists own inbox; rival cannot
  await assertSucceeds(erinDb.collection("user_invitations").doc(emailHash).collection("items").where("inviteeEmail", "==", inviteeEmail).get());
  await assertFails(rivalDb.collection("user_invitations").doc(emailHash).collection("items").where("inviteeEmail", "==", inviteeEmail).get());

  // Invitee accepts invitation via atomic batch (invitations + user_invitations + businesses + members)
  const batch = erinDb.batch();
  const bizRef = erinDb.collection("businesses").doc("biz_1");
  batch.update(bizRef.collection("invitations").doc("inv_1"), {
    status: "ACCEPTED",
    acceptedByUid: STAFF_TARGET_UID,
    memberUids: [ALICE_UID, STAFF_TARGET_UID],
    updatedAt: nowTs(),
  });
  batch.update(erinDb.collection("user_invitations").doc(emailHash).collection("items").doc("inv_1"), {
    status: "ACCEPTED",
    acceptedByUid: STAFF_TARGET_UID,
    updatedAt: nowTs(),
  });
  batch.update(bizRef, {
    memberUids: [ALICE_UID, STAFF_TARGET_UID],
    updatedAt: nowTs(),
  });
  batch.set(bizRef.collection("members").doc(STAFF_TARGET_UID), {
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, STAFF_TARGET_UID],
    userId: STAFF_TARGET_UID,
    displayName: "Erin Staff",
    email: inviteeEmail,
    role: "CASHIER",
    branchId: "br_1",
    permissions: ["VIEW_SALES", "CREATE_SALES"],
    acceptedInviteId: "inv_1",
    isActive: true,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  });
  await assertSucceeds(batch.commit());

  // Registered devices: active member registers own device; owner revokes it
  await assertSucceeds(erinDb.collection("businesses").doc("biz_1").collection("devices").doc("dev_erin_1").set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, STAFF_TARGET_UID],
    deviceId: "dev_erin_1",
    deviceName: "Sunmi V2 Pro",
    osVersion: "Android 14",
    appVersion: "1.0.0",
    userId: STAFF_TARGET_UID,
    userName: "Erin Staff",
    branchId: "br_1",
    status: "ACTIVE",
    isRevoked: false,
    revokedByUid: "",
    revokedReason: "",
    lastActiveEpochMs: Date.now(),
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(erinDb.collection("businesses").doc("biz_1").collection("devices").where("memberUids", "array-contains", STAFF_TARGET_UID).get());
  await assertSucceeds(ownerDb.collection("businesses").doc("biz_1").collection("devices").doc("dev_erin_1").update({
    status: "REVOKED",
    isRevoked: true,
    revokedByUid: ALICE_UID,
    revokedReason: "Shift ended",
    updatedAt: nowTs(),
  }));
});

test("Product catalog allows owner imageUrl create/update with compact data URI and rejects oversized payloads or unauthorized users", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const rivalDb = verifiedAuthContext(BOB_UID).firestore();
  const prodRef = ownerDb.collection("businesses").doc("biz_1").collection("products").doc("env_a4");
  const created = nowTs();

  await assertSucceeds(prodRef.set({
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    branchId: "br_1",
    warehouseId: "",
    itemType: "PRODUCT",
    description: "",
    name: "Printing Envelope A4",
    sku: "SKU-6838",
    barcode: "",
    hsnCode: "",
    mrpMinor: 0,
    category: "General",
    brand: "Generic",
    variantName: "",
    size: "",
    color: "",
    weightOrMeasure: "",
    unit: "Pcs",
    purchasePriceMinor: 300,
    sellingPriceMinor: 500,
    wholesalePriceMinor: 450,
    taxRateBps: 1800,
    taxCalculationType: "PERCENTAGE",
    fixedTaxMinorPerUnit: 0,
    stockQty: 10,
    minStockLevel: 5,
    damagedQty: 0,
    expiredQty: 0,
    batchNumber: "",
    serialNumber: "",
    warrantyMonths: 0,
    expiryDateIso: "",
    requiresPrescription: false,
    manufacturer: "",
    registrationRef: "",
    isQuarantined: false,
    imageUrl: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
    isActive: true,
    createdAt: created,
    updatedAt: created,
  }));

  await assertSucceeds(prodRef.update({
    imageUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/env.jpg?alt=media",
    updatedAt: nowTs(),
  }));

  await assertSucceeds(prodRef.update({
    imageUrl: "data:image/jpeg;base64," + "A".repeat(10000),
    updatedAt: nowTs(),
  }));

  await assertFails(prodRef.update({
    imageUrl: "data:image/jpeg;base64," + "A".repeat(120001),
    updatedAt: nowTs(),
  }));

  await assertFails(cashierDb.collection("businesses").doc("biz_1").collection("products").doc("env_a4").update({
    imageUrl: "https://example.com/hijack.jpg",
    updatedAt: nowTs(),
  }));

  await assertFails(rivalDb.collection("businesses").doc("biz_1").collection("products").doc("env_a4").update({
    imageUrl: "https://example.com/hijack.jpg",
    updatedAt: nowTs(),
  }));

  await assertSucceeds(prodRef.update({
    imageUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/users%2F" + ALICE_UID + "%2Fbusinesses%2Fbiz_1%2Fcatalog%2Fenv_a4%2Fimg_1.jpg?alt=media",
    imageStoragePath: "users/" + ALICE_UID + "/businesses/biz_1/catalog/env_a4/img_1.jpg",
    imageStatus: "SYNCED",
    imageUpdatedEpochMs: 1700000000123,
    updatedAt: nowTs(),
  }));

  await assertFails(prodRef.update({
    imageStoragePath: "x".repeat(513),
    updatedAt: nowTs(),
  }));

  await assertFails(prodRef.update({
    imageUpdatedEpochMs: -1,
    updatedAt: nowTs(),
  }));
});

test("Multi-branch stock_transfers enforce state machine, permissions, branch existence, and audit immutability", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const rivalDb = verifiedAuthContext(BOB_UID).firestore();
  const bizRef = ownerDb.collection("businesses").doc("biz_1");

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminBiz = ctx.firestore().collection("businesses").doc("biz_1");
    await adminBiz.collection("branches").doc("br_1").set({
      businessId: "biz_1", ownerId: ALICE_UID, memberUids: [ALICE_UID, CASHIER_UID],
      name: "HQ Branch", code: "HQ-01", isMain: true, isActive: true, createdAt: nowTs(), updatedAt: nowTs(),
    });
    await adminBiz.collection("branches").doc("br_2").set({
      businessId: "biz_1", ownerId: ALICE_UID, memberUids: [ALICE_UID, CASHIER_UID],
      name: "Arusha Branch", code: "ARU-02", isMain: false, isActive: true, createdAt: nowTs(), updatedAt: nowTs(),
    });
  });

  const trfRef = bizRef.collection("stock_transfers").doc("trf_001");
  const baseTransfer = {
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
    transferNumber: "TRF-2026-0001-001",
    sourceBranchId: "br_1",
    sourceBranchName: "HQ Branch",
    sourceWarehouseId: "",
    targetBranchId: "br_2",
    targetBranchName: "Arusha Branch",
    targetWarehouseId: "",
    status: "REQUESTED",
    items: [
      {
        sourceProductId: "prd_1",
        targetProductId: "",
        sku: "CEM-50",
        productName: "Simba Cement 50kg",
        unit: "Bag",
        requestedQty: 15,
        dispatchedQty: 0,
        receivedQty: 0,
        unitCostMinor: 15000,
      },
    ],
    totalRequestedQty: 15,
    totalDispatchedQty: 0,
    totalReceivedQty: 0,
    reason: "Branch replenishment",
    notes: "Urgent dispatch",
    discrepancyNote: "",
    requestedByUid: ALICE_UID,
    requestedByName: "Alice",
    approvedByUid: "",
    approvedByName: "",
    dispatchedByUid: "",
    dispatchedByName: "",
    receivedByUid: "",
    receivedByName: "",
    cancelledOrRejectedByUid: "",
    cancelledOrRejectedByName: "",
    requestedEpochMs: Date.now(),
    dispatchedEpochMs: 0,
    receivedEpochMs: 0,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  };

  // Cashier without MANAGE_INVENTORY cannot create transfer requests
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1").collection("stock_transfers").doc("trf_cashier").set({
      ...baseTransfer,
      requestedByUid: CASHIER_UID,
    })
  );

  // Rival outside tenant cannot read or write
  await assertFails(
    rivalDb.collection("businesses").doc("biz_1").collection("stock_transfers").doc("trf_rival").set({
      ...baseTransfer,
      requestedByUid: BOB_UID,
    })
  );

  // Same source & target branch rejected
  await assertFails(
    bizRef.collection("stock_transfers").doc("trf_same").set({
      ...baseTransfer,
      targetBranchId: "br_1",
    })
  );

  // Non-existent branch rejected
  await assertFails(
    bizRef.collection("stock_transfers").doc("trf_ghost_br").set({
      ...baseTransfer,
      targetBranchId: "br_missing",
    })
  );

  // Cannot skip directly to RECEIVED on create
  await assertFails(
    bizRef.collection("stock_transfers").doc("trf_skip").set({
      ...baseTransfer,
      status: "RECEIVED",
      totalDispatchedQty: 15,
      totalReceivedQty: 15,
    })
  );

  // Valid create by owner (REQUESTED)
  await assertSucceeds(trfRef.set(baseTransfer));

  // Tenant-scoped list query succeeds for member; rival fails
  await assertSucceeds(
    cashierDb.collection("businesses").doc("biz_1").collection("stock_transfers")
      .where("memberUids", "array-contains", CASHIER_UID).get()
  );
  await assertFails(
    rivalDb.collection("businesses").doc("biz_1").collection("stock_transfers")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  // Cannot jump REQUESTED -> RECEIVED without dispatch
  await assertFails(trfRef.update({
    status: "RECEIVED",
    totalReceivedQty: 15,
    receivedByUid: ALICE_UID,
    updatedAt: nowTs(),
  }));

  // Approve REQUESTED -> APPROVED
  await assertSucceeds(trfRef.update({
    status: "APPROVED",
    approvedByUid: ALICE_UID,
    approvedByName: "Alice",
    notes: "Approved by HQ",
    updatedAt: nowTs(),
  }));

  // Dispatch APPROVED -> IN_TRANSIT
  await assertSucceeds(trfRef.update({
    status: "IN_TRANSIT",
    items: [{ ...baseTransfer.items[0], dispatchedQty: 15 }],
    totalDispatchedQty: 15,
    dispatchedByUid: ALICE_UID,
    dispatchedByName: "Alice",
    dispatchedEpochMs: Date.now(),
    updatedAt: nowTs(),
  }));

  // Receive IN_TRANSIT -> RECEIVED (with partial receipt / shortage note)
  await assertSucceeds(trfRef.update({
    status: "RECEIVED",
    items: [{ ...baseTransfer.items[0], dispatchedQty: 15, receivedQty: 14 }],
    totalReceivedQty: 14,
    receivedByUid: ALICE_UID,
    receivedByName: "Alice",
    receivedEpochMs: Date.now(),
    discrepancyNote: "1 bag torn in transit",
    updatedAt: nowTs(),
  }));

  // Terminal state lock: RECEIVED transfer cannot be mutated or deleted
  await assertFails(trfRef.update({
    status: "CANCELLED",
    cancelledOrRejectedByUid: ALICE_UID,
    updatedAt: nowTs(),
  }));
  await assertFails(trfRef.delete());
});

test("Customer credit profiles, debt reminders, promises to pay, follow-ups, and atomic payment reversals", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const rivalDb = verifiedAuthContext(BOB_UID).firestore();
  const ownerBiz = ownerDb.collection("businesses").doc("biz_1");
  const cashierBiz = cashierDb.collection("businesses").doc("biz_1");
  const rivalBiz = rivalDb.collection("businesses").doc("biz_1");

  const tenantFields = {
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
  };

  // 1. Business reminder policy settings
  await assertSucceeds(ownerBiz.update({
    debtReminderLockScreenMasked: false,
    debtReminderQuietStartHour: 22,
    debtReminderQuietEndHour: 6,
    debtOverdueGraceDays: 3,
    defaultCreditTermsDays: 14,
    debtReminderTemplateEn: "Hi {customerName}, balance {amount} for {invoiceRef} due {dueDate}.",
    debtReminderTemplateSw: "Habari {customerName}, salio {amount} ({invoiceRef}) tarehe {dueDate}.",
    updatedAt: nowTs(),
  }));
  await assertFails(ownerBiz.update({
    debtReminderQuietStartHour: 25,
    updatedAt: nowTs(),
  }));

  // 2. Customer credit profile + recovery updates (marketingConsent still owner-only)
  const custRef = ownerBiz.collection("customers").doc("cust_john");
  await assertSucceeds(custRef.set({
    ...tenantFields,
    name: "John Mwangi",
    phone: "255712345678",
    normalizedPhone: "255712345678",
    secondaryPhone: "",
    email: "",
    address: "Kariakoo",
    category: "Retail",
    customerType: "REGULAR",
    priceTier: "RETAIL",
    openingBalanceMinor: 0,
    openingBalanceType: "RECEIVABLE",
    creditEligible: true,
    creditLimitMinor: 50000,
    outstandingBalanceMinor: 1500,
    loyaltyPoints: 0,
    totalSpentMinor: 2000,
    totalPaymentsMinor: 500,
    lastPaymentEpochMs: 0,
    lastPurchaseEpochMs: Date.now(),
    preferredContactMethod: "WHATSAPP",
    notes: "Steady customer",
    status: "ACTIVE",
    recoveryStage: "ON_TIME",
    isDisputed: false,
    visitCount: 1,
    visitCountInitialized: true,
    source: "CRM",
    marketingConsent: false,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  await assertFails(cashierBiz.collection("customers").doc("cust_john").update({
    marketingConsent: true,
    updatedAt: nowTs(),
  }));

  // 3. Partial-payment credit sale + installment settlement + atomic reversal
  const saleRef = ownerBiz.collection("sales").doc("sale_credit_1");
  await assertSucceeds(saleRef.set({
    ...tenantFields,
    receiptNumber: "INV-5001",
    invoicePrefix: "INV",
    idempotencyKey: "idem_sale_credit_1",
    branchId: "br_1",
    cashierUid: ALICE_UID,
    cashierName: "Alice",
    customerId: "cust_john",
    customerName: "John Mwangi",
    customerPhone: "+255712345678",
    status: "COMPLETED",
    paymentStatus: "PARTIALLY_PAID",
    dueDateIso: "2026-12-20",
    reminderAtEpochMs: Date.now() + 86400000,
    subtotalMinor: 2000,
    discountMinor: 0,
    taxMinor: 0,
    totalMinor: 2000,
    paidMinor: 500,
    dueAmountMinor: 1500,
    balanceDueMinor: 1500,
    balanceMinor: 1500,
    changeDueMinor: 0,
    refundedMinor: 0,
    costOfGoodsMinor: 1200,
    paymentSummary: "Cash 500 + Customer Credit 1500",
    syncStatus: "SYNCHRONIZED",
    items: [{ productId: "p1", name: "Photocopy", qty: 10, unitPriceMinor: 200 }],
    notes: "",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  // Settle 500 TZS installment on sale_credit_1 & cust_john
  const ppRef = ownerBiz.collection("party_payments").doc("pp_inst_1");
  const settleBatch = ownerDb.batch();
  settleBatch.set(ppRef, {
    ...tenantFields,
    direction: "IN",
    partyType: "CUSTOMER",
    partyId: "cust_john",
    partyName: "John Mwangi",
    branchId: "br_1",
    receiptNumber: "PI-9001",
    method: "MPESA",
    bankAccountId: "",
    referenceNo: "MPESA-XYZ",
    linkedDocId: "",
    invoiceAllocations: [{ docId: "sale_credit_1", receiptNumber: "INV-5001", allocatedMinor: 500 }],
    amountMinor: 500,
    notes: "Installment",
    idempotencyKey: "idem_pp_inst_1",
    status: "CONFIRMED",
    isReversalEntry: false,
    reversalDocId: "",
    reversedByUid: "",
    reversedByName: "",
    reversedAtEpochMs: 0,
    reversalReason: "",
    recordedByUid: ALICE_UID,
    recordedByName: "Alice",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  });
  settleBatch.update(saleRef, {
    paidMinor: 1000,
    dueAmountMinor: 1000,
    balanceDueMinor: 1000,
    balanceMinor: 1000,
    paymentStatus: "PARTIALLY_PAID",
    updatedAt: nowTs(),
  });
  settleBatch.update(custRef, {
    outstandingBalanceMinor: 1000,
    totalPaymentsMinor: 1000,
    lastPaymentEpochMs: Date.now(),
    updatedAt: nowTs(),
  });
  await assertSucceeds(settleBatch.commit());

  // Negative: orphan mark-REVERSED without compensating reversal doc MUST FAIL
  await assertFails(ppRef.update({
    status: "REVERSED",
    reversalDocId: "pp_missing_rev",
    reversedByUid: ALICE_UID,
    reversedByName: "Alice",
    reversedAtEpochMs: Date.now(),
    reversalReason: "Attempt without compensating entry",
    updatedAt: nowTs(),
  }));

  // Negative: cashier without REVERSE_PAYMENTS cannot reverse
  const cashierRevBatch = cashierDb.batch();
  cashierRevBatch.update(cashierBiz.collection("party_payments").doc("pp_inst_1"), {
    status: "REVERSED",
    reversalDocId: "pp_rev_cashier",
    reversedByUid: CASHIER_UID,
    reversedByName: "Carol",
    reversedAtEpochMs: Date.now(),
    reversalReason: "Cashier self-reversal",
    updatedAt: nowTs(),
  });
  cashierRevBatch.set(cashierBiz.collection("party_payments").doc("pp_rev_cashier"), {
    ...tenantFields,
    direction: "IN",
    partyType: "CUSTOMER",
    partyId: "cust_john",
    partyName: "John Mwangi",
    branchId: "br_1",
    receiptNumber: "REV-PI-9001",
    method: "MPESA",
    amountMinor: 500,
    status: "CONFIRMED",
    isReversalEntry: true,
    reversalDocId: "pp_inst_1",
    reversedByUid: CASHIER_UID,
    reversedByName: "Carol",
    reversedAtEpochMs: Date.now(),
    reversalReason: "Cashier self-reversal",
    recordedByUid: CASHIER_UID,
    recordedByName: "Carol",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  });
  await assertFails(cashierRevBatch.commit());

  // Positive: Owner atomically reverses pp_inst_1 + creates compensating entry + restores sale & customer
  const revRef = ownerBiz.collection("party_payments").doc("pp_rev_1");
  const revBatch = ownerDb.batch();
  revBatch.update(ppRef, {
    status: "REVERSED",
    reversalDocId: "pp_rev_1",
    reversedByUid: ALICE_UID,
    reversedByName: "Alice",
    reversedAtEpochMs: Date.now(),
    reversalReason: "Duplicate M-Pesa receipt",
    updatedAt: nowTs(),
  });
  revBatch.set(revRef, {
    ...tenantFields,
    direction: "IN",
    partyType: "CUSTOMER",
    partyId: "cust_john",
    partyName: "John Mwangi",
    branchId: "br_1",
    receiptNumber: "REV-PI-9001",
    method: "MPESA",
    bankAccountId: "",
    referenceNo: "PI-9001",
    linkedDocId: "pp_inst_1",
    invoiceAllocations: [{ docId: "sale_credit_1", receiptNumber: "INV-5001", allocatedMinor: 500 }],
    amountMinor: 500,
    notes: "Reversal: Duplicate M-Pesa receipt",
    idempotencyKey: "rev_pp_inst_1",
    status: "CONFIRMED",
    isReversalEntry: true,
    reversalDocId: "pp_inst_1",
    reversedByUid: ALICE_UID,
    reversedByName: "Alice",
    reversedAtEpochMs: Date.now(),
    reversalReason: "Duplicate M-Pesa receipt",
    recordedByUid: ALICE_UID,
    recordedByName: "Alice",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  });
  revBatch.update(saleRef, {
    paidMinor: 500,
    dueAmountMinor: 1500,
    balanceDueMinor: 1500,
    balanceMinor: 1500,
    paymentStatus: "PARTIALLY_PAID",
    updatedAt: nowTs(),
  });
  revBatch.update(custRef, {
    outstandingBalanceMinor: 1500,
    totalPaymentsMinor: 500,
    updatedAt: nowTs(),
  });
  await assertSucceeds(revBatch.commit());

  // Double reversal & delete are blocked
  await assertFails(ppRef.delete());
  await assertFails(revRef.delete());

  // 4. Debt reminders, Promises to Pay, and immutable Follow-up Logs
  const remRef = ownerBiz.collection("debt_reminders").doc("rem_1");
  await assertSucceeds(remRef.set({
    ...tenantFields,
    customerId: "cust_john",
    customerName: "John Mwangi",
    customerPhone: "+255712345678",
    saleId: "sale_credit_1",
    receiptNumber: "INV-5001",
    title: "Payment Reminder",
    message: "Please settle TZS 1,500",
    channel: "WHATSAPP",
    scheduledEpochMs: Date.now() + 3600000,
    dueDateIso: "2026-12-20",
    amountDueMinor: 1500,
    status: "SCHEDULED",
    snoozedUntilEpochMs: 0,
    createdByUid: ALICE_UID,
    createdByName: "Alice",
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(remRef.update({
    status: "SNOOZED",
    snoozedUntilEpochMs: Date.now() + 7200000,
    updatedAt: nowTs(),
  }));
  await assertFails(remRef.delete());
  await assertFails(rivalBiz.collection("debt_reminders").doc("rem_1").get());

  const ptpRef = ownerBiz.collection("promises_to_pay").doc("ptp_1");
  await assertSucceeds(ptpRef.set({
    ...tenantFields,
    customerId: "cust_john",
    customerName: "John Mwangi",
    saleId: "sale_credit_1",
    receiptNumber: "INV-5001",
    promisedAmountMinor: 1500,
    fulfilledAmountMinor: 0,
    promisedDateIso: "2026-12-22",
    status: "OPEN",
    note: "Will send Friday",
    createdByUid: ALICE_UID,
    createdByName: "Alice",
    resolvedAtEpochMs: 0,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));
  await assertSucceeds(ptpRef.update({
    customerName: "John Mwangi",
    saleId: "sale_credit_1",
    receiptNumber: "INV-5001",
    promisedAmountMinor: 1500,
    fulfilledAmountMinor: 1500,
    promisedDateIso: "2026-12-22",
    status: "KEPT",
    note: "Settled on time",
    createdByName: "Alice",
    resolvedAtEpochMs: Date.now(),
    updatedAt: nowTs(),
  }));
  await assertFails(ptpRef.delete());

  const fuRef = ownerBiz.collection("debt_follow_ups").doc("fu_1");
  await assertSucceeds(fuRef.set({
    ...tenantFields,
    customerId: "cust_john",
    customerName: "John Mwangi",
    saleId: "sale_credit_1",
    channel: "CALL",
    outcome: "SPOKE_WITH_CUSTOMER",
    recoveryStage: "GENTLE_REMINDER",
    messagePreview: "",
    note: "Customer confirmed payout Friday",
    performedByUid: ALICE_UID,
    performedByName: "Alice",
    actionEpochMs: Date.now(),
    createdAt: nowTs(),
  }));
  await assertFails(fuRef.update({ note: "Tampered" }));
  await assertFails(fuRef.delete());
});

test("POS checkout creates name-only or phone walk-in customer, updates visit stats, and issues repeat-visit coupon atomically", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1").update({
      repeatVisitCouponEveryN: 1,
      repeatVisitCouponPercent: 5,
    });
  });

  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const tenantFields = {
    businessId: "biz_1",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, CASHIER_UID],
  };

  // 1. Name-only walk-in customer creation (matches PosRepository.saveCustomer)
  const nameOnlyRef = ownerDb.collection("businesses").doc("biz_1").collection("customers").doc("cust_nameonly_1");
  await assertSucceeds(nameOnlyRef.set({
    ...tenantFields,
    name: "Juma",
    phone: "",
    normalizedPhone: "",
    secondaryPhone: "",
    email: "",
    address: "",
    category: "Retail",
    customerType: "RETAIL",
    priceTier: "RETAIL",
    openingBalanceMinor: 0,
    openingBalanceType: "RECEIVABLE",
    creditEligible: true,
    creditLimitMinor: 0,
    outstandingBalanceMinor: 0,
    loyaltyPoints: 0,
    totalSpentMinor: 0,
    totalPaymentsMinor: 0,
    lastPaymentEpochMs: 0,
    lastPurchaseEpochMs: 0,
    preferredContactMethod: "WHATSAPP",
    notes: "",
    status: "ACTIVE",
    recoveryStage: "ON_TIME",
    isDisputed: false,
    visitCount: 0,
    visitCountInitialized: true,
    source: "POS_WALKIN",
    marketingConsent: false,
    createdAt: nowTs(),
    updatedAt: nowTs(),
  }));

  // 2. Non-existent walk-in lookup by phone hash succeeds before create (matches savePosWalkInCustomer)
  const walkInRef = cashierDb.collection("businesses").doc("biz_1").collection("customers").doc("walkin_abcdef1234567890abcdef12");
  await assertSucceeds(walkInRef.get());

  // 3. Atomic sale + customer visit update + future-expiring repeat-visit coupon creation succeeds
  const saleRef = ownerDb.collection("businesses").doc("biz_1").collection("sales").doc("sale_idem_walkin_1");
  const couponRef = ownerDb.collection("businesses").doc("biz_1").collection("coupons").doc("AB12CD34");
  const futureExpiry = new Date(Date.now() + 7 * 86_400_000);
  await assertSucceeds(ownerDb.runTransaction(async (tx) => {
    await tx.get(saleRef);
    await tx.get(nameOnlyRef);
    await tx.get(couponRef);
    tx.update(nameOnlyRef, {
      outstandingBalanceMinor: 0,
      loyaltyPoints: 1,
      totalSpentMinor: 1000,
      lastPurchaseEpochMs: Date.now(),
      visitCount: 1,
      visitCountInitialized: true,
      updatedAt: nowTs(),
    });
    tx.set(saleRef, {
      ...tenantFields,
      receiptNumber: "INV-000101",
      invoicePrefix: "INV",
      idempotencyKey: "idem_walkin_1",
      requestFingerprint: "fp_walkin_1",
      branchId: "branch_1",
      cashierUid: ALICE_UID,
      cashierName: "Alice",
      customerId: "cust_nameonly_1",
      customerName: "Juma",
      customerPhone: "",
      repeatVisitCouponCode: "AB12CD34",
      status: "COMPLETED",
      paymentStatus: "PAID",
      dueDateIso: "",
      reminderAtEpochMs: 0,
      taxEnabled: false,
      subtotalMinor: 1000,
      discountMinor: 0,
      discountAppliedBy: "",
      promoCode: "",
      discountSource: "NONE",
      taxMinor: 0,
      additionalChargeLabel: "",
      additionalChargeMinor: 0,
      roundOffMinor: 0,
      totalMinor: 1000,
      paidMinor: 1000,
      dueAmountMinor: 0,
      balanceDueMinor: 0,
      balanceMinor: 0,
      changeDueMinor: 0,
      refundedMinor: 0,
      costOfGoodsMinor: 500,
      paymentSummary: "Cash",
      syncStatus: "SYNCHRONIZED",
      items: [{ productId: "prod_1", name: "Water", qty: 1, unitPriceMinor: 1000, netLineMinor: 1000 }],
      notes: "",
      prescriptionRef: "",
      tableName: "",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    });
    tx.set(couponRef, {
      ...tenantFields,
      customerId: "cust_nameonly_1",
      code: "AB12CD34",
      percent: 5,
      issuedVisitCount: 1,
      issuedBySaleId: "sale_idem_walkin_1",
      expiresAt: futureExpiry,
      usedAt: null,
      usedBySaleId: "",
      createdAt: nowTs(),
    });
  }));

  // 4. Coupon with already-expired timestamp is still rejected
  const expiredSaleRef = ownerDb.collection("businesses").doc("biz_1").collection("sales").doc("sale_idem_walkin_2");
  const expiredCouponRef = ownerDb.collection("businesses").doc("biz_1").collection("coupons").doc("EF56GH78");
  await assertFails(ownerDb.runTransaction(async (tx) => {
    tx.update(nameOnlyRef, { visitCount: 2, updatedAt: nowTs() });
    tx.set(expiredSaleRef, {
      ...tenantFields,
      receiptNumber: "INV-000102",
      idempotencyKey: "idem_walkin_2",
      branchId: "branch_1",
      cashierUid: ALICE_UID,
      customerId: "cust_nameonly_1",
      customerName: "Juma",
      repeatVisitCouponCode: "EF56GH78",
      status: "COMPLETED",
      subtotalMinor: 1000,
      discountMinor: 0,
      taxMinor: 0,
      totalMinor: 1000,
      paidMinor: 1000,
      balanceMinor: 0,
      refundedMinor: 0,
      costOfGoodsMinor: 500,
      syncStatus: "SYNCHRONIZED",
      items: [{ productId: "prod_1", name: "Water", qty: 1, unitPriceMinor: 1000, netLineMinor: 1000 }],
      createdAt: nowTs(),
      updatedAt: nowTs(),
    });
    tx.set(expiredCouponRef, {
      ...tenantFields,
      customerId: "cust_nameonly_1",
      code: "EF56GH78",
      percent: 5,
      issuedVisitCount: 2,
      issuedBySaleId: "sale_idem_walkin_2",
      expiresAt: nowTs(),
      usedAt: null,
      usedBySaleId: "",
      createdAt: nowTs(),
    });
  }));
});







test("Universal Trust KYC records are tenant-scoped and client writes are denied", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1")
      .collection("trust_kyc_cases").doc("kyc_owner_1").set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        subjectUid: ALICE_UID,
        status: "SUBMITTED",
        fullLegalName: "Alice Example",
        dateOfBirthEpochDay: -3653,
        nationalityCode: "TZ",
        phoneE164: "+255712345678",
        residentialAddress: "Arusha, Tanzania",
        documentRefs: [`users/${ALICE_UID}/businesses/biz_1/trust/kyc/${ALICE_UID}/identity.jpg`],
        submittedByUid: ALICE_UID,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      });
  });

  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const caseRef = ownerDb.collection("businesses").doc("biz_1")
    .collection("trust_kyc_cases").doc("kyc_owner_1");

  await assertSucceeds(caseRef.get());
  await assertFails(caseRef.update({ status: "VERIFIED", updatedAt: nowTs() }));
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1")
      .collection("trust_kyc_cases").doc("kyc_owner_2").set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        subjectUid: CASHIER_UID,
        status: "SUBMITTED",
        fullLegalName: "Cashier Example",
        dateOfBirthEpochDay: 10_000,
        nationalityCode: "TZ",
        phoneE164: "+255712345679",
        residentialAddress: "Arusha, Tanzania",
        documentRefs: [`users/${CASHIER_UID}/businesses/biz_1/trust/kyc/${CASHIER_UID}/identity.jpg`],
        submittedByUid: CASHIER_UID,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );
  await assertFails(
    verifiedAuthContext(BOB_UID).firestore()
      .collection("businesses").doc("biz_1")
      .collection("trust_kyc_cases").doc("kyc_owner_1").get()
  );
});

test("Universal Trust KYB records are owner-private and client writes are denied", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_1")
      .collection("trust_kyb_cases").doc("kyb_biz_1").set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        status: "SUBMITTED",
        legalName: "Example Limited",
        tradingName: "Example",
        entityType: "LIMITED_COMPANY",
        registrationNumber: "REG-123",
        taxIdentificationNumber: "TIN-123",
        businessLicenceNumber: "LIC-123",
        countryCode: "TZ",
        registeredAddress: "Arusha, Tanzania",
        owners: [
          { ownerId: ALICE_UID, fullLegalName: "Alice Example", ownershipBasisPoints: 10000, isBeneficialOwner: true }
        ],
        ownershipDisclosureComplete: true,
        documentRefs: [`users/${ALICE_UID}/businesses/biz_1/trust/kyb/registration.pdf`],
        submittedByUid: ALICE_UID,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      });
  });

  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const caseRef = ownerDb.collection("businesses").doc("biz_1")
    .collection("trust_kyb_cases").doc("kyb_biz_1");

  await assertSucceeds(caseRef.get());
  await assertFails(caseRef.update({ status: "VERIFIED", updatedAt: nowTs() }));
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1")
      .collection("trust_kyb_cases").doc("kyb_cashier").set({
        businessId: "biz_1",
        ownerId: ALICE_UID,
        status: "SUBMITTED",
        legalName: "Cashier Business",
        tradingName: "Cashier",
        entityType: "LIMITED_COMPANY",
        registrationNumber: "REG-456",
        taxIdentificationNumber: "TIN-456",
        businessLicenceNumber: "LIC-456",
        countryCode: "TZ",
        registeredAddress: "Arusha, Tanzania",
        owners: [
          { ownerId: CASHIER_UID, fullLegalName: "Cashier Example", ownershipBasisPoints: 10000, isBeneficialOwner: true }
        ],
        ownershipDisclosureComplete: true,
        documentRefs: [`users/${CASHIER_UID}/businesses/biz_1/trust/kyb/registration.pdf`],
        submittedByUid: CASHIER_UID,
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
  );
});

test("Universal Trust evidence is reviewer-readable but server-write-only", async () => {
  await seedBusiness("biz_1", [ALICE_UID, CASHIER_UID]);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const business = db.collection("businesses").doc("biz_1");
    await business.collection("trust_verification_evidence").doc("evidence_1").set({
      businessId: "biz_1",
      caseId: "kyc_1",
      caseType: "KYC",
      evidenceType: "DOCUMENT_INSPECTION",
      outcome: "MATCHED",
      summaryCode: "IDENTITY_MATCHED",
      recordedByUid: ALICE_UID,
      createdAt: nowTs(),
    });
    await business.collection("trust_verification_events").doc("event_1").set({
      businessId: "biz_1",
      caseId: "kyc_1",
      caseType: "KYC",
      action: "EVIDENCE_RECORDED",
      actorUid: ALICE_UID,
      createdAt: nowTs(),
    });
  });

  const ownerDb = verifiedAuthContext(ALICE_UID).firestore();
  const cashierDb = verifiedAuthContext(CASHIER_UID).firestore();
  const evidenceRef = ownerDb.collection("businesses").doc("biz_1")
    .collection("trust_verification_evidence").doc("evidence_1");
  const eventRef = ownerDb.collection("businesses").doc("biz_1")
    .collection("trust_verification_events").doc("event_1");

  await assertSucceeds(evidenceRef.get());
  await assertSucceeds(eventRef.get());
  await assertFails(
    cashierDb.collection("businesses").doc("biz_1")
      .collection("trust_verification_evidence").doc("evidence_1").get()
  );
  await assertFails(evidenceRef.set({ businessId: "biz_1", outcome: "VERIFIED" }));
  await assertFails(eventRef.set({ businessId: "biz_1", action: "APPROVE" }));
});
