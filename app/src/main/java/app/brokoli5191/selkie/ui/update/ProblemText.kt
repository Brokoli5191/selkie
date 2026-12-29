package app.brokoli5191.selkie.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.update.UpdateProblem

/** @param server where the update should have come from */
@Composable
@ReadOnlyComposable
internal fun UpdateProblem.text(server: String): String =
    when (this) {
        UpdateProblem.Offline -> stringResource(R.string.update_problem_offline, server)
        UpdateProblem.Refused -> stringResource(R.string.update_problem_refused, server)
        UpdateProblem.Damaged -> stringResource(R.string.update_problem_damaged, server)
        UpdateProblem.PhoneFull -> stringResource(R.string.update_problem_full)
        is UpdateProblem.DoesNotStart ->
            stringResource(
                when (category) {
                    ErrorCategory.PythonDoesNotStart -> R.string.problem_python_set_up_again_msg
                    ErrorCategory.PythonStillDoesNotStart ->
                        R.string.problem_python_install_again_msg
                    else -> R.string.update_problem_does_not_start
                },
            )

        is UpdateProblem.Unknown -> stringResource(R.string.update_problem_unknown, message)
    }

/** Selkie and yt-dlp come from there. */
internal const val GITHUB = "GitHub"
