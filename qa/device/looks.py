from chat import *

VIEWS = [
    ("cover", 1080, 2520, 420, False, 1.0),
    ("inner", 1968, 2184, 420, False, 1.0),
    ("dark", 1080, 2520, 420, True, 1.0),
    ("small", 1080, 2340, 480, False, 1.0),
    ("big", 1080, 2340, 480, False, 1.3),
    ("huge", 1080, 2340, 480, True, 2.0),
]
CARDS = ("answer", "list", "change", "unsure", "changed", "money", "created", "added", "letter", "bank_long", "no_three", "no_ask")
NEEDS = ("button_voice_need_first", "button_voice_need_second", "button_voice_need_third")


def dress(width, height, density, night, font):
    shell(f"wm size {width}x{height}; wm density {density}; settings put system font_scale {font}; cmd uimode night {'yes' if night else 'no'}")
    time.sleep(3)


def down():
    w, h = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size").split("\n")[-1])[0])
    shell(f"input swipe {w // 2} {int(h * 0.8)} {w // 2} {int(h * 0.2)} 300")
    time.sleep(1)


def box(node):
    return list(map(int, re.findall(r"\d+", node["bounds"])))


def judge(name, width, height):
    seen = {n.get("resource-id", "").split("/")[-1]: box(n) for n in nodes() if n.get("resource-id")}
    parts = [k for k in ("text_voice_title", "voice_scroll", "text_voice_draft", "button_voice_copy", "button_voice_first", "button_voice_second", "button_voice_learn", "button_voice_close", *NEEDS) if k in seen]
    out = [k for k in parts if seen[k][0] < 0 or seen[k][1] < 0 or seen[k][2] > width or seen[k][3] > height or seen[k][3] - seen[k][1] < 24]
    pair = [seen[k] for k in ("button_voice_first", "button_voice_second") if k in seen]
    over = len(pair) == 2 and min(pair[0][2], pair[1][2]) > max(pair[0][0], pair[1][0]) and min(pair[0][3], pair[1][3]) > max(pair[0][1], pair[1][1])
    pile = [seen[k] for k in ("voice_scroll", "voice_buttons", *NEEDS) if k in seen]
    piled = any(a[3] > b[1] for a, b in zip(pile, pile[1:]))
    few = sum(k in seen for k in NEEDS) != {"no_three": 3, "no_ask": 2}.get(name, 0)
    return not out and not over and not piled and not few and "text_voice_title" in seen, {k: seen[k] for k in parts}


begin()
adb("root")
time.sleep(2)
boot_wait()
info("시험용 찾기", pretend())
ids = call("/make", {"kinds": ["answer", "list", "change", "money", "created", "added", "letter", "bank_long", "no_three", "no_ask"]})
more = call("/make", {"kinds": ["unsure"]})
done = call("/make", {"kinds": ["changed"]})
turns = dict(zip(["answer", "list", "change", "money", "created", "added", "letter", "bank_long", "no_three", "no_ask"], ids), unsure=more[0], changed=done[0])

for name, width, height, density, night, font in VIEWS:
    dress(width, height, density, night, font)
    home()
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(2)
    if name in ("cover", "big", "huge"):
        shell(f"am start -n {APP}/.voice.VoiceOfferActivity")
        time.sleep(1.5)
        shot(f"l_{name}_0_offer")
        back()
        time.sleep(1)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    shot(f"l_{name}_1_settings")
    down()
    down()
    tap(find(rid="button_more"))
    time.sleep(1)
    down()
    shot(f"l_{name}_2_more")
    down()
    down()
    shot(f"l_{name}_3_end")
    back()
    time.sleep(1)
    bad = []
    for kind in CARDS:
        open_card(turns[kind])
        until(lambda: find(rid="text_voice_title"), 8, 0.4)
        time.sleep(0.4)
        shot(f"l_{name}_4_{kind}")
        ok, where = judge(kind, width, height)
        if not ok:
            bad.append((kind, where))
        back()
        time.sleep(0.5)
    check(f"{name}: 글과 단추가 화면 안에 있고 겹치지 않음", not bad, bad)
    if name in ("cover", "huge"):
        t = Chat(f"l_{name}_talk", "change")
        shell(f"am start -n {CARD}")
        t.wait("hearing")
        time.sleep(0.5)
        shot(f"l_{name}_5_hearing")
        mic("move")
        t.wait("thinking", seconds=6)
        shot(f"l_{name}_6_thinking")
        t.wait("hearing")
        time.sleep(0.5)
        shot(f"l_{name}_7_reply")
        t.wait("waiting", "resting", "off")
        time.sleep(0.5)
        shot(f"l_{name}_8_left")
        ok, where = judge("left", width, height)
        check(f"{name}: 대답이 없어도 단추와 설명이 화면 안에 있음", ok and find(rid="text_voice_more"), where)
        t.end()
        back()
    check(f"{name} 화면을 찍음", shell(f"pidof {APP}") != "")
shell("wm size reset; wm density reset; settings put system font_scale 1.0; cmd uimode night no")
info("앱 오류", shell("logcat -d | grep -E 'FATAL|ANR in' | tail -20"))
finish()
