package app.brokoli5191.selkie.ui.backup

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.BackupSummary
import app.brokoli5191.selkie.ui.component.Tint

@get:StringRes
internal val BackupPart.title: Int
    get() =
        when (this) {
            BackupPart.Settings -> R.string.backup_settings
            BackupPart.Commands -> R.string.commands
            BackupPart.Links -> R.string.saved_urls
            BackupPart.History -> R.string.backup_history
            BackupPart.Logins -> R.string.backup_logins
        }

@get:DrawableRes
internal val BackupPart.icon: Int
    get() =
        when (this) {
            BackupPart.Settings -> R.drawable.ic_settings
            BackupPart.Commands -> R.drawable.ic_terminal
            BackupPart.Links -> R.drawable.ic_bookmark
            BackupPart.History -> R.drawable.ic_history
            BackupPart.Logins -> R.drawable.ic_login
        }

internal val BackupPart.tint: Tint
    get() = Tint.entries[ordinal % Tint.entries.size]

/** How much there is of a part, or null if there is nothing to count. */
@Composable
@ReadOnlyComposable
internal fun BackupSummary.text(part: BackupPart): String? =
    when (part) {
        BackupPart.Settings -> null
        BackupPart.Commands -> commandsText()
        BackupPart.Links -> pluralStringResource(R.plurals.links, links, links)
        BackupPart.History ->
            if (downloads == 0 && archived > 0) {
                val entries = pluralStringResource(R.plurals.archive_count, archived, archived)
                stringResource(R.string.backup_only_archive, entries)
            } else {
                pluralStringResource(R.plurals.backup_downloads, downloads, downloads)
            }

        BackupPart.Logins -> pluralStringResource(R.plurals.backup_websites, websites, websites)
    }

@Composable
@ReadOnlyComposable
internal fun BackupSummary.commandsText(): String {
    val counts =
        listOfNotNull(
            pluralStringResource(R.plurals.command_template_count, templates, templates).takeIf {
                templates > 0
            },
            pluralStringResource(R.plurals.command_shortcut_count, shortcuts, shortcuts).takeIf {
                shortcuts > 0
            },
        )
    return when (counts.size) {
        2 -> stringResource(R.string.backup_two_things, counts[0], counts[1])
        else -> counts.firstOrNull().orEmpty()
    }
}

/** For example "December 27, 2026, 9:14 PM". */
@Composable
@ReadOnlyComposable
internal fun momentText(time: Long): String =
    DateUtils.formatDateTime(
        LocalContext.current,
        time,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
    )
