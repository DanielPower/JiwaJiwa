# tools/stories/AGENTS.md

The stories that come with the app, as they're written. The app reads
`stories/path.json` (an index of the stories and grammar, with each chapter's
first paragraph) and `stories/text/` (each story's chapters' text, read when
one opens), `needs.bin` (each chapter's words and
grammar, and the line each topic's lesson opens with before it), `stories/read/` (every chapter split into words, which the
reader shows) and `lines.json` (where each grammar topic is used, for the
lessons' "From your stories"),
`common.json` (the most common N5 words, whose count opens gated grammar), all put together from here by the story tools (core
`src/stories`) when the app is built; none of them is committed. The app
has no tokenizer of its own: what the check passes is exactly what it shows.

## Layout

| Path | What's in it |
| --- | --- |
| `stories.json` | Every story's id, in the order the Stories tab lists them: the main stories, each following the one before, then the library stories. Add a new story here. A branch that leaves from inside another branch story needs that story placed in reading order here, after the stories it follows: Read ranks branches by where they leave from in this list. The list is `stories`, beside `points`: named checkpoints (`foundation-end`) for a library story's `from`, each a chapter id, or a story id for its last chapter. |
| `genres.json` | The closed list of genres a library story may name (`id`, English `label`), in the order Read shows them. The check fails a genre not listed here. |
| `grammar.json` | The grammar topics (lessons), in Grammar-list order: `id`, `title` (the pattern), `title_en`, an optional `forms_en` (a meaning for each ` / ` form in the title, where they differ, so a chapter's hint gives only the meanings of the forms it uses), `points` (from core `Grammar.kt`), a `summary`, `parts` (Japanese lines with their English, `["来た。", "I'm here."]`, and notes in English, plain strings, between them), and optionally `forms`, `more`, `unmet`, `run_senses` (what a word means when tapped in the page's Japanese, where its card's sense would contradict the page: by its dictionary form, the sense, counting from 1, and the English the pane shows, `{"お願いする": {"sense": 1, "en": "to ask (a favor)"}}`) `skip_lines` (chapter lines its "From your stories" leaves out: a slip a chapter makes on purpose, as written there), `own_lead` (`true`: it opens with its own first line before every chapter, not the chapter's) and `speaker` (`true`: the chapter's line it leads with keeps its speaker's name, for a lesson about who says it). See "Writing a grammar lesson". Chapters name topics by `id`. |
| `series/<id>/story.json` | A story's `title`, `blurb`, an `image` brief for its cover (the style guide's cover: the place and premise with its lead, nothing past the first chapter or two; read by the art pipeline from here, as the loader doesn't carry it), `kind` (`foundation`, `core`, `library` or `prologue`), the stories it follows (`after`, not on a library story: story ids, or a chapter id such as `share-house/yukis-gig` to mean the story up to that chapter), `from` (a library story only: the checkpoint or chapter it starts from; a new story names a checkpoint), `genres` (a library story only: one or two from `genres.json`, primary first), `level` (`N5` to `N1`, shown only to learners who picked a level: `N4` for the core and for a library story from `foundation-end` on, else `N5`), `prologue` for the kana warm-ups (see below), `setting` (see "Library stories"), an optional `speakerLabels` (`shown`, the default, `first` or `hidden`: see "Speaker names" below), an optional `narrator` (a Fish Audio voice id, when its narration shouldn't be in the usual narrator's voice), an optional `premise` and `premise_short` (who the story is about and why, for a story whose blurb alone leaves a beginner asking who "I" is: `premise` is shown over its first chapter's text the first time it's read, `premise_short`, a sentence, under Home's card offering that chapter; Arrival, The Share House and New Housemate have them, #1286, #1376, #1468), an optional `continues` (a story id from its `after`: set only on a story that is the same story split in two, as Summer to Snow continues `share-house`; the finish page of that story's last chapter then says "The story carries on in …" over Next, #1356; a story that follows another with new people doesn't set it; New Housemate continues `summer-to-snow`, as the same house and cast go on, and its People so far carries them, #1508), an optional `continues_line` (with `continues` only: what that finish page says in place of "The story carries on in …", for a hand-off the title doesn't tell, such as Alex's year ending before New Housemate, #1468), and `chapters`: its chapters' slugs in reading order. A chapter moved in from a story of its own is listed by its id (`tokyo-mountains/tokyo-mountains`) and its file stays where it was, in a folder that no longer has a `story.json`, so saved progress keeps its id. A story split off another lists the chapters it takes by id the same way (Summer to Snow lists `share-house/summer` and on, #1276), and their files stay in the first story's folder, which no longer lists them. Declare such a move in `moved`, the chapter's id to the time the release with it came out (`{"midnight-konbini/midnight-konbini": "2026-12-05T02:42:04Z"}`; before it's out, your best guess at that time): learners who'd passed the story by then see the chapter marked as new. An undeclared one is never marked. |
| `names.json` | What each name in the stories is, in a line, shown when it's tapped: `{"成田": "Narita, Tokyo's main international airport"}`. Places, sounds written as names (ボン), titles after a name (さん) and so on; the cast say what they are by the `about` of the chapter that introduces them, capitalized. The check fails on a name with no line here (numbers in digits need none), and on a line for a name no story has. |
| `voices.json` | The Fish Audio voices the stories are recorded in: `model`, the usual `narrator`, each of the `cast` by name, and `labels`, a voice for each kind (`woman`, `man`, `child`) for unnamed speakers. A blank id isn't recorded; the phone reads those lines. Someone new to the cast gets an entry here, and a row in `VOICES.md`, which says whether each voice is a Fish official or a community voice (community voices must be re-cast or get Fish's written OK before launch, DAN-50). Changing a voice records all of its lines again. |
| `pairs.json` | Transitive and intransitive verbs the dictionary glosses alike, so an English → Japanese card would take either (#544): 起こす is "to wake; to wake up", 起きる "to wake up". Each pair is two verbs, as the dictionary writes them (with the reading in brackets where the stories have two words written so: `開く (あく)`), each `null` or the English its cards show in place of the dictionary's, with the sense it rewords, counting from 1: `{"起こす": {"sense": 2, "en": "to wake (someone) up"}, "起きる": null}`. See "Conventions" below. |
| `series/<id>/<slug>.json` | One chapter each, named by its slug (lowercase words joined by hyphens, usually from its title: `trash-day.json`): `title`, a one-line `plot`, a `description` and an `image` brief (see "Descriptions and image briefs"), optional `topic` (a word topic it teaches: counting or これ / それ only, see "Writing a grammar lesson"), optional `speakerLabels` (overrides the story's), optional `leads` (the line a lesson opens with before this chapter, `{"tara": "もし勝ったら、どうする？"}`, in place of the one the tools pick), `meets` (people it introduces, `{"name", "about", "voice", "pitch"}`: `voice` is `woman`, `man` or `child`, and the optional `pitch` (about 0.85 to 1.15) sets them apart from others of their kind, since phones have only a few Japanese voices; the same person keeps the same voice wherever they're met; in a library story, someone met before its `from` is met again with `"cameo": true`, see "Library stories"; someone the story's `premise` introduces is met in its first chapter with `"premise": true`, so no end page calls them a new face), `readings`, `entries` and `senses` (see below), an optional `split_from` (on a later part of a chapter split in two or more: the slug of the chapter it came out of, see "Splitting a long chapter"), and `paragraphs`, each a list of `[Japanese sentence, English]` (optionally with a third part, the line's own `{"senses": …}`, see below), or a note (`{"note": "English…"}`) or a scene marker (`{"scene": true}`, see "Speaker names") between two of them; inside a paragraph's list, beside its sentences, a stage line (`{"stage": "Yuki points at the ticket machine."}`, foundation and warm-ups only, see "Stage lines"). Its id is the story's id and its slug (`share-house/trash-day`), which saved progress uses. To add or move a chapter, add its file and put its slug where it goes in `chapters`; never rename a slug or delete a chapter people may have read (the Guard pull request check fails a deleted or renamed chapter file unless the description has a line starting `Removes chapters:` saying why). |
| `plan.json` | The zero-to-N5 plan the check holds the foundation to: see "The zero-to-N5 plan" below. |
| `PLAN.md` | The approved plan for the stories being written next: grammar topics in order, and each story's cast and outline. |

## Generated reports

The tools write these reports into `core/build/reports/stories/`.
Neither is committed (#742: committed copies went stale on main when story
pull requests merged close together).

| Report | What's in it |
| --- | --- |
| `<story>.md` | A story's summary, by its id: the cast so far, each chapter's plot, words, new words, lessons and kana, and every word and grammar topic known by the end. |
| `coverage.md` | How many of the most common words the stories use, the words left (most common first), and the grammar points left. |
| `changes.json` | Each chapter's new words, lessons, kana and allowance, as its summary lists them, and `plan.json` as written: what the Story changes comment on a pull request compares (`.github/scripts/story_changes.py`), so rewording a summary can't hide a change. |

To read main's without building anything, take them from the
`generated-docs` branch, which CI rewrites after each push to main that
changes the stories or what reads them (`story-docs.yml`; a few minutes
behind):

    gh api -H "Accept: application/vnd.github.raw+json" "repos/DanielPower/JiwaJiwa/contents/arrival.md?ref=generated-docs"
    gh api -H "Accept: application/vnd.github.raw+json" "repos/DanielPower/JiwaJiwa/contents/coverage.md?ref=generated-docs"

The coverage chart is there too, at `coverage/index.html` with its numbers
in `coverage/history.csv`, a row a run (https://raw.githack.com/DanielPower/JiwaJiwa/generated-docs/coverage/index.html;
`coverage.yml`). It counts as `:core:coverage` does: words met by JLPT
level, the common ones (Jiten's top 3,000), words with no level and grammar
points (used, or in a lesson a chapter brings in), for the foundation, the core, the library, the foundation and core
together, and every story, with the kana prologue left out. Run
`./gradlew -PcoreOnly=true :core:coverage` for your branch's.

`:core:stories` also writes `core/build/reports/english-extra.md`: lines whose
English may say more than their Japanese (#2106), to read through, never a
problem or warning. Three signals: `QUOTE`, English outside the quotation marks
of a line that's all one Japanese quote; `NAME`, a capitalized word no word of
the line reads or glosses as, that names.json doesn't give it and isn't a cast
name; `LENGTH`, English at least 1.6 times its story's median words a mora and 5
words over, with 2 or more words no word of the line glosses (listed as
"unsaid"). A line's English says what its Japanese says (natural differences
are fine); context goes in a note. With `-Pchapter=…` that chapter's are printed.

For your own branch's, run `:core:stories` (below). A pull request that
changes the stories also gets a comment listing what moved against main, a
chapter at a time: new words, lessons and kana, added (`+`) and removed
(`−`), and any chapter it leaves over its allowance (`story-report.yml`; it
only reports).

## Conventions

- Titles are English, with Japanese where it fits.
- A line with no name and no 「」 is only narration or the narrator's
  thoughts (#2104). Anything said aloud has the speaker's name and 「」, the
  narrator's own lines included (`アレックス|「すみません、下北沢は？」`); a
  phone call is speech too. A text message, or anything read off a phone,
  has the sender's name and 『』 (`ユキ|『着いた？』`, `アレックス|『着いた！』`),
  with any quote inside it in 「」. A line in 「」 with no name is only for
  someone unseen or overheard (the konbini's いらっしゃいませ, a voice
  behind a door). A sign, a letter or a lyric stays in 『』 with no name,
  and so does a thought put in words (『失敗しても、大丈夫。次。』). A
  story's first text has a Japanese line that says one came
  (ソラからメッセージが来た。), or a note where the chapter has no room for
  one, and its first phone call a note that a call's lines are in 「」.
- The lines without a name are the narrator's, and the reader's top bar shows
  the chapter's title from its first page. So when a chapter is told in the
  first person by someone other than the chapter before it, its title starts
  with their name in a plain phrase ("Sora hands out flyers", "Kenta's
  side"), and so does the chapter where the usual narrator takes over again
  ("Yuki looks for the words", "Alex finds a manga shop"). Never a colon after
  the name: the app shows a chapter as "Story: Title", so "The Band: Yuki: The
  drummer" read twice over (UX's days 43-56 pass, W1). A story's first chapter
  needs no name when its `premise` says who tells it (Yuki's Song). Otherwise
  it has one when the story before it on the path had another narrator ("Yuki
  meets a drummer", "Alex wakes to snow"), and a library story's first chapter
  always has one, since it can be read at any time ("Sora goes right"). A story told in
  the third person (Kenta's First Job: ケンタは、会社に来た) names no one.
  Don't add a 注 note only to say who's telling (#1478, #1488).
- Speech is casual from the start: Alex and his friends talk the way friends
  do. Staff and strangers are polite, and です/ます come in as their own topic.
- A quote from one of the cast starts with their name and a bar,
  `ユキ|「でしょ？」`, and is shown with the name before it, script style; it
  goes on a line of its own. Someone in the cast speaks only from the
  chapter that introduces them (`meets`) on. Staff and strangers can go
  unnamed, or take a description as their label (`店員|「…」`,
  `男の人|「…」`), which may be used anywhere. Thinking aloud has no name.
- **Speaker names** can fade. `"speakerLabels": "first"` shows a name on the
  speaker's first line of each scene. A scene starts with the chapter and at
  each `{"scene": true}` you put between paragraphs where the time or place
  changes; a note doesn't start one. The reader shows each as a blank line (a blank column vertically), in any chapter, so put one only where the reader should see a break. `"hidden"` shows none. Set it in `story.json`, or in a chapter's file
  to override that. Keep writing `Name|「…」` either way: the name is still what
  picks the voice, and holding the line in the app says who spoke. Texts
  (`Name|『…』`) always show their sender. In a `hidden` chapter the check
  warns (never fails) on three or more 「」 lines in a row, from three or more
  speakers, with no narration (or stage line) between them (`speaker-hidden-run`).
- **Stage lines** (#2194, #2195) are short English lines of what happens, for
  a beginner who can't yet read it in Japanese: an item in a paragraph's list
  where a sentence would go, `[["…", "…"], {"stage": "Yuki points at the
  ticket machine."}, ["…", "…"]]`. The reader draws each on a line of its own,
  small, italic and muted; the sentences before and after it start new lines.
  It's not a word: no taps, no voice, no English to hold for, no review, no
  audio, and screen readers read it as plain text. Pages count it, at about
  1.5 s of reading time each (`ChapterTime.STAGE_SECONDS`). Unlike a note
  (注, about the language), it tells the scene. The check fails one outside a
  foundation story or the kana warm-ups (`stage-outside`), with any Japanese
  character (`stage-japanese`), over 80 characters (`stage-long`), empty
  (`stage-blank`), or a fourth in a chapter (`stage-many`; constants
  `STAGE_KINDS`, `STAGE_CHARS`, `STAGE_LINES` in `StoryCheck`). It warns
  (`stage-echo`) when one only says again what a sentence beside it in the
  same paragraph says (core `StageEcho`): its content words (lowercased, a few
  stop words dropped, a plain -s, -ed or -ing and a final e cut) are at least
  2 and three quarters of them are in that sentence's English. Use one for
  what the Japanese can't carry yet, not to translate it. In the reader it's
  narration, so it breaks a run of hidden speakers.
- A quote inside a sentence of narration is marked with `>`:
  `ケンタ>「行こう」とケンタが言った。` It's narration on screen, with no name
  column; the recording gives the 「」 to Kenta and the rest to the narrator.
  One speaker a paragraph, and only for a mixed sentence: never turn a
  `Name|「…」` line into `>`. The check fails one with no 「」
  (`attributed-no-quote`) and warns where the name isn't among the line's
  words (`attributed-name`), as a subject can be dropped or be a role (母).
- A line with no name and no 「」 is only narration or a thought. Anything
  said or texted gets 「」 and the speaker's name, the narrator's own lines
  included; a 「」 with no name is for an unseen speaker. The check fails a
  bare line whose English reads as speech: it opens a quote, or starts "I
  say", "I ask", "I text" and the like (core `BareSpeech`, #2104). Where
  that really is narration (電話する。 "I call home."), add a third part
  after the English: `["…", "…", {"narration": true}]`.
  A cast name written in katakana is always read as a name, even where the
  dictionary has a word spelled the same (リン is the guitarist, not 燐), and
  so is a kana name a story lists in its `story.json`'s `names` (マル is
  the dog, not 丸). A kana key in `names.json` alone isn't forced: that's a
  glossary, and its バン is a sound, not a van.
- English quotes are escaped in JSON: `"\"Morning!\""`.
- When the reader picks the wrong word, pin it in the chapter's `readings`:
  the word as the text writes it, and its reading (`"readings": {"方":
  "ほう"}`). A pinned dictionary form pins its conjugations too, and its
  ～方 (描き方 かきかた, #1422; a pin on 描き方 itself can't take, as no
  entry is spelled so). Few
  chapters need one: the reader already reads 何時 なんじ, 描く かく, 弦
  げん, 弾く ひく, 日本 にほん, 明後日 あさって, 一昨年 おととし, 昨夜
  ゆうべ, 鶏肉 とりにく, 大勢 おおぜい and 米 こめ everywhere (core
  `StoryReadings.EVERYDAY`, one table: add an everyday word the reader
  reads the formal way there, not as a pin; the pane keeps the formal
  reading as "also みょうごにち", #781), あの方 as かた, 方 after a noun as ほう, "direction", where it
  isn't comparing (駅の方に; 猫のほうが stays ～のほうが), 間 after の as
  あいだ, and 何 as なん before だ, です, の and って
  (何ですか; still the word 何). Check the new words the chapter check lists:
  a wrong reading there means a wrong card. It also lists the kanji words
  off the JLPT lists, the likeliest to be read the wrong way. The check
  fails if a pin isn't needed, or doesn't take.
- When the reader matches a word to the wrong dictionary entry, and no
  reading tells them apart, pin the entry in the chapter's `entries`: the
  word as the text writes it (or its dictionary form), and the entry's id
  (`"entries": {"ベース": 2845313}`, the bass guitar, not "base"). Find the
  id in the dictionary's `word` and `form` tables. Pin it in the chapter
  that first uses the word; the pin holds for that spelling in every
  story and grammar page, and a spelling can be pinned to only one entry.
  A pin of a spelling the entry has also holds for the word written in
  kana, in any form: `"無くなる": 1529550` reads なくなる and なくなった as
  "to go missing", not 亡くなる "to die", wherever they're written (#780).
  The check fails if no word is written that way, if the entry isn't
  written or read that way, or if the reader already picks it.
- When a new word's first dictionary sense isn't the one the chapter
  means, pin the sense in the chapter's `senses`: the word as the text
  writes it (or its dictionary form), and the sense's number, counting from
  1 as the word's page does (`"senses": {"うまい": 2}`, delicious, not
  skillful). The app reads it as `Word.storySense`, for cards. Pin it in the
  chapter that first uses the word; a word can be pinned to only one sense
  across all the stories. The check fails if no word is written that way,
  if it's more than one word, or if the entry has no such sense. A kana
  warm-up's word pane shows only the sense its line uses, so pin that where
  it isn't the first; a warm-up's pin holds there alone, not for cards.
  Where even the right sense reads wrong on a card (cards cut a sense to
  its first few glosses without their notes, so 浴びる's reads "to dash
  over oneself; to take", #768), pin one of its glosses in place of the
  number: `"senses": {"浴びる": "to dash over oneself (e.g. water)"}`. The
  text must be one of the sense's glosses exactly as the dictionary writes
  it, with its notes or with them all left out ("to take (e.g. shower)" or
  "to take"), never reworded; the check fails otherwise, and when the
  gloss is in more than one sense (pin the number then). It pins that
  sense too. Cards and a chapter's end page show the gloss as pinned, and
  the word's page lists it first in its sense. A warm-up pins by number
  only.
- A transitive verb and its intransitive partner often share their English
  (開ける and 開く are both "to open"), so an English → Japanese card takes
  either. Their card English goes in `pairs.json`, the one place for it,
  in your own words (#544): mark the transitive side with its object,
  "(something)", "(someone)" or what it's done to ("to close (a door,
  window, etc.)", which also rules out 閉じる's eyes and books), and give
  the intransitive side an English that can't take an object: 開く "to
  open; to be open", 始まる "to begin (of an event)", 動く "to move; to
  budge". Not "(by itself)": the stories use 動く of people and 始まる of
  songs (UX, #1032). Where the English already differs (入れる "to put
  in", 入る "to enter") leave it, or add only what removes the doubt (出す
  "to take out", since "to get out" is 出る's too; 止める "to stop
  (something moving)", apart from やめる's "to quit"). Keep it short. Cards
  and a chapter's end page show it, both ways; the word's
  page and the reader's pane keep the dictionary's senses. It rewords the
  sense the cards show, which the entry names: the check fails it when
  that isn't the card's sense (a chapter pinned another since), or when a
  chapter pins a gloss for the word too. With both verbs of a pair met,
  cards that still share a meaning are a warning. List a new pair there
  when a story brings in both halves.
- A pin is one sense everywhere, so a word that means another in a fixed
  pattern gets a token repair instead (`TokenRepairs.kt`), which names the
  other sense by one of its glosses: もう is pinned "already", but before
  one of something (もう一回, もう一つ, もう三本) or ちょっと it's "more"
  (#835). できる is pinned "to be able to do"; said of a friend (友達、できた)
  it's "to make (a friend)", of a girlfriend or money "to get", of a meal
  or a bath (ご飯ができた) "to be ready", of something else from a short
  list of things that get made (曲ができた) "to be made", and as できている
  "to be finished" (not after で: 木でできている). Any other noun keeps
  "can" (日本語ができた). Someone's 字 (僕の字, ユキの字) is "handwriting",
  though 字 is pinned "character" for cards.
  時間 after a number or 何 (三時間, 何時間) is "hour", though its card
  asks "time" (pinned in Miho's Manga's No time, as the card would
  otherwise take its first use, The Band's 三時間くらい; #1970).
  一人 after もう (もう一人) or before だけ (一人だけ) is "one person", though
  its card asks "alone" (#2023; read by `Reader.onePerson`, as 一 and 人 are
  two tokens); もう一人じゃない, もう一人で and a sentence ending もう一人だ
  stay "alone", and other counted uses
  (一人、取ってくれた) take a line's pin.
  The word stays one word, so nothing new is counted; only that use
  means the other sense, in the pane, and on the end page of a chapter
  whose first use of the word it is. A card keeps the pin; only a word with
  no pin takes the sense of its first use on the path, as a reading does.
  The gloss the repair names is the one that use shows, as a gloss pin is
  (#861): もう一回 is "more", 友達ができた "to make (a friend)", not the
  start of the sense ("to come into existence; to form"). To name the
  sense by one gloss and show another of it, set `gloss` too. Either must
  be one of the sense's glosses, with its notes or without, or the build
  stops and lists them.
- Where one line means another sense and no pattern says so (a bare
  違う。 is "no, that's wrong" in The name, but 「…違う。」 is "that's
  different" in Drums Next Door, with the same words), pin it on the line:
  a third part after its English, shaped as a chapter's `senses`
  (`["リン|「違う。」", "\"No.\"", {"senses": {"違う": "to be wrong"}}]`, #888),
  a sense's number or one of its glosses by the same rules. It sets that
  every use of the word on that line (#1629; where a line means two senses,
  `"前#1"` pins only its first 前, `#2` its second, as in 家の前で、大学に行く前),
  overriding the chapter's pin and any repair there: the pane and, when it's the chapter's first use,
  the end page show it. Cards don't take a line's pin, but for one on
  another kanji spelling of the entry, which a card first met there is
  headed with (速い in 早い's entry, #1583): pin every line of such a
  spelling, as `MetSenseTest` checks. The entry's spelling with some kanji
  in kana (ご飯 for 御飯, 子ども for 子供) isn't another one: pin it as any
  word. Don't use it in a warm-up.
  The check fails if no word on the line is written that way, if it's
  more than one word, if the sense or gloss isn't the word's, or if the
  line already shows that sense and gloss (the stories' pin, a repair, or
  the first sense). Where no gloss of the pinned sense reads right in the
  pane and on the end page (出る of a voice, 声が出ない, is pinned to sense
  13, the dictionary's "to be produced"), give the sense a wording in
  `SenseNotes.otherSenses` ("to come out (a voice)"); cards never use it.
  Where the line's form means more than any sense says, give it English of
  its own, as a lesson's `run_senses` does: `{"senses": {"走ってきた":
  {"sense": 1, "en": "came running"}}}` (the てくる lesson's line, #2118).
  The pane leads with it as "Here:", over the word's senses; it's kept apart
  (`ReadingWord.own`), so the end page and cards keep the sense's English.
- Notes are rare: an aid for the odd spot where the reader needs cultural
  context the dialogue doesn't make clear, or an exception in the language
  explained. Most chapters have none. A note goes after the paragraph it's
  about (never first), and shows as a 注 marker at that paragraph's end,
  opening the note in the reader's pane. Notes aren't counted as the
  chapter's words, but their Japanese is read so it shows furigana and
  romaji as the story's words do. Don't write a word's reading or romaji
  beside it (母 (はは), 多い (ooi)); the app shows those, and written out
  they show twice. Put it next to its English instead (多い, many).
  Romaji that spells out how something sounds (あっち is said acchi) is
  fine, and so is a single kana named as a sound (い, だ, ゃ): it's shown
  as written. The check fails a reading in brackets after a word.

## Story canon

Decided on #667. Hold new and reworded chapters to these; some older ones
are still to be brought into line.

- Alex arrives in early spring. The Share House 15 is when the cherry
  blossoms come out, not the change of season.
- Miho is a visitor at the share house, not a housemate.
- Alex's hometown is a small coastal town in Quebec, 13 hours behind Tokyo
  in summer and 14 in winter (Messages from Canada: What time is it there?
  and An hour late).
- Yuki's Song relies on lessons from Miho's Manga and Kenta's First Job,
  which are both main line.

## Writing a chapter

To continue a story you don't need the others: read its summary (see
"Generated reports"), its last chapter or two, and the conventions above.
The summary's "Known at the end" is what a reader has by then. Use those
words freely and bring back ones met only once or twice. Pick most new
words from `coverage.md`, most common first: the stories teach the words
used most in casual Japanese, whatever their JLPT level. A less common word
(a higher JLPT level, on no JLPT list, or far down the frequency list or
off it) is fine now and then when the scene needs it: one at a time, clear
from the scene, and worth a review card, since finishing the chapter makes
it one. It counts against the chapter's allowance like any new word, and
nothing more.

Chapters grow as the reader's words do: the allowance grows with length,
and the next few hundred common words need chapters of 150 to 300 words.
A short chapter now and then is fine, but one under half as long as the
chapters before it fails the check.

A chapter's new words must fit its allowance (3% of its running words, and at
least 3), it may bring in one grammar topic its story hasn't used yet
(and should usually bring in none, see the grammar pace below), and every
word should appear in at least two chapters. Every story's chapters may
bring in a topic, the old side stories' too (#705), except an early-tier
library story's.

The main line must fit it on its own (#946): read from nothing, the foundation
and core chapters in path order, with no side or library story, each fits its
allowance, so a learner who follows only the path never finds one over it. The
check names the chapter, its count and the words, and prints the three tightest
chapters.

The allowance is a ceiling, not a target (#667). A chapter that comes in
under it is fine, and no line should exist only to fit a word in.

### Grammar pace

A lesson opens before whichever chapter first uses its topic, in any story
(#534): there's no teaching chapter to name. Using a point you haven't
used before in a story brings its topic in there, so where you first
write a point is where its lesson goes. Everything below counts on each
story's walk: the stories it follows (`after`), then its chapters in order,
as a learner reading it in order meets them. Miho's Manga and Kenta's
First Job are main path, since the stories after them need them.

1. A chapter brings in at most one topic on its walk; the check fails two.
   A word topic (counting, これ / それ) named in `topic` counts as one.
2. At least one chapter with no new topic between two that bring one in,
   on each walk; the check fails it. Arrival 1 to 3 are the exception, as
   the starter.
3. At most 10 new topics per 100 new words over any 10 chapters of a walk,
   after its first 11 topics (through です / ます). `:core:stories` prints a
   warning for each story over it, with its worst run; it doesn't fail.
   New Housemate to The Band and The Share House are over it today, as
   recorded on #513.
4. Guidance, not a rule (Daniel, 2026-12-04): reuse a new point in the
   chapters after its lesson where it reads naturally. There's no number
   of uses to reach; a reader who forgets one reopens its lesson from the
   word pane. A point the next chapters barely use can go in its lesson's
   `more`. To see where points go quiet, `:core:stories` writes
   `core/build/reports/grammar-gaps.md`: on each story's walk, each
   topic's longest run of chapters with no use, and its uses in the 2
   chapters after the one that brings it in. A run over 8 chapters is a
   warning, never a failure. When a story's warnings name a point, bring
   it back in a line or two where a native speaker would use it anyway,
   about 3 or 4 chapters apart; stop where it would feel forced.
5. A new topic whose first point is N4 or harder is gated: it opens for a
   learner only once they've started 400 of the 522 N5 words among
   Jiten's 3,000 most common (`StoryPath.GATE`, the app's `common.json`).
   A chapter that brings one in must be at or past 400 on its walk; the
   check fails it otherwise. The 22 N4 (and harder) topics taught before
   the gate are `"early": true` in `grammar.json` and aren't gated; a new
   topic never gets `early` (じゃん and しか kept it when #732 split them
   off topics taught before the gate). Keep each topic's points at one
   JLPT level (`GrammarTest` checks): a reading level counts a topic only
   when all its points are at or below it. A branch may bring in topics, N4 included, under the same
   rules. An early-tier library story brings in none.

### The zero-to-N5 plan

Daniel approved a plan for the first months (the lesson map in #1273's
comments): every N5 topic opens by the end of The Band, and N4 topics wait
for Kenta's First Job. `plan.json` holds it as data, and the check's PLAN
rules hold the foundation to it (#1350). They read the foundation in path
order (`stories.json`, library stories left out, up to `foundation-end`), as
a learner with no reading level meets it, which no story's own walk does:
Kenta's First Job is read before The Band, but isn't on The Band's walk.

- `n5_by` (a checkpoint, story or chapter): every N5 topic opens by there,
  or the check fails (`plan-n5-late`).
- `n4_from` (a story) and `n4_early` (topic ids): no topic whose first
  point is N4 or harder opens before that story's first chapter, except
  those listed (`plan-n4-early`).
- One lesson a chapter at most, with a lesson-free chapter between two that
  bring one in, as on each walk (Arrival 1 to 3 excepted), but along the
  path (`plan-lessons`).
- `ramp`: a chapter with more than `most` times the lines of the median
  of the `window` chapters before it (that median at least `floor`) is a
  warning, never a failure (`plan-ramp`); with `skip_last`, a story's last
  chapter is exempt. Length is a shape to watch, not a gate.
- `known`: what main fails today, by rule, each topic or chapter id to the
  issue that fixes it. Those are warnings naming the issue; take an entry
  out in the pull request that fixes it, as the check fails one that
  passes.

Change `plan.json` on purpose, in a reviewed pull request: the Story
changes comment leads with a line for each setting that moved.

The solver proves no reading order gets stuck: it takes a chapter whose
words fit and which is missing at most one topic (none gated), learns that
topic whole, and must reach every chapter.

A chapter between two topics is where the latest ones get used: a few lines
with them, in words already met, cost nothing against the allowance.

Every particle, ending and changed verb or adjective in a chapter (and on a
grammar page) must belong to a grammar point in `core/Grammar.kt`, or the
check fails with "no grammar point explains …". If the point exists, its
topic is met by then or brought in by this chapter (one at most); if none does, add the point (with an example
`GrammarTest` checks) and a topic for it in `grammar.json`, or reword the
sentence. If the new point explains a conjugation label, add it to that
label's row in `LABEL_POINTS` too (see core/AGENTS.md). A changed form no point explains but the dictionary lists as one
entry (いらっしゃいませ) is read as that word instead. でも, けど, だけど and
だって opening a sentence are words, not grammar.

The reader reads ～られる on a る verb (食べられる, 来られる) and spoken
食べれる, 来れる as "can" (the `potential` point), and ～れる / ～られる on a
う verb or する as the passive. For a passive on a る verb, reword.
来させる and こさせる are 来る's causative (#873), in kanji or kana.

Write naturally: the reader handles everyday speech the tokenizer gets wrong
(the repairs in `TokenRepairs.kt`, each with its example sentence and a case in `ReaderTrapsTest`). If it
misreads something new, fix the reader and add the case rather than
rewording around it. What's left, by design rather than misreading: ない on
its own (ゴミがない, ことはない) is the word 無い; ありがとうございました,
よかった (良い) and the なん of 何ページ or なんで are entries of their own,
so each counts as a new word; and と opening a sentence (…と、思う) reads as "if", so
keep it after the quote. な before a noun (きれいな部屋) and before ん / の
(そうなんだ) has a lesson of its own, ～な (`na-adjective`, #2168), so like
any topic it opens before the first chapter that uses it: on the main path,
Summer to Snow 8 (きれいな曲だ。). A な there in an earlier chapter brings the
lesson in with it, so reword where that chapter already has one. ただいま,
おかえり(なさい), いってきます and いってらっしゃい read as words.

Some everyday phrases are words of their own in the dictionary, and the
reader reads them whole (`PHRASES` in `Tokens.kt`): お願いします,
よろしくお願いします, 一緒に, すぐに, 誰か (not 誰かな, "I wonder who"),
何か and どこか (not before かな or 分からない, nor 何か。 ending a statement,
"what is it?"), 今まで (not after a から in its clause: 朝から今まで), 今から,
急に and 確かに (not before なる), たまに, 何でも (the repairs in
`TokenRepairs.kt`, #855),
一人で, "alone" (not before 十分: 一人で十分 is one person and で), よかったら
opening a sentence or after もし (after a noun, 天気が良かったら, it's 良い
and ～たら), どうやって (and the 行く or 来る after it is the verb), 男の人 and 女の人 (as a
speaker label, not counted). So is 早く on its own (早く起きた, 早く！),
while 早くない and 早くなる are 早い. Each is a word apart from the one
inside it (お願い, 一緒, すぐ, 誰, 一人, 早い, 男, 女), so the chapter that
uses one first spends a new word on it, even where the shorter word is
known. Where a chapter has no room, the shorter word does the same job:
すぐ寝た for すぐに寝た.

A phrase the dictionary has whole whose last word conjugates across a
particle can be written in any form and is read as one word with that
entry's meaning: 年を取った, 年を取って, 口が悪かった. To add one, put an
`Across` entry in `ACROSS` (`TokenRepairs.kt`): the noun and particle as
written, the verb or adjective, and an example sentence. Like the phrases
above, it's a new word of its own.

こと after 同じ, その, どんな and the like, after an adjective (いいこと,
大事なこと) or after の (ユキのこと, "about Yuki") is the word 事, "thing",
counted as a word. After a verb (食べること, 見たこと) it's grammar: the
～ことがある, ～ことができる, ～ことにする and ～ことになる lessons where it's
one of those, else ～こと (`koto-nominal`, #912), which the ～の / ～こと
lesson teaches with ～の: 食べることが好き.

じゃ or では after から or だけ before ない or ある, a comma between or not
(好きだからじゃない, 先生のためだけでは、ありません), is the negative of だ,
the じゃない lesson; before anything else it stays as it was
(話だけでは、届かない).

より ("than") and など ("and so on") are grammar by design, the `yori` and
`nado` points: like every particle, a lesson explains them and they're
never counted as words.

Use a new grammar point where a native speaker would, not in every line:
a chapter that teaches ので still has friends say から, and one that
teaches ～たことがある doesn't use it for a single night remembered.

Sentences split at 。, ！ and ？ only: a line ending in … alone runs into
the next one, which breaks the sentence and translation count. End it with
。 or give it its own paragraph. A line written wholly in 『』 (a sign, a
lyric, what's written on a calendar) goes on a line of its own, as a
speaker's quote does, so it never runs into the narration after it (#912),
and so does a line wholly in 「」 with no speaker (a message read out,
someone unseen), so it never runs on from the sentence before it (#1017). A library story is held to the length rule too, counting
the chapters before the one it starts from.

### Library stories

A library story (#684) is read from its `from`: its walk is the stories up
to that chapter, then its own chapters, nothing else. Everything above
holds on that walk, and:

- `from` isn't a gate for a reader on the path: its chapters open as any
  do, by what the reader knows, often some chapters before `from` (#1072).
  Until a reader reaches `from` it ranks below the stories whose `from`
  they have, so pick the chapter it's written for, not the earliest it
  could open at.

- `from` names a foundation or core chapter (or a checkpoint in
  `stories.json`), and no story follows a library story.
- A story with a `from` before `foundation-end` brings in no lesson. Those
  with a cast of their own (not `"setting": "foundation"`) are the early tier.
- Everyone who speaks in it is met in it, so it stands alone: someone met
  before its `from` gets a `meets` entry again in the story's own chapter,
  with `"cameo": true`, an `about` that doesn't lean on the foundation's
  plot and the voice they already have. Only they are cameos. A story set
  in the foundation's scenes with its cast (Sora's First Term, the old side
  stories) says `"setting": "foundation"` in its `story.json` instead, and
  the foundation's cast speak in it without being met again.
- What it assumes, the words and lessons it uses that are known at its
  `from`, is worked out when the stories are built (`assumes.json`). A
  learner missing some of those words counts them as new: the story opens
  for them only if, read in order, every chapter still fits its allowance
  (#706). So leave room under each chapter's allowance: under a third of it
  to spare (at least one) is a warning.
- A lesson a library story brings in uses only words met on the spine up
  to its `from` (or wherever else it's brought in, if earlier), so a new
  story never breaks an older lesson.

`python3 tools/stories/headers.py` writes any of `kind`, `from`, `genres`,
`level` and `setting` a `story.json` leaves out, and turns a library story's
`after` into `from` (an `after` alone is still read as `from` for one release,
#704). The app still places a library story by an `after`, which the build
makes from `from`.

`:core:stories` writes `core/build/reports/library.md`: each library
story's start, what it assumes, its new words against the allowance a
chapter, and the reading levels that open it with nothing read. The
"Everyday words" table in `coverage.md` shows how many of the most common
words a learner meets reading the foundation, then one genre. Both are
guides, with no quotas. Lessons written before these rules that use their
story's own words are listed in `PENDING_LESSONS` in `StoryCheck.kt` and get
a warning in place of a problem until they're rewritten; add nothing to it.

Then check it, with the dictionary built (`python3 tools/dictionary/build_dictionary.py`):

    ./gradlew -PcoreOnly=true :core:stories -Pchapter=new-housemate/through-the-wall

That takes a few seconds: it reads every chapter, writes the reports,
and prints what you need for the chapter you name (by id or by its file):
its new words with their readings against the allowance, grammar not
taught yet, anything the checks below find, naming the sentence when a
translation doesn't line up, and the kanji words to check are read as
meant. Without `-Pchapter` it prints every problem in the stories.

The checks (`StoryCheck`) are the rules above, and that the solver reaches
every chapter. A new word in one chapter can push another over its
allowance further on, so read the full list before you're done. Before
committing, run the tests too:

    ./gradlew -PcoreOnly=true :core:stories :core:test

`FontSubsetTest` fails when a story or lesson uses a character the serif and
rounded story fonts don't have (a kanji outside Jōyō, such as 嘘). Build the
dictionary, run `python3 tools/fonts/subset.py` and commit the fonts,
`tools/fonts/chars.txt` and `fonts.sha256`; never merge those two files by
hand, rerun it.

`StoryPathTest` fails on any problem; its report
(`core/build/reports/story-path.txt`) lists each chapter's new words.

The check also reads every grammar popup: the note and example of each point
in `core/Grammar.kt` (#1712). Their words need dictionary entries and a
reading over every kanji, and their grammar tags and pane senses are held to
the same rules as a chapter's. A popup a foundation chapter can open uses
only words met by the first one that can, in path order; a note's form that
has to show others (する, an ending named on its own) is listed in
`POPUP_FORMS` in `StoryCheck.kt`, never the example. A problem names the
point as `_points/<id>`.

The app's `IntroPathBundledTest` (Check pull request) walks a new learner
from setup through the warm-ups, Arrival, Ramen Night and The Share House,
day by day, and Check pull request compares what happened with
`app/src/test/intro-path/` (#1267). A change to those stories, the kana course or the path's rules
changes those transcripts: rewrite them and commit the diff with the
change, so the review sees what a beginner now meets each day:

    ./gradlew -Pbundled=required :app:testDebugUnitTest --tests '*IntroPathBundledTest' -PintroPath=update

## Descriptions and image briefs

Every chapter gets two lines beside its `plot` (#2169; written through the
foundation, the kana warm-ups to Kenta's Village, and the story check now
requires them there, #2186; core and library stories are exempt for now, in
`StoryCheck.ART_EXEMPT`). The
`plot` is the authors' summary, isn't shown and may give the ending away;
these two are for the learner and mustn't.

- `description`: the reader's line for the chapter, written to "Writing a
  description" in `docs/art/thumbnail-placement.md`: one sentence of at
  most 90 characters, present tense, no Japanese; setup only, never the
  turn or the ending; two or three of the scene's key objects named in the
  plain English of the chapter's new words; and only people met by this
  chapter on its story's walk (a newcomer is "a new housemate", not Sora).
  Never a detail, motive or feeling the Japanese doesn't carry (#2106).
- `image`: the brief the chapter's thumbnail is drawn from, in the shape of
  the style guide's scene block: it opens with the season and time of day
  (the cast canon's season where the text gives none: Arrival to The Share
  House is spring of year 1, Summer to Snow summer to winter, New Housemate
  and Kenta's First Job spring of year 2 into summer) and the setting as the guide's settings table
  names it ("the share house's table room", "the ramen shop's counter"),
  then who's in it by name ("at work" where an outfit changes) doing what
  at a moment early in the chapter, not its end, and ends with `Key
  objects:` and two to four concrete nouns from the chapter's new or
  most-used words. No text, writing, readable signs or screens: a text message, a
  letter or a sign is the person holding it, a phone's or game's screen is
  turned away, and a station, street or machine says its signs are blank. Don't
  describe how anyone looks: the character sheets fix that. It follows the
  rules in `docs/art/style-guide.md` ("Rules every image follows") and the
  settings and people in `docs/art/characters.md`.

One image per chapter, each part of a split scene too, as each has its own
words to prime: adjacent parts show different moments or objects. Only
where two parts truly have nothing distinct to show does the later one
share the earlier's, with `"image_shared": "<earlier chapter id>"` in
place of its own `image`; that's the exception. The loader carries all
three into path.json (core `Chapter.description`, `image`, `imageShared`);
the description and `image_shared` stay in the app's index, which a
thumbnail list needs at start, and the brief goes with the text.

The check's rules (group `ART`), for each chapter of a foundation or prologue
story: `art-description`, a `description` that is a non-blank string of at most
90 characters (code points); `art-image`, exactly one of `image` (non-blank) or
`image_shared`, an `image` opening with a season (Early, Late or Mid allowed) and
holding `Key objects:`; `art-image-shared`, an `image_shared` that names an
earlier chapter of the same story that has its own `image`; `art-description`
also fails kana or kanji in it; `art-cover`, a non-blank `image` in the
story's `story.json`. `art-type` holds for every story: a `description`,
`image` or `image_shared` that is there must be a string, and so must a
story.json `image`. The rest (one sentence, present tense, setup only, no one
not yet met, objects from the chapter's words) is guidance the check doesn't
catch.

## The kana prologue

`series/kana-prologue` (`"prologue": true`) is five warm-ups for learners
who read neither kana at setup; nobody else sees it. Warm-up n teaches the
kana course's nth set (`KanaCourse.sets`: the vowels, then the か, さ, た
and な rows): opening it runs that row's lesson and practice, as kana
practice would bring the set in, then its lines are the row's first read.
The check holds a prologue chapter to the kana of its set and the sets
before, and to no cast, grammar topic or grammar at all. Its words aren't
learned: finishing one starts no cards, so they aren't held to an
allowance, and they're left out of the solver, `coverage.md` and the other
summaries. No story may follow it (`after`), so the path stands without it.

A word in kana the tokenizer takes for a name (なつ as Natsu) can be pinned
to its entry in `entries` like any other.

## Kana

The stories are read by learners still learning kana: a kana they haven't
reached in practice has romaji over it. So a chapter adds only a few. The
check reads each story in order, after the stories it follows, from what the
kana prologue teaches (the chart's first sets in `KanaCourse.sets`: the
vowels and the か, さ, た and な rows; `KanaCourse.PROLOGUE_SETS`, which the
check holds to the prologue's five warm-ups). A chapter's new kana are the
ones its text (names and speaker labels too, but not furigana) is the first
there to use, and it may have at most 4, hiragana and katakana together.
Chapters teach no kana and list none; practice brings them in chart order.

One foundation chapter is over, pinned at its count in the check
(`StoryCheck.KANA_EXCEPTIONS`): `arrival/narita` (9), where アレックス,
the label on Alex's first texts, is five (#2104). Don't add to the list.

Every story is held to this, the old side stories too (#705). Each story's
summary says which kana each chapter introduces.

## Splitting a long chapter

A foundation chapter a from-zero beginner takes over 12 minutes to read is a
warning (`chapter-long`): at 1.2 s a character and 10 s a page, each line set
as `StoryLayoutTest` sets it at text size 26 and system text 1.0, on the
reader's page under the word pane (508 dp on the emulator), plus English at
170 words a minute (core `ChapterTime`; JWJ Student's pace, the walk's
`WalkPace.BEGINNER`). It counts the whole sitting (#1747): every character the
pages show, speakers' names included, the chapter's notes, and the lesson of
each topic it brings in on its story's walk as it opens before it (pattern,
summary, the chapter's lead line, forms, lines and notes above "More on …").
It's a warning, never a failure: chapters later on the path are read faster
than a beginner reads.
`:core:stories` ends its warnings with the count and the longest. Split one
at a scene break, a story at a time (#1747):

1. Plan the breaks: `./gradlew -PcoreOnly=true :core:splitPlan
   -Pchapter=yukis-song/the-box` lists every place the chapter could break
   in two, each part's minutes, running words and new words of those
   allowed, the lesson it brings in, and the rules a part would fail
   (`walk-short`, `walk-allowance`, `walk-topics`, `walk-topics-adjacent`,
   a lesson's notes over its budget), read on the story's walk as the check
   reads it; ✓ marks a break whose parts pass at 12 minutes or under.
   `-Pat=24` (or `-Pat=12,30` for three parts) gives one split's details.
   It reads the chapter as written now: split the chapters before it first,
   as shorter chapters before it lower the median `walk-short` measures.
2. The first part keeps the chapter's file and slug, so saved progress
   keeps it. Each later part is a new file with a new slug, listed right
   after it in `chapters`, in order, and names it: `"split_from": "the-box"`.
3. Move each `meets`, `leads`, `senses`, `readings` and `entries` pin to the
   part with its words or people, and give each part its own `title` and
   `plot`.
4. Whatever named the whole chapter as where something starts or ends names
   its last part: a library story's `from`, a checkpoint in
   `stories.json`'s `points`, a story's `after`.
5. Run `:core:stories` and `:core:test`.

What the check catches (the `split-*` rules, once parts name `split_from`):
a part not right after its chapter or out of order, or naming a chapter
that isn't there or is in another story (`split-from`); a library story's
`from`, a checkpoint, an `after` or `plan.json` naming a split chapter's
first part, which moves where a story starts or ends (`split-ref`); a
`readings` pin a part needs but another part kept, as a chapter's readings
hold only in it (`split-reading`); a part that `meets` someone who's only
in another part (`split-meets`). The rest is derived from the text and
already checked: ids and order (a slug listed twice, or a file not listed,
fails the build), new words, lessons and kana against each part's
allowance, someone speaking before they're met, pins whose word left the
chapter, a lesson's notes against its chapter's length. Furigana fades by
reading, so a split changes nothing to keep in step by hand.

Still by hand: choosing the breaks, titles and plots, word swaps that get a
part under its allowance, `"split_from"` itself, and prose elsewhere that
counts chapters or names one by number ("Yuki's Song 8" in AGENTS.md, a
test's comment). A learner who had read past a split chapter sees its later
parts once as new chapters (`AddedChapters`) and reads them again; nothing
credits them yet.

## Writing a grammar lesson

Each topic in `grammar.json` is a lesson page, read just before whichever
chapter first uses its topic, and again whenever it's looked up. Every
lesson has the same shape, so a reader always knows where to look:

1. **`summary`**: what the pattern does, in one or two sentences with a
   short example (`勝ったら, if we win`). At most 35 words.
2. **A line from the chapter**: before a chapter, the lesson opens with
   that chapter's lead line in place of the first of `parts`, picked when the stories are built (written
   with the chapter's needs in `needs.bin`): one of the lesson's own lines where the chapter has it,
   else its shortest sentence, in counted words, using the topic's first
   point, else any of its points. Every chapter that brings the topic in
   needs one of at most 20 words, with its own English; `:core:stories`
   warns over 12, and writes every pick to
   `core/build/reports/lead-lines.md` to look over, since the shortest
   line can give the chapter away. To pick another, name it in the
   chapter's `leads`. The first of `parts` is the default line, shown from
   the Grammar list before the topic is met: a line from the chapter that
   brings it in on the main path, with its English, as written there or
   the end of one with a name or lead-in left off (雨、降ってるよ！ for
   アレックス、雨、降ってるよ！). The check fails a first line that isn't
   one of a chapter's that brings it in.
   The app shows the lead line plain, as the lesson's own lines are: no
   speaker's name, no 「」 and no quote marks around its English (#2139:
   "Yuki says" added nothing). Where
   who says it is the point (polite or casual), set `"speaker": true` to
   keep the name. A lesson's own lines never name a speaker unless it's
   set; the check fails one.
   Where the chapter's line uses a word the learner hasn't met before the
   lesson opens, or a hard name (は before Tokyo, whose lines are all
   下北沢), set `"own_lead": true`: the lesson opens with its own first
   line before every chapter, the shortest natural sentence that shows the
   point in words met before it opens (日本は、きれい！), and the
   first-line rule above doesn't apply. Put the chapter's line under More
   after a note, "In this chapter:", where it helps. A chapter's `leads`
   for such a topic is a problem: there's no lead to name.
   The check fails a line above More, the chapter's lead or the lesson's
   own, with a word or grammar not met before the chapter it opens before
   (`walk-lead-words`): a word the chapter uses earlier on is still new
   when its lesson opens. A word that's wholly the topic's own (思う in
   ～と思う) is fine; だ, ～た and ～たい, which have no line in words met by
   then, are excepted (`NEW_IN_LEAD`).
   A lesson can open before any chapter that can bring its topic in on some
   walk, and that chapter's lead line can use any of its points, so
   the part above More shows every point such a lead line uses (#575; only
   those chapters count since #1640, as だ / です opens only before Arrival
   1, so The string's 静かな doesn't keep な up top): in a
   line, or in a word in the summary, a note or the forms (a lone kana or
   a ～ ending isn't read, so write it in a word: いいじゃん, not ～じゃん).
   The check fails a lead point nothing above More shows, and English
   there that puts something off ("under More", "comes later"). It sees
   the point appear, not whether it's explained: say what it means next
   to the word, in the meaning the lead lines use.
   Nothing above More uses grammar a reader hasn't met when the lesson
   opens, on every walk that brings it in (#1590: 歌えるじゃん！ showed
   じゃん 20 chapters early); under More a line may look ahead
   (～ました in the ～た lesson). The check fails one.
3. **`forms`**, for a pattern that changes a word: a small table of the
   form the reader knows and the new form, with a few words of English.
   `{"head": ["Verb", "Past"], "rows": [["来る", "来た", "come, came"]]}`,
   at most six rows, using words from the stories. A topic about a set of
   words can have up to four columns, a cell for each heading and then the
   English (これ / それ / あれ / どれ has one column for each of こ, そ, あ
   and ど). It shows after the first line, so the notes don't need to spell
   the forms out again.
4. **At most two notes**, each a few sentences, and at most three lines in
   all. A note says what the reader needs to read the next chapters: how
   the form is made, and the one distinction that matters most. The notes'
   length grows with the reader: about 30 words in all for the first
   chapters, up to 90 once chapters run past 120 words (`lessonBudget` in
   `StoryCheck`: 30 plus half the length of the first chapter that brings
   it in).
5. **`more`**: everything else, folded under "More on …": the polite or
   formal version, rarer uses, comparisons with patterns they know, slang.
   It's `parts` again (lines and notes), shown after the rest when opened.

The app adds the rest itself: each line's English under it, and, once the
lesson has been read, lines from the reader's own chapters that use it
(but not a line in its `skip_lines`, such as Chisato's 参ります to a
friend, which uses it where it doesn't belong; the check fails one no
chapter has).
A topic about words rather than an ending (counting, これ / それ) gets
neither the lines nor a link from the reader, and no text can bring it in,
so the one chapter that teaches it names it in `topic`; its lesson has to
stand on its own. The check fails a `topic` naming any other topic.

Every line, forms cell and run of Japanese in a note, under More too, uses only words a reader has
met when the lesson opens, however they got there: the words every story
walk that brings the topic in has met by that chapter, that chapter's own
included. With one chapter bringing it in, that's its story read in order
after the stories it follows. A new word in an example line would show in red and pull the
eye off the grammar. The check names the lesson, the line, the word and the
chapter it's first in. Forms tables and the Japanese in notes are drawn
in plain ink, with furigana, since they show forms rather than words to
learn. So a forms cell or a run of Japanese in a note that shows a form
the reader needs before the stories bring it in (an irregular such as
いい, よくなる or 行った, a class example such as 買う, 買わない, a set
phrase, a counting lesson's number and counter) can be listed in the
topic's `unmet` (`"unmet": ["よくなる"]`), with a line saying why in
`unmet_why`, to allow new words in it. Prefer a word the reader has met
where one teaches the same thing. Example lines are never exempt; the
check fails an `unmet` entry that isn't a forms cell or note run with new
words, and an `unmet` with no `unmet_why`.

Japanese written in notes, the summary and forms is read like the
examples, so it can be tapped: keep it to words a reader can look up, and
put a run of Japanese next to its English (`待って, wait`) rather than
inside a sentence of romaji. A lone kana (た, に) and an ending written
with ～ (～てる, ～った) are shown as written, not read: on their own they'd
read as some other word (たい as 対, versus; かも as 鴨, a duck). Write an
ending that way, or as a whole word (食べたい); the check fails a short run
that reads as a word no story uses or as another lesson's grammar.

Write for a reader of the stories, not a textbook: no grammar terms a
reader hasn't met, and nothing promised for "later". When in doubt, fold
it under `more`.

Changing a line records it again, which costs money; moving a line between
`parts` and `more` doesn't. The check fails a lesson over any of the limits
above, and names the limit.

## Recorded audio

Each sentence is recorded with Fish Audio, one clip a sentence, named by a
hash of the model, voice and text, and kept in the audio bucket
(DigitalOcean Spaces), not the repo. The "Record story audio" workflow is
run by hand only (Daniel, 2026-12-13: recording waits for the final
foundation text). It records the sentences the bucket has no clip for and
uploads them, so a changed sentence is recorded again under its new name.
Until then, and offline, the app reads a line in the phone's voice. To see
what a change would record and cost, without spending anything:

    ./gradlew -PcoreOnly=true :core:storyAudio

It counts every sentence as missing unless `-Phave` names a file of the
bucket's keys, one a line. With `-Precord` and `FISH_API_KEY` set it
records into `build/audio` too (it needs ffmpeg).
Fish's voices differ a lot in loudness, so each new voice first says the
same short passage, and the gain that brings it to the others' loudness goes
in `levels.json`, one per voice, kept in the bucket; the app plays all of
that voice's clips at it, so a shout stays louder than a whisper. Clips are
kept as Fish made them, so a gain can be changed without recording again.
It stops before spending more than `-Plimit` dollars (5 unless given).
