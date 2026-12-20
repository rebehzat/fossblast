"""Four bars of original swing in D at 120 BPM. Render mono PCM for a static AudioTrack."""
import math
from pathlib import Path
import random
import struct
import sys

RATE = 32000
STEP = RATE // 8
SIZE = 64 * STEP
drums = [0.0] * SIZE
music = [0.0] * SIZE
rng = random.Random(802)
tau = 2 * math.pi


def voice(bus, step, duration, attack, decay, gain, wave):
    # Wrap every tail around the downbeat, including the last offbeat hat.
    first = round(step * STEP)
    count = round(duration * RATE)
    for i in range(count):
        t = i / RATE
        env = min(1.0, t / attack, (count - i) / (RATE * .012))
        bus[(first + i) % SIZE] += gain * env * math.exp(-t / decay) * wave(t)


def kick(t):
    # Integrate a rapid pitch descent into a sustained low D.
    a = tau * (73.42 * t + 2.45 * (1 - math.exp(-68 * t)))
    return math.sin(a) + .27 * math.sin(2 * a) + .21 * math.sin(17 * a) * math.exp(-240 * t)


def noise():
    # The difference of consecutive samples gives the hats their bright edge.
    previous = 0.0

    def bright(t):
        nonlocal previous
        value = rng.uniform(-1, 1)
        high = value - previous
        previous = value
        return high

    return bright


def note(step, key, length, gain, bass=False):
    f = 440 * 2 ** ((key - 69) / 12)
    def tone(t):
        a = tau * f * t
        return math.sin(a) + (.46 if bass else .24) * math.sin(2*a) + .13 * math.sin(3*a)
    voice(music, step, length, .004, .14 if bass else .076, gain, tone)


for bar in range(4):
    base = bar * 16
    for hit in [0, 4, 8, 12]:
        voice(drums, base+hit, .31, .0016, .071, .87, kick)
    for hit in [4, 12]:
        voice(drums, base+hit, .18, .001, .042, .42, lambda t: math.sin(tau*196*t))
        for offset in [0, .094, .184]:
            voice(drums, base+hit+offset, .133, .001, .036, .17, noise())
    for hit in range(0, 16, 2):
        off = hit % 4 == 2
        voice(drums, base+hit, .14, .001, .036 if off else .016, .19 if off else .09, noise())
    for hit in ([3, 11, 15] if bar % 2 else [7, 13]):
        voice(drums, base+hit+.07, .126, .002, .023, .08, noise())

    root, chord = [(38, [54, 57, 64]), (35, [50, 54, 61]),
                   (31, [50, 57, 59]), (33, [52, 59, 61])][bar]
    for hit, interval in [(0, 0), (3.06, 12), (6, 7), (8, 0), (10, 12), (14, 7)]:
        note(base+hit, root+interval, .31 if hit in (0, 8) else .19, .33, True)
    for hit in [2, 7.07, 10, 14]:
        for j, key in enumerate(chord):
            note(base+hit+j*.054, key, .24, .117)
    if bar % 2:
        for j, key in enumerate([69, 66, 64]):
            note(base+13+j*1.07, key, .232, .095)

samples = []
for i in range(SIZE):
    # Give the kick the first few milliseconds of each beat.
    elapsed = (i % (4*STEP)) / RATE
    value = drums[i] + music[i] * (1 - .67 * math.exp(-elapsed / .06))
    samples.append(round(21600 * math.tanh(value)))

if len(samples) != 8 * RATE or abs(samples[-1] - samples[0]) > 1200:
    raise ValueError("Unexpected loop length or boundary discontinuity")
Path(sys.argv[1]).write_bytes(struct.pack('<%dh' % SIZE, *samples))
