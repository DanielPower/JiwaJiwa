package ca.danielpower.jstudy.data

/**
 * Every key the app keeps in the progress database's key-value table (`ProgressStore.getValue`,
 * `setValues`, `deleteValue`). The strings are what learners' databases and backups already hold,
 * so a value here never changes; `SavedKeysTest` pins each one. A new key is added here, not as a
 * literal at its call site.
 */
internal object SavedKeys {
    // Study settings and "Study more".
    const val DAILY_NEW = "daily_new"
    /** "About how long a day", in minutes (#1655). */
    const val DAY_MINUTES = "day_minutes"
    const val REVIEW_CAP = "review_cap"
    const val ROLLOVER_HOUR = "rollover_hour"
    const val AHEAD_DAY = "ahead_day"
    const val AHEAD_EXTRA = "ahead_extra"
    /** When Study more was last tapped (`StudyAhead.at`, #1730). */
    const val AHEAD_AT = "ahead_at"
    /** The study day Keep reviewing past today's limit was chosen on (`StudyAhead.pastLimitDay`, #1896). */
    const val PAST_LIMIT_DAY = "past_limit_day"

    /** The study day reading's credits last lowered the reviews past today's limit, and the day the line saying so was shown (#1951). */
    const val CREDIT_LOWERED_DAY = "credit_lowered_day"
    const val CREDIT_NOTE_DAY = "credit_note_day"

    /** "day:room": what the day's review budget left for the level fill when the day began (`Repository.budgetRoom`). */
    const val REVIEW_BUDGET = "review_budget"

    // Reading level and its fill.
    const val READ_LEVEL = "read_level"
    /** The words the last level fill covered, so a later one fills only words new to the lists. */
    const val LEVEL_WORDS = "level_words"
    /** The grammar topics a level fill has covered, so a later one meets only topics new to the stories. */
    const val LEVEL_TOPICS = "level_topics"
    /** When [LEVEL_WORDS] was last checked against the lists (`Repository.fillKey`). */
    const val LEVEL_FILL = "level_fill"
    const val LEVEL_SPREAD = "level_spread"

    const val SETUP_DONE = "setup_done"

    /** Set once the review done screen has said your first words are known, or they're no longer news (#1433). */
    const val FIRST_KNOWN = "first_known"

    // Reader.
    const val STORY_TEXT_SIZE = "story_text_size"
    const val STORY_FONT = "story_font"
    const val STORY_VERTICAL = "story_vertical"
    const val SPEECH_RATE = "speech_rate"
    const val READER_PLACE = "reader_place"
    const val READER_LAYOUT = "reader_layout"
    /** Set once you've tapped a word in a story yourself. */
    const val WORD_TAPPED = "word_tapped"
    /** Set once an English → Japanese card has been shown with its one-line explanation (#1329). */
    const val PRODUCTION_INTRO = "production_intro"
    /** The kana notes shown, each with the chapter it's shown in. */
    const val KANA_NOTES = "kana_notes"
    const val VERTICAL_SEEN = "vertical_seen"
    /** Set once vertical text has opened (#2194): past the N5 stories or at a level past N5. It stays, whatever comes after. */
    const val VERTICAL_OPEN = "vertical_open"
    const val TILDE_NOTE = "tilde_note"

    // Grammar.
    const val GRAMMAR_SEEN = "grammar_seen"
    const val GRAMMAR_DAYS = "grammar_days"
    /** Where you met each grammar topic: the chapter its lesson came before. */
    const val GRAMMAR_FIRST = "grammar_first"
    /** How many chapters you've finished using 時 (とき) or 中 (ちゅう) in each grammar point since its lesson (#1240). */
    const val GRAMMAR_READS = "grammar_reads"

    // The path, Home and the library.
    /** The chapters, by path id, that aren't new to you: every one not behind you, and those pointed out (`AddedChapters`). */
    const val CHAPTERS_LISTED = "chapters_listed"
    /** The chapters, by path id, pointed out as added behind you: they stay `ChapterEntry.addedBehind` once [CHAPTERS_LISTED] has them. */
    const val CHAPTERS_PASSED = "chapters_passed"
    /**
     * The chapters, by path id, once counted done because Home passed their story over (#1294): they stay
     * `ChapterEntry.keptDone`, so a library story they opened never locks again.
     */
    const val CHAPTERS_PASSED_OVER = "chapters_passed_over"
    /** The branch story Home last named, its day, and those it won't name again (`BranchMention.Record`). */
    const val BRANCH_MENTION = "branch_mention"
    /** The library genres you like, as comma-separated ids; empty once asked and skipped (#684). */
    const val GENRES_LIKED = "genres_liked"
    /** When each library story first opened for you, `id:millis` pairs (#904). */
    const val LIBRARY_OPENED = "library_opened"
    /** Set once the end page has said what the Library is and that its stories are optional (#1358). */
    const val LIBRARY_INTRO = "library_intro"
    /** Finishing the foundation (#1486): "home" while Home is still to say so, "seen" once it has. */
    const val FOUNDATION_DONE = "foundation_done"
    /** The study day Home said so: the Read tab's path bar says it for the rest of that day (#1533). */
    const val FOUNDATION_DONE_DAY = "foundation_done_day"
    /** The study day the day's soft stop last came (`DayStop.keep`): it holds for the rest of that day (#1620). */
    const val STOP_DAY = "stop_day"
    /** The study day Keep reviewing was chosen at a sitting's end: the day's time no longer ends one that day (#1412). */
    const val KEEP_REVIEWING_DAY = "keep_reviewing_day"
    /** "day;millis;chapter,chapter": today's reading as the reader timed it (core `ReadToday`, #1694). */
    const val READ_TODAY = "read_today"
    /** "chars:millis,…": your last timed pages, for your reading pace (core `ReadingPace`, #1694). */
    const val READ_PACE = "read_pace"
    /** Whether Read's note about the library is still to show: "show" or "seen". */
    const val LIBRARY_NOTE = "library_note"

    /** Comma-separated finish times (ms) that rereading a chapter replaced, which still mark study days (#1272). */
    const val EARLIER_READS = "earlier_reads"

    // Kana.
    const val KANA_KNOWN = "kana_known"
    const val KANA_SET_DAY = "kana_set_day"
    const val KANA_CLEAR_DAY = "kana_clear_day"
    /** The study day every hiragana set was first clear, so Settings keeps saying Hiragana only after a missed check (#2051). */
    const val HIRAGANA_CLEAR_DAY = "hiragana_clear_day"
    /** The kana lessons gone on from, as comma-separated `KanaLesson` names: each shows once (#1118). */
    const val KANA_LESSONS = "kana_lessons"
    /** The kana a break left overdue, saved before that day's first answer: `day:kana kana` (`KanaLapse`, #1247). */
    const val KANA_LAPSE = "kana_lapse"
    /**
     * Whether the day back's new kana come today, decided with the first answer after its chapter: `day:1` or `day:0`
     * (`KanaDayBack.newFits`, #2134), so Home's count and the sitting's set stay one decision.
     */
    const val KANA_BACK_NEW = "kana_back_new"

    // Reminder.
    const val REMINDER_ENABLED = "reminder_enabled"
    const val REMINDER_MINUTE = "reminder_minute"

    // Database upkeep, written by ProgressStore itself.
    const val BACKFILL_READINGS = "backfill_readings"
    /** Set by the upgrade to version 19 until the chapters already read have added their spellings met (#1141). */
    const val BACKFILL_SPELLINGS = "backfill_spellings"
    const val ENTRY_MOVES = "entry_moves"

    // Keys older versions wrote and a migration deletes. Nothing reads them now, but a restored
    // old backup can still hold them. (A migration also deletes `mastery_%`, a family of keys.)
    const val RETIRED_RETENTION = "retention"
    const val RETIRED_NEW_PER_DAY = "new_per_day"
    const val RETIRED_PRODUCTION_AT = "production_at"
    const val RETIRED_SPEECH_NARRATOR = "speech_narrator"
    const val RETIRED_NEW_KANA_PER_DAY = "new_kana_per_day"
    const val RETIRED_START_LEVEL = "start_level"

    // "Suggest catching up at", a count of reviews due, before it became the day's minutes (#1655). Nothing reads or deletes it:
    // a saved 50 read as minutes would have been a 50-minute day, so the minutes went under a new key.
    const val RETIRED_REVIEW_NUDGE = "review_nudge"

    // Study more's days ahead, when its pull carried on every day after (#1412). Nothing reads or deletes it: a stale
    // count just stops applying, as the pull now lasts only for the day of the tap (`ahead_day`, `ahead_extra`).
    const val RETIRED_DAYS_AHEAD = "days_ahead"
}
