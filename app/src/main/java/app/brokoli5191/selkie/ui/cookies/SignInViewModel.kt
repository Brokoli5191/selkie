package app.brokoli5191.selkie.ui.cookies

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.cookies.Websites
import app.brokoli5191.selkie.cookies.findWebAddress
import app.brokoli5191.selkie.database.CookieProfileDao
import app.brokoli5191.selkie.database.DatabaseWrites
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** What has changed after somebody was in the built-in browser. */
enum class SignInResult(@StringRes val message: Int) {
    /** Downloads use cookies now, and did not before. */
    CookiesTurnedOn(R.string.cookies_saved_and_on),
    Saved(R.string.cookies_saved),
    NoCookies(R.string.cookies_none_saved),
}

/**
 * Holds the browser as long as its page is open.
 *
 * @param appScope for work that has to be finished even if the user is gone already
 */
class SignInViewModel(
    address: String,
    private val appScope: CoroutineScope,
    private val settings: Settings,
    store: CookieStore,
    profiles: CookieProfileDao,
    private val writes: DatabaseWrites = DatabaseWrites(),
) : ViewModel() {
    private val websites = Websites(store, profiles)

    val browser = Browser(findWebAddress(address).orEmpty())

    /** Puts the login into use. */
    suspend fun finish(): SignInResult = finish(browser.visited.toList(), browser.userAgent)

    internal suspend fun finish(visited: List<String>, userAgent: String?): SignInResult =
        appScope
            .async {
                val count = writes.unlessFull { websites.remember(visited) } ?: 0
                if (count == 0) return@async SignInResult.NoCookies
                if (userAgent != null) settings[Connection.UserAgent] = userAgent
                if (settings[Connection.Cookies]) return@async SignInResult.Saved
                settings[Connection.Cookies] = true
                SignInResult.CookiesTurnedOn
            }
            .await()

    /**
     * Somebody has left, maybe in the middle of a login and maybe for good. The cookies stay in the
     * browser, so the website has to be on the list, where it can be removed again.
     */
    fun onHidden() {
        browser.pause()
        val visited = browser.visited.toList()
        if (visited.isEmpty()) return
        appScope.launch { writes.unlessFull { websites.remember(visited) } }
    }

    override fun onCleared() = browser.close()
}
