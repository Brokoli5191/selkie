package app.brokoli5191.selkie.settings

import android.os.Environment
import androidx.core.net.toUri
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.download.ConnectionSettings
import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.SubtitlePreferences
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.Folders
import java.io.File

/**
 * What the settings say, in the form that the download code wants.
 *
 * @param archive the file in which yt-dlp notes what it has downloaded
 */
class DownloadSettings(
    private val settings: Settings,
    private val cookies: CookieStore,
    val archive: File,
) : Connections {

    /**
     * The start for a new download. In the sheet the user can change some of it.
     *
     * @param withSubtitles somebody may want them for a single download, whatever the settings say
     */
    fun preferences(
        type: MediaType,
        withSubtitles: Boolean = settings[Subtitles.IsOn],
    ): DownloadPreferences {
        val subtitles = subtitles().takeIf { withSubtitles }
        val audio = settings[Formats.Audio]
        return DownloadPreferences(
            type = type,
            videoFormat = settings[Formats.Video],
            resolution = settings[Formats.MaxResolution],
            audioFormat = audio.format,
            audioQuality = settings[Formats.Quality],
            audioConversion = audio.conversion,
            preferOriginalAudio = settings[Formats.PreferOriginalAudio],
            customSorting = if (settings[Formats.HasOwnSorting]) settings[Formats.Sorting] else "",
            subtitles = subtitles,
            // MP4 can hold only one kind of subtitles, and players often ignore them there.
            mergeToMkv = subtitles?.embed == true || settings[Formats.MergeToMkv],
            embedMetadata = settings[Extras.Metadata],
            embedThumbnail = settings[Extras.Thumbnail],
            cropArtwork = settings[Extras.CropArtwork],
            saveThumbnail = settings[Extras.SaveThumbnail],
            sponsorBlock =
                if (settings[Extras.SponsorBlock]) settings[Extras.SponsorCategories] else "",
            outputTemplate = settings[Storage.NameTemplate],
            restrictFilenames = settings[Storage.PlainNames],
            folderPerWebsite = settings[Storage.FolderPerWebsite],
            folderPerPlaylist = settings[Storage.FolderPerPlaylist],
            hiddenFolder = settings[Storage.HiddenFolder],
            incognito = settings[Behavior.Incognito],
        )
    }

    private fun subtitles() =
        SubtitlePreferences(
            languages = settings[Subtitles.Languages],
            automatic = settings[Subtitles.Automatic],
            translated = settings[Subtitles.Translated],
            embed = settings[Subtitles.Embed],
            keepFiles = settings[Subtitles.KeepFiles],
            conversion = settings[Subtitles.Conversion],
        )

    override suspend fun <T> use(block: suspend (ConnectionSettings) -> T): T {
        val connection =
            ConnectionSettings(
                userAgent =
                    if (settings[Connection.SendUserAgent]) settings[Connection.UserAgent] else "",
                proxy = if (settings[Connection.UseProxy]) settings[Connection.Proxy] else "",
                forceIpv4 = settings[Connection.ForceIpv4],
                useAria2c = settings.usesAria2c,
                concurrentFragments = settings.parallelParts,
                maxRate = settings[Connection.MaxRate].takeIf { settings[Connection.LimitRate] },
                // What is private does not use it. That was decided when it was queued.
                archive = archive.takeIf { settings[Behavior.Archive] },
                verbose = settings[Behavior.Verbose],
            )
        return if (settings[Connection.Cookies])
            cookies.lend { block(connection.copy(cookies = it)) }
        else block(connection)
    }

    fun folders(): Folders =
        Folders(
            video = folder(MediaType.Video),
            audio = folder(MediaType.Audio),
            images = folder(MediaType.Image),
            hidden = File(downloads, ".Selkie"),
            temporary = File(downloads, "Selkie/${unfinishedFolder(BuildConfig.APPLICATION_ID)}"),
            sdCard =
                settings[Storage.SdCardFolder]
                    .takeIf { settings[Storage.UseSdCard] && it.isNotEmpty() }
                    ?.toUri(),
        )

    private fun folder(type: MediaType): File =
        settings[folderSetting(type)].takeIf(String::isNotEmpty)?.let(::File) ?: defaultFolder(type)

    /** Where files of custom commands go unless the command says something else. */
    fun commandFolder(): File =
        settings[Storage.CommandFolder].takeIf(String::isNotEmpty)?.let(::File)
            ?: folder(MediaType.Video)

    companion object {
        private val downloads: File
            get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

        /**
         * The name of the folder for unfinished files. A preview can be installed next to Selkie,
         * and at its start, each of them deletes in there what belongs to none of its own
         * downloads.
         */
        internal fun unfinishedFolder(applicationId: String): String =
            ".tmp" + applicationId.removePrefix("app.brokoli5191.selkie").replace('.', '-')

        fun folderSetting(type: MediaType): Setting<String> =
            when (type) {
                MediaType.Video -> Storage.VideoFolder
                MediaType.Audio -> Storage.AudioFolder
                MediaType.Image -> Storage.ImageFolder
            }

        /** Where files go as long as nobody has chosen another folder. */
        fun defaultFolder(type: MediaType): File =
            when (type) {
                MediaType.Video -> File(downloads, "Selkie")
                MediaType.Audio -> File(downloads, "Selkie/Audio")
                MediaType.Image ->
                    File(
                        Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_PICTURES,
                        ),
                        "Selkie",
                    )
            }
    }
}
