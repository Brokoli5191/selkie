package app.brokoli5191.selkie.ui.about

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.nobody
import org.junit.Test

class AboutScreenshots(look: Look) : ScreenshotTest(look) {
    private fun scrollTo(text: Int) {
        compose
            .onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(compose.activity.getString(text)))
    }

    @Test
    fun about() {
        photograph("about/about") { AboutScreen(version = "1.0.0", actions = nobody()) }
        scrollTo(R.string.about_connections)
        photograph("about/about_end")
    }

    @Test
    fun credits() {
        photograph("about/credits") { CreditsScreen(onBack = {}, onOpen = {}) }
        scrollTo(R.string.credits_inside)
        photograph("about/credits_end")
    }
}
