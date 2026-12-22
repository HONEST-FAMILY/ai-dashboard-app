from lib import *


def posts(path):
    return [r for r in mlog() if r["m"] == "POST" and r["p"].startswith("/api" + path)]


def whole_swim():
    fresh("swim")
    check("시작할 때 25줄", find("남은 25개"), texts())
    before = len(mlog())
    info("비행기 모드", flight(True))
    n = first_row()
    x, y = middle(n)
    info("첫 줄", [label(n), n["bounds"]])
    for i in range(70):
        if timer():
            skip_rest()
        if len(checked()) >= 25:
            break
        poke(x, y)
        time.sleep(0.9)
        if i == 9:
            shot("o01_during")
    info("다 누른 뒤", [len(checked()), i])
    check("인터넷 없이 25줄을 모두 체크", len(checked()) == 25, len(checked()))
    time.sleep(1)
    shot("o02_feel")
    press("딱 좋았다")
    time.sleep(1.5)
    shot("o03_offline_done")
    seen = texts()
    check("기록은 시계에 저장했다고 알려 줌", any("시계에 저장" in t for t in seen), seen)
    check("그동안 서버에는 아무것도 안 감", len(mlog()) == before, len(mlog()) - before)
    box = saved()["outbox"]
    info("모아 둔 것", json.dumps(box, ensure_ascii=False)[:300])
    stop()
    time.sleep(1)
    flight(False)
    front()
    ok = until(lambda: mstate()["sessions"], 60, 1)
    time.sleep(2)
    s = mstate()["sessions"]
    check("인터넷이 되면 끝난 기록이 한 번만 올라감", len(s) == 1 and s[0]["done"] == 25 and s[0]["rating"] == "ok", s and {k: s[0][k] for k in ("done", "total", "rating", "date")})
    order = [r["p"].split("?")[0].replace("/api/fitness", "") or "/" for r in mlog()[before:]]
    check("체크를 먼저 보내고 끝내기를 나중에 보냄", "/live" in order and "/complete" in order and order.index("/live") < order.index("/complete") and order.count("/complete") == 1, order)
    want = [r["key"] for r in saved()["doc"]["rows"]] if saved().get("doc") else None
    check("체크한 순서와 줄이 그대로", not want or sorted(s[0]["keys"]) == sorted(want), len(s[0]["keys"]))
    time.sleep(1)
    shot("o04_sent")
    check("보낸 뒤에는 다음에 바뀌는 것이 보임", any("100kg → 105kg" in t for t in texts()), texts())


def background_send():
    fresh("tiny")
    flight(True)
    press("레그프레스")
    time.sleep(1.2)
    skip_rest()
    home()
    time.sleep(1)
    before = len(posts("/fitness/live"))
    flight(False)
    got = until(lambda: len(posts("/fitness/live")) > before, 90, 2)
    check("앱을 안 보고 있어도 인터넷이 되면 보냄", got, [r["p"] for r in posts("/fitness/live")])


def lost_answer():
    fresh("tiny")
    press("레그프레스")
    time.sleep(1.2)
    skip_rest()
    press("레그프레스")
    time.sleep(1.8)
    ctl(fault="lost", faultPath="complete", faultCount=1)
    press("쉬웠다")
    time.sleep(2)
    shot("o05_lost")
    n = len(mstate()["sessions"])
    check("서버는 받았는데 답이 끊긴 상황", n == 1, n)
    ok = until(lambda: any("105kg" in t for t in texts()), 45, 2)
    s = mstate()["sessions"]
    check("다시 물어봐도 기록은 하나", len(s) == 1, [len(s), len(posts("/fitness/complete"))])
    check("바뀌는 것이 결국 보임", ok, texts())


def lost_live():
    fresh("mid")
    ctl(fault="lost", faultPath="live", faultCount=1)
    press("레그프레스")
    time.sleep(1.5)
    skip_rest()
    press("레그프레스")
    time.sleep(1.5)
    until(lambda: len((list(mstate()["lives"].values()) or [{"state": {"checks": {}}}])[0]["state"]["checks"]) == 2, 40, 1)
    live = list(mstate()["lives"].values())[0]["state"]["checks"]
    check("체크 답이 끊겨도 서버와 똑같아짐", sorted(k for k, v in live.items() if v["on"]) == sorted(checked()) and len(checked()) == 2, [live, checked()])


def broken_server():
    fresh("mid")
    ctl(fault="500")
    press("레그프레스")
    time.sleep(1.5)
    check("서버가 고장나도 쉬는 시간은 돎", timer(), timer())
    skip_rest()
    press_row("체스트프레스")
    time.sleep(1.5)
    skip_rest()
    check("서버가 고장나도 체크됨", len(checked()) == 2, checked())
    ctl(fault="none")
    got = until(lambda: any(len(l["state"]["checks"]) == 2 for l in mstate()["lives"].values()), 60, 2)
    check("서버가 나으면 모아 둔 체크를 보냄", got, [r.get("code") for r in posts("/fitness/live")])


def slow_server():
    fresh("mid")
    ctl(delay=7000)
    clear_logs()
    a = time.time()
    press("레그프레스")
    t = until(timer, 3, 0.05)
    check("서버가 느려도 바로 쉬는 시간", t, round(time.time() - a, 1))
    time.sleep(0.8)
    skip_rest()
    press("레그프레스")
    time.sleep(1)
    skip_rest()
    press("레그프레스")
    time.sleep(1)
    check("서버를 기다리는 동안에도 계속 체크됨", len(checked()) == 3, checked())
    ctl(delay=0)
    got = until(lambda: any(sum(v["on"] for v in l["state"]["checks"].values()) == 3 for l in mstate()["lives"].values()), 40, 1)
    check("늦게라도 모두 맞춰짐", got, [len(l["state"]["checks"]) for l in mstate()["lives"].values()])


def signed_out():
    fresh("mid")
    ctl(revoke=True)
    press("레그프레스")
    time.sleep(1.5)
    skip_rest()
    press_row("체스트프레스")
    time.sleep(1.5)
    skip_rest()
    check("연결이 풀려도 체크는 계속됨", len(checked()) == 2, checked())
    n = bottom("다시 연결하기")
    shot("o06_signed_out")
    check("목록 아래에 다시 연결하기", n, texts())
    press("다시 연결하기")
    time.sleep(2.5)
    shot("o07_pair_again")
    check("코드가 뜸", wait_text("K7M3QX"), texts())
    ctl(linked=True)
    got = until(lambda: any(sum(v["on"] for v in l["state"]["checks"].values()) == 2 for l in mstate()["lives"].values()), 40, 1)
    check("다시 연결되면 모아 둔 체크를 보냄", got, [r.get("code") for r in posts("/fitness/live")])


def next_day_offline():
    fresh("rest")
    stop()
    p = read_json("payload.json")
    today = p["data"]["today"]["date"]
    p["data"]["today"]["date"] = "2020-01-01"
    p["data"]["today"]["next"]["date"] = today
    put_file("files/workout/payload.json", json.dumps(p, ensure_ascii=False))
    flight(True)
    front()
    time.sleep(3)
    shot("o08_preview")
    check("어제 받아 둔 것으로 오늘 운동이 인터넷 없이 열림", find("남은 25개"), texts())
    flight(False)


def pull_next():
    fresh("rest")
    n = scroll_to("다음 운동 당겨서 하기")
    press("다음 운동 당겨서 하기")
    time.sleep(3)
    shot("o09_pulled")
    check("쉬는 날 다음 운동을 당겨서 하기", find("남은 25개") and len(posts("/fitness/next")) == 1, [texts(), len(posts("/fitness/next"))])


def two_devices():
    fresh("mid")
    at = int(now() * 1000)
    ctl(live={"slot": "weekday_strength", "state": {"checks": {"leg_press#1": {"on": True, "at": at}, "leg_press#2": {"on": True, "at": at}}}})
    home()
    time.sleep(48)
    front()
    time.sleep(3)
    check("폰에서 체크한 것이 워치에서도 사라짐", find("남은 4개"), texts())


def phone_puts_back():
    fresh("mid")
    time.sleep(46)
    rec = Recorder()
    press("레그프레스")
    t = until(timer, 5, 0.1)
    until(lambda: any(l["state"]["checks"] for l in mstate()["lives"].values()), 15, 0.5)
    ctl(live={"slot": "weekday_strength", "state": {"checks": {"leg_press#1": {"on": False, "at": int(now() * 1000)}}}})
    home()
    time.sleep(1.5)
    front()
    time.sleep(3)
    check("폰에서 체크를 되돌리면 워치의 쉬는 시간도 멈춤", timer() is None and not checked() and find("남은 6개"), [timer(), checked(), texts()])
    time.sleep(max(0, end_of(t) + 1.5 - time.time()))
    short, long = sounds(rec, rec.stop("o18_put_back"))
    check("되돌린 뒤에는 소리가 안 남", not short and not long, [short, long])


def phone_finishes():
    fresh("mid")
    time.sleep(46)
    rec = Recorder()
    press("레그프레스")
    t = until(timer, 5, 0.1)
    until(lambda: any(l["state"]["checks"] for l in mstate()["lives"].values()), 15, 0.5)
    ctl(finish={"slot": "weekday_strength", "rating": "ok"})
    home()
    time.sleep(1.5)
    front()
    time.sleep(3)
    seen = texts()
    shot("o16_phone_finished")
    check("폰에서 먼저 끝내면 워치도 끝난 화면이고 쉬는 시간이 멈춤", "수고하셨어요" in seen and timer() is None, [timer(), seen])
    time.sleep(max(0, end_of(t) + 1.5 - time.time()))
    short, long = sounds(rec, rec.stop("o16_phone_finished"))
    check("폰에서 끝낸 뒤에는 소리가 안 남", not short and not long, [short, long])
    check("폰에서 끝낸 뒤에는 일꾼도 물러남", not service()["front"] and not locks(), [service(), locks()])
    check("기록은 폰에서 보낸 하나뿐", len(mstate()["sessions"]) == 1, len(mstate()["sessions"]))


def unlinked_finish():
    fresh("tiny")
    press("레그프레스")
    time.sleep(1.2)
    skip_rest()
    ctl(revoke=True)
    press("레그프레스")
    time.sleep(1.8)
    press("딱 좋았다")
    time.sleep(3)
    shot("o17_unlinked")
    seen = texts()
    check("연결이 풀린 채 끝내면 아직 못 보냈다고 알려 줌", any("아직 못 보냈어요" in s for s in seen) and "다시 연결하기" in seen, seen)
    press_row("다시 연결하기")
    check("끝낸 화면에서도 코드가 뜸", wait_text("K7M3QX"), texts())
    ctl(linked=True)
    until(lambda: mstate()["sessions"], 40, 1)
    time.sleep(2)
    to_top()
    s = mstate()["sessions"]
    check("다시 연결하면 끝낸 기록이 올라가고 결과가 보임", len(s) == 1 and s[0]["done"] == 2 and find("100kg → 105kg"), [s and s[0]["done"], texts()])


def stop_early():
    fresh("mid")
    press("레그프레스")
    time.sleep(1.2)
    skip_rest()
    bottom("여기까지 하고")
    press("여기까지 하고")
    time.sleep(1.2)
    press("끝내기", False)
    time.sleep(1.5)
    press("힘들었다")
    time.sleep(3)
    s = mstate()["sessions"]
    check("중간에 끝내면 한 만큼만", len(s) == 1 and s[0]["done"] == 1 and s[0]["total"] == 6, s and [s[0]["done"], s[0]["total"]])


def behind():
    fresh("mid")
    flight(True)
    press("레그프레스")
    time.sleep(1.3)
    skip_rest()
    stop()
    s = saved()
    before = day(-1)
    s["doc"]["date"] = before
    s["doc"]["touchedAt"] -= 20 * 3600 * 1000
    for op in s["outbox"]["ops"]:
        op["date"] = before
    put_file("files/workout/saved.json", json.dumps(s, ensure_ascii=False))
    flight(False)
    front()
    time.sleep(3)
    return before


def yesterday():
    before = behind()
    shot("o14_late")
    seen = texts()
    check("어제 못 끝낸 운동을 물어봄", "못 끝낸 운동" in seen and "한 만큼 기록" in seen, seen)
    press_row("한 만큼 기록")
    sent = [(x["date"], x["done"], x["total"]) for x in until(lambda: mstate()["sessions"], 20, 1) or []]
    time.sleep(1.5)
    check("한 만큼 기록을 누르면 어제 날짜로 한 것만", sent == [(before, 1, 6)], sent)
    shot("o15_after_late")
    check("그다음에는 오늘 할 일", find("남은 6개"), texts())
    behind()
    press_row("기록 안 하기")
    time.sleep(2.5)
    left = mstate()["sessions"]
    check("기록 안 하기를 누르면 기록 없이 오늘 할 일", not left and find("남은 6개"), [len(left), texts()])


def extras():
    return ((saved() or {}).get("doc") or {}).get("live", {}).get("extra", {})


def write(put, name):
    bottom("직접 추가")
    press("직접 추가")
    time.sleep(3)
    shot(name + "1_choose")
    info("자판을 연 횟수", keyboard())
    put()
    time.sleep(2)
    shot(name + "2_typed")
    tap(159, 56)
    until(extras, 10, 1)
    time.sleep(1.5)
    shot(name + "3_added")


def typed():
    fresh("mid")
    write(lambda: tap_keys("swim"), "o10_tap_")
    got = list(extras().values())
    near = got and find(got[0]["title"])
    check("화면 자판을 눌러 직접 추가하면 한 줄이 생기고 바로 보임", [(e["title"].lower(), e["sets"]) for e in got] == [("swim", 1)] and near, [got, texts()])
    sent = until(lambda: any(l["state"]["extra"] for l in mstate()["lives"].values()), 20, 1)
    check("직접 추가한 것이 서버에도 있음", sent, [r["p"] for r in mlog() if r["m"] == "POST"])


def typed_sets():
    if api() > 35:
        info("세트 수까지 적기", "이 가상 워치의 자판은 밖에서 넣은 글자를 받지 않아 5와 그 아래에서만 봄")
        return
    fresh("mid")
    write(lambda: shell("input text 'swim%s25m%sx3'"), "o11_sets_")
    got = extras()
    to_top()
    rows = [n for n in (1, 2, 3) if scroll_to(f"swim 25m, {n}/3")]
    check("세트 수까지 적으면 세 줄이 생김", [(e["title"], e["sets"]) for e in got.values()] == [("swim 25m", 3)] and rows == [1, 2, 3], [got, rows, texts()])


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", install())
for part in (whole_swim, background_send, lost_answer, lost_live, broken_server, slow_server, signed_out, unlinked_finish, next_day_offline, pull_next, two_devices, phone_puts_back, phone_finishes, stop_early, yesterday, typed, typed_sets):
    step(part)
finish()
