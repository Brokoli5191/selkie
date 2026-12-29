package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DownloadSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private val calls = mutableListOf<String>()

    private fun show(notifications: Boolean = true, canAddTile: Boolean = true) =
        compose.setContent {
            SelkieTheme(settings) {
                DownloadSettingsScreen(
                    settings = settings,
                    allowed = AllowedByAndroid(notifications, background = false),
                    actions = writingTo(calls),
                    onAddTile = if (canAddTile) ({ calls += "addTile" }) else null,
                    snackbars = SnackbarHostState(),
                )
            }
        }

    private fun row(text: String) =
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text)).let {
            compose.onNodeWithText(text)
        }

    private fun choose(vararg categories: String, button: String = "Save") {
        row("What is cut out").performClick()
        for (category in categories) {
            compose
                .onNode(hasText(category) and hasAnyAncestor(isDialog()))
                .performScrollTo()
                .performClick()
        }
        compose.onNodeWithText(button).performClick()
    }

    @Test
    fun `switches reach the settings`() {
        show()

        row("Start right away").performClick()
        assertFalse(settings[Behavior.AskFirst])
        row("Show title and picture before the download").assertIsOn().performClick().assertIsOff()
        assertFalse(settings[Behavior.Preview])
        row("Save thumbnail").performClick()
        assertTrue(settings[Extras.SaveThumbnail])
        row("Never download twice").performClick()
        assertTrue(settings[Behavior.Archive])
        row("Incognito").performClick()
        assertTrue(settings[Behavior.Incognito])
        row("Never download twice").assertIsNotEnabled()
    }

    @Test
    fun `rows lead to other places`() {
        show()

        row("Download in the background").performClick()
        row("Download archive").performClick()

        assertEquals(listOf("openBackgroundLimits", "openArchive"), calls)
    }

    @Test
    fun `offers the tile`() {
        show()

        row("Add a quick settings tile").performClick()

        assertEquals(listOf("addTile"), calls)
    }

    @Test
    fun `offers no tile before Android 13`() {
        show(canAddTile = false)

        row("Show title and picture before the download").assertIsDisplayed()
        compose.onNodeWithText("Add a quick settings tile").assertDoesNotExist()
    }

    @Test
    fun `notifications can be turned off without asking Android`() {
        show()

        row("Notifications").assertIsOn().performClick().assertIsOff()

        assertFalse(settings[Behavior.Notifications])
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `without the permission a tap asks Android`() {
        show(notifications = false)

        row("Notifications").assertIsOff().performClick()

        assertTrue(settings[Behavior.Notifications])
        assertEquals(listOf("allowNotifications"), calls)
    }

    @Test
    fun `categories are written the way yt-dlp reads them`() {
        settings[Extras.SponsorBlock] = true
        show()

        choose("Previews and recaps")

        assertEquals(
            SponsorCategory.entries.toSet() - SponsorCategory.Filler - SponsorCategory.Preview,
            SponsorChoice.of(settings[Extras.SponsorCategories]).categories,
        )
        choose("Previews and recaps", "Off-topic parts and jokes")
        assertEquals("all", settings[Extras.SponsorCategories])
        row("Everything")
    }

    @Test
    fun `an own text stays until something else is chosen`() {
        settings[Extras.SponsorBlock] = true
        settings[Extras.SponsorCategories] = "all,-preview"
        show()

        choose()
        assertEquals("all,-preview", settings[Extras.SponsorCategories])
        choose("Previews and recaps", button = "Cancel")
        assertEquals("all,-preview", settings[Extras.SponsorCategories])

        choose("Previews and recaps")
        assertEquals("all", settings[Extras.SponsorCategories])
    }

    @Test
    fun `cutting out nothing turns SponsorBlock off`() {
        settings[Extras.SponsorBlock] = true
        settings[Extras.SponsorCategories] = "intro"
        show()

        choose("Intros and breaks")

        assertFalse(settings[Extras.SponsorBlock])
        assertEquals("default", settings[Extras.SponsorCategories])
        row("What is cut out").assertIsNotEnabled()
    }
}
