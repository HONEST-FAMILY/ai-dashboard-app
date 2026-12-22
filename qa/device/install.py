import http.server
from lib import *

APKS = HERE + "/../../apks/"
PACKAGE = APP
SCREEN = APP + "/.watch.WatchInstallActivity"
serve = {"file": "watch-100.apk", "code": 200, "slow": 0, "cut": 0, "asked": 0}


class Device:
    def __init__(self, serial, tag):
        self.serial, self.tag = serial, tag

    def adb(self, *args, timeout=60):
        return run(["adb", "-s", self.serial, *args], timeout)

    def shell(self, command, timeout=60):
        return self.adb("shell", command, timeout=timeout)

    def shot(self, name):
        with open(OUT + name + ".png", "wb") as f:
            subprocess.run(["adb", "-s", self.serial, "exec-out", "screencap", "-p"], stdout=f, timeout=60)

    def nodes(self):
        said = ""
        for _ in range(4):
            said = self.shell("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml", 40)
            text = self.shell("cat /sdcard/u.xml")
            if "<hierarchy" in text:
                return [n.attrib for n in ET.fromstring(text[text.index("<hierarchy"):text.rindex(">") + 1]).iter("node")]
            time.sleep(0.6)
        info(self.tag + " 화면 읽기 실패", said[:120])
        return []

    def texts(self):
        return [t for t in (n.get("text") or n.get("content-desc") for n in self.nodes()) if t]

    def find(self, *words, rid=None):
        for n in self.nodes():
            label = n.get("text") or n.get("content-desc") or ""
            if rid and n.get("resource-id", "").endswith("/" + rid):
                return n
            if any(w.lower() in label.lower() for w in words):
                return n
        return None

    def tap(self, node):
        if not node:
            return False
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
        self.shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
        return True

    def booted(self, seconds=300):
        ok = until(lambda: self.shell("getprop sys.boot_completed") == "1", seconds, 2)
        until(lambda: "package:" in self.shell("pm path android"), 60, 2)
        return bool(ok)

    def focus(self):
        return self.shell("dumpsys window | grep -E 'mCurrentFocus' | head -1").strip()


phone = Device("emulator-5554", "폰")
watch = Device("emulator-5556", "워치")


class Files(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        serve["asked"] += 1
        data = open(APKS + serve["file"], "rb").read()
        self.send_response(serve["code"])
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        if serve["code"] != 200:
            return
        end = serve["cut"] or len(data)
        for i in range(0, end, 65536):
            self.wfile.write(data[i:min(end, i + 65536)])
            if serve["slow"]:
                time.sleep(serve["slow"])

    def log_message(self, *a):
        pass


threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 18941), Files).serve_forever, daemon=True).start()


def scroll(up=False):
    watch.shell("input swipe 227 130 227 330 250" if up else "input swipe 227 330 227 130 250")
    time.sleep(0.7)


def seek(*words, tries=16):
    seen = []
    for _ in range(tries):
        rows = watch.nodes()
        for n in rows:
            label = n.get("text") or n.get("content-desc") or ""
            if label and label not in seen:
                seen.append(label)
            if any(w.lower() == label.lower() for w in words):
                y = [int(v) for v in re.findall(r"\d+", n["bounds"])]
                if 60 < (y[1] + y[3]) // 2 < 400:
                    return n
        scroll()
    info("워치에서 못 찾음 " + "/".join(words), seen)
    return None


def picture(name):
    watch.shot(name)
    info(name, [f"{n.get('text') or n.get('content-desc')} {n['bounds']}{' v' if n.get('checked') == 'true' else ''}" for n in watch.nodes() if n.get("text") or n.get("content-desc")])


def begin():
    check("폰과 워치가 켜짐", phone.booted() and watch.booted(), [d.shell("getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.build.type").split("\n") for d in (phone, watch)])
    info("adb root", phone.adb("root"))
    time.sleep(3)
    phone.adb("wait-for-device")
    for port in (3919, 18939, 18941):
        phone.adb("reverse", f"tcp:{port}", f"tcp:{port}")
    phone.shell("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put system screen_off_timeout 1800000")
    phone.shell("wm size 1080x2340; wm density 480")
    watch.shell("settings put system screen_off_timeout 1800000; settings put global stay_on_while_plugged_in 7; input keyevent 224")
    for d in (phone, watch):
        info(d.tag + " 주소", d.shell("ip -4 addr show | grep inet").replace("\n", " "))
        info(d.tag + " 와이파이", d.shell("cmd wifi status | head -12").replace("\n", " | ")[:600])
    ip = watch_ip()
    info("폰에서 워치로", phone.shell(f"ping -c 2 -W 2 {ip}").split("\n")[-2:])
    info("폰 앱", phone.adb("install", "-r", "-g", APKS + "app.apk", timeout=240))
    phone.shell("logcat -c")


def watch_ip():
    m = re.search(r"inet (\d+\.\d+\.\d+\.\d+)", watch.shell("ip -4 addr show wlan0"))
    return m[1] if m else "0.0.0.0"


def look():
    begin()
    info("워치 앞 화면", watch.focus())
    picture("w00_first")
    info("개발자 옵션 여는 곳", watch.shell("cmd package resolve-activity --brief -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS; settings get global development_settings_enabled; settings get global adb_wifi_enabled").split("\n"))
    watch.shell("settings put global development_settings_enabled 1")
    info("열기", watch.shell("am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS"))
    time.sleep(3)
    info("워치 앞 화면", watch.focus())
    picture("w01_options")
    row = seek("Wireless debugging")
    picture("w02_row")
    if not check("워치 설정에 무선 디버깅이 있음", row):
        info("다른 길", watch.shell("dumpsys package | grep -i 'debug.*activity' | head -20"))
        return
    watch.tap(row)
    time.sleep(3)
    info("워치 앞 화면", watch.focus())
    picture("w03_wireless")
    phone.shell("logcat -c")
    info("설치 화면 열기", phone.shell(f"am start -n {SCREEN}"))
    time.sleep(3)
    phone.shot("p00_home")
    info("폰 글", phone.texts())
    for name in ("p01_wifi", "p02_options", "p03_switches", "p04_wireless"):
        phone.tap(phone.find(rid="watch_main"))
        time.sleep(1.5)
        phone.shot(name)
        info(name, phone.texts())
    row = watch.find("Wireless debugging", rid=None)
    toggles = [n for n in watch.nodes() if n.get("checkable") == "true"]
    info("스위치", toggles)
    watch.tap(toggles[0] if toggles else seek("Wireless debugging"))
    time.sleep(3)
    picture("w04_after_switch")
    if watch.shell("settings get global adb_wifi_enabled") != "1":
        row = seek("Always allow on this network", tries=5)
        watch.tap(row)
        time.sleep(1)
        picture("w05_always")
        watch.tap(seek("Allow", "OK", tries=6))
        time.sleep(3)
        picture("w06_allowed")
    check("워치 무선 디버깅이 켜짐", watch.shell("settings get global adb_wifi_enabled") == "1", watch.shell("getprop service.adb.tls.port; getprop persist.adb.wifi.guid; getprop persist.adb.tls_server.enable").split("\n"))
    time.sleep(4)
    phone.shot("p05_seen")
    check("폰이 워치를 저절로 봄", phone.find("켜진 걸 확인했어요"), phone.shell("logcat -d -s WatchInstall | tail -12").split("\n"))
    phone.tap(phone.find(rid="watch_main"))
    time.sleep(1.5)
    phone.shot("p06_new_device")
    info("p06", phone.texts())
    row = seek("Pair new device")
    picture("w07_pair_row")
    watch.tap(row)
    time.sleep(4)
    picture("w08_code")
    phone.shot("p07_code")
    info("p07", phone.texts())
    info("폰 기록", phone.shell("logcat -d -s WatchInstall | tail -20").split("\n"))


part = sys.argv[1]
try:
    globals()[part]()
finally:
    open(OUT + "watch_logcat.txt", "w").write(watch.shell("logcat -d -v time", 120))
    info("앱 오류", phone.shell("logcat -d | grep -E 'FATAL|AndroidRuntime' | tail -12").split("\n"))
finish()
