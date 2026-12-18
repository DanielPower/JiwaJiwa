# Thumbnails and descriptions: placement and storage

Daniel's ask: every story and every chapter gets an image, and every chapter
gets a short description that primes its scene and the words it brings in.
This doc says where they'd go on each screen, what they cost there, and how
they'd be stored, built and checked. It's a proposal: nothing here is built.
The [style guide](style-guide.md) covers how the images look, and
[characters.md](characters.md) covers who's in them.

**Screenshots.** The images are on the
[`DanielPower/art-style-guide-screenshots`](https://github.com/DanielPower/JiwaJiwa/tree/DanielPower/art-style-guide-screenshots)
branch, not in main's tree. `shots/` holds the app as it is. They're drawn by
Robolectric at 411 × 914 dp, with the bundled stories at text sizes 1.0 and
2.0, and cropped to the app's 858 dp above the navigation bar.
`mockups/` holds the same screens with the recommended placement drawn in.
`source/` holds the test that took them and the scripts that drew the
mockups. The pictures in the mockups are flat placeholder shapes, not
proposed art.

The base URL for every image below is
`https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/`.

## Principles

These hold on every screen.

1. **Use space the app already reserves.** The reader's word pane has a
   fixed height on a chapter's pages, the stamp's page and the end page
   (#2137). At a chapter's start it holds only the help line or the
   premise. On the end page it's blank. An image there costs no lines and
   moves nothing.
2. **Text first at large text** (app/AGENTS.md, #498). At 2.0, images
   shrink, move under the text or go, and the description stays. No
   screen loses a line of its text to a picture.
3. **One job per colour.** The image is a picture on its own paper card.
   No UI colour is added for it. "Next" over the end page's image is the
   existing quiet small-caps label, in `onSurfaceVariant`, not vermilion.
   The description is in ordinary ink.
4. **English-only UI.** Descriptions are English. The images hold no
   lettering (style guide, rule 1).
5. **Never a spoiler.** A locked chapter shows a blank sand tile in place of
   its image, and its description isn't shown. A chapter's own image and
   description show only its setup (style guide, rule 2).
6. **One image per screen, but for lists.** A list (the story page, the
   Read tab) has a small one on each row. Other screens have at most one.
7. **Decorative for TalkBack.** The image has no content description. The
   description is ordinary text, read in place.
8. **The main button stays put.** Chapter end pages must show their main
   button on the first screen at 1.0 and 2.0 (#1495, #1503). Nothing here
   adds height above it.

## Writing a description

- **The limit: at most 90 characters**, as one sentence or two short ones.
  This is the one place the limit is stated; the style guide, the story
  checks and `tools/stories/AGENTS.md` point here. It's the display's
  limit: four lines beside the reader-pane image at 1.0, three under it at
  2.0. Longer is cut off at 2.0.
- Say who's there and what the scene is about, at its start. Name two or
  three of the scene's key objects with the plain English of the chapter's
  new words. A reader who has just read "ticket machine" taps 券売機 with an
  idea already. Don't translate the words in brackets, and don't write
  Japanese.
- Setup only. The description says what the chapter opens on, never how
  it ends. "Kimura-san has a letter for the house", not what the letter
  says.
- Name only people met by this chapter on its story's walk (the check
  below enforces it). A newcomer is "a new housemate", not Sora.
- Present tense, plain, friendly: the house style for user-facing text.
- Examples:
  - Arrival 4, Out the window: "On the train into Tokyo, Yuki texts, and
    Alex can't stop looking out the window." (80)
  - Ramen Night 1, The ticket machine: "At the ramen shop, Alex faces a
    ticket machine full of buttons he can't read." (77)
  - The Letter 1: "A hot September evening at the house, until Kimura-san
    comes to the door with a letter." (87)
- A story keeps its `blurb` as its description. It has no new field.

## Screen by screen

Every cost below is measured on the 411 × 914 dp phone at 1.0 and 2.0.

### 1. The reader, at a chapter's start

**Where.** The word pane over the first page, before the reader taps a
word or turns a page. Today the pane shows the help line, or a story's
premise on a story's first chapter (#1286). Once you move on, the pane goes
back to the help line, as the premise does today (#1723).

| Now, 1.0 | Now, 2.0 | Recommended, 1.0 | Recommended, 2.0 | Alternative, 1.0 |
| --- | --- | --- | --- | --- |
| ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/next-reader-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/next-reader-2.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/reader-start-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/reader-start-2.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/reader-start-alt-1.0.png) |

**Recommended.**

- **At 1.0** the pane is 160 dp tall (y 64–224):
  - the chapter's image at 150 × 100 dp on the left, the full 3:2 frame on its paper card;
  - the description beside it, in a 201 dp column at the pane's 14 sp body size, which takes three to four lines;
  - the help line under both, as today.
- **At 2.0** the pane is 224 dp (y 80–304):
  - the image at 165 × 110 dp, centred;
  - the description under it, full width at the 2.0 size, three lines at most;
  - the help line waits until you move on: a word tapped, a page turned or "How to read this →". This is the premise's rule at large text (#1438), so nothing gets cut mid-line.
- **On a story's first chapter, first read**, the premise does the
  description's job: the image sits beside the premise, and the description
  isn't shown. Where the pane can't hold the image and the whole premise (at
  2.0, or with a long premise), the image goes and the premise keeps its
  current rules. Text first.
- **On a reread**, the same as a first read. It's a cheap reminder of what
  the chapter was.
- **Cost.** No lines, no height and no pages: the pane's height is fixed.
  The help line is deferred at 2.0 only, as it already is under a
  premise.

**Alternative.** The image alone, as a full-width 363 × 136 dp band across
the pane (a 2.67:1 crop of the 3:2 frame, inside the safe box), with the
description in place of the help line on the first tap. It's more picture
and gives a stronger sense of place. But it hides the description behind an
action, and crops people's heads more often. Choose it only if Lesson
Planner rates the image above the words.

### 2. The finish page (a chapter's end)

**Where.** The blank pane over the end page. It names what Next leads to,
before the reader scrolls to the button.

| Now, 1.0 | Now, 2.0 | Recommended, 1.0 | Recommended, 2.0 |
| --- | --- | --- | --- |
| ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/ch1-end-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/ch1-end-2.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/end-page-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/end-page-2.0.png) |

**Recommended.**

- **At 1.0:** the next chapter's image at 150 × 100 dp, with "Next" (quiet small caps), its title (bold) and its description beside it.
- **At 2.0:** the image and the label and title on one row, and the description under them, full width. Four lines fit in the 224 dp pane.
- **What it names follows the end page's own Next** (`Repository.endNext`, `DayStop`):
  - When Next is a chapter, show that chapter.
  - At the day's stop, where Good for today leads and Next is outlined under it, the label reads "Tomorrow" in place of "Next".
  - When Next is a library story, show its first open chapter's image.
  - At the path's end, and on the foundation-done page, the pane stays blank. That page has its own 済 heading.
- **Locked Next** (`nextHeld`): no image, and the pane stays blank. The line over Next already says what it waits on.
- **Cost:** none. The pane is reserved space, and the main button doesn't move, so the #1495 check is unchanged.
- **TalkBack:** one node, "Next chapter: Landed? The plane is down…". It's read first, as the pane is at the top. The page's "Chapter 1 done" heading stays the first heading.

**Alternative.** A 64 × 64 dp square thumbnail on the Next button's left
(or the outlined Next button's, at the stop). The description stays off this
page. It ties the image to the action. But it widens the button's row, and
at 2.0 the button's label "Next: Landed?" would wrap. It also adds height
right where #1495 measures. Not recommended.

### 3. Home's next-step card

**Where.** The card at the top of Home, when it offers a chapter: Start
here, Next, Easy read, New chapters, or a lesson's chapter after its lesson.
Not on the reviews, kana, Waiting or Good for today cards. Those aren't a
scene, and Good for today names tomorrow's chapter only in its text.

| Now, 1.0 | Now, 2.0 (also the recommended 2.0) | Recommended, 1.0 | Alternative, 1.0 |
| --- | --- | --- | --- |
| ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/home-first-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/home-first-2.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/home-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/home-alt-1.0.png) |

**Recommended.**

- **At 1.0:** a 72 × 72 dp square crop (the safe box's centre) at the card's left, and the card's text column moves right by 84 dp.
- **One description slot under the card's lines:**
  - for a story's first chapter, the short premise, which is already there today;
  - otherwise, the chapter's description.
- **Cost at 1.0:** the narrower column wraps the premise to four lines, so the card grows by about 40 dp, from 128 to 168 dp. For an ordinary chapter the card grows by its description, three lines in the 190 dp column at 13 sp, about 56 dp.
- **At large text (1.3 and up):** no image. The description shows only where the premise does today, so the card is exactly today's (the 2.0 shot above). At 2.0 a description would add five lines, about 150 dp, and push the streak and words below the fold. The reader's start pane shows it a tap later anyway.
- **Cost against the fold:** Home's card is followed by Streak, Words and Recent, none of them buttons. Nothing is pushed off the first screen at 1.0 that a learner needs.

**Alternative.** A full-width 2.67:1 banner across the card's top, 120 dp
tall, with the text under it. It reads as a picture book and is very
inviting. But it adds about 136 dp, and with the description it puts the
streak below the fold on a 914 dp phone. On a kana or reviews day the card
would change shape from day to day. Keep it in mind for a fresh install's
first card only (Start here), where Home is otherwise empty.

### 4. A story's page (the chapter list)

**Where.** The cover under the story's title. Each chapter row gets a
thumbnail, and the row you're on gets its description.

| Now, 1.0 | Now, 2.0 | Recommended, 1.0 |
| --- | --- | --- |
| ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/story-arrival-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/story-arrival-2.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/story-page-1.0.png) |

A level reader's pages, for the library (no mockup):
[The Bakery on the Hill 1.0](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/lv-story-bakery-1.0.png),
[2.0](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/lv-story-bakery-2.0.png);
[Summer in Hokkaido 1.0](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/lv-story-summer-1.0.png).

**Recommended.**

- **The cover banner** is 363 × 182 dp, a 2:1 crop of the 3:2 cover, under the title and above the blurb. It scrolls away with the header (`SeriesHeader`, #869). Cost: 194 dp, once, at the top of a scrolling page. The first chapter rows move down by that much at 1.0, but the current row stays on the first screen for stories of up to about 6 read chapters. The page already scrolls, and the next chapter is a tap from Home or Read, not from here.
- **Row thumbnails** are 48 × 48 dp square crops, left of the title. The title and preview column narrows by 56 dp. Rows are 68 dp, so a row doesn't grow while its title fits on one line. Of the foundation's chapter titles, the longest few would wrap, adding a line to those rows.
- **Which rows show their image:**
  - read rows and open rows show it;
  - locked rows show a blank `surfaceVariant` tile, the same size, so the column doesn't jump;
  - an image arriving from the CDN fades in over that tile.
- **The current row** (the highlighted next chapter) adds its description under the preview, at most 2 lines at 13 sp in the narrowed column, about +38 dp. No other row has one, so the list stays a list.
- **At large text (1.3 and up):**
  - no row thumbnails, as titles need the width, so rows are as today;
  - the banner stays, at full width (it's the page's picture, and it scrolls away);
  - the current row keeps its description, up to 3 lines.

**Alternative.** The banner only, with no row images. It's quieter and
cheaper, and it fits the "one image per screen" spirit. But it gives up
the scan-by-picture that makes 30-chapter stories easy to find your place
in, and that is most of what row images are for.

### 5. The Read tab and the Library

**Where.** The cover, on each story card (Next on your path, Also open,
Easy reads, the Library's cards).

| Now, 1.0 | Now, 2.0 | Recommended, 1.0 | Level reader now, 1.0 | Level reader, recommended |
| --- | --- | --- | --- | --- |
| ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/read-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/read-2.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/read-card-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/lv-read-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/read-cards-level-1.0.png) |

**Recommended.**

- **Placement:** a 56 × 56 dp square crop of the cover at each card's top right, beside the title and the first preview line.
- **Card text:** the title and preview lines lose 64 dp of width on their first two rows. Titles of up to about 20 characters still fit, and a longer one wraps beside the image rather than under it. The card's height is unchanged at 1.0 for every foundation and core title.
- **No row images:** folded rows (Shown above, Read · N, Opens as you learn, Locked for now, Short reads) stay text. They're summaries, and images there would be the clutter the folds exist to remove.
- **Easy reads** (a story with nothing new) use the chapter's own thumbnail, not the cover, since the card names one chapter.
- **At large text (1.3 and up):** no images on the cards.
- **Cost:** none at 1.0. At 2.0 nothing changes.

**Alternative.** A 2.67:1 cover band across the top of the "Next on your
path" card only, with no images on the other cards. It's one strong
picture where the next step is, and it adds about 136 dp on one card. Worth
it if the covers turn out better than the chapter art.

### 6. Places with no image

- **Lock sheets and locked rows.** A locked chapter's image is a spoiler
  of what's to come. Blank tile.
- **The grammar lesson before a chapter.** The lesson's pane is for its
  words, and the lesson leads into the chapter, whose start pane has the
  image a moment later.
- **Review cards, kana practice, the Dictionary and Settings.** No scene.
  (Example-sentence art isn't part of this.)
- **Home's "or New story" line, and its other "or" lines.** These are
  quiet one-line links. An image would make one shout.
- **Notifications.** The reminder stays text.

## What it costs, in one table

| Screen | 1.0 | 2.0 |
| --- | --- | --- |
| Reader, chapter start | 0 lines, 0 dp | 0 lines, 0 dp; help line deferred to the first tap |
| Finish page | 0 lines, 0 dp | 0 lines, 0 dp |
| Home card | +40 to +56 dp (2–3 lines of description) | none (as today) |
| Story page | +194 dp banner (scrolls), +38 dp on the current row, a few long titles wrap | +194 dp banner, +3 lines on the current row |
| Read tab cards | 0 | 0 |

## Storage

### In the story data

- **The description and the brief.** Each chapter's JSON has a `description`
  and an `image` brief next to `title` and `plot` (#2169; PR 2172 adds them
  for Arrival to The Share House, and `tools/stories/AGENTS.md` documents
  them):
  ```json
  {
    "title": "Out the window",
    "description": "On the train into Tokyo, Yuki texts, and Alex can't stop looking out the window.",
    "image": "Early spring, bright day, inside a commuter train … Key objects: the train window, the mountains outside, the phone.",
    "plot": "…"
  }
  ```
  `plot` stays the writers' note and may give the ending away. `description`
  is the reader's line, written to the rules above. `image` is the brief the
  prompt's scene block is built from, written to the style guide's scene
  block rules.
- **The cover's text and brief.** A story's cover uses its `blurb` as its
  text. `story.json` has an `image` brief for the cover, written to the style
  guide's "What a cover shows".
- **The image's path.** Neither file names its image. The path comes from the chapter's id:
  - `art/chapter/<path id>.webp`, where `<path id>` is the chapter's id (`share-house/morning`, and `share-house/…` for Summer to Snow's chapters too, as their ids are kept);
  - `art/story/<story id>.webp` for a cover.

  Moving a chapter between stories keeps its id, and so keeps its image. That's the same reason saved progress uses the id.
- **Shipping the descriptions.** They don't go in `path.json`, which is read at cold start (#710). They go in each story's `stories/text/` file, which is read when a chapter opens. Home's card needs one, so it reads that one story's file in the background after Home's first frame, and the card shows the description when it's ready. The whole set is about 693 × 75 bytes, about 52 KB.

### The manifest

`tools/art/manifest.json`, committed, one entry per image:

```json
{
  "id": "arrival/out-the-window",
  "kind": "chapter",
  "style": 1,
  "model": "pinned model name and version",
  "seed": 184467,
  "people": ["ALEX", "YUKI"],
  "scene": "Early spring, bright day, inside a commuter train …",
  "objects": [
    { "object": "train window", "words": ["電車", "窓"] },
    { "object": "phone", "words": ["携帯"] }
  ],
  "review": "accepted",
  "sha256": "…",
  "bytes": 21734,
  "ships": "apk"
}
```

- `style` is the style guide's version, and the prompt is rebuilt from it
  plus `people` (blocks from characters.md) plus `scene`, the `image`
  brief as it was when the image was made. So a fixed seed
  and model reproduce the master.
- `objects` holds the key objects and the chapter words they prime. The check
  holds the words to the chapter's own words.
- `sha256` and `bytes` are the shipped WebP's, so the build can verify what it
  downloads.
- `ships` says whether the image goes in the APK or comes from the CDN (below).

## Build, checks and size

### Where the files live

The masters (1536 × 1024 PNG) and the shipped WebPs live in the story-audio
Spaces bucket, under `art/`, not in git. This follows the audio clips
("Recorded story audio" in AGENTS.md) and `levels.json`, and it keeps about
20 MB of binaries, re-rolled during review, out of the repo's history.

### Two ways to ship

**Recommended: hybrid, about +13 MB.**

- **In the APK:**
  - every story cover (92 × about 60 KB ≈ 5.5 MB), since the Read tab and story pages need them offline at once;
  - the kana prologue's and the foundation's chapter images (332 × about 22 KB ≈ 7.3 MB). Those are a new learner's first months, and should be there offline from the first launch, as the kana clips are.
- **From the CDN:**
  - core and library chapter images (361, about 8 MB).
  - **Fetching:** fetched with a chapter's clips when the chapter opens, and for a whole story when its page opens. A story's images are under 1 MB, so fetched on mobile data too, as audio is.
  - **Caching:** kept in the app's files.
  - **Offline:** a missing image is never an error, as a missing clip isn't. The blank tile shows.
- **Total:** the release APK goes from about 29 MB to about 42 MB.

**Alternative: everything in the APK, about +20.7 MB**, to about 50 MB. It's
simpler, with no download path and every image always there. But it means
every update of any image re-ships the whole set. A Play install-time
asset pack would hold the size off the base APK, but not off the download.

### The build

`:core:storyAssets` already writes the stories' assets. It would:

1. copy each chapter's `description` into its story's `stories/text/` file;
2. download the manifest's `ships: "apk"` WebPs from the bucket into
   `app/build/` (cached by `sha256`, so a rebuild downloads nothing), and
   check each hash;
3. package them under `assets/art/`.

When the bucket can't be reached (agent containers, as with `levels.json`),
the build warns and goes on without images. The app shows the blank tiles.
CI's release build should fail instead, so no release ships without its art.

### The story checks

These go in `StoryCheck`, run by `:core:stories` and `StoryPathTest`.

- **Description present and short.** Every chapter has a `description`
  within the limit in "Writing a description", with no kana or kanji, and
  an `image` brief that starts with a season and ends with `Key objects:`. While art is in
  progress this is a warning, and an error once Daniel says the set is
  done.
- **Description names no one early.** Every cast name in a description
  is met by that chapter, or before it, on the story's walk. The same
  for the manifest's `people`. This is the spoiler rule for people.
- **Manifest consistent.** Every entry's `id` is a real chapter or story.
  There's no entry for a removed chapter (as with `Removes chapters:`).
  Every `objects` word is one of the chapter's words. `review` is
  `accepted` for anything that ships.
- **Images present.** A chapter with no accepted image is a warning. It's
  listed in the story report (`core/build/reports/stories/`), so
  progress shows on the `generated-docs` branch next to coverage.

### In the app

None of this is built here. When it is, it needs:

- A small image loader that decodes WebP at the size drawn, with
  `inSampleSize`, so a 48 dp row doesn't hold a 480 px bitmap. The app has
  no image library today, and one isn't needed for this.
- The image card (paper corners, the dark theme's border and 90% filter),
  one composable for every placement.
- Rows in `ScreenSemanticsTest` and the bundled tests that keep #1495's
  button rule, run with images present and absent.
- A mockup check with Daniel before any screen changes (vision and scope:
  mockup before UI). This doc's mockups are that first round.
