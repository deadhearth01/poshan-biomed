import sys, time, os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cast import *; from animals import *; from garden import *; import stage
out = sys.argv[-1]; w, h, n = (640, 360, 20) if 'small' in sys.argv else (1280, 720, 40); s = stage.start(w, h, n); s.view_settings.exposure = -.25; t = time.time(); garden(); print('garden', round(time.time() - t, 1))
a = asha(); a.root.location = (-2.75, 0, 0); k = kiran(); k.root.location = (2.75, 0, 0); g = Gaju(); g.root.location = (0, .35, 0); g.root.scale = (1.16,) * 3
a.pose(left=(-.95, -.35, .80), face=dict(open=.6, smile=.95, brow=.4), tilt=.07); k.pose(right=(.95, -.35, .78), face=dict(open=.5, smile=.95, brow=.3), tilt=-.07); g.pose(trunk=.75, side=.12, flap=.3, open=.6, right=(1.0, -.6, .75))
c = stage.camera((0, -19, 2.35), (0, 0, 2.95), 58); c.data.dof.use_dof = True; c.data.dof.focus_distance = 19; c.data.dof.aperture_fstop = .9
t = time.time(); stage.shoot(f'{out}/garden.png'); print('render', round(time.time() - t, 1), 's')
