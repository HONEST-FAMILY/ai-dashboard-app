import os, re, socket, subprocess, threading, time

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


def boot(who):
    for _ in range(150):
        if sh(who, "getprop sys.boot_completed", 20) == "1":
            return True
        time.sleep(2)
    return False


def service(who, name, most=3500):
    text = sh(who, "dumpsys activity service WearableService", 90)
    open(f"out/wearable_{name}.txt", "w").write(text)
    say(name + " WearableService", "\n".join(l for l in text.splitlines() if re.search(r"Config:|connected out of|Status:|local:|NodeInfo|cloud network id|peer", l, re.I))[:most], most)


def status(who):
    return sh(who, ASK).split("Broadcast completed:")[-1].strip()


class Joint(threading.Thread):
    def __init__(self, a, b):
        super().__init__(daemon=True)
        self.doors = []
        for port in (a, b):
            s = socket.socket()
            s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            s.bind(("127.0.0.1", port))
            s.listen(8)
            self.doors.append(s)
        self.moved = [0, 0]
        self.met = 0
        self.first = [b"", b""]
        self.start()

    def run(self):
        while True:
            ends = [None, None]
            for i, door in enumerate(self.doors):
                ends[i] = door.accept()[0]
            self.met += 1
            for i in (0, 1):
                threading.Thread(target=self.pipe, args=(ends[i], ends[1 - i], i), daemon=True).start()

    def pipe(self, a, b, i):
        try:
            while True:
                d = a.recv(65536)
                if not d:
                    break
                if len(self.first[i]) < 400:
                    self.first[i] += d[:400]
                self.moved[i] += len(d)
                b.sendall(d)
        except OSError:
            pass
        for s in (a, b):
            try:
                s.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass
