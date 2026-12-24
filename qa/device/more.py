from chat import *

begin()


def change():
    return server()["changes"][-1]


def seen(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
    return (x1 + x2) // 2, (y1 + y2) // 2


def money(texts_):
    return [x for x in texts_ if x and "만 원" in x]


def bar(node):
    x, y = seen(node)
    shell(f"input swipe {x} {y} {x} {y} 900")
    time.sleep(1.2)
    return int(shell("dumpsys window windows | grep -c 'PopupWindow'") or 0)


@scene
def ask_again():
    t = Chat("m1_again", "change", "answer_again", "changed")
    t.call()
    t.say("move")
    t.say("tomorrow")
    t.wait("answering")
    open_card()
    shown = card()
    shot("m1_again")
    t.say("yes_long")
    t.end()
    sent = t.replies()
    lines = shown["rows"]
    check("딴 물음에 답하고 아까 물음을 다시 물으면, 화면에 대답과 줄, 바뀌는 것, 단추가 다 보임", "say_again" in t.said and shown.get("title", "").startswith("내일 하실 일은 도서관에") and shown["title"].endswith("옮길까요?") and lines[:1] == ["도서관에 책 돌려주기"] and "→ 12월 26일 토요일" in lines and shown.get("first") == "옮기기" and shown.get("second") == "안 하기", [t.said, shown])
    check("그다음 말은 그 물음의 대답으로 가서 바뀜", len(sent) == 2 and sent[0]["p"] == sent[1]["p"] and len(t.turns()) == 1 and "say_changed" in t.said and change()["status"] == "done", [sent, t.said, change()["status"]])
    back()


@scene
def ask_again_and_silence():
    t = Chat("m2_again_silence", "change", "answer_again")
    t.call()
    t.say("move")
    t.say("tomorrow")
    t.end()
    got = notice(2936)
    check("다시 물은 뒤 말이 없으면 그대로 둠", "say_again" in t.said and "kept" in t.said and change()["status"] == "asked", [t.said, change()["status"]])
    check("알림에도 대답이 글로 있고 단추 두 개가 있음", got and got[0]["title"] == "나 내일 뭐 해야 돼?" and got[0]["text"].startswith("내일 하실 일은 도서관에") and actions("2936") == ["옮기기", "안 하기"], [notices(), actions("2936")])


@scene
def unknown_client():
    t = Chat("m3_no_project", "no_project", "more")
    t.call()
    t.say("order")
    t.wait("answering")
    open_card()
    shown = card()
    shot("m3_no_project")
    t.say("project")
    t.end()
    check("목록에 없는 고객사면 녹음 대신 그 말을 하고 이어 들음", "say_no_project" in t.said and "which_project" not in t.said and len(t.turns()) == 2 and len(t.posts("/start")) == 1, [t.said, t.posts()])
    check("화면에도 그 말이 보임", shown.get("title") == "어느 프로젝트인지 말씀해 주세요" and "목록에 없어요" in shown.get("detail", ""), shown)
    back()


@scene
def money_goes_away():
    t = Chat("m4_money", "money_long")
    t.call()
    t.say("money")
    t.wait("answering")
    open_card()
    shown = card()
    t.end()
    check("돈 이야기는 대화하는 동안 화면에 보임", "48만 원" in shown.get("title", ""), shown)
    left = time.time()
    gone = until(lambda: not showing(), 40, 1)
    check("대화가 끝나면 화면이 저절로 닫힘", gone, f"{round(time.time() - left)}초 뒤")
    lock()
    unlock()
    check("잠갔다 풀어도 액수가 다시 나오지 않음", not showing() and not money(texts()), texts())
    shell("cmd statusbar expand-notifications")
    row = until(lambda: find("돈 이야기라서 화면에 적어 뒀어요"), 12, 1)
    unfold("돈 이야기라서 화면에 적어 뒀어요")
    tap(find("돈 이야기라서 화면에 적어 뒀어요") or row)
    again = until(lambda: "48만 원" in card().get("title", "") and card(), 8, 0.7) or card()
    check("알림을 눌러야 다시 보임", row and "48만 원" in again.get("title", ""), [bool(row), again])
    tap(spots.get("text_voice_title"))
    time.sleep(1)
    dark()
    unlock()
    time.sleep(1)
    check("보다가 화면을 끄면 다시 켜도 액수가 없음", not showing() and not money(texts()), texts())
    no_lock()


@scene
def money_after_unlock():
    lock()
    t = Chat("m5_money_locked", "money_long")
    t.call()
    t.say("money")
    t.end()
    hidden = card()
    check("잠긴 화면에는 액수가 없음", locked() and "돈 이야기" in hidden.get("title", "") and not money(texts()), hidden)
    unlock()
    shown = card()
    shot("m5_unlocked")
    check("바로 잠금을 풀면 보임", not locked() and "48만 원" in shown.get("title", ""), shown)
    dark()
    unlock()
    time.sleep(1)
    check("껐다 켜면 다시 나오지 않음", not showing() and not money(texts()), texts())
    no_lock()


@scene
def copy_words():
    turn = call("/make", {"kinds": ["draft"]})[0]
    open_card(turn)
    until(lambda: "보내 드릴게요" in card().get("title", ""), 8, 0.3)
    got = bar(spots["text_voice_title"])
    shot("m6_copy")
    check("써 준 글을 길게 누르면 복사 줄이 나옴", got > 0, got)
    back()
    back()
    lock()
    shell("input keyevent 224")
    time.sleep(1)
    open_card(turn)
    until(lambda: "보내 드릴게요" in card().get("title", ""), 8, 0.3)
    dim = bar(spots["text_voice_title"]) if spots.get("text_voice_title") else None
    check("잠긴 화면에서는 복사가 안 나옴", locked() and dim == 0, [dim, card()])
    back()
    no_lock()


@scene
def quiet_line():
    dark()
    info("다른 앱이 마이크를 끔", hush(True))
    since = shell("echo $EPOCHREALTIME")[:14]
    time.sleep(52)
    opened = reopened(since)
    info("다른 앱이 마이크를 켬", hush(False))
    t = Chat("m7_quiet", "answer")
    t.call()
    t.say("today")
    t.end()
    check("소리가 하나도 안 들어오면 마이크를 다시 열고, 그 뒤에도 부르면 들음", 1 <= opened <= 4 and "say_answer" in t.said, [opened, t.said])
    unlock()


errors()
finish()
