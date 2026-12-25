from chat import *
from sounds import R, cut, frames, kitchen, line

line("qa_today", "today")
line("qa_two", "today", 850, "tomorrow")
line("qa_breath", 1800, "wake1", 120, "today")
line("qa_breath2", 1800, "wake1", 380, "today")
kitchen("qa_kitchen", 7)
OLD = {"moves": 404, "stream": False}
begin()


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def spoken(t):
    return round(t.said["say_answer"][0] - t.at("qa_today"), 2) if "say_answer" in t.said else None


def plain(name, *script, sound="qa_today", wake="wake1", **server):
    t = Chat(name, *script, **server)
    t.woke = t.call(wake)
    if t.woke and sound:
        t.say(sound)
    t.end()
    return t


@scene
def speed():
    seen = {"new": [], "old": []}
    for way in ("new", "old", "new", "old", "new"):
        t = plain(f"k1_{way}{len(seen[way])}", {"kind": "answer", "delay": 3000}, flow=OLD if way == "old" else {})
        r, voice, early, sure = row(t), t.turns(), log("early", t.since), log("sure", t.since)
        seen[way].append([spoken(t), r.get("first_sound_ms"), r.get("answer_ms"), r.get("sure_ms"), r.get("early"), len(early), len(log("piece", t.since))])
        if way == "old":
            check("옛 서버에는 미리 보내지 않고 예전처럼 답함", "say_answer" in t.said and len(voice) == 1 and not early and not log("piece", t.since), [t.said, voice])
            continue
        whole = frames(OUT + "up/" + voice[0]["file"]) if voice else (0, False)
        check("말이 끝나기 전에 미리 보내고, 끝난 뒤에 확실하다고 알림", len(voice) == 1 and len(early) == 1 and len(sure) == 1 and early[0]["t"] < sure[0]["t"] and voice[0]["client"] == early[0]["client"], [early, sure])
        check("말하는 동안 나눠 올린 소리가 온전하게 이어짐", voice and voice[0].get("pieces") and whole[1], [voice, whole])
        check("답의 소리를 따로 부르지 않고 이어서 받음", [s.get("stream") for s in log("speech", t.since)] == [True], log("speech", t.since))
        check("확실하다는 말에 화면과 이어폰 값이 실림", sure and sure[0].get("screen") == "on" and str(sure[0].get("ears")) == "0", sure)
        check("기록에 새 값들이 남음", r.get("early") == 1 and (r.get("first_sound_ms") or 0) > 500 and (r.get("sure_ms") or 0) > 500, r)
    info("첫소리까지 [들은 초, 앱이 잰 밀리초, answer_ms, sure_ms, early, 미리, 조각]", seen)
    new, old = ([x[0] for x in seen[way] if x[0]] for way in ("new", "old"))
    check("서버가 3초 생각할 때 첫소리가 5초 안에 나고 예전보다 빠름", len(new) == 3 and len(old) == 2 and max(new) < 5 and max(new) < min(old), [new, old])
    gaps = [round(x[1] / 1000 - x[0], 2) for x in seen["new"] if x[0] and x[1]]
    check("앱이 잰 첫소리가 실제로 들린 때와 맞음", gaps and all(abs(g) < 0.5 for g in gaps), gaps)


@scene
def pause_in_the_middle():
    t = plain("k2_pause", {"kind": "answer", "delay": 2500}, sound="qa_two")
    early, voice, r = log("early", t.since), t.turns(), row(t)
    size, whole = frames(OUT + "up/" + voice[0]["file"]) if voice else (0, False)
    wanted = (len(cut("today")) + len(cut("tomorrow"))) / R + 0.85
    drops = [d["client"] for d in log("drop", t.since)]
    check("말을 잠깐 쉬었다 이으면 먼저 보낸 것을 버리고 처음부터 끝까지로 다시 보냄", len(early) >= 2 and len(voice) == 1 and voice[0]["client"] == early[-1]["client"] and drops == [e["client"] for e in early[:-1]], [early, drops, log("let_go", t.since)])
    check("보낸 소리에 앞말과 뒷말이 다 들어 있음", whole and size * 1024 / R > wanted - 0.35, [size * 1024 / R, wanted, whole])
    check("답은 한 번만 말함", len(t.times("say_answer")) == 1, t.heard)
    check("버린 횟수가 기록에 남음", r.get("early") == len(early) and r.get("dropped") == len(early) - 1, r)


@scene
def one_breath():
    for name in ("qa_breath", "qa_breath2"):
        t = plain("k3_" + name, "answer", sound=None, wake=name)
        voice = t.turns()
        size = frames(OUT + "up/" + voice[0]["file"])[0] * 1024 / R if voice else 0
        check(f"부르면서 이어 말하면({name}) '네' 없이 바로 답함", t.woke and "ready" not in t.said and "say_answer" in t.said and len(voice) == 1 and voice[0].get("joined") == "1", [t.said, voice])
        check(f"이어 말한 앞머리가 잘리지 않음({name})", size > len(cut("today")) / R - 0.1, [size, len(cut("today")) / R])
        info("붙여 말했을 때", [row(t), round(t.said.get("say_answer", (0, 0))[0] - t.at("불렀음"), 2)])


@scene
def only_the_call():
    t = plain("k4_call", sound=None)
    late = round(t.said["ready"][0] - t.at("불렀음"), 2) if "ready" in t.said else None
    check("부르기만 하면 '네, 말씀 부탁드려요' 하고 기다렸다가 말없이 끝남", "ready" in t.said and not t.after("ready") and not t.turns() and not log("early", t.since), t.heard)
    info("부르고 나서 '네' 하기까지", late)


@scene
def noise():
    t = Chat("k5_noise")
    t.call()
    t.wait("hearing")
    mic("qa_kitchen")
    t.end()
    check("부딪히고 물 흐르는 소리로는 아무것도 보내지 않음", not log("early", t.since) and not t.turns(), [log("early", t.since), t.turns()])


@scene
def bad_lines():
    for name, flow in (("gone", {"early": "gone"}), ("dropped", {"early": "dropped"}), ("sure", {"sure": 500}), ("lost", {"pieces": "lost"}), ("refuse", {"pieces": "refuse"})):
        t = plain("k6_" + name, "answer", flow=flow)
        early, voice = log("early", t.since), t.turns()
        clients = {v["client"] for v in voice}
        check(f"미리 보낸 것이 잘못돼도({name}) 같은 말로 다시 보내 답을 한 번 말함", len(t.times("say_answer")) == 1 and early and clients == {early[-1]["client"]}, [t.heard, early, voice, log("lacking", t.since)])
        info(name, [spoken(t), row(t)])


@scene
def hung_line():
    t = plain("k6_hang", "answer", flow={"early": "hang"})
    voice = t.turns()
    check("보낸 줄이 멈춰 버리면 같은 말로 하나 더 보내 답을 한 번 말함", len(t.times("say_answer")) == 1 and len({v["client"] for v in voice}) == 1, [t.heard, voice])
    info("hang", [spoken(t), row(t)])


@scene
def dark_while_waiting():
    seen = {}
    lock()
    unlock()
    for way, flow in (("new", {}), ("old", OLD)):
        t = Chat(f"k7_dark_{way}", {"kind": "answer", "delay": 6000}, flow=flow)
        t.call()
        t.say("qa_today")
        dark()
        t.end()
        seen[way] = ["say_answer" in t.said, len({c["client"] for c in t.turns()}), row(t).get("result"), locked(), bool(notice(2935, "장보기와 치과"))]
        unlock()
        home()
        settled()
    no_lock()
    check("답을 기다리다 폰을 잠그면 예전과 똑같음", seen["new"] == seen["old"] and seen["new"][0] and seen["new"][3], seen)


@scene
def ring_while_waiting():
    seen = {}
    for way, flow in (("new", {}), ("old", OLD)):
        t = Chat(f"k7_ring_{way}", {"kind": "answer", "delay": 6000}, flow=flow)
        t.call()
        t.say("qa_today")
        time.sleep(0.5)
        adb("emu", "gsm", "call", "01012345678")
        time.sleep(9)
        got = notice(2935, "장보기와 치과", 15)
        adb("emu", "gsm", "cancel", "01012345678")
        t.end()
        seen[way] = ["say_answer" in t.said, bool(got), len({c["client"] for c in t.turns()}), row(t).get("result")]
        settled()
    check("답을 기다리다 전화가 오면 예전과 똑같음", seen["new"] == seen["old"] and not seen["new"][0] and seen["new"][1], seen)


@scene
def killed_while_waiting():
    adb("root")
    time.sleep(3)
    boot_wait()
    settled()
    t = Chat("k8_killed", {"kind": "answer", "delay": 7000})
    t.call()
    t.say("qa_today")
    sure = until(lambda: log("sure", t.since), 8, 0.1)
    time.sleep(0.5)
    info("앱을 강제로 끔", shell(f"kill -9 $(pidof {APP})"))
    late = until(lambda: [c for c in log("voice", t.since) if c.get("late") == "1" and "file" in c], 120, 1)
    got = notice(2935, "장보기와 치과", 30)
    t.end()
    check("답을 기다리다 앱이 죽어도 하신 말이 남아 있다가 다시 보내져 답이 알림으로 옴", sure and late and got and late[0]["client"] == sure[0]["client"], [sure, late, got])
    if not until(lambda: service("voice.VoiceService")["up"], 30, 1):
        shell(f"am start -n {APP}/.MainActivity")
    settled(60)


errors()
finish()
