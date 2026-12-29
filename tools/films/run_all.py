"""Renders every film one after the other, and goes on where it stopped.

    python run_all.py OUT        stops when a file named stop.txt lies beside OUT

Runs at low priority and only while the computer is plugged in, so that it can be used meanwhile.
"""
import os, subprocess, sys, time
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.abspath(sys.argv[1]); STOP = os.path.join(os.path.dirname(OUT), 'stop.txt')
JOBS = [[f'fig_{n}'] for n in ('butterfly', 'fish', 'duck', 'bird', 'ball', 'gaju')] + [['meadow'], ['play_one'], ['pattern_one'], ['cue_ball'], ['cue_duck'], ['play_two'], ['pattern_two'], ['quiet'], ['dance'], ['talk_te'], ['talk_hi', '--faces'], ['talk_en', '--faces']]

def plugged_in():
    if os.name != 'nt': return True
    import ctypes
    b = (ctypes.c_byte * 12)(); ctypes.windll.kernel32.GetSystemPowerStatus(ctypes.byref(b)); return b[0] != 0
def awake(on):
    if os.name == 'nt': import ctypes; ctypes.windll.kernel32.SetThreadExecutionState(0x80000001 if on else 0x80000000)

def main():
    os.makedirs(OUT, exist_ok=True); log = open(os.path.join(OUT, 'log.txt'), 'a', buffering=1, encoding='utf-8'); awake(True)
    try:
        for job in JOBS:
            mark = os.path.join(OUT, job[0], 'done.txt')
            for go in range(6):
                if os.path.exists(mark): break
                while not plugged_in():
                    if os.path.exists(STOP): return
                    awake(False); time.sleep(30)
                awake(True); t = time.time()
                p = subprocess.Popen([sys.executable, os.path.join(HERE, 'films.py'), job[0], OUT, '--gpu'] + job[1:], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, creationflags=0x4000 if os.name == 'nt' else 0)
                for line in p.stdout:
                    if line.startswith(job[0]): log.write(time.strftime('%H:%M:%S ') + line)
                    if os.path.exists(STOP) or not plugged_in(): p.terminate(); break
                p.wait()
                if os.path.exists(STOP): log.write('stopped\n'); return
                if p.returncode == 0: open(mark, 'w').write('ok'); log.write(f'== {job[0]} finished in {(time.time() - t) / 60:.1f} min\n')
                else: log.write(f'== {job[0]} ended with {p.returncode}\n')
        log.write('ALL DONE\n')
    finally: awake(False)
main()
