"""Gaju the elephant."""
from toon import *

class Gaju:
    """A small blue elephant about four units tall, feet at the origin, looking along -y."""
    def __init__(self):
        self.root = link(bpy.data.objects.new('gaju', None)); m = skin('elephant', '#4f9fe0', '#ff8fb0'); g = Mat('elephant', '#4a9be0', .55, Subsurface_Weight=.25, Subsurface_Radius=(.5, .7, 1), Subsurface_Scale=.08, Sheen_Weight=.25); c = g.coords(); wr = g.noise(7, 5, g.coords(scale=(1, 1, 2.6)), .55)
        g.set(Base_Color=g.mix(g.attr('blush'), g.mix(g.attr('belly'), '#3f93e0', '#a9dcff'), '#ff8fb4'), Normal=g.bump(wr, .28, .03)); self.m = g.m; ear = Mat('ear in', '#ff9dbd', .55, Subsurface_Weight=.35, Subsurface_Scale=.08).m
        b = blob('body', [(0, 0, 1.25, .92, 1, .92, 1.05), (0, .02, 1.75, .70, 1, .9, .9)] + [(s * .42, 0, z, r, 1, 1, 1) for s in (-1, 1) for z, r in ((.62, .42), (.30, .37), (.16, .37))], self.m, .07); self.body = self.put(b); self.paint(b, belly=lambda p: np.clip(1.4 - ((p[:, 0] / .55) ** 2 + ((p[:, 2] - 1.25) / .75) ** 2), 0, 1) * (p[:, 1] < -.3))
        nail = Mat('nail', '#fff3e6', .3, Coat_Weight=.4).m
        for s in (-1, 1):
            for a in (-.55, 0, .55): self.put(blob('nail', [(s * .42 + math.sin(a) * .37, -math.cos(a) * .37, .10, .085, 1, .55, 1)], nail, .02))
        self.head = link(bpy.data.objects.new('gaju head', None)); self.head.parent = self.root
        h = blob('head', [(0, 0, 0, .92, 1.02, .92, .98), (-.42, -.42, -.30, .42, 1, .8, .9), (.42, -.42, -.30, .42, 1, .8, .9), (0, -.55, -.12, .42, 1, .8, 1)], self.m, .06); self.at(h); self.paint(h, blush=lambda p: np.exp(-(((np.abs(p[:, 0]) - .62) / .20) ** 2 + ((p[:, 2] + .36) / .16) ** 2)) * (p[:, 1] < -.2) * .75)
        # Eyes and brows as the children have them.
        face = Head.__new__(Head); face.name = 'gaju'; face.root = self.head; face.skin = self.m; face.hair = hair('gaju lash', '#16324f', '#3f78ab'); face.pieces = []; Head.EYE, keep, Head.BALL, kb = (.37, -.70, .12), Head.EYE, .235, Head.BALL; self.eyes = [face.eye(s, '#5a3018', True) for s in (-1, 1)]; Head.EYE, Head.BALL = keep, kb
        for e in self.eyes:
            for l in (e['up'], e['low']):
                if 'belly' not in l.data.attributes: colour(l, 'belly', np.zeros(len(l.data.vertices)))
        self.brows = [self.at(mesh('brow', *tube([(s * (.20 + .34 * t), -.86 + .14 * t, .56 + .07 * math.sin(.4 + t * 2.4)) for t in np.linspace(0, 1, 12)], .018 + .022 * np.sin(np.linspace(.3, 3, 12)), 10), face.hair)) for s in (-1, 1)]
        for b in self.brows: colour(b, 'strand', np.zeros(len(b.data.vertices))); colour(b, 'along', np.zeros(len(b.data.vertices)))
        self.trunk = self.at(mesh('trunk', *tube(self.trunk_way(0, 0), self.trunk_width(), 28), self.m)); n = len(self.trunk.data.vertices); colour(self.trunk, 'belly', np.zeros(n)); colour(self.trunk, 'blush', np.zeros(n)); self.tip = self.at(blob('tip', [(0, 0, 0, .10, 1, 1, .6)], ear, .02))
        # A wide smile under the trunk: a dark crescent with a tongue in it.
        self.inside = self.at(mesh('inside', self.smile(.6)[0], grid(37, 9)[:, ::-1], Mat('in', '#6a1420', .5).m)); self.tongue = self.at(mesh('tongue', self.smile(.6)[1], grid(37, 9)[:, ::-1], Mat('tongue', '#ff7a8c', .35, Subsurface_Weight=.3).m)); self.lip = self.at(mesh('lip', *tube(self.smile(.6)[2], .028, 10), self.m)); self.paint(self.lip)
        self.ears = []
        for s in (-1, 1):
            hold = link(bpy.data.objects.new('ear', None)); hold.parent = self.head; hold.location = (s * .70, .12, .12); u = np.linspace(0, 2 * np.pi, 72, endpoint=False); k = np.linspace(0, 1, 16); U, K = np.meshgrid(u, k, indexing='ij'); rim = 1 + .10 * np.cos(U - .8) + .06 * np.cos(2 * U)
            for part, mat, big, off in (('out', self.m, 1.0, .05), ('in', ear, .80, -.035)):
                x = s * (.62 + np.cos(U) * K * .78 * rim * big); z = np.sin(U) * K * .86 * rim * big - .02; dep = off * np.sqrt(np.clip(1 - K ** 4, 0, 1)) + .20 * (np.abs(x) / 1.4) ** 2 + .035 * np.sin(z * 7) * K
                v = np.stack([x, dep, z], -1).reshape(-1, 3); f = grid(72, 16, True); front = f if (s > 0) else f[:, ::-1]; o = mesh('ear ' + part, v, front, mat); o.parent = hold
                if part == 'out': colour(o, 'belly', np.zeros(len(v))); colour(o, 'blush', np.zeros(len(v))); so = o.modifiers.new('thick', 'SOLIDIFY'); so.thickness = .07; so.offset = 0
            self.ears.append(hold)
        tuft = shiny('tuft', '#2a6fb5', .4); [self.at(mesh('tuft', *tube(bezier((0, -.05, .86), (x * .3, -.06, 1.05), (x * .9, -.12, 1.15), (x * 1.5, -.20, 1.22 + .05 * (x == 0)), 10), np.linspace(.055, .012, 10), 8), tuft)) for x in (-.14, 0, .14)]
        self.arms = [self.put(mesh('arm', *tube(*limb((s * .6, 0, 1.9), (s * 1.0, -.2, 1.5), (s * 1.0, -.5, 1.2), .27, .24), 24), self.m)) for s in (-1, 1)]
        for a in self.arms: colour(a, 'belly', np.zeros(len(a.data.vertices))); colour(a, 'blush', np.zeros(len(a.data.vertices)))
        self.pads = [[self.put(blob('pad', [(0, 0, 0, .06, 1, .6, 1)], nail, .016)) for _ in range(3)] for _ in (0, 1)]; self.pose()
    def put(self, o): o.parent = self.root; return o
    def at(self, o): o.parent = self.head; return o
    def paint(self, o, **k):
        p = np.empty(len(o.data.vertices) * 3); o.data.vertices.foreach_get('co', p); p = p.reshape(-1, 3)
        for n in ('belly', 'blush'): colour(o, n, k[n](p) if n in k else np.zeros(len(p)))
    def smile(self, o):
        u = np.linspace(-1, 1, 37); x = u * .40; top = -.47 + .17 * u ** 2; low = top - (1 - u * u) ** .75 * (.02 + .27 * o); t = np.linspace(0, 1, 9)
        def on(x, z, off): return np.stack([x, -.90 * np.sqrt(np.clip(1 - (x / .98) ** 2 - ((z + .12) / 1.0) ** 2, .05, 1)) - .10 + .22 * np.abs(x) - off, z], -1)
        X = np.repeat(x, 9); Z = (top[:, None] * (1 - t) + low[:, None] * t).ravel(); h = (low + (top - low) * .52); w = np.repeat(u * .27, 9); lo = np.interp(u * .27, x, low); hi = np.interp(u * .27, x, h) - .02 - .05 * u * u; ZT = (lo[:, None] * (1 - t) + np.maximum(hi, lo + .001)[:, None] * t).ravel()
        return on(X, Z, .0), on(w, ZT + .008, .02 + .03 * np.sin(np.tile(t, 37) * np.pi)), on(np.concatenate([x, x[::-1][1:-1]]), np.concatenate([top, low[::-1][1:-1]]), .008)
    def trunk_width(self): return .245 - .125 * np.linspace(0, 1, 34) ** .8 + .008 * np.sin(np.linspace(0, 1, 34) * 60)
    def trunk_way(self, up, side): return bezier((0, -.72, -.02), (side * .2, -1.22 - .1 * up, -.18 + .1 * up), (side * .7, -1.28 - .35 * up, -.72 + .75 * up), (side * 1.0 + .18 * (1 - up), -1.12 - .22 * up, -1.02 + 2.0 * up), 34)
    def pose(self, bob=0., turn=0., nod=0., tilt=0., trunk=0., side=.0, flap=0., look=(0, 0), blink=0., open=.3, left=None, right=None):
        self.root.location.z = bob; self.head.location = (0, -.22, 2.72); self.head.rotation_euler = (nod, tilt, turn); t = self.trunk_way(trunk, side); reshape(self.trunk, tube(t, self.trunk_width(), 28)[0]); self.tip.location = t[-1] + (t[-1] - t[-2]) * 2.2; self.tip.rotation_euler = (0, 0, 0)
        for s, h in zip((-1, 1), self.ears): h.rotation_euler = (0, 0, -s * (.25 + flap * .55))
        for e in self.eyes: e['ball'].rotation_euler = (-look[1], 0, -look[0]); e['up'].rotation_euler = (-(math.radians(44) * (1 - blink) - math.radians(16) * blink), 0, 0); e['low'].rotation_euler = (math.radians(42) * (1 - blink * .5), 0, 0)
        i, t, l = self.smile(open); reshape(self.inside, i); reshape(self.tongue, t); reshape(self.lip, tube(l, .028, 10)[0])
        for i, (s, want) in enumerate(((-1, left), (1, right))):
            a = np.array([s * .55, -.05, 1.92]); c = np.array([s * 1.05, -.45, 1.30]) if want is None else np.array(want, float) + [0, 0, 1.9]; e, c = elbow(a, c, .52, .50, (s, .3, -.6)); q, r = limb(a, e, c, .27, .25); reshape(self.arms[i], tube(q, r, 24)[0]); d = (c - e) / np.linalg.norm(c - e)
            for j, p in enumerate(self.pads[i]): sd = np.cross(d, [0, 1., 0]); sd /= np.linalg.norm(sd) + 1e-9; p.location = c + d * .10 + sd * (j - 1) * .13 + np.array([0, -.20, 0])
