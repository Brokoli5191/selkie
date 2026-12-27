package app.brokoli5191.selkie.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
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
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.Emblem
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.contentMargin
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.theme.screen

/** The first page of all, shown only once. Nobody has to do anything on it but to go on. */
@Composable
fun WelcomeScreen(settings: Settings, onDone: () -> Unit) {
    val snackbars = remember { SnackbarHostState() }
    val permissions = rememberPermissions(settings, rememberOtherApps(snackbars))
    WelcomePage(permissions, onStart = onDone, snackbars)
}

@Composable
internal fun WelcomePage(
    permissions: List<Permission>,
    onStart: () -> Unit,
    snackbars: SnackbarHostState,
) {
    Scaffold(
        floatingActionButton = { MainButton(stringResource(R.string.start), onStart) },
        snackbarHost = { SnackbarHost(snackbars) },
        containerColor = MaterialTheme.colorScheme.screen,
        contentWindowInsets = WindowInsets.safeDrawing,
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
        // The last row has to come out from behind the button.
        val bottom = insets.calculateBottomPadding() + 104.dp
        if (isLowAndWide()) {
            Row(sides, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = insets.calculateBottomPadding() + 8.dp),
                ) {
                    introduction(emblemSize = 72.dp)
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottom)) {
                    decisions(permissions)
                }
            }
        } else {
            LazyColumn(sides, contentPadding = PaddingValues(top = 32.dp, bottom = bottom)) {
                introduction(emblemSize = 96.dp)
                decisions(permissions)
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

private fun LazyListScope.decisions(permissions: List<Permission>) {
    heading(R.string.welcome_permissions)
    group { rows(permissions, key = null) { PermissionRow(it) } }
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
