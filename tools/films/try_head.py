import sys, time, os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from toon import *; import stage
out = sys.argv[-1]; s = stage.start(520, 560, 40); stage.studio((0, 0, 0), .9)
sk = skin('skin', '#b9764c', '#c4553c'); hr = hair('hair'); h = Head('asha', sk, hr)
cap(h, hr, lambda u: 1.98 - .98 * np.exp(-(np.angle(np.exp(1j * u)) / .95) ** 4) - .0 * u)
red = shiny('band', '#e23b4e', .35)
for sd in (-1, 1):
    path = bezier((sd * .93, .12, -.30), (sd * 1.25, .05, -.55), (sd * 1.18, -.25, -1.0), (sd * .98, -.42, -1.65), 70)
    for v, f in braid(path): o = h.add(mesh('braid', v, f, hr)); n = len(v); colour(o, 'strand', np.tile(np.linspace(0, 1, 14)[:, None], (1, n // 14)).ravel() * .35); colour(o, 'along', np.zeros(n))
    for q in (0, -1): h.add(mesh('tie', *tube([path[q] + [math.cos(a) * .10, math.sin(a) * .10, 0] for a in np.linspace(0, 2 * np.pi, 24)], .035, 10, cap=False), red))
wall = Mat('wall', '#e7c9a0', .95).m; mesh('wall', [(-20, 6, -20), (20, 6, -20), (20, 6, 20), (-20, 6, 20)], [(0, 1, 2, 3)], wall)
stage.camera((0, -9.5, .15), (0, 0, -.18), 85)
for i, p in enumerate((dict(), dict(look=(.45, .05), open=.75, smile=.8, brow=.6), dict(blink=1, open=.0, smile=.6))):
    h.pose(**p); h.root.rotation_euler = ((0, 0, 0), (0, 0, .55), (0, 0, 0))[i]; t = time.time(); stage.shoot(f'{out}/head{i}.png'); print(i, round(time.time() - t, 1), 's')
