package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.text.joined

/**
 * What SponsorBlock can cut out of a video.
 *
 * @param id what yt-dlp calls it
 */
enum class SponsorCategory(
    val id: String,
    @get:StringRes val label: Int,
    @get:StringRes val explanation: Int? = null,
) {
    Sponsor("sponsor", R.string.sponsor_paid),
    SelfPromotion("selfpromo", R.string.sponsor_self),
    Reminder("interaction", R.string.sponsor_reminder),
    Intro("intro", R.string.sponsor_intro),
    Outro("outro", R.string.sponsor_outro),
    Preview("preview", R.string.sponsor_preview),
    Hook("hook", R.string.sponsor_hook),
    NoMusic("music_offtopic", R.string.sponsor_no_music),
    Filler("filler", R.string.sponsor_filler, R.string.sponsor_filler_desc),
}

/**
 * What shall be cut out.
 *
 * @param others names that Selkie does not know, but maybe yt-dlp does
 */
data class SponsorChoice(
    val categories: Set<SponsorCategory>,
    val others: List<String> = emptyList(),
) {
    /** The way yt-dlp wants to read it. What it calls `default` is everything but [Filler]. */
    fun toText(): String {
        val names =
            when (categories) {
                Everything -> listOf(ALL)
                Everything - SponsorCategory.Filler -> listOf(DEFAULT)
                else -> SponsorCategory.entries.filter { it in categories }.map { it.id }
            }
        return (names + others).joinToString(",")
    }

    companion object {
        private val Everything = SponsorCategory.entries.toSet()
        private const val ALL = "all"
        private const val DEFAULT = "default"

        /**
         * Reads a list as yt-dlp does, from left to right. A minus takes something away, so
         * `all,-preview` is everything but the previews.
         */
        fun of(text: String): SponsorChoice {
            val names = mutableSetOf<String>()
            fun read(name: String, isAdded: Boolean) {
                when (name) {
                    "" -> Unit
                    ALL -> SponsorCategory.entries.forEach { read(it.id, isAdded) }
                    DEFAULT -> {
                        read(ALL, isAdded)
                        read(SponsorCategory.Filler.id, !isAdded)
                    }
                    else -> if (isAdded) names += name else names -= name
                }
            }
            text.lowercase().split(',').map(String::trim).forEach {
                read(name = it.removePrefix("-"), isAdded = !it.startsWith("-"))
            }
            val known = SponsorCategory.entries.filter { it.id in names }
            return SponsorChoice(known.toSet(), names.toList() - known.map { it.id }.toSet())
        }
    }
}

/** For example "Everything except “Digressions”". */
@Composable
@ReadOnlyComposable
fun SponsorChoice.summary(): String {
    val missing = SponsorCategory.entries - categories
    return when {
        missing.isEmpty() -> stringResource(R.string.sponsor_everything)
        missing.size == 1 ->
            stringResource(R.string.sponsor_everything_but, stringResource(missing[0].label))
        categories.size <= NAMES_IN_ROW ->
            SponsorCategory.entries
                .filter { it in categories }
                .map { stringResource(it.label) }
                .joined()
        else -> {
            val all = SponsorCategory.entries.size
            pluralStringResource(R.plurals.sponsor_some, all, categories.size, all)
        }
    }
}

private const val NAMES_IN_ROW = 3
