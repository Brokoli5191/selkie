package app.brokoli5191.selkie.backup

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.cookies.FakeBrowser
import app.brokoli5191.selkie.cookies.Websites
import app.brokoli5191.selkie.cookies.add
import app.brokoli5191.selkie.database.AppDatabase
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.CookieProfile
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.download.DownloadArchive
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.fakeSettings
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A phone with everything that can get into a backup. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
abstract class BackupTest {
    @get:Rule val folder = TemporaryFolder()

    protected val context = ApplicationProvider.getApplicationContext<Application>()
    protected val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    protected val browser = FakeBrowser(context)
    protected val cookies = CookieStore(context)
    protected val stored = mutableMapOf<String, String>()
    protected val settings = fakeSettings(stored)
    protected val history = History(database.history(), SavedFiles(context))
    protected var archiveName = "archive.txt"
    protected val archiveFile by lazy { folder.root.resolve(archiveName) }
    protected val archive by lazy { DownloadArchive(archiveFile) }
    protected val websites = Websites(cookies, database.cookieProfiles())
    protected var language: Locale? = null
    protected var today = BackupSamples.TODAY

    protected val backups by lazy {
        Backups(
            settings,
            database,
            history,
            archive,
            cookies,
            websites,
            language = ::language,
            now = { today },
        )
    }

    protected val everything = BackupSamples.backup

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    protected val ownEntry =
        HistoryEntry(
            title = "Kestrel",
            url = "https://example.com/kestrel",
            taskId = "task 9",
            files = listOf(HistoryFile("/storage/emulated/0/Movies/Kestrel.mp4", MediaType.Video)),
        )

    /**
     * A phone on which somebody has used Selkie for a while, and not with what is in the backup.
     */
    protected suspend fun fillPhone() {
        settings[Appearance.Theme] = ThemeMode.Light
        settings[Storage.VideoFolder] = "/storage/emulated/0/Movies/Own"
        settings[Connection.Proxy] = "http://proxy.example:8080"
        settings[Memory.SavedLinks] = listOf("https://example.com/own", "https://example.com/later")
        settings[Memory.WasWelcomed] = true
        language = Locale.ENGLISH
        val id = database.commands().save(CommandTemplate(0, "Own", "--own"))
        database.commands().save(CommandTemplate(0, "Songs", "-x --audio-format mp3"))
        settings[Behavior.Template] = id.toInt()
        database.commands().add(OptionShortcut(option = "--own"))
        database.commands().add(OptionShortcut(option = "--no-mtime"))
        history.addAll(listOf(ownEntry))
        if (archiveFile.parentFile!!.exists()) archiveFile.writeText("youtube own\nvimeo 77\n")
        database.cookieProfiles().save(CookieProfile(0, "https://own.example/", ""))
        browser.createDatabase { add(".own.example", "id", "own") }
    }
}
