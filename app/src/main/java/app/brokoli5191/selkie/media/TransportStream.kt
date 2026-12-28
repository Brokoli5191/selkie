package app.brokoli5191.selkie.media

import java.io.File
import java.io.InputStream

/**
 * Whether the sound of this file becomes another one somewhere in the middle, for example from
 * 48,000 to 44,100 samples per second. In MPEG-TS, every piece of AAC says by itself what it is. An
 * MP4 says that once for the whole file, and everything after the change would play too fast.
 */
fun File.changesSound(): Boolean {
    val packet = ByteArray(PACKET)
    var first: Int? = null
    inputStream().buffered(BUFFER).use { file ->
        while (file.fill(packet) && packet[0] == BEGINNING) {
            val sound = packet.sound() ?: continue
            if (first == null) first = sound
            if (first != sound) return true
        }
    }
    return false
}

/** Returns false if there is not enough left. */
private fun InputStream.fill(bytes: ByteArray): Boolean {
    var size = 0
    while (size < bytes.size) {
        val count = read(bytes, size, bytes.size - size)
        if (count < 0) return false
        size += count
    }
    return true
}

/** One number for each kind of sound, or null if no piece of it begins in this packet. */
private fun ByteArray.sound(): Int? {
    fun byte(place: Int) = getOrElse(place) { 0 }.toInt() and 0xFF
    if (byte(1) and 0x40 == 0) return null
    // There can be a field of any length in front of the content.
    val start = 4 + if (byte(3) and 0x20 != 0) 1 + byte(4) else 0
    val isSound = byte(start + 2) == 1 && byte(start + 3) in 0xC0..0xDF
    if (!isSound || byte(start) != 0 || byte(start + 1) != 0) return null
    val piece = start + 9 + byte(start + 8)
    val isAac = byte(piece) == 0xFF && byte(piece + 1) and 0xF6 == 0xF0
    // The kind of AAC, the sampling rate and the number of channels.
    return if (isAac) (byte(piece + 2) and 0xFD) shl 2 or (byte(piece + 3) shr 6) else null
}

private const val PACKET = 188
private const val BEGINNING = 0x47.toByte()
private const val BUFFER = 1 shl 20
