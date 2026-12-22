import json, os, re, subprocess, sys, threading, time, urllib.request, wave, xml.etree.ElementTree as ET
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.environ.get("OUT", HERE + "/out/")
SERIAL = os.environ.get("SERIAL", "emulator-5554")
APK = os.environ.get("APK", "wear-debug.apk")
PKG = "com.honestfamily.dashboard"
ACT = PKG + "/com.honestfamily.dashboard.wear.WorkoutActivity"
TILE = PKG + "/com.honestfamily.dashboard.wear.workout.WorkoutTile"
MOCK = "http://127.0.0.1:18929"
RATE = 24000
os.makedirs(OUT, exist_ok=True)
results = []
gap = 0.0


def run(args, timeout=60, data=None):
    try:
        p = subprocess.run(args, capture_output=True, text=True, timeout=timeout, input=data)
        return (p.stdout + p.stderr).strip()
    except subprocess.TimeoutExpired:
        return "TIMEOUT"


def adb(*args, timeout=60, data=None):
    return run(["adb", "-s", SERIAL, *args], timeout, data)


def shell(command, timeout=60, data=None):
    return adb("shell", command, timeout=timeout, data=data)


def ctl(**kw):
    r = urllib.request.Request(MOCK + "/ctl", json.dumps(kw).encode(), {"content-type": "application/json"})
    return json.load(urllib.request.urlopen(r, timeout=20))


def mlog():
    return json.load(urllib.request.urlopen(MOCK + "/ctl/log", timeout=20))


def mstate():
    return json.load(urllib.request.urlopen(MOCK + "/ctl/state", timeout=20))


def check(name, ok, detail=""):
    results.append((name, bool(ok), str(detail)))
    print(("PASS " if ok else "FAIL ") + name + (f" | {detail}" if detail != "" else ""), flush=True)
    return bool(ok)


def info(name, value):
    print(f"INFO {name} | {value}", flush=True)


def finish():
    crash = crashes()
    check("앱이 한 번도 꺼지지 않음", not crash, crash[:900])
    bad = [r for r in results if not r[1]]
    print(f"== {len(results) - len(bad)} pass, {len(bad)} fail", flush=True)
    json.dump(results, open(OUT + "results.json", "w"), ensure_ascii=False, indent=1)
    open(OUT + "logcat.txt", "w").write(shell("logcat -d -v time", 120))
    sys.exit(1 if bad else 0)


def crashes():
    text = shell("logcat -d -b crash")
    out = []
    for block in re.split(r"(?=FATAL EXCEPTION)", text):
        if "Process: " + PKG in block:
            out.append(" / ".join(l.split("AndroidRuntime: ")[-1].strip() for l in block.splitlines()[:9]))
    return " ## ".join(out)


def until(test, seconds, step=0.3):
    end = time.time() + seconds
    while time.time() < end:
        got = test()
        if got:
            return got
        time.sleep(step)
    return None


def boot_wait(seconds=300):
    global gap
    ok = until(lambda: shell("getprop sys.boot_completed", 20) == "1", seconds, 2)
    until(lambda: "package:" in shell("pm path android"), 60, 2)
    shell("dumpsys battery unplug; dumpsys battery set level 80; dumpsys battery set status 3")
    shell("settings put system screen_off_timeout 1800000; settings put secure doze_always_on 0; settings put global ambient_enabled 0")
    shell("cmd alarm set-timezone Asia/Seoul; settings put system time_12_24 24")
    shell("cmd media_session volume --stream 3 --set 15; cmd media_session volume --stream 3 --set 11")
    shell("input keyevent 224")
    gap = clock_gap()
    return bool(ok)


def clock_gap():
    best = None
    for _ in range(9):
        a = time.time()
        t = shell("echo $EPOCHREALTIME")
        b = time.time()
        try:
            g = float(t) - (a + b) / 2
        except ValueError:
            continue
        if best is None or b - a < best[1]:
            best = (g, b - a)
    return best[0] if best else 0.0


def install(apk=None, grant=True):
    return adb("install", "-r", *(["-g"] if grant else []), apk or APK, timeout=240).splitlines()[-1]


def put_file(path, text):
    folder = os.path.dirname(path)
    return shell(f"run-as {PKG} sh -c 'mkdir -p {folder} && cat > {path}'", data=text)


def read_file(path):
    return shell(f"run-as {PKG} cat {path} 2>/dev/null")


def read_json(name):
    try:
        return json.loads(read_file("files/workout/" + name))
    except ValueError:
        return None


def xml_prefs(values):
    rows = "".join(
        f'<boolean name="{k}" value="{str(v).lower()}" />' if isinstance(v, bool) else f'<string name="{k}">{v}</string>'
        for k, v in values.items())
    return f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>{rows}</map>'


def fresh(scenario, token="mock-token-1", asked=True, grant=True, options=None, start=True, wait=3.0):
    stop()
    shell(f"pm clear {PKG}")
    shell(f"pm {'grant' if grant else 'revoke'} {PKG} android.permission.POST_NOTIFICATIONS")
    ctl(reset=scenario)
    if token:
        put_file("shared_prefs/hf_wear.xml", xml_prefs({"token": token}))
    put_file("shared_prefs/hf_workout.xml", xml_prefs({"notice_asked": asked, **(options or {})}))
    if start:
        front()
        time.sleep(wait)


def stop():
    shell(f"am force-stop {PKG}")


def front():
    return shell(f"am start -W -n {ACT}")


def home():
    shell("input keyevent 3")


_size = None


def size():
    global _size
    if not _size:
        m = re.search(r"(\d+)x(\d+)", shell("wm size"))
        _size = (int(m[1]), int(m[2]))
    return _size


def tap(x, y):
    w, h = size()
    shell(f"input tap {round(x / 192 * w)} {round(y / 192 * h)}")


def hold(x, y, ms=900):
    w, h = size()
    a, b = round(x / 192 * w), round(y / 192 * h)
    shell(f"input swipe {a} {b} {a} {b} {ms}")


def swipe(x1, y1, x2, y2, ms=250):
    w, h = size()
    shell(f"input swipe {round(x1 / 192 * w)} {round(y1 / 192 * h)} {round(x2 / 192 * w)} {round(y2 / 192 * h)} {ms}")


def back_swipe():
    swipe(6, 96, 184, 96, 180)
    time.sleep(0.9)


def rotary(amount):
    return shell(f"input rotaryencoder scroll --axis SCROLL,{amount}")


def key_back():
    adb("emu", "event", "send", "EV_KEY:KEY_BACK:1")
    time.sleep(0.06)
    adb("emu", "event", "send", "EV_KEY:KEY_BACK:0")


def shot(name):
    path = OUT + name + ".png"
    with open(path, "wb") as f:
        try:
            subprocess.run(["adb", "-s", SERIAL, "exec-out", "screencap", "-p"], stdout=f, timeout=60)
        except subprocess.TimeoutExpired:
            pass
    return path


def nodes(tries=3):
    said = ""
    for _ in range(tries):
        said = shell("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml", 40)
        text = shell("cat /sdcard/u.xml")
        if "<hierarchy" in text:
            root = ET.fromstring(text[text.index("<hierarchy"):text.rindex(">") + 1])
            return [n.attrib for n in root.iter("node")]
        time.sleep(0.5)
    info("화면 글자를 못 읽음", said[:120])
    return []


def label(n):
    return (n.get("text") or n.get("content-desc") or "").replace("\u2060", "")


def texts():
    return [label(n) for n in nodes() if label(n)]


def find(text, part=True, all_nodes=None):
    for n in all_nodes if all_nodes is not None else nodes():
        if (text in label(n)) if part else (text == label(n)):
            return n
    return None


def middle(n):
    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n["bounds"]))
    return (x1 + x2) // 2, (y1 + y2) // 2


def first_row():
    boxes = [n for n in nodes() if n.get("class", "").endswith("CheckBox") and label(n)]
    return min(boxes, key=lambda n: middle(n)[1]) if boxes else None


def press(text, part=True, ms=0):
    n = find(text, part)
    if not n:
        return False
    x, y = middle(n)
    shell(f"input swipe {x} {y} {x} {y} {ms}" if ms else f"input tap {x} {y}")
    return True


def scroll_to(text, tries=9, step=70):
    for _ in range(tries):
        n = find(text)
        if n:
            x, y = middle(n)
            h = size()[1]
            if h * 0.2 < y < h * 0.8:
                return n
        swipe(96, 130, 96, 130 - step, 350)
        time.sleep(0.7)
    return find(text)


def timer():
    return read_json("timer.json")


def saved():
    return read_json("saved.json")


def checked():
    doc = (saved() or {}).get("doc") or {}
    return [k for k, v in ((doc.get("live") or {}).get("checks") or {}).items() if v.get("on")]


def end_of(t):
    return t["wallEnd"] / 1000 - gap


def marks():
    out = []
    for line in shell("logcat -d -v epoch -s WorkoutTimer:*").splitlines():
        m = re.search(r"mark=(\d+) late=(-?\d+)ms rest=(\w+) key=(\S+)", line)
        if m:
            out.append((float(line.split()[0]), int(m[1]), int(m[2]), m[3] == "true", m[4]))
    return out


def clear_logs():
    shell("logcat -c")


def awake():
    return (re.search(r"mWakefulness=(\w+)", shell("dumpsys power")) or [0, "?"])[1]


def service():
    raw = shell(f"dumpsys activity services {PKG}/.wear.workout.WorkoutService", 40)
    if "ServiceRecord{" not in raw:
        raw = shell(f"dumpsys activity services {PKG}", 40)
    part = raw[raw.find("WorkoutService"):] if "WorkoutService" in raw else ""
    return {"up": bool(part), "front": "isForeground=true" in part, "type": (re.search(r"types=0x(\w+)", part) or [0, ""])[1]}


def locks():
    return [l.strip()[:110] for l in shell("dumpsys power").splitlines() if "hf:" in l]


def notices():
    raw = shell("dumpsys notification --noredact", 60)
    rows = []
    for block in raw.split("NotificationRecord(")[1:]:
        if f"pkg={PKG} " not in block[:400]:
            continue
        rows.append({
            "id": (re.search(r" id=(\d+)", block) or [0, "0"])[1],
            "title": (re.search(r"android\.title=\w+ \((.*?)\)\n", block) or [0, ""])[1],
            "text": (re.search(r"android\.text=\w+ \((.*?)\)\n", block) or [0, ""])[1],
            "channel": (re.search(r"channel=(\w+)", block) or [0, ""])[1],
        })
    return rows


def buzzes():
    raw = shell("dumpsys vibrator_manager", 60)
    return raw


class Recorder:
    def __init__(self):
        self.p = subprocess.Popen(
            ["parec", "--device=out.monitor", f"--rate={RATE}", "--channels=1", "--format=s16le", "--raw", "--latency-msec=20"],
            stdout=subprocess.PIPE)
        self.data = bytearray()
        self.first = None
        self.t = threading.Thread(target=self.read, daemon=True)
        self.t.start()

    def read(self):
        while True:
            b = self.p.stdout.read1(4096)
            if not b:
                return
            if self.first is None:
                self.first = time.time() - len(b) / 2 / RATE
            self.data += b

    def now(self):
        return np.frombuffer(bytes(self.data[: len(self.data) // 2 * 2]), dtype=np.int16).astype(np.float32)

    def stop(self, name=None):
        self.p.terminate()
        self.t.join(2)
        x = self.now()
        if name:
            w = wave.open(OUT + name + ".wav", "wb")
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
            w.writeframes(x.astype(np.int16).tobytes()); w.close()
        return x


def level(x, hz, step=0.01, width=0.03):
    n, w = int(RATE * step), int(RATE * width)
    t = np.arange(w) / RATE
    probe = np.exp(-2j * np.pi * hz * t) * np.hanning(w)
    scale = 2 / np.sum(np.hanning(w))
    return np.array([abs(np.dot(x[i:i + w], probe)) * scale for i in range(0, max(0, len(x) - w), n)])


def pips(x, hz, floor=400, step=0.01):
    on, out, start = level(x, hz, step) > floor, [], None
    for i, v in enumerate(on):
        if v and start is None:
            start = i
        if not v and start is not None:
            if (i - start) * step > 0.04:
                out.append((round(start * step + 0.015, 2), round((i - start) * step, 2)))
            start = None
    return out


def sounds(rec, x):
    short = [(round(rec.first + a, 2), d) for a, d in pips(x, 880)]
    long = [(round(rec.first + a, 2), d) for a, d in pips(x, 1320)]
    return short, long


def judge(name, rec, x, end, ticks=5, limit=0.3, strict=True):
    short, long = sounds(rec, x)
    near = [p for p in short if end - ticks - 0.6 < p[0] < end + 0.6]
    big = [p for p in long if end - 1.5 < p[0] < end + 2.5]
    late = round(big[0][0] - end, 2) if big else None
    steps = [round(b[0] - a[0], 2) for a, b in zip(near, near[1:])]
    first = [round(p[0] - end, 2) for p in near]
    ok = len(near) == ticks and len(big) == 1 and abs(late) <= limit and all(0.9 <= s <= 1.1 for s in steps)
    detail = f"삑 {len(near)}번 {first} · 끝소리 {len(big)}번 {big[0][1] if big else ''}초, 끝나는 때와 {late}초 차이"
    if strict:
        return check(name, ok, detail)
    info(name, detail)
    return ok


def step(fn):
    try:
        fn()
    except Exception as e:
        import traceback
        spot = traceback.extract_tb(e.__traceback__)[-1]
        check(fn.__name__ + " 끝까지 돎", False, f"{type(e).__name__}: {e} (line {spot.lineno} {spot.name})"[:300])
        shot("x_" + fn.__name__)
    return fn


def dream(on):
    shell(f"settings put secure doze_always_on {int(on)}; settings put global ambient_enabled {int(on)}")


def sleep_key():
    shell("input keyevent 223")


def wake_key():
    shell("input keyevent 224")


def flight(on):
    said = shell(f"cmd connectivity airplane-mode {'enable' if on else 'disable'}")
    if on:
        time.sleep(1.5)
    else:
        until(online, 40, 1)
    return said


def online():
    return "0% packet loss" in shell("ping -c 1 -W 2 10.0.2.2", 15)


def wait_text(text, seconds=15):
    return until(lambda: find(text), seconds, 0.6) is not None
