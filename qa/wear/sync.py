from lib import *
import lib

WORK = PKG + "/com.honestfamily.dashboard.wear.WatchActivity"
RECEIVER = PKG + "/com.honestfamily.dashboard.wear.work.WorkReceiver"
PART = sys.argv[1] if len(sys.argv) > 1 else "a"
SCALE = 1.24 if PART.endswith("2") else 1.0
REST = "오늘은 쉬는 날이에요"
MISSED = "인터넷 없음 · 새로 못 받음"
PULL = "다음 운동 당겨서 하기"
AGAIN = "다시 받기"
HOW = "폰 블루투스나 와이파이 필요"
CONNECT = "폰 블루투스나 와이파이를 켜 주세요"
KEPT = "인터넷 없음 · 받아 둔 운동"


def gets(path, since=0.0):
    return [r["t"] / 1000 for r in mlog() if r["m"] == "GET" and r["p"].split("?")[0] == "/api" + path and r["t"] / 1000 > since]


def sent(path):
    return [r for r in mlog() if r["m"] == "POST" and r["p"].startswith("/api" + path)]


def look():
    return shell(f"run-as {PKG} am broadcast --user 0 -n {RECEIVER} -a com.honestfamily.dashboard.work.LOOK", 40)


def one_look(wait=12):
    since = time.time()
    look()
    until(lambda: gets("/work/today", since), wait, 0.5)
    time.sleep(2.5)
    return since


def wired():
    return re.search(r"\bCONNECTED\b", shell("dumpsys connectivity | grep -m1 'NetworkAgentInfo{'"))


def begin(gym="rest", more=None, work=True, workout=True, look_every=60):
    if lib.flying:
        flight(False)
        until(wired, 15, 0.5)
    wake_key()
    stop()
    shell(f"pm clear {PKG}")
    if api() >= 33:
        shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    ctl(reset=gym, fault="none", next="interval", **(more or {}), work={"reset": "day", "look": look_every})
    put_file("shared_prefs/hf_wear.xml", xml_prefs({"token": "mock-token-1"}))
    put_file("shared_prefs/hf_work.xml", xml_prefs({"asked": True}))
    put_file("shared_prefs/hf_workout.xml", xml_prefs({"notice_asked": True}))
    if workout:
        front()
        got = until(lambda: read_json("payload.json"), 45, 0.5)
        if not got:
            info("운동을 못 받은 채로 시작함", texts())
        time.sleep(1.5)
    if work:
        shell(f"am start -W -n {WORK}")
        time.sleep(3)
        home()
        time.sleep(1)


def away():
    home()
    gone = until(lambda: "state=STOPPED" in shell("dumpsys activity activities | grep -A60 'Hist .*WorkoutActivity' | grep -m1 ' state='"), 15, 0.4)
    if not gone:
        info("체력훈련이 아직 뒤로 안 감", shell("dumpsys activity activities | grep -A60 'Hist .*WorkoutActivity' | grep -m1 ' state='")[:160])
    return gone


def cut(word, wait=30):
    flight(True)
    front()
    began = time.time()
    got = until(lambda: find(word), wait, 0.4)
    took = round(time.time() - began, 1) if got else None
    check("인터넷이 없으면 안내가 곧바로 나옴", took and took < 7, took)
    time.sleep(1.2)
    return texts()


def whole(text):
    n = find(text)
    if not n:
        return None
    y1, y2 = [int(v) / size()[1] for v in re.findall(r"-?\d+", n["bounds"])[1::2]]
    return round(y1, 2), round(y2, 2)


def seen_on_disk():
    p = read_json("payload.json") or {}
    today = (p.get("data") or {}).get("today") or {}
    return today.get("mode"), ((today.get("workout") or {}).get("title"))


def tile_texts(name):
    shell("am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0")
    time.sleep(4)
    shot(name)
    seen = texts()
    home()
    time.sleep(1)
    return seen


def dark():
    begin(look_every=20)
    front()
    time.sleep(1.5)
    seen = texts()
    check("처음에는 쉬는 날, 다음 운동은 심폐 인터벌", REST in seen and "심폐 인터벌" in seen, seen)
    shot("s01_rest")
    home()
    said = shell(f"am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component {TILE}")
    info("타일 넣기", said[-120:])
    time.sleep(3)
    before = tile_texts("s02_tile_rest")
    check("타일도 쉬는 날", any("쉬는 날" in t for t in before), before)
    sleep_key()
    time.sleep(2)
    since = time.time()
    until(lambda: gets("/work/today", since), 130, 2)
    time.sleep(4)
    check("운동이 그대로면 업무만 보고 체력훈련은 다시 받지 않음", gets("/work/today", since) and not gets("/fitness", since), [len(gets("/work/today", since)), len(gets("/fitness", since))])
    changed = time.time()
    ctl(scenario="swim")
    got = until(lambda: gets("/fitness", changed), 150, 1)
    took = round(time.time() - changed)
    check("화면이 꺼져 있고 앱을 안 열어도 바뀐 운동을 1분 남짓 안에 받음", got and took <= 80, [took, awake()])
    time.sleep(3)
    check("받은 것이 워치에 저장됨", seen_on_disk() == ("workout", "수영"), seen_on_disk())
    check("한 번만 받음", len(gets("/fitness", changed)) == 1, len(gets("/fitness", changed)))
    info("비행기 모드", flight(True))
    wake_key()
    time.sleep(1.5)
    after = tile_texts("s03_tile_swim")
    check("타일도 저절로 수영으로 바뀜", any("수영" in t for t in after) and any("남은 25개" in t for t in after), after)
    calls = len(mlog())
    front()
    time.sleep(3)
    seen = texts()
    shot("s04_swim_no_internet")
    check("그 뒤 인터넷이 끊겨도 수영 목록이 열림", any("남은 25개" in t for t in seen) and len(mlog()) == calls, seen)
    flight(False)


def came_back():
    begin()
    flight(True)
    ctl(scenario="swim")
    look()
    time.sleep(9)
    front()
    time.sleep(3)
    check("바깥에서 바뀌면 인터넷이 없는 동안은 쉬는 날 그대로", REST in texts() and seen_on_disk()[0] == "rest", [seen_on_disk(), texts()])
    home()
    time.sleep(2)
    since = time.time()
    flight(False)
    got = until(lambda: gets("/fitness", since), 120, 1)
    took = round(time.time() - since)
    time.sleep(2)
    check("다시 이어지면 앱을 안 열어도 저절로 받음", got and seen_on_disk() == ("workout", "수영"), [took, seen_on_disk()])
    front()
    time.sleep(2)
    check("열면 바로 수영", find("남은 25개"), texts())


def never_opened():
    begin(look_every=20)
    flight(True)
    ctl(scenario="swim")
    look()
    time.sleep(12)
    check("체력훈련을 연 적이 없어도 바깥에서는 그대로", seen_on_disk()[0] == "rest", seen_on_disk())
    since = time.time()
    flight(False)
    got = until(lambda: gets("/fitness", since), 150, 1)
    time.sleep(2)
    check("집에 와서 인터넷이 이어지면 안 열어도 저절로 받음", got and seen_on_disk() == ("workout", "수영"), [round(got[0] - since) if got else None, seen_on_disk()])


def rest_page():
    begin(work=False)
    away()
    seen = cut(MISSED)
    shot("s10_rest_offline")
    check("쉬는 날 화면에 새로 못 받았다고 알려 줌", REST in seen and MISSED in seen, seen)
    spot = whole(REST)
    check("안내가 나와도 제목이 시계에 안 가리고 제자리", spot and spot[0] >= 0.12, [spot, whole(MISSED), whole("심폐 인터벌")])
    if size()[1] > 384 and SCALE == 1:
        check("안내가 있어도 당겨서 하기가 첫 화면에 보임", PULL in seen and whole(PULL)[1] < 0.9, whole(PULL))
    n = scroll_to(PULL)
    shot("s11_rest_offline_down")
    check("내리면 당겨서 하기가 있음", n, texts())
    n = bottom(AGAIN)
    shot("s12_rest_offline_end")
    check("맨 아래에 다시 받기와 방법", n and HOW in texts(), texts())
    press(AGAIN)
    shot("s12_trying")
    time.sleep(2.5)
    check("눌러도 안 되면 그대로 남음", find(AGAIN), texts())
    to_top()
    check("다시 올리면 제목과 안내", find(REST) and find(MISSED), texts())
    ctl(scenario="swim")
    since = time.time()
    flight(False)
    got = until(lambda: find("남은 25개"), 45, 0.5)
    took = round(time.time() - since)
    shot("s13_rest_to_swim")
    check("보고 있는 채로 인터넷이 되면 손대지 않아도 수영으로 바뀜", got, [took, texts()])
    check("안내도 사라짐", not find("인터넷 없음") and not find(MISSED), texts())


def stay_put():
    begin(work=False)
    away()
    ctl(fault="lost", faultPath="fitness", delay=7000)
    front()
    n = scroll_to(PULL)
    spot = whole(PULL)
    early = find(MISSED) or find(AGAIN)
    until(lambda: find(AGAIN) or find(MISSED), 25, 0.4)
    time.sleep(1.5)
    now_spot = whole(PULL)
    shot("s14_scrolled")
    moved = abs(now_spot[0] - spot[0]) if n and now_spot and spot else None
    if size()[1] <= 384 or SCALE > 1:
        check("내려서 보고 있을 때 안내가 생겨도 보던 자리 그대로", moved is not None and moved < 0.04 and not early, [spot, now_spot, bool(early)])
    else:
        info("한 화면에 다 들어오는 크기라 아래로 밀림", [spot, now_spot, bool(early)])
    to_top()
    seen = texts()
    check("위로 올리면 제목과 안내가 있음", REST in seen and MISSED in seen, seen)
    ctl(fault="none", delay=0)


def tap_while_stuck():
    begin(work=False)
    away()
    ctl(fault="refuse", faultPath="fitness")
    front()
    until(lambda: find(MISSED), 25, 0.4)
    bottom(AGAIN)
    ctl(fault="lost", delay=6000)
    since = time.time()
    press(AGAIN)
    time.sleep(1.5)
    ctl(fault="none", delay=0, scenario="swim")
    press("받는 중") or press(AGAIN)
    got = until(lambda: find("남은 25개"), 22, 0.4)
    check("막힌 요청이 남아 있어도 다시 누르면 25초를 기다리지 않고 바뀜", got, [round(time.time() - since), texts()])


def rest_again():
    begin(work=False)
    away()
    ctl(fault="refuse", faultPath="fitness")
    time.sleep(1)
    front()
    until(lambda: find(MISSED), 25, 0.4)
    time.sleep(1.2)
    check("서버에 안 닿아도 같은 안내", find(REST) and find(MISSED), texts())
    bottom(AGAIN)
    ctl(fault="none", scenario="swim")
    press(AGAIN)
    got = until(lambda: find("남은 25개"), 12, 0.4)
    check("다시 받기를 누르면 바로 바뀜", got, texts())


def list_page():
    begin("mid", work=False)
    away()
    time.sleep(46)
    seen = cut(KEPT)
    shot("s20_list_offline")
    check("시작 전 목록에 받아 둔 운동이라고 알려 줌", KEPT in seen and any("남은 6개" in t for t in seen), seen)
    spot = whole("남은 6개")
    check("목록의 제목 줄이 시계에 안 가리고 제자리", spot and spot[0] >= 0.09, [spot, whole(KEPT)])
    n = bottom(AGAIN)
    shot("s21_list_offline_end")
    check("목록 맨 아래에 다시 받기", n and find(HOW), texts())
    to_top()
    press("레그프레스")
    time.sleep(1.5)
    skip_rest()
    time.sleep(1)
    seen = texts()
    shot("s22_list_started")
    check("한 줄이라도 체크하면 안내가 사라짐", KEPT not in seen and checked() == ["leg_press#1"], [seen, checked()])
    n = bottom("못 보낸 기록이 있어요")
    check("그 뒤에는 못 보낸 기록만 알려 줌", n and not find(AGAIN), texts())
    flight(False)
    check("인터넷이 되면 체크를 보냄", until(lambda: sent("/fitness/live"), 60, 1), len(sent("/fitness/live")))


def swim_page():
    begin("swim", work=False)
    away()
    time.sleep(46)
    seen = cut(KEPT)
    shot("s25_swim_offline")
    check("수영 목록에는 안내와 버튼 설명이 함께 보임", KEPT in seen and "아래 버튼 = 체크" in seen, seen)
    first = first_row()
    if size()[1] <= 384 and SCALE > 1:
        check("작은 워치에 큰 글자면 첫 줄이 반 넘게 보임", first and middle(first)[1] < size()[1] * 0.82, first and first["bounds"])
    else:
        check("첫 줄이 화면 안에 다 들어옴", first and int(re.findall(r"-?\d+", first["bounds"])[3]) < size()[1] * 0.93, first and first["bounds"])
    side_button()
    time.sleep(1.2)
    check("안내가 있어도 아래 버튼으로 체크됨", len(checked()) == 1, checked())


def done_page():
    begin("done", work=False)
    away()
    flight(True)
    front()
    time.sleep(4)
    seen = texts()
    shot("s30_done_offline")
    check("끝난 화면은 그대로", "수고하셨어요" in seen, seen)
    time.sleep(16)
    n = bottom(AGAIN)
    shot("s31_done_offline_end")
    check("끝난 화면 맨 아래에 다시 받기", n and find(MISSED), texts())
    ctl(scenario="swim")
    since = time.time()
    flight(False)
    got = until(lambda: find("남은 25개"), 45, 0.5)
    check("끝난 화면에서도 인터넷이 되면 새 운동으로 바뀜", got, [round(time.time() - since), texts()])


def nothing_yet():
    begin(work=False, workout=False)
    flight(True)
    front()
    until(lambda: find("인터넷이 안 돼요"), 25, 0.4)
    time.sleep(1)
    seen = texts()
    shot("s35_nothing_yet")
    check("받아 둔 것이 없으면 인터넷 안내", "인터넷이 안 돼요" in seen and CONNECT in seen, seen)
    flight(False)
    check("이어지면 저절로 열림", until(lambda: find(REST), 45, 0.5), texts())


def quiet_flash():
    begin(work=False)
    away()
    time.sleep(47)
    ctl(delay=700)
    front()
    late = []
    for _ in range(4):
        late += [t for t in texts() if t in (MISSED, AGAIN, KEPT)]
    ctl(delay=0)
    check("인터넷이 되면 안내가 잠깐도 안 보임", not late, late)


def same_mark():
    begin()
    check("처음 열 때 두 번 받지 않고 한 번만 받음", len(gets("/fitness")) == 1, len(gets("/fitness")))
    since = one_look()
    one_look()
    check("표식이 같으면 몇 번을 봐도 다시 받지 않음", len(gets("/work/today", since)) >= 2 and not gets("/fitness", since), [len(gets("/work/today", since)), len(gets("/fitness", since))])


def old_server():
    begin(more={"nomark": True})
    since = one_look()
    ctl(scenario="swim")
    one_look()
    check("표식이 없는 서버면 예전처럼 동작", len(gets("/work/today", since)) >= 2 and not gets("/fitness", since), len(gets("/fitness", since)))
    front()
    until(lambda: find("남은 25개"), 10, 0.5)
    check("열면 새로 받음", find("남은 25개"), texts())


def broken_fitness():
    begin()
    ctl(scenario="swim", fault="500", faultPath="fitness")
    since = one_look()
    one_look()
    tries = len(gets("/fitness", since))
    check("체력훈련만 고장나면 볼 때마다 한 번씩만 다시 물음", 1 <= tries <= 3, tries)
    ctl(fault="none")
    one_look()
    check("나으면 받음", seen_on_disk() == ("workout", "수영"), seen_on_disk())


def busy_list():
    begin("mid")
    front()
    time.sleep(2)
    press("레그프레스")
    t = until(timer, 5, 0.1)
    until(lambda: sent("/fitness/live"), 15, 0.5)
    since = time.time()
    look()
    until(lambda: gets("/fitness", since), 15, 0.5)
    time.sleep(1)
    now_timer = timer()
    check("워치에서 체크한 뒤 새로 받아도 쉬는 시간과 체크가 그대로", t and now_timer and now_timer["wallEnd"] == t["wallEnd"] and checked() == ["leg_press#1"], [t and t["wallEnd"], now_timer and now_timer["wallEnd"], checked()])
    ctl(scenario="swim")
    since = one_look()
    check("시작한 운동은 폰에서 바꿔도 워치에서 바뀌지 않음", (saved().get("doc") or {}).get("title") == "가운데 시험" and checked() == ["leg_press#1"], [(saved().get("doc") or {}).get("title"), checked(), len(gets("/fitness", since))])


def title():
    return (saved().get("doc") or {}).get("title")


def phone_only():
    begin("mid")
    ctl(live={"slot": "weekday_strength", "state": {"checks": {"leg_press#1": {"on": True, "at": int(now() * 1000)}}}})
    one_look()
    check("폰에서 체크하면 워치를 안 열어도 체크가 들어옴", checked() == ["leg_press#1"] and title() == "가운데 시험", [title(), checked()])
    ctl(scenario="swim")
    one_look()
    check("폰에서만 시작한 운동은 폰에서 바꾸면 워치도 바뀜", title() == "수영" and not checked(), [title(), checked()])
    front()
    time.sleep(1.5)
    check("열면 새 운동", find("남은 25개"), texts())


def timing():
    begin("interval")
    front()
    time.sleep(2)
    poke(*middle(first_row()))
    t = until(timer, 6, 0.2)
    ctl(scenario="swim")
    since = one_look()
    then = timer()
    shot("s50_timing")
    check("첫 줄의 시간을 재는 중에 폰에서 바꿔도 시계가 이어짐", t and then and gets("/fitness", since) and (then["key"], then["wallEnd"]) == (t["key"], t["wallEnd"]) and title() == "심폐 인터벌", [title(), t, then, len(gets("/fitness", since))])
    tap(96, 22)
    time.sleep(1.8)
    seen = texts()
    shot("s51_timing_stopped")
    check("멈추면 바뀐 운동이 바로 보임", timer() is None and title() == "수영" and any("남은 25개" in t for t in seen), [title(), timer(), seen])


def owed_after_send():
    begin("mid", work=False)
    away()
    time.sleep(46)
    ctl(fault="500", faultPath="/fitness$")
    since = time.time()
    front()
    until(lambda: gets("/fitness", since), 12, 0.3)
    press("레그프레스")
    ok = until(lambda: sent("/fitness/live"), 15, 0.5)
    ctl(fault="none")
    since = time.time()
    got = until(lambda: gets("/fitness", since), 36, 1)
    check("체크를 보내고 나서도 못 받은 운동을 잊지 않고 다시 받음", ok and got, [bool(ok), round(got[0] - since) if got else None])


def pulled_out_there():
    begin("rest")
    flight(True)
    front()
    time.sleep(3)
    scroll_to("다음 운동 당겨서 하기")
    press("다음 운동 당겨서 하기")
    time.sleep(2)
    seen = texts()
    shot("s40_pulled_offline")
    check("인터넷 없이 당겨서 하면 심폐 인터벌이 열림", any("심폐 인터벌" in t for t in seen) and any("남은 9개" in t for t in seen), seen)
    ctl(scenario="interval")
    for _ in range(12):
        if len(checked()) >= 9:
            break
        n = first_row()
        if not n:
            break
        poke(*middle(n), 900)
        time.sleep(1.2)
        press_row("시간 안 재고 체크") or press("체크", False)
        time.sleep(1.2)
    check("아홉 줄을 모두 체크", len(checked()) == 9, checked())
    press_row("딱 좋았다")
    time.sleep(1.5)
    shot("s41_pulled_done")
    flight(False)
    got = until(lambda: mstate()["sessions"], 60, 1)
    time.sleep(3)
    all_ = mstate()["sessions"]
    check("폰에서도 심폐 인터벌로 바꿔 두었으면 기록은 하나", got and len(all_) == 1 and all_[0]["slot"] == "weekday_interval" and all_[0]["done"] == 9 and all_[0]["date"] == day(), [(s["date"], s["slot"], s["done"], s["total"]) for s in all_])
    check("끝난 화면", until(lambda: find("수고하셨어요"), 10, 1), texts())


check("부팅", boot_wait(), shell("getprop ro.build.version.release") + " · " + " ".join(shell("wm size; wm density").split()))
info("설치", install())
shell(f"settings put system font_scale {SCALE}")
PARTS = {
    "a": (dark, came_back, never_opened),
    "b": (rest_page, rest_again, stay_put, tap_while_stuck, nothing_yet),
    "b2": (rest_page, stay_put, nothing_yet),
    "d": (list_page, swim_page, done_page),
    "d2": (list_page, swim_page, done_page),
    "c": (same_mark, old_server, broken_fitness, busy_list, quiet_flash, pulled_out_there),
    "e": (phone_only, timing, owed_after_send),
}
for part in PARTS[PART]:
    step(part)
finish()
