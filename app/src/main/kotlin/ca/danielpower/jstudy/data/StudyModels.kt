package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.WordProgress

/** Everything needed to take back the last answer. */
data class Undo(
    val cardBefore: Card,
    val progressBefore: WordProgress,
    val logId: Long,
    val productionCardId: Long?,
    /** It was a filled word's first answer ([ProgressStore.answerFirst]), with the word's row before it. */
    val firstFill: Boolean = false,
    val fillBefore: ProgressStore.FillRow? = null,
    /**
     * The word's Japanese → English card as it was, when an English → Japanese answer changed it: a Right that freed its
     * reading and answered it ([Reviewer.produced]), or a Wrong that brought it due ([Reviewer.retest]).
     */
    val recognitionBefore: Card? = null,
    /** The log of the Japanese → English Right an English → Japanese Right gave ([Reviewer.produced], #1820). */
    val producedLogId: Long? = null,
)

/** The daily reminder. There's no default time: [minuteOfDay] is null until you pick one. */
data class Reminder(val enabled: Boolean, val minuteOfDay: Int?) {
    val time: Int? get() = minuteOfDay?.takeIf { enabled }
}

class BackupException(message: String) : Exception(message)
