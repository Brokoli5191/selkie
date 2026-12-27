package app.brokoli5191.selkie.ui.onboarding

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.backup.rememberBackupPicker
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.Covered
import app.brokoli5191.selkie.ui.component.Emblem
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.ScreenFrame
import app.brokoli5191.selkie.ui.component.contentMargin
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.component.rememberOtherApps

/** The first page of all, shown only once. Nobody has to do anything on it but to go on. */
@Composable
fun WelcomeScreen(settings: Settings, onDone: () -> Unit, onRestore: (backup: Uri) -> Unit) {
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    WelcomePage(
        permissions = rememberPermissions(settings, apps),
        onStart = onDone,
        onRestore = rememberBackupPicker(apps, onRestore),
        snackbars = snackbars,
    )
}

@Composable
internal fun WelcomePage(
    permissions: List<Permission>,
    onStart: () -> Unit,
    onRestore: () -> Unit,
    snackbars: SnackbarHostState,
) {
    ScreenFrame(
        title = "",
        mainAction = { MainButton(stringResource(R.string.start), onStart) },
        snackbars = snackbars,
        bar = {},
    ) { insets ->
        val direction = LocalLayoutDirection.current
        val margin = contentMargin()
        // There is no bar at the top, so nothing may scroll behind the clock.
        val sides =
            Modifier.padding(
                start = insets.calculateStartPadding(direction) + margin,
                top = insets.calculateTopPadding(),
                end = insets.calculateEndPadding(direction) + margin,
            )
        val bottom = insets.calculateBottomPadding() + 24.dp
        if (isLowAndWide()) {
            Row(sides, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    introduction(emblemSize = 72.dp)
                }
                Covered(bottom = bottom) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = bottom),
                    ) {
                        decisions(permissions, onRestore)
                    }
                }
            }
        } else {
            Covered(bottom = bottom) {
                LazyColumn(sides, contentPadding = PaddingValues(top = 32.dp, bottom = bottom)) {
                    introduction(emblemSize = 96.dp)
                    decisions(permissions, onRestore)
                }
            }
        }
    }
}

/** A phone that lies on its side, as long as the letters leave enough room for two columns. */
@Composable
private fun isLowAndWide(): Boolean {
    val window = LocalWindowInfo.current.containerDpSize
    return window.height < 500.dp && window.width >= 520.dp * LocalDensity.current.fontScale
}

private fun LazyListScope.introduction(emblemSize: Dp) {
    item {
        Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 20.dp)) {
            Emblem(Modifier.size(emblemSize))
            Text(
                text = stringResource(R.string.selkie),
                modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.displaySmallEmphasized,
            )
            Text(
                text = stringResource(R.string.welcome_what),
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // One sentence looks odd with a single word on its last line.
                style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
            )
        }
    }
    item {
        Notice(
            text = stringResource(R.string.welcome_share_then),
            icon = R.drawable.ic_share,
            modifier = Modifier.padding(bottom = 20.dp),
            title = stringResource(R.string.welcome_share),
        )
    }
}

private fun LazyListScope.decisions(permissions: List<Permission>, onRestore: () -> Unit) {
    heading(R.string.welcome_permissions)
    group { rows(permissions, key = null) { PermissionRow(it) } }
    group {
        row {
            ActionRow(
                title = stringResource(R.string.restore_title),
                onClick = onRestore,
                text = stringResource(R.string.welcome_restore_desc),
                icon = R.drawable.ic_settings_backup_restore,
            )
        }
    }
}

@Composable
private fun RowPlace.PermissionRow(permission: Permission) {
    ActionRow(
        title = stringResource(permission.title),
        onClick = permission.onClick,
        text =
            stringResource(
                when (permission.answer) {
                    Permission.Answer.None -> permission.reason
                    Permission.Answer.Allowed -> R.string.welcome_allowed
                    Permission.Answer.Refused -> R.string.welcome_refused
                },
            ),
        icon = permission.icon,
        trailing =
            if (permission.answer == Permission.Answer.Allowed) {
                {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                null
            },
    )
}
