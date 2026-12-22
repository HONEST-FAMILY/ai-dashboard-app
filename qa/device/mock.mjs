import http from "node:http";
import fs from "node:fs";
const here = new URL(".", import.meta.url).pathname;
const out = process.env.OUT || here + "out/";
fs.mkdirSync(out + "up", { recursive: true });
const speech = () => fs.readFileSync(here + "sounds/said.wav");
let script = [], log = [], delay = 2200, down = false, refuse = 0, made = 0, commands = [], version = null, live = {};
const orders = new Map();
const base = { dry_run: false, transcript: "우리 회사 홈페이지 문의하기 버튼이 안 눌린대 확인해서 고쳐 줘", title: "홈페이지 문의하기 버튼 고치기", type: "client_request", project: { id: 5, name: "우리회사 홈페이지" }, took_ms: 2200, created_at: "2026-12-22 21:00:00" };
const say = "프로젝트는 우리회사 홈페이지, 제목은 문의하기 버튼 고치기.";
const kinds = {
  created: () => ({ status: "created", clip: "created", say, listen_ms: 5000, issue: true }),
  empty: () => ({ status: "empty", clip: "again", say: null, listen_ms: 0, issue: false }),
  need_project: () => ({ status: "need_project", clip: "which_project", say: null, listen_ms: 8000, issue: true }),
  cancelled: () => ({ status: "cancelled", clip: "cancelled", say: null, listen_ms: 0, issue: false }),
  added: () => ({ status: "created", clip: "added", say: null, listen_ms: 5000, issue: true }),
  ended: () => ({ status: "ended", clip: null, say: null, listen_ms: 0, issue: true }),
  placed: () => ({ status: "created", clip: null, say: "어느 프로젝트인지 몰라서 어니스트패밀리에 넣었어요. 제목은 문의하기 버튼 고치기.", listen_ms: 0, issue: true }),
};
const body = (req) => new Promise((r) => { const c = []; req.on("data", (d) => c.push(d)); req.on("end", () => r(Buffer.concat(c))); });
const send = (res, code, data, type = "application/json") => {
  res.writeHead(code, { "Content-Type": type, "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "*", "Access-Control-Allow-Methods": "*" });
  res.end(Buffer.isBuffer(data) || typeof data === "string" ? data : JSON.stringify(data));
};
function parts(buf, type) {
  const b = type.match(/boundary=(.+)$/)?.[1]; if (!b) return {};
  const o = {}; let at = buf.indexOf(`--${b}`);
  while (at >= 0) {
    const next = buf.indexOf(`--${b}`, at + b.length + 2); if (next < 0) break;
    const one = buf.subarray(at + b.length + 4, next - 2); const cut = one.indexOf("\r\n\r\n");
    const head = one.subarray(0, cut).toString(); const name = head.match(/name="([^"]+)"/)?.[1];
    o[name] = head.includes("filename=") ? { file: head.match(/filename="([^"]+)"/)[1], data: one.subarray(cut + 4) } : one.subarray(cut + 4).toString();
    at = next;
  }
  return o;
}
const note = (x) => { const row = { t: Date.now(), ...x }; log.push(row); fs.appendFileSync(out + "mock.log", JSON.stringify(row) + "\n"); };
function answer(id, client, kind) {
  const k = kinds[kind](); const o = { ...base, id, client_id: client, ...k, issue: k.issue ? { id: 90000 + id, url: `http://localhost:3919/issues/${90000 + id}` } : null };
  orders.set(id, o); return o;
}
const page = `<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>체력훈련</title>
<body style="font:20px sans-serif;padding:20px"><h1 id="t"></h1><p>시험 화면</p><script>
document.cookie="token=test-token; path=/";document.getElementById("t").textContent=location.pathname;
const post=(x)=>fetch("http://localhost:18939/note",{method:"POST",body:JSON.stringify(x)}).catch(()=>{});
addEventListener("hf:timer",(e)=>post({kind:"hf:timer",detail:e.detail}));
post({kind:"page",path:location.pathname,bridge:typeof window.AndroidApp?.timerStart,info:window.AndroidApp?.appInfo?.()});
(async function pull(){for(;;){try{const r=await fetch("http://localhost:18939/pull");const c=await r.json();if(c.id){let v;try{v=await eval(c.js)}catch(e){v="error "+e}post({kind:"did",id:c.id,value:v===undefined?null:v})}}catch(e){await new Promise(r=>setTimeout(r,500))}}})();
</script>`;
async function api(req, res) {
  const url = new URL(req.url, "http://x"); const p = url.pathname;
  if (req.method === "OPTIONS") return send(res, 200, {});
  if (p === "/ctl") {
    const c = JSON.parse((await body(req)).toString() || "{}");
    if (c.script) script = c.script; if (c.title) base.title = c.title; if ("delay" in c) delay = c.delay; if ("down" in c) down = c.down; if ("refuse" in c) refuse = c.refuse; if ("version" in c) version = c.version;
    if (c.reset) { log = []; made = 0; orders.clear(); script = []; down = false; refuse = 0; }
    return send(res, 200, { script, delay, down, refuse });
  }
  if (p === "/log") return send(res, 200, log);
  if (p === "/note") { note(JSON.parse((await body(req)).toString())); return send(res, 200, {}); }
  if (p === "/run") { const c = JSON.parse((await body(req)).toString()); commands.push(c); return send(res, 200, {}); }
  if (p === "/pull") { for (let i = 0; i < 40 && !commands.length; i++) await new Promise((r) => setTimeout(r, 100)); return send(res, 200, commands.shift() || {}); }
  if (p === "/version.json") return version ? send(res, 200, version) : send(res, 404, {});
  if (p.startsWith("/api/voice/orders")) {
    if (down) { note({ kind: "voice", p, down: true }); return req.destroy(); }
    const m = p.match(/^\/api\/voice\/orders(?:\/(\d+)\/(\w+))?$/); const id = Number(m?.[1] || 0); const what = m?.[2];
    if (req.method === "GET" && !what) return send(res, 200, { data: [...orders.values()].reverse() });
    if (what === "speech") { note({ kind: "voice", p }); const o = orders.get(id); return o?.say ? send(res, 200, speech(), "audio/wav") : send(res, 404, {}); }
    const raw = await body(req);
    if (refuse) { note({ kind: "voice", p, refuse }); return send(res, refuse, { message: "no" }); }
    if (what === "start" || what === "cancel") { note({ kind: "voice", p }); const o = orders.get(id); return send(res, 200, { data: answer(id, o?.client_id || "", what === "cancel" ? "cancelled" : o?.status === "need_project" ? "placed" : "ended") }); }
    const f = parts(raw, req.headers["content-type"] || ""); const file = `${Date.now()}_${what || "order"}.aac`;
    if (f.audio) fs.writeFileSync(out + "up/" + file, f.audio.data);
    note({ kind: "voice", p, client: f.client_id, spoken: f.spoken_at, trigger: f.trigger, dry: f.dry_run, cut: f.cut, bytes: f.audio?.data.length, file });
    await new Promise((r) => setTimeout(r, delay));
    const kind = script.shift() || (what ? "ended" : "created");
    return send(res, 200, { data: answer(what ? id : ++made, what ? orders.get(id)?.client_id : f.client_id, kind) });
  }
  if (p === "/api/auth/widget-token") return send(res, 200, { success: true, data: { token: "test-widget" } });
  if (p === "/api/fitness/live" && req.method === "POST") { const b = JSON.parse((await body(req)).toString()); live = b; note({ kind: "live", body: b }); return send(res, 200, { success: true, data: { live: b } }); }
  await body(req);
  return send(res, 200, { success: true, data: [] });
}
http.createServer(api).listen(18939, "127.0.0.1", () => console.log("api 18939"));
http.createServer(async (req, res) => { await body(req); send(res, 200, page, "text/html; charset=utf-8"); }).listen(3919, "127.0.0.1", () => console.log("page 3919"));
