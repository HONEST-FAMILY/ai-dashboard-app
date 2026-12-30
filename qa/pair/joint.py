import re, socket, threading, time
from lib import run, until

P, W = "emulator-5554", "emulator-5556"
GMS = "com.google.android.gms"
ASK = f"am broadcast -a {GMS}.wearable.EMULATOR --es operation get-pairing-status"
FRESH = f"am broadcast -a {GMS}.wearable.EMULATOR --es operation refresh-emulator-connection"


def on(who, command, timeout=60):
    return run(["adb", "-s", who, "shell", command], timeout)


def ph(command, timeout=60):
    return on(P, command, timeout)


def status(who):
    return on(who, ASK).split("Broadcast completed:")[-1].strip().replace("\n", " ")


def linked():
    return all(",true,true]" in status(who) for who in (P, W))


def nets(who):
    text = on(who, "dumpsys connectivity | grep 'NetworkAgentInfo{' | head -6")
    return [m[1] for m in re.finditer(r"Transports: (\S+)", text)]


class Joint:
    def __init__(self, a=5611, b=5612):
        self.lock = threading.Lock()
        self.free = True
        self.wait = [None, None]
        self.live = []
        self.met = 0
        self.moved = [0, 0]
        for i, port in enumerate((a, b)):
            threading.Thread(target=self.door, args=(i, port), daemon=True).start()

    def door(self, i, port):
        s = socket.socket()
        s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        s.bind(("127.0.0.1", port))
        s.listen(8)
        while True:
            c = s.accept()[0]
            with self.lock:
                if not self.free:
                    c.close()
                    continue
                if self.wait[i]:
                    self.wait[i].close()
                self.wait[i] = c
                if all(self.wait):
                    ends, self.wait = self.wait, [None, None]
                    self.live = ends
                    self.met += 1
                    for k in (0, 1):
                        threading.Thread(target=self.pipe, args=(ends[k], ends[1 - k], k), daemon=True).start()

    def pipe(self, a, b, i):
        try:
            while True:
                d = a.recv(65536)
                if not d:
                    break
                self.moved[i] += len(d)
                b.sendall(d)
        except OSError:
            pass
        for s in (a, b):
            try:
                s.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass

    def cut(self):
        with self.lock:
            self.free = False
            for s in self.live + [w for w in self.wait if w]:
                try:
                    s.shutdown(socket.SHUT_RDWR)
                except OSError:
                    pass
            self.wait = [None, None]
        return until(lambda: not any(",true,true]" in status(who) for who in (P, W)), 40, 1)

    def tie(self, seconds=90):
        self.free = True
        began = time.time()
        for who in (P, W):
            on(who, FRESH)
        got = until(linked, seconds, 1)
        return round(time.time() - began, 1) if got else None
