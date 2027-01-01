from kit import *


def care(on):
    unlock()
    launch()
    home()
    if on:
        shell(f"am broadcast --user 0 -n {APP}/.CareReceiver")
        until(lambda: asks(), 5, 0.3)
    return bool(asks())


def trial(turn, with_care):
    had = care(with_care)
    dark()
    went = called_out()
    seen = until(lambda: top() == "FoundActivity", 7, 0.2)
    during = bool(asks())
    said = [] if seen else system_screen(f"trial{turn}")
    quit_ring()
    after = until(lambda: asks(), 4, 0.3) is not None
    return {"다른 알림": had, "울림": went, "화면": bool(seen), "울리는 동안 다른 알림": during, "끝난 뒤 다른 알림": after, "까닭": said}


API = start(korean=False)
ready()
settle()
normal()
info("무음으로", hush("vibrate"))
info("잠금 번호", shell("locksettings set-pin 1234"))
home()
new = [trial(1, True), trial(2, True), trial(3, False), trial(4, True)]
for row in new:
    check("다른 알림이 있어도 울리면 화면이 뜨고, 끝나면 그 알림이 돌아옴", row["울림"] and row["화면"] and not row["울리는 동안 다른 알림"] and row["끝난 뒤 다른 알림"] == row["다른 알림"], row)
shell("locksettings clear --old 1234")
check("죽은 적 없음", not crashes(), crashes()[:1])
finish()
