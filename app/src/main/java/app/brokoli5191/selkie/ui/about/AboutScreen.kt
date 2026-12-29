package app.brokoli5191.selkie.ui.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.LeavesSelkie
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.isLow
import app.brokoli5191.selkie.ui.component.rememberCopyMark
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.scene.Picture
import app.brokoli5191.selkie.ui.scene.Scene
import app.brokoli5191.selkie.ui.theme.RowGap

interface AboutActions {
    fun back()

    /** Copies what others need to know to find out what is wrong. */
    fun copyVersions()

    fun openSourceCode()

    fun reportProblem()

    fun openLicense()

    fun openCredits()
}

/** What Selkie is, where it comes from and where to find everything about it. */
@Composable
fun AboutScreen(
    version: String,
    actions: AboutActions,
    snackbars: SnackbarHostState = remember { SnackbarHostState() },
) {
    Screen(
        title = stringResource(R.string.about),
        onBack = actions::back,
        snackbars = snackbars,
    ) {
        item {
            val size =
                if (isLow) Modifier.height(140.dp).aspectRatio(16f / 9) else Modifier.fillMaxWidth()
            Scene(Picture.About, size.padding(bottom = RowGap))
        }
        group {
            row {
                PlainRow {
                    Column {
                        Text(
                            text = stringResource(R.string.selkie),
                            modifier = Modifier.padding(bottom = 8.dp),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(stringResource(R.string.about_fork))
                        Text(
                            stringResource(R.string.about_free_software),
                            Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
        group {
            row {
                val mark = rememberCopyMark()
                ActionRow(
                    title = stringResource(R.string.about_version, version),
                    icon = R.drawable.ic_info,
                    onClick = {
                        actions.copyVersions()
                        mark.copied()
                    },
                    text = stringResource(R.string.about_version_desc),
                ) {
                    LivelyIcon(mark.icon, interactions = null)
                }
            }
            row {
                ActionRow(
                    title = stringResource(R.string.about_source_code),
                    icon = R.drawable.ic_code,
                    onClick = actions::openSourceCode,
                    text = stringResource(R.string.about_on_github),
                    trailing = { LeavesSelkie() },
                )
            }
            row {
                ActionRow(
                    title = stringResource(R.string.about_report),
                    icon = R.drawable.ic_bug_report,
                    onClick = actions::reportProblem,
                    text = stringResource(R.string.about_on_github),
                    trailing = { LeavesSelkie() },
                )
            }
            row {
                ActionRow(
                    title = stringResource(R.string.about_license),
                    icon = R.drawable.ic_balance,
                    onClick = actions::openLicense,
                    text = stringResource(R.string.about_license_name),
                    trailing = { LeavesSelkie() },
                )
            }
            row {
                ActionRow(
                    title = stringResource(R.string.credits),
                    icon = R.drawable.ic_favorite,
                    onClick = actions::openCredits,
                )
            }
        }
        group {
            row {
                TextRow(
                    title = stringResource(R.string.about_connections),
                    icon = R.drawable.ic_shield,
                    text = stringResource(R.string.about_connections_desc),
                )
            }
        }
    }
}
