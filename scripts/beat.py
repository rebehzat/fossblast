"""Original four-bar electro-house loop, 120 BPM in D. Mono 32 kHz PCM."""
import math
from pathlib import Path
import random
import struct
import sys

RATE = 32000
STEP = RATE // 8
SIZE = 64 * STEP
TAU = 2 * math.pi
drums = [0.0] * SIZE
bass = [0.0] * SIZE
keys = [0.0] * SIZE
lead = [0.0] * SIZE
rng = random.Random(27019)


def voice(bus, step, length, attack, decay, gain, waveform, release=.025):
    """Damped voice whose tails wrap across the loop instead of truncating."""
    start = round(step * STEP)
    count = round(length * RATE)
    for i in range(count):
        t = i / RATE
        env = min(1, t / attack, (count-i-1)/(RATE*release))
        bus[(start+i) % SIZE] += gain * env * math.exp(-t/decay) * waveform(t)


def kick(t):
    phase = TAU * (54*t + 1.9*(1-math.exp(-92*t)))
    return math.sin(phase) + .21*math.sin(2*phase) + .10*math.sin(7*phase)*math.exp(-125*t)


def band_noise(slow=.08, fast=.68, edge=.15):
    low = high = 0.0
    def sample(t):
        nonlocal low, high
        white = rng.uniform(-1, 1)
        low += slow*(white-low)
        high += fast*(white-high)
        return (high-low) + edge*(white-high)
    return sample


def note(bus, step, key, length, gain, kind):
    f = 440 * 2**((key-69)/12)
    if kind == "bass":
        def tone(t):
            a = TAU*f*t
            bright = math.exp(-t/.074)
            return math.sin(a)+.43*math.sin(2*a)+bright*(.25*math.sin(3*a)+.14*math.sin(5*a))
        voice(bus, step, length, .009, .25, gain, tone, .032)
    elif kind == "pad":
        def tone(t):
            a=TAU*f*t
            # Slow detuning and a soft upper partial rather than a buzzy saw.
            return .52*math.sin(a)+.24*math.sin(a*1.003)+.24*math.sin(a*.997)+.13*math.sin(2*a)
        voice(bus, step, length, .10, .73, gain, tone, .16)
    else:
        def tone(t):
            a=TAU*f*t
            bright=math.exp(-t/.065)
            return math.sin(a)+.22*math.sin(2*a)+bright*(.22*math.sin(3.01*a)+.09*math.sin(4*a))
        voice(bus, step, length, .005, .16, gain, tone, .065)


# Four voicings synchronize with the four Hyper clear chords.
progression = [(38, (62,66,69,73)), (35, (59,62,66,69)),
               (31, (55,59,62,69)), (33, (57,61,64,69))]
bass_patterns = [
    [(0,0,3.7), (4.1,0,2.0), (7,12,1.4), (9,0,2.7), (12,7,1.7), (14.1,12,1.7)],
    [(0,0,3.4), (4.1,7,2.0), (7.1,12,1.3), (9,0,2.6), (12,0,1.8), (14,7,1.9)],
    [(0,0,3.5), (4,0,2.2), (7,12,1.5), (9,7,2.4), (12,0,1.8), (14,12,1.8)],
    [(0,0,3.5), (4,0,2), (7,7,1.7), (9,12,2.6), (12,0,1.7), (14,7,1.0), (15.1,12,.8)],
]
for bar, (root, chord) in enumerate(progression):
    base=16*bar
    for hit in (0,4,8,12):
        voice(drums, base+hit, .38, .0015, .082, .82, kick)
    if bar == 3:
        voice(drums, base+15, .12, .002, .03, .19, kick)

    for hit in (4,12):
        voice(drums, base+hit+.035, .14, .002, .037, .22,
              lambda t: math.sin(TAU*(175*t+1.05*(1-math.exp(-35*t)))))
        for shift, gain in ((0,.29), (.10,.21), (.22,.17)):
            voice(drums, base+hit+shift, .17, .0018, .053, gain, band_noise(.055,.65,.06))
    for hit in range(16):
        if hit%4==2:
            voice(drums, base+hit+.04, .24, .004, .064, .19, band_noise(.13,.38,.63))
        elif hit%2==0 or hit in (3,7,11,15):
            velocity = .08 if hit%2==0 else .065
            voice(drums, base+hit+(.12 if hit%2 else 0), .095, .002, .022, velocity, band_noise(.12,.58,.57))

    for step, interval, length in bass_patterns[bar]:
        note(bass, base+step, root+interval, STEP/RATE*length, .48, "bass")

    # Subtle chord bed and syncopated bright keys, leaving the SFX space.
    for key in chord:
        note(keys, base+.1, key-12, 1.72, .072, "pad")
    for hit in (2.08, 6.15, 10.0, 13.12):
        for j,key in enumerate(chord):
            note(keys, base+hit+j*.026, key, .28, .073 if j<3 else .082, "pluck")

# A short, original call-and-response motif, not a constant melody.
for step,key in [(5.1,81),(7.05,76),(11.0,78),(16+11.05,74),(16+13.1,76),
                 (32+5.1,79),(32+7.05,74),(32+11.05,71),(48+10.1,73),(48+13.0,76)]:
    note(lead,step,key,.32,.115,"pluck")

# Circular delay keeps reflections seamless across the boundary.
for bus, delay, amount in ((keys,.19,.12),(lead,.375,.19),(lead,.75,.075)):
    n=round(delay*RATE)
    dry=bus[:]
    for i in range(SIZE):
        bus[i]+=dry[(i-n)%SIZE]*amount

mix=[]
for i in range(SIZE):
    elapsed=(i%(4*STEP))/RATE
    duck=1-.60*math.exp(-elapsed/.055)
    mix.append(drums[i]+duck*(bass[i]+keys[i]+lead[i]))
dc=sum(mix)/SIZE
# Soft peak control plus generous headroom for SoundPool cues.
samples=[round(21500*math.tanh(1.1*(v-dc))) for v in mix]
if len(samples)!=8*RATE or abs(samples[-1]-samples[0])>1200:
    raise ValueError("Unexpected loop length or boundary discontinuity")
Path(sys.argv[1]).write_bytes(struct.pack("<%dh"%SIZE,*samples))
