from chat import *


def version():
    return (re.search(r"versionName=(\S+)", shell(f"dumpsys package {APP} | grep versionName")) or ["", ""])[1]


def dialog():
    return find(rid="button1") or find("Allow")


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "-g", "old.apk", timeout=180))
korean()
shell("logcat -c")
shell(f"cmd appops set {APP} SCHEDULE_EXACT_ALARM allow")
due = soon(270)
ctl(schedules=[schedule(1, "치과 예약", due), schedule(2, "도서관 가기", due + 3600)])
once = lambda: planned("REMINDER_100010") == 1 and planned("REMINDER_200010") == 1
shell(f"am start -n {APP}/.MainActivity")
check("5.0 앱 화면", until(lambda: log("page"), 60), version())
check("5.0이 일정 알림을 예약해 둠", until(once, 20, 1), [planned("REMINDER_100010"), planned("REMINDER_200010")])
time.sleep(3)
js("AndroidApp.openVoiceSettings()")
time.sleep(2)
tap(find(rid="button_on"))
asked = until(dialog, 12, 1)
shot("u0_battery")
check("5.0에서 듣기를 켜면 배터리 제한을 풀지 물어봄", asked and not is_free(), texts())
tap(asked)
check("허용하면 풀림", until(is_free, 8))
check("5.0에서 듣기를 켬", until(lambda: "폰 마이크로 듣고 있어요" in state(), 20), [state(), is_free()])
home()
time.sleep(2)

info("6.0으로 업데이트", adb("install", "-r", "app.apk", timeout=180))
check("6.0이 됨", version() == "6.0", version())
check("풀어 둔 배터리 제한이 그대로 풀려 있음", is_free())
check("업데이트해도 일정 알림이 하나씩만 예약돼 있음", once(), [planned("REMINDER_100010"), planned("REMINDER_200010")])
got = notice(2932, seconds=30)
check("업데이트하면 듣기가 꺼졌다고 알려 줌", got and "꺼졌어요" in got[0]["title"] and "업데이트" in got[0]["text"], [got, service("voice.VoiceService")])
shot("u0_notice")
shell("cmd statusbar expand-notifications")
time.sleep(1.5)
tap(find("헤이 어니스트가 꺼졌어요"))
on = until(lambda: phase() == "waiting", 20)
check("알림을 한 번 누르면 다시 들음", on, words())
shell("cmd statusbar collapse")
home()
time.sleep(1)
t = Chat("u1_after_update", "answer")
t.call()
t.say("today")
t.end()
check("업데이트한 뒤 부르면 답함", "say_answer" in t.said, t.said)
late = lateness("치과 예약", due)
check("5.0에서 맞춘 일정 알림이 업데이트 뒤에도 제시각에 한 번 울림", late is not None and -1 <= late <= 5 and planned("REMINDER_100010") == 0, late)

shell(f"dumpsys deviceidle whitelist -{APP}")
shell(f"am start -n {APP}/.MainActivity")
time.sleep(4)
check("5.0에서 이미 물은 배터리 제한은 6.0이 또 묻지 않음", not dialog(), texts()[:6])
home()
time.sleep(1)
seen = rows()
check("업데이트로 꺼진 것이 기록에 남음", [r for r in seen if r["event"] == "exit"], [(r["event"], r["detail"]) for r in seen][:12])
errors()
finish()
