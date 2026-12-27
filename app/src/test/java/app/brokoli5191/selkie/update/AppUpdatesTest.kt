package app.brokoli5191.selkie.update

import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.fakeSettings
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
class AppUpdatesTest {
    @get:Rule val server = MockWebServer()

    private var now = 1_800_000_000_000
    private val settings = fakeSettings()

    @Before
    fun choosePhone() {
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a", "armeabi-v7a"))
        settings[Updates.AppPreReleases] = false
    }

    /** The app after a start. */
    private fun start(installed: String = "1.0.0") =
        AppUpdates(
            context = ApplicationProvider.getApplicationContext(),
            settings = settings,
            client = ReleaseClient(server.url("/releases").toString()),
            installed = AppVersion.parse(installed),
            now = { now },
        )

    private fun release(version: String): String {
        val assets =
            listOf("universal", "arm64-v8a", "x86_64").joinToString { abi ->
                """{"name":"Selkie-$version-$abi.apk","browser_download_url":"https://a.test"}"""
            }
        return """{"tag_name":"v$version","prerelease":${'-' in version},"assets":[$assets]}"""
    }

    private fun publish(vararg versions: String) {
        server.enqueue(
            MockResponse().setBody(versions.joinToString(",", "[", "]", transform = ::release)),
        )
    }

    private fun AppUpdates.found(): String? = available.value?.version?.toString()

    @Test
    fun `finds the newest version and the file for this phone`() = runBlocking {
        publish("1.0.1", "1.2.0", "1.1.0")
        val updates = start()

        updates.check()

        assertEquals("1.2.0", updates.found())
        assertEquals("Selkie-1.2.0-arm64-v8a.apk", updates.available.value?.asset?.name)
    }

    @Test
    fun `there is nothing to install if the app is up to date`() = runBlocking {
        publish("1.0.0", "0.9.0")
        val updates = start()

        updates.check()

        assertNull(updates.found())
    }

    // A new repository has no releases, and as long as it is private, GitHub says 404.
    @Test
    fun `it is no problem if nothing has been released yet`() = runBlocking {
        for (answer in listOf(MockResponse().setBody("[]"), MockResponse().setResponseCode(404))) {
            settings[Memory.AppCheck] = 0
            server.enqueue(answer)
            val updates = start()

            updates.check()

            assertNull(updates.found())
            assertEquals("This counts as an answer", now, settings[Memory.AppCheck])
        }
    }

    @Test
    fun `offers a pre-release only to those who want it`() = runBlocking {
        val updates = start()
        publish("1.1.0-rc1", "1.0.1")
        updates.check()
        assertEquals("1.0.1", updates.found())

        settings[Updates.AppPreReleases] = true
        publish("1.1.0-rc1", "1.0.1")
        updates.check()
        assertEquals("1.1.0-rc1", updates.found())
    }

    @Test
    fun `asks once a day`() = runBlocking {
        publish("1.0.0")
        start().checkIfDue()
        assertEquals(1, server.requestCount)

        now += 23.hours.inWholeMilliseconds
        start().checkIfDue()
        assertEquals(1, server.requestCount)

        now += 2.hours.inWholeMilliseconds
        publish("1.0.1")
        val updates = start()
        updates.checkIfDue()
        assertEquals("1.0.1", updates.found())
    }

    @Test
    fun `does not ask if the user does not want that`() = runBlocking {
        settings[Updates.App] = false

        start().checkIfDue()

        assertEquals(0, server.requestCount)
    }

    @Test
    fun `without an answer it asks again at the next start`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403))
        val updates = start()
        updates.checkIfDue()
        assertNull(updates.found())

        now += 1.minutes.inWholeMilliseconds
        publish("1.0.1")
        val next = start()
        next.checkIfDue()

        assertEquals("1.0.1", next.found())
    }
}
