package app.brokoli5191.selkie.ui.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.details.EntryDetails
import app.brokoli5191.selkie.ui.details.RemoveDialog
import app.brokoli5191.selkie.ui.details.TaskDetails
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.update.AppUpdateState
import app.brokoli5191.selkie.ui.update.current
import app.brokoli5191.selkie.ui.update.outdated
import app.brokoli5191.selkie.update.AppUpdates.Apk
import org.junit.Test

class HomeScreenshots(look: Look) : ScreenshotTest(look) {
    private val progress = Progress(fraction = 0.64f, bytesPerSecond = 3_400_000, secondsLeft = 95)

    private fun home(
        name: String,
        tasks: List<Task> = emptyList(),
        history: List<HistoryEntry> = emptyList(),
        withoutFiles: Set<String> = emptySet(),
        app: AppUpdateState = current,
    ) =
        photograph("home/$name") {
            HomeScreen(
                state =
                    HomeState(
                        sections = homeSections(tasks, history),
                        isEmpty = tasks.isEmpty() && history.isEmpty(),
                        withoutFiles = withoutFiles,
                    ),
                progressOf = { progress },
                app = app,
                canInstall = true,
                actions = nobody<HomeActions>(),
                snackbars = SnackbarHostState(),
            )
        }

    @Test
    fun home() =
        home(
            "home",
            tasks = listOf(Samples.running, Samples.failed) + Samples.waiting,
            history = Samples.done,
        )

    @Test fun empty() = home("empty")

    @Test
    fun busy() {
        val running =
            listOf("How sea caves are made", "Lighthouse keepers", "Tidal clocks").map {
                Samples.task(it, "Coast and Tide", TaskState.Downloading)
            }
        val waiting = (1..7).map { Samples.task("Lesson $it of twelve", "Dutch for sailors") }
        home("busy", tasks = running + waiting)
    }

    @Test fun `there is a new version`() = home("update", history = Samples.done, app = outdated())

    @Test
    fun `the new version is on its way`() =
        home("update_loading", listOf(Samples.running), app = outdated(Apk.Loading(percent = 42)))

    @Test
    fun failures() {
        val categories =
            listOf(
                ErrorCategory.LoginRequired,
                ErrorCategory.ExtractorBroken,
                ErrorCategory.Network,
                ErrorCategory.StorageFull,
                ErrorCategory.Drm,
                ErrorCategory.Unknown,
            )
        val waiting =
            Samples.task(
                title = "Tidal clocks",
                uploader = "Coast and Tide",
                state = TaskState.Updating(Samples.failure.error, isWaiting = true),
            )
        home(
            "failures",
            tasks =
                categories.mapIndexed { index, category ->
                    val state = TaskState.Failed(Samples.error(category))
                    Samples.task("Lesson ${index + 1} of twelve", "Dutch for sailors", state)
                } + waiting,
        )
    }

    @Test
    fun updating() {
        val state = TaskState.Updating(Samples.failure.error)
        photograph("home/updating") {
            HomeScreen(
                state =
                    HomeState(
                        homeSections(listOf(Samples.running.copy(state = state)), Samples.done),
                    ),
                progressOf = { null },
                app = current,
                canInstall = true,
                actions = nobody<HomeActions>(),
                snackbars = SnackbarHostState(),
            )
        }
    }

    @Test fun done() = home("done", history = Samples.done, withoutFiles = setOf("entry 1"))

    @Test
    fun entry() =
        photograph("home/entry") {
            Sheet(onClosed = {}) { sheet ->
                EntryDetails(
                    entry = Samples.done.first().copy(finishedAt = 1_798_360_860_000),
                    isFileGone = false,
                    actions = nobody(),
                    sheet = sheet,
                )
            }
        }

    @Test
    fun incomplete() =
        photograph("home/incomplete") {
            Sheet(onClosed = {}) { sheet ->
                EntryDetails(
                    entry = Samples.done[2].copy(finishedAt = 1_798_360_860_000, missing = 2),
                    isFileGone = false,
                    actions = nobody(),
                    sheet = sheet,
                )
            }
        }

    private fun details(name: String, category: ErrorCategory) {
        val task = Samples.failed.copy(state = TaskState.Failed(Samples.error(category)))
        photograph("home/$name") {
            Sheet(onClosed = {}) { sheet -> TaskDetails(task, nobody(), sheet) }
        }
    }

    @Test fun failure() = details("failure", ErrorCategory.StorageFull)

    @Test fun drm() = details("drm", ErrorCategory.Drm)

    @Test
    fun remove() =
        photograph("home/remove") {
            RemoveDialog(
                fileCount = 4,
                size = 12_400_000,
                onConfirm = {},
                onDismiss = {},
                text = stringResource(R.string.remove_download_msg),
            )
        }
}
