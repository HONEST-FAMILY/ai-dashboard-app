from act import *

NOTE = 1568


def beats(x, least=120):
    lines = level(x, NOTE, 0.02, 0.06)
    runs = []
    for i, v in enumerate(lines):
        if v <= least:
            continue
        if runs and (i - runs[-1][1]) * 0.02 < 0.5:
            runs[-1][1] = i
            runs[-1][2] = max(runs[-1][2], float(v))
        else:
            runs.append([i, i, float(v)])
    return [(round(a * 0.02 + 0.03, 2), round(v)) for a, _, v in runs]


def timer(name, seconds, label=""):
    return {"act": "timer", "id": name, "seconds": seconds, "label": label}


def clocks():
    got = ask("clocks")
    rows, _, ringing = got.partition(" ringing ")
    try:
        return json.loads(rows), [one for one in ringing.strip("[]").split(", ") if one]
    except ValueError:
        return [], [got]


def due(name):
    return next((row["at"] / 1000 for row in clocks()[0] if row["id"] == name), None)


def ringing():
    return service("act.ClockService")


def wait_ring(at, spare=12):
    return until(lambda: ringing()["front"], max(1, at - clock()) + spare, 0.3)


def off():
    ended(do({"act": "clock_stop", "all": True}))
    until(lambda: not ringing()["up"], 5, 0.3)


def first_beat(rec, x, at):
    rows = beats(x)
    return round(rec.first + rows[0][0] + clock_gap() - at, 2) if rows else None


def ring_screen():
    return "ClockRingActivity" in top()


def press_ring(rid):
    return tap(find(rid=rid))


def leave(at, seconds):
    left = at + seconds - clock()
    if left > 0:
        time.sleep(left)
