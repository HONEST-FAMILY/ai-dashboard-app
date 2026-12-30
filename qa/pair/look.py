from lib import *

NAMES = ["com.google.android.apps.wear.companion", "com.google.android.wearable.app", "com.samsung.android.app.watchmanager"]
JAR = os.environ["ANDROID_HOME"] + "/platforms/android-36/android.jar"


def dummy(name):
    d = f"/tmp/{name}"
    os.makedirs(d, exist_ok=True)
    open(d + "/AndroidManifest.xml", "w").write(f'<?xml version="1.0" encoding="utf-8"?><manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{name}" android:versionCode="900000000" android:versionName="9.0"><uses-sdk android:minSdkVersion="30" android:targetSdkVersion="36"/><application android:hasCode="false" android:label="{name[-9:]}"/></manifest>')
    if not os.path.exists("/tmp/k.jks"):
        run(["keytool", "-genkeypair", "-keystore", "/tmp/k.jks", "-storepass", "android", "-alias", "a", "-keypass", "android", "-keyalg", "RSA", "-validity", "9999", "-dname", "CN=test"])
    a = run(["aapt2", "link", "-o", d + "/u.apk", "-I", JAR, "--manifest", d + "/AndroidManifest.xml"])
    b = run(["apksigner", "sign", "--ks", "/tmp/k.jks", "--ks-pass", "pass:android", "--out", d + "/s.apk", d + "/u.apk"])
    return a + b, d + "/s.apk"


t = time.time()
print("켜짐", boot(P), boot(W), round(time.time() - t), flush=True)
say("폰 구글 서비스", sh(P, f"dumpsys package {GMS} | grep -m2 -E 'versionName|versionCode'"))
run(["adb", "-s", P, "root"])
time.sleep(4)
run(["adb", "-s", P, "wait-for-device"])
for name in NAMES:
    out, apk = dummy(name)
    say("이름만 있는 짝 앱 " + name, out + run(["adb", "-s", P, "install", apk], 120)[-200:])
    sh(P, "logcat -c")
    sh(P, f"am force-stop {GMS}")
    time.sleep(1)
    for _ in range(12):
        sh(P, f"am broadcast -a {GMS}.INITIALIZE")
        time.sleep(2)
        if "Local:" in sh(P, ASK):
            break
    say("폰 상태", status(P))
    say("폰 로그", sh(P, "logcat -d -v time | grep -E 'Wear_Controller|WearableService|OemCompanion' | tail -8"))
    if "Local:" in sh(P, ASK):
        break
say("디비", sh(P, f"find /data/data/{GMS} /data/user_de/0/{GMS} -name '*.db' 2>/dev/null | grep -i -E 'node|conn|wear'"))
for db in sh(P, f"find /data/data/{GMS} /data/user_de/0/{GMS} -iname '*connection*.db' -o -iname 'node*.db' 2>/dev/null").splitlines():
    say(db, sh(P, f"sqlite3 {db} .schema | head -30; sqlite3 -line {db} 'select * from connectionConfigurations' 2>&1 | head -60"), 4000)
service(P, "폰")
open("out/logcat_phone.txt", "w").write(sh(P, "logcat -d -v time", 120))
