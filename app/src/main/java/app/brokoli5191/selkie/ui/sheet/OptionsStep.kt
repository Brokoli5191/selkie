package app.brokoli5191.selkie.ui.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.toMediaInfo
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.label
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.settings.Setting
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.Arrival
import app.brokoli5191.selkie.ui.component.ConnectedChoice
import app.brokoli5191.selkie.ui.component.MainSplitButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.PickerRow
import app.brokoli5191.selkie.ui.component.RowGroup
import app.brokoli5191.selkie.ui.component.RowGroupScope
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.foldUp
import app.brokoli5191.selkie.ui.component.heightMotion
import app.brokoli5191.selkie.ui.component.icon
import app.brokoli5191.selkie.ui.component.isLow
import app.brokoli5191.selkie.ui.component.unfold
import app.brokoli5191.selkie.ui.details.ErrorNotice
import app.brokoli5191.selkie.ui.details.icon
import app.brokoli5191.selkie.ui.format.length
import app.brokoli5191.selkie.ui.text.addImagesText
import app.brokoli5191.selkie.ui.text.announcement
import app.brokoli5191.selkie.ui.text.audioFormatText
import app.brokoli5191.selkie.ui.text.text
import app.brokoli5191.selkie.ui.text.videoFormatText
import app.brokoli5191.selkie.ui.theme.curves
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shows what is behind the links and asks what shall become of them.
 *
 * @param willFit whether the formats that yt-dlp has suggested are those it is going to take
 * @param isStorageClosed whether Android keeps Selkie from saving files
 * @param obstacle what the downloads are going to wait for, or null if they can begin
 * @param isSettingUp whether the answer takes longer because of the first start
 * @param canAskAgain whether Android asks once more about saving files
 * @param shortage what there is not enough room for
 */
@Composable
internal fun OptionsStep(
    state: SheetState,
    settings: Settings,
    templates: List<CommandTemplate>,
    willFit: Boolean,
    isStorageClosed: Boolean,
    actions: SheetActions,
    modifier: Modifier = Modifier,
    obstacle: TaskState.Reason? = null,
    isSettingUp: Boolean = false,
    canAskAgain: Boolean = false,
    shortage: Shortage? = null,
) {
    var showsMore by rememberSaveable { mutableStateOf(false) }
    // It is not saved, because whoever turns the phone wants to stay where they are.
    var follows by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(follows) {
        // The rows unfold at the end, so follow them until they are all there.
        if (follows) {
            withTimeoutOrNull(1.seconds) {
                snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) }
            }
        }
    }
    val isLow = isLow
    LaunchedEffect(isStorageClosed) {
        // Then the notice about it stands at the top, see SheetPage.
        if (isStorageClosed && isLow) scroll.scrollTo(0)
    }
    val isCommand = state.kind == DownloadKind.Command
    val failure = state.expectedFailure(obstacle)
    SheetPage(
        button = {
            StartButton(
                state = state,
                failure = failure,
                hasTemplate = templates.isNotEmpty(),
                showsMore = showsMore,
                onShowMore = {
                    showsMore = it
                    follows = it
                },
                actions = actions,
            )
        },
        modifier = modifier,
        scroll = scroll,
        notices = {
            StartNotice(isStorageClosed, canAskAgain, obstacle, actions)
            SpaceNotice(shortage, actions)
        },
    ) {
        val motion = curves
        val height = heightMotion<IntSize>()
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                fadeIn(motion.defaultEffectsSpec())
                    .togetherWith(fadeOut(motion.fastEffectsSpec()))
                    .using(SizeTransform { _, _ -> height })
            },
            // Of several links, all but one can be taken away.
            contentKey = { it.links.size == 1 },
        ) { shown ->
            val link = shown.links.singleOrNull()
            if (link == null) {
                Column { LinkList(shown, actions) }
            } else {
                LinkPreview(
                    link = link,
                    answer = shown.answer,
                    // Otherwise the main button does it.
                    onFix = if (failure == null) actions::fix else null,
                    missingConnection = shown.missingConnection(obstacle),
                    isSettingUp = isSettingUp,
                )
            }
        }
        val link = state.links.singleOrNull()
        // It comes and goes with the type, and nothing below it moves because of that.
        SavedHint(state.savedFile, actions::open, Modifier.padding(top = 16.dp))
        UnderWayHint(state.savedFile == null && state.isUnderWay, Modifier.padding(top = 16.dp))
        if (!isCommand) AboutImages(state, actions)

        val hasCommands = settings[Behavior.Commands] && templates.isNotEmpty()
        KindChoice(state, hasCommands, actions, Modifier.padding(top = 20.dp))
        RowGroup(Modifier.padding(top = 12.dp)) {
            if (isCommand) templateRow(settings, templates) else formatRow(state, settings, willFit)
            if (!isCommand && link != null && state.answer.isPost) {
                row(key = "videos") {
                    val post = (state.answer as Answer.Playlist).playlist
                    ActionRow(
                        title = stringResource(R.string.choose_videos),
                        onClick = actions::showPlaylist,
                        text =
                            state.chosenVideos?.let {
                                stringResource(R.string.selected_count, it.size, post.count)
                            },
                        icon = R.drawable.ic_playlist_play,
                    )
                }
            } else if (!isCommand && link != null && link.isInPlaylist && !state.isPlaylist) {
                row(key = "playlist") {
                    ActionRow(
                        title = stringResource(R.string.choose_from_playlist),
                        onClick = actions::showPlaylist,
                        icon = R.drawable.ic_playlist_play,
                    )
                }
            }
        }
        AnimatedVisibility(visible = showsMore, enter = unfold(), exit = foldUp()) {
            RowGroup(Modifier.padding(top = 12.dp)) { moreRows(state, settings, actions) }
        }
    }
}

/**
 * Why nothing is going to happen after a tap on the button. What helps is quiet, because the button
 * stands right below it.
 *
 * @param isStorageClosed whether Android keeps Selkie from saving files
 * @param canAskAgain whether Android asks once more about that
 * @param obstacle what the downloads are going to wait for
 */
@Composable
internal fun StartNotice(
    isStorageClosed: Boolean,
    canAskAgain: Boolean,
    obstacle: TaskState.Reason?,
    actions: SheetActions,
) {
    Arrival(isStorageClosed) {
        Notice(
            text = stringResource(R.string.storage_permission_missing),
            icon = R.drawable.ic_folder,
            modifier = Modifier.padding(bottom = 16.dp),
            kind = NoticeKind.Problem,
            quietAction = allowText(canAskAgain),
            onQuietAction = actions::allowStorage,
        )
    }
    Arrival(obstacle?.takeIf { it.consent != null && !isStorageClosed }) { reason ->
        Notice(
            text = stringResource(reason.announcement),
            icon = R.drawable.ic_wifi,
            modifier = Modifier.padding(bottom = 16.dp),
            quietAction = reason.consent?.let { stringResource(it.label) },
            onQuietAction = { reason.consent?.let(actions::allow) },
        )
    }
}

/**
 * What there is not enough room for. Nobody has to stop because of it: the size is only an
 * estimate, somebody can still make room, and there may be a smaller quality right next to it.
 */
@Composable
internal fun SpaceNotice(shortage: Shortage?, actions: SheetActions) {
    Arrival(shortage) {
        Notice(
            text = it.text(),
            icon = R.drawable.ic_hard_drive,
            modifier = Modifier.padding(bottom = 16.dp),
            quietAction = stringResource(R.string.free_up_space),
            onQuietAction = actions::openStorageSettings,
        )
    }
}

/** The post has more than what stands above. */
@Composable
private fun AboutImages(state: SheetState, actions: SheetActions) {
    Arrival((state.answer as? Answer.Media)?.withoutImages) { problem ->
        ErrorNotice(
            error = problem.error,
            details = problem.details,
            isNewest = problem.isNewest,
            onFix = actions::fix,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
    Arrival(state.withImages) { post ->
        RowGroup(Modifier.padding(top = 16.dp)) {
            row {
                ActionRow(
                    title = addImagesText(post.count(MediaType.Image)),
                    onClick = actions::showImages,
                    icon = R.drawable.ic_image,
                )
            }
        }
    }
}

/** What else the button does if the format of the settings is not the right one. */
private fun RowGroupScope.moreRows(state: SheetState, settings: Settings, actions: SheetActions) {
    val isCommand = state.kind == DownloadKind.Command
    if (!isCommand && state.links.size == 1 && state.answer !is Answer.Playlist) {
        row(key = "format") {
            val canBeCut = ((state.answer as? Answer.Media)?.info?.length ?: 0) > 1
            ActionRow(
                title = stringResource(R.string.choose_format),
                onClick = actions::showFormats,
                text = if (canBeCut) stringResource(R.string.choose_format_or_part) else null,
                icon = R.drawable.ic_tune,
            )
        }
    }
    if (state.kind == DownloadKind.Video) {
        switch(settings, Subtitles.IsOn, R.string.download_subtitles, R.drawable.ic_subtitles)
    }
    if (!isCommand) {
        switch(settings, Extras.SaveThumbnail, R.string.create_thumbnail, R.drawable.ic_image)
    }
    linkRows(settings, actions)
}

/** What can be done with every link. */
internal fun RowGroupScope.linkRows(settings: Settings, actions: SheetActions) {
    switch(settings, Connection.Cookies, R.string.use_logins, R.drawable.ic_cookie)
    row(key = "save") {
        ActionRow(
            title = stringResource(R.string.save_link),
            onClick = actions::saveForLater,
            icon = R.drawable.ic_bookmark,
        )
    }
}

private fun RowGroupScope.switch(
    settings: Settings,
    setting: Setting<Boolean>,
    title: Int,
    icon: Int,
) {
    row(key = title) {
        SwitchRow(
            title = stringResource(title),
            checked = settings[setting],
            onCheckedChange = { settings[setting] = it },
            icon = icon,
        )
    }
}

/** @param failure why the download would fail as well. Then this does what helps against it. */
@Composable
private fun StartButton(
    state: SheetState,
    failure: Answer.Failed?,
    hasTemplate: Boolean,
    showsMore: Boolean,
    onShowMore: (Boolean) -> Unit,
    actions: SheetActions,
) {
    val isCommand = state.kind == DownloadKind.Command
    val count = state.links.size
    val videos = state.chosenVideos?.size
    val remedy = failure?.nextStep
    MainSplitButton(
        text =
            when {
                isCommand -> stringResource(R.string.start)
                remedy != null -> stringResource(remedy.label)
                state.isPlaylist -> stringResource(R.string.choose_videos)
                count > 1 -> pluralStringResource(R.plurals.download_links, count, count)
                videos != null -> pluralStringResource(R.plurals.playlist_download, videos, videos)
                state.savedFile != null || state.isUnderWay ->
                    stringResource(R.string.download_again)

                else -> stringResource(R.string.download)
            },
        onClick = {
            when {
                remedy != null -> actions.fix(remedy)
                state.isPlaylist -> actions.showPlaylist()
                else -> actions.download()
            }
        },
        isOpen = showsMore,
        onOpenChange = onShowMore,
        moreLabel = stringResource(R.string.more_options),
        modifier = Modifier.fillMaxWidth(),
        icon =
            when {
                isCommand -> R.drawable.ic_play_arrow
                remedy != null -> remedy.icon
                state.isPlaylist -> R.drawable.ic_playlist_play
                else -> R.drawable.ic_download
            },
        enabled = if (isCommand) hasTemplate else failure == null || remedy != null,
    )
}

@Composable
private fun LinkList(state: SheetState, actions: SheetActions) {
    val links = state.links
    SheetTitle(pluralStringResource(R.plurals.links, links.size, links.size))
    val hidden = links.size - LINKS_IN_VIEW
    RowGroup {
        rows(links.take(LINKS_IN_VIEW), key = { it }) { link ->
            LinkRow(
                link = link,
                onClick = actions::editLinks,
                note =
                    if (state.isSaved(link)) stringResource(R.string.already_saved)
                    else if (state.isUnderWay(link)) stringResource(R.string.already_under_way)
                    else null,
                onRemove = { actions.remove(link) },
            )
        }
        row("edit") {
            ActionRow(
                title = stringResource(R.string.edit_links),
                onClick = actions::editLinks,
                text =
                    if (hidden > 0) pluralStringResource(R.plurals.more_links, hidden, hidden)
                    else null,
                icon = R.drawable.ic_edit,
            )
        }
    }
}

@Composable
private fun KindChoice(
    state: SheetState,
    hasCommands: Boolean,
    actions: SheetActions,
    modifier: Modifier,
) {
    val isSoundOnly = (state.answer as? Answer.Media)?.info?.isSoundOnly == true
    ConnectedChoice(
        options =
            DownloadKind.entries.filter {
                // The last one was a command, and the templates are still on their way.
                it != DownloadKind.Command || hasCommands || state.kind == it
            },
        selected = state.kind,
        onSelect = actions::choose,
        label = {
            stringResource(
                when (it) {
                    DownloadKind.Video -> R.string.video
                    DownloadKind.Audio -> R.string.audio
                    DownloadKind.Command -> R.string.command
                },
            )
        },
        modifier = modifier,
        icon = { it.type?.icon ?: R.drawable.ic_terminal },
        enabled = { it != DownloadKind.Video || !isSoundOnly },
    )
}

private fun RowGroupScope.formatRow(state: SheetState, settings: Settings, willFit: Boolean) {
    row(key = "format") {
        val isVideo = state.kind == DownloadKind.Video
        var isOpen by rememberSaveable { mutableStateOf(false) }
        val suggestion = (state.answer as? Answer.Media)?.takeIf { willFit }?.info?.toMediaInfo()
        ActionRow(
            title = stringResource(R.string.format),
            onClick = { isOpen = true },
            text =
                if (isVideo) videoFormatText(settings, suggestion)
                else audioFormatText(settings, suggestion),
            icon = R.drawable.ic_settings,
        )
        if (isOpen) {
            if (isVideo) VideoFormatDialog(settings, onDismiss = { isOpen = false })
            else AudioFormatDialog(settings, onDismiss = { isOpen = false })
        }
    }
}

private fun RowGroupScope.templateRow(settings: Settings, templates: List<CommandTemplate>) {
    val chosen = templates.chosen(settings) ?: return
    // It takes the place of the format.
    row(key = "format") {
        PickerRow(
            title = stringResource(R.string.template),
            options = templates,
            selected = chosen,
            onSelect = { settings[Behavior.Template] = it.id },
            label = { it.name },
            icon = R.drawable.ic_terminal,
            explanation = { it.template },
        )
    }
}

/** The single videos have to be chosen first, a playlist can be endless. */
private val SheetState.isPlaylist: Boolean
    get() = kind != DownloadKind.Command && answer is Answer.Playlist && !answer.isPost

private val Answer.isPost: Boolean
    get() = (this as? Answer.Playlist)?.playlist?.isPost == true

/** A video on YouTube that was opened from a playlist. */
private val String.isInPlaylist: Boolean
    get() = "list=" in substringAfter('?', "")

/** More of them would only be in the way. All of them can be edited as a text. */
internal const val LINKS_IN_VIEW = 20
