"""Things that move by themselves: a ball, a duck, a butterfly, a fish, a bird, a balloon, pinwheels."""
from toon import *

def ball(r=.62):
    """A beach ball: six coloured slices with a white cap."""
    m = Mat('ball', '#ffffff', .18, Coat_Weight=.7, Coat_Roughness=.06, Subsurface_Weight=.08, Subsurface_Scale=.05); p = m.node('SeparateXYZ', Vector=m.node('TexCoord').outputs['Object']); a = m.math('FRACT', m.math('ADD', m.math('DIVIDE', m.math('ARCTAN2', p.outputs[0], p.outputs[1]), 2 * math.pi), 1.0)); n = m.node('ValToRGB', Fac=a); e = n.color_ramp; e.interpolation = 'CONSTANT'
    for i, c in enumerate(('#ff2f45', '#ffffff', '#ffc21a', '#1fb86a', '#ffffff', '#1f7bff')):
        k = e.elements[i] if i < 2 else e.elements.new(i / 6); k.position = i / 6; k.color = srgb(c)
    m.set(Base_Color=m.mix(m.ramp(m.math('ABSOLUTE', m.math('DIVIDE', p.outputs[2], r)), (.955, 0.), (.965, 1.), ease='LINEAR'), n.outputs[0], '#ffffff'))
    u = np.linspace(0, 2 * np.pi, 96, endpoint=False); v = np.linspace(.001, np.pi - .001, 60); U, V = np.meshgrid(u, v, indexing='ij'); seam = 1 - .012 * np.exp(-((np.mod(U + 1e-6, np.pi / 3) - np.pi / 6 - np.where(np.mod(U, np.pi / 3) > np.pi / 6, np.pi / 6, -np.pi / 6)) / .03) ** 2)
    d = np.stack([np.sin(V) * np.sin(U), np.sin(V) * np.cos(U), np.cos(V)], -1) * (r * seam)[..., None]; return mesh('ball', d.reshape(-1, 3), grid(96, 60, True)[:, ::-1] if False else grid(96, 60, True), m.m)

class Duck:
    """A yellow bath duck about 1.4 units long that looks to the left of the picture."""
    def __init__(self):
        y = Mat('duck', '#ffc90f', .3, Coat_Weight=.5, Coat_Roughness=.1, Subsurface_Weight=.25, Subsurface_Scale=.08).m; o = Mat('beak', '#ff7a12', .35, Coat_Weight=.4).m; k = shiny('eye', '#140c08', .08); w = Mat('glint', '#ffffff', 1, Emission_Color=(1, 1, 1, 1), Emission_Strength=1.5).m
        self.root = link(bpy.data.objects.new('duck', None)); self.head = link(bpy.data.objects.new('duck head', None)); self.head.parent = self.root; self.head.location = (-.34, 0, .98)
        for p, m, par, f in ((blob('b', [(0, 0, .36, .52, 1.25, .95, .85), (.42, 0, .50, .30, 1.1, .8, .8), (.70, 0, .72, .14, 1, .8, .8), (-.30, 0, .62, .30, .9, .9, 1)], y, .04), y, self.root, 0), (blob('h', [(0, 0, 0, .40, 1, .95, .98)], y, .04), y, self.head, 0), (blob('bk', [(-.42, 0, -.06, .15, 1.35, 1.1, .42), (-.40, 0, -.13, .12, 1.2, 1, .35)], o, .02), o, self.head, 0)): p.parent = par
        for s in (-1, 1):
            e = blob('e', [(-.24, s * .27, .10, .075, .8, .6, 1)], k, .014); e.parent = self.head; g = blob('g', [(-.27, s * .315, .135, .022, 1, .5, 1)], w, .006); g.parent = self.head
            q = blob('w', [(.12, s * .47, .46, .25, 1.35, .35, .75), (.36, s * .46, .56, .14, 1.2, .3, .7)], y, .03); q.parent = self.root
    def pose(self, hop=0., tip=0., nod=0.): self.root.location.z = hop; self.root.rotation_euler = (0, tip, self.root.rotation_euler.z); self.head.rotation_euler = (0, nod, 0)

class Butterfly:
    """Wings about three units across, facing the viewer."""
    def __init__(self, a='#1f8fff', b='#123fd0', spot='#ffffff'):
        self.root = link(bpy.data.objects.new('butterfly', None)); self.wings = []
        body = Mat('body', '#ffc24a', .4, Subsurface_Weight=.2, Subsurface_Scale=.04); z = body.node('SeparateXYZ', Vector=body.node('TexCoord').outputs['Object']).outputs[2]; body.set(Base_Color=body.mix(body.ramp(body.math('SINE', body.math('MULTIPLY', z, 22.0)), (.45, 0.), (.55, 1.), ease='LINEAR'), '#ffc24a', '#4a2a10'))
        b_ = blob('body', [(0, 0, -.15 - i * .17, .15 - i * .012, 1, 1, 1) for i in range(5)], body.m, .02); b_.parent = self.root; face = Mat('face', '#ffcf7a', .45, Subsurface_Weight=.3, Subsurface_Scale=.05).m; h = blob('head', [(0, -.05, .20, .30, 1.05, .95, 1)], face, .03); h.parent = self.root; k = shiny('eye', '#1a0f08', .06); w = Mat('glint', '#ffffff', 1, Emission_Color=(1, 1, 1, 1), Emission_Strength=1.5).m; red = shiny('smile', '#c22f3c', .3)
        for s in (-1, 1):
            for o in (blob('eye', [(s * .115, -.305, .24, .062, .9, .6, 1.2)], k, .012), blob('g', [(s * .115 - .02, -.348, .275, .018, 1, .5, 1)], w, .005), mesh('feeler', *tube(bezier((s * .08, -.05, .46), (s * .10, -.05, .75), (s * .25, -.08, .90), (s * .38, -.10, .92), 14), .017, 8), shiny('feeler', '#3a2412', .3)), blob('tip', [(s * .39, -.10, .92, .05, 1, 1, 1)], shiny('tip', '#ff5f8a', .25), .012), blob('cheek', [(s * .20, -.27, .15, .05, 1, .4, .8)], Mat('cheek', '#ff9a86', .5).m, .012)): o.parent = self.root
        sm = mesh('smile', *tube([(x, -.325 + abs(x) * .22, .115 + 3.2 * x * x) for x in np.linspace(-.085, .085, 12)], .012, 8), red); sm.parent = self.root
        for s in (-1, 1):
            hold = link(bpy.data.objects.new('wing', None)); hold.parent = self.root; self.wings.append(hold)
            for (cx, cz, rx, rz, tilt, name) in ((.82, .42, .82, .70, .35, 'up'), (.62, -.52, .56, .60, -.35, 'low')):
                n, kk = 72, 14; u = np.linspace(0, 2 * np.pi, n, endpoint=False); t = np.linspace(0, 1, kk); U, T = np.meshgrid(u, t, indexing='ij'); lobe = 1 + .06 * np.cos(3 * U) + .03 * np.cos(9 * U); x = np.cos(U) * T * rx * lobe; z_ = np.sin(U) * T * rz * lobe; X = s * (cx + x * math.cos(tilt) - z_ * math.sin(tilt)); Z = cz + x * math.sin(tilt) + z_ * math.cos(tilt)
                m = Mat('wing ' + name, a, .3, Coat_Weight=.5, Coat_Roughness=.12, Subsurface_Weight=.15, Subsurface_Scale=.05, Emission_Color=srgb(a), Emission_Strength=.08); r = m.attr('rim'); q = m.attr('spot'); m.set(Base_Color=m.mix(q, m.mix(m.ramp(r, (.80, 0.), (.84, 1.), ease='LINEAR'), m.mix(m.ramp(r, (.0, 0.), (.8, 1.)), '#6fd0ff' if a == '#1f8fff' else '#ffd06a', a), b), spot))
                o = mesh('w', np.stack([X, .10 * T ** 2 - .035 * np.sqrt(np.clip(1 - T ** 6, 0, 1)), Z], -1).reshape(-1, 3), grid(n, kk, True) if s > 0 else grid(n, kk, True)[:, ::-1], m.m); o.parent = hold; colour(o, 'rim', T.ravel()); d = np.hypot(x / rx - .15, z_ / rz - .1).ravel(); colour(o, 'spot', ((d < .32) & (d > .17) | (d < .08)).astype(float)); so = o.modifiers.new('thick', 'SOLIDIFY'); so.thickness = .05
        self.pose()
    def pose(self, flap=0.):
        for s, h in zip((-1, 1), self.wings): h.rotation_euler = (0, 0, s * flap * 1.05)

class Fish:
    """An orange fish with white bands, about two units long, swimming to the left."""
    def __init__(self):
        self.root = link(bpy.data.objects.new('fish', None)); m = Mat('fish', '#ff7a12', .28, Coat_Weight=.7, Coat_Roughness=.08, Subsurface_Weight=.15, Subsurface_Scale=.05); x = m.attr('along'); band = m.math('MAXIMUM', m.ramp(x, (.25, 0.), (.27, 1.), (.37, 1.), (.39, 0.), ease='LINEAR'), m.ramp(x, (.60, 0.), (.62, 1.), (.72, 1.), (.74, 0.), ease='LINEAR')); edge = m.math('MAXIMUM', m.ramp(x, (.235, 0.), (.25, 1.), (.39, 1.), (.405, 0.), ease='LINEAR'), m.ramp(x, (.585, 0.), (.60, 1.), (.74, 1.), (.755, 0.), ease='LINEAR')); m.set(Base_Color=m.mix(band, m.mix(edge, m.mix(m.ramp(m.attr('belly'), (.2, 0.), (.8, 1.)), '#ff6a0a', '#ffb347'), '#2a1408'), '#ffffff'))
        n, k = 64, 60; u = np.linspace(0, 2 * np.pi, n, endpoint=False); t = np.linspace(0, 1, k); self.U, self.T = np.meshgrid(u, t, indexing='ij'); self.r = .54 * np.sin(np.pi * np.clip(self.T, .004, .985)) ** .62 * (1 - .25 * self.T); self.body = mesh('fish', self.shape(0), grid(n, k, True), m.m); self.body.parent = self.root; colour(self.body, 'along', self.T.ravel()); colour(self.body, 'belly', (.5 - np.cos(self.U) * .5).ravel())
        fin = Mat('fin', '#ffa31a', .35, Coat_Weight=.4, Subsurface_Weight=.3, Subsurface_Scale=.06); w = fin.node('TexWave', {'bands_direction': 'Z'}, Vector=fin.coords(), Scale=5.0, Distortion=1.5).outputs[1]; fin.set(Normal=fin.bump(w, .5, .03)); self.tail = link(bpy.data.objects.new('tail', None)); self.tail.parent = self.root
        def plate(pts, par, y=0, mat=fin.m): c = np.mean(pts, 0); v = [(c[0], y - .05, c[1]), (c[0], y + .05, c[1])] + [(p[0], y, p[1]) for p in pts]; k_ = len(pts); f = [(0, 2 + i, 2 + (i + 1) % k_) for i in range(k_)] + [(1, 2 + (i + 1) % k_, 2 + i) for i in range(k_)]; o = mesh('fin', v, f, mat); o.parent = par; o.modifiers.new('round', 'SUBSURF').render_levels = 2; return o
        a = np.linspace(0, 2 * np.pi, 28, endpoint=False); plate([(.34 + .42 * math.cos(q) * (1 + .15 * math.cos(2 * q)), .0 + .62 * math.sin(q) * (.55 + .45 * abs(math.cos(q)) ** .5 if math.cos(q) > 0 else .35)) for q in a], self.tail); plate([(.02 + .50 * math.cos(q), .50 + .25 * math.sin(q)) for q in a], self.root); plate([(.10 + .26 * math.cos(q), -.50 + .20 * math.sin(q)) for q in a], self.root); self.side = plate([(.10 + .24 * math.cos(q), -.12 + .18 * math.sin(q)) for q in a], self.root, -.42)
        k = shiny('eye', '#0f0a08', .05); wt = Mat('white', '#ffffff', .15, Coat_Weight=.8).m; g = Mat('glint', '#ffffff', 1, Emission_Color=(1, 1, 1, 1), Emission_Strength=1.5).m
        for o in (blob('w', [(-.68, -.33, .14, .15, 1, .6, 1)], wt, .02), blob('e', [(-.70, -.415, .14, .090, 1, .5, 1)], k, .014), blob('g', [(-.735, -.455, .18, .026, 1, .5, 1)], g, .007), mesh('mouth', *tube(bezier((-.98, -.10, -.10), (-.90, -.20, -.18), (-.82, -.27, -.17), (-.74, -.32, -.08), 12), .016, 8), shiny('m', '#7a2410', .3))): o.parent = self.root
    def shape(self, sway): x = -1.05 + self.T * 1.95; y = np.sin(self.U) * self.r * .72 + sway * .20 * np.clip(self.T - .35, 0, 1) ** 1.5 * 2; return np.stack([x, y, -np.cos(self.U) * self.r], -1).reshape(-1, 3)
    def pose(self, sway=0.): reshape(self.body, self.shape(sway)); self.tail.location = (.80, sway * .18, 0); self.tail.rotation_euler = (0, 0, sway * .55); self.side.rotation_euler = (sway * .4, 0, 0)

class Bird:
    """A round green parrot-like bird that sits and sings."""
    def __init__(self, c='#25c25a'):
        self.root = link(bpy.data.objects.new('bird', None)); m = Mat('bird', c, .5, Sheen_Weight=.4, Subsurface_Weight=.2, Subsurface_Scale=.05); n = m.noise(18, 4, m.coords(scale=(1, 1, .5)), .6); m.set(Base_Color=m.mix(m.attr('belly'), c, '#ffe14a'), Normal=m.bump(n, .35, .03)); b = blob('b', [(0, 0, .55, .52, 1, .95, 1.05), (0, 0, 1.05, .42, 1, .95, .95)], m.m, .04); b.parent = self.root; p = np.empty(len(b.data.vertices) * 3); b.data.vertices.foreach_get('co', p); p = p.reshape(-1, 3); colour(b, 'belly', np.clip(1.5 - ((p[:, 0] / .32) ** 2 + ((p[:, 2] - .5) / .42) ** 2), 0, 1) * (p[:, 1] < -.1)); k = shiny('eye', '#120a06', .06); w = Mat('white', '#ffffff', .15, Coat_Weight=.8).m; g = Mat('glint', '#ffffff', 1, Emission_Color=(1, 1, 1, 1), Emission_Strength=1.5).m; red = Mat('beak', '#ff3b3b', .3, Coat_Weight=.4).m
        for s in (-1, 1):
            for o in (blob('w', [(s * .17, -.34, 1.12, .125, 1, .55, 1.05)], w, .02), blob('e', [(s * .165, -.405, 1.12, .078, 1, .5, 1.05)], k, .013), blob('g', [(s * .165 - .02, -.445, 1.155, .022, 1, .5, 1)], g, .006)): o.parent = self.root
        self.up = blob('u', [(0, -.44, 1.0, .11, .95, 1.2, .8), (0, -.55, .94, .07, .8, 1, 1)], red, .016); self.up.parent = self.root; self.low = blob('l', [(0, 0, 0, .075, 1, 1.3, .6)], red, .014); self.low.parent = self.root; self.wing = []
        for s in (-1, 1): h = link(bpy.data.objects.new('wing', None)); h.parent = self.root; h.location = (s * .46, 0, .78); q = blob('w', [(s * .06, .02, -.20, .24, .45, .9, 1.25), (s * .08, .10, -.42, .14, .4, .9, 1.2)], m.m, .03); colour(q, 'belly', np.zeros(len(q.data.vertices))); q.parent = h; self.wing.append(h)
        for a in (-.13, 0, .13): t = mesh('crest', *tube(bezier((a * .5, 0, 1.40), (a, .02, 1.58), (a * 1.8, .10, 1.66), (a * 2.6, .20, 1.64), 10), np.linspace(.05, .012, 10), 8), red); t.parent = self.root
        self.pose()
    def pose(self, beak=0., flap=0., hop=0., tilt=0.):
        self.low.location = (0, -.46, .905 - .09 * beak); self.low.rotation_euler = (.4 * beak, 0, 0); self.root.location.z = hop; self.root.rotation_euler = (0, tilt, self.root.rotation_euler.z)
        for s, h in zip((-1, 1), self.wing): h.rotation_euler = (0, -s * flap, 0)

def balloon(c='#ff2f45'):
    r = link(bpy.data.objects.new('balloon', None)); m = Mat('balloon', c, .12, Coat_Weight=1.0, Coat_Roughness=.04, Subsurface_Weight=.25, Subsurface_Scale=.2); u = np.linspace(0, 2 * np.pi, 64, endpoint=False); v = np.linspace(.001, np.pi - .001, 48); U, V = np.meshgrid(u, v, indexing='ij'); w = np.sin(V) * (1 - .16 * np.clip(-np.cos(V), 0, 1) ** 1.5); o = mesh('b', np.stack([w * np.sin(U) * .62, w * np.cos(U) * .62, np.cos(V) * .76], -1).reshape(-1, 3), grid(64, 48, True), m.m); o.parent = r; k = blob('k', [(0, 0, -.80, .07, 1, 1, .8)], m.m, .015); k.parent = r; return r

class Pinwheel:
    """Eight bright blades that turn: as lively as a child, and nobody."""
    def __init__(self, colours, r=1.0, blades=8):
        self.root = link(bpy.data.objects.new('pinwheel', None)); self.spin = link(bpy.data.objects.new('spin', None)); self.spin.parent = self.root
        for i in range(blades):
            a = 2 * np.pi * i / blades; m = shiny('blade', colours[i % len(colours)], .25); n, k = 24, 10; s, t = np.meshgrid(np.linspace(0, 1, n), np.linspace(-1, 1, k), indexing='ij'); wid = r * .40 * np.sin(np.pi * np.clip(s, .02, 1) ** .8 * .93 + .1) ** .8; x = s * r; z = t * wid + .25 * r * s * s; y = -.16 * r * np.sin(np.pi * s) * (t + .4); X = x * math.cos(a) - z * math.sin(a); Z = x * math.sin(a) + z * math.cos(a); o = mesh('blade', np.stack([X, y, Z], -1).reshape(-1, 3), grid(n, k), m); so = o.modifiers.new('thick', 'SOLIDIFY'); so.thickness = .03 * r; o.parent = self.spin
        c = blob('c', [(0, -.14 * r, 0, .17 * r, 1, .7, 1)], shiny('hub', '#ffd23f', .2), .02 * r); c.parent = self.spin
    def pose(self, a): self.spin.rotation_euler = (0, a, 0)
