package app.brokoli5191.selkie.ui.home

import androidx.compose.material3.SnackbarHostState
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.WebsiteBreak
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.details.EntryDetails
import app.brokoli5191.selkie.ui.details.Recorded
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
        progress: Progress? = this.progress,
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
        // The longer the time is, the less space there is for it beside the number.
        home("busy", running + waiting, progress = progress.copy(secondsLeft = 4_800))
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
    fun waiting() =
        waiting(
            "waiting",
            TaskState.Reason.Offline,
            TaskState.Reason.MobileData,
            TaskState.Reason.NoAnswer,
        )

    /** The phone is in a Wi-Fi, and yet nothing begins. */
    @Test
    fun waitingInWifi() =
        waiting(
            "waiting_in_wifi",
            TaskState.Reason.MeteredWifi,
            TaskState.Reason.MeteredVpn,
            TaskState.Reason.WifiLogin,
            TaskState.Reason.WifiLoginOrMobileData,
        )

    private fun waiting(name: String, vararg reasons: TaskState.Reason) =
        home(
            name,
            reasons.mapIndexed { index, reason ->
                val state = TaskState.WaitingForNetwork(reason)
                Samples.task("Lesson ${index + 1} of twelve", "Dutch for sailors", state)
            },
        )

    /** A film and a series do not fit any more, but a song does. */
    @Test
    fun waitingForSpace() {
        val missing =
            listOf<Pair<String, Long?>>(
                "Night train to Trieste, part two" to 1_240_000_000,
                "Lighthouse keepers" to 380_000_000,
                "Tidal clocks" to null,
            )
        val waiting = missing.map { (title, missing) ->
            val state = TaskState.WaitingForSpace(needed = 2_000_000_000, missing)
            Samples.task(title, "Slow Windows", state)
        }
        home("waitingForSpace", listOf(Samples.running) + waiting, Samples.done)
    }

    /** The website has had too many requests in the middle of a playlist. */
    @Test
    fun resting() {
        val rest = WebsiteBreak("youtube.com", until = 1_798_360_860_000)
        val lessons =
            (1..7).map {
                Samples.task("Lesson $it of twelve", "Dutch for sailors").copy(websiteBreak = rest)
            }
        home("resting", lessons)
    }

    /** The app was closed in the middle of a playlist. */
    @Test
    fun interrupted() {
        val state = TaskState.Canceled(isInterrupted = true)
        val lessons =
            (1..3).map { Samples.task("Lesson $it of twelve", "Dutch for sailors", state) }
        home("interrupted", lessons, Samples.done)
    }

    @Test
    fun updating() {
        val state = TaskState.Updating(Samples.failure.error)
        home("updating", listOf(Samples.running.copy(state = state)), Samples.done, progress = null)
    }

    @Test
    fun recording() {
        val amount = Progress(secondsRecorded = 5025, bytesRecorded = 1_200_000_000)
        home("recording", listOf(Samples.recording), Samples.done, progress = amount)
    }

    @Test
    fun interruptedRecording() {
        val waiting = Progress(Progress.Stage.Waiting)
        home("recording_waits", listOf(Samples.recording), Samples.done, progress = waiting)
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

    private fun details(name: String, task: Task, sizeSoFar: Long = 0) =
        photograph("home/$name") {
            Sheet(onClosed = {}) { sheet -> TaskDetails(task, nobody(), sheet, sizeSoFar) }
        }

    private fun details(name: String, category: ErrorCategory) =
        details(name, Samples.failed.copy(state = TaskState.Failed(Samples.error(category))))

    @Test fun failure() = details("failure", ErrorCategory.StorageFull)

    @Test fun drm() = details("drm", ErrorCategory.Drm)

    @Test
    fun fullPhone() {
        val state = TaskState.WaitingForSpace(needed = 2_000_000_000, missing = 1_240_000_000)
        details("fullPhone", Samples.running.copy(state = state))
    }

    @Test fun live() = details("live", Samples.recording)

    private val lessons =
        (1..7).map {
            val state = TaskState.Canceled(fraction = it / 10f)
            Samples.task("Lesson $it of twelve", "Dutch for sailors", state)
        }

    @Test fun stopped() = home("stopped", tasks = lessons)

    @Test
    fun stoppedDetails() = details("stopped_details", lessons.first(), sizeSoFar = 340_000_000)

    @Test
    fun removeAll() =
        photograph("home/remove_all") {
            RemoveDialog(
                fileCount = 0,
                size = null,
                onConfirm = {},
                onDismiss = {},
                count = 7,
                sizeSoFar = 1_240_000_000,
                keepsRecordings = true,
            )
        }

    @Test
    fun remove() =
        photograph("home/remove") {
            RemoveDialog(
                fileCount = 4,
                size = 12_400_000,
                onConfirm = {},
                onDismiss = {},
            )
        }

    @Test
    fun removeRecording() =
        photograph("home/remove_recording") {
            RemoveDialog(
                fileCount = 0,
                size = null,
                onConfirm = {},
                onDismiss = {},
                losesRecording = true,
                recorded = Recorded(seconds = 5_025, bytes = 1_200_000_000),
            )
        }
}
