package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Typeface
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.test.core.app.ApplicationProvider
import java.lang.reflect.Proxy
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf

/**
 * A compose rule for Robolectric tests of what a screen reader is given:
 * `@get:Rule val compose = composeRuleWithActivity()`. The app's unit tests
 * don't merge its manifest and resources (that would need the built
 * dictionary), so the activity the rule starts is registered here, and the
 * app's fonts don't load: draw with FontFamily.Default, or inside
 * [WithDefaultFonts].
 */
fun composeRuleWithActivity(): ComposeContentTestRule = ActivityComposeRule(createComposeRule())

/**
 * For screens that draw in the app's own fonts and can't be handed another:
 * every family resolves to the default typeface. A proxy, as the resolver is
 * a sealed interface a test can't implement.
 */
@Composable
fun WithDefaultFonts(content: @Composable () -> Unit) {
    val typeface = remember { mutableStateOf<Any>(Typeface.DEFAULT) }
    val resolver = remember {
        Proxy.newProxyInstance(FontFamily.Resolver::class.java.classLoader, arrayOf(FontFamily.Resolver::class.java)) { self, method, args ->
            when {
                method.name.startsWith("resolve") -> typeface
                method.name == "equals" -> self === args[0]
                method.name == "hashCode" -> System.identityHashCode(self)
                method.name == "toString" -> "DefaultFonts"
                else -> Unit // preload
            }
        } as FontFamily.Resolver
    }
    CompositionLocalProvider(LocalFontFamilyResolver provides resolver, content = content)
}

private class ActivityComposeRule(private val rule: ComposeContentTestRule) : ComposeContentTestRule by rule {
    // What collectOnMain posts to the main looper waits there until it's run: the rule's waits don't.
    override fun waitForIdle() {
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
    }

    override fun waitUntil(timeoutMillis: Long, condition: () -> Boolean) =
        rule.waitUntil(timeoutMillis) { shadowOf(Looper.getMainLooper()).idle(); condition() }

    override fun apply(base: Statement, description: Description): Statement {
        val inner = rule.apply(base, description)
        return object : Statement() {
            override fun evaluate() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
                // A view model sets its state from IO threads, and a collector the test's dispatcher resumes in
                // place then runs Compose's apply observers there, which touch Views off the main thread: the
                // flaky CalledFromWrongThreadException (#1377). Fails the test every time that happens, not
                // only when the race loses. Collect view model state with [collectOnMain].
                val main = Thread.currentThread()
                val offMain = java.util.concurrent.ConcurrentLinkedQueue<String>()
                val handle = Snapshot.registerApplyObserver { _, _ ->
                    if (Thread.currentThread() !== main) offMain += Thread.currentThread().name
                }
                try {
                    inner.evaluate()
                } finally {
                    handle.dispose()
                }
                check(offMain.isEmpty()) {
                    "Compose applied state on ${offMain.distinct()} ${offMain.size} times, not the main thread; collect view model state with collectOnMain (#1377)"
                }
            }
        }
    }
}

/**
 * A view model's state flow as Compose state, collected on the main thread. The compose rule's own dispatcher
 * resumes a collector on whichever thread sets the flow, an IO thread for the view model, and Compose's observers
 * then run there too (#1377).
 */
@Composable
fun <T> StateFlow<T>.collectOnMain(): State<T> = collectAsState(Dispatchers.Main)
