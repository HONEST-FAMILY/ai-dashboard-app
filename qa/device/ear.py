import json, os, statistics, subprocess, time

HERE = os.path.dirname(os.path.abspath(__file__))
APP = "com.honestfamily.dashboard"


def adb(*args, timeout=120):
    p = subprocess.run(["adb", "-s", "emulator-5554", *args], capture_output=True, text=True, errors="replace", timeout=timeout)
    return (p.stdout + p.stderr).strip()


def shell(command, timeout=120):
    return adb("shell", command, timeout=timeout)


end = time.time() + 400
while time.time() < end and shell("getprop sys.boot_completed") != "1":
    time.sleep(3)
time.sleep(20)
print("INFO phone |", shell("getprop ro.build.version.release"), shell("getprop ro.product.cpu.abi"))
print("INFO install |", adb("install", "-r", "-g", HERE + "/../../app.apk", timeout=300)[-60:])
shell("rm -rf /data/local/tmp/ear && mkdir -p /data/local/tmp/ear")
for name in ("sounds.i16", "sounds.json", "moves.json"):
    adb("push", f"{HERE}/ear/{name}", f"/data/local/tmp/ear/{name}")
shell("chmod -R 755 /data/local/tmp/ear")
print("INFO copy |", shell(f"run-as {APP} sh -c 'mkdir -p files/ear no_backup && cp /data/local/tmp/ear/sounds.* files/ear/ && cp /data/local/tmp/ear/moves.json no_backup/ && ls -l files/ear no_backup'"))
want = json.load(open(HERE + "/ear/sounds.json"))
for turn in range(2):
    shell("logcat -c")
    print("INFO call |", shell(f"am broadcast -n {APP}/.act.EarProbe --es key t{turn} --es rounds 3").replace("\n", " / ")[:400], flush=True)
    end = time.time() + 120
    while time.time() < end and f"t{turn} end" not in shell("logcat -d -s EarProbe:I"):
        time.sleep(3)
    lines = [l.split(f"t{turn} ", 1)[1] for l in shell("logcat -d -s EarProbe:I").splitlines() if f"t{turn} " in l]
    rows = [json.loads(l) for l in lines if l.startswith("{")]
    for l in lines:
        if not l.startswith("{"):
            print("INFO", l)
    for r in range(3):
        one = [x for x in rows if x["round"] == r]
        if not one:
            continue
        ms = sorted(x["us"] / 1000 for x in one)
        same = sum(x["got"] == want[x["i"]]["mac"] for x in one)
        print(f"INFO round {r} | {len(one)} sounds, ms first {one[0]['us'] / 1000:.1f} middle {statistics.median(ms):.1f} 95% {ms[int(len(ms) * .95)]:.1f} most {ms[-1]:.1f} | same as the Mac {same}")
        if r == 0:
            for x in one:
                if x["got"] != want[x["i"]]["mac"]:
                    print("INFO differs |", want[x["i"]]["text"], want[x["i"]]["cond"], "phone", x["got"], "mac", want[x["i"]]["mac"])
    if not rows:
        for l in [l for l in shell("logcat -d").splitlines() if "honestfamily" in l or "EarProbe" in l or "AndroidRuntime" in l or "DEBUG" in l][-40:]:
            print("INFO log |", l[:300])
    print("PASS" if rows and len(rows) == 3 * len(want) else "FAIL", "turn", turn, len(rows))
fatal = [l for l in shell("logcat -d").splitlines() if "FATAL" in l or "onnxruntime" in l.lower() and " E " in l]
print("INFO fatal |", fatal[:5])
