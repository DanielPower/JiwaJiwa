package ca.danielpower.jstudy

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The committed baseline profile covers what the journey is for: start,
 * Home, Read, the reader and reviews. A profile written from a journey that
 * stopped early (a renamed button it looks for) would miss most of them.
 */
class BaselineProfileTest {
    private val rules = File("src/main/generated/baselineProfiles/baseline-prof.txt").readLines()

    @Test
    fun `the profile covers start, Home, Read, the reader and reviews`() {
        for (owner in listOf(
            "MainActivity",
            "ui/AppViewModel",
            // The reader the journey reads a chapter in (#662), and kana practice, which it only makes: it has no kana.
            "ui/ReaderFlow",
            "ui/KanaPractice",
            "ui/HomeScreenKt",
            "ui/ReadTabKt",
            "ui/SeriesScreenKt",
            "ui/StoryReaderKt",
            "ui/StoryWordsKt",
            "ui/ReaderPaneKt",
            "ui/StoryEndKt",
            "ui/FinishStampKt",
            "ui/ScreensKt",
            "data/Repository",
            // The story path, which Home, Read and the end page all ask for through Repository (#664).
            "data/StoryPathStore",
            // Reading a chapter, which the reader and the Read tab's first lines ask for through Repository (#664).
            "data/ChapterReader",
            // Kana, which Home and the reader ask about on every start, and the reading level's catch-up, which runs at
            // start (#664).
            "data/KanaStore",
            "data/LevelFill",
            // Backup and reset, made with Repository at every start (#664).
            "data/Backup",
            "core/StudySession",
        )) {
            // Method rules start with their flags (HSP) and the class: HSPLca/…/Repository;->dashboard(J)…
            val methods = "Lca/danielpower/jstudy/$owner;->"
            assertTrue("$owner has no method rules", rules.any { it.trimStart('H', 'S', 'P').startsWith(methods) })
        }
    }
}
