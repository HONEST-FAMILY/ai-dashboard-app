from sounds import kitchen
from act import *

GONE = "그 앱이 폰에 없어요."
WHY = "다른 화면을 띄울 수 없어서 못 열었어요."
SWITCH = "다른 앱 위에 표시 켜기"
TELL = {"say": "내일은 도서관에 책을 돌려주는 일 하나예요.", "wav": "say_tomorrow"}
kitchen("qa_kitchen", 9)
start()
access(True)
overlay(True)


def deed(*acts, **more):
    turn = {k: more.pop(k) for k in ("say", "wav", "note", "listen_ms") if k in more}
    return {"kind": "deed", "turn": turn, "do": {"acts": [{"tries": one if isinstance(one, list) else [one]} for one in acts], **more}}


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def door():
    return {"act": "open", "app": MUSIC, "url": "qamusic:second"}


def pressed(since):
    return [what for what, _ in music(since) if what.startswith("pressed")]


def opened(since):
    return [at for what, at in music(since, "opened")]


def results(t):
    return [[a["result"] for a in one["acts"]] for one in log("acts", t.since)]


def up_gap():
    a = time.time()
    u = float(shell("cat /proc/uptime").split()[0])
    return u - (a + time.time()) / 2


def song_on():
    no_music()
    tune()
    time.sleep(1.5)
    return up()


def chime(x):
    tone, w, n = level(x, 1567), int(RATE * 0.03), int(RATE * 0.01)
    whole = np.array([np.sqrt(np.mean(x[i * n:i * n + w] ** 2)) for i in range(len(tone))])
    pure = (tone > 60) & (tone > 0.78 * np.maximum(whole, 1))
    at = [i for i in range(len(pure) - 5) if pure[i:i + 5].all() and not pure[i - 1]]
    return [round(i * 0.01 - 0.08, 2) for i in at]


def short_only(t):
    return len(chime(t.x)) == 1 and not [n for n in t.after("ready") if n != "working"]


def left_with(part):
    return [r for r in notices() if r["channel"] == "voice_result" and part in r["title"] + r["text"]]


@scene
def phone_does_it():
    for n in (1, 2, 3):
        since = song_on()
        t = Chat(f"d1_next_{n}")
        t.call()
        t.say(f"m_next_{n}", once=True)
        t.wait("waiting", "resting", "off")
        open_card()
        shown = card()
        shot(f"d1_next_{n}")
        back()
        time.sleep(3)
        t.end()
        r = row(t)
        if r.get("move") == "next":
            break
        info(f"next {n} 은 폰이 스스로 못 알아들음", r)
    check("폰이 알아들은 음악 말은 서버로 보내지 않고 바로 함", not t.turns() and pressed(since) == ["pressed next"], [t.turns(), music(since)])
    check("말 대신 짧은 소리 하나만 냄", short_only(t), [t.heard, chime(t.x)])
    check("미리 보낸 것이 있으면 버림", len(log("early", t.since)) == len(log("drop", t.since)) and not log("sure", t.since), [log("early", t.since), log("drop", t.since)])
    check("기록에 무엇을 언제 했는지 남음", r.get("result") == "move" and r.get("move") == "next" and 0 < (r.get("move_ms") or 0) < 1500 and r.get("song_ms") is not None, r)
    check("화면에 했다고 한 줄 보임", shown.get("title") == "네, 했어요", shown)
    rang, new = chime(t.x), [a for tone, a, _ in tones(t.x) if tone == 1]
    back_at = round(new[0] - rang[0] - long_of_clip("done"), 2) if rang and new else None
    check("소리가 끝나면 다음 노래가 바로 이어짐", back_at is not None and back_at < 1.2, [back_at, tones(t.x)])
    home()


@scene
def server_when_not_music():
    no_music()
    t = Chat("d2_no_music", "answer")
    t.call()
    t.say("m_next_1")
    t.end()
    sent = t.turns()
    check("음악이 나오고 있지 않았으면 '다음 곡'도 서버로 보냄", len(sent) == 1 and "say_answer" in t.said and not chime(t.x) and not row(t).get("move"), [sent, t.said, row(t)])
    can = (sent or [{}])[0].get("can") or ""
    check("할 수 있는 것을 서버에 알림", sent and sent[0].get("acts") == "1" and "overlay" in can and "titles" in can and not sent[0].get("music_on"), sent)
    since = song_on()
    t = Chat("d3_not_a_move", "answer")
    t.call()
    t.say("v/h3")
    t.end()
    sent = t.turns()
    check("음악 말이 아니면 서버로 보내고, 음악이 나오고 있었다고 알림", len(sent) == 1 and "say_answer" in t.said and sent[0].get("music_on") == "1" and not pressed(since), [sent, t.said, pressed(since)])
    no_music()
    home()


@scene
def server_asks():
    since = song_on()
    t = Chat("d4_done", "next_song")
    t.call()
    t.say("today")
    t.wait("answering", "waiting")
    open_card()
    shown = card()
    shot("d4_done")
    t.end()
    check("서버가 시킨 일을 하고 결과를 알림", results(t) == [["ok"]] and log("acts", t.since)[0]["right"] and pressed(since) == ["pressed next"], [log("acts", t.since), pressed(since)])
    check("할 말이 없으면 짧은 소리만 냄", short_only(t), [t.heard, chime(t.x)])
    check("무엇을 했는지 화면에 짧은 글로 보임", shown.get("title") == "다음 곡", shown)
    check("그 글은 알림으로 안 남고 소리로도 안 읽음", not left_with("다음 곡") and not log("say", t.since) and not log("speech", t.since), [left_with("다음 곡"), log("speech", t.since)])
    back()
    no_music()
    home()
    since = up()
    t = Chat("d5_open", deed(door(), when="unlocked", for_s=60, **TELL))
    t.call()
    t.say("today")
    until(lambda: opened(since), 25, 0.2)
    t.end()
    ran = opened(since)[0] / 1000 - up_gap() - t.rec.first if opened(since) else 0
    end = t.said.get("say_tomorrow", (999, 0))[0] + long_of("say_tomorrow")
    check("할 말이 있으면 다 읽고 나서 함", ran and "say_tomorrow" in t.said and ran > end - 0.4, [round(ran, 2), round(end, 2), results(t)])
    home()


@scene
def server_asks_and_it_fails():
    none = {"act": "launch", "app": "com.example.nowhere"}
    t = Chat("d6_failed", deed(none, note="없는 앱 여는 중", sound="done"), flow={"did": GONE})
    t.call()
    t.say("today")
    t.end()
    ids = [c["id"] for c in log("acts", t.since)]
    open_card(max(ids) if ids else 0)
    shown = card()
    back()
    check("못 했으면 했다는 소리를 내지 않고 까닭을 읽어 줌", results(t) == [["no_app"]] and not chime(t.x) and "say_unknown" in t.said and log("say", t.since), [results(t), t.said, log("say", t.since)])
    check("화면에도 까닭이 보이고 알림은 안 남김", shown.get("title") == GONE and not shown.get("need_first") and not left_with("폰에 없어요"), [shown, left_with("폰에 없어요")])
    t = Chat("d7_failed_quiet", deed(none, note="없는 앱 여는 중", sound="done"), flow={"did": GONE, "say": 503})
    t.call()
    t.say("today")
    t.end()
    heard_for = loud(t.x, t.at("today") + 2.5, len(t.x) / RATE)
    check("서버 목소리가 안 오면 폰 목소리로 읽어 줌", not chime(t.x) and heard_for > 0.8, [t.said, heard_for])


@scene
def switch_is_off():
    overlay(False)
    home()
    t = Chat("d11_switch", deed(door(), note="시험 뮤직 여는 중", sound="done"), flow={"did": WHY, "needs": ["overlay"]})
    t.call()
    t.say("today")
    until(lambda: log("acts", t.since), 15, 0.1)
    time.sleep(0.6)
    open_card()
    shown = card()
    shot("d11_switch")
    left, buttons = left_with(WHY), actions("2935")
    press("need_first", True)
    time.sleep(1.5)
    where = top()
    back()
    t.end()
    check("스위치가 꺼져 못 했으면 화면에 까닭과 켜는 단추가 보임", results(t) == [["blocked"]] and shown.get("title") == WHY and shown.get("need_first") == SWITCH, [results(t), shown])
    check("단추를 누르면 설정 화면이 열림", "VoiceSettingsActivity" in where, where)
    info("못 했다는 알림과 단추", [left, buttons])
    overlay(True)
    ids = [c["id"] for c in log("acts", t.since)]
    open_card(max(ids) if ids else 0)
    again = card()
    back()
    check("켜고 나면 단추가 사라짐", again.get("title") == WHY and not again.get("need_first"), again)
    shell(f"pm revoke {APP} android.permission.CALL_PHONE")
    time.sleep(3)
    wake_app()
    settled(40)
    t = Chat("d12_call", deed({"act": "call", "number": "01055550147", "name": "박서준 과장"}, note="전화 거는 중", sound="done"), flow={"did": "전화 걸기를 허락해 주셔야 걸 수 있어요.", "needs": ["calls"]})
    t.call()
    t.say("today")
    until(lambda: log("acts", t.since), 15, 0.1)
    time.sleep(0.6)
    open_card()
    shown = card()
    shot("d12_call")
    back()
    t.end()
    shell(f"pm grant {APP} android.permission.CALL_PHONE")
    check("전화 걸기가 꺼졌을 때 통화 기록이 아니라 전화 걸기 단추가 보임", results(t) == [["not_allowed"]] and shown.get("need_first") == "전화 걸기 허용하기", [results(t), shown])


@scene
def cooking():
    t = Chat("d8_cooking", "recipe", "recipe_step", "empty", "recipe_over")
    t.call()
    t.say("today")
    t.wait("answering")
    until(lambda: "레시피" in words(), 20, 0.1)
    time.sleep(long_of("say_list") + 1.5)
    first, buttons = words(), actions("2930")
    seen = set()
    noise_at = int(time.time() * 1000)
    noise = threading.Thread(target=mic, args=["qa_kitchen"], daemon=True)
    noise.start()
    while noise.is_alive():
        seen.add(words())
        time.sleep(0.2)
    sent = log("early", noise_at) + [c for c in log("voice", noise_at) if "file" in c]
    check("레시피를 읽는 동안 알림에 [그만]이 있음", "레시피" in first and "그만" in buttons, [first, buttons])
    check("부엌 소리에는 알림이 바뀌지 않고 아무것도 보내지 않음", seen == {first} and not sent, [seen, sent])
    mic("today")
    t.mark("다음")
    until(lambda: len(t.turns()) == 2, 10, 0.1)
    time.sleep(long_of("say_tomorrow") + 3.5)
    mic("today")
    t.mark("딴말")
    until(lambda: len(t.turns()) == 3, 10, 0.1)
    time.sleep(4)
    still = words()
    mic("today")
    t.mark("그만")
    until(lambda: len(t.turns()) == 4, 10, 0.1)
    t.end()
    got = t.turns()
    check("부르지 않아도 이어서 듣고, 요리하는 중이라고 알림", len(got) == 4 and [c.get("cooking") for c in got] == [None, "1", "1", "1"] and len({c["talk"] for c in got}) == 1, got)
    check("다음 단계를 읽고, 딴말에는 아무 말 없이 계속 듣고, 그만하면 끝남", "say_list" in t.said and "say_tomorrow" in t.said and "say_thanks" in t.said and "레시피" in still and t.over, [t.heard, still])
    check("끝나면 알림이 돌아옴", "말하기" in actions("2930") and "레시피" not in words(), [actions("2930"), words()])


@scene
def cooking_stopped():
    t = Chat("d9_stop", "recipe")
    t.call()
    t.say("today")
    until(lambda: "레시피" in words(), 20, 0.1)
    time.sleep(long_of("say_list") + 2)
    shell("cmd statusbar expand-notifications")
    time.sleep(1.2)
    stop = reveal("그만", "헤이 어니스트")
    shot("d9_stop")
    tap(stop)
    over = until(lambda: phase() == "waiting", 6, 0.2)
    shell("cmd statusbar collapse")
    t.end()
    check("알림의 [그만]을 누르면 레시피 듣기가 끝남", stop and over, [bool(stop), words()])


@scene
def cooking_quiet():
    t = Chat("d10_quiet", "recipe")
    t.call()
    t.say("today")
    t.end(80)
    lasted = round(t.at("waiting/resting/off") - t.said.get("say_list", (0, 0))[0] - long_of("say_list"), 1)
    check("말이 없으면 정한 시간 뒤에 조용히 끝남", 22 < lasted < 31 and not t.after("say_list"), [lasted, t.heard])


problems()
errors()
finish()
