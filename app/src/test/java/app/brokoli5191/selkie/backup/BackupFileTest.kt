package app.brokoli5191.selkie.backup

import app.brokoli5191.selkie.backup.BackupContent.Problem
import app.brokoli5191.selkie.cookies.Cookie
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupFileTest {
    private val everything = BackupSamples.backup
    private val withoutLogins = everything.copy(logins = null)

    /** Not as slow as for a real password. */
    private val format = BackupFile(iterations = 100)

    private fun read(file: ByteArray, password: String? = null): BackupContent? {
        val content = format.read(file)
        return if (password == null) content else (content as BackupContent.Locked).open(password)
    }

    private val BackupContent?.backup: Backup
        get() = (this as BackupContent.Open).backup

    /** Corrects the checksum at the end, as somebody would who changes a file on purpose. */
    private fun changed(file: ByteArray, change: (ByteArray) -> Unit): ByteArray {
        val content = file.copyOf(file.size - 32).also(change)
        return content + MessageDigest.getInstance("SHA-256").digest(content)
    }

    @Test
    fun `everything comes back out of a file with a password`() {
        val file = format.write(everything, "correct horse")

        assertEquals(everything, read(file, "correct horse").backup)
    }

    @Test
    fun `everything but logins comes back out of a file without a password`() {
        val backup = withoutLogins.copy(settings = SavedSettings(mapOf("theme" to "Dark"), "de"))

        assertEquals(backup, read(format.write(backup)).backup)
    }

    @Test
    fun `an export of Seal is a backup as well`() {
        val templates = """{"templates": [{"id": 1, "name": "Songs", "template": "-x"}]}"""

        assertEquals(
            Backup(commands = SavedCommands(listOf(CommandTemplate(1, "Songs", "-x")), listOf())),
            read(templates.toByteArray()).backup,
        )
        assertEquals(BackupContent.Problem.NoBackup, read("{}".toByteArray()))
    }

    // Somebody has chosen "Video URL" in Seal to get everything again on another phone.
    @Test
    fun `a list of links is one for later`() {
        val links = listOf("https://example.com/watch?v=2", "http://example.com/a_(b)")

        for (text in
            listOf(links.joinToString("\n"), links.joinToString("\r\n\r\n", "\n", " \n"))) {
            assertEquals(Backup(links = links), read(text.toByteArray()).backup)
        }
        // Seal has downloaded this one twice.
        val twice = (links + links).joinToString("\n")
        assertEquals(links, read(twice.toByteArray()).backup.links)
    }

    @Test
    fun `what was left out stays left out`() {
        val backup = Backup(createdAt = 5, links = emptyList())

        assertEquals(backup, read(format.write(backup)).backup)
        assertEquals(setOf(BackupPart.Links), backup.parts)
        assertEquals(BackupPart.entries.toSet(), everything.parts)
    }

    @Test
    fun `logins never get into a file without a password`() {
        assertThrows(IllegalArgumentException::class.java) { format.write(everything) }
    }

    @Test
    fun `the login for the proxy never gets into a file without a password`() {
        val settings = read(format.write(withoutLogins)).backup.settings!!

        assertEquals("socks5://example.com:1080", settings.texts["proxy"])
        assertTrue(settings.lacksProxyLogin)
        assertEquals("Dark", settings.texts["theme"])
    }

    @Test
    fun `logins in links never get into a file without a password`() {
        val secret = "https://name:password@example.com/video"
        val plain = "https://example.com/video"
        val entry =
            HistoryEntry(title = "Kestrel", url = secret, sharedUrl = secret, thumbnailUrl = secret)
        val backup = Backup(links = listOf(secret), history = SavedHistory(listOf(entry)))

        val saved = read(format.write(backup)).backup

        assertEquals(listOf(plain), saved.links)
        assertEquals(
            listOf(entry.copy(url = plain, sharedUrl = plain, thumbnailUrl = plain)),
            saved.history!!.entries,
        )
    }

    @Test
    fun `a wrong password opens nothing, and the right one still does`() {
        val locked = format.read(format.write(everything, "correct horse")) as BackupContent.Locked

        for (wrong in listOf("", "correct horsf", "Correct horse", "correct horse ")) {
            assertNull(wrong, locked.open(wrong))
        }
        assertEquals(everything, locked.open("correct horse").backup)
    }

    @Test
    fun `two files with the same password have nothing in common`() {
        val (first, second) = List(2) { format.write(everything, "correct horse") }

        // Only the beginning, the number of iterations and the length are the same.
        val same = (12 until first.size).count { first[it] == second.getOrNull(it) }
        assertTrue("$same of ${first.size}", same < first.size / 20)
    }

    @Test
    fun `no file opens if a single byte has changed`() {
        for (file in listOf(format.write(withoutLogins), format.write(everything, "password"))) {
            for (i in file.indices) {
                val damaged = file.copyOf().also { it[i] = (it[i] + 1).toByte() }

                val expected =
                    when (i) {
                        in 0..5 -> Problem.NoBackup
                        6 -> Problem.TooNew
                        else -> Problem.Damaged
                    }
                assertEquals("byte $i of ${file.size}", expected, read(damaged))
            }
        }
    }

    @Test
    fun `no file opens if its end is missing`() {
        val file = format.write(everything, "password")
        for (size in 0 until file.size) {
            // It begins with "SELKIE".
            val expected = if (size < 6) Problem.NoBackup else Problem.Damaged

            assertEquals("$size of ${file.size} bytes", expected, read(file.copyOf(size)))
        }
        assertEquals(Problem.Damaged, read(file + 0))
    }

    @Test
    fun `nobody can change what stands in front of the encrypted part`() {
        val file = format.write(everything, "password")
        val lessSafe = changed(file) { it[11] = (it[11] - 1).toByte() }

        assertNotNull(read(file, "password"))
        assertNull(read(lessSafe, "password"))
        assertEquals(Problem.Damaged, read(changed(file) { it[7] = 0 }))
        assertEquals(Problem.Damaged, read(changed(file) { it[7] = 9 }))
    }

    @Test
    fun `nobody can keep the phone busy with a high number`() {
        val file = format.write(everything, "password")
        for (highest in listOf(1, 127, -1)) {
            assertEquals(Problem.Damaged, read(changed(file) { it[8] = highest.toByte() }))
        }
        val none = changed(file) { for (i in 8..11) it[i] = 0 }
        assertEquals(Problem.Damaged, read(none))
    }

    @Test
    fun `a file of a later version says so`() {
        val file = changed(format.write(withoutLogins)) { it[6] = 2 }

        assertEquals(Problem.TooNew, read(file))
    }

    @Test
    fun `everything else is no backup`() {
        val almostLinks =
            listOf(
                "https://example.com and more",
                "https://example.com\nhttps:",
                "https://example.com\nOtters",
                "Look: https://example.com",
                "https",
            )
        val others = listOf("", "S", "SELKI", "SEAL", "{}", "selkie 1 2 3 4 5")
        for (text in others + almostLinks) {
            assertEquals(text, Problem.NoBackup, read(text.toByteArray()))
        }
    }

    private fun fileWith(json: ByteArray): ByteArray {
        val packed = ByteArrayOutputStream()
        GZIPOutputStream(packed).use { it.write(json) }
        return changed(
            "SELKIE".toByteArray() + byteArrayOf(1, 0) + packed.toByteArray() + ByteArray(32),
        ) {}
    }

    @Test
    fun `says that a file is damaged if it is no backup inside`() {
        val inside = listOf("", "[]", "{", """{"links": 5}""", """{"history": {"entries": [{}]}}""")
        for (json in inside) {
            assertEquals(json, Problem.Damaged, read(fileWith(json.toByteArray())))
        }
        val noGzip = "SELKIE".toByteArray() + byteArrayOf(1, 0) + ByteArray(40)
        assertEquals(Problem.Damaged, read(changed(noGzip) {}))
    }

    // Zeros take up a thousandth of their space, so a small file could fill the whole memory.
    @Test
    fun `a file that grows without end is not unpacked`() {
        assertEquals(Problem.Damaged, read(fileWith(ByteArray(BackupFile.MAX_SIZE + 1))))
    }

    @Test
    fun `does not mind what it does not know`() {
        val json =
            """{"createdAt": 7, "links": ["https://example.com/1"], "mood": {"now": "calm"}}"""

        assertEquals(
            Backup(7, links = listOf("https://example.com/1")),
            read(fileWith(json.toByteArray())).backup,
        )
    }

    /**
     * If this fails, nobody can open the backups any more that they have made until now. Either the
     * change was not meant to do that, or it needs a new version of the format. A script has
     * written these files, by the description of [BackupFile] alone.
     */
    @Test
    fun `opens the files of the first version`() {
        fun file(name: String) = javaClass.getResourceAsStream("/backup/$name")!!.readBytes()
        val current = BackupFile()
        val open = current.read(file("open.selkie"))
        val locked = current.read(file("locked.selkie")) as BackupContent.Locked

        assertEquals(everything, locked.open("correct horse").backup)
        assertEquals(
            withoutLogins.copy(settings = everything.settings!!.withoutProxyLogin()),
            open.backup,
        )
    }

    @Test
    fun `nothing gets in that could do harm`() {
        val hostile =
            Backup(
                commands =
                    SavedCommands(
                        listOf(CommandTemplate(1, "Empty", " ")),
                        listOf(OptionShortcut(1, "")),
                    ),
                links =
                    listOf("https://example.com/1\nhttps://example.com/2", "file:///a", "tel:1"),
                history =
                    SavedHistory(
                        entries =
                            listOf(
                                HistoryEntry(
                                    title = "Trap",
                                    url = "intent://example.com#Intent;end",
                                    sharedUrl = "file:///data/user/0/app.brokoli5191.selkie/files",
                                    thumbnailUrl = "content://com.android.contacts/1/photo",
                                    files =
                                        listOf(
                                                "/data/user/0/app.brokoli5191.selkie/a.db",
                                                "/storage/emulated/0/../../../data/user/0/a.db",
                                                "a.mp4",
                                                "/storage/emulated/0/Download/b..mp4",
                                            )
                                            .map { HistoryFile(it, MediaType.Video) },
                                ),
                            ),
                        archive = listOf("youtube 1\nyoutube 2", "youtube", "", "youtube 3"),
                    ),
                logins =
                    SavedLogins(
                        cookies =
                            listOf(
                                Cookie(".example.com", "a", "1; Domain=example.org"),
                                Cookie(".example.com", "b\r\nSet-Cookie: c", "2"),
                                Cookie("", "d", "3"),
                                Cookie(".example.com", "e", "4", path = "login"),
                                BackupSamples.session,
                            ),
                        websites = listOf("javascript:alert(1)", "http://me:pw@example.com/login"),
                    ),
            )

        val read = read(format.write(hostile, "password"), "password").backup

        assertEquals(emptyList<CommandTemplate>(), read.commands!!.templates)
        assertEquals(emptyList<OptionShortcut>(), read.commands.shortcuts)
        assertEquals(listOf("https://example.com/1", "https://example.com/2"), read.links)
        val entry = read.history!!.entries.single()
        assertEquals(listOf("", "", ""), listOf(entry.url, entry.sharedUrl, entry.thumbnailUrl))
        assertEquals(listOf("/storage/emulated/0/Download/b..mp4"), entry.files.map { it.path })
        assertEquals(listOf("youtube 3"), read.history.archive)
        assertEquals(listOf(BackupSamples.session), read.logins!!.cookies)
        assertEquals(listOf("https://example.com/login"), read.logins.websites)
    }

    @Test
    fun `nothing secret shows when somebody prints a backup`() {
        val text = everything.toString()

        assertFalse("hunter2" in text)
        assertFalse("secret%3A1" in text)
    }
}
