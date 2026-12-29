import sys, time, os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cast import *; import stage
out = sys.argv[-1]; s = stage.start(700, 640, 32); stage.studio((0, 0, 2), 1.5)
a = asha(); a.root.location.x = -1.45; k = kiran(); k.root.location.x = 1.45
a.pose(right=(.95, -.35, .75), face=dict(open=.55, smile=.9, brow=.4), tilt=.08); k.pose(left=(-.95, -.35, .72), turn=-.25, face=dict(open=.3, smile=.9, look=(-.2, 0)), tilt=-.06)
wall = Mat('wall', '#8fd0f5', .95).m; mesh('wall', [(-30, 9, -20), (30, 9, -20), (30, 9, 20), (-30, 9, 20)], [(0, 1, 2, 3)], wall); mesh('floor', [(-30, -20, 0), (30, -20, 0), (30, 12, 0), (-30, 12, 0)], [(0, 1, 2, 3)], Mat('floor', '#7cc95a', .95).m)
stage.camera((0, -17, 2.7), (0, 0, 2.05), 85); t = time.time(); stage.shoot(f'{out}/kids3d.png'); print(round(time.time() - t, 1), 's')
