from lib import *


def listen(seconds_after, act, name):
    rec = Recorder()
    time.sleep(1.0)
    act()
    t = until(timer, 5, 0.1)
    if not t:
        rec.stop(name)
        return None, None, None
    wait = end_of(t) + seconds_after - time.time()
    time.sleep(max(0, wait))
    return rec, rec.stop(name), t


def seen_marks(since):
    return [(m[1], m[2]) for m in marks() if m[0] / 1.0 - gap >= since]


def front_beeps():
    fresh("tiny")
    clear_logs()
    began = time.time()
    x0 = {}

    def act():
        x0["n"] = find("레그프레스")
        press("레그프레스")

    rec, x, t = listen(2.5, act, "t01_front")
    check("체크하면 쉬는 시간이 저절로 시작", t and t["rest"] and t["span"] == 20000, t)
    judge("화면을 보고 있을 때 5초 전부터 소리", rec, x, end_of(t))
    info("앱이 스스로 잰 늦음(ms)", seen_marks(began))
    info("소리 자리", sounds(rec, x))
    shot("t02_after")
    raw = buzzes()
    open(OUT + "vibrator.txt", "w").write(raw)
    info("진동 기록", [l.strip()[:220] for l in raw.splitlines() if PKG in l][-9:])
    check("다시 목록", find("남은 1개"), texts())


def five_seconds():
    fresh("strength")
    press("레그프레스")
    time.sleep(1.2)
    t0 = timer()
    tap(145, 133)
    time.sleep(0.5)
    t1 = timer()
    tap(47, 133)
    time.sleep(0.5)
    tap(47, 133)
    time.sleep(0.5)
    t2 = timer()
    check("+5 단추", abs(t1["wallEnd"] - t0["wallEnd"] - 5000) < 60, t1["wallEnd"] - t0["wallEnd"])
    check("−5 단추 두 번", abs(t2["wallEnd"] - t1["wallEnd"] + 10000) < 60, t2["wallEnd"] - t1["wallEnd"])
    said = rotary(1)
    time.sleep(0.8)
    t3 = timer()
    check("테두리를 한 칸 돌리면 +5", abs(t3["wallEnd"] - t2["wallEnd"] - 5000) < 60, [t3["wallEnd"] - t2["wallEnd"], said])
    rotary(-1)
    time.sleep(0.8)
    rotary(-1)
    time.sleep(0.8)
    t4 = timer()
    check("반대로 두 칸 돌리면 −10", abs(t4["wallEnd"] - t3["wallEnd"] + 10000) < 60, t4["wallEnd"] - t3["wallEnd"])
    for _ in range(4):
        tap(145, 133)
    time.sleep(0.8)
    t5 = timer()
    check("빠르게 네 번 눌러도 +20", abs(t5["wallEnd"] - t4["wallEnd"] - 20000) < 60, t5["wallEnd"] - t4["wallEnd"])
    shot("t03_plus")
    press_undo = tap(96, 22)
    time.sleep(1)
    check("되돌리기", timer() is None and not checked() and find("남은 17개"), [timer(), checked(), texts()])


def add_at_the_end():
    fresh("tiny")
    began = time.time()
    rec = Recorder()
    time.sleep(0.8)
    press("레그프레스")
    t = until(timer, 5, 0.1)
    time.sleep(max(0, end_of(t) - 2.6 - time.time()))
    tap(145, 133)
    time.sleep(0.4)
    t2 = timer()
    time.sleep(max(0, end_of(t2) + 2.2 - time.time()))
    x = rec.stop("t04_add_late")
    short, long = sounds(rec, x)
    check("세는 중에 +5 하면 끝소리는 새로 끝날 때 한 번만", len(long) == 1 and abs(long[0][0] - end_of(t2)) < 0.3, [t2["wallEnd"] - t["wallEnd"], [round(a - end_of(t2), 2) for a, _ in long]])
    judge("+5 뒤에도 다시 5초부터 셈", rec, x, end_of(t2))


def screen_off():
    fresh("tiny")
    rec = Recorder()
    time.sleep(0.8)
    clear_logs()
    press("레그프레스")
    t = until(timer, 5, 0.1)
    time.sleep(0.8)
    sleep_key()
    time.sleep(2.5)
    state = awake()
    info("전원 붙잡기", locks())
    time.sleep(max(0, end_of(t) + 0.9 - time.time()))
    woke = awake()
    shot("t05_wake")
    time.sleep(1.6)
    x = rec.stop("t05_screen_off")
    check("화면을 껐을 때", state in ("Asleep", "Dozing"), state)
    judge("화면이 꺼져 있어도 제때 소리", rec, x, end_of(t))
    check("끝나면 화면이 켜짐", woke == "Awake", woke)
    info("앱이 스스로 잰 늦음(ms)", [(m[1], m[2]) for m in marks()])


def ambient():
    dream(True)
    fresh("tiny")
    rec = Recorder()
    time.sleep(0.8)
    press("레그프레스")
    t = until(timer, 5, 0.1)
    time.sleep(0.8)
    sleep_key()
    time.sleep(5)
    state = awake()
    shot("t06_ambient")
    time.sleep(max(0, end_of(t) + 0.9 - time.time()))
    woke = awake()
    shot("t07_ambient_end")
    time.sleep(1.6)
    x = rec.stop("t06_ambient")
    info("항상 켜기 화면일 때 상태", state)
    judge("어두운 화면(항상 켜기)에서도 제때 소리", rec, x, end_of(t))
    check("어두운 화면이 끝날 때 밝아짐", woke == "Awake", woke)
    dream(False)


def other_app():
    fresh("tiny")
    rec = Recorder()
    time.sleep(0.8)
    press("레그프레스")
    t = until(timer, 5, 0.1)
    time.sleep(0.8)
    home()
    time.sleep(2)
    shot("t08_face_chip")
    rows = notices()
    check("시계 화면으로 나가도 진행 알림이 있음", any(r["id"] == "2919" and "쉬는 중" in r["title"] for r in rows), rows)
    s = service()
    check("앞에서 도는 일꾼(건강 종류)", s["front"] and s["type"].endswith("100"), s)
    time.sleep(max(0, end_of(t) - 3.4 - time.time()))
    focus = shell("dumpsys audio | grep -A6 'Audio Focus stack'")
    info("소리 잠깐 빌리기", " ".join(l.strip() for l in focus.splitlines() if PKG in l)[:300])
    time.sleep(max(0, end_of(t) + 2.4 - time.time()))
    x = rec.stop("t08_home")
    judge("다른 화면을 보고 있어도 제때 소리", rec, x, end_of(t))
    shot("t09_go_notice")
    rows = notices()
    check("끝나면 '시작' 알림", any(r["id"] == "2920" and r["title"] == "시작" for r in rows), rows)
    front()
    time.sleep(1.5)
    check("돌아오면 '시작' 알림은 사라짐", not any(r["id"] == "2920" for r in notices()), notices())
    check("돌아오면 남은 줄이 맨 위", find("남은 1개"), texts())


def mini_bar():
    fresh("mid")
    press("레그프레스")
    time.sleep(1.2)
    t = timer()
    back_swipe()
    shot("t10_mini")
    check("밀어서 돌아가도 시간은 계속", timer() == t, [t, timer()])
    press("체스트프레스")
    time.sleep(1.2)
    t2 = timer()
    check("쉬는 중에 다른 줄을 체크하면 그 줄의 쉬는 시간", t2 and t2["key"].startswith("chest_press") and t2["span"] == 30000, t2)
    shot("t11_other_row")
    tap(96, 157)
    time.sleep(1)
    check("건너뛰기", timer() is None and find("남은 4개"), [timer(), texts()])


def chain():
    fresh("chain")
    rec = Recorder()
    time.sleep(0.8)
    clear_logs()
    press("강하게 1/2")
    t = until(timer, 5, 0.1)
    start = end_of(t) - 9
    time.sleep(2)
    shot("t12_hard")
    time.sleep(max(0, start + 9 + 2 - time.time()))
    t2 = timer()
    shot("t13_easy")
    time.sleep(max(0, start + 24 + 2.4 - time.time()))
    x = rec.stop("t12_chain")
    check("구간이 저절로 이어짐", t2 and t2["key"] == "interval#2" and not t2["rest"], t2)
    for name, at in (("첫 구간", 9), ("둘째 구간", 17), ("마지막 구간", 24)):
        judge(f"{name} 끝 소리", rec, x, start + at)
    check("세 구간이 저절로 체크됨", sorted(checked()) == ["interval#1", "interval#2", "interval#3"], checked())
    time.sleep(1.5)
    shot("t14_after_chain")
    check("구간이 끝나면 다음 줄", find("스트레칭"), texts())


def work_then_rest():
    fresh("quick")
    for _ in range(3):
        press("레그프레스")
        time.sleep(1.2)
        tap(96, 157)
        time.sleep(0.9)
    rec = Recorder()
    time.sleep(0.5)
    press("플랭크")
    t = until(timer, 5, 0.1)
    check("버티기는 누르면 시간이 시작됨", t and not t["rest"] and t["span"] == 8000 and t["key"] == "plank#1", t)
    a = end_of(t)
    time.sleep(max(0, a + 1.2 - time.time()))
    t2 = timer()
    check("다 버티면 저절로 체크되고 쉬는 시간", t2 and t2["rest"] and t2["span"] == 7000 and "plank#1" in checked(), [t2, checked()])
    time.sleep(max(0, a + 7 + 2.4 - time.time()))
    x = rec.stop("t15_plank")
    judge("버티기 끝 소리", rec, x, a)
    judge("그다음 쉬는 시간 끝 소리", rec, x, a + 7)


def quick_touch():
    fresh("mid")
    n = find("레그프레스")
    x, y = middle(n)
    dev = [l for l in shell("getevent -pl", 20).splitlines()]
    clear_logs()
    p = subprocess.Popen(["adb", "-s", SERIAL, "shell", "timeout 6 getevent -lt"], stdout=subprocess.PIPE, text=True)
    time.sleep(1.5)
    adb("emu", "event", "mouse", str(x), str(y), "0", "1")
    time.sleep(0.07)
    adb("emu", "event", "mouse", str(x), str(y), "0", "0")
    out = p.communicate(timeout=20)[0]
    ups = [float(m[1]) for m in re.finditer(r"\[\s*([\d.]+)\].*(?:BTN_TOUCH\s+UP|ABS_MT_TRACKING_ID\s+ffffffff)", out)]
    log = shell("logcat -d -s WorkoutRepo:*")
    m = re.search(r"up=(\d+) took=(\d+)ms", log)
    info("손가락 뗀 때와 체크된 때", [ups[:2], m and m[0], out[-200:] if not ups else ""])
    if ups and m:
        delay = int(m[1]) - ups[0] * 1000
        check("손을 떼고 0.1초 안에 체크됨", 0 <= delay <= 100, f"{delay:.0f}ms (그중 앱 처리 {m[2]}ms)")
    frames = shell(f"dumpsys gfxinfo {PKG} | grep -E 'Total frames|Janky frames|50th|90th|95th|99th'")
    info("그림 그리는 시간", " · ".join(l.strip() for l in frames.splitlines()))


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("시계 차이", round(gap, 3))
info("설치", install())
for part in (front_beeps, five_seconds, add_at_the_end, screen_off, ambient, other_app, mini_bar, chain, work_then_rest, quick_touch):
    step(part)
finish()
