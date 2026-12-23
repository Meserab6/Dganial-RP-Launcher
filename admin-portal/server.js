import express from "express";
import pg from "pg";
const { Pool } = pg;
import { randomBytes, scryptSync, timingSafeEqual } from "node:crypto";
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
const ownerPasswordFile = path.join(path.dirname(dataFile), "owner-password.json");
const persistentDatabaseUrl = process.env.LAYERO_DATABASE_URL || "";
const pool = persistentDatabaseUrl ? new Pool({ connectionString: persistentDatabaseUrl, max: 5 }) : null;
let staffCache = null;
let ownerPasswordCache = null;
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
const MANAGERS = new Set(["owner","deputy_owner","deputy_head_admin","head_admin","curator","senior_curator"]);

function readStaff() {
  if (pool) return staffCache || [];
  try {
    if (!existsSync(dataFile)) return [];
    const value = JSON.parse(readFileSync(dataFile, "utf8"));
    return Array.isArray(value) ? value : [];
  } catch (error) {
    console.error("Could not read staff database:", error.message);
    throw new Error("База персонала недоступна. Обратитесь к владельцу проекта.");
  }
}
async function writeStaff(staff) {
  if (pool) {
    await pool.query("INSERT INTO dganial_admin_state (state_key, state_value, updated_at) VALUES ('staff', $1::jsonb, now()) ON CONFLICT (state_key) DO UPDATE SET state_value = EXCLUDED.state_value, updated_at = now()", [JSON.stringify(staff)]);
    staffCache = staff;
    return;
  }
  mkdirSync(path.dirname(dataFile), { recursive: true });
  const temp = dataFile + ".tmp";
  writeFileSync(temp, JSON.stringify(staff, null, 2), { mode: 0o600 });
  renameSync(temp, dataFile);
}
function safeEqual(a, b) {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  return left.length === right.length && timingSafeEqual(left, right);
}
function readOwnerPassword() {
  if (pool) return ownerPasswordCache;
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
  if (pool) {
    await pool.query("INSERT INTO dganial_admin_state (state_key, state_value, updated_at) VALUES ('owner_password', $1::jsonb, now()) ON CONFLICT (state_key) DO UPDATE SET state_value = EXCLUDED.state_value, updated_at = now()", [JSON.stringify(record)]);
    ownerPasswordCache = record;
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
  return { id:user.id, username:user.username, role:user.role, roleName:ROLES[user.role], direction:user.direction || "", createdAt:user.createdAt };
}
function canCreateRole(actor, role) {
  if (!MANAGERS.has(actor.role) || role === "owner") return false;
  if (actor.role === "owner") return ALL_STAFF_ROLES.includes(role);
  if (actor.role === "deputy_owner") return role !== "deputy_owner" && ALL_STAFF_ROLES.includes(role);
  if (actor.role === "deputy_head_admin") return ADMIN_ROLES.includes(role);
  if (actor.role === "head_admin") return ADMIN_ROLES.includes(role) || role === "deputy_head_admin";
  if (actor.role === "curator" || actor.role === "senior_curator") return role === "curator";
  return false;
}
function authenticated(req, res, next) {
  const token = (req.get("authorization") || "").replace(/^Bearer\s+/i, "");
  const session = sessions.get(token);
  if (!token || !session || session.expiresAt <= Date.now()) {
    if (token) sessions.delete(token);
    return jsonError(res, 401, "Сессия истекла. Войдите снова.");
  }
  req.token = token;
  req.session = session;
  if (session.owner) {
    req.user = { id:"owner", username:USERNAME, role:"owner", roleName:ROLES.owner, direction:"" };
  } else {
    const user = readStaff().find(item => item.id === session.userId);
    if (!user) { sessions.delete(token); return jsonError(res, 401, "Учётная запись больше не активна."); }
    req.user = { id:user.id, username:user.username, role:user.role, roleName:ROLES[user.role], direction:user.direction || "" };
  }
  next();
}
function requireStaffManager(req, res, next) {
  if (!MANAGERS.has(req.user.role)) return jsonError(res, 403, "Недостаточно прав для управления персоналом.");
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

app.post("/api/auth/login",(req,res)=>{
  const username=String(req.body?.username||"").trim();
  const password=String(req.body?.password||"");
  const key=username.toLowerCase()||"unknown";
  const record=attempts.get(key)||{count:0,until:0};
  if(record.until>Date.now()) return jsonError(res,429,"Слишком много попыток. Попробуйте через 15 минут.");

  const ownerOverride=readOwnerPassword();
  const ownerValid=ownerOverride ? verifyPassword(password,ownerOverride) : safeEqual(scryptSync(password.slice(0,200),passwordSalt,64),passwordHash);
  if(safeEqual(username,USERNAME)&&ownerValid){
    attempts.delete(key);
    const token=randomBytes(32).toString("base64url");
    sessions.set(token,{expiresAt:Date.now()+SESSION_TTL,owner:true});
    return res.json({ok:true,token,user:{username:USERNAME,role:"owner",roleName:ROLES.owner},permissions:{manageStaff:true}});
  }

  const staff=readStaff();
  const user=staff.find(item=>item.username.toLowerCase()===username.toLowerCase());
  let valid=false;
  if(user){
    const supplied=scryptSync(password.slice(0,200),Buffer.from(user.salt,"hex"),64);
    valid=timingSafeEqual(supplied,Buffer.from(user.passwordHash,"hex"));
  }
  if(!valid){
    record.count++;
    if(record.count>=5){record.count=0;record.until=Date.now()+15*60*1000;}
    attempts.set(key,record);
    return jsonError(res,401,"Неверный логин или пароль");
  }
  attempts.delete(key);
  const token=randomBytes(32).toString("base64url");
  sessions.set(token,{expiresAt:Date.now()+SESSION_TTL,userId:user.id});
  res.json({ok:true,token,user:{username:user.username,role:user.role,roleName:ROLES[user.role],direction:user.direction||""},permissions:{manageStaff:MANAGERS.has(user.role)}});
});

app.get("/api/auth/me",authenticated,(req,res)=>res.json({authenticated:true,user:req.user,permissions:{manageStaff:MANAGERS.has(req.user.role)}}));
app.post("/api/auth/logout",(req,res)=>{
  const token=(req.get("authorization")||"").replace(/^Bearer\s+/i,"");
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

  for(const [token,session] of sessions){
    const sameAccount=req.user.role==="owner" ? !!session.owner : session.userId===req.user.id;
    if(sameAccount&&token!==req.token) sessions.delete(token);
  }
  res.json({ok:true,message:"Пароль успешно изменён."});
});

app.get("/api/staff",authenticated,requireStaffManager,(req,res)=>{
  const staff=readStaff();
  const visible=req.user.role==="owner"
    ? staff.filter(user=>user.role!=="owner")
    : req.user.role==="deputy_owner"
      ? staff.filter(user=>user.role!=="owner"&&user.role!=="deputy_owner")
      : req.user.role==="curator"||req.user.role==="senior_curator"
        ? staff.filter(user=>user.role==="curator"&&user.direction===req.user.direction)
        : staff.filter(user=>canCreateRole(req.user,user.role));
  res.json({staff:visible.map(publicStaff),assignableRoles:Object.entries(ROLES).filter(([role])=>canCreateRole(req.user,role)).map(([id,name])=>({id,name}))});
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
  const user={id:randomBytes(16).toString("hex"),username,role,direction:role==="curator"?direction:"",salt:salt.toString("hex"),passwordHash:scryptSync(password,salt,64).toString("hex"),createdAt:new Date().toISOString()};
  staff.push(user);await writeStaff(staff);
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
  if(target.role==="owner"||(target.role==="deputy_owner"&&req.user.role!=="owner")) return jsonError(res,403,"Эту учётную запись может изменять только владелец.");
  if(req.user.role==="deputy_head_admin"&&!ADMIN_ROLES.includes(target.role)) return jsonError(res,403,"Вы не можете изменять эту должность.");
  if(req.user.role==="head_admin"&&!(ADMIN_ROLES.includes(target.role)||target.role==="deputy_head_admin")) return jsonError(res,403,"Вы не можете изменять эту должность.");
  if((req.user.role==="curator"||req.user.role==="senior_curator")&&(target.role!=="curator"||target.direction!==req.user.direction)) return jsonError(res,403,"Нет доступа к этому сотруднику.");
  if(role==="curator"&&!direction) direction=target.direction||req.user.direction||"";
  if(role==="curator"&&!direction) return jsonError(res,400,"Для куратора укажите направление.");
  if((req.user.role==="curator"||req.user.role==="senior_curator")&&direction!==req.user.direction) return jsonError(res,403,"Нельзя назначить другое направление.");
  target.role=role;target.direction=role==="curator"?direction:"";
  await writeStaff(staff);
  res.json({ok:true,staff:publicStaff(target)});
});

app.get("/",(_req,res)=>res.sendFile(path.join(__dirname,"index.html")));
app.get("/index.html",(_req,res)=>res.sendFile(path.join(__dirname,"index.html")));
async function initializePersistentStore() {
  if (!pool) {
    if (!process.env.STAFF_DATA_FILE) {
      throw new Error("Persistent staff storage is not configured. Connect a Layero PostgreSQL database before starting production.");
    }
    return;
  }
  await pool.query("CREATE TABLE IF NOT EXISTS dganial_admin_state (state_key text PRIMARY KEY, state_value jsonb NOT NULL, updated_at timestamptz NOT NULL DEFAULT now())");
  const result = await pool.query("SELECT state_key, state_value FROM dganial_admin_state WHERE state_key IN ('staff', 'owner_password')");
  const stored = new Map(result.rows.map(row => [row.state_key, row.state_value]));
  if (stored.has("staff")) {
    if (!Array.isArray(stored.get("staff"))) throw new Error("Persistent staff data has an invalid format.");
    staffCache = stored.get("staff");
  } else {
    let legacyStaff = [];
    if (existsSync(dataFile)) {
      const parsed = JSON.parse(readFileSync(dataFile, "utf8"));
      if (!Array.isArray(parsed)) throw new Error("Legacy staff file has an invalid format.");
      legacyStaff = parsed;
    }
    await pool.query("INSERT INTO dganial_admin_state (state_key, state_value) VALUES ('staff', $1::jsonb) ON CONFLICT (state_key) DO NOTHING", [JSON.stringify(legacyStaff)]);
    staffCache = legacyStaff;
  }
  if (stored.has("owner_password")) {
    ownerPasswordCache = stored.get("owner_password");
  } else if (existsSync(ownerPasswordFile)) {
    const legacyOwnerPassword = JSON.parse(readFileSync(ownerPasswordFile, "utf8"));
    await pool.query("INSERT INTO dganial_admin_state (state_key, state_value) VALUES ('owner_password', $1::jsonb) ON CONFLICT (state_key) DO NOTHING", [JSON.stringify(legacyOwnerPassword)]);
    ownerPasswordCache = legacyOwnerPassword;
  } else {
    ownerPasswordCache = null;
  }
  console.log("Persistent PostgreSQL staff storage is ready.");
}
initializePersistentStore()
  .then(() => app.listen(PORT, "0.0.0.0", () => console.log("Dganial Administration listening on port " + PORT)))
  .catch(error => {
    console.error("Could not initialize persistent storage:", error);
    process.exitCode = 1;
    if (pool) pool.end().catch(() => {});
  });
