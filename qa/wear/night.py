from lib import *

RESULT = "100kg → 105kg"


def sent():
    return until(lambda: any(l["state"]["checks"] for l in mstate()["lives"].values()), 15, 0.3)


def reopen(wait=3):
    home()
    time.sleep(1)
    front()
    time.sleep(wait)


def ends(rating):
    time.sleep(1.8)
    press(rating)
    return until(lambda: find(RESULT), 15, 1)


def result_stays():
    clock_to("23:58:50")
    fresh("tiny")
    began = day()
    press("레그프레스")
    time.sleep(1.2)
    skip_rest()
    press("레그프레스")
    check("밤 12시 전에 끝내면 결과가 보임", ends("쉬웠다"), texts())
    shot("n01_before_midnight")
    ctl(scenario="strengthB")
    sleep_until("00:00:10")
    check("날짜가 바뀜", day() != began, [began, day()])
    reopen()
    seen = texts()
    shot("n02_result_after_midnight")
    check("밤 12시가 지나 다시 봐도 방금 끝낸 결과가 그대로", any(RESULT in s for s in seen) and "수고하셨어요" in seen, seen)
    clock_to("00:35")
    reopen(4)
    seen = texts()
    shot("n03_new_day")
    check("30분 넘게 지나면 새 날의 할 일", any("근력 B" in s for s in seen) and any("워밍업" in s for s in seen), seen)


def over_midnight():
    clock_to("23:59:25")
    fresh("mid")
    began = day()
    rec = Recorder()
    time.sleep(0.5)
    press("레그프레스")
    t = until(timer, 5, 0.1)
    sent()
    ctl(scenario="strengthB")
    time.sleep(max(0, end_of(t) + 2.4 - time.time()))
    x = rec.stop("n04_over_midnight")
    check("쉬는 동안 날짜가 바뀜", day() != began, [began, day()])
    judge("밤 12시를 넘겨도 제때 소리", rec, x, end_of(t))
    reopen()
    seen = texts()
    shot("n05_goes_on")
    check("하던 운동은 12시가 지나도 그대로 이어짐", any("남은 5개" in s for s in seen) and checked() == ["leg_press#1"], [checked(), seen])
    for _ in range(5):
        n = first_row()
        if n:
            poke(*middle(n))
        time.sleep(1.3)
        skip_rest()
    ok = ends("딱 좋았다")
    s = mstate()["sessions"]
    check("12시가 지나 끝내도 시작한 날의 기록으로 올라감", len(s) == 1 and (s[0]["date"], s[0]["done"], s[0]["total"]) == (began, 6, 6), [began, [(r["date"], r["done"], r["total"]) for r in s]])
    shot("n06_done_after_midnight")
    scroll_to("다음 운동")
    seen = texts()
    shot("n06_next_is_today")
    check("결과가 보이고 다음 운동은 오늘 것", ok and "근력 B" in seen and "오늘" in seen, [ok and label(ok), seen])
    reopen()
    check("다시 봐도 결과가 그대로", find(RESULT), texts())


def untouched():
    clock_to("23:59:20")
    fresh("strength")
    check("밤 11시 59분의 할 일", find("근력 A"), texts())
    ctl(scenario="strengthB")
    sleep_until("00:00:05")
    reopen()
    seen = texts()
    check("시작 안 한 할 일은 날짜가 바뀌면 새 날 것으로 바뀜", any("근력 B" in s for s in seen), seen)


def next_morning():
    clock_to("22:00")
    fresh("mid")
    began = day()
    press("레그프레스")
    time.sleep(1.5)
    skip_rest()
    sent()
    home()
    ctl(scenario="strengthB")
    clock_to("07:00")
    front()
    time.sleep(3)
    seen = texts()
    shot("n07_left_behind")
    check("하다 만 운동은 다음 날 아침에 물어봄", "못 끝낸 운동" in seen and any("6개 중 1개" in s for s in seen), seen)
    press_row("한 만큼 기록")
    until(lambda: mstate()["sessions"], 20, 1)
    time.sleep(1.5)
    s = mstate()["sessions"]
    check("한 만큼 기록하면 어제 날짜로 올라가고 오늘 할 일이 보임", [(r["date"], r["done"], r["total"]) for r in s] == [(began, 1, 6)] and find("근력 B"), [began, [(r["date"], r["done"], r["total"]) for r in s], texts()])


def second_one_refused():
    clock_to("23:58:00")
    fresh("tiny")
    began = day()
    press("레그프레스")
    time.sleep(1.2)
    skip_rest()
    press("레그프레스")
    ends("쉬웠다")
    n = scroll_to("다음 운동 당겨서 하기")
    press("다음 운동 당겨서 하기")
    time.sleep(3)
    check("끝낸 날에 다음 운동을 당겨서 하기", n and find("남은 25개"), texts())
    press("워밍업")
    time.sleep(1.5)
    sleep_until("00:00:05")
    bottom("여기까지 하고")
    press("여기까지 하고")
    time.sleep(1.2)
    press("끝내기", False)
    time.sleep(1.8)
    press("힘들었다")
    time.sleep(4)
    seen = texts()
    shot("n08_refused")
    check("서버가 안 받은 기록은 안 받았다고 말함", any("기록되지 않았어요" in s for s in seen) and any("이미 완료 기록" in s for s in seen), seen)
    s = mstate()["sessions"]
    check("먼저 끝낸 기록은 그대로 하나", [(r["date"], r["done"]) for r in s] == [(began, 2)] and not saved()["outbox"]["ops"], [[(r["date"], r["done"]) for r in s], saved()["outbox"]])


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", install())
for part in (result_stays, over_midnight, untouched, next_morning, second_one_refused):
    step(part)
finish()
