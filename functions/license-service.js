"use strict";

const { createHash, randomBytes } = require("node:crypto");

const PLAN_FEATURES = Object.freeze({
  FREE: Object.freeze([
    "POS_CORE", "BASIC_INVENTORY", "SALES_PURCHASES", "EXPENSES",
    "CUSTOMERS_SUPPLIERS", "BASIC_REPORTS", "INVOICE_RECEIPTS", "OFFLINE_MODE",
  ]),
  PRO: Object.freeze([
    "POS_CORE", "INVENTORY", "SALES_PURCHASES", "EXPENSES", "CUSTOMERS_SUPPLIERS",
    "ACCOUNTING", "ADVANCED_REPORTS", "MULTI_USER", "MULTI_BRANCH", "BATCH_EXPIRY",
    "BARCODE_TOOLS", "BACKUP_EXPORT", "INVOICE_TEMPLATES", "BANK_RECONCILIATION",
    "OFFLINE_MODE",
  ]),
  ENTERPRISE: Object.freeze([
    "POS_CORE", "INVENTORY", "SALES_PURCHASES", "EXPENSES", "CUSTOMERS_SUPPLIERS",
    "ACCOUNTING", "ADVANCED_REPORTS", "MULTI_USER", "MULTI_BRANCH", "BATCH_EXPIRY",
    "BARCODE_TOOLS", "BACKUP_EXPORT", "INVOICE_TEMPLATES", "BANK_RECONCILIATION",
    "OFFLINE_MODE", "MULTI_BUSINESS", "CONSOLIDATED_REPORTS", "CUSTOM_ROLES",
    "AUDIT_EXPORT", "API_ACCESS", "INTEGRATIONS", "PRIORITY_SUPPORT", "CUSTOM_BRANDING",
  ]),
});

const PLAN_LIMITS = Object.freeze({
  FREE: Object.freeze({ businesses: 1, branches: 1, users: 1, devices: 1, products: 500 }),
  PRO: Object.freeze({ businesses: 1, branches: 3, users: 5, devices: 3, products: 5000 }),
  ENTERPRISE: Object.freeze({ businesses: 10, branches: 20, users: 50, devices: 20, products: null }),
});

function requiredString(value, name, max = 128) {
  if (typeof value !== "string" || !value.trim() || value.trim().length > max) {
    throw new TypeError(name + " is invalid");
  }
  return value.trim();
}

function parseIssueRequest(data) {
  if (!data || typeof data !== "object" || Array.isArray(data)) throw new TypeError("License request is invalid");
  const allowed = ["targetUid", "planId", "durationDays", "maxDevices", "paymentReference"];
  if (Object.keys(data).some((key) => !allowed.includes(key))) throw new TypeError("Unexpected license request field");
  const targetUid = requiredString(data.targetUid, "targetUid", 128);
  const planId = requiredString(data.planId, "planId", 24).toUpperCase();
  const durationDays = data.durationDays;
  const maxDevices = data.maxDevices;
  const paymentReference = requiredString(data.paymentReference, "paymentReference", 128);
  if (!Object.hasOwn(PLAN_FEATURES, planId) || planId === "FREE") throw new TypeError("Paid plan is invalid");
  if (!Number.isInteger(durationDays) || durationDays < 1 || durationDays > 1095) throw new TypeError("durationDays is invalid");
  if (!Number.isInteger(maxDevices) || maxDevices < 1 || maxDevices > PLAN_LIMITS[planId].devices) throw new TypeError("maxDevices exceeds the selected plan device limit");
  return { targetUid, planId, durationDays, maxDevices, paymentReference };
}

function generateLicenseKey(random = randomBytes) {
  const token = random(15).toString("hex").toUpperCase();
  return "UPOS-" + token.match(/.{1,10}/g).join("-");
}

function hashLicenseKey(value) {
  const key = requiredString(value, "licenseKey", 64).toUpperCase();
  if (!/^UPOS-[A-F0-9]{10}-[A-F0-9]{10}-[A-F0-9]{10}$/.test(key)) {
    throw new TypeError("License key format is invalid");
  }
  return createHash("sha256").update(key).digest("hex");
}

function parseActivationRequest(data) {
  if (!data || typeof data !== "object" || Array.isArray(data) ||
      Object.keys(data).some((key) => !["licenseKey", "deviceId", "deviceName"].includes(key))) {
    throw new TypeError("Activation request is invalid");
  }
  const licenseKey = requiredString(data.licenseKey, "licenseKey", 64);
  const keyHash = hashLicenseKey(licenseKey);
  const deviceId = requiredString(data.deviceId, "deviceId", 128);
  const deviceName = typeof data.deviceName === "string" ? data.deviceName.trim().slice(0, 80) : "";
  if (!/^[A-Za-z0-9_-]{16,128}$/.test(deviceId)) throw new TypeError("deviceId is invalid");
  return { keyHash, deviceId, deviceName };
}

function addDays(date, days) {
  return new Date(date.getTime() + days * 24 * 60 * 60 * 1000);
}

module.exports = { PLAN_FEATURES, PLAN_LIMITS, parseIssueRequest, generateLicenseKey, hashLicenseKey, parseActivationRequest, addDays };
