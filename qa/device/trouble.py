from chat import *

begin()


def waiting_files():
    return [f for f in shell(f"run-as {APP} find . -name '*.aac'").split("\n") if f.endswith(".aac")]


def stored(since, seconds=90):
    return until(lambda: [c for c in log("voice", since) if c.get("late") == "1" and "file" in c], seconds, 1)


@scene
def unplugged():
    shell("svc wifi disable; svc data disable")
    gone = until(lambda: "VALIDATED" not in shell("dumpsys connectivity | grep -m3 'NetworkAgentInfo{'"), 15, 1)
    t = Chat("t1_no_net")
    t.call()
    t.say("order")
    t.end()
    check("인터넷이 없으면 맡아 둔다고 말함", "saved_offline" in t.said and not t.turns(), [gone, t.said])
    row = talks(t.since)
    check("기록에 인터넷이 없었다고 남음", row and row[-1]["result"] == "offline" and row[-1]["net"] == "none", row)
    since = int(time.time() * 1000)
    ctl(script=["answer"])
    shell("svc wifi enable; svc data enable")
    late = stored(since, 120)
    check("이어지면 맡아 둔 말을 늦은 말로 보냄", late and late[0]["bytes"] > 5000, late)
    check("늦은 말에는 화면과 이어폰 값을 안 붙임", late and "screen" not in late[0] and "ears" not in late[0], late)
    check("늦게 온 답은 알림으로 알려 줌", notice(2935, "장보기와 치과", 20), notices())
    check("보낸 녹음은 폰에서 지움", until(lambda: not waiting_files(), 10), waiting_files())


@scene
def server_down():
    t = Chat("t2_down", down=True)
    t.call()
    t.say("order")
    t.end()
    check("서버에 안 닿아도 맡아 둔다고 말함", "saved_offline" in t.said, t.said)
    since = int(time.time() * 1000)
    ctl(down=False, script=["created"])
    late = stored(since)
    check("서버가 돌아오면 보냄", late, late)
    check("늦게 등록된 이슈도 알림으로 알려 줌", notice(2931, "홈페이지 문의하기", 20) and "바로 시작" in actions("2931"), [notices(), actions("2931")])


@scene
def refused_once():
    t = Chat("t3_busy", "busy", "busy")
    t.call()
    t.say("order")
    t.end()
    check("서버가 답을 못 하면 저장해 뒀다고 말함", "saved" in t.said, t.said)
    ctl(script=["answer"])
    first = t.turns()
    late = stored(t.since)
    check("같은 번호로 다시 보내 답을 받음", late and first and late[0]["client"] == first[0]["client"], [first, late])


@scene
def misheard():
    t = Chat("t4_deaf", "deaf", "answer")
    t.call()
    t.say("chat")
    t.say("today")
    t.end()
    check("또렷이 불렀는데 못 알아들었으면 다시 말해 달라고 하고 이어 들음", "again" in t.said and "say_answer" in t.said, t.said)
    for number, kind in ((5, "empty"), (6, "ignored")):
        t = Chat(f"t5_{kind}", kind, "answer")
        t.call()
        t.say("chat")
        t.end()
        rest = [n for n in t.after("ready") if n != "working"]
        check(f"불러 놓고 할 말이 아니었으면({kind}) 아무 말 없이 끝남", "ready" in t.said and not rest and len(t.turns()) == 1, [t.heard, t.turns()])
        row = talks(t.since)
        check(f"조용히 끝난 것이 기록에 남음({kind})", row and row[-1].get("quiet") is True and row[-1]["result"] == "misheard", row)
        check(f"알림도 안 남음({kind})", not notice(2934) and not notice(2933) and not notice(2935, "점심"), notices())


@scene
def cut_line():
    t = Chat("t7_gone", "gone", "answer")
    t.call()
    t.say("today")
    t.end()
    sent = t.turns()
    check("보내다 끊기면 같은 번호로 한 번 더 보내 답을 받음", "say_answer" in t.said and len(sent) == 2 and sent[0]["client"] == sent[1]["client"], [t.said, sent])


@scene
def slow_line():
    t = Chat("t7b_slow_line", {"kind": "answer", "delay": 8000})
    t.call()
    t.say("today")
    t.end()
    sent = t.turns()
    check("5초 넘게 답이 없으면 하나 더 보내 보고, 답은 한 번만 말함", len(sent) == 2 and sent[0]["client"] == sent[1]["client"] and len(server()["turns"]) and ("say_answer" in t.said or "looking" in t.said), [t.said, sent])


@scene
def never_mind():
    t = Chat("t8_never_mind", "never_mind")
    t.call()
    t.say("no")
    t.end()
    check("부르고 나서 됐다고 하면 바로 끝남", "cancelled" in t.said and t.over, t.said)


@scene
def limit():
    t = Chat("t9_limit", limit=True)
    t.call()
    t.say("order")
    thinking = t.at("order")
    t.wait("answering", seconds=12)
    open_card()
    shown = card()
    shot("t9_limit")
    t.end()
    check("한도가 차면 까닭을 화면에 보임", "한도가 차서" in shown.get("title", ""), shown)
    spoken = loud(t.x, t.said.get("working", (thinking + 1, 0))[0] + 1.7, len(t.x) / RATE)
    check("한도가 찼다고 소리로도 알려 줌", spoken > 1.0, [f"소리가 난 시간 {spoken}초", t.said])
    time.sleep(30)
    check("한도가 찬 동안에는 다시 보내지 않음", len(t.turns()) == 1 and len(waiting_files()) == 1, [t.turns(), waiting_files()])
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(1)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    told = None
    for _ in range(5):
        told = find("한도가 다 돼서", part=True)
        if told:
            break
        shell("input swipe 540 1700 540 700 250")
        time.sleep(0.7)
    check("설정 화면에 기다리는 말이 있다고 나옴", told, texts())
    home()
    time.sleep(1)
    since = int(time.time() * 1000)
    t = Chat("t10_limit_over", "answer", "created", limit=False)
    t.call()
    t.say("today")
    t.end()
    check("한도가 풀리면 바로 답함", "say_answer" in t.said, t.said)
    late = stored(since, 60)
    check("그때 맡아 둔 말도 보냄", late and until(lambda: not waiting_files(), 20), [late, waiting_files()])


@scene
def signed_out():
    t = Chat("t12_signed_out", signed_out=True)
    t.call()
    t.say("order")
    thinking = t.at("order")
    t.wait("answering", seconds=12)
    open_card()
    shown = card()
    shot("t12_signed_out")
    t.end()
    check("로그인이 풀리면 앱을 열어 로그인하라고 보임", "로그인" in shown.get("title", ""), shown)
    spoken = loud(t.x, t.said.get("working", (thinking + 1, 0))[0] + 1.7, len(t.x) / RATE)
    check("로그인이 풀렸다고 소리로도 알려 줌", spoken > 1.0, [f"소리가 난 시간 {spoken}초", t.said])
    check("하신 말은 지우지 않고 맡아 둠", len(waiting_files()) == 1, waiting_files())
    since = int(time.time() * 1000)
    ctl(signed_out=False, script=["created"])
    late = stored(since, 150)
    check("다시 로그인되면 맡아 둔 말을 보냄", late and until(lambda: not waiting_files(), 20), [late, waiting_files()])


@scene
def limit_buttons():
    t = Chat("t11_limit_buttons", "change")
    t.call()
    t.say("move")
    t.wait("hearing")
    ctl(limit=True)
    time.sleep(0.3)
    mic("yes_long")
    t.end()
    change = server()["changes"][-1]
    check("한도가 찬 동안 말로 허락하면 안 바꿈", change["status"] == "asked", [t.said, change["status"]])
    open_card(server()["turns"][-1]["id"])
    shown = card()
    press("first")
    check("한도가 차도 단추로는 바뀜", until(lambda: server()["changes"][-1]["status"] == "done", 8), [shown, server()["changes"][-1]["status"]])
    back()


errors()
finish()
