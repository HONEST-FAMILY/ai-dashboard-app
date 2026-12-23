from lib import *

QUEUE = "[{key:'leg_press#2',text:'레그프레스 2/3 · 105kg × 10회',rest_sec:20},{key:'leg_press#3',text:'레그프레스 3/3 · 105kg × 10회',rest_sec:20},{key:'plank#1',text:'플랭크 30초',rest_sec:0}]"


def rest(sec):
    return js("(()=>{const n=Date.now();const t={id:'leg_press#1-'+n,kind:'rest',startedAt:n,endsAt:n+%d,title:'쉬는 시간',next:'레그프레스 2/3 · 105kg × 10회',key:'leg_press#1',date:'2026-12-22',slot:'weekday_strength',queue:%s};AndroidApp.timerStart(JSON.stringify(t));return t.endsAt})()" % (sec * 1000, QUEUE))


def state():
    return json.loads(js("AndroidApp.timerState()") or "{}")


def front():
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(1)


def checks():
    return [c["key"] for c in state().get("checks", [])]


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "-g", "app.apk", timeout=180))
korean()
shell("logcat -c")
front()
check("앱 화면이 열림", until(lambda: log("page"), 60))
time.sleep(3)
shell("input keyevent 3")
time.sleep(1)
front()
tap(find("나중에"))
time.sleep(1)

rest(4)
time.sleep(5.5)
shell("cmd statusbar expand-notifications")
done = until(lambda: find("세트 완료"), 8, 0.5)
if check("알림에 '세트 완료'가 있음", done, texts()[:12]):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", done["bounds"]))
    x, y = (x1 + x2) // 2, (y1 + y2) // 2
    shell(f"input tap {x} {y}; input tap {x} {y}; input tap {x} {y}")
    time.sleep(3)
    shot("p01_after_triple_tap")
    shell("cmd statusbar collapse")
    front()
    got = checks()
    check("'세트 완료'를 빠르게 세 번 눌러도 한 세트만 체크됨", got.count("leg_press#2") == 1 and "leg_press#3" not in got, got)
    check("그다음 휴식이 흐르고 있음", (state().get("timer") or {}).get("key") == "leg_press#2", state().get("timer"))
js("AndroidApp.timerStop()")
time.sleep(1.5)

js("AndroidApp.timerStart('{')")
js("AndroidApp.timerStart('')")
time.sleep(1.5)
check("엉뚱한 값이 와도 앱이 멈추지 않음", state().get("timer") is None and shell(f"pidof {APP}"), state())

adb("root")
time.sleep(3)
boot_wait()
shell("settings put global auto_time 0")
front()
for name, by in (("한 시간 뒤로", -3600), ("한 시간 앞으로", 3600)):
    rec = Recorder()
    time.sleep(1)
    begin = time.time()
    rest(20)
    asked = time.time()
    time.sleep(4)
    now = int(shell("date +%s"))
    shell(f"date @{now + by}")
    moved = int(shell("date +%s")) - now
    time.sleep(max(0, begin + 20 + 3 - time.time()))
    x = rec.stop("p02_clock_" + ("back" if by < 0 else "ahead"))
    want = begin + 20 - rec.first
    ticks, long = pips(x, 880), pips(x, 1320)
    late = round(long[0][0] - want, 2) if long else None
    check(f"운동 중에 폰 시계가 {name} 가도 제때 울림", len(ticks) == 5 and len(long) == 1 and -0.5 <= late <= asked - begin + 0.6, [f"시계 {moved}초", ticks, long, f"예정보다 {late}초"])
    shell(f"date @{int(shell('date +%s')) - by}")
    time.sleep(1)

rest(600)
time.sleep(1)
shell("input keyevent 3")
time.sleep(1)
info("예비 알람", shell(f"dumpsys alarm | grep -A3 {APP} | head -30")[:600])
info("정확한 알람 허락", shell(f"cmd appops get {APP} SCHEDULE_EXACT_ALARM; dumpsys package {APP} | grep -i exact_alarm"))
front()
js("AndroidApp.timerStop()")
time.sleep(1.5)
check("건너뛰면 타이머 일꾼이 내려감", not service("timer.TimerService")["up"], service("timer.TimerService"))
info("앱 오류", shell("logcat -d | grep -E 'FATAL|AndroidRuntime|HonestTimer' | tail -20"))
finish()
