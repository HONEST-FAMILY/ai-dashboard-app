from kit import *


def again():
    adb("reboot", timeout=90)
    time.sleep(10)
    adb("wait-for-device", timeout=240)
    until(lambda: shell("getprop sys.boot_completed") == "1", 240, 2)
    adb("root")
    time.sleep(2)
    adb("wait-for-device", timeout=60)
    time.sleep(12)
    shell("dumpsys battery unplug; settings put system screen_off_timeout 1800000")


API = start(korean=False)
ready()
settle()
normal()
info("무음으로", hush("vibrate"))
info("잠금 번호", shell("locksettings set-pin 1234"))
time.sleep(1)
again()
info("켜진 뒤", (ringer(), dnd(), shell("dumpsys user | grep -m3 -iE 'state|RUNNING'")))
locked = "RUNNING_LOCKED" in shell("dumpsys user")
if ringer() == "NORMAL":
    hush("vibrate")
volume(4, 4)
check("껐다 켠 뒤 잠금을 한 번도 안 푼 폰", locked, shell("dumpsys user | grep -m2 State"))
dark()
settle()
rec = Recorder()
time.sleep(0.5)
went, early = twice()
at = rec.now()
time.sleep(6)
shot("locked_call")
hang()
seen = until(lambda: top() == "FoundActivity", 7, 0.2)
time.sleep(1)
shot("locked")
button = find(rid="button_found")
tap(button)
off = until(lambda: not loud(), 4, 0.1)
time.sleep(0.4)
x = rec.stop("locked")
check("껐다 켜고 잠금을 풀기 전에도 두 번 걸면 울림", went and not early and decibel(x, at + 3.3, at + 5.5) > -12, decibel(x, at + 3.3, at + 5.5))
check("잠긴 화면 위에 '찾았어요'가 뜨고 눌러 끔", seen and button and off, (top(), bool(button), off))
check("소리 크기가 돌아옴", volume(4) == 4, volume(4))


def barred():
    return "deviceLocked=1" in shell("dumpsys trust | grep deviceLocked").replace(" ", "")


def unlock():
    for turn in range(4):
        shell("input keyevent 224; wm dismiss-keyguard")
        time.sleep(1.5 + turn)
        shell("input text 1234")
        time.sleep(0.5)
        shell("input keyevent 66")
        if until(lambda: not barred(), 4, 0.3) and "RUNNING_UNLOCKED" in shell("dumpsys user"):
            return True
        shell("input keyevent --longpress 67")
    return False


check("잠금을 풂", unlock(), (shell("dumpsys user | grep -m2 State"), shell("dumpsys trust | grep deviceLocked")[-160:]))
settle()
home()
dark()
went, early = twice()
time.sleep(4)
hang()
seen = until(lambda: top() == "FoundActivity", 7, 0.2)
time.sleep(1)
shot("secure")
check("번호로 잠긴 화면에서도 울리고 화면이 뜸", went and not early and seen, (top(), went, early))
notice = service("RingService")["notice"]
check("끊은 뒤 화면을 한 번만 다시 띄움", notice == "15", notice)
shell("input keyevent 66")
info("눌러 끔", until(lambda: not loud(), 4))
time.sleep(1.5)
dark()
went, early = twice()
hang()
time.sleep(2.5)
on = loud() and barred()
opened = unlock()
check("번호를 눌러 잠금을 풀면 꺼짐", went and on and opened and until(lambda: not loud(), 5, 0.1), (went, early, on, opened))
shell("locksettings clear --old 1234")
check("죽은 적 없음", not crashes(), crashes()[:1])
finish()
