from lib import *

VIEWS = [
    ("cover", 1080, 2520, 420, False, 1.0),
    ("inner", 1968, 2184, 420, False, 1.0),
    ("dark", 1080, 2520, 420, True, 1.0),
    ("big", 1080, 2520, 420, False, 1.3),
]


def dress(width, height, density, night, font):
    shell(f"wm size {width}x{height}; wm density {density}; settings put system font_scale {font}; cmd uimode night {'yes' if night else 'no'}")
    time.sleep(3)


def down():
    w, h = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size").split("\n")[-1])[0])
    shell(f"input swipe {w // 2} {int(h * 0.8)} {w // 2} {int(h * 0.2)} 300")
    time.sleep(1)


def talk_card(name):
    shell(f"am start -n {APP}/.voice.VoiceTalkActivity")


def open_app():
    shell(f"am start -n {APP}/.MainActivity")
    time.sleep(2)


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("설치", adb("install", "-r", "-g", "app.apk", timeout=180))
adb("root")
time.sleep(2)
boot_wait()
korean()
open_app()
until(lambda: log("page"), 60)
time.sleep(3)
shell("input keyevent 3")
time.sleep(1)
open_app()
shell("input keyevent 4")
time.sleep(1)
js("AndroidApp.openVoiceSettings()")
time.sleep(2)
shot("l00_settings_off")
tap(find(rid="button_on"))
check("켬", until(lambda: "기다리고 있어요" in (find(rid="text_voice_state") or {}).get("text", ""), 15))
watch = "WatchInstallActivity" in shell(f"dumpsys package {APP} | grep -i WatchInstallActivity")
info("워치 설치 화면", watch)

for name, width, height, density, night, font in VIEWS:
    dress(width, height, density, night, font)
    shell("input keyevent 3")
    open_app()
    shell(f"am start -n {APP}/.voice.VoiceOfferActivity")
    time.sleep(2)
    shot(f"l_{name}_0_offer")
    shell("input keyevent 4")
    time.sleep(1)
    js("AndroidApp.openVoiceSettings()")
    time.sleep(2)
    shot(f"l_{name}_1_settings")
    down()
    down()
    shot(f"l_{name}_2_settings_down")
    tap(find(rid="button_more"))
    time.sleep(1)
    down()
    down()
    shot(f"l_{name}_3_settings_more")
    ctl(script=["created"])
    talk_card(name)
    time.sleep(2.4)
    shot(f"l_{name}_4_talk")
    mic("order")
    time.sleep(2.6)
    shot(f"l_{name}_4_thinking")
    time.sleep(3.4)
    shot(f"l_{name}_5_result")
    time.sleep(12)
    shell("input keyevent 4")
    if watch:
        shell(f"am start -n {APP}/.watch.WatchInstallActivity")
        time.sleep(3)
        shot(f"l_{name}_6_watch")
        down()
        shot(f"l_{name}_7_watch_down")
        shell("input keyevent 4")
    check(f"{name} 화면을 찍음", shell(f"pidof {APP}") != "")
shell("wm size reset; wm density reset; settings put system font_scale 1.0; cmd uimode night no")
info("앱 오류", shell("logcat -d | grep -E 'FATAL|ANR in' | tail -20"))
finish()
