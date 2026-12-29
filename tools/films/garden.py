"""A sunny garden: hills, grass, flowers, round trees, a mango tree, marigolds and soft clouds."""
from toon import *

def ground(x, y): return .55 * np.exp(-((x + 9) / 6) ** 2 - ((y - 16) / 7) ** 2) * 4 + .5 * np.exp(-((x - 11) / 8) ** 2 - ((y - 20) / 7) ** 2) * 5 + np.clip(y - 9, 0, None) ** 1.1 * .045 + .05 * np.sin(x * .7) * np.sin(y * .5) * np.clip((y - 3) / 4, 0, 1)

def heap(name, blobs, mat, fine=26, rough=.16, seed=0):
    """Many balls as one mesh, each a little uneven, like clipped leaves or cotton wool."""
    rnd = np.random.default_rng(seed); u = np.linspace(0, 2 * np.pi, fine, endpoint=False); v = np.linspace(.01, np.pi - .01, fine // 2); U, V = np.meshgrid(u, v, indexing='ij'); d = np.stack([np.sin(V) * np.cos(U), np.sin(V) * np.sin(U), np.cos(V)], -1).reshape(-1, 3); F = grid(fine, fine // 2, True); vs = []; fs = []; tone = []
    for i, (x, y, z, r) in enumerate(blobs):
        k = rnd.normal(size=(9, 3)) * 4.5; a = rnd.uniform(0, 6.28, 9); n = np.sin(d @ k.T + a).mean(1); vs.append(d * (r * (1 + rough * n))[:, None] + [x, y, z]); fs.append(F + i * len(d)); tone.append(np.full(len(d), rnd.uniform(0, 1)))
    o = mesh(name, np.concatenate(vs), np.concatenate(fs), mat); colour(o, 'tone', np.concatenate(tone)); return o

def leafy(name, dark, light_, bump=.7, scale=9):
    m = Mat(name, dark, .62, Subsurface_Weight=.18, Subsurface_Scale=.12, Sheen_Weight=.3); c = m.coords(); n = m.noise(scale, 5, c, .65)
    m.set(Base_Color=m.mix(m.ramp(m.math('ADD', m.math('MULTIPLY', n, .75), m.math('MULTIPLY', m.attr('tone'), .3)), (.35, 0.), (.75, 1.)), dark, light_)); return m.set(Normal=m.bump(n, bump, .12)).m

def tree(x, y, size, green, bark, seed, mango=None):
    z = float(ground(np.array(x), np.array(y))); rnd = np.random.default_rng(seed); q = bezier((x, y, z - .2), (x + .1 * size, y, z + 1.0 * size), (x - .15 * size, y, z + 1.6 * size), (x, y, z + 2.6 * size), 20)
    mesh('trunk', *tube(q, np.linspace(.42, .26, 20) * size, 20), bark)
    for s in (-1, 1): mesh('branch', *tube(bezier(q[12], q[12] + [s * .3 * size, 0, .4 * size], q[12] + [s * .7 * size, 0, .5 * size], q[12] + [s * 1.1 * size, 0, 1.2 * size], 12), np.linspace(.17, .09, 12) * size, 12), bark)
    b = [(x + rnd.uniform(-1.5, 1.5) * size, y + rnd.uniform(-1, 1) * size, z + (3.1 + rnd.uniform(-.55, 1.0)) * size, rnd.uniform(.75, 1.15) * size) for _ in range(20)]; heap('leaves', b, green, 40, .22, seed)
    if mango:
        for i in range(9): a = rnd.uniform(-1.7, 1.7); mesh('stalk', *tube([(x + a * size, y - 1.35 * size, z + 2.5 * size), (x + a * size, y - 1.4 * size, z + 2.0 * size)], .018 * size, 6), bark); g = blob('mango', [(0, 0, 0, .19 * size, .85, .8, 1.1), (.05 * size, 0, -.10 * size, .15 * size, .8, .8, 1)], mango, .04 * size); g.location = (x + a * size, y - 1.4 * size, z + 1.85 * size)

def grass(area, count, seed=1, tall=(.10, .22)):
    rnd = np.random.default_rng(seed); x = rnd.uniform(area[0], area[1], count); y = area[2] + (area[3] - area[2]) * rnd.uniform(0, 1, count) ** 1.6; z = ground(x, y); h = rnd.uniform(*tall, count) * (1 + .03 * np.clip(y, 0, None)); a = rnd.uniform(0, 2 * np.pi, count); w = .016 * (1 + .06 * np.clip(y, 0, None)); lx = rnd.normal(0, .35, count) * h; ly = rnd.normal(0, .35, count) * h
    p = np.stack([x, y, z], 1); s = np.stack([np.cos(a) * w, np.sin(a) * w, np.zeros(count)], 1); mid = np.stack([lx * .35, ly * .35, h * .6], 1); top = np.stack([lx, ly, h], 1); v = np.stack([p - s, p + s, p + mid - s * .7, p + mid + s * .7, p + top], 1).reshape(-1, 3); i = np.arange(count)[:, None] * 5
    me = bpy.data.meshes.new('grass'); f = np.concatenate([np.concatenate([i, i + 1, i + 3, i + 2], 1), np.concatenate([i + 2, i + 3, i + 4, i + 4], 1)]).tolist(); me.from_pydata(v.tolist(), [], [tuple(dict.fromkeys(q)) for q in f]); o = link(bpy.data.objects.new('grass', me))
    m = Mat('grass', '#4fae2a', .55, Subsurface_Weight=.0, Transmission_Weight=0.0); m.set(Base_Color=m.mix(m.attr('tip'), m.mix(m.attr('tone'), '#3f9a22', '#6cc23a'), '#b6e65a')); me.materials.append(m.m); colour(o, 'tip', np.tile([0, 0, .45, .45, 1.], count)); colour(o, 'tone', np.repeat(rnd.uniform(0, 1, count), 5)); return o

def flowers(area, count, colours, seed=2, size=.085, clear=None):
    rnd = np.random.default_rng(seed); heart = Mat('heart', '#ffcf2e', .6).m
    for c in colours:
        m = Mat('petal', c, .5, Subsurface_Weight=.25, Subsurface_Scale=.03).m; P = []; H = []
        while len(H) < count // len(colours):
            x = rnd.uniform(area[0], area[1]); y = area[2] + (area[3] - area[2]) * rnd.uniform() ** 1.4
            if clear and abs(x) < clear and y < 1.6 and y > -2.0: continue
            z = float(ground(np.array(x), np.array(y))) + rnd.uniform(.13, .24); r = size * rnd.uniform(.8, 1.3) * (1 + .03 * max(0, y)); H.append((x, y - r * .3, z + r * .15, r * .55))
            for a in np.linspace(0, 2 * np.pi, 6)[:-1]: P.append((x + math.cos(a) * r, y, z + math.sin(a) * r * .8, r * .62))
        heap('petals', P, m, 10, .0, 3); heap('hearts', H, heart, 10, .0, 3)

def marigolds(x, y, size, seed=5):
    rnd = np.random.default_rng(seed); z = float(ground(np.array(x), np.array(y))); g = leafy('bush', '#1f6b25', '#4fae3a', .9, 14); heap('bush', [(x + rnd.uniform(-1, 1) * size, y + rnd.uniform(-.5, .5) * size, z + rnd.uniform(.1, .75) * size, rnd.uniform(.35, .55) * size) for _ in range(12)], g, 30, .3, seed)
    for c in ('#ff8a00', '#ffb300'):
        m = Mat('marigold', c, .6, Subsurface_Weight=.3, Subsurface_Scale=.05, Sheen_Weight=.3, Emission_Color=srgb(c), Emission_Strength=.12); n = m.noise(16, 3, m.coords(), .6); m.set(Normal=m.bump(n, .5, .05)); heap('heads', [(x + rnd.uniform(-1.25, 1.25) * size, y - rnd.uniform(.45, .85) * size, z + rnd.uniform(.25, 1.15) * size, rnd.uniform(.14, .20) * size) for _ in range(15)], m.m, 26, .28, seed + 1)

def clouds(seed=7):
    m = Mat('cloud', '#ffffff', 1.0, Subsurface_Weight=.5, Subsurface_Scale=1.5, Emission_Color=(.85, .93, 1, 1), Emission_Strength=.38); rnd = np.random.default_rng(seed)
    for x, y, z, s in ((-15, 52, 12.5, 2.0), (1.5, 58, 15.5, 1.7), (15, 52, 13.0, 2.2), (-6, 60, 10.5, 1.0), (25, 55, 10.0, 1.5)):
        heap('cloud', [(x + a * s * 1.0, y + rnd.uniform(-.6, .6) * s, z + (1.15 - .28 * abs(a)) * s * rnd.uniform(.35, .6), s * (1.15 - .22 * abs(a)) * rnd.uniform(.75, 1.0)) for a in np.linspace(-2.4, 2.4, 9)], m.m, 36, .10, seed)

def sky(sun=4.2):
    w = bpy.data.worlds.new('sky'); bpy.context.scene.world = w; w.use_nodes = True; t = w.node_tree; b = t.nodes['Background']; c = t.nodes.new('ShaderNodeTexCoord'); p = t.nodes.new('ShaderNodeSeparateXYZ'); r = t.nodes.new('ShaderNodeValToRGB'); e = r.color_ramp.elements; e[0].position = .0; e[0].color = srgb('#c9f0ff'); e[1].position = .55; e[1].color = srgb('#2f9df5'); m = e.new(.18) if hasattr(e, 'new') else None; m.color = srgb('#7fd0ff')
    t.links.new(c.outputs['Generated'], p.inputs[0]); t.links.new(p.outputs[2], r.inputs[0]); t.links.new(r.outputs[0], b.inputs[0]); b.inputs[1].default_value = 1.35
    l = bpy.data.lights.new('sun', 'SUN'); l.energy = sun; l.angle = math.radians(5); l.color = srgb('#fff0d2')[:3]; o = link(bpy.data.objects.new('sun', l)); o.rotation_euler = (math.radians(50), 0, math.radians(-32))
    # A large soft light from the front keeps the faces bright, as a film crew would.
    f = bpy.data.lights.new('front', 'AREA'); f.shape = 'DISK'; f.size = 9; f.energy = 1500; f.color = srgb('#fff3e2')[:3]; q = link(bpy.data.objects.new('front', f)); q.location = (1.5, -15, 6.5); q.rotation_euler = (Vector((0, 0, 2.6)) - q.location).to_track_quat('-Z', 'Y').to_euler(); f.specular_factor = .35; return o

def garden(full=True):
    sky(); x = np.linspace(-45, 45, 180); y = np.linspace(-14, 60, 150); X, Y = np.meshgrid(x, y, indexing='ij'); m = Mat('lawn', '#58b52e', .85); c = m.coords(); m.set(Base_Color=m.mix(m.ramp(m.noise(.35, 4, c), (.35, 0.), (.7, 1.)), '#57b82f', '#8fd944'), Normal=m.bump(m.noise(6, 5, c), .5, .08)); mesh('lawn', np.stack([X, Y, ground(X, Y)], -1).reshape(-1, 3), grid(180, 150), m.m)
    bark = Mat('bark', '#8a5a34', .8); n = bark.noise(7, 5, bark.coords(scale=(3, 3, .7)), .6); bark.set(Base_Color=bark.mix(bark.ramp(n, (.3, 0.), (.7, 1.)), '#6e4427', '#a8744a'), Normal=bark.bump(n, .8, .08)); g1 = leafy('green', '#2f8f2f', '#8fdc4a'); g2 = leafy('green deep', '#1f7a35', '#6cc94a'); mango = Mat('mango', '#ffb02e', .35, Subsurface_Weight=.2, Subsurface_Scale=.1, Coat_Weight=.3); mango.set(Base_Color=mango.mix(mango.ramp(mango.node('SeparateXYZ', Vector=mango.node('TexCoord').outputs['Object']).outputs[2], (.42, 0.), (.75, 1.)), '#ffb52e', '#e8503a'))
    tree(9.4, 9.5, 1.55, g2, bark.m, 3, mango.m); tree(-11.6, 13, 1.65, g1, bark.m, 8); tree(-6.5, 34, 1.5, g2, bark.m, 11); tree(5.5, 40, 1.5, g1, bark.m, 14); tree(20, 30, 1.9, g1, bark.m, 17); tree(-23, 33, 2.0, g2, bark.m, 19)
    marigolds(-6.6, 3.2, 1.15); marigolds(6.9, 3.4, 1.05, 9); clouds()
    if full: grass((-13, 13, -7, 14), 90000); flowers((-11, 11, -5.5, 9), 210, ('#ffffff', '#ff6fa3', '#ffd23f', '#9a6bff'), clear=3.6)
