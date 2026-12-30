const MIN = 60000
const HOUR = 60 * MIN

const pad = (n) => String(n).padStart(2, '0')
const seoul = (ms) => new Date(ms + 9 * HOUR)
const dayOf = (ms) => seoul(ms - 5 * HOUR).toISOString().slice(0, 10)
const addDay = (d, n) => new Date(Date.parse(d + 'T00:00:00Z') + n * 24 * HOUR).toISOString().slice(0, 10)

const PROJECTS = [
  { id: 11, name: '꽃집 쇼핑몰', color: '#DB2777' },
  { id: 12, name: '동네 카페 앱', color: '#CA8A04' },
  { id: 13, name: '우리 회사 홈페이지', color: '#2563EB' },
  { id: 14, name: '수영 강습 예약 (겨울 특강반)', color: '#059669' },
  { id: 15, name: '어린이 수영 교실 예약 누리집 새로 만들기', color: '#9333EA', hidden: true },
]
const BODIES = {
  1: '# 만들 것\n- 신상품 세 가지의 상세페이지 시안\n- 첫 화면에는 사진을 크게\n가격은 아직 정하지 않았으니 비워 둡니다. 색은 가을 느낌이 나는 따뜻한 색으로 하고 글자는 지금보다 크게 해 주세요.\n시안이 나오면 사장님께 먼저 보여 드리기',
  4: '# 고를 사진\n- 여름 사진은 빼고 밝은 사진 위주로 고르기\n- 가로 사진 세 장, 세로 사진 두 장\n☑ 지난달 사진 모으기\n☐ 대표 사진 먼저 정하기\n1. 첫 화면\n2. 소개 화면\n3. 오시는 길\n순서를 정한 뒤 담당자에게 넘깁니다. 사진마다 설명을 한 줄씩 적어 주세요. 설명은 스무 글자를 넘지 않게 합니다. 사람 얼굴이 크게 나온 사진은 허락을 받은 것만 씁니다. 흐린 사진은 쓰지 않고 새로 찍습니다. 새로 찍을 때는 오전에 찍습니다.\n참고 링크(example.com)\n[사진]\n여기가 본문의 마지막 줄',
  5: '회원가입 화면에서 번호를 넣으면 멈춥니다.',
  21: '월요일과 수요일 시간표를 서로 바꾸기',
}
const LOOSE = 1000000000
const REPORT = '첫 화면 사진 세 장을 새로 넣고 글자 크기를 키웠습니다. 휴대폰 세 종류에서 깨지지 않는 것을 확인했습니다.'

export function makeWork(now) {
  let S = null

  const item = (id, title, project, more = {}) => ({ id, title, project_id: project ?? null, date: dayOf(now()), until: null, start: null, end: null, position: id, note: null, issue: null, closed: false, done: null, ai: null, ...more })
  const ended = (minutes, more = {}) => ({ state: 'done', run: 900 + ++S.runs, from: null, until: now() - minutes * MIN, open: true, told: false, summary: REPORT, todo: [], ...more })
  const working = (minutes, state = 'work') => ({ state, run: 900 + ++S.runs, from: now() - minutes * MIN, until: null, open: false, told: false, summary: null, todo: [] })

  function reset(name = 'day') {
    const d = dayOf(now())
    S = { name, runs: 0, next: 300, items: [], others: [], keys: {}, orders: [], acted: now() - 3 * HOUR, said: null, old: false, rings: 3, look: null }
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
    if (name === 'others') {
      other({ issue: 701, title: '문의 답장 문구 다듬기', project: 13, minutes: 6 })
      other({ issue: 702, title: '예약 확인 문자가 두 번 가는 것 고치기', project: 14, minutes: 22, end: 'part', more: { summary: '원인은 찾았고 고치는 것은 허락을 받아야 합니다.', todo: ['고쳐도 되는지 알려 주기'] } })
      other({ issue: 703, title: '지난달 방문자 정리', project: null, minutes: 50 })
    }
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

  function other({ issue, title, project, minutes = 0, end = 'done', more = {} }) {
    S.others = S.others.filter((i) => i.issue !== issue)
    S.others.unshift(item(LOOSE + issue, title, project, { issue, position: 0, note: title + '을 부탁합니다.', ai: ended(minutes, { state: end, ...more }) }))
  }

  const project = (id) => PROJECTS.find((p) => p.id === id)
  const body = (i) => BODIES[i.id] ?? i.note ?? null
  const report = (i) => (i.ai?.open && i.ai.summary ? `# 요약\n${i.ai.summary}\n# 조치\n- 첫 화면 사진 바꿈\n- 글자 크기 키움\n# 확인 링크\n링크(example.com)\n여기가 보고의 마지막 줄` : null)
  const rev = (i) => [...`${body(i)}|${i.ai?.open ? i.ai.run : ''}`].reduce((h, c) => (h * 31 + c.codePointAt(0)) >>> 0, 7).toString(16)
  const plain = (text) => text?.replace(/^(# |- |☑ |☐ |\d\. )/gm, '').slice(0, 300) ?? null
  const start = (i) => (i.start != null && i.end > i.start ? i.start : 9999)
  const order = (a, b) => a.date.localeCompare(b.date) || start(a) - start(b) || a.position - b.position || a.id - b.id

  const shown = ({ done, ...i }) => ({ ...i, note: plain(body(i)), project: project(i.project_id)?.name ?? null, color: project(i.project_id)?.color ?? null, rev: rev(i) })
  const all = () => [...S.items, ...S.others]

  function board() {
    const d = dayOf(now())
    const open = S.items.filter((i) => !i.done && i.date <= addDay(d, 1)).sort(order)
    const busy = S.items.some((i) => !i.done && ['work', 'wait'].includes(i.ai?.state))
    return {
      day: d,
      now: now(),
      acted_at: S.acted,
      ...(S.old ? {} : { look: S.look ?? (busy ? 60 : 300), rings: S.rings, others: S.others.map(shown) }),
      items: open.map(shown),
      done: S.items.filter((i) => i.done).sort((a, b) => b.done - a.done).map((i) => ({ id: i.id, title: i.title, project: project(i.project_id)?.name ?? null, color: project(i.project_id)?.color ?? null, at: i.done, rev: rev(i) })),
      projects: PROJECTS.filter((p) => !p.hidden).map(({ id, name }) => ({ id, name })),
    }
  }

  function act(body) {
    const d = dayOf(now())
    if (S.keys[body.key]) return [200, { ...board(), said: null }]
    let said = null
    if (body.type === 'order' && S.others.some((i) => i.id === body.id)) {
      if (!body.text) return [422, null, '무엇을 시킬지 말해 주세요.']
      S.orders.push({ id: body.id, text: body.text })
      S.others = S.others.filter((i) => i.id !== body.id)
      S.keys[body.key] = 1
      S.acted = now()
      return [200, { ...board(), said: 'AI가 시작했어요' }]
    }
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
    if (cmd.other) other(cmd.other)
    for (const k of ['old', 'rings', 'look']) if (k in cmd) S[k] = cmd[k]
    return S
  }

  const texts = (ids) => [200, { texts: all().filter((i) => ids.includes(i.id)).map((i) => ({ id: i.id, rev: rev(i), body: body(i), report: report(i), report_at: report(i) ? i.ai.until : null, cut: false })) }]

  reset()
  return { reset, ctl, texts, state: () => S, handle: (method, body) => (method === 'GET' ? [200, board()] : act(body)) }
}
