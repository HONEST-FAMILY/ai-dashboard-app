import look as L
from chat import *

begin()
adb("root")
time.sleep(2)
boot_wait()
shell("cmd alarm set-timezone Asia/Seoul")
BEFORE = {"phone": L.PHONE["조은별"], "at": L.NOW - 3 * L.HOUR, "sec": 60, "type": 1, "name": "조은별"}
TAPE = f"/sdcard/Recordings/Call/통화 녹음 조은별_{L.stamp(BEFORE['at'] + 2000)}.m4a"
adb("push", HERE + "/look/call.m4a", "/data/local/tmp/one", timeout=60)
shell(f"mkdir -p /sdcard/Recordings/Call; cat /data/local/tmp/one > '{TAPE}'; touch -d @{BEFORE['at'] // 1000 + 60} '{TAPE}'; content call --uri content://media/ --method scan_file --arg '{TAPE.replace('/sdcard', '/storage/emulated/0')}'")
info("예전 통화와 녹음", L.filled("fill", {"calls": [BEFORE]}, 60))


def founds(since):
    return log("found", since)


def hung_up(name):
    call = {"phone": L.PHONE[name], "at": int(time.time() * 1000) - 45_000, "sec": 40, "type": 2, "name": name}
    info("방금 끊은 통화", L.filled("fill", {"calls": [call]}, 60))
    return call


def asked(name, **more):
    shell("service call notification 1")
    call = hung_up("강채원")
    t = Chat(name, {"kind": "found", "looks": [[{"id": "q1", "what": "recordings", "limit": 1}]], **more})
    t.call()
    t.say("today")
    return t, call


def times(t):
    began = t.turns()[0]["t"] / 1000 - t.rec.first
    return {name: round(at - began, 1) for name, (at, _) in t.said.items() if at > began}


@scene
def tape_late_then_slow_server():
    t, call = asked("w1_slow", foundDelay=5000)
    again = t.wait("hearing", seconds=20)
    t.end()
    got = founds(t.since)
    one = got[0]["answers"][0] if got else {}
    after = times(t)
    info("보낸 뒤 흐른 시간", [after, got and got[0]["waited"]])
    check("녹음이 아직 없어 3.5초 기다렸다가 보냄", one.get("why") == "writing" and one["call"]["at"] == call["at"] and 3300 <= got[0]["waited"] <= 4600, [got and got[0]["waited"], one])
    check("서버 답이 5초 더 걸려도 대화 안에서 소리로 답함", "say_found" in t.said and "looking" not in t.said and after["say_found"] >= 9.5, [after, t.heard])
    check("'잠시만요'는 한 번만 말함", len(t.times("moment")) == 1, t.heard)
    check("답이 늦은 것으로 넘어가지 않음", [r["result"] for r in talks(t.since)] == ["answer"], talks(t.since))
    check("답한 뒤에도 이어서 들음", again, t.marks)


@scene
def server_very_late():
    t, _ = asked("w2_late", foundDelay=14000)
    t.wait("waiting", "resting", seconds=40)
    early = notice(2935)
    late = notice(2935, "", 30)
    time.sleep(2)
    t.end()
    got = founds(t.since)
    after = times(t)
    info("보낸 뒤 흐른 시간", [after, got and got[0]["waited"]])
    check("답이 아주 늦으면 찾아보고 알려 드린다고 하고 끝냄", "looking" in t.said and "say_found" not in t.said and 7 <= after["looking"] <= 16.5, [after, t.heard])
    check("'잠시만요'는 한 번만 말함: 아주 늦을 때", len(t.times("moment")) == 1, t.heard)
    check("그때까지 답 알림은 없음", not early, early)
    check("늦은 답은 알림으로 옴", late and "1월 5일" in late[0]["text"] and [(r["result"], r["by"]) for r in talks(t.since)] == [("late", "wake"), ("answer", "late")], [late or notices(), talks(t.since)])


errors()
finish()
