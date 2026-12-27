package app.brokoli5191.selkie.backup

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedCommandsTest {
    private fun hasLogin(template: String = "", shortcut: String = "") =
        SavedCommands(
                templates = listOf(CommandTemplate(1, "Mine", template)),
                shortcuts = listOf(OptionShortcut(1, shortcut)),
            )
            .hasLogin

    @Test
    fun `finds a login in a command`() {
        val logins =
            listOf(
                "-u me -p secret",
                "--username me --password secret",
                "--password=secret",
                "-x\n--video-password secret",
                "--ap-mso Verizon --ap-password secret",
                "--client-certificate-password secret",
                "--proxy socks5://me:secret@example.com:1080",
                "--add-header \"Cookie: session=abc\"",
                "--add-header \"Authorization: Bearer abc\"",
            )

        assertEquals(emptyList<String>(), logins.filterNot { hasLogin(template = it) })
        assertTrue(hasLogin(shortcut = "--video-password secret"))
    }

    @Test
    fun `other options look like it but are none`() {
        val commands =
            listOf(
                "-x --audio-format mp3 -P \"thumbnail:covers\"",
                "--postprocessor-args \"VideoConvertor:-c:v libx264 -preset fast -pix_fmt yuv420p\"",
                "--proxy socks5://example.com:1080",
                "--match-filters \"title*=password\"",
                "--no-playlist -o \"%(uploader)s/%(title)s.%(ext)s\"",
            )

        assertEquals(emptyList<String>(), commands.filter { hasLogin(template = it) })
    }
}
