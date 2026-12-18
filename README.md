# Screenshots for #2187: chapter descriptions and picture slots

For the display PR (`DanielPower/fix-issue-2187`). Not for main; kept after the merge.

Drawn by Robolectric on the 411 × 914 dp phone (xxhdpi) over the bundled stories, at text sizes 1.0 and 2.0, as
`docs/art/thumbnail-placement.md`'s shots were. A fresh install that reads Arrival 1 to 4 over two days, then the
next morning; and a learner at N4 for the library.

- `before/`: main, without the change.
- `after/`: the PR with no art shipped: a slot with no file is left out (UX review), so these are the screens a learner
  sees until the art ships.
- `with-image/`: the PR with every slot drawing a placeholder (`app/src/test/resources/art/placeholder.webp`, flat
  shapes, not art), to show the look once a file ships for every slot.
- `cmp/`: before, after and with image side by side, at 1.0 and 2.0 (`*-full-*` and lesson shots left out).
- `source/`: the shot tests (`ArtShotsBundledTest.kt` for the PR, `.main.kt` for main). Put one in
  `app/src/test/kotlin/ca/danielpower/jstudy/ui/`, build the dictionary, touch `app/build/art-shots-on` (and
  `app/build/art-shots-image` for the placeholder), and run
  `./gradlew -Pbundled=required :app:testDebugUnitTest --tests '*ArtShots*'`.

Screens: `home-first` (fresh install, Arrival 1 with its premise), `home-day3` (a chapter card with its description),
`ch1-reader` and `next-reader` (the start pane), `ch1-end` and `next-end` (the finish page's Next preview),
`story-arrival` and `story-arrival-day3` (cover, row thumbnails, the current row's description), `read` and
`lv-read` (Read tab covers), `lv-story-*` (library story pages), and dark versions of Home and Read.
