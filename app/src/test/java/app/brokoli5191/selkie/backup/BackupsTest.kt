package app.brokoli5191.selkie.backup

import app.brokoli5191.selkie.cookies.Cookie
import app.brokoli5191.selkie.cookies.NoBrowser
import app.brokoli5191.selkie.download.ArchiveEntry
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.ThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

class BackupsTest : BackupTest() {
    /** Everything on the phone, without the IDs, which nobody can see. */
    private suspend fun phone(): Backup = backups.create(BackupPart.entries.toSet()).withoutIds()

    private fun Backup.withoutIds() =
        copy(
            createdAt = 0,
            commands =
                commands?.run {
                    SavedCommands(
                        templates.map { it.copy(id = 0) }.sortedBy { it.name },
                        shortcuts.map { it.copy(id = 0) },
                    )
                },
            history = history?.run { copy(entries = entries.map { it.copy(id = 0) }) },
            logins =
                logins?.run { copy(cookies = cookies.map { it.copy(usedAt = null) }.sorted()) },
        )

    private fun List<Cookie>.sorted() = sortedBy { it.host + it.name }

    @Test
    fun `another phone is like the first one after that`() = runTest {
        fillPhone()

        val looseEnds = backups.restore(everything, RestoreMode.Replace)

        assertEquals(everything.withoutIds(), phone())
        assertEquals(LooseEnds(), looseEnds)
        assertEquals("Small", chosenTemplate())
        // This is about the phone and not about its user.
        assertTrue(settings[Memory.WasWelcomed])
    }

    // A download that is started again finds its command through this ID.
    @Test
    fun `no command gets the ID of an earlier one`() = runTest {
        suspend fun ids() = database.commands().templates().first().map { it.id }.toSet()
        fillPhone()
        val before = ids()

        backups.restore(everything, RestoreMode.Replace)

        assertEquals(emptySet<Int>(), before intersect ids())
    }

    private suspend fun chosenTemplate() =
        database.commands().templates().first().find { it.id == settings[Behavior.Template] }?.name

    @Test
    fun `a new phone is like the first one after that`() = runTest {
        backups.restore(everything, RestoreMode.Replace)

        assertEquals(everything.withoutIds(), phone())
    }

    @Test
    fun `what comes out of one phone goes into another one`() = runTest {
        fillPhone()
        val file = BackupFile(iterations = 10)
        val here = phone()

        val saved = file.write(backups.create(BackupPart.entries.toSet()), "password")
        backups.restore(everything, RestoreMode.Replace)
        val opened = (file.read(saved) as BackupContent.Locked).open("password")
        backups.restore((opened as BackupContent.Open).backup, RestoreMode.Replace)

        assertEquals(here, phone())
    }

    @Test
    fun `what is new comes on top of what is there`() = runTest {
        fillPhone()
        val before = phone()

        val looseEnds = backups.restore(everything, RestoreMode.Add)

        val after = phone()
        assertEquals(before.settings, after.settings)
        assertEquals(before.logins, after.logins)
        assertEquals(listOf("Own", "Small", "Songs"), after.commands!!.templates.map { it.name })
        assertEquals("Own", chosenTemplate())
        assertEquals(listOf("--no-mtime", "--own"), after.commands.shortcuts.map { it.option })
        assertEquals(
            listOf("own", "later", "sometime").map { "https://example.com/$it" },
            after.links,
        )
        assertEquals(
            setOf("Kestrel", "Harbour in fog", "Lanterns"),
            after.history!!.entries.map { it.title }.toSet(),
        )
        assertEquals(setOf("youtube own", "vimeo 77", "youtube 1"), after.history.archive!!.toSet())
        assertEquals(LooseEnds(), looseEnds)
    }

    // A backup without a password has the links without their logins.
    @Test
    fun `what is here is not added again, no matter which of both has a login`() = runTest {
        val link = "https://name:password@example.com/video"
        val plain = "https://example.com/video"
        for ((here, saved) in listOf(link to plain, plain to link)) {
            val entry = HistoryEntry(title = "Kestrel", url = here)
            settings[Memory.SavedLinks] = listOf(here)
            history.replaceWith(listOf(entry))
            val backup =
                Backup(
                    links = listOf(saved),
                    history = SavedHistory(listOf(entry.copy(url = saved))),
                )

            backups.restore(backup, RestoreMode.Add)

            assertEquals(listOf(here), settings[Memory.SavedLinks])
            assertEquals(listOf(here), history.entries.first().map { it.url })
        }
    }

    @Test
    fun `nothing is there twice after adding it twice`() = runTest {
        fillPhone()

        backups.restore(everything, RestoreMode.Add)
        val once = phone()
        backups.restore(everything, RestoreMode.Add)

        assertEquals(once, phone())
    }

    @Test
    fun `what is not in the backup stays as it is`() = runTest {
        fillPhone()
        val before = phone()

        for (mode in RestoreMode.entries) {
            backups.restore(Backup(), mode)
            assertEquals(before, phone())
        }
        backups.restore(Backup(links = emptyList()), RestoreMode.Replace)
        assertEquals(before.copy(links = emptyList()), phone())
    }

    @Test
    fun `only what was asked for gets into a backup`() = runTest {
        fillPhone()

        for (part in BackupPart.entries) {
            assertEquals(setOf(part), backups.create(setOf(part)).parts)
        }
        assertEquals(Backup(createdAt = today), backups.create(emptySet()))
    }

    @Test
    fun `a setting that makes no sense here gets its usual value`() = runTest {
        fillPhone()
        val texts = mapOf("theme" to "Neon", "language" to "Klingon", "unknown" to "5")

        backups.restore(Backup(settings = SavedSettings(texts)), RestoreMode.Replace)

        assertEquals(ThemeMode.System, settings[Appearance.Theme])
        assertEquals("", settings[Storage.VideoFolder])
        assertFalse("unknown" in stored)
        assertNull(language)
        assertEquals("Own", chosenTemplate())
    }

    // The archive is the last one, and nobody can write it because there is no such folder.
    @Test
    fun `everything is as before if one part cannot be restored`() = runTest {
        archiveName = "missing/archive.txt"
        fillPhone()
        val before = phone()

        for (mode in RestoreMode.entries) {
            val failure = runCatching { backups.restore(everything, mode) }.exceptionOrNull()

            assertTrue("$failure", failure is IOException)
            assertEquals(before, phone())
            assertEquals("Own", chosenTemplate())
        }
    }

    @Test
    fun `says where a login has expired since`() = runTest {
        today += 365 * 24 * 60 * 60 * 1000L
        val session = BackupSamples.session
        val logins =
            SavedLogins(
                cookies =
                    listOf(
                        session,
                        session.copy(host = ".patreon.com"),
                        session.copy(host = ".patreon.com", name = "device", expiresAt = null),
                        // Nobody was signed in there any more.
                        session.copy(host = ".vimeo.com", expiresAt = 1),
                    ),
                websites =
                    listOf("instagram", "patreon", "vimeo", "tumblr").map { "https://$it.com/" },
            )

        val looseEnds = backups.restore(everything.copy(logins = logins), RestoreMode.Replace)

        assertEquals(LooseEnds(websites = listOf("https://instagram.com/")), looseEnds)
        assertEquals(listOf("device"), cookies.export().map { it.name })
        assertEquals(4, websites.addresses().size)
    }

    @Test
    fun `says where the browser has refused a login`() = runTest {
        browser.stubborn = setOf("theme")

        val looseEnds = backups.restore(everything, RestoreMode.Replace)

        assertEquals(LooseEnds(websites = everything.logins!!.websites), looseEnds)
        assertEquals(listOf(BackupSamples.session), cookies.export())
    }

    @Test
    @Config(shadows = [NoBrowser::class])
    fun `without a browser there are no logins, but everything else`() = runTest {
        fillPhone()
        val before = phone()

        val looseEnds = backups.restore(everything, RestoreMode.Replace)

        assertEquals(everything.copy(logins = null).withoutIds(), phone().copy(logins = null))
        assertEquals(before.logins, phone().logins)
        assertEquals(LooseEnds(websites = everything.logins!!.websites), looseEnds)
    }

    @Test
    fun `logins are of use even if they come without the settings`() = runTest {
        backups.restore(Backup(logins = everything.logins), RestoreMode.Replace)
        assertTrue(settings[Connection.Cookies])

        // Somebody has turned them off, and this is in the backup as well.
        backups.restore(everything, RestoreMode.Replace)
        assertFalse(settings[Connection.Cookies])
    }

    @Test
    fun `asks for the login of the proxy if it is not here any more`() = runTest {
        val saved = everything.settings!!.withoutProxyLogin()
        val backup = Backup(settings = saved)

        assertTrue(backups.restore(backup, RestoreMode.Replace).proxyLogin)
        assertEquals("socks5://example.com:1080", settings[Connection.Proxy])

        settings[Connection.Proxy] = "socks5://you:pw@example.org:1080"
        assertTrue(backups.restore(backup, RestoreMode.Replace).proxyLogin)
        assertEquals("socks5://example.com:1080", settings[Connection.Proxy])

        settings[Connection.Proxy] = "socks5://you:pw@example.com:1080"
        assertFalse(backups.restore(backup, RestoreMode.Replace).proxyLogin)
        assertEquals("socks5://you:pw@example.com:1080", settings[Connection.Proxy])
    }

    // The history puts what has no date in the order in which it came in.
    @Test
    fun `the latest download of Seal comes first as well`() = runTest {
        fun download(id: Int) = SealDownload(id, "$id", "", "https://example.com/$id", "", "")
        val export = SealBackup(downloadHistory = listOf(2, 1, 3, 4).map(::download))

        for (mode in RestoreMode.entries) {
            history.replaceWith(emptyList())
            backups.restore(export.toBackup(), mode)

            assertEquals(listOf("4", "3", "2", "1"), history.entries.first().map { it.title })
            assertEquals("4", history.latest(1).first().single().title)
        }
    }

    @Test
    fun `the latest download stays the latest`() = runTest {
        val entries =
            (1..5).map { ownEntry.copy(title = "$it", taskId = "$it", files = emptyList()) }

        backups.restore(Backup(history = SavedHistory(entries)), RestoreMode.Replace)

        assertEquals(listOf("1", "2", "3", "4", "5"), history.entries.first().map { it.title })
    }

    @Test
    fun `an export of Seal does not touch the archive because it knows nothing about it`() =
        runTest {
            fillPhone()
            val before = archive.entries()
            val download = SealDownload(1, "Kestrel", "", "https://example.com/1", "", "")
            val export = SealBackup(downloadHistory = listOf(download)).toBackup()

            backups.restore(export, RestoreMode.Replace)
            assertEquals(before, archive.entries())

            val ofSelkie = export.copy(history = export.history!!.copy(archive = emptyList()))
            backups.restore(ofSelkie, RestoreMode.Replace)
            assertEquals(emptyList<ArchiveEntry>(), archive.entries())
        }
}
