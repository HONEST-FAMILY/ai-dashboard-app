from chat import *

begin()


def soon(least=75):
    now = clock()
    due = (int(now) // 60 + 1) * 60
    while due - now < least:
        due += 60
    return due


def schedule(number, title, due, before=10):
    day, hour, minute = shell(f"date -d @{due + before * 60} '+%Y-%m-%d %H %M'").split()
    return {"id": number, "title": title, "scheduled_date": day, "start_minute": int(hour) * 60 + int(minute), "is_done": False, "reminders": [before]}


def look_again():
    home()
    time.sleep(1)
    shell(f"am start -n {APP}/.MainActivity")


@scene
def by_voice():
    ctl(soon=110, alarms=[])
    t = Chat("r1_by_voice", "remind")
    t.call()
    t.say("add")
    t.end()
    one = server()["alarms"][-1]
    due = one["at"] / 1000
    key = f"ALARM_{one['id']}_"
    sent = t.turns()
    check("말로 맞춘 알림이 바로 폰에 예약됨", "say_remind" in t.said and until(lambda: planned(key), 15, 1), [t.said, server()["alarms"]])
    check("말을 보낼 때, 제시각에 울릴 수 있다고 같이 보냄", sent and sent[0]["alarms"] == "1", sent)
    dark()
    shell("dumpsys battery unplug; dumpsys deviceidle enable; dumpsys deviceidle force-idle")
    deep = shell("dumpsys deviceidle get deep")
    until(lambda: clock() > due - 6, 120, 1)
    rec = Recorder()
    late = lateness("약 먹기", due)
    time.sleep(3)
    x = rec.stop("r1_ring")
    shell("dumpsys deviceidle unforce; dumpsys battery reset")
    check("앱을 닫고 화면이 꺼지고 폰이 깊이 잠들어도 제시각에 울림", late is not None and -1 <= late <= 5, [late, deep])
    info("울린 소리 길이", loud(x, 0, len(x) / RATE))
    unlock()
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    shot("r1_ring")
    since = int(time.time() * 1000)
    unfold("약 먹기")
    check("알림에 무엇을 언제 알려 달라고 했는지 적힘", any("알려 달라고 하셨어요" in r["text"] for r in notices() if r["title"] == "약 먹기"), notices())
    tap(find("약 먹기"))
    went = until(lambda: [p["path"] for p in log("page", since)], 12)
    check("누르면 알림 화면이 열림", went and went[-1].startswith("/reminders"), went)


@scene
def taken_back():
    ctl(soon=70, alarms=[])
    t = Chat("r2_taken_back", "remind", "unremind")
    t.call()
    t.say("add")
    made = until(lambda: server()["alarms"], 12) or []
    planted = made and until(lambda: planned(f"ALARM_{made[-1]['id']}_"), 12, 0.5)
    t.say("cancel")
    t.end()
    due = made[-1]["at"] / 1000 if made else clock()
    gone = until(lambda: not planned("ALARM_"), 15, 1)
    check("말로 지운 알림은 폰에서도 사라짐", "say_unremind" in t.said and planted and gone, [t.said, made, planted, server()["alarms"]])
    late = lateness("약 먹기", due, 12)
    check("지운 알림은 울리지 않음", late is None, late)


@scene
def closed_and_off():
    due = soon(90)
    ctl(alarms=[{"id": 100010, "title": "물 마시기", "at": due * 1000}], schedules=[schedule(1, "치과 예약", due), schedule(2, "도서관 가기", due + 3600)])
    look_again()
    both = until(lambda: planned("ALARM_100010_") and planned("REMINDER_100010") and planned("REMINDER_200010"), 15, 1)
    check("일정 알림과 말로 맞춘 알림이 번호가 같아도 다 예약됨", both, shell("dumpsys alarm | grep -o 'dashboard.[AR][A-Z]*_[0-9_]*' | sort -u").split("\n"))
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    tap(find(rid="switch_voice"))
    off = until(lambda: not service("voice.VoiceService")["up"], 15, 1)
    home()
    time.sleep(6)
    said = shell(f"run-as {APP} kill -9 $(pidof {APP})")
    time.sleep(2)
    left = shell(f"pidof {APP}")
    dark()
    late = [lateness("물 마시기", due), lateness("치과 예약", due)]
    check("듣기를 끄고 앱이 꺼져 있어도 두 알림 모두 제시각에 울림", off and not left and all(x is not None and -1 <= x <= 5 for x in late), [late, off, said, f"남은 앱 {left}"])
    unlock()
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    shot("r3_both")
    since = int(time.time() * 1000)
    unfold("치과 예약")
    tap(find("치과 예약"))
    went = until(lambda: [p["path"] for p in log("page", since)], 12)
    check("일정 알림을 누르면 일정이 열림", went and went[-1].startswith("/schedule"), went)
    ctl(schedules=[], alarms=[])
    check("다시 켤 수 있음", switch_on(), state())
    home()


@scene
def server_down():
    far = int(clock()) + 3600
    ctl(alarms=[{"id": 7, "title": "산책하기", "at": far * 1000}], schedules=[schedule(3, "모임", far)])
    look_again()
    check("알림이 폰에 예약됨", until(lambda: planned("ALARM_7_") and planned("REMINDER_300010"), 15, 1))
    ctl(alarms_down=True)
    since = int(time.time() * 1000)
    look_again()
    failed = until(lambda: [r for r in log("alarms", since) if r["down"]], 15, 0.5)
    time.sleep(2)
    check("서버가 답하지 않아도 맞춰 둔 알림은 그대로 있음", failed and planned("ALARM_7_") and planned("REMINDER_300010"), failed)
    home()
    ctl(alarms_down=False, alarms=[{"id": 8, "title": "산책하기", "at": (far + 60) * 1000}])
    began = time.time()
    again = until(lambda: planned("ALARM_8_"), 120, 2)
    check("조금 뒤 저절로 다시 맞춤", again and not planned("ALARM_7_"), f"{round(time.time() - began)}초 뒤")
    ctl(schedules=[], alarms=[])
    look_again()
    check("다 지우면 폰에서도 다 사라짐", until(lambda: not planned("ALARM_") and not planned("REMINDER_"), 15, 1))
    home()


@scene
def battery_limit():
    far = int(clock()) + 3600
    ctl(alarms=[{"id": 6, "title": "산책하기", "at": far * 1000}])
    look_again()
    until(lambda: planned("ALARM_6_"), 15, 1)
    home()
    shell(f"dumpsys deviceidle whitelist -{APP}")
    time.sleep(1)
    t = Chat("r5_bound", "answer")
    t.call()
    t.say("today")
    t.end()
    info("배터리 제한을 건 바로 뒤 예약", planned("ALARM_6_"))
    check("배터리 제한 때문에 제시각을 못 지키면, 못 울린다고 보냄", t.turns() and t.turns()[0]["alarms"] == "0", t.turns())
    check("그래도 예약은 남아 있음", until(lambda: planned("ALARM_6_"), 75, 3), planned("ALARM_6_"))
    free()
    t = Chat("r5_free", "answer")
    t.call()
    t.say("today")
    t.end()
    check("제한을 풀면 다시 울릴 수 있다고 보냄", t.turns() and t.turns()[0]["alarms"] == "1", t.turns())
    ctl(alarms=[])


errors()
finish()
