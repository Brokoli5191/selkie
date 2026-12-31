package app.brokoli5191.selkie.errors

import kotlinx.serialization.Serializable

/** Why something failed, as far as it can be told for sure. */
@Serializable
enum class ErrorCategory {
    /** The website wants a login, an age check or a proof that no bot is asking. */
    LoginRequired,

    /** The program does not understand the website any more. A newer version usually does. */
    ExtractorBroken,

    /**
     * The website turns away everything that is not a browser. yt-dlp can pass for one, but not
     * with the Python of this app.
     */
    BrowserOnly,

    /** Private, deleted or offline. */
    Unavailable,

    /** A premiere or a live stream that begins later. */
    NotYetBegun,
    GeoBlocked,
    Drm,
    FormatUnavailable,
    UnsupportedSite,

    /** No connection, a timeout or too many requests. */
    Network,

    /** The way leads to a device at home, and Android has not been told that this is fine. */
    LocalNetwork,

    /** The proxy wants another login, or it does not lead to this website. */
    ProxyRefused,

    /** Nobody answers where the proxy should be. The phone may only be in another network. */
    ProxyUnreachable,
    StorageFull,
    FolderProblem,

    /** Many SD cards have no room for more than 4 GB in one file. */
    FileTooLarge,

    /** A command has given the file a name that Android does not take. */
    NameTooLong,

    /**
     * yt-dlp needs something that Selkie does not have, for example PhantomJS. Some websites only
     * want that now and then.
     */
    LacksProgram,

    /** A post that has only pictures, or only text. */
    NoVideoInPost,

    /** There may be pictures, but gallery-dl is not installed. */
    ComponentMissing,

    /** gallery-dl was fetched, but this phone cannot run it. */
    DoesNotStart,

    /**
     * Android cannot load Python, which runs yt-dlp and gallery-dl. A file of it may be missing or
     * damaged.
     */
    PythonDoesNotStart,

    /** The same after somebody has asked for another try, and everything was unpacked once more. */
    PythonStillDoesNotStart,

    /** The link leads to a playlist, and nobody has chosen from it yet. */
    Playlist,

    /** The file with the names of earlier downloads says that this is one of them. */
    AlreadyInArchive,

    /** The history says so, and the files are still there. */
    AlreadySaved,

    /** Everything else. A wrong explanation would be worse than none. */
    Unknown,
}
