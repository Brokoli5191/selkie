package app.brokoli5191.selkie.ui.navigation

import app.brokoli5191.selkie.download.Task
import kotlinx.serialization.Serializable

/** A page of the app. Its properties say what is on it. */
sealed interface Route {
    @Serializable data object Home : Route

    @Serializable data object History : Route

    @Serializable data class Log(val taskId: String) : Route

    @Serializable data object Settings : Route

    @Serializable data object Format : Route

    @Serializable data object Subtitles : Route

    @Serializable data object Folders : Route

    @Serializable data object Downloads : Route

    /** What was downloaded already, as yt-dlp notes it. */
    @Serializable data object Archive : Route

    @Serializable data object Network : Route

    @Serializable data object Cookies : Route

    /**
     * The built-in browser, where somebody can sign in.
     *
     * @param taskId a download that needs the login and starts again afterwards
     */
    @Serializable data class SignIn(val url: String, val taskId: String? = null) : Route

    @Serializable data object Commands : Route

    /** @param id 0 for a new one */
    @Serializable data class Template(val id: Int) : Route

    @Serializable data object Appearance : Route

    @Serializable data object Language : Route

    @Serializable data object Updates : Route

    @Serializable data object Backup : Route

    /** @param file the address of a backup that somebody has chosen */
    @Serializable data class Restore(val file: String) : Route

    @Serializable data object Troubleshooting : Route

    @Serializable data object About : Route

    @Serializable data object Credits : Route
}

/** Leads from one page to another. */
interface Navigator {
    fun open(route: Route)

    fun back()

    /** Leaves all pages but the first one. */
    fun home()

    /** Opens the sheet for new downloads. It asks for links if there are none. */
    fun download(links: List<String> = emptyList())

    /** Lets somebody choose again for a [task] that has failed because of the first choice. */
    fun chooseAgain(task: Task)
}
