from lib import *

check("부팅", boot_wait(), shell("getprop ro.build.version.release") + " · " + " ".join(shell("wm size; wm density").split()))
info("설치", install())
info("진동 장치", shell("cmd vibrator_manager list"))
info("돌리는 테두리 종류", [f for f in shell("pm list features").split() if "rotary" in f or "watch" in f])
P = ""


def first():
    fresh("strength", token=None, asked=False, grant=False, wait=1)
    check(P + "로그인 전이면 연결 코드", wait_text("K7M3QX"), texts())
    shot(P + "01_pair")
    ctl(linked=True)
    check(P + "폰에서 코드를 넣으면 저절로 넘어감", until(lambda: find("알림을 켤까요") or find("남은"), 20), texts())
    time.sleep(1)
    shot(P + "02_ask")
    press("나중에")
    time.sleep(1.2)
    seen = texts()
    check(P + "목록 첫 줄과 남은 개수", any("워밍업" in t for t in seen) and any("남은 17개" in t for t in seen), seen)
    shot(P + "03_list")


def detail():
    press("레그프레스", ms=900)
    time.sleep(1.2)
    shot(P + "04_detail")
    info(P + "자세히 글자", texts())
    press("무게 늘리기")
    time.sleep(0.4)
    press("무게 늘리기")
    time.sleep(0.8)
    check(P + "무게 5kg 씩 두 번", find("110kg"), texts())
    shot(P + "05_weight")
    back_swipe()
    check(P + "바꾼 무게가 목록에", find("110kg × 10회"), texts())


def menu():
    for i in range(1, 5):
        swipe(96, 140, 96, 60, 400)
        time.sleep(0.9)
        shot(P + f"06_scroll{i}")
    scroll_to("설정", 14, 80)
    time.sleep(0.5)
    shot(P + "07_menu")
    press("설정", False)
    time.sleep(1)
    shot(P + "08_options")
    info(P + "설정 글자", texts())
    swipe(96, 140, 96, 50, 400)
    time.sleep(0.8)
    shot(P + "09_options2")
    back_swipe()
    for _ in range(8):
        swipe(96, 60, 96, 150, 200)
    time.sleep(1)


def rest():
    press("레그프레스")
    time.sleep(1.2)
    shot(P + "10_rest")
    t = timer()
    check(P + "체크하면 쉬는 시간이 저절로", t and t["rest"] and t["key"].startswith("leg_press") and t["span"] == 120000, t)
    back_swipe()
    shot(P + "11_mini")
    scroll_to("완료한 것", 14, 80)
    press("완료한 것")
    time.sleep(1)
    shot(P + "12_checked")
    back_swipe()


def end():
    scroll_to("여기까지 하고", 14, 80)
    press("여기까지 하고")
    time.sleep(1)
    shot(P + "13_stop")
    press("끝내기", False)
    time.sleep(1.2)
    shot(P + "14_feel")
    time.sleep(0.5)
    press("딱 좋았다")
    time.sleep(2.5)
    shot(P + "15_done")
    seen = texts()
    check(P + "끝나면 다음에 바뀌는 것", any("100kg → 105kg" in t for t in seen), seen)
    swipe(96, 140, 96, 60, 400)
    time.sleep(1)
    shot(P + "16_done2")


def quick():
    fresh("quick")
    press("레그프레스")
    time.sleep(9.3)
    shot(P + "20_ending")
    time.sleep(1.6)
    shot(P + "21_cue")
    time.sleep(3.2)
    shot(P + "22_after")
    for _ in range(2):
        press("레그프레스")
        time.sleep(1.3)
        tap(96, 157)
        time.sleep(1)
    press("플랭크")
    time.sleep(1.5)
    shot(P + "23_work")
    time.sleep(9)
    shot(P + "24_rest_after_work")
    time.sleep(9)
    press("강하게 1/2")
    time.sleep(1.6)
    shot(P + "25_hard")
    time.sleep(8)
    shot(P + "26_chain")
    back_swipe()
    shot(P + "27_mini_work")


def swim():
    fresh("swim")
    shot(P + "30_swim")
    press("워밍업")
    time.sleep(1.2)
    shot(P + "31_swim2")
    press("킥판")
    time.sleep(1.2)
    shot(P + "32_swim_rest")
    back_swipe()
    shot(P + "33_swim_mini")
    fresh("interval")
    shot(P + "34_interval")
    press("워밍업")
    time.sleep(1.5)
    shot(P + "35_phase")


def days():
    fresh("rest")
    shot(P + "36_rest_day")
    fresh("done")
    shot(P + "37_done_day")
    fresh("notstarted")
    shot(P + "38_not_started")
    fresh("strength", start=False)
    ctl(fault="500")
    front()
    time.sleep(3)
    shot(P + "39_server_error")
    check(P + "서버가 안 될 때 안내", find("운동을 못 불러왔어요"), texts())
    ctl(fault="none")
    press("다시 시도")
    check(P + "다시 시도하면 목록", wait_text("남은 17개"), texts())
    fresh("strength", start=False)
    flight(True)
    front()
    time.sleep(3)
    shot(P + "40_offline")
    check(P + "인터넷이 없을 때 안내", find("인터넷이 안 돼요"), texts())
    flight(False)
    check(P + "인터넷이 되면 저절로 목록", wait_text("남은 17개", 40), texts())


def late():
    fresh("strength")
    press("레그프레스")
    time.sleep(1.5)
    tap(96, 157)
    time.sleep(1)
    stop()
    s = saved()
    s["doc"]["date"] = "2020-01-01"
    s["doc"]["touchedAt"] = 1577847600000
    put_file("files/workout/saved.json", json.dumps(s, ensure_ascii=False))
    front()
    time.sleep(3)
    shot(P + "41_late")
    check(P + "지난 날 못 끝낸 운동", find("못 끝낸 운동이 있어요"), texts())


def dark():
    dream(True)
    fresh("strength")
    press("레그프레스")
    time.sleep(1.5)
    sleep_key()
    time.sleep(4)
    info(P + "화면 상태", awake())
    shot(P + "42_ambient_rest")
    wake_key()
    time.sleep(1.5)
    tap(96, 157)
    time.sleep(1.2)
    sleep_key()
    time.sleep(4)
    shot(P + "43_ambient_list")
    wake_key()
    time.sleep(1)
    press("워밍업")
    time.sleep(1.5)
    sleep_key()
    time.sleep(4)
    shot(P + "44_ambient_work")
    wake_key()
    dream(False)


def tile():
    fresh("strength")
    home()
    time.sleep(1)
    said = shell(f"am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component {TILE}")
    info(P + "타일 넣기", said[-160:])
    time.sleep(3)
    info(P + "타일 보기", shell("am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0")[-160:])
    time.sleep(4)
    shot(P + "45_tile")
    seen = texts()
    check(P + "타일에 오늘 운동", any("남은 17개" in t for t in seen), seen)
    home()


def launcher():
    home()
    time.sleep(1)
    shot(P + "50_face")
    info("앱 두 개", shell(f"cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}"))
    shell(f"am start -W -n {PKG}/com.honestfamily.dashboard.wear.WatchActivity")
    time.sleep(3)
    shot(P + "51_schedule")


for scale, P in ((1.0, "a"), (1.24, "b")):
    shell(f"settings put system font_scale {scale}")
    for part in (first, detail, menu, rest, end, quick, swim, days, late, dark, tile):
        step(part)
shell("settings put system font_scale 1.0")
P = "a"
step(launcher)
finish()
