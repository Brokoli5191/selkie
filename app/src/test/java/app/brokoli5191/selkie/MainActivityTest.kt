package app.brokoli5191.selkie

import android.os.Bundle
import androidx.core.app.NotificationManagerCompat
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.settings.ToolUpdates
import app.brokoli5191.selkie.settings.UpdateChecks
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.update.AppUpdates
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment

class MainActivityTest : QuickDownloadTest() {
    /** The programs for which somebody wants to know whether they are due. */
    private val asked = mutableListOf<Tool>()

    @Before
    fun addUpdates() {
        settings[Updates.App] = false
        val app = AppUpdates(application, settings)
        loadKoinModules(module { single { UpdateChecks(queue.scope, ::updatesOf, app) } })
    }

    private fun updatesOf(tool: Tool): ToolUpdates {
        asked += tool
        return ToolUpdates(
            tool = tool,
            scope = queue.scope,
            settings = settings,
            installed = MutableStateFlow(null),
            installNewest = { error("not here") },
            isBusy = { false },
            networks = queue.network,
        )
    }

    // Before Android 13, choosing a language only tells the window, which then opens anew.
    @Test
    fun `names the notification channels in the language of the window`() {
        RuntimeEnvironment.setQualifiers("+de")

        val window = Robolectric.buildActivity(MainActivity::class.java).create(Bundle())

        val channels = NotificationManagerCompat.from(application).notificationChannelsCompat
        assertTrue("$channels", channels.any { it.name == "Laufende Downloads" })
        window.close()
    }

    // Since Android 12, "Back" leaves the window as it is, and Android can keep it for days.
    @Test
    fun `looks for updates whenever somebody comes back`() {
        val window = Robolectric.buildActivity(MainActivity::class.java).create(Bundle()).start()
        queue.settle()
        assertEquals(Tool.entries, asked)

        window.stop().start()
        queue.settle()
        assertEquals(Tool.entries + Tool.entries, asked)

        window.close()
    }
}
