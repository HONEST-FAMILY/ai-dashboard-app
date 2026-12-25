from street import *

KIND = sys.argv[1]
NAME = {"quiet": "조용할 때", "wind": "바람 소리", "road": "찻길 소리", "song": "밖에서 계속 나오는 노래", "loop": "폰이 틀던 노래"}[KIND]
GAPS = (60, 120, 180, 240, 300, 380)
WAKE = {8: 6}
start()
access(True)
overlay(True)
GAP = up_gap()


def joined_words(n):
    if n >= len(GAPS):
        return [clip(f"v{n}_both")]
    return [clip(f"v{n}_wake"), GAPS[n], clip(f"v{n}_next")]


def once(way, n):
    no_music()
    tune()
    time.sleep(1.2)
    since = up()
    t = Chat(f"{KIND}_{way}_{n}", "ignored")
    seen = {"way": way, "voice": n, "tries": 0}
    with Street(KIND, n + (20 if way == "joined" else 0), t.rec) as street:
        if way == "called":
            seen["tries"] = called(street, f"v{WAKE.get(n, n)}_wake")
            t.mark("불렀음")
            t.wait("hearing", seconds=8)
            time.sleep(0.35)
            end = street.say(clip(f"v{n}_next"))
        else:
            for k in range(1, 5):
                end = street.say(*joined_words(n))
                seen["tries"] = k
                if until(lambda: awake_now() or pressed(since), 1.8, 0.05):
                    break
            else:
                seen["tries"] = 0
        t.mark("말 끝")
        until(lambda: pressed(since) or t.turns(), 8, 0.1)
        t.wait("waiting", "resting", "off", seconds=20)
        until(lambda: playing(since).startswith("sounding"), 6, 0.2)
        time.sleep(1.2)
    t.end()
    r = row(t)
    lines = music(since)
    press = [at for what, at in lines if what.startswith("pressed")]
    sound = [at for what, at in lines if what == "sounding 1"]
    first = [a for tone, a, _ in tones(t.x) if tone == 1 and t.rec.first + a > end - 0.5]
    seen.update(
        move=r.get("move"), move_ms=r.get("move_ms"), song_ms=r.get("song_ms"), joined=r.get("joined"), result=r.get("result"),
        pressed=pressed(since), turns=len(t.turns()), last=playing(since),
        heard_ms=r.get("move_ms") + sound[0] - press[0] if r.get("move_ms") is not None and sound and press else None,
        press_out=round((press[0] / 1000 - GAP - end) * 1000) if press else None,
        heard_out=round((t.rec.first + first[0] - end) * 1000) if first else None,
    )
    info(f"{NAME} {way} {n}", seen)
    return seen


def spread(rows, key):
    got = sorted(one[key] for one in rows if one["move"] == "next" and one[key] is not None)
    return {"수": len(got), "가운데": round(float(np.median(got))) if got else None, "가장 느림": got[-1] if got else None, "가장 빠름": got[0] if got else None}


rows = []


def measure(way):
    mine = []
    for n in range(VOICES):
        try:
            mine.append(once(way, n))
        except Exception:
            info(f"{way} {n} 번이 멈춤", traceback.format_exc()[-500:].replace("\n", " / "))
            mine.append({"way": way, "voice": n, "tries": 0, "move": None, "pressed": [], "turns": 0, "joined": None, **dict.fromkeys(("move_ms", "song_ms", "heard_ms", "press_out", "heard_out", "last", "result"))})
        home()
        settled(30)
    rows.extend(mine)
    said = "부르고 '다음 곡'" if way == "called" else "붙여서 '헤이 어니스트 다음 곡'"
    met = [one for one in mine if one["tries"]]
    mine_ = [one for one in met if one["move"] == "next"]
    info(f"{NAME}, {said}: 말 끝부터 누르기까지(폰이 잰 값, ms)", spread(mine, "move_ms"))
    info(f"{NAME}, {said}: 말 끝부터 새 노래가 들리기까지(ms)", spread(mine, "heard_ms"))
    info(f"{NAME}, {said}: 밖에서 잰 누르기", spread(mine, "press_out"))
    info(f"{NAME}, {said}: 밖에서 잰 새 노래", spread(mine, "heard_out"))
    info(f"{NAME}, {said}: 부름을 들은 수, 폰이 스스로 한 수, 서버로 넘긴 수, 이어 말했다고 안 수", [len(met), len(mine_), sum(1 for one in met if one["turns"]), sum(1 for one in met if one["joined"] == 1)])
    info(f"{NAME}, {said}: 한 번 불러서 들은 수", sum(1 for one in met if one["tries"] == 1))
    check(f"{NAME}, {said}: 폰이 알아들은 것은 한 번만 누르고 다음 노래가 나옴", all(one["pressed"] == ["pressed next"] and one["last"] == "sounding 1" and not one["turns"] for one in mine_), [one for one in mine_ if one["pressed"] != ["pressed next"] or one["last"] != "sounding 1" or one["turns"]])
    check(f"{NAME}, {said}: 못 알아들은 것은 아무것도 누르지 않고 서버로 넘김", all(not one["pressed"] for one in mine if one["move"] != "next"), [one for one in mine if one["move"] != "next"])
    check(f"{NAME}, {said}: 열에 일곱은 폰이 스스로 함", len(mine_) >= 7, [len(met), len(mine_)])


measure("called")
measure("joined")
with open(OUT + f"speed_{KIND}.json", "w") as f:
    json.dump(rows, f, ensure_ascii=False, indent=0)
problems()
errors()
finish()
