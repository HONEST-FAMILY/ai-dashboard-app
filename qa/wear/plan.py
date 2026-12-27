import json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
PARTS = ["work-a", "work-b", "work-c", "tour-a", "tour-b", "timer", "offline", "life"]
WATCH = [{"size": size, "part": part, "os": "w6"} for size in (454, 384) for part in PARTS]
WATCH += [
    {"size": 454, "part": "work-a", "os": "w5"},
    {"size": 384, "part": "work-c", "os": "w5"},
    {"size": 384, "part": "tour-a", "os": "w5"},
    {"size": 454, "part": "timer", "os": "w5"},
    {"size": 454, "part": "life", "os": "w5"},
    {"size": 384, "part": "offline", "os": "w5"},
    {"size": 454, "part": "night", "os": "w6"},
    {"size": 384, "part": "night", "os": "w5"},
    {"size": 454, "part": "timer", "os": "w4"},
    {"size": 454, "part": "timer", "os": "w3"},
]
RELEASE = [{"size": size, "part": "release", "os": "w6"} for size in (454, 384)]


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
