package app.brokoli5191.selkie.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.CheckCircle
import app.brokoli5191.selkie.ui.component.CheckRow
import app.brokoli5191.selkie.ui.component.ChoiceRow
import app.brokoli5191.selkie.ui.component.ConnectedChoice
import app.brokoli5191.selkie.ui.component.DownloadProgress
import app.brokoli5191.selkie.ui.component.FilterToggle
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.PlainButton
import app.brokoli5191.selkie.ui.component.QuietButton
import app.brokoli5191.selkie.ui.component.RowGroup
import app.brokoli5191.selkie.ui.component.SliderRow
import app.brokoli5191.selkie.ui.component.StrongButton
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.Tint
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * While the theme fades from light to dark, everything has the color of the same moment. Whatever
 * is only a little late has a rim.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SameColorsTest(name: String, private val sample: @Composable () -> Unit) {
    @get:Rule val compose = createComposeRule()

    private var wanted by mutableStateOf(selkieColors(isDark = false))

    @Test
    fun `nothing is late`() {
        compose.setContent {
            FadingColors(wanted, Motion.Full) { colors, scheme ->
                Row {
                    SelkieTheme(colors, motionScheme = scheme, nextColors = wanted) {
                        Sample("fading")
                    }
                    key(colors) { SelkieTheme(colors) { Sample("still") } }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        wanted = selkieColors(isDark = true)
        val seen =
            List(30) {
                compose.mainClock.advanceTimeByFrame()
                picture("fading") to picture("still")
            }

        // Material needs one more frame for the colors that it lets fade by itself.
        val late =
            seen.windowed(2) { frames ->
                largestDifference(frames.last().first, frames.map { (_, still) -> still })
            }
        // Edges are never quite the same at two places.
        val always = maxOf(late.first(), late.last())
        // A rim that somebody sees is several times as strong.
        assertTrue("$late", late.max() < always + 0.05f)
    }

    @Composable
    private fun Sample(tag: String) {
        CompositionLocalProvider(LocalRippleConfiguration provides null) {
            Box(Modifier.testTag(tag).width(160.dp).background(MaterialTheme.colorScheme.screen)) {
                sample()
            }
        }
    }

    private fun picture(tag: String): PixelMap =
        compose.onNodeWithTag(tag).captureToImage().toPixelMap()

    /** For each point, only the one of the [others] counts that comes closest. */
    private fun largestDifference(one: PixelMap, others: List<PixelMap>): Float {
        var largest = 0f
        for (y in 0 until one.height) {
            for (x in 0 until one.width) {
                largest = maxOf(largest, others.minOf { distance(one[x, y], it[x, y]) })
            }
        }
        return largest
    }

    private fun distance(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))

    companion object {
        private fun sample(name: String, sample: @Composable () -> Unit) = arrayOf(name, sample)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun samples(): List<Array<out Any>> =
            listOf(
                sample("theme buttons") {
                    ConnectedChoice(listOf("Light", "Dark"), "Light", {}, { it })
                },
                sample("row") {
                    RowGroup {
                        row { ActionRow("Row", {}, icon = R.drawable.ic_folder, text = "Text") }
                    }
                },
                sample("row with a coin") {
                    RowGroup {
                        row {
                            ActionRow("Row", {}, icon = R.drawable.ic_folder, tint = Tint.First)
                        }
                    }
                },
                sample("disabled row") {
                    RowGroup { row { ActionRow("Row", {}, text = "Text", enabled = false) } }
                },
                sample("switch") { RowGroup { row { SwitchRow("On", true, {}) } } },
                sample("switch that is off") { RowGroup { row { SwitchRow("Off", false, {}) } } },
                sample("disabled switch") {
                    RowGroup { row { SwitchRow("On", true, {}, enabled = false) } }
                },
                sample("chosen row") { RowGroup { row { ChoiceRow("This", true, {}) } } },
                sample("other row") { RowGroup { row { ChoiceRow("That", false, {}) } } },
                sample("checked row") { RowGroup { row { CheckRow("This", true, {}) } } },
                sample("slider") {
                    RowGroup { row { SliderRow("Number", 8, {}, 1..16, { it.toString() }) } }
                },
                sample("radio button") { RadioButton(true, {}) },
                sample("check circle") { CheckCircle(true) },
                sample("main button") { MainButton("Link", {}, icon = R.drawable.ic_add) },
                sample("strong button") { StrongButton("Download", {}) },
                sample("quiet button") { QuietButton("Cancel", {}) },
                sample("plain button") { PlainButton("Cancel", {}) },
                sample("icon button") { IconAction(R.drawable.ic_search, "Search", {}) },
                sample("chip") { FilterToggle("Video", true, {}) },
                sample("other chip") { FilterToggle("Audio", false, {}) },
                sample("text field") { TextInput(rememberTextFieldState("Text"), label = "Label") },
                sample("notice") { Notice("Text", R.drawable.ic_info, action = "Allow") },
                sample("problem") {
                    Notice("Text", R.drawable.ic_error, kind = NoticeKind.Problem, action = "Fix")
                },
                sample("progress") { DownloadProgress(0.5f, isRunning = false) },
                sample("text") { Text("Text") },
            )
    }
}
