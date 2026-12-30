import re, subprocess, time

P, W = "emulator-5554", "emulator-5556"
GMS = "com.google.android.gms"
ASK = f"am broadcast -a {GMS}.wearable.EMULATOR --es operation get-pairing-status"
FRESH = f"am broadcast -a {GMS}.wearable.EMULATOR --es operation refresh-emulator-connection"


def run(args, timeout=60):
    try:
        p = subprocess.run(args, capture_output=True, text=True, timeout=timeout)
        return (p.stdout + p.stderr).strip()
    except subprocess.TimeoutExpired:
        return "TIMEOUT"


def sh(who, command, timeout=60):
    return run(["adb", "-s", who, "shell", command], timeout)


def say(name, text, most=1800):
    print(f"\n## {name}\n{text[:most]}", flush=True)


def wait(who):
    for _ in range(150):
        if sh(who, "getprop sys.boot_completed", 20) == "1":
            return True
        time.sleep(2)
    return False


t = time.time()
print("켜짐", wait(P), wait(W), round(time.time() - t), flush=True)
for who, name in ((P, "폰"), (W, "워치")):
    say(name + " 꼴", sh(who, "getprop ro.build.type; getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.build.fingerprint; id"))
    say(name + " 구글 서비스", sh(who, f"dumpsys package {GMS} | grep -m3 -E 'versionName|versionCode'"))
    say(name + " root", run(["adb", "-s", who, "root"]))
time.sleep(6)
for who, name in ((P, "폰"), (W, "워치")):
    run(["adb", "-s", who, "wait-for-device"])
    say(name + " id", sh(who, "id; which sqlite3; ls -la /data/data/com.google.android.gms/databases | grep -i -E 'node|connection|wear' | head -40"))
    say(name + " 짝 앱", sh(who, "pm list packages | grep -i -E 'wear|companion'; settings get secure cw.oem_companion_package; getprop ro.oem.companion_package"))
    say(name + " 상태 처음", sh(who, ASK))
say("이음", run(["adb", "-s", P, "forward", "tcp:5602", "tcp:5601"]) + run(["adb", "-s", W, "reverse", "tcp:5601", "tcp:5602"]))
for who in (P, W):
    say("새로 잇기 " + who, sh(who, FRESH))
time.sleep(10)


def tables(who, name):
    for db in ("connectionconfig.db", "node.db"):
        path = f"/data/data/{GMS}/databases/{db}"
        say(f"{name} {db}", sh(who, f"ls -la {path}* 2>&1; sqlite3 {path} .schema 2>&1 | head -40"), 3000)
    say(f"{name} 설정 줄", sh(who, f"sqlite3 -line /data/data/{GMS}/databases/connectionconfig.db 'select * from connectionConfigurations' 2>&1"), 3000)


for who, name in ((P, "폰"), (W, "워치")):
    say(name + " 상태", sh(who, ASK))
    tables(who, name)
    text = sh(who, "dumpsys activity service WearableService", 90)
    open(f"out/wearable_{name}.txt", "w").write(text)
    say(name + " WearableService", "\n".join(l for l in text.splitlines() if re.search(r"local:|peer|connect|config|emulator|network id|enabled|5601", l, re.I))[:4000], 4000)
    say(name + " 듣는 곳", sh(who, "cat /proc/net/tcp /proc/net/tcp6 | grep -i ':15E1' | head"))
    open(f"out/logcat_{name}.txt", "w").write(sh(who, "logcat -d -v time", 120))
    say(name + " 로그", sh(who, "logcat -d -v time | grep -i -E 'wearable|WearableConn|emulator.*pair' | tail -25"), 5000)
