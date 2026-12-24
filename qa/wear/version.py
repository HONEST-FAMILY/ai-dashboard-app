from lib import *

SCHEDULE = PKG + "/com.honestfamily.dashboard.wear.WatchActivity"
SERVICE = "com.google.android.gms/.wearable.service.WearableService"


def probe(do="list", seconds=80):
    key = f"k{int(time.time() * 1000)}"
    shell(f"am broadcast -n {PKG}/com.honestfamily.dashboard.wear.ProbeReceiver --es do {do} --es key {key}")
    got = until(lambda: re.search(rf"{key} (.*)", shell("logcat -d -s QaProbe:I")), seconds, 1)
    return got[1].strip() if got else ""


def told(raw=None):
    m = re.search(r"/hf/watch \{(.*?)\}", probe() if raw is None else raw)
    return dict(re.findall(r"(\w+)=([^,}]+)", m[1])) if m else {}


def right(row):
    return row.get("code") == "101" and row.get("name", "").startswith("2.1")


def comes(seconds=40):
    seen = {}

    def look():
        seen.clear()
        seen.update(told())
        return right(seen)

    until(look, seconds, 1.5)
    return dict(seen)


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
ctl(reset="tiny")
info("설치", install())
first = probe()
info("깔기만 한 워치", first)
ready = check("가상 워치에서 폰과 나누는 자리를 쓸 수 있음", first.startswith("me="), first)
check("깔기만 하고 안 켰으면 아직 말하지 않음", not told(first), first)


def workout():
    fresh("tiny")
    row = comes()
    check("체력훈련을 켜면 워치 버전을 써 둠", right(row) and int(row.get("ts", 0)) > 0, row)
    stop()
    front()
    time.sleep(6)
    again = told()
    check("같은 버전이면 다시 쓰지 않음", again == row, [row, again])
    info("폰으로 나가는 자리에 보이는 것", shell(f"dumpsys activity service {SERVICE} | grep -n -i 'hf/' | head -8"))


def schedule():
    info("예전 버전이 적혀 있게 함", probe("old"))
    check("예전 버전이 적혀 있음", told().get("code") == "90", told())
    shell(f"am start -W -n {SCHEDULE}")
    row = comes()
    check("시간표를 켜면 새 버전으로 고쳐 씀", right(row), row)
    shot("v1_schedule")
    home()


def by_token():
    home()
    time.sleep(1)
    shell(f"am kill {PKG}")
    probe("clear")
    check("다 지움", not told(), told())
    info("폰이 로그인 열쇠를 보낸 것처럼 함", probe("token"))
    row = comes()
    check("폰에서 로그인 열쇠를 받으면 앱을 안 켜도 써 둠", right(row), row)
    kept = read_file("shared_prefs/hf_wear.xml")
    check("받은 열쇠도 그대로 저장함", "from-phone" in kept, re.sub(r">[^<]+<", ">…<", kept))


def replaced():
    home()
    info("예전 버전이 적혀 있게 함", probe("old"))
    info("새 앱을 위에 다시 깜", install())
    row = comes(60)
    check("새 버전을 위에 깔면 앱을 안 켜도 써 둠", right(row), row)


if ready:
    for work in (workout, schedule, by_token, replaced):
        step(work)
finish()
