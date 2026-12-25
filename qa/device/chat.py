import traceback
from lib import *

SAYS = [f[4:-4] for f in sorted(os.listdir(SOUNDS)) if f.startswith("say_")]
PIN = "1234"
CARD = f"{APP}/.voice.VoiceTalkActivity"


def home():
    shell("input keyevent 3")


def back():
    shell("input keyevent 4")


def state():
    return (find(rid="text_voice_state") or {}).get("text", "")


def words():
    raw = shell("dumpsys notification --noredact | grep -A60 ' id=2930 ' | grep -m1 android.text")
    return (re.search(r"\((.*)\)", raw) or ["", ""])[1]


def phase():
    now = words()
    for key, name in (("레시피", "cooking"), ("말씀하세요", "hearing"), ("알아보고", "thinking"), ("대답하고", "answering"), ("듣고 있어요", "waiting"), ("다시 열어", "waiting"), ("쉬", "resting")):
        if key in now:
            return name
    return "off"


def settled(seconds=40):
    return until(lambda: phase() == "waiting", seconds, 0.3)


def pretend():
    return shell(f"run-as {APP} sh -c 'mkdir -p files; echo {{}} > files/qa-look.json; cat files/qa-look.json'")


def free():
    shell(f"dumpsys deviceidle whitelist +{APP}")


def is_free():
    return APP in shell("dumpsys deviceidle whitelist")


def switch_off():
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(2)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    tap(find(rid="switch_voice"))
    off = until(lambda: not service("voice.VoiceService")["up"], 15, 0.5)
    home()
    time.sleep(1)
    return bool(off)


def switch_on_again():
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(2)
    check("듣기를 다시 켬", switch_on(), state())
    home()


def switch_on():
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    for _ in range(3):
        tap(until(lambda: find(rid="button_on"), 10, 0.5))
        on = until(lambda: "폰 마이크로 듣고 있어요" in state(), 20)
        if on:
            return on
    return None


def begin(apk="app.apk"):
    check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
    info("설치", adb("install", "-r", "-g", apk, timeout=180))
    free()
    korean()
    shell("logcat -c")
    shell(f"am start -n {APP}/.MainActivity")
    check("앱 화면", until(lambda: log("page"), 60))
    time.sleep(3)
    check("켜면 바로 듣기 시작", switch_on(), state())
    home()
    info("한가해질 때까지", calm(60))


def voices(x):
    return clips(x, replies() | {"say_" + name: SOUNDS + f"say_{name}.wav" for name in SAYS})


def let_go(t):
    sent = t.turns()
    after = sent[0]["t"] / 1000 - t.rec.first if sent else 0
    return "looking" in t.said or (sent and loud(t.x, after + 6, after + 10) > 0.7)


def names(x):
    found = {}
    for at, name, share in voices(x):
        found.setdefault(name, (at, share))
    return found


def long_of(sound):
    w = wave.open(SOUNDS + sound + ".wav")
    return w.getnframes() / w.getframerate()


def long_of_clip(clip):
    w = wave.open(CLIPS + clip + ".wav")
    return w.getnframes() / w.getframerate()


def loud(x, a, b, floor=150):
    part = x[int(max(0, a) * RATE):int(b * RATE)]
    step = RATE // 50
    return round(sum(np.sqrt(np.mean(part[i:i + step] ** 2)) > floor for i in range(0, len(part) - step, step)) / 50, 2)


spots = {}


def card():
    got, lines = {}, []
    spots.clear()
    for n in nodes():
        rid = n.get("resource-id", "").split("/")[-1]
        text = n.get("text", "")
        if rid:
            spots[rid] = n
        if rid.startswith(("text_row_", "text_change_")):
            lines.append(text)
        elif text and rid.startswith(("text_voice_", "button_voice_")):
            got[rid.replace("text_voice_", "").replace("button_voice_", "")] = text
    got["rows"] = lines
    return got


def open_card(turn=0):
    more = f" --el turn {turn}" if turn else ""
    shell(f"am start -n {CARD} --ez watch_only true{more}")
    time.sleep(1.2)


def press(name, seen=False):
    return tap(spots.get(f"button_voice_{name}") if seen else find(rid=f"button_voice_{name}"))


def notice(number, text="", seconds=0):
    look = lambda: [r for r in notices() if r["id"] == str(number) and text in r["title"] + r["text"]]
    return (until(look, seconds, 0.7) if seconds else look()) or []


def rows(since=0):
    kept = shell(f"run-as {APP} cat no_backup/voice-listening.log")
    found = {}
    for one in [r for x in log("listening") for r in x["rows"]]:
        found[one["key"]] = one
    for line in kept.split("\n"):
        try:
            one = json.loads(line)
            found[one["key"]] = one
        except (ValueError, KeyError, TypeError):
            continue
    return sorted((r for r in found.values() if r["at"] >= since), key=lambda r: r["at"])


def talks(since):
    return [r["detail"] for r in rows(since) if r["event"] == "talk"]


def server():
    return call("/state")


def lock():
    shell(f"locksettings set-pin {PIN}")
    shell("settings put secure lock_screen_lock_after_timeout 0")
    dark()


def dark():
    shell("input keyevent 223")
    time.sleep(2.5)


def locked():
    raw = shell("dumpsys window policy | grep -iE 'showing=|mShowingLockscreen|isKeyguardShowing' | head -3")
    return "showing=true" in raw or "mShowingLockscreen=true" in raw or "isKeyguardShowing=true" in raw


def enter_pin():
    shell(f"input text {PIN}")
    shell("input keyevent 66")
    time.sleep(2)


def unlock():
    shell("input keyevent 224")
    time.sleep(0.7)
    for _ in range(3):
        if not locked():
            return
        shell("wm dismiss-keyguard")
        time.sleep(1.2)
        enter_pin()


def no_lock():
    unlock()
    info("잠금 없앰", shell(f"locksettings clear --old {PIN}"))
    if locked():
        shell("wm dismiss-keyguard")
        until(lambda: not locked(), 6, 0.5) or info("잠금 화면이 안 걷힘")


def unfold(part):
    row = find(part, part=True)
    if not row:
        return
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", row["bounds"]))
    for n in nodes():
        if (n.get("content-desc") or "").lower() in ("expand", "펼치기", "확장"):
            a, b, c, d = map(int, re.findall(r"\d+", n["bounds"]))
            if abs((b + d) / 2 - (y1 + y2) / 2) < 160:
                tap(n)
                return time.sleep(1)
    shell(f"input swipe {(x1 + x2) // 2} {(y1 + y2) // 2} {(x1 + x2) // 2} {(y1 + y2) // 2 + 400} 500")
    time.sleep(1)


def reveal(label, part):
    for _ in range(4):
        node = find(label)
        if node:
            return node
        if not find(part, part=True):
            shell("cmd statusbar expand-notifications")
            time.sleep(1.2)
        unfold(part)
    return find(label)


LETTER = "안녕하세요, 자료는 금요일까지 보내 드릴게요."


def helper():
    if "com.honestfamily.player" not in shell("pm list packages com.honestfamily.player"):
        info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))


def copied():
    helper()
    shell("logcat -c -b main")
    shell("am start -n com.honestfamily.player/.ClipActivity")
    got = until(lambda: re.search(r"clip (\w+) (.*)", shell("logcat -d -s QaPlayer:I | grep ' clip ' | tail -1")), 6, 0.3)
    back()
    time.sleep(0.8)
    return got.groups() if got else ("", "")


def toasted(text, seconds=2.5):
    return until(lambda: text in shell("dumpsys notification | grep -i toastrecord"), seconds, 0.1)


def closed(seconds=20):
    began = time.time()
    return until(lambda: not showing(), seconds, 0.2) and round(time.time() - began, 1)


def hush(on):
    helper()
    shell(f"am start-foreground-service -n com.honestfamily.player/.PlayerService --ez mute {str(on).lower()}")
    time.sleep(1.5)
    return shell("logcat -d -s QaPlayer:I | grep 'mic mute' | tail -1")


def skips(since):
    return [r["detail"] for r in rows(since) if r["event"] == "wake_skip"]


def wakes(since):
    return [r["detail"] for r in rows(since) if r["event"] == "wake"]


def clock():
    return float(shell("echo $EPOCHREALTIME"))


def soon(least=75):
    now = clock()
    due = (int(now) // 60 + 1) * 60
    while due - now < least:
        due += 60
    return due


def schedule(number, title, due, before=10):
    day, hour, minute = shell(f"date -d @{due + before * 60} '+%Y-%m-%d %H %M'").split()
    return {"id": number, "title": title, "scheduled_date": day, "start_minute": int(hour) * 60 + int(minute), "is_done": False, "reminders": [before]}


def planned(key):
    return sum("Alarm{" in line for line in shell(f"dumpsys alarm | grep -B1 'tag=.*dashboard.{key}'").split("\n"))


def rung(title):
    raw = shell("dumpsys notification --noredact", 60)
    for block in raw.split("NotificationRecord(")[1:]:
        if f"pkg={APP} " in block[:400] and "channel=schedule_reminders" in block and f"({title})" in block:
            at = re.search(r"mCreationTimeMs=(\d+)", block)
            return int(at[1]) / 1000 if at else clock()
    return None


def lateness(title, due, spare=25):
    while clock() < due + spare:
        at = rung(title)
        if at:
            return round(at - due, 1)
        time.sleep(1)
    return None


def showing():
    return "VoiceTalkActivity" in shell("dumpsys activity activities | grep -E 'ResumedActivity' | head -4")


def awake():
    return "mWakefulness=Awake" in shell("dumpsys power | grep -m1 mWakefulness=")


def ears():
    now = float(shell("echo $EPOCHREALTIME") or 0)
    return {"빈 초": holes(f"{now - 20:.3f}"), "다시 연 횟수": reopened(f"{now - 60:.3f}"), "마지막 기록": [r["event"] + str(r["detail"]) for r in rows()[-3:]]}


class Chat:
    def __init__(self, name, *script, **server):
        ctl(script=list(script), **server)
        self.name, self.since = name, int(time.time() * 1000)
        self.rec = Recorder(360)
        self.marks, self.said, self.x = [], {}, None
        time.sleep(1)

    def mark(self, what):
        self.marks.append((what, round(self.rec.now(), 2)))

    def at(self, what, nth=-1):
        when = [t for name, t in self.marks if name == what]
        return when[nth] if when else 0

    def call(self, sound="wake1", tries=3):
        for n in range(tries):
            mic(sound)
            self.mark("불렀음")
            if until(lambda: phase() not in ("waiting", "resting", "off"), 1.8, 0.05):
                return True
        info("부름을 못 알아들음", [words(), ears()])
        return False

    def wait(self, *names, seconds=40):
        got = until(lambda: phase() in names, seconds, 0.05)
        self.mark("/".join(names))
        return bool(got)

    def say(self, *sounds, after=0.35, once=False):
        ok = self.wait("hearing")
        time.sleep(after)
        for sound in sounds:
            mic(sound)
            self.mark(sound)
        if not until(lambda: phase() != "hearing", 2.8, 0.05) and not once:
            info("폰이 못 들어서 한 번 더 말함", sounds)
            for sound in sounds:
                mic(sound)
                self.mark(sound)
        until(lambda: phase() != "hearing", 12, 0.05)
        return ok

    def end(self, seconds=50, spare=1.2):
        self.over = self.wait("waiting", "resting", "off", seconds=seconds)
        time.sleep(spare)
        self.x = self.rec.stop(self.name)
        self.heard = voices(self.x)
        self.said = {}
        for at, name, share in self.heard:
            self.said.setdefault(name, (at, share))
        info(self.name, f"{self.marks} 폰이 한 말 {self.heard} 서버 {[(round(c['t'] / 1000 - self.rec.first, 2), c['p'].replace('/api/voice', ''), c.get('bytes')) for c in log('voice', self.since)]}")
        return self

    def posts(self, part=""):
        return [c for c in log("voice", self.since) if part in c["p"]]

    def turns(self):
        return [c for c in self.posts("/voice/turns") if "file" in c]

    def replies(self):
        return self.posts("/reply")

    def after(self, name):
        start = self.said.get(name, (0, 0))[0]
        return [n for at, n, _ in self.heard if at > start + 0.3]

    def times(self, name):
        return [at for at, n, _ in self.heard if n == name]


def tidy():
    ctl(script=[], down=False, refuse=0, speech="ok", limit=False, signed_out=False, delay=1500, busy_cancel=False, begun=False, ago=0, alarms_down=False, found_down=0, found_gone=False, files=[], flow={})
    shell("cmd statusbar collapse")
    if not settled(45):
        info("아직 안 끝남", words())
    home()
    time.sleep(1)


def reopened(since):
    lines = shell(f"logcat -d -v epoch -T {since} | grep 'joining producerThread'", 90).split("\n")
    return sum("joining producerThread" in line and "adbd" not in line and "grep" not in line for line in lines)


def holes(since):
    seen = {}
    for line in shell(f"logcat -d -v epoch -T {since} | grep 'timeout waiting for tinyalsa'", 90).split("\n"):
        at = re.match(r"\s*(\d+)\.\d", line)
        if at:
            seen[at[1]] = seen.get(at[1], 0) + 1
    return sum(n >= 4 for n in seen.values())


def scene(work):
    began = time.time()
    print(f"\n-- {work.__name__}", flush=True)
    for time_ in (1, 2, 3):
        before = len(results)
        dropped.clear()
        since = shell("echo $EPOCHREALTIME")[:14]
        try:
            work()
        except Exception:
            check(f"{work.__name__} 시험이 중간에 멈춤", False, traceback.format_exc()[-700:].replace("\n", " / "))
        tidy()
        bad = [name for name, ok, _ in results[before:] if not ok]
        lost = holes(since) if bad else 0
        if not bad or time_ == 3 or (time_ == 2 and not dropped and lost < 3):
            break
        del results[before:]
        twice.append([work.__name__, len(bad), lost, len(dropped)])
        print(f"INFO {work.__name__} 을 처음부터 다시 함 (위 결과는 세지 않음) | 안 된 것 {bad} | 마이크 소리가 비었던 초 {lost} | 안 들어간 소리 {dropped}", flush=True)
        if locked():
            no_lock()
    info("걸린 시간", f"{work.__name__} {round(time.time() - began)}초")
    return work


def errors():
    info("기록에 남은 문제", [r["detail"] for r in rows() if r["event"] == "error"])
    info("앱 오류", shell("logcat -d | grep -E 'FATAL|ANR in|AndroidRuntime: |HonestVoice' | tail -20"))
