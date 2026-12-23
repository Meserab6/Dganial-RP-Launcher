import express from "express";
import { createHmac, randomBytes, scryptSync, timingSafeEqual } from "node:crypto";
import path from "node:path";
import { fileURLToPath } from "node:url";

const app = express();
const PORT = Number(process.env.PORT || 3000);
const USERNAME = process.env.ADMIN_USERNAME || "Meserab6";
const PASSWORD = process.env.ADMIN_PASSWORD || "";
if (PASSWORD.length < 14) {
  throw new Error("Set ADMIN_PASSWORD in Layero environment variables (at least 14 characters).");
}

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const passwordSalt = "dganial-red-admin-v1";
const passwordHash = scryptSync(PASSWORD, passwordSalt, 64);
const sessions = new Map();
const attempts = new Map();
const SESSION_TTL = 12 * 60 * 60 * 1000;
const sign = (value) => createHmac("sha256", PASSWORD).update(value).digest("hex");
const safeEqual = (a, b) => {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  return left.length === right.length && timingSafeEqual(left, right);
};
const jsonError = (res, status, error) => res.status(status).json({ error });

app.disable("x-powered-by");
app.use((req, res, next) => {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("Referrer-Policy", "same-origin");
  res.setHeader("X-Frame-Options", "DENY");
  next();
});
app.use(express.json({ limit: "10kb" }));

function authenticated(req, res, next) {
  const token = (req.get("authorization") || "").replace(/^Bearer\s+/i, "");
  const session = sessions.get(token);
  if (!token || !session || session.expiresAt <= Date.now()) {
    if (token) sessions.delete(token);
    return jsonError(res, 401, "Сессия истекла. Войдите снова.");
  }
  next();
}

app.get("/api/health", (_req, res) => res.json({ ok: true, service: "dganial-red-administration" }));

app.post("/api/auth/login", (req, res) => {
  const username = String(req.body?.username || "").trim();
  const password = String(req.body?.password || "");
  const key = username.toLowerCase() || "unknown";
  const record = attempts.get(key) || { count: 0, until: 0 };
  if (record.until > Date.now()) return jsonError(res, 429, "Слишком много попыток. Попробуйте через 15 минут.");

  const suppliedHash = scryptSync(password.slice(0, 200), passwordSalt, 64);
  const valid = safeEqual(username, USERNAME) && timingSafeEqual(suppliedHash, passwordHash);
  if (!valid) {
    record.count += 1;
    if (record.count >= 5) {
      record.count = 0;
      record.until = Date.now() + 15 * 60 * 1000;
    }
    attempts.set(key, record);
    return jsonError(res, 401, "Неверный логин или пароль");
  }

  attempts.delete(key);
  const token = randomBytes(32).toString("base64url");
  sessions.set(token, { expiresAt: Date.now() + SESSION_TTL });
  res.json({ ok: true, token, user: { username: USERNAME, role: "superadmin" } });
});

app.get("/api/auth/me", authenticated, (_req, res) => {
  res.json({ authenticated: true, user: { username: USERNAME, role: "superadmin" } });
});

app.post("/api/auth/logout", (req, res) => {
  const token = (req.get("authorization") || "").replace(/^Bearer\s+/i, "");
  if (token) sessions.delete(token);
  res.json({ ok: true });
});

app.get("/", (_req, res) => res.sendFile(path.join(__dirname, "index.html")));
app.get("/index.html", (_req, res) => res.sendFile(path.join(__dirname, "index.html")));

app.listen(PORT, "0.0.0.0", () => {
  console.log(`Dganial Red Administration listening on port ${PORT}`);
});
