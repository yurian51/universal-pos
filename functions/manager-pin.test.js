"use strict";

const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  attemptOutcome,
  hashManagerPin,
  isLockedOut,
  isValidBusinessId,
  isValidManagerPin,
  matchesManagerPin
} = require("./manager-pin");

const LOCKOUT_MS = 15 * 60 * 1000;

test("accepts only 4 to 8 digit manager PINs", () => {
  assert.equal(isValidManagerPin("1234"), true);
  assert.equal(isValidManagerPin("12345678"), true);
  assert.equal(isValidManagerPin("123"), false);
  assert.equal(isValidManagerPin("123456789"), false);
  assert.equal(isValidManagerPin("12a4"), false);
  assert.equal(isValidManagerPin(1234), false);
});

test("validates business ids used in document paths", () => {
  assert.equal(isValidBusinessId("biz_ABC-1"), true);
  assert.equal(isValidBusinessId(""), false);
  assert.equal(isValidBusinessId("a/b"), false);
  assert.equal(isValidBusinessId("x".repeat(129)), false);
});

test("hash verifies only the matching PIN and never stores it in plain text", async () => {
  const record = await hashManagerPin("4321");
  assert.equal(record.hash.includes("4321"), false);
  assert.equal(await matchesManagerPin("4321", record), true);
  assert.equal(await matchesManagerPin("4322", record), false);
});

test("hashes of the same PIN use different salts", async () => {
  const first = await hashManagerPin("4321");
  const second = await hashManagerPin("4321");
  assert.notEqual(first.salt, second.salt);
  assert.notEqual(first.hash, second.hash);
});

test("missing or unknown records never match", async () => {
  assert.equal(await matchesManagerPin("4321", null), false);
  assert.equal(await matchesManagerPin("4321", { algorithm: "plain", salt: "AA==", hash: "AA==" }), false);
});

test("locks out after five consecutive failures and unlocks after the window", () => {
  const now = 1_000_000;
  let record = { failedAttempts: 0, lockedUntilMs: null };
  for (let attempt = 0; attempt < 4; attempt += 1) {
    record = { ...record, ...attemptOutcome(record, false, now) };
  }
  assert.equal(record.failedAttempts, 4);
  assert.equal(isLockedOut(record, now), false);

  record = { ...record, ...attemptOutcome(record, false, now) };
  assert.equal(isLockedOut(record, now), true);
  assert.equal(isLockedOut(record, now + LOCKOUT_MS), false);
});

test("a successful match clears the failure counter", () => {
  const outcome = attemptOutcome({ failedAttempts: 3, lockedUntilMs: null }, true, 1000);
  assert.deepEqual(outcome, { failedAttempts: 0, lockedUntilMs: null });
});
