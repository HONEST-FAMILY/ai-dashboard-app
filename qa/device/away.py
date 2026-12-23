from chat import *


def plain(name, wake="wake1", sound="today"):
    t = Chat(name, "answer")
    called = t.call(wake)
    if called:
        t.say(sound)
    t.end()
    return t, called and "ready" in t.said and "say_answer" in t.said


def swipe_away():
    shell("input keyevent 187")
    time.sleep(2)
    shell("input swipe 540 1200 540 100 200")
    time.sleep(2)
    left = shell(f"dumpsys activity activities | grep -c 'Hist.*{APP}'")
    home()
    time.sleep(1)
    return left


def kill():
    pid = shell(f"pidof {APP}")
    said = shell(f"kill -9 {pid}")
    return pid, said


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "-g", "app.apk", timeout=180))
info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))
korean()
shell("logcat -c")
shell(f"am start -n {APP}/.MainActivity")
check("앱 화면", until(lambda: log("page"), 60))
time.sleep(3)
js("AndroidApp.openVoiceSettings()")
time.sleep(2)
tap(find(rid="button_on"))
time.sleep(2.5)
asked = texts()
shot("w0_battery")
info("켠 바로 뒤 화면", asked)
yes = find(rid="button1") or find("Allow")
check("켜자마자 배터리 제한을 풀지 물어봄", yes and not is_free(), asked)
tap(yes)
check("허용을 누르면 제한이 풀림", until(is_free, 8), shell("dumpsys deviceidle whitelist | tail -3"))
time.sleep(1.5)
shot("w1_settings")
check("설정에 '배터리 제한 없음'이 보임", find("배터리 제한 없음") and "폰 마이크로 듣고 있어요" in state(), texts())
home()
time.sleep(2)


@scene
def at_home():
    t, ok = plain("w2_home")
    check("홈 화면에서 부르면 답함", ok, t.said)


@scene
def swiped():
    left = swipe_away()
    t, ok = plain("w3_swiped", "wake2")
    check("앱을 최근 목록에서 밀어 없애도 답함", ok, [left, t.said])


@scene
def screen_off():
    dark()
    t, ok = plain("w4_screen_off")
    check("화면을 꺼 두어도 답함", ok, [shell("dumpsys power | grep mWakefulness= | head -1"), t.said])
    row = talks(t.since)
    check("기록에 화면이 꺼져 있었다고 남음", row and row[-1]["lit"] is False and row[-1]["result"] == "answer", row)
    unlock()


@scene
def on_lock():
    lock()
    was = locked()
    t, ok = plain("w5_locked", "wake2")
    shot("w5_locked")
    check("잠겨 있어도 답함", ok and was, [was, t.said])
    shown = card()
    check("잠긴 화면에 답이 보임", "장보기와 치과" in shown.get("title", ""), shown)
    row = talks(t.since)
    check("기록에 잠겨 있었다고 남음", row and row[-1]["locked"] is True, row)
    no_lock()


@scene
def asleep():
    for name, exempt in (("제한을 푼 채", True), ("제한이 걸린 채", False)):
        shell(f"dumpsys deviceidle whitelist {'+' if exempt else '-'}{APP}")
        dark()
        shell("dumpsys battery unplug")
        shell("dumpsys deviceidle enable; dumpsys deviceidle force-idle")
        time.sleep(3)
        deep = shell("dumpsys deviceidle get deep")
        t, ok = plain(f"w6_doze_{'free' if exempt else 'bound'}")
        still = shell("dumpsys deviceidle get deep")
        check(f"{name} 폰이 깊이 잠들어도 답함", ok and deep == "IDLE", [deep, still, t.said, t.marks])
        row = talks(t.since)
        info("그때 기록", row)
        check("기록에 잠든 상태와 인터넷이 남음", row and row[-1].get("idle") is True and row[-1].get("net"), row)
        shell("dumpsys deviceidle unforce; dumpsys battery reset")
        unlock()
    free()


@scene
def someone_records():
    since = int(time.time() * 1000)
    shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ei listen 300")
    time.sleep(1.5)
    seen = words()
    shut = until(lambda: phase() == "waiting", 12, 0.3)
    info("다른 앱이 녹음하는 동안", [seen, words(), [r["detail"] for r in rows(since) if r["event"] == "silenced"]])
    t, ok = plain("w7_after_other")
    check("다른 앱이 녹음한 뒤에도 답함", ok and shut, t.said)


adb("root")
time.sleep(3)
boot_wait()


@scene
def killed():
    for name, exempt in (("제한을 푼 채", True), ("제한이 걸린 채", False)):
        shell(f"dumpsys deviceidle whitelist {'+' if exempt else '-'}{APP}")
        home()
        time.sleep(2)
        since = int(time.time() * 1000) - 2000
        began = time.time()
        info("앱을 강제로 끔", kill())
        back_ = until(lambda: (service("voice.VoiceService")["front"] and "itself") or (notice(2932) and "notice"), 60, 0.5)
        took = round(time.time() - began, 1)
        info(f"{name} 꺼진 뒤", [back_, took, notice(2932)])
        check(f"{name} 폰이 앱을 꺼 버리면 저절로 다시 듣거나, 못 켜면 알림이 뜸", back_, [back_, took])
        if back_ == "notice":
            got = notice(2932)
            check("알림에 꺼졌다고 쉽게 적힘", "꺼졌어요" in got[0]["title"] and "누르면" in got[0]["text"], got)
            shell("cmd statusbar expand-notifications")
            time.sleep(1.5)
            shot("w8_killed")
            tap(find("헤이 어니스트가 꺼졌어요"))
            on = until(lambda: phase() == "waiting", 15)
            check("알림을 한 번 누르면 다시 들음", on and not notice(2932), [words(), notices()])
        until(lambda: phase() == "waiting", 20)
        home()
        t, ok = plain(f"w8_after_kill_{'free' if exempt else 'bound'}", "wake2")
        check(f"{name} 꺼졌다 켜진 뒤 부르면 답함", ok, t.said)
        seen = rows(since)
        check(f"{name} 왜 꺼졌는지 기록에 남음", [r for r in seen if r["event"] == "exit"], [(r["event"], r["detail"]) for r in seen][:12])
    free()


@scene
def killed_as_assistant():
    info("기본 어시스턴트로", shell(f"cmd role add-role-holder android.app.role.ASSISTANT {APP}; cmd role get-role-holders android.app.role.ASSISTANT"))
    time.sleep(3)
    settled()
    dark()
    since = int(time.time() * 1000)
    info("앱을 강제로 끔", kill())
    on = until(lambda: service("voice.VoiceService")["front"], 60, 1)
    info("다시 켜지기까지", round(time.time() - since / 1000, 1))
    time.sleep(3)
    t, ok = plain("w9_assistant")
    check("기본 어시스턴트면 꺼져도 저절로 다시 들음", on and ok, [on, t.said, [(r["event"], r["detail"]) for r in rows(since)][:10]])
    unlock()


@scene
def record():
    seen = until(lambda: log("listening"), 60, 2)
    check("듣기 기록이 서버로 감", seen and seen[0]["app"] == "5.0" and seen[0]["os"] == "17", seen and {k: v for k, v in seen[0].items() if k != "rows"})
    every = rows()
    kinds = sorted({r["event"] for r in every})
    info("기록 종류", kinds)
    info("기록 수", len(every))
    raw = json.dumps(every, ensure_ascii=False)
    words_in = [w for w in ("장보기", "치과", "브리핑", "일정", "오늘") if w in raw]
    check("기록에 말한 내용이 없음", not words_in and "start" in kinds and "wake" in kinds and "talk" in kinds, words_in)
    long = [r for r in every if len(r["detail"]) > 24 or any(isinstance(v, str) and len(v) > 60 for v in r["detail"].values()) or any(len(k) > 20 for k in r["detail"])]
    check("기록 한 줄이 서버가 받는 크기 안에 듦", not long, long[:2])


errors()
finish()
