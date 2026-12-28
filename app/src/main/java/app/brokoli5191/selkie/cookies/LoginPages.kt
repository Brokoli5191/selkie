package app.brokoli5191.selkie.cookies

import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.links.X_MIRRORS
import app.brokoli5191.selkie.links.host

/** Where people sign in to the website behind [url], or its front page if that is not known. */
fun loginPageOf(url: String): String {
    val host = url.host.lowercase()
    val website = SHORT_HOSTS[host] ?: host
    return LOGIN_PAGES.entries
        .firstOrNull { (domain, _) -> website == domain || website.endsWith(".$domain") }
        ?.value ?: "https://$website/"
}

/**
 * What starts again after somebody has signed in at [url] because of the download [taskId]: that
 * one, and everything else that has failed for want of the same login. In the order of this list.
 */
fun List<Task>.waitingForLogin(url: String, taskId: String): List<Task> {
    val page = loginPageOf(url)
    return filter {
        it.id == taskId || it.remedy == Remedy.SignIn && loginPageOf(it.pageUrl) == page
    }
}

/** Those that only lead to another website. */
private val SHORT_HOSTS =
    X_MIRRORS.associateWith { "x.com" } +
        mapOf(
            "youtu.be" to "youtube.com",
            "fb.watch" to "facebook.com",
            "instagr.am" to "instagram.com",
            "redd.it" to "reddit.com",
            "v.redd.it" to "reddit.com",
            "pin.it" to "pinterest.com",
            "b23.tv" to "bilibili.com",
            "nico.ms" to "nicovideo.jp",
            "t.co" to "x.com",
            "twitter.com" to "x.com",
            "mobile.twitter.com" to "x.com",
            "on.soundcloud.com" to "soundcloud.com",
        )

private val LOGIN_PAGES =
    mapOf(
        "youtube.com" to "https://www.youtube.com/signin",
        "instagram.com" to "https://www.instagram.com/accounts/login/",
        "tiktok.com" to "https://www.tiktok.com/login",
        "x.com" to "https://x.com/i/flow/login",
        "facebook.com" to "https://www.facebook.com/login/",
        "reddit.com" to "https://www.reddit.com/login/",
        "threads.com" to "https://www.threads.com/login",
        "threads.net" to "https://www.threads.com/login",
        "vimeo.com" to "https://vimeo.com/log_in",
        "twitch.tv" to "https://www.twitch.tv/login",
        "dailymotion.com" to "https://www.dailymotion.com/signin",
        "bilibili.com" to "https://passport.bilibili.com/login",
        "nicovideo.jp" to "https://account.nicovideo.jp/login",
        "crunchyroll.com" to "https://www.crunchyroll.com/login",
        "soundcloud.com" to "https://soundcloud.com/signin",
        "patreon.com" to "https://www.patreon.com/login",
        "pinterest.com" to "https://www.pinterest.com/login/",
        "tumblr.com" to "https://www.tumblr.com/login",
        "imgur.com" to "https://imgur.com/signin",
        "deviantart.com" to "https://www.deviantart.com/users/login",
        "flickr.com" to "https://www.flickr.com/signin",
        "pixiv.net" to "https://accounts.pixiv.net/login",
        "linkedin.com" to "https://www.linkedin.com/login",
        "vk.com" to "https://vk.com/login",
        "vsco.co" to "https://vsco.co/user/login",
    )
