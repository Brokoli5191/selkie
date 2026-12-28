package app.brokoli5191.selkie.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The beginnings of files that ffmpeg has written. */
class FileContentTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun extensionOf(start: String) = extensionOf(start.toByteArray(Charsets.ISO_8859_1))

    @Test
    fun `recognizes pictures`() {
        assertEquals("jpg", extensionOf("\u00FF\u00D8\u00FF\u00E0\u0000\u0010JFIF\u0000"))
        assertEquals("png", extensionOf("\u0089PNG\r\n\u001A\n\u0000\u0000\u0000\rIHDR"))
        assertEquals("gif", extensionOf("GIF89a@\u00000\u0000\u00F7"))
        assertEquals("webp", extensionOf("RIFF\u00B0\u0002\u0000\u0000WEBPVP8 "))
        assertEquals("avif", extensionOf("\u0000\u0000\u0000 ftypavif\u0000\u0000\u0000\u0000"))
    }

    @Test
    fun `recognizes videos`() {
        assertEquals("mp4", extensionOf("\u0000\u0000\u0000 ftypisom\u0000\u0000\u0002\u0000"))
        assertEquals("mov", extensionOf("\u0000\u0000\u0000\u0014ftypqt  \u0000\u0000"))
        assertEquals("3gp", extensionOf("\u0000\u0000\u0000\u0018ftyp3gp4\u0000\u0000"))
        assertEquals("avi", extensionOf("RIFF:&\u0000\u0000AVI LIST8"))
        assertEquals("flv", extensionOf("FLV\u0001\u0001\u0000\u0000"))
        val matroska =
            "\u001AE\u00DF\u00A3\u009FB\u0086\u0081\u0001B\u00F7\u0081\u0001B\u0082\u0084"
        assertEquals("webm", extensionOf(matroska + "webm"))
        assertEquals("mkv", extensionOf(matroska + "matroska"))
    }

    @Test
    fun `recognizes sound`() {
        assertEquals("mp3", extensionOf("ID3\u0004\u0000\u0000"))
        assertEquals("mp3", extensionOf("\u00FF\u00FB\u0090d\u0000"))
        assertEquals("aac", extensionOf("\u00FF\u00F1P@!?\u00FC"))
        assertEquals("m4a", extensionOf("\u0000\u0000\u0000\u001Cftyp" + "M4A \u0000\u0000"))
        assertEquals("ogg", extensionOf("OggS\u0000\u0002\u0000\u0000\u0001\u001E\u0001vorbis"))
        assertEquals("opus", extensionOf("OggS\u0000\u0002\u0000\u0000\u0001\u0013OpusHead"))
        assertEquals("flac", extensionOf("fLaC\u0000\u0000\u0000\"\u0012"))
        assertEquals("wav", extensionOf("RIFF\u00CEX\u0001\u0000WAVEfmt "))
    }

    @Test
    fun `tells a picture of a phone from a video in the same container`() {
        val container = "\u0000\u0000\u0000\u001Cftyp"
        assertEquals("heic", extensionOf(container + "heic\u0000\u0000\u0000\u0000mif1heic"))
        assertEquals("heic", extensionOf(container + "mif1\u0000\u0000\u0000\u0000mif1heic"))
        assertEquals("avif", extensionOf(container + "mif1\u0000\u0000\u0000\u0000mif1avif"))
    }

    @Test
    fun `everything that it recognizes has a folder`() {
        for (name in
            listOf("jpg", "png", "gif", "webp", "avif", "heic", "mp4", "mov", "3gp", "avi") +
                listOf("flv", "webm", "mkv", "mp3", "aac", "m4a", "ogg", "opus", "flac", "wav")) {
            assertNotNull(name, MediaType.ofFile("x.$name"))
        }
    }

    @Test
    fun `everything else is unknown`() {
        for (start in
            listOf(
                "",
                "\u00FF",
                "%PDF-1.7",
                "PK\u0003\u0004",
                "<html>",
                "RIFF",
                "RIFF1234",
                "Hi",
            )) {
            assertNull(start, extensionOf(start))
        }
    }

    @Test
    fun `reads files that are shorter than that`() {
        val file = temporary.newFile()
        assertNull(file.extensionByContent())
        file.writeText("GIF89a")
        assertEquals("gif", file.extensionByContent())
        file.writeText("GIF89a" + "a".repeat(100))
        assertEquals("gif", file.extensionByContent())
    }
}
