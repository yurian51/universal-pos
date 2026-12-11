"use strict";

const DEFAULT_DATABASE_ID = "ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605";
const DEFAULT_PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=space.altavox.universalpos";
const DEFAULT_ALTAVOX_DOWNLOAD_URL = "https://altavox.space/products/universal-pos/download";
const DEFAULT_ALTAVOX_PORTAL_URL = "https://altavox.space/account";

function resolveDatabaseId(env = process.env) {
  const configured = typeof env?.FIRESTORE_DATABASE_ID === "string"
    ? env.FIRESTORE_DATABASE_ID.trim()
    : "";
  return configured || DEFAULT_DATABASE_ID;
}

function sanitizeHttpsUrl(raw) {
  const trimmed = typeof raw === "string" ? raw.trim() : "";
  if (!trimmed) return "";
  if (!/^https:\/\/.+/.test(trimmed)) {
    throw new Error(`Unsafe release URL rejected (must start with https://): ${trimmed}`);
  }
  return trimmed.slice(0, 512);
}

function normalizeSha256(raw) {
  const trimmed = typeof raw === "string" ? raw.trim() : "";
  if (!trimmed) return "";
  const firstToken = trimmed.split(/\s+/)[0].toLowerCase();
  if (!/^[0-9a-f]{64}$/.test(firstToken)) {
    throw new Error(`Invalid SHA-256 digest: ${trimmed}`);
  }
  return firstToken;
}

function parseBoolEnv(raw) {
  if (typeof raw === "boolean") return raw;
  return String(raw || "").trim().toLowerCase() === "true";
}

function buildAndroidReleaseManifest(env = process.env) {
  const versionCode = Number.parseInt(env.APP_VERSION_CODE || "", 10);
  const versionName = (env.APP_VERSION_NAME || "").trim().slice(0, 64);
  const minSupported = Number.parseInt(env.MIN_SUPPORTED_VERSION_CODE || "2", 10);
  const releaseChannel = ((env.RELEASE_CHANNEL || "MAIN_CI").trim().slice(0, 32)) || "MAIN_CI";
  const commitSha = (env.GITHUB_SHA || "").trim().slice(0, 64);
  const releaseNotes = (env.RELEASE_NOTES || "Automated build from main").trim().slice(0, 1000);
  const downloadUrl = sanitizeHttpsUrl(env.DOWNLOAD_URL || "");
  const playStoreUrl = sanitizeHttpsUrl(env.PLAY_STORE_URL || DEFAULT_PLAY_STORE_URL);
  const altavoxDownloadUrl = sanitizeHttpsUrl(env.ALTAVOX_DOWNLOAD_URL || DEFAULT_ALTAVOX_DOWNLOAD_URL);
  const portalUrl = sanitizeHttpsUrl(env.ALTAVOX_PORTAL_URL || DEFAULT_ALTAVOX_PORTAL_URL);
  const sha256Checksum = normalizeSha256(env.APK_SHA256 || "");
  const aabSha256Checksum = normalizeSha256(env.AAB_SHA256 || "");
  const signatureVerified = parseBoolEnv(env.SIGNATURE_VERIFIED) && Boolean(sha256Checksum);
  const publishedBy = (env.PUBLISHED_BY || "github-actions").trim().slice(0, 100);

  if (!Number.isInteger(versionCode) || versionCode < 1 || versionCode > 100000000) {
    throw new Error(`Invalid APP_VERSION_CODE: ${env.APP_VERSION_CODE}`);
  }
  if (!versionName) {
    throw new Error("APP_VERSION_NAME is required.");
  }

  return {
    platform: "android",
    latestVersionCode: versionCode,
    latestVersionName: versionName,
    minSupportedVersionCode: Number.isInteger(minSupported) && minSupported >= 1 ? minSupported : 2,
    releaseChannel,
    commitSha,
    releaseNotes,
    downloadUrl,
    playStoreUrl,
    altavoxDownloadUrl,
    portalUrl,
    sha256Checksum,
    aabSha256Checksum,
    signatureVerified,
    publishedBy,
  };
}

module.exports = {
  DEFAULT_DATABASE_ID,
  resolveDatabaseId,
  sanitizeHttpsUrl,
  normalizeSha256,
  buildAndroidReleaseManifest,
};
