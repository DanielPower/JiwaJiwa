package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    override fun apply(base: Statement, description: Description): Statement {
        val inner = rule.apply(base, description)
        return object : Statement() {
            override fun evaluate() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
                inner.evaluate()
            }
        }
    }
}
