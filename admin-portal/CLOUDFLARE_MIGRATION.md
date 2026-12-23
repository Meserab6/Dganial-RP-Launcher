# Red Administration — Cloudflare migration

## Goal

Move the complete Red Administration application from the Layero Node.js host to Cloudflare Pages Functions + D1 without changing the public behavior or losing staff data. The Cloudflare deployment must run independently of the owner's phone/computer.

## Current baseline (audited from `admin-portal/server.js`)

The production application is not just a login page. Its API surface includes:

- Authentication: login, current session, logout, owner password change.
- Dashboard and audit log.
- Staff directory, staff creation, role changes, suspension/restoration and deletion.
- Workspace: team chat, reactions, message deletion, announcements, tasks, handovers, promotion requests and private notes.
- Moderation: complaints, punishments and appeals.

The existing `functions/api/[[path]].js` is only a partial prototype. It currently implements a different user/role model and a small subset of authentication and user management. It is **not** a production replacement and must not be used for cutover.

## Data safety design

- Preserve the existing AES-256-GCM encrypted state envelope and its logical collections. Do not convert staff records to plaintext D1 rows.
- D1 stores the encrypted envelope in the singleton `admin_state` row. The `revision` field supports compare-and-swap writes so concurrent requests cannot silently overwrite one another.
- Sessions and login throttling are stored separately as hashes/metadata only; never store raw session tokens.
- The migration marker records a source revision and verification digest. Import must be idempotent and refuse to overwrite a newer destination revision.
- Keep the existing Layero service and GitHub encrypted source branch untouched until parity tests, import verification, and owner sign-off are complete.
- Never rotate `STAFF_ENCRYPTION_KEY` as part of this migration. The existing key is required to decrypt the source envelope.

## Phases and release gates

1. **Foundation (this change):** D1 tables for encrypted state, sessions, throttling and migration receipts. No production routing changes and no data import.
2. **API parity:** port every endpoint listed above, preserving current role hierarchy, authorization checks, audit events, request/response shapes and recovery behavior. Add tests for allowed and denied actions.
3. **Encrypted import:** one-time, idempotent import of the exact encrypted source state. Verify decryption, collection counts, account IDs, role assignments and digest before accepting writes.
4. **Preview deployment:** test login, staff management, workspace, moderation, mobile UI, session expiry, rate limits and concurrent writes against a non-production D1 database.
5. **Cutover:** only after explicit owner approval, point the public domain to Cloudflare. Keep Layero and the source encrypted GitHub branch as rollback sources until the new deployment is proven stable.

## Required Cloudflare configuration (not stored in Git)

- Pages project root: `admin-portal`.
- Build output directory: `.` (static `index.html` plus `functions/`).
- D1 binding: `DB`, database name `red-administration-db`, existing database ID from `wrangler.toml`.
- Secrets must be configured through Cloudflare's secret manager, never committed: `STAFF_ENCRYPTION_KEY`, a one-time `MIGRATION_SECRET` (only while importing), and any required origin configuration.
- Apply D1 migrations from `admin-portal/migrations` before deploying the Worker API.

## Current status

Foundation schema only. No account data has been copied, no secrets have been changed, no public domain has been switched, and the partial Worker API remains unsuitable for production.
