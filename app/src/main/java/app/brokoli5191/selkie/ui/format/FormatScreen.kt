package app.brokoli5191.selkie.ui.format

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.text.sizeText
import app.brokoli5191.selkie.ui.text.text

/**
 * All formats of a video, to pick some by hand.
 *
 * @param kind what was chosen on the sheet before
 * @param willFit whether the formats that yt-dlp has suggested are those it is going to take
 * @param shortageOf what there is not enough room for
 */
@Composable
fun FormatScreen(
    info: VideoInfo,
    kind: DownloadKind,
    settings: Settings,
    onDownload: (FormatChoice) -> Unit,
    onBack: () -> Unit,
    willFit: Boolean = true,
    shortageOf: (FormatChoice) -> Shortage? = { null },
) {
    val offer = remember(info, kind, willFit) { OfferedFormats(info, kind, willFit) }
    val labels = rememberFormatLabels()
    val groups =
        remember(offer, labels) {
            if (offer.hasChoice) offer.groups.map { FormatGroup(it, labels) } else emptyList()
        }
    val subtitles = rememberSubtitles(info, settings)

    var draft by
        rememberSaveable(stateSaver = FormatDraft.Saver) {
            mutableStateOf(FormatDraft(languages = subtitles.usualCodes))
        }
    var openGroups by rememberSaveable { mutableStateOf(emptySet<FormatParts>()) }
    // Each of them stays in view after a tap has taken it away, so a second tap can bring it back.
    var pickedLanguages by rememberSaveable { mutableStateOf(draft.languages) }
    var dialog by rememberSaveable { mutableStateOf<FormatDialog?>(null) }

    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val chosen = draft.chosenFrom(offer)
    val shortage = shortageOf(draft.toChoice(info, offer, subtitles.all))?.text()

    Screen(
        title = stringResource(R.string.format_selection),
        onBack = onBack,
        mainAction = {
            val size = draft.sizeFrom(offer, info)
            val text =
                if (draft.isEstimateFrom(offer, info)) R.string.format_download_about
                else R.string.format_download_size
            MainButton(
                text =
                    if (size == null) stringResource(R.string.download)
                    else stringResource(text, sizeText(size)),
                onClick = {
                    if (draft.remembersLanguages) {
                        val named = settings[Subtitles.Languages]
                        settings.remember(subtitles.toRemember(draft.languages, named))
                    }
                    onDownload(draft.toChoice(info, offer, subtitles.all))
                },
                icon = R.drawable.ic_download,
            )
        },
        snackbars = snackbars,
    ) {
        item(key = "header") {
            FormatHeader(
                info = info,
                title = draft.title.ifEmpty { info.title },
                onRename = { dialog = FormatDialog.Title },
                onOpenPicture = apps::openPage,
                modifier = animatedItem(),
            )
        }
        suggestion(
            label =
                offer.suggestion?.let {
                    val hasSubtitles = draft.languages.isNotEmpty()
                    labels.ofSuggestion(it, info, kind, settings, hasSubtitles)
                },
            kind = kind,
            settings = settings,
            isChosen = draft.formats == null,
            canBeLeft = offer.hasChoice,
            shortage = shortage.takeIf { draft.formats == null },
            onChoose = { draft = draft.copy(formats = null) },
        )
        groups.forEach { group ->
            formatGroup(
                group = group,
                hint = offer.hintFor(group.parts, chosen),
                chosen = chosen,
                isPicked = draft.formats != null,
                shortage = shortage,
                isOpen = group.parts in openGroups,
                onOpen = { openGroups += group.parts },
                onChoose = { draft = draft.choose(it, offer) },
                onLeaveOut =
                    { draft = draft.leaveOutVideo(offer) }.takeIf {
                        group.parts == FormatParts.VideoOnly && offer.hasSounds
                    },
                onShareAddress = apps::shareText,
            )
        }
        subtitleRows(
            subtitles = subtitles,
            inView = subtitles.inView(pickedLanguages),
            draft = draft,
            onChange = { draft = it },
            onShowAll = { dialog = FormatDialog.Languages },
        )
        moreRows(
            info = info,
            draft = draft,
            onChange = { draft = it },
            onEnterTimes = { dialog = it },
            addresses = chosen?.formats.orEmpty().mapNotNull { it.address },
            onShare = apps::shareText,
        )
    }

    when (val open = dialog) {
        null -> Unit
        FormatDialog.Title ->
            TitleDialog(
                info = info,
                title = draft.title,
                onConfirm = { draft = draft.rename(it, info) },
                onDismiss = { dialog = null },
            )

        FormatDialog.Languages ->
            LanguageDialog(
                subtitles = subtitles,
                chosen = draft.languages,
                onConfirm = {
                    draft = draft.copy(languages = it)
                    pickedLanguages = it
                },
                onDismiss = { dialog = null },
            )

        FormatDialog.Start,
        FormatDialog.End ->
            draft.clip?.let { clip ->
                ClipDialog(
                    clip = clip,
                    length = info.length,
                    startsAtEnd = open == FormatDialog.End,
                    onConfirm = { draft = draft.copy(clip = it) },
                    onDismiss = { dialog = null },
                )
            }
    }
}

/** What lies above the page. */
internal enum class FormatDialog {
    Title,
    Languages,
    /** The times of a clip. The name says which one was tapped. */
    Start,
    End,
}

@Composable
private fun rememberSubtitles(info: VideoInfo, settings: Settings): OfferedSubtitles {
    val configuration = LocalConfiguration.current
    val resources = LocalResources.current
    return remember(info, configuration, resources) {
        val languages = info.subtitleLanguages()
        val locales = List(configuration.locales.size()) { configuration.locales[it] }
        OfferedSubtitles(
            languages = languages,
            usual = languages.askedFor(settings),
            spoken = locales.map { it.language },
            locale = locales.first(),
            textOf = { id, argument -> resources.getString(id, argument) },
        )
    }
}
