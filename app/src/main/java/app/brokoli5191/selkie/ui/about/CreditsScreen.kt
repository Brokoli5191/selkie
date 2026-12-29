package app.brokoli5191.selkie.ui.about

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.LeavesSelkie
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading

/** Everybody whose work is in Selkie. A tap opens the website of a project. */
@Composable
fun CreditsScreen(
    onBack: () -> Unit,
    onOpen: (url: String) -> Unit,
    snackbars: SnackbarHostState = remember { SnackbarHostState() },
) {
    var showsAll by rememberSaveable { mutableStateOf(false) }
    Screen(
        title = stringResource(R.string.credits),
        onBack = onBack,
        snackbars = snackbars,
    ) {
        heading(R.string.credits_origin)
        group { row { CreditRow(Credits.origin, onOpen) } }
        heading(R.string.credits_programs)
        group { Credits.programs.forEach { row { CreditRow(it, onOpen) } } }
        heading(R.string.credits_optional)
        group {
            row {
                CreditRow(
                    credit = Credits.galleryDl,
                    onOpen = onOpen,
                    text = stringResource(R.string.credits_separate, Credits.galleryDl.license),
                )
            }
        }
        heading(R.string.credits_libraries)
        group { Credits.libraries.forEach { row { CreditRow(it, onOpen) } } }
        heading(R.string.credits_colors)
        group { Credits.colorsAndIcons.forEach { row { CreditRow(it, onOpen) } } }
        heading(R.string.credits_inside)
        group {
            if (showsAll) {
                Credits.insidePrograms.forEach { row(it.name) { CreditRow(it, onOpen) } }
            } else {
                row("show all") {
                    ActionRow(
                        title =
                            stringResource(
                                R.string.credits_show_all,
                                Credits.insidePrograms.size,
                            ),
                        onClick = { showsAll = true },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowPlace.CreditRow(
    credit: Credit,
    onOpen: (url: String) -> Unit,
    text: String = credit.license,
) =
    ActionRow(
        title = credit.name,
        onClick = { onOpen(credit.url) },
        text = text,
        trailing = { LeavesSelkie() },
    )
