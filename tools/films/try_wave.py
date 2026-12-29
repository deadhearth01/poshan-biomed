"""Three seconds of the friends saying hello, to judge the look in motion."""
import sys, os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cast import *; from animals import *; from garden import *; import stage
out = sys.argv[-1]; part, parts = int(sys.argv[-3]), int(sys.argv[-2]); s = stage.start(640, 360, 20, 24); s.view_settings.exposure = -.25; garden()
a = asha(); a.root.location = (-2.75, 0, 0); k = kiran(); k.root.location = (2.75, 0, 0); g = Gaju(); g.root.location = (0, .35, 0); g.root.scale = (1.16,) * 3
c = stage.camera((0, -19, 2.35), (0, 0, 2.95), 58); c.data.dof.use_dof = True; c.data.dof.focus_distance = 19; c.data.dof.aperture_fstop = .9
smooth = lambda x: (lambda t: t * t * (3 - 2 * t))(np.clip(x, 0, 1)); shut = lambda t, at: float(np.clip(1.25 - abs(t - at) / .075, 0, 1))
os.makedirs(out, exist_ok=True)
for f in range(part, 72, parts):
    t = f / 24; up = smooth(t / .55); w = math.sin(t * 9.5); sway = math.sin(t * 2 * math.pi * .9); say = lambda q: max(0, math.sin(t * 13 + q)) * float(.55 < t < 2.3)
    a.pose(lean=(.05 * sway, 0), left=((-.62 - .30 * up) + .16 * w * up, -.12 - .25 * up, -.52 + 1.36 * up), tilt=.09 * sway, turn=.10 * math.sin(t * 1.7), face=dict(open=.12 + .55 * say(0), wide=.5 * say(2), smile=.95, brow=.35 * up, blink=shut(t, 1.35), look=(.10 * math.sin(t * 1.3), 0)))
    k.pose(lean=(-.05 * sway, 0), right=((.62 + .30 * up) + .16 * w * up, -.12 - .25 * up, -.52 + 1.32 * up), tilt=-.09 * sway, turn=-.12 * math.sin(t * 1.5), face=dict(open=.10 + .55 * say(1.2), smile=.95, brow=.3 * up, blink=shut(t, 2.1), look=(-.1 * math.sin(t * 1.1), 0)))
    g.pose(bob=.05 * abs(sway), trunk=float(.05 + .75 * smooth((t - .5) / .6)), side=.12 + .15 * math.sin(t * 5), flap=.35 + .35 * math.sin(t * 7), open=.35 + .5 * float(smooth((t - .7) / .4)), blink=shut(t, 1.75), tilt=.05 * sway, right=(1.0 + .12 * w * up, -.6, -.5 + 1.25 * up))
    stage.shoot(f'{out}/{f:04d}.png')
