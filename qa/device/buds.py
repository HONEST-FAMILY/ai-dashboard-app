from chat import *

NAME = "Galaxy_Buds_QA"
FOLDER = "/data/local/tmp/"


def rooted():
    adb("root")
    time.sleep(3)
    ok = boot_wait()
    shell("setenforce 0")
    return ok


def pocket():
    names = [f for f in shell("ls /vendor/etc/*audio_policy*.xml").split() if f.endswith(".xml")]
    for name in names:
        text = shell(f"cat {name}")
        if '<module name="primary"' in text:
            return name, text
    return "", ""


def with_buds(text):
    rates = 'format="AUDIO_FORMAT_PCM_16_BIT" samplingRates="8000 11025 16000 32000 44100 48000"'
    if "samplingRates=\"8000,11025" in text:
        rates = rates.replace(" 1", ",1").replace(" 3", ",3").replace(" 4", ",4")
    ports = "".join(
        f'<devicePort tagName="{tag}" type="{kind}" role="{role}"><profile name="" {rates} channelMasks="{masks}"/></devicePort>'
        for tag, kind, role, masks in (
            ("QA Buds", "AUDIO_DEVICE_OUT_BLE_HEADSET", "sink", "AUDIO_CHANNEL_OUT_MONO AUDIO_CHANNEL_OUT_STEREO"),
            ("QA Buds Mic", "AUDIO_DEVICE_IN_BLE_HEADSET", "source", "AUDIO_CHANNEL_IN_MONO AUDIO_CHANNEL_IN_STEREO"),
            ("QA Sco", "AUDIO_DEVICE_OUT_BLUETOOTH_SCO_HEADSET", "sink", "AUDIO_CHANNEL_OUT_MONO AUDIO_CHANNEL_OUT_STEREO"),
            ("QA Sco Mic", "AUDIO_DEVICE_IN_BLUETOOTH_SCO_HEADSET", "source", "AUDIO_CHANNEL_IN_MONO AUDIO_CHANNEL_IN_STEREO"),
        ))
    if 'samplingRates="8000,' in text:
        ports = ports.replace("_MONO AUDIO", "_MONO,AUDIO")
    text = text.replace("</devicePorts>", ports + "</devicePorts>", 1)
    text = re.sub(r'(sink="primary input"\s+sources="[^"]*)"', r'\1,QA Buds Mic,QA Sco Mic"', text, count=1)
    routes = "".join(f'<route type="mix" sink="{tag}" sources="primary output"/>' for tag in ("QA Buds", "QA Sco"))
    return text.replace("</routes>", routes + "</routes>", 1)


def fit():
    name, text = pocket()
    info("소리 설정 파일", [name, len(text)])
    print(text[:6000], flush=True)
    changed = with_buds(text)
    with open(OUT + "policy.xml", "w") as f:
        f.write(changed)
    adb("push", OUT + "policy.xml", FOLDER + "policy.xml")
    info("붙이기", shell(f"chcon u:object_r:vendor_configs_file:s0 {FOLDER}policy.xml; chmod 644 {FOLDER}policy.xml; mount -o bind {FOLDER}policy.xml {name}; grep -c QA {name}"))
    shell("setprop ctl.restart audioserver")
    time.sleep(6)
    until(lambda: "not found" not in shell("service check media.audio_policy"), 40, 1)
    time.sleep(4)
    return "QA Buds" in shell("dumpsys media.audio_policy")


def plug(on, kind="le"):
    path = shell("pm path com.honestfamily.player").replace("package:", "")
    return shell(f"CLASSPATH={path} app_process /system/bin com.honestfamily.player.Plug {'on' if on else 'off'} {kind} {NAME} 2>&1 | tail -4")


def devices():
    raw = shell("dumpsys media.audio_policy")
    return re.findall(r"(?:AUDIO_DEVICE_\w*(?:BLE|SCO|BUILTIN_MIC|SPEAKER)\w*)", raw)[:12]


def lines_open():
    raw = shell("dumpsys media.audio_policy")
    at = raw.find("Inputs dump")
    return raw[at:at + 2500]


check("부팅", boot_wait(), shell("getprop ro.build.version.release"))
rooted()
info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))
check("소리 설정에 가짜 버즈를 더함", fit(), "")
info("꽂기", plug(True))
time.sleep(2)
info("장치", devices())
info("오디오 서비스", shell("dumpsys audio | grep -iE 'buds|ble_headset' | head -12"))
begin("app.apk")
info("장치", devices())
free()
since = int(time.time() * 1000)
for name, act in (("화면 켜짐", unlock), ("화면 꺼짐", dark)):
    act()
    time.sleep(12)
    info(name, words())
    info(name + " 여는 줄", lines_open())
t = Chat("b1_dark", "answer")
t.call()
t.say("today")
t.end()
info("버즈가 연결되고 화면이 꺼진 채", [t.said, t.turns()])
info("기록", [(r["event"], r["detail"]) for r in rows(since)])
info("장치", devices())
info("빼기", plug(False))
time.sleep(5)
info("뺀 뒤", words())
errors()
finish()
