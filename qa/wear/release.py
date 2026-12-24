from lib import *

check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
ctl(reset="tiny")
info("설치", install("apk/wear-release.apk", grant=False))
info("앱 크기", f"{os.path.getsize('apk/wear-release.apk') / 1e6:.1f}MB")


def whole():
    began = time.time()
    front()
    check("로그인 전이면 연결 코드", wait_text("K7M3QX", 25), texts())
    ctl(linked=True)
    check("연결되면 알림을 물어봄", wait_text("알림을 켤까요", 25), texts())
    press("켜기", False)
    time.sleep(2)
    shot("r01_permission")
    seen = texts()
    info("알림 허용 창", seen)
    press("Allow", False) or press("허용", False)
    time.sleep(1.5)
    check("목록", wait_text("남은 2개"), texts())
    shell(f"dumpsys gfxinfo {PKG} reset")
    rec = Recorder()
    time.sleep(0.8)
    a = time.time()
    press("레그프레스")
    time.sleep(1.5)
    shot("r02_rest")
    time.sleep(max(0, a + 27 - time.time()))
    x = rec.stop("r02_rest")
    short, long = sounds(rec, x)
    steps = [round(b[0] - a_[0], 2) for a_, b in zip(short, short[1:])]
    check("R8 로 줄인 앱에서도 5초 세기와 끝소리", len(short) == 5 and len(long) == 1 and 0.45 <= long[0][1] <= 0.75 and 0.85 < long[0][0] - short[-1][0] < 1.15, [steps, long])
    frames = shell(f"dumpsys gfxinfo {PKG} | grep -E 'Total frames|Janky frames|50th|90th|95th|99th'")
    info("그림 그리는 시간", " · ".join(l.strip() for l in frames.splitlines()))
    check("다시 목록", wait_text("남은 1개"), texts())
    press("레그프레스")
    check("마지막 줄 뒤 물어봄", wait_text("오늘 어땠어요"), texts())
    time.sleep(1)
    press("쉬웠다")
    check("다음에 바뀌는 것", wait_text("100kg → 105kg", 25), texts())
    s = mstate()["sessions"]
    check("기록 하나, 두 줄 다 함", len(s) == 1 and s[0]["done"] == 2 and s[0]["rating"] == "easy", s and [s[0]["done"], s[0]["rating"]])
    shot("r03_done")


def twice():
    times = []
    for _ in range(3):
        stop()
        time.sleep(1.5)
        said = shell(f"am start -W -n {ACT}")
        times.append((re.search(r"TotalTime: (\d+)", said) or [0, "?"])[1])
    info("처음부터 열리는 시간(ms)", times)


def version():
    front()

    def look():
        key = f"k{int(time.time() * 1000)}"
        shell(f"am broadcast -n {PKG}/com.honestfamily.dashboard.wear.RawProbeReceiver --es key {key}")
        got = until(lambda: re.search(rf"{key} (.*)", shell("logcat -d -s QaProbe:I")), 40, 1)
        return got[1] if got else ""

    seen = until(lambda: (lambda raw: raw if "/hf/watch" in raw else "")(look()), 40, 2) or look()
    check("R8 로 줄인 앱도 폰이 볼 자리에 워치 버전을 써 둠", re.search(r"/hf/watch \[[^\]]*2\.1", seen) and "code" in seen, seen)


step(whole)
step(version)
step(twice)
finish()
