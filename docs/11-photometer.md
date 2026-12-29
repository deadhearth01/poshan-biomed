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
| `1`, `2` | chooses the green lamp (515 nm channel) or the yellow one (590 nm channel). Measures the dark first, lamp off, for all eleven steps of amplification; busy for about three seconds |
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

## Since 0.43.0

* The wavelengths are 515 nm for the green lamp and 590 nm for the yellow one, as in the device code of
  29 December 2026. In the first version they were the other way round. The device sends them along,
  and what it sends counts.
* A lamp is chosen anew for every tube, because choosing it measures the dark with the lid as it is.
* A density between -0.01 and 0 is shown as 0, as the device's own page does. Anything lower stays
  visible, because then something is wrong.
* The app sends nothing right after connecting. A touch while the device is busy is remembered and
  carried out when it rests.
* **Beside sample data the real device is used.** The made-up one answers only after "Try it with a
  practice one", and says on every page that its numbers are made up. Before, it answered at once, and
  the real device was never looked for.

### When it does not connect

1. The device speaks to one partner at a time: close the page on the laptop and the app on other phones.
2. On the phone, "What happened while connecting" in the drawer lists the steps. The same lines are in
   the phone's log: `adb logcat -s Photometer`.
3. "not found among N devices nearby" with N above 0: the phone's Bluetooth works and the photometer is
   off, too far away or taken by somebody else.

## Live graph, since 0.44.0

The device measures only when it is told to. While the drawer is open, `Lab.watch()` therefore asks for
a sample (`i`) again as soon as the last one is there: about every 0.7 seconds with the newer device
code, about every 2 seconds with the first one. The graph shows the last half minute, as light (I) or
as density (OD), one lamp at a time.

* A calibration or a measurement goes first; watching goes on after it.
* Watching never takes a new zero (`i0`) by itself for a lamp that is calibrated.
* The round button measures everything anew: dark, I₀ and I (`Lab.refresh()`). Nobody says what stands in
  the device then, so it ends the calibration of that lamp.
* A touch on I measures only I. A touch on I₀ measures only I₀; it is meant to be done with the clear
  tube in, and calibrates that lamp if the next reading agrees with it (`Lab.fetch()`).
* "Numbers" shows the same readings as four large values instead of the graph.
* Nothing that is seen live is kept with a visit.
* A device that reports 590 nm for its green lamp has the first code. It looks at each lamp through the
  wrong part of the sensor, so its numbers cannot be corrected in the app; the app says so.

## Looking into the connection, since 0.45.0

Shake the phone and choose "Photometer connection" (or open it from the developer mode's list). It works
with the real records, with sample data and in developer mode, and always with the real device. It shows
the state, signal, device code, sensor, last command with its answering time and the raw last message; it
connects, disconnects, connects afresh (Android forgets what it remembers of the device) or cuts the
connection to see whether it comes back; it sends each command by hand; it lists what sends nearby; and
it keeps a log with times that can be copied or shared. The report names the phone and the device, never
a child and never other people's devices. The page is only in builds with `DEV_TOOLS`.

## The urine test, since 0.46.0

It has the same layout as the drawer: a tab for each light, graph or numbers, one button that measures
everything anew. The difference is that its numbers stand still. A value is measured only when its row
is touched, because the tube is changed in between:

1. clear tube in, touch I₀ with each light (this calibrates that light, if the reading after it agrees);
2. sample in, touch I with each light.

A touched sample is kept with the visit if its light was calibrated less than half an hour ago and the
sample is not brighter than the clear tube. Everything else is shown and not kept, and the page says so.
The graph runs continuously here too. `Lab.watch(lamp, running, keep)` has both ways of working.
