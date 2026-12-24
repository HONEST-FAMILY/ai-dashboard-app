import traceback
from chat import *

SCREEN = f"{APP}/.look.LookPermissionActivity"
KINDS = ["contacts", "messages", "calls", "recordings", "photos", "files"]
PROBE = f"content://{APP}.probe"
VIEWS = [("cover", 1080, 2520, 420, False, 1.0), ("inner", 1968, 2184, 420, False, 1.0), ("dark", 1080, 2520, 420, True, 1.0), ("big", 1080, 2340, 480, False, 1.3), ("huge", 1080, 2340, 480, True, 2.0)]


def field():
    shell(f"content call --uri {PROBE} --method field")
    try:
        return json.loads(shell(f"content read --uri {PROBE}/probe-out"))["field"]
    except (ValueError, KeyError):
        return None


def dress(width, height, density, night, font):
    shell(f"wm size {width}x{height}; wm density {density}; settings put system font_scale {font}; cmd uimode night {'yes' if night else 'no'}")
    time.sleep(3)


def plain():
    shell("wm size reset; wm density reset; settings put system font_scale 1.0; cmd uimode night no")
    time.sleep(2)


def fresh(mode="allow"):
    adb("uninstall", APP)
    info("새로 설치", adb("install", "app.apk", timeout=180))
    korean()
    shell(f"appops set {APP} ACCESS_RESTRICTED_SETTINGS {mode}")


def start(*kinds):
    shell(f"am start -n {SCREEN}" + (f" --esal kinds {','.join(kinds)}" if kinds else ""))
    time.sleep(2)


def dialog(*ids, seconds=10):
    return until(lambda: next((n for n in nodes() if n.get("resource-id", "").split("/")[-1] in ids), None), seconds, 0.4)


def press(*ids, seconds=10):
    node = dialog(*ids, seconds=seconds)
    tap(node)
    time.sleep(1.2)
    return node is not None


def top():
    return (re.search(r"topResumedActivity=.*? (\S+/\S+) ", shell("dumpsys activity activities")) or ["", ""])[1]


def mine():
    return "LookPermissionActivity" in top()


def views(state):
    for name, width, height, density, night, font in VIEWS:
        dress(width, height, density, night, font)
        until(mine, 6, 0.5)
        shot(f"p_{state}_{name}_1")
        w, h = width, height
        shell(f"input swipe {w // 2} {int(h * 0.85)} {w // 2} {int(h * 0.1)} 300")
        time.sleep(1)
        shot(f"p_{state}_{name}_2")
        for _ in range(4):
            shell(f"input swipe {w // 2} {int(h * 0.85)} {w // 2} {int(h * 0.1)} 300; input swipe {w // 2} {int(h * 0.85)} {w // 2} {int(h * 0.1)} 300")
            time.sleep(1)
            last = texts()
            if any("모아 두거나 지우지 않아요" in t for t in last):
                break
        shot(f"p_{state}_{name}_3")
        check(f"{state} {name}: 맨 아래 글까지 보임", any("모아 두거나 지우지 않아요" in t for t in last), last[-2:])
        shell(f"input swipe {w // 2} {int(h * 0.2)} {w // 2} {int(h * 0.95)} 200; input swipe {w // 2} {int(h * 0.2)} {w // 2} {int(h * 0.95)} 200; input swipe {w // 2} {int(h * 0.2)} {w // 2} {int(h * 0.95)} 200")
        time.sleep(1)
    plain()


def settings_row():
    begin()
    shell(f"am start -n {APP}/.voice.VoiceSettingsActivity")
    time.sleep(3)
    node = find(text="폰 안 찾아보기")
    shot("s_settings")
    seen = [t for t in texts() if "켜짐" in t]
    check("설정 화면에 줄과 켜진 개수", node is not None and any("6개 가운데 5개 켜짐" in t for t in seen), seen)
    tap(node)
    time.sleep(2)
    check("누르면 열리고 바로 묻지는 않음", mine() and dialog("permission_allow_button", seconds=2) is None, top())
    check("켜진 개수가 같음", find(text="6개 가운데 5개 켜짐") is not None, texts()[:6])
    back()
    time.sleep(1)


def one_by_one():
    fresh()
    check("처음에는 하나도 안 켜짐", field() == "none", field())
    start()
    check("여섯 줄과 단추", all(find(text=t) for t in ("연락처", "문자", "통화 기록", "통화 녹음")) and find(rid="button_look_all"), texts()[:14])
    views("none")
    start("contacts")
    check("허용을 바로 물음", dialog("permission_allow_button") is not None, top())
    press("permission_deny_button")
    check("거절해도 화면은 그대로", mine() and field() == "none", (top(), field()))
    start("calls")
    press("permission_allow_button")
    check("허용하면 화면이 저절로 닫힘", not mine() and field() == "calls", (top(), field()))
    start("contacts")
    press("permission_deny_and_dont_ask_again_button", "permission_deny_button")
    time.sleep(1)
    shot("p_fixed")
    check("다시 묻지 않음이면 길을 알려 줌", find(rid="text_guide") is not None and "‘권한’ → ‘연락처’" in (find(rid="text_guide") or {}).get("text", ""), (find(rid="text_guide") or {}).get("text"))
    tap(find(rid="button_app_info"))
    time.sleep(2)
    check("앱 정보가 열림", "settings" in top().lower(), top())
    shell(f"pm grant {APP} android.permission.READ_CONTACTS")
    back()
    time.sleep(2)
    check("허용하고 돌아오면 닫힘", not mine() and field() == "contacts,calls", (top(), field()))


def blocked():
    fresh("deny")
    start("messages")
    time.sleep(1)
    shot("p_blocked_0")
    info("막혔다는 창", (top(), texts()[:6]))
    asked = dialog("permission_allow_button", seconds=2)
    check("막힌 앱에는 허용 창이 안 뜸", asked is None, texts()[:4])
    if not mine():
        for label in ("OK", "Close", "Got it", "확인", "닫기"):
            if tap(find(text=label)):
                break
        time.sleep(1.5)
    shot("p_blocked_1")
    guide = (find(rid="text_guide") or {}).get("text", "")
    check("세 줄로 푸는 길을 알려 줌", mine() and "제한된 설정 허용" in guide and guide.count("\n") == 2, (top(), guide))
    views("blocked")
    start("messages")
    time.sleep(1)
    check("또 물어도 막혀 있으면 길이 그대로 있음", mine() and find(rid="text_guide") is not None, top())
    tap(find(rid="button_app_info"))
    time.sleep(2.5)
    shot("p_blocked_2")
    tap(find(text="More options") or find(text="옵션 더보기"))
    time.sleep(1)
    shot("p_blocked_3")
    menu = find(text="Allow restricted settings") or find(text="제한된 설정 허용")
    check("앱 정보에 풀어 주는 메뉴가 있음", menu is not None, texts()[-6:])
    tap(menu)
    time.sleep(2)
    if "allow" not in shell(f"appops get {APP} ACCESS_RESTRICTED_SETTINGS"):
        info("메뉴로 안 풀려서 명령으로 풂", shell(f"appops get {APP} ACCESS_RESTRICTED_SETTINGS"))
        shell(f"appops set {APP} ACCESS_RESTRICTED_SETTINGS allow")
    back()
    time.sleep(1.5)
    if "settings" in top().lower():
        back()
    shot("p_blocked_4")
    check("돌아오면 저절로 다시 물음", dialog("permission_allow_button") is not None, (top(), texts()[:4]))
    press("permission_allow_button")
    check("허용하면 닫히고 문자가 켜짐", not mine() and field() == "messages", (top(), field()))


def all_at_once():
    fresh()
    start()
    tap(find(rid="button_look_all"))
    time.sleep(1.5)
    steps = 0
    while steps < 8:
        node = dialog("permission_allow_all_button", "permission_allow_button", seconds=5)
        if not node:
            break
        if steps in (0, 1, 4):
            shot(f"p_all_{steps}")
        tap(node)
        steps += 1
        time.sleep(1.2)
    time.sleep(1.5)
    shot("p_all_files")
    check("다섯을 잇달아 묻고 모든 파일 화면이 열림", steps == 5 and "settings" in top().lower(), (steps, top()))
    switch = next((n for n in nodes() if "Switch" in n.get("class", "")), None) or find(text="Allow access to manage all files")
    tap(switch)
    time.sleep(1)
    back()
    time.sleep(2)
    check("모두 켜짐", find(text="모두 켜져 있어요") is not None and find(rid="button_look_all") is None and field() == ",".join(KINDS), (texts()[:8], field()))
    views("done")
    shell(f"pm revoke {APP} android.permission.READ_MEDIA_IMAGES; pm grant {APP} android.permission.READ_MEDIA_VISUAL_USER_SELECTED; appops set --uid {APP} MANAGE_EXTERNAL_STORAGE deny")
    time.sleep(1)
    start()
    down = [t for t in texts()]
    check("고른 사진만 보일 때", find(text="사진 (고른 것만)") is not None and find(text="모두 허용") is not None and field().endswith("photos:some"), (down[:20], field()))
    shot("p_some")


def turning():
    fresh()
    start("messages")
    check("묻는 중", dialog("permission_allow_button") is not None)
    dress(1968, 2184, 420, False, 1.0)
    time.sleep(2)
    shot("p_turned")
    if not dialog("permission_allow_button", seconds=4):
        info("접었다 펴면 창이 닫힘", (top(), texts()[:5]))
    press("permission_allow_button", seconds=3)
    check("묻는 중에 폰을 펴도 이어짐", field() == "messages", (top(), field()))
    plain()


def safely(name, work, *args):
    try:
        return work(*args)
    except Exception:
        check(name, False, traceback.format_exc()[-1500:])


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
adb("root")
time.sleep(3)
boot_wait()
safely("설정 화면", settings_row)
safely("하나씩", one_by_one)
safely("제한된 설정", blocked)
safely("한 번에", all_at_once)
safely("펴고 접기", turning)
info("앱 오류", shell("logcat -d | grep -E 'FATAL|ANR in|AndroidRuntime: ' | tail -20"))
finish()
