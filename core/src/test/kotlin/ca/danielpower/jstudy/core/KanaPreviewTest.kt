package ca.danielpower.jstudy.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class KanaPreviewTest {
    private val day = 20_000L
    private val noon = day * 86_400_000L + 12 * 3_600_000L

    private fun word(vararg ruby: Pair<String, String?>, kind: WordKind = WordKind.WORD) =
        ReadingWord(ruby.joinToString("") { it.first }, "", "", kind, null, emptyList(), ruby.map { Ruby(it.first, it.second) })

    private val period = word("。" to null, kind = WordKind.PUNCTUATION)

    // 日本だ。ついに、日本だ！ as the reader splits it.
    private val chapter = listOf(
        listOf(word("日本" to "にほん"), word("だ" to null, kind = WordKind.GRAMMAR), period),
        listOf(word("ついに" to null), word("日本" to "にほん"), word("だ" to null, kind = WordKind.GRAMMAR), period),
    )

    private fun state(progress: Map<String, KanaProgress> = emptyMap()) = KanaState(KanaKnown.NONE, progress)

    private fun started(vararg kana: String) = kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }

    @Test
    fun `a chapter with no kana you haven't practised has no preview`() {
        val all = started("に", "ほ", "ん", "だ", "つ", "い")
        assertEquals(emptyList(), KanaPreview.pick(chapter, state(all).unread))
        assertEquals(emptyList(), KanaPreview.pick(chapter, KanaState(KanaKnown.BOTH, emptyMap()).unread))
    }

    @Test
    fun `it previews the first four in the order the chapter needs them, each in its word`() {
        val picked = KanaPreview.pick(chapter, state().unread)
        assertEquals(listOf("に", "ほ", "ん", "だ"), picked.map { it.kana })
        assertEquals(PreviewKana("に", "日本", "にほん"), picked.first())
        assertEquals("だ", picked.last().word)
        // With some practised, the rest move up.
        assertEquals(listOf("だ", "つ", "い"), KanaPreview.pick(chapter, state(started("に", "ほ", "ん")).unread).map { it.kana })
    }

    @Test
    fun `a kana listed ahead of the text that needs it is shown in the word coming up`() {
        val alex = word("アレックス" to null, kind = WordKind.NAME)
        val picked = KanaPreview.pick(chapter, state().unread, own = listOf("ア", "レ", "だ")) { kana -> alex.takeIf { kana in "アレックス" } }
        // Then the text's own, up to four.
        assertEquals(listOf("ア", "レ", "だ", "に"), picked.map { it.kana })
        assertEquals(PreviewKana("ア", "アレックス", "アレックス"), picked.first())
        // だ is in this chapter, so it's shown here.
        assertEquals("だ", picked[2].word)
        // One practised already is left out.
        assertEquals(listOf("レ", "だ", "に", "ほ"), KanaPreview.pick(chapter, state(started("ア")).unread, own = listOf("ア", "レ", "だ")).map { it.kana })
    }

    @Test
    fun `Arrival ch 2's ア is shown in アレックス, the word it's listed ahead for, not a word of its own text`() {
        // As kana.json has it, and ch 2 (Narita) as the reader splits it: no katakana at all.
        val schedule = StoryKana.parse("""{"arrival/narita": ["ア", "レ", "ク", "ス"], "arrival/tokyo": ["は", "ユ", "キ", "コ"]}""")
        val narita = listOf(listOf(word("来" to "き"), word("た" to null, kind = WordKind.GRAMMAR), period))
        // The chapters after it, nearest first: ビル in ch 4, then アレックス in ch 9 (The house).
        val after = listOf(
            listOf(listOf(word("ビル" to null))),
            listOf(listOf(word("アレックス" to null, kind = WordKind.NAME), word("は" to null, kind = WordKind.GRAMMAR))),
        )
        val known = state(started("き", "た"))
        val picked = KanaPreview.pick(narita, known.unread, schedule["arrival/narita"]) { kana -> after.firstNotNullOfOrNull { KanaPreview.wordWith(kana, it) } }
        assertEquals(listOf("ア", "レ", "ク", "ス"), picked.map { it.kana })
        assertEquals(PreviewKana("ア", "アレックス", "アレックス"), picked.first())
        assertEquals(setOf("アレックス"), picked.map { it.word }.toSet())
        assertEquals("in アレックス (arekkusu)", KanaCourse.exampleLine("ア", picked.first().word, picked.first().reading, ""))
    }

    @Test
    fun `a kana missed in its preview stays new, in romaji, and comes back in the next preview`() {
        val before = state()
        val picked = KanaPreview.pick(chapter, before.unread)
        val session = KanaSession(before, day, noon, picked.mapNotNull { KanaCourse.unit(it.kana) }, random = Random(1), preview = true)
        val asked = ArrayList<String>()
        while (true) {
            val q = session.next() ?: break
            asked += q.unit.text
            // に missed, the rest right.
            session.answer(q, if (q.unit.text == "に") q.options.first { it != q.answer } else q.answer, 1000, noon)
        }
        // Asked once each: a miss isn't asked again until it's right.
        assertEquals(listOf("に", "ほ", "ん", "だ"), asked)
        val after = state(session.practised.associateWith { session.progress(it) })
        assertEquals(KanaStage.NEW, after.stage("に"))
        assertEquals(KanaStage.LEARNING, after.stage("ほ"))
        assertNotNull(romajiPieces(word("に" to null), after.unread))
        assertNull(romajiPieces(word("ほ" to null), after.unread))
        assertEquals("に", KanaPreview.pick(chapter, after.unread).first().kana)
    }

    @Test
    fun `kana skipped earlier come in four at a time, nearest first, over the next chapters`() {
        val order = listOf("a/1", "a/2", "a/3", "a/4", "a/5")
        val schedule = mapOf("a/1" to listOf("だ"), "a/2" to listOf("ア", "レ", "ク", "ス"), "a/3" to listOf("が", "っ"), "a/4" to listOf("れ"), "a/5" to listOf("は"))
        // Through the prologue's first sets only, then nothing: chapter 4 shows its own, then chapter 3's, then chapter 2's last.
        val prologue = KanaCourse.sets.take(3).flatMap { it.kana }.toTypedArray()
        var progress = started(*prologue)
        val shown = ArrayList<List<String>>()
        for (id in order.drop(3)) {
            val picked = KanaPreview.pick(chapter, state(progress).unread, schedule[id], KanaPreview.before(id, order, schedule))
            shown += picked.map { it.kana }
            progress = progress + started(*picked.map { it.kana }.toTypedArray())
        }
        assertEquals(listOf("れ", "が", "っ", "ア"), shown[0])
        assertEquals(listOf("は", "レ", "ク", "ス"), shown[1])
        // The rest of what was skipped (だ, then the prologue's t and n rows) still waits for the chapters after.
        val next = KanaPreview.pick(chapter, state(progress).unread, emptyList(), KanaPreview.before("a/5", order, schedule))
        assertEquals(listOf("だ", "な", "に", "ぬ"), next.map { it.kana })
    }

    @Test
    fun `the schedule is chapter id to its kana, and without one nothing counts as earlier`() {
        assertEquals(mapOf("arrival/narita" to listOf("ア", "レ")), StoryKana.parse("""{"arrival/narita": ["ア", "レ"]}"""))
        assertEquals(emptyList(), KanaPreview.before("a/2", listOf("a/1", "a/2"), null))
        assertEquals(listOf(listOf("だ")) + KanaCourse.sets.take(5).reversed().map { it.kana }, KanaPreview.before("a/2", listOf("a/1", "a/2"), mapOf("a/1" to listOf("だ"))))
    }

    @Test
    fun `a previewed kana counts as started, so its romaji goes and the course doesn't teach it again`() {
        val before = state()
        val picked = KanaPreview.pick(chapter, before.unread).take(1)
        val session = KanaSession(before, day, noon, picked.mapNotNull { KanaCourse.unit(it.kana) }, random = Random(1), preview = true)
        var asked = 0
        while (true) {
            val q = session.next() ?: break
            session.answer(q, q.answer, 1000, noon)
            asked++
        }
        // One quick check, and no checks of kana met before.
        assertEquals(1, asked)
        val after = state(session.practised.associateWith { session.progress(it) })
        assertEquals(KanaStage.LEARNING, after.stage("に"))
        assertNotNull(romajiPieces(word("に" to null), before.unread))
        assertNull(romajiPieces(word("に" to null), after.unread))
        assertEquals(listOf("あ", "い", "う", "え", "お"), after.nextSet())
        // At the n row, the course brings in the rest of it, not に again.
        val rows = KanaCourse.sets.take(4).flatMap { it.kana }.toTypedArray()
        assertEquals(listOf("な", "ぬ", "ね", "の"), state(after.progress + started(*rows)).nextSet())
    }
}
