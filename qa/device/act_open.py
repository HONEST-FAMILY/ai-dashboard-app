from act import *

start()
SETTINGS = "com.android.settings"


def other_app():
    shell("am start -a android.settings.SETTINGS")
    until(lambda: SETTINGS in top(), 8, 0.3)


def opened(since, part=""):
    return [row for row in music(since, "opened") if part in row[0]]


def open_note(seconds=0):
    look = lambda: [r for r in notices() if r["id"] == "2960"]
    return (until(look, seconds, 0.4) if seconds else look()) or []


def tap_note(title):
    shell("cmd statusbar expand-notifications")
    time.sleep(1.5)
    shot("open_note_" + str(asked[0]))
    return tap(find(title))


LINK = {"act": "open", "url": "qamusic:second", "app": MUSIC}


@part
def not_allowed_yet():
    overlay(False)
    other_app()
    since = up()
    one = do(LINK)
    got = ended(one)
    time.sleep(1.5)
    check("다른 앱을 쓰는 중이고 허락이 없으면 blocked", got == ["blocked"] and SETTINGS in top() and not opened(since), [did(one), top()])
    rows = open_note(5)
    check("누르면 열리는 알림이 뜸", rows and rows[0]["title"] == "시험 뮤직 열기", rows)
    check("알림을 누르면 열림", tap_note("시험 뮤직 열기") and until(lambda: opened(since, "qamusic:second"), 6, 0.3) and MUSIC in top(), [opened(since), top()])
    check("누른 알림은 사라짐", until(lambda: not open_note(), 5, 0.5) is not None, open_note())
    other_app()
    since = up()
    best = do([{"act": "session_search", "app": MUSIC, "query": "가을"}, LINK, {"act": "launch", "app": MUSIC}, {"act": "open", "url": "https://www.google.com/"}])
    got = [(r["try"], r["result"]) for r in did(best)]
    rows = open_note(5)
    check("여는 길이 여럿이어도 막히면 가장 앞의 것이 알림에 남음", got == [(1, "blocked")] and len(rows) == 1 and tap_note("시험 뮤직 열기") and until(lambda: opened(since, "qamusic:second"), 6, 0.3), [got, rows, opened(since)])
    other_app()
    two = do({"act": "launch", "names": ["그런앱", "시험뮤직"]})
    check("앱 열기도 허락이 없으면 blocked", ended(two) == ["blocked"], did(two))
    shell(f"am start -n {APP}/.MainActivity")
    until(lambda: APP in top(), 8, 0.3)
    since = up()
    three = do(LINK)
    check("우리 화면이 앞에 있으면 허락이 없어도 열림", ended(three) == ["ok"] and until(lambda: opened(since), 6, 0.3) and MUSIC in top(), [did(three), top()])


@part
def allowed():
    overlay(True)
    check("허락을 켜면 can 에 overlay", "overlay" in able().get("can", "").split(","), able().get("can"))
    other_app()
    since = up()
    one = do(LINK)
    got = did(one)
    on = until(lambda: opened(since, "qamusic:second"), 6, 0.1)
    check("다른 앱을 쓰는 중에 바로 열림", [r["result"] for r in got] == ["ok"] and on and MUSIC in top(), [got, on and on[0][1] - gone(one), top()])
    check("바로 열리면 알림은 안 남음", not open_note(), open_note())
    home()
    two = do({"act": "launch", "names": ["그런 앱", "시험 뮤직 앱"]})
    check("홈 화면 이름으로 앱을 엶", ended(two) == ["ok"] and until(lambda: MUSIC in top(), 5, 0.3), [did(two), top()])
    home()
    three = do({"act": "launch", "names": ["없는앱"]})
    check("없는 앱이면 no_app", ended(three) == ["no_app"], did(three))
    four = do([{"act": "open", "url": "nflx://title/81", "app": "com.netflix.mediaclient"}, {"act": "launch", "app": "com.netflix.mediaclient"}, LINK])
    check("앞의 것이 안 되면 다음 것을 엶", [(r["try"], r["result"]) for r in did(four)] == [(2, "ok")] and until(lambda: MUSIC in top(), 5, 0.3), did(four))
    home()
    since = up()
    five = do({"act": "play_search", "app": MUSIC, "query": "가을 우체국", "artist": "가수", "title": "가을 우체국 앞에서"})
    row = until(lambda: opened(since, "MEDIA_PLAY_FROM_SEARCH"), 6, 0.2)
    check("재생 검색 요청이 그대로 감", ended(five) == ["ok"] and row and "query=가을 우체국 focus=vnd.android.cursor.item/audio artist=가수" in row[0][0], row)
    home()
    shut = [ended(do({"act": "open", "url": url})) for url in ("tel:01012345678", "sms:01012345678", "intent:#Intent;end", "content://sms", "file:///sdcard/a", "")]
    check("전화, 문자, 파일 주소는 안 엶", shut == [["failed"]] * 6 and "launcher" in top().lower(), [shut, top()])


@part
def from_locked():
    overlay(True)
    lock()
    check("잠김", locked())
    since = up()
    one = do(LINK, when="unlocked", for_s=60)
    time.sleep(4)
    check("잠겨 있는 동안에는 기다림", told(one) is None and not opened(since), told(one))
    unlock()
    at = up()
    row = until(lambda: opened(since, "qamusic:second"), 8, 0.1)
    check("잠금을 풀면 열림", row and ended(one) == ["ok"] and MUSIC in top(), [row and row[0][1] - at, did(one), top()])
    home()
    dark()
    since = up()
    first = do(LINK, when="unlocked", for_s=60)
    time.sleep(1)
    second = do({"act": "open", "url": "qamusic:third", "app": MUSIC}, when="unlocked", for_s=60)
    check("기다리는 동안 다른 것을 시키면 앞의 것은 버림", ended(first, 5) == ["locked"] and told(second) is None, [did(first, 1), told(second)])
    unlock()
    rows = until(lambda: opened(since, "qamusic:third"), 8, 0.2)
    time.sleep(1)
    check("뒤의 것만 열림", rows and not opened(since, "qamusic:second") and ended(second) == ["ok"], opened(since))
    home()
    tune()
    dark()
    first = do(LINK, when="unlocked", for_s=60)
    time.sleep(1.2)
    song = do(key("next"))
    got = did(song)
    took = int((re.search(r"took (\d+)", told(song) or "") or [0, "9999"])[1])
    check("여는 것을 기다리는 동안 '다음 곡'을 시켜도 바로 됨", [r["result"] for r in got] == ["ok"] and took < 400 and ended(first, 3) == ["locked"], [told(song), told(first)])
    no_music()
    for allowed in (True, False):
        overlay(allowed)
        home()
        dark()
        since = up()
        shell(f"am start -n {CARD} --ez watch_only true --ez light true")
        until(lambda: "VoiceTalk" in top(), 6, 0.3)
        time.sleep(1)
        over = [top(), locked()]
        shot(f"card_over_lock_{allowed}")
        shown = do(LINK, for_s=60)
        time.sleep(3)
        waits = told(shown) is None and not opened(since)
        unlock()
        rows = until(lambda: opened(since, "qamusic:second"), 8, 0.2)
        got = ended(shown, 10)
        honest = rows and got == ["ok"] if allowed or got == ["ok"] else got == ["blocked"] and not rows and open_note(3)
        check(f"잠긴 화면 위에 대답 화면이 떠 있어도(표시 허락 {'켜짐' if allowed else '꺼짐'}) 풀 때까지 기다렸다 하고, 답이 사실과 같음", "VoiceTalk" in over[0] and over[1] and waits and honest, [over, waits, rows, told(shown), top()])
    overlay(True)
    home()
    dark()
    since = up()
    late = do([LINK, {"act": "launch", "app": SETTINGS}], for_s=4)
    got = [(r["try"], r["result"]) for r in did(late, 12)]
    check("때를 넘기면 timeout 이고 알림을 남김", got == [(0, "timeout")] and open_note(5), [did(late), open_note()])
    unlock()
    time.sleep(2)
    check("때를 넘긴 것은 저절로 열리지 않음", not opened(since), opened(since))
    check("남겨 둔 알림을 누르면 열림", tap_note("시험 뮤직 열기") and until(lambda: opened(since, "qamusic:second"), 6, 0.3), opened(since))
    home()
    dark()
    five = do({"act": "key", "key": "pause"}, LINK, when="now")
    check("잠긴 채 지금 하라고 하면 음악은 바로, 여는 것은 풀 때까지 기다림", told(five) is None)
    unlock()
    check("풀리면 둘 다 끝남", ended(five, 10)[-1:] == ["ok"], did(five))
    overlay(False)
    home()
    dark()
    six = do(LINK, when="unlocked", for_s=30)
    check("허락이 없으면 잠겨 있어도 바로 알림을 띄움", ended(six, 5) == ["blocked"] and open_note(5), did(six))
    unlock()
    no_lock()


@part
def youtube():
    overlay(True)
    have = shell("pm list packages com.google.android.youtube")
    info("유튜브", [have, shell("dumpsys package com.google.android.youtube | grep -m1 versionName")])
    if "youtube" not in have:
        return
    shell("pm grant com.google.android.youtube android.permission.POST_NOTIFICATIONS")
    home()
    three = do({"act": "open", "url": None, "app": "com.google.android.youtube", "action": "android.intent.action.SEARCH", "extras": {"query": "아이유"}})
    got = ended(three)
    time.sleep(12)
    shot("youtube_search")
    check("주소 없이 찾기 요청으로도 유튜브가 열림", got == ["ok"] and "youtube" in top(), [did(three), top(), texts()[:8]])
    for name, url in (("찾은 화면", "https://www.youtube.com/results?search_query=%EC%95%84%EC%9D%B4%EC%9C%A0"), ("영상", "https://www.youtube.com/watch?v=dQw4w9WgXcQ")):
        home()
        one = do({"act": "open", "url": url, "app": "com.google.android.youtube"})
        got = ended(one)
        time.sleep(3)
        where = top()
        shot("youtube_" + ("results" if "results" in url else "watch") + "_1")
        rec = Recorder()
        time.sleep(14)
        x = rec.stop("youtube_" + ("results" if "results" in url else "watch"))
        shot("youtube_" + ("results" if "results" in url else "watch") + "_2")
        check(f"유튜브 {name} 주소가 유튜브 앱에서 열림", got == ["ok"] and "youtube" in where, [did(one), where])
        info(f"유튜브 {name} 소리와 글", [loud(x, 0, 14), texts()[:14], shell("dumpsys media_session | grep -E 'package=|state=PlaybackState' | head -6")])
    back()


@part
def apps_change():
    app = "com.google.android.youtube"
    if "youtube" not in shell(f"pm list packages {app}"):
        return
    seen = []
    for todo in ("disable-user --user 0", "enable --user 0"):
        shell(f"pm {todo} {app}")
        time.sleep(3)
        talk(True)
        time.sleep(1.2)
        seen.append("youtube" in able().get("apps", "").split(","))
        talk(False)
    check("앱을 지우거나 새로 깔면 다음 말부터 바로 앎", seen == [False, True], seen)


def in_call():
    return "mCallState=2" in shell("dumpsys telephony.registry | grep mCallState")


def hang_up():
    shell("input keyevent 6")
    until(lambda: not in_call(), 8, 0.5)
    time.sleep(1.5)


@part
def calling():
    number = "01055550123"
    one = do({"act": "call", "number": "010-5555-0123", "name": "김대표"})
    got = ended(one)
    on = until(in_call, 12, 0.5)
    time.sleep(1.5)
    check("전화가 걸림", got == ["ok"] and on and number in "".join(texts()).replace("-", "").replace(" ", ""), [did(one), top(), texts()[:6]])
    shot("call")
    hang_up()
    check("끊음", not in_call())
    lock()
    two = do({"act": "call", "number": number, "name": None})
    got = ended(two)
    on = until(in_call, 12, 0.5)
    time.sleep(1.5)
    shot("call_locked")
    check("잠긴 채로도 전화가 걸림", got == ["ok"] and on, [did(two), top(), locked()])
    hang_up()
    no_lock()
    shut = [ended(do({"act": "call", "number": n, "name": ""})) for n in ("119", "112", "02-119", "911", "", None)]
    time.sleep(2)
    check("긴급 번호는 걸지 않음", shut == [["not_allowed"]] * 4 + [["failed"]] * 2 and not in_call(), [shut, in_call()])
    shell(f"pm revoke {APP} android.permission.CALL_PHONE")
    time.sleep(2)
    wake_app()
    three = do({"act": "call", "number": number, "name": ""})
    check("전화 허락이 없으면 not_allowed", ended(three) == ["not_allowed"] and "calls" not in able().get("can", "") and not in_call(), did(three))
    said = shell(f"logcat -d --pid=$(pidof {APP}) | grep -c 5555")
    check("전화번호가 앱 기록에 남지 않음", said.strip() in ("", "0"), said)
    shell(f"pm grant {APP} android.permission.CALL_PHONE")


problems()
finish()
