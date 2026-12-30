package app.brokoli5191.selkie.backup

import app.brokoli5191.selkie.cookies.Cookie
import app.brokoli5191.selkie.cookies.findWebAddress
import app.brokoli5191.selkie.cookies.hostOf
import app.brokoli5191.selkie.cookies.websiteOf
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.download.withoutSecrets
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.links.findLinks
import app.brokoli5191.selkie.links.withoutLogin
import app.brokoli5191.selkie.settings.Connection
import kotlinx.serialization.Serializable

/** Something that can be put into a backup or left out. */
enum class BackupPart {
    /** With the folders. */
    Settings,
    /** With the shortcuts. */
    Commands,
    /** Those for later. */
    Links,
    History,
    Logins,
}

/**
 * Everything that Selkie has to know to go on somewhere else. A part is null if it was left out.
 *
 * What the properties are called, here and in everything they hold, is what the file says. Whoever
 * renames one makes older backups unreadable.
 */
@Serializable
data class Backup(
    /** In milliseconds since 1970, or 0 if nobody knows. */
    val createdAt: Long = 0,
    val settings: SavedSettings? = null,
    val commands: SavedCommands? = null,
    val links: List<String>? = null,
    val history: SavedHistory? = null,
    val logins: SavedLogins? = null,
) {
    val parts: Set<BackupPart>
        get() = buildSet {
            if (settings != null) add(BackupPart.Settings)
            if (commands != null) add(BackupPart.Commands)
            if (links != null) add(BackupPart.Links)
            if (history != null) add(BackupPart.History)
            if (logins != null) add(BackupPart.Logins)
        }

    /** Whether nobody would miss anything if it was gone. */
    val isEmpty: Boolean
        get() =
            settings?.isEmpty != false &&
                commands?.isEmpty != false &&
                links.isNullOrEmpty() &&
                history?.isEmpty != false &&
                logins?.cookies.isNullOrEmpty()

    /** Without the names and passwords in addresses, for a file that everybody may open. */
    fun withoutLoginsInAddresses(): Backup =
        copy(
            settings = settings?.withoutProxyLogin(),
            links = links?.map(String::withoutLogin)?.distinct(),
            history = history?.run { copy(entries = entries.map { it.withoutLogins() }) },
        )

    fun summary() =
        BackupSummary(
            templates = commands?.templates.orEmpty().size,
            shortcuts = commands?.shortcuts.orEmpty().size,
            links = links.orEmpty().size,
            downloads = history?.entries.orEmpty().size,
            archived = history?.archive.orEmpty().size,
            websites = logins?.signedInAt(createdAt).orEmpty().size,
            hasLoginInCommands = commands?.hasLogin == true,
        )
}

/** How much there is of everything that can be counted. */
data class BackupSummary(
    val templates: Int = 0,
    val shortcuts: Int = 0,
    val links: Int = 0,
    val downloads: Int = 0,
    /** What yt-dlp has noted. It can be there without the history. */
    val archived: Int = 0,
    /** Those on which somebody is signed in. */
    val websites: Int = 0,
    /** Whether whoever reads the commands knows how to sign in somewhere. */
    val hasLoginInCommands: Boolean = false,
) {
    /** Whether there is nothing of a [part] that could be put into a backup. */
    fun lacks(part: BackupPart): Boolean =
        when (part) {
            // There is always something to set, even if everything is as it was in the beginning.
            BackupPart.Settings -> false
            BackupPart.Commands -> templates + shortcuts == 0
            BackupPart.Links -> links == 0
            BackupPart.History -> downloads + archived == 0
            BackupPart.Logins -> websites == 0
        }
}

@Serializable
data class SavedSettings(
    /** What somebody has set, by the keys of the settings. All others have their usual value. */
    val texts: Map<String, String>,
    /** For example `de-AT`, or null if Selkie follows Android. */
    val language: String? = null,
    /** Whether the login for the proxy is missing, because the backup has no password. */
    val lacksProxyLogin: Boolean = false,
) {
    /** Whether everything is as it was in the beginning. */
    val isEmpty: Boolean
        get() = texts.isEmpty() && language == null

    /** The proxy can have a password in its address. */
    fun withoutProxyLogin(): SavedSettings {
        val proxy = texts[Connection.Proxy.key].orEmpty()
        val address = proxy.withoutLogin()
        return if (address == proxy) this
        else copy(texts = texts + (Connection.Proxy.key to address), lacksProxyLogin = true)
    }

    // The values stay out of any log.
    override fun toString() = "SavedSettings(${texts.keys})"
}

/** The IDs are only valid inside of the backup. */
@Serializable
data class SavedCommands(
    val templates: List<CommandTemplate>,
    val shortcuts: List<OptionShortcut>,
    /** The ID of the template that was used last. */
    val lastTemplate: Int? = null,
) {
    val isEmpty: Boolean
        get() = templates.isEmpty() && shortcuts.isEmpty()

    /** Whether there is a password in one of them, or something that is as good as one. */
    val hasLogin: Boolean
        get() =
            (templates.map(CommandTemplate::template) + shortcuts.map(OptionShortcut::option)).any {
                PASSWORD_OPTION in it || it != it.withoutSecrets()
            }

    /**
     * The templates that are not among the [existing] ones, each of them once and without an ID.
     */
    fun newTemplates(existing: List<CommandTemplate>): List<CommandTemplate> {
        val known = existing.mapTo(mutableSetOf()) { it.name to it.template }
        return templates.filter { known.add(it.name to it.template) }.map { it.copy(id = 0) }
    }

    /** The same for shortcuts. */
    fun newShortcuts(existing: List<OptionShortcut>): List<OptionShortcut> {
        val known = existing.mapTo(mutableSetOf(), OptionShortcut::option)
        return shortcuts.filter { known.add(it.option) }.map { it.copy(id = 0) }
    }
}

/** Every option of yt-dlp that takes a password. */
private val PASSWORD_OPTION =
    Regex("""(?<!\S)(?:-p|--(?:(?:video|ap|client-certificate)-)?password)(?=[\s=])""")

@Serializable
data class SavedHistory(
    /** The latest first. */
    val entries: List<HistoryEntry>,
    /**
     * What yt-dlp has noted, so that it downloads nothing twice. The latest first. Null if the
     * backup knows nothing about it, like an export of Seal.
     */
    val archive: List<String>? = null,
) {
    val isEmpty: Boolean
        get() = entries.isEmpty() && archive.isNullOrEmpty()
}

private fun HistoryEntry.withoutLogins() =
    copy(
        url = url.withoutLogin(),
        sharedUrl = sharedUrl.withoutLogin(),
        thumbnailUrl = thumbnailUrl.withoutLogin(),
    )

@Serializable
data class SavedLogins(
    val cookies: List<Cookie>,
    /** Where to sign in again, one address for each website. */
    val websites: List<String>,
) {
    /**
     * The names of the [websites] with a login that is valid at that [time], in milliseconds
     * since 1970.
     */
    fun signedInAt(time: Long): List<String> {
        val withCookies = cookies.validAt(time).mapTo(hashSetOf()) { websiteOf(it.host) }
        return websites.map(::nameOf).filter { it in withCookies }
    }

    /** Where to sign in on the websites with these [names]. */
    fun addressesOf(names: List<String>): List<String> {
        val known = websites.associateBy(::nameOf)
        return names.distinct().map { known[it] ?: "https://$it/" }
    }

    private fun nameOf(address: String) = websiteOf(hostOf(address))
}

/** @param time in milliseconds since 1970 */
internal fun List<Cookie>.validAt(time: Long): List<Cookie> = filter {
    it.expiresAt == null || it.expiresAt > time / 1000
}

/**
 * The backup without anything that Selkie would never have written. Files can come from other
 * people as well, and nobody can see what is in one.
 */
internal fun Backup.checked(): Backup =
    copy(
        commands =
            commands?.run {
                copy(
                    templates = templates.filter { it.template.isNotBlank() },
                    shortcuts = shortcuts.filter { it.option.isNotBlank() },
                )
            },
        links = links?.flatMap(::findLinks)?.distinct(),
        history =
            history?.run {
                copy(
                    entries = entries.map { it.checked() },
                    archive = archive?.filter { ARCHIVE_LINE.matches(it) },
                )
            },
        logins =
            logins?.run {
                copy(
                    cookies = cookies.filter { it.isComplete },
                    websites = websites.mapNotNull(::findWebAddress),
                )
            },
    )

private fun HistoryEntry.checked(): HistoryEntry {
    fun link(text: String) = text.takeIf { WEB_LINK.matchesAt(it, 0) }.orEmpty()
    return copy(
        url = link(url),
        sharedUrl = link(sharedUrl),
        thumbnailUrl = link(thumbnailUrl),
        // Whoever deletes a download deletes what is at this place.
        files = files.filter { it.path.isInSharedStorage },
    )
}

/** Not in the folders that belong to the app itself. */
private val String.isInSharedStorage: Boolean
    get() = startsWith("content:") || startsWith("/storage/") && ".." !in split('/')

/** A line break would make two cookies out of one, and a semicolon would add an attribute. */
private val Cookie.isComplete: Boolean
    get() =
        host.isNotEmpty() &&
            path.startsWith('/') &&
            listOf(host, name, value, path).none { text ->
                text.any { it == ';' || it.isISOControl() }
            }

private val WEB_LINK = Regex("https?://", RegexOption.IGNORE_CASE)

/** The name of the website and an ID, for example `youtube dQw4w9WgXcQ`. */
private val ARCHIVE_LINE = Regex("""\S+ \S.*""")
