from chat import *

begin(os.environ.get("QA_APK", "app.apk"))
info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))
LISTENING = ("waiting", "resting", "off")


def behind(name, stop=None):
    t = threading.Thread(target=mic, args=[name], kwargs={"stop": stop}, daemon=True)
    t.start()
    return t


def by_tv():
    for time_ in range(1, 6):
        stop = threading.Event()
        tv = behind("tv_calls", stop)
        if until(lambda: phase() not in LISTENING, 5.5, 0.05):
            info("텔레비전 소리에 켜짐", f"{time_}번째")
            return tv, True
        stop.set()
        tv.join(10)
        time.sleep(1.3)
    return tv, False


def video(*more):
    shell("logcat -c")
    shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300 " + " ".join(more))
    time.sleep(2.5)
    home()
    time.sleep(1)


def no_video():
    shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")
    time.sleep(1.5)


def signals():
    return re.findall(r"QaPlayer.*?: (.+)", shell("logcat -d -s QaPlayer"))


def quiet_after(t, start, end):
    return [(at, n) for at, n, _ in t.heard if start + 0.3 < at < end and n not in ("ready", "working")]


def by_itself(name, where, dark_phone=False):
    t = Chat(name, "empty", "answer")
    since = t.since
    before = notices()
    tv, came = by_tv()
    t.mark("저 혼자 켜짐")
    lights = []
    until(lambda: lights.append(awake()) or phase() in LISTENING, 45, 0.2)
    t.mark("끝남")
    took = round(t.at("끝남") - t.at("저 혼자 켜짐"), 1)
    left = [r for r in notices() if r["id"] != "2930" and r["title"] and r not in before] if not dark_phone else []
    tv.join(70)
    time.sleep(2)
    woke, passed = wakes(since), skips(since)
    first = talks(since)
    t.mark("진짜로 부르기 시작")
    t.call()
    t.say("today")
    t.end()
    check(f"{where} 텔레비전 소리에 켜졌다가 말이 없으면 소리 없이 끝남", came and first and first[0].get("quiet") is True and not quiet_after(t, t.at("저 혼자 켜짐") - 3, t.at("진짜로 부르기 시작")), [t.heard, first])
    check(f"{where} 텔레비전이 계속 떠들어도 곧 끝남", came and took < 20, f"켜지고 {took}초 만에 끝남, 들은 시간 {first and first[0].get('heard_s')}초")
    check(f"{where} 바로 다시 켜지지 않음", len(woke) == 1, woke)
    check(f"{where} 걸러 낸 부름이 까닭과 점수로 기록됨", [s for s in passed if s["why"] == "calm_down" and max(s["score"], s["check"] or 0) >= 36], passed)
    real = t.at("진짜로 부르기 시작")
    check(f"{where} 그 사이에도 진짜로 부르면 답함", "say_answer" in t.said and len([at for at in t.times("ready") if at > real]) == 1, t.heard)
    info(f"{where} 텔레비전 소리에 켜졌을 때 낸 소리", [one for one in t.heard if one[0] < real])
    if dark_phone:
        check(f"{where} 저 혼자 켜졌을 때 화면이 안 켜짐", lights and not any(lights), lights)
    else:
        check(f"{where} 카드나 알림이 안 남음", not left, left)
    info("기록", [woke, passed, first])
    return t


@scene
def at_home():
    by_itself("s1_home", "홈에서")


@scene
def screen_off():
    dark()
    by_itself("s2_dark", "화면을 끈 채", True)
    unlock()


@scene
def on_lock():
    lock()
    by_itself("s3_locked", "잠긴 채", True)
    no_lock()


@scene
def polite_video():
    video()
    t = Chat("s4_video", "answer")
    t.call()
    t.say("today")
    t.end()
    time.sleep(1.5)
    heard_ = signals()
    row = wakes(t.since)
    check("폰에서 영상이 나오는 중에 부르면 답함", "ready" in t.said and "say_answer" in t.said, t.said)
    check("영상은 듣는 동안 멈췄다가 다시 나옴", "focus -2" in heard_ and heard_[-1] == "focus 1", heard_)
    check("그때 영상이 나오고 있었다고 기록됨", row and row[0]["playing"] == "media" and row[0]["out"] == "speaker" and row[0]["music"] > 0 and row[0]["rule"] in ("normal", "strict"), row)
    no_video()


@scene
def stubborn_video():
    video("--ez", "stubborn", "true", "--ei", "loud", "250")
    t = Chat("s5_stubborn", "answer")
    t.call("call_over_tv")
    t.wait("hearing")
    began = t.rec.now() + 0.3
    time.sleep(0.3)
    tv = behind("near_tv")
    until(lambda: phase() != "hearing", 60, 0.05)
    t.mark("듣기 끝")
    held = round(t.at("듣기 끝") - began - 4.46, 2)
    t.wait("answering", seconds=12)
    tv.join(60)
    t.end()
    check("안 멈추는 영상이 나오는 중에 불러도 답함", "ready" in t.said and "say_answer" in t.said, t.said)
    check("영상 소리가 섞여도 말을 마치면 곧 알아들음", held < 5, f"말이 끝나고 {held}초")
    info("기록", [wakes(t.since), talks(t.since), signals()])
    by_itself("s6_stubborn_itself", "안 멈추는 영상이 나올 때")
    no_video()


@scene
def video_and_dark():
    video()
    dark()
    t = Chat("s7_video_dark", "answer")
    t.call("wake2")
    t.say("today")
    t.end()
    check("화면을 끄고 소리만 나올 때 불러도 답함", "ready" in t.said and "say_answer" in t.said, t.said)
    unlock()
    no_video()


errors()
finish()
