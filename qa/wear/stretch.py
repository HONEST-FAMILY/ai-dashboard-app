from lib import *

ACTS = PKG + "/com.honestfamily.dashboard.wear.StretchActivity"
STILE = PKG + "/com.honestfamily.dashboard.wear.stretch.StretchTile"
PART = sys.argv[1] if len(sys.argv) > 1 else "a1"
P = PART[0]
SCALE = {"a": 1.0, "b": 1.24}.get(P, 1.0)
HERE = os.path.dirname(os.path.abspath(__file__))
PLAN = json.load(open(HERE + "/../../wear/src/main/assets/stretch/plan.json"))["courses"]
LEAD = 5000


def cues(key):
    at, out = LEAD, []
    for i, m in enumerate(next(c for c in PLAN if c["key"] == key)["moves"]):
        out.append((at, i, -1, m["clip"]))
        out += [(at + b["at"], i, n, b["clip"]) for n, b in enumerate(m["beats"])]
        at += m["ms"]
    return out + [(at, i + 1, -1, None)]


def open_stretch(extra=""):
    return shell(f"am start -W -n {ACTS} {extra}")


def begin(options=None, extra="", wait=2.5):
    if flying:
        flight(False)
    stop()
    shell(f"pm clear {PKG}")
    if api() >= 33:
        shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    if options:
        put_file("shared_prefs/hf_stretch.xml", xml_prefs(options))
    clear_logs()
    open_stretch(extra)
    time.sleep(wait)


def seen_marks():
    out = []
    for line in shell("logcat -d -v epoch -s Stretch:*").splitlines():
        m = re.search(r"mark=(\d+)\.(-?\d+) clip=(\S+) at=(\d+) late=(-?\d+)ms", line)
        if m:
            out.append({"when": float(line.split()[0]), "move": int(m[1]), "beat": int(m[2]), "clip": None if m[3] == "null" else m[3], "at": int(m[4]), "late": int(m[5])})
    return out


def marked(move, seconds, beat=-1):
    return until(lambda: next((m for m in reversed(seen_marks()) if m["move"] == move and m["beat"] == beat), None), seconds, 0.4)


def keeper():
    raw = shell(f"dumpsys activity services {PKG}", 40)
    part = raw[raw.find("StretchService"):] if "StretchService" in raw else ""
    return {"up": bool(part), "front": "isForeground=true" in part, "type": (re.search(r"types=(?:0x)?(\w+)", part) or [0, ""])[1]}


def mine():
    return [n for n in notices() if n["channel"] == "stretch_run"]


def button(text):
    n = scroll_to(text)
    if n:
        poke(*middle(n))
        time.sleep(1)
    return bool(n)


KNOBS = {"back": (41, 98), "toggle": (96, 98), "next": (151, 98), "stop": (96, 154)}


def control(name):
    if not any("멈춤" in t for t in texts()):
        until(lambda: not find("끝내기"), 12, 0.2)
        tap(96, 60)
        time.sleep(0.4)
    at = now()
    tap(*KNOBS[name])
    return at


def jumped(name):
    was = m = None
    for _ in range(3):
        at = control(name)
        m = until(lambda: next((m for m in seen_marks() if m["when"] > at - 0.1), None), 3, 0.15)
        was = next((o for o in reversed(seen_marks()) if m and o["when"] < m["when"]), None)
        if m and was and abs((m["when"] - was["when"]) - (m["at"] - was["at"]) / 1000) > 0.25:
            return was, m
    return was, None


def where(plan):
    m = next(m for m in reversed(seen_marks()) if m["beat"] < 0)
    return m["move"], m["when"] + (plan[m["move"]]["ms"] / 1000 if m["move"] < len(plan) else 99) - now()


def go_to(plan, move):
    shown = 0
    for _ in range(140):
        at, left = where(plan)
        if at >= move:
            break
        if left < 2.5:
            time.sleep(max(0, left) + 0.3)
        elif now() - shown > 3.2:
            until(lambda: not find("끝내기"), 12, 0.2)
            tap(96, 60)
            time.sleep(0.3)
            shown = now()
        else:
            tap(*KNOBS["next"])
            shown = now()
            until(lambda: where(plan)[0] > at, 2.5, 0.15)
    if now() - shown < 4:
        tap(96, 60)
    return where(plan)[0]


def home_page():
    begin()
    shot(P + "01_home")
    seen = texts()
    check(P + "첫 화면에 10분과 5분", all(t in seen for t in ("스트레칭", "10분", "5분", "영상 순서 그대로", "가볍게 몸 풀기")), seen)
    for i in range(3):
        swipe(96, 140, 96, 70, 400)
        time.sleep(0.8)
        shot(P + f"02_home_{i + 1}")
    button("10분 동작 순서")
    shot(P + "03_moves")
    out, last = [], None
    for i in range(34):
        now_ = texts()
        if now_ == last:
            break
        last = now_
        out += [t for t in now_ if t not in out]
        if i in (1, 4, 9):
            shot(P + f"03_moves_{i}")
        swipe(96, 150, 96, 50, 350)
        time.sleep(0.6)
    names = {m["name"] + (", " + m["side"] if m["side"] else "") for m in PLAN[0]["moves"]}
    check(P + "동작 순서에 모든 동작", all(n in out for n in names), sorted(n for n in names if n not in out))
    check(P + "맨 아래에 시작 단추", any("10분 시작" in t for t in last or []), last)
    shot(P + "03_moves_end")
    back_swipe()
    check(P + "뒤로 밀면 첫 화면", find("5분 동작 순서"), [top(), texts()])
    button("설정")
    shot(P + "04_options")
    check(P + "설정에 말로 안내와 진동", find("말로 안내") and find("진동"), texts())
    back_swipe()
    to_top()


def numbers():
    return [t for t in texts() if "남은" in t or t.isdigit()]


def flow():
    clear_logs()
    n = find("5분", False)
    began = now()
    poke(*middle(n))
    time.sleep(0.8)
    shot(P + "05_ready")
    seen = texts()
    check(P + "누르면 준비 화면", any("곧 시작해요" in t for t in seen) and any("손발 털기" in t for t in seen), seen)
    m = marked(0, 12)
    check(P + "5초 뒤 첫 동작", m and m["late"] < 200 and 4.6 < m["when"] - began < 6.5, [m, round(m["when"] - began, 2) if m else None])
    time.sleep(0.5)
    shot(P + "06_first")
    seen = texts()
    check(P + "동작 이름과 다음 동작과 남은 시간", any("손발 털기" in t for t in seen) and any("다음 어깨 돌리기" in t for t in seen) and any("남은 시간" in t for t in seen), seen)
    s = keeper()
    check(P + "뒤에서도 도는 서비스", s["up"] and s["front"], s)
    check(P + "진행 알림 하나", len(mine()) == 1, mine())
    tap(96, 60)
    time.sleep(0.7)
    shot(P + "07_controls")
    seen = [label(n) for n in nodes() if label(n)]
    check(P + "화면을 누르면 이전, 멈추기, 다음, 끝내기", all(any(w in t for t in seen) for w in ("이전 동작", "멈추기", "다음 동작", "끝내기")), seen)
    was, m = jumped("next")
    check(P + "다음을 누르면 바로 다음 동작 안내", m and m["move"] == was["move"] + 1 and m["beat"] == -1 and m["late"] < 300, [was, m, seen_marks()[-3:]])
    a = numbers()
    time.sleep(1.2)
    b = numbers()
    check(P + "넘긴 뒤에도 남은 시간이 줄어듦", a and b and a != b, [a, b])
    was, m = jumped("back")
    check(P + "이전을 누르면 이 동작 처음이나 앞 동작", m and m["move"] in (was["move"], was["move"] - 1) and m["beat"] == -1, [was, m, seen_marks()[-3:]])
    control("toggle")
    time.sleep(0.8)
    shot(P + "08_held")
    held = seen_marks()[-1]["move"]
    was = texts()
    n = len(seen_marks())
    time.sleep(8)
    now_ = texts()
    check(P + "멈추면 멈춘 채로 있음", any("멈춤" in t for t in now_) and len(seen_marks()) == n and [t for t in was if "남은" in t] == [t for t in now_ if "남은" in t], [was, now_])
    check(P + "멈춘 동안 배터리를 안 씀", not locks(), locks())
    a = numbers()
    tap(*KNOBS["toggle"])
    m = marked(held + 1, 24)
    check(P + "이어서 하면 남은 만큼만 하고 다음 동작", m and m["late"] < 200, [a, m])
    time.sleep(5)
    check(P + "단추는 저절로 사라짐", not find("끝내기"), texts())
    go_to(PLAN[1]["moves"], 5)
    time.sleep(6.2)
    shot(P + "09_twist")
    seen = texts()
    check(P + "트위스트 방향이 바뀌어 보임", any("트위스트" in t for t in seen) and any("쪽" in t for t in seen), seen)
    back_swipe()
    time.sleep(1.5)
    left = top()
    m = marked(5, 12, 2)
    check(P + "화면을 나가도 안내는 이어짐", left != "StretchActivity" and m and m["late"] < 200, [left, m])
    open_stretch()
    time.sleep(1.5)
    seen = texts()
    check(P + "다시 열면 하던 화면", any("남은 시간" in t for t in seen) and any(PLAN[1]["moves"][seen_marks()[-1]["move"]]["name"] in t for t in seen), seen)
    control("stop")
    time.sleep(1.5)
    check(P + "끝내면 첫 화면", find("10분") and find("5분"), texts())
    time.sleep(7)
    check(P + "끝내면 알림도 서비스도 사라짐", not mine() and not keeper()["up"] and not locks(), [mine(), keeper(), locks()])


def shapes():
    key = "full"
    begin(extra="--es course full")
    plan = PLAN[0]["moves"]
    want = {5: 7, 7: 11, 8: 1, 10: 1, 11: 1, 12: 1, 13: 8, 19: 6, 20: 13, 23: 1, 29: 1, 33: 1, 34: 7, 37: 6}
    marked(0, 12)
    for move, wait in want.items():
        go_to(plan, move)
        time.sleep(max(0.4, wait - 0.6))
        shot(P + f"10_{move:02d}")
        last = seen_marks()[-1]
        check(P + f"{plan[move]['name']} 화면", last["move"] == move, last)
        if move == 19:
            until(lambda: not find("끝내기"), 12, 0.2)
            tap(96, 60)
            time.sleep(0.6)
            shot(P + "11_controls")
            tap(*KNOBS["toggle"])
            time.sleep(0.6)
            shot(P + "11_held")
            tap(*KNOBS["toggle"])
    go_to(plan, 38)
    time.sleep(1.5)
    shot(P + "12_over")
    check(P + "마지막 동작에서 넘기면 끝나고 인사", any("수고하셨어요" in t for t in texts()), [seen_marks()[-2:], texts()])
    time.sleep(6)
    check(P + "그 뒤에 아무것도 안 남음", not mine() and not keeper()["up"] and not locks(), [mine(), keeper(), locks()])


def whole(key, name, dark, record):
    want = cues(key)
    dream(dark)
    volume(9)
    for _ in range(4):
        rec = Recorder(720) if record else None
        begin(extra=f"--es course {key}", wait=0)
        first = marked(0, 15)
        time.sleep(1.5)
        if not rec or any(np.abs(np.frombuffer(raw[: len(raw) // 2 * 2], dtype=np.int16)).max(initial=0) > 400 for _, raw in list(rec.parts)):
            break
        info("가상 워치 소리 장치가 멎어 다시", rec.stop() is None)
        stop()
        time.sleep(8)
    check(name + " 바로 시작", first, seen_marks())
    start = first["when"] - first["at"] / 1000
    time.sleep(1.5)
    sleep_key()
    time.sleep(3)
    info("화면을 끈 뒤", awake())
    if dark:
        shot(name + "_dim")
    lit = until(lambda: awake() == "Awake", 20, 0.4)
    check(name + " 다음 동작에서 화면이 켜짐", lit, awake())
    shot(name + "_lit")
    got, last = [], start + want[-1][0] / 1000
    while now() < last + 1 and len(got) < len(want):
        for m in seen_marks():
            if m["at"] not in [g["at"] for g in got]:
                got.append(m)
        time.sleep(min(10, max(0.5, last - now())))
    until(lambda: any(m["at"] == want[-1][0] for m in seen_marks()), 15, 0.5)
    for m in seen_marks():
        if m["at"] not in [g["at"] for g in got]:
            got.append(m)
    time.sleep(1.5)
    shot(name + "_over")
    check(name + " 끝나면 화면이 켜지고 인사", awake() == "Awake" and any("수고하셨어요" in t for t in texts()), [awake(), texts()])
    got.sort(key=lambda m: m["at"])
    check(name + " 모든 안내가 빠짐없이 차례대로", [(m["at"], m["move"], m["beat"], m["clip"]) for m in got] == want, [len(got), len(want), [w for w in want if w[0] not in [m["at"] for m in got]][:5]])
    late = sorted(m["late"] for m in got)
    check(name + " 안내가 늦지 않음", late and late[-1] <= 150, f"가운데 {late[len(late) // 2]}ms, 가장 늦은 것 {late[-1]}ms" if late else "")
    drift = [round(m["when"] - start - m["at"] / 1000, 2) for m in got]
    check(name + " 끝까지 시계와 어긋나지 않음", drift and max(map(abs, drift)) <= 0.3, [min(drift), max(drift)])
    info(name + " 처음부터 끝까지", round(got[-1]["when"] - got[0]["when"], 2))
    if rec:
        time.sleep(4)
        x = rec.stop(name)
        hear(name, rec, x, got)
    time.sleep(8)
    check(name + " 끝나면 아무것도 안 남음", not mine() and not keeper()["up"] and not locks(), [mine(), keeper(), locks()])
    press("닫기")
    time.sleep(1)
    check(name + " 닫으면 첫 화면", find("10분"), texts())
    dream(False)


def loud(x):
    n = int(RATE * 0.05)
    level = np.sqrt(np.mean(x[: len(x) // n * n].reshape(-1, n) ** 2, axis=1))
    return level, max(60.0, float(np.max(level, initial=0)) * 0.02)


def spoken(rec, x, when, within=2.0):
    level, floor = loud(x)
    a = int((when - (now() - time.time()) - rec.first) / 0.05)
    on = np.where(level[max(0, a): a + int(within / 0.05)] > floor)[0]
    return round(int(on[0]) * 0.05, 2) if len(on) >= 3 else None


def hear(name, rec, x, got):
    loudness, floor = loud(x)
    ahead = now() - time.time()
    hello = spoken(rec, x, got[0]["when"] - got[0]["at"] / 1000 + 0.5, 4.2)
    check(name + " 누르면 인사말부터 들림", hello is not None and hello < 1.2, hello)
    said, quiet, gaps = 0, [], []
    for m in got:
        a = int((m["when"] - ahead - rec.first) / 0.05)
        part = loudness[max(0, a - 2): a + 26]
        on = np.where(part > floor)[0]
        if len(on) >= 3:
            said += 1
            gaps.append(round((on[0] - 2) * 0.05, 2))
        else:
            quiet.append([m["move"], m["beat"], m["clip"]])
    check(name + " 안내마다 소리가 남", said == len(got), [said, len(got), quiet[:6]])
    info(name + " 안내 뒤 소리까지", [min(gaps), sorted(gaps)[len(gaps) // 2], max(gaps)] if gaps else None)
    info(name + " 소리 난 시간의 비율", round(float(np.mean(loudness > floor)), 3))


def light():
    whole("light", "l1", False, True)


def full():
    whole("full", "f1", True, False)


def pid():
    return shell(f"pidof {PKG}").strip()


def killed():
    begin(extra="--es course light")
    first = marked(0, 12)
    start = first["when"] - first["at"] / 1000
    home()
    time.sleep(2)
    a = pid()
    shell(f"run-as {PKG} kill -9 {a}")
    b = until(lambda: pid() not in ("", a) and pid(), 25, 0.4)
    check("갑자기 죽어도 다시 살아남", b, [a, b])
    m = marked(2, 40)
    off = m and round(m["when"] - start - m["at"] / 1000, 2)
    check("살아난 뒤에도 같은 때에 다음 동작", m and abs(off) <= 0.4, [m, off])
    stop()
    time.sleep(3)
    open_stretch()
    time.sleep(2)
    seen = texts()
    check("완전히 껐다 켜도 이어짐", any("남은 시간" in t for t in seen), seen)
    s = keeper()
    check("껐다 켜도 뒤에서 도는 서비스가 다시 붙음", s["up"] and s["front"], s)
    m = marked(3, 25)
    off = m and round(m["when"] - start - m["at"] / 1000, 2)
    check("껐다 켠 뒤에도 같은 때", m and abs(off) <= 0.4, [m, off])
    shot("20_after_kill")
    tap(96, 60)
    time.sleep(0.5)
    press("멈추기")
    time.sleep(1)
    stop()
    open_stretch()
    time.sleep(2)
    check("멈춘 채로 껐다 켜면 멈춘 그대로", any("멈춤" in t for t in texts()), texts())
    press("끝내기")
    time.sleep(1)


def quiet():
    volume(9)
    begin(options={"sound": False, "vibration": True})
    before = len(buzzes()[1])
    rec = Recorder()
    press("5분", False)
    marked(1, 25)
    time.sleep(1.5)
    x = rec.stop("q1_off")
    n = int(RATE * 0.05)
    peak = float(np.max(np.sqrt(np.mean(x[: len(x) // n * n].reshape(-1, n) ** 2, axis=1)))) if len(x) > n else 0
    check("말로 안내를 끄면 소리가 없음", peak < 60, round(peak))
    raw, rows = buzzes()
    check("그래도 진동은 옴", len(rows) > before, [before, len(rows), [r[1][:160] for r in rows[-2:]]])
    for _ in range(4):
        begin(options={"sound": True, "vibration": False})
        before = len(buzzes()[1])
        rec = Recorder()
        press("5분", False)
        marked(1, 25)
        time.sleep(1.5)
        x = rec.stop("q2_on")
        peak = float(np.max(np.sqrt(np.mean(x[: len(x) // n * n].reshape(-1, n) ** 2, axis=1)))) if len(x) > n else 0
        broken = shell("logcat -d | grep -c 'pcm_writei failed'").strip()
        if peak > 400 or broken in ("", "0"):
            break
        info("가상 워치 소리 장치가 멎어 다시", broken)
        stop()
        time.sleep(8)
    check("진동을 꺼도 말은 나옴", peak > 400, round(peak))
    check("진동을 끄면 진동이 없음", len(buzzes()[1]) == before, [before, len(buzzes()[1])])
    volume(0)
    time.sleep(2.5)
    shot("21_muted")
    info("소리 크기가 0일 때", [label(n) for n in nodes() if label(n)])
    check("소리가 0이면 표시가 나옴", find("시계 소리 크기가 0이에요"), texts())
    volume(9)


def rested():
    volume(9)
    for _ in range(4):
        begin(extra="--es course full")
        marked(0, 12)
        plan = PLAN[0]["moves"]
        go_to(plan, 20)
        control("toggle")
        time.sleep(11)
        rec = Recorder()
        time.sleep(1.5)
        on = control("toggle")
        time.sleep(3)
        control("toggle")
        time.sleep(11)
        was, m = jumped("next")
        time.sleep(3)
        x = rec.stop("r1_rested")
        broken = shell("logcat -d | grep -c 'pcm_writei failed'").strip()
        if broken in ("", "0"):
            break
        info("가상 워치 소리 장치가 멎어 다시", broken)
        stop()
        time.sleep(8)
    again, after = spoken(rec, x, on), m and spoken(rec, x, m["when"])
    check("한참 멈췄다가 이어서 하면 하던 동작을 다시 말해 줌", again is not None and again < 1.6, again)
    check("한참 멈췄다가 다음을 누르면 그 동작을 말해 줌", after is not None and after < 1.2, [after, was, m])
    stop()


def recents():
    begin()
    shell(f"am start -W -f 0x10100000 -n {ACTS} --es course light")
    time.sleep(3)
    check("최근 앱에서 다시 열면 저절로 시작하지 않음", find("10분") and not keeper()["up"], [texts(), keeper()])
    home()
    time.sleep(1)
    open_stretch("--es course light")
    check("타일에서처럼 열면 바로 시작", marked(0, 12), texts())
    stop()


def tile():
    begin()
    home()
    time.sleep(1)
    said = shell(f"am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component {STILE}")
    info("타일 넣기", said[-160:])
    time.sleep(3)
    shell("am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0")
    time.sleep(4)
    shot("22_tile")
    seen = texts()
    check("타일에 10분과 5분", any("10분" in t for t in seen) and any("5분" in t for t in seen), seen)
    n = find("5분")
    if n:
        poke(*middle(n))
    m = marked(0, 15)
    seen = texts()
    check("타일에서 누르면 바로 시작", m and top() == "StretchActivity", [m, top(), seen])
    home()
    time.sleep(1.5)
    shot("23_face")
    shell("am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0")
    time.sleep(4)
    shot("24_tile_running")
    info("하는 중 타일", texts())
    n = mine()
    check("알림에 지금 동작과 다음 동작", len(n) == 1 and n[0]["title"] and "다음" in n[0]["text"], n)
    stop()


def icons():
    home()
    time.sleep(1)
    found = shell(f"cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}")
    check("앱 목록에 세 가지", all(a in found for a in ("WatchActivity", "WorkoutActivity", "StretchActivity")), found)
    home()
    time.sleep(2)
    names = []
    for i in range(1, 6):
        seen = nodes()
        names += [label(n) for n in seen if label(n) in ("업무", "체력훈련", "스트레칭") and label(n) not in names]
        shot(f"25_launcher_{i}")
        if len(names) == 3:
            break
        swipe(96, 150, 96, 60, 400)
        time.sleep(1.2)
    info("앱 목록에서 본 이름", names)


def listen():
    volume(9)
    begin()
    button("설정")
    rec = Recorder()
    time.sleep(0.5)
    button("소리와 진동 확인")
    time.sleep(3)
    x = rec.stop("t1_try")
    n = int(RATE * 0.05)
    peak = float(np.max(np.sqrt(np.mean(x[: len(x) // n * n].reshape(-1, n) ** 2, axis=1)))) if len(x) > n else 0
    check("소리와 진동 확인을 누르면 들림", peak > 400, round(peak))
    button("말로 안내")
    time.sleep(0.5)
    check("끈 것이 저장됨", 'name="sound" value="false"' in read_file("shared_prefs/hf_stretch.xml"), read_file("shared_prefs/hf_stretch.xml")[-200:])
    button("말로 안내")


check("부팅", boot_wait(), shell("getprop ro.build.version.release") + " · " + " ".join(shell("wm size; wm density").split()))
info("설치", install())
shell(f"settings put system font_scale {SCALE}")
PARTS = {
    "a1": (home_page, flow),
    "b1": (home_page, flow),
    "a2": (shapes,),
    "b2": (shapes,),
    "a3": (light,),
    "a4": (full,),
    "a5": (killed, quiet, tile, icons, listen, recents),
    "a6": (rested,),
}
for part in PARTS[PART]:
    step(part, part not in (light, full))
finish()
