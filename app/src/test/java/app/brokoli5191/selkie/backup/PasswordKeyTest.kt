package app.brokoli5191.selkie.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PasswordKeyTest {
    /** The first half of the test vectors in RFC 7914, section 11. They are for longer keys. */
    private val vectors =
        listOf(
            Triple("passwd", "salt", 1) to
                "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc",
            Triple("Password", "NaCl", 80_000) to
                "4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56",
        )

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    @Test
    fun `makes the keys from the standard`() {
        for ((input, key) in vectors) {
            val (password, salt, iterations) = input

            assertEquals(key, keyFromSystem(password, salt.toByteArray(), iterations).toHex())
            assertEquals(key, keyFromMac(password, salt.toByteArray(), iterations).toHex())
        }
    }

    // Android 7 calculates it in the other way, and a backup has to open on every phone.
    @Test
    fun `both ways lead to the same key`() {
        for (password in
            listOf("Größe 48!", "пароль12", "12345678", "🦭🦭🦭🦭🦭🦭🦭🦭", "x".repeat(200))) {
            val salt = ByteArray(16) { (it * 17).toByte() }

            assertArrayEquals(
                password,
                keyFromSystem(password, salt, 100),
                keyFromMac(password, salt, 100),
            )
        }
    }

    @Test
    fun `it does not matter how a keyboard writes an umlaut`() {
        val salt = ByteArray(16)

        assertArrayEquals(
            keyOf("Gr\u00f6\u00dfe 48!", salt, 10).encoded,
            keyOf("Gro\u0308\u00dfe 48!", salt, 10).encoded,
        )
    }
}
