package app.brokoli5191.selkie.settings

import android.os.Environment
import android.os.Environment.DIRECTORY_DOWNLOADS
import android.os.Environment.DIRECTORY_PICTURES
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.download.AudioConversion
import app.brokoli5191.selkie.download.AudioFormat
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.ConnectionSettings
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.OutputTemplate
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.SubtitleConversion
import app.brokoli5191.selkie.download.SubtitlePreferences
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.fakeSettings
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DownloadSettingsTest {
    private val settings = fakeSettings()
    private val archive = File("archive.txt")
    private val downloads = DownloadSettings(settings)
    private val usualFolder =
        File(Environment.getExternalStoragePublicDirectory(DIRECTORY_DOWNLOADS), "Selkie")

    private fun DownloadSettings(settings: Settings) =
        DownloadSettings(
            settings,
            CookieStore(ApplicationProvider.getApplicationContext()),
            archive,
        )

    /** Changes a single setting and expects that nothing else is different after that. */
    private fun <T> assertChanges(
        setting: Setting<T>,
        value: T,
        change: DownloadPreferences.() -> DownloadPreferences,
    ) {
        val settings = fakeSettings()
        settings[setting] = value
        assertEquals(
            setting.key,
            DownloadPreferences().change(),
            DownloadSettings(settings).preferences(MediaType.Video),
        )
    }

    private fun <T> assertReaches(
        setting: Setting<T>,
        value: T,
        change: ConnectionSettings.() -> ConnectionSettings,
    ) {
        val settings = fakeSettings()
        val usual = connectionOf(settings)
        settings[setting] = value
        assertEquals(setting.key, usual.change(), connectionOf(settings))
    }

    private fun connectionOf(settings: Settings): ConnectionSettings = runBlocking {
        DownloadSettings(settings).use { it }
    }

    @Test
    fun `every setting about formats reaches the download`() {
        assertChanges(Formats.Video, VideoFormat.Compatible) {
            copy(videoFormat = VideoFormat.Compatible)
        }
        assertChanges(Formats.MaxResolution, Resolution.P720) { copy(resolution = Resolution.P720) }
        assertChanges(Formats.MergeToMkv, true) { copy(mergeToMkv = true) }
        assertChanges(Formats.Quality, AudioQuality.Kbps128) {
            copy(audioQuality = AudioQuality.Kbps128)
        }
        assertChanges(Formats.PreferOriginalAudio, false) { copy(preferOriginalAudio = false) }
    }

    @Test
    fun `a sound is either taken as it is or converted`() {
        assertChanges(Formats.Audio, AudioChoice.M4a) { copy(audioFormat = AudioFormat.M4a) }
        assertChanges(Formats.Audio, AudioChoice.ToM4a) {
            copy(audioConversion = AudioConversion.M4a)
        }
    }

    @Test
    fun `every setting about extras, names and places reaches the download`() {
        assertChanges(Extras.Metadata, false) { copy(embedMetadata = false) }
        assertChanges(Extras.Thumbnail, true) { copy(embedThumbnail = true) }
        assertChanges(Extras.CropArtwork, true) { copy(cropArtwork = true) }
        assertChanges(Extras.SaveThumbnail, true) { copy(saveThumbnail = true) }
        assertChanges(Storage.NameTemplate, OutputTemplate.TITLE) {
            copy(outputTemplate = OutputTemplate.TITLE)
        }
        assertChanges(Storage.PlainNames, true) { copy(restrictFilenames = true) }
        assertChanges(Storage.FolderPerWebsite, true) { copy(folderPerWebsite = true) }
        assertChanges(Storage.FolderPerPlaylist, true) { copy(folderPerPlaylist = true) }
        assertChanges(Storage.HiddenFolder, true) { copy(hiddenFolder = true) }
        assertChanges(Behavior.Incognito, true) { copy(incognito = true) }
    }

    @Test
    fun `what belongs to a switch counts only while it is on`() {
        settings[Formats.Sorting] = "res:480"
        settings[Extras.SponsorCategories] = "sponsor,intro"
        settings[Subtitles.Languages] = "de"
        settings[Subtitles.Embed] = true
        assertEquals(DownloadPreferences(), downloads.preferences(MediaType.Video))

        settings[Formats.HasOwnSorting] = true
        settings[Extras.SponsorBlock] = true
        settings[Subtitles.IsOn] = true
        val preferences = downloads.preferences(MediaType.Video)

        assertEquals("res:480", preferences.customSorting)
        assertEquals("sponsor,intro", preferences.sponsorBlock)
        assertEquals("de", preferences.subtitles?.languages)
        assertTrue("MP4 is no good place for subtitles", preferences.mergeToMkv)
    }

    @Test
    fun `a single download can have subtitles or go without them`() {
        settings[Subtitles.Embed] = true

        val withThem = downloads.preferences(MediaType.Video, withSubtitles = true)
        settings[Subtitles.IsOn] = true
        val withoutThem = downloads.preferences(MediaType.Video, withSubtitles = false)

        assertEquals(true, withThem.subtitles?.embed)
        assertTrue(withThem.mergeToMkv)
        assertNull(withoutThem.subtitles)
        assertFalse("Nothing asks for MKV without subtitles", withoutThem.mergeToMkv)
    }

    @Test
    fun `every setting about subtitles reaches the download`() {
        fun <T> assertSubtitles(
            setting: Setting<T>,
            value: T,
            change: SubtitlePreferences.() -> SubtitlePreferences,
        ) {
            val settings = fakeSettings()
            settings[Subtitles.IsOn] = true
            val usual = DownloadSettings(settings).preferences(MediaType.Video).subtitles!!
            settings[setting] = value
            val changed = DownloadSettings(settings).preferences(MediaType.Video).subtitles
            assertEquals(setting.key, usual.change(), changed)
        }
        assertSubtitles(Subtitles.Automatic, true) { copy(automatic = true) }
        assertSubtitles(Subtitles.Translated, true) { copy(translated = true) }
        assertSubtitles(Subtitles.Embed, true) { copy(embed = true) }
        assertSubtitles(Subtitles.KeepFiles, true) { copy(keepFiles = true) }
        assertSubtitles(Subtitles.Conversion, SubtitleConversion.Srt) {
            copy(conversion = SubtitleConversion.Srt)
        }
    }

    @Test
    fun `every setting about the connection reaches yt-dlp`() {
        assertReaches(Connection.ForceIpv4, true) { copy(forceIpv4 = true) }
        assertReaches(Connection.Aria2c, true) { copy(useAria2c = true) }
        assertReaches(Connection.Fragments, 3) { copy(concurrentFragments = 3) }
        assertReaches(Behavior.Archive, true) { copy(archive = this@DownloadSettingsTest.archive) }
        assertReaches(Behavior.Verbose, true) { copy(verbose = true) }
    }

    // Each task knows whether it is private.
    @Test
    fun `incognito does not take the archive from what is in the queue already`() {
        settings[Behavior.Archive] = true
        settings[Behavior.Incognito] = true

        assertEquals(archive, connectionOf(settings).archive)
    }

    @Test
    fun `a proxy, a limit and another name count only while they are on`() {
        settings[Connection.Proxy] = "http://127.0.0.1:8080"
        settings[Connection.UserAgent] = "Browser"
        settings[Connection.MaxRate] = 500
        val usual = connectionOf(settings)
        assertEquals("", usual.proxy)
        assertEquals("", usual.userAgent)
        assertNull(usual.maxRate)

        settings[Connection.UseProxy] = true
        settings[Connection.SendUserAgent] = true
        settings[Connection.LimitRate] = true
        val changed = connectionOf(settings)
        assertEquals("http://127.0.0.1:8080", changed.proxy)
        assertEquals("Browser", changed.userAgent)
        assertEquals(500, changed.maxRate)
    }

    @Test
    fun `websites see the logins only if the user wants that, and nobody keeps the file`() {
        assertNull(connectionOf(settings).cookies)

        settings[Connection.Cookies] = true
        val lent = runBlocking {
            downloads.use { connection ->
                connection.cookies!!.also { assertTrue(it.exists()) }
            }
        }

        assertFalse(lent.exists())
    }

    @Test
    fun `everything has a usual place`() {
        val folders = downloads.folders()

        assertEquals(usualFolder, folders.video)
        assertEquals(File(usualFolder, "Audio"), folders.audio)
        assertEquals(
            File(Environment.getExternalStoragePublicDirectory(DIRECTORY_PICTURES), "Selkie"),
            folders.images,
        )
        assertEquals(usualFolder, downloads.commandFolder())
        assertEquals(File(usualFolder, ".tmp-debug"), folders.temporary)
        assertNull(folders.sdCard)
    }

    // At the start, each of them deletes the files that belong to none of its own downloads.
    @Test
    fun `apps next to each other do not share the folder for unfinished files`() {
        val id = "app.brokoli5191.selkie"

        assertEquals(".tmp", DownloadSettings.unfinishedFolder(id))
        assertEquals(".tmp-preview", DownloadSettings.unfinishedFolder("$id.preview"))
        assertEquals(".tmp-preview-debug", DownloadSettings.unfinishedFolder("$id.preview.debug"))
    }

    @Test
    fun `everything can have a place of its own`() {
        settings[Storage.AudioFolder] = "/storage/emulated/0/Music"
        assertEquals(File("/storage/emulated/0/Music"), downloads.folders().audio)
        assertEquals(usualFolder, downloads.folders().video)

        settings[Storage.VideoFolder] = "/storage/emulated/0/Movies"
        settings[Storage.ImageFolder] = "/storage/emulated/0/DCIM"
        assertEquals(File("/storage/emulated/0/Movies"), downloads.folders().video)
        assertEquals(File("/storage/emulated/0/DCIM"), downloads.folders().images)
        // Nobody knows what a command downloads, but mostly it is a video.
        assertEquals(File("/storage/emulated/0/Movies"), downloads.commandFolder())

        settings[Storage.CommandFolder] = "/storage/emulated/0/Commands"
        assertEquals(File("/storage/emulated/0/Commands"), downloads.commandFolder())
        assertEquals(File("/storage/emulated/0/Movies"), downloads.folders().video)
    }

    @Test
    fun `the SD card is used only if it is on and somebody has chosen a folder there`() {
        val link = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AMovies"
        settings[Storage.UseSdCard] = true
        assertNull(downloads.folders().sdCard)

        settings[Storage.SdCardFolder] = link
        assertEquals(link.toUri(), downloads.folders().sdCard)

        settings[Storage.UseSdCard] = false
        assertNull(downloads.folders().sdCard)
    }
}
