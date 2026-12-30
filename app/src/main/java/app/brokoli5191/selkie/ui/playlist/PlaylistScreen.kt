package app.brokoli5191.selkie.ui.playlist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.AllRow
import app.brokoli5191.selkie.ui.component.Arrival
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.text.addImagesText
import app.brokoli5191.selkie.ui.text.joined
import app.brokoli5191.selkie.ui.theme.card

/**
 * All videos of a playlist, to choose some of them.
 *
 * @param chosen the positions of those that shall be downloaded, or null if nobody has chosen yet
 * @param onChoose gets what to make of [chosen], because two taps can come faster than the new ones
 * @param saved the positions of those that are on the phone already
 * @param images how many there are in the same post, besides these videos
 */
@Composable
fun PlaylistScreen(
    playlist: PlaylistResult,
    chosen: Set<Int>?,
    onChoose: (change: (chosen: Set<Int>?) -> Set<Int>) -> Unit,
    onDownload: (positions: List<Int>) -> Unit,
    onBack: () -> Unit,
    saved: Set<Int> = emptySet(),
    images: Int = 0,
    onAddImages: () -> Unit = {},
) {
    val pictureWidth = with(LocalDensity.current) { PictureWidth.roundToPx() }
    val videos = remember(playlist, pictureWidth) { PlaylistVideos(playlist, pictureWidth) }
    // Whoever reads it does so in a row of the list, so a tap does not build the whole list again.
    val current by rememberUpdatedState(chosen ?: videos.firstChoice)
    fun change(change: (Set<Int>) -> Set<Int>) = onChoose { change(it ?: videos.firstChoice) }
    val query = rememberTextFieldState()
    val found by remember(videos) { derivedStateOf { videos.search(query.text.toString()) } }
    val newOnes = remember(videos, saved) { videos.newOnes(saved) }
    var isRangeOpen by rememberSaveable { mutableStateOf(false) }

    Screen(
        title = stringResource(R.string.choose_videos),
        onBack = onBack,
        mainAction = {
            val count = current.size
            MainButton(
                text =
                    if (count == 0) stringResource(R.string.download)
                    else pluralStringResource(R.plurals.playlist_download, count, count),
                onClick = { onDownload(current.sorted()) },
                icon = R.drawable.ic_download,
                enabled = count > 0,
            )
        },
    ) {
        val isSearching = found.size < videos.all.size
        item(key = "header") {
            Header(
                title = playlist.title.orEmpty(),
                videos = videos,
                modifier = animatedItem(),
            )
        }
        if (videos.all.isEmpty()) {
            item(key = "empty") {
                EmptyState(R.drawable.ic_playlist_play, stringResource(R.string.playlist_empty))
            }
            return@Screen
        }
        if (videos.all.size > MOST_WITHOUT_SEARCH) {
            item(key = "search") {
                SearchField(query, animatedItem().padding(bottom = 12.dp))
            }
        }
        val positions = PlaylistVideos.positionsOf(found)
        if (found.isEmpty()) {
            item(key = "nothing") {
                EmptyState(
                    R.drawable.ic_search,
                    stringResource(R.string.nothing_found),
                    animatedItem(),
                )
            }
        } else {
            group {
                row(key = "all") {
                    val count = positions.size
                    val selected = positions.count { it in current }
                    val hidden = current.size - selected
                    AllRow(
                        title =
                            stringResource(
                                if (isSearching) R.string.playlist_select_found
                                else R.string.select_all,
                            ),
                        chosen = selected,
                        count = count,
                        onToggle = { change { it.toggleAll(positions) } },
                        icon = R.drawable.ic_select_all,
                        text =
                            if (hidden == 0)
                                stringResource(R.string.selected_count, selected, count)
                            else {
                                stringResource(R.string.playlist_selected, selected, count, hidden)
                            },
                    )
                }
                if (!isSearching && newOnes != null) {
                    row(key = "new") {
                        ActionRow(
                            title = stringResource(R.string.playlist_select_new),
                            onClick = { change { newOnes } },
                            icon = R.drawable.ic_auto_awesome,
                        )
                    }
                }
                if (!isSearching && videos.available.size > MOST_WITHOUT_RANGE) {
                    row(key = "range") {
                        ActionRow(
                            title = stringResource(R.string.playlist_range),
                            onClick = { isRangeOpen = true },
                            icon = R.drawable.ic_format_list_numbered,
                        )
                    }
                }
            }
        }
        group {
            rows(found, key = ListedVideo::position) { video ->
                VideoRow(
                    video = video,
                    isChosen = video.position in current,
                    isSaved = video.position in saved,
                    onToggle = { change { it.toggle(video.position) } },
                )
            }
        }
        // They can be found while somebody is choosing, and above the videos they would move them
        // away from the finger.
        group {
            row(key = "images") {
                Arrival(images.takeIf { it > 0 }) { count ->
                    ActionRow(
                        title = addImagesText(count),
                        onClick = {
                            // What is chosen on this page stays chosen next to them.
                            change { it }
                            onAddImages()
                        },
                        icon = R.drawable.ic_image,
                    )
                }
            }
        }
    }

    if (isRangeOpen) {
        RangeDialog(
            videos = videos,
            chosen = current,
            onConfirm = { positions -> change { positions } },
            onDismiss = { isRangeOpen = false },
        )
    }
}

@Composable
private fun Header(title: String, videos: PlaylistVideos, modifier: Modifier = Modifier) {
    val count = videos.all.size
    val missing = count - videos.available.size
    val facts =
        listOfNotNull(
            videos.uploader,
            pluralStringResource(R.plurals.video_count, count, count),
            if (missing > 0) stringResource(R.string.playlist_missing_count, missing) else null,
        )
    Column(modifier.padding(start = 8.dp, end = 8.dp, bottom = 20.dp)) {
        if (title.isNotEmpty()) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = facts.joined(),
            modifier = Modifier.padding(top = 2.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun SearchField(query: TextFieldState, modifier: Modifier = Modifier) {
    val keyboard = LocalSoftwareKeyboardController.current
    TextInput(
        state = query,
        modifier = modifier,
        placeholder = stringResource(R.string.playlist_search),
        icon = R.drawable.ic_search,
        trailing =
            if (query.text.isEmpty()) null
            else {
                {
                    IconAction(
                        icon = R.drawable.ic_close,
                        label = stringResource(R.string.clear),
                        onClick = { query.clearText() },
                    )
                }
            },
        container = MaterialTheme.colorScheme.card,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { keyboard?.hide() },
    )
}

/** So many videos can be found by looking. */
private const val MOST_WITHOUT_SEARCH = 20

/** So many videos are ticked faster than two numbers are typed. */
private const val MOST_WITHOUT_RANGE = 5
