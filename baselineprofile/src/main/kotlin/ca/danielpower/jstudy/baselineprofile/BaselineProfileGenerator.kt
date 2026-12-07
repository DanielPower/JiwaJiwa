package ca.danielpower.jstudy.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * The app's baseline profile: the code a learner's day runs, compiled ahead
 * of time on install. Cold start to Home, the Read tab, a chapter (paged
 * through, a word tapped, finished), then a few review cards.
 *
 * The app keeps its data between iterations, so each step copes with what
 * the last one left: the first does setup and every one reads the next
 * chapter on the path, whose words are the reviews' learning cards.
 * Everything is found by its text, as a learner would find it.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = PACKAGE, maxIterations = 8, stableIterations = 2) {
        pressHome()
        startActivityAndWait()
        setUp()
        readAChapter()
        review()
    }

    private fun MacrobenchmarkScope.setUp() {
        if (find(By.text("Welcome"), 3_000) == null) return
        repeat(6) {
            click(By.text("Both"), 300)
            if (click(By.text("Start"), 300)) return
            click(By.text("Next"), 2_000)
            device.waitForIdle()
        }
    }

    private fun MacrobenchmarkScope.readAChapter() {
        click(By.text("Read"), 10_000) || error("No Read tab")
        find(By.text(Pattern.compile("(?i)(next on )?your path")), 10_000) ?: error("Read tab didn't open")
        // The first story card: its "Ch. 8 · 3 new words" line, whatever section it's in.
        click(By.text(Pattern.compile("Ch\\. \\d+ · .*")), 5_000) || error("No open story")
        // A story with chapters lists them first: the first one open that isn't read.
        // ("Easy read", "3 new", "3 new · だ / です (is)").
        click(By.text(Pattern.compile("(Easy read|\\d+ new)( · .*)?")), 3_000)
        enterReader()

        // A word in the text (not its furigana, which is smaller), for the word pane.
        try {
            device.findObjects(By.text(WORD))
                .firstOrNull { it.visibleBounds.height() > device.displayHeight / 30 && it.visibleBounds.top > device.displayHeight / 4 }
                ?.click()
        } catch (_: StaleObjectException) {
        }
        device.waitForIdle()

        // Page through to the finish stamp, then stamp it.
        for (page in 1..40) {
            if (find(PAGE_NUMBER, 500) == null && find(By.text("Finish"), 0) != null) break
            device.swipe(device.displayWidth * 9 / 10, device.displayHeight * 6 / 10, device.displayWidth / 10, device.displayHeight * 6 / 10, 15)
            device.waitForIdle()
        }
        click(By.text("Finish"), 2_000)
        find(By.text(Pattern.compile("(?i)chapter \\d+ done")), 5_000)
        device.pressBack()
        device.waitForIdle()
    }

    /** Through a grammar lesson or an over-the-limit note, if either comes first, into the chapter. */
    private fun MacrobenchmarkScope.enterReader() {
        repeat(6) {
            if (find(PAGE_NUMBER, 2_000) != null && find(By.desc("Reader settings"), 0) != null) return
            dismissCrashDialog()
            if (!click(ONWARD, 500)) device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 1f)
        }
        error("Didn't reach the reader")
    }

    private fun MacrobenchmarkScope.review() {
        click(By.text("Review"), 5_000) || error("No Review tab")
        if (!click(By.text("Start studying"), 5_000)) return
        repeat(6) { i ->
            if (!click(By.text("Show answer"), 3_000)) return@repeat
            // The app ignores a grade tapped in the first moment after the answer shows.
            Thread.sleep(400)
            click(By.text(if (i == 2) "Wrong" else "Right"), 3_000)
            device.waitForIdle()
        }
        device.pressBack()
        device.waitForIdle()
    }

    /** Clicks [selector] once it shows, trying again if the screen changes under it. */
    private fun MacrobenchmarkScope.click(selector: BySelector, timeout: Long): Boolean {
        repeat(3) {
            try {
                val found = find(selector, timeout) ?: return false
                found.click()
                return true
            } catch (_: StaleObjectException) {
                device.waitForIdle()
            }
        }
        return false
    }

    /** Waits up to [timeout] ms for [selector], first closing a system app's crash dialog (the emulator's Bluetooth). */
    private fun MacrobenchmarkScope.find(selector: BySelector, timeout: Long): UiObject2? {
        dismissCrashDialog()
        return device.wait(Until.findObject(selector), timeout)
    }

    private fun MacrobenchmarkScope.dismissCrashDialog() {
        device.findObject(By.res("android", "aerr_close"))?.click()
    }

    private companion object {
        const val PACKAGE = "com.crispyumbrella.jiwajiwa"
        val PAGE_NUMBER: BySelector = By.text(Pattern.compile("\\d+ / \\d+"))
        val WORD: Pattern = Pattern.compile("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]{2,}")
        // A lesson's "Read chapter 1: I'm here", or "Read it anyway" past the day's new words.
        val ONWARD: BySelector = By.text(Pattern.compile("Read (?!it again).+"))
    }
}
