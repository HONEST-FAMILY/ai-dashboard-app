import hashlib
from chat import *

begin()
adb("root")
time.sleep(2)
boot_wait()
NAME = '통화 녹음 박서준 "과장".m4a'
info("시험용 찾기", shell(f"run-as {APP} sh -c 'mkdir -p files; echo {{}} > files/qa-look.json; cat files/qa-look.json'"))


def sha(size):
    lap = bytes((i * 31 + 7) & 255 for i in range(256))
    return hashlib.sha256((lap * (size // 256 + 1))[:size]).hexdigest()[:16]


def ups(since, code=None):
    return [u for u in log("files", since) if code is None or u["code"] == code]


def sends(since):
    return [r["detail"] for r in rows(since) if r["event"] == "send"]


def pss():
    return int((re.search(r"TOTAL PSS:\s+(\d+)", memory()) or [0, "0"])[1])


def went(part, since):
    return [line for line in shell(f"logcat -d -v epoch -T {since} -s ActivityTaskManager:I | grep START").split("\n") if part in line]


def wipe():
    shell("service call notification 1")


def order(name, kind, **more):
    t = Chat(name, kind, **more)
    t.call()
    t.say("order")
    t.end()
    return t


@scene
def sent_at_once():
    t = order("f1_both", "with_both")
    until(lambda: len(ups(t.since)) >= 2, 30, 0.5)
    got = {u["ref"]: u for u in ups(t.since)}
    made = server()["orders"][-1]["id"]
    call_, photo = got.get("rec:456", {}), got.get("img:99", {})
    check("이슈에 붙일 통화 녹음과 사진을 바로 올림", len(ups(t.since)) == 2 and {u["id"] for u in got.values()} == {made}, ups(t.since))
    check("원본이 한 글자도 안 바뀌고 올라감", call_.get("bytes") == 3_000_000 and call_.get("sha") == sha(3_000_000) and photo.get("bytes") == 400_000 and photo.get("sha") == sha(400_000), got)
    check("이름과 종류도 함께 보냄", call_.get("name") == NAME and call_.get("mime") == "audio/mp4" and photo.get("mime") == "image/jpeg" and call_.get("key") != photo.get("key"), got)
    check("올리는 것을 기다리지 않고 이슈를 시작함", t.posts(f"/orders/{made}/start") and "said" in t.said, t.posts())
    until(lambda: len(sends(t.since)) >= 2, 10, 1)
    row = {r["what"]: r for r in sends(t.since)}
    check("듣기 기록에 크기와 결과만 남음", row.get("recording", {}).get("code") == 200 and row["recording"]["size"] == 3_000_000 and row["recording"]["tries"] == 1 and row.get("photo", {}).get("code") == 200 and "박서준" not in str(row), row)
    check("잘 올라가면 알림은 없음", not notice(2937), notices())


@scene
def killed():
    t = order("f2_killed", "with_call", files=["slow"])
    time.sleep(3)
    shell(f"am force-stop {APP}")
    time.sleep(6)
    cut = ups(t.since)
    shell(f"am start -n {APP}/.MainActivity")
    again = until(lambda: ups(t.since, 200), 150, 1)
    check("올리는 중에 앱을 강제로 꺼도 다시 켜면 처음부터 다시 올림", (not cut or not cut[0]["whole"]) and again and again[0]["sha"] == sha(3_000_000), [cut, again])
    time.sleep(3)
    before = len(ups(t.since))
    open_card(server()["turns"][-1]["id"])
    time.sleep(6)
    check("그 답을 다시 열어도 또 올리지 않음", len(ups(t.since)) == before, ups(t.since))
    back()
    home()


@scene
def airplane():
    t = order("f3_airplane", "with_call", files=[503])
    first = until(lambda: ups(t.since, 503), 25, 0.5)
    shell("cmd connectivity airplane-mode enable")
    time.sleep(45)
    quiet = len([u for u in ups(t.since) if u.get("key")])
    shell("cmd connectivity airplane-mode disable")
    again = until(lambda: ups(t.since, 200), 150, 1)
    check("서버가 잠깐 안 되면 조금 뒤 다시 올림", first and again and first[0]["key"] == again[0]["key"] and again[0]["sha"] == sha(3_000_000), [first, again])
    check("비행기 모드인 동안은 기다렸다가 풀리면 올림", quiet == 1, quiet)
    until(lambda: sends(t.since), 10, 1)
    row = sends(t.since)
    check("몇 번 만에 됐는지 기록에 남음", row and row[-1]["code"] == 200 and row[-1]["tries"] >= 2, row)


@scene
def line_cut():
    t = order("f4_cut", "with_call", files=["cut"])
    again = until(lambda: ups(t.since, 200), 120, 1)
    check("올리다 끊기면 같은 번호로 처음부터 다시 올림", ups(t.since, "cut") and again and again[0]["sha"] == sha(3_000_000), ups(t.since))


@scene
def dropped_issue():
    t = order("f5_gone", "with_call", files=[410])
    until(lambda: ups(t.since), 25, 0.5)
    time.sleep(40)
    row = sends(t.since)
    check("취소되거나 지워진 이슈면 조용히 그만둠", len(ups(t.since)) == 1 and not notice(2937) and row and row[-1]["code"] == 410, [ups(t.since), notices(), row])


@scene
def restored():
    t = order("f5_cancelled", "with_call", files=[410])
    gone = until(lambda: sends(t.since) and ups(t.since), 25, 0.5) or []
    again = order("f5_back", "back_call")
    sent = until(lambda: ups(again.since, 200), 30, 0.5) or []
    turn = server()["turns"][-1]
    check("취소해서 버렸던 파일도 이슈를 되살리면 처음부터 다시 올림", len(gone) == 1 and gone[0]["code"] == 410 and sent and sent[0]["key"] == gone[0]["key"] and sent[0]["sha"] == sha(3_000_000) and turn["kind"] == "changed" and turn["order"] is None, [gone, sent])
    more = order("f5_twice", "back_call")
    time.sleep(8)
    check("벌써 올라간 파일은 또 와도 안 올림", server()["turns"][-1]["send"] and not ups(more.since), ups(more.since))


@scene
def not_taken():
    t = order("f6_422", "with_call", files=[422])
    told = notice(2937, "", 25)
    check("서버가 안 받으면 알림 하나", told and told[0]["title"] == "통화 녹음을 이슈에 올리지 못했어요" and len(ups(t.since)) == 1, [notices(), ups(t.since)])
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    unfold("통화 녹음을 이슈에")
    shot("f6_shade")
    since = int(time.time() * 1000)
    tap(find("통화 녹음을 이슈에 올리지 못했어요"))
    page = until(lambda: [p for p in log("page", since) if "/issues/" in p["path"]], 15)
    check("누르면 그 이슈가 열림", page, log("page", since))
    home()


@scene
def too_big():
    t = order("f7_huge", "with_huge")
    told = notice(2937, "", 25)
    row = sends(t.since)
    check("200MB 를 넘으면 올리지 않고 바로 알림", told and not ups(t.since) and row and row[-1]["code"] == 413, [notices(), row])


@scene
def long_call():
    t = order("f8_long", "with_long")
    before, seen = pss(), []
    until(lambda: seen.append(pss()) or ups(t.since, 200), 90, 0.5)
    got = ups(t.since)
    check("긴 통화 녹음(150MB)도 원본 그대로 올라감", got and got[0]["bytes"] == 150_000_000 and got[0]["sha"] == sha(150_000_000), got)
    check("파일을 통째로 메모리에 올리지 않음", seen and max(seen) - before < 60_000, [before, seen])


@scene
def missing():
    t = order("f9_missing", "with_gone")
    told = notice(2937, "사진을", 170)
    row = sends(t.since)
    check("폰에 없는 파일은 세 번 찾아보고 알림", told and told[0]["title"] == "사진을 이슈에 올리지 못했어요" and row and row[-1]["code"] == 0 and row[-1]["tries"] == 3 and not ups(t.since), [notices(), row])


@scene
def dozing():
    dark()
    shell("dumpsys battery unplug; dumpsys deviceidle enable; dumpsys deviceidle force-idle")
    time.sleep(3)
    deep = shell("dumpsys deviceidle get deep")
    t = order("f10_doze", "with_call")
    got = until(lambda: ups(t.since, 200), 60, 1)
    still = shell("dumpsys deviceidle get deep")
    wait = round((got[0]["t"] - t.turns()[0]["t"]) / 1000, 1) if got else None
    check("폰이 오래 놓여 깊이 잠들어 있어도 바로 올림", deep == still == "IDLE" and got and wait < 20, [deep, still, wait, got])
    shell("dumpsys deviceidle unforce; dumpsys battery reset")
    unlock()


@scene
def news():
    since = int(time.time() * 1000)
    wipe()

    def visit():
        seen = len(log("notices"))
        home()
        time.sleep(1)
        shell(f"am start -n {APP}/.MainActivity")
        until(lambda: len(log("notices")) > seen, 15, 0.5)
        time.sleep(2)
        home()

    visit()
    check("옛 서버(404)면 조용함", log("notices", since) and not notice(2939), notices())
    one = {"id": f"credit-{since}", "title": "AI 잔액이 4만 8천 원 남았어요", "text": "눌러서 충전하는 곳을 열 수 있어요", "url": "https://aistudio.google.com/billing", "at": int(time.time() * 1000)}
    ctl(notices=[one])
    visit()
    told = notice(2939, "", 5)
    check("서버가 준 잔액 알림을 보여 줌", told and told[0]["title"] == one["title"] and told[0]["text"] == one["text"], notices())
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    shot("f12_news")
    begun = shell("echo $EPOCHREALTIME")[:14]
    tap(find(one["title"]))
    time.sleep(2)
    check("누르면 충전하는 곳이 바깥 브라우저로 열림", went("aistudio.google.com", begun), went("", begun)[-3:])
    home()
    visit()
    check("한 번 알린 것은 다시 안 알림", not notice(2939), notices())
    ctl(notices=[one, {**one, "id": f"credit-{since}-2", "title": "AI 잔액이 1만 원 남았어요"}])
    visit()
    told = notice(2939, "", 5)
    check("새 알림은 또 알림", len(told) == 1 and told[0]["title"] == "AI 잔액이 1만 원 남았어요", notices())
    check("맞춰 둔 알림을 볼 때마다 함께 물어봄", len(log("notices", since)) == len(log("alarms", since)), [len(log("notices", since)), len(log("alarms", since))])
    ctl(notices=None)


errors()
finish()
