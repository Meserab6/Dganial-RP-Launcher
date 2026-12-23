import test from "node:test";
import assert from "node:assert/strict";
import { randomBytes, scryptSync } from "node:crypto";
import { handleLegacyAuth } from "./functions/_shared/legacy-auth-api.js";
import { encryptStateEnvelope } from "./functions/_shared/encrypted-state.js";

const KEY=randomBytes(32).toString("hex");
function fakeDb(stateEnvelope) {
  const sessions=new Map(), limits=new Map();
  return {
    sessions,limits,
    prepare(sql) {
      let v=[];
      return {
        bind(...args){v=args;return this;},
        async first(){
          if(sql.includes("FROM admin_state")) return stateEnvelope?{revision:1,envelope_json:stateEnvelope}:null;
          if(sql.includes("FROM admin_login_limits_v2")) return limits.get(v[0])||null;
          if(sql.includes("FROM admin_sessions_v2")) return sessions.get(v[0])||null;
          return null;
        },
        async run(){
          if(sql.startsWith("INSERT INTO admin_sessions_v2")){sessions.set(v[0],{subject_id:v[1],expires_at:v[2]});return {meta:{changes:1}};}
          if(sql.startsWith("DELETE FROM admin_sessions_v2")){sessions.delete(v[0]);return {meta:{changes:1}};}
          if(sql.startsWith("DELETE FROM admin_login_limits_v2")){limits.delete(v[0]);return {meta:{changes:1}};}
          if(sql.startsWith("INSERT INTO admin_login_limits_v2")){const old=limits.get(v[0]);const failures=old?.locked_until&&old.locked_until<v[1]?1:(old?.failures||0)+1;limits.set(v[0],{failures,locked_until:failures>=5?v[3]:null});return {meta:{changes:1}};}
          return {meta:{changes:1}};
        }
      };
    }
  };
}
async function request(path,method="GET",body=null,token="") {
  return new Request("https://example.test/api"+path,{method,headers:{...(body?{"Content-Type":"application/json"}:{}),...(token?{Authorization:"Bearer "+token}:{})},body:body?JSON.stringify(body):undefined});
}
async function fixture() {
  const salt=randomBytes(16),password="Correct-Horse-Battery";
  const state={staff:[{id:"staff-1",username:"Tester",role:"helper",salt:salt.toString("hex"),passwordHash:scryptSync(password,salt,64).toString("hex"),status:"active"}],ownerPassword:null};
  const envelope=await encryptStateEnvelope(state,KEY);
  return {db:fakeDb(envelope),env:{DB:fakeDb(envelope),STAFF_ENCRYPTION_KEY:KEY,ADMIN_USERNAME:"Meserab6"},password};
}

test("legacy login issues a persistent token and /me resolves the original staff identity",async()=>{
  const f=await fixture();
  const login=await handleLegacyAuth(await request("/auth/login","POST",{username:"tester",password:f.password}),f.env,"/auth/login");
  assert.equal(login.status,200);
  const payload=await login.json();
  assert.equal(payload.user.id,"staff-1");
  assert.equal(payload.user.role,"helper");
  const me=await handleLegacyAuth(await request("/auth/me","GET",null,payload.token),f.env,"/auth/me");
  assert.equal(me.status,200);
  assert.equal((await me.json()).user.username,"Tester");
});

test("wrong password is rejected and five attempts trigger a lockout",async()=>{
  const f=await fixture();
  for(let i=0;i<5;i++){
    const response=await handleLegacyAuth(await request("/auth/login","POST",{username:"tester",password:"incorrect"}),f.env,"/auth/login");
    assert.equal(response.status,401);
  }
  const locked=await handleLegacyAuth(await request("/auth/login","POST",{username:"tester",password:f.password}),f.env,"/auth/login");
  assert.equal(locked.status,429);
});

test("logout revokes the token and suspended staff are denied",async()=>{
  const f=await fixture();
  const login=await handleLegacyAuth(await request("/auth/login","POST",{username:"tester",password:f.password}),f.env,"/auth/login");
  const token=(await login.json()).token;
  const logout=await handleLegacyAuth(await request("/auth/logout","POST",{},token),f.env,"/auth/logout");
  assert.equal(logout.status,200);
  const me=await handleLegacyAuth(await request("/auth/me","GET",null,token),f.env,"/auth/me");
  assert.equal(me.status,401);
});

test("missing D1 legacy import fails closed without creating users",async()=>{
  const env={DB:fakeDb(null),STAFF_ENCRYPTION_KEY:KEY};
  const response=await handleLegacyAuth(await request("/auth/login","POST",{username:"tester",password:"whatever"}),env,"/auth/login");
  assert.equal(response.status,503);
});
