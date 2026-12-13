# Newcomer pass 5: days 43 to 56

A from-zero learner on a 411 × 914 dp phone (1080 × 2400 at 420 dpi), font scale 1.0, light theme (dark looked at once),
fresh install, no level, "Neither" kana. Built from main at e860eb519 (after PRs up to 2062). Days 1 to 42 were played
quickly by a driver (Dec 14, 2026 to Jan 24, 2027, every day, morning and a 7 pm evening visit), then days 43 to 56
(Jan 25 to Feb 7) in full, with every page, card and lesson screenshotted, plus Read, Review, Stats, Settings, the
Dictionary (words, grammar, kana chart), the word pane and dark mode, by hand.

The learner follows Home's card each day and stops at Home's own stop or after about 20 modelled minutes. Every 8th
card and every 8th katakana (20th hiragana) is answered wrong on purpose.

| Days | Dates | What happened |
| --- | --- | --- |
| 43 | Jan 25 | New Housemate 27 and 28: New Housemate finished; Kenta's First Job and The Band open |
| 44 to 51 | Jan 26 to Feb 2 | Kenta's First Job 1 to 8; よう / おう and ないでください lessons |
| 52 | Feb 3 | Kenta's First Job finished (Tanaka-san's Day Off opens in the Library); The Band 1 with the える / られる lesson |
| 53 to 56 | Feb 4 to 7 | The Band 2 to 7; たら lesson |

This skips what passes 1 to 4 and PRs up to 2062 cover.

## Taps

Counted from the driver's log: each kana answer 1 tap and a wrong one's "Wrong." screen 1 more, each card 2 (show,
grade), each page a swipe, each chapter 3 (Home card, Finish, stamp), each lesson 3 (Read button and two scrolls),
each note 2 (open, close), each review or kana sitting 2 (Home card, Done). Visits made for screenshots are left out.

| Day | Kana answers (wrong) | Cards (wrong) | Chapters | Pages | Lessons | Total taps |
| --- | --- | --- | --- | --- | --- | --- |
| 43 | 44 (4) | 38 (5) | 2 | 9 | 0 | 145 |
| 44 | 45 (5) | 42 (5) | 1 | 6 | 0 | 147 |
| 45 | 45 (5) | 36 (5) | 1 | 6 | 0 | 135 |
| 46 | 45 (5) | 38 (4) | 1 | 6 | 0 | 141 |
| 47 | 44 (4) | 33 (4) | 1 | 6 | 1 | 132 |
| 48 | 45 (5) | 35 (5) | 1 | 6 | 0 | 133 |
| 49 | 45 (5) | 22 (3) | 1 | 6 | 1 | 112 |
| 50 | 37 (3) | 44 (5) | 1 | 6 | 0 | 141 |
| 51 | 40 (5) | 28 (4) | 1 | 7 | 0 | 115 |
| 52 | 34 (3) | 20 (2) | 2 | 12 | 1 | 102 |
| 53 | 29 (3) | 34 (4) | 2 | 10 | 0 | 120 |
| 54 | 36 (4) | 28 (4) | 1 | 7 | 0 | 110 |
| 55 | 25 (3) | 24 (3) | 2 | 13 | 1 | 104 |
| 56 | 24 (2) | 34 (4) | 1 | 8 | 0 | 111 |

Days 2 to 42 came to 111 to 164 taps a day (day 1 about 20 before the evening check).

A normal day in weeks 7 and 8: Home's "Kana check" card (1 tap), 25 to 45 kana answers (2 to 3 minutes), Done (1),
Home's chapter or lesson card (1), the lesson's Read button (1 to 3), 6 to 8 page swipes, Finish and the stamp (2), the
end page's Review button (1), 20 to 44 cards (40 to 88 taps), then Home stops the day ("next is a chapter" or Good for
today). One chapter a day, two on days the chapters are short.

First-time screens in days 43 to 56:

- **A story finished, second time** (New Housemate d43, Kenta's First Job d52): the finish page; 1 tap more for "Next story".
- **A new main-line story's premise** (Kenta's First Job 1): the pane leads with it; 0 taps ([kfj-premise](kfj-premise.png)).
- **Library opened by a finish page** (Tanaka-san's Day Off, d52): 1 tap on the link; found again later only by Read,
  scroll, "Short reads · 19", scroll (4 taps).
- **Stats**: Review, Stats (2). **Settings**: gear (1), 2 scrolls. **Dark mode**: gear, Dark, Back (3). **Grammar list**:
  Dictionary, Grammar (2). **Word pane**: 1 tap.

## Interface problems fixed ([PR 2097](https://github.com/DanielPower/JiwaJiwa/pull/2097))

1. **Finish page: two new stories look equally right.** "Next story: Kenta's First Job" and "New story open: The Band"
   were the same underlined ink, so a newcomer couldn't tell which to read. Before: [stop](before-finish-stop.png).
   After: the other story's link is in the quiet ink "Read it again" uses ([after](after-finish.png)).
2. **Story page: a long what's-new squeezes the row.** "3 new · ～なきゃ / ～なくてもいい (have to, don't have to)" wrapped to
   three lines in a 150 dp column and cut the chapter's first line short. Before: [d56](before-band-page.png). After: a
   label over 28 characters goes under the first line, as it already did on narrow phones ([after](after-band-page.png)).

## Interface problems to file (not fixed)

| # | Title | Screenshot | Priority |
| --- | --- | --- | --- |
| I1 | Read tab at the day's stop: 15 easy-read cards ("Easy reads" 3, then "Longer easy reads" 12) come before "More on your path", where the next main chapter is; fold the longer ones (#1929 chose to list them in full) | [top](read-stop-1.png), [3 screens down](read-stop-3.png) | p3 |
| I2 | A library story a finish page opens ("Now open in your Library: Tanaka-san's Day Off") is folded under "Short reads · 19" in the Library, with no "New" mark four days on | [finish](kfj-finished.png), [library](library-d56.png), [short reads](library-short-reads.png) | p3 |
| I3 | Still there (issue 2048): one Wrong takes 電車 from "Mastery 46 of 100" to "2 of 100" in the same sitting, nothing says why | [46](card-densha-46.png), [2](card-densha-2.png), [page](densha-page.png) | p2 (filed) |
| I4 | Kana spacing (issue 2049): the check is 40 kana (44 to 45 answers with retries) every day of week 7, falling on its own to 22 to 26 by the end of week 8 | [d43](home-kana-d43.png), [d55](home-kana-d55.png) | p2 (filed) |

## Wording (for Lesson Planner, not fixed)

| # | Where | Now | Suggested | Screenshot |
| --- | --- | --- | --- | --- |
| W1 | Home's "or" line, Grammar list, reader title | "start The Band: Yuki: The drummer" (chapter titled "Yuki: The drummer", also "Alex: The manga shop", "Sora: Right or left?") | Title the chapter "The drummer" and say whose view another way, so "Story: Chapter" never has two colons | [home](home-yuki-drummer.png), [grammar](grammar-list.png) |
| W2 | Finish page and Home at the stop | "Read Day Off · a short story, no new words" / "or read Day Off · no new words" | Reads as "take a day off": "Read the story Day Off · …" or quote the title | [finish](before-finish-stop.png), [home](home-stop-d43.png) |
| W3 | Finish page | "NEW VOCABULARY · 6 new words today" right over "YOUR WORDS · New 3": two counts of new words | "Today: 6 new words" (the day's count, named as the day's) | [finish](before-finish-stop.png) |
| W4 | Review tab before reading | "Kana and reading come first today. These cards are for after." over an outlined "Review 27 cards now" | "…These cards are for after, or now if you like." | [d43](review-morning-d43.png) |
| W5 | ～よう lesson | Title "～よう / ～おう", summary "～おう / ～よう on a verb…" | One order in both | [lesson](lesson-you.png) |

## Dead ends and surprises

- None blocking. Every Home card led somewhere sensible and every stop gave a reason.
- New English → Japanese cards for long-mastered words (なに, はは, コーヒー) came round on 4 to 5 days of a week (a
  scheduling observation, not changed).
- Home named the same library story ("or New story: Curry for One · Food") on every day it named one, days 19 to 56.
- Dark mode ([Home](dark-home.png), [Review](dark-review.png)), Stats ([stats](stats.png)), Settings
  ([settings](settings.png), pass 4's W5 wording is in) and the word pane ([pane](pane.png)) looked right.
