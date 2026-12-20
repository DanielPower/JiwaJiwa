package ca.danielpower.jstudy.data

import java.io.File
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The saved keys are in learners' databases and backups, so a renamed one loses what it held.
 * Each is written out here as a literal, so changing one fails this test and has to be meant (#664).
 */
class SavedKeysTest {
    private val expected = mapOf(
        "DAILY_NEW" to "daily_new",
        "DAY_MINUTES" to "day_minutes",
        "REVIEW_CAP" to "review_cap",
        "ROLLOVER_HOUR" to "rollover_hour",
        "AHEAD_DAY" to "ahead_day",
        "AHEAD_EXTRA" to "ahead_extra",
        "AHEAD_AT" to "ahead_at",
        "PAST_LIMIT_DAY" to "past_limit_day",
        "CREDIT_LOWERED_DAY" to "credit_lowered_day",
        "CREDIT_NOTE_DAY" to "credit_note_day",
        "REVIEW_BUDGET" to "review_budget",
        "READ_LEVEL" to "read_level",
        "LEVEL_WORDS" to "level_words",
        "LEVEL_TOPICS" to "level_topics",
        "LEVEL_FILL" to "level_fill",
        "LEVEL_SPREAD" to "level_spread",
        "SETUP_DONE" to "setup_done",
        "FIRST_KNOWN" to "first_known",
        "STORY_TEXT_SIZE" to "story_text_size",
        "STORY_FONT" to "story_font",
        "STORY_VERTICAL" to "story_vertical",
        "SPEECH_RATE" to "speech_rate",
        "READER_PLACE" to "reader_place",
        "READER_LAYOUT" to "reader_layout",
        "WORD_TAPPED" to "word_tapped",
        "PRODUCTION_INTRO" to "production_intro",
        "KANA_NOTES" to "kana_notes",
        "EARLIER_READS" to "earlier_reads",
        "VERTICAL_SEEN" to "vertical_seen",
        "VERTICAL_OPEN" to "vertical_open",
        "TILDE_NOTE" to "tilde_note",
        "GRAMMAR_SEEN" to "grammar_seen",
        "GRAMMAR_DAYS" to "grammar_days",
        "GRAMMAR_FIRST" to "grammar_first",
        "GRAMMAR_READS" to "grammar_reads",
        "CHAPTERS_LISTED" to "chapters_listed",
        "CHAPTERS_PASSED" to "chapters_passed",
        "CHAPTERS_PASSED_OVER" to "chapters_passed_over",
        "BRANCH_MENTION" to "branch_mention",
        "GENRES_LIKED" to "genres_liked",
        "LIBRARY_OPENED" to "library_opened",
        "LIBRARY_INTRO" to "library_intro",
        "FOUNDATION_DONE" to "foundation_done",
        "FOUNDATION_DONE_DAY" to "foundation_done_day",
        "STOP_DAY" to "stop_day",
        "KEEP_REVIEWING_DAY" to "keep_reviewing_day",
        "READ_TODAY" to "read_today",
        "READ_PACE" to "read_pace",
        "LIBRARY_NOTE" to "library_note",
        "KANA_KNOWN" to "kana_known",
        "KANA_SET_DAY" to "kana_set_day",
        "KANA_CLEAR_DAY" to "kana_clear_day",
        "HIRAGANA_CLEAR_DAY" to "hiragana_clear_day",
        "KANA_LESSONS" to "kana_lessons",
        "KANA_LAPSE" to "kana_lapse",
        "KANA_BACK_NEW" to "kana_back_new",
        "REMINDER_ENABLED" to "reminder_enabled",
        "REMINDER_MINUTE" to "reminder_minute",
        "BACKFILL_READINGS" to "backfill_readings",
        "BACKFILL_SPELLINGS" to "backfill_spellings",
        "ENTRY_MOVES" to "entry_moves",
        "RETIRED_RETENTION" to "retention",
        "RETIRED_NEW_PER_DAY" to "new_per_day",
        "RETIRED_PRODUCTION_AT" to "production_at",
        "RETIRED_SPEECH_NARRATOR" to "speech_narrator",
        "RETIRED_NEW_KANA_PER_DAY" to "new_kana_per_day",
        "RETIRED_START_LEVEL" to "start_level",
        "RETIRED_REVIEW_NUDGE" to "review_nudge",
        "RETIRED_DAYS_AHEAD" to "days_ahead",
    )

    private val actual: Map<String, String> = SavedKeys::class.java.declaredFields
        .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java }
        .associate { it.isAccessible = true; it.name to it.get(null) as String }

    @Test
    fun `every saved key keeps the string it always had`() {
        assertEquals(expected, actual)
    }

    @Test
    fun `no two saved keys share a string`() {
        val values = actual.values.toList()
        assertEquals("duplicates: ${values.groupBy { it }.filter { it.value.size > 1 }.keys}", values.size, values.toSet().size)
    }

    // A source check: a key typed at a call site could be misspelt, or forgotten when keys move.
    @Test
    fun `no saved key is a string literal at a call site`() {
        val root = listOf("src/main/kotlin", "app/src/main/kotlin").map(::File).first { it.isDirectory }
        val calls = Regex("""\b(getValue|deleteValue|setValues|setValuesIfFree)\(""")
        val literalKey = Regex(""""[^"\n]*"\s*to\b""")
        val sqlKey = Regex("""key\s*(=|IN\s*\()\s*'[A-Za-z]""")
        val found = buildList {
            for (file in root.walkTopDown().filter { it.extension == "kt" && it.name != "SavedKeys.kt" }) {
                val text = file.readText()
                for (call in calls.findAll(text)) {
                    val start = call.range.last + 1
                    var depth = 1
                    var i = start
                    while (i < text.length && depth > 0) {
                        when (text[i]) { '(' -> depth++; ')' -> depth-- }
                        i++
                    }
                    val args = text.substring(start, i)
                    // A map's getValue("x") is not a saved key, but nothing in the app passes it a literal today.
                    if (literalKey.containsMatchIn(args) || args.trimStart().startsWith("\"")) {
                        add("${file.name}: ${call.value}${args.take(60)}")
                    }
                }
                text.lines().forEachIndexed { n, line ->
                    if (sqlKey.containsMatchIn(line) && "kv" in line) add("${file.name}:${n + 1}: ${line.trim()}")
                }
            }
        }
        assertTrue("Use SavedKeys for these:\n${found.joinToString("\n")}", found.isEmpty())
    }
}
