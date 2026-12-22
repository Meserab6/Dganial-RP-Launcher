# Dganial RP — Red Administration API

Private TypeScript/Bun API intended for Prisma Compute + Prisma Postgres.

## Environment variables
- `DATABASE_URL`: Prisma Postgres connection string (never commit it).
- `ADMIN_ORIGIN`: exact Layero frontend origin.
- `BOOTSTRAP_SECRET`: one-time random setup secret; remove immediately after the first administrator is created.

## First administrator
After deployment, call `POST /auth/bootstrap` once with JSON:
`{ "secret": "<BOOTSTRAP_SECRET>", "password": "<new unique password>" }`

The endpoint creates only the fixed `Meserab6` superadmin and refuses to run if any account exists. Use a new password not previously shared in chat. Then remove `BOOTSTRAP_SECRET` from the service environment and redeploy.

## API
- `GET /health`
- `POST /auth/login` — username/password; HttpOnly Secure session cookie.
- `GET /auth/me`
- `POST /auth/logout`
- `GET /admin/users` — superadmin only.
- `POST /admin/users` — superadmin creates admin/moderator accounts.

Passwords use Argon2id. Session tokens are random and only their SHA-256 hashes are stored. Login failures are rate-limited per username. Registration is not public.

## Deploy
Deploy this directory as a Bun service on Prisma Compute, attach a Prisma Postgres database, and set the variables above in the platform console. The frontend remains hosted at Layero. Do not commit credentials or connection strings.
