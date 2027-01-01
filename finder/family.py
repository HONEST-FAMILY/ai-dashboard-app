import json
import struct
import sys

MARK, PADDING, MAGIC, PAGE = 0x68666e64, 0x42726577, b"APK Sig Block 42", 4096


def notes(block):
    at = 0
    while at < len(block):
        size, mark = struct.unpack_from("<QI", block, at)
        yield mark, block[at + 12:at + 8 + size]
        at += 8 + size


def note(mark, body):
    return struct.pack("<QI", len(body) + 4, mark) + body


def put(apk, people):
    end = len(apk) - 22
    assert apk[end:end + 4] == b"PK\x05\x06"
    listing = struct.unpack_from("<I", apk, end + 16)[0]
    assert apk[listing - 16:listing] == MAGIC
    size = struct.unpack_from("<Q", apk, listing - 24)[0]
    start = listing - size - 8
    assert struct.unpack_from("<Q", apk, start)[0] == size
    letter = json.dumps(people, ensure_ascii=False, separators=(",", ":")).encode()
    inside = b"".join(note(mark, body) for mark, body in notes(apk[start + 8:listing - 24]) if mark not in (MARK, PADDING))
    inside += note(MARK, letter)
    short = -(len(inside) + 32) % PAGE
    if short:
        inside += note(PADDING, bytes((short if short >= 12 else short + PAGE) - 12))
    size = struct.pack("<Q", len(inside) + 24)
    block = size + inside + size + MAGIC
    return apk[:start] + block + apk[listing:end + 16] + struct.pack("<I", start + len(block)) + apk[end + 20:]


def family(rows):
    people = []
    for row in rows:
        number = "".join(c for c in row.get("number", "") if c in "0123456789")
        assert number.startswith("0") and 9 <= len(number) <= 11, "전화번호를 다시 볼 것"
        people.append({"name": row.get("name") or f"{number[:3]}-{number[3:-4]}-{number[-4:]}", "number": number})
    assert people, "넣을 번호가 없음"
    return people


if __name__ == "__main__":
    source, target = sys.argv[1:3]
    people = family(json.load(sys.stdin))
    with open(source, "rb") as f:
        apk = f.read()
    with open(target, "wb") as f:
        f.write(put(apk, people))
    print(len(people), "명 넣음")
