# Illustration style guide

Every story gets a cover and every chapter gets a thumbnail and a one- or
two-line description (Daniel's request). A thumbnail primes the scene and its
words before the learner reads, and it makes the app look finished. That is
about 790 images: 92 covers and 693 chapter thumbnails, as of December 2026.
An image model will draw them, so the style has to stay the same across
hundreds of separate generations.

This guide covers the style, the palette, the framing, the rules every image
follows, the prompt template, the review checklist and a first test set.
[characters.md](characters.md) has the people.
[thumbnail-placement.md](thumbnail-placement.md) covers where the images and
descriptions go in the app, how they're stored, and what they cost.

Nothing here is built yet. This guide is the brief for when the image model's
API key arrives.

## The style: flat cut-paper shapes on washi

**Pick: flat colour shapes with a fine ink outline, on warm paper, with a
light paper grain.** Think of a picture-book cut-paper collage or a
risograph print in a small palette. It is not watercolour, not anime cel
shading, and not photographic.

Why this style:

- **It matches the app.** The app's design is "Washi": unbleached paper,
  sumi ink and one vermilion seal (`app/AGENTS.md`, "Design: Washi"). Flat
  shapes on paper, with ink lines, look like they belong next to the 読了
  stamp and the paper cards.
- **Models keep it consistent.** Image models hold a flat, limited-palette
  style much better than watercolour. Watercolour's bleeds, blooms and
  paper texture come out different every time, so 790 images would drift.
  Flat fills give little room to drift, and the palette can be checked by
  machine (see "Checking an image").
- **It reads when small.** Most images show at 48 to 72 dp. Flat shapes with
  a clear outline still read at that size. Soft washes and fine detail
  turn to mud.
- **It compresses well.** Flat areas compress about 3 to 5 times smaller
  in WebP than painterly textures. That matters for 790 images in an APK
  (budget below).
- **It avoids the uncanny and the cute extremes.** Simple faces with dots
  or short strokes for eyes suit the stories, which are for adults: quiet,
  everyday and warm. The faces aren't chibi or anime-styled, and not
  realistic.

The grain is added after generation, not by the model (see "Consistency").
Then every image has exactly the same paper.

## Palette

Every colour in an image comes from this list. The hues are the app's own
(`app/src/main/kotlin/ca/danielpower/jstudy/ui/Theme.kt`), each at full
strength, at 55% over paper and at 25% over paper. Skin and hair tones are
added (they're decided here, as the theme has none).

| Name | Hex | From | Use in art |
| --- | --- | --- | --- |
| Paper | `#F6ECDA` | `background` | Default background, walls, sky on a grey day |
| Cream | `#FCF6EA` | `surfaceContainerLow` | Highlights, white objects, paper, snow |
| Sand | `#ECDDC4` | `surfaceVariant` | Floors, tatami, sand, plaster |
| Line light | `#E3D3B9` | `outlineVariant` | Faint inner lines, wood grain |
| Ink 25 | `#C3B9A9` | ink over paper | Shadows on light things, concrete, grey clothes |
| Ink 55 | `#867B6F` | ink over paper | Asphalt, dark grey clothes, far buildings |
| Umber | `#6A5848` | `onSurfaceVariant` | Wood, brown hair, leather, tree trunks |
| Ink | `#2A1F17` | `onSurface` | The outline, black hair, suits, night sky |
| Vermilion | `#B5381C` | `primary` | **The one accent** (see the rule below) |
| Vermilion 55 | `#D28972` | | Sunset, cheeks, terracotta, soft red cloth |
| Vermilion 25 | `#E6BFAA` | | Warm light, blossom pink in shade |
| Indigo | `#2E5B9E` | `secondary` | Denim, navy uniforms, deep water, train livery |
| Indigo 55 | `#889CB9` | | Sky, distant hills, a phone's lit screen |
| Indigo 25 | `#C4C8CB` | | Overcast sky, window glass, shadow on snow |
| Ochre | `#77560F` | `tertiary` | Mustard cloth, old wood, a bass's body |
| Ochre 55 | `#B09A6A` | | Straw, cardboard, tea, a beige coat |
| Ochre 25 | `#D6C6A7` | | Tatami, bread, sand in sun |
| Verdigris | `#356160` | `washi.verdigris` | Deep green-blue cloth, old copper, sea in shadow |
| Verdigris 55 | `#8CA097` | | Sea, mountains in haze |
| Verdigris 25 | `#C6C9BC` | | Mist, pale walls |
| Pine | `#3D6936` | `washi.pine` | Leaves, pines, a manga-shop apron |
| Pine 55 | `#90A480` | | Grass, summer trees |
| Pine 25 | `#C8CBB1` | | Spring green, moss in shade |
| Skin 1 | `#F1D3B8` | decided here | Light skin |
| Skin 2 | `#DDB08A` | decided here | Medium skin |
| Skin 3 | `#B47E57` | decided here | Deeper skin, tanned skin |
| Hair brown | `#5A3D2B` | decided here | Dark brown hair |
| Hair light | `#9A6B43` | decided here | Light brown hair (Alex) |
| Hair grey | `#B8AFA4` | decided here | Grey hair |
| Hair white | `#EFE7DA` | decided here | White hair |

Plum (`washi.plum`) and crimson (`error`) are not in the art palette. In the
app they mean "note" and "wrong", and the art shouldn't borrow either.

**The vermilion rule.** In the app vermilion means "new, this one, the
main action". In an image it may appear once, small, on the thing the scene
is about. That can be the suitcase in Arrival, the ticket in a ticket
machine, or the lantern at a festival stall. Never use it for a large area
such as a whole sky, a wall or a big coat. The eye then goes to the key
object, the way a new word's vermilion draws the eye in the text. A
character's signature colour (characters.md) is never vermilion, except for
small details such as Maru's collar.

**Value.** Each image needs a clear light/dark split: subject against
background, with a luminance gap of at least 20 (CIE L\*) between the key
object and what's behind it. Then it still reads in grayscale (see
"Themes").

## Line, light and texture

- **Outline:** ink `#2A1F17`, one weight. That's 2 px at the 1536 × 1024
  master, about 1/750 of its width, and the same for every object, near or
  far. No line weight variation, no sketchy double lines. Small details
  (buttons, eyes) use a 1 px ink line or a dot.
- **Fills:** flat. Each shape takes one colour, plus at most one shadow
  shape, the next darker step of the same hue (for example Sand with Ink 25
  for its shadow). No gradients, except a two-step sky.
- **Light:** always from the upper left, soft, mid-morning by default. A
  shadow is a flat shape down and to the right of its object. Night scenes
  use Ink for the sky, Indigo 55 for lit windows and Cream for lamps. No
  lens flare, bloom, glow or rim light.
- **Texture:** none from the model. A paper grain is added afterwards, the
  same for every image (see "Consistency").
- **Detail level:** a picture-book spread, not a technical drawing. An
  object needs only the shapes that make it recognisable at 48 dp. A
  ticket machine is a box with a column of buttons and a slot. A konbini is
  a lit glass front with shelves.

## Framing, camera and aspect ratio

- **One aspect ratio for everything: 3:2 landscape.** Covers and chapter
  thumbnails use the same ratio. The app crops them: square for lists,
  2:1 for the story page banner, 3:2 in the reader's pane and on the end
  page.
- **Safe box.** Every image must survive both crops. The key objects and
  any face sit inside the centred 4:3 box, which is the middle two-thirds of
  the width and the middle three-quarters of the height. At the 1536 × 1024
  master that's x 256–1280, y 128–896. Outside it is setting only (sky,
  wall, floor, crowd) that can be lost.
- **Camera:** eye level or slightly above (a person standing, looking a
  little down at a table). Medium or wide shot. A three-quarter view of
  rooms, a straight-on view of shop fronts and windows. No fish-eye, no
  Dutch tilt, no extreme low angles, no aerial views except a map-like
  establishing shot of a town or island (Islands in Order, Kenta's
  Village from the hill).
- **People:** small to medium in frame, usually seen from a few metres
  away. Full figure or waist up. No close-ups of faces, unless a face is
  the point of the chapter: a reaction the learner needs to read, such as
  Yuki's stage fright or the mirror boy. Even then, frame head and
  shoulders, not a face filling the frame.
- **Depth:** at most three planes (foreground object, middle-ground
  subject, background setting). No depth-of-field blur.
- **Composition:** one clear subject. In a chapter thumbnail it's the
  scene's key object or the moment's setup. In a story cover it's the
  story's place and its lead character together.

## Sizes, format and budget

| Asset | Master (kept, not shipped) | Shipped | Target size | Hard cap |
| --- | --- | --- | --- | --- |
| Chapter thumbnail | 1536 × 1024 PNG | 480 × 320 WebP, quality 80 | ≤ 24 KB | 40 KB |
| Story cover | 1536 × 1024 PNG | 960 × 640 WebP, quality 80 | ≤ 64 KB | 96 KB |

- The largest a chapter thumbnail shows is about 165 × 110 dp (the reader's
  pane at text size 2.0). At xxhdpi (3 px per dp) that's 495 × 330 px, so
  480 × 320 is enough. The square crop is 320 × 320 px, enough for the 72
  dp tiles (216 px).
- The largest a cover shows is the story page banner, 363 × 182 dp. That's
  1089 × 545 px at xxhdpi, and the 960 × 640 cover's 2:1 crop gives 960 ×
  480. It's a little under on the densest phones, which flat art hides
  well.
- Lossy WebP, sRGB, no alpha, no metadata (strip EXIF and XMP).
- Estimated total: 693 × about 22 KB + 92 × about 60 KB ≈ **20.7 MB**.
  The current release APK is about 29 MB, so shipping everything in the
  APK would add about 70%. [thumbnail-placement.md](thumbnail-placement.md)
  ("Storage, build and APK size") recommends shipping only covers, the
  prologue and the foundation in the APK, about 13 MB, and fetching the
  rest from the audio CDN.

## Rules every image follows

### 1. No text or lettering of any kind

No letters, kana, kanji, numbers, logos or anything that reads as writing.
That includes:

- shop signs, noren with characters, station name boards, departure
  boards, platform numbers;
- packaging labels, manga covers with titles, book spines, posters,
  flyers, price tags;
- phone and laptop screens with writing, chat bubbles with words, game
  screens with a score;
- T-shirt slogans, name tags, licence plates, clocks with numerals.

Why: models write wrong Japanese, and a learner trusts any Japanese the app
shows. A sign reading 「ラーメソ」 would teach a mistake. English writing would
break the English-only UI rule from the other side.

How:

- **Signs** are blank boards or simple pictograms, such as a bowl shape for
  ramen or a train shape for the station.
- **Noren** are plain colour, or a single simple shape (a circle, a wave).
- **Screens** show coloured bubble shapes for a chat, and blocks of colour
  for a game. A text-message scene shows a phone with blank bubbles: indigo
  for one side and vermilion 55 for the other (see test prompt 2).
- **Books and manga** show coloured covers with a simple picture shape, and
  no title.
- **Clocks** have ticks only, no numerals.

The negative prompt carries this rule, and so does the review checklist.
Text is the most common reason to reject an image.

### 2. No spoiler of a chapter's end

The thumbnail shows the chapter's **setup and its key objects**, never its
outcome. The learner sees it before reading. It answers "where are we, who's
here, what's in front of us?", never "what happens?".

- Show the situation at the chapter's start or middle: the ticket machine
  before Alex works it out, the stage before the band plays, the letter in
  Kimura-san's hand before it's opened.
- Never show the result: who wins, who cries, whether the test is passed,
  what's in the box, who took the ice cream, whether the cat comes home.
- Mysteries show the clue and the place, never the culprit (The Missing
  Eggs: the fridge, the empty egg carton and the dark kitchen; not Kenta
  with an egg).
- A chapter with a turn in it is illustrated from before the turn.
- **Story covers** show the premise from the blurb, nothing past the first
  chapter or two.
- Watch for spoilers that come from people. Don't show someone who hasn't
  been met yet. Fuka is not in a Spring Again thumbnail before "Someone at
  the door", and Makoto is not at the back of the Osaka show before "The
  back of the room". If a chapter introduces someone as a surprise,
  illustrate the place, not the person.

The prompt's scene block is written from the chapter's `plot` field in
two passes: first list what's on screen at the start, then delete anything
from the plot's last sentence.

### 3. Culturally accurate, modern Japan

The stories are set in Japan today (and once in Quebec, and once a few
years from now in Model Six). Every detail must be right for an ordinary
Japanese town in the 2020s. Get the small things right, because a learner
who lives in Japan will notice:

- traffic drives on the left;
- shoes come off in the genkan (the sunken entryway), and slippers stand
  in the hallway;
- trains have long side benches, hanging straps and overhead racks;
- there are no tips, no big American cars, no Western-style lawns in town;
- wooden power poles with tangled overhead wires line residential streets;
- the summer is humid and green, and the winter in Tokyo is dry and blue-skied
  (snow is rare and an event).

**Recurring settings.** Use the same look every time a setting comes back.
Each is listed with where it's established and the details that make it
right. Where the text doesn't say, the choice is marked *decided here*.

| Setting | Stories | What it looks like |
| --- | --- | --- |
| **The share house**, Shimokitazawa | Arrival 9 on, most foundation and core stories | An old two-storey wooden house, about 70 years old (Kimura-san was born in it). It sits near the station and the konbini, "the old house by the river" (The Letter). Dark wood siding, a grey tiled roof (covered with a blue tarp after Kenta's Team's storm, new from Spring Again), sliding aluminium-framed windows (New Year: you slide, not push). Front door: sliding, with a genkan of shoes. Downstairs: a kitchen, and **the table**, a low wooden table on tatami that everyone sits around and guests sleep beside (*decided here*: low table and floor cushions; a kotatsu quilt in winter). Upstairs: Kenta's, Alex's (later Sora's, then Fuka's) and Yuki's rooms side by side on one corridor (*decided here*, see characters.md), each with a small katakana name sign that is drawn blank. Alex's window looks out on the railway in the distance, with Kimura-san's tree below it (*decided here*: both). A shared washing machine on the back step, the house bike by the door. |
| **Kimura-san's house**, next door | Share House "Trash day", Spring Next Door, White Car, the core | An older one-storey wooden house with stone steps to the front door (dangerous in snow), a small garden with **one old tree** (*decided here*: a white-flowering ume (plum); it has small white flowers in late winter and is green by late April, both in the text), and a big wooden door at the side with a small white car behind it. Inside: tatami, a low table, his late wife's photo, bookshelves, a red pen. |
| **The ramen shop** | Ramen Night on | Small, past the station. A ticket machine by the door (blank buttons), an L-shaped wooden counter with stools, the kitchen behind the counter with steam, big stockpots and a hanging plain indigo noren. Water jugs on the counter. A small box by the register (The Letter). |
| **The konbini** | Arrival 8, Midnight Konbini, Konbini Run, many others | A bright glass front at night, white light spilling onto the pavement. Inside: low shelves of onigiri, a hot-food case by the register, a drinks fridge wall, a copier and a post box by the door (Miho's Manga posts from there). Generic colours only, never a real chain's stripes. |
| **Shimokitazawa streets and the station** | Arrival, Yuki's Song "flyers", Rush Hour | Narrow streets, low buildings, small shops with hanging clothes racks and used-record bins, power lines, a railway crossing with its barrier arms. The station is modern, with ticket gates (blank screens) and an underground platform (*decided here*). |
| **Trains and Narita** | Arrival, New Year "The train to Narita" | Airport arrivals hall: tall windows, a polished floor, suitcases, gates. Trains: long side benches, straps, overhead racks, a door with a window. |
| **The manga shop** | The Share House on, Miho's Manga | Small and crowded, with tall shelves of manga spines drawn as coloured stripes (no titles), a flat display of magazines by the counter, and a register. Miho's apron (characters.md). |
| **The park** | The Share House (cherry blossoms), The Band (festival), Spring Again | Past the station. Cherry trees and blue picnic sheets in spring. In summer, a festival with paper lanterns (blank), food stalls (yakisoba griddle, shaved-ice flags drawn blank), a temporary stage with speakers, and fireworks in the night sky. |
| **The river** | Spring Next Door, Spring Again | A wide, quiet river between concrete banks with a walking path and a long bridge, cherry trees along it. Maru's walk. |
| **The studio** | The Band, Yuki's Song | A rented rehearsal room in a small building in front of the station. Grey sound-proofing on the walls, a drum kit, amps, a single mic stand, a wall mirror, a struggling air conditioner. |
| **The live house** | Yuki's Song, Four Saturdays | A small basement venue near the station: a low black stage, a few lights on a bar, a standing floor, a bar counter at the back, a door at the back of the room. |
| **Kenta's office** | Kenta's First Job, Kenta's Team | A big building in front of a station. Open-plan desks with two monitors each (screens show colour blocks), whiteboards drawn blank, a window onto the city. Tanaka-san's desk is very tidy and Kenta's isn't. |
| **The university** | Sora's First Term, The Interview | A big campus with brick and concrete buildings, a crowded cafeteria with trays, a lecture room with long desks. |
| **The driving school** | The White Car | A practice course with painted lanes and cones, a crank and an S-bend, training cars with roof markers (blank), a beginner's mark on the car (the green-and-yellow leaf shape *is* allowed: it's a shape, not writing). |
| **The shrine** | New Year, The Fox at the Shrine | A vermilion torii (this is the scene's one vermilion), a stone path, stone lanterns, a shimenawa rope with white paper zigzags, an offering box (blank), food stalls and a long queue in the cold before dawn at New Year. The Fox at the Shrine: a small, overgrown mountain shrine in snow. |
| **Kenta's village** | Kenta's Village, Four Saturdays (memory) | North, in the hills. Rice fields, a narrow road over a bridge to an old wooden gate, a big old farmhouse with a tiled roof, paper sliding doors (shoji) between rooms, a long dark hallway to the bath, a family grave on the hill behind, an Obon dance with a yagura tower and lanterns (blank). No konbini. |
| **Hokkaido, Sora's home** | Summer in Hokkaido, Hokkaido Snow | A house facing the sea, fishing boats, wide flat land, a big sky, cool summer. In winter, deep snow. |
| **Quebec** | Messages from Canada, Spring Again | Alex's small town by the sea: wooden houses, snow, a ramen shop window onto snowy mountains, an airport in the dark with April snow. |

Library stories with their own settings (the bakery on the hill, the lost
property office, the curry truck, the mountain inn, the Kyoto hotel's front
desk, the ferry islands, the robot lab, the moving company, the night
school, the pool, the baseball ground, the puppet van) take their details
from their own story files. Each story's prompt sheet fixes the setting
once, and every chapter of that story reuses it.

### 4. Show the scene's key objects

The thumbnail's main job is priming. It shows the things the learner is
about to read about, so the words land on something they've already seen.

How to pick them, for each chapter:

1. Take the chapter's **new words** from the story's summary report (the
   generated `<story>.md`, "new words" per chapter) and keep the
   **concrete nouns**: things you can draw (電車, 山, 切符, 傘).
2. Add the **concrete nouns used most in the chapter**, even if not new.
   They're the scene's furniture: 駅, ラーメン, 部屋.
3. Rank by how central they are to the plot line (the chapter's `plot`).
   Keep **two to four**: one main object, one to three supporting ones.
4. Drop anything that's only in the chapter's last scene (rule 2), abstract
   words (約束, 夢), verbs and adjectives that need a story to show (忘れる),
   and anything that needs writing to be recognised (a menu, a letter's
   contents).
5. Put the main object inside the safe box, in the foreground or the
   middle. Make it the one vermilion accent if it fits.

Write the picked objects into the image's manifest entry (`objects`, see
thumbnail-placement.md), with the words they prime. The reviewer checks
that each is recognisable at 48 dp.

### 5. People

- **Use the character sheets.** Every named character's look,
  silhouette, signature colours and signature objects are fixed in
  [characters.md](characters.md). Paste the character block, don't
  paraphrase it.
- **At most three named people in a chapter thumbnail**, usually one or
  two. A cover shows the story's lead, and at most two others.
- **Back, side and three-quarter views are welcome.** They hide drift in
  faces, and they're natural for "someone looking at the thing", which is
  what most thumbnails are.
- **Faces:** simple. Dot or short-stroke eyes, a short line for the mouth,
  a nose only as a small shadow shape. Expressions come from posture and
  eyebrows. No blush stickers or sweat drops (manga marks are a kind of
  lettering). No open-mouth shouting faces.
- **Crowds and extras** (commuters, festival crowds, customers) are
  simplified figures with no faces: one flat colour per figure from Ink
  25, Ink 55, Umber, Indigo 55 or Verdigris 55, and no outline inside the
  silhouette. They must never look like a named character. Keep them out of
  the signature colours.
- **Unnamed speakers** (店員, 女の人, 男の人, 駅員): an ordinary extra, with a
  uniform if the job has one (konbini staff in a plain striped shirt and
  apron, station staff in navy with a cap).
- **Alex is a foreigner in Japan.** Draw him as an ordinary young white
  Canadian man. No caricature, and no exaggerated height or nose. Everyone
  else in the main cast is Japanese. Joy in Night School is from the
  Philippines and Mei in Sora's First Term is from Thailand; draw them with
  the same simple respect.
- **Nobody visibly ages** across the path (about two and a half years).
  Only clothes change with the season, and Kenta's hair from Spring Next
  Door (characters.md).

## Story covers and chapter thumbnails

| | Story cover | Chapter thumbnail |
| --- | --- | --- |
| What it shows | The story's place and premise, with its lead (as in the blurb) | One scene from this chapter: its setup and key objects |
| People | The lead, recognisable, plus up to two others the blurb names | Whoever's in the scene, often from behind or side-on; may have none |
| Framing | Wider: the setting establishes the story | Closer: the objects are big enough to name |
| Shipped size | 960 × 640 | 480 × 320 |
| Where it shows | Read tab story cards, Library rows, the story page banner, Home's "or New story" line (not drawn) | Story page rows, the reader's pane at chapter start, the end page's Next, Home's card |
| Spoilers | Nothing past the first chapter or two | Nothing past the chapter's middle |

Covers of stories that continue another (Summer to Snow, New Housemate)
show the same house in their own season, so the series reads as one place
changing.

The kana prologue's five warm-ups get chapter thumbnails like any chapter.
The prologue's own cover is a simple still life: an open notebook with
blank lines, a pencil and a cup of tea. It's not a kana chart, since kana
would be lettering.

## Themes, grayscale and high contrast

- **Images aren't themed.** The same file shows in light and dark. Its paper
  background is part of the picture, like a printed card on a dark table.
- **Dark theme:** the image sits on its own Cream-cornered card with a 1 dp
  `outlineVariant` (`#433629` in dark) border, so its light edge doesn't
  glow against the tea-brown page. The app draws it at 90% brightness
  (a colour filter, not a second file) so it doesn't dazzle at night. No
  separate dark versions, which would double the art and the size.
- **Grayscale** (Android's colour correction, Bedtime mode, e-ink phones):
  the value rule above (L\* gap of 20 or more between the key object and
  its background) keeps the subject readable. The reviewer checks a
  grayscale copy (checklist item 7).
- **High-contrast text** and font scale don't change images. No UI text is
  ever drawn over an image, so nothing loses contrast. The description is
  always ordinary text beside or under the image.
- **TalkBack:** the image is decorative (no content description). The
  description text is read, so nothing is lost without the picture.

## Prompt template

Four blocks, always in this order. The style block and the negative prompt
never change, except by a new version of this guide.

### Style block (fixed prefix)

```
Flat cut-paper illustration in the style of a quiet picture book. Flat colour
shapes with one thin even dark-brown outline (#2A1F17) on every shape, no line
weight variation. Limited palette only: warm paper #F6ECDA, cream #FCF6EA, sand
#ECDDC4, umber #6A5848, dark ink #2A1F17, soft indigo #889CB9, indigo #2E5B9E,
soft verdigris #8CA097, verdigris #356160, soft pine #90A480, pine #3D6936,
soft ochre #B09A6A, ochre #77560F, pale ink #C3B9A9, and at most one small
accent of vermilion #B5381C. Each shape one flat colour with at most one flat
shadow shape; no gradients, no glow, no texture. Soft mid-morning light from the
upper left. Eye-level camera, medium-wide shot, 3:2 landscape, the main subject
inside the central area with plain setting around it. Simple faces: dot eyes,
short line mouth. Modern-day Japan, accurate everyday details.
```

### Character block (one per named person in the scene)

Pasted from [characters.md](characters.md), for example:

```
YUKI: Japanese woman, about 26, average height, slim. Shoulder-length straight
black hair, usually in a low ponytail, straight bangs. Light skin (#F1D3B8). Teal cardigan
(#356160) over a cream T-shirt, dark jeans, white sneakers. Often carries a black bass gig
bag on her back.
```

Name each person in caps at the start of their block, and use the same
name in the scene block ("YUKI stands at the ticket machine").

### Scene block (one per image)

```
Scene: [setting from the settings table, with season and time of day].
[Who is where, doing what, at the chapter's start: setup only].
Key objects, clearly visible and recognisable when small: [main object],
[supporting objects]. [The one vermilion accent, if any: on what].
[Season details: clothes, weather].
```

Example, Arrival 4 "Out the window":

```
Scene: inside a commuter train from the airport into Tokyo, early spring,
bright day. ALEX sits on the long side bench, turned to look out of the wide
window, his phone in his hand. Key objects: the train window, distant
mountains, rice fields and low houses outside, the phone (screen showing
only two blank coloured chat bubbles). His suitcase stands beside him, the one
vermilion accent.
```

### Negative prompt (fixed)

```
text, letters, words, writing, kana, kanji, hiragana, katakana, Chinese
characters, numbers, numerals, signage text, logo, brand, watermark, signature,
caption, speech bubble with text, subtitles, label, price tag, licence plate
text, clock numerals, screen text, UI, title, manga sound effects, chibi,
anime cel shading, big anime eyes, photorealistic, 3D render, watercolour
bleed, gradient, lens flare, bloom, glow, heavy texture, noise, sketchy lines,
thick outlines, variable line weight, fisheye, Dutch angle, blur, depth of
field, close-up face, extra fingers, distorted hands, Western house, left-hand
drive car, driving on the right, shoes indoors, plum purple, crimson
```

If the model has no negative prompt, append "There is absolutely no text,
lettering, numbers or writing anywhere in the image" to the scene block.

## Consistency across 790 images

1. **The style block is fixed and versioned.** Every image's manifest
   entry records the guide version its prompt used (`style: 1`). Changing
   the block means a new version, a new test set run, and a decision on
   whether to redraw the old images.
2. **Reference images per character.** Before any chapter art, generate
   each main character's **turnaround sheet**: front, three-quarter, side and
   back, standing, in their default clothes, plus their seasonal outfits.
   Generate many, pick one, and keep it as the reference. Store it in the
   bucket (`art/ref/<character>.png`) and list it in the manifest. Feed it
   as the image reference or style reference wherever the model takes one.
   Kimura-san's house, the share house's front, the table room, the ramen
   counter and the konbini get **setting reference images** the same way.
3. **Seeds.** If the model takes a seed, record it per image. For
   consistency inside a story, start every chapter of a story from the
   cover's seed and vary only the scene block. A rejected image is redrawn
   with a new seed, and the seed is recorded again.
4. **One model, one version.** Pin the model and its version in the
   manifest. Don't mix models within a story. If the model changes, rerun
   the test set first.
5. **Post-processing, the same for every image** (a script, run on the
   masters):
   1. Snap every pixel to the nearest palette colour (with a small
      tolerance for antialiased edges). This also catches off-palette
      drift: if more than 3% of the pixels move far, the image fails
      review.
   2. Overlay the one shared paper-grain texture (`art/ref/grain.png`,
      made once) at 6% opacity, multiply.
   3. Resize to the shipped sizes and encode WebP at quality 80.
   4. Check the size budget, and lower the quality step by step to 70 if
      needed. If it's still over, the image has too much detail and is
      redrawn.
6. **Batch by story.** Generate a whole story at once, review it as a
   contact sheet in reading order, and look for drift between neighbouring
   chapters before approving any.

## Review checklist

A reviewer accepts an image only if every line is "yes". The first two are
the most common rejections.

1. **No writing anywhere.** Zoom in on signs, screens, packaging, clothes,
   books and backgrounds. Even one glyph-like squiggle is a no.
2. **No spoiler.** Compare it with the chapter's `plot`: does it show only
   the setup, nothing from the end? Is everyone in it already met by this
   chapter?
3. **The key objects read at 48 dp.** Look at the square crop at real
   size on a phone. Can you name the main object without being told?
4. **Safe box.** Do the 2:1 and square crops keep the main object and
   every face whole?
5. **Characters match their sheets:** hair, signature colour, signature
   object, build, season's clothes. Nobody looks like a named character by
   accident.
6. **Palette and line:** no colours outside the palette (the snap script's
   report), one even outline, flat fills, light from the upper left, at most
   one small vermilion.
7. **Grayscale:** in a grayscale copy, is the main object still clearly
   separate from its background?
8. **Japan is right:** driving on the left, shoes off indoors, the setting
   matches its row in the settings table, the season matches the story.
9. **Hands and anatomy:** no extra fingers, no melted objects, nothing that
   looks broken at 160 dp.
10. **Size:** the WebP is within budget.

Record the result in the manifest (`review: accepted` or `rejected` with the
item number).

## First test set

Run these 12 first once the key arrives, before any batch. They cover the
path's early, middle and late stories, scenes with and without people, a
text-message scene, and a "vertical" scene (a tall subject that has to
survive the landscape and square crops). Run each at least four times with
different seeds, and judge the style's consistency across all 48 before
going on.

| # | Chapter | Why it's in the set | Scene block |
| --- | --- | --- | --- |
| 1 | Arrival 1 "I'm here" (`arrival/im-here`) | First image a learner sees; airport; Alex's first look | Narita arrivals hall, early spring morning, tall windows onto a grey runway. ALEX, from behind and side-on, walks out with his suitcase (vermilion accent) and a backpack, looking up and around. Key objects: the suitcase, the big windows, a plane outside. No signs with writing: blank direction boards only. |
| 2 | Arrival 2 "Landed?" (`arrival/narita`) | **Text-message scene**; a screen with no words | A close still life: a hand holding a phone above a suitcase handle, airport floor behind. The phone screen shows two chat bubbles as blank shapes, one indigo 55 on the left and one vermilion 55 on the right, with no writing. Key objects: the phone, the bubbles, the suitcase. No people's faces. |
| 3 | Ramen Night 1 "The ticket machine" (`ramen-night/the-ticket-machine`) | Recurring setting fixed for the first time; no faces needed | The ramen shop's entrance at night. A ticket machine with rows of blank buttons, a plain indigo noren in the doorway, steam, the counter beyond. ALEX, from behind, studies the machine; YUKI beside him, side-on, pointing. One button is vermilion. |
| 4 | The Share House 1 "Morning" (`share-house/morning`) | The house's table room, fixed for every later story | The share house's ground floor, spring morning light from a sliding window. ALEX at the low wooden table on tatami with a coffee mug; KENTA, half asleep in his grey hoodie, shuffles in from the hallway, side-on. Key objects: the table, the mug, the window, the hallway. |
| 5 | The Share House 15 "Cherry blossoms" (`share-house/spring`) | Seasonal crowd scene; extras rules | The park past the station, cherry trees in full bloom, blue picnic sheets, faceless extras in the distance. YUKI, from behind, pulls ALEX by the sleeve toward the trees; KENTA a step behind, hands in pockets. No lanterns with writing. |
| 6 | New Housemate 1 "The new guy" (`new-housemate/the-new-guy`) | Sora's first appearance; big bag | The share house's genkan, spring. SORA stands outside the open sliding door with a huge bag, shoes still on, looking in. Key objects: the genkan step, the row of shoes, the big bag. |
| 7 | The Band 4 "The studio" (`the-band/the-studio`) | Indoor music scene; three band members together | The rented studio, hot summer. DAICHI behind his drum kit, RIN tuning her guitar, YUKI at the mic stand with her bass, all side-on. Key objects: drums, guitar, bass, mic stand, a small air conditioner on the wall. Amps are plain boxes with no logos. |
| 8 | Spring Next Door 2 "On his steps" (`spring-next-door/on-his-steps`) | Winter; Kimura-san and Maru; the setup only (he's already on the steps when Yuki finds him), not what comes after | Kimura-san's house in snow, early morning, stone steps white with snow, the garden tree bare. KIMURA-SAN sits on the steps in his coat, MARU beside him; YUKI, from behind, has just come round the corner. Key objects: the steps, the snow, Maru, the tree. |
| 9 | Kenta's Village 11 "The old wooden gate" (`kentas-village/the-gate`) | **Vertical scene**: tall subject (gate, hill, tall Tetsu) that must survive both crops | A narrow road up through summer rice fields to an old wooden gate, the big farmhouse roof behind it and the green hill rising beyond. The gate is centred and tall, inside the safe box. The white car is parked small at the left edge (crop-safe if lost). No people. |
| 10 | The Letter 1 "The letter" (`the-letter/the-letter`) | Core story; an object that must hold no writing | The share house's table room, early September, still hot, a fan turning. Game controllers and a coffee mug on the low table in the foreground. KIMURA-SAN at the open sliding door with MARU at his feet, holding a plain white envelope. The envelope is blank: no address, no stamp. |
| 11 | The Bakery on the Hill 1 "Six o'clock" (`bakery-on-the-hill/six-oclock`) | Library story with its own cast; an early-morning interior; a missing cat that must not be shown | The family bakery's kitchen at dawn, warm light, trays of bread on wooden racks, a big oven. THEIR MOM and SHUN shape dough at the table; RIKU, side-on, looks under a rack. No cat anywhere. The shop sign seen through the window is a blank board with a bread-loaf shape. |
| 12 | Model Six 1 "Model Six" (`model-six/model-six`) | Sci-fi, a few years ahead; a robot that must stay simple and wordless | A small lab of the near future: a workbench, cables, a calm round-shouldered household robot (ROKUGO, from its sheet) standing still, SHINO beside it with a tablet whose screen shows only coloured blocks. No numbers on the robot. |

What to decide after the test set:

- whether the model holds the flat style and the palette (if not, try its
  style-reference feature, or move to a model that has one);
- whether the character references are enough to keep Yuki, Alex and Kenta
  recognisable across tests 1 to 9;
- how often it slips in writing (if more than 1 in 4, add the "absolutely
  no text" line to every prompt, and budget the redraws);
- the real WebP sizes, to firm up the APK numbers.
