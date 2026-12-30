import json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
PARTS = ["tour-a", "tour-b", "timer", "offline", "life"]
WORK = [(454, "a1"), (454, "a2"), (454, "a3"), (454, "a4"), (454, "a5"), (384, "b5"), (480, "a5"), (454, "a6"), (384, "b6"), (480, "a6"), (384, "b1"), (384, "b2"), (384, "b3"), (454, "b1"), (454, "b3"), (454, "c1"), (384, "c2"), (454, "c3"), (454, "c4"), (454, "c6"), (454, "c7"), (454, "c8"), (454, "c9"), (480, "a1"), (480, "a4")]
WATCH = [{"size": size, "part": "work-" + part, "os": "w6"} for size, part in WORK]
STRETCH = [(454, "a6"), (480, "a1"), (480, "a2"), (454, "a1"), (454, "a3"), (480, "a4"), (454, "a5"), (384, "b1"), (384, "b2")]
WATCH += [{"size": size, "part": "stretch-" + part, "os": "w6"} for size, part in STRETCH]
WATCH += [{"size": 384, "part": "stretch-a1", "os": "w5"}, {"size": 454, "part": "stretch-a5", "os": "w5"}, {"size": 454, "part": "stretch-a1", "os": "w4"}, {"size": 454, "part": "stretch-a3", "os": "w3"}]
WATCH += [{"size": size, "part": part, "os": "w6"} for size in (454, 384) for part in PARTS]
SYNC = [(454, "a", "w6"), (384, "a", "w6"), (454, "a", "w5"), (454, "b", "w6"), (384, "b", "w6"), (480, "b", "w6"), (384, "b2", "w6"), (480, "b2", "w6"), (454, "d", "w6"), (384, "d", "w6"), (480, "d", "w6"), (384, "d2", "w6"), (480, "d2", "w6"), (454, "c", "w6"), (384, "c", "w6"), (454, "e", "w6"), (384, "e", "w6")]
WATCH = [{"size": size, "part": "sync-" + part, "os": os_} for size, part, os_ in SYNC] + WATCH
WATCH += [
    {"size": 384, "part": "work-a1", "os": "w5"},
    {"size": 454, "part": "work-c3", "os": "w5"},
    {"size": 454, "part": "work-c7", "os": "w5"},
    {"size": 384, "part": "work-c4", "os": "w5"},
    {"size": 384, "part": "tour-a", "os": "w5"},
    {"size": 454, "part": "timer", "os": "w5"},
    {"size": 454, "part": "life", "os": "w5"},
    {"size": 384, "part": "offline", "os": "w5"},
    {"size": 454, "part": "night", "os": "w6"},
    {"size": 384, "part": "night", "os": "w5"},
    {"size": 454, "part": "timer", "os": "w4"},
    {"size": 454, "part": "timer", "os": "w3"},
]
RELEASE = [{"size": size, "part": "release", "os": "w6"} for size in (454, 384, 480)]


def pick(jobs, words):
    names = [(f"{j['size']}-{j['part']}-{j['os']}", j) for j in jobs]
    return [j for name, j in names if not words or any(w in name for w in words)]


words = [w for w in sys.argv[1:] if "=" not in w]
extra = [dict(zip(("size", "part", "os"), w[1:].split(","))) for w in sys.argv[1:] if w.startswith("=")]
for j in extra:
    j["size"] = int(j["size"])
only = bool(extra) and not words
plan = {"watch": extra if only else pick(WATCH, words) + extra, "release": [] if only else pick(RELEASE, words)}
json.dump(plan, open(HERE + "/plan.json", "w"), indent=1)
print(len(plan["watch"]), "watch,", len(plan["release"]), "release")
