"""Puts the pictures of the loose figures on one sheet each, for the app.

    python pack.py OUT ASSETS        OUT as films.py left it, ASSETS the app's figures folder
"""
import glob, os, sys
from PIL import Image
OUT, TO = sys.argv[1], sys.argv[2]; os.makedirs(TO, exist_ok=True); CELL = 360
for name, columns in (('butterfly', 4), ('fish', 4), ('duck', 4), ('bird', 4), ('ball', 4), ('gaju', 6)):
    f = sorted(glob.glob(f'{OUT}/fig_{name}/*.png')); assert len(f) == (24 if name == 'gaju' else 16), (name, len(f)); s = Image.new('RGBA', (columns * CELL, len(f) // columns * CELL))
    for i, x in enumerate(f): s.paste(Image.open(x).convert('RGBA').resize((CELL, CELL), Image.LANCZOS), (i % columns * CELL, i // columns * CELL))
    s.save(f'{TO}/{name}.webp', quality=82, alpha_quality=90, method=6); print(name, s.size, os.path.getsize(f'{TO}/{name}.webp') // 1024, 'KB')
m = Image.open(f'{OUT}/meadow/0000.png').convert('RGB').resize((1280, 576), Image.LANCZOS); m.save(f'{TO}/meadow.webp', quality=80, method=6); print('meadow', os.path.getsize(f'{TO}/meadow.webp') // 1024, 'KB')
