package app.brokoli5191.selkie.settings

import android.content.Context
import android.net.Uri
import android.os.Environment
import app.brokoli5191.selkie.App
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.download.AudioConversion
import app.brokoli5191.selkie.download.AudioFormat
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.ConnectionSettings
import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.SubtitleConversion
import app.brokoli5191.selkie.download.SubtitlePreferences
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.Folders
import app.brokoli5191.selkie.util.ARIA2C
import app.brokoli5191.selkie.util.AUDIO_CONVERSION_FORMAT
import app.brokoli5191.selkie.util.AUDIO_CONVERT
import app.brokoli5191.selkie.util.AUDIO_FORMAT
import app.brokoli5191.selkie.util.AUDIO_QUALITY
import app.brokoli5191.selkie.util.AUTO_SUBTITLE
import app.brokoli5191.selkie.util.AUTO_TRANSLATED_SUBTITLES
import app.brokoli5191.selkie.util.COMMAND_DIRECTORY
import app.brokoli5191.selkie.util.CONCURRENT
import app.brokoli5191.selkie.util.CONVERT_M4A
import app.brokoli5191.selkie.util.CONVERT_SUBTITLE
import app.brokoli5191.selkie.util.COOKIES
import app.brokoli5191.selkie.util.CROP_ARTWORK
import app.brokoli5191.selkie.util.DEBUG
import app.brokoli5191.selkie.util.DOWNLOAD_ARCHIVE
import app.brokoli5191.selkie.util.EMBED_METADATA
import app.brokoli5191.selkie.util.EMBED_SUBTITLE
import app.brokoli5191.selkie.util.EMBED_THUMBNAIL
import app.brokoli5191.selkie.util.EXTRACT_AUDIO
import app.brokoli5191.selkie.util.FORCE_IPV4
import app.brokoli5191.selkie.util.FORMAT_COMPATIBILITY
import app.brokoli5191.selkie.util.FORMAT_SORTING
import app.brokoli5191.selkie.util.KEEP_SUBTITLE_FILES
import app.brokoli5191.selkie.util.MAX_RATE
import app.brokoli5191.selkie.util.MERGE_OUTPUT_MKV
import app.brokoli5191.selkie.util.OUTPUT_TEMPLATE
import app.brokoli5191.selkie.util.PREFER_ORIGINAL_AUDIO
import app.brokoli5191.selkie.util.PRIVATE_DIRECTORY
import app.brokoli5191.selkie.util.PRIVATE_MODE
import app.brokoli5191.selkie.util.PROXY
import app.brokoli5191.selkie.util.PROXY_URL
import app.brokoli5191.selkie.util.PreferenceUtil
import app.brokoli5191.selkie.util.PreferenceUtil.getBoolean
import app.brokoli5191.selkie.util.PreferenceUtil.getInt
import app.brokoli5191.selkie.util.PreferenceUtil.getString
import app.brokoli5191.selkie.util.RATE_LIMIT
import app.brokoli5191.selkie.util.RESTRICT_FILENAMES
import app.brokoli5191.selkie.util.SDCARD_DOWNLOAD
import app.brokoli5191.selkie.util.SDCARD_URI
import app.brokoli5191.selkie.util.SORTING_FIELDS
import app.brokoli5191.selkie.util.SPONSORBLOCK
import app.brokoli5191.selkie.util.SUBDIRECTORY_EXTRACTOR
import app.brokoli5191.selkie.util.SUBDIRECTORY_PLAYLIST_TITLE
import app.brokoli5191.selkie.util.SUBTITLE
import app.brokoli5191.selkie.util.SUBTITLE_LANGUAGE
import app.brokoli5191.selkie.util.THUMBNAIL
import app.brokoli5191.selkie.util.USER_AGENT
import app.brokoli5191.selkie.util.USER_AGENT_STRING
import app.brokoli5191.selkie.util.USE_CUSTOM_AUDIO_PRESET
import app.brokoli5191.selkie.util.VIDEO_FORMAT
import app.brokoli5191.selkie.util.VIDEO_QUALITY
import java.io.File

/** What the settings say, in the form that the download code wants. */
class DownloadSettings(private val context: Context, private val cookies: CookieStore) :
    Connections {

    /** The start for a new download. In the sheet the user can change some of it. */
    fun preferences(): DownloadPreferences {
        val hasAudioPreset = USE_CUSTOM_AUDIO_PRESET.getBoolean()
        val subtitles = subtitles().takeIf { SUBTITLE.getBoolean() }
        return DownloadPreferences(
            type = if (EXTRACT_AUDIO.getBoolean()) MediaType.Audio else MediaType.Video,
            videoFormat =
                if (VIDEO_FORMAT.getInt() == FORMAT_COMPATIBILITY) VideoFormat.Compatible
                else VideoFormat.Quality,
            resolution = Resolution.entries.at(VIDEO_QUALITY.getInt()),
            audioFormat =
                if (hasAudioPreset) AudioFormat.entries.at(AUDIO_FORMAT.getInt())
                else AudioFormat.Any,
            audioQuality =
                if (hasAudioPreset) AudioQuality.entries.at(AUDIO_QUALITY.getInt())
                else AudioQuality.Highest,
            audioConversion =
                when {
                    !hasAudioPreset || !AUDIO_CONVERT.getBoolean() -> AudioConversion.None
                    AUDIO_CONVERSION_FORMAT.getInt() == CONVERT_M4A -> AudioConversion.M4a
                    else -> AudioConversion.Mp3
                },
            preferOriginalAudio = PREFER_ORIGINAL_AUDIO.getBoolean(),
            customSorting = if (FORMAT_SORTING.getBoolean()) SORTING_FIELDS.getString() else "",
            subtitles = subtitles,
            // MP4 can hold only one kind of subtitles, and players often ignore them there.
            mergeToMkv = subtitles?.embed == true || MERGE_OUTPUT_MKV.getBoolean(),
            embedMetadata = EMBED_METADATA.getBoolean(),
            embedThumbnail = EMBED_THUMBNAIL.getBoolean(),
            cropArtwork = CROP_ARTWORK.getBoolean(),
            saveThumbnail = THUMBNAIL.getBoolean(),
            sponsorBlock =
                if (SPONSORBLOCK.getBoolean()) PreferenceUtil.getSponsorBlockCategories() else "",
            outputTemplate = OUTPUT_TEMPLATE.getString(),
            restrictFilenames = RESTRICT_FILENAMES.getBoolean(),
            folderPerWebsite = SUBDIRECTORY_EXTRACTOR.getBoolean(),
            folderPerPlaylist = SUBDIRECTORY_PLAYLIST_TITLE.getBoolean(),
            hiddenFolder = PRIVATE_DIRECTORY.getBoolean(),
            incognito = PRIVATE_MODE.getBoolean(),
        )
    }

    private fun subtitles() =
        SubtitlePreferences(
            languages = SUBTITLE_LANGUAGE.getString(),
            automatic = AUTO_SUBTITLE.getBoolean(),
            translated = AUTO_TRANSLATED_SUBTITLES.getBoolean(),
            embed = EMBED_SUBTITLE.getBoolean(),
            keepFiles = KEEP_SUBTITLE_FILES.getBoolean(),
            conversion = SubtitleConversion.entries.at(CONVERT_SUBTITLE.getInt()),
        )

    override suspend fun <T> use(block: suspend (ConnectionSettings) -> T): T {
        val settings =
            ConnectionSettings(
                userAgent = if (USER_AGENT.getBoolean()) USER_AGENT_STRING.getString() else "",
                proxy = if (PROXY.getBoolean()) PROXY_URL.getString() else "",
                forceIpv4 = FORCE_IPV4.getBoolean(),
                useAria2c = ARIA2C.getBoolean(),
                concurrentFragments = CONCURRENT.getInt(),
                maxRate = if (RATE_LIMIT.getBoolean()) MAX_RATE.getString().toIntOrNull() else null,
                archive = File(context.filesDir, ARCHIVE).takeIf { DOWNLOAD_ARCHIVE.getBoolean() },
                verbose = DEBUG.getBoolean(),
            )
        return if (COOKIES.getBoolean()) cookies.lend { block(settings.copy(cookies = it)) }
        else block(settings)
    }

    fun folders(): Folders {
        val downloads = publicFolder(Environment.DIRECTORY_DOWNLOADS)
        return Folders(
            video = File(App.videoDownloadDir),
            audio = File(App.audioDownloadDir),
            images = File(publicFolder(Environment.DIRECTORY_PICTURES), "Selkie"),
            hidden = File(downloads, ".Selkie"),
            temporary = File(downloads, "Selkie/.tmp"),
            sdCard =
                SDCARD_URI.getString()
                    .takeIf { SDCARD_DOWNLOAD.getBoolean() && it.isNotEmpty() }
                    ?.let(Uri::parse),
        )
    }

    /** Where files of custom commands go unless the command says something else. */
    fun commandFolder(): File? =
        COMMAND_DIRECTORY.getString().takeIf(String::isNotEmpty)?.let(::File)

    private fun publicFolder(type: String): File =
        Environment.getExternalStoragePublicDirectory(type)

    private fun <T> List<T>.at(setting: Int): T = getOrElse(setting) { first() }

    companion object {
        /** In the folder for private files. */
        const val ARCHIVE = "archive.txt"
    }
}
