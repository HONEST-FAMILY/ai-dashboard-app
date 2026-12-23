from chat import *

begin()


@scene
def question():
    t = Chat("q1_today", "answer")
    t.call()
    t.say("today")
    t.end()
    sent = t.turns()
    check("물어보면 답을 끝까지 말함", "ready" in t.said and "say_answer" in t.said, t.said)
    check("말한 것이 한 번만, 바뀐 주소로 감", len(sent) == 1 and sent[0]["trigger"] == "wake" and sent[0]["late"] == "0" and sent[0]["bytes"] > 5000 and not sent[0].get("text"), sent)
    if "say_answer" in t.said:
        info("말이 끝나고 답이 시작되기까지", round(t.said["say_answer"][0] - t.at("today"), 2))
    check("더 물어보지 않으면 아무 말 없이 끝남", t.over and not t.after("say_answer"), t.after("say_answer"))
    got = notice(2935)
    check("물은 말과 답이 알림에 남음", got and "브리핑해줘" in got[0]["title"] and "장보기와 치과" in got[0]["text"], got)


@scene
def follow():
    t = Chat("q2_follow", "answer", "tomorrow")
    t.call()
    t.say("today")
    t.say("tomorrow")
    t.end()
    sent = t.turns()
    check("다시 부르지 않아도 이어서 물으면 답함", "say_answer" in t.said and "say_tomorrow" in t.said, t.said)
    check("이어진 말은 같은 대화 번호로 감", len(sent) == 2 and sent[0]["talk"] == sent[1]["talk"] and sent[0]["client"] != sent[1]["client"], sent)
    check("다음 말은 답을 다 들려준 뒤에 들음", "say_answer" in t.said and t.at("hearing", 1) >= t.said["say_answer"][0] + long_of("say_answer") - 0.5, [t.marks, t.said.get("say_answer")])


@scene
def aside():
    t = Chat("q3_aside", "answer", "ignored")
    t.call()
    t.say("today")
    t.say("chat")
    t.end()
    check("이어 듣다가 딴 이야기가 들리면 조용히 끝남", len(t.turns()) == 2 and "say_answer" in t.said and not [n for n in t.after("say_answer") if n != "working"], [t.said, t.after("say_answer")])
    check("딴 이야기 때문에 알림이 바뀌지 않음", notice(2935, "장보기와 치과") and not notice(2933), notices())


@scene
def waved_away():
    t = Chat("q12_waved", "answer", "waved")
    t.call()
    t.say("today")
    t.say("no")
    t.end()
    check("답을 듣고 됐다고 하면 '그대로 둘게요' 하고 끝냄", "say_answer" in t.said and "kept" in t.said and not t.after("kept") and len(t.turns()) == 2, [t.heard, t.turns()])


@scene
def beyond():
    t = Chat("q4_unknown", "unknown")
    t.call()
    t.say("today")
    t.end()
    check("모르는 것은 모른다고 말함", "say_unknown" in t.said, t.said)


@scene
def longlist():
    t = Chat("q5_list", "list")
    t.call()
    t.say("today")
    t.wait("answering", "hearing")
    open_card()
    shown = card()
    shot("q5_list")
    t.end()
    check("긴 답은 짧게 말함", "say_list" in t.said, t.said)
    check("나머지는 화면에 줄로 보임", shown.get("title", "").startswith("이번 주에") and len(shown["rows"]) >= 6, shown)
    last = None
    for _ in range(8):
        last = find("이 밖에 8개가 더 있어요")
        if last:
            break
        shell("input swipe 540 1500 540 900 250")
        time.sleep(0.6)
    shot("q5_list_end")
    check("화면을 밀면 끝까지 보임", last, texts())
    since = int(time.time() * 1000)
    row = None
    for _ in range(8):
        row = find("도서관에 책 돌려주기")
        if row:
            break
        shell("input swipe 540 900 540 1500 250")
        time.sleep(0.6)
    tap(row)
    went = until(lambda: [p["path"] for p in log("page", since)], 12)
    check("줄을 누르면 그 일이 열림", went and "open=w3" in went[-1], went)


@scene
def money():
    t = Chat("q6_money", "money")
    t.call()
    t.say("money")
    t.end()
    read = log("speech", t.since)
    check("이어폰이 없으면 돈 이야기는 소리로 말하지 않음", "private_screen" in t.said and "say_money" not in t.said and not read, [t.said, read])
    got = notice(2935)
    check("돈 이야기 알림에는 액수가 없음", got and "돈 이야기" in got[0]["title"] and "십이만" not in got[0]["title"] + got[0]["text"], got)
    turn = server()["turns"][-1]["id"]
    open_card(turn)
    shown = card()
    check("화면에는 답이 보임", "십이만 원" in shown.get("title", ""), shown)
    back()


@scene
def money_locked():
    lock()
    t = Chat("q7_money_locked", "money")
    t.call()
    t.say("money")
    t.end()
    lit = shell("dumpsys power | grep mWakefulness= | head -1")
    shown = card()
    shot("q7_money_locked")
    seen = " ".join(texts())
    cue = t.said.get("working", (t.at("money") + 1, 0))[0] + 1.7
    spoken = loud(t.x, cue, t.at("waiting/resting/off") + 0.5)
    read = log("speech", t.since)
    check("화면이 꺼져 있으면 이어폰을 끼면 말로 알려 준다고 폰의 읽어 주기로 말함", spoken > 1.5 and "private_screen" not in t.said and "say_money" not in t.said and not read, [f"소리가 난 시간 {spoken}초", t.said, read])
    check("잠긴 화면에는 돈 이야기가 가려짐", locked() and "돈 이야기" in shown.get("title", "") and "십이만" not in seen, [lit, shown])
    turn = server()["turns"][-1]["id"]
    if shown.get("first"):
        press("first", seen=True)
    else:
        open_card(turn)
        press("first")
    time.sleep(1.5)
    enter_pin()
    after = card()
    check("잠금을 풀면 보임", not locked() and "십이만 원" in after.get("title", ""), after)
    back()
    no_lock()


@scene
def slow_answer():
    t = Chat("q8_slow", {"kind": "found", "delay": 13000})
    t.call()
    t.say("today")
    t.end()
    check("오래 걸리면 '찾아보고 알려 드릴게요' 하고 놓아줌", let_go(t) and "say_found" not in t.said, t.said)
    if "looking" in t.said:
        info("말이 끝나고 놓아주기까지", round(t.said["looking"][0] - t.at("today"), 2))
    got = notice(2935, "1월 5일", 25)
    check("답이 오면 알림으로 알려 줌", got, notices())
    late = [r for r in talks(t.since) if r.get("by") == "late"]
    check("늦게 온 답도 듣기 기록에 남음", late and late[0]["result"] == "answer" and late[0]["answer_ms"] > 10000, talks(t.since))


@scene
def still_thinking():
    t = Chat("q9_thinking", {"kind": "found", "thinking": 3500})
    t.call()
    t.say("today")
    t.end()
    looked = log("look", t.since)
    check("찾는 중이라는 답을 받으면 다시 물어봐서 이어서 말함", "say_found" in t.said and looked, [t.said, looked])
    t = Chat("q10_thinking_long", {"kind": "found", "thinking": 14000})
    t.call()
    t.say("today")
    t.end()
    check("찾는 중이 길면 놓아주고 알림으로 알려 줌", let_go(t) and notice(2935, "1월 5일", 25), [t.said, notices()])


@scene
def no_stream():
    for mode, why in (("none", "읽어 줄 소리를 못 받으면"), ("slow", "읽어 줄 소리가 너무 늦으면"), ("cut", "읽다가 끊기면")):
        t = Chat(f"q11_{mode}", "answer", speech=mode)
        t.call()
        t.say("today")
        t.wait("hearing")
        listening = t.at("hearing")
        t.end()
        cue = t.said.get("working", (t.at("today") + 1, 0))[0] + 1.7
        spoken = loud(t.x, cue, listening + 0.3)
        check(f"{why} 폰의 읽어 주기로 말하고 이어 들음", spoken > 1.5 and t.over, [f"소리가 난 시간 {spoken}초", t.marks, t.said])
    info("폰의 읽어 주기", shell("settings get secure tts_default_synth"))


errors()
finish()
