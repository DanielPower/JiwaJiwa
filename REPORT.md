# Large-text pass of the intro path (font 2.0, light and dark)

Build: origin/main at ded36416a (then rebased on c8aa5d377). Emulator 1080 × 2400, 420 dpi (411 × 914 dp), Android font scale 2.0, fresh install, no level, Neither kana. Days moved by setting the clock to 09:00.

Covered: first launch and setup; Warm-ups 1 to 5 with their kana lessons, practice, notes and end pages; the 12:04 kana check; Arrival 1 to 7 with the だ / です, ～た, が, は and ～ない lessons (summaries, lead lines with speakers, forms tables, More); the reader's help, premise and notes; the word pane; the word page; two review sittings (fronts, backs, mastery, done screens); Home, Read and Review at the day's new-word stop and after its reviews; Arrival 7's finish page at the stop. Dark theme for each kind of screen.

## Fixed in PR #1809 (reviewed by JWJ Architect, no blockers, all checks green)

https://github.com/DanielPower/JiwaJiwa/pull/1809

1. Lone kana in a lesson's English (だ, い, な, は, ～た) floated about 10 dp above the English baseline at font 2.0. Light and dark. Every lesson on the path.
2. A wrapped line of a lesson note could start with a stray space (" but said "wa"" in the は lesson).
3. A Read card's preview romaji was cut mid-word ("shimokitazawa da! tsuini ki…") while the Japanese above it wraps.

Before and after: [https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/pr/ha-lesson-before-after.png](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/pr/ha-lesson-before-after.png), [https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/pr/da-more-before-after.png](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/pr/da-more-before-after.png), [https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/pr/da-summary-dark-before-after.png](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/pr/da-summary-dark-before-after.png), [https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/pr/read-card-romaji-before-after.png](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/pr/read-card-romaji-before-after.png).

## Not fixed: one issue each

### A. A chapter ends on a page of one short line at reader size Largest × 2.0 (the widow rule at the real page height)
- Filed by the orchestrator as #1812 (being fixed in the widow rule).
- Kind: layout. Priority: p2. Light (the same in dark).
- Screen: reader, last page of The Letter, "The group chat".
- Reproduce: font scale 2.0; reader settings, Size Largest; read The Letter, The group chat to the end. Page 55 of 55 holds only 「…だったから。」」, cut from Alex's 「言わないよ。俺も、同じ」 on page 54.
- Screenshots: [p54](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/short-last-page-group-chat-p54.png), [p55](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/short-last-page-group-chat-p55.png).
- StoryLayoutTest with its page height set to ChapterTime.PAGE_HEIGHT (508 dp; a local run, not committed) finds 11, all at 34 × 2.0: share-house/trash-day (コーヒーのゴミ。), yukis-song/meeting-alex (みんなが、笑った。), kentas-village/the-grave-on-the-hill (「だめです。」), the-letter/the-group-chat (だったから。」), saving-the-house/one-more-year (言えません。」), each with and without furigana, and local-trains-south/someday vertical (a column starts with 」).
- On screen: the group chat shows it. Meeting Alex does not: its last page holds アレックス「…泣いてない。」 and みんなが、笑った。 together ([screenshot](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/meeting-alex-last-page-ok.png)), so the 508 model is a little short of the real page there. Trash-day, the grave on the hill, one more year and someday were not reached on screen. Arrival 1 to 7 at the default size never ended on a short page.

### B. Home's kana card splits "About / 1 minute" across lines
- Kind: layout. Priority: p3. Light (the same in dark).
- Screen: Home, the kana practice card ("15 kana to check · About / 1 minute").
- Reproduce: font 2.0, day 1 after the warm-ups, open Home at the quick check's time (12:04).
- The review card already keeps its time whole (reviewTime swaps in no-break spaces); the kana card's line (HomeScreen.kt, aboutMinutes in the kana line) doesn't. Not fixed here as it changes the intro-path snapshot text.
- Screenshot: [https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/home-kana-card-about-minute-split.png](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/home-kana-card-about-minute-split.png)

### C. The finish page's Next splits a count from its unit: "Next: 8. The konbini · 3 / new words"
- Kind: layout. Priority: p3. Light.
- Screen: Arrival 7's finish page at the day's new-word stop (the outlined Next under Good for today).
- Reproduce: font 2.0, read Arrival 1 to 7 on day 2; scroll the finish page to its buttons.
- Screenshot: [https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/finish-next-label-count-split.png](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/finish-next-label-count-split.png)

### D. Switching between light and dark on a finish page scrolls it back to the top
- Kind: layout (state across a configuration change). Priority: p3.
- Screen: Arrival 2's finish page.
- Reproduce: scroll a chapter's finish page down to its buttons, switch the system to dark (adb shell cmd uimode night yes); the page comes back at its top.
- Screenshots: [before](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/finish-page-before-theme-switch.png), [after](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/problems/finish-page-after-theme-switch-scroll-reset.png)

No lesson or story TEXT problems found.

Checked and left alone as deliberate (git log and AGENTS.md): the "More below ↓" fold that holds a line back on setup and the Review tab (#1732); the note pane's "More ▾" cue drawn over its faded last line (ReaderPane MoreCue); 男の人 above 「あっち。」 in Arrival 6, where beside the name the 注 marker would wrap alone (#656); a lesson's Japanese drawn smaller than its English at large text (japaneseCap, #1100); the pinned finish-page button that TalkBack doesn't read twice (#1425).

## Contact sheets
[1 setup and warm-ups](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/sheets/1-setup-warmups.png), [2 day 1 done, day 2 warm-ups](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/sheets/2-day1-done-day2-warmups.png), [3 Arrival 1 to 3 and lessons, before the fix](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/sheets/3-arrival-1-3-lessons-before-fix.png), [4 pane and reviews](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/sheets/4-pane-reviews.png), [5 Arrival 4 to 7 and the day's stop](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/sheets/5-arrival-4-7-day-stop.png), [6 after the fix](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/sheets/6-after-fix.png), [7 short last pages at Largest](https://github.com/DanielPower/JiwaJiwa/blob/DanielPower/large-text-pass-screenshots/sheets/7-short-last-pages-largest.png).

## Not reached
Trash-day, the grave on the hill, one more year and someday on screen (above); sound-to-kana questions (none came up); the over-limit sheet only through my seeding, not on the real path.
