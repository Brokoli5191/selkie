package app.brokoli5191.selkie.ui.scene

import android.content.Context
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SceneTest {
    @get:Rule val compose = createComposeRule()

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun `every picture can be read and has the same size`() {
        for (picture in Picture.entries) {
            assertEquals("$picture", Size(320f, 180f), Drawings.get(picture, resources).size)
        }
    }

    // A wrong name would do nothing, and nobody would notice.
    @Test
    fun `the coast has the parts that move when the theme changes`() {
        val parts = Drawings.get(Picture.Appearance, resources).parts

        assertTrue("$parts", parts.containsAll(listOf("disc", "ripples")))
    }

    @Test
    fun `a picture asks the app where its parts are`() {
        val asked = mutableSetOf<String>()
        compose.setContent { SelkieTheme { Scene(Picture.About, move = { asked += it }) } }
        compose.waitForIdle()

        assertEquals(Drawings.get(Picture.About, resources).parts, asked)
    }
}
