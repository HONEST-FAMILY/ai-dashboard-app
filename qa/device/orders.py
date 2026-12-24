from chat import *

begin()


def last():
    return server()["orders"][-1]


@scene
def parked():
    t = Chat("o1_parked", "need_project")
    t.call()
    t.say("order")
    t.end()
    check("프로젝트를 모르는 채 끝나면 이슈만 적어 뒀다고 말함", "which_project" in t.said and "say_parked" in t.said and len(t.posts("/start")) == 1, [t.said, t.posts("/orders/")])
    check("알림에도 그렇게 적힘", notice(2931, "시작은 안 했어요"), notices())


@scene
def reserved():
    t = Chat("o2_reserved", "reserved")
    t.call()
    t.say("order")
    t.wait("answering")
    open_card()
    shown = card()
    shot("o2_reserved")
    t.end()
    check("시작할 때가 정해진 이슈는 화면에 언제 시작하는지 보임", "오전 9:00에 시작" in shown.get("detail", "") and shown.get("made") == "이슈로 등록했어요", shown)
    check("알림에도 언제 시작하는지 보임", notice(2931, "오전 9:00에 시작"), notices())
    back()


@scene
def two_issues():
    t = Chat("o3_two", "two_issues")
    t.call()
    t.say("order")
    t.wait("answering")
    open_card()
    shown = card()
    shot("o3_two")
    t.end()
    seen = " ".join(shown["rows"])
    check("한 말에 이슈가 둘이면 둘 다 줄로 보이고 되돌리기가 있음", "say_two" in t.said and "문의하기 버튼 고치기" in seen and "첫 화면 사진 바꾸기" in seen and shown.get("second") == "되돌리기", [t.said, shown])
    check("그때는 폰이 시작시키지 않고, 알림에 되돌리기가 있음", not t.posts("/start") and notice(2935, "이슈 두 개") and "되돌리기" in actions("2935"), [t.posts("/orders/"), notices(), actions("2935")])
    back()


@scene
def cancel_then_ask():
    t = Chat("o4_cancel_ask", "created", "cancelled", "answer")
    t.call()
    t.say("order")
    t.say("cancel")
    t.say("today")
    t.end()
    check("취소하면 무엇을 취소했는지 말하고 계속 들음", "say_cancelled" in t.said and "say_answer" in t.said and len(t.turns()) == 3, [t.said, t.turns()])
    check("취소한 이슈는 시작시키지 않고 알림도 없앰", not t.posts("/start") and not notice(2931), [t.posts("/orders/"), notices()])


@scene
def ten_minutes():
    t = Chat("o5_ten", "created", ago=550)
    t.call()
    t.say("order")
    t.end()
    had = actions("2931")
    gone = until(lambda: "등록 취소" not in actions("2931"), 70, 1)
    check("올린 지 10분이 지나면 알림에서 등록 취소가 사라짐", "등록 취소" in had and gone and notice(2931, "홈페이지 문의하기"), [had, actions("2931"), notices(), last()["created_at"]])
    open_card(server()["turns"][-1]["id"])
    shown = card()
    check("화면에도 등록 취소가 없음", "문의하기 버튼" in shown.get("title", "") and "second" not in shown, shown)
    back()


@scene
def cancel_locked():
    t = Chat("o6_cancel_locked", "created")
    t.call()
    t.say("order")
    t.end()
    lock()
    shell("input keyevent 224")
    time.sleep(1.5)
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    button = reveal("등록 취소", "문의하기 버튼")
    shot("o6_locked_shade")
    if button:
        tap(button)
        time.sleep(2.5)
        check("잠긴 채 '등록 취소'를 누르면 잠금부터 풀라고 함", not t.posts("/cancel") and last()["status"] != "cancelled", [t.posts("/cancel"), texts()[:8]])
        enter_pin()
        check("풀면 취소되고 알림이 사라짐", until(lambda: t.posts("/cancel"), 8, 0.5) and until(lambda: not notice(2931), 8, 0.5), [t.posts("/cancel"), notices()])
    else:
        check("잠긴 화면 알림에 등록 취소가 보임", False, texts())
    no_lock()


@scene
def put_back():
    t = Chat("o9_put_back", "created")
    t.call()
    t.say("order")
    t.wait("answering")
    open_card()
    t.wait("waiting", "resting", "off")
    press("second")
    gone = until(lambda: last()["status"] == "cancelled", 8)
    time.sleep(1.5)
    shown = card()
    shot("o9_put_back")
    t.end()
    check("대화가 끝난 카드에서 등록 취소를 누르면 취소했다고 말하고 되돌리기와 확인을 보여 줌", gone and "cancelled" in t.said and shown.get("title") == "취소했어요" and (shown.get("first"), shown.get("second")) == ("확인", "되돌리기"), [gone, t.said, shown])
    press("second")
    asked = until(lambda: t.posts("/undo"), 8, 0.5)
    time.sleep(1)
    shown = card()
    check("되돌리기를 누르면 다시 올릴지 물음", asked and "다시 올릴까요" in shown.get("title", "") and shown.get("first") == "다시 올리기", [asked, shown])
    check("앞의 값이 없는 줄에는 화살표가 없음", "우리회사 홈페이지" in shown["rows"], shown)
    back()


@scene
def cancel_while_heard():
    t = Chat("o10_cancel_heard", "created")
    t.call()
    t.say("order")
    t.wait("answering")
    open_card()
    t.wait("hearing")
    press("second")
    gone = until(lambda: last()["status"] == "cancelled", 8)
    t.wait("hearing")
    shown = card()
    shot("o10_cancel_heard")
    t.end()
    check("듣는 중에 등록 취소를 눌러도 취소했다고 말하고 되돌리기와 확인을 보여 줌", gone and "cancelled" in t.said and shown.get("title") == "취소했어요" and (shown.get("first"), shown.get("second")) == ("확인", "되돌리기"), [gone, t.said, shown])
    check("취소한 이슈는 시작시키지 않음", not t.posts("/start"), t.posts("/orders/"))


@scene
def cancel_from_notice():
    t = Chat("o11_cancel_notice", "created")
    t.call()
    t.say("order")
    t.end()
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    tap(reveal("등록 취소", "문의하기 버튼"))
    said = toasted("취소했어요", 6)
    check("알림에서 누르면 전처럼 짧게 알려 주고 알림만 없앰", said and until(lambda: not notice(2931), 8, 0.5) and not showing(), [said, notices()])


@scene
def with_listening_off():
    helper()
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(2)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    tap(find(rid="switch_voice"))
    off = until(lambda: not service("voice.VoiceService")["up"], 15, 0.5)
    home()
    time.sleep(1)

    def talk(name, kind, sound):
        t = Chat(name, kind)
        shell(f"am start -n {CARD}")
        t.say(sound)
        t.wait("off")
        t.gone = until(lambda: not service("voice.VoiceService")["up"], 8, 0.3)
        t.left = card()
        shot(name)
        return t

    t = talk("o12_cancel_off", "created", "order")
    press("second", seen=True)
    done = until(lambda: last()["status"] == "cancelled", 8)
    time.sleep(1.5)
    shown = card()
    t.end()
    check("듣기를 꺼 둔 채 단추로 시킨 이슈가 대화가 끝난 뒤에도 카드에 있고, 취소하면 소리로 알려 줌", off and t.gone and t.left.get("second") == "등록 취소" and done and "cancelled" in t.said and shown.get("second") == "되돌리기", [off, t.gone, t.left, done, t.said, shown])
    back()

    t = talk("o13_ask_off", "change", "move")
    press("first", seen=True)
    done = until(lambda: server()["changes"][-1]["status"] == "done", 8)
    time.sleep(0.5)
    shown = card()
    t.end()
    check("듣기를 꺼 둔 채 물은 것에 대답이 없으면 물음과 단추가 카드에 남아 있고, 누르면 됨", t.gone and "kept" in t.said and t.left.get("more") == "아직 안 했어요. 지금 누르면 해 드려요" and t.left.get("first") == "옮기기" and done and "옮겼어요" in shown.get("title", ""), [t.gone, t.said, t.left, done, shown])
    back()

    t = talk("o14_letter_off", "letter", "today")
    press("copy", seen=True)
    kept = copied()
    t.end()
    check("듣기를 꺼 둔 채 받은 보낼 말도 카드에 남아 있고 복사됨", t.gone and t.left.get("draft") == LETTER and kept == ("open", LETTER), [t.gone, t.left, kept])
    back()

    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(2)
    check("듣기를 다시 켬", switch_on(), state())
    home()


@scene
def money_in_full():
    t = Chat("o7_money", "money_long")
    t.call()
    t.say("money")
    t.wait("answering")
    open_card()
    shown = card()
    shot("o7_money")
    t.end()
    seen = " ".join(shown["rows"])
    check("이어폰이 없으면 돈 이야기는 화면에 말 전체가 글로 보임", "private_screen" in t.said and "모두 48만 원" in shown.get("title", "") and "다 들어와요" in shown.get("title", "") and "자전거 판 돈" in seen, [t.said, shown])
    back()


@scene
def build_row():
    t = Chat("o8_build", "build")
    t.call()
    t.say("today")
    t.wait("answering")
    open_card()
    shown = card()
    t.end()
    since = int(time.time() * 1000)
    open_card(server()["turns"][-1]["id"])
    tap(find("우리회사 홈페이지"))
    went = until(lambda: [p["path"] for p in log("page", since)], 12)
    check("제작 건도 줄로 보이고 누르면 열림", "우리회사 홈페이지" in " ".join(shown["rows"]) and went and "open=b12" in went[-1], [shown, went])
    check("모르는 종류나 번호가 없는 줄도 글로 보임", "연차" in shown["rows"] and "12월 28일 하루 · 승인됨" in shown["rows"], shown)


errors()
finish()
