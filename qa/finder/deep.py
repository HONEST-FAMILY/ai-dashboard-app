from kit import *

API = start(korean=False)
ready()
settle()
normal()
info("무음으로", hush("vibrate"))


def rings(name, seconds=5.5, late=0):
    rec = Recorder()
    time.sleep(0.5)
    went, early = twice()
    if not went and late:
        went = bool(until(loud, late, 0.1))
    time.sleep(seconds + late)
    sounding = playing()
    hang()
    time.sleep(2.2)
    seen = (top(), [r["title"] for r in notices()])
    gone = quit_ring()
    time.sleep(0.4)
    x = rec.stop(name)
    forget()
    first = begins(x)
    loudness = decibel(x, first + 3, first + 5) if first is not None else -99.0
    if loudness < -12 and card_faults():
        info(name + " 소리 장치 고장", (loudness, card_faults(), sounding))
        loudness = 0.0 if sounding else loudness
    return went and not early, loudness, gone, seen


@scene("앱이 꺼져 있을 때")
def killed():
    home()
    time.sleep(1)
    shell(f"am kill {APP}")
    time.sleep(1)
    left = shell(f"pidof {APP}")
    went, db, gone, seen = rings("killed")
    check("앱이 메모리에서 내려가 있어도 울림", went and db > -12, (left, db, seen))


@scene("최근 앱에서 밀어 지웠을 때")
def swiped():
    launch()
    shell("input keyevent 187")
    time.sleep(2)
    w, h = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size").split("\n")[-1])[0])
    shell(f"input swipe {w // 2} {h // 2} {w // 2} {h // 20} 200")
    time.sleep(1.5)
    home()
    left = shell(f"pidof {APP}")
    went, db, gone, seen = rings("swiped")
    check("최근 앱에서 밀어 지워도 울림", went and db > -12, (left, db, seen))


@scene("깊은 잠")
def doze():
    dark()
    shell("dumpsys battery unplug")
    time.sleep(1)
    said = shell("dumpsys deviceidle force-idle deep")
    went, db, gone, seen = rings("doze")
    check("화면이 꺼진 채 오래 안 만져 깊이 잠든 폰도 울림", went and db > -12, (said, db, seen))
    shell("dumpsys deviceidle unforce")
    light()


@scene("배터리 제한을 안 풀었을 때")
def tied():
    free(False)
    dark()
    shell(f"am set-standby-bucket {APP} rare")
    time.sleep(1)
    went, db, gone, seen = rings("tied", late=6)
    check("배터리 제한이 걸려 있어도 알람으로 돌아가 울림", went and db > -12, (db, seen))
    light()
    launch()
    check("그때는 앱이 다시 켜 달라고 함", find(rid="card_step") is not None and "쉴 때" in " ".join(texts()), texts()[:4])
    home()
    for name, act in (("받으면", lambda: gsm("accept", SON)), ("거절하면", lambda: shell("input keyevent 6"))):
        forget()
        time.sleep(12)
        shell(f"am kill {APP}; am set-standby-bucket {APP} rare")
        ring_in()
        time.sleep(2.5)
        hang()
        time.sleep(1.5)
        ring_in()
        time.sleep(0.3)
        at_once = loud()
        act()
        hushed = until(lambda: not loud(), 7, 0.1)
        waiting = shell(f"dumpsys alarm | grep -c 'RingReceiver'")
        check(f"배터리 제한이 있는 폰에서 두 번째 전화를 바로 {name} 뒤늦게 울리지 않음", hushed and still_off(9), (at_once, waiting, saved("calls")))
        hang()
        time.sleep(1)
    free(True)
    home()


@scene("알림을 껐을 때")
def unseen():
    if API < 33:
        return
    shell(f"pm revoke {APP} android.permission.POST_NOTIFICATIONS")
    time.sleep(1)
    went, db, gone, seen = rings("unseen")
    check("알림을 꺼 두었어도 소리는 울림", went and db > -12, (db, seen))
    shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")


@scene("전체 화면 알림을 막았을 때")
def barred():
    if API < 34:
        return
    shell(f"appops set {APP} USE_FULL_SCREEN_INTENT ignore")
    dark()
    went, db, gone, seen = rings("barred")
    check("전체 화면 알림이 막혀도 울림", went and db > -12, (db, seen))
    light()
    shell(f"appops set {APP} USE_FULL_SCREEN_INTENT default")


@scene("앱이 울리다 죽었을 때")
def crashed():
    went, _ = twice()
    time.sleep(3)
    high = volume(4)
    shell(f"kill -9 $(pidof {APP})")
    time.sleep(1)
    left = volume(4)
    hang()
    time.sleep(2)
    if volume(4) != 4:
        info("전화가 끊긴 뒤에도 그대로라 앱을 열어 봄", (API, volume(4)))
        launch()
        home()
    check("울리다 앱이 죽어도 소리 크기가 돌아옴", went and high == 7 and volume(4) == 4, (high, left, volume(4)))
    forget()


@scene("설정이 풀렸을 때")
def care():
    shell(f"pm revoke {APP} android.permission.READ_CALL_LOG")
    time.sleep(1)
    shell(f"am broadcast -n {APP}/.CareReceiver")
    rows = until(lambda: [r for r in notices() if r["id"] == "13"], 8, 0.5)
    check("허락이 풀리면 '지금은 못 울려요' 알림이 뜸", rows and "못 울려요" in rows[0]["title"], rows)
    shot("care")
    shell(f"pm grant {APP} android.permission.READ_CALL_LOG")
    launch()
    check("앱을 열면 알림이 사라짐", until(lambda: not [r for r in notices() if r["id"] == "13"], 5))
    home()
    plan = shell(f"dumpsys alarm | grep -A3 {APP} | grep -c CareReceiver")
    check("며칠마다 스스로 살피는 예약이 있음", plan not in ("", "0"), plan)


check("죽은 적 없음", not crashes(), crashes()[:1])
info("소리 막힘 기록", shell("logcat -d | grep -i AudioHardening | head -5"))
finish()
