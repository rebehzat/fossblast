"""Check the PCM format, seamless seam, dynamics and repeatability."""
import math
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest

class BeatTest(unittest.TestCase):
    def test_loop(self):
        script = Path(__file__).with_name("beat.py")
        with tempfile.TemporaryDirectory() as d:
            a, b = Path(d)/"a.pcm", Path(d)/"b.pcm"
            for path in (a, b):
                subprocess.run([sys.executable, str(script), str(path)], check=True)
            raw = a.read_bytes()
            self.assertEqual(raw, b.read_bytes())
            self.assertEqual(len(raw), 8 * 32000 * 2)
            samples = struct.unpack("<256000h", raw)
            peak = max(map(abs, samples))
            rms = math.sqrt(sum(x*x for x in samples) / len(samples))
            self.assertLessEqual(abs(samples[-1]-samples[0]), 1200)
            self.assertLessEqual(peak, 22000)
            self.assertGreater(rms, 3500)
            # Controlled peaks keep the background audible at a quiet game volume.
            self.assertLess(peak/rms, 4.4)
            self.assertLess(abs(sum(samples)/len(samples)), 100)

if __name__ == "__main__":
    unittest.main()
