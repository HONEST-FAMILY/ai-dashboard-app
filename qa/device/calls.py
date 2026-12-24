from chat import *

TEXT = "전화가 와서 끊긴 데까지 등록했어요"


def sent_since(since):
    return [(c["p"].replace("/api/voice", ""), c.get("cut"), c.get("bytes")) for c in log("voice", since)]


def ring(on):
    return adb("emu", "gsm", "call" if on else "cancel", "01012345678")


def results():
    return [r for r in notices() if r["id"] == "2931"]


def waiting():
    return phase() == "waiting"


def started(since):
    return any(v[0].endswith("/start") for v in sent_since(since))


def wake(name="wake1", tries=4):
    for n in range(tries):
        mic(name)
        if until(lambda: phase() not in ("waiting", "resting", "off"), 1.8, 0.1):
            info("부름", f"{n + 1}번째에 알아들음")
            until(lambda: phase() == "hearing", 8, 0.1)
            time.sleep(0.4)
            return True
        time.sleep(1)
    return False


def behind(name):
    t = threading.Thread(target=mic, args=[name], daemon=True)
    t.start()
    return t


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "app.apk", timeout=180))
shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")
korean()
free()
shell("logcat -c")
shell(f"am start -n {APP}/.MainActivity")
check("앱 화면", until(lambda: log("page"), 60))
time.sleep(3)
js("AndroidApp.openVoiceSettings()")
time.sleep(2)
tap(find(rid="button_on"))
time.sleep(1.5)
asked = find(rid="permission_allow_foreground_only_button")
check("마이크 허락을 물어봄", asked, texts()[:6])
shell("wm size 1968x2184")
time.sleep(3)
shot("c00_unfolded_while_asking")
tap(find(rid="permission_allow_foreground_only_button"))
on = until(lambda: "듣고 있어요" in state(), 15)
check("허락을 묻는 중에 폰을 펼쳐도 고른 대로 켜짐", on, state())
shell("wm size reset")
time.sleep(2)

home()
time.sleep(1)
ctl(script=["created"], title="통화로 끊긴 일")
since = int(time.time() * 1000)
rec = Recorder()
time.sleep(1)
check("부름을 알아들음", wake("wake1"))
threading.Timer(3.4, ring, [True]).start()
behind("order")
rung = until(lambda: shell("dumpsys telecom | grep -c RINGING") not in ("", "0"), 8)
check("말하는 중에 전화가 옴", rung, rung)
time.sleep(1)
shot("c01_ringing")
sent = until(lambda: [v for v in sent_since(since) if v[2]], 25, 0.5)
check("통화로 끊긴 말도 거기까지 보내고, 끊겼다고 알림", sent and sent[0][1] == "1", [sent, sent_since(since)])
row = until(lambda: [r for r in results() if TEXT in r["text"]], 20, 0.7)
check("전화가 와서 끊긴 데까지 등록했다고 알림에 남음", row, row or results())
time.sleep(4)
said = names(rec.stop("c01_call_while_talking"))
check("전화가 울리는 동안에는 소리로 답하지 않음", "created" not in said and "said" not in said, said)
check("끊긴 말은 바로 시작시키지 않음", not started(since), sent_since(since))
info("알림 단추", actions("2931"))
ring(False)
time.sleep(1)
shell("cmd statusbar expand-notifications")
time.sleep(1.5)
shot("c02_shade_after_call")
info("알림창 글", texts())
shell("cmd statusbar collapse")

check("통화가 끝나면 다시 들음", until(waiting, 25, 1), notices())
ctl(script=["created"], title="통화 뒤에 시킨 일")
since = int(time.time() * 1000)
rec = Recorder()
time.sleep(1)
wake("wake2")
mic("order")
time.sleep(16)
said = names(rec.stop("c03_after_call"))
sent = [v for v in sent_since(since) if v[2]]
check("통화 뒤에 불러도 대답하고 등록함", "ready" in said and "created" in said, [said, sent_since(since)])
check("통화가 없으면 끊겼다는 표시가 없음", sent and sent[0][1] == "0", sent_since(since))

ctl(script=["created"], title="기다리는 중에 전화 온 일", delay=2200)
since = int(time.time() * 1000)
wake("wake2")
mic("order")
got = until(lambda: log("speech", since), 25, 0.3)
time.sleep(1)
ring(True)
time.sleep(8)
check("등록한 뒤 전화가 오면 바로 시작시키지 않음", got and not started(since), sent_since(since))
row = results()
check("그때 알림에는 '이슈로 등록했어요'와 등록 취소", row and "이슈로 등록했어요" in row[0]["text"] and "등록 취소" in actions("2931"), [row, actions("2931")])
ring(False)
check("두 번째 통화 뒤에도 다시 들음", until(waiting, 25, 1), notices())

shell("cmd statusbar expand-notifications")
time.sleep(1.2)
tap(find("Clear all"))
time.sleep(1.5)
shell("cmd statusbar collapse")
ctl(script=["created"], title="끄기로 그만둔 일", delay=12000)
since = int(time.time() * 1000)
shell("cmd statusbar expand-notifications")
time.sleep(1.2)
check("듣는 알림에 '끄기'가 있음", reveal("끄기", "헤이 어니스트"), texts())
wake("wake2")
saying = behind("order")
off = reveal("끄기", "헤이 어니스트")
until(lambda: [v for v in sent_since(since) if v[2]], 25, 0.1)
sent = time.time()
tap(off)
if not until(lambda: not service("voice.VoiceService")["up"], 1.5, 0.3):
    off = reveal("끄기", "헤이 어니스트")
    tap(off)
info("보내고 '끄기'를 누르기까지", [round(time.time() - sent, 1), bool(off)])
saying.join(20)
shot("c04_shade_off")
time.sleep(1)
shell("cmd statusbar collapse")
time.sleep(12)
after = sent_since(since)
check("보내는 중에 '끄기'를 누르면 등록이 취소됨", any(v[0].endswith("/cancel") for v in after) and not started(since), after)
check("'끄기'를 누르면 듣기가 멈춤", not service("voice.VoiceService")["up"], service("voice.VoiceService"))
check("그만둔 것은 결과 알림이 안 뜸", not [r for r in results() if "끄기로 그만둔 일" in r["title"] + r["text"]], results())
since = int(time.time() * 1000)
behind("wake2")
time.sleep(5)
time.sleep(2)
check("끈 뒤에는 불러도 듣지 않음", not log("voice", since), log("voice", since))
info("앱 오류", shell("logcat -d | grep -E 'FATAL|AndroidRuntime|HonestVoice' | tail -20"))
finish()
