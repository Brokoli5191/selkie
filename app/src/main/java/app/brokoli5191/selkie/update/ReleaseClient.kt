package app.brokoli5191.selkie.update

import app.brokoli5191.selkie.net.download
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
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
    fun download(asset: ReleaseAsset, target: File): Flow<ApkDownload> = channelFlow {
        send(ApkDownload.Progress(0))
        client.download(
            url = asset.downloadUrl,
            target = target,
            sha256 = asset.sha256,
            size = asset.size.takeIf { it > 0 },
            onProgress = { send(ApkDownload.Progress(it)) },
        )
        send(ApkDownload.Finished(target))
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}

sealed interface ApkDownload {
    data class Progress(val percent: Int) : ApkDownload

    data class Finished(val file: File) : ApkDownload
}
