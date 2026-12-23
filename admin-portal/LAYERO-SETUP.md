# Layero deployment — Red Administration

This folder is a single Node.js application: it serves the existing login page and its API from the same Layero origin.

## Layero project settings

- Repository: `Meserab6/Dganial-RP-Launcher`
- Application/root directory: `admin-portal`
- Runtime: Node.js 20 or newer
- Install: `npm install`
- Start: `npm start`
- Port: use the platform-provided `PORT`

## Environment variables

Set these in the Layero project settings (never commit them):

- `ADMIN_USERNAME`: `Meserab6` (optional; this is also the default)
- `ADMIN_PASSWORD`: a new, unique password of at least 14 characters

Do not reuse a password previously sent in chat. Do not put the password in GitHub, source files, or chat.

## Checks

After deploying, open `/api/health`. A healthy server returns JSON with `ok: true`.
The login page calls the same-origin `/api` endpoints. No external API host or database is required.

This first version intentionally supports one main administrator. Session tokens are held in memory and expire after 12 hours; if the app restarts or wakes from sleep, sign in again.
