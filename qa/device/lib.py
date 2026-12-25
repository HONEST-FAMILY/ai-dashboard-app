import atexit, json, os, re, subprocess, sys, threading, time, urllib.request, wave, xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor
import grpc
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE + "/proto")
import emulator_controller_pb2 as pb
import emulator_controller_pb2_grpc as rpc

OUT = os.environ.get("OUT", HERE + "/out/")
SERIAL = os.environ.get("SERIAL", "emulator-5554")
APP = "com.honestfamily.dashboard"
SOUNDS = HERE + "/sounds/"
CLIPS = HERE + "/../../app/src/main/assets/voice/replies/"
RATE = 24000
stub = rpc.EmulatorControllerStub(grpc.insecure_channel(os.environ.get("GRPC", "127.0.0.1:8580")))
os.makedirs(OUT, exist_ok=True)
results = []
twice = []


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
    print(f"== 한 번 더 한 장면 {len(twice)}: {twice}", flush=True)
    with open(OUT + "results.json", "w") as f:
        json.dump(results, f, ensure_ascii=False, indent=1)
    sys.exit(1 if bad else 0)


@atexit.register
def keep_log():
    open(OUT + "logcat.txt", "w").write(shell("logcat -d -v time", 120))
    adb("pull", f"/sdcard/Android/data/{APP}/files/missed", OUT + "missed", timeout=60)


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
    shell("settings put system notification_cooldown_enabled 0; settings put system screen_off_timeout 1800000; cmd audio set-volume 3 15")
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


def korean():
    shell(f"cmd locale set-app-locales {APP} --locales ko-KR")


def shot(name):
    path = OUT + name + ".png"
    with open(path, "wb") as f:
        subprocess.run(["adb", "-s", SERIAL, "exec-out", "screencap", "-p"], stdout=f, timeout=60)
    return path


def nodes():
    for _ in range(5):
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


def actions(notice):
    raw = shell("dumpsys notification --noredact", 60)
    for block in raw.split("NotificationRecord(")[1:]:
        if f"pkg={APP} " in block[:400] and re.search(rf" id={notice}\b", block):
            return re.findall(r'\[\d+\] "(.*?)" ->', block)
    return []


def ticks():
    row = [int(x) for x in shell("head -1 /proc/stat").split()[1:9]]
    return sum(row), row[3] + row[4]


def calm(seconds=120, most=0.55):
    began = time.time()
    seen = []
    while time.time() - began < seconds:
        a = ticks()
        time.sleep(3)
        b = ticks()
        seen.append(round(1 - (b[1] - a[1]) / max(1, b[0] - a[0]), 2))
        if seen[-1] < most:
            break
    return round(time.time() - began, 1), seen


def service(name):
    raw = shell(f"dumpsys activity services {APP}/.{name}", 40)
    return {"up": f"{name}" in raw and "ServiceRecord{" in raw, "front": "isForeground=true" in raw, "type": (re.search(r"types=0x(\w+)", raw) or [0, ""])[1]}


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

    def now(self):
        return time.time() - self.first

    def sound(self):
        long = self.now()
        x = np.zeros(int((long + 1) * RATE), dtype=np.int16)
        at = 0
        for when, raw in list(self.parts):
            y = np.frombuffer(raw[: len(raw) // 2 * 2], dtype=np.int16)
            begin = int(when * RATE) - len(y)
            if begin - at > 0.12 * RATE or at == 0:
                at = max(at, begin)
            y = y[: max(0, len(x) - at)]
            x[at:at + len(y)] = y
            at += len(y)
        return x

    def peek(self, since=0.0):
        return self.sound()[int(since * RATE):].astype(np.float32)

    def stop(self, name=None):
        x = self.sound()
        self.call.cancel()
        self.t.join(2)
        if name:
            kept = next(one for one in (name, *(f"{name}_{n}" for n in range(2, 99))) if not os.path.exists(OUT + one + ".wav"))
            w = wave.open(OUT + kept + ".wav", "wb")
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
            w.writeframes(x.tobytes()); w.close()
        return x.astype(np.float32)


SILENCE = 60.0


def level(x, hz, step=0.01, width=0.03):
    n, w = int(RATE * step), int(RATE * width)
    t = np.arange(w) / RATE
    probe = np.exp(-2j * np.pi * hz * t) * np.hanning(w)
    scale = 2 / np.sum(np.hanning(w))
    return np.array([abs(np.dot(x[i:i + w], probe)) * scale for i in range(0, max(0, len(x) - w), n)])


def pips(x, hz, least=4000, step=0.01):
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


def load(path, rate=RATE):
    w = wave.open(path)
    x = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float32)
    if w.getnchannels() == 2:
        x = x.reshape(-1, 2).mean(axis=1)
    if w.getframerate() != rate:
        n = int(len(x) * rate / w.getframerate())
        x = np.interp(np.linspace(0, len(x) - 1, n), np.arange(len(x)), x)
    return x


class Ears:
    HALF, PIECE, BIT, NEAR = RATE // 2, 3000, 1200, 2400

    def __init__(self, x):
        self.x = np.asarray(x[::2], dtype=np.float64)
        self.n = 1 << int(np.ceil(np.log2(len(self.x) + 2 * self.PIECE)))
        self.fft = np.fft.rfft(self.x, self.n)
        self.power = np.concatenate([[0], np.cumsum(self.x ** 2)])

    def scale(self, at, y):
        here = np.maximum(self.power[at + len(y)] - self.power[at], 0) + len(y) * SILENCE ** 2
        return np.sqrt(here * (np.sum(y ** 2) + 1))

    def everywhere(self, y):
        corr = np.fft.irfft(self.fft * np.conj(np.fft.rfft(y, self.n)), self.n)[: len(self.x) - len(y) + 1]
        return corr / self.scale(np.arange(len(corr)), y)

    def around(self, y, at):
        a = max(0, at - self.NEAR)
        part = self.x[a:at + len(y) + self.NEAR]
        if len(part) < len(y):
            return 0.0
        corr = np.fft.irfft(np.fft.rfft(part, 8192) * np.conj(np.fft.rfft(y, 8192)), 8192)[: len(part) - len(y) + 1]
        return float(np.max(corr / self.scale(a + np.arange(len(corr)), y)))

    def bits(self, y, size):
        cut = [(i, y[i:i + size]) for i in range(0, len(y) - size + 1, size)]
        return [(i, p) for i, p in cut if np.sqrt(np.mean(p ** 2)) > 200]

    def find(self, y):
        y = np.asarray(y[::2], dtype=np.float64)
        if len(self.x) < len(y):
            return []
        starts = []
        for i, piece in sorted(self.bits(y, self.PIECE), key=lambda one: -np.sum(one[1] ** 2))[:6]:
            got = self.everywhere(piece)
            for _ in range(4):
                k = int(np.argmax(got))
                if got[k] < 0.45:
                    break
                starts.append(k - i)
                got[max(0, k - self.NEAR):k + self.NEAR] = -1
        groups = []
        for start in sorted(starts):
            if groups and start - groups[-1][-1] < self.NEAR:
                groups[-1].append(start)
            else:
                groups.append([start])
        found = []
        for group in groups:
            start = max(0, int(np.median(group)))
            scores = np.array([self.around(p, start + i) for i, p in self.bits(y, self.BIT)])
            found.append((round(float(np.mean(scores >= 0.7)), 2), round(start / self.HALF, 2), round(len(y) / self.HALF, 2)))
        return found


def clips(x, paths, least=0.34):
    ears, hits, kept = Ears(x), [], []
    with ThreadPoolExecutor(3) as pool:
        for name, found in zip(paths, pool.map(lambda path: ears.find(load(path)), paths.values())):
            hits += [(share, at, long, name) for share, at, long in found if share >= least]
    for share, at, long, name in sorted(hits, reverse=True):
        if all(min(at + long, b + c) - max(at, b) <= 0.35 * min(long, c) for _, b, c, _ in kept):
            kept.append((share, at, long, name))
    return sorted((at, name, share) for share, at, long, name in kept)


def replies():
    return {f[:-4]: CLIPS + f for f in sorted(os.listdir(CLIPS)) if f.endswith(".wav")} | {"said": SOUNDS + "said.wav"}


def heard(x):
    found = {}
    for at, name, share in clips(x, replies()):
        found.setdefault(name, (at, share))
    return found


dropped = []


def mic(name, rate=16000, stop=None):
    sound, _, loud = name.partition("@")
    x, hiss = load(SOUNDS + sound + ".wav", rate), 6
    if loud:
        size = rate * 8 // 100
        x, hiss = x * float(loud) / max(np.std(x[i:i + size]) for i in range(0, len(x) - size, size)), 2
    x = np.clip(x + np.random.default_rng(1).normal(0, hiss, len(x)), -32768, 32767).astype(np.int16)
    return feed(name, x, rate, stop)


def feed(name, x, rate, stop=None):
    form = pb.AudioFormat(samplingRate=rate, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
    step = rate // 50
    begin = time.time()

    def packets():
        for i in range(0, len(x), step):
            if stop and stop.is_set():
                return
            late = begin + i / rate - 0.1 - time.time()
            if late > 0:
                time.sleep(late)
            yield pb.AudioPacket(format=form, timestamp=int(time.time() * 1e6), audio=x[i:i + step].tobytes())

    try:
        stub.injectAudio(packets(), timeout=len(x) / rate + 20)
    except grpc.RpcError as e:
        info(f"{name} 소리가 폰에 안 들어감", f"{e.code()} {round(time.time() - begin, 1)}초")
        dropped.append(name)
        return False
    left = begin + len(x) / rate - time.time()
    if left > 0 and not (stop and stop.is_set()):
        time.sleep(left)
    return True


def memory():
    return shell(f"dumpsys meminfo {APP} | grep -E 'TOTAL PSS|TOTAL:' | head -1")
