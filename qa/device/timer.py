from lib import *

QUEUE = "[{key:'leg_press#2',text:'레그프레스 2/3 · 105kg × 10회',rest_sec:60},{key:'leg_press#3',text:'레그프레스 3/3 · 105kg × 10회',rest_sec:60},{key:'plank#1',text:'플랭크 30초',rest_sec:0}]"


def saved():
    raw = shell(f"run-as {APP} cat shared_prefs/workout_timer.xml")
    found = {k: v.replace("&quot;", '"').replace("&amp;", "&") for k, v in re.findall(r'<string name="(\w+)">(.*?)</string>', raw, re.S)}
    return {k: json.loads(v) for k, v in found.items() if v[:1] in "{["}


def actions(notice):
    raw = shell("dumpsys notification --noredact", 60)
    for block in raw.split("NotificationRecord(")[1:]:
        if f"pkg={APP} " in block[:400] and re.search(rf" id={notice}\b", block):
            return re.findall(r'\[\d+\] "(.*?)" ->', block)
    return []


def rest(sec):
    return js("(()=>{const n=Date.now();const t={id:'leg_press#1-'+n,kind:'rest',startedAt:n,endsAt:n+%d,title:'쉬는 시간',next:'레그프레스 2/3 · 105kg × 10회',key:'leg_press#1',date:'2026-12-22',slot:'weekday_strength',queue:%s};AndroidApp.timerStart(JSON.stringify(t));return t.endsAt})()" % (sec * 1000, QUEUE))


def state():
    return json.loads(js("AndroidApp.timerState()") or "{}")


def at(rec, guest_ms):
    return guest_ms / 1000 - gap - rec.first


def judge(name, x, end, tolerance=0.45):
    ticks = [p for p in pips(x, 880) if end - 6.5 < p[0] < end + 1]
    long = [p for p in pips(x, 1320) if end - 6.5 < p[0] < end + 1.5]
    late = round(long[0][0] - end, 2) if long else None
    steps = [round(b[0] - a[0], 2) for a, b in zip(ticks, ticks[1:])]
    ok = len(ticks) == 5 and len(long) == 1 and abs(late) <= tolerance and all(0.95 <= s <= 1.05 for s in steps) and 0.45 < long[0][1] < 0.75
    return check(name, ok, f"삑 {len(ticks)}번 간격 {steps}, 끝소리 {long}, 예정보다 {late}초")


def home():
    shell("input keyevent 3")


def front():
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(1)


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
gap = clock_gap()
info("시계 차이", round(gap, 3))
info("소리 규제", shell("cmd audio set-enable-hardening enable") or "켬")
info("설치", adb("install", "-r", "-g", "app.apk", timeout=180))
info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))
shell("logcat -c")
front()
page = until(lambda: [x for x in log("page")], 60)
check("앱 화면이 열리고 다리가 보임", page and page[0]["bridge"] == "function", page and page[0].get("info"))
time.sleep(3)
home()
time.sleep(1)
front()
time.sleep(1)
shot("t00_first")
later = find("나중에")
check("처음 한 번 '헤이 어니스트' 안내가 뜸", later is not None, texts()[:4])
tap(later)

shell("am start -n com.honestfamily.player/.PlayerActivity --ei hz 300")
time.sleep(4)
front()
rec = Recorder()
time.sleep(1.2)
end = rest(17)
shell("am start -n com.honestfamily.player/.PlayerActivity")
time.sleep(5)
focus = shell("dumpsys window | grep mCurrentFocus")
time.sleep(max(0, end / 1000 - gap + 0.9 - time.time()))
shot("t01_heads_up")
time.sleep(max(0, end / 1000 - gap + 3.2 - time.time()))
x = rec.stop("t01_watching")
e = at(rec, end)
check("영상 앱이 앞에 있음", "player" in focus, focus)
judge("영상 보는 중에도 5초 전부터 소리", x, e)
tone = level(x, 300)
part = lambda a, b: float(np.median(tone[int(a * 100):int(b * 100)])) if b * 100 < len(tone) else -1
info("영상 소리 크기 (앞·카운트 중·뒤)", [round(part(e - 9, e - 6)), round(part(e - 4.7, e - 0.3)), round(part(e + 2, e + 3))])
check("카운트 동안 영상 소리가 작아졌다가 돌아옴", part(e - 4.7, e - 0.3) < part(e - 9, e - 6) * 0.7 and part(e + 2, e + 3) > part(e - 9, e - 6) * 0.8)
info("영상 앱이 받은 신호", shell("logcat -d -s QaPlayer | tail -8"))
info("소리 규제 기록", shell("logcat -d | grep -i AudioHardening | tail -5"))
time.sleep(0.8)
rows = notices()
check("끝나면 다음에 할 것이 알림으로 뜸", any(r["id"] == "2920" and "휴식 끝" in r["title"] for r in rows), rows)

shell("cmd statusbar expand-notifications")
time.sleep(1.5)
shot("t03_shade_turn")
done = find("했어요")
if check("알림에 '했어요' 단추가 있음", done, texts()[:12]):
    begin = int(time.time() * 1000)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", done["bounds"]))
    info("했어요 자리", done["bounds"])
    pad, y = x2 - x1 - 102, (y1 + y2) // 2
    MINUS, PLUS, SKIP = (x1 + (76 + pad) // 2, y), (x1 + (76 + pad) * 3 // 2, y), (x1 + (76 + pad) * 2 + (136 + pad) // 2, y)
    tap(done)
    timer = until(lambda: any(r["id"] == "2919" for r in notices()), 6)
    check("'했어요'를 누르면 다음 휴식이 바로 시작됨", timer, notices())
    sent = until(lambda: log("live", begin), 10)
    check("체크가 서버로 감", sent and "leg_press#2" in sent[0]["body"]["state"]["checks"], sent and sent[0]["body"])
    time.sleep(2.5)
    shot("t04_shade_running")
    rows = actions("2919")
    check("알림에 −5초·+5초·건너뛰기가 있음", rows == ["−5초", "+5초", "건너뛰기"], rows)
    left = lambda: (saved().get("timer") or {}).get("endsAt", 0)
    a = left()
    shell("input tap %d %d" % PLUS)
    time.sleep(1.2)
    b = left()
    check("알림의 +5초를 누르면 5초 늘어남", b - a == 5000, [PLUS, (b - a) / 1000])
    shell("input tap %d %d" % MINUS)
    time.sleep(1.2)
    c = left()
    check("알림의 −5초를 누르면 5초 줄어듦", c - b == -5000, [MINUS, (c - b) / 1000])
    shot("t04_shade_adjusted")
    shell("input tap %d %d" % SKIP)
    time.sleep(1.5)
    check("건너뛰기를 누르면 타이머가 닫힘", not any(r["id"] == "2919" for r in notices()), [SKIP, notices()])
    shot("t04_shade_skipped")
shell("cmd statusbar collapse")

front()
now = state()
check("웹이 읽는 상태에 체크가 들어 있음", any(c["key"] == "leg_press#2" for c in now.get("checks", [])) and now.get("timer") is None, json.dumps(now, ensure_ascii=False)[:300])
check("앱이 웹에 알려 줌(hf:timer)", len(log("hf:timer")) > 2, len(log("hf:timer")))

rec = Recorder()
time.sleep(1)
end = rest(30)
time.sleep(0.5)
js("AndroidApp.timerAdjust(-5)"); js("AndroidApp.timerAdjust(-5)"); js("AndroidApp.timerAdjust(-5)"); js("AndroidApp.timerAdjust(5)")
now = state()
shorter = now["timer"]["endsAt"]
check("-5 세 번 +5 한 번이면 10초 줄어듦", shorter == end - 10000, (end - shorter) / 1000)
js("location.href='/manuals'")
time.sleep(max(0, shorter / 1000 - gap + 1.5 - time.time()))
judge("다른 메뉴로 옮겨도 소리", rec.stop("t05_other_menu"), at(rec, shorter))

rec = Recorder()
time.sleep(1)
end = rest(8)
time.sleep(4.2)
js("AndroidApp.timerAdjust(5)")
time.sleep(max(0, end / 1000 + 5 - gap + 1.8 - time.time()))
x = rec.stop("t06_plus_in_countdown")
e = at(rec, end + 5000)
judge("카운트 중에 +5를 누르면 다시 5초부터", x, e)

rec = Recorder()
time.sleep(1)
rest(12)
time.sleep(1)
js("AndroidApp.timerAdjust(-5)")
js("AndroidApp.timerAdjust(-5)")
time.sleep(2)
x = rec.stop("t07_minus_to_end")
check("-5로 0이 되면 끝소리만", len(pips(x, 1320)) == 1 and len(pips(x, 880)) <= 1, [pips(x, 880), pips(x, 1320)])

rec = Recorder()
time.sleep(1)
start = js("(()=>{const n=Date.now();AndroidApp.timerStart(JSON.stringify({id:'bike-'+n,kind:'phases',startedAt:n,name:'인터벌',next:'정리',date:'2026-12-22',slot:'saturday_vo2',phases:[{key:'a#1',label:'빠르게',seconds:10,hard:true},{key:'a#2',label:'천천히',seconds:8,hard:false},{key:'a#3',label:'빠르게',seconds:9,hard:true}]}));return n})()")
home()
time.sleep(4)
shell("cmd statusbar expand-notifications")
time.sleep(1.2)
shot("t08_shade_phases")
shell("cmd statusbar collapse")
time.sleep(max(0, start / 1000 + 27 - gap + 2 - time.time()))
x = rec.stop("t08_phases")
s = at(rec, start)
long = [round(p[0] - s, 2) for p in pips(x, 1320)]
ticks = [round(p[0] - s, 2) for p in pips(x, 880)]
check("구간 운동은 구간마다 5초 세고 끝소리", len(long) == 3 and len(ticks) == 15 and all(abs(a - b) < 0.45 for a, b in zip(long, [10, 18, 27])), [ticks, long])

front()
rec = Recorder()
time.sleep(1)
end = rest(24)
home()
shell("dumpsys battery unplug; input keyevent 223; cmd deviceidle force-idle deep")
info("잠든 상태", shell("cmd deviceidle get deep; dumpsys power | grep mWakefulness= | head -1").replace("\n", " "))
time.sleep(max(0, end / 1000 - gap + 1.6 - time.time()))
judge("화면을 끄고 폰이 깊이 잠들어도 소리", rec.stop("t09_doze"), at(rec, end))
shell("cmd deviceidle unforce; dumpsys battery reset; input keyevent 224; wm dismiss-keyguard")

adb("root")
time.sleep(3)
boot_wait()
front()
time.sleep(1)
rec = Recorder()
time.sleep(1)
end = rest(22)
home()
time.sleep(1.5)
pid = shell(f"pidof {APP}")
shell(f"kill -9 {pid}")
back = until(lambda: shell(f"pidof {APP}") not in ("", pid), 15)
info("다시 켜지는 데", back)
time.sleep(max(0, end / 1000 - gap + 1.6 - time.time()))
judge("앱이 강제로 꺼져도 이어서 소리", rec.stop("t10_killed"), at(rec, end))
info("메모리", memory())
finish()
