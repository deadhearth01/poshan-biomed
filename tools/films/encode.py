"""Makes the app's films out of the rendered pictures, for whatever is finished.

    python encode.py OUT ASSETS [name ...]

A choice is two halves side by side on a soft ground, each in a frame with round corners, so
that the children and the patterns are framed alike. In the talks the pieces round the mouths
are laid over the Telugu pictures, because only they differ.
"""
import json, os, subprocess, sys
OUT, TO = sys.argv[1], sys.argv[2]; os.makedirs(TO, exist_ok=True); FPS = 24
CODE = ['-c:v', 'libx264', '-preset', 'veryslow', '-tune', 'animation', '-crf', '24', '-profile:v', 'high', '-level', '4.0', '-pix_fmt', 'yuv420p', '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709', '-g', '48', '-bf', '2', '-movflags', '+faststart', '-an']
seq = lambda n: ['-framerate', str(FPS), '-i', f'{OUT}/{n}/%04d.png']
done = lambda n: os.path.exists(f'{OUT}/{n}/done.txt')
def run(name, a, graph):
    subprocess.run(['ffmpeg', '-v', 'error', '-y'] + a + ['-filter_complex', graph + ',scale=out_color_matrix=bt709:out_range=tv,format=yuv420p[v]', '-map', '[v]'] + CODE + [f'{TO}/{name}.mp4'], check=True); print(name, os.path.getsize(f'{TO}/{name}.mp4') // 1024, 'KB', flush=True)
ROUND = "format=rgba,geq=r='r(X,Y)':g='g(X,Y)':b='b(X,Y)':a='255*clip(26.5-hypot(max(0,26-min(X,W-1-X)),max(0,26-min(Y,H-1-Y))),0,1)'"
# The patterns are a little brighter than the children; match.py says by how much.
def choice(name, people, pattern, dim): run(name, seq(people) + seq(pattern), f"color=0xBFE3F5:s=1600x720:r={FPS}:d=10[g];[0]scale=640:686,{ROUND}[a];[1]scale=640:686,lutrgb=r=val*{dim}:g=val*{dim}:b=val*{dim},{ROUND}[b];[g][a]overlay=16:17:shortest=1[h];[h][b]overlay=944:17:shortest=1")
ALONE = ('cue_ball', 'cue_duck', 'quiet', 'dance', 'talk_te')
want = sys.argv[3:]
for n in ALONE:
    if done(n) and (not want or n in want): run(n, seq(n), '[0]null')
for n, a, b, dim in (('choice_one', 'play_one', 'wheels_one', .957), ('choice_two', 'play_two', 'wheels_two', .957)):
    if done(a) and done(b) and (not want or n in want): choice(n, a, b, dim)
for l in ('hi', 'en'):
    n = f'talk_{l}'
    if done(n) and done('talk_te') and (not want or n in want):
        # films.py renders these pieces: Talk.part, in shares of 1600 by 720 from the bottom left
        import glob
        from PIL import Image
        os.makedirs(f'{OUT}/{n}_whole', exist_ok=True)
        for f in sorted(glob.glob(f'{OUT}/talk_te/*.png')):
            k = int(os.path.basename(f)[:4]); t = k / FPS; w = Image.open(f).convert('RGB'); p = f'{OUT}/{n}/{k:04d}.png'
            if os.path.exists(p):
                turn = int((t - 1.2) // 3.0); x0 = .155 if turn % 2 == 0 else .535; m = Image.open(p).convert('RGB'); w.paste(m, (round(x0 * 1600), 720 - round(.86 * 720)))
            w.save(f'{OUT}/{n}_whole/{k:04d}.png', compress_level=1)
        run(n, seq(n + '_whole'), '[0]null')
