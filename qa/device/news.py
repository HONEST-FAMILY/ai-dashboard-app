import base64
from chat import *

VIEWS = [
    ("cover", 1080, 2520, 420, False, 1.0),
    ("dark", 1080, 2520, 420, True, 1.0),
    ("big", 1080, 2340, 480, False, 1.3),
    ("huge", 1080, 2340, 480, True, 2.0),
    ("inner", 1968, 2184, 420, False, 1.0),
]
TITLE = "워치 앱에 새 버전이 나왔어요"
COMMAND = "~/project/_watchkit/watch.sh update"
GUIDE, INSTALL = "WatchUpdateActivity", "WatchInstallActivity"
PHONE, WATCH = "2940", "2950"
OLD = (100, "2.0")


def dress(width, height, density, night, font):
    shell(f"wm size {width}x{height}; wm density {density}; settings put system font_scale {font}; cmd uimode night {'yes' if night else 'no'}")
    time.sleep(3)


def probe(do, seconds=60, **more):
    key = f"k{int(time.time() * 1000)}"
    extra = "".join(f" --ei {k} {v}" if isinstance(v, int) else f" --es {k} '{v}'" for k, v in more.items())
    shell(f"am broadcast -n {APP}/.ProbeReceiver --es do {do} --es key {key}{extra}")
    got = until(lambda: re.search(rf"{key} (.*)", shell("logcat -d -s QaProbe:I")), seconds, 0.5)
    return got[1].strip() if got else ""


def news(phone=(26, "6.1"), watch=(101, "2.1"), on=OLD):
    said = {"phone": {"code": phone[0], "name": phone[1]}}
    if watch:
        said["watch"] = {"code": watch[0], "name": watch[1]}
    more = {"json": base64.b64encode(json.dumps(said).encode()).decode()}
    if on:
        more |= {"watch": on[0], "name": on[1]}
    said = probe("news", **more)
    time.sleep(1.5)
    return said


def told():
    return {r["id"]: r for r in notices() if r["id"] in (PHONE, WATCH)}


def prefs():
    raw = shell(f"run-as {APP} cat shared_prefs/app_update.xml")
    return {k: int(v) for k, v in re.findall(r'name="(\w+)" value="(\d+)"', raw)}


def on_top():
    return shell("dumpsys activity activities | grep -m1 -E 'topResumedActivity|ResumedActivity'")


def opened(screen, seconds=10):
    return until(lambda: screen in on_top(), seconds, 0.3)


def box(node):
    return list(map(int, re.findall(r"-?\d+", node["bounds"])))


def outside(width, height):
    bad = []
    for n in nodes():
        if n.get("package") != APP or not n.get("text"):
            continue
        x1, y1, x2, y2 = box(n)
        if x1 < 0 or x2 > width or y1 < 0 or y2 > height or x2 - x1 < 20:
            bad.append((n["text"][:20], [x1, y1, x2, y2]))
    return bad


def reach(label, width, height, part=False):
    for _ in range(10):
        node = find(label, part=part)
        if node:
            return node
        shell(f"input swipe {width // 2} {int(height * 0.7)} {width // 2} {int(height * 0.35)} 300")
        time.sleep(0.8)
    return None


def scene(work):
    print(f"\n-- {work.__name__}", flush=True)
    try:
        work()
    except Exception:
        check(f"{work.__name__} 시험이 중간에 멈춤", False, traceback.format_exc()[-700:].replace("\n", " / "))
    shell("cmd statusbar collapse")
    home()
    time.sleep(1)
    return work


def shade():
    for _ in range(3):
        shell("cmd statusbar expand-notifications")
        if until(lambda: find(TITLE), 6, 0.5):
            break
    time.sleep(0.7)


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "-g", "app.apk", timeout=180))
free()
korean()
shell("logcat -c")
shell(f"am start -n {APP}/.MainActivity")
check("앱 화면", until(lambda: log("page"), 60))
checked = until(lambda: prefs().get("checked_at"), 60, 2)
check("앱을 열면 공개된 새 버전 글을 진짜로 읽음", checked, prefs())
check("공개된 것이 더 새것이 아니고 워치도 없으면 조용함", not told(), told())
real = probe("real")
check("워치가 이어지지 않은 폰에서는 워치 버전이 없음", real.startswith("null"), real)
home()
time.sleep(1)


@scene
def both():
    probe("clear")
    said = news()
    seen = told()
    check("폰과 워치에 새 버전이 함께 나오면 알림이 둘 다 뜸", set(seen) == {PHONE, WATCH}, [said, seen])
    check("워치 알림에 지금 버전과 새 버전이 나옴", TITLE in seen.get(WATCH, {}).get("title", "") and "2.0" in seen[WATCH]["text"] and "2.1" in seen[WATCH]["text"], seen.get(WATCH))
    check("폰 알림은 예전 그대로", "6.1" in seen.get(PHONE, {}).get("title", "") and "설치" in seen[PHONE]["text"], seen.get(PHONE))
    check("둘 다 알렸다고 적어 둠", prefs().get("told_code") == 26 and prefs().get("told_watch_code") == 101, prefs())
    shade()
    shot("n0_both")
    shell("cmd statusbar collapse")
    probe("clear")
    said = news()
    check("같은 새 버전은 다시 알리지 않고 워치도 다시 살피지 않음", not told() and "asked=false" in said, [said, told()])


@scene
def one_by_one():
    probe("clear")
    news(watch=(103, "2.3"), on=(103, "2.3"))
    check("워치에 이미 같은 버전이 있으면 조용함", not told(), told())
    news(watch=(103, "2.3"), on=(104, "2.4"))
    check("워치에 더 새 버전이 있으면 조용함", not told(), told())
    news(watch=(103, "2.3"), on=None)
    check("워치가 안 이어져 있으면 조용하고, 알렸다고 치지 않음", not told() and prefs().get("told_watch_code") != 103, [told(), prefs()])
    news(watch=None)
    check("새 버전 글에 워치가 없으면 조용함", not told(), told())
    news(watch=(103, "2.3"), on=(101, "2.1"))
    seen = told()
    check("다음에 워치가 이어지면 워치 알림만 뜸", set(seen) == {WATCH} and "2.1" in seen[WATCH]["text"] and "2.3" in seen[WATCH]["text"], seen)
    probe("clear")
    news(phone=(27, "6.2"), watch=(103, "2.3"), on=(101, "2.1"))
    seen = told()
    check("폰만 새 버전이면 폰 알림만 뜸", set(seen) == {PHONE} and "6.2" in seen[PHONE]["title"], seen)
    probe("clear")


@scene
def silent_watch():
    call("/trains?on=1")
    yes = probe("used")
    call("/trains?on=0")
    no = probe("used")
    check("버전을 말하지 않는 워치는 체력훈련을 쓰는 사람만 2.0으로 봄", yes == "true" and no == "false", [yes, no])


number = [110]


def face(name, width, height, density, night, font):
    def work():
        dress(width, height, density, night, font)
        home()
        probe("clear")
        number[0] += 1
        news(phone=(1, "0.1"), watch=(number[0], "2.1"), on=OLD)
        shell(f"am kill {APP}")
        shade()
        shot(f"n_{name}_0_notice")
        row = find(TITLE)
        check(f"{name}: 알림이 보임", row, texts()[:12])
        tap(row)
        check(f"{name}: 누르면 까는 방법이 열림", opened(GUIDE), on_top())
        until(lambda: find("맥미니가 워치에 대신", part=True), 10, 0.5)
        time.sleep(0.5)
        shot(f"n_{name}_1_guide")
        seen = texts()
        wrong = outside(width, height)
        check(f"{name}: 지금 버전과 새 버전이 맨 위에 나옴", TITLE in seen and "지금 2.0 → 새 버전 2.1" in seen, seen)
        check(f"{name}: 알림은 눌러서 사라짐", WATCH not in told(), told())
        steps = [reach(part, width, height, True) for part in ("같은 와이파이", "‘설정’", "워치 새 버전 깔아 줘", "꺼도 돼요")]
        check(f"{name}: 차례 네 줄이 다 있음", all(steps), [s and s["text"] for s in steps])
        command = reach(COMMAND, width, height)
        wrong += outside(width, height)
        shot(f"n_{name}_2_command")
        check(f"{name}: 맥미니 명령이 있음", command, texts())
        check(f"{name}: 글이 화면 밖으로 나가지 않음", not wrong, wrong)
        tap(find("복사"))
        check(f"{name}: 복사했다고 알려 줌", toasted("복사했어요"))
        clip = copied()
        check(f"{name}: 복사를 누르면 명령이 복사됨", clip == ("open", COMMAND), clip)
        check(f"{name}: 복사한 뒤에도 그 화면 그대로", opened(GUIDE), on_top())
        until(lambda: "ClipboardOverlay" not in shell("dumpsys window windows | grep 'Window #'"), 20, 1)
        small = reach("폰에서 직접 깔아 보기", width, height)
        shot(f"n_{name}_3_bottom")
        lowest = max((box(n)[3] for n in nodes() if n.get("package") == APP and n.get("text") and n["text"] != "폰에서 직접 깔아 보기"), default=0)
        check(f"{name}: 맨 아래에 두 번째 방법 단추", small and lowest <= box(small)[1] and box(small)[3] <= height, [small and box(small), lowest])
        tap(small)
        check(f"{name}: 누르면 폰에서 까는 화면이 열림", opened(INSTALL), on_top())
        time.sleep(1)
        back()
        check(f"{name}: 뒤로 가면 돌아옴", opened(GUIDE), on_top())
        tap(find("뒤로") or find(rid="watch_update_back"))
        check(f"{name}: 뒤로 단추로 닫힘", until(lambda: GUIDE not in on_top(), 8), on_top())

    work.__name__ = name
    return work


for view in VIEWS:
    scene(face(*view))
shell("wm size reset; wm density reset; settings put system font_scale 1.0; cmd uimode night no")


@scene
def newest_already():
    adb("root")
    time.sleep(3)
    boot_wait()
    shell(f"am start -n {APP}/.watch.{GUIDE} --ei now_code 101 --es now_name 2.1 --ei new_code 101 --es new_name 2.1")
    opened(GUIDE)
    time.sleep(1.5)
    seen = texts()
    shot("n9_already")
    check("워치에 이미 새 버전이 있으면 그렇게만 보임", "워치에 이미 새 버전이 있어요" in seen and "지금 2.1" in seen and not any("와이파이" in one or COMMAND in one for one in seen), seen)


info("앱 오류", shell("logcat -d | grep -E 'FATAL|ANR in|AndroidRuntime: ' | tail -20"))
crashed = shell("logcat -d -b crash")
check("앱이 멈추거나 꺼지지 않음", f"Process: {APP}" not in crashed, crashed[-900:])
finish()
