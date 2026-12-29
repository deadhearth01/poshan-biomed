"""The friends in the watching game, built and moved by code.

Nothing here is drawn by hand or taken from anywhere: every shape is a formula, so where an eye, a
mouth or a ball is in each frame is known exactly and is written out beside the film.
Axes: x to the right of the picture, y away from the viewer, z up.
"""
import bpy, math, os
import numpy as np
from mathutils import Vector, Matrix, Euler

# ------------------------------------------------------------------ meshes from arrays

def link(o):
    bpy.context.scene.collection.objects.link(o)
    return o

def mesh(name, verts, faces, mat=None, smooth=True):
    m = bpy.data.meshes.new(name)
    m.from_pydata([tuple(v) for v in verts], [], [tuple(int(i) for i in f) for f in faces])
    if smooth: m.polygons.foreach_set('use_smooth', [True] * len(m.polygons))
    if mat: m.materials.append(mat)
    return link(bpy.data.objects.new(name, m))

def grid(nu, nv, closed=False):
    """Faces of a sheet of nu by nv points; closed joins the last column to the first."""
    i, j = np.meshgrid(np.arange(nu if closed else nu - 1), np.arange(nv - 1), indexing='ij')
    a, b = i.ravel() * nv + j.ravel(), ((i.ravel() + 1) % nu) * nv + j.ravel()
    return np.stack([a, b, b + 1, a + 1], 1)

def reshape(o, verts):
    """New places for the points of a mesh, which is how everything soft moves."""
    o.data.vertices.foreach_set('co', np.asarray(verts, dtype=np.float32).ravel())
    o.data.update()

def colour(o, name, values):
    """A number for each point, for the material to read."""
    a = o.data.attributes.new(name, 'FLOAT', 'POINT')
    a.data.foreach_set('value', np.asarray(values, dtype=np.float32))

def tube(points, radii, sides=16, flat=1.0, cap=True):
    """A soft tube along points, round at both ends."""
    p = np.asarray(points, float); r = np.broadcast_to(np.asarray(radii, float), (len(p),)).copy()
    if cap:
        t0 = p[0] - p[1]; t0 /= np.linalg.norm(t0) + 1e-9; t1 = p[-1] - p[-2]; t1 /= np.linalg.norm(t1) + 1e-9
        k = np.array([.98, .85, .6, .3]); h = np.sqrt(1 - k ** 2)
        p = np.concatenate([p[0] + t0 * r[0] * k[:, None], p, p[-1] + t1 * r[-1] * k[::-1, None]]); r = np.concatenate([r[0] * h, r, r[-1] * h[::-1]])
    t = np.gradient(p, axis=0); t /= np.linalg.norm(t, axis=1, keepdims=True) + 1e-9
    n = np.cross(t[0], [0, 0, 1.0]); n = n if np.linalg.norm(n) > 1e-3 else np.cross(t[0], [0, 1.0, 0]); n /= np.linalg.norm(n)
    out = []; a = np.linspace(0, 2 * np.pi, sides, endpoint=False)
    for i in range(len(p)):
        n = n - t[i] * (n @ t[i]); n /= np.linalg.norm(n) + 1e-9; b = np.cross(t[i], n)
        out.append(p[i] + r[i] * (np.cos(a)[:, None] * n + np.sin(a)[:, None] * b * flat))
    return np.stack(out, 1).reshape(-1, 3), grid(sides, len(p), closed=True)[:, ::-1]

def bezier(a, b, c, d, n=24):
    t = np.linspace(0, 1, n)[:, None]; a, b, c, d = [np.asarray(v, float) for v in (a, b, c, d)]
    return (1 - t) ** 3 * a + 3 * (1 - t) ** 2 * t * b + 3 * (1 - t) * t ** 2 * c + t ** 3 * d

def blob(name, parts, mat, fine=.03):
    """Balls and rods that melt into each other: (x, y, z, radius, sx, sy, sz)."""
    mb = bpy.data.metaballs.new(name); mb.resolution = fine; mb.render_resolution = fine; mb.threshold = .35
    o = link(bpy.data.objects.new(name, mb))
    for x, y, z, r, *s in parts:
        e = mb.elements.new(type='ELLIPSOID'); e.co = (x, y, z); e.radius = r * 1.38; e.stiffness = 2.2
        e.size_x, e.size_y, e.size_z = s or (1, 1, 1)
    bpy.context.view_layer.update()
    m = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    bpy.data.objects.remove(o); m.polygons.foreach_set('use_smooth', [True] * len(m.polygons)); m.materials.clear(); m.materials.append(mat)
    return link(bpy.data.objects.new(name, m))

# ------------------------------------------------------------------ materials

def srgb(h):
    h = h.lstrip('#'); c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(v / 12.92 if v <= .04045 else ((v + .055) / 1.055) ** 2.4 for v in c) + (1,)

class Mat:
    """Short words for Blender's nodes."""
    def __init__(self, name, base='#ffffff', rough=.5, **inputs):
        self.m = bpy.data.materials.new(name); self.m.use_nodes = True; self.t = self.m.node_tree; self.b = self.t.nodes['Principled BSDF']
        self.set(**{'Base Color': srgb(base) if isinstance(base, str) else base, 'Roughness': rough}); self.set(**inputs)
    def set(self, **k):
        for n, v in k.items():
            n = n.replace('_', ' ')
            if hasattr(v, 'is_output'): self.t.links.new(v, self.b.inputs[n])
            else: self.b.inputs[n].default_value = v
        return self
    def node(self, kind, props=None, **k):
        n = self.t.nodes.new('ShaderNode' + kind)
        for a, v in (props or {}).items(): setattr(n, a, v)
        for a, v in k.items():
            i = n.inputs[int(a[1:]) if a[0] == 'i' and a[1:].isdigit() else a.replace('_', ' ')]
            if hasattr(v, 'is_output'): self.t.links.new(v, i)
            else: i.default_value = v
        return n
    def attr(self, name): return self.node('Attribute', {'attribute_name': name}).outputs['Fac']
    def mix(self, f, a, b, how='MIX'):
        n = self.node('Mix', {'data_type': 'RGBA', 'blend_type': how}); s = {i.identifier: i for i in n.inputs}
        for i, v in ((s['Factor_Float'], f), (s['A_Color'], a), (s['B_Color'], b)):
            if hasattr(v, 'is_output'): self.t.links.new(v, i)
            else: i.default_value = srgb(v) if isinstance(v, str) else v
        return [o for o in n.outputs if o.identifier == 'Result_Color'][0]
    def math(self, op, a, b=0.0, c=0.0):
        return self.node('Math', {'operation': op}, i0=a, i1=b, i2=c).outputs[0]
    def ramp(self, f, *stops, ease='EASE'):
        n = self.node('ValToRGB', Fac=f); r = n.color_ramp; r.interpolation = ease
        while len(r.elements) < len(stops): r.elements.new(.5)
        for e, (p, c) in zip(r.elements, stops): e.position = p; e.color = srgb(c) if isinstance(c, str) else (c, c, c, 1)
        return n.outputs['Color']
    def bump(self, height, strength=.2, distance=.02, normal=None):
        k = {'Normal': normal} if normal else {}
        return self.node('Bump', Height=height, Strength=strength, Distance=distance, **k).outputs['Normal']
    def coords(self, which='Object', scale=(1, 1, 1)):
        return self.node('Mapping', Vector=self.node('TexCoord').outputs[which], Scale=scale).outputs[0]
    def noise(self, scale, detail=3, vector=None, rough=.5):
        k = {'Vector': vector} if vector else {}
        return self.node('TexNoise', Scale=scale, Detail=detail, Roughness=rough, **k).outputs[0]

def skin(name, base, blush):
    """Warm, with light going a little way in, redder at the cheeks and nose, and fine pores."""
    m = Mat(name, base, .46, Subsurface_Weight=.28, Subsurface_Radius=(1, .32, .16), Subsurface_Scale=.075, Coat_Weight=.12, Coat_Roughness=.35)
    c = m.coords(); spots = m.noise(5, 4, c)
    m.set(Base_Color=m.mix(m.attr('blush'), m.mix(m.ramp(spots, (.35, 0.), (.7, .35)), base, blush, 'MIX'), blush))
    return m.set(Normal=m.bump(m.noise(160, 2, c), .05, .004)).m

def hair(name, base='#1a100c', shine='#6b4632'):
    """Strands run along the second direction of the sheet, which the point number 'along' carries."""
    m = Mat(name, base, .34, Anisotropic=.6, Coat_Weight=.25, Coat_Roughness=.28)
    s = m.attr('strand'); w = m.node('CombineXYZ', i0=m.math('MULTIPLY', s, 1.0), i1=m.math('MULTIPLY', m.attr('along'), .16)).outputs[0]
    f = m.noise(95, 3, w, .7); g = m.noise(26, 2, w)
    m.set(Base_Color=m.mix(m.ramp(f, (.4, 0.), (.8, .55)), base, shine))
    return m.set(Normal=m.bump(f, .55, .012, m.bump(g, .5, .03))).m

def cloth(name, base, second=None, weave=230, **k):
    """Cotton: a fine weave, soft folds and a bloom at the edges."""
    m = Mat(name, base, .82, Sheen_Weight=.35, Sheen_Roughness=.45, **k); c = m.coords()
    wv = m.math('ADD', m.node('TexWave', {'bands_direction': 'X'}, Vector=c, Scale=weave / 6).outputs[1], m.node('TexWave', {'bands_direction': 'Z'}, Vector=c, Scale=weave / 6).outputs[1])
    folds = m.noise(2.4, 2, m.coords(scale=(1, 1, .35)))
    base_c = m.mix(m.ramp(folds, (.3, .28), (.65, 0.)), base, tuple(v * .55 for v in srgb(base)[:3]) + (1,))
    if second: base_c = m.mix(m.attr('trim'), base_c, second)
    m.set(Base_Color=base_c)
    return m.set(Normal=m.bump(wv, .16, .004, m.bump(folds, .5, .05))).m

def shiny(name, base, rough=.22, **k): return Mat(name, base, rough, Coat_Weight=.6, Coat_Roughness=.08, **k).m

# ------------------------------------------------------------------ a head

def bumps(d, spots):
    """d: directions. spots: (direction, how far out, how wide)."""
    r = np.zeros(len(d))
    for c, h, w in spots:
        c = np.asarray(c, float); c /= np.linalg.norm(c); r += h * np.exp(-((1 - d @ c) * 2) / (w * w))
    return r

def both(x, y, z, h, w): return [((x, y, z), h, w), ((-x, y, z), h, w)]

class Head:
    """Middle of the head at the origin, about one unit in every direction, looking along -y."""
    EYE = (.375, -.68, .02); BALL = .292; MOUTH = -.46
    SHAPE = both(.66, -.62, -.44, .085, .46) + both(.40, -.90, .04, -.075, .25) + [((0, -.66, -.80), .075, .60), ((0, -.75, .55), .045, .55), ((0, -1, -.20), .105, .10)]

    def surface(self, d):
        d = np.asarray(d, float); d = d / np.linalg.norm(d, axis=-1, keepdims=True); z = d[:, 2]
        narrow = 1 - .05 * np.clip(-z - .05, 0, 1) ** 1.2
        return d * (np.array([1.02, .95, .97]) * np.stack([narrow, np.ones_like(z), np.ones_like(z)], 1)) * (1 + bumps(d, self.SHAPE))[:, None]

    def front(self, x, z, lift=0.0):
        """The point of the face seen at x, z from the front."""
        x, z = np.broadcast_arrays(np.asarray(x, float), np.asarray(z, float)); dx, dz = x.ravel().copy(), z.ravel().copy()
        for _ in range(7):
            p = self.surface(np.stack([dx, -np.sqrt(np.clip(1 - dx ** 2 - dz ** 2, .02, 1)), dz], 1)); dx += (x.ravel() - p[:, 0]) * .8; dz += (z.ravel() - p[:, 2]) * .8
        n = p / np.linalg.norm(p, axis=1, keepdims=True)
        return p + n * np.asarray(lift, float).reshape(-1, 1)

    def __init__(self, name, skin_mat, hair_mat, iris='#5a3018', lash=True):
        self.name = name; self.root = link(bpy.data.objects.new(name + ' head', None)); self.skin = skin_mat; self.hair = hair_mat; self.pieces = []
        nu, nv = 288, 200; u = np.linspace(0, 2 * np.pi, nu, endpoint=False); v = np.linspace(.0005, np.pi - .0005, nv); U, V = np.meshgrid(u, v, indexing='ij')
        d = np.stack([np.sin(V) * np.sin(U), -np.sin(V) * np.cos(U), np.cos(V)], -1).reshape(-1, 3)
        o = self.add(mesh(name + ' face', self.surface(d), grid(nu, nv, True)[:, ::-1], skin_mat))
        colour(o, 'blush', np.clip(bumps(d, both(.66, -.70, -.36, .42, .24) + [((0, -1, -.21), .30, .10)] + both(1, 0, -.02, .5, .2)), 0, 1))
        for s in (-1, 1):
            e = self.add(blob(name + ' ear', [(s * 1.07, .02, -.06, .20, .42, .8, 1.15), (s * 1.03, .0, -.22, .11, .5, .8, 1)], skin_mat, .025)); colour(e, 'blush', np.full(len(e.data.vertices), .55))
        self.eyes = [self.eye(s, iris, lash) for s in (-1, 1)]
        self.brows = [self.add(mesh(name + ' brow', *tube(self.brow(s, 0, 0), self.brow_width(), 12, .55), hair_mat)) for s in (-1, 1)]
        for b in self.brows: n = len(b.data.vertices); colour(b, 'strand', np.linspace(0, .6, n)); colour(b, 'along', np.zeros(n))
        self.make_mouth(); self.pose()

    def add(self, o, parent=None): o.parent = parent or self.root; self.pieces.append(o); return o

    # ---- eyes
    def eye(self, s, iris, lash):
        c = Vector((s * self.EYE[0], self.EYE[1], self.EYE[2])); hold = self.add(bpy.data.objects.new('eye', None)); link(hold); hold.location = c
        m = Mat(self.name + ' eye', '#f7f3ee', .12, Subsurface_Weight=.12, Subsurface_Scale=.03, Coat_Weight=1.0, Coat_Roughness=.02)
        p = m.node('SeparateXYZ', Vector=m.node('TexCoord').outputs['Object']); a = m.math('ARCTAN2', m.math('SQRT', m.math('ADD', m.math('MULTIPLY', p.outputs[0], p.outputs[0]), m.math('MULTIPLY', p.outputs[2], p.outputs[2]))), m.math('MULTIPLY', p.outputs[1], -1.0))
        a = m.math('DIVIDE', a, 1.0); rays = m.noise(9, 4, m.node('CombineXYZ', i0=m.math('MULTIPLY', m.math('ARCTAN2', p.outputs[0], p.outputs[2]), 2.6), i1=m.math('MULTIPLY', a, 1.2)).outputs[0])
        lighter = m.mix(m.ramp(rays, (.35, 0.), (.7, 1.)), iris, '#a8683a'); ir = m.mix(m.ramp(a, (.34, 0.), (.60, .85)), lighter, '#1c0d06')
        c1 = m.mix(m.ramp(a, (.295, 1.), (.325, 0.), ease='LINEAR'), ir, '#060303'); c2 = m.mix(m.ramp(a, (.60, 0.), (.645, 1.), ease='LINEAR'), c1, m.mix(m.ramp(a, (.75, 0.), (1.4, .5)), '#fbf7f2', '#d9a99a'))
        m.set(Base_Color=c2)
        n = 64; u = np.linspace(0, 2 * np.pi, n, endpoint=False); v = np.linspace(.001, np.pi - .001, 40); U, V = np.meshgrid(u, v, indexing='ij'); d = np.stack([np.sin(V) * np.sin(U), -np.cos(V), np.sin(V) * np.cos(U)], -1).reshape(-1, 3)
        bulge = 1 + .035 * np.exp(-(np.arccos(np.clip(-d[:, 1], -1, 1)) / .5) ** 2); ball = self.add(mesh('ball', d * self.BALL * bulge[:, None], grid(n, 40, True), m.m), hold)
        glint = Mat('glint', '#ffffff', 1); glint.set(Emission_Color=(1, 1, 1, 1), Emission_Strength=1.6)
        for (gx, gz, gr) in ((-.075, .085, .034), (.07, -.07, .015)):
            g = blob('glint', [(0, 0, 0, gr, 1, .3, 1)], glint.m, gr / 5); self.add(g, hold); q = Vector((gx, 0, gz)); q.y = -math.sqrt(self.BALL ** 2 - gx * gx - gz * gz) * 1.045; g.location = q; g.rotation_euler = (0, 0, 0); g.visible_shadow = False
        # The lids are caps a little larger than the ball that turn round its middle.
        lids = []
        for up in (1, -1):
            u2 = np.linspace(-1.5, 1.5, 48); v2 = np.linspace(0, 1.75, 22); U2, V2 = np.meshgrid(u2, v2, indexing='ij')
            r = self.BALL * (1.075 + .035 * np.exp(-(V2 / .16) ** 2)); d2 = np.stack([np.sin(U2) * np.cos(V2 * .98), -np.cos(U2) * np.cos(V2), up * np.sin(V2)], -1); pts = (d2 * r[..., None]).reshape(-1, 3); f = grid(48, 22)
            l = self.add(mesh('lid', pts, f if up < 0 else f[:, ::-1], self.skin), hold); colour(l, 'blush', np.full(len(pts), .25)); lids.append(l)
            if up > 0 and lash:
                e = [np.array([math.sin(a_), -math.cos(a_), 0]) * self.BALL * 1.115 for a_ in np.linspace(-1.25, 1.25, 30)]; k = self.add(mesh('lash', *tube(e, .017 + .012 * np.sin(np.linspace(0, np.pi, 30)), 8), self.hair), l)
                colour(k, 'strand', np.zeros(len(k.data.vertices))); colour(k, 'along', np.zeros(len(k.data.vertices)))
                for a_ in (np.linspace(.85, 1.2, 3)):
                    b = np.array([math.sin(s * a_), -math.cos(s * a_), 0]) * self.BALL * 1.11; out = np.array([s * .055, -.03, .035]); q = self.add(mesh('lash', *tube([b, b + out * .55 + [0, 0, -.004], b + out], [.013, .010, .003], 6), self.hair), l)
                    colour(q, 'strand', np.zeros(len(q.data.vertices))); colour(q, 'along', np.zeros(len(q.data.vertices)))
        return dict(hold=hold, ball=ball, up=lids[0], low=lids[1], side=s)

    # ---- brows
    def brow_width(self): return .017 + .021 * np.sin(np.linspace(.35, np.pi - .15, 16))
    def brow(self, s, up, sad):
        t = np.linspace(0, 1, 16); x = .20 + .36 * t; z = .475 + .058 * np.sin(np.pi * (.12 + .80 * t)) - .045 * t + up * .11 + sad * (.09 * (1 - t) - .03); return self.front(s * x, z, .022)

    # ---- mouth
    def mouth_curves(self, o, w, r, sm):
        """o opened, w drawn wide, r rounded, sm smiling. Returns the upper and the lower edge."""
        u = np.linspace(-1, 1, 41); half = .225 + .05 * w - .125 * r + .045 * sm; x = u * half; arch = 1 - u * u; corner = (.085 * sm) * np.abs(u) ** 1.7
        up = self.MOUTH + corner + arch * (.012 + .035 * o + .03 * r * o) + .012 * np.exp(-((np.abs(u) - .2) / .15) ** 2) * (1 - r); low = self.MOUTH + corner - arch ** (.8 + .1 * r) * (.012 + .25 * o * (1 - .25 * w) + .03 * sm * o)
        return x, up, low
    def make_mouth(self):
        deep = Mat('mouth', '#4a0f14', .5, Subsurface_Weight=.1); deep.set(Base_Color=deep.mix(deep.attr('deep'), '#7a1f22', '#1e0508'))
        self.mats = dict(deep=deep.m, teeth=Mat('teeth', '#fbf8f0', .2, Subsurface_Weight=.15, Subsurface_Scale=.03, Coat_Weight=.6).m, tongue=Mat('tongue', '#d8606a', .32, Subsurface_Weight=.3, Subsurface_Scale=.05, Coat_Weight=.4).m,
            lips=Mat('lips', '#a2553f', .42, Subsurface_Weight=.3, Subsurface_Scale=.05, Coat_Weight=.25).m)
        g = self.mouth_shapes(.2, 0, 0, .5); self.mouth = {}
        for n, (v, f) in g.items(): self.mouth[n] = self.add(mesh('mouth ' + n, v, f, self.mats['lips' if n.startswith('lip') else n]))
        nu, nv = 41, 9; vv = np.tile(np.linspace(0, 1, nv), nu); colour(self.mouth['deep'], 'deep', np.sin(vv * np.pi) ** .7)
    def mouth_shapes(self, o, w, r, sm):
        x, up, low = self.mouth_curves(o, w, r, sm); nv = 9; t = np.linspace(0, 1, nv); f = grid(41, nv)[:, ::-1]
        X = np.repeat(x, nv); Z = (up[:, None] * (1 - t) + low[:, None] * t).ravel(); gap = up - low
        out = {'deep': (self.front(X, Z, .006), f)}
        tooth = np.minimum(gap * .42, .062) * (1 - np.linspace(-1, 1, 41) ** 6); Zt = (up[:, None] - .004 - tooth[:, None] * t).ravel(); out['teeth'] = (self.front(X * .93, Zt, .014 + .006 * 0), f)
        k = np.clip((gap.max() - .05) / .12, 0, 1); a = np.linspace(-1, 1, 41); hump = .16 * (1 - r * .3); xt = a * hump; b = np.interp(xt, x, low); h = np.maximum(gap.max() * .42 * (1 - a * a) ** .5 * k, .0005)
        Zg = (b[:, None] + .008 + h[:, None] * t).ravel(); bulge = (.012 + .03 * np.sin(np.tile(t, 41) * np.pi) * np.repeat(1 - a * a, nv)) * max(k, .02); out['tongue'] = (self.front(np.repeat(xt, nv), Zg, bulge), f)
        taper = .006 + .0095 * np.sin(np.linspace(.12, np.pi - .12, 41)); out['lip up'] = tube(self.front(x, up, .012), taper * (1 + .25 * r), 12); out['lip low'] = tube(self.front(x, low, .014), taper * (1.15 + .3 * r), 12)
        return out

    # ---- everything that moves in a face
    def pose(self, look=(0, 0), blink=0.0, open=0.12, wide=0.0, round=0.0, smile=.7, brow=0.0, sad=0.0, squint=0.0):
        """look: where the eyes point, sideways and up, in radians."""
        for e in self.eyes:
            e['ball'].rotation_euler = (-look[1], 0, -look[0] * 1.0); lift = math.radians(43) + look[1] * .45 + brow * .12 - squint * .25
            e['up'].rotation_euler = (-(lift * (1 - blink) - math.radians(16) * blink), 0, 0); e['low'].rotation_euler = ((math.radians(41) - look[1] * .2 - squint * .3 - smile * .06) * (1 - blink * .55), 0, 0)
        for b, s in zip(self.brows, (-1, 1)): reshape(b, tube(self.brow(s, brow, sad), self.brow_width(), 12, .55)[0])
        for n, (v, _) in self.mouth_shapes(open, wide, round, smile).items(): reshape(self.mouth[n], v)

# ------------------------------------------------------------------ hair

def cap(head, mat, line, thick=.062, part=0.0, n=(260, 90)):
    """Hair combed from a parting: a shell over the head down to the hairline.
    line(azimuth) is how far down it comes, as an angle from the top."""
    nu, nv = n; u = np.linspace(0, 2 * np.pi, nu, endpoint=False); t = np.linspace(0, 1, nv); U, T = np.meshgrid(u, t, indexing='ij'); V = .002 + T * line(U)
    d = np.stack([np.sin(V) * np.sin(U), -np.sin(V) * np.cos(U), np.cos(V)], -1).reshape(-1, 3); th = thick * np.clip((1 - T.ravel()) * 9, 0, 1) ** .45
    p = head.surface(d); x = p[:, 0] - part; front = np.clip(-p[:, 1] + .35, 0, 1); groove = np.exp(-(x / .028) ** 2) * (np.clip(front, 0, 1)) * .055
    wave = .0045 * np.sin(np.arctan2(p[:, 2] + .3, np.abs(x) + .02) * 26 + 3 * p[:, 1]) * np.clip(np.abs(x) * 6, 0, 1); o = mesh('hair', p * (1 + th - groove + wave * np.clip(th * 14, 0, 1))[:, None], grid(nu, nv, True)[:, ::-1], mat)
    # Strands go sideways and down from the parting.
    colour(o, 'strand', p[:, 1] * 1.0 + .22 * np.abs(x)); colour(o, 'along', np.abs(x)); return head.add(o)

def braid(path, width=.105, turns=5.5, r=.066):
    """Three strands laid over each other along a path."""
    p = np.asarray(path, float); n = len(p); t = np.gradient(p, axis=0); t /= np.linalg.norm(t, axis=1, keepdims=True); side = np.cross(t, [0, -1.0, 0]); side /= np.linalg.norm(side, axis=1, keepdims=True) + 1e-9; out = np.cross(side, t)
    k = np.linspace(0, 1, n); taper = np.clip(1.08 - .42 * k, 0, 1); res = []
    for s in range(3):
        a = 2 * np.pi * (turns * k + s / 3); q = p + side * (np.sin(a) * width * .62 * taper)[:, None] + out * (np.sin(2 * a) * width * .33 * taper)[:, None]; res.append(tube(q, r * taper * (1 + .12 * np.cos(2 * a)), 14, .9))
    return res

# ------------------------------------------------------------------ a body

def lathe(profile, folds=0.0, count=9, nu=96, squash=.80, bend=(0, 0)):
    """Cloth hanging round the body. profile: (height, half width) from the top down; folds grow towards the hem."""
    p = np.asarray(profile, float); k = np.linspace(0, 1, 44); z = np.interp(k, np.linspace(0, 1, len(p)), p[:, 0]); r = np.interp(k, np.linspace(0, 1, len(p)), p[:, 1])
    for _ in range(3): r[1:-1] = (r[:-2] + 2 * r[1:-1] + r[2:]) / 4
    u = np.linspace(0, 2 * np.pi, nu, endpoint=False); U, K = np.meshgrid(u, k, indexing='ij'); Z = np.tile(z, (nu, 1)); f = folds * K ** 2 * (np.sin(U * count) + .4 * np.sin(U * (count + 4) + 1)); R = np.tile(r, (nu, 1)) * (1 + f)
    lean = (z[0] - Z) / max(1e-6, z[0] - z[-1]); v = np.stack([R * np.sin(U) + bend[0] * (1 - lean) ** 1.5, -R * np.cos(U) * squash + bend[1] * (1 - lean) ** 1.5, Z], -1).reshape(-1, 3); return v, grid(nu, 44, True)[:, ::-1], U.ravel(), K.ravel()

def limb(a, b, c, r0, r1, n=26):
    """A bent arm or leg as one soft tube, round at the elbow."""
    a, b, c = [np.asarray(v, float) for v in (a, b, c)]; q = np.concatenate([bezier(a, a + (b - a) * .6, b - (b - a) * .18, b * .84 + (a + c) * .08, n // 2), bezier(b * .84 + (a + c) * .08, b + (c - b) * .18, c - (c - b) * .6, c, n // 2)[1:]])
    return q, np.linspace(r0, r1, len(q))

def elbow(a, c, l1, l2, pole):
    """Where the elbow is, for an arm of two lengths that reaches from a to c and bends towards pole."""
    a, c, pole = [np.asarray(v, float) for v in (a, c, pole)]; d = c - a; L = np.linalg.norm(d); k = min(1.4, max(1., L / ((l1 + l2) * .97))); l1, l2 = l1 * k, l2 * k  # arms stretch a little, as they do in cartoons
    m = min(L, (l1 + l2) * .995); d = d / (L + 1e-9); x = (l1 ** 2 - l2 ** 2 + m * m) / (2 * m); h = math.sqrt(max(0, l1 ** 2 - x * x)); p = pole - d * (pole @ d); p /= np.linalg.norm(p) + 1e-9
    return a + d * x + p * h, a + d * m

def hand(name, mat, side, spread=1.0):
    """An open child's hand: the palm at the origin, fingers up, the palm towards the viewer."""
    parts = [(0, 0, .03, .115, 1, .55, 1), (0, 0, -.06, .09, .9, .7, 1)]
    for i, a in enumerate((-.42, -.13, .13, .42)):
        for k in np.linspace(.35, 1, 6): l = (.20, .235, .23, .185)[i] * k; parts.append((math.sin(a * spread) * l * 1.05 + (i - 1.5) * .030, 0, .07 + math.cos(a) * l, .043, 1, 1, 1))
    for k in np.linspace(.2, 1, 6): parts.append((side * (.075 + .125 * k), -.02, -.02 + .10 * k, .046, 1, 1, 1))
    return blob(name, parts, mat, .017)

class Kid:
    """A child of about five units, feet at the origin."""
    HEAD = 3.18
    def __init__(self, name, girl, skin_mat, hair_mat, top, trim, legs, seated=False):
        self.name = name; self.girl = girl; self.seated = seated; self.root = link(bpy.data.objects.new(name, None)); self.skin = skin_mat; self.lift = -.62 if seated else 0
        self.head = Head(name, skin_mat, hair_mat); self.head.root.parent = self.root
        self.top = cloth(name + ' kurta', top, trim); self.legs_mat = cloth(name + ' legs', legs)
        v, f, U, K = self.kurta(0, 0); self.body = self.put(mesh('kurta', v, f, self.top)); a = np.abs(np.angle(np.exp(1j * U)))
        colour(self.body, 'trim', np.clip(((a < .10) & (K < .42)) | (K > .955) | (K < .012), 0, 1).astype(float))
        gold = shiny('button', trim, .3); self.buttons = [self.put(blob('button', [(0, 0, 0, .030, 1, .6, 1)], gold, .012)) for _ in range(3)]
        self.neck = self.put(mesh('neck', *tube([(0, .02, 1.95), (0, .0, 2.5)], [.22, .20], 24), skin_mat)); colour(self.neck, 'blush', np.zeros(len(self.neck.data.vertices)))
        self.sleeves = []; self.hands = []
        for s in (-1, 1):
            q, r = limb((s * .4, 0, 1.95), (s * .8, 0, 1.5), (s * .8, -.2, 1.0), .19, .155); o = self.put(mesh('sleeve', *tube(q, r, 24), self.top)); n = len(o.data.vertices) // 24; colour(o, 'trim', np.tile(np.arange(n) >= n - 6, 24).astype(float)); self.sleeves.append(o)
            h = self.put(hand('hand', skin_mat, s)); colour(h, 'blush', np.full(len(h.data.vertices), .18)); h.rotation_mode = 'QUATERNION'; self.hands.append(h)
        self.legs = []; self.feet = []
        shoe = shiny(name + ' shoe', '#7a3f24' if not girl else '#e2577a', .35)
        for s in (-1, 1):
            q, r = self.leg(s, 0); self.legs.append(self.put(mesh('leg', *tube(q, r, 24), self.legs_mat)))
            foot = blob('foot', [(0, -.10, .02, .15, .95, 1.5, .8), (0, .06, .04, .13, .9, 1, .9)], shoe if not seated else skin_mat, .03); colour(foot, 'blush', np.full(len(foot.data.vertices), .2)); self.feet.append(self.put(foot))
        self.pose()
    def put(self, o): o.parent = self.root; return o
    def kurta(self, sx, sy, sway=0.0):
        l = self.lift; prof = [(2.20 + l, .20), (2.16 + l, .36), (2.04 + l, .47), (1.7 + l, .52), (1.3 + l, .60), (.98, .74), (.58, .98), (.36, 1.02)] if self.seated else [(2.20, .20), (2.16, .36), (2.04, .47), (1.7, .50), (1.35, .55), (1.05, .63), (.80, .72), (.66, .76)]
        return lathe(prof, .045 if not self.seated else .03, 9, bend=(sx, sy))
    def leg(self, s, step):
        if self.seated: return limb((s * .35, -.15, .30), (s * 1.12, -.42, .24), (s * .12, -.92, .17), .25, .15)
        return limb((s * .24, 0, .95), (s * .25, -.03 - step * .1, .55 + abs(step) * .05), (s * .25, -step * .15, .16 + max(0, step) * .18), .21, .15)

    def pose(self, lean=(0, 0), bob=0.0, turn=0.0, nod=0.0, tilt=0.0, left=None, right=None, palms=(0, 0), step=0.0, face=None):
        """lean: how far the shoulders move sideways and forward. left, right: where the hands are,
        from the middle of the chest. turn, nod, tilt: the head, in radians."""
        l = self.lift; sx, sy = lean; chest = np.array([sx * .85, sy * .85, 1.55 + l]); self.root.location.z = bob
        v = self.kurta(sx, sy)[0]; reshape(self.body, v); reshape(self.neck, tube([(sx * .9, sy * .9 + .02, 1.95 + l), (sx, sy, 2.5 + l)], [.22, .20], 24)[0])
        for i, b in enumerate(self.buttons): z = 2.0 + l - i * .17; k = 1 - (2.2 + l - z) / (2.2 + l - v[:, 2].min()); r = np.interp(z, [1.3 + l, 1.7 + l, 2.04 + l, 2.16 + l], [.60, .51, .47, .36]); b.location = (sx * k ** 1.5, sy * k ** 1.5 - r * .80 - .012, z)
        for i, (s, want) in enumerate(((-1, left), (1, right))):
            a = np.array([s * .36 + sx * .97, sy * .97, 1.98 + l]); rest = np.array([s * .62, -.12, -.52]) if not self.seated else np.array([s * .86, -.60, -.42]); c = chest + (rest if want is None else np.asarray(want, float))
            e, c = elbow(a, c, .60, .58, (s * .9, .35, -.5)); q, r = limb(a, e, c, .185, .15); reshape(self.sleeves[i], tube(q, r, 24)[0]); h = self.hands[i]; d = Vector(c - e).normalized(); h.location = Vector(c) + d * .13
            # The palm looks at the viewer when the hand is up, and at the body when it hangs.
            y = Vector((0, 1, 0)); y = (y - d * y.dot(d)).normalized() if abs(d.y) < .95 else Vector((0, 0, 1)); x = y.cross(d); h.rotation_quaternion = Matrix((x, y, d)).transposed().to_quaternion() @ Euler((0, 0, palms[i])).to_quaternion()
        for i, s in enumerate((-1, 1)):
            q, r = self.leg(s, step * s); reshape(self.legs[i], tube(q, r, 24)[0]); f = self.feet[i]; f.location = q[-1] + ([0, -.04, -.10] if not self.seated else [-s * .10, -.05, -.02]); f.rotation_euler = (0, 0, 0) if not self.seated else (0, 0, -s * 1.2)
        h = self.head.root; h.location = (sx * 1.12, sy * 1.12 - .04, self.HEAD + l); h.rotation_euler = (nod, tilt, turn); self.head.pose(**(face or {}))
