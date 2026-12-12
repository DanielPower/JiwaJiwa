# Newcomer pass, days 1 to 3

Setup: fresh install, Neither kana, no level, 411 × 914 dp, text size 1.0, light mode (dark checked once: fine).
Screens: https://github.com/DanielPower/JiwaJiwa/tree/DanielPower/newcomer-pass-screenshots/newcomer-pass
(raw: https://raw.githubusercontent.com/DanielPower/JiwaJiwa/DanielPower/newcomer-pass-screenshots/newcomer-pass/<name>.png)

## Taps from first launch to the first story line: 21

1. Welcome: Next
2. Kana: Neither
3. Kana: Next
4. Daily reminder: Start (reminder skipped)
5. Home: the "Start here · Warm-up 1" card
6. Five vowels lesson: Practice
7–21. 15 kana answers (one is "Can't listen now" on the sound question). Practice goes straight into Warm-up 1's lines, with no done page in between.

The first real story line (Arrival 1) comes on day 2, after the day-2 kana check, Warm-ups 4 and 5, and the だ / です lesson.

## Interface, fixed (PR #1849)

- The Home Words box showed a "30 days / All" switch over "15 kana so far", where it changed nothing. It is now hidden until there's a graph. (d1-05-home, d1-12-home-stop → after-home-stop)
- On end pages, "Read it again" was in full ink, darker than "One more warm-up" and "Next story". It now uses the quiet colour. (d1-w3-end, d3-a15-end → after-w3-end)

## Interface, to file

- p2: The Review tab's only button at "Done for now" is "Study more", which pulls tomorrow's reviews in. On day 3 that is 22 cards. A newcomer taps the one button. (d3-07-reviewtab)
- p2: Pressing "Good for today" on Arrival 15's end page lands on Home, where the card is "Review 8 cards". The end page never offered those reviews, so stopping turns into more work. #1542 made this split on purpose, but to a newcomer it reads as a contradiction. (d3-a15-end, d3-11-home-stop)
- p2: In a grammar lesson, dialogue with romaji gets squeezed into a narrow column beside the name: アレックス 「うん、/ アレックスだ / よ！」, with よ！」 alone on a line. The romaji widen each character, so the MIN_QUOTE rule doesn't seem to apply. (d3-a9-lesson)
- p2: Home's "seen / known / mastered" are never explained anywhere. "0 known" sits there for days. (d2-10-home)
- p3: The kana answer feedback recolours the options into crimson "Wrong" and pine "Right" tiles. They look exactly like the review grade buttons, though any tap just goes on. (d1-08-wrong)
- p3: The Review tab says "A quick kana check at 12:02 PM" twice on one screen: in the Kana row and under Done for now. (d3-07-reviewtab)
- p3: On the Review tab's first day, the largest heading is "Word reviews start after Arrival 1". The day's actual state, Good for today, is smaller below it. (d1-13-review)
- p3: The Read tab uses "YOUR PATH" for two headings, the progress bar and the story list. The next story's card (Ramen Night) is greyed at the day's stop, so it looks locked. (d3-12-read)
- p3: On day 1, before anything is learned, the Review tab has a red dot that competes with Home's "Start here" card. (d1-05-home)
- p3: Setup says "Step 1" with no total, then "Step 2 of 2". (d1-02, then the reminder step)
- p3: The finish stamp page is an empty dashed box over "Finish", and the read-aloud bar is still shown under it. It takes two taps to finish (the Finish link, then the stamp). (d1-10-stamp)

## Wording (for Lesson Planner)

| Where | Now | Suggested | Shot |
| --- | --- | --- | --- |
| The first review card ever | (no instruction) "Japanese → English", "Show answer" | One line on the first card: "Think of the meaning, then tap Show answer. Then say honestly whether you knew it." | d2-07-card1, d2-08-card1-back |
| Review header | "14 learning", "0 of about 28", "5 due now, plus 9 coming due in the next few minutes." | Explain once why 14 cards take about 28 answers: "New words come back twice today." (The line "New words come back once more…" only shows at card 15.) | d2-07-card1 |
| End page after a chapter, reviews leading | "Review · 8 cards" over "Next: 4. Out the window", with no reason | "Review the words you just read while they're fresh." | d2-a3-end |
| Home after the day's stop, at the noon kana check | "or read Arrival 8 first" (Home had just said "Arrival 8 tomorrow") | "or one more chapter" or nothing, so the stop holds. | d2-12-home-noon |
| Home kana card | "KANA PRACTICE / Kana" | "Quick kana check", matching "A quick kana check at 12:00 PM". | d1-15-home-noon |
| Warm-up end page | "…until they're clear." | "…until you know them at a glance." ("clear" is only explained later, on the practice done page.) | d1-11-end |
| Review tab Kana row | "15 learning · 0 clear" | "15 learning · 0 known well" (same reason). | d1-13-review |
| End page word rows | "I know this" (no consequence given) | One line on the first end page: "I know this skips its reviews." | d2-06-ch1-end |
| Home Words box before the stories | "Words start with Arrival 1." / "once you've read Arrival 1" | "Words start with your first story, Arrival." (A newcomer doesn't know what Arrival is.) | d1-05-home |
| 済 seal (Home, done screens) | The kanji only | Give it an English label or accessible name, "Done". | d1-12-home-stop, d2-09-after-review |
| End page easy read | "Read Rush Hour · no new words" (what is Rush Hour?) | "Read Rush Hour, a short story with words you know". | d3-a15-end |
| Read meter after the warm-up stop, day 1 | "0 of about 20 words today" | Show nothing until words start, or "Words start tomorrow". | d1-14-read |
| Done screen | "Study more brings tomorrow's reviews forward." | Add that it isn't needed: "Only if you want extra practice." | d2-09-after-review |
