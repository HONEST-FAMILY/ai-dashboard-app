import json, os, re, subprocess, sys, threading, time, urllib.request, wave, xml.etree.ElementTree as ET
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.environ.get("OUT", HERE + "/out/")
SERIAL = os.environ.get("SERIAL", "emulator-5554")
APP = "com.honestfamily.dashboard"
SOUNDS = HERE + "/sounds/"
CLIPS = HERE + "/../../app/src/main/assets/voice/replies/"
RATE = 24000
os.makedirs(OUT, exist_ok=True)
results = []


def run(args, timeout=60):
    p = subprocess.run(args, capture_output=True, text=True, timeout=timeout)
    return (p.stdout + p.stderr).strip()


def adb(*args, timeout=60):
    return run(["adb", "-s", SERIAL, *args], timeout)


def shell(command, timeout=60):
    return adb("shell", command, timeout=timeout)


def call(path, data=None):
    body = json.dumps(data).encode() if data is not None else None
    with urllib.request.urlopen(urllib.request.Request("http://127.0.0.1:18939" + path, data=body), timeout=20) as r:
        return json.loads(r.read())


def ctl(**kw):
    return call("/ctl", kw)


def log(kind=None, since=0):
    return [x for x in call("/log") if (kind is None or x.get("kind") == kind) and x["t"] >= since]


def js(code, wait=8):
    key = f"c{time.time()}"
    call("/run", {"id": key, "js": code})
    end = time.time() + wait
    while time.time() < end:
        got = [x for x in log("did") if x.get("id") == key]
        if got:
            return got[0]["value"]
        time.sleep(0.15)
    return None


def check(name, ok, detail=""):
    results.append((name, bool(ok), str(detail)))
    print(("PASS " if ok else "FAIL ") + name + (f" | {detail}" if detail != "" else ""), flush=True)
    return bool(ok)


def info(name, value):
    print(f"INFO {name} | {value}", flush=True)


def finish():
    bad = [r for r in results if not r[1]]
    print(f"== {len(results) - len(bad)} pass, {len(bad)} fail", flush=True)
    with open(OUT + "results.json", "w") as f:
        json.dump(results, f, ensure_ascii=False, indent=1)
    open(OUT + "logcat.txt", "w").write(shell("logcat -d -v time", 120))
    sys.exit(1 if bad else 0)


def until(test, seconds, step=0.3):
    end = time.time() + seconds
    while time.time() < end:
        got = test()
        if got:
            return got
        time.sleep(step)
    return None


def boot_wait(seconds=240):
    ok = until(lambda: shell("getprop sys.boot_completed") == "1", seconds, 2)
    until(lambda: "package:" in shell("pm path android"), 60, 2)
    for port in (3919, 18939):
        adb("reverse", f"tcp:{port}", f"tcp:{port}")
    shell("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0")
    shell("settings put system notification_cooldown_enabled 0; settings put system screen_off_timeout 1800000; cmd media_session volume --stream 3 --set 15; cmd media_session volume --stream 3 --set 12")
    return bool(ok)


def clock_gap():
    best = None
    for _ in range(7):
        a = time.time()
        t = shell("echo $EPOCHREALTIME")
        b = time.time()
        try:
            gap = float(t) - (a + b) / 2
        except ValueError:
            continue
        if best is None or b - a < best[1]:
            best = (gap, b - a)
    return best[0] if best else 0.0


def shot(name):
    path = OUT + name + ".png"
    with open(path, "wb") as f:
        subprocess.run(["adb", "-s", SERIAL, "exec-out", "screencap", "-p"], stdout=f, timeout=60)
    return path


def nodes():
    for _ in range(3):
        said = shell("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml", 40)
        text = shell("cat /sdcard/u.xml")
        if "<hierarchy" in text:
            root = ET.fromstring(text[text.index("<hierarchy"):text.rindex(">") + 1])
            return [n.attrib for n in root.iter("node")]
        time.sleep(0.6)
    info("no screen dump", said[:120])
    return []


def find(text=None, rid=None, part=False):
    for n in nodes():
        label = n.get("text") or n.get("content-desc") or ""
        if rid and not n.get("resource-id", "").endswith("/" + rid):
            continue
        if text and not (text in label if part else text.lower() == label.lower()):
            continue
        return n
    return None


def tap(node):
    if not node:
        return False
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
    shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    return True


def texts():
    return [n.get("text") for n in nodes() if n.get("text")]


def notices():
    raw = shell("dumpsys notification --noredact", 60)
    rows = []
    for block in raw.split("NotificationRecord(")[1:]:
        if f"pkg={APP} " not in block[:400]:
            continue
        rows.append({
            "id": (re.search(r" id=(\d+)", block) or [0, "0"])[1],
            "title": (re.search(r"android\.title=\w+ \((.*?)\)\n", block) or [0, ""])[1],
            "text": (re.search(r"android\.text=\w+ \((.*?)\)\n", block) or [0, ""])[1],
            "channel": (re.search(r"channel=(\w+)", block) or [0, ""])[1],
        })
    return rows


def service(name):
    raw = shell(f"dumpsys activity services {APP}/.{name}", 40)
    return {"up": f"{name}" in raw and "ServiceRecord{" in raw, "front": "isForeground=true" in raw, "type": (re.search(r"types=0x(\w+)", raw) or [0, ""])[1]}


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


def load(path, rate=RATE):
    w = wave.open(path)
    x = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float32)
    if w.getnchannels() == 2:
        x = x.reshape(-1, 2).mean(axis=1)
    if w.getframerate() != rate:
        n = int(len(x) * rate / w.getframerate())
        x = np.interp(np.linspace(0, len(x) - 1, n), np.arange(len(x)), x)
    return x


def find_clip(x, clip, least=0.5):
    y = load(CLIPS + clip + ".wav" if "/" not in clip else clip)
    x, y = x[::2], y[::2]
    if len(x) < len(y):
        return None
    n = 1 << int(np.ceil(np.log2(len(x) + len(y))))
    corr = np.fft.irfft(np.fft.rfft(x, n) * np.conj(np.fft.rfft(y, n)), n)[: len(x) - len(y) + 1]
    power = np.concatenate([[0], np.cumsum(x.astype(np.float64) ** 2)])
    energy = np.sqrt((power[len(y):] - power[: len(x) - len(y) + 1]) * np.sum(y.astype(np.float64) ** 2) + 1)
    score = corr / energy
    i = int(np.argmax(score))
    return (round(i * 2 / RATE, 2), round(float(score[i]), 2)) if score[i] >= least else None


def heard(x):
    found = {}
    for f in sorted(os.listdir(CLIPS)):
        hit = find_clip(x, f[:-4])
        if hit:
            found[f[:-4]] = hit
    said = find_clip(x, SOUNDS + "said.wav")
    if said and ("created" not in found or abs(found["created"][0] - said[0]) > 0.5):
        found["said"] = said
    return dict(sorted(found.items(), key=lambda kv: kv[1][0]))


def mic(name, wait=True):
    p = subprocess.Popen(["paplay", "--device=mic", SOUNDS + name + ".wav"])
    if wait:
        p.wait()
    return p


def memory():
    return shell(f"dumpsys meminfo {APP} | grep -E 'TOTAL PSS|TOTAL:' | head -1")
