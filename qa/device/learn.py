from chat import *

begin()
KEPT = "no_backup/voice-profile.json"


def page():
    got = {}
    spots.clear()
    for n in nodes():
        rid = n.get("resource-id", "").split("/")[-1]
        if rid:
            spots[rid] = n
        if rid.startswith(("text_learn_", "button_learn_")) and n.get("text"):
            got[rid.replace("text_learn_", "").replace("button_learn_", "")] = n["text"]
    return got


def on(title, seconds=14):
    seen = []
    until(lambda: seen.append(page()) or seen[-1].get("title") == title, seconds, 0.2)
    return seen[-1] if seen and seen[-1].get("title") == title else None


def hit(name):
    return tap(spots.get(f"button_learn_{name}"))


def settings():
    shell(f"am start --activity-clear-top -n {APP}/.MainActivity")
    time.sleep(1.2)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(1.8)


def reach(label):
    for _ in range(8):
        node = find(label)
        if node:
            return node
        w, h = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size").split("\n")[-1])[0])
        shell(f"input swipe {w // 2} {int(h * 0.75)} {w // 2} {int(h * 0.4)} 300")
        time.sleep(0.8)
    return None


def kept():
    raw = shell(f"run-as {APP} cat {KEPT}")
    return raw if raw.startswith("{") else ""


def read(line, sound, seconds=12):
    now = on(f"{line}/6", seconds)
    for again in range(3 if now else 0):
        mic(sound)
        if until(lambda: page().get("title") != f"{line}/6", 6, 0.2):
            break
        info(f"{line}번째 문장을 폰이 못 들어서 한 번 더 읽음", page().get("note"))
    return now


def forget():
    if not kept():
        return
    settings()
    tap(reach("내 목소리를 익혔어요"))
    on("내 목소리를 익혔어요", 8)
    hit("second")
    on("내 목소리 익히기", 6)
    home()
    settled()


def need_voice():
    if kept():
        return
    info("익힌 목소리가 없어서 다시 익힘", learn_all())
    hit("first")
    home()
    settled()


def learnt(since):
    return [r["detail"] for r in rows(since) if r["event"] == "learn"]


def change():
    return server()["changes"][-1]


def learn_all():
    settings()
    tap(reach("익히기"))
    on("내 목소리 익히기", 8)
    hit("first")
    return [bool(read(n, f"read{n}")) for n in range(1, 7)] + [bool(on("목소리를 익혔어요", 25))]


@scene
def learn():
    forget()
    since = int(time.time() * 1000)
    settings()
    row = reach("익히기")
    check("설정에 '내 목소리 익히기'가 있음", row and find("내 목소리 익히기"), texts())
    tap(row)
    first = on("내 목소리 익히기", 8) or {}
    shot("n1_start")
    check("첫 화면에 무엇을 하는지와 폰 안에만 남는다는 말이 있음", "문장 6개" in first.get("body", "") and "이 폰 안에만" in first.get("promise", "") and first.get("first") == "시작", first)
    hit("first")
    now = on("1/6", 12) or {}
    mic("wake1")
    check("문장이 크게 나오고 그만둘 수 있음", now.get("line", "").startswith("오늘 일정 중에서") and now.get("second") == "그만두기" and "저절로 넘어가요" in now.get("next", ""), now)
    noted = lambda: until(lambda: (lambda p: p if p.get("note") else None)(page()), 7, 0.2)
    short = noted() or (mic("wake1") and noted()) or {}
    check("짧게 말하면 다시 읽어 달라고 함", short.get("title") == "1/6" and short.get("note") == "조금 짧게 들렸어요. 한 번 더 읽어 주세요.", short)
    check("익히는 동안에는 부르는 말에 대답하지 않음", not wakes(since) and not log("voice", since), [wakes(since), log("voice", since)])
    steps = [bool(read(n, "read3_other" if n == 3 else f"read{n}")) for n in range(1, 7)]
    check("다 읽으면 저절로 다음 문장으로 넘어감", all(steps), steps)
    again = on("3/6", 25) or {}
    check("다른 목소리가 섞인 문장만 다시 읽어 달라고 함", again.get("note") == "다른 소리가 섞였어요. 조용한 곳에서 한 번 더 읽어 주세요.", again or page())
    mic("read3")
    done = on("목소리를 익혔어요", 25) or {}
    shot("n1_done")
    check("다 익히면 알려 줌", "말로 답하셔도 돼요" in done.get("body", "") and done.get("first") == "확인", done or page())
    saved = kept()
    check("익힌 목소리는 숫자만 앱 안에 남음", saved and len(saved) < 6000 and not [f for f in shell(f"run-as {APP} find . -newermt '-3 minutes' -type f").split("\n") if f.endswith((".aac", ".wav", ".pcm"))], [len(saved), shell(f"run-as {APP} ls -la no_backup cache")])
    row = learnt(since)
    check("기록에는 끝난 것과 횟수, 걸린 시간만 남음", row and set(row[-1]) == {"result", "tries", "seconds"} and row[-1]["result"] == "done" and 8 <= row[-1]["tries"] <= 12, row)
    check("읽은 소리는 서버로 안 감", not log("voice", since), log("voice", since))
    hit("first")
    time.sleep(1.5)
    check("설정에 익혔다고 나옴", find("내 목소리를 익혔어요") or reach("내 목소리를 익혔어요"), texts())
    home()
    settled()


@scene
def my_voice():
    need_voice()
    t = Chat("n2_mine", "change", "permit")
    t.call()
    t.say("ask_mine")
    t.say("yes_mine")
    t.end()
    sent = t.replies()[0] if t.replies() else {}
    check("익힌 목소리로 허락하면 바뀜", "say_changed" in t.said and change()["status"] == "done", [t.said, sent])
    check("익힌 목소리와 견준 값이 감", sent.get("learned") == "1" and float(sent.get("match") or 0) > 0.7 and float(sent.get("asker_match") or 0) > 0.7 and int(sent.get("asker_ms") or 0) >= 1000 and t.turns()[0]["learned"] == "1", sent)
    row = [r for r in talks(t.since) if "match" in r]
    check("듣기 기록에는 값만 남음", row and row[-1]["learned"] is True and row[-1]["match"] > 70 and row[-1]["asker"] > 70, row)


@scene
def short_order():
    need_voice()
    t = Chat("n2b_short", "change", "permit", "permit")
    t.call()
    t.say("short_mine")
    t.say("yes_mine")
    t.say("yes_mine")
    t.end()
    sent = t.replies()
    check("짧게 시킨 뒤 분명히 허락하면 한 번만 더 물어보고 바뀜", len(sent) == 2 and "say_once_more" in t.said and "say_changed" in t.said and change()["status"] == "done", [t.said, sent])
    check("첫 대답에는 익힌 목소리하고만 견준 값이, 다음 대답에는 앞선 대답과도 견준 값이 감", len(sent) == 2 and "match" not in sent[0] and "asker_match" not in sent[0] and float(sent[0].get("own_match") or 0) > 0.7 and float(sent[1].get("asker_match") or 0) > 0.7 and float(sent[1].get("match") or 0) > 0.7, sent)
    row = [r for r in talks(t.since) if "own" in r]
    check("듣기 기록에도 그 값이 남음", row and row[-1]["own"] > 70 and len(row[-1]) <= 24, row)


@scene
def short_order_other_yes():
    need_voice()
    t = Chat("n3b_short_other", "change", "permit")
    t.call()
    t.say("short_mine")
    t.say("yes_other")
    t.end()
    sent = t.replies()
    check("짧게 시킨 뒤 옆 사람이 허락하면 다시 묻지 않고 화면 단추로 넘김", len(sent) == 1 and change()["status"] == "asked" and "say_not_owner" in t.said and "say_once_more" not in t.said and float(sent[0].get("own_match") or 1) < 0.6, [t.said, sent])


@scene
def someone_says_yes():
    need_voice()
    t = Chat("n3_other_yes", "change", "permit", "permit")
    t.call()
    t.say("ask_mine")
    t.say("yes_other")
    t.say("yes_other")
    t.end()
    sent = t.replies()
    check("옆 사람이 '응, 그렇게 해 줘' 해도 안 바뀜", len(sent) == 2 and change()["status"] == "asked" and "say_changed" not in t.said, [t.said, sent])


@scene
def someone_asks_too():
    need_voice()
    t = Chat("n4_other_all", "change", "permit")
    t.call()
    t.say("ask_other")
    t.say("yes_other")
    t.end()
    sent = t.replies()
    check("옆 사람이 시키고 옆 사람이 허락해도 안 바뀜", len(sent) == 1 and change()["status"] == "asked" and "say_not_owner" in t.said and float(sent[0].get("asker_match") or 1) < 0.6, [t.said, sent])
    check("그때는 다시 묻지 않고 화면 단추로 넘김", not t.after("say_not_owner") and actions("2936") == ["옮기기", "안 하기"], [t.after("say_not_owner"), actions("2936")])


@scene
def whose_order():
    need_voice()
    t = Chat("n4b_mine_order", "whose")
    t.call()
    t.say("ask_mine")
    t.end()
    one = t.turns()[0] if t.turns() else {}
    check("시킨 말에도 익힌 목소리와 견준 값이 감", float(one.get("own_match") or 0) > 0.7 and int(one.get("match_ms") or 0) >= 1000 and one.get("mic") == "phone", one)
    check("익힌 목소리로 시키면 바로 등록됨", "created" in t.said and len(t.posts("/start")) == 1, [t.said, t.posts("/orders/")])
    t = Chat("n4c_other_order", "whose")
    t.call()
    t.say("ask_other")
    t.wait("answering")
    open_card()
    shown = card()
    one = t.turns()[0] if t.turns() else {}
    check("옆 사람이 시키면 값이 낮게 가고, 올릴지 물어봄", float(one.get("own_match") or 1) < 0.45 and "올릴까요" in shown.get("title", "") and shown.get("first") == "올리기", [one, shown])
    before = len(server()["orders"])
    press("first", seen=True)
    made = until(lambda: len(server()["orders"]) > before, 8)
    t.end()
    check("화면에서 허락하면 등록되고, 대화가 끝날 때 시작함", made and log("speech", t.since) and "created" in t.said and len(t.posts("/start")) == 1, [t.said, t.posts("/voice/")])
    back()


@scene
def late_order():
    need_voice()
    t = Chat("n4d_late", down=True)
    t.call()
    t.say("ask_mine")
    t.end()
    since = int(time.time() * 1000)
    ctl(down=False, script=["created"])
    late = until(lambda: [c for c in log("voice", since) if c.get("late") == "1" and "file" in c], 90, 1)
    check("나중에 보내는 말에도 목소리 값이 감", late and float(late[0].get("own_match") or 0) > 0.7 and "screen" not in late[0], late)


@scene
def stop_in_the_middle():
    need_voice()
    since = int(time.time() * 1000)
    before = kept()
    settings()
    tap(reach("내 목소리를 익혔어요"))
    mine = on("내 목소리를 익혔어요", 8) or {}
    check("익힌 뒤에는 다시 익히기와 지우기가 있음", mine.get("first") == "다시 익히기" and mine.get("second") == "지우기", mine)
    hit("first")
    on("내 목소리 익히기", 6)
    hit("first")
    read(1, "read1")
    on("2/6", 12)
    hit("second")
    stopped = on("내 목소리 익히기", 6)
    check("그만두면 처음 화면으로 돌아감", stopped, page())
    row = until(lambda: learnt(since), 8, 0.5)
    check("그만둔 것이 기록에 남고, 익혀 둔 목소리는 그대로임", row and row[-1]["result"] == "stopped" and kept() == before, row)
    hit("first")
    read(1, "read1")
    home()
    time.sleep(2)
    check("읽다가 화면을 나가면 멈춤", len(until(lambda: len(learnt(since)) > 1 and learnt(since), 8, 0.5) or []) == 2 and kept() == before, learnt(since))
    settled()
    t = Chat("n5_after_stop", "answer")
    t.call("wake2")
    t.say("today")
    t.end()
    check("그만둔 뒤에는 다시 부르는 말을 들음", "say_answer" in t.said, t.said)


@scene
def erase():
    need_voice()
    since = int(time.time() * 1000)
    settings()
    tap(reach("내 목소리를 익혔어요"))
    on("내 목소리를 익혔어요", 8)
    hit("second")
    gone = on("내 목소리 익히기", 6) or {}
    check("지우면 지웠다고 나옴", gone.get("note") == "익힌 목소리를 지웠어요", gone)
    row = until(lambda: learnt(since), 6, 0.5)
    check("폰에서도 지워지고 기록에 남음", not kept() and row and row[-1] == {"result": "erased"}, [kept()[:60], row])
    home()


@scene
def on_lock():
    lock()
    t = Chat("n6_locked", "change")
    t.call()
    t.say("move")
    t.wait("answering")
    shown = card()
    check("잠긴 화면의 물음에도 목소리 익히기로 가는 글이 있음", locked() and "목소리 익히기" in shown.get("learn", ""), shown)
    press("learn", seen=True)
    time.sleep(2.5)
    shot("n6_locked_pin")
    check("잠긴 화면에서는 익히기 화면이 안 열리고 잠금부터 풀라고 함", locked() and "title" not in page(), texts()[:8])
    enter_pin()
    opened = on("내 목소리 익히기", 8)
    check("잠금을 풀면 열림", opened and not locked(), opened or texts()[:8])
    t.end()
    shell("input keyevent 4")
    no_lock()


@scene
def once_more():
    forget()
    steps = learn_all()
    check("지운 뒤 다시 익힐 수 있음", all(steps) and kept(), steps)
    hit("first")
    home()
    pid = shell(f"pidof {APP}")
    shell(f"am force-stop {APP}")
    time.sleep(1)
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(5)
    home()
    settled(30)
    t = Chat("n7_restarted", "change", "permit")
    t.call()
    t.say("ask_mine")
    t.say("yes_mine")
    t.end()
    check("앱이 다시 켜져도 익힌 목소리를 기억함", pid != shell(f"pidof {APP}") and "say_changed" in t.said, [t.said, t.replies()])


errors()
finish()
