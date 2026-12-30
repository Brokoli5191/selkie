package app.brokoli5191.selkie.backup

import androidx.room.withTransaction
import app.brokoli5191.selkie.cookies.Cookie
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.cookies.Websites
import app.brokoli5191.selkie.cookies.websiteOf
import app.brokoli5191.selkie.database.AppDatabase
import app.brokoli5191.selkie.download.ArchiveEntry
import app.brokoli5191.selkie.download.DownloadArchive
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.history.newTo
import app.brokoli5191.selkie.links.withoutLogin
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Languages
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Setting
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.settings.Updates
import java.util.Locale
import kotlin.reflect.KMutableProperty0
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class RestoreMode {
    /** Nothing that is here changes. What is new comes on top, see [BackupPart.canBeAdded]. */
    Add,
    /** Everything in the backup takes the place of what is here. */
    Replace,
}

/** For the others there is no way to have what is here and what is in the backup. */
val BackupPart.canBeAdded: Boolean
    get() = this != BackupPart.Settings && this != BackupPart.Logins

/** What only the user can bring back. */
data class LooseEnds(
    /** Where to sign in again. The old login has expired there or the browser has refused it. */
    val websites: List<String> = emptyList(),
    /** Whether the proxy needs its login again. */
    val proxyLogin: Boolean = false,
)

/** Puts everything into a backup and gets it out again. */
class Backups(
    private val settings: Settings,
    private val database: AppDatabase,
    private val history: History,
    private val archive: DownloadArchive,
    private val cookies: CookieStore,
    private val websites: Websites,
    private val language: KMutableProperty0<Locale?> = Languages::chosen,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val commands = database.commands()
    private val restoring = Mutex()

    /** What there is at this moment. */
    suspend fun create(parts: Set<BackupPart>): Backup =
        withContext(Dispatchers.IO) {
            Backup(
                createdAt = now(),
                settings = if (BackupPart.Settings in parts) savedSettings() else null,
                commands = if (BackupPart.Commands in parts) savedCommands() else null,
                links = if (BackupPart.Links in parts) settings[Memory.SavedLinks] else null,
                history = if (BackupPart.History in parts) savedHistory() else null,
                logins = if (BackupPart.Logins in parts) savedLogins() else null,
            )
        }

    private fun savedSettings() =
        SavedSettings(settings.textsOf(SavedOnes), language.get()?.toLanguageTag())

    private suspend fun savedCommands() =
        SavedCommands(
            templates = commands.templates().first(),
            shortcuts = commands.shortcuts().first(),
            lastTemplate = settings[Behavior.Template],
        )

    private suspend fun savedHistory() =
        SavedHistory(history.entries.first(), archive.entries().map(ArchiveEntry::line))

    private suspend fun savedLogins() = SavedLogins(cookies.export(), websites.addresses())

    /**
     * Takes over what is in [backup], either all of it or, if anything goes wrong, nothing.
     *
     * @throws Exception if everything is as it was before
     */
    suspend fun restore(backup: Backup, mode: RestoreMode): LooseEnds =
        withContext(NonCancellable + Dispatchers.IO) {
            restoring.withLock {
                if (mode == RestoreMode.Add) {
                    takingBack(backup.parts.filterTo(mutableSetOf()) { it.canBeAdded }) { before ->
                        add(backup, before)
                    }
                    LooseEnds()
                } else {
                    replaceAll(backup)
                }
            }
        }

    /** If [change] fails, everything is as it was before. */
    private suspend fun takingBack(
        parts: Set<BackupPart>,
        change: suspend (before: Backup) -> Unit,
    ) {
        val before = create(parts)
        val lastTemplate = settings[Behavior.Template]
        try {
            database.withTransaction { change(before) }
        } catch (e: Exception) {
            // The database does its part by itself.
            settings[Behavior.Template] = lastTemplate
            runCatching { replaceOutside(before) }.onFailure(e::addSuppressed)
            throw e
        }
    }

    private suspend fun add(backup: Backup, before: Backup) {
        backup.commands?.let { more ->
            more.newTemplates(before.commands?.templates.orEmpty()).forEach { commands.save(it) }
            more.newShortcuts(before.commands?.shortcuts.orEmpty()).forEach { commands.add(it) }
        }
        backup.links?.let { links ->
            val own = settings[Memory.SavedLinks]
            // A backup without a password has them without their logins.
            val known = own.mapTo(hashSetOf(), String::withoutLogin)
            val new = links.filterNot { it.withoutLogin() in known }
            settings[Memory.SavedLinks] = (own + new).distinct()
        }
        backup.history?.let {
            history.addAll(it.entries.newTo(before.history?.entries.orEmpty()))
            archive.add(it.archive.orEmpty().map(::ArchiveEntry))
        }
    }

    private suspend fun replaceAll(backup: Backup): LooseEnds {
        val saved = backup.settings
        val proxy = settings[Connection.Proxy]
        // On the same phone the login may still be there.
        val hasProxyLogin =
            saved?.lacksProxyLogin == true &&
                proxy.withoutLogin() == saved.texts[Connection.Proxy.key]
        // The browser is missing on some devices, and while Android updates it.
        val new = if (cookies.hasBrowser()) backup else backup.copy(logins = null)
        var refused = emptyList<Cookie>()
        takingBack(new.parts) {
            replaceInDatabase(new)
            refused = replaceOutside(new)
        }
        if (hasProxyLogin) settings[Connection.Proxy] = proxy
        // Without this, nobody would ever use the logins.
        if (saved == null && !new.logins?.cookies.isNullOrEmpty()) {
            settings[Connection.Cookies] = true
        }
        val signedOut =
            backup.logins?.let { logins ->
                val stillSignedIn = logins.copy(cookies = cookies.export()).signedInAt(now())
                val expired = logins.signedInAt(backup.createdAt) - stillSignedIn.toSet()
                logins.addressesOf(expired + refused.map { websiteOf(it.host) })
            }
        return LooseEnds(
            websites = signedOut.orEmpty(),
            proxyLogin = saved?.lacksProxyLogin == true && !hasProxyLogin,
        )
    }

    private suspend fun replaceInDatabase(backup: Backup) {
        backup.commands?.let { new ->
            commands.clearTemplates()
            commands.clearShortcuts()
            new.shortcuts.forEach { commands.add(it.copy(id = 0)) }
            for (template in new.templates) {
                val id = commands.save(template.copy(id = 0)).toInt()
                if (template.id == new.lastTemplate) settings[Behavior.Template] = id
            }
        }
        backup.history?.let { history.replaceWith(it.entries) }
        backup.logins?.let { websites.replaceWith(it.websites) }
    }

    /** @return the cookies that the browser has refused */
    private suspend fun replaceOutside(backup: Backup): List<Cookie> {
        backup.links?.let { settings[Memory.SavedLinks] = it }
        backup.settings?.let { new ->
            settings.replace(SavedOnes, new.texts)
            withContext(Dispatchers.Main) {
                language.set(new.language?.let(Locale::forLanguageTag))
            }
        }
        val refused = backup.logins?.let { cookies.replaceWith(it.cookies.validAt(now())) }
        // Only this can fail because the phone is full, so nothing comes after it.
        backup.history?.archive?.let { archive.replaceWith(it.map(::ArchiveEntry)) }
        return refused.orEmpty()
    }

    private companion object {
        /** All settings but the last template, which belongs to the commands. */
        val SavedOnes: List<Setting<*>> =
            listOf(Appearance, Behavior, Connection, Extras, Formats, Storage, Subtitles, Updates)
                .flatMap { it.all } - Behavior.Template
    }
}
