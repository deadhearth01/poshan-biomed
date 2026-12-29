"""Builds every sound of the watching game out of recordings of real things.

    python make.py RAW OUT      RAW holds the recordings named in sources.json, as <id>.wav

Nothing here is made by an oscillator: ducks, birds, splashes, bells, hands and laughter are
recordings, and the tunes are played on a recorded glockenspiel, marimba and tabla. All of the
recordings are in the public domain (CC0); sources.json names each with its maker.
"""
import json, os, subprocess, sys
import numpy as np, soundfile as sf

SR = 44100; RAW, OUT = sys.argv[1], sys.argv[2]; os.makedirs(OUT, exist_ok=True); rng = np.random.default_rng(4)

def raw(i, a=0., b=None):
    x, sr = sf.read(f'{RAW}/{i}.wav'); x = x if x.ndim == 1 else x.mean(1)
    if sr != SR: x = speed(x, sr / SR)
    return x[int(a * SR):None if b is None else int(b * SR)].copy()
def speed(x, r):
    """Plays faster or slower, higher or lower, as a tape does."""
    n = int(len(x) / r); return np.interp(np.arange(n) * r, np.arange(len(x)), x)
def fade(x, a=.006, b=.06):
    n, m = min(len(x) // 2, int(a * SR)), min(len(x) // 2, int(b * SR)); x = x.copy(); x[:n] *= np.linspace(0, 1, n); x[len(x) - m:] *= np.linspace(1, 0, m) ** 1.5; return x
def level(x, peak): return x * peak / max(1e-9, abs(x).max())
def cut(x, lo=0, hi=20000):
    X = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR); X *= 1 / (1 + (lo / np.maximum(f, 1)) ** 6) * 1 / (1 + (f / hi) ** 6); return np.fft.irfft(X, len(x))
def room(x, wet=.14, secs=.5):
    n = int(secs * SR); h = rng.normal(size=n) * np.exp(-np.arange(n) / SR * 11); h = cut(h, 250, 5200); h /= np.sqrt((h ** 2).sum()); m = len(x) + n; return np.fft.irfft(np.fft.rfft(x, m) * np.fft.rfft(h, m), m) * wet + np.pad(x, (0, n))
class Mix:
    def __init__(self, secs): self.x = np.zeros(int((secs + 1.) * SR)); self.secs = secs
    def add(self, t, x, g=1.): i = int(t * SR); x = x[:max(0, len(self.x) - i)]; self.x[i:i + len(x)] += x * g; return self
    def save(self, name, loud=-18., tail=.35, wet=.14): save(name, room(self.x, wet)[:int(self.secs * SR)], loud, tail)
def save(name, x, loud=-17., tail=.08):
    x = fade(x, .004, tail); tmp = f'{OUT}/{name}.wav'; sf.write(tmp, np.clip(x / max(1., abs(x).max() * 1.02), -1, 1), SR)
    r = subprocess.run(['ffmpeg', '-hide_banner', '-i', tmp, '-af', 'ebur128', '-f', 'null', '-'], capture_output=True, text=True).stderr; got = [float(l.split()[1]) for l in r.splitlines() if l.strip().startswith('I:')][-1] if len(x) > .5 * SR else None
    if got is None or got < -60: e = np.sqrt(np.convolve(x ** 2, np.ones(SR // 10) / (SR // 10), 'same').max()); got = 20 * np.log10(e + 1e-9) - 3
    g = 10 ** ((loud - got) / 20); g = min(g, 1.6 * .84 / max(1e-9, abs(x).max())); y = x * g; y = np.where(abs(y) > .6, np.sign(y) * (.6 + .28 * np.tanh((abs(y) - .6) / .28)), y)
    sf.write(tmp, y, SR); subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '4', f'{OUT}/{name}.ogg'], check=True); print(f'{name:16s} {len(y) / SR:5.2f} s  peak {abs(y).max():.2f}')

# ---- instruments ----
def pitch(x):
    y = x[int(.05 * SR):int(.05 * SR) + SR]; P = abs(np.fft.rfft(y * np.hanning(len(y)), 4 * SR)); P[:4 * 150] = 0; return np.argmax(P) / 4
GLOCK = {}
for i in (348874, 348871, 348880, 348888, 348884, 348891, 348895, 348907, 348911, 348917, 348918, 348921): x = raw(i); x = x[np.argmax(abs(x) > .04 * abs(x).max()):]; GLOCK[pitch(x)] = level(x, .9)
def glock(f, secs=1.6, g=1.):
    p = min(GLOCK, key=lambda q: abs(np.log2(q / f))); return fade(speed(GLOCK[p], f / p)[:int(secs * SR)], .001, .3) * g
def wood(f, secs=.7):
    """A soft marimba underneath, from the glockenspiel's own bars two octaves down with the ring taken off."""
    x = glock(f * 4, 2.); y = speed(x, .25)[:int(secs * SR)]; return fade(cut(y, 60, 2600), .003, .25)
def hit(i, secs=.6): x = raw(i); x = x[np.argmax(abs(x) > .05 * abs(x).max()):]; return level(fade(x[:int(secs * SR)], .001, .15), .9)
GE, NA, TE, TUN = hit(130408, .7), hit(130422, .5), hit(130418, .25), hit(130416, .7); BELLS = level(cut(raw(235465, 1., 1.24), 1800), .5); CLAPS = [level(fade(raw(411059, a - .02, a + .16), .002, .05), .9) for a in (.08, .64, .80, 1.40)]
S = [1, 9 / 8, 5 / 4, 3 / 2, 5 / 3]  # the five notes of Bhupali, or Mohanam: glad, and known from cradle songs
def note(n, base=1046.5): o, d = divmod(n, 5); return base * 2 ** o * S[d]

def tune(secs, melody, beat=.5, drums=True, bells=True, bass=True, claps=False, g=1.):
    m = Mix(secs); t = 0.
    for n, l in melody:
        if n is not None: m.add(t, glock(note(n), 1.4), .5 * g * (.92 + .16 * rng.random()))
        t += l * beat
    k = 0
    while k * beat / 2 < secs - .05:
        u = k * beat / 2 + rng.normal() * .003; u = max(0., u); s = k % 16
        if bass and k % 4 == 0: m.add(u, wood(note([0, 0, 3, 3, 4, 4, 3, 3][(k // 4) % 8] - 10), .8), .75)
        if bass and k % 4 == 2: m.add(u, wood(note([2, 2, 5, 5, 6, 6, 5, 5][(k // 4) % 8] - 10), .5), .38)
        if drums:  # keherwa, eight to the bar
            for d, at, v in ((GE, (0, 4, 10, 12), .62), (NA, (2, 6, 14), .34), (TUN, (8,), .40), (TE, (3, 5, 7, 11, 13, 15), .16)):
                if s in at: m.add(u, d, v * (.9 + .2 * rng.random()))
        if bells and k % 2 == 1: m.add(u, BELLS, .20)
        if claps and s in (4, 12): m.add(u, CLAPS[(k // 8) % 4], .5)
        k += 1
    return m

# ---- each figure in its own voice ----
quack = raw(233103, .68, 2.44); duck = Mix(1.7); duck.add(0., cut(quack, 200, 9000), 1.); duck.save('snd_duck', -17, .1, .05)
bird = Mix(2.); bird.add(0., cut(raw(431746, 6.55, 8.5), 300), 1.); bird.save('snd_bird', -18, .2, .04)
splash = Mix(1.7); drip = raw(395280); splash.add(0., raw(391949), 2.2).add(.30, raw(319637, 0, 1.2), .35).add(.55, drip[int(.3 * SR):int(1.5 * SR)], .7); splash.save('snd_fish', -18, .2, .1)
g = Mix(1.7); [g.add(.11 * i, glock(note(n), 1.3), .55) for i, n in enumerate((0, 2, 3, 5, 7))]; g.add(0., cut(raw(424249, 1., 2.6), 900), .10); g.save('snd_butterfly', -19, .4, .2)
b = Mix(1.6); at, gap, v = 0., .44, 1.
for i in range(8): b.add(at, speed(TUN, 1.12 + .02 * i), v); at += gap; gap *= .74; v *= .80
b.save('snd_ball', -17, .15, .1)
e = Mix(1.5); e.add(0., cut(raw(350413, .38, 1.85), 120, 8000), 1.); e.save('snd_gaju', -18, .15, .12)
# ---- to call a child back ----
s = Mix(1.2); s.add(0., raw(240015, .16, 1.1), 1.); s.save('snd_squeak', -18, .1, .05)
l = Mix(2.9); l.add(0., raw(395197, 4.66, 7.6), 1.); l.save('snd_laugh', -17, .2, .06)
c = Mix(1.5); c.add(0., raw(267900, .05, 1.4), 1.); c.save('snd_bell', -19, .4, .05)
# ---- tunes ----
tune(9., [(0, 1), (2, 1), (3, 2), (4, 1), (3, 1), (2, 2), (1, 1), (2, 1), (3, 1), (2, 1), (1, 2), (0, 4)], drums=False, bells=False).save('snd_glide', -21, .8, .2)
tune(10., [(5, 1), (4, 1), (3, 1), (2, 1), (3, 1), (3, 1), (4, 2), (5, 1), (4, 1), (3, 1), (2, 1), (1, 1), (2, 1), (0, 2), (3, 1), (4, 1), (5, 2)], drums=True).save('snd_choice', -20, .8)
tune(6., [(5, .5), (5, .5), (6, 1), (5, 1), (3, 1), (4, .5), (4, .5), (5, 1), (3, 2), (5, .5), (6, .5), (7, 1), (5, 2)], claps=True).save('snd_dance', -18, .6)
h = Mix(2.2); [h.add(.25 * i, glock(note(n), 1.6), .4) for i, n in enumerate((3, 5))]; h.save('snd_cue', -23, .9, .25)
r = Mix(1.2); [r.add(.09 * i, glock(note(n), 1.2), .5) for i, n in enumerate((5, 7, 8, 10))]; r.add(0., CLAPS[1], .3).add(.18, CLAPS[2], .3).add(.36, CLAPS[0], .3); r.save('snd_reward', -18, .4, .15)
p = Mix(.35); p.add(0., cut(raw(168861, *json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'sources.json')))['pop']), 120), 1.); p.save('snd_pop', -17, .1, .05)
