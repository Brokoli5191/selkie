package app.brokoli5191.selkie.engine

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** The two kinds of yt-dlp builds. Fixes for a website arrive in the nightly ones first. */
enum class YtDlpChannel(val repository: String) {
    Stable("yt-dlp"),
    Nightly("yt-dlp-nightly-builds"),
}

data class YtDlpRelease(val version: String, val url: String, val sha256: String)

/**
 * Finds the newest yt-dlp on GitHub.
 *
 * It asks for the checksum file of the latest release instead of using GitHub's API: the API allows
 * only 60 requests per hour and address, and mobile networks share one address among many people.
 */
class YtDlpReleases(
    private val http: OkHttpClient,
    private val project: String = "https://github.com/yt-dlp",
) {
    /** @throws IOException if there is no answer or none that makes sense */
    suspend fun latest(channel: YtDlpChannel): YtDlpRelease =
        withContext(Dispatchers.IO) {
            val releases = "$project/${channel.repository}/releases"
            val request = Request.Builder().url("$releases/latest/download/$CHECKSUMS").build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("GitHub answered ${response.code}")
                val version = response.version() ?: throw IOException("No version in the answer")
                val sha256 =
                    response.body.string().lineSequence().firstNotNullOfOrNull { line ->
                        CHECKSUM.matchEntire(line.trim())?.groupValues?.get(1)
                    } ?: throw IOException("No checksum for $FILE in the answer")
                YtDlpRelease(version, "$releases/download/$version/$FILE", sha256)
            }
        }

    /** GitHub redirects from `latest` to the release, whose address contains its tag. */
    private fun Response.version(): String? =
        generateSequence(this) { it.priorResponse }
            .mapNotNull { TAG.find(it.request.url.encodedPath)?.groupValues?.get(1) }
            .firstOrNull()

    private companion object {
        const val FILE = "yt-dlp"
        const val CHECKSUMS = "SHA2-256SUMS"
        val CHECKSUM = Regex("""([0-9a-f]{64}) [ *]$FILE""")
        val TAG = Regex("""/releases/download/(\d+(?:\.\d+)+)/""")
    }
}
