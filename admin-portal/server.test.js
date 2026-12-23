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

      const dashboard = await fetch(`${origin}/api/dashboard`, {
        headers: { Authorization: `Bearer ${data.token}` },
      });
      assert.equal(dashboard.status, 200);
      const dashboardData = await dashboard.json();
      assert.equal(dashboardData.canViewStaff, true);
      assert.deepEqual(dashboardData.stats, {
        totalStaff: 0,
        activeStaffSessions: 0,
        roleCount: 0,
      });
      assert.deepEqual(dashboardData.recentStaff, []);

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
      const audit = await fetch(`${origin}/api/audit-log?limit=100`, { headers: { Authorization: `Bearer ${newLoginData.token}` } });
      assert.equal(audit.status, 200);
      const auditData = await audit.json();
      assert.ok(auditData.events.some(event => event.action === "login_success"));
      assert.ok(auditData.events.some(event => event.action === "login_failed"));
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


test("owner initializes a fresh encrypted GitHub staff store when the file is missing", async (t) => {
  const child = spawn(process.execPath, ["--import", "./github-missing-fetch-fixture.js", "server.js"], {
    cwd,
    env: {
      ...process.env,
      PORT: String(port + 1),
      STAFF_DATA_FILE: `${process.env.TMPDIR || "/tmp"}/dganial-admin-fresh-${port}/staff.json`,
      ADMIN_USERNAME: "Meserab6",
      ADMIN_PASSWORD: ownerPassword,
      GITHUB_TOKEN: "test-token",
      STAFF_ENCRYPTION_KEY: "a".repeat(64),
    },
    stdio: ["ignore", "pipe", "pipe"],
  });
  let stderr = "";
  child.stderr.setEncoding("utf8");
  child.stderr.on("data", (chunk) => { stderr += chunk; });
  const freshOrigin = `http://127.0.0.1:${port + 1}`;
  const headers = (token) => ({ Authorization: `Bearer ${token}`, "Content-Type": "application/json" });

  try {
    const deadline = Date.now() + 10_000;
    let ready = false;
    while (Date.now() < deadline) {
      if (child.exitCode !== null) throw new Error(`Server exited early (code ${child.exitCode}).\n${stderr}`);
      try {
        const response = await fetch(`${freshOrigin}/api/health`);
        if (response.ok) { ready = true; break; }
      } catch {}
      await delay(100);
    }
    assert.equal(ready, true, `Server did not become ready.\n${stderr}`);

    await t.test("owner receives normal permissions and an empty staff directory", async () => {
      const login = await fetch(`${freshOrigin}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "Meserab6", password: ownerPassword }),
      });
      assert.equal(login.status, 200);
      const data = await login.json();
      assert.equal(data.recoveryMode, false);
      assert.equal(data.permissions.manageStaff, true);
      assert.ok(data.token);

      const staff = await fetch(`${freshOrigin}/api/staff`, { headers: headers(data.token) });
      assert.equal(staff.status, 200);
      assert.deepEqual((await staff.json()).staff, []);

      const created = await fetch(`${freshOrigin}/api/staff`, {
        method: "POST",
        headers: headers(data.token),
        body: JSON.stringify({ username: "NewStaff", password: "a-secure-password-123", role: "helper" }),
      });
      assert.equal(created.status, 201);
      const listing = await fetch(`${freshOrigin}/api/staff`, { headers: headers(data.token) });
      const listed = await listing.json();
      assert.equal(listed.staff.length, 1);
      const staffMember = listed.staff[0];
      assert.equal(staffMember.status, "active");
      assert.equal(staffMember.roleHistory.length, 1);

      const changedRole = await fetch(`${freshOrigin}/api/staff/${staffMember.id}/role`, {
        method: "PATCH", headers: headers(data.token),
        body: JSON.stringify({ role: "admin_1" }),
      });
      assert.equal(changedRole.status, 200);
      assert.equal((await changedRole.json()).staff.role, "admin_1");
      const afterRoleChange = await fetch(`${freshOrigin}/api/staff`, { headers: headers(data.token) });
      assert.equal((await afterRoleChange.json()).staff[0].roleHistory.length, 2);

      const suspended = await fetch(`${freshOrigin}/api/staff/${staffMember.id}/status`, {
        method: "PATCH", headers: headers(data.token),
        body: JSON.stringify({ status: "suspended", reason: "Тестовая проверка" }),
      });
      assert.equal(suspended.status, 200);
      assert.equal((await suspended.json()).staff.status, "suspended");
      const suspendedLogin = await fetch(`${freshOrigin}/api/auth/login`, {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "NewStaff", password: "a-secure-password-123" }),
      });
      assert.equal(suspendedLogin.status, 403);

      const restored = await fetch(`${freshOrigin}/api/staff/${staffMember.id}/status`, {
        method: "PATCH", headers: headers(data.token),
        body: JSON.stringify({ status: "active" }),
      });
      assert.equal(restored.status, 200);
      assert.equal((await restored.json()).staff.status, "active");
      const activeLogin = await fetch(`${freshOrigin}/api/auth/login`, {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "NewStaff", password: "a-secure-password-123" }),
      });
      assert.equal(activeLogin.status, 200);
      const helperCreate = await fetch(`${freshOrigin}/api/staff`, {
        method: "POST", headers: headers(data.token),
        body: JSON.stringify({ username: "SecondHelper", password: "a-secure-password-456", role: "helper" }),
      });
      assert.equal(helperCreate.status, 201);
      const adminData = await activeLogin.json();
      const helperLogin = await fetch(`${freshOrigin}/api/auth/login`, {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "SecondHelper", password: "a-secure-password-456" }),
      });
      assert.equal(helperLogin.status, 200);
      const helperData = await helperLogin.json();
      const helperList = await fetch(`${freshOrigin}/api/staff`, { headers: headers(helperData.token) });
      const helperListData = await helperList.json();
      assert.equal(helperList.status, 200);
      assert.equal(helperListData.staff.length, 2, "staff roles can see the full staff directory");
      assert.equal(helperListData.staff.find(person => person.username === "NewStaff").canDelete, false);
      assert.equal(helperListData.staff.find(person => person.username === "SecondHelper").canDelete, false);

      const forbiddenHigherDelete = await fetch(`${freshOrigin}/api/staff/${staffMember.id}`, {
        method: "DELETE", headers: headers(helperData.token),
      });
      assert.equal(forbiddenHigherDelete.status, 403);
      const equalHelper = helperListData.staff.find(person => person.username === "SecondHelper");
      const forbiddenEqualDelete = await fetch(`${freshOrigin}/api/staff/${equalHelper.id}`, {
        method: "DELETE", headers: headers(helperData.token),
      });
      assert.equal(forbiddenEqualDelete.status, 403);

      const permittedLowerDelete = await fetch(`${freshOrigin}/api/staff/${equalHelper.id}`, {
        method: "DELETE", headers: headers(adminData.token),
      });
      assert.equal(permittedLowerDelete.status, 200, "a higher-ranked employee can delete a lower-ranked employee");
    });

    await t.test("unknown staff login is rejected normally instead of entering recovery mode", async () => {
      const login = await fetch(`${freshOrigin}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "Javelin", password: "any-password" }),
      });
      assert.equal(login.status, 401);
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


test("complaints, punishments and appeals are protected and persisted in moderation storage", async (t) => {
  const testPort = port + 2;
  const testOrigin = `http://127.0.0.1:${testPort}`;
  const child = spawn(process.execPath, ["server.js"], {
    cwd,
    env: { ...process.env, PORT: String(testPort),
      STAFF_DATA_FILE: `${process.env.TMPDIR || "/tmp"}/dganial-moderation-${testPort}/staff.json`,
      ADMIN_USERNAME: "Meserab6", ADMIN_PASSWORD: ownerPassword },
    stdio: ["ignore", "pipe", "pipe"],
  });
  let stderr = "";
  child.stderr.setEncoding("utf8");
  child.stderr.on("data", chunk => { stderr += chunk; });
  const headers = token => ({ Authorization: `Bearer ${token}`, "Content-Type": "application/json" });
  const request = async (path, token, body, method = "GET") => fetch(testOrigin + path, {
    method, headers: headers(token), ...(body === undefined ? {} : { body: JSON.stringify(body) })
  });
  try {
    const deadline = Date.now() + 10_000;
    while (Date.now() < deadline) {
      if (child.exitCode !== null) throw new Error(`Server exited early.\n${stderr}`);
      try { if ((await fetch(testOrigin + "/api/health")).ok) break; } catch {}
      await delay(100);
    }
    const login = await fetch(testOrigin + "/api/auth/login", { method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username: "Meserab6", password: ownerPassword }) });
    assert.equal(login.status, 200);
    const owner = (await login.json()).token;
    const createdStaff = await request("/api/staff", owner,
      { username: "AppealTester", password: "a-secure-password-123", role: "helper" }, "POST");
    assert.equal(createdStaff.status, 201);
    const staffLogin = await fetch(testOrigin + "/api/auth/login", { method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username: "AppealTester", password: "a-secure-password-123" }) });
    assert.equal(staffLogin.status, 200);
    const staffToken = (await staffLogin.json()).token;

    const staffComplaint = await request("/api/complaints", staffToken,
      { category: "Нарушение правил", target: "Player_1", description: "Сотрудник не должен подавать жалобу" }, "POST");
    assert.equal(staffComplaint.status, 403, "staff accounts cannot submit player complaints");
    const ownerComplaint = await request("/api/complaints", owner,
      { category: "Нарушение правил", target: "Player_1", description: "Руководство тоже не подаёт жалобы игроков" }, "POST");
    assert.equal(ownerComplaint.status, 403, "management accounts cannot submit player complaints");
    assert.equal((await request("/api/moderation", staffToken)).status, 403);

    const punishment = await request("/api/moderation/punishments", owner,
      { target: "AppealTester", type: "warning", reason: "Тестовое предупреждение" }, "POST");
    assert.equal(punishment.status, 201);
    const punishmentId = (await punishment.json()).punishment.id;
    const myPunishments = await request("/api/my-punishments", staffToken);
    assert.equal(myPunishments.status, 200);
    assert.equal((await myPunishments.json()).punishments.length, 1);

    const appeal = await request("/api/appeals", staffToken,
      { punishmentId, reason: "Прошу пересмотреть" }, "POST");
    assert.equal(appeal.status, 201);
    const appealId = (await appeal.json()).appeal.id;
    const updateAppeal = await request(`/api/moderation/appeals/${appealId}`, owner,
      { status: "approved", response: "Решение принято" }, "PATCH");
    assert.equal(updateAppeal.status, 200);
    const moderation = await request("/api/moderation", owner);
    assert.equal(moderation.status, 200);
    const data = await moderation.json();
    assert.deepEqual(data.complaints, [], "no staff-generated complaints are stored");
    assert.equal(data.appeals[0].status, "approved");
    assert.equal(data.punishments.length, 1);
    
    const workspaceUnauthorized = await fetch(testOrigin + "/api/workspace");
    assert.equal(workspaceUnauthorized.status, 401);
    const staffWorkspace = await request("/api/workspace", staffToken);
    assert.equal(staffWorkspace.status, 200);
    assert.equal((await staffWorkspace.json()).isManager, false);
    assert.equal((await request("/api/workspace/announcements", staffToken,
      { title: "Нельзя", body: "Сотрудник не должен публиковать объявление" }, "POST")).status, 403);
    assert.equal((await request("/api/workspace/tasks", staffToken,
      { title: "Нельзя", description: "Сотрудник не должен назначать задачу" }, "POST")).status, 403);
    const chat = await request("/api/workspace/chat", staffToken,
      { message: "Всем привет, смену принял." }, "POST");
    assert.equal(chat.status, 201);
    const handover = await request("/api/workspace/handovers", staffToken,
      { title: "Передача тестовой смены", summary: "Проверить заявки и закрыть обращения." }, "POST");
    assert.equal(handover.status, 201);
    const note = await request("/api/workspace/notes", staffToken,
      { title: "Личная заметка", body: "Не показывать другим сотрудникам." }, "POST");
    assert.equal(note.status, 201);
    const promotion = await request("/api/workspace/promotions", staffToken,
      { requestedRole: "senior_helper", reason: "Выполняю обязанности старшего хелпера." }, "POST");
    assert.equal(promotion.status, 201);
    const promotionId = (await promotion.json()).request.id;
    const staffDirectory = await request("/api/staff", owner);
    const staffId = (await staffDirectory.json()).staff.find(person => person.username === "AppealTester").id;
    const announcement = await request("/api/workspace/announcements", owner,
      { title: "Собрание команды", body: "Собрание состоится сегодня." }, "POST");
    assert.equal(announcement.status, 201);
    const task = await request("/api/workspace/tasks", owner,
      { title: "Проверить отчёты", description: "Проверить отчёты за неделю.", assignedTo: staffId }, "POST");
    assert.equal(task.status, 201);
    const taskId = (await task.json()).task.id;
    const staffTasks = await request("/api/workspace", staffToken);
    assert.equal((await staffTasks.json()).tasks.length, 1);
    const taskUpdate = await request("/api/workspace/tasks/" + taskId, staffToken,
      { status: "done" }, "PATCH");
    assert.equal(taskUpdate.status, 200);
    const ownerWorkspace = await request("/api/workspace", owner);
    const ownerWorkspaceData = await ownerWorkspace.json();
    assert.equal(ownerWorkspaceData.isManager, true);
    assert.equal(ownerWorkspaceData.announcements.length, 1);
    assert.equal(ownerWorkspaceData.tasks[0].status, "done");
    assert.equal(ownerWorkspaceData.chatMessages.length, 1);
    assert.equal(ownerWorkspaceData.handovers.length, 1);
    assert.equal(ownerWorkspaceData.personalNotes.length, 0, "personal notes must not be visible to management");
    assert.equal(ownerWorkspaceData.promotionRequests.length, 1);
    const staffCannotReviewPromotion = await request("/api/workspace/promotions/" + promotionId, staffToken,
      { status: "approved", response: "Попытка сотрудника рассмотреть заявку" }, "PATCH");
    assert.equal(staffCannotReviewPromotion.status, 403);
    const approvedPromotion = await request("/api/workspace/promotions/" + promotionId, owner,
      { status: "approved", response: "Одобрено. Должность изменяется отдельно в разделе персонала." }, "PATCH");
    assert.equal(approvedPromotion.status, 200);
    const staffWorkspaceAfter = await (await request("/api/workspace", staffToken)).json();
    assert.equal(staffWorkspaceAfter.personalNotes.length, 1);
    assert.equal(staffWorkspaceAfter.promotionRequests[0].status, "approved");

  } finally {
    child.kill("SIGTERM");
    await Promise.race([new Promise(resolve => child.once("exit", resolve)), delay(2_000)]);
    if (child.exitCode === null) child.kill("SIGKILL");
  }
});
