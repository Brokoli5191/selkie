package app.brokoli5191.selkie.ui.cookies

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.cookies.Website
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import org.junit.Test

class CookiesScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()

    private val websites =
        listOf(
            Website("instagram.com", "https://www.instagram.com/", 11, 1_797_336_000_000),
            Website("nicovideo.jp", "https://www.nicovideo.jp/", 1),
            Website("patreon.com", "https://www.patreon.com/"),
        )

    private fun cookies(name: String, state: CookiesState) =
        photograph("cookies/$name") { CookiesScreen(settings, state, nobody()) }

    @Test fun empty() = cookies("empty", CookiesState())

    @Test fun noBrowser() = cookies("no_browser", CookiesState(hasBrowser = false))

    @Test
    fun websites() {
        settings[Connection.Cookies] = true
        settings[Connection.SendUserAgent] = true
        settings[Connection.UserAgent] =
            "Mozilla/5.0 (Linux; Android 10; K; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Version/4.0 Chrome/149.0.0.0 Mobile Safari/537.36"
        cookies("websites", CookiesState(websites))
        val last = compose.activity.getString(R.string.cookies_remove_all)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(last))
        photograph("cookies/websites_end")
    }

    @Test fun address() = photograph("cookies/address") { AddressDialog({}, {}, { null }) }

    @Test
    fun remove() =
        photograph("cookies/remove") {
            RemoveWebsiteDialog("instagram.com", isLast = false, onConfirm = {}, onDismiss = {})
        }

    @Test
    fun removeAll() =
        photograph("cookies/remove_all") { RemoveAllDialog(onConfirm = {}, onDismiss = {}) }

    @Test
    fun saveFile() =
        photograph("cookies/save_file") { SaveFileDialog(onConfirm = {}, onDismiss = {}) }

    private fun browser(name: String, page: PageState, canFinish: Boolean = true) =
        photograph("cookies/$name") {
            SignInScreen(page, canFinish, nobody()) { WebPage() }
        }

    private val loginPage =
        PageState("https://accounts.nicovideo.jp/login", progress = null, isVisible = true)

    @Test fun browser() = browser("browser", loginPage)

    @Test
    fun browserLoading() =
        browser("browser_loading", PageState("https://www.instagram.com/", 0.4f), canFinish = false)

    @Test
    fun browserError() =
        browser(
            "browser_error",
            PageState("https://www.instagram.com/")
                .failed("https://www.instagram.com/", PageProblem.Offline),
            canFinish = false,
        )

    @Test
    fun browserNotSecure() =
        browser("browser_not_secure", loginPage.refused("https://intranet.example.com/"))
}

/** Something that a website could look like. WebView makes it dark together with the app. */
@Composable
private fun WebPage() = Surface {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Example Video", Modifier.padding(vertical = 24.dp))
        OutlinedTextField("", {}, Modifier.fillMaxWidth(), label = { Text("E-mail") })
        OutlinedTextField("", {}, Modifier.fillMaxWidth(), label = { Text("Password") })
        Button(onClick = {}, Modifier.fillMaxWidth()) { Text("Log in") }
    }
}
