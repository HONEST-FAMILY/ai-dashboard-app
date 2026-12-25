from bells import *

begin()
shell("logcat -G 16M")
SCREEN = f"{APP}/.voice.VoiceSettingsActivity"
VIEWS = [("cover", 1080, 2520, 420, False, 1.0), ("inner", 1968, 2184, 420, False, 1.0), ("dark", 1080, 2520, 420, True, 1.0), ("big", 1080, 2340, 480, False, 1.3), ("huge", 1080, 2340, 480, True, 2.0)]
size = [1080, 2400]


def dress(width, height, density, night, font):
    size[:] = [width, height]
    shell(f"wm size {width}x{height}; wm density {density}; settings put system font_scale {font}; cmd uimode night {'yes' if night else 'no'}")
    time.sleep(3)


def plain():
    shell("wm size reset; wm density reset; settings put system font_scale 1.0; cmd uimode night no")
    got = re.search(r"(\d+)x(\d+)", shell("wm size | tail -1"))
    size[:] = [int(got[1]), int(got[2])]
    time.sleep(2)


def screen():
    shell(f"am force-stop com.android.settings; am start -n {SCREEN}")
    until(lambda: "VoiceSettings" in top(), 8, 0.3)
    time.sleep(1.5)


def swipe(up_=True):
    w, h = size
    a, b = (0.75, 0.35) if up_ else (0.35, 0.8)
    shell(f"input swipe {w // 2} {int(h * a)} {w // 2} {int(h * b)} 400")
    time.sleep(0.9)


def reach(text, tries=14, part=False):
    for _ in range(tries):
        node = find(text, part=part)
        if node:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
            if y1 > size[1] * 0.08 and y2 < size[1] * 0.93:
                return node
        swipe()
    return None


def top_of():
    for _ in range(8):
        w, h = size
        shell(f"input swipe {w // 2} {int(h * 0.3)} {w // 2} {int(h * 0.9)} 150")
    time.sleep(0.8)


def label(text):
    node = reach(text)
    if not node:
        return None
    y = sum(int(v) for v in re.findall(r"\d+", node["bounds"])[1::2]) / 2
    for n in nodes():
        if n.get("resource-id", "").endswith("/text_check_state"):
            a = list(map(int, re.findall(r"\d+", n["bounds"])))
            if abs((a[1] + a[3]) / 2 - y) < 160:
                return n.get("text")
    return ""


@part
def first_look():
    plain()
    overlay(False)
    screen()
    shot("s0_top")
    check("먼저 해 주세요에 '다른 앱 위에 표시'가 있음", find("다른 앱 위에 표시") or reach("다른 앱 위에 표시"), texts()[:12])
    top_of()
    title = reach("음악, 앱 열기, 전화")
    shot("s1_section")
    check("구역 이름이 있음", title is not None)
    check("세 줄이 다 있음", reach("전화 걸기") and reach("노래 제목 읽기"), texts()[-14:])
    shot("s2_section")


OURS = "AI 대시보드"


def ours(back_most=5):
    for _ in range(back_most):
        if "VoiceSettings" in top():
            break
        back()
        time.sleep(1)
    time.sleep(1.2)
    return "VoiceSettings" in top()


def guarded():
    return shell(f"appops get {APP} ACCESS_RESTRICTED_SETTINGS").split(";")[0].strip()


def overlay_screen():
    tap(reach("음악, 앱 열기, 전화") and reach("다른 앱 위에 표시"))
    on = until(lambda: "settings" in top().lower() and "VoiceSettings" not in top(), 8, 0.3)
    return on and until(lambda: find(OURS), 8, 0.5)


@part
def shut():
    shell(f"appops set {APP} ACCESS_RESTRICTED_SETTINGS deny")
    screen()
    row = overlay_screen()
    time.sleep(1)
    shot("s3_overlay_screen")
    check("켜기를 누르면 폰 설정이 열림", row, [top(), texts()[:3]])
    check("안 켜고 돌아오면 푸는 차례가 보임", ours() and reach("제한된 설정 허용", part=True), texts()[-8:])
    shot("s4_guide")
    tap(reach("앱 정보 열기"))
    until(lambda: find("App info"), 8, 0.5)
    time.sleep(1)
    more = find("More options")
    shot("s5_app_info")
    info("막힌 줄을 눌러 보기 전 앱 정보", ["점 셋 있음" if more else "점 셋 없음", guarded(), top()])
    ours()
    tap(overlay_screen())
    switch = until(lambda: find("Allow display over other apps"), 6, 0.5)
    shot("s6_blocked")
    before = guarded()
    tap(switch)
    time.sleep(2)
    said = texts()
    shot("s6b_blocked_said")
    info("막힌 스위치를 누르면", [said, before, guarded(), top()])
    tap(find("OK") or find("Close") or find("Got it"))
    time.sleep(1)
    check("돌아오면 푸는 차례가 그대로 있음", ours() and reach("제한된 설정 허용", part=True), top())
    tap(reach("앱 정보 열기"))
    until(lambda: find("App info"), 8, 0.5)
    more = until(lambda: find("More options"), 4, 0.5)
    tap(more)
    time.sleep(1)
    shot("s7_app_info_more")
    allow = find("Allow restricted settings")
    info("점 셋을 누르면", [texts()[-6:], guarded()])
    check("안내글대로 하면 앱 정보에 '제한된 설정 허용'이 나옴", more and allow, guarded())
    tap(allow)
    time.sleep(2)
    shot("s8_allowed")
    info("허용을 누른 뒤", [guarded(), top(), texts()[:6]])
    check("제한이 풀림", "allow" in guarded(), guarded())
    ours()


@part
def turning_on():
    if "allow" not in guarded():
        shell(f"appops set {APP} ACCESS_RESTRICTED_SETTINGS allow")
    screen()
    tap(overlay_screen())
    time.sleep(1.5)
    tap(until(lambda: next((n for n in nodes() if n.get("checkable") == "true"), None), 5, 0.5))
    time.sleep(1.5)
    shot("s9_overlay_on")
    info("켠 뒤", [top(), shell(f"appops get {APP} SYSTEM_ALERT_WINDOW")])
    back_ = ours()
    shot("s9b_after_on")
    check("켜고 돌아오면 줄이 켜진 모양이 되고 푸는 차례가 사라짐", back_ and "overlay" in able().get("can", "") and label("다른 앱 위에 표시") == "" and not find("제한된 설정 허용", part=True), [able().get("can"), texts()[:14]])


@part
def titles():
    screen()
    tap(reach("노래 제목 읽기"))
    on = until(lambda: "VoiceSettings" not in top(), 8, 0.3)
    time.sleep(1.5)
    shot("s10_titles_screen")
    info("알림 접근 화면", [top(), texts()[:14]])
    tap(next((n for n in nodes() if n.get("checkable") == "true"), None))
    time.sleep(1.5)
    shot("s10b_titles_ask")
    tap(find("Allow") or find("허용"))
    time.sleep(3)
    back()
    time.sleep(1)
    screen()
    check("노래 제목 읽기가 켜짐", on and "titles" in able().get("can", "") and label("노래 제목 읽기") == "", [able().get("can"), top()])
    got = ask("read")
    check("화면에서 켜도 알림을 읽는 일꾼은 안 붙음", got.startswith("listener false kept 0"), got)
    shell(f"am start -n {APP}/.ConversationCollectorSettingsActivity")
    time.sleep(2)
    shot("s11_collector")
    check("대화 수집기는 꺼진 그대로", not [n for n in nodes() if n.get("checkable") == "true" and n.get("checked") == "true"], texts()[:10])
    back()


@part
def calls():
    shell(f"pm revoke {APP} android.permission.CALL_PHONE")
    time.sleep(2)
    wake_app()
    screen()
    check("전화 줄에 허용 단추", label("전화 걸기") == "허용", label("전화 걸기"))
    tap(reach("전화 걸기"))
    node = until(lambda: next((n for n in nodes() if n.get("resource-id", "").endswith("permission_allow_button")), None), 8, 0.4)
    shot("s12_calls")
    tap(node)
    time.sleep(1.5)
    check("허용하면 줄이 켜짐", node and label("전화 걸기") == "" and "calls" in able().get("can", ""), able().get("can"))
    shell(f"pm revoke {APP} android.permission.CALL_PHONE")
    time.sleep(2)
    wake_app()
    for n in range(3):
        screen()
        tap(reach("전화 걸기"))
        time.sleep(2)
        deny = next((n for n in nodes() if n.get("resource-id", "").split("/")[-1] in ("permission_deny_and_dont_ask_again_button", "permission_deny_button")), None)
        if deny:
            tap(deny)
            time.sleep(1.2)
        else:
            break
    shot("s13_calls_shut")
    check("두 번 거절해 더 안 물으면 앱 정보로 데려감", n > 0 and "VoiceSettings" not in top() and "settings" in top().lower(), [n, top()])
    shell(f"pm grant {APP} android.permission.CALL_PHONE")


@part
def list_of_clocks():
    now = clock()
    ended(do(timer("s1", 3000, "라면"), {"act": "alarm", "id": "s2", "at": int(now + 7200) * 1000, "days": [1, 2, 3, 4, 5], "label": "출근"}))
    screen()
    check("맞춰 둔 것이 설정 화면에 보임", reach("맞춰 둔 알람과 타이머") and reach("라면 타이머") and reach("출근 알람"), texts()[-12:])
    shot("s14_clocks")
    tap(reach("라면 타이머"))
    time.sleep(1)
    shot("s15_remove")
    check("지울지 물음", find("지울까요?", part=True), texts())
    tap(find("그대로 두기"))
    time.sleep(0.8)
    check("그대로 두면 남아 있음", len(clocks()[0]) == 2, clocks())
    tap(reach("라면 타이머"))
    time.sleep(1)
    buttons = [n for n in nodes() if n.get("text") == "지우기" and n.get("clickable") == "true" and "Button" in n.get("class", "")]
    tap(buttons[-1] if buttons else None)
    time.sleep(1)
    check("지우면 사라짐", [row["id"] for row in clocks()[0]] == ["s2"] and not find("라면 타이머"), clocks())


@part
def straight_there():
    seen = []
    for name, width, height, density, night, font in (VIEWS[0], VIEWS[1], VIEWS[4]):
        dress(width, height, density, night, font)
        shell(f"am start --activity-clear-task -n {SCREEN} --ez acts true")
        until(lambda: "VoiceSettings" in top(), 8, 0.3)
        time.sleep(3.5)
        shot(f"s16_straight_{name}")
        seen.append([text for text in ("음악, 앱 열기, 전화", "다른 앱 위에 표시", "전화 걸기", "노래 제목 읽기") if find(text)])
    plain()
    check("답 화면의 단추로 들어오면 새 구역이 바로 보임", all(len(row) >= 3 for row in seen[:2]) and len(seen[2]) >= 1, seen)


@part
def looks():
    ended(do(timer("s1", 3000, "된장찌개 두부 넣기")))
    for name, width, height, density, night, font in VIEWS:
        overlay(False)
        dress(width, height, density, night, font)
        screen()
        shot(f"v_{name}_1")
        reach("음악, 앱 열기, 전화", tries=20)
        shot(f"v_{name}_2")
        end = reach("맞춰 둔 알람과 타이머", tries=20)
        shot(f"v_{name}_3")
        check(f"{name}: 새 구역이 끝까지 보임", end is not None, texts()[-6:])
        ended(do(timer("v1", 4, "된장찌개 두부 넣기")))
        at = due("v1")
        dark()
        wait_ring(at)
        leave(at, 2)
        shot(f"v_{name}_ring")
        check(f"{name}: 울리는 화면", ring_screen() and find("끄기") and find("5분 뒤 다시"), [top(), texts()])
        ended(do({"act": "clock_stop"}))
        time.sleep(1)
        shell("input keyevent 224; wm dismiss-keyguard")
    plain()
    off()


problems()
finish()
