"""The films and the loose figures of the watching game.

    python films.py talk_te /out --gpu            one film, as numbered pictures
    python films.py list                          their names and lengths

Beside the pictures each film writes where its faces, mouths and toys are in every frame
(0 to 1 across and down), so the app can compare that with where the child looked.
"""
import sys, os, json, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cast import *; from animals import *; from garden import *; from toys import *; import stage

FPS = 24
smooth = lambda x: (lambda t: t * t * (3 - 2 * t))(float(np.clip(x, 0, 1)))
def between(t, a, b, soft=.3): return smooth((t - a) / soft) * (1 - smooth((t - b + soft) / soft))
def shut(t, seed, every=3.1):
    """Eyes close for a moment, never quite regularly."""
    r = np.random.default_rng(seed); at = r.uniform(.6, 1.8); v = 0.
    while at < t + 1: v = max(v, float(np.clip(1.25 - abs(t - at) / .075, 0, 1))); at += every * r.uniform(.6, 1.4)
    return v
spring = lambda t: 0. if t <= 0 else 1 - math.exp(-6 * t) * math.cos(11 * t)

class Film:
    """w, h: picture. seconds. build() makes the scene, at(t) moves it, points() names what the app wants to know."""
    w, h, alpha, samples = 1600, 720, False, 24
    def points(self): return {}

def look(height, z, x=0., tilt=0., sharp=True, w=1600, h=720):
    """A camera far away that shows `height` units of the world, with z in the middle."""
    d = 24.; c = stage.camera((x, -d, z + tilt), (x, 0, z), 50); c.data.sensor_fit = 'VERTICAL'; c.data.sensor_height = 24; c.data.lens = 24 * d / height
    if sharp: c.data.dof.use_dof = True; c.data.dof.focus_distance = d; c.data.dof.aperture_fstop = .008 * c.data.lens
    return c

def meadow(): garden(); bpy.context.scene.view_settings.exposure = -.30

# ------------------------------------------------------------------ talking

def speech(path):
    """How far the mouth opens, how wide and how round it is, for each frame of a spoken line."""
    import wave
    with wave.open(path) as f: sr = f.getframerate(); a = np.frombuffer(f.readframes(f.getnframes()), dtype=np.int16).astype(float) / 32768; a = a.reshape(-1, f.getnchannels()).mean(1)
    n = int(np.ceil(len(a) / sr * FPS)) + 1; loud = np.zeros(n); bright = np.zeros(n)
    for i in range(n):
        c = int(i / FPS * sr); s = a[max(0, c - sr // 40):c + sr // 25]
        if len(s) < 64: continue
        loud[i] = math.sqrt((s ** 2).mean()); q = np.abs(np.fft.rfft(s * np.hanning(len(s)))) ** 2; fr = np.fft.rfftfreq(len(s), 1 / sr); k = (fr > 250) & (fr < 3500); bright[i] = (q[k] * fr[k]).sum() / (q[k].sum() + 1e-9)
    loud = np.clip(loud / (np.percentile(loud, 93) + 1e-9), 0, 1) ** .75; b = np.clip((bright - 700) / 1100, 0, 1); live = loud > .12
    ease = lambda v: np.convolve(np.pad(v, 1, mode='edge'), [.25, .5, .25], 'valid')
    return ease(loud * live), ease(np.where(live, np.clip(b * 1.4 - .5, 0, 1), 0)), ease(np.where(live, np.clip(.55 - b * 1.3, 0, 1), 0))

class Talk(Film):
    LEAD, TURN = 1.2, 3.0
    seconds = 1.2 + 6 * 3.0
    def __init__(self, language): self.language = language; self.lines = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'lines.json')))[language]
    def build(self): meadow(); self.a = asha(); self.k = kiran(); self.a.root.location = (-2.95, 0, 0); self.k.root.location = (2.95, 0, 0); look(4.7, 2.75, tilt=.15)
    def at(self, t):
        turn = int((t - self.LEAD) // self.TURN) if t >= self.LEAD else -1; into = (t - self.LEAD) - turn * self.TURN
        for who, kid in enumerate((self.a, self.k)):
            s = 1 if who == 0 else -1; mine = turn >= 0 and turn < 6 and turn % 2 == who; o = w = r = 0.; e = 0.
            if mine: L = self.lines[turn]; i = min(len(L[0]) - 1, max(0, int(round(into * FPS)))); o, w, r = (float(v[i]) for v in L) if into * FPS < len(L[0]) - 1 else (0., 0., 0.); e = between(into, 0, self.TURN, .35)
            idle = math.sin(t * 1.5 + who * 2); beat = math.sin(into * 7.) if mine else 0.; up = e * (.5 + .5 * math.sin(into * 3.1 + turn))
            hand = (s * (.62 + .20 * e) , -.12 - .42 * e, -.52 + (.62 + .42 * up) * e + .05 * beat * e); face = dict(open=.05 + .85 * o, wide=w, round=r, smile=.62 + .30 * (1 - o) if mine else .72, brow=.15 + .45 * e * up, blink=shut(t, 5 + who), look=(.05 * idle, 0))
            kid.pose(lean=(.030 * idle + s * .04 * e, -.10 * e), bob=.012 * idle, turn=s * .10 + .05 * idle + .06 * beat * e, nod=.03 * e * math.sin(into * 9.) - .02, tilt=s * .05 * idle * (.4 + e), **{'right' if who == 0 else 'left': hand if e > .01 else None}, face=face)
    def points(self): return {'left': self.a.head.root, 'right': self.k.head.root}
    def part(self, t):
        """The piece of the picture round the speaker's face, all that differs from the same film in another language; None while nobody talks."""
        turn = int((t - self.LEAD) // self.TURN) if t >= self.LEAD else -1
        return None if not 0 <= turn < 6 else ((.155, .465, .22, .86) if turn % 2 == 0 else (.535, .845, .22, .86))

# ------------------------------------------------------------------ children or patterns

class Half(Film):
    """One half of a choice: 42 parts of a hundred of the picture's width."""
    w, h, seconds = 672, 720, 10.0
    def ground(self): meadow(); look(5.9, 2.60, tilt=.15, w=672)

class PlayOne(Half):
    """Peek-a-boo twice, clapping, waving."""
    def build(self): self.ground(); self.a = asha()
    def at(self, t):
        hide = max(between(t, .5, 1.9, .28), between(t, 2.5, 3.7, .28)); clap = between(t, 3.9, 6.9, .3); wave = between(t, 6.9, 10.4, .35); c = .5 + .5 * math.sin(t * 2 * math.pi * 2.1); w = math.sin(t * 2 * math.pi * 1.9); joy = max(between(t, 1.75, 2.7, .15), between(t, 3.5, 4.2, .15)); sway = math.sin(t * 2 * math.pi * .95)
        rest = np.array([.62, -.12, -.52]); cover = np.array([.56, -1.12, 1.46]); hands = np.array([.10 + .34 * c, -.85, .42 + .06 * c]); high = np.array([1.02 + .20 * w, -.35, .95]); mix = lambda a, b, k: a * (1 - k) + b * k
        r = mix(mix(mix(rest, cover, hide), hands, clap), high, wave); l = mix(mix(rest, cover, hide), hands, clap); flip = np.array([-1, 1, 1]); self.hands = hide
        self.a.pose(lean=(.10 * sway * (clap + wave), 0), bob=.05 * abs(sway) * (clap + wave) + .10 * joy * abs(math.sin(t * 9)), tilt=.11 * sway * (clap + wave), left=l * flip, right=r, face=dict(open=.12 + .60 * joy + .22 * clap * c + .25 * wave * (.5 + .5 * w), smile=.95, brow=.2 + .5 * joy, blink=max(shut(t, 3), hide), look=(0, 0)))
    def points(self): return {'face': self.a.head.root}

class PlayTwo(Half):
    """The two dance, clap each other's hands and laugh."""
    def build(self): self.ground(); bpy.context.scene.camera.data.lens *= .93; self.a = asha(); self.k = kiran(); self.a.root.location = (-1.32, 0, 0); self.k.root.location = (1.32, 0, 0)
    def at(self, t):
        b = t * 2 * math.pi * 1.0; pat = between(t, 3.3, 6.6, .35); up = between(t, 6.6, 10.5, .35)
        for who, kid in enumerate((self.a, self.k)):
            s = 1 if who == 0 else -1; q = b + who * math.pi * (1 - pat); sway = math.sin(q); c = .5 + .5 * math.sin(t * 2 * math.pi * 2.0); inner = np.array([s * (.70 + .36 * c), -.62, .62]); high = np.array([.80, -.30, 1.22 + .16 * math.sin(q * 2)]); swing = np.array([.72, -.45 - .30 * sway, .05 + .32 * abs(sway)]); mix = lambda a, z, k: a * (1 - k) + z * k; m = np.array([-1, 1, 1])
            near = mix(swing * [s, 1, 1], inner, pat); near = mix(near, high * [s, 1, 1], up); far = mix(swing * [-s, 1, 1] + [0, .5 * sway, 0], np.array([-s * .62, -.12, -.40]), pat); far = mix(far, high * [-s, 1, 1], up); L, R = (far, near) if who == 0 else (near, far)
            kid.pose(lean=(.14 * sway, 0), bob=.11 * abs(sway), step=.8 * sway * (1 - pat), turn=s * .42 * pat + .12 * sway * (1 - pat), tilt=.12 * sway, left=L, right=R, face=dict(open=.25 + .45 * c * (pat + up) * .8 + .2 * abs(sway), smile=.98, brow=.35, blink=shut(t, 21 + who), look=(s * .30 * pat, 0)))
    def points(self): return {'face1': self.a.head.root, 'face2': self.k.head.root}

class Patterns(Half):
    """As bright and as lively as the children, in the same colours, and nobody.

    The pace is set so that as much changes from picture to picture as in the children's half
    (match.py): livelier patterns would draw the eye by their movement alone."""
    def __init__(self, two): self.two = two; self.pace = .317 if two else .156
    def build(self):
        self.ground(); c = [['#ff4f86', '#ffc93c', '#7b3fa0', '#ffb08f'], ['#ff8a1f', '#ffb08f', '#1f8fd6', '#ff4f86']]; self.p = []
        for (x, z, r, i, v) in (((0, 2.95, 1.62, 0, 1.6), (-1.45, .95, .72, 1, -2.4), (1.45, .95, .72, 1, 2.4)) if not self.two else ((-1.25, 3.55, 1.08, 0, 1.9), (1.25, 3.55, 1.08, 1, -1.9), (-1.25, 1.30, 1.08, 1, -1.9), (1.25, 1.30, 1.08, 0, 1.9))):
            p = Pinwheel(c[i], r); p.root.location = (x, 0, z); self.p.append((p, v, x, z))
    def at(self, t):
        t = 3 + t * self.pace; b = t * 2 * math.pi * 1.0
        for n, (p, v, x, z) in enumerate(self.p): s = math.sin(b + n * 1.6); p.pose(v * t + .5 * math.sin(b * .5 + n)); p.root.location = (x + .10 * s, 0, z + .11 * abs(s)); k = 1 + .07 * math.sin(b * 2 + n); p.root.scale = (k,) * 3
    def points(self): return {'middle': self.p[0][0].root}

# ------------------------------------------------------------------ a friend looks at a toy

class Cue(Film):
    """Looks at the child, then turns to the left of the picture. The toy there comes alive at the end."""
    TURN_AT, TAKES, REWARD = 2.4, .6, 5.4
    seconds = 6.6
    def __init__(self, who): self.who = who
    def build(self):
        meadow(); look(4.9, 2.15, tilt=.2); self.k = asha(True) if self.who == 'asha' else kiran(True); self.toys = []
        for s in (-1, 1):
            if self.who == 'asha': o = ball(.72); o.location = (s * 3.55, -.2, .72); o.rotation_euler = (.35, .25, 1.4); o.scale.x = s * -1.; self.toys.append(o)  # one is the mirror of the other
            else: d = Duck(); d.root.location = (s * 3.55, -.2, 0); d.root.scale = (1.15,) * 3; d.root.rotation_euler = (0, 0, .35 if s < 0 else math.pi - .35); self.toys.append(d)
    def at(self, t):
        g = smooth((t - self.TURN_AT) / self.TAKES); eyes = smooth((t - self.TURN_AT) / .28); back = 0.; joy = smooth((t - self.REWARD) / .25); idle = math.sin(t * 1.4); hello = between(t, .3, 2.2, .35)
        self.k.pose(lean=(-.06 * g + .015 * idle, 0), turn=-1.0 * g + .04 * idle * (1 - g), nod=.14 * g, tilt=.03 * idle, face=dict(look=(-.62 * eyes + .20 * g, -.10 * g), open=.08 + .28 * hello * abs(math.sin(t * 5)) + .5 * joy, smile=.80 + .15 * joy, brow=.25 + .35 * hello + .35 * between(t, 2.3, 3.2, .2) + .3 * joy, blink=max(shut(t, 9 if self.who == 'asha' else 12, 3.4) * (1 - between(t, 2.2, 3.4, .1)), 0)))
        live = max(0., t - self.REWARD); hop = abs(math.sin(live * 8.2)) * math.exp(-live * .6) * .55 * (live > 0)
        for i, s in enumerate((-1, 1)):
            on = hop if s < 0 else 0.
            if self.who == 'asha': o = self.toys[i]; o.location.z = .72 + on; o.rotation_euler = (.35 + (live * 3.0 if s < 0 else 0), .25, 1.4 + (live * 4.0 if s < 0 else 0))
            else: self.toys[i].pose(hop=on * .7, tip=.12 * math.sin(live * 16) * (live > 0) * (s < 0), nod=.25 * math.sin(live * 12) * (live > 0) * (s < 0))
    def points(self): return {'face': self.k.head.root, 'toy': self.toys[0] if self.who == 'asha' else self.toys[0].root, 'other': self.toys[1] if self.who == 'asha' else self.toys[1].root}

# ------------------------------------------------------------------ rest and joy

class Quiet(Film):
    """Gaju dozes with a butterfly on his head: something to rest the eyes on, and nothing that calls."""
    seconds = 7.5
    def build(self): meadow(); look(6.0, 2.55, tilt=.2); self.g = Gaju(); self.g.root.scale = (1.12,) * 3; self.b = Butterfly('#ff3f8e', '#d11a5b'); self.b.root.scale = (.34,) * 3
    def at(self, t): b = math.sin(t * 2 * math.pi / 3.75); self.g.pose(bob=.0, nod=.10 + .03 * b, flap=.25 + .22 * math.sin(t * 2 * math.pi / 2.5), open=.12, blink=.62 + .08 * b, trunk=.32 + .03 * b, side=0.); bpy.context.view_layer.update(); p = self.g.head.matrix_world @ Vector((.42, -.42, .92)); self.b.root.location = (p.x, p.y - .10, p.z + .22); self.b.root.rotation_euler = (0, .25, 0); self.b.pose(.45 + .40 * math.sin(t * 2 * math.pi / 1.875))
    def points(self): return {'face': self.g.head}

class Dance(Film):
    """All three, for the joy of it. Two steps a second, so that it goes round without a jump."""
    seconds = 6.0
    def build(self): meadow(); look(6.7, 2.85, tilt=.2); self.a = asha(); self.k = kiran(); self.g = Gaju(); self.a.root.location = (-3.25, 0, 0); self.k.root.location = (3.25, 0, 0); self.g.root.location = (0, .3, 0); self.g.root.scale = (1.12,) * 3
    def at(self, t):
        b = t * 2 * math.pi; part = t % 3.0; up = between(part, .0, 1.55, .25); clap = between(part, 1.5, 3.05, .25); s = math.sin(b); c = .5 + .5 * math.sin(b * 2); m = lambda a, z, k: np.array(a) * (1 - k) + np.array(z) * k
        for i, kid in enumerate((self.a, self.k)):
            q = s if i == 0 else -s; arms = m(m((.70, -.4, .05), (1.12 + .12 * q, -.30, 1.05 + .14 * c), up), (.10 + .32 * c, -.85, .55), clap); kid.pose(lean=(.16 * q, 0), bob=.14 * abs(s), step=.9 * q, turn=.18 * q, tilt=.14 * q, left=arms * [-1, 1, 1], right=arms, face=dict(open=.35 + .35 * c, smile=1., brow=.4, blink=shut(t % 6, 31 + i)))
        self.g.pose(bob=.10 * abs(s), turn=.12 * s, tilt=.10 * s, trunk=.45 + .45 * up + .12 * s, side=.2 * s, flap=.45 + .40 * math.sin(b * 2), open=.75, blink=shut(t % 6, 40), left=(-1.02, -.55, .15 + .55 * up + .15 * c), right=(1.02, -.55, .15 + .55 * up + .15 * c))
    def points(self): return {'left': self.a.head.root, 'middle': self.g.head, 'right': self.k.head.root}

class Meadow(Film):
    """The still meadow behind the loose figures, soft, so that nothing in it draws the eye."""
    seconds = 1 / FPS; samples = 200
    def build(self): meadow(); c = look(7.4, 3.6, tilt=.2); c.data.dof.focus_distance = 9; c.data.dof.aperture_fstop = 1.1
    def at(self, t): pass

# ------------------------------------------------------------------ loose figures, cut out, each going round without a jump

class Figure(Film):
    w = h = 400; alpha = True; count = 16; samples = 48; high = 3.0; z = 0.
    seconds = 16 / FPS
    def build(self):
        sky(3.4); bpy.context.scene.render.film_transparent = True; bpy.context.scene.view_settings.exposure = -.35; look(self.high, self.z, sharp=False); self.make()
    def at(self, t): self.move(2 * math.pi * round(t * FPS) / self.count)

class Blue(Figure):
    high = 3.6
    def make(self): self.o = Butterfly()
    def move(self, a): self.o.pose(.42 - .42 * math.cos(a)); self.o.root.location.z = .06 * math.sin(a)
class Swim(Figure):
    high = 2.75
    def make(self): self.o = Fish(); self.o.root.location.x = -.18
    def move(self, a): self.o.pose(math.sin(a)); self.o.root.rotation_euler = (0, .05 * math.sin(a), 0)
class Quack(Figure):
    high, z = 2.1, .78
    def make(self): self.o = Duck(); self.o.root.rotation_euler = (0, 0, .35)
    def move(self, a): self.o.pose(hop=.10 * abs(math.sin(a)), tip=.10 * math.sin(a), nod=.22 * math.sin(a + 1))
class Sing(Figure):
    high, z = 2.3, .88
    def make(self): self.o = Bird()
    def move(self, a): self.o.pose(beak=.5 - .5 * math.cos(a * 2), flap=.35 + .35 * math.sin(a), hop=.05 * abs(math.sin(a)), tilt=.09 * math.sin(a))
class Bounce(Figure):
    high = 1.75
    def make(self): self.o = ball(.72)
    def move(self, a): self.o.rotation_euler = (.5, .3, a)
class Float(Figure):
    """Gaju holds on to a red balloon."""
    high, z = 6.6, 2.75; count = 24; seconds = 24 / FPS
    def make(self): self.g = Gaju(); self.b = balloon(); self.s = mesh('string', *tube([(0, 0, 0), (0, 0, 1)], .018, 8), Mat('string', '#ffffff', .8).m)
    def move(self, a): self.g.pose(bob=.05 * math.sin(a), tilt=.05 * math.sin(a), flap=.45 + .35 * math.sin(a * 2), open=.6, trunk=.12 + .06 * math.sin(a), blink=0., right=(1.05, -.55, .95)); p = Vector((1.42 + .05 * math.sin(a), -.55, 5.05 + .05 * math.sin(a))); self.b.location = p; self.b.rotation_euler = (0, .10 * math.sin(a), 0); q = bezier((1.22, -.62, 3.08 + .05 * math.sin(a)), (1.30, -.62, 3.5), (1.36, -.55, 3.8), (p.x, p.y, p.z - .84), 20); v, f = tube(q, .018, 8); me = bpy.data.meshes.new('s'); me.from_pydata(v.tolist(), [], [tuple(int(k) for k in r) for r in f]); me.materials.append(self.s.data.materials[0]); self.s.data = me

ALL = dict(talk_te=lambda: Talk('te'), talk_hi=lambda: Talk('hi'), talk_en=lambda: Talk('en'), play_one=PlayOne, play_two=PlayTwo, wheels_one=lambda: Patterns(False), wheels_two=lambda: Patterns(True), cue_ball=lambda: Cue('asha'), cue_duck=lambda: Cue('kiran'), quiet=Quiet, dance=Dance, meadow=Meadow,
    fig_butterfly=Blue, fig_fish=Swim, fig_duck=Quack, fig_bird=Sing, fig_ball=Bounce, fig_gaju=Float)

def main():
    a = [x for x in sys.argv[1:] if not x.startswith('--')]; o = dict(x[2:].split('=') if '=' in x else (x[2:], '1') for x in sys.argv[1:] if x.startswith('--'))
    if a[0] == 'lines':  # films.py lines FOLDER: from the recorded lines to the movements of the mouth
        d = {l: [[[round(float(v), 3) for v in q] for q in speech(f'{a[1]}/{l}_{i}.wav')] for i in range(6)] for l in ('te', 'hi', 'en') if os.path.exists(f'{a[1]}/{l}_5.wav')}; json.dump(d, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'lines.json'), 'w')); print({k: [len(x[0]) for x in v] for k, v in d.items()}); return
    if a[0] == 'list':
        for n, f in ALL.items(): print(n, getattr(f, 'seconds', ''))
        return
    film = ALL[a[0]](); out = os.path.join(os.path.abspath(a[1]), a[0]); os.makedirs(out, exist_ok=True); k = float(o.get('scale', 1)); s = stage.start(int(film.w * k), int(film.h * k), int(o.get('samples', film.samples)), FPS, 'gpu' in o); s.render.image_settings.file_format = 'PNG'; s.render.image_settings.color_mode = 'RGBA' if film.alpha else 'RGB'; s.render.image_settings.compression = 40
    film.build(); n = max(1, round(film.seconds * FPS)); frames = [int(v) for v in o['only'].split(',')] if 'only' in o else range(int(o.get('from', 0)), n, int(o.get('every', 1)))
    from bpy_extras.object_utils import world_to_camera_view
    where = {}; t0 = time.time(); done = 0
    for f in range(n):
        want = f in frames and not os.path.exists(f'{out}/{f:04d}.png')
        if not want and film.alpha: continue
        if not want and 'only' in o: continue
        film.at(f / FPS); bpy.context.view_layer.update(); where[f] = {q: [round(v, 4) for v in (lambda c: (c.x, 1 - c.y))(world_to_camera_view(s, s.camera, p.matrix_world.translation))] for q, p in film.points().items()}
        if 'faces' in o:  # only what the language changes
            b = film.part(f / FPS)
            if b is None: continue
            r = s.render; r.use_border = r.use_crop_to_border = True; r.border_min_x, r.border_max_x, r.border_min_y, r.border_max_y = b
        if want: stage.shoot(f'{out}/{f:04d}.png'); done += 1; print(f'{a[0]} {f + 1}/{n} {round((time.time() - t0) / done, 2)} s each', flush=True)
    if 'only' not in o and film.points() is not None and where: json.dump(dict(film=a[0], fps=FPS, frames=n, places=where), open(f'{out}/places.json', 'w'))
if __name__ == '__main__': main()
