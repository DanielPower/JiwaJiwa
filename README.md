# #1055 before/after screenshots

Debug APKs from main (`before-*`) and the PR (`after-*`), the same script on an API 35 emulator, fresh install, status bar in demo mode, at font scale 1.0 and 2.0. `cmp.py` decodes each pair to raw RGB with ffmpeg and compares the bytes; its output is `compare.txt`.

Shots: `lesson` (だ / です before Arrival 1), `reader` (Arrival 1), `pane` (ついに tapped), `end` (Arrival 1's end page), `kanalesson` (the vowels' lesson, Neither setup), `kanaask` (the first kana question).

`kanaask` differs: its four answers are shuffled at random each sitting. `rerun/`: `before-x` and `after-x` are main's APK shot twice (it differs from itself along the large あ's edge too, so that's noise); `before-y`/`after-y` are a fresh main/PR pair at 2.0, which differ only in the answer buttons.
