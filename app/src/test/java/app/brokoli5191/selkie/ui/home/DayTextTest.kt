package app.brokoli5191.selkie.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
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

    @Test
    fun `today is over at midnight, also for whoever looks at it`() {
        val tomorrow = LocalDate.of(2026, 7, 2).atStartOfDay(ZoneId.systemDefault())
        val midnight = tomorrow.toInstant().toEpochMilli()
        var now = midnight - 5.minutes.inWholeMilliseconds
        val day = now.toDay()
        compose.setContent { Text(dayText(day, now = { now })) }
        compose.mainClock.advanceTimeBy(4.minutes.inWholeMilliseconds)
        compose.onNodeWithText("Today").assertExists()

        now = midnight
        compose.mainClock.advanceTimeBy(1.minutes.inWholeMilliseconds)

        compose.onNodeWithText("Yesterday").assertExists()
    }

    @Test
    fun `the year is only written if it is another one`() {
        val now = LocalDate.of(2026, 7, 2).atTime(12, 0).atZone(ZoneId.systemDefault())
        val days = listOf(LocalDate.of(2026, 6, 25), LocalDate.of(2025, 7, 2))
        compose.setContent {
            Column {
                days.forEach { Text(dayText(it.toEpochDay(), { now.toInstant().toEpochMilli() })) }
            }
        }

        compose.onNodeWithText("Thursday, June 25").assertExists()
        compose.onNodeWithText("Wednesday, July 2, 2025").assertExists()
    }

    @Test
    fun `today becomes yesterday as soon as something is done after midnight`() {
        var now = System.currentTimeMillis()
        var days by mutableStateOf(listOf(now.toDay()))
        compose.setContent { Column { days.forEach { Text(dayText(it, now = { now })) } } }

        now += 1.days.inWholeMilliseconds
        days = listOf(now.toDay()) + days

        compose.onNodeWithText("Today").assertExists()
        compose.onNodeWithText("Yesterday").assertExists()
    }
}
