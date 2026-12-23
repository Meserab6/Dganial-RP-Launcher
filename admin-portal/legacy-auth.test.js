import test from "node:test";
import assert from "node:assert/strict";
import { randomBytes, scryptSync } from "node:crypto";
import {
  verifyLegacyPassword, hashSessionToken, createLegacySession,
  readLegacySession, revokeLegacySession, pruneExpiredLegacySessions
} from "./functions/_shared/legacy-auth.js";

test("verifies the existing Layero scrypt record without changing its format", () => {
  const salt = randomBytes(16);
  const password = "Legacy-Password-123";
  const record = { salt: salt.toString("hex"), passwordHash: scryptSync(password, salt, 64).toString("hex") };
  assert.equal(verifyLegacyPassword(password, record), true);
  assert.equal(verifyLegacyPassword("wrong-password", record), false);
  assert.equal(verifyLegacyPassword(password, { ...record, passwordHash: "00" }), false);
  assert.equal(verifyLegacyPassword(password, null), false);
});

test("preserves Layero's 200-character password truncation rule", () => {
  const salt = randomBytes(16);
  const prefix = "x".repeat(200);
  const record = { salt: salt.toString("hex"), passwordHash: scryptSync(prefix, salt, 64).toString("hex") };
  assert.equal(verifyLegacyPassword(prefix + "-different-suffix", record), true);
});

test("stores only a SHA-256 fingerprint of a bearer token", () => {
  const token = randomBytes(32).toString("base64url");
  const fingerprint = hashSessionToken(token);
  assert.match(fingerprint, /^[a-f0-9]{64}$/);
  assert.notEqual(fingerprint, token);
  assert.throws(() => hashSessionToken("short"));
});

function fakeDb() {
  const rows = new Map();
  return {
    rows,
    prepare(sql) {
      let values = [];
      return {
        bind(...args) { values = args; return this; },
        async run() {
          if (sql.startsWith("INSERT")) {
            if (rows.has(values[0])) throw new Error("duplicate token");
            rows.set(values[0], { subject_id: values[1], expires_at: values[2] });
            return { meta: { changes: 1 } };
          }
          if (sql.startsWith("DELETE")) {
            if (sql.includes("expires_at")) {
              let changes = 0;
              for (const [key, row] of rows) if (row.expires_at <= values[0]) { rows.delete(key); changes++; }
              return { meta: { changes } };
            }
            return { meta: { changes: rows.delete(values[0]) ? 1 : 0 } };
          }
          throw new Error("Unexpected SQL: " + sql);
        },
        async first() { return rows.get(values[0]) || null; }
      };
    }
  };
}

test("creates, reads, expires, and revokes persistent 12-hour sessions", async () => {
  const db = fakeDb();
  const now = 1_800_000_000;
  const created = await createLegacySession(db, "staff-123", now);
  assert.equal(created.expiresAt, now + 12 * 60 * 60);
  assert.deepEqual(await readLegacySession(db, created.token, now), {
    subjectId: "staff-123", expiresAt: created.expiresAt
  });
  assert.equal(await readLegacySession(db, created.token, created.expiresAt), null);
  assert.equal(db.rows.size, 0);

  const second = await createLegacySession(db, "owner", now);
  await revokeLegacySession(db, second.token);
  assert.equal(await readLegacySession(db, second.token, now), null);
});

test("prunes expired sessions without deleting active sessions", async () => {
  const db = fakeDb();
  const now = 1_800_000_000;
  const old = await createLegacySession(db, "old", now - 50_000);
  const active = await createLegacySession(db, "active", now);
  assert.equal(await pruneExpiredLegacySessions(db, now), 1);
  assert.equal(await readLegacySession(db, old.token, now), null);
  assert.ok(await readLegacySession(db, active.token, now));
});
