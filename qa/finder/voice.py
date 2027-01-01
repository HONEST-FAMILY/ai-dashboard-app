from kit import *


def listening():
    raw = shell("dumpsys audio | sed -n '/RecordActivityMonitor dump/,/^$/p'")
    now = raw.split("Events log")[0]
    return APP in now or "(running)" in shell(f"cmd appops get {APP} RECORD_AUDIO")


def waits(on, seconds=32):
    return until(lambda: listening() == on, seconds, 0.5) is not None


def quiet_again():
    if loud():
        quit_ring()
    time.sleep(16)
    light()
    dark()
    return waits(True)


def called(name, tries=3):
    long = len(load(SOUNDS + name + ".wav")) / RATE
    for turn in range(1, tries + 1):
        stop = threading.Event()
        began = time.time()
        voice = threading.Thread(target=mic, args=[name, 16000, stop], daemon=True)
        voice.start()
        went = until(loud, long + 4, 0.1)
        took = round(time.time() - began - long, 1)
        stop.set()
        voice.join(5)
        if went:
            return turn, took
    return 0


def holes(since):
    return int(shell(f"logcat -d -T '{since}' | grep -cE 'late delivering frames|pcm_readi? failed'", 60) or 0)


def rings_when_called(name, said):
    since = shell("date '+%m-%d %H:%M:%S.000'")
    went = called(name)
    broken = 0 if went else holes(since)
    if broken > 20:
        info(said + " — 가상 폰 마이크가 끊겨 못 봄", broken)
    else:
        check(said, went, (went, broken))
    if went:
        check("울리면 '찾았어요' 화면도 뜸", until(lambda: top() == "FoundActivity", 6, 0.3), top())
    return went


CALLS = sorted(f[:-4] for f in os.listdir(SOUNDS) if f.startswith("call") and f.endswith(".wav"))


API = start(korean=False)
ready(voice=True)
shell(f"appops set {APP} AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore")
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
    for name in CALLS:
        went = rings_when_called(name, f"두 번 이어 부르면 울림: {name}")
        rec = Recorder()
        time.sleep(5)
        x = rec.stop(name)
        if name.endswith("1") and went:
            level("불러서 울린 소리도 크게 들림", decibel(x, 3, 4.5) > -12, decibel(x, 3, 4.5))
            check("꺼져 있던 화면에 '찾았어요'가 뜸", top() == "FoundActivity", top())
            shot("voice")
        check("울린 뒤 조금 쉬었다 다시 들음", quiet_again())


@scene("텔레비전과 이야기")
def talk():
    for name in sorted(f[:-4] for f in os.listdir(SOUNDS) if f.startswith(("once", "talk")) and f.endswith(".wav")):
        if not listening():
            quiet_again()
        mic(name)
        check(f"{'한 번만 부르면' if name.startswith('once') else '딴 이야기에는'} 안 울림: {name}", not until(loud, 3, 0.2))
        time.sleep(11)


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
    normal()
    dark()
    check("폰 소리를 켜면 마이크를 닫음", waits(False, 30), (ringer(), awake()))
    hush("vibrate")
    check("다시 무음이면 다시 들음", waits(True))


@scene("오래 자는 폰")
def asleep():
    shell("dumpsys deviceidle force-idle deep")
    time.sleep(3)
    check("깊이 잠든 폰도 계속 듣고 있음", listening())
    rings_when_called(CALLS[0], "깊이 잠든 폰도 부르면 울림")
    shell("dumpsys deviceidle unforce")
    quiet_again()


def hissing():
    stop = threading.Event()
    hiss = np.random.default_rng(2).normal(0, 40, 60 * 16000).astype(np.int16)
    threading.Thread(target=feed, args=["hiss", hiss, 16000, stop], daemon=True).start()
    return stop


@scene("앱이 죽었다 살아났을 때")
def revived():
    if not listening():
        quiet_again()
    shell(f"kill -9 $(pidof {APP})")
    back = waits(True, 40)
    went = called(CALLS[0]) if back else 0
    rows = [] if went else until(asks, 45, 1)
    check("앱이 죽었다 살아나도 부르면 울리거나, 못 들으면 눌러 달라고 알림", went or rows, (back, went, rows))
    quiet_again()


@scene("마이크가 막혔을 때")
def blocked():
    if not listening():
        quiet_again()
    since = shell("date '+%m-%d %H:%M:%S.000'")
    stop = hissing()
    still = until(lambda: not asks(), 12, 1) and not until(asks, 36, 1)
    broken = 0 if still else holes(since)
    if broken > 20:
        info("마이크에 소리가 들어오면 눌러 달라는 알림이 없음 — 가상 폰 마이크가 끊겨 못 봄", broken)
    else:
        check("마이크에 소리가 들어오면 눌러 달라는 알림이 없음", still, (asks(), broken))
    stop.set()
    time.sleep(1)
    shell("cmd sensor_privacy enable 0 microphone")
    stop = hissing()
    rows = until(asks, 50, 1)
    check("마이크가 막히면 한 번 눌러 달라는 알림이 뜸", rows and "한 번 눌러" in rows[0]["title"], (rows, shell("dumpsys sensor_privacy | head -30")[-300:]))
    shot("deaf")
    stop.set()
    shell("cmd sensor_privacy disable 0 microphone")
    light()
    launch()
    check("앱을 열면 그 알림이 사라짐", until(lambda: not asks(), 6), asks())
    home()
    dark()
    check("앱을 한 번 열면 다시 들음", waits(True))
    rings_when_called(CALLS[0], "그 뒤에 부르면 울림")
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
