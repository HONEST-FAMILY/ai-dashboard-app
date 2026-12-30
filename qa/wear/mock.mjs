import http from 'node:http'
import fs from 'node:fs'
import { createHash } from 'node:crypto'
import { makeWork } from './workmock.mjs'

const PORT = Number(process.argv[2] || 18929)
const LOG = process.argv[3] || new URL('./requests.log', import.meta.url).pathname

let shift = 0
const now = () => Date.now() + shift
const kst = (ms = now()) => new Date(ms + 9 * 3600e3).toISOString().slice(0, 10)
const work = makeWork(() => now())
const addDay = (d, n) => new Date(Date.parse(d + 'T00:00:00Z') + n * 86400e3).toISOString().slice(0, 10)
const WD = ['일', '월', '화', '수', '목', '금', '토']
const label = (d) => { const t = new Date(d + 'T00:00:00Z'); return `${t.getUTCMonth() + 1}월 ${t.getUTCDate()}일 (${WD[t.getUTCDay()]})` }

const lift = (key, name, weight, reps, sets, rest_sec, increment, unit = 'kg', cue = '') => ({ type: 'lift', key, name, weight, reps, sets, rest_sec, increment, unit, cue })
const timed = (key, name, seconds, sets, rest_sec, cue = '') => ({ type: 'timed', key, name, seconds, sets, rest_sec, cue })
const body = (key, name, reps, sets, rest_sec, cue = '') => ({ type: 'bodyweight', key, name, reps, sets, rest_sec, cue })
const cardio = (key, name, phases, cue = '') => ({ type: 'cardio', key, name, phases, cue })
const swim = (key, name, distance, reps, rest_sec, detail = '', cue = '') => ({ type: 'swim', key, name, distance, reps, rest_sec, detail, cue })
const check = (key, name, detail) => ({ type: 'check', key, name, detail })

const WORKOUTS = {
  strength: { slot: 'weekday_strength', title: '근력 A', blocks: [
    cardio('warmup', '워밍업 — 천국의 계단', [{ label: '워밍업', seconds: 300, level: 3, heart: '100~115' }], '숨이 조금 차는 정도로만'),
    lift('leg_press', '레그프레스', 100, 10, 3, 120, 5, 'kg', '발은 어깨너비, 무릎은 발끝 방향. 내릴 때 2초 천천히'),
    lift('chest_press', '체스트프레스 머신', 42.5, 10, 3, 90, 2.5, 'kg', '어깨를 내리고 가슴으로 밀기'),
    lift('seated_row', '시티드 로우', 40, 10, 3, 90, 2.5, 'kg', '팔꿈치를 뒤로, 등을 조이기'),
    lift('leg_curl', '레그컬 머신', 30, 12, 3, 60, 2.5, 'kg', '엉덩이가 뜨지 않게'),
    timed('plank', '플랭크', 45, 3, 45, '허리가 꺼지지 않게 배에 힘주기'),
    cardio('stairs', '유산소 — 천국의 계단 (편한 숨)', [{ label: '유산소', seconds: 1200, level: 4, heart: '115~130' }], '말이 되는 정도의 숨'),
  ] },
  strengthB: { slot: 'weekday_strength', title: '근력 B', blocks: [
    cardio('warmup', '워밍업 — 천국의 계단', [{ label: '워밍업', seconds: 300, level: 3, heart: '100~115' }]),
    lift('goblet', '고블릿 스쿼트(덤벨)', 16, 12, 3, 90, 2, 'kg_one', '덤벨을 가슴 앞에 세워 잡고 앉기'),
    lift('rdl', '덤벨 루마니안 데드리프트', 14, 10, 3, 90, 2, 'kg_each', '무릎은 살짝만 굽히고 엉덩이를 뒤로'),
    lift('shoulder', '덤벨 숄더프레스', 10, 10, 3, 90, 1, 'kg_each'),
    body('pushup', '무릎 대고 푸시업', 12, 3, 60),
    timed('side_plank', '사이드 플랭크(좌우)', 30, 3, 30),
    check('stretch', '스트레칭', '종아리·허벅지 앞·허벅지 뒤·엉덩이 각 30초'),
  ] },
  swim: { slot: 'weekend_swim', title: '수영', blocks: [
    swim('warm', '워밍업 — 자유형·배영 섞어 천천히', 100, 1, 0),
    swim('kick', '킥판 발차기', 25, 4, 30, '', '무릎을 너무 굽히지 않기'),
    swim('dolphin', '접영 발차기 드릴(킥판 잡고 돌고래 발차기)', 25, 3, 40),
    swim('free', '자유형', 25, 8, 30, '', '팔을 멀리 뻗고 숨은 두 번에 한 번'),
    swim('free_long', '자유형 길게', 50, 4, 45),
    swim('back', '배영', 25, 4, 30),
    swim('cool', '정리 — 배영이나 자유형 천천히', 50, 1, 0),
  ] },
  interval: { slot: 'weekday_interval', title: '심폐 인터벌', blocks: [
    cardio('interval', '천국의 계단 인터벌', [
      { label: '워밍업', seconds: 480, level: 3, heart: '100~115' },
      { label: '강하게 1/3', seconds: 240, level: 8, heart: '140~160', hard: true },
      { label: '가볍게 1/3', seconds: 180, level: 3, heart: '115~130' },
      { label: '강하게 2/3', seconds: 240, level: 8, heart: '140~160', hard: true },
      { label: '가볍게 2/3', seconds: 180, level: 3, heart: '115~130' },
      { label: '강하게 3/3', seconds: 240, level: 8, heart: '140~160', hard: true },
      { label: '가볍게 3/3', seconds: 180, level: 3, heart: '115~130' },
      { label: '정리 — 천천히', seconds: 300, level: 2 },
    ]),
    check('stretch', '스트레칭', '종아리·허벅지 앞·허벅지 뒤·엉덩이 각 30초'),
  ] },
  quick: { slot: 'weekday_strength', title: '짧은 시험', blocks: [
    lift('leg_press', '레그프레스', 100, 10, 3, 12, 5),
    timed('plank', '플랭크', 8, 1, 7),
    cardio('interval', '인터벌', [
      { label: '강하게 1/2', seconds: 8, level: 8, heart: '140~160', hard: true },
      { label: '가볍게 1/2', seconds: 7, level: 3, heart: '115~130' },
      { label: '정리', seconds: 6, level: 2 },
    ]),
    check('stretch', '스트레칭', '종아리·허벅지 앞 각 30초'),
  ] },
  tiny: { slot: 'weekday_strength', title: '두 줄', blocks: [lift('leg_press', '레그프레스', 100, 10, 2, 20, 5)] },
  mid: { slot: 'weekday_strength', title: '가운데 시험', blocks: [lift('leg_press', '레그프레스', 100, 10, 4, 40, 5), lift('chest_press', '체스트프레스 머신', 42.5, 10, 2, 30, 2.5)] },
  long: { slot: 'weekday_strength', title: '긴 시험', blocks: [lift('leg_press', '레그프레스', 100, 10, 4, 240, 5)] },
  chain: { slot: 'weekday_interval', title: '구간 시험', blocks: [cardio('interval', '인터벌', [{ label: '강하게 1/2', seconds: 9, level: 8, heart: '140~160', hard: true }, { label: '가볍게 1/2', seconds: 8, level: 3, heart: '115~130' }, { label: '정리', seconds: 7, level: 2 }]), check('stretch', '스트레칭', '종아리·허벅지 앞 각 30초')] },
}
const NEXT = { strength: 'interval', strengthB: 'interval', interval: 'strengthB', swim: 'strength', quick: 'swim', tiny: 'swim', mid: 'swim', long: 'swim', chain: 'swim', rest: 'swim', done: 'swim', notstarted: 'strength' }

let S
const fresh = (scenario = 'strength') => ({ scenario, base: scenario, fault: 'none', faultPath: '', faultCount: 0, delay: 0, lives: {}, sessions: [], pulled: null, linked: false, code: null, today: null, tokens: ['mock-token-1'], made: 1 })
S = fresh(process.argv[4] || 'strength')
let log = []
const today = () => S.today || kst()

const clock = (s) => [Math.floor(s / 60) ? `${Math.floor(s / 60)}분` : '', s % 60 ? `${s % 60}초` : ''].filter(Boolean).join(' ')
const plain = (t) => t.replaceAll(' — ', ' · ').replaceAll('—', ' ').trim()
const num = (v) => Math.round(v * 10) / 10
const kg = (unit, w) => ({ kg_each: '덤벨 한 손 ', kg_one: '덤벨 1개 ' }[unit] || '') + num(w) + 'kg'
const row = (b, n, of, f) => ({ key: `${b.key}#${n}`, block: b.key, n, of, kind: 'check', title: '', amount: '', rest_sec: 0, work_sec: null, chain: false, weight: null, unit: null, increment: null, reps: null, distance: null, level: null, heart: null, hard: false, cue: b.cue || '', ...f })
const times = (n, f) => Array.from({ length: n }, (_, i) => f(i + 1))

function rowsOf(w, state = {}) {
  const out = []
  for (const b of w.blocks) {
    if (b.type === 'lift') {
      const weight = state.weights?.[b.key]?.v ?? b.weight
      out.push(...times(b.sets, (n) => row(b, n, b.sets, { kind: 'set', title: plain(b.name), amount: `${kg(b.unit, weight)} × ${b.reps}회`, rest_sec: b.rest_sec, weight: num(weight), unit: b.unit, increment: b.increment, reps: b.reps })))
    } else if (b.type === 'bodyweight') out.push(...times(b.sets, (n) => row(b, n, b.sets, { kind: 'set', title: plain(b.name), amount: `${b.reps}회`, rest_sec: b.rest_sec, reps: b.reps })))
    else if (b.type === 'timed') out.push(...times(b.sets, (n) => row(b, n, b.sets, { kind: 'timed', title: plain(b.name), amount: `${b.seconds}초`, rest_sec: b.rest_sec, work_sec: b.seconds })))
    else if (b.type === 'cardio') out.push(...b.phases.map((p, i) => row(b, i + 1, b.phases.length, { kind: 'phase', title: b.phases.length === 1 ? plain(b.name) : plain(p.label), amount: (p.level ? `레벨 ${p.level} · ` : '') + clock(p.seconds), work_sec: p.seconds, chain: i + 1 < b.phases.length, level: p.level ?? null, heart: p.heart ?? null, hard: !!p.hard })))
    else if (b.type === 'swim') out.push(...times(b.reps, (n) => row(b, n, b.reps, { kind: 'swim', title: plain(b.name) + (b.distance ? ` ${b.distance}m` : ''), amount: b.distance ? '' : b.detail, rest_sec: b.reps > 1 ? b.rest_sec : 0, distance: b.distance || null })))
    else out.push(row(b, 1, 1, { kind: 'check', title: plain(b.name), amount: b.detail || '' }))
  }
  const extra = Object.entries(state.extra || {}).filter(([, e]) => !e.off).sort((a, b) => a[1].at - b[1].at)
  for (const [id, e] of extra) out.push(...times(e.sets, (n) => row({ key: id, cue: '' }, n, e.sets, { kind: 'extra', title: e.title, amount: e.work_sec ? clock(e.work_sec) : '', rest_sec: e.rest_sec, work_sec: e.work_sec || null })))
  return out
}

const COUNT = { 한: 1, 두: 2, 세: 3, 네: 4, 다섯: 5, 여섯: 6, 일곱: 7, 여덟: 8, 아홉: 9, 열: 10 }
function parseLine(line) {
  line = line.replace(/\s+/gu, ' ').trim()
  const T = '(?:(\\d{1,2})\\s*분)?\\s*(?:(\\d{1,3})\\s*초)?', W = Object.keys(COUNT).join('|')
  const P = '(?:휴식|쉬는\\s*시간|쉬기|쉬고|쉬었다가?|쉼)'
  let rest = 0, sets = null, work = null
  outer: for (const re of [new RegExp(`${T}\\s*(?:씩\\s*)?${P}(?:은|는|을|를|이다|으로|요)?`, 'gu'), new RegExp(`${P}(?:은|는|을|를)?\\s*${T}`, 'gu')]) {
    for (const m of line.matchAll(re)) { const s = (+m[1] || 0) * 60 + (+m[2] || 0); if (s > 0) { rest = Math.min(1800, s); line = line.replaceAll(m[0], ' '); break outer } }
  }
  const m = line.match(new RegExp(`(?:(\\d{1,2})|(${W}))\\s*(?:세트|셋트|셋|set)(?:씩|를|을|이다|요)?`, 'iu')) || line.match(/[x×*]\s*(\d{1,2})(?!\s*(?:kg|회|m|초|분))/iu) || line.match(new RegExp(`(?:(\\d{1,2})|(${W}))\\s*번(?:씩|을|이다|요)?`, 'u'))
  if (m) { sets = m[1] ? +m[1] : COUNT[m[2]]; line = line.replaceAll(m[0], ' ') }
  const w = line.match(/(?:(\d{1,2})\s*분)(?:\s*(\d{1,3})\s*초)?|(\d{1,3})\s*초/u)
  if (w) { const s = (+w[1] || 0) * 60 + (+w[2] || 0) + (+w[3] || 0); if (s > 0) { work = Math.min(7200, s); line = line.replaceAll(w[0], ' ') } }
  const title = line.replace(/\s*,\s*/gu, ' ').replace(/\s+/gu, ' ').replace(/^[\s,.·/\-—]+|[\s,.·/\-—]+$/gu, '')
  return title ? { title: title.slice(0, 60), sets: Math.max(1, Math.min(20, sets ?? 1)), rest_sec: rest, work_sec: work } : null
}

const blank = () => ({ checks: {}, weights: {}, extra: {} })
const live = (date, slot, make) => { const k = `${date}/${slot}`; if (!S.lives[k] && make) S.lives[k] = { date, slot, rev: 0, finished: false, state: blank(), plan: current() }; return S.lives[k] }
const planOf = (l, slot) => (WORKOUTS[l?.plan]?.slot === slot ? WORKOUTS[l.plan] : workoutBySlot(slot))
function merge(l, inc) {
  const limit = now()
  let changed = false
  for (const g of ['checks', 'weights', 'extra']) for (const [k, v] of Object.entries(inc?.[g] || {})) {
    const at = Math.max(0, Math.min(limit, Math.trunc(v.at || 0)))
    if (!(k in l.state[g]) || at > l.state[g][k].at) { l.state[g][k] = { ...v, at }; changed = true }
  }
  for (const f of ['rating', 'comment']) if (inc?.[f] && (!l.state[f] || inc[f].at > l.state[f].at)) { l.state[f] = inc[f]; changed = true }
  if (changed) l.rev++
}
const workoutBySlot = (slot) => { const cur = WORKOUTS[current()]; if (cur && cur.slot === slot) return cur; return Object.values(WORKOUTS).find((w) => w.slot === slot) }
const pulled = () => (S.pulledOn === today() ? S.pulled : null)
const current = () => pulled() || (S.sessions.some((s) => s.date === today()) ? null : (['rest', 'done', 'notstarted'].includes(S.scenario) ? null : S.scenario))
const nextKey = () => S.next || NEXT[pulled() || S.scenario] || 'swim'
const mark = () => (S.scenario === 'notstarted' ? null : createHash('sha1').update(JSON.stringify([today(), S.scenario, S.next, pulled(), S.sessions.length, Object.values(S.lives).map((l) => [l.date, l.slot, l.rev, l.finished])])).digest('hex').slice(0, 12))
const marked = (data) => (S.nomark || !mark() ? data : { ...data, fitness_mark: mark() })

function payload() {
  if (S.scenario === 'notstarted') return { setup_needed: true, defaults: {}, today: { setup_needed: true } }
  const d = today(), cur = current(), w = cur && WORKOUTS[cur], n = WORKOUTS[nextKey()], nd = addDay(d, S.scenario === 'rest' ? 1 : 2)
  const l = w && live(d, w.slot)
  const done = S.sessions.filter((s) => s.date === d).map(({ slot, title, rating_label, adjustments }) => ({ slot, title, rating_label, adjustments }))
  if (S.scenario === 'done' && !done.length) done.push({ slot: 'weekday_strength', title: '근력 A', rating_label: '딱 좋았다', adjustments: ['근력: 다 해냈어요 → 다음엔 횟수 2개씩 더', '유산소: 마지막 계단 20분 → 25분'] })
  const mode = w ? 'workout' : done.length ? 'done' : 'rest'
  return marked({ setup_needed: false, today: {
    date: d, label: label(d), mode,
    workout: w ? { slot: w.slot, title: w.title, rows: rowsOf(w, l?.state) } : null,
    preview: w ? null : { slot: n.slot, title: n.title, rows: rowsOf(n) },
    next: { date: nd, label: label(nd), slot: n.slot, title: n.title },
    live: l ? { date: l.date, slot: l.slot, rev: l.rev, finished: l.finished, state: l.state } : null,
    done, missed: [],
  } })
}
const livePayload = (d, slot) => { const l = live(d, slot); const w = planOf(l, slot); return { date: d, slot, rev: l?.rev || 0, finished: !!l?.finished, state: l?.state || blank(), rows: w ? rowsOf(w, l?.state) : [] } }

function api(method, url, body, auth) {
  const p = url.pathname.replace(/^\/api/, '')
  if (p === '/auth/watch/code') { S.code = 'K7M3QX'; S.linked = false; return [200, { code: S.code, expires_in: 600 }] }
  if (p === '/auth/watch/claim') {
    if (!S.linked) return [200, { status: S.code ? 'pending' : 'expired' }]
    S.tokens.push(`mock-token-${++S.made}`); S.linked = false; S.code = null
    return [200, { status: 'linked', token: S.tokens.at(-1) }]
  }
  if (!S.tokens.some((t) => auth === `Bearer ${t}`)) return [401, null, 'unauthenticated']
  if (p === '/schedules') return [200, [{ title: '팀 회의', color: 2, start_minute: 600, end_minute: 660, is_done: false, project_name: '홈페이지' }, { title: '원고 확인', color: 4, start_minute: null, end_minute: null, is_done: false }]]
  if (p === '/work/today') { const [code, data, said] = work.handle(method, body); return [code, code < 300 ? marked(data) : data, said] }
  if (p === '/work/today/texts') return work.texts(url.searchParams.getAll('ids[]').map(Number))
  if (p === '/fitness' && method === 'GET') return [200, payload()]
  if (S.scenario === 'notstarted') return [409, null, '체력훈련을 먼저 시작해 주세요.']
  if (p === '/fitness/live' && method === 'GET') return [200, livePayload(url.searchParams.get('date'), url.searchParams.get('slot'))]
  if (p === '/fitness/live' && method === 'POST') {
    if (!body.date || !body.slot || !body.state || Array.isArray(body.state)) return [422, null, 'state 가 필요합니다.']
    merge(live(body.date, body.slot, true), body.state); return [200, livePayload(body.date, body.slot)]
  }
  if (p === '/fitness/live/extra' && method === 'POST') {
    const items = String(body.text || '').split(/[\r\n]+/).map(parseLine).filter(Boolean)
    if (!items.length) return [422, null, '무엇을 할지 적어 주세요. 예) 자유형 25m 빠르게 3세트 30초 휴식']
    const extra = {}, at = now()
    items.forEach((it, i) => { extra['x_' + Math.random().toString(36).slice(2, 10).padEnd(8, '0')] = { ...it, off: false, at: at + i } })
    merge(live(body.date, body.slot, true), { extra }); return [200, { ...livePayload(body.date, body.slot), added: Object.keys(extra) }]
  }
  if (p === '/fitness/next' && method === 'POST') { S.pulled = nextKey(); S.pulledOn = today(); const w = WORKOUTS[S.pulled]; const k = `${today()}/${w.slot}`; if (S.lives[k]?.finished) delete S.lives[k]; return [200, payload()] }
  if (p === '/fitness/complete' && method === 'POST') {
    const d = body.date || today()
    let s = (body.client_id && S.sessions.find((x) => x.client_id === body.client_id)) || (live(d, body.slot)?.finished && S.sessions.findLast((x) => x.date === d && x.slot === body.slot))
    if (!s && d !== today() && S.sessions.some((x) => x.date === d)) return [422, null, '그날은 이미 완료 기록이 있어요.']
    if (!s) {
      const l = live(d, body.slot, true), w = planOf(l, body.slot)
      const rows = rowsOf(w, l.state), on = rows.filter((r) => l.state.checks[r.key]?.on)
      s = { id: S.sessions.length + 1, client_id: body.client_id, date: d, slot: body.slot, title: w.title, rating: body.rating ?? null, rating_label: { easy: '쉬웠다', ok: '딱 좋았다', hard: '힘들었다' }[body.rating] ?? null, done: on.length, total: rows.length, keys: on.map((r) => r.key), adjustments: ['레그프레스: 100kg → 105kg', '근력: 다 해냈어요 → 다음엔 횟수 2개씩 더', '유산소: 마지막 계단 20분 → 25분'] }
      S.sessions.push(s); l.finished = true; l.rev++; if (d === today()) S.pulled = null
    }
    const { id, slot, title, rating_label, adjustments } = s
    return [200, { ...payload(), completed: { id, slot, title, rating_label, adjustments } }]
  }
  return [404, null, 'not found']
}

http.createServer((req, res) => {
  const chunks = []
  req.on('data', (c) => chunks.push(c)).on('end', () => {
    const url = new URL(req.url, 'http://x'), text = Buffer.concat(chunks).toString()
    let body = {}; try { body = text ? JSON.parse(text) : {} } catch {}
    const send = (code, obj) => { const out = JSON.stringify(obj); res.writeHead(code, { 'content-type': 'application/json; charset=utf-8' }); res.end(out) }
    if (url.pathname === '/ctl') {
      if (body.reset !== undefined) { S = fresh(body.reset || 'strength'); log = [] }
      if (body.work) work.ctl(body.work)
      for (const k of ['scenario', 'fault', 'faultPath', 'faultCount', 'delay', 'linked', 'today', 'pulled', 'next', 'nomark']) if (k in body) S[k] = body[k]
      if (body.shift !== undefined) shift = Math.round(body.shift)
      if (body.pulled) S.pulledOn = today()
      if (body.live) merge(live(today(), body.live.slot, true), body.live.state)
      if (body.finish) api('POST', new URL('http://x/api/fitness/complete'), { from_live: true, client_id: 'phone', ...body.finish }, `Bearer ${S.tokens[0]}`)
      if (body.expire) S.code = null
      if (body.revoke) S.tokens = []
      return send(200, { scenario: S.scenario, fault: S.fault, delay: S.delay })
    }
    if (url.pathname === '/ctl/work') return send(200, work.state())
    if (url.pathname === '/ctl/state') return send(200, { ...S, today: today() })
    if (url.pathname === '/ctl/log') return send(200, log)
    const faulty = S.fault !== 'none' && (S.faultPath.endsWith('$') ? url.pathname.endsWith(S.faultPath.slice(0, -1)) : url.pathname.includes(S.faultPath))
    if (faulty && S.faultCount > 0 && --S.faultCount === 0) setTimeout(() => { S.fault = 'none' }, 0)
    let out
    if (faulty && S.fault === '500') out = [500, null, 'internal error']
    else if (faulty && S.fault === '401') out = [401, null, 'unauthenticated']
    else if (faulty && S.fault === '422') out = [422, null, '그날은 이미 완료 기록이 있어요.']
    else if (faulty && S.fault === 'refuse') { log.push({ t: Date.now(), m: req.method, p: url.pathname, fault: 'refuse' }); return req.socket.destroy() }
    else out = api(req.method, url, body, req.headers.authorization)
    const line = { t: Date.now(), m: req.method, p: url.pathname + url.search, code: out[0], body: text ? body : undefined, fault: faulty ? S.fault : undefined, ua: req.headers['user-agent'] }
    log.push(line); fs.appendFileSync(LOG, JSON.stringify(line) + '\n')
    const answer = () => {
      if (faulty && S.fault === 'lost') return req.socket.destroy()
      send(out[0], out[0] < 300 ? { success: true, data: out[1], message: '성공적으로 처리되었습니다.' } : { message: out[2], status_code: out[0] })
    }
    S.delay ? setTimeout(answer, S.delay) : answer()
  })
}).listen(PORT, '0.0.0.0', () => console.log(`mock on ${PORT}`))
