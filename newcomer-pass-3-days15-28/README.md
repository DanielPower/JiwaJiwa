# Newcomer pass 3: days 15 to 28

A from-zero learner on a 411 × 914 dp phone (Pixel-sized emulator), font scale 1.0, light theme (dark looked at once),
fresh install, no level, "Neither" kana. Built from main at 2e81dea95. Days 1 to 14 were played quickly
(Dec 14 to 27, 2026), then days 15 to 28 in full, every screen read as someone who has never used the app:

| Day | Date | What happened |
| --- | --- | --- |
| 15 to 17 | Dec 28 to 30 | Summer to Snow; くなる / になる / く lesson, kana set 26 (ー) |
| (rest) | Dec 31 | skipped: one missed day |
| 18 to 22 | Jan 1 to 5 | じゃない, Goodbye, New Housemate starts; んだ / の？, てもいい / てはいけない, あのー / えーと, 方 lessons |
| (gap) | Jan 6, 7 | skipped: two missed days |
| 23 to 28 | Jan 8 to 13 | Welcome back; に行く / へ, けど / が, ましょう / ませんか, と思う / と lessons |

This skips what pass 2's report and PR 1904 (fewer setup taps) already cover. Screenshots are in this folder.

## What the recent changes look like

- **Streak (PR 1955): works.** After one missed day, Home keeps the count and says "Yesterday was a rest day. One rest day
  won't break your streak." ([d18](d18-00-home.png)); Dec 31 shows as an empty circle. After two missed days it says
  "Start a new streak today." and the count is gone, no "0 days" ([d23](d23-00-home.png)).
- **Review tab (PR 1957): works.** Before the day's first chapter: "Reading comes first today. These are here for after.",
  a quiet grey badge, Practice kana as the main button and an outlined "Review 25 cards now"
  ([d16](d16-01-review-morning.png)). After a chapter: "Start studying" and a red badge ([dark](dark-review.png)).
- **Settings time format (PR 1954): works.** "New day starts at 4:00 AM" ([d17](d17-96-settings2.png)), but see the
  stepper layout item below.
- **じゃ reorder (issue 1959): not on main yet** (the issue is still open). じゃ still comes in set 35 with びゃ, on day 26
  ([d26](d26-s1-set1.png)), long after じゃあ (day 10) and the じゃない lesson (day 18), so じゃ had romaji over it in the
  stories for over two weeks.

## Taps

Each kana answer is one tap (plus "Tap to go on" after a wrong one), each card two (show, grade), each chapter its page
swipes plus Finish, the stamp and the end page's button, and each lesson its Read button plus one "More on …" tap. Days 1
to 14 were played quickly, so their counts are rough.

| Day | Kana | Cards | Lessons and stories | Home card taps | Total |
| --- | --- | --- | --- | --- | --- |
| 15 | 74 | 76 | 13 (2 chapters) | 5 | 168 |
| 16 | 60 | 55 | 12 (2) | 5 | 132 |
| 17 | 76 | 55 | 16 (3) | 6 | 153 |
| 18 | 80 | 86 | 8 (1) | 4 | 178 |
| 19 | 82 | 57 | 16 (2) | 5 | 160 |
| 20 | 75 | 54 | 17 (2) | 5 | 151 |
| 21 | 75 | 69 | 14 (2) | 5 | 163 |
| 22 | 74 | 75 | 16 (2) | 5 | 170 |
| 23 (back after 2 days) | 100 | 109 | 14 (2) | 5 | 228 |
| 24 | 77 | 63 | 16 (2) | 5 | 161 |
| 25 | 75 | 71 | 16 (2) | 5 | 167 |
| 26 | 79 | 44 | 9 (1) | 4 | 136 |
| 27 | 78 | 94 | 7 (1) | 4 | 183 |
| 28 | 60 | 69 | 16 (2) | 5 | 150 |

Days 1 to 14 came to about 135 to 170 a day (day 1: 81).

By the third week a day is a fixed shape of about 150 to 180 taps: kana practice (about 75 taps, 5 minutes), one chapter,
reviews, a grammar lesson and a second chapter, then "Good for today". Kana alone are half the taps every day; a day of
checks is always 30 to 40 kana.

First-time screens in days 15 to 28:

- **Rest day:** 0 taps. Home just says so.
- **Welcome back after two days:** 1 tap on the card ("Quick kana check · 58 kana"), 100 kana taps, Done (1), then the
  chapter card (1). The 45 reviews waited until after reading, as the card said.
- **Grammar lesson:** 1 tap on Home's card, a scroll, 1 on "Read <chapter>". "More on …" is 1 more tap, then scroll back
  up to the Read button, which sits above the fold.
- **Kana set lesson:** 1 tap (Practice). Reading a kana lesson again: Dictionary, Kana, Katakana, "Katakana lessons",
  the lesson: 5 taps.
- **Settings time:** gear (1), then scroll.
- **Dark mode:** gear, Dark, Back: 3 taps.

## Interface problems fixed (PR)

1. **Review tab: the "Study days" heading sat alone over a blank gap** when its calendar waited below the fold.
   Before: [d27, 5 days away](d27-away5days-review.png), [d16](d16-01-review-morning.png). After: the heading waits with its
   calendar ([after](after-review-morning.png), [scrolled](after-review-scroll1.png)).
2. **Review tab: the forecast's bars were cut in half at the fold**, with no days under them. Before:
   [d18](d18-80-review-end-am.png). After: the forecast waits below whole ([after](after-review.png)).
3. **Kana lesson word boxes: romaji didn't line up.** In the ー lesson ラーメン pushed its own romaji over, so カレー and
   ケーキ sat in a different column. Before: [d17](d17-s1-set3.png). After: [after](after-long-vowel.png).
4. **End page: the NEW VOCABULARY meter sat between "New 3" and its words**, so it read as a second list heading, and
   "Seen → known" under it read as part of it. It's now its own block above "Your words". Before:
   [d21](d21-c1-end.png), [d25](d25-c2-end.png). After: [after](after-end-meter.png).

## Interface problems to file (not fixed)

| # | Title | Screenshot | Priority |
| --- | --- | --- | --- |
| I1 | A lesson's Read button, cut by the foot of the screen, fades out like the text and looks disabled (by design since #1832, but a newcomer reads it as greyed out) | [d23](d23-c2-lesson0.png) | p3 |
| I2 | Card header "5 learning · 21 due" and "4 of about 33 answered": three numbers that don't add up, and none says what this sitting is | [d15](d15-s3-card05.png) | p3 |
| I3 | Home says "Kana, then 22 word cards", the Review tab "Kana first, then 25 cards" at the same moment (related to pass 2's "31 cards" vs "31 Due") | [Home](dark-home.png), [Review](dark-review.png) | p3 |
| I4 | Settings steppers: "4:00 AM" is wider than the other values, so its − and + crowd it and the steppers don't line up | [d17](d17-96-settings2.png) | p3 |
| I5 | End page "Keep reviewing · 3 cards" is so faint it looks disabled | [d15](d15-c2-end.png) | p3 |
| I6 | The meter says "3 of about 20 words today", but by week 3 the day's time ends at 3 to 6 new words every day (kana checks take about 5 of its 20 minutes); after "Good for today" a learner sees they always fall short of the 20 | [d21](d21-c1-end.png), [d26](d26-90-home-end.png) | p2 |
| I7 | Welcome back's card has two equal "or" links, "read … first" and "read The washing machine again"; a re-read is an odd thing to offer someone just back | [d23](d23-00-home.png) | p3 |

## Wording (for Lesson Planner, not fixed)

| # | Where | Now | Suggested | Screenshot |
| --- | --- | --- | --- | --- |
| W1 | Home after days away | "Quick kana check · 58 kana to check · About 6 minutes" (after 5 days: 130 kana, 11 minutes) | "Kana check · 58 kana · About 6 minutes" ("quick" only when it's a few) | [d23](d23-00-home.png), [5 days](d27-away5days-home.png) |
| W2 | Review tab before reading | "Reading comes first today. These are here for after." over a "Practice kana" button | "Kana and reading come first today. These cards are for after." | [d16](d16-01-review-morning.png) |
| W3 | Lesson title | "くなる / になる / く (become; -ly)" | "(become; -ly, as in quickly)": a bare "-ly" reads as jargon | [d15](d15-c2-lesson0.png) |
| W4 | Card front | No instruction; a first-week learner doesn't know to say the meaning, then tap | A faint "What does it mean? Tap to see." for the first few days | [d15](d15-s3-card05.png) |
| W5 | Read tab path bar | "48 of 413 chapters" | Count the current story or level ("12 of 28 in New Housemate"); 413 is daunting on day 15 | [d15](d15-91-read-end.png) |
| W6 | Kana set example | ぺ in ぺらぺら, "fluent" | A more everyday word (ぺこぺこ, "starving") | [d16](d16-s1-set2.png) |
| W7 | んだ / の？ lesson summary | "ん before だ explains among friends, and ん or の before です, politely… A bare の with a rise asks…" | Split into two sentences, one per form; say "said with a rising voice" rather than "with a rise" | [d19](d19-c2-lesson0.png) |
| W8 | んだ / の？ More | "After a noun or a な word, な comes first" | "After a noun or a な adjective (好き, 元気), add な first": "a な word" isn't a term the app has taught | [d19](d19-c2-more1.png) |
| W9 | けど / が lesson | Doesn't say this が is not the subject が met in week one | Add: "Not the が after a subject (猫が…): this one comes after a whole sentence." | [d24](d24-c2-lesson0.png) |
| W10 | あのー / えーと lesson | Labelled GRAMMAR, with a full lesson page | Fine as a lesson, but its label could say "Words" or "Talking" rather than GRAMMAR | [d21](d21-c2-lesson0.png) |
| W11 | Every lesson's last fold | "What ～ means" comes last, under More, by day 19 | Explain ～ once, early (the first lesson), not at the foot of every page | [d20](d20-c2-more1.png) |
| W12 | ましょう forms table | Column headers "ます" and "LET'S", one Japanese, one English | "Polite" and "Let's", or both in Japanese | [d26](d26-c1-lesson0.png) |
| W13 | Chapter title | New Housemate's "Practice": the end page's button reads "Next: Practice", like kana practice | Retitle, e.g. "Band practice" | [after](after-end-meter.png) |
| W14 | Late common words | ある (day 21), 言う and 作る (days 25 and 26), できる (day 28) and たくさん first come as new words after 140 to 190 others | Check the path's order against frequency: these are among the most common words | [d21](d21-c1-end.png), [d25](d25-c2-end.png), [after](after-end-meter.png) |
| W15 | Summary line (already in issue 1959 L5) | "ate it with relish" | as in 1959 | |

## Dead ends and surprises

- None blocking. Every Home card led somewhere sensible, and the day's stop always came with a reason.
- Surprise: after two missed days the welcome back led with 58 kana (100 taps) before any reading; after five days away
  it would be 130 kana, 11 minutes ([5 days](d27-away5days-home.png)). That's the moment a returning learner is most
  likely to quit. This isn't a scheduling change request, only a note that the card's wording (W1) makes it sound small.
- Dark mode looks right on Home and Review ([Home](dark-home.png), [Review](dark-review.png)).

PR with the four fixes: https://github.com/DanielPower/JiwaJiwa/pull/1984
