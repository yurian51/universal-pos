"use strict";

const ALTAVOX_PORTAL_URL = "https://altavox.space/account";
const ALTAVOX_DOWNLOAD_URL = "https://altavox.space/products/universal-pos/download";

function safeString(value, maxLen = 160) {
  if (typeof value !== "string") return "";
  return value.trim().slice(0, maxLen);
}

function safeHttps(value) {
  const s = safeString(value, 512);
  return /^https:\/\/.+/.test(s) ? s : "";
}

function sanitizeDeviceRecord(device = {}) {
  return {
    deviceId: safeString(device.deviceId || device.id, 128),
    deviceName: safeString(device.deviceName || "POS Terminal", 120),
    platform: safeString(device.platform || "android", 32),
    branchId: safeString(device.branchId, 128),
    appVersionName: safeString(device.appVersionName, 40),
    appVersionCode: Number.isFinite(device.appVersionCode) ? Number(device.appVersionCode) : 0,
    revoked: device.revoked === true,
    lastSeenEpochMs: Number.isFinite(device.lastSeenEpochMs) ? Number(device.lastSeenEpochMs) : 0,
  };
}

function buildPortalOverviewPayload(uid, businesses = [], devicesByBiz = {}, androidRelease = null, now = new Date()) {
  const safeBusinesses = (Array.isArray(businesses) ? businesses : []).map((biz) => {
    const bizId = safeString(biz.id, 128);
    const rawDevices = Array.isArray(devicesByBiz?.[bizId]) ? devicesByBiz[bizId] : [];
    const devices = rawDevices.map(sanitizeDeviceRecord);
    const activeDevices = devices.filter((d) => !d.revoked).length;

    return {
      businessId: bizId,
      name: safeString(biz.name || "Universal POS Business", 120),
      businessType: safeString(biz.businessType || "GENERAL", 64),
      currency: safeString(biz.currency || "TZS", 12),
      countryCode: safeString(biz.countryCode || "TZ", 8),
      roleLabel: biz.ownerId === uid ? "OWNER" : "MEMBER",
      subscriptionTier: safeString(biz.subscriptionTier || "STANDARD", 32),
      subscriptionStatus: safeString(biz.subscriptionStatus || "ACTIVE", 32),
      activeDeviceCount: activeDevices,
      totalDeviceCount: devices.length,
      devices,
    };
  });

  const rel = androidRelease && typeof androidRelease === "object" ? androidRelease : null;
  const latestRelease = rel
    ? {
        platform: safeString(rel.platform || "android", 32),
        latestVersionCode: Number.isFinite(rel.latestVersionCode) ? Number(rel.latestVersionCode) : 0,
        latestVersionName: safeString(rel.latestVersionName, 64),
        minSupportedVersionCode: Number.isFinite(rel.minSupportedVersionCode) ? Number(rel.minSupportedVersionCode) : 1,
        releaseChannel: safeString(rel.releaseChannel || "MAIN_CI", 32),
        releaseNotes: safeString(rel.releaseNotes, 1000),
        downloadUrl: safeHttps(rel.downloadUrl),
        playStoreUrl: safeHttps(rel.playStoreUrl),
        altavoxDownloadUrl: safeHttps(rel.altavoxDownloadUrl) || ALTAVOX_DOWNLOAD_URL,
        portalUrl: safeHttps(rel.portalUrl) || ALTAVOX_PORTAL_URL,
        sha256Checksum: /^[0-9a-fA-F]{64}$/.test(safeString(rel.sha256Checksum, 64))
          ? safeString(rel.sha256Checksum, 64).toLowerCase()
          : "",
        signatureVerified: rel.signatureVerified === true,
      }
    : null;

  return {
    uid: safeString(uid, 128),
    generatedAtIso: now.toISOString(),
    portalUrl: ALTAVOX_PORTAL_URL,
    businessCount: safeBusinesses.length,
    businesses: safeBusinesses,
    latestRelease,
  };
}

module.exports = {
  ALTAVOX_PORTAL_URL,
  ALTAVOX_DOWNLOAD_URL,
  sanitizeDeviceRecord,
  buildPortalOverviewPayload,
};
