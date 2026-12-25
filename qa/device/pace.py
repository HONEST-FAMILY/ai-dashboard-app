from statistics import median
from chat import *
from sounds import line

PART = os.environ.get("NTH", "1")
line("qa_today", "today")
line("qa_short", "tomorrow")
begin()
GAP = clock_gap()
LONG = {"kind": "answer", "delay": 3000, "listen_ms": 0}
SHORT = {"kind": "answer", "delay": 700, "voice": 550, "listen_ms": 0}
CALL_TAIL = 1.64


def deaf(on):
    shell(f"run-as {APP} sh -c 'mkdir -p files; {'touch' if on else 'rm -f'} files/qa-no-ear'")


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


def music(on):
    if on:
        shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300")
        time.sleep(3)
    else:
        shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")
        time.sleep(1)


def row(t):
    got = talks(t.since)
    return got[-1] if got else {}


def one_talk(name, answer=LONG, sound="qa_today"):
    t = Chat(name, answer)
    t.woke = t.call()
    if t.woke:
        t.say(sound)
    t.end(spare=0.6)
    r, early, sent = row(t), log("early", t.since), t.turns()
    called, over = t.at("불렀음"), t.at(sound)
    heard = [int(re.search(r"ms=(\d+)", one)[1]) for one in said_by("QaEar", t.since) if one.startswith("hear")]
    return t, {
        "네": round(t.said["ready"][0] - called + CALL_TAIL, 2) if "ready" in t.said else None,
        "첫소리": round(t.said["say_answer"][0] - over, 2) if "say_answer" in t.said else None,
        "앱이 잰 첫소리": r.get("first_sound_ms"),
        "끝났다고 본 때": r.get("sure_ms"),
        "미리 보낸 때": round(early[-1]["t"] / 1000 - t.rec.first - over, 2) if early else None,
        "귀": max(heard) if heard else None,
        "보낸 것": r.get("early"),
        "버린 것": r.get("dropped") or 0,
        "음악": sent[0].get("music_on") if sent else None,
    }


def told(rows_, key):
    got = sorted(r[key] for r in rows_ if r[key] is not None)
    return [round(median(got), 2), got[-1], len(got)] if got else [0, 0, 0]


def many(label, ways, wanted, answer, sound, on):
    seen, tries = {way: [] for way in ways}, 0
    while min(len(v) for v in seen.values()) < wanted and tries < wanted * len(ways) + 6:
        way = min(ways, key=lambda one: len(seen[one]))
        tries += 1
        deaf(way == "귀 없음")
        t, got = one_talk(f"p_{label}_{tries}", answer, sound)
        if got["첫소리"] is None or got["앱이 잰 첫소리"] is None or (got["음악"] == "1") != on:
            info("이 대화는 세지 않음", [way, got, t.marks, t.said])
            continue
        seen[way].append(got)
        info(f"{label} {way}", got)
    deaf(False)
    for way in ways:
        for key in ("네", "첫소리", "앱이 잰 첫소리", "끝났다고 본 때", "미리 보낸 때", "귀"):
            info(f"잰 값 {label} {way} {key} [가운데, 가장 느린, 몇 번]", told(seen[way], key))
        info(f"잰 값 {label} {way} 보낸 것과 버린 것", [sum(r["보낸 것"] or 0 for r in seen[way]), sum(r["버린 것"] for r in seen[way])])
    info(f"{label} 해 본 대화", tries)
    check(f"{label}: 다 잼", all(len(v) >= wanted for v in seen.values()), {k: len(v) for k, v in seen.items()})
    return seen


def compare(label, seen, most):
    ear, none = seen["귀 있음"], seen["귀 없음"]
    check(f"{label}: 귀가 있을 때만 귀가 들음", all(r["귀"] is not None for r in ear) and all(r["귀"] is None for r in none), [[r["귀"] for r in v] for v in (ear, none)])
    check(f"{label}: 귀가 붙어도 첫소리가 {most}초 넘게 늦어지지 않음", told(ear, "첫소리")[0] - told(none, "첫소리")[0] <= most, [told(ear, "첫소리"), told(none, "첫소리")])
    check(f"{label}: 귀가 붙어도 '네'가 늦어지지 않음", told(ear, "네")[0] - told(none, "네")[0] < 0.2, [told(ear, "네"), told(none, "네")])


def quiet():
    compare("조용할 때", many("조용할 때", ("귀 있음", "귀 없음"), 10, LONG, "qa_today", False), 0.12)


def short():
    many("짧은 말", ("귀 있음",), 5, SHORT, "qa_short", False)


def with_music():
    helper()
    music(True)
    seen = many("음악이 나올 때", ("귀 있음", "귀 없음"), 10, LONG, "qa_today", True)
    music(False)
    compare("음악이 나올 때", seen, 0.3)


def short_with_music():
    music(True)
    many("음악이 나올 때 짧은 말", ("귀 있음",), 5, SHORT, "qa_short", True)
    music(False)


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
            opened = next((one for one in said_by("QaEar", t.since) if one.startswith("ready")), "")
            ms = re.search(r"ready ms=(\d+) kept=(\w+)", opened)
            seen.append([kept, int(ms[1]) if ms else None, ms[2] if ms else None, before, memory(), got["네"], got["첫소리"]])
            info("앱을 막 켠 뒤 첫 대화", [kept, opened, got])
    for kept in (False, True):
        mine = sorted(s[1] for s in seen if s[0] == kept and s[1] is not None)
        info("잰 값 귀를 여는 데 걸린 시간(ms) " + ("전에 만든 표가 있을 때" if kept else "처음"), mine)
    info("잰 값 귀를 열기 앞뒤의 메모리(MB, 모두와 네이티브)", [s[3:5] for s in seen])
    info("잰 값 앱을 막 켠 뒤 '네'와 첫소리", [s[5:] for s in seen])
    check("앱을 막 켠 뒤에도 귀가 열림", all(s[1] is not None for s in seen), seen)


for work in {"1": (quiet, short), "2": (with_music, short_with_music), "3": (opening,)}[PART]:
    scene(work)
errors()
finish()
