from kit import *

VIEWS = [
    ("s25", 1080, 2340, 450, 1.0),
    ("s25_big", 1080, 2340, 450, 1.3),
    ("s25_huge", 1080, 2340, 540, 1.7),
    ("cover", 1080, 2520, 420, 1.0),
    ("inner", 1968, 2184, 420, 1.0),
    ("small", 720, 1560, 320, 1.15),
]


def dress(width, height, density, font):
    shell(f"wm size {width}x{height}; wm density {density}; settings put system font_scale {font}")
    time.sleep(2.5)


def fits(name, width, height):
    cut = []
    for n in nodes():
        if APP not in n.get("package", ""):
            continue
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n["bounds"]))
        if n.get("text") and (x1 < 0 or x2 > width or x2 - x1 < 20):
            cut.append((n["text"][:20], n["bounds"]))
    return check(f"{name}: 글자가 화면 밖으로 안 나감", not cut, cut)


API = start()
ready(family=(("아들", SON), ("둘째 이모네 가게", AUNT)))
normal()
shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")
shell(f"appops set {APP} AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore")
for name, width, height, density, font in VIEWS:
    dress(width, height, density, font)
    launch()
    time.sleep(1)
    shot(f"{name}_main")
    fits(f"{name} 준비된 화면", width, height)
    for page in range(2):
        shell(f"input swipe {width // 2} {int(height * .8)} {width // 2} {int(height * .25)} 250")
        time.sleep(0.8)
        shot(f"{name}_main{page + 2}")
        fits(f"{name} 준비된 화면 {page + 2}", width, height)
    shell(f"am force-stop {APP}")
    launch()
    tap(find(rid="button_try"))
    time.sleep(3)
    shot(f"{name}_found")
    fits(f"{name} 찾았어요 화면", width, height)
    check(f"{name}: 단추가 화면 안에 다 보임", (lambda n: n and int(re.findall(r'\d+', n['bounds'])[3]) <= height)(find(rid="button_found")))
    shell("input keyevent 25")
    until(lambda: not loud(), 4)
    home()
shell("wm size reset; wm density reset; settings put system font_scale 1.0")
check("죽은 적 없음", "FATAL EXCEPTION" not in shell("logcat -d -s AndroidRuntime:E"), shell("logcat -d -s AndroidRuntime:E | head -20"))
finish()
