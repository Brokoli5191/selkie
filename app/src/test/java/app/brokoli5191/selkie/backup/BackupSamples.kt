package app.brokoli5191.selkie.backup

import app.brokoli5191.selkie.cookies.Cookie
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.media.MediaType

/** A backup in which everything is different from what a new phone has. */
object BackupSamples {
    /** 27 December 2026, 10:00 UTC. */
    const val TODAY = 1_798_365_600_000

    private const val DAY = 24 * 60 * 60 * 1000L

    val post =
        HistoryEntry(
            title = "Harbour in fog",
            uploader = "Marta Holub",
            url = "https://www.instagram.com/p/abc/",
            thumbnailUrl = "https://example.com/abc.jpg",
            website = "Instagram",
            mediaId = "abc",
            sharedUrl = "https://instagram.com/share/xyz",
            finishedAt = TODAY - DAY,
            taskId = "task 2",
            files =
                listOf(
                    HistoryFile("/storage/emulated/0/Pictures/Selkie/a.jpg", MediaType.Image, 10),
                    HistoryFile("content://sd.card/document/b.mp4", MediaType.Video, 20),
                ),
            missing = 1,
        )

    val song =
        HistoryEntry(
            title = "Lanterns",
            uploader = "The Low Tides",
            url = "https://www.youtube.com/watch?v=1",
            website = "Youtube",
            mediaId = "1",
            sharedUrl = "https://youtu.be/1",
            duration = 180,
            finishedAt = TODAY - 2 * DAY,
            taskId = "task 1",
            files =
                listOf(
                    HistoryFile("/storage/emulated/0/Music/Lanterns.m4a", MediaType.Audio, 30),
                ),
        )

    val session =
        Cookie(
            host = ".instagram.com",
            name = "sessionid",
            value = "secret%3A1",
            expiresAt = (TODAY + 90 * DAY) / 1000,
            isHttpOnly = true,
            sameSite = Cookie.SameSite.None,
            priority = Cookie.Priority.High,
        )

    val backup =
        Backup(
            createdAt = TODAY,
            settings =
                SavedSettings(
                    texts =
                        mapOf(
                            "theme" to "Dark",
                            "concurrent_fragments" to "4",
                            "proxy" to "socks5://me:hunter2@example.com:1080",
                            "use_proxy" to "true",
                        ),
                    language = "de-AT",
                ),
            commands =
                SavedCommands(
                    templates =
                        listOf(
                            CommandTemplate(3, "Songs", "-x --audio-format mp3"),
                            CommandTemplate(8, "Small", "-S \"+size\""),
                        ),
                    shortcuts = listOf(OptionShortcut(1, "--no-mtime")),
                    lastTemplate = 8,
                ),
            links = listOf("https://example.com/later", "https://example.com/sometime"),
            history = SavedHistory(listOf(post, song), archive = listOf("youtube 1", "vimeo 77")),
            logins =
                SavedLogins(
                    cookies =
                        listOf(
                            session,
                            Cookie("www.instagram.com", "theme", "dark", isSecure = false),
                        ),
                    websites = listOf("https://www.instagram.com/"),
                ),
        )
}
