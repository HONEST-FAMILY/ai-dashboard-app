import struct, zlib
from kit import *

chance = np.random.default_rng(5)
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


def bars():
    top, bottom = 0, 0
    for kind, y1, y2 in re.findall(r"type=(?:ITYPE_)?(STATUS_BAR|statusBars|NAVIGATION_BAR|navigationBars) frame=\[\d+,(\d+)\]\[\d+,(\d+)\]", shell("dumpsys window")):
        if kind.lower().startswith("status"):
            top = max(top, int(y2))
        else:
            bottom = max(bottom, int(y2) - int(y1))
    return top, bottom


def pixels():
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True, timeout=30).stdout
    width, height = np.frombuffer(raw[:8], "<u4")
    return np.frombuffer(raw[-int(width) * int(height) * 4:], np.uint8).reshape(int(height), int(width), 4)[:, :, :3].astype(int)


def clear_of_bars(name, height, bottom_too):
    top, bottom = bars()
    said = [(n["text"][:14], *map(int, re.findall(r"\d+", n["bounds"]))) for n in nodes() if n.get("text") and APP in n.get("package", "")]
    high = min((y1 for _, _, y1, _, _ in said), default=-1)
    low = max((y2 for _, _, _, _, y2 in said), default=height + 1)
    return check(f"{name}: 위아래 막대에 글자가 안 가림", (bottom_too == "only" or high >= top) and (not bottom_too or low <= height - bottom), ((top, height - bottom), (high, low)))


def write(path, x):
    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    h, w = x.shape[:2]
    lines = np.hstack([np.zeros((h, 1), np.uint8), x.astype(np.uint8).reshape(h, w * 3)]).tobytes()
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(lines, 6)) + chunk(b"IEND", b""))


def whole_screen_blinks(name, keep=None):
    frames, yellow = [], None
    end = time.time() + 12
    while time.time() < end and (len(frames) < 5 or max(f[1] for f in frames) - min(f[1] for f in frames) < 50 or (keep and yellow is None)):
        x = pixels()
        h, w = x.shape[:2]
        spots = [x[y, w // 3] for y in (3, h // 2, h - 4)]
        frames.append((int(max(np.abs(a - b).max() for a in spots for b in spots)), int(spots[1][2])))
        if spots[1][2] < 90:
            yellow = x
        time.sleep(float(chance.random()) * 0.7)
    if keep and yellow is not None:
        write(OUT + keep + ".png", yellow)
    blue = [b for _, b in frames]
    return check(f"{name}: 맨 위부터 맨 아래까지 한 색으로 깜빡임", max(s for s, _ in frames) <= 12 and max(blue) - min(blue) >= 50, frames)


def turned(buttons):
    if API >= 29:
        shell(f"cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.{'threebutton' if buttons else 'gestural'}")
        time.sleep(4)
    return shell("settings get secure navigation_mode")


API = start()
ready(family=(("아들", SON), ("둘째 이모네 가게", AUNT)))
normal()
light()
info("화면", awake())
shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")
shell(f"appops set {APP} AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore")
for name, width, height, density, font in VIEWS:
    if name in ("s25", "s25_big"):
        info("아래 막대", turned(name == "s25"))
    dress(width, height, density, font)
    launch()
    time.sleep(1)
    shot(f"{name}_main")
    fits(f"{name} 준비된 화면", width, height)
    clear_of_bars(f"{name} 준비된 화면", height, False)
    for page in range(2):
        shell(f"input swipe {width // 2} {int(height * .8)} {width // 2} {int(height * .25)} 250")
        time.sleep(0.8)
        shot(f"{name}_main{page + 2}")
        fits(f"{name} 준비된 화면 {page + 2}", width, height)
    for _ in range(4):
        shell(f"input swipe {width // 2} {int(height * .8)} {width // 2} {int(height * .2)} 150")
    time.sleep(0.8)
    clear_of_bars(f"{name} 맨 아래까지 내린 화면", height, "only")
    shell(f"am force-stop {APP}")
    launch()
    tap(find(rid="button_try"))
    time.sleep(3)
    shot(f"{name}_found")
    fits(f"{name} 찾았어요 화면", width, height)
    clear_of_bars(f"{name} 찾았어요 화면", height, True)
    whole_screen_blinks(f"{name} 찾았어요 화면", f"{name}_found")
    check(f"{name}: 단추가 화면 안에 다 보임", (lambda n: n and int(re.findall(r'\d+', n['bounds'])[3]) <= height)(find(rid="button_found")))
    shell("input keyevent 25")
    until(lambda: not loud(), 4)
    home()
shell("wm size reset; wm density reset; settings put system font_scale 1.0")
time.sleep(2)


def tried():
    launch()
    for _ in range(4):
        shell("input swipe 540 700 540 1900 120")
    tap(until(lambda: find(rid="button_try"), 5))
    went = until(loud, 5, 0.1)
    time.sleep(2)
    return went and top() == "FoundActivity"


@scene("뒤로 가기")
def back():
    for name, command in (("뒤로 단추", "input keyevent 4"), ("옆에서 미는 뒤로 가기", "input swipe 2 1200 620 1200 180")):
        up = tried()
        shell(command)
        check(f"'찾았어요' 화면에서 {name}로 나가도 소리가 꺼짐", up and until(lambda: not loud(), 4, 0.1), (up, top(), shell("settings get secure navigation_mode")))
        if loud():
            quit_ring()


@scene("눕힌 화면")
def lying():
    shell("settings put system accelerometer_rotation 0; settings put system user_rotation 1")
    time.sleep(2)
    up = tried()
    shot("lying_found")
    button = find(rid="button_found")
    y = int(re.findall(r"\d+", button["bounds"])[3]) if button else 9999
    check("폰이 누워 있어도 단추가 다 보임", up and y <= 1080, (up, y))
    whole_screen_blinks("눕힌 찾았어요 화면")
    quit_ring()
    shell("settings put system user_rotation 0")


check("죽은 적 없음", not crashes(), crashes()[:1])
finish()
