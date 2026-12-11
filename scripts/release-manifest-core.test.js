"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  DEFAULT_DATABASE_ID,
  resolveDatabaseId,
  sanitizeHttpsUrl,
  normalizeSha256,
  buildAndroidReleaseManifest,
} = require("./release-manifest-core");

test("resolveDatabaseId falls back to default and honors FIRESTORE_DATABASE_ID", () => {
  assert.equal(resolveDatabaseId({}), DEFAULT_DATABASE_ID);
  assert.equal(resolveDatabaseId({ FIRESTORE_DATABASE_ID: "  custom-db-1  " }), "custom-db-1");
});

test("sanitizeHttpsUrl rejects http:// and trims https://", () => {
  assert.equal(sanitizeHttpsUrl(""), "");
  assert.equal(sanitizeHttpsUrl(" https://altavox.space/download "), "https://altavox.space/download");
  assert.throws(() => sanitizeHttpsUrl("http://altavox.space/app.apk"), /Unsafe release URL rejected/);
});

test("normalizeSha256 accepts sha256sum output or raw hex and rejects malformed digests", () => {
  const digest = "a".repeat(64);
  assert.equal(normalizeSha256(`${digest}  app-release.apk`), digest);
  assert.equal(normalizeSha256(digest.toUpperCase()), digest);
  assert.equal(normalizeSha256(""), "");
  assert.throws(() => normalizeSha256("not-a-sha256"), /Invalid SHA-256 digest/);
});

test("buildAndroidReleaseManifest enforces version validation and sets signatureVerified only when sha256 exists", () => {
  const digestApk = "b".repeat(64);
  const digestAab = "c".repeat(64);
  const manifest = buildAndroidReleaseManifest({
    APP_VERSION_CODE: "42",
    APP_VERSION_NAME: "1.1.40",
    RELEASE_CHANNEL: "MAIN_CI",
    DOWNLOAD_URL: "https://github.com/yurian51/universal-pos/releases/latest",
    APK_SHA256: `${digestApk} app-release.apk`,
    AAB_SHA256: digestAab,
    SIGNATURE_VERIFIED: "true",
  });

  assert.equal(manifest.latestVersionCode, 42);
  assert.equal(manifest.sha256Checksum, digestApk);
  assert.equal(manifest.aabSha256Checksum, digestAab);
  assert.equal(manifest.signatureVerified, true);
  assert.equal(manifest.altavoxDownloadUrl, "https://altavox.space/products/universal-pos/download");
  assert.equal(manifest.portalUrl, "https://altavox.space/account");

  const unsigned = buildAndroidReleaseManifest({
    APP_VERSION_CODE: "43",
    APP_VERSION_NAME: "1.1.41",
    SIGNATURE_VERIFIED: "true",
  });
  assert.equal(unsigned.signatureVerified, false);

  assert.throws(() => buildAndroidReleaseManifest({ APP_VERSION_CODE: "0", APP_VERSION_NAME: "1.0" }), /Invalid APP_VERSION_CODE/);
  assert.throws(() => buildAndroidReleaseManifest({ APP_VERSION_CODE: "5", APP_VERSION_NAME: "" }), /APP_VERSION_NAME is required/);
});
