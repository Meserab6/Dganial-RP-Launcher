import test from "node:test";
import assert from "node:assert/strict";
import { webcrypto } from "node:crypto";
import { decryptStateEnvelope, encryptStateEnvelope, writeEncryptedState } from "./functions/_shared/encrypted-state.js";

if (!globalThis.crypto) globalThis.crypto = webcrypto;

const key = "a".repeat(64);
const fixture = {
  staff: [{ id: "staff-001", username: "Test_Staff", role: "helper", passwordHash: "do-not-change" }],
  ownerPassword: null,
  auditLog: [],
  complaints: [],
  punishments: [],
  appeals: [],
  chatMessages: [],
  announcements: [],
  tasks: [],
  handovers: [],
  promotionRequests: [],
  personalNotes: []
};

test("AES-GCM envelope round-trips the existing encrypted state shape", async () => {
  const envelope = await encryptStateEnvelope(fixture, key);
  const parsed = JSON.parse(envelope);
  assert.equal(parsed.version, 1);
  assert.equal(parsed.algorithm, "aes-256-gcm");
  assert.equal(parsed.iv.length, 24);
  assert.equal(parsed.tag.length, 32);
  assert.deepEqual(await decryptStateEnvelope(envelope, key), fixture);
});

test("tampered ciphertext is rejected without returning partial state", async () => {
  const envelope = JSON.parse(await encryptStateEnvelope(fixture, key));
  envelope.ciphertext = (envelope.ciphertext[0] === "A" ? "B" : "A") + envelope.ciphertext.slice(1);
  await assert.rejects(() => decryptStateEnvelope(JSON.stringify(envelope), key), /authentication failed/);
});

test("invalid encryption keys are rejected", async () => {
  await assert.rejects(() => encryptStateEnvelope(fixture, "abc"), /64 hexadecimal/);
});

test("D1 writes use compare-and-swap and never overwrite on revision conflict", async () => {
  const statements = [];
  const db = {
    prepare(sql) {
      return {
        bind(...values) {
          statements.push({ sql, values });
          return { async run() { return { meta: { changes: 0 } }; } };
        }
      };
    }
  };
  const result = await writeEncryptedState(db, key, fixture, 4);
  assert.deepEqual(result, { saved: false, revision: null });
  assert.match(statements[0].sql, /WHERE singleton_id = 1 AND revision = \?/);
  assert.equal(statements[0].values[1], 4);
});
