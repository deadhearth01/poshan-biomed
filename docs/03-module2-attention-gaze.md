# Module 2 — the watching game: gaze, attention and the face

What the phone measures while a child watches short cartoons and plays two finger games, how,
how well, and what it is taken to mean. What the child is shown is in
[04](04-module2-stimulus-design.md). How the accuracy was measured is in
[tools/gaze-validation](../tools/gaze-validation/README.md).

The paper details below come from PubMed and PubMed Central; every one links to its DOI.

---

## 1. In one minute

- **Where the eyes point** is worked out from the place of each iris between the corners of its
  eye, the eyelids and the direction of the head, then adjusted to the child during the first
  half minute. On photographs of 15 adults the average sideways error is **2.3° after 9 looks and
  2.1° after 25**; the halves of the screen are about 20° apart. **It has not been measured on
  children or on a phone.**
- **What the face does** is measured all the way through: facing the screen, blinking, head
  movement, smiling, raised brows and open mouth, for people and for things separately.
- **Two finger games** follow for older children: popping bubbles, and keeping a finger on a
  butterfly, the task that worked best in Delhi homes.
- **The session follows the child.** Trials start when the child looks, spoiled ones are shown
  again, and a worrying answer is asked again before it counts.
- **The result is modest.** One thing standing out asks for a repeat. Two together, or the same
  one twice running, ask for a developmental check. It never names a condition or gives a
  probability. When too little was seen it says exactly that.
- **Everything runs on the phone, offline.** No picture is stored or sent.

## 2. Where it lives

The measuring and deciding is plain Kotlin with no Android in it, in the multiplatform module
`android/shared` (`com.teamposhan.biomed.gaze`), so it can be tested with thousands of simulated
sessions and reused on another platform.

| File | What it does |
|---|---|
| `EyeFeatures`, `IrisEdge`, `FaceShape` | What one picture says about the eyes |
| `EyeGeometry` | The starting rule, from the anatomy of a child's eye at each age |
| `GazeModel` | Adjusting it to one child, and judging how far to trust it |
| `Scene` | What is shown, its timing, and `SessionDirector`, which decides what comes next |
| `Analysis` | From frames to findings |
| `FaceAnalysis` | Facing, blinks, head movement, expression |
| `Touch` | The butterfly's flight and how well it was followed |
| `Reading` | What the findings are taken to mean |
| `LiveGaze` | The live ring in the advanced view |

In the app: `domain/attention/GazeCamera` (camera and face model), `UprightPicture` (turning),
`GazeOutcome` and `GazeSummary` (the stored record and its words), `ui/screens/gaze` (screens),
`ui/stimulus` (drawing and sound).

## 3. From picture to place on the screen

1. **Picture.** 1280×960, or 640×480 on phones that cannot keep 15 pictures a second at the
   larger size. Each is stamped with its moment of exposure on the clock the animations use.
2. **Face.** MediaPipe Face Landmarker, 478 points, on a small copy. If two faces are in view the
   lower one is the child's, and it is then followed by place: when a child turns round to
   their name the adult's face may be the only one left, and scoring that would read as "did
   not turn".
3. **Iris.** The face model gives a centre. A second one is found in the full picture from the
   ring where dark iris meets white, on the left and right only because the lids hide the top and
   bottom (the idea of Daugman's operator). They are averaged.
4. **Eye.** The corners of the eye are averaged with where they must be, judging by some ninety
   points of the face that expressions do not move.
5. **Features.** Iris along and across the eye, upper lid, opening, head turned and nodded.
6. **Direction.** A straight-line rule whose weights come from the geometry of an eye of the
   child's age. Nothing is learned from anybody's photographs, so no dataset's licence or bias
   comes with it.
7. **This child.** The first pictures appear at known places. From where the eyes were at those
   moments the weights are adjusted, held to what anatomy allows (a Bayesian fit). Looks far from
   what the others say are dropped, because children glance away.
8. **How sure.** Tested on places the fit had not been shown. *Clear*: within 3.5°. *Left from
   right only*: within 5°. Otherwise no gaze result at all. The eyes must also have gone with the
   targets with a correlation of 0.6; in simulation attentive children reach 0.92 and children who
   ignore the targets stay under 0.60, 99 times in 100 each.
9. **Place on the screen**, from the distance (size of the face, with the eye spacing for the age),
   the true size of the screen, and where the camera is in it.
10. **Steadying.** The middle of five frames. Slow drift is taken out using the attention-getters,
    which are alone on the screen at a known place.

## 4. What is measured, and why

| Measure | How it is scored | Evidence |
|---|---|---|
| **Children or patterns** | Share of looking time on the children, over 4 to 8 trials of 10 s, sides balanced | Over 69% on patterns: specificity 98%, sensitivity 21%, in 334 toddlers ([Pierce 2016](https://doi.org/10.1016/j.biopsych.2015.03.032), cut-off from [Pierce 2011](https://doi.org/10.1001/archgenpsychiatry.2010.113)). With livelier social scenes as well, 35% and 94% ([Moore 2018](https://doi.org/10.1186/s13229-018-0202-z)). In Delhi homes with health workers: 59% on social videos in typical children, 52% autism, 53% intellectual disability ([Dubey 2024](https://doi.org/10.1177/13623613231182801)) |
| **Who is talking** | Share of looking on whoever has the turn | Toddlers with autism co-ordinated their gaze less with speech; area under the curve 0.90 for all gaze measures together, 993 toddlers ([Chang 2021](https://doi.org/10.1001/jamapediatrics.2021.0530)) |
| **Following a look** | First look after a friend turns to one of two toys | Referential trials are part of Gazefinder: 0.82 and 0.70 in 2–4 year olds ([Hudry 2025](https://doi.org/10.1186/s13229-025-00670-4)) |
| **Turning when called** | A clear turn of the head within five seconds, called from behind | 910 toddlers: 78% of those with autism and **43% of typical ones** answered fewer than two of three ([Perochon 2021](https://doi.org/10.1111/jcpp.13381)) |
| **Facing the screen** | Head within 25° with eyes open; people against things | 474 toddlers. 394 of 416 typical and 20 of 43 autistic ones faced it over 80% of the time. Typical toddlers faced people more than things ([Krishnappa Babu 2023](https://doi.org/10.1038/s41598-023-34293-7)) |
| **Blinks** | Eyes shut under half a second, per minute of facing the screen | Same study: typical toddlers blinked less while watching people; autistic toddlers did not |
| **Head movement** | Eye gaps per second while facing the screen | Higher in autism, 457 toddlers ([Krishnappa Babu 2022](https://doi.org/10.1111/jcpp.13681)) |
| **Smiling, raised brows, open mouth** | Against the child's own usual face | Non-autistic toddlers showed raised brows and open mouths more, autistic ones neutral faces ([Carpenter 2021](https://doi.org/10.1002/aur.2391)) |
| **Something new** | Whether and when the eyes go to it | Recorded only |
| **Moving target** | How closely the eyes go with it | Recorded only, and used to calibrate |
| **Bubbles** (from 16 months) | Pops, distance from the middle | Lower rate and accuracy in autism ([Perochon 2023](https://doi.org/10.1038/s41746-023-00762-6)); in Delhi 45 against 89 px sideways |
| **Butterfly** (from 24 months) | Root mean square distance from finger to butterfly | **The best single task in Delhi**: 204 px typical, 405 intellectual disability, 591 autism ([Dubey 2024](https://doi.org/10.1177/13623613231182801)). Those are tablet pixels, so on a phone it is recorded and not judged |

### Measures left out, and why

| Not measured | Why |
|---|---|
| Eyes against mouth | On a phone they are 2–4° apart, which is the size of the error |
| **Pupil size** | In ordinary light melanin makes a brown iris as dark as the pupil. A phone needs a far-red filter over the lens to see the edge ([Barry & Wang 2023](https://doi.org/10.1038/s41598-023-40796-0)). Pupil *movement* is measured: its centre is the iris centre |
| Speed of quick eye movements | 30 pictures a second is several times too slow |
| Entropy of head and face movement | In the studies it did no better than the plain rate, and it needs a population to be read against |
| A probability | The published ones come from models trained on hundreds of diagnosed children. No such data exists for this app |

## 5. How the session follows the child

- A trial starts only once the child has looked at the screen for half a second.
- A trial that cannot be scored is shown again, up to four times in all: because the face was out
  of view, or because the child was looking elsewhere at the moment that mattered.
- Six attention-getters. After each has been used once, whichever brought this child back fastest
  is used most, but never one of the last two.
- Calibration is repeated if it is not good, and once more half-way. Everything seen before is
  scored with the better one.
- **Before anything counts against the child it is asked again**: two more choices when patterns
  took over 55%, two more looks to follow when at most one of four was followed, a fourth call when
  none of three was answered.
- If the face is out of view for more than three seconds the adult is told, in small print at
  the bottom.

About four minutes for a two-year-old, and 40 seconds more when something is asked again.

## 6. What it is taken to mean

`Reading.kt`, in full:

| Stands out when | |
|---|---|
| Patterns took over 69% of the looking time | |
| Less than half of the looking went to whoever was talking | A coin toss is half |
| At most one look in three was followed | |
| **No** call was answered out of three or more | One or two missed is ordinary |
| Faced people under 80% of the time, and over 25 points less than things | Only for a child who faced things at least 70% of the time; in simulation, restless children reach this by chance about once in fifty |

| Outcome | When |
|---|---|
| Nothing to follow up | Nothing stood out |
| One thing to watch | One did: repeat at the next visit |
| Ask for a check | Two did, or the same one as last time |
| Not enough was seen | Fewer than two of the measures besides facing could be taken |
| Saved for next time | Under 12 or over 48 months, where no study gives a guide |

**These combinations have not been validated.** Each line rests on a published group difference;
putting them together this way does not. Simulated ordinary children are never sent for a check
(20 of 20), which shows that the rules are consistent, not that they are right about real children.

## 7. The advanced view

Off unless switched on, before the game or during it (hold the eye in the top left corner). It
shows the face mesh, each eye enlarged with its iris marked, traces of pupils and head with blinks,
which way the head points, a ring on the picture where the child is looking, and the numbers:
pictures a second and milliseconds each, share with clear eyes, distance, head angles, light,
calibration.

It moves and shows a face, and children look at such things. So a session with it open is saved
as a tracking check and not judged. The replay on the result page shows the same signals
afterwards, at no cost.

## 8. Setting up

Uneven light on the face and movement of the head spoiled every infant looking algorithm tested,
and over-bright faces and distance some of them ([Hagihara 2026](https://doi.org/10.3758/s13428-026-03040-x)).
The set-up screen checks for face, distance (24–55 cm), light (dark, too bright, from behind,
from one side), direction and clear eyes, and starts by itself once all have held for two seconds.
It advises and never blocks.

In that comparison the best algorithm agreed with trained people on 78% of pictures for left,
right or away. Expect no better from this one on babies until it has been measured.

## 9. Ethics and claims

1. **Never a diagnosis, a probability or the name of a condition** in anything a parent sees.
2. **"Not enough was seen" is a result of its own.** In home studies with toddlers 42% of sessions
   were lost ([Steffan 2024](https://doi.org/10.1111/infa.12564)). Calling those fine would be the
   greatest harm this module could do.
3. **It misses most autistic children.** The strongest single line finds about one in five.
   "Nothing to follow up" never outweighs a parent's worry or the questions.
4. **Settle where a child is sent before sending them.** A worry with nowhere to go is a harm.
5. **Check by sex, language and district** once there is data. No phone test of this kind has been
   validated across India.

## 10. What still has to be done by people

1. **Run it on real phones**, a cheap one among them: pictures a second, heat, sound in time.
2. **Run it with children** whose parents agree, with someone noting by hand which side they look
   at, and compare. Ten children would show whether left and right are right.
3. **Collect ordinary Indian children's results by age**, so that what is recorded now can one day
   be judged.
4. **Have the wording of the outcomes read** by a developmental paediatrician and by parents.

## 11. References in the problem statement

- Nyström et al. 2025, *Automated infant eye tracking: a systematic historical review*,
  [10.1111/infa.70031](https://doi.org/10.1111/infa.70031): 
  methods differ too much from study to study to be pooled, a reason for modest claims.
- `nature.com/articles/d42473-023-00396-y` and arXiv 2408.11877 could not be opened from the
  machine this was written on, and nothing here relies on them.
- An earlier version of this document said that PubMed records 40438470, 38550425 and 27011784 did
  not exist. They do.
