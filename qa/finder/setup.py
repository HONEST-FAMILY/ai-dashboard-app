from kit import *


def person(name, number):
    shell("content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:")
    row = re.findall(r"_id=(\d+)", shell("content query --uri content://com.android.contacts/raw_contacts --projection _id --sort '_id DESC'"))
    if not row:
        return False
    data = "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:" + row[0]
    shell(f"{data} --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'{name}'")
    shell(f"{data} --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:'{number}' --bind data2:i:2")
    return True


def step():
    return (find(rid="text_step_count") or {}).get("text", ""), (find(rid="text_step_title") or {}).get("text", "")


def press(*words):
    for _ in range(8):
        for word in words:
            node = find(rid=word[1:]) if word.startswith("#") else find(word) or None
            if node:
                tap(node)
                return word
        time.sleep(0.7)
    return None


API = start()
info("말", shell("getprop persist.sys.locale"))
person("아들", "010-0000-1234")
install_from_web()
launch()
shot("s1_family")
check("처음 열면 가족 넣기부터", "가족" in step()[1], step())
info("첫 화면", texts())
tap(find(rid="button_pick"))
until(lambda: find("아들"), 30, 1)
shot("s1_pick")
picked = press("아들")
time.sleep(2)
if top() != "MainActivity":
    info("고르는 화면", texts()[:12])
    press("010-0000-1234", "01000001234", "모바일", "휴대전화", "완료", "추가", "선택")
    time.sleep(2)
if "가족" in step()[1]:
    info("연락처 앱이 안 열려 직접 넣음", (picked, top(), texts()[:8]))
    shell("input keyevent 4")
    time.sleep(1)
    launch()
    tap(find(rid="button_type"))
    time.sleep(1)
    tap(find(rid="edit_name"))
    shell("input text Son")
    tap(find(rid="edit_number"))
    shell("input text 01000001234")
    shell("input keyevent 111")
    shot("s1_type")
    tap(find(rid="button1") or find("넣기"))
    time.sleep(1)
else:
    check("연락처에서 고른 사람이 그대로 들어감", "아들" in texts(), texts())
check("가족을 넣으면 다음 단계로", "가족" not in step()[1], step())
shot("s2_calls")
check("전화 허락 단계", "전화" in step()[1], step())
tap(find(rid="button_next"))
time.sleep(1.5)
shot("s2_ask")
info("묻는 말", texts())
for _ in range(3):
    if not press("#permission_allow_button"):
        break
    time.sleep(1.5)
    if top() == "MainActivity":
        break
info("다음", step())
if "알림" in step()[1]:
    shot("s3_notices")
    tap(find(rid="button_next"))
    time.sleep(1.5)
    shot("s3_ask")
    press("#permission_allow_button")
    time.sleep(1.5)
check("배터리 단계", "쉴 때" in step()[1], step())
shot("s4_awake")
tap(find(rid="button_next"))
time.sleep(1.5)
shot("s4_ask")
info("묻는 말", texts())
press("#button1", "허용")
time.sleep(1.5)
check("배터리 제한이 풀림", APP in shell("dumpsys deviceidle whitelist"))
if API >= 30:
    check("안 쓰는 앱 단계", "몇 달" in step()[1], step())
    shot("s5_kept")
    tap(find(rid="button_next"))
    time.sleep(2.5)
    shot("s5_settings")
    seen = texts()
    info("설정 화면", seen)
    switch = None
    for _ in range(5):
        rows = nodes()
        label = next((i for i, n in enumerate(rows) if "사용하지 않" in (n.get("text") or "")), None)
        switch = label is not None and next((n for n in rows[label:] if n.get("checkable") == "true" or "Switch" in n.get("class", "")), rows[label])
        if switch:
            break
        shell("input swipe 540 1700 540 700 300")
        time.sleep(1)
    shot("s5_switch")
    info("스위치 말", [n.get("text") for n in nodes() if "사용" in (n.get("text") or "")])
    tap(switch)
    time.sleep(1)
    shell("input keyevent 4")
    time.sleep(1.5)
    if top() != "MainActivity":
        shell("input keyevent 4")
        time.sleep(1.5)
ready_now = find("준비됐어요")
shot("s6_ready")
check("다 하면 '준비됐어요'", ready_now, (step(), texts()[:8]))
info("준비된 화면", texts())
hush("silent")
rec = Recorder()
time.sleep(0.5)
at = rec.now()
tap(find(rid="button_try"))
time.sleep(4)
shot("s7_try")
check("'지금 울려 보기'를 누르면 바로 울리고 끄는 화면이 뜸", loud() and top() == "FoundActivity", top())
time.sleep(1.5)
shell("input tap 500 400")
check("아무 데나 눌러도 꺼짐", until(lambda: not loud(), 4, 0.1))
x = rec.stop("try")
check("크게 들림", decibel(x, at + 3.8, at + 5) > -12, decibel(x, at + 3.8, at + 5))
check("끄면 앱 화면으로 돌아옴", until(lambda: top() == "MainActivity", 5), top())
home()
time.sleep(1)
went, early = twice()
check("방금 준비한 폰이 무음에서 가족 전화 두 번에 울림", went and not early)
time.sleep(2)
shot("s8_call")
shell("input keyevent 25")
until(lambda: not loud(), 4)
hang()
launch()
tap(find(rid="button_remove"))
time.sleep(1)
shot("s9_remove")
tap(find(rid="button1") or find("지우기"))
time.sleep(1)
check("가족을 지우면 다시 첫 단계", "가족" in step()[1], step())
check("죽은 적 없음", "FATAL EXCEPTION" not in shell("logcat -d -s AndroidRuntime:E"), shell("logcat -d -s AndroidRuntime:E | head -20"))
finish()
