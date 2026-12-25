from chat import *
from sounds import line

BREATHS = ["today", "tomorrow", "add", "move", "project", "undo", "chat", "more", "money", "order"]
RESTS = [("today", 500, "tomorrow"), ("undo", 550, "tomorrow"), ("add", 600, "undo"), ("more", 650, "chat"), ("chat", 700, "more"), ("chat", 750, "undo"), ("move", 800, "project"), ("tomorrow", 850, "project"), ("tomorrow", 900, "today"), ("project", 1000, "undo")]
for one in BREATHS:
    line("qa_b_" + one, one)
for one in RESTS:
    line(f"qa_r_{one[1]}", *one)
begin()


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def many(names, label):
    sent = dropped = once = 0
    kept = []
    for name in names:
        t = Chat("r_" + name, {"kind": "tomorrow", "delay": 2500, "listen_ms": 0})
        t.woke = t.call()
        if t.woke:
            t.say(name)
        t.end(spare=0.6)
        r, voice = row(t), t.turns()
        a, b = r.get("early") or 0, r.get("dropped") or 0
        sent += a
        dropped += b
        once += len(voice) == 1 and len(t.times("say_tomorrow")) == 1
        kept.append([name, a, b, len(log("early", t.since)), len(log("drop", t.since)), len(voice), r.get("first_sound_ms")])
        info(label + " [이름, 보낸 것, 버린 것, 서버가 받은 것, 서버가 버린 것, 답, 첫소리]", kept[-1])
    info(f"{label}: 미리 보낸 것, 버린 것, 답을 한 번만 한 대화, 모두", [sent, dropped, once, len(names)])
    return sent, dropped, once, kept


@scene
def one_breath():
    sent, dropped, once, kept = many(["qa_b_" + one for one in BREATHS], "한숨에 말한 문장")
    check("한숨에 말한 문장은 거의 안 버림", sent and dropped / sent <= 0.25, [sent, dropped, kept])
    check("한숨에 말한 문장마다 답은 한 번", once >= 9, [once, kept])


@scene
def resting():
    sent, dropped, once, kept = many([f"qa_r_{one[1]}" for one in RESTS], "중간에 쉰 문장")
    check("중간에 쉰 문장마다 답은 한 번", once >= 9, [once, kept])


errors()
finish()
