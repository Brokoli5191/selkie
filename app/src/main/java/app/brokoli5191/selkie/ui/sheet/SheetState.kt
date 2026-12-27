package app.brokoli5191.selkie.ui.sheet

import androidx.compose.runtime.Immutable
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind

/** Where somebody is on the way from links to downloads. */
@Immutable
data class SheetState(
    val step: Step = Step.Closed,
    /** All of them get the same format. */
    val links: List<String> = emptyList(),
    val kind: DownloadKind = DownloadKind.Video,
    /** What is behind the link. Nobody asks if there are several. */
    val answer: Answer = Answer.None,
    /** What is in the playlist to which the video behind the link belongs. */
    val wholePlaylist: Answer = Answer.None,
    /** The task that has failed. The new ones take its place. */
    val replaces: String? = null,
    /** Everything is said and done, the sheet only has to slide out. */
    val isDone: Boolean = false,
) {
    enum class Step {
        Closed,
        /** Asks for links. */
        Links,
        /** Asks what shall become of them. */
        Options,
        /** All formats of a video, on a page of its own. */
        Formats,
        /** All videos of a playlist, on a page of its own. */
        Playlist,
        /** The website itself, on a page of its own. */
        SignIn,
    }

    /** For the page with the videos. The link can lead to the playlist itself. */
    val playlist: Answer
        get() = if (isAboutPlaylist) answer else wholePlaylist

    /** Nobody has asked for the playlist around a video. */
    internal val isAboutPlaylist: Boolean
        get() = answer is Answer.Playlist || wholePlaylist == Answer.None
}

/** What a website has to say about a link. */
sealed interface Answer {
    /** Nobody has asked. */
    data object None : Answer

    data object Loading : Answer

    /**
     * Needs a newer yt-dlp first.
     *
     * @param isWaiting whether downloads still use the old one
     */
    data class Updating(val isWaiting: Boolean) : Answer

    /** @param lookedUpFor what yt-dlp has made its suggestion for */
    data class Media(val info: VideoInfo, val lookedUpFor: DownloadPreferences) : Answer

    data class Playlist(val playlist: PlaylistResult) : Answer

    /** @param isNewest whether this is all that the newest yt-dlp has to say */
    data class Failed(val error: TaskError, val isNewest: Boolean = false) : Answer

    /** Whether there is more to come without any help. */
    val isOnItsWay: Boolean
        get() = this == Loading || this is Updating
}
