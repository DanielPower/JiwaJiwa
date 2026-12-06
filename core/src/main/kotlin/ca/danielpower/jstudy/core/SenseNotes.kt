package ca.danielpower.jstudy.core

/**
 * Short notes for words whose senses differ only by who says them (#882): 僕, 俺 and 私 are
 * all "I; me" in the dictionary, which keeps the difference in a sense note no card shows.
 * Cards, a chapter's end page and the reader's pane show the note ([StoryGloss.brief],
 * [StoryGloss.paneGlosses]); the word's page keeps the dictionary's own sense info.
 *
 * An explicit list, worded by Lesson Planner, and only for the pronoun sense: a general rule from
 * JMdict's tags left 僕 and 俺 alike and gave 私 nothing.
 */
object SenseNotes {
    /** What a card says for one sense: [lead], the glosses it shows, then the [note] in brackets. */
    data class Note(val sense: Int, val lead: List<String>, val note: String) {
        /** "I; me (male, gentle)". */
        val text: String get() = "${lead.joinToString("; ")} ($note)"
    }

    /** By word id. Each [Note.lead] is the start of that sense's glosses, which the dictionary test checks. */
    val byWord: Map<Long, Note> = mapOf(
        1311110L to Note(0, listOf("I", "me"), "polite; casual for women"), // 私
        1521400L to Note(0, listOf("I", "me"), "male, gentle"), // 僕
        1576870L to Note(0, listOf("I", "me"), "male, casual"), // 俺
        1311125L to Note(0, listOf("I", "me"), "female, casual"), // あたし
        2015370L to Note(0, listOf("I", "me"), "old man"), // わし
        1311300L to Note(0, listOf("we", "us"), "polite"), // 私たち
        1863230L to Note(0, listOf("we", "us"), "male, casual"), // 俺たち
        1002290L to Note(0, listOf("you"), "rough, or between close friends"), // お前
        1247250L to Note(0, listOf("you"), "to an equal or junior"), // 君
        1979920L to Note(0, listOf("you"), "casual, can be rude"), // あんた
        1223615L to Note(0, listOf("you"), "polite; often avoided"), // あなた
    )
}
