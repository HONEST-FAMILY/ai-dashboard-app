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
def letter():
    helper()
    t = Chat("q13_letter", "letter", "letter_heard")
    t.call()
    t.say("today")
    t.wait("answering")
    open_card()
    shown = card()
    shot("q13_letter")
    check("보낼 말은 따로 상자에 복사 단추와 함께 보이고, 위에는 그 앞말만 보임", shown.get("title") == "이렇게 보내시면 돼요." and shown.get("draft") == LETTER and shown.get("copy") == "복사", shown)
    t.say("no")
    t.wait("waiting", "resting", "off")
    time.sleep(2.7)
    stays = showing()
    shown = card()
    press("copy", seen=True)
    said = toasted("복사했어요")
    kept = copied()
    t.end()
    check("귀로는 보낼 말까지 다 읽어 줌", "say_draft" in t.said, t.said)
    check("됐다고 해도 상자가 그대로 있고 카드가 금방 안 닫힘", stays and shown.get("draft") == LETTER, [stays, shown])
    check("복사를 누르면 보낼 말만 복사되고 복사했다고 알려 줌", said and kept == ("open", LETTER), [said, kept])
    got = notice(2935, "이렇게 보내시면")
    raw = shell("dumpsys notification --noredact | grep -c '금요일까지'")
    check("알림에는 보낼 말이 없고, 누르면 복사할 수 있다고 적힘", got and "금요일" not in got[0]["title"] + got[0]["text"] and raw.strip() == "0", [got, raw])


@scene
def letter_waved_off():
    t = Chat("q14_letter_off", "letter", "letter_off")
    t.call()
    t.say("today")
    t.say("no")
    t.wait("answering")
    open_card()
    t.wait("waiting", "resting", "off")
    time.sleep(3)
    stays = showing()
    shown = card()
    shot("q14_letter_off")
    left = closed()
    t.end()
    check("그대로 두겠다고 한 뒤에도 보낼 말 상자가 남고, 답 카드만큼 있다가 닫힘", "kept" in t.said and stays and shown.get("draft") == LETTER and shown.get("title") == "그대로 뒀어요" and left, [t.said, stays, shown, left])


@scene
def letter_locked():
    helper()
    lock()
    t = Chat("q15_letter_locked", "letter_money")
    t.call()
    t.say("money")
    t.end()
    shown = card()
    if not shown.get("first"):
        open_card(server()["turns"][-1]["id"])
        shown = card()
    seen = " ".join(texts())
    shot("q15_letter_locked")
    check("잠긴 화면에는 돈이 든 보낼 말이 안 보임", locked() and "draft" not in shown and "copy" not in shown and "3만" not in seen, shown)
    press("first")
    time.sleep(1.5)
    enter_pin()
    shown = card()
    press("copy", seen=True)
    kept = copied()
    check("잠금을 풀면 보이고, 복사한 돈 이야기는 폰이 미리 보여 주지 않게 표시함", shown.get("title") == "모임 전날 보내 보세요." and "3만 원" in shown.get("draft", "") and kept[0] == "secret" and "3만 원" in kept[1], [shown, kept])
    no_lock()


@scene
def still_open():
    t = Chat("q16_still_open", "change")
    t.call()
    t.say("move")
    t.wait("hearing")
    open_card()
    before = card()
    t.wait("waiting", "resting", "off")
    shown = card()
    shot("q16_still_open")
    t.end()
    line = "아직 안 했어요. 지금 누르면 해 드려요"
    check("대답이 없으면 아직 안 했고 지금 누르면 된다고 카드에 적음", "kept" in t.said and before.get("more", line) != line and shown.get("more") == line and (shown.get("first"), shown.get("second")) == ("옮기기", "안 하기"), [t.said, before, shown])
    press("first")
    done = until(lambda: server()["changes"][-1]["status"] == "done", 8)
    after = card()
    check("그때 누르면 되고, 그 줄은 사라짐", done and "옮겼어요" in after.get("title", "") and "more" not in after, [server()["changes"][-1]["status"], after])
    back()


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
def slow_with_listening_off():
    off = switch_off()
    t = Chat("q17_slow_off", {"kind": "found", "thinking": 40000})
    shell(f"am start -n {CARD}")
    t.say("today")
    t.wait("off")
    t.end()
    back()
    dark()
    asked = t.turns()[0]["t"] / 1000 if t.turns() else 0
    got = notice(2935, "1월 5일", 110)
    took = round(time.time() - asked, 1)
    info("얼린 기록", shell("logcat -d | grep -iE 'freez.*honestfamily|honestfamily.*freez' | tail -6"))
    info("다시 물어본 때", [round(x["t"] / 1000 - asked, 1) for x in log("look", t.since)])
    check("듣기를 꺼 둔 채 물은 것이 오래 걸려도, 앱을 닫고 화면을 꺼 둔 동안 답이 알림으로 옴", off and "looking" in t.said and got and took < 60, [off, t.said, bool(got), f"{took}초"])
    unlock()
    switch_on_again()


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
