package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaSession
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer

/**
 * Every word a kana card can show, drawn in the app's fonts with [tightKana]'s spacing, keeps its kana evenly
 * spaced (#2071): チケット was drawn チケッ ト, ッ against ケ and ト a wide gap off. Glyph boxes come from the
 * bundled fonts; spacing is placed as Android places it, half of a character's letter spacing before it and
 * half after (measured on an emulator: ッ sat 0.7 em after カ when カ had −0.6 em).
 */
class KanaSpacingTest {
    private val fonts = listOf("zen_kaku_gothic_new_regular", "zen_kaku_gothic_new_bold", "zen_maru_gothic_regular", "zen_old_mincho_regular")
        .associateWith { Metrics(File("src/main/res/font/$it.ttf").readBytes()) }

    private val words: List<String> =
        (KanaCourse.units.map { it.text } + KanaSession.MARK_WORDS.values.flatten().map { it.first }).distinct()

    /**
     * A character as laid out: its ink, and the box it keeps clear around it, its own full width for a full-size
     * kana, and for a small kana its cell, the width it's given once its letter spacing is taken off.
     */
    private class Glyph(val boxLeft: Double, val boxRight: Double, val inkLeft: Double, val inkRight: Double)

    /** Each character of [word] in [font], laid out at 1000 units an em with [tightKana]'s letter spacing. */
    private fun layout(word: String, font: Metrics): List<Glyph> {
        val spacing = tightKana(word).spanStyles.flatMap { s -> (s.start until s.end).map { it to s.item.letterSpacing.value * EM } }.toMap()
        var cell = 0.0
        return word.mapIndexed { i, c ->
            val (advance, inkLeft, inkRight) = font.of(c)
            val s = spacing[i] ?: 0.0
            val origin = cell + s / 2
            val glyph = if (c in SMALL_KANA) Glyph(cell, cell + advance + s, origin + inkLeft, origin + inkRight)
            else Glyph(origin, origin + advance, origin + inkLeft, origin + inkRight)
            cell += advance + s
            glyph
        }
    }

    /** A TrueType font's advance and ink edges for a character, in thousandths of an em, read from its tables. */
    private class Metrics(bytes: ByteArray) {
        private val b = ByteBuffer.wrap(bytes)
        private val tables = (0 until u16(4)).associate { i -> String(bytes, 12 + 16 * i, 4) to b.getInt(12 + 16 * i + 8) }
        private val head = tables.getValue("head")
        private val scale = EM / u16(head + 18)
        private val longLoca = b.getShort(head + 50).toInt() == 1
        private val metrics = u16(tables.getValue("hhea") + 34)

        fun of(c: Char): Triple<Double, Double, Double> {
            val glyph = glyphOf(c)
            val advance = u16(tables.getValue("hmtx") + 4 * minOf(glyph, metrics - 1))
            val loca = tables.getValue("loca")
            val offset = if (longLoca) b.getInt(loca + 4 * glyph) else u16(loca + 2 * glyph) * 2
            val at = tables.getValue("glyf") + offset
            return Triple(advance * scale, b.getShort(at + 2) * scale, b.getShort(at + 6) * scale)
        }

        // cmap format 4 (Windows, Unicode BMP), which covers every kana.
        private fun glyphOf(c: Char): Int {
            val cmap = tables.getValue("cmap")
            val sub = (0 until u16(cmap + 2)).map { cmap + 4 + 8 * it }
                .first { u16(it) == 3 && u16(it + 2) == 1 }.let { cmap + b.getInt(it + 4) }
            val segments = u16(sub + 6) / 2
            val ends = sub + 14
            val starts = ends + 2 * segments + 2
            val deltas = starts + 2 * segments
            val ranges = deltas + 2 * segments
            val code = c.code
            val i = (0 until segments).first { u16(ends + 2 * it) >= code }
            check(u16(starts + 2 * i) <= code) { "$c isn't in the font" }
            val range = u16(ranges + 2 * i)
            val glyph = if (range == 0) code else u16(ranges + 2 * i + range + 2 * (code - u16(starts + 2 * i))).also { check(it != 0) }
            return (glyph + u16(deltas + 2 * i)) and 0xffff
        }

        private fun u16(at: Int) = b.getShort(at).toInt() and 0xffff
    }

    @Test
    fun `the words cover both scripts, small kana and the long mark`() {
        for (c in "っッゃャゅュょョァーアあ") assertTrue("$c", words.any { c in it })
        assertTrue(words.contains("チケット"))
    }

    @Test
    fun `no kana in a word overlaps the one before it`() {
        val overlaps = fonts.flatMap { (name, font) ->
            words.flatMap { word ->
                layout(word, font).zipWithNext().mapIndexedNotNull { i, (a, b) ->
                    "$name $word ${word[i]}${word[i + 1]}".takeIf { b.inkLeft < a.inkRight }
                }
            }
        }
        assertTrue("Overlapping: $overlaps", overlaps.isEmpty())
    }

    @Test
    fun `a small kana sits evenly between the kana around it`() {
        val uneven = fonts.flatMap { (name, font) ->
            words.flatMap { word ->
                val glyphs = layout(word, font)
                word.indices.filter { word[it] in SMALL_KANA && it > 0 }.mapNotNull { i ->
                    val small = glyphs[i]
                    // From the kana before's box to the small kana's ink, and from its ink to the next kana's box.
                    val left = small.inkLeft - glyphs[i - 1].boxRight
                    val right = glyphs.getOrNull(i + 1)?.let { it.boxLeft - small.inkRight }
                    val margins = listOfNotNull(left, right)
                    val ok = margins.all { it in MIN_MARGIN..MAX_MARGIN } && (right == null || kotlin.math.abs(left - right) <= MAX_DIFFERENCE)
                    "$name $word at ${word[i]}: ${margins.map { it.toInt() }}".takeIf { !ok }
                }
            }
        }
        assertTrue("Uneven, in thousandths of an em: $uneven", uneven.isEmpty())
    }

    private companion object {
        const val EM = 1000.0
        const val SMALL_KANA = "ぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮ"

        // A full-size kana keeps about a tenth of an em of its box clear on each side; a small one should too.
        const val MIN_MARGIN = 0.0
        const val MAX_MARGIN = 180.0
        const val MAX_DIFFERENCE = 60.0
    }
}
