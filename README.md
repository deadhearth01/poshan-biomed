# Poshan

**Offline-first child health screening for ages 0–5, built for Anganwadi and ASHA settings in India.**

An Android app that screens a child across three domains in about fifteen minutes, on a mid-range phone, with no network. Everything is computed on the device. Everything shows its working.

---

## Contents

- [What it does](#what-it-does)
- [What it deliberately does not do](#what-it-deliberately-does-not-do)
- [How the app works](#how-the-app-works)
- [Module 1 — Growth and everyday skills](#module-1--growth-and-everyday-skills)
- [Module 2 — Looking and attention](#module-2--looking-and-attention)
- [Module 3 — Sunlight and vitamin D](#module-3--sunlight-and-vitamin-d)
- [On-device machine learning](#on-device-machine-learning)
- [Offline-first architecture](#offline-first-architecture)
- [Reports and export](#reports-and-export)
- [Design principles](#design-principles)
- [Research and references](#research-and-references)
- [Building](#building)
- [Repository layout](#repository-layout)

---

## What it does

| Module | Measures | Method |
|---|---|---|
| **1. Growth and everyday skills** | Developmental milestones, anthropometry, feeding, vaccines | Caregiver questionnaire + WHO growth standards |
| **2. Looking and attention** | Where the child looks, following a look, answering to their name, the face, finger games | Calibrated on-device eye tracking and face analysis + caregiver questionnaire |
| **3. Sunlight and vitamin D** | Skin type, sun exposure adequacy, deficiency risk | Camera colorimetry + documented risk factors |

Each module produces a plain-language result, a full question-and-answer transcript, and the arithmetic behind every number.

## What it deliberately does not do

It **does not diagnose**, and it never names a condition — not in the UI, not in the report, not in the exports.

Three specific restraints are worth stating because they cost capability:

- **No saccade metrics.** A phone camera runs at 15–30 fps. Saccades are not resolvable at that rate, and neither is eye-region versus mouth fixation on a 6″ screen. The module reports only slow, robust quantities.
- **No vitamin D level.** There is no validated non-invasive biomarker for vitamin D status. The 7-dehydrocholesterol reaction is driven by UV-B near 295 nm, which a phone sensor cannot see; circulating 25(OH)D sits four orders of magnitude below optical detectability. Module 3 reports *risk from documented factors*, not a concentration.
- **No dose figures on screen.** Supplementation preparations differ by an order of magnitude, so printing "400 IU" invites a caregiver to convert wrongly. The app says "the daily drops"; the bottle and the health worker supply the amount. `MAX_SAFE_DAILY_IU = 400` is enforced in code and never exceeded.

---

## How the app works

### The visit

```
Sign in  ──►  Select or add child  ──►  Home: three module tiles
                                            │
        ┌───────────────────────────────────┼───────────────────────────────┐
        ▼                                   ▼                               ▼
   Module 1                            Module 2                        Module 3
   intro → guided walkthrough → questions → measurements
        │                                   │                               │
        └───────────────────────────────────┴───────────────────────────────┘
                                            ▼
                          Results ──► Report ──► PDF / Markdown / SMS
```

Every module follows the same shape: **module intro → step-by-step walkthrough with pictures → the task itself**. The walkthrough is one instruction per screen with a green tick and a red cross, because a caregiver who reads slowly still recognises symbols — and every instruction in it is a condition the measurement is only valid under.

### A session is a visit, not a module

All three modules write into one `AssessmentSession`, keyed to the calendar day. Answers persist on **every single answer**, not at a submit step, so closing the app mid-questionnaire loses nothing.

Reopening a module does one of three things:

- **Not started** → opens
- **Partly done** → resumes silently, answers intact
- **Complete** → asks whether to view the result or run it again; running again creates a *separate dated assessment* rather than overwriting, so repeats become a trend rather than a replacement

### Catch-up questions

A child first seen at 11 months is asked the 0–3, 4–6 and 7–9 month questions too. A skill missed from a band the child has already passed is the delay signal — they are late for it, not approaching it — so that outranks every other rule in the scoring.

Answers are filed under **the band each question belongs to**, not the band of the visit, so the child's profile shows real coverage across the whole 0–5 road.

---

## Module 1 — Growth and everyday skills

### Milestones

123 questions across nine age bands (0–3, 4–6, 7–9, 10–12, 13–18, 19–24, 25–36, 37–48, 49–60 months), from the AIIMS Delhi developmental milestones chart, each with its own illustration.

Four responses, scored:

| Answer | Points | In the report |
|---|---|---|
| Yes | 1 | Yes |
| Sometimes | 0.5 | Sometimes |
| Not yet | 0 | Not yet |
| **Not sure** | none, left out of the score | "Parent not sure", in a column of its own |

"Not sure" says nothing about the child, so it is no part of the points, of the number of points there were to get, of the developmental quotient or of any red flag. Until 0.38 it counted as zero, which made a child look behind whose parent had simply not looked. The questions a parent was not sure of are listed in the report to be checked.

The points are shown for each kind of skill, for each age, and all together (`MilestoneScores`), on the result and in the report, so that a doctor sees where a child is behind.

**No skill is asked twice.** A child of 14 months is asked about the earlier ages too, and some skills belong to two of them ("Does your child respond to their name?"). Eleven such groups are asked once, at the oldest age that fits, and the answer counts at each age (`MilestoneBank.asked`, `answeredBy`). A question that cannot be passed over by mistake: "Next" without an answer says so in red.

**Developmental quotient:**

```
DQ = (developmental age ÷ assessed age) × 100
```

Developmental age accumulates band by band: the fraction of credit earned in each band multiplied by the months of that band the child has lived through. A child with every milestone therefore scores 100 at any age. The assessed age is the chronological age, corrected for children born before 37 weeks until 24 months — the same age that chose the questions.

**Domain status**, in precedence order:

```
any red flag                         → delayed
any missed milestone from an earlier band → delayed
concerns ≥ half the current band     → delayed
concerns ≥ 1                         → some concern
otherwise                            → on track
```

### Growth

WHO Child Growth Standards, real LMS tables from the official spreadsheets, Box-Cox transform:

```
z = ((measurement / M)^L − 1) / (L · S)
```

with the inverse `value = M(1 + L·S·z)^(1/L)` for plotting reference curves.

`S` is a **coefficient of variation**, not an absolute standard deviation — an earlier version divided by it as though it were absolute, which silently produced wrong z-scores for every child.

Weight-for-age, length/height-for-age, BMI-for-age and MUAC-for-age, boys and girls, per month.

**Weight and height are asked for once.** They have one page each, with a picture of how it is done (lying down under two years, standing after that) and at once what the number means for the age. Everything that needs them reads `GrowthLog`: what was measured when the child was added, at a check, or with the plus button, which also takes a day in the past. A check takes over a measurement of the last seven days.

**The arm is measured only when the charts ask for it:** weight and height both below −2 SD, or weight, height or BMI below −3 SD. What this costs: MUAC is an *independent* criterion for severe acute malnutrition, and a child under 115 mm whose charts are less low than that is not found.

### Corrected age for prematurity

```
corrected = chronological − (40 − gestational weeks) × 7 / 30.4375
```

Applied only below **37 weeks** (the definition of term) and only under 24 months. An earlier gate at 40 weeks was subtracting up to three weeks from clinically term babies and scoring them against an easier question set.

---

## Module 2 — Looking and attention

**Under two years** the family answers questions; **from two years** the child plays the watching game, and the questions follow. Of the questions, those that the first part has already answered are not asked again (`EarlyMarkerQuestion.sameAs`).

The child watches four minutes of short cartoons while the front camera follows both eyes and the face, then plays two finger games. A caregiver questionnaire covers what a camera cannot see. Full description: [`docs/03`](docs/03-module2-attention-gaze.md); what the child is shown: [`docs/04`](docs/04-module2-stimulus-design.md).

### What it measures

| | Question | From | Main evidence |
|---|---|---|---|
| **Children or patterns** | Which is watched longer? | 9 months | Pierce 2011, 2016; in Delhi homes, Dubey 2024 |
| **Who is talking** | Do the eyes go to the speaker? | 9 months | Chang 2021 |
| **Following a look** | Do they look where someone else looks? | 9 months | Gazefinder, Hudry 2025 |
| **Their name** | Do they turn when called from behind? | 12 months | Perochon 2021 |
| **The face** | Facing the screen, blinks, head movement, smiles, interest, for people and for things | 9 months | Krishnappa Babu 2022, 2023; Carpenter 2021 |
| **Bubbles** | Popping with a finger | 16 months | Perochon 2023 |
| **Butterfly** | Keeping a finger on it | 24 months | Dubey 2024: the best single task in Delhi |

The ages in the table are those from which the studies say a task works. The app offers the game from 24 months. Results are compared with the studies from 12 to 48 months and only recorded outside that.

### How exact it is

Eye position is worked out from the iris, the eyelids and the head, starting from the anatomy of an eye of the child's age, and adjusted to the child in the first half minute. On 2,698 photographs of 15 adults the average sideways error is **2.3° after 9 looks and 2.1° after 25**, and the right side of the middle is picked 95–99% of the time. The halves of the screen are about 20° apart. How this was measured: [`tools/gaze-validation`](tools/gaze-validation/README.md).

**It has not been measured on children or on a phone.** The app measures its own error on every child and gives no looking result when it is too large.

### What it says

One thing standing out asks for a repeat at the next visit. Two together, or the same one twice running, ask for a developmental check. It never names a condition and gives no probability. "Not enough was seen" is a result of its own and never means fine.

### The advanced view

Switch it on while setting up, or hold the eye in the corner during the game: face mesh, both pupils enlarged and marked, traces of eye and head movement, a ring where the child is looking, and all the numbers. Children look at it, so such a session is saved as a tracking check and not judged.

### Privacy

**No picture of a child is ever stored.** Each is measured and thrown away. Only numbers are kept.

---

## Module 3 — Sunlight and vitamin D

Two layers, kept deliberately apart because they carry different weight.

### Layer 1 — Skin typing (measured)

```
camera frame (RGBA_8888, AE + AWB locked, effects off)
  → rotate once to display orientation
  → on-device segmentation → skin mask
  → grey-card illuminant gains, applied per pixel
  → specular rejection (dichromatic model)
  → skin/non-skin rejection
  → per-channel median
  → sRGB linearise → CIE XYZ (D65) → L*a*b*
  → ITA° = arctan((L* − 50) / b*) × 180/π
  → Fitzpatrick type I–VI
```

`a*` is computed and **discarded** — it carries the haemoglobin signal (perfusion, crying, warmth), which is not melanin. Dropping it is what makes ITA° a melanin proxy rather than a general colour measure.

**Why the grey card is mandatory.** A white shirt looks yellow under a bulb and blue in shade; the shirt did not change, the light did. The card is known to be neutral, so whatever colour it shows belongs to the room. Measured on a real patch: the same skin reads **6.5° of ITA different** before and after correction — an entire skin-type band. No card, no saved reading.

**Acquire-and-freeze.** The reading locks when 12 consecutive frames hold within **±1.5°** with a usable card, ≥50% skin, and `b* > 0.5`. It saves the *median* frame of the window, not the last — the last is the one most likely to catch the start of a movement — and reports its own spread ("steady to ±0.4°"). Without this, whatever number happened to be on screen when a thumb landed would be the saved one, and the press itself shakes the phone.

No contrast enhancement of any kind. CLAHE and similar rewrite `L*` per tile while leaving `b*` alone, corrupting the arctan ratio — the most common defect in published phone-ITA pipelines.

### Layer 2 — Deficiency risk (modelled)

A weighted additive score over documented risk factors: skin type, time outdoors, covering, air quality, solar altitude for the latitude and date, supplementation adherence, prematurity, maternal status, dietary calcium and vitamin D. One interaction term — dark skin combined with little sun, because required exposure rises as available exposure falls.

**Banding is a fraction of each child's own achievable maximum**, not an absolute count:

```
LOW       < 0.30
MODERATE  0.30 – 0.55
HIGH      ≥ 0.55
```

Absolute thresholds were tried and failed twice: the top tier saturated (realistic urban cases scored 13–23 against a threshold of 6, so everything above the line was indistinguishable), and skin type alone reached Moderate — flagging a rural dark-skinned infant who was outdoors daily and reliably taking the drops, for whom nothing was actionable and nothing was wrong.

**Stated assumptions** (in the KDoc, so they can be attacked directly): weights are ordinal from literature effect directions, *not* fitted coefficients — no cohort of under-fives with paired skin readings and serum results exists to fit them to. Tiers rank children against each other; they are not probabilities.

`assess()` accepts external `RiskContribution`s, so a future model plugs in without touching the banding, the UI or the explanation screens.

---

## On-device machine learning

Everything runs locally. No inference leaves the phone.

| Model | Size | Purpose |
|---|---|---|
| **MediaPipe Face Landmarker** | `face_landmarker.task` | 478 landmarks including iris, blendshapes, head pose — drives gaze and face analysis |
| **MediaPipe Selfie Multiclass** | 16 MB `.tflite` | Skin segmentation for module 3 |

### Face and gaze

Face Landmarker runs on a small copy of each picture, on the graphics chip where it can. The edge of the iris is then found in the full 1280×960 picture. The gaze engine itself is plain Kotlin in the multiplatform module [`android/shared`](android/shared), with no learned weights of its own. See [`docs/03`](docs/03-module2-attention-gaze.md).

### Skin segmentation

The selfie multiclass segmenter replaced fixed YCbCr chrominance thresholds (Chai & Ngan 1999), which remain as a fallback. The thresholds were derived under neutral light, so under a warm bulb genuine skin drifts outside them and the whole patch is discarded as "not skin" — the operator sees a refusal and the arm plainly is an arm. The model decides from shape and context, and correctly rejects wooden furniture and tan cloth, which sit inside the skin chrominance box.

The model decides when available; the colour rule is a **fallback, not a second vote** — requiring both to agree would reinherit the exact warm-light failure the model was brought in to fix.

### What is not used

No cloud inference, no face recognition, no identity matching, no emotion classification. The face model produces geometry, and the geometry produces numbers.

---

## Offline-first architecture

Designed for a village with no signal, on a phone with no spare storage.

### The local store is the record

Not a cache of one. Every write goes to disk first; sync is a separate concern that may never happen.

`JsonFileStore` handles durability explicitly:

1. Serialise to a temp file, `fsync` it — without the flush, the rename can reach disk before the bytes do, leaving a file that exists and is empty
2. Move the current file aside as `.bak`
3. Rename the temp into place

Every intermediate state is recoverable. An earlier version did `delete()` then `rename()`, so a crash in the gap destroyed the record it was updating.

Reads try the backup before giving up. A parse failure previously fell through to an empty list — the app showed no children, and the next write persisted that emptiness, turning a recoverable read error into permanent loss.

### Sync

**Optional, and off until someone turns it on.** Appwrite, when a network appears, and only what changed since the last time. WorkManager for periodic sync plus a 3-second foreground loop while the app is open. Writes are local-then-remote, never the reverse. Deleting a child deletes the copies too. Android's own cloud backup leaves the records out.

After updating from a version before `record_json`, run `appwrite/schema.ps1` once more ([`docs/07`](docs/07-data-and-sync.md)).

The client grants only roles its own session holds — an earlier version included `Permission.read(Role.label("admin"))`, which a client may not grant, and every write returned 401. Admin access is a collection-level policy.

### Everything works without a network

Question banks, WHO LMS tables, the immunisation schedule, solar altitude, both ML models, all scoring, PDF and Markdown export. The only network-dependent features are cloud backup and sending a report.

---

## Reports and export

| Format | For |
|---|---|
| **On-screen** | Plain sentence per module, numbers behind drawers |
| **Plain text** | Pasting into a message |
| **PDF** | Printing and carrying to a clinic |
| **Table file (Markdown)** | Every question and answer, for a computer |
| **SMS** | Pre-filled to a doctor's number the parent saved |

All five are drawn from one report, so they cannot say different things. The PDF can also be made in English, for a doctor.

The results screen carries **no raw numbers on its front**. A parent cannot act on "engagement 43%" and will read any percentage as a mark out of a hundred for their child. Each module gets one plain sentence and a status colour; every number that produced it is one tap away, including the arithmetic.

Tapping any module card opens the full transcript: every question, what was answered, and a tally of answered / to watch / not sure.

In the PDF, flagged answers carry a `!` marker **as well as** colour — a report that only works in colour does not work.

SMS uses `ACTION_SENDTO`, which opens the messaging app pre-filled and stops. The parent presses send. The app never transmits a child's health data on its own.

---

## Design principles

**Show the working.** Every screen that produces a number has a button that explains it — plain language first, then the technical basis, then the evidence, then the stated limitation. A screening tool that hides its limits is not trustworthy.

**Refuse rather than guess.** Unusable readings are reported as unavailable, not shown with a caveat. A number on screen gets believed.

**Written for someone who reads slowly.** No medical vocabulary in the interface: not *developmental*, *milestone*, *gaze*, *prophylaxis*, *deficiency*, *melanin*, *rickets*. The real terms live one tap away behind the explanation buttons, where somebody who wants them will look.

**Dynamic haptics.** Feedback varies with what is happening — progress through a walkthrough firms up step by step, a result's severity is felt before it is read, and the skin capture pulses the moment a reading becomes usable, so the operator can watch the child's arm instead of the screen.

---

## Research and references

### Growth

- **WHO Child Growth Standards (2006)** — LMS tables for weight, length/height, BMI and MUAC, 0–60 months
- **de Onis et al. [2010](https://doi.org/10.3945/ajcn.2010.29786)** — under five, overweight is above +2 SD and obesity above +3 SD of weight for height
- **AIIMS Delhi** — developmental milestones chart; the question bank's source
- **AIIMS Child Neurology** — red-flag chart
- **National Immunization Schedule (NIS)** and Indian Academy of Paediatrics schedule

### Attention and gaze

Checked against PubMed. How each is used is in [`docs/03`](docs/03-module2-attention-gaze.md).

- **Children or patterns**: Pierce et al. [2011](https://doi.org/10.1001/archgenpsychiatry.2010.113), [2016](https://doi.org/10.1016/j.biopsych.2015.03.032); Moore et al. [2018](https://doi.org/10.1186/s13229-018-0202-z)
- **START, in Delhi homes with health workers**: Dubey et al. [2024](https://doi.org/10.1177/13623613231182801)
- **SenseToKnow**: Perochon et al. [2023](https://doi.org/10.1038/s41591-023-02574-3); at home on parents' own phones [2024](https://doi.org/10.1056/AIcs2400510); gaze, Chang et al. [2021](https://doi.org/10.1001/jamapediatrics.2021.0530); name, [2021](https://doi.org/10.1111/jcpp.13381); bubbles, [2023](https://doi.org/10.1038/s41746-023-00762-6)
- **The face**: Krishnappa Babu et al. [2022](https://doi.org/10.1111/jcpp.13681), [2023](https://doi.org/10.1038/s41598-023-34293-7); Carpenter et al. [2021](https://doi.org/10.1002/aur.2391)
- **Following a look**: Hudry et al. [2025](https://doi.org/10.1186/s13229-025-00670-4)
- **Calibrating a phone camera**: Valliappan et al. [2020](https://doi.org/10.1038/s41467-020-18360-5); infants, Schlegelmilch & Wertz [2019](https://doi.org/10.1111/infa.12294), Hagihara et al. [2026](https://doi.org/10.3758/s13428-026-03040-x)
- **Jones & Klin** ([2013](https://doi.org/10.1038/nature12715)): decline in looking at eyes between 2 and 6 months. **Not** reproduced: a phone cannot tell eyes from mouth
- **Automated infant eye tracking, a review**: Nyström et al. [2025](https://doi.org/10.1111/infa.70031)
- *Comprehensive Developmental Guide for Early Autism Identification in the Indian Population* — the early-marker question bank

### Skin colorimetry and vitamin D

- **Chardon, Cretois & Hourseau (1991)** — ITA° definition and its six category boundaries
- **Del Bino & Bernerd (2013)** — ITA° validated against extracted melanin content across the full human range
- **Shafer (1985); Klinker, Shafer & Kanade (1988)** — dichromatic reflection model, the basis for specular rejection
- **Chai & Ngan (1999)** — YCbCr skin-colour thresholds (77 ≤ Cb ≤ 127, 133 ≤ Cr ≤ 173)
- **Von Kries** — chromatic adaptation, the grey-card correction
- **Indian Academy of Paediatrics (2021)** and the **Global Consensus on Prevention and Management of Nutritional Rickets (2016)** — universal infant supplementation
- **RBSK** screening card item B5 — the rickets sign list
- **Hyper-Skin-2023** and **Meta BioSkin** — evaluated and rejected for status estimation: they cover 380–1000 nm and 400–1000 nm respectively, while 7-dehydrocholesterol absorbs near 295 nm

### Negative results worth recording

Three things were investigated and deliberately **not** built, each because the evidence did not support it:

1. **Hyperspectral vitamin D estimation** — wrong wavelength range, and 25(OH)D at ~50 nmol/L is four orders of magnitude below optical detectability
2. **A vitamin D risk questionnaire as a screening instrument** — no validated under-5 questionnaire exists, IAP explicitly recommends against screening healthy children, and serum testing is unavailable below district hospital level. The real gap is delivery: correct administration of prescribed drops has been reported below 10%.
3. **Saccade, gap-overlap and eye-region fixation metrics** — not defensible at 15–30 Hz on a 6″ screen

---

## Building

```bash
git lfs install          # large binaries are LFS-tracked
git clone https://github.com/deadhearth01/poshan-biomed.git
cd poshan-biomed/android
```

Create `android/local.properties` (gitignored):

```properties
sdk.dir=/path/to/Android/Sdk

poshan.appwrite.endpoint=https://<your-appwrite-host>/v1
poshan.appwrite.projectId=<your-project-id>
poshan.appwrite.databaseId=poshan_db
poshan.appwrite.enabled=true
```

Then:

```bash
./gradlew assemblePreview                                 # what to put on a phone, about 77 MB
./gradlew assembleDebug                                   # for development; much slower to use
./gradlew :app:testDebugUnitTest :shared:jvmTest          # about 150 tests, under two minutes
./gradlew -Pposhan.ios=true :shared:compileKotlinIosArm64 # the shared part, for iPhone
```

### Configuration precedence

```
-P command line  →  environment variable  →  local.properties / secrets.properties  →  default
```

Environment variables uppercase the key and replace dots: `poshan.appwrite.projectId` → `POSHAN_APPWRITE_PROJECTID`. **No committed file carries a backend**, so CI configures a build without writing one and a fork points at its own Appwrite with nothing to edit.

Requires JDK 17, `compileSdk` 36, `minSdk` 24.

---

## Repository layout

```
android/shared/   Kotlin Multiplatform, 8,000 lines with no Android in them: records, question
                  banks, scoring, WHO growth tables, nutrition, vaccines, vitamin D, skin reading,
                  report, words, and the gaze engine. Also compiles for iPhone
android/app/      The Android app: pages, camera, storage, optional backup, reminders, PDF
  src/main/assets/words/   Hindi and Telugu, two tables that open in a spreadsheet
docs/             Architecture, module design, grey-card method, vitamin D model
design/           Artwork prompt files for every illustrated question set
appwrite/         Backend schema provisioning
growth-charts/    WHO reference data
tools/            Build, release and gaze validation scripts
```

Deeper detail lives in [`docs/`](docs/) — in particular [`04-module2-stimulus-design.md`](docs/04-module2-stimulus-design.md) for why stimulus matching decides whether the measurement means anything, [`05-grey-card.md`](docs/05-grey-card.md) for the colour correction in plain language, and [`06-vitamin-d-module.md`](docs/06-vitamin-d-module.md) for the risk model and its stated assumptions.

---

## Licence

Not yet specified.
