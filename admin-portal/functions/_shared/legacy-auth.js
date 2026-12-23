import { createHash, randomBytes, scryptSync, timingSafeEqual } from "node:crypto";

const PASSWORD_MAX_LENGTH = 200;
const PASSWORD_SALT_HEX = /^[a-f0-9]{32}$/i;
const PASSWORD_HASH_HEX = /^[a-f0-9]{128}$/i;
const SESSION_TTL_SECONDS = 12 * 60 * 60;

/**
 * Verify the exact legacy Layero password format:
 * scrypt(password.slice(0, 200), 16-byte salt, 64-byte output).
 * Existing password records are verified in place; no re-hashing or reset.
 */
export function verifyLegacyPassword(password, record) {
  if (typeof password !== "string" || !record ||
      !PASSWORD_SALT_HEX.test(record.salt || "") ||
      !PASSWORD_HASH_HEX.test(record.passwordHash || "")) return false;

  const supplied = scryptSync(password.slice(0, PASSWORD_MAX_LENGTH),
    Buffer.from(record.salt, "hex"), 64);
  const expected = Buffer.from(record.passwordHash, "hex");
  return supplied.length === expected.length && timingSafeEqual(supplied, expected);
}

/** SHA-256 token fingerprint; raw bearer tokens are never stored in D1. */
export function hashSessionToken(token) {
  if (typeof token !== "string" || token.length < 40 || token.length > 200) {
    throw new Error("Invalid session token.");
  }
  return createHash("sha256").update(token, "utf8").digest("hex");
}

/**
 * Persist a 12-hour bearer session in D1. subjectId is "owner" or the
 * unchanged legacy staff ID. Times are Unix seconds to match API expiry logic.
 */
export async function createLegacySession(db, subjectId, nowSeconds = Math.floor(Date.now() / 1000)) {
  if (!db?.prepare || typeof subjectId !== "string" || !subjectId || subjectId.length > 200) {
    throw new Error("A D1 database and valid session subject are required.");
  }
  const token = randomBytes(32).toString("base64url");
  const expiresAt = nowSeconds + SESSION_TTL_SECONDS;
  await db.prepare(
    "INSERT INTO admin_sessions_v2(token_hash, subject_id, expires_at) VALUES(?, ?, ?)"
  ).bind(hashSessionToken(token), subjectId, expiresAt).run();
  return { token, expiresAt };
}

export async function readLegacySession(db, token, nowSeconds = Math.floor(Date.now() / 1000)) {
  if (!db?.prepare) throw new Error("A D1 database binding is required.");
  const tokenHash = hashSessionToken(token);
  const row = await db.prepare(
    "SELECT subject_id, expires_at FROM admin_sessions_v2 WHERE token_hash = ?"
  ).bind(tokenHash).first();
  if (!row) return null;
  if (!Number.isSafeInteger(Number(row.expires_at)) || Number(row.expires_at) <= nowSeconds) {
    await db.prepare("DELETE FROM admin_sessions_v2 WHERE token_hash = ?").bind(tokenHash).run();
    return null;
  }
  return { subjectId: row.subject_id, expiresAt: Number(row.expires_at) };
}

export async function revokeLegacySession(db, token) {
  if (!db?.prepare) throw new Error("A D1 database binding is required.");
  await db.prepare("DELETE FROM admin_sessions_v2 WHERE token_hash = ?")
    .bind(hashSessionToken(token)).run();
}

export async function pruneExpiredLegacySessions(db, nowSeconds = Math.floor(Date.now() / 1000)) {
  if (!db?.prepare) throw new Error("A D1 database binding is required.");
  const result = await db.prepare("DELETE FROM admin_sessions_v2 WHERE expires_at <= ?")
    .bind(nowSeconds).run();
  return Number(result.meta?.changes || 0);
}
