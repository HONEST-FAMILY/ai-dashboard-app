from chat import *

begin()


def change():
    return server()["changes"][-1]


def asked_again(t, clip):
    return clip in t.said or sum(n == "say_ask" for _, n, _ in t.heard) > 1


def turned(on):
    shell(f"cmd sensor_privacy {'disable' if on else 'enable'} 0 microphone")


@scene
def added_and_asked():
    t = Chat("n1_added_ask", "change", "added_ask", "changed")
    t.call()
    t.say("move")
    t.say("add")
    t.wait("answering")
    open_card()
    shown = card()
    shot("n1_added_ask")
    t.say("yes_long")
    t.end()
    sent = t.replies()
    title = shown.get("title", "")
    check("허락을 기다리는데 딴것을 넣으면, 넣었다는 말과 아까 물음을 이어서 말하고 화면에도 둘 다 보임", asked_again(t, "say_added_ask") and title.startswith("우유 사기를") and title.endswith("옮길까요?") and "우유 사기" in shown["rows"] and "→ 12월 26일 토요일" in shown["rows"] and shown.get("first") == "옮기기" and shown.get("second") == "안 하기", [t.heard, shown])
    check("그다음 대답은 아까 물음의 대답으로 가서 바뀜", len(sent) == 2 and sent[0]["p"] == sent[1]["p"] and "say_changed" in t.said and change()["status"] == "done", [sent, t.said, change()["status"]])
    back()


@scene
def order_and_asked():
    t = Chat("n2_order_ask", "change", "order_ask", "changed")
    t.call()
    t.say("move")
    t.say("order")
    t.wait("answering")
    open_card()
    shown = card()
    shot("n2_order_ask")
    t.say("yes_long")
    t.end()
    check("허락을 기다리는데 이슈로 시키면 등록 취소와 아까 물음의 단추가 같이 있음", asked_again(t, "say_order_ask") and "이슈로 등록했어요" in shown.get("title", "") and shown.get("withdraw") == "등록 취소" and shown.get("first") == "옮기기" and shown.get("second") == "안 하기", [t.heard, shown])
    check("아까 물음은 바뀌고, 이슈는 대화가 끝난 뒤 시작됨", change()["status"] == "done" and len(t.posts("/start")) == 1 and t.posts("/start")[0]["t"] > t.replies()[-1]["t"], [change()["status"], t.posts()])
    back()


@scene
def two_cancelled():
    t = Chat("n3_cancel_two", "two_issues", "cancel_two")
    t.call()
    t.say("order")
    t.say("cancel")
    t.wait("answering")
    open_card()
    shown = card()
    t.end()
    check("여러 이슈를 올렸다가 그만두라고 하면 취소했다고 말하고, 시작시키지 않음", "say_two" in t.said and "say_cancel_two" in t.said and not t.posts("/start"), [t.said, t.posts()])
    check("화면에 취소했다고 나오고, 올렸다는 알림은 없어짐", "취소했어요" in shown.get("title", "") and not notice(2935), [shown, notices()])
    back()


@scene
def part_aloud():
    t = Chat("n4_aloud", "money_mixed")
    t.call()
    t.say("money")
    t.wait("answering")
    open_card()
    shown = card()
    t.end()
    read = log("speech", t.since)
    check("이어폰이 없으면 돈이 아닌 말만 소리로 하고, 돈은 화면에 있다고 함", "say_aloud" in t.said and "private_screen" in t.said and "say_money" not in t.said and t.said["say_aloud"][0] < t.said["private_screen"][0] and [r.get("part") for r in read] == ["aloud"], [t.said, read])
    check("화면에는 말 전체가 보임", "48만 원" in shown.get("title", ""), shown)
    back()


@scene
def only_a_beginning():
    dark()
    t = Chat("n5_begun", "begun", "answer")
    t.call()
    t.say("hold")
    t.wait("hearing", seconds=8)
    waited = t.at("hearing")
    time.sleep(3)
    still = phase()
    lit = awake()
    mic("today")
    t.mark("today")
    t.end()
    between = [n for at, n, _ in t.heard if waited - 0.5 < at < t.at("today")]
    check("부르고 나서 말을 꺼내다 말면 아무 소리 없이 조금 더 들음", still == "hearing" and not between and len(t.turns()) == 2, [still, between, t.marks, t.turns()])
    check("이어서 말하면 답함", "say_answer" in t.said, [t.said, lit])
    t = Chat("n6_begun_silence", "begun")
    t.call()
    t.say("hold")
    t.wait("hearing", seconds=8)
    began = time.time()
    t.end()
    took = time.time() - began
    row = talks(t.since)
    check("그 뒤로 말이 없으면 소리 없이 끝남", t.over and 6 < took < 12 and not [n for n in t.after("ready") if n != "working"] and row and row[-1].get("quiet"), [round(took, 1), t.heard, row])
    unlock()


@scene
def soft_voice():
    dark()
    t = Chat("n9_soft", "answer")
    t.call("wake1@24")
    t.say("today@24")
    t.end()
    came = wakes(t.since)
    check("화면이 꺼진 폰을 작은 소리로 불러도 듣고, 이어서 작게 하는 말에도 답함", "say_answer" in t.said, [t.said, t.marks, came])
    check("얼마나 큰 소리로 불렀는지 기록에 남음", came and 5 <= came[-1]["loud"] <= 40, came)
    unlock()


@scene
def microphone_switched_off():
    since = int(time.time() * 1000)
    turned(False)
    seen = until(lambda: "꺼져 있어" in words() and words(), 15, 0.5) or words()
    check("폰 설정에서 마이크를 끄면 듣고 있다고 하지 않고 까닭을 말함", "폰 설정에서 마이크가 꺼져 있어" in seen, seen)
    time.sleep(3)
    said = [r["detail"] for r in rows(since) if r["event"] == "silenced"]
    check("그 까닭이 기록에 남음", any(r.get("on") and r.get("alone") for r in said), said)
    turned(True)
    on = until(lambda: phase() == "waiting", 15)
    t = Chat("n7_switched_back", "answer")
    t.call()
    t.say("today")
    t.end()
    check("다시 켜면 저절로 이어서 듣고 답함", on and "say_answer" in t.said, [on, t.said])


@scene
def no_sound_at_all():
    info("다른 앱이 마이크를 끔", hush(True))
    seen = until(lambda: "소리가 오지 않아" in words() and words(), 45, 0.5) or words()
    check("마이크에서 소리가 하나도 안 오면 그렇다고 말함", "마이크에서 소리가 오지 않아 다시 열어 보고 있어요" in seen, seen)
    lines = lambda: [r["detail"] for r in rows() if r["event"] == "error" and r["detail"].get("what") == "line"]
    until(lines, 40, 2)
    check("마이크를 다시 연 것이 기록에 남음", any(r.get("kind") == "silent" for r in lines()), lines())
    info("다른 앱이 마이크를 켬", hush(False))
    back = until(lambda: "폰 마이크로 듣고 있어요" in words(), 70, 0.5)
    check("소리가 다시 오면 다시 듣고 있다고 말함", back, words())
    t = Chat("n8_after_silence", "answer")
    t.call()
    t.say("today")
    t.end()
    check("그 뒤에 불러도 답함", "say_answer" in t.said, t.said)


errors()
finish()
