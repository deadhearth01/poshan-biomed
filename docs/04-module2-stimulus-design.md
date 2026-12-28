# Module 2 — what the child is shown

Every scene of the watching game: what it is, what it measures, and what may not be changed
without spoiling the measurement. How the looking is measured is in
[03](03-module2-attention-gaze.md).

Everything is **animated and drawn by the app itself** (`ui/stimulus`), with sound made for it
(`tools/make_sounds.py`). It replaces the still pictures the first version showed. Nothing is
downloaded, no video files are shipped, and each scene is an exact function of time, which is why
the app knows what was on the screen in every camera picture and can play a session back.

---

## 1. Are cartoons good enough?

Most studies filmed real people. A short **cartoon** has been used too: autistic children's eyes
went different ways from their peers' while watching it, most of all **when characters interacted**,
and the look of the scenes did not explain it ([Kojovic 2024](https://doi.org/10.7554/eLife.85623)).
Across 35 studies of infants, moving pictures and what the characters attend to together worked best
([Hou 2024](https://doi.org/10.1016/j.cpr.2024.102466)). Toys moving on their own did not tell groups
apart; someone turning to the child did ([Wang 2018](https://doi.org/10.1186/s13229-018-0211-y)).

So the people here move, look at each other, at the child and at things, and take turns. **These
particular cartoons have not been tested against film.** If filmed scenes are made one day,
`design/MODULE2_VIDEO_MANIFEST.md` has the shot list, and sections 3 and 4 still apply.

## 2. The scenes

| Scene | What the child sees and hears | What it is for | How often |
|---|---|---|---|
| **Point** | A beach ball, pinwheel, sun, flower, rings or star springs up, spins, and closes on one small dot. Its own chime | Learning how this child's eyes look at a known place | 7 places, 2.2 s |
| **Glide** | A butterfly crosses three times at a steady speed | Dozens of known places, and how well the eyes follow | 9 s |
| **Getter** | One of the six in the middle | Calling the child back. Ends once they have looked for half a second | Before each trial |
| **Choice, one child** | A child playing with a ball on one side, patterns on the other | Children or patterns? | 2–3, 10 s |
| **Choice, together** | Two children playing together, and livelier patterns | The same, with people interacting. Both kinds together find more than either ([Moore 2018](https://doi.org/10.1186/s13229-018-0202-z)) | 2–3, 10 s |
| **Talk** | Two friends take turns to speak, in sounds that are no language | Do the eyes go to whoever is talking? | 6 turns of 3 s |
| **Cue** | A grown friend looks at the child, then turns to one of two toys. The toy comes alive only after scoring has ended | Following another's look | 4 |
| **Shift** | Something moves in the middle, then something new appears at one edge | Moving on | 2–4 |
| **Name call** | A quiet meadow, **no sound**. The adult behind is prompted by small print | Turning when called | 3, from 12 months |
| **Dance** | Three friends dance | Rest, and the face watching people | 6 s |
| **Bubbles** | Bubbles rise and pop under a finger | Hand and eye | 25 s, from 16 months |
| **Butterfly** | It waits at the edge until touched, then flies | Following with a finger | 4 crossings of 9 s, from 24 months |

Sides are shuffled and always balanced, so a child who favours one side cannot seem to prefer what
is on it. If one side is watched whatever is on it, no preference is reported.

**Six getters and not one**: a repeat stops working, and alternating keeps infants willing. They all end
on one small high-contrast dot, which gave the most exact looks
([Schlegelmilch & Wertz 2019](https://doi.org/10.1111/infa.12294)).

**The talkers use no words** so that no language is favoured. The same applies to every sound.

---

## 3. Matching — the rule that makes the number mean anything

Both halves of a choice must differ in **one** thing: whether there are people in it.

| Matched | Why it matters if it is not |
|---|---|
| **Brightness** | A brighter half draws the eye whatever is on it |
| **Colour** | Strong colour does the same |
| **Movement** | The busier half wins for every child |
| **Background** | One colour behind both |
| **Start** | Whatever moves first is looked at first |

The patterns are made from the same colours as the children beside them, the same ball crosses both,
and they move to the same beat.

`StageTest` draws both halves over a whole trial and measures them. It fails the build if brightness
differs by more than 3%, colour by more than 10% or movement by more than 10%:

| | Brightness | Colour | Movement |
|---|---|---|---|
| One child | 1.027 | 0.911 | 1.006 |
| Together | 1.018 | 0.925 | 1.024 |

(patterns ÷ children; 1 is equal)

What it cannot measure is **fine detail**: faces have more of it than petals. That difference is part of
what makes a face a face.

## 4. If you change a drawing

- Run `./gradlew :app:testDebugUnitTest --tests '*StageTest*'`. A choice that is no longer matched fails.
- With `POSHAN_SHOTS=/some/folder` set, the same test writes pictures of every scene to look at.
- Keep times and places in `Scene.kt`. Drawing, sound and scoring all read them from there, so that what
  is shown and what is scored cannot drift apart.
- Never add a sound to the name call, and never let the toy in a cue move before `REWARD_AT_MS`.

---

## 5. Can we use CoComelon (or similar)?

Asked directly, so answered directly.

### As the measured stimulus: no

Not "suboptimal" — structurally broken, for six separate reasons:

1. **It is a single full-screen stream.** There is no second simultaneous option, so
   the share of time on children has no denominator. The primary output is undefined, not merely
   degraded.

2. **Ceiling effect — this is the fatal one.** Content of that kind is engineered to maximise
   attention in *every* child; that is its commercial purpose. The paradigm works *because*
   typical children prefer the social side while a minority strongly prefer geometric — that
   between-child variance **is** the signal. Show something every child stares at and the
   variance collapses to zero. You would get excellent-looking 95% engagement numbers that
   discriminate nobody from anybody.

3. **Content mixes constantly.** Social and non-social alternate second by second, so no half
   of the frame can be labelled at any given timestamp.

4. **Rapid cuts and music drive the wrong attention system.** ~1–2 second cuts plus a musical
   score recruit *exogenous* (bottom-up, stimulus-driven) attention. The social preference
   being measured is *endogenous*. The first swamps the second.

5. **Audio confounds the name-call probe**, which needs a quiet window to detect a turn to
   the child's own name.

6. **Copyright.** It cannot be shipped in the APK.

### But the underlying instinct is correct

"Children actually watch it" is a real and important point, not a naive one. A child who
will not look at the screen gives "not enough was seen", which is worth nothing to anybody. **Appeal is a prerequisite for the measurement, not a competing
concern.**

So the resolution is not "use boring stimuli". It is:

### Where high-appeal content legitimately belongs

A choice is shown for ten seconds, four to eight times: 40 to 80 seconds inside a session of about four
minutes. The rest is there to learn the eyes, to call the child back, or for fun, and there the only goal is
keeping the child engaged and facing the phone.

| Slot | Measured? | Appeal rules |
|---|---|---|
| Warm-up, before trial 1 | No | **Free.** Use the most engaging content available |
| Attention-getter between trials | Quality gate only | Bold, loud, fun — it exists to pull fixation back |
| **Choice (10 s)** | **Yes** | **Matched pair, strictly.** No exceptions |
| Re-engagement after a lost trial | No | **Free** |
| Name-call window | Yes | Quiet, low-motion neutral scene |
| Gaze-follow cue | Yes | Face must be the salient thing |

This gets what you want — a child who is enjoying the session and looking at the phone —
without touching the seconds that carry the result.

### And make the matched pairs genuinely appealing

Matching constrains the *relationship* between the two halves. It says nothing about how
lively either half is, as long as they are lively in the same measure. A matched pair can be:

- bright, saturated, high-contrast
- continuously moving
- children laughing and dancing on the social side
- a vivid rotating kaleidoscope on the geometric side

What it cannot be is **lopsided**. Both halves bright, or both halves calm — never one of
each.

---
