from chat import *

PREFS = f"/data/data/{APP}/shared_prefs"
TOKEN = "qa-long-token"
RENEWED = "test-widget"
KEPT = {
    "hf_dashboard": f'<string name="token">{TOKEN}</string><string name="widget_token">{TOKEN}</string>',
    "voice_orders": '<string name="sensitivity">high</string><boolean name="earphone" value="false" /><boolean name="offered" value="true" />',
}


def same_person():
    renewed = [one["who"] for one in log("renew")]
    return [TOKEN, RENEWED] if renewed and renewed[0] == TOKEN and set(renewed) <= {TOKEN, RENEWED} else [TOKEN]


def version():
    return (re.search(r"versionName=(\S+)", shell(f"dumpsys package {APP} | grep versionName")) or ["", ""])[1]


def kept(name):
    return shell(f"cat {PREFS}/{name}.xml")


def online():
    return re.search(r"Active default network: \d+", shell("dumpsys connectivity | grep 'Active default network'")) is not None


def internet(on):
    word = "enable" if on else "disable"
    shell(f"svc wifi {word}; svc data {word}")
    return until(lambda: online() == on, 40, 1)


def rooted():
    adb("root")
    time.sleep(3)
    return boot_wait()


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
info("폰이 돌릴 수 있는 것", shell("getprop ro.product.cpu.abilist"))
rooted()
free()
if not check("인터넷을 끊음", internet(False), shell("dumpsys connectivity | grep 'Active default network'")):
    finish()
said = adb("install", "-r", "-g", "released.apk", timeout=240)
if not check("지금 배포된 4.0이 깔림", version() == "4.0", [said, version()]):
    finish()
korean()
owner = shell(f"stat -c %u:%g /data/data/{APP}")
shell(f"am force-stop {APP}; mkdir -p {PREFS}")
for name, values in KEPT.items():
    with open(OUT + name + ".xml", "w") as f:
        f.write(f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>{values}</map>\n")
    adb("push", OUT + name + ".xml", f"/data/local/tmp/{name}.xml")
    shell(f"cp /data/local/tmp/{name}.xml {PREFS}/{name}.xml")
shell(f"chown -R {owner} {PREFS}; chmod 771 {PREFS}; chmod 660 {PREFS}/*.xml; restorecon -R {PREFS}")
info("화면 열기", shell(f"am start -n {APP}/.voice.VoiceSettingsActivity"))
time.sleep(5)
shot("z0_old_settings")
tap(find(rid="button_on"))
on = until(lambda: 'name="on" value="true"' in kept("voice_orders"), 20, 1)
ready = until(lambda: "기다리고 있어요" in state(), 40, 1)
check("4.0에서 듣기를 켬", on and ready, [state(), kept("voice_orders")])
shot("z1_old_on")
home()
time.sleep(2)

info("5.0으로 업데이트", adb("install", "-r", "release.apk", timeout=240))
check("배포된 4.0 위에 5.0이 그대로 깔림", version() == "5.0", version())
check("로그인이 그대로 있음", kept("hf_dashboard").count(TOKEN) == 2, kept("hf_dashboard"))
settings = kept("voice_orders")
check("듣기 스위치와 설정이 그대로 있음", 'name="on" value="true"' in settings and ">high<" in settings and 'name="earphone" value="false"' in settings, settings)
got = notice(2932, seconds=40)
check("업데이트하면 듣기가 꺼졌다고 알려 줌", got and "꺼졌어요" in got[0]["title"], [got, service("voice.VoiceService")])
check("인터넷을 다시 이음", internet(True), shell("dumpsys connectivity | grep 'Active default network'"))
shell("cmd statusbar expand-notifications")
time.sleep(1.5)
unfold("헤이 어니스트가 꺼졌어요")
tap(find("헤이 어니스트가 꺼졌어요"))
check("알림을 한 번 누르면 다시 들음", until(lambda: phase() == "waiting", 25), words())
shell("cmd statusbar collapse")
home()
calm()


@scene
def answers():
    t = Chat("z2_release", "answer")
    t.call()
    t.say("today")
    t.end()
    check("배포용으로 만든 5.0이 부르면 답함", "say_answer" in t.said, t.said)
    check("4.0에서 로그인한 사람으로 보냄", t.turns() and all(c["who"] in same_person() for c in t.turns()), [t.turns(), log("renew")])


@scene
def answers_in_the_dark():
    dark()
    t = Chat("z3_dark", "tomorrow")
    t.call()
    t.say("today")
    t.end()
    check("배포용 5.0이 화면이 꺼져 있어도 답함", "say_tomorrow" in t.said, t.said)
    unlock()


since = int(time.time() * 1000)
shell(f"am start -n {APP}/.MainActivity")
page = until(lambda: log("page", since), 60)
check("앱을 열면 5.0 화면이 뜨고 로그인이 이어짐", page and '"code":24' in page[-1]["info"] and any(one in page[-1]["had"] for one in same_person()), [page, log("renew")])
check("로그인을 4.0의 것으로 새로 받아 둠", RENEWED in same_person() and until(lambda: RENEWED in kept("hf_dashboard"), 10), [log("renew"), kept("hf_dashboard")])
time.sleep(2)
shot("z4_new")
errors()
finish()
