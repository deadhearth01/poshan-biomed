import sys, time, os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from toys import *; from garden import sky; import stage
out = sys.argv[-1]; s = stage.start(1100, 620, 24); s.view_settings.exposure = -.25; sky(); mesh('wall', [(-30, 9, -20), (30, 9, -20), (30, 9, 20), (-30, 9, 20)], [(0, 1, 2, 3)], Mat('wall', '#8fd6ff', .95).m)
def put(o, x, z, k=1.0): r = getattr(o, 'root', o); r.location = (x, 0, z); r.scale = (k,) * 3; return o
b = put(ball(), -5.4, 1.6, 1.4); b.rotation_euler = (.5, .4, .3); d = Duck(); put(d, -2.6, .9, 1.35); d.root.rotation_euler = (0, 0, .5)
f = Butterfly(); f.pose(.25); put(f, .5, 1.9); f2 = Butterfly('#ff3f8e', '#d11a5b'); f2.pose(.7); put(f2, 3.6, 1.9, .9); h = Fish(); h.pose(.5); put(h, -4.4, 4.4, 1.2); q = Bird(); q.pose(1., .5); put(q, -.6, 3.6, 1.15); put(balloon(), 2.0, 4.9); p = Pinwheel(['#ff2f45', '#ffc21a', '#1fb86a', '#1f7bff']); p.pose(.3); put(p, 5.3, 4.3, 1.3)
stage.camera((0, -19, 3.1), (0, 0, 3.1), 58); t = time.time(); stage.shoot(f'{out}/toys.png'); print(round(time.time() - t, 1), 's')
