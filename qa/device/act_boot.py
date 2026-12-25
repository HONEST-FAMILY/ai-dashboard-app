from bells import *

start()
free()


def reboot():
    adb("reboot")
    time.sleep(8)
    adb("wait-for-device", timeout=180)
    return boot_wait()


@part
def before_unlock():
    shell(f"locksettings set-pin {PIN}")
    now = clock()
    every = {"act": "alarm", "id": "b2", "at": int(now + 86400) * 1000, "days": [1, 2, 3, 4, 5, 6, 7], "label": "아침"}
    ended(do(timer("b1", 270, "국"), every, timer("b3", 3000, "오래된")))
    at = {row["id"]: row["at"] / 1000 for row in clocks()[0]}
    adb("root")
    time.sleep(4)
    boot_wait()
    file = f"/data/user_de/0/{APP}/shared_prefs/clocks.xml"
    old = int(at.get("b3", 0) * 1000)
    shell(f"sed 's/{old}/{old - 4200000}/' {file} > /data/local/tmp/clocks.xml; cat /data/local/tmp/clocks.xml > {file}")
    info("20분 전에 울렸어야 할 것으로 바꿈", str(old - 4200000) in shell(f"cat {file}"))
    ended(do(timer("b0", 20, "커피")))
    kept = shell(f"cat {file}")
    if str(old) in kept:
        shell(f"sed 's/{old}/{old - 4200000}/' {file} > /data/local/tmp/clocks.xml; cat /data/local/tmp/clocks.xml > {file}")
    at["b0"] = due("b0")
    kept = shell(f"cat {file}")
    check("맞춰 둠", len(at) == 4 and str(old - 4200000) in kept and kept.count("&quot;id&quot;") == 4, [at, kept[-700:]])
    began = clock()
    check("다시 켜기", reboot())
    info("켜지는 데 걸린 시간", round(clock() - began))
    state_ = shell("dumpsys activity | grep -m3 -iE 'mUserUnlocked|RUNNING_LOCKED|State:'")
    check("켠 뒤 아직 한 번도 안 풀었음", locked(), state_)
    rec = Recorder()
    on = until(lambda: ringing()["front"], 60, 0.5)
    time.sleep(4)
    x = rec.stop("boot_missed")
    shot("boot_ring_1")
    check("꺼져 있는 동안 지나간 타이머는 켜지자마자 울림", on and beats(x), [beats(x)[:3], round(clock() - at.get("b0", 0)), ringing()])
    check("비밀번호를 안 풀어도 끄는 화면이 뜸", ring_screen(), top())
    missed = [r for r in notices() if r["id"] == "2963"]
    check("10분 넘게 지난 것은 울리지 않고 못 울렸다고 알려 줌", missed and "못 울렸어요" in missed[0]["text"] and "오래된 타이머" in missed[0]["title"] and "오래된" not in " ".join(texts()), missed)
    shown = texts()
    press_ring("button_clock_stop")
    check("눌러서 끔", until(lambda: not ringing()["up"], 5, 0.3), [ringing(), shown])
    dark()
    left = at.get("b1", 0) - clock()
    if left > 5:
        rec = Recorder()
        on = wait_ring(at["b1"])
        leave(at["b1"], 5)
        x = rec.stop("boot_ring")
        late = first_beat(rec, x, at["b1"])
        shot("boot_ring_2")
        check("다시 켠 폰에서, 잠금을 한 번도 안 풀어도 제시각에 울림", on and late is not None and -0.5 <= late <= 5, [f"{late}초 늦음", beats(x)[:3], top()])
    else:
        info("켜지는 데 오래 걸려 제시각 시험을 못 함", round(left))
    press_ring("button_clock_stop")
    until(lambda: not ringing()["up"], 5, 0.3)
    unlock()
    info("한가해질 때까지", calm(90))
    wake_app()
    rows = clocks()[0]
    check("되풀이 알람은 그대로 남아 있음", [row["id"] for row in rows] == ["b2"], rows)
    check("그 알람이 폰에 다시 걸려 있음", until(lambda: "act.RING" in shell(f"dumpsys alarm | grep -A4 'Alarm.*{APP}'"), 20, 2), shell("dumpsys alarm | grep -i -A2 'next alarm clock'")[:300])
    off()


problems()
finish()
