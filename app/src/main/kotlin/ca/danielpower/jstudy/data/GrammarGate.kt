package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.StoryPath

/** The ids in stories/common.json: the most common N5 words, as a list of numbers. */
internal fun parseCommonWords(json: String): LongArray =
    json.trim().removeSurrounding("[", "]").split(',').map { it.trim().toLong() }.toLongArray()

/**
 * How many of the [common] words you've started, for the gate on N4 grammar: their recognition card is
 * past new and the word isn't suspended. Not [StoryPath.started], which counts words you've set aside.
 */
internal fun startedCommon(common: LongArray, statuses: Map<Long, WordStatus>): Int =
    common.count { id -> statuses[id].let { it != null && it.state != CardState.NEW && !it.suspended } }

/**
 * Whether gated topics are open ([StoryPath.gateOpen]). [count] is asked only while one of [topics] is
 * gated and not all in [seen]: with none waiting the answer changes nothing, so nothing is read for it.
 */
internal fun grammarGateOpen(topics: List<GrammarTopic>, seen: Set<String>, count: () -> Int): Boolean =
    topics.none { it.gated && !seen.containsAll(it.points) } || StoryPath.gateOpen(count())
