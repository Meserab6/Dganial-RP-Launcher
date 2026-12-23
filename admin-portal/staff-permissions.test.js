import test from "node:test";
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { setTimeout as delay } from "node:timers/promises";
import { fileURLToPath } from "node:url";

const cwd = fileURLToPath(new URL(".", import.meta.url));
const port = 30000 + Math.floor(Math.random() * 20000);
const origin = `http://127.0.0.1:${port}`;
const ownerPassword = "test-owner-password-12345";
const staffPassword = "test-staff-password-12345";

async function request(path, token, options = {}) {
  const response = await fetch(origin + path, {
    ...options,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.body ? { "Content-Type": "application/json" } : {}),
      ...(options.headers || {}),
    },
  });
  const data = await response.json().catch(() => ({}));
  return { response, data };
}

test("all staff roles can view the directory and only delete lower-ranked staff", async () => {
  const dataFile = `${process.env.TMPDIR || "/tmp"}/dganial-staff-permissions-${port}/staff.json`;
  const child = spawn(process.execPath, ["server.js"], {
    cwd,
    env: {
      ...process.env,
      PORT: String(port),
      STAFF_DATA_FILE: dataFile,
      ADMIN_USERNAME: "Meserab6",
      ADMIN_PASSWORD: ownerPassword,
    },
    stdio: ["ignore", "pipe", "pipe"],
  });
  let stderr = "";
  child.stderr.setEncoding("utf8");
  child.stderr.on("data", chunk => { stderr += chunk; });

  try {
    const deadline = Date.now() + 10_000;
    while (Date.now() < deadline) {
      if (child.exitCode !== null) throw new Error(`Server exited early: ${stderr}`);
      try {
        const response = await fetch(origin + "/api/health");
        if (response.ok) break;
      } catch {}
      await delay(100);
    }

    const ownerLogin = await request("/api/auth/login", null, {
      method: "POST",
      body: JSON.stringify({ username: "Meserab6", password: ownerPassword }),
    });
    assert.equal(ownerLogin.response.status, 200, JSON.stringify(ownerLogin.data));
    const ownerToken = ownerLogin.data.token;

    async function create(username, role) {
      const result = await request("/api/staff", ownerToken, {
        method: "POST",
        body: JSON.stringify({ username, password: staffPassword, role }),
      });
      assert.equal(result.response.status, 201, JSON.stringify(result.data));
      return result.data.staff;
    }

    const lower = await create("StaffLower", "helper");
    await create("StaffBoss", "senior_helper");
    const higher = await create("StaffHigher", "admin_1");

    const staffLogin = await request("/api/auth/login", null, {
      method: "POST",
      body: JSON.stringify({ username: "StaffBoss", password: staffPassword }),
    });
    assert.equal(staffLogin.response.status, 200);
    assert.equal(staffLogin.data.permissions.viewStaff, true);
    assert.equal(staffLogin.data.permissions.manageStaff, false);
    const staffToken = staffLogin.data.token;

    const directory = await request("/api/staff", staffToken);
    assert.equal(directory.response.status, 200, JSON.stringify(directory.data));
    assert.deepEqual(
      directory.data.staff.map(person => person.username).sort(),
      ["StaffBoss", "StaffHigher", "StaffLower"],
    );
    assert.equal(directory.data.staff.find(person => person.id === lower.id).canDelete, true);
    assert.equal(directory.data.staff.find(person => person.id === higher.id).canDelete, false);

    const deniedCreate = await request("/api/staff", staffToken, {
      method: "POST",
      body: JSON.stringify({ username: "StaffExtra", password: staffPassword, role: "helper" }),
    });
    assert.equal(deniedCreate.response.status, 403);

    const deleted = await request(`/api/staff/${lower.id}`, staffToken, { method: "DELETE" });
    assert.equal(deleted.response.status, 200, JSON.stringify(deleted.data));

    const deniedHigherDelete = await request(`/api/staff/${higher.id}`, staffToken, { method: "DELETE" });
    assert.equal(deniedHigherDelete.response.status, 403);

    const afterDelete = await request("/api/staff", staffToken);
    assert.equal(afterDelete.response.status, 200);
    assert.equal(afterDelete.data.staff.some(person => person.id === lower.id), false);
    assert.equal(afterDelete.data.staff.some(person => person.id === higher.id), true);
  } finally {
    child.kill("SIGTERM");
    await Promise.race([
      new Promise(resolve => child.once("exit", resolve)),
      delay(2_000),
    ]);
    if (child.exitCode === null) child.kill("SIGKILL");
  }
});
