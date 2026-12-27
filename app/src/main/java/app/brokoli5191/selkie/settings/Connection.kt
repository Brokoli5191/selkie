package app.brokoli5191.selkie.settings

/** How websites are reached and what they get to know. */
object Connection : SettingGroup() {
    val MobileData = switch("mobile_data", false)

    val Aria2c = switch("aria2c", false)
    /** How many parts of a video are loaded at the same time. */
    val Fragments = number("concurrent_fragments", 8, 1..32)
    val LimitRate = switch("limit_rate", false)
    /** In kilobytes per second. */
    val MaxRate = number("max_rate", 1000, 1..1_000_000)

    val UseProxy = switch("use_proxy", false)
    val Proxy = text("proxy")
    val ForceIpv4 = switch("force_ipv4", false)

    /** Whether websites see the logins from the built-in browser. */
    val Cookies = switch("cookies", false)
    /** Whether websites get [UserAgent], so that they take Selkie for the built-in browser. */
    val SendUserAgent = switch("send_user_agent", false)
    val UserAgent = text("user_agent")
}
