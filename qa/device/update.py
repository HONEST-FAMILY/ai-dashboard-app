from act import *

VOICE = f"/data/data/{APP}/shared_prefs/voice_orders.xml"


def version():
    return (re.search(r"versionName=(\S+)", shell(f"dumpsys package {APP} | grep versionName")) or ["", ""])[1]


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def pressed(since):
    return [what for what, _ in music(since) if what.startswith("pressed")]


def kept():
    said = shell(f"run-as {APP} cat shared_prefs/voice_orders.xml")
    return sorted(line.strip() for line in said.split("\n") if "name=" in line)


begin("old.apk")
check("지금 쓰시는 6.0이 깔리고 듣기가 켜짐", version() == "6.0", version())
t = Chat("u1_old", "answer")
t.call()
t.say("today")
t.end()
check("6.0이 부르면 답함", "say_answer" in t.said, t.said)
before = kept()
due = int(clock()) + 210
far = due + 3600
ctl(alarms=[{"id": 61, "title": "물 마시기", "at": due * 1000}], schedules=[schedule(6, "치과 예약", far)])
home()
time.sleep(1)
shell(f"am start -n {APP}/.MainActivity")
check("6.0에서 알림을 맞춰 둠", until(lambda: planned("ALARM_61_") and planned("REMINDER_600010"), 20, 1), shell("dumpsys alarm | grep -o 'dashboard.[AR][A-Z]*_[0-9_]*' | sort -u").split("\n"))
home()
time.sleep(1)
since = int(time.time() * 1000)
info("7.0으로 업데이트", adb("install", "-r", "app.apk", timeout=240))
check("6.0 위에 7.0이 그대로 깔림", version() == "7.0", version())
time.sleep(4)
check("맞춰 둔 알림이 업데이트 뒤에도 남아 있음", until(lambda: planned("ALARM_61_") and planned("REMINDER_600010"), 30, 1), shell("dumpsys alarm | grep -o 'dashboard.[AR][A-Z]*_[0-9_]*' | sort -u").split("\n"))
check("목소리와 듣기 설정이 그대로 있음", set(before) <= set(kept()), [before, kept()])
got = notice(2932, seconds=40)
on = service("voice.VoiceService")
check("듣기가 이어지거나, 꺼졌다고 알려 줌", on["front"] or (got and "꺼졌어요" in got[0]["title"]), [got, on])
if not on["front"]:
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    shot("u2_off_notice")
    unfold("헤이 어니스트가 꺼졌어요")
    tap(find("헤이 어니스트가 꺼졌어요"))
    check("알림을 한 번 누르면 다시 들음", until(lambda: phase() == "waiting", 25), words())
    shell("cmd statusbar collapse")
    home()
late = lateness("물 마시기", due)
check("업데이트 전에 맞춘 알림이 제시각에 울림", late is not None and -1 <= late <= 5, late)
info("한가해질 때까지", calm(60))
info("재생기 설치", adb("install", "-r", "-g", "music.apk", timeout=180))
shell(f"am start -n {MUSIC}/.MusicActivity")
time.sleep(2)
home()


@scene
def next_after_update():
    for n in (1, 2, 3):
        no_music()
        tune()
        time.sleep(1.5)
        since = up()
        t = Chat(f"u3_next_{n}", "ignored")
        t.call()
        t.say(f"m_next_{n}", once=True)
        t.wait("waiting", "resting", "off")
        time.sleep(3)
        t.end()
        if row(t).get("move") == "next":
            break
        info(f"next {n} 은 폰이 스스로 못 알아들음", row(t))
    check("새 스위치를 하나도 안 켠 채로도 '다음 곡'은 폰이 바로 넘김", row(t).get("move") == "next" and pressed(since) == ["pressed next"] and playing(since) == "sounding 1" and not t.turns(), [row(t), music(since)])


@scene
def answer_after_update():
    no_music()
    t = Chat("u4_answer", "answer")
    t.call()
    t.say("today")
    t.end()
    sent = (t.turns() or [{}])[0]
    check("7.0이 부르면 답하고, 할 수 있는 것을 서버에 알림", "say_answer" in t.said and sent.get("acts") == "1", [t.said, {k: sent.get(k) for k in ("acts", "can", "apps", "alarms")}])
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(2)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    shot("u5_settings")
    home()


problems()
errors()
finish()
