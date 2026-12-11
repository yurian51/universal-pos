#!/usr/bin/env node
"use strict";

const path = require("node:path");
const { buildAndroidReleaseManifest, resolveDatabaseId } = require("./release-manifest-core");

function resolveFromFunctions(id) {
  return require(require.resolve(id, {
    paths: [__dirname, path.join(__dirname, "../functions")],
  }));
}

const { initializeApp } = resolveFromFunctions("firebase-admin/app");
const { FieldValue, getFirestore } = resolveFromFunctions("firebase-admin/firestore");

async function main() {
  const manifest = buildAndroidReleaseManifest(process.env);
  const databaseId = resolveDatabaseId(process.env);

  initializeApp();
  const db = getFirestore(undefined, databaseId);
  const payload = {
    ...manifest,
    updatedAt: FieldValue.serverTimestamp(),
  };

  const androidDocRef = db.collection("platform_releases").doc("android");
  await androidDocRef.set(payload, { merge: true });
  await androidDocRef
    .collection("channels")
    .doc(manifest.releaseChannel)
    .set(payload, { merge: true });

  console.log(
    `Published /platform_releases/android -> v${manifest.latestVersionName} (code=${manifest.latestVersionCode}, channel=${manifest.releaseChannel}, verified=${manifest.signatureVerified})`
  );
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
