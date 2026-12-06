# The plan for the next stories

Approved by Daniel on 2026-10-17. Phase 1 finishes N5 and the casual core of N4: about 90 chapters across six stories and 30 grammar topics. Phase 2 (the rest of N4) gets its own outlines once Phase 1 is written.

Write the stories in this order, each in its own folder under `series/`, and list each in `stories.json` after the ones already there. Writing is cheap: keep going, and rewrite later if something reads wrong.

## Pace

- A lesson opens before whichever chapter first uses its topic (#534), so a topic goes where its point is first written, on the main path or in a branch. One new topic per chapter at most on each story's walk, and at least two chapters with no new grammar after each. Use each new topic again in the chapters after it where it reads naturally.
- The pacing rules from #513 and #534 hold for everything written from now on, and for rewrites: see "Grammar pace" in `AGENTS.md`. In short, one topic a chapter and a lesson-free chapter between lessons (both checked), reuse where it reads naturally (guidance, with no count), at most 10 topics per 100 new words (a warning), and a new N4 topic only where its walk has met 400 of the 522 most common N5 words (checked; the 23 N4 topics taught already are `early`). Branches may bring in topics; side stories never do. Rule 1's one lesson-free chapter is the floor; Phase 2 keeps two.
- Chapters grow from where The Share House ends (about 30 words) to 150 to 300 words. Grow them a step at a time: a chapter under half the median of the five before it fails the check.
- Most new words come from `COVERAGE.md`, most common first, preferring words friends say. A less common word, whatever its JLPT level or frequency, is fine now and then when the scene needs it: one at a time, clear from the scene and worth a review card. It counts against the allowance like any new word. The allowance is a ceiling, not a target: a chapter under it is fine, and no line should exist only to fit a word in (#667). Bring back recent words often, so every word appears in at least two chapters.
- About one side story (`side: true`, nothing new at all) per ten chapters, following the chapter it continues.

## Grammar topics

Each topic gets an entry in `grammar.json` (in this order, after the ones there) when the first chapter that uses it is written: `id`, `title`, `title_en`, `points`, `summary`, and `parts` whose first line is from that chapter, the line the Grammar list shows before it's met. Before a chapter, a lesson opens with that chapter's lead line instead (see "Writing a grammar lesson" in `AGENTS.md`). The table says where each topic was planned; the stories' text decides where it's met.

| # | Topic id | Title | Points | Story |
| --- | --- | --- | --- | --- |
| 1 | `n-desu` | ～んだ / ～の？ | n-desu, no-question | New Housemate |
| 2 | `filler` | あのー / えーと | filler | New Housemate |
| 3 | `janai` | ～じゃない / じゃん | janai, jan | New Housemate |
| 4 | `keredo` | ～けど / ～が | keredo, ga-but | New Housemate |
| 5 | `volitional` | ～よう / ～おう | volitional | New Housemate |
| 6 | `to-omou` | ～と思う / ～と | to-omou, to-quote | New Housemate |
| 7 | `tte` | ～って / ～という | tte, toiu | New Housemate |
| 8 | `kana` | かな / かも | kana, kamoshirenai | New Housemate |
| 9 | `mashou` | ～ましょう / ～ませんか | mashou, masenka, mashouka | Kenta's First Job |
| 10 | `te-mo-ii` | ～てもいい / ～てはいけない | te-mo-ii, te-wa-ikenai | Kenta's First Job |
| 11 | `naide` | ～ないで / ～ないでください | naide, naide-kudasai | Kenta's First Job |
| 12 | `potential` | ～える / ～られる | potential | The Band |
| 13 | `tara` | ～たら | tara | The Band |
| 14 | `nakereba` | ～なきゃ / ～なくてもいい | nakereba, nakute-mo-ii | The Band |
| 15 | `naru` | ～くなる / ～になる / ～く | naru, ku-adverb | The Band |
| 16 | `mitai` | ～みたい / ～そう | you, sou-looks | The Band |
| 17 | `te-shimau` | ～ちゃう / ～てしまう | te-shimau | The Band |
| 18 | `te-miru` | ～てみる | te-miru | The Band |
| 19 | `dake` | だけ / しか | dake, shika | The Band |
| 20 | `ni-iku` | ～に行く / へ | ni-iku, e | Miho's Manga |
| 21 | `yori` | より / ～のほうが | yori, hou-ga | Miho's Manga |
| 22 | `toki` | ～とき | toki | Miho's Manga |
| 23 | `mae-ni` | ～前に / ～た後で / ～てから | mae-ni, ato-de, te-kara | Miho's Manga |
| 24 | `ya` | や / ～たり / など | ya, tari, nado | Messages from Canada |
| 25 | `no-nominal` | ～の (the one, doing) | no-nominal | Messages from Canada |
| 26 | `te-kureru` | ～てくれる / ～てあげる / ～てもらう | te-kureru, te-ageru, te-morau | Yuki's Song |
| 27 | `node` | ～ので / ～し | node, shi | Yuki's Song |
| 28 | `noni` | ～のに | noni | Yuki's Song |
| 29 | `hou-ga-ii` | ～ほうがいい / ～すぎる | hou-ga-ii, sugiru | Yuki's Song |
| 30 | `ta-koto` | ～たことがある | ta-koto-ga-aru | Yuki's Song |

Phase 2 is now the core series, "One More Year" (below); its N4 order replaces this list. The list as first written: passive and causative; ～ておく / ～てある; ～ていく / ～てくる; ～始める / ～終わる / ～続ける; ～やすい / ～にくい; ～てほしい; ～てくれませんか / ～なさい; ～つもり / ～ようと思う; ～ことにする / ～ことになる; ～ことがある / ～ことができる; ～ようになる / ～ようにする; ～ば / ～なら; ～と (whenever); ～ても; ～そうだ / ～らしい; ～はず; ～ところ / ～たばかり; ～ながら; ～までに; ～うちに; くらい / ほど; ずつ / ばかり; ～でも; ～ため; ～かどうか; ～について / ～として / ～にとって / ～によって; っけ / もん / さ; ぞ / ぜ / わ and the plain command.

## Stories

| Order | Id | Title | Chapters | Follows (`after`) | Topics |
| --- | --- | --- | --- | --- | --- |
| 1 | `new-housemate` | New Housemate | about 24 | `share-house` | 1 to 8 |
| 2 | `kentas-first-job` | Kenta's First Job | about 10 | `new-housemate` | 9 to 11 |
| 3 | `the-band` | The Band | about 24 | `new-housemate` | 12 to 19 |
| 4 | `mihos-manga` | Miho's Manga | about 12 | `the-band` | 20 to 23 |
| 5 | `messages-from-canada` | Messages from Canada | about 8 | `mihos-manga` | 24 to 25 |
| 6 | `yukis-song` | Yuki's Song | about 16 | `the-band`, `kentas-first-job`, `messages-from-canada` | 26 to 30 |
| 7 | `new-year` | New Year at the House | 10 | `yukis-song` | ～方, ～中, ～ておく (#552) |
| 8 | `spring-next-door` | Spring Next Door | 10 | `new-year` | none (#553) |

All six are main line (#513): each follows whole stories, so Home and Read offer them before the branches, and Messages from Canada and Yuki's Song may use what Kenta's First Job and Miho's Manga teach. Kenta's First Job and The Band both follow New Housemate alone, so neither may use the other's words or topics: Kenta's First Job's polite forms can't appear in The Band. Yuki's Song follows everything before it.

### Cast

Returning: ユキ (Yuki), ケンタ (Kenta), ミホ (Miho), 店長 (the ramen shop manager), アレックス (Alex, by message until the end), 母 (Alex's mom).

New, each speaking only from the chapter whose `meets` introduces them:

- **ソラ** (Sora): takes Alex's old room; 19, from Hokkaido, starting university. Polite and nervous at first (あのー, えーと, です), slowly casual, so the learner hears the switch.
- **ダイチ** (Daichi): drummer Yuki meets at the live house. Loud and cheerful.
- **リン** (Rin): guitarist. Cool, says little, kinder than she looks. Katakana cast names are always read as names, so リン isn't 燐.
- **田中さん** (Tanaka): Kenta's senior at the game company. Strict, fair, always polite.

### New Housemate (spring)

Sora moves into Alex's room, lost and polite, and Yuki shows him around the way she once showed Alex. One night he hears her singing through the wall (歌うんだ？). Yuki has been writing songs since Alex left but only plays bass for other bands. Kenta is busy with his new job. Miho drags everyone to an open mic; Yuki says she'll try next time, and Sora signs her up anyway (ソラが「ユキさんが歌う」って). Ends with her first song on stage: shaky, then good.

### Kenta's First Job

Kenta's first weeks at the game company, with polite speech at work beside his usual speech at home; the contrast is the lesson. Lunch invitations (行きませんか), what he may and mustn't touch (触ってはいけない), Tanaka-san's rules (～ないでください). Ends with his name in a game's credits.

### The Band (summer)

Yuki forms a band with Daichi and Rin. Practice in a rented studio, whether they can play the summer festival (出られる？), what happens if they win (勝ったら), the heat, a broken string, Yuki trying to write lyrics, and only three songs to their name (三曲しかない). Ends on the festival stage in the same park as The Share House's festival.

### Miho's Manga

Miho draws a manga of her own for a magazine contest, with a heroine based on Yuki and her band. A trip to the publisher, comparing her pages with the pros', memories of drawing as a kid, and the work before and after the deadline. Ends with an honourable mention and a new editor's card.

### Messages from Canada

Short chapters of group-chat messages between Alex and the house: snow back home, his new job, what he did on the weekend (散歩したり、料理したり), the festival video. Ends with Alex saving for a ticket.

### Yuki's Song (autumn and winter)

The band gets a slot at a real live house in Shimokitazawa. Yuki finishes the song she started for Alex in The Share House. Sora makes flyers (作ってくれた), Miho draws the poster, Yuki practises too hard and gets sick (練習しすぎ), and nothing goes to plan even though they prepared (練習したのに). Ends with the show, and Alex in the crowd: he came back to hear it.

### New Year at the House (year end and New Year, #552)

Alex stays two more weeks after the show, until the first Monday of the new year. The house's big year-end clean, 木村さん (the owner, a retired teacher in his seventies who lives next door; voiced by 浩明 Hiroaki) and his old building, shopping for New Year food, New Year's Eve, the first shrine visit before dawn, and New Year's lunch. Ends with the train to Narita again. It moves the main walk toward the N4 gate: about 58 of the 522 common N5 words, no new N4 topic. ～方 comes in at chapter 3, ～中 at 6 and ～ておく (`early`) at 9, with lesson-free chapters between. Told in the third person by the usual narrator.

### Spring Next Door (late winter into spring, #553)

A few weeks after Alex flies home, 木村さん slips on the snowy steps of his house next door and hurts his foot; the doctor says he's to stay home until spring. The share house takes turns walking his late wife's dog マル, doing his shopping and keeping him company. His old photos show his thirty years as a high school teacher, and one of his students, 石井さん (now a company president; voiced by 拓也 Takuya), comes to visit. By spring the tree in his garden is in flower, he's walking again, and they have tea in his garden. It takes the main walk past 400 of the 522 common N5 words, with no new grammar topic: it reuses what the walk has taught. Told in the third person by the usual narrator.

## Core series: One More Year

Outlined for #712, from the approved library proposal (#684). Outline only: no chapter is written yet. Each story gets its own plan issue and chapter PRs, as the foundation's did, and the text decides the details. In the new story format these are `kind: core` stories, each following the one before (`after`), the first following Kenta's Village.

### Premise and the year's arc

It's September, the week after Kenta's Village. Kimura-san comes over with a letter from his son マコト in Osaka: the share house, the old house Kimura-san was born in and his parents' before him, is to be sold at the end of March, and Kimura-san is to move to Osaka (売ることになりました). Since his fall on the snowy steps last winter, his son hasn't stopped worrying. The roof needs a repair Kimura-san can't afford, and a man who lives alone shouldn't be looking after two old houses.

The housemates have until spring: the rest of the house's year, which runs to the end of March, as Japan's school and work years do. That's the "one more year" of the title, and it's also what they finally ask for. Over the year Yuki's band plays four towns on four Saturdays, Kenta leads a team at work for the first time, and Sora applies to study in Canada. In late winter they put on a fundraiser at the ramen shop, fix what they can themselves, and Miho draws the house's story. In March they ask Makoto, face to face, for one more year: あと一年、待ってくれませんか. Kimura-san, who let the letter decide for him in chapter 1, decides for himself in the last story (売らないことにした), and the housemates take on running the house. Sora leaves for Canada, and in April a new face is at the door with a suitcase, as Alex and Sora once were.

The real problem was never the roof: it's a son far away who's afraid for his father. The plan works because Makoto comes to see that his father isn't alone.

**Time:** September to April, seven months in six stories. **Canon kept:**

- Miho is a visitor. She's at the house a lot and minds about it as much as anyone, but she lives elsewhere and works at the manga shop.
- **Alex stays in Canada for the whole series.** He's there by video call and messages, as in Spring Next Door 8, with Quebec 13 hours behind Tokyo (14 in winter). He doesn't come back in person: his second return would cost the story its long-distance pull, and it can wait for a later series. His part is real, though. Yuki tells him first (The Letter), he coaches Sora on Canada (The Interview), and he meets Sora at the airport (Spring Again).
- The house has three rooms, which Yuki, Kenta and Sora hold (Alex slept beside the table at New Year), so the new housemate takes Sora's room, which was Alex's.
- Kimura-san's son is new. Nothing written so far contradicts him: Kimura-san's "a life of just me and Maru" fits a son who lives far away.

**New cast** (voices picked from `voices.json` when each is written, not ones heard on the walk recently):

- **マコト** (Makoto), Kimura-san's son, about 45, works at a bank in Osaka. Careful and tired, and not the villain: he loves his father and doesn't know how to say so. Narration calls him 木村さんの息子 until he's met.
- **ユウト** (Yuto) and **サキ** (Saki), Kenta's two new juniors at the game company. Yuto is quiet and never asks. Saki is sure of herself and never listens.
- **ヒナ** (Hina), 18, from Kagoshima, starting at an art college in Tokyo in April: the new housemate. **ヒナの母**, her mother, who comes to see her settled and gives orders all the way (ちゃんと食べなさい).

Returning: everyone on the foundation's walk. Alex, Miho, Daichi, Rin, the manager, Tanaka-san, Ishii-san and Maru all have parts. Kenta's family from Kenta's Village may cameo (his mother sends rice for the fundraiser). Keep out anyone met only in a library story.

### The stories

Six stories and 81 chapters, lessons in the chapters named. Chapters grow from Kenta's Village's 200 words to about 300 by Spring Again (allowance 6 to 9 new words), a step at a time.

| # | Id | Title | Season | Chapters | Lessons in chapters |
| --- | --- | --- | --- | --- | --- |
| 1 | `the-letter` | The Letter | September and October | 13 | 1, 4, 7, 10 |
| 2 | `four-saturdays` | Four Saturdays | October and November | 13 | 1, 4, 7, 10 |
| 3 | `kentas-team` | Kenta's Team | December | 14 | 1, 4, 7, 10, 13 |
| 4 | `the-interview` | The Interview | January and February | 14 | 2, 5, 8, 11, 14 |
| 5 | `saving-the-house` | Saving the House | February and March | 14 | 3, 6, 9, 12 |
| 6 | `spring-again` | Spring Again | March and April | 13 | 1, 4, 7, 10 |

#### 1. The Letter (September and October)

The letter, and the house's first weeks of not knowing. Rumors come in from the neighborhood: a company is buying, the house will come down for apartments. They find out the roof's price, hear for the first time why Makoto is afraid, and decide to try. It ends with Yuki on a late-night call to Alex, and the band saying they'll go on the road and put what they make into the house.

- **Yuki:** the house has been her home longer than anyone's. She holds everyone together and won't say what losing it would mean to her.
- **Kenta:** just back from his village and his father's bed, he's the first to say a home is worth fighting for, which surprises everyone, him most.
- **Sora:** this is where he learned to talk casually and to live without his parents. He fears change and says nothing.
- **Miho:** "it's not even my house" is the first thing she says, and then she cries. It's hers too, in every way but the rent.
- **Kimura-san:** he wants to keep the house and doesn't want to be a burden to his son. For now the second wins.
- **Others:** the manager is where the rumors come from ("I heard…"). Alex is on the late-night call.

#### 2. Four Saturdays (October and November)

The band's first small tour: four Saturdays, four towns, in Kimura-san's white car with Yuki driving, Daichi's drums in the back and Sora filming. There are five people at the first show, Daichi gets them lost on the way to Nagoya, and Rin's father comes to a show for the first time. In Osaka, Yuki goes to see Makoto alone. He comes to the show and stands at the back. On the long drive home they split the money, and it's very little.

- **Yuki:** her dream at small size, and a talk with Makoto that shows her the problem isn't money.
- **Daichi:** plans everything, gets everything wrong, is never down for long.
- **Rin:** Nagoya is her hometown. She almost quit music once, and her quiet father in the second row is the story's surprise.
- **Sora:** his camera (from Kenta's Village) and a film of the tour, which the house watches in the last chapter.
- **Kenta:** at home with Kimura-san and Maru while the band is away. A small hint that work is about to change.
- **Makoto:** met at last, in his own city, and more human than his letter.

#### 3. Kenta's Team (December)

Tanaka-san puts Kenta in charge of a small update to the game, due before the year-end holidays, with two new hires: Yuto, who never asks, and Saki, who never listens. Kenta does everything himself, sleeps at his desk, and nearly misses the deadline, until he learns to ask for help and to let them do the work. It ships, with Saki presenting it. What Kenta learns about leading is what the house needs next.

- **Kenta:** the gamer who never got up becomes someone people follow. It's a funny story, and his best one.
- **Tanaka-san:** strict and fair as always. Twice she shows Kenta she was once where he is.
- **Yuto and Saki:** each wrong about the other, each good at what Kenta isn't.
- **Yuki and Sora:** at home, keeping his dinner warm and keeping the house going while he's gone.
- **Kimura-san:** quietly, a second winter alone next door. The house watches his steps.

#### 4. The Interview (January and February)

A year after Alex flew home, Sora finds a poster for a year's exchange at a university in Quebec City, a few hours from Alex's town. He fills in the form and doesn't tell anyone, because leaving would empty a room in a house that needs every one. Yuki finds the form and makes him send it. There's an essay, video calls with Alex, a paper round, interview practice with Kimura-san (a teacher again for a few evenings), a call to his parents in Hokkaido, and the interview. The last chapter is the letter that says he can go.

- **Sora:** from the nervous boy of New Housemate to someone who chooses to be far from home. It's the series' coming-of-age.
- **Alex:** Sora's guide to Canada, and through Sora's eyes, someone who has moved on a little.
- **Kimura-san:** useful and needed. Teaching Sora brings him back to life, and the others notice.
- **Yuki:** she pushes Sora to go even though it costs the house. Her own year with Alex is in every line she doesn't say.
- **Kenta:** the one who says "we'll find someone for the room". He means it.

#### 5. Saving the House (February and March)

Makoto writes that the buyer wants an answer by the end of March. The house makes a plan: Kenta's schedule, Ishii-san's numbers (the rent can pay off the roof over a few years if the house runs itself), weekends of painting the walls themselves, and a fundraiser night at the ramen shop with the band. Miho draws a booklet of the house's history, from Kimura-san's parents to the old students who slept in his class. Makoto comes to Tokyo, and they ask him for one more year. He takes Miho's booklet home on the Shinkansen and says he'll think about it.

- **Yuki:** she leads, and sings a song for the house at the fundraiser.
- **Kenta:** he runs the plan the way he ran his team.
- **Miho:** her booklet is the heart of it. Sato-san sees it and asks for a short story of her own, her first paid pages.
- **Ishii-san and the manager:** Kimura-san's old students paying back their teacher, each in their own way.
- **Kimura-san:** watches his own life drawn on paper.
- **Makoto:** for the first time, he sees his father among people.

#### 6. Spring Again (March and April)

The answer. Makoto comes back, and father and son talk properly for the first time in the book. Kimura-san decides, himself, not to sell, and gives Yuki the house's keys and ledger. Sora's farewell, Narita again, and on the house's screen Alex waiting at the airport in Canada. Then Hina arrives from Kagoshima with her mother and a suitcase. There's a first night, Yuki showing her the house the way she showed Alex and Sora, and tea under the tree in Kimura-san's garden in flower. "One more year" begins.

- **Kimura-san:** from letting things decide for him (ことになる) to deciding (ことにする).
- **Yuki:** the house is hers to run now, and she's the one at the door.
- **Sora:** leaves, the way Alex did, with the house walking him to the station.
- **Kenta:** Kimura-san's yearly question ("got a girlfriend yet?") one more time, under the tree.
- **Hina:** the new face. Her mother's orders and her own nerves echo Sora at the start of New Housemate, and Hina can lead a later series.
- **Alex:** at the airport in Canada, with Sora walking out to meet him.

### The N4 grammar order

After Kenta's Village (～てくる / ～ていく and ～と), 26 N4 topics are left: every N4 point in `Grammar.kt` that isn't in a topic yet, plus the five the foundation leaves to library stories (～つもり, くらい / ごろ, ～てほしい, ～ながら, ～ことにする). Once the core is written, every N4 point is taught on its walk. Each chapter brings in one topic, and **at least two lesson-free chapters follow each one**, across story boundaries too (Phase 2's floor; the check enforces one). That makes 26 lesson chapters in 81. The schedule is tight. If the text moves a lesson later, add a chapter rather than closing a gap.

| # | Topic (id) | Points | Story · chapter | The scene that brings it in |
| --- | --- | --- | --- | --- |
| 1 | ～ことになる (`koto-ni-naru`, new) | koto-ni-naru | The Letter 1 | The letter: この家を売ることになりました。 |
| 2 | ～そうだ / ～らしい (`sou-hearsay`, new) | sou-hearsay, rashii | The Letter 4 | Rumors: マンションになるらしい. The manager: 会社が買うそうだ. |
| 3 | くらい / ごろ (`kurai-goro`) | kurai, goro | The Letter 7 | The roof's price (どのくらい？) and Makoto's call around nine (九時ごろ). |
| 4 | ～なら (`nara`, new) | nara | The Letter 10 | The plan's first night: お金なら… 自分たちで直すなら… And Kimura-san: 君たちなら. |
| 5 | ～つもり / ～ようと思う (`tsumori`) | tsumori, you-to-omou | Four Saturdays 1 | Planning the tour: 家に、全部、渡すつもり. |
| 6 | ～はず (`hazu`, new) | hazu | Four Saturdays 4 | Lost on the way to Nagoya: ここのはずなんだけど. |
| 7 | ～れる / ～られる, passive (`passive`, new) | passive | Four Saturdays 7 | Osaka: 父に頼まれた. Makoto: 家は、壊されるかもしれない. |
| 8 | ばかり / ずつ (`bakari`, new) | bakari, zutsu | Four Saturdays 10 | The drive home: おにぎりばかり, and the money, 一人いくらずつ. |
| 9 | ～までに (`madeni`, new) | madeni | Kenta's Team 1 | Tanaka-san: 二十日までに. The deadline the whole story runs on. |
| 10 | ～でも (`demo`, new) | demo | Kenta's Team 4 | Tanaka-san: お茶でも飲みませんか, and Kenta's 誰でもできる. |
| 11 | ～ながら (`nagara`) | nagara | Kenta's Team 7 | Eating at his desk while he works (食べながら), testing while talking. |
| 12 | ～てほしい (`te-hoshii`) | te-hoshii | Kenta's Team 10 | Learning to ask: ユウトに、これをやってほしい. |
| 13 | ～せる / ～させる, causative (`causative`, new) | causative | Kenta's Team 13 | Saki: 私にやらせてください. Kenta lets her present. |
| 14 | ～てある (`te-aru`, new) | te-aru | The Interview 2 | Yuki finds the form: 机に置いてある. What it says: ここに書いてある. |
| 15 | ～ところ / ～たばかり (`tokoro`, new) | tokoro-ing, tokoro-just, tokoro-about, ta-bakari | The Interview 5 | A call with Alex, home from work (帰ってきたところ), while Sora is in the middle of the essay. |
| 16 | ～かどうか (`ka-douka`, new) | ka-douka | The Interview 8 | Waiting to hear whether he's through, and whether to tell his parents. |
| 17 | ～について (`nitsuite`, new) | nitsuite | The Interview 11 | Interview practice: 家族について、話してください. |
| 18 | ～ことができる (`koto-ga-dekiru`, new) | koto-ga-dekiru | The Interview 14 | The letter: 留学することができます. |
| 19 | ～やすい / ～にくい (`yasui`, new) | yasui | Saving the House 3 | Painting old walls (塗りにくい), and what makes a house good to live in (住みやすい). |
| 20 | ～始める / ～続ける / ～終わる (`hajimeru`, new) | hajimeru, tsuzukeru, owaru | Saving the House 6 | Painting starts, rain starts (降り出した), Miho finishes drawing (描き終わった). |
| 21 | ～ため(に) (`tame`, new) | tame | Saving the House 9 | The fundraiser: この家のために. |
| 22 | ～てくれませんか (`te-kuremasenka`, new) | te-kuremasenka | Saving the House 12 | The title line, to Makoto: あと一年、待ってくれませんか. |
| 23 | ほど (`hodo`, new) | hodo | Spring Again 1 | The first warm morning: 今年の冬は、去年ほど寒くなかった. |
| 24 | ～ことがある (`koto-ga-aru`, new) | koto-ga-aru | Spring Again 4 | Father and son: 夜、寂しくなることがある. |
| 25 | ～ことにする (`koto-ni-suru`) | koto-ni-suru | Spring Again 7 | Kimura-san: 売らないことにした. |
| 26 | ～なさい / ～ろ (`imperative`, new) | nasai, imperative | Spring Again 10 | Hina's mother: ちゃんと挨拶しなさい. |

**Why this order.** It puts the most common patterns in casual speech first: なら, くらい / ごろ, the hearsay pair, つもり, はず, the passive and ばかり are all high on COVERAGE's list. They're also the patterns writers keep having to dodge (#648's "keep out" list: 五時に, not 五時ごろ; no 着くはずだ; no passive on a う verb). Teaching them first frees every chapter after them to read naturally. The rest are placed where the story's register calls for them, rather than ranked by usefulness. Notes on the ones that aren't obvious:

- **～ことになる first, ～ことにする last.** The premise and the ending are one pair: decided for him, then deciding for himself. ～ことにする is common, and a reader of the bakery (a library story) meets it far sooner. On the core, it's worth holding for the line it was made for.
- **The formal patterns cluster in The Interview.** ～ことができる, ～について and ～かどうか belong to essays, forms and interviews. In a story about those, Sora says them where a native speaker would, and friends keep using the potential and って.
- **～までに opens Kenta's Team,** because the deadline runs through every chapter. Writers can't avoid it in a deadline story.
- **The passive comes before the causative** (Four Saturdays, then Kenta's Team 13), so the causative's lesson can tell them apart. Saki's ～させてください is the causative's most common use.
- **ばかり comes before ～たばかり** (8, then 15), so the later lesson can point back to it.
- **～ておく (foundation) comes before ～てある,** and both before the interview's paperwork, so ～てある's lesson can set the three side by side: ～ている, ～ておく and ～てある.
- **～たことがある (foundation) and ～ことがある are kept apart.** The "sometimes" form comes late, so the past one is firm first, and its lesson leads with the contrast.
- **～なら comes after ～たら, ～ば and ～と,** all taught by the foundation's end, so its lesson's `more` can compare all four.
- **～やすい / ～にくい and ～始める come after ～すぎる** (foundation): the same stem-plus-ending build, which their lessons can say.
- **The commands come last.** ～ろ and ～なさい are rare among friends and mostly come from parents, coaches and manga. Hina's mother is the first time the story needs them.
- **～てくれませんか is the climax of Saving the House** because the polite request to Makoto is the title line. Casual くれない？ may read as ～てくれる before then; check it with the reader before writing, and if it doesn't, keep casual requests to ～て.

**Keep out until the chapter.** A lesson opens where its point is first written (#534), so each untaught point stays out of the text until its chapter: no noun + でも (sentence-opening でも is a word), no ごろ or くらい, no ～ろ commands (止まれ, 座れ), no ～始める, and no ～ところ after a verb. The reader reads ～られる on a る verb as "can", so write the passive on う verbs and する (言われた, 呼ばれた, 頼まれた, 壊される), or reword. The N3 points in `Grammar.kt` (～うちに, ～として, ～にとって, ～によって, っけ, もん, さ) aren't in this plan: keep them out, or a library story can bring them in later.

**Lesson lines.** Library stories from `foundation-end` bring in nine of these topics first (the hearsay pair, the passive, ～やすい, ～ながら, ～までに, ～つもり, ～ことにする, くらい / ごろ, ～てほしい), so under Architect's lesson-word rule (#684), those lessons' fixed `parts` use foundation words only. The other 17 use foundation and core words up to their chapter. Each chapter's lead line still carries its scene. The five existing topics already have `parts` from the branch stories: check them against the new walk when the chapter that brings each one in is written.

**Reuse.** Bring each new topic back in the chapters after it, where a speaker would use it anyway. Also bring back what the foundation has gone quiet on (`grammar-gaps.md` at Kenta's Village's end): ～てみる, ～ましょう, fillers, ～てしまう, ～てもいい and ～ないで were the longest gaps on #667. The new pattern goes in the lines a native speaker would say it in, never 10 lines in a row (#667's drills: Kenta's First Job 4, Miho's Manga 7).

### Checkpoints

Library stories start from these named points (`stories.json` aliases, #709). The core's words grow about 90 a story. The counts are estimates until each story is written: the check prints the real ones.

| Checkpoint | Chapter | Words known (about) | Lessons | Core lessons by then |
| --- | --- | --- | --- | --- |
| `foundation-end` | Kenta's Village's last | 670 | 58 | none |
| `core-1` | The Letter's last | 760 | 62 | ～ことになる, ～そうだ / ～らしい, くらい / ごろ, ～なら |
| `core-2` | Four Saturdays' last | 850 | 66 | adds ～つもり, ～はず, the passive, ばかり / ずつ |
| `core-3` | Kenta's Team's last | 940 | 71 | adds ～までに, ～でも, ～ながら, ～てほしい, the causative |
| `core-4` | The Interview's last | 1,030 | 76 | adds ～てある, ～ところ / ～たばかり, ～かどうか, ～について, ～ことができる |
| `core-5` | Saving the House's last | 1,120 | 80 | adds ～やすい / ～にくい, ～始める / ～続ける / ～終わる, ～ため(に), ～てくれませんか |
| `core-end` | Spring Again's last | 1,200 | 84 | adds ほど, ～ことがある, ～ことにする, ～なさい / ～ろ |

As #684 says, most library stories start at `foundation-end`. A story starts at a core checkpoint only when it needs that grammar to read naturally (a mystery full of ～はず and the passive might start at `core-2`), and then it assumes only the core lessons it uses. Nothing in a library story depends on the core's plot.

### Why it's worth reading for its own sake

The core is never required, so it has to win on story. Each one has a question the reader wants answered, set pieces worth the reading time, and a payoff that leans on characters the reader has known for 190 chapters.

- **The Letter:** a threat to the place the whole foundation happened in, and a mystery (who's buying, and why now?) that turns out to be a family story.
- **Four Saturdays:** a road trip, live shows going wrong, the white car again, and the first meeting with the "villain", who isn't one.
- **Kenta's Team:** a workplace comedy with a deadline clock. The house's slacker is in charge, and the stakes are small and real.
- **The Interview:** will Sora get in, and should he go? A coming-of-age story, and the closest the series gets to Alex.
- **Saving the House:** a heist-shaped plan (a plan, a team, a night that has to go right), and Miho's booklet, which ends up mattering more than the money.
- **Spring Again:** the payoff. A father and son, a decision, a goodbye at Narita, and a new arrival that turns the first chapter of Arrival around: now the house is the one waiting at the door.

Small threads run through all six: Kimura-san's yearly question to Kenta, the white car, Maru's walks, Yuki and Alex's time difference, and the tree in Kimura-san's garden, green in The Letter, bare in Kenta's Team and in flower in Spring Again.

### Natural stories first

- No chapter exists to show a pattern. Every lesson chapter above is a scene the story needs anyway, and the pattern is in it because that's what people say there. Where the text finds a better place for a lesson, move it (keeping the gaps) and update this table.
- Words come from COVERAGE.md, most common first, where scenes need them. The 14 common words the reader used to split (お願いします, 一緒に, 誰か, 方 and the rest) count now (#683), so The Letter can bring in whichever Kenta's Village doesn't. Each story's scenes also bring their own words, as genre stories do: the house sale (必要, 理由, 相談, 反対, 残る), the road (場所, 探す, 運ぶ), the office (受ける, 選ぶ, 普通, 最近), the application (一度, 落ちる, 続く) and the move (引っ越す). Many are N4 or N3, which is fine: the core is where N4 vocabulary lives for readers who don't follow a genre.
- The allowance is a ceiling, not a target (#667), and no line exists only to fit a word in.
- Every story is told in the third person by the usual narrator.
