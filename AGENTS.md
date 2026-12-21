# AGENTS.md

Notes for coding agents working on jstudy. Read this first, then the
AGENTS.md in the module you're changing (`core/`, `app/`, `tools/dictionary/`).

## What this is

jstudy is Daniel's Android app for learning Japanese vocabulary, JLPT N5 to
N1. It's Anki-style (you grade yourself Wrong or Right, FSRS schedules the
card) with a friendlier, Renshuu-like feel. It's built for Daniel's own use
first; publishing on Google Play may come later.

Guiding rules from Daniel:

- **Personal use first.** Never trade quality for publishability (for
  example, the dictionary keeps the best community sources even where their
  licences are awkward). Groundwork that makes publishing easier later is
  welcome.
- **Go ahead on best guesses.** Pick a reasonable default, say which, and
  keep going. Save questions for the end.
- Don't re-open the decisions below without a reason; they were made on
  purpose.

## Layout

| Path | What it is |
| --- | --- |
| `core/` | Pure-Kotlin (JVM) study logic: FSRS, cards and mastery, the daily queue, kanji readings, romaji, the story path, Renshuu import planning, and (in `src/stories`, not shipped) the story tools that split the stories into words with Kuromoji. No Android imports. |
| `app/` | The Android app: Jetpack Compose UI, SQLite storage, reminder, backup. |
| `baselineprofile/` | Writes the app's baseline profile by driving the release app on a device; run by hand (see "Baseline profile" in `app/AGENTS.md`). |
| `tools/dictionary/` | Python (stdlib only) build of the bundled dictionary DB from pinned sources. |
| `tools/art/` | Draws the foundation's chapter thumbnails and story covers with Gemini from `docs/art`'s briefs and character sheets (`generate_art.py`, run by hand with a key file outside the repo; "Generating the art" in `docs/art/thumbnail-placement.md`). |
| `tools/fonts/` | Writes the app's fonts: cuts the serif and rounded story fonts down to the characters they can draw, and strips glyph names from the gothic (`subset.py`, run by hand). |
| `tools/fsrs/` | Generates `core/src/test/resources/fsrs_vectors.tsv` from py-fsrs. |
| `.github/workflows/` | CI (see below). |

Put logic in `core` whenever it doesn't need Android, so it can be tested
anywhere. `app` should mostly be wiring, storage and UI.

## Building and testing

```sh
./gradlew -PcoreOnly=true :core:test      # core only, no Android SDK needed
./gradlew :app:testDebugUnitTest          # app JVM tests (Robolectric), needs the SDK
python3 -m unittest discover tools/dictionary
python3 tools/dictionary/build_dictionary.py   # needed before assembling an APK
./gradlew :app:assembleDebug
```

- Cloud agent containers usually can't reach `dl.google.com` or
  `maven.google.com`, so the Android app can't be built or tested there. Run
  the core tests locally and let CI build the app. `-PcoreOnly=true` drops
  `:app` from `settings.gradle.kts` for this.
- `gradle.properties` turns Kotlin's incremental compile off (`kotlin.incremental=false`):
  an incremental compile of the app's tests wrote classes needing `ComposableFunction0`,
  missing from Compose 1.7.8, into the shared build cache, and `ScreenSemanticsTest`
  then failed with `NoClassDefFoundError` locally while CI (always a full compile)
  passed. If it shows again, rerun with `--no-build-cache`. Remove the line once the
  Compose BOM brings in runtime 1.8.
- Maven Central sometimes answers 429 from those containers; retry, with
  `--max-workers=1` if it keeps happening.
- Tests use JUnit 5 + `kotlin.test` in core, JUnit 4 + Robolectric in app
  (pinned to SDK 34 in `app/src/test/resources/robolectric.properties`,
  because Robolectric needs Java 21 for SDK 35 and CI uses Java 17).
- Core test names are backtick sentences describing behaviour; follow that.

## CI

| Workflow | When | What |
| --- | --- | --- |
| `test.yml` (Tests) | every PR, every push to main | core tests, app unit tests, dictionary tests (with the art script's, `tools/art`) and the workflow scripts' tests (`.github/scripts`), as separate checks |
| `guard.yml` (Guard pull request) | every PR, and again when its description is edited | fails in seconds if the PR deletes a test (under `src/test` or `src/androidTest`, or a `test_*.py` or `*_test.py`) and its description has no line starting `Deletes tests:` saying why; or deletes or renames a chapter file (`tools/stories/series/*/*.json`, whose path is the id saved progress keeps) and has no line starting `Removes chapters:`; warns on app `ui/` files the description doesn't name |
| `check.yml` (Check pull request) | every PR, or by hand on any branch | builds the dictionary, runs the core tests with it (so `StoryPathTest` checks the stories, which it skips in Tests) and the app's bundled-stories tests (`*BundledTest`, `LessonLeadFitsTest`, with `-Pbundled=required`, so they fail rather than skip without the built stories; `IntroPathBundledTest` walks a new learner from setup through Summer to Snow (New Housemate from zero, checking katakana names and words read as kana by their day) and, with `-PintroPath=check` here only, compares it with `app/src/test/intro-path/`, rewritten with `-PintroPath=update`, #1267; each chapter's end page on that walk, and a few again with the day's new-word limit reached, must show its main button, in place or pinned, on the first screen of a 411 × 914 dp phone at text size 1.0 and 2.0, #1495, #1503, screens of misses in `app/build/end-pages`; the rest of the foundation is checked nightly, but for the page that finishes it, which `N5DoneEndPageBundledTest` builds without the walk and holds to the same rule, #1523), checks that a finish page and Home lead with the same thing at, short of and past the day's new words, with a review backlog and while the path waits on words (`SameLeadTest`, #1541), and builds the release + debug APKs; attaches the debug APK (app id `com.crispyumbrella.jiwajiwa.debug`, installs next to the real app as "Jiwa Jiwa Debug") and comments on the PR with a link to it (a run started by hand updates its branch's PR comment too) |
| `nightly.yml` (Check every finish page) | every night, or by hand | walks `IntroPathBundledTest`'s learner on to Kenta's Village (`-PendPages=all`) and checks every foundation chapter's end page as above (#1504); beside it (`-PfirstDays=check`, about 50 s, so not in Check) two from-zero learners walk days 1 to 7 to each day's soft stop, one reading on past it, and one learner for each of setup's other ways in (Hiragana only, Both, Both at N5) to the stop: no stop shows before a chapter is read that day (#1655), the stop holds on Home and every finish page for the rest of the day, new kana stay within the day's allowance (twice it reading on; none reading both), Home's first card each morning gives a time, katakana starts on day 7 from zero (the day after plain hiragana and っ), day 1 knowing hiragana, never knowing both, chapters open in order; the review-load job also walks a learner slow at kana (`-PslowKana=check`, fresh42n's, #2109) on past the kana course to day 70, failing if kana after it average over 20 answers a day for two weeks, a due kana waits over 8 days or the wait isn't falling by day 70, or fewer than 30 kana leave learning in those two weeks; a third job (`-PreviewLoad=write`) walks the learner who stops on to day 30 as a gauge of review load (#1412): each day's due cards, answers, minutes at Home's rates and as the app timed them against the walk's own (its learners read a page at a time at a beginner's 1.2 s a character, #1694), new words and chapters, in its `review-load` artifact and the run's summary; the series never fails, but the walk does when the day's stop shows before a chapter is read that day, when, once shown, it's gone from a later finish page or Home that day, when Home gives another reason for it than the finish page (#1649), when a finish page at it doesn't lead with Good for today with Next still under it (drawn, #1620, #1634), when a day that opened with a pile of reviews (due that would take half the day) starts its first chapter past 10 minutes of the day at Home's rates, or reads none (#1412, the first-week walks too, `FIRST_READ_BY`), when a review sitting runs more than a card past the day's time (the walk never keeps reviewing, #1412; its series has each day's cards carried in and out), or when the walk breaks off; a failure of any of the three jobs on main opens an issue for it, or comments on the one already open |
| `audio.yml` (Record story audio) | by hand only (Daniel, 2026-12-13: recording waits for the final foundation text) | records the clips the audio bucket lacks with Fish Audio and uploads them (stops over $5 unless given a higher limit); a new line plays in the phone's voice until its clip is up |
| `release.yml` | pushes to main that change more than `.md` files, or by hand on main | tests and builds, sends the signed bundle to Google Play internal testing (with `PLAY_SERVICE_ACCOUNT_JSON` and the signing secrets; `PLAY_RELEASE_STATUS` variable, "What's new" is the PR title), then publishes a GitHub release `v0.1.<run number>` (versionCode is ten times that, plus the attempt) |
| `story-docs.yml` (Publish story reports) | pushes to main that change the stories, core or the dictionary, or by hand | writes the story summaries and coverage report and force-pushes them to the `generated-docs` branch, keeping only its `coverage/` |
| `coverage.yml` (Publish coverage chart) | pushes to main that change the stories, core's story code or the dictionary, or by hand | counts coverage by JLPT level (`:core:coverage`), adds a row to `coverage/history.csv` on `generated-docs` and redraws `coverage/index.html` ([the chart](https://raw.githack.com/DanielPower/JiwaJiwa/generated-docs/coverage/index.html), #1046) |
| `story-report.yml` (Report story changes) | PRs that change the stories, core or the dictionary | comments each chapter's changes in new words, lessons and kana against main (from each side's `changes.json`), flagging any left over its allowance; only reports, so it always passes and isn't a required check |
| `dictionary.yml` | pushes touching `tools/dictionary/` | rebuilds and checks the digest |
| `update-dictionary.yml` | monthly, or by hand | pins the newest JMdict, KANJIDIC2 and JmdictFurigana and opens a PR (close and reopen it to run its checks) |

Every push to main that changes more than docs ships a release, so main must always be releasable.
Release signing comes from repository secrets (see the README); never put
keys, passwords or API keys in the repo. Daniel may open-source it later.

## Working in the repo

- Several agents work here at once. Fetch and rebase on `origin/main` before
  each push.
- Open a pull request for feature work rather than pushing to main. Daniel
  sometimes okays a direct push for a small tweak; ask or follow his word.
- Commit messages are a short imperative summary of what the user sees
  ("Teach hiragana and katakana before the words that need them").
- Comments explain why, briefly, in plain sentences. Match the surrounding
  density; don't narrate code.
- User-facing text is plain and friendly, sentence case, no jargon ("Right" /
  "Wrong", not "Good" / "Again").

## Product decisions (don't re-ask)

Study and scheduling:

- Two grade buttons only: **Wrong** (crimson) and **Right** (pine green), mapped to
  FSRS Again and Good. FSRS-6, 90% target retention.
- Study days roll over at 4am local time (`StudyClock`). One definition of
  a study day (#1250), for Home's streak, the Review tab's map and Stats'
  "Study days": a word card answered, a chapter finished or kana practised
  (`Repository.activeDays`). The answer counts and charts are word cards
  only.
  One missed day doesn't break Home's streak (#1943, JWJ Orchestrator): it's
  a rest day, the count holds through it (adding nothing) and Home says so
  under the week ("Yesterday was a rest day. One rest day won't break your
  streak."); two missed days in a row end it, and Home never shows "0 days",
  saying "Start a new streak today." until you study (core `Streak`, one rule
  for Home and the reminder's "keep your 12-day streak").
- **Mastery** (0–100) is derived from the recognition card's FSRS stability:
  7 days = 40, 30 days = 70, 90 days = 100 (`MasteryRules.fromStability`).
  It replaced an older +10/−30 points score (progress DB version 4 migrates).
- Furigana: shown below mastery 40, hidden with a tap-to-show from 40 to 69,
  off from 70. The answer side always shows it.
  In stories it fades a reading at a time (#200): from 40 a word's
  furigana hides only over readings you've met, its dictionary form's
  or one a finished chapter showed you: 来ない (こ) keeps its furigana
  once 来る (く) has lost it (core `Furigana.shows`, `ReadingsMet`). The
  update that brought it in filled the readings of chapters already read
  once (`ProgressStore.backfillReadings`). The card leads only where it
  pushed the word over (#1117, #1142): a Right on a card with the reading
  shown that takes a word across 40 holds its reading in stories until the
  card shows it bare (no furigana or romaji over its kanji) and you answer
  Right; a bare Wrong holds it too. A front with no kanji (a word asked in
  kana, わかる) is always bare, as it has no reading to give away
  (`ReviewCard.asksKanji`), and so is one with romaji over its kana alone
  (痛い's い not practised), as romaji over a kanji goes with its furigana
  (#2032, `Screen.Review.frontBare`). An English → Japanese Right frees it
  as well (that card unlocks at 70 since #1820, so it rarely comes first).
  The answer that sets a hold brings the Japanese → English card due within
  3 days for that bare test, never later than FSRS has it (#1820, Lesson
  Planner; `Reviewer.bareTestSoon`, `HOLD_TEST_DAYS`; the next day gave back
  about 6.5 answers a day by week 4), and a hold lets go
  4 days after it was set whatever the cards say (a week before #1820), as
  below 40 the card always shows the reading, so every reviewed word
  crossed held and none faded in three weeks (#1415, Lesson Planner;
  `Reviewer.freesReading`, `Reviewer.HOLD_MILLIS`, the card's `held_at`,
  progress DB version 20).
  Reading that takes a word across 40 (but for a read credited as a
  review, below, which holds a reading it takes across 40 while shown),
  or saying you know it (marked known, imported, level fill), clears the
  hold, and reading alone never sets it (a credited read with the reading
  shown does, below, so a reader who doesn't review then loses it at the
  backstop), so a reader who doesn't review
  loses furigana at 40 (`Card.readingHeld`, the card's `reading_held`,
  progress DB version 18, which held only words #1117's `bare_passed` held
  whose last crossing was an answer; `bare_passed` is left unused).
  A word whose recognition lapses gets its reading back (#2021, Lesson
  Planner): a card overdue by more than a day (due before yesterday, as
  Home's catching up counts it, `Reviewer.lapsed`) is held when Home or a
  chapter opens (`ProgressStore.holdLapsed`; not a suspended card, nor the
  level fill's first reviews or words it confirmed known), and so is a
  Wrong that leaves the word known (below 40 its mastery shows the reading,
  and the Right back across holds it). Either holds until a bare Right, as
  above; a Right with the reading shown or a read of an overdue card holds
  it too (a read credit still counts, then brings the bare test within 3
  days). A word whose card heads it in kana (わかる, `Headword.onCard`)
  keeps its furigana wherever a story writes it in kanji (分かる, in one
  library chapter; お休み likewise), as no card tests that kanji, and so
  does any kanji spelling its card doesn't show (#2031): 早い's card keeps
  速い's furigana (Mountain Inn 8), 開く's keeps 空く's (Kenta's Village
  21), unless the card was met in that spelling (`ReadingsMet`'s `cards`,
  each card's heading).
- Home's kana-checks card says "Quick kana check · 15 kana to check" for 16
  checks or fewer (`QUICK_CHECK_MAX`), and past that "Kana check · 58 kana ·
  About 6 minutes": a pile isn't quick, and "to check" under that title said
  it twice (#2002). With new kana after the checks it's "Kana check, then 3
  new" over "49 kana · About 6 minutes" (the title names the new ones, so the
  line counts only the checks; "Kana" alone said nothing a newcomer could act
  on, UX's days 29-42 pass, W3). A Japanese → English card's front carries a faint "What does
  it mean? Then tap Show answer." for the first 3 days the learner is shown one
  (today counted, calendar days skipped not, kana, reading and English → Japanese days not: `Repository.inFirstStudyDays`),
  never on kana or English → Japanese cards, nor over the first card ever's
  own line; it names the button because tapping the word toggles its reading
  (`ASK_MEANING_LINE`, no-break spaces so no word wraps alone). Read's path
  heading stays the whole path's count, "48 of 413 chapters", on purpose
  (#49; the story's own count is on its cards, left as is).
- Recognition (Japanese → English) comes first. The production card
  (English → Japanese) unlocks when mastery reaches 70, about a month's
  stability, not known's 40 (#1820, pa70, Lesson Planner: production once a
  word is solid; one constant, `MasteryRules.PRODUCTION_AT`, so it can move
  back in one line). Production reviews schedule their own card but don't
  change mastery.
  A Wrong on an English → Japanese card changes no mastery, furigana or
  hold; it brings the word's Japanese → English card due at the next
  rollover, past any Study more that day (never the same day; not one in
  its steps or due by then), where
  a miss brings the reading back as any miss does (#1751, `Reviewer.retest`).
  A Right there answers the Japanese → English card too (#1820,
  Orchestrator's option 5): FSRS gives that card a Right, so mastery moves
  and the reading is freed, logged as `LogKind.PRODUCED`, which answer
  counts, recall and the review cap leave out (`Reviewer.produced`; Undo
  takes it back). A new English → Japanese card's first Right takes it
  straight to review from half its Japanese → English card's stability and
  that card's difficulty (option 3c, `Reviewer.seeded`, `PRODUCTION_SEED`),
  so it's one answer, not its steps; a miss takes the steps, and so does a
  word your level, an import or "I know this" started, whose stability is
  a guess (#793). It stays a new card until then, so the day's new-card
  limits ration it as before. A word known both ways had climbed two
  ladders: a fast learner's reviews filled three quarters of the day by
  week 4 and carried a pile (#1820's model; `ReviewLoadTest` walks one word).
- Target retention and the mastery thresholds (furigana and production)
  are fixed constants (`MasteryRules`), not settings, so users aren't
  overwhelmed with choices. Don't add them back unless Daniel asks.
- New words start when a story is finished; there's no new-word queue or
  "Learn next" (removed 2026-10-17). The only new cards in reviews are
  unlocked production cards. Within a sitting, reviews and new cards are
  shuffled.
- A word's page has no "Mark known" or "I know this" (removed 2026-10-19,
  Daniel); words become known by reading and reviews, a Renshuu import, the
  reading-level pre-fill, or "I know this" on a story's end page. Each gets
  a review schedule to match, first due on a random day in that interval.
  The page keeps Suspend and Reset progress.
- The due count (Home, the Review badge, Today, the Stats forecast's first day)
  counts a learning card only once it's due (`Repository.learningCountedBy`,
  #1297), so "Review 41 due" never ends at the wait screen (#940), and a card
  a sitting just left for later isn't offered again straight away. The
  20-minute learn-ahead window (`StudySession.LEARN_AHEAD_MILLIS`) is for
  keeping a sitting going, not for counting: inside one it shows a learning
  card due that soon. A learning card due later today shows up in the count
  once its time comes (Home recounts when it's opened or returned to);
  learning cards not due today stay in tomorrow's forecast. A sitting's
  header counts the learning cards it takes ahead too, so before its first
  answer a line under it says why it's more than Home said: "14 due now,
  plus 5 coming due in the next few minutes." (core
  `StudySession.comingDueLine`, #1397; Home's card stays on the due count,
  as counting the window would offer a card #1291 left for later). Home's
  "About N minutes" does count the ones the tap will take ahead, mostly the
  words just read, though its due count doesn't (#1635, `CardsDue.ahead`).
- The review wait screen shows only when every card left is still in its
  learning steps (nothing new or due remains), so it has one job: "Next card
  in about 5 minutes" (hours past an hour, never 0), a line saying how many
  cards from this sitting come back then and that everything else is done, and
  one main button, "Done for now" (Home), with "If you leave, it'll be
  waiting in Review." under it (`waitLeaveLine`), the title counting down
  over a thin line that fills to the card, so staying is plainly the way to
  it (#1950), and the card's Undo at the top
  right while the last answer can be taken back (#1295). Under the line it
  has the done screen's tally, as you may leave from there: any kana check
  still to come today and "6 answers today, 83% right" (#1452). It scrolls at
  large text and never truncates (core-free `waitTitle`, `waitLine`,
  `waitTally`; #878).
- A card is never asked twice in a row. With no other card to go between, a
  miss waits for its learning step on the wait screen, and a first Right ends
  the sitting (Done for now), leaving the card due for the next sitting
  (#1291; core `StudySession.next`, `leftForLater`; the done screen's line
  "1 card you're learning comes back in the next few minutes."). Every
  screen says when a learning card comes back in the same words (#1725,
  core `StudySession.ComingDue.whenBack`): "in the next few minutes" when
  all are due within the learn-ahead window, else "later today"; past the
  day's time they "keep for tomorrow".
- The first time reviews make words known (mastery 40), the review done
  screen says so, once: "5 words are known now: 猫, 犬, 見る and 2
  more." (#1433; core `FirstKnown`, the `first_known` value). Never to a
  learner who started with known words (a reading level or an import), nor
  after an update to one whose first came a week or more ago. Words marked
  known by hand don't count. It's right under the title, ahead of the
  check time and tally, and its words never break inside (`wholeNames`,
  #1637).
- "Study more" pulls every schedule one day earlier and adds another day's
  worth of production cards, for the day it's tapped only (#1412,
  `StudyAhead.extraOn`): the next day is an ordinary day. It used to carry
  the pull on every day after (a `days_ahead` count never reset, now left
  unread), so a card answered early came back early again each morning, as
  an early answer grows its interval by little; three taps one day left a
  tester 56 due a morning where 15 were. On "Done for
  today" Home is the main button and Study more the quieter one, and its line
  names English → Japanese cards only when it would bring some in and an
  English → Japanese card has been answered (#606; a newcomer has an unanswered
  one waiting and hasn't met them, newcomer pass 2, `Repository.hasMetProduction`).
  With today's cards done, the Review tab reads as done too (#1851): its main
  button reads on to the chapter Home offers ("Read Arrival 2"), or finishes
  one left part way, else at the day's stop goes Home; studying ahead is the
  outlined button under it, sized and optional, "Study ahead · 22 of
  tomorrow's cards" ("18 more cards" once a day ahead) over "Optional. Brings
  tomorrow's reviews forward.", on the done screen too, and isn't offered
  when it would bring nothing in. Its loading rule is unchanged.
  With today's share done and reviews left past today's review limit, the way on is
  those instead, never Study ahead (#1896, JWJ Orchestrator): "Keep reviewing · 24
  past today's limit · About 3 minutes" (core `Pace.pastLimitLabel`), outlined over
  "Optional. They're due today, held back by your review limit." on the Review tab
  and the done screen, a quiet link on the finish page and an "or" line on Home
  (Good for today, or under a chapter where the reviews line would be). It lifts the
  limit for that day's own due cards only (`StudyAhead.pastLimitDay`, the
  `past_limit_day` value), pulling nothing from tomorrow; Study ahead comes once none
  are left, with its own day's limit, so it counts only tomorrow's cards (it had
  offered "39 of tomorrow's cards" that were the reviews past the limit, #1897).
  Every line names them "24 more past today's limit" after a count of cards, and
  "24 reviews are past today's limit" as a sentence of its own, never "keep for
  tomorrow", which is the day's own cards' (`keptLine`, `overLimitCount`): a pile past a limit takes days.
  A review sitting's done screen goes by the same rule (#1883): while Home still
  has a chapter for today, it says "Done for now", not "Done for today", and its
  main button reads on to that chapter, Study ahead and a quiet Home under it
  (app `chapterOnOffer`, one source for both).
- The Review tab's "31 cards" is split into New, Learning and Due under it
  only when more than one kind is there (`CardCount.breakdown`): "31 Due"
  under "31 cards" said it twice (#1945). Its kana line, "17 learning · 35
  clear", is in the bar's colours, ochre and pine as the chart's tiles, so
  it's the bar's legend.
- Interjections of one kana (あ, え, お, む; core `NotReviewed`, a list
  of JMdict ids, #1116, Lesson Planner), and laughter (ははは, #1211),
  never become cards: they stay
  tappable in the reader with their gloss, in plain ink, but a chapter
  doesn't count them as new words (its allowance, Home's and the lock
  sheets' counts), finishing it doesn't start them, the end page leaves
  them out, the reading level doesn't fill them, and neither the N5 gate
  nor Stats' "Words by level" counts them (`ReadingWord.counts`), nor do
  setup's and Settings' words at each level (`NotReviewed.counted`,
  #1220). Interjections that mean something
  (うん, ええ, いいえ, まあ, えーと, ん) stay cards, but for one: the cry
  やった！ said on its own, "hooray" (JMdict's interjection, read so by a
  token repair, #1603, Lesson Planner), is learned on sight, and its form is
  the past of やる, which the learner already has.
- A word the reader reads whole for its own meaning and the bare word it's
  built on are one word to learn (#1362; Lesson Planner chose the pairs):
  一緒 and 一緒に, すぐ and すぐに, 一人 and 一人で, 本当 and 本当に,
  よろしく and よろしくお願いします. Each use is read as written and its pane
  shows its own entry's meanings, under "learned as 一緒に", but it's one
  new word, one card and one allowance slot, the form the stories use most
  (core `LearnedAs`, applied by the story tools, `ReadingWord.entry`). The
  other entry is never filled by the reading level, counted in a level or
  in the N5 gate. Not お願い ("a wish") or 急 ("steep"), which the stories
  use in meanings お願いします and 急に don't have, nor こんな and こんなに.
  No migration: a card made before stays an ordinary card. So are two
  entries that are one word in two readings (#1442): 良い is learned as いい,
  its changed forms too (よかった, 良く), and the dictionary's なん (何人) as
  何. 風呂 is learned as お風呂, the stories' usual word (#1564), and 早く as 早い (#1566).
- A word usually written in kana shows "sometimes written 何処" on its card's
  back, centred and never split inside the kanji and its word page, not on the card's front, where in week one it
  read as one more thing to learn (#1116); the line's room is kept so the
  word doesn't move when the answer shows. Not こんにちは or こんばんは: their 今日は and
  今晩は read as 今日 "today" or 今晩 "tonight" and は, so `overrides.csv` drops
  the kanji spelling, which only the word page's "Also written" keeps (#1631).
- When the answer shows, the card scrolls to it if it's past the card's
  foot, no further than that takes, fading out whatever's still below; at
  large text the headword and its furigana stay their normal size and the
  space around the question closes up, so both usually fit (#1571).
- The card back is minimal: word, reading, one English sense (the one the
  stories teach, `Word.storySense`, else the first), a speaker and "Full
  entry →" to the word's page (2026-10-19), plus the mastery bar once
  mastery is above 0, "Mastery 9 of 100". The other senses and the kanji are on the word's
  page (#104, 2026-12-03); an English → Japanese card's front is that same
  one sense. Cards and a chapter's end page cut it to its first glosses,
  up to three and about 40 characters, without bracketed notes except on an
  English → Japanese card's front, where a note tells close words apart
  (いる's "to be (of animate objects)"; core `Gloss.brief`, #608), whole
  however long its note makes it, up to about two lines (#1567: 来る "to
  come (spatially or temporally)", not the shortest gloss, 着く's "to
  arrive"; only a gloss long without its notes, a description like
  ライブハウス's, gives way to the shortest, "live music club"); a note
  that makes it negative always stays: "(not)", "(not even)", "(never)" and
  "(with neg. verb)" and the like (全然 "(not) at all", `Gloss.plain`,
  #882). Pronouns that differ only by who says them have a short note of
  their own, inline on an English → Japanese card's front, the end page and
  the pane's first line, and on the quiet line under the meaning on a card's
  back, from an explicit list (俺 "I; me (male, casual)", 私 "I; me (polite;
  casual for women)"; core `SenseNotes`, Lesson Planner, #882); so do the
  verbs of 敬語, saying which way they go (参る "to go; to come (lowers
  you)", いらっしゃる "to come; to go; to be (raises them)", #1159), and the two
  words that would both ask "please" (お願いします "please (polite)", お願い
  "please (casual)"; its lines that mean a wish or a favor pin that,
  #1432), and every other pair of foundation cards that would ask the same
  (おはよう "good morning (casual)", おはようございます "(polite)"; 白い "white
  (an adjective)", 白 "white (the color, a noun)"; 兄 "(usually my own)",
  お兄さん "(usually someone else's)"; #1442, `CardFrontsTest` fails on two
  foundation cards with one front), the two words written 家 (うち "home;
  family (one's own)", いえ "house; home (any house)", #1546), and 休み, whose dictionary English
  doesn't say "day off" ("day off; holiday; break (from work or school)", #1452),
  and the pairs the foundation card audit found (#1566): parents (父 "father
  (usually my own)", お父さん "dad (anyone's)"), politeness (みんな
  "(everyday)", 皆さん "(polite)"), counting (一つ "one (counting things)",
  apart from 一 "one"), この, その, あの and どの "(before a noun)",
  distance with register (あっち "that way; over there (casual)", そちら
  "that direction (polite; near you)"), 暑い "hot (weather)" and 細い
  "thin (long and slim)", not "narrow", which 狭い asks,
  and the near pairs (#1580: うん "(casual)" and はい "(polite)", 写真
  "photo" and 絵 "picture (drawn or painted)"; `CardFrontsTest`
  fails when a foundation card's question leads with a gloss another's
  has and neither has a note, but for the pairs it allows),
  and three words the stories use in two senses about equally, the card
  asking one and its note naming the other: 前 "before (also: in
  front of)" and だめ "not allowed (also: no good)", the senses met first, and 笑う "to laugh
  (also: to smile)", the one used most, though a smile is met first (the
  foundation pane audit, whose line pins give the other sense its lines),
  and four the path first meets in a use the card didn't ask (#1631,
  #1625): もう "already; yet; by now (also: more, as in once more)", in
  English, as もう一回 would give the card away; 休む "to rest (also: to
  take a day off)", pinned in Yuki's Song 13, its day-off
  lines pinned to that sense; 覚える "to remember (also: to memorize)"; and
  いただきます "thank you (said before eating)".
  Family words in the library's stories say whose relative they mean too
  (#1738): 息子 "son (usually my own)", 息子さん "son (someone else's)", the
  same for 娘 and 娘さん; 妻 "wife (usually my own)", 奥さん "(usually someone
  else's)"; 祖母 "grandmother (usually my own)", おばあさん "(also: old
  woman)", as おじいさん is "grandfather (also: old man)"; and おばあちゃん
  "granny; grandma", ばあちゃん "gran (more casual)".
  Every foundation card leads with one plain meaning (#1656, `SenseNotes`,
  where a note may be left out): the word a learner would say (曲 "song (a
  piece of music)", 新しい "new", 寂しい "lonely", not the dictionary's
  "new; novel; fresh"), a second only for another meaning the stories use
  (早い "early; soon"), never a synonym, at most one short note with one
  job (うまい "tasty (casual)", apart from おいしい "delicious"), and no
  "e.g.", "etc." or the like; the pane keeps the sense's other glosses
  after a plain wording, never repeating one (`StoryGloss.paneGlosses`).
  That holds
  unless a
  chapter pins one gloss, shown as pinned both ways (撮る "to take (a
  photograph)", `stories/glosses.json`, #768); the word's
  page and the reader's pane keep it whole, the pinned gloss first. A use the reader's repairs
  give another sense shows that one in the pane, and on the end page when
  it's the chapter's first use: もう before one of something or ちょっと is
  "more", though the pin is "already" (もう一回, `ReadingWord.sense`, #835),
  in the gloss the repair names, as a pin's would be (友達ができた "to make
  (a friend)", `ReadingWord.gloss`, #861); so does the card of a word no
  chapter pins whose first use on the path is such a use. A line can pin
  one of its words the same way, for where only the scene tells the sense
  (a bare 違う。 is "to be wrong" in The name; #888); cards don't take it.
  The pane shows a line's pinned gloss alone, "Here: paw", over the senses
  whole, not its sense with the pin first (The cat's 足; #1025).
  A transitive verb and its intransitive partner that the dictionary
  glosses alike have card English of their own, in one place
  (`tools/stories/pairs.json`, #544): 起こす "to wake (someone) up", not
  起きる's "to wake up"; 開ける "to open (something)", 開く "to open; to
  be open". Cards and the end page show it; the word's page
  and the pane keep the dictionary's senses. Every
  screen takes a word's meaning from core `StoryGloss` (#808), so none
  misses a pin. A noun the stories use as a verb with する keeps the
  dictionary's noun gloss and is headed 運転(する) ("driving"; JMdict has
  no "to drive"; Lesson Planner, #808): in the pane and on the end page
  where the chapter writes it so (失敗した, from 失敗(する)), and on cards
  and Home's Recent once a chapter you've read has used it as a verb
  (core `SuruVerbs`, the built `stories/verbs.json`); met only as a noun
  (電話), it's plain. Outside the reader (cards, Home's Recent, a locked chapter's
  words) a word is headed by one rule, `Headword.shown`: the stories'
  spelling when the first chapter to use it writes it in kana only
  (ついに, not 遂に), else the dictionary's, which the card's furigana is
  for (#286); the locked chapter list puts a kanji word's reading beside
  it. The kana prologue doesn't count: it writes 高い as たかい
  only because its reader knows no kanji. The reader's pane and a
  chapter's end page head a word as that chapter wrote it; the word's
  page of a word not started keeps the dictionary's spelling (#1035
  below). A word the stories read as
  another of its entry's readings is read their way on cards, the end page
  and the word page (描く かく, not the entry's えがく; core `StoryReadings`,
  the built `stories/readings.json`, #652): the reading first met in path
  order, not counting a word written in kana or a number before a counter
  (九 く in 九時); 四, 七 and 九 always show their counting reading, よん,
  なな and きゅう (Lesson Planner, #652). Everyday words the tokenizer
  reads the formal way are read the everyday way everywhere, from one
  table (明後日 あさって, 鶏肉 とりにく; core `StoryReadings.EVERYDAY`,
  #781), the pane keeping the formal reading as "also みょうごにち"; a
  chapter pin that repeats it fails the check. No example sentences or pitch accent yet.
- Rule change (#1035, option 1; Lesson Planner): a card shows the word
  as the learner **first met** it in a story, still one card per JMdict
  entry. Finishing a chapter keeps, on each of its words' Japanese →
  English card that has none yet, the dictionary form as the chapter
  wrote it and the sense and gloss a token repair gave that first use
  (core `MetWord`, the card's nullable `met_spelling`, `met_sense`,
  `met_gloss`, progress DB version 16). A line's pin (#890) is kept
  only on another kanji spelling of the entry (`ReadingWord.linePin`,
  `"lp"` in `read/`; `MetWord.meeting`, #1583), not one that only writes
  some of its kanji in kana, as ご飯 for 御飯 (`MetWord.otherSpelling`,
  #1629): 速い, in 早い's entry,
  is pinned "fast" on every line, so a card first met as 速い asks
  "fast" though 早い's asks "early" (`MetSenseTest` checks every such
  spelling). Both cards then head
  the word with that spelling when it's another kanji spelling of the
  entry, its furigana fitted to the reading (空く あく, not the entry's
  開く; `Word.asMet`). The sense: a card pin (`senses.json`,
  `glosses.json`, pairs.json) is for the entry's own spelling and wins
  there, and on the entry written in kana (もう first met in もう一回 stays
  "already", できる first met in 友達、できた？ "can", #2010); otherwise the card
  leads with the sense met (空く "to be vacant"), found by its gloss, as
  a dictionary update can move it. The other senses stay on the word's
  page. A later meeting in another spelling or sense changes nothing.
  There's no migration: a card with nothing kept (a word your level filled
  in, or imported) is asked in the stories' first spelling, 家 not the
  dictionary's うち, ご飯 not 御飯, as the reader fades that kanji as if
  the card had tested it (#2021, core `MetWord.asked`;
  `KanjiCardsBundledTest` checks every foundation and N5 word written in
  kanji), and its page and Dictionary row are headed the same way, the
  dictionary's spelling among its other spellings (Lesson Planner on PR
  2030); its next chapter fills it in. The reader's pane heads the sense a use
  means, when it isn't the first, "Here:" (core `StoryGloss.paneMark`),
  over the numbered senses.
  Everywhere else a learner sees one of their own words, it's headed and
  meant the same way (#1076): Home's Recent, the Dictionary's rows (its
  list, filters and search), the word's page (in kana where it was met in
  kana, as its card is: わかる; the dictionary's spelling under "Also
  written", its kanji still linked, every sense in order) and a kanji page's "your
  words" where the spelling met has that kanji (ご飯 on 飯's page, not
  御飯; 空く stays 開く on 開's). One rule, core `MetWord.heading`, read in
  bulk (`ProgressStore.metWords`, `Dictionary.asMet`). The reader's pane,
  the end page and a lock sheet still head a word as their chapter wrote it.

Kana (back 2026-10-20, Daniel; first removed 2026-10-17, progress DB
version 9 deleted the old kana cards):

- Kana don't go through FSRS. Their own drill (core `KanaDrill.kt`): whole
  sets (a row of the chart) in the course's order within each script (below), one script a
  day (#1279, below), at most 8 new kana a day
  (`KanaRules.NEW_PER_DAY`, `KanaState.todaysSets`, #1146): the next set,
  and the one after while the day's new kana stay at 8 or fewer, so ま and
  や, ら and わ come together and a set is never split. A day opens at most
  one lesson page (#1320): a set with a lesson page of its own
  waits for another day once today has had one; "Learn 5 more", asked
  for, can still bring one. Kana a warm-up
  (warm-up n teaches set n, whatever the cap) or "Learn 5 more" brings in
  count towards the day; the sitting goes on from one of the day's sets to
  the next. Each new kana is right 3 times in the first sitting (a
  miss means 2 more), a quick check 3 hours later (when that would be
  after midnight, the next day's check instead, and never under 3 hours
  on), then checks that space out as it's answered right (#2049, Lesson
  Planner's option c, after a model of the Neither and Hiragana-only
  learners on the issue): the next day, and once quick (under 3 s) and
  right there, 3 days later (`KanaRules.LEARNING_GAP`); quick and right on
  those 2 days, it's Clear (`KanaRules.CLEAR_DAYS`, 3 days in a row until
  #2049: two quick answers spread over 3 days are as much evidence). A
  right but slow answer doesn't count towards that, but puts the kana's
  next check off 1, 2, 4, then 8 days (`KanaRules.slowGap`, the learning
  kana's `check_due`); a miss brings it back the next day
  (JWJ Orchestrator, #927: the 3 s rule stays, and a slow reader's day of
  checks falls instead of sitting at the cap). Then Clear, with checks 7,
  18, 44, 109 days apart and on, each 2.5 times the last (`KanaRules.clearGap`;
  until #2049 a weekly check for a month, then none), so once the course is
  done kana practice is a small part of the day: a from-zero learner's,
  whose last set comes on day 38, falls to about 14 answers a day after it,
  from about 26, and to about 10 in week 7, from 20 (`KanaSpacingTest`).
  They go on once every kana is clear (#2132): a check that falls due is
  offered and counted as any day's, on Home's kana card, the Review tab's
  Kana section and badge and in practice (its "All … kana clear" only with
  none due), under the cap after the course below, and a day without kana
  is then no break (`KanaState.dayBack`), as checks are weeks apart
  (`KanaAllClearTest`; until then `kanaCounts` went null for good).
  A clear kana read untapped in a chapter counts as its check, quick and
  right, when that falls due within 3 days either way (`KanaState.readCredits`,
  `KanaRules.READ_CREDIT_DAYS`, as #1820's read credit; no answer logged,
  not one asked that day); during the course learning kana never are, their
  quick days come from practice. A missed check costs one day (draft, 2026-10-20): back to
  Learning, one quick day from Clear again, its next gap a step shorter.
  No migration: a kana whose weekly checks had ended keeps none. A day checks at most 40 kana last answered slowly or missed
  (`KanaRules.DAILY_CHECKS`, #842), counting every check done or due that
  day: the longest waiting first, then the slowest, and the rest wait for a
  later day, so a slow reader's count can't grow without end. Kana last
  answered quickly aren't held back (a quick reader's schedule is as
  before), and the 3 s rule stays. While more than 10 are slow
  (`KanaRules.SLOW_POOL`), practice's new sets wait until the day's checks
  are done (`KanaState.setOpens`), and the sitting goes straight on to it
  then; the Review tab's line says so ("40 kana to check, then 5 new",
  `KanaCounts.held`, #927); reading never waits, as kana not practised
  yet have romaji over them (Lesson Planner, #842: 40 is the lowest cap at which a reader answering
  half quickly clears about as many kana by day 21 as with no cap, 95).
  From the day after a learner's own last new kana (Hiragana only: their
  last katakana set; `KanaState.courseOver`), a day checks at most 15 kana,
  every check counted, done ones too (`KanaRules.CHECKS_AFTER_COURSE`,
  #2109, JWJ Orchestrator, Lesson Planner): with each miss asked again in
  the sitting, about 20 answers for a learner who misses 1 in 5, a ceiling,
  not a target. More due wait for a later day, kana missed at their last
  check first (learning with no day set for their next check; they're the
  ones slipping, back the next day as #2049 promised), then the longest
  waiting, then the slowest. And then a learning kana read untapped in a
  chapter whose check is due, however long the cap held it, counts as a
  quick day, once a day, not one asked that day nor one missed at its last
  check, no answer logged (`KanaState.readCredits`): reading a kana is the
  skill the course is for, and a slow but right reader gives no quick
  answers to clear on. A learner who missed about 1 in 5 and was quick on
  fewer than 1 in 5 answers until a kana had 10 (JWJ Returning Student's
  fresh42n) answered about 33 kana a day in the two weeks after the
  course, 34 to 54 on its first days; now about 18, the longest a due kana
  waits holding at 4 to 5 days, clearing about 3.3 a day against 4.3, a
  fair price for the lighter day (Lesson Planner; the nightly's
  `-PslowKana=check` walk holds the wait to 8 and at least 30 cleared in
  the two weeks, `KanaSpacingTest` a quick learner's wait to 5).
  After a break (#1247): kana whose check fell due before today, with a
  whole study day since the last with kana answered, are a lapse (core
  `KanaState.lapsedOn`, saved before the day's first answer as the
  `kana_lapse` value). New kana (a set, "Learn 5 more", a warm-up's row)
  wait until at least three in four of them have been answered right
  first time on a day (`KanaRules.lapseSettled`): checks that do it open
  the day's set in the same sitting, as SLOW_POOL's hold does, so a
  learner who practises every other day keeps moving; fewer, and the set
  waits for a day that brings them back (Lesson Planner's review). Home's
  "About N minutes" counts that set as likely as your miss rate makes it
  (`SittingPace.awayOpens`, #1251), and while the checks can still open
  it the line names it, "30 kana to check, then 8 new", as the Review
  tab's does (`KanaCounts.thenNew`, #2088: unnamed, 7 katakana came as a
  surprise inside "Kana, then 47 word cards"). Kana
  the daily cap held back while you practised, an ordinary day 2 and a
  missed evening check aren't a break. Nothing promises the set meanwhile;
  the sitting that checks them and falls short says why ("After a break,
  today starts with the kana you've met already…"), as do Home's card and
  "Good for today" before a warm-up; the Read tab still opens any warm-up,
  straight to its lines while new kana wait, its row left for practice
  (#1987). The day back after two or more missed kana days, as Home's
  welcome back counts them, reads first (#2001, JWJ Orchestrator: 58 kana
  had led it after two missed days, 130 after five; core
  `KanaState.dayBack`, `KanaDayBack`): until the day's first chapter is
  read, nothing new comes from any way in, and Home, the Review tab and
  the sitting check only the kana that chapter shows, the most used
  first, up to 10 for the day: one check, then the chapter, as its done
  page says, not a second check of the chapter's other kana (#2034);
  after it the rest come, those too, as many as the day's time
  left takes (`Pace.secondsLeft`, a check's retries counted), the others
  carrying over, and new kana follow the rule above, so a learner who
  comes every third day still moves on, but only when the set fits the
  time left after those checks and the word cards the sitting goes on to,
  timed as Home's card times them: the whole sitting, or the set waits
  for tomorrow. At 16 minutes of 20, Home had offered 30 checks and 6 new
  kana, about 7 minutes (#2072), and a set that fit before 45 reviews took
  the day to 23 minutes (#2088; "There isn't time left today for new
  kana. They come tomorrow.", `KanaDayBack.setFits`, `reviewSeconds`).
  The day's sets come whole or wait whole (#2134, JWJ Orchestrator: rows
  are taught as a unit): room for one of two, none come, and Home's card
  says "22 kana to check, new kana tomorrow" where it would name them
  (`KanaCounts.newTomorrow`). Decided once, with the first answer after
  the chapter (the `kana_back_new` value, `KanaDayBack.newFits`), so the
  count Home named is the one the sitting teaches however the checks'
  time turns out: Home had named 7 and the sitting taught 3.
- The day the last of your new kana comes in, that day's kana done pages
  say "That's every new kana. From now on, checks just keep them fresh."
  (#2108, core `KanaState.lastNewKanaOn`, worked out, not saved; nothing on
  Home, and never after that day).
- A set's intro has "I know these" beside Practice: each kana is asked once, a
  quick right one is clear and a slow or missed one goes back to ordinary
  practice (`KanaSession.checkKnown`). Under it, small, "One quick check each. Slow or
  missed ones get practice.", on every page that ends in it (the vowels', っ's,
  ー's and borrowed sounds' lessons too); at the largest text (stacked buttons) the footer
  can't spare the room, so the line leads the list's foot instead (`KnowTheseNote`,
  newcomer pass 2).
- Multiple choice, four answers, mostly kana → sound, one in four sound →
  kana. Wrong answers come from past mix-ups, lookalikes (`KanaLooks`),
  voicing pairs and similar sounds, never one that sounds the same.
  Sound → kana is never asked with the media volume at 0, and "Can't
  listen now" under its speaker turns it into Kana → sound with no miss,
  and keeps sound questions off for the rest of the sitting (issue #84).
  Answered options say Right / Wrong beside ○ / ×.
- Katakana starts once plain hiragana is done, not after all of hiragana
  (Daniel, 2026-12-09, #1279): hiragana's plain rows and っ first, then the
  two scripts take turns a day each, katakana first (`KanaState.scriptOn`).
  A day goes to the script the last day with new kana didn't have, so a day
  of checks alone doesn't lose a turn, and once one script has run out the
  other has every day. No day mixes them: "Learn 5 more" takes the next set
  of the day's script. A daily learner meets っ alone on day 6 (が's
  row has a lesson of its own), ア on day 7 and が on day 8, and those two
  days' intros say the scripts take turns; later ones don't, as it's no
  longer news (#1501, `KanaState.introLine`). A set's "New kana · set 13"
  counts the sets met, not its place in the chart (`KanaState.setNumber`).
- Taught in the standard order, a row of the chart a set (`KanaCourse.sets`,
  Daniel, 2026-10-20): hiragana's rows (あ row to わ row), then small っ, a
  set of its own (#1146: it isn't a row, and it's in too many words to wait
  behind the combinations), then its ゛ and ゜ rows, then combinations two
  rows a set; then katakana's rows in the order the stories need them, so
  their names and words read as kana soon after katakana starts (#1374):
  ア, カ with ヤ (ユキ), ラ with ワ, サ, then small ッ alone, with no lesson
  (it works as っ does; アレックス), タ (ケンタ), マ, then ー after its
  lesson (ラーメン), ハ (ミホ, コーヒー), ナ; then its ゛ rows ガ, バ, ダ, ザ
  (ゲーム, ゴミ, then コンビニ, ボン, ビール) and ゜, its combinations and
  katakana for borrowed sounds. A daily learner reads アレックス as kana on
  day 13 and ラーメン on day 17 (it was day 36; core `KatakanaWordsTest`).
  Combined kana follow story need, not the chart (#1959): じゃ, the stories'
  most common, is paired with ちゃ, so the sets are (きゃ, しゃ), (ちゃ, じゃ),
  (にゃ, ひゃ), (みゃ, りゃ), (ぎゃ, びゃ), (ぴゃ) in both scripts, while single
  rows stay in chart order and the chart itself too (`KanaCourse.combinedCourse`).
  That's the order within each script. A
  script's voiced kana come
  only after all its plain ones, so they're learned as the plain kana with a
  mark, not as new shapes; a voiced or combined kana's intro says how it's
  built: "フ with ゛ · fu → bu", "き + small ゃ · kya". Every kana is
  taught, not only the stories' (Daniel, 2026-10-20: more stories will use
  them all).
- A lesson page comes before each new idea (`KanaLesson`, app
  `KanaLessons.kt`): the vowels and the chart as a grid, ゛, ゜, small
  ゃ ゅ ょ, small っ, katakana, ー, borrowed sounds. It shows once
  (#1118): until one of its set's kana has been practised
  (`KanaState.nextLesson`) or you've gone on from it, before its set
  (the `kana_lessons` value, `KanaState.lessonsSeen`). The vowels' lesson is set 1's intro too: each
  vowel's row has its example word, and it goes straight to practice. A set's intro opens with its row's rule,
  worked out from the chart (`KanaCourse.introLine`: "The s row: s + each
  vowel, except し, said shi."), and ends with the worst lookalikes, each
  told apart on the later kana's set whatever row the other is in
  (`KanaLooks.notesFor`; Daniel, 2026-10-20: ぬ and め, ね and れ, る and ろ).
  A mark's intro (っ, ッ, ー) has no such line, only its row ("っ · doubles
  the next sound"). っ and ー have just had their lesson, so their rows have
  no example either; ッ has none, so its row keeps "アレックス is arekkusu."
  (#1599, Lesson Planner). Even the row said again what the page had just
  said, so っ's and ー's lessons are their set's intro, as the vowels' is, and
  go straight to practice, unless that day's intro has news of its own
  (`KanaLesson.isSetIntro`, #1669). A lesson page shows only the sounds its
  own day brings in, ending with a short line that more come later (#1689):
  the borrowed sounds' page is its set's intro too (fa, fi, fe, fo and vu,
  "More borrowed sounds come later."), ゛'s shows the k row only, and small
  ゃ ゅ ょ's the き and し rows, with きょう and きよう.
  Katakana's sets also set a katakana beside the hiragana it looks like and
  sounds the same as ("Both ka: カ is か without its last stroke", ヘ and へ,
  ベ and べ; #1375), as the katakana lesson's pairs do; the box's line that
  lookalikes come up as wrong answers says so only of the ones that sound
  different (`KanaLookNote.sameSound`).
  A katakana's row in a set's intro likens it to its hiragana once that's
  met ("ア · a, said like あ"), and ゛ and ゜ named in a line are drawn at kana
  size.
- Chapters don't stop to teach kana (#1147, Lesson Planner's chart plan):
  the chapter kana previews are gone, so kana come in one order, the
  course's, and a kana you haven't reached in practice has romaji over it
  in the stories until its row comes up (katakana from the second week). A preview's kana from before then stay started.
- No kana gating. Stories show romaji (Hepburn without macrons: koohii,
  kon'ya; the particles は and へ as wa and e, from the tokenizer's
  pronunciation, `ReadingWord.particles`; in its word's colour, indigo
  over new grammar) over kana not practised yet; it goes after a kana's
  first drill. Furigana over a kanji turns to romaji as a whole if any of
  its kana is unread; kana written out get romaji only over the ones not
  practised, never the kana beside them (#1172, #1176). An unread small っ
  shares its romaji with the kana after it only when that one is unread too
  ("cchi" over っち); before a kana you can read it has its doubling alone,
  "c" over っ. A combination (きゃ) is one sound, all romaji or none. A
  review card's front follows the same rule over the word itself, its
  kanji's romaji shown or hidden with their furigana, and the whole reading
  ("kirei") is only on the answer side. A list's first-line previews (the
  Read tab's cards and rows, a story page's chapters) go by one rule for
  every card on a day, not by each line's kana (#1949, Lesson Planner): a
  romaji line under every one while any hiragana is still to be practised,
  none once every hiragana has been, katakana or not (core
  `previewsShowRomaji`); the reader keeps its own romaji over each kana.
  The word pane and the review card's
  answer show romaji while a kana isn't Clear; in the pane a changed form's follows its dictionary
  form's, "ku · ru → ki · ta" (one line or just "ki · ta"), and a grammar
  point's pattern has romaji over it (#244). So has the Japanese in
  Home's lesson card title, as the lesson's header does (#1113), and so
  have the reader's line naming the chapter's grammar and Home's Recent
  chips, words and grammar. A grammar title's kanji stay bare (#1174); a
  Recent word's kanji have their furigana as the reader gives a word of
  that mastery (`Furigana.shows`, a card's hold included; kanji side by
  side as one run, がっこう over 学校) and romaji over the kana not practised,
  both from the reader's own rules (`Headword.chip`, `romajiPieces`, #1290). A は or へ
  those titles name on its own reads wa or e, as the particle is said.
  A Recent grammar chip is its pattern alone, no English under it (Daniel,
  #2099); a screen reader still says both (#1381).
  The first chapter you open that uses
  を, a small っ, or は or へ as a particle, while that kana isn't Clear,
  adds a one-line 注 note after the paragraph it's first in ("は is ha; as
  a particle it's said wa."), unless the chapter's own note says it
  (core `KanaNotes`, #182), or, for は and を, the lesson you read just
  before the chapter did (#1466). し, ち and つ have none: their set's intro
  already says "except し, said shi" (#1317). Each shows in that one chapter only (the
  `kana_notes` value); chapters read before it count as having shown them.
- Setup asks Both / Hiragana only / Neither, with none picked: Next
  waits for an answer, so the level page is never skipped unasked
  (#656). Unset (older installs) is Both. Settings has the same row, worded "Kana you already read: Neither" (older installs: Both), with "Change it to skip practice for a script you already read." under it for Neither and Hiragana only, none for Both (W5). It shows what you read now, from your kana progress, not only what setup was told (#2051, `KanaState.reads`, never stored): Neither reads "Hiragana only" once every hiragana set has been clear (kept by the `hiragana_clear_day` value, so a missed check doesn't flip it back; its Neither chip goes, and tapping the selected chip saves nothing), with "If you already read katakana, change it to Both to skip its practice." under it, and while every hiragana is practised but not all clear (when previews' romaji has gone, #1949, core `KanaState.hiraganaPractised` beside `hiraganaClear`) the row gets a progress line above its label, "Hiragana: all practiced, 99 of 105 clear" (what the app has seen; the label and chips are what you claim, and the chips stay in every state with Both always pickable, the selected one never less than your progress) (`hiraganaProgress`); a course finished before `hiragana_clear_day` existed counts as cleared by `kana_clear_day`; once the course is done the row goes, as there's nothing left to change (the level row shows, #1988). Switching it to Neither or Hiragana only there clears the level, as setup saves none for them (`Setup.asksLevel`; one who has finished the kana course keeps it). The
  Kana page says what's to come (core `KanaKnown.plan`, #1431): for Neither,
  about 15, about 10, then up to about 8 new kana a day (what a daily learner
  really gets, not the allowances below, #1554), with ついに; for Hiragana only,
  katakana, about 5 to 8 a day, with ユキ, and its katakana lesson doesn't
  say "Again". Unless Both, setup skips the Level page
  (they start from the first story, no JLPT level) and the Direction page;
  the reader's Direction row always shows (#2200), but Vertical can't be picked until every kana is Clear (and, below, the N5 stories are done), with a line under it saying which, and the gear marks it new once it opens. Once they've all been Clear,
  it stays, whatever a later check does (`Repository.verticalAllowed`).
  Reading is across until the N5 stories are done, too (#2194): the row
  shows to every learner, kana done or not (#2200), but Vertical is greyed with "Vertical reading opens after the N5
  stories" under it ("Opens after the N5 stories" at large text, and on the
  option for TalkBack), drawn as the app's "not yet", a dashed outline in
  muted ink, and isn't marked new (core `VerticalReading`,
  `Repository.verticalOpen`, the foundation done as the library counts it,
  `pastFoundation`, noted where a chapter opens or finishes). Once open it
  stays open (the `vertical_open` value): a foundation chapter an update adds,
  or a lower level, never closes it. A saved Vertical isn't erased: it's read
  across until then and comes back after. A learner placed at N4 or harder in
  setup or Settings has it at once, and setup's Direction page shows only for
  them (a page whose other choice is greyed is only a tap, #1862).
- Kana prologue (#184, 2026-12-03): a Neither learner starts with five
  warm-ups (`tools/stories/series/kana-prologue`, a `prologue` story),
  one per set: the vowels, then the か, さ, た and な rows. Opening one runs
  its row's lesson and practice (with any checks due first), then its few
  lines in kana. Their words never become cards or count as new; the
  stories bring them back. Their word pane is cut down (#604): the word,
  its romaji, the speaker, the one sense its line uses (a warm-up's own
  `senses` pin, たかい "expensive") and "Full entry →"; no "also …", no
  "New" or other status line, no other senses. Each sentence has its English on a
  quiet line under it, so they're always set horizontally; from Arrival on
  it's a hold away, as before. Warm-up 1 opens its first word's pane on its
  own, with "Tap any word to see what it means.", until you've tapped a word
  yourself (the `word_tapped` value; JWJ Lesson Planner, #843). At large text that instruction is at the top of the pane, above the word, as at the foot it was below the fold (#1509). Home leads with the next unread warm-up, ahead
  of kana practice, until all five are read; any can be left for another
  day. Three are a day (#1147, Daniel chose the soft stop): with three
  warm-ups read today, Home's card says "Good for today · Warm-up 4
  tomorrow" with a 済 and the quick check's time, and "or one more
  warm-up" under it; a warm-up's end page has "Good for today" (Home) as
  its button and "One more warm-up" as a quiet link (core
  `Suggest.warmUpsDone`). The Read tab shows the stop too, whenever Home's
  card does: a card in Home's words with "One more warm-up", over the path's
  stories, greyed (#1777, `Repository.warmUpStop`).
  While that holds and a check leads the card, its
  "or" line is "or one more warm-up" too, not "or read Warm-up 4 first",
  with the stop's own warning past the allowance and ceiling (#1225). Both give a reason to stop, with the new kana
  today really brought: "15 new kana is enough for one day. They'll stick
  better after a night's sleep." (#1175). Today's new kana at the day's
  allowance (below) or past it make it "Good for today" too, after however
  few warm-ups (#1198). Only past it, not at it as day one's three warm-ups
  are, does the line add "Each new kana adds checks over the next few
  days.", and the end page then drops its own "checks them again" sentence
  (#1228, `KanaState.stopOffer`); at twice it, there's no one more warm-up
  and the line ends "More come tomorrow.". Read past the fifth, the stop
  holds for Arrival 1 on a day that read any warm-up (#1597), warning of
  checks by the same rule with no row left to add (#1638): Home's card
  is "Good for today · Arrival 1 tomorrow" with "or read Arrival 1 now", and
  the end page's Next ("Next story: Arrival") is an outlined button under
  Good for today, as at the new-word stop (`Suggest.warmUpsDone`). Nothing is
  blocked, and a check due that evening leads the card. Day 2 is warm-ups 4 and 5, then Arrival 1; while checks
  are due, its card is "Kana check, then Warm-up 4" over the kana and time
  as the other kana cards give them ("15 kana to check, 5 new · About 4
  minutes", in place of the story's line, #1226). Everyone else never sees them, and the main path doesn't depend on
  them (the solver runs without them).
- Kana practice lives on the Review tab: a Kana section above Today, and
  Start studying runs due kana first, then the cards. Home's Next card
  offers it first while kana are due, as one sitting with one time (#842)
  and the kana it asks (#1198): "Today's practice · Kana, then 34 word cards ·
  20 kana to check · About 5 minutes", so a day of checks after a big day of new
  kana isn't a surprise; it goes on to the cards only once a chapter is read
  today (reading first, under Pace, #1412), and before then it's "Kana
  practice" alone, its "or" line the chapter;
  the time counting the cards the tap goes on to (core
  `Suggest.sittingMinutes`) at your own pace: the mean gap between your
  answers in a sitting over the last 14 days (gaps over a minute and the one
  before a kana's first answer, its set's pages, left out; the mean, as the
  median left out the slow answers a sitting adds up, #1321) and the share
  you missed (core `SittingPace`, #927; a word just met's misses before
  its first Right apart from the rest, each leaning on the other, as a
  returning learner who missed 2 in 3 of those and 1 in 8 of the rest saw
  19 minutes for 14, #1782), each starting from 4.6 s a kana
  question (5 s more to read a missed one's answer, 1 in 8), 10 s a card
  answer (5 s more for a Wrong) and 1 in 8 missed, worth 5 answers, and a
  minute for each new set's pages, which aren't measured (#1321: 7 s and
  30 s were the scenario runs' own taps). It counts every answer the
  sitting asks (#1114): a word started yesterday at each learning step
  (about 2.4 answers), a miss's retry, a new kana's three rights; the
  card still says words, so "12 words" is about 29 answers' time,
  or just "Kana" under "Kana practice" with no
  cards; its "or" line names the chapter to read instead with its story
  ("or read Arrival 9 first"). The Review tab's Kana section and Today
  have the counts too. Within a sitting, kana due for a check
  always come before a new set and its lesson (2026-12-03, #92: a comeback
  after days off warms up on what's slipping first). Its done page has
  one button, "Now 34 cards" when the sitting goes on to cards, else
  "Done", and at most one quiet link, "Learn 5 more kana" for the next set;
  the close button leaves early (#927). Today's
  new kana are at its top, under "New today", a chart row each, as their
  rows are often far down the chart (katakana comes in the stories' order),
  and the chart below opens on their script (#1434); it and the
  Dictionary's open on the same one (core `KanaState.chartScript`, #1990):
  today's new kana's, else the script whose turn today is. That link is only on the done page
  of the sitting that brought in the day's new kana, once no more of
  today's sets are left, drawn as small underlined text, not a button;
  a later check's done page and the extra set's own don't offer it (#1173,
  Lesson Planner; core `KanaState.extraNew`). A day's allowance of new kana
  is 15 on a learner's first day of kana, 12 on the second, then 8
  (`KanaRules.allowance`, JWJ Orchestrator, #1198), and 8 from a hiragana
  reader's first katakana day, as setup's "about 5 to 8" says (#1989,
  Lesson Planner): at exactly it, as day
  3's ら and わ rows make 8, the link's line only informs, "That's today's 8
  new kana. 5 more adds checks over the next few days." (Lesson Planner,
  #1435); past it, every offer of
  more (that link, one more warm-up) says how many new kana you've learned
  today and that each one adds checks over the next few days; one that would
  take the day past twice it (30, 24, 16) isn't made, and a line says more
  come tomorrow (`KanaState.offer`; the warm-up stop says nothing of checks
  until today's are past the allowance, above). No ceiling on the Read tab: a warm-up
  can still be opened there. Its header's "8 new" counts every new kana
  the sitting will bring, sets it only comes to later too, as Home's card
  does (#1641; core `SittingPlan.heldNew`). The sitting has one progress cue,
  a thin line and "12 of about 50" under the counts, through its kana and
  on through the word cards after them (core `SittingProgress`, #1118): the
  answers given of those plus the fewest still to give
  (`KanaSession.asksLeft`, `StudySession.asksLeft`, a held set's), so a
  miss makes the total grow and the line waits, never going back; TalkBack
  says each quarter passed once. The Dictionary has a Kana chart tab.
  The chart's tiles differ by more than colour (#1670): not started is an
  empty dashed outline, learning an ochre tile, new today a vermilion one,
  clear a pine tile with a ✓; the legend draws the same small tiles, and
  TalkBack says each tile's state (app `KanaTileLook`).
- Each kana has a Fish clip, recorded once in the narrator's voice and
  committed in `app/src/main/assets/audio` (`Recordings.kana`), so kana
  practice works offline from the first launch. They aren't recorded again,
  and there's no tooling for them (Daniel, 2026-10-20).
- The kana lessons can be read again (#1127): the chart has a folded
  "Hiragana lessons" / "Katakana lessons" row listing that script's, each
  opening the lesson's own page with Back in place of Continue or practice.
  All are listed, seen or not. Reading one saves nothing, so a set still
  shows its lesson the first time.

Other features (all shipped):

- Chapter descriptions and pictures (#2187, `docs/art/thumbnail-placement.md`): a chapter's
  `description` shows in the reader's pane at its start (beside its picture at 1.0, alone at large
  text; a story's premise does its job on a first chapter's first read), in the finish page's pane
  for Next ("Tomorrow" at the day's stop; none when Next is held), under Home's card where it offers a
  chapter, and on a story page's current row. Pictures (a chapter's thumbnail, a story's cover, by id
  from core `ChapterArt`) show at text size 1.0 only, and only where their file is in the app: a slot
  with none is left out, not kept empty, which is known on the first frame, so nothing moves; a locked
  chapter has no description and a blank tile.
- Dictionary search keeps its field fixed and the level and status filters are the results list's first item, so at large text they scroll away; with the keyboard up at large text, new results start below them (#954).
- Dictionary search and word pages; non-JLPT words show as "Other". Once a
  chapter you've read has a word, its search row leads with the sense the
  stories pin, then the first in a quieter colour ("good night · also
  holiday; day off; absence", #363); before that it shows the first sense.
  The word page keeps the dictionary's order.
- JLPT levels (the seal on cards, word and kanji pages, "N3" in the
  reader's pane) show only once a reading level is picked in setup or
  Settings (#90): to a beginner with no JLPT plans they're jargon. So does
  the Stats page's "Words by level" (#610). The Dictionary's level filters
  stay. Meanings are numbered 1 2 3.
- Kanji pages, not kanji cards (Daniel, 2026-10-13): meanings, on and kun
  readings (the ones your words use in red), animated stroke order
  (KanjiVG), JLPT level, your words written with it and more words to
  learn. Linked from the word page and dictionary
  search. Kanji have no mastery or stats of their own; Daniel saw no use
  for them without kanji cards.
- First-run setup: "Which level can you already read?" (None, N5..N1,
  with what the pick does right under it and what each level means below
  that, #1185), the
  reading direction (horizontal or vertical, with furigana samples and a note
  on 縦書き; sets the reader menu's Direction, Daniel 2026-10-19; only for a
  level of N4 or harder, #2194) and an
  optional reminder time; all can change later. No page is only a tap
  (#1862): the welcome heads the Kana page and the reminder is at the foot
  of the last page, so Neither and Hiragana only are one page (their kana,
  then Start), and Start takes a Neither learner straight into Warm-up 1's
  lesson, Back going Home (`AppViewModel.firstWarmUp`). A level
  pre-fills mastery (`ReadLevel`, Daniel 2026-10-17): the chosen level's
  words at mastery 50 (15-day stability), one level easier 70 (30 days),
  two easier 90 days, three or more 365 days. First reviews trickle in, as
  setup's "now and then" promises (#325): at most about 10 a day (#793), over at
  least 30 days and never less than the longest stability (N5 about ten
  weeks, N1 about two years), evenly, your own level's words first, then
  the easier levels, each most frequent first (`ReadLevel.firstDays`).
  A filled word's first answer settles it (core `FillStatus`, the
  `fill_status` table, #793): Right, it's confirmed known, its stability
  goes to at least 29 days (mastery 69, still known; `Reviewer.provesKnown`,
  #539) and it leaves reviews for good, with no English → Japanese card;
  reading still moves its mastery. Wrong, it's an ordinary card, as a story
  word's, from then on. A finished chapter makes a filled word ordinary
  when you looked it up there or the chapter brings it in (the first
  chapter in path order to use it, which would teach it to a learner with
  no level); one only used there stays as it was (a read still counts,
  #347, but keeps its first review's day). A word looked up there whose
  review is further off has it tomorrow. A filled word's first review,
  until it's answered, waits on a daily budget of 25 cards (core
  `ReviewBudget`, #751) even once ordinary: story words' reviews, learning
  cards, story English → Japanese cards and answered ordinary cards come
  first and keep their schedule; the fill's first reviews take what they
  leave plus a floor of 5 (#793), worked out when the day begins (the
  `review_budget` value) so answering doesn't bring more in. A day with
  fill waiting is about 30 cards, a heavy reader's more; what the fill
  can't take waits for the next day, never overdue. Only an ordinary
  filled word has an English → Japanese card (`Reviewer.meet`), and those
  join reviews only once the fill's first reviews are all in, at most 5
  new a day (`ReadLevel.NEW_PRODUCTION_PER_DAY`, #400) within the fill's
  room (`ReviewBudget.productionCap`): each runs its own ladder for weeks,
  and even one a day ran an N5 reader's fourth week past 30 (core
  `FillLoadTest`, a seeded month at three chapters a day). Raising the
  level never takes over a word a story started or an ordinary filled
  word (#793). Fills from before this were spread again once
  (`ProgressStore.respreadLevelFill`, the `level_spread` value), only cards
  never answered or read since. Words already higher keep their
  progress. Raising the level in Settings asks first; lowering changes
  nothing. After each app update, words and grammar topics that joined your
  level's lists since are filled in the same way, adding only
  (`Repository.catchUpReadLevel`, #318, #362); a word that joined
  which a story started is marked known too, its reviews kept, unless
  suspended or already as far (`ReadLevel.takenOver`, #1216). Counters
  the JLPT lists leave out or rate too hard (人 にん, 年 ねん, 分 ふん)
  and ない are N5 by `overrides.csv`, and every common number word (a
  number or 何 before one of them, read as the counter is: 九月, 二回,
  五本; Jiten's top 50,000) is N5 by a rule in the dictionary build
  (`COUNTERS`, #1216). Each is recorded once
  covered (`level_words`, `level_topics`), so one you reset later stays
  reset. Today grammar has no reset of its own; only erasing all data
  clears it. No random mastery jitter. A known filled word that a chapter
  makes ordinary again keeps the schedule its Right answer gave it, 29 to
  58 days on (`Reviewer.KNOWN_SPREAD`, #545); story words never jump.
- Reader word pane: "I forgot this" on words with a review card (not on
  grammar pages), shown as "✓ Forgot" with Undo once tapped; each gives one
  Wrong review when the story is finished. Tapping a word never counts as
  wrong (Daniel: checking conjugations and accidental taps shouldn't
  punish). No burning of words; FSRS long intervals handle mature words.
  At large text (system scale 1.3 and up) the pane's height is the same, so
  its order changes: the word, reading and speaker on one row, the first
  meaning right under it, then "Full entry →", the status line (with "I
  forgot this"), sounds, grammar and the other meanings, which scroll (#953).
  At normal size the order is as before. The pane is always shown, one
  height on a story's pages, the finish stamp's, the summary and a grammar
  page, so a page turn never moves anything (Daniel, 2026-12-04, #2137);
  on the stamp's page and the summary it's blank unless a menu is open. It's
  never made smaller for a short phone (Daniel, 2026-12-13, ending #1576's
  30% cap; small phones aren't a target), its card scrolling inside; at large
  text a page's top and bottom margins are still halved.
  The pane's word is never broken inside (#1980: お願いしま over す): where its
  reading doesn't fit beside it, the reading and speaker go under it, and a
  word too wide for the line shrinks, to no less than 14 dp, its reading's
  size at 1.0 (`WholeHeadword`; `WholeHeadwordBundledTest` lays out the
  foundation's widest, あけましておめでとうございます, at 1.0 and 2.0 on a
  360 dp phone). The pane's height is fixed, so the page never moves.
- Daily reminder has **no default time**; the user picks one, in the app's
  own sheet, not Android's clock face (#1837): six common times a tap each,
  hour and 5-minute steppers and AM / PM, on the phone's 12- or 24-hour
  clock (core `ReminderClock`). Don't request
  notification permission until they turn it on. With the reminder on and
  notifications off, Settings says so and links to the app's notification
  settings (2026-10-19).
- "Report a problem" (#2098): a flag in quiet ink on Home (beside the gear), the review card (beside Close, apart from Undo, #2130) and the
  reader: at the right of the reading-aloud bar for a chapter, its word pane and a lesson, so it takes nothing from
  the chapter title (`ChapterTitleTest`'s header), and in the gear's place on the end page. It opens a prefilled GitHub new-issue page in the browser
  (core `Feedback`), in the default browser, never the GitHub app. Where you were goes in the plain `body=` param, as a
  "What's wrong?" heading to type under and a code block (app version and commit, screen, story, chapter, page and line
  with its text, the open word with its reading and sense, the lesson and the chapter it leads into, or the card, the
  learner's study day and kana setting): the first reports from a phone lost an issue form's fields (#2137, #2138,
  #2130). The label comes from `.github/ISSUE_TEMPLATE/report.md`, as GitHub adds a template's labels for anyone while a
  `labels=` param answers 404 to someone who can't label; `feedback.yml` is the form for filing by hand.
  The page is the reader's counter's own (`pageNumbers`, #2130); the Finish page says "Screen: Finish page" with no page
  or line, and a lesson, which has no pages, lists the parts on screen (app `LessonSeen`). The flag alone read like "mark
  for later", so holding it says "Report a problem" in a toast.
  No token, no network call. The URL stays under 8,000 characters: the line text and sense are cut, never the location.
- Manual backup/restore only (`jiwajiwa-<date>.jstudy`, a copy of the progress
  DB). No automatic backups. Settings shows the last save's date, kept in
  the `backup` shared preferences so a restore doesn't turn it back.
- Settings has a reset button that erases all user data.
- Tabs (Daniel, 2026-10-17): Home, Read (the stories), Review, Dictionary.
  Settings opens from a gear on Home; it's rarely needed. The Review tab
  has today's counts (with none left, "Done for today" and its 済 only once
  something's been answered that day, else "Nothing due yet", #1188), the
  review heatmap (a calendar, a row a week, Monday first as Home's streak, the latest 6 weeks at most, filling the row, #1778, #1807; its line counts word answers, not cards, and kana and
  reading with no number: "13 answers and some reading today", "Some kana
  today", "Nothing studied today"; #1227, #1250), a link to the Stats page
  (recall, forecast, per-level progress) and Start studying, with the word
  cards due as a badge on the tab; kana are never added in, and while
  only kana wait it's a dot (app `TabBadge`, #927), lit only by a kana check
  due now: new kana and a check later today aren't a review, so day 1 has
  none (core `KanaCounts.checkDue`, #1859). Its page never shows a
  half line over its button: a line the fold would cut waits below it, under
  a quiet "More below ↓" (app `FoldColumn`, `wholeAtFold`, #1732). Its "Word reviews coming up" and the Stats
  forecast count every card a day would open with, new English → Japanese
  cards and the budget too, so "48 tomorrow" is tomorrow's queue once
  today's is done (#752). Kana checks aren't in it, as they turn on how you
  answer tonight and the daily cap, so the heading says words (#1197).
  Before any word is started it says reviews
  start after your first story, with "Read your first story" in place of
  Study more (2026-10-19). While kana wait too, the button says Practice
  kana, the line is "Word reviews start after your first story" in ordinary
  text. The forecast is left out until a word is started, whatever the kana
  state (#1400), and Study days and Stats until a second study day has a
  mark, as one square alone looks broken (#603, #1400). Warm-ups add no words, so for
  a learner with them these lines and Home's empty Words box name the
  chapter after them ("Word reviews start after Arrival 1"), and once all five
  are read the button is "Read Arrival 1" and opens it (#1112). Before
  that, once any warm-up is read, it names and opens the next ("Read
  Warm-up 2", `Summary.nextWarmUp`, #1229). When Home says that one is for
  tomorrow (the day's soft stop), there's no main button: "Good for today ·
  Warm-up 4 tomorrow" heads the tab under a 済, as the day's state does on
  later days ("Done for now"; #1857, `beforeFirstHeading`), with "Word
  reviews start after Arrival 1" and its line under it, then Home's reason
  and a quiet "One more warm-up" while it's offered. While Home's card leads with a warm-up
  (day 1's Warm-up 1, or "Kana check, then Warm-up 4"), the tab's button
  opens it and says the same, "Read Warm-up 1", not Practice kana (#1779,
  `Summary.warmUpLead`). The next kana check is given one way everywhere,
  with its time, "A quick kana check at 12:02 PM": here, on Home and on the
  done pages (#1776, `kanaCheckLine`); the Review tab says it once, in its
  Kana section, not again under Done for now (#1856). Anyone who
  learns kana here reads "Word reviews", whether or not any are waiting:
  "Reviews" alone would deny the kana ones (`Summary.learnsKana`, #1197).
  Before the day's first chapter the tab says why its cards wait, "Reading
  comes first today. These cards are best after reading.", or with the "Practice kana"
  button under it "Kana and reading come first today. These cards are best
  after reading." (`readsFirstLine`, UX's days 15-28 pass, W2).
- Home (Daniel, 2026-10-17, layout "Journal"): one next-step card with a
  quiet blue "or ..." line under it (`core/Home.kt` `Suggest`): reviews
  first with a backlog (`Pace.backlog`, below; "Catch up on reviews" only
  when some were due before yesterday, its line "43 due, some from earlier" ("1 due, from earlier"),
  as "43 due today" under it disagreed, W4; else "Today's reviews", #325); else the chapter you left
  part way, or the next one in the story you read last, branch or not.
  A library chapter opened and left before any chapter of its story is
  read is a look, not a start: it doesn't lead, isn't the story you read
  last, and is tried after every other library story (#952). The main line
  is always one of the card's two picks (core `Suggest.alongside`,
  `carriesOn`): under a library story, the "or" line names the main line's
  next ("or read Spring Again 11"); under the main line, the library
  story you looked into ("or finish The Umbrella Thief 1"), else the one
  you read last while it has more, in place of "or review N due" and any
  "New story". With no chapter
  left part way or story read last to go on with, it's an open main-line story before a branch (a library story, or one that
  follows a chapter; `StoryCatalog.isBranch`), library stories in the
  library's order for you after any core story (`Library.rank`, #707), as a chapter's end page
  does for "Next story:" (#516); a story with
  nothing new (no words, grammar or kana) in any chapter it has left is
  passed over for the first on the path with something; one with something
  new further on keeps its next chapter, never skipping within a story
  (#293, #282), and so does one you've started with at most two chapters
  left, to finish its arc (#344). A story passed over that way, every
  chapter it has left with nothing to learn (`SeriesEntry.passedOver`),
  counts as done for whatever waits on its chapters being read (the
  foundation's end, the path's end on the end page, a library story's
  `from` and its scene, "Follows …"; `SeriesEntry.done`, `doneChapters`,
  #1294), so a level entrant isn't held up by chapters Home never offers;
  they stay unread and readable from the story's page. Once counted, a
  chapter stays done (`ChapterEntry.keptDone`, the `chapters_passed_over`
  value), so a reset word never locks what it opened. A chapter the stories add behind where
  you'd read to (The stalls, between chapters already read) leads once as
  "New chapter · Just added to …", and the Read tab's story card says so
  if Home hasn't (core `AddedChapters`, the `chapters_listed` value; #374).
  So do chapters added after a story's last one once you'd read it (Sora's
  First Term grew from one chapter to eight): its first open one leads once
  as "New chapters · Sora's First Term continues", and all of them are
  recorded then (`AddedChapters.appended`); with every word known, even
  at your level, it's "… continues · Easy read" (#430). Chapters added to the end of a
  story you hadn't finished come in order and are never called new.
  A chapter of one story listed inside another never counts, as
  it's often skipped, unless it was moved there and the move is declared:
  `moved` in the story's `story.json`, with when it shipped, which whoever
  moves a chapter must add for it to be marked (#570). Someone who'd passed
  the story by then (read, before that time, a later chapter of it or of a
  story that follows past it) sees "New chapter · … · Added to Arrival"
  when Home's card offers it, and "Chapter 15 was added" on the Read
  tab, until it's read. While it's all that's unread in its story, the line
  under the Read tab's path bar says "A chapter was added to Arrival", not
  "Now in Arrival" (#581). It changes nothing about what's
  offered, and the end page's Next keeps its label. That line names the
  story Home's card is on, else the one you're reading (left part way,
  else read last), so a "Nothing new" library chapter or reviews on Home
  don't move it to the first unfinished story on the path (#875).
  At the day's soft stop before the chapter you're on, by the end page's
  rule (`Pace.today`, #1529, below), it's reviews if any are due, else "Good
  for today" with a
  grained 済 and no button, naming tomorrow's chapter ("Good for today ·
  Kenta's Village 6 tomorrow"), as the end page's Good for today said one
  tap before (#1528); an open chapter with nothing new is then the quiet
  line under either card: under the reviews "or read the story “The Wait” · Easy
  read", under Good for today "Time left? The story “The Wait” has no new words."
  (#1634, below). Read's "Next on your path" leads with the chapter you're
  on there, as the end page's Next does, not that easy read (#1662: at the
  foundation's end it put The Wait over The Letter). With no open chapter to stop before, an
  open chapter with nothing new leads; then reviews alone; then "Done for
  today" ("Done for now" and the time while today's new kana still have
  their quick check to come, there and wherever a session ends, #301). With every
  chapter read and nothing due, "Read again" suggests the read chapter
  with the most words reading would review, else the one read longest ago
  (2026-10-19). The reviews card's line says today's reviews and how many
  wait past the review limit ("200 today · 512 more past today's limit",
  the one name every line gives them, core `overLimitCount`, #1889). Either
  reviews card ends its line with about how long today's take ("52 due
  today · About 12 minutes", #1547): the kana card's estimate (core
  `SittingPace`), every answer a card takes counted. Under a chapter that
  leads, the "or" line naming the reviews gives the same time ("or review 25
  due · About 3 minutes", #1659), so a learner with no kana card still sees it.
  Where the sitting would take learning cards ahead (the words just read),
  Home's card, that line and the end page's Review button count them as the
  sitting's header does: "Review 9 cards", the header's "6 due now, plus 3
  coming due…" under its 9 (core `reviewCards`, #1681); all due, it's "6 due".
  The Review tab's Today and its badge count the same cards (core
  `sittingCards`, #1696): "9 cards", Learning with the 3 in it, and the
  header's line under the count. All of them count every learning card the
  sitting holds, one due later today too, so each says the sitting's length,
  and Home's minutes count it as well; kana practice's "Now 9 cards" too
  (#1705). The pile (`Pace.pile`) is still timed on the next few minutes'
  only, so the count moves no decision.
  Its "or" line names a chapter with its story, "or keep reading Arrival
  9", or "or start The Letter 1" with none of that story read or left part
  way (#1485).
  A library story is named there (core `BranchMention`, #493, #711, #937),
  "or New story: Grandma's Eightieth · Everyday", with its first genre:
  the library's best pick it hasn't named this round (`openLibrary`, core `Library.offers`), with its
  first chapter open and none started, written for the library (not set
  in the foundation), and before the foundation's end only the early
  tier. Only a
  reading card names it (not "Nothing new", reviews, done or kana
  practice) and only when the "or" line names no other story's chapter
  and no review is due: while any is, the line stays "or review N due",
  and the story comes once they're done (Orchestrator, #937). It's the
  same story for the rest of that study
  day or until it's started (nothing takes its place that day, and a
  shift in the ranking doesn't change it). Each day names the next one not
  named this round, and once every open one has had a day the round
  starts again from the top pick, but never with the story it named last
  while another is open; `branch_mention` records only stories Home named
  (#937). Under the card: a
  Mon–Sun streak (of study days, above; arrows go back a week at a time), the words graph (seen, known
  and mastered as nested bands, 30 days or all, never starting before the
  first study day (#1641), replayed from the review
  log by `WordHistory`; a word counts from the day it was started, but
  imported only from the day it's first
  answered or read here, and filled in by reading level only from the day
  it's first answered, as reading shows hundreds of them, so a fill isn't
  the week's progress, #189, #1187; each total's gain is over the last
  seven days and says so, "+22 in 7 days", as "this week" read as the
  streak's Mon–Sun week above it, #1452; a
  quiet line under the totals says how many are waiting: "Plus 675 from
  your N5 level", "Plus 40 imported"), then "Recent": the week's new words from stories or marked known by hand (vermilion;
  imported and level-filled words stay out) and grammar topics
  (indigo) in one row, newest first, every topic kept (`Recent.pick`), with
  a "N of M grammar" link to the Grammar list. Before any word is started, the
  kana practised are the progress (#1447): the Words box says "15 kana so
  far" over "Words start with Arrival 1.", and Recent has the week's kana
  as chips in plain ink (vermilion is for words, indigo for grammar), the
  row one button to the Kana chart (core `KanaState.met`, #1574); both give
  way to words. A chapter left part way reopens on the page
  with the first word of the page you left (the `reader_place` value), however the pages
  fall now; the finish stamp's page is never saved as the place. Changing
the text size, font or direction mid-chapter, in the reader or on the phone,
shows the page with that word too, and never the stamp unless you were on it
(#1526; app `StoryPager`'s place, which only a page turn moves).
- Renshuu import: takes the higher of the two masteries per word, skips
  suspended words, never stores the Renshuu key. Renshuu's `edict_ent` is
  the JMdict id, which is jstudy's word id. Entries without one (kana,
  する verbs, phrases, names) are skipped on purpose.
- Reading aloud (Daniel, 2026-10-18): a slim bar under the reader (speed
  on the left, play in the middle) reads the story a sentence at a time,
  each sentence playing on into the next. No skip buttons: tapping a word while it plays moves there.
  Play starts at the tapped word's sentence (washed lightly behind the
  tapped word's tint), else where it paused, else the page showing. An ink
  line follows the word being said, and the page turns itself. Each of the cast
  has their own voice. Speed opens in the pane like the reader settings.
  Word cards and word pages have a speaker button that says the word's
  reading with the phone's text-to-speech.
- Recorded story audio (Daniel, 2026-10-19; moved off the repo 2026-10-20):
  sentences are recorded with Fish Audio and the clips live in a
  DigitalOcean Spaces bucket, not the repo, served from its CDN. Each clip
  is named by a hash of the model, voice and sentence (core `Recordings`),
  so the app finds a line's clip from its text, with no list of clips, and
  only new or changed sentences are recorded. The voices are in
  `tools/stories/voices.json`: the model, the narrator, each of the cast by
  name and one for each kind of voice for unnamed speakers; a story's
  `story.json` may set its own `narrator`. The "Record story audio" workflow
  is run by hand only (Daniel, 2026-12-13: recording waits for the final
  foundation text, and Fish Audio isn't topped up until then), records what
  the bucket lacks and uploads it (`FISH_API_KEY`,
  `SPACES_ACCESS_KEY_ID`, `SPACES_SECRET_ACCESS_KEY` secrets, `SPACES_BUCKET`
  and `SPACES_REGION` variables; stops over $5 unless given a higher
  limit). Old clips stay in the bucket for older app versions.
  Each voice is measured once and played at a gain from `levels.json`
  (Daniel, 2026-10-19: per voice, not per clip, so shouts stay loud), which
  lives in the bucket too: CI builds download it into `tools/stories`.
  The app downloads a chapter's clips when it opens (`audio/Clips.kt`, kept
  in the app's files), the next chapter's when one ends, and waits a few
  seconds for a line's clip before the phone reads it. It doesn't ask on
  mobile data: a chapter's clips are under 1 MB (Daniel, 2026-10-20). A missing clip (not recorded,
  offline) is never an error: the phone's voice reads the line.
  A line with no clip is read by the phone's voice (`voice` and `pitch` in
  `meets`, unnamed speakers by `Voices.forLabel`); there's no voice picker.
- Claude-written stories, and the story server they went through, were
  removed (Daniel, 2026-10-15); they may be rebuilt later. Stories are the
  bundled ones only. Tapping a word
  shows its meaning (and conjugation, when conjugated), plus any grammar
  point it's part of (`core/Grammar.kt`); particles and endings are tappable
  for their grammar alone. A word's grammar points are links in its
  conjugation line ("食べたい: ～たい want to ›"), each opening the point in
  the pane with a back link, followed by any conjugation label no point
  explains ("· past" in 切れちゃった); Daniel picked this over tabs,
  2026-10-17. A grammar point's example, and the Japanese in its note, have
  furigana and romaji as the reader gives them you (#1693): read by the
  story tools (`Lessons.pointRuns`, `_points` in `stories/read/`), drawn as
  a chapter's note is, the example breaking between words. The meaning opens in a
  pane fixed at the top of the reader, always visible with the story below
  it so it never covers the text (as in Yomu Yomu), not a popover. Long-pressing a word shows its sentence's English,
  bundled with the story. The pane and the end page's word lists
  head a word as the story wrote it (ついに, あっち), the pane with the
  dictionary's spelling after it when that has kanji ("also 遂に", but
  nothing beside あっち: あちら is a politer word; core `Headword`). Story
  words you haven't started join your reviews when you finish the story;
  the pane has no way to mark one known. Stories show a page at a time, swiping between
  pages (no scrolling); horizontal pages are top-aligned, vertical pages
  are centred and turn right to left. Its last page of text holds at least
  three lines or columns (half a page where a page holds fewer than six)
  wherever the page before can spare them: the two fold into one, or the
  page before gives it paragraphs, or breaks one after a sentence (core
  `Widows`, one rule for both directions; #1758, #2067, `LastPageTest`).
  Stories have no way to mark a deliberate short last page. The text ends with a 読了 seal stamp
  (`FinishStamp`, grained like the icon), always on a page of its own after
  the text (Daniel, 2026-10-20: bigger, and never tapped by mistake while
  reading). The last page of text has a "Finish ›" link by the page
  number that turns to it. The stamp starts as an empty dashed outline over "Finish"; tapping it
  stamps the seal in (a short drop, a haptic tick, a random 2 to 7° tilt;
  it just appears with animations off), then it
  marks the story read (timed from opening it) and puts the summary in
  the text's place, showing the
  read's stats (characters, share of words known, time, characters a
  minute), what it did for your words, and what to read next. A gear at the top right of the
  reader opens its settings in the pane: text size (four steps), font (Zen
  Kaku Gothic New by default, Zen Old Mincho serif, Zen Maru Gothic rounded)
  and horizontal or vertical (tategaki) text. They live only there, not in
  Settings, and fit the pane without scrolling.
  Across, a reading sits close over its kanji (#2170, Daniel): its baseline
  1.1 of the text's size above the text's (`READER_RUBY_RISE`), where its row
  had it float about half a character up. Only the reading moves, so lines,
  name rows and pages are as before; `ReaderRubyGapTest` holds every story's
  readings clear of their text, the line above and a speaker's name.
  Both layouts follow Japanese line-break rules (`core/Kinsoku.kt`,
  `VerticalText.kt`, `HorizontalText.kt`), and so do a chapter's notes, a
  grammar point's note and a lesson's summary and notes: no wrapped line
  starts with 。、！？」 or a small kana, the word before going down with it
  (core `NoteFlow`, #1838). A mark a note is about ("。 ends a sentence") is
  drawn in its own square on a faint tile, as on manuscript paper, not as
  bare punctuation.
  A story line never gets its own smaller type (#2022): a word too wide
  for its line (Sora's あけましておめでとうございます！) breaks inside at
  full size, between kana, never before a closing mark, a kanji with its
  furigana kept whole, never leaving one of its kana alone at the break
  (よろしくお願いし / ます), and only where no break between words would do
  (core `WideWords`;
  pages and the last-page rule count the wrapped lines, `LineFitTest`).
  Lessons still shrink such a word (`HorizontalText.shrink`).
- The app's own text is English. (Labels that turned Japanese as you
  mastered their words were removed on 2026-10-18.)
- Visual design is "Washi" (paper, ink, vermilion seal) with light, dark and
  auto themes. See `app/AGENTS.md`.

The app is named **Jiwa Jiwa** (app id `com.crispyumbrella.jiwajiwa`);
"jstudy" survives only in the repo, code packages and backup file extension.
Google Play holds the app signing key and the CI key is the upload key; see
`PRIVACY.md` and "Google Play" in the README. The first Play release goes to internal
testing.

Every bundled data source allows redistribution: word frequency comes from
Jiten (CC BY-SA 4.0), not JPDB, which has no licence. The dictionary database
is CC BY-SA 4.0, and the EDRDG licence requires regular JMdict updates
(`.github/workflows/update-dictionary.yml`). New data sources must have a
licence that allows this.

Story path (Daniel, 2026-10-14; chapters since 2026-10-15; merged into main 2026-10-17):

- New words and grammar come from the path instead of reviews.
  Reviews and the home count no longer introduce words; only
  unlocked production cards are new there.
- The path (`stories/path.json` in the app's assets, written from
  `tools/stories`, a file per chapter named by its slug, with each story's
  order in its `story.json`; see `tools/stories/AGENTS.md`) is
  stories made of chapters, plus grammar topics. Each chapter's words and
  grammar are worked out when the stories change and shipped in
  `stories/needs.bin` (Daniel, 2026-10-17), so the app never reads every
  chapter: at a few hundred chapters that would take seconds on a phone.
  It's a small binary file (core `NeedsFile`, #980), each string and word
  once, as the app reads all of it before Home shows; as JSON, it was most
  of Home's wait at 2.5 times the stories.
  The text is split into words at build time too (`stories/read/`, 2026-10-18),
  so the app has no tokenizer and shows exactly what the checks passed.
  `path.json` is only an index (#710): each chapter's text is in its
  story's `stories/text/` file, read when a chapter opens
  (`StoryPath.split`), so cold start doesn't grow with the text. The
  app build writes them all (`:core:storyAssets`); they aren't committed
  (Daniel, 2026-10-18: agents can't always run the tools, and committed
  output drifts).
  All of it is our own writing for adults, casual speech first: Alex, on a
  one-year working holiday in Tokyo, a share house, a ramen shop job, a
  cast met a few at a time. **Arrival** is the prologue, then **Ramen
  Night**, then **The Share House** (spring: the housemates, the job, the
  cherry blossoms) and **Summer to Snow** (summer to Alex's flight home;
  split from The Share House at the cherry blossoms, Daniel, 2026-12-09,
  #1276; its chapters keep their `share-house/…` ids), each following the
  one before (`after`, which can also name a chapter to mean the story up
  to there). The next series (Daniel, 2026-10-17) follows a housemate who
  stays in Japan after Alex goes home; Summer to Snow ends on Yuki and a
  new song she might sing.
  Formal speech comes later as its own topic.
- Dialogue shows who's speaking, script style (台本形式, Daniel 2026-10-17):
  a cast member's quote is written `ユキ|「でしょ？」` in the story and
  shown with the name (core `Speech`), at 70% size in a quieter colour.
  In the reader the name is compact (#2146, Daniel): across, a short row of
  its own above the line (`Speech.NAME_ROW`, a little into the line below's
  furigana room, but where furigana or romaji shows under the name the row
  takes that room too, so they never meet, and a washed line never covers
  the name, #2165, `HorizontalText.readsUnderName`; not a text message's,
  which sits up off its tint), the quote starting at the margin; vertically, a narrow
  column beside the line's, the quote starting at its top
  (`VerticalText.storyRun`). A vertical page is measured in
  parts of a column (`VerticalText.paginate`'s `capacity`), so narrow name
  columns fill the room a page's whole columns leave; rounding it down cost
  16% more pages at text size 1.0 (#2146). A quote's wrapped lines are indented one
  character (`Speech.QUOTE_HANG`, one constant so Daniel can change it),
  named or a nameless 「」 alike, on warm-up pages too, so speech never reads
  as narration; narration wraps at the margin. A nameless quote starts where
  it did (vertically a cell down, wrapping two). Core's page model counts the
  name row as the reader draws it (`ChapterTime.nameHeight`,
  `HorizontalText.pages`), a page never ends on a name row, and a hidden
  name takes no row or column. A lesson's dialogue (its lead line, its own
  lines and "From your stories") still sets the name beside the quote
  (`HorizontalText.spoken`): the name goes above where the quote would
  break badly or get under 8 characters a wrapped line beside it
  (`HorizontalText.MIN_QUOTE`), never leaving the name alone where the
  quote's 「 and first word fit beside it (#1724), and no 」 or ！ starts a
  line (`LessonLayoutTest`, #1787). The cast speaks only once introduced;
  staff and strangers go unnamed or take a description (店員, 男の人), and
  thinking aloud has no name. Names and labels aren't words: not tappable,
  not counted (Daniel, 2026-10-17: fine for now).
  A text message is a named line in 『』 (ユキ|『着いた？』, #2104): both
  readers draw it on a light paper tint (`surfaceVariant`) with a small
  phone outline after the name, on the name's row across or under it in its
  column vertically (Daniel chose the mockups'
  variant B, #2117; core `Speech.messages`, app `TextMessage.kt`). An
  unnamed 『』 is a sign or written words and a 『』 inside 「」 speech, so
  neither is tinted; a text whose 』 comes in a later paragraph takes the
  unnamed paragraphs up to it along. TalkBack says "Text message from
  ユキ" before its words; the phone says nothing.
- Speaker names can fade, story by story: `speakerLabels` in `story.json`,
  `"shown"` (the default), `"first"` or `"hidden"`, and the same key in a
  chapter's file to override it (core `SpeakerLabels`). `first` draws a
  speaker's name on their first line of each scene, a scene starting with
  the chapter and at each `{"scene": true}` block a writer puts between
  paragraphs; a note doesn't start one, as most are asides mid-scene (Lesson
  Planner). `hidden` draws none. A text
  message always keeps its name, mark and tint, and counts as that
  speaker's line. A hidden name takes no row or column: the quote starts where
  narration does, in the reader and in core's page model alike
  (`PathStory.shownSpeakers`). **Holding a word or mark of a hidden line**
  opens the sentence's card with the speaker's name over its English; a tap
  still opens the word. TalkBack says no name either; a hidden line's words
  have the action "Who's speaking", which does what the hold does. The
  story text keeps `Name|`, so voices, the check and the tint don't change.
  Lessons, the word page and the lists' previews keep their names.
- A scene marker shows as Japanese print does a new scene (#2162): one blank
  line above its paragraph, or one blank column vertically, with no symbol,
  whatever the story's speaker labels. No page starts or ends on the blank:
  where a page turns there, there's none. Pagination counts it, in the reader
  and core's page model alike (core `HorizontalText.sceneBreak`,
  `VerticalRun.scene`), so the last-page rule does too.
- Stage lines (#2194, #2195): in the foundation and the kana warm-ups, a few
  short English lines of what happens ("Yuki points at the ticket machine.",
  `{"stage": …}` among a paragraph's sentences, at most 3 a chapter) help a
  beginner follow a scene the Japanese can't carry yet. Each is on its own
  line, small, italic and in the muted ink, in the app's English font, over
  the paragraph it comes before (under the text, a paragraph's gap below it,
  when it ends it, so it doesn't read as the last line's English); vertically
  a narrow column turned sideways, a closing one taking the last column on
  with it rather than having a page alone (`VerticalText.trail`). Across, the last stage line over a
  speaker's name row leaves room under it (`StageRoom.nameClear`, #2200; core's page model and the reader share it,
  `ChapterTime.stageRoom`), so the name's romaji or furigana, or a text message's name, which draws up, never touches
  it. No taps, voice, hold or word actions;
  TalkBack reads it as plain text. It's no word: not counted, read, credited
  or recorded. Pages count it in the reader and core's page model alike
  (`StageRoom`, `VerticalRun.staged`), and a chapter's time adds 1.5 s each.
- A quote inside narration (「…」とケンタが言った。) is marked
  `ケンタ>「…」とケンタが言った。`: drawn as narration, never a name, its 「」
  read in Kenta's voice and the rest in the narrator's (`Narration.lines`).
  One quoted speaker a paragraph. It's only for such a mixed sentence; a
  `Name|「…」` line keeps its `|` even where the fade hides the name.
- Numbers in kanji and counters are words (三, 時, 円); a number taught
  with its counter is one word (一つ, 二人, 二十歳), the rest are read a
  piece at a time. Numbers in digits are names.
- Vocabulary by frequency (Daniel, 2026-10-17): the stories teach the
  words used most in casual Japanese (Jiten's frequency list), from the
  whole dictionary. JLPT levels are only a hint, never a rule: they label
  words, and break ties between entries spelled the same way. A less common
  word (higher level, non-JLPT or rare) is fine now and then when a scene
  calls for it, counting against the allowance like any new word (#650).
- Grammar pace (Daniel, 2026-10-17): don't teach too much too fast. Keep
  chapters with no new grammar, using what came before, between the ones
  that bring in a topic. The numbers (#513, 2026-12-04; per story walk
  since #534): on each story's walk (the stories it follows, then its
  chapters in order), a chapter brings in at most one topic, and a
  lesson-free chapter comes between two that do (Arrival 1 to 3 excepted),
  both checked; at most 10 topics per 100 new words over any 10 chapters
  is a warning `:core:stories` prints. Reuse is guidance, with no count to
  reach; a topic unused for over 8 chapters on a walk is a warning too
  (`core/build/reports/grammar-gaps.md`). A new N4 (or harder) topic is gated: it opens for a learner only
  once they've started 400 of the 521 most common N5 words (Jiten's top
  3,000, `StoryPath.GATE`), and a chapter that brings one in on its walk
  must be past 400 there. The 22 N4 (and harder) topics taught before the gate are
  `"early": true` in `grammar.json` and not gated. No topic mixes JLPT
  levels, so a reading level gets credit for every topic at or below it
  (#732: じゃん and しか split off their N5 lessons, keeping `early`). Branches may bring in
  topics, N4 included, under the same rules; an early-tier library story
  brings in none ("Grammar pace" in `tools/stories/AGENTS.md`). Stories don't
  follow a kana order: kana are taught in chart order, and stories show
  romaji over the ones not practised yet.
- Kana pace in the stories (#180, 2026-12-03): read in order from what the
  kana prologue teaches (vowels, か さ た な rows), each chapter introduces
  at most 4 new kana, hiragana and katakana together, which limits how much
  new romaji a chapter adds. The check enforces it, with one foundation
  chapter pinned over it (`arrival/narita` 9, as アレックス, his first texts' label, is five, #2104;
  "Kana" in `tools/stories/AGENTS.md`).
- Grammar lessons (Daniel, 2026-10-19; #534, 2026-12-05): a lesson opens
  before whichever chapter, in any story, first uses its topic, the way new
  words do; nothing ties it to one chapter. Every topic's page has one
  shape: summary, a line with its English, a forms table for patterns that
  change a word, at most two notes and three lines, and the rest folded
  under "More on …". Before a chapter, the line is that chapter's lead
  line, in place of the first of `parts`, with its English and clip,
  picked at build time (the lesson's own line where the chapter has
  it, else its shortest sentence using the topic) and written with the
  chapter's needs in `stories/needs.bin`, so opening a lesson reads
  nothing more; a chapter can name another in its `leads`. It's shown
  plain, as the lesson's own lines are, with no speaker's name, no 「」
  and no quote marks around its English (core `Lessons.unquoted`,
  `unquotedEnglish`): "Yuki says" added nothing (#2139, Daniel), but where who says it is the
  point, polite or casual, a topic can keep it (`"speaker": true`; none
  does today). A topic whose chapter's lines use a word the learner hasn't
  met, or a hard name (Tokyo's は lines are all 下北沢), leads with its own
  line everywhere (`"own_lead": true`: 23 of the foundation's lessons and
  4 of the N4 stories', は's 日本は、きれい！, ～たら's 雨が降ったら、どうする？), the chapter's line
  under More after "In this chapter:". Not だ, before which nothing is
  known, nor ～た or ～たい, before which no verb fits. A lesson's examples use
  words met before it opens and the shortest sentence that shows the
  point. The check holds every line above More, the chapter's lead too,
  to the words and grammar met before that chapter on each walk that
  brings the topic in, not the chapter's own (`walk-lead-words`; だ, ～た
  and ～たい excepted, `StoryCheck.NEW_IN_LEAD`). Opened again
  later, it leads with the line from the chapter you met it in
  (`grammar_first`, below). From the Grammar list before it's met, or met
  through your reading level, it's the first of the lesson's `parts`,
  from the chapter that brings it in on the main path. The fixed parts use
  only words met on every story walk that brings the topic in. The notes grow with the reader. Japanese
  in the English is tappable (read at build time as the topic's "runs").
  The word pane is there from the start, at the reader's full size, so a
  lookup never moves the page or covers it, and never animates (Daniel,
  2026-12-04; `paneHeight`, #1016, #2138: #1839 had made a lesson's empty pane
  a strip). Empty, it says "Tap a word to look it up". The foot's fade never
  washes out the Read button when it ends inside it (`fadeTop`). The
  "Read chapter" button is at the end of the lesson's main part, above "More
  on …", never pinned at the foot, so it can't be tapped before the notes
  (#895); a lesson opened from the Grammar list has none.
  Opened any other time than just before its chapter, a lesson ends with "From your
  stories": up to six lines using it from chapters you've read, two at
  most from a chapter, short ones and each of its parts first, never its
  own example lines or the line it leads with, latest first, with play (`stories/lines.json`, built
  like the rest; core `TopicLines.pick` chooses). How to write one, and
  the limits the check enforces: "Writing a grammar lesson" in
  `tools/stories/AGENTS.md`.
- New grammar in its chapter (Daniel, 2026-10-19): in the chapter that
  brings in a topic, the topic's part of each word is indigo with an indigo
  underline, the rest keeps its own colour (a new verb stays vermilion and
  underlined: 勝っ|たら). The split comes from the tokenizer: core
  `GrammarUse.from`/`to`, written by the story tools. The empty pane says
  "New in this chapter: ～たら, shown in blue." A new word that is all
  pattern (なる in 暑くなる) stays vermilion, as any new word does. It's only
  on a first reading of the chapter whose lesson you read the topic in
  (the `grammar_first` value, `topic:chapter` pairs, core `GrammarFirst`:
  the gap is already empty when the chapter opens), and not for a topic
  you knew before reading, as your reading level's (core
  `StoryCatalog.teaches`, `ReadLevel.knowsGrammar`; #296). Read a lesson,
  back out, and finish another chapter that uses the topic first, and it
  moves there (`GrammarFirst.moved`), so the indigo, the end page's "New
  grammar" line and the lesson's line are from a chapter you've read.
- There are no side stories any more (#705): the `side` flag went, and
  kinds (`foundation`, `core`, `library`, `prologue`) replace it. The
  stories that were side stories are library stories, and like any
  chapter theirs may bring in one lesson for a learner who reaches them
  first. A library story opens whole (#706, Daniel's rule on #684) when,
  read in order, every chapter would fit your allowance as you reach it,
  any word it assumes that you don't know counted as new
  (`StoryPath.readsInOrder`); once you've started it (a chapter read, left
  part way or its lesson read) it stays open whatever its words say. Its
  chapters are then open (`ChapterEntry.keptOpen`), but a gated topic still
  waits for its count. This only adds to what each chapter's own gap opens.
  A library story's `from` (the chapter it's written to start from) sets
  the walk the checks read it on, what it assumes and its rank, never a
  gate (#1072): a learner whose words already fit meets it earlier, its
  first chapter opening on its own gap like any chapter, and it may bring
  in a lesson the path teaches later (Night School 1 opens from Four
  Saturdays on, 34 chapters before its `from`, with ～ことができる). Only a
  story set in the foundation waits for its `from` (`sceneWaits`, below). Something new to read with nothing new to learn is worked out
  per learner, from every open story's next chapter
  (`SeriesEntry.nothingNewNext`), best first (core `Library.nothingNew`,
  #707): the story you're reading, then others you've started, then the
  main line's in path order (a later one would give the plot away), then
  library stories written for where you are: the one whose `from` is the
  latest chapter on the path you've reached (read, at your level or passed
  over) first, then earlier ones, then those still ahead or with none
  (#1828: past the foundation The Wait's ビールが来た had led); from one point,
  a liked genre, then the shortest chapter. Home, Read's "Nothing new to
  learn" and a chapter's end page go by it. Read's Easy reads list it all;
  the one easy read Home and the end page name is the first in that order
  that fits what's left of the day's time at your reading pace, never less
  than 5 minutes (5 with the day's guide off), else the shortest (core `Library.quickRead`; the order
  alone named 20-minute chapters after the day's time was used).
- The library (#711, per #684): Read has "Next on your path" (Home's
  pick, library or not, or at the day's stop the end page's Next, #1662,
  then the path's open and waiting stories), then
  "Library", every library story in one list, best first (core
  `Library.rank`): stories you're reading, then fresh ones, then finished.
  A library story shown higher up (Home's pick, or an easy read) isn't
  listed again unless no other unfinished one would show there: then it has
  a line, "Rush Hour · Shown above", so the Library the end page points to
  doesn't look empty (#1437). Two or more such lines fold under one closed
  row, "Shown above · 5" over "Rush Hour, Day Off and 3 more", as they only
  repeat the cards above (#1948).
  Fresh ones go by shelf (written for the library, from the foundation's
  end or in the early tier before it; then set in the foundation with
  something new; then the rest), then a liked genre, then one whose
  `from` you've read (or have at your level) before one whose `from` is
  still ahead (`LibraryStory.ahead`, #1072: at The List, liking Everyday,
  The First Bus, written for there, is For you's fifth, not Night School,
  written for the end of The Interview), something new before nothing
  new, fewer new words, newest. A fresh one whose first chapter
  opened in the last 3 days comes right after the ones you're reading,
  with a quiet "New" mark (`Library.justOpened`, the `library_opened`
  value; #904), the latest opened first; stories that opened together
  (finishing the core opens many) rank among themselves as the rest do,
  liked genres first (#1057). One whose `from` is still ahead has no "New"
  and keeps its place; its 3 days start once you've read that chapter or
  have it at your level (#1109). Home's pick doesn't use it: Home's card
  carries on with the story you read last, library or not, so after a
  chapter of Islands in Order it leads Read's "Next to read" whatever its
  genre, and a new library story reaches Home only on the "or New story"
  line, one a day by rank. Before the foundation's end it
  shows 3 and folds the rest under "All stories · N"; past it, everything,
  with genre chips (For you, each genre, All) once more than 6 are
  unfinished, each chip showing 5 before "More", or every story you've
  started there and one fresh one, so a started story is never folded
  away (#1027). Short reads (`Library.shortRead`: a library story set in
  the foundation, of at most 3 chapters; 44 of the 69 today) left over
  from those cards fold apart under a closed "Short reads · N" below
  "More" (or below the longer ones before the foundation's end, then
  "More", not "All stories"), each in rank order, under whatever chip is
  picked; Read and Opens as you learn keep them (#1128). Finished stories, path ones too, fold under "Read · N",
  the latest read first, and closed it names the two read last ("The New
  Suit, Late Practice and 29 more"), so a story you just finished is easy to
  find again (#1088); and
  locked library stories under "Opens as you learn · N". A story set in
  the foundation waits there too, off the library, Nothing new and Home,
  until you've read (or have at your level) the chapter it carries on
  from: it continues that scene with its cast and introduces no one
  ("Opens after New Housemate 1 · First day", app `sceneWaits`; Lesson
  Planner, #711). Started (a chapter read, left part way or its lesson
  read), it never waits; opening whole by its words (#706) isn't starting it
  (#1183). "Locked for now"
  keeps the rest. A card's line is its genres, length and, once a reading
  level is picked, JLPT level ("Food · Everyday · 5 chapters · N4"). Genres
  are `genres.json`'s labels. The library's door asks "What do you like
  to read?" once a story written for it opens (`genres_liked`), in a card
  under the Library label, not a sheet over the tab (#1426): "Pick what you
  like" opens the genres' sheet, and "Anything is fine" dismisses it (all
  genres). The card stays until one of those or the sheet being closed,
  then never comes back; after that "Pick what you like" under the label
  opens the sheet again. The sheet opens whole, never at half height
  (#829, as the lock sheets do);
  liking only ranks, nothing is hidden. Setup asks it too, after Reading
  direction, when the picked level already opens such a story (today N4
  and up; `Repository.libraryLevels`), as its last page, with nothing ticked
  and Start never held; skipped there counts as asked (#776). Learners from before it see a
  one-time note in its place (`library_note`). The path bar counts no
  library story. A chapter's end page lists in "You met" only people new
  to you, not ones met in another chapter you've read.
- Pace (`Pace` in `core/Session.kt`, `Repository.pace`): a soft daily limit, a guide ("about 20 new words a day", never a cap; #876) on new words
  started (`newPerDay`, default 20, from the rollover hour), and a
  day's length (`dayMinutes`, Settings' "About how long a day", default 20
  minutes, 0 for off; until #1655 "Suggest catching up at", 50 due): reviews
  due that would take half of it at Home's rates (`Pace.pile`, about 50 cards)
  lead once a chapter is read that day (`Pace.backlog`), and at the day's stop
  Home's card is the stop's reviews even past that (#1655). Reading comes
  before reviews (#1412, JWJ Orchestrator; `Pace.readFirst`): until the day's
  first chapter is finished, Home never runs word reviews ahead of it. A pile
  doesn't lead, and the kana card's sitting stops at the kana (above), so the
  reviews are the chapter card's quiet "or review 57 due", a pile named there
  even in place of another story's chapter (#952's line). Once a chapter is
  read today, any reviews due lead, however few (#1714, JWJ Orchestrator;
  `Pace.reviewsLead`): Home's card is "Next · Review today's words", sized
  in minutes, with the next chapter its "or" line, and the finish page leads
  with Review, Next an outlined button under it. Once after each chapter: a
  card answered since (`Pace.reviewedSinceRead`) puts the next chapter back
  in front, so a card a sitting left for later doesn't come back as "Review
  1 due" over it. Not at the day's stop or the warm-ups' (only a pile leads
  there, as before), nor with the day's guide off. Waiting for a pile had
  left a learner who followed Home whole days with no word reviewed. "Catch
  up on reviews" (Home, Read's nudge) is only for a review more than a day
  overdue (`Repository.overdue`, #1715). A return after days away reads
  first too (#1721, JWJ Orchestrator): Home's card is the next chapter
  headed "Welcome back", "About 60 reviews come after, later today." under it,
  counted as every screen counts a sitting (`Pace.sittingCards`; "about", as
  reading first counts some and starts new ones) and the reviews its "or" line;
  only when they'd outlast the day's time (`Pace.reviewsOutlastDay`, not just a
  pile, half of it) or more wait past the review limit do they say "spread over
  the next few days", no number of days (`Suggest.welcomeBackLine`, #1763);
  kana leading go on to the chapter, not the cards. After it the day is
  ordinary: reviews lead, the sitting ends at the day's time and the rest
  keep, most at risk first (`StudySession.byRisk`). With nothing to read,
  the reviews lead, welcomed back, as before. Leading with 207 had left a
  20-minute learner no reading that day. A pile
  every morning had taken a tester's whole 20 minutes before any reading,
  days on end. Learning cards due later today are today's (#1717): Good for
  today says "29 cards you're learning come back in the next few minutes"
  (or "later today"), and the Review tab and a sitting's done screen say
  "Done for now" with the same line; only cards the day's time carries over
  "keep for tomorrow": past it the Review tab says "Done for today" and "6
  cards keep for tomorrow.", as Home does (#1720). One count of what's left
  (`Pace.reviewsLeft`, every card due and every learning card to come) and
  one line for it (`Pace.leftLine`, #1887), the reviews past today's limit
  after it ("85 cards keep for tomorrow, with 24 more past today's limit",
  or alone "24 reviews are past today's limit", `keptLine`),
  on Home's Good for today, a kana check to come or not (#1888), the
  Review tab and a sitting's done screen. "I know this",
  Renshuu imports and reading-level pre-fill (Daniel,
  2026-10-18) date a word started that day but don't count against the
  limit: the card's `start_source` (`StartSource`) says how it began, and
  only story words count. Past either, the Read
  tab leads with open chapters that have nothing new, tapping a chapter
  that adds more shows a sheet suggesting them first ("Read it anyway"
  carries on). Short of the limit the sheet says the meter's count,
  "You've started 18 new words today. This one adds 5, which takes you past
  your limit of about 20 a day." (never "18 of about 20", #1993); "more than a day usually needs" only at the limit
  or past it (core `DayStop.sheet`, #1527). A chapter's end still leads with the next chapter in
  order, its label counting the new words past the limit ("Next: 10.
  Title · 3 new words"), with reviews under it; with a backlog,
  reviews lead and Next goes under them (#282: offering a chapter with
  nothing new there skipped ahead in the story). Short of the day's stop Next
  is Home's card (#828); at it, Next is the chapter you're on (the path's
  next, main line first), and Home's nothing-new pick is
  a quiet second link, "or read The wait · Easy read" (`Repository.endNext`,
  #994), as it's Home's "or" line. The day's soft stop (#1487, #1529) is one
  rule for the end page and Home, and one state every surface reads (`Pace.today`, a
  `DayStop`: whether it shows, what leads, how Next and the reviews are offered,
  whether the over-limit sheet asks and why; tested in `DayStopTest`): Next would take today's
  new words past the limit, so the stop comes before the overshoot and a day
  may end at 17 of about 20. Never before the day's first chapter (#1742, Lesson Planner's option (b)):
  it's always offered, however many new words it brings, as the day's time never stops a day with
  nothing read, so a learner at about 5 a day reads a 7-word chapter, then stops; the reviews and the
  kana card wait for it as on any morning (`Pace.readFirst`). Once it has come it holds on both until the next
  study day, whatever Next adds (#1620): an easy read from its "or" line that made
  a chapter that fits Next lifted it for a chapter (Pace's `stopShown`, the
  `stop_day` value, so a restart keeps it; not on a day with no new words yet
  and no day of reviews, where only a chapter bigger than the whole limit stopped it). "Good for today" (Home) then leads the end page
  over the stop's line ("17 new words is enough for one day. The next
  chapter would take you past about 20 new words today. They'll stick better
  after a night's sleep.", naming the guide, #1598; or at the limit just "20 new words is enough…"), with Next
  an outlined button under it, so Good for today stays the clear end (#1531;
  a warm-up's stop too), but only once nothing is due or the day's time is
  used (#1852, Orchestrator: the two screens lead with the same thing, and the
  new-word stop ends new chapters, not the day). With reviews due and time
  left, both lead with them: Home's card is them, and the end page's line says
  "17 new words is enough for one day. Your reviews are next." over "Review · 7 cards · About 4 minutes", Home's time,
  Next outlined under it (`DayStop.endPageLine`). Past the day's time they're
  Keep reviewing, a quiet link under Good for today, as before. Wherever there's an easy
  read, both screens say why it's fine (#1634, words by Lesson Planner): under
  Home's Good for today, "Time left? The story “The Wait” has no new words."; on the end
  page, an outlined "Read the short story “The Wait” · no new words" with "Reading what you know
  helps it stick." right under it, so the fold never leaves the line alone over
  a button out of sight (#1947), which takes Next's button, Next staying as a quiet link under
  it when it's another chapter. One offer, from one rule (`Suggest.easyRead`):
  another story's chapter with nothing new, else the one you're on when it has
  no new words and no lesson. In those lines a one-chapter story is named as a
  story ("or read the story “Day Off”", the button "the short story “Day Off”"), as "or
  read Day Off" read as an instruction; a chapter of a longer one is named as ever
  (UX's days 43-56 pass, W2). The title is in curly quotes, so "The Wait" and
  "Who Ate the Ice Cream?" read right in a sentence, and every sentence or button
  that names a one-chapter story after a verb or before "tomorrow" uses the same
  form ("Read the story “Day Off”", "the story “Day Off” tomorrow"; `sentenceName`),
  capitalized where it starts a title ("The story “Day Off” tomorrow"). A title of
  12 characters or fewer never splits inside its quotes, at any size (`quoted`).
  At large text the end page's button puts the title on a line of its own and "no
  new words" under it, and never cuts either (`endButtonLines`,
  `EasyReadButtonLayoutTest`). Not as a question once the day's time is used
  (#1882, `DayStop.easyRead`): "Time left?" under "A full day's study." asked
  about time just said to be gone. There Home's Good for today offers it as a plain
  "or" line, "or read the story “Day Off” · no new words", over "or keep reviewing" and "or
  read … now", only when it's a short read (at most 5 minutes at your pace,
  `Candidate.short`, `NextUp.Done.shortRead`; Lesson Planner), and the finish page
  keeps Next with no easy read. With none, the end page keeps Next as its button,
  and Home's Good for today offers "or read Arrival 9 now", so it's never left
  with nothing to tap (#1639). At the new-word stop its card leads with the
  reason, "22 new words is enough for one day.", before any kana check time,
  with an easy read or without (#1731). Stopped before any new word that day
  (a chapter bigger than the whole guide), it's "The next chapter would take
  you past today's new words.", as the finish page says, never "0 new words".
  Home's reviews card at the stop does the same: with no easy read, its quiet
  line is "or read Summer to Snow 11 now", the reviews still leading
  (`NextUp.Review.readOn`, #1700).
  When reviews lead the end page, its quiet "or read … · Easy read" link is as
  before. The day's time used stops
  it too (#1611, #1655): once today's kana, word cards and reading take the
  day's minutes (`Pace.reviewsTookDay`, 20 by default; off at 0), as
  you spent them (#1694, JWJ Orchestrator: a fast reader stopped at 13 to 15
  real minutes, a beginner at 25 to 32): the reader times each page while
  it's in front (core `PageTimer`; not with the app behind another or the
  screen off), capped by its length, 20 s and 3 s a character, at least
  30 s and at most 6 minutes, a lesson 5; an answer counts the gap since the
  one before, up to a minute a card and 30 s a kana, past that or with none
  before it your mean answer's time (`StudyTime`, `SittingPace.spentToday`,
  the `read_today` value). Home's rates are only the fallback: a new kana
  set's pages, a minute, aren't timed, and a chapter finished with none of
  it timed counts at your reading pace (the median second a character of
  your last 30 pages, `ReadingPace`, the `read_pace` value), else 9 s a
  counted word (`READ_SECONDS_PER_WORD`). The same stop
  comes before any chapter, an easy read too (#1905: reading counts toward
  the day's time, and Home had led with "Easy read" after 21 minutes); only
  the over-limit sheet still asks before a chapter with new words alone.
  With only an easy read open, it's Good for today's tomorrow. Never on a day with nothing
  read, however heavy its reviews: Jiwa Jiwa is reading-first (JWJ
  Orchestrator, #1655). "You've done a full day's study. The next chapter
  will keep for tomorrow." on the end page and the over-limit sheet, as kana,
  cards and reading all count (#1680). Home's line under
  its card names the same reason as the end page (`DayStop.reason`, #1649): new words when Next would pass
  the guide, even after a full day; the day's time when it stopped it and Next fits, even at the
  limit ("A full day's study, every review done."; each sentence on Home's stop cards ends with a full stop, #1764), its reviews card then headed "To end the day"
  (#1663), not "Nearly done", as after reading it's mostly the words just met (#1681). With a kana check still to come, Home's Good for today keeps that reason over its time, "A full day's study." then "A quick kana check at 12:05 PM" (#1698). Read's nudge over a pile of reviews says to catch up only when some were due before today, as Home's card does; else "42 reviews due today · Review them now, or keep reading and come back to them later today." (#1697). An Easy reads card for a one-chapter story is headed by the story's title (#1702). Under Good for today Home offers the next chapter as a quiet link after any easy read,
  as the end page does (#1661). Where it has two or more "or" lines, the one the finish
  page gives a button leads, a size up (the easy read, else the next chapter, never Keep
  reviewing), and the others' links aren't bold (`doneOrLead`, #1946): both read one rule,
  core `DayStop.stopButton` (#1967), so past the day's time, where the finish page keeps Next
  on its button, Home's "or read … now" leads over a short easy read. Nothing is ever
  locked by it. The meter says only what the day gave, "4 new words today" ("1 new word today", "No new words today"), with no bar, on the Read tab and the finish page alike, before the day's stop and after it (`Pace.todayLine`; the finish page says it as one label, "Today: 4 new words", so it isn't a second count beside "Your words · New 3", W3): the limit is an upper bound, not a target (#1993, JWJ Orchestrator), and "3 of about 20" read as falling short on days the day's time ends at 3 to 6, as "2 of about 20" after a full day did (#1753); the Read tab's heading for chapters with nothing new is "Easy reads" and Home's card "Next · Easy read", so neither contradicts "That's 21 new today" above it. An open chapter with nothing new is called "Easy read" everywhere it's labelled: Home, the Read cards, the story page, the end page's links and the reader's empty pane (#1131, JWJ Orchestrator); only a line under a grammar lesson says "no new words".
  Unlocked production cards in reviews fill what's left of the limit. Before the
  day's first chapter, the words the chapter Home leads with will start come first
  (`Repository.firstReadWords`, #1800): reading comes first, so Home's morning count,
  its "or" line and minutes, the welcome back, the Review tab and a sitting begun
  before reading ask only the English → Japanese cards the day has room for once it's
  read. Counted without it, Home promised cards the sitting after the chapter never asked.
- A review sitting ends at the day's time (#1412, JWJ Orchestrator, Lesson
  Planner agreeing): once the day's minutes are used, as measured (#1694),
  with a chapter read, it ends after the card being answered, on "Good for
  today" (`Screen.DayEnd`) with the stop's reason, Home's own ("You've done a
  full day's study.", or the new words when the chapter you're on would pass
  the guide, #1649), and "The other 34 cards keep for tomorrow." ("34 cards
  keep…" when it answered none); Home is the main button and "Keep reviewing"
  the outlined one, both pinned at the foot so they're on the first screen at
  text size 2.0, which lifts the end for the rest of the day (the
  `keep_reviewing_day` value). The card's Undo stays at the top right, as on
  the wait screen, and takes back the answer that crossed the time. Reaching
  it keeps the day's stop (`stop_day`), so it holds on Home and every finish
  page. One rule in core `Pace` (`sittingEnds`, `secondsLeft`,
  `sittingEndLine`, `keepReviewingLabel`): once it holds, neither Home nor a
  finish page leads with reviews (Home is Good for today, "A full day's
  study. 34 cards keep for tomorrow.", or at the new-word stop "19 new words is enough for one
  day. 4 cards keep for tomorrow.", with "or keep reviewing · 34 cards" under any easy read and
  over "or read … now", #1802), a pile is no backlog, the kana card's
  sitting and the Review tab's kana-first one stop at the kana, the
  over-limit sheet never offers reviews, and every other way into them is
  "Keep reviewing · 34 cards", counted as the end counts what keeps
  (`Pace.reviewsLeft`): the finish page's quiet link, Home's "or" line and
  reviews card, the Read tab's nudge and the Review tab's button. Choosing
  any of them, or Study more, is keeping on, so no sitting ends before its
  first card. A
  sitting is ordered so the end leaves the safest (`StudySession.byRisk`):
  due learning cards first as ever, then reviews overdue (carried over from
  an earlier day) or lapsed, the lowest retrievability first, then the rest,
  the least safe first, new English → Japanese cards spread through those;
  and once the day's time left is only enough for their answers, today's new
  words still in their learning steps come ahead of the reviews, taken up to
  the 20-minute learn-ahead early, so they're asked before it runs out.
  Reading still comes first (`Pace.readFirst`).
- The path starts at the first chapter with something new to you: a word
  to learn, grammar not met or kana you didn't read at setup (core
  `StoryPath.start`, #183, 2026-12-03). It counts only what you knew before
  reading (level, import, marked known), so reading never moves it. Only
  the foundation and core set it, and a library story never folds (#707):
  it's read for its story, so it opens at its first chapter, and one with
  nothing new stays a read with nothing new. With nothing new on the
  foundation and core but some in the library, they fold whole, and Home's
  "Start here" says "You already know every word on the path." Stories
  before it fold into "Already at your level" on the Read tab, and earlier
  chapters of its story fold the same way on the story's page; one tap
  shows them, fully readable, with no counts or locks. Home and the story's
  card say why ("You already know every word in Arrival. It's a quick read
  if you want the story from the start.", since skipping it skips meeting
  the cast; JWJ Lesson Planner, 2026-12-03).
  A story card whose next chapter is locked names only that one ("Chapter
  2 opens after the だ / です lesson") and offers none of the later ones
  (#800).
- On a fresh install, with no chapter read, the Read tab has no "Your path"
  bar or new-vocabulary meter; any chapter read, a kana warm-up too, brings
  both back (#605; hiding them longer, or the end page's meter below half
  the limit, was turned down: both are always shown on purpose, #49).
- Read lists the other open main-line stories right under "Next on your
  path", above the library, and first under "Your path" past the pace
  nudge (#516).
- A folded library row says what its card would in a line: the lesson
  that opens its first chapters, and "Ch. N ·" when the open one isn't the
  first, which now happens only past chapters at your level (#800). Since
  #800 the rest of this item shows only when the unread chapters before a
  locked one were added behind you; any other chapter after an unread one
  just says "Read chapter 2 first". A story page's first locked chapter doesn't
  count words the unread chapters before it teach ("Opens after Ch. 2",
  naming the last of them that shares a word), and its lock sheet splits the
  count the same way, naming only those chapters ("Chapters 1 and 3"). It
  adds "Read them and this chapter opens." only when reading them in order
  would (each open by its turn, no other grammar missing), else "Read the
  chapters before it and this chapter opens." when reading every unread one
  before it would (#547), and lists first the words they won't teach (#503).
  The row goes by the same check: "Opens after Ch. 3", "Opens after the
  chapters before it", else the plain word count.
- An open main-line story whose earlier story is unread stays open, and
  its Read card says "Follows Yuki's Song · not read yet", naming the
  latest unread one it follows (core `StoryCatalog.follows`, #585), or
  "… · not finished yet" once you've read some of that one (#1507).
  Chapters at your level or new behind you don't count as unread, and
  once you've read some of both it isn't said.
- A story with one chapter opens straight to it; one with more has a page
  listing its chapters and the people met so far (a story that `continues` another lists everyone met in the chapters read of every story before it, #1450; each name with furigana and romaji as a speaker's label has them). Its header is kept short (#869): Back
  beside the title, the blurb, the people on one line that slides sideways (wrapping at large
  text), and it scrolls away with the list (`SeriesHeader`). Titles are English, with
  Japanese where it fits. Chapters and grammar pages are saved in the
  `story` table by `path_id`, with when you read them; rows the app no
  longer ships are removed when it syncs. Their text isn't saved: the
  app reads it from its assets, and clears any an older version saved
  (#710); an older version that restores such a backup writes its own
  text back, so backups go both ways.
- A chapter opens on its own once it's within reach (`StoryPath.gap`,
  `StepGap.ready`): new words at most 3% of its running words, and at
  least 3; and at most one grammar topic you haven't met, not a gated one
  (in any story, since #705). That topic's lesson comes before it
  (`StepGap.lesson`), #534. A chapter you've opened stays open whatever
  its gap says (`ChapterEntry.keptOpen`): one you left part way, or whose
  lesson you've read; its lesson is `StepGap.keptOpenLesson`. Locked by
  grammar, its row says what it waits on, never the topic it brings in
  itself (`StepGap.locking`, `StepGap.waits`): "Waits on the ～た (past)
  lesson", "Needs the ～たら (if, when) or ～なきゃ (have to, don't have to)
  lesson first" (meeting either opens it),
  "Needs 2 of 3 lessons first", and for a gated topic "Opens at 400 common
  words · 312 so far". It needs its lessons and few enough new words both,
  so one locked by both says both, in one place (#1130): the row "Needs 2
  of 3 lessons and 12 more words", the story card "Chapter 2 opens after 2
  of 3 lessons and 12 more of its words", the sheet "It opens once you've
  met two of them in other chapters and learned 12 more of its words. The
  last one's lesson comes with it.", its words line then only "Any of its
  new words below will do." Every one of these names a lesson as Home's
  card does, its pattern with its English (`topicLabel`, #1829): "the から
  (because, so) lesson", never "the から lesson", which reads as the earlier
  から / まで. A topic's English in a label loses brackets of
  its own: "～までに (by a time)", "～っけ (…again? trying to remember)"
  (`unbracketed`). A gated chapter's sheet says only words from the 521 move
  the count, and lists up to three open chapters with the most of them not
  started, or says none has any; when the gate alone holds a story's next
  chapter, its Read card and the end page before it say "Ch. 2 opens at 400
  common words · 143 so far" (#633). Past three topics its sheet says the
  count, shows only the rows that open a chapter now (three at most, in path order) and
  folds the other lessons and the word list (#573). Tapping it shows the sheet: what it uses, then a
  row a topic to the nearest open chapter that brings it in on its own
  ("～たら (if, when) · The Band 5 · If we win ›", lesson first), or
  "～なきゃ (have to, don't have to) · comes later in The Band"; a gated topic first, with the count and no row;
  then the words and the open chapters with the most of them
  (only while the words are listed, #576). Each word's chip is a button
  that opens the word's page, with Back returning to the sheet; TalkBack
  reads the word, reading and short meaning (`LockWord`, #886). That page, and only that one, offers "Learn this word" while the word isn't started (`Screen.WordPage.fromLock`, `Repository.startWord`, #938): it starts the word as a finished story would, and Back returns to the sheet worked out afresh, the word gone from its list, or the sheet gone once the chapter opens. Where it takes two or more
  lessons beside the chapter's own, it names them all and says to meet any
  of that many elsewhere and "this one teaches you the last" ("the first
  two" when its own is about words, which no other chapter teaches). A
  story's chapters are offered in order (#800): Home, a chapter's Next,
  Nothing new and the Read cards offer only a story's first unread chapter
  (`Suggest.after`, `Suggest.current`, `SeriesEntry.next`). When words or
  grammar lock it, the story waits there and another is offered, never a
  later chapter of it; for a grammar lock, that sheet's first open chapter
  when it's in another story and is that story's first unread chapter.
  A words lock says one number in plain words everywhere (`wordsToLearn`,
  #859): the row "4 new words · learn 1 to open", the sheet "Learn 1 more
  word and it opens", the story card "Chapter 2 opens when you've learned 1
  more of its words" (or its lesson), and a one-chapter story's or folded
  row's line the same as the Read row, never "More opens up as you learn"
  while something names what it waits on (core `stillLocked`). The sheet
  never states the allowance itself. Where a lesson comes with the chapter
  it says "Meet either one in another chapter first, and this chapter opens
  with the other's lesson."
  A story is never stuck for good: when nothing you could reach, reading
  every other story in order as far as it goes, would open its first
  unread chapter (what it's missing is taught only later in its own
  story, or nowhere), that chapter opens anyway, every lesson it misses
  first, its new words counting against the day's limit (core
  `neverOpen`, `ChapterEntry.unstuck`). A lock sheet never says a topic
  "comes later in" the chapter's own story. On the Read tab a chapter after an unread
  one is locked, "Read chapter 2 first", and its sheet links that chapter;
  read chapters can always be read again, but nothing skips ahead
  (`inOrder`, `ChapterEntry.waitsFor`). A chapter added behind one you'd
  read never holds its story up, open or locked, before or after it's
  pointed out (`ChapterEntry.addedBehind`, `passed`; the `chapters_passed`
  value keeps those pointed out). The story card
  names only that first chapter ("Chapter 2 opens after the だ / です
  lesson"). When nothing is open but a story waits, Home says so ("Waiting
  · Arrival · Ch. 2 · Read another story first: waits on …", opening its
  lock sheet, `NextUp.Waiting`) rather than "All read" or "Read again";
  only a foundation or core story, or one you've started; waiting on words,
  its line is "Waits for 1 more word · tap to see which" (#946). When the
  story on your path (the one the Read tab's path bar names with nothing
  offered, `nowIn`) waits on new words alone and Home's card offers another
  story, a quiet line over the card says so: "The White Car waits for 1
  more word: keep reading, or learn it now. Which word ›", the number its
  row and lock sheet give (core `pathWaitsOnWords`, `wordsWaitedFor`), and
  tapping it opens that sheet. Home's card takes that story's turn (#1428):
  where Home tries that story, it goes to the open chapter that teaches
  the most of its waited-for words, the first its lock sheet lists (core
  `wordsTeacher`, `wordSources`, one ranking for both; never a story
  waiting on its scene, which the sheet no longer lists either, nor a kana
  warm-up), as a grammar lock goes to its lesson's chapter (#534). That's
  all it changes: a chapter left part way and the story you read last,
  while it has one open, still lead; other stories waiting on words are
  passed over as before; and with none teaching any, Home goes on as before.
  The line never says to read the story below unless it teaches some of
  them; with another offered it names the one that does ("…: read The
  Other Entry, or learn it now"), and with none open it says so ("… 1 more
  word that no story you can read now teaches: learn it now"); the sheet
  has "Learn this word". Its row under Locked for now says the same:
  "Waits for 1 more word: keep reading, or learn it now". It's a fallback:
  with no story Home could offer open, the first that would wait opens
  instead (core `lastResort`), since `neverOpen` reads scenes Home won't
  offer yet. An unstuck chapter's card names its lessons ("～た and だ /
  です, then Ch. 2"), and each lesson's button goes on to the next ("Next:
  the だ / です lesson"), the last into the chapter (`Repository.lessonsBefore`). (#382's "Opens after
  the が lesson" and #439's "Take the が lesson … to start at Ch. 1" are
  gone: such a chapter is now simply open.) The Read tab ends with a folded
  "Locked for now · N" list of the stories not open yet, each with why its first
  chapter is locked; tapping one shows the same sheet (2026-10-19). "Coming up"
  means only the Review tab's forecast (#301, "Word reviews coming up").
- The zero-to-N5 plan (#1273, #1350): read along the foundation in path
  order, every N5 topic opens by the end of The Band, no N4 topic before
  Kenta's First Job but ～んだ and ～と思う, one lesson a chapter with a
  lesson-free chapter between, and no chapter spikes in length (a
  warning). `tools/stories/plan.json` holds the numbers and what main
  fails today (#1351); the check's PLAN rules enforce it.
- Grammar comes in as topics (one or more related points, like から/まで),
  at most one per chapter, met whole: a chapter that uses only まで opens
  the から / まで lesson. Whichever chapter you reach first that uses a
  topic brings it in. A chapter names a topic (`topic`) only for the two
  about words (counting, これ / それ), which no text can bring in. Each topic has a full
  page: opened before the chapter, it ends with a button into the chapter,
  which marks its points seen (the `grammar_seen` value, no cards) and
  the day the topic was learned (`grammar_days`, `id:day` pairs; topics
  learned before it existed have no day). It's
  also on the Grammar list on the Dictionary tab, met topics first, newest learned first by `grammar_days` (ties and topics with no day in reversed catalog order, undated last; `Repository.grammarRows`, #956; a met row names only a chapter you've
  read, and one your reading level met says "From your N5 level" instead,
  core `GrammarFromLevel`, #1186), then the "Not yet" rows in catalog order (a topic not met yet stays closed there, greyed, saying where it opens: "Opens before The White Car, ch. 2", from the same first open chapter `StoryPath.lessonChapters` gives the lock sheets, else "Opens when a story needs it"; core `GrammarOpens`, #893), and a grammar point's note in
  the reader links to its topic's page; Back returns to the same page of
  the story. A few topics are about words, not endings (counting:
  三本, 一回): their point has no pattern (`inText = false`), so nothing
  in the reader is blue or links to them, the pane doesn't mention blue,
  and they have no lines from your stories; the lesson is the whole
  explanation.
- `StoryPathTest` checks the stories against the built dictionary (skipped
  when it isn't): each story, read in order after the ones it follows,
  opens chapter by chapter, so library stories are never required; and
  `StoryPath.solve` reaches every chapter from knowing nothing, taking one
  lesson a step and holding gated topics to the N5 count. Read in
  path order, each library story after the chapter it starts from, every chapter
  opens once the ones before it are read, from each setup: Neither, Both
  and each reading level from where its path starts (#238). Each
  lesson's lines, forms and notes use only words met by every chapter that
  brings its topic in on its own story's walk (#284, #534), and each such
  chapter's lead line is at most 20 words (over 12 is a warning).
  Readiness only grows as you learn, so no reading order can get
  stuck. After editing a story, run
  `./gradlew -PcoreOnly=true :core:stories :core:test`. The story summaries
  and coverage report it writes (`core/build/reports/stories/`) aren't
  committed (#742); main's are on the `generated-docs` branch ("Generated
  reports" in `tools/stories/AGENTS.md`).
- Words: **seen** (has a card, mastery below 40), **known** (40, where
  furigana hides), **mastered** (70).
- Out of its story's own page, a chapter is named by its title, never its place in the story (#1923): stories
  gain chapters before ones already announced (four easy reads moved "Yuki's Song 11 tomorrow" to Ch. 15). Home's
  lines, the Review tab and lock rows say "Yuki's Song: Front row" (core `chapterName`), Home's card and the end
  page's Next the title alone, "Next: Front row" (`ChapterEntry.tag`, `chapterHeading`); one titled as its story
  keeps its number, "The Letter 1". The story page's numbered list, its lock lines and "Chapter 3 done" keep
  numbers, read beside that list.
- A lesson card on Home names the chapter after it by title ("～た, then
  Narita"), or by number where the chapter is titled as its story is ("…,
  then The Letter 1"; core `afterLesson`, #1533). In "what's new" lines (the
  Read cards and rows, a story page's chapter rows) the new words are
  vermilion and the grammar topic's name indigo (`whatsNew`).
- Opening a chapter shows its new grammar's page, then the chapter. New words aren't listed up front:
  they're red and underlined in the text, and tapping one shows it.
  Finishing starts every word
  in it you haven't started as a card (`Repository.startStoryWords`).
- At the end of a chapter, each word you read without tapping counts as a
  small part of a Right answer (`Reviewer.read`) if it's due for review,
  still in learning and last seen on an earlier day, or filled in by the
  reading level on an earlier day and not reviewed yet (`Reviewer.readCounts`,
  #347). A read before the card is due never brings its review forward.
  It gets 6% (`Reviewer.READ_SHARE`) of the stability gain FSRS gives Good
  and keeps its difficulty, since context helps; a learning word moves to
  review, from stability 1 if it has none. Ten reads, counting the one that
  starts the word, take it to mastery 40 (CardsTest). It's logged as a read (`review_log.kind`, as are words marked known),
  so it moves mastery and the words graph but stays out of answer counts,
  recall, the heatmap and the daily review cap.
  Reading as review (#1820, rrw3: the Orchestrator chose reading as review
  and pa70, Lesson Planner the details, recorded on #1820): a word read
  untapped whose Japanese → English card is past its steps and due within 3
  days, or overdue by at most 3 (`Reviewer.READ_CREDIT_DAYS`; longer overdue,
  after a break, takes the 6% as before), is answered Right by the read, with
  FSRS, in place of the 6%, at most once a card a day, furigana or not
  (Lesson Planner on #1881: barring furigana left about 11 credits a day).
  A credit is a Right with the reading shown when the chapter drew furigana
  (or romaji) over the word's kanji anywhere (`Furigana.aided`, app
  `ChapterReader.aidedWords`): taking the word across 40, it holds the
  reading for a bare test, as #1142 has any such Right do (JWJ Orchestrator
  and Lesson Planner on #1881), else it holds nothing. A card whose reading
  is held isn't credited at all: its bare test, due within 3 days, is what
  lets it go (JWJ UX Enthusiast on #1881), so a credit never frees a hold
  (`Reviewer.readCredits`, `readCredit`, settled in `Repository.readWords`). A word still
  the level fill's isn't credited. It's logged as `LogKind.READ_CREDIT`, out of
  answer counts, recall and the miss rates. No migration.
  The end page shows how many words were
  seen, moved to known and moved to mastered, the grammar topic, anyone
  you met (their name with furigana and romaji as a speaker's label has
  them, #1636), and the next chapter: the first in its story you haven't read,
  never one you have (#374), when it's open, else the story Home would offer next, the same pick as Home's card, so a story with nothing new that Home passes over isn't Next (#800, #828), except past the day's new-word limit (Pace, #994).
  A library story the chapter opened isn't Next: under it, "Now open in
  your Library: Rush hour", the name a link to the story's page (#904); the first time, a line under it says the Library holds more stories, optional ones, and the main story carries on either way (#1358, the `library_intro` value). Not on the page that's both the day's stop and the foundation's end, which keeps to the link; the line comes the next time (#1531).
  Read for the first time, a story's last chapter heads its end page
  "Finished: Saving the House" in place of "Chapter 14 done", with no chapter
  title under it, as the reader's top bar has it (W6; the name leads so a title ending in ? or ! reads well); when it
  leaves every foundation and core chapter read (or at your level), the
  page also says "That's every story on the path. From here, read what
  you like from the Library." (core `Finished`, #951). The chapter that
  leaves the foundation done (each of its chapters read, at your level or
  passed over; done before it, nothing) marks it once (#1486), at the
  head of the page in place of the story's (#1530): a 済 seal,
  "N5 stories done" ("Beginner stories done" without JLPT levels shown)
  in pine and "You've read the whole N5 path: 206 chapters, 61 lessons and
  665 words from the N5 stories.", the chapters read and the lessons and
  words they brought, counted from your own record as a story's totals are
  (the words say where they're from, as Home's Words box counts all you've
  seen, #1533). Over the buttons, the path's next core story
  and the Library ("Next, The Letter starts the N4 stories, and the
  Library has more to read whenever you like."), never stories not
  written yet. Home says it once, a quiet line over its card, then gives
  way (core `FoundationDone`, the `foundation_done` value). Until then, and
  for the rest of the study day Home says it, the Read tab's path bar reads
  "N5 stories done · Now in The Letter" (the `foundation_done_day` value,
  #1533). While it does, and the core story Next names has no chapter read,
  Read leads with that story even past the day's new words or with a pile of
  reviews, over the nudge and Easy reads, which otherwise come first; not when
  Easy reads were asked for from the over-limit sheet (#1737). Next naming a
  library story names it as the Read tab heads it: "Next on your path:
  The Bakery on the Hill", or "Next to read: …" once the path's read
  (#1425; it was "Library: …", #951). When the story's next chapter is
  locked, so Next goes elsewhere, a line over Next says what it waits
  on, Home's words line where words hold it ("Miho's Manga waits for 1
  more word: keep reading, or learn it now. Which word ›", #946, saying of
  Next's story what Home's line says of its card, #1428), else
  the gate's count or the chapter's lock row, and opens its lock sheet
  (core `nextHeld`). While the main button is below the screen's foot
  (Bakery 1's six words and four new faces), a copy of it is pinned
  there, the page scrolling above it, and gives way to the button in
  place once that's in view; TalkBack reads only the one in place (#1425).
- Arrival's premise (#1286, words by Lesson Planner): Home's card offering
  a story's first chapter adds a quiet line under it, "Alex has just landed
  in Japan for a year. A room in a Tokyo share house is waiting.", and the
  reader's pane over that chapter, the first time it's read, leads with the
  longer premise ending "Alex tells this story himself.", over the usual
  help line (`PathSeries.premise`, `premiseShort`; `premise` in
  `story.json`). It shows until you move on: once "How to read this →",
  a word or a page turn does, the help takes its place, at any text size
  (#1723: New Housemate's sat over all four pages); reopened part way, the
  chapter shows it again on the page it opens at. Where the pane
  can't hold both whole, always at large text and with a long premise
  (New Housemate's) at 1.0, the premise is alone with "How to read this →"
  under it, never the help cut off mid-line; where even that can't fit at
  its smallest size (The Share House's and New Housemate's at 2.0), the
  short premise Home shows takes its place (`PremiseAndHelp`, #1438, #1723). Alex is met in Arrival 1 with `"premise": true`, so no end
  page says "New face: Alex". The story page keeps the blurb. The Share
  House has one too (#1376: Alex's new home and job, Yuki, and Kenta, met in
  its first chapter, so he's no `premise` meeting); other stories have none.

Not decided or not built yet: example sentences.
