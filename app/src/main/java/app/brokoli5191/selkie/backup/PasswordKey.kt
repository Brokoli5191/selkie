package app.brokoli5191.selkie.backup

import java.nio.ByteBuffer
import java.security.NoSuchAlgorithmException
import java.text.Normalizer
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.experimental.xor

/** Makes a key for AES-256 out of a password: PBKDF2 with HMAC-SHA256. */
internal fun keyOf(password: String, salt: ByteArray, iterations: Int): SecretKey {
    // Some keyboards write an ü as one character and some as two.
    val text = Normalizer.normalize(password, Normalizer.Form.NFC)
    val key =
        try {
            keyFromSystem(text, salt, iterations)
        } catch (_: NoSuchAlgorithmException) {
            // Android 7 has only the older variant with SHA-1.
            keyFromMac(text, salt, iterations)
        }
    return SecretKeySpec(key, "AES")
}

internal fun keyFromSystem(password: String, salt: ByteArray, iterations: Int): ByteArray =
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS))
        .encoded

/** The same by hand. One round of SHA-256 is as long as the key, so there is only one block. */
internal fun keyFromMac(password: String, salt: ByteArray, iterations: Int): ByteArray {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(password.toByteArray(), "HmacSHA256"))
    mac.update(salt)
    var round = mac.doFinal(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(1).array())
    val key = round.copyOf()
    repeat(iterations - 1) {
        round = mac.doFinal(round)
        for (i in key.indices) key[i] = key[i] xor round[i]
    }
    return key
}

private const val KEY_BITS = 256
