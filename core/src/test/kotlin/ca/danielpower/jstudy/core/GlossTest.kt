package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GlossTest {
    @Test
    fun `a brief meaning drops bracketed notes`() {
        assertEquals("to come; to approach; to arrive", Gloss.brief(listOf("to come (spatially or temporally)", "to approach", "to arrive")))
    }

    @Test
    fun `a brief meaning keeps at most three glosses`() {
        assertEquals(
            "but; however; though",
            Gloss.brief(listOf("but", "however", "though", "nevertheless", "still", "yet", "even so", "also", "as well")),
        )
    }

    @Test
    fun `a brief meaning stops at a semicolon before 40 characters`() {
        assertEquals(
            "to understand; to comprehend; to grasp",
            Gloss.brief(listOf("to understand", "to comprehend", "to grasp", "to see", "to get", "to follow")),
        )
        assertEquals(
            "to look after; to take care of",
            Gloss.brief(listOf("to look after", "to take care of", "to attend to")),
        )
        assertEquals(
            "please remember me; please treat me well",
            Gloss.brief(listOf("please remember me", "please treat me well", "please take care of me")),
        )
    }

    @Test
    fun `a brief meaning keeps a long first gloss when it's the sense's only one`() {
        // お土産, 初詣: a long first gloss stays whole when there's no shorter one to give way to (#609).
        val long = "first shrine visit of the New Year"
        assertEquals(long, Gloss.brief(listOf(long)))
    }

    @Test
    fun `glosses that are the same without their notes show once`() {
        assertEquals("to go; to move", Gloss.brief(listOf("to go (somewhere)", "to go (by train)", "to move")))
    }

    @Test
    fun `a gloss that is all brackets stays`() {
        assertEquals("(something); thing", Gloss.brief(listOf("(something)", "thing")))
        assertEquals("dog", Gloss.plain("dog (Canis (lupus) familiaris)"))
    }

    @Test
    fun `a question keeps the notes that tell close words apart`() {
        assertEquals("to be (of animate objects); to exist", Gloss.brief(listOf("to be (of animate objects)", "to exist"), keepNotes = true))
        assertEquals("to be; to exist", Gloss.brief(listOf("to be (of animate objects)", "to exist")))
        assertEquals(
            "to open (a door, etc.)",
            Gloss.brief(listOf("to open (a door, etc.)", "to unwrap (e.g. parcel, package)", "to unlock"), keepNotes = true),
        )
    }

    @Test
    fun `a brief meaning keeps a note that makes it negative`() {
        // あまり, 全然, なかなか (#882): without the note, "much" says the opposite.
        assertEquals("(not) very; (not) much", Gloss.brief(listOf("(not) very", "(not) much")))
        assertEquals("(not) at all; (not) a bit", Gloss.brief(listOf("(not) at all", "(not) a bit", "(not) in the least", "(not) in the slightest")))
        assertEquals("(not even) a bit of", Gloss.plain("(not even) a bit of"))
        assertEquals("(never) again", Gloss.plain("(never) again"))
        assertEquals("not in the least (with neg. verb)", Gloss.plain("not in the least (with neg. verb)"))
        assertEquals("(not) either (in a negative sentence)", Gloss.plain("(not) either (in a negative sentence)"))
        assertEquals("(with neg) by no means", Gloss.plain("(with neg) by no means"))
    }

    @Test
    fun `other notes about negatives still go`() {
        assertEquals("whether", Gloss.plain("whether (or not)"))
        assertEquals("to consume", Gloss.plain("to consume (with negative feelings)"))
        assertEquals("light", Gloss.plain("light (i.e. not heavy)"))
        // A kept note inside one that goes, goes with it.
        assertEquals("go", Gloss.plain("go (but (not) far)"))
    }

    @Test
    fun `no glosses is an empty meaning`() {
        assertEquals("", Gloss.brief(emptyList()))
    }

    @Test
    fun `a long first gloss gives way to the sense's shortest`() {
        // ライブハウス (#609): the first is a description, the second a meaning.
        assertEquals("live music club", Gloss.brief(listOf("shop, bar, etc. where live jazz, pop, rock, etc. is performed", "live music club")))
        assertEquals("open", Gloss.brief(listOf("open (car, collar, tournament, etc.)")))
        // A short first gloss leads as before: ちゃんと, 見る.
        assertEquals("perfectly; properly; exactly", Gloss.brief(listOf("perfectly", "properly", "exactly", "orderly")))
        assertEquals("to see; to look; to watch", Gloss.brief(listOf("to see", "to look", "to watch", "to view")))
    }

    @Test
    fun `a question keeps a first gloss that only its notes make long`() {
        // #1567's table, as the dictionary has each word's first sense: the question fell back to the
        // sense's shortest gloss, often another word's (来る asked "to arrive", 着く's).
        val questions = mapOf(
            listOf("to come (spatially or temporally)", "to approach", "to arrive") to "to come (spatially or temporally)",
            listOf("to get on (train, plane, bus, ship, etc.)", "to get in", "to board", "to take", "to embark") to
                "to get on (train, plane, bus, ship, etc.)",
            listOf("to fall (of rain, snow, ash, etc.)", "to come down") to "to fall (of rain, snow, ash, etc.)",
            listOf("to wear (from the shoulders down)", "to put on") to "to wear (from the shoulders down)",
            listOf("to go out (e.g. on an excursion or outing)", "to leave", "to depart", "to start", "to set out") to
                "to go out (e.g. on an excursion or outing)",
            listOf("early evening (usu. from 3pm to 6pm)", "dusk") to "early evening (usu. from 3pm to 6pm)",
            listOf("test (of ability, knowledge, etc.)", "exam", "examination", "quiz") to "test (of ability, knowledge, etc.); exam",
            listOf("cat (esp. the domestic cat, Felis catus)", "feline") to "cat (esp. the domestic cat, Felis catus)",
            listOf("illness (usu. excluding minor ailments, e.g. common cold)", "disease", "sickness") to
                "illness (usu. excluding minor ailments, e.g. common cold)",
            listOf("to take off (clothes, shoes, etc.)", "to undress") to "to take off (clothes, shoes, etc.)",
            listOf("I'm off (and will be back later)", "see you later") to "I'm off (and will be back later)",
        )
        for ((glosses, question) in questions) assertEquals(question, Gloss.brief(glosses, keepNotes = true))
    }

    @Test
    fun `a question drops notes that would bury its gloss`() {
        // 幼稚園: the note alone is twice a card's question.
        val kindergarten = listOf("kindergarten (in Japan, non-compulsory education from age 3 until primary school)", "preschool")
        assertEquals("kindergarten; preschool", Gloss.brief(kindergarten, keepNotes = true))
    }

    @Test
    fun `a question still gives way to a short gloss after a description`() {
        val livehouse = listOf("shop, bar, etc. where live jazz, pop, rock, etc. is performed", "live music club")
        assertEquals("live music club", Gloss.brief(livehouse, keepNotes = true))
        // Measured without its notes, a long gloss is still a description.
        val described = listOf("place where people gather to sing together (karaoke)", "karaoke box")
        assertEquals("karaoke box", Gloss.brief(described, keepNotes = true))
    }

    @Test
    fun `a gloss pin names a gloss as the dictionary writes it, or without its notes`() {
        val abiru = listOf("to dash over oneself (e.g. water)", "to take (e.g. shower)", "to bask in (e.g. the sun)")
        assertEquals(1, Gloss.pinned(abiru, "to take (e.g. shower)"))
        assertEquals(1, Gloss.pinned(abiru, "to take"))
        assertEquals(0, Gloss.pinned(abiru, "to dash over oneself (e.g. water)"))
        // Reworded, it's no gloss of the dictionary's.
        assertNull(Gloss.pinned(abiru, "to take (a shower)"))
        assertNull(Gloss.pinned(abiru, "to take a shower"))
    }

    @Test
    fun `a Latin name's note goes, nested brackets and lead-ins too`() {
        assertEquals("watermelon", Gloss.withoutLatin("watermelon (Citrullus lanatus)"))
        assertEquals("cat", Gloss.withoutLatin("cat (esp. the domestic cat, Felis catus)"))
        assertEquals("dog", Gloss.withoutLatin("dog (Canis (lupus) familiaris)"))
        assertEquals("fox", Gloss.withoutLatin("fox (esp. the red fox, Vulpes vulpes)"))
        assertEquals("deer", Gloss.withoutLatin("deer (esp. the sika deer, Cervus nippon)"))
        assertEquals("tanuki", Gloss.withoutLatin("tanuki (Nyctereutes procyonoides)"))
        assertEquals("sea bream", Gloss.withoutLatin("sea bream (esp. Pagrus major)"))
        assertEquals("Japanese apricot", Gloss.withoutLatin("Japanese apricot (Prunus mume)"))
        assertEquals("Chinese cabbage", Gloss.withoutLatin("Chinese cabbage (Brassica rapa var. pekinensis)"))
        assertEquals("kaki seed", Gloss.withoutLatin("kaki (Diospyros kaki) seed"))
        assertEquals("mole", Gloss.withoutLatin("mole (Talpidae spp., esp. the small Japanese mole, Mogera imaizumii)"))
        assertEquals("", Gloss.withoutLatin("(Felis catus)"))
    }

    @Test
    fun `a note keeps its English when only part of it is a Latin name`() {
        // UX's review of #1785: the English is often the only meaning, or what tells a homograph apart.
        val words = mapOf(
            "daikon (variety of large white Oriental radish, Raphanus sativus var. longipinnatus)" to "daikon (variety of large white Oriental radish)", // 大根
            "wakame (species of edible brown seaweed, Undaria pinnatifida)" to "wakame (species of edible brown seaweed)", // 若布
            "hijiki (dark edible seaweed usu. sold in dried black strips; Hizikia fusiformis)" to "hijiki (dark edible seaweed usu. sold in dried black strips)", // ひじき
            "pink (any flower of genus Dianthus, esp. the fringed pink, Dianthus superbus)" to "pink (any flower of genus Dianthus)", // 撫子
            "crane (any bird of the family Gruidae, esp. the red-crowned crane, Grus japonensis)" to "crane (any bird of the family Gruidae)", // 鶴
            "cherry (fruit; esp. of the sweet cherry, Prunus avium)" to "cherry (fruit)", // 桜ん坊
            "tuna (Thunnus spp.; esp. the Pacific bluefin)" to "tuna (esp. the Pacific bluefin)", // 鮪
        )
        for ((gloss, shown) in words) assertEquals(shown, Gloss.withoutLatin(gloss))
    }

    @Test
    fun `notes that name places, peoples and periods stay`() {
        for (gloss in listOf(
            "ruffian palanquin bearer (Edo period)", "living room (Western style)", "hangul (Korean script)",
            "Gunma Prefecture (Kanto area)", "(Heian era) monk-soldiers", "torii (Shinto shrine archway)",
            "chief priest (of a Shinto shrine)", "egg hunt (Easter game)", "AND (Boolean operator)",
            "curry (esp. Japanese curry)", "high quality hemp cloth (Okinawa prefecture)", "to be (of animate objects)",
            "window with an ultra-fine lattice (Kyoto townhouses)", "(not) at all",
        )) assertEquals(gloss, Gloss.withoutLatin(gloss))
    }

    @Test
    fun `a long definition after a plain gloss goes`() {
        assertEquals(listOf("sushi"), Gloss.tidy(listOf("sushi", "range of dishes made with vinegared rice combined with fish, vegetables, egg, etc.")))
        assertEquals(listOf("uchiwa"), Gloss.tidy(listOf("uchiwa", "type of traditional Japanese handheld fan")))
        assertEquals(listOf("rice-sugar"), Gloss.tidy(listOf("rice-sugar", "sugar made from the starch of rice, potatoes, etc.")))
    }

    @Test
    fun `a long definition stays when nothing plain comes before it`() {
        val only = listOf("range of dishes made with vinegared rice combined with fish, vegetables, egg, etc.")
        assertEquals(only, Gloss.tidy(only))
        val first = listOf("type of traditional Japanese handheld fan", "uchiwa")
        assertEquals(first, Gloss.tidy(first))
    }

    @Test
    fun `short lists ending etc and the uses of a counter aren't long definitions`() {
        val toes = listOf("toes", "tips of the toes", "toe of a shoe, sock, etc.")
        assertEquals(toes, Gloss.tidy(toes))
        val counter = listOf("counter for large animals (e.g. head of cattle)", "counter for insects in a collection", "counter for helmets, masks, etc.")
        assertEquals(counter, Gloss.tidy(counter))
        val etc = listOf("et cetera", "etc.", "and the like")
        assertEquals(etc, Gloss.tidy(etc))
    }

    @Test
    fun `a definition stays after a gloss that is only the word's name in romaji`() {
        val shochu = listOf("shochu", "Japanese spirit distilled from sweet potatoes, rice, etc.")
        assertEquals(shochu, Gloss.tidy(shochu, "しょうちゅう"))
        assertEquals(listOf("shochu"), Gloss.tidy(shochu))
        val macrons = listOf("shōchū", "Japanese spirit distilled from sweet potatoes, rice, etc.")
        assertEquals(macrons, Gloss.tidy(macrons, "しょうちゅう"))
        val ramune = listOf("ramune", "type of lemon soda sold in a Codd-neck bottle")
        assertEquals(ramune, Gloss.tidy(ramune, "ラムネ"))
        val sensei = listOf("sensei", "title or form of address for a teacher, master, doctor, lawyer, etc.")
        assertEquals(sensei, Gloss.tidy(sensei, "せんせい"))
        // A one-word name that holds the reading: kemari for まり, kakishibu for しぶ, nigirizushi for にぎり.
        val kemari = listOf("kemari", "type of football played by courtiers in ancient Japan")
        assertEquals(kemari, Gloss.tidy(kemari, "まり"))
        val shibu = listOf("kakishibu", "astringent persimmon juice used as a dye or to treat wood, paper, etc.")
        assertEquals(shibu, Gloss.tidy(shibu, "しぶ"))
        val nigiri = listOf("nigirizushi", "hand-formed sushi with a topping of seafood, etc.")
        assertEquals(nigiri, Gloss.tidy(nigiri, "にぎり"))
        // 飴's rice-sugar is no name of あめ.
        assertEquals(listOf("rice-sugar"), Gloss.tidy(listOf("rice-sugar", "sugar made from the starch of rice, potatoes, etc."), "あめ"))
    }

    @Test
    fun `a verb's meaning and a short list ending etc are second meanings, not definitions`() {
        val desk = listOf("to sit at a desk (to study)", "to be at one's desk", "to set to work on revision, homework, etc.")
        assertEquals(desk, Gloss.tidy(desk))
        val slate = listOf("clean slate", "lack of prior opinion, positions, etc.")
        assertEquals(slate, Gloss.tidy(slate))
        assertEquals(listOf("oh", "ho"), Gloss.tidy(listOf("oh", "ho", "exclamation of surprise, admiration, etc.")))
    }

    @Test
    fun `a sense is never left empty`() {
        assertEquals(listOf("(Felis catus)"), Gloss.tidy(listOf("(Felis catus)")))
        assertEquals(listOf("cat", "feline"), Gloss.tidy(listOf("cat (esp. the domestic cat, Felis catus)", "feline")))
    }

    @Test
    fun `tidy drops a gloss that is only et al`() {
        // ほか's second sense (#1970): "the rest" already says it.
        val hoka = listOf("other", "another (person or thing)", "different", "something else", "someone else", "the rest", "et al.")
        assertEquals(hoka.dropLast(1), Gloss.tidy(hoka))
        // Never leaving a sense empty, nor touching "et al." inside a longer gloss.
        assertEquals(listOf("et al."), Gloss.tidy(listOf("et al.")))
        assertEquals(listOf("Smith et al."), Gloss.tidy(listOf("Smith et al.")))
    }
}
