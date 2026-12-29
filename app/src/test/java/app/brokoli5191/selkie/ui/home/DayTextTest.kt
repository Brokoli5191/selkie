package app.brokoli5191.selkie.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import kotlin.time.Duration.Companion.days
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DayTextTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `today is yesterday for whoever comes back the next morning`() {
        var now = System.currentTimeMillis()
        val day = now.toDay()
        compose.setContent { Text(dayText(day, now = { now })) }
        compose.onNodeWithText("Today").assertExists()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        now += 1.days.inWholeMilliseconds
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText("Yesterday").assertExists()
    }
}
