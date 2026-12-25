from bells import *

WHY = "다른 화면을 띄울 수 없어서 못 열었어요."
TELL = {"say": "내일은 도서관에 책을 돌려주는 일 하나예요.", "wav": "say_tomorrow"}

start()


def deed(*acts, **more):
    turn = {k: more.pop(k) for k in ("say", "wav", "note", "listen_ms") if k in more}
    return {"kind": "deed", "turn": turn, "do": {"acts": [{"tries": one if isinstance(one, list) else [one]} for one in acts], **more}}


def door():
    return {"act": "open", "app": MUSIC, "url": "qamusic:second"}


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def opened(since, part=""):
    return [one for one in music(since, "opened") if part in one[0]]


def pressed(since):
    return [what for what, _ in music(since) if what.startswith("pressed")]


def results(t):
    got = log("acts", t.since)
    return [one["result"] for one in got[-1]["acts"]] if got else None


def spoken(name, move, sound, wait=4.0, before=None):
    for n in (1, 2, 3):
        if before:
            before()
        since = up()
        t = Chat(f"{name}_{n}", "ignored")
        t.call()
        t.say(f"m_{sound}_{n}", once=True)
        t.wait("waiting", "resting", "off")
        time.sleep(wait)
        t.end()
        if row(t).get("move") == move:
            return t, since, n
        info(f"{sound} {n} 은 폰이 스스로 못 알아들음", [row(t), len(t.turns())])
    return t, since, 0


@scene
def the_book():
    look = lambda: re.search(r'"version":\s*"([^"]+)"', shell(f"run-as {APP} cat no_backup/moves.json"))
    kept = until(look, 12, 1)
    if not kept:
        t = Chat("w0_first", "answer")
        t.call()
        t.say("today")
        t.end()
        kept = until(look, 12, 1)
    check("서버가 준 말 묶음을 간직함", kept and kept[1] == "7.0-qa", kept and kept[1])


@scene
def phone_hears_next():
    access(True)
    overlay(True)
    t, since, nth = spoken("w1_next", "next", "next", before=lambda: (no_music(), tune(), time.sleep(1.5)))
    r = row(t)
    check("음악이 나올 때 '다음 곡'은 서버 없이 폰이 바로 한 번만 넘김", nth and not t.turns() and pressed(since) == ["pressed next"], [nth, pressed(since), len(t.turns()), r])
    check("말이 끝나면 다음 노래가 이어짐", playing(since) == "sounding 1", music(since))
    info("말이 끝난 때부터 넘기기까지(ms), 노래가 바뀐 것을 본 때까지(ms)", [r.get("move_ms"), r.get("song_ms")])


@scene
def server_says_next():
    no_music()
    tune()
    time.sleep(1.5)
    since = up()
    t = Chat("w2_server_next", deed(key("next"), note="다음 곡", sound="done"))
    t.call()
    t.say("today")
    t.wait("waiting", "resting", "off")
    time.sleep(4)
    t.end()
    check("서버가 시킨 다음 곡도 한 번만 넘기고 ok 로 알림", pressed(since) == ["pressed next"] and results(t) == ["ok"], [pressed(since), log("acts", t.since)])
    check("그 뒤에 다음 노래가 이어짐", playing(since) == "sounding 1", music(since))
    sent = (t.turns() or [{}])[0]
    can = sent.get("can") or ""
    check("서버가 받는 값에 할 수 있는 것과 음악이 나오고 있던 것이 들어 있음", sent.get("acts") == "1" and "titles" in can and "overlay" in can and sent.get("music_on") == "1" and sent.get("music_app") == MUSIC, {k: sent.get(k) for k in ("acts", "can", "music_on", "music_app", "apps", "clocks")})


@scene
def phone_hears_louder():
    no_music()
    tune()
    shell("cmd audio set-volume 3 6")
    time.sleep(1.2)
    before = loudness()
    t, since, nth = spoken("w3_louder", "louder", "louder", wait=2)
    check("'소리 키워 줘'는 폰이 바로 소리를 키움", nth and not t.turns() and loudness() > before, [nth, before, loudness(), row(t)])


@scene
def phone_tells_the_song():
    no_music()
    tune()
    time.sleep(1.2)
    t, since, nth = spoken("w4_song", "playing", "song", wait=4)
    read = [one["text"] for one in log("say", t.since)]
    check("'이 노래 뭐야'는 폰이 제목을 찾아 읽어 줌", nth and read == ["가수 하나의 첫째 노래예요"] and "say_unknown" in t.said, [nth, read, t.heard])
    check("읽고 나면 음악이 이어짐", playing(since) == "sounding 0" and not pressed(since), music(since))


@scene
def phone_hears_pause():
    no_music()
    tune()
    time.sleep(1.2)
    t, since, nth = spoken("w5_pause", "pause", "pause", wait=6, before=lambda: playing() == "quiet" and tune())
    check("'음악 멈춰 줘' 뒤에는 말이 끝나도 음악이 안 나옴", nth and playing(since) == "quiet", [nth, pressed(since), music(since)])


@scene
def phone_plays_again():
    def paused():
        no_music()
        tune(silent=True)
        time.sleep(1.5)

    t, since, nth = spoken("w14_play", "play", "play", before=paused)
    early, drop, sure = (log(kind, t.since) for kind in ("early", "drop", "sure"))
    check("음악이 멈춰 있을 때 '노래 틀어 줘'는 폰이 바로 한 번만 틂", nth and pressed(since) == ["pressed play"] and playing(since) == "sounding 0" and not t.turns(), [nth, pressed(since), music(since), len(t.turns()), row(t)])
    check("귀를 기다리지 않고 먼저 보낸 말은 버리고, 서버가 답하지 않게 함", len(early) == len(drop) and not sure and not [n for n in t.after("ready") if n != "working"], [early, drop, sure, t.heard])


@scene
def timer_by_voice():
    no_music()
    t = Chat("w6_timer", deed(timer("w1", 40, "라면"), **TELL))
    t.call()
    t.say("today")
    t.end()
    at = due("w1")
    check("말로 시킨 타이머가 맞춰지고 ok 로 알림", at and results(t) == ["ok"] and "say_tomorrow" in t.said, [at, results(t), t.said])
    wait_ring(at)
    check("제때 울림", ringing()["front"], ringing())
    time.sleep(3)
    for n in (1, 2, 3):
        t = Chat(f"w7_off_{n}", "ignored")
        t.call()
        t.say(f"m_off_{n}", once=True)
        t.wait("waiting", "resting", "off")
        time.sleep(3)
        t.end()
        info("대화하는 동안 들린 울림", beats(t.x))
        if not ringing()["up"]:
            break
        info(f"off {n} 은 폰이 스스로 못 알아들음", row(t))
    check("울리는 동안 '알람 꺼 줘'라고 하면 폰이 바로 끔", not ringing()["up"] and clocks() == ([], []) and row(t).get("move") == "clock_stop" and not t.turns(), [n, clocks(), row(t), len(t.turns())])
    off()


@scene
def ring_while_talking():
    ended(do(timer("w2", 18, "계란")))
    at = due("w2")
    leave(at, -7)
    t = Chat("w8_ring_in_talk", "tomorrow", "ignored")
    t.call()
    t.say("today")
    front = until(lambda: ringing()["front"], 15, 0.2)
    t.end()
    rung_at = [a for a, loud_ in beats(t.x) if loud_ > 1500]
    first = t.said.get("say_tomorrow", (0, 0))[0]
    end = first + long_of("say_tomorrow")
    check("답을 읽는 동안에는 울림이 섞이지 않고, 말이 다 끝나면 울림", front and first and rung_at and rung_at[0] > end - 0.2, [rung_at, round(first, 1), round(end, 1), t.marks])
    off()


@scene
def cooking_and_timer():
    ended(do(timer("w3", 30, "두부")))
    at = due("w3")
    t = Chat("w9_cooking", "recipe", deed({"act": "clock_stop"}), "recipe_over")
    t.call()
    t.say("today")
    began = until(lambda: "레시피" in words(), 20, 0.1) and t.rec.now()
    wait_ring(at)
    leave(at, 5)
    mic("today")
    t.mark("알람 꺼 줘")
    until(lambda: results(t), 12, 0.2)
    time.sleep(3)
    still, up_ = words(), ringing()["up"]
    mic("today")
    t.mark("그만")
    t.end()
    rung_at = [round(t.rec.first + a + clock_gap() - at, 1) for a, loud_ in beats(t.x) if loud_ > 1500]
    check("레시피를 읽어 주며 듣는 중에도 타이머가 제때 울림", began and rung_at and -0.5 <= rung_at[0] <= 2.5, [rung_at[:8], began, t.heard])
    check("서버가 알람만 끄라고 하면 울림은 멎고 레시피는 이어짐", not up_ and "레시피" in still and results(t) == ["ok"], [up_, still, log("acts", t.since)])
    off()


@scene
def off_on_the_lock_screen():
    lock()
    for n in (1, 2, 3):
        ended(do(timer(f"w4{n}", 9, "빨래")))
        at = due(f"w4{n}")
        wait_ring(at)
        time.sleep(3)
        shown = top()
        if n == 1:
            shot("w13_lock_ring")
        t = Chat(f"w13_lock_{n}", "ignored")
        t.call()
        shot(f"w13_lock_talk_{n}")
        t.say(f"m_off_{n}", once=True)
        t.wait("waiting", "resting", "off")
        time.sleep(3)
        t.end()
        if not ringing()["up"]:
            break
        info(f"off {n} 은 폰이 스스로 못 알아들음", row(t))
        off()
    after = top()
    check("잠긴 화면에서 울릴 때도 말로 바로 꺼지고, 끄는 화면이 닫히고, 잠금은 그대로", "ClockRingActivity" in shown and not ringing()["up"] and row(t).get("move") == "clock_stop" and "ClockRingActivity" not in after and locked(), [n, shown, after, row(t), locked()])
    no_lock()
    off()


@scene
def opens():
    overlay(True)
    home()
    since = up()
    t = Chat("w10_open", deed(door(), sound="done", **TELL))
    t.call()
    t.say("today")
    until(lambda: opened(since), 15, 0.2)
    time.sleep(1)
    where = top()
    t.end()
    check("허락이 켜져 있으면 말로 시킨 앱이 바로 열림", opened(since, "qamusic:second") and MUSIC in where and results(t) == ["ok"], [where, results(t), opened(since)])
    home()


@scene
def cannot_open():
    overlay(False)
    home()
    since = up()
    t = Chat("w11_blocked", deed(door(), note="시험 뮤직 여는 중", sound="done"), flow={"did": WHY, "needs": ["overlay"]})
    t.call()
    t.say("today")
    until(lambda: log("acts", t.since), 15, 0.1)
    time.sleep(0.6)
    left = [one for one in notices() if one["channel"] == "act_open"]
    open_card()
    shown = card()
    shot("w11_blocked")
    press("need_first", True)
    time.sleep(2.5)
    where, seen = top(), [n["text"] for n in nodes() if n.get("text")]
    shot("w11_switch")
    back()
    t.end()
    check("허락이 꺼져 있으면 못 열었다고 알리고 눌러서 여는 알림을 남김", results(t) == ["blocked"] and not opened(since) and len(left) == 1, [results(t), left])
    check("답 화면에 까닭과 켜는 단추가 보임", shown.get("title") == WHY and shown.get("need_first") == "다른 앱 위에 표시 켜기", shown)
    check("단추를 누르면 켜는 줄이 바로 보임", "VoiceSettingsActivity" in where and "음악, 앱 열기, 전화" in seen and "다른 앱 위에 표시" in seen, [where, seen[:12]])
    overlay(True)
    home()


@scene
def locked_open():
    overlay(True)
    home()
    lock()
    since = up()
    t = Chat("w12_locked", deed(door(), sound="done", **TELL))
    t.call()
    t.say("today")
    t.wait("waiting", "resting", "off")
    time.sleep(2)
    early = opened(since)
    unlock()
    got = until(lambda: opened(since, "qamusic:second"), 10, 0.2)
    time.sleep(1)
    where = top()
    t.end()
    check("잠겨 있으면 기다렸다가 풀면 열림", not early and got and MUSIC in where and results(t) == ["ok"], [early, got, where, results(t)])
    no_lock()
    home()


problems()
errors()
finish()
