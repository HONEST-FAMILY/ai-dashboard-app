from chat import *


def reboot():
    adb("reboot")
    time.sleep(8)
    adb("wait-for-device", timeout=180)
    ok = boot_wait()
    shell("input keyevent 224; wm dismiss-keyguard")
    return ok


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "-g", "app.apk", timeout=180))
free()
shell(f"am start -n {APP}/.MainActivity")
until(lambda: log("page"), 60)
time.sleep(3)
shell("input keyevent 3")
time.sleep(1)
shell(f"am start -n {APP}/.MainActivity")
time.sleep(2)
tap(find("켜기"))
check("켬", until(lambda: "듣고 있어요" in state(), 15))

check("다시 켜기", reboot())
rows = until(lambda: [r for r in notices() if r["id"] == "2932"], 60, 3)
check("폰을 껐다 켜면 '꺼졌어요' 알림이 뜸", rows and "꺼졌어요" in rows[0]["title"], rows or notices())
shot("b00_heads_up")
s = service("voice.VoiceService")
info("일꾼", s)
row = None
for _ in range(5):
    shell("cmd statusbar expand-notifications")
    time.sleep(2)
    row = find("헤이 어니스트가 꺼졌어요")
    if row:
        break
    time.sleep(4)
shot("b01_after_boot")
if check("알림을 누름", tap(row), texts()[:8]):
    up = until(lambda: service("voice.VoiceService")["front"], 15)
    check("누르면 다시 듣기 시작", up, service("voice.VoiceService"))

info("어시스턴트로 정함", shell(f"cmd role add-role-holder android.app.role.ASSISTANT {APP}; cmd role get-role-holders android.app.role.ASSISTANT"))
time.sleep(2)
info("기본 값", shell("settings get secure voice_recognition_service; settings get secure voice_interaction_service; settings get secure assistant").split("\n"))
check("다시 켜기", reboot())
up = until(lambda: service("voice.VoiceService")["front"], 60, 3)
check("기본 어시스턴트면 폰을 껐다 켜도 저절로 들음", up, service("voice.VoiceService"))
info("마이크 열림", until(lambda: "mic open true" in shell("logcat -d -s HonestTrace"), 40, 1))
info("듣기 시작까지 (켜진 뒤 초)", shell("cat /proc/uptime").split(" ")[0])
info("바쁜 정도", shell("cat /proc/loadavg"))
trace = lambda: shell("logcat -d -v time -s HonestTrace HonestVoice | tail -45")
rec = Recorder()
time.sleep(1)
at = rec.now()
begun = time.time()
went = mic("wake1")
time.sleep(1)
info("켜지자마자 부르면", [went, round(time.time() - begun, 1), heard(rec.stop("b02_at_once")), log("voice")])
time.sleep(16)
info("듣기 시작 기록", "\n" + trace())
info("한가해질 때까지", calm())
since = int(time.time() * 1000)
tries, said = 0, {}
rec = Recorder()
time.sleep(1)
while tries < 3 and "ready" not in said:
    tries += 1
    at = rec.now()
    mic("wake1")
    time.sleep(2)
    said = heard(rec.peek(at))
    info(f"{tries}번째 부름", [said, shell("cat /proc/loadavg")])
mic("order")
time.sleep(13)
said = voices(rec.stop("b03_after_boot"))
check("껐다 켠 뒤에도 부르면 대답", "ready" in said and "created" in said, [tries, said, log("voice", since)])
check("배터리 제한 없음이 껐다 켜도 그대로", is_free())
info("듣는 동안 기록", "\n" + trace())
shell("input keyevent 3")
shell("input keyevent 219")
time.sleep(1.5)
shot("b04_assist_key")
info("어시스턴트 단추 화면", texts()[:6])
time.sleep(12)
info("앱 오류", shell("logcat -d | grep -E 'FATAL|AndroidRuntime|HonestVoice|VoiceInteraction' | tail -20"))
finish()
