"use strict";

const { randomBytes, scrypt, timingSafeEqual } = require("crypto");

const MANAGER_PIN_PATTERN = /^\d{4,8}$/;
const BUSINESS_ID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;
const MAX_FAILED_ATTEMPTS = 5;
const LOCKOUT_MS = 15 * 60 * 1000;
const KEY_LENGTH = 64;

function isValidManagerPin(pin) {
  return typeof pin === "string" && MANAGER_PIN_PATTERN.test(pin);
}

function isValidBusinessId(businessId) {
  return typeof businessId === "string" && BUSINESS_ID_PATTERN.test(businessId);
}

function deriveKey(pin, salt) {
  return new Promise((resolve, reject) => {
    scrypt(pin, salt, KEY_LENGTH, (error, key) => (error ? reject(error) : resolve(key)));
  });
}

async function hashManagerPin(pin) {
  const salt = randomBytes(16);
  const key = await deriveKey(pin, salt);
  return {
    algorithm: "scrypt",
    salt: salt.toString("base64"),
    hash: key.toString("base64"),
    failedAttempts: 0,
    lockedUntilMs: null
  };
}

async function matchesManagerPin(pin, record) {
  if (record?.algorithm !== "scrypt" || typeof record.salt !== "string" || typeof record.hash !== "string") {
    return false;
  }
  const expected = Buffer.from(record.hash, "base64");
  const actual = await deriveKey(pin, Buffer.from(record.salt, "base64"));
  return expected.length === actual.length && timingSafeEqual(expected, actual);
}

function isLockedOut(record, nowMs) {
  return typeof record?.lockedUntilMs === "number" && record.lockedUntilMs > nowMs;
}

function attemptOutcome(record, matched, nowMs) {
  if (matched) return { failedAttempts: 0, lockedUntilMs: null };
  const previous = Number.isInteger(record?.failedAttempts) ? record.failedAttempts : 0;
  const failedAttempts = previous + 1;
  if (failedAttempts >= MAX_FAILED_ATTEMPTS) return { failedAttempts: 0, lockedUntilMs: nowMs + LOCKOUT_MS };
  return { failedAttempts, lockedUntilMs: null };
}

module.exports = {
  attemptOutcome,
  hashManagerPin,
  isLockedOut,
  isValidBusinessId,
  isValidManagerPin,
  matchesManagerPin
};
