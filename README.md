# Art style guide: screenshots and mockups

Images for `docs/art/thumbnail-placement.md` on the `DanielPower/art-style-guide` PR. Not for main.

- `shots/`: the app as it is, drawn by Robolectric at 411 × 914 dp (xxhdpi), text sizes 1.0 and 2.0, cropped to the 858 dp above the navigation bar and halved.
- `mockups/`: the same screens with the recommended placements drawn in. The pictures are placeholder shapes, not art.
- `source/`: `ArtShotsBundledTest.kt` (put it in `app/src/test/kotlin/ca/danielpower/jstudy/ui/`, build the dictionary, touch `app/build/art-shots-on`, run `:app:testDebugUnitTest --tests '*ArtShots*'`), and `mock.py` / `mocks.py` (Pillow) that drew the mockups.
