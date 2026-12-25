import socket
from statistics import median
import chat
from chat import *

NAME = "Galaxy_Buds_QA"
FOLDER = "/data/local/tmp/"
DOOR = 9977
way = ["phone"]
phone_only = chat.mic
whole = scene


def scene(work):
    return whole(work) if os.environ.get("NTH") != "2" or work.__name__.startswith("pace") else work


def ear(line):
    with socket.create_connection(("127.0.0.1", DOOR), timeout=15) as one:
        one.sendall((line + "\n").encode())
        return one.makefile().readline().strip()


def said_into(name, rate=16000):
    if way[0] != "phone":
        got = ear(FOLDER + name.partition("@")[0] + ".wav")
        if not got.startswith("playing"):
            info("버즈로 소리가 안 들어감", got)
    if way[0] != "buds":
        return phone_only(name, rate)
    time.sleep(long_of(name.partition("@")[0]))
    return True


chat.mic = said_into


def rooted():
    adb("root")
    time.sleep(3)
    ok = boot_wait()
    shell("setenforce 0")
    adb("forward", f"tcp:{DOOR}", f"tcp:{DOOR}")
    return ok


def fit():
    names = [f for f in shell("find /vendor /odm /system/etc /product/etc /apex -name '*audio_policy*' -o -name '*submix*' 2>/dev/null").split("\n") if f.strip()]
    info("소리 설정 파일들", names)
    texts = {name: shell(f"cat {name}") for name in names if name.endswith(".xml") and "engine" not in name}
    for name, text in texts.items():
        info(name, re.findall(r'<module name="[^"]+"|href="[^"]+"|<devicePort tagName="[^"]+"', text))
    where = next((name for name, text in texts.items() if '<module name="r_submix"' in text), None)
    if not where:
        return False
    text = texts[where]
    profile = lambda way: f'<profile name="" format="AUDIO_FORMAT_PCM_16_BIT" samplingRates="48000" channelMasks="AUDIO_CHANNEL_{way}_STEREO"/>'
    at = text.index('<module name="r_submix"')
    head, body = text[:at], text[at:]
    body = body.replace("</mixPorts>", f'<mixPort name="qa buds output" role="source">{profile("OUT")}</mixPort><mixPort name="qa buds input" role="sink">{profile("IN")}</mixPort></mixPorts>', 1)
    body = body.replace("</devicePorts>", f'<devicePort tagName="QA Buds" type="AUDIO_DEVICE_OUT_BLE_HEADSET" role="sink">{profile("OUT")}</devicePort><devicePort tagName="QA Buds Mic" type="AUDIO_DEVICE_IN_BLE_HEADSET" role="source">{profile("IN")}</devicePort></devicePorts>', 1)
    body = body.replace("</routes>", '<route type="mix" sink="QA Buds" sources="qa buds output"/><route type="mix" sink="qa buds input" sources="QA Buds Mic"/></routes>', 1)
    with open(OUT + "policy.xml", "w") as f:
        f.write(head + body)
    adb("push", OUT + "policy.xml", FOLDER + "policy.xml")
    info("붙이기", [where, shell(f"chcon u:object_r:vendor_configs_file:s0 {FOLDER}policy.xml; chmod 644 {FOLDER}policy.xml; mount -o bind {FOLDER}policy.xml {where}; grep -c QA {where}")])
    shell("setprop ctl.restart audioserver")
    time.sleep(6)
    until(lambda: "not found" not in shell("service check media.audio_policy"), 40, 1)
    time.sleep(4)
    return "QA Buds" in shell("dumpsys media.audio_policy")


how = [""]


def plug(on):
    path = shell("pm path com.honestfamily.player").replace("package:", "")
    return shell(f"CLASSPATH={path} app_process /system/bin com.honestfamily.player.Plug {'on' if on else 'off'} le {NAME} {how[0]} 2>&1 | tail -6")


def seen():
    return "26:" + NAME in ear("list")


def reacts(tries=3):
    for _ in range(tries):
        chat.mic("wake1")
        if until(lambda: "말씀하세요" in words(), 2.5, 0.05):
            until(lambda: phase() == "waiting", 70, 0.5)
            time.sleep(2)
            return True
        time.sleep(1)
    return False


def turn(name, *script, sound="today", calls=1):
    t = Chat(name, *script)
    t.woke = t.call(tries=calls)
    if t.woke:
        t.say(sound)
    t.end()
    return t


def told(since):
    return [(r["event"], r["detail"]) for r in rows(since) if r["event"] in ("wake", "wake_skip", "talk", "mic", "mic_fail", "error")]


def of_day(ms):
    return ms / 1000 % 86400


def greeting(since):
    wake = next((r["at"] for r in reversed(rows(since)) if r["event"] == "wake"), None)
    raw = shell("dumpsys audio | grep -E 'piid:[0-9]+' | grep -E '^ *[0-9]{2}-[0-9]{2} '")
    seen_at = {}
    for line in raw.split("\n"):
        m = re.search(r"\d\d-\d\d (\d\d):(\d\d):(\d\d)[:.](\d{3}).*?piid:(\d+).*?event:(\w+)", line)
        if m:
            seen_at.setdefault(m[5], {}).setdefault(m[6], int(m[1]) * 3600 + int(m[2]) * 60 + int(m[3]) + int(m[4]) / 1000)
    if wake is None:
        return None, raw[-900:]
    began = [(e["started"] - of_day(wake), e["stopped"] - of_day(wake)) for e in seen_at.values() if "started" in e and "stopped" in e]
    mine = sorted((round(a, 2), round(b, 2)) for a, b in began if -0.2 < a < 1.5 and b - a > 1.2)
    return (min(b for _, b in mine) if mine else None), mine or raw[-900:]


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
rooted()
info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))
for one in ("wake1", "today", "money", "tomorrow"):
    adb("push", SOUNDS + one + ".wav", FOLDER + one + ".wav")
shell(f"chmod 644 {FOLDER}*.wav")
if not check("소리 설정에 가짜 버즈 자리를 더함", fit()):
    finish()
shell(f"am start-foreground-service -n com.honestfamily.player/.PlayerService --ei door {DOOR}")
time.sleep(2)
info("꽂기", plug(True))
time.sleep(1)
info("앱들이 보는 장치", ear("list"))
if not seen():
    info("뽑기", plug(False))
    how[0] = "policy"
    info("다르게 꽂기", plug(True))
    time.sleep(1)
    info("앱들이 보는 장치", ear("list"))
info("소리 정책", shell("dumpsys media.audio_policy | grep -iE 'buds|ble_headset|submix' | head -30"))
info("오디오 서비스", shell("dumpsys audio | grep -iE 'buds|ble_headset|communication' | head -30"))
if not check("가짜 버즈가 연결됨", seen(), ear("list")):
    info("소리 기록", shell("logcat -d | grep -iE 'APM_|AudioPolicy|AudioFlinger|AS.AudioDevice|submix|DevicesFactory|AudioSystem' | grep -v getService | tail -60"))
    finish()
info("버즈 마이크 소리", ear("hum 8"))
info("뽑기", plug(False))

info("설치", adb("install", "-r", "-g", "old.apk", timeout=180))
korean()
free()
shell(f"am start -n {APP}/.MainActivity")
check("5.0 앱 화면", until(lambda: log("page"), 60))
time.sleep(3)
js("AndroidApp.openVoiceSettings()")
time.sleep(2)
tap(find(rid="button_on"))
check("5.0에서 듣기를 켬", until(lambda: "폰 마이크로 듣고 있어요" in state(), 20), state())
home()
calm(60)
dark()
time.sleep(3)
check("5.0: 버즈가 없으면 화면이 꺼져도 대답함", reacts(), words())
unlock()
home()
info("꽂기", plug(True))
time.sleep(5)
info("버즈 마이크 소리", ear("hum 8"))
before = int(time.time() * 1000)
check("5.0: 버즈가 있어도 화면이 켜져 있으면 대답함", reacts(), words())
old_way = greeting(before)
info("5.0: 부른 것을 알아채고 버즈의 '네'가 끝날 때까지", old_way)
dark()
both = until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 25, 0.5)
check("5.0: 화면이 꺼지면 버즈와 폰 마이크로 같이 들음", both, words())
way[0] = "buds"
check("5.0: 버즈 마이크로 목소리가 들어오면 대답함", reacts(), words())
until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 25, 0.5)
way[0] = "phone"
check("5.0: 버즈 마이크로 목소리가 안 들어와도 폰에 대고 부르면 대답함", reacts(), words())
unlock()
home()
time.sleep(3)
check("5.0: 화면을 켜면 다시 대답함", reacts(), words())
info("뽑기", plug(False))

info("6.0으로 업데이트", adb("install", "-r", "app.apk", timeout=180))
notice(2932, seconds=30)
shell("cmd statusbar expand-notifications")
time.sleep(1.5)
tap(find("헤이 어니스트가 꺼졌어요"))
check("6.0: 알림을 눌러 다시 켬", until(lambda: phase() == "waiting", 25), words())
shell("cmd statusbar collapse")
home()
info("꽂기", plug(True))
info("버즈 마이크 소리", ear("hum 8"))


@scene
def lit():
    unlock()
    home()
    check("6.0: 화면이 켜져 있으면 폰 마이크로 듣고 까닭을 말함", until(lambda: "화면이 켜져 있어 폰 마이크로" in words(), 20, 0.5), words())
    way[0] = "phone"
    t = turn("b1_lit", "answer")
    check("6.0: 버즈가 있어도 화면이 켜져 있으면 대답함", t.woke and len(t.turns()) == 1, [t.marks, t.turns()])
    new_way = greeting(t.since)
    check("7.0: 이어 하는 말을 기다려도 자던 버즈의 '네'가 늦어지지 않음", bool(old_way[0] and new_way[0]) and new_way[0] - old_way[0] < 0.2, [old_way, new_way])


@scene
def dark_phone_only():
    since = int(time.time() * 1000)
    dark()
    check("6.0: 화면이 꺼지면 버즈와 폰 마이크를 같이 들음", until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 25, 0.3), [words(), told(since)])
    way[0] = "phone"
    t = turn("b2_phone", "answer")
    check("6.0: 목소리가 폰에만 닿아도 한 번에 대답함", t.woke and len(t.turns()) == 1, [t.marks, t.turns(), told(since)])
    time.sleep(3)
    weak = [d for e, d in told(since) if e == "mic_fail" and d.get("why") == "weak_sound"]
    info("버즈로 안 들린 부름 뒤에 폰 마이크로 돌아감", [bool(weak), words()])
    if weak:
        check("버즈 마이크가 못 들었으면 까닭을 말함", "버즈 마이크에 소리가 거의 안 들어와서 폰 마이크로" in words(), words())
        plug(False)
        time.sleep(5)
        plug(True)
        time.sleep(3)


@scene
def dark_buds_only():
    since = int(time.time() * 1000)
    dark()
    until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 25, 0.3)
    way[0] = "buds"
    t = turn("b3_buds", "tomorrow")
    way[0] = "phone"
    check("6.0: 목소리가 버즈에만 닿아도 한 번에 대답함", t.woke and len(t.turns()) == 1, [t.marks, t.turns(), told(since)])


@scene
def dark_both():
    since = int(time.time() * 1000)
    dark()
    until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 25, 0.3)
    way[0] = "both"
    t = turn("b4_both", "answer")
    way[0] = "phone"
    check("6.0: 목소리가 두 마이크에 다 닿으면 한 번만 대답함", t.woke and len(t.turns()) == 1, [t.marks, t.turns(), told(since)])


@scene
def locked_phone():
    since = int(time.time() * 1000)
    lock()
    until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 25, 0.3)
    for where, name in (("phone", "폰"), ("buds", "버즈")):
        way[0] = where
        t = turn(f"b5_locked_{where}", "answer")
        check(f"6.0: 잠겨 있고 화면이 꺼져 있어도 {name}에 대고 부르면 대답함", t.woke and len(t.turns()) == 1, [t.marks, t.turns(), told(since)])
        dark()
        until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 25, 0.3)
    way[0] = "phone"
    no_lock()


@scene
def money_in_the_ear():
    since = int(time.time() * 1000)
    dark()
    until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 25, 0.3)
    way[0] = "both"
    t = turn("b5_money", "money", sound="money")
    way[0] = "phone"
    sent = t.turns()
    read = log("speech", t.since)
    check("6.0: 버즈를 꽂고 있으면 돈 이야기도 귀에 읽어 줌", sent and sent[0]["ears"] == "1" and read, [sent, read, told(since)])
    check("6.0: 돈 이야기가 폰 스피커로는 안 나옴", not t.said, t.heard)


@scene
def dead_buds():
    since = int(time.time() * 1000)
    unlock()
    home()
    time.sleep(1)
    ear("hum 0")
    dark()
    why = until(lambda: "소리가 오지 않아" in words() and words(), 30, 0.5)
    check("6.0: 버즈 마이크에서 소리가 안 오면 그렇게 말하고 폰 마이크로 들음", why and "폰 마이크로 듣고 있어요" in why, [words(), told(since)])
    way[0] = "phone"
    t = turn("b6_dead", "answer")
    check("6.0: 버즈 마이크가 죽어 있어도 폰에 대고 부르면 대답함", t.woke and len(t.turns()) == 1, [t.marks, t.turns(), told(since)])
    ear("hum 8")


@scene
def pulled_out():
    since = int(time.time() * 1000)
    dark()
    info("뽑기", plug(False))
    check("6.0: 버즈를 빼면 폰 마이크로 들음", until(lambda: words().endswith("폰 마이크로 듣고 있어요") and "버즈" not in words(), 15, 0.3), [words(), told(since)])
    way[0] = "phone"
    t = turn("b7_out", "answer")
    check("6.0: 버즈를 뺀 뒤에도 대답함", t.woke and "say_answer" in t.said, [t.marks, t.said])
    dark()
    info("꽂기", plug(True))
    info("버즈 마이크 소리", ear("hum 8"))
    check("6.0: 화면이 꺼진 채 버즈를 다시 꽂으면 두 마이크로 들음", until(lambda: "버즈와 폰 마이크로 듣고 있어요" in words(), 30, 0.3), [words(), told(since)])


@scene
def video():
    since = int(time.time() * 1000)
    unlock()
    shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300")
    time.sleep(3)
    dark()
    check("6.0: 영상 소리가 나오는 동안은 폰 마이크로 듣고 까닭을 말함", until(lambda: "음악이나 영상이 나오는 중이라 폰 마이크로" in words(), 20, 0.5), [words(), told(since)])
    way[0] = "phone"
    t = turn("b8_video", "answer")
    check("6.0: 영상을 보는 중에도 부르면 대답함", t.woke and len(t.turns()) == 1, [t.marks, t.turns(), told(since)])
    shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")
    unlock()
    home()


def ten_times(label, wanted, answer, sound, on=False):
    seen, tries = [], 0
    while len(seen) < wanted and tries < wanted + 4:
        tries += 1
        t = Chat(f"b9_{sound}{int(on)}_{tries}", answer)
        t.woke = t.call()
        if t.woke:
            t.say(sound)
        t.end(spare=0.6)
        got = talks(t.since)
        r, sent, early = got[-1] if got else {}, t.turns(), log("early", t.since)
        if not r.get("first_sound_ms") or len(sent) != 1 or sent[0].get("ears") != "1" or (sent[0].get("music_on") == "1") != on:
            info("이 대화는 세지 않음", [r, len(sent), sent and sent[0].get("ears"), t.marks])
            continue
        seen.append([r["first_sound_ms"], greeting(t.since)[0], round(early[-1]["t"] / 1000 - t.rec.first - t.at(sound), 2) if early else None, r.get("early"), r.get("dropped"), bool(t.said), r.get("sure_ms")])
        info(f"{label} [첫소리 ms, '네'가 끝난 때 초, 미리 보낸 때 초, 보낸 것, 버린 것, 스피커로 샜나, 끝났다고 본 때]", seen[-1])
    first = sorted(s[0] for s in seen)
    ends = sorted(s[1] for s in seen if s[1] is not None)
    info(f"잰 값 {label} 첫소리 [가운데, 가장 느린, 몇 번] ms", [median(first), first[-1], len(first)] if first else None)
    info(f"잰 값 {label} '네'가 끝난 때 [가운데, 가장 느린, 몇 번] 초", [round(median(ends), 2), ends[-1], len(ends)] if ends else None)
    check(f"7.0: {label}로 다 재고 스피커로는 안 나옴", len(seen) == wanted and not any(s[5] for s in seen), [len(seen), tries, seen])


@scene
def pace_in_the_ear():
    unlock()
    home()
    plug(False)
    time.sleep(4)
    info("꽂기", plug(True))
    info("버즈 마이크 소리", ear("hum 8"))
    until(lambda: phase() == "waiting", 20, 0.5)
    way[0] = "phone"
    ten_times("버즈", 10, {"kind": "answer", "delay": 3000, "listen_ms": 0}, "today")


@scene
def pace_short():
    ten_times("버즈 짧은 말", 5, {"kind": "answer", "delay": 700, "voice": 550, "listen_ms": 0}, "tomorrow")


@scene
def pace_with_music():
    shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300")
    time.sleep(3)
    ten_times("버즈로 음악이 나올 때", 10, {"kind": "answer", "delay": 3000, "listen_ms": 0}, "today", True)
    ten_times("버즈로 음악이 나올 때 짧은 말", 5, {"kind": "answer", "delay": 700, "voice": 550, "listen_ms": 0}, "tomorrow", True)
    shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")


errors()
finish()
