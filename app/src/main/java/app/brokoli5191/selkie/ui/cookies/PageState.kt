package app.brokoli5191.selkie.ui.cookies

import android.webkit.WebViewClient
import androidx.annotation.StringRes
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.cookies.encrypted
import app.brokoli5191.selkie.cookies.hostOf

/** Why a page cannot be seen. */
enum class PageProblem(@StringRes val message: Int) {
    Offline(R.string.cookies_page_offline),
    NotFound(R.string.cookies_page_not_found),
    NotSecure(R.string.cookies_page_not_secure),
    NotLoaded(R.string.cookies_page_not_loaded),
    /** Android has closed the part of the browser that draws the page. */
    Stopped(R.string.cookies_page_stopped),
    /** That part has closed itself. */
    Crashed(R.string.cookies_page_crashed),
    /** There is no WebView on this device. */
    NoBrowser(R.string.cookies_no_browser),
}

/** What the lock in the bar says. */
enum class PageConnection {
    Secure,
    NotSecure,
}

/**
 * What a window of the built-in browser is doing, as far as the page around it has to know. Each
 * function is something that Android reports, and returns the state after it.
 */
data class PageState(
    /** Of the page in view, or of the first one while nothing is in view yet. */
    val address: String,
    /** From 0 to 1, or null when everything is there. */
    val progress: Float? = 0f,
    /** Whether there is anything to look at yet. */
    val isVisible: Boolean = false,
    val problem: PageProblem? = null,
    /** Whether there is an earlier page in the history. */
    val hasHistory: Boolean = false,
    /** The address of the page that is still there behind the [problem] of the next one. */
    val behind: String? = null,
    /** The link without encryption that is being opened with it instead. */
    val upgrade: String? = null,
    /** The [upgrade] that has led to the page in view. */
    val arrivedUpgrade: String? = null,
) {
    /** The name of the website, for example `www.instagram.com`. */
    val host: String
        get() = hostOf(address).ifEmpty { address }

    /** Null if there is none, because the page could not be loaded. */
    val connection: PageConnection?
        get() =
            when {
                problem == PageProblem.NotSecure -> PageConnection.NotSecure
                problem != null -> null
                address.startsWith("https://") -> PageConnection.Secure
                else -> PageConnection.NotSecure
            }

    val canGoBack: Boolean
        get() = hasHistory || behind != null

    fun loading(percent: Int): PageState =
        copy(progress = if (percent < 100) percent / 100f else null)

    /**
     * A page is on its way or has just arrived, that depends on the version of the WebView. So this
     * says nothing about what is in view.
     */
    fun started(): PageState = copy(problem = null)

    /** Another page has taken the place of the one before. It can also be an error message. */
    fun arrived(address: String, hasHistory: Boolean): PageState =
        at(address)
            .copy(
                hasHistory = hasHistory,
                behind = null,
                upgrade = null,
                arrivedUpgrade = upgrade ?: arrivedUpgrade?.takeIf { it == address },
            )

    /** The page has drawn something. */
    fun shown(): PageState = if (problem == null) copy(isVisible = true) else this

    /** There is nothing more to come, not even if the page has stayed empty. */
    fun finished(): PageState =
        // The link without encryption has ended here, but the one with it has only just begun.
        if (upgrade != null) this else shown().copy(progress = null)

    /** The page is an error message of the browser now, which nobody needs to see. */
    fun failed(address: String, problem: PageProblem): PageState =
        at(address)
            .copy(
                progress = null,
                isVisible = false,
                problem = problem,
                behind = null,
                upgrade = null,
            )

    /** Selkie does not open this address. The page before it is still there. */
    fun refused(address: String): PageState =
        failed(address, PageProblem.NotSecure)
            .copy(behind = if (isVisible) this.address else behind)

    /** Back to the page behind the problem. */
    fun returned(): PageState =
        if (behind == null) this
        else copy(address = behind, isVisible = true, problem = null, behind = null)

    fun retried(): PageState = copy(progress = 0f, problem = null)

    /**
     * A link without encryption is opened as [address] with it. Some websites lead straight back
     * from there, and that would never end. Once the page is there, only a tap gets it again,
     * because many websites have links to themselves without encryption.
     */
    fun upgraded(address: String, isTap: Boolean): PageState =
        if (address == upgrade || address == arrivedUpgrade && !isTap) refused(address)
        else copy(upgrade = address)

    /** A new window is empty at first and belongs to the website that has opened it. */
    private fun at(address: String): PageState =
        if (address.startsWith("http")) copy(address = address) else this
}

/** What goes wrong most often, by the codes and names that Android has for it. */
fun problemOf(code: Int, name: CharSequence): PageProblem =
    when {
        "ERR_INTERNET_DISCONNECTED" in name -> PageProblem.Offline
        code == WebViewClient.ERROR_HOST_LOOKUP -> PageProblem.NotFound
        code == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> PageProblem.NotSecure
        "ERR_CLEARTEXT_NOT_PERMITTED" in name || "ERR_CERT" in name -> PageProblem.NotSecure
        else -> PageProblem.NotLoaded
    }

/** Where a link leads. */
sealed interface LinkTarget {
    data class Page(val address: String) : LinkTarget

    /** Only another app may be able to open it. */
    data class OtherApp(val link: String) : LinkTarget

    data object Nowhere : LinkTarget
}

/** @param fallbackOf the page that an `intent:` link names for those who do not have the app */
fun targetOf(link: String, fallbackOf: (String) -> String?): LinkTarget =
    when (link.substringBefore(':', missingDelimiterValue = "").lowercase()) {
        "https" -> LinkTarget.Page(link)
        "http" -> encrypted(link)?.let(LinkTarget::Page) ?: LinkTarget.Nowhere
        // Whoever signs in here needs the website, so its app is only the second choice.
        "intent" ->
            fallbackOf(link)?.let(::encrypted)?.let(LinkTarget::Page) ?: LinkTarget.OtherApp(link)
        in OnlyForBrowsers -> LinkTarget.Nowhere
        else -> LinkTarget.OtherApp(link)
    }

/** Nothing that another app could do something with. */
internal val OnlyForBrowsers =
    setOf("", "about", "blob", "chrome", "content", "data", "file", "filesystem", "javascript")
