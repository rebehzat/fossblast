"""Generate short, original struck-glass tones. All levels are linear amplitudes."""
import math
from pathlib import Path
import struct
import wave
import sys

out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
rate = 32000
for name, decay, melody in [
    ('pluck', 0.045, [523.25]),
    ('sweep', 0.105, [659.25, 987.77, 1318.51]),
    ('bloom', 0.125, [659.25, 830.61, 987.77, 1318.51, 1661.22]),
    ('prism', 0.084, [587.33, 880.0, 1108.73, 1479.98, 1760.0, 1174.66]),
    ('rest', 0.145, [659.25, 493.88, 392.0]),
]:
    gap = 0.108 if name == 'rest' else 0.058
    duration = decay*5 + (len(melody)-1)*gap
    samples = bytearray()
    for i in range(math.ceil(rate*duration)):
        value = 0
        for j, freq in enumerate(melody):
            t = i/rate - j*gap
            if t < 0:
                continue
            angle = 2*math.pi*freq*t
            env = min(1.0, t/0.004)*math.exp(-t/decay)
            value += env*(math.sin(angle) + 0.21*math.sin(2.005*angle) + 0.08*math.sin(3.96*angle))
        fade = min(1.0, (duration-i/rate)/0.018)
        samples += struct.pack('<h', int(15500 * math.tanh(value) * fade))
    with wave.open(str(out/(name+'.wav')), 'wb') as f:
        f.setparams((1, 2, rate, 0, 'NONE', ''))
        f.writeframes(samples)
