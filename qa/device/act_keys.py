from act import *

start()


@part
def next_song():
    a = flow("다음 곡", key("next"))
    check("대화 중에 '다음 곡'을 누르면 곡이 한 번만 바뀜", a["result"] == ["ok"] and [s[0] for s in a["songs"]] == ["song 1"] and a["pressed"] == ["pressed next"], a["songs"])
    check("대화가 끝나면 바뀐 곡이 나옴", a["last"] == "sounding 1" and a["tones"] and a["tones"][-1][0] == 1, a["tones"])
    check("부를 때 음악이 나오고 있었다는 것을 앎", "music true" in a["moves"] and "next" in a["moves"], a["moves"])
    b = flow("소리 자리를 놓고 나서 다음 곡", key("next"), first="give")
    info("비교", {"누르고 놓기: 놓은 때부터 새 곡까지(ms)": [s for s in a["sounds"] if s[0] == "sounding 1"], "놓고 누르기": b["sounds"], "놓고 누르면 옛 곡이 들린 구간": [t for t in b["tones"] if t[0] == 0]})
    check("놓고 나서 눌러도 결국 다음 곡이 나옴", b["last"] == "sounding 1", b["last"])


@part
def will_not_resume():
    a = flow("이어 틀지 않는 앱에서 다음 곡", key("next"), style="stay", wait=7)
    check("돌려받아도 이어 틀지 않는 앱이면 폰이 재생을 한 번 눌러 줌", a["last"] == "sounding 1" and a["pressed"] == ["pressed next", "pressed play"], [a["pressed"], a["sounds"]])
    b = flow("말이 길어질 때 이어 틀지 않는 앱에서 다음 곡", key("next"), style="stay", linger=5, wait=5)
    check("말이 끝나기 전에는 재생을 누르지 않음", b["last"] == "sounding 1" and b["pressed"] == ["pressed next", "pressed play"] and b["sounds"] and min(at for _, at in b["sounds"]) > 0, [b["pressed"], b["sounds"], b["given"]])


@part
def grabs_at_once():
    a = flow("누르자마자 소리를 내는 앱에서 다음 곡", key("next"), style="grab")
    check("누르자마자 소리를 내는 앱에서도 다음 곡이 한 번만", a["last"] == "sounding 1" and a["pressed"] == ["pressed next"], [a["pressed"], a["sounds"]])


@part
def previous_song():
    a = flow("이전 곡", key("previous"), position=500)
    check("이전 곡", a["result"] == ["ok"] and a["last"] == "sounding 2" and len(a["pressed"]) == 1, a["pressed"])


@part
def stopping():
    a = flow("멈춰", key("pause"))
    check("'멈춰' 뒤에는 대화가 끝나도 음악이 안 나옴", a["result"] == ["ok"] and a["last"] == "quiet" and not a["sounds"], [a["pressed"], a["sounds"]])
    b = flow("멋대로 이어 트는 앱에서 멈춰", key("pause"), style="stubborn", wait=7)
    check("멋대로 이어 트는 앱이면 폰이 한 번 더 멈춤", b["last"] == "quiet", [b["pressed"], b["sounds"]])


@part
def play_again():
    a = flow("멈춘 음악 다시 틀기", key("play"), silent=True)
    check("멈춰 있던 음악이 나옴", a["result"] == ["ok"] and a["last"] == "sounding 0" and a["pressed"] == ["pressed play"], [a["pressed"], a["sounds"]])
    check("음악이 안 나오고 있었으면 '틀어 줘'만 폰이 스스로 함", "play" in a["moves"] and "next" not in a["moves"], a["moves"])


def volume(name, **more):
    shell("cmd audio set-volume 3 6")
    time.sleep(0.4)
    before = loudness()
    one = do({"act": "volume", "by": 20}, **more)
    raised = ended(one)
    high = loudness()
    two = do({"act": "volume", "to": 10}, **more)
    lowered = ended(two)
    low = loudness()
    check(f"{name}: 소리 크기를 올리고 내림", raised == ["ok"] and lowered == ["ok"] and low < before < high, [before, high, low, did(one), did(two)])


def press(name, **more):
    tune()
    time.sleep(1)
    one = do(key("next"), **more)
    got = did(one)
    went = gone(one)
    song = until(lambda: music(went, "song 1"), 4, 0.1)
    check(f"{name}: 다음 곡", song and [r["result"] for r in got] == ["ok"], [song and song[0][1] - went, got])


@part
def volume_heard():
    shell("cmd audio set-volume 3 5")
    tune()
    rec = Recorder()
    time.sleep(2)
    do({"act": "volume", "by": 30})
    time.sleep(2)
    x = rec.stop("volume_heard")
    lines = level(x, 300, 0.05, 0.05)
    first, last = float(np.median(lines[10:30])), float(np.median(lines[-44:-26]))
    check("소리 크기를 올리면 들리는 소리도 커짐", last > first * 1.3, [round(first), round(last)])


@part
def service_on():
    press("듣기 켜짐, 화면 켜짐")
    volume("듣기 켜짐, 화면 켜짐")


@part
def locked_dark():
    lock()
    check("잠기고 화면이 꺼짐", locked() and not screen_on())
    press("듣기 켜짐, 화면 꺼지고 잠김")
    volume("듣기 켜짐, 화면 꺼지고 잠김")
    a = flow("잠긴 채 다음 곡", key("next"))
    check("잠긴 채 대화해도 다음 곡이 나옴", a["last"] == "sounding 1" and a["result"] == ["ok"], a["last"])
    check("화면은 꺼진 채 그대로", locked() and not screen_on())
    no_lock()


@part
def without_service():
    check("듣기를 끔", switch_off())
    time.sleep(3)
    press("듣기 꺼짐, 화면 켜짐", hold="yes")
    shell("cmd audio set-volume 3 6")
    shut = do({"act": "volume", "by": 20}, hold="yes")
    check("듣기 꺼짐: 소리 크기는 폰이 막아 failed 로 답함(바꾼 척하지 않음)", ended(shut) == ["failed"] and loudness() == 6, [did(shut), loudness()])
    access(True)
    volume("듣기 꺼짐, 알림 접근 켜짐(그 앱에 직접)", hold="yes")
    lock()
    press("듣기 꺼짐, 화면 꺼지고 잠김", hold="yes")
    volume("듣기 꺼짐, 화면 꺼지고 잠김, 알림 접근 켜짐", hold="yes")
    access(False)
    no_lock()
    switch_on_again()


@part
def no_player():
    no_music()
    one = do(key("play"))
    check("재생기가 없으면 '틀어 줘'는 없다고 답함", ended(one) == ["no_session"], did(one))
    two = do(key("next"))
    info("재생기가 없을 때 '다음 곡' (알림 접근 꺼짐)", did(two))
    three = do({"act": "playing"})
    check("알림 접근이 꺼져 있으면 곡 이름은 not_allowed", ended(three) == ["not_allowed"], did(three))


@part
def many():
    tune()
    time.sleep(1)
    one = do({"act": "volume", "to": 60}, key("next"), key("next"), [key("nothing"), {"act": "say", "text": "됐어요"}], {"act": "mystery"})
    got = did(one)
    check("여러 동작을 차례로 하고, 안 되는 것은 다음 것을 해 봄", [(r["try"], r["result"]) for r in got] == [(0, "ok"), (0, "ok"), (0, "ok"), (1, "ok"), (0, "failed")] and told(one + ".said") == "됐어요", [got, told(one + ".said")])
    check("두 번 누르면 두 곡 넘어감", [w for w, _ in music(gone(one), "song ")] == ["song 1", "song 2"], music(gone(one)))


problems()
finish()
