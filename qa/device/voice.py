from chat import *


def orders(t):
    return [c for c in t.turns()]


def started(t):
    return [c for c in t.posts("/voice/orders/") if c["p"].endswith("/start")]


def results():
    return [r for r in notices() if r["id"] == "2931"]


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "app.apk", timeout=180))
info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))
shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")
before = shell("settings get secure voice_recognition_service; settings get secure voice_interaction_service").split("\n")
korean()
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
allow = until(lambda: find(rid="permission_allow_foreground_only_button"), 12, 0.6)
check("마이크 허락을 물어봄", allow, texts()[:6])
tap(allow)
yes = until(lambda: find(rid="button1") or find("Allow"), 10, 0.8)
check("이어서 배터리 제한을 풀지 물어봄", yes, texts())
tap(yes)
on = until(lambda: "폰 마이크로 듣고 있어요" in state(), 15)
check("켜면 바로 듣기 시작", on and is_free(), state())
shot("v02_settings_on")
s = service("voice.VoiceService")
check("계속 듣는 일꾼이 앞쪽에서 돎", s["up"] and s["front"], s)

info("한가해질 때까지", calm(60))
tap(find(rid="button_practice"))
time.sleep(1.5)
calls, t = 0, ""
for name in ("wake1", "wake2", "wake1", "wake2", "wake1", "wake2"):
    mic(name)
    calls += 1
    time.sleep(0.5)
    t = (find(rid="text_practice") or {}).get("text", "")
    info(f"연습 {calls}번째", t)
    if "세 번 다" in t:
        break
    time.sleep(2.5)
check("부르기 연습이 세 번 알아듣고 끝남", "세 번 다" in t, [calls, t])
home()
time.sleep(2)


@scene
def order():
    t = Chat("v10_order", "created")
    t.call()
    t.say("order")
    t.end()
    check("부르면 '네, 말씀 부탁드려요'", "ready" in t.said, t.said.get("ready"))
    if "ready" in t.said:
        info("부름이 끝나고 대답까지", round(t.said["ready"][0] - t.at("불렀음") + 1.6, 2))
    sent = orders(t)
    check("말한 것이 한 번만 서버로 감", len(sent) == 1 and sent[0]["bytes"] > 8000 and sent[0]["trigger"] == "wake", sent)
    if sent:
        info("말이 끝나고 보내기까지", round(sent[0]["t"] / 1000 - t.rec.first - t.at("order"), 2))
    check("등록했다고 말해 줌", "created" in t.said and "said" in t.said, t.said)
    check("더 말하지 않으면 바로 시작", until(lambda: started(t), 5), t.posts())
    check("결과 알림에 '이슈로 등록했어요'와 등록 취소", results() and "이슈로 등록했어요" in results()[0]["text"] and "등록 취소" in actions("2931"), [actions("2931"), results()])


@scene
def cancel():
    t = Chat("v12_cancel", "created", "cancelled")
    t.call("wake2")
    t.say("order")
    t.say("cancel")
    t.end()
    sent = orders(t)
    check("이어서 '취소해 줘'가 전달되고 취소됨", len(sent) == 2 and sent[0]["talk"] == sent[1]["talk"] and "say_cancelled" in t.said and not started(t), [t.said, t.posts()])
    check("취소하면 결과 알림도 사라짐", not results(), notices())


@scene
def which_project():
    t = Chat("v13_project", "need_project", "created")
    t.call()
    t.say("order")
    t.say("project")
    t.end()
    check("어느 프로젝트인지 물어보고 이어 듣기", "which_project" in t.said and "created" in t.said and len(orders(t)) == 2, [t.said, t.posts()])


@scene
def more():
    t = Chat("v13b_more", "created", "more")
    t.call()
    t.say("order")
    t.say("more")
    t.end()
    check("덧붙인 말도 같은 이슈에 이어짐", "added" in t.said and len(orders(t)) == 2 and until(lambda: started(t), 5), [t.said, t.posts()])


@scene
def nothing():
    t = Chat("v14_nothing")
    t.call()
    t.end()
    held = round(t.at("waiting/resting/off") - t.said.get("ready", (0, 0))[0] - long_of_clip("ready"), 1)
    check("불러 놓고 말이 없으면 아무 소리 없이 그만둠", "ready" in t.said and not t.after("ready") and not orders(t), [t.said, t.posts()])
    check("말을 기다리는 시간이 짧음", 3 < held < 8, f"'말씀 부탁드려요'가 끝나고 {held}초")
    row = talks(t.since)
    check("조용히 끝난 것이 기록에 남음", row and row[-1].get("quiet") is True and row[-1]["result"] == "nothing", row)
    check("남은 알림도 없음", not notice(2934) and not notice(2933), notices())


@scene
def car():
    t = Chat("v16_car", "created")
    t.call("wake_car")
    t.say("order")
    t.end()
    check("차 소리가 섞여도 됨", "ready" in t.said and "created" in t.said, [t.said, t.posts()])


@scene
def other_talk():
    since = int(time.time() * 1000)
    rec = Recorder()
    for name in ("talk", "company"):
        mic(name)
        time.sleep(1)
    said = names(rec.stop("v17_other_talk"))
    check("다른 말이나 회사 이름에는 대답하지 않음", "ready" not in said and not log("voice", since), said)


@scene
def while_playing():
    shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300")
    time.sleep(3)
    t = Chat("v19_while_playing", "answer")
    t.call()
    t.say("today")
    t.end()
    check("영상이 나오는 중에도 됨", "ready" in t.said and orders(t), [t.said, t.posts()])
    info("영상 앱이 받은 신호", shell("logcat -d -s QaPlayer | tail -8"))
    shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")


cancel_at = {}


def by_talk_button():
    shell(f"am start --activity-clear-top -n {APP}/.MainActivity")
    time.sleep(1)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    return find(rid="button_talk")


@scene
def by_button():
    button = by_talk_button()
    t = Chat("v20_button", "created")
    tap(button)
    t.say("order")
    t.wait("hearing")
    shown = card()
    cancel_at.update(spots.get("button_voice_second") or {})
    shot("v22_talk_result")
    t.end()
    check("단추로 말해도 등록됨", orders(t) and orders(t)[0]["trigger"] == "button" and "created" in t.said, [t.said, t.posts()])
    check("말하는 화면에 이슈가 보임", "문의하기 버튼" in shown.get("title", "") and shown.get("made") == "이슈로 등록했어요" and shown.get("second") == "등록 취소", shown)


@scene
def by_button_empty():
    button = by_talk_button()
    t = Chat("v23_button_empty", "empty", "answer")
    tap(button)
    t.say("chat")
    t.say("today")
    t.end()
    check("단추로 말했을 때는 못 알아들으면 다시 물어봄", "again" in t.said and "say_answer" in t.said, t.said)


@scene
def by_button_nothing():
    button = by_talk_button()
    t = Chat("v23b_button_nothing")
    tap(button)
    time.sleep(3)
    t.end()
    check("단추로 말했을 때는 말이 없으면 그만둔다고 말함", "nothing" in t.said and not orders(t), t.said)


@scene
def close_while_sending():
    button = by_talk_button()
    t = Chat("v24_close", "created", delay=7000, title="닫은 일")
    tap(button)
    t.say("order")
    closed = find(rid="button_voice_close")
    tap(closed)
    time.sleep(1)
    gone = find(rid="button_voice_close") is None
    time.sleep(9)
    t.end()
    after = [c["p"] for c in t.posts()]
    check("보내는 중에 닫으면 등록이 취소됨", closed and gone and any(p.endswith("/turns/cancel") for p in after) and not started(t), after)
    check("닫으면 결과 알림이 안 뜸", not [r for r in results() if "닫은 일" in r["title"] + r["text"]], results())
    ctl(title="홈페이지 문의하기 버튼 고치기")


@scene
def cancel_on_card():
    button = by_talk_button()
    t = Chat("v21_card_cancel", "created", "answer")
    tap(button)
    t.say("order")
    t.wait("hearing")
    time.sleep(0.4)
    tap(cancel_at)
    sent = until(lambda: t.posts("/cancel"), 5, 0.2)
    shown = card()
    shot("v21_card_cancel")
    t.say("today")
    t.end()
    check("이어 듣는 중에 '등록 취소'를 누르면 취소됨", sent and shown.get("title") == "취소했어요", [t.posts(), shown])
    check("취소했다고 말하고, 이어서 하는 말을 계속 들음", "cancelled" in t.said and "say_answer" in t.said and len(t.turns()) == 2, [t.heard, t.marks, t.turns()])
    check("취소한 이슈는 대화가 끝나도 시작시키지 않음", t.over and not started(t), t.posts())
    check("취소한 이슈의 알림은 없어짐", not results(), results())


@scene
def cancel_too_late():
    button = by_talk_button()
    t = Chat("v21b_card_begun", "created", "answer", begun=True)
    tap(button)
    t.say("order")
    t.wait("hearing")
    time.sleep(0.4)
    tap(cancel_at)
    until(lambda: t.posts("/speech"), 8, 0.2)
    shown = card()
    shot("v21b_card_begun")
    t.say("today")
    t.end()
    check("벌써 시작한 이슈면 취소했다고 하지 않고 까닭을 보여 줌", "벌써 시작한" in shown.get("detail", "") and "문의하기 버튼" in shown.get("title", ""), shown)
    check("그 까닭을 소리로도 말해 주고 계속 들음", "say_begun" in t.said and "say_answer" in t.said and not started(t), [t.said, t.posts()])
    t = Chat("v21c_notice_begun", "created")
    t.call()
    t.say("order")
    t.end()
    ctl(begun=True)
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    pressed = tap(reveal("등록 취소", "문의하기 버튼"))
    row = until(lambda: [r for r in results() if "벌써 시작한" in r["text"]], 10, 0.5)
    shot("v21c_notice_begun")
    shell("cmd statusbar collapse")
    check("알림에서 눌러도 취소됐다고 하지 않고 까닭을 알림에 적음", pressed and row, [bool(pressed), results()])


@scene
def by_button_while_off():
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(1)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    off = find(rid="switch_voice")
    tap(off)
    time.sleep(3)
    check("끄면 듣기가 멈춤", off and not service("voice.VoiceService")["up"], [bool(off), service("voice.VoiceService")])
    t = Chat("v25_button_off", "answer")
    shell(f"am start -n {CARD}")
    time.sleep(2.5)
    mic("today")
    time.sleep(14)
    t.end()
    check("듣기를 꺼 둬도 단추로 부르면 답함", "ready" in t.said and "say_answer" in t.said and t.turns() and t.turns()[0]["trigger"] == "button", [t.said, t.turns()])
    check("말이 끝나면 다시 꺼진 채로 있음", until(lambda: not service("voice.VoiceService")["up"], 15), service("voice.VoiceService"))
    back()
    check("다시 켤 수 있음", switch_on(), state())


after = shell("settings get secure voice_recognition_service; settings get secure voice_interaction_service").split("\n")
check("폰의 말 알아듣기 기본 앱은 그대로", before == after, [before, after])
info("메모리", memory())
raw = shell("top -b -n 2 -d 5 -q -o PID,%CPU,ARGS | grep honestfamily.dashboard", 40)
info("가만히 듣는 동안 CPU", raw.split("\n")[-1])
errors()
finish()
