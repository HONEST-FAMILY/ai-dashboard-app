from lib import *

WEB = "http://127.0.0.1:3919"


def heard_web():
    return json.loads(urllib.request.urlopen(WEB + "/heard", timeout=10).read())


def said(text):
    return [x for x in heard_web() if text in x[1]]


def center(text):
    for n in nodes():
        if text in (n.get("text") or "") + (n.get("content-desc") or ""):
            return n
    return None


def beeps(seconds, name):
    rec = Recorder()
    time.sleep(seconds)
    x = rec.stop() if "stop" in dir(rec) else rec.done()
    x = np.asarray(x, dtype=np.float32)
    got = pips(x, 880, 1200)
    info(name, f"{seconds}초 동안 삑 {len(got)}번 · 가장 큰 소리 {round(float(np.max(np.abs(x))) if len(x) else 0)}")
    return len(got)


MODE = os.environ.get("MODE", "plain")


def wake_up():
    shell("input keyevent 224; wm dismiss-keyguard")
    time.sleep(1.5)


def wakefulness():
    return re.search(r"mWakefulness=\w+", shell("dumpsys power"))[0]


def mine():
    return [n for n in notices() if n["channel"] == "stretch_run"]


def edge(node):
    at = [int(v) for v in re.findall(r"\d+", node.get("bounds"))]
    y = (at[1] + at[3]) // 2
    return y, y + 420


def press_notice(word):
    n = None
    for _ in range(4):
        shell("cmd statusbar expand-notifications")
        time.sleep(2.5)
        n = center(word)
        if n:
            break
        info("단추가 접혀 있음", [t for t in texts() if t][:14])
        head = next((x for x in nodes() if (x.get("text") or "").replace("멈춤 · ", "").startswith("move ")), None)
        if head:
            shell("input swipe 540 {0} 540 {1} 350".format(*edge(head)))
            time.sleep(1.5)
            n = center(word)
            if n:
                break
        shell("cmd statusbar collapse")
        time.sleep(1.5)
    shot("shade_" + ("toggle" if word != "끝내기" else "end"))
    done = tap(n) if n else False
    time.sleep(1)
    shell("cmd statusbar collapse")
    return done


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
shell("svc power stayon true; settings put system screen_off_timeout 1800000; locksettings set-disabled true")
adb("reverse", "tcp:3919", "tcp:3919")
info("설치", adb("install", "-r", "-g", "app.apk", timeout=240)[-200:])
shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")
shell("cmd media_session volume --stream 3 --set 12")
wake_up()
shell(f"am start -W -n {APP}/.MainActivity")
until(lambda: said("open"), 60, 1)
time.sleep(4)
info("브라우저", [x[1] for x in said("open")][:1])
wake_up()
shot("01_page")
shell("input tap 540 520")
until(lambda: said("playing"), 12, 0.5)
check("누르면 소리가 시작됨", said("playing"), [x[1] for x in heard_web()][-6:])
check("화면이 켜져 있을 때 소리", beeps(8, "화면 켜짐") >= 6)
if MODE == "guide":
    info("알림", mine())
    check("진행 알림에 멈추기와 끝내기", len(mine()) == 1 and actions(1781) == ["멈추기", "끝내기"], actions(1781))
    s = shell(f"dumpsys activity services {APP}")
    check("뒤에서도 도는 서비스", "StretchGuide" in s and "isForeground=true" in s[s.find("StretchGuide"):], re.findall(r"types=\S+", s)[:3])
shell("svc power stayon false; settings put system screen_off_timeout 15000")
time.sleep(27)
info("27초 뒤 화면(화면 꺼짐 시간 15초, 소리만)", wakefulness())
if MODE == "plain":
    wake_up()
    shell("input tap 540 1300")
    time.sleep(2)
    info("화면 켜 두기 요청", [x[1] for x in said("wakeLock")])
    time.sleep(27)
    check("화면 켜 두기를 부탁하면 꺼지지 않음", "Awake" in wakefulness(), wakefulness())
shell("input keyevent 223")
time.sleep(2)
info("화면을 끈 뒤", [wakefulness(), [x[1] for x in heard_web()][-4:]])
a = beeps(15, "화면 끄고 바로 15초")
time.sleep(45)
b = beeps(15, "화면 끄고 1분 뒤 15초")
time.sleep(50)
c = beeps(15, "화면 끄고 2분 뒤 15초")
check("화면을 꺼도 소리가 이어짐", min(a, b, c) >= 13, [a, b, c])
shell("dumpsys battery unplug; dumpsys deviceidle force-idle")
time.sleep(8)
d = beeps(15, "깊은 잠 상태 15초")
info("깊은 잠", [shell("dumpsys deviceidle get deep"), d])
if MODE == "guide":
    check("깊은 잠에서도 소리가 이어짐", d >= 13, d)
    first = mine()
    time.sleep(17)
    check("화면이 꺼져도 알림의 동작 이름이 바뀜", first and mine() and first[0]["title"] != mine()[0]["title"], [first, mine()])
shell("dumpsys deviceidle unforce; dumpsys battery reset")
shell("svc power stayon true; settings put system screen_off_timeout 1800000")
wake_up()
shell("input keyevent 3")
time.sleep(3)
e = beeps(15, "홈으로 나간 뒤 15초")
time.sleep(40)
f = beeps(15, "홈으로 나가고 1분 뒤 15초")
check("다른 화면으로 가도 소리가 이어짐", min(e, f) >= 13, [e, f])
if MODE == "guide":
    check("알림에서 멈추기", press_notice("멈추기") and until(lambda: "멈춤" in (mine() or [{"title": ""}])[0]["title"], 6, 0.5), [mine(), [x[1] for x in heard_web()][-4:]])
    check("멈추면 조용함", beeps(6, "멈춘 뒤 6초") == 0)
    check("알림에서 이어서", press_notice("이어서") and until(lambda: mine() and "멈춤" not in mine()[0]["title"], 6, 0.5), [mine(), [x[1] for x in heard_web()][-4:]])
    check("이어서 하면 다시 소리", beeps(8, "이어서 한 뒤 8초") >= 6)
    check("알림에서 끝내기", press_notice("끝내기") and until(lambda: not mine(), 6, 0.5), mine())
    s = shell(f"dumpsys activity services {APP}")
    check("끝내면 서비스도 사라짐", "StretchGuide" not in s, s[:300])
    check("끝내면 조용함", beeps(5, "끝낸 뒤 5초") == 0)


def guide_up():
    return "StretchGuide" in shell(f"dumpsys activity services {APP}")


def start_again():
    was = len(said("playing"))
    wake_up()
    shell(f"am force-stop {APP}")
    n = len(said("open"))
    shell(f"am start -W -n {APP}/.MainActivity")
    until(lambda: len(said("open")) > n, 60, 1)
    time.sleep(4)
    wake_up()
    shell("input tap 540 520")
    return until(lambda: len(said("playing")) > was, 12, 0.5) and until(lambda: len(mine()) == 1, 8, 0.5)


if MODE == "guide":
    check("다시 시작", start_again(), [mine(), [x[1] for x in heard_web()][-5:]])
    check("한 화면 안에서 주소만 바뀌어도 알림이 남음", guide_up() and len(mine()) == 1, mine())
    n = len(said("open"))
    shell("wm size 1768x2208; wm density 360")
    time.sleep(4)
    shot("40_unfolded")
    g = beeps(8, "화면을 펼친 뒤 8초")
    shell("wm size reset; wm density reset")
    time.sleep(4)
    shot("41_folded")
    h = beeps(8, "다시 접은 뒤 8초")
    check("화면을 펼치고 접어도 소리가 이어짐", min(g, h) >= 6 and len(said("open")) == n, [g, h, n, len(said("open"))])
    check("펼치고 접어도 알림이 그대로", guide_up() and len(mine()) == 1 and "멈춤" not in mine()[0]["title"], mine())
    n = len(said("open"))
    shell(f"am start -n {APP}/.MainActivity --es open_url http://localhost:3919/schedule?guide")
    info("다른 화면을 연 뒤", [until(lambda: len(said("open")) > n, 20, 0.5), [x[1] for x in heard_web()][-4:]])
    check("다른 화면을 열면 알림도 사라짐", until(lambda: not mine() and not guide_up(), 8, 0.5), mine())
    check("다른 화면을 열면 조용함", beeps(5, "다른 화면을 연 뒤 5초") == 0)
    check("한 번 더 시작", start_again(), mine())
    for _ in range(4):
        shell("input keyevent 4")
        time.sleep(1.5)
        if "MainActivity" not in shell("dumpsys activity activities | grep -m1 topResumedActivity"):
            break
    time.sleep(2)
    info("뒤로 나간 뒤", shell(f"dumpsys activity activities | grep -c {APP}/.MainActivity"))
    check("뒤로 나가 닫으면 조용함", beeps(6, "앱을 닫은 뒤 6초") == 0)
    check("닫으면 알림도 서비스도 없음", not mine() and not guide_up(), mine())
info("소리 기록", [l.strip()[:200] for l in shell("dumpsys audio").splitlines() if "mute" in l.lower() and "honest" in l.lower()][:8])
info("페이지가 남긴 말", [x[1] for x in heard_web() if not x[1].startswith("at ")][-24:])
info("시스템이 남긴 말", [l[:220] for l in shell("logcat -d").splitlines() if re.search(r"(?i)hardening|background.*(audio|playback)|audio.*muted|FATAL EXCEPTION|ForegroundServiceStart", l)][-12:])
finish()
