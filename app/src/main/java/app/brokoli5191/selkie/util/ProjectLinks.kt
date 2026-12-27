package app.brokoli5191.selkie.util

/** Every web address that belongs to Selkie itself, its origin or its engines. */
object ProjectLinks {
    const val OWNER = "Brokoli5191"
    const val NAME = "selkie"

    const val REPOSITORY = "https://github.com/$OWNER/$NAME"
    const val RELEASES = "$REPOSITORY/releases"
    const val ISSUES = "$REPOSITORY/issues"
    const val LICENSE = "$REPOSITORY/blob/main/LICENSE"

    /** The app Selkie was forked from. */
    const val UPSTREAM = "https://github.com/JunkFood02/Seal"

    const val YT_DLP = "https://github.com/yt-dlp/yt-dlp"
}
