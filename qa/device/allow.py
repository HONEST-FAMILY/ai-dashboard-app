from chat import *

begin()


def change():
    return server()["changes"][-1]


def acted(t):
    return [c["p"].split("/")[-1] for c in t.posts("/voice/changes/")]


@scene
def yes():
    t = Chat("a1_yes", "change", "changed")
    t.call()
    t.say("move")
    t.say("yes_long")
    t.end()
    sent = t.replies()
    check("바꾸기 전에 무엇을 어떻게 바꾸는지 물어봄", "say_ask" in t.said, t.said)
    check("물음을 끝까지 말한 뒤에 듣기 시작", "say_ask" in t.said and t.at("hearing", 1) >= t.said["say_ask"][0] + long_of("say_ask") - 0.5, [t.marks, t.said.get("say_ask")])
    check("허락하면 바꾸고 말해 줌", "say_changed" in t.said and change()["status"] == "done" and change()["approved_by"] == "voice", [t.said, change()])
    one = sent[0] if sent else {}
    check("허락하는 말은 소리로만 보내고 목소리 값을 붙임", len(sent) == 1 and not one.get("text") and one.get("mic") == "phone" and int(one.get("match_ms") or 0) >= 700 and -1 <= float(one.get("match") or -9) <= 1 and one.get("loud"), one)
    check("목소리를 안 익혔으면 안 익혔다고 보냄", one.get("learned") == "0" and "asker_match" not in one and int(one.get("asker_ms") or 0) >= 1000 and t.turns()[0]["learned"] == "0", [one, t.turns()])
    check("화면이 켜져 있고 이어폰이 없다고 알려 줌", all((s.get("screen"), s.get("ears")) == ("on", "0") for s in t.turns() + sent), t.turns() + sent)
    check("바꾼 뒤 알림에 되돌리기가 있음", notice(2935, "옮겼어요") and "되돌리기" in actions("2935") and not notice(2936), [notices(), actions("2935")])


@scene
def short_yes():
    t = Chat("a2_short", "change", "changed")
    t.call()
    t.say("move")
    t.say("yes", once=True)
    t.end()
    sent = t.replies()
    check("짧은 '응'도 놓치지 않음", len(sent) == 1 and "say_changed" in t.said, [t.said, sent])
    if sent:
        gone = sent[0]["t"] / 1000 - t.rec.first - (t.at("yes") - 0.17)
        check("'응' 하고 곧 알아들음", gone < 2.0, f"말이 끝나고 {round(gone, 2)}초 뒤에 보냄")


@scene
def silence():
    t = Chat("a3_silence", "change")
    t.call()
    t.say("move")
    t.end()
    check("대답이 없으면 그대로 두고 말해 줌", "kept" in t.said and not acted(t) and change()["status"] == "asked", [t.said, acted(t), change()["status"]])
    check("알림에 단추 두 개가 남음", notice(2936, "옮길까요") and actions("2936") == ["옮기기", "안 하기"], [notices(), actions("2936")])
    code = change()["code"]
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    button = reveal("옮기기", "옮길까요")
    shot("a3_shade")
    check("알림의 단추를 누를 수 있음", tap(button), texts())
    done = until(lambda: change()["status"] == "done", 8)
    sent = t.posts("/approve")
    check("알림 단추를 누르면 바로 그 일만 바뀜", done and len(sent) == 1 and sent[0]["code"] == code and sent[0]["right"], [change()["status"], sent])
    check("누르고 나면 물음 알림이 사라짐", until(lambda: not notice(2936), 6), notices())


@scene
def vague():
    t = Chat("a4_vague", "change", "unsure", "unsure2")
    t.call()
    t.say("move")
    t.say("vague")
    t.say("vague")
    t.end()
    sent = t.replies()
    check("애매한 말이면 다시 묻고, 또 애매하면 그대로 둠", "say_unsure" in t.said and "say_unsure2" in t.said and change()["status"] == "asked", [t.said, change()["status"]])
    check("대답은 하나씩만 재고, 견주는 말은 처음 시킨 말 그대로", len(sent) == 2 and sent[0].get("asker_ms") == sent[1].get("asker_ms") and all(int(s.get("match_ms") or 0) > 0 for s in sent), sent)
    row = [r for r in talks(t.since) if "match_ms" in r]
    check("기록에는 값만 남음", row and row[-1]["match_ms"] == int(sent[-1]["match_ms"]) and row[-1]["asker_ms"] == int(sent[-1]["asker_ms"]) and row[-1]["learned"] is False, row)
    check("그래도 단추로는 할 수 있음", actions("2936") == ["옮기기", "안 하기"], actions("2936"))


@scene
def refused():
    t = Chat("a5_no", "change", "declined")
    t.call()
    t.say("move")
    t.say("no")
    t.end()
    check("아니라고 하면 안 바꿈", "kept" in t.said and change()["status"] == "declined" and not notice(2936), [t.said, change()["status"], notices()])


@scene
def by_button():
    t = Chat("a6_button", "change")
    t.call()
    t.say("move")
    t.wait("answering")
    open_card()
    shown = card()
    code = change()["code"]
    press("first", seen=True)
    t.mark("눌렀음")
    check("화면에 물음과 바뀌는 것이 보임", "옮길까요" in shown.get("title", "") and shown.get("first") == "옮기기" and shown.get("second") == "안 하기" and "→ 12월 26일 토요일" in shown["rows"], shown)
    check("안 익혔으면 목소리 익히기로 가는 글이 보임", shown.get("learn") == "말로도 허락하려면 목소리 익히기", shown)
    done = until(lambda: change()["status"] == "done", 6)
    sent = t.posts("/approve")
    check("화면 단추를 누르면 그 일만 바뀌고, 더 듣겠다고 알려 줌", done and len(sent) == 1 and sent[0]["code"] == code and sent[0].get("listen") == 1, sent)
    went = t.wait("hearing", seconds=12)
    after = card()
    shot("a6_changed")
    t.end()
    check("단추로 바꾸면 되돌리기가 보임", after.get("second") == "되돌리기", after)
    check("단추로 바꿔도 바꿨다고 말하고 잠깐 더 들음", went and "say_changed" in t.said and "kept" not in t.said and not t.replies(), [t.said, t.marks, t.replies()])
    open_card(server()["turns"][-1]["id"])
    press("second")
    asked = until(lambda: change()["kind"] == "undo", 6)
    time.sleep(1)
    again = card()
    check("되돌리기도 먼저 물어봄", asked and "되돌릴까요" in again.get("title", "") and again.get("first") == "되돌리기", again)
    press("first")
    check("되돌려짐", until(lambda: change()["kind"] == "undo" and change()["status"] == "done", 6), change())
    later = t.posts("/undo") + t.posts("/approve")[1:]
    check("대화가 끝난 뒤에 누르면 더 듣겠다고 하지 않음", len(later) == 2 and not any(c.get("listen") for c in later) and phase() == "waiting", [later, words()])
    back()


@scene
def on_lock():
    lock()
    t = Chat("a7_locked", "change")
    t.call()
    t.say("move")
    t.end()
    shown = card()
    shot("a7_locked")
    check("잠겨 있으면 화면을 못 본다고 알려 줌", t.turns() and t.turns()[0].get("screen") == "off", t.turns())
    check("잠긴 화면에서도 불러서 물음까지 들음", locked() and "say_ask" in t.said and "옮길까요" in shown.get("title", ""), [t.said, shown])
    press("first", seen=True)
    time.sleep(2)
    shot("a7_locked_pin")
    check("잠긴 화면에서 누르면 먼저 잠금을 풀라고 함", not t.posts("/approve") and change()["status"] == "asked", [t.posts("/approve"), texts()[:8]])
    enter_pin()
    check("잠금을 풀면 그때 바뀌고, 더 듣겠다고 하지 않음", until(lambda: change()["status"] == "done", 8) and len(t.posts("/approve")) == 1 and not t.posts("/approve")[0].get("listen"), [change()["status"], t.posts("/approve"), locked()])
    back()
    no_lock()


@scene
def notice_on_lock():
    lock()
    t = Chat("a8_notice_locked", {"kind": "change", "delay": 11000})
    t.call()
    t.say("move")
    t.end()
    check("늦으면 놓아주고, 물음은 알림으로 옴", let_go(t) and notice(2936, "옮길까요", 20), [t.said, notices()])
    check("늦은 물음에는 저절로 듣지 않음", phase() == "waiting" and "say_ask" not in t.said, words())
    shell("input keyevent 224")
    time.sleep(1.5)
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    button = reveal("옮기기", "옮길까요")
    shot("a8_lock_shade")
    if button:
        tap(button)
        time.sleep(2)
        check("잠긴 채 알림 단추를 누르면 먼저 잠금을 풀라고 함", change()["status"] == "asked", [change()["status"], texts()[:8]])
        enter_pin()
        check("풀면 바뀜", until(lambda: change()["status"] == "done", 8), change())
    else:
        info("잠긴 화면 알림에 단추가 안 보임", texts())
    no_lock()


@scene
def moved_meanwhile():
    t = Chat("a9_moved", "change", "moved")
    t.call()
    t.say("move")
    t.say("yes_long")
    t.wait("answering", seconds=8)
    open_card()
    shown = card()
    t.end()
    check("그 사이 바뀌었으면 까닭을 말하고 안 바꿈", "say_moved" in t.said and not notice(2936), [t.said, notices()])
    check("못 한 일에는 단추가 없음", "first" not in shown and "second" not in shown, shown)
    back()


@scene
def cut_off():
    t = Chat("a10_offline", "change")
    t.call()
    t.say("move")
    t.wait("hearing")
    ctl(down=True)
    time.sleep(0.4)
    mic("yes_long")
    t.end()
    check("허락이 서버에 안 닿으면 그대로 뒀다고 말함", "not_sent" in t.said and not notice(2936), [t.said, notices()])
    ctl(down=False)
    went = until(lambda: [c for c in t.posts("/decline") if not c.get("down")], 70, 1)
    check("이어지면 안 하기로 마무리함", went and change()["status"] == "declined", [went, change()["status"]])


@scene
def added():
    t = Chat("a11_added", "added")
    t.call()
    t.say("add")
    t.end()
    check("새로 넣는 일은 바로 하고 되돌리기를 줌", "say_added" in t.said and notice(2935, "넣었어요") and "되돌리기" in actions("2935"), [t.said, notices(), actions("2935")])


@scene
def not_learned():
    t = Chat("a12_not_learned", "change", "permit")
    t.call()
    t.say("move")
    t.say("yes_long")
    t.end()
    check("목소리를 안 익혔으면 말로는 안 바꾸고, 익히거나 눌러 달라고 말함", "say_learn_first" in t.said and change()["status"] == "asked" and len(t.replies()) == 1, [t.said, change()["status"], t.replies()])
    check("그 뒤에는 더 듣지 않고, 알림에 단추가 남음", not t.after("say_learn_first") and actions("2936") == ["옮기기", "안 하기"], [t.after("say_learn_first"), actions("2936")])


@scene
def waved_away():
    t = Chat("a14_waved", "change", "waved")
    t.call()
    t.say("move")
    t.say("no")
    t.end()
    check("다른 말로 물려도 그대로 두고 끝냄", "kept" in t.said and not t.after("kept") and len(t.replies()) == 1, [t.heard, t.replies()])
    check("물리면 물음 알림도 사라짐", not notice(2936), notices())


@scene
def order_and_question():
    t = Chat("a15_both", "both", "changed", delay=1500)
    t.call()
    t.say("move")
    t.wait("answering")
    open_card()
    shown = card()
    started = [c for c in t.posts("/start")]
    t.say("yes_long")
    t.end()
    order = server()["orders"][-1]
    check("이슈를 만들면서 물으면 화면에는 물음과 단추가 보임", "옮길까요" in shown.get("title", "") and shown.get("first") == "옮기기", shown)
    check("물음에 허락하면 바뀌고, 이슈는 대화가 끝날 때 시작함", "say_changed" in t.said and change()["status"] == "done" and not started and len(t.posts("/start")) == 1 and order["status"] == "ended", [t.said, change()["status"], started, t.posts("/start")])
    check("이슈 알림도 남음", notice(2931, "이슈로 등록했어요"), notices())
    back()


@scene
def order_and_silence():
    t = Chat("a16_both_silence", "both")
    t.call()
    t.say("move")
    t.end()
    check("물음에 대답이 없으면 그것만 그대로 두고 이슈는 시작함", "kept" in t.said and change()["status"] == "asked" and len(t.posts("/start")) == 1, [t.said, change()["status"], t.posts("/start")])
    check("물음 알림과 이슈 알림이 따로 남음", notice(2936, "옮길까요") and notice(2931, "이슈로 등록했어요") and actions("2936") == ["옮기기", "안 하기"], notices())


@scene
def closed_too_late():
    t = Chat("a13_too_late", {"kind": "change", "delay": 6500}, busy_cancel=True)
    t.call()
    t.say("move")
    open_card()
    pressed = press("close")
    time.sleep(12)
    t.end()
    check("닫았는데 벌써 바뀌었으면 그렇다고 말해 줌", pressed and t.posts("/turns/cancel") and "say_already" in t.said, [pressed, t.posts("/turns/cancel"), t.said])
    check("되돌리기 단추가 알림에 있음", notice(2935, "벌써 바꿨어요") and "되돌리기" in actions("2935"), [notices(), actions("2935")])


errors()
finish()
