package app.brokoli5191.selkie.ui.cookies

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.cookies.homeOf

/**
 * The built-in browser. It does not belong to an activity, so somebody can turn the phone in the
 * middle of a login and nothing is lost.
 *
 * @param address the first page, empty if there is none
 */
@Stable
class Browser(address: String) {
    private val windows = mutableStateListOf<BrowserWindow>()

    /** What there is to say while there is no window. */
    private var withoutWindow by
        mutableStateOf(
            PageState(address).run {
                if (address.isEmpty()) failed(address, PageProblem.NotFound) else this
            },
        )

    /**
     * The one in view. Websites open a second one on top, for example to sign in with an account of
     * another website.
     */
    val window: BrowserWindow?
        get() = windows.lastOrNull()

    val page: PageState
        get() = window?.page ?: withoutWindow

    val canGoBack: Boolean
        get() = windows.size > 1 || page.canGoBack

    /** Something that was tapped on a website and that only another app can open. */
    var linkToOtherApp by mutableStateOf<String?>(null)

    private val visitedWebsites = mutableStateSetOf<String>()

    /** The first pages of all websites that were in view. */
    val visited: Set<String>
        get() = visitedWebsites

    /** What the browser calls itself. Null if it was never open. */
    var userAgent: String? = null
        private set

    /** @param activity where it will be seen, because websites can ask questions in a dialog */
    fun start(activity: Context) {
        if (windows.isNotEmpty() || page.address.isEmpty()) return
        val window =
            try {
                BrowserWindow(this, activity, page.address)
            } catch (e: RuntimeException) {
                // Android has a different exception for each reason why there is no WebView.
                Log.w(TAG, "There is no WebView", e)
                withoutWindow = page.failed(page.address, PageProblem.NoBrowser)
                return
            }
        userAgent = window.view.settings.userAgentString
        windows += window
        window.open(page.address)
    }

    fun goBack() {
        val window = window ?: return
        if (window.page.canGoBack) window.goBack() else close(window)
    }

    fun reload() {
        window?.view?.reload()
    }

    fun tryAgain(activity: Context) {
        val window = window
        if (window != null) {
            window.tryAgain()
        } else if (withoutWindow.address.isNotEmpty()) {
            withoutWindow = withoutWindow.retried()
            start(activity)
        }
    }

    /** Videos and animations do not go on while nobody can see them. */
    fun pause() {
        windows.forEach { it.view.onPause() }
    }

    fun resume() {
        windows.forEach { it.view.onResume() }
    }

    /** Ends it. What stays is what a login needs, but no pictures and pages. */
    fun close() {
        window?.view?.clearCache(true)
        closeAll()
    }

    internal fun add(window: BrowserWindow) {
        windows += window
    }

    /** The first window stays. It is closed together with the browser. */
    internal fun close(window: BrowserWindow) {
        if (window != windows.firstOrNull() && windows.remove(window)) window.destroy()
    }

    internal fun remember(address: String) {
        // The rest of the address can contain a secret.
        if (address.startsWith("http")) visitedWebsites += homeOf(address)
    }

    /** No window can be used any more after the process that draws the pages is gone. */
    internal fun stop(problem: PageProblem) {
        withoutWindow = PageState(page.address).failed(page.address, problem)
        closeAll()
    }

    private fun closeAll() {
        val closed = windows.toList()
        windows.clear()
        closed.forEach(BrowserWindow::destroy)
    }

    private companion object {
        const val TAG = "Browser"
    }
}

/** @param activity can be replaced by [attach] */
@Stable
class BrowserWindow(
    private val browser: Browser,
    activity: Context,
    address: String,
) {
    private val context = MutableContextWrapper(activity)

    val view = WebView(context)

    var page by mutableStateOf(PageState(address))
        private set

    init {
        view.setUp()
        view.webViewClient = Pages()
        view.webChromeClient = Windows()
    }

    /** Hands the view over to a new place on the screen, maybe in another activity. */
    fun attach(activity: Context): View {
        (view.parent as? ViewGroup)?.removeView(view)
        context.baseContext = activity
        return view
    }

    /** Lets go of the [activity], unless the view is somewhere else already. */
    fun detach(activity: Context) {
        if (context.baseContext == activity) context.baseContext = activity.applicationContext
    }

    fun open(address: String) = view.loadUrl(address)

    fun goBack() {
        if (page.behind != null) page = page.returned() else view.goBack()
    }

    fun tryAgain() {
        page = page.retried()
        open(page.address)
    }

    fun destroy() {
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
        detach(context.baseContext)
    }

    /** @return whether the link is not opened in this window */
    private fun handle(link: String, isForMainFrame: Boolean, isTap: Boolean): Boolean {
        // Many websites try to open their app with every page. That would never end.
        val target = targetOf(link) { if (isTap) fallbackOf(it) else null }
        when {
            target is LinkTarget.Page && target.address == link -> return false
            target is LinkTarget.Page && isForMainFrame -> {
                page = page.upgraded(target.address, isTap)
                if (page.problem == null) open(target.address)
            }
            target is LinkTarget.OtherApp && isTap -> browser.linkToOtherApp = target.link
        }
        return true
    }

    private inner class Pages : WebViewClient() {
        /** An address whose certificate is not valid. */
        private var refused: String? = null

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
            handle(request.url.toString(), request.isForMainFrame, request.hasGesture())

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            page = page.started()
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            page = page.arrived(url, view.canGoBack())
            if (page.problem == null) browser.remember(url)
        }

        override fun onPageCommitVisible(view: WebView, url: String) {
            page = page.shown()
        }

        override fun onPageFinished(view: WebView, url: String) {
            // Android does not say if a certificate was for the page or for a picture on it.
            page = if (url == refused) page.refused(url) else page.finished()
            refused = null
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            if (!request.isForMainFrame) return
            page =
                page.failed(request.url.toString(), problemOf(error.errorCode, error.description))
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            refused = error.url
        }

        // Without an answer, Android would close the whole app.
        @RequiresApi(Build.VERSION_CODES.O)
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            browser.stop(if (detail.didCrash()) PageProblem.Crashed else PageProblem.Stopped)
            return true
        }
    }

    private inner class Windows : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            page = page.loading(newProgress)
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean {
            if (!isUserGesture) return false
            val window = BrowserWindow(browser, context.baseContext, page.address)
            browser.add(window)
            (resultMsg.obj as WebView.WebViewTransport).webView = window.view
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) = browser.close(this@BrowserWindow)
    }

    private companion object {
        // Logins do not work without scripts.
        @SuppressLint("SetJavaScriptEnabled")
        fun WebView.setUp() {
            // WebView gives a page no height at all if it may choose its own.
            layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
            settings.run {
                javaScriptEnabled = true
                domStorageEnabled = true
                setSupportMultipleWindows(true)
                allowFileAccess = false
                allowContentAccess = false
                setGeolocationEnabled(false)
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                // For websites that do not have dark pages of their own
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    isAlgorithmicDarkeningAllowed = true
                }
            }
            // Password managers fill in what is important only.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
            }
            // Many websites have the login on a page of its own that is embedded in theirs.
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        }

        fun fallbackOf(link: String): String? = parse(link)?.getStringExtra(FALLBACK)
    }
}

/**
 * An activity whose theme is light or dark, whatever Android says. The WebView looks there to find
 * out if it shall ask websites for their dark pages, which nobody does before Android 10.
 */
fun Context.inTheme(isDark: Boolean): Context =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) this
    else
        ContextThemeWrapper(this, R.style.Theme_Selkie).apply {
            val night =
                if (isDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            applyOverrideConfiguration(Configuration().apply { uiMode = night })
        }

/**
 * What another app gets when somebody wants to open [link] with it, or null if it makes no sense.
 */
fun intentFor(link: String): Intent? =
    parse(link)
        // Android ends an app that hands over the address of a file.
        ?.takeUnless { it.data != null && it.scheme.orEmpty().lowercase() in OnlyForBrowsers }
        ?.apply {
            // The website may choose the app, but not a hidden part of it, and not what it may
            // read.
            addCategory(Intent.CATEGORY_BROWSABLE)
            component = null
            selector = null
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

/** A website can write anything there, and Android has a different exception for each mistake. */
private fun parse(link: String): Intent? =
    try {
        Intent.parseUri(link, Intent.URI_INTENT_SCHEME)
    } catch (_: Exception) {
        null
    }

/** The name that Chrome has given to it. */
private const val FALLBACK = "browser_fallback_url"
