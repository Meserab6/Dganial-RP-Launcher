import test from "node:test";
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { setTimeout as delay } from "node:timers/promises";
import { fileURLToPath } from "node:url";

const cwd = fileURLToPath(new URL(".", import.meta.url));
const port = 20000 + Math.floor(Math.random() * 20000);
const origin = `http://127.0.0.1:${port}`;
const ownerPassword = "test-only-password-12345";

async function waitUntilReady(child) {
  const deadline = Date.now() + 10_000;
  let lastError;
  while (Date.now() < deadline) {
    if (child.exitCode !== null) {
      throw new Error(`Server exited early (code ${child.exitCode}).`);
    }
    try {
      const response = await fetch(`${origin}/api/health`);
      if (response.ok) return;
    } catch (error) {
      lastError = error;
    }
    await delay(100);
  }
  throw new Error(`Server did not become ready: ${lastError || "timeout"}`);
}

test("owner portal serves pages and enforces the authentication flow", async (t) => {
  const child = spawn(process.execPath, ["server.js"], {
    cwd,
    env: {
      ...process.env,
      PORT: String(port),
      STAFF_DATA_FILE: `${process.env.TMPDIR || "/tmp"}/dganial-admin-${port}/staff.json`,
      ADMIN_USERNAME: "Meserab6",
      ADMIN_PASSWORD: ownerPassword,
    },
    stdio: ["ignore", "pipe", "pipe"],
  });
  let stderr = "";
  child.stderr.setEncoding("utf8");
  child.stderr.on("data", (chunk) => { stderr += chunk; });

  try {
    await waitUntilReady(child).catch((error) => {
      throw new Error(`${error.message}\n${stderr}`);
    });

    await t.test("health endpoint and login page respond", async () => {
      const health = await fetch(`${origin}/api/health`);
      assert.equal(health.status, 200);
      assert.deepEqual(await health.json(), {
        ok: true,
        service: "dganial-administration",
      });

      const page = await fetch(origin);
      assert.equal(page.status, 200);
      assert.match(await page.text(), /Вход в систему/);
    });

    await t.test("private endpoint rejects requests without a session", async () => {
      const response = await fetch(`${origin}/api/auth/me`);
      assert.equal(response.status, 401);
    });

    await t.test("owner can log in, inspect the session and log out", async () => {
      const failed = await fetch(`${origin}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "Meserab6", password: "wrong-password" }),
      });
      assert.equal(failed.status, 401);

      const login = await fetch(`${origin}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "Meserab6", password: ownerPassword }),
      });
      assert.equal(login.status, 200);
      const data = await login.json();
      assert.equal(data.user.username, "Meserab6");
      assert.equal(data.user.role, "owner");
      assert.ok(data.token);

      const me = await fetch(`${origin}/api/auth/me`, {
        headers: { Authorization: `Bearer ${data.token}` },
      });
      assert.equal(me.status, 200);
      assert.equal((await me.json()).authenticated, true);

      const rejectedChange = await fetch(`${origin}/api/auth/change-password`, {
        method: "POST",
        headers: { Authorization: `Bearer ${data.token}`, "Content-Type": "application/json" },
        body: JSON.stringify({ currentPassword: "wrong-current-password", newPassword: "new-owner-password-12345" }),
      });
      assert.equal(rejectedChange.status, 401);

      const changed = await fetch(`${origin}/api/auth/change-password`, {
        method: "POST",
        headers: { Authorization: `Bearer ${data.token}`, "Content-Type": "application/json" },
        body: JSON.stringify({ currentPassword: ownerPassword, newPassword: "new-owner-password-12345" }),
      });
      assert.equal(changed.status, 200);

      const logout = await fetch(`${origin}/api/auth/logout`, {
        method: "POST",
        headers: { Authorization: `Bearer ${data.token}` },
      });
      assert.equal(logout.status, 200);

      const afterLogout = await fetch(`${origin}/api/auth/me`, {
        headers: { Authorization: `Bearer ${data.token}` },
      });
      assert.equal(afterLogout.status, 401);

      const newLogin = await fetch(`${origin}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "Meserab6", password: "new-owner-password-12345" }),
      });
      assert.equal(newLogin.status, 200);
      const newLoginData = await newLogin.json();
      const newLogout = await fetch(`${origin}/api/auth/logout`, {
        method: "POST",
        headers: { Authorization: `Bearer ${newLoginData.token}` },
      });
      assert.equal(newLogout.status, 200);
    });

    await t.test("repeated failed logins trigger a temporary lockout", async () => {
      for (let attempt = 0; attempt < 5; attempt += 1) {
        const response = await fetch(`${origin}/api/auth/login`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ username: "Meserab6", password: "wrong-password" }),
        });
        assert.equal(response.status, 401);
      }
      const locked = await fetch(`${origin}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "Meserab6", password: ownerPassword }),
      });
      assert.equal(locked.status, 429);
    });
  } finally {
    child.kill("SIGTERM");
    await Promise.race([
      new Promise((resolve) => child.once("exit", resolve)),
      delay(2_000),
    ]);
    if (child.exitCode === null) child.kill("SIGKILL");
  }
});
