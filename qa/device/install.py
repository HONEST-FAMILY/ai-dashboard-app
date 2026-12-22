import hashlib
import http.server
from lib import *

APKS = HERE + "/../../apks/"
PUBLIC = HERE + "/../../public/"
SCREEN = APP + "/.watch.WatchInstallActivity"
SETTINGS = "com.google.android.apps.wearable.settings"
OPTIONS = "am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS"
KEY = f"/data/data/{APP}/no_backup/watch/phone_key"
LOST = re.compile(r"device offline|device '[^']*' not found|device unauthorized|error: closed|no devices")
serve = {"file": "watch-100.apk", "code": 200, "hold": 0, "cut": 0, "asked": 0}


def quick(args, timeout):
    try:
        return run(args, timeout)
    except subprocess.TimeoutExpired:
        return "timeout"


class Device:
    def __init__(self, port, tag):
        self.port, self.tag, self.serial = port, tag, f"emulator-{port}"
        self.names = [self.serial, f"127.0.0.1:{port + 1}"]
        self.given_up = 0

    def raw(self, *args, timeout=60):
        try:
            return run(["adb", "-s", self.serial, *args], timeout)
        except subprocess.TimeoutExpired:
            return "timeout"

    def adb(self, *args, timeout=60):
        said = self.raw(*args, timeout=timeout)
        if LOST.search(said[:300]) and self.back(said):
            said = self.raw(*args, timeout=timeout)
        return said

    def alive(self):
        for name in self.names:
            if quick(["adb", "-s", name, "get-state"], 20) == "device":
                self.serial = name
                return True
        return False

    def back(self, why):
        if time.time() < self.given_up:
            return False
        begin, tried = time.time(), []
        ways = [("기다림", []), ("reconnect", ["adb", "reconnect", "offline"]), ("새로 켬", ["adb", "kill-server"])]
        for name, command in ways:
            said = quick(command, 30) if command else ""
            if "kill-server" in command:
                quick(["adb", "start-server"], 30)
            ok = until(self.alive, 10, 1)
            tried.append(f"{name}: {said[:80]} {'됨' if ok else quick(['adb', 'devices'], 20)[24:200]}")
            if ok:
                if "kill-server" in command:
                    until(phone.alive, 30, 1)
                    forward()
                break
        info(self.tag + " 시험 줄 다시 잇기", [why[:60], f"{time.time() - begin:.0f}초", self.serial, tried])
        if self.alive():
            return True
        quick(["adb", "-s", self.names[0], "emu", "screenrecord", "screenshot", OUT], 20)
        self.given_up = time.time() + 90
        return False

    def shell(self, command, timeout=60):
        return self.adb("shell", command, timeout=timeout)

    def shot(self, name):
        with open(OUT + name + ".png", "wb") as f:
            try:
                subprocess.run(["adb", "-s", self.serial, "exec-out", "screencap", "-p"], stdout=f, stderr=subprocess.DEVNULL, timeout=60)
            except subprocess.TimeoutExpired:
                info(self.tag + " 사진 실패", name)

    def nodes(self, tries=4):
        said = ""
        for _ in range(tries):
            said = self.shell("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml", 40)
            text = self.shell("cat /sdcard/u.xml")
            if "<hierarchy" in text:
                rows = [dict(n.attrib) for n in ET.fromstring(text[text.index("<hierarchy"):text.rindex(">") + 1]).iter("node")]
                for row in rows:
                    for part in ("text", "content-desc"):
                        row[part] = row.get(part, "").replace("\u00a0", " ")
                return rows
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

    def front(self):
        return self.shell("dumpsys activity activities | grep -m1 -E 'ResumedActivity'").strip()

    def ip(self):
        m = re.search(r"inet (\d+\.\d+\.\d+\.\d+)", self.shell("ip -4 addr show wlan0"))
        return m[1] if m else None


phone = Device(5554, "폰")
watch = Device(5556, "워치")


def forward():
    for port in (3919, 18939, 18941):
        phone.raw("reverse", f"tcp:{port}", f"tcp:{port}")


class Files(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        serve["asked"] += 1
        data = open(APKS + serve["file"], "rb").read()
        self.send_response(serve["code"])
        self.send_header("Content-Length", str(len(data) if serve["code"] == 200 else 0))
        self.end_headers()
        if serve["code"] != 200:
            return
        end = serve["cut"] or len(data)
        for i in range(0, end, 65536):
            self.wfile.write(data[i:min(end, i + 65536)])
            if serve["hold"] and i * 100 >= end * serve["hold"]:
                until(lambda: not serve["hold"], 1, 0.1)
        if serve["cut"]:
            self.close_connection = True
            self.connection.close()

    def log_message(self, *a):
        pass


threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 18941), Files).serve_forever, daemon=True).start()


def scroll(up=False):
    watch.shell("input swipe 227 130 227 330 250" if up else "input swipe 227 330 227 130 250")
    time.sleep(0.7)


def seek(*words, tries=16, part=None):
    seen = []
    for _ in range(tries):
        for n in watch.nodes():
            label = n.get("text") or n.get("content-desc") or ""
            if label and label not in seen:
                seen.append(label)
            if any(w.lower() == label.lower() for w in words) or (part and re.search(part, label, re.I)):
                y = [int(v) for v in re.findall(r"\d+", n["bounds"])]
                if 60 < (y[1] + y[3]) // 2 < 400:
                    return n
        scroll()
    info("워치에서 못 찾음 " + "/".join(words), seen)
    return None


def picture(name):
    watch.shot(name)
    info(name, [f"{n.get('text') or n.get('content-desc')} {n['bounds']}{' v' if n.get('checked') == 'true' else ''}" for n in watch.nodes() if n.get("text") or n.get("content-desc")])


SIZES = {"phone": ("1080x2340", 480), "fold": ("1500x1700", 320)}


def size(kind):
    wide, dots = SIZES[kind]
    phone.shell(f"wm size {wide}; wm density {dots}")
    time.sleep(3)


def both(name):
    phone.shot(name)


def unfold(name):
    other = "fold" if SIZE == "phone" else "phone"
    size(other)
    phone.shot(name + "_" + other)
    seen = phone.texts()
    size(SIZE)
    return seen, phone.texts()


def begin(public=None):
    check("폰과 워치가 켜짐", phone.booted() and watch.booted(), [d.shell("getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.build.type").split("\n") for d in (phone, watch)])
    info("adb root", phone.adb("root"))
    time.sleep(3)
    phone.adb("wait-for-device")
    if not public:
        forward()
    phone.shell("settings put global hide_error_dialogs 1; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put system screen_off_timeout 1800000")
    size(SIZE)
    info("워치 디버깅 스위치", watch.shell("settings get global adb_enabled; getprop persist.sys.usb.config; getprop ro.adb.secure; getprop init.svc.adbd").split("\n"))
    watch.shell("settings put global development_settings_enabled 1; settings put global adb_enabled 1; settings put system screen_off_timeout 1800000; settings put global stay_on_while_plugged_in 7; input keyevent 224")
    time.sleep(3)
    info("워치 디버깅을 켠 뒤", watch.shell("settings get global adb_enabled; getprop init.svc.adbd").split("\n"))
    check("워치가 와이파이에 연결됨", join(), watch.ip())
    check("폰이 와이파이에 연결됨", until(phone.ip, 30, 1), phone.ip())
    networks()
    info("폰에서 워치로", phone.shell(f"ping -c 2 -W 2 {watch.ip()}").split("\n")[-2:])
    info("폰이 돌릴 수 있는 앱", phone.shell("getprop ro.product.cpu.abilist"))
    info("폰 앱", phone.adb("install", "-r", *([public] if public else ["-g", APKS + "app.apk"]), timeout=400)[-300:])
    phone.shell("logcat -b all -G 8M; logcat -b all -c")


def networks():
    said = phone.shell("dumpsys connectivity | grep -E 'Active default network|NetworkAgentInfo\\{network'")
    info("폰의 통신망", [re.sub(r"\s+", " ", l)[:150] + (" VALIDATED" if "VALIDATED" in l else "") for l in said.split("\n")[:6]])
    return said


def join():
    for _ in range(5):
        if watch.ip():
            return True
        info("워치 와이파이 잇기", watch.shell("settings put global cw_disable_wifimediator 1; cmd wifi set-wifi-enabled enabled; cmd wifi connect-network AndroidWifi open")[:300])
        until(watch.ip, 25, 1)
    info("보이는 와이파이", watch.shell("cmd wifi start-scan; sleep 4; cmd wifi list-scan-results; cmd wifi list-networks; cmd wifi status | head -8").split("\n")[:24])
    return bool(watch.ip())


def on_watch():
    return watch.shell("settings get global adb_wifi_enabled") == "1"


def wireless(on, name=None):
    if on_watch() == on and name is None:
        return True
    watch.shell(f"input keyevent 224; am force-stop {SETTINGS}; {OPTIONS}")
    time.sleep(3)
    watch.tap(seek("Wireless debugging"))
    time.sleep(2.5)
    toggle = next((n for n in watch.nodes() if n.get("checkable") == "true"), None)
    if not toggle:
        picture("w_no_toggle")
        return False
    if (toggle.get("checked") == "true") != on:
        watch.tap(toggle)
        time.sleep(2.5)
    if on and not on_watch():
        if name:
            picture(name + "_ask")
        always = seek("Always allow on this network", tries=4)
        if always:
            watch.tap(always)
            time.sleep(0.8)
        yes = seek("Allow", "OK", "Turn on", tries=6)
        if name:
            picture(name + "_allow")
        watch.tap(yes)
        time.sleep(2)
    if name:
        picture(name)
    return bool(until(lambda: on_watch() == on, 12, 0.5))


def read_code():
    words = watch.texts()
    whole = " ".join(words)
    code = re.search(r"(?<![\d.:])(\d{6})(?![\d.:])", whole)
    place = re.search(r"(\d+\.\d+\.\d+\.\d+):(\d+)", whole)
    if not code or not place:
        info("워치 숫자 화면을 못 읽음", words)
        return None, None, None
    return code[1], place[1], place[2]


def ask_code(name=None):
    watch.tap(seek("Pair new device", part="^pair (new|device)"))
    until(lambda: read_code()[0], 15, 1)
    if name:
        picture(name)
    return read_code()


def screen():
    phone.shell(f"am start -n {SCREEN}")
    until(title, 40, 0.5)
    time.sleep(0.6)


def title():
    n = phone.find(rid="watch_title")
    return n.get("text") if n else ""


def titled(*words, seconds=30):
    got = until(lambda: next((t for t in [title()] if any(w in t for w in words)), None), seconds, 0.4)
    return got


def press(rid="watch_main"):
    phone.tap(phone.find(rid=rid))
    time.sleep(1.2)


def notes():
    return [l for l in phone.shell("logcat -d -v raw -s WatchInstall").split("\n") if l and not l.startswith("---")]


def story(name):
    info(name, notes()[-60:])


def version():
    m = re.search(r"versionCode=(\d+)", watch.shell(f"dumpsys package {APP} | grep versionCode"))
    return int(m[1]) if m else 0


def film(name, words, seconds):
    end, i, done = time.time() + seconds, 0, None
    marks = "done, opened"
    before = sum(marks in n for n in notes())
    while time.time() < end:
        phone.shot(f"{name}_{i:02d}")
        i += 1
        last = notes()
        if sum(marks in n for n in last) > before or (last and re.match(r"[A-Z_]{5,}:", last[-1])):
            break
    return titled(*words, seconds=20)


def to_code(prefix):
    for page in ("wifi", "options", "switches", "wireless"):
        press()
        if prefix:
            both(f"{prefix}_{page}")
    return title()


def digits(text):
    phone.shell(f"input text {text}; input tap 540 370" if SIZE == "phone" else f"input text {text}; input tap 750 300")


def busy(seconds=8):
    write = "while :; do dd if=/dev/zero of=/data/local/tmp/load{0} bs=1048576 count=48 conv=fsync; done"
    watch.shell(" ".join(f"(timeout {seconds} sh -c '{write.format(i)}'; rm -f /data/local/tmp/load{i}) < /dev/null > /dev/null 2>&1 &" for i in (1, 2, 3)))


def refused(after):
    said = watch.shell("logcat -d -v time -s adbd AdbDebuggingManager").split("\n")
    at = max((i for i, l in enumerate(said) if after in l), default=-1)
    return sum("CERTIFICATE_VERIFY_FAILED" in l for l in said[at + 1:])


def said_since(word):
    said = notes()
    at = max((i for i, n in enumerate(said) if n.startswith(word)), default=len(said))
    return said[at:]


def connects(said):
    linked = next((i for i, n in enumerate(said) if n.startswith("cmd ")), len(said))
    return sum(n.startswith("open ") for n in said[:linked])


def first(before=None):
    wireless(True)
    screen()
    to_code(None)
    until(lambda: phone.find("켜진 걸 확인했어요"), 30, 0.5)
    press()
    code, _, _ = ask_code()
    titled("뜬 숫자", seconds=25)
    until(lambda: phone.find("워치를 찾았어요"), 12, 0.5)
    if before:
        before()
    digits(code)


def ended(*more, seconds=150):
    return titled("앱이 열렸어요", "설치했어요", *more, seconds=seconds)


def leave_screen():
    press("watch_back")
    if "WatchInstallActivity" in phone.front():
        press("watch_back")


def turned_off(seconds=20):
    return until(lambda: not on_watch(), seconds, 0.5)


def installed(name, want):
    check(f"{name}: 워치에 깔린 번호 {want}", version() == want, version())
    check(f"{name}: 워치에서 앱이 열림", "WorkoutActivity" in watch.front(), watch.front()[-90:])


def pair_again(rounds):
    phone.shell(f"am force-stop {APP}; rm -f {KEY}")
    wireless(True)
    screen()
    press()
    done = titled("워치가 이 폰을 잊었어요", seconds=60)
    check("열쇠가 달라지면 다시 맞추라고 함", done, done)
    asked = [n for n in said_since("phone ") if n.startswith(("open ", "FORGOTTEN"))]
    check("오래전에 잊은 워치에는 한 번만 물어보고 바로 말함", len(asked) == 2 and asked[1].startswith("FORGOTTEN"), asked)
    both("c02_forgotten")
    story("잊은 워치 기록")
    press()
    info("다시 맞추기 화면", title())
    wireless(True, "w06_again")
    code, place, port = ask_code("w07_again_code")
    titled("뜬 숫자", seconds=25)
    until(lambda: phone.find("워치를 찾았어요"), 12, 0.5)
    digits(code)
    done = titled("앱이 열렸어요", "설치했어요", "최신 앱", seconds=120)
    check("다시 맞추면 이어서 됨", done, done)
    both("c03_again")
    story("다시 맞춘 기록")
    info("남아 있던 옛 주소", [n for n in notes() if n.startswith("closed ") or " (2) " in n])
    info("맞춘 뒤 워치가 새 열쇠를 거절한 횟수", refused("Pairing succeeded"))
    press()

    for i, load in enumerate(rounds, 1):
        phone.shell(f"am force-stop {APP}; rm -rf /data/data/{APP}/no_backup/watch")
        first(load)
        done = titled("앱이 열렸어요", "설치했어요", "최신 앱", "잊었어요", seconds=120)
        said = said_since("paired with")
        name = "저장 공간이 바쁜 워치도" if load else "평소의 워치도"
        check(f"{name} 맞춘 뒤 바로 이어서 됨 {i}", done and "잊었" not in done and not any(n.startswith("FORGOTTEN") for n in said), done or title())
        info("맞춘 뒤 연결해 본 횟수", [connects(said), "워치가 거절한 횟수", refused("Pairing succeeded")])
        if i == 1:
            story("맞춘 뒤 기록")
        press()


def again():
    begin()
    serve["file"] = "watch-101.apk"
    first()
    done = ended()
    check("처음 맞추고 설치까지 됨", done, done or title())
    installed("첫 설치", 101)
    info("맞춘 뒤 연결해 본 횟수", [connects(said_since("paired with")), "워치가 거절한 횟수", refused("Pairing succeeded")])
    press()
    pair_again([None, busy, None, busy, busy])


def frames():
    said = phone.shell("dumpsys window windows").split("\n")
    at = next((i for i, l in enumerate(said) if "Window #" in l and "WatchInstallActivity" in l), len(said))
    return [l.strip()[:170] for l in said[at:at + 70] if re.search(r"frame|cutout", l, re.I)][:6]


def published():
    names = json.load(open(PUBLIC + "version.json", encoding="utf8"))
    want = names["watch"]["code"]
    info("공개된 번호", names)
    begin(PUBLIC + "ai-dashboard.apk")
    watch.shell("logcat -b all -G 8M; logcat -b all -c")
    said = re.sub(r"\s+", " ", phone.shell(f"dumpsys package {APP} | grep -E 'versionCode=|versionName=|pkgFlags='"))
    if not check("폰에 공개된 앱이 깔림", f"versionCode={names['phone']['code']} " in said and f"versionName={names['phone']['name']}" in said and "DEBUGGABLE" not in said, said):
        return
    check("시작할 때 워치에 앱이 없음", version() == 0, version())
    wireless(False)

    phone.shell(f"am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {APP}/.MainActivity")
    until(lambda: phone.find(rid="permission_allow_button"), 20, 1)
    both("p00_app_asks")
    phone.tap(phone.find(rid="permission_allow_button"))
    time.sleep(8)
    both("p00_app")
    info("앱을 열면", phone.texts()[:20])
    check("아이콘으로 앱이 열림", "MainActivity" in phone.front(), phone.front()[-90:])

    screen()
    info("화면 자리", frames())
    check("설치 화면이 처음 쓰는 모습으로 열림", title() == "워치에 앱 설치", phone.texts())
    both("p01_home")
    info("켜는 화면까지", to_code("p02"))
    check("워치에서 무선 디버깅을 켬", wireless(True, "w01_on"))
    check("폰이 켜진 워치를 저절로 봄", until(lambda: phone.find("켜진 걸 확인했어요"), 30, 0.5), title())
    both("p03_seen")
    press()
    both("p04_device")
    code, place, port = ask_code("w02_code")
    check("워치에 숫자가 뜨면 폰이 저절로 숫자 적는 화면으로 감", titled("뜬 숫자", seconds=25), title())
    check("폰이 워치를 찾았다고 말함", until(lambda: phone.find("워치를 찾았어요"), 12, 0.5), phone.texts())
    both("p05_code")
    start = time.time()
    digits(code)
    done = film("p06_run", ["앱이 열렸어요", "설치했어요"], 150)
    check("숫자를 적으면 깃허브의 공개 파일로 설치까지 끝남", done and "열렸어요" in done, f"{done or title()} {time.time() - start:.0f}초")
    both("p07_done")
    picture("w05_app")
    story("설치 기록")
    installed("공개된 앱", want)
    there = watch.shell(f"sha256sum $(pm path {APP} | head -1 | cut -d: -f2)")[:64]
    ours = hashlib.sha256(open(PUBLIC + "ai-dashboard-watch.apk", "rb").read()).hexdigest()
    check("워치에 깔린 파일이 공개된 파일과 똑같음", there == ours, [there[:16], ours[:16]])
    check("끝나면 워치 무선 디버깅이 꺼짐", turned_off(), watch.shell("settings get global adb_wifi_enabled"))
    press()
    check("끝내기를 누르면 앱으로 돌아감", "MainActivity" in phone.front(), phone.front()[-90:])

    stamp = watch.shell(f"dumpsys package {APP} | grep lastUpdateTime")
    wireless(True)
    screen()
    check("두 번째는 업데이트 화면으로 열림", "업데이트" in title(), phone.texts())
    both("p08_update")
    press()
    done = titled("최신 앱", "열렸어요", "설치했어요", seconds=90)
    check("두 번째는 이미 최신 앱이 있다고 함", done and "최신 앱" in done, done or title())
    both("p09_same")
    story("두 번째 기록")
    check("두 번째에는 다시 깔지 않음", version() == want and watch.shell(f"dumpsys package {APP} | grep lastUpdateTime") == stamp, [version(), stamp.strip()])
    check("두 번째도 끝나면 워치 무선 디버깅이 꺼짐", turned_off(), watch.shell("settings get global adb_wifi_enabled"))
    press()

    info("워치 앱을 띄워 둔 모습", watch.front()[-90:])
    broken = [l.strip() for l in watch.shell("logcat -b events -b crash -d | grep -E 'am_crash|am_anr|FATAL EXCEPTION|Process: '").split("\n") if l.strip()]
    check("워치에서도 우리 앱이 멈추거나 꺼진 적이 없음", not any(APP in l for l in broken), broken[-4:])
    check("시험용 파일은 한 번도 쓰지 않음", serve["asked"] == 0, serve["asked"])


def auto():
    begin()
    check("시작할 때 워치에 앱이 없음", version() == 0, version())
    wireless(False)
    screen()
    both("a00_home")
    info("첫 화면", phone.texts())
    info("켜는 화면까지", to_code("a01"))
    check("켜기 전에는 켜졌다고 하지 않음", not phone.find("켜진 걸 확인했어요"))
    if not check("워치에서 무선 디버깅을 켬", wireless(True, "w01_on"), watch.shell("getprop service.adb.tls.port; getprop persist.adb.wifi.guid").split("\n")):
        return
    since = time.time()
    check("폰이 켜진 워치를 저절로 봄", until(lambda: phone.find("켜진 걸 확인했어요"), 30, 0.5), f"{time.time() - since:.0f}초 안")
    both("a02_seen")
    press()
    both("a03_device")
    code, place, port = ask_code("w02_code")
    info("워치 숫자 화면", [code, place, port, watch.ip()])
    if not code:
        return
    check("워치에 숫자가 뜨면 폰이 저절로 숫자 적는 화면으로 감", titled("뜬 숫자", seconds=25), title())
    check("폰이 워치를 찾았다고 말함", until(lambda: phone.find("워치를 찾았어요"), 12, 0.5), phone.texts())
    both("a04_code")
    digits(code[:2])
    time.sleep(0.6)
    _, seen = unfold("a04_turned")
    check("접었다 펴도 적던 숫자와 화면이 그대로", any("뜬 숫자를" in t for t in seen) and code[:2] in seen, seen)
    phone.shell("input keyevent 3")
    time.sleep(2)
    phone.shell(f"am start -n {SCREEN}")
    titled("뜬 숫자", seconds=20)
    found = until(lambda: phone.find("워치를 찾았어요"), 15, 0.5)
    seen = phone.texts()
    check("다른 앱에 다녀와도 적던 숫자가 그대로고 워치를 다시 찾음", found and code[:2] in seen, seen)
    phone.shell("input keyevent 67; input keyevent 67")
    digits("".join(str((int(c) + 1) % 10) for c in code))
    check("틀린 숫자는 한 문장으로 알려 주고 다시 적게 함", until(lambda: phone.find("숫자가 달라요"), 25, 0.5), title())
    both("a05_wrong")
    picture("w03_after_wrong")
    story("틀린 숫자 기록")
    again, _, _ = read_code()
    if not again:
        again, _, _ = ask_code("w04_code_again")
        titled("뜬 숫자", seconds=20)
    info("숫자가 그대로인가", [code, again])
    since = time.time()
    digits(again)
    done = film("a06_run", ["앱이 열렸어요", "설치했어요"], 150)
    check("맞는 숫자로 이어서 설치까지 끝남", done, f"{done} {time.time() - since:.0f}초")
    story("첫 설치 기록")
    both("a07_done")
    info("끝 화면", phone.texts())
    picture("w05_app")
    installed("첫 설치", 100)
    info("워치가 기억한 폰", re.sub(r"\s+", " ", watch.shell("dumpsys adb"))[:900])
    check("끝나면 워치 무선 디버깅이 꺼짐", not on_watch(), watch.shell("settings get global adb_wifi_enabled"))
    press()
    check("끝내기를 누르면 화면이 닫힘", "WatchInstallActivity" not in phone.front(), phone.front()[-80:])

    serve["file"] = "watch-101.apk"
    screen()
    check("두 번째는 업데이트 화면으로 열림", "업데이트" in title(), phone.texts())
    both("b00_update")
    press()
    check("무선 디버깅이 꺼져 있으면 켜는 곳을 보여 줌", titled("무선 디버깅", seconds=20), title())
    both("b01_wireless")
    wireless(True)
    watch.shell("input keyevent 223")
    done = film("b02_run", ["앱이 열렸어요", "설치했어요"], 120)
    check("켜면 저절로 이어서 업데이트됨", done, done)
    story("업데이트 기록")
    installed("업데이트", 101)
    check("꺼져 있던 워치 화면이 켜짐", "Awake" in watch.shell("dumpsys power | grep mWakefulness="), watch.shell("dumpsys power | grep mWakefulness="))
    picture("w05_updated")
    press()

    wireless(True)
    screen()
    press()
    done = titled("최신 앱", seconds=60)
    check("같은 번호면 새로 보내지 않음", done, done)
    both("b03_same")
    story("같은 번호 기록")
    press()

    wireless(True)
    serve["file"] = "watch-other.apk"
    screen()
    press()
    done = titled("우리 앱이 아니라서", seconds=60)
    check("서명이 다른 파일은 보내지 않음", done and version() == 101, [done, version()])
    both("c00_bad_file")
    leave_screen()
    check("멈춘 채 화면을 나가면 워치 무선 디버깅을 꺼 둠", turned_off(), [on_watch(), notes()[-3:]])

    watch.shell(f"pm uninstall {APP}")
    info("서명이 다른 예전 앱을 미리 깔기", watch.adb("install", APKS + "old-other.apk", timeout=200)[-120:])
    serve["file"] = "watch-101.apk"
    wireless(True)
    screen()
    press()
    done = titled("예전 앱 위에는", seconds=90)
    check("다른 서명의 앱이 있으면 지울지 물음", done, [done, version()])
    both("c01_other_maker")
    press()
    done = titled("앱이 열렸어요", "설치했어요", seconds=120)
    check("지우고 새로 설치함", done, done)
    installed("지우고 설치", 101)
    story("지우고 설치 기록")
    press()

    pair_again([busy, busy, busy])

    info("진짜 내려받는 주소를 쓰는 앱", phone.adb("install", "-r", "-g", APKS + "app-live.apk", timeout=240)[-200:])
    was = version()
    wireless(True)
    screen()
    press()
    done = titled("우리 앱이 아니라서", "내려받지 못했어요", "최신 앱", "앱이 열렸어요", seconds=150)
    story("진짜 주소 기록")
    check("깃허브에서 진짜로 내려받고, 서명이 다르니 보내지 않음", done and "아니라서" in done and version() == was, [done, was, version()])


def silence(on):
    way = "-I" if on else "-D"
    return phone.shell("; ".join(f"{t} {way} {c} -p udp --dport 5353 -j DROP" for t in ("iptables", "ip6tables") for c in ("INPUT", "OUTPUT")))


def clear(rid):
    node = phone.find(rid=rid)
    phone.tap(node)
    time.sleep(0.4)
    phone.shell("input keyevent 123; input keyevent " + " ".join(["67"] * 24))
    return node


def fill(address, port):
    clear("watch_address")
    phone.shell(f"input text {address}")
    fill_port(port)


def fill_port(port):
    clear("watch_port")
    phone.shell(f"input text {port}")
    time.sleep(0.6)


def doorway():
    words = " ".join(watch.texts())
    found = re.search(r"\d+\.\d+\.\d+\.\d+:(\d+)", words)
    return found[1] if found else None


def wall(address, port, up):
    phone.shell(f"iptables -{'I' if up else 'D'} OUTPUT -p tcp -d {address} --dport {port} -j DROP")


VPN = "com.honestfamily.test.vpn"


def vpn(on, loose=False):
    if on:
        phone.shell(f"appops set {VPN} ACTIVATE_VPN allow; am start -n {VPN}/.Go --ez loose {str(loose).lower()}")
    else:
        phone.shell(f"am force-stop {VPN}")
    return until(lambda: ("VPN" in "".join(re.findall(r"ni\{(\w+)", phone.shell("dumpsys connectivity | grep NetworkAgentInfo")))) == on, 20, 0.5)


def main_network():
    said = phone.shell("dumpsys connectivity | grep -E 'Active default network|NetworkAgentInfo'")
    number = re.search(r"Active default network: (\d+)", said)
    return next((m[1] for m in re.finditer(r"ni\{(\w+)[^\n]*", said) if number and f"network{{{number[1]}}}" in said[said.rfind(chr(10), 0, m.start()) + 1:m.start()]), said[:200])


def process():
    return phone.shell(f"pidof {APP}").strip()


def more():
    begin()
    wireless(False)
    phone.adb("install", "-r", APKS + "vpn.apk")
    check("시작할 때 워치에 앱이 없음", version() == 0, version())

    phone.shell("settings put global private_dns_mode off; for p in 80 443; do iptables -I OUTPUT -o wlan0 -p tcp --dport $p -j REJECT; done; iptables -I OUTPUT -o wlan0 -p udp --dport 53 -j DROP")
    phone.shell("svc wifi disable")
    until(lambda: not phone.ip(), 20, 0.5)
    phone.shell("svc wifi enable")
    until(phone.ip, 40, 1)
    time.sleep(12)
    networks()
    check("인터넷이 없는 와이파이라 폰은 모바일 데이터를 기본으로 씀", main_network() == "MOBILE", main_network())
    serve["file"] = "watch-big.apk"
    first()
    sent = until(sending, 90, 0.1)
    line = phone.shell(f"ss -tn dst {watch.ip()}").split("\n")[1:]
    info("보내는 중의 연결", line)
    check("모바일 데이터가 기본이어도 워치와는 와이파이로 이야기함", sent and any(phone.ip() in l.split()[3] for l in line if l.startswith("ESTAB")), line)
    done = ended()
    check("모바일 데이터가 기본이어도 설치됨", done, done or title())
    installed("모바일 데이터가 기본일 때", 102)
    story("모바일 데이터 기록")
    press()
    phone.shell("iptables -F OUTPUT; svc wifi disable")
    until(lambda: not phone.ip(), 20, 0.5)
    phone.shell("svc wifi enable")
    until(phone.ip, 40, 1)

    wireless(True)
    check("길을 막는 VPN을 켬", vpn(True), networks()[:0])
    info("VPN 앱", phone.shell("logcat -d -v raw -s TestVpn | tail -3").split("\n"))
    screen()
    press()
    done = titled("VPN", "대답하지", "무선 디버깅", "최신 앱", seconds=60)
    check("VPN이 워치 가는 길을 막으면 VPN을 끄라고 함", done and "VPN" in done, done or title())
    both("m00_vpn")
    press("watch_second")
    check("VPN 설정을 열어 줌", until(lambda: "vpn" in phone.front().lower(), 10, 0.5), phone.front()[-90:])
    vpn(False)
    phone.shell("input keyevent 4")
    titled("VPN", seconds=20)
    press()
    done = ended("최신 앱", seconds=90)
    check("VPN을 끄고 다시 하면 이어짐", done, done or title())
    story("VPN 기록")
    press()

    wireless(True)
    check("길을 비켜 주는 VPN을 켬", vpn(True, True), networks()[:0])
    screen()
    press()
    done = ended("최신 앱", "VPN", "대답하지", seconds=90)
    check("비켜 주는 VPN이면 켠 채로 됨", done and "최신" in done, done or title())
    vpn(False)
    press()

    watch.shell(f"pm uninstall {APP}")
    phone.shell(f"pm clear {APP}")
    wireless(True)
    screen()
    to_code(None)
    press()
    page = title()
    phone.shell("input keyevent 3")
    was = process()
    gone = until(lambda: phone.shell(f"am kill {APP}") is not None and process() != was, 60, 2)
    phone.shell(f"am start -n {SCREEN}")
    titled(page, seconds=20)
    check("앱이 꺼졌다 켜져도 하던 단계로 돌아옴", gone and title() == page and process() != was, [was, process(), page, title()])
    code, _, _ = ask_code()
    titled("뜬 숫자", seconds=25)
    until(lambda: phone.find("워치를 찾았어요"), 12, 0.5)
    digits(code)
    sent = until(sending, 90, 0.1)
    phone.shell(f"kill -9 {process()}")
    time.sleep(6)
    check("보내다가 앱이 꺼지면 워치에 아무것도 안 깔림", sent and version() == 0, [bool(sent), version()])
    screen()
    seen = phone.texts()
    check("다시 열면 이어서 설치하라고 함", "워치에 앱 설치" in title() and "이어서 설치" in seen, seen)
    both("m01_paired_home")
    press()
    done = ended()
    check("한 번 눌러 이어서 설치됨", done, done or title())
    installed("이어서 한 설치", 102)
    story("꺼졌다 켜진 기록")
    press()

    watch.shell(f"pm uninstall {APP}")
    wireless(True)
    screen()
    press()
    sent = until(sending, 90, 0.1)
    phone.shell("input keyevent 3")
    time.sleep(3)
    phone.shell(f"am start -n {SCREEN}")
    done = ended()
    check("보내는 동안 다른 앱에 다녀와도 끝까지 됨", sent and done, [bool(sent), done or title()])
    installed("다른 앱에 다녀온 설치", 102)
    press()

    watch.shell(f"pm uninstall {APP}")
    wireless(True)
    screen()
    press()
    sent = until(sending, 90, 0.1)
    since = time.time()
    phone.shell("svc wifi disable")
    done = titled("와이파이에 연결돼 있지", "끊겼어요", "대답하지", "앱이 열렸어요", "설치했어요", seconds=90)
    took = time.time() - since
    check("보내다가 폰 와이파이가 꺼지면 그렇다고 말해 줌", sent and done and "연결돼 있지" in done and took < 40, [bool(sent), done, f"{took:.0f}초"])
    both("m02_phone_wifi_off")
    phone.shell("svc wifi enable")
    until(phone.ip, 40, 1)
    time.sleep(3)
    press()
    done = ended()
    check("폰 와이파이를 켜고 다시 하면 설치됨", done, done or title())
    installed("폰 와이파이를 다시 켠 뒤", 102)
    press()

    watch.shell(f"pm uninstall {APP}")
    wireless(True)
    serve["hold"] = 40
    screen()
    press()
    titled("받고 있어요", seconds=40)
    stop("m03_stop")
    serve["hold"] = 0
    press()
    sent = until(sending, 90, 0.1)
    stop_at_once()
    time.sleep(1)
    page = title()
    leave_screen()
    check("그만두고 화면을 나가면 워치 무선 디버깅을 꺼 둠", sent and "업데이트" in page and turned_off() and version() == 0, [bool(sent), page, on_watch(), version(), notes()[-3:]])
    story("나간 기록")

    phone.shell(f"pm clear {APP}")
    wireless(True)
    screen()
    to_code(None)
    press()
    code, _, _ = ask_code()
    titled("뜬 숫자", seconds=25)
    seen = until(lambda: phone.find("워치를 찾았어요"), 15, 0.5)
    silence(True)
    watch.shell("input keyevent 4")
    time.sleep(2)
    digits(code)
    done = titled("숫자 화면이 닫혔어요", "대답하지", "앱이 열렸어요", seconds=40)
    check("닫혔다는 말을 못 들어도 숫자 화면이 닫힌 걸 알아봄", seen and done and "닫혔" in done, [bool(seen), done or title()])
    press()
    time.sleep(5)
    check("닫힌 숫자 화면으로 다시 끌려가지 않음", "새 기기 등록" in title(), title())
    code, place, port = ask_code()
    press()
    shown = until(lambda: phone.find("주소"), 40, 0.5)
    digits(code)
    fill(place, port)
    press()
    done = ended()
    check("그때는 주소를 적어 끝까지 됨", shown and done, [bool(shown), done or title()])
    installed("주소를 적은 설치", 102)
    silence(False)
    story("닫혔다는 말을 놓친 기록")


def hand():
    begin()
    info("워치 찾기 막기", silence(True))
    wireless(False)
    screen()
    to_code(None)
    check("워치에서 무선 디버깅을 켬", wireless(True, "w01_on"))
    press()
    code, place, port = ask_code("w02_code")
    info("워치 숫자 화면", [code, place, port])
    press()
    since = time.time()
    check("숫자 적는 화면", titled("뜬 숫자"), title())
    shown = until(lambda: phone.find("주소"), 40, 0.5)
    check("못 찾으면 주소 칸이 나옴", shown, f"{time.time() - since:.0f}초 뒤 {phone.texts()}")
    both("h00_by_hand")
    digits(code) if (phone.find(rid="watch_code") or {}).get("focused") == "true" else (phone.tap(phone.find(rid="watch_code")), digits(code))
    fill("10.0.2.77", port)
    both("h01_filled")
    _, seen = unfold("h01_turned")
    check("접었다 펴도 적은 주소가 그대로", "10.0.2.77" in seen and port in seen and code in seen, seen)
    press()
    done = titled("대답하지 않아요", "주소에 워치가 없어요", "다른 와이파이", seconds=40)
    check("없는 주소", done, done)
    both("h02_no_answer")
    press()
    story("없는 주소 기록")
    info("다음 화면", phone.texts())
    if "새 기기 등록" in title():
        press()
    until(lambda: phone.find("주소"), 30, 0.5)
    digits(code)
    fill("192.168.77.5", port)
    press()
    done = titled("서로 다른 와이파이", seconds=40)
    check("다른 와이파이 주소", done, done)
    both("h03_other_wifi")
    press()
    if "새 기기 등록" in title():
        press()
    until(lambda: phone.find("주소"), 30, 0.5)
    watch.shell("input keyevent 4")
    time.sleep(2)
    picture("w03_closed")
    digits(code)
    fill(place, port)
    press()
    done = titled("숫자 화면이 닫혔어요", "대답하지 않아요", "주소에 워치가", seconds=40)
    check("닫힌 숫자 화면", done and "닫혔" in done, done)
    both("h04_closed")
    press()
    story("닫힌 화면 기록")
    wireless(True, "w04_again")
    door = doorway()
    code, place, port = ask_code("w05_code")
    info("워치 문", [door, place, port])
    if "새 기기 등록" in title():
        press()
    until(lambda: phone.find("주소"), 30, 0.5)
    wall(place, door, True)
    digits(code)
    fill(place, port)
    since = time.time()
    press()
    done = titled("보이는 주소를 적어", "앱이 열렸어요", "꺼져 있어요", seconds=90)
    check("맞춘 뒤 워치를 못 찾으면 주소를 물음", done and "주소를 적어" in done, f"{done or title()} {time.time() - since:.0f}초")
    both("h05_port")
    closed = str(int(door) + 2)
    fill_port(closed)
    phone.shell("input keyevent 3")
    time.sleep(2)
    phone.shell(f"am start -n {SCREEN}")
    titled("보이는 주소를", seconds=20)
    seen = phone.texts()
    check("주소를 적다가 다른 앱에 다녀와도 그대로", place in seen and closed in seen, seen)
    _, seen = unfold("h05_turned")
    check("주소를 적다가 접었다 펴도 그대로", place in seen and closed in seen, seen)
    press()
    done = titled("주소에 워치가 없어요", "꺼져 있어요", "앱이 열렸어요", seconds=40)
    check("포트를 잘못 적으면 다시 적으라고 함", done and "주소에 워치가" in done, done)
    both("h05_wrong_port")
    press()
    seen = phone.texts()
    check("다시 적을 때 적은 주소가 남아 있음", "보이는 주소를" in title() and place in seen, seen)
    wall(place, door, False)
    fill_port(door)
    since = time.time()
    press()
    done = ended()
    check("주소를 손으로 적어도 맞춰지고 설치까지 끝남", done, f"{done or title()} {time.time() - since:.0f}초")
    story("손으로 적은 기록")
    both("h05_done")
    installed("손으로 적은 설치", 100)
    press()

    wireless(True)
    screen()
    press()
    done = titled("무선 디버깅", "최신 앱", seconds=30)
    check("워치를 저절로 못 찾는 와이파이에서는 켜는 곳부터 보여 줌", done and "무선" in done, done)
    since = time.time()
    press()
    done = titled("최신 앱", "앱이 열렸어요", "꺼져 있어요", "보이는 주소를", seconds=90)
    check("저절로 못 찾아도 포트를 스스로 찾아 연결함", done and "최신" in done, f"{done or title()} {time.time() - since:.0f}초 {[n for n in notes() if n.startswith('port ')][-1:]}")
    press()

    silence(False)
    serve.update(file="watch-101.apk", code=404)
    phone.shell("svc wifi disable")
    until(lambda: not phone.ip(), 20, 0.5)
    screen()
    press()
    done = titled("와이파이에 연결돼 있지 않아요", seconds=15)
    check("폰 와이파이가 꺼져 있으면 바로 말해 줌", done, done or title())
    both("h06_no_wifi")
    phone.shell("svc wifi enable")
    until(phone.ip, 40, 1)
    press()
    done = titled("무선 디버깅", seconds=30)
    check("와이파이를 켜고 다시 하면 켜는 곳으로 이어짐", done, done or title())
    wireless(True)
    done = titled("내려받지 못했어요", "앱이 열렸어요", seconds=60)
    check("파일을 못 받으면 인터넷을 보라고 함", done and "내려받지" in done and version() == 100, [done or title(), version(), serve["asked"]])
    both("h07_no_internet")
    whole = open(APKS + "watch-101.apk", "rb").read()
    open(APKS + "short.apk", "wb").write(whole[:-70_000])
    open(APKS + "bent.apk", "wb").write(whole[:len(whole) // 2] + bytes([whole[len(whole) // 2] ^ 1]) + whole[len(whole) // 2 + 1:])
    open(APKS + "page.html", "w").write("<html><body>로그인해 주세요</body></html>")
    for name, change, word in (
        ("받다가 끊긴 파일", {"code": 200, "cut": 1_500_000}, "내려받지 못했어요"),
        ("끝이 잘린 파일", {"cut": 0, "file": "short.apk"}, "우리 앱이 아니라서"),
        ("한 글자가 바뀐 파일", {"file": "bent.apk"}, "우리 앱이 아니라서"),
        ("앱 대신 온 웹 화면", {"file": "page.html"}, "우리 앱이 아니라서"),
        ("우리 폰 앱 파일", {"file": "app.apk"}, "우리 앱이 아니라서")
    ):
        serve.update(change)
        asked, sends = serve["asked"], sent_times()
        press()
        until(lambda: serve["asked"] > asked, 40, 0.3)
        time.sleep(1)
        done = titled("내려받지 못했어요", "우리 앱이 아니라서", "앱이 열렸어요", "설치했어요", "최신 앱", seconds=60)
        check(f"{name}은 보내지 않음", done and word in done and sent_times() == sends and version() == 100, [done or title(), sent_times() - sends, version()])
    serve.update(file="watch-101.apk")
    press()
    done = titled("앱이 열렸어요", "설치했어요", seconds=120)
    check("다시 하면 설치됨", done, done or title())
    installed("다시 한 설치", 101)
    press()

    serve["file"] = "watch-big.apk"
    wireless(True)
    screen()
    press()
    sent = until(sending, 90, 0.1)
    info("보내는 중의 연결", phone.shell(f"ss -tno dst {watch.ip()}").split("\n")[1:4])
    since = time.time()
    watch.shell("svc wifi disable")
    both("h08_sending")
    done = titled("연결이 끊겼어요", "대답하지 않아요", "앱이 열렸어요", "설치했어요", seconds=120)
    took = time.time() - since
    check("보내다가 워치 와이파이가 끊기면 30초쯤 안에 말해 줌", sent and done and ("끊겼" in done or "대답하지" in done) and took < 40, [bool(sent), done, f"{took:.0f}초"])
    both("h09_cut")
    story("끊긴 기록")
    check("끊겨도 워치에 있던 앱은 그대로", version() == 101, version())
    watch.shell("svc wifi enable")
    join()
    wireless(True)
    press()
    done = titled("앱이 열렸어요", "설치했어요", seconds=150)
    check("끊긴 뒤 다시 하면 설치됨", done, done or title())
    installed("끊긴 뒤 다시 한 설치", 102)
    press()

    watch.shell(f"pm uninstall {APP}")
    serve["hold"] = 40
    wireless(True)
    screen()
    press()
    done = titled("받고 있어요", seconds=40)
    both("h10_working")
    asked = serve["asked"]
    seen = unfold("h10_turned")
    parts = [next((int(t[:-1]) for t in texts if re.fullmatch(r"\d+%", t)), 0) for texts in seen]
    check("접었다 펴도 받던 것이 끊기지 않고 이어짐", done and 0 < parts[0] <= parts[1] < 100 and serve["asked"] == asked and all("앱을 폰에 받고 있어요" in texts for texts in seen), [parts, serve["asked"] - asked, seen])
    stop("h11_stop")
    check("받다가 그만두면 처음 화면", "업데이트" in title(), title())
    serve["hold"] = 0
    press()
    sent = until(sending, 90, 0.1)
    since, through = time.time(), sum(n.startswith("sent in") for n in notes())
    stop_at_once()
    took = time.time() - since
    phone.shot("h12_stopped")
    time.sleep(6)
    check("보내다가 그만두면 워치에 아무것도 안 깔림", sent and "업데이트" in title() and version() == 0, [bool(sent), f"{took:.1f}초 만에 그만둠", title(), version()])
    check("그만두면 보내기도 멈춤", sum(n.startswith("sent in") for n in notes()) == through, notes()[-6:])
    story("그만둔 기록")
    press()
    done = titled("앱이 열렸어요", "설치했어요", seconds=150)
    check("그만둔 뒤에도 다시 하면 됨", done, done or title())
    installed("그만둔 뒤 설치", 102)
    press()

    serve["file"] = "watch-101.apk"
    wireless(True)
    screen()
    press()
    done = titled("최신 앱", "앱이 열렸어요", seconds=60)
    check("워치에 더 새 앱이 있으면 그대로 둠", done and "최신" in done and version() == 102, [done, version()])
    press()

    watch.shell(f"pm uninstall {APP}")
    serve["file"] = "watch-big.apk"
    left = int(watch.shell("df -k /data | tail -1").split()[3])
    watch.shell(f"fallocate -l {max(1, left - 15000) * 1024} /data/local/tmp/full")
    info("워치 빈 공간", [left, watch.shell("df -k /data | tail -1")])
    wireless(True)
    screen()
    press()
    done = titled("빈 공간이 모자라요", "앱이 열렸어요", "설치했어요", "끝내지 못했어요", seconds=120)
    story("자리 없는 기록")
    check("워치에 자리가 없으면 말해 줌", done and "공간" in done and version() == 0, [done, version()])
    both("h13_no_room")
    watch.shell("rm /data/local/tmp/full")
    press()
    done = titled("앱이 열렸어요", "설치했어요", seconds=150)
    check("자리를 비우고 다시 하면 설치됨", done, done or title())
    installed("자리를 비운 뒤 설치", 102)
    story("마지막 기록")


def sending():
    last = [n for n in notes() if re.match(r"send |sent in|install: |done, |[A-Z_]{5,}:", n)]
    return bool(last) and last[-1].startswith("send ")


def sent_times():
    return sum(n.startswith("send ") for n in notes())


places = []


def middle(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
    return f"{(x1 + x2) // 2} {(y1 + y2) // 2}"


def stop(name):
    first = phone.find(rid="watch_second")
    phone.tap(first)
    time.sleep(1.2)
    phone.shot(name)
    second = phone.find("그만두기")
    phone.tap(second)
    places[:] = [middle(first), middle(second)] if first and second else []
    time.sleep(2)


def stop_at_once():
    if places:
        phone.shell(f"input tap {places[0]}; sleep 0.7; input tap {places[1]}")


part = sys.argv[1]
SIZE = sys.argv[2] if len(sys.argv) > 2 else "phone"
try:
    globals()[part]()
except Exception as e:
    import traceback
    check("시험 대본이 끝까지 감", False, traceback.format_exc()[-900:].replace("\n", " / "))
    phone.shot("z_phone")
    watch.shot("z_watch")
    info("그때 폰 글", phone.texts())
    info("그때 워치 글", watch.texts())
finally:
    story("폰 기록")
    open(OUT + "watch_logcat.txt", "w").write(watch.shell("logcat -d -v time", 120))
    broken = [l.strip() for l in phone.shell("logcat -b events -d | grep -E 'am_crash|am_anr'").split("\n") if l.strip()]
    info("멈추거나 꺼진 앱", broken[-8:])
    check("우리 앱이 멈추거나 저절로 꺼진 적이 없음", not any(APP in l for l in broken), [l for l in broken if APP in l][:4])
finish()
