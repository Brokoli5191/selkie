package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.SdCardProblem
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.RowGroup
import app.brokoli5191.selkie.ui.sheet.allowText

/** What helps against folders that do not work. */
interface FolderFixes {
    /** Asks for a folder with the file picker of Android. */
    fun choose(use: FolderUse)

    /** The same as [choose] for the folder that everything goes to. */
    fun chooseOnSdCard()

    fun forgetRefused()

    /** Leads to the page of Android where somebody can allow this. */
    fun allowAllFiles()
}

/** Says that nothing can be saved in a folder that is in use. */
@Composable
internal fun FolderNotice(
    use: FolderUse,
    folder: String,
    problem: FolderProblem,
    actions: FolderFixes,
    modifier: Modifier = Modifier,
) {
    // Commands write files that belong nowhere else, so another folder is the smaller step.
    val asksForAccess = problem.endsWithFullAccess && use != FolderUse.Commands
    Notice(
        text = stringResource(problem.explanation(use)),
        icon = R.drawable.ic_folder,
        modifier = modifier,
        title = stringResource(R.string.folder_cannot_save_in, folder),
        kind = NoticeKind.Problem,
        action =
            stringResource(
                if (asksForAccess) R.string.folder_allow_all_files
                else R.string.folder_choose_another,
            ),
        onAction = { if (asksForAccess) actions.allowAllFiles() else actions.choose(use) },
    )
}

@Composable
internal fun SdCardNotice(
    problem: SdCardProblem,
    onChoose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Notice(
        text = stringResource(problem.explanation),
        icon = R.drawable.ic_sd_card,
        modifier = modifier,
        title = stringResource(R.string.folder_sd_card_problem),
        kind = NoticeKind.Problem,
        action = stringResource(R.string.folder_choose_on_sd_card),
        onAction = onChoose,
    )
}

/** Only for versions of Android that ask whether an app may save files at all. */
@Composable
internal fun PermissionNotice(
    canAskAgain: Boolean,
    onAllow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Notice(
        text = stringResource(R.string.storage_permission_missing),
        icon = R.drawable.ic_folder,
        modifier = modifier,
        kind = NoticeKind.Problem,
        action = allowText(canAskAgain),
        onAction = onAllow,
    )
}

/** Says why a folder cannot be used that was chosen just now, and what can be done. */
@Composable
internal fun RefusedFolderDialog(refused: RefusedFolder, folder: String?, actions: FolderFixes) {
    CardDialog(
        title =
            if (folder == null) stringResource(R.string.folder_cannot_save)
            else stringResource(R.string.folder_cannot_save_in, folder),
        onDismiss = actions::forgetRefused,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(refused.problem.explanation(refused.use)))
            RowGroup(Modifier.padding(top = 20.dp)) {
                row {
                    ActionRow(
                        title = stringResource(R.string.folder_choose_another),
                        onClick = {
                            actions.forgetRefused()
                            actions.choose(refused.use)
                        },
                        icon = R.drawable.ic_folder,
                    )
                }
                if (refused.problem.endsWithFullAccess) {
                    row {
                        ActionRow(
                            title = stringResource(R.string.folder_allow_all_files),
                            onClick = actions::allowAllFiles,
                            icon = R.drawable.ic_settings,
                        )
                    }
                }
            }
        }
    }
}

@get:StringRes
internal val SdCardProblem.explanation: Int
    get() =
        when (this) {
            SdCardProblem.NotAllowed -> R.string.folder_sd_card_forgotten
            SdCardProblem.Missing -> R.string.folder_sd_card_missing
        }

private val FolderProblem.endsWithFullAccess: Boolean
    get() = this == FolderProblem.NotAllowed || this == FolderProblem.NoSubtitles

@StringRes
internal fun FolderProblem.explanation(use: FolderUse): Int =
    when (this) {
        FolderProblem.WithoutPath -> R.string.folder_without_path
        FolderProblem.NotAllowed ->
            when (use) {
                FolderUse.Videos -> R.string.folder_closed_for_videos
                FolderUse.Audio -> R.string.folder_closed_for_audio
                FolderUse.Images -> R.string.folder_closed_for_images
                FolderUse.Commands -> R.string.folder_closed_for_commands
            }
        FolderProblem.NoSubtitles -> R.string.folder_closed_for_subtitles
        FolderProblem.OnSdCard -> R.string.folder_not_supported
        FolderProblem.Missing -> R.string.folder_missing
        FolderProblem.Unwritable -> R.string.folder_unwritable
    }
