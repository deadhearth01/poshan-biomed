"""Trims the spoken names, brings them to one loudness and puts them in the app.

    python pack.py FROM ASSETS       FROM holds te_asha.wav, hi_asha.wav, ...
"""
import concurrent.futures as cf, glob, os, re, shutil, subprocess, sys
FROM, TO = sys.argv[1], sys.argv[2]
def one(f):
    l, n = os.path.basename(f)[:-4].split('_', 1); out = f'{TO}/{l}/{n}.ogg'; os.makedirs(os.path.dirname(out), exist_ok=True)
    trim = 'silenceremove=start_periods=1:start_threshold=-40dB:start_silence=0.02'
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f, '-af', f'highpass=f=90,volume=6dB,{trim},areverse,{trim.replace("0.02", "0.10")},areverse,loudnorm=I=-15:TP=-1.5:LRA=7,aresample=32000,afade=t=in:d=0.01', '-ac', '1', '-c:a', 'libvorbis', '-q:a', '3', out], check=True)
with cf.ThreadPoolExecutor(4) as p: list(p.map(one, [f for f in sorted(glob.glob(FROM + '/*.wav')) if re.fullmatch(r'(te|hi)_[a-z]+\.wav', os.path.basename(f))]))
shutil.copy(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'names.txt'), TO)
for l in sorted(os.listdir(TO)):
    d = f'{TO}/{l}'
    if os.path.isdir(d): print(l, len(os.listdir(d)), 'names', sum(os.path.getsize(f'{d}/{x}') for x in os.listdir(d)) // 1024, 'KB')
