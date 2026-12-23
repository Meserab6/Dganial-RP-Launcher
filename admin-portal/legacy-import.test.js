import test from "node:test";
import assert from "node:assert/strict";
import { webcrypto } from "node:crypto";
import { encryptStateEnvelope } from "./functions/_shared/encrypted-state.js";
import { normalizeLegacyState, digestLegacyEnvelope } from "./functions/_shared/legacy-import.js";

if (!globalThis.crypto) globalThis.crypto = webcrypto;
const validStaff = {
  id: "staff-001", username: "Test_Staff", role: "helper",
  salt: "a".repeat(32), passwordHash: "b".repeat(128)
};
const base = {
  staff: [validStaff], ownerPassword: null, auditLog: [], complaints: [],
  punishments: [], appeals: [], chatMessages: [], announcements: [],
  tasks: [], handovers: [], promotionRequests: [], personalNotes: []
};

test("normalizes omitted optional legacy collections without changing staff records", () => {
  const input = { staff: [validStaff], ownerPassword: null };
  const result = normalizeLegacyState(input);
  assert.deepEqual(result.staff, [validStaff]);
  assert.deepEqual(result.personalNotes, []);
  assert.deepEqual(result.auditLog, []);
});

test("rejects duplicate staff usernames case-insensitively", () => {
  assert.throws(() => normalizeLegacyState({
    ...base, staff: [validStaff, { ...validStaff, id: "staff-002", username: "test_staff" }]
  }), /duplicate IDs or usernames/);
});

test("rejects unknown roles and malformed password hashes", () => {
  assert.throws(() => normalizeLegacyState({
    ...base, staff: [{ ...validStaff, role: "superadmin" }]
  }), /staff record is invalid/);
  assert.throws(() => normalizeLegacyState({
    ...base, staff: [{ ...validStaff, passwordHash: "not-a-hash" }]
  }), /staff record is invalid/);
});

test("rejects malformed owner password metadata", () => {
  assert.throws(() => normalizeLegacyState({
    ...base, ownerPassword: { salt: "bad", passwordHash: "bad" }
  }), /owner password record is invalid/);
});

test("source digest is deterministic for the exact encrypted envelope", async () => {
  const envelope = await encryptStateEnvelope(base, "a".repeat(64));
  const first = await digestLegacyEnvelope(envelope);
  const second = await digestLegacyEnvelope(envelope);
  assert.equal(first, second);
  assert.match(first, /^[a-f0-9]{64}$/);
});
