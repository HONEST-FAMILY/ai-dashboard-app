import wave
import numpy as np
from lib import SOUNDS, load

R = 16000


def cut(name):
    x = load(SOUNDS + name + ".wav", R)
    size = R // 100
    lines = np.array([np.sqrt(np.mean(x[i:i + size] ** 2)) for i in range(0, len(x) - size, size)])
    on = np.nonzero(lines > lines.max() * 0.04)[0]
    return x[on[0] * size:(on[-1] + 1) * size]


def save(name, x):
    with wave.open(SOUNDS + name + ".wav", "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(R)
        w.writeframes(np.clip(x, -32768, 32767).astype(np.int16).tobytes())
    return name


def line(name, *parts):
    return save(name, np.concatenate([np.zeros(int(p * R / 1000)) if isinstance(p, (int, float)) else cut(p) for p in parts]))


def kitchen(name, seconds=10, bang=9000, water=500):
    r = np.random.default_rng(3)
    x = r.normal(0, water, int(seconds * R))
    at = 0.4
    while at < seconds - 0.3:
        n = int(0.09 * R)
        x[int(at * R):int(at * R) + n] += r.normal(0, bang, n) * np.exp(-np.arange(n) / (0.018 * R))
        at += float(r.uniform(0.25, 0.9))
    return save(name, x)


def frames(path):
    raw = open(path, "rb").read()
    at = count = 0
    while at + 7 <= len(raw):
        if raw[at] != 0xFF or raw[at + 1] & 0xF6 != 0xF0:
            return count, False
        at += (raw[at + 3] & 3) << 11 | raw[at + 4] << 3 | raw[at + 5] >> 5
        count += 1
    return count, at == len(raw)
