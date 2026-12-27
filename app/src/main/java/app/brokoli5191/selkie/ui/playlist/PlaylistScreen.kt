package app.brokoli5191.selkie.ui.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.inset

/** All videos of a playlist, to choose some of them. */
@Composable
fun PlaylistScreen(
    playlist: PlaylistResult,
    onDownload: (positions: List<Int>) -> Unit,
    onBack: () -> Unit,
) {
    val pictureWidth = with(LocalDensity.current) { PictureWidth.roundToPx() }
    val videos = remember(playlist, pictureWidth) { PlaylistVideos(playlist, pictureWidth) }
    // Whoever reads it does so in a row of the list, so a tap does not build the whole list again.
    var chosen by
        rememberSaveable(playlist, stateSaver = PositionsSaver) {
            mutableStateOf(videos.firstChoice)
        }
    val query = rememberTextFieldState()
    val found by remember(videos) { derivedStateOf { videos.search(query.text.toString()) } }
    var isRangeOpen by rememberSaveable { mutableStateOf(false) }

    Screen(
        title = stringResource(R.string.choose_videos),
        onBack = onBack,
        mainAction = {
            val count = chosen.size
            // The list would shine through a button that is off.
            val ground = if (count > 0) Color.Transparent else MaterialTheme.colorScheme.inset
            MainButton(
                text =
                    if (count == 0) stringResource(R.string.download)
                    else pluralStringResource(R.plurals.playlist_download, count, count),
                onClick = { onDownload(chosen.sorted()) },
                modifier =
                    // It could be as wide as the window, and then it would start outside of it.
                    Modifier.padding(start = 32.dp)
                        .background(ground, SelkieShapes.MainAction.shape),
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
            item(key = "empty") { EmptyState(stringResource(R.string.playlist_empty)) }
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
                EmptyState(stringResource(R.string.playlist_nothing_found), animatedItem())
            }
        } else {
            group {
                row(key = "all") {
                    AllRow(
                        title =
                            if (isSearching) R.string.playlist_select_found
                            else R.string.select_all,
                        chosen = chosen,
                        positions = positions,
                        onToggle = { chosen = chosen.toggleAll(positions) },
                    )
                }
                if (!isSearching && videos.available.size > MOST_WITHOUT_RANGE) {
                    row(key = "range") {
                        ActionRow(
                            title = stringResource(R.string.playlist_range),
                            onClick = { isRangeOpen = true },
                            text = stringResource(R.string.playlist_range_desc),
                        )
                    }
                }
            }
        }
        group {
            rows(found, key = ListedVideo::position) { video ->
                VideoRow(
                    video = video,
                    isChosen = video.position in chosen,
                    onToggle = { chosen = chosen.toggle(video.position) },
                )
            }
        }
    }

    if (isRangeOpen) {
        RangeDialog(
            videos = videos,
            chosen = chosen,
            onConfirm = { chosen = it },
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
            text = facts.joinToString(),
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

/**
 * Chooses everything at once, or nothing.
 *
 * @param positions of the videos that it is about
 */
@Composable
private fun RowPlace.AllRow(
    title: Int,
    chosen: Set<Int>,
    positions: Set<Int>,
    onToggle: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val state = chosen.stateOf(positions)
    val canChange = positions.isNotEmpty()
    ActionRow(
        title = stringResource(title),
        onClick = {
            haptics.performHapticFeedback(
                if (state == ToggleableState.On) HapticFeedbackType.ToggleOff
                else HapticFeedbackType.ToggleOn,
            )
            onToggle()
        },
        modifier =
            Modifier.semantics {
                role = Role.Checkbox
                toggleableState = state
            },
        text =
            stringResource(
                R.string.playlist_selected_count,
                positions.count { it in chosen },
                positions.size,
            ),
        enabled = canChange,
    ) {
        TriStateCheckbox(state, onClick = null, enabled = canChange)
    }
}

/** So many videos can be found by looking. */
private const val MOST_WITHOUT_SEARCH = 20

/** So many videos are ticked faster than two numbers are typed. */
private const val MOST_WITHOUT_RANGE = 5
