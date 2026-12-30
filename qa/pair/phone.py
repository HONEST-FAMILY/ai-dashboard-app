import http.server, json, os, re, subprocess, sys, threading, time, urllib.parse

S = "emulator-5554"
PKG = "com.honestfamily.dashboard"
OUT = os.environ.get("OUT", "out/")
PAGE = """<!doctype html><meta charset=utf-8><title>시험</title><body>시험 화면<script>
const say = (w) => fetch('/said?w=' + encodeURIComponent(w));
const go = (n) => { try { const t = typeof AndroidApp.watchChanged; for (let i = 0; i < n; i++) AndroidApp.watchChanged(); say(n + ' ' + t) } catch (e) { say('bad ' + e) } };
go(1); setTimeout(() => go(40), 1500); setTimeout(() => say('end'), 9000);
</script>"""
said, bad = [], []


class Web(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        if u.path == "/said":
            said.append(urllib.parse.parse_qs(u.query).get("w", [""])[0])
        out = PAGE.encode()
        self.send_response(200)
        self.send_header("content-type", "text/html; charset=utf-8")
        self.send_header("content-length", str(len(out)))
        self.end_headers()
        self.wfile.write(out)

    do_POST = do_GET

    def log_message(self, *a):
        pass


def sh(command, timeout=60):
    try:
        p = subprocess.run(["adb", "-s", S, "shell", command], capture_output=True, text=True, timeout=timeout)
        return (p.stdout + p.stderr).strip()
    except subprocess.TimeoutExpired:
        return "TIMEOUT"


def check(name, ok, detail=""):
    if not ok:
        bad.append(name)
    print(("PASS " if ok else "FAIL ") + name + f" | {detail}", flush=True)


def until(test, seconds, step=0.5):
    end = time.time() + seconds
    while time.time() < end:
        got = test()
        if got:
            return got
        time.sleep(step)


threading.Thread(target=http.server.ThreadingHTTPServer(("0.0.0.0", 18930), Web).serve_forever, daemon=True).start()
check("가상 폰이 켜짐", until(lambda: sh("getprop sys.boot_completed", 20) == "1", 300, 2))
p = subprocess.run(["adb", "-s", S, "install", "-r", "-g", "apk/phone.apk"], capture_output=True, text=True, timeout=240)
check("폰 앱 설치", "Success" in p.stdout, (p.stdout + p.stderr)[-80:])
print(sh(f"dumpsys package {PKG} | grep -m2 -E 'versionName|versionCode'"))
for turn in (1, 2):
    said.clear()
    sh(f"am force-stop {PKG}")
    sh("logcat -c; logcat -b crash -c; input keyevent 224; wm dismiss-keyguard")
    sh(f"am start -W -n {PKG}/.MainActivity")
    got = until(lambda: "end" in said, 90)
    check(f"{turn}번째: 화면이 워치에 알리라고 해도 그대로 돎", got and said[:2] == ["1 function", "40 function"], said)
    time.sleep(3)
    crash = sh("logcat -d -b crash")
    check(f"{turn}번째: 앱이 꺼지지 않음", sh(f"pidof {PKG}") and PKG not in crash, crash[-400:])
who = sh(f"dumpsys package {PKG} | grep -B4 -A4 'wearable.REQUEST_RECEIVED'")
check("워치 심부름을 받을 자리가 설치돼 있음", "WatchErrandService" in who, who[:300])
with open(OUT + "phone.png", "wb") as f:
    subprocess.run(["adb", "-s", S, "exec-out", "screencap", "-p"], stdout=f, timeout=60)
open(OUT + "logcat_phone.txt", "w").write(sh("logcat -d -v time", 120))
print(f"== {len(bad)} fail")
sys.exit(1 if bad else 0)
