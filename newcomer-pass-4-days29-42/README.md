# Newcomer pass 4: days 29 to 42

A from-zero learner on a 411 × 914 dp phone (Pixel-sized emulator), font scale 1.0, light theme (dark looked at once),
fresh install, no level, "Neither" kana. Built from main at caddee1fc (after PRs 1954 to 2016). Days 1 to 28 were played
quickly by a driver (Dec 14, 2026 to Jan 10, 2027, every day, morning and evening), then days 29 to 42 (Jan 11 to 24)
in full: Home, the Review and Read tabs morning and evening, every lesson, chapter page, end page and card, plus
Settings, the Dictionary, the kana chart, the word pane and dark mode once.

| Days | Dates | What happened |
| --- | --- | --- |
| 29 to 33 | Jan 11 to 15 | New Housemate 13 to 17; ましょう / ませんか, と思う / と lessons; katakana combination sets 38 to 42 |
| 34 to 38 | Jan 16 to 20 | New Housemate 18 to 22; 中, とき lessons; "Catch up on reviews" once (day 38) |
| 39 to 42 | Jan 21 to 24 | New Housemate 23 to 28 (finished on day 42); 前に / た後で / てから, だけ lessons; Kenta's First Job opens |

The learner follows Home's card each day and stops at the day's 20 minutes (Home's own stop, or about 20 modelled
minutes). Every 8th card and every 8th katakana (20th hiragana) is answered wrong on purpose.

This skips what passes 1 to 3 and PRs 1954 to 2016 cover.

## Taps

Counted by the driver: every kana answer is one tap ("Tap to go on" after a wrong one is one more), every card two
(show, grade), every page a swipe, each lesson its Read button plus scrolls, each chapter Finish and the stamp, and the
Home card taps. The Review and Read tab visits made for screenshots are left out.

| Day | Kana answers | Cards | Chapters (lessons) | Total taps |
| --- | --- | --- | --- | --- |
| 29 | 66 | 42 | 1 (0) | 174 |
| 30 | 65 | 30 | 1 (1) | 155 |
| 31 | 73 | 29 | 1 (0) | 160 |
| 32 | 84 | 30 | 1 (0) | 176 |
| 33 | 77 | 22 | 1 (1) | 153 |
| 34 | 73 | 30 | 1 (0) | 175 |
| 35 | 81 | 23 | 1 (1) | 156 |
| 36 | 93 | 14 | 1 (0) | 154 |
| 37 | 69 | 22 | 1 (1) | 142 |
| 38 | 73 | 48 | 1 easy read (0) | 194 |
| 39 | 47 | 37 | 2 (1) | 155 |
| 40 | 44 | 34 | 1 (0) | 136 |
| 41 | 45 | 35 | 1 (1) | 140 |
| 42 | 45 | 20 | 2 (0), New Housemate finished | 125 |

Days 3 to 28 came to 140 to 178 taps a day (day 1 about 80; day 2's count is spoiled by a driver loop, really about 160).

A normal day in weeks 5 and 6 is: Home's kana card (1 tap), 40 to 50 kana (45 to 93 taps, 3 to 8 minutes), Done (1),
Home's chapter or lesson card (1), the lesson's Read button (1 to 3), 5 to 7 page swipes, Finish and the stamp (2), the
end page's Review button (1), 20 to 40 cards (40 to 80 taps), then Home says the next chapter is for tomorrow. One
chapter a day; kana answers are still about half of the day's taps in week 6.

First-time screens in days 29 to 42:

- **A story finished** (New Housemate, day 42): 1 tap more than any end page (its "Next story" button); the page shows
  "28 chapters · 74 words · 12 lessons" and a "New story open: The Band" link.
- **A new main-line story** (Kenta's First Job): Home's card names it with its premise line; 1 tap.
- **Catch up on reviews** (day 38): 1 tap on Home's card, same sitting as any review.
- **Settings**: gear (1), 2 scrolls. **Dark mode**: gear, Dark, Back (3). **Kana chart**: Dictionary, Kana (2), opens on
  the day's script (katakana on day 34), as PR 2004 meant. **Word pane**: 1 tap on a word.

## Interface problems fixed ([PR 2047](https://github.com/DanielPower/JiwaJiwa/pull/2047))

1. **Review tab: the kana line ran into its legend**: "A quick kana check at 12:03 PM19 learning · 154 clear", no gap.
   Before: [d29](before-review-kana.png). After: a 12 dp gap ([after](after-review-kana.png)).
2. **Dictionary: unexplained numbers.** Studied words have a bar and a bare number (61, 69, 85) with nothing saying what
   it is. Before: [d34](before-dict.png). After: a quiet "Mastery" heading over the column, the card back's own word
   ([after](after-dict.png)).
3. **Home's words graph jumped to a scale of 500 at 204 words**, so all six weeks lay flat along the foot and the
   learner's progress looked like nothing. Before: [d39](before-graph-d39.png), [d42](before-graph.png). After: steps of
   1, 2, 3, 4, 5, 6 and 8, so 212 words draw on 300 ([after](after-graph.png)).

## Interface problems to file (not fixed)

| # | Title | Screenshot | Priority |
| --- | --- | --- | --- |
| I1 | One Wrong drops a word's mastery from 63 to 6 and its furigana comes back, with nothing saying why; a learner who sees "Mastery 63" then "6" thinks a month's work is gone | [before](card-zuigo-before.png), [after](card-zuigo-after.png) | p2 |
| I2 | Kana checks are still half of every day's taps in week 6 (45 to 93 kana answers a day, 3 to 8 minutes, more answers than word cards), long after the stories stopped needing romaji | [d36 50 kana](home-kana-50.png) | p2 |
| I3 | Review tab: a quarter of the screen is blank between the counts and "More below ↓", because the Study days calendar waits whole below the fold | [morning](review-gap-am.png), [done](review-gap-done.png) | p3 |
| I4 | Settings still says "Kana you can already read: Neither" after six weeks and 209 kana clear; a learner wonders whether to change it, and nothing says what changing it would do | [d34](settings.png) | p3 |
| I5 | Read tab: "More · 1" folds a single library story behind a row | [d29](read-more-1.png) | p3 |
| I6 | Read tab: "Pick what you like ›" floats in a large gap under the LIBRARY label, apart from the cards it's about | [d29](read-library.png) | p3 |
| I7 | A story's finish page is as plain as a chapter's: no seal or line marking the end of a 28-chapter story | [d42](story-finished.png) | p3 |
| I8 | From day 40 two main-line stories are open at once (Kenta's First Job "Follows New Housemate · not finished yet", then The Band); Next on your path is clear, but a newcomer can't tell whether to start the other one | [d40](read-two-stories.png) | p3 |

## Wording (for Lesson Planner, not fixed)

| # | Where | Now | Suggested | Screenshot |
| --- | --- | --- | --- | --- |
| W1 | On stage's end page and 出る's card | "出る でる to leave", but the chapter uses it for a voice coming out: 声、出る？ / 声が出ない | Pin On stage's uses to "to come out (a voice)", or lead the card with "to come out; to leave" | [end](onstage-end.png), [page](onstage-p5.png) |
| W2 | English → Japanese card | "day", answer 日 ひ: "day" could as well be 日 (にち) or 一日 | "day (as in 'that day')" or a note naming the sense | [front](card-day-front.png), [back](card-day-back.png) |
| W3 | Home's kana card | Title "Kana" over "49 kana to check, 3 new" (and "Quick kana check" on days with no new kana) | "Kana check, then 3 new": "Kana" alone says nothing a newcomer can act on | [d28](home-kana-card.png) |
| W4 | Home on day 38 | "Catch up on reviews" over "43 due today": "catch up" and "due today" disagree | "43 due, some from yesterday" | [d38](home-catchup.png) |
| W5 | Settings | "Kana you can already read: Neither" (from setup, after six weeks) | Say what it changes: "At setup you said: Neither. Change it to skip practice for a script you already read." | [d34](settings.png) |
| W6 | Story finish page | "NEW HOUSEMATE · FINISHED" and the chapter's own title as the heading | Head it with the story: "New Housemate finished" and the chapter title under it | [d42](story-finished.png) |

## Dead ends and surprises

- None blocking. Every Home card led somewhere sensible, the day's stop always came with a reason, and the evening
  Home offered the kana check and the few cards left.
- Surprise: the N5 foundation's end is far off. At about one chapter a day in weeks 5 and 6 the learner is at 83 of 413
  path chapters on day 42; the foundation's end page (N5 stories done) would come around day 110, so this pass didn't
  reach it.
- The library has grown to 3 cards plus "Short reads · 13", "Opens as you learn · 55" and "Locked for now · 14" by day 40,
  but Home only ever names one library story ("or New story: Curry for One · Food", the same one on every day it named one, from day 19
  to 42, probably the only open one Home's rule allows), so a newcomer who never opens Read doesn't know there are others.
- The word pane, the kana chart (opens on the day's script) and dark mode ([Home](dark-home.png),
  [Review](dark-review.png), [Read](dark-read.png)) all looked right.
