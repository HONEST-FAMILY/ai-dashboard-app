from chat import *

begin()


def change():
    return server()["changes"][-1]


@scene
def side_talk():
    t = Chat("g1_side", "change", "side", "changed")
    t.call()
    t.say("move")
    t.say("chat")
    t.say("yes_long")
    t.end()
    sent = t.replies()
    between = [n for at, n, _ in t.heard if t.at("chat") + 0.2 < at < t.at("yes_long") - 1 and n != "working"]
    check("허락을 기다리는 중에 옆 사람 말이 들리면 아무 말 없이 계속 들음", len(sent) == 2 and sent[0]["p"] == sent[1]["p"] and not between, [sent, between, t.marks])
    check("그 뒤에 허락하면 바뀜", "say_changed" in t.said and change()["status"] == "done", [t.said, change()["status"]])


@scene
def hold_on():
    t = Chat("g2_hold", "change", "hold", "changed")
    t.call()
    t.say("move")
    t.say("hold")
    t.wait("hearing")
    began = time.time()
    open_card()
    shown = card()
    time.sleep(max(0, 12 - (time.time() - began)))
    still = phase() == "hearing"
    waited = round(time.time() - began, 1)
    mic("yes_long")
    t.mark("yes_long")
    t.end()
    check("'잠깐만' 하면 기다리겠다고 하고 오래 기다림", "say_hold" in t.said and still, [t.said, f"{waited}초 뒤에도 듣는 중 {still}"])
    check("기다리는 동안 화면에 그 물음과 단추가 그대로 있음", "옮길까요" in shown.get("title", "") and shown.get("first") == "옮기기" and shown.get("second") == "안 하기", shown)
    check("기다린 뒤에 허락하면 바뀜", "say_changed" in t.said and change()["status"] == "done" and len(t.replies()) == 2, [t.said, change()["status"], t.replies()])


@scene
def hold_and_nothing():
    t = Chat("g3_hold_nothing", "answer", "hold")
    t.call()
    t.say("today")
    t.say("hold")
    t.wait("hearing")
    t.end()
    held = round(t.at("waiting/resting/off") - t.at("hearing"), 1)
    check("기다려도 말이 없으면 소리 없이 끝남", "say_hold" in t.said and not t.after("say_hold") and 17 < held < 26, [t.heard, f"{held}초 기다림"])


@scene
def thanks():
    t = Chat("g4_thanks", "answer", "thanks")
    t.call()
    t.say("today")
    t.say("thanks")
    t.end()
    check("'고마워' 하면 한마디 하고 끝남", "say_thanks" in t.said and not t.after("say_thanks") and len(t.turns()) == 2, [t.heard, t.turns()])
    t = Chat("g5_thanks_first", "thanks")
    t.call()
    t.say("thanks")
    t.end()
    check("부르고 나온 첫 말이 할 말이 아니면 소리 없이 끝남", "ready" in t.said and "say_thanks" not in t.said and len(t.turns()) == 1, [t.heard, t.turns()])


@scene
def no_then_more():
    t = Chat("g6_no_more", "change", "declined", "answer")
    t.call()
    t.say("move")
    t.say("no")
    t.say("today")
    t.end()
    check("아니라고 한 뒤에도 이어서 물으면 답함", "kept" in t.said and "say_answer" in t.said and len(t.turns()) == 2 and len(t.replies()) == 1 and change()["status"] == "declined", [t.said, t.posts(), change()["status"]])


@scene
def press_while_listening():
    t = Chat("g7_press", "change", "answer")
    t.call()
    t.say("move")
    t.wait("hearing")
    open_card()
    shown = card()
    was = phase()
    press("first", seen=True)
    t.mark("눌렀음")
    done = until(lambda: change()["status"] == "done", 6)
    t.wait("answering", seconds=8)
    t.say("today")
    t.end()
    sent = t.posts("/approve")
    check("듣는 중에 허락 단추를 누르면 바뀌고, 더 듣겠다고 알려 줌", was == "hearing" and done and len(sent) == 1 and sent[0].get("listen") == 1 and "say_changed" in t.said, [was, shown, sent, t.said])
    check("단추를 누른 뒤에 이어서 물으면 답함", "say_answer" in t.said and len(t.turns()) == 2 and not t.replies() and "kept" not in t.said, [t.said, t.posts()])


@scene
def no_by_button():
    t = Chat("g8_no_button", "change", "answer")
    t.call()
    t.say("move")
    t.wait("answering")
    open_card()
    card()
    press("second", seen=True)
    t.mark("눌렀음")
    done = until(lambda: change()["status"] == "declined", 6)
    t.wait("answering", seconds=8)
    t.say("today")
    t.end()
    sent = t.posts("/decline")
    check("'안 하기'를 누르면 그대로 둔다고 하고 이어 들음", done and len(sent) == 1 and sent[0].get("listen") == 1 and "kept" in t.said and "say_answer" in t.said and not notice(2936), [sent, t.said, notices()])


@scene
def undo_in_talk():
    t = Chat("g9_undo", "change", "changed", "changed")
    t.call()
    t.say("move")
    t.say("yes_long")
    open_card()
    shown = until(lambda: (lambda c: c if c.get("second") == "되돌리기" else None)(card()), 10, 0.1)
    press("second", seen=True)
    t.mark("눌렀음")
    asked = until(lambda: change()["kind"] == "undo", 6)
    t.wait("answering", seconds=8)
    t.say("yes_long")
    t.end()
    sent = t.posts("/undo")
    check("대화 중에 되돌리기를 누르면 물어보고, 말로도 허락할 수 있음", shown and asked and sent and sent[0].get("listen") == 1 and len(t.replies()) == 2 and change()["status"] == "done", [shown, sent, t.replies(), change()])


@scene
def press_after_dark():
    lock()
    t = Chat("g10_dark_no", "change")
    t.call()
    t.say("move")
    t.wait("answering")
    card()
    press("second", seen=True)
    done = until(lambda: change()["status"] == "declined", 8)
    t.end()
    sent = t.posts("/decline")
    check("잠긴 화면에서도 '안 하기'는 바로 되고, 더 듣겠다고 하지 않음", done and locked() and len(sent) == 1 and not sent[0].get("listen"), [change()["status"], sent, locked()])
    no_lock()


errors()
finish()
