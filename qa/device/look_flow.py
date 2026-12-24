from chat import *

begin()
adb("root")
time.sleep(2)
boot_wait()
BANK = [{"id": "a1", "what": "messages", "who": {"names": ["은행"], "phones": []}, "words": ["은행"], "limit": 20}]
CALLER = [{"id": "b1", "what": "contacts", "who": {"names": ["박서준"], "phones": []}}, {"id": "b2", "what": "calls", "who": {"names": ["박서준"], "phones": []}, "limit": 5}]
SECRET = ("32,000", "김하늘", "은행", "박서준", "0147", "치과", "문의하기")


def looking(kind, *asks, **more):
    return {"kind": kind, "looks": list(asks), **more}


def plan(**kw):
    raw = json.dumps(kw).replace('"', '\\"')
    shell(f"run-as {APP} sh -c 'mkdir -p files; echo \"{raw}\" > files/qa-look.json'")
    return shell(f"run-as {APP} cat files/qa-look.json")


def founds(since):
    return log("found", since)


def looked(since):
    return [r["detail"] for r in rows(since) if r["event"] == "look"]


def went(part, since):
    return [line for line in shell(f"logcat -d -v epoch -T {since} -s ActivityTaskManager:I | grep START").split("\n") if part in line]


def box(name):
    return list(map(int, re.findall(r"\d+", spots[name]["bounds"])))


def opened(name="title", seconds=8):
    until(lambda: card().get(name), seconds, 0.4)
    return card()


def front():
    return shell("dumpsys activity activities | grep -E 'ResumedActivity' | head -3")


def pick(label):
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    unfold(label)
    since = shell("echo $EPOCHREALTIME")[:14]
    tap(find(label))
    time.sleep(2.5)
    return since


def leaks():
    seen = " ".join(texts())
    return [word for word in SECRET if word in seen]


def told_leaks():
    return [(r, word) for r in notices() if r["id"] != "2930" for word in SECRET if word in r["title"] + r["text"]]


def wipe():
    shell("service call notification 1")


def drain(seconds=90):
    ctl(limit=False, script=[])
    kept = lambda: [f for f in shell(f"run-as {APP} find . -name '*.aac'").split("\n") if f.endswith(".aac")]
    return until(lambda: not kept(), seconds, 1.5) or info("아직 남은 녹음", kept())


info("시험용 찾기", plan(field="none"))


@scene
def looks_once():
    t = Chat("k1_look", looking("no_sms", BANK))
    t.call()
    t.say("today")
    t.wait("answering")
    open_card()
    shown = card()
    shot("k1_look")
    t.end()
    sent = t.turns()
    check("말과 함께 볼 수 있는 것과 잠겼는지를 보냄", sent and sent[0].get("phone") == "none" and sent[0].get("locked") == "0", sent)
    got = founds(t.since)
    check("찾아 달라면 한 번 찾아서 돌려줌", len(got) == 1 and got[0]["right"] and got[0]["answers"] == [{"id": "a1", "status": "denied"}] and got[0]["locked"] == 0, got)
    check("찾은 뒤의 답을 이어서 말함", "say_unknown" in t.said and "looking" not in t.said, t.said)
    row = looked(t.since)
    check("듣기 기록에 무엇을 찾았는지만 남음", len(row) == 1 and row[0]["what"] == "messages" and row[0]["turn"] == server()["turns"][-1]["id"] and "ms" in row[0] and not any(word in str(row) for word in SECRET), row)
    check("허용하는 단추가 카드에 보임", shown.get("need_first") == "문자 허용하기", shown)
    check("알림에도 같은 단추가 있음", notice(2935, "허용해 주시면") and "문자 허용하기" in actions("2935"), [notices(), actions("2935")])


@scene
def buttons():
    made = dict(zip(["one", "three", "all", "voice", "ask"], call("/make", {"kinds": ["no_sms", "no_three", "no_all", "no_voice", "no_ask"]})))
    open_card(made["three"])
    shown = card()
    shot("k2_three")
    check("눌러야 할 것이 셋이면 단추도 셋", [shown.get(f"need_{n}") for n in ("first", "second", "third")] == ["통화 기록 허용하기", "통화 녹음 허용하기", "받은 파일 허용하기"], shown)
    since = shell("echo $EPOCHREALTIME")[:14]
    press("need_second", True)
    time.sleep(1.5)
    check("누르면 허용하는 화면이 열림", went("LookPermissionActivity", since), [front(), went("", since)[-2:]])
    back()
    time.sleep(1)
    plan(field="calls,recordings")
    open_card(made["three"])
    shown = card()
    check("허용한 것은 단추가 없어짐", shown.get("need_first") == "받은 파일 허용하기" and "need_second" not in shown, shown)
    plan(field="none")
    back()
    open_card(made["all"])
    shown = card()
    check("셋보다 많으면 하나로 묶음", shown.get("need_first") == "폰에서 찾게 허용하기" and shown.get("need_second") == "내 목소리 익히기" and "need_third" not in shown, shown)
    back()
    open_card(made["voice"])
    shown = card()
    press("need_first", True)
    time.sleep(1.5)
    check("목소리 익히기 단추는 익히는 화면을 엶", shown.get("need_first") == "내 목소리 익히기" and "VoiceLearnActivity" in front(), [shown, front()])
    back()
    back()
    open_card(made["ask"])
    shown = card()
    shot("k2_ask")
    check("허락을 묻는 카드에서는 옮기기 단추가 그대로 있고 아래에 붙음", shown.get("first") == "옮기기" and shown.get("need_first") == "통화 녹음 허용하기" and shown.get("need_second") == "내 목소리 익히기" and "learn" not in shown, shown)
    back()


@scene
def by_notice():
    for name, kind in (("k2_need", "no_sms"), ("k2_low", "low")):
        wipe()
        t = Chat(name, kind)
        t.call()
        t.say("today")
        t.end()
        told, kept = notice(2935, "", 6), actions("2935")
        since = pick(told[0]["title"] if told else "없음")
        if kind == "no_sms":
            check("허용해 달라는 알림을 누르면 허용하는 화면이 열림", went("LookPermissionActivity", since), [told, front(), went("", since)[-2:]])
        else:
            shown = card()
            check("답 끝에 잔액이 적다는 말이 붙은 알림은 누르면 답이 보이고 충전 단추가 있음", "충전하러 가기" in kept and "비어 있어요" in shown.get("title", "") and shown.get("need_first") == "충전하러 가기" and not went("aistudio", since), [told, kept, shown, went("", since)[-2:]])
        home()


@scene
def looks_twice():
    t = Chat("k3_twice", looking("bank", BANK, CALLER, foundDelay=2300))
    t.call()
    t.say("today")
    t.end()
    got = founds(t.since)
    check("두 번 찾아 달라면 두 번 찾음", [len(g["answers"]) for g in got] == [1, 2] and got[0]["key"] != got[1]["key"] and all(g["right"] for g in got), got)
    check("답은 한 번만 말함", len(t.times("say_found")) == 1, t.heard)
    check("'잠시만요'는 한 번만 말함", len(t.times("moment")) == 1, t.heard)


@scene
def waits_longer():
    t = Chat("k4_longer", looking("bank", BANK, foundDelay=6200))
    t.call()
    t.say("today")
    t.end()
    got = founds(t.since)
    check("찾느라 7초를 넘겨도 그 자리에서 답함", "say_found" in t.said and "looking" not in t.said, t.heard)
    check("답이 늦어 하나 더 보내도 같은 번호라 두 번 답하지 않음", 1 <= len(got) <= 2 and len({g["key"] for g in got}) == 1 and len(t.times("say_found")) == 1, got)


@scene
def gives_up_at_fifteen():
    t = Chat("k5_fifteen", looking("bank_end", BANK, CALLER, BANK, CALLER, foundDelay=4300))
    t.call()
    t.say("today")
    t.end()
    began = t.turns()[0]["t"] / 1000 - t.rec.first
    gap = t.said["looking"][0] - began if "looking" in t.said else 0
    check("아무리 길어도 15초쯤이면 찾아보고 알려 준다고 함", 14 <= gap <= 17.5, [gap, t.heard])
    late = notice(2935, "", 25)
    check("늦은 답은 알림으로 옴", late and len(founds(t.since)) == 4, [notices(), len(founds(t.since))])
    check("폰 안의 내용은 알림에 안 적음", late and late[0]["title"] == "헤이 어니스트" and late[0]["text"] == "잠금을 풀면 보여요" and not told_leaks(), notices())
    open_card(server()["turns"][-1]["id"])
    shown = card()
    check("잠겨 있지 않으면 카드에 내용이 보임", "32,000원" in shown.get("title", ""), shown)
    back()


@scene
def four_at_most():
    t = Chat("k6_five", looking("bank", BANK, BANK, BANK, BANK, BANK))
    t.call()
    t.say("today")
    t.end()
    check("네 번까지만 찾음", len(founds(t.since)) == 4, founds(t.since))
    check("그 뒤에는 못 했다고 말함", "failed" in t.said, t.heard)


@scene
def line_cut():
    t = Chat("k7_cut", looking("bank", BANK), found_down=1)
    t.call()
    t.say("today")
    t.end()
    got = founds(t.since)
    check("보내다 끊기면 같은 번호로 한 번 더 보냄", len(got) == 2 and got[0]["key"] == got[1]["key"] and "say_found" in t.said, [got, t.said])


@scene
def line_dead():
    wipe()
    t = Chat("k8_dead", looking("bank_end", BANK), found_down=2)
    t.call()
    t.say("today")
    t.end()
    check("두 번 다 끊기면 맡아 둔다고 말함", "saved_offline" in t.said and len(founds(t.since)) == 2, [t.said, founds(t.since)])
    check("이어지면 다시 찾아서 알림으로 알려 줌", notice(2935, "", 90) and len(founds(t.since)) == 3, [notices(), founds(t.since)])
    late = [c for c in t.turns() if c.get("late") == "1"]
    check("나중에 보낼 때도 말할 때 잠겼는지를 그대로 보냄", late and late[0]["locked"] == "0" and late[0]["phone"] == "none", late)


@scene
def too_late():
    wipe()
    t = Chat("k9_gone", looking("bank", BANK), "bank_end", found_gone=True)
    t.call()
    t.say("today")
    t.end()
    check("서버가 벌써 버렸으면 맡아 뒀다가 다시 물음", "saved" in t.said, t.said)
    ctl(found_gone=False)
    check("다시 물은 답은 알림으로 옴", notice(2935, "", 90), notices())


@scene
def broken_search():
    plan(broken=True)
    t = Chat("k10_broken", looking("bank", BANK, CALLER))
    t.call()
    t.say("today")
    t.end()
    got = founds(t.since)
    check("찾다가 잘못돼도 못 찾았다고 보내고 답을 받음", [[a["status"] for a in g["answers"]] for g in got] == [["failed"], ["failed", "failed"]] and "say_found" in t.said, [got, t.said])
    plan(field="messages", status="ok", rows=3)
    t = Chat("k10_ok", looking("bank", [{"id": "c1", "what": "messages"}, {"id": "c2", "what": "open", "ref": "img:99"}]))
    t.call()
    t.say("today")
    t.end()
    got = founds(t.since)
    row = looked(t.since)
    check("사진은 답과 함께 파일로 보냄", len(got) == 1 and got[0]["attached"] == [["file_c2", "사진 하나.jpg", 700000]] and "say_found" in t.said, [got, t.said])
    check("찾은 개수가 기록에 남음", row and row[-1]["what"] == "messages,open" and row[-1]["rows"] == 3 and row[-1]["status"] == "ok", row)
    check("볼 수 있는 것이 생기면 그것을 보냄", t.turns()[0]["phone"] == "messages", t.turns())
    plan(field="none")


@scene
def quits():
    plan(field="none", ms=5500)
    t = Chat("k11_quit", looking("bank", BANK))
    t.call()
    open_card()
    t.say("today")
    until(lambda: server()["turns"] and server()["turns"][-1]["status"] == "look", 8, 0.1)
    press("close")
    t.end()
    time.sleep(5)
    check("찾는 중에 그만두면 아무것도 안 보냄", not founds(t.since) and "say_found" not in t.said, [founds(t.since), t.said])
    check("서버에도 그만뒀다고 알림", t.posts("/turns/cancel"), t.posts())
    plan(field="none")


@scene
def closes_early():
    t = Chat("k11_close", looking("bank_end", BANK, foundDelay=12000))
    t.call()
    open_card()
    t.say("today")
    began = (until(lambda: founds(t.since), 8, 0.1) or [{"t": 0}])[0]["t"]
    card()
    until(lambda: time.time() * 1000 > began + 7000, 9, 0.02)
    press("close", True)
    t.mark("닫음")
    gone = until(lambda: not showing(), 5, 0.2)
    t.end()
    late = notice(2935, "", 15)
    check("찾아보고 알려 준다고 할 때 화면을 닫아도 찾던 것을 이어서 알려 줌", began and gone and late and len(t.turns()) == 1 and not t.posts("/turns/cancel"), [began / 1000 - t.rec.first, t.marks, t.said, late, t.posts()])


@scene
def by_button():
    check("듣기를 끔", switch_off(), state())
    t = Chat("k12_button", looking("bank", BANK, foundDelay=1500))
    shell(f"am start -n {CARD}")
    t.say("today")
    t.end()
    check("듣기를 꺼 두고 단추로 물어도 찾아서 답함", len(founds(t.since)) == 1 and "say_found" in t.said, [founds(t.since), t.said])
    t = Chat("k13_behind", looking("bank_end", BANK, foundDelay=4000, thinking=9000))
    shell(f"am start -n {CARD}")
    t.say("today")
    home()
    t.end()
    check("앱이 뒤에 있어도 찾아서 알림으로 알려 줌", len(founds(t.since)) >= 1 and notice(2935, "", 40), [founds(t.since), notices()])
    switch_on_again()


@scene
def dials():
    made = call("/make", {"kinds": ["person"]})[0]
    open_card(made)
    shown = card()
    shot("k14_person")
    since = shell("echo $EPOCHREALTIME")[:14]
    tap(find("박서준 과장"))
    time.sleep(2)
    call_ = went("tel:", since)
    check("번호를 누르면 전화 화면만 열림", call_ and "android.intent.action.DIAL" in call_[-1] and "mCallState=0" in shell("dumpsys telephony.registry | grep -m1 mCallState"), [shown, call_])
    home()
    open_card(made)
    since = shell("echo $EPOCHREALTIME")[:14]
    tap(find("내일 두 시에 뵐게요"))
    time.sleep(2)
    text = went("sms:", since)
    check("문자를 누르면 문자 화면만 열림", text and "android.intent.action.SENDTO" in text[-1], text)
    home()


@scene
def long_letter():
    made = call("/make", {"kinds": ["bank_long"]})[0]
    head, body = server()["turns"][-1]["say"].split("\n\n", 1)
    open_card(made)
    shown = card()
    shot("k14_long")
    check("긴 문자는 위에 한마디, 아래에 온 그대로 줄바꿈까지 보임", shown.get("title") == head and shown.get("detail") == body and len(body) > 2000, [shown.get("title"), shown.get("detail", "")[:80], len(body)])
    top, low = box("voice_scroll")[1::2]
    for _ in range(12):
        shell(f"input swipe 540 {low - 60} 540 {top + 60} 200")
    time.sleep(1)
    card()
    shot("k14_long_end")
    check("손으로 밀면 끝까지 내려감", "list_voice_rows" in spots and box("list_voice_rows")[3] <= box("voice_scroll")[3] and box("text_voice_detail")[1] <= top + 5, {k: spots[k]["bounds"] for k in ("voice_scroll", "text_voice_detail", "list_voice_rows") if k in spots})
    place = box("text_voice_detail")
    x, y = 300, place[3] - 200
    shell(f"input swipe {x} {y} {x} {y} 900")
    time.sleep(1.2)
    shot("k14_long_pick")
    card()
    still = box("text_voice_detail")
    shell("input keyevent 278")
    time.sleep(0.5)
    kept = copied()
    check("글을 길게 누르면 그 자리에서 골라 복사할 수 있음", abs(still[3] - place[3]) < 72 and kept[-1] and kept[-1] in body, [place, still, kept])
    back()


@scene
def while_locked():
    wipe()
    lock()
    t = Chat("k15_locked", looking("bank", BANK))
    t.call()
    t.say("today")
    t.wait("answering")
    time.sleep(0.5)
    open_card()
    shown, seen = card(), leaks()
    shot("k15_locked")
    t.end()
    sent, got = t.turns(), founds(t.since)
    check("잠겨 있었다고 보냄", sent[0]["locked"] == "1" and sent[0]["screen"] == "off" and got and got[0]["locked"] == 1, [sent, got])
    check("잠겨 있어도 소리로는 그대로 말함", "say_found" in t.said and "private_screen" not in t.said and "with_earphones" not in t.said, t.said)
    check("잠긴 카드에는 '잠금을 풀면 보여요'만 보임", shown.get("title") == "잠금을 풀면 보여요" and shown.get("first") == "잠금 풀고 보기" and not shown["rows"] and not seen, [shown, seen])
    check("알림에도 내용이 없음", notice(2935) and not told_leaks(), notices())
    open_card(server()["turns"][-1]["id"])
    hidden = card()
    press("first", True)
    time.sleep(1.5)
    enter_pin()
    shown = opened()
    check("잠금을 풀면 카드에 내용이 보임", hidden.get("title") == "잠금을 풀면 보여요" and "32,000원" in shown.get("title", ""), [hidden, shown])
    dark()
    shell("input keyevent 224")
    time.sleep(1.5)
    check("화면을 껐다 켜면 잠긴 화면에 그 내용이 안 남음", locked() and not leaks(), [locked(), leaks(), front()])
    dark()
    t = Chat("k16_locked_ask", "own_ask")
    t.call()
    t.say("move")
    t.wait("answering")
    time.sleep(0.5)
    open_card()
    shown, seen = card(), leaks()
    t.end()
    check("폰 안의 일로 묻는 것도 잠긴 카드에는 안 보임", shown.get("title") == "잠금을 풀면 보여요" and not seen, [shown, seen])
    check("묻는 알림에도 내용과 단추가 없음", notice(2936) and not told_leaks() and not actions("2936"), [notices(), actions("2936")])
    t = Chat("k17_locked_order", "own_order")
    t.call()
    t.say("order")
    t.end()
    order = notice(2931, "", 10)
    check("폰 안의 일로 만든 이슈는 알림에 제목을 안 적음", order and order[0]["title"] == "이슈로 등록했어요" and order[0]["text"] == "잠금을 풀면 보여요" and not told_leaks() and "등록 취소" in actions("2931"), [notices(), actions("2931")])
    no_lock()


@scene
def no_credit():
    t = Chat("k18_before", "answer", limit=False)
    t.call()
    t.say("today")
    t.end()
    drain()
    wipe()
    t = Chat("k18_credit", limit="credit", delay=4000)
    t.call()
    open_card()
    t.say("today")
    t.wait("answering", seconds=15)
    shown = card()
    shot("k18_credit")
    t.end()
    check("잔액이 없으면 까닭과 충전 단추를 보임", "잔액이 다 떨어져서" in shown.get("title", "") and shown.get("need_first") == "충전하러 가기", shown)
    check("카드를 보고 있으면 알림은 안 보냄", not notice(2938), notices())
    check("잔액이 떨어졌다고 녹음으로 말함", "no_credit" in t.said, t.said)
    kept = card()
    since = shell("echo $EPOCHREALTIME")[:14]
    press("need_first", True)
    time.sleep(2)
    out = went("aistudio.google.com", since)
    check("누르면 바깥 브라우저로 충전하는 곳이 열림", out and "android.intent.action.VIEW" in out[-1], [kept, out])
    home()
    lock()
    for nth in (1, 2):
        t = Chat(f"k19_credit_locked{nth}", limit="credit")
        t.call()
        t.say("today")
        t.end()
        told = notice(2938, "", 6)
        if nth == 1:
            check("잠겨 있으면 같은 단추가 달린 알림이 옴", told and told[0]["title"] == "AI 잔액이 떨어졌어요" and "충전하러 가기" in actions("2938"), [notices(), actions("2938")])
            wipe()
        else:
            check("막혀 있는 동안 알림은 한 번만", not told, notices())
    no_lock()
    t = Chat("k20_paid", "answer", limit=False)
    t.call()
    t.say("today")
    t.end()
    check("충전하면 바로 답함", "say_answer" in t.said, t.said)
    drain()
    dark()
    t = Chat("k21_cap", limit="cap")
    t.call()
    t.say("today")
    shown = opened("need_first", 20)
    t.end()
    told = notice(2938, "", 6)
    check("화면이 꺼져 있을 때 한도에 걸리면 한도 올리는 단추가 달린 알림", told and told[0]["title"] == "AI 사용 한도가 찼어요" and "한도 올리러 가기" in actions("2938"), [notices(), actions("2938")])
    check("켜진 카드에도 한도 올리는 단추가 있음", shown.get("need_first") == "한도 올리러 가기", shown)
    check("한도가 찼다고 녹음으로 말함", "over_cap" in t.said, t.said)
    unlock()
    t = Chat("k22_open", "answer", limit=False)
    t.call()
    t.say("today")
    t.end()
    check("다시 되면 그 알림은 사라짐", "say_answer" in t.said and not notice(2938), [t.said, notices()])
    drain()
    dark()
    t = Chat("k22_tap", limit="credit")
    t.call()
    t.say("today")
    t.end()
    told = notice(2938, "", 6)
    unlock()
    since = pick("AI 잔액이 떨어졌어요")
    out = went("aistudio.google.com", since)
    check("그 알림을 누르면 바깥 브라우저로 충전하는 곳이 열림", told and out and "android.intent.action.VIEW" in out[-1], [told, out, went("", since)[-2:]])
    home()


@scene
def credit_while_looking():
    t = Chat("k23_credit_look", looking("bank", BANK, then="credit"))
    t.call()
    t.say("today")
    t.wait("answering", seconds=12)
    open_card()
    shown = card()
    t.end()
    check("찾은 뒤에 잔액이 떨어져도 같은 카드가 보이고 녹음으로 말함", shown.get("need_first") == "충전하러 가기" and "no_credit" in t.said, [shown, t.said])
    t = Chat("k24_after", "answer", limit=False)
    t.call()
    t.say("today")
    t.end()
    drain()


errors()
finish()
