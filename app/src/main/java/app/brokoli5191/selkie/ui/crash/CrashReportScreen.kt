package app.brokoli5191.selkie.ui.crash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.crash.issueAddress
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.LeavesSelkie
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.countsEveryTap
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.rememberCopyMark
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.codeBlock

/** Shown after a crash. Most people only want to go on, the others can do something about it. */
@Composable
fun CrashReportScreen(report: String, onStartAgain: () -> Unit) {
    val snackbars = remember { SnackbarHostState() }
    val otherApps = rememberOtherApps(snackbars)
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Screen(
        title = stringResource(R.string.crash_title),
        subtitle = stringResource(R.string.crash_what_now),
        mainAction = {
            MainButton(
                text = stringResource(R.string.crash_start_again),
                onClick = onStartAgain,
                icon = R.drawable.ic_restart_alt,
            )
        },
        snackbars = snackbars,
    ) {
        group {
            row {
                ActionRow(
                    title = stringResource(R.string.crash_report_on_github),
                    onClick = { otherApps.openPage(issueAddress(report)) },
                    icon = R.drawable.ic_bug_report,
                    trailing = { LeavesSelkie() },
                )
            }
            row {
                val mark = rememberCopyMark()
                ActionRow(
                    title = stringResource(R.string.copy_error_report),
                    onClick = {
                        otherApps.copy(report, R.string.error_copied)
                        mark.copied()
                    },
                    icon = mark.icon,
                )
            }
            row {
                ActionRow(
                    title =
                        stringResource(
                            if (isOpen) R.string.crash_hide_report else R.string.crash_show_report,
                        ),
                    onClick = { isOpen = !isOpen },
                    icon = R.drawable.ic_article,
                    trailing = { FoldArrow(isOpen) },
                )
            }
        }
        item {
            val motion = MaterialTheme.motionScheme
            AnimatedVisibility(
                visible = isOpen,
                enter =
                    expandVertically(motion.defaultSpatialSpec()) +
                        fadeIn(motion.defaultEffectsSpec()),
                exit =
                    shrinkVertically(motion.defaultSpatialSpec()) +
                        fadeOut(motion.fastEffectsSpec()),
            ) {
                ReportText(report)
            }
        }
    }
}

@Composable
private fun FoldArrow(isOpen: Boolean) {
    val turn by
        animateFloatAsState(
            targetValue = if (isOpen) 180f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        )
    Icon(
        painterResource(R.drawable.ic_keyboard_arrow_down),
        contentDescription = null,
        modifier = Modifier.graphicsLayer { rotationZ = turn },
    )
}

@Composable
private fun ReportText(report: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SelkieShapes.Card,
        color = MaterialTheme.colorScheme.card,
    ) {
        SelectionContainer(Modifier.countsEveryTap()) {
            Text(
                // The long names would leave what is in front of them alone on a line.
                text = report.replace("\tat ", "\u00A0\u00A0at\u00A0"),
                modifier = Modifier.padding(20.dp),
                style =
                    MaterialTheme.typography.bodySmall
                        .codeBlock()
                        .copy(
                            lineBreak = LineBreak.Simple,
                            textIndent = TextIndent(restLine = 16.sp),
                        ),
            )
        }
    }
}
