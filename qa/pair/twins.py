from lib import *

t = time.time()
print("켜짐", boot(P), boot(W), round(time.time() - t), flush=True)
j = Joint(5611, 5612)
say("이음", run(["adb", "-s", P, "reverse", "tcp:5601", "tcp:5611"]) + " " + run(["adb", "-s", W, "reverse", "tcp:5601", "tcp:5612"]))
for who in (P, W):
    say("새로 잇기 " + who, sh(who, FRESH)[-120:])
for i in range(12):
    time.sleep(5)
    a, b = status(P), status(W)
    print(i, "만남", j.met, "오간 양", j.moved, "|", a.replace("\n", " "), "|", b.replace("\n", " "), flush=True)
    if ",true,true]" in a and ",true,true]" in b and i > 4:
        break
print("첫 글 1", j.first[0][:200], "\n첫 글 2", j.first[1][:200], flush=True)
service(P, "첫째")
service(W, "둘째")
for who, name in ((P, "첫째"), (W, "둘째")):
    open(f"out/logcat_{name}.txt", "w").write(sh(who, "logcat -d -v time", 120))
    say(name + " 로그", sh(who, "logcat -d -v time | grep -E 'WearableConn|WearableService|WearableNode|ConnectionServ' | grep -v 'Failed to deliver' | tail -25"), 5000)
