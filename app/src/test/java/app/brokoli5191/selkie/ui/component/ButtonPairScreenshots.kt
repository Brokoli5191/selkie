package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.screen
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test

class ButtonPairScreenshots(look: Look) : ScreenshotTest(look) {
    @Composable
    private fun Card(name: String, quiet: String, strong: String, isMain: Boolean = false) {
        Surface(
            modifier = Modifier.testTag(name),
            shape = SelkieShapes.Card,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            ButtonPair(
                quiet = PairedAction(quiet) {},
                strong = PairedAction(strong, R.drawable.ic_download) {},
                modifier = Modifier.padding(CardGap),
                isMain = isMain,
            )
        }
    }

    @Composable
    private fun Cards() {
        Surface(color = MaterialTheme.colorScheme.screen) {
            Column(
                modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Card("rest", "Skip", "Download")
                Card("first", "Skip", "Download")
                Card("second", "Skip", "Download", isMain = true)
                Card("long", "Überspringen", "Herunterladen", isMain = true)
                Card("stacked", "Überspringen", "Einstellungen öffnen", isMain = true)
            }
        }
    }

    private fun hold(card: String, button: String, finger: Int) {
        compose.onNode(hasText(button) and hasAnyAncestor(hasTestTag(card))).performTouchInput {
            down(finger, center)
        }
    }

    /** From top to bottom: at rest, with a finger on each of them, and words that need space. */
    @Test
    fun `two buttons that fill a card`() {
        show {
            // The ripple grows by the clock of the computer and would look different every time.
            CompositionLocalProvider(LocalRippleConfiguration provides null) {
                SelkieTheme(selkieColors(look.isDark)) { Cards() }
            }
        }
        hold("first", "Skip", finger = 0)
        hold("second", "Download", finger = 1)
        photograph("components/button_pair")
    }
}
