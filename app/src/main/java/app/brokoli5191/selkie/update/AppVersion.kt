package app.brokoli5191.selkie.update

/** A Selkie version such as `1.2.3` or `1.2.3-rc1`, ordered the way releases follow each other. */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val stage: Stage = Stage.Stable,
    val build: Int = 0,
) : Comparable<AppVersion> {

    /** Declared in release order, so that `rc` comes before the finished version. */
    enum class Stage(val suffix: String) {
        Alpha("alpha"),
        Beta("beta"),
        ReleaseCandidate("rc"),
        Stable(""),
    }

    val isPreRelease: Boolean
        get() = stage != Stage.Stable

    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(
            this,
            other,
            AppVersion::major,
            AppVersion::minor,
            AppVersion::patch,
            AppVersion::stage,
            AppVersion::build,
        )

    override fun toString(): String =
        "$major.$minor.$patch" + if (isPreRelease) "-${stage.suffix}$build" else ""

    companion object {
        // `-debug` is appended by the build type and says nothing about the release order.
        private val PATTERN =
            Regex(
                """v?(\d{1,5})\.(\d{1,5})\.(\d{1,5})(?:-(alpha|beta|rc)\.?(\d{1,5}))?(?:-debug)?""",
            )

        /**
         * Returns null for everything that is not a version, including suffixes nobody here knows.
         * Guessing would offer an update that is none.
         */
        fun parse(text: String?): AppVersion? {
            val match = PATTERN.matchEntire(text?.trim()?.lowercase() ?: return null) ?: return null
            val (major, minor, patch, suffix, build) = match.destructured
            return AppVersion(
                major = major.toInt(),
                minor = minor.toInt(),
                patch = patch.toInt(),
                stage = Stage.entries.first { it.suffix == suffix },
                build = build.toIntOrNull() ?: 0,
            )
        }
    }
}
