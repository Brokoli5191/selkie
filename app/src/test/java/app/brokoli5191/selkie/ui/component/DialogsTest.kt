package app.brokoli5191.selkie.ui.component

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.settings.SponsorCategory
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class DialogsTest {
    @get:Rule val compose = createComposeRule()

    private val restoration by lazy { StateRestorationTester(compose) }

    private fun <T> choiceAfterRotation(options: List<T>, selected: Set<T>): Set<T>? {
        var saved: Set<T>? = null
        restoration.setContent {
            SelkieTheme(fakeSettings()) {
                MultiChoiceDialog(
                    title = "Choose",
                    options = options,
                    selected = selected,
                    onConfirm = { saved = it },
                    label = { "$it" },
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("${options[0]}").performClick()
        compose.onNodeWithText("${options[1]}").performClick()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Save").performClick()
        return saved
    }

    @Test
    fun `ticks stay when the phone is turned`() {
        val (first, second, third) = SponsorCategory.entries

        val saved = choiceAfterRotation(SponsorCategory.entries, setOf(first, third))

        assertEquals(setOf(second, third), saved)
    }

    @Test
    fun `a screen reader says the title of a dialog before anything else`() {
        compose.setContent {
            SelkieTheme(fakeSettings()) {
                TextDialog(title = "Proxy", value = "", onConfirm = {}, onDismiss = {})
            }
        }
        compose.waitForIdle()

        assertEquals("Proxy", ShadowDialog.getLatestDialog().window!!.attributes.title)
    }

    @Test
    fun `the first ticks stay as well`() {
        val saved = choiceAfterRotation(listOf("de", "en", "fr"), emptySet())

        assertEquals(setOf("de", "en"), saved)
    }
}
