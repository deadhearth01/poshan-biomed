"""Who plays: Asha with her braids, Kiran with his mop of hair."""
from toon import *

def line(front, ear, back, width=1.0):
    """How far down the hair comes: high over the forehead, over the ear, low at the neck."""
    def f(u):
        a = np.abs(np.angle(np.exp(1j * u))); return np.interp(a, [0, .55 * width, .95 * width, 1.25, 1.55, 1.95, np.pi], [front, front + .03, front + .24, ear - .10, ear, back - .12, back])
    return f

def asha(seated=False):
    sk = skin('skin a', '#c07c4e', '#cf5a3e'); hr = hair('hair a'); k = Kid('asha', True, sk, hr, '#ff4f86', '#ffc93c', '#7b3fa0', seated); h = k.head; cap(h, hr, line(.94, 1.52, 2.25)); red = shiny('band', '#ff3b52', .35); k.braids = []
    for s in (-1, 1):
        k.braids.append([]); h.put = None
        for v, f in braid(Kid_path(s), .115, 6, .070): o = h.add(mesh('braid', v, f, hr)); n = len(v); colour(o, 'strand', np.tile(np.linspace(0, 1, 14)[:, None], (1, n // 14)).ravel() * .35); colour(o, 'along', np.zeros(n)); k.braids[-1].append(o)
        p = Kid_path(s); h.add(mesh('tie', *tube([p[1] + [math.cos(a) * .11, math.sin(a) * .11, 0] for a in np.linspace(0, 2 * np.pi, 24)], .040, 10, cap=False), red))
        for a in (-1, 1): h.add(blob('bow', [(p[-1][0] + a * .10, p[-1][1] - .04, p[-1][2], .095, 1.15, .5, .85), (p[-1][0] + a * .05, p[-1][1] - .04, p[-1][2], .05, 1, .7, 1)], red, .02))
    gold = shiny('gold', '#ffc93c', .18, Metallic=.9)
    for s in (-1, 1): h.add(blob('earring', [(s * 1.10, -.05, -.32, .040, 1, 1, 1)], gold, .012))
    return k

def Kid_path(s): return bezier((s * .90, .22, -.40), (s * 1.22, .12, -.60), (s * 1.12, -.30, -1.0), (s * .86, -.58, -1.62), 80)

def kiran(seated=False):
    sk = skin('skin k', '#b06d43', '#c5523a'); hr = hair('hair k', '#130d0b', '#5a4032'); k = Kid('kiran', False, sk, hr, '#ff8a1f', '#fff1c9', '#1f8fd6', seated); h = k.head; cap(h, hr, line(.80, 1.42, 2.0), .07); rnd = np.random.default_rng(4)
    # Locks that fall forward and to the side, each a tube that thins out.
    for i in range(46):
        a = rnd.uniform(-1.9, 1.9); up = rnd.uniform(.10, .62); d = np.array([math.sin(a) * math.sin(up + .1), -math.cos(a) * math.sin(up + .1), math.cos(up)]); e = np.array([math.sin(a + rnd.uniform(-.2, .35)), -math.cos(a), .0]); reach = rnd.uniform(.42, .62)
        q = []
        for t in np.linspace(0, 1, 12): v = d * (1 - t) + (d * .35 + e * reach + np.array([0, 0, .28])) * t; v = v / np.linalg.norm(v); q.append(h.surface(v[None])[0] * (1.075 + .055 * math.sin(t * 2.6)))
        r = rnd.uniform(.075, .105) * np.sin(np.linspace(.5, np.pi - .06, 12)); v, f = tube(q, r, 12, .55); o = h.add(mesh('lock', v, f, hr)); n = len(v); colour(o, 'strand', np.tile(np.linspace(0, .5, 12)[:, None], (1, n // 12)).ravel() + i); colour(o, 'along', np.zeros(n))
    return k
