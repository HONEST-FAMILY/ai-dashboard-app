from kit import *


def spoil():
    lib = shell(f"ls $(dirname $(pm path {APP} | head -1 | cut -d: -f2))/lib/*/libonnxruntime.so")
    shell(f"am force-stop {APP}")
    blocks = int(shell(f"stat -c %s {lib}")) // 4096
    before = shell(f"md5sum {lib}")
    said = shell(f"dd if=/dev/zero of={lib} bs=4096 seek={blocks * 4 // 10} count={blocks * 4 // 10} conv=notrunc")
    if API < 30 or shell(f"md5sum {lib}") == before:
        said = shell(f"echo broken > {lib}; ls -l {lib}")
    return lib, said[-160:]


def silence():
    hush("vibrate")
    if ringer() in ("NORMAL", ""):
        shell("input keyevent 224; wm dismiss-keyguard; input keyevent 3")
        time.sleep(1)
        for _ in range(14):
            shell("input keyevent 25")
            time.sleep(0.3)
    return ringer()


def told():
    return [r["title"] for r in asks()]


def rings(name):
    silence()
    dark()
    went, _ = twice()
    check(name, went, (shell(f"pidof {APP}"), len(crashes())))
    if went:
        time.sleep(3)
        check("3초 뒤에도 계속 울림", loud() and (API < 30 or playing()), (loud(), playing()))
    hang()
    if went:
        check("끊긴 뒤 '찾았어요' 화면이 뜸", until(lambda: top() == "FoundActivity", 8, 0.3), top())
    time.sleep(1)
    if loud():
        quit_ring()
    time.sleep(3)
    forget()


API = start(korean=False)
if API < 28:
    install()
    free()
    typed()
    launch()
    tap(find(rid="row_voice"))
    time.sleep(1)
    home()
else:
    ready(voice=True)
shell(f"appops set {APP} AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore")
settle()
normal()
info("망가뜨린 소리 라이브러리", spoil())
launch()
info("넣은 것", saved())
home()
info("무음으로", silence())
dark()
check("듣기 시작하면 앱이 죽는 폰이 됨", until(crashes, 25, 1), len(crashes()))
time.sleep(12)
check("한 번만 죽고 더는 안 죽음", len(crashes()) == 1, len(crashes()))
check("듣기를 껐다고 알림", until(lambda: "부르는 소리 듣기를 껐어요" in told(), 20, 1), told())
check("듣는 일꾼은 사라짐", not service("EarService")["up"], service("EarService"))
shot("broken_notice")
for turn in range(1, 4):
    rings(f"그래도 전화 두 번에 울림 ({turn}번째)")
    time.sleep(4)
check("울린 뒤에도 그 알림이 남아 있음", until(lambda: "부르는 소리 듣기를 껐어요" in told(), 6, 1), told())
check("그사이 더 죽지 않음", len(crashes()) == 1, len(crashes()))
light()
launch()
check("앱을 열면 스위치가 꺼져 있음", until(lambda: saved("voice") == "false", 5), saved("voice"))
check("앱을 열면 알림이 사라짐", until(lambda: not told(), 5), told())
shot("broken_app")
tap(find(rid="row_voice"))
time.sleep(1)
check("다시 켤 수 있음", saved("voice") == "true", saved("voice"))
home()
dark()
check("다시 켜면 한 번 더 해 보고 죽음", until(lambda: len(crashes()) == 2, 25, 1), len(crashes()))
check("다시 껐다고 알림", until(lambda: "부르는 소리 듣기를 껐어요" in told(), 20, 1), told())
rings("그 뒤에도 전화 두 번에 울림")
check("모두 두 번만 죽음", len(crashes()) == 2, len(crashes()))
finish()
