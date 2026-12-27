package app.brokoli5191.selkie.settings

/** aria2c does not know SOCKS proxies. It would end with an error before anything is loaded. */
val Settings.canUseAria2c: Boolean
    get() =
        !this[Connection.UseProxy] ||
            !this[Connection.Proxy].trim().startsWith("socks", ignoreCase = true)

val Settings.usesAria2c: Boolean
    get() = this[Connection.Aria2c] && canUseAria2c

/**
 * How many parts of a video are really loaded at the same time. yt-dlp applies the speed limit to
 * each part, so eight of them would be eight times as fast as the user wants.
 */
val Settings.parallelParts: Int
    get() = if (this[Connection.LimitRate]) 1 else this[Connection.Fragments]
