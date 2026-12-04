#!/usr/bin/env node
"use strict";

const path = require("node:path");

function resolveFromFunctions(id) {
  return require(require.resolve(id, {
    paths: [__dirname, path.join(__dirname, "../functions")],
  }));
}

const { initializeApp } = resolveFromFunctions("firebase-admin/app");
const { FieldValue, getFirestore } = resolveFromFunctions("firebase-admin/firestore");

const DATABASE_ID = "ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605";

function sanitizeHttpsUrl(raw) {
  const trimmed = typeof raw === "string" ? raw.trim() : "";
  if (!trimmed) return "";
  if (!/^https:\/\/.+/.test(trimmed)) {
    throw new Error(`Unsafe release URL rejected (must start with https://): ${trimmed}`);
  }
  return trimmed.slice(0, 512);
}

async function main() {
  const versionCode = Number.parseInt(process.env.APP_VERSION_CODE || "", 10);
  const versionName = (process.env.APP_VERSION_NAME || "").trim().slice(0, 64);
  const minSupported = Number.parseInt(process.env.MIN_SUPPORTED_VERSION_CODE || "2", 10);
  const releaseChannel = (process.env.RELEASE_CHANNEL || "MAIN_CI").trim().slice(0, 32);
  const commitSha = (process.env.GITHUB_SHA || "").trim().slice(0, 64);
  const releaseNotes = (process.env.RELEASE_NOTES || "Automated build from main").trim().slice(0, 1000);
  const downloadUrl = sanitizeHttpsUrl(process.env.DOWNLOAD_URL || "");
  const playStoreUrl = sanitizeHttpsUrl(
    process.env.PLAY_STORE_URL || "https://play.google.com/store/apps/details?id=space.altavox.universalpos"
  );
  const publishedBy = (process.env.PUBLISHED_BY || "github-actions").trim().slice(0, 100);

  if (!Number.isInteger(versionCode) || versionCode < 1 || versionCode > 100000000) {
    throw new Error(`Invalid APP_VERSION_CODE: ${process.env.APP_VERSION_CODE}`);
  }
  if (!versionName) {
    throw new Error("APP_VERSION_NAME is required.");
  }

  initializeApp();
  const db = getFirestore(undefined, DATABASE_ID);
  await db.collection("platform_releases").doc("android").set(
    {
      platform: "android",
      latestVersionCode: versionCode,
      latestVersionName: versionName,
      minSupportedVersionCode: Number.isInteger(minSupported) && minSupported >= 1 ? minSupported : 2,
      releaseChannel: releaseChannel || "MAIN_CI",
      commitSha,
      releaseNotes,
      downloadUrl,
      playStoreUrl,
      publishedBy,
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  console.log(
    `Published /platform_releases/android -> v${versionName} (code=${versionCode}, channel=${releaseChannel})`
  );
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
