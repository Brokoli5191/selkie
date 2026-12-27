package app.brokoli5191.selkie.ui.settings

import android.app.Activity
import android.app.AppOpsManager
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.IntentCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.appModule
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.PagesOnly
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.StorageVolumeBuilder

/** The pages as the app connects them, with the file picker and the settings of Android. */
@Config(qualifiers = "+h2400dp")
@RunWith(RobolectricTestRunner::class)
class SettingsPagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temporary = TemporaryFolder()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val settings = fakeSettings()
    private val queue = TestQueue()
    private lateinit var phone: File

    @Before
    fun show() {
        phone = temporary.newFolder("phone")
        ShadowEnvironment.setExternalStorageDirectory(phone.toPath())
        ShadowEnvironment.setExternalStoragePublicDirectory(phone.toPath())
        ShadowEnvironment.addExternalDir("phone")
        letAllFiles(AppOpsManager.MODE_ERRORED)
        insertCard()
        startKoin {
            allowOverride(true)
            modules(
                appModule(application, queue.scope),
                // MMKV has no library for the JVM.
                module { single<Settings> { settings } },
            )
        }
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val controller = rememberNavController()
                SelkieTheme(settings) {
                    NavHost(controller, startDestination = Route.Settings) {
                        val navigator = PagesOnly(controller)
                        settingsPages(navigator)
                        behaviorPages(navigator)
                    }
                }
            }
        }
    }

    @After
    fun tearDown() {
        stopKoin()
        queue.close()
    }

    private fun letAllFiles(mode: Int) =
        shadowOf(application.getSystemService<AppOpsManager>())
            .setMode(
                "android:manage_external_storage",
                Process.myUid(),
                application.packageName,
                mode,
            )

    private fun insertCard() {
        val folder = temporary.newFolder("1A2B-3C4D")
        val state = Environment.MEDIA_MOUNTED
        val volume =
            StorageVolumeBuilder("1", folder, "SD card", Process.myUserHandle(), state)
                .setFsUuid(folder.name)
                .setIsPrimary(false)
                .build()
        shadowOf(application.getSystemService<StorageManager>()).addStorageVolume(volume)
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun back() = compose.onNodeWithContentDescription("Back").performClick()

    /** Folders are tried on another thread. */
    private fun waitUntil(isDone: () -> Boolean) =
        compose.waitUntil(timeoutMillis = 10_000, condition = isDone)

    private fun isShown(text: String): Boolean =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** Chooses a folder in the file picker and returns the one that it began with. */
    private fun answerPicker(id: String): String {
        val activity = shadowOf(compose.activity)
        val request = activity.nextStartedActivityForResult.intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, request.action)
        val start =
            IntentCompat.getParcelableExtra(
                request,
                DocumentsContract.EXTRA_INITIAL_URI,
                Uri::class.java,
            )
        val tree = DocumentsContract.buildTreeDocumentUri(STORAGE, id)
        compose.runOnUiThread {
            activity.receiveResult(request, Activity.RESULT_OK, Intent().setData(tree))
        }
        return start?.let(DocumentsContract::getDocumentId).orEmpty()
    }

    private fun openedPage(): String? = shadowOf(compose.activity).nextStartedActivity?.dataString

    @Test
    fun `every page opens and leads back`() {
        for ((row, content) in
            listOf(
                "Format" to "Save as MKV",
                "Subtitles" to "Download subtitles",
                "Folders" to "Hidden folder",
                "Appearance" to "Theme",
            )) {
            tap(row)
            compose.onNodeWithText(content).assertIsDisplayed()
            back()
            compose.onNodeWithText("About").assertIsDisplayed()
        }
        compose.onNodeWithText("Folders").assertTextEquals("Folders", "Download/Selkie")
    }

    @Test
    fun `an own order starts with what Selkie does now`() {
        tap("Format")
        tap("Your own sorting")
        tap("Documentation of yt-dlp")
        assertEquals("https://github.com/yt-dlp/yt-dlp#sorting-formats", openedPage())

        // Robolectric knows no codecs, so this is a phone without AV1.
        tap("Save")
        assertEquals("vcodec:vp9.2,res,+hasaud,lang", settings[Formats.Sorting])
    }

    @Test
    fun `the page about subtitles leads to the documentation`() {
        settings[Subtitles.IsOn] = true
        tap("Subtitles")
        tap("Pattern for languages")
        tap("Documentation of yt-dlp")

        assertEquals("https://github.com/yt-dlp/yt-dlp#subtitle-options", openedPage())
    }

    @Test
    fun `a folder from the file picker is used at once`() {
        tap("Folders")
        tap("Video")

        assertEquals("primary:Download/Selkie", answerPicker("primary:Movies/New"))

        waitUntil { settings[Storage.VideoFolder].isNotEmpty() }
        assertEquals(File(phone, "Movies/New").path, settings[Storage.VideoFolder])
        compose.onNodeWithText("Video").assertTextEquals("Video", "Movies/New")
        back()
        compose.onNodeWithText("Folders").assertTextEquals("Folders", "Movies/New")
    }

    @Test
    fun `access to all files makes a refused folder work`() {
        tap("Folders")
        tap("Video")
        answerPicker("primary:Clips")
        waitUntil { isShown("Selkie cannot save in Clips") }
        assertEquals("", settings[Storage.VideoFolder])

        tap("Allow access to all files")
        val request = shadowOf(compose.activity).nextStartedActivity
        assertEquals(
            AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            request.action,
        )
        assertEquals("package:${application.packageName}", request.dataString)

        letAllFiles(AppOpsManager.MODE_ALLOWED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitUntil { !isShown("Selkie cannot save in Clips") }
        assertEquals(File(phone, "Clips").path, settings[Storage.VideoFolder])
    }

    @Test
    fun `a folder on the card takes everything`() {
        tap("Folders")
        waitUntil { isShown("SD card") }
        tap("SD card")
        answerPicker("1A2B-3C4D:Selkie")

        waitUntil { isShown("Everything goes to the SD card") }
        compose
            .onNodeWithText("Folder on the card")
            .assertTextEquals("Folder on the card", "SD card/Selkie")
        assertTrue(settings[Storage.UseSdCard])
        val permission = application.contentResolver.persistedUriPermissions.single()
        assertEquals(settings[Storage.SdCardFolder], permission.uri.toString())
    }

    @Test
    fun `the archive of another app comes from the clipboard`() {
        val clipboard = application.getSystemService<ClipboardManager>()!!
        clipboard.setPrimaryClip(ClipData.newPlainText(null, "youtube a\nyoutube b\n"))
        tap("Downloads")
        tap("Download archive")

        compose.onNodeWithContentDescription("Import from clipboard").performClick()

        waitUntil {
            queue.settle()
            isShown("2 entries added") && isShown("2 entries")
        }
        compose.onNodeWithText("b").assertIsDisplayed()
    }

    private companion object {
        const val STORAGE = "com.android.externalstorage.documents"
    }
}
