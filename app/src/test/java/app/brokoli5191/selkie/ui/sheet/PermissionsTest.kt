package app.brokoli5191.selkie.ui.sheet

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.net.LocalNetwork
import app.brokoli5191.selkie.ui.FakeUser
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PermissionsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val user = FakeUser()
    private val calls = mutableListOf<String>()
    private lateinit var ask: () -> Unit

    @Before
    fun show() = compose.setContent {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
            ask =
                rememberLocalNetworkQuestion(
                    openSettings = { calls += "settings" },
                    onAllowed = { calls += "allowed" },
                )
        }
    }

    /** Android would like the app to explain what it is for, because there was a no before. */
    private fun setCanExplain(canExplain: Boolean) =
        shadowOf(app.packageManager)
            .setShouldShowRequestPermissionRationale(LocalNetwork.PERMISSION, canExplain)

    @Test
    fun `goes on if the user agrees`() {
        compose.runOnUiThread(ask)

        assertEquals(listOf(LocalNetwork.PERMISSION), user.questions)
        assertEquals(listOf("allowed"), calls)
    }

    @Test
    fun `a no is a no`() {
        user.saysYes = false
        setCanExplain(true)

        compose.runOnUiThread(ask)

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `leads to the settings when Android does not ask any more`() {
        user.saysYes = false

        compose.runOnUiThread(ask)

        assertEquals(listOf("settings"), calls)
    }
}
