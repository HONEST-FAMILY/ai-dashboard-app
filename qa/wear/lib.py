import datetime, json, os, re, subprocess, sys, threading, time, urllib.request, wave, xml.etree.ElementTree as ET
import grpc
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE + "/proto")
import emulator_controller_pb2 as pb
import emulator_controller_pb2_grpc as rpc

OUT = os.environ.get("OUT", HERE + "/out/")
SERIAL = os.environ.get("SERIAL", "emulator-5554")
APK = os.environ.get("APK", "apk/wear-debug.apk")
PKG = "com.honestfamily.dashboard"
ACT = PKG + "/com.honestfamily.dashboard.wear.WorkoutActivity"
TILE = PKG + "/com.honestfamily.dashboard.wear.workout.WorkoutTile"
MOCK = "http://127.0.0.1:18929"
RATE = 24000
stub = rpc.EmulatorControllerStub(grpc.insecure_channel(os.environ.get("GRPC", "127.0.0.1:8580")))
os.makedirs(OUT, exist_ok=True)
SEOUL = datetime.timezone(datetime.timedelta(hours=9))
DAYTIME = "10:07"
NO_BEZEL = "이 가상 워치에는 테두리를 돌리는 도구가 없음"
KEYS = {}
for y, first, gap_x, row in ((83.5, 16, 17.6, "qwertyuiop"), (112, 18, 19.3, "asdfghjkl"), (141, 34, 20.5, "zxcvbnm")):
    KEYS.update({c: (first + gap_x * i, y) for i, c in enumerate(row)})
results = []
broken = []
gap = 0.0
flying = False
hand = None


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
    note_crashes()
    check("앱이 한 번도 꺼지거나 멈추지 않음", not broken, " ## ".join(broken)[:900])
    bad = [r for r in results if not r[1]]
    print(f"== {len(results) - len(bad)} pass, {len(bad)} fail", flush=True)
    json.dump(results, open(OUT + "results.json", "w"), ensure_ascii=False, indent=1)
    open(OUT + "logcat.txt", "w").write(shell("logcat -d -v time", 120))
    sys.exit(1 if bad else 0)


def note_crashes():
    text = shell("logcat -d -b crash")
    for block in re.split(r"(?=FATAL EXCEPTION)", text):
        if "Process: " + PKG in block:
            broken.append(" / ".join(l.split("AndroidRuntime: ")[-1].strip() for l in block.splitlines()[:9]))
    for line in shell("logcat -d -b events").splitlines():
        if "am_anr" in line and PKG in line:
            broken.append(line.strip()[:300])
    shell("logcat -b crash -b events -c")


def until(test, seconds, step=0.3):
    end = time.time() + seconds
    while time.time() < end:
        got = test()
        if got:
            return got
        time.sleep(step)
    return None


def link():
    return until(lambda: SERIAL + "\tdevice" in run(["adb", "devices"]), 90, 2)


def boot_wait(seconds=300, greet=True, clock=DAYTIME):
    if not link():
        run(["adb", "kill-server"])
        run(["adb", "start-server"])
        if not link():
            check("시험 도구가 가상 워치에 붙음", False, run(["adb", "devices"]))
            sys.exit(1)
    ok = until(lambda: shell("getprop sys.boot_completed", 20) == "1", seconds, 2)
    until(lambda: "package:" in shell("pm path android"), 60, 2)
    shell("dumpsys battery unplug; dumpsys battery set level 80; dumpsys battery set status 3")
    shell("settings put system screen_off_timeout 1800000; settings put secure doze_always_on 0; settings put global ambient_enabled 0")
    shell("settings put global auto_time_zone 0; settings put system time_12_24 24")
    volume(15)
    shell("settings put system notification_cooldown_enabled 0")
    shell("input keyevent 224")
    if greet:
        greeting()
    net_up()
    clock_to(clock) if clock else read_clock()
    info("지금 시계", [shell("date '+%F %T %Z'"), round(gap / 3600, 2)])
    if hand is None:
        probe()
    return bool(ok)


def probe():
    global hand
    w, h = size()
    p = subprocess.Popen(["adb", "-s", SERIAL, "shell", "timeout 5 getevent -l"], stdout=subprocess.PIPE, text=True)
    time.sleep(1.5)
    try:
        touch(w // 2, h // 2)
        time.sleep(0.05)
        touch(w // 2, h // 2, False)
    except grpc.RpcError as e:
        info("손가락 통로", e.code())
    out = p.communicate(timeout=20)[0]
    hand = "ABS_MT_POSITION" in out
    info("진짜 손가락처럼 누르기", hand)


def greeting(seconds=70):
    end, seen, calm = time.time() + seconds, 0, 0
    while time.time() < end and calm < (2 if seen else 7):
        hello = any(t in ("Hello", "안녕하세요") for t in texts())
        seen, calm = (seen + 1, 0) if hello else (seen, calm + 1)
        time.sleep(1)
    info("켤 때 나오는 인사 화면", [seen, shell("dumpsys window | grep -m1 mCurrentFocus")])


def net_up():
    for i in range(6):
        if until(online, 30 if i == 0 else 20, 2):
            info("인터넷", "저절로 됨" if i == 0 else f"비행기 모드를 {i}번 껐다 켠 뒤 됨")
            return True
        shell("cmd connectivity airplane-mode enable")
        time.sleep(2)
        shell("cmd connectivity airplane-mode disable")
    return check("가상 워치에 인터넷이 들어옴", False, shell("ip addr show | grep inet"))


def read_clock():
    global gap
    gap = clock_gap()
    ctl(shift=round(gap * 1000))


def set_clock(when=None):
    shell("settings put global clockwork_auto_time 2; settings put global clockwork_auto_time_zone 2")
    shell("settings put global auto_time 0; cmd time_detector set_auto_detection_enabled false")
    shell(f"cmd alarm set-time {int((when or time.time()) * 1000)}")
    read_clock()
    if abs(time.time() + gap - (when or time.time())) > 5:
        check("시험용 시각 맞추기", False, [when, gap])


def now():
    return time.time() + gap


def kst(seconds=None):
    return datetime.datetime.fromtimestamp(now() if seconds is None else seconds, SEOUL)


def day(add=0):
    return (kst() + datetime.timedelta(days=add)).strftime("%Y-%m-%d")


def clock_to(text):
    parts = [int(p) for p in text.split(":")] + [0]
    at = kst().replace(hour=parts[0], minute=parts[1], second=parts[2], microsecond=0)
    set_clock((at if at > kst() else at + datetime.timedelta(days=1)).timestamp())


def sleep_until(text):
    parts = [int(p) for p in text.split(":")] + [0]
    at = kst().replace(hour=parts[0], minute=parts[1], second=parts[2], microsecond=0)
    if at < kst() - datetime.timedelta(hours=12):
        at += datetime.timedelta(days=1)
    time.sleep(max(0, at.timestamp() - now()))


def clock_gap():
    best = None
    for _ in range(9):
        a = time.time()
        t = shell("echo ${EPOCHREALTIME:-$(date +%s.%N)}")
        b = time.time()
        try:
            g = float(t) - (a + b) / 2
        except ValueError:
            continue
        if best is None or b - a < best[1]:
            best = (g, b - a)
    if not best:
        check("가상 워치의 시각을 읽음", False, shell("date +%s.%N"))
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
    if flying:
        flight(False)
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


def away():
    home()
    gone = until(lambda: "state=STOPPED" in shell("dumpsys activity activities | grep -A60 'Hist .*WorkoutActivity' | grep -m1 ' state='"), 15, 0.4)
    if not gone:
        info("체력훈련이 아직 뒤로 안 감", shell("dumpsys activity activities | grep -A60 'Hist .*WorkoutActivity' | grep -m1 ' state='")[:160])
    return gone


_size = None
_api = None


def api():
    global _api
    if not _api:
        _api = int(shell("getprop ro.build.version.sdk"))
    return _api


def size():
    global _size
    if not _size:
        m = re.search(r"(\d+)x(\d+)", shell("wm size"))
        _size = (int(m[1]), int(m[2]))
    return _size


def touch(x, y, down=True):
    spot = pb.Touch(x=int(x), y=int(y), identifier=0, pressure=64 if down else 0, touch_major=10 if down else 0, touch_minor=10 if down else 0)
    stub.sendTouch(pb.TouchEvent(touches=[spot]), timeout=10)


def glide(x1, y1, x2, y2, ms):
    if not hand:
        shell(f"input swipe {x1} {y1} {x2} {y2} {ms}")
        return
    begin, steps = time.time(), max(1, ms // 12)
    touch(x1, y1)
    for i in range(1, steps + 1):
        late = begin + ms * i / steps / 1000 - time.time()
        if late > 0:
            time.sleep(late)
        touch(x1 + (x2 - x1) * i / steps, y1 + (y2 - y1) * i / steps)
    touch(x2, y2, False)


def poke(x, y, ms=70):
    if not hand:
        shell(f"input swipe {x} {y} {x} {y} {ms}" if ms > 100 else f"input tap {x} {y}")
        return
    touch(x, y)
    time.sleep(ms / 1000)
    touch(x, y, False)


def spot(x, y):
    w, h = size()
    return round(x / 192 * w), round(y / 192 * h)


def tap(x, y):
    poke(*spot(x, y))


def swipe(x1, y1, x2, y2, ms=250):
    glide(*spot(x1, y1), *spot(x2, y2), ms)


def back_swipe():
    swipe(6, 96, 184, 96, 180)
    time.sleep(0.9)


def rotary(amount):
    said = shell(f"input rotaryencoder scroll --axis SCROLL,{-amount}")
    return wheel(-amount) if "nknown command" in said or "Usage" in said else said


def wheel(amount):
    if api() < 34:
        return NO_BEZEL
    steps = [
        {"id": 1, "command": "register", "name": "virtio_input_rotary", "vid": 6353, "pid": 2920, "bus": "usb", "configuration": [
            {"type": 100, "data": [2]}, {"type": 102, "data": [8]}]},
        {"id": 1, "command": "delay", "duration": 1500},
    ]
    for _ in range(abs(amount)):
        steps += [{"id": 1, "command": "inject", "events": [2, 8, 1 if amount > 0 else -1, 0, 0, 0]}, {"id": 1, "command": "delay", "duration": 60}]
    steps.append({"id": 1, "command": "delay", "duration": 500})
    return shell("uinput -", 30, "\n".join(json.dumps(c) for c in steps) + "\n")


def key_back():
    return shell("input keyevent 4")


BUTTON = [
    {"id": 1, "command": "register", "name": "side button", "vid": 6353, "pid": 2919, "bus": "usb", "configuration": [
        {"type": "UI_SET_EVBIT", "data": ["EV_KEY"]}, {"type": "UI_SET_KEYBIT", "data": ["KEY_BACK"]}]},
    {"id": 1, "command": "delay", "duration": 1500},
    {"id": 1, "command": "inject", "events": ["EV_KEY", "KEY_BACK", 1, "EV_SYN", "SYN_REPORT", 0]},
    {"id": 1, "command": "delay", "duration": 80},
    {"id": 1, "command": "inject", "events": ["EV_KEY", "KEY_BACK", 0, "EV_SYN", "SYN_REPORT", 0]},
    {"id": 1, "command": "delay", "duration": 600},
]


def side_button():
    return shell("uinput -", 30, "\n".join(json.dumps(c) for c in BUTTON) + "\n")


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
    return (n.get("text") or n.get("content-desc") or "").replace("\u2060", "").replace("\xa0", " ")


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
    rows = [n for n in nodes() if n.get("long-clickable") == "true"]
    return min(rows, key=lambda n: middle(n)[1]) if rows else None


def press(text, part=True, ms=0):
    n = find(text, part)
    if not n:
        return False
    poke(*middle(n), ms or 70)
    return True


def scroll_to(text, tries=9, step=70):
    last = None
    for i in range(tries):
        n = find(text)
        if n:
            y, h = middle(n)[1], size()[1]
            if h * 0.2 < y < h * 0.8 or y == last:
                return n
            last = y
            if y <= h * 0.2:
                swipe(96, 130 - step, 96, 130, 350)
            else:
                swipe(96, 130, 96, 130 - step, 350)
        elif i > 2 and tries > 12:
            swipe(96, 165, 96, 35, 260)
        else:
            swipe(96, 130, 96, 130 - step, 350)
        time.sleep(0.9)
    return find(text)


def bottom(text):
    return scroll_to(text, 30, 45)


def to_top():
    for _ in range(12):
        swipe(96, 40, 96, 170, 160)
    time.sleep(1.5)


def press_row(text, tries=9):
    n = scroll_to(text, tries)
    if not n:
        return False
    poke(*middle(n))
    return True


def skip_rest():
    if timer():
        tap(96, 157)
        time.sleep(0.8)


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
    shell("logcat -b main -b system -c")


def awake():
    return (re.search(r"mWakefulness=(\w+)", shell("dumpsys power")) or [0, "?"])[1]


def service():
    raw = shell(f"dumpsys activity services {PKG}/.wear.workout.WorkoutService", 40)
    if "ServiceRecord{" not in raw:
        raw = shell(f"dumpsys activity services {PKG}", 40)
    part = raw[raw.find("WorkoutService"):] if "WorkoutService" in raw else ""
    return {"up": bool(part), "front": "isForeground=true" in part, "type": (re.search(r"types=(?:0x)?(\w+)", part) or [0, ""])[1]}


def locks():
    return [l.strip()[:110] for l in shell("dumpsys power").splitlines() if "hf:" in l and "_WAKE_LOCK" in l]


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
    if "find service" in raw:
        raw = shell("dumpsys vibrator", 60)
    zone = shell("date +%z")
    rows = []
    for line in raw.splitlines():
        if PKG not in line:
            continue
        spots = []
        for m in re.finditer(r"(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})", line):
            when = datetime.datetime.strptime(f"{kst().year}-{m[1]}{zone}", "%Y-%m-%d %H:%M:%S.%f%z").timestamp()
            spots.append(round(when - gap, 3))
        for m in re.finditer(r"(\w{3} \d{1,2}, \d{4}, \d{1,2}:\d\d:\d\d [AP]M)", line):
            when = datetime.datetime.strptime(m[1] + zone, "%b %d, %Y, %I:%M:%S %p%z").timestamp()
            spots.append(round(when + 0.5 - gap, 3))
        rows.append((spots, line.strip()))
    return raw, rows


class Recorder:
    def __init__(self, seconds=240):
        form = pb.AudioFormat(samplingRate=RATE, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
        self.first = time.time()
        self.call = stub.streamAudio(form, timeout=seconds)
        self.parts = []
        self.t = threading.Thread(target=self.read, daemon=True)
        self.t.start()

    def read(self):
        try:
            for packet in self.call:
                self.parts.append((time.time() - self.first, packet.audio))
        except grpc.RpcError:
            pass

    def stop(self, name=None):
        long = time.time() - self.first
        self.call.cancel()
        self.t.join(2)
        x = np.zeros(int((long + 1) * RATE), dtype=np.int16)
        at = 0
        for when, raw in self.parts:
            y = np.frombuffer(raw[: len(raw) // 2 * 2], dtype=np.int16)
            begin = int(when * RATE) - len(y)
            if begin - at > 0.12 * RATE or at == 0:
                at = max(at, begin)
            y = y[: max(0, len(x) - at)]
            x[at:at + len(y)] = y
            at += len(y)
        if name:
            w = wave.open(OUT + name + ".wav", "wb")
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
            w.writeframes(x.tobytes()); w.close()
        return x.astype(np.float32)


def level(x, hz, step=0.01, width=0.03):
    n, w = int(RATE * step), int(RATE * width)
    t = np.arange(w) / RATE
    probe = np.exp(-2j * np.pi * hz * t) * np.hanning(w)
    scale = 2 / np.sum(np.hanning(w))
    return np.array([abs(np.dot(x[i:i + w], probe)) * scale for i in range(0, max(0, len(x) - w), n)])


def pips(x, hz, least=1500, step=0.01):
    lines = level(x, hz, step)
    floor = max(least, float(np.max(lines)) * 0.3) if len(lines) else least
    on, runs, start = lines > floor, [], None
    for i, v in enumerate(list(on) + [False]):
        if v and start is None:
            start = i
        if not v and start is not None:
            if runs and (start - runs[-1][1]) * step < 0.2:
                runs[-1][1] = i
            else:
                runs.append([start, i])
            start = None
    return [(round(a * step + 0.015, 2), round((b - a) * step, 2)) for a, b in runs if (b - a) * step > 0.04]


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
    ontime = all(abs(p + ticks - i) <= limit for i, p in enumerate(first))
    whole = len(big) == 1 and 0.45 <= big[0][1] <= 0.75
    ok = len(near) == ticks and whole and abs(late) <= limit and ontime and all(0.8 <= s <= 1.2 for s in steps)
    detail = f"삑 {len(near)}번 {first} · 끝소리 {len(big)}번 {big[0][1] if big else ''}초, 끝나는 때와 {late}초 차이"
    if strict:
        return check(name, ok, detail)
    info(name, detail)
    return ok


def failures():
    return sum(1 for r in results if not r[1])


def jumped():
    return abs(clock_gap() - gap) > 2


def step(fn, again=True):
    before = failures()
    began = len(results)
    if jumped():
        info("가상 워치가 시계를 되돌려 놓아서 다시 맞춤", [round(gap), round(clock_gap())])
        set_clock(now())
    try:
        fn()
    except Exception as e:
        import traceback
        spot = traceback.extract_tb(e.__traceback__)[-1]
        check(fn.__name__ + " 끝까지 돎", False, f"{type(e).__name__}: {e} (line {spot.lineno} {spot.name})"[:300])
    if again and jumped():
        info("하는 동안 가상 워치가 시계를 바꿔 놓아서 이 시험을 처음부터 다시 함", [fn.__name__, round(gap), round(clock_gap())])
        del results[began:]
        note_crashes()
        return step(fn, False)
    if failures() > before:
        shot("x_" + fn.__name__)
        open(OUT + "x_" + fn.__name__ + ".txt", "w").write(shell("logcat -d -v epoch", 120))
    note_crashes()
    clear_logs()
    return fn


def loud():
    m = re.search(r"volume is (\d+)", shell("cmd media_session volume --stream 3 --get"))
    return int(m[1]) if m else None


def volume(n):
    shell(f"cmd audio set-volume 3 {n}; cmd media_session volume --stream 3 --set {n}")
    was = loud()
    if was is not None and was != n:
        shell(f"for i in $(seq {abs(was - n)}); do input keyevent {25 if was > n else 24}; done")
        time.sleep(4)
    info("소리 크기", [n, was, loud()])


def dream(on):
    shell(f"settings put secure doze_always_on {int(on)}; settings put global ambient_enabled {int(on)}")


def sleep_key():
    shell("input keyevent 223")


def wake_key():
    shell("input keyevent 224")


def flight(on):
    global flying
    flying = on
    said = shell(f"cmd connectivity airplane-mode {'enable' if on else 'disable'}")
    if on:
        time.sleep(1.5)
    else:
        until(online, 40, 1)
    return said


def online():
    return "0% packet loss" in shell("ping -c 1 -W 2 10.0.2.2", 15)


def top():
    return (re.search(r"([\w.]+)/[\w.]*?(\w+) t\d", shell("dumpsys activity activities | grep -m1 topResumedActivity")) or ["", "", ""])[2]


def keyboard(tries=5):
    for i in range(tries):
        press("Keyboard input")
        time.sleep(4)
        if top() == "WearRemoteInputActivity":
            time.sleep(2)
            if top() == "WearRemoteInputActivity":
                return i + 1
    return 0


def tap_keys(word):
    for c in word:
        tap(*KEYS[c])
        time.sleep(0.45)


def wait_text(text, seconds=15):
    return until(lambda: find(text), seconds, 0.6) is not None
