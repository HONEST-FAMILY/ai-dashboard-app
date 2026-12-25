from act import *

start()


def live():
    raw = shell("dumpsys notification | sed -n '/Live notification listeners/,/Snoozed notification listeners/p'")
    return "ChatNotificationListener" in raw


def seen():
    got = ask("read")
    found = re.match(r"listener (\w+) kept (\d+) seen (\d+)", got)
    return (found[1] == "true", int(found[2]), int(found[3])) if found else (got, -1, -1)


def letter(text):
    adb("emu", "sms", "send", "01055556666", text)
    return until(lambda: "messaging" in shell("dumpsys notification --noredact | grep 'NotificationRecord('"), 25, 1)


@part
def only_titles():
    check("처음에는 수집기가 꺼져 있고 알림 접근도 없음", "titles" not in able().get("can", ""), able())
    ask("titles")
    access(True)
    can = able().get("can", "")
    check("알림 접근을 켜면 서버로 보내는 값에 titles 가 들어감", "titles" in can.split(","), can)
    check("알림을 받는 일꾼은 붙어 있지 않음", not live() and seen()[0] is False, [live(), seen()])
    shown = letter("See you at three")
    time.sleep(4)
    now = seen()
    check("노래 제목 때문에 켰을 때는 문자 알림이 와도 읽지도 모으지도 않음", shown and now == (False, 0, 0), [shown, now])
    tune()
    time.sleep(1)
    one = do({"act": "playing"})
    check("일꾼이 안 붙어 있어도 노래 제목은 읽힘", ended(one) == ["ok"] and told(one + ".said") == "가수 하나의 첫째 노래예요", [did(one), told(one + ".said")])
    kill_app()
    wake_app()
    again = letter("Second letter")
    time.sleep(4)
    now = seen()
    check("앱이 다시 켜져도 읽지 않음", again and now == (False, 0, 0) and not live(), [now, live()])


@part
def collector():
    ask("collect", on="yes")
    on = until(lambda: seen()[0] is True, 12, 0.5)
    letter("Third letter")
    time.sleep(4)
    now = seen()
    check("대표가 수집기를 켜면 그때부터 읽고 모음", on and now[1] > 0 and now[2] > 0, now)
    ask("collect", on="no")
    off = until(lambda: seen()[0] is False, 12, 0.5)
    kept = seen()[1]
    letter("Fourth letter")
    time.sleep(4)
    check("수집기를 끄면 다시 안 읽음", off and seen()[1] == kept and seen()[2] == 0 and not live(), [seen(), kept, live()])


@part
def next_and_back():
    a = flow("제목 켜짐, 다음 곡", key("next"))
    check("바뀐 것을 보고 ok", a["result"] == ["ok"] and [s[0] for s in a["songs"]] == ["song 1"] and a["last"] == "sounding 1" and a["pressed"] == ["pressed next"], [a["songs"], a["ms"]])
    b = flow("곡 바뀌는 데 1.8초 걸리는 앱에서 다음 곡", key("next"), slow=1800, wait=7)
    check("늦게 바뀌는 앱에서도 두 번 넘기지 않음", b["result"] == ["ok"] and [s[0] for s in b["songs"]] == ["song 1"] and b["last"] == "sounding 1", [b["songs"], b["pressed"], b["ms"]])
    c = flow("오래 들은 곡에서 이전 곡", key("previous"), position=20000, wait=6)
    check("처음으로만 돌아가는 앱이면 한 번 더 눌러 앞 곡이 나옴", c["result"] == ["ok"] and [s[0] for s in c["songs"]] == ["song 2"] and c["last"] == "sounding 2", [c["pressed"], c["songs"], c["ms"]])
    d = flow("막 시작한 곡에서 이전 곡", key("previous"), position=300, wait=6)
    check("바로 앞 곡으로 가는 때에는 한 번만 누름", len([p for p in d["pressed"] if "previous" in p]) == 1 and d["last"] == "sounding 2", [d["pressed"], d["ms"]])
    e = flow("다음 곡이 안 되는 앱", key("next"), style="deaf", wait=5)
    check("눌러도 안 바뀌면 failed", e["result"] == ["failed"] and not e["songs"], [e["result"], e["pressed"], e["ms"]])


@part
def by_session():
    tune()
    time.sleep(1)
    since = up()
    one = do({"act": "session", "app": MUSIC, "do": "pause"})
    check("그 앱만 멈춤", ended(one) == ["ok"] and playing(since) == "quiet", did(one))
    two = do({"act": "session", "app": MUSIC, "do": "play"})
    check("그 앱을 다시 틂", ended(two) == ["ok"] and playing(since) == "sounding 0", did(two))
    three = do({"act": "session", "do": "next"})
    check("앱을 안 정해도 나오고 있는 앱에서 다음 곡", ended(three) == ["ok"] and playing(since) == "sounding 1", did(three))
    time.sleep(4)
    four = do({"act": "session", "app": MUSIC, "do": "restart"})
    check("처음부터 다시", ended(four) == ["ok"] and music(gone(four), "seek 0"), [did(four), music(gone(four))])
    five = do({"act": "session", "app": "com.spotify.music", "do": "next"})
    check("그 앱이 없으면 no_session", ended(five) == ["no_session"], did(five))
    six = do({"act": "session_search", "app": MUSIC, "query": "가을 노래"})
    check("재생 자리에서 찾아 틀기", ended(six) == ["ok"] and music(gone(six), "search 가을 노래") and playing(since) == "sounding 2", [did(six), music(gone(six))])


@part
def values():
    tune()
    time.sleep(1)
    talk(True)
    time.sleep(0.5)
    rows = [able() for _ in range(5)]
    talk(False)
    check("서버로 보낼 값", rows[-1].get("acts") == "1" and rows[-1].get("music_app") == MUSIC and rows[-1].get("music_on") == "1" and "youtube" in rows[-1].get("apps", ""), rows[-1])
    check("0.05초 안에 끝남", max(r["took_us"] for r in rows) < 50000, [r["took_us"] for r in rows])
    said = shell("logcat -d | grep -E 'HonestVoice|HonestTrace|HonestAct' | grep -c '노래'")
    check("곡 이름이 앱 기록에 남지 않음", said.strip() in ("", "0"), said)


@part
def nothing_playing():
    no_music()
    check("틀어 둔 앱이 없으면 no_session", [ended(do(one)) for one in (key("next"), key("pause"), {"act": "playing"}, {"act": "session", "do": "next"})] == [["no_session"]] * 4)
    check("음악 앱 이름도 안 보냄", "music_app" not in able(), able())
    access(False)
    check("알림 접근을 끄면 not_allowed", [ended(do(one)) for one in ({"act": "playing"}, {"act": "session", "do": "next"}, {"act": "session_search", "app": MUSIC, "query": "a"})] == [["not_allowed"]] * 3)
    check("can 에서도 빠짐", "titles" not in able().get("can", ""), able().get("can"))


problems()
finish()
