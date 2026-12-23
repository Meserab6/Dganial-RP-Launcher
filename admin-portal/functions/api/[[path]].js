import { handleLegacyAuth } from "../_shared/legacy-auth-api.js";

const cors = (request, env) => {
  const origin = request.headers.get("Origin") || "";
  const allowed = new Set([env.ADMIN_ORIGIN || "https://red-administration.layero.app", "https://red-administration.pages.dev"]);
  const headers = new Headers({ "Vary":"Origin", "Cache-Control":"no-store" });
  if (allowed.has(origin)) {
    headers.set("Access-Control-Allow-Origin", origin);
    headers.set("Access-Control-Allow-Credentials", "true");
    headers.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  }
  return headers;
};
const json = (data,status=200,headers=new Headers()) => {
  headers.set("Content-Type","application/json; charset=utf-8");
  return new Response(JSON.stringify(data),{status,headers});
};
const hex = b => [...new Uint8Array(b)].map(x=>x.toString(16).padStart(2,"0")).join("");
const hash = async value => hex(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(value)));
const derive = async (password,salt) => {
  const key=await crypto.subtle.importKey("raw",new TextEncoder().encode(password),"PBKDF2",false,["deriveBits"]);
  return hex(await crypto.subtle.deriveBits({name:"PBKDF2",hash:"SHA-256",salt:new TextEncoder().encode(salt),iterations:310000},key,256));
};
const tokenFrom = request => {
  const auth=request.headers.get("Authorization")||"";
  if(auth.startsWith("Bearer ")) return auth.slice(7);
  const c=request.headers.get("Cookie")||"";
  return c.match(/(?:^|;\s*)admin_session=([^;]+)/)?.[1]||"";
};
async function userFor(request,env) {
  const token=tokenFrom(request); if(!token) return null;
  return await env.DB.prepare("SELECT u.id,u.username,u.role FROM admin_sessions s JOIN admin_users u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires_at>? AND u.active=1")
    .bind(await hash(decodeURIComponent(token)),Math.floor(Date.now()/1000)).first();
}
export async function onRequest({request,env}) {
  const headers=cors(request,env);
  if(request.method==="OPTIONS") return new Response(null,{status:204,headers});
  const url=new URL(request.url), path=url.pathname.replace(/^\/api/,"")||"/";
  if(request.method==="GET"&&path==="/health") return json({ok:true,service:"dganial-admin-api"},200,headers);
  if(!env.DB) return json({error:"Database binding DB is not configured"},503,headers);
  const legacyAuthResponse = await handleLegacyAuth(request, env, path);
  if (legacyAuthResponse) {
    const mergedHeaders = new Headers(legacyAuthResponse.headers);
    headers.forEach((value, key) => mergedHeaders.set(key, value));
    return new Response(legacyAuthResponse.body, {
      status: legacyAuthResponse.status,
      statusText: legacyAuthResponse.statusText,
      headers: mergedHeaders
    });
  }
  if(request.method==="POST"&&path==="/auth/bootstrap") {
    if(!env.BOOTSTRAP_SECRET) return json({error:"Bootstrap disabled"},404,headers);
    const body=await request.json().catch(()=>({}));
    if(!body.secret||await hash(String(body.secret))!==await hash(env.BOOTSTRAP_SECRET)) return json({error:"Invalid setup token"},403,headers);
    const count=await env.DB.prepare("SELECT COUNT(*) AS n FROM admin_users").first();
    if(count.n!==0) return json({error:"Initial administrator already exists"},409,headers);
    const password=String(body.password||"");
    if(password.length<14||password.length>200) return json({error:"Use a password of at least 14 characters"},400,headers);
    const salt=crypto.randomUUID(), password_hash=await derive(password,salt);
    await env.DB.prepare("INSERT INTO admin_users(username,password_hash,salt,role,active) VALUES('Meserab6',?,?, 'superadmin',1)").bind(password_hash,salt).run();
    return json({ok:true},201,headers);
  }
  if(request.method==="POST"&&path==="/auth/login") {
    const body=await request.json().catch(()=>({}));
    const username=String(body.username||"").trim().slice(0,32), password=String(body.password||"");
    if(!username||!password||password.length>200) return json({error:"Неверный логин или пароль"},400,headers);
    const now=Math.floor(Date.now()/1000);
    const lim=await env.DB.prepare("SELECT failures,locked_until FROM admin_login_limits WHERE username=?").bind(username).first();
    if(lim?.locked_until>now) return json({error:"Слишком много попыток. Попробуйте позже."},429,headers);
    const row=await env.DB.prepare("SELECT id,username,password_hash,salt,role FROM admin_users WHERE username=? AND active=1").bind(username).first();
    const valid=!!row && await derive(password,row.salt)===row.password_hash;
    if(!valid) {
      await env.DB.prepare("INSERT INTO admin_login_limits(username,failures,locked_until) VALUES(?,1,NULL) ON CONFLICT(username) DO UPDATE SET failures=CASE WHEN locked_until IS NOT NULL AND locked_until<? THEN 1 ELSE failures+1 END, locked_until=CASE WHEN (CASE WHEN locked_until IS NOT NULL AND locked_until<? THEN 1 ELSE failures+1 END)>=5 THEN ? ELSE NULL END")
        .bind(username,now,now,now+900).run();
      return json({error:"Неверный логин или пароль"},401,headers);
    }
    await env.DB.prepare("DELETE FROM admin_login_limits WHERE username=?").bind(username).run();
    const token=crypto.randomUUID()+crypto.randomUUID(), expires=now+43200;
    await env.DB.prepare("INSERT INTO admin_sessions(token_hash,user_id,expires_at) VALUES(?,?,?)").bind(await hash(token),row.id,expires).run();
    headers.append("Set-Cookie",`admin_session=${token}; HttpOnly; Secure; SameSite=None; Path=/; Max-Age=43200`);
    return json({ok:true,token,user:{username:row.username,role:row.role}},200,headers);
  }
  if(request.method==="GET"&&path==="/auth/me") {
    const u=await userFor(request,env);
    return u?json({authenticated:true,user:{username:u.username,role:u.role}},200,headers):json({authenticated:false},401,headers);
  }
  if(request.method==="POST"&&path==="/auth/logout") {
    const token=tokenFrom(request);
    if(token) await env.DB.prepare("DELETE FROM admin_sessions WHERE token_hash=?").bind(await hash(decodeURIComponent(token))).run();
    headers.append("Set-Cookie","admin_session=; HttpOnly; Secure; SameSite=None; Path=/; Max-Age=0");
    return json({ok:true},200,headers);
  }
  if(path==="/admin/users"&&(request.method==="GET"||request.method==="POST")) {
    const u=await userFor(request,env);
    if(!u) return json({error:"Unauthorized"},401,headers);
    if(u.role!=="superadmin") return json({error:"Forbidden"},403,headers);
    if(request.method==="GET") {
      const {results}=await env.DB.prepare("SELECT id,username,role,active,created_at FROM admin_users ORDER BY id").all();
      return json({users:results},200,headers);
    }
    const body=await request.json().catch(()=>({}));
    const username=String(body.username||"").trim(),password=String(body.password||""),role=String(body.role||"moderator");
    if(!/^[A-Za-z0-9_]{3,32}$/.test(username)||password.length<14||password.length>200||!["admin","moderator"].includes(role)) return json({error:"Invalid username, password or role"},400,headers);
    const salt=crypto.randomUUID(),ph=await derive(password,salt);
    try { await env.DB.prepare("INSERT INTO admin_users(username,password_hash,salt,role,active) VALUES(?,?,?,?,1)").bind(username,ph,salt,role).run(); }
    catch { return json({error:"Username already exists"},409,headers); }
    return json({ok:true},201,headers);
  }
  return json({error:"Not found"},404,headers);
}
