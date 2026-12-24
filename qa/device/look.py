import base64, datetime, io, random, tempfile, traceback, unicodedata
from PIL import Image, ImageDraw
from lib import *

PROBE = f"content://{APP}.probe"
KINDS = ["contacts", "messages", "calls", "recordings", "photos", "files"]
NAMES = {
    "contacts": ["READ_CONTACTS"], "messages": ["READ_SMS"], "calls": ["READ_CALL_LOG"],
    "recordings": ["READ_MEDIA_AUDIO"], "photos": ["READ_MEDIA_IMAGES", "READ_MEDIA_VISUAL_USER_SELECTED"], "files": [],
}
ME = "01000000000"
NOW = int(time.time() * 1000)
MIN, HOUR, DAY = 60_000, 3_600_000, 86_400_000


def push(data):
    p = subprocess.run(["adb", "-s", SERIAL, "shell", "-T", f"content write --uri {PROBE}/probe-in"], input=json.dumps(data, ensure_ascii=False).encode(), capture_output=True, timeout=90)
    return (p.stdout + p.stderr).decode().strip()


def pull(name):
    return subprocess.run(["adb", "-s", SERIAL, "exec-out", f"content read --uri {PROBE}/{name}"], capture_output=True, timeout=90).stdout


def probe(method, data=None, wait=100):
    said = push(data) if data is not None else ""
    done = shell(f"content call --uri {PROBE} --method {method}" + (" --arg in" if data is not None else ""), wait)
    raw = pull("probe-out")
    try:
        got = json.loads(raw)
    except ValueError:
        got = {"error": f"{said[:300]} / {done[:300]} / {raw[:200]}"}
    if got.get("error"):
        info(f"probe {method}", got["error"][:1500])
    return got


def look(*asks, locked=False, wait=40, later=None):
    asks = [{"id": f"a{i + 1}", **a} for i, a in enumerate(asks)]
    got = probe("look", {"look": {"key": "h2k", "asks": asks}, "locked": locked, "later": later}, wait)
    return got if "data" in got else {"data": {"answers": [{} for _ in asks]}, "log": {}, "files": {}, **got}


def ask(what, **kw):
    got = look({"what": what, **kw})
    return got["data"]["answers"][0]


def who(*names, phones=()):
    return {"names": list(names), "phones": list(phones)}


def allow(kind, on=True):
    if kind == "files":
        shell(f"appops set --uid {APP} MANAGE_EXTERNAL_STORAGE {'allow' if on else 'deny'}")
        return
    for name in NAMES[kind]:
        shell(f"pm {'grant' if on else 'revoke'} {APP} android.permission.{name}")


def stamp(at):
    return datetime.datetime.fromtimestamp(at / 1000, KST).strftime("%y%m%d_%H%M%S")


KST = datetime.timezone(datetime.timedelta(hours=9))
rnd = random.Random(2919)
PEOPLE = [
    ("김휘균 대리", "010-2345-0001", {"org": "가온테크"}), ("김희균", "010-2345-0002", {}), ("박소율 실장", "010-2345-0003", {"org": "한빛디자인", "title": "실장"}),
    ("박서율", "010-2345-0004", {}), ("이도현 대표님", "+82 10-2345-0005", {"org": "(주)새벽유통"}), ("이도연", "010-2345-0006", {}),
    ("최예린 팀장", "010-2345-0007", {"org": "모래시계"}), ("정민수", "010-2345-0008", {"org": "가온테크", "title": "과장"}), ("정민서", "010-2345-0009", {}),
    ("엄마", "010-2345-0010", {}), ("한우리 치과", "02-345-0011", {}), ("강채원", "010-2345-0012", {"nickname": "채원이 동생"}),
    ("오지훈 과장", "010-2345-0013", {}), ("오지운", "010-2345-0014", {}), ("서다은", "010-2345-0015", {}), ("서다운", "010-2345-0016", {}),
    ("윤재호 사장님", "010-2345-0017", {}), ("윤제호", "010-2345-0018", {}), ("임하늘", "010-2345-0019", {}), ("한지우", "010-2345-0020", {}),
    ("황보라 매니저", "010-2345-0021", {}), ("신유나", "010-2345-0022", {}), ("신윤아", "010-2345-0023", {}), ("권태산", "010-2345-0024", {}),
    ("송이 세탁소", "031-234-0025", {}), ("안도윤", "010-2345-0026", {}), ("류진 기사님", "010-2345-0027", {}), ("홍길순", "010-2345-0028", {}),
    ("Kim Dana", "010-2345-0029", {}), ("LK건설 소장님", "010-2345-0030", {}), ("백승아", "010-2345-0031", {}), ("백승하", "010-2345-0032", {}),
    ("남궁민재", "010-2345-0033", {}), ("조은별", "010-2345-0034", {}), ("노을빛 스튜디오", "010-2345-0035", {}), ("문가람", "010-2345-0036", {}),
    ("배수빈", "010-2345-0037", {}), ("전하율", "010-2345-0038", {}), ("하늘 어린이집", "02-345-0039", {}), ("구본아", "010-2345-0040", {}),
    ("이서진 대리", "010-2345-0041", {}), ("이안나", "010-2345-0042", {"org": "새벽유통", "title": "대리"}), ("이강산 과장", "010-2345-0043", {}), ("문하온", "010-2345-0044", {"org": "모래시계", "title": "팀장"}),
    ("서이든", "010-2345-0045", {"org": "달빛서점", "title": "대표이사"}), ("강하람 교수", "010-2345-0046", {}), ("한빛은행 성수 최유리 계장", "010-2345-0047", {}), ("성수 부동산 양실장", "010-2345-0048", {}),
]
STUCK = [("대성설비곽동현부장", "010-2345-0049", {})]
PHONE = {name: re.sub(r"^\+82 ?", "0", phone).replace("-", "") for name, phone, _ in PEOPLE}
ORG = {PHONE[name]: " ".join(x for x in (more["org"], more.get("title")) if x) for name, _, more in PEOPLE if more.get("org")}
SAYS = [
    "[Web발신]\n[한빛은행] 12/24 14:03\n입금 1,250,000원\n(주)가온테크\n잔액 9,870,000원",
    "[Web발신]\n(광고) 연말 특가! 최대 70% 할인\n무료거부 080-123-4567",
    "[Web발신] 인증번호는 [482913] 입니다. 타인에게 알려주지 마세요.",
    "대표님 안녕하세요  :)\n\n시안 2안으로 갈게요!!\n\n- 로고는 조금 더 크게\n- 색은 #1A73E8\n감사합니다 🙏🏻",
    "네", "ㅇㅇ 알겠어", "  앞에 빈칸이 있는 문자  ", "금액은 3,300,000원(부가세 별도)이고 계약금 50% 먼저 부탁드려요.",
    "[Web발신]\n[새벽택배] 송장 1234-5678-9012\n오늘 18~20시 도착 예정\nhttps://example.com/t?id=9&x=%EA%B0%80",
    "\"따옴표\"와 '작은따옴표', 역슬래시 \\ 그리고 탭\t끝", "e.g. Meeting @ 3PM — Room #5; bring 100% cotton & <tag>", "회신이 늦었습니다. 내일(25일) 오전 10시 30분에 뵙겠습니다!",
]
LONG = "계약 조건을 정리해 드립니다.\n" + "\n".join(f"{i}. 항목 {i}번은 {i * 1000:,}원이며 {i}일 안에 처리합니다." for i in range(1, 121))
HUGE = "가나다라마바사아자차카타파하 " * 1500
STRANGERS = [
    {"phone": "01077770001", "text": "안녕하세요 모래시계 노대리입니다.\n시안 확인 부탁드려요", "at": NOW - 40 * MIN - 5000, "type": 1},
    {"phone": "01077770002", "text": "한빛은행 최유리 계장입니다.\n번호가 바뀌었어요", "at": NOW - 3 * DAY - 7000, "type": 1},
]
NOTICES = {
    "은행": {"phone": "15889901", "text": "[Web발신]\n[KB]12/22 14:05\n123456**789\n가온테크\n입금\n132,000\n잔액22,446,480", "at": NOW - 3 * DAY - 2 * HOUR, "type": 1},
    "카드": {"phone": "15888701", "text": "[Web발신]\n삼성8840승인 한*윤\n12,000원 일시불\n12/22 12:41 국밥집\n누적520,100원", "at": NOW - 3 * DAY - 4 * HOUR, "type": 1},
    "택배": {"phone": "15881256", "text": "[Web발신]\n[CJ대한통운]\n오늘 배송 완료했습니다.\n운송장번호: 5712-1029-4410", "at": NOW - 3 * DAY - 5 * HOUR, "type": 1},
    "홈택스": {"phone": "126", "text": "[Web발신]\n[홈택스] 인증번호 [739201]를 입력해 주세요.", "at": NOW - 3 * DAY - 6 * HOUR, "type": 1},
    "통신": {"phone": "15889901", "text": "[Web발신]\n[KB]12/21 09:41\n123456**789\n(주)케이티\n출금\n88,000\n잔액22,314,480", "at": NOW - 5 * DAY, "type": 1},
}


def jpeg(width, height, color, turn=1, mark=True):
    image = Image.new("RGB", (width, height), color)
    if mark:
        ImageDraw.Draw(image).rectangle([0, 0, width // 2, height // 8], fill=(220, 20, 20))
    exif = Image.Exif()
    exif[274] = turn
    raw = io.BytesIO()
    image.save(raw, "JPEG", quality=80, exif=exif)
    return raw.getvalue()


def letters():
    rows = []
    for i in range(200):
        name = PEOPLE[i % len(PEOPLE)][0]
        text = SAYS[i % len(SAYS)] if i % 25 else LONG
        sender = "15881234" if text.startswith("[Web발신]") else PHONE[name]
        rows.append({"phone": sender, "text": text + (f" {i}" if text in ("네", "ㅇㅇ 알겠어") else ""), "at": NOW - 10 * MIN - i * 97 * MIN - rnd.randrange(50_000), "type": 2 if i % 4 == 3 and sender != "15881234" else 1})
    return rows + STRANGERS + list(NOTICES.values())


def norm(name):
    return re.sub(r"\D", "", name)


def ready():
    check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
    adb("root")
    time.sleep(3)
    boot_wait()
    info("설치", adb("install", "-r", "-g", "app.apk", timeout=180))
    shell("cmd alarm set-timezone Asia/Seoul")
    korean()
    shell(f"appops set {APP} WRITE_SMS allow")
    for kind in KINDS:
        allow(kind)


SOURCE = f"{OUT}look_"


def media():
    shell("mkdir -p /sdcard/Recordings/Call /sdcard/DCIM/Camera /sdcard/DCIM/Screenshots /sdcard/Pictures/KakaoTalk /sdcard/Download/KakaoTalk /sdcard/Documents")
    here = tempfile.mkdtemp(dir=OUT)

    def put(where, raw, at):
        path = f"{here}/{len(os.listdir(here))}"
        open(path, "wb").write(raw)
        adb("push", path, f"/data/local/tmp/one")
        shell(f"cat /data/local/tmp/one > '{where}'; touch -d @{at // 1000} '{where}'")

    tapes = {
        "talk": (NOW - 3 * HOUR, 300, "김휘균 대리", 1), "park": (NOW - 5 * HOUR, 41, "박소율 실장", 2), "bare": (NOW - 26 * HOUR, 95, None, 1),
        "old": (NOW - 9 * DAY, 120, "이도현 대표님", 2), "lost": (NOW - 4 * DAY, 60, "010-9876-5432", 1),
    }
    calls = [{"phone": "01098765432" if name and name.startswith("010") else PHONE.get(name, "01055554444"), "at": at, "sec": sec, "type": kind, "name": name if name in PHONE else ""} for at, sec, name, kind in tapes.values()]
    sound = open(HERE + "/look/call.m4a", "rb").read()
    for at, sec, name, _ in tapes.values():
        put(f"/sdcard/Recordings/Call/통화 녹음 {name or '01055554444'}_{stamp(at + 4000)}.m4a", sound, at + sec * 1000)
    shots = {
        "/sdcard/DCIM/Camera/20261224_101500.jpg": (jpeg(4000, 3000, (30, 90, 200)), NOW - 2 * HOUR),
        "/sdcard/DCIM/Camera/20261224_111500.jpg": (jpeg(4000, 3000, (30, 160, 90), turn=6), NOW - 1 * HOUR),
        "/sdcard/DCIM/Screenshots/Screenshot_20261224_120000_KakaoTalk.jpg": (jpeg(1080, 2400, (240, 230, 20)), NOW - 30 * MIN),
        "/sdcard/Pictures/KakaoTalk/1766550000000.jpg": (jpeg(900, 700, (90, 90, 90)), NOW - 20 * MIN),
    }
    for where, (raw, at) in shots.items():
        put(where, raw, at)
    see = io.BytesIO()
    Image.new("RGBA", (600, 400), (0, 0, 0, 0)).save(see, "PNG")
    put("/sdcard/DCIM/Screenshots/투명.png", see.getvalue(), NOW - 40 * MIN)
    pdf = b"%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n"
    papers = {
        "/sdcard/Download/KakaoTalk/가온테크 견적서 최종.pdf": pdf, "/sdcard/Download/계약서(초안).hwp": b"HWP Document File" + b"\0" * 400,
        "/sdcard/Documents/정산표.xlsx": b"PK\x03\x04" + b"\0" * 900, "/sdcard/Download/큰파일.pdf": pdf + b"\0" * (11 * 1024 * 1024),
        "/sdcard/Download/받는중.pdf.crdownload": b"half",
    }
    for where, raw in papers.items():
        put(where, raw, NOW - 15 * MIN)
    shell("content call --uri content://media/ --method scan_volume --arg external_primary", 120)
    return tapes, calls, shots, papers


def small():
    texts = letters()
    photo = jpeg(640, 480, (200, 120, 40))
    pack = {
        "mms": [
            {"from": PHONE["김휘균 대리"], "to": [ME], "at": NOW - 7 * MIN, "sub": "견적 드려요", "parts": [{"ct": "application/smil", "text": "<smil/>"}, {"ct": "text/plain", "text": "견적서 사진이에요\n합계 4,400,000원"}, {"ct": "image/jpeg", "name": "photo.jpg", "bytes": base64.b64encode(photo).decode()}]},
            {"from": PHONE["박소율 실장"], "to": [ME], "at": NOW - 8 * MIN, "parts": [{"ct": "text/plain", "text": LONG}]},
            {"from": PHONE["최예린 팀장"], "to": [ME], "at": NOW - 9 * MIN, "parts": [{"ct": "text/plain", "text": "첫째 조각"}, {"ct": "text/plain", "text": "둘째 조각\n"}, {"ct": "text/plain", "text": "셋째 조각"}]},
            {"from": PHONE["정민서"], "to": [ME, PHONE["신유나"], PHONE["신윤아"]], "at": NOW - 6 * MIN, "parts": [{"ct": "text/plain", "text": "단체로 보내요. 토요일 11시예요"}]},
            {"out": True, "to": [PHONE["엄마"]], "at": NOW - 5 * MIN, "parts": [{"ct": "image/jpeg", "name": "out.jpg", "bytes": base64.b64encode(photo).decode()}]},
            {"from": PHONE["조은별"], "to": [ME], "at": NOW - 4 * MIN, "tr": "proto:abcdef", "parts": [{"ct": "text/plain", "text": "채팅으로 보낸 글이에요 😊"}]},
            {"from": PHONE["문가람"], "to": [ME], "at": NOW - 3 * MIN, "kind": 130, "parts": []},
            {"from": "15990000", "to": [ME], "at": NOW - 150_000, "parts": [{"ct": "text/plain", "text": HUGE}]},
        ],
        "chat": [
            {"phone": PHONE["배수빈"], "text": "채팅+로 온 글이에요\n줄도 바꿨어요", "at": NOW - 2 * MIN, "type": 1},
            {"phone": PHONE["배수빈"], "text": "제가 보낸 채팅+", "at": NOW - 100_000, "type": 2},
            {"phone": texts[4]["phone"], "text": texts[4]["text"], "at": texts[4]["at"] + 3000, "type": texts[4]["type"]},
        ],
    }
    return texts, pack


def same_texts(rows, texts, pack):
    got = {(r["at"], r["phone"], r["way"]): r for r in rows if r["ref"].startswith("sms:")}
    bad = []
    for t in texts:
        r = got.get((t["at"], t["phone"], "out" if t["type"] == 2 else "in"))
        if not r or r["text"] != t["text"] or r["cut"] or r["kind"] != "sms":
            bad.append((t["text"][:20], r and r["text"][:20]))
    return bad


def reading(texts, pack):
    got = look({"what": "messages", "way": "any", "limit": 200, "from": NOW - 3 * HOUR}, {"what": "messages", "way": "any", "limit": 200, "to": NOW - 3 * HOUR}, {"what": "messages", "limit": 200, "to": NOW - 5 * DAY})
    info("찾은 기록", got["log"])
    a, b, c = got["data"]["answers"]
    rows = a["rows"] + b["rows"] + c["rows"]
    rows = list({r["ref"]: r for r in rows}.values())
    check(f"문자 {len(texts)}통이 글자까지 같음", not same_texts(rows, texts, pack), same_texts(rows, texts, pack)[:3])
    check("최근 것부터 줌", all(x["at"] >= y["at"] for part in (a, b, c) for x, y in zip(part["rows"], part["rows"][1:])))
    kinds = {k: sum(r["kind"] == k for r in rows) for k in ("sms", "mms", "chat", "notice")}
    check("종류마다 개수가 맞음", kinds == {"sms": len(texts), "mms": 6, "chat": 3, "notice": 0}, kinds)
    of = {r["at"] // 1000: r for r in rows if r["kind"] != "sms"}
    sec = lambda minute: (NOW - minute * MIN) // 1000
    one = of.get(sec(7), {})
    check("사진 문자: 제목, 글, 사진", one.get("text") == "견적 드려요\n견적서 사진이에요\n합계 4,400,000원" and [p["mime"] for p in one.get("pictures", [])] == ["image/jpeg"] and one["pictures"][0]["size"] > 1000 and one["phone"] == PHONE["김휘균 대리"] and one["name"] == "김휘균 대리", one)
    check("긴 문자가 안 잘림", of.get(sec(8), {}).get("text") == LONG and len(LONG) > 2000, len(of.get(sec(8), {}).get("text", "")))
    check("여러 조각이 차례대로", of.get(sec(9), {}).get("text") == "첫째 조각\n둘째 조각\n셋째 조각", of.get(sec(9)))
    group = of.get(sec(6), {})
    check("단체 문자", group.get("others") == 2 and group.get("phone") == PHONE["정민서"], group)
    sent = of.get(sec(5), {})
    check("보낸 사진", sent.get("way") == "out" and sent.get("phone") == PHONE["엄마"] and sent.get("text") == "" and len(sent.get("pictures", [])) == 1, sent)
    check("구글 메시지 채팅", of.get(sec(4), {}).get("kind") == "chat" and of[sec(4)]["text"] == "채팅으로 보낸 글이에요 😊", of.get(sec(4)))
    huge = of.get((NOW - 150_000) // 1000, {})
    check("2만 자를 넘으면 자르고 알림", huge.get("cut") is True and huge.get("text") == HUGE[:20000], (huge.get("cut"), len(huge.get("text", ""))))
    chat = of.get(sec(2), {})
    check("삼성 채팅+", chat.get("text") == "채팅+로 온 글이에요\n줄도 바꿨어요" and chat.get("kind") == "chat" and chat.get("ref", "").startswith("im:"), chat)
    check("두 곳에 있는 글은 한 번만", sum(r["text"] == texts[4]["text"] and r["phone"] == texts[4]["phone"] for r in rows) == 1)
    check("모든 칸이 있음", all(set(r) >= {"ref", "kind", "way", "at", "phone", "name", "org", "person", "text", "cut", "pictures", "others"} for r in rows))
    names = {phone: name for name, phone in PHONE.items()}
    check("보낸 사람의 이름이 연락처 그대로: +82 로 저장한 사람도", all(r["name"] == names.get(r["phone"]) for r in rows), [(r["phone"], r["name"], names.get(r["phone"])) for r in rows if r["name"] != names.get(r["phone"])][:5])
    check("보낸 사람의 회사는 연락처에 적힌 그대로, 없으면 빈칸", all(r["org"] == ORG.get(r["phone"]) for r in rows) and len({r["org"] for r in rows}) > 5, [(r["name"], r["org"], ORG.get(r["phone"])) for r in rows if r["org"] != ORG.get(r["phone"])][:5] or {r["org"] for r in rows})
    check("살펴본 개수", a["seen"]["count"] + b["seen"]["count"] == len(texts) + 9 and a["seen"]["newest"] == NOW - 100_000 and a["seen"].get("held") is True, (a["seen"], b["seen"]))
    return rows


def picking(texts):
    got = ask("messages", words=["은행"], limit=50, way="in")
    want = [t for t in texts if "은행" in t["text"]]
    check("낱말로 찾기", len(got["rows"]) == min(50, len(want)) and all("은행" in r["text"] for r in got["rows"]), (len(got["rows"]), len(want)))
    got = ask("messages", words=["견적서 사진", "없는말"], limit=5)
    check("띄어쓰기 없이도 찾고 사진 문자 안에서도 찾음, 3분 앞서 온 문자도 함께", [(r["kind"], r.get("by"), r["phone"]) for r in got["rows"]] == [("mms", None, PHONE["김휘균 대리"]), ("sms", "near", PHONE["김휘균 대리"])], got["rows"][:2])
    got = ask("messages", who=who("새벽택배"), way="in", limit=3)
    check("연락처에 없는 곳은 글에서 찾음", not got["people"] and len(got["rows"]) == 3 and all(r["by"] == "text" and "새벽택배" in r["text"] for r in got["rows"]), (got["people"], [r.get("by") for r in got["rows"]]))
    got = ask("messages", words=["절대없는말"], **{"from": NOW - DAY})
    check("없으면 none 과 본 개수", got["status"] == "none" and got["rows"] == [] and got["seen"]["count"] > 5 and got["why"] is None, got)
    lone = [t for t in texts if NOW - 2 * DAY <= t["at"] <= NOW - DAY]
    got = ask("messages", limit=200, **{"from": NOW - 2 * DAY, "to": NOW - DAY})
    check("기간 안의 것만", len(got["rows"]) == len(lone) and got["seen"]["count"] == len(lone), (len(got["rows"]), len(lone)))
    edge = texts[10]["at"]
    got = ask("messages", limit=5, **{"from": edge, "to": edge})
    check("기간의 양 끝도 넣음", [r["text"] for r in got["rows"]] == [texts[10]["text"]], got["rows"])
    sent = ask("messages", way="out", limit=200)["rows"]
    check("보낸 것만", sent and all(r["way"] == "out" for r in sent) and len(sent) == sum(t["type"] == 2 for t in texts) + 2, len(sent))
    got = ask("messages", limit=1)
    check("방금 온 것 하나", len(got["rows"]) == 1 and got["rows"][0]["at"] == NOW - 100_000, got["rows"])


def places(texts):
    day = {"from": NOW - 4 * DAY, "to": NOW - 3 * DAY}
    clerk = "한빛은행 성수 최유리 계장"
    want = sorted(t["text"] for t in texts if day["from"] <= t["at"] <= day["to"] and t["type"] == 1 and ("은행" in t["text"] or t["phone"] in (PHONE[clerk], NOTICES["은행"]["phone"])))
    for label, more in (("", {}), (", 낱말까지 은행이어도", {"words": ["은행"]})):
        got = ask("messages", who=who("은행"), way="in", limit=20, **day, **more)
        mine = [r for r in got["rows"] if r["person"] is not None]
        others = [r for r in got["rows"] if r["person"] is None]
        check(f"어제 은행에서 온 문자: 은행 사람과 은행 알림을 함께{label}", [p["name"] for p in got["people"]][:1] == [clerk] and sorted(r["text"] for r in got["rows"]) == want and len(mine) == 1 and mine[0]["phone"] == PHONE[clerk]
              and {r["phone"] for r in others} == {"15881234", "01077770002", NOTICES["은행"]["phone"]} and all(r["by"] == "text" for r in others), ([(p["name"], p["score"]) for p in got["people"]], [(r["phone"], r.get("by"), r["person"], r["text"][:14]) for r in got["rows"]], len(want)))
    got = ask("messages", who=who("최유리 계장"), limit=5, **{"from": NOW - 3 * DAY - HOUR, "to": NOW - 3 * DAY})
    check("사람은 있는데 그때 온 글이 없으면 글에서 한 번 더", got["status"] == "ok" and [p["name"] for p in got["people"]] == [clerk] and [(r["phone"], r["by"], r["person"]) for r in got["rows"]] == [("01077770002", "text", None)], got)
    got = ask("messages", who=who("최유리 계장"), limit=5, **{"from": NOW - 4 * DAY, "to": NOW - 3 * DAY - HOUR})
    check("사람 글이 있으면 그것만", got["rows"] and all(r["person"] == got["people"][0]["id"] and "by" not in r for r in got["rows"]), got["rows"])
    paid = [NOTICES["통신"]["text"]]
    said = {"who": ask("messages", who=who("KT"), limit=5), "read": ask("messages", who=who("케이티"), limit=5), "words": ask("messages", words=["KT"], limit=5), "both": ask("messages", who=who("KB국민은행"), words=["KT"], limit=5)}
    check("KT라고 해도 (주)케이티를 찾음", all([r["text"] for r in got["rows"]] == paid for got in said.values()), {k: (got["status"], [(p["name"], p["score"]) for p in got["people"]], [r["text"][:20] for r in got["rows"]]) for k, got in said.items()})
    parcels = sorted(t["text"] for t in texts if day["from"] <= t["at"] <= day["to"] and ("새벽택배" in t["text"] or t is NOTICES["택배"]))
    wrong = []
    for said, want in (("국민은행", [NOTICES["은행"]["text"]]), ("카드", [NOTICES["카드"]["text"]]), ("카드사", [NOTICES["카드"]["text"]]), ("삼성카드", [NOTICES["카드"]["text"]]), ("현대카드", []), ("택배", parcels)):
        got = ask("messages", who=who(said), limit=20, **day)
        if sorted(r["text"] for r in got["rows"]) != want or (got["status"] == "ok") != bool(want):
            wrong.append((said, len(want), got["status"], [(p["name"], p["score"]) for p in got["people"]], [(r["phone"], r["text"][:16]) for r in got["rows"]]))
    check("은행·카드·택배라는 말이 없는 알림도 찾음", not wrong and len(parcels) > 1, wrong)
    got = ask("messages", who=who("택배 기사님"), way="in", limit=2)
    check("택배 기사님은 택배 글로", len(got["rows"]) == 2 and all("택배" in r["text"] for r in got["rows"]), got["rows"])


def called(tapes):
    want = {
        "이 대리": ["이서진 대리", "이안나"], "이대리님": ["이서진 대리", "이안나"], "오 과장": ["오지훈 과장"], "김 대리님": ["김휘균 대리"], "문 팀장님": ["문하온"], "서 대표님": ["서이든"],
        "강 교수님": ["강하람 교수"], "양 실장님": ["성수 부동산 양실장"], "이 대표님": ["이도현 대표님"], "윤 사장님": ["윤재호 사장님"],
        "곽 부장님": ["대성설비곽동현부장"], "대성설비 곽 부장": ["대성설비곽동현부장"],
    }
    wrong = []
    for said, names in want.items():
        got = ask("contacts", who=who(said))["people"]
        if [p["name"] for p in got if p["score"] >= 0.9] != names or any(p["score"] != 0.96 for p in got if p["score"] >= 0.9):
            wrong.append((said, names, [(p["name"], p["score"], p["last"]) for p in got]))
    check(f"성과 직함 {len(want)}가지로 사람 찾기", not wrong, wrong)
    got = ask("contacts", who=who("이 대리"))
    check("성만 같고 직함이 다른 사람은 넣지 않음", got["status"] == "ok" and not {p["name"] for p in got["people"]} & {"이강산 과장", "이도현 대표님", "이도연"}, [(p["name"], p["score"]) for p in got["people"]])
    got = ask("contacts", who=who("강 대리"))["people"]
    check("직함까지 같은 사람이 없으면 성이 같은 사람을 낮은 점수로", {p["name"] for p in got if p["score"] == 0.64} == {"강채원", "강하람 교수"} and all(p["score"] < 0.9 for p in got), [(p["name"], p["score"]) for p in got])
    got = ask("contacts", who=who("윤 대표님"))["people"]
    check("대표라고 불러도 사장으로 적힌 사람이 앞", [(p["name"], p["score"]) for p in got] == [("윤재호 사장님", 0.8), ("윤제호", 0.64)], [(p["name"], p["score"]) for p in got])
    got = ask("contacts", who=who("새벽유통 이 대리"))["people"]
    check("회사까지 말하면 그 사람이 앞", [(p["name"], p["score"]) for p in got][:2] == [("이안나", 0.96), ("이서진 대리", 0.9)], [(p["name"], p["score"]) for p in got])
    got = ask("contacts", who=who("가온테크 과장님"))["people"]
    check("회사와 직함으로", [(p["name"], p["score"]) for p in got][:2] == [("정민수", 0.96), ("김휘균 대리", 0.9)], [(p["name"], p["score"]) for p in got])
    got = ask("messages", who=who("이 대리"), limit=2)
    ids = {p["id"] for p in got["people"][:2]}
    check("이 대리 두 사람의 문자를 다 줌", {r["person"] for r in got["rows"]} == ids and len(ids) == 2, [(r["name"], r["text"][:10]) for r in got["rows"]])
    got = ask("messages", who=who("노 대리님"), limit=3)
    check("연락처에 없는 노 대리님은 글에서도 찾음", [r["text"] for r in got["rows"] if r.get("by") == "text"] == [STRANGERS[0]["text"]] and all(p["score"] < 0.9 for p in got["people"]), ([(p["name"], p["score"]) for p in got["people"]], [(r["phone"], r.get("by")) for r in got["rows"]]))
    got = ask("recordings", who=who("김 대리님"), limit=1)
    check("성과 직함으로 통화 녹음", got["rows"] and got["rows"][0]["at"] == tapes["talk"][0] and got["rows"][0]["name"] == "김휘균 대리", got)


def people(texts):
    want = {
        "김휘균": "김휘균 대리", "김희균": "김희균", "휘균 대리": "김휘균 대리", "박소율": "박소율 실장", "소율 실장님": "박소율 실장", "이도현 대표": "이도현 대표님",
        "이도연": "이도연", "가온테크 정민수": "정민수", "엄마": "엄마", "한우리치과": "한우리 치과", "윤재호": "윤재호 사장님", "윤제호": "윤제호",
        "채원이 동생": "강채원", "다나": "", "김다나": "", "남궁민재": "남궁민재", "엘케이 건설": "LK건설 소장님", "노을빛스튜디오": "노을빛 스튜디오", "신유나": "신유나", "신윤아": "신윤아",
    }
    wrong = []
    for said, name in want.items():
        got = ask("contacts", who=who(said))
        first = (got.get("people") or [{}])[0].get("name", "")
        if first != name or (name and got["status"] != "ok") or (not name and first):
            wrong.append((said, name, [(p["name"], p["score"]) for p in got.get("people", [])[:3]]))
    check(f"이름 {len(want)}가지로 사람 찾기", not wrong, wrong)
    got = ask("contacts", who=who("김휘균"))
    top = got["people"][0]
    check("비슷한 사람도 함께, 점수 차례로", [p["name"] for p in got["people"]][:2] == ["김휘균 대리", "김희균"] and all(x["score"] >= y["score"] for x, y in zip(got["people"], got["people"][1:])) and len(got["people"]) <= 6, [(p["name"], p["score"]) for p in got["people"]])
    check("사람 칸", top["phones"] == [PHONE["김휘균 대리"]] and top["org"] == "가온테크" and top["by"] == "name" and top["score"] == 1 and isinstance(top["id"], int) and top["last"] == (NOW - 7 * MIN) // 1000 * 1000, top)
    got = ask("contacts", who=who(phones=["+82-10-2345-0003"]))
    check("번호로 사람 찾기", [(p["name"], p["by"], p["score"]) for p in got["people"]] == [("박소율 실장", "phone", 1)], got["people"])
    got = ask("contacts", who=who("없는사람이름"))
    check("없는 사람", got["status"] == "none" and got["people"] == [] and got["seen"]["count"] == len(PEOPLE + STUCK), got)
    got = ask("contacts", who=who("가온테크"))
    check("회사 이름으로", {p["name"] for p in got["people"]} >= {"김휘균 대리", "정민수"}, [(p["name"], p["score"]) for p in got["people"]])
    got = ask("messages", who=who("김휘균"), limit=3)
    ids = {p["id"]: p for p in got["people"]}
    mine = [r for r in got["rows"] if r["person"] == got["people"][0]["id"]]
    check("사람의 문자", mine and mine[0]["text"].startswith("견적 드려요") and all(r["phone"] in ids[r["person"]]["phones"] and r["name"] == ids[r["person"]]["name"] for r in got["rows"]) and len(mine) <= 3, [(r["name"], r["kind"], r["text"][:10]) for r in got["rows"]])
    got = ask("messages", who=who("박소율 실장"), limit=1)
    check("한 사람에 하나씩", got["rows"][0]["text"] == LONG and len([r for r in got["rows"] if r["person"] == got["people"][0]["id"]]) == 1, [(r["name"], len(r["text"])) for r in got["rows"]])
    got = ask("messages", who=who(phones=["1588-1234"]), limit=2)
    check("저장 안 된 번호", len(got["rows"]) == 2 and all(r["phone"] == "15881234" and r["person"] is None and r["by"] == "phone" for r in got["rows"]), got["rows"][:1])
    got = ask("messages", who=who("배수빈"), limit=5)
    check("사람의 채팅+", [r["text"] for r in got["rows"]][:2] == ["제가 보낸 채팅+", "채팅+로 온 글이에요\n줄도 바꿨어요"], [r["text"][:14] for r in got["rows"]])
    got = ask("messages", who=who("신유나"), limit=5)
    check("단체 문자에 함께 있던 사람의 것으로 치지 않음", all("단체로" not in r["text"] for r in got["rows"]), [r["text"][:14] for r in got["rows"]])


def talking(tapes, calls):
    got = ask("calls", limit=200)
    check("통화 기록", len(got["rows"]) == len(calls) and got["seen"]["count"] == len(calls), (len(got["rows"]), len(calls), got["seen"]))
    by = {r["at"]: r for r in got["rows"]}
    way = {1: "in", 2: "out", 3: "missed", 5: "rejected"}
    bad = [c for c in calls if by.get(c["at"], {}).get("way") != way[c["type"]] or by[c["at"]]["sec"] != c["sec"] or by[c["at"]]["phone"] != c["phone"]]
    check("통화 칸이 넣은 것과 같음", not bad, bad[:2])
    paired = {at: by[at]["recording"] for at, *_ in tapes.values()}
    check("녹음 다섯 개가 제 통화에 붙음", all(paired.values()) and len({p["ref"] for p in paired.values()}) == 5 and all(p["size"] > 1000 and p["sec"] >= 1 for p in paired.values()), paired)
    check("녹음 없는 통화에는 안 붙음", sum(r["recording"] is not None for r in got["rows"]) == 5)
    check("통화한 사람의 회사", all(r["org"] == ORG.get(r["phone"]) for r in got["rows"]) and sum(r["org"] is not None for r in got["rows"]) > 5, [(r["name"], r["org"]) for r in got["rows"]][:8])
    got = ask("calls", way="missed", limit=200)
    check("부재중만", got["rows"] and all(r["way"] == "missed" for r in got["rows"]), len(got["rows"]))
    got = ask("calls", who=who("박소율"), limit=3)
    check("사람의 통화", got["rows"] and got["rows"][0]["person"] == got["people"][0]["id"] and got["rows"][0]["phone"] == PHONE["박소율 실장"] and got["rows"][0]["org"] == got["people"][0]["org"] == "한빛디자인 실장", got["rows"][:1])
    got = ask("recordings", who=who("김휘균 대리"), limit=1)
    at = tapes["talk"][0]
    row = (got["rows"] or [{}])[0]
    check("통화 녹음", got["status"] == "ok" and row.get("at") == at and row["file"].startswith("통화 녹음 김휘균 대리_") and row["phone"] == PHONE["김휘균 대리"] and row["name"] == "김휘균 대리" and row["person"] == got["people"][0]["id"] and row["way"] == "in" and got["why"] is None, got)
    got = ask("recordings", limit=10)
    check("모든 녹음", [r["org"] for r in got["rows"]] == ["가온테크", "한빛디자인 실장", None, None, "(주)새벽유통"] and got["seen"] == {"count": 5, "newest": (at + 4000) // 1000 * 1000}, ([(r["name"], r["org"]) for r in got["rows"]], got["seen"]))
    got = ask("recordings", who=who("한우리 치과"), limit=1)
    check("녹음이 없는 통화", got["status"] == "none" and got["why"] == "none" and got.get("call", {}).get("phone") == PHONE["한우리 치과"] and got["call"]["recording"] is None, got)
    got = ask("recordings", who=who("엄마"), limit=1)
    check("받지 않은 통화만 있으면 통화도 안 줌", got["status"] == "none" and got["why"] == "none" and "call" not in got, got)
    source = probe("source", {"ref": row.get("ref", "rec:0")})
    size = os.path.getsize(HERE + "/look/call.m4a")
    check("녹음 원본", source.get("real") == size == source.get("size") and source.get("mime", "").startswith("audio/") and pull("source") == open(HERE + "/look/call.m4a", "rb").read(), source)
    fresh = {"phone": PHONE["강채원"], "at": int(time.time() * 1000) - 45_000, "sec": 40, "type": 2, "name": "강채원"}
    info("방금 끊은 통화 넣기", probe("fill", {"calls": [fresh]}))
    got = look({"what": "recordings", "who": who("강채원"), "limit": 1})
    one, ms = got["data"]["answers"][0], got["log"].get("ms", 0)
    check("방금 끊은 통화는 3.5초쯤 기다려 보고 writing", one["status"] == "none" and one["why"] == "writing" and one["call"]["at"] == fresh["at"] and 3400 <= ms <= 4000, (ms, one))
    later = {"ms": 2200, "file": f"통화 녹음 강채원_{stamp(fresh['at'] + 2000)}.m4a", "bytes": base64.b64encode(open(HERE + "/look/call.m4a", "rb").read()).decode()}
    got = look({"what": "recordings", "limit": 1}, later=later)
    one, ms = got["data"]["answers"][0], got["log"].get("ms", 0)
    check("기다리는 사이에 생긴 녹음을 줌", [(r["at"], r["file"], r["name"], r["way"]) for r in one.get("rows", [])] == [(fresh["at"], later["file"], "강채원", "out")] and one["why"] is None and "call" not in one and one["seen"]["count"] == 6 and 2200 <= ms <= 4000, (ms, one))
    source = probe("source", {"ref": (one.get("rows") or [{"ref": "rec:0"}])[0]["ref"]})
    check("생긴 녹음의 원본", source.get("real") == size, source)


def pictures(shots, papers):
    got = ask("photos", limit=10)
    names = [r["name"] for r in got["rows"]]
    check("사진", {w.split("/")[-1] for w in shots} <= set(names) and got["rows"][0]["at"] >= got["rows"][-1]["at"], names)
    got = ask("photos", album="screenshot", limit=10)
    check("캡처만", got["rows"] and all(r["album"] == "screenshot" and r["folder"] == "Screenshots" for r in got["rows"]) and len(got["rows"]) == 2, got["rows"])
    got = ask("photos", album="camera", limit=10)
    check("카메라만", len(got["rows"]) == 2 and all(r["album"] == "camera" and r["folder"] == "Camera" for r in got["rows"]), got["rows"])
    camera = {r["name"]: r for r in got["rows"]}
    got = ask("photos", words=["카톡"], limit=10)
    check("카톡 사진", {r["name"] for r in got["rows"]} == {"1766550000000.jpg", "Screenshot_20261224_120000_KakaoTalk.jpg"}, got["rows"])
    turned = camera.get("20261224_111500.jpg", {"ref": "img:0"})
    got = look({"what": "open", "ref": turned["ref"]})
    raw = pull("file_a1")
    image = Image.open(io.BytesIO(raw)) if raw[:2] == b"\xff\xd8" else Image.new("RGB", (1, 1))
    corner = image.convert("RGB").getpixel((image.width - 20, 20))
    check("돌아간 사진을 바로 세워 1600으로", image.size == (1200, 1600) and corner[0] > 150 and corner[1] < 90, (image.size, corner, got["data"]["answers"][0]))
    one = got["data"]["answers"][0]
    check("open 답", one.get("status") == "ok" and one.get("mime") == "image/jpeg" and one.get("size") == len(raw) and one.get("name") == "20261224_111500.jpg" and got["files"].get("file_a1", {}).get("size") == len(raw), one)
    source = probe("source", {"ref": turned["ref"]})
    check("원본은 그대로", pull("source") == shots["/sdcard/DCIM/Camera/20261224_111500.jpg"][0], source)
    got = ask("files", limit=20)
    names = {r["name"]: r for r in got["rows"]}
    check("받은 파일", set(names) == {"가온테크 견적서 최종.pdf", "계약서(초안).hwp", "정산표.xlsx", "큰파일.pdf"}, list(names))
    paper = names.get("가온테크 견적서 최종.pdf", {"ref": "file:0"})
    check("받은 파일 칸", paper.get("folder") == "Download/KakaoTalk" and paper.get("mime") == "application/pdf" and paper.get("size") == len(papers["/sdcard/Download/KakaoTalk/가온테크 견적서 최종.pdf"]), paper)
    got = ask("files", words=["견적서"], ext=["pdf"], limit=5)
    check("이름과 종류로", [r["name"] for r in got["rows"]] == ["가온테크 견적서 최종.pdf"], got["rows"])
    got = look({"what": "open", "ref": paper["ref"]}, {"what": "open", "ref": names.get("큰파일.pdf", {"ref": "file:0"})["ref"]}, {"what": "open", "ref": "file:999999"}, {"what": "open", "ref": "sms:1"}, {"what": "weather"})
    marks = [(a["status"], a.get("why")) for a in got["data"]["answers"]]
    check("파일 열기: 그대로, 너무 큼, 없음, 모르는 것", marks == [("ok", None), ("failed", "too_big"), ("none", None), ("failed", None), ("failed", None)] and pull("file_a1") == papers["/sdcard/Download/KakaoTalk/가온테크 견적서 최종.pdf"], marks)
    part = next(r for r in ask("messages", who=who("김휘균"), limit=3)["rows"] if r["pictures"])["pictures"][0]
    got = look({"what": "open", "ref": part["ref"]})
    image = Image.open(io.BytesIO(pull("file_a1")))
    check("문자에 붙은 사진 열기", got["data"]["answers"][0]["status"] == "ok" and image.size == (640, 480), got["data"]["answers"][0])


def denied():
    for kind in KINDS:
        allow(kind, False)
        if kind in ("recordings", "photos"):
            allow("files", False)
        time.sleep(0.5)
        got = look(*[{"what": k, "limit": 1, **({"who": who("김휘균")} if k == "contacts" else {})} for k in KINDS])
        marks = {k: a["status"] for k, a in zip(KINDS, got["data"]["answers"])}
        field = probe("field").get("field", "")
        off = {kind} | ({"files"} if kind in ("recordings", "photos") else set())
        check(f"{kind} 권한을 빼면 그것만 denied", all((marks[k] == "denied") == (k in off) for k in KINDS) and field == ",".join(k for k in KINDS if k not in off), (marks, field))
        allow(kind)
        allow("files")
    allow("photos", False)
    allow("recordings", False)
    time.sleep(0.5)
    got = look({"what": "photos", "limit": 10}, {"what": "recordings", "limit": 10}, {"what": "photos", "album": "camera", "limit": 1})
    wide = got["data"]["answers"]
    opened = look({"what": "open", "ref": (wide[2]["rows"] or [{"ref": "img:0"}])[0]["ref"]}, {"what": "open", "ref": (wide[1]["rows"] or [{"ref": "rec:0"}])[-1]["ref"]})["data"]["answers"]
    check("모든 파일을 허락하면 사진과 녹음도 읽힘", [a["status"] for a in wide] == ["ok"] * 3 and len(wide[0]["rows"]) >= 5 and len(wide[1]["rows"]) == 6 and [a["status"] for a in opened] == ["ok", "ok"], ([(a["status"], len(a.get("rows", []))) for a in wide], opened))
    allow("photos")
    allow("recordings")
    shell(f"pm revoke {APP} android.permission.READ_MEDIA_IMAGES; pm grant {APP} android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
    allow("files", False)
    time.sleep(0.5)
    check("사진을 일부만 허락", probe("field").get("field") == "contacts,messages,calls,recordings,photos:some" and ask("photos", limit=3)["status"] in ("none", "ok"), probe("field"))
    for kind in KINDS:
        allow(kind, False)
    time.sleep(0.5)
    check("하나도 허락 안 함", probe("field").get("field") == "none", probe("field"))
    for kind in KINDS:
        allow(kind)
    check("모두 허락", probe("field").get("field") == ",".join(KINDS), probe("field"))
    allow("contacts", False)
    got = ask("recordings", who=who("김휘균 대리"), limit=1)
    check("연락처 없이도 이름으로 녹음을 찾음", got["rows"] and got["rows"][0]["name"] == "김휘균 대리", got)
    allow("contacts")


def strange(texts):
    for mode in ("closed", "strange", "none"):
        probe("chat", {"mode": mode})
        got = ask("messages", limit=5)
        check(f"채팅+가 {mode} 여도 문자는 읽음", got["status"] == "ok" and len(got["rows"]) == 5, got.get("status"))
    probe("store")
    probe("chat", {"mode": "ok"})
    probe("store")
    probe("field")
    time.sleep(1.5)
    lines = [json.loads(x) for x in shell(f"cat /data/data/{APP}/no_backup/voice-listening.log").split("\n") if x.startswith("{")]
    store = [x["detail"] for x in lines if x["event"] == "store"]
    perms = [x["detail"] for x in lines if x["event"] == "perms"]
    info("store 줄", store[-2:])
    info("perms 줄", perms[-2:])
    week = [t for t in texts if t["at"] > NOW - 7 * DAY]
    full = [x for x in store if "im_cols" in x][-1:]
    check("store 줄", full and full[0]["sms"] == len(week) and full[0]["mms"] == 6 and full[0]["chat"] == 4 and full[0]["im_cols"].startswith("_id,thread_id,address,body,date") and full[0]["newest_h"] == 0 and full[0].get("app"), (full, len(week)))
    check("채팅+를 못 읽으면 까닭을 남김", any(x.get("im_why") and "im_cols" not in x for x in store), store[-3:])
    check("perms 줄", perms and set(perms[-1]) >= set(KINDS) | {"blocked"} and all(perms[-1][k] is True for k in KINDS), perms[-1:])
    leak = [x for x in lines if x["event"] in ("store", "perms", "look") and any(n in json.dumps(x, ensure_ascii=False) for n in ("0102345", "김휘균", "은행"))]
    check("기록에 내용, 이름, 번호가 없음", not leak, leak[:1])


def notice():
    listener = f"{APP}/{APP}.ChatNotificationListener"
    shell(f"cmd notification allow_listener {listener}")
    time.sleep(3)
    made = probe("veil", {"on": True})
    time.sleep(3)
    old = NOTICES["홈택스"]
    got = ask("messages", who=who("홈택스"), words=["인증번호"], way="in", limit=1)
    row = (got["rows"] or [{}])[0]
    check("가려진 새 문자와 전에 온 보이는 문자를 함께 줌", got["status"] == "ok" and [(r["kind"], r.get("hidden", False), r["text"], r["person"], r["phone"], r["name"], r.get("by")) for r in got["rows"]] == [("notice", True, "", None, None, None, None), ("sms", False, old["text"], None, "126", None, "text")] and row["at"] > old["at"] + 2 * DAY, (made, got))
    got = ask("messages", who=who("엄마"), limit=2)
    check("사람을 물어도 가려진 문자가 있다고 알려 줌", [r["person"] for r in got["rows"] if r.get("hidden")] == [None] and len([r for r in got["rows"] if r["person"] == got["people"][0]["id"]]) == 2, got)
    got = ask("messages", words=["인증번호"], limit=3)
    check("낱말로 물어도 가려진 문자가 있다고 알려 줌", [bool(r.get("hidden")) for r in got["rows"]] == [True, False, False, False] and all("인증번호" in r["text"] for r in got["rows"][1:]), got["rows"])
    got = ask("messages", who=who("홈택스"), words=["인증번호"], **{"from": NOW - 4 * DAY, "to": NOW - 3 * DAY})
    check("물은 기간 밖이면 가려진 문자를 넣지 않음", [r["text"] for r in got["rows"]] == [old["text"]], got["rows"])
    got = ask("messages", who=who("홈택스"), way="out", limit=2)
    check("보낸 문자를 물으면 가려진 문자를 넣지 않음", got["status"] == "none" and not got["rows"], got)
    got = ask("messages", way="unanswered", limit=50, **{"from": NOW - DAY})
    check("답 안 한 사람에는 가려진 문자를 안 붙임", got["status"] == "ok" and not any(r.get("hidden") for r in got["rows"]), [r for r in got["rows"] if r.get("hidden")])
    got = ask("messages", limit=1)
    check("방금 온 문자가 가려진 것이면 그것", [bool(r.get("hidden")) for r in got["rows"]] == [True] and got["seen"]["newest"] == got["rows"][0]["at"], got)
    probe("veil", {"on": False})
    time.sleep(1)
    since = int(shell("date +%s%3N"))
    adb("emu", "sms", "send", "01023450026", "Notice letter one")
    adb("emu", "sms", "send", "15447788", "Your verification code is 482913. Do not share it.")
    time.sleep(8)
    shown = [b.split("\n")[0][:160] for b in shell("dumpsys notification --noredact").split("NotificationRecord(")[1:] if "messaging" in b[:300]]
    got = ask("messages", limit=10, **{"from": since - 5000})
    info("떠 있는 문자 알림", shown)
    info("방금 온 문자", [(r["kind"], r["phone"], r["text"], r.get("hidden")) for r in got["rows"]])
    check("알림에도 떠 있는 문자를 두 번 주지 않음", sorted(r["text"] for r in got["rows"] if not r.get("hidden")) == sorted(["Notice letter one", "Your verification code is 482913. Do not share it."]) and got["seen"]["count"] == len(got["rows"]), got)
    shell(f"cmd notification disallow_listener {listener}")


def owed(items, begin, end, named):
    replied = {}
    for phone, at, out, _ in items:
        if out and at >= begin:
            replied[phone] = max(at, replied.get(phone, 0))
    mine = {}
    for phone, at, out, text in sorted(items, key=lambda x: -x[1]):
        first = next((line.strip().lower() for line in text.split("\n") if line.strip()), "")
        if out or not begin <= at <= end or at <= replied.get(phone, 0) or not (re.match(r"01\d{8,9}$", phone) or phone in named) or first.startswith(("[web발신]", "(광고)")):
            continue
        mine.setdefault(phone, []).append((at, text))
    return {phone: rows[:10] for phone, rows in mine.items()}


def grouped(rows):
    mine = {}
    for r in rows:
        mine.setdefault(r["phone"], []).append((r["at"], r["text"]))
    return mine


def chatting(rows):
    probe("chat", {"mode": "ok"})
    filled("fill", rows, 60)


def waiting(texts, pack):
    chatting({"chat": pack["chat"]})
    named = set(PHONE.values())
    items = [(t["phone"], t["at"], t["type"] == 2, t["text"]) for t in texts]
    items += [(c["phone"], c["at"], c["type"] == 2, c["text"]) for c in pack["chat"][:2]]
    for m in pack["mms"]:
        if m.get("kind") != 130:
            body = "\n".join(x["text"].strip("\n") for x in m["parts"] if x["ct"] == "text/plain")
            items += [(phone, m["at"] // 1000 * 1000, bool(m.get("out")), (m["sub"] + "\n" if m.get("sub") else "") + body) for phone in (m["to"] if m.get("out") else [m["from"]])]
    want = owed(items, NOW - 20 * DAY, NOW, named)
    got = ask("messages", way="unanswered", limit=200, **{"from": NOW - 20 * DAY, "to": NOW})
    rows = grouped(got.get("rows", []))
    check(f"답 안 한 사람 {len(want)}명이 손으로 센 것과 같음", got["status"] == "ok" and len(want) > 10 and rows == want, {k: ([x[0] for x in want.get(k, [])], [x[0] for x in rows.get(k, [])]) for k in {*want, *rows} if want.get(k) != rows.get(k)} or list(want)[:3])
    check("답 안 한 사람의 회사", all(r["org"] == ORG.get(r["phone"]) for r in got["rows"]) and any(r["org"] for r in got["rows"]), [(r["name"], r["org"]) for r in got["rows"]][:8])
    came = sum(NOW - 20 * DAY <= at <= NOW and not out for _, at, out, _ in items)
    check("살펴본 개수는 받은 문자", got["seen"]["count"] == came, (got["seen"], came))

    day = NOW - 60 * DAY
    p = lambda n: f"010234500{n}"
    at = lambda hour, minute=0: day + hour * HOUR + minute * MIN
    word = lambda phone, when, text, kind=1: {"phone": phone, "text": text, "at": when, "type": kind}
    letter = [{"ct": "text/plain", "text": LONG}]
    talks = {
        "chat": [{"phone": p(83), "text": "네 돼요", "at": at(13), "type": 2}, {"phone": p(89), "text": "채팅으로 여쭤봐요", "at": at(16), "type": 1}],
        "ft": [{"phone": p(84), "at": at(13), "type": 2, "path": "/sdcard/x.pdf", "name": "x.pdf", "size": 10}],
    }
    chatting(talks)
    filled("fill", {
        "contacts": [{"name": "문서율 실장", "phones": ["010-2345-0061"]}, {"name": "해오름 사무실", "phones": ["031-234-0062"]}],
        "sms": [
            word(p(71), at(1), "시안 확인 부탁드려요"), word(p(71), at(2), "네 볼게요", 2), word(p(72), at(3), "견적 언제쯤 될까요?"),
            *[word(p(73), at(4, i), f"{i}번째 말씀이에요") for i in range(12)],
            word(p(74), at(4), "안녕하세요"), word(p(74), at(5), "자료 부탁드려요", 2), word(p(74), at(6), "네 보내 드릴게요"),
            word("15880000", at(6), "[Web발신]\n[한빛은행] 입금 10,000원"), word("15770000", at(6), "상담 신청이 접수됐어요"), word("0312340063", at(6), "문의 주신 건 안내예요"),
            word(p(75), at(6), "(광고) 연말 특가"), word(p(76), at(6), "[Web발신]\n예약 안내예요"),
            word("01077770077", at(7), "홈페이지 보고 연락드려요"), word("01023450061", at(7, 30), "검수 끝났을까요?"), word("0312340062", at(7, 40), "오늘 방문하세요?"),
            word(p(78), at(8), "통화 괜찮으세요?"), word(p(78), at(8, 20), "자료도 보냈어요"), word(p(79), at(8, 10), "전화 부탁드려요"),
            word(p(90), at(8, 30), "통화 되세요?"), word(p(90), at(9, 30), "통화하고 나서 드리는 말씀이에요"),
            word(p(81), at(11), "내일 뵐게요"), word(p(81), at(110), "네 내일 봬요", 2), word(p(82), at(12), "사진 부탁드려요"), word(p(83), at(12), "채팅 되세요?"), word(p(84), at(12), "파일 주세요"),
        ],
        "mms": [
            {"from": p(80), "to": [ME], "at": at(10, 30), "parts": letter}, {"out": True, "to": [p(82)], "at": at(13), "parts": [{"ct": "text/plain", "text": "사진이에요"}]},
            {"from": p(85), "to": [ME, p(86)], "at": at(14), "parts": [{"ct": "text/plain", "text": "다들 시간 되세요?"}]}, {"out": True, "to": [p(85), p(86)], "at": at(15), "parts": [{"ct": "text/plain", "text": "네 돼요"}]},
            {"from": p(87), "to": [ME, p(88)], "at": at(14, 20), "parts": [{"ct": "text/plain", "text": "장소는 어디로 할까요?"}]},
        ],
        "calls": [
            {"phone": p(72), "at": at(2), "sec": 60, "type": 1}, {"phone": p(78), "at": at(7), "sec": 30, "type": 1}, {"phone": p(78), "at": at(9), "sec": 65, "type": 2},
            {"phone": p(79), "at": at(9), "sec": 1, "type": 2}, {"phone": p(79), "at": at(9, 10), "sec": 0, "type": 3}, {"phone": p(90), "at": at(9), "sec": 80, "type": 1},
        ],
    }, 100)
    time.sleep(2)
    span = {"from": day, "to": day + 2 * DAY}
    got = ask("messages", way="unanswered", **span)
    rows = grouped(got.get("rows", []))
    want = {
        p(89): 1, p(87): 1, p(80): 1, p(90): 2, p(78): 2, p(79): 1, "0312340062": 1, "01023450061": 1, "01077770077": 1, p(74): 1, p(73): 10, p(72): 1,
    }
    check("답 안 한 사람만: 답함, 이어서 온 것, 먼저 보낸 것, 은행, 광고, 대표번호", {k: len(v) for k, v in rows.items()} == want, ({k: len(v) for k, v in rows.items()}, want))
    check("답한 뒤에 온 글만, 많아야 열 통", [x[1] for x in rows.get(p(74), [])] == ["네 보내 드릴게요"] and [x[1] for x in rows.get(p(73), [])] == [f"{i}번째 말씀이에요" for i in range(11, 1, -1)], (rows.get(p(74)), rows.get(p(73))))
    check("긴 문자가 안 잘림: 답 안 한 것", [x[1] for x in rows.get(p(80), [])] == [LONG], [len(x[1]) for x in rows.get(p(80), [])])
    check("마지막 문자 뒤에 통화한 사람만 called", {r["phone"]: r["called"] for r in got["rows"] if "called" in r} == {p(78): at(9)} and all("called" in r for r in got["rows"] if r["phone"] == p(78)), [(r["phone"], r.get("called")) for r in got["rows"] if "called" in r])
    names = {r["phone"]: r["name"] for r in got["rows"]}
    check("이름과 최근 차례", names[p(72)] is None and names["01077770077"] is None and names["01023450061"] == "문서율 실장" and names["0312340062"] == "해오름 사무실" and all(x["at"] >= y["at"] for x, y in zip(got["rows"], got["rows"][1:])) and got["people"] == [], names)
    few = ask("messages", way="unanswered", limit=3, **span)
    check("limit 은 사람 수", list(grouped(few["rows"])) == [p(89), p(87), p(80)], list(grouped(few["rows"])))
    one = ask("messages", way="unanswered", who=who("문서율"), **span)
    none = ask("messages", way="unanswered", who=who(phones=[p(71)]), **span)
    new = ask("messages", way="unanswered", who=who(phones=[p(72)]), **span)
    check("그 사람 것만", [(r["name"], r["person"]) for r in one["rows"]] == [("문서율 실장", one["people"][0]["id"])] and none["status"] == "none" and none["rows"] == [] and [(r["phone"], r["person"], r.get("by")) for r in new["rows"]] == [(p(72), None, "phone")], (one, none, new))
    allow("calls", False)
    time.sleep(0.5)
    chatting(talks)
    got = ask("messages", way="unanswered", **span)
    check("통화 기록 권한이 없으면 called 없음", len(grouped(got["rows"])) == len(want) and not any("called" in r for r in got["rows"]), (got["status"], list(grouped(got["rows"])), [r["phone"] for r in got["rows"] if "called" in r]))
    allow("calls")


def beside():
    noon = (NOW - 80 * DAY) // 1000 * 1000
    one, two = "01023450201", "01023450202"
    at = lambda minute: noon + minute * MIN
    photo = {"ct": "image/jpeg", "name": "photo.jpg", "bytes": base64.b64encode(jpeg(640, 480, (40, 120, 200))).decode()}
    word = lambda phone, minute, text, kind=1: {"phone": phone, "text": text, "at": at(minute), "type": kind}
    chatting({"chat": [word(one, 5, "채팅으로도 보내요"), {**word(one, 0, "라벨은 이걸로 해 주세요"), "at": at(0) + 2000}], "ft": [{"phone": one, "at": at(6), "type": 1, "path": "/sdcard/y.jpg", "name": "y.jpg", "size": 1234}]})
    filled("fill", {
        "contacts": [{"name": "차은별 팀장", "phones": ["010-2345-0201"], "org": "가온테크"}],
        "sms": [
            word(one, 0, "라벨은 이걸로 해 주세요"), word(one, 2, "뒷면도 곧 보내 드릴게요"), word(one, 10, "마지막이에요"), word(one, 11, "점심 드셨어요?"), word(one, -11, "안녕하세요"),
            word(one, 1, "네 볼게요", 2), word(two, 1, "저는 다른 사람이에요"),
        ],
        "mms": [
            {"from": one, "to": [ME], "at": at(-1), "parts": [photo]}, {"from": one, "to": [ME], "at": at(-3), "parts": [{"ct": "text/plain", "text": "앞면이에요"}, photo]},
            {"from": two, "to": [ME, one], "at": at(4), "parts": [{"ct": "text/plain", "text": "단체로 보내요"}]},
        ],
    }, 100)
    time.sleep(2)
    span = {"from": at(0) - 30_000, "to": at(0) + 30_000}
    want = [(at(10), "sms", "near", "마지막이에요", 0), (at(6), "chat", "near", "", 1), (at(5), "chat", "near", "채팅으로도 보내요", 0), (at(2), "sms", "near", "뒷면도 곧 보내 드릴게요", 0), (at(0), "sms", None, "라벨은 이걸로 해 주세요", 0), (at(-1), "mms", "near", "", 1), (at(-3), "mms", "near", "앞면이에요", 1)]
    seen = lambda got: [(r["at"], r["kind"], r.get("by"), r["text"], len(r["pictures"])) for r in got["rows"]]
    got = ask("messages", words=["라벨"], way="in", limit=1, **span)
    check("글 앞뒤 10분에 같은 사람이 보낸 사진과 글을 함께 줌", seen(got) == want, seen(got))
    check("함께 준 줄도 이름과 회사는 같음", {(r["name"], r["org"], r["phone"], r["person"], r["way"]) for r in got["rows"]} == {("차은별 팀장", "가온테크", one, None, "in")} and got["seen"]["count"] == 1, (got["rows"][:2], got["seen"]))
    alone = [r for r in got["rows"] if r["kind"] == "mms" and r["text"] == ""]
    opened = look({"what": "open", "ref": (alone or [{"pictures": [{"ref": "part:0"}]}])[0]["pictures"][0]["ref"]})
    check("글 없이 온 사진이 열림", opened["data"]["answers"][0].get("status") == "ok" and opened["files"], opened["data"]["answers"])
    named = ask("messages", who=who("차은별 팀장"), words=["라벨"], limit=5, **span)
    check("사람과 낱말로 물어도 같음", seen(named) == want and {r["person"] for r in named["rows"]} == {named["people"][0]["id"]}, (named["people"], seen(named)))
    sent = ask("messages", words=["볼게요"], **{"from": at(1), "to": at(1)})
    check("보낸 문자에는 보낸 것만 붙음", seen(sent) == [(at(1), "sms", None, "네 볼게요", 0)], seen(sent))
    left = ask("messages", way="unanswered", words=["라벨"], **{"from": at(-20), "to": at(20)})
    check("답 안 한 문자에는 안 붙임", left["rows"] and not any(r.get("by") == "near" for r in left["rows"]), seen(left))


def lost_threads():
    base = "/data/user_de/0/com.android.providers.telephony/databases/mmssms.db"
    waiters = {"way": "unanswered", "from": NOW - 30 * DAY, "to": NOW, "limit": 100}
    known = ask("messages", **waiters)
    close = [(r["kind"], r.get("by"), r["phone"]) for r in ask("messages", words=["계약 조건"], limit=2)["rows"]]
    said = shell(f"sqlite3 {base} \"UPDATE threads SET recipient_ids=''\"")
    if "not found" in said or "inaccessible" in said:
        info("sqlite3 가 없음", said)
        return
    time.sleep(1)
    info("대화 목록을 못 읽는 폰", (said, {k[-40:]: v[:60] for k, v in probe("threads").items()}))
    got = ask("messages", who=who("김휘균"), limit=3)
    mine = [r for r in got["rows"] if r["person"] == got["people"][0]["id"]]
    check("대화 목록이 비어도 사진 문자까지 찾음", mine and mine[0]["text"].startswith("견적 드려요") and got["people"][0]["last"] == (NOW - 7 * MIN) // 1000 * 1000, (got["people"][:1], [r["text"][:12] for r in mine]))
    got = ask("messages", who=who("최예린"), limit=3)
    check("대화 목록이 비어도 여러 조각 문자", got["rows"] and got["rows"][0]["text"].startswith("첫째 조각"), [r["text"][:12] for r in got["rows"]])
    group = [r for r in ask("messages", who=who("정민서"), limit=5)["rows"] if r["others"] == 2]
    check("대화 목록이 비어도 단체 문자", len(group) == 1, group)
    got = [(r["kind"], r.get("by"), r["phone"]) for r in ask("messages", words=["계약 조건"], limit=2)["rows"]]
    check("대화 목록이 비어도 이어 보낸 사진 문자를 함께", got == close == [("mms", "near", PHONE["김휘균 대리"]), ("mms", None, PHONE["박소율 실장"]), ("sms", None, PHONE["김휘균 대리"])], (close, got))
    got = ask("messages", **waiters)
    check("대화 목록이 비어도 답 안 한 사람이 그대로", len(grouped(known["rows"])) == 100 and any(r["kind"] == "mms" for r in known["rows"]) and got["rows"] == known["rows"], (len(grouped(known["rows"])), len(known["rows"]), len(got["rows"]), [r["phone"] for r in got["rows"] if r not in known["rows"]][:5]))


def crowded(at):
    family, first, second = "김이박최정강조윤장임한오서신권황안송류홍", "민서지하도예준소수현유가은태윤재승우나라채원", "준서연우진현아율호빈영희석훈린경미선주은"
    return family[at % len(family)] + first[at // 7 % len(first)] + second[at // 3 % len(second)] + (" 과장" if at % 9 == 0 else "")


def speed():
    made = filled("crowd", {"people": 5000, "letters": 30000, "photos": 1000, "chats": 8000, "now": NOW}, 900)
    info("5,000명 3만 통에 채팅 8천 통 넣기", made)
    info("문자가 있는 곳", probe("threads"))
    time.sleep(5)
    quick("5,000명 3만 통에서도")
    got = ask("messages", who=who("김휘균"), limit=5)
    check("많아도 바로 그 사람", got["people"][0]["name"] == "김휘균 대리" and any(r["person"] == got["people"][0]["id"] for r in got["rows"]), [(p["name"], p["score"]) for p in got["people"]])
    got = ask("contacts", who=who("김 과장"))["people"]
    check("김 과장이 스물여덟이어도 가장 최근에 연락한 사람부터", [p["name"] for p in got] == [crowded(at) for at in range(0, 1080, 180)] and all(p["score"] == 0.96 for p in got), ([(p["name"], p["score"], p["last"]) for p in got], [crowded(at) for at in range(0, 1080, 180)]))


JOBS = {
    "답 안 한 사람": [{"what": "messages", "way": "unanswered", "from": NOW - 30 * DAY, "to": NOW, "limit": 20}],
    "사람 문자": [{"what": "messages", "who": who("김휘균"), "limit": 5}], "방금 온 문자": [{"what": "messages", "limit": 1, "way": "in"}],
    "낱말": [{"what": "messages", "words": ["은행"], "limit": 20}], "없는 낱말": [{"what": "messages", "words": ["절대없는말"], "limit": 20}],
    "흔한 낱말 이백 통": [{"what": "messages", "words": ["확인"], "limit": 200}], "사람과 낱말": [{"what": "messages", "who": who("김휘균"), "words": ["견적"], "limit": 20}],
    "연락처": [{"what": "contacts", "who": who("박소율 실장")}], "연락처에 없는 이름": [{"what": "messages", "who": who("새벽택배"), "limit": 20}],
    "사람과 글을 함께": [{"what": "messages", "who": who("은행"), "limit": 20}], "성과 직함": [{"what": "messages", "who": who("이 대리"), "limit": 5}],
    "흔한 성과 직함": [{"what": "messages", "who": who("김 과장"), "limit": 5}], "성만 같은 사람이 많을 때": [{"what": "messages", "who": who("김 교수님"), "limit": 5}],
    "비슷한 이름": [{"what": "contacts", "who": who("김히균")}],
    "넷을 한꺼번에": [{"what": "messages", "who": who("김휘균"), "limit": 5}, {"what": "calls", "who": who("김휘균"), "limit": 5}, {"what": "recordings", "who": who("김휘균"), "limit": 1}, {"what": "contacts", "who": who("김휘균")}],
}


def quick(name):
    took = {}
    for label, asks in JOBS.items():
        times = []
        for _ in range(4):
            got = look(*asks)
            times.append(got["log"].get("ms", 99999))
        took[label] = times
    info("걸린 시간 " + name, took)
    check(f"{name} 1초 안", all(sorted(t)[1] < 1000 for t in took.values()), {k: sorted(t)[1] for k, t in took.items()})


def safely(name, work, *args):
    try:
        return work(*args)
    except Exception:
        check(name, False, traceback.format_exc()[-1500:])


def filled(method, data, wait):
    shell(f"appops set {APP} READ_RESTRICTED_MESSAGES allow")
    made = probe(method, data, wait)
    said = shell(f"appops set {APP} READ_RESTRICTED_MESSAGES default; appops get {APP} READ_RESTRICTED_MESSAGES")
    info("문자 넣기를 마치고 되돌림", said)
    return made


def prepare():
    ready()
    probe("chat", {"mode": "ok"})
    texts, pack = small()
    tapes, calls, shots, papers = media()
    calls += [{"phone": PHONE[PEOPLE[i % 40][0]], "at": NOW - 6 * HOUR - i * 173 * MIN, "sec": 0 if i % 5 in (3, 4) else 20 + i, "type": [1, 2, 1, 3, 5][i % 5], "name": PEOPLE[i % 40][0]} for i in range(55)]
    made = filled("fill", {"contacts": [{"name": n, "phones": [p], **more} for n, p, more in PEOPLE + STUCK], "sms": texts, "calls": calls, **pack}, 300)
    info("넣기", made)
    info("앱이 볼 수 있는 것", {k[-40:]: v[:24] for k, v in probe("threads").items()})
    time.sleep(3)
    return texts, pack, tapes, calls, shots, papers


def over():
    info("앱 오류", shell("logcat -d | grep -E 'FATAL|ANR in|HonestVoice' | tail -20"))
    finish()


if __name__ == "__main__":
    texts, pack, tapes, calls, shots, papers = prepare()
    safely("읽기", reading, texts, pack)
    safely("고르기", picking, texts)
    safely("사람", people, texts)
    safely("통화", talking, tapes, calls)
    safely("성과 직함", called, tapes)
    safely("곳", places, texts)
    safely("사진과 파일", pictures, shots, papers)
    safely("이상한 곳", strange, texts)
    safely("권한", denied)
    safely("알림", notice)
    safely("답 안 한 사람", waiting, texts, pack)
    safely("이어 보낸 문자", beside)
    over()
