package ca.danielpower.jstudy.core

import java.net.URLEncoder

/** The word open in the reader's pane when a problem is reported. */
data class FeedbackWord(
    /** As the text writes it (食べた). */
    val surface: String,
    /** Its dictionary form, when it differs (食べる). */
    val form: String? = null,
    val reading: String? = null,
    /** The sense the pane leads with. */
    val sense: String? = null,
    /** The JMdict id, for a word with an entry. */
    val id: Long? = null,
)

/**
 * Where the learner was when they tapped "Report a problem" (#2098): what [Feedback] puts in the issue. Each screen fills
 * what it has; the rest stays null and is left out.
 */
data class FeedbackContext(
    /** The screen's name, as the report heads it: "Reader", "Lesson", "Review card", "Home". */
    val screen: String,
    val version: String = "",
    val commit: String = "",
    val story: String? = null,
    val chapter: Int? = null,
    val chapterTitle: String? = null,
    /** The chapter's path id (arrival/narita), which stays put when chapters are added before it. */
    val chapterId: String? = null,
    /** The page showing, from 1, of [pages]. */
    val page: Int? = null,
    val pages: Int? = null,
    /** The paragraph, from 1, the report is about: the open word's, else the page's first. */
    val line: Int? = null,
    val speaker: String? = null,
    val lineText: String? = null,
    val word: FeedbackWord? = null,
    /** The grammar lesson showing: its pattern and English, and its id. */
    val lesson: String? = null,
    /** For a lesson opened before a chapter, that chapter: its lead line is the lesson's first line. */
    val leadsInto: String? = null,
    /** The parts of a lesson in view, top to bottom, as it has no page numbers. */
    val onScreen: List<String> = emptyList(),
    /** The review card showing: its word and which way it asks. */
    val card: String? = null,
    /** The learner's study day: "Study day 12 (2026-12-13)". */
    val day: String? = null,
    /** Which kana setup said they read: "Both", "Hiragana only", "Neither". */
    val kana: String? = null,
)

/**
 * A report of a problem, as a prefilled GitHub new-issue page (#2098): the app holds no token and makes no call, the
 * browser does the rest. Where the learner was goes in the plain `body` ([body]), which every way of opening a new issue
 * keeps: the first reports from a phone lost an issue form's fields and kept only the title (#2130). The template
 * (`.github/ISSUE_TEMPLATE/report.md`) is there for its `feedback` label, which GitHub adds for anyone, where a
 * `labels` parameter answers 404 to someone who can't label; `body` takes the place of its text.
 */
object Feedback {
    const val NEW_ISSUE = "https://github.com/DanielPower/JiwaJiwa/issues/new"
    const val TEMPLATE = "report.md"
    const val BODY = "body"

    /** Safely under what GitHub and browsers take (GitHub answers 414 past its limit, which it doesn't publish). */
    const val MAX_URL = 8000

    /** The line text and sense are cut to these first when the URL is too long, then left out. */
    private const val LINE_SHORT = 120
    private const val SENSE_SHORT = 60

    /** "Feedback: Arrival ch. 2", or the screen: "Feedback: Home". */
    fun title(c: FeedbackContext): String = when {
        c.story != null && c.chapter != null -> "Feedback: ${c.story} ch. ${c.chapter}"
        c.story != null -> "Feedback: ${c.story}"
        c.lesson != null -> "Feedback: ${c.screen} ${c.lesson.substringBefore(" (")}"
        c.card != null -> "Feedback: ${c.screen} ${c.card.substringBefore(" 【")}"
        else -> "Feedback: ${c.screen}"
    }

    /** The issue's text: room to say what's wrong, then [context] as a code block. */
    fun body(c: FeedbackContext): String = "### What's wrong?\n\n\n\n### Where you were\n\n```text\n${context(c)}\n```"

    /** Where the learner was: a line a fact, only the ones the screen has. */
    fun context(c: FeedbackContext): String = buildList {
        add("App: ${listOf(c.version, c.commit).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "unknown" }}")
        add("Screen: ${c.screen}")
        if (c.story != null) add("Story: ${c.story}")
        if (c.chapter != null || c.chapterTitle != null || c.chapterId != null) {
            val parts = listOfNotNull(c.chapter?.let { "ch. $it" }, c.chapterTitle, c.chapterId?.let { "($it)" })
            add("Chapter: ${parts.joinToString(" ")}")
        }
        if (c.page != null) add("Page: ${c.page}" + (c.pages?.let { " of $it" } ?: ""))
        if (c.line != null || c.lineText != null) {
            val text = listOfNotNull(c.speaker?.let { "$it|" }, c.lineText).joinToString("")
            add("Line: " + listOfNotNull(c.line?.toString(), text.ifEmpty { null }).joinToString(" · "))
        }
        c.word?.let { w ->
            val head = listOfNotNull(w.surface, w.form?.takeIf { it != w.surface }?.let { "($it)" }, w.reading?.let { "【$it】" }).joinToString(" ")
            add("Word: " + listOfNotNull(head, w.sense, w.id?.let { "JMdict $it" }).joinToString(" · "))
        }
        if (c.lesson != null) add("Lesson: ${c.lesson}")
        if (c.leadsInto != null) add("Leads into: ${c.leadsInto}")
        if (c.onScreen.isNotEmpty()) add("On screen: ${c.onScreen.joinToString(" · ")}")
        if (c.card != null) add("Card: ${c.card}")
        if (c.day != null) add("Day: ${c.day}")
        if (c.kana != null) add("Kana read at setup: ${c.kana}")
    }.joinToString("\n")

    /**
     * The new-issue page, kept under [MAX_URL]: too long, the line text and the word's sense are cut, then left out;
     * the location (screen, story, chapter, page, line number) is never cut.
     */
    fun url(c: FeedbackContext): String {
        val tries = sequenceOf(
            c,
            c.copy(lineText = c.lineText?.let { cut(it, LINE_SHORT) }, word = c.word?.let { it.copy(sense = it.sense?.let { s -> cut(s, SENSE_SHORT) }) }),
            c.copy(lineText = null, word = c.word?.copy(sense = null)),
            // A lesson's parts by name alone, without the text quoted from each.
            c.copy(lineText = null, word = c.word?.copy(sense = null), onScreen = c.onScreen.map { it.substringBefore(" “") }),
        )
        return tries.map(::urlOf).firstOrNull { it.length <= MAX_URL } ?: urlOf(c.copy(lineText = null, word = c.word?.copy(sense = null), onScreen = emptyList()))
    }

    private fun urlOf(c: FeedbackContext): String =
        "$NEW_ISSUE?template=$TEMPLATE&title=${encode(title(c))}&$BODY=${encode(body(c))}"

    private fun cut(text: String, max: Int): String = if (text.length <= max) text else text.take(max - 1) + "…"

    /** Percent-encoded as UTF-8, spaces as %20 rather than a form's +, which not every reader of a query takes for a space. */
    fun encode(text: String): String = URLEncoder.encode(text, Charsets.UTF_8.name()).replace("+", "%20")
}
