package app.brokoli5191.selkie.media

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TransportStreamTest {
    @get:Rule val temporary = TemporaryFolder()

    /**
     * A packet in which a piece of sound begins.
     *
     * @param rate the number of the sampling rate, 3 for 48,000 and 4 for 44,100
     * @param filling the size of the field in front of the content, if there is one
     */
    private fun sound(rate: Int = 3, channels: Int = 2, filling: Int? = null): ByteArray {
        val content =
            listOf(0, 0, 1, 0xC0, 0, 0, 0x84, 0x80, 5, 0x21, 0, 1, 0, 1) +
                listOf(0xFF, 0xF1, 0x40 or (rate shl 2), channels shl 6)
        return packet(0x40, content, filling)
    }

    private fun packet(kind: Int, content: List<Int>, filling: Int? = null): ByteArray {
        val field = filling?.let { listOf(it) + List(it) { 0xFF } }.orEmpty()
        val head = listOf(0x47, kind, 0x01, if (filling == null) 0x10 else 0x30)
        return (head + field + content).map(Int::toByte).toByteArray().copyOf(188)
    }

    private val picture = packet(0x40, listOf(0, 0, 1, 0xE0, 0, 0, 0x80, 0x80, 5, 0x21, 0, 1, 0, 1))

    private fun changesSound(vararg packets: ByteArray): Boolean {
        val file = File(temporary.root, "Otters.mp4.part")
        file.writeBytes(packets.fold(ByteArray(0), ByteArray::plus))
        return file.changesSound()
    }

    @Test
    fun `every piece of sound says what it is`() {
        assertFalse(changesSound(sound(), picture, sound(filling = 7), sound(filling = 0)))
        assertTrue(changesSound(sound(), picture, sound(), sound(rate = 4)))
        assertTrue(changesSound(sound(), sound(channels = 1, filling = 100)))
    }

    @Test
    fun `everything else does not count`() {
        val restOfSound = packet(0, listOf(0, 0, 1, 0xC0) + List(184) { 0xFF })
        // The place of what counts is behind the end of the packet.
        val cutOff = sound(rate = 4, filling = 170)

        assertFalse(changesSound(sound(), restOfSound, cutOff, picture))
        assertFalse(changesSound(sound(), sound(rate = 4).copyOf(100)))
        assertFalse(changesSound(sound(), "ftyp".toByteArray().copyOf(188), sound(rate = 4)))
        assertFalse(changesSound())
    }
}
