import html
from lib import *

SON, AUNT, STRANGER = "01000001234", "01000005678", "01000009999"
API = 0
HUSHED = {}


def sdk():
    return int(shell("getprop ro.build.version.sdk") or 0)


def start(korean=True, root=True):
    global API
    check("가상 폰이 켜짐", boot_wait(), shell("getprop ro.build.version.release"))
    API = sdk()
    if root:
        adb("root")
        time.sleep(2)
        adb("wait-for-device", timeout=60)
    if korean:
        shell("setprop persist.sys.locale ko-KR; settings put system system_locales ko-KR; setprop ctl.restart zygote")
        time.sleep(6)
        until(lambda: shell("getprop sys.boot_completed") == "1", 120, 2)
        boot_wait(120)
        time.sleep(4)
    shell("dumpsys battery unplug; dumpsys battery set level 80")
    shell("svc power stayon false; input keyevent 224; wm dismiss-keyguard")
    shell("logcat -G 8M")
    lock(True)
    settle()
    return API


def settle():
    began = time.time()
    try:
        said = shell("am wait-for-broadcast-idle", 150)
    except subprocess.TimeoutExpired:
        said = "timeout"
    if "nknown command" in said or "Error" in said[:40]:
        time.sleep(60)
    idle = round(time.time() - began, 1)
    info("밀린 일이 끝날 때까지", (idle, said[-60:], calm(150, 0.3)))


def lock(on):
    shell(f"locksettings set-disabled {'false' if on else 'true'}")
    return shell("locksettings get-disabled")


def secure(on):
    return shell("locksettings set-pin 1234" if on else "locksettings clear --old 1234")


def barred():
    return "deviceLocked=1" in shell("dumpsys trust | grep deviceLocked").replace(" ", "")


def unlock():
    for turn in range(4):
        shell("input keyevent 224; wm dismiss-keyguard")
        time.sleep(1.5 + turn)
        shell("input text 1234")
        time.sleep(0.5)
        shell("input keyevent 66")
        if until(lambda: not barred(), 4, 0.3) and "RUNNING_UNLOCKED" in shell("dumpsys user"):
            return True
        shell("input keyevent --longpress 67")
    return False


def system_screen(name):
    said = shell("dumpsys activity service com.android.systemui/.SystemUIService", 90)
    write_text(name + ".txt", said)
    return [l.strip()[:220] for l in said.splitlines() if APP in l and ("FSI" in l or "nterrupt" in l or "ull" in l)][-12:]


def write_text(name, words):
    with open(OUT + name, "w") as f:
        f.write(words)


def asks():
    return [r for r in notices() if r["id"] == "13"]


def crashes():
    said = shell("logcat -d -s AndroidRuntime:E", 60)
    hard = [l[:300] for l in shell("logcat -d -s libc:F", 60).splitlines() if "Fatal signal" in l and (APP[-15:] in l or "finder-mic" in l)]
    return [b[:900] for b in said.split("FATAL EXCEPTION")[1:] if f"Process: {APP}" in b[:400]] + hard


faults = [0]


def level(name, good, detail, sounding=None):
    if not good and card_faults() > faults[0]:
        info(name + " — 가상 폰 소리 장치가 고장 나 크기로는 못 봄", (detail, card_faults() - faults[0], sounding))
        return
    check(name, good, detail)


def card_faults():
    return int(shell("logcat -d | grep -c 'pcm_writei failed'", 60) or 0)


def player():
    said = shell("dumpsys audio", 60)
    uid = shell(f"stat -c %u /data/user_de/0/{APP}")
    rows = [l.strip() for l in said.splitlines() if "AudioPlaybackConfiguration" in l and f"u/pid:{uid}/" in l and "state:started" in l]
    return rows


def playing():
    rows = player()
    return bool(rows) and not any(re.search(r"mutedState:\s*(?!none)\w", r) for r in rows)


def install(path="app.apk", grant=True):
    said = adb("install", "-r", *(["-g"] if grant else []), path, timeout=240)
    return check("앱이 깔림", "Success" in said, said[-200:])


def install_from_web(path="app.apk"):
    adb("push", path, "/data/local/tmp/app.apk", timeout=240)
    said = shell("pm install --package-source 4 /data/local/tmp/app.apk", 240)
    if "Success" in said:
        return check("인터넷에서 받은 파일로 설치됨", True, shell(f"dumpsys package {APP} | grep -i -m3 packageSource"))
    info("내려받은 파일 표시는 안 됨", said[-160:])
    return install(path, False)


def shelf(family=((("아들"), SON),), voice=False):
    people = json.dumps([{"name": n, "number": m} for n, m in family], ensure_ascii=False)
    body = f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <string name=\"family\">{html.escape(people)}</string>\n    <boolean name=\"voice\" value=\"{'true' if voice else 'false'}\" />\n</map>\n"
    with open(OUT + "finder.xml", "w") as f:
        f.write(body)
    home_dir = f"/data/user_de/0/{APP}"
    shell(f"am force-stop {APP}")
    adb("push", OUT + "finder.xml", "/data/local/tmp/finder.xml")
    shell(f"mkdir -p {home_dir}/shared_prefs; cp /data/local/tmp/finder.xml {home_dir}/shared_prefs/finder.xml; chown -R $(stat -c %u:%g {home_dir}) {home_dir}/shared_prefs; chmod 771 {home_dir}/shared_prefs; chmod 660 {home_dir}/shared_prefs/finder.xml; restorecon -R {home_dir}")


def saved(key=None):
    text = shell(f"cat /data/user_de/0/{APP}/shared_prefs/finder.xml")
    got = {}
    for kind, name, value, inner in re.findall(r'<(\w+) name="([^"]+)"(?: value="([^"]*)")?\s*/?>(?:([^<]*)</\1>)?', text):
        got[name] = html.unescape(inner) if kind == "string" else value
    return got.get(key) if key else got


def free(on=True):
    shell(f"dumpsys deviceidle whitelist {'+' if on else '-'}{APP}")
    return f"{APP}" in shell("dumpsys deviceidle whitelist")


def launch():
    shell(f"am start -W -n {APP}/.MainActivity")
    time.sleep(1.5)


def home():
    shell("input keyevent 3")
    time.sleep(0.8)


def dark():
    shell("input keyevent 223")
    until(lambda: not awake(), 5)
    time.sleep(0.5)


def light():
    shell("input keyevent 224; wm dismiss-keyguard")
    time.sleep(0.8)


def awake():
    return "mWakefulness=Awake" in shell("dumpsys power | grep mWakefulness=")


def top():
    raw = shell("dumpsys activity activities | grep -E 'ResumedActivity'")
    found = re.findall(r"u\d+ ([\w.]+)/([\w.]+)", raw)
    return found[0][1].split(".")[-1] if found else ""


def phone_state():
    return (re.findall(r"mCallState=(\d)", shell("dumpsys telephony.registry")) or ["0"])


def gsm(what, number=SON):
    return adb("emu", "gsm", what, number)


def ring_in(number=SON):
    gsm("call", number)
    return until(lambda: "1" in phone_state(), 8, 0.15)


def hang(number=SON):
    gsm("cancel", number)
    return until(lambda: set(phone_state()) == {"0"}, 8, 0.15)


def refuse():
    return until(lambda: shell("input keyevent 6") and False or set(phone_state()) == {"0"}, 6, 0.3)


def loud():
    return service("RingService")["up"]


def once(number=SON, wait=8):
    began = time.time()
    gsm("call", number)
    return round(time.time() - began, 1) if until(loud, wait, 0.1) else 0


def hushed(seconds=3):
    began = time.time()
    return round(time.time() - began, 2) if until(lambda: not loud(), seconds, 0.05) else 0


def called_out():
    shell(f"am start-foreground-service -n {APP}/.RingService --es why VOICE")
    return bool(until(loud, 6, 0.1))


def call_screen():
    return [w for w in texts() if re.search("answer|decline|incoming|calling|받|거절|전화", w, re.I)]


def volume(stream, to=None):
    if to is not None:
        for command in (f"cmd audio set-volume {stream} {to}", f"cmd media_session volume --stream {stream} --set {to}", f"media volume --stream {stream} --set {to}"):
            shell(command)
            if volume(stream) == to:
                break
    for command in (f"cmd audio get-stream-volume {stream}", f"cmd media_session volume --stream {stream} --get", f"media volume --stream {stream} --get"):
        got = re.search(r"(?:volume is |-> ?|: ?)(\d+)", shell(command))
        if got:
            return int(got[1])
    return None


def ringer():
    got = re.search(r"mode \(external\) = (\w+)", shell("dumpsys audio"))
    return got[1] if got else ""


def dnd():
    got = re.search(r"mInterruptionFilter=(\d)", shell("dumpsys notification | grep -m1 mInterruptionFilter"))
    zen = shell("settings get global zen_mode")
    return zen if zen in "0123" else (got[1] if got else "")


def set_dnd(kind):
    shell(f"cmd notification set_dnd {kind}")
    time.sleep(0.6)
    return dnd()


def normal():
    if set(phone_state()) != {"0"}:
        for number in (SON, AUNT, STRANGER):
            gsm("cancel", number)
    shell("cmd notification set_dnd off")
    shell("cmd audio set-ringer-mode NORMAL")
    if ringer() != "NORMAL":
        shell("input keyevent 224")
        volume(2, 5)
    volume(2, 7)
    volume(4, 4)
    time.sleep(0.5)
    return ringer(), dnd(), volume(2), volume(4)


def hush(kind):
    if kind == "silent":
        shell("cmd audio set-ringer-mode SILENT")
        if ringer() == "NORMAL":
            volume(2, 0)
    elif kind == "vibrate":
        shell("cmd audio set-ringer-mode VIBRATE")
        if ringer() == "NORMAL":
            volume(2, 0)
        if ringer() == "NORMAL":
            press_down()
    elif kind == "faint":
        volume(2, 1)
    else:
        set_dnd(kind)
    time.sleep(0.5)
    return ringer(), dnd(), volume(2)


def allow_dnd(on):
    return shell(f"cmd notification {'allow' if on else 'disallow'}_dnd {APP}")


def decibel(x, a, b):
    part = x[int(a * RATE):int(b * RATE)]
    if len(part) < RATE // 4:
        return -99.0
    return round(float(20 * np.log10(np.sqrt(np.mean((part / 32768) ** 2)) + 1e-6)), 1)


def ours(x):
    found = clips(x, {"here": HERE_WAV}, 0.3)
    return found


def begins(x, floor=-34.0):
    step = RATE // 10
    for i in range(0, len(x) - step, step):
        if 20 * np.log10(np.sqrt(np.mean((x[i:i + step] / 32768) ** 2)) + 1e-6) > floor:
            return round(i / RATE, 1)
    return None


def ends(x, floor=-34.0):
    step = RATE // 10
    for i in range(len(x) - step, 0, -step):
        if 20 * np.log10(np.sqrt(np.mean((x[i:i + step] / 32768) ** 2)) + 1e-6) > floor:
            return round(i / RATE + 0.1, 1)
    return None


BELLS = (880, 1175, 1480, 1760)


def bell_ends(x, floor=-34.0):
    step = RATE // 5
    window = np.hanning(step)
    tones = np.fft.rfftfreq(step, 1 / RATE)
    near = np.any([abs(tones - bell) <= 15 for bell in BELLS], axis=0)
    for i in range(len(x) - step, 0, -step // 2):
        part = np.abs(np.fft.rfft(x[i:i + step] / 32768 * window))
        if 20 * np.log10(np.sqrt(2 * np.sum(part[near] ** 2) / step / np.sum(window ** 2)) + 1e-6) > floor:
            return round((i + step) / RATE, 1)
    return None


LOOP = 3.45


def sound_rows():
    pid, head, rows = shell(f"pidof {APP}"), "", []
    for line in shell("dumpsys media.audio_flinger", 60).splitlines():
        if "SRate" in line and "dB" in line:
            head = line
        elif " 24000 " in line and re.search(rf"(?<!\d){pid}(?!\d)", line):
            rows.append((head, line))
    return rows


def cuts():
    for head, line in sound_rows():
        row = line.split()
        if "yes" in row:
            at = row.index("24000") + 4
            return row[at:at + (5 if "PortVol" in head else 4)]
    return []


def whole(cut):
    return len(cut) >= 4 and {c.lstrip("-") for c in cut} == {"0"}


def steady(x, begin):
    step, said = RATE // 20, []
    for k in range(2):
        at = int((begin + k * LOOP) * RATE)
        part = (x[at:at + int(1.2 * RATE)] / 32768) ** 2
        rows = [float(np.mean(part[i:i + step])) for i in range(0, len(part) - step + 1, step)]
        said.append(round(float(10 * np.log10(np.percentile(rows, 75) + 1e-12)), 1) if len(rows) > 8 else -99.0)
    return said


def press_down():
    shell("input keyevent 224; wm dismiss-keyguard; input keyevent 3")
    time.sleep(1)
    for _ in range(14):
        shell("input keyevent 25")
        time.sleep(0.3)
    time.sleep(1)
    return ringer()


def quit_ring():
    if top() == "FoundActivity":
        shell("input keyevent 66")
    else:
        shell("input keyevent 25")
    if until(lambda: not loud(), 3, 0.1) is None:
        shell("input keyevent 24")
        return until(lambda: not loud(), 3, 0.1)
    return True


def still_off(seconds=4):
    return not until(loud, seconds, 0.2)


def still_on(seconds=4):
    return until(lambda: not loud(), seconds, 0.2) is None


def ready(family=(("아들", SON),), voice=False, grant=True):
    install(grant=grant)
    shelf(family, voice)
    free()
    launch()
    home()


def typed(name="Son", number=SON):
    launch()
    tap(find(rid="button_type"))
    time.sleep(1)
    tap(find(rid="edit_name"))
    shell(f"input text {name}")
    tap(find(rid="edit_number"))
    shell(f"input text {number}")
    shell("input keyevent 111")
    time.sleep(0.5)
    tap(find(rid="button1") or find("넣기"))
    time.sleep(1)


def flat():
    adb("emu", "sensor", "set", "acceleration", "0:0:9.81")


def pick_up():
    adb("emu", "sensor", "set", "acceleration", "0:8.5:4.9")
    time.sleep(1.5)


def scene(name):
    def wrap(act):
        faults[0] = card_faults()
        try:
            act()
        except Exception as e:
            check(f"{name} 장면이 끝까지 감", False, f"{type(e).__name__}: {e}")
        for number in (SON, AUNT, STRANGER):
            gsm("cancel", number)
        if loud():
            time.sleep(1)
            quit_ring()
        return act
    return wrap
