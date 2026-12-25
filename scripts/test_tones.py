"""Check the audio resource contract without an Android SDK."""
import hashlib
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import wave

script = Path(__file__).with_name("tones.py")
classic = ("pluck", "sweep", "bloom", "rest")
hyper = ("drop", *(f"chord{i}" for i in range(4)), *(f"cascade{i}" for i in range(4)))
with tempfile.TemporaryDirectory() as tmp:
    a, b = Path(tmp)/"a", Path(tmp)/"b"
    subprocess.run([sys.executable, str(script), str(a)], check=True)
    subprocess.run([sys.executable, str(script), str(b)], check=True)
    assert {f.stem for f in a.glob("*.wav")} == set(classic + hyper)
    seen = set()
    for name in classic + hyper:
        resource = a/(name+".wav")
        assert resource.read_bytes() == (b/resource.name).read_bytes(), name
        with wave.open(str(resource), "rb") as wav:
            assert (wav.getnchannels(), wav.getsampwidth(), wav.getframerate()) == (1, 2, 32000)
            frames = wav.getnframes()
            data = struct.unpack(f"<{frames}h", wav.readframes(frames))
        assert data[0] == data[-1] == 0, name
        peak = max(map(abs, data))
        assert 3000 < peak < 24000, (name, peak)
        assert hashlib.sha256(resource.read_bytes()).digest() not in seen, name
        seen.add(hashlib.sha256(resource.read_bytes()).digest())
        if name == "drop":
            assert frames <= 5120, "placement should be short and responsive"
        if name.startswith("cascade"):
            assert frames > 24000, "multi-line celebrations should have room to finish"
    print("13 distinct deterministic PCM cues; levels, endpoints and durations passed")
