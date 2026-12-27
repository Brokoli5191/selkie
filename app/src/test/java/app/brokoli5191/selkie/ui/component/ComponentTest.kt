package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.component.experimental.SheetScope
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ComponentTest {
    @get:Rule val compose = createComposeRule()

    private val pulses = mutableListOf<HapticFeedbackType>()

    private fun show(hasHaptics: Boolean = true, content: @Composable () -> Unit) {
        val recorder =
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    pulses += hapticFeedbackType
                }
            }
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides recorder) {
                SelkieTheme(hasHaptics = hasHaptics, content = content)
            }
        }
    }

    private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    @Test
    fun `a switch row is one big switch`() {
        var isOn by mutableStateOf(false)
        show { RowGroup { row { SwitchRow("Subtitles", isOn, { isOn = it }) } } }

        compose
            .onNodeWithText("Subtitles")
            .assert(hasRole(Role.Switch))
            .assertIsOff()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        compose.onNodeWithText("Subtitles").assertIsOn().performClick()
        compose.onNodeWithText("Subtitles").assertIsOff()
        assertEquals(listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff), pulses)
    }

    @Test
    fun `nothing vibrates when it is turned off`() {
        var isOn by mutableStateOf(false)
        show(hasHaptics = false) {
            RowGroup { row { SwitchRow("Subtitles", isOn, { isOn = it }) } }
        }

        compose.onNodeWithText("Subtitles").performClick().assertIsOn()
        assertEquals(emptyList<HapticFeedbackType>(), pulses)
    }

    @Test
    fun `a row that is turned off cannot be tapped`() {
        show {
            RowGroup { row { SwitchRow("Subtitles", true, { error("tapped") }, enabled = false) } }
        }

        compose.onNodeWithText("Subtitles").assertIsNotEnabled().assertIsOn().performClick()
    }

    @Test
    fun `only one of the connected buttons is chosen`() {
        var chosen by mutableStateOf("Video")
        val changes = mutableListOf<String>()
        show {
            ConnectedChoice(
                options = listOf("Video", "Audio", "Images"),
                selected = chosen,
                onSelect = {
                    changes += it
                    chosen = it
                },
                label = { it },
            )
        }

        compose
            .onNodeWithText("Video")
            .assert(hasRole(Role.RadioButton))
            .assertIsOn()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        compose.onNodeWithText("Audio").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText("Video").assertIsOff()
        assertEquals(listOf("Audio"), changes)
    }

    @Test
    fun `a picker shows its value and opens the others`() {
        var chosen by mutableStateOf("MP4")
        show {
            RowGroup {
                row {
                    PickerRow("Format", listOf("MP4", "WebM"), chosen, { chosen = it }, { it })
                }
            }
        }

        compose.onNodeWithText("Format").performClick()
        compose.onNodeWithText("WebM").assertIsNotSelected().performClick()
        compose.waitForIdle()

        assertEquals("WebM", chosen)
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        compose.onNodeWithText("WebM").assertExists()
    }

    @Test
    fun `a choice row says that it is chosen`() {
        show { RowGroup { row { ChoiceRow("MP4", true, {}) } } }

        compose.onNodeWithText("MP4").assert(hasRole(Role.RadioButton)).assertIsSelected()
    }

    @Test
    fun `text can only be saved when nothing is wrong with it`() {
        var saved: String? = null
        var isOpen by mutableStateOf(true)
        show {
            if (isOpen) {
                TextDialog(
                    title = "Speed",
                    value = "1000",
                    onConfirm = { saved = it },
                    onDismiss = { isOpen = false },
                    hint = "In kilobytes",
                    problemOf = { if (it.toIntOrNull() == null) "Not a number" else null },
                )
            }
        }

        compose.onNodeWithText("Save").assertIsEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("fast")
        compose.onNodeWithText("Not a number").assertExists()
        compose.onNodeWithText("In kilobytes").assertDoesNotExist()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(null, saved)

        compose.onNode(hasSetTextAction()).performTextReplacement("250")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals("250", saved)
        compose.onNodeWithText("Speed").assertDoesNotExist()
    }

    @Test
    fun `a slider counts in whole numbers`() {
        var parts by mutableStateOf(8)
        show {
            RowGroup { row { SliderRow("Parts", parts, { parts = it }, 1..16, { "$it parts" }) } }
        }

        compose
            .onNodeWithContentDescription("Parts")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "8 parts"))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(12.2f) }
        compose.waitForIdle()

        assertEquals(12, parts)
        compose
            .onNodeWithContentDescription("Parts")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "12 parts"))
    }

    private fun hasProgress(info: ProgressBarRangeInfo) =
        SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, info)

    @Test
    fun `without motion nobody hears a percentage that nobody knows`() {
        var fraction by mutableStateOf<Float?>(null)
        var isFinishing by mutableStateOf(false)
        show {
            CompositionLocalProvider(LocalMotion provides Motion.Reduced) {
                DownloadProgress(fraction, isRunning = true, isFinishing = isFinishing)
            }
        }
        compose.onNode(hasProgress(ProgressBarRangeInfo.Indeterminate)).assertExists()

        fraction = 0.5f
        compose.onNode(hasProgress(ProgressBarRangeInfo(0.5f, 0f..1f))).assertExists()

        isFinishing = true
        compose.onNode(hasProgress(ProgressBarRangeInfo.Indeterminate)).assertExists()
    }

    @Test
    fun `without motion waiting has no percentage either`() {
        show { CompositionLocalProvider(LocalMotion provides Motion.Reduced) { Loading() } }

        compose.onNode(hasProgress(ProgressBarRangeInfo.Indeterminate)).assertExists()
    }

    private fun framesToEnd(motion: Motion): Int {
        val list = LazyListState()
        lateinit var scope: CoroutineScope
        show {
            scope = rememberCoroutineScope()
            LazyColumn(Modifier.height(200.dp), list) {
                items(50) { Text("$it", Modifier.height(50.dp)) }
            }
        }
        compose.waitForIdle()
        assertTrue(list.canScrollForward)
        compose.mainClock.autoAdvance = false
        scope.launch { list.goToEnd(motion) }
        var frames = 0
        while (list.canScrollForward && frames < 1000) {
            compose.mainClock.advanceTimeByFrame()
            frames++
        }
        return frames
    }

    @Test
    fun `whoever wants fewer animations does not see things travel`() {
        assertEquals(1, framesToEnd(Motion.Reduced))
    }

    @Test
    fun `everybody else sees where a list goes`() {
        assertTrue(framesToEnd(Motion.Full) in 5..100)
    }

    private fun framesToClose(motion: Motion): Int {
        var isOpen by mutableStateOf(true)
        compose.setContent {
            SelkieTheme(motion = motion) {
                if (isOpen) {
                    Sheet(onClosed = { isOpen = false }) { sheet ->
                        MainButton("Close", { sheet.close() })
                    }
                }
            }
        }
        compose.waitForIdle()
        // Before that, it could still be the second tap on what has opened the sheet.
        compose.mainClock.advanceTimeBy(400)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Close").performClick()
        var frames = 0
        while (isOpen && frames < 1000) {
            compose.mainClock.advanceTimeByFrame()
            frames++
        }
        return frames
    }

    @Test
    fun `with fewer animations a sheet is gone at once`() {
        assertTrue(framesToClose(Motion.Reduced) <= 3)
    }

    @Test
    fun `otherwise a sheet slides out`() {
        assertTrue(framesToClose(Motion.Full) in 10..40)
    }

    @Test
    fun `the main button is big enough and says what it does`() {
        var taps = 0
        show { MainButton("Link", { taps++ }, icon = R.drawable.ic_add) }

        compose.onNodeWithText("Link").assertHeightIsAtLeast(64.dp).performClick()
        assertEquals(1, taps)
        assertEquals(listOf(HapticFeedbackType.Confirm), pulses)
    }

    @Test
    fun `both parts of the split button can be reached`() {
        var isOpen by mutableStateOf(false)
        var taps = 0
        show { MainSplitButton("Download", { taps++ }, isOpen, { isOpen = it }, "More options") }

        compose
            .onNodeWithContentDescription("More options")
            .assertIsOff()
            .performClick()
            .assertIsOn()
        assertEquals(0, taps)
        compose.onNodeWithText("Download").performClick()
        assertEquals(1, taps)
    }

    @Test
    fun `a sheet does things once, after it is gone`() {
        val order = mutableListOf<String>()
        var isOpen by mutableStateOf(true)
        lateinit var sheet: SheetScope
        show {
            if (isOpen) {
                Sheet(
                    onClosed = {
                        order += "closed"
                        isOpen = false
                    },
                ) {
                    sheet = it
                    MainButton("Download", { it.close { order += "download" } })
                }
            }
        }
        compose.waitForIdle()

        compose.runOnIdle {
            sheet.close { order += "download" }
            sheet.close { order += "again" }
        }
        compose.waitForIdle()

        assertEquals(listOf("download", "closed"), order)
        compose.onNodeWithText("Download").assertDoesNotExist()
    }
}
