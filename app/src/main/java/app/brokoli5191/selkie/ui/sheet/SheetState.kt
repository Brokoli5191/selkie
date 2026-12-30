package app.brokoli5191.selkie.ui.sheet

import androidx.compose.runtime.Immutable
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.download.toParts
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.isFinal
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.history.SavedCopy
import app.brokoli5191.selkie.history.Wanted
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.ui.playlist.PlaylistVideos.Companion.LARGEST_FIRST_CHOICE

/** Where somebody is on the way from links to downloads. */
@Immutable
data class SheetState(
    val step: Step = Step.Closed,
    /** All of them get the same format. */
    val links: List<String> = emptyList(),
    val kind: DownloadKind = DownloadKind.Video,
    /** What is behind the link. Nobody asks if there are several. */
    val answer: Answer = Answer.None,
    /** The same post as in [answer], but with the images that yt-dlp has not mentioned. */
    val withImages: Post? = null,
    /** What is in the playlist to which the video behind the link belongs. */
    val wholePlaylist: Answer = Answer.None,
    /**
     * What of this was downloaded before and is still there. Whatever is missing is not known yet.
     */
    val copies: Map<Wanted, List<SavedCopy>> = emptyMap(),
    /** What was on its way for each of the [links] when somebody came with them. */
    val underWay: Map<String, Set<MediaType>> = emptyMap(),
    /** Whether what begins here may use mobile data, even if the settings do not allow it. */
    val allowsMobileData: Boolean = false,
    /** The same for a Wi-Fi that counts as mobile data. */
    val allowsMeteredWifi: Boolean = false,
    /** The task that has failed. The new ones take its place. */
    val replaces: String? = null,
    /** Everything is said and done, the sheet only has to slide out. */
    val isDone: Boolean = false,
    /** Whether something was downloaded and not only kept for later. */
    val hasDownloads: Boolean = false,
    /** What somebody wants. A link that only has sound changes [kind], but not this. */
    val chosenKind: DownloadKind = kind,
    /** Tells apart what was opened one after the other. */
    val opening: Int = 0,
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
        /** The settings with the proxy, on a page of their own. */
        Network,
    }

    /** For the page with the videos. The link can lead to the playlist itself. */
    val playlist: Answer
        get() = if (isAboutPlaylist) answer else wholePlaylist

    /**
     * What somebody wants of the videos behind the link, counted from 1. Null for all of them, and
     * then those of a post are one download.
     */
    val chosenVideos: List<Int>?
        get() {
            val videos = answer as? Answer.Playlist ?: return null
            return videos.chosen?.takeIf { it.size in 1 until videos.playlist.count }?.sorted()
        }

    /** Nobody has asked for the playlist around a video. */
    internal val isAboutPlaylist: Boolean
        get() = answer is Answer.Playlist || wholePlaylist == Answer.None

    /**
     * Why the download would fail as well. But a command starts anyway, and without any connection
     * the download waits in the queue until there is one.
     *
     * @param obstacle what the downloads are going to wait for
     */
    fun expectedFailure(obstacle: TaskState.Reason?): Answer.Failed? =
        (answer as? Answer.Failed)?.takeUnless {
            kind == DownloadKind.Command || missingConnection(obstacle) != null
        }

    /** What the phone lacks, if that is why nobody could ask the website. */
    fun missingConnection(obstacle: TaskState.Reason?): TaskState.Reason? {
        val isPossible = (answer as? Answer.Failed)?.error?.category == ErrorCategory.Network
        return obstacle?.takeIf { it.isOffline && isPossible }
    }
}

/** What a website has to say about a link. */
sealed interface Answer {
    /** Nobody has asked. */
    data object None : Answer

    data object Loading : Answer

    /**
     * Needs another program or a newer one first.
     *
     * @param error what was not possible without it
     * @param isWaiting whether downloads still use the old one
     */
    data class Updating(val error: TaskError, val isWaiting: Boolean) : Answer

    /**
     * @param lookedUpFor what yt-dlp has made its suggestion for
     * @param withoutImages why only the music of a post is here
     */
    data class Media(
        val info: VideoInfo,
        val lookedUpFor: DownloadPreferences,
        val withoutImages: Failed? = null,
    ) : Answer

    /** @param chosen the videos that somebody wants, counted from 1. Null if nobody has said so. */
    data class Playlist(val playlist: PlaylistResult, val chosen: Set<Int>? = null) : Answer {
        /**
         * What to begin with next to the images of a post, null for everything. Its text may only
         * link to a channel, and nobody should get hundreds of videos because of one tap.
         */
        val firstChoice: Set<Int>?
            get() = chosen ?: emptySet<Int>().takeIf { playlist.count > LARGEST_FIRST_CHOICE }
    }

    /**
     * Images, and maybe videos and music next to them.
     *
     * @param fromYtDlp the videos of [post] if gallery-dl does not know them
     */
    data class Images(
        val post: Post,
        val chosen: Set<PostPart>,
        val fromYtDlp: Answer? = null,
    ) : Answer {
        /** In the order of the post. */
        val chosenParts: List<PostPart>
            get() = post.parts.filter(chosen::contains)

        fun toggled(part: PostPart) =
            copy(chosen = if (part in chosen) chosen - part else chosen + part)

        /** Chooses everything, or nothing if everything is chosen. */
        fun allToggled() =
            copy(chosen = if (chosen.size < post.parts.size) post.parts.toSet() else emptySet())

        companion object {
            /** Everything is chosen at first, except for those who are here for the music. */
            fun of(post: Post, kind: DownloadKind): Images {
                val music = post.parts.filter { it.type == MediaType.Audio }
                val wantsMusic = kind == DownloadKind.Audio && music.isNotEmpty()
                return Images(post, (if (wantsMusic) music else post.parts).toSet())
            }

            /**
             * Adds the images of a post to its videos, which somebody has already seen and maybe
             * chosen from.
             *
             * @param post everything that gallery-dl knows, and that can be nothing but the images
             * @param videos what yt-dlp has found in the same post
             */
            fun of(post: Post, videos: Answer): Images {
                val known =
                    when (videos) {
                        is Media -> videos.info.toParts()
                        is Playlist -> videos.playlist.toParts()
                        else -> emptyList()
                    }
                val (images, others) = post.parts.partition { it.type == MediaType.Image }
                val hasAll = others.size >= known.size
                val list = videos as? Playlist
                val parts =
                    when {
                        hasAll -> post.parts
                        // What the post only links to comes after what is in it.
                        list != null && !list.playlist.isPost -> images + known
                        else -> known + images
                    }
                val chosen = list?.firstChoice
                val unwanted = known.filter { chosen != null && it.number !in chosen }
                val wanted = parts.filter { part ->
                    part.type == MediaType.Image || unwanted.none { it.position == part.position }
                }
                return Images(
                    post = post.copy(parts = parts),
                    chosen = wanted.toSet(),
                    fromYtDlp = videos.takeUnless { hasAll },
                )
            }
        }
    }

    /**
     * @param isNewest whether this is all that the newest version has to say
     * @param log everything that the programs have said about it
     */
    data class Failed(
        val error: TaskError,
        val isNewest: Boolean = false,
        val log: String = "",
    ) : Answer {
        /** For whoever wants to know more than the short explanation. */
        val details: String
            get() = log.ifEmpty { error.message }

        /**
         * What the main button of the sheet does against it. If nobody knows what helps, that is
         * another try, and null means that nothing does.
         */
        val nextStep: Remedy?
            get() =
                when {
                    error.category.isFinal -> null
                    error.remedy == Remedy.ShowDetails -> Remedy.Retry
                    else -> error.remedy ?: Remedy.Retry
                }
    }

    /** Whether there is more to come without any help. */
    val isOnItsWay: Boolean
        get() = this == Loading || this is Updating

    /** What did not work, even if there is something else to show. */
    val problem: Failed?
        get() =
            when (this) {
                is Failed -> this
                is Media -> withoutImages
                else -> null
            }
}
