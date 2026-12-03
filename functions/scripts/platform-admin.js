// Grants or revokes the platform_admin custom claim that firestore.rules checks.
// Run from functions/ with Application Default Credentials:
//   node scripts/platform-admin.js grant someone@example.com
//   node scripts/platform-admin.js revoke someone@example.com
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");

const CLAIM_NAME = "platform_admin";
const COMMANDS = new Set(["grant", "revoke"]);

function claimsFor(command, existingClaims) {
  const claims = { ...(existingClaims ?? {}) };
  if (command === "grant") {
    claims[CLAIM_NAME] = true;
  } else {
    delete claims[CLAIM_NAME];
  }
  return claims;
}

async function main() {
  const [command, rawEmail] = process.argv.slice(2);
  if (!COMMANDS.has(command) || !rawEmail) {
    console.error("Usage: node scripts/platform-admin.js <grant|revoke> <email>");
    process.exit(1);
  }

  initializeApp();
  const auth = getAuth();
  const user = await auth.getUserByEmail(rawEmail.trim().toLowerCase());

  if (command === "grant" && !user.emailVerified) {
    throw new Error(`${rawEmail} has not verified its email address; refusing to grant platform admin.`);
  }

  await auth.setCustomUserClaims(user.uid, claimsFor(command, user.customClaims));
  if (command === "revoke") {
    await auth.revokeRefreshTokens(user.uid);
  }

  const verb = command === "grant" ? "Granted" : "Revoked";
  console.log(`${verb} ${CLAIM_NAME} for ${rawEmail} (uid ${user.uid}). Restart the app to load the new token.`);
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
