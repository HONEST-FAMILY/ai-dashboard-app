from kit import *

FAMILY = [{"name": "형", "number": "010-0000-1234"}, {"name": "", "number": "010-0000-5678"}, {"number": "01000004321"}]
MARK = b"\x64\x6e\x66\x68"


def put():
    said = subprocess.run([sys.executable, HERE + "/../../finder/family.py", "app.apk", "given.apk"], input=json.dumps(FAMILY), capture_output=True, text=True)
    return check("설치 파일에 번호를 넣음", said.returncode == 0 and MARK in open("given.apk", "rb").read(), (said.stdout + said.stderr).strip()[-300:])


def family():
    return [(p["name"], p["number"]) for p in json.loads(saved("family") or "[]")]


def rows():
    return [t for t in texts() if re.search(r"010-0000|^형$|아들", t)]


def step():
    return (find(rid="text_step_count") or {}).get("text", ""), (find(rid="text_step_title") or {}).get("text", "")


API = start()
put()
shell(f"pm uninstall {APP}")
install("given.apk", grant=False)
launch()
shot("given_first")
info("처음 연 화면", texts()[:10])
check("번호를 안 넣어도 가족 셋이 이미 들어 있음", family() == [("형", "01000001234"), ("010-0000-5678", "01000005678"), ("010-0000-4321", "01000004321")], family())
check("가족 넣기를 건너뛰고 네 단계 가운데 첫 단계부터", step()[0] == "1 / 4" and "누가 전화했는지" in step()[1], step())
check("이름 없는 번호는 한 줄로만 보임", rows().count("010-0000-5678") == 1 and rows().count("형") == 1, rows())
for permission in ("READ_PHONE_STATE", "READ_CALL_LOG", "POST_NOTIFICATIONS"):
    shell(f"pm grant {APP} android.permission.{permission}")
shell(f"appops set {APP} AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore")
free()
launch()
shot("given_ready")
check("허락을 마치면 준비됐어요", find("준비됐어요"), texts()[:4])
home()
settle()
normal()
info("진동으로", hush("vibrate"))
took = once(AUNT)
check("미리 들어 있던 번호로 한 번 걸면 바로 울림", took, took)
info("알림에 나오는 말", [r["text"] for r in notices()])
hang(AUNT)
check("끊으면 꺼짐", hushed(3))
light()
launch()
for _ in range(3):
    shell("input swipe 540 1700 540 700 200")
time.sleep(0.8)
gone = [n for n in nodes() if n.get("content-desc") == "010-0000-4321 지우기"]
tap(gone[0] if gone else None)
time.sleep(1)
tap(find(rid="button1"))
time.sleep(1)
check("하나를 지움", len(family()) == 2, family())
shell(f"am force-stop {APP}")
launch()
check("다시 열어도 지운 번호가 되살아나지 않음", len(family()) == 2, family())
home()
install("given.apk", grant=False)
time.sleep(4)
launch()
check("다시 깔아도 지운 번호가 되살아나지 않음", len(family()) == 2, family())
home()
shell(f"pm uninstall {APP}")
install(grant=True)
launch()
check("번호를 안 넣은 파일은 가족 넣기부터", step()[0] == "1 / 5" and family() == [], (step(), family()))
if API >= 28:
    shelf((("큰아들", SON),))
    free()
    launch()
    home()
    install("given.apk", grant=True)
    check("쓰던 폰에 덮어 깔면 앱을 안 열어도 번호가 더해지고, 넣어 둔 이름은 그대로", until(lambda: len(family()) == 3, 20, 1) and family()[0] == ("큰아들", SON), family())
    time.sleep(2)
    hush("vibrate")
    took = once(AUNT)
    check("앱을 안 열어도 새 번호로 울림", took, took)
    hang(AUNT)
    check("끊으면 꺼짐", hushed(3))
check("죽은 적 없음", not crashes(), crashes()[:1])
finish()
