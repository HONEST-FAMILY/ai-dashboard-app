from bells import *

start()


@part
def asleep():
    lock()
    shell("dumpsys battery unplug; dumpsys deviceidle enable; dumpsys deviceidle force-idle")
    one = do(timer("t1", 25, "라면"))
    at = due("t1")
    check("타이머를 맞춤", ended(one) == ["ok"] and at and not screen_on(), [did(one), at and round(at - clock(), 1)])
    note = [r for r in notices() if r["id"] == "2962"]
    check("남은 시간을 세는 알림이 있음", note and note[0]["title"] == "라면 타이머" and "에 울려요" in note[0]["text"], note)
    deep = shell("dumpsys deviceidle get deep")
    rec = Recorder()
    on = wait_ring(at)
    leave(at, 6)
    where = top()
    shot("ring_locked")
    x = rec.stop("ring_locked")
    late = first_beat(rec, x, at)
    check("화면이 꺼지고 잠기고 깊이 잠든 폰에서도 제시각에 울림", on and late is not None and -0.5 <= late <= 2.5, [f"{late}초 늦음", deep, beats(x)[:4]])
    check("잠긴 화면 위에 끄는 화면이 뜸", "ClockRingActivity" in where and locked() and screen_on(), [where, texts()])
    check("화면 글", (find(rid="text_clock_title") or {}).get("text") == "라면 타이머가 끝났어요", texts())
    check("세던 알림은 사라지고 울리는 알림이 있음", not [r for r in notices() if r["id"] == "2962"] and [r for r in notices() if r["id"] == "2961"], notices())
    check("서버로 보내는 값에 울리는 중이라고 적힘", '"ringing":true' in able().get("clocks", "") and able().get("clocks", "").count('"id"') == 1, able().get("clocks"))
    check("울릴 때는 '그만', '꺼 줘'를 폰이 스스로 알아들음", "clock_stop" in ask("moves"), ask("moves"))
    rec = Recorder()
    time.sleep(1)
    press_ring("button_clock_stop")
    pressed = rec.now()
    time.sleep(5)
    x = rec.stop("ring_locked_off")
    after = [b for b in beats(x) if b[0] > pressed + 0.6]
    check("끄기를 누르면 바로 멎고, 잠금은 그대로", not after and not ringing()["up"] and locked() and clocks() == ([], []), [after, ringing(), clocks(), top()])
    shell("dumpsys deviceidle unforce; dumpsys battery reset")
    no_lock()


@part
def in_use():
    shell("am start -a android.settings.SETTINGS")
    one = do(timer("t2", 10, "계란"))
    at = due("t2")
    ended(one)
    wait_ring(at)
    leave(at, 2)
    shot("ring_heads_up")
    title = next((r["title"] for r in notices() if r["id"] == "2961"), "")
    check("폰을 쓰는 중에는 화면을 덮지 않고 알림으로 뜸", title == "계란 타이머가 끝났어요" and "ClockRing" not in top(), [top(), title])
    labels = actions(2961)
    check("알림에 끄기와 5분 뒤 다시", labels == ["끄기", "5분 뒤 다시"], labels)
    node = reveal("끄기", "계란 타이머가 끝났어요")
    tap(node)
    check("알림의 끄기를 누르면 멎음", until(lambda: not ringing()["up"], 4, 0.3) and clocks() == ([], []), [ringing(), clocks(), node is not None])


@part
def by_word():
    tune()
    time.sleep(1)
    one = do(timer("t3", 8, ""), timer("t4", 11, "빨래"), timer("t5", 3000, "산책"))
    check("한꺼번에 셋을 맞춤", ended(one) == ["ok"] * 3 and len(clocks()[0]) == 3, clocks())
    since = up()
    at = due("t4")
    wait_ring(due("t3"))
    paused = until(lambda: music(since, "quiet"), 5, 0.2)
    leave(at, 3)
    title = next((r["title"] for r in notices() if r["id"] == "2961"), "")
    check("둘이 함께 울리면 한 알림에 적힘", title in ("타이머 외 1개가 끝났어요", "빨래 타이머 외 1개가 끝났어요") and sorted(clocks()[1]) == ["t3", "t4"], [title, clocks()[1]])
    check("울리는 동안 음악은 멈춤", paused, music(since))
    rec = Recorder()
    time.sleep(4.5)
    talk(True)
    hushed = rec.now()
    time.sleep(6)
    resumed = rec.now()
    talk(False)
    time.sleep(5)
    talk(True)
    two = do({"act": "clock_stop"})
    got = ended(two)
    talk(False)
    stopped = rec.now()
    time.sleep(5)
    x = rec.stop("ring_talk")
    rows = [b[0] for b in beats(x)]
    check("말을 거는 동안에는 울림이 조용함", [b for b in rows if b < hushed] and not [b for b in rows if hushed + 0.5 < b < resumed], [rows, round(hushed, 1), round(resumed, 1), round(stopped, 1)])
    check("말이 끝나면 다시 울림", [b for b in rows if resumed < b < stopped], rows)
    check("'꺼 줘'로 울리던 둘 다 꺼지고 안 울린 것은 남음", got == ["ok"] and not [b for b in rows if b > stopped + 0.6] and [r["id"] for r in clocks()[0]] == ["t5"], [got, clocks()])
    check("꺼지면 음악이 이어짐", playing() == "sounding 0", music(since)[-4:])
    three = do({"act": "clock_stop"})
    check("울림이 꺼진 바로 뒤에 늦게 온 '꺼 줘'는 다음에 울릴 것을 지우지 않음", ended(three) == ["ok"] and [r["id"] for r in clocks()[0]] == ["t5"], clocks())
    time.sleep(21)
    three = do({"act": "clock_stop"})
    check("울리는 것이 없으면 맞춰 둔 것을 지움", ended(three) == ["ok"] and clocks() == ([], []), clocks())
    four = do({"act": "clock_stop"})
    check("아무것도 없으면 no_session", ended(four) == ["no_session"], did(four))
    ended(do(*[timer(f"many{n}-3b7d-4bad-9bdd-2b0d7b3dcb6d", 3600 + n, "가나다라마바사아자차카타파하" * 5) for n in range(30)]))
    sizes = [int(one) for one in ask("sizes").split()]
    off()
    check("서른 개를 맞춰도 보내는 값은 4000자를 안 넘음", len(sizes) == 3 and sizes[0] == 30 and 0 < sizes[1] < 4000 and sizes[2] == 16, sizes)
    no_music()


@part
def killed():
    one = do(timer("t7", 25, "새 판"))
    ended(one)
    at = due("t7")
    info("앱을 다시 깖", adb("install", "-r", "-g", "app.apk", timeout=180))
    wait_ring(at)
    leave(at, 1)
    check("앱을 새로 깔아도 맞춰 둔 것이 울림", ringing()["front"] and clocks()[1] == ["t7"], [ringing(), clocks(), round(clock() - at, 1)])
    off()
    wake_app()
    check("듣기를 끔", switch_off())
    one = do(timer("t6", 16, "약"))
    ended(one)
    at = due("t6")
    said = kill_app()
    left = shell(f"pidof {APP}")
    dark()
    rec = Recorder()
    on = wait_ring(at)
    leave(at, 4)
    x = rec.stop("ring_killed")
    late = first_beat(rec, x, at)
    check("앱이 꺼져도 제시각에 울림", not left and on and late is not None and -0.5 <= late <= 4, [f"{late}초 늦음", said, left])
    shell("input keyevent 224")
    time.sleep(1)
    off()
    switch_on_again()


@part
def quiet_times():
    for mode in ("priority", "alarms"):
        shell(f"cmd notification set_dnd {mode}")
        ended(do(timer("dnd", 6, "")))
        at = due("dnd")
        rec = Recorder()
        wait_ring(at)
        leave(at, 5)
        x = rec.stop("ring_dnd_" + mode)
        check(f"방해 금지({mode})여도 울림", len(beats(x)) >= 1, beats(x))
        off()
    shell("cmd notification set_dnd none")
    ended(do(timer("dnd", 6, "")))
    at = due("dnd")
    rec = Recorder()
    wait_ring(at)
    leave(at, 5)
    info("모든 소리를 막는 방해 금지에서 들린 울림", beats(rec.stop("ring_dnd_none")))
    off()
    shell("cmd notification set_dnd off")


@part
def on_a_call():
    number = "01044440000"
    ended(do(timer("call", 24, "통화")))
    at = due("call")
    adb("emu", "gsm", "call", number)
    until(lambda: "mCallState=1" in shell("dumpsys telephony.registry | grep mCallState"), 10, 0.4)

    def answered():
        shell("input keyevent 5")
        time.sleep(1)
        return "mCallState=2" in shell("dumpsys telephony.registry | grep mCallState")

    on = until(answered, 14, 0.6)
    rec = Recorder()
    wait_ring(at)
    leave(at, 6)
    adb("emu", "gsm", "cancel", number)
    until(lambda: "mCallState=0" in shell("dumpsys telephony.registry | grep mCallState"), 10, 0.4)
    over = rec.now()
    time.sleep(9)
    x = rec.stop("ring_on_call")
    rows = beats(x, 60)
    during, after = [v for t, v in rows if t < over], [v for t, v in rows if t > over + 4.5]
    check("통화 중에는 작게 울리고, 끊으면 다시 크게 울림", on and during and after and max(during) * 3 < max(after), [on, rows, round(over, 1)])
    off()


@part
def long_listening():
    ended(do(timer("cook", 24, "두부")))
    at = due("cook")
    ask("phase", to="HEARING")
    rec = Recorder()
    wait_ring(at)
    leave(at, 4)
    x = rec.stop("ring_long_listening")
    late = first_beat(rec, x, at)
    check("오래 듣기만 하는 중(레시피)에는 바로 울림", "HEARING ->" in ask("phase", to="HEARING") and late is not None and -0.5 <= late <= 2.5, [f"{late}초 늦음", beats(x)[:3]])
    ask("phase", to="ANSWERING")
    rec = Recorder()
    time.sleep(5)
    check("읽어 주기 시작하면 조용해짐", not beats(rec.stop("ring_reading")), "")
    rec = Recorder()
    ask("phase", to="HEARING")
    began = rec.now()
    time.sleep(19)
    rows = beats(rec.stop("ring_again_listening"))
    check("말을 들을 때는 15초까지 기다렸다 다시 울림", rows and 13.5 <= rows[0][0] - began <= 18, [round(began, 1), rows[:3]])
    ask("phase", to="WAITING")
    off()


def alarm_volume(to=None):
    if to is not None:
        shell(f"cmd audio set-volume 4 {to}")
        time.sleep(0.4)
    raw = shell("dumpsys audio | sed -n '/- STREAM_ALARM/,/Devices/p'")
    return int((re.search(r"streamVolume:(\d+)", raw) or re.search(r"\(speaker\): (\d+)", raw) or [0, "-1"])[1])


@part
def low_volume():
    before = alarm_volume(1)
    ended(do(timer("low", 7, "")))
    at = due("low")
    rec = Recorder()
    wait_ring(at)
    leave(at, 4)
    during = alarm_volume()
    x = rec.stop("ring_low")
    off()
    time.sleep(1)
    after = alarm_volume()
    check("알람 소리가 작게 되어 있으면 울릴 때만 키움", during > before and after == before and beats(x), [before, during, after, beats(x)[:3]])
    alarm_volume(6)


@part
def weekly():
    now = clock()
    day = int(shell("date +%u"))
    at = int(now + 12)
    every = {"act": "alarm", "id": "w1", "at": at * 1000, "days": [day], "label": "출근"}
    once = {"act": "alarm", "id": "w2", "at": (at + 3600) * 1000, "label": "회의"}
    past = {"act": "alarm", "id": "w3", "at": (at - 3600) * 1000, "label": "어제"}
    one = do(every, once, past)
    check("요일 알람과 한 번 알람을 맞추고, 지난 때는 안 받음", ended(one) == ["ok", "ok", "failed"], [did(one), clocks()])
    rec = Recorder()
    on = wait_ring(at)
    leave(at, 15)
    x = rec.stop("ring_weekly")
    rows = beats(x)
    title = next((r["title"] for r in notices() if r["id"] == "2961"), "")
    check("알람이 제시각에 울림", on and rows and -0.5 <= first_beat(rec, x, at) <= 2.5 and title == "출근 알람", [title, rows, rows and first_beat(rec, x, at)])
    check("작게 시작해서 커짐", len(rows) >= 4 and rows[-1][1] > rows[0][1] * 2, rows)
    ended(do({"act": "clock_stop"}))
    left = {row["id"]: row for row in clocks()[0]}
    check("요일 알람은 다음 주로 다시 걸림", set(left) == {"w1", "w2"} and abs(left["w1"]["at"] / 1000 - at - 7 * 86400) < 3700, left)
    info("다음 알람(폰이 아는 것)", shell("dumpsys alarm | grep -i -A3 'next alarm clock' | head -6"))
    ended(do({"act": "clock_stop", "id": "w1"}))
    check("이름으로 지움", [row["id"] for row in clocks()[0]] == ["w2"], clocks())
    at = int(clock() + 8)
    ended(do({**every, "at": at * 1000}))
    wait_ring(at)
    leave(at, 1)
    reveal("5분 뒤 다시", "출근 알람")
    tap(find("5분 뒤 다시"))
    time.sleep(1.5)
    rows = {row["id"]: row["at"] / 1000 for row in clocks()[0]}
    check("요일 알람을 5분 뒤 다시로 미뤄도 다음 주 것이 남음", set(rows) == {"w1", "w1~", "w2"} and 285 <= rows["w1~"] - clock() <= 301 and rows["w1"] - clock() > 6 * 86400, [rows, ringing()])
    ended(do({"act": "clock_stop", "id": "w1"}))
    check("지우면 미뤄 둔 것까지 함께 지워짐", [row["id"] for row in clocks()[0]] == ["w2"], clocks())
    ended(do({"act": "alarm", "id": "w2", "at": (at + 7200) * 1000, "label": "회의"}))
    check("같은 것을 다시 맞추면 바뀜", [(row["id"], row["at"]) for row in clocks()[0]] == [("w2", (at + 7200) * 1000)], clocks())
    off()


@part
def later():
    adb("root")
    time.sleep(4)
    boot_wait()
    shell("settings put global auto_time 0")
    ended(do(timer("again", 6, "찌개")))
    at = due("again")
    dark()
    wait_ring(at)
    leave(at, 3)
    shot("ring_dark_unlocked")
    check("잠그지 않은 폰도 화면이 켜지며 끄는 화면이 뜸", ring_screen() and screen_on(), top())
    press_ring("button_clock_again")
    time.sleep(1.5)
    rows, on = clocks()
    check("5분 뒤 다시를 누르면 멎고 5분 뒤로 걸림", not on and len(rows) == 1 and 290 <= rows[0]["at"] / 1000 - clock() <= 301 and not ringing()["up"], [rows, round(rows[0]["at"] / 1000 - clock()) if rows else None])
    at = rows[0]["at"] / 1000 if rows else clock()
    home()
    shell(f"date @{int(at) - 6}")
    rec = Recorder()
    on = wait_ring(at)
    leave(at, 4)
    x = rec.stop("ring_again")
    check("5분 뒤에 다시 울림", on and beats(x), [beats(x), clocks()])
    off()


problems()
finish()
