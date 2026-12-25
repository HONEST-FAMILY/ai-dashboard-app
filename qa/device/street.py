import sys
from sounds import R
from act import *

VOICES = 10
SNR = 5
STEP = R // 50
AHEAD = {"loop": 0.2}


def clip(name):
    return load(SOUNDS + "v/" + name + ".wav", R)


def rms(x):
    return float(np.sqrt(np.mean(np.asarray(x, np.float64) ** 2)))


def wind(n, seed):
    r = np.random.default_rng([seed, 2919])

    def slope(power):
        f = np.fft.rfft(r.standard_normal(n))
        k = np.fft.rfftfreq(n, 1 / R)
        k[0] = k[1]
        y = np.fft.irfft(f * np.maximum(k, 20) ** (-power), n)
        return y / rms(y)

    t = np.arange(n) / R
    gust = 0.6 + 0.4 * np.sin(2 * np.pi * 0.7 * t + r.uniform(0, 6)) + 0.25 * np.sin(2 * np.pi * 2.3 * t + r.uniform(0, 6))
    return slope(1.0) * np.clip(gust, 0.15, None) + 0.35 * slope(0.5)


def noise(kind, seed):
    if kind == "wind":
        x = wind(20 * R, seed)
    elif kind in ("road", "song", "loop"):
        x = np.roll(clip("noise_road" if kind == "road" else "noise_song"), -(seed % 17) * R)
    else:
        return None
    return x / rms(x)


def hurry(done=[]):
    if not done:
        done.append(subprocess.run(["sudo", "-n", "chrt", "-a", "-r", "-p", "20", str(os.getpid())], capture_output=True, text=True).returncode)
        info("소리 넣는 쪽을 먼저 돌게 함", done[0])


class Street:
    def __init__(self, kind, seed, rec, loud=2600):
        self.kind, self.rec, self.back = kind, rec, noise(kind, seed)
        self.gain = loud * 10 ** (-SNR / 20)
        self.hiss = np.random.default_rng(1).normal(0, 6, R)
        self.said, self.now_, self.shut = [], None, False
        self.played = 0.0
        hurry()
        self.begin = time.time()
        self.worker = threading.Thread(target=self.run, daemon=True)
        self.worker.start()

    def __enter__(self):
        time.sleep(0.7)
        return self

    def __exit__(self, *_):
        self.shut = True
        self.worker.join(4)

    def tune_on(self):
        raw = b"".join(part for _, part in self.rec.parts[-6:])
        x = np.frombuffer(raw[: len(raw) // 2 * 2], dtype=np.int16)[-RATE // 10:].astype(np.float32)
        return len(x) >= RATE // 20 and max(float(np.max(level(x, hz, 0.02, 0.04), initial=0)) for hz in TONES) > 250

    def packets(self):
        form = pb.AudioFormat(samplingRate=R, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
        i = 0
        while not self.shut:
            late = self.begin + i / 50 - AHEAD.get(self.kind, 0.6) - time.time()
            if late > 0:
                time.sleep(late)
            x = np.take(self.hiss, range(i * STEP, (i + 1) * STEP), mode="wrap").copy()
            if self.back is not None and (self.kind != "loop" or self.tune_on()):
                x += self.gain * np.take(self.back, range(i * STEP, (i + 1) * STEP), mode="wrap")
            if self.now_ is None and self.said:
                self.now_ = [self.said.pop(0), 0]
            if self.now_:
                (sound, done), at = self.now_
                part = sound[at:at + STEP]
                x[:len(part)] += part
                self.now_[1] += STEP
                if self.now_[1] >= len(sound):
                    self.played = self.begin + i / 50 + len(part) / R
                    self.now_ = None
                    done.set()
            yield pb.AudioPacket(format=form, timestamp=int(time.time() * 1e6), audio=np.clip(x, -32768, 32767).astype(np.int16).tobytes())
            i += 1

    def run(self):
        try:
            stub.injectAudio(self.packets(), timeout=240)
        except grpc.RpcError as e:
            info("소리가 폰에 안 들어감", e.code())
            dropped.append(self.kind)

    def say(self, *parts):
        sound = np.concatenate([np.zeros(int(p * R / 1000)) if isinstance(p, (int, float)) else p for p in parts])
        done = threading.Event()
        self.said.append((sound, done))
        done.wait(len(sound) / R + 5)
        left = self.played - time.time()
        if left > 0:
            time.sleep(left)
        return self.played


def up_gap():
    best = None
    for _ in range(7):
        a = time.time()
        u = float(shell("cat /proc/uptime").split()[0])
        b = time.time()
        if best is None or b - a < best[1]:
            best = (u - (a + b) / 2, b - a)
    return best[0]


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def awake_now():
    return phase() not in ("waiting", "resting", "off")


def called(street, wake, tries=4):
    for n in range(1, tries + 1):
        street.say(clip(wake))
        if until(awake_now, 1.8, 0.05):
            return n
    return 0


def pressed(since):
    return [what for what, _ in music(since) if what.startswith("pressed")]
