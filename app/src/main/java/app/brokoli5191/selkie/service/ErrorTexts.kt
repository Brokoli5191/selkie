package app.brokoli5191.selkie.service

import android.content.Context
import androidx.annotation.StringRes
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.isAboutPython
import app.brokoli5191.selkie.errors.lastSentenceOf

private val QUOTED = setOf(ErrorCategory.Unknown, ErrorCategory.NotYetBegun)

/** What went wrong, in a few words. */
@get:StringRes
val TaskError.title: Int
    get() {
        // Then it is there, and this says more than that.
        val doesNotStart = category == ErrorCategory.DoesNotStart || category.isAboutPython
        return when {
            step == TaskError.Step.Install && !doesNotStart -> R.string.problem_not_installed
            asksForBreak -> R.string.problem_too_many_requests
            else -> category.title(step)
        }
    }

/** The [title], or how much is there if a part of it has worked. */
fun TaskError.headline(texts: Context): String {
    val partial = partial ?: return texts.getString(title)
    val resources = texts.resources
    return listOf(
            resources.getQuantityString(R.plurals.files_saved, partial.saved, partial.saved),
            resources.getQuantityString(R.plurals.entries_failed, partial.failed, partial.failed),
        )
        .joined(texts)
}

@StringRes
private fun ErrorCategory.title(step: TaskError.Step): Int =
    when (this) {
        ErrorCategory.LoginRequired -> R.string.problem_login
        ErrorCategory.ExtractorBroken -> R.string.problem_broken
        ErrorCategory.BrowserOnly -> R.string.problem_browser_only
        ErrorCategory.Unavailable -> R.string.problem_unavailable
        ErrorCategory.NotYetBegun -> R.string.problem_not_yet_begun
        ErrorCategory.GeoBlocked -> R.string.problem_geo
        ErrorCategory.Drm -> R.string.problem_drm
        ErrorCategory.FormatUnavailable -> R.string.problem_format
        ErrorCategory.UnsupportedSite -> R.string.problem_unsupported
        ErrorCategory.Network -> R.string.problem_network
        ErrorCategory.LocalNetwork -> R.string.problem_local_network
        ErrorCategory.ProxyRefused -> R.string.problem_proxy_refused
        ErrorCategory.ProxyUnreachable -> R.string.problem_proxy_unreachable
        ErrorCategory.StorageFull -> R.string.problem_storage
        ErrorCategory.FolderProblem -> R.string.problem_folder
        ErrorCategory.FileTooLarge -> R.string.problem_too_large
        ErrorCategory.NameTooLong -> R.string.problem_name_too_long
        ErrorCategory.LacksProgram -> R.string.problem_lacks_program
        ErrorCategory.NoVideoInPost -> R.string.problem_no_video
        ErrorCategory.ComponentMissing -> R.string.gallery_dl_missing
        ErrorCategory.DoesNotStart -> R.string.problem_does_not_start
        ErrorCategory.PythonDoesNotStart -> R.string.problem_python_does_not_start
        ErrorCategory.PythonStillDoesNotStart -> R.string.problem_python_still_does_not_start
        ErrorCategory.Playlist -> R.string.problem_playlist
        ErrorCategory.AlreadyInArchive -> R.string.problem_archive
        ErrorCategory.AlreadySaved -> R.string.already_saved
        ErrorCategory.Unknown ->
            when (step) {
                TaskError.Step.LookUp -> R.string.fetch_info_error_msg
                TaskError.Step.Download -> R.string.download_error_msg
                TaskError.Step.Install -> R.string.problem_not_installed
            }
    }

/**
 * What to do about it, or why nobody can do anything. If only the program knows more, this is what
 * it says, for example when a live stream begins. Null if the title and the button say it all.
 *
 * @param isNewest whether this has happened with the newest version there is
 */
fun TaskError.advice(isNewest: Boolean, texts: Context): String? {
    val quote = if (category in QUOTED) lastSentenceOf(message) else null
    return if (quote != null)
        texts.getString(R.string.problem_quoted, texts.getString(tool.label), quote)
    // Without its title, which the number of files has replaced, nothing would say why.
    else (advice(isNewest) ?: title.takeIf { partial != null })?.let(texts::getString)
}

@get:StringRes
private val Tool.label: Int
    get() =
        when (this) {
            Tool.YtDlp -> R.string.yt_dlp
            Tool.GalleryDl -> R.string.gallery_dl
        }

@StringRes
private fun TaskError.advice(isNewest: Boolean): Int? =
    when (category) {
        ErrorCategory.LoginRequired -> R.string.problem_login_msg
        ErrorCategory.ExtractorBroken ->
            if (isNewest) R.string.problem_broken_newest_msg else R.string.problem_broken_msg

        ErrorCategory.BrowserOnly -> R.string.problem_browser_only_msg
        ErrorCategory.Unavailable -> R.string.problem_unavailable_msg
        ErrorCategory.NotYetBegun -> R.string.problem_not_yet_begun_msg
        ErrorCategory.GeoBlocked -> R.string.problem_geo_msg
        ErrorCategory.Drm -> R.string.problem_drm_msg
        ErrorCategory.FormatUnavailable -> null
        ErrorCategory.UnsupportedSite -> R.string.problem_unsupported_msg
        ErrorCategory.Network ->
            when {
                step == TaskError.Step.Install -> R.string.problem_not_installed_msg
                asksForBreak -> R.string.problem_too_many_requests_msg
                else -> R.string.problem_not_reachable_msg
            }

        ErrorCategory.LocalNetwork -> R.string.problem_local_network_msg
        ErrorCategory.ProxyRefused -> R.string.problem_proxy_refused_msg
        ErrorCategory.ProxyUnreachable -> R.string.problem_proxy_unreachable_msg
        ErrorCategory.StorageFull -> R.string.problem_storage_msg
        ErrorCategory.FolderProblem -> R.string.problem_folder_msg
        ErrorCategory.FileTooLarge -> R.string.problem_too_large_msg
        ErrorCategory.NameTooLong -> R.string.problem_name_too_long_msg
        ErrorCategory.LacksProgram -> R.string.problem_lacks_program_msg
        ErrorCategory.NoVideoInPost -> R.string.problem_no_video_msg
        ErrorCategory.ComponentMissing -> R.string.gallery_dl_missing_desc
        ErrorCategory.DoesNotStart -> R.string.problem_does_not_start_msg
        ErrorCategory.PythonDoesNotStart -> R.string.problem_python_set_up_again_msg
        ErrorCategory.PythonStillDoesNotStart -> R.string.problem_python_install_again_msg
        ErrorCategory.Playlist -> R.string.problem_playlist_msg
        ErrorCategory.AlreadyInArchive -> R.string.problem_archive_msg
        ErrorCategory.AlreadySaved -> R.string.problem_saved_msg
        ErrorCategory.Unknown -> R.string.problem_unknown_msg
    }

/** What the button says. */
@get:StringRes
val Remedy.label: Int
    get() =
        when (this) {
            Remedy.SignIn -> R.string.sign_in
            Remedy.UpdateAndRetry -> R.string.update_and_retry
            Remedy.ChooseFormat -> R.string.choose_other_format
            Remedy.ChooseVideos -> R.string.choose_videos
            Remedy.Retry -> R.string.retry
            Remedy.AllowLocalNetwork -> R.string.allow_access
            Remedy.ChangeProxy -> R.string.change_proxy
            Remedy.FreeSpace -> R.string.free_up_space
            Remedy.ChooseFolder -> R.string.choose_folder
            Remedy.InstallComponent -> R.string.install
            Remedy.DownloadSelkie -> R.string.download_selkie
            Remedy.DownloadAnyway -> R.string.download_anyway
        }
