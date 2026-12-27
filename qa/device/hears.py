from chat import *
from sounds import line

line("qa_today", "today")
line("qa_breath_next", 1800, "wake1", 120, "m_next_1")
begin()
SHORT = {"kind": "tomorrow", "delay": 800, "listen_ms": 0}
SAID = [("today", "일정"), ("tomorrow", "내일 일정"), ("add", "일정 넣기"), ("order", "이슈"), ("yes", "응"), ("e_stop", "그만"), ("e_next", "다음"), ("e_step", "다음 단계"), ("e_week", "다음 주 일정"), ("e_singer", "가수 노래"), ("e_tv", "티비 소리"), ("e_instead", "노래 말고 일정")]


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


GAP = clock_gap()


def ear(since):
    got = []
    for one in shell("logcat -d -v epoch -s QaEar:I | grep QaEar | tail -60").split("\n"):
        m = re.match(r"\s*(\d+\.\d+)", one)
        if m and float(m[1]) - GAP >= since / 1000 - 0.3 and " hear " in one:
            got.append(one.split(" hear ", 1)[-1].strip())
    return got


def music(on):
    if on:
        shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300")
        time.sleep(3)
    else:
        shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")
        time.sleep(1)


def slow(ms):
    shell(f"run-as {APP} sh -c 'mkdir -p files; {f'echo {ms} > files/qa-slow-ear' if ms else 'rm -f files/qa-slow-ear'}'")


def chime(x):
    tone, w, n = level(x, 1567), int(RATE * 0.03), int(RATE * 0.01)
    whole = np.array([np.sqrt(np.mean(x[i * n:i * n + w] ** 2)) for i in range(len(tone))])
    pure = (tone > 60) & (tone > 0.78 * np.maximum(whole, 1))
    at = [i for i in range(len(pure) - 5) if pure[i:i + 5].all() and not pure[i - 1]]
    return [round(i * 0.01 - 0.08, 2) for i in at]


def talk(name, sound):
    for n in (1, 2):
        t = Chat(f"{name}_{n}", SHORT)
        t.woke = t.call()
        if t.woke:
            t.say(sound, once=True)
        t.end(spare=0.6)
        until(lambda: t.turns() or row(t), 8, 0.4)
        if t.turns() or row(t).get("move"):
            break
        info("폰이 말을 못 들어 한 번 더", [sound, t.marks, row(t), ear(t.since)])
    return t


helper()
shell(f"cmd notification allow_listener {APP}/{APP}.ChatNotificationListener")
info("알림 보기", shell("settings get secure enabled_notification_listeners"))


@scene
def not_about_music():
    music(True)
    seen = []
    for sound, what in SAID:
        t = talk(f"h1_{sound}", sound)
        sent = t.turns()
        seen.append([what, len(sent), row(t).get("move"), (sent or [{}])[0].get("music_on"), ear(t.since)])
        info("음악이 나오는 동안 [말, 서버로 간 수, 폰이 한 일, 음악, 귀]", seen[-1])
    music(False)
    check("음악이 나오는 동안에도 음악 말이 아니면 폰이 가로채지 않음", not [s for s in seen if s[2]], seen)
    check("그런 말은 모두 서버로 감", all(s[1] == 1 for s in seen if s[0] != "응"), [s for s in seen if s[1] != 1])
    check("그 말들을 귀가 실제로 들었음", sum(bool(s[4]) for s in seen) >= len(SAID) - 1, [s for s in seen if not s[4]])


@scene
def not_about_music_in_quiet():
    music(False)
    seen = []
    for sound, what in (("yes", "응"), ("e_stop", "그만"), ("e_next", "다음"), ("e_next_one", "다음 거")):
        t = talk(f"h2_{sound}", sound)
        seen.append([what, len(t.turns()), row(t).get("move"), ear(t.since)])
    check("조용할 때 '그만', '다음', '다음 거'는 모두 서버로 감", all(s[1] == 1 for s in seen if s[0] != "응"), seen)
    check("조용할 때 그 말들을 폰이 가로채지 않음", not [s for s in seen if s[2]], seen)


@scene
def about_music():
    seen = []
    for sound in ("m_next_1", "m_next_2", "m_next_3", "e_song"):
        music(True)
        t = talk(f"h3_{sound}", sound)
        r = row(t)
        seen.append([sound, len(t.turns()), r.get("move"), r.get("move_ms"), len(log("early", t.since)), len(log("drop", t.since)), ear(t.since)])
        info("음악 말 [소리, 서버로 간 수, 폰이 한 일, 걸린 ms, 미리 보낸 것, 버린 것, 귀]", seen[-1])
    music(False)
    check("'다음 곡'은 폰이 알아듣거나, 아니면 서버로 감", all((s[2] == "next" and not s[1]) or (not s[2] and s[1] == 1) for s in seen), seen)
    check("네 번 가운데 두 번 넘게 폰이 바로 알아들음", sum(s[2] == "next" for s in seen) >= 2, seen)


@scene
def play_in_quiet():
    music(False)
    seen = []
    for n in range(3):
        t = talk(f"h7_play{n}", "e_play")
        r, early, drop = row(t), log("early", t.since), log("drop", t.since)
        seen.append([len(t.turns()), r.get("move"), r.get("move_ms"), r.get("early"), len(early), len(drop), "say_tomorrow" in t.said, ear(t.since)])
        info("조용할 때 '노래 틀어 줘' [서버로 간 수, 폰이 한 일, 걸린 ms, 미리 보낸 것, 서버가 받은 것, 버린 것, 답을 읽었나, 귀]", seen[-1])
    check("조용할 때 '노래 틀어 줘'는 폰이 하고, 미리 보낸 것은 버려서 두 번 하지 않음", sum(s[1] == "play" for s in seen) >= 2 and all((s[1] == "play" and not s[0] and s[4] == s[5] and not s[6]) or (not s[1] and s[0] == 1) for s in seen), seen)


@scene
def heard_after_sending():
    seen = []
    for on, sound, want in ((True, "m_next_1", "next"), (True, "m_next_2", "next"), (True, "m_next_3", "next"), (False, "e_play", "play"), (False, "e_play", "play")):
        music(on)
        slow(500)
        t = talk(f"h8_{sound}", sound)
        r, early, drop = row(t), log("early", t.since), log("drop", t.since)
        seen.append([sound, want, r.get("move"), len(t.turns()), len(early), len(drop), len(log("sure", t.since)), [n for n in t.after("ready") if n == "say_tomorrow"], len(chime(t.x)), ear(t.since)])
        info("보낸 뒤에 귀가 알아들음 [소리, 바라는 것, 폰이 한 일, 서버로 간 수, 미리 보낸 것, 버린 것, 확실하다고 한 것, 읽은 답, 짧은 소리, 귀]", seen[-1])
    slow(0)
    music(False)
    did, passed = [s for s in seen if s[2]], [s for s in seen if not s[2]]
    check("벌써 서버로 보낸 뒤에 귀가 알아들으면 보낸 것을 버리고 답은 하지 않음", sum(s[4] >= 1 for s in did) >= 2 and all(s[2] == s[1] and not s[3] and s[4] == s[5] and not s[6] and not s[7] for s in did), seen)
    check("그때도 한 번만 하고 짧은 소리도 한 번만 냄", all(s[8] == 1 for s in did), [[s[0], s[8]] for s in seen])
    check("귀가 못 알아들은 말은 서버만 한 번 답함", all(s[3] == 1 and len(s[7]) == 1 and not s[8] for s in passed), passed)


@scene
def heard_too_late():
    seen = []
    for on, sound in ((True, "m_next_1"), (True, "m_next_2"), (False, "e_play")):
        music(on)
        slow(2600)
        t = talk(f"h9_{sound}", sound)
        r = row(t)
        seen.append([sound, r.get("move"), len(t.turns()), len(log("early", t.since)), len(log("drop", t.since)), len(t.times("say_tomorrow")), len(chime(t.x)), ear(t.since)])
        info("답을 받기로 한 뒤에 귀가 알아들음 [소리, 폰이 한 일, 서버로 간 수, 미리 보낸 것, 버린 것, 읽은 답, 짧은 소리, 귀]", seen[-1])
        time.sleep(1.5)
    slow(0)
    music(False)
    check("귀가 너무 늦으면 서버만 하고 폰은 안 함", all(not s[1] and s[2] == 1 and s[5] == 1 and not s[6] for s in seen), seen)


@scene
def next_in_one_breath():
    seen = []
    for n in range(2):
        music(True)
        t = Chat(f"h10_breath{n}", SHORT)
        mic("qa_breath_next")
        t.mark("불렀음")
        time.sleep(2.5)
        t.end(spare=0.6)
        until(lambda: t.turns() or row(t), 8, 0.4)
        r = row(t)
        seen.append([r.get("move"), r.get("move_ms"), len(t.turns()), len(log("early", t.since)), len(log("drop", t.since)), "ready" in t.said, "say_tomorrow" in t.said, ear(t.since)])
        info("붙여 말한 '다음 곡' [폰이 한 일, 걸린 ms, 서버로 간 수, 미리 보낸 것, 버린 것, '네'를 했나, 답을 읽었나, 귀]", seen[-1])
    music(False)
    check("'헤이 어니스트 다음 곡'처럼 붙여 말해도 폰과 서버가 함께 하지 않음", all((s[0] == "next" and not s[2] and s[3] == s[4] and not s[6]) or (not s[0] and s[2] == 1) for s in seen), seen)


@scene
def next_one_while_talking():
    music(True)
    t = Chat("h4_going_on", "answer", {"kind": "tomorrow", "listen_ms": 6000}, {"kind": "tomorrow", "listen_ms": 0})
    t.call()
    t.say("qa_today")
    t.wait("answering")
    t.say("e_next_one", once=True)
    if until(lambda: len(t.turns()) == 2, 4, 0.1):
        t.wait("answering")
        t.say("m_next_1", once=True)
    t.end()
    music(False)
    sent, moves = t.turns(), [one.get("move") for one in talks(t.since)]
    check("이야기를 이어 하는 중의 '다음 거', '다음 곡'은 서버로 감", len(sent) == 3 and len({c["talk"] for c in sent}) == 1 and not any(moves), [len(sent), moves, ear(t.since), t.marks])


@scene
def recipe_with_music():
    music(True)
    t = Chat("h5_recipe", "recipe", "recipe_step", "recipe_over")
    t.call()
    t.say("qa_today")
    t.wait("answering")
    until(lambda: "레시피" in words(), 20, 0.1)
    time.sleep(long_of("say_list") + 2)
    for want, sound, after in ((2, "e_next", long_of("say_tomorrow") + 3.5), (3, "e_stop", 0)):
        for n in (1, 2):
            mic(sound)
            t.mark(sound)
            if until(lambda: len(t.turns()) == want, 8, 0.1):
                break
            info("레시피를 듣는 중에 못 들어 한 번 더 말함", [sound, words()])
        time.sleep(after)
    t.end()
    music(False)
    sent, moves = t.turns(), [one.get("move") for one in talks(t.since)]
    check("음악을 틀고 요리할 때 '다음', '그만'은 음악이 아니라 레시피로 서버에 감", [c.get("cooking") for c in sent] == [None, "1", "1"] and not any(moves), [[c.get("cooking") for c in sent], moves, ear(t.since), t.heard])
    check("레시피가 이어지고 그만하면 끝남", "say_tomorrow" in t.said and "say_thanks" in t.said and t.over, t.heard)


@scene
def yes_with_music():
    music(True)
    t = Chat("h6_yes", "change", {"kind": "changed", "listen_ms": 0})
    t.call()
    t.say("qa_today")
    t.wait("answering")
    t.say("yes_long", once=True)
    t.end()
    music(False)
    check("음악을 틀어 두고 '옮길까요?'에 '응' 하면 서버로 감", len(t.replies()) == 1 and not any(one.get("move") for one in talks(t.since)), [len(t.replies()), talks(t.since), ear(t.since)])


errors()
finish()
