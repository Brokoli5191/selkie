package app.brokoli5191.selkie.net

/** The same address with encryption. Android refuses to load pictures without it. */
fun String?.toHttpsUrl(): String =
    when {
        this == null -> ""
        startsWith("http://") -> "https://" + removePrefix("http://")
        else -> this
    }
