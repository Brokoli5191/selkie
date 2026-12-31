package app.brokoli5191.selkie.ui.format

/**
 * Formats that end up in one file: a video with any number of sounds, or a single sound, or one
 * format that has both.
 */
data class Combination(val formats: List<FormatOption>) {
    constructor(vararg formats: FormatOption) : this(formats.asList())

    /** The one that has no sound of its own. */
    private val video: FormatOption?
        get() = formats.find { it.parts == FormatParts.VideoOnly }

    private val sounds: List<FormatOption>
        get() = formats.filter { it.parts == FormatParts.SoundOnly }

    val ids: List<String>
        get() = formats.map { it.id }

    /** In bytes, or null if one of them has no known size. */
    val size: Long?
        get() = formats.map { it.stream.size ?: return null }.sum().takeIf { it > 0 }

    /** Whether [size] is not what the website says, but only what follows from the bitrate. */
    val isEstimate: Boolean
        get() = formats.any { it.stream.isEstimate }

    val isSilent: Boolean
        get() = formats.isNotEmpty() && formats.none { it.stream.hasAudio }

    val isOnlySound: Boolean
        get() = formats.isNotEmpty() && formats.none { it.stream.hasVideo }

    val hasSeveralSounds: Boolean
        get() = sounds.size > 1

    /** Whether another sound would come along instead of taking the place of the chosen one. */
    val takesSeveralSounds: Boolean
        get() = video != null

    operator fun contains(option: FormatOption): Boolean = option.id in ids

    /**
     * What is chosen after a tap on [option]. There always is something: only a sound that comes
     * with a video can be taken away, everything else stays until another one takes its place.
     *
     * @param usualSound goes with a video if no sound was chosen before
     */
    fun choose(option: FormatOption, usualSound: FormatOption?): Combination =
        when (option.parts) {
            FormatParts.VideoWithSound -> Combination(option)
            FormatParts.VideoOnly -> chooseVideo(option, usualSound)
            FormatParts.SoundOnly -> chooseSound(option)
        }

    /**
     * Only the sound. If there are several, the first one is left.
     *
     * @param usualSound is chosen if there was none that can be alone
     */
    fun withoutVideo(usualSound: FormatOption?): Combination =
        Combination(listOfNotNull(sounds.firstOrNull() ?: usualSound))

    private fun chooseVideo(option: FormatOption, usualSound: FormatOption?): Combination {
        // Whoever has taken the sound away does not want it back with the next video.
        val sound = if (video == null && sounds.isEmpty()) listOfNotNull(usualSound) else sounds
        return Combination(listOf(option) + sound)
    }

    private fun chooseSound(option: FormatOption): Combination =
        when {
            !takesSeveralSounds -> Combination(option)
            option in this -> Combination(formats.filter { it.id != option.id })
            else -> Combination(formats + option)
        }
}
