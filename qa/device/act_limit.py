from bells import *

start()


@part
def five_minutes():
    ended(do(timer("l1", 6, "운동")))
    at = due("l1")
    wait_ring(at)
    leave(at, 2)
    check("울림", ringing()["front"], ringing())
    dark()
    leave(at, 296)
    rec = Recorder(60)
    check("4분 56초에도 울리고 있음", ringing()["front"], round(clock() - at))
    leave(at, 312)
    x = rec.stop("ring_end")
    rows = beats(x)
    check("5분이 지나면 저절로 멎음", not ringing()["up"] and rows and rec.first + rows[-1][0] + clock_gap() - at < 304, [round(rec.first + rows[-1][0] + clock_gap() - at, 1) if rows else None, ringing()])
    missed = [r for r in notices() if r["id"] == "2963"]
    check("못 들었다고 알림을 남김", missed and "5분 뒤에 멈췄어요" in missed[0]["text"] and "운동 타이머" in missed[0]["title"], missed)
    check("목록에서도 빠짐", clocks() == ([], []), clocks())
    shell("input keyevent 224; wm dismiss-keyguard")
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    shot("missed")


@part
def snooze_really():
    ended(do(timer("l2", 6, "쌀")))
    at = due("l2")
    wait_ring(at)
    leave(at, 2)
    reveal("5분 뒤 다시", "쌀 타이머가 끝났어요")
    tap(find("5분 뒤 다시"))
    quiet = until(lambda: not ringing()["up"], 5, 0.3)
    next_ = due("l2")
    check("알림에서 5분 뒤 다시를 누름", quiet and next_ and 290 <= next_ - clock() <= 301, [quiet, next_ and round(next_ - clock())])
    dark()
    shell("dumpsys battery unplug; dumpsys deviceidle force-idle")
    leave(next_ or clock(), -4)
    rec = Recorder(60)
    on = wait_ring(next_ or clock())
    leave(next_ or clock(), 4)
    x = rec.stop("ring_snoozed")
    late = first_beat(rec, x, next_ or 0)
    check("진짜 5분 뒤에, 폰이 깊이 잠들어 있어도 다시 울림", on and late is not None and -0.5 <= late <= 2.5, late)
    shell("dumpsys deviceidle unforce; dumpsys battery reset")
    off()


problems()
finish()
