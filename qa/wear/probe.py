from lib import *


def raw(name, text):
    open(OUT + name, "w").write(text)


def clock():
    info("빌드 종류", shell("getprop ro.build.type; getprop ro.build.tags; id | cut -c1-60"))
    info("alarm 도움말", shell("cmd alarm help")[:900])
    info("time_detector 도움말", shell("cmd time_detector help")[:2500])
    info("자동 시각", shell("settings get global auto_time"))
    info("상태", shell("cmd time_detector get_time_state; cmd time_detector is_auto_detection_enabled"))
    info("처음 차이", round(clock_gap(), 2))
    shell("settings put global auto_time 0; cmd time_detector set_auto_detection_enabled false")
    tries = {
        "alarm": lambda ms: f"cmd alarm set-time {ms}",
        "manual": lambda ms: f"cmd time_detector suggest_manual_time --elapsed_realtime $(cut -d. -f1 /proc/uptime)000 --unix_epoch_time {ms}",
        "manual_old": lambda ms: f"cmd time_detector suggest_manual_time --reference_time $(cut -d. -f1 /proc/uptime)000 --unix_epoch_time {ms}",
        "state": lambda ms: f"cmd time_detector set_time_state_for_tests --elapsed_realtime $(cut -d. -f1 /proc/uptime)000 --unix_epoch_time {ms} --user_should_confirm_time false",
        "date": lambda ms: f"date -u @{ms // 1000}",
        "su": lambda ms: f"su 0 date -u @{ms // 1000}",
    }
    good = None
    for i, (name, make) in enumerate(tries.items()):
        ms = int((time.time() + (i + 2) * 3600) * 1000)
        said = shell(make(ms))
        time.sleep(1)
        g = clock_gap()
        info("시각 바꾸기 " + name, [said[-300:], round(g, 1), shell("date '+%F %T %Z'")])
        if abs(g - (i + 2) * 3600) < 30:
            good = good or name
    info("되는 방법", good)
    if good:
        ms = int((time.time() + 9 * 3600) * 1000)
        shell(tries[good](ms))
        for wait in (1, 20, 40):
            time.sleep(wait)
            info(f"{wait}초 뒤 차이", round(clock_gap(), 1))
        flight(True)
        flight(False)
        time.sleep(15)
        info("비행기 모드를 껐다 켠 뒤 차이", round(clock_gap(), 1))
        adb("reboot")
        time.sleep(8)
        adb("wait-for-device", timeout=180)
        until(lambda: shell("getprop sys.boot_completed", 20) == "1", 300, 2)
        for wait in (1, 15, 30):
            time.sleep(wait)
            info(f"다시 켠 뒤 {wait}초", [round(clock_gap(), 1), shell("date '+%F %T %Z'")])


def port():
    return shell("toybox nc -w 2 10.0.2.2 18929 < /dev/null; echo $?", 15)


def net():
    for i in range(3):
        info("인터넷", [i, online(), port()])
        time.sleep(3)
    raw("net_before.txt", shell("ip addr; ip route show table all; dumpsys connectivity | head -120", 60))
    info("주소", shell("ip -4 addr | grep inet"))
    info("켜진 망", shell("dumpsys connectivity | grep -E 'Active default|NetworkAgentInfo' | cut -c1-200"))
    shell("svc wifi enable; svc data enable")
    a = time.time()
    got = until(online, 25, 1)
    info("와이파이와 데이터를 켠 뒤", [got, round(time.time() - a, 1), port()])
    for i in range(3):
        a = time.time()
        shell("cmd connectivity airplane-mode enable")
        time.sleep(2)
        shell("cmd connectivity airplane-mode disable")
        got = until(online, 40, 1)
        info("비행기 모드 껐다 켜기", [i, got, round(time.time() - a, 1), port(), shell("ip -4 addr | grep inet")])
    info("켜진 망", shell("dumpsys connectivity | grep -E 'Active default|NetworkAgentInfo' | cut -c1-200"))


def sound_level():
    fresh("strength")
    info("도움말", shell("cmd audio help | grep -i -A2 volume")[:900])
    look = lambda: [shell("cmd media_session volume --stream 3 --get | tail -2"), shell("cmd audio get-stream-volume 3; cmd audio get-min-volume 3"), " ".join(shell("dumpsys audio | grep -A7 -E '^- STREAM_MUSIC'").split())[:300]]
    info("처음", look())
    for name, cmd in (("audio", "cmd audio set-volume 3 0"), ("session", "cmd media_session volume --stream 3 --set 0"), ("mute", "cmd audio adj-mute 3"), ("keys", "for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16; do input keyevent 25; done")):
        said = shell(cmd)
        time.sleep(1)
        info("0으로 " + name, [said[-300:], look()])
        press("레그프레스")
        time.sleep(3.2)
        info("화면 " + name, [t for t in texts() if "소리" in t])
        shot("v_" + name)
        skip_rest()


def typing():
    fresh("mid")
    bottom("직접 추가")
    press("직접 추가")
    time.sleep(3)
    shot("k00_choose")
    info("고르는 화면", [(label(n), n["bounds"], n["class"][-12:]) for n in nodes() if label(n)])
    ways = {
        "send": lambda: tap(159, 56),
        "enter": lambda: shell("input keyevent 66"),
        "back": key_back,
    }
    for way, act in ways.items():
        if not find("Keyboard input"):
            info("고르는 화면이 아님", [top(), texts()])
            fresh("mid")
            bottom("직접 추가")
            press("직접 추가")
            time.sleep(3)
        press("Keyboard input")
        time.sleep(5)
        shot(f"k_{way}_1_open")
        info(way + " 자판", [top(), texts()])
        shell("input text 'swim%s25m%sx3'")
        time.sleep(2.5)
        shot(f"k_{way}_2_typed")
        info(way + " 넣은 뒤", [top(), [(label(n), n["bounds"]) for n in nodes() if label(n)]])
        act()
        for i in range(6):
            shot(f"k_{way}_3_after{i}")
            info(f"{way} 누른 뒤 {i}", [top(), [(label(n), n["bounds"]) for n in nodes() if label(n)]])
            time.sleep(1)
        info(way + " 결과", ((saved() or {}).get("doc") or {}).get("live", {}).get("extra", {}))
    raw("typing_log.txt", shell("logcat -d -v time", 120))


def one(kind, i):
    fresh("mid")
    clear_logs()
    rec = Recorder()
    time.sleep(0.5)
    press("레그프레스")
    t = until(timer, 5, 0.1)
    time.sleep(1)
    if kind in ("killed", "killed_front"):
        a = shell(f"pidof {PKG}").strip()
        shell(f"run-as {PKG} kill -9 {a}")
        until(lambda: shell(f"pidof {PKG}").strip() not in ("", a) and shell(f"pidof {PKG}").strip(), 25, 0.5)
        if kind == "killed_front":
            front()
    if kind == "home":
        home()
    time.sleep(3)
    before = [awake(), top()]
    time.sleep(max(0, end_of(t) - 8 - time.time()))
    late = [awake(), shell("cat /proc/loadavg")]
    time.sleep(max(0, end_of(t) - 1.6 - time.time()))
    work = subprocess.Popen(["adb", "-s", SERIAL, "shell", "top -b -q -d 1 -n 5 -m 14 -o PID,USER,PR,%CPU,CMDLINE"], stdout=subprocess.PIPE, text=True)
    host = subprocess.Popen("vmstat 1 6; top -b -H -n 1 | head -25", shell=True, stdout=subprocess.PIPE, text=True)
    time.sleep(max(0, end_of(t) + 0.3 - time.time()))
    after = [awake(), shell("cat /proc/loadavg")]
    time.sleep(max(0, end_of(t) + 3.4 - time.time()))
    name = f"s_{kind}_{i}"
    x = rec.stop(name)
    raw(name + "_top.txt", work.communicate(timeout=30)[0])
    raw(name + "_host.txt", host.communicate(timeout=30)[0])
    raw(name + "_log.txt", shell("logcat -d -v epoch", 90))
    raw(name + "_flinger.txt", shell("dumpsys media.audio_flinger", 60))
    judge(f"{kind} {i}", rec, x, end_of(t), strict=False)
    long = [(round(rec.first + a - end_of(t), 2), d) for a, d in pips(x, 1320)]
    info(f"{kind} {i} 자세히", [long, before, late, after, [(m[1], m[2]) for m in marks()]])


def kill():
    for i in range(4):
        for kind in ("killed", "home", "killed_front"):
            one(kind, i)


def ways():
    stop()
    for way in ("a", "b", "c", "d", "e"):
        for act in ("send", "enter"):
            shell("logcat -b main -b system -c")
            shell(f"am start -n {PKG}/com.honestfamily.dashboard.wear.TypeActivity --es way {way}")
            time.sleep(3)
            tried = keyboard()
            shell("input text 'swim%s25m%sx3'")
            time.sleep(2.5)
            shot(f"w_{way}_{act}_1")
            tap(159, 56) if act == "send" else shell("input keyevent 66")
            time.sleep(3)
            shot(f"w_{way}_{act}_2")
            log = shell("logcat -d -v time", 60)
            raw(f"w_{way}_{act}_log.txt", log)
            got = [l.split("TypeProbe")[1][:300] for l in log.splitlines() if "TypeProbe" in l]
            sent = [l[-60:] for l in log.splitlines() if "sendImeAction" in l]
            info(f"{way} {act}", {"자판 연 횟수": tried, "보냄": sent, "받은 것": got, "맨 위": top()[-90:]})
            if not got:
                key_back()
                time.sleep(1)
                key_back()
                time.sleep(1)
                log = shell("logcat -d -v time -s TypeProbe:*", 30)
                info(f"{way} {act} 뒤로 누른 뒤", [l[-200:] for l in log.splitlines() if "way=" in l])
    raw("sysui.txt", shell("pm path com.google.android.wearable.sysui; dumpsys package com.google.android.wearable.sysui | grep -E 'version(Name|Code)'; dumpsys package com.google.android.inputmethod.latin | grep -E 'version(Name|Code)'; cmd package resolve-activity --brief -a android.support.wearable.input.action.REMOTE_INPUT"))


def taps():
    stop()
    for i in range(4):
        shell("logcat -b main -b system -c")
        shell(f"am start -n {PKG}/com.honestfamily.dashboard.wear.TypeActivity --es way a")
        time.sleep(3)
        tried = keyboard()
        tap_keys("swim")
        time.sleep(1.2)
        shot(f"p_{i}_1")
        tap(159, 56)
        time.sleep(3)
        shot(f"p_{i}_2")
        log = shell("logcat -d -v time", 60)
        raw(f"p_{i}_log.txt", log)
        got = [l.split("TypeProbe")[1][:300] for l in log.splitlines() if "TypeProbe" in l]
        info(f"화면 자판을 눌러서 {i}", {"자판 연 횟수": tried, "받은 것": got, "맨 위": top()})
        if not got:
            key_back()
            time.sleep(1)
            key_back()
            time.sleep(1)


def idle():
    for i in range(10):
        busy = i % 2
        fresh("mid")
        shell("logcat -b main -b system -c")
        rec = Recorder()
        time.sleep(0.5)
        press("레그프레스")
        t = until(timer, 5, 0.1)
        time.sleep(1)
        a = shell(f"pidof {PKG}").strip()
        shell(f"run-as {PKG} kill -9 {a}")
        until(lambda: shell(f"pidof {PKG}").strip() not in ("", a) and shell(f"pidof {PKG}").strip(), 25, 0.5)
        work = None
        if busy:
            time.sleep(max(0, end_of(t) - 1.6 - time.time()))
            work = subprocess.Popen(["adb", "-s", SERIAL, "shell", "top -b -q -d 1 -n 5 -m 14 -o PID,USER,PR,%CPU,CMDLINE"], stdout=subprocess.PIPE, text=True)
        time.sleep(max(0, end_of(t) + 2.4 - time.time()))
        name = f"i_{'busy' if busy else 'idle'}_{i}"
        x = rec.stop(name)
        if work:
            work.communicate(timeout=30)
        raw(name + "_log.txt", shell("logcat -d -v epoch", 90))
        long = [(round(rec.first + a - end_of(t), 2), d) for a, d in pips(x, 1320)]
        judge(name, rec, x, end_of(t), strict=False)
        info(name + " 자세히", [long, awake(), [(m[1], m[2]) for m in marks()]])


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", install())
step({"clock": clock, "net": net, "sound": sound_level, "typing": typing, "kill": kill, "ways": ways, "taps": taps, "idle": idle}[sys.argv[1]])
finish()
