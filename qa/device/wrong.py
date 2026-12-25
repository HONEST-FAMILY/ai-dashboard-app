from street import *

KIND, _, MORE = sys.argv[1].partition("_")
ON = KIND != "still"
NAME = {"still": "음악 없이 조용할 때", "quiet": "음악이 나오고 조용할 때", "wind": "음악이 나오고 바람 불 때", "road": "음악이 나오고 찻길일 때", "song": "음악이 나오고 밖에서 노래가 계속 날 때"}[KIND]
BOOK = json.load(open(SOUNDS + "v/book.json"))
start()
access(True)
overlay(True)


def plan():
    if MORE:
        return sorted((one for one in BOOK if one.startswith(("m", "f"))), key=lambda one: (one[-1], one[0], int(one[1:].split("_")[0])))
    asked = [f"o{k}_{i}" for k in range(7) for i in range(4)]
    return asked + sorted((one for one in BOOK if one.startswith("h")), key=lambda one: int(one[1:])) if KIND in ("quiet", "still") else asked


begun = []


def ready():
    if not begun or playing(begun[-1]) != ("sounding 0" if ON else ""):
        no_music()
        begun.append(up())
        tune(silent=not ON)
        time.sleep(1.0)
    shell("cmd audio set-volume 3 7")
    time.sleep(0.3)


def once(name, nth):
    ready()
    text, joined = BOOK[name], int(name[-1]) >= 2 if name[0] in "omf" else False
    before, since = loudness(), up()
    t = Chat(f"n_{KIND}_{name}", "ignored")
    with Street("quiet" if KIND == "still" else KIND, nth, t.rec) as street:
        if joined:
            for k in range(1, 5):
                street.say(clip(("v6_wake", "v9_wake")[nth % 2]), (120, 260)[nth % 2], clip(name))
                if until(lambda: awake_now() or pressed(since), 1.8, 0.05):
                    break
            else:
                k = 0
        else:
            k = called(street, "v7_wake" if nth % 2 else "v2_wake")
            t.wait("hearing", seconds=8)
            time.sleep(0.35)
            street.say(clip(name))
        until(lambda: t.turns() or pressed(since), 8, 0.1)
        t.wait("waiting", "resting", "off", seconds=20)
        time.sleep(0.8)
    t.end(spare=0.2)
    r = row(t)
    songs = [what for what, _ in music(since) if what.startswith("song ")]
    seen = {"말": text, "소리": name, "붙임": joined, "부른 횟수": k, "누름": pressed(since), "곡": songs, "소리 크기": [before, loudness()], "폰이 한 것": r.get("move"), "서버로": len(t.turns()), "결과": r.get("result")}
    info(NAME, seen)
    return seen


rows = []
for nth, name in enumerate(plan()):
    try:
        rows.append(once(name, nth))
    except Exception:
        info(f"{name} 이 멈춤", traceback.format_exc()[-500:].replace("\n", " / "))
    home()
    settled(30)

wrong = [one for one in rows if one["누름"] or one["곡"] or one["폰이 한 것"] or one["소리 크기"][0] != one["소리 크기"][1]]
met = [one for one in rows if one["부른 횟수"]]
check(f"{NAME}: 다른 말에 폰이 잘못 누른 것이 없음({len(rows)}번 가운데 {len(wrong)}번)", len(rows) == len(plan()) and not wrong, wrong)
check(f"{NAME}: 부름을 들은 말은 서버로 넘어감", met and sum(1 for one in met if one["서버로"]) >= len(met) * 0.9, [len(met), sum(1 for one in met if one["서버로"]), [one for one in met if not one["서버로"]]])
info(f"{NAME}: 말한 것, 부름을 들은 것", [len(rows), len(met)])
with open(OUT + f"wrong_{sys.argv[1]}.json", "w") as f:
    json.dump(rows, f, ensure_ascii=False, indent=0)
problems()
errors()
finish()
