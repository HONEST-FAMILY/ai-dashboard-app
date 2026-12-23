from chat import *


def version():
    return (re.search(r"versionName=(\S+)", shell(f"dumpsys package {APP} | grep versionName")) or ["", ""])[1]


def dialog():
    return find(rid="button1") or find("Allow")


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "-g", "old.apk", timeout=180))
korean()
shell("logcat -c")
shell(f"am start -n {APP}/.MainActivity")
check("4.0 앱 화면", until(lambda: log("page"), 60), version())
time.sleep(3)
js("AndroidApp.openVoiceSettings()")
time.sleep(2)
tap(find(rid="button_on"))
check("4.0에서 듣기를 켬", until(lambda: "기다리고 있어요" in state(), 15), [state(), is_free()])
home()
time.sleep(2)

info("5.0으로 업데이트", adb("install", "-r", "app.apk", timeout=180))
check("5.0이 됨", version() == "5.0", version())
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

shell(f"am start -n {APP}/.MainActivity")
asked = until(dialog, 12, 1)
shot("u2_battery")
check("앱을 처음 열면 배터리 제한을 풀지 한 번 물어봄", asked and not is_free(), texts())
tap(asked)
check("허용하면 풀림", until(is_free, 8))
time.sleep(1)
home()
time.sleep(1)
shell(f"dumpsys deviceidle whitelist -{APP}")
shell(f"am start -n {APP}/.MainActivity")
time.sleep(4)
check("다음에 열 때는 또 묻지 않음", not dialog(), texts()[:6])
home()
time.sleep(1)
seen = rows()
check("업데이트로 꺼진 것이 기록에 남음", [r for r in seen if r["event"] == "exit"], [(r["event"], r["detail"]) for r in seen][:12])
errors()
finish()
