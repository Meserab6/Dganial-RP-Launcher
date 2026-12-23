import { decryptStateEnvelope } from "./encrypted-state.js";

const STAFF_ROLES = new Set([
  "helper", "senior_helper", "junior_admin", "admin_1", "admin_2", "admin_3",
  "admin_4", "deputy_head_admin", "head_admin", "curator", "senior_curator",
  "developer", "senior_developer", "tech_admin", "deputy_owner"
]);
const COLLECTIONS = [
  "auditLog", "complaints", "punishments", "appeals", "chatMessages",
  "announcements", "tasks", "handovers", "promotionRequests", "personalNotes"
];

export function normalizeLegacyState(input) {
  if (!input || typeof input !== "object" || Array.isArray(input) || !Array.isArray(input.staff)) {
    throw new Error("Legacy state must contain a staff array.");
  }
  const state = structuredClone(input);
  for (const name of COLLECTIONS) {
    if (state[name] === undefined) state[name] = [];
    if (!Array.isArray(state[name])) throw new Error("Legacy collection " + name + " is invalid.");
  }
  if (state.ownerPassword === undefined) throw new Error("Legacy owner password record is missing.");
  if (state.ownerPassword !== null &&
      (!state.ownerPassword || !/^[a-f0-9]{32}$/i.test(state.ownerPassword.salt || "") ||
       !/^[a-f0-9]{128}$/i.test(state.ownerPassword.passwordHash || ""))) {
    throw new Error("Legacy owner password record is invalid.");
  }

  const ids = new Set();
  const usernames = new Set();
  for (const user of state.staff) {
    if (!user || typeof user !== "object" || Array.isArray(user) ||
        typeof user.id !== "string" || !user.id ||
        typeof user.username !== "string" || !/^[a-zA-Z0-9_]{3,24}$/.test(user.username) ||
        !STAFF_ROLES.has(user.role) ||
        !/^[a-f0-9]{32}$/i.test(user.salt || "") ||
        !/^[a-f0-9]{128}$/i.test(user.passwordHash || "")) {
      throw new Error("Legacy staff record is invalid; import was stopped.");
    }
    const usernameKey = user.username.toLowerCase();
    if (ids.has(user.id) || usernames.has(usernameKey)) {
      throw new Error("Legacy staff contains duplicate IDs or usernames; import was stopped.");
    }
    ids.add(user.id);
    usernames.add(usernameKey);
  }
  return state;
}

export async function digestLegacyEnvelope(envelopeText) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(envelopeText));
  return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, "0")).join("");
}

/**
 * One-time, fail-closed import. The exact authenticated source envelope is
 * copied unchanged, not decrypted and re-encrypted. D1 batch executes both
 * statements atomically; the receipt is inserted only when the state insert
 * changed one row. An existing destination is never overwritten.
 */
export async function importLegacyEnvelope(db, envelopeText, keyHex, migrationId, sourceRevision) {
  if (!db?.batch || !db?.prepare) throw new Error("A Cloudflare D1 database binding is required.");
  if (typeof migrationId !== "string" || !/^[a-zA-Z0-9._:-]{3,120}$/.test(migrationId)) {
    throw new Error("A valid migration ID is required.");
  }
  if (typeof sourceRevision !== "string" || !sourceRevision.trim() || sourceRevision.length > 200) {
    throw new Error("A source revision is required.");
  }

  const state = normalizeLegacyState(await decryptStateEnvelope(envelopeText, keyHex));
  const digest = await digestLegacyEnvelope(envelopeText);
  const existingReceipt = await db.prepare(
    "SELECT source_revision, verification_digest FROM admin_migration_runs WHERE migration_id = ?"
  ).bind(migrationId).first();

  if (existingReceipt) {
    if (existingReceipt.source_revision !== sourceRevision || existingReceipt.verification_digest !== digest) {
      throw new Error("This migration ID was already used for a different source. Destination was not changed.");
    }
    const importedRow = await db.prepare(
      "SELECT envelope_json FROM admin_state WHERE singleton_id = 1"
    ).first();
    if (!importedRow || await digestLegacyEnvelope(importedRow.envelope_json) !== digest) {
      throw new Error("Migration receipt exists but destination data does not match. Manual recovery is required.");
    }
    return { imported: false, alreadyImported: true, staffCount: state.staff.length, digest };
  }

  const destination = await db.prepare(
    "SELECT revision FROM admin_state WHERE singleton_id = 1"
  ).first();
  if (destination) throw new Error("Cloudflare destination is not empty. Refusing to overwrite existing state.");

  const insertState = db.prepare(
    "INSERT INTO admin_state(singleton_id, revision, envelope_json) VALUES(1, 1, ?) ON CONFLICT(singleton_id) DO NOTHING"
  ).bind(envelopeText);
  const insertReceipt = db.prepare(
    "INSERT INTO admin_migration_runs(migration_id, source_revision, verification_digest) " +
    "SELECT ?, ?, ? WHERE EXISTS (SELECT 1 FROM admin_state WHERE singleton_id = 1 AND revision = 1 AND envelope_json = ?) " +
    "ON CONFLICT(migration_id) DO NOTHING"
  ).bind(migrationId, sourceRevision, digest, envelopeText);
  const results = await db.batch([insertState, insertReceipt]);
  const inserted = Number(results?.[0]?.meta?.changes || 0) === 1;
  const receiptInserted = Number(results?.[1]?.meta?.changes || 0) === 1;
  if (!inserted || !receiptInserted) {
    throw new Error("Import lost a destination race or could not write its receipt. No success is reported.");
  }
  return { imported: true, alreadyImported: false, staffCount: state.staff.length, digest };
}
