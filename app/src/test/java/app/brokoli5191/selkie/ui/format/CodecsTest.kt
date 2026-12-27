package app.brokoli5191.selkie.ui.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodecsTest {
    private fun assertNames(vararg names: Pair<String, String>) = names.forEach { (codec, name) ->
        assertEquals(codec, name, codecName(codec))
    }

    @Test
    fun `pictures have the names that people know`() =
        assertNames(
            "avc1.640028" to "H.264",
            "h264" to "H.264",
            "hev1.1.6.L120.90" to "H.265",
            "hvc1" to "H.265",
            "av01.0.08M.08" to "AV1",
            "vp9" to "VP9",
            "vp09.00.40.08" to "VP9",
            "VP8" to "VP8",
            "dvh1.05.06" to "Dolby Vision",
        )

    @Test
    fun `sounds have the names that people know`() =
        assertNames(
            "mp4a.40.2" to "AAC",
            "mp4a.40.5" to "AAC",
            "mp4a" to "AAC",
            "mp4a.40.34" to "MP3",
            "mp4a.6B" to "MP3",
            "mp4a.a6" to "E-AC-3",
            "opus" to "Opus",
            "vorbis" to "Vorbis",
            "flac" to "FLAC",
            "mp3" to "MP3",
            "ec-3" to "E-AC-3",
            "ac-3" to "AC-3",
        )

    @Test
    fun `an unknown codec keeps its name without the profile`() {
        assertEquals("vp10", codecName("vp10.2"))
        assertEquals("Speex", codecName(" Speex "))
    }

    @Test
    fun `nothing is said about a codec that is not there`() {
        assertNull(codecName("none"))
        assertNull(codecName(null))
        assertNull(codecName(""))
    }
}
