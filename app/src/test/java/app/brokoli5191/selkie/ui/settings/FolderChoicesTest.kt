package app.brokoli5191.selkie.ui.settings

import android.net.Uri
import android.provider.DocumentsContract
import app.brokoli5191.selkie.download.SubtitleConversion
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.storage.FakeFolderAccess
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.SdCardProblem
import app.brokoli5191.selkie.ui.fakeSettings
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FolderChoicesTest {
    private val settings = fakeSettings()
    private val access = FakeFolderAccess()
    private val history = MutableStateFlow(emptyList<HistoryEntry>())
    private lateinit var choices: FolderChoices

    private val state: FoldersState
        get() = choices.state.value

    private fun runFolderTest(test: suspend TestScope.() -> Unit) = runTest {
        choices =
            FolderChoices(
                settings = settings,
                downloadSettings = sampleDownloadSettings(settings),
                access = access,
                history = history,
                scope = backgroundScope,
                dispatcher = StandardTestDispatcher(testScheduler),
            )
        test()
    }

    private fun onPhone(path: String) = File(access.phone.folder, path)

    private fun tree(id: String, authority: String = "com.android.externalstorage.documents") =
        DocumentsContract.buildTreeDocumentUri(authority, id)

    private fun TestScope.choose(use: FolderUse, id: String) {
        choices.choose(use, tree(id))
        runCurrent()
    }

    private fun TestScope.check() {
        choices.check()
        runCurrent()
    }

    // One folder for each type

    @Test
    fun `a folder that works is used from now on`() = runFolderTest {
        access.cards = listOf(sampleCard)

        choose(FolderUse.Videos, "primary:Movies/New")
        choose(FolderUse.Audio, "1A2B-3C4D:Music")

        assertEquals(onPhone("Movies/New").path, settings[Storage.VideoFolder])
        assertEquals("/storage/1A2B-3C4D/Music", settings[Storage.AudioFolder])
        assertEquals("", settings[Storage.ImageFolder])
        assertNull(state.refused)
        assertTrue(state.hasSdCard)
    }

    // Otherwise it would stay there if a later version of Selkie had another one.
    @Test
    fun `the usual folder is no setting`() = runFolderTest {
        settings[Storage.VideoFolder] = onPhone("Movies").path
        choose(FolderUse.Videos, "primary:Download/Selkie")
        assertEquals("", settings[Storage.VideoFolder])

        settings[Storage.ImageFolder] = onPhone("DCIM").path
        choices.useUsual(FolderUse.Images)
        runCurrent()
        assertEquals("", settings[Storage.ImageFolder])
    }

    @Test
    fun `commands usually go where the videos go`() = runFolderTest {
        settings[Storage.VideoFolder] = onPhone("Movies").path
        settings[Storage.CommandFolder] = onPhone("Download/Commands").path

        choose(FolderUse.Commands, "primary:Movies")

        assertEquals("", settings[Storage.CommandFolder])
    }

    @Test
    fun `a folder that does not work changes nothing and says why`() = runFolderTest {
        access.problems[onPhone("Clips")] = FolderProblem.NotAllowed

        choose(FolderUse.Videos, "primary:Clips")

        assertEquals("", settings[Storage.VideoFolder])
        assertEquals(
            RefusedFolder(FolderUse.Videos, onPhone("Clips"), FolderProblem.NotAllowed),
            state.refused,
        )
        assertEquals(emptyMap<FolderUse, FolderProblem>(), state.problems)
    }

    @Test
    fun `a folder in a cloud is refused`() = runFolderTest {
        choices.choose(FolderUse.Audio, tree("7", "com.example.cloud"))
        runCurrent()

        assertEquals(
            RefusedFolder(FolderUse.Audio, null, FolderProblem.WithoutPath),
            state.refused,
        )
    }

    @Test
    fun `access to all files makes the last choice work`() = runFolderTest {
        access.problems[onPhone("Clips")] = FolderProblem.NotAllowed
        choose(FolderUse.Videos, "primary:Clips")
        check()
        assertEquals(onPhone("Clips"), state.refused?.folder)

        access.problems.clear()
        check()

        assertNull(state.refused)
        assertEquals(onPhone("Clips").path, settings[Storage.VideoFolder])
    }

    @Test
    fun `a choice that somebody gave up does not come back`() = runFolderTest {
        access.problems[onPhone("Clips")] = FolderProblem.NotAllowed
        choose(FolderUse.Videos, "primary:Clips")
        choices.forgetRefused()

        access.problems.clear()
        check()

        assertNull(state.refused)
        assertEquals("", settings[Storage.VideoFolder])
    }

    @Test
    fun `folders that do not work any more are noticed`() = runFolderTest {
        settings[Storage.VideoFolder] = onPhone("Old").path
        settings[Storage.AudioFolder] = "/storage/1A2B-3C4D/Music"
        access.problems[onPhone("Old")] = FolderProblem.NotAllowed
        access.problems[File("/storage/1A2B-3C4D/Music")] = FolderProblem.Missing
        check()
        assertEquals(
            mapOf(
                FolderUse.Videos to FolderProblem.NotAllowed,
                FolderUse.Audio to FolderProblem.Missing,
                FolderUse.Commands to FolderProblem.NotAllowed,
            ),
            state.problems,
        )

        choices.useUsual(FolderUse.Videos)
        runCurrent()
        assertEquals(mapOf(FolderUse.Audio to FolderProblem.Missing), state.problems)
    }

    @Test
    fun `subtitles have to work next to videos and songs`() = runFolderTest {
        check()
        assertEquals(FolderUse.entries.associateWith { null }, access.subtitles)

        settings[Subtitles.IsOn] = true
        settings[Subtitles.Conversion] = SubtitleConversion.Srt
        check()
        assertEquals("srt", access.subtitles[FolderUse.Videos])
        assertEquals("srt", access.subtitles[FolderUse.Audio])
        assertNull(access.subtitles[FolderUse.Images])
        assertNull(access.subtitles[FolderUse.Commands])

        settings[Subtitles.Embed] = true
        settings[Subtitles.Conversion] = SubtitleConversion.None
        check()
        assertNull(access.subtitles[FolderUse.Videos])
        assertEquals("vtt", access.subtitles[FolderUse.Audio])
    }

    // One folder on the card for everything

    private val onCard = tree("1A2B-3C4D:Selkie")
    private val otherOnCard = tree("1A2B-3C4D:Other")

    private fun TestScope.useSdCard(tree: Uri) {
        choices.useSdCard(tree)
        runCurrent()
    }

    @Test
    fun `the folder on the card is remembered and may be used later`() = runFolderTest {
        useSdCard(onCard)

        assertEquals(onCard.toString(), settings[Storage.SdCardFolder])
        assertTrue(settings[Storage.UseSdCard])
        assertEquals(listOf(onCard), access.kept)
    }

    @Test
    fun `Android only has to remember the last folder on the card`() = runFolderTest {
        useSdCard(onCard)
        useSdCard(otherOnCard)
        assertEquals(listOf(otherOnCard), access.kept)

        useSdCard(otherOnCard)
        assertTrue(otherOnCard in access.kept)
    }

    @Test
    fun `downloads on the card can still be opened after a change`() = runFolderTest {
        val file = DocumentsContract.buildDocumentUriUsingTree(onCard, "1A2B-3C4D:Selkie/A.mp4")
        history.value =
            listOf(
                HistoryEntry(
                    id = 1,
                    title = "A",
                    files = listOf(HistoryFile(file.toString(), MediaType.Video, 1)),
                ),
            )
        useSdCard(onCard)

        useSdCard(otherOnCard)

        assertEquals(listOf(onCard, otherOnCard), access.kept)
    }

    @Test
    fun `problems with the card are noticed only if there is a folder on it`() = runFolderTest {
        access.sdCardProblem = SdCardProblem.Missing
        check()
        assertNull(state.sdCardProblem)
        assertFalse(state.hasSdCard)

        useSdCard(onCard)
        assertEquals(SdCardProblem.Missing, state.sdCardProblem)
    }

    // Before a backup is restored

    @Test
    fun `only folders that would be used and that somebody has chosen are broken`() =
        runFolderTest {
            settings[Storage.VideoFolder] = onPhone("Old").path
            settings[Storage.AudioFolder] = onPhone("Music").path
            access.problems[onPhone("Old")] = FolderProblem.NotAllowed
            check()

            val broken = mapOf(FolderUse.Videos to FolderProblem.NotAllowed)
            assertEquals(broken, choices.brokenOnes())

            useSdCard(onCard)
            assertEquals(emptyMap<FolderUse, FolderProblem>(), choices.brokenOnes())
            // Nobody can do without the card and find out only then that the folder is gone too.
            access.sdCardProblem = SdCardProblem.Missing
            check()
            assertEquals(broken, choices.brokenOnes())

            settings[Storage.HiddenFolder] = true
            assertEquals(emptyMap<FolderUse, FolderProblem>(), choices.brokenOnes())
        }

    @Test
    fun `commands need the folder for videos if they have none of their own`() = runFolderTest {
        settings[Storage.VideoFolder] = onPhone("Old").path
        settings[Storage.HiddenFolder] = true
        settings[Behavior.Commands] = true
        access.problems[onPhone("Old")] = FolderProblem.NotAllowed
        check()

        assertEquals(mapOf(FolderUse.Videos to FolderProblem.NotAllowed), choices.brokenOnes())

        settings[Storage.CommandFolder] = onPhone("Commands").path
        check()
        assertEquals(emptyMap<FolderUse, FolderProblem>(), choices.brokenOnes())

        settings[Storage.CommandFolder] = ""
        check()
        choices.giveUpProblems()
        assertEquals("", settings[Storage.VideoFolder])
    }

    @Test
    fun `nothing is given up that nobody has heard of`() = runFolderTest {
        settings[Storage.VideoFolder] = onPhone("Old").path
        settings[Storage.SdCardFolder] = onCard.toString()
        settings[Storage.UseSdCard] = true
        settings[Storage.HiddenFolder] = true
        access.problems[onPhone("Old")] = FolderProblem.NotAllowed
        access.sdCardProblem = SdCardProblem.Missing
        check()

        choices.giveUpProblems()

        // Files go to the hidden folder, so there was no reason to say anything about the others.
        assertEquals(onPhone("Old").path, settings[Storage.VideoFolder])
        assertEquals(onCard.toString(), settings[Storage.SdCardFolder])
        assertTrue(settings[Storage.UseSdCard])
    }

    @Test
    fun `a card only matters if files go there`() = runFolderTest {
        settings[Storage.SdCardFolder] = onCard.toString()
        access.sdCardProblem = SdCardProblem.NotAllowed
        check()
        assertNull(choices.sdCardProblem())

        settings[Storage.UseSdCard] = true
        assertEquals(SdCardProblem.NotAllowed, choices.sdCardProblem())

        settings[Storage.HiddenFolder] = true
        assertNull(choices.sdCardProblem())
    }

    @Test
    fun `folders that do not work can be given up all at once`() = runFolderTest {
        settings[Storage.VideoFolder] = onPhone("Old").path
        settings[Storage.AudioFolder] = onPhone("Music").path
        settings[Storage.SdCardFolder] = onCard.toString()
        settings[Storage.UseSdCard] = true
        access.problems[onPhone("Old")] = FolderProblem.NotAllowed
        access.sdCardProblem = SdCardProblem.NotAllowed
        check()

        choices.giveUpProblems()

        assertEquals("", settings[Storage.VideoFolder])
        assertEquals(onPhone("Music").path, settings[Storage.AudioFolder])
        assertEquals("", settings[Storage.SdCardFolder])
        assertFalse(settings[Storage.UseSdCard])
    }

    @Test
    fun `folders that work stay`() = runFolderTest {
        settings[Storage.VideoFolder] = onPhone("Movies").path
        useSdCard(onCard)

        choices.giveUpProblems()

        assertEquals(onPhone("Movies").path, settings[Storage.VideoFolder])
        assertEquals(onCard.toString(), settings[Storage.SdCardFolder])
        assertTrue(settings[Storage.UseSdCard])
    }
}
