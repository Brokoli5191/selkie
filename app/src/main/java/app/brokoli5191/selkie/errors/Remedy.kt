package app.brokoli5191.selkie.errors

/** The one thing that most likely helps after something went wrong. */
enum class Remedy {
    /** Opens the page of the website where people sign in. */
    SignIn,
    /** Gets the newest version of the program first. */
    UpdateAndRetry,
    ChooseFormat,
    ChooseVideos,
    Retry,
    /** Android asks the user whether Selkie may reach the devices in the same network. */
    AllowLocalNetwork,
    /** Opens the page with the address and the login of the proxy. */
    ChangeProxy,
    /** Opens the page of Android that shows what takes up the space. */
    FreeSpace,
    ChooseFolder,
    /** Fetches gallery-dl, which gets the pictures. */
    InstallComponent,
    /** Opens the page with the newest version of the app, to install it over this one. */
    DownloadSelkie,
    /** Although it was downloaded before. */
    DownloadAnyway,
}

/**
 * What this means for somebody who has only asked what there is behind a link. Nobody has chosen a
 * format or a folder for that, so nobody can choose another one.
 */
val ErrorCategory.ofLookup: ErrorCategory
    get() =
        when (this) {
            ErrorCategory.FormatUnavailable,
            ErrorCategory.FolderProblem -> ErrorCategory.Unknown

            else -> this
        }

/** Null if nobody can do anything about it. */
val ErrorCategory.remedy: Remedy?
    get() =
        when (this) {
            ErrorCategory.LoginRequired -> Remedy.SignIn
            ErrorCategory.ExtractorBroken -> Remedy.UpdateAndRetry
            ErrorCategory.FormatUnavailable -> Remedy.ChooseFormat
            ErrorCategory.NotYetBegun,
            ErrorCategory.Network,
            ErrorCategory.PythonDoesNotStart,
            // The command runs as it is saved by then.
            ErrorCategory.NameTooLong,
            // Nobody knows what is wrong, so it can only be tried once more.
            ErrorCategory.Unknown -> Remedy.Retry
            ErrorCategory.LocalNetwork -> Remedy.AllowLocalNetwork
            ErrorCategory.ProxyRefused,
            ErrorCategory.ProxyUnreachable -> Remedy.ChangeProxy
            ErrorCategory.StorageFull -> Remedy.FreeSpace
            ErrorCategory.FolderProblem,
            ErrorCategory.FileTooLarge -> Remedy.ChooseFolder
            ErrorCategory.ComponentMissing -> Remedy.InstallComponent
            ErrorCategory.PythonStillDoesNotStart -> Remedy.DownloadSelkie
            ErrorCategory.Playlist -> Remedy.ChooseVideos
            ErrorCategory.AlreadyInArchive,
            ErrorCategory.AlreadySaved -> Remedy.DownloadAnyway
            ErrorCategory.BrowserOnly,
            ErrorCategory.Unavailable,
            ErrorCategory.GeoBlocked,
            ErrorCategory.Drm,
            ErrorCategory.UnsupportedSite,
            ErrorCategory.LacksProgram,
            ErrorCategory.NoVideoInPost,
            ErrorCategory.DoesNotStart -> null
        }

/** Whether nothing is wrong, because it is all there already. */
val ErrorCategory.isNoFailure: Boolean
    get() = this == ErrorCategory.AlreadyInArchive || this == ErrorCategory.AlreadySaved

/** Whether it ends the same way every time. Everything else can go well with another try. */
val ErrorCategory.isFinal: Boolean
    get() = this == ErrorCategory.Drm || isNoFailure
