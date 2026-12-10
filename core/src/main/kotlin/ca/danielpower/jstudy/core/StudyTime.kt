package ca.danielpower.jstudy.core

/**
 * The day's time as you really spend it (#1694): the reader times each page while it's on screen and the app is in
 * front, and an answer's time is the gap since the one before it, each capped so an open, idle screen doesn't count.
 * The fixed rates ([SittingPace.DEFAULT], [SittingPace.READ_SECONDS_PER_WORD]) are only for what wasn't timed: a
 * chapter read before this came in, or a first answer with nothing before it. Both testers' days stopped far from a
 * real 20 minutes, in opposite directions: a fast reader at 13 to 15, a from-zero one at 25 to 32 (JWJ Orchestrator).
 */
object StudyTime {
    /** A page's cap: [PAGE_BASE_MILLIS] and [PAGE_MILLIS_PER_CHAR] a character, kept within a floor and a ceiling. */
    const val PAGE_BASE_MILLIS = 20_000L

    /**
     * Three seconds a character: over twice a beginner's 1.2 s with romaji and lookups (JWJ Student), so a slow reader
     * or one listening with TalkBack keeps their time, and an idle page counts no more than a slow read of it.
     */
    const val PAGE_MILLIS_PER_CHAR = 3_000L

    /** However short a page (a chapter's last line), half a minute may be spent on it, its lookups included. */
    const val PAGE_FLOOR_MILLIS = 30_000L

    /** However long a page, six minutes at most: a reader left open counts that, not the hour it was left. */
    const val PAGE_CEILING_MILLIS = 360_000L

    /** A grammar lesson is one page of English and examples: five minutes at most. */
    const val LESSON_CAP_MILLIS = 300_000L

    /**
     * A card answer's cap, the gap a sitting counts as a break ([SittingPace.BREAK_MILLIS]): over it, the answer counts
     * your mean answer's time instead, as it did take some.
     */
    const val CARD_CAP_MILLIS = SittingPace.BREAK_MILLIS

    /** A kana question is quicker: half a minute at most, over which it counts your mean question's time. */
    const val KANA_CAP_MILLIS = 30_000L

    /** The most a visit to a page of [chars] characters counts; a lesson's ([chars] null) is [LESSON_CAP_MILLIS]. */
    fun pageCap(chars: Int?): Long =
        if (chars == null) LESSON_CAP_MILLIS
        else (PAGE_BASE_MILLIS + chars * PAGE_MILLIS_PER_CHAR).coerceIn(PAGE_FLOOR_MILLIS, PAGE_CEILING_MILLIS)

    /** A visit of [millis] to a page of [chars] characters, as it counts: never under 0 (a clock set back) nor over its cap. */
    fun page(millis: Long, chars: Int?): Long = millis.coerceIn(0, pageCap(chars))

    /**
     * Seconds the answers at times [at] took, in order: each the gap since the one before when it's within [cap], else
     * [mean] seconds, as is the first, with nothing before it, and each one [skip] marks (a new kana's first, whose gap
     * holds its set's pages, counted apart). A clock set back gives a gap under 0, which counts [mean] too.
     */
    fun answers(at: List<Long>, cap: Long, mean: Double, skip: List<Boolean> = List(at.size) { false }): Double =
        at.indices.sumOf { i ->
            val gap = if (i == 0 || skip[i]) null else at[i] - at[i - 1]
            if (gap != null && gap in 1..cap) gap / 1000.0 else mean
        }
}

/**
 * Times the reader's pages (#1694), a visit at a time: [show] when a page settles, [pause] when the app goes behind
 * another or the screen turns off, [resume] when it's back, and [close] when the reader is left. Each returns the visit
 * it ended, capped ([StudyTime.page]), to save straight away, so the app being stopped in the background loses
 * nothing, and its process ending mid-page loses at most that page. Times are the app's clock: a clock changed while
 * reading makes one visit 0 or its cap, no more. Pages settle on the main thread and lessons open off it, so each
 * call holds the timer.
 */
class PageTimer {
    private var open: Open? = null
    private var paused: Open? = null

    private data class Open(val page: TimedPage, val since: Long)

    /**
     * [page] settled at [now]. The page already open, laid out again (a new text size, the phone turned), carries on;
     * another ends its visit. A page not to time (the finish stamp's, [TimedPage.timed] false) ends it and times nothing.
     */
    @Synchronized
    fun show(page: TimedPage, now: Long): PageTime? {
        val was = open
        paused = null
        if (was != null && was.page.key == page.key) {
            open = was.copy(page = page)
            return null
        }
        open = if (page.timed) Open(page, now) else null
        return was?.let { end(it, now) }
    }

    /** The app went into the background, or the screen off: the visit ends there, and [resume] starts another. */
    @Synchronized
    fun pause(now: Long): PageTime? {
        val was = open ?: return null
        open = null
        paused = was
        return end(was, now)
    }

    /** Back in front: the page paused on is timed again from [now]. */
    @Synchronized
    fun resume(now: Long) {
        val was = paused ?: return
        paused = null
        if (open == null) open = Open(was.page, now)
    }

    /** The reader was left, for an end page, Home or a word's page: nothing is timed until a page shows again. */
    @Synchronized
    fun close(now: Long): PageTime? {
        val was = open
        open = null
        paused = null
        return was?.let { end(it, now) }
    }

    private fun end(o: Open, now: Long) = PageTime(o.page.chapter, o.page.chars, StudyTime.page(now - o.since, o.page.chars))
}

/**
 * A page the reader shows: [key] tells it from every other page of every chapter, [chapter] is its path id (null for a
 * lesson, which no chapter's estimate needs), [chars] its Japanese characters, null for a lesson, which is capped as one.
 */
data class TimedPage(val key: String, val chapter: String?, val chars: Int?, val timed: Boolean = true)

/** A visit to a page, as it counts: [millis] capped ([StudyTime.page]). */
data class PageTime(val chapter: String?, val chars: Int?, val millis: Long)

/**
 * Today's reading as the reader timed it (#1694): [millis] on [day], and the [chapters] that had any of it, so a chapter
 * finished today without (read before this came in) is estimated instead ([SittingPace.spentToday]). Kept as one value.
 */
data class ReadToday(val day: Long, val millis: Long = 0, val chapters: Set<String> = emptySet()) {
    /** [page] added, on [today]: a new day starts again from nothing. */
    fun plus(page: PageTime, today: Long): ReadToday {
        val base = if (day == today) this else ReadToday(today)
        return base.copy(millis = base.millis + page.millis, chapters = base.chapters + listOfNotNull(page.chapter))
    }

    /** What's timed on [today]: nothing when it was another day. */
    fun on(today: Long): ReadToday = if (day == today) this else ReadToday(today)

    fun format(): String = "$day;$millis;" + chapters.joinToString(",")

    companion object {
        fun parse(s: String?): ReadToday? {
            val parts = s?.split(';') ?: return null
            if (parts.size != 3) return null
            val day = parts[0].toLongOrNull() ?: return null
            val millis = parts[1].toLongOrNull() ?: return null
            return ReadToday(day, millis, parts[2].split(',').filter { it.isNotEmpty() }.toSet())
        }
    }
}

/**
 * How fast you read (#1694): the median seconds a character over your last [KEEP] timed pages of at least [MIN_CHARS]
 * characters, so a page flicked past or one left open while you made tea doesn't move it. It times a chapter finished
 * without the reader's timing; before [MIN_PAGES] such pages there's none, and [SittingPace.READ_SECONDS_PER_WORD] does.
 */
data class ReadingPace(val pages: List<Pair<Int, Long>> = emptyList()) {
    /** Seconds a character, once there are [MIN_PAGES] pages to tell. */
    val secondsPerChar: Double? get() {
        if (pages.size < MIN_PAGES) return null
        val rates = pages.map { (chars, millis) -> millis / 1000.0 / chars }.sorted()
        val mid = rates.size / 2
        return if (rates.size % 2 == 1) rates[mid] else (rates[mid - 1] + rates[mid]) / 2
    }

    /** [page] kept when it's a chapter's and long enough to tell, the oldest let go past [KEEP]. */
    fun plus(page: PageTime): ReadingPace {
        val chars = page.chars ?: return this
        if (page.chapter == null || chars < MIN_CHARS || page.millis <= 0) return this
        return ReadingPace((pages + (chars to page.millis)).takeLast(KEEP))
    }

    fun format(): String = pages.joinToString(",") { (c, m) -> "$c:$m" }

    companion object {
        const val KEEP = 30
        const val MIN_CHARS = 40
        const val MIN_PAGES = 5

        fun parse(s: String?): ReadingPace = ReadingPace(
            s.orEmpty().split(',').mapNotNull { p ->
                val (c, m) = p.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val chars = c.toIntOrNull() ?: return@mapNotNull null
                val millis = m.toLongOrNull() ?: return@mapNotNull null
                chars to millis
            },
        )
    }
}
