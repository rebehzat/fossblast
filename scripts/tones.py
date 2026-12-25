"""Generate original Classic tones and layered Hyper feedback. All levels are linear amplitudes."""
import math
import random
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


def strike(samples, start, freq, gain, decay, brightness=.5):
    """A soft tuned mallet with separately damped resonant partials."""
    offset = round(start * rate)
    for i in range(min(len(samples) - offset, round(rate * decay * 6))):
        t = i / rate
        a = 2 * math.pi * freq * t
        env = math.exp(-t / decay)
        onset = min(1, t / .0028)
        body = math.sin(a) + .19 * math.sin(2 * a)
        glass = (.29 * math.sin(2.76 * a) + .12 * math.sin(4.08 * a))
        samples[offset+i] += gain * onset * (env * body + brightness * env**3 * glass)


def impact(samples, start, gain, seed, low=185):
    """A compact wooden/rubber contact: descending body and soft noise transient."""
    rng = random.Random(seed)
    offset = round(start * rate)
    state = phase = 0.0
    for i in range(min(len(samples) - offset, round(.085 * rate))):
        t = i / rate
        phase += 2 * math.pi * (low + 180 * math.exp(-t / .015)) / rate
        white = rng.uniform(-1, 1)
        state += .17 * (white - state)
        noise = (white - state) * .25
        body = math.sin(phase) * math.exp(-t / .022)
        click = (state + noise) * math.exp(-t / .009)
        samples[offset+i] += gain * min(1, t / .0018) * (.78 * body + .72 * click)


def save_hyper(name, samples, level=.52, reflect=True):
    """Short, quiet reflections and bounded peak; mono-safe, no runtime processing."""
    dry = samples[:]
    if reflect:
        for delay, gain in ((.041, .10), (.079, .07), (.133, .038)):
            n = round(delay * rate)
            for i in range(n, len(samples)):
                samples[i] += gain * dry[i-n]
    # Fade to silence at the PCM boundary, avoiding clicks when voices overlap.
    fade_length = round(.024 * rate)
    for i in range(len(samples)):
        samples[i] *= min(1, i / 48, (len(samples)-1-i) / fade_length)
    peak = max(map(abs, samples), default=0)
    scale = level * 32767 / max(peak, .001)
    data = bytearray()
    for sample in samples:
        data += struct.pack('<h', round(sample * scale))
    with wave.open(str(out / (name + '.wav')), 'wb') as sound:
        sound.setparams((1, 2, rate, 0, 'NONE', ''))
        sound.writeframes(data)


drop = [0.0] * round(rate * .148)
impact(drop, 0, .85, 151)
strike(drop, .004, pitch(74), .21, .029, .25)
strike(drop, .004, pitch(81), .14, .019, .4)
save_hyper('drop', drop, .46, reflect=False)

# Same four D-major voicings as the Hyper beat. Each clear has a low contact,
# a warm chord and a bell-like shimmer; cascades get a second rising flourish.
for step, (root, chord) in enumerate([
    (50, [66, 69, 73, 76]), (47, [62, 66, 69, 76]),
    (43, [59, 62, 69, 76]), (45, [61, 64, 71, 76]),
]):
    clear = [0.0] * round(rate * .60)
    impact(clear, 0, .42, 200+step, 155)
    strike(clear, .008, pitch(root+12), .47, .13, .12)
    for j, key in enumerate(chord):
        strike(clear, .016 + .039*j, pitch(key), .33, .115, .68)
        strike(clear, .029 + .039*j, pitch(key+12), .075, .07, .74)
    save_hyper('chord' + str(step), clear[:], .52)

    cascade = clear + [0.0] * (round(rate * .86) - len(clear))
    impact(cascade, .18, .19, 300+step, 205)
    strike(cascade, .19, pitch(root+19), .27, .115, .24)
    for j, key in enumerate([chord[1], chord[2], chord[3], 81]):
        strike(cascade, .202 + .044*j, pitch(key+12), .18, .135, .82)
    save_hyper('cascade' + str(step), cascade, .60)
