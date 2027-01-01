from kit import *


def listening():
    raw = shell("dumpsys audio | sed -n '/RecordActivityMonitor dump/,/^$/p'")
    now = raw.split("Events log")[0]
    return APP in now


def waits(on, seconds=32):
    return until(lambda: listening() == on, seconds, 0.5) is not None


def quiet_again():
    if loud():
        quit_ring()
    time.sleep(16)
    light()
    dark()
    return waits(True)


API = start(korean=False)
ready(voice=True)
settle()
normal()
launch()
check("부르면 울리기가 켜져 있으면 듣는 일꾼이 떠 있음", until(lambda: service("EarService")["front"], 10), service("EarService"))
check("소리가 켜진 폰에서는 마이크를 안 씀", waits(False, 5) and not listening())
home()
info("진동으로", hush("vibrate"))
check("손에 들고 보는 동안에는 마이크를 안 씀", not until(listening, 6, 0.5))
dark()
check("무음이고 화면이 꺼지면 듣기 시작", waits(True))
info("듣는 중 메모리", memory())


@scene("부르기")
def calls():
    for name in sorted(f[:-4] for f in os.listdir(SOUNDS) if f.startswith("call") and f.endswith(".wav")):
        rec = Recorder()
        began = time.time()
        threading.Thread(target=mic, args=[name], daemon=True).start()
        long = len(load(SOUNDS + name + ".wav")) / RATE
        went = until(loud, long + 5, 0.1)
        took = round(time.time() - began - long, 1)
        time.sleep(5)
        x = rec.stop(name)
        check(f"부르면 울림: {name}", went, took)
        if name.endswith("1"):
            check("불러서 울린 소리도 크게 들림", decibel(x, len(x) / RATE - 2.5, len(x) / RATE - 1) > -12, decibel(x, len(x) / RATE - 2.5, len(x) / RATE - 1))
            check("꺼져 있던 화면에 '찾았어요'가 뜸", top() == "FoundActivity", top())
            shot("voice")
        check("울린 뒤 조금 쉬었다 다시 들음", quiet_again())


@scene("텔레비전과 이야기")
def talk():
    for name in sorted(f[:-4] for f in os.listdir(SOUNDS) if f.startswith("talk") and f.endswith(".wav")):
        if not listening():
            quiet_again()
        mic(name)
        check(f"딴 이야기에는 안 울림: {name}", not until(loud, 3, 0.2))


@scene("충전")
def plugged():
    if not listening():
        quiet_again()
    shell("dumpsys battery set ac 1")
    check("충전을 시작하면 마이크를 닫음", waits(False, 30))
    shell("dumpsys battery unplug")
    check("충전기를 빼면 다시 들음", waits(True))


@scene("소리를 켰을 때")
def opened():
    shell("cmd audio set-ringer-mode NORMAL")
    check("폰 소리를 켜면 마이크를 닫음", waits(False, 30), ringer())
    hush("vibrate")
    check("다시 무음이면 다시 들음", waits(True))


@scene("오래 자는 폰")
def asleep():
    shell("dumpsys deviceidle force-idle deep")
    time.sleep(3)
    names = sorted(f[:-4] for f in os.listdir(SOUNDS) if f.startswith("call") and f.endswith(".wav"))
    still = listening()
    threading.Thread(target=mic, args=[names[0]], daemon=True).start()
    check("깊이 잠든 폰도 부르면 울림", still and until(loud, 14, 0.1), still)
    shell("dumpsys deviceidle unforce")
    quiet_again()


def asks():
    return [r for r in notices() if r["id"] == "13"]


@scene("마이크가 막혔을 때")
def blocked():
    if not listening():
        quiet_again()
    stop = threading.Event()
    hiss = np.random.default_rng(2).normal(0, 40, 150 * 16000).astype(np.int16)
    threading.Thread(target=feed, args=["hiss", hiss, 16000, stop], daemon=True).start()
    check("마이크에 소리가 들어오면 눌러 달라는 알림이 없음", until(lambda: not asks(), 12, 1) and not until(asks, 36, 1), asks())
    shell(f"kill -9 $(pidof {APP})")
    rows = until(asks, 75, 1)
    check("앱이 죽었다 살아나 못 들으면 한 번 눌러 달라는 알림이 뜸", rows and "한 번 눌러" in rows[0]["title"], (rows, service("EarService")))
    shot("deaf")
    light()
    launch()
    check("앱을 열면 그 알림이 사라짐", until(lambda: not asks(), 6), asks())
    home()
    dark()
    check("앱을 한 번 열면 다시 들음", waits(True) and not until(asks, 36, 1), asks())
    stop.set()
    time.sleep(1)
    names = sorted(f[:-4] for f in os.listdir(SOUNDS) if f.startswith("call") and f.endswith(".wav"))
    threading.Thread(target=mic, args=[names[0]], daemon=True).start()
    check("그 뒤에 부르면 울림", until(loud, 14, 0.1))
    quiet_again()


@scene("껐을 때")
def off():
    light()
    launch()
    tap(find(rid="row_voice"))
    time.sleep(1)
    check("스위치를 끄면 듣는 일꾼이 사라짐", until(lambda: not service("EarService")["up"], 6) and saved("voice") == "false", saved("voice"))
    tap(find(rid="row_voice"))
    check("다시 켜면 바로 뜸", until(lambda: service("EarService")["front"], 6))


check("죽은 적 없음", not crashes(), crashes()[:1])
finish()
