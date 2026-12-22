from lib import *


def home():
    shell("input keyevent 3")


def orders(since=0):
    return [x for x in log("voice", since) if x["p"] == "/api/voice/orders" and "file" in x]


def ask(name, wake="wake1", then=(), script=("created",), tail=9.0, between=2.6):
    ctl(script=list(script))
    since = int(time.time() * 1000)
    rec = Recorder()
    time.sleep(1)
    mic(wake)
    marks = {"부름 끝": round(time.time() - rec.first, 2)}
    time.sleep(between)
    for i, (sound, wait) in enumerate(then):
        marks[f"{sound} 시작"] = round(time.time() - rec.first, 2)
        mic(sound)
        marks[f"{sound} 끝"] = round(time.time() - rec.first, 2)
        time.sleep(wait)
    time.sleep(tail)
    x = rec.stop(name)
    said = heard(x)
    calls = [(round(c["t"] / 1000 - rec.first, 2), c["p"].replace("/api/voice/orders", ""), c.get("bytes"), c.get("trigger")) for c in log("voice", since)]
    info(name, f"{marks} 폰이 한 말 {said} 서버 {calls}")
    return marks, said, calls


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
gap = clock_gap()
info("설치", adb("install", "-r", "app.apk", timeout=180))
info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))
shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")
before = shell("settings get secure voice_recognition_service; settings get secure voice_interaction_service").split("\n")
shell("logcat -c")
shell(f"am start -n {APP}/.MainActivity")
check("앱 화면", until(lambda: log("page"), 60))
time.sleep(3)
home()
time.sleep(1)
shell(f"am start -n {APP}/.MainActivity")
time.sleep(2)
shot("v00_offer")
info("안내 글", texts())
check("안내에서 '켜기'", tap(find("켜기")))
time.sleep(1.5)
shot("v01_permission")
allow = find(rid="permission_allow_foreground_only_button")
check("마이크 허락을 물어봄", allow, texts()[:6])
tap(allow)
on = until(lambda: "듣고 있어요" in (find(rid="text_voice_state") or {}).get("text", ""), 15)
check("켜면 바로 듣기 시작", on, (find(rid="text_voice_state") or {}).get("text"))
shot("v02_settings_on")
s = service("voice.VoiceService")
check("계속 듣는 일꾼이 앞쪽에서 돎", s["up"] and s["front"], s)

tap(find(rid="button_practice"))
time.sleep(1.5)
calls = 0
t = ""
for name in ("wake1", "wake2", "wake1", "wake2", "wake1", "wake2"):
    mic(name)
    calls += 1
    time.sleep(0.5)
    if calls == 1:
        shot("v03_practice")
    t = (find(rid="text_practice") or {}).get("text", "")
    info(f"연습 {calls}번째", t)
    if "세 번 다" in t:
        break
    time.sleep(2.5)
check("불러 보기 연습을 세 번에 끝냄", "세 번 다" in t and calls == 3, [calls, t])
shot("v03_practised")

home()
time.sleep(2)
marks, said, calls = ask("v10_order", then=[("order", 0.2)], tail=16)
check("부르면 '네, 말씀 부탁드려요'", "ready" in said, said.get("ready"))
if "ready" in said:
    info("부름이 끝나고 대답까지", round(said["ready"][0] - marks["부름 끝"] + 1.6, 2))
sent = [c for c in calls if c[1] == "" and c[2]]
check("말한 것이 한 번만 서버로 감", len(sent) == 1 and sent[0][2] > 8000 and sent[0][3] == "wake", sent)
if sent:
    info("말이 끝나고 보내기까지", round(sent[0][0] - marks["order 끝"], 2))
check("등록했다고 말해 줌", "created" in said and "said" in said, said)
check("더 말하지 않으면 바로 시작", any(c[1].endswith("/start") for c in calls), calls)
check("결과 알림이 남음", any(r["id"] == "2931" for r in notices()), notices())
check("결과 알림에 '이슈로 등록했어요'와 등록 취소", any("이슈로 등록했어요" in r["text"] for r in notices() if r["id"] == "2931") and "등록 취소" in actions("2931"), [actions("2931"), notices()])
shell("cmd statusbar expand-notifications")
time.sleep(1.5)
shot("v11_shade_result")
info("알림창 글", texts())
shell("cmd statusbar collapse")

marks, said, calls = ask("v12_cancel", wake="wake2", then=[("order", 9.5), ("cancel", 0.2)], script=["created", "cancelled"], tail=8)
check("이어서 '취소해 줘'가 전달됨", any(c[1].endswith("/follow") for c in calls) and "cancelled" in said, [said, calls])
check("취소하면 결과 알림도 사라짐", not any(r["id"] == "2931" for r in notices()), notices())

marks, said, calls = ask("v13_project", then=[("order", 9.0), ("project", 0.2)], script=["need_project", "created"], tail=12)
check("어느 프로젝트인지 물어보고 이어 듣기", "which_project" in said and any(c[1].endswith("/follow") for c in calls), [said, calls])

marks, said, calls = ask("v14_nothing", tail=13)
check("불러 놓고 말이 없으면 그만둠", "nothing" in said and not [c for c in calls if c[2]], [said, calls])

shell("input keyevent 223")
time.sleep(2)
info("화면", shell("dumpsys power | grep mWakefulness= | head -1"))
marks, said, calls = ask("v15_screen_off", then=[("order", 0.2)], tail=16)
check("화면이 꺼져 있어도 됨", "ready" in said and "created" in said, [said, calls])
shell("input keyevent 224; wm dismiss-keyguard")

marks, said, calls = ask("v16_car", wake="wake_car", then=[("order", 0.2)], tail=14)
check("차 소리가 섞여도 됨", "ready" in said and "created" in said, [said, calls])

rec = Recorder()
since = int(time.time() * 1000)
for name in ("talk", "company"):
    mic(name)
    time.sleep(1)
said = heard(rec.stop("v17_other_talk"))
check("다른 말이나 회사 이름에는 대답하지 않음", "ready" not in said and not log("voice", since), said)

ctl(down=True)
marks, said, calls = ask("v18_offline", then=[("order", 0.2)], tail=12)
check("인터넷이 안 되면 맡아 둔다고 말함", "saved_offline" in said, said)
ctl(down=False, script=["created"])
since = int(time.time() * 1000)
late = until(lambda: orders(since), 75, 2)
check("이어지면 맡아 둔 것을 보냄", late and late[0]["bytes"] > 8000, late)
info("뒤늦은 알림", [r for r in notices() if r["id"] == "2931"])

shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300")
time.sleep(3)
marks, said, calls = ask("v19_while_playing", then=[("order", 0.2)], tail=16)
check("영상이 나오는 중에도 됨", "ready" in said and [c for c in calls if c[2]], [said, calls])
info("영상 앱이 받은 신호", shell("logcat -d -s QaPlayer | tail -8"))
shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")

js("AndroidApp.openVoiceSettings()")
shell(f"am start -n {APP}/.MainActivity")
time.sleep(1)
js("AndroidApp.openVoiceSettings()")
time.sleep(2)
tap(find(rid="button_talk"))
time.sleep(1.2)
shot("v20_talk_card")
mic("order")
time.sleep(2.6)
shot("v21_talk_thinking")
time.sleep(5)
shot("v22_talk_result")
info("말하는 화면 글", texts())
time.sleep(9)
check("단추로 말해도 등록됨", orders() and orders()[-1]["trigger"] == "button", orders()[-1])
shell("input keyevent 4")
time.sleep(1)
ctl(script=["created"], delay=7000, title="닫은 일")
since = int(time.time() * 1000)
tap(find(rid="button_talk"))
time.sleep(1.2)
mic("order")
time.sleep(2.6)
shot("v24_giving_up")
closed = find(rid="button_voice_close")
tap(closed)
time.sleep(1)
gone = find(rid="button_voice_close") is None
time.sleep(9)
after_close = [c["p"] for c in log("voice", since)]
check("보내는 중에 닫으면 등록이 취소됨", closed and gone and any(p.endswith("/cancel") for p in after_close) and not any(p.endswith("/start") for p in after_close), after_close)
check("닫으면 결과 알림이 안 뜸", not [r for r in notices() if "닫은 일" in r["title"] + r["text"]], [r for r in notices() if r["id"] == "2931"])
ctl(delay=2200)
shell("input swipe 540 1900 540 500 200")
time.sleep(1)
shot("v23_settings_orders")

after = shell("settings get secure voice_recognition_service; settings get secure voice_interaction_service").split("\n")
check("폰의 말 알아듣기 기본 앱은 그대로", before == after, [before, after])
info("메모리", memory())
raw = shell("top -b -n 2 -d 5 -q -o PID,%CPU,ARGS | grep honestfamily.dashboard", 40)
info("가만히 듣는 동안 CPU", raw.split("\n")[-1])
info("앱 오류", shell("logcat -d | grep -E 'FATAL|AndroidRuntime|HonestVoice' | tail -20"))
finish()
