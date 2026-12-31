package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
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
import org.junit.Assert.assertNotEquals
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
    fun `a field that is right again at once stands where it was`() {
        var isWrong by mutableStateOf(false)
        show { Box(Modifier.shaking(isWrong).testTag("field").size(100.dp)) }
        fun left() = compose.onNodeWithTag("field").getUnclippedBoundsInRoot().left
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        isWrong = true
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(60)
        assertNotEquals(0.dp, left())

        isWrong = false
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(3_000)
        assertEquals(0.dp, left())
        assertEquals(listOf(HapticFeedbackType.Reject), pulses)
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
    fun `whoever turns the phone finds the sheet where it was`() {
        val window = StateRestorationTester(compose)
        val tops = mutableListOf<Float>()
        window.setContent {
            SelkieTheme(motion = Motion.Full) {
                Sheet(onClosed = {}) {
                    Box(
                        Modifier.height(300.dp).onGloballyPositioned {
                            tops += it.positionInWindow().y
                        },
                    )
                }
            }
        }
        compose.waitForIdle()
        val top = tops.last()

        tops.clear()
        window.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertEquals(setOf(top), tops.toSet())
    }

    /** What was changed before takes effect in it. */
    private fun letFramePass() {
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeByFrame()
    }

    @Test
    fun `what arrives while a sheet slides in does not hold it up`() {
        var isOpen by mutableStateOf(false)
        var hasArrived by mutableStateOf(false)
        var top = 0f
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SelkieTheme(motion = Motion.Full) {
                if (isOpen) {
                    Sheet(onClosed = {}) {
                        Column(Modifier.onGloballyPositioned { top = it.positionInWindow().y }) {
                            Box(Modifier.height(300.dp))
                            Arrival(hasArrived) { Box(Modifier.height(100.dp)) }
                        }
                    }
                }
            }
        }
        fun nextFrame(): Float {
            letFramePass()
            return compose.runOnIdle { top }
        }
        isOpen = true
        repeat(5) { nextFrame() }
        val bottom = top
        while (nextFrame() == bottom) assertTrue(compose.mainClock.currentTime < 1000)

        hasArrived = true
        nextFrame()
        val way = List(8) { nextFrame() }

        // Material sets out anew for each new height, and that costs a frame.
        val stops = way.zipWithNext().count { (before, after) -> after >= before }
        assertTrue("$way", stops <= 1)
    }

    @Test
    fun `on a sheet that rests, something makes room for itself bit by bit`() {
        var hasArrived by mutableStateOf(false)
        var height = 0
        show {
            Sheet(onClosed = {}) {
                Column(Modifier.onSizeChanged { height = it.height }) {
                    Box(Modifier.height(300.dp))
                    Arrival(hasArrived) { Box(Modifier.height(100.dp)) }
                }
            }
        }
        compose.waitForIdle()
        val before = height

        compose.mainClock.autoAdvance = false
        hasArrived = true
        repeat(8) { letFramePass() }
        val between = compose.runOnIdle { height }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertTrue("$before, $between, $height", between in before + 1..<height)
    }

    /** What Material draws there by itself is a rectangle, and nothing else in Selkie is one. */
    @Test
    fun `the handle of a sheet lights up in a circle`() {
        lateinit var input: InputModeManager
        show {
            Sheet(onClosed = {}) {
                input = LocalInputModeManager.current
                Box(Modifier.height(300.dp))
            }
        }
        val handle = compose.onNodeWithContentDescription("Drag handle")
        val dark = handle.captureToImage().toPixelMap()

        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        handle.requestFocus()
        compose.waitForIdle()
        val lit = handle.captureToImage().toPixelMap()

        val aboveHandle = lit.height / 4
        assertNotEquals(dark[1, aboveHandle], lit[1, aboveHandle])
        assertEquals(dark[0, 0], lit[0, 0])
        assertEquals(dark[lit.width - 1, lit.height - 1], lit[lit.width - 1, lit.height - 1])
    }

    @Test
    fun `a row folds up where it was, and the ones below it stay what they are`() {
        var links by mutableStateOf(listOf("first", "second", "third"))
        val births = mutableListOf<String>()
        show {
            RowGroup {
                rows(links, key = { it }) { link ->
                    remember { link.also { births += it } }
                    ActionRow(link, onClick = {})
                }
            }
        }
        val place = compose.onNodeWithText("second").getUnclippedBoundsInRoot().top

        compose.mainClock.autoAdvance = false
        links = listOf("first", "third")
        repeat(2) { letFramePass() }
        assertEquals(place, compose.onNodeWithText("second").getUnclippedBoundsInRoot().top)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("second").assertDoesNotExist()
        assertEquals(place, compose.onNodeWithText("third").getUnclippedBoundsInRoot().top)
        assertEquals(listOf("first", "second", "third"), births)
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
