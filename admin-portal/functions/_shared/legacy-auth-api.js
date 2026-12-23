import { randomBytes, timingSafeEqual } from "node:crypto";
import { decryptStateEnvelope, readEncryptedState, writeEncryptedState } from "./encrypted-state.js";
import {
  verifyLegacyPassword, createLegacySession, readLegacySession,
  revokeLegacySession
} from "./legacy-auth.js";

const ROLE_NAMES = {
  helper:"Хелпер", senior_helper:"Старший хелпер", junior_admin:"Младший администратор",
  admin_1:"Администратор 1 уровня", admin_2:"Администратор 2 уровня",
  admin_3:"Администратор 3 уровня", admin_4:"Администратор 4 уровня",
  deputy_head_admin:"Заместитель главного администратора", head_admin:"Главный администратор",
  curator:"Куратор", senior_curator:"Старший куратор", developer:"Разработчик",
  senior_developer:"Старший разработчик", tech_admin:"Техадмин",
  deputy_owner:"Заместитель владельца", owner:"Владелец"
};
const MANAGERS = new Set(["owner","deputy_owner","head_admin"]);
const MAX_PASSWORD_LENGTH = 200;

function equalText(a,b) {
  const left=Buffer.from(String(a),"utf8"), right=Buffer.from(String(b),"utf8");
  return left.length===right.length && timingSafeEqual(left,right);
}
function userPayload(user) {
  return { id:user.id, username:user.username, role:user.role,
    roleName:ROLE_NAMES[user.role] || user.role, direction:user.direction || "" };
}
function permissionsFor(user,recoveryMode=false) {
  if(recoveryMode) return {viewStaff:false,manageStaff:false,viewAudit:false};
  const rank = user.role==="owner" || user.role==="deputy_owner" || user.role==="head_admin" ||
    Object.hasOwn(ROLE_NAMES,user.role);
  return {viewStaff:rank,manageStaff:MANAGERS.has(user.role),viewAudit:MANAGERS.has(user.role)};
}
async function loadState(env) {
  if(!env.STAFF_ENCRYPTION_KEY) throw new Error("STAFF_ENCRYPTION_KEY is not configured.");
  const row=await env.DB.prepare("SELECT revision,envelope_json FROM admin_state WHERE singleton_id=1").first();
  if(!row) return null;
  const state=await decryptStateEnvelope(row.envelope_json,env.STAFF_ENCRYPTION_KEY);
  return {state,revision:Number(row.revision)};
}
function tokenFrom(request) {
  const auth=request.headers.get("Authorization")||"";
  if(auth.startsWith("Bearer ")) return auth.slice(7);
  const cookie=request.headers.get("Cookie")||"";
  return cookie.match(/(?:^|;\s*)admin_session=([^;]+)/)?.[1]||"";
}
async function locked(db,key,now) {
  const row=await db.prepare("SELECT failures,locked_until FROM admin_login_limits_v2 WHERE username_key=?").bind(key).first();
  return Number(row?.locked_until||0)>now;
}
async function failedAttempt(db,key,now) {
  await db.prepare(
    "INSERT INTO admin_login_limits_v2(username_key,failures,locked_until) VALUES(?,1,NULL) " +
    "ON CONFLICT(username_key) DO UPDATE SET " +
    "failures=CASE WHEN locked_until IS NOT NULL AND locked_until<? THEN 1 ELSE failures+1 END, " +
    "locked_until=CASE WHEN (CASE WHEN locked_until IS NOT NULL AND locked_until<? THEN 1 ELSE failures+1 END)>=5 THEN ? ELSE NULL END, " +
    "updated_at=CURRENT_TIMESTAMP"
  ).bind(key,now,now,now+900).run();
}
async function clearAttempts(db,key) {
  await db.prepare("DELETE FROM admin_login_limits_v2 WHERE username_key=?").bind(key).run();
}
async function recordAudit(env,action,actor,summary) {
  try {
    for(let attempt=0;attempt<4;attempt++) {
      const current=await readEncryptedState(env.DB,env.STAFF_ENCRYPTION_KEY);
      if(!current.state) return;
      const event={
        id:randomBytes(12).toString("hex"),at:new Date().toISOString(),action,
        actor:{id:actor?.id||null,username:String(actor?.username||"unknown").slice(0,24),role:actor?.role||"unknown"},
        target:null,summary:String(summary||action).slice(0,240)
      };
      const next={...current.state,auditLog:[...(Array.isArray(current.state.auditLog)?current.state.auditLog:[]),event].slice(-500)};
      const saved=await writeEncryptedState(env.DB,env.STAFF_ENCRYPTION_KEY,next,current.revision);
      if(saved.saved) return;
    }
  } catch {
    // Match Layero behavior: a failed audit write must not expose internal errors
    // or turn a valid credential check into an account lockout.
  }
}
async function currentUser(request,env) {
  const token=tokenFrom(request);
  if(!token) return null;
  const session=await readLegacySession(env.DB,token);
  if(!session) return null;
  if(session.subjectId==="owner") {
    return {user:{id:"owner",username:env.ADMIN_USERNAME||"Meserab6",role:"owner"},session,token};
  }
  const stored=await loadState(env);
  if(!stored) return null;
  const user=stored.state.staff.find(item=>item.id===session.subjectId);
  if(!user || user.status==="suspended") {
    await revokeLegacySession(env.DB,token);
    return null;
  }
  return {user,session,token};
}

export async function handleLegacyAuth(request,env,path) {
  if(!env.DB) return Response.json({error:"Database binding DB is not configured."},{status:503});
  if(request.method==="POST" && path==="/auth/login") {
    const body=await request.json().catch(()=>({}));
    const username=String(body.username||"").trim();
    const password=String(body.password||"");
    const key=username.toLowerCase().slice(0,64)||"unknown";
    if(!username || !password || password.length>MAX_PASSWORD_LENGTH) {
      return Response.json({error:"Неверный логин или пароль"},{status:400});
    }
    const now=Math.floor(Date.now()/1000);
    if(await locked(env.DB,key,now)) return Response.json({error:"Слишком много попыток. Попробуйте через 15 минут."},{status:429});

    let stored;
    try { stored=await loadState(env); }
    catch { return Response.json({error:"Не удалось безопасно прочитать базу персонала. Данные не изменены."},{status:503}); }
    if(!stored) return Response.json({error:"База персонала ещё не импортирована. Вход временно недоступен."},{status:503});

    const ownerName=env.ADMIN_USERNAME||"Meserab6";
    const isOwner=equalText(username,ownerName);
    let user=null,valid=false;
    if(isOwner) {
      const ownerRecord=stored.state.ownerPassword;
      if(ownerRecord) valid=verifyLegacyPassword(password,ownerRecord);
      else if(env.ADMIN_PASSWORD) valid=equalText(password,env.ADMIN_PASSWORD);
      if(valid) user={id:"owner",username:ownerName,role:"owner"};
    } else {
      user=stored.state.staff.find(item=>String(item.username||"").toLowerCase()===username.toLowerCase());
      if(user?.status==="suspended") return Response.json({error:"Доступ к панели временно приостановлен. Обратитесь к руководству."},{status:403});
      valid=!!user && verifyLegacyPassword(password,user);
    }
    if(!valid || !user) {
      await failedAttempt(env.DB,key,now);
      await recordAudit(env,"login_failed",{username,role:"unknown"},"Неудачная попытка входа");
      return Response.json({error:"Неверный логин или пароль"},{status:401});
    }
    await clearAttempts(env.DB,key);
    await recordAudit(env,"login_success",user,user.role==="owner"?"Успешный вход владельца":"Успешный вход сотрудника");
    const session=await createLegacySession(env.DB,user.id,now);
    return Response.json({
      ok:true,token:session.token,user:userPayload(user),
      permissions:permissionsFor(user),recoveryMode:false
    },{status:200,headers:{"Cache-Control":"no-store"}});
  }

  if(request.method==="GET" && path==="/auth/me") {
    let current;
    try { current=await currentUser(request,env); }
    catch { return Response.json({error:"Не удалось проверить сессию или базу персонала."},{status:503}); }
    if(!current) return Response.json({authenticated:false},{status:401});
    return Response.json({authenticated:true,user:userPayload(current.user),
      permissions:permissionsFor(current.user),recoveryMode:false},{headers:{"Cache-Control":"no-store"}});
  }

  if(request.method==="POST" && path==="/auth/logout") {
    const token=tokenFrom(request);
    if(token) {
      try {
        const current=await currentUser(request,env);
        if(current) await recordAudit(env,"logout",current.user,"Выход из панели");
        await revokeLegacySession(env.DB,token);
      }
      catch { return Response.json({error:"Не удалось завершить сессию."},{status:503}); }
    }
    return Response.json({ok:true},{headers:{"Cache-Control":"no-store"}});
  }
  return null;
}
