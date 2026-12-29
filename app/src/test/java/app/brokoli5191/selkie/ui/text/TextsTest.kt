package app.brokoli5191.selkie.ui.text

import android.app.Application
import androidx.compose.ui.R as LibraryR
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaStream
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.toLengthText
import app.brokoli5191.selkie.service.toPercent
import app.brokoli5191.selkie.ui.Samples
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class TextsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val task = Task("https://www.example.com/1", Task.Job.Media(DownloadPreferences()))

    private fun assertStatus(english: String, german: String, task: Task) =
        assertSays(english, german) { task.status() }

    private fun assertStatus(english: String, german: String, state: TaskState) =
        assertStatus(english, german, task.copy(state = state))

    @Test
    fun `the length of a video is written as in a player`() {
        val lengths =
            mapOf(
                0 to "0:00",
                59 to "0:59",
                60 to "1:00",
                754 to "12:34",
                3599 to "59:59",
                3600 to "1:00:00",
                36_000 to "10:00:00",
            )

        assertEquals(lengths, lengths.mapValues { (seconds, _) -> seconds.toLengthText(app) })
    }

    @Test
    fun `the time that is left gets rougher the longer it takes`() {
        assertSays("0 sec", "0 Sek.") { timeText(0) }
        assertSays("59 sec", "59 Sek.") { timeText(59) }
        assertSays("1 min", "1 Min.") { timeText(60) }
        assertSays("2 min", "2 Min.") { timeText(90) }
        assertSays("59 min", "59 Min.") { timeText(3569) }
        assertSays("1 hr, 20 min", "1 Std., 20 Min.") { timeText(4800) }
    }

    @Test
    fun `a full hour has no minutes`() {
        assertSays("1 hr", "1 Std.") { timeText(3599) }
        assertSays("1 hr", "1 Std.") { timeText(3600) }
        assertSays("2 hr", "2 Std.") { timeText(7200) }
    }

    @Test
    fun `nobody has to know that a download takes another week`() {
        assertSays("2 min left", "noch 2 Min.") { timeLeftText(90).orEmpty() }
        assertSays("23 hr, 59 min left", "noch 23 Std., 59 Min.") { timeLeftText(86_340).orEmpty() }
        assertSays("nothing", "nothing") { timeLeftText(86_400) ?: "nothing" }
    }

    @Test
    fun `a date is written in the language of the text around it`() {
        assertSays("December 27, 2026", "27. Dezember 2026") { dateText(1_798_360_860_000) }
    }

    @Test
    fun `sizes are short`() {
        assertSays("0 B", "0 B") { sizeText(0) }
        assertSays("3.4 MB", "3,4 MB") { sizeText(3_400_000) }
        assertSays("84 MB", "84 MB") { sizeText(84_300_000) }
        assertSays("1.2 GB", "1,2 GB") { sizeText(1_200_000_000) }
    }

    @Test
    fun `no more than everything can be done`() {
        assertSays("40%", "40 %") { percentText(0.4f) }
        // Something is still missing.
        assertSays("99%", "99 %") { percentText(0.9999f) }
        // The size at the beginning is often only an estimate.
        assertSays("100%", "100 %") { percentText(1.02f) }
    }

    @Test
    fun `no percent gets lost on the way`() {
        val percents = (0..100).toList()

        assertEquals(percents, percents.map { (it / 100f).toPercent() })
    }

    @Test
    fun `a task that waits for its turn says where it comes from`() {
        assertStatus("Slow Windows", "Slow Windows", Samples.task("Night train", "Slow Windows"))
        assertStatus("example.com", "example.com", TaskState.Queued)
    }

    @Test
    fun `a task that waits for a network says for which`() {
        assertStatus(
            "Waiting for internet",
            "Wartet auf Internet",
            TaskState.WaitingForNetwork(TaskState.Reason.Offline),
        )
        assertStatus(
            "Waiting for Wi-Fi",
            "Wartet auf WLAN",
            TaskState.WaitingForNetwork(TaskState.Reason.MobileData),
        )
        for (reason in listOf(TaskState.Reason.WifiLogin, TaskState.Reason.WifiLoginOrMobileData)) {
            assertStatus(
                "Sign in to the Wi-Fi first",
                "Melde dich zuerst im WLAN an",
                TaskState.WaitingForNetwork(reason),
            )
        }
        assertStatus(
            "This Wi-Fi counts as mobile data",
            "Dieses WLAN zählt als mobile Daten",
            TaskState.WaitingForNetwork(TaskState.Reason.MeteredWifi),
        )
        assertStatus(
            "Your VPN counts as mobile data",
            "Dein VPN zählt als mobile Daten",
            TaskState.WaitingForNetwork(TaskState.Reason.MeteredVpn),
        )
        assertStatus(
            "Connection problem, trying again soon",
            "Verbindungsproblem, neuer Versuch in Kürze",
            TaskState.WaitingForNetwork(TaskState.Reason.NoAnswer),
        )
    }

    @Test
    fun `a task that waits for space says how much is missing`() {
        val waiting = TaskState.WaitingForSpace(needed = 2_000_000_000, missing = 1_200_000_000)

        assertStatus("Needs 1.2 GB more", "Es fehlen noch 1,2 GB", waiting)
        assertStatus(
            "Needs 1.2 GB more on the SD card",
            "Auf der SD-Karte fehlen noch 1,2 GB",
            waiting.copy(isOnCard = true),
        )
        // Nobody knows it, or the downloads that are running only have to be done first.
        assertStatus("example.com", "example.com", waiting.copy(missing = null))
    }

    @Test
    fun `what does not fit names both numbers`() {
        val shortage = Shortage(needed = 3_400_000_000, free = 1_200_000_000)

        assertSays(
            "This needs about 3.4 GB until it is done. Only 1.2 GB are free.",
            "Bis es fertig ist, braucht das etwa 3,4 GB. Frei sind nur 1,2 GB.",
        ) {
            shortage.text()
        }
        assertSays(
            "This needs about 3.4 GB on the SD card. Only 1.2 GB are free there.",
            "Auf der SD-Karte braucht das etwa 3,4 GB. Frei sind dort nur 1,2 GB.",
        ) {
            shortage.copy(isOnCard = true).text()
        }
    }

    @Test
    fun `a stopped task says how far it was and whether somebody wanted that`() {
        assertStatus("Canceled", "Abgebrochen", TaskState.Canceled())
        assertStatus(
            "Canceled at 40%",
            "Abgebrochen bei 40 %",
            TaskState.Canceled(fraction = 0.4f),
        )
        assertStatus("Interrupted", "Unterbrochen", TaskState.Canceled(isInterrupted = true))
        assertStatus(
            "Interrupted at 40%",
            "Unterbrochen bei 40 %",
            TaskState.Canceled(fraction = 0.4f, isInterrupted = true),
        )
    }

    // Jetpack Compose says "Tabelle schließen" and "Wechseln", and TalkBack reads that out loud.
    @Test
    @Config(qualifiers = "de-rAT")
    fun `TalkBack knows what a sheet and a switch are called in German`() {
        assertEquals("Schließen", app.getString(LibraryR.string.close_sheet))
        assertEquals("Schalter", app.getString(LibraryR.string.switch_role))
    }

    @Test
    fun `a finished task says what came of it`() {
        val post = TaskState.Completed(listOf("/a/1.jpg", "/a/2.mp4", "/a/2.en.srt", "/a/3.jpg"))
        assertStatus("Video, Images", "Video, Bilder", post)

        // What yt-dlp has said before was only an estimate.
        val info = MediaInfo(streams = listOf(MediaStream(size = 120_000_000)))
        assertStatus(
            "Video, Images, 84 MB",
            "Video, Bilder, 84 MB",
            task.copy(state = post.copy(size = 84_000_000), info = info),
        )
        assertStatus("Video, Images", "Video, Bilder", task.copy(state = post, info = info))
        // A command can make any kind of file.
        assertStatus("Finished", "Fertig", TaskState.Completed(listOf("/a/chat.json")))
    }

    @Test
    fun `a post tells how much of it is missing`() {
        val one = TaskState.Completed(listOf("/a/1.jpg"), missing = 1)
        assertStatus("Images, 1 missing", "Bilder, 1 fehlt", one)
        assertStatus("Images, 3 missing", "Bilder, 3 fehlen", one.copy(missing = 3))
    }

    @Test
    fun `an entry of the history has the size of all its files`() {
        val pictures =
            Samples.entry(3, "Snow", "Pictures of Linz", MediaType.Image, megabytes = 3, files = 4)

        assertSays("Images, 12 MB", "Bilder, 12 MB") { pictures.summary() }
        assertSays("Finished", "Fertig") { pictures.copy(files = emptyList()).summary() }
    }
}
