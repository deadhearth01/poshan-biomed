# 11 — The photometer (urine test)

A small device (XIAO ESP32S3 with an AS7341 light sensor) that shines a green and a yellow lamp
through a tube and measures how much light comes through. The app talks to it over **Bluetooth Low
Energy**; there is no Wi-Fi in it, so the phone keeps its internet meanwhile.

## In the app

- The flask at the top of the main pages: red dot not connected, amber looking, green connected.
  Touched, it opens a drawer with a picture of the device, the newest numbers of both lamps, and
  the button to connect. It takes the place of the read-aloud button that used to be there.
- Part 3, *Urine test with the device*, leads through it: connect, calibrate with the clear tube,
  measure the sample. The device goes through both lamps by itself each time, so each tube is put
  in once. The result has a tab for each lamp.
- The readings are kept with the visit and are in the report and its PDF.

Permissions: *Devices nearby* from Android 12 (asked at the first start and again when needed);
before that Android wants the place permission and Location switched on to find any device.

## What it sends

Service `7d0a0001-5b1e-4c6f-9a37-2f1c8e515590`; commands are written to `…0002…`, the state is read
from and notified by `…0003…`. One phone at a time.

| Command | Does |
| --- | --- |
| `1`, `2` | chooses the green lamp (590 nm channel) or the yellow one (515 nm channel) |
| `i0` | measures the clear tube, I0 |
| `i` | measures the sample, I, with the same gain |
| `r` | forgets all readings |

After each command, and twice around a measurement, 20 bytes, little end first: flags (1 sensor
found, 2 busy), lamp, error, gain, I0, I, OD as floats (not a number: not measured), two wavelengths.
OD = log10(I0 / I). The device sends nothing in between, so "live" means at every measurement.

`shared/…/photometer/Photometer.kt` reads this and has the tests; `app/…/photometer/PhotometerLink.kt`
does the Bluetooth; `PracticePhotometer` answers like the device, for sample data and tests.

## Calibration

`Lab.kt` follows what the device's code asks for. It sends one command, waits for the answer, and
only then sends the next, because the device drops commands when more than four wait.

| | Commands | Then |
| --- | --- | --- |
| Calibrate, clear tube in | `1` `i0` `i` `2` `i0` `i` | the `i` after each `i0` measures the clear tube against itself |
| Measure, sample in | `1` `i` `2` `i` | OD of the sample for each lamp |

- Each lamp has a zero (I0) and a gain of its own; the sample is measured with the gain of the zero.
- The clear tube measured twice should give an OD of 0. More than 0.02 off (our limit, not the
  device's): the light was not steady, and the calibration is not accepted.
- The device sets its gain so that the clear tube gives 38 to 75 % of 36,000 counts. Under 2,000
  even so: hardly any light, and the page says that the numbers will be less exact.
- An OD under -0.02 means more light came through the sample than through the clear tube. The zero
  was wrong, so it has to be calibrated again.
- A calibration holds for half an hour, and ends when the device was away or lost its sensor. The
  device keeps old zeros longer, but does not say when they were taken.
- No answer for ten seconds ends the work with a message. The slowest measurement takes about two.

## What is not known yet

- **What an OD means for vitamin D.** That needs the calibration of the reagent: which lamp counts,
  the curve from OD to concentration, and the limits for low and high. Until then the app shows and
  keeps the numbers, says so, and does not judge them. They do not touch the risk points.
- A sample the device still remembers from another child is never taken for this one: only a
  measurement asked for in this visit is kept.
