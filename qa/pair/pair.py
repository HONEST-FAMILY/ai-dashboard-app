from lib import *
import lib
from joint import *

PART = sys.argv[1] if len(sys.argv) > 1 else "main"
WORK = PKG + "/com.honestfamily.dashboard.wear.WatchActivity"
RECEIVER = PKG + "/com.honestfamily.dashboard.wear.work.WorkReceiver"
REST = "오늘은 쉬는 날이에요"
APART = "폰과 끊김 · 새로 못 받음"
PLANS = {"swim": ("workout", "수영"), "strength": ("workout", "근력 A"), "rest": ("rest", None)}


def asked(since=0.0, method=None, path=None):
    return [r for r in mlog() if r["t"] / 1000 >= since and (not method or r["m"] == method) and (not path or r["p"].split("?")[0] == "/api" + path)]


def by_phone(r):
    return "via-phone/" in (r.get("ua") or "")


def via(rows):
    return bool(rows) and all(by_phone(r) for r in rows)


def brief(rows):
    return [(r["m"], r["p"][:40], r.get("code"), "폰" if by_phone(r) else "직접") for r in rows][:8]


def look():
    return shell(f"run-as {PKG} am broadcast --user 0 -n {RECEIVER} -a com.honestfamily.dashboard.work.LOOK", 40)


def on_disk():
    p = read_json("payload.json") or {}
    today = (p.get("data") or {}).get("today") or {}
    return today.get("mode"), ((today.get("workout") or {}).get("title"))


def nudge(times=1):
    began = time.time()
    p = subprocess.Popen(["adb", "-s", P, "shell", f"am instrument -w -e times {times} {PKG}.test/{PKG}.Nudge"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    return began, p


def begin(gym="rest", work=True):
    if lib.flying:
        flight(False)
    wake_key()
    stop()
    shell(f"pm clear {PKG}")
    shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    ctl(reset=gym, fault="none", next="interval", work={"reset": "day", "look": 600})
    put_file("shared_prefs/hf_wear.xml", xml_prefs({"token": "mock-token-1"}))
    put_file("shared_prefs/hf_work.xml", xml_prefs({"asked": True}))
    put_file("shared_prefs/hf_workout.xml", xml_prefs({"notice_asked": True}))
    flight(True)
    time.sleep(2)
    info("워치의 인터넷, 폰의 인터넷", [nets(W), nets(P)])
    since = time.time()
    front()
    got = until(lambda: read_json("payload.json"), 60, 0.5)
    check("워치에 인터넷이 하나도 없어도 폰을 거쳐 오늘 운동을 받음", got and not nets(W), [round(time.time() - since, 1), nets(W), texts()])
    if work:
        shell(f"am start -W -n {WORK}")
        got = until(lambda: asked(since, "GET", "/work/today"), 60, 0.5)
        time.sleep(2)
        check("업무도 폰을 거쳐 받음", got and via(asked(since)), brief(asked(since)))
        home()
        time.sleep(1)


def put(who, apk):
    said = ""
    for _ in range(4):
        run(["adb", "-s", who, "wait-for-device"], 90)
        said = run(["adb", "-s", who, "install", "-r", "-g", "-t", apk], 240)
        if "Success" in said:
            break
        time.sleep(6)
    check("설치 " + apk, "Success" in said, said[-90:])


def wire():
    for who, port in ((P, 5611), (W, 5612)):
        run(["adb", "-s", who, "wait-for-device"], 90)
        info("이음", run(["adb", "-s", who, "reverse", "tcp:5601", f"tcp:{port}"]))


def ready():
    ok = until(lambda: ph("getprop sys.boot_completed", 20) == "1", 300, 2)
    check("가상 기기 두 대가 켜짐", boot_wait(clock=None) and ok)
    ph("settings put system screen_off_timeout 1800000; input keyevent 224; dumpsys battery unplug; dumpsys battery set level 80")
    global joint
    joint = Joint()
    wire()
    joint.tie(150)
    for who, apk in ((P, "apk/phone.apk"), (P, "apk/nudge.apk"), (W, APK)):
        put(who, apk)
    if not linked():
        wire()
        joint.tie(150)
    check("두 기기가 폰과 워치처럼 이어짐", linked(), [joint.met, status(P), status(W)])
    ph("svc wifi disable")
    time.sleep(4)
    check("폰은 와이파이 없이 데이터만 켜져 있음", nets(P) and not any("WIFI" in n for n in nets(P)), nets(P))


def main():
    begin()
    check("앱을 켜면 쉬는 날", on_disk() == PLANS["rest"], on_disk())
    ctl(scenario="swim")
    since = time.time()
    look()
    got = until(lambda: on_disk() == PLANS["swim"], 40, 0.5)
    check("PC에서 바꾼 운동이 앱을 안 열어도 폰 데이터로 들어옴", got and via(asked(since)), [round(time.time() - since, 1), on_disk(), brief(asked(since))])

    sleep_key()
    time.sleep(2)
    ctl(scenario="strength")
    since, p = nudge()
    got = until(lambda: on_disk() == PLANS["strength"], 40, 0.3)
    first = asked(since)
    check("폰에서 바꾸면 화면이 꺼진 워치도 곧바로 바뀜", got and via(first), [round(first[0]["t"] / 1000 - since, 1) if first else None, on_disk(), brief(first), awake()])
    info("폰에서 알린 말", p.communicate(timeout=60)[0][-200:])

    wake_key()
    front()
    until(lambda: find("근력 A"), 15, 0.5)
    time.sleep(2)
    ctl(scenario="swim")
    since, p = nudge(5)
    got = until(lambda: find("남은 25개"), 40, 0.4)
    check("워치 화면을 보고 있으면 손대지 않아도 바뀜", got and via(asked(since)), [round(time.time() - since, 1), texts()[:5], brief(asked(since))])
    check("연달아 알려도 한 번만 받음", len(asked(since, "GET", "/fitness")) == 1, brief(asked(since)))
    p.communicate(timeout=60)
    shot("p01_swim")

    since = time.time()
    row = first_row()
    if row:
        poke(*middle(row))
    got = until(lambda: asked(since, "POST", "/fitness/live"), 40, 0.3)
    check("워치에서 체크하면 폰을 거쳐 서버로 감", got and via(got), [round(got[0]["t"] / 1000 - since, 1) if got else None, checked(), brief(asked(since))])
    home()
    shell(f"am start -W -n {WORK}")
    time.sleep(4)
    shot("p02_work")
    info("업무 화면", texts()[:8])


def rest():
    begin()
    front()
    time.sleep(1.5)
    gone = joint.cut()
    check("폰에서 멀어짐(이음이 끊김)", gone, [status(P), status(W)])
    ctl(scenario="swim")
    home()
    time.sleep(46)
    since = time.time()
    front()
    got = until(lambda: find(APART), 30, 0.4)
    shot("p03_apart")
    check("폰과 끊겼다고 화면에 알려 줌", got and find(REST), [round(time.time() - since, 1), texts()])
    since = time.time()
    back = joint.tie()
    got = until(lambda: find("남은 25개"), 60, 0.5)
    check("다시 가까이 오면 손대지 않아도 바뀐 운동이 들어옴", back and got and via(asked(since, "GET", "/fitness")), [back, round(time.time() - since, 1), texts()[:5], brief(asked(since))])
    check("안내도 사라짐", not find(APART), texts()[:5])

    joint.cut()
    row = first_row()
    if row:
        poke(*middle(row))
    time.sleep(2)
    home()
    time.sleep(2)
    before = shell(f"pidof {PKG}")
    shell(f"am kill {PKG}")
    time.sleep(1)
    check("시험을 위해 워치 앱을 완전히 끔", not shell(f"pidof {PKG}"), [before, shell(f"pidof {PKG}"), checked()])
    since = time.time()
    back = joint.tie()
    got = until(lambda: asked(since, "POST", "/fitness/live"), 60, 0.5)
    check("앱이 꺼져 있어도 다시 이어지면 못 보낸 체크를 보냄", back and got and via(got), [back, round(time.time() - since, 1), brief(asked(since))])

    begin(work=False)
    home()
    ph("svc data disable")
    time.sleep(3)
    info("폰도 인터넷이 없음", nets(P))
    time.sleep(46)
    front()
    got = until(lambda: find("인터넷 없음"), 45, 0.5)
    check("이어져 있는데 폰에 인터넷이 없으면 인터넷 없음이라고 알려 줌", got and not find("폰과 끊김"), texts())
    shot("p04_nonet")
    ph("svc data enable")
    until(lambda: nets(P), 30, 1)
    time.sleep(3)
    home()

    for name, how, want in (("얕은", "light", "strength"), ("깊은", "deep", "swim")):
        ctl(scenario=want)
        ph("input keyevent 223; dumpsys battery unplug")
        time.sleep(2)
        ph(f"dumpsys deviceidle force-idle {how}")
        state = ph(f"dumpsys deviceidle get {how}")
        ph(f"am kill {PKG}")
        info("폰 앱이 떠 있음", ph(f"pidof {PKG}"))
        since = time.time()
        look()
        got = until(lambda: on_disk() == PLANS[want], 30, 0.5)
        check(f"폰이 주머니에서 {name} 잠에 들어 있어도 받아 옴", got and via(asked(since)), [state, round(time.time() - since, 1), on_disk(), brief(asked(since))])
        ph("dumpsys deviceidle unforce; input keyevent 224")

    flight(False)
    time.sleep(3)
    since = time.time()
    ctl(scenario="strength")
    look()
    got = until(lambda: on_disk() == PLANS["strength"], 30, 0.5)
    rows = asked(since)
    check("워치에 제 인터넷이 있으면 폰을 안 거치고 바로 받음", got and rows and not any(by_phone(r) for r in rows), brief(rows))


ready()
try:
    {"main": main, "rest": rest}[PART]()
except Exception as e:
    check("시험이 끝까지 감", False, repr(e))
open(OUT + "wearable_phone.txt", "w").write(ph("dumpsys activity service WearableService", 90))
open(OUT + "wearable_watch.txt", "w").write(shell("dumpsys activity service WearableService", 90))
open(OUT + "logcat_phone.txt", "w").write(ph("logcat -d -v time", 120))
finish()
