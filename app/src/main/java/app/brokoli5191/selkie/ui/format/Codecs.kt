package app.brokoli5191.selkie.ui.format

/**
 * What people call a codec. Websites write it in many ways, and what follows a dot is the profile,
 * as in `avc1.640028`. A codec that is not known here keeps its own name.
 *
 * @param codec what yt-dlp says
 * @return null if there is no codec or yt-dlp does not know it
 */
fun codecName(codec: String?): String? {
    val parts = codec.orEmpty().trim().lowercase().split('.')
    return when (val name = parts.first()) {
        "",
        "none" -> null

        "avc1",
        "avc2",
        "avc3",
        "avc4",
        "h264",
        "x264" -> "H.264"

        "hev1",
        "hev2",
        "hvc1",
        "hevc",
        "h265",
        "x265" -> "H.265"

        "dvh1",
        "dvhe" -> "Dolby Vision"

        "av01",
        "av1" -> "AV1"

        "vp09",
        "vp9" -> "VP9"

        "vp08",
        "vp8" -> "VP8"

        "h263" -> "H.263"
        "mp4v" -> "MPEG-4"
        "theora" -> "Theora"
        "mp4a" -> mp4SoundName(parts.drop(1))
        "aac" -> "AAC"
        "opus" -> "Opus"
        "vorbis" -> "Vorbis"

        "ac3",
        "ac-3" -> "AC-3"

        "eac3",
        "ec-3" -> "E-AC-3"

        "ac-4" -> "AC-4"

        "dts",
        "dtsc",
        "dtse",
        "dtsh",
        "dtsl" -> "DTS"

        "mp3",
        "flac",
        "alac",
        "wav" -> name.uppercase()

        else -> codec?.trim()?.substringBefore('.')
    }
}

/**
 * MP4 has one name for nearly every sound, and only numbers tell which one it is.
 *
 * @param type the numbers of `mp4a.40.2`, as registered on mp4ra.org
 */
private fun mp4SoundName(type: List<String>): String =
    when (type.joinToString(".")) {
        "40.34",
        "69",
        "6b" -> "MP3"

        "a5" -> "AC-3"
        "a6" -> "E-AC-3"
        "ad" -> "Opus"
        else -> "AAC"
    }
