const encoder = new TextEncoder();
const decoder = new TextDecoder();

function hexToBytes(value) {
  if (typeof value !== "string" || !/^(?:[a-f0-9]{2})+$/i.test(value)) {
    throw new Error("STAFF_ENCRYPTION_KEY must be exactly 64 hexadecimal characters.");
  }
  const bytes = new Uint8Array(value.length / 2);
  for (let i = 0; i < bytes.length; i++) bytes[i] = Number.parseInt(value.slice(i * 2, i * 2 + 2), 16);
  return bytes;
}

function bytesToHex(bytes) {
  return Array.from(bytes, value => value.toString(16).padStart(2, "0")).join("");
}

function toBase64(bytes) {
  let binary = "";
  for (let offset = 0; offset < bytes.length; offset += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(offset, offset + 0x8000));
  }
  return btoa(binary);
}

function fromBase64(value) {
  const binary = atob(value);
  return Uint8Array.from(binary, character => character.charCodeAt(0));
}

async function importEncryptionKey(keyHex, usage) {
  const raw = hexToBytes(keyHex);
  if (raw.length !== 32) throw new Error("STAFF_ENCRYPTION_KEY must be exactly 64 hexadecimal characters.");
  return crypto.subtle.importKey("raw", raw, { name: "AES-GCM" }, false, usage);
}

/**
 * Encrypts the existing Layero state using the same AES-256-GCM envelope:
 * { version, algorithm, iv, tag, ciphertext }. This keeps the encrypted
 * payload byte-compatible with server.js and never stores staff data in
 * plaintext D1 columns.
 */
export async function encryptStateEnvelope(state, keyHex) {
  const key = await importEncryptionKey(keyHex, ["encrypt"]);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const plaintext = encoder.encode(JSON.stringify(state));
  const sealed = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv, tagLength: 128 }, key, plaintext));
  const ciphertext = sealed.subarray(0, sealed.length - 16);
  const tag = sealed.subarray(sealed.length - 16);
  return JSON.stringify({
    version: 1,
    algorithm: "aes-256-gcm",
    iv: bytesToHex(iv),
    tag: bytesToHex(tag),
    ciphertext: toBase64(ciphertext)
  });
}

export async function decryptStateEnvelope(envelopeText, keyHex) {
  let envelope;
  try { envelope = JSON.parse(envelopeText); }
  catch { throw new Error("Encrypted staff store contains invalid JSON."); }
  if (!envelope || envelope.version !== 1 || envelope.algorithm !== "aes-256-gcm" ||
      !/^[a-f0-9]{24}$/i.test(envelope.iv || "") ||
      !/^[a-f0-9]{32}$/i.test(envelope.tag || "") ||
      typeof envelope.ciphertext !== "string") {
    throw new Error("Encrypted staff store has an invalid format.");
  }
  const key = await importEncryptionKey(keyHex, ["decrypt"]);
  const iv = Uint8Array.from(envelope.iv.match(/.{2}/g), pair => Number.parseInt(pair, 16));
  const tag = Uint8Array.from(envelope.tag.match(/.{2}/g), pair => Number.parseInt(pair, 16));
  const ciphertext = fromBase64(envelope.ciphertext);
  const sealed = new Uint8Array(ciphertext.length + tag.length);
  sealed.set(ciphertext);
  sealed.set(tag, ciphertext.length);
  let plaintext;
  try {
    plaintext = await crypto.subtle.decrypt({ name: "AES-GCM", iv, tagLength: 128 }, key, sealed);
  } catch {
    throw new Error("Encrypted staff store authentication failed; data was not changed.");
  }
  const state = JSON.parse(decoder.decode(plaintext));
  if (!state || typeof state !== "object" || Array.isArray(state) || !Array.isArray(state.staff)) {
    throw new Error("Decrypted staff store has an invalid format.");
  }
  return state;
}

/**
 * Reads only the encrypted envelope and its monotonic revision from D1.
 */
export async function readEncryptedState(db, keyHex) {
  const row = await db.prepare(
    "SELECT revision, envelope_json FROM admin_state WHERE singleton_id = 1"
  ).first();
  if (!row) return { state: null, revision: null };
  return {
    state: await decryptStateEnvelope(row.envelope_json, keyHex),
    revision: Number(row.revision)
  };
}

/**
 * Compare-and-swap write. Pass expectedRevision=null only for first import.
 * A false result means another request wrote first; callers must reload and
 * merge before retrying. No overwrite is attempted automatically.
 */
export async function writeEncryptedState(db, keyHex, state, expectedRevision) {
  if (!Array.isArray(state?.staff)) throw new Error("Refusing to store an invalid staff state.");
  const envelope = await encryptStateEnvelope(state, keyHex);
  if (expectedRevision === null) {
    const result = await db.prepare(
      "INSERT INTO admin_state(singleton_id, revision, envelope_json) VALUES(1, 1, ?) ON CONFLICT(singleton_id) DO NOTHING"
    ).bind(envelope).run();
    return { saved: Number(result.meta?.changes || 0) === 1, revision: 1 };
  }
  if (!Number.isSafeInteger(expectedRevision) || expectedRevision < 0) {
    throw new Error("A valid expected D1 revision is required.");
  }
  const result = await db.prepare(
    "UPDATE admin_state SET envelope_json = ?, revision = revision + 1, updated_at = CURRENT_TIMESTAMP WHERE singleton_id = 1 AND revision = ?"
  ).bind(envelope, expectedRevision).run();
  const saved = Number(result.meta?.changes || 0) === 1;
  return { saved, revision: saved ? expectedRevision + 1 : null };
}
