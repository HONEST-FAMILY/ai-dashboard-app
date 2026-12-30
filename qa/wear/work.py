from lib import *

WORK = PKG + "/com.honestfamily.dashboard.wear.WatchActivity"
WTILE = PKG + "/com.honestfamily.dashboard.wear.work.WorkTile"
RECEIVER = PKG + "/com.honestfamily.dashboard.wear.work.WorkReceiver"
LOOK = "com.honestfamily.dashboard.work.LOOK"
PART = sys.argv[1] if len(sys.argv) > 1 else "a1"
P = PART[0]
SCALE = {"a": 1.0, "b": 1.24}.get(P, 1.0)
A = "가을 신상품 상세페이지 시안 만들기"
B = "소개 영상 자막 고치기"
C = "세금계산서 두 장 발행"
D = "홈페이지 첫 화면에"
E = "회원가입 화면 오류 고치기"
F = "문의 답장 문구 다듬기"
G = "예약 확인 문자가 두 번"
H = "지난달 방문자 정리"
OTHERS = "AI가 끝낸 다른 일"
LOOSE = 1000000000
ACTS = PKG + "/com.honestfamily.dashboard.wear.StretchActivity"


def board():
    return json.load(urllib.request.urlopen(MOCK + "/ctl/work", timeout=20))


def item(n):
    return next((i for i in board()["items"] if i["id"] == n), None)


def posts(kind=None):
    return [r["body"] for r in mlog() if r["m"] == "POST" and "/work/" in r["p"] and (kind is None or r["body"]["type"] == kind)]


def open_work(extra=""):
    return shell(f"am start -W -n {WORK} {extra}")


def begin(scenario="day", token="mock-token-1", asked=True, grant=True, start=True, wait=3.0, gym="strength"):
    if flying:
        flight(False)
    stop()
    shell(f"pm clear {PKG}")
    if api() >= 33:
        shell(f"pm {'grant' if grant else 'revoke'} {PKG} android.permission.POST_NOTIFICATIONS")
    ctl(reset=gym, fault="none", work={"reset": scenario})
    if token:
        put_file("shared_prefs/hf_wear.xml", xml_prefs({"token": token}))
    put_file("shared_prefs/hf_work.xml", xml_prefs({"asked": asked}))
    if start:
        open_work()
        time.sleep(wait)


def box():
    try:
        return json.loads(read_file("files/work/saved.json")).get("ops")
    except ValueError:
        return None


def rows(seen=None):
    out = []
    for n in nodes() if seen is None else seen:
        said = label(n)
        if said.endswith(" 완료") and n.get("clickable") == "true":
            out.append((middle(n)[1], said[:-3]))
    return [t for _, t in sorted(out)]


def ring(text):
    n = scroll_to(text + " 완료")
    if n:
        poke(*middle(n))
    return bool(n)


def open_row(text, tries=14):
    n = scroll_to(text, tries)
    if not n:
        return False
    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n["bounds"]))
    poke(x1 + (x2 - x1) * 0.62, (y1 + y2) // 2)
    time.sleep(1.2)
    return True


def button(text, tries=9):
    last = None
    for _ in range(tries):
        n = find(text, False)
        if n:
            y, h = middle(n)[1], size()[1]
            if h * 0.2 < y < h * 0.82 or y == last:
                poke(*middle(n))
                return True
            last = y
        swipe(96, 130, 96, 75, 350)
        time.sleep(0.9)
    return False


def walk(name=None, turns=9):
    out, last, same = [], None, 0
    for i in range(turns):
        seen = nodes()
        mark = [(label(n), n["bounds"]) for n in seen if label(n)]
        same = same + 1 if mark == last else 0
        if same == 2:
            break
        last = mark
        out += [t for t, _ in mark if t not in out]
        if name:
            shot(f"{P}{name}_{i + 1}")
        swipe(96, 140, 96, 62, 400)
        time.sleep(0.9)
    return out


def hold(text, tries=14, side=0.62):
    n = scroll_to(text, tries)
    if not n:
        return False
    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n["bounds"]))
    poke(x1 + (x2 - x1) * side, (y1 + y2) // 2, 900)
    time.sleep(1.2)
    return True


def asked():
    return [r["p"] for r in mlog() if "/work/today/texts" in r["p"]]


def leave(name, sign="남은"):
    back_swipe()
    check(P + f"{name}에서 오른쪽으로 밀면 돌아감", find(sign) if sign else rows(), texts())


def write(word, name):
    time.sleep(3)
    shot(P + f"_input_{name}")
    info("입력 창", [top(), texts()[:12]])
    info("자판을 연 횟수", keyboard())
    tap_keys(word)
    time.sleep(2)
    shot(P + f"_typed_{name}")
    tap(159, 56)
    time.sleep(1.5)


def rung(since):
    out = []
    for spots, line in buzzes()[1]:
        if not spots or spots[0] < since - 0.3 or "ALARM" not in line:
            continue
        long = re.search(r"duration:\s*(\d+)", line)
        beats = len(re.findall(r"=\d+ms\(amplitude=(?!0\.0)", line.split("original:")[0]))
        how = re.search(r"\|\s*(finished\w*|cancelled\w*|ignored\w*|running|forwarded\w*)", line)
        if not (long and int(long[1]) < 100):
            out.append([round(spots[0] - since, 1), int(long[1]) if long else line[:300], beats, how[1] if how else line[:160]])
    return sorted(out, key=lambda r: r[0])


def own_buzz(since):
    zone, out = shell("date +%z"), []
    for line in shell("dumpsys vibrator_manager", 60).splitlines():
        m = re.search(r"(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})", line)
        if m and "NOTIFICATION" in line and "ignored" not in line:
            when = datetime.datetime.strptime(f"{kst().year}-{m[1]}{zone}", "%Y-%m-%d %H:%M:%S.%f%z").timestamp() - gap
            if when > since - 0.3:
                out.append(line.strip()[:260])
    return out


def rings(name, since, rounds=3, wait=7.0):
    time.sleep(wait)
    got = rung(since)
    whole = rounds * 1480 + (rounds - 1) * 700
    return check(name, len(got) == 1 and got[0][2] == rounds * 3 and abs(got[0][1] - whole) < 500, got or last_buzz())


def calm(name, since, wait=3.0):
    time.sleep(wait)
    got = rung(since)
    return check(name, not got, got)


def ended(n, **more):
    ctl(work={"id": n, "end": more.pop("state", "done"), "more": more})


def working(n):
    ctl(work={"id": n, "begin": True})
    tell("LOOK")
    time.sleep(3)


def left_until_look():
    said = alarm()
    m = re.search(r"whenElapsed=\+(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?", said)
    return (int(m[1] or 0) * 3600 + int(m[2] or 0) * 60 + int(m[3] or 0) if m else -1), said


def transport():
    raw = shell("dumpsys connectivity", 60)
    m = re.search(r"Active default network: (\d+)", raw)
    line = next((l for l in raw.splitlines() if m and f"network{{{m[1]}}}" in l and "Transports:" in l), "")
    return (re.search(r"Transports: ([\w|]+)", line) or ["", "?"])[1]


def wifi():
    shell("svc wifi enable; svc data disable")
    got = until(lambda: "WIFI" in transport(), 25, 2)
    if not got:
        shell("svc data enable")
    until(online, 40, 1)
    info("연결", transport())
    return bool(got)


def first():
    begin(token=None, asked=False, grant=False, wait=1)
    check(P + "로그인 전이면 연결 코드", wait_text("K7M3QX"), texts())
    shot(P + "00_code")
    ctl(linked=True)
    if api() >= 33:
        check(P + "폰에서 코드를 넣으면 저절로 넘어가 알림을 물어봄", wait_text("알림을 켤까요", 20), texts())
        time.sleep(1)
        shot(P + "01_ask")
        seen = texts()
        check(P + "알림 물음에 켜기와 나중에가 보임", "켜기" in seen and "나중에" in seen, seen)
        press_row("나중에")
    check(P + "그다음은 목록", wait_text("남은 6개", 20), texts())
    time.sleep(1)
    shot(P + "02_list")
    seen = nodes()
    check(P + "첫 줄은 오늘 첫 일", rows(seen)[:1] == [A], [rows(seen), [label(n) for n in seen if label(n)]])
    check(P + "제목 위에 프로젝트 이름", find("꽃집 쇼핑몰, " + A, all_nodes=seen) or find("꽃집 쇼핑몰", False, seen), [label(n) for n in seen if label(n)])


def look():
    begin()
    shot(P + "03_top")
    a = texts()
    said = rotary(3)
    time.sleep(0.8)
    if said != NO_BEZEL:
        check(P + "테두리를 돌리면 목록이 움직임", a != texts(), said)
    rotary(-9)
    time.sleep(0.8)
    for i in range(1, 6):
        swipe(96, 140, 96, 62, 400)
        time.sleep(0.9)
        shot(P + f"04_scroll{i}")
    to_top()
    check(P + "AI가 하는 일은 아래에 따로", scroll_to("AI에게 맡긴 일 1개", 14) and scroll_to(E), texts())
    seen = texts()
    check(P + "AI 줄에 걸린 시간", any("18분째" in t or "19분째" in t for t in seen), seen)
    check(P + "AI 줄에도 프로젝트 이름", any("수영 강습 예약" in t for t in seen), seen)
    n = bottom("밀린 일")
    check(P + "밀린 일 2개", n and "2개" in label(n), n and label(n))
    n = bottom("내일 할 일")
    check(P + "내일 할 일 1개", n and "1개" in label(n), n and label(n))
    bottom("설정")
    time.sleep(0.5)
    shot(P + "05_menu")
    press_row("설정")
    time.sleep(1)
    shot(P + "06_options")
    seen = walk("06_options", 4)
    check(P + "설정에 알림 스위치와 진동 확인과 버전", all(any(w in t for t in seen) for w in ("AI 일이 끝나면 알리기", "진동 확인", "버전")), seen)
    leave("설정", "설정")


def back_and_forth():
    begin()
    open_row(A)
    shot(P + "10_page")
    seen = texts()
    check(P + "일을 누르면 완료와 말로 시키기", all(t in seen for t in ("완료", "말로 시키기")), seen)
    button("말로 시키기")
    write("draft", "order")
    shot(P + "11_ordered")
    seen = nodes()
    check(P + "맡긴 일은 내 차례에서 빠지고 다음 일이 맨 위", rows(seen)[:1] == [B] and A not in rows(seen), rows(seen))
    until(lambda: posts("order"), 20, 0.5)
    got = posts("order")
    check(P + "말한 그대로 AI에게 감", len(got) == 1 and got[0]["id"] == 1 and got[0]["text"].lower() == "draft", got)
    to_top()
    ring(B)
    time.sleep(0.5)
    shot(P + "12_done_pill")
    seen = nodes()
    check(P + "완료하면 다음 일이 맨 위", rows(seen)[:1] == [C], rows(seen))
    check(P + "되돌리기가 잠깐 보임", find("되돌리기", all_nodes=seen), [label(n) for n in seen if label(n)])
    check(P + "잠시 뒤 서버에도 완료", until(lambda: item(2)["done"], 15, 0.5), posts("done"))
    since = time.time()
    ctl(work={"id": 1, "end": "done"})
    check(P + "AI가 끝내면 저절로 맨 위로", until(lambda: rows()[:1] == [A], 45, 1), rows())
    shot(P + "13_ai_ended")
    seen = texts()
    check(P + "AI가 다 했다고 적힘", any("AI가 다 했어요" in t for t in seen), seen)
    check(P + "AI가 끝낸 줄에도 프로젝트 이름이 남음", any("꽃집 쇼핑몰" in t for t in seen), seen)
    check(P + "올라온 일이 가려지지 않고 맨 위부터 보임", any("남은 5개" in t for t in seen), seen)
    rings(P + "보고 있을 때 끝나도 운동 타이머 끝 진동이 세 번 이어짐", since)
    open_row(A)
    shot(P + "14_review")
    seen = texts()
    check(P + "다시 연 일은 맨 위부터 보임", "꽃집 쇼핑몰" in seen and any("AI가 다 했어요" in t for t in seen), seen)
    seen = walk("15_review", 11)
    check(P + "AI 보고 요약이 보임", any("첫 화면 사진 세 장" in t for t in seen), seen)
    check(P + "완료, 말로 시키기, 마저 시키기", all(t in seen for t in ("완료", "말로 시키기", "마저 시키기")), seen)
    check(P + "이미 맨 위인 일에는 먼저 하기가 없음", "먼저 하기" not in seen and "나중에 하기" in seen, seen)
    to_top()
    button("완료")
    time.sleep(1)
    shot(P + "16_reviewed")
    check(P + "검수하고 완료하면 목록으로", rows()[:1] == [C], rows())
    check(P + "완료가 서버에 감", until(lambda: item(1)["done"], 15, 0.5), posts("done"))
    sent = posts()
    check(P + "보낸 것은 모두 한 번씩", len({p["key"] for p in sent}) == len(sent) == 3, [(p["type"], p["id"]) for p in sent])


def undo():
    begin()
    ring(A)
    time.sleep(0.6)
    press("되돌리기")
    time.sleep(1)
    shot(P + "20_undone")
    check(P + "되돌리면 제자리로", rows()[:1] == [A], rows())
    time.sleep(6)
    check(P + "되돌린 완료는 서버에 안 감", not posts() and not item(1)["done"], posts())


def again():
    begin("states")
    open_row(B)
    button("마저 시키기")
    time.sleep(1)
    shot(P + "21_go_on")
    check(P + "마저 시키기를 누르면 바로 맡겨짐", until(lambda: any(p["text"] == "마저 해" and p["id"] == 2 for p in posts("order")), 15, 0.5), posts())


def moves():
    begin()
    open_row(D)
    shot(P + "22_note_page")
    seen = walk("22_note", 8)
    check(P + "적어 둔 것이 있으면 본문이라고 적힘", "본문" in seen and any("여름 사진은 빼고" in t for t in seen), seen)
    back_swipe()
    to_top()
    open_row(C)
    shot(P + "22_plain_page")
    button("먼저 하기")
    time.sleep(1.2)
    shot(P + "23_first")
    check(P + "먼저 하기 뒤 목록 맨 위가 보임", find("남은"), texts())
    to_top()
    check(P + "먼저 하기 → 맨 위", rows()[:2] == [C, A], rows())
    check(P + "서버 순서도 바뀜", until(lambda: item(3)["position"] == 0, 15, 0.5), posts("place"))
    open_row(C)
    button("나중에 하기")
    time.sleep(1.2)
    to_top()
    check(P + "나중에 하기 → 다음 일이 맨 위", rows()[:1] == [A] and C not in rows()[:2], rows())
    open_row(A)
    button("내일로 미루기")
    time.sleep(1.2)
    to_top()
    check(P + "내일로 미루면 오늘 목록에서 빠짐", rows()[:1] == [B], rows())
    check(P + "서버에서도 내일", until(lambda: item(1)["date"] == day(1), 15, 0.5), [item(1)["date"], day(1)])
    open_row(B)
    button("폰에서 보기")
    check(P + "폰이 없으면 없다고 알려 줌", wait_text("폰이 연결돼 있지 않아요", 12), texts())
    shot(P + "23_no_phone")


def reading():
    begin()
    check(P + "본문은 미리 받아 둠", until(asked, 10, 0.5), asked())
    hold(D)
    shot(P + "60_read")
    seen = texts()
    check(P + "줄을 꾹 누르면 프로젝트와 제목과 본문", "본문" in seen and "우리 회사 홈페이지" in seen and any("홈페이지 첫 화면에" in t for t in seen), seen)
    seen = walk("61_read", 14)
    check(P + "본문이 끝까지 다 보임", all(any(w in t for t in seen) for w in ("고를 사진", "대표 사진 먼저 정하기", "3.", "허락을 받은 것만", "새로 찍을 때는", "여기가 본문의 마지막 줄", "사진 1장은 폰에서")), seen)
    check(P + "본문 아래에 완료와 말로 시키기와 폰에서 보기", all(t in seen for t in ("완료", "말로 시키기", "폰에서 보기")), seen)
    leave("본문", None)
    ctl(work={"id": 4, "set": {"project_id": 15}})
    open_work()
    LONG = "어린이 수영 교실 예약 누리집 새로 만들기"
    got = until(lambda: scroll_to(D, 3) and any(LONG in t for t in texts()), 45, 1)
    shot(P + "62_long_name")
    check(P + "긴 프로젝트 이름도 안 잘림", got, texts())
    hold(D)
    shot(P + "62_long_page")
    check(P + "본문 화면에서도 안 잘림", any(LONG in t for t in texts()), texts())
    back_swipe()
    to_top()
    hold(A, side=0.1)
    ring_node = find(A + " 완료")
    if ring_node:
        poke(*middle(ring_node), 900)
        time.sleep(1.2)
    seen = texts()
    check(P + "동그라미를 꾹 눌러도 본문이 열리고 완료되지 않음", any("신상품 세 가지" in t for t in seen) and not posts(), [seen, posts()])
    back_swipe()
    hold(E)
    seen = texts()
    check(P + "AI가 하는 일도 꾹 누르면 본문", any("번호를 넣으면 멈춥니다" in t for t in seen), seen)
    back_swipe()
    to_top()
    hold(C)
    seen = texts()
    shot(P + "62_nothing")
    check(P + "적어 둔 것이 없으면 없다고 나옴", any("적어 둔 내용이 없어요" in t for t in seen), seen)
    button("완료")
    time.sleep(1)
    seen = rows()
    check(P + "본문 화면에서 완료하면 목록으로", seen and C not in seen and until(lambda: item(3)["done"], 15, 0.5), [seen, posts()])
    time.sleep(5)
    bottom("끝낸 일")
    press_row("끝낸 일")
    time.sleep(1.2)
    hold(C, 6)
    seen = texts()
    check(P + "끝낸 일도 꾹 누르면 내용", any(C in t for t in seen) and any("적어 둔 내용이 없어요" in t for t in seen) and "다시 할 일로" in seen, seen)


def reports():
    begin("states")
    open_row(A)
    seen = walk("63_page", 9)
    check(P + "일 화면에 AI 보고와 본문이 함께", any("AI 보고 전부 보기" in t for t in seen) and any("본문 전부 보기" in t for t in seen), seen)
    to_top()
    button("AI 보고 전부 보기")
    time.sleep(1.2)
    shot(P + "64_report")
    seen = walk("65_report", 14)
    check(P + "AI 보고가 끝까지 보이고 본문도 이어짐", all(any(w in t for t in seen) for w in ("AI 보고", "글자 크기 키움", "여기가 보고의 마지막 줄", "신상품 세 가지")), seen)
    back_swipe()
    button("본문 전부 보기")
    time.sleep(1.2)
    seen = texts()
    check(P + "본문 전부 보기는 본문부터", "본문" in seen, seen)
    begin(start=False)
    ctl(fault="500", faultPath="texts")
    open_work()
    time.sleep(3)
    hold(D)
    shot(P + "67_failed")
    first = texts()
    check(P + "본문을 못 받으면 첫 화면에 알려 줌", any("지금은 앞부분만 보여요" in t for t in first), first)
    seen = walk(None, 14)
    check(P + "본문을 못 받으면 앞부분과 안내", any("여름 사진은 빼고" in t for t in seen) and any("전부 못 불러왔어요" in t for t in seen), seen)
    ctl(fault="none")
    back_swipe()
    hold(D)
    time.sleep(1.5)
    check(P + "다시 되면 저절로 전부", any("여기가 본문의 마지막 줄" in t for t in walk(None, 14)), texts())
    was = len(asked())
    ctl(work={"id": 4, "set": {"note": "바뀐 글"}})
    info("본문을 받아 간 횟수", [was, asked()[-2:]])
    begin()
    until(asked, 10, 0.5)
    time.sleep(1.5)
    flight(True)
    hold(D)
    seen = walk("66_offline", 14)
    check(P + "인터넷이 없어도 본문 전부", any("여기가 본문의 마지막 줄" in t for t in seen), seen)
    to_top()
    check(P + "받아 둔 글이라고 알려 줌", wait_text("받아 둔 글이에요", 70), texts())
    shot(P + "66_kept")


def web_order():
    begin()
    open_row(C)
    button("먼저 하기")
    until(lambda: item(3)["position"] == 0, 20, 0.5)
    to_top()
    was = rows()[:1]
    for n, i in enumerate((1, 2, 4, 3)):
        ctl(work={"id": i, "set": {"position": n}})
    home()
    time.sleep(13)
    open_work()
    check(P + "웹에서 순서를 바꾸면 그대로 따름", was == [C] and until(lambda: rows()[:2] == [A, B], 12, 1), [was, rows()])
    ctl(work={"id": 2, "begin": True})
    check(P + "보던 줄이 AI에게 넘어가도 목록은 맨 위에 그대로", until(lambda: B not in rows() and find("남은"), 50, 2) and rows()[:1] == [A], [rows(), texts()[:6]])


def side():
    begin()
    bottom("밀린 일")
    press_row("밀린 일")
    time.sleep(1.2)
    shot(P + "24_late")
    seen = texts()
    check(P + "밀린 일 목록", any("강습 시간표" in t for t in seen) and any("어제" in t for t in seen), seen)
    open_row("강습 시간표 바꾸기")
    shot(P + "25_late_page")
    check(P + "밀린 일은 오늘로 옮길 수 있음", button("오늘로 옮기기"), texts())
    check(P + "서버에서도 오늘", until(lambda: item(21)["date"] == day(), 15, 0.5), item(21)["date"])
    bottom("내일 할 일")
    press_row("내일 할 일")
    time.sleep(1.2)
    shot(P + "26_tomorrow")
    check(P + "내일 할 일 목록", find("쿠폰 문자"), texts())
    leave("내일 할 일", "내일 할 일 1개")
    to_top()
    ring(A)
    time.sleep(6)
    bottom("끝낸 일")
    press_row("끝낸 일")
    time.sleep(1.2)
    shot(P + "27_finished")
    check(P + "끝낸 일 목록", find("가을 신상품"), texts())
    press("가을 신상품")
    check(P + "끝낸 일을 누르면 다시 할 일로", until(lambda: not item(1)["done"], 15, 0.5), posts("undo"))
    back_swipe()
    to_top()
    check(P + "목록에도 다시 보임", scroll_to(A + " 완료", 14), rows())


def hand_over():
    begin()
    open_row(C)
    button("AI에게 시키기")
    time.sleep(1.2)
    shot(P + "28_hand")
    button("이대로 시키기")
    time.sleep(1.2)
    shot(P + "29_pick")
    check(P + "프로젝트를 물어봄", find("어느 프로젝트"), texts())
    button("동네 카페 앱")
    time.sleep(1)
    shot(P + "30_handed")
    check(P + "고른 프로젝트로 AI가 시작", until(lambda: item(3)["project_id"] == 12 and item(3)["ai"], 15, 0.5), posts("order"))


def kept_words():
    begin()
    open_row(C)
    button("AI에게 시키기")
    time.sleep(1.2)
    button("말로 덧붙이기")
    write("check", "hand")
    check(P + "프로젝트가 없는 일은 말한 뒤에 물어봄", wait_text("어느 프로젝트"), texts())
    home()
    time.sleep(2)
    open_work()
    time.sleep(1.5)
    check(P + "손목을 내렸다 열어도 고르던 화면", find("어느 프로젝트"), texts())
    open_work("--el item 1")
    time.sleep(2)
    other = find(A) and not find("어느 프로젝트")
    shot(P + "30_other_over_pick")
    open_work()
    time.sleep(2)
    check(P + "다른 일을 열어 봤다 와도 고르던 화면", other and find("어느 프로젝트"), [bool(other), texts()])
    open_work("--el item 1")
    time.sleep(2)
    home()
    time.sleep(3)
    shell(f"am kill {PKG}")
    time.sleep(1)
    gone = not shell(f"pidof {PKG}").strip()
    open_work()
    time.sleep(3)
    check(P + "앱이 꺼졌다 켜져도 고르던 화면", gone and find("어느 프로젝트"), [gone, texts()])
    button("동네 카페 앱")
    check(P + "고르면 말한 것이 그대로 감", until(lambda: [(p["text"].lower(), p["project_id"]) for p in posts("order")] == [("check", 12)], 20, 0.5), posts("order"))


def add():
    begin()
    bottom("말로 추가")
    press_row("말로 추가")
    write("milk", "add")
    shot(P + "31_added")
    check(P + "말로 추가하면 오늘 할 일에 생김", until(lambda: any(i["title"].lower() == "milk" for i in board()["items"]), 20, 0.5), posts("add"))
    to_top()
    check(P + "워치 목록에도", scroll_to("ilk 완료", 14), rows())


def states():
    begin("states")
    shot(P + "32_states")
    seen = rows()
    check(P + "방금 끝난 일이 새것부터 위로", seen[:2] == ["로고 파일 정리", A], seen)
    info("상태 화면", walk("33_states", 11))
    pages = {
        "34_part": (B, ("말로 답하기", "마저 시키기", "완료")),
        "35_fail": (D, ("마저 시키기", "말로 시키기", "완료")),
        "39_stuck": ("로고 파일 정리", ("폰에서 보기", "다시 시키기", "완료")),
        "36_ask": ("강습 시간표 바꾸기", ("말로 답하기", "완료")),
        "37_closed": ("이벤트 배너 올리기", ("완료", "말로 시키기")),
        "38_booked": ("예약 페이지 색 바꾸기", ("말로 더 시키기", "완료")),
    }
    for name, (text, wanted) in pages.items():
        begin("states")
        if check(P + f"{text} 열기", open_row(text, 24), texts()):
            seen = walk(name, 11)
            check(P + f"{text}의 단추", all(t in seen for t in wanted), seen)


def due():
    begin("soon")
    shot(P + "39_due")
    seen = nodes()
    said = [label(n) for n in seen if label(n)]
    check(P + "시간이 다 된 일정이 맨 위로", rows(seen)[:1] == ["팀 회의"] and any("8분 뒤" in t or "7분 뒤" in t for t in said), [rows(seen), said])
    open_row("팀 회의")
    shot(P + "39_due_page")
    check(P + "약속도 완료할 수 있음", "완료" in walk(), texts())


def empty():
    begin("empty")
    shot(P + "40_empty")
    check(P + "할 일이 없을 때", find("오늘 할 일이 없어요"), texts())
    begin("one")
    ring("택배 보내기")
    time.sleep(6)
    shot(P + "41_all_done")
    check(P + "다 했을 때", find("다 했어요"), texts())


def trouble():
    begin(start=False)
    ctl(fault="500")
    open_work()
    time.sleep(3)
    shot(P + "42_server_error")
    check(P + "서버가 안 될 때 안내", find("못 불러왔어요"), texts())
    n = find("다시 시도")
    ctl(fault="none")
    poke(*middle(n))
    check(P + "다시 시도하면 목록", wait_text("남은 6개"), texts())
    ctl(work={"drop": 1})
    ring(A)
    check(P + "지워진 일정을 완료하면 안내", wait_text("지워졌거나", 14), texts())
    shot(P + "43_gone")
    press("알겠어요")
    time.sleep(1.2)
    check(P + "안내 뒤 목록은 서버와 같음", rows()[:1] == [B], rows())
    ctl(revoke=True)
    ring(B)
    time.sleep(8)
    shot(P + "44_signed_out")
    seen = texts()
    check(P + "연결이 풀려도 목록은 보임", any("남은" in t for t in seen), seen)
    check(P + "맨 위에 다시 연결하기가 보임", find("다시 연결하기"), seen)
    press("다시 연결하기")
    check(P + "누르면 연결 코드", wait_text("K7M3QX", 15), texts())
    shot(P + "44_signed_out_code")


def tile():
    begin("states")
    home()
    time.sleep(1)
    said = shell(f"am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component {WTILE}")
    info("타일 넣기", said[-160:])
    time.sleep(3)
    shell("am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0")
    time.sleep(4)
    shot(P + "45_tile")
    seen = texts()
    check(P + "타일에 지금 할 일과 남은 개수", any("남은" in t for t in seen) and any("로고 파일" in t for t in seen), seen)
    tap(96, 96)
    time.sleep(2.5)
    check(P + "타일을 누르면 업무가 열림", top() == "WatchActivity" and find("남은"), [top(), texts()[:5]])
    begin()
    ring(A)
    time.sleep(6)
    home()
    time.sleep(1)
    shell("am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0")
    time.sleep(5)
    shot(P + "45_tile_day")
    seen = texts()
    check(P + "완료하면 타일도 다음 일로 바뀜", any("남은 5개" in t for t in seen) and any(B in t for t in seen), seen)


def icons():
    home()
    time.sleep(1)
    info("앱 목록에 나오는 것", shell(f"cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}"))
    home()
    time.sleep(2)
    for i in range(1, 5):
        seen = nodes()
        mine = [[label(n), n["bounds"]] for n in seen if label(n) in ("업무", "체력훈련")]
        shot(P + f"46_launcher_{i}")
        if len(mine) == 2:
            break
        swipe(96, 150, 96, 60, 400)
        time.sleep(1.2)
    info("앱 목록에서 두 아이콘 자리", mine)
    home()
    front()
    time.sleep(3)
    shot(P + "47_workout")
    check(P + "체력훈련은 그대로 열림", top() == "WorkoutActivity", [top(), texts()[:5]])
    open_work()
    time.sleep(1.5)
    check(P + "업무로 바로 옮겨 감", top() == "WatchActivity", top())
    shell("input keyevent 187")
    time.sleep(2.5)
    shot(P + "48_recent")
    info("최근 앱", texts())


def notice_of(text):
    return next((n for n in notices() if text in n["title"]), None)


def unfold(word):
    press("AI가 다 했어요")
    for _ in range(8):
        time.sleep(1.5)
        seen = texts()
        if word in seen:
            break
        swipe(96, 140, 96, 90, 500)
    return seen


def tell(action, extra=""):
    return shell(f"run-as {PKG} am broadcast --user 0 -n {RECEIVER} -a com.honestfamily.dashboard.work.{action} {extra}", 40)


def last_buzz():
    raw = shell("dumpsys vibrator_manager", 60)
    spots = [m for m in re.finditer(r"(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})", raw)]
    if not spots:
        return "", ""
    last = max(spots, key=lambda m: m[1])
    return last[1], " ".join(raw[max(0, last.start() - 60):last.start() + 700].split())[:640]


def alarm():
    raw = shell("dumpsys alarm", 60)
    m = re.search(r"tag=\*walarm\*:" + re.escape(LOOK) + r".*?(?=\n\s*(?:ELAPSED|RTC)|\Z)", raw, re.S)
    return " ".join(m[0][:700].split()) if m else ""


def closed():
    most = 60 if wifi() else 180
    begin()
    home()
    time.sleep(3)
    left, said = left_until_look()
    info("다음 확인 예약", said)
    check(f"화면을 닫으면 {most}초 뒤에 정확히 확인하기로 예약됨", most - 9 < left <= most and " window=0" in said, [left, said[:300]])
    since = time.time()
    ended(5)
    found = until(lambda: notice_of(E), 700, 2)
    took = round(time.time() - since)
    check(f"닫아 둬도 AI가 끝내면 {most}초 남짓 안에 스스로 알림", found and "AI가 다 했어요" in found["text"] and found["channel"] == "work_news" and took < most + 25, [found, f"{took}초"])
    rings("그때 운동 타이머 끝 진동이 세 번 이어짐", since)
    twice = own_buzz(since)
    check("알림이 따로 울려 겹치지 않음", not twice, twice)
    shot("50_notice_face")
    swipe(96, 180, 96, 30, 300)
    time.sleep(2)
    shot("51_notice_tray")
    seen = texts()
    info("알림 창", seen)
    if "완료" not in seen:
        seen = unfold("완료")
        shot("51_notice_open")
    if check("알림을 펼치면 완료와 말하기가 있음", "완료" in seen and any("Voice" in t or "음성" in t for t in seen), seen):
        press("Keyboard input" if "Keyboard input" in seen else "키보드 입력")
        write("check", "notice")
        shot("52_notice_said")
        check("알림에서 바로 시킬 수 있음", until(lambda: [p["text"].lower() for p in posts("order") if p["id"] == 5] == ["check"], 25, 1), [posts(), top(), texts()[:8]])
        check("시킨 뒤 알림은 사라짐", until(lambda: not notice_of(E), 10, 1), notices())
    home()
    time.sleep(1)


def answer_from_notice():
    begin()
    home()
    time.sleep(2)
    since = time.time()
    ended(5, state="part", summary="오류 두 개 중 하나를 고쳤습니다.")
    info("확인 시킴", tell("LOOK")[-200:])
    found = until(lambda: notice_of(E), 30, 2)
    rings("알림과 함께 세 번 이어서 울림", since)
    check("덜 끝난 것은 그렇게 알림", found and "덜 끝냈어요" in found["text"], [found, notices()])
    since = time.time()
    tell("LOOK")
    calm("같은 끝남을 두 번 울리지 않음", since)
    check("같은 끝남을 두 번 알리지 않음", len([n for n in notices() if E in n["title"]]) == 1, notices())
    info("알림의 완료 단추", tell("DONE", "--el item 5")[-200:])
    check("알림에서 완료하면 서버에 완료", until(lambda: item(5)["done"], 20, 1), posts())
    check("알림도 사라짐", until(lambda: not notice_of(E), 10, 1), notices())
    working(2)
    ended(2)
    tell("LOOK")
    check("다른 일이 끝난 알림", until(lambda: notice_of(B), 20, 2), notices())
    open_work("--el item 2")
    time.sleep(2.5)
    shot("53_opened_from_notice")
    seen = texts()
    check("알림을 누르면 그 일이 열림", any(B in t for t in seen) and any("첫 화면 사진 세 장" in t for t in seen), seen)
    check("앱을 열면 알림은 정리됨", not notice_of(B), notices())


def told_or_off():
    begin()
    home()
    time.sleep(2)
    working(4)
    since = time.time()
    ended(4, told=True)
    tell("LOOK")
    found = until(lambda: notice_of(D), 20, 2)
    rings("슬랙으로 이미 알린 것도 손목은 울림", since)
    check("그 알림도 보통 알림", found and found["channel"] == "work_news", [found, notices()])
    stop()
    put_file("shared_prefs/hf_work.xml", xml_prefs({"asked": True, "notice": False}))
    open_work()
    time.sleep(3)
    home()
    time.sleep(1)
    since = time.time()
    ended(5)
    tell("LOOK")
    calm("알리기를 끄면 안 울림", since, 6)
    check("알리기를 끄면 알림도 없음", not notice_of(E), notices())


def refused():
    begin()
    home()
    time.sleep(2)
    since = time.time()
    ctl(work={"drop": 5})
    info("없어진 일을 완료", tell("DONE", "--el item 5")[-200:])
    found = until(lambda: next((n for n in notices() if n["title"] == "안 됐어요"), None), 25, 2)
    check("닫아 둔 채 거절되면 알림으로 알려 줌", found and E in found["text"], notices())
    rings("거절되면 한 번만 울림", since, rounds=1, wait=3)
    ctl(work={"drop": 2})
    tell("DONE", "--el item 2")
    check("또 거절되면 알림도 하나 더", until(lambda: len([n for n in notices() if n["title"] == "안 됐어요"]) == 2, 25, 2), notices())
    open_work()
    check("열면 까닭이 보임", wait_text("지워졌거나", 10), texts())
    shot("51_lost")
    check("안 된 일의 이름이 모두 보임", all(any(t in x for x in texts()) for t in (E, B)), texts())
    press("알겠어요")
    check("알겠다고 하면 그 알림도 정리됨", until(lambda: not notices(), 8, 1), notices())


def several():
    begin()
    home()
    time.sleep(2)
    working(1)
    working(2)
    since = time.time()
    for n in (1, 2, 5):
        ended(n)
    tell("LOOK")
    check("한꺼번에 끝나면 알림은 하나씩", until(lambda: len([n for n in notices() if n["channel"] == "work_news" and n["title"]]) == 3, 20, 1), notices())
    rings("울림은 한 번으로 모음", since)
    working(4)
    ctl(work={"rings": 5})
    since = time.time()
    ended(4)
    tell("LOOK")
    came = until(lambda: notice_of(D), 15, 0.3)
    time.sleep(1.5)
    open_work("--el item 4")
    time.sleep(11)
    got = rung(since)
    check("울리는 동안 열면 바로 멈춤", came and len(got) == 1 and 1000 < got[0][1] < 9000 and "cancel" in got[0][3], got)
    home()
    time.sleep(1)
    working(1)
    since = time.time()
    ended(1)
    tell("LOOK")
    rings("몇 번 울릴지는 서버에서 바꿀 수 있음", since, rounds=5, wait=12)


def first_list():
    begin(start=False)
    ctl(work={"old": True})
    open_work()
    time.sleep(3)
    check("새 목록을 안 주는 서버에서도 그대로 됨", rows()[:1] == [A] and not find(OTHERS), texts())
    home()
    time.sleep(2)
    left, said = left_until_look()
    check("그때도 AI가 일하는 동안 자주 봄", 0 < left <= 180, [left, said[:300]])
    ctl(work={"old": False})
    for n, title in ((711, F), (712, H)):
        ctl(work={"other": {"issue": n, "title": title, "project": 13, "minutes": n - 700}})
    since = time.time()
    tell("LOOK")
    calm("새 목록을 처음 받을 때 쌓여 있던 것은 안 울림", since, 5)
    check("그때 알림도 없음", not notices(), notices())
    since = time.time()
    ctl(work={"other": {"issue": 713, "title": "배송 안내 글 고치기", "project": 11}})
    tell("LOOK")
    found = until(lambda: notice_of("배송 안내 글"), 20, 1)
    rings("스케줄에 없는 일도 내가 시킨 것이면 세 번 이어서 울림", since)
    check("그 알림도 같은 모양", found and found["channel"] == "work_news" and "꽃집 쇼핑몰" in found["title"], [found, notices()])
    swipe(96, 180, 96, 30, 300)
    time.sleep(2)
    shot("55_other_tray")
    seen = texts()
    if "확인" not in seen:
        seen = unfold("확인")
        shot("55_other_open")
    check("알림 단추는 완료가 아니라 확인", "확인" in seen and "완료" not in seen, seen)
    home()
    tell("DONE", f"--el item {LOOSE + 713}")
    check("알림에서 확인하면 알림이 사라짐", until(lambda: not notice_of("배송 안내 글"), 10, 1), notices())
    check("서버의 일은 안 건드림", not posts(), posts())
    open_work()
    time.sleep(3)
    n = scroll_to(OTHERS)
    check("확인한 것은 목록에서도 빠짐", n and "2개" in label(n), texts())


def stumble():
    begin()
    home()
    time.sleep(2)
    ended(5)
    ctl(fault="refuse", faultPath="work/today", faultCount=3)
    since = time.time()
    tell("LOOK")
    found = until(lambda: notice_of(E), 14, 0.5)
    tries = [(round(r["t"] / 1000 - since, 1), r.get("fault") or r.get("code")) for r in mlog() if r["t"] / 1000 > since]
    check("깨어난 자리에서 인터넷이 바로 안 돼도 다시 물어 알림", found and [t[1] for t in tries][:4] == ["refuse"] * 3 + [200] and tries[3][0] < 9.5, tries)
    rings("그때도 세 번 이어서 울림", since)
    working(1)
    flight(True)
    ended(1)
    for _ in range(4):
        tell("LOOK")
        time.sleep(9)
    left, said = left_until_look()
    check("인터넷이 계속 없으면 배터리를 아끼려고 뜸하게 봄", 100 < left <= 240, [left, said[:200]])
    since = time.time()
    flight(False)
    found = until(lambda: notice_of(A), 90, 1)
    check("인터넷이 돌아오면 기다리지 않고 알림", found, [round(time.time() - since), left, notices()])
    rings("돌아온 뒤에도 세 번 이어서 울림", since)


def asleep():
    wifi()
    begin(start=False)
    ctl(work={"look": 20})
    open_work()
    time.sleep(3)
    home()
    time.sleep(2)
    shell("dumpsys battery unplug")
    shell(f"am set-standby-bucket {PKG} rare")
    info("앱 등급", shell(f"am get-standby-bucket {PKG}"))
    sleep_key()
    time.sleep(3)
    info("깊은 잠", [shell("dumpsys deviceidle enable all"), shell("dumpsys deviceidle force-idle deep"), shell("dumpsys deviceidle get deep")])
    since = time.time()
    time.sleep(260)
    asks = [round(r["t"] / 1000 - since) for r in mlog() if r["m"] == "GET" and r["p"] == "/api/work/today" and r["t"] / 1000 > since]
    check("깊이 잠들어 있어도 1분마다 확인", len(asks) >= 4 and all(b - a < 75 for a, b in zip(asks, asks[1:])), asks)
    info("지금 상태", [shell("dumpsys deviceidle get deep"), awake(), shell(f"am get-standby-bucket {PKG}")])
    since = time.time()
    ended(5)
    found = until(lambda: notice_of(E), 150, 2)
    took = round(time.time() - since)
    check("깊이 잠들어 있어도 1분 남짓 안에 알림", found and took < 90, [found, f"{took}초"])
    rings("화면이 꺼져 있어도 세 번 이어서 울림", since)
    shell("dumpsys deviceidle unforce")
    wake_key()
    time.sleep(2)


def muted():
    begin()
    home()
    time.sleep(2)
    ways = (
        ("방해 금지", "cmd notification set_dnd priority", "cmd notification set_dnd off"),
        ("무음", "cmd audio set-ringer-mode SILENT", "cmd audio set-ringer-mode NORMAL"),
        ("영화 보기", "settings put global theater_mode_on 1", "settings put global theater_mode_on 0"),
    )
    for name, on, off in ways:
        working(5)
        info(name, [shell(on)[-160:], shell("settings get global zen_mode; settings get global mode_ringer; settings get global theater_mode_on").split()])
        time.sleep(1.5)
        since = time.time()
        ended(5)
        tell("LOOK")
        found = until(lambda: notice_of(E), 20, 1)
        calm(f"{name}이면 안 울림", since)
        check(f"{name}이어도 알림은 남음", found, notices())
        shell(off)
        time.sleep(1)
    working(5)
    since = time.time()
    ended(5)
    tell("LOOK")
    rings("모두 풀면 다시 세 번 이어서 울림", since, wait=9)


def resting():
    begin(gym="mid")
    home()
    time.sleep(1)
    front()
    time.sleep(4)
    press("레그프레스")
    t = until(timer, 8, 0.2)
    since = time.time()
    ended(5)
    tell("LOOK")
    found = until(lambda: notice_of(E), 15, 1)
    early = [r for r in rung(since) if r[2] > 3]
    check("쉬는 시간을 재는 동안은 알림만 먼저 오고 안 울림", t and found and not early and time.time() < end_of(timer() or t), [t, found, early])
    end = end_of(timer() or t)
    time.sleep(max(0, end + 11 - time.time()))
    got = [r for r in rung(since) if r[2] == 9]
    check("쉬는 시간이 끝난 뒤에 이어서 울림", len(got) == 1 and 1.5 < since + got[0][0] - end < 7, [round(end - since, 1), rung(since)])


def stretching():
    begin()
    home()
    time.sleep(1)
    shell(f"am start -W -n {ACTS} --es course light")
    time.sleep(9)
    since = time.time()
    ended(5)
    tell("LOOK")
    found = until(lambda: notice_of(E), 15, 1)
    time.sleep(6)
    early = [r for r in rung(since) if r[2] == 9]
    check("스트레칭을 하는 동안은 알림만 오고 안 울림", found and not early, [found, rung(since)[-5:]])
    at = time.time()
    tap(96, 60)
    time.sleep(0.5)
    tap(96, 98)
    time.sleep(11)
    shot("56_stretch_held")
    got = [r for r in rung(since) if r[2] == 9]
    check("멈추면 그때 울림", len(got) == 1 and 1.5 < since + got[0][0] - at < 8, [round(at - since, 1), rung(since)[-5:], texts()[:6]])


def answered():
    begin()
    home()
    time.sleep(2)
    since = time.time()
    ended(5)
    tell("LOOK")
    tell("DONE", "--el item 5")
    time.sleep(7)
    got = rung(since)
    check("울릴 때 알림에서 답하면 바로 멈춤", len(got) == 1 and got[0][1] < 5000 and "cancel" in got[0][3], got)
    begin()
    home()
    time.sleep(1)
    shell(f"am start -W -n {ACTS} --es course light")
    time.sleep(9)
    since = time.time()
    ended(5)
    tell("LOOK")
    found = until(lambda: notice_of(E), 15, 1)
    tell("DONE", "--el item 5")
    gone = until(lambda: not notice_of(E), 10, 1)
    tap(96, 60)
    time.sleep(0.5)
    tap(96, 98)
    time.sleep(10)
    late = [r for r in rung(since) if r[2] == 9]
    check("스트레칭 중에 알림에서 답했으면 끝나고 안 울림", found and gone and not late, [found, gone, rung(since)[-5:]])
    shot("57_stretch_answered")


def lit():
    dream(False)
    begin()
    time.sleep(1)
    sleep_key()
    time.sleep(4)
    before = [awake(), top()]
    since = time.time()
    ended(5)
    shell(f"run-as {PKG} am broadcast --user 0 -n {RECEIVER} -a com.honestfamily.dashboard.work.LOOK; input keyevent 224", 40)
    after = [awake(), top(), bool(notice_of(E))]
    shot("58_lit")
    check("꺼진 화면이 알림에 켜지면 업무가 앞에 나옴", before[0] != "Awake" and after[:2] == ["Awake", "WatchActivity"], [before, after])
    rings("그래도 울림은 끊기지 않고 세 번 이어짐", since)
    since = time.time()
    ended(2)
    sleep_key()
    time.sleep(3)
    tell("LOOK")
    time.sleep(3.5)
    wake_key()
    time.sleep(5)
    got = rung(since)
    check("울림을 느끼고 손목을 들면 업무가 보이며 멈춤", len(got) == 1 and 2000 < got[0][1] < 5700 and "cancel" in got[0][3], [got, awake(), top()])


def others_page():
    begin("others")
    check(P + "다른 일은 남은 수에 안 들어감", find("남은 6개"), texts())
    n = scroll_to(OTHERS)
    check(P + "내 일 아래에 한 칸으로 모임", n and "3개" in label(n), texts())
    time.sleep(0.5)
    shot(P + "70_card")
    press_row(OTHERS)
    time.sleep(1.3)
    shot(P + "71_others")
    seen = walk("71_others", 8)
    check(P + "끝낸 다른 일이 다 보임", all(any(w in t for t in seen) for w in (F, G, H, "우리 회사 홈페이지", "수영 강습 예약", "동그라미를 누르면 지워져요")), seen)
    to_top()
    n = scroll_to(F + " 확인")
    if n:
        poke(*middle(n))
    time.sleep(1.2)
    check(P + "동그라미를 누르면 지워짐", n and not find(F), texts())
    home()
    time.sleep(13)
    open_work()
    time.sleep(3)
    to_top()
    n = scroll_to(OTHERS)
    check(P + "다시 받아 와도 지운 그대로", n and "2개" in label(n), texts())
    check(P + "서버의 일은 안 건드림", not posts(), posts())
    press_row(OTHERS)
    time.sleep(1.3)
    check(P + "누르면 그 일이 열림", open_row(G), texts())
    shot(P + "72_other")
    seen = walk("72_other", 9)
    check(P + "보고를 보고 확인하거나 답할 수 있음", all(t in seen for t in ("확인", "말로 답하기", "마저 시키기")) and any("원인은 찾았고" in t for t in seen), seen)
    check(P + "스케줄이 아니니 순서 단추는 없음", not any(t in seen for t in ("완료", "먼저 하기", "나중에 하기", "내일로 미루기", "오늘로 옮기기")), seen)
    to_top()
    button("말로 답하기")
    write("yes", "other")
    check(P + "말한 것이 그 일로 감", until(lambda: [(p["id"], p["text"].lower()) for p in posts("order")] == [(LOOSE + 702, "yes")], 20, 0.5), posts())
    shot(P + "73_other_said")
    time.sleep(5)
    to_top()
    n = scroll_to(OTHERS)
    check(P + "시킨 일은 빠짐", n and "1개" in label(n), texts())
    press_row(OTHERS)
    time.sleep(1.3)
    hold(H)
    shot(P + "74_other_read")
    seen = walk("74_other_read", 9)
    check(P + "꾹 누르면 보고와 본문을 끝까지", any("여기가 보고의 마지막 줄" in t for t in seen) and "확인" in seen, seen)
    button("확인")
    time.sleep(1.5)
    seen = texts()
    shot(P + "74_other_none")
    check(P + "다 확인하면 그 일이 안 남음", not any(H in t for t in seen), seen)
    back_swipe()
    to_top()
    check(P + "다 확인하면 칸도 사라짐", find("남은") and not scroll_to(OTHERS, 8), texts())


def other_pill():
    begin()
    since = time.time()
    ctl(work={"other": {"issue": 714, "title": "배송 안내 글 고치기", "project": 11}})
    got = until(lambda: find("배송 안내 글"), 60, 0.2)
    shot(P + "75_pill")
    if got:
        poke(*middle(got))
    time.sleep(1.5)
    seen = texts()
    shot(P + "75_pill_open")
    check(P + "목록 맨 위를 보고 있어도 다른 일이 끝난 것을 알려 줌", got, seen)
    check(P + "그것을 누르면 그 일이 열림", "확인" in seen or any("배송 안내 글" in t for t in seen), seen)
    time.sleep(5)
    rang = rung(since)
    check(P + "보고 있어도 울리고, 그것을 누르면 멈춤", len(rang) == 1 and rang[0][2] == 9 and "cancel" in rang[0][3], rang)


def feel():
    begin()
    bottom("설정")
    press_row("설정")
    time.sleep(1)
    since = time.time()
    said = button("진동 확인")
    time.sleep(1)
    shot(P + "76_feel")
    check(P + "진동 확인 단추가 있음", said, texts())
    rings(P + "누르면 어떻게 울리는지 바로 느낌", since)
    since = time.time()
    button("진동 확인")
    time.sleep(1.2)
    poke(*spot(96, 10))
    time.sleep(6)
    got = rung(since)
    check(P + "울릴 때 화면을 건드리면 바로 멈춤", len(got) == 1 and got[0][1] < 5000 and "cancel" in got[0][3], got)
    shell("cmd notification set_dnd priority")
    time.sleep(1.5)
    since = time.time()
    button("진동 확인")
    time.sleep(1.5)
    shot(P + "77_mute")
    check(P + "방해 금지면 안 울리는 까닭이 적힘", find("무음이나 방해 금지예요") and not rung(since), [texts(), rung(since)])
    shell("cmd notification set_dnd off")


def dim():
    dream(True)
    begin()
    circle = middle(find(A + " 완료"))
    sleep_key()
    time.sleep(4)
    shot("57_dim")
    check("어두워져도 업무가 떠 있음", awake() != "Awake" and top() == "WatchActivity", [awake(), top()])
    poke(*circle)
    time.sleep(7)
    info("어두울 때 누른 뒤", awake())
    check("어두울 때 눌러도 뒤에 있는 단추는 안 눌림", not posts() and not item(1)["done"], posts())
    if awake() == "Awake":
        sleep_key()
        time.sleep(4)
    if api() >= 36:
        ctl(work={"id": 5, "end": "done"})
        tell("LOOK")
        found = until(lambda: notice_of(E), 30, 2)
        check("어두운 채로 끝나도 알림이 남음", found and found["channel"] == "work_news", notices())
        time.sleep(6)
        shot("57_dim_ended")
    wake_key()
    time.sleep(2)
    shot("57_awake")
    want = E if api() >= 36 else A
    check("밝아지면 목록이 돌아옴", until(lambda: rows()[:1] == [want], 12, 1) and awake() == "Awake", [awake(), top(), rows(), texts()[:6]])
    dream(False)


def night():
    clock_to("2:10")
    begin()
    seen = texts()
    check("새벽 2시에도 어제 하루가 이어짐", any("남은 6개" in t for t in seen), seen)
    home()
    time.sleep(2)
    since = time.time()
    ended(5)
    tell("LOOK")
    found = until(lambda: notice_of(E), 30, 2)
    check("새벽에는 조용한 알림", found and found["channel"] == "work_quiet", [found, notices()])
    calm("새벽에는 안 울림", since)
    info("새벽 확인 예약", alarm()[:300])
    clock_to("5:01")
    open_work()
    time.sleep(5)
    shot("54_new_day")
    seen = nodes()
    check("새벽 5시가 지나면 새 하루", rows(seen)[1:2] == ["쿠폰 문자 문구 정하기"] or rows(seen)[:1] == ["쿠폰 문자 문구 정하기"], [day(), rows(seen), [label(n) for n in seen if label(n)]])
    clock_to(DAYTIME)


def offline():
    begin()
    flight(True)
    ring(A)
    time.sleep(1.5)
    shot("55_offline_done")
    check("인터넷이 없어도 완료가 바로 됨", rows()[:1] == [B], rows())
    time.sleep(5)
    open_row(C)
    button("먼저 하기")
    time.sleep(1.5)
    to_top()
    check("인터넷이 없어도 순서가 바뀜", rows()[:1] == [C], rows())
    time.sleep(6)
    bottom("설정")
    shot("56_offline_menu")
    check("서버에는 아직 안 감", not posts() and len(box() or []) == 2, box())
    flight(False)
    check("인터넷이 되면 저절로 보냄", until(lambda: item(1)["done"] and item(3)["position"] == 0, 60, 1), posts())
    check("순서대로 한 번씩", [p["type"] for p in posts()] == ["done", "place"], posts())


def put_back():
    begin()
    flight(True)
    ring(A)
    time.sleep(8)
    sent = box()
    bottom("끝낸 일")
    press_row("끝낸 일")
    time.sleep(1.2)
    shot("58_finished_offline")
    info("끝낸 일 화면", texts())
    press("가을 신상품")
    time.sleep(1)
    kept = box() or []
    check("보내 본 완료를 되돌리면 되돌리기도 적어 둠", [o["type"] for o in kept] == ["done", "undo"] and kept[0].get("tried"), [sent, kept])
    back_swipe()
    to_top()
    check("인터넷이 없어도 목록에 그대로 돌아옴", rows()[:1] == [A], rows())
    flight(False)
    check("인터넷이 되면 할 일로 남음", until(lambda: [p["type"] for p in posts()] == ["done", "undo"], 60, 1) and not item(1)["done"], [posts(), item(1)])


def lost():
    begin()
    ctl(fault="lost", faultPath="work", faultCount=1)
    ring(A)
    twice = until(lambda: len(posts("done")) >= 2, 60, 1)
    sent = posts("done")
    check("답이 사라져도 같은 것으로 다시 보냄", twice and len({p["key"] for p in sent}) == 1, sent)
    check("다시 보낸 뒤 비워짐", until(lambda: box() == [], 20, 1), box())


def killed():
    begin()
    ring(A)
    time.sleep(0.6)
    stop()
    time.sleep(1)
    check("완료하자마자 꺼져도 기록은 남음", [o["type"] for o in box() or []] == ["done"], box())
    open_work()
    check("다시 켜면 보냄", until(lambda: item(1)["done"], 30, 1), posts())
    begin()
    ring(A)
    time.sleep(0.6)
    home()
    check("완료하고 바로 화면을 꺼도 보냄", until(lambda: item(1)["done"], 30, 1), posts())


def first_tile(name):
    shell("am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0")
    until(lambda: any(t.startswith("업무") for t in texts()), 25, 2)
    shot(P + name)
    seen = texts()
    home()
    return seen


def stays():
    begin("day")
    home()
    time.sleep(1)
    info("타일 넣는 말을 듣는 곳", shell("dumpsys activity broadcasts | grep -F -B5 -m1 DEBUG_SURFACE")[-420:])
    said = shell(f"am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component {WTILE}")
    check("타일이 맨 앞에 들어감", "Index=[0]" in said, said[-160:])
    time.sleep(3)
    seen = first_tile("60_tile_placed")
    check("넣은 타일이 보임", any("업무 남은" in t for t in seen), seen)
    info("앱을 덮어 깖", install())
    time.sleep(4)
    seen = first_tile("61_tile_updated")
    check("앱을 덮어 깔아도 타일이 남음", any("업무 남은" in t for t in seen), seen)
    note_crashes()
    adb("reboot")
    time.sleep(8)
    adb("wait-for-device", timeout=180)
    check("시계를 껐다 켬", boot_wait(clock=None), shell("uptime"))
    time.sleep(6)
    seen = first_tile("62_tile_rebooted")
    check("껐다 켜도 타일이 맨 앞에 남음", any(t.startswith("업무") for t in seen), seen)


check("부팅", boot_wait(), shell("getprop ro.build.version.release") + " · " + " ".join(shell("wm size; wm density").split()))
info("설치", install())
shell(f"settings put system font_scale {SCALE}")
PARTS = {
    "a1": (first, look, back_and_forth, undo),
    "a2": (again, moves, web_order, side, hand_over, kept_words, add),
    "a3": (states, due, empty),
    "a4": (trouble, tile, icons),
    "a5": (reading, reports),
    "a6": (others_page, other_pill, feel),
    "b1": (first, look, back_and_forth, undo),
    "b2": (moves, side, hand_over),
    "b3": (states, due, empty, trouble, tile),
    "b5": (reading, reports),
    "b6": (others_page, feel),
    "c1": (answer_from_notice, told_or_off, refused, killed),
    "c2": (offline, put_back, lost, night),
    "c3": (closed,),
    "c4": (dim,),
    "c5": (stays,),
    "c6": (several, first_list, stumble),
    "c7": (asleep,),
    "c8": (muted, resting, stretching),
    "c9": (answered, lit),
}
for part in PARTS[PART]:
    step(part)
finish()
