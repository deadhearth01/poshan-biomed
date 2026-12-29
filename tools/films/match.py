"""Compares the children's half of a choice with the patterns' half: brightness, colour, movement.

    python match.py OUT

Each should be within a tenth of the other, so that only what is shown differs, not how strongly.
"""
import glob, sys
import numpy as np
from PIL import Image
def measure(n):
    before = None; light = []; colour = []; move = []
    for f in sorted(glob.glob(f'{sys.argv[1]}/{n}/*.png'))[::4]:
        a = np.asarray(Image.open(f).convert('RGB').resize((168, 180)), float); l = a @ [.2126, .7152, .0722]; light.append(l.mean()); colour.append((a.max(2) - a.min(2)).mean())
        if before is not None: move.append(abs(l - before).mean())
        before = l
    return np.mean(light), np.mean(colour), np.mean(move)
for a, b in (('play_one', 'wheels_one'), ('play_two', 'wheels_two')):
    x, y = measure(a), measure(b); print(a, b, ', '.join(f'{n} {p:.2f} {q:.2f} ({q / p:.3f})' for n, p, q in zip(('brightness', 'colour', 'movement'), x, y)))
