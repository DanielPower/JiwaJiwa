# app/AGENTS.md

The Android app: Kotlin, Jetpack Compose, minSdk 26, target/compile SDK 36.
It can't be built in cloud agent containers (Google's Maven hosts are
blocked there), so CI is the build check. Keep logic in `core` where you can.

## Structure

| Path | What's in it |
| --- | --- |
| `MainActivity.kt` | Entry point; theme and the screen switch. |
| `ui/AppViewModel.kt` | The single view model. Navigation is a `Screen` sealed interface held in state, not a nav library. Screens call it for everything; it hands kana practice and the reader to the two classes below, which share its `launchIo`, `repo` and screen through `FlowHost`. |
| `ui/KanaPractice.kt` | Kana practice: a sitting and a warm-up's row, and the kana's sounds. |
| `ui/ReaderFlow.kt` | The reader's flow: opening a chapter or grammar page (kana and lessons first), reopening it after Android stopped the app, the place it's at, finishing it and its end page, "I forgot this" and "I know this", and reading aloud. |
| `ui/ScreenState.kt` | The state types the view model holds and the screens read: `Screen` and its members, `ReviewCard`, `ReviewCounts`, `StatusFilter`, `DictionaryRow`, `KanaStep`, `KanaChart`, `LimitPrompt`, `ReadImpact`, `NextStep`, `Reopen`, `SetupPage`, `ImportStep`. |
| `ui/*Screen.kt`, `ui/Screens.kt` | Compose screens: home, review, done, dictionary and word page, settings, setup, stats, Renshuu import. |
| `ui/ReadTab.kt` | The Read tab (`StoriesScreen`): its rows, the library, the path bar, the pace meter and nudge. |
| `ui/SeriesScreen.kt` | A story's page: header, cast and chapter rows. |
| `ui/LockSheet.kt` | The lock sheet, the new-words limit sheet and their folds. The words for locks live in core `LockText`. |
| `ui/StoryReader.kt` | The reader screen (`StoryReaderScreen`): pager and pane layout, the reading-aloud bar and its menu, horizontal text. |
| `ui/StoryWords.kt` | The pager, a word drawn with its ruby and tint, the reader's settings menu and the layout numbers they share. |
| `ui/ReaderPane.kt` | The word pane's cards: word, particle, grammar, sentence and note. |
| `ui/LessonPage.kt` | A grammar topic's page. |
| `ui/ArtTile.kt` | Chapter thumbnails and story covers (#2187): `ArtTile`, the one image card, left out with no file (`artShipped`); `AssetArt`, which reads them from assets `art/`; `LocalArt`; `artShown()`, false at large text. |
| `ui/StoryEnd.kt` | The end page of a chapter and what it did for your words. |
| `ui/Washi.kt`, `ui/Theme.kt` | The Washi design system (see below). |
| `ui/KanjiScreen.kt` | The kanji page, stroke order drawn from KanjiVG paths, and the kanji links used on word pages and cards. |
| `ui/VerticalStory.kt` | Custom vertical (tategaki) layout; Compose has no vertical writing mode. Line breaking lives in core `VerticalText`. |
| `data/Repository.kt` | Everything the UI asks for, and the only class it talks to. Owns settings, sessions, undo, stats and Home; hands the path's functions through to `StoryPathStore`, reading a chapter through to `ChapterReader`, kana through to `KanaStore`, the reading level through to `LevelFill` and backup and reset through to `Backup`. |
| `data/StoryPathStore.kt` | The story path (#664): `storyPath`, each chapter's gap and lock (`lockInfo`), the grammar list, added chapters, branches and the library's door, the saved chapters and their first sync, and `onePath`'s per-thread cache. Owned by `Repository`, sharing its `ProgressStore`, catalog and dictionary. |
| `data/ChapterReader.kt` | Reading a chapter or grammar page (#664): `readStory` with its paragraphs, speakers, notes and kana notes, a lesson's lead line and "From your stories", each line's clip, the chapters' text (`stories/text/`, `stories/read/`), a list's first lines (`firstLines`), the readings a chapter meets, and the reader's saved place. Owned by `Repository`, sharing its `ProgressStore`, catalog, dictionary and `StoryPathStore`. |
| `data/KanaStore.kt` | Kana (#664): which kana you read already (`kanaKnown`), their progress (`kanaState`, `saveKana`) and clear day (`verticalAllowed`, `verticalNew`), practice sittings (`kanaSession`), a warm-up's row (`warmUpKana`), a new set's examples (`kanaExamples`), clips (`kanaClip`), the Review tab's counts (`kanaCounts`) and your sitting pace (`sittingPace`). Owned by `Repository`, sharing its `ProgressStore`, catalog and `ChapterReader`. |
| `data/LevelFill.kt` | The reading level (#664): `readLevel`, `setReadLevel` and its fill (words started as known, the level's grammar met), and the catch-up after an update (`catchUpReadLevel`, `catchUpLevelGrammar`, `fillKey`). Owned by `Repository`, sharing its `ProgressStore`, catalog, dictionary and `StoryPathStore`. |
| `data/Backup.kt` | Backup and reset (#664): `exportBackup`, `lastBackup`, `importBackup` with its checks, `resetAll`, and `settled`, which holds the reminder's receivers off while the progress database is swapped. Owned by `Repository`, sharing its `ProgressStore`, word graph and `StoryPathStore`. |
| `data/ReaderModels.kt` | The types `Repository` returns for reading: `StoryReading`, `StoryLine`, `ReaderPlace`, reader style and speech settings, word and kanji pages. |
| `data/HomeModels.kt` | The types for Home, Review and Stats: `Summary`, `Dashboard`, `Stats`, `LevelStats`, `ReadAgain`, `RecentItem`, `GrammarRow`. |
| `data/KanaModels.kt` | `KanaExample` and `KanaNotesSave`. |
| `data/StudyModels.kt` | `Undo`, `Reminder` and `BackupException`. |
| `data/SavedKeys.kt` | Every key in the progress DB's `kv` table. |
| `data/GrammarGate.kt` | The gate on N4 grammar: reading stories/common.json (the 522 most common N5 words), counting the ones started (`StoryPathStore.gateCount`), and counting them only while a gated topic waits. |
| `data/ProgressStore.kt` | The user's SQLite DB (`progress.db`): cards, word progress, review log, a `kv` settings table, stories. |
| `data/Dictionary.kt` | The read-only dictionary DB, copied from assets on install and when the bundled `dictionary.version` changes. |
| `data/RenshuuClient.kt` | Renshuu API client (`/list/all/vocab`, 50 per page). |
| `audio/StoryVoice.kt` | Reads a story a line at a time: each line's recording (assets `audio/`, core `Recordings`) with ExoPlayer, or where it has none, the phone's text-to-speech in the speaker's voice (core `Voices`). The lines are core `Narration`. |
| `reminder/DailyReminder.kt` | Inexact daily alarm and notification. |

## Storage

- Plain `SQLiteOpenHelper`, not Room (avoids KSP and prepackaged-DB schema
  validation). Settings live in the progress DB's `kv` table, not DataStore,
  so a backup carries them. Every key in it is a constant in
  `data/SavedKeys.kt`; add new ones there, never as a string at the call
  site (`SavedKeysTest` pins each string and fails on a literal).
- `ProgressStore.VERSION` is 16 (11 dropped old settings, 12 added the
  `kana` and `kana_log` tables, 13 cleared more old settings, 14 added
  `reading_met`, 15 `fill_status`, 16 the recognition card's nullable
  `met_spelling`, `met_sense` and `met_gloss`, #1035). The `story`
  table's `read_ms` is no longer written but stays, since Android 8's SQLite
  can't drop a column. Schema changes need an `onUpgrade` step, and
  backups from older versions must still restore (they're upgraded when
  reopened). A backup from a newer version is refused.
- SharedPreferences hold only what must not go in a backup or must load
  before the DB: `display` (theme, read on
  the first frame) and `dictionary` (asset copy bookkeeping).
- The dictionary DB (`assets/databases/dictionary.db`, about 66 MB, all of
  JMdict) is built by `tools/dictionary` and isn't committed. JLPT words
  have level 1–5 and a `study_order`; others have level 0 and no order.
  `levelLabel` shows them as "Other".
- The APK carries the dictionary as four xz parts (`dictionary.db.N.xz`,
  stored, about 18 MB), not the raw DB (#468). `Dictionary` unpacks them
  side by side to app storage on a fresh install and when
  `dictionary.version` changes. `AppViewModel` starts that on a thread of
  its own at launch (`Repository.prepareDictionary`), so first-run setup,
  which reads its level counts from `dictionary.counts`, never waits; only
  finishing setup can wait on it, on the loading screen.
- Home waits on the stories: `MainActivity` starts `Repository.prepareStories`
  as it's created, which reads `path.json` and `needs.bin` on threads of
  their own, side by side (#980). One Home build (badge, `home`, the path)
  runs inside `onePath`, which keeps the card × progress read (`wordCards`)
  and the review queue (`plan`) for its length, so each is worked out once
  however many parts ask. The path lives in `StoryPathStore`, which keeps
  that one cache a thread (`PathOnce`); `Repository.onePath` and
  `Repository.plan` use the store's, so a onePath nested through either
  shares it (`OnePathTest`). Anything that grows with the stories or with
  progress on that route is a cold start cost; #710 keeps it from growing
  with the stories.
- After an update that changes `dictionary.version`, the old dictionary
  serves Home while the new one unpacks beside it (`dictionary.db.next`),
  then is swapped out (`DictionaryInstall`, #535). Only Home's Recent row
  reads the old one, for the spelling of words you've started; everything
  else (`Repository.dictionary`: the reader, word pages, search, reviews,
  the level catch-up) waits for the new one, since the stories' sense pins
  and word lists are built against it. The new identity is recorded only
  after the swap, so a process killed mid-unpack starts it again.
- Taps' work goes through `AppViewModel.launchIo`: one at a time, in the
  order they came, on an IO thread. Its lock keeps the view model's own
  state to one at a time and is let go on the IO thread, so a tap never
  waits for the main thread to finish drawing something else (#665).
- Progress writes are one at a time whichever thread makes them:
  `ProgressStore.writing` holds the store's writer lock, and every
  `transaction` and `setValues` takes it. A change that reads what it's
  about to write holds it across both (`Repository.answer`,
  `learnGrammar`, the level fill and catch-up). Reads don't take it, and a
  path build takes it only when it has a record to update, so the Read
  tab doesn't wait on the writer lock (SQLite still holds a read back
  while a transaction is open, the words graph's `snapshot` included).
  That's what lets work run beside the taps:
  an update's level catch-up, the reader's place. A restore or reset takes
  `swapping` first, then the writer lock; never the other way round.

## Design: Washi

Warm unbleached paper `#F6ECDA`, brown-black ink `#2A1F17`, seal red
`#B5381C`; dark mode is a tea-brown `#1E1711` with cream text `#F1E5CF` and
red `#E8704F`. Keep every text colour at 4.5:1 or better on its background. No dynamic colour. Zen Kaku Gothic New (sans serif) is the font
for Japanese, headings and UI. The story reader also offers Zen Old Mincho
(serif) and Zen Maru Gothic (rounded) for story text only, in their regular
weight alone (a note's bold 注 is in the gothic); all three are OFL,
with licences in `assets/licenses`. The serif and rounded fonts are cut down
to the stories' characters, Jōyō kanji, kana, ASCII and CJK punctuation
(`tools/fonts/subset.py`, run by hand; core `FontSubsetTest` fails when
something needs more), so never use them for dictionary text or anything a
user types. Zen Kaku Gothic New ships with every character; the same script
only drops its glyph names, which Android never reads (#473). Use the shared components
in `ui/Washi.kt` (`PrimaryButton`, `SealButton`, `SecondaryButton`,
`WashiChip`, `LevelSeal`, bottom nav, line icons) for new screens rather than
stock Material ones. New/learning/review counts are labeled in English
("9 learning", "3 due"), not 新/習/復, which a beginner can't read (issue #82).
A zero count is left out, unless all three are zero (core `CardCount.shown`,
#602).

Large text (#498): screens must hold up at font scale 2.0 and on a 360 dp
phone. Let rows wrap or stack (`ui/TextFit.kt`: `largeText`, `tightRows`,
`wholeWords`), give buttons `heightIn(min = …)` rather than a height, and set
a large line height in em, not sp: Android 14 grows large sp sizes less than
small ones, so an sp line height can end up shorter than its text.
A line with a "·" separator that can wrap goes through `HeldLine` or
`heldDots` (`ui/TextFit.kt`), so no line ever starts with the dot (#1699).

Colour roles (Daniel, 2026-10-21): one job per colour, so a new thing takes
the colour of what it means.

| Colour | Where it comes from | Means |
| --- | --- | --- |
| Vermilion | `primary` | The main action, the selected thing or "this one"; a word you haven't started, new cards and kana; stamps, seals and the streak |
| Indigo | `secondary` | Quieter links and actions; grammar, conjugation included |
| Ochre | `tertiary` | Seen (mastery under 40) or still learning (learning cards, kana to check) |
| Verdigris | `MaterialTheme.washi.verdigris` | Known (40 to 69) or due for review (review cards, Coming up, the Stats forecast) |
| Pine | `MaterialTheme.washi.pine` | Mastered (70 and up), Right, finished |
| Plum | `MaterialTheme.washi.plum` | Notes only (注) |
| Crimson | `error` | Wrong, errors, anything that deletes progress |
| Ink | `onSurface`, `onSurfaceVariant` | Everything that only needs reading: labels, numerals, Cancel, warnings |

In the reader, a tapped word keeps its own colour and the tint marks it,
romaji takes its word's colour, and the line under the word being read
aloud is ink. Review cards have a topper, indigo for Japanese → English
and vermilion for English → Japanese.
Mastery is coloured by stage everywhere (`masteryColor`), the review
card's bar too, with no extra labels or legend. Right and Wrong never
rest on colour alone: they carry ○ and ×, or their names.

## Screen readers

Anything you can tap that isn't a Material button takes `Role.Button`, or
TalkBack doesn't say it's one. `SayButton` takes a label naming what it says
("Say ついに"), seals and ▾ › are hidden, and a line written with an arrow
goes through `saidPlainly` (`ui/SpokenSymbols.kt`), which speaks "a → b" as
"a to b". The kana done page puts its buttons before the chart with
`traversalIndex` (#1153, #1154).

A grammar lesson lays words out one `Text` each, so each paragraph, example
line and forms cell is one stop (`ui/LessonSpeech.kt`, #676): its text, with
a "Look up …" action a word, its Japanese said by the pinned readings
(`WordSpeech.said`), and a line's new words named in its state. New text drawn word by word there needs
`readAsOne` too. A chapter's note is drawn the same way and read a paragraph
at a time (#1150).

What's drawn as many small texts but means one thing is one stop too: setup's
romaji sample, a row of the vowel lesson's chart, a word group's name and
count on the end page, Home's recent kana (one button) (#1574). Where a button
repeats down a list, its label names its row ("I know 日本"), and what a
heading says isn't said again by everything under it ("New today").

The reader's pane says whatever opens in it (a word, a note, a sentence's
English, the menus' names) through one 1dp live region (`paneSpeech`,
`announced`), cleared once heard. Keep it on top of the card: Compose leaves a
fully covered node out of the tree, and TalkBack then says nothing, which
semantics tests can't see.

Romaji makes `WrittenJapanese` a text a kana, so a grammar title (lesson
header, grammar pane, end page) is one stop, `Modifier.readAsTitle`: the
pattern, then its English (#1152).

Where new content takes the place of what was focused (a review card, a setup
page, the finish stamp, a chapter's end page), it takes focus
(`Modifier.takesFocus`, #1151), or TalkBack stays put or lands on Close or Back.
What changes while focus stays put is a polite live region (the word pane, the
page number) or a state on the focused control ("I know this").

Name what only shows a symbol (the − and + steppers, あ at each text size,
1.0×) and hide decoration like the grade buttons' ○ and ×. `WashiChip` is a
radio button; put `selectableGroup()` on a pick-one row, and pass `combines`
for filters you can pick several of.

## UI text

UI text is plain English strings. Design marks such as the 済/読了
seals stay Japanese.

## Tests

`src/test/kotlin`, JUnit 4. Tests that need Android (SQLite, `Context`) use
`@RunWith(RobolectricTestRunner::class)`; Robolectric is pinned to SDK 34 in
`src/test/resources/robolectric.properties`. Robolectric runs offline from
the SDK jars Gradle fetches (`robolectricAndroidAll` in `build.gradle.kts`),
so CI caches them, and local runs get them through Gradle too, with no
separate download to fail on a 429; update them with Robolectric's version or
the sdk.
`ProgressStoreTest` covers the
DB layer including its migrations (3 → 4, 7 → 8, 8 → 9, 9 → 10, 10 → 11, 11 → 12, 12 → 13, 13 → 14, 15 → 16); add a migration test with
any schema change. `RepositoryFixture` builds a `Repository` over a fresh progress DB, a
ten-word dictionary and five small chapters in place of the generated
`stories/` assets (which unit tests don't have), through the constructor's
`asset` reader; `FinishChapterTest`, `StoryPathLocksTest`,
`BackupRestoreTest` and `ReadLevelCatchUpTest` use it. Use it for anything
that changes progress through the repository.
Semantics tests (what TalkBack is given) use `composeRuleWithActivity()`
(`ui/ComposeRule.kt`) and draw with `FontFamily.Default`: unit tests don't
merge the app's resources, as that would need the built dictionary, so leave
`isIncludeAndroidResources` off. A screen that draws in `Gothic` itself goes
inside `WithDefaultFonts`. `WordSpeechTest` is an example.
`ScreenSemanticsTest` is the per-screen smoke test (#739): it drives the
real `AppViewModel` over `RepositoryFixture` and checks each main screen has
no unlabelled tappable node, a story word is one stop, and choices carry a
selected or on/off state. Add a screen there when you add one; a case that
finds a known bug is `@Ignore`d with its issue until the fix un-ignores it.
Run with `./gradlew :app:testDebugUnitTest` (CI only in
cloud containers).

## Debug builds

The debug build type has app id `com.crispyumbrella.jiwajiwa.debug`, so a PR's APK
installs next to the real app without touching its progress. Its name is "Jiwa Jiwa
Debug" (`app/src/debug/res/values/strings.xml`) so the two can be told apart.

## Baseline profile

`src/main/generated/baselineProfiles/baseline-prof.txt` lists the classes
and methods a learner's day runs, so Android compiles them ahead of time
on install (Play ships it with the app; `profileinstaller` covers
sideloads). It's committed because it's the profile's source: builds
read it, they don't write it.

It's written by `:baselineprofile`'s `BaselineProfileGenerator`, a
journey through the release app: cold start, setup on the first run,
the Read tab, the next chapter on the path (paged through, a word tapped,
finished), then a few review cards. It finds things by their text, so a
PR that changes any of these labels changes `BaselineProfileGenerator.kt`
with it:

- Setup: "Welcome", "Both", "Next", "Start".
- Tabs: "Read", "Review".
- Read tab: the "Next on your path" section label (a fresh install has
  no "Your path" bar, #605) and a story card's "Ch. 8 · 3 new words" line.
- A story's chapter list: "Easy read" or "3 new" (alone or followed by " · ").
- Into the chapter: a lesson's "Read chapter 1: …" button, or "Read it
  anyway"; any "Read …" but "Read it again".
- Reader: the "Reader settings" gear, the "2 / 5" page number, "Finish",
  and "Chapter 1 done" on the end page.
- Reviews: "Start studying", "Show answer", "Right", "Wrong".

CI can't run it (it needs a device), so regenerate it by hand after a
big change to startup, Home, Read, the reader or reviews:

1. Start an emulator or plug in a phone on API 33 or later (or a rooted
   one), with nothing of `com.crispyumbrella.jiwajiwa` installed that you
   want to keep: the journey installs the app and goes through setup.
2. Build the dictionary as for any app build.
3. `./gradlew :app:generateBaselineProfile` (about 5 to 10 minutes on an
   emulator), then commit the changed `baseline-prof.txt`.

On JWJ's Docker image (API 35 x86_64) Gradle's test task hangs before
it starts: it lists the device's services, and the emulator's Bluetooth
HAL never answers. Run the journey by hand there instead:

```sh
./gradlew :app:assembleNonMinifiedRelease :baselineprofile:assembleNonMinifiedRelease
adb install -r app/build/outputs/apk/nonMinifiedRelease/app-nonMinifiedRelease.apk
adb install -r -t baselineprofile/build/outputs/apk/nonMinifiedRelease/baselineprofile-nonMinifiedRelease.apk
OUT=/sdcard/Android/media/ca.danielpower.jstudy.baselineprofile/additional_test_output
adb shell am instrument -w -e class ca.danielpower.jstudy.baselineprofile.BaselineProfileGenerator \
  -e androidx.benchmark.enabledRules BaselineProfile -e additionalTestOutputDir $OUT \
  ca.danielpower.jstudy.baselineprofile/androidx.test.runner.AndroidJUnitRunner
adb pull $OUT/BaselineProfileGenerator_generate-baseline-prof.txt \
  app/src/main/generated/baselineProfiles/baseline-prof.txt
```
