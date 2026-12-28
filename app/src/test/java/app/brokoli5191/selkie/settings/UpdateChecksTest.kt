package app.brokoli5191.selkie.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.WIFI
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.FakeReleases
import app.brokoli5191.selkie.update.ReleaseClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class UpdateChecksTest {
    @get:Rule val github = FakeReleases()

    private val settings = fakeSettings()
    private val scope = TestScope()
    private val app by lazy {
        AppUpdates(
            context = ApplicationProvider.getApplicationContext<Application>(),
            settings = settings,
            client = ReleaseClient(github.url),
        )
    }
    private val checks by lazy { UpdateChecks(scope, tools::getValue, app) }

    /** The programs that are being updated or were. */
    private val updated = mutableListOf<Tool>()
    private val installations = Tool.entries.associateWith { CompletableDeferred<Unit>() }
    private val tools =
        Tool.entries.associateWith { tool ->
            ToolUpdates(
                tool = tool,
                scope = scope,
                settings = settings,
                installed = MutableStateFlow("1"),
                installNewest = {
                    updated += tool
                    installations.getValue(tool).await()
                    true
                },
                isBusy = { false },
                networks = MutableStateFlow(WIFI),
            )
        }

    private fun finish(tool: Tool) {
        installations.getValue(tool).complete(Unit)
        scope.runCurrent()
    }

    @Test
    fun `whoever comes to the app gets news about Selkie and the programs`() {
        checks.onAppVisible()
        scope.runCurrent()
        finish(Tool.YtDlp)
        finish(Tool.GalleryDl)

        assertEquals(Tool.entries, updated)
        assertNotEquals(AppUpdates.Check.NotYet, app.check.value)
    }

    @Test
    fun `after the last download only the programs count`() {
        checks.onQueueEmpty()
        scope.runCurrent()
        finish(Tool.YtDlp)
        finish(Tool.GalleryDl)

        assertEquals(Tool.entries, updated)
        assertEquals(AppUpdates.Check.NotYet, app.check.value)
    }

    @Test
    fun `the second program waits for the first, however often somebody comes back`() {
        checks.onQueueEmpty()
        scope.runCurrent()
        checks.onAppVisible()
        scope.runCurrent()
        assertEquals(listOf(Tool.YtDlp), updated)

        finish(Tool.YtDlp)

        assertEquals(Tool.entries, updated)
    }
}
