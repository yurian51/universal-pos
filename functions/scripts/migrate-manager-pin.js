// Moves plaintext manager PINs out of businesses/{id} into the hashed
// businesses/{id}/security/manager_pin record. Dry run unless --apply is passed.
//   node scripts/migrate-manager-pin.js
//   node scripts/migrate-manager-pin.js --apply
const { initializeApp } = require("firebase-admin/app");
const { FieldValue, getFirestore } = require("firebase-admin/firestore");
const { hashManagerPin, isValidManagerPin, matchesManagerPin } = require("../manager-pin");

const DEFAULT_DATABASE_ID = "ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605";
const DATABASE_ID = (process.env.FIRESTORE_DATABASE_ID || "").trim() || DEFAULT_DATABASE_ID;
const shouldApply = process.argv.includes("--apply");

async function migrateBusiness(businessDoc) {
  const legacyPin = businessDoc.get("managerOverridePin");
  if (typeof legacyPin !== "string" || legacyPin.trim() === "") {
    return "no legacy pin";
  }

  const pin = legacyPin.trim();
  if (!isValidManagerPin(pin)) {
    console.warn(`Left ${businessDoc.id} unchanged: stored PIN is not 4 to 8 digits. Owner must set a new PIN.`);
    return "invalid pin";
  }

  if (!shouldApply) {
    return "would migrate";
  }

  const pinRef = businessDoc.ref.collection("security").doc("manager_pin");
  const existing = await pinRef.get();
  if (!existing.exists) {
    const record = await hashManagerPin(pin);
    await pinRef.set({ ...record, updatedBy: "migration", updatedAt: FieldValue.serverTimestamp() });
  } else if (!(await matchesManagerPin(pin, existing.data()))) {
    // Never discard the legacy credential when a pre-existing hash conflicts.
    console.warn(`Left ${businessDoc.id} unchanged: existing hashed PIN does not match legacy PIN.`);
    return "conflicting pin";
  }
  await businessDoc.ref.update({ managerOverridePin: FieldValue.delete() });
  return "migrated";
}

async function main() {
  initializeApp();
  const db = getFirestore(undefined, DATABASE_ID);
  const snapshot = await db.collection("businesses").get();

  const outcomes = {};
  for (const businessDoc of snapshot.docs) {
    const outcome = await migrateBusiness(businessDoc);
    outcomes[outcome] = (outcomes[outcome] ?? 0) + 1;
  }

  const mode = shouldApply ? "Applied" : "Dry run (no changes written)";
  console.log(mode, outcomes);
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
