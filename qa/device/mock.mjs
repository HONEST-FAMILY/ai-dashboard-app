import http from "node:http";
import fs from "node:fs";
import crypto from "node:crypto";
const here = new URL(".", import.meta.url).pathname;
const out = process.env.OUT || here + "out/";
fs.mkdirSync(out + "up", { recursive: true });
const sound = (name) => fs.readFileSync(here + `sounds/${name}.wav`);
const pcm = (name) => { const raw = sound(name); return raw.subarray(raw.indexOf("data") + 8); };
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
let script = [], log = [], delay = 1500, down = false, refuse = 0, made = 0, commands = [], version = null, live = {}, speech = "ok", limit = false, signedOut = false, late = "2919", busyCancel = false, begun = false, ago = 0;
let alarms = [], schedules = [], alarmsDown = false, alarmNo = 100000, soon = 150;
const BOOK = { ...JSON.parse(fs.readFileSync(here + "../../app/src/main/assets/moves.json", "utf8")), version: "7.0-qa" };
const FLOW = { moves: 200, early: "ok", sure: 200, pieces: "ok", stream: true, say: 200, did: null, needs: [] };
let flow = { ...FLOW };
const ahead = new Map(), pieces = new Map();
let turnNo = 0, changeNo = 0, keyNo = 0, foundDown = 0, foundGone = false, files = [], notices = null;
const URLS = { credit: "https://aistudio.google.com/billing", cap: "https://aistudio.google.com/spend" };
const EMPTY = { credit: "AI 잔액이 다 떨어져서 지금은 답할 수 없어요. 충전하면 바로 다시 돼요.", cap: "이번 달 AI 사용 한도가 차서 지금은 답할 수 없어요. 한도를 올리면 바로 다시 돼요." };
const orders = new Map(), turns = new Map(), changes = new Map(), talks = new Map();
const BEGUN = "벌써 시작한 이슈라 그대로 뒀어요. 멈추려면 종료해 달라고 말씀해 주세요.";
const LIMIT = "회사 AI 사용 한도가 차서 지금은 답할 수 없어요. 한도가 풀리면 다시 돼요.";
const base = { dry_run: false, transcript: "우리 회사 홈페이지 문의하기 버튼이 안 눌린대 확인해서 고쳐 줘", title: "홈페이지 문의하기 버튼 고치기", type: "client_request", project: { id: 5, name: "우리회사 홈페이지" }, took_ms: 2200, starts_at: null, parked: false };
const ORDER_SAY = "프로젝트는 우리회사 홈페이지, 제목은 문의하기 버튼 고치기.";
const orderKinds = {
  created: { status: "created", clip: "created", say: ORDER_SAY, listen_ms: 5000, issue: true },
  need_project: { status: "need_project", clip: "which_project", say: null, listen_ms: 8000, issue: true },
  cancelled: { status: "cancelled", clip: null, say: "'문의하기 버튼 고치기' 이슈를 취소했어요.", wav: "say_cancelled", listen_ms: 5000, issue: true },
  added: { status: "created", clip: "added", say: null, listen_ms: 5000, issue: true },
  ended: { status: "ended", clip: null, say: null, listen_ms: 0, issue: true },
  no_project: { status: "need_project", clip: null, say: "이슈로 적어 뒀는데 '가나다'는 프로젝트 목록에 없어요. 어느 프로젝트에 넣을까요?", wav: "say_no_project", listen_ms: 8000, issue: true },
  parked: { status: "ended", clip: null, say: "어느 프로젝트인지 몰라서 이슈만 적어 두고 시작은 안 했어요.", listen_ms: 0, issue: true, parked: true },
};
const OLD = "올린 지 10분이 지나서 그대로 뒀어요.";
const ORDER_SOUNDS = { [BEGUN]: "say_begun", [OLD]: "say_old", [orderKinds.parked.say]: "say_parked", [orderKinds.no_project.say]: "say_no_project" };
const clock = (ms = 0) => new Date(Date.now() + ms + 9 * 3600e3).toISOString().slice(0, 19).replace("T", " ");
const item = (ref, title, sub, tone = "open", state = "남음") => ({ ref, type: "schedule", title, sub, state, tone, url: `http://localhost:3919/schedule?open=${ref}` });
const TODAY = [item("s1", "장보기", "12월 24일 목요일 오후 6시"), item("s2", "치과 예약", "12월 24일 목요일 오후 7시")];
const WEEK = ["장보기", "치과 예약", "도서관에 책 돌려주기", "화분에 물 주기", "자전거 바퀴에 바람 넣기", "겨울 이불 꺼내기", "사진 정리하기", "우체국에 들러 소포 보내기", "창문 틈 막기", "커피 원두 사기", "운동화 빨기", "책상 서랍 비우기"].map((title, i) => item(`w${i + 1}`, title, `12월 ${24 + Math.floor(i / 3)}일 오후 ${i % 6 + 1}시`, ["open", "late", "busy", "done", "muted"][i % 5], ["남음", "지남", "하는 중", "끝냄", "쉬는 중"][i % 5]));
const ASK = "'치과 예약'을 12월 24일 목요일에서 12월 26일 토요일로 옮길까요?";
const ROWS = [{ title: "치과 예약", before: "12월 24일 목요일", after: "12월 26일 토요일" }];
const LETTER = "안녕하세요, 자료는 금요일까지 보내 드릴게요.";
const FEE = "이번 모임 회비는 3만 원이에요. 전날까지 보내 주세요.";
const later = (at) => { const d = new Date(at + 9 * 3600e3); const h = d.getUTCHours(); return `${h < 12 ? "오전" : "오후"} ${h % 12 || 12}시 ${d.getUTCMinutes()}분`; };
const did = (kind, done) => makeChange({ status: "done", kind, ask: null, rows: [], code: null, undoable: true, done });
const makeChange = (more = {}) => {
  const id = ++changeNo;
  const one = { id, status: "asked", kind: "move", ask: ASK, yes: "옮기기", no: "안 하기", code: `code-${id}-${late}`, at: clock(), expires_at: clock(600e3), rows: ROWS, undoable: false, done: null, error: null, approved_by: null, undone: false, dry_run: false, ...more };
  changes.set(id, one);
  return one;
};
const settle = (change, by) => Object.assign(change, { status: "done", code: null, undoable: true, done: "'치과 예약'을 12월 26일 토요일로 옮겼어요.", approved_by: by });
const makeOrder = (talk, kind, client) => {
  const k = orderKinds[kind]; const id = talk.order || ++made; talk.order = id;
  const { wav, ...rest } = k; const made_at = orders.get(id)?.created_at ?? clock(-ago);
  const one = { ...base, id, client_id: client, ...rest, created_at: made_at, starts_at: talk.starts || null, issue: k.issue ? { id: 90000 + id, url: `http://localhost:3919/issues/${90000 + id}` } : null };
  orders.set(id, one);
  return one;
};
const asOrder = (kind) => (c) => { const o = makeOrder(c.talk, kind, c.client); return { kind: kind === "cancelled" ? "cancelled" : "order", clip: o.clip, say: o.say, wav: orderKinds[kind].wav || "said", listen_ms: o.listen_ms, order: o }; };
const reaches = (alike, ms, limits) => alike !== undefined && ms !== undefined && limits.reduce((need, [from, limit]) => (Number(ms) >= from ? limit : need), 9) <= Number(alike);
const ASKER = [[1000, 0.67], [1500, 0.69], [2500, 0.7]];
const speaker = (f) => (f.learned !== "1" ? "learn_first" : !reaches(f.asker_match, f.asker_ms, ASKER) ? (reaches(f.own_match, f.match_ms, ASKER) ? "once_more" : "not_owner") : !reaches(f.match, f.match_ms, [[650, 0.66], [1000, 0.68], [1500, 0.7]]) ? "unsure" : "changed");
const waits = (c) => { const open = c.change || changes.get(c.talk.change); return open?.status === "asked" ? { change: open, reply_to: "change" } : {}; };
const kinds = {
  answer: () => ({ kind: "answer", heard: "오늘 일정 중에 마감이 오늘인 것만 브리핑해줘", say: "오늘 마감인 일은 2개예요. 장보기와 치과 예약이에요.", wav: "say_answer", items: TODAY, listen_ms: 6000 }),
  tomorrow: () => ({ kind: "answer", heard: "나 내일 뭐 해야 돼?", say: "내일은 도서관에 책을 돌려주는 일 하나예요.", wav: "say_tomorrow", items: [WEEK[2]], listen_ms: 6000 }),
  answer_again: (c) => ({ kind: "answer", heard: "나 내일 뭐 해야 돼?", say: "내일 하실 일은 도서관에 책을 돌려주는 것 하나예요. 아까 여쭤본 치과 예약은 12월 26일 토요일로 옮길까요?", wav: "say_again", items: [WEEK[2]], ...waits(c), listen_ms: 8000 }),
  draft: () => ({ kind: "answer", heard: "자료 늦는다고 보낼 말 한 줄 써 줘", say: "이렇게 보내시면 돼요. 안녕하세요, 자료는 금요일까지 보내 드릴게요.", wav: "say_draft", listen_ms: 6000 }),
  letter: () => ({ kind: "answer", heard: "자료 늦는다고 보낼 문자 하나 써 줘", say: `이렇게 보내시면 돼요. ${LETTER}`, wav: "say_draft", draft: LETTER, listen_ms: 6000 }),
  letter_money: () => ({ kind: "answer", private: true, heard: "회비 걷는 문자 하나 써 줘", say: `모임 전날 보내 보세요. ${FEE}`, wav: "say_money", draft: FEE, listen_ms: 6000 }),
  letter_heard: () => ({ kind: "ignored", say: "네, 언제든 불러 주세요.", wav: "say_thanks", draft: LETTER }),
  letter_off: () => ({ kind: "declined", heard: "됐어 내가 보낼게", clip: "kept", draft: LETTER }),
  list: () => ({ kind: "answer", heard: "이번 주 안에 끝내야 되는 거 알려줘", say: "이번 주에 남은 일은 스무 개예요. 화면에 적어 뒀어요.", wav: "say_list", items: WEEK, more: 8, listen_ms: 6000 }),
  unknown: () => ({ kind: "unknown", heard: "내일 비 온대?", say: "그건 제가 아직 볼 수 없어요.", wav: "say_unknown", listen_ms: 6000 }),
  found: () => ({ kind: "answer", heard: "겨울 휴가 언제부터야?", say: "찾아보니 겨울 휴가는 1월 5일부터예요.", wav: "say_found", items: [item("f1", "겨울 휴가", "1월 5일부터 8일까지")], listen_ms: 6000 }),
  money: () => ({ kind: "answer", private: true, heard: "이번 달 들어올 돈 얼마야?", say: "이번 달에 들어올 돈은 십이만 원이에요.", wav: "say_money", items: [{ ...item("m1", "강습비 돌려받기", "12월 30일 · 12만 원"), type: "money" }], listen_ms: 6000 }),
  money_long: () => ({ kind: "answer", private: true, heard: "이번 달 들어올 돈 얼마야?", say: "이번 달에 들어올 돈은 세 건, 모두 48만 원이에요. 제일 큰 것은 자전거 판 돈 30만 원이고, 12월 30일까지 다 들어와요.", wav: "say_money", items: [["m1", "자전거 판 돈", "12월 27일 · 30만 원"], ["m2", "강습비 돌려받기", "12월 29일 · 12만 원"], ["m3", "모임 회비", "12월 30일 · 6만 원"]].map(([ref, title, sub]) => ({ ...item(ref, title, sub), type: "money" })), listen_ms: 6000 }),
  build: () => ({ kind: "answer", heard: "우리회사 홈페이지 어디까지 됐어?", say: "오늘 마감인 일은 2개예요. 장보기와 치과 예약이에요.", wav: "say_answer", items: [{ ...item("b12", "우리회사 홈페이지", "시안 확인하는 중"), type: "build" }, { type: "leave", title: "연차", sub: "12월 28일 하루", state: "승인됨", tone: "muted", url: null }], listen_ms: 6000 }),
  money_mixed: () => ({ kind: "answer", private: true, heard: "이번 주에 남은 일이랑 들어올 돈 알려 줘", say: "이번 주에 남은 일은 장보기예요. 이번 달에 들어올 돈은 모두 48만 원이에요.", wav: "say_money", aloud: "이번 주에 남은 일은 장보기 하나예요.", aloudWav: "say_aloud", items: [TODAY[0], { ...item("m1", "자전거 판 돈", "12월 27일 · 30만 원"), type: "money" }], listen_ms: 6000 }),
  remind: () => { const one = { id: ++alarmNo, title: "약 먹기", at: Math.ceil(Date.now() / 1000 + soon) * 1000 }; alarms.push(one); const say = `${later(one.at)}에 '약 먹기' 알려 드릴게요.`; return { kind: "added", heard: "이따가 약 먹으라고 알려 줘", say, wav: "say_remind", items: [{ ...item(`r${one.id}`, "약 먹기", later(one.at)), type: "reminder" }], change: did("add", say), listen_ms: 5000 }; },
  unremind: () => { alarms.pop(); return { kind: "cancelled", heard: "방금 그 알림은 지워 줘", say: "'약 먹기' 알림을 지웠어요.", wav: "say_unremind", change: did("cancel", "'약 먹기' 알림을 지웠어요."), listen_ms: 5000 }; },
  added_ask: (c) => ({ kind: "change", heard: "우유 사는 것도 넣어 줘", say: `우유 사기를 일정에 넣었어요. ${ASK}`, wav: "say_added_ask", items: [item("n2", "우유 사기", "12월 25일 금요일")], ...waits(c), listen_ms: 8000 }),
  order_ask: (c) => { const o = makeOrder(c.talk, "created", c.client); return { kind: "change", heard: "홈페이지 문의하기 버튼 고치라고 해", say: `이슈로 등록했어요. ${ASK}`, wav: "say_order_ask", order: o, ...waits(c), listen_ms: 8000 }; },
  cancel_two: () => ({ kind: "cancelled", heard: "그건 하지 마", say: "이슈 두 개를 취소했어요.", wav: "say_cancel_two", change: did("cancel", "이슈 두 개를 취소했어요."), listen_ms: 5000 }),
  begun: () => ({ kind: "ignored", heard: "어 그 뭐더라", listen_ms: 8000 }),
  deed: (c) => ({ kind: "answer", heard: "시킨 말", ...c.plan.turn, do: { key: `act-${++keyNo}-${late}`, when: "now", for_s: 120, sound: null, ...c.plan.do } }),
  open_quiet: () => ({ kind: "answer", heard: "유튜브 켜 줘", note: "유튜브 여는 중", do: { key: `act-${++keyNo}-${late}`, when: "now", for_s: 120, sound: "done", acts: [{ tries: [{ act: "launch", app: "com.example.tube" }] }] } }),
  next_song: () => ({ kind: "answer", heard: "다음 곡", note: "다음 곡", do: { key: `act-${++keyNo}-${late}`, when: "now", for_s: 120, sound: "done", acts: [{ tries: [{ act: "key", key: "next" }] }] } }),
  open_app: () => ({ kind: "act", heard: "지도 켜 줘", say: "내일은 도서관에 책을 돌려주는 일 하나예요.", wav: "say_tomorrow", do: { key: `act-${++keyNo}-${late}`, when: "unlocked", for_s: 60, sound: null, acts: [{ tries: [{ act: "launch", app: "com.example.map" }] }] } }),
  recipe: () => ({ kind: "answer", heard: "된장찌개 어떻게 끓여?", say: "이번 주에 남은 일은 스무 개예요. 화면에 적어 뒀어요.", wav: "say_list", do: { key: `act-${++keyNo}-${late}`, when: "now", for_s: 120, sound: null, acts: [{ tries: [{ act: "recipe", key: "r1", quiet_s: 25 }] }] } }),
  recipe_step: () => ({ kind: "answer", heard: "다음", say: "내일은 도서관에 책을 돌려주는 일 하나예요.", wav: "say_tomorrow", do: { key: `act-${++keyNo}-${late}`, when: "now", for_s: 120, sound: null, acts: [{ tries: [{ act: "recipe", key: "r1", quiet_s: 25 }] }] } }),
  recipe_over: () => ({ kind: "answer", heard: "그만", say: "네, 언제든 불러 주세요.", wav: "say_thanks", do: { key: `act-${++keyNo}-${late}`, when: "now", for_s: 120, sound: null, acts: [{ tries: [{ act: "recipe_end" }] }] } }),
  empty: () => ({ kind: "empty" }),
  ignored: () => ({ kind: "ignored", heard: "오늘 점심 뭐 먹지" }),
  side: (c) => ({ kind: "ignored", ...waits(c), listen_ms: 8000 }),
  hold: (c) => ({ kind: "ignored", ...waits(c), say: "네, 기다릴게요.", wav: "say_hold", listen_ms: 20000 }),
  thanks: () => ({ kind: "ignored", say: "네, 언제든 불러 주세요.", wav: "say_thanks" }),
  two_issues: () => ({ kind: "added", heard: "문의하기 버튼 고치고, 첫 화면 사진도 바꿔 줘", say: "이슈 두 개를 올렸어요.", wav: "say_two", items: [["i1", "문의하기 버튼 고치기"], ["i2", "첫 화면 사진 바꾸기"]].map(([ref, title]) => ({ ...item(ref, title, "우리회사 홈페이지", "busy", "곧 시작"), type: "issue" })), change: makeChange({ status: "done", kind: "add", ask: null, rows: [], code: null, undoable: true, done: "이슈 두 개를 올렸어요." }), listen_ms: 5000 }),
  reserved: (c) => { c.talk.starts = clock(4 * 86400e3).slice(0, 10) + " 09:00:00"; return kinds.created(c); },
  later: (c) => { const change = makeChange({ kind: "later", ask: "'문의하기 버튼 고치기' 이슈를 올릴까요?", yes: "올리기", rows: [{ title: "문의하기 버튼 고치기", before: null, after: "우리회사 홈페이지" }] }); return { kind: "change", heard: "홈페이지 문의하기 버튼 고치라고 해", say: "다른 분 목소리라서 여쭤볼게요. 이 이슈를 올릴까요?", wav: "say_later", change, listen_ms: 8000, reply_to: "change" }; },
  whose: (c) => (c.sent.own_match !== undefined && Number(c.sent.own_match) < 0.45 ? kinds.later(c) : kinds.created(c)),
  never_mind: () => ({ kind: "cancelled", heard: "아니다 됐어", clip: "cancelled" }),
  failed: () => ({ status: "failed", kind: "failed", clip: "failed" }),
  created: asOrder("created"), need_project: asOrder("need_project"), no_project: asOrder("no_project"), more: asOrder("added"), cancelled: asOrder("cancelled"), ended: asOrder("ended"),
  change: (c) => { const change = makeChange(); return { kind: "change", heard: "치과 예약 26일로 옮겨 줘", say: ASK, wav: "say_ask", change, listen_ms: 8000, reply_to: "change" }; },
  changed: (c) => ({ kind: "changed", heard: "응", say: "'치과 예약'을 12월 26일 토요일로 옮겼어요.", wav: "say_changed", change: settle(c.change || makeChange(), "voice"), listen_ms: 5000 }),
  declined: (c) => { Object.assign(c.change, { status: "declined", code: null }); return { kind: "declined", heard: "아니", clip: "kept", change: c.change, listen_ms: 5000 }; },
  waved: () => ({ kind: "declined", heard: "아냐 됐어 내가 할게", clip: "kept" }),
  both: (c) => { const o = makeOrder(c.talk, "created", c.client); const change = makeChange(); return { kind: "change", heard: "치과 예약 26일로 옮기고, 홈페이지 문의하기 버튼 고치라고 해", say: ASK, wav: "say_ask", change, order: o, listen_ms: 8000, reply_to: "change" }; },
  unsure: (c) => ({ kind: "unsure", heard: "글쎄 잘 모르겠네", say: "하라는 말씀인지 확실하지 않아요. 하시려면 '응, 그렇게 해 줘' 하고 말씀해 주세요.", wav: "say_unsure", change: c.change, listen_ms: 8000, reply_to: "change" }),
  unsure2: (c) => ({ kind: "unsure", heard: "글쎄 잘 모르겠네", say: "확실하지 않아서 그대로 뒀어요. 하시려면 화면에서 눌러 주세요.", wav: "say_unsure2", change: c.change }),
  moved: (c) => { Object.assign(c.change, { status: "failed", code: null, error: "그 사이에 다른 곳에서 바뀌어서 옮기지 못했어요." }); return { kind: "unsure", heard: "응", say: c.change.error, wav: "say_moved", change: c.change }; },
  permit: (c) => kinds[speaker(c.sent)](c),
  learn_first: (c) => ({ kind: "unsure", heard: "응, 그렇게 해 줘", say: "말로 허락하려면 앱에서 목소리를 먼저 익혀 주세요. 지금은 화면에서 눌러 주세요.", wav: "say_learn_first", change: c.change }),
  not_owner: (c) => ({ kind: "unsure", heard: "응, 그렇게 해 줘", say: "익혀 둔 목소리인지 확실하지 않아서 그대로 뒀어요. 하시려면 화면에서 눌러 주세요.", wav: "say_not_owner", change: c.change }),
  once_more: (c) => ({ kind: "unsure", heard: "응, 그렇게 해 줘", say: "목소리를 한 번만 더 확인할게요. '응, 그렇게 해 줘'라고 말씀해 주세요.", wav: "say_once_more", change: c.change, listen_ms: 8000, reply_to: "change" }),
  already: () => ({ kind: "changed", say: "벌써 바꿨어요. 되돌리려면 방금 거 되돌려 달라고 말씀해 주세요.", wav: "say_already", change: settle(makeChange(), "voice") }),
  added: () => ({ kind: "added", heard: "내일 오후 세 시에 치과 예약 일정 넣어줘", say: "내일 오후 3시 치과 예약을 일정에 넣었어요.", wav: "say_added", items: [item("n1", "치과 예약", "12월 25일 금요일 오후 3시")], change: makeChange({ status: "done", kind: "add", ask: null, rows: [], code: null, undoable: true, done: "내일 오후 3시 치과 예약을 일정에 넣었어요." }), listen_ms: 5000 }),
};
const SMS = "[Web발신]\n김하늘님, 12월 24일 14:02 카드 32,000원 승인";
const BOOKS = ["[Web발신]", "안녕하세요, 하늘도서관입니다.", "빌리신 책을 돌려주실 날이 다가와서 알려 드려요.", "", ...Array.from({ length: 60 }, (_, i) => `${i + 1}. 겨울에 읽는 이야기 ${i + 1}권 (12월 ${i % 28 + 1}일까지 돌려주세요)`), "", "맡기실 곳: 하늘도서관 1층 안내 자리", "고맙습니다."].join("\n");
const CALLER = [{ ref: "p1", type: "person", title: "박서준 과장", sub: "010-5555-0147", state: null, tone: "muted", url: "tel:01055550147" }, { ref: "sms:7", type: "message", title: "내일 두 시에 뵐게요", sub: "오늘 오전 11시", state: null, tone: "muted", url: "sms:01055550147" }];
const file = (ref, what, id) => ({ ref, key: `file-${ref.replace(":", "-")}-${id}-${late}`, to: `/voice/orders/${id}/files`, what });
Object.assign(kinds, {
  bank: () => ({ kind: "answer", personal: true, heard: "어제 은행에서 온 문자 뭐야?", say: `은행 문자는 하나예요. ${SMS}`, wav: "say_found", items: [{ ref: "sms:1", type: "message", title: "은행", sub: "어제 오후 2시", state: null, tone: "muted", url: "sms:15885555" }], listen_ms: 6000 }),
  bank_end: () => ({ ...kinds.bank(), listen_ms: 0 }),
  bank_long: () => ({ ...kinds.bank_end(), heard: "어제 도서관에서 온 문자 그대로 보여 줘", say: `어제 오후 2시에 하늘도서관에서 온 문자예요.\n\n${BOOKS}`, spoken: "어제 오후 2시에 하늘도서관에서 온 문자예요. 뒷부분은 화면에 남겨 뒀어요." }),
  back_call: () => { const o = [...orders.values()].pop(); Object.assign(o, { status: "created", waits_file: true }); return { kind: "changed", heard: "방금 거 되돌려 줘", say: "'문의하기 버튼 고치기' 이슈를 다시 올렸어요.", wav: "say_changed", change: did("undo", "'문의하기 버튼 고치기' 이슈를 다시 올렸어요."), send: [file("rec:456", "recording", o.id)], listen_ms: 0 }; },
  no_sms: () => ({ kind: "answer", heard: "어제 은행에서 온 문자 뭐야?", say: "문자를 볼 수 있게 허용해 주시면 찾아 드릴게요.", wav: "say_unknown", needs: ["messages"], listen_ms: 0 }),
  low: () => ({ kind: "answer", heard: "오늘 오후에 비어 있어?", say: "네, 비어 있어요. 그리고 AI 잔액이 얼마 안 남았어요. 곧 충전해 주세요.", wav: "say_answer", needs: ["credit"], listen_ms: 0 }),
  no_three: () => ({ kind: "answer", heard: "박서준 과장이랑 통화한 거 이슈로 올려 줘", say: "통화 기록과 통화 녹음, 받은 파일을 볼 수 있게 허용해 주세요.", wav: "say_unknown", needs: ["calls", "recordings", "files"], listen_ms: 0 }),
  no_all: () => ({ kind: "answer", heard: "내 폰에서 박서준 과장 찾아 줘", say: "폰 안을 볼 수 있게 허용해 주세요.", wav: "say_unknown", needs: ["contacts", "messages", "calls", "recordings", "photos", "files", "voice"], listen_ms: 0 }),
  no_voice: () => ({ kind: "answer", heard: "박서준 과장 문자 읽어 줘", say: "목소리를 먼저 익혀 주시면 읽어 드릴게요.", wav: "say_unknown", needs: ["voice"], listen_ms: 0 }),
  no_ask: (c) => { const change = makeChange(); return { kind: "change", heard: "박서준 과장 문자 보고 치과 예약 옮겨 줘", say: ASK, wav: "say_ask", change, needs: ["recordings", "voice"], listen_ms: 8000, reply_to: "change" }; },
  person: () => ({ kind: "answer", personal: true, heard: "박서준 과장 번호 뭐야?", say: "박서준 과장 번호는 010-5555-0147이에요.", wav: "say_found", items: CALLER, listen_ms: 6000 }),
  own_ask: () => { const change = makeChange(); return { kind: "change", personal: true, heard: "박서준 과장이 말한 날로 치과 예약 옮겨 줘", say: ASK, wav: "say_ask", change, listen_ms: 8000, reply_to: "change" }; },
  own_order: (c) => { const o = makeOrder(c.talk, "created", c.client); return { kind: "order", personal: true, heard: "방금 박서준 과장한테 온 연락 이슈로 올려서 분석시켜", clip: o.clip, say: o.say, wav: "said", listen_ms: o.listen_ms, order: o }; },
  with_call: (c) => { const o = makeOrder(c.talk, "created", c.client); o.waits_file = true; return { kind: "order", personal: true, heard: "방금 통화한 거 이슈로 올려 줘", clip: o.clip, say: o.say, wav: "said", listen_ms: o.listen_ms, order: o, send: [file("rec:456", "recording", o.id)] }; },
  with_both: (c) => { const o = makeOrder(c.talk, "created", c.client); return { kind: "order", personal: true, heard: "방금 통화랑 어제 찍은 사진 이슈로 올려 줘", clip: o.clip, say: o.say, wav: "said", listen_ms: o.listen_ms, order: o, send: [file("rec:456", "recording", o.id), file("img:99", "photo", o.id)] }; },
  with_long: (c) => { const o = makeOrder(c.talk, "created", c.client); return { kind: "order", personal: true, heard: "긴 통화 이슈로 올려 줘", clip: o.clip, say: o.say, wav: "said", listen_ms: o.listen_ms, order: o, send: [file("rec:long", "recording", o.id)] }; },
  with_huge: (c) => { const o = makeOrder(c.talk, "created", c.client); return { kind: "order", personal: true, heard: "두 시간짜리 통화 이슈로 올려 줘", clip: o.clip, say: o.say, wav: "said", listen_ms: o.listen_ms, order: o, send: [file("rec:huge", "recording", o.id)] }; },
  with_gone: (c) => { const o = makeOrder(c.talk, "created", c.client); return { kind: "order", personal: true, heard: "지운 사진 이슈로 올려 줘", clip: o.clip, say: o.say, wav: "said", listen_ms: o.listen_ms, order: o, send: [file("none:1", "photo", o.id)] }; },
});
const SORTS = { rec: "recording", img: "photo", file: "file", part: "picture" };
const PICKS = { "@first": (found) => found.filter((one) => one.rows?.length).pop()?.rows[0].ref, "@picture": (found) => foundRows(found).find((r) => r.pictures?.length)?.pictures[0].ref };
const foundRows = (found) => (found || []).flatMap((one) => one.rows || []);
Object.assign(kinds, {
  read_found: (c) => {
    const rows = foundRows(c.found).filter((r) => r.text);
    return { kind: "answer", personal: true, heard: "그 문자 그대로 보여 줘", say: rows.length ? `${rows.length}통 찾았어요.\n\n${rows[0].text}` : "찾은 문자가 없어요.", spoken: "찾은 문자를 화면에 적어 뒀어요.", wav: "say_found", items: rows.slice(0, 4).map((r) => ({ ref: r.ref, type: "message", title: r.name || r.phone, sub: "문자", state: null, tone: "muted", url: `sms:${r.phone}` })), listen_ms: 0 };
  },
  with_found: (c) => {
    const refs = (c.found || []).flatMap((one) => (one.rows || []).slice(0, 1)).map((r) => r.pictures?.[0]?.ref || r.ref).filter((ref) => SORTS[ref.split(":")[0]]);
    const o = makeOrder(c.talk, "created", c.client); o.waits_file = true;
    return { kind: "order", personal: true, heard: "방금 통화한 거랑 사진 이슈로 올려 줘", clip: o.clip, say: o.say, wav: "said", listen_ms: o.listen_ms, order: o, send: refs.map((ref) => file(ref, SORTS[ref.split(":")[0]], o.id)) };
  },
});
const nextLook = (turn) => { const asks = turn.looks.shift()?.map((one) => (PICKS[one.ref] ? { ...one, ref: PICKS[one.ref](turn.got || []) || "none:0" } : one)); turn.look = asks ? { key: `look-${++keyNo}-${late}`, asks } : null; turn.lookAt = Date.now(); };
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
const page = `<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>체력훈련</title>
<body style="font:20px sans-serif;padding:20px"><h1 id="t"></h1><p>시험 화면</p><script>
const had=document.cookie;document.cookie="token=test-token; path=/";document.getElementById("t").textContent=location.pathname;
const post=(x)=>fetch("http://localhost:18939/note",{method:"POST",body:JSON.stringify(x)}).catch(()=>{});
addEventListener("hf:timer",(e)=>post({kind:"hf:timer",detail:e.detail}));
post({kind:"page",had,path:location.pathname+location.search,bridge:typeof window.AndroidApp?.timerStart,info:window.AndroidApp?.appInfo?.()});
(async function pull(){for(;;){try{const r=await fetch("http://localhost:18939/pull");const c=await r.json();if(c.id){let v;try{v=await eval(c.js)}catch(e){v="error "+e}post({kind:"did",id:c.id,value:v===undefined?null:v})}}catch(e){await new Promise(r=>setTimeout(r,500))}}})();
</script>`;
const shown = (turn) => {
  const { wav, aloudWav, ready, looks, look, lookAt, plan, sent, got, did, ...rest } = turn;
  if (look) return { ...rest, status: "look", kind: null, heard: "어제 은행에서 온 문자 뭐야?", clip: null, say: null, items: [], change: null, order: null, do: null, listen_ms: 0, look };
  if (ready > Date.now()) return { ...rest, status: "thinking", kind: null, clip: null, say: null, items: [], change: null, order: null, do: null, listen_ms: 0 };
  return { ...rest, order: rest.order ? orders.get(rest.order.id) : null, change: rest.change ? changes.get(rest.change.id) : null };
};
const makeTurn = (step, f, change = null, held = null) => {
  const talkId = f.talk_id || "-"; if (!talks.has(talkId)) talks.set(talkId, {});
  const plan = typeof step === "string" ? { kind: step } : step;
  const what = kinds[plan.kind]({ talk: talks.get(talkId), client: f.client_id, change, sent: f, found: held?.got, plan });
  const id = held ? held.id : ++turnNo;
  const turn = { id, client_id: f.client_id || `made-${id}`, talk_id: talkId, trigger: f.trigger || "press", status: "done", heard: null, clip: null, say: null, private: false, items: [], more: 0, change: null, order: null, listen_ms: 0, reply_to: "turn", took_ms: 1500, created_at: clock(), dry_run: false, ...what, ready: Date.now() + (plan.thinking || 0) };
  if (f.late === "1") turn.listen_ms = 0;
  if (turn.change) talks.get(talkId).change = turn.change.id;
  turns.set(id, turn);
  return turn;
};
const hold = (f) => {
  const id = ++turnNo;
  const turn = { id, client_id: f.client_id || `made-${id}`, talk_id: f.talk_id || "-", ready: Infinity, private: false, more: 0, reply_to: "turn", created_at: clock() };
  turns.set(id, turn);
  return turn;
};
async function pour(res, raw) {
  const step = 9600; const end = speech === "cut" ? Math.floor(raw.length / 4) * 2 : raw.length;
  for (let at = 0; at < end; at += step) { if (res.destroyed) return; res.write(raw.subarray(at, Math.min(end, at + step))); await wait(90); }
  if (speech === "cut") return res.destroy();
  res.end();
}
async function tell(res, f, turn) {
  const data = shown(turn);
  if (f.stream !== "1" || !flow.stream) return send(res, 200, { data });
  const aloud = data.private && f.ears !== "1";
  const words = data.status === "done" ? (aloud ? data.aloud : data.spoken || data.say) : null;
  res.writeHead(200, { "Content-Type": "application/x-hf-talk", "Cache-Control": "no-store" });
  res.write(JSON.stringify({ data: { ...data, voice: !!words } }) + "\n");
  if (!words) return res.end();
  note({ kind: "speech", id: turn.id, mode: speech, part: aloud ? "aloud" : null, stream: true });
  if (speech === "none" || limit) return res.end();
  if (speech === "slow") await wait(9000); else await wait(600);
  return pour(res, pcm(aloud ? turn.aloudWav : turn.wav));
}
const texts = (b) => Object.fromEntries(Object.entries(b).filter(([, v]) => v !== null).map(([k, v]) => [k, String(v)]));
const heardAs = (f) => ({ client: f.client_id, talk: f.talk_id, spoken: f.spoken_at, trigger: f.trigger, cut: f.cut, late: f.late, screen: f.screen, ears: f.ears, learned: f.learned, match: f.match, match_ms: f.match_ms, own_match: f.own_match, asker_match: f.asker_match, asker_ms: f.asker_ms, loud: f.loud, mic: f.mic, alarms: f.alarms, phone: f.phone, locked: f.locked, text: f.text, stream: f.stream, joined: f.joined, cooking: f.cooking, acts: f.acts, can: f.can, music_on: f.music_on, apps: f.apps, music_app: f.music_app, clocks: f.clocks, sound: f.sound_id, pieces: f.pieces, rest: f.rest, bytes: f.audio?.data.length });
const full503 = (full) => ({ message: EMPTY[full] || LIMIT, status_code: 503, reason: "limit", ...(EMPTY[full] ? { limit: full, url: URLS[full] } : {}) });
async function early(req, res, p, f) {
  const came = Date.now(); const client = f.client_id;
  if (f.audio) fs.writeFileSync(out + `up/${came}_early.aac`, f.audio.data);
  note({ kind: "early", ...heardAs(f), file: `${came}_early.aac` });
  if (limit) return send(res, 503, full503(limit));
  const one = { f }; const said = new Promise((r) => { one.tell = r; }); ahead.set(client, one);
  const timer = setTimeout(() => one.tell("late"), 12000); res.on("close", () => { if (!res.writableEnded) one.tell("closed"); });
  const how = await said; clearTimeout(timer); ahead.delete(client);
  if (how !== "sure") { note({ kind: "let_go", client, how, ms: Date.now() - came }); return res.destroyed ? undefined : send(res, 409, { message: "버렸어요.", reason: "dropped" }); }
  const all = { ...f, ...one.sure };
  if (flow.early === "gone") { note({ kind: "broke", client }); return res.destroy(); }
  if (flow.early === "dropped") return send(res, 409, { message: "버렸어요.", reason: "dropped" });
  if (flow.early === "hang") { note({ kind: "hung", client }); await wait(20000); return res.destroy(); }
  return answer(req, res, p, all, false, came);
}
async function speak(res, turn, part) {
  note({ kind: "speech", id: turn.id, mode: speech, part });
  if (speech === "none" || limit) { await wait(300); return send(res, 503, { message: "지금은 읽어 줄 수 없어요." }); }
  if (speech === "slow") await wait(9000); else await wait(600);
  const raw = pcm(part === "aloud" ? turn.aloudWav : turn.wav);
  res.writeHead(200, { "Content-Type": "audio/l16; rate=24000; channels=1", "Cache-Control": "no-store" });
  return pour(res, raw);
}
async function voice(req, res, p, part) {
  const id = Number(p.match(/\/(\d+)(?:\/|$)/)?.[1] || 0); const what = p.split("/").pop();
  if (down) { note({ kind: { moves: "moves", pieces: "piece", drop: "drop" }[what] || "voice", p, down: true }); return req.destroy(); }
  if (p === "/api/voice/moves") { note({ kind: "moves", port: req.socket.remotePort }); return flow.moves === 200 ? send(res, 200, { data: BOOK.version === new URL(req.url, "http://x").searchParams.get("version") ? { same: true } : BOOK }) : send(res, flow.moves, { message: "no" }); }
  if (p === "/api/voice/turns" && req.method === "GET") return send(res, 200, { data: [...turns.values()].reverse().slice(0, 30).map(shown) });
  if (p === "/api/voice/changes" && req.method === "GET") return send(res, 200, { data: [...changes.values()].reverse() });
  if (p === "/api/voice/orders" && req.method === "GET") return send(res, 200, { data: [...orders.values()].reverse() });
  if (/^\/api\/voice\/turns\/\d+$/.test(p)) { const t = turns.get(id); note({ kind: "look", id, ready: t && t.ready <= Date.now() }); return t ? send(res, 200, { data: shown(t) }) : send(res, 404, {}); }
  if (/^\/api\/voice\/turns\/\d+\/speech$/.test(p)) { const t = turns.get(id); return (part === "aloud" ? t?.aloud : t?.say) ? speak(res, t, part) : send(res, 404, {}); }
  if (/^\/api\/voice\/orders\/\d+\/speech$/.test(p)) { note({ kind: "voice", p }); const say = orders.get(id)?.say; return say ? send(res, 200, sound(ORDER_SOUNDS[say] || "said"), "audio/wav") : send(res, 404, {}); }
  if (p === "/api/voice/alarms") { note({ kind: "alarms", down: alarmsDown }); return alarmsDown ? send(res, 500, {}) : send(res, 200, { data: alarms.filter((one) => one.at > Date.now()) }); }
  if (p === "/api/voice/notices") { note({ kind: "notices", there: notices !== null }); return notices === null ? send(res, 404, {}) : send(res, 200, { data: notices }); }
  if (/^\/api\/voice\/orders\/\d+\/files$/.test(p)) {
    const code = files.length ? files.shift() : 200; const began = Date.now();
    if (code === "cut") { let got = 0; await new Promise((r) => { req.on("data", (d) => { got += d.length; if (got > 200000) { note({ kind: "files", id, code, got }); req.destroy(); r(); } }); req.on("close", r); req.on("error", r); }); return; }
    if (code === "slow") { let got = 0; await new Promise((r) => { req.on("data", async (d) => { got += d.length; req.pause(); setTimeout(() => req.resume(), 400); }); req.on("end", r); req.on("close", r); req.on("error", r); }); note({ kind: "files", id, code, got, whole: req.complete }); return req.complete ? send(res, 200, { data: { ok: true } }) : undefined; }
    let got; try { got = await body(req); } catch (e) { got = Buffer.alloc(0); }
    const f = parts(got, req.headers["content-type"] || ""); const one = f.file;
    note({ kind: "files", id, code, key: f.key, ref: f.ref, name: f.name, mime: f.mime, called: one?.file, bytes: one?.data.length, sha: one ? crypto.createHash("sha256").update(one.data).digest("hex").slice(0, 16) : null, chunked: req.headers["transfer-encoding"], ms: Date.now() - began });
    return send(res, code, code === 200 ? { data: { ok: true } } : { message: "no" });
  }
  const raw = await body(req);
  if (p === "/api/voice/pieces") {
    const f = parts(raw, req.headers["content-type"] || ""); const n = Number(f.n); note({ kind: "piece", sound: f.sound_id, n, bytes: f.piece?.data.length, port: req.socket.remotePort });
    if (flow.pieces === "refuse") return send(res, 500, { message: "no" });
    if (!pieces.has(f.sound_id)) pieces.set(f.sound_id, []); pieces.get(f.sound_id)[n] = f.piece.data; return send(res, 200, { data: { kept: true } });
  }
  if (p === "/api/voice/turns/sure") {
    const b = JSON.parse(raw.toString() || "{}"); const one = ahead.get(b.client_id); note({ kind: "sure", ...b, client: b.client_id, there: !!one, port: req.socket.remotePort });
    if (flow.sure !== 200) return send(res, flow.sure, { message: "no" });
    if (!one) return send(res, 409, { message: "버렸어요.", reason: "dropped" });
    one.sure = texts(b); one.tell("sure"); return send(res, 200, { data: { kept: true } });
  }
  if (p === "/api/voice/turns/drop") { const b = JSON.parse(raw.toString() || "{}"); note({ kind: "drop", client: b.client_id, there: ahead.has(b.client_id) }); ahead.get(b.client_id)?.tell("drop"); return send(res, 200, { data: { kept: false } }); }
  if (/^\/api\/voice\/turns\/\d+\/did$/.test(p)) { const b = JSON.parse(raw.toString() || "{}"); const t = turns.get(id); const right = !!t?.do && b.key === t.do.key; note({ kind: "acts", id, key: b.key, right, acts: b.acts }); if (!right) return t?.did ? send(res, 200, { data: { say: null, needs: [] } }) : send(res, 409, { message: "그 일은 벌써 끝났어요.", status_code: 409 }); Object.assign(t, { do: null, did: true }); return send(res, 200, { data: { say: flow.did, needs: flow.needs } }); }
  if (p === "/api/voice/say") { const b = JSON.parse(raw.toString() || "{}"); note({ kind: "say", text: b.text }); if (flow.say !== 200) return send(res, flow.say, { message: "no" }); await wait(300); res.writeHead(200, { "Content-Type": "audio/l16; rate=24000; channels=1" }); return pour(res, pcm("say_unknown")); }
  if (/^\/api\/voice\/turns\/\d+\/found$/.test(p)) {
    const f = parts(raw, req.headers["content-type"] || ""); const data = JSON.parse(f.data || "{}"); const t = turns.get(id);
    const attached = Object.entries(f).filter(([, v]) => v?.data).map(([k, v]) => [k, v.file, v.data.length]);
    const shas = Object.fromEntries(Object.entries(f).filter(([, v]) => v?.data).map(([k, v]) => { fs.writeFileSync(out + `up/found_${id}_${k}`, v.data); return [k, crypto.createHash("sha256").update(v.data).digest("hex").slice(0, 16)]; }));
    note({ kind: "found", id, size: raw.length, shas, key: data.key, right: data.key === t?.look?.key, locked: data.locked, stream: f.stream, ears: f.ears, answers: data.answers, attached, waited: t?.lookAt ? Date.now() - t.lookAt : null, down: foundDown > 0 });
    if (foundDown > 0) { foundDown--; return req.socket.destroy(); }
    if (foundGone || !t) { if (t) Object.assign(t, { look: null, status: "failed", kind: "failed", clip: null }); return send(res, 409, { message: "기다리는 것이 없어요." }); }
    if (!t.look || data.key !== t.look.key) return tell(res, f, t);
    const { plan, sent } = t; t.got = [...(t.got || []), ...(data.answers || [])]; nextLook(t);
    if (!t.look) {
      if (plan.then === "credit" || plan.then === "cap") { turns.delete(id); await wait(400); return send(res, 503, { message: EMPTY[plan.then], status_code: 503, reason: "limit", limit: plan.then, url: URLS[plan.then] }); }
      Object.assign(t, { ready: Infinity }); if (plan.foundDelay) await wait(plan.foundDelay);
      const done = makeTurn({ ...plan, thinking: plan.thinking || 0 }, sent, null, t); if (!turns.has(id)) turns.set(id, done);
      return tell(res, f, turns.get(id));
    }
    await wait(plan.foundDelay ?? 300);
    return tell(res, f, t);
  }
  if (p === "/api/voice/listening") { const b = JSON.parse(raw.toString()); note({ kind: "listening", device: b.device, os: b.os, app: b.app, rows: b.rows }); return send(res, 200, { data: { saved: b.rows.length } }); }
  if (refuse) { note({ kind: "voice", p, refuse }); return send(res, refuse, { message: "no" }); }
  if (/^\/api\/voice\/orders\/\d+\/(start|cancel)$/.test(p)) {
    note({ kind: "voice", p }); const o = orders.get(id); const next = what === "cancel" ? "cancelled" : o?.status === "need_project" ? "parked" : "ended";
    const old = Date.now() + 9 * 3600e3 - Date.parse(o.created_at.replace(" ", "T") + "Z") > 600e3;
    if ((begun || old) && what === "cancel") { Object.assign(o, { clip: null, say: old ? OLD : BEGUN, listen_ms: 0 }); return send(res, 200, { data: o }); }
    const { wav, ...k } = orderKinds[next]; Object.assign(o, { ...k, ...(next === "cancelled" ? { clip: "cancelled", say: null } : {}), listen_ms: 0, issue: o.issue }); return send(res, 200, { data: { ...o, change: next === "cancelled" ? did("cancel", orderKinds.cancelled.say) : null } });
  }
  if (/^\/api\/voice\/changes\/\d+\/(approve|decline|undo)$/.test(p)) {
    const b = JSON.parse(raw.toString() || "{}"); const change = changes.get(id); note({ kind: "voice", p, code: b.code, right: b.code === change?.code, listen: b.listen });
    if (!change) return send(res, 404, {});
    if (what === "approve") {
      if (b.code !== change.code || change.status !== "asked") return send(res, 422, { message: "no" });
      const later = change.kind === "later"; if (later) Object.assign(change, { status: "done", code: null });
      const turn = makeTurn(later ? "created" : "changed", { client_id: `press-${id}`, talk_id: `press-${id}` }, change); change.approved_by = "button"; if (later) turn.change = null; turn.listen_ms = b.listen ? 5000 : 0; turn.heard = null; return send(res, 200, { data: shown(turn) });
    }
    if (what === "decline") { const turn = makeTurn(change.status === "asked" ? "declined" : { kind: "declined" }, {}, change.status === "asked" ? change : { ...change }); turn.listen_ms = b.listen ? 5000 : 0; turn.heard = null; return send(res, 200, { data: shown(turn) }); }
    if (!change.undoable) return send(res, 422, { message: "되돌릴 수 없는 기록이에요." });
    const back = makeChange(change.kind === "cancel" ? { kind: "undo", ask: "'문의하기 버튼 고치기' 이슈를 다시 올릴까요?", yes: "다시 올리기", rows: [{ title: "문의하기 버튼 고치기", before: null, after: "우리회사 홈페이지" }] } : { kind: "undo", ask: "'치과 예약'을 다시 12월 24일 목요일로 되돌릴까요?", yes: "되돌리기", rows: [{ title: "치과 예약", before: "12월 26일 토요일", after: "12월 24일 목요일" }] });
    const nth = ++turnNo; const turn = { id: nth, client_id: `made-${nth}`, talk_id: "-", status: "done", kind: "change", heard: null, clip: null, say: back.ask, wav: "say_back", private: false, items: [], more: 0, change: back, order: null, listen_ms: b.listen ? 8000 : 0, reply_to: "change", took_ms: 20, created_at: clock(), dry_run: false, ready: 0 };
    turns.set(nth, turn); return send(res, 200, { data: shown(turn) });
  }
  if (p === "/api/voice/turns/cancel") { const b = JSON.parse(raw.toString() || "{}"); note({ kind: "voice", p, client: b.client_id }); const t = [...turns.values()].find((x) => x.client_id === b.client_id); if (t) t.look = null; if (busyCancel) return send(res, 200, { data: shown(makeTurn("already", { client_id: b.client_id })) }); if (t?.order) Object.assign(orders.get(t.order.id), { status: "cancelled", clip: "cancelled", say: null, listen_ms: 0 }); return send(res, 200, { data: t ? { ...shown(t), kind: "cancelled", clip: "cancelled", say: null, listen_ms: 0 } : null }); }
  const f = parts(raw, req.headers["content-type"] || ""); const reply = /^\/api\/voice\/changes\/\d+\/reply$/.test(p);
  if (signedOut) return send(res, 401, { message: "Unauthenticated." });
  if (f.sound_id) {
    const kept = pieces.get(f.sound_id) || []; const n = Number(f.pieces); f.rest = f.audio?.data.length || 0;
    if (flow.pieces === "lost" || Array.from({ length: n }, (_, i) => kept[i]).some((x) => !x)) { note({ kind: "lacking", client: f.client_id, sound: f.sound_id, pieces: n, early: f.early }); return send(res, 409, { message: "조각이 없어요.", reason: "pieces" }); }
    f.audio = { file: f.audio?.file, data: Buffer.concat([...kept.slice(0, n), ...(f.audio ? [f.audio.data] : [])]) };
  }
  if (f.early === "1") return early(req, res, p, f);
  return answer(req, res, p, f, reply, Date.now());
}
async function answer(req, res, p, f, reply, came) {
  const id = Number(p.match(/\/(\d+)(?:\/|$)/)?.[1] || 0);
  const file = `${Date.now()}_${reply ? "reply" : "turn"}.aac`;
  if (f.audio) fs.writeFileSync(out + "up/" + file, f.audio.data);
  note({ kind: "voice", p, who: (req.headers.authorization || "").replace("Bearer ", ""), ...heardAs(f), early: f.early, ahead: Date.now() - came, file });
  const same = [...turns.values()].find((x) => x.client_id === f.client_id);
  if (same?.status === "failed" && f.late === "1") turns.delete(same.id); else if (same) return tell(res, f, same);
  const step = script.length ? script.shift() : reply ? "unsure2" : "created"; const plan = typeof step === "string" ? { kind: step } : step;
  const held = hold(f); const over = () => !turns.delete(held.id);
  await wait(Math.max(0, (plan.delay ?? delay) - (Date.now() - came)));
  const full = limit || (plan.kind === "limit" && (plan.limit || true));
  if (full) return reply ? tell(res, f, makeTurn("unsure2", f, changes.get(id), held)) : over() || send(res, 503, full503(full));
  if (plan.looks && f.phone !== undefined) { Object.assign(held, { looks: [...plan.looks], plan, sent: f, ready: 0 }); nextLook(held); note({ kind: "handed", id: held.id }); return tell(res, f, held); }
  if (plan.kind === "busy") return over() || send(res, 503, { message: "지금은 말을 읽지 못했어요. 잠시 뒤 다시 보내 주세요.", status_code: 503 });
  if (plan.kind === "deaf") return over() || send(res, 422, { message: "소리를 알아듣지 못했어요. 다시 말씀해 주세요.", status_code: 422 });
  if (plan.kind === "gone") return over() || req.destroy();
  return tell(res, f, makeTurn(plan, f, reply ? changes.get(id) : null, held));
}
let trains = false;
async function api(req, res) {
  const url = new URL(req.url, "http://x"); const p = url.pathname;
  if (req.method === "OPTIONS") return send(res, 200, {});
  if (p === "/ctl") {
    const c = JSON.parse((await body(req)).toString() || "{}");
    if (c.script) script = c.script; if (c.title) base.title = c.title; if ("delay" in c) delay = c.delay; if ("down" in c) down = c.down; if ("refuse" in c) refuse = c.refuse; if ("version" in c) version = c.version; if ("speech" in c) speech = c.speech; if ("limit" in c) limit = c.limit; if ("signed_out" in c) signedOut = c.signed_out; if ("busy_cancel" in c) busyCancel = c.busy_cancel; if ("begun" in c) begun = c.begun; if ("ago" in c) ago = c.ago * 1000; if ("alarms" in c) alarms = c.alarms; if ("schedules" in c) schedules = c.schedules; if ("alarms_down" in c) alarmsDown = c.alarms_down; if ("soon" in c) soon = c.soon; if ("found_down" in c) foundDown = c.found_down; if ("found_gone" in c) foundGone = c.found_gone; if ("files" in c) files = c.files; if ("flow" in c) flow = { ...FLOW, ...c.flow }; if ("notices" in c) notices = c.notices;
    if (c.reset) { flow = { ...FLOW }; foundDown = 0; foundGone = false; files = []; notices = null; ago = 0; log = []; script = []; down = false; refuse = 0; speech = "ok"; limit = false; signedOut = false; busyCancel = false; begun = false; alarmsDown = false; }
    return send(res, 200, { script, delay, down, refuse, speech, limit });
  }
  if (p === "/log") return send(res, 200, log);
  if (p === "/make") {
    const c = JSON.parse((await body(req)).toString()); const change = c.kinds.some((k) => ["changed", "declined", "unsure", "unsure2", "moved"].includes(k)) ? makeChange() : null;
    return send(res, 200, c.kinds.map((kind) => makeTurn(kind, {}, change).id));
  }
  if (p === "/state") return send(res, 200, { alarms, turns: [...turns.values()].map(shown), changes: [...changes.values()], orders: [...orders.values()] });
  if (p === "/trains") { trains = url.searchParams.get("on") === "1"; return send(res, 200, {}); }
  if (p === "/note") { note(JSON.parse((await body(req)).toString())); return send(res, 200, {}); }
  if (p === "/run") { const c = JSON.parse((await body(req)).toString()); commands.push(c); return send(res, 200, {}); }
  if (p === "/pull") { for (let i = 0; i < 40 && !commands.length; i++) await wait(100); return send(res, 200, commands.shift() || {}); }
  if (p === "/robots.txt") { note({ kind: "warm", port: req.socket.remotePort }); return send(res, 200, "User-agent: *\n", "text/plain"); }
  if (p === "/version.json") return version ? send(res, 200, version) : send(res, 404, {});
  if (p.startsWith("/api/voice/")) return voice(req, res, p, url.searchParams.get("part"));
  if (p === "/api/auth/widget-token") note({ kind: "renew", who: (req.headers.authorization || "").replace("Bearer ", "") });
  if (p === "/api/auth/widget-token") return send(res, 200, { success: true, data: { token: "test-widget" } });
  if (p === "/api/fitness/live" && req.method === "POST") { const b = JSON.parse((await body(req)).toString()); live = b; note({ kind: "live", body: b }); return send(res, 200, { success: true, data: { live: b } }); }
  await body(req);
  if (p === "/api/fitness") { note({ kind: "fitness" }); return send(res, 200, { success: true, data: { setup_needed: !trains } }); }
  if (p === "/api/schedules") { note({ kind: "schedules", q: url.search }); return down ? req.destroy() : send(res, 200, { success: true, data: schedules }); }
  return send(res, 200, { success: true, data: [] });
}
const safe = (work) => (req, res) => work(req, res).catch((e) => { note({ kind: "broken", p: req.url, why: String(e.stack || e).slice(0, 400) }); if (!res.headersSent) send(res, 500, {}); else res.destroy(); });
http.createServer(safe(api)).listen(Number(process.env.API_PORT || 18939), "127.0.0.1", () => console.log("api"));
http.createServer(safe(async (req, res) => { await body(req); send(res, 200, page, "text/html; charset=utf-8"); })).listen(Number(process.env.WEB_PORT || 3919), "127.0.0.1", () => console.log("page"));
