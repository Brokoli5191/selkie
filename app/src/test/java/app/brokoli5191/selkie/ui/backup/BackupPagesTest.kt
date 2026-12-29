package app.brokoli5191.selkie.ui.backup

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.appModule
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.cookies.FakeBrowser
import app.brokoli5191.selkie.cookies.add
import app.brokoli5191.selkie.database.CookieProfileDao
import app.brokoli5191.selkie.database.objects.CookieProfile
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.storage.FakeFolderAccess
import app.brokoli5191.selkie.storage.FakeSdCard
import app.brokoli5191.selkie.storage.FolderAccess
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.ShadowDocumentsProvider
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.Pages
import app.brokoli5191.selkie.ui.navigation.PagesOnly
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.io.File
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Walks through the pages as somebody would, with everything behind them. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowDocumentsProvider::class], qualifiers = "+h1600dp")
class BackupPagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val browser = FakeBrowser(context)
    private val settings = fakeSettings()
    private val folders = FakeFolderAccess()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val koin = koinApplication {
        allowOverride(true)
        modules(
            appModule(context, scope),
            module {
                single<Settings> { settings }
                single<FolderAccess> { folders }
            },
        )
    }
    private val files by lazy { FakeSdCard.insert(temporary.newFolder("files")) }

    /** What somebody chooses in the picker for files. */
    private var document: Uri? = null
    private val picker = Picker()
    private val suggestedNames = mutableListOf<Any?>()

    @After
    fun tearDown() {
        koin.close()
        scope.cancel()
    }

    /** The view models of a process. */
    private class AppProcess : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    private var process = AppProcess()

    /** Opens a page on top of the first one. */
    private fun show(page: Route) {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                KoinIsolatedContext(koin) {
                    CompositionLocalProvider(
                        LocalActivityResultRegistryOwner provides picker,
                        LocalViewModelStoreOwner provides process,
                    ) {
                        SelkieTheme {
                            val controller = rememberNavController()
                            Pages(controller, start = Route.Home) {
                                page<Route.Home>({ PagesOnly(controller, it) }) {
                                    Text("Downloads")
                                }
                                backupPages { PagesOnly(controller, it) }
                            }
                            LaunchedEffect(Unit) {
                                val isRestored = controller.previousBackStackEntry != null
                                if (!isRestored) controller.navigate(page)
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Android hands over the answer before the page is in front again. */
    private fun returnFromPicker() {
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.onActivity { picker.answer() }
        scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    /** Android needs the memory while the picker is in front, and only the state is saved. */
    private fun endProcess(page: Route) {
        compose.activityRule.scenario.recreate()
        // They are not cleared, because nobody tells an app that it ends.
        process = AppProcess()
        show(page)
    }

    private fun waitForText(text: String) =
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }

    private fun scrollTo(matcher: SemanticsMatcher) = run {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        compose.onNode(matcher)
    }

    private fun tap(title: String) = scrollTo(hasText(title) and hasClickAction()).performClick()

    private fun type(label: String, text: String) =
        scrollTo(hasText(label) and hasSetTextAction()).performTextInput(text)

    @Test
    fun `everything comes back out of the file on another phone`() {
        settings[Appearance.Theme] = ThemeMode.Dark
        val clips = File(folders.phone.folder, "Clips")
        settings[Storage.VideoFolder] = clips.path
        settings[Memory.SavedLinks] = listOf("https://example.com/later")
        val profile = CookieProfile(0, "https://www.instagram.com/", "")
        runBlocking { koin.koin.get<CookieProfileDao>().save(profile) }
        browser.createDatabase { add(".instagram.com", "session", "abc") }
        document = files.newDocument("a.selkie")
        show(Route.Backup)
        waitForText("Logins")

        tap("Logins")
        type("Password", "correct horse")
        type("Repeat the password", "correct horse")
        compose.onNodeWithText("Save backup").performClick()
        returnFromPicker()
        waitForText("Backup saved")
        assertEquals(listOf<Any?>(backupName(Date())), suggestedNames)

        // Another phone has other settings, no logins, and no such folder.
        settings[Appearance.Theme] = ThemeMode.Light
        settings[Storage.VideoFolder] = ""
        settings[Memory.SavedLinks] = emptyList()
        browser.removeAllCookies(null)
        folders.problems[clips] = FolderProblem.NotAllowed
        compose.onNodeWithText("Restore").performClick()
        returnFromPicker()
        waitForText("Password")
        type("Password", "correct horse")
        compose.onNodeWithText("Open").performClick()

        waitForText("Replace")
        tap("Overwrites everything listed below. The rest stays.")
        waitForText("Some folders do not work here")
        scrollTo(hasText("Video: Clips")).assertExists()
        compose
            .onNode(hasText("Replace") and !hasText("Overwrites", substring = true))
            .performClick()

        waitForText("Backup restored")
        assertEquals(ThemeMode.Dark, settings[Appearance.Theme])
        assertEquals("", settings[Storage.VideoFolder])
        assertEquals(listOf("https://example.com/later"), settings[Memory.SavedLinks])
        val cookies = runBlocking { koin.koin.get<CookieStore>().export() }
        assertEquals(listOf("abc"), cookies.map { it.value })
        compose.onNodeWithText("To the downloads").performClick()
        waitForText("Downloads")
    }

    @Test
    fun `a backup is saved although Android has ended Selkie behind the picker`() {
        document = files.newDocument("a.selkie")
        show(Route.Backup)
        waitForText("Saved links")

        compose.onNodeWithText("Save backup").performClick()
        endProcess(Route.Backup)
        returnFromPicker()

        waitForText("Backup saved")
    }

    @Test
    fun `asks for the password again if Android has ended Selkie behind the picker`() {
        document = files.newDocument("a.selkie")
        show(Route.Backup)
        waitForText("Saved links")
        tap("Protect with a password")
        type("Password", "correct horse")
        type("Repeat the password", "correct horse")

        compose.onNodeWithText("Save backup").performClick()
        endProcess(Route.Backup)
        returnFromPicker()

        waitForText("Android closed Selkie in the meantime. Enter the password again.")
        assertEquals(emptySet<String>(), files.paths())
        // The place for it is still there.
        type("Password", "correct horse")
    }

    @Test
    fun `another file can be chosen if one is no backup`() {
        val movie = files.newDocument("movie.mp4", "ftyp".toByteArray())
        document =
            files.newDocument(
                "links.selkie",
                File("src/test/resources/backup/open.selkie").readBytes(),
            )
        settings[Memory.WasWelcomed] = true
        show(Route.Restore(movie.toString()))
        waitForText("This is not a backup")

        compose.onNodeWithText("Choose another file").performClick()
        returnFromPicker()

        waitForText("Contents")
    }

    @Test
    fun `nothing happens if somebody closes the picker`() {
        show(Route.Backup)
        waitForText("Saved links")

        compose.onNodeWithText("Save backup").performClick()
        returnFromPicker()
        compose.onNodeWithText("Restore").performClick()
        returnFromPicker()

        compose.onNodeWithText("Save backup").assertExists()
        assertEquals(emptySet<String>(), files.paths())
    }

    private inner class Picker : ActivityResultRegistryOwner {
        private var pending: (() -> Unit)? = null

        fun answer() {
            pending!!.invoke()
            pending = null
        }

        override val activityResultRegistry =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    if (contract is CreateDocument) suggestedNames += input
                    val result = document?.let { Activity.RESULT_OK } ?: Activity.RESULT_CANCELED
                    pending = {
                        dispatchResult(requestCode, result, Intent().setData(document))
                    }
                }
            }
    }
}
