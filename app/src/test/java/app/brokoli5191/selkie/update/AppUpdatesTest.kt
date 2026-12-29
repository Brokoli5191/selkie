package app.brokoli5191.selkie.update

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInfo
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.update.AppUpdates.Apk
import app.brokoli5191.selkie.update.AppUpdates.Check
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowBuild
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class AppUpdatesTest {
    @get:Rule val github = FakeReleases()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val settings = fakeSettings()
    private val scope = CoroutineScope(Dispatchers.Default)
    private var now = 1_800_000_000_000
    private var updates = updates()

    private val apkFile: File
        get() = File(context.cacheDir, "apk/latest.apk")

    /** As after a start of the app. */
    private fun updates(installed: AppVersion = AppVersion(1, 0, 0)) =
        AppUpdates(
            context = context,
            settings = settings,
            client = github.client(),
            installed = installed,
            now = { now },
        )

    @Before fun setUp() = forgetFolders()

    @After
    fun tearDown() {
        scope.cancel()
        forgetFolders()
    }

    /** Every test has other ones, but the provider only looks once where they are. */
    private fun forgetFolders() =
        ReflectionHelpers.getStaticField<MutableMap<*, *>>(FileProvider::class.java, "sCache")
            .clear()

    private fun check() = runBlocking { withTimeout(20.seconds) { updates.check() } }

    private suspend fun <T> Flow<T>.await(fits: (T) -> Boolean): T =
        withTimeout(20.seconds) { first(fits) }

    /** @return what has become of the download */
    private fun download(): Apk = runBlocking {
        updates.download(scope)
        updates.apk.await { it !is Apk.Loading }
    }

    private fun availableVersion() = updates.available.value?.version?.toString()

    @Test
    fun `finds the newest version and the file for this phone`() {
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a", "armeabi-v7a"))
        assertEquals(Check.NotYet, updates.check.value)
        listOf("1.0.1", "1.2.0", "1.1.0").forEach(github::publish)

        check()

        assertEquals(Check.Done, updates.check.value)
        assertEquals("1.2.0", availableVersion())
        assertEquals("Selkie-1.2.0-arm64-v8a.apk", updates.available.value?.asset?.name)
        assertEquals(Apk.Missing, updates.apk.value)
    }

    @Test
    fun `remembers when there was nothing new`() {
        github.publish("1.0.0")

        check()

        assertEquals(Check.Done, updates.check.value)
        assertNull(updates.available.value)
        assertEquals(now, settings[Memory.AppCheck])
    }

    // GitHub answers like this as long as there is no release, or if the repository is private.
    @Test
    fun `it is no problem if nothing has been released yet`() {
        for (answer in listOf(MockResponse().setBody("[]"), MockResponse().setResponseCode(404))) {
            settings[Memory.AppCheck] = 0
            github.answer = answer

            check()

            assertEquals(Check.Done, updates.check.value)
            assertNull(updates.available.value)
            assertEquals(now, settings[Memory.AppCheck])
        }
    }

    @Test
    fun `pre-releases are only offered to those who want them`() {
        github.publish("1.1.0-rc1")
        settings[Updates.AppPreReleases] = false
        check()
        assertNull(updates.available.value)

        settings[Updates.AppPreReleases] = true
        check()
        assertEquals("1.1.0-rc1", availableVersion())
    }

    @Test
    fun `whoever turns them on while it looks gets them as well`() = runBlocking {
        github.publish("1.1.0-rc1")
        settings[Updates.AppPreReleases] = false
        val job = scope.launch { updates.check(1.seconds) }
        updates.check.await { it == Check.Running }

        settings[Updates.AppPreReleases] = true
        updates.check(1.seconds)

        withTimeout(20.seconds) { job.join() }
        assertEquals("1.1.0-rc1", availableVersion())
        assertEquals(Check.Done, updates.check.value)
    }

    @Test
    fun `says why it could not look, and keeps what it knows`() {
        github.publish("1.1.0")
        check()

        github.answer = MockResponse().setResponseCode(403)
        check()
        assertEquals(Check.Failed(UpdateProblem.Refused), updates.check.value)

        github.answer = MockResponse().setBody("<html>")
        check()
        assertEquals(Check.Failed(UpdateProblem.Damaged), updates.check.value)

        github.goOffline()
        check()
        assertEquals(Check.Failed(UpdateProblem.Offline), updates.check.value)
        assertEquals("1.1.0", availableVersion())
    }

    @Test
    fun `whoever leaves while it looks has not looked`() = runBlocking {
        github.answer = MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        val job = scope.launch { updates.check() }
        updates.check.await { it == Check.Running }

        job.cancel()

        updates.check.await { it == Check.NotYet }
        github.answer = null
        github.publish("1.1.0")
        check()
        assertEquals(Check.Done, updates.check.value)
    }

    @Test
    fun `downloads a new version and hands it to Android`() {
        github.publish("1.1.0")
        check()

        assertEquals(Apk.Ready, download())

        assertArrayEquals(github.apk, apkFile.readBytes())
        val intent = updates.installIntent()!!
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertEquals("content", intent.data?.scheme)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun `without a new version there is nothing to download`() {
        updates.download(scope)

        assertEquals(Apk.Missing, updates.apk.value)
        assertNull(updates.installIntent())
    }

    @Test
    fun `a broken download can be repeated`() {
        github.publish("1.1.0")
        check()

        github.interruption = {
            it.setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        }
        assertEquals(Apk.Failed(UpdateProblem.Offline), download())
        assertFalse(apkFile.exists())

        github.interruption = {}
        assertEquals(Apk.Ready, download())
    }

    @Test
    fun `a damaged download is thrown away`() {
        github.publish("1.1.0")
        check()
        github.interruption = { it.setBody("x".repeat(github.apk.size)) }

        assertEquals(Apk.Failed(UpdateProblem.Damaged), download())
        assertFalse(apkFile.exists())
    }

    @Test
    fun `a stopped download can be repeated`() = runBlocking {
        github.publish("1.1.0")
        check()
        github.interruption = { it.throttleBody(1_000, 50, TimeUnit.MILLISECONDS) }
        updates.download(scope)
        updates.apk.await { it is Apk.Loading && it.percent > 0 }
        // The second tap of somebody who is in a hurry.
        updates.download(scope)

        updates.cancelDownload()
        updates.apk.await { it == Apk.Missing }
        assertFalse(apkFile.exists())
        assertEquals(1, github.downloads)

        github.interruption = {}
        updates.download(scope)
        updates.apk.await { it == Apk.Ready }
        assertEquals(2, github.downloads)
    }

    @Test
    fun `a finished download is found again after a restart`() {
        github.publish("1.1.0")
        check()
        download()

        updates = updates()
        assertTrue(runBlocking { updates.hasDownload() })
        check()

        assertEquals(Apk.Ready, updates.apk.value)
        assertEquals(1, github.downloads)
    }

    @Test
    fun `a file of another version is not taken for the new one`() {
        github.publish("1.1.0")
        check()
        download()

        github.apk = ByteArray(github.apk.size)
        github.publish("1.2.0")
        check()

        assertEquals("1.2.0", availableVersion())
        assertEquals(Apk.Missing, updates.apk.value)
    }

    @Test
    fun `a download stops when there is something even newer`() = runBlocking {
        github.publish("1.1.0")
        check()
        github.interruption = { it.throttleBody(1_000, 50, TimeUnit.MILLISECONDS) }
        updates.download(scope)
        updates.apk.await { it is Apk.Loading && it.percent > 0 }

        github.publish("1.2.0")
        check()

        assertEquals("1.2.0", availableVersion())
        assertEquals(Apk.Missing, updates.apk.value)
    }

    @Test
    fun `an APK that somebody has deleted cannot be installed`() {
        github.publish("1.1.0")
        check()
        download()
        apkFile.delete()

        assertNull(updates.installIntent())
        assertEquals(Apk.Missing, updates.apk.value)
        assertEquals(Apk.Ready, download())
        assertNotNull(updates.installIntent())
    }

    @Test
    fun `looks once a day if the user wants that`() = runBlocking {
        updates.checkIfDue()
        updates.checkIfDue()
        assertEquals(1, github.checks)

        now += 1.days.inWholeMilliseconds
        settings[Updates.App] = false
        updates.checkIfDue()
        assertEquals(1, github.checks)

        settings[Updates.App] = true
        updates.checkIfDue()
        assertEquals(2, github.checks)

        // The clock was wrong and somebody has set it back.
        now -= 30.days.inWholeMilliseconds
        updates.checkIfDue()
        assertEquals(3, github.checks)
    }

    @Test
    fun `without an answer it asks again after a restart`() = runBlocking {
        github.answer = MockResponse().setResponseCode(403)
        updates.checkIfDue()

        github.answer = null
        updates = updates()
        updates.checkIfDue()

        assertEquals(2, github.checks)
        assertEquals(Check.Done, updates.check.value)
    }

    @Test
    fun `an update that nobody has installed is found again after a restart`() = runBlocking {
        github.publish("1.1.0")
        updates.checkIfDue()
        updates.checkIfDue()
        assertEquals(1, github.checks)

        updates = updates()
        updates.checkIfDue()

        assertEquals(2, github.checks)
        assertEquals("1.1.0", availableVersion())
    }

    @Test
    fun `nobody asks for a skipped version, only for the next one`() = runBlocking {
        github.publish("1.1.0")
        updates.checkIfDue()
        assertEquals(AppVersion(1, 1, 0), updates.skip())

        updates = updates()
        updates.checkIfDue()
        assertEquals(1, github.checks)

        github.publish("1.2.0")
        now += 1.days.inWholeMilliseconds
        updates.checkIfDue()
        assertEquals("1.2.0", availableVersion())
        assertEquals("1.1.0", settings[Memory.SkippedApp])

        // It is not the skipped one, so it is found again.
        updates = updates()
        updates.checkIfDue()
        assertEquals(3, github.checks)
    }

    @Test
    fun `after an installation there is nothing left to offer`() = runBlocking {
        github.publish("1.1.0")
        updates.checkIfDue()

        updates = updates(installed = AppVersion(1, 1, 0))
        updates.checkIfDue()

        assertEquals(1, github.checks)
    }

    @Test
    fun `skipping stops the download`() = runBlocking {
        github.publish("1.1.0")
        check()
        github.interruption = { it.throttleBody(1_000, 50, TimeUnit.MILLISECONDS) }
        updates.download(scope)
        updates.apk.await { it is Apk.Loading && it.percent > 0 }

        updates.skip()

        updates.apk.await { it == Apk.Missing }
        assertFalse(apkFile.exists())
    }

    @Test
    fun `without a new version there is nothing to skip`() {
        assertNull(updates.skip())
        assertEquals("", settings[Memory.SkippedApp])
    }

    @Test
    fun `nothing is left of a download that ended together with the app`() {
        val half = File(apkFile.path + ".part")
        half.parentFile!!.mkdirs()
        half.writeText("half of an APK")

        updates.deleteOutdatedApk()

        assertFalse(half.exists())
    }

    @Test
    fun `only a new version that the user wants is kept at the start`() {
        fun isKept(version: String?): Boolean {
            apkFile.parentFile!!.mkdirs()
            apkFile.writeText("APK")
            val info = version?.let { PackageInfo().apply { versionName = it } }
            shadowOf(context.packageManager).setPackageArchiveInfo(apkFile.path, info)
            updates.deleteOutdatedApk()
            return apkFile.exists()
        }

        assertTrue(isKept("1.1.0"))
        assertFalse(isKept("1.0.0"))
        assertFalse(isKept(null))

        settings[Memory.SkippedApp] = "1.1.0"
        assertFalse(isKept("1.1.0"))
        assertTrue(isKept("1.2.0"))
    }
}
