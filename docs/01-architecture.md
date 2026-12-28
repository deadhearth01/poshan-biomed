# 01 — Architecture

Poshan is a native Android app in Kotlin with Jetpack Compose and Material 3 Expressive. It
screens children up to five years for development, growth and nutrition, attention, low
vitamin D and missing vaccines.

It is **offline-first**: every page works without a network, the phone's own files are the
record, and the copy on a server is optional and off until someone turns it on.

## 1. Two modules

| Module | What | Rule |
|---|---|---|
| `android/shared` | Everything the app knows and decides: records, question banks, scoring, WHO growth tables, nutrition, vaccines, vitamin D, the skin reading, the report, the words, the watching game's gaze engine | Kotlin **Multiplatform**. No Android, no Java. Compiles for Android, the JVM and iPhone |
| `android/app` | Pages, camera, storage, backup, reminders, PDF, reading aloud | Android |

`./gradlew -Pposhan.ios=true :shared:compileKotlinIosArm64` compiles the shared part for
iPhone, also on Linux; it is off by default because it downloads a 200 MB compiler. An iPhone
app would add its own pages (SwiftUI or Compose), camera and storage on top. Two small files
answer the only platform questions, the local clock and the names of months:
`shared/src/javaMain` and `shared/src/iosMain`.

```
android/shared/src/commonMain/kotlin/com/teamposhan/biomed
├── data/model/Models.kt     every record that is kept
├── domain/age               age in months, corrected for early birth
├── domain/milestones        123 questions by age band; red flags
├── domain/scoring           late, some concern, on track; the skills score (DQ)
├── domain/growth            WHO tables, z-scores, what they mean, arm cut-offs, input checks
├── domain/nutrition         feeding and household questions; status with the measurements
├── domain/markers           what the family has noticed (module 2)
├── domain/immunization      India's schedule, with doses that can no longer be given
├── domain/risk              vitamin D module and risk; all parts together
├── domain/skin              colour correction, skin filter, skin tone, when a reading locks
├── domain/report            the report, once, for page, PDF, message and table file
├── gaze                     the watching game: scenes, eye geometry, gaze model, analysis
└── text                     words in every language, numbers, days

android/app/src/main/java/com/teamposhan/biomed
├── PoshanApplication, MainActivity
├── data/local               JsonFileStore, PrefsStore, PoshanContainer
├── data/repo                PoshanRepository: the only writer of records
├── data/remote, data/sync   optional backup (07-data-and-sync)
├── data/reminder            vaccine reminders, without a network
├── domain/                  what needs Android: camera, bitmaps, location, PDF
├── locale                   language choice; loads assets/words
└── ui/                      one ViewModel, PoshanApp (navigation), components, screens
```

There is no dependency-injection framework. `PoshanContainer` is made once in
`PoshanApplication` and handed down.

## 2. State

**Records** are three JSON files in the app's private folder: `children.json`,
`sessions.json`, `profiles.json`.

* A change is written in the background at once, and flushed when the app leaves the
  foreground. Writing goes to a temporary file, is forced to disk and then renamed; the
  previous file is kept as `.bak` and is read if the newest one cannot be.
* A file nobody can read is set aside as `.unreadable` before anything is saved over it.
* New fields need a default value: that is the whole migration strategy.
  `ignoreUnknownKeys` covers fields that went away.
* Android's own cloud backup leaves the records out, because the consent page promises that
  they stay on the phone. A direct move to a new phone takes them along.

**Settings** (`PrefsStore`, a Preferences DataStore): language, consent, onboarded, role,
active child, and whether backup is allowed.

**`AppViewModel`** is the only ViewModel. `session` is the open visit; every answer goes
through `persist()`, so there is nothing to lose when the app is closed half-way. Opening a
part of the visit continues the child's unfinished visit of today or starts one. Scores are
worked out after every answer, not only at the end.

## 3. Pages

Routes are in `ui/navigation/Routes.kt`, the graph in `ui/PoshanApp.kt`. Every page is made by
one helper, `Page(nav, title, …)`, which gives it the same top bar, back arrow and edges.

* **Setting up**: language → guide → mobile number (optional) → consent, with the choice of
  backup → permissions → who are you → your details.
* **Tabs**: Home and Report. Both keep the bottom bar. Children is reached from the
  child's initial on Home.
* **Module 1**: what to check → each kind of skill (questions one per page, answers always on
  the screen) → your answers (tap one to correct just that one) → feeding → weight and
  height → check and finish → result.
* **Module 2**: watching game (setting up, cartoons, finger games, result) and what the family
  has noticed.
* **Module 3**: drops, skin tone, signs, a few more questions.
* **Also**: vaccines, growth charts, history of a child, profile, how Poshan calculates.

`AppTourTest` opens all of them, in three languages, in the dark and in landscape.

## 4. A visit

1. `startSession(child)` opens or continues an `AssessmentSession`, with the child's age on
   that day.
2. Answers, measurements, the game and vaccines are added in any order.
3. `Scoring.evaluate` gives each kind of skill a status; `CompositeRiskEngine.compute` puts
   all parts together into a band, *on track* to *priority*, with reasons and what to ask for.
4. `ReportBuilder.report` turns the visit into one `Report`. The page, the PDF, the message and
   the table file are all drawn from it, so they cannot disagree.

Records keep **English** phrases (reasons, referrals, factors); they are translated when shown.

## 5. Words

English stays in the code and is the key: `tr("{0} of {1} answered", done, total)`. Hindi and
Telugu are two tables, `app/src/main/assets/words/hi.tsv` and `te.tsv`, English in the first
column and the translation in the second. **They open in any spreadsheet and can be corrected
there**; the English column and the `{0}` places have to stay as they are. A few older labels
are ordinary Android strings in `res/values*`.

`WordsTest` fails when a phrase in the code or a question has no translation. The page "How
Poshan calculates" and the working of the skin reading are in English on purpose, and say so.

The translations were not written by a native speaker or health worker. They need one to read
them before families do.

## 6. Permissions

`CAMERA` (watching game, skin reading), `POST_NOTIFICATIONS` (vaccine reminders), location
(optional: the village and the height of the sun), `INTERNET` and `ACCESS_NETWORK_STATE`
(optional backup, place names), `VIBRATE`. Each is asked for with a reason, and every part of
the app that does not need it works without.

## 7. Known gaps

1. **Not validated.** The bands that put several signs together are reasoned from published
   work, not tested on children. The app screens; it does not diagnose.
2. **Severe acute malnutrition** gives *review*, not *priority*, in the overall result, though
   the report says to go today. Raising it is a clinical decision that is still open.
3. **The skills score uses the corrected age** for children born early, up to two years.
4. **Restoring** a lost phone from the server copy is not built. The copy holds the whole
   record (`record_json`), but each phone signs in anonymously, so only the Poshan team can
   look it up.
5. **The mobile number is not checked.** It is kept with the profile; there is no login.
6. `SessionStatus.SYNCED` and `LocationHelper.setMapsApiKey` are not used.
7. Ages above 60 months are treated as the last age band; the WHO tables end there too.
8. `ResultScreen` (the first result page), `AssessmentTimeline`, `ModuleTile`, the sunlight
   card and the first module 2 guide are in the code but no longer shown.
