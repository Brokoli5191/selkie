package app.brokoli5191.selkie.backup

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SealBackupTest {
    private val songs =
        CommandTemplate(1, "Songs", "-x --audio-format mp3\n-o \"%(title)s.%(ext)s\"")
    private val sorting = CommandTemplate(4, "Größe zuerst", "-S \"+size\"")

    /** Written by Seal 1.13 with "Export to clipboard" on the page with the templates. */
    private val templateExport =
        """
        {
            "templates": [
                {
                    "id": 1,
                    "name": "Songs",
                    "template": "-x --audio-format mp3\n-o \"%(title)s.%(ext)s\""
                },
                {
                    "id": 4,
                    "name": "Größe zuerst",
                    "template": "-S \"+size\""
                }
            ],
            "shortcuts": [
                {
                    "id": 2,
                    "option": "--no-mtime"
                },
                {
                    "id": 3,
                    "option": "--output \"%(title)s.%(ext)s\""
                }
            ]
        }
        """
            .trimIndent()

    /** As Seal 1.13 writes it with "Export" on the page with the history. */
    private val historyExport =
        """
        {
            "downloadHistory": [
                {
                    "id": 12,
                    "videoTitle": "Lanterns",
                    "videoAuthor": "The Low Tides",
                    "videoUrl": "https://example.com/watch?v=2",
                    "thumbnailUrl": "https://example.com/2.jpg",
                    "videoPath": "/storage/emulated/0/Download/Seal/Audio/Lanterns [2].m4a",
                    "extractor": "Example"
                },
                {
                    "id": 11,
                    "videoTitle": "Otters",
                    "videoAuthor": "Harbour Cam",
                    "videoUrl": "https://example.com/watch?v=1",
                    "thumbnailUrl": "",
                    "videoPath": "content://com.android.externalstorage.documents/document/1"
                },
                {
                    "id": 13,
                    "videoTitle": "First snow",
                    "videoAuthor": "Marta Holub",
                    "videoUrl": "https://example.com/watch?v=3",
                    "thumbnailUrl": "https://example.com/3.jpg",
                    "videoPath": "/storage/emulated/0/Download/Seal/First snow [3].mp4",
                    "extractor": "Example"
                }
            ]
        }
        """
            .trimIndent()

    private val templates =
        SealBackup(
            templates = listOf(songs, sorting),
            shortcuts =
                listOf(
                    OptionShortcut(2, "--no-mtime"),
                    OptionShortcut(3, "--output \"%(title)s.%(ext)s\""),
                ),
        )

    private val history =
        SealBackup(
            downloadHistory =
                listOf(
                    SealDownload(
                        id = 12,
                        videoTitle = "Lanterns",
                        videoAuthor = "The Low Tides",
                        videoUrl = "https://example.com/watch?v=2",
                        thumbnailUrl = "https://example.com/2.jpg",
                        videoPath = "/storage/emulated/0/Download/Seal/Audio/Lanterns [2].m4a",
                        extractor = "Example",
                    ),
                    SealDownload(
                        id = 11,
                        videoTitle = "Otters",
                        videoAuthor = "Harbour Cam",
                        videoUrl = "https://example.com/watch?v=1",
                        thumbnailUrl = "",
                        videoPath = "content://com.android.externalstorage.documents/document/1",
                        extractor = "Unknown",
                    ),
                    SealDownload(
                        id = 13,
                        videoTitle = "First snow",
                        videoAuthor = "Marta Holub",
                        videoUrl = "https://example.com/watch?v=3",
                        thumbnailUrl = "https://example.com/3.jpg",
                        videoPath = "/storage/emulated/0/Download/Seal/First snow [3].mp4",
                        extractor = "Example",
                    ),
                ),
        )

    @Test
    fun `reads what Seal exports`() {
        assertEquals(templates, SealBackup.read(templateExport))
        assertEquals(history, SealBackup.read(historyExport))
    }

    @Test
    fun `writes it exactly like Seal`() {
        assertEquals(templateExport, templates.write())
        assertEquals(historyExport, history.write())
    }

    @Test
    fun `an empty list is something else than no list`() {
        val backup = SealBackup(templates = listOf(songs), shortcuts = emptyList())

        assertEquals(backup, SealBackup.read(backup.write()))
        assertNull(SealBackup.read(backup.write())?.downloadHistory)
    }

    @Test
    fun `reads all three lists at once`() {
        val everything = templates.copy(downloadHistory = history.downloadHistory)

        assertEquals(everything, SealBackup.read(everything.write()))
    }

    @Test
    fun `reads the list of templates from the first versions`() {
        val text = """[{"id":1,"name":"Sorting","template":"--no-mtime -S \"ext\""}]"""

        assertEquals(
            SealBackup(templates = listOf(CommandTemplate(1, "Sorting", "--no-mtime -S \"ext\""))),
            SealBackup.read(text),
        )
    }

    @Test
    fun `knows nothing of new fields and does not mind`() {
        val text =
            """
            {"version": 3, "settings": {"theme": "dark"},
             "templates": [{"id": 1, "name": "Songs", "template": "-x", "color": [1, 2]}],
             "shortcuts": [{"id": 1, "option": "-k", "group": null}],
             "downloadHistory": [{"id": 1, "videoTitle": "Otters", "videoAuthor": "Harbour Cam",
                "videoUrl": "https://example.com/1", "thumbnailUrl": "", "videoPath": "/1.mp4",
                "extractor": "Example", "size": 12}]}
            """

        val backup = SealBackup.read(text)!!

        assertEquals(listOf(CommandTemplate(1, "Songs", "-x")), backup.templates)
        assertEquals(listOf(OptionShortcut(1, "-k")), backup.shortcuts)
        assertEquals("Example", backup.downloadHistory?.single()?.extractor)
    }

    @Test
    fun `gets along without some of the fields`() {
        val text =
            """
            {"templates": [{"template": " -x\n-k "}, {"id": null, "name": null, "template": "-F"}],
             "shortcuts": [{"option": "-k"}],
             "downloadHistory": [{"videoUrl": "https://example.com/1"}]}
            """

        val backup = SealBackup.read(text)!!

        assertEquals(
            listOf(CommandTemplate(0, "-x", "-x\n-k"), CommandTemplate(0, "-F", "-F")),
            backup.templates,
        )
        assertEquals(listOf(OptionShortcut(0, "-k")), backup.shortcuts)
        assertEquals(
            listOf(SealDownload(0, "", "", "https://example.com/1", "", "", "Unknown")),
            backup.downloadHistory,
        )
    }

    // Selkie would never store them like this, so nobody could change it back to what works.
    @Test
    fun `makes something that only works in a shell work here`() {
        val text =
            """
            {"templates": [{"id": 1, "name": "WAV", "template": "yt-dlp -x \\\n--audio-format wav "},
                           {"id": 2, "name": "Nothing", "template": "yt-dlp"}],
             "shortcuts": [{"id": 1, "option": " --no-mtime "}, {"id": 2, "option": "--no-mtime"}]}
            """

        val backup = SealBackup.read(text)!!

        val wav = CommandTemplate(1, "WAV", "-x \n--audio-format wav")
        assertEquals(listOf(wav), backup.templates)
        assertEquals(
            listOf(OptionShortcut(0, "--no-mtime")),
            backup.commands!!.newShortcuts(emptyList()),
        )
    }

    @Test
    fun `leaves out entries that say nothing`() {
        val text =
            """
            {"templates": [{"id": 1, "name": "Empty", "template": " "}, {"name": "None"}, 5, null],
             "shortcuts": [{"id": 1, "option": ""}, {}, "-x", {"option": ["-x"]}],
             "downloadHistory": [{"id": 1, "extractor": "Example"}, []]}
            """

        assertEquals(
            SealBackup(emptyList(), emptyList(), emptyList()),
            SealBackup.read(text),
        )
    }

    @Test
    fun `everything else is no backup`() {
        listOf(
                "",
                " ",
                "https://example.com/watch?v=1",
                "-x --audio-format mp3",
                "null",
                "5",
                "[]",
                "[1, 2]",
                "{}",
                """{"theme": "dark"}""",
                """{"templates": 5}""",
                """{"templates": [{"id": 1, "name": "Songs", "templ""",
            )
            .forEach { assertNull(it, SealBackup.read(it)) }
    }

    @Test
    fun `only what is not there yet is new`() {
        val existing = listOf(songs.copy(id = 7), CommandTemplate(8, "Größe zuerst", "-S size"))
        val commands = templates.commands!!

        // The same name with another command is another template.
        assertEquals(listOf(sorting.copy(id = 0)), commands.newTemplates(existing))
        assertEquals(
            listOf("--no-mtime"),
            commands.newShortcuts(listOf(OptionShortcut(1, "--output \"%(title)s.%(ext)s\""))).map {
                it.option
            },
        )
    }

    @Test
    fun `nothing is new twice`() {
        val commands =
            SavedCommands(
                templates = listOf(songs, songs.copy(id = 2), songs.copy(name = "Music")),
                shortcuts = listOf(OptionShortcut(1, "-k"), OptionShortcut(2, "-k")),
            )

        assertEquals(listOf("Songs", "Music"), commands.newTemplates(emptyList()).map { it.name })
        assertEquals(listOf(OptionShortcut(0, "-k")), commands.newShortcuts(emptyList()))
    }

    // Selkie puts the latest first, and Seal does not.
    @Test
    fun `can be restored like one of Selkie's own backups`() {
        assertEquals(
            Backup(commands = SavedCommands(listOf(songs, sorting), templates.shortcuts!!)),
            templates.toBackup(),
        )
        assertEquals(
            Backup(
                history =
                    SavedHistory(
                        listOf(
                            HistoryEntry(
                                title = "First snow",
                                uploader = "Marta Holub",
                                url = "https://example.com/watch?v=3",
                                thumbnailUrl = "https://example.com/3.jpg",
                                website = "Example",
                                files =
                                    listOf(
                                        HistoryFile(
                                            "/storage/emulated/0/Download/Seal/First snow [3].mp4",
                                            MediaType.Video,
                                        ),
                                    ),
                            ),
                            HistoryEntry(
                                title = "Lanterns",
                                uploader = "The Low Tides",
                                url = "https://example.com/watch?v=2",
                                thumbnailUrl = "https://example.com/2.jpg",
                                website = "Example",
                                files =
                                    listOf(
                                        HistoryFile(
                                            "/storage/emulated/0/Download/Seal/Audio/Lanterns [2].m4a",
                                            MediaType.Audio,
                                        ),
                                    ),
                            ),
                            HistoryEntry(
                                title = "Otters",
                                uploader = "Harbour Cam",
                                url = "https://example.com/watch?v=1",
                                website = "Unknown",
                                files =
                                    listOf(
                                        HistoryFile(
                                            "content://com.android.externalstorage.documents/document/1",
                                            MediaType.Video,
                                        ),
                                    ),
                            ),
                        ),
                    ),
            ),
            history.toBackup(),
        )
    }

    // Nobody writes such an export any more, but nobody should lose the order in one either.
    @Test
    fun `downloads without a number stay in their order`() {
        val all = listOf("One", "Two", "Three").map { SealDownload(0, it, "", "", "", "") }

        val entries = SealBackup(downloadHistory = all).toBackup().history!!.entries

        assertEquals(listOf("One", "Two", "Three"), entries.map { it.title })
    }

    @Test
    fun `knows a song by its file`() {
        fun typeOf(path: String) =
            SealBackup(downloadHistory = listOf(SealDownload(1, "", "", "", "", path)))
                .toBackup()
                .history!!
                .entries
                .single()
                .types

        assertEquals(setOf(MediaType.Audio), typeOf("/storage/emulated/0/Music/a.opus"))
        assertEquals(setOf(MediaType.Audio), typeOf("content://sd/tree/1/document/1%3Aa%20b.m4a"))
        // Seal writes nothing if it does not know where the file is.
        assertEquals(emptySet<MediaType>(), typeOf(""))
    }
}
