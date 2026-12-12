# Small-screen pass of the intro path

360 × 640 dp emulator (720 × 1280 px, 320 dpi), fresh install, no level, "Neither" kana, main at 4f9fd53aa.
Each sheet shows, left to right: light 1.0, dark 1.0, light 1.3, dark 1.3 (font scale).
Sheets starting `A` are after the fix in DanielPower/small-screen-pass.

Before/after for the PR:
- `02-kana-q.png`, `03-kana-neither.png` → `A02-kana-q-L10.png`, `A03-kana-neither.png`: setup's kana question and the plan a pick brings were below the fold at 1.0.
- `39-review-tab.png` → `A39-review-tab.png`: at 1.3 the Review tab showed "8" with its "Learning" label under the fold.

`A14-wu3-end-morebelow-tried-reverted.png` is a "More below" line tried on the finish page and reverted (it pushed the button into the pinned bar at 1.3).
