package app.brokoli5191.selkie.update

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** Talks to GitHub's REST API about the releases of one repository. */
class ReleaseClient(
    private val releasesUrl: String,
    private val client: OkHttpClient = OkHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Returns the published releases. A repository without releases answers with an empty list, a
     * repository that nobody can see with 404. Both mean that there is no update, not that
     * something went wrong.
     */
    suspend fun releases(): List<GitHubRelease> =
        withContext(Dispatchers.IO) {
            val request =
                Request.Builder()
                    .url(releasesUrl)
                    .header("Accept", "application/vnd.github+json")
                    .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.code == HTTP_NOT_FOUND -> emptyList()
                    !response.isSuccessful -> throw IOException("GitHub answered ${response.code}")
                    else -> json.decodeFromString(response.body.string())
                }
            }
        }

    /**
     * Downloads [asset] to [target]. The file only appears under its final name when its size and
     * its SHA-256 are right, otherwise the flow fails and nothing is left behind.
     */
    fun download(asset: ReleaseAsset, target: File): Flow<ApkDownload> =
        flow {
                emit(ApkDownload.Progress(0))
                val partial = File(target.path + ".part")
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    val request = Request.Builder().url(asset.downloadUrl).build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IOException("GitHub answered ${response.code}")
                        }
                        val total = response.body.contentLength()
                        var written = 0L
                        partial.parentFile?.mkdirs()
                        partial.outputStream().use { output ->
                            val input = response.body.byteStream()
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count == -1) break
                                output.write(buffer, 0, count)
                                digest.update(buffer, 0, count)
                                written += count
                                if (total > 0) {
                                    emit(ApkDownload.Progress((written * 100 / total).toInt()))
                                }
                            }
                        }
                        val expected = asset.size.takeIf { it > 0 } ?: total
                        if (expected > 0 && written != expected) {
                            throw IOException("Expected $expected bytes, got $written")
                        }
                    }
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (asset.sha256 != null && !asset.sha256.equals(actual, ignoreCase = true)) {
                        throw IOException("The checksum of ${asset.name} does not match")
                    }
                    target.delete()
                    if (!partial.renameTo(target)) throw IOException("Could not write $target")
                } finally {
                    partial.delete()
                }
                emit(ApkDownload.Finished(target))
            }
            .flowOn(Dispatchers.IO)
            .distinctUntilChanged()

    private companion object {
        const val HTTP_NOT_FOUND = 404
        const val BUFFER_SIZE = 64 * 1024
    }
}

sealed interface ApkDownload {
    data class Progress(val percent: Int) : ApkDownload

    data class Finished(val file: File) : ApkDownload
}
