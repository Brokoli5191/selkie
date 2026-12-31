package app.brokoli5191.selkie.ui.backup

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import app.brokoli5191.selkie.backup.Backup
import app.brokoli5191.selkie.backup.BackupContent
import app.brokoli5191.selkie.backup.BackupDocuments
import app.brokoli5191.selkie.backup.BackupFile
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.BackupTest
import app.brokoli5191.selkie.backup.LooseEnds
import app.brokoli5191.selkie.backup.RestoreMode
import app.brokoli5191.selkie.backup.SavedSettings
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.storage.FakeFolderAccess
import app.brokoli5191.selkie.storage.FakeSdCard
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.ShadowDocumentsProvider
import app.brokoli5191.selkie.ui.settings.FolderChoices
import app.brokoli5191.selkie.ui.settings.sampleDownloadSettings
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@Config(shadows = [ShadowDocumentsProvider::class])
class RestoreViewModelTest : BackupTest() {
    private val format = BackupFile(iterations = 10)
    private val access = FakeFolderAccess()
    private val place by lazy { FakeSdCard.insert(folder.newFolder("place")) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val toldLater = mutableListOf<Boolean>()

    private fun open(content: ByteArray) =
        RestoreViewModel(
            file = place.newDocument("a.selkie", content),
            appScope = appScope,
            backups = backups,
            documents = BackupDocuments(context.contentResolver, format),
            foldersIn = { settings, scope ->
                FolderChoices(
                    settings,
                    sampleDownloadSettings(settings),
                    access,
                    history = flowOf(emptyList()),
                    scope,
                )
            },
            tellLater = toldLater::add,
        )

    private fun open(backup: Backup, password: String? = null) =
        open(format.write(backup, password))

    private suspend inline fun <reified T : RestoreState> RestoreViewModel.await(
        crossinline isRight: (T) -> Boolean = { true },
    ): T = state.first { it is T && isRight(it) } as T

    @Test
    fun `asks for the password until it is right`() = runTest {
        val viewModel = open(everything, "correct horse")
        assertEquals(RestoreState.Locked(), viewModel.await<RestoreState.Locked>())

        viewModel.open("wrong")
        viewModel.await<RestoreState.Locked> { it.isWrong }

        viewModel.open("correct horse")
        val ready = viewModel.await<RestoreState.Ready>()
        assertEquals(BackupPart.entries.toSet(), ready.parts)
        assertEquals(everything.createdAt, ready.createdAt)
        assertEquals(everything.summary(), ready.summary)
    }

    @Test
    fun `there is nothing to choose on a new phone`() = runTest {
        // This is about the phone and no reason to ask.
        settings[Memory.WasWelcomed] = true
        val ready = open(Backup(links = everything.links)).await<RestoreState.Ready>()

        assertEquals(listOf(RestoreMode.Replace), ready.modes)
        assertTrue(!ready.replacesSomething)
    }

    @Test
    fun `adds if there is something here and nobody wants anything else`() = runTest {
        fillPhone()
        val viewModel = open(everything.copy(logins = null))
        val ready = viewModel.await<RestoreState.Ready>()
        assertEquals(RestoreMode.entries, ready.modes)
        assertEquals(RestoreMode.Add, ready.mode)

        viewModel.restore()

        val done = viewModel.await<RestoreState.Done>()
        assertEquals(RestoreState.Done(RestoreMode.Add, LooseEnds()), done)
        assertEquals(ThemeMode.Light, settings[Appearance.Theme])
        // One of them was here already.
        assertEquals(3, settings[Memory.SavedLinks].size)
        assertEquals("The page says it", emptyList<Boolean>(), toldLater)
    }

    @Test
    fun `says that settings are replaced if there is nothing to add`() = runTest {
        fillPhone()
        val ready = open(Backup(settings = everything.settings)).await<RestoreState.Ready>()

        assertEquals(listOf(RestoreMode.Replace), ready.modes)
        assertTrue(ready.replacesSomething)
    }

    @Test
    fun `replaces what is here if somebody wants that`() = runTest {
        fillPhone()
        val viewModel = open(everything.copy(logins = null))
        viewModel.await<RestoreState.Ready>()

        viewModel.choose(RestoreMode.Replace)
        viewModel.restore()

        viewModel.await<RestoreState.Done>()
        assertEquals(ThemeMode.Dark, settings[Appearance.Theme])
        assertEquals(everything.links, settings[Memory.SavedLinks])
    }

    private val old = File("/storage/emulated/0/Old")

    private val withFolders =
        Backup(
            settings =
                SavedSettings(
                    mapOf(
                        Storage.VideoFolder.key to old.path,
                        Storage.AudioFolder.key to "/storage/emulated/0/Music/Songs",
                    ),
                ),
        )

    @Test
    fun `asks only for folders that do not work`() = runTest {
        access.problems[old] = FolderProblem.NotAllowed
        val viewModel = open(withFolders)
        viewModel.await<RestoreState.Ready>()

        val folders = viewModel.folders!!
        folders.check().join()
        assertEquals(setOf(FolderUse.Videos), folders.brokenOnes().keys)
        // Nothing has changed here until somebody says so.
        assertEquals("", settings[Storage.VideoFolder])

        viewModel.restore()

        viewModel.await<RestoreState.Done>()
        assertEquals("", settings[Storage.VideoFolder])
        assertEquals("/storage/emulated/0/Music/Songs", settings[Storage.AudioFolder])
    }

    @Test
    fun `takes the folder that was chosen instead`() = runTest {
        access.problems[old] = FolderProblem.NotAllowed
        val viewModel = open(withFolders)
        viewModel.await<RestoreState.Ready>()

        viewModel.folders!!.settings[Storage.VideoFolder] = "/storage/emulated/0/Movies/New"
        viewModel.restore()

        viewModel.await<RestoreState.Done>()
        assertEquals("/storage/emulated/0/Movies/New", settings[Storage.VideoFolder])
    }

    @Test
    fun `restores although somebody leaves the page while the folders are tried`() = runTest {
        access.problems[old] = FolderProblem.NotAllowed
        val viewModel = open(withFolders)
        viewModel.await<RestoreState.Ready>()

        viewModel.restore()
        leave(viewModel)

        assertEquals("/storage/emulated/0/Music/Songs", settings[Storage.AudioFolder])
        assertEquals("", settings[Storage.VideoFolder])
        assertEquals(listOf(true), toldLater)
    }

    private suspend fun TestScope.leave(viewModel: RestoreViewModel) {
        ViewModelStore().apply { put("restore", viewModel) }.clear()
        runCurrent()
        appScope.coroutineContext.job.children.toList().joinAll()
    }

    @Test
    fun `whoever has left the page hears that it did not work`() = runTest {
        archiveName = "missing/archive.txt"
        fillPhone()
        val viewModel = open(everything.copy(logins = null))
        viewModel.await<RestoreState.Ready>()

        viewModel.restore()
        leave(viewModel)

        assertEquals(listOf(false), toldLater)
    }

    @Test
    fun `a backup without settings has no folders`() = runTest {
        val viewModel = open(Backup(links = everything.links))
        viewModel.await<RestoreState.Ready>()
        assertNull(viewModel.folders)

        viewModel.open(place.newDocument("b.selkie", format.write(withFolders)))
        viewModel.await<RestoreState.Ready> { BackupPart.Settings in it.parts }
        assertNotNull(viewModel.folders)
    }

    @Test
    fun `everything stays as it is if it does not work, and it can be tried again`() = runTest {
        archiveName = "missing/archive.txt"
        fillPhone()
        val viewModel = open(everything.copy(logins = null))
        viewModel.await<RestoreState.Ready>()

        viewModel.restore()

        val failed = viewModel.await<RestoreState.Ready> { it.hasFailed }
        assertTrue(!failed.isRestoring)
        assertEquals(2, settings[Memory.SavedLinks].size)

        archiveFile.parentFile!!.mkdirs()
        viewModel.restore()
        viewModel.await<RestoreState.Done>()
        assertEquals(3, settings[Memory.SavedLinks].size)
    }

    @Test
    fun `says what is wrong with a file and takes another one`() = runTest {
        val viewModel = open("something else".toByteArray())
        assertEquals(
            BackupContent.Problem.NoBackup,
            viewModel.await<RestoreState.Unusable>().problem,
        )

        viewModel.open(Uri.parse("content://nobody/1"))
        viewModel.await<RestoreState.Unusable> { it.problem == BackupContent.Problem.Closed }

        viewModel.open(place.newDocument("b.selkie", format.write(Backup())))
        viewModel.await<RestoreState.Unusable> { it.problem == BackupContent.Problem.NoBackup }

        viewModel.open(place.newDocument("c.selkie", format.write(withFolders)))
        viewModel.await<RestoreState.Ready>()
    }
}
