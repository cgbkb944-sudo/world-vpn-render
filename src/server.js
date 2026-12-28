import express from "express";
import crypto from "node:crypto";
import pg from "pg";

const { Pool } = pg;
const app = express();
app.disable("x-powered-by");
app.use(express.json({ limit: "256kb", verify: (req, _res, buf) => { req.rawBody = Buffer.from(buf); } }));
const pool = new Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.DATABASE_URL?.includes("localhost") ? false : { rejectUnauthorized: false } });
const PORT = Number(process.env.PORT || 3000);
const ADMIN_IDS = new Set(String(process.env.ADMIN_TELEGRAM_IDS || "").split(",").map(x => x.trim()).filter(Boolean));
const ADMIN_KEYBOARD = { keyboard: [[{text:"📊 Статус серверов"}],[{text:"🇪🇸 Подключения: Испания"},{text:"🇩🇪 Подключения: Германия"}],[{text:"🔑 Тестовый ключ: Испания"},{text:"🔑 Тестовый ключ: Германия"}],[{text:"👥 Клиенты"},{text:"🧾 Заказы"}],[{text:"🔗 Мои ключи"},{text:"ℹ️ Помощь"}]], resize_keyboard:true, is_persistent:true };
const TARIFFS = { "1d": { rub:1, days:1, months:0 }, "1w": { rub:29, days:7, months:0 }, "1m": { rub:119, days:0, months:1 }, "2m": { rub:219, days:0, months:2 }, "3m": { rub:309, days:0, months:3 }, "4m": { rub:399, days:0, months:4 }, "5m": { rub:479, days:0, months:5 }, "6m": { rub:549, days:0, months:6 } };
const REGIONS = {
  es: { label:"Испания", url:process.env.H1_ES_API_URL, token:process.env.H1_ES_API_TOKEN },
  de: { label:"Германия", url:process.env.H1_DE_API_URL, token:process.env.H1_DE_API_TOKEN }
};
const json = (res, status, data) => res.status(status).json(data);
function regionCode(value) {
  const v = String(value || "").trim().toLowerCase();
  if (["es","spain","исп","испания"].includes(v)) return "es";
  if (["de","germany","герм","германия"].includes(v)) return "de";
  return null;
}
function assertRegion(code) {
  const r = REGIONS[code];
  if (!r?.url || !r?.token) throw new Error("Region " + code + " is not configured");
  return r;
}
async function panel(code, path, method = "GET", body) {
  const r = assertRegion(code);
  const base = r.url.replace(/\/$/, "").replace(/\/api$/i, "");
  const response = await fetch(base + "/api" + path, { method, headers:{ authorization:"Bearer " + r.token, "content-type":"application/json", accept:"application/json" }, body:body === undefined ? undefined : JSON.stringify(body), signal:AbortSignal.timeout(25000) });
  const data = await response.json().catch(() => ({}));
  if (!response.ok || data.ok === false) {
    const e = new Error("H1Cloud " + r.label + " API error" + (data.error ? ": " + String(data.error) : " (HTTP " + response.status + ")"));
    e.status = response.status; e.code = String(data.error || "");
    throw e;
  }
  return data;
}
const pickClient = d => d?.client || d?.data?.client || d?.data || d;
function extractVlessLinks(client) {
  const links = [];
  const source = client?.links;
  if (Array.isArray(source)) links.push(...source);
  else if (source && typeof source === "object") links.push(...Object.values(source));
  if (typeof client?.link === "string") links.push(client.link);
  return [...new Set(links.filter(x => typeof x === "string" && x.startsWith("vless://")))];
}
function publicBaseUrl() {
  const host = process.env.RENDER_EXTERNAL_HOSTNAME || "world-vpn-render.onrender.com";
  return (process.env.PUBLIC_BASE_URL || "https://" + host).replace(/\/$/, "");
}
async function ensureSubscription(telegramId, expiresAt) {
  const id = crypto.randomUUID();
  const q = await pool.query(
    "INSERT INTO vpn_subscriptions(id,telegram_id,expires_at) VALUES($1,$2,$3) ON CONFLICT(telegram_id) DO UPDATE SET expires_at=GREATEST(vpn_subscriptions.expires_at,EXCLUDED.expires_at) RETURNING id",
    [id,String(telegramId),expiresAt]
  );
  return q.rows[0].id;
}
function expiry(c) { const v=c?.expires_at ?? c?.expiry_time ?? c?.expiryTime; if(v==null)return 0; const n=Number(v); if(Number.isFinite(n))return n>1e12?Math.floor(n/1000):Math.floor(n); const p=Date.parse(v);return Number.isFinite(p)?Math.floor(p/1000):0; }
function addTerm(base, t) { const d=new Date(base*1000); if(t.days)d.setUTCDate(d.getUTCDate()+t.days); if(t.months){const day=d.getUTCDate();d.setUTCDate(1);d.setUTCMonth(d.getUTCMonth()+t.months);const last=new Date(Date.UTC(d.getUTCFullYear(),d.getUTCMonth()+1,0)).getUTCDate();d.setUTCDate(Math.min(day,last));} return Math.floor(d.getTime()/1000); }
async function getClient(code,name) {
  try { return pickClient(await panel(code,"/clients/"+encodeURIComponent(name))); }
  catch(e) { if(e.status===404 || e.code==="user_not_found") return null; throw e; }
}
async function provision({ region, name, telegramId, termCode, isTest=false, targetExpiry=null }) {
  const term=isTest?{days:1,months:0}:TARIFFS[termCode]; if(!term)throw new Error("Unknown tariff");
  const existing=await getClient(region,name), now=Math.floor(Date.now()/1000);
  const exp=Number(targetExpiry)||addTerm(Math.max(now,expiry(existing)),term);
  const deviceLimit=isTest?1:Number(process.env.VPN_DEVICE_LIMIT||1);
  const trafficLimit=Number(process.env.VPN_TRAFFIC_LIMIT_GB||0);
  if(existing) {
    const currentExpiry=expiry(existing);
    if(currentExpiry<exp) {
      const days=Math.max(1,Math.ceil((exp-Math.max(now,currentExpiry))/86400));
      await panel(region,"/edit","PATCH",{name,days,device_limit:deviceLimit,traffic_limit_gb:trafficLimit});
    }
  } else {
    const days=Math.max(1,Math.ceil((exp-now)/86400));
    await panel(region,"/create","POST",{name,days,device_limit:deviceLimit,traffic_limit_gb:trafficLimit});
  }
  const client=await getClient(region,name);
  const links=extractVlessLinks(client);
  if(!links.length)throw new Error("H1Cloud "+REGIONS[region].label+" returned no VLESS links for the created client");
  const subscriptionId=await ensureSubscription(telegramId,exp);
  const url=publicBaseUrl()+"/sub/"+subscriptionId;
  await pool.query(
    "INSERT INTO vpn_clients(telegram_id,region,client_name,subscription_url,expires_at,links_json,updated_at) VALUES($1,$2,$3,$4,$5,$6,NOW()) ON CONFLICT(telegram_id,region) DO UPDATE SET client_name=EXCLUDED.client_name,subscription_url=EXCLUDED.subscription_url,expires_at=EXCLUDED.expires_at,links_json=EXCLUDED.links_json,updated_at=NOW()",
    [String(telegramId),region,name,url,exp,JSON.stringify(links)]
  );
  return {subscription_url:url,expires_at:exp,client_name:name,region,links_count:links.length};
}
async function telegram(method,payload) {
  if(!process.env.TELEGRAM_BOT_TOKEN)throw new Error("Telegram bot token is not configured");
  const outgoing = method === "sendMessage" && ADMIN_IDS.has(String(payload.chat_id)) ? { ...payload, reply_markup: payload.reply_markup || ADMIN_KEYBOARD } : payload;
  const r=await fetch("https://api.telegram.org/bot"+process.env.TELEGRAM_BOT_TOKEN+"/"+method,{method:"POST",headers:{"content-type":"application/json"},body:JSON.stringify(outgoing)});
  const d=await r.json().catch(()=>({})); if(!r.ok||!d.ok)throw new Error("Telegram API request failed"); return d.result;
}
function secureEqual(a,b){if(typeof a!=="string"||typeof b!=="string")return false;const x=Buffer.from(a),y=Buffer.from(b);return x.length===y.length&&crypto.timingSafeEqual(x,y);}
async function migrate(){await pool.query(`
CREATE TABLE IF NOT EXISTS vpn_clients(telegram_id TEXT NOT NULL, region TEXT NOT NULL DEFAULT 'es', client_name TEXT NOT NULL, subscription_url TEXT NOT NULL, expires_at BIGINT NOT NULL, links_json JSONB NOT NULL DEFAULT '[]'::jsonb, updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), PRIMARY KEY(telegram_id,region));
ALTER TABLE vpn_clients ADD COLUMN IF NOT EXISTS links_json JSONB NOT NULL DEFAULT '[]'::jsonb;
CREATE TABLE IF NOT EXISTS vpn_subscriptions(id UUID PRIMARY KEY, telegram_id TEXT NOT NULL UNIQUE, expires_at BIGINT NOT NULL);
CREATE TABLE IF NOT EXISTS vpn_orders(order_id TEXT PRIMARY KEY, telegram_id TEXT NOT NULL, region TEXT NOT NULL DEFAULT 'both', term_code TEXT NOT NULL, amount_rub INTEGER NOT NULL, status TEXT NOT NULL, target_expires_at BIGINT, result_json JSONB, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW());
`); }
app.get("/health",async(_req,res)=>{if(!process.env.DATABASE_URL)return res.json({ok:true,service:"world-vpn-render",mode:"setup",database:"not_configured"});try{await pool.query("SELECT 1");res.json({ok:true,service:"world-vpn-render",database:"ok",regions:Object.fromEntries(Object.entries(REGIONS).map(([k,v])=>[k,{configured:!!(v.url&&v.token)}]))});}catch{json(res,503,{ok:false,database:"unavailable"});}});
app.get("/api/regions",(_req,res)=>res.json(Object.entries(REGIONS).map(([code,r])=>({code,name:r.label,configured:!!(r.url&&r.token)}))));
app.get("/sub/:id",async(req,res)=>{try{
  const q=await pool.query("SELECT c.links_json FROM vpn_subscriptions s JOIN vpn_clients c ON c.telegram_id=s.telegram_id WHERE s.id=$1 AND c.expires_at>$2 ORDER BY c.region",[req.params.id,Math.floor(Date.now()/1000)]);
  const links=[...new Set(q.rows.flatMap(row=>Array.isArray(row.links_json)?row.links_json:[]).filter(x=>typeof x==="string"&&x.startsWith("vless://")))];
  if(!links.length)return res.status(404).type("text/plain").send("Subscription not found or expired");
  res.set("Cache-Control","no-store").type("text/plain").send(Buffer.from(links.join("\n"),"utf8").toString("base64"));
}catch(e){console.error("subscription_feed_error",e.message);res.status(500).type("text/plain").send("Subscription temporarily unavailable");}});
app.post("/telegram/webhook",async(req,res)=>{try{
  const secretMatched=!!process.env.TELEGRAM_WEBHOOK_SECRET&&secureEqual(req.get("x-telegram-bot-api-secret-token"),process.env.TELEGRAM_WEBHOOK_SECRET);
  if(!secretMatched){console.error("telegram_webhook_rejected: secret header missing or mismatched");return json(res,401,{ok:false});}
  const m=req.body?.message;
  console.log("telegram_update_received",JSON.stringify({update_id:req.body?.update_id??null,from_id:m?.from?.id??null,chat_id:m?.chat?.id??null,message_type:m?.text!==undefined?"text":m?"non_text":"other"}));
  if(!m?.chat?.id||!m?.from?.id||typeof m.text!=="string")return res.json({ok:true});
  const uid=String(m.from.id),chat=m.chat.id,rawText=m.text.trim(),parts=rawText.split(/\s+/);let cmd=parts[0].split("@")[0];
  const menuCommands={"📊 Статус серверов":"/status","🇪🇸 Подключения: Испания":"/inbounds es","🇩🇪 Подключения: Германия":"/inbounds de","🔑 Тестовый ключ: Испания":"/testkey es","🔑 Тестовый ключ: Германия":"/testkey de","👥 Клиенты":"/clients","🧾 Заказы":"/orders","🔗 Мои ключи":"/myvpn","ℹ️ Помощь":"/help"};
  if(menuCommands[rawText]){parts.splice(0,parts.length,...menuCommands[rawText].split(/\s+/));cmd=parts[0];}
  if(!ADMIN_IDS.has(uid)){await telegram("sendMessage",{chat_id:chat,text:"Доступ закрыт. Бот WORLD VPN предназначен для администратора."});return res.json({ok:true});}
  if(cmd==="/start"){await telegram("sendMessage",{chat_id:chat,text:"WORLD VPN ADMIN\n/inbounds es|de — проверить сервер\n/testkey es|de — тестовый ключ на 1 день\n/status — состояние регионов"});}
  else if(cmd==="/status"){const lines=[];for(const [k,r] of Object.entries(REGIONS)){if(!r.url||!r.token){lines.push("🔴 "+k.toUpperCase()+" "+r.label+": не настроен");continue;}try{await panel(k,"/health");lines.push("🟢 "+k.toUpperCase()+" "+r.label+": API отвечает");}catch(e){lines.push("🔴 "+k.toUpperCase()+" "+r.label+": "+(e.code||e.message));}}await telegram("sendMessage",{chat_id:chat,text:lines.join("\n")});}
  else if(cmd==="/inbounds"){const c=regionCode(parts[1]);if(!c)await telegram("sendMessage",{chat_id:chat,text:"Укажите регион: /inbounds es или /inbounds de"});else{const d=await panel(c,"/inbounds"),list=d.inbounds||d.items||d.data||[];await telegram("sendMessage",{chat_id:chat,text:"Подключения "+REGIONS[c].label+":\n"+(Array.isArray(list)?list.map(x=>"• "+(x.name||x.tag||"Подключение")+" (ID: "+(x.id??"—")+")").join("\n"):"Список не распознан")});}}
  else if(cmd==="/testkey"){const c=regionCode(parts[1]);if(!c){await telegram("sendMessage",{chat_id:chat,text:"Укажите регион: /testkey es или /testkey de"});}else{const result=await provision({region:c,name:"worldvpn_test_"+uid+"_"+c,telegramId:uid,isTest:true});await telegram("sendMessage",{chat_id:chat,text:"Тестовый ключ WORLD VPN · "+REGIONS[c].label+" · 1 день\n\n"+result.subscription_url});}}
  else if(cmd==="/myvpn"){const q=await pool.query("SELECT region,subscription_url,expires_at FROM vpn_clients WHERE telegram_id=$1 ORDER BY region",[uid]);const msg=q.rowCount?q.rows.map(x=>"🌍 "+REGIONS[x.region]?.label+"\\n"+x.subscription_url+"\\nДо: "+new Date(Number(x.expires_at)*1000).toLocaleString("ru-RU",{timeZone:"Europe/Moscow"})).join("\\n\\n"):"У вас пока нет сохранённых VPN-ключей.";await telegram("sendMessage",{chat_id:chat,text:msg});}
  else if(cmd==="/clients"){const q=await pool.query("SELECT telegram_id,region,client_name,expires_at,updated_at FROM vpn_clients ORDER BY updated_at DESC LIMIT 15");const msg=q.rowCount?q.rows.map(x=>"ID "+x.telegram_id+" · "+(REGIONS[x.region]?.label||x.region)+" · "+x.client_name+" · до "+new Date(Number(x.expires_at)*1000).toLocaleDateString("ru-RU")).join("\\n"):"Клиентов пока нет.";await telegram("sendMessage",{chat_id:chat,text:"Последние клиенты:\\n"+msg});}
  else if(cmd==="/orders"){const q=await pool.query("SELECT order_id,telegram_id,region,term_code,amount_rub,status,created_at FROM vpn_orders ORDER BY created_at DESC LIMIT 15");const msg=q.rowCount?q.rows.map(x=>x.order_id+" · "+x.telegram_id+" · "+(REGIONS[x.region]?.label||x.region)+" · "+x.term_code+" · "+x.amount_rub+" ₽ · "+x.status).join("\\n"):"Заказов пока нет.";await telegram("sendMessage",{chat_id:chat,text:"Последние заказы:\\n"+msg});}
  else if(cmd==="/help"){await telegram("sendMessage",{chat_id:chat,text:"Панель WORLD VPN ADMIN\\n\\n📊 Статус серверов — проверка настроек регионов.\\n🇪🇸 /inbounds es — список подключений Испании.\\n🇩🇪 /inbounds de — список подключений Германии.\\n🔑 /testkey es|de — тестовый ключ на 1 день.\\n👥 /clients — последние клиенты.\\n🧾 /orders — последние заказы.\\n🔗 /myvpn — ваши ключи.\\n\\nКнопки меню доступны внизу чата."});}
  else await telegram("sendMessage",{chat_id:chat,text:"Неизвестная команда. Нажмите ℹ️ Помощь или используйте /start."});
  res.json({ok:true});
}catch(e){console.error("telegram_webhook_error",e.message);try{if(req.body?.message?.chat?.id&&ADMIN_IDS.has(String(req.body.message.from?.id))){const msg=e.message==="Region es is not configured"?"Сервер Испании не настроен: добавьте H1_ES_API_TOKEN в переменные Render.":e.message==="Region de is not configured"?"Сервер Германии не настроен: добавьте H1_DE_API_TOKEN в переменные Render.":"Не удалось выполнить команду. Проверьте настройки сервера и повторите попытку.";await telegram("sendMessage",{chat_id:req.body.message.chat.id,text:msg});}}catch(notifyError){console.error("telegram_admin_error_notice_failed",notifyError.message);}return res.json({ok:true});}});
app.post("/api/shop/activate",async(req,res)=>{console.log("shop_activation_received",JSON.stringify({order_id:String(req.body?.order_id||""),region:String(req.body?.region||""),term_code:String(req.body?.term_code||""),body_bytes:req.rawBody?.length||0}));try{
  const raw=req.rawBody||Buffer.from(JSON.stringify(req.body));const supplied=(req.get("x-world-shop-signature")||"").replace(/^sha256=/,"");const secret=process.env.WORLD_SHOP_WEBHOOK_SECRET;
  if(!secret)return json(res,503,{error:"Shop integration is not configured"});
  const expected=crypto.createHmac("sha256",secret).update(raw).digest("hex");if(!secureEqual(supplied,expected))return json(res,401,{error:"Invalid signature"});
  const b=req.body||{},orderId=String(b.order_id||""),telegramId=String(b.telegram_id||""),termCode=String(b.term_code||""),t=TARIFFS[termCode],region="both";
  if(!orderId||!/^\\d+$/.test(telegramId)||!t||b.payment_status!=="paid"||Number(b.amount_rub)!==t.rub)return json(res,400,{error:"Invalid paid order payload"});
  const old=await pool.query("SELECT * FROM vpn_orders WHERE order_id=$1",[orderId]);
  if(old.rowCount&&old.rows[0].status==="completed"&&old.rows[0].result_json?.subscription_url?.includes("/sub/"))return res.json(old.rows[0].result_json);
  const name="tg_"+telegramId,now=Math.floor(Date.now()/1000);
  const current=await Promise.all(["es","de"].map(code=>getClient(code,name)));
  const maxCurrent=Math.max(now,...current.map(expiry));
  const target=old.rowCount&&Number(old.rows[0].target_expires_at)>0?Number(old.rows[0].target_expires_at):addTerm(maxCurrent,t);
  await pool.query("INSERT INTO vpn_orders(order_id,telegram_id,region,term_code,amount_rub,status,target_expires_at) VALUES($1,$2,$3,$4,$5,'processing',$6) ON CONFLICT(order_id) DO UPDATE SET region='both',status='processing',updated_at=NOW()",[orderId,telegramId,region,termCode,t.rub,target]);
  try{
    const results=[];
    for(const code of ["es","de"]) results.push(await provision({region:code,name,telegramId,termCode,targetExpiry:target}));
    const result={subscription_url:results[0].subscription_url,expires_at:target,regions:["es","de"],order_id:orderId};
    await pool.query("UPDATE vpn_orders SET status='completed',result_json=$1,updated_at=NOW() WHERE order_id=$2",[JSON.stringify(result),orderId]);res.json(result);}
  catch(e){await pool.query("UPDATE vpn_orders SET status='failed',updated_at=NOW() WHERE order_id=$1",[orderId]);throw e;}
}catch(e){console.error("shop_activation_error",JSON.stringify({message:e.message,status:e.status,order_id:String(req.body?.order_id||""),region:String(req.body?.region||"")}));json(res,502,{error:e.message||"VPN provisioning failed"});}});
app.use((err,_req,res,_next)=>{console.error("request_error",err.message);json(res,400,{error:"Invalid request"});});
if (process.env.DATABASE_URL) { await migrate(); } else { console.warn("DATABASE_URL is missing; service starts in setup mode only"); }
async function registerTelegramWebhook(attempt=1) {
  try {
    await telegram("setWebhook", { url: "https://world-vpn-render.onrender.com/telegram/webhook", secret_token: process.env.TELEGRAM_WEBHOOK_SECRET, allowed_updates: ["message"] });
    console.log("Telegram webhook registered");
    const me=await telegram("getMe",{});
    const hook=await telegram("getWebhookInfo",{});
    console.log("Telegram bot identity",JSON.stringify({id:me?.id,username:me?.username,first_name:me?.first_name}));
    console.log("Telegram webhook status",JSON.stringify({url:hook?.url,pending_update_count:hook?.pending_update_count,last_error_date:hook?.last_error_date,last_error_message:hook?.last_error_message,allowed_updates:hook?.allowed_updates}));
  } catch (e) {
    console.error("Telegram webhook registration failed (attempt "+attempt+"):", e.message);
    const delay = Math.min(300000, 5000 * (2 ** Math.min(attempt-1, 6)));
    setTimeout(() => registerTelegramWebhook(attempt+1), delay).unref?.();
  }
}
if (process.env.DATABASE_URL && process.env.TELEGRAM_BOT_TOKEN && process.env.TELEGRAM_WEBHOOK_SECRET) {
  await registerTelegramWebhook();
} else { console.warn("Telegram webhook registration skipped: database, Telegram bot token, or webhook secret is not configured"); }
app.listen(PORT,"0.0.0.0",()=>console.log("WORLD VPN Render API listening on "+PORT));
