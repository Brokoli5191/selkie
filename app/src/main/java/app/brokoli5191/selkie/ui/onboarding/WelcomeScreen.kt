package app.brokoli5191.selkie.ui.onboarding

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.backup.rememberBackupPicker
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ChoiceRow
import app.brokoli5191.selkie.ui.component.Covered
import app.brokoli5191.selkie.ui.component.Entrance
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.ScreenFrame
import app.brokoli5191.selkie.ui.component.contentMargin
import app.brokoli5191.selkie.ui.component.entering
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.component.hiddenEnds
import app.brokoli5191.selkie.ui.component.isLow
import app.brokoli5191.selkie.ui.component.rememberEntrance
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.component.roundEnds
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.scene.Picture
import app.brokoli5191.selkie.ui.scene.Scene
import app.brokoli5191.selkie.ui.sheet.explanation
import app.brokoli5191.selkie.ui.sheet.title
import app.brokoli5191.selkie.ui.theme.balanced
import app.brokoli5191.selkie.ui.theme.screen

/** The first page of all, shown only once. Nobody has to do anything on it but to go on. */
@Composable
fun WelcomeScreen(settings: Settings, onDone: () -> Unit, onRestore: (backup: Uri) -> Unit) {
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    WelcomePage(
        videoFormat = settings[Formats.Video],
        onVideoFormat = { settings[Formats.Video] = it },
        permissions = rememberPermissions(settings, apps),
        onStart = onDone,
        onRestore = rememberBackupPicker(apps, onRestore),
        snackbars = snackbars,
    )
}

@Composable
internal fun WelcomePage(
    videoFormat: VideoFormat,
    onVideoFormat: (VideoFormat) -> Unit,
    permissions: List<Permission>,
    onStart: () -> Unit,
    onRestore: () -> Unit,
    snackbars: SnackbarHostState,
) {
    val entrance = rememberEntrance()
    val decisions: LazyListScope.() -> Unit = {
        videoQuestion(videoFormat, onVideoFormat, entrance, place = 2)
        permissions(permissions, entrance, place = 5)
        backup(onRestore, entrance, place = 6 + permissions.size)
    }
    val start: @Composable (isWide: Boolean) -> Unit = { isWide ->
        MainButton(
            text = stringResource(R.string.welcome_start),
            onClick = onStart,
            icon = R.drawable.ic_play_arrow,
            isWide = isWide,
        )
    }
    // A bar below the list would leave too little of a phone that lies on its side. There, the
    // button
    // stands below the picture if that has a column of its own, and otherwise it lies on the list.
    val isLow = isLow
    val hasColumns = isLowAndWide()
    ScreenFrame(
        title = "",
        mainAction = if (isLow && !hasColumns) ({ start(false) }) else null,
        dock = if (isLow || hasColumns) null else ({ start(true) }),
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
        if (hasColumns) {
            Row(sides, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = bottom),
                ) {
                    introduction(entrance)
                    item { Box(Modifier.entering(entrance, 2)) { start(true) } }
                }
                Covered(bottom = bottom) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = bottom),
                        content = decisions,
                    )
                }
            }
        } else {
            Covered(bottom = bottom) {
                val list = rememberLazyListState()
                LazyColumn(
                    modifier = sides.roundEnds(list.hiddenEnds, MaterialTheme.colorScheme.screen),
                    state = list,
                    contentPadding = PaddingValues(top = 8.dp, bottom = bottom),
                ) {
                    introduction(entrance)
                    decisions()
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

private fun LazyListScope.introduction(entrance: Entrance) {
    item {
        val size =
            if (isLow) Modifier.height(120.dp).aspectRatio(16f / 9) else Modifier.fillMaxWidth()
        Scene(Picture.Welcome, Modifier.entering(entrance, 0).then(size))
    }
    item {
        Column(Modifier.entering(entrance, 1).padding(horizontal = 8.dp, vertical = 16.dp)) {
            Text(
                text = stringResource(R.string.selkie),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.displaySmallEmphasized,
            )
            Text(
                text = stringResource(R.string.welcome_what),
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge.balanced(),
            )
        }
    }
}

/** Nobody has to answer it, because one of the two is always chosen. */
private fun LazyListScope.videoQuestion(
    selected: VideoFormat,
    onSelect: (VideoFormat) -> Unit,
    entrance: Entrance,
    place: Int,
) {
    val formats = listOf(VideoFormat.Quality, VideoFormat.Compatible)
    heading(R.string.welcome_videos, Modifier.entering(entrance, place))
    group {
        rows(formats, key = null) {
            ChoiceRow(
                title = stringResource(it.title),
                selected = it == selected,
                onClick = { onSelect(it) },
                modifier = Modifier.entering(entrance, place + 1 + formats.indexOf(it)),
                text = stringResource(it.explanation),
            )
        }
    }
}

private fun LazyListScope.permissions(
    permissions: List<Permission>,
    entrance: Entrance,
    place: Int,
) {
    heading(R.string.welcome_permissions, Modifier.entering(entrance, place))
    group {
        rows(permissions, key = null) {
            PermissionRow(
                it,
                Modifier.entering(entrance, place + 1 + permissions.indexOf(it)),
            )
        }
    }
}

private fun LazyListScope.backup(onRestore: () -> Unit, entrance: Entrance, place: Int) = group {
    row {
        ActionRow(
            title = stringResource(R.string.restore_title),
            onClick = onRestore,
            modifier = Modifier.entering(entrance, place),
            text = stringResource(R.string.restore_from_file),
            icon = R.drawable.ic_settings_backup_restore,
        )
    }
}

@Composable
private fun RowPlace.PermissionRow(permission: Permission, modifier: Modifier) {
    val isAllowed = permission.answer == Permission.Answer.Allowed
    // The check mark is drawn when Android has just said yes, and not when the row comes back.
    var isNews by remember { mutableStateOf(!isAllowed) }
    LaunchedEffect(isAllowed) { if (!isAllowed) isNews = true }
    ActionRow(
        title = stringResource(permission.title),
        onClick = permission.onClick,
        modifier = modifier,
        text =
            stringResource(
                when (permission.answer) {
                    Permission.Answer.None -> permission.reason
                    Permission.Answer.Allowed -> R.string.allowed
                    Permission.Answer.Refused -> R.string.not_allowed
                },
            ),
        icon = permission.icon,
        trailing =
            if (isAllowed) {
                {
                    LivelyIcon(
                        icon = R.drawable.ic_check,
                        interactions = null,
                        tint = MaterialTheme.colorScheme.primary,
                        isNew = isNews,
                    )
                }
            } else {
                null
            },
    )
}
