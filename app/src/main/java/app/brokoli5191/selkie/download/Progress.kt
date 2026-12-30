package app.brokoli5191.selkie.download

import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** How far a running task is. Changes several times a second and is never stored. */
data class Progress(
    val stage: Stage = Stage.Downloading,
    /** From 0 to 1, or null while nobody can tell. */
    val fraction: Float? = null,
    val bytesPerSecond: Long? = null,
    val secondsLeft: Int? = null,
    /** What there is of a live stream. Nobody knows how much of it is still to come. */
    val secondsRecorded: Int? = null,
    val bytesRecorded: Long? = null,
) {
    /** Whether something has arrived. */
    val hasBegun: Boolean
        get() = stage == Stage.Processing || (fraction ?: 0f) > 0f || (bytesPerSecond ?: 0) > 0

    /** Whether nothing is left but to put together what has been downloaded. */
    val isFinishing: Boolean
        get() = stage == Stage.Processing && (fraction == null || fraction >= 1f)

    enum class Stage {
        Downloading,
        /** A live stream does not answer, but it may come back. */
        Waiting,
        /** Merging, converting, cutting, embedding: needs no network any more. */
        Processing,
        /** The programs have to be unpacked before anything can begin. */
        SettingUp,
    }
}

/** What a single line of the output says about the progress. */
sealed interface ProgressLine {
    data class Transfer(
        /** `NA` for subtitles and the like, null if the line does not tell what it is about. */
        val formatId: String?,
        val fraction: Float?,
        val bytesPerSecond: Long? = null,
        val secondsLeft: Int? = null,
        val isFinished: Boolean = false,
        /** What aria2c calls the file, null if the line is not from there. */
        val aria2cId: String? = null,
        /** How much of it is there. Only yt-dlp says that as a number that somebody can measure. */
        val bytes: Long? = null,
    ) : ProgressLine

    /** ffmpeg says how much of the video is done, not how much of the file. */
    data class Played(val seconds: Float) : ProgressLine

    /**
     * @param step what yt-dlp calls it, for example `Metadata`
     * @param fileType the ending of the file that it is about
     */
    data class Processing(val step: String, val isFinished: Boolean, val fileType: String) :
        ProgressLine
}

/** Understands the lines about progress from yt-dlp, aria2c and ffmpeg. */
object ProgressParser {
    private const val TRANSFER = "selkie-transfer"
    private const val PROCESSING = "selkie-processing"

    /** For `--progress-template`, with everything the parser needs in fixed places. */
    const val TEMPLATE =
        "$TRANSFER|%(info.format_id)s|%(progress.status)s|%(progress.downloaded_bytes)s|" +
            "%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|" +
            "%(progress.fragment_index)s|%(progress.fragment_count)s"

    /** For `--progress-template` with the type `postprocess`. */
    const val PROCESSING_TEMPLATE =
        "$PROCESSING|%(progress.postprocessor)s|%(progress.status)s|%(info.ext)s"

    private val UNITS =
        mapOf("" to 1L, "K" to 1024L, "M" to 1024L * 1024, "G" to 1024L * 1024 * 1024)

    // [download]  12.3% of 45.67MiB at 1.23MiB/s ETA 00:32
    private val STANDARD = Regex("""^\[download\]\s+(\d+(?:\.\d+)?)% of""")
    private val STANDARD_ETA = Regex("""\bETA (?:(\d+):)?(\d+):(\d+)""")

    // [download]  255.00KiB at  509.24KiB/s (00:00:00)
    private val STANDARD_UNKNOWN_SIZE = Regex("""^\[download\]\s+[\d.]+\s*[KMGT]?i?B at """)

    // [#2089b0 400.0KiB/33.2MiB(1%) CN:1 DL:115.7KiB ETA:4m51s]
    private val ARIA2C =
        Regex(
            """^\[#(\w+) \S+/\S+?\((\d+)%\)(?:.*?\bDL:([\d.]+)([KMG]?)i?B)?""" +
                """(?:.*?\bETA:(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?)?""",
        )

    // [DL:3.2MiB][#2089b0 1.1MiB/2.0MiB(55%)][#6f2d11 0B/0B], for several files at the same time
    private val ARIA2C_SEVERAL = Regex("""^\[DL:([\d.]+)([KMG]?)i?B""")

    // frame=  123 fps= 25 q=-1.0 size=  1024kB time=00:00:05.12 bitrate=...
    private val FFMPEG = Regex("""^(?:frame|size)=.*\btime=(\d+):(\d+):(\d+(?:\.\d+)?)""")

    /** Returns null for lines that say nothing about the progress. */
    fun parse(line: String): ProgressLine? =
        when {
            line.startsWith("$TRANSFER|") -> parseTransfer(line.split('|'))
            line.startsWith("$PROCESSING|") -> parseProcessing(line.split('|'))
            line.startsWith("[download]") -> parseStandard(line)
            line.startsWith("[#") -> parseAria2c(line)
            line.startsWith("[DL:") -> parseSeveral(line)
            line.startsWith("frame=") || line.startsWith("size=") -> parseFfmpeg(line)
            else -> null
        }

    private fun parseTransfer(fields: List<String>): ProgressLine? {
        if (fields.size != 8) return null
        val isFinished = fields[2] == "finished"
        val downloaded = fields[3].toDoubleOrNull()
        val total = fields[4].toDoubleOrNull() ?: fields[5].toDoubleOrNull()
        val fragment = fields[6].toDoubleOrNull()
        val fragments = fields[7].toDoubleOrNull()
        return ProgressLine.Transfer(
            formatId = fields[1],
            fraction =
                if (isFinished) 1f else share(downloaded, total) ?: share(fragment, fragments),
            isFinished = isFinished,
            bytes = downloaded?.toLong(),
        )
    }

    private fun parseProcessing(fields: List<String>): ProgressLine? {
        if (fields.size != 4) return null
        return ProgressLine.Processing(fields[1], fields[2] == "finished", fileType = fields[3])
    }

    private fun parseStandard(line: String): ProgressLine? {
        val percent = STANDARD.find(line)?.groupValues?.get(1)?.toFloat()
        if (percent == null) {
            if (STANDARD_UNKNOWN_SIZE.find(line) == null) return null
            return ProgressLine.Transfer(formatId = null, fraction = null)
        }
        return ProgressLine.Transfer(
            formatId = null,
            fraction = percent / 100,
            secondsLeft = STANDARD_ETA.find(line)?.let { seconds(it.groupValues.drop(1)) },
        )
    }

    private fun parseAria2c(line: String): ProgressLine? {
        val (id, percent, speed, unit, h, m, s) = ARIA2C.find(line)?.destructured ?: return null
        return ProgressLine.Transfer(
            formatId = null,
            fraction = percent.toFloat() / 100,
            bytesPerSecond = bytes(speed, unit),
            secondsLeft =
                seconds(listOf(h, m, s)).takeIf {
                    h.isNotEmpty() || m.isNotEmpty() || s.isNotEmpty()
                },
            aria2cId = id,
        )
    }

    private fun parseSeveral(line: String): ProgressLine? {
        val (speed, unit) = ARIA2C_SEVERAL.find(line)?.destructured ?: return null
        return ProgressLine.Transfer(null, fraction = null, bytesPerSecond = bytes(speed, unit))
    }

    private fun parseFfmpeg(line: String): ProgressLine? {
        val (h, m, s) = FFMPEG.find(line)?.destructured ?: return null
        return ProgressLine.Played(h.toInt() * 3600 + m.toInt() * 60 + s.toFloat())
    }

    private fun bytes(number: String, unit: String): Long? =
        number.toDoubleOrNull()?.let { (it * UNITS.getValue(unit)).toLong() }

    private fun seconds(parts: List<String>): Int =
        parts.fold(0) { sum, part -> sum * 60 + (part.toIntOrNull() ?: 0) }

    private fun share(part: Double?, whole: Double?): Float? =
        if (part == null || whole == null || whole <= 0) null
        else (part / whole).toFloat().coerceIn(0f, 1f)
}

/**
 * Turns the progress of single streams into that of the whole task. Usually there are two streams,
 * a large one with the video and a small one with the sound, and without this the bar would run
 * from start to end twice.
 *
 * @param clips the length of every clip in seconds, empty to download everything
 */
class ProgressTracker(
    private val clips: List<Int> = emptyList(),
    private val time: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
    private class Stream(val weight: Double, var fraction: Float = 0f)

    private var streams = emptyMap<String, Stream>()
    private val aria2cStreams = mutableMapOf<String, Stream>()

    /** What somebody wants to know now, and what the rest will probably be like. */
    private var speed = SpeedMeter(time, NOW)
    private var pace = SpeedMeter(time, LATELY)

    /** aria2c downloads the pieces of a stream like files, and the lines are about one of them. */
    private var isInPieces = false

    // The parts of a post, and the clips of each part.
    private var isAnnounced = false
    private var position = 1
    private var count = 1
    private var clip = 0
    private var clipSeconds = 0f
    private var isClipFinished = false

    private var isLive = false
    private var latest = Progress()

    /** Has to be called whenever the download of a new medium begins. */
    fun begin(media: AnnouncedMedia) {
        // Every clip is announced like a video of its own, with the position of the whole one.
        clip =
            when {
                media.position != position -> 0
                isClipFinished -> clip + 1
                else -> clip
            }
        clipSeconds = 0f
        isClipFinished = false
        isAnnounced = true
        position = media.position
        count = media.count
        isLive = media.info.isLive
        streams = weigh(media.info.streams)
        aria2cStreams.clear()
        speed = SpeedMeter(time, NOW)
        pace = SpeedMeter(time, LATELY)
        isInPieces = false
        latest = Progress()
    }

    /** Returns the new state if [line] changes it, otherwise null. */
    fun update(line: String): Progress? {
        if (TOTAL_FRAGMENTS in line) isInPieces = true
        val progress =
            when (val parsed = ProgressParser.parse(line)) {
                is ProgressLine.Transfer ->
                    if (clips.isEmpty()) transfer(parsed) else clipTransfer(parsed)

                is ProgressLine.Played -> played(parsed.seconds)
                is ProgressLine.Processing -> processing()
                null -> null
            }
        if (progress == null || progress == latest) return null
        latest = progress
        return progress
    }

    private fun transfer(line: ProgressLine.Transfer): Progress? {
        val isPiece = isInPieces && line.aria2cId != null
        val fraction = line.fraction.takeUnless { isPiece }
        // Only aria2c leaves the last line about a file to yt-dlp.
        if (line.aria2cId == null && line.fraction == 1f) isInPieces = false
        if (streams.isEmpty()) {
            return Progress(
                fraction = fraction?.let(::inPost),
                bytesPerSecond = speedOf(line),
                secondsLeft = if (isPiece) null else secondsLeft(line, stream = null),
            )
        }
        val stream = streamOf(line) ?: return null
        // The size can be an estimate that grows during the download.
        if (fraction != null) stream.fraction = maxOf(stream.fraction, fraction)
        val total = streams.values.sumOf { it.weight * it.fraction }.toFloat()
        return Progress(
            fraction = inPost(total).takeIf { fraction != null || total > 0 },
            bytesPerSecond = speedOf(line),
            secondsLeft = if (isPiece) null else secondsLeft(line, stream),
        )
    }

    private fun speedOf(line: ProgressLine.Transfer): Long? =
        if (line.bytes == null) line.bytesPerSecond else speed.measure(line.formatId, line.bytes)

    private fun streamOf(line: ProgressLine.Transfer): Stream? {
        // Subtitles are transferred as well, but they are too small to be counted.
        if (line.formatId != null) return streams[line.formatId]
        val unfinished = streams.values.filter { it.fraction < 1f }
        if (line.aria2cId == null) return unfinished.firstOrNull()
        // aria2c does not know the names, but the streams are downloaded one after the other.
        return aria2cStreams[line.aria2cId]
            ?: (unfinished - aria2cStreams.values).firstOrNull()?.also {
                aria2cStreams[line.aria2cId] = it
            }
    }

    /**
     * The speed stays about the same, so whatever comes after this file takes as long as its size
     * tells. The other streams are as large as their weight says, and the other parts of a post as
     * large as this one.
     *
     * @return null if nobody knows how large the file is, or as long as nothing arrives
     */
    private fun secondsLeft(line: ProgressLine.Transfer, stream: Stream?): Int? {
        val file = secondsForAll(line) ?: return null
        val left = 1.0 - (line.fraction ?: return null)
        val part = file / (stream?.weight ?: 1.0)
        val others = streams.values.filter { it !== stream }.sumOf { it.weight * (1 - it.fraction) }
        return (file * left + part * (others + count - position)).roundToInt()
    }

    /** How long the whole file takes. aria2c has its own idea of that. */
    private fun secondsForAll(line: ProgressLine.Transfer): Double? {
        val fraction = line.fraction?.toDouble()
        if (line.bytes == null) {
            val left = line.secondsLeft ?: return null
            return if (fraction == null || fraction >= 1) null else left / (1 - fraction)
        }
        val bytesPerSecond = pace.measure(line.formatId, line.bytes) ?: return null
        return if (fraction == null || fraction <= 0 || bytesPerSecond <= 0) null
        else line.bytes / fraction / bytesPerSecond
    }

    /**
     * Mostly ffmpeg downloads the clips, and yt-dlp has only something to say when one is complete.
     * It downloads the fragments of others by itself, and then ffmpeg only cuts them.
     */
    private fun clipTransfer(line: ProgressLine.Transfer): Progress? {
        val stream = streams[line.formatId]
        when {
            line.formatId == SUBTITLES -> return null
            stream != null -> stream.fraction = maxOf(stream.fraction, line.fraction ?: 0f)
            // Picture and sound together have a name of their own.
            line.isFinished -> streams.values.forEach { it.fraction = 1f }
            else -> return null
        }
        isClipFinished = streams.values.all { it.fraction >= 1f }
        if (isClipFinished) return inClips(Float.MAX_VALUE)
        val fraction = streams.values.sumOf { it.weight * it.fraction }.toFloat()
        return inClips(fraction * clips.getOrElse(clip) { 0 })?.copy(bytesPerSecond = speedOf(line))
    }

    private fun played(seconds: Float): Progress? =
        when {
            latest.stage == Progress.Stage.Processing -> null
            isLive -> Progress(secondsRecorded = seconds.toInt())
            else -> inClips(seconds)
        }

    private fun inClips(seconds: Float): Progress? {
        val total = clips.sum()
        if (total <= 0) return null
        val length = clips.getOrElse(clip) { 0 }
        clipSeconds = maxOf(clipSeconds, seconds)
        // The last key frame can be behind the end of the clip.
        val done = clips.take(clip).sum() + clipSeconds.coerceAtMost(length.toFloat())
        return Progress(fraction = inPost(done / total))
    }

    private fun processing(): Progress? {
        // Some steps run before the download, for example the one that asks SponsorBlock.
        val isDownloaded =
            when {
                clips.isNotEmpty() -> isClipFinished
                streams.isEmpty() -> latest.fraction == 1f
                else -> streams.values.all { it.fraction >= 1f }
            }
        if (!isDownloaded) return null
        // Nobody knows how many videos a command still has before it.
        val isLast = isAnnounced && position >= count && clip >= clips.lastIndex
        return Progress(Progress.Stage.Processing, if (isLast) null else latest.fraction)
    }

    private fun inPost(fraction: Float): Float = (position - 1 + fraction) / count

    /** By size if it is known, else by bitrate. Together the weights are 1. */
    private fun weigh(streams: List<MediaStream>): Map<String, Stream> {
        val sizes = streams.map { it.size?.toDouble() }
        val bitrates = streams.map { it.bitrate }
        val weights =
            when {
                sizes.all { it != null } -> sizes.map { it!! }
                bitrates.all { it != null } -> bitrates.map { it!! }
                else -> streams.map { 1.0 }
            }
        val sum = weights.sum()
        return streams
            .zip(weights) { stream, weight -> stream.formatId to Stream(weight / sum) }
            .toMap()
    }

    private companion object {
        /** `[hlsnative] Total fragments: 8` stands right before the download of such a stream. */
        const val TOTAL_FRAGMENTS = "] Total fragments: "
        const val SUBTITLES = "NA"

        /**
         * Averages of the speed. A short moment without a signal shall not double the time left.
         */
        val NOW = 5.seconds
        val LATELY = 20.seconds
    }
}
