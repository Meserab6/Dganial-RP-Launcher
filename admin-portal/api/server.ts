import { Hono } from "hono";
import { SQL } from "bun";
import { createHash, randomBytes, timingSafeEqual } from "node:crypto";

const app = new Hono();
const PORT = Number(process.env.PORT ?? 3000);
const ORIGIN = process.env.ADMIN_ORIGIN ?? "https://red-administration.layero.app";
const DATABASE_URL = process.env.DATABASE_URL;
const BOOTSTRAP_SECRET = process.env.BOOTSTRAP_SECRET;
if (!DATABASE_URL) throw new Error("DATABASE_URL is required");
const db = new SQL(DATABASE_URL);

const sha256 = (value: string) => createHash("sha256").update(value).digest("hex");
const safeEqual = (a: string, b: string) => {
  const aa = Buffer.from(sha256(a), "hex"), bb = Buffer.from(sha256(b), "hex");
  return timingSafeEqual(aa, bb);
};
const json = (c: any, body: unknown, status = 200) => c.json(body, status);
const cookie = (value: string, maxAge: number) =>
  `admin_session=${value}; HttpOnly; Secure; SameSite=None; Path=/; Max-Age=${maxAge}`;
const clearCookie = "admin_session=; HttpOnly; Secure; SameSite=None; Path=/; Max-Age=0";

app.use("*", async (c, next) => {
  const origin = c.req.header("Origin");
  if (origin && origin !== ORIGIN) return json(c, { error: "Origin not allowed" }, 403);
  if (origin === ORIGIN) {
    c.header("Access-Control-Allow-Origin", ORIGIN);
    c.header("Access-Control-Allow-Credentials", "true");
    c.header("Vary", "Origin");
    c.header("Access-Control-Allow-Headers", "Content-Type, Authorization");
    c.header("Access-Control-Allow-Methods", "GET,POST,OPTIONS");
  }
  if (c.req.method === "OPTIONS") return c.body(null, 204);
  c.header("Cache-Control", "no-store");
  await next();
});

await db`
  CREATE TABLE IF NOT EXISTS admin_users (
    id BIGSERIAL PRIMARY KEY,
    username TEXT NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL CHECK (role IN ('superadmin','admin','moderator')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
  )
`;
await db`
  CREATE TABLE IF NOT EXISTS admin_sessions (
    token_hash TEXT PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES admin_users(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
  )
`;
await db`
  CREATE TABLE IF NOT EXISTS admin_login_limits (
    username TEXT PRIMARY KEY,
    failures INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ
  )
`;

app.get("/health", (c) => json(c, { ok: true, service: "dganial-admin-api" }));

app.post("/auth/bootstrap", async (c) => {
  if (!BOOTSTRAP_SECRET) return json(c, { error: "Bootstrap is disabled" }, 404);
  const body = await c.req.json().catch(() => ({} as any));
  const supplied = String(body.secret ?? "");
  if (!safeEqual(supplied, BOOTSTRAP_SECRET)) return json(c, { error: "Invalid setup token" }, 403);
  const count = await db`SELECT COUNT(*)::int AS count FROM admin_users`;
  if (count[0].count !== 0) return json(c, { error: "Initial administrator already exists" }, 409);
  const password = String(body.password ?? "");
  if (password.length < 14 || password.length > 200) return json(c, { error: "Use a password of at least 14 characters" }, 400);
  const passwordHash = await Bun.password.hash(password, { algorithm: "argon2id" });
  await db`INSERT INTO admin_users (username,password_hash,role) VALUES ('Meserab6',${passwordHash},'superadmin')`;
  return json(c, { ok: true, message: "Initial administrator created. Remove BOOTSTRAP_SECRET from service variables now." }, 201);
});

app.post("/auth/login", async (c) => {
  const body = await c.req.json().catch(() => ({} as any));
  const username = String(body.username ?? "").trim().slice(0, 64);
  const password = String(body.password ?? "");
  if (!username || !password || password.length > 200) return json(c, { error: "Неверный логин или пароль" }, 400);
  const limits = await db`SELECT failures, locked_until FROM admin_login_limits WHERE username=${username}`;
  if (limits[0]?.locked_until && new Date(limits[0].locked_until).getTime() > Date.now()) {
    return json(c, { error: "Слишком много попыток. Попробуйте позже." }, 429);
  }
  const rows = await db`SELECT id, username, password_hash, role FROM admin_users WHERE username=${username} AND active=TRUE LIMIT 1`;
  const valid = rows.length === 1 && await Bun.password.verify(password, rows[0].password_hash);
  if (!valid) {
    await db`INSERT INTO admin_login_limits (username,failures,locked_until)
      VALUES (${username},1,NULL)
      ON CONFLICT (username) DO UPDATE SET
        failures=CASE WHEN admin_login_limits.locked_until IS NOT NULL AND admin_login_limits.locked_until < NOW() THEN 1 ELSE admin_login_limits.failures+1 END,
        locked_until=CASE WHEN (CASE WHEN admin_login_limits.locked_until IS NOT NULL AND admin_login_limits.locked_until < NOW() THEN 1 ELSE admin_login_limits.failures+1 END) >= 5 THEN NOW()+INTERVAL '15 minutes' ELSE NULL END`;
    return json(c, { error: "Неверный логин или пароль" }, 401);
  }
  await db`DELETE FROM admin_login_limits WHERE username=${username}`;
  const token = randomBytes(32).toString("base64url");
  await db`INSERT INTO admin_sessions (token_hash,user_id,expires_at) VALUES (${sha256(token)},${rows[0].id},NOW()+INTERVAL '12 hours')`;
  c.header("Set-Cookie", cookie(token, 43200));
  return json(c, { ok: true, token, user: { username: rows[0].username, role: rows[0].role } });
});

async function currentUser(c: any) {
  const raw = c.req.header("Cookie") ?? "";
  const cookieToken = raw.match(/(?:^|;\s*)admin_session=([^;]+)/)?.[1];
  const token = c.req.header("Authorization")?.replace(/^Bearer\s+/i, "") || cookieToken;
  if (!token) return null;
  const rows = await db`SELECT u.id,u.username,u.role FROM admin_sessions s JOIN admin_users u ON u.id=s.user_id WHERE s.token_hash=${sha256(decodeURIComponent(token))} AND s.expires_at>NOW() AND u.active=TRUE LIMIT 1`;
  return rows[0] ?? null;
}

app.get("/auth/me", async (c) => {
  const user = await currentUser(c);
  if (!user) return json(c, { authenticated: false }, 401);
  return json(c, { authenticated: true, user: { username: user.username, role: user.role } });
});

app.post("/auth/logout", async (c) => {
  const raw = c.req.header("Cookie") ?? "";
  const cookieToken = raw.match(/(?:^|;\s*)admin_session=([^;]+)/)?.[1];
  const token = c.req.header("Authorization")?.replace(/^Bearer\s+/i, "") || cookieToken;
  if (token) await db`DELETE FROM admin_sessions WHERE token_hash=${sha256(decodeURIComponent(token))}`;
  c.header("Set-Cookie", clearCookie);
  return json(c, { ok: true });
});

app.get("/admin/users", async (c) => {
  const user = await currentUser(c);
  if (!user) return json(c, { error: "Unauthorized" }, 401);
  if (user.role !== "superadmin") return json(c, { error: "Forbidden" }, 403);
  const users = await db`SELECT id,username,role,active,created_at FROM admin_users ORDER BY id`;
  return json(c, { users });
});

app.post("/admin/users", async (c) => {
  const user = await currentUser(c);
  if (!user) return json(c, { error: "Unauthorized" }, 401);
  if (user.role !== "superadmin") return json(c, { error: "Forbidden" }, 403);
  const body = await c.req.json().catch(() => ({} as any));
  const username = String(body.username ?? "").trim();
  const password = String(body.password ?? "");
  const role = String(body.role ?? "moderator");
  if (!/^[A-Za-z0-9_]{3,32}$/.test(username) || password.length < 14 || password.length > 200 || !["admin","moderator"].includes(role)) {
    return json(c, { error: "Invalid username, password or role" }, 400);
  }
  const passwordHash = await Bun.password.hash(password, { algorithm: "argon2id" });
  try {
    await db`INSERT INTO admin_users (username,password_hash,role) VALUES (${username},${passwordHash},${role})`;
  } catch {
    return json(c, { error: "Username already exists" }, 409);
  }
  return json(c, { ok: true }, 201);
});

Bun.serve({ port: PORT, hostname: "0.0.0.0", fetch: app.fetch });
