package app.brokoli5191.selkie.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.json.Json

/** What came out of a file. */
sealed interface BackupContent {
    class Open(val backup: Backup) : BackupContent

    /** Only the password opens it. */
    class Locked internal constructor(private val open: (password: String) -> BackupContent?) :
        BackupContent {
        /**
         * Takes about a second on purpose.
         *
         * @return null if the password is wrong
         */
        fun open(password: String): BackupContent? =
            if (password.isEmpty()) null else open.invoke(password)
    }

    /** There is nothing to get out of it. */
    enum class Problem : BackupContent {
        /** It cannot be opened, for example because it lies in a cloud and there is no network. */
        Closed,
        /** It is something else. */
        NoBackup,
        /** Something is missing or has changed. */
        Damaged,
        /** A later version of Selkie wrote it. */
        TooNew,
    }
}

/**
 * Turns a backup into a file and back.
 *
 * A file begins with `SELKIE`, one byte for the version of the format and one that is 1 if there is
 * a password. If so, the number of iterations (4 bytes), the salt (16) and the nonce (12) come
 * next. Then follows the backup as JSON in gzip. With a password it is encrypted with AES-256-GCM,
 * which also notices a change in everything before. The key comes from the password through PBKDF2
 * with HMAC-SHA256. At the end is the SHA-256 of all that, which tells a damaged file from a wrong
 * password.
 *
 * @param iterations how long it takes to try a password. This many is what OWASP recommends.
 */
class BackupFile(private val iterations: Int = 600_000) {
    /** @param password must be there if somebody could sign in with what is in [backup] */
    fun write(backup: Backup, password: String? = null): ByteArray {
        val file = ByteArrayOutputStream()
        file.write(MAGIC)
        file.write(VERSION)
        if (password == null) {
            require(backup.logins == null) { "Logins need a password" }
            file.write(OPEN)
            file.write(pack(backup.withoutLoginsInAddresses()))
        } else {
            require(password.isNotEmpty()) { "Nothing is not a password" }
            val protection = Protection(iterations, randomBytes(SALT), randomBytes(NONCE))
            file.write(LOCKED)
            file.write(protection.toBytes())
            val cipher = protection.cipher(Cipher.ENCRYPT_MODE, password, file.toByteArray())
            file.write(cipher.doFinal(pack(backup)))
        }
        file.write(checksumOf(file.toByteArray()))
        return file.toByteArray()
    }

    /** Also understands what Seal has exported. */
    fun read(file: ByteArray): BackupContent {
        if (!file.startsWith(MAGIC)) return fromSeal(file)
        if (file.size < START) return BackupContent.Problem.Damaged
        if (file[MAGIC.size].toUByte() > VERSION.toUByte()) return BackupContent.Problem.TooNew
        if (file.size < START + CHECKSUM) return BackupContent.Problem.Damaged
        val content = file.copyOf(file.size - CHECKSUM)
        val checksum = file.copyOfRange(content.size, file.size)
        if (!checksumOf(content).contentEquals(checksum)) return BackupContent.Problem.Damaged
        return when (content[MAGIC.size + 1].toInt()) {
            OPEN -> unpack(content.copyOfRange(START, content.size))
            LOCKED -> locked(content)
            else -> BackupContent.Problem.Damaged
        }
    }

    private fun fromSeal(file: ByteArray): BackupContent {
        // Nobody has to read a whole movie to see that it is none.
        val backup =
            when (file.firstOrNull { it > ' '.code }?.toInt()?.toChar()) {
                '{',
                '[' -> SealBackup.read(file.decodeToString())?.toBackup()
                'h' -> SealBackup.readLinks(file.decodeToString())?.let { Backup(links = it) }
                else -> null
            }
        return backup?.let { BackupContent.Open(it.checked()) } ?: BackupContent.Problem.NoBackup
    }

    private fun locked(content: ByteArray): BackupContent {
        val start = START + Protection.SIZE
        if (content.size < start) return BackupContent.Problem.Damaged
        val protection = Protection.from(ByteBuffer.wrap(content, START, Protection.SIZE))
        // Somebody could write a number that keeps the phone busy for hours.
        if (protection.iterations !in 1..MAX_ITERATIONS) return BackupContent.Problem.Damaged
        return BackupContent.Locked { password ->
            try {
                protection
                    .cipher(Cipher.DECRYPT_MODE, password, content.copyOf(start))
                    .doFinal(content, start, content.size - start)
                    .let(::unpack)
            } catch (_: GeneralSecurityException) {
                null
            }
        }
    }

    private class Protection(val iterations: Int, val salt: ByteArray, val nonce: ByteArray) {
        fun toBytes(): ByteArray =
            ByteBuffer.allocate(SIZE).putInt(iterations).put(salt).put(nonce).array()

        /** @param beginning what stands in the file before the encrypted part */
        fun cipher(mode: Int, password: String, beginning: ByteArray): Cipher =
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, keyOf(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
                updateAAD(beginning)
            }

        companion object {
            const val SIZE = Int.SIZE_BYTES + SALT + NONCE
            private const val TAG_BITS = 128

            fun from(bytes: ByteBuffer) =
                Protection(
                    iterations = bytes.getInt(),
                    salt = ByteArray(SALT).also(bytes::get),
                    nonce = ByteArray(NONCE).also(bytes::get),
                )
        }
    }

    companion object {
        const val EXTENSION = "selkie"

        /** Nobody downloads that much, and more would not fit into the memory of some phones. */
        const val MAX_SIZE = 50_000_000

        private val MAGIC = "SELKIE".toByteArray()
        private const val VERSION = 1
        private const val OPEN = 0
        private const val LOCKED = 1
        private const val SALT = 16
        private const val NONCE = 12
        private const val CHECKSUM = 32
        private const val MAX_ITERATIONS = 10_000_000

        /** Where the part begins that is different with a password. */
        private val START = MAGIC.size + 2

        /** Whatever Selkie's usual values will be one day, a backup says what they were. */
        private val Format = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        private fun pack(backup: Backup): ByteArray {
            val packed = ByteArrayOutputStream()
            GZIPOutputStream(packed).use {
                it.write(Format.encodeToString(backup).toByteArray())
            }
            return packed.toByteArray()
        }

        private fun unpack(packed: ByteArray): BackupContent =
            try {
                val text =
                    GZIPInputStream(ByteArrayInputStream(packed)).use { it.readUpTo(MAX_SIZE) }
                if (text == null) BackupContent.Problem.Damaged
                else
                    BackupContent.Open(
                        Format.decodeFromString<Backup>(text.decodeToString()).checked(),
                    )
            } catch (_: IOException) {
                BackupContent.Problem.Damaged
            } catch (_: IllegalArgumentException) {
                // It is no JSON or not the one that belongs here.
                BackupContent.Problem.Damaged
            }

        private fun checksumOf(content: ByteArray): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(content)

        private fun randomBytes(size: Int) = ByteArray(size).also(SecureRandom()::nextBytes)

        private fun ByteArray.startsWith(start: ByteArray) =
            size >= start.size && copyOf(start.size).contentEquals(start)
    }
}

/** Everything in the stream, or null if that is more than [limit] bytes. */
internal fun InputStream.readUpTo(limit: Int): ByteArray? {
    val content = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return content.toByteArray()
        if (content.size() + count > limit) return null
        content.write(buffer, 0, count)
    }
}
