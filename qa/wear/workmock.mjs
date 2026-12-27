const MIN = 60000
const HOUR = 60 * MIN

const pad = (n) => String(n).padStart(2, '0')
const seoul = (ms) => new Date(ms + 9 * HOUR)
const dayOf = (ms) => seoul(ms - 5 * HOUR).toISOString().slice(0, 10)
const addDay = (d, n) => new Date(Date.parse(d + 'T00:00:00Z') + n * 24 * HOUR).toISOString().slice(0, 10)

const PROJECTS = [
  { id: 11, name: '꽃집 쇼핑몰' },
  { id: 12, name: '동네 카페 앱' },
  { id: 13, name: '우리 회사 홈페이지' },
  { id: 14, name: '수영 강습 예약' },
]
const REPORT = '첫 화면 사진 세 장을 새로 넣고 글자 크기를 키웠습니다. 휴대폰 세 종류에서 깨지지 않는 것을 확인했습니다.'

export function makeWork(now) {
  let S = null

  const item = (id, title, project, more = {}) => ({ id, title, project_id: project ?? null, date: dayOf(now()), until: null, start: null, end: null, position: id, note: null, issue: null, closed: false, done: null, ai: null, ...more })
  const ended = (minutes, more = {}) => ({ state: 'done', run: 900 + ++S.runs, from: null, until: now() - minutes * MIN, open: true, told: false, summary: REPORT, todo: [], ...more })
  const working = (minutes, state = 'work') => ({ state, run: 900 + ++S.runs, from: now() - minutes * MIN, until: null, open: false, told: false, summary: null, todo: [] })

  function reset(name = 'day') {
    const d = dayOf(now())
    S = { name, runs: 0, next: 300, items: [], keys: {}, orders: [], acted: now() - 3 * HOUR, said: null }
    if (name === 'empty') return
    if (name === 'one') {
      S.items = [item(1, '택배 보내기', 13)]
      return
    }
    S.items = [
      item(1, '가을 신상품 상세페이지 시안 만들기', 11, { issue: 501 }),
      item(2, '소개 영상 자막 고치기', 12, { issue: 502 }),
      item(3, '세금계산서 두 장 발행', null),
      item(4, '홈페이지 첫 화면에 들어갈 사진을 고르고 순서를 정해서 담당자에게 넘기기', 13, { issue: 504, note: '여름 사진은 빼고 밝은 사진 위주로 고르기' }),
      item(5, '회원가입 화면 오류 고치기', 14, { issue: 505, ai: working(18) }),
      item(6, '팀 회의', 13, { start: 15 * 60, end: 16 * 60 }),
      item(21, '강습 시간표 바꾸기', 14, { date: addDay(d, -1), issue: 521 }),
      item(22, '사무실 정수기 필터 주문', null, { date: addDay(d, -3) }),
      item(31, '쿠폰 문자 문구 정하기', 11, { date: addDay(d, 1), issue: 531 }),
    ]
    if (name === 'soon') {
      const minute = seoul(now()).getUTCHours() * 60 + seoul(now()).getUTCMinutes() + 8
      Object.assign(S.items.find((i) => i.id === 6), { start: minute, end: minute + 60 })
    }
    if (name === 'states') {
      const by = Object.fromEntries(S.items.map((i) => [i.id, i]))
      by[1].ai = ended(12)
      by[2].ai = ended(40, { state: 'part', summary: '자막 12개 중 9개를 고쳤습니다. 나머지 3개는 원본 음성이 잘 안 들려 비워 뒀습니다.', todo: ['비워 둔 자막 3개의 뜻 알려 주기'] })
      by[4].ai = ended(95, { state: 'fail', summary: '너무 오래 걸려서 멈췄어요.' })
      by[5].ai = working(0, 'wait')
      by[21].ai = ended(150, { state: 'ask', summary: null, run: 990 })
      S.items.push(item(7, '예약 페이지 색 바꾸기', 12, { issue: 507, ai: { ...working(0, 'book'), run: null, from: now() + 5 * HOUR } }))
      S.items.push(item(8, '이벤트 배너 올리기', 11, { issue: 508, closed: true }))
      S.items.push(item(9, '로고 파일 정리', 12, { issue: 509, ai: { state: 'stuck', run: null, from: null, until: now() - 3 * MIN, open: true, told: false, summary: '개발기 서버가 등록되지 않았습니다. 프로젝트 설정에서 먼저 등록해 주세요.', todo: [] } }))
    }
  }

  const name = (id) => PROJECTS.find((p) => p.id === id)?.name ?? null
  const start = (i) => (i.start != null && i.end > i.start ? i.start : 9999)
  const order = (a, b) => a.date.localeCompare(b.date) || start(a) - start(b) || a.position - b.position || a.id - b.id

  function board() {
    const d = dayOf(now())
    const open = S.items.filter((i) => !i.done && i.date <= addDay(d, 1)).sort(order)
    return {
      day: d,
      now: now(),
      acted_at: S.acted,
      items: open.map(({ done, ...i }) => ({ ...i, project: name(i.project_id) })),
      done: S.items.filter((i) => i.done).sort((a, b) => b.done - a.done).map((i) => ({ id: i.id, title: i.title, project: name(i.project_id), at: i.done })),
      projects: PROJECTS,
    }
  }

  function act(body) {
    const d = dayOf(now())
    if (S.keys[body.key]) return [200, { ...board(), said: null }]
    let said = null
    const it = S.items.find((i) => i.id === body.id)
    if (body.type !== 'add' && !it) return [404, null, '지워졌거나 다른 사람에게 넘긴 일이에요.']
    if (body.type === 'done') it.done = body.at
    else if (body.type === 'undo') it.done = null
    else if (body.type === 'place') {
      const row = S.items.filter((i) => i !== it && !i.done && i.date === body.date).sort(order)
      it.date = body.date
      body.first ? row.unshift(it) : row.push(it)
      row.forEach((i, n) => { i.position = n })
    } else if (body.type === 'order') {
      if (it.issue && !body.text) return [422, null, '무엇을 시킬지 말해 주세요.']
      if (!it.issue) {
        it.project_id = it.project_id ?? body.project_id ?? null
        if (!it.project_id) return [422, null, '어느 프로젝트 일인지 골라 주세요.']
        it.issue = 600 + it.id
      }
      S.orders.push({ id: it.id, text: body.text ?? null })
      if (['work', 'wait'].includes(it.ai?.state)) said = '지금 하는 일이 끝나면 이어서 해요'
      else { it.ai = working(0, 'wait'); said = 'AI가 시작했어요' }
    } else if (body.type === 'add') {
      if (!body.text) return [422, null, '무엇을 할지 말해 주세요.']
      const row = S.items.filter((i) => !i.done && i.date === (body.date ?? d))
      S.items.push(item(++S.next, body.text, null, { date: body.date ?? d, position: Math.max(0, ...row.map((i) => i.position)) + 1 }))
    } else return [422, null, 'type']
    S.keys[body.key] = 1
    S.acted = now()
    return [200, { ...board(), said }]
  }

  function ctl(cmd) {
    if (cmd.reset) reset(cmd.reset)
    const it = S.items.find((i) => i.id === cmd.id)
    if (cmd.begin && it) it.ai = working(cmd.minutes ?? 0)
    if (cmd.end && it) it.ai = ended(cmd.minutes ?? 0, { state: cmd.end, ...(cmd.more ?? {}) })
    if (cmd.set && it) Object.assign(it, cmd.set)
    if (cmd.drop) S.items = S.items.filter((i) => i.id !== cmd.drop)
    if (cmd.acted) S.acted = now() - cmd.acted * MIN
    return S
  }

  reset()
  return { reset, ctl, state: () => S, handle: (method, body) => (method === 'GET' ? [200, board()] : act(body)) }
}
