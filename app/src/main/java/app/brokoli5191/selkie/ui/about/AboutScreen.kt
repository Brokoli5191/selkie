package app.brokoli5191.selkie.ui.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.Emblem
import app.brokoli5191.selkie.ui.component.LeavesSelkie
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.group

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
        item { Name(Modifier.padding(bottom = 24.dp)) }
        group {
            row {
                PlainRow {
                    Column {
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
                ActionRow(
                    title = stringResource(R.string.about_version, version),
                    onClick = actions::copyVersions,
                    text = stringResource(R.string.about_version_desc),
                ) {
                    Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null)
                }
            }
            row {
                ActionRow(
                    title = stringResource(R.string.about_source_code),
                    onClick = actions::openSourceCode,
                    text = stringResource(R.string.about_on_github),
                    trailing = { LeavesSelkie() },
                )
            }
            row {
                ActionRow(
                    title = stringResource(R.string.about_report),
                    onClick = actions::reportProblem,
                    text = stringResource(R.string.about_on_github),
                    trailing = { LeavesSelkie() },
                )
            }
            row {
                ActionRow(
                    title = stringResource(R.string.about_license),
                    onClick = actions::openLicense,
                    text = stringResource(R.string.about_license_name),
                    trailing = { LeavesSelkie() },
                )
            }
            row {
                ActionRow(
                    title = stringResource(R.string.credits),
                    onClick = actions::openCredits,
                    text = stringResource(R.string.about_credits_desc),
                )
            }
        }
        group {
            row {
                TextRow(
                    title = stringResource(R.string.about_connections),
                    text = stringResource(R.string.about_connections_desc),
                )
            }
        }
    }
}

@Composable
private fun Name(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Emblem(Modifier.size(128.dp))
        Text(
            text = stringResource(R.string.selkie),
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}
