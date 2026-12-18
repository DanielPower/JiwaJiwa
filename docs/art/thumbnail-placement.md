# Thumbnails and descriptions: placement and storage

Daniel's ask: every story and every chapter gets an image, and every chapter
gets a short description that primes its scene and the words it brings in.
This doc says where they'd go on each screen, what they cost there, and how
they'd be stored, built and checked. The display is built (#2187) to the
"Recommended" options below; "In the app", at the end, says where it differs.
The art itself, the bucket and the build's download aren't built yet.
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
2. **Text first at large text** (app/AGENTS.md, #498). At text size 1.3
   and up, no screen shows a chapter image or cover: the description takes
   the image's place. No screen loses a line of its text to a picture, and
   nothing is ever cut off.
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
   description is ordinary text, read in place, after the screen's own
   heading.
8. **The main button stays put.** Chapter end pages must show their main
   button on the first screen at 1.0 and 2.0 (#1495, #1503). Nothing here
   adds height above it.

## Writing a description

- **The limit: at most 90 characters, one sentence.** This is the one
  place the limit is stated; the style guide, the story checks and
  `tools/stories/AGENTS.md` point here. It's the display's limit: four
  lines beside the reader-pane image at 1.0, and four lines alone in the
  pane at 2.0 (about 28 characters a line at the 2.0 size, 27 dp type on
  a 33 dp line), where the image is dropped. Nothing is cut off at any
  size. A lower limit wouldn't bring the image back at 2.0: even 70
  characters takes three lines, and a 110 dp image plus three lines is
  more than the 224 dp pane.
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
  - Arrival 4, Out the window: "On the train into Tokyo, Yuki texts again,
    so Alex watches the mountains and fields go by." (90, the mockups' line)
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
- **At large text (1.3 and up)** no image. At 2.0 the pane is 224 dp (y 80–304), and the description fills it alone: full width at the 2.0 body size, four lines at most for 90 characters (the mockup draws it at the measured 27 dp on a 33 dp line, about 28 characters a line). The help line waits until you move on: a word tapped, a page turned or "How to read this →". This is the premise's rule at large text (#1438), so nothing gets cut mid-line.
- **On a story's first chapter, first read**, the premise does the
  description's job: the image sits beside the premise, and the description
  isn't shown. Where the pane can't hold the image and the whole premise
  (large text, or a long premise at 1.0), the image goes and the premise
  keeps its current rules. Text first.
- **A chapter that brings in grammar.** The empty pane says "New in this
  chapter: ～たら, shown in blue." That's content, not help, so it's never
  deferred. At 1.0 it takes the help line's place under the image and
  description. At large text it takes the description's place, and the
  description waits until you move on, as the help line does.
- **An easy read.** Its pane line ("Easy read" and why) stays, in the
  help line's place at 1.0 and after the description at large text, where
  the help line would come.
- **The kana warm-ups** have no pane image. Warm-up 1 opens its first
  word's pane on its own (#843), and the warm-ups' covers are the
  prologue's still life; a picture there would push the tap-a-word lesson
  aside.
- **On a reread**, the same as a first read. It's a cheap reminder of what
  the chapter was.
- **Cost.** No lines, no height and no pages: the pane's height is fixed.
  The help line is deferred at large text only, as it already is under a
  premise.

**Alternative.** The image alone, as a full-width 363 × 136 dp band across
the pane (a 2.67:1 crop of the 3:2 frame, inside the safe box), with the
description in place of the help line on the first tap. It's more picture
and gives a stronger sense of place. But it hides the description behind an
action, and crops people's heads more often. It would also need chapter
images at 960 px wide, not 480 (the band is about 1,090 px at 3×), about
doubling their budget. Choose it only if Lesson Planner rates the image
above the words.

### 2. The finish page (a chapter's end)

**Where.** The blank pane over the end page. It names what Next leads to,
before the reader scrolls to the button.

| Now, 1.0 | Now, 2.0 | Recommended, 1.0 | Recommended, 2.0 |
| --- | --- | --- | --- |
| ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/ch1-end-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/ch1-end-2.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/end-page-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/end-page-2.0.png) |

**Recommended.**

- **At 1.0:** the next chapter's image at 150 × 100 dp, with "Next" (quiet small caps), its title (bold) and its description beside it.
- **At large text (1.3 and up):** no image. "Next" and the title, then the description under them, full width. At 2.0 that's one label line, one title line and four description lines, ending at y 263 of the pane's 304.
- **What it names follows the end page's own Next** (`Repository.endNext`, `DayStop`):
  - When Next is a chapter, show that chapter.
  - At the day's stop, where Good for today leads and Next is outlined under it, the label reads "Tomorrow" in place of "Next".
  - When Next is a library story, show its first open chapter's image.
  - At the path's end, and on the foundation-done page, the pane stays blank. That page has its own 済 heading.
- **Locked Next** (`nextHeld`): no image, and the pane stays blank. The line over Next already says what it waits on.
- **Cost:** none. The pane is reserved space, and the main button doesn't move, so the #1495 check is unchanged.
- **Not a button.** The card isn't tappable and has no ripple; the page's Next button is the one way on. It's a preview, drawn as the pane's other text is, with no border or elevation that would read as a control.
- **Menus come first.** When a menu opens in the pane (the gear's settings, the speed), it replaces the card, as it does the pane's content today, and the card comes back when it closes.
- **TalkBack:** one node, "Next chapter: Landed? The plane is down…", merged with `semantics(mergeDescendants = true)`. Its `traversalIndex` puts it after the page's "Chapter 1 done" heading and its summary, though it's drawn above them, so a TalkBack user hears the chapter is finished before what comes next.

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
- **At large text (1.3 and up):** no image. The description shows only where the premise does today, so the card is exactly today's (the 2.0 shot above). At 2.0 a description would add four lines, about 130 dp, and push the streak and words below the fold. The reader's start pane shows it a tap later anyway.
- **It never moves after it draws.** The description comes from the path index (`path.json`), read with the path at start, so the card is drawn at its full height on Home's first frame. Nothing loads into it afterwards.
- **Cost against the fold:** Home's card is followed by Streak, Words and Recent, none of them buttons. Nothing is pushed off the first screen at 1.0 that a learner needs.

**Alternative.** A full-width 2.67:1 banner across the card's top, 120 dp
tall, with the text under it. It reads as a picture book and is very
inviting. But it adds about 136 dp, and with the description it puts the
streak below the fold on a 914 dp phone. Like the reader's band, it needs
960 px chapter images, about double their budget. On a kana or reviews day the card
would change shape from day to day. Keep it in mind for a fresh install's
first card only (Start here), where Home is otherwise empty.

### 4. A story's page (the chapter list)

**Where.** The cover under the story's title. Each chapter row gets a
thumbnail, and the row you're on gets its description.

| Now, 1.0 | Now, 2.0 | Recommended, 1.0 | Recommended, 2.0 |
| --- | --- | --- | --- |
| ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/story-arrival-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/story-arrival-2.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/story-page-1.0.png) | ![](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/mockups/story-page-2.0.png) |

A level reader's pages, for the library (no mockup):
[The Bakery on the Hill 1.0](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/lv-story-bakery-1.0.png),
[2.0](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/lv-story-bakery-2.0.png);
[Summer in Hokkaido 1.0](https://raw.githubusercontent.com/DanielPower/JiwaJiwa/refs/heads/DanielPower/art-style-guide-screenshots/shots/lv-story-summer-1.0.png).

**Recommended.**

- **The cover banner** is 363 × 182 dp, a 2:1 crop of the 3:2 cover, under the title and above the blurb. It scrolls away with the header (`SeriesHeader`, #869). Cost: 194 dp, once, at the top of a scrolling page.
- **Opened at your place.** The page opens scrolled so the current row is in view, with the row above it showing; a story you haven't started opens at the top, banner and all. Today the current row is below the fold at 1.0 past about 6 read chapters, so this fixes that as well as paying for the banner.
- **Row thumbnails** are 48 × 48 dp square crops, left of the title. The title and preview column narrows by 56 dp. Rows are 68 dp, so a row doesn't grow while its title fits on one line. Of the foundation's chapter titles, the longest few would wrap, adding a line to those rows.
- **Which rows show their image:**
  - read rows and open rows show it;
  - locked rows show a blank `surfaceVariant` tile, the same size, so the column doesn't jump;
  - an image arriving from the CDN fades in over that tile.
- **The current row** (the highlighted next chapter) adds its description under the preview, at most 2 lines at 13 sp in the narrowed column, about +38 dp. No other row has one, so the list stays a list.
- **At large text (1.3 and up):**
  - no banner and no row thumbnails: the header at 2.0 is already long (title, blurb, people), and titles need the width, so rows are as today;
  - the page opens scrolled to the current row, as at 1.0;
  - the current row keeps its description, full width, up to four lines at 2.0 for 90 characters.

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
| Reader, chapter start | 0 lines, 0 dp | 0 lines, 0 dp; no image; help line deferred to the first tap |
| Finish page | 0 lines, 0 dp | 0 lines, 0 dp; no image |
| Home card | +40 to +56 dp (2–3 lines of description) | none (as today) |
| Story page | +194 dp banner (scrolls), +38 dp on the current row, a few long titles wrap; opens at the current row | no banner or thumbnails; up to +4 lines on the current row; opens at the current row |
| Read tab cards | 0 | 0; no images |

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
- **A shared image.** A chapter may set `image_shared` to an earlier
  chapter's id in place of its own `image` (PR 2172): two chapters in the
  same room on the same evening use one picture. It has no brief and no
  image file of its own.
- **The image's path.** No file names its image. The path comes from the chapter's id:
  - `art/chapter/<path id>.webp`, where `<path id>` is the chapter's id (`share-house/morning`, and `share-house/…` for Summer to Snow's chapters too, as their ids are kept);
  - for a chapter with `image_shared`, the shared chapter's path, `art/chapter/<image_shared>.webp`;
  - `art/story/<story id>.webp` for a cover.

  Moving a chapter between stories keeps its id, and so keeps its image. That's the same reason saved progress uses the id.
- **Shipping them** (as PR 2172 does). `description` and `image_shared` go
  in the app's index, `path.json`, read with the path at start, so Home's
  card and every list have them on their first frame and never change
  height after drawing. The whole set is about 693 × 75 bytes, about 52 KB
  (cold start grows by that much, about a tenth of the index). The `image`
  brief is for making the art, not for showing, so it goes in each story's
  `stories/text/` file, read when a chapter opens.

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

- `id` is a chapter or story id. A chapter with `image_shared` has no
  entry of its own: its image is its shared chapter's entry.
- `style` is the style guide's version, and the prompt is rebuilt from it
  plus `people` (blocks from characters.md) plus `scene`, the `image`
  brief as it was when the image was made. With the model, and its seed
  where it takes one, that reproduces the master.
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
  - **Offline:** a missing image is never an error, as a missing clip isn't. Its slot is left out, as one
    the APK lacks is today ("No file, no slot", below), unless the CDN stage keeps its space while it downloads.
- **Total:** the release APK goes from about 29 MB to about 42 MB.

**Alternative: everything in the APK, about +20.7 MB**, to about 50 MB. It's
simpler, with no download path and every image always there. But it means a 50 MB install and first download, all of it before the
first launch. (Updates aren't the issue: Play serves file-level patches,
so an update that changes no image downloads none.) A Play install-time
asset pack would hold the size off the base APK, but not off the download.

### The build

`:core:storyAssets` already writes the stories' assets. It would:

1. copy each chapter's `description` and `image_shared` into `path.json`, and its `image` brief into its story's `stories/text/` file;
2. download the manifest's `ships: "apk"` WebPs from the bucket into
   `app/build/` (cached by `sha256`, so a rebuild downloads nothing), and
   check each hash;
3. package them under `assets/art/`.

When the bucket can't be reached (agent containers, as with `levels.json`),
the build warns and goes on without images. The app leaves their slots out.
CI's release build fails only when a manifest entry marked `ships: "apk"`
can't be downloaded or fails its hash, so a release never ships a broken
or missing image the manifest promised. A chapter with no art yet has no
entry, and never blocks a release while the art is in progress.

### Generating the art

`tools/art/generate_art.py` draws the foundation's and the kana prologue's chapter thumbnails and story
covers with Gemini's image model (#2187). It isn't run in CI and hasn't been run against the API yet; its
tests stub the call (`python3 -m unittest discover tools/art`).

```sh
pip install 'pillow>=10'                 # a real run needs it to write WebP; checked before any call
python3 tools/art/generate_art.py --dry-run                      # every prompt, no calls
python3 tools/art/generate_art.py --dry-run --only arrival/narita
# The style guide's first test set, four of each, as masters only (tools/art/masters/test-set/):
python3 tools/art/generate_art.py --key-file ~/keys/gemini.txt --test-set --runs 4
# One image, to check the API's reply before a batch:
python3 tools/art/generate_art.py --key-file ~/keys/gemini.txt --only arrival/narita
# Draw one again after review:
python3 tools/art/generate_art.py --key-file ~/keys/gemini.txt --only arrival/narita --force
# One story at a time (the guide's "Batch by story"), then everything still without a file:
python3 tools/art/generate_art.py --key-file ~/keys/gemini.txt --story arrival
python3 tools/art/generate_art.py --key-file ~/keys/gemini.txt --delay 2
```

- **Key.** Read from the file `--key-file` names, which must be outside the repo (the script refuses
  one inside it), and never printed or logged. Nothing in the repo holds one, and `.gitignore` keeps the
  usual key file names (`*.key`, `*api-key*`, `.env`, …) out by mistake.
- **What it draws.** Each foundation and prologue story's cover from its `story.json` `image` brief, and
  each of their chapters' thumbnails from its own `image` brief: 344 images today. A chapter with
  `image_shared` is skipped, as the app shows the chapter it names. `--kind core` (repeatable) picks
  other kinds instead.
- **The prompt.** The style guide's fixed style block, then a character block for each person in the scene,
  then the brief as the scene block, names in caps, ending with the rule against lettering, then "Avoid:"
  and the guide's negative prompt. `--dry-run` prints each.
  - *Who's in it:* everyone the brief names, but for someone named only as an owner ("Kenta's village",
    "Kimura-san's house next door"; "Miho's shoulder" does put Miho there), and nobody where it says "No people"
    ("no one else in the picture" keeps whoever it names).
  - *Which lines:* each person's base line, and the variant line (rule 5) from what the brief says right
    after their name ("Kimura-san, indoors, after his fall", "Sora, in his winter coat", "Alex, no coat on",
    "Yuki, dressed for the stage", "Kenta, at work"), else from the season (the brief's first words; snow
    there is winter) and where the scene is (the first place word: a home or other indoors, a shop,
    station or train, or outdoors). A brief that names the line ("Kimura-san (his spring outdoors line)")
    gets that one. Winter at home takes the spring and autumn line, as the sheets say. Kenta always has a hair line and a clothes line, his hair by where the
    chapter comes on the path (short from Spring Next Door's "A big place"); Kimura-san's fall line is
    added through Spring Next Door from chapter 3; Yuki's New Year line covers "The first visit" to "Way
    too soon". A variant goes in under its label without the label's notes to whoever pastes it, and the
    coat "worn open" only in a shop, station or train. Bracketed lines are kept only when they apply (Sora's
    camera from Kenta's Village's "Packing for the village" on, his bag when the brief says he's arriving
    or leaving with it, Yuki's gig bag when she carries her bass out, Sato-san's card from her
    chapter on), without their brackets.
- **References.** A character sheet kept as `tools/art/ref/<name>.png` (or `.jpg`; `alex.png`,
  `kimura-san.png`) is sent with every prompt that names them, up to 14 (`--ref-dir` for another
  folder). None are kept yet.
- **Model.** `MODEL` in the script, pinned (`gemini-3-pro-image`), as the style guide's "One model, one
  version" asks; `--model` tries another for one run. The request and reply shapes are from Google's
  Interactions API docs and untested: run one `--only` image first.
- **Output.** The master, as the model returned it, to `tools/art/masters/` (ignored by git), and the
  shipped WebP to the path the app reads, `app/src/main/assets/art/chapter/<chapter id>.webp` at
  480 × 320 or `art/story/<story id>.webp` at 960 × 640, quality 80, centre-cropped to 3:2. An image
  whose WebP exists is skipped; `--force` draws it again, `--only` (a chapter id, or a story id for its
  cover; repeatable) picks which, and `--story` takes a story's cover and every chapter. A master with no
  WebP is cut again, not drawn again, unless it won't open. The
  test set's masters are kept as `<id>-<n>.png`, one per run, and nothing from it ships.
- **Failures.** A 429, 5xx, timeout, dropped connection or cut-off reply is tried again up to 4 times, after the wait Gemini asks for
  (`Retry-After`), else 5, 10 and 20 s. A reply with no image (a safety block, say) isn't retried. A
  failed image (or one whose bytes won't cut to WebP) is reported and the run goes on; it stops after 3 failures in a row (`--max-failures`), as
  that's a bad key or quota. The failures are listed at the end and the exit status is 1; running again
  draws only what has no file.
- **Cost and time.** About $0.13 an image at 2K (Nano Banana Pro's rate as listed in late 2026; check
  Google's pricing page), so about $46 for all 344 and about $6.50 for the test set at four runs.
  Expect tens of seconds an image, a few hours for the whole set. The masters are a few MB each, about
  1 GB in all; the WebPs about 8 MB.
- **Review before committing.** Run the test set first and judge it as the style guide's "First test
  set" says. Then draw a story at a time, look at each WebP at real size, and go through the guide's
  "Review checklist" (no writing, no spoiler, key objects at 48 dp, crops, characters, palette,
  grayscale, Japan, hands, size). Redraw a failure with `--only <id> --force`.

Until the bucket and manifest above are built, a WebP the script writes ships in the APK once it's
committed (about 8 MB for the set, per "Two ways to ship"), and the app shows it at once.

### The story checks

These go in `StoryCheck`, run by `:core:stories` and `StoryPathTest`.

- **Description present and short.** Every chapter has a `description`
  within the limit in "Writing a description", with no kana or kanji, and
  an `image` brief that starts with a season and has `Key objects:`. This is an
  error for the foundation and kana warm-ups (#2186, rules `art-*` in
  `StoryCheck`); core and library stories are exempt for now.
- **Description names no one early.** Every cast name in a description
  is met by that chapter, or before it, on the story's walk. The same
  for the manifest's `people`. This is the spoiler rule for people.
- **Manifest consistent.** Every entry's `id` is a real chapter or story.
  Every `image_shared` names an earlier chapter on the same story's walk
  that has its own `image`, and no chapter with `image_shared` has a
  manifest entry.
  There's no entry for a removed chapter (as with `Removes chapters:`).
  Every `objects` word is one of the chapter's words. `review` is
  `accepted` for anything that ships.
- **Images present.** A chapter with no accepted image is a warning. It's
  listed in the story report (`core/build/reports/stories/`), so
  progress shows on the `generated-docs` branch next to coverage.

### In the app

Built in #2187. Where it lives:

- **The lookup.** Core `ChapterArt` gives each image's asset path: `art/chapter/<chapter id>.webp`
  (through `image_shared` where it's set) and `art/story/<story id>.webp`. The app reads them from its
  assets (`app/src/main/assets/art/`), so a file put there ships in the APK. The art script writes them
  there. Until the bucket and the build's download exist, that folder is where the art goes.
- **The slot.** One composable, `ArtTile` (`ui/ArtTile.kt`), for every placement: a fixed size, cropped
  from the middle of the frame, on rounded corners, with the dark theme's 1 dp `outlineVariant` border
  and 90% brightness. A locked chapter's is the blank `surfaceVariant` tile. TalkBack skips it.
- **No file, no slot.** A slot whose file isn't in the app is left out, not kept empty (`artShipped`):
  the words take the width a picture would have had, the story page has no banner, Home's card no
  square, and a story with no chapter pictures no row tiles. The art ships in the APK, so whether a
  file is there is known on the first frame, from a folder listing, and never changes while the app
  runs: nothing moves. It changes only with an app update that adds files, which is a new layout
  anyway. A file that is there keeps its slot's space while it decodes, so the picture landing moves
  nothing; a file that won't decode is treated as missing. On a story page with any chapter picture, every row has a tile, so the titles stay in one
  column: its picture, or the blank tile for a locked chapter or one whose picture hasn't shipped.
  Neither way changes the reader pane's height or the pages, and the finish page's main button stays
  on the first screen at 1.0 and 2.0 with Next's picture and without (`ChapterArtBundledTest`). When
  art comes from the CDN, a file not downloaded yet will need its space kept again; that goes behind
  `ArtSource` then (a `pending(path)` answer), not now.
- **The loader.** `AssetArt` lists each folder once (off the main thread at launch, `warm`) and decodes
  at the size drawn with `inSampleSize`, keeping up to 8 MB decoded for scrolling back. No image library.
- **Large text.** `artShown()` is false from text size 1.3, and no screen shows a picture there.
- **Tests.** `ChapterArtTest` (the reader's start pane and the finish page's preview with a file and
  without, at 1.0, 1.3 and 2.0, a picture still decoding, and every story's description at 2.0 with
  "How to read this →" inside the pane; the test source set's placeholder is
  `app/src/test/resources/art/placeholder.webp`) and `ChapterArtBundledTest` (Home, the end page, the
  story page and the Read tab over the bundled stories, with and without the placeholder, and the
  finish page's main button on the first screen at 1.0 and 2.0 in both states).

Where it differs from the recommendations above:

- **The reader's start pane at 1.0.** The picture (100 dp) and the help line under it fill the 152 dp the
  pane has inside its padding, so they're 4 dp apart, not 8. Where the help still isn't whole under them
  (a three-line help), it waits behind "How to read this →", as under a premise. A chapter that brings in
  grammar never puts its line off: when the picture, scene and grammar line don't fit, the scene goes
  under the grammar line without the picture, and failing that the grammar line has the pane and the
  scene waits until you move on, as at large text. Text first. An easy read's line is never put off
  either: after the description, at any size, never behind the link (#1131). Which of these shows is
  decided by the words and whether the picture has shipped, both known on the first frame.
- **The story page's current row** shows its whole description, never cut at two lines (nothing is cut
  off at any size), with its "3 new" under the first line rather than beside the title, so the
  description has the column's width.
- **Empty slots.** The recommendations keep a slot's space before its file ships; the app leaves the
  slot out instead (above, "No file, no slot"), as kept space showed as holes for every learner.
- **Not built yet:** the shared paper-grain overlay, the fade-in from the CDN, the bucket and the
  manifest. TalkBack reads the finish page's preview last on the page, after its buttons, rather than
  straight after the summary: its `traversalIndex` is 1 against the page's 0.
