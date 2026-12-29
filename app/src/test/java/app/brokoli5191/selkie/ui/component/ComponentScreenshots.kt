package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.scene.Picture
import org.junit.Test

/** Every component once, to see whether they still go together. */
class ComponentScreenshots(look: Look) : ScreenshotTest(look) {
    @Test
    fun rows() =
        photograph("components/rows") {
            Screen(title = "Rows", onBack = {}, subtitle = "One sentence that says more") {
                group {
                    row { ActionRow("Folder for videos", {}, text = "Movies/Selkie") }
                    row { ActionRow("With an icon", {}, icon = R.drawable.ic_folder) }
                    row { SwitchRow("On", true, {}, text = "Something is turned on here") }
                    row { SwitchRow("Off", false, {}) }
                    row { SwitchRow("Cannot be changed", true, {}, enabled = false) }
                }
                heading(R.string.settings)
                group {
                    row { ChoiceRow("This one", true, {}) }
                    row { ChoiceRow("Not this one", false, {}, text = "With an explanation") }
                    row { CheckRow("This one too", true, {}) }
                    row { CheckRow("This one not", false, {}) }
                }
                group {
                    row {
                        SliderRow(
                            title = "Connections per download",
                            value = 8,
                            onValueChange = {},
                            range = 1..16,
                            label = { it.toString() },
                        )
                    }
                }
            }
        }

    /** One that needs more than one line, halfway into the bar and in there. */
    @Test fun longTitle() = photograph("components/title_long") { LongTitle(moved = 60.dp) }

    @Test fun longTitleInBar() = photograph("components/title_in_bar") { LongTitle(moved = 300.dp) }

    @Composable
    private fun LongTitle(moved: Dp) {
        val offset = with(LocalDensity.current) { moved.roundToPx() }
        Screen(
            title = "Everything that was downloaded from lighthouses",
            onBack = {},
            subtitle = "One sentence that says more",
            actions = { IconAction(R.drawable.ic_search, "Search", {}) },
            listState = rememberLazyListState(initialFirstVisibleItemScrollOffset = offset),
        ) {
            group { rows((1..20).toList(), key = { it }) { ActionRow("Lighthouse $it", {}) } }
        }
    }

    @Test
    fun buttons() =
        photograph("components/buttons") {
            Screen(
                title = "Buttons",
                mainAction = { MainButton("Link", {}, icon = R.drawable.ic_add) },
                actions = {
                    IconAction(R.drawable.ic_search, "Search", {})
                    IconAction(R.drawable.ic_settings, "Settings", {})
                },
            ) {
                item {
                    FilterChips(Modifier.padding(bottom = 16.dp)) {
                        FilterToggle("Active", true, {})
                        FilterToggle("Failed", false, {})
                        FilterToggle("Done", false, {})
                        FilterToggle("Video", false, {})
                        FilterToggle("Audio", false, {})
                    }
                }
                group {
                    row {
                        ConnectedChoiceRow(
                            title = "Type",
                            options = listOf("Video", "Audio", "Images"),
                            selected = "Video",
                            onSelect = {},
                            label = { it },
                        )
                    }
                }
                item {
                    MainSplitButton(
                        text = "Download",
                        onClick = {},
                        isOpen = false,
                        onOpenChange = {},
                        moreLabel = "More",
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        icon = R.drawable.ic_download,
                    )
                }
                item {
                    Notice(
                        text = "Android stops downloads in the background to save power.",
                        icon = R.drawable.ic_info,
                        modifier = Modifier.padding(bottom = 8.dp),
                        action = "Allow",
                    )
                }
                item {
                    Notice(
                        title = "The folder is gone",
                        text = "Choose another one, so that Selkie can save files again.",
                        icon = R.drawable.ic_error,
                        kind = NoticeKind.Problem,
                        action = "Choose folder",
                    )
                }
            }
        }

    @Test
    fun media() =
        photograph("components/media") {
            Screen(title = "Media") {
                item {
                    MediaPreview(
                        picture = "wide 1",
                        type = MediaType.Video,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16 / 9f),
                    )
                }
                item {
                    DownloadProgress(0.63f, isRunning = true, Modifier.padding(vertical = 20.dp))
                    DownloadProgress(0.3f, isRunning = false, Modifier.padding(bottom = 20.dp))
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MediaPreview("cover 2", MediaType.Audio, Modifier.size(72.dp))
                        MediaPreview(null, MediaType.Audio, Modifier.size(72.dp))
                        MediaPreview(null, MediaType.Video, Modifier.size(72.dp))
                        Loading()
                    }
                }
                item {
                    EmptyState(
                        Picture.Home,
                        "Share a link with Selkie from any other app to download it.",
                    )
                }
                item { EmptyState(R.drawable.ic_search, "No result") }
                item { Text("The end") }
            }
        }

    @Test
    fun choiceDialog() =
        photograph("components/dialog_choice") {
            ChoiceDialog(
                title = "Animations",
                options = listOf("Same as Android", "All", "Fewer", "Off"),
                selected = "Fewer",
                onSelect = {},
                label = { it },
                onDismiss = {},
                explanation = { if (it == "Off") null else "What happens when you choose this" },
            )
        }

    @Test
    fun textDialog() =
        photograph("components/dialog_text") {
            TextDialog(
                title = "Proxy",
                value = "socks5://127.0.0.1:1080",
                onConfirm = {},
                onDismiss = {},
                hint = "Such as socks5://127.0.0.1:1080",
            )
        }
}
