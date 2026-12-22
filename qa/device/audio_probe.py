import sys
sys.path.insert(0, __file__.rsplit("/", 1)[0] + "/proto")
from lib import *
import grpc
import emulator_controller_pb2 as pb, emulator_controller_pb2_grpc as rpc

stub = rpc.EmulatorControllerStub(grpc.insecure_channel("127.0.0.1:8580"))


def tone(hz, seconds, rate):
    return (np.sin(2 * np.pi * hz * np.arange(int(rate * seconds)) / rate) * 9000).astype(np.int16)


def stream(seconds):
    fmt = pb.AudioFormat(samplingRate=RATE, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
    call_ = stub.streamAudio(fmt, timeout=seconds + 3)
    threading.Timer(seconds, call_.cancel).start()
    data = bytearray()
    first = None
    try:
        for p in call_:
            first = first or time.time()
            data += p.audio
    except grpc.RpcError as e:
        info("stream end", e.code())
    return np.frombuffer(bytes(data[: len(data) // 2 * 2]), dtype=np.int16).astype(np.float32), first


def inject(hz, seconds, rate=16000):
    x = tone(hz, seconds, rate)
    fmt = pb.AudioFormat(samplingRate=rate, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
    step = rate // 50

    def packets():
        t0 = time.time()
        for i in range(0, len(x), step):
            late = t0 + i / rate - 0.1 - time.time()
            if late > 0:
                time.sleep(late)
            yield pb.AudioPacket(format=fmt, timestamp=int(time.time() * 1e6), audio=x[i:i + step].tobytes())
    try:
        stub.injectAudio(packets(), timeout=seconds + 10)
    except grpc.RpcError as e:
        info("inject", f"{e.code()} {e.details()}")


check("부팅", boot_wait())
info("설치", adb("install", "-r", "-g", "player.apk", timeout=180))
shell("logcat -c; am start -n com.honestfamily.player/.PlayerActivity --ei hz 500")
time.sleep(3)
rec = Recorder()
x, first = stream(4)
y = rec.stop("probe_pulse")
info("gRPC 소리", [len(x) / RATE, round(float(np.median(level(x, 500)))) if len(x) > 2000 else None])
info("컴퓨터 소리", [len(y) / RATE, round(float(np.median(level(y, 500)))) if len(y) > 2000 else None])
shell("am start-foreground-service -n com.honestfamily.player/.PlayerService --ez stop true")
time.sleep(1)
for name, hz in (("컴퓨터 마이크", 700), ("gRPC 마이크", 900)):
    shell("logcat -c")
    shell(f"am start -n com.honestfamily.player/.PlayerActivity --ei listen {hz}")
    time.sleep(1)
    if hz == 700:
        w = wave.open("/tmp/t.wav", "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000); w.writeframes(tone(700, 3, 16000).tobytes()); w.close()
        info("paplay", run(["paplay", "--device=mic", "/tmp/t.wav"]))
    else:
        inject(900, 3)
    time.sleep(1)
    info(name, shell("logcat -d -s QaPlayer | grep level").replace("\n", " / "))
    time.sleep(1)
info("pactl", run(["pactl", "list", "short", "sink-inputs"]) + " | " + run(["pactl", "list", "short", "source-outputs"]))
