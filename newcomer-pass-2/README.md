# Newcomer pass 2: days 4 to 14

A from-zero learner (setup: kana **Neither**, level **None**), on main at 539812dcf plus the fix in the PR. Debug
build, 411 × 914 dp emulator, font scale 1.0, light theme, one look at dark. Days 1 to 3 were played quickly; days 4 to
14 were played fully (Dec 15 to 26, 2026 on the device clock). Each day: the morning, following Home's main card until
"Good for today", then the noon kana check. Days 1 to 3 are covered by the first pass
(`DanielPower/newcomer-pass-screenshots:newcomer-pass/README.md`); PR 1904's setup is not covered again here.

The answers were about 85% right (a bot misses some on purpose), with quick answers. Two states never came up on their own, so
I forced them:
- **Day 12 (Dec 23):** I set "About how long a day" to **5 min** to reach the day's time stop.
- **Day 13:** the review limit can't go below **50**, so I skipped **Dec 24** and played Dec 25 as day 13 to get reviews
  past the limit. That also showed what happens after one missed day.

The review limit stayed at 50 for day 14.

## Tap counts

A tap is one touch: answering a kana question, Show answer and Right/Wrong (2 per card), a page turn, or a button. The
bot always went back through Home, so navigation counts here run about 1 tap a step higher than for someone who takes
the finish page's own button.

| Day | Taps | Kana answers | Card taps | Page turns | Reader / lesson buttons | Home card + navigation |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 4 (Dec 15) | 224 | 27 | 138 | 7 | 20 | 31 |
| 5 | 216 | 63 | 96 | 13 | 17 | 26 |
| 6 | 236 | 37 | 136 | 13 | 18 | 31 |
| 7 (katakana) | 229 | 44 | 110 | 24 | 21 | 27 + Continue, Practice |
| 8 | 269 | 37 | 166 | 16 | 18 | 31 |
| 9 | 259 | 45 | 136 | 24 | 20 | 33 |
| 10 | 295 | 48 | 164 | 30 | 20 | 31 |
| 11 | 340 | 68 | 192 | 29 | 19 | 31 |
| 12 (5 min day) | 95 | 59 | 18 | 6 | 3 | 9 |
| 13 (after a missed day) | 391 | 64 | 224 | 40 | 23 | 39 |
| 14 | 323 | 57 | 178 | 36 | 18 | 34 |

The noon kana check took 3 to 44 taps: 3 to 13 for the kana alone, more when "Now N cards" followed it.

### First time for each feature

- **First word reviews** (day 2, shown again on day 4):
  1. Home card "Review today's words".
  2. Show answer, then Right or Wrong: 2 taps per card.

  The done screen then says "Your first 14 words are known". That's 1 tap to start, and about 40 to 140 card taps a day
  from then on.
- **Katakana start** (day 7):
  1. Home "Kana practice".
  2. Katakana lesson page "Continue".
  3. ア set intro "Practice".
  4. 5 kana × 3 right answers, plus checks.
  5. Done page "Done" or "Now N cards".

  That's 3 taps before the first question.
- **Grammar lesson before a chapter** (every 2 to 3 chapters):
  1. Home "Next · Grammar lesson" card.
  2. Scroll the lesson.
  3. "Read chapter" (at the end of the main part).

  That's 3 taps before the chapter, which then needs about 4 to 7 page turns, "Finish ›" and the stamp.
- **New-word stop** (first on day 4, every day after): no extra tap. The finish page leads with "Good for today", 1 tap
  back Home.
- **Time stop** (day 12, forced): no tap. The review sitting ends on "Good for today" with Home and Keep reviewing.
- **Reviews past today's limit** (day 13, forced by a missed day): 1 tap, the "Keep reviewing · 22 past today's limit"
  button on the done screen, or Home's "or keep reviewing" line.

## Interface: fixed in the PR

1. **Home's reviews card glued the time to the reason, or to the reviews past the limit.** Two examples:
   - "The next chapter would take you past today's new words · About 3 minutes" reads as the new words' time.
   - "54 cards today · 22 more past today's limit · About 7 minutes" reads as the 22's time.

   Now the time sits beside the count it times, and the reason or the reviews past the limit go on a line of their own:
   - "About 1 minute" over "The next chapter would take you past today's new words"
   - "53 cards today · About 7 minutes" over "45 more past today's limit"

   Before: ![](d4b-da164-21-home.png) ![](d13-da987-05-home.png)
   After: ![](a30-50-home-stop-after.png) ![](a30-da40-07-home.png) At text size 2.0: ![](a30-51-home-stop-after-2x.png)

## Interface: to file (not fixed)

| # | Title | Screenshot | Priority |
| --- | --- | --- | --- |
| 1 | A single missed day drops a 12-day streak to "0 days" on Home, with nothing to soften it. This is the moment most likely to make someone quit. | [d13-03-home-after-skip](d13-03-home-after-skip.png) | p2 |
| 2 | The Review tab's red badge (13 to 54) and "Start studying · Kana first, then 31 cards" pull against Home, which leads with reading first. Two places each look like the right next step. | [d4-00-home](d4-00-home.png), [d8-01-reviewtab](d8-01-reviewtab.png) | p2 |
| 3 | The Review tab says "31 cards", then "31 Due" just under it. The kana progress bar's colours have no legend. | [d8-01-reviewtab](d8-01-reviewtab.png) | p3 |
| 4 | Good for today on Home has three equal "or" links under it (an easy read, keep reviewing, read the next chapter now). They look equally right, and nothing marks which one is the gentle default. | [d12-10-home-timestop](d12-10-home-timestop.png), [d13-30-home-final](d13-30-home-final.png) | p3 |
| 5 | On the finish page at the stop, "Reading what you know helps it stick." sits at the fold, and the outlined easy-read button it explains is below it. The page looks as if it ends on a line with no button. | [d5-rd848-05-end](d5-rd848-05-end.png) | p3 |
| 6 | The Read tab's Library list was all "Shown above" rows (5 of them). | [d7-12-read-library](d7-12-read-library.png) | p3 |
| 7 | The Easy reads cards show a romaji line on some and not others (Konbini Run has none, Hokkaido Snow has one). Nothing says why. | [d12-12-read-timestop](d12-12-read-timestop.png) | p3 |
| 8 | The wait screen ("Next card in about 1 minute") has one button, "Done for now". It's unclear whether staying on the screen brings the card. | [d9-rv958-05-stop](d9-rv958-05-stop.png) | p3 |
| 9 | Through day 13 the "past today's limit" count dropped from 22 to 20, 15, 10 and 6 without the learner reviewing (reading credits them). A newcomer can't tell why the number moves. | [d13-rv281-05-stop](d13-rv281-05-stop.png), [d13-30-home-final](d13-30-home-final.png) | p3 |

## Wording (for Lesson Planner, not changed)

| # | Where | Current text | Suggested text | Screenshot |
| --- | --- | --- | --- | --- |
| W1 | Review done screen, day 4 | "Your first 14 words are known" | Home's Words box had shown 8 to 10 known the day before, so "first" reads oddly. Suggest "14 words are known now", or count only those this sitting made known. | [d4b-rv439-05-stop](d4b-rv439-05-stop.png) |
| W2 | Katakana lesson, day 7 | "゛, ゜ and small ャ ュ ョ come later, and work the same way in both" | A Neither learner hasn't met ゛ or small ゃ in hiragana yet on day 7. Suggest "゛, ゜ and small ャ ュ ョ come later." | [d7-01-kata-lesson](d7-01-kata-lesson.png) |
| W3 | Kana set intro | "I know these" (no consequence given) | Add a line under it, such as "Skips their practice; they'll still be checked." | [d7-02-a-intro](d7-02-a-intro.png) |
| W4 | Card back | "sometimes 未だ" (kanji the learner can't read, with no reading) | "sometimes written 未だ", or give its reading | [d4b-rv439-02-back](d4b-rv439-02-back.png) |
| W5 | Card back | A bare "Mastery 9" with no scale | "Mastery 9 of 100", as the pane says "mastery 40 of 100" | [d4b-rv439-02-back](d4b-rv439-02-back.png) |
| W6 | Review done screen, day 10 | "Optional. Brings tomorrow's reviews forward, with any English → Japanese cards waiting." | The learner hasn't met an English → Japanese card yet. Suggest "Optional. Brings tomorrow's reviews forward." until one is unlocked. | [d10-rv273-05-stop](d10-rv273-05-stop.png) |
| W7 | Review done screen, past the limit | "22 more past today's limit." (more what?) | "22 more reviews are past today's limit." | [d13-rv281-05-stop](d13-rv281-05-stop.png) |
| W8 | Home, a missed day's morning | Streak "0 days" | Suggest "Start a new streak today", or keep the old count with a note | [d13-03-home-after-skip](d13-03-home-after-skip.png) |
| W9 | Settings | "New day starts at 04:00" (24-hour), while every other time reads "12:02 PM" | "4:00 AM" on a 12-hour phone | [d12-01-settings](d12-01-settings.png) |
| W10 | Noon kana card | "Kana, then 6 words": the sitting's counter then runs on into the cards, so "6 words" doesn't match what it counts | Count kana and cards together, or say "then 6 word cards" | (noon, day 5) |

Things that read well and need nothing:
- the time stop's screens ("Good for today · You've done a full day's study. The other 35 cards keep for tomorrow.") ([d12-rv289-05-stop](d12-rv289-05-stop.png))
- the past-limit button with its "Optional. They're due today, held back by your review limit."
- the reader pane's "Known · mastery 40 of 100"
- dark mode ([d10-30-home-dark](d10-30-home-dark.png), [d10-31-reader-dark](d10-31-reader-dark.png), [d10-32-pane-dark](d10-32-pane-dark.png))
