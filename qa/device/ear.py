import json, os, statistics, subprocess, time

HERE = os.path.dirname(os.path.abspath(__file__))
APP = "com.honestfamily.dashboard"
SIGNS = ("Fatal signal", " DEBUG ", "onnxruntime", "AndroidRuntime", "EarProbe", "has died")


def adb(*args, timeout=120):
    p = subprocess.run(["adb", "-s", "emulator-5554", *args], capture_output=True, text=True, errors="replace", timeout=timeout)
    return (p.stdout + p.stderr).strip()


def shell(command, timeout=120):
    return adb("shell", command, timeout=timeout)


def around():
    rows = [l for l in shell("logcat -d").splitlines() if "adbd" not in l and "AppsFilter" not in l and any(s in l for s in SIGNS)]
    for l in rows[-30:]:
        print("INFO log |", l[:300])


def call(key, mode, rounds, wait, part=0):
    shell("logcat -c")
    print("INFO call |", mode, shell(f"am broadcast -f 0x10000000 -n {APP}/.act.EarProbe --es key {key} --es rounds {rounds} --es mode {mode} --es part {part}").replace("\n", " / ")[-120:], flush=True)
    end = time.time() + wait
    while time.time() < end and f"{key} end" not in shell("logcat -d -s EarProbe:I"):
        time.sleep(2)
        if not shell(f"pidof {APP}"):
            time.sleep(2)
            break
    lines = [l.split(f"{key} ", 1)[1] for l in shell("logcat -d -s EarProbe:I").splitlines() if f"{key} " in l]
    for l in lines:
        if not l.startswith("{"):
            print("INFO", l)
    if "end" not in lines:
        print("INFO alive |", shell(f"pidof {APP}") or "no", flush=True)
        around()
    return [json.loads(l) for l in lines if l.startswith("{")], "end" in lines


end = time.time() + 400
while time.time() < end and shell("getprop sys.boot_completed") != "1":
    time.sleep(3)
time.sleep(20)
print("INFO phone |", shell("getprop ro.build.version.release"), shell("getprop ro.product.cpu.abi"))
print("INFO cpu |", shell("grep -m1 flags /proc/cpuinfo")[:1500])
print("INFO install |", adb("install", "-r", "-g", HERE + "/../../app.apk", timeout=300)[-60:])
shell("mkdir -p /data/local/tmp/ear")
for name in ("sounds.i16", "sounds.json", "moves.json"):
    adb("push", f"{HERE}/ear/{name}", f"/data/local/tmp/ear/{name}")
shell("chmod -R 755 /data/local/tmp/ear")
print("INFO copy |", shell(f"run-as {APP} sh -c 'mkdir -p files/ear no_backup && cp /data/local/tmp/ear/sounds.* files/ear/ && cp /data/local/tmp/ear/moves.json no_backup/ && ls -l files/ear no_backup'"))
want = json.load(open(HERE + "/ear/sounds.json"))
for turn, name in enumerate(("just installed", "just installed, opened again", "compiled")):
    rows = []
    if turn == 2:
        print("INFO compile |", shell(f"cmd package compile -m speed -f {APP}", timeout=300)[-80:])
    shell(f"am force-stop {APP}")
    time.sleep(3)
    print("INFO =====", name)
    for part in range(-(-len(want) // 8)):
        more, whole = call(f"t{turn}p{part}", "ear", 3, 40, part)
        rows += more
        if not whole:
            print("FAIL", name, "part", part)
    for r in range(3):
        one = [x for x in rows if x["round"] == r]
        if not one:
            continue
        ms = sorted(x["us"] / 1000 for x in one)
        same = sum(x["got"] == want[x["i"]]["mac"] for x in one)
        print(f"INFO {name}, round {r} | {len(one)} sounds, ms first {one[0]['us'] / 1000:.1f} middle {statistics.median(ms):.1f} 95% {ms[int(len(ms) * .95)]:.1f} most {ms[-1]:.1f} | same as the Mac {same}")
        if r == 0:
            print("INFO first ten ms |", [round(x["us"] / 1000) for x in one[:10]])
            for x in one:
                if x["got"] != want[x["i"]]["mac"]:
                    print("INFO differs |", want[x["i"]]["text"], want[x["i"]]["cond"], "phone", x["got"], "mac", want[x["i"]]["mac"])
    print("PASS" if len(rows) == 3 * len(want) else "FAIL", name, len(rows))
for n, mode in enumerate(("arena", "free")):
    shell(f"am force-stop {APP}")
    time.sleep(3)
    rows, whole = call(f"m{n}", mode, 1, 40)
    print("PASS" if whole else "FAIL", "model", mode)
