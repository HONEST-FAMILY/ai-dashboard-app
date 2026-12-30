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


def work_too():
    ctl(work={"reset": "day"})
    shell(f"am start -W -n {PKG}/com.honestfamily.dashboard.wear.WatchActivity")
    check("줄인 앱에서도 업무 목록", wait_text("남은 6개", 25), texts())
    shot("r04_work")
    n = find("가을 신상품 상세페이지 시안 만들기 완료")
    if n:
        poke(*middle(n))
    time.sleep(1)
    shot("r05_work_done")
    items = lambda: json.load(urllib.request.urlopen(MOCK + "/ctl/work", timeout=20))["items"]
    check("줄인 앱에서 완료하면 서버에도", until(lambda: next(i for i in items() if i["id"] == 1)["done"], 20, 1), texts())
    press("소개 영상 자막 고치기")
    time.sleep(1.5)
    shot("r06_work_page")
    check("일을 누르면 단추", find("말로 시키기"), texts())
    press_row("말로 시키기")
    time.sleep(3)
    shot("r07_work_input")
    check("말로 적는 창이 열림", top() not in ("WatchActivity", ""), [top(), texts()[:6]])
    stop()
    shell(f"am start -W -n {PKG}/com.honestfamily.dashboard.wear.WatchActivity")
    check("줄인 앱을 껐다 켜도 목록", wait_text("남은 5개", 25), texts())


def work_body():
    n = scroll_to("홈페이지 첫 화면에")
    if n:
        poke(*middle(n), 900)
    time.sleep(1.5)
    shot("r08_body")
    seen = texts()
    check("줄인 앱에서도 꾹 누르면 본문", any("고를 사진" in t for t in seen) and any("우리 회사 홈페이지" in t for t in seen), seen)
    back_swipe()


def stretch_too(again=3):
    volume(9)
    home()
    rec = Recorder()
    began = time.time()
    shell(f"am start -W -n {PKG}/com.honestfamily.dashboard.wear.StretchActivity --es course light")
    check("줄인 앱에서도 스트레칭이 바로 시작", wait_text("손발 털기", 12), texts())
    check("5초 뒤 첫 동작과 남은 시간", wait_text("남은 시간", 12), texts())
    check("9초 뒤 다음 동작", until(lambda: any("어깨 돌리기" == t for t in texts()), 14, 0.5), texts())
    shot("r09_stretch")
    info("시작하고 두 번째 동작까지", round(time.time() - began, 1))
    x = rec.stop("r09_stretch")
    n = int(RATE * 0.05)
    loudness = np.sqrt(np.mean(x[: len(x) // n * n].reshape(-1, n) ** 2, axis=1))
    on = np.where(loudness > max(60.0, float(np.max(loudness)) * 0.05))[0]
    runs = 1 + int(np.sum(np.diff(on) > 20)) if len(on) else 0
    tap(96, 60)
    time.sleep(0.6)
    press("끝내기")
    time.sleep(1.5)
    broken = shell("logcat -d | grep -c 'pcm_writei failed'").strip()
    if again and float(np.max(loudness)) < 60 and broken not in ("", "0"):
        info("가상 워치 소리 장치가 멎어 다시", broken)
        clear_logs()
        time.sleep(8)
        return stretch_too(again - 1)
    check("줄인 앱에서도 안내 소리", float(np.max(loudness)) > 400 and runs >= 2, [round(float(np.max(loudness))), runs])
    check("끝내면 첫 화면", find("10분") and find("5분"), texts())


step(whole)
step(work_too)
step(work_body)
step(stretch_too)
step(twice)
finish()
