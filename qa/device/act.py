import base64
from chat import *

PROBE = f"{APP}/.act.ActProbe"
LISTENER = f"{APP}/{APP}.ChatNotificationListener"
MUSIC = "com.honestfamily.qamusic"
TONES = (300, 520, 740)
asked = [0]


def up():
    return int(float(shell("cat /proc/uptime").split()[0]) * 1000)


def told(key):
    for line in shell("logcat -d -v raw -s QaAct:I", 30).split("\n"):
        if line.startswith(key + " "):
            return line[len(key) + 1:].strip()
    return None


def probe(todo, **more):
    asked[0] += 1
    key = f"k{asked[0]}"
    extra = " ".join(f"--es {name} {value}" for name, value in more.items())
    shell(f"am broadcast -n {PROBE} --es do {todo} --es key {key} {extra}", 90)
    return key


def ask(todo, wait=15, **more):
    key = probe(todo, **more)
    return until(lambda: told(key), wait, 0.1) or ""


def able():
    got = ask("able")
    return json.loads(got) if got else {}


def do(*acts, when="now", for_s=120, **more):
    steps = [{"tries": one if isinstance(one, list) else [one]} for one in acts]
    doing = {"key": "qa", "when": when, "for_s": for_s, "sound": None, "acts": steps}
    return probe("run", json=base64.b64encode(json.dumps(doing).encode()).decode(), **more)


def did(key, wait=25):
    got = until(lambda: told(key), wait, 0.1) or ""
    return json.loads(got[:got.rindex("]") + 1]) if got.startswith("[") else []


def ended(key, wait=25):
    return [one["result"] for one in did(key, wait)]


def gone(key):
    got = told(key + ".go")
    return int(got[1:]) if got else 0


def talk(on):
    got = ask("talk", on="yes" if on else "no")
    return int((re.search(r"@(\d+)", got) or [0, 0])[1])


def key(name):
    return {"act": "key", "key": name}


def music(since=0, part=""):
    rows = []
    for line in shell("logcat -d -v raw -s QaMusic:I", 30).split("\n"):
        got = re.match(r"(.*) @(\d+)$", line.strip())
        if got and int(got[2]) >= since and part in got[1]:
            rows.append((got[1], int(got[2])))
    return rows


def playing(since=0):
    rows = [what for what, _ in music(since) if what.startswith("sounding") or what == "quiet"]
    return rows[-1] if rows else ""


def tune(style="resume", song=0, position=0, slow=0, silent=False):
    since = up()
    shell(f"am start-foreground-service -n {MUSIC}/.MusicService --es style {style} --ei song {song} --ei position {position} --ei slow {slow} --ez silent {str(silent).lower()}")
    return until(lambda: music(since, "style" if silent else "sounding"), 10, 0.2)


def no_music():
    shell(f"am force-stop {MUSIC}")
    time.sleep(1)


def tones(x, least=250):
    rows = [level(x, hz, 0.05, 0.05) for hz in TONES]
    runs = []
    for i in range(min(map(len, rows))):
        loudest = [float(row[i]) for row in rows]
        now = int(np.argmax(loudest)) if max(loudest) > least else None
        if runs and runs[-1][0] == now:
            runs[-1][2] = (i + 1) * 0.05
        else:
            runs.append([now, i * 0.05, (i + 1) * 0.05])
    return [(now, round(a, 2), round(b, 2)) for now, a, b in runs if now is not None and b - a >= 0.12]


def loudness():
    return int(ask("volume") or -1)


def top():
    return (re.search(r"topResumedActivity=.*? (\S+/\S+) ", shell("dumpsys activity activities")) or ["", ""])[1]


def screen_on():
    return "mWakefulness=Awake" in shell("dumpsys power | grep -m1 mWakefulness=")


def access(on):
    shell(f"cmd notification {'allow' if on else 'disallow'}_listener {LISTENER}")
    time.sleep(3)


def overlay(on):
    shell(f"appops set {APP} SYSTEM_ALERT_WINDOW {'allow' if on else 'deny'}")
    time.sleep(0.5)


def wake_app():
    shell(f"am start -n {APP}/.MainActivity")
    on = until(lambda: service("voice.VoiceService")["front"], 25, 0.5)
    time.sleep(1.5)
    home()
    ask("wake")
    return bool(on)


def kill_app():
    said = shell(f"run-as {APP} kill -9 $(pidof {APP})")
    time.sleep(1.5)
    return said


def clean():
    talk(False)
    shell("cmd statusbar collapse")
    home()
    time.sleep(0.5)


def part(work):
    began = time.time()
    print(f"\n-- {work.__name__}", flush=True)
    try:
        work()
    except Exception:
        check(f"{work.__name__} 시험이 중간에 멈춤", False, traceback.format_exc()[-900:].replace("\n", " / "))
    try:
        clean()
    except Exception as e:
        info("뒷정리가 안 됨", e)
    info("걸린 시간", f"{work.__name__} {round(time.time() - began)}초")
    return work


def start():
    begin()
    info("재생기 설치", adb("install", "-r", "-g", "music.apk", timeout=180))
    shell("logcat -G 16M")
    shell(f"am start -n {MUSIC}/.MusicActivity")
    time.sleep(2)
    home()
    check("시험 창구가 열림", ask("wake") == "ready")
    time.sleep(2)


def flow(name, act, first="press", wait=5.5, linger=0.5, **player):
    shell("cmd audio set-volume 3 15")
    check(f"{name}: 재생기가 준비됨", tune(**player))
    time.sleep(1.2)
    rec = Recorder()
    time.sleep(0.6)
    since = up()
    talk(True)
    if not player.get("silent"):
        until(lambda: music(since, "quiet"), 5, 0.1)
    on = ask("moves")
    if first == "press":
        one = do(act)
        got = did(one)
        time.sleep(linger)
        given = talk(False)
    else:
        given = talk(False)
        one = do(act)
        got = did(one)
    time.sleep(wait)
    x = rec.stop("flow_" + re.sub(r"\W+", "_", name))
    went = gone(one)
    rows = music(went)
    songs = [(what, at - went) for what, at in rows if what.startswith("song ")]
    sounds = [(what, at - given) for what, at in rows if what.startswith("sounding")]
    seen = {
        "result": [r["result"] for r in got],
        "ms": [r["ms"] for r in got],
        "moves": on,
        "pressed": [what for what, _ in rows if what.startswith("pressed")],
        "songs": songs,
        "sounds": sounds,
        "last": playing(went) or playing(),
        "tones": tones(x),
        "given": given - went,
    }
    info(name, seen)
    return seen


def problems():
    info("앱 오류", shell("logcat -d | grep -E 'FATAL|ANR in|AndroidRuntime: |QaAct *: error' | tail -20"))
