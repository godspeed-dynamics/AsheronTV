#!/usr/bin/env python3
"""Makes every sound of AsheronTV into res/raw (needs numpy). Change a sound here, run this, then ./build.sh.
Home screen: theme_l.wav and theme_r.wav are a loop without a seam, notch.wav, ring_in.wav and ring_out.wav are single sounds.
Arcade (battle.wav, a loop, and a_*.wav): only what a chip of the 80s could do: pulse waves, a stepped triangle and shift-register noise, 15 volume steps, changed 60 times a second."""
import wave, pathlib, zlib
import numpy as np

RATE, OUT = 48000, pathlib.Path(__file__).resolve().parent / "res/raw"

def save(name, x, rate=RATE, peak=0.8):
    x = np.asarray(x, float); x = x / np.abs(x).max() * peak
    with wave.open(str(OUT / f"{name}.wav"), "wb") as f:
        f.setnchannels(1 if x.ndim == 1 else 2); f.setsampwidth(2); f.setframerate(rate); f.writeframes((x * 32767).round().astype("<i2").tobytes())
    print(f"{name:12} {len(x) / rate:5.2f} s  rms {20 * np.log10(np.sqrt((x ** 2).mean())):6.1f} dB")

# ---- home screen: a slow choir in a cathedral in space, in D minor (the brighter church kind)

def room(x, rate, sec, seed, bright):
    """A huge hall. The end of the loop rings on into its beginning, so there is no seam."""
    n = len(x); t = np.arange(n) / rate; r = np.random.default_rng(seed).normal(size=n) * np.exp(-t * 6.9 / sec) * np.minimum(1, t / 0.03)
    f = np.fft.rfftfreq(n, 1 / rate); h = np.fft.rfft(r) / (1 + (f / bright) ** 2); h /= np.sqrt((np.abs(h) ** 2).mean()); return np.fft.irfft(np.fft.rfft(x) * h, n)

def theme():
    rate, bar = 16000, 4; n = rate * bar * 8      # SoundPool takes 1 MB a sound: 32 s, left and right each a file of its own
    def put(x, y, at): i = (int(at * rate) + np.arange(len(y))) % n; np.add.at(x, i, y)
    def swell(sec, up, down): t = np.arange(int(sec * rate)) / rate; return t, np.sin(np.pi / 2 * np.clip(t / up, 0, 1)) ** 2 * np.sin(np.pi / 2 * np.clip((sec - t) / down, 0, 1)) ** 2
    def voices(f, sec, up, down, r, men=5):
        """Men singing 'oh': several, never quite together, through the shape of a mouth."""
        t, e = swell(sec, up, down); y = np.zeros(len(t))
        for _ in range(men):
            p = 2 * np.pi * np.cumsum(f * 2 ** ((r.normal() * 7 + 9 * np.minimum(1, t / 1.2) * np.sin(2 * np.pi * r.uniform(4.4, 5.4) * t + r.uniform(0, 6))) / 1200)) / rate + r.uniform(0, 6)
            for k in range(1, int(3200 / f) + 1):
                h = f * k; y += np.sin(k * p) / k ** 0.6 * (np.exp(-((h - 430) / 170) ** 2) + 0.55 * np.exp(-((h - 820) / 200) ** 2) + 0.10 * np.exp(-((h - 2600) / 350) ** 2) + 0.12 * np.exp(-h / 300))
        return y * e / men
    chords = ["D3 A3 D4", "D3 A3 F4", "A#2 F3 D4", "C3 G3 E4", "D3 A3 F4", "F3 C4 A4", "G2 D3 B3", "A2 E3 A3"]
    chant = [("D4", 4, 3), ("A4", 7, 2.5), ("G4", 9.5, 1.5), ("F4", 11, 2), ("G4", 13, 3), ("A4", 16, 3), ("C5", 19, 1.5), ("A4", 20.5, 3.5), ("B4", 24, 2), ("G4", 26, 2), ("A4", 28, 4)]
    for side, name in enumerate(("theme_l", "theme_r")):
        r = np.random.default_rng(20 + side); choir = np.zeros(n); deep = np.zeros(n); chips = np.zeros(n)
        for i, c in enumerate(chords):
            tones = [hz(q) for q in c.split()]
            for f in tones: put(choir, 0.5 * voices(f, bar + 2.2, 1.6, 2.0, r), i * bar - 0.6)
            t, e = swell(bar + 1.6, 1.2, 1.4); f = tones[0] / (1 if tones[0] < 110 else 2)      # strings below, with their octave so that small speakers have them too
            put(deep, e * sum(np.sin(2 * np.pi * f * k * (1 + d) * t) / k ** 1.1 for k in range(1, 7) for d in (-.0016, .0013)), i * bar - 0.4)
            up = [tones[0] * 4, tones[1] * 4, tones[2] * 4, tones[1] * 4]      # an old chip far away in the hall
            for k in range(8):
                if (k + side) % 2: continue
                q = int(rate * 0.30); u = np.arange(q) / rate; p = up[k % 4] * u; w = sum(np.sin(2 * np.pi * h * p) / h for h in (1, 3, 5, 7) if h * up[k % 4] < 7000)
                put(chips, w * np.round(15 * np.exp(-u * 9)) / 15 * np.minimum(1, (0.3 - u) / 0.02) * (0.6 + 0.4 * np.sin(np.pi * (i + k / 8) / 4)), i * bar + k * 0.5)
        for q, at, sec in chant: put(choir, 1.25 * voices(hz(q) / 2, sec + 0.9, 0.35, 0.9, r, 7) + 0.5 * voices(hz(q), sec + 0.9, 0.6, 0.9, r, 4), at)
        norm = lambda x: x / x.std(); choir, deep, chips = norm(choir), norm(deep), norm(chips)
        x = 0.45 * choir + 0.9 * norm(room(choir, rate, 4.5, 30 + side, 1800)) + 0.45 * deep + 0.10 * chips + 0.22 * norm(room(chips, rate, 3.5, 40 + side, 3500))
        f = np.fft.rfftfreq(n, 1 / rate); save(name, np.fft.irfft(np.fft.rfft(x) * (f > 40), n), rate, 0.8)

# ---- the chip

OVER, FRAME = 4, 60
def chip(kind, freq, vol, duty=0.5):
    """One voice. freq and vol: one value for each 1/60 s; vol 0..15."""
    m = max(len(freq), len(vol)); hold = RATE * OVER // FRAME
    fit = lambda a: np.repeat(np.pad(np.asarray(a, float), (0, m - len(a)), "edge"), hold)
    f, v = fit(freq), np.round(np.clip(fit(vol), 0, 15)) / 15; p = np.cumsum(f) / (RATE * OVER)
    if kind == "pulse": x = np.where(p % 1 < duty, 1.0, -1.0) - (2 * duty - 1)
    elif kind == "tri": x = np.abs(np.floor((p % 1) * 32) - 15.5) / 7.75 - 1
    else:      # noise: freq is how often the register moves on; "buzz" is its short, metallic version
        bits, s = [], 1; tap = 6 if kind == "buzz" else 1; long = 93 if kind == "buzz" else 32767
        for _ in range(long): bits.append(s & 1); s = s >> 1 | ((s ^ s >> tap) & 1) << 14
        x = np.array(bits)[np.floor(p).astype(int) % long] * 2.0 - 1
    x = x * v; n = len(x); s = np.fft.rfft(x); f = np.fft.rfftfreq(n, 1 / (RATE * OVER)); s[f > 15000] = 0      # down to the real rate without false tones
    return np.fft.irfft(s, n)[::OVER]

def mix(*voices):
    """(voice, loudness, starts at frame)"""
    at = [int(o * RATE / FRAME) for _, _, o in voices]; x = np.zeros(max(a + len(v) for a, (v, _, _) in zip(at, voices)) + 480)
    for a, (v, g, _) in zip(at, voices): x[a:a + len(v)] += v * g
    x -= np.convolve(np.pad(x, (1200, 1199), "edge"), np.ones(2400) / 2400, "valid") * 0.3; x[-240:] *= np.linspace(1, 0, 240); return x

def fall(a, b, n): return np.geomspace(a, b, n)
def fade(a, n, b=0): return np.linspace(a, b, n)
NAMES = dict(zip("C C# D D# E F F# G G# A A# B".split(), range(12)))
def hz(s): return 440 * 2 ** ((NAMES[s[:-1]] + 12 * int(s[-1]) - 57) / 12)
def tune(kind, text, step, vol=12, duty=0.5, ring=0):
    """'E4 G4:2 -' : notes, how many steps each one lasts, - is silence, + between notes is a chord as chips play it, one after the other."""
    f, v = [], []
    for w in text.split():
        s, _, k = w.partition(":"); n = int(float(k or 1) * step)
        if s == "-": f += [100] * n; v += [0] * n; continue
        c = [hz(q) * 2 ** (-2 / 12) for q in s.split("+")]; f += [c[i // 2 % len(c)] * (1 + (0.006 * np.sin(i * 0.9) if len(c) == 1 and i > 14 else 0)) for i in range(n)]
        v += [max(ring, vol * (1 - 0.65 * i / n)) if i < n - 1 or n < 4 else 0 for i in range(n)]
    f += [f[-1]] * 6; v += [0] * 6
    return chip(kind, f, v, duty)

def dark(x, top):
    x = np.tanh(2.6 * x / np.abs(x).max())      # driven hard: small TV speakers cannot play the deepest part, but they can play its overtones
    f = np.fft.rfftfreq(len(x), 1 / RATE); return np.fft.irfft(np.fft.rfft(x) * (f > 45) / (1 + (f / top) ** 4) ** 0.5, len(x))      # no glitter: this is thick metal

def clank(low, n, a=15):
    """A heavy piece of metal is struck: a falling thud, a dull ring of tones that do not fit together, and the chip's metallic noise."""
    die = lambda v, k: v * np.exp(-np.arange(n) / k)
    return [(chip("tri", low * (1 + 1.6 * np.exp(-np.arange(n) / 2.0)), die(a, n / 2.6)), 1.0, 0), (chip("pulse", [low * 2.02] * n, die(a * .8, n / 3.2), .5), .40, 0),
            (chip("pulse", [low * 3.37] * n, die(a * .7, n / 4), .25), .30, 0), (chip("pulse", [low * 5.43] * n, die(a * .6, n / 6), .25), .16, 0),
            (chip("buzz", fall(low * 60, low * 22, n), die(a, n / 9)), .55, 0), (chip("noise", fall(2600, 500, n), die(a, n / 10)), .60, 0)]
def grind(teeth, gap, f, a):
    """Teeth of a big gear going by, each one a dull scrape; gap: frames between them."""
    k = int(sum(gap[:teeth])); v, p = np.zeros(k), np.zeros(k); at = 0
    for i in range(teeth):
        g = gap[i]; v[at:at + g] = a * (1 - 0.5 * i / teeth) * np.linspace(1, .35, g); p[at:at + g] = np.linspace(1.25, .8, g); at += g
    return [(chip("noise", f * 26 * p, v), .55, 0), (chip("pulse", f * p, v, .5), .38, 0), (chip("buzz", f * 34 * p, v), .22, 0)]
def later(l, by, loud=1): return [(v, g * loud, o + by) for v, g, o in l]

def controls():
    """Heavy rings of dark metal. Sounds.java plays them slower for the bigger rings."""
    # a plate comes to the top: the ring lurches, its teeth scrape past slower and slower, it locks
    save("notch", dark(mix(*later(clank(78, 16, 11), 0, .75), *later(grind(4, [2, 3, 3, 4], 62, 12), 1), *later(clank(92, 26), 12)), 2600), peak=0.8)
    # to another ring: a bolt slides and falls home, deeper on the way in, higher on the way out
    for name, one, two, slide in (("ring_in", 104, 66, (120, 58)), ("ring_out", 70, 98, (58, 120))):
        g = fall(*slide, 14); v = fade(6, 14, 12)
        save(name, dark(mix(*later(clank(one, 14, 12), 0, .8), (chip("pulse", g, v, .5), .4, 2), (chip("noise", g * 24, v), .45, 2), *later(clank(two, 34), 15)), 2400), peak=0.8)

def battle():
    """The music while you play: 16 bars, 167 beats a minute, D minor with the flat second. The second half is the melody of the theme, now in a hurry."""
    global FRAME; keep, FRAME = FRAME, 200 / 3; six = 6; steps = 256      # a sixteenth is 6 frames of 1/66.7 s
    def line(kind, notes, shape, duty=.5, bend=0):
        """notes: {step: (hz, steps long)}; shape(frame, frames) -> volume"""
        f, v = np.full(steps * six, 100.0), np.zeros(steps * six)
        for at, (h, long) in notes.items():
            for j in range(int(long * six)):
                q = (at * six + j) % len(f); f[q] = (h[j // 2 % len(h)] if isinstance(h, list) else h) * (1 + bend * np.sin(j * .75) * min(1, j / 20)); v[q] = shape(j, long * six)
        return chip(kind, f, v, duty)
    roots = "D2 D2 D2 D#2 D2 D2 A#1 A1 D2 D2 A#1 C2 D2 F2 G1 A1".split()
    thirds = "D4+F4+A4 D4+F4+A4 D4+F4+G#4 D#4+G4+A#4 D4+F4+A4 D4+F4+G#4 D4+F4+A#4 C#4+E4+A4 D4+F4+A4 D4+F4+A4 D4+F4+A#4 E4+G4+C5 D4+F4+A4 F4+A4+C5 D4+G4+B4 C#4+E4+A4".split()
    bass, sub, arp, lead, echo, kick, snare, hat = ({} for _ in range(8))
    for b, (r, c) in enumerate(zip(roots, thirds)):
        o = b * 16
        for i in range(16):
            if i % 4 != 1: up = 2 if i in (6, 14) else 1.5 if i == 11 else 1; bass[o + i] = (hz(r) * 2 * up, 1); sub[o + i] = (hz(r) * up * (2 if hz(r) < 50 else 1), 1)      # a gallop
            hat[o + i] = (9000 if i % 4 == 2 else 14000, .5)
        for i in ((0, 6, 8, 14) if b % 2 else (0, 3, 8, 10)): kick[o + i] = (0, 1.4)
        for i in ((4, 12, 14, 15) if b % 8 == 7 else (4, 12)): snare[o + i] = (0, 1.3)
        t = [hz(q) for q in c.split("+")]
        for i in range(0, 16, 2): arp[o + i] = (t[[0, 1, 2, 1, 0, 2, 1, 2][i // 2]] * (2 if b >= 8 else 1), 1.5)
    # first half: a threat, short and low. second half: the chant (one bar here is one bar there)
    for b, n in ((0, "D4:0:3 D#4:3:3 D4:6:4 A3:10:4"), (2, "D4:0:3 F4:3:3 G#4:6:8"), (3, "G4:0:6 D#4:6:8"), (4, "D4:0:3 D#4:3:3 D4:6:4 A4:10:5"), (5, "G#4:0:6 F4:6:9"), (6, "A#4:0:6 A4:6:4 F4:10:5"), (7, "E4:0:6 C#4:6:4 A3:10:5"),
                 (8, "D5:0:12 A4:12:4"), (9, "A4:0:6 G4:6:6 F4:12:4"), (10, "F4:0:4 G4:4:11"), (11, "G4:0:8 E4:8:4 G4:12:4"), (12, "A4:0:12 C5:12:4"), (13, "C5:0:2 A4:2:13"), (14, "B4:0:8 G4:8:8"), (15, "A4:0:10 C#5:10:6")):
        for q in n.split(): p, at, long = q.split(":"); lead[b * 16 + int(at)] = (hz(p), int(long)); echo[b * 16 + int(at) + 3] = (hz(p), int(long))
    solid = lambda a, end: lambda j, n: a if j < n - 1 and j < 2 else a * (1 - (1 - end) * j / n) if j < n - 1 else 0
    v = [(line("pulse", bass, solid(13, .4), .25), .50), (line("tri", sub, solid(15, .7)), .75), (line("pulse", arp, solid(8, .2), .125), .26), (line("pulse", lead, solid(13, .55), .5, .007), .36), (line("pulse", echo, solid(6, .4), .25, .007), .22)]
    size = len(v[0][0]); x = sum(a[:size] * g for a, g in v); hold = six * 720
    def hit(where, voice, g):
        for at in where: i = (at * hold + np.arange(len(voice))) % size; x[i] += voice * g
    hit(kick, chip("tri", 48 + 190 * np.exp(-np.arange(9) / 1.7), fade(15, 9, 3)), 1.0); hit(snare, chip("noise", fall(9000, 3500, 9), fade(13, 9)), .42); hit(snare, chip("tri", fall(260, 130, 5), fade(12, 5)), .4)
    for tone in (9000, 14000): hit([at for at, (f, _) in hat.items() if f == tone], chip("noise", [tone * 1.5] * 3, [6, 3, 1]), .20)
    s = np.fft.rfft(np.tanh(x * .8)); m = 22050 * size // RATE; s = s[:m // 2 + 1] / (1 + (np.fft.rfftfreq(m, 1 / 22050) / 6500) ** 4) ** .5; s[0] = 0      # to a lower rate, so that 23 s stay under SoundPool's 1 MB
    FRAME = keep; save("battle", np.fft.irfft(s, m), 22050, .85)

def arcade():
    s = lambda name, *v, peak=0.8: save("a_" + name, mix(*v), peak=peak)
    # yours
    # the gun is the turning ring of the home screen, cut short so that quick fire stays clear; the beam is a bigger piece of the same metal
    gun = lambda low, n: dark(mix(*later(clank(low, n, 13), 0, .9), *later(grind(2, [2, 3], low * .8, 12), 1), *later(clank(low * 1.18, n), 6, .7)), 2600)
    save("a_shot", gun(66, 10), peak=.8); save("a_beam", gun(50, 15), peak=.8)
    s("hit", (chip("buzz", [7000, 5200, 5200], [10, 7, 3]), 1, 0), peak=.45)
    s("power", (tune("pulse", "E4 B4 E5 G5 B5 E6:3", 3, 12, .25), 1, 0), (tune("pulse", "- E4 B4 E5 G5 B5:3", 3, 5, .25), .8, 1))
    s("die", (chip("noise", fall(14000, 500, 48), fade(15, 48)), 1, 0), (chip("pulse", [f * (1.25 if i // 3 % 2 else 1) for i, f in enumerate(fall(620, 45, 44))], fade(13, 44, 1), .5), .8, 2), (chip("tri", fall(160, 30, 30), fade(15, 30)), .8, 0))
    # theirs
    # a snarl: two voices a devil's interval apart, sagging, shaken fast between two pitches
    snarl = lambda f, n: np.array([q * (1.19 if j % 2 else 1) for j, q in enumerate(fall(f, f * .42, n))])
    save("a_foe", dark(mix((chip("pulse", snarl(233, 15), np.r_[7, 12, 15, fade(14, 12, 1)], .25), .9, 0), (chip("pulse", snarl(330, 15), np.r_[5, 10, 13, fade(12, 12, 1)], .125), .7, 0),
        (chip("buzz", fall(5200, 1500, 13), fade(12, 13)), .45, 0), (chip("tri", snarl(116, 17), fade(15, 17)), .8, 0)), 3400), peak=.8)
    s("pop", (chip("noise", fall(11000, 2200, 12), fade(14, 12)), 1, 0), (chip("pulse", fall(520, 90, 9), fade(11, 9), .5), .7, 0), peak=.7)
    s("rock", (chip("noise", fall(3800, 900, 15), fade(14, 15)), 1, 0), (chip("tri", fall(150, 45, 10), fade(15, 10)), .8, 0), peak=.65)
    s("boom", (chip("noise", np.r_[fall(9000, 1800, 8), fall(6000, 450, 28)], np.r_[fade(15, 8, 9), fade(14, 28)]), 1, 0), (chip("tri", fall(190, 32, 26), fade(15, 26)), .9, 0))
    s("part", (chip("buzz", fall(9000, 1500, 14), fade(13, 14)), .8, 0), (chip("noise", fall(5000, 700, 20), fade(13, 20)), .9, 1), peak=.75)
    s("warn", *[(chip("pulse", [330 + 190 * abs((i % 28) / 14 - 1) for i in range(28)][::-1], fade(12, 28, 8), .5), .8, k * 30) for k in range(3)], *[(chip("tri", [82.4] * 24, fade(15, 24, 6)), .9, k * 30) for k in range(3)], peak=.7)
    blow = [(chip("noise", fall(8000 + 900 * (k % 3), 600, 22), fade(13, 22)), .7, k * 9) for k in range(7)]
    s("fall", *blow, (chip("noise", fall(12000, 180, 80), fade(15, 80)), 1, 14), (chip("tri", fall(220, 25, 86), fade(15, 86)), 1, 4), peak=.9)
    # the game itself. Written in E, played in D like the music (tune).
    s("title", (tune("pulse", "E3 B3 E4:2 F4:2 E4:6", 6, 12, .25), .8, 0), (tune("tri", "E2:4 F2:2 E2:6", 6, 15), 1, 0), (chip("noise", fall(9000, 700, 18), fade(12, 18)), .6, 0))
    s("coin", (tune("pulse", "B5 E6:7", 4, 13, .5), 1, 0), (tune("pulse", "- B5 E6:7", 4, 4, .5), .8, 2), peak=.65)
    s("stage", (tune("pulse", "E4 G4 B4 E5 D5 B4 C5 D5 E5:5", 6, 12, .25), .75, 0), (tune("pulse", "B3 E4 G4 B4 A4 F#4 G4 A4 B4:5", 6, 9, .5), .5, 0), (tune("tri", "E2 E3 E2 E3 D2 D3 C2 D2 E2:5", 6, 15), 1, 0))
    s("launch", (chip("noise", np.r_[fall(900, 14000, 26), fall(14000, 1500, 34)], np.r_[fade(4, 26, 14), fade(14, 34)]), .8, 0), (chip("pulse", np.r_[fall(80, 900, 30), fall(900, 200, 26)], np.r_[fade(5, 30, 11), fade(11, 26)], .125), .6, 0), peak=.65)
    s("clear", (tune("pulse", "E4 E4 E4 G4:2 F#4 G4 B4:2 E5:5", 5, 13, .25), .75, 0), (tune("pulse", "B3 B3 B3 E4:2 D4 E4 G4:2 E4+G4+B4:5", 5, 9, .5), .55, 0), (tune("tri", "E2 E2 E2 C2:2 D2:2 B1:2 E2:5", 5, 15), 1, 0))
    s("extra", (tune("pulse", "E5 G5 E6 C6 D6 G6:3", 5, 12, .5), 1, 0), peak=.6)
    s("over", (tune("pulse", "E5:2 D5:2 C5:2 B4:3 A4 G4 F#4:2 E4:8", 7, 12, .25), .75, 0), (tune("pulse", "B4:2 B4:2 G4:2 G4:3 E4 E4 D#4:2 E3+G3+B3:8", 7, 8, .5), .5, 0), (tune("tri", "E3:2 G2:2 C3:2 G2:3 C3 A2 B2:2 E2:8", 7, 15), 1, 0))
    s("warp", (chip("pulse", np.r_[fall(60, 2400, 34), fall(2400, 90, 22)], np.r_[fade(5, 34, 13), fade(13, 22)], .125), .7, 0), (chip("noise", np.r_[fall(700, 20000, 34), fall(16000, 500, 30)], np.r_[fade(3, 34, 12), fade(15, 30)]), .8, 0), peak=.7)
    s("end", (tune("pulse", "E4 G4 B4 E5:3 D5 E5 F#5 G5:3 F#5 D5 E5 F#5 G#5:12", 7, 13, .25), .75, 0), (tune("pulse", "B3 E4 G4 B4:3 B4 C5 D5 B4+D5+G5:3 A4 A4 C5 C5 E4+G#4+B4:12", 7, 9, .5), .5, 0), (tune("tri", "E2:3 G2 G3 G2 D2:3 G2 G3 G2 D3 C3 D3 E2 E3 B2 E2:9", 7, 15), 1, 0))      # ends in major: they made it
    s("record", (tune("pulse", "G5 B5 D6 G6 D6 G6:2", 3, 11, .25), 1, 0), peak=.5)
    s("pause", (tune("pulse", "E5 B4 E5 B4", 4, 11, .5), 1, 0), peak=.5)

if __name__ == "__main__":
    theme(); controls(); battle(); arcade()
