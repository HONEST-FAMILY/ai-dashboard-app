from statistics import median
from chat import *
from sounds import line

line("qa_today", "today")
begin()
ANSWER = {"kind": "answer", "delay": 3000, "listen_ms": 0}


def deaf(on):
    shell(f"run-as {APP} sh -c 'mkdir -p files; {'touch' if on else 'rm -f'} files/qa-no-ear'")


GAP = clock_gap()


def said_by(tag, since):
    got = []
    for one in shell(f"logcat -d -v epoch -s {tag}:I | grep {tag} | tail -60").split("\n"):
        m = re.match(r"\s*(\d+\.\d+)", one)
        if m and float(m[1]) - GAP >= since / 1000 - 0.3:
            got.append(one.split(": ", 1)[-1].strip())
    return got


def memory():
    raw = shell(f"dumpsys meminfo {APP}", 60)
    total = re.search(r"TOTAL PSS:\s*(\d+)", raw)
    native = re.search(r"Native Heap\s+(\d+)", raw)
    return [int(m[1]) // 1024 if m else None for m in (total, native)]


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def one_talk(name, sound="qa_today"):
    t = Chat(name, ANSWER)
    t.woke = t.call()
    if t.woke:
        t.say(sound)
    t.end(spare=0.6)
    r, early = row(t), log("early", t.since)
    called, over = t.at("불렀음"), t.at(sound)
    return t, {
        "greet": round(t.said["ready"][0] - called, 2) if "ready" in t.said else None,
        "heard": round(t.said["say_answer"][0] - over, 2) if "say_answer" in t.said else None,
        "app": r.get("first_sound_ms"),
        "sent": round(early[-1]["t"] / 1000 - t.rec.first - over, 2) if early else None,
        "early": r.get("early"),
        "dropped": r.get("dropped"),
    }


def told(rows_, key):
    got = sorted(r[key] for r in rows_ if r[key] is not None)
    return [round(median(got), 2), got[-1], len(got)] if got else [0, 0, 0]


@scene
def pace():
    seen = {"ear": [], "none": []}
    tries = 0
    while min(len(v) for v in seen.values()) < 10 and tries < 26:
        way = "ear" if len(seen["ear"]) <= len(seen["none"]) else "none"
        tries += 1
        deaf(way == "none")
        t, got = one_talk(f"p1_{way}{len(seen[way])}_{tries}")
        heard = [one for one in said_by("QaEar", t.since) if one.startswith("hear")]
        got["ear_ms"] = max([int(re.search(r"ms=(\d+)", one)[1]) for one in heard] or [0]) or None
        got["ears"] = len(heard)
        if got["heard"] is None or got["app"] is None:
            info("이 대화는 세지 않음", [way, got, t.marks, t.said])
            continue
        seen[way].append(got)
        info(way, [got, heard])
    deaf(False)
    for way, name in (("ear", "귀 있음"), ("none", "귀 없음")):
        for key in ("greet", "heard", "app", "sent", "ear_ms"):
            info(f"{name} {key} [가운데, 가장 느린, 몇 번]", told(seen[way], key))
        info(f"{name} 보낸 것과 버린 것", [sum(r["early"] or 0 for r in seen[way]), sum(r["dropped"] or 0 for r in seen[way])])
    info("해 본 대화", tries)
    check("귀가 있을 때와 없을 때 열 번씩 잼", all(len(v) >= 10 for v in seen.values()), {k: len(v) for k, v in seen.items()})
    check("귀가 있을 때만 귀가 들음", all(r["ears"] for r in seen["ear"]) and not any(r["ears"] for r in seen["none"]), [[r["ears"] for r in v] for v in seen.values()])
    check("귀가 붙어도 첫소리가 0.3초 넘게 늦어지지 않음", told(seen["ear"], "heard")[0] - told(seen["none"], "heard")[0] < 0.3, [told(seen["ear"], "heard"), told(seen["none"], "heard")])
    check("귀가 붙어도 '네'가 늦어지지 않음", told(seen["ear"], "greet")[0] - told(seen["none"], "greet")[0] < 0.2, [told(seen["ear"], "greet"), told(seen["none"], "greet")])


@scene
def opening():
    seen = []
    for n in range(3):
        for kept in (False, True):
            if not kept:
                shell(f"run-as {APP} rm -f code_cache/moves.graph")
            shell(f"am force-stop {APP}")
            time.sleep(1)
            shell(f"am start -n {APP}/.MainActivity")
            if not until(lambda: phase() == "waiting", 40, 0.5):
                info("다시 켜지지 않아 화면에서 켬", words())
                switch_on()
            home()
            time.sleep(6)
            before = memory()
            t, got = one_talk(f"p0_open{n}{int(kept)}")
            time.sleep(2)
            lines = said_by("QaEar", t.since)
            opened = next((one for one in lines if one.startswith("ready")), "")
            ms = re.search(r"ready ms=(\d+) kept=(\w+)", opened)
            seen.append([kept, int(ms[1]) if ms else None, ms[2] if ms else None, before, memory(), got["greet"], got["heard"]])
            info("앱을 막 켠 뒤 첫 대화", [kept, opened, [one for one in lines if not one.startswith("ready")][:3], got])
    for kept in (False, True):
        mine = sorted(s[1] for s in seen if s[0] == kept and s[1] is not None)
        info("귀를 여는 데 걸린 시간(ms) " + ("전에 만든 표가 있을 때" if kept else "처음"), mine)
    info("귀를 열기 앞뒤의 메모리(MB, 모두와 네이티브)", [s[3:5] for s in seen])
    check("앱을 막 켠 뒤에도 귀가 열림", all(s[1] is not None for s in seen), seen)


errors()
finish()
