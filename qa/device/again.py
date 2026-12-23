from chat import *

begin()


@scene
def called_again():
    t = Chat("r1_called_again", "answer")
    t.call()
    t.wait("hearing")
    time.sleep(0.3)
    mic("stuck")
    t.mark("다시 불렀음")
    t.say("today")
    t.end()
    ready = t.times("ready")
    sent = t.turns()
    check("녹음에 붙잡혀 있어도 다시 부르면 바로 대답함", len(ready) == 2, [ready, t.marks])
    check("붙잡혔던 녹음은 버리고 새로 한 말만 보냄", len(sent) == 1 and "say_answer" in t.said, [sent, t.said])
    seen = rows(t.since)
    ends = [r.get("end") for r in talks(t.since)]
    check("다시 부른 것이 기록에 남음", "called_again" in ends and [r for r in seen if r["event"] == "wake" and r["detail"].get("again")], [ends, [r["detail"] for r in seen if r["event"] == "wake"]])


@scene
def called_during_question():
    t = Chat("r2_called_in_question", "change", "answer")
    t.call()
    t.say("move")
    t.wait("hearing")
    time.sleep(0.2)
    mic("call_now")
    t.mark("다시 불렀음")
    t.say("today")
    t.end()
    ready = t.times("ready")
    change = server()["changes"][-1]
    check("허락을 기다리는 중에 다시 부르면 아무것도 안 바꾸고 새로 들음", len(ready) == 2 and change["status"] == "asked" and not t.replies(), [ready, change["status"], t.replies()])
    check("새로 한 말에 답함", "say_answer" in t.said and "kept" not in t.said, t.said)


@scene
def tv_only():
    t = Chat("r3_tv_only", "empty")
    t.call()
    t.wait("hearing")
    began = t.at("hearing")
    late = threading.Thread(target=mic, args=["tv"], daemon=True)
    late.start()
    until(lambda: phase() != "hearing", 60, 0.1)
    t.mark("듣기 끝")
    held = round(t.at("듣기 끝") - began, 1)
    row = until(lambda: talks(t.since), 30, 1)
    check("멀리서 나는 말소리만으로는 15초 넘게 안 붙잡힘", held < 15, [held, row])
    late.join(60)
    t.end()
    rest = [n for n in t.after("ready") if n != "working"]
    check("그 뒤에는 아무 말 없이 끝남", "ready" in t.said and not rest, t.heard)


@scene
def near_then_tv():
    t = Chat("r4_near_then_tv", "answer")
    t.call()
    t.wait("hearing")
    began = t.rec.now() + 0.3
    late = threading.Thread(target=mic, args=["near_tv"], daemon=True)
    time.sleep(0.3)
    late.start()
    until(lambda: phase() != "hearing", 60, 0.05)
    t.mark("듣기 끝")
    held = round(t.at("듣기 끝") - began - 4.46, 2)
    check("말을 마치면 뒤에서 텔레비전이 떠들어도 곧 알아들음", held < 5, f"말이 끝나고 {held}초")
    t.wait("answering", seconds=12)
    late.join(60)
    t.end()
    check("그 말에 답함", "say_answer" in t.said and len(t.turns()) >= 1, [t.said, t.turns()])


errors()
finish()
