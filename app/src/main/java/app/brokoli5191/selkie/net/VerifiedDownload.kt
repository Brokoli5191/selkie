package app.brokoli5191.selkie.net

import app.brokoli5191.selkie.storage.sync
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Downloads [url] to [target]. The file appears under its final name only when its checksum and its
 * size are right, otherwise nothing is left behind.
 *
 * @param sha256 the expected checksum in hex, or null if none is known
 * @param size the expected number of bytes, or null if it is not known
 * @param onProgress gets the finished part in percent whenever it changes
 * @throws IOException if the file cannot be downloaded or is not the expected one
 */
suspend fun OkHttpClient.download(
    url: String,
    target: File,
    sha256: String?,
    size: Long? = null,
    onProgress: suspend (percent: Int) -> Unit = {},
): Unit =
    withContext(Dispatchers.IO) {
        val partial = target.unfinished
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            send(Request.Builder().url(url).build()) { response ->
                if (!response.isSuccessful) {
                    throw RefusedException(response.request.url.host, response.code)
                }
                val total = response.body.contentLength()
                var written = 0L
                var percent = 0
                partial.parentFile?.mkdirs()
                FileOutputStream(partial).use { output ->
                    val input = response.body.byteStream()
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count == -1) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        written += count
                        val next = if (total > 0) (written * 100 / total).toInt() else percent
                        if (next != percent) {
                            percent = next
                            onProgress(percent)
                        }
                    }
                    output.sync()
                }
                val expected = size ?: total
                if (expected > 0 && written != expected) {
                    throw DamagedException("Expected $expected bytes, got $written")
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (sha256 != null && !sha256.equals(actual, ignoreCase = true)) {
                throw DamagedException("The checksum of ${target.name} does not match")
            }
            if (!partial.renameTo(target)) throw IOException("Could not write $target")
        } finally {
            partial.delete()
        }
    }

/** Where a file is until [download] is done with it. */
internal val File.unfinished: File
    get() = File("$path.part")

private const val BUFFER_SIZE = 64 * 1024
