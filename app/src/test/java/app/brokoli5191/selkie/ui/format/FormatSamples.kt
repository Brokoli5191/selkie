package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.download.Chapter
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.SubtitleFormat
import app.brokoli5191.selkie.download.VideoInfo

/** Answers of yt-dlp, shortened. The names of formats are those that YouTube really has. */
internal object FormatSamples {
    private const val MB = 1e6

    /** A picture without sound. */
    fun picture(
        id: String,
        height: Int,
        codec: String,
        megabytes: Double? = null,
        extension: String = if (codec.startsWith("vp")) "webm" else "mp4",
        fps: Int = 30,
        note: String? = "${height}p",
        bitrate: Double? = null,
    ) =
        Format(
            formatId = id,
            url = "https://cdn.example.com/$id",
            ext = extension,
            vcodec = codec,
            acodec = "none",
            width = height * 16.0 / 9,
            height = height.toDouble(),
            tbr = bitrate,
            fileSize = megabytes?.times(MB),
            fps = fps.toDouble(),
            note = note,
        )

    fun sound(
        id: String,
        bitrate: Double?,
        codec: String,
        megabytes: Double? = null,
        extension: String = if (codec == "opus") "webm" else "m4a",
        note: String? = null,
        language: String? = null,
        languagePreference: Double? = null,
    ) =
        Format(
            formatId = id,
            url = "https://cdn.example.com/$id",
            ext = extension,
            vcodec = "none",
            acodec = codec,
            tbr = bitrate,
            fileSize = megabytes?.times(MB),
            note = note,
            language = language,
            languagePreference = languagePreference,
        )

    fun both(id: String, height: Int?, megabytes: Double? = null, note: String? = null) =
        Format(
            formatId = id,
            url = "https://cdn.example.com/$id",
            ext = "mp4",
            vcodec = "avc1.42001E",
            acodec = "mp4a.40.2",
            width = height?.let { it * 16.0 / 9 },
            height = height?.toDouble(),
            fileSize = megabytes?.times(MB),
            note = note,
        )

    /** The small pictures that a website shows above its seek bar. */
    val storyboard =
        Format("sb0", ext = "mhtml", vcodec = "none", acodec = "none", note = "storyboard")

    val english = sound("140", 129.5, "mp4a.40.2", 12.2, note = "medium")
    val best = picture("399", 1080, "av01.0.09M.08", 172.0, fps = 60, note = "1080p60")

    /** The order is that of yt-dlp, which ends with the best one. */
    private val pictures =
        listOf(
            picture("160", 144, "avc1.4d400c", 4.1),
            picture("278", 144, "vp9", 5.0),
            picture("394", 144, "av01.0.00M.08", 4.4),
            picture("133", 240, "avc1.4d4015", 8.8),
            picture("242", 240, "vp9", 9.9),
            picture("395", 240, "av01.0.00M.08", 8.2),
            picture("134", 360, "avc1.4d401e", 18.4),
            picture("243", 360, "vp9", 21.7),
            picture("396", 360, "av01.0.01M.08", 16.3),
            picture("135", 480, "avc1.4d401f", 34.0),
            picture("244", 480, "vp9", 36.8),
            picture("397", 480, "av01.0.04M.08", 29.1),
            picture("298", 720, "avc1.4d4020", 91.0, fps = 60, note = "720p60"),
            picture("302", 720, "vp9", 88.0, fps = 60, note = "720p60"),
            picture("398", 720, "av01.0.08M.08", 71.0, fps = 60, note = "720p60"),
            picture("299", 1080, "avc1.64002a", 190.0, fps = 60, note = "1080p60"),
            picture("303", 1080, "vp9", 184.0, fps = 60, note = "1080p60"),
            best,
        )

    /** As on YouTube: picture and sound are apart, and only a small video has both. */
    val video =
        VideoInfo(
            id = "1",
            title = "How sea caves are made",
            extractorKey = "Youtube",
            webpageUrl = "https://example.com/watch?v=1",
            uploader = "Coast and Tide",
            thumbnail = "https://example.com/wide",
            duration = 754.0,
            formats =
                listOf(
                    storyboard,
                    sound("249", 50.1, "opus", 4.8, note = "low"),
                    sound("250", 66.4, "opus", 6.3, note = "low"),
                    english,
                    sound("251-drc", 131.0, "opus", 12.4, note = "medium, DRC"),
                    sound("251", 130.6, "opus", 12.3, note = "medium"),
                ) + pictures.take(8) + both("18", 360, 39.0, "360p") + pictures.drop(8),
            requestedFormats = listOf(best, english),
            ext = "mp4",
            chapters = List(8) { Chapter("Part ${it + 1}", it * 90.0, (it + 1) * 90.0) },
            subtitles =
                mapOf(
                    "en" to listOf(SubtitleFormat("vtt", name = "English")),
                    "de" to listOf(SubtitleFormat("vtt", name = "German")),
                    "nl" to listOf(SubtitleFormat("vtt", name = "Dutch")),
                ),
            automaticCaptions =
                mapOf(
                    "en-orig" to listOf(SubtitleFormat("vtt", name = "English (Original)")),
                    "en" to listOf(SubtitleFormat("vtt", name = "English")),
                ),
        )

    /** Many people have translated it. */
    val subtitled =
        video.copy(
            subtitles =
                listOf("en", "de", "nl", "cs", "it", "pl", "pt-BR", "zh-Hans").associateWith {
                    listOf(SubtitleFormat("vtt"))
                },
        )

    /** Spoken in three languages. */
    val dubbed =
        video.copy(
            formats =
                listOf(
                    dub("140-0", "de", "German"),
                    dub("140-1", "fr", "French"),
                    dub("140-2", "en-US", "English (US) original", 10.0),
                    best,
                ),
            requestedFormats = listOf(best, dub("140-2", "en-US", "English (US) original", 10.0)),
        )

    private fun dub(id: String, language: String, name: String, preference: Double = -1.0) =
        sound(
            id = id,
            bitrate = 129.5,
            codec = "mp4a.40.2",
            megabytes = 12.2,
            note = "$name, medium",
            language = language,
            languagePreference = preference,
        )

    val song =
        VideoInfo(
            id = "2",
            title = "Lanterns",
            extractorKey = "Bandcamp",
            webpageUrl = "https://example.com/lanterns",
            uploader = "Marta Holub",
            thumbnail = "https://example.com/cover",
            duration = 214.0,
            formats =
                listOf(
                    sound("mp3-128", 128.0, "mp3", extension = "mp3"),
                    sound("aac-hi", 256.0, "mp4a.40.2", 6.9),
                    sound("vorbis", 320.0, "vorbis", 8.5, extension = "ogg"),
                    sound("flac", 912.0, "flac", 24.4, extension = "flac"),
                ),
            formatId = "flac",
            ext = "flac",
            vcodec = "none",
            acodec = "flac",
            tbr = 912.0,
            fileSize = 24.4 * MB,
        )

    /** A link to a file. There is nothing to choose. */
    val file =
        VideoInfo(
            id = "3",
            title = "harbour-2024",
            extractorKey = "Generic",
            webpageUrl = "https://example.com/harbour-2024.mp4",
            formatId = "0",
            ext = "mp4",
        )
}
