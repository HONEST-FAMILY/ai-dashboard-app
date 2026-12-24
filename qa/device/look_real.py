import base64, hashlib, io, struct
from PIL import Image
import look as L
from chat import *

letters, pack, tapes, calls, shots, papers = L.prepare()
NOW, MIN, HOUR, DAY = L.NOW, L.MIN, L.HOUR, L.DAY
PAPER = "/sdcard/Download/KakaoTalk/가온테크 견적서 최종.pdf"
SHOT = "/sdcard/DCIM/Camera/20261224_111500.jpg"
PICTURE = base64.b64decode(pack["mms"][0]["parts"][2]["bytes"])
SOUND = open(HERE + "/look/call.m4a", "rb").read()
TALK = SOUND + struct.pack(">I4s", 12_000_000, b"free") + bytes(i * 7 & 255 for i in range(256)) * 46_875
TALK = TALK[: len(SOUND) + 12_000_000]
MINE = {"phone": L.PHONE["정민수"], "at": NOW - 90 * MIN, "sec": 612, "type": 1, "name": "정민수"}
ROW = [
    {"phone": L.PHONE["서다은"], "text": "대표님", "at": NOW - 2 * HOUR, "type": 1},
    {"phone": L.PHONE["서다은"], "text": "내일 2시 회의요  ㅎㅎ", "at": NOW - 2 * HOUR + 4000, "type": 1},
    {"phone": L.PHONE["서다은"], "text": "장소는 성수 사무실 3층이에요\n주차는 뒤쪽이요 (2시간 무료)", "at": NOW - 2 * HOUR + 9000, "type": 1},
]
CAME = "안녕하세요 정직한가족 대표님, 지난번에 말씀하신 홈페이지 첫 화면 사진은 이번 주 안에 새로 찍어서 보내 드리겠습니다. 그리고 문의하기 단추 색은 파란색보다 초록색이 나을 것 같아요. 견적은 부가세를 빼고 이백만 원 안쪽이면 바로 진행하겠습니다. 편하실 때 전화 주세요. 고맙습니다!"
BANK = {"what": "messages", "who": L.who("은행"), "words": ["은행"], "way": "in", "from": NOW - 4 * DAY, "to": NOW - 3 * DAY, "limit": 20}
ALL = "contacts,messages,calls,recordings,photos,files"


def put(where, raw, at):
    path = OUT + "put.bin"
    open(path, "wb").write(raw)
    adb("push", path, "/data/local/tmp/one", timeout=120)
    shell(f"cat /data/local/tmp/one > '{where}'; touch -d @{at // 1000} '{where}'")
    os.remove(path)


def placed():
    exif = Image.Exif()
    exif[0x8825] = {1: "N", 2: (37.0, 33.0, 12.0), 3: "E", 4: (127.0, 2.0, 30.0)}
    raw = io.BytesIO()
    Image.new("RGB", (1600, 1200), (40, 120, 90)).save(raw, "JPEG", quality=85, exif=exif)
    return raw.getvalue()


PLACED = placed()
put("/sdcard/DCIM/Camera/20261223_090000.jpg", PLACED, NOW - 30 * HOUR)
TAPE = f"통화 녹음 정민수_{L.stamp(MINE['at'] + 4000)}.m4a"
put(f"/sdcard/Recordings/Call/{TAPE}", TALK, MINE["at"] + MINE["sec"] * 1000)
shell("content call --uri content://media/ --method scan_volume --arg external_primary", 120)
info("더 넣기", L.filled("fill", {"sms": ROW, "calls": [MINE]}, 120))
begin()


def sha(raw):
    return hashlib.sha256(raw).hexdigest()[:16]


def looking(kind, *asks):
    return {"kind": kind, "looks": [[{"id": f"q{nth}{at}", **one} for at, one in enumerate(some)] for nth, some in enumerate(asks)]}


def told(name, sound, kind, *asks):
    t = Chat(name, looking(kind, *asks))
    t.call()
    t.say(sound)
    return t


def founds(since):
    return log("found", since)


def answers(since):
    return [one for got in founds(since) for one in got["answers"]]


def attached(got, key):
    return open(OUT + f"up/found_{got['id']}_{key}", "rb").read() if key in got["shas"] else b""


def ups(since):
    return [u for u in log("files", since)]


def looked(since):
    return [r["detail"] for r in rows(since) if r["event"] == "look"]


def opened(seconds=8):
    until(lambda: card().get("title"), seconds, 0.4)
    return card()


def bank_letters():
    clerk = L.PHONE["한빛은행 성수 최유리 계장"]
    return sorted(x["text"] for x in letters if BANK["from"] <= x["at"] <= BANK["to"] and x["type"] == 1 and ("은행" in x["text"] or x["phone"] in (clerk, L.NOTICES["은행"]["phone"])))


def leaks(words):
    seen = " ".join(texts())
    return [w for w in words if w in seen]


def shown_in_notices(words):
    return [(r, w) for r in notices() if r["id"] != "2930" for w in words if w in r["title"] + r["text"]]


SECRET = ("입금", "132,000", "한빛은행", "최유리", "가온테크", "김휘균", "0102345", "정민수")


@scene
def every_letter():
    t = told("r1_all", "today", "read_found", [
        {"what": "messages", "way": "any", "limit": 200, "from": NOW - 3 * HOUR}, {"what": "messages", "way": "any", "limit": 200, "to": NOW - 3 * HOUR}, {"what": "messages", "way": "any", "limit": 200, "to": NOW - 5 * DAY}])
    t.end()
    sent, got = t.turns(), founds(t.since)
    found = list({r["ref"]: r for one in answers(t.since) for r in one["rows"]}.values())
    bad = L.same_texts(found, letters + ROW, pack)
    check("볼 수 있는 것 여섯 가지를 보냄", sent and sent[0]["phone"] == ALL and sent[0]["locked"] == "0", sent)
    check(f"말로 물으면 폰에 든 문자 {len(letters) + len(ROW)}통이 한 글자도 안 바뀌고 감", len(got) == 1 and got[0]["right"] and not bad, [bad[:3], [(a["status"], len(a["rows"])) for a in answers(t.since)], got and got[0]["size"]])
    check("찾은 뒤의 답을 이어서 말함", "say_found" in t.said and "looking" not in t.said, t.heard)
    info("찾아 보내는 데 걸린 시간", [(g["waited"], g["size"]) for g in got])


@scene
def bank():
    t = told("r2_bank", "today", "read_found", [BANK])
    t.wait("answering")
    open_card()
    shown = opened()
    shot("r2_bank")
    t.end()
    one = (answers(t.since) or [{"rows": []}])[0]
    first = (one["rows"] or [{"text": None}])[0]["text"]
    check("은행에서 온 문자를 온 그대로 찾아 보냄", sorted(r["text"] for r in one["rows"]) == bank_letters() and len(one["rows"]) > 1, [len(one["rows"]), len(bank_letters()), [r["text"][:20] for r in one["rows"]]])
    check("그 문자가 줄바꿈까지 그대로 카드에 보임", first and shown.get("detail") == first and shown.get("title") == f"{len(one['rows'])}통 찾았어요.", [shown, first])
    check("답을 소리로 말함", "say_found" in t.said, t.heard)
    check("알림에는 내용을 안 적음", not shown_in_notices(SECRET), notices())
    row = looked(t.since)
    check("듣기 기록에는 개수만 남음", len(row) == 1 and row[0]["what"] == "messages" and row[0]["rows"] == len(one["rows"]) and row[0]["status"] == "ok" and not any(w in str(row) for w in SECRET), row)


@scene
def kinds_of_letters():
    t = told("r3_kinds", "today", "read_found", [
        {"what": "messages", "who": L.who("박소율 실장"), "limit": 1}, {"what": "messages", "who": L.who("최예린 팀장"), "limit": 1, "from": NOW - HOUR},
        {"what": "messages", "who": L.who("서다은"), "limit": 5, "from": NOW - 3 * HOUR}, {"what": "messages", "who": L.who("김휘균"), "limit": 1},
        {"what": "contacts", "who": L.who("이도현 대표님")}], [{"what": "open", "ref": "@picture"}])
    t.end()
    got, all_ = founds(t.since), answers(t.since)
    mine = [[r for r in one.get("rows", []) if r["person"] == (one["people"] or [{"id": 0}])[0]["id"]] for one in all_[:4]] + [[]] * 4
    check("긴 문자(3,000자 넘는 것)가 끝까지 그대로 감", len(L.LONG) > 3000 and [r["text"] for r in mine[0]] == [L.LONG] and not mine[0][0]["cut"], [len(L.LONG), [len(r["text"]) for r in mine[0]]])
    check("여러 조각으로 온 문자가 차례대로 이어져 감", [r["text"] for r in mine[1]] == ["첫째 조각\n둘째 조각\n셋째 조각"], mine[1])
    check("잇달아 온 문자 세 통이 하나씩 그대로 감", [r["text"] for r in mine[2]] == [x["text"] for x in reversed(ROW)], mine[2])
    check("사진이 붙은 문자의 제목과 글이 그대로 감", [r["text"] for r in mine[3]] == ["견적 드려요\n견적서 사진이에요\n합계 4,400,000원"] and len(mine[3][0]["pictures"]) == 1, mine[3])
    person = ((all_[4].get("people") if len(all_) > 4 else None) or [{}])[0]
    check("연락처의 이름, 번호, 회사가 저장된 그대로 감", (person.get("name"), person.get("phones"), person.get("org")) == ("이도현 대표님", [L.PHONE["이도현 대표님"]], "(주)새벽유통"), person)
    raw = attached(got[1], "file_q10") if len(got) > 1 else b""
    image = Image.open(io.BytesIO(raw)).convert("RGB") if raw else Image.new("RGB", (1, 1))
    red, plain = image.getpixel((min(20, image.width - 1), min(20, image.height - 1))), image.getpixel((image.width - 1, image.height - 1))
    check("문자에 붙은 사진도 함께 감", len(got) == 2 and [x[0] for x in got[1]["attached"]] == ["file_q10"] and image.size == (640, 480) and red[0] > 180 and red[1] < 70 and abs(plain[0] - 200) < 12 and abs(plain[1] - 120) < 12, [got[1:] and got[1]["attached"], image.size, red, plain])
    check("두 번 찾고도 답은 한 번만 말함", len(t.times("say_found")) == 1, t.heard)


@scene
def just_came():
    since = int(shell("date +%s%3N"))
    said = adb("emu", "sms", "send", L.PHONE["안도윤"], CAME)
    time.sleep(8)
    t = told("r4_came", "today", "read_found", [{"what": "messages", "way": "in", "limit": 1}])
    t.wait("answering")
    open_card()
    shown = opened()
    shot("r4_came")
    t.end()
    one = (answers(t.since) or [{"rows": []}])[0]
    row = (one["rows"] or [{}])[0]
    check("방금 여러 조각으로 나뉘어 들어온 긴 문자도 그대로 찾아 보냄", row.get("text") == CAME and row.get("name") == "안도윤" and row.get("at", 0) >= since - 5000, [said, row, len(CAME)])
    check("카드에도 그대로 보임", shown.get("detail") == CAME, shown)


@scene
def call_and_files():
    t = told("r5_send", "order", "with_found", [
        {"what": "recordings", "who": L.who("정민수"), "limit": 1}, {"what": "calls", "who": L.who("정민수"), "limit": 1}], [
        {"what": "photos", "album": "camera", "words": ["20261224_111500"], "limit": 1}, {"what": "files", "words": ["견적서"], "limit": 1}, {"what": "messages", "who": L.who("김휘균"), "limit": 1}])
    t.end()
    until(lambda: len(ups(t.since)) >= 4, 60, 0.7)
    all_ = answers(t.since)
    tape, talk, photo, paper, _ = all_ if len(all_) == 5 else [{"rows": []}] * 5
    row = (tape["rows"] or [{}])[0]
    check("통화와 그 통화의 녹음을 찾음", row.get("at") == MINE["at"] and row.get("file") == TAPE and row.get("phone") == MINE["phone"] and row.get("size") == len(TALK) and [(r["at"], r["sec"], r["way"], (r["recording"] or {}).get("ref")) for r in talk["rows"][:1]] == [(MINE["at"], MINE["sec"], "in", row.get("ref"))], [row, talk["rows"][:1]])
    check("찍은 사진과 받은 견적서를 찾음", [r["name"] for r in photo["rows"]] == [SHOT.split("/")[-1]] and [r["name"] for r in paper["rows"]] == [PAPER.split("/")[-1]], [photo["rows"], paper["rows"]])
    got = {u["ref"].split(":")[0]: u for u in ups(t.since)}
    want = {"rec": (TAPE, TALK), "img": (SHOT.split("/")[-1], shots[SHOT][0]), "file": (PAPER.split("/")[-1], papers[PAPER]), "part": (None, PICTURE)}
    wrong = [(k, len(raw), got.get(k)) for k, (name, raw) in want.items() if not got.get(k) or got[k]["bytes"] != len(raw) or got[k]["sha"] != sha(raw) or (name and got[k]["name"] != name)]
    made = server()["orders"][-1]["id"]
    check("녹음, 사진, 견적서, 문자에 붙은 사진이 바이트까지 그대로 이슈에 올라감", not wrong and {u["id"] for u in got.values()} == {made} and len(ups(t.since)) == 4, wrong or ups(t.since))
    check("올리는 것을 기다리지 않고 이슈를 시작함", "said" in t.said and t.posts(f"/orders/{made}/start"), [t.heard, t.posts()])
    check("못 올렸다는 알림은 없음", not notice(2937), notices())


@scene
def photo_with_place():
    t = told("r5_place", "order", "with_found", [{"what": "photos", "words": ["20261223_090000"], "limit": 1}])
    t.end()
    until(lambda: ups(t.since), 40, 0.7)
    got = (ups(t.since) or [{}])[0]
    check("찍은 곳이 적힌 사진도 올라감", got.get("name") == "20261223_090000.jpg" and got.get("bytes") == len(PLACED), got)
    info("찍은 곳이 적힌 사진이 원본과 같은지", got.get("sha") == sha(PLACED))


@scene
def paper_opened():
    t = told("r6_paper", "today", "found", [{"what": "files", "words": ["견적서"], "ext": ["pdf"], "limit": 3}], [{"what": "open", "ref": "@first"}], [{"what": "photos", "album": "camera", "words": ["20261224_111500"], "limit": 1}], [{"what": "open", "ref": "@first"}])
    t.end()
    got = founds(t.since)
    raw = attached(got[1], "file_q10") if len(got) > 1 else b""
    one = got[1]["answers"][0] if len(got) > 1 else {}
    check("받은 PDF 를 열어 달라면 그대로 보냄", raw == papers[PAPER] and one.get("mime") == "application/pdf" and one.get("name") == PAPER.split("/")[-1], [one, len(raw)])
    raw = attached(got[3], "file_q30") if len(got) > 3 else b""
    size = Image.open(io.BytesIO(raw)).size if raw else None
    check("사진은 바로 세우고 줄여서 보냄", size == (1200, 1600), [size, len(raw)])
    check("네 번 이어서 찾고 답함", len(got) == 4 and "say_found" in t.said, [len(got), t.heard])


@scene
def locked_talk():
    lock()
    t = told("r7_locked", "today", "read_found", [BANK])
    t.wait("answering")
    time.sleep(0.5)
    open_card()
    shown, seen = card(), leaks(SECRET)
    shot("r7_locked")
    t.end()
    sent, got = t.turns(), founds(t.since)
    one = (answers(t.since) or [{"rows": []}])[0]
    check("잠긴 채로 물어도 똑같이 찾아 보냄", got and got[0]["locked"] == 1 and sent[0]["locked"] == "1" and sent[0]["phone"] == ALL and sorted(r["text"] for r in one["rows"]) == bank_letters(), [sent, [r["text"][:20] for r in one["rows"]]])
    check("잠긴 채로도 소리로 말함", "say_found" in t.said, t.heard)
    check("잠긴 카드와 알림에는 내용이 안 보임", shown.get("title") == "잠금을 풀면 보여요" and not seen and not shown_in_notices(SECRET), [shown, seen, notices()])
    open_card(server()["turns"][-1]["id"])
    card()
    press("first", True)
    time.sleep(1.5)
    enter_pin()
    shown = opened()
    check("잠금을 풀면 찾은 문자가 그대로 보임", one["rows"] and shown.get("detail") == one["rows"][0]["text"], shown)
    dark()
    t = told("r8_locked_send", "order", "with_found", [{"what": "recordings", "who": L.who("정민수"), "limit": 1}], [{"what": "photos", "album": "camera", "words": ["20261224_111500"], "limit": 1}])
    t.end()
    until(lambda: len(ups(t.since)) >= 2, 60, 0.7)
    got = {u["ref"].split(":")[0]: (u["bytes"], u["sha"]) for u in ups(t.since)}
    check("잠긴 채로 시켜도 녹음과 사진이 바이트까지 그대로 올라감", locked() and got == {"rec": (len(TALK), sha(TALK)), "img": (len(shots[SHOT][0]), sha(shots[SHOT][0]))}, [locked(), got])
    no_lock()


@scene
def still_waiting():
    mate, at = L.PHONE["서다은"], NOW - HOUR
    more = {"phone": mate, "at": at, "sec": 65, "type": 2, "name": "서다은"}
    if not until(lambda: any(r["at"] == at for r in L.ask("calls", who=L.who("서다은"), limit=3)["rows"]), 1):
        L.filled("fill", {"calls": [more]}, 60)
    L.chatting({"chat": pack["chat"]})
    items = [(x["phone"], x["at"], x["type"] == 2, x["text"]) for x in letters + ROW] + [(c["phone"], c["at"], c["type"] == 2, c["text"]) for c in pack["chat"][:2]]
    for m in pack["mms"]:
        if m.get("kind") != 130:
            body = "\n".join(x["text"].strip("\n") for x in m["parts"] if x["ct"] == "text/plain")
            items += [(phone, m["at"] // 1000 * 1000, bool(m.get("out")), (m["sub"] + "\n" if m.get("sub") else "") + body) for phone in (m["to"] if m.get("out") else [m["from"]])]
    since = NOW - 4 * DAY
    want = L.owed(items, since, NOW, set(L.PHONE.values()))
    last = {phone: max(x[0] for x in rows_) for phone, rows_ in want.items()}
    talked = {phone: max([c["at"] for c in calls + [MINE, more] if c["phone"] == phone and c["sec"] > 1 and c["at"] > last[phone]] or [0]) for phone in want}
    t = told("r11_waiting", "today", "read_found", [{"what": "messages", "way": "unanswered", "from": since, "to": NOW, "limit": 50}])
    t.end()
    one = (answers(t.since) or [{"rows": []}])[0]
    got = L.grouped(one["rows"])
    check(f"답 안 한 사람 {len(want)}명의 문자만 온 그대로 찾아 보냄", got == want and mate in want and len(want) > 3, {k: ([x[0] for x in want.get(k, [])], [x[0] for x in got.get(k, [])]) for k in {*want, *got} if want.get(k) != got.get(k)} or list(want)[:4])
    check("문자를 받은 뒤에 통화한 사람에게는 통화한 때를 붙임", {r["phone"]: r["called"] for r in one["rows"] if "called" in r} == {k: v for k, v in talked.items() if v} and talked.get(mate) == at, [{r["phone"]: r["called"] for r in one["rows"] if "called" in r}, talked])
    check("그 사람 회사도 함께 감", any(r["org"] for r in one["rows"]) and all(r["org"] == L.ORG.get(r["phone"]) for r in one["rows"]), [(r["name"], r["org"]) for r in one["rows"]][:6])
    check("답을 소리로 말함: 답 안 한 사람", "say_found" in t.said, t.heard)


def hung_up(name):
    call = {"phone": L.PHONE[name], "at": int(time.time() * 1000) - 45_000, "sec": 40, "type": 2, "name": name}
    info("방금 끊은 통화", L.filled("fill", {"calls": [call]}, 60))
    return call, f"/sdcard/Recordings/Call/통화 녹음 {name}_{L.stamp(call['at'] + 2000)}.m4a"


@scene
def tape_in_the_making():
    call, _ = hung_up("강채원")
    t = told("r12_writing", "today", "found", [{"what": "recordings", "who": L.who("강채원"), "limit": 1}])
    t.end()
    got, one = founds(t.since), (answers(t.since) or [{}])[0]
    check("방금 끊은 통화의 녹음이 아직 없으면 3.5초 기다려 보고 만들어지는 중이라고 보냄", one.get("why") == "writing" and one["call"]["at"] == call["at"] and not one["rows"] and 3300 <= got[0]["waited"] <= 6000, [got and got[0]["waited"], one])
    check("기다린 뒤에도 답을 말함", "say_found" in t.said, t.heard)
    call, where = hung_up("조은별")
    put("/sdcard/Recordings/tape.tmp", SOUND, NOW)
    t = Chat("r13_made", looking("with_found", [{"what": "recordings", "who": L.who("조은별"), "limit": 1}]))
    came = {}

    def make():
        if until(lambda: log("handed", t.since), 60, 0.05):
            came["asked"] = time.time()
            time.sleep(0.7)
            shell(f"cat /sdcard/Recordings/tape.tmp > '{where}'; content call --uri content://media/ --method scan_file --arg '{where.replace('/sdcard', '/storage/emulated/0')}'")
            came["made"] = time.time()

    maker = threading.Thread(target=make, daemon=True)
    maker.start()
    t.call()
    t.say("order")
    t.end()
    maker.join(60)
    until(lambda: ups(t.since), 40, 0.7)
    got, one = founds(t.since), (answers(t.since) or [{"rows": []}])[0]
    row, sent = (one["rows"] or [{}])[0], (ups(t.since) or [{}])[0]
    info("녹음이 생기기까지, 찾아 보내기까지", [round(came.get("made", 0) - came.get("asked", 0), 2), got and got[0]["waited"]])
    check("찾는 사이에 다 만들어진 녹음을 기다렸다가 줌", row.get("at") == call["at"] and row.get("file") == where.split("/")[-1] and row.get("name") == "조은별" and one.get("why") is None and 900 <= got[0]["waited"] <= 4500, [got and got[0]["waited"], came, one])
    check("그 녹음이 바이트까지 그대로 이슈에 올라감", sent.get("ref") == row.get("ref") and sent.get("sha") == sha(SOUND) and sent.get("bytes") == len(SOUND), sent)


@scene
def without_letters():
    shell(f"pm revoke {APP} android.permission.READ_SMS")
    time.sleep(2)
    shell(f"am start -n {APP}/.MainActivity")
    again = until(lambda: phase() == "waiting", 45, 0.5)
    home()
    info("문자 권한을 뺀 뒤 다시 듣기까지", [again, calm(30)])
    t = told("r9_denied", "today", "no_sms", [BANK, {"what": "calls", "who": L.who("정민수"), "limit": 1}])
    t.end()
    sent, all_ = t.turns(), answers(t.since)
    check("문자 권한이 없으면 문자만 못 본다고 보내고 나머지는 찾음", sent and sent[0]["phone"] == ALL.replace("messages,", "") and [a["status"] for a in all_] == ["denied", "ok"] and not all_[0]["rows"], [sent, [(a["status"], len(a["rows"])) for a in all_]])
    turn = server()["turns"][-1]["id"]
    open_card(turn)
    shown = card()
    shot("r9_denied")
    press("need_first", True)
    allow = until(lambda: next((n for n in nodes() if n.get("resource-id", "").endswith("permission_allow_button")), None), 12, 0.5)
    shot("r9_window")
    check("카드의 단추를 누르면 문자를 허용하는 창이 바로 뜸", shown.get("need_first") == "문자 허용하기" and allow, [shown, texts()[:6]])
    tap(allow)
    time.sleep(2.5)
    open_card(turn)
    shown = card()
    check("허용하면 그 단추가 없어짐", "need_first" not in shown and shown.get("title"), shown)
    back()
    home()
    t = told("r10_allowed", "today", "read_found", [BANK])
    t.end()
    one = (answers(t.since) or [{"rows": []}])[0]
    check("허용한 뒤 다시 물으면 바로 찾아 줌", t.turns() and t.turns()[0]["phone"] == ALL and sorted(r["text"] for r in one["rows"]) == bank_letters() and "say_found" in t.said, [t.turns(), one.get("status"), t.heard])
    shell(f"pm grant {APP} android.permission.READ_SMS")


errors()
finish()
