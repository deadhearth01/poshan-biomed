# Measuring the gaze engine on real people

`extract.py` prepares photographs of people who were looking at known points on a screen.
`RealGazeCheck` in `android/shared` then runs **the same Kotlin code the app ships** on them.

```bash
pip install mediapipe h5py numpy opencv-python-headless requests
python3 tools/gaze-validation/extract.py /a/folder/outside/the/repository
cd android
POSHAN_GAZE_DATA=/a/folder/outside/the/repository/gaze.bin \
  ./gradlew :shared:jvmTest --tests '*RealGazeCheck*' -i --rerun-tasks | grep GAZE
```

## The photographs may not be committed

They are a sample of MPIIFaceGaze (Zhang et al., *It's Written All Over Your Face*, CVPRW 2017;
*MPIIGaze*, IEEE TPAMI 2019): 15 adults using their own laptops in daily life. The licence is
CC BY-NC-SA 4.0. They are used to **measure** the engine and nothing is learned from them, so
nothing in the app carries that licence. Keep the folder outside the repository; the script
refuses to write inside it.

## Result

2,698 photographs, 60 sittings. Average error in degrees, and how often the right side of the
middle was picked for points 4–6° and 7–10° away from it. The two halves of a phone held on
its side at a child's lap distance are about 20° apart, centre to centre.

| Measured with | Looks to calibrate on | Sideways | Up-down | Right side, 4–6° | 7–10° |
|---|---|---|---|---|---|
| Face points only | 0 | 3.45 | – | 92% | 99% |
| | 9 | 2.70 | 3.23 | 93% | 98% |
| | 25 | 2.46 | 2.83 | 95% | 99% |
| + edge of the iris | 0 | 3.35 | – | 90% | 98% |
| | 9 | 2.44 | 3.25 | 96% | 99% |
| | 25 | 2.18 | 2.84 | 96% | 99% |
| + eye position from the whole face (**in the app**) | 0 | **3.08** | – | 89% | 98% |
| | 9 | **2.27** | 3.25 | 95% | 99% |
| | 25 | **2.06** | 2.86 | 96% | 99% |

A session gives about 40 looks. Up-down is not used before calibration.

For comparison, on the same photographs:

- The app's first engine called nearly every look "centre": it named the correct side for 0% of
  points 2–6° away, 2% at 7–10° and 8% at 10–14°.
- A published neural network, *MobileGaze MobileNetV2* (Arm's Apache-2.0 build), had a sideways
  error of 6.19° uncalibrated and 4.45° after 25 looks. Mixing it in did not help, so it was
  not added.
- The best any straight-line rule could do on these photographs, fitted to each sitting with all
  its answers known, is 1.89°.

**Pixels matter, through the iris edge.** With 5 looks the error was 2.92° with the iris 10
pixels wide, 2.84° with 14 and 2.66° with 20. The app therefore reads the eyes from a 1280×960
picture while the face model gets a small copy.

**One frame trembles by about 1°.** The same photograph with fresh sensor noise and a pixel or
so of movement gives answers that wander by 0.98° (standard deviation). The app uses the middle
of five frames.

## What this does not show

- **They are adults.** No openly licensed set of children looking at known points on a phone was
  found. The app measures its own error on each child during calibration and reports it.
- **They are photographs, taken over days in changing light.** A session is a few minutes of
  video in one place, which should be kinder, but that has not been measured either.
- **Laptops, not phones.** The camera of a phone lying on its side is at the edge of the screen,
  not above it. The geometry handles that, and simulation covers it, but no real phone has been
  through this test.
