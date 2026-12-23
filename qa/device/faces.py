from chat import *

VIEWS = [
    ("cover", 1080, 2520, 420, False, 1.0),
    ("dark", 1080, 2520, 420, True, 1.0),
    ("big", 1080, 2340, 480, False, 1.3),
    ("huge", 1080, 2340, 480, True, 2.0),
    ("inner", 1968, 2184, 420, False, 1.0),
]


def dress(width, height, density, night, font):
    shell(f"wm size {width}x{height}; wm density {density}; settings put system font_scale {font}; cmd uimode night {'yes' if night else 'no'}")
    time.sleep(3)


def look(width, height):
    got, bad = {}, []
    spots.clear()
    for n in nodes():
        rid = n.get("resource-id", "").split("/")[-1]
        if rid:
            spots[rid] = n
        if not rid.startswith(("text_learn_", "button_learn_", "button_back")):
            continue
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n["bounds"]))
        name = rid.replace("text_learn_", "").replace("button_learn_", "")
        got[name] = n.get("text", "")
        if x1 < 0 or y1 < 0 or x2 > width or y2 > height or y2 - y1 < 24:
            bad.append((name, [x1, y1, x2, y2]))
    boxes = sorted((list(map(int, re.findall(r"\d+", spots[r]["bounds"]))), r) for r in spots if r.startswith(("text_learn_", "button_learn_")))
    for i, (a, one) in enumerate(boxes):
        for b, two in boxes[i + 1:]:
            if min(a[2], b[2]) - max(a[0], b[0]) > 4 and min(a[3], b[3]) - max(a[1], b[1]) > 4:
                bad.append((one, two))
    return got, bad


def on(title, width, height, seconds=14):
    seen = []
    until(lambda: seen.append(look(width, height)) or seen[-1][0].get("title") == title, seconds, 0.2)
    return seen[-1]


def reach(label, width, height):
    for _ in range(14):
        node = find(label)
        if node:
            return node
        shell(f"input swipe {width // 2} {int(height * 0.75)} {width // 2} {int(height * 0.4)} 300")
        time.sleep(0.7)
    return None


def fresh():
    if "voice-profile.json" not in shell(f"run-as {APP} ls no_backup"):
        return
    shell(f"run-as {APP} rm no_backup/voice-profile.json; am force-stop {APP}")
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(5)


def face(name, width, height, density, night, font):
    def work():
        fresh()
        dress(width, height, density, night, font)
        shell(f"am start -n {APP}/.MainActivity")
        time.sleep(2)
        js("AndroidApp.openVoiceSettings()")
        time.sleep(2)
        row = reach("익히기", width, height)
        shot(f"f_{name}_0_row")
        tap(row)
        seen, wrong = {}, []
        got, bad = on("내 목소리 익히기", width, height, 8)
        shot(f"f_{name}_1_start")
        seen["start"], wrong = got, wrong + bad
        tap(spots.get("button_learn_first"))
        on("1/6", width, height, 10)
        for again in range(3):
            mic("yes")
            if until(lambda: look(width, height)[0].get("note"), 6, 0.2):
                break
            info(f"{name} 짧은 말을 폰이 못 들어서 한 번 더 말함", again + 1)
        got, bad = look(width, height)
        shot(f"f_{name}_2_short")
        seen["short"], wrong = got, wrong + bad
        for n in range(1, 7):
            got, bad = on(f"{n}/6", width, height)
            wrong += bad
            if n == 2:
                shot(f"f_{name}_3_reading")
                seen["reading"] = got
            for again in range(4):
                mic(f"read{n}")
                if until(lambda: look(width, height)[0].get("title") != f"{n}/6", 7, 0.2):
                    break
                info(f"{name} {n}번째 문장을 폰이 못 들어서 한 번 더 읽음", look(width, height)[0].get("note"))
        got, bad = on("목소리를 익혔어요", width, height, 25)
        shot(f"f_{name}_4_done")
        seen["done"], wrong = got, wrong + bad
        tap(spots.get("button_learn_first"))
        time.sleep(1.5)
        row = find("내 목소리를 익혔어요") or reach("내 목소리를 익혔어요", width, height)
        shot(f"f_{name}_5_row")
        tap(row)
        got, bad = on("내 목소리를 익혔어요", width, height, 8)
        shot(f"f_{name}_6_learned")
        seen["learned"], wrong = got, wrong + bad
        tap(spots.get("button_learn_second"))
        got, bad = on("내 목소리 익히기", width, height, 8)
        seen["erased"], wrong = got, wrong + bad
        check(f"{name}: 익히기 화면이 차례대로 나옴", "시작" in seen["start"].get("first", "") and seen["short"].get("note") and seen["reading"].get("line") and "말로 답하셔도 돼요" in seen["done"].get("body", "") and seen["learned"].get("second") == "지우기" and seen["erased"].get("note"), seen)
        check(f"{name}: 글과 단추가 화면 안에 있고 겹치지 않음", not wrong, wrong)
        shell("input keyevent 4")
        shell("input keyevent 4")
        time.sleep(1)

    work.__name__ = name
    return work


begin()
for view in VIEWS:
    scene(face(*view))
shell("wm size reset; wm density reset; settings put system font_scale 1.0; cmd uimode night no")
errors()
finish()
