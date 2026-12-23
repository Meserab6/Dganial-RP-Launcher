import express from "express";
import { cloneStoreState, mergeStoreState } from "./store-merge.js";
import { randomBytes, scryptSync, timingSafeEqual, createCipheriv, createDecipheriv } from "node:crypto";
import { existsSync, mkdirSync, readFileSync, writeFileSync, renameSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const app = express();
const PORT = Number(process.env.PORT || 3000);
const USERNAME = process.env.ADMIN_USERNAME || "Meserab6";
const PASSWORD = process.env.ADMIN_PASSWORD || "";
if (PASSWORD.length < 14) throw new Error("Set ADMIN_PASSWORD in Layero environment variables (at least 14 characters).");

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const dataFile = process.env.STAFF_DATA_FILE || path.join(__dirname, "data", "staff.json");
const auditLogFile = path.join(path.dirname(dataFile), "audit-log.json");
const moderationFile = path.join(path.dirname(dataFile), "moderation-data.json");
const workspaceFile = path.join(path.dirname(dataFile), "workspace-data.json");
let localModeration = { complaints: [], punishments: [], appeals: [] };
let localWorkspace = { chatMessages: [], announcements: [], tasks: [], handovers: [], promotionRequests: [], personalNotes: [] };
const ownerPasswordFile = path.join(path.dirname(dataFile), "owner-password.json");
const githubToken = process.env.GITHUB_TOKEN || "";
const githubRepository = process.env.GITHUB_REPOSITORY || "Meserab6/Dganial-RP-Launcher";
const githubBranch = process.env.GITHUB_DATA_BRANCH || "staff-data";
const githubDataPath = "admin-portal/data/staff-store.enc.json";
const encryptionKeyText = process.env.STAFF_ENCRYPTION_KEY || "";
let encryptionKey = null;
if (encryptionKeyText) {
  if (!/^[a-f0-9]{64}$/i.test(encryptionKeyText)) throw new Error("STAFF_ENCRYPTION_KEY must be exactly 64 hexadecimal characters.");
  encryptionKey = Buffer.from(encryptionKeyText, "hex");
}
const useGitHubStore = Boolean(githubToken && encryptionKey);
let storeState = { staff: [], ownerPassword: null, auditLog: [], complaints: [], punishments: [], appeals: [], chatMessages: [], announcements: [], tasks: [], handovers: [], promotionRequests: [], personalNotes: [] };
let storeBaseline = { staff: [], ownerPassword: null, auditLog: [], complaints: [], punishments: [], appeals: [], chatMessages: [], announcements: [], tasks: [], handovers: [], promotionRequests: [], personalNotes: [] };
let localAuditLog = [];
let writeQueue = Promise.resolve();
const staffReadBaselines = new WeakMap();
let githubFileSha = null;
const passwordSalt = randomBytes(16);
const passwordHash = scryptSync(PASSWORD, passwordSalt, 64);
const sessions = new Map();
const attempts = new Map();
const SESSION_TTL = 12 * 60 * 60 * 1000;

const ROLES = {
  helper: "Хелпер", senior_helper: "Старший хелпер", junior_admin: "Младший администратор",
  admin_1: "Администратор 1 уровня", admin_2: "Администратор 2 уровня",
  admin_3: "Администратор 3 уровня", admin_4: "Администратор 4 уровня",
  deputy_head_admin: "Заместитель главного администратора", head_admin: "Главный администратор",
  curator: "Куратор", senior_curator: "Старший куратор",
  developer: "Разработчик", senior_developer: "Старший разработчик", tech_admin: "Техадмин",
  deputy_owner: "Заместитель владельца", owner: "Владелец"
};
const ADMIN_ROLES = ["helper","senior_helper","junior_admin","admin_1","admin_2","admin_3","admin_4"];
const ALL_STAFF_ROLES = Object.keys(ROLES).filter(role => role !== "owner");
const MANAGERS = new Set(["owner","deputy_owner","head_admin"]);
const ROLE_RANK = {
  helper:100, senior_helper:200, junior_admin:300, admin_1:350, admin_2:450,
  admin_3:500, admin_4:600, deputy_head_admin:700, head_admin:800,
  developer:400, senior_developer:480, tech_admin:650,
  curator:430, senior_curator:550, deputy_owner:900, owner:1000
};
function roleRank(role) { return ROLE_RANK[role] ?? -1; }
function canAssignRole(actor, role) {
  return MANAGERS.has(actor.role) && role !== "owner" && roleRank(role) >= 0 &&
    (actor.role === "owner" || roleRank(actor.role) > roleRank(role));
}
function canViewStaff(actor) { return actor.role === "owner" || roleRank(actor.role) >= 0; }
function canManageTarget(actor, target) {
  if (!canViewStaff(actor) || !target || target.role === "owner" || target.id === actor.id || roleRank(target.role) < 0) return false;
  return roleRank(actor.role) > roleRank(target.role);
}
function canChangeRole(actor, target) {
  return MANAGERS.has(actor.role) && canManageTarget(actor, target);
}

function readStaff() {
  if (useGitHubStore) {
    const snapshot = cloneStoreState(storeState.staff);
    staffReadBaselines.set(snapshot, cloneStoreState(storeBaseline));
    return snapshot;
  }
  try {
    if (!existsSync(dataFile)) return [];
    const value = JSON.parse(readFileSync(dataFile, "utf8"));
    return Array.isArray(value) ? value : [];
  } catch (error) {
    console.error("Could not read staff database:", error.message);
    throw new Error("База персонала недоступна. Обратитесь к владельцу проекта.");
  }
}
async function githubRequest(method, body) {
  const response = await fetch("https://api.github.com/repos/" + githubRepository + "/contents/" + githubDataPath, {
    method,
    headers: {
      "Accept": "application/vnd.github+json",
      "Authorization": "Bearer " + githubToken,
      "X-GitHub-Api-Version": "2022-11-28",
      "Content-Type": "application/json",
      "User-Agent": "Dganial-Administration"
    },
    ...(body ? { body: JSON.stringify(body) } : {})
  });
  if (!response.ok) {
    const detail = await response.text();
    const error = new Error("GitHub storage request failed (" + response.status + "): " + detail.slice(0, 300));
    error.status = response.status;
    throw error;
  }
  return response.status === 204 ? null : response.json();
}
function encryptStore(state) {
  const iv = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", encryptionKey, iv);
  const ciphertext = Buffer.concat([cipher.update(JSON.stringify(state), "utf8"), cipher.final()]);
  return JSON.stringify({ version: 1, algorithm: "aes-256-gcm", iv: iv.toString("hex"),
    tag: cipher.getAuthTag().toString("hex"), ciphertext: ciphertext.toString("base64") }, null, 2);
}
function decryptStore(envelopeText) {
  const envelope = JSON.parse(envelopeText);
  if (!envelope || envelope.version !== 1 || envelope.algorithm !== "aes-256-gcm" ||
      !/^[a-f0-9]{24}$/i.test(envelope.iv || "") || !/^[a-f0-9]{32}$/i.test(envelope.tag || "") ||
      typeof envelope.ciphertext !== "string") throw new Error("Encrypted staff store has an invalid format.");
  const decipher = createDecipheriv("aes-256-gcm", encryptionKey, Buffer.from(envelope.iv, "hex"));
  decipher.setAuthTag(Buffer.from(envelope.tag, "hex"));
  const plaintext = Buffer.concat([decipher.update(Buffer.from(envelope.ciphertext, "base64")), decipher.final()]).toString("utf8");
  const state = JSON.parse(plaintext);
  if (state && !Array.isArray(state.auditLog)) state.auditLog = [];
  if (state) for (const key of ["complaints", "punishments", "appeals", "chatMessages", "announcements", "tasks", "handovers", "promotionRequests", "personalNotes"]) if (!Array.isArray(state[key])) state[key] = [];
  if (!state || !Array.isArray(state.staff) || (state.ownerPassword !== null &&
      (!state.ownerPassword || !/^[a-f0-9]{32}$/.test(state.ownerPassword.salt || "") ||
       !/^[a-f0-9]{128}$/.test(state.ownerPassword.passwordHash || "")))) throw new Error("Decrypted staff store has an invalid format.");
  return state;
}
async function fetchGitHubFile() {
  const response = await fetch("https://api.github.com/repos/" + githubRepository + "/contents/" + githubDataPath + "?ref=" + encodeURIComponent(githubBranch), {
    headers: { "Accept": "application/vnd.github+json", "Authorization": "Bearer " + githubToken,
      "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "Dganial-Administration" }
  });
  if (response.status === 404) { githubFileSha = null; return null; }
  if (!response.ok) throw new Error("Could not read encrypted staff data from GitHub (" + response.status + ").");
  const file = await response.json();
  if (file.type !== "file" || typeof file.content !== "string") throw new Error("GitHub staff data path is not a file.");
  githubFileSha = file.sha;
  return Buffer.from(file.content.replace(/\s/g, ""), "base64").toString("utf8");
}
async function refreshGitHubState() {
  if (!useGitHubStore) return;
  const run = async () => {
    const currentText = await fetchGitHubFile();
    if (!currentText) throw new Error("Encrypted staff database disappeared from the configured GitHub branch.");
    const latest = decryptStore(currentText);
    storeState = cloneStoreState(latest);
    storeBaseline = cloneStoreState(latest);
  };
  writeQueue = writeQueue.then(run, run);
  return writeQueue;
}
async function persistGitHubState(desiredState = storeState, baseState = storeBaseline) {
  const desired = cloneStoreState(desiredState);
  const base = cloneStoreState(baseState);
  const run = async () => {
    for (let attempt = 0; attempt < 4; attempt++) {
      const currentText = await fetchGitHubFile();
      const remote = currentText ? decryptStore(currentText) : { staff: [], ownerPassword: null, auditLog: [], complaints: [], punishments: [], appeals: [], chatMessages: [], announcements: [], tasks: [], handovers: [], promotionRequests: [], personalNotes: [] };
      const merged = mergeStoreState(base, desired, remote);
      const encoded = Buffer.from(encryptStore(merged), "utf8").toString("base64");
      const body = { message: "Safely merge encrypted administration data", content: encoded, branch: githubBranch,
        ...(currentText && githubFileSha ? { sha: githubFileSha } : {}) };
      try {
        const saved = await githubRequest("PUT", body);
        githubFileSha = saved.content.sha;
        storeState = cloneStoreState(merged);
        storeBaseline = cloneStoreState(merged);
        return;
      } catch (error) {
        if (![409, 422].includes(error.status) || attempt === 3) throw error;
      }
    }
  };
  writeQueue = writeQueue.then(run, run);
  return writeQueue;
}
async function writeStaff(staff) {
  if (useGitHubStore) {
    const base = staffReadBaselines.get(staff) || storeBaseline;
    await persistGitHubState({ ...cloneStoreState(storeState), staff }, base);
    return;
  }
  mkdirSync(path.dirname(dataFile), { recursive: true });
  const temp = dataFile + ".tmp";
  writeFileSync(temp, JSON.stringify(staff, null, 2), { mode: 0o600 });
  renameSync(temp, dataFile);
}
function auditActor(user) {
  return { id: user?.id || null, username: String(user?.username || "unknown").slice(0, 24), role: user?.role || "unknown" };
}
async function recordAudit({ action, actor, target = null, summary }) {
  const event = { id: randomBytes(12).toString("hex"), at: new Date().toISOString(), action,
    actor: auditActor(actor), target: target ? { id: target.id || null, username: String(target.username || "").slice(0, 24) } : null,
    summary: String(summary || action).slice(0, 240) };
  try {
    if (useGitHubStore) {
      const desired = cloneStoreState(storeState);
      desired.auditLog = [...(desired.auditLog || []), event].slice(-500);
      await persistGitHubState(desired, storeBaseline);
    } else {
      localAuditLog = [...localAuditLog, event].slice(-500);
      mkdirSync(path.dirname(auditLogFile), { recursive: true });
      const temp = auditLogFile + ".tmp";
      writeFileSync(temp, JSON.stringify(localAuditLog, null, 2), { mode: 0o600 });
      renameSync(temp, auditLogFile);
    }
  } catch (error) {
    console.error("Could not persist security audit event:", error.message);
  }
}
function safeEqual(a, b) {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  return left.length === right.length && timingSafeEqual(left, right);
}
function readOwnerPassword() {
  if (useGitHubStore) return storeState.ownerPassword;
  try {
    if (!existsSync(ownerPasswordFile)) return null;
    const value = JSON.parse(readFileSync(ownerPasswordFile, "utf8"));
    if (!value || !/^[a-f0-9]{32}$/.test(value.salt) || !/^[a-f0-9]{128}$/.test(value.passwordHash)) throw new Error("Invalid owner password record");
    return value;
  } catch (error) {
    console.error("Could not read owner password:", error.message);
    throw new Error("Настройки пароля владельца недоступны. Обратитесь к администратору сервера.");
  }
}
async function writeOwnerPassword(record) {
  if (useGitHubStore) {
    await persistGitHubState({ staff: cloneStoreState(storeBaseline.staff), ownerPassword: record }, storeBaseline);
    return;
  }
  mkdirSync(path.dirname(ownerPasswordFile), { recursive: true });
  const temp = ownerPasswordFile + ".tmp";
  writeFileSync(temp, JSON.stringify(record), { mode: 0o600 });
  renameSync(temp, ownerPasswordFile);
}
function verifyPassword(password, record) {
  const supplied = scryptSync(password.slice(0, 200), Buffer.from(record.salt, "hex"), 64);
  return safeEqual(supplied, Buffer.from(record.passwordHash, "hex"));
}
function jsonError(res, status, error) { return res.status(status).json({ error }); }
function publicStaff(user) {
  return { id:user.id, username:user.username, role:user.role, roleName:ROLES[user.role], direction:user.direction || "",
    createdAt:user.createdAt, status:user.status === "suspended" ? "suspended" : "active",
    roleHistory:Array.isArray(user.roleHistory) ? user.roleHistory : [],
    statusReason:user.statusReason || "", updatedAt:user.updatedAt || user.createdAt };
}
function canCreateRole(actor, role) { return canAssignRole(actor, role); }
async function authenticated(req, res, next) {
  try {
    const token = (req.get("authorization") || "").replace(/^Bearer\s+/i, "");
    const session = sessions.get(token);
    if (!token || !session || session.expiresAt <= Date.now()) {
      if (token) sessions.delete(token);
      return jsonError(res, 401, "Сессия истекла. Войдите снова.");
    }
    req.token = token;
    req.session = session;
    if (session.recoveryMode) {
      if (req.path !== "/api/auth/me" || req.method !== "GET") {
        return jsonError(res, 503, "Включён безопасный режим восстановления. Изменения заблокированы до восстановления базы персонала.");
      }
      req.user = { id:"owner", username:USERNAME, role:"owner", roleName:ROLES.owner, direction:"" };
      return next();
    }
    if (useGitHubStore) await refreshGitHubState();
    if (session.owner) {
      req.user = { id:"owner", username:USERNAME, role:"owner", roleName:ROLES.owner, direction:"" };
    } else {
      const user = readStaff().find(item => item.id === session.userId);
      if (!user || user.status === "suspended") { sessions.delete(token); return jsonError(res, 401, user ? "Доступ сотрудника временно приостановлен." : "Учётная запись больше не активна."); }
      req.user = { id:user.id, username:user.username, role:user.role, roleName:ROLES[user.role], direction:user.direction || "" };
    }
    next();
  } catch (error) {
    console.error("Could not refresh staff database before authenticated request:", error);
    return jsonError(res, 503, "Не удалось обновить базу персонала. Повторите запрос позже.");
  }
}
function requireStaffViewer(req, res, next) {
  if (!canViewStaff(req.user)) return jsonError(res, 403, "У вашей должности нет доступа к списку персонала.");
  next();
}
function requireStaffManager(req, res, next) {
  if (!MANAGERS.has(req.user.role)) return jsonError(res, 403, "Недостаточно прав для создания сотрудников и изменения должностей.");
  next();
}

app.disable("x-powered-by");
app.use((req,res,next)=>{
  res.setHeader("Cache-Control","no-store");
  res.setHeader("X-Content-Type-Options","nosniff");
  res.setHeader("Referrer-Policy","same-origin");
  res.setHeader("X-Frame-Options","DENY");
  next();
});
app.use(express.json({limit:"10kb"}));

app.get("/api/health",(_req,res)=>res.json({ok:true,service:"dganial-administration"}));

app.post("/api/auth/login",async (req,res)=>{
  const username=String(req.body?.username||"").trim();
  const password=String(req.body?.password||"");
  const key=username.toLowerCase()||"unknown";
  const record=attempts.get(key)||{count:0,until:0};
  if(record.until>Date.now()) return jsonError(res,429,"Слишком много попыток. Попробуйте через 15 минут.");

  let databaseAvailable=true;
  if (useGitHubStore) {
    try { await refreshGitHubState(); }
    catch (error) {
      databaseAvailable=false;
      console.error("Staff database unavailable during login; recovery-only owner login may be used:", error);
    }
  }

  if(safeEqual(username,USERNAME)){
    let ownerValid=false;
    if(databaseAvailable){
      const ownerOverride=readOwnerPassword();
      ownerValid=ownerOverride ? verifyPassword(password,ownerOverride) : safeEqual(scryptSync(password.slice(0,200),passwordSalt,64),passwordHash);
    }else{
      ownerValid=safeEqual(scryptSync(password.slice(0,200),passwordSalt,64),passwordHash);
    }
    if(ownerValid){
      attempts.delete(key);
      const token=randomBytes(32).toString("base64url");
      sessions.set(token,{expiresAt:Date.now()+SESSION_TTL,owner:true,recoveryMode:!databaseAvailable,username:USERNAME,role:"owner"});
      if(databaseAvailable) await recordAudit({action:"login_success",actor:{id:"owner",username:USERNAME,role:"owner"},summary:"Успешный вход владельца"});
      return res.json({ok:true,token,user:{id:"owner",username:USERNAME,role:"owner",roleName:ROLES.owner},
        permissions:databaseAvailable?{manageStaff:true,viewAudit:true}:{manageStaff:false,viewStaff:false,viewAudit:false},
        recoveryMode:!databaseAvailable,
        message:databaseAvailable?"Вход выполнен.":"База персонала недоступна. Включён безопасный режим восстановления; изменения заблокированы."});
    }
  }

  if(!databaseAvailable) return jsonError(res,503,"База персонала недоступна. В аварийном режиме разрешён только вход владельца.");
  const staff=readStaff();
  const user=staff.find(item=>item.username.toLowerCase()===username.toLowerCase());
  if(user?.status==="suspended") return jsonError(res,403,"Доступ к панели временно приостановлен. Обратитесь к руководству.");
  let valid=false;
  if(user){
    const supplied=scryptSync(password.slice(0,200),Buffer.from(user.salt,"hex"),64);
    valid=timingSafeEqual(supplied,Buffer.from(user.passwordHash,"hex"));
  }
  if(!valid){
    record.count++;
    if(record.count>=5){record.count=0;record.until=Date.now()+15*60*1000;}
    attempts.set(key,record);
    await recordAudit({action:"login_failed",actor:{username:username||"unknown",role:"unknown"},summary:"Неудачная попытка входа"});
    return jsonError(res,401,"Неверный логин или пароль");
  }
  attempts.delete(key);
  const token=randomBytes(32).toString("base64url");
  sessions.set(token,{expiresAt:Date.now()+SESSION_TTL,userId:user.id,username:user.username,role:user.role});
  await recordAudit({action:"login_success",actor:{id:user.id,username:user.username,role:user.role},summary:"Успешный вход сотрудника"});
  res.json({ok:true,token,user:{id:user.id,username:user.username,role:user.role,roleName:ROLES[user.role],direction:user.direction||""},permissions:{viewStaff:canViewStaff({role:user.role}),manageStaff:MANAGERS.has(user.role),viewAudit:MANAGERS.has(user.role)}});
});
app.get("/api/auth/me",authenticated,(req,res)=>res.json({authenticated:true,user:req.user,
  permissions:req.session.recoveryMode?{viewStaff:false,manageStaff:false,viewAudit:false}:{viewStaff:canViewStaff(req.user),manageStaff:MANAGERS.has(req.user.role),viewAudit:MANAGERS.has(req.user.role)},
  recoveryMode:!!req.session.recoveryMode,
  message:req.session.recoveryMode?"База персонала недоступна. Безопасный режим: все изменения заблокированы.":undefined}));
app.post("/api/auth/logout",async (req,res)=>{
  const token=(req.get("authorization")||"").replace(/^Bearer\s+/i,"");
  const session=token?sessions.get(token):null;
  if(session&&!session.recoveryMode) await recordAudit({action:"logout",actor:{id:session.owner?"owner":session.userId,username:session.username,role:session.role},summary:"Выход из панели"});
  if(token)sessions.delete(token);
  res.json({ok:true});
});

app.post("/api/auth/change-password",authenticated,async (req,res)=>{
  const currentPassword=String(req.body?.currentPassword||"");
  const newPassword=String(req.body?.newPassword||"");
  if(!currentPassword||currentPassword.length>200) return jsonError(res,400,"Укажите текущий пароль.");
  if(newPassword.length<12||newPassword.length>200) return jsonError(res,400,"Новый пароль должен содержать от 12 до 200 символов.");
  if(currentPassword===newPassword) return jsonError(res,400,"Новый пароль должен отличаться от текущего.");

  if(req.user.role==="owner"){
    const override=readOwnerPassword();
    const valid=override ? verifyPassword(currentPassword,override) : safeEqual(scryptSync(currentPassword.slice(0,200),passwordSalt,64),passwordHash);
    if(!valid) return jsonError(res,401,"Текущий пароль указан неверно.");
    const salt=randomBytes(16);
    await writeOwnerPassword({salt:salt.toString("hex"),passwordHash:scryptSync(newPassword,salt,64).toString("hex")});
  }else{
    const staff=readStaff();
    const index=staff.findIndex(item=>item.id===req.user.id);
    if(index<0) return jsonError(res,401,"Учётная запись больше не активна.");
    const user=staff[index];
    if(!verifyPassword(currentPassword,user)) return jsonError(res,401,"Текущий пароль указан неверно.");
    const salt=randomBytes(16);
    user.salt=salt.toString("hex");
    user.passwordHash=scryptSync(newPassword,salt,64).toString("hex");
    await writeStaff(staff);
  }

  await recordAudit({action:"password_changed",actor:req.user,summary:"Изменён пароль учётной записи"});
  for(const [token,session] of sessions){
    const sameAccount=req.user.role==="owner" ? !!session.owner : session.userId===req.user.id;
    if(sameAccount&&token!==req.token) sessions.delete(token);
  }
  res.json({ok:true,message:"Пароль успешно изменён."});
});

app.get("/api/dashboard",authenticated,(req,res)=>{
  const now=Date.now();
  const activeSessions=[...sessions.values()].filter(session=>session.expiresAt>Date.now());
  const activeStaffIds=new Set(activeSessions.filter(session=>session.userId).map(session=>session.userId));
  const canView=canViewStaff(req.user);
  const staff=canView?readStaff().filter(user=>user.role!=="owner"):[];
  const byRole={};
  for(const person of staff) byRole[person.role]=(byRole[person.role]||0)+1;
  const recentStaff=staff.slice().sort((a,b)=>Date.parse(b.createdAt||0)-Date.parse(a.createdAt||0)).slice(0,5).map(publicStaff);
  res.json({
    generatedAt:new Date(now).toISOString(),
    canViewStaff:canView,
    stats:{
      totalStaff:canView?staff.length:null,
      activeStaffSessions:canView?activeStaffIds.size:null,
      roleCount:canView?Object.keys(byRole).length:null
    },
    recentStaff
  });
});

app.get("/api/audit-log",authenticated,(req,res)=>{
  if(!MANAGERS.has(req.user.role)) return jsonError(res,403,"Журнал безопасности доступен только руководству.");
  const limit=Math.min(100,Math.max(1,Number.parseInt(req.query.limit,10)||50));
  const entries=(useGitHubStore?storeState.auditLog:localAuditLog)||[];
  res.json({events:entries.slice().reverse().slice(0,limit),total:entries.length});
});


function readModeration() {
  if (useGitHubStore) return { complaints: storeState.complaints || [], punishments: storeState.punishments || [], appeals: storeState.appeals || [] };
  try { if (existsSync(moderationFile)) localModeration = JSON.parse(readFileSync(moderationFile, "utf8")); }
  catch (error) { console.error("Could not read moderation data:", error.message); throw new Error("Данные модерации недоступны."); }
  for (const key of ["complaints", "punishments", "appeals"]) if (!Array.isArray(localModeration[key])) localModeration[key] = [];
  return localModeration;
}
async function writeModeration(next) {
  const safe = { complaints: next.complaints || [], punishments: next.punishments || [], appeals: next.appeals || [] };
  if (useGitHubStore) {
    const desired = cloneStoreState(storeState); Object.assign(desired, safe);
    await persistGitHubState(desired, storeBaseline);
  } else {
    mkdirSync(path.dirname(moderationFile), { recursive: true });
    const temp = moderationFile + ".tmp"; writeFileSync(temp, JSON.stringify(safe, null, 2), { mode: 0o600 });
    renameSync(temp, moderationFile); localModeration = safe;
  }
}

// Stage 5 internal workspace: persisted alongside the existing encrypted administration state.
function readWorkspace() {
  if (useGitHubStore) {
    for (const key of ["chatMessages", "announcements", "tasks", "handovers", "promotionRequests", "personalNotes"]) {
      if (!Array.isArray(storeState[key])) storeState[key] = [];
    }
    return Object.fromEntries(["chatMessages", "announcements", "tasks", "handovers", "promotionRequests", "personalNotes"].map(key => [key, storeState[key]]));
  }
  try {
    if (existsSync(workspaceFile)) localWorkspace = { ...localWorkspace, ...JSON.parse(readFileSync(workspaceFile, "utf8")) };
  } catch (error) {
    console.error("Could not read internal workspace:", error.message);
    throw new Error("Внутренние инструменты временно недоступны.");
  }
  for (const key of ["chatMessages", "announcements", "tasks", "handovers", "promotionRequests", "personalNotes"]) {
    if (!Array.isArray(localWorkspace[key])) localWorkspace[key] = [];
  }
  return localWorkspace;
}
async function writeWorkspace(next) {
  const keys = ["chatMessages", "announcements", "tasks", "handovers", "promotionRequests", "personalNotes"];
  const safe = Object.fromEntries(keys.map(key => [key, Array.isArray(next[key]) ? next[key] : []]));
  if (useGitHubStore) {
    const desired = cloneStoreState(storeState);
    Object.assign(desired, safe);
    await persistGitHubState(desired, storeBaseline);
  } else {
    mkdirSync(path.dirname(workspaceFile), { recursive: true });
    const temp = workspaceFile + ".tmp";
    writeFileSync(temp, JSON.stringify(safe, null, 2), { mode: 0o600 });
    renameSync(temp, workspaceFile);
    localWorkspace = safe;
  }
}
function canUseWorkspaceManagement(user) { return MANAGERS.has(user.role); }
function canDeleteWorkspaceItems(user) { return roleRank(user.role) >= roleRank("deputy_head_admin"); }
app.get("/api/workspace", authenticated, (req, res) => {
  const data = readWorkspace();
  const isManager = canUseWorkspaceManagement(req.user);
  const staff = isManager ? readStaff().filter(person => person.status !== "suspended").map(person => ({ id: person.id, username: person.username, role: ROLES[person.role] || person.role })) : [];
  res.json({
    chatMessages: data.chatMessages.slice(-100),
    announcements: data.announcements.slice().reverse().slice(0, 50),
    tasks: data.tasks.filter(item => isManager || item.assignedTo === "all" || item.assignedTo === req.user.id || item.createdById === req.user.id).slice().reverse(),
    handovers: data.handovers.slice().reverse().slice(0, 40),
    promotionRequests: data.promotionRequests.filter(item => isManager || item.authorId === req.user.id).slice().reverse(),
    personalNotes: data.personalNotes.filter(item => item.authorId === req.user.id).slice().reverse(),
    staff,
    promotionRoles: req.user.role === "owner" ? [] : Object.entries(ROLES).filter(([key]) => key !== "owner" && roleRank(key) > roleRank(req.user.role)).map(([key, name]) => ({ key, name })),
    isManager,
    canDeleteAnyChatMessage: roleRank(req.user.role) >= roleRank("deputy_head_admin"),
    canDeleteWorkspaceItems: canDeleteWorkspaceItems(req.user),
    hasPendingPromotionRequest: data.promotionRequests.some(item => item.authorId === req.user.id && item.status === "new")
  });
});
app.post("/api/workspace/chat", authenticated, async (req, res) => {
  const message = String(req.body?.message || "").trim();
  if (!message || message.length > 1000) return jsonError(res, 400, "Сообщение должно содержать от 1 до 1000 символов.");
  const data = readWorkspace();
  const item = { id: randomBytes(12).toString("hex"), authorId: req.user.id, author: req.user.username, role: req.user.roleName, message, createdAt: new Date().toISOString() };
  data.chatMessages.push(item);
  data.chatMessages = data.chatMessages.slice(-500);
  await writeWorkspace(data);
  res.status(201).json({ ok: true, message: item });
});
app.delete("/api/workspace/chat/:id", authenticated, async (req, res) => {
  const data = readWorkspace();
  const index = data.chatMessages.findIndex(message => message.id === req.params.id);
  if (index < 0) return jsonError(res, 404, "Сообщение не найдено.");
  const item = data.chatMessages[index];
  const isAuthor = item.authorId === req.user.id;
  const canDeleteOthers = roleRank(req.user.role) >= roleRank("deputy_head_admin");
  if (!isAuthor && !canDeleteOthers) return jsonError(res, 403, "Удалять чужие сообщения может только заместитель главного администратора и выше.");
  data.chatMessages.splice(index, 1);
  await writeWorkspace(data);
  await recordAudit({ action: "chat_message_deleted", actor: req.user, summary: (isAuthor ? "Удалено своё сообщение" : "Удалено чужое сообщение") + " в командном чате" });
  res.json({ ok: true });
});
app.post("/api/workspace/chat/:id/reactions", authenticated, async (req, res) => {
  const emoji = String(req.body?.emoji || "");
  const allowed = ["👍", "❤️", "😂", "😮", "😢", "🔥"];
  if (!allowed.includes(emoji)) return jsonError(res, 400, "Недопустимая реакция.");
  const data = readWorkspace();
  const item = data.chatMessages.find(message => message.id === req.params.id);
  if (!item) return jsonError(res, 404, "Сообщение не найдено.");
  if (!item.reactions || typeof item.reactions !== "object" || Array.isArray(item.reactions)) item.reactions = {};
  if (!Array.isArray(item.reactions[emoji])) item.reactions[emoji] = [];
  const users = item.reactions[emoji], index = users.indexOf(req.user.id);
  if (index >= 0) users.splice(index, 1); else users.push(req.user.id);
  if (!users.length) delete item.reactions[emoji];
  await writeWorkspace(data);
  res.json({ ok: true, reactions: item.reactions });
});
app.post("/api/workspace/announcements", authenticated, async (req, res) => {
  if (!canUseWorkspaceManagement(req.user)) return jsonError(res, 403, "Объявления может публиковать только руководство.");
  const title = String(req.body?.title || "").trim().slice(0, 120);
  const body = String(req.body?.body || "").trim().slice(0, 3000);
  if (!title || !body) return jsonError(res, 400, "Укажите заголовок и текст объявления.");
  const data = readWorkspace();
  const item = { id: randomBytes(12).toString("hex"), title, body, authorId: req.user.id, author: req.user.username, createdAt: new Date().toISOString() };
  data.announcements.push(item);
  data.announcements = data.announcements.slice(-200);
  await writeWorkspace(data);
  await recordAudit({ action: "announcement_created", actor: req.user, summary: "Опубликовано объявление: " + title });
  res.status(201).json({ ok: true, announcement: item });
});
app.post("/api/workspace/tasks", authenticated, async (req, res) => {
  if (!canUseWorkspaceManagement(req.user)) return jsonError(res, 403, "Создавать задачи может только руководство.");
  const title = String(req.body?.title || "").trim().slice(0, 120);
  const description = String(req.body?.description || "").trim().slice(0, 2000);
  const assignedTo = String(req.body?.assignedTo || "all").trim().slice(0, 64);
  if (!title || !description) return jsonError(res, 400, "Укажите название и описание задачи.");
  if (assignedTo !== "all" && !readStaff().some(person => person.id === assignedTo && person.status !== "suspended")) return jsonError(res, 400, "Выбранный сотрудник не найден или отстранён.");
  const data = readWorkspace();
  const item = { id: randomBytes(12).toString("hex"), title, description, assignedTo, assignedToName: assignedTo === "all" ? "Вся команда" : (readStaff().find(person => person.id === assignedTo)?.username || ""), createdById: req.user.id, createdBy: req.user.username, status: "open", createdAt: new Date().toISOString(), updatedAt: new Date().toISOString() };
  data.tasks.push(item);
  await writeWorkspace(data);
  await recordAudit({ action: "task_created", actor: req.user, summary: "Создана задача: " + title });
  res.status(201).json({ ok: true, task: item });
});
app.patch("/api/workspace/tasks/:id", authenticated, async (req, res) => {
  const status = String(req.body?.status || "");
  if (!["open", "in_progress", "done"].includes(status)) return jsonError(res, 400, "Недопустимый статус задачи.");
  const data = readWorkspace(), item = data.tasks.find(task => task.id === req.params.id);
  if (!item) return jsonError(res, 404, "Задача не найдена.");
  if (!canUseWorkspaceManagement(req.user) && item.assignedTo !== "all" && item.assignedTo !== req.user.id) return jsonError(res, 403, "Эта задача назначена другому сотруднику.");
  item.status = status;
  item.updatedAt = new Date().toISOString();
  item.updatedBy = req.user.username;
  await writeWorkspace(data);
  await recordAudit({ action: "task_updated", actor: req.user, summary: "Изменён статус задачи: " + item.title });
  res.json({ ok: true, task: item });
});
app.post("/api/workspace/handovers", authenticated, async (req, res) => {
  const summary = String(req.body?.summary || "").trim().slice(0, 3000);
  const title = String(req.body?.title || "Передача смены").trim().slice(0, 120);
  if (!summary) return jsonError(res, 400, "Опишите, что нужно передать следующей смене.");
  const data = readWorkspace();
  const item = { id: randomBytes(12).toString("hex"), title, summary, authorId: req.user.id, author: req.user.username, role: req.user.roleName, createdAt: new Date().toISOString() };
  data.handovers.push(item);
  data.handovers = data.handovers.slice(-200);
  await writeWorkspace(data);
  res.status(201).json({ ok: true, handover: item });
});
app.post("/api/workspace/promotions", authenticated, async (req, res) => {
  if (req.user.role === "owner") return jsonError(res, 403, "Владелец не подаёт заявки на повышение.");
  const requestedRole = String(req.body?.requestedRole || "").trim();
  const reason = String(req.body?.reason || "").trim().slice(0, 2000);
  if (!Object.hasOwn(ROLES, requestedRole) || requestedRole === "owner" || roleRank(requestedRole) <= roleRank(req.user.role)) return jsonError(res, 400, "Выберите должность выше текущей.");
  if (!reason) return jsonError(res, 400, "Укажите причину заявки.");
  const data = readWorkspace();
  if (data.promotionRequests.some(item => item.authorId === req.user.id && item.status === "new")) return jsonError(res, 409, "У вас уже есть заявка на рассмотрении.");
  const item = { id: randomBytes(12).toString("hex"), authorId: req.user.id, author: req.user.username, currentRole: req.user.roleName, requestedRole, requestedRoleName: ROLES[requestedRole], reason, status: "new", response: "", createdAt: new Date().toISOString() };
  data.promotionRequests.push(item);
  await writeWorkspace(data);
  await recordAudit({ action: "promotion_requested", actor: req.user, summary: "Заявка на повышение до " + ROLES[requestedRole] });
  res.status(201).json({ ok: true, request: item });
});
app.patch("/api/workspace/promotions/:id", authenticated, async (req, res) => {
  if (!canUseWorkspaceManagement(req.user)) return jsonError(res, 403, "Рассматривать заявки может только руководство.");
  const status = String(req.body?.status || "");
  const response = String(req.body?.response || "").trim().slice(0, 1000);
  if (!["approved", "rejected"].includes(status)) return jsonError(res, 400, "Недопустимое решение.");
  const data = readWorkspace(), item = data.promotionRequests.find(entry => entry.id === req.params.id);
  if (!item) return jsonError(res, 404, "Заявка не найдена.");
  if (item.authorId === req.user.id) return jsonError(res, 403, "Нельзя самостоятельно рассматривать собственную заявку.");
  if (item.status !== "new") return jsonError(res, 409, "Заявка уже рассмотрена.");
  item.status = status; item.response = response; item.handledBy = req.user.username; item.updatedAt = new Date().toISOString();
  await writeWorkspace(data);
  await recordAudit({ action: "promotion_reviewed", actor: req.user, summary: "Рассмотрена заявка на повышение сотрудника " + item.author });
  res.json({ ok: true, request: item, roleChanged: false });
});

async function deleteWorkspaceEntry(req, res, collection, label, auditAction) {
  if (!canDeleteWorkspaceItems(req.user)) return jsonError(res, 403, "Удалять записи внутренней системы может только заместитель главного администратора и выше.");
  const data = readWorkspace();
  const index = data[collection].findIndex(item => item.id === req.params.id);
  if (index < 0) return jsonError(res, 404, "Запись не найдена или уже удалена.");
  const [item] = data[collection].splice(index, 1);
  await writeWorkspace(data);
  await recordAudit({ action: auditAction, actor: req.user, summary: "Удалена запись («" + String(item.title || item.requestedRoleName || label).slice(0, 100) + "») из раздела " + label });
  res.json({ ok: true });
}
app.delete("/api/workspace/announcements/:id", authenticated, (req, res) => deleteWorkspaceEntry(req, res, "announcements", "объявления руководства", "announcement_deleted"));
app.delete("/api/workspace/tasks/:id", authenticated, (req, res) => deleteWorkspaceEntry(req, res, "tasks", "задач", "task_deleted"));
app.delete("/api/workspace/handovers/:id", authenticated, (req, res) => deleteWorkspaceEntry(req, res, "handovers", "передачи смены", "handover_deleted"));
app.delete("/api/workspace/promotions/:id", authenticated, (req, res) => deleteWorkspaceEntry(req, res, "promotionRequests", "заявок на повышение", "promotion_request_deleted"));
app.post("/api/workspace/notes", authenticated, async (req, res) => {
  const title = String(req.body?.title || "").trim().slice(0, 120);
  const body = String(req.body?.body || "").trim().slice(0, 2000);
  if (!title || !body) return jsonError(res, 400, "Заполните заголовок и текст заметки.");
  const data = readWorkspace();
  const item = { id: randomBytes(12).toString("hex"), authorId: req.user.id, title, body, createdAt: new Date().toISOString() };
  data.personalNotes.push(item);
  data.personalNotes = data.personalNotes.filter(note => note.authorId === req.user.id).slice(-100).concat(data.personalNotes.filter(note => note.authorId !== req.user.id));
  await writeWorkspace(data);
  res.status(201).json({ ok: true, note: item });
});
app.post("/api/complaints", authenticated, (_req, res) => {
  return jsonError(res, 403, "Жалобы подают обычные игроки через публичную форму. Сотрудники не могут создавать жалобы из панели.");
});
app.get("/api/my-punishments", authenticated, (req, res) => {
  const data = readModeration();
  res.json({ punishments: data.punishments.filter(item => item.targetId === req.user.id || item.target.toLowerCase() === req.user.username.toLowerCase()).slice().reverse() });
});
app.post("/api/appeals", authenticated, async (req, res) => {
  const punishmentId = String(req.body?.punishmentId || "").trim().slice(0, 64);
  const reason = String(req.body?.reason || "").trim().slice(0, 2000);
  if (!punishmentId || !reason) return jsonError(res, 400, "Укажите наказание и причину апелляции.");
  const data = readModeration(), punishment = data.punishments.find(item => item.id === punishmentId);
  if (!punishment) return jsonError(res, 404, "Наказание не найдено.");
  if (punishment.targetId !== req.user.id && punishment.target.toLowerCase() !== req.user.username.toLowerCase()) return jsonError(res, 403, "Можно обжаловать только собственное наказание.");
  if (data.appeals.some(item => item.punishmentId === punishmentId && item.status === "new")) return jsonError(res, 409, "По этому наказанию уже есть открытая апелляция.");
  const appeal = { id: randomBytes(12).toString("hex"), punishmentId, createdAt: new Date().toISOString(), author: req.user.username, authorId: req.user.id, reason, status: "new", response: "", handledBy: "" };
  data.appeals.push(appeal); await writeModeration(data);
  await recordAudit({ action: "appeal_created", actor: req.user, summary: "Подана апелляция на наказание" });
  res.status(201).json({ ok: true, appeal });
});
app.get("/api/moderation", authenticated, (req, res) => {
  if (!MANAGERS.has(req.user.role)) return jsonError(res, 403, "Раздел модерации доступен только руководству.");
  const data = readModeration();
  res.json({ complaints: data.complaints.slice().reverse(), punishments: data.punishments.slice().reverse(), appeals: data.appeals.slice().reverse() });
});
app.patch("/api/moderation/complaints/:id", authenticated, async (req, res) => {
  if (!MANAGERS.has(req.user.role)) return jsonError(res, 403, "Недостаточно прав для обработки жалоб.");
  const status = String(req.body?.status || ""), response = String(req.body?.response || "").trim().slice(0, 1000);
  if (!["in_review", "resolved", "rejected"].includes(status)) return jsonError(res, 400, "Недопустимый статус жалобы.");
  const data = readModeration(), item = data.complaints.find(entry => entry.id === req.params.id);
  if (!item) return jsonError(res, 404, "Жалоба не найдена.");
  item.status = status; item.response = response; item.handledBy = req.user.username; item.updatedAt = new Date().toISOString();
  await writeModeration(data); await recordAudit({ action: "complaint_updated", actor: req.user, summary: "Обработана жалоба " + item.id });
  res.json({ ok: true, complaint: item });
});
app.post("/api/moderation/punishments", authenticated, async (req, res) => {
  if (!MANAGERS.has(req.user.role)) return jsonError(res, 403, "Недостаточно прав для выдачи наказаний.");
  const target = String(req.body?.target || "").trim().slice(0, 40), reason = String(req.body?.reason || "").trim().slice(0, 1000);
  const type = String(req.body?.type || ""), duration = String(req.body?.duration || "").trim().slice(0, 40);
  if (!target || !reason || !["warning", "ban"].includes(type)) return jsonError(res, 400, "Укажите игрока, тип наказания и причину.");
  const staff = readStaff(), matched = staff.find(user => user.username.toLowerCase() === target.toLowerCase());
  const data = readModeration();
  const punishment = { id: randomBytes(12).toString("hex"), target, targetId: matched?.id || null, type, reason, duration: type === "ban" ? (duration || "Не указано") : "", createdAt: new Date().toISOString(), author: req.user.username, status: "active" };
  data.punishments.push(punishment); await writeModeration(data);
  await recordAudit({ action: "punishment_created", actor: req.user, summary: (type === "ban" ? "Запись о бане: " : "Выдано предупреждение: ") + target });
  res.status(201).json({ ok: true, punishment, enforcement: "record_only" });
});
app.patch("/api/moderation/appeals/:id", authenticated, async (req, res) => {
  if (!MANAGERS.has(req.user.role)) return jsonError(res, 403, "Недостаточно прав для рассмотрения апелляций.");
  const status = String(req.body?.status || ""), response = String(req.body?.response || "").trim().slice(0, 1000);
  if (!["approved", "rejected"].includes(status)) return jsonError(res, 400, "Недопустимый статус апелляции.");
  const data = readModeration(), item = data.appeals.find(entry => entry.id === req.params.id);
  if (!item) return jsonError(res, 404, "Апелляция не найдена.");
  item.status = status; item.response = response; item.handledBy = req.user.username; item.updatedAt = new Date().toISOString();
  await writeModeration(data); await recordAudit({ action: "appeal_updated", actor: req.user, summary: "Рассмотрена апелляция " + item.id });
  res.json({ ok: true, appeal: item });
});
app.get("/api/staff",authenticated,requireStaffViewer,(req,res)=>{
  const staff=readStaff();
  const visible=staff.filter(user=>user.role!=="owner");
  res.json({
    staff:visible.map(user=>({...publicStaff(user),canDelete:canManageTarget(req.user,user),
      canChangeRole:canChangeRole(req.user,user),
      assignableRoles:canChangeRole(req.user,user)?Object.entries(ROLES)
        .filter(([role])=>canAssignRole(req.user,role)).map(([id,name])=>({id,name})):[]})),
    assignableRoles:Object.entries(ROLES).filter(([role])=>canAssignRole(req.user,role)).map(([id,name])=>({id,name}))
  });
});

app.post("/api/staff",authenticated,requireStaffManager,async (req,res)=>{
  const username=String(req.body?.username||"").trim();
  const password=String(req.body?.password||"");
  const role=String(req.body?.role||"");
  let direction=String(req.body?.direction||"").trim().slice(0,100);
  if(!/^[a-zA-Z0-9_]{3,24}$/.test(username)) return jsonError(res,400,"Ник должен содержать 3–24 символа: латинские буквы, цифры или _.");
  if(password.length<12||password.length>200) return jsonError(res,400,"Пароль должен содержать от 12 до 200 символов.");
  if(!canCreateRole(req.user,role)) return jsonError(res,403,"Вы не можете назначить эту должность.");
  if((role==="curator")&&!direction) return jsonError(res,400,"Для куратора укажите фракцию или подразделение.");
  if((req.user.role==="curator"||req.user.role==="senior_curator")&&direction!==req.user.direction) return jsonError(res,403,"Куратор может создавать доступ только в своём направлении.");
  const staff=readStaff();
  if(username.toLowerCase()===USERNAME.toLowerCase()||staff.some(item=>item.username.toLowerCase()===username.toLowerCase())) return jsonError(res,409,"Такой логин уже существует.");
  const salt=randomBytes(16);
  const createdAt=new Date().toISOString();
  const user={id:randomBytes(16).toString("hex"),username,role,direction:role==="curator"?direction:"",salt:salt.toString("hex"),passwordHash:scryptSync(password,salt,64).toString("hex"),createdAt,status:"active",roleHistory:[{role,roleName:ROLES[role],direction:role==="curator"?direction:"",changedAt:createdAt,changedBy:req.user.username,reason:"Принят в команду"}]};
  staff.push(user);await writeStaff(staff);
  await recordAudit({action:"staff_created",actor:req.user,target:user,summary:"Создан аккаунт сотрудника с должностью "+ROLES[role]});
  res.status(201).json({ok:true,staff:publicStaff(user)});
});

app.patch("/api/staff/:id/role",authenticated,requireStaffManager,async (req,res)=>{
  const role=String(req.body?.role||"");
  let direction=String(req.body?.direction||"").trim().slice(0,100);
  if(!canCreateRole(req.user,role)) return jsonError(res,403,"Вы не можете назначить эту должность.");
  const staff=readStaff();
  const index=staff.findIndex(item=>item.id===req.params.id);
  if(index<0) return jsonError(res,404,"Сотрудник не найден.");
  const target=staff[index];
  if(!canManageTarget(req.user,target)) return jsonError(res,403,"Вы можете изменять только сотрудников с должностью ниже вашей.");
  if(!canAssignRole(req.user,role)) return jsonError(res,403,"Нельзя назначить равную или более высокую должность.");
  if(role==="curator"&&!direction) direction=target.direction||req.user.direction||"";
  if(role==="curator"&&!direction) return jsonError(res,400,"Для куратора укажите направление.");
  const changedAt=new Date().toISOString();
  target.roleHistory=Array.isArray(target.roleHistory)?target.roleHistory:[{role:target.role,roleName:ROLES[target.role],direction:target.direction||"",changedAt:target.createdAt||changedAt,changedBy:"Система",reason:"Начальная должность"}];
  target.roleHistory.push({role,roleName:ROLES[role],direction:role==="curator"?direction:"",changedAt,changedBy:req.user.username,reason:"Изменение должности"});
  const previousRole=target.role;
  target.role=role;target.direction=role==="curator"?direction:"";target.updatedAt=changedAt;
  await writeStaff(staff);
  await recordAudit({action:"staff_role_changed",actor:req.user,target,summary:"Должность изменена: "+ROLES[previousRole]+" → "+ROLES[role]});
  res.json({ok:true,staff:publicStaff(target)});
});

app.patch("/api/staff/:id/status",authenticated,requireStaffViewer,async (req,res)=>{
  const status=String(req.body?.status||"");
  const reason=String(req.body?.reason||"").trim().slice(0,300);
  if(!["active","suspended"].includes(status)) return jsonError(res,400,"Недопустимый статус сотрудника.");
  const staff=readStaff();
  const target=staff.find(item=>item.id===req.params.id);
  if(!target) return jsonError(res,404,"Сотрудник не найден.");
  if(!canManageTarget(req.user,target)) return jsonError(res,403,"Вы можете менять статус только сотрудников с должностью ниже вашей.");
  if(status==="suspended"&&!reason) return jsonError(res,400,"Укажите причину отстранения.");
  if((target.status||"active")===status && (status!=="suspended" || target.statusReason===reason)) return res.json({ok:true,staff:publicStaff(target)});
  const changedAt=new Date().toISOString();
  target.status=status;target.statusReason=status==="suspended"?reason:"";target.updatedAt=changedAt;
  target.statusHistory=Array.isArray(target.statusHistory)?target.statusHistory:[];
  target.statusHistory.push({status,reason:target.statusReason,changedAt,changedBy:req.user.username});
  await writeStaff(staff);
  await recordAudit({action:status==="suspended"?"staff_suspended":"staff_restored",actor:req.user,target,summary:(status==="suspended"?"Сотрудник отстранён: ":"Доступ сотрудника восстановлен")+(reason||"")});
  if(status==="suspended") for(const [token,session] of sessions) if(session.userId===target.id) sessions.delete(token);
  res.json({ok:true,staff:publicStaff(target)});
});

app.delete("/api/staff/:id",authenticated,requireStaffViewer,async (req,res)=>{
  const staff=readStaff();
  const index=staff.findIndex(item=>item.id===req.params.id);
  if(index<0) return jsonError(res,404,"Сотрудник не найден.");
  const target=staff[index];
  if(!canManageTarget(req.user,target)) return jsonError(res,403,"Вы можете удалять только сотрудников с должностью ниже вашей.");
  staff.splice(index,1);
  await writeStaff(staff);
  await recordAudit({action:"staff_deleted",actor:req.user,target,summary:"Аккаунт сотрудника удалён"});
  for(const [token,session] of sessions) if(session.userId===target.id) sessions.delete(token);
  res.json({ok:true,message:"Сотрудник удалён."});
});

app.get("/",(_req,res)=>res.sendFile(path.join(__dirname,"index.html")));
app.get("/index.html",(_req,res)=>res.sendFile(path.join(__dirname,"index.html")));
async function initializeStore() {
  if (useGitHubStore) {
    const encrypted = await fetchGitHubFile();
    if (encrypted) storeState = decryptStore(encrypted);
    else {
      let legacyStaff = [];
      let legacyOwnerPassword = null;
      if (existsSync(dataFile)) {
        const parsed = JSON.parse(readFileSync(dataFile, "utf8"));
        if (!Array.isArray(parsed)) throw new Error("Legacy staff file has an invalid format.");
        legacyStaff = parsed;
      }
      if (existsSync(ownerPasswordFile)) legacyOwnerPassword = JSON.parse(readFileSync(ownerPasswordFile, "utf8"));
      storeState = { staff: legacyStaff, ownerPassword: legacyOwnerPassword, auditLog: [], complaints: [], punishments: [], appeals: [], chatMessages: [], announcements: [], tasks: [], handovers: [], promotionRequests: [], personalNotes: [] };
      // Initialize a fresh encrypted store when no GitHub file or legacy data exists.
      // Keep the configured encryption key and owner password unchanged.
      await persistGitHubState(storeState, storeBaseline);
    }
    storeBaseline = cloneStoreState(storeState);
    console.log("Encrypted GitHub staff storage is ready.");
    return;
  }
  if (!process.env.STAFF_DATA_FILE) throw new Error("Persistent storage is not configured. Set GITHUB_TOKEN and STAFF_ENCRYPTION_KEY in hosting secrets.");
  if (existsSync(dataFile)) {
    const parsed = JSON.parse(readFileSync(dataFile, "utf8"));
    if (!Array.isArray(parsed)) throw new Error("Legacy staff file has an invalid format.");
    storeState.staff = parsed;
  }
  if (existsSync(ownerPasswordFile)) storeState.ownerPassword = JSON.parse(readFileSync(ownerPasswordFile, "utf8"));
  if (existsSync(auditLogFile)) {
    const parsedAudit = JSON.parse(readFileSync(auditLogFile, "utf8"));
    if (!Array.isArray(parsedAudit)) throw new Error("Local audit log has an invalid format.");
    localAuditLog = parsedAudit.slice(-500);
  }
}
initializeStore()
  .then(() => app.listen(PORT,"0.0.0.0",()=>console.log("Dganial Administration listening on port "+PORT)))
  .catch(error => {
    console.error("Could not initialize persistent storage:", error);
    process.exitCode = 1;
  });
