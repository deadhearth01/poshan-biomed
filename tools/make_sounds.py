"""Makes every sound module 2 plays, from arithmetic alone: no recordings, no licences.

    python3 tools/make_sounds.py        (needs numpy and ffmpeg)

The two friends talk in babble on purpose. It carries the rhythm and tune of friendly speech,
works the same for a Hindi, Telugu or English family, and needs no voice to be installed on
the phone. Its loudness follows the same curve as the drawn mouths (chatter() in Motion.kt),
so lips and voice agree.
"""
import os, subprocess, tempfile, wave
import numpy as np

SR = 32000
OUT = os.path.join(os.path.dirname(__file__), "..", "android", "app", "src", "main", "res", "raw")
rng = np.random.default_rng(11)


def times(seconds): return np.arange(int(SR * seconds)) / SR
def ease(t, a, b): x = np.clip((t - a) / (b - a), 0, 1); return x * x * (3 - 2 * x)
def fades(x, a=0.01, b=0.05):
    t = np.arange(len(x)) / SR; end = len(x) / SR
    return x * ease(t, 0, a) * (1 - ease(t, end - b, end))
def note(n): return 440 * 2 ** ((n - 69) / 12)


def bell(freq, seconds, bright=1.0):
    t = times(seconds)
    return sum(a * np.sin(2 * np.pi * freq * m * t) * np.exp(-t * d) for m, a, d in ((1, 1, 4.5), (2.76, .45 * bright, 8), (5.4, .22 * bright, 14), (8.9, .1 * bright, 22)))


def pluck(freq, seconds):
    t = times(seconds)
    return sum(np.sin(2 * np.pi * freq * k * t) / k ** 1.5 * np.exp(-t * (3 + 1.6 * k)) for k in range(1, 9))


def place(track, sound, at, gain=1.0):
    i = int(at * SR); n = min(len(sound), len(track) - i)
    if n > 0: track[i:i + n] += gain * sound[:n]


VOWELS = {"a": (900, 1450, 2850), "i": (360, 2700, 3400), "u": (400, 950, 2700), "e": (580, 2250, 3100), "o": (570, 1050, 2800)}


def voice(seconds, pitch, vowels, loudness):
    """pitch(t) in Hz; vowels as [(time, letter)]; loudness(t) 0..1."""
    t = times(seconds); f0 = pitch(t) * (1 + 0.012 * np.sin(2 * np.pi * 5.6 * t)); phase = 2 * np.pi * np.cumsum(f0) / SR
    at = np.array([v[0] for v in vowels]); F = np.array([VOWELS[v[1]] for v in vowels])
    formants = [np.interp(t, at, F[:, j]) for j in range(3)]
    out = np.zeros_like(t)
    for k in range(1, 26):
        f = k * f0
        gain = sum(g / (1 + ((f - fm) / bw) ** 2) for g, fm, bw in zip((1, .6, .28), formants, (110, 150, 230)))
        out += np.where(f < SR * .45, gain * k ** -.7 * np.sin(k * phase), 0)
    return out * loudness(t)


def chatter(t):
    w = lambda r, p=0: np.abs(np.sin(2 * np.pi * (t * r + p)))
    return np.clip(w(2.35) * (.55 + .45 * w(.83, .2)) * 1.05, 0, 1)


def babble(base, offset, seed):
    r = np.random.default_rng(seed); seconds = 2.85
    beats = np.arange(0, seconds + .3, 1 / 4.7); letters = [(b, r.choice(list("aieou"))) for b in beats]
    tune = np.interp(np.linspace(0, 1, 7), np.linspace(0, 1, 7), base * np.array([1, 1.25, 1.05, 1.32, 1.1, 1.38, .92]) * r.uniform(.94, 1.06, 7))
    return fades(voice(seconds, lambda t: np.interp(t, np.linspace(0, seconds, 7), tune), letters,
                       lambda t: chatter(t + offset) ** .8 * ease(t, 0, .2) * (1 - ease(t, 2.65, 2.85))))


def getters():
    def rising(ns, tone, gap=.13):
        x = np.zeros(int(SR * 2.0))
        for i, n in enumerate(ns): place(x, tone(note(n), 1.2), .05 + i * gap)
        return x
    yield rising([72, 76, 79, 84, 88], bell)
    yield rising([67, 74, 79, 83, 86, 91], pluck, .11)
    x = rising([84, 79, 84, 88], bell, .2); yield x
    x = np.zeros(int(SR * 2.0))
    for i in range(9):                                   # a rattle
        n = rng.normal(0, 1, int(SR * .07)); n = np.diff(n, prepend=0) * np.exp(-np.arange(len(n)) / SR * 55); place(x, n, .05 + i * .16, .5 + .3 * (i % 2))
    place(x, bell(note(91), 1.0), 1.45, .8); yield x
    t = times(2.0); slide = 320 * 2 ** (1.5 * ease(t, .05, .75)); yield fades(np.sin(2 * np.pi * np.cumsum(slide) / SR) * np.exp(-1.6 * t)) + rising([91, 96], bell, .15) * .5   # slide whistle
    yield rising([79, 79, 86, 86, 88, 88, 86], pluck, .15)


def music(seconds, chords, melody, beat, lively):
    x = np.zeros(int(SR * seconds)); bar = 4 * beat
    for b in range(int(np.ceil(seconds / bar))):
        c = chords[b % len(chords)]
        for i in range(8 if lively else 4): place(x, pluck(note(c[i % 3]), 1.0), b * bar + i * bar / (8 if lively else 4), .5)
        for i, n in enumerate(melody[b % len(melody)]):
            if n: place(x, bell(note(n), .9, .6), b * bar + i * bar / len(melody[b % len(melody)]), .55 if lively else .32)
        if lively:
            for i in range(4):
                t = times(.18); place(x, np.sin(2 * np.pi * (60 + 90 * np.exp(-t * 40)) * t) * np.exp(-t * 18), b * bar + i * beat, 1.2)
                n = rng.normal(0, 1, int(SR * .05)); place(x, np.diff(n, prepend=0) * np.exp(-np.arange(len(n)) / SR * 90), b * bar + (i + .5) * beat, .25)
    return fades(x, .05, .5)


def save(name, x, peak=.8):
    x = x / (np.abs(x).max() + 1e-9) * peak
    with tempfile.NamedTemporaryFile(suffix=".wav") as f:
        with wave.open(f.name, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", f.name, "-c:a", "libvorbis", "-q:a", "2", os.path.join(OUT, name + ".ogg")], check=True)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for i, g in enumerate(getters()): save(f"snd_getter_{i}", fades(g, .002, .2))
    C, Am, F, G = (60, 64, 67), (57, 60, 64), (53, 57, 60), (55, 59, 62)
    save("snd_glide", music(9.0, [C, F, G, C], [[79, 81, 84, 81], [77, 81, 84, 0], [79, 83, 86, 83], [84, 0, 79, 0]], .5, False), .55)
    # The same quiet tune for both halves of a choice, so neither side owns the sound.
    save("snd_choice", music(10.0, [C, Am, F, G], [[76, 0, 79, 0], [72, 0, 76, 0], [77, 0, 81, 0], [79, 0, 74, 0]], .62, False), .4)
    save("snd_dance", music(6.0, [C, F, C, G], [[72, 76, 79, 76, 84, 0, 79, 0], [77, 81, 84, 81, 77, 0, 81, 0], [79, 76, 72, 76, 79, 0, 84, 0], [83, 79, 74, 79, 86, 0, 84, 0]], .37, True), .75)
    for i in range(3):
        save(f"snd_talk_left_{i}", babble(330, 0.0, 20 + i))
        save(f"snd_talk_right_{i}", babble(255, 0.31, 40 + i))
    cue = np.zeros(int(SR * 4.0))                        # "he-llo!", a gasp of interest, then a drawn-out "aah"
    place(cue, voice(.95, lambda t: np.interp(t, [0, .3, .5, .95], [300, 420, 380, 290]), [(0, "e"), (.3, "e"), (.5, "o"), (.95, "o")], lambda t: ease(t, 0, .05) * (1 - ease(t, .28, .36)) + ease(t, .38, .46) * (1 - ease(t, .75, .95))), .35)
    place(cue, voice(.55, lambda t: 330 + 330 * ease(t, 0, .45), [(0, "o"), (.55, "u")], lambda t: ease(t, 0, .08) * (1 - ease(t, .35, .55))), 1.72)
    place(cue, voice(1.0, lambda t: 470 - 190 * ease(t, .1, 1.0), [(0, "a"), (1.0, "a")], lambda t: ease(t, 0, .1) * (1 - ease(t, .55, 1.0))), 2.55, .9)
    save("snd_cue", cue)
    reward = np.zeros(int(SR * 1.3))
    for i, n in enumerate([84, 88, 91, 96, 91, 96]): place(reward, bell(note(n), .8), i * .09)
    save("snd_reward", fades(reward, .002, .2))
    save("snd_shift", fades(bell(note(93), .5) + .6 * np.pad(bell(note(98), .4), (int(SR * .1), 0))[:int(SR * .5)], .002, .1), .6)
    t = times(.14); save("snd_pop", np.sin(2 * np.pi * np.cumsum(260 + 900 * np.exp(-t * 28)) / SR) * np.exp(-t * 30))
    print(len(os.listdir(OUT)), "sounds,", sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT)) // 1024, "KB")
