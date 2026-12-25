import base64
from chat import *
from sounds import kitchen, line

line("qa_today", "today")
kitchen("qa_kitchen", 9)
begin()


def act(**how):
    raw = base64.b64encode(json.dumps(how).encode()).decode()
    return shell(f"run-as {APP} sh -c 'mkdir -p files; echo {raw} | base64 -d > files/qa-act.json; cat files/qa-act.json'")


def no_act():
    shell(f"run-as {APP} rm -f files/qa-act.json")


def did():
    return [one for one in shell("logcat -d -v epoch -s QaAct:I | grep QaAct | tail -20").split("\n") if one.strip()]


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def music(on):
    if on:
        shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300")
        time.sleep(3)
    else:
        shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")
        time.sleep(1)


def chime(x):
    tone, w, n = level(x, 1567), int(RATE * 0.03), int(RATE * 0.01)
    whole = np.array([np.sqrt(np.mean(x[i * n:i * n + w] ** 2)) for i in range(len(tone))])
    pure = (tone > 60) & (tone > 0.78 * np.maximum(whole, 1))
    at = [i for i in range(len(pure) - 5) if pure[i:i + 5].all() and not pure[i - 1]]
    return [round(i * 0.01 - 0.08, 2) for i in at]


def short_only(t):
    return len(chime(t.x)) == 1 and not [n for n in t.after("ready") if n != "working"]


def front():
    return shell("dumpsys activity activities | grep -E 'ResumedActivity' | head -3")


def left_with(part):
    return [r for r in notices() if r["channel"] == "voice_result" and part in r["title"] + r["text"]]


helper()


@scene
def phone_does_it():
    act(move="key", catch=True)
    shell("logcat -c -b main")
    music(True)
    t = Chat("d1_next")
    t.call()
    t.say("qa_today", once=True)
    t.wait("waiting", "resting", "off")
    open_card()
    shown = card()
    shot("d1_next")
    back()
    time.sleep(3)
    t.end()
    lines, r = did(), row(t)
    check("폰이 알아들은 음악 말은 서버로 보내지 않고 바로 함", not t.turns() and any("run turn=null" in one and "[key]" in one for one in lines), [t.turns(), lines])
    check("말 대신 짧은 소리 하나만 냄", short_only(t), [t.heard, chime(t.x)])
    check("미리 보낸 것이 있으면 버림", len(log("early", t.since)) == len(log("drop", t.since)) and not log("sure", t.since), [log("early", t.since), log("drop", t.since)])
    check("기록에 무엇을 언제 했는지 남음", r.get("result") == "move" and r.get("move") == "next" and 0 < (r.get("move_ms") or 0) < 1500 and r.get("song_ms") is not None, r)
    check("화면에 했다고 한 줄 보임", shown.get("title") == "네, 했어요", shown)
    tone, back_at, rang = level(t.x, 300), None, chime(t.x)
    if rang:
        end = rang[0] + long_of_clip("done")
        back_at = next((round(i * 0.01 - end, 2) for i in range(int(end * 100), len(tone)) if tone[i] > 1500), None)
    check("소리가 끝나면 음악이 바로 이어짐", back_at is not None and back_at < 1.2, back_at)
    info("영상 앱이 받은 신호", shell("logcat -d -v epoch -s QaPlayer | tail -6"))
    music(False)
    home()


@scene
def server_when_not_music():
    act(move="key", catch=True)
    t = Chat("d2_no_music", "answer")
    t.call()
    t.say("qa_today")
    t.end()
    sent = t.turns()
    check("음악이 나오고 있지 않았으면 서버로 보냄", len(sent) == 1 and "say_answer" in t.said and not chime(t.x), [sent, t.said])
    check("할 수 있는 것을 서버에 알림", sent and sent[0].get("acts") == "1" and sent[0].get("can") == "overlay,titles" and not sent[0].get("music_on"), sent)
    act(move="key", catch=True, sure=False)
    music(True)
    t = Chat("d3_not_sure", "answer")
    t.call()
    t.say("qa_today")
    t.end()
    sent = t.turns()
    check("자신이 없으면 서버로 보내고, 음악이 나오고 있었다고 알림", len(sent) == 1 and "say_answer" in t.said and sent[0].get("music_on") == "1", [sent, t.said])
    music(False)
    home()
    no_act()


@scene
def server_asks():
    act()
    shell("logcat -c -b main")
    t = Chat("d4_done", "next_song")
    t.call()
    t.say("qa_today")
    t.wait("answering", "waiting")
    open_card()
    shown = card()
    shot("d4_done")
    t.end()
    acts = log("acts", t.since)
    check("서버가 시킨 일을 하고 결과를 알림", len(acts) == 1 and acts[0]["right"] and [a["result"] for a in acts[0]["acts"]] == ["ok"], [acts, did()])
    check("할 말이 없으면 짧은 소리만 냄", short_only(t), [t.heard, chime(t.x)])
    check("무엇을 했는지 화면에 짧은 글로 보임", shown.get("title") == "다음 곡", shown)
    check("그 글은 알림으로 안 남고 소리로도 안 읽음", not left_with("다음 곡") and not log("say", t.since) and not log("speech", t.since), [left_with("다음 곡"), log("speech", t.since)])
    t = Chat("d5_open", "open_app")
    t.call()
    t.say("qa_today")
    t.end()
    lines = [one for one in did() if "[launch]" in one]
    ran = float(lines[-1].split()[0]) - clock_gap() - t.rec.first if lines else 0
    end = t.said.get("say_tomorrow", (999, 0))[0] + long_of("say_tomorrow")
    check("할 말이 있으면 다 읽고 나서 함", lines and "say_tomorrow" in t.said and ran > end - 0.4, [round(ran, 2), round(end, 2), lines])


@scene
def server_asks_and_it_fails():
    act(result="no_app")
    t = Chat("d6_failed", "next_song", flow={"did": "그 앱이 폰에 없어요."})
    t.call()
    t.say("qa_today")
    t.end()
    open_card(max(c["id"] for c in log("acts", t.since)))
    shown = card()
    back()
    check("못 했으면 했다는 소리를 내지 않고 까닭을 읽어 줌", not chime(t.x) and "say_unknown" in t.said and log("say", t.since), [t.said, log("say", t.since)])
    check("화면에도 까닭이 보이고 알림은 안 남김", shown.get("title") == "그 앱이 폰에 없어요." and not shown.get("need_first") and not left_with("폰에 없어요"), [shown, left_with("폰에 없어요")])
    t = Chat("d7_failed_quiet", "next_song", flow={"did": "그 앱이 폰에 없어요.", "say": 503})
    t.call()
    t.say("qa_today")
    t.end()
    heard_for = loud(t.x, t.at("qa_today") + 2.5, len(t.x) / RATE)
    check("서버 목소리가 안 오면 폰 목소리로 읽어 줌", not chime(t.x) and heard_for > 0.8, [t.said, heard_for])
    no_act()


@scene
def switch_is_off():
    act(result="blocked", can="titles", ms=600)
    why, turn_on = "다른 화면을 띄울 수 없어서 못 열었어요.", "다른 앱 위에 표시 켜기"
    t = Chat("d11_switch", "open_quiet", flow={"did": why, "needs": ["overlay"]})
    t.call()
    t.say("qa_today")
    until(lambda: log("acts", t.since), 12, 0.1)
    time.sleep(0.4)
    open_card()
    shown = card()
    shot("d11_switch")
    left, buttons = left_with(why), actions("2935")
    check("스위치가 꺼져 못 했으면 화면에 까닭과 켜는 단추가 보임", shown.get("title") == why and shown.get("need_first") == turn_on, shown)
    press("need_first", True)
    time.sleep(1.5)
    where = front()
    back()
    t.end()
    check("단추를 누르면 설정 화면이 열림", "VoiceSettingsActivity" in where, where)
    check("알림에도 같은 단추가 있음", len(left) == 1 and turn_on in buttons, [left, buttons])
    act(result="blocked", can="overlay,titles")
    open_card(max(c["id"] for c in log("acts", t.since)))
    again = card()
    back()
    check("켜고 나면 단추가 사라짐", again.get("title") == why and not again.get("need_first"), again)
    act(result="not_allowed", can="overlay,titles")
    t = Chat("d12_call", "open_quiet", flow={"did": "전화 걸기를 허락해 주셔야 걸 수 있어요.", "needs": ["calls"]})
    t.call()
    t.say("qa_today")
    until(lambda: log("acts", t.since), 12, 0.1)
    time.sleep(0.4)
    open_card()
    shown = card()
    back()
    t.end()
    check("전화 걸기가 꺼졌을 때 통화 기록이 아니라 전화 걸기 단추가 보임", shown.get("need_first") == "전화 걸기 허용하기", shown)
    no_act()


@scene
def cooking():
    act()
    t = Chat("d8_cooking", "recipe", "recipe_step", "empty", "recipe_over")
    t.call()
    t.say("qa_today")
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
    mic("qa_today")
    t.mark("다음")
    until(lambda: len(t.turns()) == 2, 10, 0.1)
    time.sleep(long_of("say_tomorrow") + 3.5)
    mic("qa_today")
    t.mark("딴말")
    until(lambda: len(t.turns()) == 3, 10, 0.1)
    time.sleep(4)
    still = words()
    mic("qa_today")
    t.mark("그만")
    until(lambda: len(t.turns()) == 4, 10, 0.1)
    t.end()
    got = t.turns()
    check("부르지 않아도 이어서 듣고, 요리하는 중이라고 알림", len(got) == 4 and [c.get("cooking") for c in got] == [None, "1", "1", "1"] and len({c["talk"] for c in got}) == 1, got)
    check("다음 단계를 읽고, 딴말에는 아무 말 없이 계속 듣고, 그만하면 끝남", "say_list" in t.said and "say_tomorrow" in t.said and "say_thanks" in t.said and "레시피" in still and t.over, [t.heard, still])
    check("끝나면 알림이 돌아옴", "말하기" in actions("2930") and "레시피" not in words(), [actions("2930"), words()])


@scene
def cooking_stopped():
    act()
    t = Chat("d9_stop", "recipe")
    t.call()
    t.say("qa_today")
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
    act()
    t = Chat("d10_quiet", "recipe")
    t.call()
    t.say("qa_today")
    t.end(80)
    lasted = round(t.at("waiting/resting/off") - t.said.get("say_list", (0, 0))[0] - long_of("say_list"), 1)
    check("말이 없으면 정한 시간 뒤에 조용히 끝남", 22 < lasted < 31 and not t.after("say_list"), [lasted, t.heard])
    no_act()


errors()
finish()
