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


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
adb("reverse", "tcp:3919", "tcp:3919")
info("설치", adb("install", "-r", "-g", "app.apk", timeout=240)[-200:])
shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")
shell("cmd media_session volume --stream 3 --set 12")
shell("settings put system screen_off_timeout 15000; svc power stayon false; locksettings set-disabled false")
shell(f"am start -W -n {APP}/.MainActivity")
until(lambda: said("open"), 60, 1)
time.sleep(3)
info("브라우저", [x[1] for x in said("open")][:1])
shot("01_page")
n = center("start audio")
info("단추", n)
tap(n) if n else shell("input tap 540 600")
time.sleep(3)
check("누르면 소리가 시작됨", said("playing"), [x[1] for x in heard_web()][-6:])
check("화면이 켜져 있을 때 소리", beeps(12, "화면 켜짐") >= 10)
for _ in range(4):
    time.sleep(8)
info("40초 뒤 화면(화면 꺼짐 시간 15초, 소리만)", re.search(r"mWakefulness=\w+", shell("dumpsys power"))[0])
shell("input keyevent 224; wm dismiss-keyguard")
time.sleep(2)
n = center("wake lock")
tap(n) if n else shell("input tap 540 1500")
time.sleep(2)
info("화면 켜 두기 요청", [x[1] for x in said("wakeLock")])
for _ in range(4):
    time.sleep(8)
info("화면 켜 두기를 부탁한 뒤 34초", re.search(r"mWakefulness=\w+", shell("dumpsys power"))[0])
info("잠금 목록", [l.strip()[:150] for l in shell("dumpsys power").splitlines() if "WAKE_LOCK" in l][:8])
shell("input keyevent 223")
time.sleep(2)
info("화면을 끈 뒤", [re.search(r"mWakefulness=\w+", shell("dumpsys power"))[0], [x[1] for x in heard_web()][-4:]])
a = beeps(20, "화면 끄고 바로 20초")
time.sleep(40)
b = beeps(20, "화면 끄고 1분 뒤 20초")
time.sleep(60)
c = beeps(20, "화면 끄고 2분 반 뒤 20초")
check("화면을 꺼도 소리가 이어짐", min(a, b, c) >= 17, [a, b, c])
shell("dumpsys battery unplug; dumpsys deviceidle force-idle")
time.sleep(10)
d = beeps(20, "깊은 잠 상태 20초")
info("깊은 잠", [shell("dumpsys deviceidle get deep"), d])
shell("dumpsys deviceidle unforce; dumpsys battery reset")
shell("input keyevent 224; wm dismiss-keyguard")
time.sleep(2)
shell("input keyevent 3")
time.sleep(3)
e = beeps(20, "홈으로 나간 뒤 20초")
time.sleep(40)
f = beeps(20, "홈으로 나가고 1분 뒤 20초")
check("다른 화면으로 가도 소리가 이어짐", min(e, f) >= 17, [e, f])
info("소리 기록", [l.strip()[:200] for l in shell("dumpsys audio").splitlines() if "mute" in l.lower() and "honest" in l.lower()][:8])
info("페이지가 남긴 말", [x[1] for x in heard_web()][-14:])
info("시스템이 남긴 말", [l[:220] for l in shell("logcat -d").splitlines() if re.search(r"(?i)hardening|background.*(audio|playback)|AudioHardening|audio.*muted", l)][-12:])
finish()
