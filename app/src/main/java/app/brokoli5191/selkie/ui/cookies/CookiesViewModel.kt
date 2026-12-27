package app.brokoli5191.selkie.ui.cookies

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.cookies.Website
import app.brokoli5191.selkie.cookies.Websites
import app.brokoli5191.selkie.cookies.describeWebsites
import app.brokoli5191.selkie.database.CookieProfileDao
import app.brokoli5191.selkie.database.objects.CookieProfile
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CookiesState(
    val websites: List<Website> = emptyList(),
    /** Whether there is a WebView on this device. */
    val hasBrowser: Boolean = true,
) {
    /** Whether anybody is signed in anywhere. */
    val hasCookies: Boolean
        get() = websites.any { it.cookieCount > 0 }
}

/** @param appScope for work that has to be finished even if the user is gone already */
class CookiesViewModel(
    private val appScope: CoroutineScope,
    private val settings: Settings,
    private val store: CookieStore,
    profiles: CookieProfileDao,
) : ViewModel() {
    private val websites = Websites(store, profiles)
    private val visits = MutableStateFlow(0)

    /** Null until the cookies have been read. */
    val state: StateFlow<CookiesState?> =
        combine(profiles.all(), visits) { profiles, _ -> describe(profiles) }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun describe(profiles: List<CookieProfile>): CookiesState =
        CookiesState(
            websites = describeWebsites(profiles, store.export(), System.currentTimeMillis()),
            hasBrowser = store.hasBrowser(),
        )

    /** Cookies and the browser can have changed while the user was somewhere else. */
    fun onVisible() {
        visits.update { it + 1 }
        if (settings[Connection.SendUserAgent]) updateUserAgent()
    }

    fun sendUserAgent(isOn: Boolean) {
        settings[Connection.SendUserAgent] = isOn
        if (isOn) updateUserAgent()
    }

    /** It contains a version, so it changes from time to time. */
    private fun updateUserAgent() {
        viewModelScope.launch {
            store.userAgent()?.let { settings[Connection.UserAgent] = it }
        }
    }

    /** @return how many cookies of the website are still there, see [Websites.remove] */
    suspend fun remove(website: Website): Int = finish {
        websites.remove(website).also { visits.update { it + 1 } }
    }

    fun removeAll() {
        appScope.launch { websites.removeAll() }
    }

    /** @return whether the cookies are in this file now */
    suspend fun saveTo(document: Uri): Boolean = finish { store.saveTo(document) }

    private suspend fun <T> finish(work: suspend () -> T): T = appScope.async { work() }.await()
}
