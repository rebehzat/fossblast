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


def pitch(midi):
    return 440 * 2 ** ((midi - 69) / 12)


def arcade(name, length, notes):
    """Render a mallet attack, soft fundamental and glass harmonics for each note."""
    samples = [0.0] * round(rate * length)
    for start, key, gain, decay in notes:
        frequency = pitch(key)
        offset = round(start * rate)
        for i in range(min(len(samples) - offset, round(rate * decay * 6))):
            t = i / rate
            env = math.exp(-t / decay)
            a = 2 * math.pi * frequency * t
            body = math.sin(a) + 0.18 * math.sin(2.003 * a)
            strike = 0.41 * math.sin(3.01 * a) + 0.11 * math.sin(4.97 * a)
            samples[offset+i] += gain * min(1, t / .003) * env * (body + env**3 * strike)
    data = bytearray()
    for i, sample in enumerate(samples):
        # A low reflection adds space. Leave headroom for overlapping placements.
        echo = samples[i-3104] * .13 if i >= 3104 else 0
        fade = min(1, (len(samples) - 1 - i) / (.038 * rate))
        data += struct.pack('<h', round(20600 * math.tanh(sample + echo) * fade))
    with wave.open(str(out / (name + '.wav')), 'wb') as sound:
        sound.setparams((1, 2, rate, 0, 'NONE', ''))
        sound.writeframes(data)


arcade('drop', .216, [(0, 50, .78, .032), (.006, 81, .55, .044), (.026, 88, .21, .033)])
# Four voicings in D major. The shared high E connects consecutive clears.
for step, (root, chord) in enumerate([
    (50, [66, 69, 73, 76]), (47, [62, 66, 69, 76]),
    (43, [59, 62, 69, 76]), (45, [61, 64, 71, 76]),
]):
    notes = [(0, root, .65, .115), (.006, root + 12, .39, .095)]
    for j, key in enumerate(chord):
        notes.append((.018 + .047 * j, key, .44, .127))
        notes.append((.031 + .047 * j, key + 12, .18, .074))
    arcade('chord' + str(step), .644, notes)
    lift = [(.204, root + 12, .52, .16), (.208, root + 19, .32, .144)]
    for j, key in enumerate([chord[1], chord[2], chord[3], 81]):
        lift.append((.215 + .042 * j, key + 12, .32, .111))
    arcade('cascade' + str(step), .856, notes + lift)
