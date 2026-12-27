package app.brokoli5191.selkie.ui.text

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import kotlin.coroutines.EmptyCoroutineContext
import org.junit.Assert.assertEquals

/** Checks what a text of the user interface says in both languages. */
fun assertSays(english: String, german: String, text: @Composable () -> String) {
    assertEquals(english, read(Locale.ENGLISH, text))
    assertEquals(german, read(Locale.GERMAN, text))
}

/** Such a text can only be read inside of a composition. Here that is one without any views. */
private fun read(language: Locale, text: @Composable () -> String): String {
    val app = ApplicationProvider.getApplicationContext<Context>()
    val configuration = Configuration(app.resources.configuration).apply { setLocale(language) }
    lateinit var result: String
    val recomposer = Recomposer(EmptyCoroutineContext)
    val composition = Composition(NoViews, recomposer)
    composition.setContent {
        CompositionLocalProvider(
            LocalContext provides app.createConfigurationContext(configuration),
            LocalConfiguration provides configuration,
            LocalLayoutDirection provides LayoutDirection.Ltr,
        ) {
            result = text()
        }
    }
    composition.dispose()
    recomposer.cancel()
    // Android decides where a line must not break in the middle of a number and its unit.
    return result.replace('\u00a0', ' ')
}

private object NoViews : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(index: Int, instance: Unit) = Unit

    override fun insertBottomUp(index: Int, instance: Unit) = Unit

    override fun move(from: Int, to: Int, count: Int) = Unit

    override fun remove(index: Int, count: Int) = Unit

    override fun onClear() = Unit
}
