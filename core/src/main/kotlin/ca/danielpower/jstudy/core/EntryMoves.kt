package ca.danielpower.jstudy.core

/**
 * Story words that moved to a different dictionary entry, oldest first: an entry pinned in a chapter's
 * `entries`, a pin taken out, or a JLPT list word relinked by a `link` override in
 * `tools/dictionary/overrides.csv` (EntryMovesTest checks those are all here). A learner who started the
 * word before the move has their card on the old entry, so the stories' word would count as new and its
 * card would show the old entry's meaning. The app moves those cards to the new entry when this list
 * changes. Only ever add to it.
 */
object EntryMoves {
    val ALL: List<Pair<Long, Long>> = listOf(
        // ベース, the bass guitar, not "base" (#159).
        1119210L to 2845313L,
        // よろしく, the greeting, not 宜しく "well" (#159).
        1224890L to 2846370L,
        // JLPT list words linked to a rare entry spelled the same way (#277).
        // あれ "that", not "huh?".
        2847612L to 1000580L,
        // コップ, a glass, not "cop".
        2846389L to 1050390L,
        // だんだん "gradually", not "thank you".
        2546180L to 1597350L,
        // ボタン, a button, not the tree peony.
        1182880L to 1123880L,
        // マッチ, a match for lighting a fire, not a contest.
        2784220L to 1128430L,
        // こと "thing", not the sentence-ending particle.
        2524270L to 1313580L,
        // もし "if", not "excuse me!".
        2607730L to 1012500L,
        // しばしば "often", not blinking.
        2179090L to 1005580L,
    )

    /** What a store records once it has made [moves], so it makes them again only when the list changes. */
    fun key(moves: List<Pair<Long, Long>>): String = moves.joinToString(",") { (from, to) -> "$from>$to" }

    /**
     * Of two cards for the same word and direction, the one to keep: a started card over one never
     * reviewed, then the steadier memory, then the more reviews.
     */
    fun stronger(a: Card, b: Card): Card =
        maxOf(a, b, compareBy<Card>({ it.state != CardState.NEW }, { it.stability ?: 0.0 }, { it.reps }))
}
