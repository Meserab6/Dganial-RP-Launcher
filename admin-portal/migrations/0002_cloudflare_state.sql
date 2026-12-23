-- Cloudflare foundation for the existing encrypted Red Administration store.
-- Personal/staff records remain encrypted as one authenticated AES-GCM envelope.
-- This migration intentionally does not import, delete, or modify any existing data.

CREATE TABLE IF NOT EXISTS admin_state (
  singleton_id INTEGER PRIMARY KEY CHECK (singleton_id = 1),
  revision INTEGER NOT NULL DEFAULT 0 CHECK (revision >= 0),
  envelope_json TEXT NOT NULL,
  updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS admin_sessions_v2 (
  token_hash TEXT PRIMARY KEY,
  subject_id TEXT NOT NULL,
  expires_at INTEGER NOT NULL,
  created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_admin_sessions_v2_expiry
  ON admin_sessions_v2(expires_at);

CREATE TABLE IF NOT EXISTS admin_login_limits_v2 (
  username_key TEXT PRIMARY KEY,
  failures INTEGER NOT NULL DEFAULT 0 CHECK (failures >= 0),
  locked_until INTEGER,
  updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS admin_migration_runs (
  migration_id TEXT PRIMARY KEY,
  source_revision TEXT NOT NULL,
  imported_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
  verification_digest TEXT NOT NULL
);
